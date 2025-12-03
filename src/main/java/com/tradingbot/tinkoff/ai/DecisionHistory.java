package com.tradingbot.tinkoff.ai;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * History of AI decisions for learning and analysis
 * Tracks all AI decisions and their outcomes
 */
@Data
@Builder
public class DecisionHistory {

    public enum Type {
        DECISION_MADE, AUTO_EXECUTION, MANUAL_OVERRIDE, ERROR, PREDICTION
    }

    public enum Outcome {
        SUCCESS, FAILURE, PARTIAL, UNKNOWN
    }

    private LocalDateTime timestamp;
    private TradingDecision decision;
    private Type type;
    private String reason;
    private Double confidence;
    private Double actualOutcome;
    private Outcome outcome;
    private LocalDateTime executionTime;
    private String errorMessage;
    private Boolean manualIntervention;
    private Double timeToExecute;
    private Object metadata;

    /**
     * Create a decision made record
     */
    public static DecisionHistory decisionMade(TradingDecision decision) {
        return DecisionHistory.builder()
                .timestamp(LocalDateTime.now())
                .decision(decision)
                .type(Type.DECISION_MADE)
                .confidence(decision.getConfidence())
                .outcome(Outcome.UNKNOWN)
                .build();
    }

    /**
     * Create an auto execution record
     */
    public static DecisionHistory autoExecution(TradingDecision decision) {
        return DecisionHistory.builder()
                .timestamp(LocalDateTime.now())
                .decision(decision)
                .type(Type.AUTO_EXECUTION)
                .confidence(decision.getConfidence())
                .executionTime(LocalDateTime.now())
                .build();
    }

    /**
     * Create a manual override record
     */
    public static DecisionHistory manualOverride(TradingDecision decision, String reason) {
        return DecisionHistory.builder()
                .timestamp(LocalDateTime.now())
                .decision(decision)
                .type(Type.MANUAL_OVERRIDE)
                .reason(reason)
                .manualIntervention(true)
                .build();
    }

    /**
     * Create an error record
     */
    public static DecisionHistory error(TradingDecision decision, String errorMessage) {
        return DecisionHistory.builder()
                .timestamp(LocalDateTime.now())
                .decision(decision)
                .type(Type.ERROR)
                .errorMessage(errorMessage)
                .outcome(Outcome.FAILURE)
                .build();
    }

    /**
     * Check if this was a successful decision
     */
    public boolean isSuccessful() {
        return outcome == Outcome.SUCCESS;
    }

    /**
     * Check if this was a failed decision
     */
    public boolean isFailure() {
        return outcome == Outcome.FAILURE;
    }

    /**
     * Get decision duration in seconds
     */
    public Long getExecutionDurationSeconds() {
        if (timestamp == null || executionTime == null) {
            return null;
        }
        return java.time.Duration.between(timestamp, executionTime).getSeconds();
    }

    /**
     * Mark as successful
     */
    public void markSuccessful(Double actualOutcome) {
        this.outcome = Outcome.SUCCESS;
        this.actualOutcome = actualOutcome;
        this.executionTime = LocalDateTime.now();
    }

    /**
     * Mark as failed
     */
    public void markFailed(String errorMessage, Double actualOutcome) {
        this.outcome = Outcome.FAILURE;
        this.errorMessage = errorMessage;
        this.actualOutcome = actualOutcome;
        this.executionTime = LocalDateTime.now();
    }
}