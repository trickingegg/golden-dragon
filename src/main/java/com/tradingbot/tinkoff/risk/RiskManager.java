package com.tradingbot.tinkoff.risk;

import com.tradingbot.tinkoff.model.TradableInstrument;
import com.tradingbot.tinkoff.model.TradingSignal;
import com.tradingbot.tinkoff.api.TinkoffApiConnector;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

// Новые импорты для SDK v1.32
import ru.tinkoff.piapi.contract.v1.GetFuturesMarginResponse;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;

/**
 * Менеджер рисков, адаптированный для Tinkoff SDK v1.32
 * Работает с новыми типами данных Portfolio и Position
 */
public class RiskManager {
    private static final Logger logger = LoggerFactory.getLogger(RiskManager.class);
    private static final int MIN_SIGNAL_SCORE = 10;

    // Настройки риск-менеджмента
    @Getter @Setter
    private BigDecimal riskPercentage; // 1% от капитала на сделку

    // private final BigDecimal maxRiskPercentage = new BigDecimal("5.0"); // Максимальный риск
    private final BigDecimal minPositionSize; // Минимальный размер позиции в рублях
    private final BigDecimal maxPositionPercent; // Максимальный % капитала на позицию
    private final BigDecimal stopLossDistancePercent; // Расстояние стоп-лосса в процентах от цены входа
    private final BigDecimal minStopDistance;

    private final TinkoffApiConnector apiConnector;

    public RiskManager(BigDecimal riskPerTradePercent, BigDecimal minPositionSizeRub,
                       BigDecimal maxPositionPercent, BigDecimal stopLossDistancePercent,
                       BigDecimal minStopDistance, TinkoffApiConnector apiConnector) {
        this.riskPercentage = riskPerTradePercent;
        this.minPositionSize = minPositionSizeRub;
        this.maxPositionPercent = maxPositionPercent;
        this.stopLossDistancePercent = stopLossDistancePercent;
        this.minStopDistance = minStopDistance;
        this.apiConnector = apiConnector;
    }

    /**
     * Основной метод валидации торгового сигнала
     */
    public ValidationResult validateSignal(TradableInstrument instrument, TradingSignal signal, ru.tinkoff.piapi.core.models.Portfolio portfolio, Map<String, BigDecimal> availableBalances, ru.tinkoff.piapi.core.models.Position currentPosition) {
        logger.debug("🔍 Начало валидации сигнала: {}", signal != null ? signal.getSignalType() : "null");

        // Базовая валидация сигнала
        ValidationResult basicValidation = validateBasicSignal(signal);
        if (!basicValidation.isValid()) {
            return basicValidation;
        }

        // Валидация портфеля
        if (portfolio == null) {
            logger.warn("⚠️ Портфель не загружен");
            return ValidationResult.invalid("Данные портфеля недоступны");
        }

        BigDecimal initialCapital = calculateTotalPortfolioValue(portfolio);
        BigDecimal availableCurrencyBalance = availableBalances.getOrDefault(instrument.currency(), BigDecimal.ZERO);

        // Получаем текущую цену инструмента
        BigDecimal currentPrice = null; // <<-- ИЗМЕНЕНО: Инициализация null
        if (signal != null) { // <<-- ДОБАВЛЕНО: Защита от NullPointerException
            currentPrice = signal.getEntryPrice();
        }

        if (currentPrice == null) {
            return ValidationResult.invalid("Не удалось определить текущую цену инструмента.");
        }

        // Проверка соотношения риск/прибыль
        BigDecimal riskRewardRatio = calculateRiskRewardRatio(signal);
        if (riskRewardRatio.compareTo(new BigDecimal("1.5")) < 0) {
            logger.warn("[{}] Низкое соотношение риск/прибыль: 1:{}", instrument.name(), riskRewardRatio);
            return ValidationResult.invalid(String.format("Низкое соотношение риск/прибыль: 1:%.2f (требуется ≥1:1.5)", riskRewardRatio));
        }

        // Проверка концентрации риска
        ValidationResult concentrationCheck = checkRiskConcentration(signal, portfolio);
        if (!concentrationCheck.isValid()) {
            return concentrationCheck;
        }

        // Защита от "микро-стопов" (слишком близких стопов)
        BigDecimal actualStopDistance = currentPrice.multiply(stopLossDistancePercent.divide(new BigDecimal("100"), 8, RoundingMode.HALF_UP));
        if (actualStopDistance.compareTo(minStopDistance) < 0) {
            logger.warn("[{}] Сигнал отклонен: слишком короткое расстояние до стоп-лосса ({} < {}).",
                    instrument.name(), actualStopDistance.toPlainString(), minStopDistance.toPlainString());
            return ValidationResult.invalid("Слишком короткое расстояние до стоп-лосса.");
        }

        // Расчет размера позиции
        PositionSizeResult positionSizeResult = calculatePositionSize(
                instrument, signal, portfolio, availableBalances, currentPosition, initialCapital);

        if (!positionSizeResult.isValid()) {
            return ValidationResult.invalid(positionSizeResult.getDescription());
        }

        BigDecimal lotsToTrade = positionSizeResult.getPositionSize();
        BigDecimal tradeAmount = positionSizeResult.getPositionSizeInRubles();

        logger.debug("💰 Расчет требуемых средств: {} RUB", tradeAmount.toPlainString());

        // Учет маржинальных требований для фьючерсов
        if (instrument.type() == TradableInstrument.InstrumentType.FUTURE) {
            try {
                GetFuturesMarginResponse futuresMargin = apiConnector.getFuturesMarginResponse(instrument.identifier()).join();
                BigDecimal initialMargin = BigDecimal.ZERO;
                if (signal != null && signal.getSignalType() == TradingSignal.SignalType.BUY) {
                    initialMargin = TinkoffApiConnector.moneyValueToBigDecimal(futuresMargin.getInitialMarginOnBuy());
                } else if (signal != null && signal.getSignalType() == TradingSignal.SignalType.SELL) {
                    initialMargin = TinkoffApiConnector.moneyValueToBigDecimal(futuresMargin.getInitialMarginOnSell());
                }
                if (initialMargin.compareTo(BigDecimal.ZERO) > 0) {
                    BigDecimal requiredMarginForTrade = initialMargin.multiply(lotsToTrade);
                    logger.debug("📊 [Фьючерс] Требуемая начальная маржа для {} лотов: {} {}",
                            lotsToTrade, requiredMarginForTrade.toPlainString(), instrument.currency().toUpperCase());

                    if (availableCurrencyBalance.compareTo(requiredMarginForTrade) < 0) {
                        return ValidationResult.invalid(String.format("Недостаточно маржи для фьючерса. Требуется: %s, Доступно: %s",
                                requiredMarginForTrade.toPlainString(), availableCurrencyBalance.toPlainString()));
                    }
                } else {
                    logger.warn("[{}] Не удалось получить маржинальные требования для фьючерса.", instrument.name());
                }

            } catch (Exception e) {
                logger.error("[{}] Ошибка при получении маржинальных требований для фьючерса: {}", instrument.name(), e.getMessage(), e);
                return ValidationResult.invalid("Ошибка при проверке маржинальных требований.");
            }
        } else { // Для акций проверяем просто доступный баланс
            if (availableCurrencyBalance.compareTo(tradeAmount) < 0) {
                return ValidationResult.invalid(String.format("Недостаточно средств. Требуется: %s, Доступно: %s",
                        tradeAmount.toPlainString(), availableCurrencyBalance.toPlainString()));
            }
        }

        logger.info("✅ Сигнал прошел валидацию. Рекомендуемый размер: {} лотов на сумму {} {}",
                lotsToTrade.toPlainString(), tradeAmount.toPlainString(), instrument.currency().toUpperCase());
        return ValidationResult.valid(lotsToTrade, tradeAmount, "Сигнал валиден.");
    }

    /**
     * Базовая валидация сигнала
     */
    private ValidationResult validateBasicSignal(TradingSignal signal) {
        if (signal == null) {
            logger.warn("❌ Сигнал равен null");
            return ValidationResult.invalid("Сигнал отсутствует");
        }

        if (signal.getSignalType() == TradingSignal.SignalType.HOLD) {
            logger.debug("ℹ️ Сигнал типа HOLD - действий не требуется");
            return ValidationResult.invalid("Сигнал не требует действий (HOLD)");
        }

        if (signal.getScore() < MIN_SIGNAL_SCORE) {
            logger.warn("Сигнал отклонен: низкая достоверность ({} < {})", signal.getScore(), MIN_SIGNAL_SCORE);
            return ValidationResult.invalid(
                    String.format("Низкая достоверность сигнала: %d < %d", signal.getScore(), MIN_SIGNAL_SCORE));
        }

        if (signal.getEntryPrice() == null || signal.getStopLoss() == null) {
            logger.warn("❌ Отсутствуют обязательные уровни цен");
            return ValidationResult.invalid("Отсутствуют цена входа или стоп-лосс");
        }

        return ValidationResult.valid(BigDecimal.ZERO, BigDecimal.ZERO, "Базовая валидация пройдена");
    }

    /**
     * Расчет размера позиции на основе данных портфеля SDK v1.32
     */
    private PositionSizeResult calculatePositionSize(com.tradingbot.tinkoff.model.TradableInstrument instrument,
                                                      TradingSignal signal,
                                                      ru.tinkoff.piapi.core.models.Portfolio portfolio,
                                                      Map<String, BigDecimal> availableBalances,
                                                      ru.tinkoff.piapi.core.models.Position currentPosition,
                                                      BigDecimal totalCapital) { // <<-- ДОБАВЛЕНО
        try {
            // Расчет общей стоимости портфеля
            // BigDecimal totalCapital = calculateTotalPortfolioValue(portfolio); // <<-- УДАЛЕНО

            logger.debug("💰 Общая стоимость портфеля: {} RUB", totalCapital);

            if (totalCapital.compareTo(BigDecimal.ZERO) <= 0) {
                return new PositionSizeResult(false, BigDecimal.ZERO,
                        "Нулевая или отрицательная стоимость портфеля", null, null, null);
            }

            BigDecimal entryPrice = signal.getEntryPrice();
            BigDecimal stopLoss = signal.getStopLoss();

            // Проверка минимальной стоп-дистанции для защиты от микро-стопов
            BigDecimal minStopDistance = entryPrice.multiply(new BigDecimal("0.001")); // Например, 0.1% от цены
            BigDecimal actualStopDistance = entryPrice.subtract(stopLoss).abs();
            if (actualStopDistance.compareTo(minStopDistance) < 0) {
                return new PositionSizeResult(false, BigDecimal.ZERO,
                        String.format("Стоп-дистанция (%.4f) слишком мала (мин. %.4f)", actualStopDistance, minStopDistance), null, null, null);
            }

            if (actualStopDistance.compareTo(BigDecimal.ZERO) == 0) {
                return new PositionSizeResult(false, BigDecimal.ZERO,
                        "Стоп-лосс равен цене входа", null, null, null);
            }

            // Расчет максимального риска на сделку
            BigDecimal maxRiskAmount = totalCapital
                    .multiply(riskPercentage)
                    .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);

            // Базовый размер позиции в лотах, без учета текущей позиции
            // БЫЛО:
            // BigDecimal calculatedLots = maxRiskAmount.divide(actualStopDistance.multiply(entryPrice), 0, RoundingMode.DOWN);
            // СТАЛО (для акций, где 1 лот = 1 акция):
            BigDecimal calculatedLots = maxRiskAmount.divide(actualStopDistance, 0, RoundingMode.DOWN);

            // ========== ЛОГИКА НЕТТИНГА ПОЗИЦИЙ И ПРОВЕРКИ ДОСТУПНЫХ СРЕДСТВ ===========
            BigDecimal lotsToTrade = BigDecimal.ZERO;
            BigDecimal newPositionLotsOnly = BigDecimal.ZERO; // Только новые лоты (без учета закрытия) для расчета требуемых средств
            BigDecimal availableCurrencyBalance = availableBalances.getOrDefault(instrument.currency(), BigDecimal.ZERO);

            if (currentPosition != null && currentPosition.getQuantity().compareTo(BigDecimal.ZERO) != 0) {
                // Есть открытая позиция по данному инструменту
                boolean isLong = currentPosition.getQuantity().signum() > 0;

                if ((isLong && signal.getSignalType() == TradingSignal.SignalType.SELL) ||
                        (!isLong && signal.getSignalType() == TradingSignal.SignalType.BUY)) {
                    // Реверсный сигнал: закрываем текущую позицию, затем открываем новую в противоположном направлении
                    BigDecimal currentLots = currentPosition.getQuantity().abs(); // Абсолютное значение текущих лотов
                    BigDecimal closeOrderSize = currentPosition.getQuantity().negate(); // Размер ордера для закрытия
                    logger.info("🔄 Обнаружен реверсный сигнал. Закрываем текущую позицию {} лотов.", currentLots);

                    // Оцениваем высвобождаемые средства после закрытия позиции
                    // Для акций: стоимость закрываемой позиции по текущей цене
                    // Для фьючерсов: высвобождается маржа (упрощенная оценка)
                    BigDecimal fundsReleasedFromClose = currentLots.multiply(entryPrice);
                    logger.debug("💰 Оценка высвобождаемых средств после закрытия: {} {}",
                            fundsReleasedFromClose.toPlainString(), instrument.currency());

                    // Доступные средства после закрытия текущей позиции
                    BigDecimal availableFundsAfterClose = availableCurrencyBalance.add(fundsReleasedFromClose);
                    logger.debug("💰 Доступные средства после закрытия: {} {}",
                            availableFundsAfterClose.toPlainString(), instrument.currency());

                    // Edge case: проверка доступных средств после закрытия
                    if (availableFundsAfterClose.compareTo(BigDecimal.ZERO) <= 0) {
                        logger.warn("⚠️ Недостаточно средств даже после закрытия текущей позиции ({} {})",
                                availableFundsAfterClose.toPlainString(), instrument.currency());
                        // Только закрываем позицию без открытия новой
                        lotsToTrade = closeOrderSize;
                        logger.info("ℹ️ Реверс невозможен из-за недостатка средств. Только закрытие {} лотов.",
                                currentLots.toPlainString());
                    } else {
                        // Рассчитываем размер новой позиции с учетом доступных средств после закрытия
                        BigDecimal affordableLotsForNewPosition = availableFundsAfterClose.divide(entryPrice, 0, RoundingMode.DOWN);
                        BigDecimal newPositionLots = affordableLotsForNewPosition.min(calculatedLots);

                        // Проверяем, происходит ли частичное исполнение новой позиции после реверса
                        boolean isPartialFillAfterReversal = affordableLotsForNewPosition.compareTo(calculatedLots) < 0;

                        // Проверяем, что новая позиция соответствует минимальному размеру
                        BigDecimal newPositionValue = newPositionLots.multiply(entryPrice);
                        if (newPositionValue.compareTo(minPositionSize) < 0) {
                            logger.warn("⚠️ Недостаточно средств для открытия новой позиции после реверса (требуется мин. {} {}, доступно {} {})",
                                    minPositionSize.toPlainString(), instrument.currency(),
                                    newPositionValue.toPlainString(), instrument.currency());
                            // Только закрываем позицию без открытия новой
                            lotsToTrade = closeOrderSize;
                            logger.info("ℹ️ Только закрытие {} лотов без открытия новой позиции.", currentLots.toPlainString());
                        } else {
                            // Полный реверс: закрытие текущей + открытие новой
                            lotsToTrade = closeOrderSize.add(newPositionLots);
                            newPositionLotsOnly = newPositionLots; // Только новая позиция для расчета требуемых средств

                            // Логирование с указанием частичного исполнения если применимо
                            if (isPartialFillAfterReversal && calculatedLots.compareTo(BigDecimal.ZERO) > 0) {
                                BigDecimal fillPercentage = newPositionLots
                                        .multiply(new BigDecimal("100"))
                                        .divide(calculatedLots, 1, RoundingMode.HALF_UP);
                                logger.warn("⚠️ Частичное исполнение реверса: новая позиция {} из {} лотов ({}% от расчетного размера)",
                                        newPositionLots.toPlainString(), calculatedLots.toPlainString(), fillPercentage.toPlainString());
                                logger.info("✅ Реверс: закрытие {} лотов + открытие {} лотов в противоположном направлении (частичное исполнение).",
                                        currentLots.toPlainString(), newPositionLots.toPlainString());
                            } else {
                                logger.info("✅ Реверс: закрытие {} лотов + открытие {} лотов в противоположном направлении.",
                                        currentLots.toPlainString(), newPositionLots.toPlainString());
                            }
                        }
                    }
                } else {
                    // Сигнал в том же направлении, что и текущая позиция - увеличиваем позицию
                    BigDecimal currentLots = currentPosition.getQuantity().abs();
                    BigDecimal currentPositionValue = currentLots.multiply(entryPrice);
                    BigDecimal currentPositionPercent = currentPositionValue
                            .divide(totalCapital, 4, RoundingMode.HALF_UP)
                            .multiply(new BigDecimal("100"));

                    logger.debug("➕ Увеличение позиции: текущая {} лотов ({}% капитала)",
                            currentLots.toPlainString(), currentPositionPercent.toPlainString());

                    // Проверка максимального размера позиции
                    if (currentPositionPercent.compareTo(maxPositionPercent) >= 0) {
                        logger.warn("⚠️ Текущая позиция уже достигла максимального размера ({}% >= {}%)",
                                currentPositionPercent.toPlainString(), maxPositionPercent.toPlainString());
                        return new PositionSizeResult(false, BigDecimal.ZERO,
                                String.format("Позиция уже достигла максимального размера (%.1f%% >= %.1f%%)",
                                        currentPositionPercent, maxPositionPercent), null, null, null);
                    }

                    // Рассчитываем максимально допустимое увеличение
                    BigDecimal maxAllowedPositionValue = totalCapital
                            .multiply(maxPositionPercent)
                            .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
                    BigDecimal maxAdditionalValue = maxAllowedPositionValue.subtract(currentPositionValue);
                    BigDecimal maxAdditionalLots = maxAdditionalValue.divide(entryPrice, 0, RoundingMode.DOWN);

                    // Ограничиваем увеличение доступными средствами
                    BigDecimal affordableLots = availableCurrencyBalance.divide(entryPrice, 0, RoundingMode.DOWN);
                    BigDecimal additionalLots = calculatedLots.min(maxAdditionalLots).min(affordableLots);

                    // Проверяем, происходит ли частичное исполнение из-за нехватки средств
                    boolean isPartialFillDueToFunds = affordableLots.compareTo(calculatedLots.min(maxAdditionalLots)) < 0;

                    // Проверяем минимальный размер добавления
                    BigDecimal additionalValue = additionalLots.multiply(entryPrice);
                    if (additionalValue.compareTo(minPositionSize) < 0) {
                        logger.warn("⚠️ Размер добавления к позиции ({} {}) меньше минимально допустимого ({} {})",
                                additionalValue.toPlainString(), instrument.currency(),
                                minPositionSize.toPlainString(), instrument.currency());
                        return new PositionSizeResult(false, BigDecimal.ZERO,
                                String.format("Размер добавления к позиции (%.2f %s) меньше минимально допустимого (%.2f %s)",
                                        additionalValue, instrument.currency(), minPositionSize, instrument.currency()), null, null, null);
                    }

                    if (additionalLots.compareTo(BigDecimal.ZERO) <= 0) {
                        logger.warn("⚠️ Невозможно увеличить позицию: недостаточно средств или достигнут лимит");
                        return new PositionSizeResult(false, BigDecimal.ZERO,
                                "Невозможно увеличить позицию: недостаточно средств или достигнут лимит размера", null, null, null);
                    }

                    lotsToTrade = additionalLots;
                    newPositionLotsOnly = additionalLots; // Дополнительные лоты для расчета требуемых средств

                    // Логирование с указанием частичного исполнения если применимо
                    if (isPartialFillDueToFunds && calculatedLots.compareTo(BigDecimal.ZERO) > 0) {
                        BigDecimal fillPercentage = additionalLots
                                .multiply(new BigDecimal("100"))
                                .divide(calculatedLots, 1, RoundingMode.HALF_UP);
                        logger.warn("⚠️ Частичное исполнение увеличения позиции: {} из {} лотов ({}% от расчетного размера)",
                                additionalLots.toPlainString(), calculatedLots.toPlainString(), fillPercentage.toPlainString());
                        logger.info("➕ Увеличение позиции на {} лотов (итого будет {} лотов) - частичное исполнение из-за нехватки средств",
                                additionalLots.toPlainString(), currentLots.add(additionalLots).toPlainString());
                    } else {
                        logger.info("➕ Увеличение позиции на {} лотов (итого будет {} лотов)",
                                additionalLots.toPlainString(), currentLots.add(additionalLots).toPlainString());
                    }
                }
            } else {
                // Нет открытой позиции - открываем новую
                logger.debug("🆕 Открытие новой позиции");

                // Проверяем доступные средства для новой позиции
                BigDecimal affordableLots = availableCurrencyBalance.divide(entryPrice, 0, RoundingMode.DOWN);
                lotsToTrade = calculatedLots.min(affordableLots);
                newPositionLotsOnly = lotsToTrade; // Новая позиция для расчета требуемых средств

                // Проверяем, происходит ли частичное исполнение из-за нехватки средств
                boolean isPartialFill = affordableLots.compareTo(calculatedLots) < 0;

                // Проверяем минимальный размер позиции
                BigDecimal newPositionValue = lotsToTrade.multiply(entryPrice);
                if (newPositionValue.compareTo(minPositionSize) < 0) {
                    logger.warn("⚠️ Недостаточно средств для открытия позиции (требуется мин. {} {}, доступно {} {})",
                            minPositionSize.toPlainString(), instrument.currency(),
                            newPositionValue.toPlainString(), instrument.currency());
                    return new PositionSizeResult(false, BigDecimal.ZERO,
                            String.format("Недостаточно средств для открытия позиции (требуется мин. %.2f %s, доступно %.2f %s)",
                                    minPositionSize, instrument.currency(), newPositionValue, instrument.currency()), null, null, null);
                }

                // Логирование с указанием частичного исполнения если применимо
                if (isPartialFill && calculatedLots.compareTo(BigDecimal.ZERO) > 0) {
                    BigDecimal fillPercentage = lotsToTrade
                            .multiply(new BigDecimal("100"))
                            .divide(calculatedLots, 1, RoundingMode.HALF_UP);
                    logger.warn("⚠️ Частичное исполнение: открытие {} из {} лотов ({}% от расчетного размера)",
                            lotsToTrade.toPlainString(), calculatedLots.toPlainString(), fillPercentage.toPlainString());
                    logger.info("🆕 Открытие новой позиции: {} лотов на сумму {} {} - частичное исполнение из-за нехватки средств",
                            lotsToTrade.toPlainString(), newPositionValue.toPlainString(), instrument.currency());
                } else {
                    logger.info("🆕 Открытие новой позиции: {} лотов на сумму {} {}",
                            lotsToTrade.toPlainString(), newPositionValue.toPlainString(), instrument.currency());
                }
            }

            // Финальная проверка: количество лотов должно быть ненулевым
            // Для реверсных сделок lotsToTrade может быть отрицательным (только закрытие)
            if (lotsToTrade.compareTo(BigDecimal.ZERO) == 0) {
                return new PositionSizeResult(false, BigDecimal.ZERO, "Количество лотов для сделки равно 0", null, null, null);
            }

            // Примечание: детальная проверка средств и минимального размера уже выполнена
            // в логике неттинга выше для каждого сценария (реверс, увеличение, новая позиция)

            // Расчет требуемых средств и процента от капитала
            // Используем newPositionLotsOnly, чтобы для реверсов учитывать только новую позицию (без закрытия)
            BigDecimal positionSizeInRubles = newPositionLotsOnly.multiply(entryPrice);
            BigDecimal positionPercentage = positionSizeInRubles
                    .divide(totalCapital, 4, RoundingMode.HALF_UP)
                    .multiply(new BigDecimal("100"));

            String description;
            if (lotsToTrade.signum() < 0) {
                // Для закрывающих ордеров (отрицательное количество лотов)
                description = String.format("Закрытие позиции: %.2f %s, %s лотов",
                        lotsToTrade.abs().multiply(entryPrice), instrument.currency(), lotsToTrade.abs().toPlainString());
            } else {
                // Для открывающих/увеличивающих ордеров
                description = String.format("Позиция: %.2f %s (%.1f%% капитала), %s лотов",
                        positionSizeInRubles, instrument.currency(), positionPercentage, lotsToTrade.toPlainString());
            }

            logger.debug("📊 Расчет ордера: {} лотов (новая позиция: {}), требуется {} {} ({}% капитала)",
                    lotsToTrade.toPlainString(), newPositionLotsOnly.toPlainString(),
                    positionSizeInRubles.toPlainString(), instrument.currency(), positionPercentage.toPlainString());

            return new PositionSizeResult(true, lotsToTrade, description,
                    positionSizeInRubles, maxRiskAmount, positionPercentage);

        } catch (Exception e) {
            logger.error("❌ Ошибка при расчете размера позиции", e);
            return new PositionSizeResult(false, BigDecimal.ZERO,
                    "Ошибка расчета: " + e.getMessage(), null, null, null);
        }
    }

    /**
     * Расчет общей стоимости портфеля с использованием SDK v1.32
     */
    // Файл: src/main/java/com/tradingbot/tinkoff/risk/RiskManager.java

    private BigDecimal calculateTotalPortfolioValue(ru.tinkoff.piapi.core.models.Portfolio portfolio) {
        if (portfolio == null) {
            logger.warn("Портфель не предоставлен для расчета стоимости, возвращен ноль.");
            return BigDecimal.ZERO;
        }

        // 1. Считаем стоимость всех ценных бумаг
        BigDecimal positionsValue = portfolio.getPositions().stream()
                .map(position -> position.getQuantity()
                        .multiply(TinkoffApiConnector.moneyToBigDecimal(position.getCurrentPrice())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        // 2. Считаем стоимость всех валютных остатков
        BigDecimal currenciesValue = TinkoffApiConnector.moneyToBigDecimal(portfolio.getTotalAmountCurrencies());

        BigDecimal totalValue = positionsValue.add(currenciesValue);
        logger.debug("Расчет стоимости портфеля: Позиции={} + Валюта={} = {}", positionsValue, currenciesValue, totalValue);

        return totalValue;
    }


    /**
     * Расчет соотношения риск/прибыль
     */
    private BigDecimal calculateRiskRewardRatio(TradingSignal signal) {
        try {
            BigDecimal entryPrice = signal.getEntryPrice();
            BigDecimal stopLoss = signal.getStopLoss();
            BigDecimal takeProfit = signal.getTakeProfit();

            if (entryPrice == null || stopLoss == null || takeProfit == null) {
                logger.warn("⚠️ Отсутствуют данные для расчета R/R");
                return BigDecimal.ZERO;
            }

            BigDecimal risk = entryPrice.subtract(stopLoss).abs();
            BigDecimal reward = takeProfit.subtract(entryPrice).abs();

            if (risk.compareTo(BigDecimal.ZERO) == 0) {
                logger.warn("⚠️ Нулевой риск при расчете R/R");
                return BigDecimal.ZERO;
            }

            BigDecimal ratio = reward.divide(risk, 2, RoundingMode.HALF_UP);
            logger.debug("📈 Соотношение риск/прибыль: 1:{}", ratio);

            return ratio;

        } catch (Exception e) {
            logger.error("❌ Ошибка расчета R/R", e);
            return BigDecimal.ZERO;
        }
    }

    /**
     * Проверка концентрации риска
     */
    private ValidationResult checkRiskConcentration(TradingSignal signal, ru.tinkoff.piapi.core.models.Portfolio portfolio) {
        // Здесь можно добавить дополнительные проверки:
        // - Максимальное количество открытых позиций
        // - Концентрация в одном секторе
        // - Корреляция с существующими позициями
        // Пока возвращаем положительный результат

        return ValidationResult.valid(BigDecimal.ZERO, BigDecimal.ZERO, "Концентрация риска в норме");
    }

    // =============== РЕЗУЛЬТИРУЮЩИЕ КЛАССЫ ===============

    @Getter @Setter @AllArgsConstructor
    public static class PositionSizeResult {
        private final boolean valid;
        private final BigDecimal positionSize; // Количество лотов
        private final String description;
        private BigDecimal positionSizeInRubles; // Размер в валюте
        private BigDecimal riskAmount; // Размер риска
        private BigDecimal positionPercentage; // Процент от капитала
    }

    @Getter @AllArgsConstructor
    public static class ValidationResult {
        private final boolean valid;
        private final String message;
        private final BigDecimal lots;
        private final BigDecimal tradeAmount; // <<-- ДОБАВЛЕНО

        public ValidationResult(boolean valid, String message, BigDecimal lots) {
            this(valid, message, lots, BigDecimal.ZERO); // <<-- ИЗМЕНЕНО
        }

        public static ValidationResult invalid(String message) {
            return new ValidationResult(false, message, BigDecimal.ZERO, BigDecimal.ZERO); // <<-- ИЗМЕНЕНО
        }

        public static ValidationResult valid(BigDecimal lots, BigDecimal tradeAmount, String message) {
            return new ValidationResult(true, message, lots, tradeAmount); // <<-- ИЗМЕНЕНО
        }
    }
}
