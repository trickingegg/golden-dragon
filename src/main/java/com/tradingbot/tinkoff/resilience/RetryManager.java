package com.tradingbot.tinkoff.resilience;

import lombok.extern.slf4j.Slf4j;

import java.time.Duration;
import java.util.Random;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;

/**
 * Retry manager with exponential backoff and jitter for transient failures
 */
@Slf4j
public class RetryManager {

    private final String name;
    private final int maxAttempts;
    private final long baseDelayMillis;
    private final double backoffMultiplier;
    private final double jitterFactor;
    private final Predicate<Exception> retryCondition;

    private final Random random = new Random();

    public RetryManager(String name) {
        this(name, 3, 1000, 2.0, 0.1, this::defaultRetryCondition);
    }

    public RetryManager(String name, int maxAttempts, long baseDelayMillis,
                       double backoffMultiplier, double jitterFactor,
                       Predicate<Exception> retryCondition) {
        this.name = name;
        this.maxAttempts = maxAttempts;
        this.baseDelayMillis = baseDelayMillis;
        this.backoffMultiplier = backoffMultiplier;
        this.jitterFactor = jitterFactor;
        this.retryCondition = retryCondition;

        log.info("RetryManager '{}' initialized: maxAttempts={}, baseDelay={}ms, backoff={}, jitter={}",
                name, maxAttempts, baseDelayMillis, backoffMultiplier, jitterFactor);
    }

    /**
     * Execute a callable with retry logic
     */
    public <T> T executeWithRetry(Callable<T> callable) throws Exception {
        AtomicInteger attemptCount = new AtomicInteger(0);
        Exception lastException = null;

        while (attemptCount.get() < maxAttempts) {
            int attempt = attemptCount.incrementAndGet();

            try {
                log.debug("RetryManager '{}' attempt {}/{}", name, attempt, maxAttempts);
                T result = callable.call();

                if (attempt > 1) {
                    log.info("RetryManager '{}' succeeded on attempt {}/{}", name, attempt, maxAttempts);
                }

                return result;

            } catch (Exception e) {
                lastException = e;
                log.debug("RetryManager '{}' attempt {}/{} failed: {}",
                         name, attempt, maxAttempts, e.getClass().getSimpleName());

                // Check if we should retry this exception
                if (!retryCondition.test(e) || attempt >= maxAttempts) {
                    log.warn("RetryManager '{}' giving up after {}/{} attempts. Last error: {}",
                            name, attempt, maxAttempts, e.getMessage());
                    throw e;
                }

                // Calculate delay and wait
                long delay = calculateDelay(attempt - 1);
                log.debug("RetryManager '{}' waiting {}ms before attempt {}/{}",
                         name, delay, attempt + 1, maxAttempts);

                try {
                    Thread.sleep(delay);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException("Retry interrupted", ie);
                }
            }
        }

        // This should not be reached, but handle gracefully
        throw new RuntimeException("Unexpected error in retry logic", lastException);
    }

    /**
     * Execute a runnable with retry logic
     */
    public void executeWithRetry(Runnable runnable) throws Exception {
        executeWithRetry(() -> {
            runnable.run();
            return null;
        });
    }

    /**
     * Calculate delay with exponential backoff and jitter
     */
    private long calculateDelay(int attemptNumber) {
        // Exponential backoff
        long exponentialDelay = (long) (baseDelayMillis * Math.pow(backoffMultiplier, attemptNumber));

        // Add jitter to prevent thundering herd
        long jitter = (long) (exponentialDelay * jitterFactor * random.nextDouble());

        // Randomly add or subtract jitter
        long jitterOffset = random.nextBoolean() ? jitter : -jitter;

        long totalDelay = exponentialDelay + jitterOffset;

        // Ensure minimum delay
        return Math.max(baseDelayMillis / 2, totalDelay);
    }

    /**
     * Default retry condition - retry on transient failures
     */
    private boolean defaultRetryCondition(Exception e) {
        // Network-related exceptions
        if (e instanceof java.net.SocketTimeoutException ||
            e instanceof java.net.ConnectException ||
            e instanceof java.net.NoRouteToHostException ||
            e instanceof java.net.UnknownHostException) {
            return true;
        }

        // HTTP-related exceptions
        if (e instanceof java.net.HttpURLConnection &&
            (e.getMessage() != null &&
             (e.getMessage().contains("timeout") ||
              e.getMessage().contains("connection") ||
              e.getMessage().contains("network")))) {
            return true;
        }

        // gRPC/Protocol buffer exceptions
        String className = e.getClass().getSimpleName().toLowerCase();
        if (className.contains("timeout") ||
            className.contains("connection") ||
            className.contains("unavailable") ||
            className.contains("deadline")) {
            return true;
        }

        // Tinkoff API specific retryable errors
        if (e.getMessage() != null) {
            String message = e.getMessage().toLowerCase();
            if (message.contains("rate limit") ||
                message.contains("too many requests") ||
                message.contains("service unavailable") ||
                message.contains("internal server error") ||
                message.contains("gateway timeout") ||
                message.contains("temporary") ||
                message.contains("try again")) {
                return true;
            }
        }

        return false;
    }

    /**
     * Create a retry manager for quick operations (shorter delays)
     */
    public static RetryManager forQuickOperations(String name) {
        return new RetryManager(name, 2, 100, 1.5, 0.1, null);
    }

    /**
     * Create a retry manager for slow operations (longer delays)
     */
    public static RetryManager forSlowOperations(String name) {
        return new RetryManager(name, 5, 2000, 3.0, 0.2, null);
    }

    /**
     * Create a retry manager for API calls
     */
    public static RetryManager forApiCalls(String name) {
        return new RetryManager(name, 3, 1000, 2.0, 0.15, null);
    }

    /**
     * Create a retry manager for database operations
     */
    public static RetryManager forDatabaseOperations(String name) {
        return new RetryManager(name, 5, 500, 2.0, 0.1, null);
    }

    /**
     * Get retry manager configuration
     */
    public RetryConfiguration getConfiguration() {
        return RetryConfiguration.builder()
                .name(name)
                .maxAttempts(maxAttempts)
                .baseDelay(Duration.ofMillis(baseDelayMillis))
                .backoffMultiplier(backoffMultiplier)
                .jitterFactor(jitterFactor)
                .build();
    }

    @Override
    public String toString() {
        return String.format("RetryManager{name='%s', maxAttempts=%d, baseDelay=%dms, backoff=%.2f, jitter=%.2f}",
                name, maxAttempts, baseDelayMillis, backoffMultiplier, jitterFactor);
    }

    /**
     * Configuration class for retry manager
     */
    @lombok.Builder
    @lombok.Data
    public static class RetryConfiguration {
        private final String name;
        private final int maxAttempts;
        private final Duration baseDelay;
        private final double backoffMultiplier;
        private final double jitterFactor;
    }
}