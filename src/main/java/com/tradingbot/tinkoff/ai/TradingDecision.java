package com.tradingbot.tinkoff.ai;

import com.tradingbot.tinkoff.model.TradableInstrument;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * AI Trading Decision
 * Represents a trading decision made by the AI system
 */
@Data
@Builder
public class TradingDecision {

    public enum Action {
        ENTER_LONG,
        ENTER_SHORT,
        EXIT_LONG,
        EXIT_SHORT,
        HOLD,
        REDUCE_POSITION,
        INCREASE_POSITION
    }

    public enum RiskLevel {
        VERY_LOW(0.2),
        LOW(0.4),
        MEDIUM(0.6),
        HIGH(0.8),
        VERY_HIGH(1.0);

        private final double value;

        RiskLevel(double value) {
            this.value = value;
        }

        public double getValue() {
            return value;
        }
    }

    public enum DecisionSource {
        STRATEGY_SIGNAL,
        PATTERN_RECOGNITION,
        MARKET_ANALYSIS,
        RISK_MANAGEMENT,
        MACHINE_LEARNING,
        ENSEMBLE_VOTING,
        MANUAL_OVERRIDE
    }

    // Core decision attributes
    private Action action;
    private TradableInstrument instrument;
    private double confidence;
    private RiskLevel riskLevel;
    private DecisionSource source;

    // Decision details
    private String reason;
    private Map<String, Double> strategyScores;
    private Map<String, Object> analysisData;
    private LocalDateTime timestamp;

    // Execution parameters
    private Double suggestedEntryPrice;
    private Double suggestedStopLoss;
    private Double suggestedTakeProfit;
    private Double suggestedPositionSize;
    private Double suggestedLeverage;

    // Strategy information
    private String primaryStrategy;
    private String[] supportingStrategies;
    private boolean isContrarianSignal;
    private boolean isHighProbability;

    // Time and context
    private LocalDateTime validUntil;
    private String marketCondition;
    private double volatilityLevel;
    private double trendStrength;

    // Learning and tracking
    private boolean executed;
    private LocalDateTime executionTime;
    private boolean profitable;
    private Double actualProfitLoss;

    // Safety and validation
    private boolean validatedByRiskManager;
    private double riskScore;
    private String[] validationWarnings;

    public TradingDecision() {
        this.timestamp = LocalDateTime.now();
        this.confidence = 0.0;
        this.riskLevel = RiskLevel.MEDIUM;
        this.source = DecisionSource.STRATEGY_SIGNAL;
        this.validatedByRiskManager = false;
        this.executed = false;
        this.isContrarianSignal = false;
        this.isHighProbability = false;
    }

    // Helper methods

    public boolean shouldExecute() {
        return action != Action.HOLD &&
               confidence >= 0.5 &&
               validatedByRiskManager &&
               (validUntil == null || LocalDateTime.now().isBefore(validUntil));
    }

    public boolean isEntryDecision() {
        return action == Action.ENTER_LONG || action == Action.ENTER_SHORT;
    }

    public boolean isExitDecision() {
        return action == Action.EXIT_LONG || action == Action.EXIT_SHORT;
    }

    public boolean isLongPosition() {
        return action == Action.ENTER_LONG || action == Action.EXIT_LONG || action == Action.INCREASE_POSITION;
    }

    public boolean isShortPosition() {
        return action == Action.ENTER_SHORT || action == Action.EXIT_SHORT;
    }

    public double getRiskRewardRatio() {
        if (suggestedStopLoss != null && suggestedTakeProfit != null && suggestedEntryPrice != null) {
            double risk = Math.abs(suggestedEntryPrice - suggestedStopLoss);
            double reward = Math.abs(suggestedTakeProfit - suggestedEntryPrice);
            return reward / risk;
        }
        return 0.0;
    }

    public boolean isHighRisk() {
        return riskLevel == RiskLevel.HIGH || riskLevel == RiskLevel.VERY_HIGH;
    }

    public boolean isExpired() {
        return validUntil != null && LocalDateTime.now().isAfter(validUntil);
    }

    public void markExecuted(double actualProfitLoss) {
        this.executed = true;
        this.executionTime = LocalDateTime.now();
        this.actualProfitLoss = actualProfitLoss;
        this.profitable = actualProfitLoss > 0;
    }

    public String getSummary() {
        return String.format("%s %s (confidence: %.2f, risk: %s, source: %s)",
                instrument != null ? instrument.name() : "Unknown",
                action,
                confidence,
                riskLevel,
                source);
    }

    // Static factory methods

    public static TradingDecision hold(TradableInstrument instrument, String reason) {
        return TradingDecision.builder()
                .instrument(instrument)
                .action(Action.HOLD)
                .reason(reason)
                .confidence(0.0)
                .build();
    }

    public static TradingDecision enterLong(TradableInstrument instrument, double confidence, String reason) {
        return TradingDecision.builder()
                .instrument(instrument)
                .action(Action.ENTER_LONG)
                .confidence(confidence)
                .reason(reason)
                .primaryStrategy("AI_ENTRY")
                .build();
    }

    public static TradingDecision enterShort(TradableInstrument instrument, double confidence, String reason) {
        return TradingDecision.builder()
                .instrument(instrument)
                .action(Action.ENTER_SHORT)
                .confidence(confidence)
                .reason(reason)
                .primaryStrategy("AI_ENTRY")
                .build();
    }

    public static TradingDecision exitPosition(TradableInstrument instrument, boolean isLong, String reason) {
        Action exitAction = isLong ? Action.EXIT_LONG : Action.EXIT_SHORT;
        return TradingDecision.builder()
                .instrument(instrument)
                .action(exitAction)
                .confidence(1.0) // High confidence for exits (risk management)
                .reason(reason)
                .primaryStrategy("RISK_MANAGEMENT")
                .build();
    }
}