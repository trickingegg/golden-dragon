package com.tradingbot.tinkoff.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Singleton service for managing user configuration persistence.
 * Handles save/load operations for UserConfig to/from JSON file.
 */
public class ConfigManager {
    private static final Logger logger = LoggerFactory.getLogger(ConfigManager.class);
    private static final String CONFIG_DIR = ".tinkoff-trading-bot";
    private static final String CONFIG_FILE = "config.json";

    private static ConfigManager instance;
    private final ObjectMapper objectMapper;
    private final Path configPath;

    private ConfigManager() {
        this.objectMapper = new ObjectMapper();
        this.objectMapper.enable(SerializationFeature.INDENT_OUTPUT);

        // Determine config file path in user home directory
        String userHome = System.getProperty("user.home");
        Path configDir = Paths.get(userHome, CONFIG_DIR);
        this.configPath = configDir.resolve(CONFIG_FILE);

        // Create config directory if it doesn't exist
        try {
            if (!Files.exists(configDir)) {
                Files.createDirectories(configDir);
                logger.info("Created configuration directory: {}", configDir);
            }
        } catch (IOException e) {
            logger.error("Failed to create configuration directory: {}", configDir, e);
        }
    }

    /**
     * Gets the singleton instance of ConfigManager.
     *
     * @return the ConfigManager instance
     */
    public static synchronized ConfigManager getInstance() {
        if (instance == null) {
            instance = new ConfigManager();
        }
        return instance;
    }

    /**
     * Loads user configuration from file.
     * If the file doesn't exist or is corrupted, returns default configuration.
     *
     * @return UserConfig loaded from file or default configuration
     */
    public UserConfig loadConfig() {
        File configFile = configPath.toFile();

        if (!configFile.exists()) {
            logger.info("Configuration file not found, using defaults: {}", configPath);
            return UserConfig.getDefaultConfig();
        }

        try {
            UserConfig config = objectMapper.readValue(configFile, UserConfig.class);
            logger.info("Successfully loaded configuration from: {}", configPath);
            return config;
        } catch (IOException e) {
            logger.error("Failed to load configuration from: {}. Using defaults.", configPath, e);
            return UserConfig.getDefaultConfig();
        }
    }

    /**
     * Saves user configuration to file.
     *
     * @param config the UserConfig to save
     * @return true if save was successful, false otherwise
     */
    public boolean saveConfig(UserConfig config) {
        if (config == null) {
            logger.warn("Attempted to save null configuration, ignoring");
            return false;
        }

        try {
            objectMapper.writeValue(configPath.toFile(), config);
            logger.info("Successfully saved configuration to: {}", configPath);
            return true;
        } catch (IOException e) {
            logger.error("Failed to save configuration to: {}", configPath, e);
            return false;
        }
    }

    /**
     * Resets configuration to default values and saves to file.
     *
     * @return the default UserConfig
     */
    public UserConfig resetToDefaults() {
        logger.info("Resetting configuration to defaults");
        UserConfig defaultConfig = UserConfig.getDefaultConfig();
        saveConfig(defaultConfig);
        return defaultConfig;
    }

    /**
     * Gets the path where the configuration file is stored.
     *
     * @return the configuration file path
     */
    public Path getConfigPath() {
        return configPath;
    }
}
