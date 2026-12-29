package com.bubsgarage.pocketrecon;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;

/** What PocketRecon tells PocketCommander. */
final class CommanderHost implements CommanderLink.Host {
    private static final int RADAR = 24;

    /** When this scan started (0 = not scanning). */
    static volatile long since;
    /** Why the last start from the widget didn't work, or null. */
    static volatile String note;

    @Override
    public void status(Context c, Bundle out) {
        DeviceStore s = DeviceStore.get();
        s.load(c);
        boolean on = s.scanning;
        int wifi = 0, ble = 0, trackers = 0, following = 0;
        for (Device d : s.snapshot()) {
            if (d.type == Device.WIFI) wifi++;
            else ble++;
            if (d.trackerSince > 0) trackers++;
            if (d.following || d.trackerWithYou) following++;
        }
        out.putString("state", on ? "on" : "off");
        out.putLong("since", on ? since : 0);
        out.putInt("wifi", wifi);
        out.putInt("ble", ble);
        out.putInt("trackers", trackers);
        out.putInt("following", following);
        if (on) out.putString("radar", radar(s));
        String a = s.lastAlert;
        if (a != null) {
            int bar = a.indexOf(" | ");
            // safe mode keeps names off the screen, and that goes for the Home Screen too
            boolean safe = c.getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE)
                    .getBoolean(MainActivity.KEY_SAFE, false);
            out.putString("alert", safe ? "Alert (name hidden)" : bar > 0 ? a.substring(0, bar) : a);
            out.putLong("alertAt", s.lastAlertTime);
        }
        String n = note;
        if (n == null && on) n = !s.wifiNote.isEmpty() ? s.wifiNote : s.bleNote.isEmpty() ? null : s.bleNote;
        out.putString("note", n);
        out.putString("preset", ScanService.PRESETS[ScanService.preset(c)]);
        out.putParcelable("on", CommanderLink.button(c, ScanService.class, "on"));
        out.putParcelable("off", CommanderLink.button(c, ScanService.class, "off"));
        out.putParcelable("cmd.preset", CommanderLink.button(c, ScanService.class, "preset"));
    }

    /** The strongest devices as "degrees,percent of the way out,kind;...", rounded so small signal wobbles don't count as news. */
    private static String radar(DeviceStore s) {
        long now = System.currentTimeMillis();
        java.util.List<Device> l = new java.util.ArrayList<>();
        for (Device d : s.snapshot()) if (now - d.lastSeen < 60_000) l.add(d);
        l.sort((a, b) -> Integer.compare(b.rssi, a.rssi));
        StringBuilder t = new StringBuilder();
        for (Device d : l.subList(0, Math.min(RADAR, l.size()))) {
            boolean alert = (d.following || d.trackerWithYou) && !MyDevices.isMine(d.key);
            t.append(Math.round(RadarMath.spotDegrees(d.key))).append(',')
                    .append(Math.round(RadarMath.signalRadius(d.rssi) * 20) * 5).append(',')
                    .append(alert ? 9 : MainActivity.kind(d)).append(';');
        }
        return t.toString();
    }

    /** Why a scan can't start from the widget, or null. The app itself asks for these. */
    static String cantScan(Context c) {
        if (c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED)
            return "Needs Location permission. Open PocketRecon";
        if (Build.VERSION.SDK_INT >= 31
                && c.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED)
            return "Needs Nearby devices permission. Open PocketRecon";
        return null;
    }

    @Override
    public String release(Context c) {
        return null;             // only listens, never connects to the radio
    }

    @Override
    public boolean active() {
        return DeviceStore.get().scanning;
    }
}
