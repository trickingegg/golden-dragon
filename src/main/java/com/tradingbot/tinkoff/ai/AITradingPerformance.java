package com.tradingbot.tinkoff.ai;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * AI Trading Performance metrics
 * Tracks the performance of AI trading for individual instruments
 */
@Data
@Builder
public class AITradingPerformance {

    private String instrumentKey;
    private String instrumentName;

    // Basic trading metrics
    private int totalTrades;
    private int winningTrades;
    private int losingTrades;
    private double winRate;
    private double totalProfitLoss;
    private double averageWin;
    private double averageLoss;
    private double largestWin;
    private double largestLoss;
    private double profitFactor;

    // Risk metrics
    private double maxDrawdown;
    private double currentDrawdown;
    private double sharpeRatio;
    private double sortinoRatio;
    private double consecutiveWins;
    private double consecutiveLosses;
    private double currentConsecutiveLosses;
    private double volatility;

    // Performance metrics
    private double totalReturn;
    private double annualizedReturn;
    private double dailyPnL;
    private double weeklyPnL;
    private double monthlyPnL;

    // Timing metrics
    private LocalDateTime lastTradeTime;
    private LocalDateTime lastUpdateTime;
    private double averageTradeDuration;
    private double averageHoldingPeriod;

    // Strategy performance
    private Map<String, Double> strategyPerformance;
    private String bestPerformingStrategy;
    private String worstPerformingStrategy;
    private int adaptationsCount;
    private double lastLearningScore;

    // Risk protection metrics
    private int riskProtectionActivations;
    private LocalDateTime lastRiskProtectionActivation;
    private boolean currentlyUnderProtection;
    private String riskProtectionReason;

    // Market condition performance
    private Map<String, Double> marketConditionPerformance;
    private double bullMarketPerformance;
    private double bearMarketPerformance;
    private double sidewaysMarketPerformance;

    /**
     * Calculate win rate
     */
    public double calculateWinRate() {
        if (totalTrades == 0) return 0.0;
        return (double) winningTrades / totalTrades;
    }

    /**
     * Calculate profit factor
     */
    public double calculateProfitFactor() {
        if (averageLoss == 0) return Double.POSITIVE_INFINITY;
        return averageWin / Math.abs(averageLoss);
    }

    /**
     * Check if currently profitable
     */
    public boolean isCurrentlyProfitable() {
        return totalProfitLoss > 0;
    }

    /**
     * Get current win rate
     */
    public double getWinRate() {
        return winRate > 0 ? winRate : calculateWinRate();
    }

    /**
     * Get current profit factor
     */
    public double getProfitFactor() {
        return profitFactor > 0 ? profitFactor : calculateProfitFactor();
    }

    /**
     * Check if performance is good (basic criteria)
     */
    public boolean isGoodPerformance() {
        return winRate >= 0.5 && profitFactor >= 1.2 && maxDrawdown < 0.1;
    }

    /**
     * Check if performance is excellent
     */
    public boolean isExcellentPerformance() {
        return winRate >= 0.7 && profitFactor >= 2.0 && maxDrawdown < 0.05;
    }

    /**
     * Check if performance is poor
     */
    public boolean isPoorPerformance() {
        return winRate < 0.4 || profitFactor < 1.0 || maxDrawdown > 0.2;
    }

    /**
     * Get consecutive losses
     */
    public double getConsecutiveLosses() {
        return consecutiveLosses;
    }

    /**
     * Get current consecutive losses
     */
    public double getCurrentConsecutiveLosses() {
        return currentConsecutiveLosses;
    }

    /**
     * Get daily P&L
     */
    public double getDailyPnL() {
        return dailyPnL;
    }

    /**
     * Get volatility
     */
    public double getVolatility() {
        return volatility;
    }

    /**
     * Get last volatility level (for backward compatibility)
     */
    public double getLastVolatilityLevel() {
        return volatility;
    }

    /**
     * Get last market condition (placeholder)
     */
    public String getLastMarketCondition() {
        return "UNKNOWN";
    }

    /**
     * Update performance with new trade result
     */
    public void updateWithTrade(TradeResult result) {
        if (result == null) return;

        totalTrades++;
        lastTradeTime = LocalDateTime.now();
        lastUpdateTime = LocalDateTime.now();

        if (result.isProfitable()) {
            winningTrades++;
            totalProfitLoss += result.getProfitLoss().doubleValue();
            if (result.getProfitLoss().doubleValue() > largestWin) {
                largestWin = result.getProfitLoss().doubleValue();
            }
            currentConsecutiveLosses = 0;
        } else {
            losingTrades++;
            totalProfitLoss += result.getProfitLoss().doubleValue();
            if (Math.abs(result.getProfitLoss().doubleValue()) > largestLoss) {
                largestLoss = Math.abs(result.getProfitLoss().doubleValue());
            }
            currentConsecutiveLosses++;
        }

        // Recalculate derived metrics
        winRate = calculateWinRate();
        averageWin = (averageWin * (winningTrades - 1) + (result.isProfitable() ? result.getProfitLoss().doubleValue() : 0)) / winningTrades;
        averageLoss = (averageLoss * (losingTrades - 1) + (!result.isProfitable() ? Math.abs(result.getProfitLoss().doubleValue()) : 0)) / losingTrades;
        profitFactor = calculateProfitFactor();
    }

    /**
     * Create performance summary string
     */
    public String getPerformanceSummary() {
        return String.format("Trades: %d, Win Rate: %.1f%%, P&L: %.2f, Profit Factor: %.2f, Max DD: %.1f%%",
            totalTrades, winRate * 100, totalProfitLoss, profitFactor, maxDrawdown * 100);
    }
}