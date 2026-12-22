package com.salespipeline.app;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import java.security.GeneralSecurityException;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/** Runs the sign-in screen. It outlives the activity when the phone is turned. */
public final class AuthViewModel extends AndroidViewModel {

    private final AuthApi api = new AuthApi();
    private final SessionStore sessions;
    private final Executor main;
    private final MutableLiveData<AuthState> state = new MutableLiveData<>(new AuthState());

    public AuthViewModel(@NonNull Application application) {
        super(application);
        sessions = new SessionStore(application);
        main = ContextCompat.getMainExecutor(application);
        loadCaptcha();
    }

    LiveData<AuthState> state() {
        return state;
    }

    void switchMode() {
        change(next -> {
            next.creatingAccount = !next.creatingAccount;
            next.problems.clear();
        });
    }

    void showSessionEnded() {
        change(next -> next.problems.add(Problem.SESSION_ENDED));
    }

    /** Drops the errors of a field that is being corrected. */
    void forget(Problem... corrected) {
        List<Problem> problems = List.of(corrected);
        if (current().problems.stream().anyMatch(problems::contains)) {
            change(next -> problems.forEach(next.problems::remove));
        }
    }

    void replaceCaptcha() {
        change(next -> next.problems.clear());
        loadCaptcha();
    }

    /** Called when the screen comes back into view, in case the picture got too old meanwhile. */
    void replaceExpiredCaptcha() {
        Captcha captcha = current().captcha;
        if (captcha != null && captcha.hasExpired() && !current().sending) loadCaptcha();
    }

    void submit(String email, String password, String repeatedPassword, String captchaAnswer) {
        AuthState now = current();
        if (now.sending || now.captcha == null) return;

        String address = EmailRules.normalise(email);
        EnumSet<Problem> problems = EnumSet.noneOf(Problem.class);
        if (address == null) problems.add(Problem.EMAIL_INVALID);
        if (password.isEmpty()) {
            problems.add(Problem.PASSWORD_MISSING);
        } else if (now.creatingAccount) {
            if (!PasswordRules.broken(password, email).isEmpty()) problems.add(Problem.PASSWORD_WEAK);
            if (!password.equals(repeatedPassword)) problems.add(Problem.PASSWORDS_DIFFER);
        }
        if (captchaAnswer.length() != Captcha.LENGTH) problems.add(Problem.CAPTCHA_MISSING);

        boolean valid = problems.isEmpty();
        change(next -> {
            next.problems = problems;
            next.sending = valid;
        });
        if (!valid) return;

        AuthApi.BACKGROUND.execute(() -> {
            try {
                Session session = now.creatingAccount
                        ? api.signUp(address, password, now.captcha.id, captchaAnswer)
                        : api.signIn(address, password, now.captcha.id, captchaAnswer);
                sessions.save(session);
                main.execute(() -> change(next -> next.signedIn = true));
            } catch (AuthException e) {
                main.execute(() -> submitFailed(e));
            } catch (GeneralSecurityException e) {
                main.execute(() -> submitFailed(new AuthException(Problem.UNEXPECTED)));
            }
        });
    }

    private void submitFailed(AuthException e) {
        change(next -> {
            next.sending = false;
            next.problems = e.problems;
            next.retryAfterMinutes = e.retryAfterMinutes;
        });
        // The server accepts each captcha only once, so the next try needs a new one.
        loadCaptcha();
    }

    private void loadCaptcha() {
        if (current().loadingCaptcha) return;
        change(next -> {
            next.loadingCaptcha = true;
            next.captcha = null;
        });
        AuthApi.BACKGROUND.execute(() -> {
            try {
                Captcha loaded = api.captcha();
                main.execute(() -> change(next -> {
                    next.loadingCaptcha = false;
                    next.captcha = loaded;
                }));
            } catch (AuthException e) {
                main.execute(() -> change(next -> {
                    next.loadingCaptcha = false;
                    next.problems.addAll(e.problems);
                    next.retryAfterMinutes = Math.max(next.retryAfterMinutes, e.retryAfterMinutes);
                }));
            }
        });
    }

    private AuthState current() {
        return Objects.requireNonNull(state.getValue());
    }

    private void change(Consumer<AuthState> edit) {
        AuthState next = current().copy();
        edit.accept(next);
        state.setValue(next);
    }
}
