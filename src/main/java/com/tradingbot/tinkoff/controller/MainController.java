package com.tradingbot.tinkoff.controller;

import com.tradingbot.tinkoff.api.TinkoffApiConnector;
import com.tradingbot.tinkoff.model.OrderInfo;
import com.tradingbot.tinkoff.model.TradableInstrument;
import com.tradingbot.tinkoff.model.TradingSignal;
import com.tradingbot.tinkoff.service.ApiServiceManager;
import com.tradingbot.tinkoff.service.TradingOrchestrator;
import com.tradingbot.tinkoff.service.SecurityUIService;
import com.tradingbot.tinkoff.service.MonitoringDashboardService;
import com.tradingbot.tinkoff.service.AIServiceManager;
import com.tradingbot.tinkoff.security.EncryptedCredentialManager;
import com.tradingbot.tinkoff.processor.InstrumentProcessor;
import com.tradingbot.tinkoff.tracking.SignalTracker;
import javafx.application.Platform;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.TabPane;
import javafx.scene.control.Tab;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;

import java.util.Arrays;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ru.tinkoff.piapi.contract.v1.CandleInterval;
import ru.tinkoff.piapi.contract.v1.OrderDirection;
import ru.tinkoff.piapi.core.models.Portfolio;
import ru.tinkoff.piapi.core.models.Position;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.time.Instant;
import com.tradingbot.tinkoff.model.TrackedPosition;

public class MainController {
    private static final Logger logger = LoggerFactory.getLogger(MainController.class);

    @FXML private TextField tokenField;
    @FXML private ListView<TradableInstrument> instrumentListView; // <<-- ИЗМЕНЕНО: ChoiceBox -> ListView
    @FXML private ChoiceBox<CandleInterval> intervalChoiceBox;
    @FXML private Button startButton;
    @FXML private Button stopButton;
    @FXML private Button connectButton;
    @FXML private Button depositButton;
    @FXML private TextArea logTextArea;
    @FXML private TableView<TradingSignal> signalsTable;
    @FXML private TableColumn<TradingSignal, String> signalInstrumentColumn; // <<-- ДОБАВЛЕНО
    @FXML private TableColumn<TradingSignal, String> signalTimeColumn;
    @FXML private TableColumn<TradingSignal, String> signalTypeColumn;
    @FXML private TableColumn<TradingSignal, String> signalScoreColumn;
    @FXML private TableColumn<TradingSignal, String> signalPriceColumn;
    @FXML private Label balanceLabel;
    @FXML private TextField depositAmountField;

    @FXML private TableView<OrderInfo> activeOrdersTable;
    @FXML private TableColumn<OrderInfo, String> activeOrderTimeColumn;
    @FXML private TableColumn<OrderInfo, String> activeOrderInstrumentColumn;
    @FXML private TableColumn<OrderInfo, String> activeOrderDirectionColumn;
    @FXML private TableColumn<OrderInfo, String> activeOrderQuantityColumn;
    @FXML private TableColumn<OrderInfo, String> activeOrderPriceColumn;
    @FXML private TableColumn<OrderInfo, String> activeOrderStatusColumn;

    @FXML private TableView<OrderInfo> historyOrdersTable;
    @FXML private TableColumn<OrderInfo, String> historyOrderTimeColumn;
    @FXML private TableColumn<OrderInfo, String> historyOrderInstrumentColumn;
    @FXML private TableColumn<OrderInfo, String> historyOrderDirectionColumn;
    @FXML private TableColumn<OrderInfo, String> historyOrderQuantityColumn;
    @FXML private TableColumn<OrderInfo, String> historyOrderPriceColumn;
    @FXML private TableColumn<OrderInfo, String> historyOrderStatusColumn;

    @FXML private TableView<TrackedPosition> positionsTable;
    @FXML private TableColumn<TrackedPosition, String> positionInstrumentColumn;
    @FXML private TableColumn<TrackedPosition, String> positionTypeColumn;
    @FXML private TableColumn<TrackedPosition, Long> positionQuantityColumn;
    @FXML private TableColumn<TrackedPosition, BigDecimal> positionEntryPriceColumn;
    @FXML private TableColumn<TrackedPosition, BigDecimal> positionCurrentPriceColumn;
    @FXML private TableColumn<TrackedPosition, BigDecimal> positionPnlPercentColumn;
    @FXML private TableColumn<TrackedPosition, BigDecimal> positionStopLossColumn;
    @FXML private TableColumn<TrackedPosition, BigDecimal> positionTakeProfitColumn;
    @FXML private TableColumn<TrackedPosition, Void> positionActionColumn;

    @FXML private TabPane instrumentTabPane; // <<-- ДОБАВЛЕНО
    @FXML private ListView<TradableInstrument> favoriteInstrumentListView; // <<-- ДОБАВЛЕНО
    @FXML private Button addToFavoritesButton; // <<-- ДОБАВЛЕНО

    @FXML private ListView<String> strategyListView; // ИЗМЕНЕНО: CheckListView -> ListView

    // Security and monitoring UI elements
    @FXML private Label securityStatusLabel;
    @FXML private Button manageSecurityButton;
    @FXML private Label systemHealthLabel;
    @FXML private Label apiStatusLabel;
    @FXML private Button showMetricsButton;
    @FXML private Button refreshStatusButton;

    // AI Trading System UI elements
    @FXML private Label aiStatusIndicator;
    @FXML private Button aiToggleMasterButton;
    @FXML private Button aiConfigButton;
    @FXML private Button aiPerformanceButton;
    @FXML private Button aiRiskManagementButton;
    @FXML private Label aiDecisionConfidenceLabel;
    @FXML private Label aiActiveStrategiesLabel;
    @FXML private Label aiRiskStatusLabel;
    @FXML private ProgressBar aiConfidenceProgressBar;
    @FXML private TableView<TradingDecision> aiDecisionsTable;
    @FXML private TableColumn<TradingDecision, String> aiDecisionInstrumentColumn;
    @FXML private TableColumn<TradingDecision, String> aiDecisionActionColumn;
    @FXML private TableColumn<TradingDecision, String> aiDecisionConfidenceColumn;
    @FXML private TableColumn<TradingDecision, String> aiDecisionReasonColumn;
    @FXML private TableColumn<TradingDecision, String> aiDecisionTimeColumn;
    @FXML private ListView<String> aiActivityLog;
    @FXML private TabPane aiTabPane;
    @FXML private Tab aiOverviewTab;
    @FXML private Tab aiDecisionsTab;
    @FXML private Tab aiPerformanceTab;
    @FXML private Tab aiRiskTab;

    private final ObservableList<TrackedPosition> openPositions = FXCollections.observableArrayList();
    private final ObservableList<TradableInstrument> favoriteInstruments = FXCollections.observableArrayList(); // <<-- ДОБАВЛЕНО

    private ScheduledExecutorService positionUpdateScheduler;

    // Service managers - new modular architecture
    private ApiServiceManager apiServiceManager;
    private TradingOrchestrator tradingOrchestrator;
    private SecurityUIService securityUIService;
    private MonitoringDashboardService monitoringDashboardService;
    private AIServiceManager aiServiceManager;

    // Legacy components (accessed through services)
    private final ObservableList<TradingSignal> tradingSignals = FXCollections.observableArrayList();

    // Background executor for async operations
    private final ExecutorService backgroundExecutor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "Bot-Worker");
        t.setDaemon(true);
        return t;
    });

    private final ObservableList<OrderInfo> activeOrders = FXCollections.observableArrayList();
    private final ObservableList<OrderInfo> historyOrders = FXCollections.observableArrayList();

    private final ExecutorService backgroundExecutor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "Bot-Worker");
        t.setDaemon(true);
        return t;
    });

    private ScheduledExecutorService orderUpdateScheduler; // <<-- ДОБАВЛЕНО
    private ScheduledFuture<?> orderUpdateFuture; // <<-- ДОБАВЛЕНО

    @FXML
    public void initialize() {
        logger.info("🔧 Инициализация UI...");

        try {
            initializeServices();
            initializeUI();
            initializeTables();
            initializeAITables();
            logger.info("✅ UI, AI и системы мониторинга инициализированы.");
        } catch (Exception e) {
            handleInitializationError("Ошибка инициализации приложения", e);
        }
    }

    private void initializeServices() {
        // Initialize credential manager first
        EncryptedCredentialManager credentialManager = new EncryptedCredentialManager();

        // Initialize services in dependency order
        apiServiceManager = new ApiServiceManager(credentialManager);
        tradingOrchestrator = new TradingOrchestrator(apiServiceManager, backgroundExecutor, this::log);
        monitoringDashboardService = new MonitoringDashboardService(apiServiceManager, new MonitoringDashboardService.MonitoringUICallback() {
            @Override public void log(String message) { MainController.this.log(message); }
            @Override public void updateSystemHealthDisplay(com.tradingbot.tinkoff.monitoring.SystemHealthMonitor.SystemHealthReport report) {
                updateSystemHealthStatusFromReport(report);
            }
            @Override public void updateSystemHealthDisplayWithError(String error) {
                systemHealthLabel.setText("❌ Система: Ошибка мониторинга");
                systemHealthLabel.setStyle("-fx-text-fill: #c62828; -fx-font-weight: bold;");
            }
            @Override public void updateApiStatusDisplay(boolean connected) { updateApiStatus(connected); }
            @Override public void showMetricsDialog(String title, String message) { showAlert(title, message, Alert.AlertType.INFORMATION); }
        });

        securityUIService = new SecurityUIService(apiServiceManager, credentialManager, new SecurityUIService.SecurityUICallback() {
            @Override public SecurityUIService.MasterPasswordResult showMasterPasswordDialog() { return MainController.this.showMasterPasswordDialog(); }
            @Override public void showSecurityDialog(String title, String message) { MainController.this.showSecurityDialog(title, message); }
            @Override public void log(String message) { MainController.this.log(message); }
            @Override public void updateSecurityStatus() { MainController.this.updateSecurityStatus(); }
        });

        aiServiceManager = new AIServiceManager(apiServiceManager, tradingOrchestrator, monitoringDashboardService, new AIServiceManager.AIUICallback() {
            @Override public void log(String message) { MainController.this.log(message); }
            @Override public void logAIStatus(String message) { MainController.this.logAIStatus(message); }
            @Override public void initializeAIUI() { MainController.this.initializeAIUI(); }
            @Override public void updateAIMasterControls(boolean enabled) { MainController.this.updateAIMasterControls(enabled); }
            @Override public void addAIDecision(com.tradingbot.tinkoff.ai.TradingDecision decision) { MainController.this.addAIDecision(decision); }
            @Override public void updateAIConfidence(double confidence) { MainController.this.updateAIConfidence(confidence); }
            @Override public void updateAIStatus(boolean enabled) { MainController.this.updateAIStatus(enabled); }
            @Override public void updateActiveStrategiesCount(int count) { MainController.this.updateActiveStrategiesCount(count); }
            @Override public void updateAIRiskStatus(boolean highRisk) { MainController.this.updateAIRiskStatus(highRisk); }
            @Override public void showAIDialog(String title, String message) { MainController.this.showAIDialog(title, message); }
        });

        // Initialize services
        monitoringDashboardService.initialize();
        aiServiceManager.initialize();

        logger.info("✅ Все сервисы инициализированы");
    }

    private void updateSystemHealthStatusFromReport(com.tradingbot.tinkoff.monitoring.SystemHealthMonitor.SystemHealthReport report) {
        Platform.runLater(() -> {
            switch (report.getOverallStatus()) {
                case HEALTHY:
                    systemHealthLabel.setText("✅ Система: Здорова");
                    systemHealthLabel.setStyle("-fx-text-fill: #2e7d32; -fx-font-weight: bold;");
                    break;
                case WARNING:
                    systemHealthLabel.setText("⚠️ Система: Предупреждения");
                    systemHealthLabel.setStyle("-fx-text-fill: #f57c00; -fx-font-weight: bold;");
                    break;
                case CRITICAL:
                    systemHealthLabel.setText("🚨 Система: Критические проблемы");
                    systemHealthLabel.setStyle("-fx-text-fill: #c62828; -fx-font-weight: bold;");
                    break;
                default:
                    systemHealthLabel.setText("❓ Система: Статус неизвестен");
                    systemHealthLabel.setStyle("-fx-text-fill: #757575; -fx-font-weight: normal;");
            }
        });
    }

    private void initializeSecurityAndMonitoring() {
        try {
            // Initialize security components
            credentialManager = new EncryptedCredentialManager();

            // Initialize monitoring components
            systemHealthMonitor = new SystemHealthMonitor();
            systemHealthMonitor.start();

            alertManager = new AlertManager();
            metricsCollector = new MetricsCollector();

            logger.info("✅ Системы безопасности и мониторинга инициализированы");
        } catch (Exception e) {
            logger.error("Ошибка инициализации систем безопасности и мониторинга", e);
            throw new RuntimeException("Не удалось инициализировать системы безопасности и мониторинга", e);
        }
    }

    private void initializeAITradingSystem() {
        try {
            // Initialize AI configuration with balanced preset
            aiTradingConfig = AITradingConfig.balanced();

            // Initialize AI components
            aiPerformanceMonitor = new PerformanceMonitor(aiTradingConfig, metricsCollector);
            aiRiskProtector = new RiskProtector(aiTradingConfig, metricsCollector);

            // AI trading engine will be initialized after API connection
            logger.info("✅ Система AI-трейдинга инициализирована");
        } catch (Exception e) {
            logger.error("Ошибка инициализации AI-трейдинга", e);
            throw new RuntimeException("Не удалось инициализировать AI-трейдинг", e);
        }
    }

    private void initializeUI() {
        connectButton.setDisable(false);
        startButton.setDisable(true);
        stopButton.setDisable(true);
        depositButton.setDisable(true);

        intervalChoiceBox.setItems(FXCollections.observableArrayList(
                CandleInterval.CANDLE_INTERVAL_1_MIN,
                CandleInterval.CANDLE_INTERVAL_5_MIN
        ));
        intervalChoiceBox.setValue(CandleInterval.CANDLE_INTERVAL_1_MIN);

        // Разрешаем множественный выбор в ListView
        instrumentListView.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);

        // Настройка избранных инструментов
        favoriteInstrumentListView.setItems(favoriteInstruments);
        favoriteInstrumentListView.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);

        // Инициализация стратегий
        this.multiStrategyManager = new MultiStrategyManager(new BaseBarSeriesBuilder().withName("temp").build());
        strategyListView.setItems(FXCollections.observableArrayList(multiStrategyManager.getStrategyNames()));
        strategyListView.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);

        // Инициализация AI UI компонентов
        initializeAIUI();

        // Инициализация статуса безопасности
        updateSecurityStatus();

        // Инициализация статуса системы
        updateSystemHealthStatus();
    }

    private void initializeAIUI() {
        // Initialize AI status and controls
        aiStatusIndicator.setText("🤖 AI: Неактивен");
        aiStatusIndicator.setStyle("-fx-text-fill: #757575; -fx-font-weight: bold;");

        aiToggleMasterButton.setText("Включить AI");
        aiToggleMasterButton.setStyle("-fx-background-color: #2196f3; -fx-text-fill: white;");

        aiDecisionConfidenceLabel.setText("Уверенность: Н/Д");
        aiActiveStrategiesLabel.setText("Активные стратегии: 0");
        aiRiskStatusLabel.setText("Риск: Низкий");

        // Set up AI decision table
        aiDecisionsTable.setItems(aiDecisions);
        aiActivityLog.setItems(aiActivityLogs);

        // Initialize confidence progress bar
        aiConfidenceProgressBar.setProgress(0.0);
        aiConfidenceProgressBar.setStyle("-fx-accent: #4caf50;");

        logAIStatus("AI-система инициализирована и готова к запуску");
    }

    private void initializeTables() {
        setupTableColumns();
        setupOrderTables();
        setupPositionsTable();

        orderUpdateScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "Order-Updater");
            t.setDaemon(true);
            return t;
        });
    }

    private void initializeAITables() {
        setupAITableColumns();
    }

    private void setupAITableColumns() {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("HH:mm:ss");

        aiDecisionInstrumentColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getInstrument().name()));
        aiDecisionActionColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getAction().name()));
        aiDecisionConfidenceColumn.setCellValueFactory(cell -> new SimpleStringProperty(String.format("%.1f%%", cell.getValue().getConfidence() * 100)));
        aiDecisionReasonColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getReason()));
        aiDecisionTimeColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getTimestamp().format(formatter)));

        // Style decision confidence column
        aiDecisionConfidenceColumn.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(item);
                    // Extract numeric value from percentage string
                    String numericValue = item.replace("%", "");
                    try {
                        double confidence = Double.parseDouble(numericValue);
                        if (confidence >= 80) {
                            setStyle("-fx-text-fill: #2e7d32; -fx-font-weight: bold;");
                        } else if (confidence >= 60) {
                            setStyle("-fx-text-fill: #f57c00; -fx-font-weight: normal;");
                        } else {
                            setStyle("-fx-text-fill: #c62828; -fx-font-weight: normal;");
                        }
                    } catch (NumberFormatException e) {
                        setStyle("");
                    }
                }
            }
        });
    }

    private void setupPositionsTable() {
        positionsTable.setItems(openPositions);

        positionInstrumentColumn.setCellValueFactory(cellData -> new SimpleStringProperty(cellData.getValue().getTicker()));
        positionTypeColumn.setCellValueFactory(cellData -> new SimpleStringProperty(cellData.getValue().instrumentType()));
        positionQuantityColumn.setCellValueFactory(cellData -> new SimpleObjectProperty<>(cellData.getValue().quantity()));
        positionQuantityColumn.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(Long item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(String.valueOf(item));
                    if (item > 0) {
                        setStyle("-fx-text-fill: #2e7d32; -fx-font-weight: bold;"); // Зеленый для лонг
                    } else if (item < 0) {
                        setStyle("-fx-text-fill: #c62828; -fx-font-weight: bold;"); // Красный для шорт
                    } else {
                        setStyle("");
                    }
                }
            }
        });

        positionEntryPriceColumn.setCellValueFactory(cellData -> new SimpleObjectProperty<>(cellData.getValue().averagePrice()));
        positionCurrentPriceColumn.setCellValueFactory(cellData -> new SimpleObjectProperty<>(cellData.getValue().currentPrice()));
        positionStopLossColumn.setCellValueFactory(cellData -> new SimpleObjectProperty<>(cellData.getValue().getStopLossPrice()));
        positionTakeProfitColumn.setCellValueFactory(cellData -> new SimpleObjectProperty<>(cellData.getValue().getTakeProfitPrice()));

        // Кастомная ячейка для P/L в процентах с цветовым кодированием
        positionPnlPercentColumn.setCellValueFactory(cellData -> new SimpleObjectProperty<>(cellData.getValue().getProfitLossPercent()));
        positionPnlPercentColumn.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(BigDecimal item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(String.format("%.2f%%", item));
                    if (item.compareTo(BigDecimal.ZERO) > 0) {
                        setStyle("-fx-text-fill: #2e7d32; -fx-font-weight: bold;"); // Зеленый
                    } else if (item.compareTo(BigDecimal.ZERO) < 0) {
                        setStyle("-fx-text-fill: #c62828; -fx-font-weight: bold;"); // Красный
                    } else {
                        setStyle("");
                    }
                }
            }
        });

        // Кастомная ячейка для кнопки "Закрыть"
        positionActionColumn.setCellFactory(param -> new TableCell<>() {
            private final Button closeButton = new Button("Закрыть");
            {
                closeButton.setOnAction(event -> {
                    TrackedPosition position = getTableView().getItems().get(getIndex());
                    handleClosePosition(position);
                });
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setGraphic(null);
                } else {
                    // Обертываем кнопку в HBox для центрирования
                    HBox box = new HBox(closeButton);
                    box.setAlignment(Pos.CENTER);
                    setGraphic(box);
                }
            }
        });
    }

    private void setupTableColumns() {
        signalsTable.setItems(tradingSignals);
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("HH:mm:ss");

        // <<-- ДОБАВЛЕНО: Отображение тикера инструмента в таблице
        signalInstrumentColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getInstrument().name()));
        signalTimeColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getTimestamp().format(formatter)));
        signalTypeColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getSignalType().name()));
        signalScoreColumn.setCellValueFactory(cell -> new SimpleStringProperty(String.valueOf(cell.getValue().getScore())));
        signalPriceColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getEntryPrice() != null ? cell.getValue().getEntryPrice().toPlainString() : "N/A"));
    }

    private void setupOrderTables() {
        activeOrdersTable.setItems(activeOrders);
        historyOrdersTable.setItems(historyOrders);

        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("HH:mm:ss");

        activeOrderTimeColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getTimestamp().format(formatter)));
        activeOrderInstrumentColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getInstrumentTicker()));
        activeOrderDirectionColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getDirection()));
        activeOrderQuantityColumn.setCellValueFactory(cell -> new SimpleStringProperty(String.valueOf(cell.getValue().getQuantity())));
        activeOrderPriceColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getAveragePrice().toPlainString()));
        activeOrderStatusColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getStatus()));

        historyOrderTimeColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getTimestamp().format(formatter)));
        historyOrderInstrumentColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getInstrumentTicker()));
        historyOrderDirectionColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getDirection()));
        historyOrderQuantityColumn.setCellValueFactory(cell -> new SimpleStringProperty(String.valueOf(cell.getValue().getQuantity())));
        historyOrderPriceColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getAveragePrice().toPlainString()));
        historyOrderStatusColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getStatus()));
    }

    @FXML
    private void handleConnect() {
        String token = tokenField.getText();
        if (token == null || token.trim().isEmpty()) {
            showSecurityDialog("Введите токен API", "Пожалуйста, введите ваш Tinkoff API токен для подключения.");
            return;
        }

        log("🔌 Подключение к API...");
        connectButton.setDisable(true);

        backgroundExecutor.submit(() -> {
            try {
                long startTime = System.currentTimeMillis();

                // Initialize credential manager with token
                initializeCredentialManager(token);

                // Create API connector with secure credential manager
                this.apiConnector = new TinkoffApiConnector(credentialManager, true);
                this.apiMonitor = new ApiUsageMonitor();
                this.signalTracker = new SignalTracker();

                // Record metrics
                apiMonitor.recordConnect();
                long connectionTime = System.currentTimeMillis() - startTime;
                metricsCollector.recordTimer("api_connection_time_ms", connectionTime);

                boolean connected = apiConnector.connect().join();
                if (connected) {
                    long totalTime = System.currentTimeMillis() - startTime;
                    metricsCollector.recordTimer("api_total_connection_time_ms", totalTime);
                    metricsCollector.incrementCounter("api_connections_successful");
                    systemHealthMonitor.recordError("API", "None");

                    // Initialize AI trading engine after successful API connection
                    initializeAITradingEngine();

                    Platform.runLater(() -> {
                        log("✅ API успешно подключено!");
                        tokenField.setDisable(true);
                        startButton.setDisable(false);
                        depositButton.setDisable(false);
                        startOrderUpdates();
                        startPositionUpdates();
                        updateApiStatus(true);
                        updateSecurityStatus();
                        updateAIStatus();
                    });

                    loadInstruments();
                    fetchPortfolio();
                } else {
                    metricsCollector.incrementCounter("api_connections_failed");
                    handleConnectionFailure();
                }
            } catch (Exception e) {
                metricsCollector.incrementCounter("api_connections_failed");
                systemHealthMonitor.recordError("API", e.getMessage());
                handleConnectionError(e);
                Platform.runLater(() -> {
                    connectButton.setDisable(false);
                    updateApiStatus(false);
                });
            }
        });
    }

    private void initializeCredentialManager(String token) throws Exception {
        // Show master password dialog before API connection
        MasterPasswordResult result = showMasterPasswordDialog();

        if (result == null) {
            throw new SecurityException("Мастер-пароль не введен");
        }

        try {
            boolean success = false;

            if (result.isUnlock()) {
                // Try to unlock with existing password
                success = attemptUnlock(result.getPassword());
                if (!success) {
                    throw new SecurityException("Неверный мастер-пароль");
                }
            } else {
                // Create new master password
                success = createNewMasterPassword(result.getPassword());
                if (!success) {
                    throw new SecurityException("Не удалось создать новый мастер-пароль");
                }
            }

            // Store the token securely
            credentialManager.storeCredential("tinkoff.api.token", token);

            log("🔒 Токен API сохранен безопасно");
        } catch (Exception e) {
            throw new SecurityException("Не удалось инициализировать менеджер учетных данных", e);
        } finally {
            // Clear the password from memory
            Arrays.fill(result.getPassword(), '\0');
        }
    }

    private void loadInstruments() {
        backgroundExecutor.submit(() -> {
            try {
                Platform.runLater(() -> log("⏳ Загрузка списка доступных инструментов..."));
                List<TradableInstrument> instruments = apiConnector.getActiveInstruments();
                Platform.runLater(() -> updateInstrumentList(instruments));
            } catch (Exception e) {
                handleCriticalError("Не удалось загрузить список инструментов", e);
            }
        });
    }

    private void updateInstrumentList(List<TradableInstrument> instruments) {
        if (instruments.isEmpty()) {
            log("⚠️ Не найдено ни одного доступного для торговли инструмента.");
            startButton.setDisable(true);
            return;
        }
        instrumentListView.setItems(FXCollections.observableArrayList(instruments));
        log("✅ Список инструментов обновлен. Выберите один или несколько и нажмите 'Запуск'.");
    }

    @FXML
    private void handleAddToFavorites() {
        List<TradableInstrument> selectedForFavorites = instrumentListView.getSelectionModel().getSelectedItems();
        if (selectedForFavorites.isEmpty()) {
            log("❌ Выберите инструменты в списке 'Инструменты', чтобы добавить их в избранное.");
            return;
        }

        int addedCount = 0;
        for (TradableInstrument instrument : selectedForFavorites) {
            if (!favoriteInstruments.contains(instrument)) {
                favoriteInstruments.add(instrument);
                addedCount++;
            }
        }
        if (addedCount > 0) {
            log(String.format("⭐️ Добавлено %d инструмент(ов) в избранное.", addedCount));
        } else {
            log("ℹ️ Выбранные инструменты уже находятся в избранном.");
        }
    }

    @FXML
    private void handleStart() {
        List<TradableInstrument> selectedInstruments;
        Tab selectedTab = instrumentTabPane.getSelectionModel().getSelectedItem();

        if ("Инструменты".equals(selectedTab.getText())) {
            selectedInstruments = instrumentListView.getSelectionModel().getSelectedItems();
        } else if ("Избранное".equals(selectedTab.getText())) {
            selectedInstruments = favoriteInstrumentListView.getSelectionModel().getSelectedItems();
        } else {
            log("❌ Не удалось определить активный список инструментов.");
            return;
        }

        if (selectedInstruments.isEmpty()) {
            log("❌ Выберите хотя бы один инструмент из активного списка.");
            return;
        }

        log(String.format("🚀 Запуск торговых стратегий для %d инструментов...", selectedInstruments.size()));
        setTradingState(true);

        CandleInterval interval = intervalChoiceBox.getValue();
        Duration barDuration = getDurationFromInterval();

        List<String> selectedStrategies = strategyListView.getSelectionModel().getSelectedItems();
        if (selectedStrategies.isEmpty()) {
            log("❌ Выберите хотя бы одну стратегию для запуска.");
            setTradingState(false);
            return;
        }

        for (TradableInstrument instrument : selectedInstruments) {
            // Создаем и запускаем процессор для каждого выбранного инструмента
            InstrumentProcessor processor = createInstrumentProcessor(instrument, selectedStrategies);
            activeProcessors.put(instrument.identifier(), processor);
            processor.start(interval, barDuration);
        }
    }

    /**
     * Create InstrumentProcessor with AI integration if enabled
     */
    private InstrumentProcessor createInstrumentProcessor(TradableInstrument instrument, List<String> selectedStrategies) {
        if (aiMasterModeEnabled && aiTradingEngine != null) {
            // Create processor with AI integration
            InstrumentProcessor processor = new InstrumentProcessor(
                    instrument,
                    apiConnector,
                    signalTracker,
                    backgroundExecutor,
                    this::log,
                    tradingSignals,
                    selectedStrategies,
                    aiTradingEngine,
                    aiInstrumentStates,
                    aiPerformanceByInstrument,
                    true // AI integration enabled
            );

            log(String.format("🤖 Создан процессор с AI-интеграцией для %s", instrument.name()));
            return processor;
        } else {
            // Create standard processor without AI
            InstrumentProcessor processor = new InstrumentProcessor(
                    instrument,
                    apiConnector,
                    signalTracker,
                    backgroundExecutor,
                    this::log,
                    tradingSignals,
                    selectedStrategies
            );

            log(String.format("📈 Создан стандартный процессор для %s", instrument.name()));
            return processor;
        }
    }

    @FXML
    private void handleStop() {
        log("🛑 Остановка всех торговых стратегий...");
        activeProcessors.values().forEach(InstrumentProcessor::stop);
        activeProcessors.clear();
        stopOrderUpdates(); // <<-- ДОБАВЛЕНО
        stopPositionUpdates();
        setTradingState(false);
        log("✅ Все стратегии остановлены.");
    }

    private void startPositionUpdates() {
        positionUpdateScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "Position-Updater");
            t.setDaemon(true);
            return t;
        });
        positionUpdateScheduler.scheduleAtFixedRate(this::updatePositions, 0, 15, TimeUnit.SECONDS);
        log("✅ Запущено автоматическое обновление позиций.");
    }

    private void stopPositionUpdates() {
        if (positionUpdateScheduler != null) {
            positionUpdateScheduler.shutdownNow();
        }
    }

    private void updatePositions() {
        if (apiConnector == null || !apiConnector.isConnected()) return;

        backgroundExecutor.submit(() -> {
            try {
                // Получаем портфель из API
                Portfolio portfolio = apiConnector.getPortfolio().join();

                List<TrackedPosition> positions = portfolio.getPositions().stream()
                        .map(this::convertApiPositionToTrackedPosition)
                        .filter(java.util.Objects::nonNull) // Отфильтровываем пустые результаты
                        .collect(Collectors.toList());

                Platform.runLater(() -> {
                    openPositions.setAll(positions);
                    log(String.format("🔄 Позиции обновлены. Открыто: %d", openPositions.size()));
                });
            } catch (Exception e) {
                handleCriticalError("Ошибка при обновлении позиций", e);
            }
        });
    }

    private TrackedPosition convertApiPositionToTrackedPosition(Position apiPosition) {
        try {
            logger.debug("🔍 Конвертация API Position для FIGI: {}", apiPosition.getFigi());
            // Получаем тикер из информации об инструменте
            var instrument = apiConnector.getInstrumentByFigiSync(apiPosition.getFigi());

            String figi = apiPosition.getFigi();
            String ticker = instrument.getName(); // Используем полное имя инструмента
            String instrumentType = convertInstrumentType(apiPosition.getInstrumentType()); // Преобразуем тип инструмента
            long quantity = apiPosition.getQuantityLots().longValue();
            BigDecimal averagePrice = TinkoffApiConnector.moneyToBigDecimal(apiPosition.getAveragePositionPrice());
            BigDecimal currentPrice = TinkoffApiConnector.moneyToBigDecimal(apiPosition.getCurrentPrice());
            String currency = apiPosition.getAveragePositionPrice().getCurrency().toUpperCase();

            // Получаем Stop Loss и Take Profit из SignalTracker
            SignalTracker.TrackedSignal trackedSignal = signalTracker.getTrackedSignal(figi);
            BigDecimal stopLoss = (trackedSignal != null) ? trackedSignal.getStopLossPrice() : BigDecimal.ZERO;
            BigDecimal takeProfit = (trackedSignal != null) ? trackedSignal.getTakeProfitPrice() : BigDecimal.ZERO;

            logger.debug("  FIGI: {}, Ticker: {}, Type: {}, Quantity: {}, AvgPrice: {}, CurrPrice: {}, Currency: {}, SL: {}, TP: {}",
                    figi, ticker, instrumentType, quantity, averagePrice, currentPrice, currency, stopLoss, takeProfit);

            return new TrackedPosition(
                    apiPosition,
                    stopLoss,
                    takeProfit,
                    ticker, // Передаем тикер
                    instrumentType // Передаем тип инструмента
            );
        } catch (Exception e) {
            logger.error("Не удалось получить информацию для FIGI: {}", apiPosition.getFigi(), e);
            return null; // Возвращаем null, если не удалось обработать позицию
        }
    }

    private void handleClosePosition(TrackedPosition position) {
        log(String.format("⏳ Закрытие позиции по %s...", position.getTicker()));

        backgroundExecutor.submit(() -> {
            try {
                // Определяем направление ордера для закрытия
                OrderDirection directionToClose = position.quantity() > 0 ? OrderDirection.ORDER_DIRECTION_SELL : OrderDirection.ORDER_DIRECTION_BUY;
                long quantityToClose = Math.abs(position.quantity());

                apiConnector.closeMarketPosition(position.getFigi(), quantityToClose, directionToClose);

                Platform.runLater(() -> {
                    log(String.format("✅ Ордер на закрытие позиции %s (%d лотов) отправлен.", position.getTicker(), quantityToClose));
                    fetchPortfolio(); // <<-- ДОБАВЛЕНО: Обновляем баланс после закрытия позиции
                    // Немедленно запускаем обновление, чтобы увидеть результат
                    updatePositions();
                });
            } catch (Exception e) {
                handleCriticalError("Ошибка закрытия позиции " + position.getTicker(), e);
            }
        });
    }

    private void startOrderUpdates() { // <<-- ДОБАВЛЕНО
        if (orderUpdateFuture != null && !orderUpdateFuture.isDone()) {
            orderUpdateFuture.cancel(true);
        }
        // Обновляем ордера каждые 5 секунд
        orderUpdateFuture = orderUpdateScheduler.scheduleAtFixedRate(this::updateOrders, 0, 5, TimeUnit.SECONDS);
        log("✅ Запущено автоматическое обновление ордеров.");
    }

    private void stopOrderUpdates() { // <<-- ДОБАВЛЕНО
        if (orderUpdateFuture != null) {
            orderUpdateFuture.cancel(true);
            orderUpdateFuture = null;
            log("🛑 Автоматическое обновление ордеров остановлено.");
        }
    }

    private void updateOrders() { // <<-- ДОБАВЛЕНО
        logger.info("🔄 Запущено обновление ордеров."); // <<-- ДОБАВЛЕНО
        if (apiConnector == null || !apiConnector.isConnected()) {
            log("❌ API не подключено для обновления ордеров.");
            return;
        }
        backgroundExecutor.submit(() -> {
            try {
                logger.info("🔄 Запрос активных ордеров через API."); // <<-- ДОБАВЛЕНО
                List<OrderInfo> currentActiveOrders = apiConnector.getActiveOrders();
                logger.info("✅ Получено {} активных ордеров от API.", currentActiveOrders.size()); // <<-- ДОБАВЛЕНО

                Platform.runLater(() -> {
                    // Перемещаем исполненные/отмененные ордера из активных в историю
                    // Создаем временный список для удаления
                    List<OrderInfo> toRemove = activeOrders.stream()
                            .filter(existingOrder -> currentActiveOrders.stream()
                                    .noneMatch(newOrder -> newOrder.getOrderId().equals(existingOrder.getOrderId())))
                            .collect(Collectors.toList());

                    for (OrderInfo removedOrder : toRemove) {
                        log("ℹ️ Ордер " + removedOrder.getOrderId() + " был " + removedOrder.getStatus() + ", перемещен в историю.");
                        activeOrders.remove(removedOrder);
                        if (!historyOrders.contains(removedOrder)) { // Избегаем дубликатов при сохранении
                            historyOrders.add(removedOrder);
                        }
                    }

                    // Обновляем список активных ордеров
                    activeOrders.setAll(currentActiveOrders);
                    log(String.format("📈 Обновлено активных ордеров: %d. Исторических: %d", activeOrders.size(), historyOrders.size()));
                });

                // Получаем исторические ордера за последний день (можно настроить период)
                // Для простоты, пока будем получать операции за последний день
                Instant now = Instant.now();
                logger.info("🔄 Запрос исторических ордеров через API."); // <<-- ДОБАВЛЕНО
                List<OrderInfo> newHistoricalOperations = apiConnector.getHistoricalOrders(now.minus(1, TimeUnit.DAYS.toChronoUnit()), now);
                logger.info("✅ Получено {} исторических ордеров от API.", newHistoricalOperations.size()); // <<-- ДОБАВЛЕНО
                Platform.runLater(() -> {
                    for (OrderInfo histOrder : newHistoricalOperations) {
                        if (!historyOrders.contains(histOrder) &&
                            activeOrders.stream().noneMatch(active -> active.getOrderId().equals(histOrder.getOrderId()))) {
                            historyOrders.add(histOrder);
                        }
                    }
                });

            } catch (Exception e) {
                handleCriticalError("Ошибка при обновлении ордеров", e);
            }
        });
    }

    // Остальные методы (handleDeposit, fetchPortfolio, и т.д.) остаются почти без изменений,
    // так как они управляют общими вещами (счет, баланс).

    @FXML
    private void handleDeposit() {
        // Код этого метода не меняется
        String amountText = depositAmountField.getText();
        try {
            BigDecimal amount = new BigDecimal(amountText);
            if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                log("⚠️ Сумма должна быть положительной.");
                return;
            }

            log("⏳ Пополнение счета на " + amount.toPlainString() + " RUB...");
            depositButton.setDisable(true);
            backgroundExecutor.submit(() -> {
                try {
                    apiConnector.payInSandbox(amount);
                    log("✅ Счет успешно пополнен!");
                    fetchPortfolio();
                } catch (Exception e) {
                    handleCriticalError("Ошибка пополнения", e);
                } finally {
                    Platform.runLater(() -> depositButton.setDisable(false));
                }
            });
        } catch (NumberFormatException e) {
            log("❌ Неверный формат суммы.");
        }
    }

    private void fetchPortfolio() {
        if (apiConnector == null) return;
        apiMonitor.recordPortfolio();
        try {
            Portfolio portfolioResponse = apiConnector.getPortfolio().join();
            Platform.runLater(() -> {
                BigDecimal totalValue = calculatePortfolioTotalValue(portfolioResponse);
                balanceLabel.setText(String.format("%,.2f RUB", totalValue));
                log("💰 Баланс обновлен: " + balanceLabel.getText());
            });
        } catch (Exception e) {
            handleCriticalError("Ошибка получения портфеля", e);
        }
    }

    private BigDecimal calculatePortfolioTotalValue(Portfolio portfolio) {
        if (portfolio == null) return BigDecimal.ZERO;
        BigDecimal positionsValue = portfolio.getPositions().stream()
                .map(p -> p.getQuantity().multiply(p.getCurrentPrice().getValue()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return positionsValue.add(portfolio.getTotalAmountCurrencies().getValue());
    }

    private Duration getDurationFromInterval() {
        return Duration.ofMinutes(intervalChoiceBox.getValue().getNumber());
    }

    private void setTradingState(boolean isTrading) {
        Platform.runLater(() -> {
            startButton.setDisable(isTrading);
            stopButton.setDisable(!isTrading);
            depositButton.setDisable(isTrading);
            instrumentListView.setDisable(isTrading);
            intervalChoiceBox.setDisable(isTrading);
        });
    }

    private void handleConnectionFailure() {
        Platform.runLater(() -> {
            log("❌ Не удалось подключиться. Проверьте токен и интернет.");
            connectButton.setDisable(false);
        });
    }

    private void handleCriticalError(String message, Throwable e) {
        logger.error(message, e);
        Platform.runLater(() -> log("💥 Ошибка: " + message + ". См. логи."));
    }

    private String convertInstrumentType(String apiInstrumentType) {
        String result;
        switch (apiInstrumentType) {
            case "SHARE":
                result = "Акция";
                break;
            case "FUTURES":
                result = "Фьючерс";
                break;
            case "CURRENCY":
                result = "Валюта";
                break;
            case "ETF":
                result = "ETF";
                break;
            case "BOND":
                result = "Облигация";
                break;
            default:
                result = apiInstrumentType;
                break;
        }
        return result;
    }

    private void log(String message) {
        Platform.runLater(() -> {
            String timeStamp = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
            logTextArea.appendText(timeStamp + " - " + message + "\n");
        });
        if (!message.startsWith("📈")) { // Чтобы не засорять логи частыми обновлениями свечей
            logger.info(message);
        }
    }

    // AI Trading System Methods

    private void initializeAITradingEngine() {
        try {
            // Create AI trading engine with API connector
            aiTradingEngine = new AITradingEngine(
                apiConnector,
                multiStrategyManager,
                aiTradingConfig,
                metricsCollector
            );

            // Set up AI decision callback
            aiTradingEngine.setDecisionCallback(this::handleAIDecision);

            logAIStatus("AI-движок инициализирован и готов к работе");
            logger.info("✅ AI trading engine initialized successfully");
        } catch (Exception e) {
            logger.error("Error initializing AI trading engine", e);
            logAIStatus("Ошибка инициализации AI-движка: " + e.getMessage());
        }
    }

    @FXML
    private void handleToggleAIMaster() {
        if (aiMasterModeEnabled) {
            disableAIMasterMode();
        } else {
            enableAIMasterMode();
        }
    }

    private void enableAIMasterMode() {
        if (aiTradingEngine == null) {
            showAlert("AI недоступен", "AI-движок не инициализирован. Проверьте подключение к API.", Alert.AlertType.WARNING);
            return;
        }

        try {
            aiMasterModeEnabled = true;
            aiTradingEngine.startAutonomousTrading();

            Platform.runLater(() -> {
                aiToggleMasterButton.setText("Отключить AI");
                aiToggleMasterButton.setStyle("-fx-background-color: #f44336; -fx-text-fill: white;");
                aiStatusIndicator.setText("🤖 AI: Активен");
                aiStatusIndicator.setStyle("-fx-text-fill: #4caf50; -fx-font-weight: bold;");
            });

            logAIStatus("AI мастер-режим включен - автономная торговля запущена");
            log("🤖 AI мастер-режим активирован. AI начинает автономную торговлю.");

        } catch (Exception e) {
            aiMasterModeEnabled = false;
            logger.error("Error enabling AI master mode", e);
            logAIStatus("Ошибка включения AI: " + e.getMessage());
        }
    }

    private void disableAIMasterMode() {
        if (aiTradingEngine != null) {
            try {
                aiTradingEngine.stopAutonomousTrading();
            } catch (Exception e) {
                logger.error("Error stopping AI trading engine", e);
            }
        }

        aiMasterModeEnabled = false;

        Platform.runLater(() -> {
            aiToggleMasterButton.setText("Включить AI");
            aiToggleMasterButton.setStyle("-fx-background-color: #2196f3; -fx-text-fill: white;");
            aiStatusIndicator.setText("🤖 AI: Неактивен");
            aiStatusIndicator.setStyle("-fx-text-fill: #757575; -fx-font-weight: bold;");
        });

        logAIStatus("AI мастер-режим отключен");
        log("🛑 AI мастер-режим деактивирован.");
    }

    @FXML
    private void handleAIConfig() {
        showAIDialog("Конфигурация AI",
            "Текущие настройки AI:\n\n" +
            "• Минимальная уверенность: " + String.format("%.1f%%", aiTradingConfig.getMinDecisionConfidence() * 100) + "\n" +
            "• Макс. позиций на инструмент: " + aiTradingConfig.getMaxPositionsPerInstrument() + "\n" +
            "• Макс. дневная потеря: " + aiTradingConfig.getMaxDailyLossPercent() + "%\n" +
            "• Макс. просадка: " + aiTradingConfig.getRiskManagement().getMaxDrawdownPercent() + "%\n" +
            "• Режим: " + aiTradingConfig.getTradingMode() + "\n\n" +
            "Изменение настроек будет доступно в следующей версии.");
    }

    @FXML
    private void handleAIPerformance() {
        try {
            if (aiPerformanceMonitor == null) {
                showAlert("Производительность AI", "Монитор производительности AI не инициализирован.", Alert.AlertType.WARNING);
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

            showAlert("Производительность AI", performanceText, Alert.AlertType.INFORMATION);
        } catch (Exception e) {
            showAlert("Ошибка производительности", "Не удалось получить данные о производительности AI: " + e.getMessage(), Alert.AlertType.ERROR);
        }
    }

    @FXML
    private void handleAIRiskManagement() {
        try {
            if (aiRiskProtector == null) {
                showAlert("Риск-менеджмент AI", "Система риск-менеджмента AI не инициализирована.", Alert.AlertType.WARNING);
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

            showAlert("Риск-менеджмент AI", riskText, Alert.AlertType.INFORMATION);
        } catch (Exception e) {
            showAlert("Ошибка риск-менеджмента", "Не удалось получить данные о рисках: " + e.getMessage(), Alert.AlertType.ERROR);
        }
    }

    private void handleAIDecision(TradingDecision decision) {
        // Route AI decision to appropriate instrument processor
        String instrumentKey = decision.getInstrument().identifier();
        InstrumentProcessor processor = activeProcessors.get(instrumentKey);

        if (processor != null) {
            processor.processAIDecision(decision);
        }

        Platform.runLater(() -> {
            // Add to decisions table (keep only last 50 decisions)
            aiDecisions.add(0, decision);
            if (aiDecisions.size() > 50) {
                aiDecisions.remove(aiDecisions.size() - 1);
            }

            // Update confidence display
            double confidence = decision.getConfidence();
            aiDecisionConfidenceLabel.setText(String.format("Уверенность: %.1f%%", confidence * 100));
            aiConfidenceProgressBar.setProgress(confidence);

            // Log decision
            String decisionLog = String.format("%s - %s: %s (%.1f%%) - %s",
                decision.getTimestamp().format(DateTimeFormatter.ofPattern("HH:mm:ss")),
                decision.getInstrument().name(),
                decision.getAction().name(),
                confidence * 100,
                decision.getReason()
            );
            logAIStatus(decisionLog);

            // Update risk status based on decision
            updateAIRiskStatus(decision);
        });
    }

    private void updateAIStatus() {
        Platform.runLater(() -> {
            if (aiTradingEngine != null) {
                boolean isRunning = aiMasterModeEnabled;
                aiStatusIndicator.setText(isRunning ? "🤖 AI: Активен" : "🤖 AI: Неактивен");
                aiStatusIndicator.setStyle(isRunning ? "-fx-text-fill: #4caf50; -fx-font-weight: bold;" :
                                                      "-fx-text-fill: #757575; -fx-font-weight: bold;");

                aiToggleMasterButton.setText(isRunning ? "Отключить AI" : "Включить AI");
                aiToggleMasterButton.setStyle(isRunning ? "-fx-background-color: #f44336; -fx-text-fill: white;" :
                                                        "-fx-background-color: #2196f3; -fx-text-fill: white;");
            }

            // Update active strategies count
            int activeStrategies = aiInstrumentStates.size();
            aiActiveStrategiesLabel.setText("Активные стратегии: " + activeStrategies);
        });
    }

    private void updateAIRiskStatus(TradingDecision decision) {
        Platform.runLater(() -> {
            if (aiRiskProtector != null && aiRiskProtector.isActive()) {
                aiRiskStatusLabel.setText("Риск: Высокий");
                aiRiskStatusLabel.setStyle("-fx-text-fill: #f44336; -fx-font-weight: bold;");
            } else {
                aiRiskStatusLabel.setText("Риск: Нормальный");
                aiRiskStatusLabel.setStyle("-fx-text-fill: #4caf50; -fx-font-weight: normal;");
            }
        });
    }

    private void logAIStatus(String message) {
        Platform.runLater(() -> {
            String timeStamp = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
            String logMessage = timeStamp + " - " + message;
            aiActivityLogs.add(0, logMessage);

            // Keep only last 100 AI log entries
            if (aiActivityLogs.size() > 100) {
                aiActivityLogs.remove(aiActivityLogs.size() - 1);
            }
        });
        logger.info("AI: {}", message);
    }

    private void showAIDialog(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    // Security and monitoring utility methods

    private void updateSecurityStatus() {
        Platform.runLater(() -> {
            try {
                if (credentialManager != null && !credentialManager.isLocked()) {
                    securityStatusLabel.setText("🔒 Безопасность: Активна");
                    securityStatusLabel.setStyle("-fx-text-fill: #2e7d32; -fx-font-weight: bold;");
                } else {
                    securityStatusLabel.setText("🔓 Безопасность: Заблокирована");
                    securityStatusLabel.setStyle("-fx-text-fill: #c62828; -fx-font-weight: bold;");
                }
            } catch (Exception e) {
                securityStatusLabel.setText("⚠️ Безопасность: Ошибка");
                securityStatusLabel.setStyle("-fx-text-fill: #f57c00; -fx-font-weight: bold;");
            }
        });
    }

    private void updateSystemHealthStatus() {
        Platform.runLater(() -> {
            try {
                if (systemHealthMonitor != null) {
                    SystemHealthMonitor.SystemHealthReport report = systemHealthMonitor.getHealthReport();
                    switch (report.getOverallStatus()) {
                        case HEALTHY:
                            systemHealthLabel.setText("✅ Система: Здорова");
                            systemHealthLabel.setStyle("-fx-text-fill: #2e7d32; -fx-font-weight: bold;");
                            break;
                        case WARNING:
                            systemHealthLabel.setText("⚠️ Система: Предупреждения");
                            systemHealthLabel.setStyle("-fx-text-fill: #f57c00; -fx-font-weight: bold;");
                            break;
                        case CRITICAL:
                            systemHealthLabel.setText("🚨 Система: Критические проблемы");
                            systemHealthLabel.setStyle("-fx-text-fill: #c62828; -fx-font-weight: bold;");
                            break;
                        default:
                            systemHealthLabel.setText("❓ Система: Статус неизвестен");
                            systemHealthLabel.setStyle("-fx-text-fill: #757575; -fx-font-weight: normal;");
                    }
                } else {
                    systemHealthLabel.setText("⚙️ Система: Инициализация...");
                    systemHealthLabel.setStyle("-fx-text-fill: #1976d2; -fx-font-weight: normal;");
                }
            } catch (Exception e) {
                systemHealthLabel.setText("❌ Система: Ошибка мониторинга");
                systemHealthLabel.setStyle("-fx-text-fill: #c62828; -fx-font-weight: bold;");
            }
        });
    }

    private void updateApiStatus(boolean connected) {
        Platform.runLater(() -> {
            if (connected) {
                apiStatusLabel.setText("🌐 API: Подключено");
                apiStatusLabel.setStyle("-fx-text-fill: #2e7d32; -fx-font-weight: bold;");
            } else {
                apiStatusLabel.setText("🌐 API: Отключено");
                apiStatusLabel.setStyle("-fx-text-fill: #c62828; -fx-font-weight: bold;");
            }
        });
    }

    @FXML
    private void handleManageSecurity() {
        showSecurityDialog("Управление безопасностью",
                "Здесь можно настроить параметры безопасности:\n\n" +
                "• Изменить мастер-пароль\n" +
                "• Управлить сохраненными токенами\n" +
                "• Настроить автоматическую блокировку\n" +
                "• Просмотреть журнал безопасности");
    }

    /**
     * Shows master password dialog with unlock/create tabs
     */
    private MasterPasswordResult showMasterPasswordDialog() {
        // Create the custom dialog
        Dialog<MasterPasswordResult> dialog = new Dialog<>();
        dialog.setTitle("Мастер-пароль");
        dialog.setHeaderText("Введите мастер-пароль для разблокировки или создайте новый");

        // Set the button types
        ButtonType cancelButton = new ButtonType("Отмена", ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().addAll(cancelButton);

        // Create tabs
        TabPane tabPane = new TabPane();
        Tab unlockTab = new Tab("Разблокировать");
        Tab createTab = new Tab("Создать");
        tabPane.getTabs().addAll(unlockTab, createTab);

        // Create unlock tab content
        PasswordField unlockPasswordField = new PasswordField();
        unlockPasswordField.setPromptText("Введите мастер-пароль");
        Label unlockErrorLabel = new Label();
        unlockErrorLabel.setTextFill(javafx.scene.paint.Color.RED);
        unlockErrorLabel.setManaged(false);

        VBox unlockVBox = new VBox(10, unlockPasswordField, unlockErrorLabel);
        unlockVBox.setPadding(new javafx.geometry.Insets(20));
        unlockTab.setContent(unlockVBox);

        // Create create tab content
        PasswordField newPasswordField = new PasswordField();
        newPasswordField.setPromptText("Придумайте надежный пароль");
        PasswordField confirmPasswordField = new PasswordField();
        confirmPasswordField.setPromptText("Повторите пароль");
        Label createErrorLabel = new Label();
        createErrorLabel.setTextFill(javafx.scene.paint.Color.RED);
        createErrorLabel.setManaged(false);

        VBox createVBox = new VBox(10, newPasswordField, confirmPasswordField, createErrorLabel);
        createVBox.setPadding(new javafx.geometry.Insets(20));
        createTab.setContent(createVBox);

        // Set dialog content
        dialog.getDialogPane().setContent(tabPane);
        dialog.setResizable(true);

        // Convert the result when the unlock button is clicked
        dialog.setResultConverter(dialogButton -> {
            if (dialogButton == cancelButton) {
                return null;
            }

            Tab selectedTab = tabPane.getSelectionModel().getSelectedItem();
            if (selectedTab == unlockTab) {
                char[] password = unlockPasswordField.getText().toCharArray();
                return new MasterPasswordResult(password, true);
            } else if (selectedTab == createTab) {
                String newPassword = newPasswordField.getText();
                String confirmPassword = confirmPasswordField.getText();

                // Validate passwords
                if (newPassword.length() < 8) {
                    createErrorLabel.setText("Пароль должен содержать минимум 8 символов");
                    createErrorLabel.setManaged(true);
                    return null;
                }

                if (!newPassword.equals(confirmPassword)) {
                    createErrorLabel.setText("Пароли не совпадают");
                    createErrorLabel.setManaged(true);
                    return null;
                }

                char[] password = newPassword.toCharArray();
                return new MasterPasswordResult(password, false);
            }
            return null;
        });

        // Add unlock and create buttons
        Button unlockButton = new Button("Разблокировать");
        Button createButton = new Button("Создать");

        unlockButton.setOnAction(e -> {
            if (unlockPasswordField.getText().length() >= 8) {
                char[] password = unlockPasswordField.getText().toCharArray();
                dialog.setResult(new MasterPasswordResult(password, true));
            } else {
                unlockErrorLabel.setText("Введите пароль (минимум 8 символов)");
                unlockErrorLabel.setManaged(true);
            }
        });

        createButton.setOnAction(e -> {
            String newPassword = newPasswordField.getText();
            String confirmPassword = confirmPasswordField.getText();

            // Validate passwords
            if (newPassword.length() < 8) {
                createErrorLabel.setText("Пароль должен содержать минимум 8 символов");
                createErrorLabel.setManaged(true);
                return;
            }

            if (!newPassword.equals(confirmPassword)) {
                createErrorLabel.setText("Пароли не совпадают");
                createErrorLabel.setManaged(true);
                return;
            }

            char[] password = newPassword.toCharArray();
            dialog.setResult(new MasterPasswordResult(password, false));
        });

        // Add buttons to button bar
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK);
        Button okButton = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        okButton.setVisible(false); // Hide the default OK button

        // Add custom buttons to the bottom
        HBox buttonBox = new HBox(10, unlockButton, createButton);
        buttonBox.setAlignment(Pos.CENTER_RIGHT);
        buttonBox.setPadding(new javafx.geometry.Insets(10));
        VBox content = new VBox(tabPane, buttonBox);
        dialog.getDialogPane().setContent(content);

        // Show the dialog and wait for response
        return dialog.showAndWait().orElse(null);
    }

    /**
     * Attempts to unlock the credential manager with the provided password
     */
    private boolean attemptUnlock(char[] password) {
        try {
            boolean unlocked = credentialManager.unlock(password);
            if (unlocked) {
                log("🔒 Менеджер учетных данных успешно разблокирован");
                updateSecurityStatus();
            }
            return unlocked;
        } catch (Exception e) {
            logger.error("Failed to unlock credential manager", e);
            return false;
        }
    }

    /**
     * Creates a new master password and initializes the credential manager
     */
    private boolean createNewMasterPassword(char[] password) {
        try {
            credentialManager.initialize(password);
            log("✅ Новый мастер-пароль успешно создан");
            updateSecurityStatus();
            return true;
        } catch (Exception e) {
            logger.error("Failed to create new master password", e);
            return false;
        }
    }

    /**
     * Result class for master password dialog
     */
    private static class MasterPasswordResult {
        private final char[] password;
        private final boolean isUnlock;

        public MasterPasswordResult(char[] password, boolean isUnlock) {
            this.password = password;
            this.isUnlock = isUnlock;
        }

        public char[] getPassword() {
            return password;
        }

        public boolean isUnlock() {
            return isUnlock;
        }
    }

    @FXML
    private void handleShowMetrics() {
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

            showAlert("Метрики системы", metricsText, Alert.AlertType.INFORMATION);
        } catch (Exception e) {
            showAlert("Ошибка метрик", "Не удалось получить метрики системы: " + e.getMessage(), Alert.AlertType.ERROR);
        }
    }

    @FXML
    private void handleRefreshStatus() {
        updateSecurityStatus();
        updateSystemHealthStatus();
        if (apiConnector != null) {
            updateApiStatus(apiConnector.isConnected());
        }
        log("🔄 Статусы обновлены");

        // Process alerts with current context
        if (alertManager != null && systemHealthMonitor != null) {
            AlertManager.AlertContext context = AlertManager.AlertContext.builder()
                    .systemHealthReport(systemHealthMonitor.getHealthReport())
                    .apiResponseTime(0)
                    .apiConnectionFailed(apiConnector == null || !apiConnector.isConnected())
                    .isCredentialsLocked(credentialManager != null && credentialManager.isLocked())
                    .hasSuspiciousActivity(false)
                    .isMarketHours(isMarketHours())
                    .build();

            alertManager.processAlerts(context);
        }
    }

    private void showSecurityDialog(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private void showAlert(String title, String message, Alert.AlertType alertType) {
        Alert alert = new Alert(alertType);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private void handleInitializationError(String message, Exception e) {
        logger.error(message, e);
        Platform.runLater(() -> {
            log("💥 " + message + ": " + e.getMessage());
            showAlert("Критическая ошибка", message + "\n\nПодробности: " + e.getMessage(), Alert.AlertType.ERROR);
        });
    }

    private void handleConnectionError(Exception e) {
        String userMessage = getErrorMessageForUser(e);
        log("❌ " + userMessage);
        showAlert("Ошибка подключения", userMessage, Alert.AlertType.ERROR);
    }

    private String getErrorMessageForUser(Exception e) {
        String message = e.getMessage();
        if (message == null) {
            return "Произошла неизвестная ошибка при подключении к API";
        }

        // Проверяем на общие проблемы с подключением
        if (message.toLowerCase().contains("connection") ||
            message.toLowerCase().contains("network") ||
            message.toLowerCase().contains("timeout")) {
            return "Проблема с сетевым подключением. Проверьте интернет-соединение и попробуйте снова.";
        }

        // Проверяем на проблемы с токеном
        if (message.toLowerCase().contains("token") ||
            message.toLowerCase().contains("unauthorized") ||
            message.toLowerCase().contains("authentication")) {
            return "Проблема с токеном API. Проверьте правильность токена и попробуйте снова.";
        }

        // Проверяем на проблемы с безопасностью
        if (e instanceof SecurityException) {
            return "Проблема с безопасностью: " + message;
        }

        return "Ошибка подключения к API: " + message;
    }

    private boolean isMarketHours() {
        LocalDateTime now = LocalDateTime.now();
        int hour = now.getHour();
        int dayOfWeek = now.getDayOfWeek().getValue(); // Monday=1, Sunday=7
        return dayOfWeek >= 1 && dayOfWeek <= 5 && hour >= 10 && hour <= 18; // simplified
    }

    // Cleanup method
    public void shutdown() {
        logger.info("🛑 Завершение работы приложения...");

        try {
            // Stop AI trading engine
            if (aiMasterModeEnabled) {
                disableAIMasterMode();
            }

            // Stop all active processors
            if (!activeProcessors.isEmpty()) {
                handleStop();
            }

            // Stop monitoring
            if (systemHealthMonitor != null) {
                systemHealthMonitor.stop();
            }

            if (metricsCollector != null) {
                metricsCollector.shutdown();
            }

            // Disconnect API
            if (apiConnector != null) {
                apiConnector.disconnect();
            }

            // Lock credentials
            if (credentialManager != null) {
                credentialManager.lock();
            }

            // Shutdown executors
            if (backgroundExecutor != null && !backgroundExecutor.isShutdown()) {
                backgroundExecutor.shutdownNow();
            }

            if (positionUpdateScheduler != null && !positionUpdateScheduler.isShutdown()) {
                positionUpdateScheduler.shutdownNow();
            }

            if (orderUpdateScheduler != null && !orderUpdateScheduler.isShutdown()) {
                orderUpdateScheduler.shutdownNow();
            }

            logger.info("✅ Приложение завершено корректно");
        } catch (Exception e) {
            logger.error("Ошибка при завершении работы приложения", e);
        }
    }
}
