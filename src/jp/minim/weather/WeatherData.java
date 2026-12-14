package jp.minim.weather;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Open-Meteo の予報を取得して保持する。 */
public class WeatherData {
    public String place = "";
    public double lat, lon;

    // 現在
    public double temp, feels, wind;
    public int humidity, code, windDir;
    public boolean isDay = true;
    public double uvNow;
    public long fetchedAt;

    // 1時間ごと（現在から12時間）
    public final int hourCount = 12;
    public String[] hourLabel = new String[hourCount];
    public double[] hourTemp = new double[hourCount];
    public int[] hourCode = new int[hourCount];
    public boolean[] hourDay = new boolean[hourCount];
    public int[] hourPop = new int[hourCount];

    // 日ごと
    public int dayCount;
    public String[] dayLabel = new String[7];
    public double[] dayMax = new double[7];
    public double[] dayMin = new double[7];
    public int[] dayCode = new int[7];
    public int[] dayPop = new int[7];
    public double uvMaxToday;
    public long sunrise, sunset; // epoch millis (今日)

    private static final SimpleDateFormat ISO =
            new SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US);
    private static final SimpleDateFormat DAY =
            new SimpleDateFormat("yyyy-MM-dd", Locale.US);
    private static final String[] WEEK = {"日", "月", "火", "水", "木", "金", "土"};

    public static WeatherData fetch(double lat, double lon) throws Exception {
        String url = String.format(Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
                        + "&current=temperature_2m,apparent_temperature,relative_humidity_2m,"
                        + "weather_code,wind_speed_10m,wind_direction_10m,is_day"
                        + "&hourly=temperature_2m,weather_code,is_day,uv_index,precipitation_probability"
                        + "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,"
                        + "uv_index_max,precipitation_probability_max"
                        + "&timezone=auto&forecast_days=7&wind_speed_unit=ms",
                lat, lon);
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(15000);
        StringBuilder sb = new StringBuilder();
        BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
        String line;
        while ((line = r.readLine()) != null) sb.append(line);
        r.close();
        c.disconnect();

        JSONObject j = new JSONObject(sb.toString());
        WeatherData w = new WeatherData();
        w.lat = lat;
        w.lon = lon;
        w.fetchedAt = System.currentTimeMillis();

        JSONObject cur = j.getJSONObject("current");
        w.temp = cur.getDouble("temperature_2m");
        w.feels = cur.getDouble("apparent_temperature");
        w.humidity = cur.getInt("relative_humidity_2m");
        w.code = cur.getInt("weather_code");
        w.wind = cur.getDouble("wind_speed_10m");
        w.windDir = cur.getInt("wind_direction_10m");
        w.isDay = cur.getInt("is_day") == 1;
        String curTime = cur.getString("time").substring(0, 13); // yyyy-MM-ddTHH

        JSONObject h = j.getJSONObject("hourly");
        JSONArray ht = h.getJSONArray("time");
        int start = 0;
        for (int i = 0; i < ht.length(); i++) {
            if (ht.getString(i).substring(0, 13).compareTo(curTime) >= 0) { start = i; break; }
        }
        JSONArray htemp = h.getJSONArray("temperature_2m");
        JSONArray hcode = h.getJSONArray("weather_code");
        JSONArray hday = h.getJSONArray("is_day");
        JSONArray huv = h.getJSONArray("uv_index");
        JSONArray hpop = h.getJSONArray("precipitation_probability");
        w.uvNow = huv.optDouble(start, 0);
        for (int k = 0; k < w.hourCount; k++) {
            int i = Math.min(start + k, ht.length() - 1);
            String t = ht.getString(i);
            w.hourLabel[k] = k == 0 ? "今" : String.valueOf(Integer.parseInt(t.substring(11, 13)));
            w.hourTemp[k] = htemp.getDouble(i);
            w.hourCode[k] = hcode.getInt(i);
            w.hourDay[k] = hday.getInt(i) == 1;
            w.hourPop[k] = hpop.optInt(i, 0);
        }

        JSONObject d = j.getJSONObject("daily");
        JSONArray dt = d.getJSONArray("time");
        w.dayCount = Math.min(7, dt.length());
        java.util.Calendar cal = java.util.Calendar.getInstance();
        for (int i = 0; i < w.dayCount; i++) {
            Date day = DAY.parse(dt.getString(i));
            cal.setTime(day);
            w.dayLabel[i] = i == 0 ? "今日" : WEEK[cal.get(java.util.Calendar.DAY_OF_WEEK) - 1];
            w.dayMax[i] = d.getJSONArray("temperature_2m_max").getDouble(i);
            w.dayMin[i] = d.getJSONArray("temperature_2m_min").getDouble(i);
            w.dayCode[i] = d.getJSONArray("weather_code").getInt(i);
            w.dayPop[i] = d.getJSONArray("precipitation_probability_max").optInt(i, 0);
        }
        w.uvMaxToday = d.getJSONArray("uv_index_max").optDouble(0, 0);
        w.sunrise = ISO.parse(d.getJSONArray("sunrise").getString(0)).getTime();
        w.sunset = ISO.parse(d.getJSONArray("sunset").getString(0)).getTime();
        return w;
    }

    /** 場所の検索結果 */
    public static class Place {
        public String name, label, title, sub;
        public double lat, lon;
    }

    /** Open-Meteo Geocoding で地名を検索する */
    public static java.util.List<Place> search(String q) throws Exception {
        String url = "https://geocoding-api.open-meteo.com/v1/search?count=10&language=ja&format=json&name="
                + java.net.URLEncoder.encode(q, "UTF-8");
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(15000);
        StringBuilder sb = new StringBuilder();
        BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
        String line;
        while ((line = r.readLine()) != null) sb.append(line);
        r.close();
        c.disconnect();
        java.util.List<Place> out = new java.util.ArrayList<Place>();
        JSONObject j = new JSONObject(sb.toString());
        JSONArray a = j.optJSONArray("results");
        if (a == null) return out;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            Place pl = new Place();
            pl.lat = o.getDouble("latitude");
            pl.lon = o.getDouble("longitude");
            String name = o.optString("name", "");
            String a1 = o.optString("admin1", "");
            String country = o.optString("country", "");
            boolean jp = "JP".equals(o.optString("country_code", ""));
            // 表示名: 日本なら「都道府県 市区町村」、海外なら「都市, 国」
            pl.name = jp ? ((a1.isEmpty() || a1.equals(name)) ? name : a1 + " " + name) : name;
            StringBuilder lb = new StringBuilder(name);
            if (!a1.isEmpty() && !a1.equals(name)) lb.append("（").append(a1);
            if (!jp && !country.isEmpty()) lb.append(a1.isEmpty() || a1.equals(name) ? "（" : "・").append(country);
            if (lb.indexOf("（") >= 0) lb.append("）");
            pl.label = lb.toString();
            pl.title = name;
            StringBuilder sb2 = new StringBuilder();
            if (!a1.isEmpty() && !a1.equals(name)) sb2.append(a1);
            if (!country.isEmpty()) { if (sb2.length() > 0) sb2.append(", "); sb2.append(country); }
            pl.sub = sb2.toString();
            out.add(pl);
        }
        return out;
    }

    public static String describe(int code) {
        if (code == 0) return "快晴";
        if (code == 1) return "晴れ";
        if (code == 2) return "晴れ時々くもり";
        if (code == 3) return "くもり";
        if (code == 45 || code == 48) return "霧";
        if (code >= 51 && code <= 57) return "霧雨";
        if (code >= 61 && code <= 67) return "雨";
        if (code >= 71 && code <= 77) return "雪";
        if (code >= 80 && code <= 82) return "にわか雨";
        if (code >= 85 && code <= 86) return "にわか雪";
        if (code >= 95) return "雷雨";
        return "―";
    }

    /** アイコンの種類: 0=晴れ 1=晴れ時々くもり 2=くもり 3=霧 4=雨 5=雪 6=雷 */
    public static int iconType(int code) {
        if (code <= 1) return 0;
        if (code == 2) return 1;
        if (code == 3) return 2;
        if (code == 45 || code == 48) return 3;
        if ((code >= 51 && code <= 67) || (code >= 80 && code <= 82)) return 4;
        if ((code >= 71 && code <= 77) || code == 85 || code == 86) return 5;
        if (code >= 95) return 6;
        return 2;
    }

    public static String uvLevel(double uv) {
        if (uv < 3) return "弱い";
        if (uv < 6) return "中程度";
        if (uv < 8) return "強い";
        if (uv < 11) return "非常に強い";
        return "極端に強い";
    }

    public static String windName(int deg) {
        String[] n = {"北", "北東", "東", "南東", "南", "南西", "西", "北西"};
        return n[(int) Math.round(((deg % 360) + 360) % 360 / 45.0) % 8];
    }
}
