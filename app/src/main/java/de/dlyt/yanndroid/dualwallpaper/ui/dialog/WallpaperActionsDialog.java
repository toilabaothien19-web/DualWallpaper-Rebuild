package de.dlyt.yanndroid.dualwallpaper.ui.dialog;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import java.io.FileNotFoundException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import de.dlyt.yanndroid.dualwallpaper.R;
import de.dlyt.yanndroid.dualwallpaper.ui.activity.MainActivity;
import de.dlyt.yanndroid.dualwallpaper.utils.BitmapUtil;
import de.dlyt.yanndroid.dualwallpaper.utils.DeviceUtil;
import de.dlyt.yanndroid.dualwallpaper.utils.WallpaperUtil;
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
    private final WallpaperUtil.WallpaperType mType;
    private final AlertDialog mDialog;
    private final Callback mCallback;

    public WallpaperActionsDialog(Context context, WallpaperUtil wallpaperUtil, WallpaperUtil.WallpaperType type, boolean deleteButton, Callback callback) {
        this.mContext = context;
        this.mWallpaperUtil = wallpaperUtil;
        this.mType = type;
        this.mCallback = callback;

        boolean canUseCurrent = DeviceUtil.isLegacyStoragePermissionSupported();
        CharSequence[] items = canUseCurrent
                ? new CharSequence[]{
                        mContext.getString(R.string.dialog_pick_new_image),
                        mContext.getString(R.string.dialog_use_current),
                        mContext.getString(R.string.dialog_plain_color),
                        mContext.getString(R.string.dialog_gradient_color)
                }
                : new CharSequence[]{
                        mContext.getString(R.string.dialog_pick_new_image),
                        mContext.getString(R.string.dialog_plain_color),
                        mContext.getString(R.string.dialog_gradient_color)
                };

        AlertDialog.Builder dialogBuilder = new AlertDialog.Builder(mContext)
                .setTitle(mContext.getString(R.string.dialog_type_name_separator,
                        type.home ? mContext.getString(R.string.home_screen) : mContext.getString(R.string.lock_screen),
                        type.light ? mContext.getString(R.string.theme_light) : mContext.getString(R.string.theme_dark)))
                .setNegativeButton(dev.oneuiproject.oneui.design.R.string.oui_common_cancel, null)
                .setItems(items, (dialog, which) -> {
                    if (canUseCurrent) {
                        switch (which) {
                            case 0:
                                actionPickNew();
                                break;
                            case 1:
                                actionUseCurrent();
                                break;
                            case 2:
                                actionPlainColor();
                                break;
                            case 3:
                                actionGradientColor();
                                break;
                        }
                    } else {
                        switch (which) {
                            case 0:
                                actionPickNew();
                                break;
                            case 1:
                                actionPlainColor();
                                break;
                            case 2:
                                actionGradientColor();
                                break;
                        }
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
            DialogUtils.setDialogButtonTextColor(mDialog, AlertDialog.BUTTON_POSITIVE, mContext.getColor(dev.oneuiproject.oneui.design.R.color.oui_functional_red_color));
        }
    }

    private void actionUseCurrent() {
        if (!DeviceUtil.isLegacyStoragePermissionSupported()) {
            Toast.makeText(mContext, R.string.error_use_current_android13, Toast.LENGTH_LONG).show();
            return;
        }
        if (!DeviceUtil.hasStoragePermission(mContext)) {
            Activity activity = resolveActivity(mContext);
            if (activity != null) {
                DeviceUtil.requestStoragePermission(activity);
            }
            Toast.makeText(mContext, R.string.error_storage_permission_not_granted, Toast.LENGTH_SHORT).show();
            return;
        }

        mWallpaperUtil.saveFromCurrent(mType, new WallpaperUtil.SaveCallback() {
            @Override
            public void onSuccess(WallpaperUtil.WallpaperType type) {
                mCallback.onDone();
            }

            @Override
            public void onError(Exception e) {
                int errorMsg = R.string.error_saving_wallpaper;
                if (e instanceof WallpaperUtil.Android13WallpaperAccessException) {
                    errorMsg = R.string.error_use_current_android13;
                } else if (e instanceof SecurityException) {
                    Activity activity = resolveActivity(mContext);
                    if (activity != null && DeviceUtil.isLegacyStoragePermissionSupported()) {
                        DeviceUtil.requestStoragePermission(activity);
                    }
                    errorMsg = R.string.error_storage_permission_not_granted;
                } else if (e instanceof FileNotFoundException) {
                    errorMsg = R.string.error_wallpaper_not_supported;
                }
                Toast.makeText(mContext, errorMsg, Toast.LENGTH_SHORT).show();
            }
        });
    }

    @SuppressWarnings("deprecation")
    private void actionPickNew() {
        Activity activity = resolveActivity(mContext);
        if (activity == null) {
            Toast.makeText(mContext, R.string.error_saving_wallpaper, Toast.LENGTH_SHORT).show();
            return;
        }

        Intent intent;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Android 13+ system Photo Picker requires zero storage permissions.
            intent = new Intent(MediaStore.ACTION_PICK_IMAGES);
            intent.setType("image/*");
        } else {
            intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("image/*");
        }

        int requestCode = MainActivity.PICKER_REQUEST_CODE + mType.index;
        try {
            activity.startActivityForResult(intent, requestCode);
        } catch (ActivityNotFoundException | SecurityException e) {
            Intent fallback = new Intent(Intent.ACTION_GET_CONTENT);
            fallback.setType("image/*");
            try {
                activity.startActivityForResult(fallback, requestCode);
            } catch (ActivityNotFoundException | SecurityException ex) {
                Toast.makeText(mContext, R.string.error_saving_wallpaper, Toast.LENGTH_SHORT).show();
            }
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
                    public void onSuccess(WallpaperUtil.WallpaperType type) {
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
            public void onSuccess(WallpaperUtil.WallpaperType type) {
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
