package com.salespipeline.app;

import static com.salespipeline.app.Ui.BG;
import static com.salespipeline.app.Ui.CARD;
import static com.salespipeline.app.Ui.MATCH;
import static com.salespipeline.app.Ui.NAVY;
import static com.salespipeline.app.Ui.ORANGE;
import static com.salespipeline.app.Ui.WRAP;
import static com.salespipeline.app.Ui.dp;

import android.os.Bundle;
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
 * The home feed after signing in, with its header, the bottom bar and the screens behind it: Likes
 * & Activity, Messages with its chats, Profile and Settings. Anyone who isn't signed in is sent to
 * AuthActivity.
 */
public final class MainActivity extends AppCompatActivity {

    private enum Screen { HOME, NOTIFICATIONS, MESSAGES, CHAT, PROFILE, SETTINGS }

    /** A tab of the bottom bar: its icon, its label and the dot shown under the active tab. */
    private static final class Tab {
        final LinearLayout view;
        final ImageView icon;
        final TextView label;
        final View dot;
        final int iconRes;

        Tab(LinearLayout view, ImageView icon, TextView label, View dot, int iconRes) {
            this.view = view;
            this.icon = icon;
            this.label = label;
            this.dot = dot;
            this.iconRes = iconRes;
        }
    }

    private MainViewModel model;
    private HomeFeed home;
    private Screen screen = Screen.HOME;
    private View header;
    private TextView unreadPill;
    private View homeView;
    private View notificationsView;
    private FrameLayout messagesSlot;
    private FrameLayout chatSlot;
    private View profileView;
    private View settingsView;
    private Tab homeTab;
    private Tab profileTab;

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
        messagesSlot = new FrameLayout(this);
        chatSlot = new FrameLayout(this);
        profileView = SideScreens.profile(this, model.email(), view -> show(Screen.SETTINGS));
        settingsView = SideScreens.settings(this, model.email(), view -> show(Screen.PROFILE), this::signOut);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        header = buildHeader();
        root.addView(header, new LinearLayout.LayoutParams(MATCH, WRAP));

        FrameLayout content = new FrameLayout(this);
        content.addView(homeView, new FrameLayout.LayoutParams(MATCH, MATCH));
        content.addView(notificationsView, new FrameLayout.LayoutParams(MATCH, MATCH));
        content.addView(messagesSlot, new FrameLayout.LayoutParams(MATCH, MATCH));
        content.addView(chatSlot, new FrameLayout.LayoutParams(MATCH, MATCH));
        content.addView(profileView, new FrameLayout.LayoutParams(MATCH, MATCH));
        content.addView(settingsView, new FrameLayout.LayoutParams(MATCH, MATCH));
        root.addView(content, new LinearLayout.LayoutParams(MATCH, 0, 1f));

        root.addView(buildTabBar(), new LinearLayout.LayoutParams(MATCH, WRAP));
        setContentView(root);
        ScreenEdges.avoid(root);
        show(Screen.HOME);

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (screen == Screen.CHAT) {
                    show(Screen.MESSAGES);
                } else if (screen == Screen.SETTINGS) {
                    show(Screen.PROFILE);
                } else if (screen != Screen.HOME) {
                    show(Screen.HOME); // Back from another tab returns to the feed.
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
        if (next == Screen.MESSAGES) renderMessages(); // Re-read, so unread marks and last lines are current.
        screen = next;
        homeView.setVisibility(next == Screen.HOME ? View.VISIBLE : View.GONE);
        notificationsView.setVisibility(next == Screen.NOTIFICATIONS ? View.VISIBLE : View.GONE);
        messagesSlot.setVisibility(next == Screen.MESSAGES ? View.VISIBLE : View.GONE);
        chatSlot.setVisibility(next == Screen.CHAT ? View.VISIBLE : View.GONE);
        profileView.setVisibility(next == Screen.PROFILE ? View.VISIBLE : View.GONE);
        settingsView.setVisibility(next == Screen.SETTINGS ? View.VISIBLE : View.GONE);
        header.setVisibility(next == Screen.HOME ? View.VISIBLE : View.GONE);
        if (home != null) home.setActive(next == Screen.HOME);
        int unread = ChatScreen.unreadTotal();
        unreadPill.setText(String.valueOf(unread));
        unreadPill.setVisibility(unread > 0 ? View.VISIBLE : View.GONE);
        paintTabs();
    }

    private void renderMessages() {
        messagesSlot.removeAllViews();
        messagesSlot.addView(SideScreens.messages(this, view -> show(Screen.HOME), this::openChat),
                new FrameLayout.LayoutParams(MATCH, MATCH));
    }

    private void openChat(ChatScreen.Friend friend) {
        chatSlot.removeAllViews();
        chatSlot.addView(ChatScreen.open(this, friend, view -> show(Screen.MESSAGES)),
                new FrameLayout.LayoutParams(MATCH, MATCH));
        show(Screen.CHAT);
    }

    private void signOut() {
        model.signOut(); // The status observer then opens the sign-in screen.
    }

    private void openSignIn(boolean sessionEnded) {
        startActivity(AuthActivity.intent(this, sessionEnded));
        finish();
    }

    /** The active tab is orange with a dot under it. Profile stays active while Settings is open. */
    private void paintTabs() {
        boolean onHome = screen == Screen.HOME;
        boolean onProfile = screen == Screen.PROFILE || screen == Screen.SETTINGS;
        paint(homeTab, onHome);
        paint(profileTab, onProfile);
    }

    private void paint(Tab tab, boolean active) {
        Ui.setIcon(tab.icon, active && tab.iconRes == R.drawable.ic_house ? R.drawable.ic_house_filled : tab.iconRes,
                active ? ORANGE : NAVY);
        tab.label.setTextColor(active ? ORANGE : NAVY);
        tab.dot.setVisibility(active ? View.VISIBLE : View.GONE);
    }

    /** The header: the likes button, the Aura-X logo as on the sign-in page, and the messages button. */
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

        // The same logo drawable as the sign-in page, at header size.
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo);
        logo.setContentDescription(getString(R.string.app_name));
        bar.addView(logo, new FrameLayout.LayoutParams(dp(this, 105), dp(this, 26), Gravity.CENTER));

        FrameLayout messages = Ui.iconButton(this, R.drawable.ic_send, NAVY, view -> show(Screen.MESSAGES));
        unreadPill = Ui.text(this, "0", 11, 0xFFFFFFFF, R.font.dm_sans_bold);
        unreadPill.setGravity(Gravity.CENTER);
        unreadPill.setPadding(dp(this, 6), 0, dp(this, 6), 0);
        unreadPill.setBackground(Ui.rounded(ORANGE, dp(this, 10)));
        FrameLayout.LayoutParams pillLp = new FrameLayout.LayoutParams(WRAP, dp(this, 20), Gravity.TOP | Gravity.END);
        pillLp.setMargins(0, dp(this, 3), 0, 0);
        messages.addView(unreadPill, pillLp);
        bar.addView(messages, new FrameLayout.LayoutParams(dp(this, 44), dp(this, 44), Gravity.END | Gravity.CENTER_VERTICAL));

        column.addView(bar, new LinearLayout.LayoutParams(MATCH, dp(this, 56)));
        column.addView(SideScreens.divider(this), new LinearLayout.LayoutParams(MATCH, dp(this, 1)));
        return column;
    }

    /** The bottom bar: five tabs of equal width, in this order: Home, Fun, New Post, Profile, Business. */
    private View buildTabBar() {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.addView(SideScreens.divider(this), new LinearLayout.LayoutParams(MATCH, dp(this, 1)));

        LinearLayout bar = new LinearLayout(this);
        bar.setBackgroundColor(CARD);
        bar.setGravity(Gravity.CENTER);

        homeTab = tab(R.drawable.ic_house, "Home", true, view -> show(Screen.HOME));
        bar.addView(homeTab.view, tabWidth());
        bar.addView(tab(R.drawable.ic_clapperboard, "Fun", false, view -> comingSoon("Fun")).view, tabWidth());
        bar.addView(newPostTab(), tabWidth());
        profileTab = tab(R.drawable.ic_user, "Profile", false, view -> show(Screen.PROFILE));
        bar.addView(profileTab.view, tabWidth());
        bar.addView(tab(R.drawable.ic_briefcase, "Business", false, view -> comingSoon("Business")).view, tabWidth());

        column.addView(bar, new LinearLayout.LayoutParams(MATCH, dp(this, 72)));
        return column;
    }

    private LinearLayout.LayoutParams tabWidth() {
        return new LinearLayout.LayoutParams(0, MATCH, 1f);
    }

    private Tab tab(int iconRes, String label, boolean withDot, View.OnClickListener onClick) {
        LinearLayout tab = new LinearLayout(this);
        tab.setOrientation(LinearLayout.VERTICAL);
        tab.setGravity(Gravity.CENTER);
        Ui.ripple(tab);
        ImageView icon = Ui.icon(this, iconRes, NAVY, 22);
        tab.addView(icon, new LinearLayout.LayoutParams(dp(this, 22), dp(this, 22)));
        TextView text = Ui.text(this, label, 10, NAVY, R.font.dm_sans_semibold);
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
        return new Tab(tab, icon, text, dot, iconRes);
    }

    /** The New Post tab: a slightly larger orange circle with a white plus. */
    private View newPostTab() {
        LinearLayout tab = new LinearLayout(this);
        tab.setOrientation(LinearLayout.VERTICAL);
        tab.setGravity(Gravity.CENTER);
        Ui.ripple(tab);
        FrameLayout circle = new FrameLayout(this);
        circle.setBackground(Ui.oval(ORANGE));
        circle.addView(Ui.icon(this, R.drawable.ic_plus, 0xFFFFFFFF, 24),
                new FrameLayout.LayoutParams(dp(this, 24), dp(this, 24), Gravity.CENTER));
        tab.addView(circle, new LinearLayout.LayoutParams(dp(this, 48), dp(this, 48)));
        TextView text = Ui.text(this, "New Post", 10, NAVY, R.font.dm_sans_semibold);
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(WRAP, WRAP);
        textLp.setMargins(0, dp(this, 2), 0, 0);
        tab.addView(text, textLp);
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
