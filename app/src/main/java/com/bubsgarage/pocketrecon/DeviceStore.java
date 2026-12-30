package com.bubsgarage.pocketrecon;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Everything heard this session. The scan service writes to it and the screen reads it.
 * All writes happen on the main thread (scan callbacks arrive there).
 */
public final class DeviceStore {
    private static final DeviceStore INSTANCE = new DeviceStore();
    public static DeviceStore get() { return INSTANCE; }

    public interface Listener { void onStoreChanged(); }

    private final LinkedHashMap<String, Device> devices = new LinkedHashMap<>();
    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();

    public volatile boolean scanning;
    public volatile String wifiNote = "";
    public volatile String bleNote = "";
    public volatile long lastWifiResults;
    public volatile String lastAlert;
    public volatile long lastAlertTime;
    /** What kind of alert it was (watch, follow, tracker, drone, quiet) and which device, for the home banner. */
    public volatile String lastAlertKind = "watch";
    public volatile String lastAlertKey;

    // the phone's own position (NaN until a GPS fix)
    public volatile double phoneLat = Double.NaN, phoneLon = Double.NaN;
    public volatile float phoneAcc = 0;
    public volatile long phoneFixTime = 0;
    public volatile String gpsNote = "";

    // the current session
    public volatile String sessionName = "";
    public volatile long sessionStart = System.currentTimeMillis();

    public boolean hasFix() {
        return !Double.isNaN(phoneLat) && System.currentTimeMillis() - phoneFixTime < 2 * 60_000;
    }

    private DeviceStore() {}

    public synchronized Device upsert(int type, String address, long seenAt) {
        String key = (type == Device.WIFI ? "W:" : "B:") + address;
        Device d = devices.get(key);
        if (d == null) {
            d = new Device(type, address, seenAt);
            devices.put(key, d);
        }
        return d;
    }

    public synchronized List<Device> snapshot() {
        return new ArrayList<>(devices.values());
    }

    /**
     * Forgets devices not heard for forgetMs (0 = never). Devices heard in more than one place,
     * and watchlist hits, are kept for keepMs instead, so the following check (which looks back
     * an hour) still works. Returns how many were removed.
     */
    public synchronized int prune(long forgetMs, long keepMs) {
        if (forgetMs <= 0) return 0;
        long now = System.currentTimeMillis();
        int removed = 0;
        java.util.Iterator<Device> it = devices.values().iterator();
        while (it.hasNext()) {
            Device d = it.next();
            long age = now - d.lastSeen;
            if (age <= forgetMs) continue;
            boolean special = d.places.size() >= 2 || d.following || d.trackerWithYou || d.watchMatch != null;
            if (special && age <= Math.max(forgetMs, keepMs)) continue;
            it.remove();
            removed++;
        }
        return removed;
    }

    // ---------------------------------------------------------------- saving across restarts

    private static final String FILE = "devices.json";
    private boolean loaded = false;
    private long lastSave = 0;

    /** Loads the saved list once per app start. Safe to call from anywhere. */
    public void load(android.content.Context c) {
        synchronized (this) {
            if (loaded) return;
            loaded = true;
        }
        java.io.File f = new java.io.File(c.getFilesDir(), FILE);
        if (!f.isFile()) return;
        try {
            byte[] b = java.nio.file.Files.readAllBytes(f.toPath());
            org.json.JSONObject root = new org.json.JSONObject(new String(b, java.nio.charset.StandardCharsets.UTF_8));
            if (sessionName.isEmpty()) sessionName = root.optString("session", "");
            sessionStart = root.optLong("sessionStart", sessionStart);
            org.json.JSONArray arr = root.getJSONArray("devices");
            synchronized (this) {
                for (int i = 0; i < arr.length(); i++) {
                    org.json.JSONObject o = arr.getJSONObject(i);
                    Device d = new Device(o.getInt("type"), o.getString("address"), o.getLong("first"));
                    if (devices.containsKey(d.key)) continue;
                    d.name = o.optString("name", "");
                    d.vendor = o.optString("vendor", "");
                    d.detail = o.optString("detail", "");
                    d.randomMac = o.optBoolean("random", false);
                    d.rssi = o.optInt("rssi", -127);
                    d.bestRssi = o.optInt("best", -127);
                    d.lastSeen = o.optLong("last", d.firstSeen);
                    d.seenCount = o.optInt("count", 1);
                    d.companyId = o.optInt("cid", -1);
                    d.companyType = o.optInt("ctype", -1);
                    org.json.JSONArray sv = o.optJSONArray("svc");
                    if (sv != null) for (int j = 0; j < sv.length(); j++) d.services.add(sv.getString(j));
                    org.json.JSONArray tg = o.optJSONArray("tags");
                    if (tg != null) for (int j = 0; j < tg.length(); j++) d.tags.add(tg.getString(j));
                    org.json.JSONArray pl = o.optJSONArray("places");
                    if (pl != null) for (int j = 0; j < pl.length(); j++) {
                        org.json.JSONArray p = pl.getJSONArray(j);
                        d.places.add(new double[]{p.getDouble(0), p.getDouble(1), p.getDouble(2)});
                    }
                    if (o.has("lat")) {
                        d.lastLat = o.getDouble("lat");
                        d.lastLon = o.getDouble("lon");
                    }
                    d.following = o.optBoolean("following", false);
                    d.followSpanM = o.optDouble("span", 0);
                    d.trackerSince = o.optLong("trackerSince", 0);
                    d.trackerWithYou = o.optBoolean("trackerWithYou", false);
                    devices.put(d.key, d);
                }
            }
        } catch (Exception ignored) {
            // a damaged save file: start fresh
        }
        for (Device d : snapshot()) {
            Signatures.classify(d);
            d.watchMatch = Watchlist.match(d);
        }
    }

    /** Saves the list (at most every 2 minutes unless forced). Runs the file write off the main thread. */
    public void save(android.content.Context c, boolean force) {
        long now = System.currentTimeMillis();
        if (!force && now - lastSave < 2 * 60_000) return;
        lastSave = now;
        final String json;
        try {
            org.json.JSONObject root = new org.json.JSONObject();
            root.put("session", sessionName);
            root.put("sessionStart", sessionStart);
            org.json.JSONArray arr = new org.json.JSONArray();
            for (Device d : snapshot()) {
                org.json.JSONObject o = new org.json.JSONObject();
                o.put("type", d.type);
                o.put("address", d.address);
                o.put("first", d.firstSeen);
                o.put("last", d.lastSeen);
                if (!d.name.isEmpty()) o.put("name", d.name);
                if (!d.vendor.isEmpty()) o.put("vendor", d.vendor);
                if (!d.detail.isEmpty()) o.put("detail", d.detail);
                if (d.randomMac) o.put("random", true);
                o.put("rssi", d.rssi);
                o.put("best", d.bestRssi);
                o.put("count", d.seenCount);
                if (d.companyId >= 0) { o.put("cid", d.companyId); o.put("ctype", d.companyType); }
                if (!d.services.isEmpty()) o.put("svc", new org.json.JSONArray(d.services));
                if (!d.tags.isEmpty()) o.put("tags", new org.json.JSONArray(d.tags));
                if (!d.places.isEmpty()) {
                    org.json.JSONArray pl = new org.json.JSONArray();
                    for (double[] p : d.places) pl.put(new org.json.JSONArray().put(p[0]).put(p[1]).put(p[2]));
                    o.put("places", pl);
                }
                if (!Double.isNaN(d.lastLat)) { o.put("lat", d.lastLat); o.put("lon", d.lastLon); }
                if (d.following) { o.put("following", true); o.put("span", d.followSpanM); }
                if (d.trackerSince > 0) o.put("trackerSince", d.trackerSince);
                if (d.trackerWithYou) o.put("trackerWithYou", true);
                arr.put(o);
            }
            root.put("devices", arr);
            json = root.toString();
        } catch (Exception e) {
            return;
        }
        final java.io.File dir = c.getFilesDir();
        new Thread(() -> {
            try {
                java.io.File tmp = new java.io.File(dir, FILE + ".tmp");
                java.nio.file.Files.write(tmp.toPath(), json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                //noinspection ResultOfMethodCallIgnored
                tmp.renameTo(new java.io.File(dir, FILE));    // whole file or nothing
            } catch (Exception ignored) {
            }
        }, "save-devices").start();
    }

    public synchronized int count(int type) {
        int n = 0;
        for (Device d : devices.values()) if (d.type == type) n++;
        return n;
    }

    public synchronized void clear() {
        devices.clear();
        lastAlert = null;
        sessionStart = System.currentTimeMillis();
    }

    public void addListener(Listener l) { if (!listeners.contains(l)) listeners.add(l); }
    public void removeListener(Listener l) { listeners.remove(l); }

    public void notifyChanged() {
        for (Listener l : listeners) l.onStoreChanged();
    }
}
