package com.bubsgarage.pocketrecon;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanRecord;
import android.bluetooth.le.ScanSettings;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.graphics.drawable.Icon;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.ParcelUuid;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.SparseArray;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

/**
 * Receive-only scanner. Runs as a foreground service so it keeps going with the
 * screen off. Nothing is ever transmitted except Android's own Wi-Fi scan probes.
 */
public class ScanService extends Service {
    public static final String ACTION_STOP = "com.bubsgarage.pocketrecon.STOP";

    private static final String CH_SCAN = "scan";
    private static final String CH_ALERT = "alerts";
    private static final int NOTIF_ID = 1;

    // scan presets: Normal, Drive, Battery saver
    static final String KEY_PRESET = "preset";
    static final String KEY_ATAK = "atak";
    static final String KEY_FOLLOW_ALERTS = "followAlerts";
    static final String KEY_TRACKER_ALERTS = "trackerAlerts";
    static final String KEY_ATAK_CATS = "atakCats";      // categories sent to ATAK automatically
    private static final long AUTO_TAK_EVERY = 60_000;   // at most one marker update a minute per device
    static final long TRACKER_MIN_MS = 10 * 60_000L;     // with you at least this long...
    static final double TRACKER_MIN_M = 500;              // ...while you moved at least this far
    private static final long TRACKER_ALERT_EVERY = 30 * 60_000L;
    static final String KEY_FORGET = "forget";
    // drones (Remote ID)
    static final String KEY_DRONE_RANGE = "droneRange";
    static final String[] DRONE_RANGE_NAMES = {"OFF", "100 M", "250 M", "500 M", "1 KM"};
    static final double[] DRONE_RANGE_M = {0, 100, 250, 500, 1000};
    static final int DRONE_RANGE_DEFAULT = 2;
    static final String KEY_ATAK_DRONES = "atakDrones";
    private static final long DRONE_ALERT_EVERY = 10 * 60_000L;
    private static final long DRONE_TAK_EVERY = 5_000;
    // my devices that go quiet
    private static final long QUIET_ARM = 2 * 60_000L;     // heard this long before it can alert
    private static final long QUIET_BLE = 3 * 60_000L;     // then not heard for this long
    static final String[] FORGET_NAMES = {"10 MIN", "30 MIN", "1 HOUR", "NEVER"};
    static final long[] FORGET_MS = {10 * 60_000L, 30 * 60_000L, 60 * 60_000L, 0};

    /** Drops devices that haven't been heard for the chosen time (default 10 minutes). */
    static int pruneOld(Context c) {
        int i = c.getSharedPreferences(MainActivity.PREFS, MODE_PRIVATE).getInt(KEY_FORGET, 0);
        if (i < 0 || i >= FORGET_MS.length) i = 0;
        return DeviceStore.get().prune(FORGET_MS[i], FOLLOW_WINDOW);
    }
    static final String[] PRESETS = {"NORMAL", "DRIVE", "BATTERY"};
    private static final long[] PRESET_WIFI = {30_000, 30_000, 120_000};
    private static final int[] PRESET_BLE = {ScanSettings.SCAN_MODE_LOW_LATENCY, ScanSettings.SCAN_MODE_LOW_LATENCY,
            ScanSettings.SCAN_MODE_LOW_POWER};
    private static final long[] PRESET_GPS = {10_000, 5_000, 60_000};

    // following check
    static final double PLACE_M = 300;          // a new "place" is at least this far from the last one
    static final long FOLLOW_WINDOW = 60 * 60_000L;
    static final int FOLLOW_PLACES = 3;
    static final double FOLLOW_SPAN_M = 1000;
    private static final long FOLLOW_ALERT_EVERY = 60 * 60_000L;

    /** The Wi-Fi scan interval in use, for the health page. */
    static volatile long wifiIntervalNow = 30_000;
    private long WIFI_INTERVAL = 30_000;      // Android throttles to ~4 scans / 2 min
    private static final long BLE_CHECK = 60_000;
    private static final long BLE_RESTART = 10 * 60_000;   // Android degrades scans left running 30+ min
    private static final long ALERT_COOLDOWN = 10 * 60_000;

    private final Handler h = new Handler(Looper.getMainLooper());
    private final DeviceStore store = DeviceStore.get();
    private final HashMap<String, Long> lastAlerted = new HashMap<>();
    /** My devices with "alert if it goes quiet": key to {heard since, last heard, alerted 0/1}. */
    private final HashMap<String, long[]> quiet = new HashMap<>();

    private WifiManager wifi;
    private BluetoothLeScanner scanner;
    private boolean running, bleRunning, receiverOn;
    private long bleStartedAt;
    private int nextAlertId = 100;
    private SharedPreferences prefs;
    private int bleMode = ScanSettings.SCAN_MODE_LOW_LATENCY;
    private long gpsInterval = 10_000;
    private LocationManager lm;
    private boolean gpsOn;

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        wifi = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        OuiLookup.init(this);
        Watchlist.load(this);
        Signatures.load(this);
        MyDevices.load(this);
        Baselines.load(this);
        prefs = getSharedPreferences(MainActivity.PREFS, MODE_PRIVATE);
        store.load(this);
        makeChannels();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        String cmd = CommanderLink.command(intent);
        if ("preset".equals(cmd)) {
            prefs.edit().putInt(KEY_PRESET, (preset(this) + 1) % PRESETS.length).apply();
            if (running) applyPreset();
        }
        CommanderHost.note = "on".equals(cmd) && !running ? CommanderHost.cantScan(this) : null;
        if (cmd != null && !running && (!cmd.equals("on") || CommanderHost.note != null)) {
            quit();
            return START_NOT_STICKY;
        }
        try {
            Notification n = buildOngoing();
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
            } else {
                startForeground(NOTIF_ID, n);
            }
        } catch (Exception e) {
            store.wifiNote = "Could not start scanning: " + e.getMessage();
            store.notifyChanged();
            CommanderHost.note = "Android blocked it. Open PocketRecon";
            quit();
            return START_NOT_STICKY;
        }
        if ("off".equals(cmd)) {                 // after startForeground: Android wants to see it before it goes
            stopSelf();
            return START_NOT_STICKY;
        }

        if (!running) {
            loadPreset();
            running = true;
            CommanderHost.since = System.currentTimeMillis();
            quiet.clear();
            Health.reset();
            store.scanning = true;
            startGps();
            if (prefs.getBoolean(KEY_ATAK, false)) LocalTak.start();
            IntentFilter wf = new IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION);
            if (Build.VERSION.SDK_INT >= 33) {
                // System broadcasts still arrive with NOT_EXPORTED; required flag on Android 14.
                registerReceiver(wifiReceiver, wf, Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(wifiReceiver, wf);
            }
            receiverOn = true;
            h.post(wifiTick);
            startBle();
            h.postDelayed(bleCheck, BLE_CHECK);
            store.notifyChanged();
        }
        CommanderLink.push(this);
        CommanderLink.watch(this);
        return START_STICKY;
    }

    static int preset(Context c) {
        int p = c.getSharedPreferences(MainActivity.PREFS, MODE_PRIVATE).getInt(KEY_PRESET, 0);
        return p >= 0 && p < PRESETS.length ? p : 0;
    }

    private void loadPreset() {
        int p = preset(this);
        WIFI_INTERVAL = PRESET_WIFI[p];
        wifiIntervalNow = WIFI_INTERVAL;
        bleMode = PRESET_BLE[p];
        gpsInterval = PRESET_GPS[p];
    }

    /** A new preset while scanning (from PocketCommander's widget). */
    private void applyPreset() {
        loadPreset();
        h.removeCallbacks(wifiTick);
        h.postDelayed(wifiTick, WIFI_INTERVAL);
        stopBle();
        startBle();
        stopGps();
        startGps();
    }

    /**
     * Stop when there's nothing to run. Android insists that a service started this way shows itself first, even
     * just to say no, and "short service" is the type that needs no permission.
     */
    private void quit() {
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIF_ID, buildOngoing(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE);
            } else if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIF_ID, buildOngoing(), 0);
            } else {
                startForeground(NOTIF_ID, buildOngoing());
            }
        } catch (Exception e) {
            android.util.Log.w("PocketRecon", "quit", e);
        }
        stopSelf();
        CommanderLink.push(this);
    }

    @Override
    public void onDestroy() {
        running = false;
        h.removeCallbacksAndMessages(null);
        stopBle();
        stopGps();
        LocalTak.stop();
        if (receiverOn) {
            try { unregisterReceiver(wifiReceiver); } catch (Exception ignored) {}
            receiverOn = false;
        }
        store.scanning = false;
        store.save(this, true);
        store.notifyChanged();
        Health.stopped();
        stopForeground(STOP_FOREGROUND_REMOVE);
        CommanderLink.push(this);
        super.onDestroy();
    }

    // ---------------------------------------------------------------- Wi-Fi

    private final Runnable wifiTick = new Runnable() {
        @Override public void run() {
            if (!running) return;
            try {
                if (!wifi.isWifiEnabled() && !wifi.isScanAlwaysAvailable()) {
                    store.wifiNote = "Wi-Fi is off (turn on Wi-Fi or Wi-Fi scanning)";
                } else {
                    boolean ok = wifi.startScan();
                    Health.wifiRequested(ok);
                    store.wifiNote = ok ? "" : "Wi-Fi: Android throttled this scan, waiting";
                }
            } catch (SecurityException e) {
                store.wifiNote = "Wi-Fi needs the Location permission";
            }
            store.notifyChanged();
            h.postDelayed(this, WIFI_INTERVAL);
        }
    };

    private final BroadcastReceiver wifiReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            Health.wifiResults(i.getBooleanExtra(WifiManager.EXTRA_RESULTS_UPDATED, true));
            handleWifi();
        }
    };

    private void handleWifi() {
        List<android.net.wifi.ScanResult> results;
        try {
            results = wifi.getScanResults();
        } catch (SecurityException e) {
            store.wifiNote = "Wi-Fi needs the Location permission";
            store.notifyChanged();
            return;
        }
        if (results == null) return;

        long nowWall = System.currentTimeMillis();
        long nowBoot = SystemClock.elapsedRealtime();
        for (android.net.wifi.ScanResult r : results) {
            if (r.BSSID == null) continue;
            long seen = nowWall - (nowBoot - r.timestamp / 1000);   // r.timestamp is µs since boot
            if (seen > nowWall) seen = nowWall;

            Device d = store.upsert(Device.WIFI, r.BSSID.toUpperCase(Locale.US), seen);
            if (d.seenCount > 0 && seen <= d.lastSeen) continue;    // cached result already counted
            d.lastSeen = seen;
            d.heard(r.level);

            String ssid = r.SSID == null ? "" : r.SSID.trim();
            if (ssid.length() > 1 && ssid.startsWith("\"") && ssid.endsWith("\"")) {
                ssid = ssid.substring(1, ssid.length() - 1);
            }
            if ("<unknown ssid>".equals(ssid)) ssid = "";
            d.name = ssid;
            if (Build.VERSION.SDK_INT >= 30) wifiRemoteId(d, r);
            d.detail = band(r.frequency) + " ch" + channel(r.frequency) + " " + security(r.capabilities);

            d.randomMac = OuiLookup.isLocallyAdministered(d.address);
            if (d.vendor.isEmpty()) {
                if (d.randomMac) d.vendor = "Private/random MAC";
                else {
                    String v = OuiLookup.lookup(d.address);
                    if (v != null) d.vendor = v;
                }
            }
            // Cradlepoint vehicle routers: the maker's address plus the S700 network name is a strong pair.
            if (ssid.startsWith("S700-") && d.vendor.toLowerCase(Locale.US).contains("cradlepoint")) d.tags.add("cp-s700");
            checkWatch(d);
        }
        store.lastWifiResults = nowWall;
        store.notifyChanged();
    }

    /** Drones can send Remote ID in a Wi-Fi beacon's vendor element (Android 11+ shows those). */
    @android.annotation.TargetApi(30)
    private static void wifiRemoteId(Device d, android.net.wifi.ScanResult r) {
        try {
            for (android.net.wifi.ScanResult.InformationElement ie : r.getInformationElements()) {
                if (ie.getId() != 221) continue;
                java.nio.ByteBuffer bb = ie.getBytes();
                byte[] b = new byte[bb.remaining()];
                bb.duplicate().get(b);
                if (RemoteId.fromWifiVendorIe(d, b)) return;
            }
        } catch (Exception ignored) {
        }
    }

    private static String band(int f) {
        if (f < 3000) return "2.4G";
        if (f < 5925) return "5G";
        return "6G";
    }

    private static int channel(int f) {
        if (f == 2484) return 14;
        if (f < 3000) return (f - 2407) / 5;
        if (f < 5925) return (f - 5000) / 5;
        return (f - 5950) / 5;
    }

    private static String security(String caps) {
        if (caps == null) return "?";
        String c = caps.toUpperCase(Locale.US);
        if (c.contains("SAE") || c.contains("WPA3")) return "WPA3";
        if (c.contains("RSN") || c.contains("WPA2")) return "WPA2";
        if (c.contains("WPA")) return "WPA";
        if (c.contains("WEP")) return "WEP";
        if (c.contains("OWE")) return "OWE";
        return "OPEN";
    }

    // ---------------------------------------------------------------- BLE

    private BluetoothAdapter adapter() {
        BluetoothManager bm = (BluetoothManager) getSystemService(Context.BLUETOOTH_SERVICE);
        return bm == null ? null : bm.getAdapter();
    }

    private void startBle() {
        BluetoothAdapter a = adapter();
        if (a == null) { store.bleNote = "No Bluetooth on this device"; return; }
        if (!a.isEnabled()) { store.bleNote = "Bluetooth is off"; return; }
        scanner = a.getBluetoothLeScanner();
        if (scanner == null) { store.bleNote = "BLE scanner unavailable"; return; }

        ScanSettings.Builder sb = new ScanSettings.Builder().setScanMode(bleMode);
        try {
            // Hear Bluetooth 5 long-range and extended broadcasts too (some drones send Remote ID that way).
            if (a.isLeExtendedAdvertisingSupported()) {
                sb.setLegacy(false);
                sb.setPhy(ScanSettings.PHY_LE_ALL_SUPPORTED);
            }
        } catch (Exception ignored) {
        }
        ScanSettings settings = sb.build();
        // An (empty) filter list helps some phones keep scanning with the screen off.
        List<ScanFilter> filters = new ArrayList<>();
        filters.add(new ScanFilter.Builder().build());
        try {
            scanner.startScan(filters, settings, bleCallback);
            bleRunning = true;
            Health.bleStarts++;
            bleStartedAt = SystemClock.elapsedRealtime();
            store.bleNote = "";
        } catch (SecurityException e) {
            store.bleNote = "BLE needs the Nearby devices permission";
        } catch (Exception e) {
            store.bleNote = "BLE start failed: " + e.getMessage();
        }
    }

    /**
     * Apple Find My ("offline finding") broadcasts: type 0x12, then a length, then a status byte.
     * Bits 4-5 of the status say what's broadcasting (0 Apple device, 1 AirTag, 2 Find My
     * accessory, 3 AirPods). The long 25-byte form is only sent once a device has been away from
     * its owner for a while; near its owner it sends a 2-byte form. Gives tags like
     * "findmy-airtag-away". Best guess: field-check against your own AirTag.
     */
    static void decodeApple(Device d, byte[] data) {
        if (data == null || data.length < 3 || (data[0] & 0xFF) != 0x12) return;
        int len = data[1] & 0xFF;
        int status = data[2] & 0xFF;
        String kind;
        switch ((status >> 4) & 0x03) {
            case 1: kind = "airtag"; break;
            case 2: kind = "accessory"; break;
            case 3: kind = "airpods"; break;
            default: kind = "apple"; break;
        }
        String where = len >= 0x19 ? "away" : "near";
        d.tags.removeIf(t -> t.startsWith("findmy-"));
        d.tags.add("findmy-" + kind + "-" + where);
        d.tags.add("findmy-" + kind);
        d.tags.add("findmy-" + where);
    }

    private void stopBle() {
        if (scanner != null && bleRunning) {
            try { scanner.stopScan(bleCallback); } catch (Exception ignored) {}
        }
        bleRunning = false;
    }

    private final Runnable bleCheck = new Runnable() {
        @Override public void run() {
            if (!running) return;
            BluetoothAdapter a = adapter();
            if (a == null || !a.isEnabled()) {
                bleRunning = false;
                store.bleNote = "Bluetooth is off";
            } else if (!bleRunning) {
                startBle();
            } else if (SystemClock.elapsedRealtime() - bleStartedAt > BLE_RESTART) {
                stopBle();
                startBle();
            }
            quietTick();
            linkPass();
            pruneOld(ScanService.this);
            store.save(ScanService.this, false);
            store.notifyChanged();
            h.postDelayed(this, BLE_CHECK);
        }
    };

    private final ScanCallback bleCallback = new ScanCallback() {
        @Override public void onScanResult(int callbackType, android.bluetooth.le.ScanResult r) {
            handleBle(r);
            store.notifyChanged();
        }
        @Override public void onBatchScanResults(List<android.bluetooth.le.ScanResult> results) {
            for (android.bluetooth.le.ScanResult r : results) handleBle(r);
            store.notifyChanged();
        }
        @Override public void onScanFailed(int errorCode) {
            bleRunning = false;
            Health.bleFails++;
            Health.lastBleError = errorCode;
            store.bleNote = "BLE scan failed (code " + errorCode + "), retrying";
            store.notifyChanged();
        }
    };

    private void handleBle(android.bluetooth.le.ScanResult r) {
        Health.bleHeard();
        BluetoothDevice dev = r.getDevice();
        if (dev == null || dev.getAddress() == null) return;
        long now = System.currentTimeMillis();
        Device d = store.upsert(Device.BLE, dev.getAddress().toUpperCase(Locale.US), now);
        d.lastSeen = now;
        d.heard(r.getRssi());

        StringBuilder det = new StringBuilder();
        String company = null;
        ScanRecord rec = r.getScanRecord();
        if (rec != null) {
            String n = rec.getDeviceName();
            if (n != null && !n.trim().isEmpty()) d.name = n.trim();

            SparseArray<byte[]> mfr = rec.getManufacturerSpecificData();
            if (mfr != null && mfr.size() > 0) {
                int id = mfr.keyAt(0);
                byte[] data = mfr.valueAt(0);
                d.companyId = id;
                d.companyType = data != null && data.length > 0 ? (data[0] & 0xFF) : -1;
                if (id == 0x004C) decodeApple(d, data);
                company = BleCompanies.name(id);
                det.append(String.format(Locale.US, "mfr 0x%04X", id));
            }
            List<ParcelUuid> uuids = rec.getServiceUuids();
            if (uuids != null) for (ParcelUuid u : uuids) d.services.add(u.toString().toLowerCase(Locale.US));
            java.util.Map<ParcelUuid, byte[]> sd = rec.getServiceData();
            if (sd != null) for (ParcelUuid u : sd.keySet()) d.services.add(u.toString().toLowerCase(Locale.US));
            Sensors.decode(d, sd, mfr);
            if (uuids != null && !uuids.isEmpty()) {
                if (det.length() > 0) det.append(" · ");
                det.append(uuids.size()).append(uuids.size() == 1 ? " service" : " services");
            }
            int tx = rec.getTxPowerLevel();
            if (tx != Integer.MIN_VALUE) {
                if (det.length() > 0) det.append(" · ");
                det.append("tx ").append(tx);
            }
        }
        if (!r.isConnectable()) {
            if (det.length() > 0) det.append(" · ");
            det.append("beacon");
        }
        d.detail = det.toString();

        if (company != null) {
            d.vendor = company;
        } else if (d.vendor.isEmpty()) {
            // Android doesn't tell apps whether a BLE address is public or random (on this SDK),
            // so: a registered vendor prefix means public; no match means it's almost surely random.
            String v = OuiLookup.lookup(d.address);
            if (v != null) {
                d.vendor = v;
                d.randomMac = false;
            } else if (OuiLookup.state().endsWith("vendors")) {
                d.randomMac = true;
                d.vendor = "Random address";
            }
        }
        checkWatch(d);
    }

    // ---------------------------------------------------------------- Alerts

    private void checkWatch(Device d) {
        Signatures.classify(d);
        Baselines.heard(d);
        recordPlace(d);
        trackerCheck(d);
        droneCheck(d);
        quietHeard(d);
        autoTak(d);
        String m = Watchlist.match(d);
        d.watchMatch = m;
        if (m == null || Watchlist.isSilenced(d) || MyDevices.isMine(d.key)) return;   // yours never alert

        long now = System.currentTimeMillis();
        Long last = lastAlerted.get(d.key);
        if (last != null && now - last < ALERT_COOLDOWN) return;
        lastAlerted.put(d.key, now);

        String title = "Watchlist: " + m;
        String body = (d.type == Device.WIFI ? "Wi-Fi " : "BLE ") + d.label()
                + "  " + d.address + "  " + d.rssi + " dBm";
        recordAlert("watch", d.key, title, body);
        sendToTak(this, d, "WATCH");

        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null && nm.areNotificationsEnabled()) {
            Notification n = new Notification.Builder(this, CH_ALERT)
                    .setSmallIcon(R.drawable.ic_stat_recon)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setAutoCancel(true)
                    .setContentIntent(openAppIntent())
                    .build();
            nm.notify(nextAlertId++, n);
        } else {
            // Notifications blocked: at least buzz the phone.
            Vibrator v = getSystemService(Vibrator.class);
            if (v != null) v.vibrate(VibrationEffect.createWaveform(new long[]{0, 250, 150, 250}, -1));
        }
    }


    // ---------------------------------------------------------------- GPS, places, following

    private final LocationListener gpsListener = new LocationListener() {
        @Override public void onLocationChanged(Location loc) {
            if (loc == null) return;
            // keep a network fix from replacing a fresher, sharper GPS fix
            if (store.hasFix() && LocationManager.NETWORK_PROVIDER.equals(loc.getProvider())
                    && loc.getAccuracy() > store.phoneAcc * 2
                    && System.currentTimeMillis() - store.phoneFixTime < 30_000) return;
            store.phoneLat = loc.getLatitude();
            store.phoneLon = loc.getLongitude();
            store.phoneAcc = loc.getAccuracy();
            store.phoneFixTime = System.currentTimeMillis();
            store.gpsNote = "";
        }
        @Override public void onProviderEnabled(String provider) {}
        @Override public void onProviderDisabled(String provider) {
            if (LocationManager.GPS_PROVIDER.equals(provider)) store.gpsNote = "GPS is off";
        }
        @Override public void onStatusChanged(String provider, int status, android.os.Bundle extras) {}
    };

    private void startGps() {
        lm = getSystemService(LocationManager.class);
        if (lm == null) { store.gpsNote = "No location on this phone"; return; }
        try {
            // Start from Android's last known position (shared with ATAK and other apps) if it's fresh.
            for (String prov : new String[]{LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER}) {
                try {
                    Location last = lm.getLastKnownLocation(prov);
                    if (last != null && System.currentTimeMillis() - last.getTime() < 2 * 60_000) {
                        gpsListener.onLocationChanged(last);
                    }
                } catch (Exception ignored) {
                }
            }
            // Distance 0: keep getting fixes while standing still (otherwise updates stop and the fix goes stale).
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, gpsInterval, 0f, gpsListener, Looper.getMainLooper());
            } else {
                store.gpsNote = "GPS is off";
            }
            if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, Math.max(gpsInterval, 30_000), 0f,
                        gpsListener, Looper.getMainLooper());
            }
            try {
                lm.requestLocationUpdates(LocationManager.PASSIVE_PROVIDER, 1000, 0f, gpsListener, Looper.getMainLooper());
            } catch (Exception ignored) {
            }
            gpsOn = true;
        } catch (SecurityException e) {
            store.gpsNote = "GPS needs the Location permission";
        } catch (Exception e) {
            store.gpsNote = "GPS: " + e.getMessage();
        }
    }

    private void stopGps() {
        if (lm != null && gpsOn) {
            try { lm.removeUpdates(gpsListener); } catch (Exception ignored) {}
        }
        gpsOn = false;
    }

    /** Metres between two points (haversine; plenty for a few km). */
    static double distM(double lat1, double lon1, double lat2, double lon2) {
        double r = 6371000, p1 = Math.toRadians(lat1), p2 = Math.toRadians(lat2);
        double dp = p2 - p1, dl = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dp / 2) * Math.sin(dp / 2) + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 2 * r * Math.asin(Math.min(1, Math.sqrt(a)));
    }

    /** Notes where the phone was when it heard d, and runs the following check. */
    private void recordPlace(Device d) {
        if (!store.hasFix()) return;
        long now = System.currentTimeMillis();
        d.lastLat = store.phoneLat;
        d.lastLon = store.phoneLon;
        d.lastAcc = store.phoneAcc;
        boolean added = false;
        if (d.places.isEmpty()) {
            d.places.add(new double[]{d.lastLat, d.lastLon, now});
            added = true;
        } else {
            double[] last = d.places.get(d.places.size() - 1);
            if (distM(last[0], last[1], d.lastLat, d.lastLon) >= PLACE_M) {
                d.places.add(new double[]{d.lastLat, d.lastLon, now});
                added = true;
            }
        }
        while (d.places.size() > 30) d.places.remove(0);
        if (added) followCheck(d, now);
    }

    private void followCheck(Device d, long now) {
        if (MyDevices.isMine(d.key)) { d.following = false; return; }
        List<double[]> recent = new ArrayList<>();
        for (double[] p : d.places) if (now - (long) p[2] <= FOLLOW_WINDOW) recent.add(p);
        double span = 0;
        for (int i = 0; i < recent.size(); i++)
            for (int j = i + 1; j < recent.size(); j++)
                span = Math.max(span, distM(recent.get(i)[0], recent.get(i)[1], recent.get(j)[0], recent.get(j)[1]));
        boolean was = d.following;
        d.following = recent.size() >= FOLLOW_PLACES && span >= FOLLOW_SPAN_M;
        d.followSpanM = span;
        if (!d.following) return;
        sendToTak(this, d, "TAIL");                              // keep its marker moving with you
        if (was || !prefs.getBoolean(KEY_FOLLOW_ALERTS, true) || Watchlist.isSilenced(d)) return;
        if (now - d.followAlertAt < FOLLOW_ALERT_EVERY) return;
        d.followAlertAt = now;
        String label = d.label();
        String title = "Following you? " + label;
        String body = "Heard at " + recent.size() + " places over " + String.format(Locale.US, "%.1f", span / 1000)
                + " km in the last hour. " + d.address;
        recordAlert("follow", d.key, title, body);
        notifyAlert(title, body);
    }

    /** Sends devices in the categories picked under ATAK 2 to the map automatically. */
    private void autoTak(Device d) {
        if (d.cats.isEmpty() || MyDevices.isMine(d.key)) return;
        long now = System.currentTimeMillis();
        if (now - d.takSentAt < AUTO_TAK_EVERY) return;
        java.util.Set<String> want = prefs.getStringSet(KEY_ATAK_CATS, null);
        if (want == null || want.isEmpty()) return;
        for (String c : d.cats) {
            if (want.contains(c)) {
                sendToTak(this, d, "AUTO");
                return;
            }
        }
    }

    /** Remembers the latest alert for the home banner (kind decides its title and where a tap goes). */
    private void recordAlert(String kind, String key, String title, String body) {
        store.lastAlertKind = kind;
        store.lastAlertKey = key;
        store.lastAlert = title + " | " + body;
        store.lastAlertTime = System.currentTimeMillis();
    }

    // ---------------------------------------------------------------- drones

    static int droneRange(SharedPreferences p) {
        int i = p.getInt(KEY_DRONE_RANGE, DRONE_RANGE_DEFAULT);
        return i >= 0 && i < DRONE_RANGE_M.length ? i : DRONE_RANGE_DEFAULT;
    }

    /** Remote ID drones: put them (and their pilot) on ATAK, and alert on close ones and emergencies. */
    private void droneCheck(Device d) {
        RemoteId.Info r = d.rid;
        if (r == null || MyDevices.isMine(d.key)) return;
        long now = System.currentTimeMillis();
        if (r.hasPos() && now - r.takAt >= DRONE_TAK_EVERY && prefs.getBoolean(KEY_ATAK, false)
                && prefs.getBoolean(KEY_ATAK_DRONES, true) && LocalTak.listening()) {
            publishDrone(d);
        }
        int ri = droneRange(prefs);
        if (ri == 0 || Watchlist.isSilenced(d)) return;
        String id = r.label();
        if (r.emergency() && !r.emergAlerted) {
            r.emergAlerted = true;
            String title = "Drone emergency: " + id;
            String body = "It's broadcasting an emergency." + droneWhere(r);
            recordAlert("drone", d.key, title, body);
            notifyAlert(title, body);
            return;
        }
        if (!r.hasPos() || !store.hasFix() || now - r.alertAt < DRONE_ALERT_EVERY) return;
        double m = distM(store.phoneLat, store.phoneLon, r.lat, r.lon);
        if (m > DRONE_RANGE_M[ri]) return;
        r.alertAt = now;
        String title = "Drone within " + DRONE_RANGE_NAMES[ri].toLowerCase(Locale.US) + ": " + id;
        String body = RemoteId.dist(m) + " away" + droneWhere(r);
        recordAlert("drone", d.key, title, body);
        notifyAlert(title, body);
    }

    private String droneWhere(RemoteId.Info r) {
        StringBuilder b = new StringBuilder();
        if (!Double.isNaN(r.height)) b.append(" ").append(Math.round(r.height * 3.28084)).append(" ft up.");
        if (!Double.isNaN(r.speed) && r.speed >= 0.5) {
            b.append(" Moving ").append(Math.round(r.speed * 2.23694)).append(" mph");
            if (!Double.isNaN(r.dir)) b.append(" ").append(RemoteId.compass(r.dir));
            b.append(".");
        }
        if (r.hasPilot() && store.hasFix()) {
            b.append(" Pilot ").append(RemoteId.dist(distM(store.phoneLat, store.phoneLon, r.opLat, r.opLon))).append(" away.");
        }
        return b.toString();
    }

    /** Sends the drone's own position, and its pilot's, to ATAK. */
    static void publishDrone(Device d) {
        RemoteId.Info r = d.rid;
        if (r == null || !r.hasPos()) return;
        LocalTak.publish(Cot.drone(d, r));
        if (r.hasPilot()) LocalTak.publish(Cot.pilot(d, r));
        r.takAt = System.currentTimeMillis();
        d.takSentAt = r.takAt;
    }

    // ---------------------------------------------------------------- Wi-Fi + Bluetooth from one box

    /** Max gap between a Wi-Fi and a Bluetooth address from the same chip (makers number them in a row). */
    private static final long LINK_MAX_GAP = 4;
    private static final long LINK_WINDOW = 10 * 60_000L;

    /**
     * Links a Wi-Fi radio and a Bluetooth radio heard in the last 10 minutes whose public addresses
     * share a maker prefix and are within a few numbers of each other: most combo chips get
     * consecutive addresses. Random addresses are left out.
     */
    private void linkPass() {
        long now = System.currentTimeMillis();
        List<Device> all = store.snapshot();
        java.util.TreeMap<Long, Device> ble = new java.util.TreeMap<>();
        for (Device d : all) {
            d.linkKey = null;
            if (d.type == Device.WIFI || d.randomMac || now - d.lastSeen > LINK_WINDOW) continue;
            long v = macValue(d.address);
            if (v >= 0) ble.put(v, d);
        }
        if (ble.isEmpty()) return;
        for (Device w : all) {
            if (w.type != Device.WIFI || w.randomMac || now - w.lastSeen > LINK_WINDOW) continue;
            long v = macValue(w.address);
            if (v < 0) continue;
            Device best = null;
            long bestGap = Long.MAX_VALUE;
            for (java.util.Map.Entry<Long, Device> e : ble.subMap(v - LINK_MAX_GAP, true, v + LINK_MAX_GAP, true).entrySet()) {
                long gap = Math.abs(e.getKey() - v);
                if (gap == 0 || (e.getKey() >> 24) != (v >> 24)) continue;      // same maker prefix only
                if (gap < bestGap) { bestGap = gap; best = e.getValue(); }
            }
            if (best != null && best.linkKey == null) {
                w.linkKey = best.key;
                best.linkKey = w.key;
            }
        }
    }

    static long macValue(String mac) {
        if (mac == null) return -1;
        String h = mac.replace(":", "").replace("-", "");
        if (h.length() != 12) return -1;
        try {
            return Long.parseLong(h, 16);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    // ---------------------------------------------------------------- my devices that go quiet

    private long quietGap(String key) {
        return key.startsWith("W:") ? Math.max(QUIET_BLE, 3 * WIFI_INTERVAL) : QUIET_BLE;
    }

    private void quietHeard(Device d) {
        if (!MyDevices.quietAlert(d.key)) return;
        long now = System.currentTimeMillis();
        long[] q = quiet.get(d.key);
        if (q == null || now - q[1] > quietGap(d.key)) quiet.put(d.key, new long[]{now, now, 0});
        else q[1] = now;
    }

    private void quietTick() {
        long now = System.currentTimeMillis();
        java.util.Iterator<java.util.Map.Entry<String, long[]>> it = quiet.entrySet().iterator();
        while (it.hasNext()) {
            java.util.Map.Entry<String, long[]> e = it.next();
            String key = e.getKey();
            long[] q = e.getValue();
            if (!MyDevices.quietAlert(key)) { it.remove(); continue; }
            if (q[2] != 0 || q[1] - q[0] < QUIET_ARM || now - q[1] <= quietGap(key)) continue;
            q[2] = 1;
            String name = MyDevices.nickname(key, key.substring(2));
            String title = "Gone quiet: " + name;
            String body = "Not heard for " + ((now - q[1]) / 60_000) + " min. Last heard at "
                    + new java.text.SimpleDateFormat("h:mm a", Locale.US).format(new java.util.Date(q[1])) + ".";
            recordAlert("quiet", key, title, body);
            notifyAlert(title, body);
        }
    }

    /** A tracker that's away from its owner and not one of yours (Apple Find My, or a non-Apple tag). */
    static boolean isLooseTracker(Device d) {
        if (MyDevices.isMine(d.key)) return false;
        if (d.tags.contains("findmy-airtag-away") || d.tags.contains("findmy-accessory-away")
                || d.tags.contains("findhub-away") || d.tags.contains("dult-away")) return true;
        if (d.tags.contains("findmy-near") || d.tags.contains("findhub-near") || d.tags.contains("dult-near")) return false;
        // Tile, SmartTag, Chipolo and the like don't say whether their owner is near
        if (!d.cats.contains("Trackers")) return false;
        for (String s : d.sigs) if (s.startsWith("Find My device") || s.startsWith("Tracker beacon")) return false;
        return d.type == Device.BLE;
    }

    /**
     * Built-in tracker alert: a loose tracker heard for 10+ minutes while you moved 500 m or more.
     * That's the "someone slipped an AirTag in my bag / car" case, flagged sooner than the
     * three-places following check.
     */
    private void trackerCheck(Device d) {
        long now = System.currentTimeMillis();
        if (!isLooseTracker(d)) {
            d.trackerSince = 0;
            d.trackerWithYou = false;
            return;
        }
        if (d.trackerSince == 0) d.trackerSince = now;
        long with = now - d.trackerSince;
        double moved = 0;
        for (double[] p : d.places) {
            if ((long) p[2] < d.trackerSince) continue;
            if (!Double.isNaN(d.lastLat)) moved = Math.max(moved, distM(p[0], p[1], d.lastLat, d.lastLon));
        }
        boolean was = d.trackerWithYou;
        d.trackerWithYou = with >= TRACKER_MIN_MS && moved >= TRACKER_MIN_M;
        if (!d.trackerWithYou) return;
        sendToTak(this, d, "TRACKER");
        if (was || !prefs.getBoolean(KEY_TRACKER_ALERTS, true) || Watchlist.isSilenced(d)) return;
        if (now - d.trackerAlertAt < TRACKER_ALERT_EVERY) return;
        d.trackerAlertAt = now;
        String what = d.sigs.isEmpty() ? "Tracker" : d.sigs.get(0);
        String title = "Tracker with you: " + what;
        String body = "Away from its owner, heard for " + (with / 60_000) + " min while you moved "
                + String.format(Locale.US, "%.1f", moved / 1000) + " km. Open PocketRecon and use Find this device.";
        recordAlert("tracker", d.key, title, body);
        notifyAlert(title, body);
    }

    private void notifyAlert(String title, String body) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null && nm.areNotificationsEnabled()) {
            nm.notify(nextAlertId++, new Notification.Builder(this, CH_ALERT)
                    .setSmallIcon(R.drawable.ic_stat_recon)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setStyle(new Notification.BigTextStyle().bigText(body))
                    .setAutoCancel(true)
                    .setContentIntent(openAppIntent())
                    .build());
        } else {
            Vibrator v = getSystemService(Vibrator.class);
            if (v != null) v.vibrate(VibrationEffect.createWaveform(new long[]{0, 250, 150, 250, 150, 250}, -1));
        }
    }

    /**
     * Puts a marker on ATAK's map where the phone heard d. Needs Send to ATAK on and a GPS fix.
     * Returns false when it couldn't send. Also used by the device page's Send to ATAK button.
     */
    static boolean sendToTak(Context c, Device d, String why) {
        SharedPreferences p = c.getSharedPreferences(MainActivity.PREFS, MODE_PRIVATE);
        if (!p.getBoolean(KEY_ATAK, false) || !LocalTak.listening()) return false;
        double lat = d.lastLat, lon = d.lastLon;
        float acc = d.lastAcc;
        DeviceStore st = DeviceStore.get();
        if (Double.isNaN(lat) && st.hasFix()) {
            lat = st.phoneLat;
            lon = st.phoneLon;
            acc = st.phoneAcc;
        }
        if (d.rid != null && d.rid.hasPos()) {                 // a drone: its own position, and its pilot
            publishDrone(d);
            return true;
        }
        if (Double.isNaN(lat)) return false;
        String label = MyDevices.nickname(d.key, d.label());
        LocalTak.publish(Cot.device(d, label, why, lat, lon, acc));
        d.takSentAt = System.currentTimeMillis();
        return true;
    }

    // ---------------------------------------------------------------- Notifications

    private void makeChannels() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm == null) return;
        NotificationChannel scan = new NotificationChannel(CH_SCAN, "Scanning", NotificationManager.IMPORTANCE_LOW);
        scan.setDescription("Shown while PocketRecon is scanning");
        NotificationChannel alert = new NotificationChannel(CH_ALERT, "Watchlist alerts", NotificationManager.IMPORTANCE_HIGH);
        alert.setDescription("A watchlist entry was heard");
        alert.enableVibration(true);
        alert.setVibrationPattern(new long[]{0, 250, 150, 250});
        nm.createNotificationChannel(scan);
        nm.createNotificationChannel(alert);
    }

    private PendingIntent openAppIntent() {
        Intent i = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(this, 0, i,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private Notification buildOngoing() {
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, ScanService.class).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this, CH_SCAN)
                .setSmallIcon(R.drawable.ic_stat_recon)
                .setContentTitle("PocketRecon is scanning")
                .setContentText("Receive-only Wi-Fi + Bluetooth LE")
                .setOngoing(true)
                .setContentIntent(openAppIntent())
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(this, R.drawable.ic_stat_recon), "Stop", stop).build())
                .build();
    }
}
