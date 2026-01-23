package com.tradingbot.tinkoff.backtest;

import com.tradingbot.tinkoff.model.TradableInstrument;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;

/**
 * Модель результата бэктестирования стратегии
 */
@Data
public class BacktestResult {

    public enum BacktestStatus {
        RUNNING, COMPLETED, FAILED
    }

    private String backtestId;
    private BacktestStatus status;
    private TradableInstrument instrument;
    private String strategyName;

    // Временной период
    private ZonedDateTime startDate;
    private ZonedDateTime endDate;
    private ZonedDateTime executedAt;

    // Капитал
    private BigDecimal initialCapital;
    private BigDecimal finalCapital;
    private BigDecimal totalProfitLoss;
    private BigDecimal totalCommission;

    // Сделки
    private List<BacktestTrade> trades;
    private int totalTrades;
    private int winningTrades;
    private int losingTrades;

    // Базовые метрики (расширенные метрики будут добавлены позже)
    private Double winRate; // Процент выигрышных сделок (0-100)
    private BigDecimal largestWin;
    private BigDecimal largestLoss;
    private BigDecimal averageWin;
    private BigDecimal averageLoss;

    // Рассчитанные метрики производительности
    private BacktestMetrics metrics;

    // Дополнительная информация
    private String notes;
    private int candlesProcessed;

    public BacktestResult(String backtestId, TradableInstrument instrument, String strategyName,
                          ZonedDateTime startDate, ZonedDateTime endDate, BigDecimal initialCapital) {
        this.backtestId = backtestId;
        this.instrument = instrument;
        this.strategyName = strategyName;
        this.startDate = startDate;
        this.endDate = endDate;
        this.initialCapital = initialCapital;
        this.finalCapital = initialCapital;
        this.status = BacktestStatus.RUNNING;
        this.trades = new ArrayList<>();
        this.totalTrades = 0;
        this.winningTrades = 0;
        this.losingTrades = 0;
        this.totalProfitLoss = BigDecimal.ZERO;
        this.totalCommission = BigDecimal.ZERO;
        this.executedAt = ZonedDateTime.now();
        this.winRate = 0.0;
        this.largestWin = BigDecimal.ZERO;
        this.largestLoss = BigDecimal.ZERO;
        this.averageWin = BigDecimal.ZERO;
        this.averageLoss = BigDecimal.ZERO;
        this.candlesProcessed = 0;
    }

    /**
     * Добавляет сделку к результатам бэктеста
     */
    public void addTrade(BacktestTrade trade) {
        trades.add(trade);
        totalTrades++;

        if (trade.getStatus() == BacktestTrade.TradeStatus.CLOSED) {
            updateStatistics(trade);
        }
    }

    /**
     * Обновляет статистику после добавления закрытой сделки
     */
    private void updateStatistics(BacktestTrade trade) {
        BigDecimal profitLoss = trade.getProfitLoss();
        totalProfitLoss = totalProfitLoss.add(profitLoss);
        totalCommission = totalCommission.add(trade.getCommission());
        finalCapital = initialCapital.add(totalProfitLoss);

        // Обновление статистики выигрышей/проигрышей
        if (profitLoss.compareTo(BigDecimal.ZERO) > 0) {
            winningTrades++;
            if (profitLoss.compareTo(largestWin) > 0) {
                largestWin = profitLoss;
            }
        } else if (profitLoss.compareTo(BigDecimal.ZERO) < 0) {
            losingTrades++;
            if (profitLoss.compareTo(largestLoss) < 0) {
                largestLoss = profitLoss;
            }
        }

        // Расчет win rate
        int closedTrades = winningTrades + losingTrades;
        if (closedTrades > 0) {
            winRate = (winningTrades * 100.0) / closedTrades;
        }

        // Расчет средних значений
        calculateAverages();
    }

    /**
     * Рассчитывает средние значения выигрышей и проигрышей
     */
    private void calculateAverages() {
        if (winningTrades > 0) {
            BigDecimal totalWins = trades.stream()
                    .filter(t -> t.getStatus() == BacktestTrade.TradeStatus.CLOSED)
                    .map(BacktestTrade::getProfitLoss)
                    .filter(pl -> pl.compareTo(BigDecimal.ZERO) > 0)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            averageWin = totalWins.divide(BigDecimal.valueOf(winningTrades), RoundingMode.HALF_UP);
        }

        if (losingTrades > 0) {
            BigDecimal totalLosses = trades.stream()
                    .filter(t -> t.getStatus() == BacktestTrade.TradeStatus.CLOSED)
                    .map(BacktestTrade::getProfitLoss)
                    .filter(pl -> pl.compareTo(BigDecimal.ZERO) < 0)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            averageLoss = totalLosses.divide(BigDecimal.valueOf(losingTrades), RoundingMode.HALF_UP);
        }
    }

    /**
     * Завершает бэктест с указанным статусом
     */
    public void complete(BacktestStatus status) {
        this.status = status;
    }

    /**
     * Рассчитывает и сохраняет метрики производительности
     * Вызывается после завершения бэктеста
     */
    public void calculateMetrics() {
        this.metrics = new BacktestMetrics();
        this.metrics.calculateBasicMetrics(this);
        this.metrics.calculateAdvancedMetrics(this);
    }

    /**
     * Получает процент доходности
     */
    public BigDecimal getReturnPercentage() {
        if (initialCapital.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ZERO;
        }
        return totalProfitLoss
                .divide(initialCapital, 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100));
    }
}
