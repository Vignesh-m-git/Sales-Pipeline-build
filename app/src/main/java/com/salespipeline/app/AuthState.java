package com.salespipeline.app;

import androidx.annotation.Nullable;

import java.util.EnumSet;

/** What the sign-in screen shows. Every change is made to a copy, which then replaces the old one. */
final class AuthState {

    boolean creatingAccount;
    boolean sending;
    boolean loadingCaptcha;
    @Nullable Captcha captcha;
    EnumSet<Problem> problems = EnumSet.noneOf(Problem.class);
    int retryAfterMinutes;
    boolean signedIn;

    AuthState copy() {
        AuthState copy = new AuthState();
        copy.creatingAccount = creatingAccount;
        copy.sending = sending;
        copy.loadingCaptcha = loadingCaptcha;
        copy.captcha = captcha;
        copy.problems = EnumSet.copyOf(problems);
        copy.retryAfterMinutes = retryAfterMinutes;
        copy.signedIn = signedIn;
        return copy;
    }
}
