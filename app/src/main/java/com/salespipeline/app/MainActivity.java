package com.salespipeline.app;

import static com.salespipeline.app.Ui.BG;
import static com.salespipeline.app.Ui.CARD;
import static com.salespipeline.app.Ui.MATCH;
import static com.salespipeline.app.Ui.NAVY;
import static com.salespipeline.app.Ui.ORANGE;
import static com.salespipeline.app.Ui.WRAP;
import static com.salespipeline.app.Ui.dp;

import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

/**
 * The home feed after signing in, with its header, the Likes, Messages and Settings screens and
 * the bottom bar. Anyone who isn't signed in is sent to AuthActivity.
 */
public final class MainActivity extends AppCompatActivity {

    private enum Screen { HOME, NOTIFICATIONS, MESSAGES, SETTINGS }

    /** A tab of the bottom bar: its icon, its label and the dot shown under the active tab. */
    private static final class Tab {
        final LinearLayout view;
        final ImageView icon;
        final TextView label;
        final View dot;

        Tab(LinearLayout view, ImageView icon, TextView label, View dot) {
            this.view = view;
            this.icon = icon;
            this.label = label;
            this.dot = dot;
        }
    }

    private MainViewModel model;
    private HomeFeed home;
    private Screen screen = Screen.HOME;
    private View header;
    private View homeView;
    private View notificationsView;
    private View messagesView;
    private View settingsView;
    private Tab homeTab;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScreenEdges.fill(this);
        model = new ViewModelProvider(this).get(MainViewModel.class);
        if (model.email() == null) {
            openSignIn(false);
            return;
        }

        home = new HomeFeed(this);
        homeView = home.view();
        notificationsView = SideScreens.notifications(this, view -> show(Screen.HOME));
        messagesView = SideScreens.messages(this, view -> show(Screen.HOME));
        settingsView = SideScreens.settings(this, model.email(), this::signOut);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        header = buildHeader();
        root.addView(header, new LinearLayout.LayoutParams(MATCH, WRAP));

        FrameLayout content = new FrameLayout(this);
        content.addView(homeView, new FrameLayout.LayoutParams(MATCH, MATCH));
        content.addView(notificationsView, new FrameLayout.LayoutParams(MATCH, MATCH));
        content.addView(messagesView, new FrameLayout.LayoutParams(MATCH, MATCH));
        content.addView(settingsView, new FrameLayout.LayoutParams(MATCH, MATCH));
        root.addView(content, new LinearLayout.LayoutParams(MATCH, 0, 1f));

        root.addView(buildTabBar(), new LinearLayout.LayoutParams(MATCH, WRAP));
        setContentView(root);
        ScreenEdges.avoid(root);
        show(Screen.HOME);

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (screen != Screen.HOME) {
                    show(Screen.HOME); // Back from another screen returns to the feed.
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

    @Override
    protected void onResume() {
        super.onResume();
        if (home != null) home.setActive(screen == Screen.HOME);
    }

    @Override
    protected void onPause() {
        if (home != null) home.setActive(false);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (home != null) home.release();
        super.onDestroy();
    }

    private void show(Screen next) {
        screen = next;
        homeView.setVisibility(next == Screen.HOME ? View.VISIBLE : View.GONE);
        notificationsView.setVisibility(next == Screen.NOTIFICATIONS ? View.VISIBLE : View.GONE);
        messagesView.setVisibility(next == Screen.MESSAGES ? View.VISIBLE : View.GONE);
        settingsView.setVisibility(next == Screen.SETTINGS ? View.VISIBLE : View.GONE);
        header.setVisibility(next == Screen.HOME ? View.VISIBLE : View.GONE);
        if (home != null) home.setActive(next == Screen.HOME);
        paintHomeTab(next == Screen.HOME);
    }

    private void signOut() {
        model.signOut(); // The status observer then opens the sign-in screen.
    }

    private void openSignIn(boolean sessionEnded) {
        startActivity(AuthActivity.intent(this, sessionEnded));
        finish();
    }

    private void paintHomeTab(boolean active) {
        Ui.setIcon(homeTab.icon, active ? R.drawable.ic_house_filled : R.drawable.ic_house, active ? ORANGE : NAVY);
        homeTab.label.setTextColor(active ? ORANGE : NAVY);
        homeTab.dot.setVisibility(active ? View.VISIBLE : View.GONE);
    }

    /** The header: the likes button, the Aura-X wordmark and the messages button. */
    private View buildHeader() {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);

        FrameLayout bar = new FrameLayout(this);
        bar.setBackgroundColor(CARD);
        bar.setPadding(dp(this, 8), 0, dp(this, 8), 0);

        FrameLayout likes = Ui.iconButton(this, R.drawable.ic_heart, NAVY, view -> show(Screen.NOTIFICATIONS));
        View likesDot = new View(this);
        likesDot.setBackground(Ui.oval(ORANGE));
        FrameLayout.LayoutParams dotLp = new FrameLayout.LayoutParams(dp(this, 9), dp(this, 9), Gravity.TOP | Gravity.END);
        dotLp.setMargins(0, dp(this, 9), dp(this, 9), 0);
        likes.addView(likesDot, dotLp);
        bar.addView(likes, new FrameLayout.LayoutParams(dp(this, 44), dp(this, 44), Gravity.START | Gravity.CENTER_VERTICAL));

        SpannableStringBuilder word = new SpannableStringBuilder("Aura-X");
        word.setSpan(new ForegroundColorSpan(ORANGE), 4, 6, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView wordmark = Ui.text(this, word, 22, NAVY, R.font.outfit_bold);
        wordmark.setLetterSpacing(-0.02f);
        bar.addView(wordmark, new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.CENTER));

        FrameLayout messages = Ui.iconButton(this, R.drawable.ic_send, NAVY, view -> show(Screen.MESSAGES));
        TextView unread = Ui.text(this, "3", 11, 0xFFFFFFFF, R.font.dm_sans_bold);
        unread.setGravity(Gravity.CENTER);
        unread.setPadding(dp(this, 6), 0, dp(this, 6), 0);
        unread.setBackground(Ui.rounded(ORANGE, dp(this, 10)));
        FrameLayout.LayoutParams pillLp = new FrameLayout.LayoutParams(WRAP, dp(this, 20), Gravity.TOP | Gravity.END);
        pillLp.setMargins(0, dp(this, 3), 0, 0);
        messages.addView(unread, pillLp);
        bar.addView(messages, new FrameLayout.LayoutParams(dp(this, 44), dp(this, 44), Gravity.END | Gravity.CENTER_VERTICAL));

        column.addView(bar, new LinearLayout.LayoutParams(MATCH, dp(this, 56)));
        column.addView(SideScreens.divider(this), new LinearLayout.LayoutParams(MATCH, dp(this, 1)));
        return column;
    }

    /** The bottom bar: six tabs of equal width, in the order of the design. */
    private View buildTabBar() {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.addView(SideScreens.divider(this), new LinearLayout.LayoutParams(MATCH, dp(this, 1)));

        LinearLayout bar = new LinearLayout(this);
        bar.setBackgroundColor(CARD);
        bar.setGravity(Gravity.CENTER);

        bar.addView(tab(R.drawable.ic_settings, "Settings", NAVY, false, view -> show(Screen.SETTINGS)).view, tabWidth());
        homeTab = tab(R.drawable.ic_house, "Home", NAVY, true, view -> show(Screen.HOME));
        bar.addView(homeTab.view, tabWidth());
        bar.addView(newPostTab(), tabWidth());
        bar.addView(tab(R.drawable.ic_clapperboard, "Reels", NAVY, false, view -> comingSoon("Reels")).view, tabWidth());
        bar.addView(tab(R.drawable.ic_user, "Profile", NAVY, false, view -> comingSoon("Profile")).view, tabWidth());
        bar.addView(tab(R.drawable.ic_briefcase, "Business", NAVY, false, view -> comingSoon("Business")).view, tabWidth());

        column.addView(bar, new LinearLayout.LayoutParams(MATCH, dp(this, 71)));
        return column;
    }

    private LinearLayout.LayoutParams tabWidth() {
        return new LinearLayout.LayoutParams(0, MATCH, 1f);
    }

    private Tab tab(int iconRes, String label, int color, boolean withDot, View.OnClickListener onClick) {
        LinearLayout tab = new LinearLayout(this);
        tab.setOrientation(LinearLayout.VERTICAL);
        tab.setGravity(Gravity.CENTER);
        tab.setPadding(0, dp(this, 10), 0, dp(this, 6));
        Ui.ripple(tab);
        ImageView icon = Ui.icon(this, iconRes, color, 22);
        tab.addView(icon, new LinearLayout.LayoutParams(dp(this, 22), dp(this, 22)));
        TextView text = Ui.text(this, label, 10, color, R.font.dm_sans_semibold);
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(WRAP, WRAP);
        textLp.setMargins(0, dp(this, 4), 0, 0);
        tab.addView(text, textLp);
        View dot = new View(this);
        dot.setBackground(Ui.oval(ORANGE));
        dot.setVisibility(View.GONE);
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(this, 4), dp(this, 4));
        dotLp.setMargins(0, dp(this, 3), 0, 0);
        tab.addView(dot, dotLp);
        tab.setOnClickListener(onClick);
        return new Tab(tab, icon, text, dot);
    }

    /** The New Post tab: a solid orange square with a white plus, as in the design. */
    private View newPostTab() {
        LinearLayout tab = new LinearLayout(this);
        tab.setOrientation(LinearLayout.VERTICAL);
        tab.setGravity(Gravity.CENTER);
        tab.setPadding(0, dp(this, 10), 0, dp(this, 6));
        Ui.ripple(tab);
        FrameLayout square = new FrameLayout(this);
        square.setBackground(Ui.rounded(ORANGE, dp(this, 10)));
        square.addView(Ui.icon(this, R.drawable.ic_plus, 0xFFFFFFFF, 20),
                new FrameLayout.LayoutParams(dp(this, 20), dp(this, 20), Gravity.CENTER));
        tab.addView(square, new LinearLayout.LayoutParams(dp(this, 44), dp(this, 36)));
        tab.setOnClickListener(view -> Toast.makeText(this, "Posting comes next", Toast.LENGTH_SHORT).show());
        return tab;
    }

    private void comingSoon(String name) {
        Toast.makeText(this, name + " comes next", Toast.LENGTH_SHORT).show();
    }

    /** For the instrumented tests: the email that Settings shows. */
    @Nullable
    String shownEmailForTests() {
        View label = settingsView.findViewWithTag("account-email");
        return label == null ? null : ((TextView) label).getText().toString();
    }

    /** For the instrumented tests: stops the clips, as leaving the feed does. */
    void pauseClipsForTests() {
        if (home != null) home.setActive(false);
    }

    /** For the instrumented tests: the same as pressing Sign out in Settings. */
    void signOutForTests() {
        signOut();
    }
}
