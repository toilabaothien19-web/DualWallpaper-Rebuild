package de.dlyt.yanndroid.dualwallpaper.ui.activity;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import de.dlyt.yanndroid.dualwallpaper.R;
import dev.oneuiproject.oneui.layout.AppInfoLayout;

public class AboutActivity extends AppCompatActivity {

    private static final String GITHUB_URL = "https://github.com/Yanndroid/DualWallpaper";
    private static final String DONATE_URL = "https://paypal.me/YanndroidDev";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_about);

        AppInfoLayout appInfoLayout = findViewById(R.id.appInfoLayout);
        // Independent APK distribution: disable Google Play in-app update checks and network calls.
        appInfoLayout.setStatus(AppInfoLayout.NOT_UPDATEABLE);

        findViewById(R.id.about_source_code).setOnClickListener(v -> openExternalUrl(GITHUB_URL));
        findViewById(R.id.about_donate).setOnClickListener(v -> openExternalUrl(DONATE_URL));
    }

    private void openExternalUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.error_no_browser, Toast.LENGTH_SHORT).show();
        }
    }
}
