package com.tradingbot.tinkoff.ai;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Risk management event
 * Records risk events triggered by the AI risk protector
 */
@Data
@Builder
public class RiskEvent {

    public enum RiskType {
        CONSECUTIVE_LOSSES, EXCESSIVE_DRAWDOWN, LOW_WIN_RATE,
        DAILY_LOSS_LIMIT, VOLATILITY_SPIKE, POSITION_SIZE_LIMIT,
        CORRELATION_RISK, LIQUIDITY_RISK, GLOBAL_RISK_PROTECTION, CUSTOM
    }

    public enum Severity {
        LOW(1), MEDIUM(2), HIGH(3), CRITICAL(4);

        private final int level;

        Severity(int level) {
            this.level = level;
        }

        public int getLevel() {
            return level;
        }
    }

    private String instrumentKey;
    private RiskType type;
    private Severity severity;
    private String message;
    private LocalDateTime timestamp;
    private double riskScore;
    private double threshold;
    private double actualValue;
    private String mitigationAction;
    private LocalDateTime resolvedAt;
    private String resolution;
    private boolean isActive;

    /**
     * Check if this risk event is currently active
     */
    public boolean isActive() {
        return isActive && resolvedAt == null;
    }

    /**
     * Get risk duration in minutes
     */
    public long getDurationMinutes() {
        if (resolvedAt == null || timestamp == null) {
            return 0;
        }
        return java.time.Duration.between(timestamp, resolvedAt).toMinutes();
    }

    /**
     * Get severity description
     */
    public String getSeverityDescription() {
        switch (severity) {
            case LOW: return "Низкий";
            case MEDIUM: return "Средний";
            case HIGH: return "Высокий";
            case CRITICAL: return "Критический";
            default: return "Неизвестен";
        }
    }

    /**
     * Resolve this risk event
     */
    public void resolve(String resolution) {
        this.resolvedAt = LocalDateTime.now();
        this.resolution = resolution;
        this.isActive = false;
    }

    /**
     * Create a consecutive losses risk event
     */
    public static RiskEvent consecutiveLosses(String instrumentKey, int consecutiveLosses, int threshold) {
        return RiskEvent.builder()
                .instrumentKey(instrumentKey)
                .type(RiskType.CONSECUTIVE_LOSSES)
                .severity(Severity.fromLevel(Math.min(3, consecutiveLosses / 2)))
                .message(String.format("Последовательные убытки: %d (порог: %d)", consecutiveLosses, threshold))
                .timestamp(LocalDateTime.now())
                .riskScore(Math.min(1.0, consecutiveLosses / 10.0))
                .threshold(threshold)
                .actualValue(consecutiveLosses)
                .mitigationAction("Пауза в торговле для данного инструмента")
                .isActive(true)
                .build();
    }

    /**
     * Create an excessive drawdown risk event
     */
    public static RiskEvent excessiveDrawdown(String instrumentKey, double currentDrawdown, double threshold) {
        return RiskEvent.builder()
                .instrumentKey(instrumentKey)
                .type(RiskType.EXCESSIVE_DRAWDOWN)
                .severity(currentDrawdown > threshold * 1.5 ? Severity.CRITICAL : Severity.HIGH)
                .message(String.format("Превышение порога просадки: %.1f%% (порог: %.1f%%)",
                    currentDrawdown * 100, threshold * 100))
                .timestamp(LocalDateTime.now())
                .riskScore(Math.min(1.0, currentDrawdown / threshold))
                .threshold(threshold)
                .actualValue(currentDrawdown)
                .mitigationAction("Уменьшение размера позиций или полная остановка торговли")
                .isActive(true)
                .build();
    }

    /**
     * Create a low win rate risk event
     */
    public static RiskEvent lowWinRate(String instrumentKey, double currentWinRate, double threshold) {
        return RiskEvent.builder()
                .instrumentKey(instrumentKey)
                .type(RiskType.LOW_WIN_RATE)
                .severity(currentWinRate < threshold * 0.7 ? Severity.CRITICAL : Severity.HIGH)
                .message(String.format("Низкий винрейт: %.1f%% (порог: %.1f%%)",
                    currentWinRate * 100, threshold * 100))
                .timestamp(LocalDateTime.now())
                .riskScore(1.0 - (currentWinRate / threshold))
                .threshold(threshold)
                .actualValue(currentWinRate)
                .mitigationAction("Пересмотр торговой стратегии и параметров")
                .isActive(true)
                .build();
    }

    /**
     * Create a daily loss limit risk event
     */
    public static RiskEvent dailyLossLimit(String instrumentKey, double dailyLoss, double threshold) {
        return RiskEvent.builder()
                .instrumentKey(instrumentKey)
                .type(RiskType.DAILY_LOSS_LIMIT)
                .severity(dailyLoss > threshold * 1.5 ? Severity.CRITICAL : Severity.MEDIUM)
                .message(String.format("Превышен дневной лимит потерь: %.1f%% (порог: %.1f%%)",
                    dailyLoss * 100, threshold * 100))
                .timestamp(LocalDateTime.now())
                .riskScore(Math.min(1.0, dailyLoss / threshold))
                .threshold(threshold)
                .actualValue(dailyLoss)
                .mitigationAction("Остановка торговли на остаток дня")
                .isActive(true)
                .build();
    }

    /**
     * Create a global risk protection event
     */
    public static RiskEvent globalRiskProtection(int protectedInstruments, double totalLoss, int consecutiveLosses) {
        return RiskEvent.builder()
                .instrumentKey("GLOBAL")
                .type(RiskType.GLOBAL_RISK_PROTECTION)
                .severity(Severity.CRITICAL)
                .message(String.format("Активирована глобальная защита: %d инструментов, потери: %.1f%%",
                    protectedInstruments, totalLoss * 100))
                .timestamp(LocalDateTime.now())
                .riskScore(1.0)
                .threshold(0.05) // 5% global loss threshold
                .actualValue(totalLoss)
                .mitigationAction("Полная остановка всех торговых операций")
                .isActive(true)
                .build();
    }
}