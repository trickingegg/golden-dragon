package com.tradingbot.tinkoff.risk;

import com.tradingbot.tinkoff.model.PositionInfo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Comprehensive tests for RiskManager
 * Tests position sizing, risk limits, edge cases, and validation
 */
@DisplayName("Risk Manager Tests")
public class RiskManagerTest {

    private RiskManager riskManager;
    private static final BigDecimal DEFAULT_CAPITAL = BigDecimal.valueOf(1000000); // 1M RUB
    private static final BigDecimal DEFAULT_RISK_PERCENTAGE = BigDecimal.valueOf(1.0); // 1%
    private static final BigDecimal DEFAULT_MAX_RISK_PERCENTAGE = BigDecimal.valueOf(5.0); // 5%
    private static final BigDecimal DEFAULT_MIN_POSITION_SIZE = BigDecimal.valueOf(1000);
    private static final BigDecimal DEFAULT_MAX_POSITION_PERCENTAGE = BigDecimal.valueOf(50.0); // 50%
    private static final BigDecimal DEFAULT_RISK_REWARD_RATIO = BigDecimal.valueOf(2.0);

    @BeforeEach
    void setUp() {
        riskManager = new RiskManager(
                DEFAULT_CAPITAL,
                DEFAULT_RISK_PERCENTAGE,
                DEFAULT_MAX_RISK_PERCENTAGE,
                DEFAULT_MIN_POSITION_SIZE,
                DEFAULT_MAX_POSITION_PERCENTAGE,
                DEFAULT_RISK_REWARD_RATIO
        );
    }

    @Test
    @DisplayName("Should calculate correct position size based on risk parameters")
    void shouldCalculateCorrectPositionSize() {
        // Given
        BigDecimal entryPrice = BigDecimal.valueOf(1000.0);
        BigDecimal stopLossPrice = BigDecimal.valueOf(990.0); // 10 point risk
        BigDecimal expectedRiskAmount = DEFAULT_CAPITAL.multiply(DEFAULT_RISK_PERCENTAGE)
                .divide(BigDecimal.valueOf(100), 8, RoundingMode.HALF_UP); // 10,000 RUB
        BigDecimal expectedPositionSize = expectedRiskAmount
                .divide(entryPrice.subtract(stopLossPrice), 0, RoundingMode.HALF_DOWN); // 1000 shares

        // When
        BigDecimal positionSize = riskManager.calculatePositionSize(entryPrice, stopLossPrice);

        // Then
        assertEquals(expectedPositionSize, positionSize);
        assertTrue(positionSize.compareTo(BigDecimal.ZERO) > 0);
    }

    @Test
    @DisplayName("Should respect maximum risk per trade")
    void shouldRespectMaximumRiskPerTrade() {
        // Given - High volatility trade that would exceed max risk
        BigDecimal entryPrice = BigDecimal.valueOf(1000.0);
        BigDecimal stopLossPrice = BigDecimal.valueOf(900.0); // 100 point risk (10%)

        // When
        BigDecimal positionSize = riskManager.calculatePositionSize(entryPrice, stopLossPrice);
        BigDecimal actualRiskAmount = entryPrice.subtract(stopLossPrice).multiply(positionSize);

        // Then
        BigDecimal maxRiskAmount = DEFAULT_CAPITAL.multiply(DEFAULT_MAX_RISK_PERCENTAGE)
                .divide(BigDecimal.valueOf(100), 8, RoundingMode.HALF_UP);
        assertTrue(actualRiskAmount.compareTo(maxRiskAmount) <= 0);
    }

    @Test
    @DisplayName("Should respect minimum position size")
    void shouldRespectMinimumPositionSize() {
        // Given - Very small risk trade
        BigDecimal entryPrice = BigDecimal.valueOf(1000.0);
        BigDecimal stopLossPrice = BigDecimal.valueOf(999.9); // 0.1 point risk

        // When
        BigDecimal positionSize = riskManager.calculatePositionSize(entryPrice, stopLossPrice);

        // Then
        assertTrue(positionSize.compareTo(DEFAULT_MIN_POSITION_SIZE) >= 0);
    }

    @Test
    @DisplayName("Should respect maximum position percentage")
    void shouldRespectMaximumPositionPercentage() {
        // Given - Calculate position size that would exceed max percentage
        BigDecimal entryPrice = BigDecimal.valueOf(10.0); // Very cheap stock
        BigDecimal stopLossPrice = BigDecimal.valueOf(9.0); // 1 point risk (10%)

        // When
        BigDecimal positionSize = riskManager.calculatePositionSize(entryPrice, stopLossPrice);
        BigDecimal positionValue = entryPrice.multiply(positionSize);

        // Then
        BigDecimal maxPositionValue = DEFAULT_CAPITAL.multiply(DEFAULT_MAX_POSITION_PERCENTAGE)
                .divide(BigDecimal.valueOf(100), 8, RoundingMode.HALF_UP);
        assertTrue(positionValue.compareTo(maxPositionValue) <= 0);
    }

    @Test
    @DisplayName("Should validate risk/reward ratio")
    void shouldValidateRiskRewardRatio() {
        // Given
        BigDecimal entryPrice = BigDecimal.valueOf(1000.0);
        BigDecimal stopLossPrice = BigDecimal.valueOf(990.0); // 10 point risk

        // When/Then - Valid take profit (2:1 ratio)
        BigDecimal validTakeProfit = BigDecimal.valueOf(1020.0); // 20 point profit (2:1)
        assertTrue(riskManager.validateRiskRewardRatio(entryPrice, stopLossPrice, validTakeProfit));

        // When/Then - Invalid take profit (1:1 ratio)
        BigDecimal invalidTakeProfit = BigDecimal.valueOf(1000.0); // 0 point profit
        assertFalse(riskManager.validateRiskRewardRatio(entryPrice, stopLossPrice, invalidTakeProfit));

        // When/Then - Invalid take profit (0.5:1 ratio)
        BigDecimal veryInvalidTakeProfit = BigDecimal.valueOf(995.0); // 5 point profit
        assertFalse(riskManager.validateRiskRewardRatio(entryPrice, stopLossPrice, veryInvalidTakeProfit));
    }

    @Test
    @DisplayName("Should handle zero volatility gracefully")
    void shouldHandleZeroVolatility() {
        // Given - Entry price equals stop loss price (zero risk per share)
        BigDecimal entryPrice = BigDecimal.valueOf(1000.0);
        BigDecimal stopLossPrice = BigDecimal.valueOf(1000.0);

        // When
        BigDecimal positionSize = riskManager.calculatePositionSize(entryPrice, stopLossPrice);

        // Then
        assertEquals(BigDecimal.ZERO, positionSize);
    }

    @Test
    @DisplayName("Should handle insufficient capital gracefully")
    void shouldHandleInsufficientCapital() {
        // Given - Very low capital scenario
        RiskManager lowCapitalRiskManager = new RiskManager(
                BigDecimal.valueOf(100), // Only 100 RUB
                DEFAULT_RISK_PERCENTAGE,
                DEFAULT_MAX_RISK_PERCENTAGE,
                DEFAULT_MIN_POSITION_SIZE,
                DEFAULT_MAX_POSITION_PERCENTAGE,
                DEFAULT_RISK_REWARD_RATIO
        );

        BigDecimal entryPrice = BigDecimal.valueOf(1000.0);
        BigDecimal stopLossPrice = BigDecimal.valueOf(990.0);

        // When
        BigDecimal positionSize = lowCapitalRiskManager.calculatePositionSize(entryPrice, stopLossPrice);

        // Then
        assertEquals(BigDecimal.ZERO, positionSize);
    }

    @Test
    @DisplayName("Should handle negative stop loss (invalid input)")
    void shouldHandleNegativeStopLoss() {
        // Given - Stop loss higher than entry price (invalid for long position)
        BigDecimal entryPrice = BigDecimal.valueOf(1000.0);
        BigDecimal stopLossPrice = BigDecimal.valueOf(1100.0);

        // When
        BigDecimal positionSize = riskManager.calculatePositionSize(entryPrice, stopLossPrice);

        // Then
        assertEquals(BigDecimal.ZERO, positionSize);
    }

    @Test
    @DisplayName("Should validate position against existing positions")
    void shouldValidatePositionAgainstExistingPositions() {
        // Given - Existing positions
        PositionInfo existingPosition1 = createPositionInfo("AAPL", BigDecimal.valueOf(500000), 50000);
        PositionInfo existingPosition2 = createPositionInfo("GOOGL", BigDecimal.valueOf(300000), 45000);

        // When/Then - Valid new position
        PositionInfo newPosition = createPositionInfo("MSFT", BigDecimal.valueOf(100000), 10000);
        assertTrue(riskManager.validatePositionExposure(newPosition,
                java.util.Arrays.asList(existingPosition1, existingPosition2)));

        // When/Then - Invalid new position (exceeds exposure limit)
        PositionInfo largePosition = createPositionInfo("AMZN", BigDecimal.valueOf(800000), 400000);
        assertFalse(riskManager.validatePositionExposure(largePosition,
                java.util.Arrays.asList(existingPosition1, existingPosition2)));
    }

    @Test
    @DisplayName("Should calculate portfolio risk correctly")
    void shouldCalculatePortfolioRiskCorrectly() {
        // Given
        PositionInfo position1 = createPositionInfo("AAPL", BigDecimal.valueOf(500000), 480000);
        PositionInfo position2 = createPositionInfo("GOOGL", BigDecimal.valueOf(300000), 250000);
        PositionInfo position3 = createPositionInfo("MSFT", BigDecimal.valueOf(200000), 220000); // Profit

        java.util.List<PositionInfo> positions = java.util.Arrays.asList(position1, position2, position3);

        // When
        BigDecimal totalPortfolioRisk = riskManager.calculatePortfolioRisk(positions);

        // Then
        BigDecimal expectedRisk = position1.getCurrentValue().subtract(position1.getUnrealizedPnl())
                .add(position2.getCurrentValue().subtract(position2.getUnrealizedPnl()))
                .add(position3.getCurrentValue().subtract(position3.getUnrealizedPnl()));

        assertEquals(expectedRisk, totalPortfolioRisk);
    }

    @Test
    @DisplayName("Should respect maximum portfolio exposure")
    void shouldRespectMaximumPortfolioExposure() {
        // Given - Existing positions near maximum exposure
        PositionInfo largePosition = createPositionInfo("AAPL", BigDecimal.valueOf(400000), 350000);
        PositionInfo anotherLarge = createPositionInfo("GOOGL", BigDecimal.valueOf(300000), 280000);

        // When/Then - Check if portfolio exceeds maximum exposure
        java.util.List<PositionInfo> positions = java.util.Arrays.asList(largePosition, anotherLarge);
        BigDecimal currentExposure = riskManager.calculateCurrentExposure(positions);
        BigDecimal maxExposure = DEFAULT_CAPITAL.multiply(DEFAULT_MAX_POSITION_PERCENTAGE)
                .divide(BigDecimal.valueOf(100), 8, RoundingMode.HALF_UP);

        assertTrue(currentExposure.compareTo(maxExposure) >= 0);
    }

    @Test
    @DisplayName("Should handle extreme price values")
    void shouldHandleExtremePriceValues() {
        // Given - Very high prices
        BigDecimal highEntryPrice = BigDecimal.valueOf(1000000); // 1M per share
        BigDecimal highStopLoss = BigDecimal.valueOf(990000); // 1% risk

        // When
        BigDecimal highPricePositionSize = riskManager.calculatePositionSize(highEntryPrice, highStopLoss);

        // Then - Should still work but with small position size
        assertTrue(highPricePositionSize.compareTo(BigDecimal.ZERO) > 0);

        // Given - Very low prices
        BigDecimal lowEntryPrice = BigDecimal.valueOf(0.01); // 1 kopek per share
        BigDecimal lowStopLoss = BigDecimal.valueOf(0.009); // 10% risk

        // When
        BigDecimal lowPricePositionSize = riskManager.calculatePositionSize(lowEntryPrice, lowStopLoss);

        // Then - Should respect minimum position size
        assertTrue(lowPricePositionSize.compareTo(DEFAULT_MIN_POSITION_SIZE) >= 0);
    }

    @Test
    @DisplayName("Should provide risk statistics")
    void shouldProvideRiskStatistics() {
        // Given
        PositionInfo winningPosition = createPositionInfo("WIN", BigDecimal.valueOf(100000), 120000);
        PositionInfo losingPosition = createPositionInfo("LOSE", BigDecimal.valueOf(100000), 80000);
        PositionInfo neutralPosition = createPositionInfo("NEUTRAL", BigDecimal.valueOf(100000), 100000);

        java.util.List<PositionInfo> positions = java.util.Arrays.asList(
                winningPosition, losingPosition, neutralPosition);

        // When
        RiskManager.RiskStatistics stats = riskManager.calculateRiskStatistics(positions);

        // Then
        assertNotNull(stats);
        assertEquals(3, stats.getTotalPositions());
        assertTrue(stats.getTotalExposure().compareTo(BigDecimal.ZERO) > 0);
        assertTrue(stats.getTotalUnrealizedPnl().compareTo(BigDecimal.ZERO) > 0); // 40k profit total
        assertEquals(BigDecimal.valueOf(40000), stats.getTotalUnrealizedPnl());
    }

    @Test
    @DisplayName("Should validate constructor parameters")
    void shouldValidateConstructorParameters() {
        // Test invalid parameters
        assertThrows(IllegalArgumentException.class, () ->
            new RiskManager(BigDecimal.ZERO, DEFAULT_RISK_PERCENTAGE,
                    DEFAULT_MAX_RISK_PERCENTAGE, DEFAULT_MIN_POSITION_SIZE,
                    DEFAULT_MAX_POSITION_PERCENTAGE, DEFAULT_RISK_REWARD_RATIO));

        assertThrows(IllegalArgumentException.class, () ->
            new RiskManager(DEFAULT_CAPITAL, BigDecimal.valueOf(-1),
                    DEFAULT_MAX_RISK_PERCENTAGE, DEFAULT_MIN_POSITION_SIZE,
                    DEFAULT_MAX_POSITION_PERCENTAGE, DEFAULT_RISK_REWARD_RATIO));

        assertThrows(IllegalArgumentException.class, () ->
            new RiskManager(DEFAULT_CAPITAL, BigDecimal.valueOf(101),
                    DEFAULT_MAX_RISK_PERCENTAGE, DEFAULT_MIN_POSITION_SIZE,
                    DEFAULT_MAX_POSITION_PERCENTAGE, DEFAULT_RISK_REWARD_RATIO));

        assertThrows(IllegalArgumentException.class, () ->
            new RiskManager(DEFAULT_CAPITAL, DEFAULT_RISK_PERCENTAGE,
                    BigDecimal.valueOf(-1), DEFAULT_MIN_POSITION_SIZE,
                    DEFAULT_MAX_POSITION_PERCENTAGE, DEFAULT_RISK_REWARD_RATIO));
    }

    @Test
    @DisplayName("Should handle null values gracefully")
    void shouldHandleNullValuesGracefully() {
        // Given
        BigDecimal entryPrice = BigDecimal.valueOf(1000.0);
        BigDecimal stopLossPrice = BigDecimal.valueOf(990.0);

        // When/Then - Should handle null positions list
        assertTrue(riskManager.validatePositionExposure(createPositionInfo("TEST", BigDecimal.valueOf(1000), BigDecimal.valueOf(1000)), null));

        // When/Then - Should handle empty positions list
        assertTrue(riskManager.validatePositionExposure(createPositionInfo("TEST", BigDecimal.valueOf(1000), BigDecimal.valueOf(1000)), java.util.Collections.emptyList()));
    }

    // Helper method to create test position info
    private PositionInfo createPositionInfo(String figi, BigDecimal currentValue, BigDecimal unrealizedPnl) {
        return PositionInfo.builder()
                .figi(figi)
                .currentValue(currentValue)
                .unrealizedPnl(unrealizedPnl)
                .quantity(currentValue.divide(BigDecimal.valueOf(1000), 0, RoundingMode.HALF_UP)) // Assume 1000 per share
                .averagePrice(BigDecimal.valueOf(1000))
                .currentPrice(BigDecimal.valueOf(1000))
                .build();
    }
}