package com.tradingbot.tinkoff.ai;

import lombok.Data;

/**
 * Technical indicators calculated by the AI market analyzer
 */
@Data
public class TechnicalIndicators {

    // Moving Averages
    private Double sma5;
    private Double sma10;
    private Double sma20;
    private Double sma50;
    private Double ema12;
    private Double ema26;

    // Oscillators
    private Double rsi;
    private Double stochasticK;
    private Double stochasticD;

    // MACD
    private Double macd;
    private Double macdSignal;
    private Double macdHistogram;

    // Bollinger Bands
    private Double bollingerUpper;
    private Double bollingerMiddle;
    private Double bollingerLower;

    // Other indicators
    private Double volatility;
    private Double trendStrength;
    private Double momentum;
    private Double williamsR;
    private Double cci;

    // Volume indicators
    private Double volumeSMA;
    private Double onBalanceVolume;

    // Pattern indicators
    private Double adx;
    private Double aroonUp;
    private Double aroonDown;

    // Helper methods
    public boolean isOverboughtRSI() {
        return rsi != null && rsi > 70;
    }

    public boolean isOversoldRSI() {
        return rsi != null && rsi < 30;
    }

    public boolean isBullishCrossover() {
        return ema12 != null && ema26 != null && ema12 > ema26 &&
               sma10 != null && sma20 != null && sma10 > sma20;
    }

    public boolean isBearishCrossover() {
        return ema12 != null && ema26 != null && ema12 < ema26 &&
               sma10 != null && sma20 != null && sma10 < sma20;
    }

    public boolean isPriceAboveBollingerUpper() {
        return bollingerUpper != null && bollingerMiddle != null &&
               bollingerLower != null && sma20 != null && sma20 > bollingerUpper;
    }

    public boolean isPriceBelowBollingerLower() {
        return bollingerLower != null && bollingerMiddle != null &&
               bollingerUpper != null && sma20 != null && sma20 < bollingerLower;
    }

    public boolean isHighVolatility() {
        return volatility != null && volatility > 0.03;
    }

    public boolean isStrongTrend() {
        return trendStrength != null && trendStrength > 0.7;
    }

    public boolean isPositiveMomentum() {
        return momentum != null && momentum > 0;
    }
}