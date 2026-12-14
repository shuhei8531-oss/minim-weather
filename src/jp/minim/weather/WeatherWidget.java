package jp.minim.weather;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.widget.RemoteViews;

import java.util.Locale;

/**
 * ホーム画面ウィジェットの共通部分。
 * 天気を取得して Bitmap に描き、ImageView に流し込む（独自フォントを使うため）。
 */
public abstract class WeatherWidget extends AppWidgetProvider {

    static final String PREFS = "MainActivity"; // MainActivity#getPreferences と同じファイル
    private static final double TOKYO_LAT = 35.6812, TOKYO_LON = 139.7671;

    /** 小（2×2）なら false、横長（4×2）なら true */
    abstract boolean wide();

    @Override
    public void onUpdate(final Context ctx, final AppWidgetManager mgr, final int[] ids) {
        final PendingResult pr = goAsync();
        final Context app = ctx.getApplicationContext();
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    WeatherData d = fetchSaved(app);
                    for (int id : ids) mgr.updateAppWidget(id, views(app, d, wide()));
                } catch (Exception e) {
                    for (int id : ids) mgr.updateAppWidget(id, views(app, null, wide()));
                } finally {
                    pr.finish();
                }
            }
        }).start();
    }

    /** アプリで最後に見た場所の天気を取り直す。 */
    static WeatherData fetchSaved(Context ctx) throws Exception {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        double lat, lon;
        String name;
        if ("manual".equals(sp.getString("mode", "gps"))) {
            lat = Double.longBitsToDouble(sp.getLong("mlat", Double.doubleToLongBits(TOKYO_LAT)));
            lon = Double.longBitsToDouble(sp.getLong("mlon", Double.doubleToLongBits(TOKYO_LON)));
            name = sp.getString("mname", "");
        } else {
            lat = Double.longBitsToDouble(sp.getLong("lat", Double.doubleToLongBits(TOKYO_LAT)));
            lon = Double.longBitsToDouble(sp.getLong("lon", Double.doubleToLongBits(TOKYO_LON)));
            name = sp.getString("wname", "東京");
        }
        WeatherData d = WeatherData.fetch(lat, lon);
        d.place = name;
        return d;
    }

    /** アプリ側で天気を取得したときに、全ウィジェットを即座に更新する。 */
    static void pushAll(Context ctx, WeatherData d) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
        int[] small = mgr.getAppWidgetIds(new ComponentName(ctx, WidgetSmall.class));
        int[] wide = mgr.getAppWidgetIds(new ComponentName(ctx, WidgetWide.class));
        if (small.length > 0) {
            RemoteViews v = views(ctx, d, false);
            for (int id : small) mgr.updateAppWidget(id, v);
        }
        if (wide.length > 0) {
            RemoteViews v = views(ctx, d, true);
            for (int id : wide) mgr.updateAppWidget(id, v);
        }
    }

    static RemoteViews views(Context ctx, WeatherData d, boolean wide) {
        RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget);
        rv.setImageViewBitmap(R.id.img, render(ctx, d, wide));
        Intent open = new Intent(ctx, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        // FLAG_IMMUTABLE (API 23 以降で使える定数値)
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | 0x04000000;
        rv.setOnClickPendingIntent(R.id.img, PendingIntent.getActivity(ctx, wide ? 2 : 1, open, flags));
        return rv;
    }

    // ---------------- 描画 ----------------

    private static Typeface zen, jp;

    private static void text(Canvas c, Paint tp, String t, float x, float y, float size, int color,
                             Typeface tf, Paint.Align a) {
        tp.setTypeface(tf);
        tp.setTextSize(size);
        tp.setColor(color);
        tp.setTextAlign(a);
        c.drawText(t, x, y, tp);
    }

    private static String fit(Paint tp, String t, float size, Typeface tf, float max) {
        tp.setTypeface(tf);
        tp.setTextSize(size);
        if (tp.measureText(t) <= max) return t;
        while (t.length() > 1 && tp.measureText(t + "…") > max) t = t.substring(0, t.length() - 1);
        return t + "…";
    }

    static Bitmap render(Context ctx, WeatherData d, boolean wide) {
        if (zen == null) {
            zen = Typeface.createFromAsset(ctx.getAssets(), "zendots.ttf");
            jp = Typeface.createFromAsset(ctx.getAssets(), "zenkaku.ttf");
        }
        int W = wide ? 1000 : 460, H = 460;
        Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);

        // 背景カード
        RectF rf = new RectF(4, 4, W - 4, H - 4);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xF2121214);
        c.drawRoundRect(rf, 56, 56, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3);
        p.setColor(WeatherView.CARD_STROKE);
        c.drawRoundRect(rf, 56, 56, p);
        p.setStyle(Paint.Style.FILL);

        if (d == null) {
            text(c, tp, "MiniM Weather", W / 2f, H / 2f - 10, 40, WeatherView.GOLD, jp, Paint.Align.CENTER);
            text(c, tp, "タップしてアプリを開く", W / 2f, H / 2f + 50, 30, WeatherView.SUB, jp, Paint.Align.CENTER);
            return bmp;
        }

        WeatherView iv = new WeatherView(ctx); // アイコン描画だけ借りる
        String temp = Math.round(d.temp) + "°";
        String hilo = "最高 " + Math.round(d.dayMax[0]) + "°  最低 " + Math.round(d.dayMin[0]) + "°";
        float L = 44;

        if (!wide) {
            float maxName = W - L - 160;
            text(c, tp, fit(tp, d.place, 34, jp, maxName), L, 78, 34, 0xFFE6E6E8, jp, Paint.Align.LEFT);
            iv.icon(c, d.code, d.isDay, W - 88, 92, 54, 0xFF121214);
            text(c, tp, temp, L - 4, 270, 128, WeatherView.CREAM, zen, Paint.Align.LEFT);
            text(c, tp, fit(tp, WeatherData.describe(d.code), 34, jp, W - 2 * L), L, 340, 34, WeatherView.WHITE, jp, Paint.Align.LEFT);
            text(c, tp, hilo, L, 400, 28, WeatherView.SUB, jp, Paint.Align.LEFT);
            return bmp;
        }

        // 横長: 左に現在、右に4時間ぶんの予報
        float split = 430;
        text(c, tp, fit(tp, d.place, 36, jp, split - L - 160), L, 82, 36, 0xFFE6E6E8, jp, Paint.Align.LEFT);
        text(c, tp, temp, L - 4, 270, 128, WeatherView.CREAM, zen, Paint.Align.LEFT);
        text(c, tp, fit(tp, WeatherData.describe(d.code), 34, jp, split - L - 20), L, 340, 34, WeatherView.WHITE, jp, Paint.Align.LEFT);
        text(c, tp, hilo, L, 400, 28, WeatherView.SUB, jp, Paint.Align.LEFT);
        iv.icon(c, d.code, d.isDay, split - 80, 92, 54, 0xFF121214);

        p.setColor(0xFF2A2A2E);
        c.drawRect(split, 60, split + 2, H - 60, p);

        int n = 4;
        float colW = (W - split - 30) / n;
        for (int k = 1; k <= n && k < d.hourCount; k++) {
            float cx = split + 15 + colW * (k - 0.5f);
            String lab = d.hourLabel[k] == null ? "" : d.hourLabel[k] + "時";
            text(c, tp, lab, cx, 120, 30, WeatherView.SUB, jp, Paint.Align.CENTER);
            iv.icon(c, d.hourCode[k], d.hourDay[k], cx, 228, 44, 0xFF121214);
            text(c, tp, Math.round(d.hourTemp[k]) + "°", cx, 345, 40, 0xFFDCDCDE, zen, Paint.Align.CENTER);
            if (d.hourPop[k] > 0)
                text(c, tp, d.hourPop[k] + "%", cx, 395, 26, WeatherView.RAIN, jp, Paint.Align.CENTER);
        }
        return bmp;
    }
}
