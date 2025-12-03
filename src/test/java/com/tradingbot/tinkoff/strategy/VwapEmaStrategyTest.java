package com.tradingbot.tinkoff.strategy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.tinkoff.piapi.contract.v1.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Comprehensive tests for VWAPEMAStrategy
 * Tests signal generation, scoring system, edge cases, and parameter validation
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("VWAPEMA Strategy Tests")
public class VwapEmaStrategyTest {

    private VWAPEMAStrategy strategy;
    private StrategyConfig config;

    @BeforeEach
    void setUp() {
        config = StrategyConfig.builder()
                .vwapPeriod(20)
                .emaFastPeriod(9)
                .emaSlowPeriod(21)
                .atrPeriod(14)
                .minSignalScore(70)
                .build();

        strategy = new VWAPEMAStrategy(config);
    }

    @Test
    @DisplayName("Should initialize with valid configuration")
    void shouldInitializeWithValidConfiguration() {
        assertNotNull(strategy);
        assertEquals(20, strategy.getVwapPeriod());
        assertEquals(9, strategy.getEmaFastPeriod());
        assertEquals(21, strategy.getEmaSlowPeriod());
        assertEquals(14, strategy.getAtrPeriod());
        assertEquals(70, strategy.getMinSignalScore());
    }

    @Test
    @DisplayName("Should handle empty candle list gracefully")
    void shouldHandleEmptyCandleListGracefully() {
        // Given
        List<HistoricCandle> emptyCandles = Collections.emptyList();

        // When
        TradingSignal signal = strategy.generateSignal(emptyCandles);

        // Then
        assertNotNull(signal);
        assertEquals(TradingSignal.SignalType.HOLD, signal.getSignalType());
        assertEquals(0, signal.getScore());
        assertTrue(signal.getConfidence() >= 0 && signal.getConfidence() <= 1);
        assertNotNull(signal.getTimestamp());
        assertNotNull(signal.getReason());
    }

    @Test
    @DisplayName("Should handle insufficient data gracefully")
    void shouldHandleInsufficientDataGracefully() {
        // Given - less data than VWAP period
        List<HistoricCandle> insufficientCandles = createTestCandles(10);

        // When
        TradingSignal signal = strategy.generateSignal(insufficientCandles);

        // Then
        assertNotNull(signal);
        assertEquals(TradingSignal.SignalType.HOLD, signal.getSignalType());
        assertEquals(0, signal.getScore());
        assertTrue(signal.getReason().contains("Insufficient data"));
    }

    @Test
    @DisplayName("Should generate BUY signal on strong uptrend")
    void shouldGenerateBuySignalOnStrongUptrend() {
        // Given - create a strong uptrend
        List<HistoricCandle> uptrendCandles = createUptrendCandles(50);

        // When
        TradingSignal signal = strategy.generateSignal(uptrendCandles);

        // Then
        assertNotNull(signal);
        assertEquals(TradingSignal.SignalType.BUY, signal.getSignalType());
        assertTrue(signal.getScore() >= strategy.getMinSignalScore());
        assertTrue(signal.getConfidence() > 0.5);
        assertTrue(signal.getReason().toLowerCase().contains("buy") ||
                  signal.getReason().toLowerCase().contains("uptrend"));
    }

    @Test
    @DisplayName("Should generate SELL signal on strong downtrend")
    void shouldGenerateSellSignalOnStrongDowntrend() {
        // Given - create a strong downtrend
        List<HistoricCandle> downtrendCandles = createDowntrendCandles(50);

        // When
        TradingSignal signal = strategy.generateSignal(downtrendCandles);

        // Then
        assertNotNull(signal);
        assertEquals(TradingSignal.SignalType.SELL, signal.getSignalType());
        assertTrue(signal.getScore() >= strategy.getMinSignalScore());
        assertTrue(signal.getConfidence() > 0.5);
        assertTrue(signal.getReason().toLowerCase().contains("sell") ||
                  signal.getReason().toLowerCase().contains("downtrend"));
    }

    @Test
    @DisplayName("Should generate HOLD signal on sideways market")
    void shouldGenerateHoldSignalOnSidewaysMarket() {
        // Given - create sideways/ranging market
        List<HistoricCandle> sidewaysCandles = createSidewaysCandles(50);

        // When
        TradingSignal signal = strategy.generateSignal(sidewaysCandles);

        // Then
        assertNotNull(signal);
        assertEquals(TradingSignal.SignalType.HOLD, signal.getSignalType());
        assertTrue(signal.getScore() < strategy.getMinSignalScore());
        assertTrue(signal.getReason().toLowerCase().contains("hold") ||
                  signal.getReason().toLowerCase().contains("sideways"));
    }

    @Test
    @DisplayName("Should maintain scoring system within 0-100 range")
    void shouldMaintainScoringSystemRange() {
        // Given - different market conditions
        List<HistoricCandle> uptrendCandles = createUptrendCandles(50);
        List<HistoricCandle> downtrendCandles = createDowntrendCandles(50);
        List<HistoricCandle> sidewaysCandles = createSidewaysCandles(50);

        // When
        TradingSignal uptrendSignal = strategy.generateSignal(uptrendCandles);
        TradingSignal downtrendSignal = strategy.generateSignal(downtrendCandles);
        TradingSignal sidewaysSignal = strategy.generateSignal(sidewaysCandles);

        // Then
        assertTrue(uptrendSignal.getScore() >= 0 && uptrendSignal.getScore() <= 100);
        assertTrue(downtrendSignal.getScore() >= 0 && downtrendSignal.getScore() <= 100);
        assertTrue(sidewaysSignal.getScore() >= 0 && sidewaysSignal.getScore() <= 100);
    }

    @Test
    @DisplayName("Should handle price spikes and anomalies")
    void shouldHandlePriceSpikesAndAnomalies() {
        // Given - normal trend with sudden price spike
        List<HistoricCandle> candles = createUptrendCandles(45);
        candles.addAll(createPriceSikeCandles(5));

        // When
        TradingSignal signal = strategy.generateSignal(candles);

        // Then
        assertNotNull(signal);
        // Should not crash and should produce a reasonable signal
        assertTrue(signal.getScore() >= 0 && signal.getScore() <= 100);
        assertNotNull(signal.getSignalType());
        assertFalse(signal.getReason().isEmpty());
    }

    @Test
    @DisplayName("Should validate strategy configuration parameters")
    void shouldValidateConfigurationParameters() {
        // Test invalid configurations
        assertThrows(IllegalArgumentException.class, () ->
            new VWAPEMAStrategy(StrategyConfig.builder()
                    .vwapPeriod(0)
                    .build()));

        assertThrows(IllegalArgumentException.class, () ->
            new VWAPEMAStrategy(StrategyConfig.builder()
                    .emaFastPeriod(0)
                    .build()));

        assertThrows(IllegalArgumentException.class, () ->
            new VWAPEMAStrategy(StrategyConfig.builder()
                    .emaSlowPeriod(0)
                    .build()));

        assertThrows(IllegalArgumentException.class, () ->
            new VWAPEMAStrategy(StrategyConfig.builder()
                    .atrPeriod(0)
                    .build()));

        assertThrows(IllegalArgumentException.class, () ->
            new VWAPEMAStrategy(StrategyConfig.builder()
                    .minSignalScore(-1)
                    .build()));

        assertThrows(IllegalArgumentException.class, () ->
            new VWAPEMAStrategy(StrategyConfig.builder()
                    .minSignalScore(101)
                    .build()));
    }

    @Test
    @DisplayName("Should handle zero and negative prices gracefully")
    void shouldHandleZeroAndNegativePrices() {
        // Given - candles with zero prices
        List<HistoricCandle> candlesWithZeros = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            candlesWithZeros.add(createCandle(100.0, 100.0, 100.0, 0.0, i * 1000L));
        }

        // When
        TradingSignal signal = strategy.generateSignal(candlesWithZeros);

        // Then
        assertNotNull(signal);
        assertEquals(TradingSignal.SignalType.HOLD, signal.getSignalType());
        assertTrue(signal.getReason().toLowerCase().contains("invalid") ||
                  signal.getReason().toLowerCase().contains("zero"));
    }

    @Test
    @DisplayName("Should handle very high prices")
    void shouldHandleVeryHighPrices() {
        // Given - candles with very high prices
        List<HistoricCandle> highPriceCandles = createTestCandles(30);
        highPriceCandles.replaceAll(candle -> createCandle(
            1000000.0, // high close price
            1100000.0, // high price
            900000.0,  // low price
            1050000.0, // open price
            System.currentTimeMillis() - (30 - highPriceCandles.indexOf(candle)) * 1000L
        ));

        // When
        TradingSignal signal = strategy.generateSignal(highPriceCandles);

        // Then
        assertNotNull(signal);
        assertTrue(signal.getScore() >= 0 && signal.getScore() <= 100);
        assertNotNull(signal.getSignalType());
    }

    @Test
    @DisplayName("Should maintain consistency in signal generation")
    void shouldMaintainConsistencyInSignalGeneration() {
        // Given
        List<HistoricCandle> testCandles = createUptrendCandles(50);

        // When - generate signal multiple times with same data
        TradingSignal signal1 = strategy.generateSignal(testCandles);
        TradingSignal signal2 = strategy.generateSignal(testCandles);
        TradingSignal signal3 = strategy.generateSignal(testCandles);

        // Then - should be consistent
        assertEquals(signal1.getSignalType(), signal2.getSignalType());
        assertEquals(signal2.getSignalType(), signal3.getSignalType());

        // Scores should be very close (allowing for small floating point differences)
        assertEquals(signal1.getScore(), signal2.getScore(), 0.1);
        assertEquals(signal2.getScore(), signal3.getScore(), 0.1);
    }

    @Test
    @DisplayName("Should respect minimum signal score threshold")
    void shouldRespectMinimumSignalScoreThreshold() {
        // Given - weak trend candles
        List<HistoricCandle> weakTrendCandles = createWeakTrendCandles(50);

        // When
        TradingSignal signal = strategy.generateSignal(weakTrendCandles);

        // Then
        assertNotNull(signal);
        // For weak trends, should either be HOLD or have score below minimum
        if (signal.getSignalType() != TradingSignal.SignalType.HOLD) {
            assertTrue(signal.getScore() >= strategy.getMinSignalScore());
        }
    }

    // Helper methods for creating test data

    private List<HistoricCandle> createTestCandles(int count) {
        List<HistoricCandle> candles = new ArrayList<>();
        long now = System.currentTimeMillis();

        for (int i = 0; i < count; i++) {
            double price = 100.0 + (i % 10); // Simple price variation
            candles.add(createCandle(
                price,        // close
                price + 1.0,  // high
                price - 1.0,  // low
                price,        // open
                now - (count - i) * 1000L
            ));
        }

        return candles;
    }

    private List<HistoricCandle> createUptrendCandles(int count) {
        List<HistoricCandle> candles = new ArrayList<>();
        long now = System.currentTimeMillis();
        double basePrice = 100.0;

        for (int i = 0; i < count; i++) {
            double trendPrice = basePrice + (i * 0.5); // Gradual uptrend
            double noise = (Math.random() - 0.5) * 2; // Small random noise

            candles.add(createCandle(
                trendPrice + noise,           // close
                trendPrice + noise + 1.0,     // high
                trendPrice + noise - 0.5,     // low
                trendPrice + noise - 0.3,     // open
                now - (count - i) * 1000L
            ));
        }

        return candles;
    }

    private List<HistoricCandle> createDowntrendCandles(int count) {
        List<HistoricCandle> candles = new ArrayList<>();
        long now = System.currentTimeMillis();
        double basePrice = 200.0;

        for (int i = 0; i < count; i++) {
            double trendPrice = basePrice - (i * 0.3); // Gradual downtrend
            double noise = (Math.random() - 0.5) * 2; // Small random noise

            candles.add(createCandle(
                trendPrice + noise,           // close
                trendPrice + noise + 0.5,     // high
                trendPrice + noise - 1.0,     // low
                trendPrice + noise + 0.3,     // open
                now - (count - i) * 1000L
            ));
        }

        return candles;
    }

    private List<HistoricCandle> createSidewaysCandles(int count) {
        List<HistoricCandle> candles = new ArrayList<>();
        long now = System.currentTimeMillis();
        double centerPrice = 150.0;

        for (int i = 0; i < count; i++) {
            double noise = (Math.random() - 0.5) * 10; // Random noise around center
            double price = centerPrice + noise;

            candles.add(createCandle(
                price,
                price + 2.0,
                price - 2.0,
                price + (Math.random() - 0.5) * 4,
                now - (count - i) * 1000L
            ));
        }

        return candles;
    }

    private List<HistoricCandle> createWeakTrendCandles(int count) {
        List<HistoricCandle> candles = new ArrayList<>();
        long now = System.currentTimeMillis();
        double basePrice = 100.0;

        for (int i = 0; i < count; i++) {
            double trendPrice = basePrice + (i * 0.05); // Very weak uptrend
            double noise = (Math.random() - 0.5) * 5; // Larger noise

            candles.add(createCandle(
                trendPrice + noise,
                trendPrice + noise + 1.5,
                trendPrice + noise - 1.5,
                trendPrice + noise + (Math.random() - 0.5),
                now - (count - i) * 1000L
            ));
        }

        return candles;
    }

    private List<HistoricCandle> createPriceSikeCandles(int count) {
        List<HistoricCandle> candles = new ArrayList<>();
        long now = System.currentTimeMillis();

        for (int i = 0; i < count; i++) {
            // Create dramatic price spikes
            double spikeMultiplier = (i % 2 == 0) ? 2.0 : 0.5;
            double price = 100.0 * spikeMultiplier;

            candles.add(createCandle(
                price,
                price * 1.1,
                price * 0.9,
                price,
                now - (count - i) * 1000L
            ));
        }

        return candles;
    }

    private HistoricCandle createCandle(double close, double high, double low, double open, long time) {
        return HistoricCandle.newBuilder()
                .setOpen(moneyValue(open))
                .setHigh(moneyValue(high))
                .setLow(moneyValue(low))
                .setClose(moneyValue(close))
                .setVolume(1000L)
                .setTime(timestamp(time))
                .setIsComplete(true)
                .build();
    }

    private MoneyValue moneyValue(double value) {
        long units = (long) value;
        int nano = (int) ((value - units) * 1_000_000_000);
        return MoneyValue.newBuilder()
                .setUnits(units)
                .setNano(nano)
                .setCurrency("RUB")
                .build();
    }

    private com.google.protobuf.Timestamp timestamp(long millis) {
        return com.google.protobuf.Timestamp.newBuilder()
                .setSeconds(millis / 1000)
                .setNanos((int) ((millis % 1000) * 1_000_000))
                .build();
    }
}