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

    // Расширенные метрики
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
        this.profitFactor = BigDecimal.ZERO;
        this.maxDrawdown = BigDecimal.ZERO;
        this.maxDrawdownPercent = BigDecimal.ZERO;
        this.sharpeRatio = 0.0;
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
     * Рассчитывает расширенные метрики производительности
     *
     * @param result результат бэктестирования
     */
    public void calculateAdvancedMetrics(BacktestResult result) {
        if (result == null || result.getTrades() == null) {
            return;
        }

        // Расчет Profit Factor
        this.profitFactor = calculateProfitFactor(result);

        // Расчет Max Drawdown
        calculateMaxDrawdown(result);

        // Расчет Sharpe Ratio
        this.sharpeRatio = calculateSharpeRatio(result);
    }

    /**
     * Рассчитывает Profit Factor - отношение суммы прибыльных сделок к сумме убыточных
     *
     * @param result результат бэктестирования
     * @return profit factor
     */
    private BigDecimal calculateProfitFactor(BacktestResult result) {
        BigDecimal totalWins = result.getTrades().stream()
                .filter(t -> t.getStatus() == BacktestTrade.TradeStatus.CLOSED)
                .map(BacktestTrade::getProfitLoss)
                .filter(pl -> pl.compareTo(BigDecimal.ZERO) > 0)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal totalLosses = result.getTrades().stream()
                .filter(t -> t.getStatus() == BacktestTrade.TradeStatus.CLOSED)
                .map(BacktestTrade::getProfitLoss)
                .filter(pl -> pl.compareTo(BigDecimal.ZERO) < 0)
                .map(BigDecimal::abs)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        // Если нет убытков, возвращаем общую прибыль (или 0 если нет и прибыли)
        if (totalLosses.compareTo(BigDecimal.ZERO) == 0) {
            return totalWins.compareTo(BigDecimal.ZERO) > 0 ? totalWins : BigDecimal.ZERO;
        }

        return totalWins.divide(totalLosses, 4, RoundingMode.HALF_UP);
    }

    /**
     * Рассчитывает максимальную просадку (Max Drawdown)
     * Отслеживает максимальное падение капитала от пика к минимуму
     *
     * @param result результат бэктестирования
     */
    private void calculateMaxDrawdown(BacktestResult result) {
        if (result.getTrades().isEmpty()) {
            this.maxDrawdown = BigDecimal.ZERO;
            this.maxDrawdownPercent = BigDecimal.ZERO;
            return;
        }

        BigDecimal currentCapital = result.getInitialCapital();
        BigDecimal peakCapital = currentCapital;
        BigDecimal maxDrawdownValue = BigDecimal.ZERO;

        // Проходим по всем закрытым сделкам и отслеживаем просадку
        for (BacktestTrade trade : result.getTrades()) {
            if (trade.getStatus() == BacktestTrade.TradeStatus.CLOSED) {
                currentCapital = currentCapital.add(trade.getProfitLoss());

                // Обновляем пик, если достигли нового максимума
                if (currentCapital.compareTo(peakCapital) > 0) {
                    peakCapital = currentCapital;
                }

                // Рассчитываем текущую просадку
                BigDecimal currentDrawdown = peakCapital.subtract(currentCapital);

                // Обновляем максимальную просадку
                if (currentDrawdown.compareTo(maxDrawdownValue) > 0) {
                    maxDrawdownValue = currentDrawdown;
                }
            }
        }

        this.maxDrawdown = maxDrawdownValue;

        // Рассчитываем процент просадки
        if (peakCapital.compareTo(BigDecimal.ZERO) > 0) {
            this.maxDrawdownPercent = maxDrawdownValue
                    .divide(peakCapital, 4, RoundingMode.HALF_UP)
                    .multiply(BigDecimal.valueOf(100));
        } else {
            this.maxDrawdownPercent = BigDecimal.ZERO;
        }
    }

    /**
     * Рассчитывает Sharpe Ratio - меру доходности с учетом риска
     * Формула: (Средняя доходность - Безрисковая ставка) / Стандартное отклонение доходности
     * Для упрощения используем безрисковую ставку = 0
     *
     * @param result результат бэктестирования
     * @return Sharpe ratio
     */
    private Double calculateSharpeRatio(BacktestResult result) {
        var closedTrades = result.getTrades().stream()
                .filter(t -> t.getStatus() == BacktestTrade.TradeStatus.CLOSED)
                .toList();

        if (closedTrades.isEmpty()) {
            return 0.0;
        }

        // Sample variance requires at least 2 data points
        if (closedTrades.size() == 1) {
            return 0.0;
        }

        // Рассчитываем доходность каждой сделки в процентах от начального капитала
        double[] returns = closedTrades.stream()
                .mapToDouble(trade -> {
                    BigDecimal returnValue = trade.getProfitLoss()
                            .divide(result.getInitialCapital(), 6, RoundingMode.HALF_UP);
                    return returnValue.doubleValue();
                })
                .toArray();

        // Средняя доходность
        double meanReturn = 0.0;
        for (double ret : returns) {
            meanReturn += ret;
        }
        meanReturn /= returns.length;

        // Стандартное отклонение доходности (используем выборочную дисперсию N-1)
        double variance = 0.0;
        for (double ret : returns) {
            variance += Math.pow(ret - meanReturn, 2);
        }
        variance /= returns.length - 1;
        double stdDev = Math.sqrt(variance);

        // Sharpe Ratio (безрисковая ставка = 0)
        if (stdDev == 0.0) {
            return 0.0;
        }

        // Аннуализируем Sharpe Ratio (предполагаем ~250 торговых дней в году)
        double sharpe = meanReturn / stdDev;
        return sharpe * Math.sqrt(250);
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
