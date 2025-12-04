package com.tradingbot.tinkoff.service;

import com.tradingbot.tinkoff.api.TinkoffApiConnector;
import com.tradingbot.tinkoff.model.TradableInstrument;
import com.tradingbot.tinkoff.model.TradingSignal;
import com.tradingbot.tinkoff.processor.InstrumentProcessor;
import com.tradingbot.tinkoff.strategy.MultiStrategyManager;
import com.tradingbot.tinkoff.tracking.SignalTracker;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ru.tinkoff.piapi.contract.v1.CandleInterval;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;

/**
 * Manages InstrumentProcessor lifecycle, trading signal coordination,
 * and order execution orchestration.
 */
@Slf4j
public class TradingOrchestrator {

    private static final Logger logger = LoggerFactory.getLogger(TradingOrchestrator.class);

    private final ApiServiceManager apiServiceManager;
    private final ExecutorService backgroundExecutor;
    private final Consumer<String> logCallback;

    // Trading components
    private final Map<String, InstrumentProcessor> activeProcessors = new ConcurrentHashMap<>();
    private MultiStrategyManager multiStrategyManager;
    private volatile boolean isTrading = false;

    // AI Trading components
    private com.tradingbot.tinkoff.ai.AITradingEngine aiTradingEngine;
    private final Map<String, com.tradingbot.tinkoff.ai.InstrumentAIState> aiInstrumentStates = new ConcurrentHashMap<>();
    private final Map<String, com.tradingbot.tinkoff.ai.AITradingPerformance> aiPerformanceByInstrument = new ConcurrentHashMap<>();

    public TradingOrchestrator(ApiServiceManager apiServiceManager, ExecutorService backgroundExecutor, Consumer<String> logCallback) {
        this.apiServiceManager = apiServiceManager;
        this.backgroundExecutor = backgroundExecutor;
        this.logCallback = logCallback;

        // Initialize strategy manager
        this.multiStrategyManager = new MultiStrategyManager(new org.ta4j.core.BaseBarSeriesBuilder().withName("temp").build());
    }

    /**
     * Start trading for selected instruments with specified strategies
     */
    public void startTrading(List<TradableInstrument> instruments, List<String> selectedStrategies,
                           CandleInterval interval) {
        if (isTrading) {
            log("⚠️ Trading already active");
            return;
        }

        if (instruments.isEmpty()) {
            log("❌ No instruments selected for trading");
            return;
        }

        if (selectedStrategies.isEmpty()) {
            log("❌ No strategies selected for trading");
            return;
        }

        log(String.format("🚀 Starting trading strategies for %d instruments...", instruments.size()));
        isTrading = true;

        Duration barDuration = Duration.ofMinutes(interval.getNumber());

        for (TradableInstrument instrument : instruments) {
            try {
                // Create processor for each instrument
                InstrumentProcessor processor = createInstrumentProcessor(instrument, selectedStrategies);
                activeProcessors.put(instrument.identifier(), processor);
                processor.start(interval, barDuration);

                log(String.format("✅ Started trading for %s with strategies: %s",
                    instrument.name(), String.join(", ", selectedStrategies)));

            } catch (Exception e) {
                log(String.format("❌ Failed to start trading for %s: %s", instrument.name(), e.getMessage()));
                logger.error("Error starting trading for instrument " + instrument.name(), e);
            }
        }

        log(String.format("✅ Trading started for %d/%d instruments", activeProcessors.size(), instruments.size()));
    }

    /**
     * Stop all trading activities
     */
    public void stopTrading() {
        if (!isTrading) {
            return;
        }

        log("🛑 Stopping all trading strategies...");
        isTrading = false;

        // Stop all processors
        activeProcessors.values().forEach(processor -> {
            try {
                processor.stop();
            } catch (Exception e) {
                log(String.format("⚠️ Error stopping processor: %s", e.getMessage()));
                logger.error("Error stopping instrument processor", e);
            }
        });

        activeProcessors.clear();

        // Stop AI trading if active
        if (aiTradingEngine != null) {
            try {
                aiTradingEngine.stopAutonomousTrading();
            } catch (Exception e) {
                logger.error("Error stopping AI trading engine", e);
            }
        }

        log("✅ All trading strategies stopped");
    }

    /**
     * Create InstrumentProcessor with AI integration if enabled
     */
    private InstrumentProcessor createInstrumentProcessor(TradableInstrument instrument, List<String> selectedStrategies) {
        if (aiTradingEngine != null) {
            // Create processor with AI integration
            return new InstrumentProcessor(
                    instrument,
                    apiServiceManager.getApiConnector(),
                    apiServiceManager.getSignalTracker(),
                    backgroundExecutor,
                    this::log,
                    getTradingSignalsObservable(), // We'll need to expose this from MainController
                    selectedStrategies,
                    aiTradingEngine,
                    aiInstrumentStates,
                    aiPerformanceByInstrument,
                    true // AI integration enabled
            );
        } else {
            // Create standard processor without AI
            return new InstrumentProcessor(
                    instrument,
                    apiServiceManager.getApiConnector(),
                    apiServiceManager.getSignalTracker(),
                    backgroundExecutor,
                    this::log,
                    getTradingSignalsObservable(), // We'll need to expose this from MainController
                    selectedStrategies
            );
        }
    }

    /**
     * Get active processors count
     */
    public int getActiveProcessorsCount() {
        return activeProcessors.size();
    }

    /**
     * Check if trading is active
     */
    public boolean isTrading() {
        return isTrading;
    }

    /**
     * Get strategy manager
     */
    public MultiStrategyManager getStrategyManager() {
        return multiStrategyManager;
    }

    /**
     * Set AI trading engine
     */
    public void setAiTradingEngine(com.tradingbot.tinkoff.ai.AITradingEngine aiTradingEngine) {
        this.aiTradingEngine = aiTradingEngine;
    }

    /**
     * Handle AI decision
     */
    public void handleAIDecision(com.tradingbot.tinkoff.ai.TradingDecision decision) {
        // Route AI decision to appropriate instrument processor
        String instrumentKey = decision.getInstrument().identifier();
        InstrumentProcessor processor = activeProcessors.get(instrumentKey);

        if (processor != null) {
            processor.processAIDecision(decision);
            log(String.format("🤖 AI decision routed to %s: %s", decision.getInstrument().name(), decision.getAction().name()));
        } else {
            log(String.format("⚠️ No active processor found for %s", decision.getInstrument().name()));
        }
    }

    /**
     * Get trading signals observable (placeholder - should be provided by MainController)
     */
    private java.util.List<TradingSignal> getTradingSignalsObservable() {
        // This needs to be provided by MainController as a callback or interface
        // For now, return empty list
        return new java.util.concurrent.CopyOnWriteArrayList<>();
    }

    /**
     * Simple logging method for compatibility
     */
    private void log(String message) {
        if (logCallback != null) {
            logCallback.accept(message);
        } else {
            logger.info(message);
        }
    }
}