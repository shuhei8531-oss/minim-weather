package jp.minim.weather;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;

/** 場所の検索画面。入力に合わせて候補をカードで表示する。 */
public class SearchActivity extends Activity {

    private Typeface jpFont;
    private LinearLayout list;
    private EditText field;
    private View clear;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private Runnable pending;
    private int seq;

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private GradientDrawable round(int color, float radiusDp, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        if (stroke != 0) g.setStroke(dp(1), stroke);
        return g;
    }

    private TextView tv(String t, float sp, int color, Typeface tf) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        v.setTextColor(color);
        if (tf != null) v.setTypeface(tf);
        return v;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        jpFont = Typeface.createFromAsset(getAssets(), "zenkaku.ttf");
        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);

        final LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(WeatherView.BG);
        root.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override public WindowInsets onApplyWindowInsets(View v, WindowInsets in) {
                v.setPadding(0, in.getSystemWindowInsetTop(), 0, in.getSystemWindowInsetBottom());
                return in.consumeSystemWindowInsets();
            }
        });

        // ヘッダー（戻る ＋ タイトル）
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(8), dp(8), dp(16), dp(8));
        View back = new View(this) {
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c) {
                p.setColor(Color.WHITE);
                p.setStrokeWidth(dp(2.5f));
                p.setStrokeCap(Paint.Cap.ROUND);
                float cx = getWidth() / 2f, cy = getHeight() / 2f, s = dp(9);
                c.drawLine(cx - s, cy, cx + s, cy, p);
                c.drawLine(cx - s, cy, cx - s * 0.35f, cy - s * 0.65f, p);
                c.drawLine(cx - s, cy, cx - s * 0.35f, cy + s * 0.65f, p);
            }
        };
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        head.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView title = tv("場所", 24, Color.WHITE, jpFont);
        title.setPadding(dp(12), 0, 0, 0);
        head.addView(title);
        root.addView(head);

        // 検索欄
        FrameLayout bar = new FrameLayout(this);
        bar.setBackground(round(0xFF1E1E21, 28, 0xFF463C14));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56));
        blp.setMargins(dp(16), dp(12), dp(16), dp(8));
        field = new EditText(this);
        field.setBackground(null);
        field.setSingleLine(true);
        field.setHint("地名を入力（ひらがなでもOK）");
        field.setHintTextColor(0xFF6E6E73);
        field.setTextColor(Color.WHITE);
        field.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        field.setInputType(InputType.TYPE_CLASS_TEXT);
        field.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        field.setPadding(dp(22), 0, dp(56), 0);
        bar.addView(field, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        clear = new View(this) {
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c) {
                p.setColor(Color.WHITE);
                p.setStrokeWidth(dp(2.2f));
                p.setStrokeCap(Paint.Cap.ROUND);
                float cx = getWidth() / 2f, cy = getHeight() / 2f, s = dp(7);
                c.drawLine(cx - s, cy - s, cx + s, cy + s, p);
                c.drawLine(cx - s, cy + s, cx + s, cy - s, p);
            }
        };
        clear.setVisibility(View.GONE);
        clear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { field.setText(""); }
        });
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.END | Gravity.CENTER_VERTICAL);
        clp.setMargins(0, 0, dp(6), 0);
        bar.addView(clear, clp);
        root.addView(bar, blp);

        // 結果リスト
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(16), dp(4), dp(16), dp(24));
        sv.addView(list);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);

        field.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable e) { onQuery(e.toString().trim(), 350); }
        });
        field.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int id, KeyEvent ev) {
                onQuery(field.getText().toString().trim(), 0);
                ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(field.getWindowToken(), 0);
                return true;
            }
        });
        field.requestFocus();
        showDefaults();
    }

    private List<WeatherData.Place> localHits = new java.util.ArrayList<WeatherData.Place>();

    private void onQuery(final String q, long delay) {
        clear.setVisibility(q.isEmpty() ? View.GONE : View.VISIBLE);
        if (pending != null) ui.removeCallbacks(pending);
        if (q.isEmpty()) { seq++; showDefaults(); return; }
        final int my = ++seq;
        // 1文字目から、同梱の市区町村リストですぐに候補を出す
        localHits = LocalPlaces.search(this, q, 20);
        if (!localHits.isEmpty()) showResults(new java.util.ArrayList<WeatherData.Place>());
        // 2文字以上なら、海外の都市なども含めてネットでも検索して後ろに足す
        if (LocalPlaces.norm(q).length() < 2) {
            if (localHits.isEmpty()) message("候補がありません。もう少し入力してください。");
            return;
        }
        pending = new Runnable() {
            @Override public void run() {
                new Thread(new Runnable() {
                    @Override public void run() {
                        try {
                            final List<WeatherData.Place> res = WeatherData.search(q);
                            ui.post(new Runnable() { @Override public void run() { if (my == seq) showResults(res); } });
                        } catch (Exception e) {
                            ui.post(new Runnable() { @Override public void run() {
                                if (my == seq && localHits.isEmpty()) message("検索できませんでした。通信状態を確認してください。");
                            } });
                        }
                    }
                }).start();
            }
        };
        ui.postDelayed(pending, delay);
    }

    /** 何も入力していないとき：現在地と最近の場所 */
    private void showDefaults() {
        list.removeAllViews();
        addCard("現在地", "GPSの位置を使う", true, new View.OnClickListener() {
            @Override public void onClick(View v) { done(null, 0, 0); }
        });
        try {
            SharedPreferences sp = getSharedPreferences("MainActivity", MODE_PRIVATE);
            JSONArray rec = new JSONArray(sp.getString("recents", "[]"));
            if (rec.length() > 0) {
                TextView h = tv("最近の場所", 14, WeatherView.SUB, jpFont);
                h.setPadding(dp(8), dp(18), 0, dp(6));
                list.addView(h);
            }
            for (int i = 0; i < rec.length(); i++) {
                final JSONObject o = rec.getJSONObject(i);
                addCard(o.optString("name"), o.optString("sub", ""), false, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        done(o.optString("name"), o.optDouble("lat"), o.optDouble("lon"), o.optString("sub", ""));
                    }
                });
            }
        } catch (Exception ignored) { }
    }

    private void showResults(List<WeatherData.Place> online) {
        list.removeAllViews();
        List<WeatherData.Place> res = new java.util.ArrayList<WeatherData.Place>(localHits);
        java.util.Set<String> seen = new java.util.HashSet<String>();
        for (WeatherData.Place p : res) seen.add(p.title + "|" + p.sub);
        for (WeatherData.Place p : online) {
            String key = p.title + "|" + p.sub;
            // 国内の市区町村は同梱リストを優先（重複を除く）
            boolean dupJp = p.sub != null && p.sub.endsWith("日本") && !localHits.isEmpty()
                    && (seen.contains(key) || seen.contains(p.title + "市|" + p.sub));
            if (!dupJp && seen.add(key)) res.add(p);
        }
        if (res.isEmpty()) { message("見つかりませんでした。別の書き方で試してください。"); return; }
        for (final WeatherData.Place pl : res) {
            addCard(pl.title, pl.sub, false, new View.OnClickListener() {
                @Override public void onClick(View v) { done(pl.name, pl.lat, pl.lon, pl.sub); }
            });
        }
        TextView cr = tv("国内の地名: Geolonia 住所データ (CC BY 4.0)", 11, 0xFF6E6E73, null);
        cr.setPadding(dp(8), dp(12), 0, 0);
        list.addView(cr);
    }

    private void message(String m) {
        list.removeAllViews();
        TextView t = tv(m, 15, WeatherView.SUB, jpFont);
        t.setPadding(dp(8), dp(24), dp(8), 0);
        list.addView(t);
    }

    private void addCard(String title, String sub, boolean accent, View.OnClickListener l) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(22), dp(16), dp(22), dp(16));
        card.setBackground(round(0xFF1A1A1C, 22, accent ? 0xFF6B5A12 : 0));
        card.addView(tv(title, 22, accent ? WeatherView.CREAM : Color.WHITE, null));
        if (sub != null && !sub.isEmpty()) {
            TextView s = tv(sub, 15, WeatherView.SUB, null);
            s.setPadding(0, dp(4), 0, 0);
            card.addView(s);
        }
        card.setClickable(true);
        card.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(6));
        list.addView(card, lp);
    }

    private void done(String name, double lat, double lon) { done(name, lat, lon, ""); }

    private void done(String name, double lat, double lon, String sub) {
        Intent r = new Intent();
        if (name != null) {
            r.putExtra("name", name);
            r.putExtra("lat", lat);
            r.putExtra("lon", lon);
            r.putExtra("sub", sub);
        }
        setResult(RESULT_OK, r);
        finish();
    }
}
