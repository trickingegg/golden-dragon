package com.tradingbot.tinkoff.ai;

import com.tradingbot.tinkoff.monitoring.MetricsCollector;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * AI Performance Monitor
 * Tracks and analyzes AI trading performance, provides insights for improvement
 */
@Slf4j
public class PerformanceMonitor {

    private final AITradingConfig.PerformanceConfig config;
    private final MetricsCollector metricsCollector;

    // Performance tracking
    private final Map<String, List<PerformanceSnapshot>> performanceHistory = new ConcurrentHashMap<>();
    private final Map<String, PerformanceMetrics> currentMetrics = new ConcurrentHashMap<>();

    // Global performance
    private PerformanceMetrics globalMetrics;

    // Learning and adaptation
    private final Map<String, LearningInsights> learningInsights = new ConcurrentHashMap<>();

    public PerformanceMonitor(AITradingConfig config, MetricsCollector metricsCollector) {
        this.config = config.getPerformance();
        this.metricsCollector = metricsCollector;
        this.globalMetrics = new PerformanceMetrics("GLOBAL");

        log.info("AI Performance Monitor initialized with {} days tracking", config.getPerformanceTrackingDays());
    }

    /**
     * Record trade result and update performance metrics
     */
    public void recordTradeResult(TradableInstrument instrument, TradeResult result, InstrumentAIState state) {
        String instrumentKey = instrument.identifier();

        try {
            log.debug("Recording trade result for {}: P&L={}", instrumentKey, result.getProfitLoss());

            // Create performance snapshot
            PerformanceSnapshot snapshot = createPerformanceSnapshot(instrument, result, state);

            // Update current metrics
            updateCurrentMetrics(instrumentKey, snapshot);

            // Store in history
            storePerformanceSnapshot(instrumentKey, snapshot);

            // Update global metrics
            updateGlobalMetrics(snapshot);

            // Generate learning insights
            generateLearningInsights(instrumentKey);

            // Record metrics
            metricsCollector.recordHistogram("ai_trade_pnl_percent", result.getProfitLoss() * 100);

            if (result.isProfitable()) {
                metricsCollector.incrementCounter("ai_profitable_trades");
            } else {
                metricsCollector.incrementCounter("ai_losing_trades");
            }

        } catch (Exception e) {
            log.error("Error recording trade result for {}", instrumentKey, e);
            metricsCollector.incrementCounter("ai_performance_recording_errors");
        }
    }

    /**
     * Get current performance metrics for all instruments
     */
    public Map<String, AITradingPerformance> getCurrentPerformance(Map<String, InstrumentAIState> instrumentStates,
                                                                              Map<String, AITradingPerformance> performanceByInstrument) {
        Map<String, AITradingPerformance> currentPerformance = new HashMap<>();

        for (String instrumentKey : instrumentStates.keySet()) {
            PerformanceMetrics metrics = currentMetrics.get(instrumentKey);
            if (metrics != null) {
                AITradingPerformance performance = createAITradingPerformance(instrumentKey, metrics);
                currentPerformance.put(instrumentKey, performance);

                // Update the provided performance map
                if (performanceByInstrument != null) {
                    performanceByInstrument.put(instrumentKey, performance);
                }
            }
        }

        return currentPerformance;
    }

    /**
     * Evaluate overall performance and identify issues
     */
    public void evaluateOverallPerformance(Map<String, InstrumentAIState> instrumentStates,
                                             Map<String, AITradingPerformance> performanceByInstrument) {
        try {
            log.debug("Evaluating overall AI performance");

            // Calculate global statistics
            PerformanceEvaluation evaluation = calculateGlobalEvaluation(instrumentStates, performanceByInstrument);

            // Check performance against thresholds
            checkPerformanceThresholds(evaluation);

            // Identify underperforming instruments
            List<String> underperforming = identifyUnderperformingInstruments(performanceByInstrument);

            if (!underperforming.isEmpty()) {
                log.info("Underperforming instruments identified: {}", underperforming);
                metricsCollector.recordGauge("ai_underperforming_instruments", underperforming.size());
            }

            // Generate performance report
            generatePerformanceReport(evaluation);

            // Update learning insights
            updateLearningInsights(evaluation);

            // Check if overall performance is acceptable
            checkOverallPerformanceAcceptability(evaluation);

        } catch (Exception e) {
            log.error("Error evaluating overall performance", e);
        }
    }

    /**
     * Get underperforming instruments list
     */
    public List<String> getUnderperformingInstruments() {
        return currentMetrics.entrySet().stream()
                .filter(entry -> isUnderperforming(entry.getValue()))
                .map(Map.Entry::getKey)
                .collect(Collectors.toList());
    }

    /**
     * Get detailed performance analysis for an instrument
     */
    public PerformanceAnalysis getPerformanceAnalysis(String instrumentKey) {
        PerformanceMetrics metrics = currentMetrics.get(instrumentKey);
        if (metrics == null) {
            return PerformanceAnalysis.builder()
                    .instrumentKey(instrumentKey)
                    .status(PerformanceAnalysis.Status.NO_DATA)
                    .build();
        }

        try {
            List<PerformanceSnapshot> history = performanceHistory.get(instrumentKey);
            PerformanceAnalysis.Status status = determinePerformanceStatus(metrics);

            return PerformanceAnalysis.builder()
                    .instrumentKey(instrumentKey)
                    .status(status)
                    .metrics(metrics)
                    .history(history)
                    .trend(calculatePerformanceTrend(history))
                    .recommendations(generateRecommendations(instrumentKey, metrics, status))
                    .insights(getLearningInsights(instrumentKey))
                    .build();

        } catch (Exception e) {
            log.error("Error creating performance analysis for {}", instrumentKey, e);
            return PerformanceAnalysis.builder()
                    .instrumentKey(instrumentKey)
                    .status(PerformanceAnalysis.Status.ERROR)
                    .build();
        }
    }

    // Private methods

    private PerformanceSnapshot createPerformanceSnapshot(TradableInstrument instrument, TradeResult result, InstrumentAIState state) {
        return PerformanceSnapshot.builder()
                .instrumentKey(instrument.identifier())
                .instrumentName(instrument.name())
                .tradeResult(result)
                .timestamp(LocalDateTime.now())
                .strategyUsed(state.getCurrentStrategy())
                .marketCondition(state.getLastMarketCondition())
                .volatility(state.getLastVolatilityLevel())
                .build();
    }

    private void updateCurrentMetrics(String instrumentKey, PerformanceSnapshot snapshot) {
        PerformanceMetrics metrics = currentMetrics.computeIfAbsent(instrumentKey,
                k -> new PerformanceMetrics(instrumentKey));

        metrics.addTradeResult(snapshot.getTradeResult());

        // Calculate additional metrics
        metrics.calculateDerivedMetrics();

        // Update performance tracking
        metrics.setLastUpdate(LocalDateTime.now());
    }

    private void storePerformanceSnapshot(String instrumentKey, PerformanceSnapshot snapshot) {
        performanceHistory.computeIfAbsent(instrumentKey, k -> new ArrayList<>()).add(snapshot);

        // Keep only recent history (based on config)
        int maxHistory = config.getPerformanceTrackingDays() * 24 * 60; // Assuming hourly snapshots

        List<PerformanceSnapshot> history = performanceHistory.get(instrumentKey);
        if (history.size() > maxHistory) {
            performanceHistory.put(instrumentKey,
                    history.subList(history.size() - maxHistory, history.size()));
        }
    }

    private void updateGlobalMetrics(PerformanceSnapshot snapshot) {
        globalMetrics.addTradeResult(snapshot.getTradeResult());
        globalMetrics.calculateDerivedMetrics();
        globalMetrics.setLastUpdate(LocalDateTime.now());
    }

    private void generateLearningInsights(String instrumentKey) {
        PerformanceMetrics metrics = currentMetrics.get(instrumentKey);
        if (metrics == null) return;

        LearningInsights insights = LearningInsights.builder()
                .instrumentKey(instrumentKey)
                .timestamp(LocalDateTime.now())
                .build();

        // Analyze recent performance
        List<PerformanceSnapshot> recentSnapshots = getRecentSnapshots(instrumentKey, 20);
        if (!recentSnapshots.isEmpty()) {
            insights.setRecentPerformance(analyzeRecentPerformance(recentSnapshots));
            insights.setTrendAnalysis(analyzePerformanceTrend(recentSnapshots));
        }

        // Analyze strategy effectiveness
        insights.setStrategyEffectiveness(analyzeStrategyEffectiveness(instrumentKey));

        // Analyze market condition performance
        insights.setMarketConditionPerformance(analyzeMarketConditionPerformance(instrumentKey));

        learningInsights.put(instrumentKey, insights);
    }

    private PerformanceEvaluation calculateGlobalEvaluation(Map<String, InstrumentAIState> instrumentStates,
                                                         Map<String, AITradingPerformance> performanceByInstrument) {
        PerformanceEvaluation evaluation = new PerformanceEvaluation();

        int totalTrades = 0;
        int winningTrades = 0;
        double totalPnL = 0;
        double maxDrawdown = 0;
        double totalProfitFactor = 0;
        double totalSharpeRatio = 0;

        for (AITradingPerformance performance : performanceByInstrument.values()) {
            totalTrades += performance.getTotalTrades();
            winningTrades += performance.getWinningTrades();
            totalPnL += performance.getTotalProfitLoss();
            maxDrawdown = Math.max(maxDrawdown, performance.getMaxDrawdown());
            totalProfitFactor += performance.getProfitFactor();
            totalSharpeRatio += performance.getSharpeRatio();
        }

        int activeInstruments = performanceByInstrument.size();
        evaluation.setTotalTrades(totalTrades);
        evaluation.setWinningTrades(winningTrades);
        evaluation.setLosingTrades(totalTrades - winningTrades);
        evaluation.setTotalProfitLoss(totalPnL);
        evaluation.setWinRate(activeInstruments > 0 ? (double) winningTrades / totalTrades : 0);
        evaluation.setAverageDrawdown(activeInstruments > 0 ? maxDrawdown / activeInstruments : 0);
        evaluation.setAverageProfitFactor(activeInstruments > 0 ? totalProfitFactor / activeInstruments : 0);
        evaluation.setAverageSharpeRatio(activeInstruments > 0 ? totalSharpeRatio / activeInstruments : 0);
        evaluation.setActiveInstruments(activeInstruments);
        evaluation.setTimestamp(LocalDateTime.now());

        return evaluation;
    }

    private void checkPerformanceThresholds(PerformanceEvaluation evaluation) {
        // Check win rate threshold
        if (evaluation.getWinRate() < config.getMinWinRateThreshold()) {
            log.warn("Win rate below threshold: {:.1f}% < {:.1f}%",
                    evaluation.getWinRate() * 100, config.getMinWinRateThreshold() * 100);
            metricsCollector.incrementCounter("ai_performance_win_rate_below_threshold");
        }

        // Check drawdown threshold
        if (evaluation.getAverageDrawdown() > config.getMaxDrawdownPercent() / 100.0) {
            log.warn("Drawdown above threshold: {:.1f}% > {:.1f}%",
                    evaluation.getAverageDrawdown() * 100, config.getMaxDrawdownPercent());
            metricsCollector.incrementCounter("ai_performance_drawdown_above_threshold");
        }

        // Check profit factor
        if (evaluation.getAverageProfitFactor() < config.getMinProfitFactor()) {
            log.warn("Profit factor below threshold: {:.2f} < {:.2f}",
                    evaluation.getAverageProfitFactor(), config.getMinProfitFactor());
            metricsCollector.incrementCounter("ai_performance_profit_factor_below_threshold");
        }

        // Check Sharpe ratio
        if (evaluation.getAverageSharpeRatio() < config.getSharpeRatioThreshold()) {
            log.warn("Sharpe ratio below threshold: {:.2f} < {:.2f}",
                    evaluation.getAverageSharpeRatio(), config.getSharpeRatioThreshold());
            metricsCollector.incrementCounter("ai_performance_sharpe_below_threshold");
        }
    }

    private List<String> identifyUnderperformingInstruments(Map<String, AITradingPerformance> performanceByInstrument) {
        return performanceByInstrument.entrySet().stream()
                .filter(entry -> isUnderperforming(entry.getValue()))
                .map(Map.Entry::getKey)
                .collect(Collectors.toList());
    }

    private boolean isUnderperforming(PerformanceMetrics metrics) {
        return metrics.getWinRate() < config.getMinWinRateThreshold() ||
               metrics.getMaxDrawdown() > config.getMaxDrawdownPercent() / 100.0 ||
               metrics.getProfitFactor() < config.getMinProfitFactor();
    }

    private void generatePerformanceReport(PerformanceEvaluation evaluation) {
        log.info("=== AI Performance Report ===");
        log.info("Total Trades: {}", evaluation.getTotalTrades());
        log.info("Win Rate: {:.1f}%", evaluation.getWinRate() * 100);
        log.info("Total P&L: {:.2f}", evaluation.getTotalProfitLoss());
        log.info("Average Drawdown: {:.1f}%", evaluation.getAverageDrawdown() * 100);
        log.info("Average Profit Factor: {:.2f}", evaluation.getAverageProfitFactor());
        log.info("Average Sharpe Ratio: {:.2f}", evaluation.getAverageSharpeRatio());
        log.info("Active Instruments: {}", evaluation.getActiveInstruments());
        log.info("=================================");
    }

    private void updateLearningInsights(PerformanceEvaluation evaluation) {
        LearningInsights globalInsights = LearningInsights.builder()
                .instrumentKey("GLOBAL")
                .timestamp(LocalDateTime.now())
                .recentPerformance("Overall: " + String.format("Win Rate: %.1f%%, P&L: %.2f",
                        evaluation.getWinRate() * 100, evaluation.getTotalProfitLoss()))
                .build();

        learningInsights.put("GLOBAL", globalInsights);
    }

    private void checkOverallPerformanceAcceptability(PerformanceEvaluation evaluation) {
        boolean isAcceptable = evaluation.getWinRate() >= config.getMinWinRateThreshold() &&
                              evaluation.getAverageDrawdown() <= config.getMaxDrawdownPercent() / 100.0 &&
                              evaluation.getAverageProfitFactor() >= config.getMinProfitFactor();

        if (!isAcceptable) {
            log.warn("Overall AI performance is below acceptable levels");
            metricsCollector.incrementCounter("ai_overall_performance_unacceptable");
        } else {
            log.info("Overall AI performance is acceptable");
            metricsCollector.incrementCounter("ai_overall_performance_acceptable");
        }
    }

    // Analysis helper methods

    private List<PerformanceSnapshot> getRecentSnapshots(String instrumentKey, int count) {
        List<PerformanceSnapshot> history = performanceHistory.get(instrumentKey);
        if (history == null || history.isEmpty()) {
            return new ArrayList<>();
        }

        int startIndex = Math.max(0, history.size() - count);
        return new ArrayList<>(history.subList(startIndex, history.size()));
    }

    private String analyzeRecentPerformance(List<PerformanceSnapshot> snapshots) {
        if (snapshots.isEmpty()) return "No recent data";

        int recentTrades = snapshots.size();
        long profitableTrades = snapshots.stream()
                .mapToLong(snapshot -> snapshot.getTradeResult().isProfitable() ? 1 : 0)
                .sum();

        double recentWinRate = (double) profitableTrades / recentTrades;
        double recentPnL = snapshots.stream()
                .mapToDouble(snapshot -> snapshot.getTradeResult().getProfitLoss())
                .sum();

        return String.format("Recent %d trades: Win Rate %.1f%%, P&L %.2f",
                recentTrades, recentWinRate * 100, recentPnL);
    }

    private String analyzePerformanceTrend(List<PerformanceSnapshot> snapshots) {
        if (snapshots.size() < 5) return "Insufficient data for trend analysis";

        // Calculate moving average of recent performance
        double recentPerformance = snapshots.stream()
                .mapToDouble(snapshot -> snapshot.getTradeResult().getProfitLoss())
                .average();

        String trend = recentPerformance > 0 ? "Positive" : "Negative";
        return String.format("Trend: %s (Avg P&L: %.2f)", trend, recentPerformance);
    }

    private String analyzeStrategyEffectiveness(String instrumentKey) {
        // This would analyze different strategies' performance
        // For now, return placeholder
        return "Strategy analysis not implemented";
    }

    private String analyzeMarketConditionPerformance(String instrumentKey) {
        // This would analyze performance under different market conditions
        // For now, return placeholder
        return "Market condition analysis not implemented";
    }

    private PerformanceAnalysis.Status determinePerformanceStatus(PerformanceMetrics metrics) {
        if (metrics.getTotalTrades() == 0) {
            return PerformanceAnalysis.Status.NO_DATA;
        }

        if (metrics.getWinRate() >= 0.6 && metrics.getProfitFactor() >= 1.5) {
            return PerformanceAnalysis.Status.EXCELLENT;
        } else if (metrics.getWinRate() >= 0.5 && metrics.getProfitFactor() >= 1.2) {
            return PerformanceAnalysis.Status.GOOD;
        } else if (metrics.getWinRate() >= 0.4 && metrics.getProfitFactor() >= 1.0) {
            return PerformanceAnalysis.Status.ACCEPTABLE;
        } else if (metrics.getWinRate() >= 0.3) {
            return PerformanceAnalysis.Status.POOR;
        } else {
            return PerformanceAnalysis.Status.CRITICAL;
        }
    }

    private PerformanceAnalysis.Trend calculatePerformanceTrend(List<PerformanceSnapshot> history) {
        if (history.size() < 10) {
            return PerformanceAnalysis.Trend.STABLE;
        }

        // Calculate trend of last 10 trades
        List<Double> recentPnLs = history.subList(history.size() - 10, history.size()).stream()
                .map(snapshot -> snapshot.getTradeResult().getProfitLoss())
                .collect(Collectors.toList());

        double avgPnL = recentPnLs.stream().mapToDouble(Double::doubleValue).average();
        String trend = avgPnL > 0 ? "IMPROVING" : "DECLINING";

        try {
            // Simple linear regression
            double sumX = 0, sumY = 0, sumXY = 0, sumX2 = 0;
            for (int i = 0; i < recentPnLs.size(); i++) {
                sumX += i;
                sumY += recentPnLs.get(i);
                sumXY += i * recentPnLs.get(i);
                sumX2 += i * i;
            }

            double n = recentPnLs.size();
            double slope = (n * sumXY - sumX * sumY) / (n * sumX2 - sumX * sumX);

            if (Math.abs(slope) > 0.01) {
                return PerformanceAnalysis.Trend.valueOf(trend + "_STRONG");
            }

            return PerformanceAnalysis.Trend.valueOf(trend);

        } catch (Exception e) {
            return PerformanceAnalysis.Trend.STABLE;
        }
    }

    private List<String> generateRecommendations(String instrumentKey, PerformanceMetrics metrics, PerformanceAnalysis.Status status) {
        List<String> recommendations = new ArrayList<>();

        switch (status) {
            case EXCELLENT:
                recommendations.add("Continue current strategy - performance is excellent");
                recommendations.add("Consider scaling up position sizes");
                break;

            case GOOD:
                recommendations.add("Current strategy is performing well");
                recommendations.add("Monitor for any performance degradation");
                break;

            case ACCEPTABLE:
                recommendations.add("Consider strategy optimization");
                recommendations.add("Review recent losing trades for patterns");
                break;

            case POOR:
                recommendations.add("Significant strategy adjustments needed");
                recommendations.add("Reduce position sizes until improvement");
                recommendations.add("Consider temporary pause for analysis");
                break;

            case CRITICAL:
                recommendations.add("Immediate strategy review required");
                recommendations.add("Stop trading until performance improves");
                recommendations.add("Complete strategy re-evaluation needed");
                break;

            case NO_DATA:
                recommendations.add("Insufficient trade data for analysis");
                recommendations.add("Continue with minimum position sizes");
                break;

            case ERROR:
                recommendations.add("Error in performance analysis");
                recommendations.add("Check data integrity and logging");
                break;
        }

        return recommendations;
    }

    private LearningInsights getLearningInsights(String instrumentKey) {
        return learningInsights.getOrDefault(instrumentKey, LearningInsights.builder()
                .instrumentKey(instrumentKey)
                .timestamp(LocalDateTime.now())
                .build());
    }

    // Public access methods

    public PerformanceMetrics getGlobalMetrics() {
        return globalMetrics;
    }

    public Map<String, PerformanceMetrics> getCurrentMetrics() {
        return new HashMap<>(currentMetrics);
    }

    public void clearPerformanceHistory(String instrumentKey) {
        performanceHistory.remove(instrumentKey);
        currentMetrics.remove(instrumentKey);
        learningInsights.remove(instrumentKey);
        log.info("Performance history cleared for {}", instrumentKey);
    }

    public void resetAllPerformanceData() {
        performanceHistory.clear();
        currentMetrics.clear();
        learningInsights.clear();
        globalMetrics = new PerformanceMetrics("GLOBAL");

        log.info("All performance data has been reset");
        metricsCollector.incrementCounter("ai_performance_data_reset");
    }

    public PerformanceSummary getPerformanceSummary() {
        return PerformanceSummary.builder()
                .globalMetrics(globalMetrics)
                .totalInstruments(currentMetrics.size())
                .underperformingInstruments(getUnderperformingInstruments().size())
                .lastUpdateTime(globalMetrics.getLastUpdate())
                .build();
    }
}