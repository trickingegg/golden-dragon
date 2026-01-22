package com.tradingbot.tinkoff.backtest;

import java.math.BigDecimal;
import java.math.RoundingMode;
import lombok.Data;

/**
 * Класс для расчета метрик производительности бэктестирования
 */
@Data
public class BacktestMetrics {

    // Основные метрики доходности
    private BigDecimal totalReturn;
    private BigDecimal totalReturnPercent;
    private BigDecimal averageTradeReturn;

    // Метрики по сделкам
    private int totalTrades;
    private int winningTrades;
    private int losingTrades;
    private Double winRate; // Процент выигрышных сделок (0-100)

    // Статистика прибыли/убытков
    private BigDecimal largestWin;
    private BigDecimal largestLoss;
    private BigDecimal averageWin;
    private BigDecimal averageLoss;
    private BigDecimal averageTrade;

    // Расширенные метрики (будут добавлены в следующей задаче)
    private BigDecimal profitFactor;
    private BigDecimal maxDrawdown;
    private BigDecimal maxDrawdownPercent;
    private Double sharpeRatio;

    // Информация о капитале
    private BigDecimal initialCapital;
    private BigDecimal finalCapital;

    public BacktestMetrics() {
        this.totalReturn = BigDecimal.ZERO;
        this.totalReturnPercent = BigDecimal.ZERO;
        this.averageTradeReturn = BigDecimal.ZERO;
        this.totalTrades = 0;
        this.winningTrades = 0;
        this.losingTrades = 0;
        this.winRate = 0.0;
        this.largestWin = BigDecimal.ZERO;
        this.largestLoss = BigDecimal.ZERO;
        this.averageWin = BigDecimal.ZERO;
        this.averageLoss = BigDecimal.ZERO;
        this.averageTrade = BigDecimal.ZERO;
        this.initialCapital = BigDecimal.ZERO;
        this.finalCapital = BigDecimal.ZERO;
    }

    /**
     * Рассчитывает базовые метрики на основе результатов бэктеста
     *
     * @param result результат бэктестирования
     */
    public void calculateBasicMetrics(BacktestResult result) {
        if (result == null) {
            return;
        }

        // Информация о капитале
        this.initialCapital = result.getInitialCapital();
        this.finalCapital = result.getFinalCapital();

        // Расчет доходности
        this.totalReturn = result.getTotalProfitLoss();
        if (initialCapital.compareTo(BigDecimal.ZERO) > 0) {
            this.totalReturnPercent = totalReturn
                    .divide(initialCapital, 4, RoundingMode.HALF_UP)
                    .multiply(BigDecimal.valueOf(100));
        }

        // Метрики по сделкам
        this.totalTrades = result.getTotalTrades();
        this.winningTrades = result.getWinningTrades();
        this.losingTrades = result.getLosingTrades();
        this.winRate = result.getWinRate();

        // Статистика прибыли/убытков
        this.largestWin = result.getLargestWin();
        this.largestLoss = result.getLargestLoss();
        this.averageWin = result.getAverageWin();
        this.averageLoss = result.getAverageLoss();

        // Средняя доходность на сделку
        int closedTrades = winningTrades + losingTrades;
        if (closedTrades > 0) {
            this.averageTrade = totalReturn.divide(
                    BigDecimal.valueOf(closedTrades),
                    4,
                    RoundingMode.HALF_UP
            );

            this.averageTradeReturn = averageTrade
                    .divide(initialCapital, 4, RoundingMode.HALF_UP)
                    .multiply(BigDecimal.valueOf(100));
        }
    }

    /**
     * Возвращает коэффициент выигрышей к проигрышам
     *
     * @return соотношение выигрышных сделок к проигрышным
     */
    public BigDecimal getWinLossRatio() {
        if (losingTrades == 0) {
            return BigDecimal.valueOf(winningTrades);
        }
        return BigDecimal.valueOf(winningTrades)
                .divide(BigDecimal.valueOf(losingTrades), 2, RoundingMode.HALF_UP);
    }

    /**
     * Проверяет, является ли стратегия прибыльной
     *
     * @return true, если общая доходность положительная
     */
    public boolean isProfitable() {
        return totalReturn.compareTo(BigDecimal.ZERO) > 0;
    }

    /**
     * Возвращает процент закрытых сделок от общего числа
     *
     * @return процент закрытых сделок
     */
    public double getClosedTradesPercent() {
        if (totalTrades == 0) {
            return 0.0;
        }
        int closedTrades = winningTrades + losingTrades;
        return (closedTrades * 100.0) / totalTrades;
    }

    /**
     * Форматирует метрики для отображения
     *
     * @return строковое представление основных метрик
     */
    @Override
    public String toString() {
        return String.format(
                "BacktestMetrics{" +
                "totalReturn=%s, " +
                "totalReturnPercent=%s%%, " +
                "winRate=%.2f%%, " +
                "totalTrades=%d, " +
                "winningTrades=%d, " +
                "losingTrades=%d, " +
                "averageTrade=%s" +
                "}",
                totalReturn.setScale(2, RoundingMode.HALF_UP),
                totalReturnPercent.setScale(2, RoundingMode.HALF_UP),
                winRate,
                totalTrades,
                winningTrades,
                losingTrades,
                averageTrade.setScale(2, RoundingMode.HALF_UP)
        );
    }
}
