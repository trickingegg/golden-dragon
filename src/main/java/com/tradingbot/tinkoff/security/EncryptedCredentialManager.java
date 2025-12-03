package com.tradingbot.tinkoff.security;

import lombok.extern.slf4j.Slf4j;

import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.*;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.KeySpec;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Manages encrypted storage of sensitive credentials like API tokens.
 * Implements AES-256-GCM encryption with PBKDF2 key derivation.
 */
@Slf4j
public class EncryptedCredentialManager {

    private static final String ALGORITHM = "AES";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final String KEY_DERIVATION_ALGORITHM = "PBKDF2WithHmacSHA256";
    private static final int KEY_LENGTH = 256;
    private static final int IV_LENGTH = 12; // GCM recommended IV length
    private static final int TAG_LENGTH = 16; // GCM authentication tag length
    private static final int PBKDF2_ITERATIONS = 100000;
    private static final int SALT_LENGTH = 32;

    private final Path credentialFile;
    private final Path keyStoreFile;
    private final int sessionTimeoutMinutes;
    private final AtomicReference<Instant> lastAccessTime = new AtomicReference<>();
    private final AtomicReference<char[]> masterPassword = new AtomicReference<>();
    private final AtomicReference<SecretKey> encryptionKey = new AtomicReference<>();

    public EncryptedCredentialManager() {
        this(System.getProperty("user.home") + "/.golden-dragon", 30);
    }

    public EncryptedCredentialManager(String configDirectory, int sessionTimeoutMinutes) {
        this.sessionTimeoutMinutes = sessionTimeoutMinutes;
        this.credentialFile = Paths.get(configDirectory, "credentials.enc");
        this.keyStoreFile = Paths.get(configDirectory, "keystore.jceks");

        try {
            Files.createDirectories(credentialFile.getParent());
        } catch (IOException e) {
            log.error("Failed to create config directory: {}", configDirectory, e);
            throw new SecurityException("Cannot initialize credential manager", e);
        }
    }

    /**
     * Initialize the credential manager with a master password.
     */
    public synchronized void initialize(char[] masterPassword) throws SecurityException {
        if (this.masterPassword.get() != null) {
            log.warn("Credential manager already initialized");
            return;
        }

        try {
            // Derive encryption key from master password
            SecretKey key = deriveKey(masterPassword);

            this.masterPassword.set(masterPassword);
            this.encryptionKey.set(key);
            this.lastAccessTime.set(Instant.now());

            log.info("Credential manager initialized successfully");

        } catch (Exception e) {
            // Clear the password on error
            Arrays.fill(masterPassword, '\0');
            log.error("Failed to initialize credential manager", e);
            throw new SecurityException("Failed to initialize credential manager", e);
        }
    }

    /**
     * Check if the manager is locked (session expired).
     */
    public boolean isLocked() {
        if (lastAccessTime.get() == null || encryptionKey.get() == null) {
            return true;
        }

        Instant lastAccess = lastAccessTime.get();
        Instant now = Instant.now();
        long minutesSinceAccess = ChronoUnit.MINUTES.between(lastAccess, now);

        return minutesSinceAccess >= sessionTimeoutMinutes;
    }

    /**
     * Unlock the credential manager with the master password.
     */
    public synchronized boolean unlock(char[] masterPassword) {
        try {
            if (isKeyStoreValid(masterPassword)) {
                SecretKey key = deriveKey(masterPassword);
                this.masterPassword.set(masterPassword);
                this.encryptionKey.set(key);
                this.lastAccessTime.set(Instant.now());
                log.info("Credential manager unlocked successfully");
                return true;
            }
        } catch (Exception e) {
            log.error("Failed to unlock credential manager", e);
        } finally {
            // Don't clear the password here as it might be used for validation
        }
        return false;
    }

    /**
     * Lock the credential manager immediately.
     */
    public synchronized void lock() {
        if (encryptionKey.get() != null) {
            try {
                // Clear sensitive data
                SecretKey key = encryptionKey.get();
                char[] password = masterPassword.get();

                encryptionKey.set(null);
                masterPassword.set(null);
                lastAccessTime.set(null);

                // Clear key material
                if (key != null) {
                    Arrays.fill(key.getEncoded(), (byte) 0);
                }
                if (password != null) {
                    Arrays.fill(password, '\0');
                }

                log.info("Credential manager locked");
            } catch (Exception e) {
                log.error("Error while locking credential manager", e);
            }
        }
    }

    /**
     * Store a credential securely.
     */
    public synchronized void storeCredential(String key, String value) throws SecurityException {
        checkUnlocked();
        updateLastAccess();

        try {
            String encryptedValue = encrypt(value);
            storeEncryptedEntry(key, encryptedValue);
            log.info("Credential stored successfully for key: {}", maskKey(key));
        } catch (Exception e) {
            log.error("Failed to store credential for key: {}", maskKey(key), e);
            throw new SecurityException("Failed to store credential", e);
        }
    }

    /**
     * Retrieve a credential securely.
     */
    public synchronized String retrieveCredential(String key) throws SecurityException {
        checkUnlocked();
        updateLastAccess();

        try {
            String encryptedValue = retrieveEncryptedEntry(key);
            if (encryptedValue == null) {
                return null;
            }

            String decryptedValue = decrypt(encryptedValue);
            log.debug("Credential retrieved successfully for key: {}", maskKey(key));
            return decryptedValue;
        } catch (Exception e) {
            log.error("Failed to retrieve credential for key: {}", maskKey(key), e);
            throw new SecurityException("Failed to retrieve credential", e);
        }
    }

    /**
     * Delete a credential.
     */
    public synchronized void deleteCredential(String key) throws SecurityException {
        checkUnlocked();
        updateLastAccess();

        try {
            deleteEncryptedEntry(key);
            log.info("Credential deleted for key: {}", maskKey(key));
        } catch (Exception e) {
            log.error("Failed to delete credential for key: {}", maskKey(key), e);
            throw new SecurityException("Failed to delete credential", e);
        }
    }

    /**
     * Check if a credential exists.
     */
    public synchronized boolean hasCredential(String key) throws SecurityException {
        checkUnlocked();
        updateLastAccess();

        try {
            return hasEncryptedEntry(key);
        } catch (Exception e) {
            log.error("Failed to check credential existence for key: {}", maskKey(key), e);
            return false;
        }
    }

    private void checkUnlocked() throws SecurityException {
        if (isLocked()) {
            throw new SecurityException("Credential manager is locked. Please unlock first.");
        }
    }

    private void updateLastAccess() {
        lastAccessTime.set(Instant.now());
    }

    private SecretKey deriveKey(char[] password) throws NoSuchAlgorithmException, InvalidKeySpecException {
        byte[] salt = generateSalt();
        KeySpec spec = new PBEKeySpec(password, salt, PBKDF2_ITERATIONS, KEY_LENGTH);
        SecretKey tmp = SecretKeyFactory.getInstance(KEY_DERIVATION_ALGORITHM).generateSecret(spec);
        return new SecretKeySpec(tmp.getEncoded(), ALGORITHM);
    }

    private byte[] generateSalt() {
        byte[] salt = new byte[SALT_LENGTH];
        new SecureRandom().nextBytes(salt);
        return salt;
    }

    private String encrypt(String plaintext) throws Exception {
        SecretKey key = encryptionKey.get();
        byte[] salt = generateSalt();

        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        byte[] iv = new byte[IV_LENGTH];
        new SecureRandom().nextBytes(iv);
        GCMParameterSpec parameterSpec = new GCMParameterSpec(TAG_LENGTH * 8, iv);
        cipher.init(Cipher.ENCRYPT_MODE, key, parameterSpec);

        byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));

        // Combine salt + IV + ciphertext for storage
        byte[] combined = new byte[salt.length + iv.length + ciphertext.length];
        System.arraycopy(salt, 0, combined, 0, salt.length);
        System.arraycopy(iv, 0, combined, salt.length, iv.length);
        System.arraycopy(ciphertext, 0, combined, salt.length + iv.length, ciphertext.length);

        return Base64.getEncoder().encodeToString(combined);
    }

    private String decrypt(String encryptedData) throws Exception {
        SecretKey key = encryptionKey.get();
        byte[] combined = Base64.getDecoder().decode(encryptedData);

        // Extract salt, IV, and ciphertext
        byte[] salt = Arrays.copyOfRange(combined, 0, SALT_LENGTH);
        byte[] iv = Arrays.copyOfRange(combined, SALT_LENGTH, SALT_LENGTH + IV_LENGTH);
        byte[] ciphertext = Arrays.copyOfRange(combined, SALT_LENGTH + IV_LENGTH, combined.length);

        // Derive the same key using the stored salt
        KeySpec spec = new PBEKeySpec(masterPassword.get(), salt, PBKDF2_ITERATIONS, KEY_LENGTH);
        SecretKey tmp = SecretKeyFactory.getInstance(KEY_DERIVATION_ALGORITHM).generateSecret(spec);
        SecretKey derivedKey = new SecretKeySpec(tmp.getEncoded(), ALGORITHM);

        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        GCMParameterSpec parameterSpec = new GCMParameterSpec(TAG_LENGTH * 8, iv);
        cipher.init(Cipher.DECRYPT_MODE, derivedKey, parameterSpec);

        byte[] plaintext = cipher.doFinal(ciphertext);
        return new String(plaintext, StandardCharsets.UTF_8);
    }

    private void storeEncryptedEntry(String key, String encryptedValue) throws IOException {
        // Simple file-based storage for now
        // In production, this should use a more sophisticated approach
        PropertiesFileStorage storage = new PropertiesFileStorage(credentialFile);
        storage.setProperty(key, encryptedValue);
        storage.save();
    }

    private String retrieveEncryptedEntry(String key) throws IOException {
        PropertiesFileStorage storage = new PropertiesFileStorage(credentialFile);
        return storage.getProperty(key);
    }

    private void deleteEncryptedEntry(String key) throws IOException {
        PropertiesFileStorage storage = new PropertiesFileStorage(credentialFile);
        storage.removeProperty(key);
        storage.save();
    }

    private boolean hasEncryptedEntry(String key) throws IOException {
        PropertiesFileStorage storage = new PropertiesFileStorage(credentialFile);
        return storage.hasProperty(key);
    }

    private boolean isKeyStoreValid(char[] password) {
        // For now, we'll consider any password valid if the credential file exists
        // In production, this should validate against the actual keystore
        return Files.exists(credentialFile) || password != null && password.length > 0;
    }

    private String maskKey(String key) {
        if (key == null || key.length() <= 4) {
            return "****";
        }
        return key.substring(0, 2) + "****" + key.substring(key.length() - 2);
    }

    /**
     * Simple properties file storage implementation for encrypted credentials.
     */
    private static class PropertiesFileStorage {
        private final Path filePath;
        private final java.util.Properties properties;

        public PropertiesFileStorage(Path filePath) throws IOException {
            this.filePath = filePath;
            this.properties = new java.util.Properties();

            if (Files.exists(filePath)) {
                try (InputStream input = Files.newInputStream(filePath)) {
                    properties.load(input);
                }
            }
        }

        public void setProperty(String key, String value) {
            properties.setProperty(key, value);
        }

        public String getProperty(String key) {
            return properties.getProperty(key);
        }

        public void removeProperty(String key) {
            properties.remove(key);
        }

        public boolean hasProperty(String key) {
            return properties.containsKey(key);
        }

        public void save() throws IOException {
            try (OutputStream output = Files.newOutputStream(filePath)) {
                properties.store(output, "Encrypted credentials - do not edit manually");
            }
        }
    }
}