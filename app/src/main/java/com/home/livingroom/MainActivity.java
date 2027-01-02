package com.home.livingroom;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.AudioManager;
import android.media.tv.TvContract;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.KeyEvent;
import android.widget.FrameLayout;

import java.util.Objects;

/**
 * Pure-Java Google TV / Android TV home screen launcher (no WebView, no HTML, zero libraries).
 */
public class MainActivity extends Activity {

    private PrefsStore prefs;
    private WeatherService weather;
    private RoomView roomView;
    private ClockOverlayView clockView;
    private AppRowView appRowView;
    private SettingsOverlayView settingsView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        prefs = new PrefsStore(this);
        weather = new WeatherService(prefs, () -> {
            if (clockView != null) clockView.updateText();
            if (roomView != null) roomView.invalidateWindowStill();
            if (settingsView != null) settingsView.refreshIfOpen();
        });

        DisplayMetrics dm = getResources().getDisplayMetrics();
        int topMargin = Math.round(dm.heightPixels * 0.035f);
        int rightMargin = Math.round(dm.widthPixels * 0.03f);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        root.setClipChildren(false);

        roomView = new RoomView(this, weather);
        root.addView(roomView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        clockView = new ClockOverlayView(this, weather);
        FrameLayout.LayoutParams clockLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END);
        clockLp.topMargin = topMargin;
        clockLp.rightMargin = rightMargin;
        root.addView(clockView, clockLp);

        appRowView = new AppRowView(this, prefs, new AppRowView.Actions() {
            @Override
            public void onLaunchApp(String pkg) {
                launchPkg(pkg);
            }

            @Override
            public void onOpenTvSettings() {
                start(new Intent(Settings.ACTION_SETTINGS));
            }

            @Override
            public void onOpenAfterglowSettings() {
                settingsView.open();
            }
        });
        root.addView(appRowView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        settingsView = new SettingsOverlayView(this, prefs, weather, new SettingsOverlayView.Listener() {
            @Override
            public void onPrefsChanged() {
                roomView.invalidateWindowStill();
                clockView.updateText();
            }

            @Override
            public void onClosed() {
                clockView.updateText();
            }
        });
        root.addView(settingsView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        setContentView(root);
        applyPreviewIntent(getIntent());
        weather.start();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        applyPreviewIntent(intent);
    }

    private void applyPreviewIntent(Intent intent) {
        Double prevLat = (weather.overrides.lat != null && weather.overrides.lon != null) ? weather.overrides.lat : null;
        Double prevLon = prevLat != null ? weather.overrides.lon : null;
        if (!weather.overrides.applyFromIntent(intent)) return;
        Double curLat = (weather.overrides.lat != null && weather.overrides.lon != null) ? weather.overrides.lat : null;
        Double curLon = curLat != null ? weather.overrides.lon : null;
        boolean locChanged = !Objects.equals(prevLat, curLat) || !Objects.equals(prevLon, curLon);
        if (locChanged) {
            weather.clearWeatherSnapshot();
        }
        roomView.onPreviewApplied();
        clockView.updateText();
        if (locChanged) {
            weather.fetchWeather();
            weather.findScenery();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        roomView.onShow();
        clockView.start();
        appRowView.reloadApps();
    }

    @Override
    protected void onPause() {
        super.onPause();
        // Pause animation and release offscreen bitmaps so foreground apps get maximum RAM/GPU
        appRowView.resetOkState();
        appRowView.onBack();
        roomView.onHide();
        clockView.stop();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        weather.destroy();
        appRowView.destroy();
    }

    @Override
    public void onBackPressed() {
        if (settingsView.isOpen()) {
            settingsView.onBack();
        } else {
            appRowView.onBack();
        }
        // Home screen: never finish() on Back
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        boolean up = e.getAction() == KeyEvent.ACTION_UP;
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        int code = e.getKeyCode();

        // System / hardware remote buttons handled globally
        switch (code) {
            case KeyEvent.KEYCODE_SETTINGS:
            case KeyEvent.KEYCODE_NOTIFICATION: // Google TV / TCL Settings (⚙) / Dashboard button
                if (up) start(new Intent(Settings.ACTION_SETTINGS));
                return true;
            case KeyEvent.KEYCODE_MENU:
            case KeyEvent.KEYCODE_INFO:
                if (up) {
                    if (settingsView.isOpen()) settingsView.close();
                    else if (!appRowView.isMoving()) {
                        appRowView.resetOkState();
                        settingsView.open();
                    }
                }
                return true;
            case 4062: // TCL remote Netflix button
                if (up && !e.isCanceled()) launchAppShortcut("com.netflix.ninja");
                return true;
            case 4099: // TCL remote Prime Video button
                if (up && !e.isCanceled()) launchAppShortcut("com.amazon.amazonvideo.livingroom");
                return true;
            case KeyEvent.KEYCODE_BUTTON_3: // 190: TCL remote YouTube button
                if (up && !e.isCanceled()) launchAppShortcut("com.google.android.youtube.tv");
                return true;
            case 4160: // TCL remote Apple TV button
                if (up && !e.isCanceled()) launchAppShortcut("com.apple.atve.androidtv.appletv");
                return true;
            case 4163: // TCL remote Pluto TV button
                if (up && !e.isCanceled()) launchAppShortcut("tv.pluto.android");
                return true;
            case KeyEvent.KEYCODE_SEARCH:
                if (up && !e.isCanceled()) start(new Intent(Intent.ACTION_ASSIST));
                return true;
            case 4001: // TCL remote TV icon (Live TV / EPG) button
            case KeyEvent.KEYCODE_GUIDE:
            case KeyEvent.KEYCODE_TV:
            case KeyEvent.KEYCODE_DVR:
                if (up && !e.isCanceled()) launchLiveTv();
                return true;
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
            case KeyEvent.KEYCODE_MEDIA_PLAY:
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
            case KeyEvent.KEYCODE_MEDIA_STOP:
            case KeyEvent.KEYCODE_MEDIA_NEXT:
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
            case KeyEvent.KEYCODE_MEDIA_REWIND:
                AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
                if (am != null) am.dispatchMediaKeyEvent(e);
                return true;
        }

        // Route to Settings overlay when open
        if (settingsView.isOpen()) {
            if (settingsView.handleKeyEvent(e)) return true;
            return super.dispatchKeyEvent(e);
        }

        // Route D-pad & OK to AppRowView
        if (code == KeyEvent.KEYCODE_DPAD_LEFT) {
            if (down) appRowView.onMoveHorizontal(-1);
            return true;
        }
        if (code == KeyEvent.KEYCODE_DPAD_RIGHT) {
            if (down) appRowView.onMoveHorizontal(1);
            return true;
        }
        if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) {
            if (down) appRowView.onOkDown(e.getRepeatCount() > 0);
            else if (up) appRowView.onOkUp();
            return true;
        }
        if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_ESCAPE) {
            if (down) onBackPressed();
            return true;
        }

        return super.dispatchKeyEvent(e);
    }

    private boolean launchPkg(String pkg) {
        PackageManager pm = getPackageManager();
        Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
        if (i == null) i = pm.getLaunchIntentForPackage(pkg);
        if (i == null) return false;
        start(i);
        return true;
    }

    private void launchAppShortcut(String pkg) {
        if (!launchPkg(pkg)) {
            start(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + pkg)));
        }
    }

    private void launchLiveTv() {
        PackageManager pm = getPackageManager();
        Intent tclLive = new Intent("com.tcl.waterfall.overseas.action.live");
        if (tclLive.resolveActivity(pm) != null) {
            start(tclLive);
            return;
        }
        if (!launchPkg("com.tcl.tv.plus")) {
            start(new Intent(Intent.ACTION_VIEW, TvContract.Channels.CONTENT_URI));
        }
    }

    private void start(Intent i) {
        if (i == null) return;
        runOnUiThread(() -> {
            try {
                startActivity(i);
            } catch (Exception ignored) {
            }
        });
    }
}
