package com.tradingbot.tinkoff.backtest;

import com.tradingbot.tinkoff.model.TradableInstrument;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.ZonedDateTime;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Тесты для BacktestMetrics - класса расчета метрик производительности
 */
class BacktestMetricsTest {

    private BacktestMetrics metrics;
    private TradableInstrument testInstrument;

    @BeforeEach
    void setUp() {
        metrics = new BacktestMetrics();
        testInstrument = new TradableInstrument("SBER", "BBG004730N88",
                TradableInstrument.InstrumentType.STOCK, "RUB");
    }

    @Test
    @DisplayName("Инициализация метрик с дефолтными значениями")
    void testDefaultConstructor() {
        assertNotNull(metrics);
        assertEquals(BigDecimal.ZERO, metrics.getTotalReturn());
        assertEquals(BigDecimal.ZERO, metrics.getTotalReturnPercent());
        assertEquals(0, metrics.getTotalTrades());
        assertEquals(0, metrics.getWinningTrades());
        assertEquals(0, metrics.getLosingTrades());
        assertEquals(0.0, metrics.getWinRate());
        assertEquals(BigDecimal.ZERO, metrics.getProfitFactor());
        assertEquals(BigDecimal.ZERO, metrics.getMaxDrawdown());
        assertEquals(0.0, metrics.getSharpeRatio());
    }

    @Test
    @DisplayName("Расчет базовых метрик с null результатом")
    void testCalculateBasicMetricsWithNullResult() {
        metrics.calculateBasicMetrics(null);

        // Все значения должны остаться нулевыми
        assertEquals(BigDecimal.ZERO, metrics.getTotalReturn());
        assertEquals(0, metrics.getTotalTrades());
    }

    @Test
    @DisplayName("Расчет базовых метрик без сделок")
    void testCalculateBasicMetricsWithNoTrades() {
        BacktestResult result = createBacktestResult(new BigDecimal("100000"));

        metrics.calculateBasicMetrics(result);

        assertEquals(new BigDecimal("100000"), metrics.getInitialCapital());
        assertEquals(new BigDecimal("100000"), metrics.getFinalCapital());
        assertEquals(BigDecimal.ZERO, metrics.getTotalReturn());
        assertEquals(0, metrics.getTotalTrades());
        assertEquals(0.0, metrics.getWinRate());
    }

    @Test
    @DisplayName("Расчет базовых метрик с одной выигрышной сделкой")
    void testCalculateBasicMetricsWithSingleWinningTrade() {
        BacktestResult result = createBacktestResult(new BigDecimal("100000"));

        // Прибыльная сделка: +5000
        BacktestTrade trade = createClosedTrade(1, BacktestTrade.TradeType.BUY,
                new BigDecimal("250"), new BigDecimal("255"), 1000);
        result.addTrade(trade);

        metrics.calculateBasicMetrics(result);

        assertEquals(new BigDecimal("100000"), metrics.getInitialCapital());
        assertEquals(new BigDecimal("105000"), metrics.getFinalCapital());
        assertEquals(new BigDecimal("5000"), metrics.getTotalReturn());
        assertEquals(1, metrics.getTotalTrades());
        assertEquals(1, metrics.getWinningTrades());
        assertEquals(0, metrics.getLosingTrades());
        assertEquals(100.0, metrics.getWinRate());
        assertEquals(new BigDecimal("5000"), metrics.getLargestWin());
        assertEquals(new BigDecimal("5000"), metrics.getAverageWin());
    }

    @Test
    @DisplayName("Расчет базовых метрик с одной убыточной сделкой")
    void testCalculateBasicMetricsWithSingleLosingTrade() {
        BacktestResult result = createBacktestResult(new BigDecimal("100000"));

        // Убыточная сделка: -3000
        BacktestTrade trade = createClosedTrade(1, BacktestTrade.TradeType.BUY,
                new BigDecimal("250"), new BigDecimal("247"), 1000);
        result.addTrade(trade);

        metrics.calculateBasicMetrics(result);

        assertEquals(new BigDecimal("100000"), metrics.getInitialCapital());
        assertEquals(new BigDecimal("97000"), metrics.getFinalCapital());
        assertEquals(new BigDecimal("-3000"), metrics.getTotalReturn());
        assertEquals(1, metrics.getTotalTrades());
        assertEquals(0, metrics.getWinningTrades());
        assertEquals(1, metrics.getLosingTrades());
        assertEquals(0.0, metrics.getWinRate());
        assertEquals(new BigDecimal("-3000"), metrics.getLargestLoss());
        assertEquals(new BigDecimal("-3000"), metrics.getAverageLoss());
    }

    @Test
    @DisplayName("Расчет базовых метрик со смешанными сделками")
    void testCalculateBasicMetricsWithMixedTrades() {
        BacktestResult result = createBacktestResult(new BigDecimal("100000"));

        // 3 прибыльные сделки
        result.addTrade(createClosedTrade(1, BacktestTrade.TradeType.BUY,
                new BigDecimal("100"), new BigDecimal("110"), 100)); // +1000
        result.addTrade(createClosedTrade(2, BacktestTrade.TradeType.BUY,
                new BigDecimal("200"), new BigDecimal("220"), 50)); // +1000
        result.addTrade(createClosedTrade(3, BacktestTrade.TradeType.SELL,
                new BigDecimal("150"), new BigDecimal("140"), 100)); // +1000

        // 2 убыточные сделки
        result.addTrade(createClosedTrade(4, BacktestTrade.TradeType.BUY,
                new BigDecimal("300"), new BigDecimal("295"), 100)); // -500
        result.addTrade(createClosedTrade(5, BacktestTrade.TradeType.SELL,
                new BigDecimal("180"), new BigDecimal("185"), 100)); // -500

        metrics.calculateBasicMetrics(result);

        assertEquals(new BigDecimal("100000"), metrics.getInitialCapital());
        assertEquals(new BigDecimal("102000"), metrics.getFinalCapital());
        assertEquals(new BigDecimal("2000"), metrics.getTotalReturn());
        assertEquals(5, metrics.getTotalTrades());
        assertEquals(3, metrics.getWinningTrades());
        assertEquals(2, metrics.getLosingTrades());
        assertEquals(60.0, metrics.getWinRate());

        // Проверка процента доходности
        BigDecimal expectedReturnPercent = new BigDecimal("2000")
                .divide(new BigDecimal("100000"), 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100));
        assertEquals(expectedReturnPercent, metrics.getTotalReturnPercent());
    }

    @Test
    @DisplayName("Расчет средней доходности на сделку")
    void testAverageTradeReturn() {
        BacktestResult result = createBacktestResult(new BigDecimal("100000"));

        // 4 сделки: +2000, +1000, -500, -500 = +2000 общая, +500 в среднем
        result.addTrade(createClosedTrade(1, BacktestTrade.TradeType.BUY,
                new BigDecimal("100"), new BigDecimal("120"), 100)); // +2000
        result.addTrade(createClosedTrade(2, BacktestTrade.TradeType.BUY,
                new BigDecimal("200"), new BigDecimal("210"), 100)); // +1000
        result.addTrade(createClosedTrade(3, BacktestTrade.TradeType.BUY,
                new BigDecimal("300"), new BigDecimal("295"), 100)); // -500
        result.addTrade(createClosedTrade(4, BacktestTrade.TradeType.BUY,
                new BigDecimal("400"), new BigDecimal("395"), 100)); // -500

        metrics.calculateBasicMetrics(result);

        BigDecimal expectedAvgTrade = new BigDecimal("2000")
                .divide(BigDecimal.valueOf(4), 4, RoundingMode.HALF_UP);
        assertEquals(expectedAvgTrade, metrics.getAverageTrade());

        // Проверка процента средней доходности
        BigDecimal expectedAvgTradePercent = expectedAvgTrade
                .divide(new BigDecimal("100000"), 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100));
        assertEquals(expectedAvgTradePercent, metrics.getAverageTradeReturn());
    }

    @Test
    @DisplayName("Расчет расширенных метрик с null результатом")
    void testCalculateAdvancedMetricsWithNullResult() {
        metrics.calculateAdvancedMetrics(null);

        assertEquals(BigDecimal.ZERO, metrics.getProfitFactor());
        assertEquals(BigDecimal.ZERO, metrics.getMaxDrawdown());
        assertEquals(0.0, metrics.getSharpeRatio());
    }

    @Test
    @DisplayName("Расчет Profit Factor только с прибыльными сделками")
    void testProfitFactorWithOnlyWinningTrades() {
        BacktestResult result = createBacktestResult(new BigDecimal("100000"));

        result.addTrade(createClosedTrade(1, BacktestTrade.TradeType.BUY,
                new BigDecimal("100"), new BigDecimal("110"), 100)); // +1000
        result.addTrade(createClosedTrade(2, BacktestTrade.TradeType.BUY,
                new BigDecimal("200"), new BigDecimal("210"), 100)); // +1000

        metrics.calculateAdvancedMetrics(result);

        // Если нет убытков, profit factor = сумма выигрышей
        assertEquals(new BigDecimal("2000"), metrics.getProfitFactor());
    }

    @Test
    @DisplayName("Расчет Profit Factor только с убыточными сделками")
    void testProfitFactorWithOnlyLosingTrades() {
        BacktestResult result = createBacktestResult(new BigDecimal("100000"));

        result.addTrade(createClosedTrade(1, BacktestTrade.TradeType.BUY,
                new BigDecimal("100"), new BigDecimal("95"), 100)); // -500
        result.addTrade(createClosedTrade(2, BacktestTrade.TradeType.BUY,
                new BigDecimal("200"), new BigDecimal("195"), 100)); // -500

        metrics.calculateAdvancedMetrics(result);

        // Если нет выигрышей, profit factor = 0
        assertEquals(0, metrics.getProfitFactor().compareTo(BigDecimal.ZERO));
    }

    @Test
    @DisplayName("Расчет Profit Factor со смешанными сделками")
    void testProfitFactorWithMixedTrades() {
        BacktestResult result = createBacktestResult(new BigDecimal("100000"));

        // Прибыльные: +3000
        result.addTrade(createClosedTrade(1, BacktestTrade.TradeType.BUY,
                new BigDecimal("100"), new BigDecimal("110"), 100)); // +1000
        result.addTrade(createClosedTrade(2, BacktestTrade.TradeType.BUY,
                new BigDecimal("200"), new BigDecimal("220"), 100)); // +2000

        // Убыточные: -1500
        result.addTrade(createClosedTrade(3, BacktestTrade.TradeType.BUY,
                new BigDecimal("300"), new BigDecimal("295"), 100)); // -500
        result.addTrade(createClosedTrade(4, BacktestTrade.TradeType.BUY,
                new BigDecimal("400"), new BigDecimal("390"), 100)); // -1000

        metrics.calculateAdvancedMetrics(result);

        // Profit Factor = 3000 / 1500 = 2.0
        BigDecimal expectedPF = new BigDecimal("3000")
                .divide(new BigDecimal("1500"), 4, RoundingMode.HALF_UP);
        assertEquals(expectedPF, metrics.getProfitFactor());
    }

    @Test
    @DisplayName("Расчет Max Drawdown без просадок")
    void testMaxDrawdownWithNoDrawdown() {
        BacktestResult result = createBacktestResult(new BigDecimal("100000"));

        // Только прибыльные сделки - капитал постоянно растет
        result.addTrade(createClosedTrade(1, BacktestTrade.TradeType.BUY,
                new BigDecimal("100"), new BigDecimal("110"), 100)); // +1000
        result.addTrade(createClosedTrade(2, BacktestTrade.TradeType.BUY,
                new BigDecimal("200"), new BigDecimal("210"), 100)); // +1000
        result.addTrade(createClosedTrade(3, BacktestTrade.TradeType.BUY,
                new BigDecimal("300"), new BigDecimal("310"), 100)); // +1000

        metrics.calculateAdvancedMetrics(result);

        assertEquals(0, metrics.getMaxDrawdown().compareTo(BigDecimal.ZERO));
        assertEquals(0, metrics.getMaxDrawdownPercent().compareTo(BigDecimal.ZERO));
    }

    @Test
    @DisplayName("Расчет Max Drawdown с просадкой")
    void testMaxDrawdownWithDrawdown() {
        BacktestResult result = createBacktestResult(new BigDecimal("100000"));

        // Сценарий: рост до 105000, просадка до 102000, восстановление до 108000
        result.addTrade(createClosedTrade(1, BacktestTrade.TradeType.BUY,
                new BigDecimal("100"), new BigDecimal("110"), 100)); // +1000 -> 101000
        result.addTrade(createClosedTrade(2, BacktestTrade.TradeType.BUY,
                new BigDecimal("200"), new BigDecimal("220"), 100)); // +2000 -> 103000 (пик)
        result.addTrade(createClosedTrade(3, BacktestTrade.TradeType.BUY,
                new BigDecimal("300"), new BigDecimal("295"), 100)); // -500 -> 102500
        result.addTrade(createClosedTrade(4, BacktestTrade.TradeType.BUY,
                new BigDecimal("400"), new BigDecimal("395"), 100)); // -500 -> 102000 (дно)
        result.addTrade(createClosedTrade(5, BacktestTrade.TradeType.BUY,
                new BigDecimal("500"), new BigDecimal("520"), 100)); // +2000 -> 104000

        metrics.calculateAdvancedMetrics(result);

        // Max Drawdown = 103000 - 102000 = 1000
        assertTrue(metrics.getMaxDrawdown().compareTo(BigDecimal.ZERO) > 0);
        assertEquals(new BigDecimal("1000"), metrics.getMaxDrawdown());

        // Max Drawdown % должен быть > 0 и < 2% (приблизительная проверка)
        assertTrue(metrics.getMaxDrawdownPercent().compareTo(BigDecimal.ZERO) > 0);
        assertTrue(metrics.getMaxDrawdownPercent().compareTo(new BigDecimal("2")) < 0);
    }

    @Test
    @DisplayName("Расчет Max Drawdown с несколькими просадками")
    void testMaxDrawdownWithMultipleDrawdowns() {
        BacktestResult result = createBacktestResult(new BigDecimal("100000"));

        // Первая просадка: 101000 -> 100500 (-500)
        result.addTrade(createClosedTrade(1, BacktestTrade.TradeType.BUY,
                new BigDecimal("100"), new BigDecimal("110"), 100)); // +1000 -> 101000
        result.addTrade(createClosedTrade(2, BacktestTrade.TradeType.BUY,
                new BigDecimal("200"), new BigDecimal("195"), 100)); // -500 -> 100500

        // Восстановление и вторая (большая) просадка: 105000 -> 102000 (-3000)
        result.addTrade(createClosedTrade(3, BacktestTrade.TradeType.BUY,
                new BigDecimal("300"), new BigDecimal("345"), 100)); // +4500 -> 105000 (новый пик)
        result.addTrade(createClosedTrade(4, BacktestTrade.TradeType.BUY,
                new BigDecimal("400"), new BigDecimal("385"), 100)); // -1500 -> 103500
        result.addTrade(createClosedTrade(5, BacktestTrade.TradeType.BUY,
                new BigDecimal("500"), new BigDecimal("485"), 100)); // -1500 -> 102000

        metrics.calculateAdvancedMetrics(result);

        // Max Drawdown = 105000 - 102000 = 3000 (вторая просадка больше)
        assertEquals(new BigDecimal("3000"), metrics.getMaxDrawdown());
    }

    @Test
    @DisplayName("Расчет Sharpe Ratio без сделок")
    void testSharpeRatioWithNoTrades() {
        BacktestResult result = createBacktestResult(new BigDecimal("100000"));

        metrics.calculateAdvancedMetrics(result);

        assertEquals(0.0, metrics.getSharpeRatio());
    }

    @Test
    @DisplayName("Расчет Sharpe Ratio с одной сделкой")
    void testSharpeRatioWithSingleTrade() {
        BacktestResult result = createBacktestResult(new BigDecimal("100000"));

        result.addTrade(createClosedTrade(1, BacktestTrade.TradeType.BUY,
                new BigDecimal("100"), new BigDecimal("110"), 100)); // +1000

        metrics.calculateAdvancedMetrics(result);

        // С одной сделкой std dev = 0, поэтому Sharpe Ratio = 0
        assertEquals(0.0, metrics.getSharpeRatio());
    }

    @Test
    @DisplayName("Расчет Sharpe Ratio с множественными сделками")
    void testSharpeRatioWithMultipleTrades() {
        BacktestResult result = createBacktestResult(new BigDecimal("100000"));

        // Несколько сделок с разными результатами
        result.addTrade(createClosedTrade(1, BacktestTrade.TradeType.BUY,
                new BigDecimal("100"), new BigDecimal("110"), 100)); // +1000 (1%)
        result.addTrade(createClosedTrade(2, BacktestTrade.TradeType.BUY,
                new BigDecimal("200"), new BigDecimal("220"), 100)); // +2000 (2%)
        result.addTrade(createClosedTrade(3, BacktestTrade.TradeType.BUY,
                new BigDecimal("300"), new BigDecimal("295"), 100)); // -500 (-0.5%)
        result.addTrade(createClosedTrade(4, BacktestTrade.TradeType.BUY,
                new BigDecimal("400"), new BigDecimal("410"), 100)); // +1000 (1%)

        metrics.calculateAdvancedMetrics(result);

        // Sharpe Ratio должен быть рассчитан (значение > 0 при положительной средней доходности)
        assertNotNull(metrics.getSharpeRatio());
        assertTrue(metrics.getSharpeRatio() != 0.0);
    }

    @Test
    @DisplayName("Проверка helper метода getWinLossRatio без убытков")
    void testWinLossRatioWithNoLosses() {
        BacktestResult result = createBacktestResult(new BigDecimal("100000"));

        result.addTrade(createClosedTrade(1, BacktestTrade.TradeType.BUY,
                new BigDecimal("100"), new BigDecimal("110"), 100));
        result.addTrade(createClosedTrade(2, BacktestTrade.TradeType.BUY,
                new BigDecimal("200"), new BigDecimal("210"), 100));

        metrics.calculateBasicMetrics(result);

        // 2 выигрыша, 0 убытков = 2.0
        assertEquals(new BigDecimal("2"), metrics.getWinLossRatio());
    }

    @Test
    @DisplayName("Проверка helper метода getWinLossRatio со смешанными сделками")
    void testWinLossRatioWithMixedTrades() {
        BacktestResult result = createBacktestResult(new BigDecimal("100000"));

        // 3 выигрыша, 2 убытка
        result.addTrade(createClosedTrade(1, BacktestTrade.TradeType.BUY,
                new BigDecimal("100"), new BigDecimal("110"), 100));
        result.addTrade(createClosedTrade(2, BacktestTrade.TradeType.BUY,
                new BigDecimal("200"), new BigDecimal("210"), 100));
        result.addTrade(createClosedTrade(3, BacktestTrade.TradeType.BUY,
                new BigDecimal("300"), new BigDecimal("310"), 100));
        result.addTrade(createClosedTrade(4, BacktestTrade.TradeType.BUY,
                new BigDecimal("400"), new BigDecimal("395"), 100));
        result.addTrade(createClosedTrade(5, BacktestTrade.TradeType.BUY,
                new BigDecimal("500"), new BigDecimal("495"), 100));

        metrics.calculateBasicMetrics(result);

        // 3 / 2 = 1.5
        BigDecimal expectedRatio = new BigDecimal("3")
                .divide(new BigDecimal("2"), 2, RoundingMode.HALF_UP);
        assertEquals(expectedRatio, metrics.getWinLossRatio());
    }

    @Test
    @DisplayName("Проверка isProfitable с прибыльной стратегией")
    void testIsProfitableWithProfit() {
        BacktestResult result = createBacktestResult(new BigDecimal("100000"));

        result.addTrade(createClosedTrade(1, BacktestTrade.TradeType.BUY,
                new BigDecimal("100"), new BigDecimal("110"), 100)); // +1000

        metrics.calculateBasicMetrics(result);

        assertTrue(metrics.isProfitable());
    }

    @Test
    @DisplayName("Проверка isProfitable с убыточной стратегией")
    void testIsProfitableWithLoss() {
        BacktestResult result = createBacktestResult(new BigDecimal("100000"));

        result.addTrade(createClosedTrade(1, BacktestTrade.TradeType.BUY,
                new BigDecimal("100"), new BigDecimal("95"), 100)); // -500

        metrics.calculateBasicMetrics(result);

        assertFalse(metrics.isProfitable());
    }

    @Test
    @DisplayName("Проверка getClosedTradesPercent без сделок")
    void testClosedTradesPercentWithNoTrades() {
        BacktestResult result = createBacktestResult(new BigDecimal("100000"));

        metrics.calculateBasicMetrics(result);

        assertEquals(0.0, metrics.getClosedTradesPercent());
    }

    @Test
    @DisplayName("Проверка getClosedTradesPercent со всеми закрытыми сделками")
    void testClosedTradesPercentWithAllClosed() {
        BacktestResult result = createBacktestResult(new BigDecimal("100000"));

        result.addTrade(createClosedTrade(1, BacktestTrade.TradeType.BUY,
                new BigDecimal("100"), new BigDecimal("110"), 100));
        result.addTrade(createClosedTrade(2, BacktestTrade.TradeType.BUY,
                new BigDecimal("200"), new BigDecimal("210"), 100));

        metrics.calculateBasicMetrics(result);

        assertEquals(100.0, metrics.getClosedTradesPercent());
    }

    @Test
    @DisplayName("Проверка toString возвращает форматированную строку")
    void testToString() {
        BacktestResult result = createBacktestResult(new BigDecimal("100000"));

        result.addTrade(createClosedTrade(1, BacktestTrade.TradeType.BUY,
                new BigDecimal("100"), new BigDecimal("110"), 100)); // +1000

        metrics.calculateBasicMetrics(result);

        String str = metrics.toString();

        assertNotNull(str);
        assertTrue(str.contains("BacktestMetrics"));
        assertTrue(str.contains("totalReturn"));
        assertTrue(str.contains("winRate"));
        assertTrue(str.contains("totalTrades"));
    }

    @Test
    @DisplayName("Полный расчет метрик - интеграционный тест")
    void testFullMetricsCalculation() {
        BacktestResult result = createBacktestResult(new BigDecimal("100000"));

        // Создаем реалистичный сценарий торговли
        result.addTrade(createClosedTrade(1, BacktestTrade.TradeType.BUY,
                new BigDecimal("100"), new BigDecimal("110"), 100)); // +1000
        result.addTrade(createClosedTrade(2, BacktestTrade.TradeType.BUY,
                new BigDecimal("200"), new BigDecimal("220"), 100)); // +2000
        result.addTrade(createClosedTrade(3, BacktestTrade.TradeType.BUY,
                new BigDecimal("300"), new BigDecimal("295"), 100)); // -500
        result.addTrade(createClosedTrade(4, BacktestTrade.TradeType.SELL,
                new BigDecimal("150"), new BigDecimal("140"), 100)); // +1000
        result.addTrade(createClosedTrade(5, BacktestTrade.TradeType.BUY,
                new BigDecimal("400"), new BigDecimal("395"), 100)); // -500

        metrics.calculateBasicMetrics(result);
        metrics.calculateAdvancedMetrics(result);

        // Проверка базовых метрик
        assertEquals(new BigDecimal("100000"), metrics.getInitialCapital());
        assertEquals(new BigDecimal("103000"), metrics.getFinalCapital());
        assertEquals(new BigDecimal("3000"), metrics.getTotalReturn());
        assertEquals(5, metrics.getTotalTrades());
        assertEquals(3, metrics.getWinningTrades());
        assertEquals(2, metrics.getLosingTrades());
        assertEquals(60.0, metrics.getWinRate());

        // Проверка расширенных метрик
        assertNotNull(metrics.getProfitFactor());
        assertTrue(metrics.getProfitFactor().compareTo(BigDecimal.ZERO) > 0);
        assertNotNull(metrics.getMaxDrawdown());
        assertNotNull(metrics.getMaxDrawdownPercent());
        assertNotNull(metrics.getSharpeRatio());

        // Проверка helper методов
        assertTrue(metrics.isProfitable());
        assertTrue(metrics.getWinLossRatio().compareTo(BigDecimal.ONE) > 0);
        assertEquals(100.0, metrics.getClosedTradesPercent());
    }

    // ========== Вспомогательные методы ==========

    /**
     * Создает результат бэктеста с заданным начальным капиталом
     */
    private BacktestResult createBacktestResult(BigDecimal initialCapital) {
        return new BacktestResult(
                "test-backtest-1",
                testInstrument,
                "TestStrategy",
                ZonedDateTime.now().minusDays(30),
                ZonedDateTime.now(),
                initialCapital
        );
    }

    /**
     * Создает закрытую сделку с заданными параметрами
     */
    private BacktestTrade createClosedTrade(int id, BacktestTrade.TradeType type,
                                           BigDecimal entryPrice, BigDecimal exitPrice,
                                           int quantity) {
        BacktestTrade trade = new BacktestTrade(
                id,
                testInstrument,
                type,
                entryPrice,
                ZonedDateTime.now().minusHours(2),
                quantity
        );
        trade.close(exitPrice, ZonedDateTime.now());
        return trade;
    }
}
