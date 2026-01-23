package com.tradingbot.tinkoff.backtest;

import com.tradingbot.tinkoff.model.TradableInstrument;
import java.math.BigDecimal;
import java.time.ZonedDateTime;
import lombok.Data;

/**
 * Модель сделки в бэктесте
 */
@Data
public class BacktestTrade {

    public enum TradeType {
        BUY, SELL
    }

    public enum TradeStatus {
        OPEN, CLOSED
    }

    private int tradeId;
    private TradableInstrument instrument;
    private TradeType tradeType;
    private TradeStatus status;

    // Entry parameters
    private BigDecimal entryPrice;
    private ZonedDateTime entryTime;
    private int quantity;

    // Exit parameters (nullable for open trades)
    private BigDecimal exitPrice;
    private ZonedDateTime exitTime;

    // Risk management
    private BigDecimal stopLoss;
    private BigDecimal takeProfit;

    // P&L calculations
    private BigDecimal profitLoss;
    private BigDecimal commission;

    public BacktestTrade(int tradeId, TradableInstrument instrument, TradeType tradeType,
                         BigDecimal entryPrice, ZonedDateTime entryTime, int quantity) {
        this.tradeId = tradeId;
        this.instrument = instrument;
        this.tradeType = tradeType;
        this.entryPrice = entryPrice;
        this.entryTime = entryTime;
        this.quantity = quantity;
        this.status = TradeStatus.OPEN;
        this.profitLoss = BigDecimal.ZERO;
        this.commission = BigDecimal.ZERO;
    }

    /**
     * Закрывает сделку с указанной ценой выхода
     */
    public void close(BigDecimal exitPrice, ZonedDateTime exitTime) {
        this.exitPrice = exitPrice;
        this.exitTime = exitTime;
        this.status = TradeStatus.CLOSED;
        calculateProfitLoss();
    }

    /**
     * Рассчитывает прибыль/убыток по сделке
     */
    private void calculateProfitLoss() {
        if (exitPrice == null || entryPrice == null) {
            this.profitLoss = BigDecimal.ZERO;
            return;
        }

        BigDecimal priceDiff;
        if (tradeType == TradeType.BUY) {
            priceDiff = exitPrice.subtract(entryPrice);
        } else {
            priceDiff = entryPrice.subtract(exitPrice);
        }

        BigDecimal grossProfit = priceDiff.multiply(BigDecimal.valueOf(quantity));
        this.profitLoss = grossProfit.subtract(commission);
    }

    /**
     * Устанавливает комиссию и пересчитывает P&L
     */
    public void setCommission(BigDecimal commission) {
        this.commission = commission;
        if (status == TradeStatus.CLOSED) {
            calculateProfitLoss();
        }
    }
}
