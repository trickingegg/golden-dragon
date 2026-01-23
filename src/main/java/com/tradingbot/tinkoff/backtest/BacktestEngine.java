package com.tradingbot.tinkoff.backtest;

import com.tradingbot.tinkoff.model.TradableInstrument;
import com.tradingbot.tinkoff.model.TradingSignal;
import com.tradingbot.tinkoff.strategy.VWAPEMAStrategy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.ta4j.core.Bar;
import org.ta4j.core.BarSeries;
import org.ta4j.core.num.Num;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Ядро движка бэктестирования торговых стратегий
 * Выполняет симуляцию торговли на исторических данных с учетом сигналов стратегии
 */
public class BacktestEngine {
    private static final Logger logger = LoggerFactory.getLogger(BacktestEngine.class);

    // Параметры по умолчанию
    private static final BigDecimal DEFAULT_INITIAL_CAPITAL = new BigDecimal("100000");
    private static final BigDecimal DEFAULT_COMMISSION_RATE = new BigDecimal("0.0005"); // 0.05%
    private static final int DEFAULT_POSITION_SIZE = 1; // Количество лотов
    private static final int MIN_BARS_REQUIRED = 30;

    // Конфигурация бэктеста
    private final BigDecimal initialCapital;
    private final BigDecimal commissionRate;
    private final int positionSize;

    // Счетчик сделок
    private final AtomicInteger tradeCounter = new AtomicInteger(0);

    // Текущее состояние позиции
    private BacktestTrade currentPosition;
    private BigDecimal currentCapital;

    /**
     * Конструктор с параметрами по умолчанию
     */
    public BacktestEngine() {
        this(DEFAULT_INITIAL_CAPITAL, DEFAULT_COMMISSION_RATE, DEFAULT_POSITION_SIZE);
    }

    /**
     * Конструктор с настраиваемыми параметрами
     */
    public BacktestEngine(BigDecimal initialCapital, BigDecimal commissionRate, int positionSize) {
        this.initialCapital = initialCapital;
        this.commissionRate = commissionRate;
        this.positionSize = positionSize;
        this.currentCapital = initialCapital;

        logger.info("✅ BacktestEngine инициализирован: капитал={}, комиссия={}%, размер позиции={} лотов",
                initialCapital, commissionRate.multiply(BigDecimal.valueOf(100)), positionSize);
    }

    /**
     * Запускает бэктест стратегии на исторических данных
     *
     * @param barSeries Исторические данные (свечи)
     * @param strategy Стратегия для тестирования
     * @param instrument Торговый инструмент
     * @return Результат бэктестирования
     */
    public BacktestResult runBacktest(BarSeries barSeries, VWAPEMAStrategy strategy,
                                      TradableInstrument instrument) {

        String backtestId = generateBacktestId();
        logger.info("🚀 Запуск бэктеста {} для {} на {} свечах",
                backtestId, instrument.name(), barSeries.getBarCount());

        // Проверка достаточности данных
        if (barSeries.getBarCount() < MIN_BARS_REQUIRED) {
            logger.error("❌ Недостаточно данных для бэктеста. Требуется минимум {} свечей, получено: {}",
                    MIN_BARS_REQUIRED, barSeries.getBarCount());
            return createFailedResult(backtestId, instrument, barSeries,
                    "Недостаточно исторических данных");
        }

        // Инициализация результата
        ZonedDateTime startDate = instantToZonedDateTime(barSeries.getFirstBar().getEndTime());
        ZonedDateTime endDate = instantToZonedDateTime(barSeries.getLastBar().getEndTime());
        BacktestResult result = new BacktestResult(backtestId, instrument, "VWAPEMAStrategy",
                startDate, endDate, initialCapital);

        // Сброс состояния движка
        resetEngineState();

        try {
            // Основной цикл бэктеста
            executeBacktestLoop(barSeries, strategy, instrument, result);

            // Закрываем открытую позицию в конце периода, если есть
            closeOpenPositionAtEnd(barSeries, result);

            // Финализация результата
            result.complete(BacktestResult.BacktestStatus.COMPLETED);

            // Рассчитываем метрики производительности
            result.calculateMetrics();

            logger.info("✅ Бэктест {} завершен. Сделок: {}, Итоговый капитал: {}, P&L: {}, Win Rate: {}%",
                    backtestId, result.getTotalTrades(), result.getFinalCapital(),
                    result.getTotalProfitLoss(), String.format("%.2f", result.getWinRate()));

        } catch (Exception e) {
            logger.error("❌ Ошибка во время бэктеста {}: {}", backtestId, e.getMessage(), e);
            result.complete(BacktestResult.BacktestStatus.FAILED);
            result.setNotes("Ошибка: " + e.getMessage());
        }

        return result;
    }

    /**
     * Основной цикл выполнения бэктеста
     */
    private void executeBacktestLoop(BarSeries barSeries, VWAPEMAStrategy strategy,
                                     TradableInstrument instrument, BacktestResult result) {

        int startIndex = Math.max(0, strategy.getUnstablePeriod());
        int endIndex = barSeries.getEndIndex();

        logger.debug("📊 Начало симуляции с индекса {} до {}", startIndex, endIndex);

        for (int i = startIndex; i <= endIndex; i++) {
            result.setCandlesProcessed(i - startIndex + 1);

            Bar currentBar = barSeries.getBar(i);
            Num currentPrice = currentBar.getClosePrice();
            ZonedDateTime currentTime = instantToZonedDateTime(currentBar.getEndTime());

            // Проверяем условия закрытия существующей позиции
            if (currentPosition != null) {
                checkAndClosePosition(currentBar, result);
            }

            // Генерируем сигнал от стратегии, если нет открытой позиции
            if (currentPosition == null) {
                TradingSignal signal = strategy.analyzeSignal(instrument);

                if (signal.getSignalType() != TradingSignal.SignalType.HOLD) {
                    openPosition(signal, currentPrice, currentTime, instrument, result);
                }
            }
        }
    }

    /**
     * Открывает новую позицию на основе торгового сигнала
     */
    private void openPosition(TradingSignal signal, Num currentPrice, ZonedDateTime currentTime,
                             TradableInstrument instrument, BacktestResult result) {

        BacktestTrade.TradeType tradeType = signal.getSignalType() == TradingSignal.SignalType.BUY ?
                BacktestTrade.TradeType.BUY : BacktestTrade.TradeType.SELL;

        BigDecimal entryPrice = convertNumToBigDecimal(currentPrice);
        int tradeId = tradeCounter.incrementAndGet();

        currentPosition = new BacktestTrade(tradeId, instrument, tradeType,
                entryPrice, currentTime, positionSize);

        // Устанавливаем уровни из сигнала
        if (signal.getStopLoss() != null) {
            currentPosition.setStopLoss(signal.getStopLoss());
        }
        if (signal.getTakeProfit() != null) {
            currentPosition.setTakeProfit(signal.getTakeProfit());
        }

        // Рассчитываем комиссию за вход
        BigDecimal entryCommission = calculateCommission(entryPrice, positionSize);
        currentPosition.setCommission(entryCommission);

        logger.debug("📈 Открыта позиция #{}: {} {} по цене {} в {}",
                tradeId, tradeType, instrument.name(), entryPrice, currentTime);
    }

    /**
     * Проверяет и закрывает позицию если выполнены условия выхода
     */
    private void checkAndClosePosition(Bar currentBar, BacktestResult result) {
        if (currentPosition == null) {
            return;
        }

        Num highPrice = currentBar.getHighPrice();
        Num lowPrice = currentBar.getLowPrice();
        Num closePrice = currentBar.getClosePrice();
        ZonedDateTime currentTime = instantToZonedDateTime(currentBar.getEndTime());

        BigDecimal exitPrice = null;
        String exitReason = null;

        // Проверяем Stop Loss
        if (currentPosition.getStopLoss() != null) {
            BigDecimal stopLoss = currentPosition.getStopLoss();

            if (currentPosition.getTradeType() == BacktestTrade.TradeType.BUY) {
                if (convertNumToBigDecimal(lowPrice).compareTo(stopLoss) <= 0) {
                    exitPrice = stopLoss;
                    exitReason = "Stop Loss";
                }
            } else {
                if (convertNumToBigDecimal(highPrice).compareTo(stopLoss) >= 0) {
                    exitPrice = stopLoss;
                    exitReason = "Stop Loss";
                }
            }
        }

        // Проверяем Take Profit (если не сработал SL)
        if (exitPrice == null && currentPosition.getTakeProfit() != null) {
            BigDecimal takeProfit = currentPosition.getTakeProfit();

            if (currentPosition.getTradeType() == BacktestTrade.TradeType.BUY) {
                if (convertNumToBigDecimal(highPrice).compareTo(takeProfit) >= 0) {
                    exitPrice = takeProfit;
                    exitReason = "Take Profit";
                }
            } else {
                if (convertNumToBigDecimal(lowPrice).compareTo(takeProfit) <= 0) {
                    exitPrice = takeProfit;
                    exitReason = "Take Profit";
                }
            }
        }

        // Закрываем позицию если сработало условие выхода
        if (exitPrice != null) {
            closePosition(exitPrice, currentTime, result, exitReason);
        }
    }

    /**
     * Закрывает текущую позицию
     */
    private void closePosition(BigDecimal exitPrice, ZonedDateTime exitTime,
                               BacktestResult result, String reason) {
        if (currentPosition == null) {
            return;
        }

        // Добавляем комиссию за выход
        BigDecimal exitCommission = calculateCommission(exitPrice, positionSize);
        BigDecimal totalCommission = currentPosition.getCommission().add(exitCommission);
        currentPosition.setCommission(totalCommission);

        // Закрываем сделку
        currentPosition.close(exitPrice, exitTime);

        // Обновляем капитал
        currentCapital = currentCapital.add(currentPosition.getProfitLoss());

        logger.debug("📉 Закрыта позиция #{}: {} по цене {} ({}) P&L: {}",
                currentPosition.getTradeId(), reason, exitPrice, exitTime,
                currentPosition.getProfitLoss());

        // Добавляем сделку в результат
        result.addTrade(currentPosition);

        // Сбрасываем текущую позицию
        currentPosition = null;
    }

    /**
     * Закрывает открытую позицию в конце бэктеста
     */
    private void closeOpenPositionAtEnd(BarSeries barSeries, BacktestResult result) {
        if (currentPosition != null) {
            Bar lastBar = barSeries.getLastBar();
            BigDecimal closePrice = convertNumToBigDecimal(lastBar.getClosePrice());
            ZonedDateTime endTime = instantToZonedDateTime(lastBar.getEndTime());

            closePosition(closePrice, endTime, result, "Конец периода");
        }
    }

    /**
     * Рассчитывает комиссию за сделку
     */
    private BigDecimal calculateCommission(BigDecimal price, int quantity) {
        return price.multiply(BigDecimal.valueOf(quantity))
                .multiply(commissionRate)
                .setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Конвертирует Num в BigDecimal
     */
    private BigDecimal convertNumToBigDecimal(Num num) {
        return new BigDecimal(num.toString());
    }

    /**
     * Конвертирует Instant в ZonedDateTime (используется системная зона)
     */
    private ZonedDateTime instantToZonedDateTime(Instant instant) {
        return ZonedDateTime.ofInstant(instant, ZoneId.systemDefault());
    }

    /**
     * Генерирует уникальный ID для бэктеста
     */
    private String generateBacktestId() {
        return "BT-" + UUID.randomUUID().toString().substring(0, 8);
    }

    /**
     * Сбрасывает состояние движка для нового бэктеста
     */
    private void resetEngineState() {
        this.currentPosition = null;
        this.currentCapital = initialCapital;
        this.tradeCounter.set(0);

        logger.debug("🔄 Состояние движка сброшено");
    }

    /**
     * Создает результат с ошибкой
     */
    private BacktestResult createFailedResult(String backtestId, TradableInstrument instrument,
                                              BarSeries barSeries, String errorMessage) {
        ZonedDateTime startDate = barSeries.getBarCount() > 0 ?
                instantToZonedDateTime(barSeries.getFirstBar().getEndTime()) : ZonedDateTime.now();
        ZonedDateTime endDate = barSeries.getBarCount() > 0 ?
                instantToZonedDateTime(barSeries.getLastBar().getEndTime()) : ZonedDateTime.now();

        BacktestResult result = new BacktestResult(backtestId, instrument, "VWAPEMAStrategy",
                startDate, endDate, initialCapital);
        result.complete(BacktestResult.BacktestStatus.FAILED);
        result.setNotes(errorMessage);

        return result;
    }

    // Геттеры для параметров конфигурации

    public BigDecimal getInitialCapital() {
        return initialCapital;
    }

    public BigDecimal getCommissionRate() {
        return commissionRate;
    }

    public int getPositionSize() {
        return positionSize;
    }

    public BacktestTrade getCurrentPosition() {
        return currentPosition;
    }

    public BigDecimal getCurrentCapital() {
        return currentCapital;
    }
}
