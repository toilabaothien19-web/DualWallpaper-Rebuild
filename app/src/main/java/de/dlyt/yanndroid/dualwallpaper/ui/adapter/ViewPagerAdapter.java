package de.dlyt.yanndroid.dualwallpaper.ui.adapter;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Point;
import android.util.DisplayMetrics;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import de.dlyt.yanndroid.dualwallpaper.R;
import de.dlyt.yanndroid.dualwallpaper.ui.dialog.WallpaperActionsDialog;
import de.dlyt.yanndroid.dualwallpaper.utils.BitmapUtil;
import de.dlyt.yanndroid.dualwallpaper.utils.DeviceUtil;
import de.dlyt.yanndroid.dualwallpaper.utils.WallpaperUtil;
import de.dlyt.yanndroid.dualwallpaper.utils.WallpaperUtil.WallpaperType;

public class ViewPagerAdapter extends RecyclerView.Adapter<ViewPagerAdapter.ViewHolder> {

    private static final ExecutorService PREVIEW_EXECUTOR = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "DualWallpaper-Preview");
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });

    private static final AtomicInteger REQUEST_SEQ = new AtomicInteger(0);

    private final Context mContext;
    private final WallpaperUtil mWallpaperUtil;

    public static class ViewHolder extends RecyclerView.ViewHolder {
        final ImageView lock_screen_preview;
        final ImageView home_screen_preview;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            lock_screen_preview = itemView.findViewById(R.id.lock_screen_preview);
            home_screen_preview = itemView.findViewById(R.id.home_screen_preview);
        }
    }

    public ViewPagerAdapter(Context context, WallpaperUtil wallpaperUtil) {
        super();
        this.mContext = context;
        this.mWallpaperUtil = wallpaperUtil;
    }

    public String getTitle(int position) {
        int[] stringRes = {R.string.theme_light, R.string.theme_dark};
        return mContext.getString(stringRes[position]);
    }

    @Override
    public int getItemCount() {
        return 2;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(LayoutInflater.from(mContext).inflate(R.layout.viewpager_page_layout, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        boolean isLightModeTab = position == 0;
        Point previewSize = computePreviewSize();
        applyPreviewSize(holder.lock_screen_preview, previewSize);
        applyPreviewSize(holder.home_screen_preview, previewSize);

        WallpaperType lockType = isLightModeTab ? WallpaperType.LOCK_LIGHT : WallpaperType.LOCK_DARK;
        WallpaperType homeType = isLightModeTab ? WallpaperType.HOME_LIGHT : WallpaperType.HOME_DARK;

        String themeLabel = mContext.getString(isLightModeTab ? R.string.theme_light : R.string.theme_dark);
        holder.lock_screen_preview.setContentDescription(
                mContext.getString(R.string.dialog_type_name_separator, mContext.getString(R.string.lock_screen), themeLabel));
        holder.home_screen_preview.setContentDescription(
                mContext.getString(R.string.dialog_type_name_separator, mContext.getString(R.string.home_screen), themeLabel));

        holder.lock_screen_preview.setOnClickListener(v -> showActionsDialog((ImageView) v, lockType, previewSize));
        holder.home_screen_preview.setOnClickListener(v -> showActionsDialog((ImageView) v, homeType, previewSize));

        updateImages(holder.lock_screen_preview, lockType, previewSize);
        updateImages(holder.home_screen_preview, homeType, previewSize);
    }

    private void updateImages(ImageView imageView, WallpaperType type, Point previewSize) {
        final int requestId = REQUEST_SEQ.incrementAndGet();
        imageView.setTag(requestId);

        final String path = mWallpaperUtil.getWallpaperTypePath(type);
        final int targetW = Math.max(1, previewSize.x);
        final int targetH = Math.max(1, previewSize.y);

        PREVIEW_EXECUTOR.execute(() -> {
            Bitmap scaledImage = BitmapUtil.decodeSampledBitmapFromFile(path, targetW, targetH);
            imageView.post(() -> {
                Object currentTag = imageView.getTag();
                if (!(currentTag instanceof Integer) || (Integer) currentTag != requestId) {
                    if (scaledImage != null && !scaledImage.isRecycled()) {
                        scaledImage.recycle();
                    }
                    return;
                }

                if (scaledImage == null) {
                    imageView.setBackgroundColor(Color.TRANSPARENT);
                    imageView.setImageBitmap(null);
                } else {
                    imageView.setImageBitmap(scaledImage);
                    imageView.setBackgroundColor(Color.BLACK);
                }
            });
        });
    }

    /**
     * Computes responsive preview card dimensions that maintain portrait device aspect ratio
     * without overflowing horizontally in landscape, tablet, or foldable layouts.
     */
    private Point computePreviewSize() {
        Point portraitSize = DeviceUtil.getPortraitDisplaySize(mContext);
        DisplayMetrics dm = mContext.getResources().getDisplayMetrics();
        int availableWidth = dm != null && dm.widthPixels > 0 ? dm.widthPixels : portraitSize.x;

        int maxCardWidth = Math.max(120, (int) (availableWidth / 2.8f));
        int desiredWidth = Math.min((int) (portraitSize.x / 2.8f), maxCardWidth);
        desiredWidth = Math.max(120, desiredWidth);

        float aspect = (float) portraitSize.y / (float) Math.max(1, portraitSize.x);
        int desiredHeight = Math.max(160, Math.round(desiredWidth * aspect));

        // Clamp height on short landscape viewports so both preview and controls stay accessible.
        if (dm != null && dm.heightPixels > 0) {
            int maxHeight = Math.max(200, (int) (dm.heightPixels * 0.45f));
            if (desiredHeight > maxHeight) {
                desiredHeight = maxHeight;
                desiredWidth = Math.max(100, Math.round(desiredHeight / aspect));
            }
        }
        return new Point(desiredWidth, desiredHeight);
    }

    private void applyPreviewSize(ImageView imageView, Point previewSize) {
        ViewGroup.LayoutParams params = imageView.getLayoutParams();
        if (params != null && (params.width != previewSize.x || params.height != previewSize.y)) {
            params.width = previewSize.x;
            params.height = previewSize.y;
            imageView.setLayoutParams(params);
        }
    }

    private void showActionsDialog(ImageView imageView, WallpaperType type, Point previewSize) {
        boolean exists = mWallpaperUtil.hasWallpaper(type);

        new WallpaperActionsDialog(mContext, mWallpaperUtil, type, exists, new WallpaperActionsDialog.Callback() {
            @Override
            public void onDone() {
                updateImages(imageView, type, previewSize);
            }

            @Override
            public void onDelete() {
                mWallpaperUtil.deleteWallpaper(type, () -> updateImages(imageView, type, previewSize));
            }
        }).show();
    }
}
