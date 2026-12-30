package com.home.livingroom;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Top-right clock, date, town/weather/temperature, and sunrise/sunset overlay.
 */
public final class ClockOverlayView extends LinearLayout {

    private final WeatherService weather;
    private final TextView timeView;
    private final TextView dateView;
    private final TextView wxView;
    private final TextView sunView;

    private final SimpleDateFormat dateFmt = new SimpleDateFormat("EEEE, MMMM d", Locale.getDefault());
    private boolean running = false;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            updateText();
            postDelayed(this, 1000L);
        }
    };

    public ClockOverlayView(Context ctx, WeatherService weather) {
        super(ctx);
        this.weather = weather;
        setOrientation(VERTICAL);
        setGravity(Gravity.END);

        DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
        float vw = dm.widthPixels / 100f;

        timeView = makeText(ctx, vw * 3.4f, Color.WHITE, "sans-serif-light", vw);
        dateView = makeText(ctx, vw * 1.15f, Color.argb(204, 255, 255, 255), "sans-serif", vw);
        wxView = makeText(ctx, vw * 1.15f, Color.WHITE, "sans-serif", vw);
        sunView = makeText(ctx, vw * 0.95f, Color.argb(179, 255, 255, 255), "sans-serif", vw);

        addView(timeView, topMargin(0));
        addView(dateView, topMargin(Math.round(vw * 0.4f)));
        addView(wxView, topMargin(Math.round(vw * 0.5f)));
        addView(sunView, topMargin(Math.round(vw * 0.25f)));
    }

    private static TextView makeText(Context ctx, float sizePx, int color, String family, float vw) {
        TextView tv = new TextView(ctx);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, sizePx);
        tv.setTextColor(color);
        tv.setTypeface(Typeface.create(family, Typeface.NORMAL));
        tv.setGravity(Gravity.END);
        tv.setSingleLine(true);
        tv.setIncludeFontPadding(false);
        tv.setShadowLayer(vw * 0.8f, 0f, vw * 0.2f, Color.BLACK);
        return tv;
    }

    private static LayoutParams topMargin(int px) {
        LayoutParams lp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        lp.topMargin = px;
        return lp;
    }

    public void start() {
        if (!running) {
            running = true;
            removeCallbacks(ticker);
            post(ticker);
        } else {
            updateText();
        }
    }

    public void stop() {
        running = false;
        removeCallbacks(ticker);
    }

    public void updateText() {
        Date now = weather.currentCalendar().getTime();
        String timeStr = DateFormat.getTimeInstance(DateFormat.SHORT).format(now).replace('\u202F', ' ');
        setIfChanged(timeView, timeStr);
        setIfChanged(dateView, dateFmt.format(now));

        Integer code = weather.displayCode();
        String city = weather.displayCity();
        Integer temp = weather.displayTemp();
        if (code != null || city != null || temp != null) {
            StringBuilder wx = new StringBuilder();
            if (city != null && !city.isEmpty()) {
                wx.append(city);
            }
            if (temp != null) {
                if (wx.length() > 0) wx.append(" · ");
                wx.append(temp).append("°");
            }
            if (code != null) {
                if (wx.length() > 0) wx.append(" · ");
                wx.append(WeatherService.wxName(code));
            }
            setIfChanged(wxView, wx.toString());

            Integer sr = weather.displaySunriseMins(), ss = weather.displaySunsetMins();
            if (sr != null && ss != null) {
                String sun;
                if (sr < 0) sun = "☀ Midnight sun";
                else if (sr >= 1440) sun = "☾ Polar night";
                else sun = "☀ " + WeatherService.fmtMins(sr) + "  ☾ " + WeatherService.fmtMins(ss);
                setIfChanged(sunView, sun);
            } else {
                setIfChanged(sunView, "");
            }
        } else {
            setIfChanged(wxView, "");
            setIfChanged(sunView, "");
        }
    }

    private static void setIfChanged(TextView tv, String val) {
        if (!val.contentEquals(tv.getText())) {
            tv.setText(val);
        }
    }
}
