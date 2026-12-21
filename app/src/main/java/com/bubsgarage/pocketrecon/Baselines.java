package com.bubsgarage.pocketrecon;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * Baselines: what's normal at a place ("Home", "Work"). While one is learning, every
 * fixed-address device heard is added to it. With a baseline switched on, anything not in
 * it is NEW. Devices with random addresses are left out: they change too often to learn.
 */
final class Baselines {

    static final class Base {
        String name;
        boolean on = true;
        final HashSet<String> keys = new HashSet<>();
        long learnedAt;
    }

    private static final String KEY = "baselines";
    private static final LinkedHashMap<String, Base> bases = new LinkedHashMap<>();
    private static SharedPreferences prefs;
    private static volatile String learning = null;     // name of the baseline being learned
    private static long lastSave = 0;

    private Baselines() {}

    static synchronized void load(Context c) {
        if (prefs != null) return;
        prefs = c.getApplicationContext().getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE);
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Base b = new Base();
                b.name = o.getString("name");
                b.on = o.optBoolean("on", true);
                b.learnedAt = o.optLong("at", 0);
                JSONArray k = o.optJSONArray("keys");
                if (k != null) for (int j = 0; j < k.length(); j++) b.keys.add(k.getString(j));
                bases.put(b.name, b);
            }
        } catch (Exception ignored) {
        }
    }

    static synchronized List<Base> all() { return new ArrayList<>(bases.values()); }

    static String learning() { return learning; }

    static synchronized boolean anyOn() {
        for (Base b : bases.values()) if (b.on && !b.keys.isEmpty()) return true;
        return false;
    }

    static synchronized int onCount() {
        int n = 0;
        for (Base b : bases.values()) if (b.on) n++;
        return n;
    }

    /** Known to any switched-on baseline (or the one being learned). */
    static synchronized boolean isKnown(String key) {
        for (Base b : bases.values()) if ((b.on || b.name.equals(learning)) && b.keys.contains(key)) return true;
        return false;
    }

    /** NEW = a baseline is on, this has a fixed address, and no baseline knows it. */
    static boolean isNew(Device d) {
        return !d.randomMac && anyOn() && !isKnown(d.key);
    }

    /** Start learning into a baseline (made if needed), seeded with devices already heard. */
    static synchronized void startLearning(String name, List<Device> heardNow) {
        Base b = bases.get(name);
        if (b == null) {
            b = new Base();
            b.name = name;
            bases.put(name, b);
        }
        b.on = true;
        learning = name;
        for (Device d : heardNow) if (!d.randomMac) b.keys.add(d.key);
        b.learnedAt = System.currentTimeMillis();
        save();
    }

    static synchronized void stopLearning() {
        learning = null;
        save();
    }

    /** Called by the scanner for every device heard. */
    static void heard(Device d) {
        String l = learning;
        if (l == null || d.randomMac) return;
        synchronized (Baselines.class) {
            Base b = bases.get(l);
            if (b != null && b.keys.add(d.key)) {
                long now = System.currentTimeMillis();
                if (now - lastSave > 15_000) {      // don't write settings on every packet
                    lastSave = now;
                    save();
                }
            }
        }
    }

    static synchronized void toggle(String name) {
        Base b = bases.get(name);
        if (b != null) {
            b.on = !b.on;
            save();
        }
    }

    static synchronized void delete(String name) {
        bases.remove(name);
        if (name.equals(learning)) learning = null;
        save();
    }

    private static void save() {
        if (prefs == null) return;
        try {
            JSONArray arr = new JSONArray();
            for (Base b : bases.values()) {
                JSONObject o = new JSONObject();
                o.put("name", b.name);
                o.put("on", b.on);
                o.put("at", b.learnedAt);
                JSONArray k = new JSONArray();
                for (String s : b.keys) k.put(s);
                o.put("keys", k);
                arr.put(o);
            }
            prefs.edit().putString(KEY, arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }
}
