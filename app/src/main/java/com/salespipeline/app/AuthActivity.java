package com.salespipeline.app;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.textfield.TextInputLayout;
import com.salespipeline.app.databinding.ActivityAuthBinding;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;

/** Signs people in, or creates an account for them. */
public final class AuthActivity extends AppCompatActivity {

    private static final String SESSION_ENDED = "session_ended";

    private final OnBackPressedCallback backToSignIn = new OnBackPressedCallback(false) {
        @Override
        public void handleOnBackPressed() {
            model.switchMode();
        }
    };
    private ActivityAuthBinding views;
    private AuthViewModel model;
    private Map<PasswordRules.Rule, TextView> ruleViews;
    @Nullable private Captcha shownCaptcha;
    private boolean wasSending;

    /** Opens the sign-in screen. {@code sessionEnded} explains why someone has to sign in again. */
    static Intent intent(Context context, boolean sessionEnded) {
        return new Intent(context, AuthActivity.class).putExtra(SESSION_ENDED, sessionEnded);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        views = ActivityAuthBinding.inflate(getLayoutInflater());
        setContentView(views.getRoot());
        ScreenEdges.avoid(views.getRoot());
        ViewCompat.setAccessibilityHeading(views.title, true);
        ruleViews = Map.of(
                PasswordRules.Rule.LENGTH, views.ruleLength,
                PasswordRules.Rule.LETTERS, views.ruleLetters,
                PasswordRules.Rule.NUMBER, views.ruleNumber,
                PasswordRules.Rule.SYMBOL, views.ruleSymbol,
                PasswordRules.Rule.GUESSABLE, views.ruleGuessable);

        model = new ViewModelProvider(this).get(AuthViewModel.class);
        if (savedInstanceState == null && getIntent().getBooleanExtra(SESSION_ENDED, false)) {
            model.showSessionEnded();
        }

        views.captchaAnswer.setOnEditorActionListener((view, action, event) -> {
            submit();
            return false; // Lets the keyboard close itself.
        });
        views.newCaptcha.setOnClickListener(view -> model.replaceCaptcha());
        views.submit.setOnClickListener(view -> submit());
        views.switchMode.setOnClickListener(view -> model.switchMode());
        getOnBackPressedDispatcher().addCallback(this, backToSignIn);
        model.state().observe(this, this::show);
    }

    @Override
    protected void onPostCreate(@Nullable Bundle savedInstanceState) {
        super.onPostCreate(savedInstanceState);
        // By now Android has refilled the form after the phone was turned, which isn't an edit.
        showPasswordRules();
        onEdit(views.email, Problem.EMAIL_INVALID);
        onEdit(views.password, Problem.PASSWORD_MISSING, Problem.PASSWORD_WEAK);
        onEdit(views.repeatedPassword, Problem.PASSWORDS_DIFFER);
        onEdit(views.captchaAnswer, Problem.CAPTCHA_MISSING, Problem.CAPTCHA_WRONG);
    }

    @Override
    protected void onStart() {
        super.onStart();
        model.replaceExpiredCaptcha();
    }

    private void submit() {
        model.submit(
                textOf(views.email),
                textOf(views.password),
                textOf(views.repeatedPassword),
                textOf(views.captchaAnswer).trim());
        focusFirstError();
    }

    private void show(AuthState state) {
        if (state.signedIn) {
            startActivity(new Intent(this, MainActivity.class));
            finish();
            return;
        }
        boolean creating = state.creatingAccount;
        views.title.setText(creating ? R.string.create_account_title : R.string.sign_in_title);
        views.password.setAutofillHints(creating ? "newPassword" : View.AUTOFILL_HINT_PASSWORD);
        views.passwordRules.setVisibility(creating ? View.VISIBLE : View.GONE);
        views.repeatedPasswordField.setVisibility(creating ? View.VISIBLE : View.GONE);
        views.switchMode.setText(creating ? R.string.switch_to_sign_in : R.string.switch_to_create_account);
        views.switchMode.setEnabled(!state.sending);
        backToSignIn.setEnabled(creating && !state.sending);
        if (state.sending) {
            views.submit.setText(creating ? R.string.creating_account : R.string.signing_in);
        } else {
            views.submit.setText(creating ? R.string.create_account : R.string.sign_in);
        }
        views.submit.setEnabled(!state.sending && state.captcha != null);

        showCaptcha(state);
        showProblems(state);
        if (wasSending && !state.sending) focusFirstError();
        wasSending = state.sending;
    }

    private void showCaptcha(AuthState state) {
        // An answer belongs to one picture, so it goes when the picture does.
        if (shownCaptcha != null && shownCaptcha != state.captcha) views.captchaAnswer.setText(null);
        shownCaptcha = state.captcha;

        views.captchaPicture.setImageBitmap(state.captcha == null ? null : state.captcha.picture);
        views.captchaPicture.setVisibility(state.captcha == null ? View.INVISIBLE : View.VISIBLE);
        views.captchaLoading.setVisibility(state.loadingCaptcha ? View.VISIBLE : View.GONE);
        boolean unavailable = state.captcha == null && !state.loadingCaptcha;
        views.captchaUnavailable.setVisibility(unavailable ? View.VISIBLE : View.GONE);
        views.newCaptcha.setEnabled(!state.loadingCaptcha && !state.sending);
    }

    private void showProblems(AuthState state) {
        showError(views.emailField, inWords(state, Problem.EMAIL_INVALID));
        showError(views.passwordField, inWords(state, Problem.PASSWORD_MISSING, Problem.PASSWORD_WEAK));
        showError(views.repeatedPasswordField, inWords(state, Problem.PASSWORDS_DIFFER));
        showError(views.captchaField, inWords(state, Problem.CAPTCHA_MISSING, Problem.CAPTCHA_WRONG));

        String message = inWords(state,
                Problem.WRONG_CREDENTIALS, Problem.EMAIL_UNCONFIRMED, Problem.EMAIL_TAKEN,
                Problem.TOO_MANY_ATTEMPTS, Problem.SESSION_ENDED, Problem.OFFLINE, Problem.UNEXPECTED);
        views.message.setText(message);
        views.message.setVisibility(message == null ? View.GONE : View.VISIBLE);
    }

    private static void showError(TextInputLayout field, @Nullable String error) {
        field.setError(error);
        field.setErrorEnabled(error != null); // Without this, the space for the error stays.
    }

    /** Describes whichever of these problems there are, or returns null when there are none. */
    @Nullable
    private String inWords(AuthState state, Problem... problems) {
        StringJoiner words = new StringJoiner("\n");
        for (Problem problem : problems) {
            if (state.problems.contains(problem)) words.add(inWords(problem, state.retryAfterMinutes));
        }
        return words.length() == 0 ? null : words.toString();
    }

    private String inWords(Problem problem, int retryAfterMinutes) {
        return switch (problem) {
            case EMAIL_INVALID -> getString(R.string.email_invalid);
            case PASSWORD_MISSING -> getString(R.string.password_missing);
            case PASSWORD_WEAK -> getString(R.string.password_weak);
            case PASSWORDS_DIFFER -> getString(R.string.passwords_differ);
            case CAPTCHA_MISSING -> getString(R.string.captcha_missing);
            case CAPTCHA_WRONG -> getString(R.string.captcha_wrong);
            case WRONG_CREDENTIALS -> getString(R.string.wrong_credentials);
            case EMAIL_UNCONFIRMED -> getString(R.string.email_unconfirmed);
            case EMAIL_TAKEN -> getString(R.string.email_taken);
            case TOO_MANY_ATTEMPTS -> getResources().getQuantityString(
                    R.plurals.too_many_attempts, retryAfterMinutes, retryAfterMinutes);
            case SESSION_ENDED -> getString(R.string.session_ended);
            case OFFLINE -> getString(R.string.offline);
            case UNEXPECTED -> getString(R.string.unexpected);
        };
    }

    private void focusFirstError() {
        for (TextInputLayout field : List.of(
                views.emailField, views.passwordField, views.repeatedPasswordField, views.captchaField)) {
            if (field.getError() != null) {
                field.requestFocus();
                return;
            }
        }
    }

    private void showPasswordRules() {
        String password = textOf(views.password);
        Set<PasswordRules.Rule> broken = PasswordRules.broken(password, textOf(views.email));
        ruleViews.forEach((rule, view) -> {
            boolean met = !password.isEmpty() && !broken.contains(rule);
            view.setCompoundDrawablesRelativeWithIntrinsicBounds(
                    met ? R.drawable.ic_rule_met : R.drawable.ic_rule_unmet, 0, 0, 0);
            ViewCompat.setStateDescription(view, getString(met ? R.string.rule_met : R.string.rule_unmet));
        });
    }

    private void onEdit(TextView field, Problem... problemsOfField) {
        field.addTextChangedListener(new TextWatcher() {
            @Override
            public void afterTextChanged(Editable text) {
                showPasswordRules();
                if (text.length() > 0) model.forget(problemsOfField);
            }

            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {}
        });
    }

    private static String textOf(TextView field) {
        return field.getText().toString();
    }
}
