package com.tradingbot.tinkoff.ai;

import lombok.Builder;
import lombok.Data;

/**
 * AI Trading Configuration
 * Defines all parameters for autonomous AI trading behavior
 */
@Data
@Builder
public class AITradingConfig {

    // Core AI Settings
    private boolean aiEnabled = true;
    private double minDecisionConfidence = 0.65;
    private int minAnalysisIntervalMinutes = 1;
    private int maxStrategyOptimizationIntervalMinutes = 60;
    private int performanceEvaluationIntervalMinutes = 5;

    // Strategy Optimization
    @Builder.Default
    private StrategyOptimizationConfig strategyOptimization = StrategyOptimizationConfig.builder().build();

    // Market Analysis
    @Builder.Default
    private MarketAnalysisConfig marketAnalysis = MarketAnalysisConfig.builder().build();

    // Risk Management
    @Builder.Default
    private RiskManagementConfig riskManagement = RiskManagementConfig.builder().build();

    // Performance Monitoring
    @Builder.Default
    private PerformanceConfig performance = PerformanceConfig.builder().build();

    // Decision Engine
    @Builder.Default
    private DecisionEngineConfig decisionEngine = DecisionEngineConfig.builder().build();

    // Safety Limits
    private int maxPositionsPerInstrument = 1;
    private double maxDailyLossPercent = 5.0;
    private int maxTradesPerDayPerInstrument = 20;
    private double maxDrawdownPercent = 15.0;

    // AI Learning Parameters
    private int minTradesForLearning = 10;
    private double learningRate = 0.01;
    private int patternHistoryDays = 30;
    private boolean enableContinuousLearning = true;

    // Strategy Selection
    private double minStrategyScore = 60.0;
    private int maxActiveStrategiesPerInstrument = 3;
    private boolean enableStrategyRotation = true;
    private int strategyRotationIntervalMinutes = 30;

    // Market Condition Adaptation
    private boolean enableVolatilityAdaptation = true;
    private boolean enableTrendAdaptation = true;
    private boolean enableVolumeAdaptation = true;
    private double volatilityThreshold = 0.02;

    // Risk Protection
    private double stopLossMultiplier = 1.5;
    private double takeProfitMultiplier = 2.0;
    private int maxConsecutiveLosses = 5;
    private double riskReductionFactor = 0.5;

    // Performance Thresholds
    private double minWinRateThreshold = 0.45;
    private double maxLossRateThreshold = 0.60;
    private double minProfitFactor = 1.2;
    private int reevaluationTradesThreshold = 20;

    // Confidence and Risk Thresholds
    private double lowRiskThreshold = 0.3;
    private double mediumRiskThreshold = 0.6;
    private double highRiskThreshold = 0.8;
    private double maxPositionRiskPercent = 2.0;

    // Time-based Controls
    private int maxHoldTimeMinutes = 240; // 4 hours max position
    private int minHoldTimeMinutes = 1;   // 1 minute min hold
    private boolean enableTimeBasedExits = true;

    // Market Data Requirements
    private int minCandleHistory = 100;
    private int maxCandleHistory = 1000;
    private boolean requireVolumeConfirmation = true;
    private double minVolumeMultiplier = 1.2;

    // AI Model Parameters
    private int patternRecognitionWindow = 20;
    private double patternMatchThreshold = 0.75;
    private int maxPatternsToConsider = 10;
    private boolean enableMachineLearning = true;

    // Configuration presets
    public static AITradingConfig conservative() {
        return AITradingConfig.builder()
                .minDecisionConfidence(0.75)
                .maxPositionsPerInstrument(1)
                .maxDailyLossPercent(2.0)
                .maxDrawdownPercent(10.0)
                .stopLossMultiplier(2.0)
                .takeProfitMultiplier(1.5)
                .minWinRateThreshold(0.50)
                .riskManagement(RiskManagementConfig.conservative())
                .decisionEngine(DecisionEngineConfig.conservative())
                .build();
    }

    public static AITradingConfig aggressive() {
        return AITradingConfig.builder()
                .minDecisionConfidence(0.55)
                .maxPositionsPerInstrument(2)
                .maxDailyLossPercent(10.0)
                .maxDrawdownPercent(25.0)
                .stopLossMultiplier(1.0)
                .takeProfitMultiplier(3.0)
                .minWinRateThreshold(0.40)
                .enableStrategyRotation(true)
                .strategyRotationIntervalMinutes(15)
                .riskManagement(RiskManagementConfig.aggressive())
                .decisionEngine(DecisionEngineConfig.aggressive())
                .build();
    }

    public static AITradingConfig balanced() {
        return builder().build(); // Default is balanced
    }

    // Nested configuration classes

    @Data
    @Builder
    public static class StrategyOptimizationConfig {
        private int optimizationIntervalMinutes = 60;
        private int minTradesForOptimization = 15;
        private double performanceWeight = 0.6;
        private double volatilityWeight = 0.3;
        private double trendWeight = 0.1;
        private boolean enableParameterTuning = true;
        private int maxOptimizationIterations = 10;
        private double optimizationTolerance = 0.01;

        public static StrategyOptimizationConfig conservative() {
            return StrategyOptimizationConfig.builder()
                    .minTradesForOptimization(25)
                    .performanceWeight(0.8)
                    .enableParameterTuning(false)
                    .build();
        }

        public static StrategyOptimizationConfig aggressive() {
            return StrategyOptimizationConfig.builder()
                    .minTradesForOptimization(10)
                    .performanceWeight(0.4)
                    .enableParameterTuning(true)
                    .maxOptimizationIterations(20)
                    .build();
        }
    }

    @Data
    @Builder
    public static class MarketAnalysisConfig {
        private int analysisWindowMinutes = 30;
        private int trendAnalysisPeriod = 20;
        private int volatilityPeriod = 14;
        private int volumeAnalysisPeriod = 10;
        private boolean enablePatternRecognition = true;
        private boolean enableSentimentAnalysis = false;
        private double minTrendStrength = 0.3;
        private double minVolatilityThreshold = 0.01;
        private double volumeConfirmationThreshold = 1.5;
        private int maxPatternsToStore = 1000;

        public static MarketAnalysisConfig conservative() {
            return MarketAnalysisConfig.builder()
                    .minTrendStrength(0.5)
                    .minVolatilityThreshold(0.015)
                    .volumeConfirmationThreshold(2.0)
                    .enablePatternRecognition(false)
                    .build();
        }

        public static MarketAnalysisConfig aggressive() {
            return MarketAnalysisConfig.builder()
                    .minTrendStrength(0.2)
                    .minVolatilityThreshold(0.005)
                    .volumeConfirmationThreshold(1.2)
                    .maxPatternsToStore(5000)
                    .build();
        }
    }

    @Data
    @Builder
    public static class RiskManagementConfig {
        private double maxPositionSizePercent = 2.0;
        private double maxPortfolioRiskPercent = 20.0;
        private double maxSectorExposurePercent = 50.0;
        private int maxOpenPositions = 10;
        private double correlationThreshold = 0.7;
        private boolean enableDynamicSizing = true;
        private double kellyMultiplier = 0.25;
        private boolean enableVolatilityAdjustment = true;

        public static RiskManagementConfig conservative() {
            return RiskManagementConfig.builder()
                    .maxPositionSizePercent(1.0)
                    .maxPortfolioRiskPercent(15.0)
                    .maxOpenPositions(5)
                    .kellyMultiplier(0.1)
                    .build();
        }

        public static RiskManagementConfig aggressive() {
            return RiskManagementConfig.builder()
                    .maxPositionSizePercent(3.0)
                    .maxPortfolioRiskPercent(30.0)
                    .maxOpenPositions(15)
                    .kellyMultiplier(0.5)
                    .build();
        }
    }

    @Data
    @Builder
    public static class PerformanceConfig {
        private int performanceTrackingDays = 30;
        private int movingAveragePeriod = 10;
        private double sharpeRatioThreshold = 1.0;
        private double maxSortinoRatio = 2.0;
        private int maxDrawdownPercent = 25.0;
        private double minProfitFactor = 1.5;
        private boolean enableRealTimeMonitoring = true;
        private int alertThresholdTrades = 50;

        public static PerformanceConfig conservative() {
            return PerformanceConfig.builder()
                    .sharpeRatioThreshold(1.5)
                    .maxDrawdownPercent(15.0)
                    .minProfitFactor(2.0)
                    .build();
        }

        public static PerformanceConfig aggressive() {
            return PerformanceConfig.builder()
                    .sharpeRatioThreshold(0.5)
                    .maxDrawdownPercent(35.0)
                    .minProfitFactor(1.2)
                    .build();
        }
    }

    @Data
    @Builder
    public static class DecisionEngineConfig {
        private boolean enableEnsembleVoting = true;
        private int minVotingStrategies = 2;
        private double consensusThreshold = 0.6;
        private boolean enableContrarianSignals = true;
        private double contrarianThreshold = 0.8;
        private int maxDecisionTimeMs = 1000;
        private boolean enableNeuralNetwork = false;
        private int neuralNetworkInputs = 50;

        public static DecisionEngineConfig conservative() {
            return DecisionEngineConfig.builder()
                    .minVotingStrategies(3)
                    .consensusThreshold(0.75)
                    .enableContrarianSignals(false)
                    .build();
        }

        public static DecisionEngineConfig aggressive() {
            return DecisionEngineConfig.builder()
                    .minVotingStrategies(1)
                    .consensusThreshold(0.4)
                    .enableContrarianSignals(true)
                    .contrarianThreshold(0.6)
                    .build();
        }
    }
}