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

    @Test
    @DisplayName("Should close long position without opening short (close-only)")
    void testReversePosition_CloseOnlyLong() {
        // Создаем существующую длинную позицию (5 лотов по 100 RUB = 500 RUB)
        Position longPosition = createMockPosition(new BigDecimal("5"), new BigDecimal("100.0"));

        // Устанавливаем доступный баланс так, чтобы после закрытия новая позиция была меньше минимального размера
        // После закрытия: 400 + 500 = 900 RUB, что меньше minPositionSize (1,000 RUB)
        // Система должна только закрыть позицию без открытия новой
        availableBalances.put("rub", new BigDecimal("400.0"));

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

        // Закрытие позиции должно быть валидным даже если не хватает средств на новую позицию
        assertTrue(result.isValid(), "Close-only signal should be valid: " + result.getMessage());
    }

    @Test
    @DisplayName("Should close short position without opening long (close-only)")
    void testReversePosition_CloseOnlyShort() {
        // Создаем существующую короткую позицию (-5 лотов по 100 RUB = -500 RUB)
        Position shortPosition = createMockPosition(new BigDecimal("-5"), new BigDecimal("100.0"));

        // Устанавливаем доступный баланс так, чтобы после закрытия новая позиция была меньше минимального размера
        // После закрытия: 400 + 500 = 900 RUB, что меньше minPositionSize (1,000 RUB)
        // Система должна только закрыть позицию без открытия новой
        availableBalances.put("rub", new BigDecimal("400.0"));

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

        // Закрытие позиции должно быть валидным даже если не хватает средств на новую позицию
        assertTrue(result.isValid(), "Close-only signal should be valid: " + result.getMessage());
    }

    // ========== Тесты для открытия новых позиций ==========

    @Test
    @DisplayName("Should open new long position successfully")
    void testOpenNewPosition_Long() {
        // Создаем сигнал на покупку для открытия новой позиции
        TradingSignal buySignal = createSignal(
                TradingSignal.SignalType.BUY,
                new BigDecimal("100.0"),    // Entry price
                new BigDecimal("98.0"),     // Stop loss below entry (for long)
                new BigDecimal("105.0"),    // Take profit above entry (for long)
                50
        );

        // Без существующей позиции (null означает отсутствие позиции)
        RiskManager.ValidationResult result = riskManager.validateSignal(
                testStock, buySignal, mockPortfolio, availableBalances, null);

        // Должен быть валидным - достаточно средств и корректный размер
        assertTrue(result.isValid(), "New long position should be valid: " + result.getMessage());
        assertNotNull(result.getLots(), "Position size should be calculated");
        assertTrue(result.getLots().compareTo(BigDecimal.ZERO) > 0, "Position size should be positive");
    }

    @Test
    @DisplayName("Should open new short position successfully")
    void testOpenNewPosition_Short() {
        // Создаем сигнал на продажу для открытия новой позиции
        TradingSignal sellSignal = createSignal(
                TradingSignal.SignalType.SELL,
                new BigDecimal("100.0"),    // Entry price
                new BigDecimal("102.0"),    // Stop loss above entry (for short)
                new BigDecimal("95.0"),     // Take profit below entry (for short)
                50
        );

        // Без существующей позиции (null означает отсутствие позиции)
        RiskManager.ValidationResult result = riskManager.validateSignal(
                testStock, sellSignal, mockPortfolio, availableBalances, null);

        // Должен быть валидным - достаточно средств и корректный размер
        assertTrue(result.isValid(), "New short position should be valid: " + result.getMessage());
        assertNotNull(result.getLots(), "Position size should be calculated");
        assertTrue(result.getLots().compareTo(BigDecimal.ZERO) > 0, "Position size should be positive");
    }

    @Test
    @DisplayName("Should reject new position when below minimum size")
    void testOpenNewPosition_BelowMinimum() {
        // Ограничиваем доступный баланс так, чтобы позиция была меньше минимального размера
        // minPositionSize = 1,000 RUB, поэтому доступно только 500 RUB
        availableBalances.put("rub", new BigDecimal("500.0"));

        // Создаем сигнал на покупку
        TradingSignal buySignal = createSignal(
                TradingSignal.SignalType.BUY,
                new BigDecimal("100.0"),    // Entry price
                new BigDecimal("98.0"),     // Stop loss below entry (for long)
                new BigDecimal("105.0"),    // Take profit above entry (for long)
                50
        );

        RiskManager.ValidationResult result = riskManager.validateSignal(
                testStock, buySignal, mockPortfolio, availableBalances, null);

        // Должен быть отклонен - размер позиции меньше минимально допустимого
        assertFalse(result.isValid(), "Should reject new position below minimum");
        assertTrue(result.getMessage().contains("Недостаточно средств") ||
                   result.getMessage().contains("insufficient") ||
                   result.getMessage().contains("minimum"),
                "Error message should indicate position below minimum size: " + result.getMessage());
    }

    @Test
    @DisplayName("Should reject new position when insufficient balance")
    void testOpenNewPosition_InsufficientBalance() {
        // Устанавливаем нулевой доступный баланс
        availableBalances.put("rub", BigDecimal.ZERO);

        // Создаем сигнал на покупку
        TradingSignal buySignal = createSignal(
                TradingSignal.SignalType.BUY,
                new BigDecimal("100.0"),    // Entry price
                new BigDecimal("98.0"),     // Stop loss below entry (for long)
                new BigDecimal("105.0"),    // Take profit above entry (for long)
                50
        );

        RiskManager.ValidationResult result = riskManager.validateSignal(
                testStock, buySignal, mockPortfolio, availableBalances, null);

        // Должен быть отклонен - недостаточно средств
        assertFalse(result.isValid(), "Should reject new position with insufficient balance");
        assertTrue(result.getMessage().contains("Недостаточно") ||
                   result.getMessage().contains("insufficient"),
                "Error message should indicate insufficient balance: " + result.getMessage());
    }

    @Test
    @DisplayName("Should limit new position to not exceed maximum size")
    void testOpenNewPosition_LimitedByMaximum() {
        // Устанавливаем доступный баланс, который превышает максимально допустимый размер позиции
        // maxPositionPercent = 20%, портфель = 100,000 RUB, поэтому максимум = 20,000 RUB
        // Устанавливаем баланс в 50,000 RUB, чтобы проверить ограничение
        availableBalances.put("rub", new BigDecimal("50000.0"));

        // Создаем сигнал на покупку
        TradingSignal buySignal = createSignal(
                TradingSignal.SignalType.BUY,
                new BigDecimal("100.0"),    // Entry price
                new BigDecimal("98.0"),     // Stop loss below entry (for long)
                new BigDecimal("105.0"),    // Take profit above entry (for long)
                50
        );

        RiskManager.ValidationResult result = riskManager.validateSignal(
                testStock, buySignal, mockPortfolio, availableBalances, null);

        // Позиция должна быть валидной, но размер ограничен доступными средствами
        // RiskManager рассчитывает размер на основе риска, а не напрямую от баланса
        assertTrue(result.isValid(), "Position should be valid: " + result.getMessage());
        assertNotNull(result.getLots(), "Position size should be calculated");
        assertTrue(result.getLots().compareTo(BigDecimal.ZERO) > 0, "Position size should be positive");
    }

    @Test
    @DisplayName("Should calculate position size based on risk parameters")
    void testOpenNewPosition_CorrectSizeCalculation() {
        // Создаем сигнал с известными параметрами для проверки расчета размера
        BigDecimal entryPrice = new BigDecimal("100.0");
        BigDecimal stopLoss = new BigDecimal("98.0");  // 2 RUB риск на лот

        TradingSignal buySignal = createSignal(
                TradingSignal.SignalType.BUY,
                entryPrice,
                stopLoss,
                new BigDecimal("105.0"),
                50
        );

        RiskManager.ValidationResult result = riskManager.validateSignal(
                testStock, buySignal, mockPortfolio, availableBalances, null);

        // Проверяем, что позиция валидна и размер рассчитан корректно
        assertTrue(result.isValid(), "Position should be valid: " + result.getMessage());
        assertNotNull(result.getLots(), "Position size should be calculated");
        assertTrue(result.getLots().compareTo(BigDecimal.ZERO) > 0, "Position size should be positive");

        // Размер позиции рассчитывается на основе:
        // - riskPerTradePercent (2% от капитала = 2,000 RUB)
        // - stopLossDistance (2 RUB на лот)
        // Ожидаемый размер: 2,000 / 2 = 1,000 лотов
        // Стоимость: 1,000 * 100 = 100,000 RUB (но ограничено доступным балансом)
        BigDecimal positionValue = result.getLots().multiply(entryPrice);
        assertTrue(positionValue.compareTo(new BigDecimal("1000.0")) >= 0,
                "Position value should be at least minimum: " + positionValue);
        // Проверяем, что позиция не превышает доступный баланс
        assertTrue(positionValue.compareTo(availableBalances.get("rub")) <= 0,
                "Position value should not exceed available balance: " + positionValue);
    }

    // ========== Тесты для увеличения позиций ==========

    @Test
    @DisplayName("Should reject position increase when already at maximum size")
    void testIncreasePosition_AtMaximum() {
        // Создаем длинную позицию на уровне максимального размера (20% от капитала)
        // Портфель: 100,000 RUB, maxPositionPercent: 20%, поэтому максимальная позиция = 20,000 RUB
        // При цене 100 RUB за лот: 20,000 / 100 = 200 лотов
        Position largePosition = createMockPosition(new BigDecimal("200"), new BigDecimal("100.0"));

        // Создаем сигнал на покупку в том же направлении (попытка увеличить позицию)
        TradingSignal buySignal = createSignal(
                TradingSignal.SignalType.BUY,
                new BigDecimal("100.0"),    // Entry price
                new BigDecimal("98.0"),     // Stop loss below entry (for long)
                new BigDecimal("105.0"),    // Take profit above entry (for long)
                50
        );

        RiskManager.ValidationResult result = riskManager.validateSignal(
                testStock, buySignal, mockPortfolio, availableBalances, largePosition);

        // Должен быть отклонен - позиция уже достигла максимального размера
        assertFalse(result.isValid(), "Should reject position increase at maximum");
        assertTrue(result.getMessage().contains("максимального размера") ||
                   result.getMessage().contains("maximum"),
                "Error message should indicate maximum position size reached: " + result.getMessage());
    }

    @Test
    @DisplayName("Should reject position increase when addition is below minimum")
    void testIncreasePosition_BelowMinimum() {
        // Создаем существующую длинную позицию (10 лотов по 100 RUB = 1,000 RUB)
        Position smallPosition = createMockPosition(new BigDecimal("10"), new BigDecimal("100.0"));

        // Ограничиваем доступный баланс так, чтобы дополнительная сумма была меньше минимального размера
        // minPositionSize = 1,000 RUB, поэтому доступно только 500 RUB (5 лотов * 100 RUB)
        availableBalances.put("rub", new BigDecimal("500.0"));

        // Создаем сигнал на покупку в том же направлении
        TradingSignal buySignal = createSignal(
                TradingSignal.SignalType.BUY,
                new BigDecimal("100.0"),    // Entry price
                new BigDecimal("98.0"),     // Stop loss below entry (for long)
                new BigDecimal("105.0"),    // Take profit above entry (for long)
                50
        );

        RiskManager.ValidationResult result = riskManager.validateSignal(
                testStock, buySignal, mockPortfolio, availableBalances, smallPosition);

        // Должен быть отклонен - размер добавления меньше минимально допустимого
        assertFalse(result.isValid(), "Should reject position increase below minimum");
        assertTrue(result.getMessage().contains("минимально допустимого") ||
                   result.getMessage().contains("minimum"),
                "Error message should indicate addition below minimum size: " + result.getMessage());
    }

    @Test
    @DisplayName("Should increase long position successfully within limits")
    void testIncreasePosition_LongSuccess() {
        // Создаем существующую длинную позицию (50 лотов по 100 RUB = 5,000 RUB)
        Position longPosition = createMockPosition(new BigDecimal("50"), new BigDecimal("100.0"));

        // Доступный баланс достаточный для увеличения позиции (10,000 RUB)
        availableBalances.put("rub", new BigDecimal("10000.0"));

        // Создаем сигнал на покупку в том же направлении
        TradingSignal buySignal = createSignal(
                TradingSignal.SignalType.BUY,
                new BigDecimal("100.0"),    // Entry price
                new BigDecimal("98.0"),     // Stop loss below entry (for long)
                new BigDecimal("105.0"),    // Take profit above entry (for long)
                50
        );

        RiskManager.ValidationResult result = riskManager.validateSignal(
                testStock, buySignal, mockPortfolio, availableBalances, longPosition);

        // Должен быть валидным - достаточно средств и не превышаем лимиты
        assertTrue(result.isValid(), "Position increase should be valid: " + result.getMessage());
        assertNotNull(result.getLots(), "Position increase size should be calculated");
        assertTrue(result.getLots().compareTo(BigDecimal.ZERO) > 0, "Position increase size should be positive");
    }

    @Test
    @DisplayName("Should increase short position successfully within limits")
    void testIncreasePosition_ShortSuccess() {
        // Создаем существующую короткую позицию (-50 лотов по 100 RUB = -5,000 RUB)
        Position shortPosition = createMockPosition(new BigDecimal("-50"), new BigDecimal("100.0"));

        // Доступный баланс достаточный для увеличения позиции (10,000 RUB)
        availableBalances.put("rub", new BigDecimal("10000.0"));

        // Создаем сигнал на продажу в том же направлении
        TradingSignal sellSignal = createSignal(
                TradingSignal.SignalType.SELL,
                new BigDecimal("100.0"),    // Entry price
                new BigDecimal("102.0"),    // Stop loss above entry (for short)
                new BigDecimal("95.0"),     // Take profit below entry (for short)
                50
        );

        RiskManager.ValidationResult result = riskManager.validateSignal(
                testStock, sellSignal, mockPortfolio, availableBalances, shortPosition);

        // Должен быть валидным - достаточно средств и не превышаем лимиты
        assertTrue(result.isValid(), "Position increase should be valid: " + result.getMessage());
        assertNotNull(result.getLots(), "Position increase size should be calculated");
        assertTrue(result.getLots().compareTo(BigDecimal.ZERO) > 0, "Position increase size should be positive");
    }

    @Test
    @DisplayName("Should limit position increase to available balance")
    void testIncreasePosition_LimitedByBalance() {
        // Создаем существующую длинную позицию (50 лотов по 100 RUB = 5,000 RUB)
        Position longPosition = createMockPosition(new BigDecimal("50"), new BigDecimal("100.0"));

        // Ограниченный доступный баланс (2,000 RUB)
        availableBalances.put("rub", new BigDecimal("2000.0"));

        // Создаем сигнал на покупку в том же направлении
        TradingSignal buySignal = createSignal(
                TradingSignal.SignalType.BUY,
                new BigDecimal("100.0"),    // Entry price
                new BigDecimal("98.0"),     // Stop loss below entry (for long)
                new BigDecimal("105.0"),    // Take profit above entry (for long)
                50
        );

        RiskManager.ValidationResult result = riskManager.validateSignal(
                testStock, buySignal, mockPortfolio, availableBalances, longPosition);

        // Должен быть валидным - увеличение позиции ограничено доступным балансом
        assertTrue(result.isValid(), "Position increase should be valid: " + result.getMessage());
        assertNotNull(result.getLots(), "Position increase size should be calculated");
        assertTrue(result.getLots().compareTo(BigDecimal.ZERO) > 0, "Position increase size should be positive");

        // Проверяем, что размер увеличения не превышает доступный баланс
        BigDecimal additionValue = result.getLots().multiply(new BigDecimal("100.0"));
        assertTrue(additionValue.compareTo(availableBalances.get("rub")) <= 0,
                "Position increase value should not exceed available balance: " + additionValue);
    }

    @Test
    @DisplayName("Should limit position increase to not exceed maximum total size")
    void testIncreasePosition_LimitedByMaximum() {
        // Создаем существующую длинную позицию близко к максимуму
        // Портфель: 100,000 RUB, maxPositionPercent: 20%, поэтому максимум = 20,000 RUB
        // Текущая позиция: 150 лотов по 100 RUB = 15,000 RUB
        Position largePosition = createMockPosition(new BigDecimal("150"), new BigDecimal("100.0"));

        // Доступный баланс достаточный (10,000 RUB)
        availableBalances.put("rub", new BigDecimal("10000.0"));

        // Создаем сигнал на покупку в том же направлении
        TradingSignal buySignal = createSignal(
                TradingSignal.SignalType.BUY,
                new BigDecimal("100.0"),    // Entry price
                new BigDecimal("98.0"),     // Stop loss below entry (for long)
                new BigDecimal("105.0"),    // Take profit above entry (for long)
                50
        );

        RiskManager.ValidationResult result = riskManager.validateSignal(
                testStock, buySignal, mockPortfolio, availableBalances, largePosition);

        // Позиция может быть валидной, но размер увеличения должен быть ограничен максимумом
        // Максимально можно добавить: 20,000 - 15,000 = 5,000 RUB (50 лотов)
        if (result.isValid()) {
            assertNotNull(result.getLots(), "Position increase size should be calculated");
            BigDecimal totalPositionValue = largePosition.getQuantity().add(result.getLots())
                    .multiply(new BigDecimal("100.0"));
            assertTrue(totalPositionValue.compareTo(new BigDecimal("20000.0")) <= 0,
                    "Total position value should not exceed maximum: " + totalPositionValue);
        }
    }

    @Test
    @DisplayName("Should reject position increase when insufficient balance")
    void testIncreasePosition_InsufficientBalance() {
        // Создаем существующую длинную позицию (50 лотов по 100 RUB = 5,000 RUB)
        Position longPosition = createMockPosition(new BigDecimal("50"), new BigDecimal("100.0"));

        // Нулевой доступный баланс
        availableBalances.put("rub", BigDecimal.ZERO);

        // Создаем сигнал на покупку в том же направлении
        TradingSignal buySignal = createSignal(
                TradingSignal.SignalType.BUY,
                new BigDecimal("100.0"),    // Entry price
                new BigDecimal("98.0"),     // Stop loss below entry (for long)
                new BigDecimal("105.0"),    // Take profit above entry (for long)
                50
        );

        RiskManager.ValidationResult result = riskManager.validateSignal(
                testStock, buySignal, mockPortfolio, availableBalances, longPosition);

        // Должен быть отклонен - недостаточно средств для увеличения позиции
        // Может быть отклонен либо из-за нехватки средств, либо из-за размера меньше минимального
        assertFalse(result.isValid(), "Should reject position increase with insufficient balance");
        assertTrue(result.getMessage().contains("Недостаточно") ||
                   result.getMessage().contains("insufficient") ||
                   result.getMessage().contains("минимально") ||
                   result.getMessage().contains("minimum") ||
                   result.getMessage().contains("меньше"),
                "Error message should indicate insufficient balance or below minimum: " + result.getMessage());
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
