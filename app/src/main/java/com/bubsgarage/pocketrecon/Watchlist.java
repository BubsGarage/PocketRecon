package com.bubsgarage.pocketrecon;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

/**
 * Watchlist entries and muted devices, kept in settings (never in the code).
 *
 * An entry that looks like a MAC (hex with optional : or -, 6+ digits) matches
 * addresses that start with it, so "AA:BB:CC" watches a whole vendor prefix.
 * "cat:Drones" matches every device in that category.
 * Anything else matches as text inside the name/SSID or vendor.
 *
 * Mute rules use the same patterns. A device matching one never alerts: a mute beats a
 * watch entry and the built-in alerts (trackers, following, drones).
 */
public final class Watchlist {
    private static final String PREFS = "pocketrecon";
    private static final String KEY_WATCH = "watch";
    private static final String KEY_MUTED = "muted";
    private static final String KEY_MUTE_RULES = "muteRules";

    private static final class Entry {
        final String raw, lower, hex;
        final boolean isMac, isCat;
        Entry(String raw) {
            this.raw = raw;
            this.lower = raw.toLowerCase(Locale.US);
            this.hex = hexOnly(raw);
            this.isCat = lower.startsWith("cat:");
            this.isMac = !isCat && hex.length() >= 6 && raw.replaceAll("[0-9A-Fa-f:\\-]", "").isEmpty();
        }
    }

    private static final ArrayList<Entry> entries = new ArrayList<>();
    private static final HashSet<String> muted = new HashSet<>();
    private static final ArrayList<Entry> muteRules = new ArrayList<>();
    private static SharedPreferences prefs;

    private Watchlist() {}

    public static synchronized void load(Context c) {
        if (prefs != null) return;
        prefs = c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        boolean changed = false;
        for (String s : prefs.getString(KEY_WATCH, "").split("\n")) {
            String t = s.trim();
            if (t.isEmpty()) continue;
            if (t.toLowerCase(Locale.US).startsWith("cat:")) {          // old category names -> new
                String n = "cat:" + Signatures.migrate(t.substring(4).trim());
                if (!n.equals(t)) { t = n; changed = true; }
            }
            entries.add(new Entry(t));
        }
        muted.addAll(prefs.getStringSet(KEY_MUTED, new HashSet<>()));
        for (String s : prefs.getString(KEY_MUTE_RULES, "").split("\n")) {
            String t = s.trim();
            if (!t.isEmpty()) muteRules.add(new Entry(t));
        }
        if (changed) save();
    }

    public static synchronized List<String> entries() {
        ArrayList<String> out = new ArrayList<>();
        for (Entry e : entries) out.add(e.raw);
        return out;
    }

    public static synchronized void add(String raw) {
        raw = raw.trim();
        if (raw.isEmpty()) return;
        for (Entry e : entries) if (e.raw.equalsIgnoreCase(raw)) return;
        entries.add(new Entry(raw));
        save();
    }

    public static synchronized void remove(String raw) {
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).raw.equals(raw)) { entries.remove(i); break; }
        }
        save();
    }

    public static synchronized boolean isMuted(String key) { return muted.contains(key); }

    public static synchronized void setMuted(String key, boolean on) {
        if (on) muted.add(key); else muted.remove(key);
        save();
    }

    public static synchronized int mutedCount() { return muted.size(); }

    public static synchronized void clearMuted() { muted.clear(); save(); }

    // ---------------------------------------------------------------- mute rules

    public static synchronized List<String> muteRules() {
        ArrayList<String> out = new ArrayList<>();
        for (Entry e : muteRules) out.add(e.raw);
        return out;
    }

    public static synchronized void addMuteRule(String raw) {
        raw = raw.trim();
        if (raw.isEmpty()) return;
        for (Entry e : muteRules) if (e.raw.equalsIgnoreCase(raw)) return;
        muteRules.add(new Entry(raw));
        save();
    }

    public static synchronized void removeMuteRule(String raw) {
        for (int i = 0; i < muteRules.size(); i++) {
            if (muteRules.get(i).raw.equals(raw)) { muteRules.remove(i); break; }
        }
        save();
    }

    /** The mute rule this device matches, or null. */
    public static synchronized String muteRuleMatch(Device d) {
        return muteRules.isEmpty() ? null : matchIn(muteRules, d);
    }

    /** Muted by hand or by a rule: no alerts of any kind. */
    public static synchronized boolean isSilenced(Device d) {
        return muted.contains(d.key) || (!muteRules.isEmpty() && matchIn(muteRules, d) != null);
    }

    /** Returns the matching entry text, or null. */
    public static synchronized String match(Device d) {
        if (entries.isEmpty()) return null;
        return matchIn(entries, d);
    }

    private static String matchIn(List<Entry> list, Device d) {
        String name = d.name == null ? "" : d.name.toLowerCase(Locale.US);
        String vendor = d.vendor == null ? "" : d.vendor.toLowerCase(Locale.US);
        String addr = hexOnly(d.address);
        for (Entry e : list) {
            if (e.isCat) {
                String want = e.lower.substring(4).trim();
                for (String c : d.cats) if (c.toLowerCase(Locale.US).equals(want)) return e.raw;
                if ((want.equals("unknown") || want.equals("unmatched")) && d.cats.isEmpty()) return e.raw;
                continue;
            }
            if (e.isMac) {
                if (addr.startsWith(e.hex)) return e.raw;
                continue;
            }
            if (!name.isEmpty() && name.contains(e.lower)) return e.raw;
            if (!vendor.isEmpty() && vendor.contains(e.lower)) return e.raw;
        }
        return null;
    }

    private static void save() {
        if (prefs == null) return;
        StringBuilder sb = new StringBuilder();
        for (Entry e : entries) { if (sb.length() > 0) sb.append('\n'); sb.append(e.raw); }
        StringBuilder mr = new StringBuilder();
        for (Entry e : muteRules) { if (mr.length() > 0) mr.append('\n'); mr.append(e.raw); }
        prefs.edit()
                .putString(KEY_WATCH, sb.toString())
                .putString(KEY_MUTE_RULES, mr.toString())
                .putStringSet(KEY_MUTED, new HashSet<>(muted))
                .apply();
    }

    private static String hexOnly(String s) {
        return s == null ? "" : s.toLowerCase(Locale.US).replace(":", "").replace("-", "");
    }
}
