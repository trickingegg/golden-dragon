package com.tradingbot.tinkoff.ai.backtesting;

import com.tradingbot.tinkoff.ai.AITradingEngine;
import com.tradingbot.tinkoff.ai.AITradingConfig;
import com.tradingbot.tinkoff.model.TradableInstrument;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * AI Backtesting Engine
 * Allows testing AI strategies against historical data without real money
 */
@Slf4j
public class AIBacktestingEngine {

    private final AITradingConfig config;
    private final ExecutorService executorService;
    private final Map<String, BacktestSession> activeSessions = new HashMap<>();

    public AIBacktestingEngine(AITradingConfig config) {
        this.config = config;
        this.executorService = Executors.newFixedThreadPool(4);
        log.info("AI Backtesting Engine initialized");
    }

    /**
     * Run backtest for specific instrument and date range
     */
    public CompletableFuture<BacktestResult> runBacktest(TradableInstrument instrument,
                                                       LocalDateTime startDate,
                                                       LocalDateTime endDate,
                                                       BacktestConfiguration testConfig) {
        return CompletableFuture.supplyAsync(() -> {
            String sessionId = generateSessionId(instrument);
            BacktestSession session = createBacktestSession(sessionId, instrument, startDate, endDate, testConfig);

            try {
                log.info("Starting backtest for {}: {} to {}", instrument.name(), startDate, endDate);
                activeSessions.put(sessionId, session);

                BacktestResult result = executeBacktest(session);

                activeSessions.remove(sessionId);
                log.info("Backtest completed for {}: Total trades: {}, Win rate: {:.1f}%, P&L: {:.2f}",
                        instrument.name(), result.getTotalTrades(), result.getWinRate() * 100, result.getTotalProfitLoss());

                return result;

            } catch (Exception e) {
                log.error("Backtest failed for {}", instrument.name(), e);
                activeSessions.remove(sessionId);

                BacktestResult errorResult = BacktestResult.builder()
                        .instrument(instrument)
                        .success(false)
                        .error(e.getMessage())
                        .build();

                return errorResult;
            }
        }, executorService);
    }

    /**
     * Run multiple backtests for strategy comparison
     */
    public CompletableFuture<List<BacktestResult>> runComparativeBacktest(TradableInstrument instrument,
                                                                  LocalDateTime startDate,
                                                                  LocalDateTime endDate,
                                                                  List<BacktestConfiguration> testConfigs) {
        return CompletableFuture.supplyAsync(() -> {
            List<CompletableFuture<BacktestResult>> backtestFutures = new ArrayList<>();

            // Run all backtests in parallel
            for (BacktestConfiguration testConfig : testConfigs) {
                CompletableFuture<BacktestResult> future = runBacktest(instrument, startDate, endDate, testConfig);
                backtestFutures.add(future);
            }

            // Wait for all to complete
            List<BacktestResult> results = new ArrayList<>();
            for (CompletableFuture<BacktestResult> future : backtestFutures) {
                try {
                    BacktestResult result = future.get(30, TimeUnit.MINUTES);
                    results.add(result);
                } catch (Exception e) {
                    log.error("Comparative backtest failed: {}", e.getMessage());
                    results.add(BacktestResult.builder()
                            .instrument(instrument)
                            .success(false)
                            .error(e.getMessage())
                            .build());
                }
            }

            return results;
        }, executorService);
    }

    /**
     * Walk-forward analysis with rolling windows
     */
    public CompletableFuture<WalkForwardResult> runWalkForwardAnalysis(TradableInstrument instrument,
                                                                   LocalDateTime startDate,
                                                                   LocalDateTime endDate,
                                                                   WalkForwardConfiguration config) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                log.info("Starting walk-forward analysis for {}: {} to {}", instrument.name(), startDate, endDate);

                WalkForwardAnalyzer analyzer = new WalkForwardAnalyzer(config);
                WalkForwardResult result = analyzer.analyze(instrument, startDate, endDate, config);

                log.info("Walk-forward analysis completed for {}: Optimized score: {:.2f}",
                        instrument.name(), result.getOptimizedScore());

                return result;

            } catch (Exception e) {
                log.error("Walk-forward analysis failed for {}", instrument.name(), e);
                return WalkForwardResult.builder()
                        .instrument(instrument)
                        .success(false)
                        .error(e.getMessage())
                        .build();
            }
        }, executorService);
    }

    /**
     * Monte Carlo simulation for strategy robustness testing
     */
    public CompletableFuture<MonteCarloResult> runMonteCarloSimulation(TradableInstrument instrument,
                                                             LocalDateTime startDate,
                                                             LocalDateTime endDate,
                                                             MonteCarloConfiguration config) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                log.info("Starting Monte Carlo simulation for {}: {} scenarios", instrument.name(), config.getNumSimulations());

                MonteCarloSimulator simulator = new MonteCarloSimulator(config);
                MonteCarloResult result = simulator.simulate(instrument, startDate, endDate, config);

                log.info("Monte Carlo simulation completed for {}: Average P&L: {:.2f}, 95th percentile: {:.2f}",
                        instrument.name(), result.getAverageProfitLoss(), result.getPercentile95());

                return result;

            } catch (Exception e) {
                log.error("Monte Carlo simulation failed for {}", instrument.name(), e);
                return MonteCarloResult.builder()
                        .instrument(instrument)
                        .success(false)
                        .error(e.getMessage())
                        .build();
            }
        }, executorService);
    }

    /**
     * Stress test AI with extreme market conditions
     */
    public CompletableFuture<StressTestResult> runStressTest(TradableInstrument instrument,
                                                    StressTestConfiguration config) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                log.info("Starting stress test for {}: {} scenarios", instrument.name(), config.getScenarios().size());

                StressTester stressTester = new StressTester(config);
                StressTestResult result = stressTester.test(instrument, config);

                log.info("Stress test completed for {}: Survived scenarios: {}/{}",
                        instrument.name(), result.getSurvivedScenarios(), result.getTotalScenarios());

                return result;

            } catch (Exception e) {
                log.error("Stress test failed for {}", instrument.name(), e);
                return StressTestResult.builder()
                        .instrument(instrument)
                        .success(false)
                        .error(e.getMessage())
                        .build();
            }
        }, executorService);
    }

    // Private backtesting methods

    private String generateSessionId(TradableInstrument instrument) {
        return instrument.identifier() + "_" + System.currentTimeMillis();
    }

    private BacktestSession createBacktestSession(String sessionId, TradableInstrument instrument,
                                                  LocalDateTime startDate, LocalDateTime endDate,
                                                  BacktestConfiguration testConfig) {
        return BacktestSession.builder()
                .sessionId(sessionId)
                .instrument(instrument)
                .startDate(startDate)
                .endDate(endDate)
                .configuration(testConfig)
                .startTime(LocalDateTime.now())
                .build();
    }

    private BacktestResult executeBacktest(BacktestSession session) {
        BacktestExecutor executor = new BacktestExecutor(session);
        return executor.execute();
    }

    // Public control methods

    public void stopBacktest(String sessionId) {
        BacktestSession session = activeSessions.get(sessionId);
        if (session != null) {
            session.setCancelled(true);
            activeSessions.remove(sessionId);
            log.info("Backtest {} cancelled", sessionId);
        }
    }

    public void stopAllBacktests() {
        log.info("Stopping all active backtests");
        activeSessions.values().forEach(session -> session.setCancelled(true));
        activeSessions.clear();
    }

    public List<String> getActiveSessions() {
        return new ArrayList<>(activeSessions.keySet());
    }

    public BacktestSession getBacktestSession(String sessionId) {
        return activeSessions.get(sessionId);
    }

    public void shutdown() {
        log.info("Shutting down AI Backtesting Engine");
        stopAllBacktests();
        executorService.shutdown();

        try {
            if (!executorService.awaitTermination(30, TimeUnit.SECONDS)) {
                executorService.shutdownNow();
            }
        } catch (InterruptedException e) {
            executorService.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    // Backtesting result classes

    @lombok.Builder
    @lombok.Data
    public static class BacktestResult {
        private TradableInstrument instrument;
        private boolean success;
        private LocalDateTime startTime;
        private LocalDateTime endTime;

        // Performance metrics
        private int totalTrades;
        private int winningTrades;
        private int losingTrades;
        private double winRate;
        private double totalProfitLoss;
        private double maxDrawdown;
        private double sharpeRatio;
        private double profitFactor;

        // Execution details
        private Map<String, String> strategyScores;
        private List<String> executionLog;
        private String error;

        // Risk metrics
        private double varCoefficient;
        private double calmarRatio;
        private double sortinoRatio;
        private double maxConsecutiveLosses;
    }

    @lombok.Builder
    @lombok.Data
    public static class WalkForwardResult {
        private TradableInstrument instrument;
        private boolean success;
        private String error;

        // Optimization results
        private double optimizedScore;
        private Map<String, Double> optimizedParameters;
        private List<String> optimizationSteps;
        private double improvementPercent;

        // Walk-forward metrics
        private int totalWindows;
        private int profitableWindows;
        private double averageWindowReturn;
        private double windowPerformanceStd;
    }

    @lombok.Builder
    @lombok.Data
    public static class MonteCarloResult {
        private TradableInstrument instrument;
        private boolean success;
        private String error;
        private int numSimulations;
        private double averageProfitLoss;
        private double standardDeviation;
        private double minProfitLoss;
        private double maxProfitLoss;
        private double percentile5;
        private double percentile25;
        private double percentile75;
        private double percentile95;
        private double percentile99;
        private double probabilityOfProfit;
    }

    @lombok.Builder
    @lombok.Data
    public static class StressTestResult {
        private TradableInstrument instrument;
        private boolean success;
        private String error;
        private int totalScenarios;
        private int survivedScenarios;
        private Map<String, Integer> scenarioResults;
        private List<String> failureReasons;
        private double averageSurvivalRate;
    }

    // Configuration classes

    @lombok.Builder
    @lombok.Data
    public static class BacktestConfiguration {
        private String name;
        private double initialCapital;
        private double commissionRate;
        private double slippageRate;
        private boolean enableShortSelling;
        private boolean enableMargin;
        private double marginRequirement;
        private Map<String, Double> strategyParameters;
        private boolean enableRealisticExecution;
        private int maxPositionSizePercent;
        private boolean enableStopLoss;
        private boolean enableTakeProfit;
        private double stopLossMultiplier;
        private double takeProfitMultiplier;
    }

    @lombok.Builder
    @lombok.Data
    public static class WalkForwardConfiguration {
        private int windowSizeDays;
        private int stepSizeDays;
        private int minWindowTrades;
        private double optimizationFrequency;
        private String optimizationMethod;
        private Map<String, Double> parameterRanges;
        private boolean enableParameterSmoothing;
        private double smoothingFactor;
    }

    @lombok.Builder
    @lombok.Data
    public static class MonteCarloConfiguration {
        private int numSimulations;
        private MonteCarloDistribution returnDistribution;
        private MonteCarloDistribution volatilityDistribution;
        private double meanReturn;
        private double meanVolatility;
        private double correlationFactor;
        private boolean enableCorrelation;
        private Random randomSeed;
    }

    @lombok.Builder
    @lombok.Data
    public static class StressTestConfiguration {
        private List<String> scenarios;
        private Map<String, Double> scenarioParameters;
        private boolean enableBlackSwanEvents;
        private int blackSwanProbability;
        private double blackSwanSeverity;
        private boolean enableLiquidityCrises;
        private int liquidityCriseProbability;
        private boolean enableExtremeVolatility;
        private double extremeVolatilityMultiplier;
    }

    // Enum for distribution types
    public enum MonteCarloDistribution {
        NORMAL, LOGNORMAL, STUDENT_T, UNIFORM
    }
}