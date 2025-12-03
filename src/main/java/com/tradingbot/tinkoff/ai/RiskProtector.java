package com.tradingbot.tinkoff.ai;

import com.tradingbot.tinkoff.monitoring.MetricsCollector;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * AI Risk Protector
 * Monitors AI performance and implements protection mechanisms for failing strategies
 */
@Slf4j
public class RiskProtector {

    private final AITradingConfig.RiskManagementConfig config;
    private final MetricsCollector metricsCollector;

    // Risk monitoring state
    private final Map<String, InstrumentRiskState> riskStates = new ConcurrentHashMap<>();
    private final Map<String, List<RiskEvent>> riskHistory = new ConcurrentHashMap<>();

    // Global risk limits
    private boolean globalRiskProtectionActive = false;
    private LocalDateTime lastGlobalProtectionActivation;
    private int consecutiveGlobalLosses = 0;

    // Performance thresholds
    private final double minWinRateThreshold;
    private final double maxDrawdownThreshold;
    private final int maxConsecutiveLosses;
    private final double maxDailyLossPercent;

    public RiskProtector(AITradingConfig config, MetricsCollector metricsCollector) {
        this.config = config.getRiskManagement();
        this.metricsCollector = metricsCollector;

        this.minWinRateThreshold = config.getMinWinRateThreshold();
        this.maxDrawdownThreshold = config.getMaxDrawdownPercent() / 100.0;
        this.maxConsecutiveLosses = config.getMaxConsecutiveLosses();
        this.maxDailyLossPercent = config.getMaxDailyLossPercent() / 100.0;

        log.info("AI Risk Protector initialized with max drawdown: {}%, max consecutive losses: {}",
                config.getMaxDrawdownPercent(), maxConsecutiveLosses);
    }

    /**
     * Evaluate risk levels for all instruments
     */
    public void evaluateRiskLevels(Map<String, InstrumentAIState> instrumentStates,
                                     Map<String, AITradingPerformance> performanceByInstrument) {
        try {
            for (Map.Entry<String, InstrumentAIState> entry : instrumentStates.entrySet()) {
                String instrumentKey = entry.getKey();
                InstrumentAIState state = entry.getValue();
                AITradingPerformance performance = performanceByInstrument.get(instrumentKey);

                evaluateInstrumentRisk(instrumentKey, state, performance);
            }

            // Check global risk levels
            evaluateGlobalRisk(instrumentStates, performanceByInstrument);

            // Generate risk report
            generateRiskReport();

        } catch (Exception e) {
            log.error("Error evaluating risk levels", e);
            metricsCollector.incrementCounter("ai_risk_evaluation_errors");
        }
    }

    /**
     * Validate a trade against risk management rules
     */
    public boolean validateTrade(TradableInstrument instrument, TradingDecision decision, InstrumentAIState state) {
        String instrumentKey = instrument.identifier();
        InstrumentRiskState riskState = riskStates.get(instrumentKey);

        if (riskState == null) {
            return true; // No risk history, allow trade
        }

        try {
            // Check if instrument is under risk protection
            if (riskState.isUnderProtection()) {
                log.warn("Trade rejected: {} is under risk protection", instrumentKey);
                metricsCollector.incrementCounter("ai_trades_rejected_risk_protection");
                return false;
            }

            // Check position size limits
            if (!validatePositionSize(instrument, decision, riskState)) {
                log.warn("Trade rejected: position size exceeds limits for {}", instrumentKey);
                metricsCollector.incrementCounter("ai_trades_rejected_position_size");
                return false;
            }

            // Check daily loss limits
            if (!validateDailyLossLimits(instrumentKey, riskState)) {
                log.warn("Trade rejected: daily loss limit exceeded for {}", instrumentKey);
                metricsCollector.incrementCounter("ai_trades_rejected_daily_loss");
                return false;
            }

            // Check correlation risk if multiple positions
            if (!validateCorrelationRisk(instrumentKey, state)) {
                log.warn("Trade rejected: correlation risk too high for {}", instrumentKey);
                metricsCollector.incrementCounter("ai_trades_rejected_correlation");
                return false;
            }

            return true;

        } catch (Exception e) {
            log.error("Error validating trade for {}", instrumentKey, e);
            metricsCollector.incrementCounter("ai_trade_validation_errors");
            return false;
        }
    }

    /**
     * Evaluate trade result and trigger protection if necessary
     */
    public void evaluateTradeResult(TradableInstrument instrument, TradeResult result, InstrumentAIState state) {
        String instrumentKey = instrument.identifier();

        try {
            InstrumentRiskState riskState = riskStates.computeIfAbsent(instrumentKey,
                    k -> new InstrumentRiskState(instrumentKey));

            // Update risk state with trade result
            riskState.recordTradeResult(result);

            // Check for risk conditions
            checkRiskConditions(instrumentKey, riskState, result);

            // Record metrics
            metricsCollector.recordHistogram("ai_trade_result_pnl", result.getProfitLoss());

            if (result.isProfitable()) {
                metricsCollector.incrementCounter("ai_profitable_trades");
            } else {
                metricsCollector.incrementCounter("ai_losing_trades");
                evaluateConsecutiveLosses(instrumentKey, riskState);
            }

        } catch (Exception e) {
            log.error("Error evaluating trade result for {}", instrumentKey, e);
        }
    }

    /**
     * Get list of instruments that need intervention
     */
    public List<String> getRiskyInstruments() {
        return riskStates.entrySet().stream()
                .filter(entry -> entry.getValue().isUnderProtection() || entry.getValue().isHighRisk())
                .map(Map.Entry::getKey)
                .collect(Collectors.toList());
    }

    /**
     * Check if risk protector is currently active
     */
    public boolean isActive() {
        return globalRiskProtectionActive || !getRiskyInstruments().isEmpty();
    }

    // Private risk evaluation methods

    private void evaluateInstrumentRisk(String instrumentKey, InstrumentAIState state,
                                          AITradingPerformance performance) {
        InstrumentRiskState riskState = riskStates.computeIfAbsent(instrumentKey,
                k -> new InstrumentRiskState(instrumentKey));

        if (performance == null) {
            return; // No performance data available
        }

        // Check win rate
        double currentWinRate = performance.getWinRate();
        if (currentWinRate < minWinRateThreshold) {
            triggerLowWinRateProtection(instrumentKey, riskState, currentWinRate);
        }

        // Check drawdown
        double currentDrawdown = performance.getMaxDrawdown();
        if (currentDrawdown > maxDrawdownThreshold) {
            triggerDrawdownProtection(instrumentKey, riskState, currentDrawdown);
        }

        // Check consecutive losses
        if (performance.getConsecutiveLosses() >= maxConsecutiveLosses) {
            triggerConsecutiveLossesProtection(instrumentKey, riskState, performance.getConsecutiveLosses());
        }

        // Check daily performance
        double dailyPnL = performance.getDailyPnL();
        if (Math.abs(dailyPnL) > maxDailyLossPercent) {
            triggerDailyLossProtection(instrumentKey, riskState, dailyPnL);
        }

        // Update risk score
        riskState.updateRiskScore(calculateInstrumentRiskScore(performance));
    }

    private void evaluateGlobalRisk(Map<String, InstrumentAIState> instrumentStates,
                                     Map<String, AITradingPerformance> performanceByInstrument) {
        int totalInstrumentsUnderProtection = 0;
        double totalDailyLoss = 0;
        int totalConsecutiveLosses = 0;

        for (Map.Entry<String, AITradingPerformance> entry : performanceByInstrument.entrySet()) {
            AITradingPerformance performance = entry.getValue();

            if (performance.getConsecutiveLosses() >= maxConsecutiveLosses) {
                totalConsecutiveLosses++;
            }

            double dailyPnL = performance.getDailyPnL();
            if (dailyPnL < 0) {
                totalDailyLoss += Math.abs(dailyPnL);
            }
        }

        // Check if global protection should be activated
        if (shouldActivateGlobalProtection(totalInstrumentsUnderProtection, totalDailyLoss, totalConsecutiveLosses)) {
            activateGlobalProtection(totalInstrumentsUnderProtection, totalDailyLoss, totalConsecutiveLosses);
        }

        // Check if global protection can be deactivated
        if (globalRiskProtectionActive && shouldDeactivateGlobalProtection()) {
            deactivateGlobalProtection();
        }
    }

    private boolean shouldActivateGlobalProtection(int protectedInstruments, double totalDailyLoss, int consecutiveLosses) {
        if (globalRiskProtectionActive) {
            return false;
        }

        // Activate if too many instruments are under protection
        if (protectedInstruments > 3) {
            return true;
        }

        // Activate if daily loss exceeds threshold
        if (totalDailyLoss > 0.05) { // 5%
            return true;
        }

        // Activate if consecutive losses exceed threshold
        if (consecutiveLosses > maxConsecutiveLosses * 2) {
            return true;
        }

        return false;
    }

    private boolean shouldDeactivateGlobalProtection() {
        if (!globalRiskProtectionActive) {
            return false;
        }

        // Wait at least 30 minutes before deactivating
        if (lastGlobalProtectionActivation == null ||
            ChronoUnit.MINUTES.between(lastGlobalProtectionActivation, LocalDateTime.now()) < 30) {
            return false;
        }

        // Check if risk conditions have improved
        return consecutiveGlobalLosses < 2;
    }

    private void activateGlobalProtection(int protectedInstruments, double totalDailyLoss, int consecutiveLosses) {
        globalRiskProtectionActive = true;
        lastGlobalProtectionActivation = LocalDateTime.now();
        consecutiveGlobalLosses = consecutiveLosses;

        log.warn("GLOBAL RISK PROTECTION ACTIVATED: {} instruments protected, daily loss: {:.2f}%, consecutive losses: {}",
                protectedInstruments, totalDailyLoss * 100, consecutiveLosses);

        // Record metrics
        metricsCollector.incrementCounter("ai_global_risk_protection_activated");
        metricsCollector.recordHistogram("ai_daily_loss_at_protection", totalDailyLoss * 100);

        // Store risk event
        storeGlobalRiskEvent(protectedInstruments, totalDailyLoss, consecutiveLosses);
    }

    private void deactivateGlobalProtection() {
        globalRiskProtectionActive = false;
        consecutiveGlobalLosses = 0;

        log.info("Global risk protection deactivated - conditions improved");

        // Record metrics
        metricsCollector.incrementCounter("ai_global_risk_protection_deactivated");
    }

    private void triggerLowWinRateProtection(String instrumentKey, InstrumentRiskState riskState, double winRate) {
        RiskEvent event = RiskEvent.builder()
                .instrumentKey(instrumentKey)
                .type(RiskEvent.RiskType.LOW_WIN_RATE)
                .severity(RiskEvent.Severity.HIGH)
                .message(String.format("Low win rate: %.1f%% (threshold: %.1f%%)", winRate * 100, minWinRateThreshold * 100))
                .timestamp(LocalDateTime.now())
                .build();

        riskState.addRiskEvent(event);
        riskState.setUnderProtection(true);

        log.warn("Low win rate protection activated for {}: {:.1f}%", instrumentKey, winRate * 100);
        metricsCollector.incrementCounter("ai_low_win_rate_protection");
    }

    private void triggerDrawdownProtection(String instrumentKey, InstrumentRiskState riskState, double drawdown) {
        RiskEvent event = RiskEvent.builder()
                .instrumentKey(instrumentKey)
                .type(RiskEvent.RiskType.EXCESSIVE_DRAWDOWN)
                .severity(RiskEvent.Severity.CRITICAL)
                .message(String.format("Excessive drawdown: %.1f%% (threshold: %.1f%%)", drawdown * 100, maxDrawdownThreshold * 100))
                .timestamp(LocalDateTime.now())
                .build();

        riskState.addRiskEvent(event);
        riskState.setUnderProtection(true);

        log.error("Excessive drawdown protection activated for {}: {:.1f}%", instrumentKey, drawdown * 100);
        metricsCollector.incrementCounter("ai_drawdown_protection");
    }

    private void triggerConsecutiveLossesProtection(String instrumentKey, InstrumentRiskState riskState, int consecutiveLosses) {
        RiskEvent event = RiskEvent.builder()
                .instrumentKey(instrumentKey)
                .type(RiskEvent.RiskType.CONSECUTIVE_LOSSES)
                .severity(RiskEvent.Severity.HIGH)
                .message(String.format("Consecutive losses: %d (threshold: %d)", consecutiveLosses, maxConsecutiveLosses))
                .timestamp(LocalDateTime.now())
                .build();

        riskState.addRiskEvent(event);
        riskState.setUnderProtection(true);

        log.warn("Consecutive losses protection activated for {}: {} losses", instrumentKey, consecutiveLosses);
        metricsCollector.incrementCounter("ai_consecutive_losses_protection");
    }

    private void triggerDailyLossProtection(String instrumentKey, InstrumentRiskState riskState, double dailyPnL) {
        RiskEvent event = RiskEvent.builder()
                .instrumentKey(instrumentKey)
                .type(RiskEvent.RiskType.DAILY_LOSS_LIMIT)
                .severity(RiskEvent.Severity.MEDIUM)
                .message(String.format("Daily loss limit exceeded: %.1f%%", dailyPnL * 100))
                .timestamp(LocalDateTime.now())
                .build();

        riskState.addRiskEvent(event);
        // Don't set under protection for daily loss, just warn

        log.warn("Daily loss limit exceeded for {}: {:.1f}%", instrumentKey, dailyPnL * 100);
        metricsCollector.incrementCounter("ai_daily_loss_limit_exceeded");
    }

    private boolean validatePositionSize(TradableInstrument instrument, TradingDecision decision, InstrumentRiskState riskState) {
        // This would check against position sizing rules
        // For now, always return true
        return true;
    }

    private boolean validateDailyLossLimits(String instrumentKey, InstrumentRiskState riskState) {
        // Check daily loss limits for the instrument
        return true;
    }

    private boolean validateCorrelationRisk(String instrumentKey, InstrumentAIState state) {
        // Check correlation with existing positions
        return true;
    }

    private void checkRiskConditions(String instrumentKey, InstrumentRiskState riskState, TradeResult result) {
        // Additional risk condition checks
        if (result.getProfitLoss() < -0.05) { // 5% loss
            log.warn("Large loss detected for {}: {:.1f}%", instrumentKey, result.getProfitLoss() * 100);
            metricsCollector.recordHistogram("ai_large_loss", Math.abs(result.getProfitLoss() * 100));
        }
    }

    private void evaluateConsecutiveLosses(String instrumentKey, InstrumentRiskState riskState) {
        int consecutiveLosses = riskState.getConsecutiveLosses();
        if (consecutiveLosses >= maxConsecutiveLosses) {
            triggerConsecutiveLossesProtection(instrumentKey, riskState, consecutiveLosses);
        }
    }

    private double calculateInstrumentRiskScore(AITradingPerformance performance) {
        double riskScore = 0.0;

        // Win rate component (0-30 points)
        double winRateScore = (1.0 - performance.getWinRate()) * 30;
        riskScore += winRateScore;

        // Drawdown component (0-30 points)
        double drawdownScore = Math.min(30, performance.getMaxDrawdown() * 100);
        riskScore += drawdownScore;

        // Volatility component (0-20 points)
        double volatilityScore = performance.getVolatility() * 20;
        riskScore += volatilityScore;

        // Consecutive losses component (0-20 points)
        double consecutiveLossScore = Math.min(20, performance.getConsecutiveLosses() * 2);
        riskScore += consecutiveLossScore;

        return Math.min(100, riskScore);
    }

    private void generateRiskReport() {
        int protectedInstruments = (int) riskStates.values().stream()
                .filter(InstrumentRiskState::isUnderProtection)
                .count();

        int highRiskInstruments = (int) riskStates.values().stream()
                .filter(InstrumentRiskState::isHighRisk)
                .count();

        double averageRiskScore = riskStates.values().stream()
                .mapToDouble(InstrumentRiskState::getRiskScore)
                .average()
                .orElse(0.0);

        log.info("Risk Report - Protected: {}, High Risk: {}, Avg Risk Score: {:.1f}",
                protectedInstruments, highRiskInstruments, averageRiskScore);

        // Record metrics
        metricsCollector.recordGauge("ai_protected_instruments", protectedInstruments);
        metricsCollector.recordGauge("ai_high_risk_instruments", highRiskInstruments);
        metricsCollector.recordGauge("ai_average_risk_score", averageRiskScore);
    }

    private void storeGlobalRiskEvent(int protectedInstruments, double totalDailyLoss, int consecutiveLosses) {
        RiskEvent event = RiskEvent.builder()
                .instrumentKey("GLOBAL")
                .type(RiskEvent.RiskType.GLOBAL_RISK_PROTECTION)
                .severity(RiskEvent.Severity.CRITICAL)
                .message(String.format("Global protection: %d instruments, daily loss: %.1f%%, losses: %d",
                        protectedInstruments, totalDailyLoss * 100, consecutiveLosses))
                .timestamp(LocalDateTime.now())
                .build();

        riskHistory.computeIfAbsent("GLOBAL", k -> new ArrayList<>()).add(event);
    }

    // Public utility methods

    public InstrumentRiskState getRiskState(String instrumentKey) {
        return riskStates.get(instrumentKey);
    }

    public List<RiskEvent> getRiskHistory(String instrumentKey) {
        return riskHistory.getOrDefault(instrumentKey, new ArrayList<>());
    }

    public RiskSummary getRiskSummary() {
        return RiskSummary.builder()
                .globalProtectionActive(globalRiskProtectionActive)
                .protectedInstruments(getRiskyInstruments().size())
                .totalInstruments(riskStates.size())
                .lastGlobalProtectionActivation(lastGlobalProtectionActivation)
                .consecutiveGlobalLosses(consecutiveGlobalLosses)
                .build();
    }

    public void clearRiskHistory(String instrumentKey) {
        riskHistory.remove(instrumentKey);
        log.info("Risk history cleared for {}", instrumentKey);
    }

    public void resetAllRiskStates() {
        riskStates.clear();
        riskHistory.clear();
        globalRiskProtectionActive = false;
        lastGlobalProtectionActivation = null;
        consecutiveGlobalLosses = 0;

        log.info("All risk states have been reset");
        metricsCollector.incrementCounter("ai_risk_states_reset");
    }
}