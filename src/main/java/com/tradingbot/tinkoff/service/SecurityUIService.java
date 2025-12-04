package com.tradingbot.tinkoff.service;

import com.tradingbot.tinkoff.security.EncryptedCredentialManager;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;

/**
 * Manages master password dialog, credential manager UI interactions,
 * security status updates, and authentication workflow orchestration.
 */
@Slf4j
public class SecurityUIService {

    private static final Logger logger = LoggerFactory.getLogger(SecurityUIService.class);

    private final ApiServiceManager apiServiceManager;
    private final EncryptedCredentialManager credentialManager;
    private final SecurityUICallback uiCallback;

    public SecurityUIService(ApiServiceManager apiServiceManager, EncryptedCredentialManager credentialManager,
                           SecurityUICallback uiCallback) {
        this.apiServiceManager = apiServiceManager;
        this.credentialManager = credentialManager;
        this.uiCallback = uiCallback;
    }

    /**
     * Initialize credential manager with master password workflow
     */
    public boolean initializeCredentialManager(String apiToken) {
        try {
            // Show master password dialog before API connection
            MasterPasswordResult result = uiCallback.showMasterPasswordDialog();

            if (result == null) {
                uiCallback.showSecurityDialog("Ошибка", "Мастер-пароль не введен");
                return false;
            }

            boolean success = false;

            if (result.isUnlock()) {
                // Try to unlock with existing password
                success = attemptUnlock(result.getPassword());
                if (!success) {
                    uiCallback.showSecurityDialog("Ошибка", "Неверный мастер-пароль");
                    return false;
                }
            } else {
                // Create new master password
                success = createNewMasterPassword(result.getPassword());
                if (!success) {
                    uiCallback.showSecurityDialog("Ошибка", "Не удалось создать новый мастер-пароль");
                    return false;
                }
            }

            // Store the API token securely
            credentialManager.storeCredential("tinkoff.api.token", apiToken);

            uiCallback.log("🔒 Токен API сохранен безопасно");
            return true;

        } catch (Exception e) {
            logger.error("Failed to initialize credential manager", e);
            uiCallback.showSecurityDialog("Критическая ошибка", "Не удалось инициализировать менеджер учетных данных: " + e.getMessage());
            return false;
        }
    }

    /**
     * Attempts to unlock the credential manager with the provided password
     */
    public boolean attemptUnlock(char[] password) {
        try {
            boolean unlocked = credentialManager.unlock(password);
            if (unlocked) {
                uiCallback.log("🔒 Менеджер учетных данных успешно разблокирован");
                uiCallback.updateSecurityStatus();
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
    public boolean createNewMasterPassword(char[] password) {
        try {
            credentialManager.initialize(password);
            uiCallback.log("✅ Новый мастер-пароль успешно создан");
            uiCallback.updateSecurityStatus();
            return true;
        } catch (Exception e) {
            logger.error("Failed to create new master password", e);
            return false;
        }
    }

    /**
     * Handle manage security button click
     */
    public void handleManageSecurity() {
        uiCallback.showSecurityDialog("Управление безопасностью",
                "Здесь можно настроить параметры безопасности:\n\n" +
                "• Изменить мастер-пароль\n" +
                "• Управлить сохраненными токенами\n" +
                "• Настроить автоматическую блокировку\n" +
                "• Просмотреть журнал безопасности");
    }

    /**
     * Get current security status
     */
    public SecurityStatus getSecurityStatus() {
        try {
            if (credentialManager != null && !credentialManager.isLocked()) {
                return new SecurityStatus("🔒 Безопасность: Активна", "#2e7d32", "Активна");
            } else {
                return new SecurityStatus("🔓 Безопасность: Заблокирована", "#c62828", "Заблокирована");
            }
        } catch (Exception e) {
            logger.error("Error getting security status", e);
            return new SecurityStatus("⚠️ Безопасность: Ошибка", "#f57c00", "Ошибка");
        }
    }

    /**
     * Lock the credential manager
     */
    public void lockCredentials() {
        try {
            if (credentialManager != null) {
                credentialManager.lock();
                uiCallback.updateSecurityStatus();
                uiCallback.log("🔒 Менеджер учетных данных заблокирован");
            }
        } catch (Exception e) {
            logger.error("Error locking credential manager", e);
            uiCallback.log("❌ Ошибка блокировки менеджера учетных данных");
        }
    }

    /**
     * Check if credentials are locked
     */
    public boolean isCredentialsLocked() {
        return credentialManager != null && credentialManager.isLocked();
    }

    /**
     * Callback interface for UI interactions
     */
    public interface SecurityUICallback {
        MasterPasswordResult showMasterPasswordDialog();
        void showSecurityDialog(String title, String message);
        void log(String message);
        void updateSecurityStatus();
    }

    /**
     * Result class for master password dialog
     */
    public static class MasterPasswordResult {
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

    /**
     * Security status information
     */
    public static class SecurityStatus {
        private final String displayText;
        private final String color;
        private final String status;

        public SecurityStatus(String displayText, String color, String status) {
            this.displayText = displayText;
            this.color = color;
            this.status = status;
        }

        public String getDisplayText() {
            return displayText;
        }

        public String getColor() {
            return color;
        }

        public String getStatus() {
            return status;
        }
    }
}