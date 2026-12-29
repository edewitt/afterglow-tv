package com.home.livingroom;

import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.MediaSessionManager;
import android.net.Uri;
import android.service.notification.NotificationListenerService;
import android.util.Base64;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Runs in the background once notification access is granted, and remembers what each app last
 * played (title, subtitle, artwork) so the fireplace TV can show it. Grant access with:
 *   adb shell cmd notification allow_listener com.home.livingroom/com.home.livingroom.MediaListener
 */
public class MediaListener extends NotificationListenerService {
    private final Map<MediaSession.Token, MediaController.Callback> watched = new HashMap<>();
    private final MediaSessionManager.OnActiveSessionsChangedListener onChange = this::watch;

    @Override
    public void onListenerConnected() {
        MediaSessionManager m = getSystemService(MediaSessionManager.class);
        ComponentName me = new ComponentName(this, MediaListener.class);
        m.addOnActiveSessionsChangedListener(onChange, me);
        watch(m.getActiveSessions(me));
    }

    @Override
    public void onListenerDisconnected() {
        getSystemService(MediaSessionManager.class).removeOnActiveSessionsChangedListener(onChange);
    }

    private void watch(List<MediaController> list) {
        if (list == null) return;
        for (MediaController c : list) {
            if (watched.containsKey(c.getSessionToken())) continue;
            MediaController.Callback cb = new MediaController.Callback() {
                @Override public void onMetadataChanged(MediaMetadata md) { save(c.getPackageName(), md); }
                @Override public void onSessionDestroyed() { watched.remove(c.getSessionToken()); c.unregisterCallback(this); }
            };
            c.registerCallback(cb);
            watched.put(c.getSessionToken(), cb);
            save(c.getPackageName(), c.getMetadata());
        }
    }

    private void save(String pkg, MediaMetadata md) {
        if (md == null || pkg.equals(getPackageName())) return;
        String title = first(md, MediaMetadata.METADATA_KEY_DISPLAY_TITLE, MediaMetadata.METADATA_KEY_TITLE);
        if (title == null) return;
        try {
            JSONObject o = new JSONObject();
            o.put("title", title);
            o.put("subtitle", first(md, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM));
            Bitmap art = art(md);
            if (art != null) o.put("art", toJpegDataUrl(art));
            File dir = new File(getFilesDir(), "nowplaying"), tmp = new File(dir, pkg + ".tmp");
            dir.mkdirs();
            try (FileOutputStream out = new FileOutputStream(tmp)) { out.write(o.toString().getBytes(StandardCharsets.UTF_8)); }
            tmp.renameTo(new File(dir, pkg + ".json"));
        } catch (Exception ignored) { }
    }

    private static String first(MediaMetadata md, String... keys) {
        for (String k : keys) { CharSequence v = md.getText(k); if (v != null && v.length() > 0) return v.toString(); }
        return null;
    }

    private Bitmap art(MediaMetadata md) {
        for (String k : new String[]{MediaMetadata.METADATA_KEY_ART, MediaMetadata.METADATA_KEY_ALBUM_ART, MediaMetadata.METADATA_KEY_DISPLAY_ICON}) {
            Bitmap b = md.getBitmap(k);
            if (b != null) return b;
        }
        // shortcut: only local (content:// / android.resource://) art URIs are loaded, not web URLs
        for (String k : new String[]{MediaMetadata.METADATA_KEY_ART_URI, MediaMetadata.METADATA_KEY_ALBUM_ART_URI, MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI}) {
            String u = md.getString(k);
            if (u == null || u.startsWith("http")) continue;
            try (InputStream in = getContentResolver().openInputStream(Uri.parse(u))) {
                Bitmap b = BitmapFactory.decodeStream(in);
                if (b != null) return b;
            } catch (Exception ignored) { }
        }
        return null;
    }

    private static String toJpegDataUrl(Bitmap b) {
        float s = Math.min(1f, 480f / Math.max(b.getWidth(), b.getHeight()));
        Bitmap small = s < 1 ? Bitmap.createScaledBitmap(b, Math.round(b.getWidth() * s), Math.round(b.getHeight() * s), true) : b;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        small.compress(Bitmap.CompressFormat.JPEG, 85, bytes);
        return "data:image/jpeg;base64," + Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP);
    }

    /** Everything saved so far, as {"com.spotify.tv.android": {title, subtitle, art}, ...}. */
    static String readAll(Context ctx) {
        JSONObject all = new JSONObject();
        File[] files = new File(ctx.getFilesDir(), "nowplaying").listFiles((d, n) -> n.endsWith(".json"));
        if (files != null) for (File f : files) {
            try {
                all.put(f.getName().replace(".json", ""), new JSONObject(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)));
            } catch (Exception ignored) { }
        }
        return all.toString();
    }
}
