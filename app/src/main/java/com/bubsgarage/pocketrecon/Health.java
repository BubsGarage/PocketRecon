package com.bubsgarage.pocketrecon;

/**
 * Scan health counters, kept by ScanService and shown on the Scan health page.
 * Answers "why am I not seeing anything?": are Wi-Fi scans fresh or reused, is Bluetooth
 * still hearing broadcasts, has the service been restarted.
 */
final class Health {

    private Health() {}

    static final String HEALTHY = "HEALTHY", THROTTLED = "THROTTLED", STALE = "STALE", STOPPED = "STOPPED";

    // service
    static volatile long serviceStart;          // this scan run started (0 = not running)
    static volatile int serviceStarts;          // runs since the app opened

    // Wi-Fi
    static volatile int wifiRequests, wifiRejected, wifiFresh, wifiCached;
    static volatile long lastWifiRequest, lastRejected, lastFresh, prevFresh;
    static volatile long freshGapSum;
    static volatile int freshGapCount;

    // Bluetooth
    static volatile int bleStarts, bleFails, lastBleError;
    static volatile long bleCallbacks, lastAdv;
    private static final long[] perSecond = new long[60];
    private static final long[] perSecondStamp = new long[60];

    static synchronized void reset() {
        serviceStart = System.currentTimeMillis();
        serviceStarts++;
        wifiRequests = wifiRejected = wifiFresh = wifiCached = 0;
        lastWifiRequest = lastRejected = lastFresh = prevFresh = 0;
        freshGapSum = 0;
        freshGapCount = 0;
        bleStarts = bleFails = lastBleError = 0;
        bleCallbacks = 0;
        lastAdv = 0;
        java.util.Arrays.fill(perSecond, 0);
        java.util.Arrays.fill(perSecondStamp, 0);
    }

    static void stopped() { serviceStart = 0; }

    static synchronized void wifiRequested(boolean accepted) {
        long now = System.currentTimeMillis();
        wifiRequests++;
        lastWifiRequest = now;
        if (!accepted) {
            wifiRejected++;
            lastRejected = now;
        }
    }

    /** A Wi-Fi results broadcast: fresh = Android really scanned, else it handed back old results. */
    static synchronized void wifiResults(boolean fresh) {
        long now = System.currentTimeMillis();
        if (!fresh) {
            wifiCached++;
            return;
        }
        wifiFresh++;
        if (lastFresh > 0) {
            freshGapSum += now - lastFresh;
            freshGapCount++;
        }
        prevFresh = lastFresh;
        lastFresh = now;
    }

    static synchronized void bleHeard() {
        long now = System.currentTimeMillis();
        bleCallbacks++;
        lastAdv = now;
        long sec = now / 1000;
        int i = (int) (sec % 60);
        if (perSecondStamp[i] != sec) {
            perSecondStamp[i] = sec;
            perSecond[i] = 0;
        }
        perSecond[i]++;
    }

    /** Bluetooth broadcasts heard in the last 60 seconds. */
    static synchronized long blePerMinute() {
        long sec = System.currentTimeMillis() / 1000, n = 0;
        for (int i = 0; i < 60; i++) if (sec - perSecondStamp[i] < 60) n += perSecond[i];
        return n;
    }

    static long avgFreshGap() { return freshGapCount == 0 ? 0 : freshGapSum / freshGapCount; }

    /** Overall state for STATUS and the health page. */
    static String status(long wifiInterval) {
        if (serviceStart == 0) return STOPPED;
        long now = System.currentTimeMillis();
        long up = now - serviceStart;
        if (up < 45_000) return HEALTHY;                                  // still warming up
        boolean wifiStale = lastFresh == 0 ? up > 3 * wifiInterval + 30_000 : now - lastFresh > 3 * wifiInterval + 30_000;
        boolean bleStale = lastAdv == 0 ? up > 60_000 : now - lastAdv > 60_000;
        if (wifiStale && bleStale) return STALE;
        if (wifiStale || (lastRejected > 0 && now - lastRejected < 2 * wifiInterval)) return THROTTLED;
        return HEALTHY;
    }

    /** One plain-English line on what to do about it. */
    static String advice(String st) {
        switch (st) {
            case STALE: return "Nothing new is coming in. Check that Location and Bluetooth are on, then stop and start the scanner.";
            case THROTTLED: return "Android is limiting Wi-Fi scans (about 4 every 2 minutes). Bluetooth keeps working. Developer options > Wi-Fi scan throttling can turn the limit off.";
            case STOPPED: return "The scanner is stopped.";
            default: return "Scans are coming in normally.";
        }
    }
}
