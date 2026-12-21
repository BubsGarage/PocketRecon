package com.bubsgarage.pocketrecon;

import java.util.Locale;

/**
 * Drone Remote ID (ASTM F3411 / FAA Part 89) broadcasts, decoded from scratch from the published
 * message layout. Each broadcast carries one 25-byte message, or a "message pack" of several.
 * Messages for one drone build up a single {@link Info} on its Device.
 *
 * Bluetooth: service data on UUID 0xFFFA = [app code 0x0D][counter][message or pack].
 * Wi-Fi beacon: vendor element OUI FA:0B:BC type 0x0D = [counter][message pack].
 */
final class RemoteId {

    private RemoteId() {}

    static final String[] STATUS = {"undeclared", "on the ground", "airborne", "EMERGENCY", "Remote ID failure"};
    static final String[] UA_TYPE = {"unknown", "airplane", "multirotor / helicopter", "gyroplane", "VTOL hybrid",
            "ornithopter", "glider", "kite", "free balloon", "tethered balloon", "airship", "parachute", "rocket",
            "tethered aircraft", "ground obstacle", "other"};
    static final String[] ID_TYPE = {"none", "serial number", "FAA / CAA registration", "UTM ID", "session ID"};
    static final String[] OP_LOC = {"takeoff spot", "live pilot GPS", "fixed spot"};

    /** What we know about one drone so far. */
    static final class Info {
        String uasId = "";
        int idType = -1, uaType = -1;
        int status = -1;                     // index into STATUS, -1 = no location message yet
        double lat = Double.NaN, lon = Double.NaN;
        double altGeo = Double.NaN, altBaro = Double.NaN, height = Double.NaN;
        double speed = Double.NaN, vspeed = Double.NaN, dir = Double.NaN;
        long locAt;                          // when the last position arrived (phone clock)
        double opLat = Double.NaN, opLon = Double.NaN, opAlt = Double.NaN;
        int opLocType = -1;
        long opAt;
        String selfId = "";
        String operatorId = "";
        boolean viaWifi;
        long emergencyAt;                    // first time it declared an emergency (0 = never)
        // for alerts and ATAK (ScanService)
        long alertAt, takAt;
        boolean emergAlerted;

        boolean hasPos() { return !Double.isNaN(lat) && !Double.isNaN(lon) && !(lat == 0 && lon == 0); }
        boolean hasPilot() { return !Double.isNaN(opLat) && !Double.isNaN(opLon) && !(opLat == 0 && opLon == 0); }
        boolean emergency() { return status == 3; }

        String statusText() { return status >= 0 && status < STATUS.length ? STATUS[status] : "unknown"; }

        String typeText() { return uaType >= 0 && uaType < UA_TYPE.length ? UA_TYPE[uaType] : "unknown"; }

        /** Short label for lists and the map: its ID, or "Drone". */
        String label() { return uasId.isEmpty() ? "Drone" : uasId; }
    }

    /** Bluetooth service data from UUID 0xFFFA. Returns true if anything was decoded. */
    static boolean fromBle(Device d, byte[] sd) {
        if (sd == null || sd.length < 3 || (sd[0] & 0xFF) != 0x0D) return false;
        return message(d, sd, 2, false);
    }

    /** A Wi-Fi beacon's vendor element body (after its id and length): OUI, type, counter, pack. */
    static boolean fromWifiVendorIe(Device d, byte[] ie) {
        if (ie == null || ie.length < 5) return false;
        if ((ie[0] & 0xFF) != 0xFA || (ie[1] & 0xFF) != 0x0B || (ie[2] & 0xFF) != 0xBC || (ie[3] & 0xFF) != 0x0D) return false;
        return message(d, ie, 5, true);
    }

    /** Decodes one message (or a pack of them) starting at off. */
    private static boolean message(Device d, byte[] b, int off, boolean wifi) {
        if (b.length - off < 2) return false;
        int type = (b[off] & 0xF0) >> 4;
        if (type == 0xF) {                               // message pack: size, count, then messages
            if (b.length - off < 3) return false;
            int size = b[off + 1] & 0xFF, count = b[off + 2] & 0xFF;
            if (size != 25) return false;
            boolean any = false;
            for (int i = 0; i < count; i++) {
                int at = off + 3 + i * 25;
                if (at + 25 > b.length) break;
                any |= single(d, b, at, wifi);
            }
            return any;
        }
        return single(d, b, off, wifi);
    }

    private static boolean single(Device d, byte[] b, int o, boolean wifi) {
        if (b.length - o < 25) return false;
        int type = (b[o] & 0xF0) >> 4;
        Info r = d.rid;
        if (r == null) r = new Info();
        long now = System.currentTimeMillis();
        switch (type) {
            case 0: {                                    // Basic ID
                r.idType = (b[o + 1] & 0xF0) >> 4;
                r.uaType = b[o + 1] & 0x0F;
                String id = ascii(b, o + 2, 20);
                if (!id.isEmpty()) r.uasId = id;
                break;
            }
            case 1: {                                    // Location / vector
                int flags = b[o + 1] & 0xFF;
                r.status = (flags & 0xF0) >> 4;
                boolean west = (flags & 0x02) != 0;
                boolean bigSpeed = (flags & 0x01) != 0;
                int dirRaw = b[o + 2] & 0xFF;
                if (dirRaw <= 179) r.dir = dirRaw + (west ? 180 : 0);
                int sp = b[o + 3] & 0xFF;
                r.speed = sp == 255 ? Double.NaN : bigSpeed ? sp * 0.75 + 255 * 0.25 : sp * 0.25;
                int vs = b[o + 4];                       // signed
                r.vspeed = (vs & 0xFF) == 63 * 2 ? Double.NaN : vs * 0.5;
                int la = i32(b, o + 5), lo = i32(b, o + 9);
                if (la != 0 || lo != 0) {
                    r.lat = la * 1e-7;
                    r.lon = lo * 1e-7;
                    r.locAt = now;
                }
                r.altBaro = alt(b, o + 13);
                r.altGeo = alt(b, o + 15);
                r.height = alt(b, o + 17);
                if (r.emergency() && r.emergencyAt == 0) r.emergencyAt = now;
                break;
            }
            case 3:                                      // Self-ID (free text from the pilot)
                r.selfId = ascii(b, o + 2, 23);
                break;
            case 4: {                                    // System: where the pilot is
                r.opLocType = b[o + 1] & 0x03;
                int la = i32(b, o + 2), lo = i32(b, o + 6);
                if (la != 0 || lo != 0) {
                    r.opLat = la * 1e-7;
                    r.opLon = lo * 1e-7;
                    r.opAt = now;
                }
                r.opAlt = alt(b, o + 18);
                break;
            }
            case 5:                                      // Operator ID (registration)
                r.operatorId = ascii(b, o + 2, 20);
                break;
            case 2:                                      // Authentication: nothing to show
                break;
            default:
                return false;
        }
        r.viaWifi |= wifi;
        d.rid = r;
        d.tags.add("remoteid");
        return true;
    }

    /** Altitudes are uint16 little-endian in 0.5 m steps from -1000 m; 0 means unknown. */
    private static double alt(byte[] b, int o) {
        int v = (b[o] & 0xFF) | ((b[o + 1] & 0xFF) << 8);
        return v == 0 ? Double.NaN : v * 0.5 - 1000;
    }

    private static int i32(byte[] b, int o) {
        return (b[o] & 0xFF) | ((b[o + 1] & 0xFF) << 8) | ((b[o + 2] & 0xFF) << 16) | ((b[o + 3] & 0xFF) << 24);
    }

    private static String ascii(byte[] b, int o, int n) {
        StringBuilder s = new StringBuilder();
        for (int i = o; i < o + n && i < b.length; i++) {
            int c = b[i] & 0xFF;
            if (c == 0) break;
            if (c >= 0x20 && c < 0x7F) s.append((char) c);
        }
        return s.toString().trim();
    }

    // ---------------------------------------------------------------- text for the screens

    static String feet(double m) {
        return String.format(Locale.US, "%d ft (%d m)", Math.round(m * 3.28084), Math.round(m));
    }

    static String mph(double ms) {
        return String.format(Locale.US, "%d mph (%.1f m/s)", Math.round(ms * 2.23694), ms);
    }

    static String dist(double m) {
        if (m < 1000) return String.format(Locale.US, "%d m", Math.round(m));
        return String.format(Locale.US, "%.1f km", m / 1000);
    }

    static String compass(double deg) {
        String[] p = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        return p[(int) Math.round(((deg % 360) + 360) % 360 / 45.0) % 8];
    }

    /** One line for the live list: "DRONE 120 ft up · 340 m away · 12 mph". */
    static String summary(Info r, DeviceStore st) {
        StringBuilder s = new StringBuilder(r.emergency() ? "DRONE EMERGENCY" : "DRONE");
        if (!Double.isNaN(r.height)) s.append(" · ").append(Math.round(r.height * 3.28084)).append(" ft up");
        else if (r.status == 1) s.append(" · on the ground");
        if (r.hasPos() && st.hasFix()) {
            s.append(" · ").append(dist(ScanService.distM(st.phoneLat, st.phoneLon, r.lat, r.lon))).append(" away");
        }
        if (!Double.isNaN(r.speed) && r.speed >= 0.5) s.append(" · ").append(Math.round(r.speed * 2.23694)).append(" mph");
        if (!r.hasPos()) s.append(" · no position yet");
        return s.toString();
    }
}
