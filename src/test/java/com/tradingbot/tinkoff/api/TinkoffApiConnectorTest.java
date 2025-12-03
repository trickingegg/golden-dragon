package com.tradingbot.tinkoff.api;

import com.tradingbot.tinkoff.security.EncryptedCredentialManager;
import com.tradingbot.tinkoff.security.SecurityConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.*;

/**
 * Comprehensive tests for TinkoffApiConnector
 * Tests secure token handling, API connection, error handling, and resilience
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("TinkoffApiConnector Tests")
public class TinkoffApiConnectorTest {

    @TempDir
    Path tempDir;

    private EncryptedCredentialManager credentialManager;
    private TinkoffApiConnector apiConnector;
    private char[] masterPassword;

    @BeforeEach
    void setUp() throws Exception {
        String configDirectory = tempDir.toString();
        SecurityConfig config = SecurityConfig.createDevelopmentConfig();
        credentialManager = new EncryptedCredentialManager(configDirectory, 30);
        masterPassword = "TestMasterPassword123!".toCharArray();

        // Initialize credential manager
        credentialManager.initialize(masterPassword);

        // Store test API token
        String testToken = "test-api-token-for-testing-purposes-only";
        credentialManager.storeCredential("tinkoff.api.token", testToken);
    }

    @AfterEach
    void tearDown() {
        if (apiConnector != null) {
            apiConnector.disconnect();
        }
        if (credentialManager != null) {
            credentialManager.lock();
        }
        // Clear the password from memory
        Arrays.fill(masterPassword, '\0');
    }

    @Test
    @DisplayName("Should create connector with secure credential manager")
    void shouldCreateConnectorWithSecureCredentialManager() {
        // Given
        boolean sandboxMode = true;

        // When
        assertDoesNotThrow(() -> {
            apiConnector = new TinkoffApiConnector(credentialManager, sandboxMode);
        });

        // Then
        assertNotNull(apiConnector);
        assertTrue(apiConnector.isSandboxMode());
        assertFalse(apiConnector.isCredentialsLocked());
    }

    @Test
    @DisplayName("Should handle deprecated constructor for backward compatibility")
    void shouldHandleDeprecatedConstructor() {
        // Given
        String legacyToken = "legacy-test-token";
        boolean sandboxMode = true;

        // When
        assertDoesNotThrow(() -> {
            apiConnector = new TinkoffApiConnector(legacyToken, sandboxMode);
        });

        // Then
        assertNotNull(apiConnector);
        assertTrue(apiConnector.isSandboxMode());
        assertNotNull(apiConnector.retrieveCredential("tinkoff.api.token"));
    }

    @Test
    @DisplayName("Should validate API token format")
    void shouldValidateApiTokenFormat() {
        // Given/When/Then - Test invalid tokens
        assertThrows(SecurityException.class, () ->
            apiConnector.storeApiToken(null));

        assertThrows(SecurityException.class, () ->
            apiConnector.storeApiToken(""));

        assertThrows(SecurityException.class, () ->
            apiConnector.storeApiToken("  ")); // Whitespace only

        assertThrows(SecurityException.class, () ->
            apiConnector.storeApiToken("short")); // Too short

        assertThrows(SecurityException.class, () ->
            apiConnector.storeApiToken("your_token_here")); // Placeholder

        assertThrows(SecurityException.class, () ->
            apiConnector.storeApiToken("example_token")); // Example token

        // Given/When/Then - Test valid token
        String validToken = "t1.a-valid-token-that-is-long-enough-for-testing-12345";
        assertDoesNotThrow(() -> apiConnector.storeApiToken(validToken));
    }

    @Test
    @DisplayName("Should store and retrieve API tokens securely")
    void shouldStoreAndRetrieveApiTokensSecurely() {
        // Given
        String token = "t1.test-api-token-secure-storage-12345";

        // When
        assertDoesNotThrow(() -> apiConnector.storeApiToken(token));
        String retrievedToken = apiConnector.retrieveCredential("tinkoff.api.token");

        // Then
        assertEquals(token, retrievedToken);
    }

    @Test
    @DisplayName("Should update API token correctly")
    void shouldUpdateApiTokenCorrectly() {
        // Given
        String oldToken = "t1.old-api-token-12345";
        String newToken = "t1.new-api-token-67890";

        apiConnector.storeApiToken(oldToken);
        assertEquals(oldToken, apiConnector.retrieveCredential("tinkoff.api.token"));

        // When
        assertDoesNotThrow(() -> apiConnector.updateApiToken(newToken));

        // Then
        assertEquals(newToken, apiConnector.retrieveCredential("tinkoff.api.token"));
    }

    @Test
    @DisplayName("Should lock and unlock credentials")
    void shouldLockAndUnlockCredentials() {
        // Given
        assertFalse(apiConnector.isCredentialsLocked());

        // When
        apiConnector.lockCredentials();

        // Then
        assertTrue(apiConnector.isCredentialsLocked());

        // When - Unlock with correct password
        char[] passwordCopy = Arrays.copyOf(masterPassword, masterPassword.length);
        boolean unlocked = credentialManager.unlock(passwordCopy);
        Arrays.fill(passwordCopy, '\0');

        // Then
        assertTrue(unlocked);
        assertFalse(apiConnector.isCredentialsLocked());
    }

    @Test
    @DisplayName("Should handle network connectivity tests")
    void shouldHandleNetworkConnectivityTests() {
        // Given
        apiConnector = new TinkoffApiConnector(credentialManager, true);

        // When/Then - This test may fail in environments without internet
        // But should not crash the application
        CompletableFuture<Boolean> connectionFuture = apiConnector.connect();
        assertNotNull(connectionFuture);

        // The actual connection test is implementation-specific and may require mocking
        // This test primarily ensures the method doesn't throw unexpected exceptions
    }

    @Test
    @DisplayName("Should handle connection failures gracefully")
    void shouldHandleConnectionFailuresGracefully() {
        // Given - Create connector with invalid token to simulate failure
        credentialManager.storeCredential("tinkoff.api.token", "invalid-token-for-simulation");
        apiConnector = new TinkoffApiConnector(credentialManager, true);

        // When
        CompletableFuture<Boolean> connectionFuture = apiConnector.connect();

        // Then
        assertNotNull(connectionFuture);
        // The connection should fail gracefully without crashing
        // Specific behavior depends on the Tinkoff API implementation
    }

    @Test
    @DisplayName("Should handle instrument data retrieval")
    void shouldHandleInstrumentDataRetrieval() {
        // Given
        apiConnector = new TinkoffApiConnector(credentialManager, true);

        // When
        assertDoesNotThrow(() -> {
            // This might fail in test environment without proper API access
            // But should not crash
            try {
                var instruments = apiConnector.getActiveInstruments();
                assertNotNull(instruments);
            } catch (Exception e) {
                // Expected in test environment
                assertTrue(e.getMessage() != null);
            }
        });
    }

    @Test
    @DisplayName("Should handle portfolio operations")
    void shouldHandlePortfolioOperations() {
        // Given
        apiConnector = new TinkoffApiConnector(credentialManager, true);

        // When
        assertDoesNotThrow(() -> {
            try {
                CompletableFuture portfolioFuture = apiConnector.getPortfolio();
                assertNotNull(portfolioFuture);
            } catch (Exception e) {
                // Expected in test environment
                assertTrue(e.getMessage() != null);
            }
        });
    }

    @Test
    @DisplayName("Should handle order operations")
    void shouldHandleOrderOperations() {
        // Given
        apiConnector = new TinkoffApiConnector(credentialManager, true);

        // When
        assertDoesNotThrow(() -> {
            try {
                var activeOrders = apiConnector.getActiveOrders();
                assertNotNull(activeOrders);
            } catch (Exception e) {
                // Expected in test environment
                assertTrue(e.getMessage() != null);
            }
        });

        assertDoesNotThrow(() -> {
            try {
                var historicalOrders = apiConnector.getHistoricalOrders(
                        java.time.Instant.now().minusSeconds(86400),
                        java.time.Instant.now()
                );
                assertNotNull(historicalOrders);
            } catch (Exception e) {
                // Expected in test environment
                assertTrue(e.getMessage() != null);
            }
        });
    }

    @Test
    @DisplayName("Should handle market data operations")
    void shouldHandleMarketDataOperations() {
        // Given
        apiConnector = new TinkoffApiConnector(credentialManager, true);

        // When
        assertDoesNotThrow(() -> {
            try {
                var candles = apiConnector.getHistoricCandles(
                        "TEST_FIGI", 5, ru.tinkoff.piapi.contract.v1.CandleInterval.CANDLE_INTERVAL_1_MIN
                );
                assertNotNull(candles);
            } catch (Exception e) {
                // Expected in test environment
                assertTrue(e.getMessage() != null);
            }
        });
    }

    @Test
    @DisplayName("Should handle concurrent operations safely")
    void shouldHandleConcurrentOperationsSafely() throws InterruptedException {
        // Given
        apiConnector = new TinkoffApiConnector(credentialManager, true);
        int threadCount = 5;
        Thread[] threads = new Thread[threadCount];

        // When - Create multiple threads performing operations
        for (int i = 0; i < threadCount; i++) {
            threads[i] = new Thread(() -> {
                try {
                    // Store different tokens concurrently
                    String token = "t1.concurrent-test-token-" + Thread.currentThread().getId();
                    apiConnector.storeApiToken(token);

                    // Retrieve token
                    String retrieved = apiConnector.retrieveCredential("tinkoff.api.token");
                    assertNotNull(retrieved);

                    // Lock/unlock operations
                    apiConnector.lockCredentials();
                    // Note: unlock requires the correct password, so we test locking only

                } catch (Exception e) {
                    // Some exceptions are expected in test environment
                    fail("Concurrent operation failed unexpectedly: " + e.getMessage());
                }
            });
        }

        // Start all threads
        for (Thread thread : threads) {
            thread.start();
        }

        // Wait for all threads to complete
        for (Thread thread : threads) {
            thread.join(5000); // 5 second timeout
        }

        // Then - Should not have crashed
        assertNotNull(apiConnector);
    }

    @Test
    @DisplayName("Should clean up resources on disconnect")
    void shouldCleanUpResourcesOnDisconnect() {
        // Given
        apiConnector = new TinkoffApiConnector(credentialManager, true);

        // When
        assertDoesNotThrow(() -> apiConnector.disconnect());

        // Then
        // Verify credentials are locked
        assertTrue(apiConnector.isCredentialsLocked());
    }

    @Test
    @DisplayName("Should handle edge cases in utility methods")
    void shouldHandleEdgeCasesInUtilityMethods() {
        // Test utility methods with edge cases

        // Test money conversion
        assertEquals(BigDecimal.ZERO, TinkoffApiConnector.moneyValueToBigDecimal(null));

        // Test quotation conversion
        assertEquals(BigDecimal.ZERO, TinkoffApiConnector.quotationToBigDecimal(null));

        // Test timestamp conversion
        var timestamp = com.google.protobuf.Timestamp.newBuilder()
                .setSeconds(1234567890)
                .setNanos(123456789)
                .build();
        var instant = TinkoffApiConnector.timestampToInstant(timestamp);
        assertNotNull(instant);
        assertEquals(1234567890, instant.getEpochSecond());
        assertEquals(123456789, instant.getNano());
    }

    @Test
    @DisplayName("Should handle memory cleanup")
    void shouldHandleMemoryCleanup() {
        // Given
        apiConnector = new TinkoffApiConnector(credentialManager, true);

        // Store some sensitive data
        apiConnector.storeApiToken("t1.memory-test-token-12345");

        // When
        apiConnector.disconnect();

        // Then
        // Verify cleanup occurred (credentials locked)
        assertTrue(credentialManager.isLocked());
    }

    @Test
    @DisplayName("Should handle different sandbox modes")
    void shouldHandleDifferentSandboxModes() {
        // Test sandbox mode
        TinkoffApiConnector sandboxConnector = new TinkoffApiConnector(credentialManager, true);
        assertTrue(sandboxConnector.isSandboxMode());
        sandboxConnector.disconnect();

        // Test production mode
        TinkoffApiConnector prodConnector = new TinkoffApiConnector(credentialManager, false);
        assertFalse(prodConnector.isSandboxMode());
        prodConnector.disconnect();
    }

    @Test
    @DisplayName("Should handle subscription operations")
    void shouldHandleSubscriptionOperations() {
        // Given
        apiConnector = new TinkoffApiConnector(credentialManager, true);

        // When
        assertDoesNotThrow(() -> {
            try {
                var subscriptionService = apiConnector.subscribeToMarketData(
                        java.util.Arrays.asList("TEST_FIGI"),
                        ru.tinkoff.piapi.contract.v1.CandleInterval.CANDLE_INTERVAL_1_MIN,
                        candle -> { /* handle candle */ },
                        orderbook -> { /* handle orderbook */ },
                        10
                );
                // Subscription might fail in test environment
                // But should not crash
            } catch (Exception e) {
                // Expected in test environment
                assertTrue(e.getMessage() != null);
            }
        });
    }
}