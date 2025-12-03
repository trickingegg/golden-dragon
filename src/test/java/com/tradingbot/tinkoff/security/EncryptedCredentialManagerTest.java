package com.tradingbot.tinkoff.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Comprehensive tests for EncryptedCredentialManager
 * Tests encryption, decryption, key management, and security features
 */
@DisplayName("EncryptedCredentialManager Tests")
public class EncryptedCredentialManagerTest {

    @TempDir
    Path tempDir;

    private EncryptedCredentialManager credentialManager;
    private char[] masterPassword;

    @BeforeEach
    void setUp() {
        String configDirectory = tempDir.toString();
        credentialManager = new EncryptedCredentialManager(configDirectory, 30);
        masterPassword = "SecureMasterPassword123!".toCharArray();
    }

    @AfterEach
    void tearDown() {
        if (credentialManager != null) {
            credentialManager.lock();
        }
        // Clear the password from memory
        Arrays.fill(masterPassword, '\0');
    }

    @Test
    @DisplayName("Should initialize successfully with valid master password")
    void shouldInitializeSuccessfully() {
        assertDoesNotThrow(() -> credentialManager.initialize(masterPassword));
        assertFalse(credentialManager.isLocked());
    }

    @Test
    @DisplayName("Should be locked before initialization")
    void shouldBeLockedBeforeInitialization() {
        assertTrue(credentialManager.isLocked());
    }

    @Test
    @DisplayName("Should store and retrieve credentials securely")
    void shouldStoreAndRetrieveCredentials() {
        // Given
        String key = "test.api.key";
        String value = "super-secret-api-token-12345";

        // When
        assertDoesNotThrow(() -> credentialManager.initialize(masterPassword));
        assertDoesNotThrow(() -> credentialManager.storeCredential(key, value));
        String retrievedValue = credentialManager.retrieveCredential(key);

        // Then
        assertEquals(value, retrievedValue);
    }

    @Test
    @DisplayName("Should return null for non-existent credentials")
    void shouldReturnNullForNonExistentCredentials() {
        // Given
        assertDoesNotThrow(() -> credentialManager.initialize(masterPassword));

        // When
        String result = credentialManager.retrieveCredential("non.existent.key");

        // Then
        assertNull(result);
    }

    @Test
    @DisplayName("Should delete credentials successfully")
    void shouldDeleteCredentials() {
        // Given
        String key = "test.api.key";
        String value = "super-secret-api-token-12345";
        assertDoesNotThrow(() -> credentialManager.initialize(masterPassword));
        assertDoesNotThrow(() -> credentialManager.storeCredential(key, value));
        assertNotNull(credentialManager.retrieveCredential(key));

        // When
        assertDoesNotThrow(() -> credentialManager.deleteCredential(key));

        // Then
        assertNull(credentialManager.retrieveCredential(key));
        assertFalse(credentialManager.hasCredential(key));
    }

    @Test
    @DisplayName("Should check credential existence correctly")
    void shouldCheckCredentialExistence() {
        // Given
        String key = "test.api.key";
        String value = "super-secret-api-token-12345";
        assertDoesNotThrow(() -> credentialManager.initialize(masterPassword));

        // Then
        assertFalse(credentialManager.hasCredential(key));

        // When
        assertDoesNotThrow(() -> credentialManager.storeCredential(key, value));

        // Then
        assertTrue(credentialManager.hasCredential(key));
    }

    @Test
    @DisplayName("Should lock and unlock correctly")
    void shouldLockAndUnlockCorrectly() {
        // Given
        assertDoesNotThrow(() -> credentialManager.initialize(masterPassword));
        assertFalse(credentialManager.isLocked());

        // When
        credentialManager.lock();

        // Then
        assertTrue(credentialManager.isLocked());

        // When
        char[] passwordCopy = Arrays.copyOf(masterPassword, masterPassword.length);
        boolean unlocked = credentialManager.unlock(passwordCopy);
        Arrays.fill(passwordCopy, '\0');

        // Then
        assertTrue(unlocked);
        assertFalse(credentialManager.isLocked());
    }

    @Test
    @DisplayName("Should fail operations when locked")
    void shouldFailOperationsWhenLocked() {
        // Given
        String key = "test.api.key";
        String value = "super-secret-api-token-12345";
        assertDoesNotThrow(() -> credentialManager.initialize(masterPassword));
        credentialManager.lock();

        // When/Then
        assertThrows(SecurityException.class, () -> credentialManager.storeCredential(key, value));
        assertThrows(SecurityException.class, () -> credentialManager.retrieveCredential(key));
        assertThrows(SecurityException.class, () -> credentialManager.deleteCredential(key));
        assertThrows(SecurityException.class, () -> credentialManager.hasCredential(key));
    }

    @Test
    @DisplayName("Should handle empty and null values gracefully")
    void shouldHandleEmptyAndNullValues() {
        // Given
        assertDoesNotThrow(() -> credentialManager.initialize(masterPassword));

        // When/Then - null key
        assertThrows(Exception.class, () -> credentialManager.storeCredential(null, "value"));
        assertThrows(Exception.class, () -> credentialManager.retrieveCredential(null));

        // When/Then - empty key
        assertDoesNotThrow(() -> credentialManager.storeCredential("", "value"));
        assertEquals("value", credentialManager.retrieveCredential(""));

        // When/Then - null value (should be stored as null)
        assertDoesNotThrow(() -> credentialManager.storeCredential("null.value", null));
        assertNull(credentialManager.retrieveCredential("null.value"));

        // When/Then - empty value
        assertDoesNotThrow(() -> credentialManager.storeCredential("empty.value", ""));
        assertEquals("", credentialManager.retrieveCredential("empty.value"));
    }

    @Test
    @DisplayName("Should encrypt and decrypt long strings correctly")
    void shouldEncryptAndDecryptLongStrings() {
        // Given
        String longValue = "a".repeat(10000); // 10KB string
        String key = "long.value.key";

        // When
        assertDoesNotThrow(() -> credentialManager.initialize(masterPassword));
        assertDoesNotThrow(() -> credentialManager.storeCredential(key, longValue));
        String retrievedValue = credentialManager.retrieveCredential(key);

        // Then
        assertEquals(longValue, retrievedValue);
    }

    @Test
    @DisplayName("Should handle special characters in credentials")
    void shouldHandleSpecialCharacters() {
        // Given
        String[] specialValues = {
            "密码-token-123",
            "пароль-токен-456",
            "🔑🔒🛡️",
            "token\r\n\twith\r\n\twhitespace",
            "token'\"with\"'quotes",
            "token\\with\\backslashes",
            "token/with/slashes",
            "token@#$%^&*(){}[]|\\:;\"'<>?,./"
        };

        // When/Then
        assertDoesNotThrow(() -> credentialManager.initialize(masterPassword));

        for (int i = 0; i < specialValues.length; i++) {
            String key = "special.value." + i;
            String value = specialValues[i];

            assertDoesNotThrow(() -> credentialManager.storeCredential(key, value),
                "Failed to store special value: " + value);

            String retrieved = credentialManager.retrieveCredential(key);
            assertEquals(value, retrieved,
                "Retrieved value doesn't match for: " + value);
        }
    }

    @Test
    @DisplayName("Should persist credentials across manager instances")
    void shouldPersistCredentialsAcrossInstances() {
        // Given
        String key = "persistent.key";
        String value = "persistent-value-12345";

        // When
        assertDoesNotThrow(() -> credentialManager.initialize(masterPassword));
        assertDoesNotThrow(() -> credentialManager.storeCredential(key, value));
        credentialManager.lock(); // This should persist the data

        // Create a new instance with the same config directory
        EncryptedCredentialManager newManager = new EncryptedCredentialManager(tempDir.toString(), 30);
        assertDoesNotThrow(() -> newManager.initialize(masterPassword));

        String retrievedValue = newManager.retrieveCredential(key);

        // Then
        assertEquals(value, retrievedValue);

        // Cleanup
        newManager.lock();
    }

    @Test
    @DisplayName("Should handle different encryption salts")
    void shouldHandleDifferentEncryptionSalts() {
        // Given
        String key = "salt.test.key";
        String value = "salt-test-value";

        // When
        assertDoesNotThrow(() -> credentialManager.initialize(masterPassword));
        assertDoesNotThrow(() -> credentialManager.storeCredential(key, value));

        // Store the same value with the same key again (should generate new salt)
        assertDoesNotThrow(() -> credentialManager.storeCredential(key, value));

        String retrievedValue = credentialManager.retrieveCredential(key);

        // Then
        assertEquals(value, retrievedValue);
    }

    @Test
    @DisplayName("Should fail decryption with wrong password")
    void shouldFailDecryptionWithWrongPassword() {
        // Given
        String key = "wrong.password.key";
        String value = "wrong-password-test-value";
        char[] wrongPassword = "WrongPassword!".toCharArray();

        // When
        assertDoesNotThrow(() -> credentialManager.initialize(masterPassword));
        assertDoesNotThrow(() -> credentialManager.storeCredential(key, value));
        credentialManager.lock();

        // Try to unlock with wrong password
        boolean unlocked = credentialManager.unlock(wrongPassword);
        Arrays.fill(wrongPassword, '\0');

        // Then
        assertFalse(unlocked);
        assertTrue(credentialManager.isLocked());
    }

    @Test
    @DisplayName("Should handle concurrent operations safely")
    void shouldHandleConcurrentOperations() throws InterruptedException {
        // Given
        assertDoesNotThrow(() -> credentialManager.initialize(masterPassword));
        int threadCount = 10;
        int operationsPerThread = 100;
        Thread[] threads = new Thread[threadCount];

        // When - create multiple threads performing concurrent operations
        for (int i = 0; i < threadCount; i++) {
            final int threadId = i;
            threads[i] = new Thread(() -> {
                for (int j = 0; j < operationsPerThread; j++) {
                    String key = "concurrent.key." + threadId + "." + j;
                    String value = "concurrent.value." + threadId + "." + j;

                    try {
                        credentialManager.storeCredential(key, value);
                        String retrieved = credentialManager.retrieveCredential(key);
                        assertEquals(value, retrieved);
                    } catch (Exception e) {
                        fail("Concurrent operation failed: " + e.getMessage());
                    }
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

        // Then - verify all operations completed successfully
        for (int i = 0; i < threadCount; i++) {
            for (int j = 0; j < operationsPerThread; j++) {
                String key = "concurrent.key." + i + "." + j;
                String expectedValue = "concurrent.value." + i + "." + j;
                String actualValue = credentialManager.retrieveCredential(key);
                assertEquals(expectedValue, actualValue);
            }
        }
    }
}