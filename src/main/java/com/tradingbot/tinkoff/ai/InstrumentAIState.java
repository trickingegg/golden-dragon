package com.tradingbot.tinkoff.ai;

import com.tradingbot.tinkoff.model.TradableInstrument;
import com.tradingbot.tinkoff.strategy.MultiStrategyManager;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * AI State for a specific trading instrument
 * Tracks AI learning, decisions, and performance for adaptive behavior
 */
@Data
@Builder
public class InstrumentAIState {

    private final TradableInstrument instrument;
    private final MultiStrategyManager strategyManager;
    private final AITradingConfig config;

    // Current state
    private volatile boolean hasOpenPosition;
    private volatile boolean isCurrentPositionLong; // true for long, false for short
    private volatile String currentStrategy;
    private LocalDateTime lastEntryTime;

    // Performance tracking
    private final Map<String, Double> strategyPerformance = new ConcurrentHashMap<>();
    private final List<TradeHistory> tradeHistory = new ArrayList<>();
    private final AtomicInteger totalTrades = new AtomicInteger(0);
    private final AtomicInteger profitableTrades = new AtomicInteger(0);
    private AtomicInteger consecutiveLosses = new AtomicInteger(0);

    // Learning data
    private final Map<String, List<PatternMatch>> patternHistory = new ConcurrentHashMap<>();
    private final Map<String, MarketCondition> marketConditionHistory = new LinkedHashMap<>();
    private final AtomicReference<MarketCondition> currentMarketCondition = new AtomicReference<>();

    // Decision tracking
    private final List<DecisionHistory> decisionHistory = new ArrayList<>();
    private final AtomicInteger manualOverrides = new AtomicInteger(0);

    // Risk and protection
    private volatile boolean isInRiskProtection;
    private LocalDateTime lastRiskProtectionActivation;
    private String riskProtectionReason;
    private double currentRiskScore;

    // Learning metrics
    private double lastLearningScore = 0.0;
    private LocalDateTime lastLearningUpdate;
    private int adaptationCount = 0;

    // Strategy optimization
    private Map<String, Double> currentParameters = new HashMap<>();
    private LocalDateTime lastOptimization;
    private boolean needsReoptimization = false;

    // Anomaly detection
    private final List<AnomalyDetection> anomalies = new ArrayList<>();
    private boolean hasAnomalies;

    // Metadata
    private final LocalDateTime createdAt;
    private LocalDateTime lastUpdate;
    private String version = "1.0";

    public InstrumentAIState(TradableInstrument instrument, MultiStrategyManager strategyManager, AITradingConfig config) {
        this.instrument = instrument;
        this.strategyManager = strategyManager;
        this.config = config;
        this.createdAt = LocalDateTime.now();
        this.lastUpdate = LocalDateTime.now();
        this.currentRiskScore = calculateInitialRiskScore();
    }

    // Performance tracking methods

    public void updateStrategyPerformance(TradeResult result) {
        String strategy = result.getStrategyUsed();
        if (strategy != null) {
            strategyPerformance.compute(strategy, (key, oldValue) -> {
                double newValue = calculateUpdatedPerformance(oldValue, result);
                return newValue;
            });
        }

        updateTradeHistory(result);
        updateRiskScore();
    }

    public double getStrategyPerformance(String strategy) {
        return strategyPerformance.getOrDefault(strategy, 0.5); // Default to 0.5
    }

    public void recordManualOverride(TradingDecision decision) {
        manualOverrides.incrementAndGet();
        decisionHistory.add(new DecisionHistory(decision, DecisionHistory.Type.MANUAL_OVERRIDE));
        lastUpdate = LocalDateTime.now();
    }

    public void recordExecution(TradingDecision decision) {
        decisionHistory.add(new DecisionHistory(decision, DecisionHistory.Type.AUTO_EXECUTION));
        lastUpdate = LocalDateTime.now();
    }

    public void recordExecutionError(Exception error) {
        decisionHistory.add(new DecisionHistory(error, DecisionHistory.Type.ERROR));
        lastUpdate = LocalDateTime.now();
    }

    public void recordDecision(TradingDecision decision) {
        decisionHistory.add(new DecisionHistory(decision, DecisionHistory.Type.DECISION_MADE));
        lastUpdate = LocalDateTime.now();
    }

    // Risk and protection methods

    public void activateRiskProtection(String reason) {
        isInRiskProtection = true;
        lastRiskProtectionActivation = LocalDateTime.now();
        riskProtectionReason = reason;
        lastUpdate = LocalDateTime.now();

        log.warn("Risk protection activated for {}: {}", instrument.name(), reason);
    }

    public void deactivateRiskProtection() {
        isInRiskProtection = false;
        lastRiskProtectionActivation = null;
        riskProtectionReason = null;
        updateRiskScore();
        lastUpdate = LocalDateTime.now();

        log.info("Risk protection deactivated for {}", instrument.name());
    }

    public boolean shouldOptimizeStrategy() {
        return !needsReoptimization &&
               (lastOptimization == null ||
                ChronoUnit.MINUTES.between(lastOptimization, LocalDateTime.now()) >= config.getMaxStrategyOptimizationIntervalMinutes());
    }

    public void requestReoptimization() {
        needsReoptimization = true;
        lastUpdate = LocalDateTime.now();
    }

    public void completeOptimization(Map<String, Double> newParameters) {
        currentParameters.clear();
        currentParameters.putAll(newParameters);
        needsReoptimization = false;
        lastOptimization = LocalDateTime.now();
        adaptationCount++;
        lastUpdate = LocalDateTime.now();
    }

    // Market condition methods

    public void updateMarketCondition(MarketCondition condition) {
        currentMarketCondition.set(condition);
        marketConditionHistory.put(condition.toString(), condition);

        // Keep history size manageable
        if (marketConditionHistory.size() > 100) {
            String oldestKey = marketConditionHistory.keySet().iterator().next();
            marketConditionHistory.remove(oldestKey);
        }

        lastUpdate = LocalDateTime.now();
    }

    public MarketCondition getCurrentMarketCondition() {
        return currentMarketCondition.get();
    }

    // Pattern recognition methods

    public void addPatternMatch(String patternType, PatternMatch match) {
        patternHistory.computeIfAbsent(patternType, k -> new ArrayList<>()).add(match);

        // Keep pattern history manageable
        List<PatternMatch> patterns = patternHistory.get(patternType);
        if (patterns.size() > 50) {
            patterns.remove(0);
        }

        lastUpdate = LocalDateTime.now();
    }

    // Learning and adaptation methods

    public void updateLearningScore(double score) {
        lastLearningScore = score;
        lastLearningUpdate = LocalDateTime.now();
        lastUpdate = LocalDateTime.now();
    }

    public boolean shouldAdaptStrategy() {
        return lastLearningUpdate != null &&
               ChronoUnit.MINUTES.between(lastLearningUpdate, LocalDateTime.now()) >= 30;
    }

    public void detectAnomaly(AnomalyDetection anomaly) {
        anomalies.add(anomaly);
        hasAnomalies = true;
        lastUpdate = LocalDateTime.now();

        log.warn("Anomaly detected for {}: {}", instrument.name(), anomaly.getDescription());
    }

    // Statistics and reporting methods

    public double getWinRate() {
        int total = totalTrades.get();
        return total > 0 ? (double) profitableTrades.get() / total : 0.0;
    }

    public double getConsecutiveLosses() {
        return consecutiveLosses.get();
    }

    public double getRecentPerformance(int trades) {
        if (tradeHistory.isEmpty()) return 0.0;

        int recentCount = Math.min(trades, tradeHistory.size());
        return tradeHistory.subList(tradeHistory.size() - recentCount, tradeHistory.size()).stream()
                .mapToDouble(trade -> trade.getResult().getProfitLoss())
                .average();
    }

    public String getPerformanceSummary() {
        return String.format("Trades: %d, Win Rate: %.1f%%, Recent P&L: %.2f, Risk Score: %.1f",
                totalTrades.get(),
                getWinRate() * 100,
                getRecentPerformance(20),
                currentRiskScore);
    }

    // Private helper methods

    private double calculateUpdatedPerformance(Double oldValue, TradeResult result) {
        if (oldValue == null) {
            return result.isProfitable() ? 1.0 : 0.0;
        }

        // Exponential moving average with alpha = 0.1
        double alpha = 0.1;
        double resultScore = result.isProfitable() ? 1.0 : 0.0;

        return alpha * resultScore + (1 - alpha) * oldValue;
    }

    private void updateTradeHistory(TradeResult result) {
        tradeHistory.add(new TradeHistory(result));
        totalTrades.incrementAndGet();

        if (result.isProfitable()) {
            profitableTrades.incrementAndGet();
            consecutiveLosses.set(0);
        } else {
            consecutiveLosses.incrementAndGet();
        }

        // Keep history manageable
        if (tradeHistory.size() > 1000) {
            tradeHistory.remove(0);
        }
    }

    private void updateRiskScore() {
        double baseRiskScore = calculateBaseRiskScore();
        double performanceAdjustment = calculatePerformanceAdjustment();
        double anomalyPenalty = hasAnomalies ? 0.2 : 0.0;

        currentRiskScore = Math.max(0.0, Math.min(1.0, baseRiskScore + performanceAdjustment + anomalyPenalty));
    }

    private double calculateInitialRiskScore() {
        return 0.5; // Medium risk for new instruments
    }

    private double calculateBaseRiskScore() {
        double riskScore = 0.5;

        // Adjust for consecutive losses
        int consecutiveLosses = getConsecutiveLosses();
        if (consecutiveLosses > 0) {
            riskScore += Math.min(0.3, consecutiveLosses * 0.1);
        }

        // Adjust for win rate
        double winRate = getWinRate();
        if (winRate < 0.4) {
            riskScore += (0.4 - winRate) * 0.5;
        } else if (winRate > 0.7) {
            riskScore -= (winRate - 0.7) * 0.3;
        }

        // Adjust for recent performance
        double recentPnL = getRecentPerformance(10);
        if (recentPnL < -0.05) { // 5% loss in recent trades
            riskScore += Math.min(0.3, Math.abs(recentPnL) * 2);
        }

        return Math.max(0.0, Math.min(1.0, riskScore));
    }

    private double calculatePerformanceAdjustment() {
        // Get recent performance relative to historical
        double recentPnL = getRecentPerformance(10);
        double historicalPnL = getRecentPerformance(50);

        if (historicalPnL != 0) {
            return (recentPnL - historicalPnL) / Math.abs(historicalPnL);
        }

        return 0.0;
    }

    // Public factory methods

    public static InstrumentAIState create(TradableInstrument instrument, MultiStrategyManager strategyManager, AITradingConfig config) {
        return InstrumentAIState.builder()
                .instrument(instrument)
                .strategyManager(strategyManager)
                .config(config)
                .build();
    }

    public static InstrumentAIState createFromExisting(InstrumentAIState original) {
        return InstrumentAIState.builder()
                .instrument(original.getInstrument())
                .strategyManager(original.getStrategyManager())
                .config(original.getConfig())
                .build();
    }
}