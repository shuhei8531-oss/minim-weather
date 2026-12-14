package jp.minim.weather;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.text.InputType;
import android.widget.EditText;
import android.widget.FrameLayout;
import org.json.JSONArray;
import org.json.JSONObject;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;

import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity implements WeatherView.Listener {

    private static final int REQ_LOC = 1;
    private static final double TOKYO_LAT = 35.6812, TOKYO_LON = 139.7671;

    private WeatherView view;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private LocationManager lm;
    private boolean waiting;
    private LocationListener oneShot;
    private long lastFetch;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        view = new WeatherView(this);
        view.setListener(this);
        view.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        view.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets in) {
                view.setInsets(in.getSystemWindowInsetTop(), in.getSystemWindowInsetBottom());
                return in;
            }
        });
        setContentView(view);
        lm = (LocationManager) getSystemService(LOCATION_SERVICE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 10分以上たっていたら自動で更新
        if (System.currentTimeMillis() - lastFetch > 10 * 60 * 1000) start();
    }

    @Override
    public void onRefreshRequested() { start(); }

    private boolean hasLocPerm() {
        return checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private SharedPreferences sp() { return getPreferences(MODE_PRIVATE); }

    private void start() {
        if (waiting) return;
        SharedPreferences sp = sp();
        if ("manual".equals(sp.getString("mode", "gps"))) {
            waiting = true;
            load(Double.longBitsToDouble(sp.getLong("mlat", 0)),
                 Double.longBitsToDouble(sp.getLong("mlon", 0)), sp.getString("mname", ""));
            return;
        }
        if (!hasLocPerm()) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION}, REQ_LOC);
            return;
        }
        waiting = true;
        view.setStatus("現在地を確認しています…");
        Location best = null;
        try {
            for (String pr : lm.getProviders(true)) {
                Location l = lm.getLastKnownLocation(pr);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            }
        } catch (SecurityException ignored) { }

        // 30分以内の位置ならそのまま使う
        if (best != null && System.currentTimeMillis() - best.getTime() < 30 * 60 * 1000) {
            load(best.getLatitude(), best.getLongitude(), null);
            return;
        }
        final Location fallback = best;
        oneShot = new LocationListener() {
            @Override public void onLocationChanged(Location l) { finishLocate(l); }
            @Override public void onStatusChanged(String p, int s, Bundle e) { }
            @Override public void onProviderEnabled(String p) { }
            @Override public void onProviderDisabled(String p) { }
        };
        try {
            String pr = lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
                    ? LocationManager.NETWORK_PROVIDER : LocationManager.GPS_PROVIDER;
            lm.requestSingleUpdate(pr, oneShot, Looper.getMainLooper());
        } catch (Exception e) {
            finishLocate(fallback);
            return;
        }
        // 10秒で見つからなければ、古い位置か東京で表示する
        ui.postDelayed(new Runnable() {
            @Override public void run() { if (oneShot != null) finishLocate(fallback); }
        }, 10000);
    }

    private void finishLocate(Location l) {
        if (oneShot != null) {
            try { lm.removeUpdates(oneShot); } catch (Exception ignored) { }
            oneShot = null;
        } else if (!waiting) {
            return;
        }
        if (l != null) {
            load(l.getLatitude(), l.getLongitude(), null);
        } else {
            SharedPreferences sp = getPreferences(MODE_PRIVATE);
            load(Double.longBitsToDouble(sp.getLong("lat", Double.doubleToLongBits(TOKYO_LAT))),
                 Double.longBitsToDouble(sp.getLong("lon", Double.doubleToLongBits(TOKYO_LON))), null);
        }
    }

    private void load(final double lat, final double lon, final String fixedName) {
        view.setStatus("天気を取得しています…");
        if (fixedName == null) {
            sp().edit().putLong("lat", Double.doubleToLongBits(lat))
                    .putLong("lon", Double.doubleToLongBits(lon)).apply();
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final WeatherData d = WeatherData.fetch(lat, lon);
                    d.place = fixedName != null ? fixedName : placeName(lat, lon);
                    if (fixedName == null) sp().edit().putString("wname", d.place).apply();
                    try { WeatherWidget.pushAll(getApplicationContext(), d); } catch (Exception ignored) { }
                    ui.post(new Runnable() {
                        @Override public void run() {
                            waiting = false;
                            lastFetch = System.currentTimeMillis();
                            view.setData(d);
                        }
                    });
                } catch (final Exception e) {
                    ui.post(new Runnable() {
                        @Override public void run() {
                            waiting = false;
                            view.setStatus("取得できませんでした（タップで再試行）");
                        }
                    });
                }
            }
        }).start();
    }

    private String placeName(double lat, double lon) {
        try {
            if (Geocoder.isPresent()) {
                List<Address> a = new Geocoder(this, Locale.JAPAN).getFromLocation(lat, lon, 1);
                if (a != null && !a.isEmpty()) {
                    Address ad = a.get(0);
                    String pref = ad.getAdminArea() != null ? ad.getAdminArea() : "";
                    String city = ad.getLocality() != null ? ad.getLocality()
                            : (ad.getSubAdminArea() != null ? ad.getSubAdminArea() : "");
                    String sub = ad.getSubLocality() != null ? " " + ad.getSubLocality() : "";
                    String r = (pref + " " + city + sub).trim();
                    if (!r.isEmpty()) return r;
                }
            }
        } catch (Exception ignored) { }
        return String.format(Locale.JAPAN, "北緯%.2f° 東経%.2f°", lat, lon);
    }

    // ---------- 場所の切り替え・検索 ----------
    private static final int DLG = android.R.style.Theme_Material_Dialog_Alert;

    private JSONArray recents() {
        try { return new JSONArray(sp().getString("recents", "[]")); } catch (Exception e) { return new JSONArray(); }
    }

    private static final int REQ_SEARCH = 2;

    @Override
    public void onPlaceTapped() {
        startActivityForResult(new android.content.Intent(this, SearchActivity.class), REQ_SEARCH);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    @Override
    protected void onActivityResult(int req, int res, android.content.Intent data) {
        if (req != REQ_SEARCH || res != RESULT_OK || data == null) return;
        if (data.hasExtra("name")) {
            choose(data.getStringExtra("name"), data.getDoubleExtra("lat", 0), data.getDoubleExtra("lon", 0),
                    data.getStringExtra("sub"));
        } else {
            sp().edit().putString("mode", "gps").apply();
            refreshNow();
        }
    }

    private void refreshNow() { waiting = false; start(); }

    private void showSearch() {
        final EditText et = new EditText(this);
        et.setHint("例：横浜、札幌、ロンドン");
        et.setSingleLine(true);
        et.setInputType(InputType.TYPE_CLASS_TEXT);
        FrameLayout box = new FrameLayout(this);
        int pad = (int) (24 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(et);
        new AlertDialog.Builder(this, DLG)
                .setTitle("場所を検索")
                .setView(box)
                .setPositiveButton("検索", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        String q = et.getText().toString().trim();
                        if (!q.isEmpty()) runSearch(q);
                    }
                })
                .setNegativeButton("キャンセル", null)
                .show();
        et.requestFocus();
    }

    private void runSearch(final String q) {
        view.setStatus("「" + q + "」を検索しています…");
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final List<WeatherData.Place> res = WeatherData.search(q);
                    ui.post(new Runnable() { @Override public void run() { showResults(q, res); } });
                } catch (Exception e) {
                    ui.post(new Runnable() { @Override public void run() {
                        view.setStatus("検索できませんでした（タップで更新）");
                    } });
                }
            }
        }).start();
    }

    private void showResults(String q, final List<WeatherData.Place> res) {
        view.setStatus(null);
        if (res.isEmpty()) {
            new AlertDialog.Builder(this, DLG).setTitle("見つかりませんでした")
                    .setMessage("「" + q + "」に一致する場所がありません。別の書き方で試してください。")
                    .setPositiveButton("もう一度検索", new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int w) { showSearch(); }
                    })
                    .setNegativeButton("閉じる", null).show();
            return;
        }
        String[] labels = new String[res.size()];
        for (int i = 0; i < res.size(); i++) labels[i] = res.get(i).label;
        new AlertDialog.Builder(this, DLG)
                .setTitle("「" + q + "」の検索結果")
                .setItems(labels, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        WeatherData.Place pl = res.get(w);
                        choose(pl.name, pl.lat, pl.lon);
                    }
                })
                .setNegativeButton("閉じる", null)
                .show();
    }

    private void choose(String name, double lat, double lon) { choose(name, lat, lon, ""); }

    private void choose(String name, double lat, double lon, String sub) {
        // 最近使った場所（最大5件）に追加
        JSONArray old = recents(), now = new JSONArray();
        try {
            JSONObject o = new JSONObject();
            o.put("name", name); o.put("lat", lat); o.put("lon", lon); o.put("sub", sub == null ? "" : sub);
            now.put(o);
            for (int i = 0; i < old.length() && now.length() < 5; i++) {
                if (!name.equals(old.optJSONObject(i).optString("name"))) now.put(old.optJSONObject(i));
            }
        } catch (Exception ignored) { }
        sp().edit().putString("mode", "manual").putString("mname", name)
                .putLong("mlat", Double.doubleToLongBits(lat))
                .putLong("mlon", Double.doubleToLongBits(lon))
                .putString("recents", now.toString()).apply();
        refreshNow();
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        if (req != REQ_LOC) return;
        if (hasLocPerm()) {
            start();
        } else {
            // 位置情報なし → 前回の場所か東京
            waiting = true;
            finishLocate(null);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (oneShot != null) {
            try { lm.removeUpdates(oneShot); } catch (Exception ignored) { }
            oneShot = null;
            waiting = false;
        }
    }
}
