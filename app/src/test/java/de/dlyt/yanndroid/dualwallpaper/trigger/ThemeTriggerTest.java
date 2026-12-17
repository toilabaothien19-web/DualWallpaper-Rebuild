package de.dlyt.yanndroid.dualwallpaper.trigger;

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
}
