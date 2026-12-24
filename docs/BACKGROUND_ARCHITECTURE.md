# Background Architecture Modernization

## 1. Original v2.0.2 Background Call Graph

```
MainActivity.onCreate() ───────┐
PreferencesFragment (switch) ──┼──► TriggerUtil.startThemeTrigger(ctx)
PreferencesFragment (mode) ────┤         ├─► TimeTrigger.stop(ctx)
BootReceiver.onReceive() ──────┘         └─► ThemeTrigger.start(ctx)
                                               └─► startForegroundService(ThemeTrigger)
                                                     ├─ Spawns separate process (:ws)
                                                     ├─ onCreate() → loadWallpapers() [MAIN THREAD]
                                                     ├─ onStartCommand() → startForeground(3000, notif)
                                                     │   └─► LISTED IN SAMSUNG ACTIVE APPS 24/7
                                                     └─ onConfigurationChanged() → loadWallpapers() [MAIN THREAD]
```

### Why `:ws` Process and Foreground Service Were Flawed
1. **Active Apps / Task Manager entry**: Any service calling `startForeground()` is permanently listed in Android 13+ Task Manager / Samsung One UI "Active apps" with a timer and Stop button, even when notifications are hidden.
2. **Extra OS process (`:ws`)**: Kept a second Dalvik/ART heap resident 24/7 and broke `SharedPreferences` coherence across processes (`PreferenceManager.getDefaultSharedPreferences` is not multi-process safe).
3. **Android 12–15 incompatibilities**:
   - Calling `startForegroundService()` from `BootReceiver` triggers `ForegroundServiceStartNotAllowedException` on Android 12+/14+.
   - Targeting Android 14 (API 34) requires a declared `android:foregroundServiceType`; no valid FGS type exists for passive system dark-mode observation.
4. **OEM battery killing (Upstream #15)**: Samsung Device Care, MIUI PowerKeeper, and OnePlus battery optimizers aggressively kill long-running FGS processes, causing scheduled dark mode switches to be missed.

---

## 2. Evaluation of Architecture Alternatives

### Option A — Optimize `ThemeTrigger` without Foreground Service
- **Findings**: Android prohibits manifest-declared `BroadcastReceiver` registration for `android.intent.action.CONFIGURATION_CHANGED`. A regular background `Service` is killed within ~1 minute of leaving the foreground (Android 8.0+ Background Execution Limits). Periodic `WorkManager` has a 15-minute minimum interval and cannot provide instant theme switching.
- **Verdict**: **Not viable** for immediate theme-driven switching without a Foreground Service.

### Option B — Pure `WallpaperService` (Live Wallpaper Only)
- **Findings**: `WallpaperService` is bound by Android's `WallpaperManagerService` (`BIND_WALLPAPER`) — it is **NOT** a Foreground Service, requires **NO** notification, **NO** `FOREGROUND_SERVICE` permission, and does **NOT** appear in Samsung Active Apps. It automatically receives `onConfigurationChanged(Configuration)` even when the app UI is closed and across scheduled dark mode changes.
- **Limitation of pure Option B alone**: A single `WallpaperService` surface renders on the Home Screen (or identically on Home + Lock if shared); by itself, it cannot render a *different* static Lock Screen wallpaper if the user wants distinct Home & Lock profiles unless paired with `WallpaperManager.FLAG_LOCK`.

### Option C — Hybrid Architecture (SELECTED)
Combine an event-driven `WallpaperService` (`DualWallpaperService`) with independent `WallpaperManager.FLAG_LOCK` synchronization and a modernized `TimeTrigger`:

```
                 ┌──────────────────────────────────────────────────┐
                 │  System Dark/Light Mode Change (or TimeTrigger)  │
                 └───────────────────────┬──────────────────────────┘
                                         │
             ┌───────────────────────────┴───────────────────────────┐
             ▼                                                       ▼
   Device Theme Mode (Default)                             Scheduled Time Mode
   ┌─────────────────────────────────────────┐    ┌─────────────────────────────────────────┐
   │ DualWallpaperService (WallpaperService) │    │ TimeTrigger (AlarmManager + goAsync())  │
   │ - System-bound via BIND_WALLPAPER       │    │ - setExactAndAllowWhileIdle() / fallback│
   │ - Main process (no :ws)                 │    │ - Reschedules next transition on fire   │
   │ - NO startForeground(), NO Active Apps  │    │ - Recovers on BOOT/TIME_SET/TIMEZONE    │
   │ - 0 FPS idle (draws only on change)     │    │ - If Live Wallpaper active:             │
   │ - Home: renders HOME_LIGHT / HOME_DARK  │    │     refreshes DualWallpaperService Home │
   │ - Lock: async WallpaperManager FLAG_LOCK│    │     + updates FLAG_LOCK via WallpaperMgr│
   │   (only if LOCK_LIGHT/DARK configured)  │    │ - If static wallpaper:                  │
   │ - Calls onComputeColors()/notifyColors  │    │     updates FLAG_SYSTEM + FLAG_LOCK     │
   └─────────────────────────────────────────┘    └─────────────────────────────────────────┘
```

## 3. How Four Independent Profiles Are Preserved

| Profile | Storage Path | Rendering / Application Path |
|---|---|---|
| Light Home | `<filesDir>/wallpaper_home_light` | Rendered directly on `DualWallpaperService.Engine` canvas (or `FLAG_SYSTEM` in static Time mode) |
| Dark Home | `<filesDir>/wallpaper_home_dark` | Rendered directly on `DualWallpaperService.Engine` canvas (or `FLAG_SYSTEM` in static Time mode) |
| Light Lock | `<filesDir>/wallpaper_lock_light` | Applied independently via `WallpaperManager.setStream(..., FLAG_LOCK)` on background executor |
| Dark Lock | `<filesDir>/wallpaper_lock_dark` | Applied independently via `WallpaperManager.setStream(..., FLAG_LOCK)` on background executor |

- **Key platform behavior**: On Android 7.0+ (API 24+), calling `WallpaperManager.setStream(..., WallpaperManager.FLAG_LOCK)` sets an independent static Lock Screen wallpaper **without disturbing** an active Live Wallpaper (`WallpaperService`) on the Home Screen (`FLAG_SYSTEM`).
- **Unset Lock Screen preservation (Upstream #12)**: If a user leaves both Lock Screen slots empty (e.g., to keep Samsung Dynamic Lock Screen), DualWallpaper never invokes `WallpaperManager.setStream(..., FLAG_LOCK)`.

## 4. Process & Lifecycle Distinctions

- **Foreground Service (`ThemeTrigger` — REMOVED)**: Started by app via `startForegroundService()`, displayed in Samsung Active Apps, requires `FOREGROUND_SERVICE` + `POST_NOTIFICATIONS`, blocked from background launch on Android 12+/14+.
- **System-Bound `WallpaperService` (`DualWallpaperService` — ADDED)**: Bound by Android `WallpaperManagerService` via `BIND_WALLPAPER`. The app process runs at wallpaper-service priority while active (as required by Android for any Live Wallpaper), **does not appear in Active Apps / FGS Task Manager**, requires no foreground notification, and consumes ~0% CPU when idle because drawing is strictly event-driven.
- **Explicit User Force-Stop**: If a user explicitly executes Force Stop in Android App Info, Android puts the app into the stopped state and resets/stops its wallpaper/alarms until the user reopens the app or re-selects the wallpaper. This is an unavoidable Android platform security boundary.
