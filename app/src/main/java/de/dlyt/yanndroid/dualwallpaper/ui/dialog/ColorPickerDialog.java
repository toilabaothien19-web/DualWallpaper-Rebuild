package de.dlyt.yanndroid.dualwallpaper.ui.dialog;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;

import androidx.picker3.app.SeslColorPickerDialog;

public class ColorPickerDialog {

    private final SeslColorPickerDialog mDialog;

    public ColorPickerDialog(Context context, SeslColorPickerDialog.OnColorSetListener listener, int startColor) {
        mDialog = new SeslColorPickerDialog(context, listener, startColor, null, false);
    }

    public void show() {
        mDialog.show();
        LinearLayout container = mDialog.findViewById(androidx.picker.R.id.sesl_color_picker_main_content_container);
        if (container != null) {
            int count = container.getChildCount();
            if (count >= 2) {
                View last = container.getChildAt(count - 1);
                View secondLast = container.getChildAt(count - 2);
                if (last != null) last.setVisibility(View.GONE);
                if (secondLast != null) secondLast.setVisibility(View.GONE);
            }
        }
    }
}
