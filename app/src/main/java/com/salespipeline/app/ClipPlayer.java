package com.salespipeline.app;

import static com.salespipeline.app.Ui.MATCH;
import static com.salespipeline.app.Ui.NAVY;
import static com.salespipeline.app.Ui.ORANGE;
import static com.salespipeline.app.Ui.dp;

import android.content.Context;
import android.graphics.Outline;
import android.graphics.SurfaceTexture;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;

import java.io.IOException;

/**
 * One 4:5 video card. The clip plays muted while the card is on screen, with a play button, a mute
 * button and a thin orange progress bar. The player exists only while the clip should play.
 */
final class ClipPlayer {

    private final Context context;
    private final int clipRes;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final AspectFrame frame;
    private final View progressTrack;
    private final View progressFill;
    private final ImageView playIcon;
    private final ImageView muteIcon;

    private Surface surface;
    private MediaPlayer player;
    private boolean prepared;
    private boolean wanted;
    private boolean userPaused;
    private boolean muted = true;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            updateProgress();
            if (playing()) handler.postDelayed(this, 250);
        }
    };

    ClipPlayer(Context context, int clipRes) {
        this.context = context;
        this.clipRes = clipRes;
        float radius = dp(context, 12);

        frame = new AspectFrame(context);
        frame.setBackgroundColor(0xFF0B1B31);
        frame.setClipToOutline(true);
        frame.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
            }
        });

        TextureView texture = new TextureView(context);
        texture.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override
            public void onSurfaceTextureAvailable(SurfaceTexture texture, int width, int height) {
                surface = new Surface(texture);
                ensurePlayer();
            }

            @Override
            public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int width, int height) {
            }

            @Override
            public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
                releasePlayer();
                if (surface != null) surface.release();
                surface = null;
                return true;
            }

            @Override
            public void onSurfaceTextureUpdated(SurfaceTexture texture) {
            }
        });
        frame.addView(texture, new FrameLayout.LayoutParams(MATCH, MATCH));

        // A dark fade over the bottom 40% of the clip, so the controls stand out.
        View shade = new View(context);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x000F294A, 0x8C0F294A}));
        frame.addView(shade, new FrameLayout.LayoutParams(MATCH, dp(context, 180), Gravity.BOTTOM));

        // The play button: a white disc with a navy triangle, shown while the clip is still.
        FrameLayout playButton = new FrameLayout(context);
        playButton.setBackground(Ui.oval(0xF0FFFFFF));
        playIcon = Ui.icon(context, R.drawable.ic_play, NAVY, 26);
        playButton.addView(playIcon, new FrameLayout.LayoutParams(dp(context, 26), dp(context, 26), Gravity.CENTER));
        frame.addView(playButton, new FrameLayout.LayoutParams(dp(context, 64), dp(context, 64), Gravity.CENTER));
        playButton.setOnClickListener(view -> togglePlay());
        frame.setOnClickListener(view -> togglePlay());

        // The mute button, bottom right.
        FrameLayout mute = new FrameLayout(context);
        mute.setBackground(Ui.oval(0xEBFFFFFF));
        muteIcon = Ui.icon(context, R.drawable.ic_volume_off, NAVY, 18);
        mute.addView(muteIcon, new FrameLayout.LayoutParams(dp(context, 18), dp(context, 18), Gravity.CENTER));
        FrameLayout.LayoutParams muteLp = new FrameLayout.LayoutParams(dp(context, 36), dp(context, 36),
                Gravity.BOTTOM | Gravity.END);
        muteLp.setMargins(0, 0, dp(context, 12), dp(context, 14));
        frame.addView(mute, muteLp);
        mute.setOnClickListener(view -> toggleMute());

        // The progress bar along the bottom edge.
        FrameLayout track = new FrameLayout(context);
        track.setBackgroundColor(0x59FFFFFF);
        progressTrack = track;
        progressFill = new View(context);
        progressFill.setBackgroundColor(ORANGE);
        track.addView(progressFill, new FrameLayout.LayoutParams(0, MATCH));
        frame.addView(track, new FrameLayout.LayoutParams(MATCH, dp(context, 3), Gravity.BOTTOM));
    }

    /** The card that holds the clip, which the feed measures to see how much is on screen. */
    View frame() {
        return frame;
    }

    /** Starts or stops the clip. Stopping frees the decoder, so only the card on screen plays. */
    void setWanted(boolean on) {
        wanted = on;
        if (on) {
            ensurePlayer();
        } else {
            releasePlayer();
        }
    }

    private void ensurePlayer() {
        if (!wanted || player != null || surface == null) return;
        MediaPlayer created = new MediaPlayer();
        try {
            created.setDataSource(context, Uri.parse("android.resource://" + context.getPackageName() + "/" + clipRes));
            created.setSurface(surface);
            created.setLooping(true);
            created.setOnPreparedListener(ready -> {
                prepared = true;
                if (wanted && !userPaused) ready.start();
                refresh();
            });
            created.setOnErrorListener((failed, what, extra) -> {
                releasePlayer();
                return true;
            });
            created.prepareAsync();
            player = created;
            applyVolume();
        } catch (IOException | RuntimeException e) {
            created.release();
        }
    }

    private void togglePlay() {
        if (player == null || !prepared) return;
        if (player.isPlaying()) {
            player.pause();
            userPaused = true;
        } else {
            player.start();
            userPaused = false;
        }
        refresh();
    }

    private void toggleMute() {
        muted = !muted;
        applyVolume();
        Ui.setIcon(muteIcon, muted ? R.drawable.ic_volume_off : R.drawable.ic_volume_on, NAVY);
    }

    private void applyVolume() {
        if (player == null) return;
        float volume = muted ? 0f : 1f;
        player.setVolume(volume, volume);
    }

    private boolean playing() {
        return player != null && prepared && player.isPlaying();
    }

    private void refresh() {
        playIcon.setVisibility(playing() ? View.GONE : View.VISIBLE);
        if (playing()) {
            handler.removeCallbacks(ticker);
            handler.post(ticker);
        }
        updateProgress();
    }

    private void updateProgress() {
        float share = 0f;
        if (player != null && prepared) {
            int duration = player.getDuration();
            if (duration > 0) share = Math.min(1f, player.getCurrentPosition() / (float) duration);
        }
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) progressFill.getLayoutParams();
        lp.width = Math.round(progressTrack.getWidth() * share);
        progressFill.setLayoutParams(lp);
    }

    private void releasePlayer() {
        handler.removeCallbacks(ticker);
        if (player != null) {
            player.release();
            player = null;
        }
        prepared = false;
        userPaused = false;
        refresh();
    }

    /** A frame whose height is always 5/4 of its width, which is the 4:5 shape of the clips. */
    private static final class AspectFrame extends FrameLayout {
        AspectFrame(Context context) {
            super(context);
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec);
            super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(width * 5 / 4, MeasureSpec.EXACTLY));
        }
    }
}
