package com.salespipeline.app;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextPaint;
import android.text.style.MetricAffectingSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.graphics.drawable.DrawableCompat;

/** The colours, type and small building blocks shared by the feed and the other screens. */
final class Ui {

    static final int BG = 0xFFF8FAFC;
    static final int CARD = 0xFFFFFFFF;
    static final int NAVY = 0xFF0F294A;
    static final int ORANGE = 0xFFF97316;
    static final int LINE = 0xFFE2E8F0;
    static final int MUTED = 0xFF64748B;
    static final int SOFT = 0xFFEEF2F7;
    static final int ORANGE_SOFT = 0xFFFFF1E6;

    static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    private Ui() {}

    static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    static Typeface typeface(Context context, int fontRes) {
        return ResourcesCompat.getFont(context, fontRes);
    }

    static TextView text(Context context, CharSequence value, float sp, int color, int fontRes) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTextColor(color);
        view.setTypeface(typeface(context, fontRes));
        view.setIncludeFontPadding(false);
        return view;
    }

    static GradientDrawable rounded(int color, float radiusPx) {
        GradientDrawable shape = new GradientDrawable();
        shape.setShape(GradientDrawable.RECTANGLE);
        shape.setColor(color);
        shape.setCornerRadius(radiusPx);
        return shape;
    }

    static GradientDrawable bordered(Context context, int color, int stroke, float radiusPx) {
        GradientDrawable shape = rounded(color, radiusPx);
        shape.setStroke(dp(context, 1), stroke);
        return shape;
    }

    static GradientDrawable oval(int color) {
        GradientDrawable shape = new GradientDrawable();
        shape.setShape(GradientDrawable.OVAL);
        shape.setColor(color);
        return shape;
    }

    /** An icon from res/drawable, tinted in code, so one drawing can be navy or orange. */
    static ImageView icon(Context context, int drawableRes, int color, int sizeDp) {
        ImageView view = new ImageView(context);
        setIcon(view, drawableRes, color);
        view.setScaleType(ImageView.ScaleType.FIT_CENTER);
        view.setLayoutParams(new ViewGroup.LayoutParams(dp(context, sizeDp), dp(context, sizeDp)));
        return view;
    }

    static void setIcon(ImageView view, int drawableRes, int color) {
        Drawable drawable = ContextCompat.getDrawable(view.getContext(), drawableRes).mutate();
        DrawableCompat.setTint(drawable, color);
        view.setImageDrawable(drawable);
    }

    /** A round picture, or initials on a soft circle, with an orange ring for a story. */
    static View avatar(Context context, String initials, int photoRes, int sizeDp, boolean story) {
        int size = dp(context, sizeDp);
        FrameLayout outer = new FrameLayout(context);
        if (story) outer.setBackground(oval(ORANGE));
        FrameLayout circle = new FrameLayout(context);
        circle.setBackground(oval(SOFT));
        circle.setClipToOutline(true);
        circle.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        if (photoRes != 0) {
            ImageView photo = new ImageView(context);
            photo.setImageResource(photoRes);
            photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
            circle.addView(photo, new FrameLayout.LayoutParams(MATCH, MATCH));
        } else {
            TextView label = text(context, initials, sizeDp * 0.34f, NAVY, R.font.dm_sans_bold);
            label.setGravity(Gravity.CENTER);
            circle.addView(label, new FrameLayout.LayoutParams(MATCH, MATCH));
        }
        int inset = story ? dp(context, 2.5f) : 0;
        FrameLayout.LayoutParams inner = new FrameLayout.LayoutParams(MATCH, MATCH);
        inner.setMargins(inset, inset, inset, inset);
        outer.addView(circle, inner);
        outer.setLayoutParams(new ViewGroup.LayoutParams(size, size));
        return outer;
    }

    /** Gives a view the light press effect of the system's borderless ripple. */
    static void ripple(View view) {
        TypedValue value = new TypedValue();
        view.getContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, value, true);
        view.setBackgroundResource(value.resourceId);
    }

    /** A square touch target of 44dp with a centred icon. */
    static FrameLayout iconButton(Context context, int drawableRes, int color, View.OnClickListener onClick) {
        FrameLayout box = new FrameLayout(context);
        box.addView(icon(context, drawableRes, color, 22),
                new FrameLayout.LayoutParams(dp(context, 22), dp(context, 22), Gravity.CENTER));
        ripple(box);
        box.setOnClickListener(onClick);
        return box;
    }

    /** Gives a run of text its own typeface, such as the bold name at the start of a caption. */
    static final class FontSpan extends MetricAffectingSpan {
        private final Typeface typeface;

        FontSpan(Typeface typeface) {
            this.typeface = typeface;
        }

        @Override
        public void updateMeasureState(TextPaint paint) {
            paint.setTypeface(typeface);
        }

        @Override
        public void updateDrawState(TextPaint paint) {
            paint.setTypeface(typeface);
        }
    }
}
