package com.home.livingroom;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.media.AudioManager;
import android.media.tv.TvContract;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Base64;
import android.view.KeyEvent;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MainActivity extends Activity {
    private WebView web;
    private String appsKey, appsJson; // last app list, rebuilt only when apps are installed, removed or updated

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true); // caches the location and the view out the window
        web.addJavascriptInterface(new Bridge(), "Android");
        web.loadUrl("file:///android_asset/index.html");
        setContentView(web);
        web.requestFocus();
    }

    @Override
    protected void onPause() {
        super.onPause();
        // stop animating while another app is on screen, so the room doesn't slow that app down
        web.evaluateJavascript("window.onHide && onHide()", null); // free the canvases' graphics memory
        web.onPause(); web.pauseTimers();
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.resumeTimers(); web.onResume();
        web.evaluateJavascript("window.onShow && onShow()", null);
        // pick up apps installed/removed while we were in the background
        web.evaluateJavascript("window.reloadApps && reloadApps()", null);
    }

    @Override
    public void onBackPressed() {
        // we are the home screen: there is nowhere to go back to, but Back cancels moving an app
        web.evaluateJavascript("window.onBack && onBack()", null);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        // Buttons the stock home screen handled itself. Power, volume, mute, Home, Assistant, Input and the
        // YouTube/Netflix buttons are handled by the system and never get here.
        boolean up = e.getAction() == KeyEvent.ACTION_UP;
        switch (e.getKeyCode()) {
            case KeyEvent.KEYCODE_SETTINGS:
            case KeyEvent.KEYCODE_NOTIFICATION: // Google TV / TCL Settings (⚙) / Dashboard button
                if (up) start(new Intent(Settings.ACTION_SETTINGS));
                return true;
            case KeyEvent.KEYCODE_MENU: // ☰ / Info button: Afterglow's own settings
            case KeyEvent.KEYCODE_INFO:
                if (up) web.evaluateJavascript("window.onMenu && onMenu()", null);
                return true;
            case 4062: // TCL remote Netflix button
                if (up) launchPkg("com.netflix.ninja");
                return true;
            case 4099: // TCL remote Prime Video button
                if (up) launchPkg("com.amazon.amazonvideo.livingroom");
                return true;
            case KeyEvent.KEYCODE_SEARCH:
                if (up) start(new Intent(Intent.ACTION_ASSIST));
                return true;
            case KeyEvent.KEYCODE_GUIDE: case KeyEvent.KEYCODE_TV: case KeyEvent.KEYCODE_DVR:
                // shortcut: opens whichever app handles live channels, if the TV has one; nothing happens otherwise
                if (up) start(new Intent(Intent.ACTION_VIEW, TvContract.Channels.CONTENT_URI));
                return true;
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: case KeyEvent.KEYCODE_MEDIA_PLAY: case KeyEvent.KEYCODE_MEDIA_PAUSE:
            case KeyEvent.KEYCODE_MEDIA_STOP: case KeyEvent.KEYCODE_MEDIA_NEXT: case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD: case KeyEvent.KEYCODE_MEDIA_REWIND:
                // send play/pause etc. to whatever was last playing (music keeps going behind the home screen)
                ((AudioManager) getSystemService(AUDIO_SERVICE)).dispatchMediaKeyEvent(e);
                return true;
        }
        return super.dispatchKeyEvent(e);
    }

    private void launchPkg(String pkg) {
        PackageManager pm = getPackageManager();
        Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
        start(i != null ? i : pm.getLaunchIntentForPackage(pkg));
    }

    private void start(Intent i) {
        if (i == null) return;
        runOnUiThread(() -> {
            try { startActivity(i); } catch (Exception ignored) { }
        });
    }

    class Bridge {
        @JavascriptInterface
        public String getApps() {
            PackageManager pm = getPackageManager();
            Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
            List<ResolveInfo> list = pm.queryIntentActivities(q, 0);
            // an app's install path changes when it is updated, so this key catches installs, removals and updates
            StringBuilder key = new StringBuilder();
            for (ResolveInfo ri : list) key.append(ri.activityInfo.applicationInfo.sourceDir).append('|');
            if (key.toString().equals(appsKey)) return appsJson;
            Map<ResolveInfo, String> labels = new HashMap<>();
            for (ResolveInfo ri : list) labels.put(ri, ri.loadLabel(pm).toString());
            list.sort((a, b) -> labels.get(a).compareToIgnoreCase(labels.get(b)));
            JSONArray out = new JSONArray();
            for (ResolveInfo ri : list) {
                if (ri.activityInfo.packageName.equals(getPackageName())) continue;
                try {
                    Drawable banner = ri.activityInfo.loadBanner(pm);
                    JSONObject o = new JSONObject();
                    o.put("pkg", ri.activityInfo.packageName);
                    o.put("label", labels.get(ri));
                    o.put("banner", banner != null);
                    o.put("icon", toDataUrl(banner != null ? banner : ri.loadIcon(pm)));
                    out.put(o);
                } catch (Exception ignored) { }
            }
            appsKey = key.toString(); appsJson = out.toString();
            return appsJson;
        }

        @JavascriptInterface
        public void launch(String pkg) {
            launchPkg(pkg);
        }

        @JavascriptInterface
        public String getNowPlaying() {
            return MediaListener.readAll(MainActivity.this);
        }

        @JavascriptInterface
        public void openSettings() {
            start(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    private static String toDataUrl(Drawable d) {
        int w = d.getIntrinsicWidth() > 0 ? d.getIntrinsicWidth() : 192;
        int h = d.getIntrinsicHeight() > 0 ? d.getIntrinsicHeight() : 192;
        // tiles are at most ~320x180 on screen: bigger banners only cost memory and load time
        float s = Math.min(1f, Math.min(320f / w, 180f / h));
        w = Math.max(1, Math.round(w * s)); h = Math.max(1, Math.round(h * s));
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        d.setBounds(0, 0, w, h);
        d.draw(c);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        bmp.compress(Bitmap.CompressFormat.PNG, 100, bytes);
        return "data:image/png;base64," + Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP);
    }
}
