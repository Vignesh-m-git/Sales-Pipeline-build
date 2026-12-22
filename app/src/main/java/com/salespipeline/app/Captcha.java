package com.salespipeline.app;

import android.graphics.Bitmap;
import android.os.SystemClock;

/** A picture of characters to type in, which the server accepts once and only for a few minutes. */
final class Captcha {

    static final int LENGTH = 5;

    final String id;
    final Bitmap picture;
    private final long expiresAt;

    Captcha(String id, Bitmap picture, int expiresInSeconds) {
        this.id = id;
        this.picture = picture;
        this.expiresAt = SystemClock.elapsedRealtime() + expiresInSeconds * 1000L;
    }

    boolean hasExpired() {
        return SystemClock.elapsedRealtime() >= expiresAt;
    }
}
