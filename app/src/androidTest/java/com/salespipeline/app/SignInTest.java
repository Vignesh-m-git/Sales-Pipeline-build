package com.salespipeline.app;

import static androidx.test.espresso.Espresso.closeSoftKeyboard;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.hasDescendant;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.isEnabled;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.util.Base64;
import android.view.View;

import androidx.annotation.StringRes;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.hamcrest.Matcher;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Uses the app the way a person would. It needs the local server from supabase/functions/tests, where
 * every captcha has the same answer.
 */
@RunWith(AndroidJUnit4.class)
public class SignInTest {

    private static final String PASSWORD = "Blue-Kite92-Rain";
    private static final String CAPTCHA_ANSWER = "ACE47";

    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final String email = "asha" + System.nanoTime() + "@example.com";

    @Before
    public void startSignedOut() {
        new SessionStore(context).clear();
    }

    @Test
    public void createAccountThenSignOutAndBackIn() {
        openApp();
        screenshot("sign-in");
        tap(R.id.switch_mode);
        fill(email, "password123", "password123", CAPTCHA_ANSWER);
        tap(R.id.submit);
        waitFor(withId(R.id.password_field), showsText(R.string.password_weak));
        screenshot("weak-password");

        fill(email, PASSWORD, "Blue-Kite92-Rian", CAPTCHA_ANSWER);
        tap(R.id.submit);
        waitFor(withId(R.id.repeated_password_field), showsText(R.string.passwords_differ));

        fill(email, PASSWORD, PASSWORD, CAPTCHA_ANSWER);
        screenshot("strong-password");
        tap(R.id.submit);
        waitFor(withId(R.id.account_email), withText(email));
        screenshot("signed-in");

        openApp();
        waitFor(withId(R.id.account_email), withText(email));
        tapWithoutScrolling(R.id.sign_out);
        waitFor(withId(R.id.title), withText(R.string.sign_in_title));

        fill(email, "Not-The-One-77", null, CAPTCHA_ANSWER);
        tap(R.id.submit);
        waitFor(withId(R.id.message), withText(R.string.wrong_credentials));
        screenshot("wrong-password");

        fill(email, PASSWORD, null, CAPTCHA_ANSWER);
        tap(R.id.submit);
        waitFor(withId(R.id.account_email), withText(email));
    }

    @Test
    public void wrongCaptchaBringsANewPicture() {
        openApp();
        fill(email, PASSWORD, null, "XXXXX");
        tap(R.id.submit);
        waitFor(withId(R.id.captcha_field), showsText(R.string.captcha_wrong));
        waitFor(withId(R.id.captcha_answer), withText(""));
        waitFor(withId(R.id.submit), isEnabled());
        screenshot("wrong-captcha");
    }

    @Test
    public void emptyFormExplainsEveryField() {
        openApp();
        tap(R.id.submit);
        waitFor(withId(R.id.email_field), showsText(R.string.email_invalid));
        waitFor(withId(R.id.password_field), showsText(R.string.password_missing));
        waitFor(withId(R.id.captcha_field), showsText(R.string.captcha_missing));
    }

    @Test
    public void turningThePhoneKeepsTheFormAndItsErrors() {
        try (ActivityScenario<AuthActivity> screen = ActivityScenario.launch(AuthActivity.class)) {
            waitFor(withId(R.id.captcha_picture), isDisplayed());
            tap(R.id.switch_mode);
            fill(email, PASSWORD, "Blue-Kite92-Rian", CAPTCHA_ANSWER);
            tap(R.id.submit);
            waitFor(withId(R.id.repeated_password_field), showsText(R.string.passwords_differ));

            screen.recreate();
            waitFor(withId(R.id.title), withText(R.string.create_account_title));
            waitFor(withId(R.id.repeated_password_field), showsText(R.string.passwords_differ));
            waitFor(withId(R.id.email), withText(email));
            waitFor(withId(R.id.captcha_answer), withText(CAPTCHA_ANSWER));

            type(R.id.repeated_password, PASSWORD);
            closeSoftKeyboard();
            tap(R.id.submit);
            waitFor(withId(R.id.account_email), withText(email));
        }
    }

    @Test
    public void storedSessionIsEncrypted() throws Exception {
        AuthApi api = new AuthApi();
        Session session = api.signUp(email, PASSWORD, api.captcha().id, CAPTCHA_ANSWER);
        SessionStore store = new SessionStore(context);
        store.save(session);

        Session loaded = store.load();
        assertNotNull(loaded);
        assertTrue(loaded.refreshToken.equals(session.refreshToken) && loaded.email.equals(email));
        for (Object stored : context.getSharedPreferences("session", Context.MODE_PRIVATE).getAll().values()) {
            String text = new String(Base64.decode(stored.toString(), Base64.NO_WRAP), StandardCharsets.ISO_8859_1);
            assertFalse(text.contains(session.refreshToken) || text.contains(email));
        }
    }

    @Test
    public void damagedSessionMeansSigningInAgain() {
        context.getSharedPreferences("session", Context.MODE_PRIVATE)
                .edit().putString("session", "bm90IGEgcmVhbCBzZXNzaW9u").commit();
        openApp();
        waitFor(withId(R.id.title), withText(R.string.sign_in_title));
    }

    @Test
    public void darkMode() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() ->
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES));
        try {
            openApp();
            tap(R.id.switch_mode);
            fill(email, "Blue-Kite", "", "");
            screenshot("dark-mode");
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() ->
                    AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM));
        }
    }

    /** Opens the app from its icon. If nobody is signed in, waits until the captcha has arrived. */
    private void openApp() {
        ActivityScenario.launch(MainActivity.class);
        if (new SessionStore(context).load() == null) waitFor(withId(R.id.captcha_picture), isDisplayed());
    }

    private void fill(String email, String password, String repeatedPassword, String captchaAnswer) {
        waitFor(withId(R.id.submit), isEnabled());
        type(R.id.email, email);
        type(R.id.password, password);
        if (repeatedPassword != null) type(R.id.repeated_password, repeatedPassword);
        type(R.id.captcha_answer, captchaAnswer);
        closeSoftKeyboard();
    }

    private static void type(int field, String text) {
        onView(withId(field)).perform(scrollTo(), replaceText(text));
    }

    private static void tap(int button) {
        waitFor(withId(button), isEnabled());
        onView(withId(button)).perform(scrollTo(), click());
    }

    private static void tapWithoutScrolling(int button) {
        onView(withId(button)).perform(click());
    }

    private Matcher<View> showsText(@StringRes int text) {
        return hasDescendant(allOf(withText(text), isDisplayed()));
    }

    /** Checks a view again and again until it is right, because replies arrive in the background. */
    private static void waitFor(Matcher<View> view, Matcher<View> condition) {
        long giveUpAt = SystemClock.uptimeMillis() + 20_000;
        while (true) {
            try {
                onView(view).check(matches(condition));
                return;
            } catch (RuntimeException | AssertionError e) {
                if (SystemClock.uptimeMillis() > giveUpAt) throw e;
                SystemClock.sleep(100);
            }
        }
    }

    /** Saves a picture of the screen where the Android Gradle plugin collects them. */
    private static void screenshot(String name) {
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        SystemClock.sleep(500); // Lets ripples and sliding labels finish.
        String folder = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir");
        if (folder == null) return;
        Bitmap picture = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
        try (FileOutputStream file = new FileOutputStream(new File(folder, name + ".png"))) {
            picture.compress(Bitmap.CompressFormat.PNG, 100, file);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }
}
