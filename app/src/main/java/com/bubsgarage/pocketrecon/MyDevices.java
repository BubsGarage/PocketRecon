package com.bubsgarage.pocketrecon;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * Devices you've marked as your own (your phone's hotspot, your truck, your radio...).
 * They get a nickname, sit in their own section at the top of the lists, and never
 * set off watchlist alerts. Kept in settings, never in the code.
 */
final class MyDevices {

    static final class Mine {
        final String key;        // "W:AA:BB:..." / "B:AA:BB:..."
        String nickname;
        final int type;
        final String address;
        String vendor;
        final long added;
        boolean quietAlert;      // alert when it stops being heard

        Mine(String key, String nickname, int type, String address, String vendor, long added) {
            this.key = key;
            this.nickname = nickname;
            this.type = type;
            this.address = address;
            this.vendor = vendor;
            this.added = added;
        }
    }

    private static final String KEY = "myDevices";
    private static final LinkedHashMap<String, Mine> mine = new LinkedHashMap<>();
    private static SharedPreferences prefs;

    private MyDevices() {}

    static synchronized void load(Context c) {
        if (prefs != null) return;
        prefs = c.getApplicationContext().getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE);
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Mine m = new Mine(o.getString("key"), o.optString("nick", ""), o.optInt("type", Device.WIFI),
                        o.optString("addr", ""), o.optString("vendor", ""), o.optLong("added", 0));
                m.quietAlert = o.optBoolean("quiet", false);
                mine.put(m.key, m);
            }
        } catch (Exception ignored) {
        }
    }

    static synchronized boolean isMine(String key) { return mine.containsKey(key); }

    static synchronized Mine get(String key) { return mine.get(key); }

    static synchronized List<Mine> all() { return new ArrayList<>(mine.values()); }

    static synchronized int count() { return mine.size(); }

    static synchronized void add(Device d, String nickname) {
        Mine m = mine.get(d.key);
        if (m == null) {
            m = new Mine(d.key, nickname, d.type, d.address, d.vendor, System.currentTimeMillis());
            mine.put(d.key, m);
        } else {
            m.nickname = nickname;
            if (!d.vendor.isEmpty()) m.vendor = d.vendor;
        }
        save();
    }

    static synchronized void rename(String key, String nickname) {
        Mine m = mine.get(key);
        if (m != null) {
            m.nickname = nickname;
            save();
        }
    }

    static synchronized boolean quietAlert(String key) {
        Mine m = mine.get(key);
        return m != null && m.quietAlert;
    }

    static synchronized void setQuietAlert(String key, boolean on) {
        Mine m = mine.get(key);
        if (m != null) {
            m.quietAlert = on;
            save();
        }
    }

    static synchronized void remove(String key) {
        mine.remove(key);
        save();
    }

    /** The name to show for one of yours: its nickname, or the device's own name. */
    static synchronized String nickname(String key, String fallback) {
        Mine m = mine.get(key);
        return m == null || m.nickname.isEmpty() ? fallback : m.nickname;
    }

    private static void save() {
        if (prefs == null) return;
        try {
            JSONArray arr = new JSONArray();
            for (Mine m : mine.values()) {
                JSONObject o = new JSONObject();
                o.put("key", m.key);
                o.put("nick", m.nickname);
                o.put("type", m.type);
                o.put("addr", m.address);
                o.put("vendor", m.vendor);
                o.put("added", m.added);
                o.put("quiet", m.quietAlert);
                arr.put(o);
            }
            prefs.edit().putString(KEY, arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }
}
