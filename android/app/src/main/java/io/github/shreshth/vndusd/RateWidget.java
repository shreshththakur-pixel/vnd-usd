package io.github.shreshth.vndusd;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.util.ArrayMap;
import android.util.SizeF;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.MathContext;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.Map;

/**
 * The home screen widget: 10k to 100M dong in dollars, one row each, on black.
 * When tall it adds 1B dong and the other way, $1 to $1,000. Each row opens the app at that range.
 * The rate comes from the same feeds as the app, about every 6 hours and whenever the app opens.
 */
public class RateWidget extends AppWidgetProvider {
    static final long[] DONG = {10_000L, 100_000L, 1_000_000L, 10_000_000L, 100_000_000L, 1_000_000_000L};
    static final long[] DOLLARS = {1, 10, 100, 1000};
    static final int[] ROW = {R.id.row0, R.id.row1, R.id.row2, R.id.row3, R.id.row4, R.id.row5, R.id.row6, R.id.row7, R.id.row8, R.id.row9};
    static final int[] LABEL = {R.id.label0, R.id.label1, R.id.label2, R.id.label3, R.id.label4, R.id.label5, R.id.label6, R.id.label7, R.id.label8, R.id.label9};
    static final int[] VALUE = {R.id.value0, R.id.value1, R.id.value2, R.id.value3, R.id.value4, R.id.value5, R.id.value6, R.id.value7, R.id.value8, R.id.value9};
    static final int[] LINE = {0, R.id.line1, R.id.line2, R.id.line3, R.id.line4, R.id.line5, R.id.line6, R.id.line7, R.id.line8, R.id.line9};
    static final long FALLBACK = 26089;

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        render(c, m, ids);
        final PendingResult pending = goAsync();
        new Thread(() -> {
            try {
                double rate = fetchRate();
                if (rate > 1e4 && rate < 1e5) {
                    prefs(c).edit().putLong("rate", Math.round(rate)).apply();
                    AppWidgetManager mm = AppWidgetManager.getInstance(c);
                    render(c, mm, mm.getAppWidgetIds(new ComponentName(c, RateWidget.class)));
                }
            } finally {
                pending.finish();
            }
        }).start();
    }

    @Override
    public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle options) {
        render(c, m, new int[]{id});
    }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("rate", Context.MODE_PRIVATE); }

    static void render(Context c, AppWidgetManager m, int[] ids) {
        long rate = prefs(c).getLong("rate", FALLBACK);
        for (int id : ids) {
            if (Build.VERSION.SDK_INT >= 31) {
                Map<SizeF, RemoteViews> sizes = new ArrayMap<>();
                sizes.put(new SizeF(80f, 80f), views(c, rate, false));
                sizes.put(new SizeF(80f, 280f), views(c, rate, true));
                m.updateAppWidget(id, new RemoteViews(sizes));
            } else {
                Bundle o = m.getAppWidgetOptions(id);
                boolean tall = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) >= 280;
                m.updateAppWidget(id, views(c, rate, tall));
            }
        }
    }

    static RemoteViews views(Context c, long rate, boolean tall) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        int n = 0;
        for (int i = 0; i < (tall ? 6 : 5); i++, n++) {
            long amt = DONG[i];
            double usd = (double) amt / rate;
            row(c, v, n, shortNum(amt) + " ₫", dollars(usd), "vnd", amt);
        }
        if (tall) for (long amt : DOLLARS) {
            long x = roundVnd(amt * rate);
            row(c, v, n++, "$" + String.format(Locale.US, "%,d", amt), (x >= 1_000_000 ? shortNum(x) : String.format(Locale.US, "%,d", x)) + " ₫", "usd", amt);
        }
        for (int i = n; i < ROW.length; i++) {
            v.setViewVisibility(ROW[i], View.GONE);
            if (LINE[i] != 0) v.setViewVisibility(LINE[i], View.GONE);
        }
        return v;
    }

    static void row(Context c, RemoteViews v, int i, String label, String value, String from, long amt) {
        v.setViewVisibility(ROW[i], View.VISIBLE);
        if (LINE[i] != 0) v.setViewVisibility(LINE[i], View.VISIBLE);
        v.setTextViewText(LABEL[i], label);
        v.setTextViewText(VALUE[i], value);
        Intent open = new Intent(c, MainActivity.class)
                .putExtra("from", from).putExtra("amt", amt)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        int code = ("usd".equals(from) ? 100 : 0) + (int) Math.round(Math.log10(amt));   // one per row: 4 to 9, 100 to 103
        v.setOnClickPendingIntent(ROW[i], PendingIntent.getActivity(c, code, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        v.setContentDescription(ROW[i], label + " is " + value);
    }

    // NUMBERS, as in the app: $0.38, $3.83, $38.29, $383, $3,829; 26,118 ₫, 261,200 ₫, 2.61M ₫
    static String dollars(double usd) {
        return usd >= 100 ? "$" + String.format(Locale.US, "%,d", Math.round(usd)) : String.format(Locale.US, "$%,.2f", usd);
    }

    static long roundVnd(long x) {
        if (x >= 10_000_000) return Math.round(x / 1000.0) * 1000;
        if (x >= 100_000) return Math.round(x / 100.0) * 100;
        return x;
    }

    static String shortNum(long n) {
        long unit = n >= 1_000_000_000L ? 1_000_000_000L : n >= 1_000_000 ? 1_000_000 : n >= 1000 ? 1000 : 1;
        String suffix = unit == 1_000_000_000L ? "B" : unit == 1_000_000 ? "M" : unit == 1000 ? "k" : "";
        BigDecimal x = new BigDecimal(n).divide(new BigDecimal(unit)).round(new MathContext(3)).stripTrailingZeros();
        return x.toPlainString() + suffix;
    }

    // RATE: the same 2 free feeds as the app, the second if the first fails
    static double fetchRate() {
        try {
            JSONObject j = get("https://open.er-api.com/v6/latest/USD");
            if ("success".equals(j.optString("result"))) return j.getJSONObject("rates").getDouble("VND");
        } catch (Exception ignored) { }
        try {
            JSONObject j = get("https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@latest/v1/currencies/usd.json");
            return j.getJSONObject("usd").getDouble("vnd");
        } catch (Exception ignored) { }
        return 0;
    }

    static JSONObject get(String url) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(8000);
        h.setReadTimeout(8000);
        try {
            if (h.getResponseCode() != 200) throw new IOException("HTTP " + h.getResponseCode());
            try (InputStream in = h.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int r;
                while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
                return new JSONObject(out.toString("UTF-8"));
            }
        } finally {
            h.disconnect();
        }
    }
}
