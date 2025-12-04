package com.tradingbot.tinkoff.service;

import com.tradingbot.tinkoff.ai.*;
import com.tradingbot.tinkoff.strategy.MultiStrategyManager;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.format.DateTimeFormatter;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.Map;

/**
 * Manages AI trading engine lifecycle, AI configuration management,
 * AI decision processing, and AI performance monitoring.
 */
@Slf4j
public class AIServiceManager {

    private static final Logger logger = LoggerFactory.getLogger(AIServiceManager.class);

    private final ApiServiceManager apiServiceManager;
    private final TradingOrchestrator tradingOrchestrator;
    private final MonitoringDashboardService monitoringService;
    private final AIUICallback uiCallback;

    // AI Trading System components
    private AITradingEngine aiTradingEngine;
    private AITradingConfig aiTradingConfig;
    private PerformanceMonitor aiPerformanceMonitor;
    private RiskProtector aiRiskProtector;
    private volatile boolean aiMasterModeEnabled = false;

    // AI state management
    private final Map<String, InstrumentAIState> aiInstrumentStates = new ConcurrentHashMap<>();
    private final Map<String, AITradingPerformance> aiPerformanceByInstrument = new ConcurrentHashMap<>();
    private final CopyOnWriteArrayList<TradingDecision> aiDecisions = new CopyOnWriteArrayList<>();
    private final CopyOnWriteArrayList<String> aiActivityLogs = new CopyOnWriteArrayList<>();

    public AIServiceManager(ApiServiceManager apiServiceManager, TradingOrchestrator tradingOrchestrator,
                          MonitoringDashboardService monitoringService, AIUICallback uiCallback) {
        this.apiServiceManager = apiServiceManager;
        this.tradingOrchestrator = tradingOrchestrator;
        this.monitoringService = monitoringService;
        this.uiCallback = uiCallback;
    }

    /**
     * Initialize AI trading system
     */
    public void initialize() {
        try {
            // Initialize AI configuration with balanced preset
            aiTradingConfig = AITradingConfig.balanced();

            // Initialize AI components
            aiPerformanceMonitor = new PerformanceMonitor(aiTradingConfig, monitoringService.getMetricsCollector());
            aiRiskProtector = new RiskProtector(aiTradingConfig, monitoringService.getMetricsCollector());

            // AI trading engine will be initialized after API connection
            uiCallback.log("✅ Система AI-трейдинга инициализирована");
            logger.info("AI trading system initialized successfully");

            // Update AI UI
            uiCallback.initializeAIUI();

        } catch (Exception e) {
            logger.error("Ошибка инициализации AI-трейдинга", e);
            uiCallback.log("❌ Ошибка инициализации AI-трейдинга: " + e.getMessage());
            throw new RuntimeException("Не удалось инициализировать AI-трейдинг", e);
        }
    }

    /**
     * Initialize AI trading engine after API connection
     */
    public void initializeAITradingEngine() {
        try {
            // Create AI trading engine with API connector
            aiTradingEngine = new AITradingEngine(
                apiServiceManager.getApiConnector(),
                tradingOrchestrator.getStrategyManager(),
                aiTradingConfig,
                monitoringService.getMetricsCollector()
            );

            // Set up AI decision callback
            aiTradingEngine.setDecisionCallback(this::handleAIDecision);

            // Set AI engine in trading orchestrator
            tradingOrchestrator.setAiTradingEngine(aiTradingEngine);

            uiCallback.logAIStatus("AI-движок инициализирован и готов к работе");
            logger.info("✅ AI trading engine initialized successfully");

            // Update AI status
            updateAIStatus();

        } catch (Exception e) {
            logger.error("Error initializing AI trading engine", e);
            uiCallback.logAIStatus("Ошибка инициализации AI-движка: " + e.getMessage());
        }
    }

    /**
     * Toggle AI master mode
     */
    public void toggleAIMasterMode() {
        if (aiMasterModeEnabled) {
            disableAIMasterMode();
        } else {
            enableAIMasterMode();
        }
    }

    /**
     * Enable AI master mode
     */
    private void enableAIMasterMode() {
        if (aiTradingEngine == null) {
            uiCallback.showAIDialog("AI недоступен", "AI-движок не инициализирован. Проверьте подключение к API.");
            return;
        }

        try {
            aiMasterModeEnabled = true;
            aiTradingEngine.startAutonomousTrading();

            uiCallback.updateAIMasterControls(true);
            uiCallback.logAIStatus("AI мастер-режим включен - автономная торговля запущена");
            uiCallback.log("🤖 AI мастер-режим активирован. AI начинает автономную торговлю.");

        } catch (Exception e) {
            aiMasterModeEnabled = false;
            logger.error("Error enabling AI master mode", e);
            uiCallback.logAIStatus("Ошибка включения AI: " + e.getMessage());
        }
    }

    /**
     * Disable AI master mode
     */
    private void disableAIMasterMode() {
        if (aiTradingEngine != null) {
            try {
                aiTradingEngine.stopAutonomousTrading();
            } catch (Exception e) {
                logger.error("Error stopping AI trading engine", e);
            }
        }

        aiMasterModeEnabled = false;
        uiCallback.updateAIMasterControls(false);
        uiCallback.logAIStatus("AI мастер-режим отключен");
        uiCallback.log("🛑 AI мастер-режим деактивирован.");
    }

    /**
     * Handle AI decision
     */
    private void handleAIDecision(TradingDecision decision) {
        // Route to trading orchestrator
        tradingOrchestrator.handleAIDecision(decision);

        // Update UI
        uiCallback.addAIDecision(decision);

        // Add to decisions table (keep only last 50 decisions)
        aiDecisions.add(0, decision);
        if (aiDecisions.size() > 50) {
            aiDecisions.remove(aiDecisions.size() - 1);
        }

        // Update confidence display
        uiCallback.updateAIConfidence(decision.getConfidence());

        // Log decision
        String decisionLog = String.format("%s - %s: %s (%.1f%%) - %s",
            decision.getTimestamp().format(DateTimeFormatter.ofPattern("HH:mm:ss")),
            decision.getInstrument().name(),
            decision.getAction().name(),
            decision.getConfidence() * 100,
            decision.getReason()
        );
        logAIStatus(decisionLog);

        // Update risk status based on decision
        updateAIRiskStatus(decision);
    }

    /**
     * Show AI configuration dialog
     */
    public void showAIConfig() {
        if (aiTradingConfig == null) {
            uiCallback.showAIDialog("Конфигурация AI", "Конфигурация AI не инициализирована");
            return;
        }

        String configText = String.format(
            "Текущие настройки AI:\n\n" +
            "• Минимальная уверенность: " + String.format("%.1f%%", aiTradingConfig.getMinDecisionConfidence() * 100) + "\n" +
            "• Макс. позиций на инструмент: " + aiTradingConfig.getMaxPositionsPerInstrument() + "\n" +
            "• Макс. дневная потеря: " + aiTradingConfig.getMaxDailyLossPercent() + "%\n" +
            "• Макс. просадка: " + aiTradingConfig.getRiskManagement().getMaxDrawdownPercent() + "%\n" +
            "• Режим: " + aiTradingConfig.getTradingMode() + "\n\n" +
            "Изменение настроек будет доступно в следующей версии.");

        uiCallback.showAIDialog("Конфигурация AI", configText);
    }

    /**
     * Show AI performance dialog
     */
    public void showAIPerformance() {
        try {
            if (aiPerformanceMonitor == null) {
                uiCallback.showAIDialog("Производительность AI", "Монитор производительности AI не инициализирован.");
                return;
            }

            var summary = aiPerformanceMonitor.getPerformanceSummary();
            String performanceText = String.format(
                "=== ПРОИЗВОДИТЕЛЬНОСТЬ AI ===\n" +
                "Всего инструментов: %d\n" +
                "Под защитой: %d\n" +
                "Время обновления: %s\n\n" +
                "Глобальные метрики:\n" +
                "• Сделок: %d\n" +
                "• Винрейт: %.1f%%\n" +
                "• Профит-фактор: %.2f\n" +
                "• Макс. просадка: %.1f%%\n" +
                "• Коэф. Шарпа: %.2f",
                summary.getTotalInstruments(),
                summary.getUnderperformingInstruments(),
                summary.getLastUpdateTime() != null ? summary.getLastUpdateTime().format(DateTimeFormatter.ofPattern("HH:mm:ss")) : "Н/Д",
                summary.getGlobalMetrics().getTotalTrades(),
                summary.getGlobalMetrics().getWinRate() * 100,
                summary.getGlobalMetrics().getProfitFactor(),
                summary.getGlobalMetrics().getMaxDrawdown() * 100,
                summary.getGlobalMetrics().getSharpeRatio()
            );

            uiCallback.showAIDialog("Производительность AI", performanceText);
        } catch (Exception e) {
            uiCallback.showAIDialog("Ошибка производительности", "Не удалось получить данные о производительности AI: " + e.getMessage());
        }
    }

    /**
     * Show AI risk management dialog
     */
    public void showAIRiskManagement() {
        try {
            if (aiRiskProtector == null) {
                uiCallback.showAIDialog("Риск-менеджмент AI", "Система риск-менеджмента AI не инициализирована.");
                return;
            }

            var summary = aiRiskProtector.getRiskSummary();
            String riskText = String.format(
                "=== РИСК-МЕНЕДЖМЕНТ AI ===\n" +
                "Глобальная защита: %s\n" +
                "Инструментов под защитой: %d/%d\n" +
                "Последняя активация: %s\n" +
                "Последовательных потерь: %d\n\n" +
                "Пороги рисков:\n" +
                "• Мин. винрейт: %.1f%%\n" +
                "• Макс. просадка: %.1f%%\n" +
                "• Макс. потерь: %d\n" +
                "• Макс. дневная потеря: %.1f%%",
                summary.isGlobalProtectionActive() ? "Активна" : "Неактивна",
                summary.getProtectedInstruments(),
                summary.getTotalInstruments(),
                summary.getLastGlobalProtectionActivation() != null ?
                    summary.getLastGlobalProtectionActivation().format(DateTimeFormatter.ofPattern("HH:mm:ss")) : "Нет",
                summary.getConsecutiveGlobalLosses(),
                aiTradingConfig.getRiskManagement().getMinWinRateThreshold() * 100,
                aiTradingConfig.getRiskManagement().getMaxDrawdownPercent(),
                aiTradingConfig.getRiskManagement().getMaxConsecutiveLosses(),
                aiTradingConfig.getRiskManagement().getMaxDailyLossPercent()
            );

            uiCallback.showAIDialog("Риск-менеджмент AI", riskText);
        } catch (Exception e) {
            uiCallback.showAIDialog("Ошибка риск-менеджмента", "Не удалось получить данные о рисках: " + e.getMessage());
        }
    }

    /**
     * Update AI status display
     */
    private void updateAIStatus() {
        uiCallback.updateAIStatus(aiMasterModeEnabled);
        uiCallback.updateActiveStrategiesCount(aiInstrumentStates.size());
    }

    /**
     * Update AI risk status based on decision
     */
    private void updateAIRiskStatus(TradingDecision decision) {
        uiCallback.updateAIRiskStatus(aiRiskProtector != null && aiRiskProtector.isActive());
    }

    /**
     * Log AI status message
     */
    private void logAIStatus(String message) {
        uiCallback.logAIStatus(message);
        logger.info("AI: {}", message);

        // Add to activity logs
        String timeStamp = java.time.LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
        String logMessage = timeStamp + " - " + message;
        aiActivityLogs.add(0, logMessage);

        // Keep only last 100 AI log entries
        if (aiActivityLogs.size() > 100) {
            aiActivityLogs.remove(aiActivityLogs.size() - 1);
        }
    }

    /**
     * Get AI activity logs
     */
    public CopyOnWriteArrayList<String> getAiActivityLogs() {
        return aiActivityLogs;
    }

    /**
     * Get AI decisions
     */
    public CopyOnWriteArrayList<TradingDecision> getAiDecisions() {
        return aiDecisions;
    }

    /**
     * Check if AI master mode is enabled
     */
    public boolean isAiMasterModeEnabled() {
        return aiMasterModeEnabled;
    }

    /**
     * Shutdown AI systems
     */
    public void shutdown() {
        try {
            // Stop AI trading engine
            if (aiMasterModeEnabled) {
                disableAIMasterMode();
            }

            logger.info("✅ AI системы завершены корректно");
        } catch (Exception e) {
            logger.error("Ошибка при завершении работы AI систем", e);
        }
    }

    /**
     * Callback interface for AI UI interactions
     */
    public interface AIUICallback {
        void log(String message);
        void logAIStatus(String message);
        void initializeAIUI();
        void updateAIMasterControls(boolean enabled);
        void addAIDecision(TradingDecision decision);
        void updateAIConfidence(double confidence);
        void updateAIStatus(boolean enabled);
        void updateActiveStrategiesCount(int count);
        void updateAIRiskStatus(boolean highRisk);
        void showAIDialog(String title, String message);
    }
}