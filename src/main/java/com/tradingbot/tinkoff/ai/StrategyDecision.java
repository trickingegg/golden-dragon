package com.tradingbot.tinkoff.ai;

import com.tradingbot.tinkoff.model.TradableInstrument;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Decision made by an individual trading strategy
 * Used by AI ensemble system to combine multiple strategy signals
 */
@Data
@Builder
public class StrategyDecision {

    public enum Action {
        BUY, SELL, HOLD
    }

    public enum Confidence {
        VERY_LOW(0.2), LOW(0.4), MEDIUM(0.6), HIGH(0.8), VERY_HIGH(0.95);

        private final double value;

        Confidence(double value) {
            this.value = value;
        }

        public double getValue() {
            return value;
        }

        public static Confidence fromValue(double value) {
            if (value >= VERY_HIGH.value) return VERY_HIGH;
            if (value >= HIGH.value) return HIGH;
            if (value >= MEDIUM.value) return MEDIUM;
            if (value >= LOW.value) return LOW;
            return VERY_LOW;
        }
    }

    private TradableInstrument instrument;
    private String strategyName;
    private Action action;
    private Confidence confidence;
    private double confidenceScore;
    private String reason;
    private LocalDateTime timestamp;
    private Object metadata;

    /**
     * Check if this decision suggests buying
     */
    public boolean isBuy() {
        return action == Action.BUY;
    }

    /**
     * Check if this decision suggests selling
     */
    public boolean isSell() {
        return action == Action.SELL;
    }

    /**
     * Check if this decision suggests holding
     */
    public boolean isHold() {
        return action == Action.HOLD;
    }

    /**
     * Get confidence as a percentage
     */
    public double getConfidencePercentage() {
        return confidenceScore * 100;
    }

    /**
     * Get decision weight for ensemble voting
     * Higher confidence gets higher weight
     */
    public double getVotingWeight() {
        return confidenceScore * confidenceScore; // Square to emphasize higher confidence
    }

    /**
     * Create a buy decision
     */
    public static StrategyDecision buy(TradableInstrument instrument, String strategyName,
                                     double confidence, String reason) {
        return StrategyDecision.builder()
                .instrument(instrument)
                .strategyName(strategyName)
                .action(Action.BUY)
                .confidence(Confidence.fromValue(confidence))
                .confidenceScore(confidence)
                .reason(reason)
                .timestamp(LocalDateTime.now())
                .build();
    }

    /**
     * Create a sell decision
     */
    public static StrategyDecision sell(TradableInstrument instrument, String strategyName,
                                      double confidence, String reason) {
        return StrategyDecision.builder()
                .instrument(instrument)
                .strategyName(strategyName)
                .action(Action.SELL)
                .confidence(Confidence.fromValue(confidence))
                .confidenceScore(confidence)
                .reason(reason)
                .timestamp(LocalDateTime.now())
                .build();
    }

    /**
     * Create a hold decision
     */
    public static StrategyDecision hold(TradableInstrument instrument, String strategyName,
                                      double confidence, String reason) {
        return StrategyDecision.builder()
                .instrument(instrument)
                .strategyName(strategyName)
                .action(Action.HOLD)
                .confidence(Confidence.fromValue(confidence))
                .confidenceScore(confidence)
                .reason(reason)
                .timestamp(LocalDateTime.now())
                .build();
    }
}