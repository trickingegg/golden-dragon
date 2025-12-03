package com.tradingbot.tinkoff.monitoring;

import lombok.extern.slf4j.Slf4j;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Alert management system for the Golden Dragon trading system
 * Provides configurable alert rules, multiple alert channels, rate limiting,
 * and alert acknowledgment and resolution tracking
 */
@Slf4j
public class AlertManager {

    // Alert severity levels
    public enum AlertSeverity {
        INFO, WARNING, ERROR, CRITICAL
    }

    // Alert status
    public enum AlertStatus {
        ACTIVE, ACKNOWLEDGED, RESOLVED, SUPPRESSED
    }

    // Alert channels
    public enum AlertChannel {
        LOG, EMAIL, SLACK, WEBHOOK, UI_NOTIFICATION
    }

    private final ConcurrentHashMap<String, AlertRule> alertRules = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Alert> activeAlerts = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, AtomicLong> alertCounters = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<AlertChannel, AlertChannelHandler> channelHandlers = new ConcurrentHashMap<>();

    // Rate limiting
    private final int maxAlertsPerHour;
    private final long alertCooldownMinutes;

    private volatile boolean isEnabled = true;

    public AlertManager() {
        this(100, 15); // Default: 100 alerts per hour, 15 minute cooldown
    }

    public AlertManager(int maxAlertsPerHour, int alertCooldownMinutes) {
        this.maxAlertsPerHour = maxAlertsPerHour;
        this.alertCooldownMinutes = alertCooldownMinutes;

        initializeDefaultHandlers();
        initializeDefaultRules();
    }

    /**
     * Initialize default alert channel handlers
     */
    private void initializeDefaultHandlers() {
        channelHandlers.put(AlertChannel.LOG, new LogAlertHandler());
        channelHandlers.put(AlertChannel.EMAIL, new EmailAlertHandler());
        channelHandlers.put(AlertChannel.SLACK, new SlackAlertHandler());
        channelHandlers.put(AlertChannel.WEBHOOK, new WebhookAlertHandler());
        channelHandlers.put(AlertChannel.UI_NOTIFICATION, new UiNotificationAlertHandler());
    }

    /**
     * Initialize default alert rules
     */
    private void initializeDefaultRules() {
        // System health alerts
        addAlertRule(new AlertRule(
                "SYSTEM_HIGH_MEMORY",
                "System memory usage is critically high",
                AlertSeverity.WARNING,
                (ctx) -> ctx.getSystemHealthReport().getMemoryUsagePercent() > 85,
                AlertChannel.LOG, AlertChannel.UI_NOTIFICATION
        ));

        addAlertRule(new AlertRule(
                "SYSTEM_HIGH_CPU",
                "System CPU usage is critically high",
                AlertSeverity.WARNING,
                (ctx) -> ctx.getSystemHealthReport().getCpuUsagePercent() > 80,
                AlertChannel.LOG, AlertChannel.UI_NOTIFICATION
        ));

        addAlertRule(new AlertRule(
                "SYSTEM_CRITICAL_HEALTH",
                "System health is critical",
                AlertSeverity.CRITICAL,
                (ctx) -> ctx.getSystemHealthReport().getOverallStatus() ==
                          SystemHealthMonitor.SystemHealthStatus.CRITICAL,
                AlertChannel.LOG, AlertChannel.EMAIL, AlertChannel.UI_NOTIFICATION
        ));

        // API alerts
        addAlertRule(new AlertRule(
                "API_SLOW_RESPONSE",
                "API response time is slow",
                AlertSeverity.WARNING,
                (ctx) -> ctx.getApiResponseTime() > 5000,
                AlertChannel.LOG
        ));

        addAlertRule(new AlertRule(
                "API_CONNECTION_FAILED",
                "API connection failed",
                AlertSeverity.ERROR,
                (ctx) -> ctx.getApiConnectionFailed(),
                AlertChannel.LOG, AlertChannel.SLACK, AlertChannel.UI_NOTIFICATION
        ));

        // Trading alerts
        addAlertRule(new AlertRule(
                "TRADING_HIGH_ERROR_RATE",
                "Trading error rate is high",
                AlertSeverity.WARNING,
                (ctx) -> {
                    long totalOps = ctx.getSystemHealthReport().getSignalsGenerated() +
                                   ctx.getSystemHealthReport().getOrdersPlaced();
                    return totalOps > 0 &&
                           (double) ctx.getSystemHealthReport().getErrorsCount() / totalOps > 0.1;
                },
                AlertChannel.LOG, AlertChannel.UI_NOTIFICATION
        ));

        addAlertRule(new AlertRule(
                "TRADING_NO_SIGNALS",
                "No trading signals generated for extended period",
                AlertSeverity.INFO,
                (ctx) -> {
                    long lastSignalAge = ctx.getSystemHealthReport().getLastSignalAgeMinutes();
                    return lastSignalAge > 60 && ctx.isMarketHours();
                },
                AlertChannel.LOG
        ));

        // Security alerts
        addAlertRule(new AlertRule(
                "SECURITY_CREDENTIALS_LOCKED",
                "Security credentials are locked",
                AlertSeverity.WARNING,
                (ctx) -> ctx.isCredentialsLocked(),
                AlertChannel.LOG, AlertChannel.UI_NOTIFICATION
        ));

        addAlertRule(new AlertRule(
                "SECURITY_SUSPICIOUS_ACTIVITY",
                "Suspicious activity detected",
                AlertSeverity.ERROR,
                (ctx) -> ctx.hasSuspiciousActivity(),
                AlertChannel.LOG, AlertChannel.EMAIL, AlertChannel.SLACK
        ));
    }

    /**
     * Add a new alert rule
     */
    public void addAlertRule(AlertRule rule) {
        alertRules.put(rule.getId(), rule);
        log.info("Added alert rule: {}", rule.getId());
    }

    /**
     * Remove an alert rule
     */
    public void removeAlertRule(String ruleId) {
        alertRules.remove(ruleId);
        log.info("Removed alert rule: {}", ruleId);
    }

    /**
     * Process all alert rules with current context
     */
    public void processAlerts(AlertContext context) {
        if (!isEnabled) {
            return;
        }

        for (AlertRule rule : alertRules.values()) {
            try {
                if (rule.getCondition().test(context)) {
                    triggerAlert(rule, context);
                } else {
                    resolveAlert(rule.getId(), context);
                }
            } catch (Exception e) {
                log.error("Error processing alert rule: {}", rule.getId(), e);
            }
        }
    }

    /**
     * Trigger an alert for a rule
     */
    private void triggerAlert(AlertRule rule, AlertContext context) {
        String alertKey = rule.getId();

        // Check rate limiting
        if (!shouldTriggerAlert(alertKey)) {
            return;
        }

        // Update or create alert
        Alert alert = activeAlerts.computeIfAbsent(alertKey, k -> createNewAlert(rule, context));
        alert.updateLastTriggered();

        // Send to configured channels
        for (AlertChannel channel : rule.getChannels()) {
            try {
                AlertChannelHandler handler = channelHandlers.get(channel);
                if (handler != null) {
                    handler.sendAlert(alert, context);
                }
            } catch (Exception e) {
                log.error("Failed to send alert to channel {}: {}", channel, e.getMessage());
            }
        }

        log.info("Alert triggered: {} - {}", rule.getId(), rule.getMessage());
    }

    /**
     * Create a new alert instance
     */
    private Alert createNewAlert(AlertRule rule, AlertContext context) {
        return Alert.builder()
                .id(rule.getId())
                .title(rule.getTitle())
                .message(rule.getMessage())
                .severity(rule.getSeverity())
                .status(AlertStatus.ACTIVE)
                .firstTriggered(Instant.now())
                .lastTriggered(Instant.now())
                .triggerCount(1)
                .build();
    }

    /**
     * Check if alert should be triggered based on rate limiting
     */
    private boolean shouldTriggerAlert(String alertKey) {
        AtomicLong counter = alertCounters.computeIfAbsent(alertKey, k -> new AtomicLong(0));
        long currentCount = counter.incrementAndGet();

        // Simple rate limiting: max alerts per hour
        return currentCount <= maxAlertsPerHour;
    }

    /**
     * Resolve an alert when condition is no longer met
     */
    private void resolveAlert(String alertKey, AlertContext context) {
        Alert alert = activeAlerts.get(alertKey);
        if (alert != null && alert.getStatus() == AlertStatus.ACTIVE) {
            alert.resolve();
            log.info("Alert resolved: {} - {}", alertKey, alert.getMessage());
        }
    }

    /**
     * Acknowledge an alert
     */
    public void acknowledgeAlert(String alertId, String acknowledgedBy) {
        Alert alert = activeAlerts.get(alertId);
        if (alert != null) {
            alert.acknowledge(acknowledgedBy);
            log.info("Alert acknowledged: {} by {}", alertId, acknowledgedBy);
        }
    }

    /**
     * Manually suppress an alert
     */
    public void suppressAlert(String alertId, String suppressedBy, String reason) {
        Alert alert = activeAlerts.get(alertId);
        if (alert != null) {
            alert.suppress(suppressedBy, reason);
            log.info("Alert suppressed: {} by {} - {}", alertId, suppressedBy, reason);
        }
    }

    /**
     * Get all active alerts
     */
    public java.util.Map<String, Alert> getActiveAlerts() {
        return new java.util.HashMap<>(activeAlerts);
    }

    /**
     * Get alert statistics
     */
    public AlertStatistics getStatistics() {
        long activeCount = activeAlerts.values().stream()
                .filter(a -> a.getStatus() == AlertStatus.ACTIVE)
                .count();

        long acknowledgedCount = activeAlerts.values().stream()
                .filter(a -> a.getStatus() == AlertStatus.ACKNOWLEDGED)
                .count();

        long criticalCount = activeAlerts.values().stream()
                .filter(a -> a.getSeverity() == AlertSeverity.CRITICAL && a.getStatus() == AlertStatus.ACTIVE)
                .count();

        return AlertStatistics.builder()
                .totalAlerts(activeAlerts.size())
                .activeAlerts(activeCount)
                .acknowledgedAlerts(acknowledgedCount)
                .criticalAlerts(criticalCount)
                .totalRules(alertRules.size())
                .isEnabled(isEnabled)
                .build();
    }

    /**
     * Enable or disable alert manager
     */
    public void setEnabled(boolean enabled) {
        this.isEnabled = enabled;
        log.info("Alert manager {}", enabled ? "enabled" : "disabled");
    }

    // Alert channel handlers

    private static class LogAlertHandler implements AlertChannelHandler {
        @Override
        public void sendAlert(Alert alert, AlertContext context) {
            switch (alert.getSeverity()) {
                case CRITICAL:
                    log.error("[ALERT] {}: {}", alert.getTitle(), alert.getMessage());
                    break;
                case ERROR:
                    log.error("[ALERT] {}: {}", alert.getTitle(), alert.getMessage());
                    break;
                case WARNING:
                    log.warn("[ALERT] {}: {}", alert.getTitle(), alert.getMessage());
                    break;
                case INFO:
                    log.info("[ALERT] {}: {}", alert.getTitle(), alert.getMessage());
                    break;
            }
        }
    }

    private static class EmailAlertHandler implements AlertChannelHandler {
        @Override
        public void sendAlert(Alert alert, AlertContext context) {
            // Implementation would integrate with email service
            log.info("[EMAIL ALERT] {}: {}", alert.getTitle(), alert.getMessage());
        }
    }

    private static class SlackAlertHandler implements AlertChannelHandler {
        @Override
        public void sendAlert(Alert alert, AlertContext context) {
            // Implementation would integrate with Slack API
            log.info("[SLACK ALERT] {}: {}", alert.getTitle(), alert.getMessage());
        }
    }

    private static class WebhookAlertHandler implements AlertChannelHandler {
        @Override
        public void sendAlert(Alert alert, AlertContext context) {
            // Implementation would send HTTP webhook
            log.info("[WEBHOOK ALERT] {}: {}", alert.getTitle(), alert.getMessage());
        }
    }

    private static class UiNotificationAlertHandler implements AlertChannelHandler {
        @Override
        public void sendAlert(Alert alert, AlertContext context) {
            // Implementation would show UI notification
            log.info("[UI NOTIFICATION] {}: {}", alert.getTitle(), alert.getMessage());
        }
    }

    // Interfaces and data classes

    @FunctionalInterface
    public interface AlertCondition {
        boolean test(AlertContext context);
    }

    public interface AlertChannelHandler {
        void sendAlert(Alert alert, AlertContext context);
    }

    @lombok.Builder
    @lombok.Data
    public static class AlertRule {
        private final String id;
        private final String title;
        private final String message;
        private final AlertSeverity severity;
        private final AlertCondition condition;
        private final AlertChannel[] channels;
    }

    @lombok.Builder
    @lombok.Data
    public static class Alert {
        private final String id;
        private final String title;
        private final String message;
        private final AlertSeverity severity;
        private volatile AlertStatus status;
        private volatile Instant firstTriggered;
        private volatile Instant lastTriggered;
        private volatile Instant acknowledgedAt;
        private volatile Instant resolvedAt;
        private volatile String acknowledgedBy;
        private volatile String resolvedBy;
        private volatile String suppressionReason;
        private volatile long triggerCount;

        public void updateLastTriggered() {
            this.lastTriggered = Instant.now();
            this.triggerCount++;
        }

        public void acknowledge(String acknowledgedBy) {
            this.status = AlertStatus.ACKNOWLEDGED;
            this.acknowledgedAt = Instant.now();
            this.acknowledgedBy = acknowledgedBy;
        }

        public void resolve() {
            this.status = AlertStatus.RESOLVED;
            this.resolvedAt = Instant.now();
            this.resolvedBy = "system";
        }

        public void suppress(String suppressedBy, String reason) {
            this.status = AlertStatus.SUPPRESSED;
            this.suppressionReason = reason;
        }
    }

    @lombok.Builder
    @lombok.Data
    public static class AlertContext {
        private final SystemHealthMonitor.SystemHealthReport systemHealthReport;
        private final long apiResponseTime;
        private final boolean apiConnectionFailed;
        private final boolean isCredentialsLocked;
        private final boolean hasSuspiciousActivity;
        private final boolean isMarketHours;
    }

    @lombok.Builder
    @lombok.Data
    public static class AlertStatistics {
        private final long totalAlerts;
        private final long activeAlerts;
        private final long acknowledgedAlerts;
        private final long criticalAlerts;
        private final long totalRules;
        private final boolean isEnabled;
    }
}