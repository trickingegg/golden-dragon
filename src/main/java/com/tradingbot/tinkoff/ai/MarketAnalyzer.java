package com.tradingbot.tinkoff.ai;

import com.tradingbot.tinkoff.model.TradableInstrument;
import com.tradingbot.tinkoff.monitoring.MetricsCollector;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * AI Market Analyzer
 * Analyzes market conditions, recognizes patterns, and provides intelligent market insights
 */
@Slf4j
public class MarketAnalyzer {

    private final AITradingConfig.MarketAnalysisConfig config;
    private final MetricsCollector metricsCollector;

    // Pattern recognition
    private final Map<String, List<MarketPattern>> recognizedPatterns = new ConcurrentHashMap<>();
    private final Map<String, MarketCondition> currentConditions = new ConcurrentHashMap<>();

    // Technical indicators cache
    private final Map<String, TechnicalIndicators> indicatorCache = new ConcurrentHashMap<>();

    // Market sentiment and volatility tracking
    private final Map<String, VolatilityAnalysis> volatilityHistory = new ConcurrentHashMap<>();
    private final Map<String, TrendAnalysis> trendHistory = new ConcurrentHashMap<>();

    public MarketAnalyzer(AITradingConfig config, MetricsCollector metricsCollector) {
        this.config = config.getMarketAnalysis();
        this.metricsCollector = metricsCollector;
        log.info("AI Market Analyzer initialized with pattern recognition: {}", config.isEnablePatternRecognition());
    }

    /**
     * Analyze market data for a specific instrument
     */
    public MarketAnalysisResult analyzeMarket(TradableInstrument instrument, List<Object> marketData, InstrumentAIState state) {
        String instrumentKey = instrument.identifier();
        long startTime = System.currentTimeMillis();

        try {
            log.debug("Analyzing market data for {}", instrumentKey);

            // Extract price data and volumes
            PriceData priceData = extractPriceData(marketData);
            VolumeData volumeData = extractVolumeData(marketData);

            if (priceData == null || priceData.getPrices().isEmpty()) {
                log.warn("No valid price data available for {}", instrumentKey);
                return createEmptyResult(instrument, "No price data available");
            }

            // Calculate technical indicators
            TechnicalIndicators indicators = calculateTechnicalIndicators(priceData, instrumentKey);

            // Analyze market conditions
            MarketCondition condition = analyzeMarketCondition(indicators, volumeData, instrumentKey);

            // Recognize patterns if enabled
            List<MarketPattern> patterns = new ArrayList<>();
            if (config.isEnablePatternRecognition()) {
                patterns = recognizePatterns(indicators, priceData, instrumentKey);
                storePatterns(instrumentKey, patterns);
            }

            // Analyze volatility
            VolatilityAnalysis volatility = analyzeVolatility(indicators, instrumentKey);

            // Analyze trend
            TrendAnalysis trend = analyzeTrend(indicators, instrumentKey);

            // Generate AI insights
            List<AIInsight> insights = generateAIInsights(indicators, condition, patterns, volatility, trend, instrumentKey);

            // Calculate market strength score
            double marketStrength = calculateMarketStrength(indicators, condition, patterns, volatility);

            // Create result
            MarketAnalysisResult result = MarketAnalysisResult.builder()
                    .instrument(instrument)
                    .condition(condition)
                    .patterns(patterns)
                    .insights(insights)
                    .indicators(indicators)
                    .volatility(volatility)
                    .trend(trend)
                    .marketStrength(marketStrength)
                    .analysisTime(System.currentTimeMillis() - startTime)
                    .timestamp(LocalDateTime.now())
                    .dataQuality(validateDataQuality(priceData, volumeData))
                    .build();

            // Update caches
            currentConditions.put(instrumentKey, condition);
            indicatorCache.put(instrumentKey, indicators);

            // Record metrics
            metricsCollector.recordTimer("ai_market_analysis_time_ms", result.getAnalysisTime());
            metricsCollector.incrementCounter("ai_market_analyses_total");
            metricsCollector.recordHistogram("ai_patterns_detected", patterns.size());

            log.debug("Market analysis completed for {}: strength={:.2f}, patterns={}, condition={}",
                    instrumentKey, marketStrength, patterns.size(), condition.getType());

            return result;

        } catch (Exception e) {
            log.error("Error analyzing market for {}", instrumentKey, e);
            metricsCollector.incrementCounter("ai_market_analysis_errors");

            return createErrorResult(instrument, e);
        }
    }

    /**
     * Request immediate analysis for high-frequency decision making
     */
    public void requestAnalysis(TradableInstrument instrument, InstrumentAIState state) {
        String instrumentKey = instrument.identifier();

        try {
            // Get current cached data
            TechnicalIndicators indicators = indicatorCache.get(instrumentKey);
            MarketCondition condition = currentConditions.get(instrumentKey);

            if (indicators == null || condition == null) {
                log.debug("No cached data available for {} - analysis skipped", instrumentKey);
                return;
            }

            // Quick re-analysis based on recent changes
            MarketAnalysisResult quickResult = performQuickAnalysis(instrument, indicators, condition);

            // Notify decision engine of new analysis
            if (quickResult.getMarketStrength() > config.getMinTrendStrength()) {
                log.debug("Quick analysis for {} indicates strong market conditions (strength: {:.2f})",
                        instrumentKey, quickResult.getMarketStrength());

                // This would trigger a new decision cycle
                // Implementation would notify the decision engine
            }

        } catch (Exception e) {
            log.error("Error in quick analysis for {}", instrumentKey, e);
        }
    }

    // Private analysis methods

    private PriceData extractPriceData(List<Object> marketData) {
        try {
            List<Double> prices = new ArrayList<>();
            List<Double> highs = new ArrayList<>();
            List<Double> lows = new ArrayList<>();
            List<LocalDateTime> timestamps = new ArrayList<>();

            for (Object data : marketData) {
                // This would be adapted to actual market data structure
                // For now, assume we have some way to extract price information
                if (data instanceof ru.tinkoff.piapi.contract.v1.HistoricCandle) {
                    ru.tinkoff.piapi.contract.v1.HistoricCandle candle = (ru.tinkoff.piapi.contract.v1.HistoricCandle) data;
                    prices.add(candle.getClose().getUnits() + candle.getClose().getNano() / 1e9);
                    highs.add(candle.getHigh().getUnits() + candle.getHigh().getNano() / 1e9);
                    lows.add(candle.getLow().getUnits() + candle.getLow().getNano() / 1e9);
                    timestamps.add(LocalDateTime.now()); // Would use actual timestamp
                }
            }

            if (prices.isEmpty()) return null;

            return new PriceData(prices, highs, lows, timestamps);
        } catch (Exception e) {
            log.error("Error extracting price data", e);
            return null;
        }
    }

    private VolumeData extractVolumeData(List<Object> marketData) {
        try {
            List<Long> volumes = new ArrayList<>();

            for (Object data : marketData) {
                if (data instanceof ru.tinkoff.piapi.contract.v1.HistoricCandle) {
                    ru.tinkoff.piapi.contract.v1.HistoricCandle candle = (ru.tinkoff.piapi.contract.v1.HistoricCandle) data;
                    volumes.add(candle.getVolume());
                }
            }

            return new VolumeData(volumes);
        } catch (Exception e) {
            log.error("Error extracting volume data", e);
            return new VolumeData(new ArrayList<>());
        }
    }

    private TechnicalIndicators calculateTechnicalIndicators(PriceData priceData, String instrumentKey) {
        List<Double> prices = priceData.getPrices();

        if (prices.size() < 20) {
            return new TechnicalIndicators(); // Return empty indicators for insufficient data
        }

        TechnicalIndicators indicators = new TechnicalIndicators();

        // Simple Moving Averages
        indicators.setSma5(calculateSMA(prices, 5));
        indicators.setSma10(calculateSMA(prices, 10));
        indicators.setSma20(calculateSMA(prices, 20));
        indicators.setSma50(calculateSMA(prices, Math.min(50, prices.size())));

        // Exponential Moving Averages
        indicators.setEma12(calculateEMA(prices, 12));
        indicators.setEma26(calculateEMA(prices, 26));

        // RSI
        indicators.setRsi(calculateRSI(prices, 14));

        // MACD
        MACDValues macd = calculateMACD(prices);
        indicators.setMacd(macd.getMacd());
        indicators.setMacdSignal(macd.getSignal());
        indicators.setMacdHistogram(macd.getHistogram());

        // Bollinger Bands
        BollingerBands bollinger = calculateBollingerBands(prices, 20, 2.0);
        indicators.setBollingerUpper(bollinger.getUpper());
        indicators.setBollingerMiddle(bollinger.getMiddle());
        indicators.setBollingerLower(bollinger.getLower());

        // Volatility
        indicators.setVolatility(calculateVolatility(prices, 14));

        // Trend indicators
        indicators.setTrendStrength(calculateTrendStrength(prices, 20));

        return indicators;
    }

    private MarketCondition analyzeMarketCondition(TechnicalIndicators indicators, VolumeData volumeData, String instrumentKey) {
        MarketCondition.MarketType marketType = determineMarketType(indicators);
        MarketCondition.TrendType trendType = determineTrendType(indicators);
        MarketCondition.VolatilityType volatilityType = determineVolatilityType(indicators);

        // Analyze volume if available
        boolean volumeConfirmation = false;
        if (!volumeData.getVolumes().isEmpty()) {
            volumeConfirmation = hasVolumeConfirmation(volumeData);
        }

        return MarketCondition.builder()
                .type(marketType)
                .trend(trendType)
                .volatility(volatilityType)
                .volumeConfirmation(volumeConfirmation)
                .timestamp(LocalDateTime.now())
                .build();
    }

    private List<MarketPattern> recognizePatterns(TechnicalIndicators indicators, PriceData priceData, String instrumentKey) {
        List<MarketPattern> patterns = new ArrayList<>();

        List<Double> prices = priceData.getPrices();
        if (prices.size() < 10) return patterns;

        // Recognize candlestick patterns
        patterns.addAll(recognizeCandlestickPatterns(priceData));

        // Recognize technical patterns
        patterns.addAll(recognizeTechnicalPatterns(indicators));

        // Recognize volume patterns
        patterns.addAll(recognizeVolumePatterns(indicators));

        // Filter patterns by confidence
        return patterns.stream()
                .filter(pattern -> pattern.getConfidence() >= config.getPatternMatchThreshold())
                .sorted((p1, p2) -> Double.compare(p2.getConfidence(), p1.getConfidence()))
                .limit(config.getMaxPatternsToConsider())
                .collect(Collectors.toList());
    }

    private VolatilityAnalysis analyzeVolatility(TechnicalIndicators indicators, String instrumentKey) {
        double currentVolatility = indicators.getVolatility();
        double avgVolatility = getAverageVolatility(instrumentKey);
        double volatilityPercentile = calculateVolatilityPercentile(currentVolatility, instrumentKey);

        VolatilityAnalysis.VolatilityLevel level = determineVolatilityLevel(currentVolatility, avgVolatility);

        return VolatilityAnalysis.builder()
                .currentVolatility(currentVolatility)
                .averageVolatility(avgVolatility)
                .percentile(volatilityPercentile)
                .level(level)
                .isIncreasing(isVolatilityIncreasing(instrumentKey))
                .timestamp(LocalDateTime.now())
                .build();
    }

    private TrendAnalysis analyzeTrend(TechnicalIndicators indicators, String instrumentKey) {
        double trendStrength = indicators.getTrendStrength();
        TrendAnalysis.TrendDirection direction = determineTrendDirection(indicators);
        double trendDuration = calculateTrendDuration(instrumentKey);
        double trendAcceleration = calculateTrendAcceleration(instrumentKey);

        return TrendAnalysis.builder()
                .direction(direction)
                .strength(trendStrength)
                .duration(trendDuration)
                .acceleration(trendAcceleration)
                .isChanging(isTrendChanging(instrumentKey))
                .timestamp(LocalDateTime.now())
                .build();
    }

    private List<AIInsight> generateAIInsights(TechnicalIndicators indicators, MarketCondition condition,
                                             List<MarketPattern> patterns, VolatilityAnalysis volatility,
                                             TrendAnalysis trend, String instrumentKey) {
        List<AIInsight> insights = new ArrayList<>();

        // Generate insights based on technical indicators
        insights.addAll(generateTechnicalInsights(indicators));

        // Generate insights based on market condition
        insights.add(generateConditionInsight(condition));

        // Generate insights based on patterns
        if (!patterns.isEmpty()) {
            insights.add(generatePatternInsight(patterns));
        }

        // Generate volatility insights
        insights.add(generateVolatilityInsight(volatility));

        // Generate trend insights
        insights.add(generateTrendInsight(trend));

        // Generate combined insights
        insights.addAll(generateCombinedInsights(indicators, condition, patterns, volatility, trend));

        return insights.stream()
                .filter(insight -> insight.getConfidence() > 0.6)
                .collect(Collectors.toList());
    }

    private double calculateMarketStrength(TechnicalIndicators indicators, MarketCondition condition,
                                          List<MarketPattern> patterns, VolatilityAnalysis volatility) {
        double strength = 0.0;

        // Technical indicator strength (0-40 points)
        strength += calculateTechnicalStrength(indicators) * 0.4;

        // Market condition strength (0-20 points)
        strength += calculateConditionStrength(condition) * 0.2;

        // Pattern strength (0-20 points)
        strength += calculatePatternStrength(patterns) * 0.2;

        // Volatility adjustment (0-20 points)
        strength += calculateVolatilityStrength(volatility) * 0.2;

        return Math.max(0.0, Math.min(1.0, strength));
    }

    // Technical indicator calculation methods

    private Double calculateSMA(List<Double> prices, int period) {
        if (prices.size() < period) return null;
        double sum = prices.subList(prices.size() - period, prices.size()).stream()
                .mapToDouble(Double::doubleValue).sum();
        return sum / period;
    }

    private Double calculateEMA(List<Double> prices, int period) {
        if (prices.size() < period) return null;

        double multiplier = 2.0 / (period + 1);
        double ema = prices.get(0);

        for (int i = 1; i < prices.size(); i++) {
            ema = (prices.get(i) * multiplier) + (ema * (1 - multiplier));
        }

        return ema;
    }

    private Double calculateRSI(List<Double> prices, int period) {
        if (prices.size() < period + 1) return null;

        double gains = 0;
        double losses = 0;

        for (int i = prices.size() - period; i < prices.size(); i++) {
            double change = prices.get(i) - prices.get(i - 1);
            if (change > 0) {
                gains += change;
            } else {
                losses -= change;
            }
        }

        double avgGain = gains / period;
        double avgLoss = losses / period;

        if (avgLoss == 0) return 100.0;

        double rs = avgGain / avgLoss;
        return 100 - (100 / (1 + rs));
    }

    private MACDValues calculateMACD(List<Double> prices) {
        if (prices.size() < 26) return new MACDValues(0, 0, 0);

        Double ema12 = calculateEMA(prices, 12);
        Double ema26 = calculateEMA(prices, 26);

        if (ema12 == null || ema26 == null) return new MACDValues(0, 0, 0);

        double macd = ema12 - ema26;

        // For simplicity, using a basic signal line calculation
        double signal = macd * 0.9; // Simplified EMA of MACD
        double histogram = macd - signal;

        return new MACDValues(macd, signal, histogram);
    }

    private BollingerBands calculateBollingerBands(List<Double> prices, int period, double stdDevMultiplier) {
        if (prices.size() < period) return new BollingerBands(0, 0, 0);

        List<Double> recentPrices = prices.subList(prices.size() - period, prices.size());
        double middle = recentPrices.stream().mapToDouble(Double::doubleValue).average().orElse(0);

        double variance = recentPrices.stream()
                .mapToDouble(price -> Math.pow(price - middle, 2))
                .average().orElse(0);
        double stdDev = Math.sqrt(variance);

        return new BollingerBands(middle + (stdDev * stdDevMultiplier), middle, middle - (stdDev * stdDevMultiplier));
    }

    private Double calculateVolatility(List<Double> prices, int period) {
        if (prices.size() < period) return null;

        List<Double> returns = new ArrayList<>();
        for (int i = 1; i < prices.size(); i++) {
            double priceChange = (prices.get(i) - prices.get(i - 1)) / prices.get(i - 1);
            returns.add(Math.abs(priceChange));
        }

        double avgVolatility = returns.stream().mapToDouble(Double::doubleValue).average().orElse(0);
        return avgVolatility * 100; // Convert to percentage
    }

    private Double calculateTrendStrength(List<Double> prices, int period) {
        if (prices.size() < period) return null;

        // Simple linear regression to calculate trend strength
        List<Double> recentPrices = prices.subList(prices.size() - period, prices.size());

        double n = period;
        double sumX = 0, sumY = 0, sumXY = 0, sumX2 = 0;

        for (int i = 0; i < period; i++) {
            sumX += i;
            sumY += recentPrices.get(i);
            sumXY += i * recentPrices.get(i);
            sumX2 += i * i;
        }

        double slope = (n * sumXY - sumX * sumY) / (n * sumX2 - sumX * sumX);
        double avgY = sumY / n;

        // Calculate R-squared for trend strength
        double ssTot = 0, ssRes = 0;
        for (int i = 0; i < period; i++) {
            double predicted = avgY + slope * i;
            ssTot += Math.pow(recentPrices.get(i) - avgY, 2);
            ssRes += Math.pow(recentPrices.get(i) - predicted, 2);
        }

        double rSquared = 1 - (ssRes / ssTot);
        return Math.abs(rSquared); // Return absolute value as strength
    }

    // Helper data classes

    private static class PriceData {
        private final List<Double> prices;
        private final List<Double> highs;
        private final List<Double> lows;
        private final List<LocalDateTime> timestamps;

        public PriceData(List<Double> prices, List<Double> highs, List<Double> lows, List<LocalDateTime> timestamps) {
            this.prices = prices;
            this.highs = highs;
            this.lows = lows;
            this.timestamps = timestamps;
        }

        public List<Double> getPrices() { return prices; }
        public List<Double> getHighs() { return highs; }
        public List<Double> getLows() { return lows; }
        public List<LocalDateTime> getTimestamps() { return timestamps; }
    }

    private static class VolumeData {
        private final List<Long> volumes;

        public VolumeData(List<Long> volumes) {
            this.volumes = volumes;
        }

        public List<Long> getVolumes() { return volumes; }
    }

    private static class MACDValues {
        private final double macd;
        private final double signal;
        private final double histogram;

        public MACDValues(double macd, double signal, double histogram) {
            this.macd = macd;
            this.signal = signal;
            this.histogram = histogram;
        }

        public double getMacd() { return macd; }
        public double getSignal() { return signal; }
        public double getHistogram() { return histogram; }
    }

    private static class BollingerBands {
        private final double upper;
        private final double middle;
        private final double lower;

        public BollingerBands(double upper, double middle, double lower) {
            this.upper = upper;
            this.middle = middle;
            this.lower = lower;
        }

        public double getUpper() { return upper; }
        public double getMiddle() { return middle; }
        public double getLower() { return lower; }
    }

    // Result creation methods

    private MarketAnalysisResult createEmptyResult(TradableInstrument instrument, String reason) {
        return MarketAnalysisResult.builder()
                .instrument(instrument)
                .reason(reason)
                .marketStrength(0.0)
                .analysisTime(0)
                .timestamp(LocalDateTime.now())
                .dataQuality(DataQuality.INSUFFICIENT_DATA)
                .build();
    }

    private MarketAnalysisResult createErrorResult(TradableInstrument instrument, Exception error) {
        return MarketAnalysisResult.builder()
                .instrument(instrument)
                .reason("Analysis error: " + error.getMessage())
                .marketStrength(0.0)
                .analysisTime(0)
                .timestamp(LocalDateTime.now())
                .dataQuality(DataQuality.ERROR)
                .build();
    }

    // Placeholder methods for more complex analysis
    // These would be implemented with actual algorithms

    private MarketCondition.MarketType determineMarketType(TechnicalIndicators indicators) {
        // Simplified implementation
        if (indicators.getSma20() == null) return MarketCondition.MarketType.UNKNOWN;
        if (indicators.getSma20() > indicators.getSma50()) {
            return MarketCondition.MarketType.BULLISH;
        } else {
            return MarketCondition.MarketType.BEARISH;
        }
    }

    private MarketCondition.TrendType determineTrendType(TechnicalIndicators indicators) {
        if (indicators.getTrendStrength() == null) return MarketCondition.TrendType.SIDEWAYS;
        if (indicators.getTrendStrength() > 0.7) {
            return MarketCondition.TrendType.STRONG;
        } else if (indicators.getTrendStrength() > 0.3) {
            return MarketCondition.TrendType.MODERATE;
        } else {
            return MarketCondition.TrendType.WEAK;
        }
    }

    private MarketCondition.VolatilityType determineVolatilityType(TechnicalIndicators indicators) {
        if (indicators.getVolatility() == null) return MarketCondition.VolatilityType.LOW;
        if (indicators.getVolatility() > 0.03) {
            return MarketCondition.VolatilityType.HIGH;
        } else if (indicators.getVolatility() > 0.015) {
            return MarketCondition.VolatilityType.MEDIUM;
        } else {
            return MarketCondition.VolatilityType.LOW;
        }
    }

    private boolean hasVolumeConfirmation(VolumeData volumeData) {
        if (volumeData.getVolumes().isEmpty()) return false;
        long recentVolume = volumeData.getVolumes().get(volumeData.getVolumes().size() - 1);
        long avgVolume = volumeData.getVolumes().stream().mapToLong(Long::longValue).sum() / volumeData.getVolumes().size();
        return recentVolume > (avgVolume * config.getVolumeConfirmationThreshold());
    }

    // Additional helper methods would be implemented here
    private List<MarketPattern> recognizeCandlestickPatterns(PriceData priceData) { return new ArrayList<>(); }
    private List<MarketPattern> recognizeTechnicalPatterns(TechnicalIndicators indicators) { return new ArrayList<>(); }
    private List<MarketPattern> recognizeVolumePatterns(TechnicalIndicators indicators) { return new ArrayList<>(); }
    private double calculateTechnicalStrength(TechnicalIndicators indicators) { return 0.5; }
    private double calculateConditionStrength(MarketCondition condition) { return 0.5; }
    private double calculatePatternStrength(List<MarketPattern> patterns) { return 0.5; }
    private double calculateVolatilityStrength(VolatilityAnalysis volatility) { return 0.5; }
    private DataQuality validateDataQuality(PriceData priceData, VolumeData volumeData) { return DataQuality.GOOD; }
    private void storePatterns(String instrumentKey, List<MarketPattern> patterns) {}
    private MarketAnalysisResult performQuickAnalysis(TradableInstrument instrument, TechnicalIndicators indicators, MarketCondition condition) { return null; }
    private double getAverageVolatility(String instrumentKey) { return 0.02; }
    private double calculateVolatilityPercentile(double currentVolatility, String instrumentKey) { return 0.5; }
    private VolatilityAnalysis.VolatilityLevel determineVolatilityLevel(double currentVolatility, double avgVolatility) { return VolatilityAnalysis.VolatilityLevel.MEDIUM; }
    private boolean isVolatilityIncreasing(String instrumentKey) { return false; }
    private TrendAnalysis.TrendDirection determineTrendDirection(TechnicalIndicators indicators) { return TrendAnalysis.TrendDirection.NEUTRAL; }
    private double calculateTrendDuration(String instrumentKey) { return 0.0; }
    private double calculateTrendAcceleration(String instrumentKey) { return 0.0; }
    private boolean isTrendChanging(String instrumentKey) { return false; }
    private List<AIInsight> generateTechnicalInsights(TechnicalIndicators indicators) { return new ArrayList<>(); }
    private AIInsight generateConditionInsight(MarketCondition condition) { return null; }
    private AIInsight generatePatternInsight(List<MarketPattern> patterns) { return null; }
    private AIInsight generateVolatilityInsight(VolatilityAnalysis volatility) { return null; }
    private AIInsight generateTrendInsight(TrendAnalysis trend) { return null; }
    private List<AIInsight> generateCombinedInsights(TechnicalIndicators indicators, MarketCondition condition, List<MarketPattern> patterns, VolatilityAnalysis volatility, TrendAnalysis trend) { return new ArrayList<>(); }
}