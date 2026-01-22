package com.tradingbot.tinkoff.controller;

import com.tradingbot.tinkoff.api.TinkoffApiConnector;
import com.tradingbot.tinkoff.backtest.BacktestEngine;
import com.tradingbot.tinkoff.backtest.BacktestMetrics;
import com.tradingbot.tinkoff.backtest.BacktestResult;
import com.tradingbot.tinkoff.backtest.BacktestTrade;
import com.tradingbot.tinkoff.model.TradableInstrument;
import com.tradingbot.tinkoff.strategy.VWAPEMAStrategy;
import javafx.application.Platform;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.ta4j.core.BarSeries;
import org.ta4j.core.BaseBar;
import org.ta4j.core.BaseBarSeriesBuilder;
import org.ta4j.core.num.DecimalNum;
import ru.tinkoff.piapi.contract.v1.CandleInterval;
import ru.tinkoff.piapi.contract.v1.HistoricCandle;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;
import javafx.stage.FileChooser;

/**
 * Контроллер для интерфейса бэктестирования стратегий
 */
public class BacktestController {
    private static final Logger logger = LoggerFactory.getLogger(BacktestController.class);

    @FXML private ComboBox<String> strategyComboBox;
    @FXML private ComboBox<TradableInstrument> instrumentComboBox;
    @FXML private DatePicker startDatePicker;
    @FXML private DatePicker endDatePicker;
    @FXML private TextField initialCapitalField;
    @FXML private TextField commissionRateField;
    @FXML private TextField positionSizeField;
    @FXML private ComboBox<CandleInterval> intervalComboBox;

    @FXML private Button runBacktestButton;
    @FXML private Button stopBacktestButton;
    @FXML private Button exportButton;
    @FXML private Button clearButton;

    @FXML private TableView<BacktestTrade> tradesTable;
    @FXML private TableColumn<BacktestTrade, Integer> tradeIdColumn;
    @FXML private TableColumn<BacktestTrade, String> tradeTypeColumn;
    @FXML private TableColumn<BacktestTrade, String> tradeEntryTimeColumn;
    @FXML private TableColumn<BacktestTrade, BigDecimal> tradeEntryPriceColumn;
    @FXML private TableColumn<BacktestTrade, String> tradeExitTimeColumn;
    @FXML private TableColumn<BacktestTrade, BigDecimal> tradeExitPriceColumn;
    @FXML private TableColumn<BacktestTrade, BigDecimal> tradeProfitLossColumn;
    @FXML private TableColumn<BacktestTrade, String> tradeStatusColumn;

    @FXML private Label totalReturnLabel;
    @FXML private Label totalReturnPercentLabel;
    @FXML private Label totalTradesLabel;
    @FXML private Label winRateLabel;
    @FXML private Label profitFactorLabel;
    @FXML private Label maxDrawdownLabel;
    @FXML private Label sharpeRatioLabel;
    @FXML private Label avgWinLabel;
    @FXML private Label avgLossLabel;
    @FXML private Label largestWinLabel;
    @FXML private Label largestLossLabel;

    @FXML private TextArea backtestLogArea;
    @FXML private ProgressIndicator backtestProgressIndicator;
    @FXML private Label statusLabel;
    @FXML private LineChart<String, Number> equityChart;

    private final ObservableList<BacktestTrade> trades = FXCollections.observableArrayList();
    private final ExecutorService backgroundExecutor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "Backtest-Worker");
        t.setDaemon(true);
        return t;
    });

    private BacktestEngine backtestEngine;
    private TinkoffApiConnector apiConnector;
    private BacktestResult currentResult;
    private volatile boolean isRunning = false;

    @FXML
    public void initialize() {
        logger.info("🔧 Инициализация BacktestController...");

        setupUI();
        setupTableColumns();

        logger.info("✅ BacktestController инициализирован.");
    }

    /**
     * Настройка начального состояния UI компонентов
     */
    private void setupUI() {
        // Настройка ComboBox для стратегий
        strategyComboBox.setItems(FXCollections.observableArrayList(
                "VWAP-EMA Strategy",
                "Mean Reversion Strategy",
                "Scalping Momentum Strategy",
                "Adaptive Trend Strategy"
        ));
        strategyComboBox.setValue("VWAP-EMA Strategy");

        // Настройка ComboBox для интервалов
        intervalComboBox.setItems(FXCollections.observableArrayList(
                CandleInterval.CANDLE_INTERVAL_1_MIN,
                CandleInterval.CANDLE_INTERVAL_5_MIN,
                CandleInterval.CANDLE_INTERVAL_15_MIN,
                CandleInterval.CANDLE_INTERVAL_HOUR,
                CandleInterval.CANDLE_INTERVAL_DAY
        ));
        intervalComboBox.setValue(CandleInterval.CANDLE_INTERVAL_5_MIN);

        // Настройка дат по умолчанию (последние 30 дней)
        endDatePicker.setValue(LocalDate.now());
        startDatePicker.setValue(LocalDate.now().minusDays(30));

        // Настройка значений по умолчанию для параметров бэктеста
        initialCapitalField.setText("100000");
        commissionRateField.setText("0.0005");
        positionSizeField.setText("1");

        // Начальное состояние кнопок
        runBacktestButton.setDisable(false);
        stopBacktestButton.setDisable(true);
        exportButton.setDisable(true);

        // Скрыть индикатор прогресса
        backtestProgressIndicator.setVisible(false);

        // Настройка таблицы сделок
        tradesTable.setItems(trades);
        tradesTable.setPlaceholder(new Label("Нет данных бэктеста. Запустите бэктест для отображения сделок."));
    }

    /**
     * Настройка колонок таблицы сделок
     */
    private void setupTableColumns() {
        tradeIdColumn.setCellValueFactory(cellData ->
                new SimpleObjectProperty<>(cellData.getValue().getTradeId()));

        tradeTypeColumn.setCellValueFactory(cellData ->
                new SimpleStringProperty(cellData.getValue().getTradeType().toString()));

        tradeEntryTimeColumn.setCellValueFactory(cellData -> {
            ZonedDateTime entryTime = cellData.getValue().getEntryTime();
            String formatted = entryTime != null ?
                    entryTime.format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss")) : "-";
            return new SimpleStringProperty(formatted);
        });

        tradeEntryPriceColumn.setCellValueFactory(cellData ->
                new SimpleObjectProperty<>(cellData.getValue().getEntryPrice()));

        tradeExitTimeColumn.setCellValueFactory(cellData -> {
            ZonedDateTime exitTime = cellData.getValue().getExitTime();
            String formatted = exitTime != null ?
                    exitTime.format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss")) : "-";
            return new SimpleStringProperty(formatted);
        });

        tradeExitPriceColumn.setCellValueFactory(cellData ->
                new SimpleObjectProperty<>(cellData.getValue().getExitPrice()));

        tradeProfitLossColumn.setCellValueFactory(cellData ->
                new SimpleObjectProperty<>(cellData.getValue().getProfitLoss()));

        // Стилизация колонки P&L (зеленый для прибыли, красный для убытка)
        tradeProfitLossColumn.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(BigDecimal item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(item.toString());
                    if (item.compareTo(BigDecimal.ZERO) > 0) {
                        setStyle("-fx-text-fill: #2e7d32; -fx-font-weight: bold;");
                    } else if (item.compareTo(BigDecimal.ZERO) < 0) {
                        setStyle("-fx-text-fill: #c62828; -fx-font-weight: bold;");
                    } else {
                        setStyle("");
                    }
                }
            }
        });

        tradeStatusColumn.setCellValueFactory(cellData ->
                new SimpleStringProperty(cellData.getValue().getStatus().toString()));
    }

    /**
     * Обработчик кнопки "Запустить бэктест"
     */
    @FXML
    private void handleRunBacktest() {
        logger.info("🚀 Запуск бэктеста...");

        // Валидация входных данных
        if (!validateInputs()) {
            return;
        }

        // Очистка предыдущих результатов
        clearResults();

        // Обновление UI
        isRunning = true;
        runBacktestButton.setDisable(true);
        stopBacktestButton.setDisable(false);
        exportButton.setDisable(true);
        backtestProgressIndicator.setVisible(true);
        statusLabel.setText("Загрузка исторических данных...");
        appendLog("📊 Начало бэктестирования...");

        // Запуск бэктеста в фоновом потоке
        backgroundExecutor.submit(this::executeBacktest);
    }

    /**
     * Валидация входных параметров
     */
    private boolean validateInputs() {
        if (instrumentComboBox.getValue() == null) {
            showError("Ошибка", "Выберите инструмент для бэктестирования");
            return false;
        }

        if (startDatePicker.getValue() == null || endDatePicker.getValue() == null) {
            showError("Ошибка", "Выберите начальную и конечную дату");
            return false;
        }

        if (startDatePicker.getValue().isAfter(endDatePicker.getValue())) {
            showError("Ошибка", "Начальная дата должна быть раньше конечной");
            return false;
        }

        try {
            new BigDecimal(initialCapitalField.getText());
            new BigDecimal(commissionRateField.getText());
            Integer.parseInt(positionSizeField.getText());
        } catch (NumberFormatException e) {
            showError("Ошибка", "Некорректные параметры бэктеста");
            return false;
        }

        if (apiConnector == null) {
            showError("Ошибка", "API не подключен. Подключитесь к Tinkoff API на главной странице.");
            return false;
        }

        return true;
    }

    /**
     * Выполнение бэктеста
     */
    private void executeBacktest() {
        try {
            TradableInstrument instrument = instrumentComboBox.getValue();
            LocalDate startDate = startDatePicker.getValue();
            LocalDate endDate = endDatePicker.getValue();
            CandleInterval interval = intervalComboBox.getValue();

            Platform.runLater(() -> {
                statusLabel.setText("Загрузка исторических данных...");
                appendLog("📥 Загрузка свечей для " + instrument.name() + " с " + startDate + " по " + endDate);
            });

            // Загрузка исторических данных
            // Вычисляем количество дней между датами
            long daysBetween = ChronoUnit.DAYS.between(startDate, endDate) + 1; // +1 чтобы включить оба дня

            // Загружаем все свечи и затем фильтруем по датам
            List<HistoricCandle> allCandles = apiConnector.getHistoricCandles(
                    instrument.identifier(), (int) daysBetween, interval);

            // Фильтруем свечи по заданному диапазону дат
            Instant from = startDate.atStartOfDay(ZoneId.systemDefault()).toInstant();
            Instant to = endDate.atTime(23, 59, 59).atZone(ZoneId.systemDefault()).toInstant();

            List<HistoricCandle> candles = allCandles.stream()
                    .filter(c -> {
                        Instant candleTime = TinkoffApiConnector.timestampToInstant(c.getTime());
                        return !candleTime.isBefore(from) && !candleTime.isAfter(to);
                    })
                    .collect(Collectors.toList());

            if (candles == null || candles.isEmpty()) {
                Platform.runLater(() -> {
                    showError("Ошибка", "Не удалось загрузить исторические данные");
                    resetUIAfterBacktest();
                });
                return;
            }

            Platform.runLater(() -> {
                appendLog("✅ Загружено " + candles.size() + " свечей");
                statusLabel.setText("Построение BarSeries...");
            });

            // Построение BarSeries
            BarSeries barSeries = buildBarSeries(candles, instrument.name());

            Platform.runLater(() -> {
                appendLog("📊 BarSeries построена: " + barSeries.getBarCount() + " баров");
                statusLabel.setText("Выполнение бэктеста...");
            });

            // Создание стратегии (пока только VWAP-EMA)
            VWAPEMAStrategy strategy = new VWAPEMAStrategy(barSeries);

            // Создание BacktestEngine с параметрами из UI
            BigDecimal initialCapital = new BigDecimal(initialCapitalField.getText());
            BigDecimal commissionRate = new BigDecimal(commissionRateField.getText());
            int positionSize = Integer.parseInt(positionSizeField.getText());

            backtestEngine = new BacktestEngine(initialCapital, commissionRate, positionSize);

            // Запуск бэктеста
            currentResult = backtestEngine.runBacktest(barSeries, strategy, instrument);

            // Обновление UI с результатами
            Platform.runLater(() -> {
                displayResults(currentResult);
                statusLabel.setText("Бэктест завершен успешно");
                appendLog("✅ Бэктест завершен. Всего сделок: " + currentResult.getTotalTrades());
                resetUIAfterBacktest();
                exportButton.setDisable(false);
            });

        } catch (Exception e) {
            logger.error("❌ Ошибка при выполнении бэктеста", e);
            Platform.runLater(() -> {
                showError("Ошибка бэктеста", "Произошла ошибка: " + e.getMessage());
                appendLog("❌ Ошибка: " + e.getMessage());
                resetUIAfterBacktest();
            });
        }
    }

    /**
     * Построение BarSeries из исторических свечей
     */
    private BarSeries buildBarSeries(List<HistoricCandle> candles, String instrumentName) {
        BarSeries series = new BaseBarSeriesBuilder().withName(instrumentName).build();

        // Определяем длительность свечи на основе интервала
        Duration barDuration = getBarDuration(intervalComboBox.getValue());

        for (HistoricCandle candle : candles) {
            ZonedDateTime zdt = ZonedDateTime.ofInstant(
                    TinkoffApiConnector.timestampToInstant(candle.getTime()),
                    ZoneId.systemDefault()
            );

            BaseBar bar = new BaseBar(
                    barDuration,
                    zdt.toInstant(),
                    DecimalNum.valueOf(TinkoffApiConnector.quotationToBigDecimal(candle.getOpen()).doubleValue()),
                    DecimalNum.valueOf(TinkoffApiConnector.quotationToBigDecimal(candle.getHigh()).doubleValue()),
                    DecimalNum.valueOf(TinkoffApiConnector.quotationToBigDecimal(candle.getLow()).doubleValue()),
                    DecimalNum.valueOf(TinkoffApiConnector.quotationToBigDecimal(candle.getClose()).doubleValue()),
                    DecimalNum.valueOf(BigDecimal.valueOf(candle.getVolume()).doubleValue()),
                    DecimalNum.valueOf(BigDecimal.valueOf(candle.getVolume()).doubleValue()),
                    0L
            );

            series.addBar(bar);
        }

        return series;
    }

    /**
     * Получение длительности свечи на основе интервала
     */
    private Duration getBarDuration(CandleInterval interval) {
        return switch (interval) {
            case CANDLE_INTERVAL_1_MIN -> Duration.ofMinutes(1);
            case CANDLE_INTERVAL_5_MIN -> Duration.ofMinutes(5);
            case CANDLE_INTERVAL_15_MIN -> Duration.ofMinutes(15);
            case CANDLE_INTERVAL_HOUR -> Duration.ofHours(1);
            case CANDLE_INTERVAL_DAY -> Duration.ofDays(1);
            default -> Duration.ofMinutes(5);
        };
    }

    /**
     * Отображение результатов бэктеста в UI
     */
    private void displayResults(BacktestResult result) {
        // Обновление таблицы сделок
        trades.clear();
        if (result.getTrades() != null) {
            trades.addAll(result.getTrades());
        }

        // Обновление метрик
        BacktestMetrics metrics = result.getMetrics();
        if (metrics != null) {
            totalReturnLabel.setText(formatMoney(metrics.getTotalReturn()));
            totalReturnPercentLabel.setText(String.format("%.2f%%", metrics.getTotalReturnPercent()));
            totalTradesLabel.setText(String.valueOf(metrics.getTotalTrades()));
            winRateLabel.setText(String.format("%.2f%%", metrics.getWinRate()));
            profitFactorLabel.setText(String.format("%.2f", metrics.getProfitFactor()));
            maxDrawdownLabel.setText(String.format("%.2f%%", metrics.getMaxDrawdownPercent()));
            sharpeRatioLabel.setText(String.format("%.3f", metrics.getSharpeRatio()));
            avgWinLabel.setText(formatMoney(metrics.getAverageWin()));
            avgLossLabel.setText(formatMoney(metrics.getAverageLoss()));
            largestWinLabel.setText(formatMoney(metrics.getLargestWin()));
            largestLossLabel.setText(formatMoney(metrics.getLargestLoss()));
        }

        // Обновление графика капитала
        updateEquityChart(result);
    }

    /**
     * Обновление графика кривой капитала
     */
    private void updateEquityChart(BacktestResult result) {
        if (equityChart == null || result == null) {
            return;
        }

        // Очистка предыдущих данных
        equityChart.getData().clear();

        // Создание серии данных для графика
        XYChart.Series<String, Number> equitySeries = new XYChart.Series<>();
        equitySeries.setName("Капитал");

        // Начальная точка с начальным капиталом
        equitySeries.getData().add(new XYChart.Data<>("0", result.getInitialCapital()));

        // Добавление точек по каждой закрытой сделке
        BigDecimal currentCapital = result.getInitialCapital();
        int tradeNumber = 0;

        List<BacktestTrade> closedTrades = result.getTrades().stream()
                .filter(trade -> trade.getStatus() == BacktestTrade.TradeStatus.CLOSED)
                .collect(Collectors.toList());

        for (BacktestTrade trade : closedTrades) {
            tradeNumber++;
            currentCapital = currentCapital.add(trade.getProfitLoss());
            equitySeries.getData().add(new XYChart.Data<>(String.valueOf(tradeNumber), currentCapital));
        }

        // Добавление серии на график
        equityChart.getData().add(equitySeries);

        logger.info("📈 График капитала обновлен: {} точек данных", equitySeries.getData().size());
    }

    /**
     * Обработчик кнопки "Остановить бэктест"
     */
    @FXML
    private void handleStopBacktest() {
        logger.info("🛑 Остановка бэктеста...");
        isRunning = false;
        appendLog("⏹️ Бэктест остановлен пользователем");
        resetUIAfterBacktest();
    }

    /**
     * Обработчик кнопки "Экспорт"
     */
    @FXML
    private void handleExport() {
        logger.info("💾 Экспорт результатов бэктеста...");

        if (currentResult == null || currentResult.getTrades() == null || currentResult.getTrades().isEmpty()) {
            showError("Ошибка экспорта", "Нет данных для экспорта. Запустите бэктест сначала.");
            return;
        }

        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Сохранить результаты бэктеста");
        fileChooser.setInitialFileName(generateDefaultFileName());
        fileChooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("CSV Files", "*.csv")
        );

        File file = fileChooser.showSaveDialog(exportButton.getScene().getWindow());
        if (file == null) {
            logger.info("Экспорт отменен пользователем");
            return;
        }

        try {
            exportToCSV(file);
            appendLog("✅ Результаты экспортированы в: " + file.getAbsolutePath());
            showInfo("Экспорт завершен", "Результаты успешно экспортированы в:\n" + file.getAbsolutePath());
            logger.info("✅ Экспорт успешно завершен: {}", file.getAbsolutePath());
        } catch (IOException e) {
            logger.error("❌ Ошибка при экспорте в CSV", e);
            showError("Ошибка экспорта", "Не удалось экспортировать данные: " + e.getMessage());
            appendLog("❌ Ошибка экспорта: " + e.getMessage());
        }
    }

    /**
     * Генерирует имя файла по умолчанию для экспорта
     */
    private String generateDefaultFileName() {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss");
        String timestamp = ZonedDateTime.now().format(formatter);
        String instrumentName = currentResult.getInstrument() != null ?
                currentResult.getInstrument().name().replace(" ", "_") : "unknown";
        String strategyName = currentResult.getStrategyName() != null ?
                currentResult.getStrategyName().replace(" ", "_") : "strategy";
        return String.format("backtest_%s_%s_%s.csv", strategyName, instrumentName, timestamp);
    }

    /**
     * Экспортирует результаты бэктеста в CSV файл
     */
    private void exportToCSV(File file) throws IOException {
        try (BufferedWriter writer = new BufferedWriter(new FileWriter(file))) {
            // Записываем заголовок с основной информацией
            writeHeader(writer);

            // Записываем метрики
            writeMetrics(writer);

            // Пустая строка-разделитель
            writer.write("\n");

            // Записываем таблицу сделок
            writeTrades(writer);

            writer.flush();
        }
    }

    /**
     * Записывает заголовок CSV с общей информацией о бэктесте
     */
    private void writeHeader(BufferedWriter writer) throws IOException {
        writer.write("# РЕЗУЛЬТАТЫ БЭКТЕСТИРОВАНИЯ\n");
        writer.write("# Инструмент," + escapeCSV(currentResult.getInstrument().name()) + "\n");
        writer.write("# Стратегия," + escapeCSV(currentResult.getStrategyName()) + "\n");
        writer.write("# Период," + formatDateTime(currentResult.getStartDate()) + " - " +
                formatDateTime(currentResult.getEndDate()) + "\n");
        writer.write("# Дата выполнения," + formatDateTime(currentResult.getExecutedAt()) + "\n");
        writer.write("# Начальный капитал," + currentResult.getInitialCapital() + "\n");
        writer.write("\n");
    }

    /**
     * Записывает секцию с метриками производительности
     */
    private void writeMetrics(BufferedWriter writer) throws IOException {
        BacktestMetrics metrics = currentResult.getMetrics();
        if (metrics == null) {
            return;
        }

        writer.write("# МЕТРИКИ ПРОИЗВОДИТЕЛЬНОСТИ\n");
        writer.write("Метрика,Значение\n");
        writer.write("Начальный капитал," + metrics.getInitialCapital() + "\n");
        writer.write("Конечный капитал," + metrics.getFinalCapital() + "\n");
        writer.write("Общая доходность," + metrics.getTotalReturn() + "\n");
        writer.write("Общая доходность (%)," + formatDecimal(metrics.getTotalReturnPercent()) + "\n");
        writer.write("Всего сделок," + metrics.getTotalTrades() + "\n");
        writer.write("Прибыльных сделок," + metrics.getWinningTrades() + "\n");
        writer.write("Убыточных сделок," + metrics.getLosingTrades() + "\n");
        writer.write("Процент прибыльных (%)," + formatDouble(metrics.getWinRate()) + "\n");
        writer.write("Средний профит," + metrics.getAverageWin() + "\n");
        writer.write("Средний убыток," + metrics.getAverageLoss() + "\n");
        writer.write("Наибольший профит," + metrics.getLargestWin() + "\n");
        writer.write("Наибольший убыток," + metrics.getLargestLoss() + "\n");
        writer.write("Profit Factor," + formatDecimal(metrics.getProfitFactor()) + "\n");
        writer.write("Макс. просадка," + metrics.getMaxDrawdown() + "\n");
        writer.write("Макс. просадка (%)," + formatDecimal(metrics.getMaxDrawdownPercent()) + "\n");
        writer.write("Sharpe Ratio," + formatDouble(metrics.getSharpeRatio()) + "\n");
    }

    /**
     * Записывает таблицу со всеми сделками
     */
    private void writeTrades(BufferedWriter writer) throws IOException {
        writer.write("# ДЕТАЛИ СДЕЛОК\n");
        writer.write("ID,Тип,Инструмент,Время входа,Цена входа,Время выхода,Цена выхода,Количество,P&L,Комиссия,Статус\n");

        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss");

        for (BacktestTrade trade : currentResult.getTrades()) {
            writer.write(trade.getTradeId() + ",");
            writer.write(trade.getTradeType() + ",");
            writer.write(escapeCSV(trade.getInstrument().name()) + ",");
            writer.write(trade.getEntryTime() != null ? trade.getEntryTime().format(formatter) : "-");
            writer.write(",");
            writer.write(trade.getEntryPrice() != null ? trade.getEntryPrice().toString() : "-");
            writer.write(",");
            writer.write(trade.getExitTime() != null ? trade.getExitTime().format(formatter) : "-");
            writer.write(",");
            writer.write(trade.getExitPrice() != null ? trade.getExitPrice().toString() : "-");
            writer.write(",");
            writer.write(String.valueOf(trade.getQuantity()));
            writer.write(",");
            writer.write(trade.getProfitLoss() != null ? trade.getProfitLoss().toString() : "0");
            writer.write(",");
            writer.write(trade.getCommission() != null ? trade.getCommission().toString() : "0");
            writer.write(",");
            writer.write(trade.getStatus().toString());
            writer.write("\n");
        }
    }

    /**
     * Экранирует значение для CSV (обрабатывает запятые и кавычки)
     */
    private String escapeCSV(String value) {
        if (value == null) {
            return "";
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    /**
     * Форматирует дату и время для вывода
     */
    private String formatDateTime(ZonedDateTime dateTime) {
        if (dateTime == null) {
            return "-";
        }
        return dateTime.format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss"));
    }

    /**
     * Форматирует BigDecimal для вывода
     */
    private String formatDecimal(BigDecimal value) {
        if (value == null) {
            return "0";
        }
        return String.format("%.2f", value);
    }

    /**
     * Форматирует Double для вывода
     */
    private String formatDouble(Double value) {
        if (value == null) {
            return "0";
        }
        return String.format("%.2f", value);
    }

    /**
     * Отображение информационного сообщения
     */
    private void showInfo(String title, String message) {
        Platform.runLater(() -> {
            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle(title);
            alert.setHeaderText(null);
            alert.setContentText(message);
            alert.showAndWait();
        });
    }

    /**
     * Обработчик кнопки "Очистить"
     */
    @FXML
    private void handleClear() {
        logger.info("🧹 Очистка результатов...");
        clearResults();
        backtestLogArea.clear();
        statusLabel.setText("Готов к запуску");
    }

    /**
     * Очистка результатов бэктеста
     */
    private void clearResults() {
        trades.clear();
        currentResult = null;

        totalReturnLabel.setText("-");
        totalReturnPercentLabel.setText("-");
        totalTradesLabel.setText("-");
        winRateLabel.setText("-");
        profitFactorLabel.setText("-");
        maxDrawdownLabel.setText("-");
        sharpeRatioLabel.setText("-");
        avgWinLabel.setText("-");
        avgLossLabel.setText("-");
        largestWinLabel.setText("-");
        largestLossLabel.setText("-");

        // Очистка графика
        if (equityChart != null) {
            equityChart.getData().clear();
        }
    }

    /**
     * Сброс UI после завершения бэктеста
     */
    private void resetUIAfterBacktest() {
        isRunning = false;
        runBacktestButton.setDisable(false);
        stopBacktestButton.setDisable(true);
        backtestProgressIndicator.setVisible(false);
    }

    /**
     * Добавление сообщения в лог
     */
    private void appendLog(String message) {
        String timestamp = ZonedDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
        backtestLogArea.appendText("[" + timestamp + "] " + message + "\n");
    }

    /**
     * Форматирование денежных значений
     */
    private String formatMoney(BigDecimal value) {
        if (value == null) {
            return "-";
        }
        return String.format("%.2f ₽", value);
    }

    /**
     * Отображение окна ошибки
     */
    private void showError(String title, String message) {
        Platform.runLater(() -> {
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle(title);
            alert.setHeaderText(null);
            alert.setContentText(message);
            alert.showAndWait();
        });
    }

    /**
     * Установка API коннектора (вызывается из MainController)
     */
    public void setApiConnector(TinkoffApiConnector apiConnector) {
        this.apiConnector = apiConnector;
        logger.info("✅ API connector установлен в BacktestController");
    }

    /**
     * Установка списка доступных инструментов (вызывается из MainController)
     */
    public void setInstruments(List<TradableInstrument> instruments) {
        if (instrumentComboBox != null && instruments != null) {
            Platform.runLater(() -> {
                instrumentComboBox.setItems(FXCollections.observableArrayList(instruments));
                if (!instruments.isEmpty()) {
                    instrumentComboBox.setValue(instruments.get(0));
                }
                logger.info("✅ Загружено {} инструментов в BacktestController", instruments.size());
            });
        }
    }

    /**
     * Освобождение ресурсов при закрытии контроллера
     */
    public void shutdown() {
        logger.info("🛑 Завершение работы BacktestController...");
        isRunning = false;
        backgroundExecutor.shutdownNow();
    }
}
