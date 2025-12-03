package com.tradingbot.tinkoff.ai;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Represents detected market anomalies
 * Used by AI for anomaly detection and risk management
 */
@Data
@Builder
public class AnomalyDetection {

    public enum AnomalyType {
        PRICE_SPIKE, VOLUME_ANOMALY, VOLATILITY_SPIKE, GAP_DOWN, GAP_UP,
        UNUSUAL_PATTERN, MARKET_MANIPULATION, TECHNICAL_FAILURE, LIQUIDITY_CRISIS, CUSTOM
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

        public static Severity fromLevel(int level) {
            for (Severity severity : values()) {
                if (severity.level == level) {
                    return severity;
                }
            }
            return MEDIUM;
        }
    }

    private AnomalyType anomalyType;
    private String description;
    private LocalDateTime timestamp;
    private String instrumentId;
    private String instrumentName;
    private Severity severity;
    private double confidence;
    private double anomalyScore;
    private String detectionMethod;
    private Object rawData;
    private String recommendation;
    private boolean requiresIntervention;

    /**
     * Check if this anomaly requires immediate attention
     */
    public boolean requiresImmediateAttention() {
        return severity == Severity.CRITICAL || requiresIntervention;
    }

    /**
     * Get anomaly score as percentage
     */
    public double getAnomalyScorePercentage() {
        return Math.min(100, anomalyScore * 100);
    }

    /**
     * Get confidence as percentage
     */
    public double getConfidencePercentage() {
        return confidence * 100;
    }

    /**
     * Get severity description
     */
    public String getSeverityDescription() {
        switch (severity) {
            case LOW: return "Низкая";
            case MEDIUM: return "Средняя";
            case HIGH: return "Высокая";
            case CRITICAL: return "Критическая";
            default: return "Неизвестна";
        }
    }

    /**
     * Create a price spike anomaly
     */
    public static AnomalyDetection priceSpike(String instrumentId, double priceChange, double confidence) {
        return AnomalyDetection.builder()
                .anomalyType(AnomalyType.PRICE_SPIKE)
                .description(String.format("Резкое изменение цены: %.2f%%", priceChange * 100))
                .instrumentId(instrumentId)
                .timestamp(LocalDateTime.now())
                .severity(priceChange > 0.1 ? Severity.HIGH : Severity.MEDIUM)
                .confidence(confidence)
                .anomalyScore(Math.abs(priceChange))
                .detectionMethod("STATISTICAL")
                .recommendation("Проанализировать причины и рассмотреть возможность коррекции стратегии")
                .requiresIntervention(priceChange > 0.15)
                .build();
    }

    /**
     * Create a volume anomaly
     */
    public static AnomalyDetection volumeAnomaly(String instrumentId, double volumeChange, double confidence) {
        return AnomalyDetection.builder()
                .anomalyType(AnomalyType.VOLUME_ANOMALY)
                .description(String.format("Необычный объем торгов: %.2fx от среднего", volumeChange))
                .instrumentId(instrumentId)
                .timestamp(LocalDateTime.now())
                .severity(volumeChange > 5 ? Severity.HIGH : Severity.MEDIUM)
                .confidence(confidence)
                .anomalyScore(Math.log(volumeChange + 1))
                .detectionMethod("STATISTICAL")
                .recommendation("Проверить наличие новостей или событий, влияющих на инструмент")
                .requiresIntervention(volumeChange > 10)
                .build();
    }

    /**
     * Create a volatility spike anomaly
     */
    public static AnomalyDetection volatilitySpike(String instrumentId, double volatilityLevel, double confidence) {
        return AnomalyDetection.builder()
                .anomalyType(AnomalyType.VOLATILITY_SPIKE)
                .description(String.format("Резкое увеличение волатильности: %.2f%%", volatilityLevel * 100))
                .instrumentId(instrumentId)
                .timestamp(LocalDateTime.now())
                .severity(volatilityLevel > 0.05 ? Severity.CRITICAL : Severity.HIGH)
                .confidence(confidence)
                .anomalyScore(volatilityLevel * 10)
                .detectionMethod("STATISTICAL")
                .recommendation("Рассмотреть снижение позиций или временную паузу в торговле")
                .requiresIntervention(volatilityLevel > 0.03)
                .build();
    }

    /**
     * Create a market gap anomaly
     */
    public static AnomalyDetection marketGap(String instrumentId, double gapSize, boolean isGapUp) {
        return AnomalyDetection.builder()
                .anomalyType(isGapUp ? AnomalyType.GAP_UP : AnomalyType.GAP_DOWN)
                .description(String.format("Разрыв в цене: %.2f%% %s", gapSize * 100, isGapUp ? "вверх" : "вниз"))
                .instrumentId(instrumentId)
                .timestamp(LocalDateTime.now())
                .severity(gapSize > 0.02 ? Severity.HIGH : Severity.MEDIUM)
                .confidence(0.8)
                .anomalyScore(gapSize * 5)
                .detectionMethod("PATTERN_RECOGNITION")
                .recommendation("Проанализировать причины гэпа и скорректировать торговую стратегию")
                .requiresIntervention(gapSize > 0.03)
                .build();
    }
}