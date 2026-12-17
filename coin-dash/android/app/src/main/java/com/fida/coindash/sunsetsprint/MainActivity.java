package com.fida.coindash.sunsetsprint;

import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.TextView;

import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.getcapacitor.BridgeActivity;

/**
 * 1.0.3 DIAGNOSTIC BUILD.
 *
 * 1.0.2 blink-closed on Fida's Redmi Note 11 with no error screen: its
 * fallback only wrapped super.load(), so a crash in onCreate (splash
 * install, plugin registration, Bridge/WebView setup) or in an
 * app-level ContentProvider was invisible.
 *
 * This build isolates the failing layer:
 *  - SplashScreen.installSplashScreen() and EdgeToEdge removed.
 *  - The WHOLE onCreate path is wrapped; every step updates `stage`,
 *    and any failure shows the stage + error on screen.
 *  - AdMob/WorkManager auto-init providers removed in the manifest
 *    (MobileAds.initialize is still called by CoinAdsPlugin).
 * If this build still blink-closes with no error screen, the failure
 * is before Java activity code runs (provider/native/MIUI layer).
 */
public class MainActivity extends BridgeActivity {

    private String stage = "onCreate start";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        try {
            stage = "register CoinAdsPlugin";
            registerPlugin(CoinAdsPlugin.class);
            stage = "register CoinBillingPlugin";
            registerPlugin(CoinBillingPlugin.class);
            stage = "super.onCreate (Capacitor Bridge + WebView)";
            super.onCreate(savedInstanceState);
            stage = "fullscreen styling";
            try {
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                WindowInsetsControllerCompat controller =
                        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
                controller.hide(WindowInsetsCompat.Type.systemBars());
                controller.setSystemBarsBehavior(
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            } catch (Throwable ignored) {
                // Full-screen styling is cosmetic — never block the game on it.
            }
            stage = "onCreate done";
        } catch (Throwable t) {
            showError(stage, t);
        }
    }

    @Override
    protected void load() {
        try {
            super.load();
        } catch (Throwable t) {
            showError("load (Capacitor Bridge load)", t);
        }
    }

    private void showError(String failedStage, Throwable t) {
        // Never blink-close silently: show what failed so it can be reported.
        try {
            TextView tv = new TextView(this);
            tv.setText("Coin Dash start nahi ho saka.\n\n"
                    + "Is screen ka screenshot bhej dein.\n\n"
                    + "Version: 1.0.3 (diagnostic)\n"
                    + "Stage: " + failedStage + "\n"
                    + "Error: " + t.getClass().getName() + ": "
                    + String.valueOf(t.getMessage()));
            tv.setTextColor(Color.WHITE);
            tv.setBackgroundColor(Color.rgb(24, 10, 52));
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(48, 48, 48, 48);
            tv.setTextSize(16);
            setContentView(tv);
        } catch (Throwable ignored) {
        }
    }
}
