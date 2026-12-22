package com.salespipeline.app;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;

import androidx.annotation.Nullable;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/** Talks to the auth-api function. Every call waits for the server, so run it on {@link #BACKGROUND}. */
final class AuthApi {

    static final Executor BACKGROUND = Executors.newCachedThreadPool();

    private static final int CONNECT_TIMEOUT_MS = 15_000;
    private static final int READ_TIMEOUT_MS = 30_000;

    Captcha captcha() throws AuthException {
        JSONObject reply = post("captcha", new JSONObject(), null);
        try {
            byte[] png = Base64.decode(reply.getString("image"), Base64.DEFAULT);
            Bitmap picture = BitmapFactory.decodeByteArray(png, 0, png.length);
            if (picture == null) throw new AuthException(Problem.UNEXPECTED);
            return new Captcha(reply.getString("id"), picture, reply.getInt("expiresInSeconds"));
        } catch (JSONException | IllegalArgumentException e) {
            throw new AuthException(Problem.UNEXPECTED);
        }
    }

    Session signIn(String email, String password, String captchaId, String captchaAnswer) throws AuthException {
        return session(post("login", form(email, password, captchaId, captchaAnswer), null));
    }

    Session signUp(String email, String password, String captchaId, String captchaAnswer) throws AuthException {
        return session(post("signup", form(email, password, captchaId, captchaAnswer), null));
    }

    Session refresh(String refreshToken) throws AuthException {
        return session(post("refresh", new JSONObject(Map.of("refreshToken", refreshToken)), null));
    }

    void signOut(String accessToken) throws AuthException {
        post("logout", new JSONObject(), accessToken);
    }

    private static JSONObject form(String email, String password, String captchaId, String captchaAnswer) {
        return new JSONObject(Map.of(
                "email", email,
                "password", password,
                "captchaId", captchaId,
                "captchaAnswer", captchaAnswer));
    }

    private static Session session(JSONObject reply) throws AuthException {
        try {
            return new Session(reply);
        } catch (JSONException e) {
            throw new AuthException(Problem.UNEXPECTED);
        }
    }

    private static JSONObject post(String path, JSONObject body, @Nullable String accessToken) throws AuthException {
        try {
            URL url = new URL(BuildConfig.AUTH_API_URL + "/" + path);
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            try {
                byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
                connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
                connection.setReadTimeout(READ_TIMEOUT_MS);
                connection.setInstanceFollowRedirects(false);
                connection.setRequestMethod("POST");
                connection.setRequestProperty("Content-Type", "application/json");
                if (accessToken != null) connection.setRequestProperty("Authorization", "Bearer " + accessToken);
                connection.setDoOutput(true);
                connection.setFixedLengthStreamingMode(bytes.length);
                try (OutputStream out = connection.getOutputStream()) {
                    out.write(bytes);
                }

                int status = connection.getResponseCode();
                if (status == HttpURLConnection.HTTP_NO_CONTENT) return new JSONObject();
                boolean ok = status < HttpURLConnection.HTTP_BAD_REQUEST;
                JSONObject reply = new JSONObject(readAll(ok ? connection.getInputStream() : connection.getErrorStream()));
                if (!ok) throw refusal(reply.getJSONObject("error"));
                return reply;
            } finally {
                connection.disconnect();
            }
        } catch (IOException e) {
            throw new AuthException(Problem.OFFLINE);
        } catch (JSONException e) {
            throw new AuthException(Problem.UNEXPECTED);
        }
    }

    private static String readAll(@Nullable InputStream stream) throws IOException {
        if (stream == null) return "";
        try (InputStream in = stream) {
            ByteArrayOutputStream text = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int read = in.read(buffer); read != -1; read = in.read(buffer)) text.write(buffer, 0, read);
            return text.toString("UTF-8");
        }
    }

    private static AuthException refusal(JSONObject error) throws JSONException {
        return switch (error.getString("code")) {
            case "validation_failed" -> new AuthException(fieldProblems(error.getJSONObject("fields")), 0);
            case "captcha_failed" -> new AuthException(Problem.CAPTCHA_WRONG);
            case "invalid_credentials" -> new AuthException(Problem.WRONG_CREDENTIALS);
            case "email_not_confirmed" -> new AuthException(Problem.EMAIL_UNCONFIRMED);
            case "email_taken" -> new AuthException(Problem.EMAIL_TAKEN);
            case "session_expired" -> new AuthException(Problem.SESSION_ENDED);
            case "rate_limited" -> tooManyAttempts(error.getInt("retryAfterSeconds"));
            case "busy" -> tooManyAttempts(60);
            default -> new AuthException(Problem.UNEXPECTED);
        };
    }

    private static AuthException tooManyAttempts(int retryAfterSeconds) {
        int minutes = (retryAfterSeconds + 59) / 60;
        return new AuthException(EnumSet.of(Problem.TOO_MANY_ATTEMPTS), minutes);
    }

    private static EnumSet<Problem> fieldProblems(JSONObject fields) {
        EnumSet<Problem> problems = EnumSet.noneOf(Problem.class);
        if (fields.has("email")) problems.add(Problem.EMAIL_INVALID);
        if (fields.has("password")) {
            problems.add("required".equals(fields.opt("password")) ? Problem.PASSWORD_MISSING : Problem.PASSWORD_WEAK);
        }
        if (fields.has("captcha")) problems.add(Problem.CAPTCHA_MISSING);
        return problems;
    }
}
