package com.tradingbot.tinkoff.monitoring;

import lombok.extern.slf4j.Slf4j;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.DoubleAdder;

/**
 * Application metrics collection using custom implementation
 * Provides comprehensive metrics for trading system performance and health
 */
@Slf4j
public class MetricsCollector {

    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(2);
    private final ConcurrentHashMap<String, Counter> counters = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Gauge> gauges = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Timer> timers = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Histogram> histograms = new ConcurrentHashMap<>();

    private volatile boolean isEnabled = true;
    private volatile long collectionIntervalSeconds = 30;

    public MetricsCollector() {
        startMetricsCollection();
    }

    /**
     * Start periodic metrics collection and cleanup
     */
    private void startMetricsCollection() {
        scheduler.scheduleAtFixedRate(this::collectAndStoreMetrics,
                collectionIntervalSeconds, collectionIntervalSeconds, TimeUnit.SECONDS);

        scheduler.scheduleAtFixedRate(this::cleanupOldMetrics,
                300, 300, TimeUnit.SECONDS); // Cleanup every 5 minutes

        log.info("MetricsCollector started with {} second interval", collectionIntervalSeconds);
    }

    /**
     * Increment a counter metric
     */
    public void incrementCounter(String name) {
        incrementCounter(name, 1.0, new String[0]);
    }

    public void incrementCounter(String name, double amount) {
        incrementCounter(name, amount, new String[0]);
    }

    public void incrementCounter(String name, double amount, String... tags) {
        if (!isEnabled) return;

        String key = createMetricKey(name, tags);
        counters.computeIfAbsent(key, k -> new Counter(name, tags)).add(amount);
    }

    /**
     * Set a gauge metric value
     */
    public void setGauge(String name, double value) {
        setGauge(name, value, new String[0]);
    }

    public void setGauge(String name, double value, String... tags) {
        if (!isEnabled) return;

        String key = createMetricKey(name, tags);
        gauges.computeIfAbsent(key, k -> new Gauge(name, tags)).set(value);
    }

    /**
     * Record a timer metric (duration in milliseconds)
     */
    public void recordTimer(String name, long durationMs) {
        recordTimer(name, durationMs, new String[0]);
    }

    public void recordTimer(String name, long durationMs, String... tags) {
        if (!isEnabled) return;

        String key = createMetricKey(name, tags);
        timers.computeIfAbsent(key, k -> new Timer(name, tags)).record(durationMs);
    }

    /**
     * Record a histogram metric
     */
    public void recordHistogram(String name, double value) {
        recordHistogram(name, value, new String[0]);
    }

    public void recordHistogram(String name, double value, String... tags) {
        if (!isEnabled) return;

        String key = createMetricKey(name, tags);
        histograms.computeIfAbsent(key, k -> new Histogram(name, tags)).observe(value);
    }

    /**
     * Record trading-specific metrics
     */
    public void recordSignalGenerated(String strategyName) {
        incrementCounter("trading_signals_generated_total", 1.0, "strategy", strategyName);
        setGauge("trading_last_signal_timestamp", System.currentTimeMillis() / 1000.0);
    }

    public void recordOrderPlaced(String direction, String instrumentType) {
        incrementCounter("trading_orders_placed_total", 1.0, "direction", direction, "type", instrumentType);
        setGauge("trading_last_order_timestamp", System.currentTimeMillis() / 1000.0);
    }

    public void recordOrderExecuted(double price, double quantity) {
        incrementCounter("trading_orders_executed_total");
        recordHistogram("trading_order_value", price * quantity);
        recordHistogram("trading_order_price", price);
    }

    public void recordPositionUpdate(String instrumentType, double currentValue, double unrealizedPnl) {
        setGauge("trading_positions_current_value", currentValue, "type", instrumentType);
        setGauge("trading_positions_unrealized_pnl", unrealizedPnl, "type", instrumentType);
        recordHistogram("trading_position_pnl", unrealizedPnl, "type", instrumentType);
    }

    public void recordApiCall(String apiMethod, String endpoint, long durationMs, boolean success) {
        String[] tags = {"method", apiMethod, "endpoint", endpoint, "success", String.valueOf(success)};
        recordTimer("api_request_duration_ms", durationMs, tags);
        incrementCounter("api_requests_total", 1.0, tags);

        if (!success) {
            incrementCounter("api_errors_total", 1.0, "method", apiMethod, "endpoint", endpoint);
        }
    }

    /**
     * Record system metrics
     */
    public void recordJvmMetrics() {
        try {
            Runtime runtime = Runtime.getRuntime();
            long totalMemory = runtime.totalMemory();
            long freeMemory = runtime.freeMemory();
            long usedMemory = totalMemory - freeMemory;
            long maxMemory = runtime.maxMemory();

            setGauge("jvm_memory_used_bytes", usedMemory);
            setGauge("jvm_memory_free_bytes", freeMemory);
            setGauge("jvm_memory_total_bytes", totalMemory);
            setGauge("jvm_memory_max_bytes", maxMemory);
            setGauge("jvm_memory_usage_ratio", (double) usedMemory / maxMemory);

            int activeThreads = Thread.activeCount();
            setGauge("jvm_threads_active", activeThreads);

            // Garbage collection metrics would need additional setup
        } catch (Exception e) {
            log.debug("Error collecting JVM metrics: {}", e.getMessage());
        }
    }

    public void recordSystemMetrics() {
        try {
            // CPU usage would need platform-specific implementation
            setGauge("system_uptime_seconds", System.currentTimeMillis() / 1000.0);

            // Application-specific metrics
            setGauge("application_start_time_seconds", getStartTimeSeconds());

        } catch (Exception e) {
            log.debug("Error collecting system metrics: {}", e.getMessage());
        }
    }

    /**
     * Get current metrics snapshot
     */
    public MetricsSnapshot getMetricsSnapshot() {
        return MetricsSnapshot.builder()
                .counters(new ConcurrentHashMap<>(counters))
                .gauges(new ConcurrentHashMap<>(gauges))
                .timers(new ConcurrentHashMap<>(timers))
                .histograms(new ConcurrentHashMap<>(histograms))
                .timestamp(Instant.now())
                .build();
    }

    /**
     * Get metric by name and tags
     */
    public double getMetricValue(String name, String... tags) {
        String key = createMetricKey(name, tags);

        if (counters.containsKey(key)) {
            return counters.get(key).get();
        } else if (gauges.containsKey(key)) {
            return gauges.get(key).get();
        } else if (timers.containsKey(key)) {
            return timers.get(key).getAverage();
        } else if (histograms.containsKey(key)) {
            return histograms.get(key).getAverage();
        }

        return Double.NaN;
    }

    /**
     * Reset all metrics
     */
    public void resetAll() {
        counters.clear();
        gauges.clear();
        timers.clear();
        histograms.clear();
        log.info("All metrics reset");
    }

    /**
     * Reset specific metric
     */
    public void resetMetric(String name, String... tags) {
        String key = createMetricKey(name, tags);
        counters.remove(key);
        gauges.remove(key);
        timers.remove(key);
        histograms.remove(key);
        log.debug("Metric reset: {}", key);
    }

    /**
     * Enable or disable metrics collection
     */
    public void setEnabled(boolean enabled) {
        this.isEnabled = enabled;
        log.info("Metrics collection {}", enabled ? "enabled" : "disabled");
    }

    /**
     * Set collection interval
     */
    public void setCollectionInterval(long intervalSeconds) {
        this.collectionIntervalSeconds = intervalSeconds;
        log.info("Metrics collection interval set to {} seconds", intervalSeconds);
    }

    /**
     * Shutdown the metrics collector
     */
    public void shutdown() {
        scheduler.shutdown();
        try {
            if (!scheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                scheduler.shutdownNow();
            }
        } catch (InterruptedException e) {
            scheduler.shutdownNow();
            Thread.currentThread().interrupt();
        }
        log.info("MetricsCollector shutdown");
    }

    // Private methods

    private String createMetricKey(String name, String... tags) {
        if (tags.length == 0) {
            return name;
        }
        StringBuilder key = new StringBuilder(name);
        for (int i = 0; i < tags.length; i += 2) {
            if (i + 1 < tags.length) {
                key.append("_").append(tags[i]).append("_").append(tags[i + 1]);
            }
        }
        return key.toString();
    }

    private void collectAndStoreMetrics() {
        try {
            recordJvmMetrics();
            recordSystemMetrics();
            log.trace("Metrics collection completed");
        } catch (Exception e) {
            log.error("Error during metrics collection", e);
        }
    }

    private void cleanupOldMetrics() {
        try {
            // Remove old metrics that haven't been updated recently
            Instant cutoff = Instant.now().minusSeconds(300); // 5 minutes

            gauges.entrySet().removeIf(entry -> {
                if (entry.getValue().getLastUpdate().isBefore(cutoff)) {
                    log.debug("Removed stale gauge metric: {}", entry.getKey());
                    return true;
                }
                return false;
            });

            timers.entrySet().removeIf(entry -> {
                if (entry.getValue().getLastUpdate().isBefore(cutoff)) {
                    log.debug("Removed stale timer metric: {}", entry.getKey());
                    return true;
                }
                return false;
            });

            histograms.entrySet().removeIf(entry -> {
                if (entry.getValue().getLastUpdate().isBefore(cutoff)) {
                    log.debug("Removed stale histogram metric: {}", entry.getKey());
                    return true;
                }
                return false;
            });

        } catch (Exception e) {
            log.error("Error during metrics cleanup", e);
        }
    }

    private double getStartTimeSeconds() {
        // This would need to be set at application startup
        return System.currentTimeMillis() / 1000.0; // Placeholder
    }

    // Metric data classes

    public static class Counter {
        private final String name;
        private final String[] tags;
        private final DoubleAdder value = new DoubleAdder();

        public Counter(String name, String[] tags) {
            this.name = name;
            this.tags = tags;
        }

        public void add(double amount) {
            value.add(amount);
        }

        public double get() {
            return value.sum();
        }

        public String getName() { return name; }
        public String[] getTags() { return tags; }
    }

    public static class Gauge {
        private final String name;
        private final String[] tags;
        private volatile double value = 0.0;
        private volatile Instant lastUpdate = Instant.now();

        public Gauge(String name, String[] tags) {
            this.name = name;
            this.tags = tags;
        }

        public void set(double value) {
            this.value = value;
            this.lastUpdate = Instant.now();
        }

        public double get() { return value; }
        public Instant getLastUpdate() { return lastUpdate; }
        public String getName() { return name; }
        public String[] getTags() { return tags; }
    }

    public static class Timer {
        private final String name;
        private final String[] tags;
        private final AtomicLong count = new AtomicLong(0);
        private final AtomicLong totalSum = new AtomicLong(0);
        private volatile Instant lastUpdate = Instant.now();

        public Timer(String name, String[] tags) {
            this.name = name;
            this.tags = tags;
        }

        public void record(long durationMs) {
            count.incrementAndGet();
            totalSum.addAndGet(durationMs);
            lastUpdate = Instant.now();
        }

        public long getCount() { return count.get(); }
        public double getAverage() {
            long c = count.get();
            return c > 0 ? (double) totalSum.get() / c : 0.0;
        }
        public Instant getLastUpdate() { return lastUpdate; }
        public String getName() { return name; }
        public String[] getTags() { return tags; }
    }

    public static class Histogram {
        private final String name;
        private final String[] tags;
        private final AtomicLong count = new AtomicLong(0);
        private final DoubleAdder sum = new DoubleAdder();
        private volatile Instant lastUpdate = Instant.now();

        public Histogram(String name, String[] tags) {
            this.name = name;
            this.tags = tags;
        }

        public void observe(double value) {
            count.incrementAndGet();
            sum.add(value);
            lastUpdate = Instant.now();
        }

        public long getCount() { return count.get(); }
        public double getSum() { return sum.sum(); }
        public double getAverage() {
            long c = count.get();
            return c > 0 ? sum.sum() / c : 0.0;
        }
        public Instant getLastUpdate() { return lastUpdate; }
        public String getName() { return name; }
        public String[] getTags() { return tags; }
    }

    @lombok.Builder
    @lombok.Data
    public static class MetricsSnapshot {
        private final ConcurrentHashMap<String, Counter> counters;
        private final ConcurrentHashMap<String, Gauge> gauges;
        private final ConcurrentHashMap<String, Timer> timers;
        private final ConcurrentHashMap<String, Histogram> histograms;
        private final Instant timestamp;
    }
}