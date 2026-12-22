package com.salespipeline.app;

import static androidx.test.espresso.Espresso.closeSoftKeyboard;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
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
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.SystemClock;
import android.util.Base64;
import android.view.View;
import android.view.Window;

import androidx.annotation.StringRes;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;

import com.google.android.material.color.MaterialColors;

import org.hamcrest.Description;
import org.hamcrest.Matcher;
import org.hamcrest.TypeSafeMatcher;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;

/**
 * Uses the app the way a person would. It needs the local server from supabase/functions/tests, where
 * every captcha has the same answer.
 */
@RunWith(AndroidJUnit4.class)
public class SignInTest {

    private static final String PASSWORD = "Blue-Kite92-Rain";
    private static final String CAPTCHA_ANSWER = "ACE47";
    private static final int PATIENCE_MS = 20_000;

    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final AuthApi api = new AuthApi();
    private final SessionStore sessions = new SessionStore(context);
    private final String email = "asha" + System.nanoTime() + "@example.com";

    @Before
    public void startSignedOut() {
        sessions.clear();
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
        waitForFeedEmail(email);
        screenshot("signed-in");

        openApp();
        waitForFeedEmail(email);
        signOutInFeed();
        waitFor(withId(R.id.title), withText(R.string.sign_in_title));

        fill(email, "Not-The-One-77", null, CAPTCHA_ANSWER);
        tap(R.id.submit);
        waitFor(withId(R.id.message), withText(R.string.wrong_credentials));
        screenshot("wrong-password");

        fill(email, PASSWORD, null, CAPTCHA_ANSWER);
        tap(R.id.submit);
        waitForFeedEmail(email);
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
            waitForFeedEmail(email);
        }
    }

    @Test
    public void storedSessionIsEncrypted() throws Exception {
        Session session = api.signUp(email, PASSWORD, api.captcha().id, CAPTCHA_ANSWER);
        sessions.save(session);

        Session loaded = sessions.load();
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
    public void oldSessionIsRenewed() throws Exception {
        Session session = api.signUp(email, PASSWORD, api.captcha().id, CAPTCHA_ANSWER);
        sessions.save(new Session(session.toJson().put("expiresAt", 0)));
        openApp();
        waitForFeedEmail(email);

        long giveUpAt = SystemClock.uptimeMillis() + PATIENCE_MS;
        while (sessions.load().refreshToken.equals(session.refreshToken)) {
            assertTrue("The session was never renewed", SystemClock.uptimeMillis() < giveUpAt);
            SystemClock.sleep(100);
        }
    }

    @Test
    public void endedSessionMeansSigningInAgain() throws Exception {
        JSONObject ended = new JSONObject()
                .put("accessToken", "ended")
                .put("refreshToken", "ended")
                .put("user", new JSONObject().put("email", email))
                .put("expiresAt", 0);
        sessions.save(new Session(ended));
        openApp();
        waitFor(withId(R.id.message), withText(R.string.session_ended));
    }

    @Test
    public void fiveWrongPasswordsPauseTheAccount() throws Exception {
        api.signUp(email, PASSWORD, api.captcha().id, CAPTCHA_ANSWER);
        for (int i = 0; i < 5; i++) {
            try {
                api.signIn(email, "Not-The-One-77", api.captcha().id, CAPTCHA_ANSWER);
                fail("A wrong password was accepted");
            } catch (AuthException e) {
                assertTrue(e.problems.contains(Problem.WRONG_CREDENTIALS));
            }
        }
        openApp();
        fill(email, PASSWORD, null, CAPTCHA_ANSWER);
        tap(R.id.submit);
        waitFor(withId(R.id.message),
                withText(context.getResources().getQuantityString(R.plurals.too_many_attempts, 15, 15)));
        screenshot("paused");
    }

    @Test
    public void keyboardNeverCoversTheFieldInUse() {
        openApp();
        tap(R.id.switch_mode);
        onView(withId(R.id.captcha_answer)).perform(scrollTo(), click());
        waitFor(withId(R.id.captcha_answer), isAboveTheKeyboard());
        screenshot("keyboard");
    }

    @Test
    public void backLeavesTheNewAccountForm() {
        openApp();
        tap(R.id.switch_mode);
        waitFor(withId(R.id.title), withText(R.string.create_account_title));
        pressBack();
        waitFor(withId(R.id.title), withText(R.string.sign_in_title));
    }

    @Test
    @SdkSuppress(minSdkVersion = 30) // The Android 8 emulator stays connected, whatever is switched off.
    public void pictureCanBeLoadedAfterReconnecting() {
        try {
            setOnline(false);
            ActivityScenario.launch(MainActivity.class);
            waitFor(withId(R.id.captcha_unavailable), isDisplayed());
            waitFor(withId(R.id.message), withText(R.string.offline));
            screenshot("offline");
        } finally {
            setOnline(true);
        }
        tap(R.id.new_captcha);
        waitFor(withId(R.id.captcha_picture), isDisplayed());
    }

    @Test
    public void staysLightOnAPhoneInDarkMode() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() ->
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES));
        try (ActivityScenario<AuthActivity> screen = ActivityScenario.launch(AuthActivity.class)) {
            waitFor(withId(R.id.captcha_picture), isDisplayed());
            screen.onActivity(activity -> {
                int phone = activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
                assertEquals(Configuration.UI_MODE_NIGHT_YES, phone);
                int background = MaterialColors.getColor(activity, android.R.attr.colorBackground, Color.BLACK);
                assertTrue(ColorUtils.calculateLuminance(background) > .5);
                Window window = activity.getWindow();
                WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(window, window.getDecorView());
                assertTrue(bars.isAppearanceLightStatusBars() && bars.isAppearanceLightNavigationBars());
            });
            screenshot("phone-in-dark-mode");
        } finally {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() ->
                    AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM));
        }
    }

    /** The screen the app shows now, which is the home feed once signed in. */
    private static MainActivity feedActivity() {
        for (Activity activity : ActivityLifecycleMonitorRegistry.getInstance()
                .getActivitiesInStage(Stage.RESUMED)) {
            if (activity instanceof MainActivity) return (MainActivity) activity;
        }
        return null;
    }

    /** Runs a script in the home feed and returns what it gives back, as JSON text. */
    private static String inFeed(String script) {
        AtomicReference<String> value = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            MainActivity home = feedActivity();
            if (home == null) {
                done.countDown();
                return;
            }
            home.feed().evaluateJavascript(script, result -> {
                value.set(result);
                done.countDown();
            });
        });
        try {
            done.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return value.get();
    }

    private static void waitForFeedEmail(String email) {
        String expected = "\"" + email + "\"";
        for (int i = 0; i < 50; i++) {
            if (expected.equals(inFeed("document.getElementById('account-email').textContent"))) {
                // Playing clips keep the screen redrawing, which stops Espresso from ever going idle.
                inFeed("(function () { document.querySelectorAll('video').forEach(function (v) { v.pause(); }); return 'paused'; })()");
                return;
            }
            SystemClock.sleep(200);
        }
        fail("The home feed never showed " + email);
    }

    private static void signOutInFeed() {
        inFeed("(function () { document.querySelector('[data-sign-out]').click(); return 'ok'; })()");
    }

    /** Opens the app from its icon. If nobody is signed in, waits until the captcha has arrived. */
    private void openApp() {
        ActivityScenario.launch(MainActivity.class);
        if (sessions.load() == null) waitFor(withId(R.id.captcha_picture), isDisplayed());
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

    private static Matcher<View> isAboveTheKeyboard() {
        return new TypeSafeMatcher<>() {
            @Override
            protected boolean matchesSafely(View field) {
                WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(field);
                if (insets == null || !insets.isVisible(WindowInsetsCompat.Type.ime())) return false;
                int keyboard = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
                int[] position = new int[2];
                field.getLocationInWindow(position);
                return position[1] + field.getHeight() <= field.getRootView().getHeight() - keyboard;
            }

            @Override
            public void describeTo(Description description) {
                description.appendText("above an open keyboard");
            }
        };
    }

    /** Switches the phone's own connections, then waits until the server can or can't be reached. */
    private static void setOnline(boolean online) {
        for (String connection : new String[] {"wifi", "data"}) {
            InstrumentationRegistry.getInstrumentation().getUiAutomation()
                    .executeShellCommand("svc " + connection + (online ? " enable" : " disable"));
        }
        long giveUpAt = SystemClock.uptimeMillis() + 3 * PATIENCE_MS;
        while (canReachServer() != online) {
            assertTrue("The connection never changed", SystemClock.uptimeMillis() < giveUpAt);
            SystemClock.sleep(500);
        }
    }

    private static boolean canReachServer() {
        URI server = URI.create(BuildConfig.AUTH_API_URL);
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(server.getHost(), server.getPort()), 1000);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    /** Checks a view again and again until it is right, because replies arrive in the background. */
    private static void waitFor(Matcher<View> view, Matcher<View> condition) {
        long giveUpAt = SystemClock.uptimeMillis() + PATIENCE_MS;
        while (true) {
            try {
                onView(view)
                        .withFailureHandler((error, matcher) -> {
                            // The usual handler also saves a picture, every time.
                            throw new AssertionError(error.getMessage(), error);
                        })
                        .check(matches(condition));
                return;
            } catch (AssertionError e) {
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
