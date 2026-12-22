package com.salespipeline.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import androidx.annotation.Nullable;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.KeyStoreException;
import java.security.ProviderException;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Keeps the session on the phone, encrypted with a key that the Android Keystore never gives out. */
final class SessionStore {

    private static final String KEYSTORE = "AndroidKeyStore";
    private static final String KEY_NAME = "session";
    private static final String ENTRY = "session";
    private static final String CIPHER = "AES/GCM/NoPadding";
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SharedPreferences preferences;

    SessionStore(Context context) {
        preferences = context.getSharedPreferences("session", Context.MODE_PRIVATE);
    }

    void save(Session session) throws GeneralSecurityException {
        try {
            Cipher cipher = Cipher.getInstance(CIPHER);
            cipher.init(Cipher.ENCRYPT_MODE, key());
            byte[] sealed = cipher.doFinal(session.toJson().toString().getBytes(StandardCharsets.UTF_8));
            byte[] stored = ByteBuffer.allocate(IV_BYTES + sealed.length)
                    .put(cipher.getIV())
                    .put(sealed)
                    .array();
            preferences.edit().putString(ENTRY, Base64.encodeToString(stored, Base64.NO_WRAP)).apply();
        } catch (ProviderException e) {
            throw new GeneralSecurityException(e);
        }
    }

    /** Returns null when nobody is signed in. */
    @Nullable
    Session load() {
        String stored = preferences.getString(ENTRY, null);
        if (stored == null) return null;
        try {
            byte[] bytes = Base64.decode(stored, Base64.NO_WRAP);
            Cipher cipher = Cipher.getInstance(CIPHER);
            cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES));
            byte[] json = cipher.doFinal(bytes, IV_BYTES, bytes.length - IV_BYTES);
            return new Session(new JSONObject(new String(json, StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException | ProviderException | IllegalArgumentException | JSONException e) {
            // Unreadable, for example because the phone's keys were reset. Signing in again fixes it.
            clear();
            return null;
        }
    }

    void clear() {
        preferences.edit().clear().apply();
    }

    private static SecretKey key() throws GeneralSecurityException {
        KeyStore keyStore = KeyStore.getInstance(KEYSTORE);
        try {
            keyStore.load(null);
        } catch (IOException e) {
            throw new KeyStoreException(e);
        }
        SecretKey existing = (SecretKey) keyStore.getKey(KEY_NAME, null);
        if (existing != null) return existing;

        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE);
        generator.init(new KeyGenParameterSpec.Builder(
                KEY_NAME, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build());
        return generator.generateKey();
    }
}
