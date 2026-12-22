package com.salespipeline.app;

import static com.salespipeline.app.Ui.BG;
import static com.salespipeline.app.Ui.CARD;
import static com.salespipeline.app.Ui.LINE;
import static com.salespipeline.app.Ui.MATCH;
import static com.salespipeline.app.Ui.MUTED;
import static com.salespipeline.app.Ui.NAVY;
import static com.salespipeline.app.Ui.ORANGE;
import static com.salespipeline.app.Ui.ORANGE_SOFT;
import static com.salespipeline.app.Ui.SOFT;
import static com.salespipeline.app.Ui.WRAP;
import static com.salespipeline.app.Ui.dp;

import android.content.Context;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** The Likes & Activity, Messages and Settings screens, built from the same design as the feed. */
final class SideScreens {

    private SideScreens() {}

    /** A screen with a title bar, and a scrolling body under it. */
    static LinearLayout page(Context c, String title, View.OnClickListener back, View body) {
        LinearLayout page = new LinearLayout(c);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(BG);

        LinearLayout bar = new LinearLayout(c);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(CARD);
        bar.setPadding(dp(c, 8), 0, dp(c, 8), 0);
        if (back != null) {
            bar.addView(Ui.iconButton(c, R.drawable.ic_back, NAVY, back), new LinearLayout.LayoutParams(dp(c, 44), dp(c, 44)));
        } else {
            bar.addView(new View(c), new LinearLayout.LayoutParams(dp(c, 44), dp(c, 44)));
        }
        TextView heading = Ui.text(c, title, 16, NAVY, R.font.dm_sans_bold);
        heading.setGravity(Gravity.CENTER);
        bar.addView(heading, new LinearLayout.LayoutParams(0, WRAP, 1f));
        bar.addView(new View(c), new LinearLayout.LayoutParams(dp(c, 44), dp(c, 44)));
        page.addView(bar, new LinearLayout.LayoutParams(MATCH, dp(c, 56)));
        page.addView(divider(c), new LinearLayout.LayoutParams(MATCH, dp(c, 1)));

        ScrollView scroll = new ScrollView(c);
        scroll.addView(body, new FrameLayout.LayoutParams(MATCH, WRAP));
        page.addView(scroll, new LinearLayout.LayoutParams(MATCH, 0, 1f));
        return page;
    }

    static LinearLayout column(Context c) {
        LinearLayout column = new LinearLayout(c);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(0, 0, 0, dp(c, 24));
        return column;
    }

    /** The white card that groups rows, with a thin line between them. */
    static LinearLayout card(Context c) {
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundColor(CARD);
        return card;
    }

    static void addRow(LinearLayout card, View row) {
        if (card.getChildCount() > 0) card.addView(divider(card.getContext()), new LinearLayout.LayoutParams(MATCH, dp(card.getContext(), 1)));
        card.addView(row, new LinearLayout.LayoutParams(MATCH, WRAP));
    }

    static View divider(Context c) {
        View line = new View(c);
        line.setBackgroundColor(LINE);
        return line;
    }

    static TextView group(Context c, String label) {
        TextView view = Ui.text(c, label.toUpperCase(Locale.ROOT), 12, MUTED, R.font.dm_sans_bold);
        view.setLetterSpacing(0.06f);
        view.setPadding(dp(c, 16), dp(c, 18), dp(c, 16), dp(c, 6));
        return view;
    }

    /** Likes & Activity: the three totals, then today's and this week's activity. */
    static View notifications(Context c, View.OnClickListener back) {
        LinearLayout body = column(c);

        LinearLayout stats = new LinearLayout(c);
        stats.setOrientation(LinearLayout.HORIZONTAL);
        stats.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), 0);
        stats.addView(stat(c, "1.2K", "Likes"), weighted(c));
        stats.addView(stat(c, "84", "Comments"), weighted(c));
        stats.addView(stat(c, "12", "New followers"), weighted(c));
        body.addView(stats);

        body.addView(group(c, "Today"));
        LinearLayout today = card(c);
        addRow(today, activityRow(c, "KS", "Kavya Shah", " liked your video", "Rooftop evenings in the old city", "4m", likeBadge(c)));
        addRow(today, activityRow(c, "AR", "Arjun Rao", " commented: “Those kulhads look perfect!”", "Morning kolam at the doorstep", "1h", unreadDot(c)));
        addRow(today, activityRow(c, "JT", "Jojo Thomas", " started following you", null, "", followButton(c)));
        body.addView(today);

        body.addView(group(c, "This week"));
        LinearLayout week = card(c);
        addRow(week, activityRow(c, "LI", "Lakshmi Iyer", " mentioned you in a comment", "@meenakshi.draws your kolam is the best", "1d", null));
        addRow(week, activityRow(c, "SK", "Sneha Kulkarni", " liked 3 of your photos", null, "3d", likeBadge(c)));
        addRow(week, activityRow(c, "IS", "Imran Sheikh", " started following you", null, "", followButton(c)));
        body.addView(week);

        return page(c, "Likes & Activity", back, body);
    }

    private static LinearLayout.LayoutParams weighted(Context c) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, WRAP, 1f);
        lp.setMargins(dp(c, 4), 0, dp(c, 4), 0);
        return lp;
    }

    private static View stat(Context c, String value, String label) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Ui.bordered(c, CARD, LINE, dp(c, 14)));
        box.setPadding(dp(c, 12), dp(c, 12), dp(c, 12), dp(c, 12));
        box.addView(Ui.text(c, value, 20, NAVY, R.font.outfit_bold));
        box.addView(Ui.text(c, label, 12, MUTED, R.font.dm_sans_regular));
        return box;
    }

    /** One row of activity: picture, the sentence, an optional preview, the time and a trailing item. */
    static LinearLayout activityRow(Context c, String initials, String name, String rest, String preview,
                                    String time, View trailing) {
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(c, 16), dp(c, 12), dp(c, 16), dp(c, 12));

        row.addView(Ui.avatar(c, initials, 0, 46, false), new LinearLayout.LayoutParams(dp(c, 46), dp(c, 46)));

        LinearLayout text = new LinearLayout(c);
        text.setOrientation(LinearLayout.VERTICAL);
        SpannableStringBuilder sentence = new SpannableStringBuilder(name).append(rest == null ? "" : rest);
        sentence.setSpan(new Ui.FontSpan(Ui.typeface(c, R.font.dm_sans_bold)), 0, name.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.addView(Ui.text(c, sentence, 14, NAVY, R.font.dm_sans_regular));
        if (preview != null) {
            TextView previewView = Ui.text(c, preview, 13, MUTED, R.font.dm_sans_regular);
            previewView.setSingleLine(true);
            previewView.setEllipsize(TextUtils.TruncateAt.END);
            text.addView(previewView);
        }
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0, WRAP, 1f);
        textLp.setMarginStart(dp(c, 12));
        row.addView(text, textLp);

        LinearLayout meta = new LinearLayout(c);
        meta.setOrientation(LinearLayout.VERTICAL);
        meta.setGravity(Gravity.END);
        meta.addView(Ui.text(c, time, 12, MUTED, R.font.dm_sans_regular));
        if (trailing != null) {
            LinearLayout.LayoutParams trailingLp = new LinearLayout.LayoutParams(WRAP, WRAP);
            trailingLp.setMargins(0, dp(c, 6), 0, 0);
            meta.addView(trailing, trailingLp);
        }
        LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(WRAP, WRAP);
        metaLp.setMarginStart(dp(c, 8));
        row.addView(meta, metaLp);
        return row;
    }

    private static View likeBadge(Context c) {
        FrameLayout badge = new FrameLayout(c);
        badge.setBackground(Ui.oval(ORANGE_SOFT));
        badge.addView(Ui.icon(c, R.drawable.ic_heart_filled, ORANGE, 14),
                new FrameLayout.LayoutParams(dp(c, 14), dp(c, 14), Gravity.CENTER));
        badge.setLayoutParams(new LinearLayout.LayoutParams(dp(c, 26), dp(c, 26)));
        return badge;
    }

    static View unreadDot(Context c) {
        View dot = new View(c);
        dot.setBackground(Ui.oval(ORANGE));
        dot.setLayoutParams(new LinearLayout.LayoutParams(dp(c, 9), dp(c, 9)));
        return dot;
    }

    /** Follow back, which turns into Following when pressed. */
    private static TextView followButton(Context c) {
        TextView button = Ui.text(c, "Follow back", 13, android.graphics.Color.WHITE, R.font.dm_sans_semibold);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(c, 12), 0, dp(c, 12), 0);
        button.setBackground(Ui.rounded(NAVY, dp(c, 10)));
        button.setLayoutParams(new LinearLayout.LayoutParams(WRAP, dp(c, 32)));
        button.setOnClickListener(view -> {
            button.setText("Following");
            button.setTextColor(NAVY);
            button.setBackground(Ui.rounded(SOFT, dp(c, 10)));
        });
        return button;
    }

    /** Messages: search, the friends who are online, and every friend. Tapping one opens their chat. */
    static View messages(Context c, View.OnClickListener back, Consumer<ChatScreen.Friend> openChat) {
        LinearLayout body = column(c);

        LinearLayout search = new LinearLayout(c);
        search.setOrientation(LinearLayout.HORIZONTAL);
        search.setGravity(Gravity.CENTER_VERTICAL);
        search.setBackground(Ui.bordered(c, CARD, LINE, dp(c, 14)));
        search.setPadding(dp(c, 14), 0, dp(c, 14), 0);
        search.addView(Ui.icon(c, R.drawable.ic_search, MUTED, 18), new LinearLayout.LayoutParams(dp(c, 18), dp(c, 18)));
        EditText field = new EditText(c);
        field.setHint("Search friends");
        field.setSingleLine(true);
        field.setBackground(null);
        field.setTextSize(15);
        field.setTextColor(NAVY);
        field.setHintTextColor(MUTED);
        field.setTypeface(Ui.typeface(c, R.font.dm_sans_regular));
        field.setPadding(dp(c, 10), 0, 0, 0);
        search.addView(field, new LinearLayout.LayoutParams(0, WRAP, 1f));
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(MATCH, dp(c, 44));
        searchLp.setMargins(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 4));
        body.addView(search, searchLp);

        List<ChatScreen.Friend> online = new ArrayList<>();
        for (ChatScreen.Friend friend : ChatScreen.FRIENDS) if (friend.online) online.add(friend);
        body.addView(group(c, "Active now"));
        LinearLayout strip = new LinearLayout(c);
        strip.setPadding(dp(c, 16), 0, dp(c, 16), dp(c, 16));
        for (ChatScreen.Friend friend : online) {
            strip.addView(activeMember(c, friend, () -> openChat.accept(friend)));
        }
        HorizontalScrollView strips = new HorizontalScrollView(c);
        strips.setHorizontalScrollBarEnabled(false);
        strips.addView(strip);
        body.addView(strips);

        body.addView(group(c, "Friends"));
        LinearLayout list = card(c);
        for (ChatScreen.Friend friend : ChatScreen.FRIENDS) {
            View row = ChatScreen.listRow(c, friend, view -> openChat.accept(friend));
            row.setTag((friend.name + " " + friend.preview()).toLowerCase(Locale.ROOT));
            addRow(list, row);
        }
        body.addView(list);

        // The search box filters the friends by name and by their last message.
        field.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String query = s.toString().trim().toLowerCase(Locale.ROOT);
                for (int i = 0; i < list.getChildCount(); i++) {
                    View row = list.getChildAt(i);
                    if (row.getTag() instanceof String) {
                        row.setVisibility(query.isEmpty() || ((String) row.getTag()).contains(query) ? View.VISIBLE : View.GONE);
                    }
                }
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        return page(c, "Messages", back, body);
    }

    private static View activeMember(Context c, ChatScreen.Friend friend, Runnable open) {
        LinearLayout member = new LinearLayout(c);
        member.setOrientation(LinearLayout.VERTICAL);
        member.setGravity(Gravity.CENTER_HORIZONTAL);
        member.setPadding(dp(c, 2), dp(c, 4), dp(c, 2), 0);
        Ui.ripple(member);
        member.addView(ChatScreen.picture(c, friend, 58), new LinearLayout.LayoutParams(dp(c, 58), dp(c, 58)));
        TextView label = Ui.text(c, friend.firstName(), 12, NAVY, R.font.dm_sans_semibold);
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(WRAP, WRAP);
        labelLp.setMargins(0, dp(c, 6), 0, 0);
        member.addView(label, labelLp);
        member.setOnClickListener(view -> open.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(c, 64), WRAP);
        lp.setMarginEnd(dp(c, 8));
        member.setLayoutParams(lp);
        return member;
    }

    /** Profile: the signed-in account, its counts, and the Settings entry. */
    static View profile(Context c, String email, View.OnClickListener openSettings) {
        LinearLayout body = column(c);

        LinearLayout head = new LinearLayout(c);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setGravity(Gravity.CENTER_HORIZONTAL);
        head.setBackgroundColor(CARD);
        head.setPadding(dp(c, 16), dp(c, 22), dp(c, 16), dp(c, 18));
        String initial = email == null || email.isEmpty() ? "?" : email.substring(0, 1).toUpperCase(Locale.ROOT);
        head.addView(Ui.avatar(c, initial, 0, 84, true), new LinearLayout.LayoutParams(dp(c, 84), dp(c, 84)));
        TextView name = Ui.text(c, displayName(email), 18, NAVY, R.font.dm_sans_bold);
        name.setPadding(0, dp(c, 12), 0, 0);
        head.addView(name);
        TextView address = Ui.text(c, email == null ? "" : email, 13, MUTED, R.font.dm_sans_regular);
        address.setTag("profile-email");
        head.addView(address);

        LinearLayout counts = new LinearLayout(c);
        counts.setPadding(0, dp(c, 16), 0, 0);
        counts.addView(stat(c, "4", "Posts"), weighted(c));
        counts.addView(stat(c, "128", "Followers"), weighted(c));
        counts.addView(stat(c, "96", "Following"), weighted(c));
        head.addView(counts, new LinearLayout.LayoutParams(MATCH, WRAP));
        body.addView(head, new LinearLayout.LayoutParams(MATCH, WRAP));

        body.addView(group(c, "Account"));
        LinearLayout card = card(c);
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14));
        Ui.ripple(row);
        row.addView(Ui.icon(c, R.drawable.ic_settings, NAVY, 22), new LinearLayout.LayoutParams(dp(c, 22), dp(c, 22)));
        TextView label = Ui.text(c, "Settings", 15, NAVY, R.font.dm_sans_semibold);
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(0, WRAP, 1f);
        labelLp.setMarginStart(dp(c, 12));
        row.addView(label, labelLp);
        row.addView(Ui.icon(c, R.drawable.ic_chevron, MUTED, 20), new LinearLayout.LayoutParams(dp(c, 20), dp(c, 20)));
        row.setOnClickListener(openSettings);
        addRow(card, row);
        body.addView(card);

        return page(c, "Profile", null, body);
    }

    /** "meenakshi.draws@example.com" becomes "Meenakshi Draws". */
    static String displayName(String email) {
        if (email == null || email.isEmpty()) return "Your profile";
        String local = email.contains("@") ? email.substring(0, email.indexOf('@')) : email;
        StringBuilder name = new StringBuilder();
        for (String word : local.split("[._\\-]+")) {
            if (word.isEmpty()) continue;
            if (name.length() > 0) name.append(' ');
            name.append(word.substring(0, 1).toUpperCase(Locale.ROOT)).append(word.substring(1));
        }
        return name.length() == 0 ? email : name.toString();
    }

    /** Settings: the account that is signed in, and Sign out. Reached from Profile. */
    static View settings(Context c, String email, View.OnClickListener back, Runnable signOut) {
        LinearLayout body = column(c);
        body.addView(group(c, "Account"));

        LinearLayout card = card(c);
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(c, 16), dp(c, 12), dp(c, 16), dp(c, 12));
        String initial = email == null || email.isEmpty() ? "?" : email.substring(0, 1).toUpperCase(Locale.ROOT);
        row.addView(Ui.avatar(c, initial, 0, 46, false), new LinearLayout.LayoutParams(dp(c, 46), dp(c, 46)));
        LinearLayout text = new LinearLayout(c);
        text.setOrientation(LinearLayout.VERTICAL);
        text.addView(Ui.text(c, "Signed in as", 12, MUTED, R.font.dm_sans_regular));
        TextView address = Ui.text(c, email == null ? "" : email, 15, NAVY, R.font.dm_sans_bold);
        address.setTag("account-email");
        address.setSingleLine(true);
        address.setEllipsize(TextUtils.TruncateAt.END);
        text.addView(address);
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0, WRAP, 1f);
        textLp.setMarginStart(dp(c, 12));
        row.addView(text, textLp);
        addRow(card, row);
        body.addView(card);

        TextView out = Ui.text(c, "Sign out", 15, NAVY, R.font.dm_sans_bold);
        out.setGravity(Gravity.CENTER);
        out.setBackground(Ui.bordered(c, CARD, NAVY, dp(c, 14)));
        out.setOnClickListener(view -> signOut.run());
        LinearLayout.LayoutParams outLp = new LinearLayout.LayoutParams(MATCH, dp(c, 48));
        outLp.setMargins(dp(c, 16), dp(c, 20), dp(c, 16), 0);
        body.addView(out, outLp);

        return page(c, "Settings", back, body);
    }
}
