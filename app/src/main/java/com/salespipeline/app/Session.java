package com.salespipeline.app;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Map;

/** The tokens of someone who is signed in. It has no toString, so they can't slip into a log. */
final class Session {

    private static final int RENEW_BEFORE_EXPIRY_SECONDS = 60;

    final String accessToken;
    final String refreshToken;
    final String email;
    /** Seconds since 1970, when the access token stops working. */
    private final long expiresAt;

    /** Reads the format that both the server and {@link #toJson} write. */
    Session(JSONObject json) throws JSONException {
        accessToken = json.getString("accessToken");
        refreshToken = json.getString("refreshToken");
        email = json.getJSONObject("user").getString("email");
        expiresAt = json.getLong("expiresAt");
    }

    JSONObject toJson() {
        return new JSONObject(Map.of(
                "accessToken", accessToken,
                "refreshToken", refreshToken,
                "user", new JSONObject(Map.of("email", email)),
                "expiresAt", expiresAt));
    }

    boolean needsRenewal() {
        return System.currentTimeMillis() / 1000 > expiresAt - RENEW_BEFORE_EXPIRY_SECONDS;
    }
}
