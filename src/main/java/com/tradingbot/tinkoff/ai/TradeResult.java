package com.tradingbot.tinkoff.ai;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Result of a trade execution
 * Tracks the performance and outcome of individual trades for AI learning
 */
@Data
@Builder
public class TradeResult {

    public enum TradeType {
        LONG, SHORT, EXIT_LONG, EXIT_SHORT
    }

    public enum ExitReason {
        TAKE_PROFIT, STOP_LOSS, MANUAL_CLOSE, SIGNAL_CLOSE, EXPIRED, UNKNOWN
    }

    private String instrumentId;
    private String instrumentName;
    private TradeType tradeType;
    private LocalDateTime entryTime;
    private LocalDateTime exitTime;
    private BigDecimal entryPrice;
    private BigDecimal exitPrice;
    private BigDecimal quantity;
    private BigDecimal profitLoss;
    private BigDecimal profitLossPercent;
    private boolean profitable;
    private ExitReason exitReason;
    private String strategyUsed;
    private BigDecimal commission;
    private String orderId;
    private LocalDateTime timestamp;

    /**
     * Calculate if the trade was profitable
     */
    public boolean calculateProfitability() {
        if (profitLoss == null) {
            return false;
        }
        return profitLoss.compareTo(BigDecimal.ZERO) > 0;
    }

    /**
     * Calculate profit/loss percentage
     */
    public BigDecimal calculateProfitLossPercent() {
        if (entryPrice == null || exitPrice == null || entryPrice.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ZERO;
        }

        BigDecimal priceChange = exitPrice.subtract(entryPrice);
        BigDecimal percentChange = priceChange.divide(entryPrice, 4, BigDecimal.ROUND_HALF_UP)
                .multiply(new BigDecimal("100"));

        // Adjust for direction
        if (tradeType == TradeType.SHORT || tradeType == TradeType.EXIT_SHORT) {
            percentChange = percentChange.negate();
        }

        return percentChange;
    }

    /**
     * Get trade duration in minutes
     */
    public long getDurationMinutes() {
        if (entryTime == null || exitTime == null) {
            return 0;
        }
        return java.time.Duration.between(entryTime, exitTime).toMinutes();
    }

    /**
     * Check if this is a completed trade
     */
    public boolean isCompleted() {
        return exitTime != null && exitPrice != null;
    }

    /**
     * Get absolute profit/loss value
     */
    public BigDecimal getAbsoluteProfitLoss() {
        return profitLoss != null ? profitLoss.abs() : BigDecimal.ZERO;
    }
}