package com.salespipeline.app;

import android.annotation.SuppressLint;
import android.graphics.Color;
import android.os.Bundle;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

/**
 * The home feed, shown after signing in. Anyone who isn't signed in is sent to AuthActivity.
 * The feed is the web page bundled in assets/feed.html. It can open nothing but itself, and it
 * can reach the app only through the Bridge below.
 */
public final class MainActivity extends AppCompatActivity {

    private static final String FEED = "file:///android_asset/feed.html";

    private MainViewModel model;
    private WebView feed;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScreenEdges.fill(this);
        model = new ViewModelProvider(this).get(MainViewModel.class);
        if (model.email() == null) {
            openSignIn(false);
            return;
        }

        feed = new WebView(this);
        feed.setBackgroundColor(Color.parseColor("#F8FAFC"));
        WebSettings settings = feed.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setSupportZoom(false);
        settings.setMediaPlaybackRequiresUserGesture(false); // The clips start by themselves, muted.
        feed.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return !FEED.equals(request.getUrl().toString()); // Block every other address.
            }
        });
        feed.addJavascriptInterface(new Bridge(model.email()), "AuraX");

        FrameLayout root = new FrameLayout(this);
        root.addView(feed, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
        ScreenEdges.avoid(root);
        feed.loadUrl(FEED);

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (feed.canGoBack()) {
                    feed.goBack(); // Back from a screen of the feed returns to the feed.
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });

        model.status().observe(this, status -> {
            if (status != MainViewModel.Status.SIGNED_IN) {
                openSignIn(status == MainViewModel.Status.SESSION_ENDED);
            }
        });
    }

    /** The feed under test. Only the instrumented tests use it. */
    WebView feed() {
        return feed;
    }

    @Override
    protected void onDestroy() {
        if (feed != null) feed.destroy();
        super.onDestroy();
    }

    private void openSignIn(boolean sessionEnded) {
        startActivity(AuthActivity.intent(this, sessionEnded));
        finish();
    }

    /** The only two things the feed page may call. It gets the email when the app starts. */
    private final class Bridge {
        private final String email;

        Bridge(String email) {
            this.email = email;
        }

        @JavascriptInterface
        public String email() {
            return email;
        }

        @JavascriptInterface
        public void signOut() {
            runOnUiThread(() -> model.signOut()); // The status observer then opens the sign-in screen.
        }
    }
}
