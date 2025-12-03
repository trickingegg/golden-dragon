package com.tradingbot.tinkoff.resilience;

import lombok.extern.slf4j.Slf4j;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Circuit Breaker implementation for API failure isolation
 * Prevents cascade failures by temporarily blocking calls to failing services
 */
@Slf4j
public class ApiCircuitBreaker {

    /**
     * Circuit breaker states
     */
    public enum CircuitState {
        CLOSED,    // Normal operation, calls pass through
        OPEN,      // Circuit is open, calls are blocked
        HALF_OPEN  // Testing if service has recovered
    }

    private final String name;
    private final int failureThreshold;
    private final long timeoutMillis;
    private final int successThreshold;

    private final AtomicInteger failureCount = new AtomicInteger(0);
    private final AtomicInteger successCount = new AtomicInteger(0);
    private final AtomicReference<CircuitState> state = new AtomicReference<>(CircuitState.CLOSED);
    private final AtomicReference<Instant> lastFailureTime = new AtomicReference<>();
    private final ReentrantLock stateLock = new ReentrantLock();

    // Metrics
    private final AtomicInteger totalCalls = new AtomicInteger(0);
    private final AtomicInteger successfulCalls = new AtomicInteger(0);
    private final AtomicInteger rejectedCalls = new AtomicInteger(0);
    private final AtomicReference<Instant> lastStateChange = new AtomicReference<>(Instant.now());

    public ApiCircuitBreaker(String name) {
        this(name, 5, 60000, 3); // Default: 5 failures, 60s timeout, 3 successes to close
    }

    public ApiCircuitBreaker(String name, int failureThreshold, long timeoutMillis, int successThreshold) {
        this.name = name;
        this.failureThreshold = failureThreshold;
        this.timeoutMillis = timeoutMillis;
        this.successThreshold = successThreshold;

        log.info("CircuitBreaker '{}' initialized with failureThreshold={}, timeout={}ms, successThreshold={}",
                name, failureThreshold, timeoutMillis, successThreshold);
    }

    /**
     * Executes a callable with circuit breaker protection
     */
    public <T> T execute(Callable<T> callable) throws Exception {
        totalCalls.incrementAndGet();

        if (!allowRequest()) {
            rejectedCalls.incrementAndGet();
            throw new CircuitBreakerOpenException(
                    String.format("Circuit breaker '%s' is OPEN", name));
        }

        try {
            T result = callable.call();
            onSuccess();
            return result;
        } catch (Exception e) {
            onFailure();
            throw e;
        }
    }

    /**
     * Executes a runnable with circuit breaker protection
     */
    public void execute(Runnable runnable) throws Exception {
        execute(() -> {
            runnable.run();
            return null;
        });
    }

    /**
     * Check if a request should be allowed based on circuit state
     */
    private boolean allowRequest() {
        stateLock.lock();
        try {
            CircuitState currentState = state.get();

            switch (currentState) {
                case CLOSED:
                    return true;

                case OPEN:
                    Instant lastFailure = lastFailureTime.get();
                    if (lastFailure != null &&
                        Instant.now().isAfter(lastFailure.plus(timeoutMillis, ChronoUnit.MILLIS))) {
                        // Try transitioning to half-open
                        transitionTo(CircuitState.HALF_OPEN);
                        log.info("Circuit breaker '{}' transitioning from OPEN to HALF_OPEN", name);
                        return true;
                    }
                    return false;

                case HALF_OPEN:
                    return true;

                default:
                    return false;
            }
        } finally {
            stateLock.unlock();
        }
    }

    /**
     * Handle successful execution
     */
    private void onSuccess() {
        successfulCalls.incrementAndGet();

        stateLock.lock();
        try {
            CircuitState currentState = state.get();

            switch (currentState) {
                case CLOSED:
                    // Reset failure count on success in closed state
                    failureCount.set(0);
                    break;

                case HALF_OPEN:
                    int currentSuccesses = successCount.incrementAndGet();
                    log.debug("Circuit breaker '{}' success count: {}/{}",
                             name, currentSuccesses, successThreshold);

                    if (currentSuccesses >= successThreshold) {
                        transitionTo(CircuitState.CLOSED);
                        failureCount.set(0);
                        successCount.set(0);
                        log.info("Circuit breaker '{}' transitioning from HALF_OPEN to CLOSED", name);
                    }
                    break;

                case OPEN:
                    // Shouldn't happen, but handle gracefully
                    log.warn("Circuit breaker '{}' received success while in OPEN state", name);
                    break;
            }
        } finally {
            stateLock.unlock();
        }
    }

    /**
     * Handle failed execution
     */
    private void onFailure() {
        stateLock.lock();
        try {
            CircuitState currentState = state.get();
            int currentFailures = failureCount.incrementAndGet();

            lastFailureTime.set(Instant.now());

            switch (currentState) {
                case CLOSED:
                    if (currentFailures >= failureThreshold) {
                        transitionTo(CircuitState.OPEN);
                        log.warn("Circuit breaker '{}' transitioning from CLOSED to OPEN after {} failures",
                                name, currentFailures);
                    }
                    break;

                case HALF_OPEN:
                    // Immediate transition back to OPEN on failure in half-open state
                    transitionTo(CircuitState.OPEN);
                    successCount.set(0);
                    log.warn("Circuit breaker '{}' transitioning from HALF_OPEN to OPEN on failure", name);
                    break;

                case OPEN:
                    // Already open, just update failure count
                    break;
            }

            log.debug("Circuit breaker '{}' failure count: {}/{}",
                     name, currentFailures, failureThreshold);

        } finally {
            stateLock.unlock();
        }
    }

    /**
     * Transition to a new state with logging
     */
    private void transitionTo(CircuitState newState) {
        CircuitState oldState = state.get();
        state.set(newState);
        lastStateChange.set(Instant.now());

        log.info("Circuit breaker '{}' state transition: {} -> {}",
                name, oldState, newState);
    }

    /**
     * Get current circuit state
     */
    public CircuitState getState() {
        return state.get();
    }

    /**
     * Check if circuit is currently open
     */
    public boolean isOpen() {
        return state.get() == CircuitState.OPEN;
    }

    /**
     * Force the circuit to open (for testing or manual intervention)
     */
    public void forceOpen() {
        stateLock.lock();
        try {
            transitionTo(CircuitState.OPEN);
            lastFailureTime.set(Instant.now());
            log.info("Circuit breaker '{}' manually forced to OPEN state", name);
        } finally {
            stateLock.unlock();
        }
    }

    /**
     * Force the circuit to close (for testing or manual intervention)
     */
    public void forceClose() {
        stateLock.lock();
        try {
            transitionTo(CircuitState.CLOSED);
            failureCount.set(0);
            successCount.set(0);
            lastFailureTime.set(null);
            log.info("Circuit breaker '{}' manually forced to CLOSED state", name);
        } finally {
            stateLock.unlock();
        }
    }

    /**
     * Get circuit breaker metrics
     */
    public CircuitBreakerMetrics getMetrics() {
        return CircuitBreakerMetrics.builder()
                .name(name)
                .state(state.get())
                .failureCount(failureCount.get())
                .successCount(successCount.get())
                .totalCalls(totalCalls.get())
                .successfulCalls(successfulCalls.get())
                .rejectedCalls(rejectedCalls.get())
                .failureThreshold(failureThreshold)
                .successThreshold(successThreshold)
                .timeoutMillis(timeoutMillis)
                .lastFailureTime(lastFailureTime.get())
                .lastStateChange(lastStateChange.get())
                .build();
    }

    /**
     * Reset all metrics and state
     */
    public void reset() {
        stateLock.lock();
        try {
            transitionTo(CircuitState.CLOSED);
            failureCount.set(0);
            successCount.set(0);
            totalCalls.set(0);
            successfulCalls.set(0);
            rejectedCalls.set(0);
            lastFailureTime.set(null);
            log.info("Circuit breaker '{}' reset to initial state", name);
        } finally {
            stateLock.unlock();
        }
    }

    /**
     * Check if the circuit should attempt recovery (for monitoring purposes)
     */
    public boolean shouldAttemptRecovery() {
        if (state.get() != CircuitState.OPEN) {
            return false;
        }

        Instant lastFailure = lastFailureTime.get();
        return lastFailure != null &&
               Instant.now().isAfter(lastFailure.plus(timeoutMillis, ChronoUnit.MILLIS));
    }

    /**
     * Get time until next recovery attempt
     */
    public long getTimeUntilRecoveryMillis() {
        if (state.get() != CircuitState.OPEN) {
            return 0;
        }

        Instant lastFailure = lastFailureTime.get();
        if (lastFailure == null) {
            return 0;
        }

        Instant recoveryTime = lastFailure.plus(timeoutMillis, ChronoUnit.MILLIS);
        return Math.max(0, recoveryTime.minusMillis(Instant.now().toEpochMilli()).toEpochMilli());
    }

    @FunctionalInterface
    public interface Callable<T> {
        T call() throws Exception;
    }

    /**
     * Exception thrown when circuit breaker is open
     */
    public static class CircuitBreakerOpenException extends Exception {
        public CircuitBreakerOpenException(String message) {
            super(message);
        }

        public CircuitBreakerOpenException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}