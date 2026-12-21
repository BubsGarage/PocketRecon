package com.bubsgarage.pocketrecon;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Builds the Cursor-on-Target markers PocketRecon sends to ATAK. */
final class Cot {

    private Cot() {}

    static String cotTime(long ms) {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return f.format(new Date(ms));
    }

    /** XML-escapes text and drops control characters XML 1.0 can't hold. */
    static String esc(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) {
            switch (c) {
                case '&': b.append("&amp;"); break;
                case '<': b.append("&lt;"); break;
                case '>': b.append("&gt;"); break;
                case '"': b.append("&quot;"); break;
                case '\'': b.append("&apos;"); break;
                default: if (c >= 0x20 || c == '\n' || c == '\t') b.append(c);
            }
        }
        return b.toString();
    }

    /**
     * A marker at the spot where the phone heard the device.
     * why: "WATCH", "TAIL", "TRACKER", "AUTO" (auto-send by category) or "SENT" (by hand).
     * Watch hits, trackers with you and devices following you are red, auto-sent ones cyan,
     * hand-sent ones yellow.
     */
    static String device(Device d, String label, String why, double lat, double lon, double ce) {
        long now = System.currentTimeMillis();
        String uid = "PocketRecon-" + d.key.replace(":", "");
        String type = "a-u-G";                                   // unknown ground point
        String callsign = "RCN " + label;
        String cats = d.cats.isEmpty() ? Signatures.UNMATCHED : String.join(", ", d.cats);
        String remarks = why + ": " + label
                + "\n" + (d.type == Device.WIFI ? "Wi-Fi " : "Bluetooth ") + d.address
                + (d.vendor.isEmpty() ? "" : "\nVendor: " + d.vendor)
                + "\nCategory: " + cats
                + "\nSignal: " + d.rssi + " dBm (best " + d.bestRssi + ")"
                + (d.places.size() > 1 ? "\nSeen at " + d.places.size() + " places" : "")
                + "\nMarker is where this phone heard it, not where the device is."
                + "\nPocketRecon (Hamer Radio Labs). Best guess only.";
        int argb = why.equals("WATCH") || why.equals("TAIL") || why.equals("TRACKER") ? 0xFFFF2020
                : why.equals("AUTO") ? 0xFF00C8FF : 0xFFFFC400;
        return "<event version=\"2.0\" uid=\"" + esc(uid) + "\" type=\"" + type + "\" how=\"m-g\""
                + " time=\"" + cotTime(now) + "\" start=\"" + cotTime(now) + "\" stale=\"" + cotTime(now + 60 * 60_000L) + "\">"
                + "<point lat=\"" + String.format(Locale.US, "%.6f", lat) + "\" lon=\"" + String.format(Locale.US, "%.6f", lon)
                + "\" hae=\"9999999.0\" ce=\"" + String.format(Locale.US, "%.1f", Math.max(5, ce)) + "\" le=\"9999999.0\"/>"
                + "<detail><contact callsign=\"" + esc(callsign) + "\"/>"
                + "<color argb=\"" + argb + "\"/>"
                + "<remarks>" + esc(remarks) + "</remarks></detail></event>";
    }
}
