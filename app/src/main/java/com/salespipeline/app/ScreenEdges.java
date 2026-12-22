package com.salespipeline.app;

import android.view.View;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/** Android draws apps behind the status bar, the navigation bar and the keyboard. */
final class ScreenEdges {

    private ScreenEdges() {}

    /** Pads a view that fills the screen, so that none of its content ends up behind those. */
    static void keepContentClear(View screen) {
        ViewCompat.setOnApplyWindowInsetsListener(screen, (view, insets) -> {
            Insets covered = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout()
                    | WindowInsetsCompat.Type.ime());
            view.setPadding(covered.left, covered.top, covered.right, covered.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
    }
}
