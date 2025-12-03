package com.tradingbot.tinkoff.ai;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Market condition analysis result
 */
@Data
@Builder
public class MarketCondition {

    public enum MarketType {
        BULLISH,
        BEARISH,
        SIDEWAYS,
        UNKNOWN
    }

    public enum TrendType {
        STRONG,
        MODERATE,
        WEAK,
        SIDEWAYS,
        REVERSING
    }

    public enum VolatilityType {
        HIGH,
        MEDIUM,
        LOW,
        CHANGING
    }

    private MarketType type;
    private TrendType trend;
    private VolatilityType volatility;
    private boolean volumeConfirmation;
    private LocalDateTime timestamp;

    // Additional condition metrics
    private double trendStrength;
    private double volatilityLevel;
    private double volumeRatio;
    private double momentum;

    public boolean isBullish() {
        return type == MarketType.BULLISH;
    }

    public boolean isBearish() {
        return type == MarketType.BEARISH;
    }

    public boolean isSideways() {
        return type == MarketType.SIDEWAYS;
    }

    public boolean hasStrongTrend() {
        return trend == TrendType.STRONG;
    }

    public boolean isHighVolatility() {
        return volatility == VolatilityType.HIGH;
    }

    public boolean hasVolumeConfirmation() {
        return volumeConfirmation;
    }

    public String getDescription() {
        return String.format("%s market with %s trend, %s volatility%s",
                type,
                trend.toString().toLowerCase(),
                volatility.toString().toLowerCase(),
                volumeConfirmation ? " and volume confirmation" : " without volume confirmation");
    }
}