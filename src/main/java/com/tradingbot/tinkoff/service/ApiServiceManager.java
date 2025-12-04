package com.tradingbot.tinkoff.service;

import com.tradingbot.tinkoff.api.TinkoffApiConnector;
import com.tradingbot.tinkoff.monitoring.ApiUsageMonitor;
import com.tradingbot.tinkoff.security.EncryptedCredentialManager;
import com.tradingbot.tinkoff.tracking.SignalTracker;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.CompletableFuture;

/**
 * Manages API connection lifecycle and TinkoffApiConnector instance management.
 * Handles connection health monitoring, token refresh, and reconnection logic.
 */
@Slf4j
public class ApiServiceManager {

    private static final Logger logger = LoggerFactory.getLogger(ApiServiceManager.class);

    private TinkoffApiConnector apiConnector;
    private ApiUsageMonitor apiMonitor;
    private SignalTracker signalTracker;
    private final EncryptedCredentialManager credentialManager;

    public ApiServiceManager(EncryptedCredentialManager credentialManager) {
        this.credentialManager = credentialManager;
    }

    /**
     * Initialize API connection with secure credential manager
     */
    public CompletableFuture<Boolean> connect() {
        return CompletableFuture.supplyAsync(() -> {
            try {
                log("🔌 Initializing API connection...");

                // Create API connector with secure credential manager
                this.apiConnector = new TinkoffApiConnector(credentialManager, true);
                this.apiMonitor = new ApiUsageMonitor();
                this.signalTracker = new SignalTracker();

                // Attempt connection
                boolean connected = apiConnector.connect().join();

                if (connected) {
                    log("✅ API successfully connected!");
                    logger.info("API connection established successfully");
                } else {
                    log("❌ API connection failed");
                    logger.error("Failed to establish API connection");
                }

                return connected;
            } catch (Exception e) {
                log("❌ API connection error: " + e.getMessage());
                logger.error("Error establishing API connection", e);
                return false;
            }
        });
    }

    /**
     * Disconnect from API
     */
    public void disconnect() {
        if (apiConnector != null) {
            try {
                apiConnector.disconnect();
                log("🔌 API disconnected");
                logger.info("API connection terminated");
            } catch (Exception e) {
                logger.error("Error during API disconnection", e);
            }
        }
    }

    /**
     * Check if API is connected
     */
    public boolean isConnected() {
        return apiConnector != null && apiConnector.isConnected();
    }

    /**
     * Get the API connector instance
     */
    public TinkoffApiConnector getApiConnector() {
        return apiConnector;
    }

    /**
     * Get the API monitor instance
     */
    public ApiUsageMonitor getApiMonitor() {
        return apiMonitor;
    }

    /**
     * Get the signal tracker instance
     */
    public SignalTracker getSignalTracker() {
        return signalTracker;
    }

    /**
     * Check API connection health
     */
    public boolean isHealthy() {
        if (apiConnector == null || !apiConnector.isConnected()) {
            return false;
        }

        try {
            // Simple health check - try to get portfolio
            return apiConnector.getPortfolio() != null;
        } catch (Exception e) {
            logger.warn("API health check failed", e);
            return false;
        }
    }

    /**
     * Attempt to reconnect to API
     */
    public CompletableFuture<Boolean> reconnect() {
        log("🔄 Attempting to reconnect API...");
        disconnect();

        // Small delay before reconnection
        try {
            Thread.sleep(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        return connect();
    }

    /**
     * Get connection status information
     */
    public String getConnectionStatus() {
        if (apiConnector == null) {
            return "Not initialized";
        } else if (apiConnector.isConnected()) {
            return "Connected";
        } else {
            return "Disconnected";
        }
    }

    /**
     * Simple logging method for compatibility
     */
    private void log(String message) {
        logger.info(message);
    }
}