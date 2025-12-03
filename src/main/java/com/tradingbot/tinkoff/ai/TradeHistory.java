package com.tradingbot.tinkoff.ai;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Historical trade record for AI learning
 * Stores information about completed trades for performance analysis
 */
@Data
@Builder
public class TradeHistory {

    private LocalDateTime timestamp;
    private String instrumentId;
    private String instrumentName;
    private String action; // BUY, SELL
    private Double price;
    private Integer quantity;
    private Double profitLoss;
    private Double profitLossPercent;
    private Boolean profitable;
    private String strategy;
    private String exitReason;
    private LocalDateTime entryTime;
    private LocalDateTime exitTime;
    private Integer durationMinutes;
    private Double maxProfit;
    private Double maxLoss;
    private Double commission;
    private String marketCondition;
    private Double volatility;

    /**
     * Check if this was a profitable trade
     */
    public boolean isProfitable() {
        return Boolean.TRUE.equals(profitable);
    }

    /**
     * Get trade result as enum
     */
    public TradeResult getTradeResult() {
        if (profitLoss == null) {
            return TradeResult.UNKNOWN;
        }

        if (profitLoss > 0) {
            return TradeResult.WIN;
        } else if (profitLoss < 0) {
            return TradeResult.LOSS;
        } else {
            return TradeResult.BREAKEVEN;
        }
    }

    /**
     * Get trade size (price * quantity)
     */
    public Double getTradeSize() {
        if (price == null || quantity == null) {
            return null;
        }
        return price * quantity;
    }

    /**
     * Get risk-reward ratio
     */
    public Double getRiskRewardRatio() {
        if (maxProfit == null || maxLoss == null || maxLoss == 0) {
            return null;
        }
        return maxProfit / Math.abs(maxLoss);
    }

    public enum TradeResult {
        WIN, LOSS, BREAKEVEN, UNKNOWN
    }
}