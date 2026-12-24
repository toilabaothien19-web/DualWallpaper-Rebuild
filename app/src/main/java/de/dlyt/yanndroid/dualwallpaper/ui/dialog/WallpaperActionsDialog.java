package de.dlyt.yanndroid.dualwallpaper.ui.dialog;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.DialogInterface;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import de.dlyt.yanndroid.dualwallpaper.R;
import de.dlyt.yanndroid.dualwallpaper.ui.activity.MainActivity;
import de.dlyt.yanndroid.dualwallpaper.utils.BitmapUtil;
import de.dlyt.yanndroid.dualwallpaper.utils.WallpaperUtil;
import de.dlyt.yanndroid.dualwallpaper.utils.WallpaperUtil.WallpaperType;
import dev.oneuiproject.oneui.utils.DialogUtils;

public class WallpaperActionsDialog {

    private static final ExecutorService COLOR_SAMPLE_EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    public interface Callback {
        void onDone();

        void onDelete();
    }

    private final Context mContext;
    private final WallpaperUtil mWallpaperUtil;
    private final WallpaperType mType;
    private final AlertDialog mDialog;
    private final Callback mCallback;

    public WallpaperActionsDialog(Context context, WallpaperUtil wallpaperUtil, WallpaperType type, boolean deleteButton, Callback callback) {
        this.mContext = context;
        this.mWallpaperUtil = wallpaperUtil;
        this.mType = type;
        this.mCallback = callback;

        List<CharSequence> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();

        labels.add(mContext.getString(R.string.dialog_pick_new_image));
        actions.add(this::actionPickNew);

        WallpaperType oppositeTheme = type.oppositeTheme();
        if (mWallpaperUtil.hasWallpaper(oppositeTheme)) {
            int copyLabelRes = oppositeTheme.light
                    ? R.string.dialog_copy_from_light
                    : R.string.dialog_copy_from_dark;
            labels.add(mContext.getString(copyLabelRes));
            actions.add(() -> actionCopyFrom(oppositeTheme));
        }

        if (!type.home) {
            WallpaperType sameThemeHome = type.light ? WallpaperType.HOME_LIGHT : WallpaperType.HOME_DARK;
            if (mWallpaperUtil.hasWallpaper(sameThemeHome)) {
                labels.add(mContext.getString(R.string.dialog_copy_from_home));
                actions.add(() -> actionCopyFrom(sameThemeHome));
            }
        }

        labels.add(mContext.getString(R.string.dialog_plain_color));
        actions.add(this::actionPlainColor);

        labels.add(mContext.getString(R.string.dialog_gradient_color));
        actions.add(this::actionGradientColor);

        AlertDialog.Builder dialogBuilder = new AlertDialog.Builder(mContext)
                .setTitle(mContext.getString(R.string.dialog_type_name_separator,
                        type.home ? mContext.getString(R.string.home_screen) : mContext.getString(R.string.lock_screen),
                        type.light ? mContext.getString(R.string.theme_light) : mContext.getString(R.string.theme_dark)))
                .setNegativeButton(dev.oneuiproject.oneui.design.R.string.oui_common_cancel, null)
                .setItems(labels.toArray(new CharSequence[0]), (dialog, which) -> {
                    if (which >= 0 && which < actions.size()) {
                        actions.get(which).run();
                    }
                });

        if (deleteButton) {
            dialogBuilder.setPositiveButton(R.string.dialog_delete, (dialog, which) -> mCallback.onDelete());
        }

        mDialog = dialogBuilder.create();
    }

    public void show() {
        mDialog.show();
        if (mDialog.getButton(DialogInterface.BUTTON_POSITIVE) != null) {
            DialogUtils.setDialogButtonTextColor(mDialog, AlertDialog.BUTTON_POSITIVE,
                    mContext.getColor(dev.oneuiproject.oneui.design.R.color.oui_functional_red_color));
        }
    }

    private void actionPickNew() {
        Activity activity = resolveActivity(mContext);
        if (activity instanceof MainActivity) {
            ((MainActivity) activity).launchPhotoPicker(mType);
        } else {
            Toast.makeText(mContext, R.string.error_saving_wallpaper, Toast.LENGTH_SHORT).show();
        }
    }

    private void actionCopyFrom(WallpaperType sourceType) {
        Activity activity = resolveActivity(mContext);
        if (activity instanceof MainActivity) {
            String sourcePath = mWallpaperUtil.getWallpaperTypePath(sourceType);
            ((MainActivity) activity).launchCropFromFile(sourcePath, mType, true);
        } else {
            Toast.makeText(mContext, R.string.error_saving_wallpaper, Toast.LENGTH_SHORT).show();
        }
    }

    private void actionPlainColor() {
        final String path = mWallpaperUtil.getWallpaperTypePath(mType);
        COLOR_SAMPLE_EXECUTOR.execute(() -> {
            int sampledColor = BitmapUtil.sampleTopLeftColor(path, Color.BLACK);
            MAIN_HANDLER.post(() -> {
                Activity activity = resolveActivity(mContext);
                if (activity != null && (activity.isFinishing() || activity.isDestroyed())) {
                    return;
                }
                new ColorPickerDialog(mContext, color -> mWallpaperUtil.savePlainColor(color, mType, new WallpaperUtil.SaveCallback() {
                    @Override
                    public void onSuccess(WallpaperType type) {
                        mCallback.onDone();
                    }

                    @Override
                    public void onError(Exception e) {
                        Toast.makeText(mContext, R.string.error_saving_wallpaper, Toast.LENGTH_SHORT).show();
                    }
                }), sampledColor).show();
            });
        });
    }

    private void actionGradientColor() {
        new GradientPickerDialog(mContext, (startColor, endColor) -> mWallpaperUtil.saveGradientColor(startColor, endColor, mType, new WallpaperUtil.SaveCallback() {
            @Override
            public void onSuccess(WallpaperType type) {
                mCallback.onDone();
            }

            @Override
            public void onError(Exception e) {
                Toast.makeText(mContext, R.string.error_saving_wallpaper, Toast.LENGTH_SHORT).show();
            }
        })).show();
    }

    @Nullable
    private static Activity resolveActivity(Context context) {
        Context current = context;
        while (current instanceof ContextWrapper) {
            if (current instanceof Activity) {
                return (Activity) current;
            }
            current = ((ContextWrapper) current).getBaseContext();
        }
        return null;
    }
}
