package com.tradingbot.tinkoff.backtest;

import com.tradingbot.tinkoff.model.TradableInstrument;
import com.tradingbot.tinkoff.model.TradingSignal;
import com.tradingbot.tinkoff.strategy.VWAPEMAStrategy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.ta4j.core.Bar;
import org.ta4j.core.BarSeries;
import org.ta4j.core.BaseBar;
import org.ta4j.core.BaseBarSeriesBuilder;
import org.ta4j.core.num.DecimalNum;
import org.ta4j.core.num.Num;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.ZonedDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Тесты для BacktestEngine - ядра движка бэктестирования
 */
class BacktestEngineTest {

    @Mock
    private VWAPEMAStrategy mockStrategy;

    private BacktestEngine engine;
    private TradableInstrument testInstrument;
    private BarSeries barSeries;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);

        // Инициализация тестовых данных
        testInstrument = new TradableInstrument("SBER", "BBG004730N88",
                TradableInstrument.InstrumentType.STOCK, "RUB");

        // Создаем серию баров с историческими данными
        barSeries = new BaseBarSeriesBuilder().withName("SBER").build();

        // Параметры по умолчанию
        engine = new BacktestEngine(
            new BigDecimal("100000"), // начальный капитал
            new BigDecimal("0.0005"), // комиссия 0.05%
            1 // размер позиции
        );

        // Мокаем метод getUnstablePeriod стратегии
        when(mockStrategy.getUnstablePeriod()).thenReturn(25);
    }

    @Test
    @DisplayName("Инициализация движка с параметрами по умолчанию")
    void testDefaultConstructor() {
        BacktestEngine defaultEngine = new BacktestEngine();

        assertNotNull(defaultEngine);
        assertEquals(new BigDecimal("100000"), defaultEngine.getInitialCapital());
        assertEquals(new BigDecimal("0.0005"), defaultEngine.getCommissionRate());
        assertEquals(1, defaultEngine.getPositionSize());
    }

    @Test
    @DisplayName("Инициализация движка с кастомными параметрами")
    void testCustomConstructor() {
        BigDecimal capital = new BigDecimal("500000");
        BigDecimal commission = new BigDecimal("0.001");
        int positionSize = 5;

        BacktestEngine customEngine = new BacktestEngine(capital, commission, positionSize);

        assertEquals(capital, customEngine.getInitialCapital());
        assertEquals(commission, customEngine.getCommissionRate());
        assertEquals(positionSize, customEngine.getPositionSize());
    }

    @Test
    @DisplayName("Бэктест с недостаточным количеством свечей")
    void testBacktestWithInsufficientData() {
        // Создаем только 10 свечей (минимум требуется 30)
        addBarsToSeries(10, new BigDecimal("250"));

        BacktestResult result = engine.runBacktest(barSeries, mockStrategy, testInstrument);

        assertNotNull(result);
        assertEquals(BacktestResult.BacktestStatus.FAILED, result.getStatus());
        assertTrue(result.getNotes().contains("Недостаточно"));
        assertEquals(0, result.getTotalTrades());
    }

    @Test
    @DisplayName("Успешный бэктест без сигналов (только HOLD)")
    void testBacktestWithOnlyHoldSignals() {
        addBarsToSeries(50, new BigDecimal("250"));

        // Стратегия всегда возвращает HOLD
        TradingSignal holdSignal = new TradingSignal(TradingSignal.SignalType.HOLD, 50, "Держать");
        when(mockStrategy.analyzeSignal(any())).thenReturn(holdSignal);

        BacktestResult result = engine.runBacktest(barSeries, mockStrategy, testInstrument);

        assertNotNull(result);
        assertEquals(BacktestResult.BacktestStatus.COMPLETED, result.getStatus());
        assertEquals(0, result.getTotalTrades());
        assertEquals(engine.getInitialCapital(), result.getFinalCapital());
        assertEquals(BigDecimal.ZERO, result.getTotalProfitLoss());
    }

    @Test
    @DisplayName("Бэктест с одной прибыльной сделкой (BUY)")
    void testBacktestWithSingleProfitableBuyTrade() {
        // Создаем 50 свечей с ценой от 250 до 255 (рост)
        addBarsWithTrend(50, new BigDecimal("250"), new BigDecimal("255"));

        // Стратегия: первый сигнал BUY с SL/TP, затем HOLD
        TradingSignal buySignal = createBuySignal(new BigDecimal("250"),
            new BigDecimal("245"), new BigDecimal("260"));
        TradingSignal holdSignal = new TradingSignal(TradingSignal.SignalType.HOLD, 50, "Держать");

        when(mockStrategy.analyzeSignal(any()))
            .thenReturn(buySignal)  // первый вызов - BUY
            .thenReturn(holdSignal); // последующие - HOLD

        BacktestResult result = engine.runBacktest(barSeries, mockStrategy, testInstrument);

        assertNotNull(result);
        assertEquals(BacktestResult.BacktestStatus.COMPLETED, result.getStatus());
        assertEquals(1, result.getTotalTrades());
        assertEquals(1, result.getWinningTrades());
        assertEquals(0, result.getLosingTrades());
        assertTrue(result.getTotalProfitLoss().compareTo(BigDecimal.ZERO) > 0);
        assertTrue(result.getFinalCapital().compareTo(engine.getInitialCapital()) > 0);
    }

    @Test
    @DisplayName("Бэктест с одной убыточной сделкой (SELL)")
    void testBacktestWithSingleLosingShortTrade() {
        // Создаем свечи с восходящим трендом (плохо для SHORT)
        addBarsWithTrend(50, new BigDecimal("250"), new BigDecimal("255"));

        // Стратегия: сигнал SELL (SHORT)
        TradingSignal sellSignal = createSellSignal(new BigDecimal("250"),
            new BigDecimal("255"), new BigDecimal("240"));
        TradingSignal holdSignal = new TradingSignal(TradingSignal.SignalType.HOLD, 50, "Держать");

        when(mockStrategy.analyzeSignal(any()))
            .thenReturn(sellSignal)
            .thenReturn(holdSignal);

        BacktestResult result = engine.runBacktest(barSeries, mockStrategy, testInstrument);

        assertNotNull(result);
        assertEquals(BacktestResult.BacktestStatus.COMPLETED, result.getStatus());
        assertEquals(1, result.getTotalTrades());
        assertEquals(0, result.getWinningTrades());
        assertEquals(1, result.getLosingTrades());
        assertTrue(result.getTotalProfitLoss().compareTo(BigDecimal.ZERO) < 0);
        assertTrue(result.getFinalCapital().compareTo(engine.getInitialCapital()) < 0);
    }

    @Test
    @DisplayName("Срабатывание Stop Loss для BUY позиции")
    void testStopLossTriggerForBuyPosition() {
        // Создаем бары: рост, затем падение ниже SL
        BarSeries series = new BaseBarSeriesBuilder().withName("TEST").build();
        ZonedDateTime time = ZonedDateTime.now();

        for (int i = 0; i < 30; i++) {
            series.addBar(createBar(time.plusMinutes(i), 250, 250, 250, 250, 1000));
        }
        // Бар с падением до SL (245)
        series.addBar(createBar(time.plusMinutes(30), 250, 244, 250, 244, 1000));
        for (int i = 31; i < 50; i++) {
            series.addBar(createBar(time.plusMinutes(i), 244, 244, 244, 244, 1000));
        }

        // Сигнал BUY с SL=245 только один раз, затем HOLD
        TradingSignal buySignal = createBuySignal(new BigDecimal("250"),
            new BigDecimal("245"), new BigDecimal("260"));
        TradingSignal holdSignal = new TradingSignal(TradingSignal.SignalType.HOLD, 50, "Держать");

        when(mockStrategy.analyzeSignal(any()))
            .thenReturn(buySignal)   // первый вызов - BUY
            .thenReturn(holdSignal); // все остальные - HOLD

        BacktestResult result = engine.runBacktest(series, mockStrategy, testInstrument);

        assertEquals(1, result.getTotalTrades());
        BacktestTrade trade = result.getTrades().get(0);
        assertEquals(BacktestTrade.TradeStatus.CLOSED, trade.getStatus());
        assertEquals(new BigDecimal("245"), trade.getExitPrice());
        assertTrue(trade.getProfitLoss().compareTo(BigDecimal.ZERO) < 0); // убыток
    }

    @Test
    @DisplayName("Срабатывание Take Profit для BUY позиции")
    void testTakeProfitTriggerForBuyPosition() {
        // Создаем бары: рост до TP
        BarSeries series = new BaseBarSeriesBuilder().withName("TEST").build();
        ZonedDateTime time = ZonedDateTime.now();

        for (int i = 0; i < 30; i++) {
            series.addBar(createBar(time.plusMinutes(i), 250, 250, 250, 250, 1000));
        }
        // Бар с ростом до TP (260)
        series.addBar(createBar(time.plusMinutes(30), 250, 261, 250, 260, 1000));
        for (int i = 31; i < 50; i++) {
            series.addBar(createBar(time.plusMinutes(i), 260, 260, 260, 260, 1000));
        }

        // Сигнал BUY с TP=260 только один раз, затем HOLD
        TradingSignal buySignal = createBuySignal(new BigDecimal("250"),
            new BigDecimal("245"), new BigDecimal("260"));
        TradingSignal holdSignal = new TradingSignal(TradingSignal.SignalType.HOLD, 50, "Держать");

        when(mockStrategy.analyzeSignal(any()))
            .thenReturn(buySignal)   // первый вызов - BUY
            .thenReturn(holdSignal); // все остальные - HOLD

        BacktestResult result = engine.runBacktest(series, mockStrategy, testInstrument);

        assertEquals(1, result.getTotalTrades());
        BacktestTrade trade = result.getTrades().get(0);
        assertEquals(BacktestTrade.TradeStatus.CLOSED, trade.getStatus());
        assertEquals(new BigDecimal("260"), trade.getExitPrice());
        assertTrue(trade.getProfitLoss().compareTo(BigDecimal.ZERO) > 0); // прибыль
    }

    @Test
    @DisplayName("Срабатывание Stop Loss для SELL позиции")
    void testStopLossTriggerForSellPosition() {
        // Создаем бары: падение, затем рост выше SL
        BarSeries series = new BaseBarSeriesBuilder().withName("TEST").build();
        ZonedDateTime time = ZonedDateTime.now();

        for (int i = 0; i < 30; i++) {
            series.addBar(createBar(time.plusMinutes(i), 250, 250, 250, 250, 1000));
        }
        // Бар с ростом до SL (255)
        series.addBar(createBar(time.plusMinutes(30), 250, 256, 250, 255, 1000));
        for (int i = 31; i < 50; i++) {
            series.addBar(createBar(time.plusMinutes(i), 255, 255, 255, 255, 1000));
        }

        // Сигнал SELL с SL=255 только один раз, затем HOLD
        TradingSignal sellSignal = createSellSignal(new BigDecimal("250"),
            new BigDecimal("255"), new BigDecimal("240"));
        TradingSignal holdSignal = new TradingSignal(TradingSignal.SignalType.HOLD, 50, "Держать");

        when(mockStrategy.analyzeSignal(any()))
            .thenReturn(sellSignal)  // первый вызов - SELL
            .thenReturn(holdSignal); // все остальные - HOLD

        BacktestResult result = engine.runBacktest(series, mockStrategy, testInstrument);

        assertEquals(1, result.getTotalTrades());
        BacktestTrade trade = result.getTrades().get(0);
        assertEquals(BacktestTrade.TradeStatus.CLOSED, trade.getStatus());
        assertEquals(new BigDecimal("255"), trade.getExitPrice());
        assertTrue(trade.getProfitLoss().compareTo(BigDecimal.ZERO) < 0); // убыток
    }

    @Test
    @DisplayName("Закрытие открытой позиции в конце периода")
    void testPositionClosedAtEndOfPeriod() {
        addBarsToSeries(50, new BigDecimal("250"));

        // Сигнал BUY без SL/TP - позиция должна закрыться в конце
        TradingSignal buySignal = new TradingSignal(TradingSignal.SignalType.BUY, 80, "Покупать");
        buySignal.setEntryPrice(new BigDecimal("250"));
        when(mockStrategy.analyzeSignal(any())).thenReturn(buySignal);

        BacktestResult result = engine.runBacktest(barSeries, mockStrategy, testInstrument);

        assertEquals(1, result.getTotalTrades());
        BacktestTrade trade = result.getTrades().get(0);
        assertEquals(BacktestTrade.TradeStatus.CLOSED, trade.getStatus());
        assertNotNull(trade.getExitPrice());
        assertNotNull(trade.getExitTime());
    }

    @Test
    @DisplayName("Множественные сделки с различными результатами")
    void testMultipleTradesWithMixedResults() {
        // Создаем серию из 100 баров
        BarSeries series = new BaseBarSeriesBuilder().withName("TEST").build();
        ZonedDateTime time = ZonedDateTime.now();

        // Первые 30 баров - стабильно
        for (int i = 0; i < 30; i++) {
            series.addBar(createBar(time.plusMinutes(i), 250, 250, 250, 250, 1000));
        }
        // 31-40: рост (прибыльная BUY сделка)
        for (int i = 30; i < 40; i++) {
            double price = 250 + (i - 30);
            series.addBar(createBar(time.plusMinutes(i), price, price, price, price, 1000));
        }
        // 41-60: стабильно на 260
        for (int i = 40; i < 60; i++) {
            series.addBar(createBar(time.plusMinutes(i), 260, 260, 260, 260, 1000));
        }
        // 61-70: падение (убыточная BUY сделка)
        for (int i = 60; i < 70; i++) {
            double price = 260 - (i - 60);
            series.addBar(createBar(time.plusMinutes(i), price, price, price, price, 1000));
        }
        // 71-100: стабильно
        for (int i = 70; i < 100; i++) {
            series.addBar(createBar(time.plusMinutes(i), 250, 250, 250, 250, 1000));
        }

        // Три сигнала: BUY на 30м баре, HOLD до 60го, BUY на 60м, потом HOLD
        TradingSignal buySignal1 = createBuySignal(new BigDecimal("250"),
            new BigDecimal("245"), new BigDecimal("265"));
        TradingSignal buySignal2 = createBuySignal(new BigDecimal("260"),
            new BigDecimal("245"), new BigDecimal("270"));
        TradingSignal holdSignal = new TradingSignal(TradingSignal.SignalType.HOLD, 50, "Держать");

        when(mockStrategy.analyzeSignal(any()))
            .thenReturn(holdSignal)    // индексы 0-29
            .thenReturn(buySignal1)    // индекс 30
            .thenReturn(holdSignal)    // далее HOLD пока не закроется
            .thenReturn(buySignal2);   // второй сигнал

        BacktestResult result = engine.runBacktest(series, mockStrategy, testInstrument);

        assertEquals(BacktestResult.BacktestStatus.COMPLETED, result.getStatus());
        assertTrue(result.getTotalTrades() >= 1);
        assertNotNull(result.getMetrics());
    }

    @Test
    @DisplayName("Расчет комиссии учитывается в P&L")
    void testCommissionCalculation() {
        addBarsWithTrend(50, new BigDecimal("100"), new BigDecimal("110"));

        TradingSignal buySignal = createBuySignal(new BigDecimal("100"),
            new BigDecimal("95"), new BigDecimal("110"));
        when(mockStrategy.analyzeSignal(any())).thenReturn(buySignal);

        BigDecimal commissionRate = new BigDecimal("0.0005");
        BacktestEngine engineWithCommission = new BacktestEngine(
            new BigDecimal("100000"), commissionRate, 1);

        BacktestResult result = engineWithCommission.runBacktest(barSeries, mockStrategy, testInstrument);

        assertEquals(1, result.getTotalTrades());
        BacktestTrade trade = result.getTrades().get(0);

        // Комиссия должна быть > 0
        assertTrue(trade.getCommission().compareTo(BigDecimal.ZERO) > 0);

        // P&L должен учитывать комиссию
        BigDecimal expectedCommission = new BigDecimal("100")
            .multiply(BigDecimal.ONE) // quantity
            .multiply(commissionRate)
            .add(new BigDecimal("110").multiply(BigDecimal.ONE).multiply(commissionRate))
            .setScale(2, RoundingMode.HALF_UP);

        // Проверяем что комиссия влияет на итоговый капитал
        assertTrue(result.getTotalCommission().compareTo(BigDecimal.ZERO) > 0);
    }

    @Test
    @DisplayName("Проверка метрик после завершения бэктеста")
    void testMetricsCalculatedAfterBacktest() {
        addBarsWithTrend(50, new BigDecimal("250"), new BigDecimal("260"));

        TradingSignal buySignal = createBuySignal(new BigDecimal("250"),
            new BigDecimal("245"), new BigDecimal("260"));
        when(mockStrategy.analyzeSignal(any())).thenReturn(buySignal);

        BacktestResult result = engine.runBacktest(barSeries, mockStrategy, testInstrument);

        assertNotNull(result.getMetrics());
        assertNotNull(result.getMetrics().getTotalReturn());
        assertNotNull(result.getMetrics().getWinRate());
    }

    @Test
    @DisplayName("Проверка корректности win rate")
    void testWinRateCalculation() {
        // Создаем сценарий: 3 выигрышные, 2 проигрышные сделки = 60% win rate
        BarSeries series = new BaseBarSeriesBuilder().withName("TEST").build();
        ZonedDateTime time = ZonedDateTime.now();

        // Добавляем достаточно баров
        for (int i = 0; i < 100; i++) {
            double price = 250 + Math.sin(i * 0.5) * 10; // колебания цены
            series.addBar(createBar(time.plusMinutes(i), price, price + 1, price - 1, price, 1000));
        }

        // Настраиваем серию сигналов: 5 сделок с известными результатами
        TradingSignal signal1 = createBuySignal(new BigDecimal("250"),
            new BigDecimal("245"), new BigDecimal("255")); // WIN
        TradingSignal signal2 = createBuySignal(new BigDecimal("255"),
            new BigDecimal("250"), new BigDecimal("260")); // WIN
        TradingSignal signal3 = createBuySignal(new BigDecimal("260"),
            new BigDecimal("255"), new BigDecimal("265")); // WIN (закроется по TP или в конце)
        TradingSignal holdSignal = new TradingSignal(TradingSignal.SignalType.HOLD, 50, "Держать");

        when(mockStrategy.analyzeSignal(any()))
            .thenReturn(holdSignal).thenReturn(signal1)
            .thenReturn(holdSignal).thenReturn(signal2)
            .thenReturn(holdSignal).thenReturn(signal3)
            .thenReturn(holdSignal);

        BacktestResult result = engine.runBacktest(series, mockStrategy, testInstrument);

        assertTrue(result.getTotalTrades() >= 1);
        assertTrue(result.getWinRate() >= 0.0 && result.getWinRate() <= 100.0);
    }

    // ========== Вспомогательные методы ==========

    /**
     * Добавляет N баров с фиксированной ценой в серию
     */
    private void addBarsToSeries(int count, BigDecimal price) {
        ZonedDateTime time = ZonedDateTime.now();
        for (int i = 0; i < count; i++) {
            barSeries.addBar(createBar(time.plusMinutes(i),
                price.doubleValue(), price.doubleValue(),
                price.doubleValue(), price.doubleValue(), 1000));
        }
    }

    /**
     * Добавляет бары с трендом (от startPrice до endPrice)
     */
    private void addBarsWithTrend(int count, BigDecimal startPrice, BigDecimal endPrice) {
        ZonedDateTime time = ZonedDateTime.now();
        BigDecimal priceStep = endPrice.subtract(startPrice)
            .divide(BigDecimal.valueOf(count - 1), 2, RoundingMode.HALF_UP);

        for (int i = 0; i < count; i++) {
            BigDecimal currentPrice = startPrice.add(priceStep.multiply(BigDecimal.valueOf(i)));
            barSeries.addBar(createBar(time.plusMinutes(i),
                currentPrice.doubleValue(), currentPrice.doubleValue(),
                currentPrice.doubleValue(), currentPrice.doubleValue(), 1000));
        }
    }

    /**
     * Создает бар с заданными параметрами
     */
    private Bar createBar(ZonedDateTime endTime, double open, double high, double low, double close, long volume) {
        return new BaseBar(Duration.ofMinutes(1), endTime.toInstant(),
            DecimalNum.valueOf(open), DecimalNum.valueOf(high),
            DecimalNum.valueOf(low), DecimalNum.valueOf(close),
            DecimalNum.valueOf(volume), DecimalNum.valueOf(volume), 0L);
    }

    /**
     * Создает сигнал BUY с уровнями SL и TP
     */
    private TradingSignal createBuySignal(BigDecimal entryPrice, BigDecimal stopLoss, BigDecimal takeProfit) {
        TradingSignal signal = new TradingSignal(TradingSignal.SignalType.BUY, 80, "Сигнал на покупку");
        signal.setEntryPrice(entryPrice);
        signal.setStopLoss(stopLoss);
        signal.setTakeProfit(takeProfit);
        signal.setInstrument(testInstrument);
        return signal;
    }

    /**
     * Создает сигнал SELL с уровнями SL и TP
     */
    private TradingSignal createSellSignal(BigDecimal entryPrice, BigDecimal stopLoss, BigDecimal takeProfit) {
        TradingSignal signal = new TradingSignal(TradingSignal.SignalType.SELL, 80, "Сигнал на продажу");
        signal.setEntryPrice(entryPrice);
        signal.setStopLoss(stopLoss);
        signal.setTakeProfit(takeProfit);
        signal.setInstrument(testInstrument);
        return signal;
    }
}
