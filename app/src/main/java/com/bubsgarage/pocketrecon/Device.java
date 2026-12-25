package com.bubsgarage.pocketrecon;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/** One radio source heard by the scanner (a Wi-Fi access point or a BLE advertiser). */
public class Device {
    public static final int WIFI = 0;
    public static final int BLE = 1;

    public final String key;      // "W:AA:BB:..." or "B:AA:BB:..."
    public final int type;
    public final String address;  // upper-case MAC / BSSID

    public String name = "";      // SSID or BLE advertised name
    public String vendor = "";    // from OUI list or BLE company ID
    public String detail = "";    // band/channel/security or BLE extras
    public boolean randomMac;     // private / randomized address

    public int rssi = -127;
    public int bestRssi = -127;
    public long firstSeen;
    public long lastSeen;
    public int seenCount;

    public String watchMatch;     // watchlist entry that matched, or null

    // raw BLE data the category rules match on
    public int companyId = -1;    // BLE manufacturer (company) ID, -1 if none
    public int companyType = -1;  // first byte of that manufacturer data, -1 if none
    public final HashSet<String> services = new HashSet<>();   // lower-case full UUIDs
    /** Decoded hints from the raw data, e.g. "findmy-airtag-away" (see ScanService.decodeApple). */
    public final HashSet<String> tags = new HashSet<>();

    /** Key of a radio on the other band that looks like the same box (Wi-Fi + Bluetooth), or null. */
    String linkKey;

    /** Drone Remote ID data, when this radio is a drone broadcasting it (else null). */
    RemoteId.Info rid;
    /** What a sensor says about itself (label to text), from Sensors.decode; null if nothing. */
    java.util.LinkedHashMap<String, String> readings;
    long readingsAt;

    // set by Signatures.classify()
    public List<String> sigs = new ArrayList<>();   // matched rule names
    public List<String> cats = new ArrayList<>();   // categories (empty = Unknown)
    String classKey = "";

    // where the phone was when it heard this device (NaN until there's a GPS fix)
    public double lastLat = Double.NaN, lastLon = Double.NaN;
    public float lastAcc = 0;
    /** Distinct places it was heard, at least PLACE_M apart: {lat, lon, timeMillis}. */
    public final List<double[]> places = new ArrayList<>();
    public boolean following;        // seen at several places along your route
    public double followSpanM;       // how far apart those places are
    public long followAlertAt;       // last "following you" alert
    public long takSentAt;           // last marker sent to ATAK
    public long trackerSince;        // first heard as a tracker away from its owner (0 = not one)
    public boolean trackerWithYou;   // ...and it has stayed with you while you moved
    public long trackerAlertAt;      // last "tracker with you" alert

    // recent signal readings, newest last (for the finder's trend arrow)
    public final long[] recentT = new long[12];
    public final int[] recentR = new int[12];
    public int recentN = 0;

    Device(int type, String address, long firstSeen) {
        this.type = type;
        this.address = address;
        this.key = (type == WIFI ? "W:" : "B:") + address;
        this.firstSeen = firstSeen;
        this.lastSeen = firstSeen;
    }

    public String label() {
        if (name != null && !name.isEmpty()) return name;
        return type == WIFI ? "(hidden network)" : "(no name)";
    }

    public void heard(int newRssi) {
        rssi = newRssi;
        if (newRssi > bestRssi) bestRssi = newRssi;
        seenCount++;
        if (recentN == recentT.length) {
            System.arraycopy(recentT, 1, recentT, 0, recentN - 1);
            System.arraycopy(recentR, 1, recentR, 0, recentN - 1);
            recentN--;
        }
        recentT[recentN] = System.currentTimeMillis();
        recentR[recentN] = newRssi;
        recentN++;
    }

    /** Average signal over the readings newer than sinceMs, or Integer.MIN_VALUE if none. */
    public int avgSince(long sinceMs) {
        int sum = 0, n = 0;
        for (int i = 0; i < recentN; i++) if (recentT[i] >= sinceMs) { sum += recentR[i]; n++; }
        return n == 0 ? Integer.MIN_VALUE : sum / n;
    }
}
