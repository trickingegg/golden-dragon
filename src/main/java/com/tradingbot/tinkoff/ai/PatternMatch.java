package com.tradingbot.tinkoff.ai;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Represents a matched trading pattern
 * Used by AI for pattern recognition and learning
 */
@Data
@Builder
public class PatternMatch {

    public enum PatternType {
        CANDLESTICK, TECHNICAL, VOLUME, MARKET_STRUCTURE, PRICE_ACTION, CUSTOM
    }

    public enum Reliability {
        LOW(0.3), MEDIUM(0.6), HIGH(0.85);

        private final double value;

        Reliability(double value) {
            this.value = value;
        }

        public double getValue() {
            return value;
        }
    }

    private PatternType patternType;
    private String patternName;
    private String description;
    private LocalDateTime timestamp;
    private Reliability reliability;
    private double confidence;
    private double strength;
    private String signal; // BUY, SELL, NEUTRAL
    private double expectedMove;
    private String timeframe; // 1m, 5m, 1h, etc.
    private Object metadata;

    /**
     * Check if this pattern suggests buying
     */
    public boolean isBullish() {
        return "BUY".equalsIgnoreCase(signal);
    }

    /**
     * Check if this pattern suggests selling
     */
    public boolean isBearish() {
        return "SELL".equalsIgnoreCase(signal);
    }

    /**
     * Check if this pattern is neutral
     */
    public boolean isNeutral() {
        return "NEUTRAL".equalsIgnoreCase(signal) || signal == null;
    }

    /**
     * Get overall pattern score combining reliability and confidence
     */
    public double getPatternScore() {
        return reliability.getValue() * confidence;
    }

    /**
     * Get pattern strength as percentage
     */
    public double getStrengthPercentage() {
        return strength * 100;
    }

    /**
     * Get expected move as percentage
     */
    public double getExpectedMovePercentage() {
        return expectedMove * 100;
    }

    /**
     * Check if this pattern is significant (high reliability and confidence)
     */
    public boolean isSignificant() {
        return reliability == Reliability.HIGH && confidence >= 0.7;
    }

    /**
     * Create a bullish pattern match
     */
    public static PatternMatch bullish(PatternType type, String name, double confidence, double strength) {
        return PatternMatch.builder()
                .patternType(type)
                .patternName(name)
                .signal("BUY")
                .confidence(confidence)
                .strength(strength)
                .reliability(Reliability.fromValue(confidence))
                .timestamp(LocalDateTime.now())
                .build();
    }

    /**
     * Create a bearish pattern match
     */
    public static PatternMatch bearish(PatternType type, String name, double confidence, double strength) {
        return PatternMatch.builder()
                .patternType(type)
                .patternName(name)
                .signal("SELL")
                .confidence(confidence)
                .strength(strength)
                .reliability(Reliability.fromValue(confidence))
                .timestamp(LocalDateTime.now())
                .build();
    }

    /**
     * Create a neutral pattern match
     */
    public static PatternMatch neutral(PatternType type, String name, double confidence, double strength) {
        return PatternMatch.builder()
                .patternType(type)
                .patternName(name)
                .signal("NEUTRAL")
                .confidence(confidence)
                .strength(strength)
                .reliability(Reliability.fromValue(confidence))
                .timestamp(LocalDateTime.now())
                .build();
    }
}