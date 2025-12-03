package com.tradingbot.tinkoff.ai;

import com.tradingbot.tinkoff.model.TradingSignal;
import com.tradingbot.tinkoff.model.TradableInstrument;
import com.tradingbot.tinkoff.model.OrderInfo;
import com.tradingbot.tinkoff.strategy.MultiStrategyManager;
import com.tradingbot.tinkoff.monitoring.MetricsCollector;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * AI Trading Engine - Core autonomous trading system
 * Responsible for strategy selection, market analysis, trade decisions, and performance monitoring
 */
@Slf4j
public class AITradingEngine {

    // AI Components
    private final StrategyOptimizer strategyOptimizer;
    private final MarketAnalyzer marketAnalyzer;
    private final DecisionEngine decisionEngine;
    private final PerformanceMonitor performanceMonitor;
    private final RiskProtector riskProtector;

    // Trading state
    private final Map<String, InstrumentAIState> instrumentStates = new ConcurrentHashMap<>();
    private final Map<String, AITradingPerformance> performanceByInstrument = new ConcurrentHashMap<>();

    // Configuration
    private final AITradingConfig config;

    // Execution
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(4);
    private volatile boolean isRunning = false;

    public AITradingEngine(AITradingConfig config, MetricsCollector metricsCollector) {
        this.config = config;
        this.strategyOptimizer = new StrategyOptimizer(config);
        this.marketAnalyzer = new MarketAnalyzer(config, metricsCollector);
        this.decisionEngine = new DecisionEngine(config, metricsCollector);
        this.performanceMonitor = new PerformanceMonitor(config, metricsCollector);
        this.riskProtector = new RiskProtector(config, metricsCollector);

        log.info("AI Trading Engine initialized with config: {}", config);
    }

    /**
     * Start autonomous trading for specified instruments
     */
    public void startAutonomousTrading(List<TradableInstrument> instruments, MultiStrategyManager strategyManager) {
        if (isRunning) {
            log.warn("AI Trading Engine is already running");
            return;
        }

        isRunning = true;

        // Initialize AI state for each instrument
        for (TradableInstrument instrument : instruments) {
            initializeInstrumentAI(instrument, strategyManager);
        }

        // Start AI decision cycles
        startAIDecisionCycles();

        // Start performance monitoring
        startPerformanceMonitoring();

        // Start risk protection
        startRiskProtection();

        log.info("AI Trading Engine started for {} instruments", instruments.size());
    }

    /**
     * Stop autonomous trading
     */
    public void stopAutonomousTrading() {
        isRunning = false;
        scheduler.shutdown();

        try {
            if (!scheduler.awaitTermination(10, TimeUnit.SECONDS)) {
                scheduler.shutdownNow();
            }
        } catch (InterruptedException e) {
            scheduler.shutdownNow();
            Thread.currentThread().interrupt();
        }

        // Close all open positions managed by AI
        closeAIPositions();

        log.info("AI Trading Engine stopped");
    }

    /**
     * Process new market data and make trading decisions
     */
    public void processMarketData(TradableInstrument instrument, List<Object> marketData) {
        if (!isRunning) return;

        String instrumentKey = instrument.identifier();
        InstrumentAIState state = instrumentStates.get(instrumentKey);
        if (state == null) return;

        try {
            // Analyze market conditions
            MarketAnalysisResult analysis = marketAnalyzer.analyzeMarket(instrument, marketData, state);

            // Optimize strategy parameters based on current conditions
            StrategyOptimization optimization = strategyOptimizer.optimizeStrategy(instrument, analysis, state);

            // Make trading decision
            TradingDecision decision = decisionEngine.makeDecision(instrument, analysis, optimization, state);

            // Execute decision if it meets criteria
            if (decision.shouldExecute()) {
                executeTradingDecision(instrument, decision, state);
            }

            // Update AI state
            state.updateLastAnalysis(LocalDateTime.now());
            state.recordDecision(decision);

        } catch (Exception e) {
            log.error("Error processing market data for instrument: {}", instrumentKey, e);
            state.recordError(e);
        }
    }

    /**
     * Process trade execution results and learn from them
     */
    public void processTradeResult(TradableInstrument instrument, TradeResult result) {
        String instrumentKey = instrument.identifier();
        InstrumentAIState state = instrumentStates.get(instrumentKey);
        if (state == null) return;

        try {
            // Update performance tracking
            performanceMonitor.recordTradeResult(instrument, result, state);

            // Update strategy performance
            state.updateStrategyPerformance(result);

            // Trigger strategy re-evaluation if performance is poor
            if (shouldReevaluateStrategy(state)) {
                strategyOptimizer.requestReoptimization(instrument, state);
            }

            // Check risk protection
            riskProtector.evaluateTradeResult(instrument, result, state);

            log.debug("Processed trade result for {}: P&L={}, WinRate={}",
                    instrumentKey, result.getProfitLoss(), result.getWinRate());

        } catch (Exception e) {
            log.error("Error processing trade result for instrument: {}", instrumentKey, e);
        }
    }

    /**
     * Get current AI status and performance
     */
    public AIStatus getStatus() {
        AIStatus status = new AIStatus();
        status.setRunning(isRunning);
        status.setActiveInstruments(instrumentStates.size());
        status.setTotalTrades(getTotalTrades());
        status.setTotalProfitLoss(getTotalProfitLoss());
        status.setWinRate(calculateOverallWinRate());
        status.setActivePositions(getActivePositionsCount());
        status.setRiskProtectorActive(riskProtector.isActive());

        // Performance by instrument
        Map<String, AITradingPerformance> performanceCopy = new HashMap<>(performanceByInstrument);
        status.setPerformanceByInstrument(performanceCopy);

        return status;
    }

    /**
     * Manually override AI decision
     */
    public void overrideDecision(TradableInstrument instrument, TradingDecision decision) {
        String instrumentKey = instrument.identifier();
        InstrumentAIState state = instrumentStates.get(instrumentKey);
        if (state != null) {
            state.recordManualOverride(decision);
            executeTradingDecision(instrument, decision, state);
            log.info("Manual override executed for {}: {}", instrumentKey, decision.getAction());
        }
    }

    // Private methods

    private void initializeInstrumentAI(TradableInstrument instrument, MultiStrategyManager strategyManager) {
        String instrumentKey = instrument.identifier();

        InstrumentAIState state = new InstrumentAIState(instrument, strategyManager, config);
        instrumentStates.put(instrumentKey, state);

        AITradingPerformance performance = new AITradingPerformance(instrument);
        performanceByInstrument.put(instrumentKey, performance);

        log.info("Initialized AI state for instrument: {}", instrumentKey);
    }

    private void startAIDecisionCycles() {
        // High-frequency decision cycle (every 5 seconds)
        scheduler.scheduleAtFixedRate(this::performAIDecisionCycle, 0, 5, TimeUnit.SECONDS);

        // Strategy optimization cycle (every minute)
        scheduler.scheduleAtFixedRate(this::performStrategyOptimization, 1, 1, TimeUnit.MINUTES);

        // Performance evaluation cycle (every 5 minutes)
        scheduler.scheduleAtFixedRate(this::performPerformanceEvaluation, 2, 5, TimeUnit.MINUTES);
    }

    private void startPerformanceMonitoring() {
        scheduler.scheduleAtFixedRate(() -> {
            try {
                Map<String, AITradingPerformance> currentPerformance =
                    performanceMonitor.getCurrentPerformance(instrumentStates, performanceByInstrument);

                log.info("AI Performance Summary: {}", summarizePerformance(currentPerformance));

            } catch (Exception e) {
                log.error("Error in performance monitoring", e);
            }
        }, 3, 2, TimeUnit.MINUTES);
    }

    private void startRiskProtection() {
        scheduler.scheduleAtFixedRate(() -> {
            try {
                riskProtector.evaluateRiskLevels(instrumentStates, performanceByInstrument);

                // Check if any instruments need intervention
                List<String> riskyInstruments = riskProtector.getRiskyInstruments();
                if (!riskyInstruments.isEmpty()) {
                    log.warn("Risk protection triggered for instruments: {}", riskyInstruments);
                    handleRiskProtection(riskyInstruments);
                }

            } catch (Exception e) {
                log.error("Error in risk protection", e);
            }
        }, 4, 1, TimeUnit.MINUTES);
    }

    private void performAIDecisionCycle() {
        if (!isRunning) return;

        instrumentStates.forEach((instrumentKey, state) -> {
            try {
                // Check if AI should be active for this instrument
                if (shouldTradeInstrument(state)) {
                    // Request immediate analysis and decision
                    marketAnalyzer.requestAnalysis(state.getInstrument(), state);
                }
            } catch (Exception e) {
                log.error("Error in AI decision cycle for instrument: {}", instrumentKey, e);
            }
        });
    }

    private void performStrategyOptimization() {
        if (!isRunning) return;

        instrumentStates.forEach((instrumentKey, state) -> {
            try {
                if (state.shouldOptimizeStrategy()) {
                    strategyOptimizer.optimizeStrategyAsync(state.getInstrument(), state);
                }
            } catch (Exception e) {
                log.error("Error in strategy optimization for instrument: {}", instrumentKey, e);
            }
        });
    }

    private void performPerformanceEvaluation() {
        if (!isRunning) return;

        performanceMonitor.evaluateOverallPerformance(instrumentStates, performanceByInstrument);

        // Identify underperforming instruments
        List<String> underperforming = performanceMonitor.getUnderperformingInstruments();
        if (!underperforming.isEmpty()) {
            log.info("Underperforming instruments identified: {}", underperforming);

            underperforming.forEach(instrumentKey -> {
                InstrumentAIState state = instrumentStates.get(instrumentKey);
                if (state != null) {
                    strategyOptimizer.requestReoptimization(state.getInstrument(), state);
                }
            });
        }
    }

    private void executeTradingDecision(TradableInstrument instrument, TradingDecision decision, InstrumentAIState state) {
        try {
            if (decision.getAction() == TradingDecision.Action.ENTER_LONG ||
                decision.getAction() == TradingDecision.Action.ENTER_SHORT) {

                // Validate decision against risk management
                if (riskProtector.validateTrade(instrument, decision, state)) {
                    executeEntry(instrument, decision, state);
                } else {
                    log.warn("Trade rejected by risk protector: {} {}",
                            instrument.identifier(), decision.getAction());
                }

            } else if (decision.getAction() == TradingDecision.Action.EXIT_LONG ||
                       decision.getAction() == TradingDecision.Action.EXIT_SHORT) {

                executeExit(instrument, decision, state);
            }

            // Record decision for learning
            state.recordExecution(decision);

        } catch (Exception e) {
            log.error("Error executing trading decision for instrument: {}", instrument.identifier(), e);
            state.recordExecutionError(e);
        }
    }

    private void executeEntry(TradableInstrument instrument, TradingDecision decision, InstrumentAIState state) {
        // This would integrate with the existing trading infrastructure
        log.info("AI Entry Decision: {} {} at confidence: {:.2f}, risk: {:.2f}",
                instrument.name(), decision.getAction(), decision.getConfidence(), decision.getRiskLevel());

        // Implementation would call existing order placement methods
        // For now, we'll simulate the execution
        simulateEntryExecution(instrument, decision, state);
    }

    private void executeExit(TradableInstrument instrument, TradingDecision decision, InstrumentAIState state) {
        log.info("AI Exit Decision: {} {} at confidence: {:.2f}",
                instrument.name(), decision.getAction(), decision.getConfidence());

        // Implementation would call existing order placement methods
        // For now, we'll simulate the execution
        simulateExitExecution(instrument, decision, state);
    }

    private void simulateEntryExecution(TradableInstrument instrument, TradingDecision decision, InstrumentAIState state) {
        // Simulate trade execution for demo purposes
        LocalDateTime now = LocalDateTime.now();
        state.setLastEntryTime(now);
        state.setCurrentPosition(decision.getAction() == TradingDecision.Action.ENTER_LONG);

        log.debug("Simulated entry execution for {}", instrument.identifier());
    }

    private void simulateExitExecution(TradableInstrument instrument, TradingDecision decision, InstrumentAIState state) {
        // Simulate trade execution for demo purposes
        state.setLastEntryTime(null);
        state.setCurrentPosition(false);

        log.debug("Simulated exit execution for {}", instrument.identifier());
    }

    private boolean shouldTradeInstrument(InstrumentAIState state) {
        // Check if enough time has passed since last decision
        if (state.getLastAnalysis() == null) return true;

        long minutesSinceLastAnalysis = ChronoUnit.MINUTES.between(
                state.getLastAnalysis(), LocalDateTime.now());

        return minutesSinceLastAnalysis >= config.getMinimumAnalysisIntervalMinutes();
    }

    private boolean shouldReevaluateStrategy(InstrumentAIState state) {
        AITradingPerformance performance = performanceByInstrument.get(state.getInstrument().identifier());
        return performance != null && performance.getRecentWinRate() < config.getMinReevaluationWinRate();
    }

    private void handleRiskProtection(List<String> riskyInstruments) {
        riskyInstruments.forEach(instrumentKey -> {
            InstrumentAIState state = instrumentStates.get(instrumentKey);
            if (state != null && state.hasOpenPosition()) {
                log.warn("Risk protection: Closing position for {}", instrumentKey);

                // Force exit position
                TradingDecision emergencyExit = new TradingDecision();
                emergencyExit.setAction(state.getCurrentPosition() ?
                        TradingDecision.Action.EXIT_LONG : TradingDecision.Action.EXIT_SHORT);
                emergencyExit.setConfidence(1.0); // Maximum confidence for safety
                emergencyExit.setReason("Risk protection emergency exit");

                executeTradingDecision(state.getInstrument(), emergencyExit, state);
            }
        });
    }

    private void closeAIPositions() {
        instrumentStates.values().stream()
                .filter(InstrumentAIState::hasOpenPosition)
                .forEach(state -> {
                    TradingDecision closeDecision = new TradingDecision();
                    closeDecision.setAction(state.getCurrentPosition() ?
                            TradingDecision.Action.EXIT_LONG : TradingDecision.Action.EXIT_SHORT);
                    closeDecision.setReason("AI shutdown - closing all positions");

                    executeTradingDecision(state.getInstrument(), closeDecision, state);
                });
    }

    // Statistics and reporting methods

    private int getTotalTrades() {
        return performanceByInstrument.values().stream()
                .mapToInt(performance -> performance.getTotalTrades())
                .sum();
    }

    private double getTotalProfitLoss() {
        return performanceByInstrument.values().stream()
                .mapToDouble(performance -> performance.getTotalProfitLoss())
                .sum();
    }

    private double calculateOverallWinRate() {
        int totalTrades = getTotalTrades();
        int totalWins = performanceByInstrument.values().stream()
                .mapToInt(performance -> performance.getWinningTrades())
                .sum();

        return totalTrades > 0 ? (double) totalWins / totalTrades : 0.0;
    }

    private int getActivePositionsCount() {
        return (int) instrumentStates.values().stream()
                .filter(InstrumentAIState::hasOpenPosition)
                .count();
    }

    private String summarizePerformance(Map<String, AITradingPerformance> performance) {
        return performance.entrySet().stream()
                .map(entry -> String.format("%s: P&L=%.2f, WR=%.2f%%",
                        entry.getKey(),
                        entry.getValue().getTotalProfitLoss(),
                        entry.getValue().getWinRate() * 100))
                .collect(Collectors.joining(", "));
    }

    // Getters for external access

    public boolean isRunning() {
        return isRunning;
    }

    public Map<String, InstrumentAIState> getInstrumentStates() {
        return new HashMap<>(instrumentStates);
    }

    public AITradingConfig getConfig() {
        return config;
    }
}