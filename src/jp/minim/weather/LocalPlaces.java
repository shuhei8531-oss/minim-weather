package jp.minim.weather;

import android.content.Context;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** アプリに同梱した全国の市区町村リスト（読みがな付き）から、1文字目から候補を出す。 */
public class LocalPlaces {
    private static String[] pref, name, kana, roma;
    private static double[] lat, lon;

    public static synchronized void load(Context ctx) {
        if (name != null) return;
        List<String[]> rows = new ArrayList<String[]>();
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(ctx.getAssets().open("cities.tsv"), "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) {
                String[] f = line.split("\t");
                if (f.length == 6) rows.add(f);
            }
            r.close();
        } catch (Exception ignored) { }
        int n = rows.size();
        pref = new String[n]; name = new String[n]; kana = new String[n]; roma = new String[n];
        lat = new double[n]; lon = new double[n];
        for (int i = 0; i < n; i++) {
            String[] f = rows.get(i);
            pref[i] = f[0]; name[i] = f[1]; kana[i] = f[2]; roma[i] = f[3];
            lat[i] = Double.parseDouble(f[4]); lon[i] = Double.parseDouble(f[5]);
        }
    }

    /** ひらがな → カタカナ、空白除去、小文字化 */
    static String norm(String s) {
        StringBuilder b = new StringBuilder();
        for (char ch : s.toCharArray()) {
            if (ch >= 0x3041 && ch <= 0x3096) ch = (char) (ch + 0x60);
            if (Character.isWhitespace(ch) || ch == '　') continue;
            b.append(Character.toLowerCase(ch));
        }
        return b.toString();
    }

    public static List<WeatherData.Place> search(Context ctx, String q, int limit) {
        load(ctx);
        final String k = norm(q);
        List<WeatherData.Place> out = new ArrayList<WeatherData.Place>();
        if (k.isEmpty() || name == null) return out;
        final List<int[]> hits = new ArrayList<int[]>(); // {index, tier}
        for (int i = 0; i < name.length; i++) {
            int tier;
            if (name[i].startsWith(k) || kana[i].startsWith(k) || roma[i].startsWith(k)) tier = 0;
            else if (name[i].contains(k) || kana[i].contains(k) || (k.length() >= 3 && roma[i].contains(k))) tier = 1;
            else if (pref[i].startsWith(k) || (pref[i] + name[i]).startsWith(k)) tier = 2;
            else continue;
            hits.add(new int[]{i, tier});
        }
        Collections.sort(hits, new Comparator<int[]>() {
            @Override public int compare(int[] a, int[] b) {
                if (a[1] != b[1]) return a[1] - b[1];
                int la = name[a[0]].length(), lb = name[b[0]].length();
                if (la != lb) return la - lb;
                return a[0] - b[0];
            }
        });
        for (int[] h : hits) {
            if (out.size() >= limit) break;
            int i = h[0];
            WeatherData.Place p = new WeatherData.Place();
            p.title = name[i];
            p.sub = pref[i] + ", 日本";
            p.name = pref[i] + " " + name[i];
            p.lat = lat[i];
            p.lon = lon[i];
            out.add(p);
        }
        return out;
    }
}
