package com.tradingbot.tinkoff.security;

import lombok.Data;

/**
 * Configuration class for security parameters.
 * Centralizes security-related settings for the Golden Dragon trading system.
 */
@Data
public class SecurityConfig {

    // Encryption settings
    private String encryptionAlgorithm = "AES";
    private String encryptionTransformation = "AES/GCM/NoPadding";
    private int encryptionKeyLength = 256;
    private String keyDerivationAlgorithm = "PBKDF2WithHmacSHA256";
    private int keyDerivationIterations = 100000;
    private int saltLength = 32;
    private int ivLength = 12;
    private int tagLength = 16;

    // Session management
    private int sessionTimeoutMinutes = 30;
    private int maxFailedAttempts = 5;
    private long lockoutDurationMinutes = 15;
    private boolean autoLock = true;

    // Key storage
    private String keyStoreType = "JCEKS";
    private String keyStoreProvider = "SunJCE";
    private String keyStoreFileName = "keystore.jceks";

    // File paths
    private String credentialFileName = "credentials.enc";
    private String configDirectory = System.getProperty("user.home") + "/.golden-dragon";

    // Audit logging
    private boolean enableAuditLogging = true;
    private String auditLogFileName = "security-audit.log";
    private int maxAuditLogFiles = 10;
    private long maxAuditLogFileSizeMB = 10;

    // Memory security
    private boolean enableSecureMemory = true;
    private int memoryCleanupIntervalMinutes = 5;
    private boolean zeroizeOnGarbageCollection = true;

    // API security
    private boolean enableTokenValidation = true;
    private int tokenRefreshBufferMinutes = 5;
    private boolean enableRateLimiting = true;
    private int maxApiCallsPerMinute = 100;

    // Network security
    private boolean enableHttpsOnly = true;
    private boolean enableCertificateValidation = true;
    private int connectionTimeoutSeconds = 30;
    private int readTimeoutSeconds = 60;

    /**
     * Default constructor with secure defaults.
     */
    public SecurityConfig() {
        // Initialize with secure defaults
    }

    /**
     * Copy constructor for creating modified configurations.
     */
    public SecurityConfig(SecurityConfig other) {
        this.encryptionAlgorithm = other.encryptionAlgorithm;
        this.encryptionTransformation = other.encryptionTransformation;
        this.encryptionKeyLength = other.encryptionKeyLength;
        this.keyDerivationAlgorithm = other.keyDerivationAlgorithm;
        this.keyDerivationIterations = other.keyDerivationIterations;
        this.saltLength = other.saltLength;
        this.ivLength = other.ivLength;
        this.tagLength = other.tagLength;
        this.sessionTimeoutMinutes = other.sessionTimeoutMinutes;
        this.maxFailedAttempts = other.maxFailedAttempts;
        this.lockoutDurationMinutes = other.lockoutDurationMinutes;
        this.autoLock = other.autoLock;
        this.keyStoreType = other.keyStoreType;
        this.keyStoreProvider = other.keyStoreProvider;
        this.keyStoreFileName = other.keyStoreFileName;
        this.credentialFileName = other.credentialFileName;
        this.configDirectory = other.configDirectory;
        this.enableAuditLogging = other.enableAuditLogging;
        this.auditLogFileName = other.auditLogFileName;
        this.maxAuditLogFiles = other.maxAuditLogFiles;
        this.maxAuditLogFileSizeMB = other.maxAuditLogFileSizeMB;
        this.enableSecureMemory = other.enableSecureMemory;
        this.memoryCleanupIntervalMinutes = other.memoryCleanupIntervalMinutes;
        this.zeroizeOnGarbageCollection = other.zeroizeOnGarbageCollection;
        this.enableTokenValidation = other.enableTokenValidation;
        this.tokenRefreshBufferMinutes = other.tokenRefreshBufferMinutes;
        this.enableRateLimiting = other.enableRateLimiting;
        this.maxApiCallsPerMinute = other.maxApiCallsPerMinute;
        this.enableHttpsOnly = other.enableHttpsOnly;
        this.enableCertificateValidation = other.enableCertificateValidation;
        this.connectionTimeoutSeconds = other.connectionTimeoutSeconds;
        this.readTimeoutSeconds = other.readTimeoutSeconds;
    }

    /**
     * Validates the configuration for security compliance.
     *
     * @return true if configuration is secure, false otherwise
     */
    public boolean validateSecurity() {
        return encryptionKeyLength >= 256
                && keyDerivationIterations >= 100000
                && saltLength >= 16
                && sessionTimeoutMinutes > 0
                && sessionTimeoutMinutes <= 120
                && maxFailedAttempts > 0
                && maxFailedAttempts <= 10
                && enableHttpsOnly
                && enableCertificateValidation
                && enableTokenValidation;
    }

    /**
     * Creates a development configuration with relaxed security (for testing only).
     *
     * @return development configuration
     */
    public static SecurityConfig createDevelopmentConfig() {
        SecurityConfig config = new SecurityConfig();
        config.setKeyDerivationIterations(10000); // Lower for faster development
        config.setSessionTimeoutMinutes(120); // Longer for development convenience
        config.setEnableAuditLogging(false); // Disable audit logging in development
        config.setAutoLock(false); // Disable auto-lock in development
        return config;
    }

    /**
     * Creates a production configuration with maximum security.
     *
     * @return production configuration
     */
    public static SecurityConfig createProductionConfig() {
        SecurityConfig config = new SecurityConfig();
        config.setKeyDerivationIterations(500000); // Higher for production
        config.setSessionTimeoutMinutes(15); // Shorter for security
        config.setMaxFailedAttempts(3); // Stricter in production
        config.setLockoutDurationMinutes(30); // Longer lockout
        config.setAutoLock(true);
        config.setEnableAuditLogging(true);
        config.setEnableSecureMemory(true);
        config.setZeroizeOnGarbageCollection(true);
        return config;
    }

    /**
     * Gets the full path to the credential file.
     *
     * @return full path to credential file
     */
    public String getCredentialFilePath() {
        return configDirectory + "/" + credentialFileName;
    }

    /**
     * Gets the full path to the keystore file.
     *
     * @return full path to keystore file
     */
    public String getKeyStoreFilePath() {
        return configDirectory + "/" + keyStoreFileName;
    }

    /**
     * Gets the full path to the audit log file.
     *
     * @return full path to audit log file
     */
    public String getAuditLogFilePath() {
        return configDirectory + "/" + auditLogFileName;
    }
}