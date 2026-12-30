package com.home.livingroom;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Pure-Java bottom app row with direct Drawable banners/icons (no PNG/Base64 encoding),
 * smooth focus scaling & scrolling, and long-press OK drag-reordering saved in SharedPreferences.
 */
public final class AppRowView extends FrameLayout {

    public interface Actions {
        void onLaunchApp(String pkg);
        void onOpenTvSettings();
        void onOpenAfterglowSettings();
    }

    private static final String SETTINGS_PKG = "__settings";
    private static final long HOLD_MS = 600L;

    private static final class AppEntry {
        final String pkg;
        final String label;
        final boolean isBanner;
        final Drawable drawable;
        final String glyph;
        FrameLayout tileView;
        View borderView;

        AppEntry(String pkg, String label, boolean isBanner, Drawable drawable, String glyph) {
            this.pkg = pkg;
            this.label = label;
            this.isBanner = isBanner;
            this.drawable = drawable;
            this.glyph = glyph;
        }
    }

    private final PrefsStore prefs;
    private final Actions actions;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService loader = Executors.newSingleThreadExecutor();

    private final LinearLayout rowContainer;
    private final TextView hintView;

    private final int tileW, tileH, tileGap, cornerR, borderW, liftY;
    private final float vw;

    private final List<AppEntry> apps = new ArrayList<>();
    private List<AppEntry> orderBefore = null;
    private volatile String appsKey = "";
    private int idx = 0;
    private boolean moving = false;

    private ObjectAnimator wiggleAnim;
    private boolean okDown = false;
    private boolean okHeld = false;
    private final Runnable holdRunnable = () -> {
        okHeld = true;
        if (!moving) pickUp();
    };

    public AppRowView(Context ctx, PrefsStore prefs, Actions actions) {
        super(ctx);
        this.prefs = prefs;
        this.actions = actions;

        DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
        this.vw = dm.widthPixels / 100f;
        float vh = dm.heightPixels / 100f;
        this.tileW = Math.round(vw * 12.5f);
        this.tileH = Math.round(vw * 7.03f);
        this.tileGap = Math.round(vw * 1.5f);
        this.cornerR = Math.round(vw * 0.8f);
        this.borderW = Math.max(2, Math.round(vw * 0.2f));
        this.liftY = Math.round(vw * 1.2f);

        setClipChildren(false);
        setClipToPadding(false);

        // Reorder hint above the row
        hintView = new TextView(ctx);
        hintView.setText("◀ ▶ move  ·  OK drop  ·  Back cancel");
        hintView.setTextColor(Color.WHITE);
        hintView.setTextSize(TypedValue.COMPLEX_UNIT_PX, vw * 1.05f);
        hintView.setGravity(Gravity.CENTER);
        hintView.setShadowLayer(vw * 0.5f, 0f, vw * 0.1f, Color.BLACK);
        hintView.setAlpha(0f);
        LayoutParams hintLp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        hintLp.bottomMargin = Math.round(vh * 3.5f + vw * 10f);
        addView(hintView, hintLp);

        // Horizontal row container
        rowContainer = new LinearLayout(ctx);
        rowContainer.setOrientation(LinearLayout.HORIZONTAL);
        rowContainer.setClipChildren(false);
        rowContainer.setClipToPadding(false);
        LayoutParams rowLp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);
        rowLp.leftMargin = Math.round(vw * 4f);
        rowLp.bottomMargin = Math.round(vh * 3.5f);
        addView(rowContainer, rowLp);
    }

    public boolean isMoving() {
        return moving;
    }

    public void destroy() {
        main.removeCallbacksAndMessages(null);
        stopWiggle();
        loader.shutdownNow();
    }

    /** Queries Leanback apps off the UI thread and rebuilds only when installs/updates change. */
    public void reloadApps() {
        if (loader.isShutdown()) return;
        final Context ctx = getContext().getApplicationContext();
        final String selfPkg = ctx.getPackageName();
        loader.execute(() -> {
            PackageManager pm = ctx.getPackageManager();
            Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
            List<ResolveInfo> list = pm.queryIntentActivities(q, 0);

            StringBuilder key = new StringBuilder();
            for (ResolveInfo ri : list) {
                key.append(ri.activityInfo.applicationInfo.sourceDir).append('|');
            }
            final String newKey = key.toString();
            if (newKey.equals(appsKey)) return;
            appsKey = newKey;

            Map<ResolveInfo, String> labels = new HashMap<>();
            for (ResolveInfo ri : list) {
                labels.put(ri, ri.loadLabel(pm).toString());
            }
            list.sort((a, b) -> labels.get(a).compareToIgnoreCase(labels.get(b)));

            List<AppEntry> loaded = new ArrayList<>();
            for (ResolveInfo ri : list) {
                String pkg = ri.activityInfo.packageName;
                if (pkg.equals(selfPkg)) continue;
                try {
                    Drawable banner = ri.activityInfo.loadBanner(pm);
                    Drawable icon = banner != null ? banner : ri.loadIcon(pm);
                    loaded.add(new AppEntry(pkg, labels.get(ri), banner != null, icon, null));
                } catch (Exception ignored) {
                }
            }
            List<AppEntry> ordered = applySavedOrder(loaded);
            ordered.add(new AppEntry(SETTINGS_PKG, "Settings", false, null, "⚙"));

            main.post(() -> {
                if (!loader.isShutdown()) rebuildRow(ordered);
            });
        });
    }

    private List<AppEntry> applySavedOrder(List<AppEntry> list) {
        List<String> saved = prefs.getAppOrder();
        Map<String, Integer> pos = new HashMap<>();
        for (int i = 0; i < saved.size(); i++) pos.put(saved.get(i), i);
        List<AppEntry> copy = new ArrayList<>(list);
        copy.sort((a, b) -> {
            int pa = pos.containsKey(a.pkg) ? pos.get(a.pkg) : (1_000_000 + list.indexOf(a));
            int pb = pos.containsKey(b.pkg) ? pos.get(b.pkg) : (1_000_000 + list.indexOf(b));
            return Integer.compare(pa, pb);
        });
        return copy;
    }

    private void rebuildRow(List<AppEntry> newApps) {
        String keepPkg = (idx >= 0 && idx < apps.size()) ? apps.get(idx).pkg : null;
        setMoving(false);
        apps.clear();
        apps.addAll(newApps);
        rowContainer.removeAllViews();

        Context ctx = getContext();
        for (AppEntry a : apps) {
            FrameLayout tile = createTileView(ctx, a);
            a.tileView = tile;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(tileW, tileH);
            lp.rightMargin = tileGap;
            rowContainer.addView(tile, lp);
        }

        idx = 0;
        if (keepPkg != null) {
            for (int i = 0; i < apps.size(); i++) {
                if (keepPkg.equals(apps.get(i).pkg)) {
                    idx = i;
                    break;
                }
            }
        }
        updateFocus(false);
    }

    private FrameLayout createTileView(Context ctx, AppEntry a) {
        FrameLayout tile = new FrameLayout(ctx);
        tile.setClipChildren(true);
        tile.setElevation(vw * 0.4f);

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(cornerR);
        bg.setColor(a.glyph != null ? Color.argb(217, 40, 36, 48) : Color.parseColor("#2b2b35"));
        tile.setBackground(bg);

        tile.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), cornerR);
            }
        });
        tile.setClipToOutline(true);

        if (a.drawable != null) {
            ImageView iv = new ImageView(ctx);
            iv.setImageDrawable(a.drawable);
            if (a.isBanner) {
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                tile.addView(iv, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
            } else {
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                int iconH = Math.round(tileH * 0.50f);
                LayoutParams ilp = new LayoutParams(iconH, iconH, Gravity.CENTER_HORIZONTAL | Gravity.TOP);
                ilp.topMargin = Math.round(tileH * 0.14f);
                tile.addView(iv, ilp);
            }
        }

        if (a.glyph != null) {
            TextView gv = new TextView(ctx);
            gv.setText(a.glyph);
            gv.setTextColor(Color.WHITE);
            gv.setTextSize(TypedValue.COMPLEX_UNIT_PX, vw * 2.6f);
            gv.setGravity(Gravity.CENTER);
            LayoutParams glp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT);
            glp.bottomMargin = Math.round(vw * 1.4f);
            tile.addView(gv, glp);
        }

        if (!a.isBanner) {
            TextView lbl = new TextView(ctx);
            lbl.setText(a.label);
            lbl.setTextColor(Color.WHITE);
            lbl.setTextSize(TypedValue.COMPLEX_UNIT_PX, vw * 0.95f);
            lbl.setGravity(Gravity.CENTER_HORIZONTAL);
            lbl.setSingleLine(true);
            lbl.setEllipsize(TextUtils.TruncateAt.END);
            int pad = Math.round(vw * 0.5f);
            lbl.setPadding(pad, 0, pad, 0);
            LayoutParams llp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
            llp.bottomMargin = Math.round(vw * 0.55f);
            tile.addView(lbl, llp);
        }

        // Focus/moving border overlay
        View border = new View(ctx);
        border.setVisibility(GONE);
        tile.addView(border, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        a.borderView = border;

        tile.setOnClickListener(v -> {
            int clicked = apps.indexOf(a);
            if (clicked >= 0) {
                idx = clicked;
                updateFocus(true);
                launchFocused();
            }
        });
        return tile;
    }

    public void onMoveHorizontal(int delta) {
        if (apps.isEmpty()) return;
        if (moving) {
            moveBy(delta);
            return;
        }
        int next = Math.max(0, Math.min(apps.size() - 1, idx + delta));
        if (next != idx) {
            idx = next;
            updateFocus(true);
        }
    }

    public void onOkDown(boolean isRepeat) {
        if (apps.isEmpty()) return;
        if (!isRepeat && !okDown) {
            okDown = true;
            okHeld = false;
            main.removeCallbacks(holdRunnable);
            main.postDelayed(holdRunnable, HOLD_MS);
        }
    }

    public void onOkUp() {
        if (!okDown) return;
        main.removeCallbacks(holdRunnable);
        boolean held = okHeld;
        okDown = false;
        okHeld = false;
        if (held) return;
        if (moving) drop();
        else launchFocused();
    }

    public void resetOkState() {
        main.removeCallbacks(holdRunnable);
        okDown = false;
        okHeld = false;
    }

    public boolean onBack() {
        if (moving) {
            cancelMove();
            return true;
        }
        return false;
    }

    private void launchFocused() {
        if (idx < 0 || idx >= apps.size()) return;
        AppEntry a = apps.get(idx);
        if (SETTINGS_PKG.equals(a.pkg)) actions.onOpenTvSettings();
        else actions.onLaunchApp(a.pkg);
    }

    private void pickUp() {
        if (idx < 0 || idx >= apps.size()) return;
        if (SETTINGS_PKG.equals(apps.get(idx).pkg)) {
            resetOkState();
            actions.onOpenAfterglowSettings();
            return;
        }
        orderBefore = new ArrayList<>(apps);
        setMoving(true);
    }

    private void moveBy(int d) {
        int j = idx + d;
        if (j < 0 || j >= apps.size() - 1) return; // Settings always stays last
        AppEntry cur = apps.get(idx);
        AppEntry other = apps.get(j);
        apps.set(idx, other);
        apps.set(j, cur);

        rowContainer.removeAllViews();
        for (AppEntry a : apps) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(tileW, tileH);
            lp.rightMargin = tileGap;
            rowContainer.addView(a.tileView, lp);
        }
        idx = j;
        updateFocus(true);
        startWiggle(cur.tileView);
    }

    private void drop() {
        setMoving(false);
        List<String> order = new ArrayList<>();
        for (AppEntry a : apps) {
            if (!SETTINGS_PKG.equals(a.pkg)) order.add(a.pkg);
        }
        prefs.setAppOrder(order);
    }

    private void cancelMove() {
        if (orderBefore == null) {
            setMoving(false);
            return;
        }
        AppEntry focused = apps.get(idx);
        apps.clear();
        apps.addAll(orderBefore);
        orderBefore = null;

        rowContainer.removeAllViews();
        for (AppEntry a : apps) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(tileW, tileH);
            lp.rightMargin = tileGap;
            rowContainer.addView(a.tileView, lp);
        }
        idx = Math.max(0, apps.indexOf(focused));
        setMoving(false);
    }

    private void setMoving(boolean on) {
        moving = on;
        hintView.animate().alpha(on ? 0.9f : 0f).setDuration(200).start();
        stopWiggle();
        updateFocus(true);
        if (on && idx >= 0 && idx < apps.size()) {
            startWiggle(apps.get(idx).tileView);
        }
    }

    private void startWiggle(View target) {
        stopWiggle();
        if (target == null) return;
        wiggleAnim = ObjectAnimator.ofFloat(target, View.ROTATION, -1.5f, 1.5f);
        wiggleAnim.setDuration(225);
        wiggleAnim.setRepeatMode(ValueAnimator.REVERSE);
        wiggleAnim.setRepeatCount(ValueAnimator.INFINITE);
        wiggleAnim.start();
    }

    private void stopWiggle() {
        if (wiggleAnim != null) {
            wiggleAnim.cancel();
            wiggleAnim = null;
        }
        for (AppEntry a : apps) {
            if (a.tileView != null) a.tileView.setRotation(0f);
        }
    }

    private void updateFocus(boolean animate) {
        if (apps.isEmpty()) return;
        long dur = animate ? 200L : 0L;
        for (int i = 0; i < apps.size(); i++) {
            AppEntry a = apps.get(i);
            boolean focused = (i == idx);
            boolean isMovingTile = focused && moving;
            float sc = focused ? 1.12f : 1f;
            float ty = isMovingTile ? -liftY : 0f;
            if (a.tileView != null) {
                a.tileView.animate().scaleX(sc).scaleY(sc).translationY(ty).setDuration(dur).start();
                a.tileView.setElevation(focused ? vw * 1.4f : vw * 0.4f);
            }
            if (a.borderView != null) {
                if (focused) {
                    GradientDrawable stroke = new GradientDrawable();
                    stroke.setCornerRadius(cornerR);
                    stroke.setColor(Color.TRANSPARENT);
                    stroke.setStroke(borderW, isMovingTile ? Color.WHITE : Color.parseColor("#ffd9a0"));
                    a.borderView.setBackground(stroke);
                    a.borderView.setVisibility(VISIBLE);
                } else {
                    a.borderView.setVisibility(GONE);
                }
            }
        }
        float step = tileW + tileGap;
        int offsetIdx = Math.max(0, Math.min(idx - 2, Math.max(0, apps.size() - 6)));
        float targetX = -offsetIdx * step;
        if (animate) {
            rowContainer.animate().translationX(targetX).setDuration(300L).start();
        } else {
            rowContainer.setTranslationX(targetX);
        }
    }
}
