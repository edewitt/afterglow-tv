package com.home.livingroom;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.util.List;

public class MainActivity extends Activity {
    private WebView web;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true); // caches the looked-up location for a day
        web.addJavascriptInterface(new Bridge(), "Android");
        web.loadUrl("file:///android_asset/index.html");
        setContentView(web);
        web.requestFocus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // pick up apps installed/removed while we were in the background
        web.evaluateJavascript("window.reloadApps && reloadApps()", null);
    }

    @Override
    public void onBackPressed() {
        // we are the home screen: there is nowhere to go back to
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
            list.sort((a, b) -> a.loadLabel(pm).toString().compareToIgnoreCase(b.loadLabel(pm).toString()));
            JSONArray out = new JSONArray();
            for (ResolveInfo ri : list) {
                if (ri.activityInfo.packageName.equals(getPackageName())) continue;
                try {
                    Drawable banner = ri.activityInfo.loadBanner(pm);
                    JSONObject o = new JSONObject();
                    o.put("pkg", ri.activityInfo.packageName);
                    o.put("label", ri.loadLabel(pm).toString());
                    o.put("banner", banner != null);
                    o.put("icon", toDataUrl(banner != null ? banner : ri.loadIcon(pm)));
                    out.put(o);
                } catch (Exception ignored) { }
            }
            return out.toString();
        }

        @JavascriptInterface
        public void launch(String pkg) {
            PackageManager pm = getPackageManager();
            Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
            start(i != null ? i : pm.getLaunchIntentForPackage(pkg));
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
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        d.setBounds(0, 0, w, h);
        d.draw(c);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        bmp.compress(Bitmap.CompressFormat.PNG, 100, bytes);
        return "data:image/png;base64," + Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP);
    }
}
