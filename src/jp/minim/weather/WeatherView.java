package jp.minim.weather;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.OverScroller;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 画面全体を Canvas で描く。縦スクロールと、1時間ごとの横スクロールに対応。 */
public class WeatherView extends View {

    public interface Listener { void onRefreshRequested(); void onPlaceTapped(); }

    static final int BG = 0xFF0A0A0C;
    static final int CARD = 0xEB18181A;
    static final int CARD_STROKE = 0xFF463C14;
    static final int GOLD = 0xFFB59404;
    static final int CREAM = 0xFFFFF1B4;
    static final int WHITE = 0xFFFFFFFF;
    static final int SUB = 0xFFA5A5AA;
    static final int TRACK = 0xFF37373A;
    static final int RAIN = 0xFF78A0E6;
    static final int CLOUD = 0xFFC8C8CD;

    private final Typeface zen, jpFont;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final Path path = new Path();

    private WeatherData data;
    private String status = "現在地を確認しています…";
    private Listener listener;
    private int insetTop, insetBottom;

    // スクロール
    private float scrollY, hourScroll, maxScrollY, maxHourScroll;
    private final OverScroller scroller;
    private final OverScroller hourScroller;
    private VelocityTracker vt;
    private float downX, downY, lastX, lastY;
    private int mode; // 0=未定 1=縦 2=横
    private boolean downInHourly;
    private final int slop;
    private float hourTop, hourBottom, footerTop, placeBottom;

    public WeatherView(Context ctx) {
        super(ctx);
        zen = Typeface.createFromAsset(ctx.getAssets(), "zendots.ttf");
        jpFont = Typeface.createFromAsset(ctx.getAssets(), "zenkaku.ttf");
        scroller = new OverScroller(ctx);
        hourScroller = new OverScroller(ctx);
        slop = ViewConfiguration.get(ctx).getScaledTouchSlop();
        setBackgroundColor(BG);
    }

    public void setListener(Listener l) { listener = l; }
    public void setInsets(int top, int bottom) { insetTop = top; insetBottom = bottom; invalidate(); }
    public void setStatus(String s) { status = s; invalidate(); }
    public void setData(WeatherData d) { data = d; status = null; invalidate(); }
    public WeatherData getData() { return data; }

    // ---------- 描画ヘルパー ----------
    private float s() { return getWidth() / 1080f; }

    private void text(Canvas c, String t, float x, float y, float size, int color, Typeface tf, Paint.Align a) {
        tp.setTypeface(tf);
        tp.setTextSize(size * s());
        tp.setColor(color);
        tp.setTextAlign(a);
        c.drawText(t, x, y, tp);
    }

    private float textWidth(String t, float size, Typeface tf) {
        tp.setTypeface(tf);
        tp.setTextSize(size * s());
        return tp.measureText(t);
    }

    private void card(Canvas c, float x, float y, float w, float h) {
        float r = 44 * s();
        rf.set(x, y, x + w, y + h);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(CARD);
        c.drawRoundRect(rf, r, r, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2 * s());
        p.setColor(CARD_STROKE);
        c.drawRoundRect(rf, r, r, p);
        p.setStyle(Paint.Style.FILL);
    }

    private void sun(Canvas c, float cx, float cy, float r, float w) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(GOLD);
        c.drawCircle(cx, cy, r, p);
        p.setColor(CREAM);
        p.setStrokeWidth(w);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4;
            float r1 = r * 1.35f, r2 = r * 1.75f;
            c.drawLine(cx + (float) (r1 * Math.cos(a)), cy + (float) (r1 * Math.sin(a)),
                    cx + (float) (r2 * Math.cos(a)), cy + (float) (r2 * Math.sin(a)), p);
        }
    }

    private void moon(Canvas c, float cx, float cy, float r, int bg) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(CREAM);
        c.drawCircle(cx, cy, r, p);
        p.setColor(bg);
        c.drawCircle(cx + r * 0.45f, cy - r * 0.35f, r * 0.85f, p);
    }

    private void cloud(Canvas c, float cx, float cy, float sz, int color) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        c.drawCircle(cx - 0.5f * sz, cy + 0.1f * sz, 0.45f * sz, p);
        c.drawCircle(cx, cy - 0.15f * sz, 0.6f * sz, p);
        c.drawCircle(cx + 0.55f * sz, cy + 0.1f * sz, 0.42f * sz, p);
        rf.set(cx - 0.95f * sz, cy, cx + 0.95f * sz, cy + 0.5f * sz);
        c.drawRoundRect(rf, 0.25f * sz, 0.25f * sz, p);
    }

    /** 天気アイコン。size はアイコン全体のおおよその半径。 */
    private void icon(Canvas c, int code, boolean day, float cx, float cy, float size, int bg) {
        int t = WeatherData.iconType(code);
        float lw = Math.max(2f, size * 0.12f);
        switch (t) {
            case 0:
                if (day) sun(c, cx, cy, size * 0.55f, lw); else moon(c, cx, cy, size * 0.65f, bg);
                break;
            case 1:
                if (day) sun(c, cx - size * 0.3f, cy - size * 0.3f, size * 0.42f, lw * 0.8f);
                else moon(c, cx - size * 0.3f, cy - size * 0.3f, size * 0.5f, bg);
                cloud(c, cx + size * 0.15f, cy + size * 0.15f, size * 0.62f, CLOUD);
                break;
            case 2:
                cloud(c, cx, cy, size * 0.75f, CLOUD);
                break;
            case 3:
                p.setColor(CLOUD);
                p.setStrokeWidth(lw);
                p.setStrokeCap(Paint.Cap.ROUND);
                for (int k = -1; k <= 1; k++)
                    c.drawLine(cx - size * 0.8f, cy + k * size * 0.4f, cx + size * 0.8f, cy + k * size * 0.4f, p);
                break;
            case 4:
            case 5:
            case 6:
                cloud(c, cx, cy - size * 0.25f, size * 0.7f, CLOUD);
                p.setStrokeCap(Paint.Cap.ROUND);
                if (t == 4) {
                    p.setColor(RAIN);
                    p.setStrokeWidth(lw);
                    for (int k = -1; k <= 1; k++) {
                        float x = cx + k * size * 0.45f;
                        c.drawLine(x, cy + size * 0.45f, x - size * 0.12f, cy + size * 0.8f, p);
                    }
                } else if (t == 5) {
                    p.setColor(WHITE);
                    for (int k = -1; k <= 1; k++)
                        c.drawCircle(cx + k * size * 0.45f, cy + size * 0.65f, lw * 0.9f, p);
                } else {
                    p.setColor(GOLD);
                    path.reset();
                    path.moveTo(cx + size * 0.1f, cy + size * 0.3f);
                    path.lineTo(cx - size * 0.2f, cy + size * 0.7f);
                    path.lineTo(cx + size * 0.02f, cy + size * 0.7f);
                    path.lineTo(cx - size * 0.12f, cy + size * 1.05f);
                    path.lineTo(cx + size * 0.28f, cy + size * 0.55f);
                    path.lineTo(cx + size * 0.06f, cy + size * 0.55f);
                    path.close();
                    c.drawPath(path, p);
                }
                break;
        }
    }

    private int glowColor() {
        if (data == null) return GOLD;
        int t = WeatherData.iconType(data.code);
        if (!data.isDay) return 0xFF3A3F66;
        if (t <= 1) return GOLD;
        if (t == 4 || t == 6) return 0xFF34507A;
        return 0xFF55555C;
    }

    // ---------- 描画 ----------
    @Override
    protected void onDraw(Canvas c) {
        float s = s();
        int W = getWidth(), H = getHeight();

        // 背景の光（スクロールに少しだけ追従）
        p.setShader(new RadialGradient(W * 0.78f, H * 0.12f - scrollY * 0.3f, W * 0.9f,
                (glowColor() & 0x00FFFFFF) | 0x66000000, 0x00000000, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W, H, p);
        p.setShader(null);

        if (data == null) {
            text(c, status == null ? "" : status, W / 2f, H / 2f, 44, SUB, jpFont, Paint.Align.CENTER);
            text(c, "MiniM Weather", W / 2f, H / 2f + 90 * s, 36, GOLD, jpFont, Paint.Align.CENTER);
            return;
        }

        c.save();
        c.translate(0, -scrollY);
        float y = insetTop + 40 * s;
        float M = 48 * s, CW = W - 2 * M;

        // 地名
        String pl = data.place;
        float pw = textWidth(pl, 48, jpFont);
        text(c, pl, W / 2f - 20 * s, y + 60 * s, 48, 0xFFE6E6E8, jpFont, Paint.Align.CENTER);
        // 「場所を変更できる」ことを示す小さな矢印
        float chx = W / 2f - 20 * s + pw / 2 + 30 * s, chy = y + 42 * s;
        p.setColor(GOLD);
        p.setStrokeWidth(5 * s);
        p.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(chx - 12 * s, chy - 6 * s, chx, chy + 6 * s, p);
        c.drawLine(chx, chy + 6 * s, chx + 12 * s, chy - 6 * s, p);
        placeBottom = y + 110 * s;
        // 大きなアイコン
        icon(c, data.code, data.isDay, W / 2f, y + 260 * s, 140 * s, BG);
        // 気温
        text(c, Math.round(data.temp) + "°", W / 2f + 30 * s, y + 590 * s, 230, WHITE, zen, Paint.Align.CENTER);
        text(c, WeatherData.describe(data.code), W / 2f, y + 700 * s, 60, CREAM, jpFont, Paint.Align.CENTER);
        text(c, "最高 " + Math.round(data.dayMax[0]) + "°  /  最低 " + Math.round(data.dayMin[0])
                + "°   体感 " + Math.round(data.feels) + "°", W / 2f, y + 780 * s, 40, SUB, jpFont, Paint.Align.CENTER);
        y += 840 * s;

        // ---- 1時間ごと（横スクロール） ----
        float hh = 340 * s;
        card(c, M, y, CW, hh);
        hourTop = y;
        hourBottom = y + hh;
        text(c, "1時間ごと", M + 44 * s, y + 70 * s, 38, SUB, jpFont, Paint.Align.LEFT);
        float colW = 160 * s;
        maxHourScroll = Math.max(0, data.hourCount * colW + 40 * s - CW);
        c.save();
        rf.set(M + 2 * s, y, M + CW - 2 * s, y + hh);
        c.clipRect(rf);
        for (int i = 0; i < data.hourCount; i++) {
            float cx = M + 40 * s + colW * (i + 0.5f) - hourScroll;
            String lab = data.hourLabel[i];
            boolean now = i == 0;
            text(c, lab, cx, y + 135 * s, now ? 38 : 34, now ? CREAM : 0xFFDCDCDE, now ? jpFont : zen, Paint.Align.CENTER);
            icon(c, data.hourCode[i], data.hourDay[i], cx, y + 200 * s, 30 * s, CARD | 0xFF000000);
            text(c, Math.round(data.hourTemp[i]) + "°", cx + 6 * s, y + 285 * s, 40, WHITE, zen, Paint.Align.CENTER);
            if (data.hourPop[i] >= 30)
                text(c, data.hourPop[i] + "%", cx, y + 322 * s, 26, RAIN, jpFont, Paint.Align.CENTER);
        }
        c.restore();
        y += hh + 36 * s;

        // ---- 7日間 ----
        float rowH = 100 * s;
        float wh = 120 * s + data.dayCount * rowH + 20 * s;
        card(c, M, y, CW, wh);
        text(c, "7日間の予報", M + 44 * s, y + 70 * s, 38, SUB, jpFont, Paint.Align.LEFT);
        double lo = 99, hi = -99;
        for (int i = 0; i < data.dayCount; i++) { lo = Math.min(lo, data.dayMin[i]); hi = Math.max(hi, data.dayMax[i]); }
        double span = Math.max(1, hi - lo);
        for (int i = 0; i < data.dayCount; i++) {
            float ry = y + 120 * s + i * rowH;
            float mid = ry + 50 * s;
            text(c, data.dayLabel[i], M + 44 * s, mid + 16 * s, 44, i == 0 ? CREAM : 0xFFEBEBEB, jpFont, Paint.Align.LEFT);
            icon(c, data.dayCode[i], true, M + 230 * s, mid - 4 * s, 26 * s, CARD | 0xFF000000);
            if (data.dayPop[i] >= 30)
                text(c, data.dayPop[i] + "%", M + 300 * s, mid + 12 * s, 26, RAIN, jpFont, Paint.Align.LEFT);
            text(c, Math.round(data.dayMin[i]) + "°", M + 450 * s, mid + 15 * s, 40, SUB, zen, Paint.Align.RIGHT);
            float bx0 = M + 480 * s, bx1 = M + CW - 150 * s, bh = 12 * s;
            rf.set(bx0, mid - bh / 2, bx1, mid + bh / 2);
            p.setColor(TRACK);
            c.drawRoundRect(rf, bh, bh, p);
            float a = (float) (bx0 + (data.dayMin[i] - lo) / span * (bx1 - bx0));
            float b = (float) (bx0 + (data.dayMax[i] - lo) / span * (bx1 - bx0));
            rf.set(a, mid - bh / 2, Math.max(b, a + bh), mid + bh / 2);
            p.setShader(new LinearGradient(a, 0, b, 0, CREAM, GOLD, Shader.TileMode.CLAMP));
            c.drawRoundRect(rf, bh, bh, p);
            p.setShader(null);
            text(c, Math.round(data.dayMax[i]) + "°", M + CW - 44 * s, mid + 15 * s, 40, WHITE, zen, Paint.Align.RIGHT);
        }
        y += wh + 36 * s;

        // ---- UV指数 ----
        float uh = 300 * s;
        card(c, M, y, CW, uh);
        text(c, "UV指数", M + 44 * s, y + 70 * s, 38, SUB, jpFont, Paint.Align.LEFT);
        String uvs = String.valueOf(Math.round(data.uvNow));
        text(c, uvs, M + 44 * s, y + 185 * s, 100, WHITE, zen, Paint.Align.LEFT);
        float ux = M + 60 * s + textWidth(uvs, 100, zen);
        text(c, WeatherData.uvLevel(data.uvNow), ux, y + 180 * s, 48, CREAM, jpFont, Paint.Align.LEFT);
        text(c, "今日の最大 " + String.format(Locale.JAPAN, "%.1f", data.uvMaxToday)
                + "（" + WeatherData.uvLevel(data.uvMaxToday) + "）", M + CW - 44 * s, y + 70 * s, 32, SUB, jpFont, Paint.Align.RIGHT);
        float bx0 = M + 44 * s, bx1 = M + CW - 44 * s, by = y + 240 * s, bh = 16 * s;
        rf.set(bx0, by - bh / 2, bx1, by + bh / 2);
        p.setShader(new LinearGradient(bx0, 0, bx1, 0,
                new int[]{0xFF3FA34D, 0xFFE8C93A, 0xFFF08A2C, 0xFFE0413A, 0xFF9B4FD0},
                null, Shader.TileMode.CLAMP));
        c.drawRoundRect(rf, bh, bh, p);
        p.setShader(null);
        float mx = (float) (bx0 + Math.min(1, data.uvNow / 11.0) * (bx1 - bx0));
        p.setColor(BG);
        c.drawCircle(mx, by, 16 * s, p);
        p.setColor(WHITE);
        c.drawCircle(mx, by, 11 * s, p);
        y += uh + 36 * s;

        // ---- 日の出・日の入り ----
        float sh = 440 * s;
        card(c, M, y, CW, sh);
        text(c, "日の出・日の入り", M + 44 * s, y + 70 * s, 38, SUB, jpFont, Paint.Align.LEFT);
        SimpleDateFormat hm = new SimpleDateFormat("H:mm", Locale.JAPAN);
        float ax0 = M + 150 * s, ax1 = M + CW - 150 * s, base = y + 300 * s, ar = (ax1 - ax0) / 2;
        float acx = (ax0 + ax1) / 2, av = Math.min(ar * 0.42f, 170 * s);
        // 地平線
        p.setColor(TRACK);
        p.setStrokeWidth(3 * s);
        c.drawLine(M + 44 * s, base, M + CW - 44 * s, base, p);
        // 弧
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(4 * s);
        p.setColor(0xFF5A5030);
        rf.set(acx - ar, base - av, acx + ar, base + av);
        c.drawArc(rf, 180, 180, false, p);
        long now = System.currentTimeMillis();
        float frac = (float) (now - data.sunrise) / Math.max(1, data.sunset - data.sunrise);
        if (frac > 0 && frac < 1) {
            p.setColor(GOLD);
            p.setStrokeWidth(6 * s);
            c.drawArc(rf, 180, 180 * frac, false, p);
        }
        p.setStyle(Paint.Style.FILL);
        float fc = Math.max(0, Math.min(1, frac));
        double ang = Math.PI * (1 - fc);
        float sx = acx + (float) (ar * Math.cos(ang));
        float sy = base - (float) (av * Math.sin(ang));
        if (frac > 0 && frac < 1) sun(c, sx, sy, 16 * s, 4 * s);
        else moon(c, acx, base - av * 0.55f, 22 * s, CARD | 0xFF000000);
        // 時刻は地平線の下に、ラベルと縦に並べる
        text(c, "日の出", ax0, base + 52 * s, 30, SUB, jpFont, Paint.Align.CENTER);
        text(c, hm.format(new Date(data.sunrise)), ax0, base + 112 * s, 44, CREAM, zen, Paint.Align.CENTER);
        text(c, "日の入り", ax1, base + 52 * s, 30, SUB, jpFont, Paint.Align.CENTER);
        text(c, hm.format(new Date(data.sunset)), ax1, base + 112 * s, 44, CREAM, zen, Paint.Align.CENTER);
        y += sh + 36 * s;

        // ---- 湿度・風 ----
        float hw = (CW - 36 * s) / 2, dh = 220 * s;
        card(c, M, y, hw, dh);
        text(c, "湿度", M + 40 * s, y + 66 * s, 36, SUB, jpFont, Paint.Align.LEFT);
        text(c, data.humidity + "%", M + 40 * s, y + 170 * s, 72, WHITE, zen, Paint.Align.LEFT);
        float x2 = M + hw + 36 * s;
        card(c, x2, y, hw, dh);
        text(c, "風", x2 + 40 * s, y + 66 * s, 36, SUB, jpFont, Paint.Align.LEFT);
        String wd = WeatherData.windName(data.windDir);
        text(c, wd, x2 + 40 * s, y + 170 * s, 60, WHITE, jpFont, Paint.Align.LEFT);
        text(c, String.format(Locale.JAPAN, "%.1f", data.wind), x2 + 60 * s + textWidth(wd, 60, jpFont), y + 170 * s, 60, WHITE, zen, Paint.Align.LEFT);
        text(c, "m/s", x2 + hw - 36 * s, y + 170 * s, 32, SUB, jpFont, Paint.Align.RIGHT);
        // 風向きの矢印
        y += dh + 50 * s;

        // ---- フッター ----
        footerTop = y;
        SimpleDateFormat up = new SimpleDateFormat("H:mm", Locale.JAPAN);
        text(c, "" + up.format(new Date(data.fetchedAt)) + " 更新", W / 2f, y + 40 * s, 30, SUB, jpFont, Paint.Align.CENTER);
        text(c, status != null ? status : "ここをタップして更新", W / 2f, y + 95 * s, 30, GOLD, jpFont, Paint.Align.CENTER);
        text(c, "天気データ: Open-Meteo.com (CC BY 4.0)", W / 2f, y + 160 * s, 24, 0xFF6E6E74, jpFont, Paint.Align.CENTER);
        text(c, "地名データ: Geolonia 住所データ (CC BY 4.0)", W / 2f, y + 200 * s, 24, 0xFF6E6E74, jpFont, Paint.Align.CENTER);
        text(c, "フォント: Zen Dots / Zen Kaku Gothic New (SIL OFL 1.1)", W / 2f, y + 240 * s, 24, 0xFF6E6E74, jpFont, Paint.Align.CENTER);
        y += 290 * s + insetBottom;
        c.restore();

        // ステータスバーの下に文字が潜り込まないよう、上部をフェードさせる
        if (scrollY > 0) {
            float fh = insetTop + 40 * s;
            p.setShader(new LinearGradient(0, 0, 0, fh, new int[]{BG, BG, 0x000A0A0C},
                    new float[]{0, Math.max(0.01f, insetTop / fh), 1}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, W, fh, p);
            p.setShader(null);
        }

        maxScrollY = Math.max(0, y - H);
        if (scrollY > maxScrollY) scrollY = maxScrollY;
    }

    // ---------- タッチ ----------
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (vt == null) vt = VelocityTracker.obtain();
        vt.addMovement(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                scroller.forceFinished(true);
                hourScroller.forceFinished(true);
                downX = lastX = e.getX();
                downY = lastY = e.getY();
                mode = 0;
                float cy = e.getY() + scrollY;
                downInHourly = data != null && cy >= hourTop && cy <= hourBottom;
                return true;
            case MotionEvent.ACTION_MOVE: {
                float dx = e.getX() - lastX, dy = e.getY() - lastY;
                if (mode == 0) {
                    float tx = Math.abs(e.getX() - downX), ty = Math.abs(e.getY() - downY);
                    if (tx > slop || ty > slop) mode = (downInHourly && tx > ty) ? 2 : 1;
                }
                if (mode == 1) scrollY = clamp(scrollY - dy, 0, maxScrollY);
                if (mode == 2) hourScroll = clamp(hourScroll - dx, 0, maxHourScroll);
                lastX = e.getX();
                lastY = e.getY();
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_UP:
                vt.computeCurrentVelocity(1000);
                if (mode == 1) {
                    scroller.fling(0, (int) scrollY, 0, (int) -vt.getYVelocity(), 0, 0, 0, (int) maxScrollY);
                } else if (mode == 2) {
                    hourScroller.fling((int) hourScroll, 0, (int) -vt.getXVelocity(), 0, 0, (int) maxHourScroll, 0, 0);
                } else {
                    float y = e.getY() + scrollY;
                    if (listener != null) {
                        if (data != null && y <= placeBottom) listener.onPlaceTapped();
                        else if (data == null || y >= footerTop) listener.onRefreshRequested();
                    }
                }
                vt.recycle();
                vt = null;
                postInvalidateOnAnimation();
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (vt != null) { vt.recycle(); vt = null; }
                return true;
        }
        return super.onTouchEvent(e);
    }

    @Override
    public void computeScroll() {
        boolean more = false;
        if (scroller.computeScrollOffset()) { scrollY = scroller.getCurrY(); more = true; }
        if (hourScroller.computeScrollOffset()) { hourScroll = hourScroller.getCurrX(); more = true; }
        if (more) postInvalidateOnAnimation();
    }

    private static float clamp(float v, float a, float b) { return Math.max(a, Math.min(b, v)); }
}
