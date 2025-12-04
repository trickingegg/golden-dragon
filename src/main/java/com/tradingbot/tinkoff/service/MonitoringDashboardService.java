package com.tradingbot.tinkoff.service;

import com.tradingbot.tinkoff.monitoring.AlertManager;
import com.tradingbot.tinkoff.monitoring.MetricsCollector;
import com.tradingbot.tinkoff.monitoring.SystemHealthMonitor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Manages system health monitoring integration, metrics collection coordination,
 * dashboard status updates, and alert management integration.
 */
@Slf4j
public class MonitoringDashboardService {

    private static final Logger logger = LoggerFactory.getLogger(MonitoringDashboardService.class);

    private final ApiServiceManager apiServiceManager;
    private final MonitoringUICallback uiCallback;

    // Monitoring components
    private SystemHealthMonitor systemHealthMonitor;
    private AlertManager alertManager;
    private MetricsCollector metricsCollector;

    public MonitoringDashboardService(ApiServiceManager apiServiceManager, MonitoringUICallback uiCallback) {
        this.apiServiceManager = apiServiceManager;
        this.uiCallback = uiCallback;
    }

    /**
     * Initialize monitoring and alert systems
     */
    public void initialize() {
        try {
            // Initialize monitoring components
            systemHealthMonitor = new SystemHealthMonitor();
            systemHealthMonitor.start();

            alertManager = new AlertManager();
            metricsCollector = new MetricsCollector();

            uiCallback.log("✅ Системы мониторинга и безопасности инициализированы");
            logger.info("Monitoring systems initialized successfully");

            // Update initial status
            updateSystemHealthStatus();

        } catch (Exception e) {
            logger.error("Ошибка инициализации систем мониторинга", e);
            uiCallback.log("❌ Ошибка инициализации систем мониторинга: " + e.getMessage());
            throw new RuntimeException("Не удалось инициализировать системы мониторинга", e);
        }
    }

    /**
     * Update system health status display
     */
    public void updateSystemHealthStatus() {
        try {
            SystemHealthMonitor.SystemHealthReport report = systemHealthMonitor.getHealthReport();
            uiCallback.updateSystemHealthDisplay(report);
        } catch (Exception e) {
            logger.error("Error updating system health status", e);
            uiCallback.updateSystemHealthDisplayWithError("Ошибка мониторинга");
        }
    }

    /**
     * Update API status display
     */
    public void updateApiStatus() {
        try {
            boolean connected = apiServiceManager.isConnected();
            uiCallback.updateApiStatusDisplay(connected);
        } catch (Exception e) {
            logger.error("Error updating API status", e);
            uiCallback.updateApiStatusDisplay(false);
        }
    }

    /**
     * Show system metrics dialog
     */
    public void showMetrics() {
        try {
            SystemHealthMonitor.SystemHealthReport report = systemHealthMonitor.getHealthReport();
            String metricsText = String.format(
                    "=== МЕТРИКИ СИСТЕМЫ ===\n" +
                    "Общий статус: %s\n" +
                    "Время работы: %d секунд\n" +
                    "Память: %.1f%%\n" +
                    "CPU: %.1f%%\n" +
                    "Потоки: %d\n" +
                    "Сигналов: %d\n" +
                    "Ордеров: %d\n" +
                    "Ошибок: %d\n" +
                    "\n=== АКТИВНЫЕ ОПОВЕЩЕНИЯ ===\n" +
                    "%s",
                    report.getOverallStatus(),
                    report.getUptimeSeconds(),
                    report.getMemoryUsagePercent(),
                    report.getCpuUsagePercent(),
                    report.getThreadCount(),
                    report.getSignalsGenerated(),
                    report.getOrdersPlaced(),
                    report.getErrorsCount(),
                    alertManager.getActiveAlerts().isEmpty() ? "Нет активных оповещений" :
                            String.format("Активных оповещений: %d", alertManager.getActiveAlerts().size())
            );

            uiCallback.showMetricsDialog("Метрики системы", metricsText);
        } catch (Exception e) {
            logger.error("Error getting system metrics", e);
            uiCallback.showMetricsDialog("Ошибка метрик", "Не удалось получить метрики системы: " + e.getMessage());
        }
    }

    /**
     * Refresh all status displays
     */
    public void refreshAllStatuses() {
        uiCallback.log("🔄 Статусы обновлены");

        // Update system health
        updateSystemHealthStatus();

        // Update API status
        updateApiStatus();

        // Process alerts with current context
        if (alertManager != null && systemHealthMonitor != null) {
            AlertManager.AlertContext context = AlertManager.AlertContext.builder()
                    .systemHealthReport(systemHealthMonitor.getHealthReport())
                    .apiResponseTime(0)
                    .apiConnectionFailed(!apiServiceManager.isConnected())
                    .isCredentialsLocked(false) // This should come from SecurityUIService
                    .hasSuspiciousActivity(false)
                    .isMarketHours(isMarketHours())
                    .build();

            alertManager.processAlerts(context);
        }
    }

    /**
     * Get metrics collector for use by other components
     */
    public MetricsCollector getMetricsCollector() {
        return metricsCollector;
    }

    /**
     * Get system health monitor for use by other components
     */
    public SystemHealthMonitor getSystemHealthMonitor() {
        return systemHealthMonitor;
    }

    /**
     * Get alert manager for use by other components
     */
    public AlertManager getAlertManager() {
        return alertManager;
    }

    /**
     * Check if it's market hours
     */
    private boolean isMarketHours() {
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        int hour = now.getHour();
        int dayOfWeek = now.getDayOfWeek().getValue(); // Monday=1, Sunday=7
        return dayOfWeek >= 1 && dayOfWeek <= 5 && hour >= 10 && hour <= 18; // simplified
    }

    /**
     * Shutdown monitoring systems
     */
    public void shutdown() {
        try {
            logger.info("🛑 Завершение работы систем мониторинга...");

            // Stop monitoring
            if (systemHealthMonitor != null) {
                systemHealthMonitor.stop();
            }

            if (metricsCollector != null) {
                metricsCollector.shutdown();
            }

            logger.info("✅ Системы мониторинга завершены корректно");
        } catch (Exception e) {
            logger.error("Ошибка при завершении работы систем мониторинга", e);
        }
    }

    /**
     * Callback interface for UI interactions
     */
    public interface MonitoringUICallback {
        void log(String message);
        void updateSystemHealthDisplay(SystemHealthMonitor.SystemHealthReport report);
        void updateSystemHealthDisplayWithError(String error);
        void updateApiStatusDisplay(boolean connected);
        void showMetricsDialog(String title, String message);
    }
}