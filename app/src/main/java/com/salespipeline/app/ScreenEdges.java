package com.salespipeline.app;

import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.ComponentActivity;
import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/** Android draws apps behind the status bar, the navigation bar and the keyboard. */
final class ScreenEdges {

    private ScreenEdges() {}

    /**
     * Continues the background behind those bars, with dark icons on them. By default the icons turn
     * white on a phone in dark mode, but this app always stays light.
     */
    static void fill(ComponentActivity screen) {
        SystemBarStyle light = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT);
        EdgeToEdge.enable(screen, light, light);
    }

    /**
     * Shrinks the outermost view so that it ends where those begin. This uses margins, because a
     * ScrollView with padding still counts the part behind the keyboard as visible, and then doesn't
     * scroll to a field that is hidden there.
     */
    static void avoid(View outermost) {
        ViewCompat.setOnApplyWindowInsetsListener(outermost, (view, insets) -> {
            Insets covered = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout()
                    | WindowInsetsCompat.Type.ime());
            ViewGroup.MarginLayoutParams size = (ViewGroup.MarginLayoutParams) view.getLayoutParams();
            size.setMargins(covered.left, covered.top, covered.right, covered.bottom);
            view.setLayoutParams(size);
            return WindowInsetsCompat.CONSUMED;
        });
    }
}
