package com.tradingbot.tinkoff.ai;

import com.tradingbot.tinkoff.model.TradableInstrument;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Result of AI market analysis
 * Contains all analysis results, insights, and metadata
 */
@Data
@Builder
public class MarketAnalysisResult {

    private TradableInstrument instrument;
    private MarketCondition condition;
    private List<MarketPattern> patterns;
    private List<AIInsight> insights;
    private TechnicalIndicators indicators;
    private VolatilityAnalysis volatility;
    private TrendAnalysis trend;
    private double marketStrength;
    private long analysisTime;
    private LocalDateTime timestamp;
    private DataQuality dataQuality;
    private String reason;

    // Additional metadata
    private boolean hasHighProbabilityPatterns;
    private boolean isHighRiskCondition;
    private boolean isOptimalForEntry;
    private boolean isOptimalForExit;

    // Confidence scores
    private double overallConfidence;
    private double entryConfidence;
    private double exitConfidence;

    public boolean isStrongBullish() {
        return marketStrength > 0.7 &&
               condition != null &&
               condition.getTrend() == MarketCondition.TrendType.STRONG &&
               condition.getType() == MarketCondition.MarketType.BULLISH;
    }

    public boolean isStrongBearish() {
        return marketStrength > 0.7 &&
               condition != null &&
               condition.getTrend() == MarketCondition.TrendType.STRONG &&
               condition.getType() == MarketCondition.MarketType.BEARISH;
    }

    public boolean isHighVolatility() {
        return volatility != null &&
               volatility.getLevel() == VolatilityAnalysis.VolatilityLevel.HIGH;
    }

    public boolean hasSupportingPatterns() {
        return patterns != null && !patterns.isEmpty() &&
               patterns.stream().anyMatch(p -> p.getConfidence() > 0.8);
    }

    public String getSummary() {
        return String.format("%s: %s %s, Strength=%.2f, Patterns=%d",
                instrument != null ? instrument.name() : "Unknown",
                condition != null ? condition.getType() : "Unknown",
                condition != null ? condition.getTrend() : "Unknown",
                marketStrength,
                patterns != null ? patterns.size() : 0);
    }
}