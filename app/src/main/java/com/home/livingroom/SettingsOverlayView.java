package com.home.livingroom;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pure-Java Afterglow Settings modal (Location search, View outside, In the distance, Temperature).
 * Mirrors #prefs in index.html with full D-pad and TV remote support.
 */
public final class SettingsOverlayView extends FrameLayout {

    public interface Listener {
        void onPrefsChanged(boolean weatherRefreshNeeded);
        void onClosed();
    }

    private static final String[][] NEAR_OPTS = {{"auto", "Automatic"}, {"city", "City"}, {"suburbs", "Suburbs"}, {"fields", "Fields"}};
    private static final String[][] FAR_OPTS = {{"auto", "Automatic"}, {"flat", "Flat"}, {"hills", "Hills"}, {"mountains", "Mountains"}};
    private static final String[][] UNIT_OPTS = {{"auto", "Automatic"}, {"F", "°F"}, {"C", "°C"}};

    private final PrefsStore prefs;
    private final WeatherService weather;
    private final Listener listener;

    private final LinearLayout rowsContainer;
    private final float vw;

    private boolean open = false;
    private int sel = 0; // 0=Location, 1=Near, 2=Far, 3=Unit, 4=Done
    private List<WeatherService.TownOption> townList = null;
    private int townSel = -1; // -1 = search EditText
    private EditText searchBox = null;
    private String lastTyped = "";

    public SettingsOverlayView(Context ctx, PrefsStore prefs, WeatherService weather, Listener listener) {
        super(ctx);
        this.prefs = prefs;
        this.weather = weather;
        this.listener = listener;

        DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
        this.vw = dm.widthPixels / 100f;

        setVisibility(GONE);

        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        int padH = Math.round(vw * 2f), padV = Math.round(vw * 1.6f);
        card.setPadding(padH, padV, padH, padV);

        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setCornerRadius(vw * 1f);
        cardBg.setColor(Color.argb(237, 22, 18, 28));
        card.setBackground(cardBg);
        card.setElevation(vw * 2f);

        TextView title = new TextView(ctx);
        title.setText("Settings");
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_PX, vw * 1.6f);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        tlp.bottomMargin = Math.round(vw * 1f);
        card.addView(title, tlp);

        rowsContainer = new LinearLayout(ctx);
        rowsContainer.setOrientation(LinearLayout.VERTICAL);
        card.addView(rowsContainer, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        TextView note = new TextView(ctx);
        note.setText("▲ ▼ choose · ◀ ▶ change · OK select · Back close");
        note.setTextColor(Color.argb(153, 255, 255, 255));
        note.setTextSize(TypedValue.COMPLEX_UNIT_PX, vw * 0.9f);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        nlp.topMargin = Math.round(vw * 0.8f);
        card.addView(note, nlp);

        LayoutParams cardLp = new LayoutParams(Math.round(vw * 36f), LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        addView(card, cardLp);
    }

    public boolean isOpen() {
        return open;
    }

    public void open() {
        open = true;
        sel = 0;
        townList = null;
        townSel = -1;
        lastTyped = "";
        setVisibility(VISIBLE);
        render();
    }

    public void close() {
        open = false;
        hideKeyboard();
        townList = null;
        searchBox = null;
        setVisibility(GONE);
        listener.onClosed();
    }

    public void refreshIfOpen() {
        if (open && townList == null) render();
    }

    public boolean handleKeyEvent(KeyEvent e) {
        if (!open) return false;
        int code = e.getKeyCode();
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        boolean ok = (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER);

        if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_ESCAPE) {
            if (down) onBack();
            return true;
        }
        if (!down) {
            // Swallow key-up for navigation keys so underlying views don't receive them
            return ok || code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN
                    || code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT;
        }
        if (ok && e.getRepeatCount() > 0) return true; // ignore long-press repeat that opened the panel

        if (townList != null) {
            if (townSel < 0) {
                if (ok) {
                    if (searchBox != null) {
                        lastTyped = searchBox.getText().toString();
                        searchTown(lastTyped);
                    }
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_DOWN && !townList.isEmpty()) {
                    if (searchBox != null) lastTyped = searchBox.getText().toString();
                    hideKeyboard();
                    townSel = 0;
                    render();
                    return true;
                }
                return false; // let EditText handle typing
            }
            if (code == KeyEvent.KEYCODE_DPAD_DOWN) {
                townSel = Math.min(townList.size() - 1, townSel + 1);
                render();
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_UP) {
                townSel--; // 0 -> -1 returns focus to search box
                render();
                return true;
            }
            if (ok) {
                pickTown(townList.get(townSel));
                return true;
            }
            return true;
        }

        if (code == KeyEvent.KEYCODE_DPAD_DOWN || code == KeyEvent.KEYCODE_DPAD_UP) {
            sel = Math.max(0, Math.min(4, sel + (code == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : -1)));
            render();
            return true;
        }
        if ((code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT) && sel >= 1 && sel <= 3) {
            int dir = (code == KeyEvent.KEYCODE_DPAD_RIGHT) ? 1 : -1;
            cycleOption(sel, dir);
            render();
            return true;
        }
        if (ok) {
            if (sel == 0) {
                townList = new ArrayList<>();
                townList.add(new WeatherService.TownOption("Automatic", "from the internet connection", null, true));
                townSel = -1;
                render();
            } else if (sel == 4) {
                close();
            }
            return true;
        }
        return false;
    }

    public void onBack() {
        if (townList != null) {
            hideKeyboard();
            townList = null;
            searchBox = null;
            render();
        } else {
            close();
        }
    }

    private void cycleOption(int row, int dir) {
        if (row == 1) {
            prefs.setNear(nextOpt(NEAR_OPTS, prefs.getNear(), dir));
            listener.onPrefsChanged(false);
        } else if (row == 2) {
            prefs.setFar(nextOpt(FAR_OPTS, prefs.getFar(), dir));
            listener.onPrefsChanged(false);
        } else if (row == 3) {
            prefs.setUnit(nextOpt(UNIT_OPTS, prefs.getUnit(), dir));
            listener.onPrefsChanged(true);
        }
    }

    private static String nextOpt(String[][] opts, String cur, int dir) {
        int i = 0;
        for (int j = 0; j < opts.length; j++) {
            if (opts[j][0].equals(cur)) { i = j; break; }
        }
        return opts[(i + dir + opts.length) % opts.length][0];
    }

    private void searchTown(String q) {
        weather.searchTowns(q, results -> {
            if (!open || townList == null) return;
            townList = results;
            townSel = (results.size() > 1 && results.get(1).town != null) ? 1 : 0;
            hideKeyboard();
            render();
        });
    }

    private void pickTown(WeatherService.TownOption opt) {
        if (!opt.isAuto && opt.town == null) return; // "No towns found"
        prefs.setTown(opt.town);
        townList = null;
        searchBox = null;
        hideKeyboard();
        if (opt.town == null) {
            weather.clearLocationCacheAndRefresh();
        } else {
            weather.clearWeatherSnapshot();
            weather.fetchWeather();
        }
        listener.onPrefsChanged(false);
        render();
    }

    private void render() {
        if (searchBox != null) lastTyped = searchBox.getText().toString();
        rowsContainer.removeAllViews();
        searchBox = null;
        Context ctx = getContext();

        if (townList != null) {
            EditText inp = new EditText(ctx);
            inp.setHint("Type a town, then OK");
            inp.setHintTextColor(Color.argb(128, 255, 255, 255));
            inp.setText(lastTyped);
            inp.setSelection(lastTyped.length());
            inp.setTextColor(Color.WHITE);
            inp.setTextSize(TypedValue.COMPLEX_UNIT_PX, vw * 1.15f);
            inp.setSingleLine(true);
            inp.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
            inp.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
            int ph = Math.round(vw * 1f), pv = Math.round(vw * 0.6f);
            inp.setPadding(ph, pv, ph, pv);

            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(vw * 0.5f);
            bg.setColor(Color.parseColor("#110e15"));
            bg.setStroke(Math.max(2, Math.round(vw * 0.12f)),
                    townSel < 0 ? Color.parseColor("#ffd9a0") : Color.parseColor("#6b6478"));
            inp.setBackground(bg);

            inp.setOnEditorActionListener((v, actionId, event) -> {
                if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                    lastTyped = inp.getText().toString();
                    searchTown(lastTyped);
                    return true;
                }
                return false;
            });

            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
            ilp.topMargin = Math.round(vw * 0.3f);
            ilp.bottomMargin = Math.round(vw * 0.5f);
            rowsContainer.addView(inp, ilp);
            searchBox = inp;

            for (int i = 0; i < townList.size(); i++) {
                WeatherService.TownOption t = townList.get(i);
                addRow(ctx, t.label, t.sub, i == townSel, false);
            }

            if (townSel < 0) {
                inp.requestFocus();
                showKeyboard(inp);
            } else {
                inp.clearFocus();
            }
            return;
        }

        PrefsStore.Town town = prefs.getTown();
        String locVal = town != null
                ? town.name
                : "Automatic" + (weather.city != null && !weather.city.isEmpty() ? " (" + weather.city + ")" : "");
        addRow(ctx, "Location", locVal, sel == 0, false);

        addRow(ctx, "View outside",
                formatOpt(NEAR_OPTS, prefs.getNear(), cap(weather.sceneNear)), sel == 1, true);
        addRow(ctx, "In the distance",
                formatOpt(FAR_OPTS, prefs.getFar(), cap(weather.sceneFar)), sel == 2, true);
        addRow(ctx, "Temperature",
                formatOpt(UNIT_OPTS, prefs.getUnit(), weather.usesFahrenheit() ? "°F" : "°C"), sel == 3, true);
        addRow(ctx, "Done", "", sel == 4, false);
    }

    private void addRow(Context ctx, String label, String value, boolean selected, boolean cycle) {
        LinearLayout r = new LinearLayout(ctx);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        int ph = Math.round(vw * 1f), pv = Math.round(vw * 0.7f);
        r.setPadding(ph, pv, ph, pv);

        if (selected) {
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(vw * 0.5f);
            bg.setColor(Color.argb(46, 255, 217, 160));
            bg.setStroke(Math.max(1, Math.round(vw * 0.12f)), Color.parseColor("#ffd9a0"));
            r.setBackground(bg);
        }

        TextView a = new TextView(ctx);
        a.setText(label);
        a.setTextColor(Color.WHITE);
        a.setTextSize(TypedValue.COMPLEX_UNIT_PX, vw * 1.15f);
        r.addView(a, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

        String displayVal = value;
        if (selected && cycle) displayVal = "◀ " + value + " ▶";

        TextView b = new TextView(ctx);
        b.setText(displayVal);
        b.setTextColor(Color.argb(191, 255, 255, 255));
        b.setTextSize(TypedValue.COMPLEX_UNIT_PX, vw * 1.15f);
        b.setGravity(Gravity.END);
        r.addView(b, new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));

        rowsContainer.addView(r, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
    }

    private static String formatOpt(String[][] opts, String val, String autoDesc) {
        for (String[] o : opts) {
            if (o[0].equals(val)) {
                return "auto".equals(val) ? ("Automatic (" + autoDesc + ")") : o[1];
            }
        }
        return "Automatic (" + autoDesc + ")";
    }

    private static String cap(String s) {
        if (s == null || s.isEmpty()) return "";
        return s.substring(0, 1).toUpperCase(Locale.US) + s.substring(1);
    }

    private void showKeyboard(EditText target) {
        target.post(() -> {
            InputMethodManager imm = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(target, InputMethodManager.SHOW_IMPLICIT);
        });
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null && getWindowToken() != null) {
            imm.hideSoftInputFromWindow(getWindowToken(), 0);
        }
    }
}
