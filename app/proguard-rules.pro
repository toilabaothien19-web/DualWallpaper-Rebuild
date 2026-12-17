# DualWallpaper Reborn ProGuard / R8 Rules

# Preserve Android manifest-declared components
-keep public class de.dlyt.yanndroid.dualwallpaper.BootReceiver
-keep public class de.dlyt.yanndroid.dualwallpaper.trigger.DualWallpaperService
-keep public class de.dlyt.yanndroid.dualwallpaper.trigger.DualWallpaperTileService
-keep public class de.dlyt.yanndroid.dualwallpaper.ui.activity.ShortcutActionActivity
-keep public class de.dlyt.yanndroid.dualwallpaper.trigger.TimeTrigger
-keep public class de.dlyt.yanndroid.dualwallpaper.ui.activity.MainActivity
-keep public class de.dlyt.yanndroid.dualwallpaper.ui.activity.AboutActivity
-keep public class de.dlyt.yanndroid.dualwallpaper.ui.activity.CropWallpaperActivity
-keep public class de.dlyt.yanndroid.dualwallpaper.ui.view.CropImageView
-keep public class de.dlyt.yanndroid.dualwallpaper.ui.fragment.PreferencesFragment
-keep class de.dlyt.yanndroid.dualwallpaper.utils.GitHubUpdater { *; }
-keep class de.dlyt.yanndroid.dualwallpaper.utils.GitHubUpdater$* { *; }

# Preserve stack trace line numbers for diagnostics
-keepattributes SourceFile,LineNumberTable

# Strip verbose/debug/info logs from release builds
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}