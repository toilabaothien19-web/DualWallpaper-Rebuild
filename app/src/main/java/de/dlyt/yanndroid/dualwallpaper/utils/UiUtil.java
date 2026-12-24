package de.dlyt.yanndroid.dualwallpaper.utils;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;

/**
 * Handles Android 15 (API 35) and Android 16 (API 36) mandatory edge-to-edge WindowInsets
 * cleanly for One UI SESL layouts while keeping Android 8–14 layout behavior unchanged.
 */
public class UiUtil {

    private UiUtil() {
    }

    public static void applyEdgeToEdgeInsets(Activity activity, View rootView) {
        if (activity == null || rootView == null) {
            return;
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return;
        }

        Window window = activity.getWindow();
        if (window != null) {
            int bgColor = activity.getColor(dev.oneuiproject.oneui.design.R.color.oui_round_and_bgcolor);
            View decorView = window.getDecorView();
            decorView.setBackgroundColor(bgColor);

            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                boolean isNight = (activity.getResources().getConfiguration().uiMode
                        & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
                int lightAppearance = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(isNight ? 0 : lightAppearance, lightAppearance);
            }
        }

        final int initialLeft = rootView.getPaddingLeft();
        final int initialTop = rootView.getPaddingTop();
        final int initialRight = rootView.getPaddingRight();
        final int initialBottom = rootView.getPaddingBottom();

        rootView.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(
                    initialLeft + bars.left,
                    initialTop + bars.top,
                    initialRight + bars.right,
                    initialBottom + bars.bottom
            );
            return insets;
        });
        rootView.requestApplyInsets();
    }
}
