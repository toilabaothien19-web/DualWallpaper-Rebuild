# DualWallpaper Reborn ProGuard / R8 Rules

# Preserve Android manifest-declared components
-keep public class de.dlyt.yanndroid.dualwallpaper.BootReceiver
-keep public class de.dlyt.yanndroid.dualwallpaper.trigger.DualWallpaperService
-keep public class de.dlyt.yanndroid.dualwallpaper.trigger.TimeTrigger
-keep public class de.dlyt.yanndroid.dualwallpaper.ui.activity.MainActivity
-keep public class de.dlyt.yanndroid.dualwallpaper.ui.activity.AboutActivity
-keep public class de.dlyt.yanndroid.dualwallpaper.ui.activity.CropWallpaperActivity
-keep public class de.dlyt.yanndroid.dualwallpaper.ui.view.CropImageView
-keep public class de.dlyt.yanndroid.dualwallpaper.ui.fragment.PreferencesFragment

# Preserve stack trace line numbers for diagnostics
-keepattributes SourceFile,LineNumberTable