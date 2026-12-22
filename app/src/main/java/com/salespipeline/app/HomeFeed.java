package com.salespipeline.app;

import static com.salespipeline.app.Ui.ORANGE;
import static com.salespipeline.app.Ui.BG;
import static com.salespipeline.app.Ui.CARD;
import static com.salespipeline.app.Ui.LINE;
import static com.salespipeline.app.Ui.MATCH;
import static com.salespipeline.app.Ui.MUTED;
import static com.salespipeline.app.Ui.NAVY;
import static com.salespipeline.app.Ui.WRAP;
import static com.salespipeline.app.Ui.dp;

import android.content.Intent;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** The home feed: a welcome strip and the video cards, each with its action bar and caption. */
final class HomeFeed {

    /** One card of the feed. The clip plays while the card is mostly on screen. */
    private static final class Post {
        final String name, place, handle, caption, topCommenter, topComment, initials;
        final int photo, clip, likes, comments, shares;
        final boolean story;

        Post(String name, String place, String handle, String caption, String topCommenter,
             String topComment, String initials, int photo, boolean story, int clip,
             int likes, int comments, int shares) {
            this.name = name;
            this.place = place;
            this.handle = handle;
            this.caption = caption;
            this.topCommenter = topCommenter;
            this.topComment = topComment;
            this.initials = initials;
            this.photo = photo;
            this.story = story;
            this.clip = clip;
            this.likes = likes;
            this.comments = comments;
            this.shares = shares;
        }
    }

    private static final List<Post> POSTS = Arrays.asList(
            new Post("Meenakshi Raman", "Mylapore, Chennai · 2 hours ago", "meenakshi.draws",
                    "Five-dot kolam at the door before the sun is up. My grandmother taught me this pattern "
                            + "when I was seven, and every morning I still count the lamps on the step first. "
                            + "Today the rice flour went down in one pass. #MorningKolam #Mylapore",
                    "arjun.r", "The lamp reflections on the wet floor are beautiful.",
                    "MR", R.drawable.avatar_meenakshi, true, R.raw.clip_morning_kolam, 1200, 84, 32),
            new Post("Arjun Rao", "Varanasi, Uttar Pradesh · 5 hours ago", "arjun.r",
                    "Five kulhads of masala chai lined up on the stall before the first boat goes out on the "
                            + "Ganga. Ask for it without sugar and the old man smiles. Winter mornings here are "
                            + "the best mornings. #Varanasi #ChaiTime",
                    "sneha.k", "Need this in my life right now!",
                    "AR", 0, false, R.raw.clip_chai_ghat, 842, 36, 12),
            new Post("Jojo Thomas", "Alappuzha, Kerala · 9 hours ago", "jojo.backwaters",
                    "Five in the morning on the backwaters. The canoe glides so quietly that the herons don't "
                            + "even notice us. Coconut palms on both banks and the mist lifts slowly. Come for the "
                            + "sunrise, stay for the fish curry. #Kerala #GodsOwnCountry",
                    "meenakshi.draws", "I can hear the water from here.",
                    "JT", 0, true, R.raw.clip_backwater, 2400, 190, 75),
            new Post("Kavya Shah", "Ahmedabad, Gujarat · 1 day ago", "kavya.shah",
                    "Rooftop evenings in the old city. Every house has a terrace, and every terrace has someone "
                            + "flying a kite in January. This year the sky was full of them and my firki was wound "
                            + "with pink thread. #Uttarayan #Ahmedabad",
                    "imran.s", "Pink thread, great pick!",
                    "KS", 0, false, R.raw.clip_ahmedabad_roofs, 560, 21, 9));

    private final MainActivity host;
    private final ScrollView scroll;
    private final LinearLayout column;
    private final View welcome;
    private final List<ClipPlayer> clips = new ArrayList<>();
    private boolean active;

    HomeFeed(MainActivity host) {
        this.host = host;
        column = new LinearLayout(host);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(0, 0, 0, dp(host, 16));

        welcome = welcomeStrip();
        LinearLayout.LayoutParams welcomeLp = new LinearLayout.LayoutParams(MATCH, WRAP);
        welcomeLp.setMargins(dp(host, 16), dp(host, 14), dp(host, 16), dp(host, 2));
        column.addView(welcome, welcomeLp);

        for (Post post : POSTS) column.addView(card(post));

        scroll = new ScrollView(host);
        scroll.setBackgroundColor(BG);
        scroll.addView(column, new FrameLayout.LayoutParams(MATCH, WRAP));
        scroll.setOnScrollChangeListener((view, x, y, oldX, oldY) -> {
            // The welcome strip fades out over the first 140dp of scrolling.
            welcome.setAlpha(Math.max(0f, 1f - y / (float) dp(host, 140)));
            refreshPlayback();
        });
        scroll.post(this::refreshPlayback);
    }

    View view() {
        return scroll;
    }

    /** Clips play only while the feed is on screen. */
    void setActive(boolean on) {
        active = on;
        refreshPlayback();
    }

    void release() {
        active = false;
        for (ClipPlayer clip : clips) clip.setWanted(false);
    }

    private void refreshPlayback() {
        ClipPlayer chosen = null;
        if (active) {
            for (ClipPlayer clip : clips) {
                if (shownShare(clip.frame()) >= 0.6f) {
                    chosen = clip;
                    break;
                }
            }
        }
        for (ClipPlayer clip : clips) clip.setWanted(clip == chosen);
    }

    private static float shownShare(View view) {
        Rect shown = new Rect();
        if (!view.getGlobalVisibleRect(shown) || view.getHeight() == 0) return 0f;
        return shown.height() / (float) view.getHeight();
    }

    private View welcomeStrip() {
        LinearLayout row = new LinearLayout(host);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(host, 14), dp(host, 10), dp(host, 8), dp(host, 10));
        // An orange edge on the left, then the white pill on top of it.
        LayerDrawable background = new LayerDrawable(new Drawable[]{
                Ui.rounded(ORANGE, dp(host, 999)), Ui.rounded(CARD, dp(host, 999))});
        background.setLayerInset(1, dp(host, 3), 0, 0, 0);
        row.setBackground(background);

        TextView message = Ui.text(host, "Welcome back! Always Be with You", 14, NAVY,
                com.salespipeline.app.R.font.dm_sans_semibold);
        row.addView(message, new LinearLayout.LayoutParams(0, WRAP, 1f));

        FrameLayout close = Ui.iconButton(host, R.drawable.ic_close, MUTED, view -> row.setVisibility(View.GONE));
        row.addView(close, new LinearLayout.LayoutParams(dp(host, 28), dp(host, 28)));
        return row;
    }

    private View card(Post post) {
        LinearLayout card = new LinearLayout(host);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundColor(CARD);
        card.setPadding(0, 0, 0, dp(host, 12));

        // Header: avatar, name and place, and the More button.
        LinearLayout head = new LinearLayout(host);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(host, 14), dp(host, 12), dp(host, 6), dp(host, 12));
        head.addView(Ui.avatar(host, post.initials, post.photo, 42, post.story));

        LinearLayout who = new LinearLayout(host);
        who.setOrientation(LinearLayout.VERTICAL);
        TextView name = Ui.text(host, post.name, 15, NAVY, R.font.dm_sans_bold);
        TextView place = Ui.text(host, post.place, 12.5f, MUTED, R.font.dm_sans_regular);
        place.setSingleLine(true);
        place.setEllipsize(TextUtils.TruncateAt.END);
        who.addView(name);
        who.addView(place);
        LinearLayout.LayoutParams whoLp = new LinearLayout.LayoutParams(0, WRAP, 1f);
        whoLp.setMarginStart(dp(host, 10));
        head.addView(who, whoLp);

        FrameLayout more = Ui.iconButton(host, R.drawable.ic_more, NAVY, null);
        head.addView(more, new LinearLayout.LayoutParams(dp(host, 40), dp(host, 40)));
        card.addView(head);

        // The 4:5 clip.
        ClipPlayer clip = new ClipPlayer(host, post.clip);
        clips.add(clip);
        LinearLayout.LayoutParams frameLp = new LinearLayout.LayoutParams(MATCH, WRAP);
        frameLp.setMargins(dp(host, 14), 0, dp(host, 14), 0);
        card.addView(clip.frame(), frameLp);

        card.addView(actionBar(post));
        card.addView(caption(post));

        more.setOnClickListener(view -> {
            PopupMenu menu = new PopupMenu(host, view);
            menu.getMenu().add("Hide this post");
            menu.setOnMenuItemClickListener(item -> {
                clip.setWanted(false);
                clips.remove(clip);
                column.removeView(card);
                refreshPlayback();
                return true;
            });
            menu.show();
        });
        return card;
    }

    private View actionBar(Post post) {
        LinearLayout bar = new LinearLayout(host);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(host, 10), dp(host, 10), dp(host, 10), dp(host, 4));

        // Like: fills orange when pressed, and the count moves by one.
        final boolean[] liked = {false};
        final int[] likes = {post.likes};
        LinearLayout like = new LinearLayout(host);
        like.setGravity(Gravity.CENTER_VERTICAL);
        like.setPadding(dp(host, 10), 0, dp(host, 10), 0);
        Ui.ripple(like);
        ImageView likeIcon = Ui.icon(host, R.drawable.ic_heart, NAVY, 22);
        TextView likeCount = Ui.text(host, formatCount(likes[0]), 14, NAVY, R.font.dm_sans_semibold);
        LinearLayout.LayoutParams countLp = new LinearLayout.LayoutParams(WRAP, WRAP);
        countLp.setMarginStart(dp(host, 6));
        like.addView(likeIcon);
        like.addView(likeCount, countLp);
        like.setOnClickListener(view -> {
            liked[0] = !liked[0];
            likes[0] += liked[0] ? 1 : -1;
            Ui.setIcon(likeIcon, liked[0] ? R.drawable.ic_heart_filled : R.drawable.ic_heart,
                    liked[0] ? ORANGE : NAVY);
            likeCount.setTextColor(liked[0] ? ORANGE : NAVY);
            likeCount.setText(formatCount(likes[0]));
        });
        bar.addView(like, new LinearLayout.LayoutParams(WRAP, dp(host, 44)));

        bar.addView(countAction(R.drawable.ic_comment, String.valueOf(post.comments), view ->
                Toast.makeText(host, "Comments are coming soon", Toast.LENGTH_SHORT).show()));
        bar.addView(countAction(R.drawable.ic_share, String.valueOf(post.shares), view -> {
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_TEXT, post.handle + ": " + post.caption);
            host.startActivity(Intent.createChooser(send, "Share"));
        }));

        // Bookmark, pushed to the right edge.
        View spacer = new View(host);
        bar.addView(spacer, new LinearLayout.LayoutParams(0, 0, 1f));
        final boolean[] saved = {false};
        FrameLayout save = Ui.iconButton(host, R.drawable.ic_bookmark, NAVY, view -> {
            saved[0] = !saved[0];
            ImageView icon = (ImageView) ((FrameLayout) view).getChildAt(0);
            Ui.setIcon(icon, saved[0] ? R.drawable.ic_bookmark_filled : R.drawable.ic_bookmark, NAVY);
        });
        bar.addView(save, new LinearLayout.LayoutParams(dp(host, 44), dp(host, 44)));
        return bar;
    }

    private View countAction(int iconRes, String count, View.OnClickListener onClick) {
        LinearLayout action = new LinearLayout(host);
        action.setGravity(Gravity.CENTER_VERTICAL);
        action.setPadding(dp(host, 10), 0, dp(host, 10), 0);
        Ui.ripple(action);
        action.addView(Ui.icon(host, iconRes, NAVY, 22));
        TextView label = Ui.text(host, count, 14, NAVY, R.font.dm_sans_semibold);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
        lp.setMarginStart(dp(host, 6));
        action.addView(label, lp);
        action.setOnClickListener(onClick);
        LinearLayout.LayoutParams outer = new LinearLayout.LayoutParams(WRAP, dp(host, 44));
        action.setLayoutParams(outer);
        return action;
    }

    private View caption(Post post) {
        LinearLayout box = new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(host, 16), dp(host, 2), dp(host, 16), 0);

        Typeface bold = Ui.typeface(host, R.font.dm_sans_bold);
        SpannableStringBuilder text = new SpannableStringBuilder(post.handle).append(' ').append(post.caption);
        text.setSpan(new Ui.FontSpan(bold), 0, post.handle.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView caption = Ui.text(host, text, 14.5f, NAVY, R.font.dm_sans_regular);
        caption.setMaxLines(2);
        caption.setEllipsize(TextUtils.TruncateAt.END);
        box.addView(caption);

        TextView more = Ui.text(host, "...more", 14.5f, ORANGE, R.font.dm_sans_bold);
        more.setOnClickListener(view -> {
            caption.setMaxLines(Integer.MAX_VALUE);
            caption.setEllipsize(null);
            more.setVisibility(View.GONE);
        });
        more.setVisibility(post.caption.length() > 90 ? View.VISIBLE : View.GONE);
        box.addView(more);

        SpannableStringBuilder top = new SpannableStringBuilder(post.topCommenter)
                .append(' ').append(post.topComment);
        top.setSpan(new Ui.FontSpan(bold), 0, post.topCommenter.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView comment = Ui.text(host, top, 13.5f, NAVY, R.font.dm_sans_regular);
        comment.setSingleLine(true);
        comment.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams commentLp = new LinearLayout.LayoutParams(MATCH, WRAP);
        commentLp.setMargins(0, dp(host, 6), 0, 0);
        box.addView(comment, commentLp);
        return box;
    }

    /** 1200 becomes 1.2K, 2400 becomes 2.4K, 842 stays as it is. */
    static String formatCount(int count) {
        if (count < 1000) return String.valueOf(count);
        String k = String.format(Locale.US, "%.1f", count / 1000f);
        if (k.endsWith(".0")) k = k.substring(0, k.length() - 2);
        return k + "K";
    }
}
