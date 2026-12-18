package de.dlyt.yanndroid.dualwallpaper.trigger;

import android.app.UiModeManager;
import android.content.res.Configuration;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ThemeTriggerTest {

    @Test
    public void isNowDark_masksUnrelatedUiModeBits() {
        Configuration darkNormal = new Configuration();
        darkNormal.uiMode = Configuration.UI_MODE_NIGHT_YES | Configuration.UI_MODE_TYPE_NORMAL;
        assertTrue(ThemeTrigger.isNowDark(darkNormal));

        Configuration darkDesk = new Configuration();
        darkDesk.uiMode = Configuration.UI_MODE_NIGHT_YES | Configuration.UI_MODE_TYPE_DESK;
        assertTrue(ThemeTrigger.isNowDark(darkDesk));

        Configuration lightCar = new Configuration();
        lightCar.uiMode = Configuration.UI_MODE_NIGHT_NO | Configuration.UI_MODE_TYPE_CAR;
        assertFalse(ThemeTrigger.isNowDark(lightCar));

        Configuration undefined = new Configuration();
        undefined.uiMode = Configuration.UI_MODE_NIGHT_UNDEFINED;
        assertFalse(ThemeTrigger.isNowDark(undefined));
    }

    @Test
    public void isNowDark_nullConfiguration_returnsFalse() {
        assertFalse(ThemeTrigger.isNowDark((Configuration) null));
    }

    @Test
    public void resolveSystemNightMode_authoritativeUiModeManagerAndScheduledFallback() {
        // UiModeManager.MODE_NIGHT_YES immediately reports Dark even if Configuration hasn't refreshed yet
        assertTrue(ThemeTrigger.resolveSystemNightMode(
                Configuration.UI_MODE_NIGHT_NO, UiModeManager.MODE_NIGHT_YES, false));

        // UiModeManager.MODE_NIGHT_NO immediately reports Light when Battery Saver is OFF
        assertFalse(ThemeTrigger.resolveSystemNightMode(
                Configuration.UI_MODE_NIGHT_YES, UiModeManager.MODE_NIGHT_NO, false));

        // Battery Saver ON while UiModeManager is MODE_NIGHT_NO -> defer to Configuration.uiMode
        assertTrue(ThemeTrigger.resolveSystemNightMode(
                Configuration.UI_MODE_NIGHT_YES, UiModeManager.MODE_NIGHT_NO, true));

        // Scheduled Dark Mode (MODE_NIGHT_AUTO = 0 or MODE_NIGHT_CUSTOM = 3) -> resolve via Configuration.uiMode
        assertFalse(ThemeTrigger.resolveSystemNightMode(
                Configuration.UI_MODE_NIGHT_NO, UiModeManager.MODE_NIGHT_AUTO, false));
        assertTrue(ThemeTrigger.resolveSystemNightMode(
                Configuration.UI_MODE_NIGHT_YES, UiModeManager.MODE_NIGHT_AUTO, false));
        assertFalse(ThemeTrigger.resolveSystemNightMode(
                Configuration.UI_MODE_NIGHT_NO, 3 /* MODE_NIGHT_CUSTOM */, false));
        assertTrue(ThemeTrigger.resolveSystemNightMode(
                Configuration.UI_MODE_NIGHT_YES, 3 /* MODE_NIGHT_CUSTOM */, false));
    }
}
