package com.salespipeline.app;

import static com.salespipeline.app.Ui.BG;
import static com.salespipeline.app.Ui.CARD;
import static com.salespipeline.app.Ui.LINE;
import static com.salespipeline.app.Ui.MATCH;
import static com.salespipeline.app.Ui.MUTED;
import static com.salespipeline.app.Ui.NAVY;
import static com.salespipeline.app.Ui.ORANGE;
import static com.salespipeline.app.Ui.SOFT;
import static com.salespipeline.app.Ui.WRAP;
import static com.salespipeline.app.Ui.dp;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * The friends that Messages lists, and the chat window that opens when one is tapped. Every friend
 * keeps their own thread for as long as the app runs.
 */
final class ChatScreen {

    private ChatScreen() {}

    /** One message in a thread. */
    static final class Message {
        final String text;
        final boolean mine;
        final String time;

        Message(String text, boolean mine, String time) {
            this.text = text;
            this.mine = mine;
            this.time = time;
        }
    }

    /** A friend: how they appear in the list, and the conversation so far. */
    static final class Friend {
        final String name, initials;
        final int photo;
        final boolean online;
        final String lastSeen;
        final List<Message> thread = new ArrayList<>();
        int unread;

        Friend(String name, String initials, int photo, boolean online, String lastSeen, int unread) {
            this.name = name;
            this.initials = initials;
            this.photo = photo;
            this.online = online;
            this.lastSeen = lastSeen;
            this.unread = unread;
        }

        String firstName() {
            return name.split(" ")[0];
        }

        /** The last line shown in the list. */
        String preview() {
            if (thread.isEmpty()) return "Say hello";
            Message last = thread.get(thread.size() - 1);
            return (last.mine ? "You: " : "") + last.text;
        }

        String time() {
            return thread.isEmpty() ? "" : thread.get(thread.size() - 1).time;
        }
    }

    static final List<Friend> FRIENDS = seedFriends();

    private static List<Friend> seedFriends() {
        List<Friend> friends = new ArrayList<>(Arrays.asList(
                new Friend("Arjun Rao", "AR", 0, true, "", 1),
                new Friend("Kavya Shah", "KS", 0, true, "", 1),
                new Friend("Jojo Thomas", "JT", 0, true, "", 1),
                new Friend("Meenakshi Raman", "MR", R.drawable.avatar_meenakshi, true, "", 0),
                new Friend("Lakshmi Iyer", "LI", 0, false, "yesterday", 0),
                new Friend("Sneha Kulkarni", "SK", 0, false, "2 days ago", 0),
                new Friend("Fathima Noor", "FN", 0, false, "3 days ago", 0),
                new Friend("Imran Sheikh", "IS", 0, false, "4 days ago", 0)));
        friends.get(0).thread.add(new Message("Namaste! Did you see the chai stall clip?", false, "9:10 AM"));
        friends.get(0).thread.add(new Message("Chai at the ghat tomorrow at 6?", false, "9:12 AM"));
        friends.get(1).thread.add(new Message("Did the pink kite thread reach you?", true, "9:02 AM"));
        friends.get(1).thread.add(new Message("Sent you a photo", false, "9:18 AM"));
        friends.get(2).thread.add(new Message("I shot it at 5am, the mist was perfect.", true, "8:40 AM"));
        friends.get(2).thread.add(new Message("Send me the backwater clip, please", false, "8:55 AM"));
        friends.get(3).thread.add(new Message("Your kolam is on my wall now!", true, "Yesterday"));
        friends.get(4).thread.add(new Message("Thank you, see you at the temple", false, "Yesterday"));
        friends.get(5).thread.add(new Message("Are you coming to the kulhad stall?", false, "2d"));
        friends.get(5).thread.add(new Message("haha yes!", true, "2d"));
        friends.get(6).thread.add(new Message("Recipe for the Malabar parotta?", false, "3d"));
        friends.get(7).thread.add(new Message("Pink thread, great pick!", false, "4d"));
        return friends;
    }

    /** How many friends have something unread, for the badge on the paper-plane button. */
    static int unreadTotal() {
        int total = 0;
        for (Friend friend : FRIENDS) total += friend.unread;
        return total;
    }

    /** The friend picture: the avatar, with an orange dot when they are online. */
    static View picture(Context c, Friend friend, int sizeDp) {
        FrameLayout picture = new FrameLayout(c);
        picture.addView(Ui.avatar(c, friend.initials, friend.photo, sizeDp, false),
                new FrameLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        if (friend.online) {
            View dot = new View(c);
            dot.setBackground(Ui.oval(ORANGE));
            int size = Math.max(10, sizeDp / 4);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(c, size), dp(c, size), Gravity.BOTTOM | Gravity.END);
            picture.addView(dot, lp);
        }
        return picture;
    }

    /** A row in the friends list: picture, name, the last message and the time, with an unread dot. */
    static View listRow(Context c, Friend friend, View.OnClickListener open) {
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(c, 16), dp(c, 12), dp(c, 16), dp(c, 12));
        Ui.ripple(row);
        row.addView(picture(c, friend, 50), new LinearLayout.LayoutParams(dp(c, 50), dp(c, 50)));

        LinearLayout text = new LinearLayout(c);
        text.setOrientation(LinearLayout.VERTICAL);
        text.addView(Ui.text(c, friend.name, 15, NAVY, friend.unread > 0 ? R.font.dm_sans_bold : R.font.dm_sans_semibold));
        TextView preview = Ui.text(c, friend.preview(), 13.5f, friend.unread > 0 ? NAVY : MUTED,
                friend.unread > 0 ? R.font.dm_sans_semibold : R.font.dm_sans_regular);
        preview.setSingleLine(true);
        preview.setEllipsize(android.text.TextUtils.TruncateAt.END);
        text.addView(preview);
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0, WRAP, 1f);
        textLp.setMarginStart(dp(c, 12));
        row.addView(text, textLp);

        LinearLayout meta = new LinearLayout(c);
        meta.setOrientation(LinearLayout.VERTICAL);
        meta.setGravity(Gravity.END);
        meta.addView(Ui.text(c, friend.time(), 12, MUTED, R.font.dm_sans_regular));
        if (friend.unread > 0) {
            View dot = new View(c);
            dot.setBackground(Ui.oval(ORANGE));
            LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(c, 9), dp(c, 9));
            dotLp.setMargins(0, dp(c, 6), 0, 0);
            meta.addView(dot, dotLp);
        }
        LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(WRAP, WRAP);
        metaLp.setMarginStart(dp(c, 8));
        row.addView(meta, metaLp);

        row.setOnClickListener(open);
        return row;
    }

    /** The chat window for one friend: a top bar, the thread, and the composer at the bottom. */
    static View open(Context c, Friend friend, View.OnClickListener back) {
        friend.unread = 0;

        LinearLayout page = new LinearLayout(c);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(BG);

        // Top bar: back, the friend and their status, and more.
        LinearLayout bar = new LinearLayout(c);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(CARD);
        bar.setPadding(dp(c, 6), 0, dp(c, 6), 0);
        bar.addView(Ui.iconButton(c, R.drawable.ic_back, NAVY, back), new LinearLayout.LayoutParams(dp(c, 44), dp(c, 44)));
        LinearLayout.LayoutParams pictureLp = new LinearLayout.LayoutParams(dp(c, 40), dp(c, 40));
        pictureLp.setMarginEnd(dp(c, 10));
        bar.addView(picture(c, friend, 40), pictureLp);
        LinearLayout who = new LinearLayout(c);
        who.setOrientation(LinearLayout.VERTICAL);
        who.addView(Ui.text(c, friend.name, 16, NAVY, R.font.dm_sans_bold));
        who.addView(Ui.text(c, friend.online ? "Active now" : "Last seen " + friend.lastSeen,
                12, friend.online ? ORANGE : MUTED, R.font.dm_sans_regular));
        bar.addView(who, new LinearLayout.LayoutParams(0, WRAP, 1f));
        bar.addView(Ui.iconButton(c, R.drawable.ic_more, NAVY, view -> {
            PopupMenu menu = new PopupMenu(c, view);
            menu.getMenu().add("Mute notifications");
            menu.getMenu().add("Clear chat");
            menu.setOnMenuItemClickListener(item -> {
                if ("Clear chat".equals(item.getTitle())) {
                    friend.thread.clear();
                    Toast.makeText(c, "Chat cleared", Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(c, "Notifications muted for " + friend.firstName(), Toast.LENGTH_SHORT).show();
                }
                return true;
            });
            menu.show();
        }), new LinearLayout.LayoutParams(dp(c, 44), dp(c, 44)));
        page.addView(bar, new LinearLayout.LayoutParams(MATCH, dp(c, 60)));
        page.addView(SideScreens.divider(c), new LinearLayout.LayoutParams(MATCH, dp(c, 1)));

        // The thread.
        LinearLayout thread = new LinearLayout(c);
        thread.setOrientation(LinearLayout.VERTICAL);
        thread.setPadding(dp(c, 14), dp(c, 14), dp(c, 14), dp(c, 14));
        ScrollView scroll = new ScrollView(c);
        scroll.setBackgroundColor(BG);
        scroll.addView(thread, new FrameLayout.LayoutParams(MATCH, WRAP));
        page.addView(scroll, new LinearLayout.LayoutParams(MATCH, 0, 1f));
        page.addView(SideScreens.divider(c), new LinearLayout.LayoutParams(MATCH, dp(c, 1)));

        // The composer: a rounded field and a send button that turns orange once there is text.
        LinearLayout composer = new LinearLayout(c);
        composer.setGravity(Gravity.BOTTOM);
        composer.setBackgroundColor(CARD);
        composer.setPadding(dp(c, 10), dp(c, 8), dp(c, 10), dp(c, 8));

        EditText input = new EditText(c);
        input.setHint("Message " + friend.firstName());
        input.setHintTextColor(MUTED);
        input.setTextColor(NAVY);
        input.setTextSize(15);
        input.setTypeface(Ui.typeface(c, R.font.dm_sans_regular));
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setMaxLines(4);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        input.setBackground(Ui.rounded(SOFT, dp(c, 22)));
        input.setPadding(dp(c, 16), dp(c, 10), dp(c, 16), dp(c, 10));
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(0, WRAP, 1f);
        inputLp.setMarginEnd(dp(c, 8));
        composer.addView(input, inputLp);

        FrameLayout send = new FrameLayout(c);
        ImageView sendIcon = Ui.icon(c, R.drawable.ic_send_horizontal, MUTED, 20);
        send.addView(sendIcon, new FrameLayout.LayoutParams(dp(c, 20), dp(c, 20), Gravity.CENTER));
        composer.addView(send, new LinearLayout.LayoutParams(dp(c, 44), dp(c, 44)));

        Runnable sendNow = () -> {
            String text = input.getText().toString().trim();
            if (text.isEmpty()) return;
            String time = new SimpleDateFormat("h:mm a", Locale.US).format(new Date());
            friend.thread.add(new Message(text, true, time));
            input.setText("");
            render(c, thread, scroll, friend);
        };
        send.setOnClickListener(view -> sendNow.run());
        input.setOnEditorActionListener((view, action, event) -> {
            if (action == EditorInfo.IME_ACTION_SEND) {
                sendNow.run();
                return true;
            }
            return false;
        });
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                boolean filled = s.toString().trim().length() > 0;
                send.setBackground(Ui.oval(filled ? ORANGE : SOFT));
                Ui.setIcon(sendIcon, R.drawable.ic_send_horizontal, filled ? 0xFFFFFFFF : MUTED);
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        send.setBackground(Ui.oval(SOFT));
        page.addView(composer, new LinearLayout.LayoutParams(MATCH, WRAP));

        render(c, thread, scroll, friend);
        return page;
    }

    /** Redraws the thread, and scrolls to the newest message. */
    private static void render(Context c, LinearLayout thread, ScrollView scroll, Friend friend) {
        thread.removeAllViews();
        if (friend.thread.isEmpty()) {
            TextView empty = Ui.text(c, "No messages yet. Say hello to " + friend.firstName() + "!",
                    14, MUTED, R.font.dm_sans_regular);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(c, 24), dp(c, 48), dp(c, 24), 0);
            thread.addView(empty, new LinearLayout.LayoutParams(MATCH, WRAP));
            return;
        }

        TextView day = Ui.text(c, "Today", 11, MUTED, R.font.dm_sans_semibold);
        day.setGravity(Gravity.CENTER);
        day.setPadding(dp(c, 12), dp(c, 4), dp(c, 12), dp(c, 4));
        day.setBackground(Ui.rounded(SOFT, dp(c, 10)));
        LinearLayout.LayoutParams dayLp = new LinearLayout.LayoutParams(WRAP, WRAP);
        dayLp.gravity = Gravity.CENTER_HORIZONTAL;
        dayLp.setMargins(0, 0, 0, dp(c, 10));
        thread.addView(day, dayLp);

        Message previous = null;
        for (Message message : friend.thread) {
            boolean sameSender = previous != null && previous.mine == message.mine;
            thread.addView(bubble(c, message), bubbleLayout(c, message, sameSender));
            previous = message;
        }
        // Scroll once the new row has been measured.
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
    }

    private static LinearLayout.LayoutParams bubbleLayout(Context c, Message message, boolean sameSender) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.setMargins(0, dp(c, sameSender ? 3 : 12), 0, 0);
        return lp;
    }

    /** One message: its bubble, and its time under it. Mine sit on the right in navy, theirs on the left in white. */
    private static View bubble(Context c, Message message) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(message.mine ? Gravity.END : Gravity.START);

        LinearLayout column = new LinearLayout(c);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(message.mine ? Gravity.END : Gravity.START);

        TextView text = Ui.text(c, message.text, 15, message.mine ? 0xFFFFFFFF : NAVY, R.font.dm_sans_regular);
        text.setPadding(dp(c, 14), dp(c, 10), dp(c, 14), dp(c, 10));
        text.setMaxWidth((int) (c.getResources().getDisplayMetrics().widthPixels * 0.72f));
        float r = dp(c, 18);
        float s = dp(c, 4);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(message.mine ? NAVY : CARD);
        if (!message.mine) bg.setStroke(dp(c, 1), LINE);
        // The corner nearest the sender is square-ish, so each run of bubbles reads as one speaker.
        bg.setCornerRadii(message.mine
                ? new float[]{r, r, r, r, s, s, r, r}
                : new float[]{r, r, r, r, r, r, s, s});
        text.setBackground(bg);
        column.addView(text, new LinearLayout.LayoutParams(WRAP, WRAP));

        TextView time = Ui.text(c, message.time, 11, MUTED, R.font.dm_sans_regular);
        LinearLayout.LayoutParams timeLp = new LinearLayout.LayoutParams(WRAP, WRAP);
        timeLp.setMargins(dp(c, 4), dp(c, 3), dp(c, 4), 0);
        column.addView(time, timeLp);

        row.addView(column, new LinearLayout.LayoutParams(WRAP, WRAP));
        return row;
    }
}
