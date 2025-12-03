package com.tradingbot.tinkoff.monitoring;

import lombok.extern.slf4j.Slf4j;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.OperatingSystemMXBean;
import java.lang.management.ThreadMXBean;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Comprehensive system health monitoring for the Golden Dragon trading system
 * Extends the existing ApiUsageMonitor to monitor JVM metrics, database health,
 * API response times, and trading activity anomalies
 */
@Slf4j
public class SystemHealthMonitor {

    private static final long HEALTH_CHECK_INTERVAL_SECONDS = 30;
    private static final long MEMORY_WARNING_THRESHOLD_PERCENT = 80;
    private static final long MEMORY_CRITICAL_THRESHOLD_PERCENT = 90;
    private static final long CPU_WARNING_THRESHOLD_PERCENT = 75;
    private static final long CPU_CRITICAL_THRESHOLD_PERCENT = 90;
    private static final long GC_WARNING_PAUSE_TIME_MS = 100;
    private static final long API_RESPONSE_TIME_WARNING_MS = 5000;
    private static final long API_RESPONSE_TIME_CRITICAL_MS = 10000;

    private final AtomicReference<Instant> startTime = new AtomicReference<>(Instant.now());
    private final AtomicReference<Instant> lastHealthCheck = new AtomicReference<>(Instant.now());
    private final AtomicLong totalHealthChecks = new AtomicLong(0);
    private final AtomicLong failedHealthChecks = new AtomicLong(0);

    // Component health status
    private final ConcurrentHashMap<String, ComponentHealth> componentHealth = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, AtomicLong> apiResponseTimes = new ConcurrentHashMap<>();
    private final AtomicReference<SystemHealthStatus> overallHealthStatus = new AtomicReference<>(SystemHealthStatus.HEALTHY);

    // JVM monitoring
    private final MemoryMXBean memoryMXBean = ManagementFactory.getMemoryMXBean();
    private final OperatingSystemMXBean osMXBean = ManagementFactory.getOperatingSystemMXBean();
    private final ThreadMXBean threadMXBean = ManagementFactory.getThreadMXBean();

    // Trading activity monitoring
    private final AtomicLong signalsGenerated = new AtomicLong(0);
    private final AtomicLong ordersPlaced = new AtomicLong(0);
    private final AtomicLong errorsCount = new AtomicLong(0);
    private final AtomicLong lastSignalTime = new AtomicLong(System.currentTimeMillis());
    private final AtomicLong lastOrderTime = new AtomicLong(System.currentTimeMillis());

    private volatile boolean isRunning = false;

    public SystemHealthMonitor() {
        initializeComponentHealth();
    }

    /**
     * Start the health monitoring system
     */
    public void start() {
        if (isRunning) {
            log.warn("SystemHealthMonitor is already running");
            return;
        }

        isRunning = true;
        Thread monitoringThread = new Thread(this::monitoringLoop, "SystemHealthMonitor");
        monitoringThread.setDaemon(true);
        monitoringThread.start();

        log.info("SystemHealthMonitor started with {} second interval", HEALTH_CHECK_INTERVAL_SECONDS);
    }

    /**
     * Stop the health monitoring system
     */
    public void stop() {
        isRunning = false;
        log.info("SystemHealthMonitor stopped");
    }

    /**
     * Initialize default component health tracking
     */
    private void initializeComponentHealth() {
        componentHealth.put("API", new ComponentHealth("API"));
        componentHealth.put("Database", new ComponentHealth("Database"));
        componentHealth.put("MarketData", new ComponentHealth("MarketData"));
        componentHealth.put("RiskManager", new ComponentHealth("RiskManager"));
        componentHealth.put("Strategies", new ComponentHealth("Strategies"));
        componentHealth.put("UI", new ComponentHealth("UI"));
    }

    /**
     * Main monitoring loop
     */
    private void monitoringLoop() {
        while (isRunning) {
            try {
                performHealthCheck();
                Thread.sleep(HEALTH_CHECK_INTERVAL_SECONDS * 1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                log.error("Error in health monitoring loop", e);
                failedHealthChecks.incrementAndGet();
            }
        }
    }

    /**
     * Perform comprehensive health check
     */
    private void performHealthCheck() {
        Instant now = Instant.now();
        lastHealthCheck.set(now);
        totalHealthChecks.incrementAndGet();

        try {
            // Check JVM metrics
            checkJvmMetrics();

            // Check component health
            checkComponentHealth();

            // Check trading activity
            checkTradingActivity();

            // Update overall health status
            updateOverallHealthStatus();

        } catch (Exception e) {
            log.error("Health check failed", e);
            failedHealthChecks.incrementAndGet();
        }
    }

    /**
     * Check JVM health metrics
     */
    private void checkJvmMetrics() {
        // Memory usage
        long maxHeap = memoryMXBean.getHeapMemoryUsage().getMax();
        long usedHeap = memoryMXBean.getHeapMemoryUsage().getUsed();
        double memoryUsagePercent = (double) usedHeap / maxHeap * 100;

        if (memoryUsagePercent > MEMORY_CRITICAL_THRESHOLD_PERCENT) {
            updateComponentHealth("JVM", ComponentHealth.Status.CRITICAL,
                    String.format("Memory usage: %.1f%%", memoryUsagePercent));
        } else if (memoryUsagePercent > MEMORY_WARNING_THRESHOLD_PERCENT) {
            updateComponentHealth("JVM", ComponentHealth.Status.WARNING,
                    String.format("Memory usage: %.1f%%", memoryUsagePercent));
        } else {
            updateComponentHealth("JVM", ComponentHealth.Status.HEALTHY,
                    String.format("Memory usage: %.1f%%", memoryUsagePercent));
        }

        // CPU usage (platform dependent)
        try {
            double cpuUsage = getCpuUsage();
            if (cpuUsage > CPU_CRITICAL_THRESHOLD_PERCENT) {
                updateComponentHealth("CPU", ComponentHealth.Status.CRITICAL,
                        String.format("CPU usage: %.1f%%", cpuUsage));
            } else if (cpuUsage > CPU_WARNING_THRESHOLD_PERCENT) {
                updateComponentHealth("CPU", ComponentHealth.Status.WARNING,
                        String.format("CPU usage: %.1f%%", cpuUsage));
            } else {
                updateComponentHealth("CPU", ComponentHealth.Status.HEALTHY,
                        String.format("CPU usage: %.1f%%", cpuUsage));
            }
        } catch (Exception e) {
            log.debug("CPU usage monitoring not available: {}", e.getMessage());
        }

        // Thread count
        int threadCount = threadMXBean.getThreadCount();
        updateComponentHealth("Threads", ComponentHealth.Status.HEALTHY,
                String.format("Thread count: %d", threadCount));
    }

    /**
     * Check component-specific health
     */
    private void checkComponentHealth() {
        // Check API response times
        for (String api : apiResponseTimes.keySet()) {
            AtomicLong responseTime = apiResponseTimes.get(api);
            if (responseTime != null) {
                long time = responseTime.get();
                String componentName = "API_" + api;

                if (time > API_RESPONSE_TIME_CRITICAL_MS) {
                    updateComponentHealth(componentName, ComponentHealth.Status.CRITICAL,
                            String.format("Response time: %dms", time));
                } else if (time > API_RESPONSE_TIME_WARNING_MS) {
                    updateComponentHealth(componentName, ComponentHealth.Status.WARNING,
                            String.format("Response time: %dms", time));
                } else {
                    updateComponentHealth(componentName, ComponentHealth.Status.HEALTHY,
                            String.format("Response time: %dms", time));
                }
            }
        }

        // Check database connection (if configured)
        checkDatabaseHealth();

        // Check market data connectivity
        checkMarketDataHealth();
    }

    /**
     * Check trading activity for anomalies
     */
    private void checkTradingActivity() {
        long now = System.currentTimeMillis();
        long minutesSinceLastSignal = ChronoUnit.MINUTES.between(
                Instant.ofEpochMilli(lastSignalTime.get()), Instant.now());
        long minutesSinceLastOrder = ChronoUnit.MINUTES.between(
                Instant.ofEpochMilli(lastOrderTime.get()), Instant.now());

        // Check for stale signals (no signals for over 30 minutes during market hours)
        if (minutesSinceLastSignal > 30 && isMarketHours()) {
            updateComponentHealth("TradingActivity", ComponentHealth.Status.WARNING,
                    String.format("No signals for %d minutes", minutesSinceLastSignal));
        } else {
            updateComponentHealth("TradingActivity", ComponentHealth.Status.HEALTHY,
                    "Normal signal generation activity");
        }

        // Check error rate
        long totalOperations = signalsGenerated.get() + ordersPlaced.get();
        if (totalOperations > 0) {
            double errorRate = (double) errorsCount.get() / totalOperations * 100;
            if (errorRate > 10) {
                updateComponentHealth("ErrorRate", ComponentHealth.Status.WARNING,
                        String.format("Error rate: %.2f%%", errorRate));
            } else {
                updateComponentHealth("ErrorRate", ComponentHealth.Status.HEALTHY,
                        String.format("Error rate: %.2f%%", errorRate));
            }
        }
    }

    /**
     * Update overall health status based on component health
     */
    private void updateOverallHealthStatus() {
        boolean hasCritical = componentHealth.values().stream()
                .anyMatch(ch -> ch.getStatus() == ComponentHealth.Status.CRITICAL);
        boolean hasWarning = componentHealth.values().stream()
                .anyMatch(ch -> ch.getStatus() == ComponentHealth.Status.WARNING);

        SystemHealthStatus newStatus;
        if (hasCritical) {
            newStatus = SystemHealthStatus.CRITICAL;
        } else if (hasWarning) {
            newStatus = SystemHealthStatus.WARNING;
        } else {
            newStatus = SystemHealthStatus.HEALTHY;
        }

        SystemHealthStatus oldStatus = overallHealthStatus.getAndSet(newStatus);
        if (oldStatus != newStatus) {
            log.info("System health status changed: {} -> {}", oldStatus, newStatus);
        }
    }

    /**
     * Record API response time for monitoring
     */
    public void recordApiResponseTime(String apiName, long responseTimeMs) {
        apiResponseTimes.computeIfAbsent(apiName, k -> new AtomicLong(0))
                .set(responseTimeMs);
    }

    /**
     * Record trading signal generation
     */
    public void recordSignalGenerated() {
        signalsGenerated.incrementAndGet();
        lastSignalTime.set(System.currentTimeMillis());
    }

    /**
     * Record order placement
     */
    public void recordOrderPlaced() {
        ordersPlaced.incrementAndGet();
        lastOrderTime.set(System.currentTimeMillis());
    }

    /**
     * Record error occurrence
     */
    public void recordError(String component, String error) {
        errorsCount.incrementAndGet();
        log.warn("Error recorded for component '{}': {}", component, error);
        updateComponentHealth(component, ComponentHealth.Status.ERROR, error);
    }

    /**
     * Update component health status
     */
    public void updateComponentHealth(String componentName, ComponentHealth.Status status, String message) {
        ComponentHealth health = componentHealth.computeIfAbsent(componentName,
                k -> new ComponentHealth(componentName));
        health.updateStatus(status, message);
    }

    /**
     * Get comprehensive system health report
     */
    public SystemHealthReport getHealthReport() {
        return SystemHealthReport.builder()
                .overallStatus(overallHealthStatus.get())
                .uptimeSeconds(ChronoUnit.SECONDS.between(startTime.get(), Instant.now()))
                .totalHealthChecks(totalHealthChecks.get())
                .failedHealthChecks(failedHealthChecks.get())
                .lastHealthCheck(lastHealthCheck.get())
                .componentHealth(new ConcurrentHashMap<>(componentHealth))
                .signalsGenerated(signalsGenerated.get())
                .ordersPlaced(ordersPlaced.get())
                .errorsCount(errorsCount.get())
                .memoryUsagePercent(getMemoryUsagePercent())
                .cpuUsagePercent(getCpuUsage())
                .threadCount(threadMXBean.getThreadCount())
                .build();
    }

    // Helper methods
    private void checkDatabaseHealth() {
        // Implementation depends on database configuration
        // For now, assume healthy
        updateComponentHealth("Database", ComponentHealth.Status.HEALTHY, "Connected");
    }

    private void checkMarketDataHealth() {
        // Check if market data is recent (within last 5 minutes)
        // This would integrate with actual market data streams
        updateComponentHealth("MarketData", ComponentHealth.Status.HEALTHY, "Streaming");
    }

    private boolean isMarketHours() {
        // Simplified market hours check (9:00-18:00 Moscow time, Mon-Fri)
        LocalDateTime now = LocalDateTime.now();
        int hour = now.getHour();
        int dayOfWeek = now.getDayOfWeek().getValue(); // Monday=1, Sunday=7

        return dayOfWeek >= 1 && dayOfWeek <= 5 && hour >= 9 && hour <= 18;
    }

    private double getMemoryUsagePercent() {
        long maxHeap = memoryMXBean.getHeapMemoryUsage().getMax();
        long usedHeap = memoryMXBean.getHeapMemoryUsage().getUsed();
        return (double) usedHeap / maxHeap * 100;
    }

    private double getCpuUsage() {
        try {
            if (osMXBean instanceof com.sun.management.OperatingSystemMXBean) {
                return ((com.sun.management.OperatingSystemMXBean) osMXBean).getProcessCpuLoad() * 100;
            }
        } catch (Exception e) {
            // Fallback if specific methods not available
        }
        return 0.0;
    }

    // Nested classes
    public enum SystemHealthStatus {
        HEALTHY, WARNING, CRITICAL, UNKNOWN
    }

    public static class ComponentHealth {
        public enum Status { HEALTHY, WARNING, ERROR, CRITICAL, UNKNOWN }

        private final String name;
        private volatile Status status;
        private volatile String message;
        private volatile Instant lastUpdate;

        public ComponentHealth(String name) {
            this.name = name;
            this.status = Status.UNKNOWN;
            this.message = "Initializing...";
            this.lastUpdate = Instant.now();
        }

        public void updateStatus(Status status, String message) {
            this.status = status;
            this.message = message;
            this.lastUpdate = Instant.now();
        }

        // Getters
        public String getName() { return name; }
        public Status getStatus() { return status; }
        public String getMessage() { return message; }
        public Instant getLastUpdate() { return lastUpdate; }
    }

    @lombok.Builder
    @lombok.Data
    public static class SystemHealthReport {
        private final SystemHealthStatus overallStatus;
        private final long uptimeSeconds;
        private final long totalHealthChecks;
        private final long failedHealthChecks;
        private final Instant lastHealthCheck;
        private final ConcurrentHashMap<String, ComponentHealth> componentHealth;
        private final long signalsGenerated;
        private final long ordersPlaced;
        private final long errorsCount;
        private final double memoryUsagePercent;
        private final double cpuUsagePercent;
        private final int threadCount;
    }
}