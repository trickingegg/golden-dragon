package com.tradingbot.tinkoff.risk;

import com.tradingbot.tinkoff.api.TinkoffApiConnector;
import com.tradingbot.tinkoff.model.TradableInstrument;
import com.tradingbot.tinkoff.model.TradingSignal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import ru.tinkoff.piapi.contract.v1.MoneyValue;
import ru.tinkoff.piapi.core.models.Money;
import ru.tinkoff.piapi.core.models.Portfolio;
import ru.tinkoff.piapi.core.models.Position;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Тесты для RiskManager - менеджера рисков для торговой системы
 */
class RiskManagerTest {

    @Mock
    private TinkoffApiConnector mockApiConnector;

    private RiskManager riskManager;
    private TradableInstrument testStock;
    private Portfolio mockPortfolio;
    private Map<String, BigDecimal> availableBalances;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);

        // Инициализация тестовых данных
        testStock = new TradableInstrument(
                "SBER",
                "BBG004730N88",
                TradableInstrument.InstrumentType.STOCK,
                "rub"
        );

        // Создаем RiskManager с тестовыми параметрами
        riskManager = new RiskManager(
                new BigDecimal("2.0"),      // riskPerTradePercent - 2%
                new BigDecimal("1000.0"),   // minPositionSizeRub - 1000 RUB
                new BigDecimal("20.0"),     // maxPositionPercent - 20%
                new BigDecimal("2.0"),      // stopLossDistancePercent - 2%
                new BigDecimal("0.5"),      // minStopDistance - 0.5 RUB
                mockApiConnector
        );

        // Создаем мок портфеля с начальным капиталом 100,000 RUB
        mockPortfolio = createMockPortfolio(new BigDecimal("100000.0"));

        // Доступные балансы
        availableBalances = new HashMap<>();
        availableBalances.put("rub", new BigDecimal("100000.0"));
    }

    // ========== Тесты для реверса позиций (long↔short) ==========

    @Test
    @DisplayName("Should reverse long position to short successfully")
    void testReversePosition_LongToShort() {
        // Создаем существующую длинную позицию (10 лотов по 100 RUB)
        Position longPosition = createMockPosition(new BigDecimal("10"), new BigDecimal("100.0"));

        // Создаем сигнал на продажу для реверса
        TradingSignal sellSignal = createSignal(
                TradingSignal.SignalType.SELL,
                new BigDecimal("100.0"),    // Entry price
                new BigDecimal("102.0"),    // Stop loss above entry (for short)
                new BigDecimal("95.0"),     // Take profit below entry (for short)
                50
        );

        RiskManager.ValidationResult result = riskManager.validateSignal(
                testStock, sellSignal, mockPortfolio, availableBalances, longPosition);

        // Реверс должен быть валидным - закрываем long и потенциально открываем short
        assertTrue(result.isValid(), "Reversal signal should be valid: " + result.getMessage());
    }

    @Test
    @DisplayName("Should reverse short position to long successfully")
    void testReversePosition_ShortToLong() {
        // Создаем существующую короткую позицию (-10 лотов по 100 RUB)
        Position shortPosition = createMockPosition(new BigDecimal("-10"), new BigDecimal("100.0"));

        // Создаем сигнал на покупку для реверса
        TradingSignal buySignal = createSignal(
                TradingSignal.SignalType.BUY,
                new BigDecimal("100.0"),    // Entry price
                new BigDecimal("98.0"),     // Stop loss below entry (for long)
                new BigDecimal("105.0"),    // Take profit above entry (for long)
                50
        );

        RiskManager.ValidationResult result = riskManager.validateSignal(
                testStock, buySignal, mockPortfolio, availableBalances, shortPosition);

        // Реверс должен быть валидным - закрываем short и потенциально открываем long
        assertTrue(result.isValid(), "Reversal signal should be valid: " + result.getMessage());
    }

    // ========== Вспомогательные методы ==========

    /**
     * Создает торговый сигнал с заданными параметрами
     */
    private TradingSignal createSignal(TradingSignal.SignalType signalType,
                                       BigDecimal entryPrice,
                                       BigDecimal stopLoss,
                                       BigDecimal takeProfit,
                                       int score) {
        TradingSignal signal = new TradingSignal(signalType, score, "Test signal");
        signal.setEntryPrice(entryPrice);
        signal.setStopLoss(stopLoss);
        signal.setTakeProfit(takeProfit);
        signal.setInstrument(testStock);
        return signal;
    }

    /**
     * Создает мок позицию с заданным количеством и ценой
     */
    private Position createMockPosition(BigDecimal quantity, BigDecimal currentPrice) {
        Position position = mock(Position.class);
        when(position.getQuantity()).thenReturn(quantity);

        // Создаем мок Money объекта для currentPrice
        Money price = mock(Money.class);
        when(price.getValue()).thenReturn(currentPrice);
        when(position.getCurrentPrice()).thenReturn(price);

        when(position.getFigi()).thenReturn(testStock.identifier());

        return position;
    }

    /**
     * Создает мок портфеля с заданным общим капиталом
     */
    private Portfolio createMockPortfolio(BigDecimal totalValue) {
        Portfolio portfolio = mock(Portfolio.class);

        // Создаем мок Money объекта для валютных остатков
        Money totalCurrencies = mock(Money.class);
        when(totalCurrencies.getValue()).thenReturn(totalValue);
        when(portfolio.getTotalAmountCurrencies()).thenReturn(totalCurrencies);

        // Пустой список позиций (или можно добавить конкретные позиции при необходимости)
        when(portfolio.getPositions()).thenReturn(List.of());

        return portfolio;
    }
}
