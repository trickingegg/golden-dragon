package com.tradingbot.tinkoff.resilience;

import com.tradingbot.tinkoff.resilience.ApiCircuitBreaker.CircuitState;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;

/**
 * Metrics for monitoring circuit breaker health and performance
 */
@Data
@Builder
public class CircuitBreakerMetrics {

    private final String name;
    private final CircuitState state;
    private final int failureCount;
    private final int successCount;
    private final int totalCalls;
    private final int successfulCalls;
    private final int rejectedCalls;
    private final int failureThreshold;
    private final int successThreshold;
    private final long timeoutMillis;
    private final Instant lastFailureTime;
    private final Instant lastStateChange;

    /**
     * Calculate success rate as percentage
     */
    public double getSuccessRate() {
        if (totalCalls == 0) {
            return 0.0;
        }
        return (double) successfulCalls / totalCalls * 100.0;
    }

    /**
     * Calculate failure rate as percentage
     */
    public double getFailureRate() {
        if (totalCalls == 0) {
            return 0.0;
        }
        return (double) (totalCalls - successfulCalls) / totalCalls * 100.0;
    }

    /**
     * Calculate rejection rate as percentage
     */
    public double getRejectionRate() {
        if (totalCalls == 0) {
            return 0.0;
        }
        return (double) rejectedCalls / totalCalls * 100.0;
    }

    /**
     * Get time since last state change
     */
    public long getTimeSinceLastStateChangeMillis() {
        if (lastStateChange == null) {
            return Long.MAX_VALUE;
        }
        return Instant.now().toEpochMilli() - lastStateChange.toEpochMilli();
    }

    /**
     * Get time since last failure
     */
    public long getTimeSinceLastFailureMillis() {
        if (lastFailureTime == null) {
            return Long.MAX_VALUE;
        }
        return Instant.now().toEpochMilli() - lastFailureTime.toEpochMilli();
    }

    /**
     * Check if circuit is currently in healthy state
     */
    public boolean isHealthy() {
        return state == CircuitState.CLOSED && getFailureRate() < 50.0;
    }

    /**
     * Check if circuit needs attention
     */
    public boolean needsAttention() {
        return state == CircuitState.OPEN ||
               getFailureRate() > 75.0 ||
               getRejectionRate() > 25.0;
    }

    /**
     * Get health status description
     */
    public String getHealthStatus() {
        if (isHealthy()) {
            return "HEALTHY";
        } else if (needsAttention()) {
            return "NEEDS_ATTENTION";
        } else {
            return "WARNING";
        }
    }

    @Override
    public String toString() {
        return String.format(
                "CircuitBreakerMetrics{name='%s', state=%s, successRate=%.2f%%, " +
                "failureRate=%.2f%%, rejectionRate=%.2f%%, totalCalls=%d, " +
                "failures=%d/%d, healthStatus=%s}",
                name, state, getSuccessRate(), getFailureRate(), getRejectionRate(),
                totalCalls, failureCount, failureThreshold, getHealthStatus()
        );
    }
}