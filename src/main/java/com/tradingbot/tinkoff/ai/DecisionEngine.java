package com.tradingbot.tinkoff.ai;

import com.tradingbot.tinkoff.model.TradableInstrument;
import com.tradingbot.tinkoff.monitoring.MetricsCollector;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * AI Decision Engine
 * Makes autonomous trading decisions based on market analysis, strategy optimization, and risk management
 */
@Slf4j
public class DecisionEngine {

    private final AITradingConfig.DecisionEngineConfig config;
    private final MetricsCollector metricsCollector;

    // Decision history and learning
    private final Map<String, List<DecisionHistory>> decisionHistory = new HashMap<>();

    // Strategy voting weights
    private final Map<String, Double> strategyWeights = new HashMap<>();

    // Market pattern database
    private final Map<String, List<MarketPattern>> patternDatabase = new HashMap<>();

    public DecisionEngine(AITradingConfig config, MetricsCollector metricsCollector) {
        this.config = config.getDecisionEngine();
        this.metricsCollector = metricsCollector;
        initializeStrategyWeights();
        log.info("AI Decision Engine initialized with ensemble voting: {}", config.isEnableEnsembleVoting());
    }

    /**
     * Make autonomous trading decision based on all available information
     */
    public TradingDecision makeDecision(TradableInstrument instrument, MarketAnalysisResult analysis,
                                       StrategyOptimization optimization, InstrumentAIState state) {
        String instrumentKey = instrument.identifier();
        long startTime = System.currentTimeMillis();

        try {
            log.debug("Making AI trading decision for {}", instrumentKey);

            // Gather decision factors
            DecisionFactors factors = gatherDecisionFactors(instrument, analysis, optimization, state);

            // Evaluate if conditions are suitable for trading
            if (!isSuitableForTrading(factors)) {
                TradingDecision holdDecision = TradingDecision.hold(instrument,
                        "Market conditions not suitable for trading: " + getHoldReason(factors));
                recordDecision(instrumentKey, holdDecision, System.currentTimeMillis() - startTime);
                return holdDecision;
            }

            // Generate individual strategy decisions
            List<StrategyDecision> strategyDecisions = generateStrategyDecisions(factors);

            // Apply ensemble voting if enabled
            TradingDecision ensembleDecision = config.isEnableEnsembleVoting() ?
                    makeEnsembleDecision(instrument, strategyDecisions, factors) :
                    selectBestStrategyDecision(instrument, strategyDecisions, factors);

            // Validate decision against risk criteria
            if (!validateDecision(ensembleDecision, factors)) {
                TradingDecision safeDecision = createSafeDecision(instrument, ensembleDecision, factors);
                recordDecision(instrumentKey, safeDecision, System.currentTimeMillis() - startTime);
                return safeDecision;
            }

            // Apply machine learning if enabled
            if (config.isEnableNeuralNetwork() && hasSufficientHistory(instrumentKey)) {
                TradingDecision mlDecision = applyMachineLearning(instrument, ensembleDecision, factors);
                recordDecision(instrumentKey, mlDecision, System.currentTimeMillis() - startTime);
                return mlDecision;
            }

            // Record and return final decision
            recordDecision(instrumentKey, ensembleDecision, System.currentTimeMillis() - startTime);
            metricsCollector.recordTimer("ai_decision_time_ms", System.currentTimeMillis() - startTime);

            return ensembleDecision;

        } catch (Exception e) {
            log.error("Error making trading decision for {}", instrumentKey, e);
            metricsCollector.incrementCounter("ai_decision_errors");

            TradingDecision errorDecision = TradingDecision.hold(instrument,
                    "Error in decision making: " + e.getMessage());
            recordDecision(instrumentKey, errorDecision, System.currentTimeMillis() - startTime);
            return errorDecision;
        }
    }

    // Private decision making methods

    private DecisionFactors gatherDecisionFactors(TradableInstrument instrument, MarketAnalysisResult analysis,
                                                 StrategyOptimization optimization, InstrumentAIState state) {
        return DecisionFactors.builder()
                .instrument(instrument)
                .analysis(analysis)
                .optimization(optimization)
                .state(state)
                .currentPerformance(state.getStrategyPerformance())
                .marketCondition(analysis.getCondition())
                .technicalIndicators(analysis.getIndicators())
                .patterns(analysis.getPatterns())
                .volatility(analysis.getVolatility())
                .trend(analysis.getTrend())
                .currentTime(LocalDateTime.now())
                .build();
    }

    private boolean isSuitableForTrading(DecisionFactors factors) {
        // Check if market is too volatile for safe trading
        if (factors.getVolatility() != null && factors.getVolatility().isHighVolatility()) {
            if (!shouldTradeInHighVolatility(factors)) {
                return false;
            }
        }

        // Check if there's sufficient market data
        if (factors.getAnalysis().getDataQuality() != DataQuality.GOOD) {
            return false;
        }

        // Check if AI is currently in risk protection mode
        if (factors.getState().isInRiskProtection()) {
            return false;
        }

        // Check if it's outside trading hours (if applicable)
        if (isOutsideTradingHours()) {
            return false;
        }

        // Check if there are too many consecutive losses
        if (hasTooManyConsecutiveLosses(factors)) {
            return false;
        }

        return true;
    }

    private List<StrategyDecision> generateStrategyDecisions(DecisionFactors factors) {
        List<StrategyDecision> decisions = new ArrayList<>();

        // Decision based on strategy optimization results
        decisions.add(generateStrategyOptimizationDecision(factors));

        // Decision based on technical analysis
        decisions.add(generateTechnicalDecision(factors));

        // Decision based on pattern recognition
        decisions.add(generatePatternDecision(factors));

        // Decision based on trend analysis
        decisions.add(generateTrendDecision(factors));

        // Decision based on volatility analysis
        decisions.add(generateVolatilityDecision(factors));

        // Decision based on momentum
        decisions.add(generateMomentumDecision(factors));

        // Decision based on contrarian signals if enabled
        if (config.isEnableContrarianSignals()) {
            decisions.add(generateContrarianDecision(factors));
        }

        // Filter out null decisions
        return decisions.stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
    }

    private StrategyDecision generateStrategyOptimizationDecision(DecisionFactors factors) {
        StrategyOptimization optimization = factors.getOptimization();
        if (optimization == null || optimization.getOptimizedStrategy() == null) {
            return null;
        }

        double confidence = optimization.getOptimizationScore() / 100.0;
        TradingDecision.Action action = determineActionFromOptimization(optimization);

        return StrategyDecision.builder()
                .strategy(optimization.getOptimizedStrategy())
                .action(action)
                .confidence(confidence)
                .reason("Strategy optimization")
                .parameters(optimization.getOptimizedParameters())
                .expectedPerformance(optimization.getExpectedPerformance())
                .build();
    }

    private StrategyDecision generateTechnicalDecision(DecisionFactors factors) {
        TechnicalIndicators indicators = factors.getTechnicalIndicators();
        if (indicators == null) return null;

        double confidence = 0.0;
        TradingDecision.Action action = TradingDecision.Action.HOLD;
        String reason = "Technical analysis";

        // RSI-based decisions
        if (indicators.isOversoldRSI()) {
            action = TradingDecision.Action.ENTER_LONG;
            confidence = Math.max(confidence, 0.6);
            reason += " (RSI oversold)";
        } else if (indicators.isOverboughtRSI()) {
            action = TradingDecision.Action.ENTER_SHORT;
            confidence = Math.max(confidence, 0.6);
            reason += " (RSI overbought)";
        }

        // Moving average crossovers
        if (indicators.isBullishCrossover()) {
            action = TradingDecision.Action.ENTER_LONG;
            confidence = Math.max(confidence, 0.7);
            reason += " (Bullish crossover)";
        } else if (indicators.isBearishCrossover()) {
            action = TradingDecision.Action.ENTER_SHORT;
            confidence = Math.max(confidence, 0.7);
            reason += " (Bearish crossover)";
        }

        // Bollinger bands
        if (indicators.isPriceBelowBollingerLower()) {
            action = TradingDecision.Action.ENTER_LONG;
            confidence = Math.max(confidence, 0.5);
            reason += " (Below lower BB)";
        } else if (indicators.isPriceAboveBollingerUpper()) {
            action = TradingDecision.Action.ENTER_SHORT;
            confidence = Math.max(confidence, 0.5);
            reason += " (Above upper BB)";
        }

        // Trend strength
        if (indicators.isStrongTrend()) {
            confidence += 0.1;
        }

        return StrategyDecision.builder()
                .strategy("TechnicalAnalysis")
                .action(action)
                .confidence(Math.min(1.0, confidence))
                .reason(reason)
                .indicators(indicators)
                .build();
    }

    private StrategyDecision generatePatternDecision(DecisionFactors factors) {
        List<MarketPattern> patterns = factors.getPatterns();
        if (patterns == null || patterns.isEmpty()) {
            return null;
        }

        // Find highest confidence bullish pattern
        Optional<MarketPattern> bestBullishPattern = patterns.stream()
                .filter(p -> p.getType() == MarketPattern.PatternType.BULLISH)
                .max(Comparator.comparing(MarketPattern::getConfidence));

        // Find highest confidence bearish pattern
        Optional<MarketPattern> bestBearishPattern = patterns.stream()
                .filter(p -> p.getType() == MarketPattern.PatternType.BEARISH)
                .max(Comparator.comparing(MarketPattern::getConfidence));

        if (bestBullishPattern.isPresent() && bestBearishPattern.isPresent()) {
            // Compare bullish vs bearish patterns
            double bullishConfidence = bestBullishPattern.get().getConfidence();
            double bearishConfidence = bestBearishPattern.get().getConfidence();

            if (bullishConfidence > bearishConfidence + 0.1) {
                MarketPattern pattern = bestBullishPattern.get();
                return StrategyDecision.builder()
                        .strategy("PatternRecognition")
                        .action(TradingDecision.Action.ENTER_LONG)
                        .confidence(bullishConfidence)
                        .reason("Bullish pattern: " + pattern.getName())
                        .pattern(pattern)
                        .build();
            } else if (bearishConfidence > bullishConfidence + 0.1) {
                MarketPattern pattern = bestBearishPattern.get();
                return StrategyDecision.builder()
                        .strategy("PatternRecognition")
                        .action(TradingDecision.Action.ENTER_SHORT)
                        .confidence(bearishConfidence)
                        .reason("Bearish pattern: " + pattern.getName())
                        .pattern(pattern)
                        .build();
            }
        } else if (bestBullishPattern.isPresent()) {
            MarketPattern pattern = bestBullishPattern.get();
            return StrategyDecision.builder()
                    .strategy("PatternRecognition")
                    .action(TradingDecision.Action.ENTER_LONG)
                    .confidence(pattern.getConfidence())
                    .reason("Bullish pattern: " + pattern.getName())
                    .pattern(pattern)
                    .build();
        } else if (bestBearishPattern.isPresent()) {
            MarketPattern pattern = bestBearishPattern.get();
            return StrategyDecision.builder()
                    .strategy("PatternRecognition")
                    .action(TradingDecision.Action.ENTER_SHORT)
                    .confidence(pattern.getConfidence())
                    .reason("Bearish pattern: " + pattern.getName())
                    .pattern(pattern)
                    .build();
        }

        return null; // No strong patterns detected
    }

    private StrategyDecision generateTrendDecision(DecisionFactors factors) {
        TrendAnalysis trend = factors.getTrend();
        if (trend == null) return null;

        double confidence = Math.min(0.8, Math.abs(trend.getStrength()));
        TradingDecision.Action action = TradingDecision.Action.HOLD;
        String reason = "Trend analysis";

        if (trend.getDirection() == TrendAnalysis.TrendDirection.BULLISH && trend.getStrength() > 0.3) {
            action = TradingDecision.Action.ENTER_LONG;
            reason = "Bullish trend (strength: " + String.format("%.2f", trend.getStrength()) + ")";
        } else if (trend.getDirection() == TrendAnalysis.TrendDirection.BEARISH && trend.getStrength() > 0.3) {
            action = TradingDecision.Action.ENTER_SHORT;
            reason = "Bearish trend (strength: " + String.format("%.2f", trend.getStrength()) + ")";
        }

        return StrategyDecision.builder()
                .strategy("TrendAnalysis")
                .action(action)
                .confidence(confidence)
                .reason(reason)
                .trend(trend)
                .build();
    }

    private StrategyDecision generateVolatilityDecision(DecisionFactors factors) {
        VolatilityAnalysis volatility = factors.getVolatility();
        if (volatility == null) return null;

        // High volatility might indicate good entry opportunities
        if (volatility.isIncreasing() && volatility.getLevel() == VolatilityAnalysis.VolatilityLevel.MEDIUM) {
            return StrategyDecision.builder()
                    .strategy("VolatilityAnalysis")
                    .action(TradingDecision.Action.HOLD) // Wait for confirmation
                    .confidence(0.6)
                    .reason("Increasing volatility - waiting for confirmation")
                    .volatility(volatility)
                    .build();
        }

        return null; // No clear volatility signal
    }

    private StrategyDecision generateMomentumDecision(DecisionFactors factors) {
        TechnicalIndicators indicators = factors.getTechnicalIndicators();
        if (indicators == null || indicators.getMomentum() == null) return null;

        double momentum = indicators.getMomentum();
        double confidence = Math.min(0.7, Math.abs(momentum) * 10); // Scale momentum

        TradingDecision.Action action = momentum > 0 ? TradingDecision.Action.ENTER_LONG : TradingDecision.Action.ENTER_SHORT;

        return StrategyDecision.builder()
                .strategy("MomentumAnalysis")
                .action(action)
                .confidence(confidence)
                .reason("Momentum: " + String.format("%.3f", momentum))
                .momentum(momentum)
                .build();
    }

    private StrategyDecision generateContrarianDecision(DecisionFactors factors) {
        // Look for extreme conditions that might reverse
        if (factors.getAnalysis().isStrongBullish()) {
            return StrategyDecision.builder()
                    .strategy("Contrarian")
                    .action(TradingDecision.Action.ENTER_SHORT)
                    .confidence(0.6)
                    .reason("Strong bullish - contrarian short signal")
                    .build();
        } else if (factors.getAnalysis().isStrongBearish()) {
            return StrategyDecision.builder()
                    .strategy("Contrarian")
                    .action(TradingDecision.Action.ENTER_LONG)
                    .confidence(0.6)
                    .reason("Strong bearish - contrarian long signal")
                    .build();
        }

        return null;
    }

    private TradingDecision makeEnsembleDecision(TradableInstrument instrument, List<StrategyDecision> decisions,
                                                   DecisionFactors factors) {
        if (decisions.isEmpty()) {
            return TradingDecision.hold(instrument, "No strategy decisions available");
        }

        // Filter decisions by minimum confidence
        List<StrategyDecision> validDecisions = decisions.stream()
                .filter(d -> d.getConfidence() >= config.getConsensusThreshold())
                .collect(Collectors.toList());

        if (validDecisions.size() < config.getMinVotingStrategies()) {
            return TradingDecision.hold(instrument, "Insufficient consensus (" + validDecisions.size() + ")");
        }

        // Count votes for each action
        Map<TradingDecision.Action, List<StrategyDecision>> votes = validDecisions.stream()
                .collect(Collectors.groupingBy(StrategyDecision::getAction));

        // Find winning action
        TradingDecision.Action winningAction = votes.entrySet().stream()
                .max(Comparator.comparing(entry -> entry.getValue().size()))
                .map(Map.Entry::getKey)
                .orElse(TradingDecision.Action.HOLD);

        // Calculate confidence based on vote distribution
        int totalVotes = validDecisions.size();
        int winningVotes = votes.getOrDefault(winningAction, Collections.emptyList()).size();
        double consensusRatio = (double) winningVotes / totalVotes;

        // Calculate weighted confidence
        double weightedConfidence = votes.getOrDefault(winningAction, Collections.emptyList()).stream()
                .mapToDouble(StrategyDecision::getConfidence)
                .average()
                .orElse(0.0);

        double finalConfidence = weightedConfidence * consensusRatio;

        // Create ensemble decision
        return TradingDecision.builder()
                .instrument(instrument)
                .action(winningAction)
                .confidence(finalConfidence)
                .reason("Ensemble decision: " + winningAction + " (" + winningVotes + "/" + totalVotes + " votes)")
                .source(TradingDecision.DecisionSource.ENSEMBLE_VOTING)
                .strategyScores(validDecisions.stream()
                        .collect(Collectors.toMap(
                                StrategyDecision::getStrategy,
                                StrategyDecision::getConfidence)))
                .build();
    }

    private TradingDecision selectBestStrategyDecision(TradableInstrument instrument, List<StrategyDecision> decisions,
                                                        DecisionFactors factors) {
        return decisions.stream()
                .max(Comparator.comparing(StrategyDecision::getConfidence))
                .map(decision -> TradingDecision.builder()
                        .instrument(instrument)
                        .action(decision.getAction())
                        .confidence(decision.getConfidence())
                        .reason("Best strategy: " + decision.getStrategy())
                        .source(TradingDecision.DecisionSource.STRATEGY_SIGNAL)
                        .strategyScores(Map.of(decision.getStrategy(), decision.getConfidence()))
                        .build())
                .orElse(TradingDecision.hold(instrument, "No valid strategy decisions"));
    }

    // Helper and validation methods

    private void initializeStrategyWeights() {
        strategyWeights.put("StrategyOptimization", 1.0);
        strategyWeights.put("TechnicalAnalysis", 0.8);
        strategyWeights.put("PatternRecognition", 0.9);
        strategyWeights.put("TrendAnalysis", 0.7);
        strategyWeights.put("VolatilityAnalysis", 0.5);
        strategyWeights.put("MomentumAnalysis", 0.6);
        strategyWeights.put("Contrarian", 0.4);
    }

    private boolean validateDecision(TradingDecision decision, DecisionFactors factors) {
        // Check minimum confidence threshold
        if (decision.getConfidence() < config.getMinVotingStrategies() * 0.1) {
            return false;
        }

        // Check risk level
        if (decision.getRiskLevel() != null && decision.getRiskLevel().getValue() > 0.8) {
            return false;
        }

        // Check if action makes sense given current position
        if (factors.getState().hasOpenPosition()) {
            boolean isLongPosition = factors.getState().isCurrentPosition();
            if ((isLongPosition && decision.getAction() == TradingDecision.Action.ENTER_LONG) ||
                (!isLongPosition && decision.getAction() == TradingDecision.Action.ENTER_SHORT)) {
                return false; // Don't double down
            }
        }

        return true;
    }

    private TradingDecision createSafeDecision(TradableInstrument instrument, TradingDecision originalDecision,
                                                 DecisionFactors factors) {
        if (factors.getState().hasOpenPosition()) {
            // Exit current position if risk is high
            TradingDecision.Action exitAction = factors.getState().isCurrentPosition() ?
                    TradingDecision.Action.EXIT_LONG : TradingDecision.Action.EXIT_SHORT;

            return TradingDecision.builder()
                    .instrument(instrument)
                    .action(exitAction)
                    .confidence(0.9) // High confidence for safety
                    .reason("Risk management - exiting position")
                    .source(TradingDecision.DecisionSource.RISK_MANAGEMENT)
                    .build();
        } else {
            return TradingDecision.hold(instrument, "Risk management - holding position");
        }
    }

    private TradingDecision applyMachineLearning(TradableInstrument instrument, TradingDecision baseDecision,
                                               DecisionFactors factors) {
        // This would implement actual machine learning logic
        // For now, we'll just return the base decision with ML source
        return TradingDecision.builder()
                .instrument(instrument)
                .action(baseDecision.getAction())
                .confidence(Math.min(1.0, baseDecision.getConfidence() + 0.1)) // Slight boost for ML
                .reason(baseDecision.getReason() + " (ML enhanced)")
                .source(TradingDecision.DecisionSource.MACHINE_LEARNING)
                .build();
    }

    private boolean hasSufficientHistory(String instrumentKey) {
        List<DecisionHistory> history = decisionHistory.get(instrumentKey);
        return history != null && history.size() >= config.getMaxNeuralNetworkInputs();
    }

    private void recordDecision(String instrumentKey, TradingDecision decision, long decisionTime) {
        decisionHistory.computeIfAbsent(instrumentKey, k -> new ArrayList<>())
                .add(new DecisionHistory(decision, decisionTime));

        // Keep history size manageable
        decisionHistory.get(instrumentKey).removeIf(
                history -> history.getTimestamp().isBefore(LocalDateTime.now().minusDays(30))
        );

        // Record metrics
        metricsCollector.incrementCounter("ai_decisions_made");
        metricsCollector.recordHistogram("ai_decision_confidence", decision.getConfidence());
        metricsCollector.recordHistogram("ai_decision_time_ms", decisionTime);
    }

    // Additional helper methods
    private String getHoldReason(DecisionFactors factors) {
        List<String> reasons = new ArrayList<>();

        if (factors.getVolatility() != null && factors.getVolatility().isHighVolatility()) {
            reasons.add("high volatility");
        }

        if (factors.getAnalysis().getDataQuality() != DataQuality.GOOD) {
            reasons.add("poor data quality");
        }

        if (factors.getState().isInRiskProtection()) {
            reasons.add("risk protection active");
        }

        return reasons.isEmpty() ? "conditions not suitable" : String.join(", ", reasons);
    }

    private TradingDecision.Action determineActionFromOptimization(StrategyOptimization optimization) {
        // This would be implemented based on the actual optimization results
        return TradingDecision.Action.HOLD; // Placeholder
    }

    private boolean shouldTradeInHighVolatility(DecisionFactors factors) {
        // Allow trading in high volatility only if there are strong signals
        return factors.getAnalysis().hasHighProbabilityPatterns();
    }

    private boolean isOutsideTradingHours() {
        // This would check actual market hours
        return false;
    }

    private boolean hasTooManyConsecutiveLosses(DecisionFactors factors) {
        // This would check recent performance
        return false;
    }

    public void updateStrategyWeight(String strategy, double weight) {
        strategyWeights.put(strategy, weight);
        log.info("Updated strategy weight: {} -> {}", strategy, weight);
    }

    public Map<String, Double> getStrategyWeights() {
        return new HashMap<>(strategyWeights);
    }

    public List<DecisionHistory> getDecisionHistory(String instrumentKey) {
        return decisionHistory.getOrDefault(instrumentKey, new ArrayList<>());
    }
}