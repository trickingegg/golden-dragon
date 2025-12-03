package com.tradingbot.tinkoff.ai;

/**
 * Exception thrown during OAuth operations
 */
public class OAuthError extends RuntimeException {

    private final int statusCode;

    public OAuthError(String message, int statusCode) {
        super(message);
        this.statusCode = statusCode;
    }

    public OAuthError(String message, Throwable cause, int statusCode) {
        super(message, cause);
        this.statusCode = statusCode;
    }

    public int getStatusCode() {
        return statusCode;
    }

    /**
     * Create OAuth error for authorization code expired
     */
    public static OAuthError authorizationCodeExpired() {
        return new OAuthError("Authorization code expired", 401);
    }

    /**
     * Create OAuth error for token exchange failure
     */
    public static OAuthError tokenExchangeFailed(String reason) {
        return new OAuthError("Token exchange failed: " + reason, 400);
    }

    /**
     * Create OAuth error for API service unavailable
     */
    public static OAuthError serviceUnavailable() {
        return new OAuthError("OAuth service temporarily unavailable", 503);
    }

    /**
     * Create OAuth error for network timeout
     */
    public static OAuthError networkTimeout() {
        return new OAuthError("Network timeout during OAuth request", 408);
    }
}