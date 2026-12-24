package de.dlyt.yanndroid.dualwallpaper.ui.dialog;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.AppCompatImageView;

import java.util.Random;

import de.dlyt.yanndroid.dualwallpaper.R;

public class GradientPickerDialog {

    public interface Callback {
        void onDone(int startColor, int endColor);
    }

    private final Context mContext;
    private final AlertDialog mDialog;
    private final Callback mCallback;
    private final Random mRandom = new Random();

    private final ImageView mPreviewImage;
    private final AppCompatImageView mStartPick;
    private final AppCompatImageView mEndPick;

    private int mStartColor;
    private int mEndColor;

    public GradientPickerDialog(Context context, Callback callback) {
        this.mContext = context;
        this.mCallback = callback;
        randomColor();

        View content = LayoutInflater.from(this.mContext).inflate(R.layout.dialog_gradient_picker, null);
        mPreviewImage = content.findViewById(R.id.gradient_preview);
        mStartPick = content.findViewById(R.id.gradient_start_pick);
        mEndPick = content.findViewById(R.id.gradient_end_pick);

        mStartPick.setOnClickListener(v -> new ColorPickerDialog(mContext, color -> {
            mStartColor = color;
            updatePreview();
        }, mStartColor).show());

        mEndPick.setOnClickListener(v -> new ColorPickerDialog(mContext, color -> {
            mEndColor = color;
            updatePreview();
        }, mEndColor).show());

        View randomButton = content.findViewById(R.id.gradient_random);
        if (randomButton != null) {
            randomButton.setOnClickListener(v -> {
                randomColor();
                updatePreview();
            });
        }

        this.mDialog = new AlertDialog.Builder(mContext)
                .setTitle(R.string.dialog_gradient_color)
                .setView(content)
                .setNegativeButton(dev.oneuiproject.oneui.design.R.string.oui_common_cancel, null)
                .setPositiveButton(dev.oneuiproject.oneui.design.R.string.oui_common_done, (dialog, which) -> mCallback.onDone(mStartColor, mEndColor))
                .create();
    }

    public void show() {
        mDialog.show();
        updatePreview();
    }

    private void randomColor() {
        mStartColor = Color.rgb(mRandom.nextInt(256), mRandom.nextInt(256), mRandom.nextInt(256));
        mEndColor = Color.rgb(mRandom.nextInt(256), mRandom.nextInt(256), mRandom.nextInt(256));
    }

    /**
     * Uses a lightweight hardware-accelerated GradientDrawable for zero-bitmap-allocation
     * instant preview updates.
     */
    private void updatePreview() {
        GradientDrawable previewDrawable = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{mStartColor, mEndColor}
        );
        mPreviewImage.setImageDrawable(previewDrawable);
        mStartPick.setImageDrawable(getPickIcon(mStartColor));
        mEndPick.setImageDrawable(getPickIcon(mEndColor));
    }

    private Drawable getPickIcon(int color) {
        Drawable raw = mContext.getDrawable(dev.oneuiproject.oneui.design.R.drawable.oui_preference_color_picker_preview);
        if (raw instanceof GradientDrawable) {
            GradientDrawable drawable = (GradientDrawable) raw.mutate();
            drawable.setColor(color);
            return drawable;
        }
        GradientDrawable fallback = new GradientDrawable();
        fallback.setShape(GradientDrawable.OVAL);
        fallback.setColor(color);
        return fallback;
    }
}
