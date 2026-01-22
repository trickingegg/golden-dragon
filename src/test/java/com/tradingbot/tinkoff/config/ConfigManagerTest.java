package com.tradingbot.tinkoff.config;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for ConfigManager
 */
class ConfigManagerTest {

    @TempDir
    Path tempDir;

    private ConfigManager configManager;
    private Path testConfigPath;

    @BeforeEach
    void setUp() throws Exception {
        // Reset singleton instance for each test
        resetSingleton();

        // Override user.home to use temp directory for tests
        System.setProperty("user.home", tempDir.toString());

        // Get fresh instance
        configManager = ConfigManager.getInstance();

        // Get the actual config path being used
        testConfigPath = configManager.getConfigPath();
    }

    @AfterEach
    void tearDown() throws Exception {
        // Clean up singleton
        resetSingleton();
    }

    /**
     * Reset ConfigManager singleton using reflection for test isolation
     */
    private void resetSingleton() throws Exception {
        Field instance = ConfigManager.class.getDeclaredField("instance");
        instance.setAccessible(true);
        instance.set(null, null);
    }

    @Test
    @DisplayName("Should return singleton instance")
    void testGetInstance() {
        ConfigManager instance1 = ConfigManager.getInstance();
        ConfigManager instance2 = ConfigManager.getInstance();

        assertNotNull(instance1);
        assertSame(instance1, instance2, "getInstance should return same instance");
    }

    @Test
    @DisplayName("Should return default config when file does not exist")
    void testLoadConfigNoFile() {
        UserConfig config = configManager.loadConfig();

        assertNotNull(config);
        assertEquals("", config.getApiToken());
        assertTrue(config.isSandboxMode());
        assertNotNull(config.getSelectedInstruments());
        assertTrue(config.getSelectedInstruments().isEmpty());
        assertNotNull(config.getStrategyParameters());
        assertTrue(config.getStrategyParameters().isEmpty());
        assertEquals(new BigDecimal("1.0"), config.getRiskPercentage());
        assertEquals(new BigDecimal("100.0"), config.getMinPositionSize());
        assertEquals(new BigDecimal("10.0"), config.getMaxPositionPercent());
    }

    @Test
    @DisplayName("Should save and load config successfully (round-trip)")
    void testSaveAndLoadConfig() {
        // Create a config with custom values
        List<String> instruments = Arrays.asList("BBG004730N88", "BBG004731354");
        Map<String, Object> strategyParams = new HashMap<>();
        strategyParams.put("stopLoss", 2.5);
        strategyParams.put("takeProfit", 5.0);

        UserConfig originalConfig = UserConfig.builder()
                .apiToken("test-api-token-123")
                .sandboxMode(false)
                .selectedInstruments(instruments)
                .strategyParameters(strategyParams)
                .riskPercentage(new BigDecimal("2.5"))
                .minPositionSize(new BigDecimal("200.0"))
                .maxPositionPercent(new BigDecimal("15.0"))
                .build();

        // Save config
        boolean saveResult = configManager.saveConfig(originalConfig);
        assertTrue(saveResult, "Save should succeed");
        assertTrue(Files.exists(testConfigPath), "Config file should exist after save");

        // Load config
        UserConfig loadedConfig = configManager.loadConfig();

        // Verify all fields match
        assertNotNull(loadedConfig);
        assertEquals(originalConfig.getApiToken(), loadedConfig.getApiToken());
        assertEquals(originalConfig.isSandboxMode(), loadedConfig.isSandboxMode());
        assertEquals(originalConfig.getSelectedInstruments(), loadedConfig.getSelectedInstruments());
        assertEquals(originalConfig.getRiskPercentage(), loadedConfig.getRiskPercentage());
        assertEquals(originalConfig.getMinPositionSize(), loadedConfig.getMinPositionSize());
        assertEquals(originalConfig.getMaxPositionPercent(), loadedConfig.getMaxPositionPercent());

        // Verify strategy parameters
        assertEquals(2, loadedConfig.getStrategyParameters().size());
        assertEquals(2.5, ((Number) loadedConfig.getStrategyParameters().get("stopLoss")).doubleValue());
        assertEquals(5.0, ((Number) loadedConfig.getStrategyParameters().get("takeProfit")).doubleValue());
    }

    @Test
    @DisplayName("Should handle null config save gracefully")
    void testSaveNullConfig() {
        boolean result = configManager.saveConfig(null);

        assertFalse(result, "Saving null config should return false");
        assertFalse(Files.exists(testConfigPath), "Config file should not be created for null config");
    }

    @Test
    @DisplayName("Should reset to defaults and save")
    void testResetToDefaults() {
        // First save a custom config
        UserConfig customConfig = UserConfig.builder()
                .apiToken("custom-token")
                .sandboxMode(false)
                .selectedInstruments(Arrays.asList("BBG004730N88"))
                .strategyParameters(new HashMap<>())
                .riskPercentage(new BigDecimal("5.0"))
                .minPositionSize(new BigDecimal("500.0"))
                .maxPositionPercent(new BigDecimal("20.0"))
                .build();

        configManager.saveConfig(customConfig);
        assertTrue(Files.exists(testConfigPath), "Custom config should be saved");

        // Reset to defaults
        UserConfig defaultConfig = configManager.resetToDefaults();

        // Verify returned config has default values
        assertNotNull(defaultConfig);
        assertEquals("", defaultConfig.getApiToken());
        assertTrue(defaultConfig.isSandboxMode());
        assertTrue(defaultConfig.getSelectedInstruments().isEmpty());
        assertTrue(defaultConfig.getStrategyParameters().isEmpty());
        assertEquals(new BigDecimal("1.0"), defaultConfig.getRiskPercentage());
        assertEquals(new BigDecimal("100.0"), defaultConfig.getMinPositionSize());
        assertEquals(new BigDecimal("10.0"), defaultConfig.getMaxPositionPercent());

        // Verify config file was updated
        UserConfig loadedConfig = configManager.loadConfig();
        assertEquals(defaultConfig.getApiToken(), loadedConfig.getApiToken());
        assertEquals(defaultConfig.isSandboxMode(), loadedConfig.isSandboxMode());
        assertEquals(defaultConfig.getRiskPercentage(), loadedConfig.getRiskPercentage());
    }

    @Test
    @DisplayName("Should handle corrupted JSON gracefully")
    void testLoadCorruptedJson() throws IOException {
        // Create config directory
        Files.createDirectories(testConfigPath.getParent());

        // Write invalid JSON to config file
        String corruptedJson = "{ this is not valid json !!!";
        Files.writeString(testConfigPath, corruptedJson);

        assertTrue(Files.exists(testConfigPath), "Corrupted config file should exist");

        // Load should return default config instead of throwing exception
        UserConfig config = configManager.loadConfig();

        assertNotNull(config);
        assertEquals("", config.getApiToken());
        assertTrue(config.isSandboxMode());
        assertEquals(new BigDecimal("1.0"), config.getRiskPercentage());
    }

    @Test
    @DisplayName("Should handle incomplete JSON gracefully")
    void testLoadIncompleteJson() throws IOException {
        // Create config directory
        Files.createDirectories(testConfigPath.getParent());

        // Write incomplete but valid JSON to config file (missing some fields)
        String incompleteJson = "{ \"apiToken\": \"test-token\" }";
        Files.writeString(testConfigPath, incompleteJson);

        assertTrue(Files.exists(testConfigPath), "Incomplete config file should exist");

        // Load should succeed and fill in null/missing fields
        UserConfig config = configManager.loadConfig();

        assertNotNull(config);
        assertEquals("test-token", config.getApiToken());
        // Other fields may be null or default depending on Jackson behavior
    }

    @Test
    @DisplayName("Should return correct config path")
    void testGetConfigPath() {
        Path configPath = configManager.getConfigPath();

        assertNotNull(configPath);
        assertTrue(configPath.toString().contains(".tinkoff-trading-bot"));
        assertTrue(configPath.toString().endsWith("config.json"));
    }

    @Test
    @DisplayName("Should create config directory if it does not exist")
    void testConfigDirectoryCreation() {
        Path configDir = testConfigPath.getParent();

        // Directory should be created during ConfigManager initialization
        assertTrue(Files.exists(configDir), "Config directory should be created");
        assertTrue(Files.isDirectory(configDir), "Config path parent should be a directory");
    }

    @Test
    @DisplayName("Should handle multiple save operations")
    void testMultipleSaves() {
        UserConfig config1 = UserConfig.builder()
                .apiToken("token1")
                .sandboxMode(true)
                .selectedInstruments(Arrays.asList("FIGI1"))
                .strategyParameters(new HashMap<>())
                .riskPercentage(new BigDecimal("1.0"))
                .minPositionSize(new BigDecimal("100.0"))
                .maxPositionPercent(new BigDecimal("10.0"))
                .build();

        UserConfig config2 = UserConfig.builder()
                .apiToken("token2")
                .sandboxMode(false)
                .selectedInstruments(Arrays.asList("FIGI2", "FIGI3"))
                .strategyParameters(new HashMap<>())
                .riskPercentage(new BigDecimal("2.0"))
                .minPositionSize(new BigDecimal("200.0"))
                .maxPositionPercent(new BigDecimal("20.0"))
                .build();

        // Save first config
        assertTrue(configManager.saveConfig(config1));
        UserConfig loaded1 = configManager.loadConfig();
        assertEquals("token1", loaded1.getApiToken());

        // Save second config (overwrite)
        assertTrue(configManager.saveConfig(config2));
        UserConfig loaded2 = configManager.loadConfig();
        assertEquals("token2", loaded2.getApiToken());
        assertEquals(2, loaded2.getSelectedInstruments().size());
    }

    @Test
    @DisplayName("Should preserve BigDecimal precision in save/load")
    void testBigDecimalPrecision() {
        UserConfig config = UserConfig.builder()
                .apiToken("test")
                .sandboxMode(true)
                .selectedInstruments(Arrays.asList())
                .strategyParameters(new HashMap<>())
                .riskPercentage(new BigDecimal("1.234567"))
                .minPositionSize(new BigDecimal("123.45"))
                .maxPositionPercent(new BigDecimal("12.3456"))
                .build();

        configManager.saveConfig(config);
        UserConfig loaded = configManager.loadConfig();

        // BigDecimal comparison should use compareTo for value equality
        assertEquals(0, config.getRiskPercentage().compareTo(loaded.getRiskPercentage()));
        assertEquals(0, config.getMinPositionSize().compareTo(loaded.getMinPositionSize()));
        assertEquals(0, config.getMaxPositionPercent().compareTo(loaded.getMaxPositionPercent()));
    }
}
