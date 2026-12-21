package com.bubsgarage.pocketrecon;

import android.os.ParcelUuid;
import android.util.SparseArray;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Reads what a Bluetooth broadcast says about itself, written from the published formats:
 * sensor readings (BTHome, Xiaomi, thermometer firmware, SwitchBot, Ruuvi, Govee, Eddystone TLM,
 * battery level, tire pressure) and the tracker standards that say whether a tag is away from its
 * owner (Google Find Hub and the shared Apple/Google tracker format, "DULT").
 *
 * Readings go in d.readings (label to text) for the device page. Tracker state goes in d.tags,
 * like the Apple Find My tags.
 */
final class Sensors {

    private Sensors() {}

    static final int UUID_EDDYSTONE = 0xFEAA, UUID_DULT = 0xFCB2, UUID_BTHOME = 0xFCD2, UUID_XIAOMI = 0xFE95,
            UUID_ENV = 0x181A, UUID_SWITCHBOT = 0xFD3D, UUID_BATTERY = 0x180F, UUID_REMOTE_ID = 0xFFFA;
    static final int CO_SWITCHBOT = 0x0969, CO_RUUVI = 0x0499, CO_GOVEE = 0xEC88, CO_TPMS = 0x0100;

    /** 16-bit UUID of a standard Bluetooth base UUID, or -1. */
    static int short16(ParcelUuid u) {
        String s = u.toString().toLowerCase(Locale.US);
        if (!s.startsWith("0000") || !s.endsWith("-0000-1000-8000-00805f9b34fb")) return -1;
        try {
            return Integer.parseInt(s.substring(4, 8), 16);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    static void decode(Device d, Map<ParcelUuid, byte[]> sd, SparseArray<byte[]> mfr) {
        LinkedHashMap<String, String> out = new LinkedHashMap<>();
        if (sd != null) {
            for (Map.Entry<ParcelUuid, byte[]> e : sd.entrySet()) {
                byte[] b = e.getValue();
                if (b == null || b.length == 0) continue;
                switch (short16(e.getKey())) {
                    case UUID_EDDYSTONE: eddystone(d, b, out); break;
                    case UUID_DULT: dult(d, b); break;
                    case UUID_BTHOME: bthome(b, out); break;
                    case UUID_XIAOMI: xiaomi(b, out); break;
                    case UUID_ENV: thermometerFirmware(b, out); break;
                    case UUID_SWITCHBOT: switchbotService(b, out); break;
                    case UUID_BATTERY: out.put("BATTERY", (b[0] & 0xFF) + "%"); break;
                    case UUID_REMOTE_ID: RemoteId.fromBle(d, b); break;
                    default: break;
                }
            }
        }
        if (mfr != null) {
            for (int i = 0; i < mfr.size(); i++) {
                byte[] b = mfr.valueAt(i);
                if (b == null) continue;
                switch (mfr.keyAt(i)) {
                    case CO_RUUVI: ruuvi(b, out); break;
                    case CO_GOVEE: govee(b, out); break;
                    case CO_TPMS: tpms(d, b, out); break;
                    case CO_SWITCHBOT: switchbotMfr(b, out); break;
                    default: break;
                }
            }
        }
        if (!out.isEmpty()) {
            d.readings = out;
            d.readingsAt = System.currentTimeMillis();
        }
    }

    // ---------------------------------------------------------------- trackers

    /** Google Find Hub tags share Eddystone's UUID: frame 0x40, or 0x41 once away from the owner. */
    private static void eddystone(Device d, byte[] b, Map<String, String> out) {
        int frame = b[0] & 0xFF;
        if (frame == 0x40 || frame == 0x41) {
            d.tags.removeIf(t -> t.startsWith("findhub-"));
            d.tags.add(frame == 0x41 ? "findhub-away" : "findhub-near");
            d.tags.add("findhub");
        } else if (frame == 0x20 && b.length >= 14 && b[1] == 0) {   // TLM telemetry, version 0
            int mv = u16be(b, 2);
            if (mv > 0) out.put("BATTERY", String.format(Locale.US, "%.2f V", mv / 1000.0));
            int t = (short) u16be(b, 4);
            if ((t & 0xFFFF) != 0x8000) out.put("TEMP", temp(t / 256.0));
            long adv = u32be(b, 6), up = u32be(b, 10);
            out.put("SENT", adv + " broadcasts");
            out.put("ON FOR", duration(up / 10));
        }
    }

    /** Shared tracker format: [network id][near-owner bit in the lowest bit]... */
    private static void dult(Device d, byte[] b) {
        if (b.length < 2) return;
        boolean near = (b[1] & 0x01) != 0;
        d.tags.removeIf(t -> t.startsWith("dult-"));
        d.tags.add(near ? "dult-near" : "dult-away");
        d.tags.add("dult-net" + (b[0] & 0xFF));
    }

    static String dultNetwork(Device d) {
        for (String t : d.tags) {
            if (!t.startsWith("dult-net")) continue;
            String n = t.substring(8);
            if (n.equals("1")) return "Apple Find My";
            if (n.equals("2")) return "Google Find Hub";
            return "network " + n;
        }
        return "";
    }

    // ---------------------------------------------------------------- sensors

    /** BTHome v2: an info byte, then id + value objects (little-endian). */
    private static void bthome(byte[] b, Map<String, String> out) {
        int info = b[0] & 0xFF;
        if ((info & 0x01) != 0) {
            out.put("BTHOME", "encrypted (readings hidden)");
            return;
        }
        if (((info >> 5) & 0x07) != 2) return;
        int i = 1;
        while (i < b.length) {
            int id = b[i++] & 0xFF;
            int n = bthomeSize(id);
            if (n <= 0 || i + n > b.length) break;
            long u = 0;
            for (int k = 0; k < n; k++) u |= (long) (b[i + k] & 0xFF) << (8 * k);
            long s = (n < 8 && (u & (1L << (n * 8 - 1))) != 0) ? u - (1L << (n * 8)) : u;
            switch (id) {
                case 0x01: out.put("BATTERY", u + "%"); break;
                case 0x02: out.put("TEMP", temp(s * 0.01)); break;
                case 0x45: out.put("TEMP", temp(s * 0.1)); break;
                case 0x03: out.put("HUMIDITY", String.format(Locale.US, "%.1f%%", u * 0.01)); break;
                case 0x2E: out.put("HUMIDITY", u + "%"); break;
                case 0x04: out.put("PRESSURE", String.format(Locale.US, "%.1f hPa", u * 0.01)); break;
                case 0x05: out.put("LIGHT", String.format(Locale.US, "%.0f lux", u * 0.01)); break;
                case 0x08: out.put("DEW POINT", temp(s * 0.01)); break;
                case 0x0C: out.put("VOLTAGE", String.format(Locale.US, "%.3f V", u * 0.001)); break;
                case 0x4A: out.put("VOLTAGE", String.format(Locale.US, "%.1f V", u * 0.1)); break;
                case 0x0B: out.put("POWER", String.format(Locale.US, "%.2f W", u * 0.01)); break;
                case 0x0A: out.put("ENERGY", String.format(Locale.US, "%.3f kWh", u * 0.001)); break;
                case 0x12: out.put("CO2", u + " ppm"); break;
                case 0x13: out.put("VOC", u + " µg/m³"); break;
                case 0x0D: out.put("PM2.5", u + " µg/m³"); break;
                case 0x0E: out.put("PM10", u + " µg/m³"); break;
                case 0x14: out.put("MOISTURE", String.format(Locale.US, "%.1f%%", u * 0.01)); break;
                case 0x2F: out.put("MOISTURE", u + "%"); break;
                case 0x1A: out.put("DOOR", u != 0 ? "open" : "closed"); break;
                case 0x2D: out.put("WINDOW", u != 0 ? "open" : "closed"); break;
                case 0x11: out.put("OPENING", u != 0 ? "open" : "closed"); break;
                case 0x21: out.put("MOTION", u != 0 ? "detected" : "none"); break;
                case 0x23: out.put("OCCUPANCY", u != 0 ? "occupied" : "clear"); break;
                case 0x29: out.put("SMOKE", u != 0 ? "SMOKE" : "clear"); break;
                case 0x20: out.put("WATER", u != 0 ? "WET" : "dry"); break;
                case 0x1F: out.put("LOCK", u != 0 ? "unlocked" : "locked"); break;
                case 0x15: if (u != 0) out.put("BATTERY", "low"); break;
                case 0x3A: if (u != 0) out.put("BUTTON", "pressed"); break;
                default: break;
            }
            i += n;
        }
    }

    private static int bthomeSize(int id) {
        if (id >= 0x0F && id <= 0x2D) return 1;            // on/off sensors
        switch (id) {
            case 0x00: case 0x01: case 0x09: case 0x2E: case 0x2F: case 0x3A: case 0x46: return 1;
            case 0x02: case 0x03: case 0x06: case 0x07: case 0x08: case 0x0C: case 0x0D: case 0x0E:
            case 0x12: case 0x13: case 0x14: case 0x3D: case 0x3F: case 0x40: case 0x41: case 0x43:
            case 0x44: case 0x45: case 0x47: case 0x48: case 0x49: case 0x4A: case 0x51: case 0x52: return 2;
            case 0x04: case 0x05: case 0x0A: case 0x0B: case 0x42: case 0x4B: return 3;
            case 0x3E: case 0x4C: case 0x4D: case 0x4E: case 0x4F: case 0x50: return 4;
            default: return -1;
        }
    }

    /** Xiaomi Mi Home broadcasts: frame control, product, counter, [MAC], [capability], object. */
    private static void xiaomi(byte[] b, Map<String, String> out) {
        if (b.length < 5) return;
        int fc = (b[0] & 0xFF) | ((b[1] & 0xFF) << 8);
        if ((fc & 0x0008) != 0) {
            out.put("XIAOMI", "encrypted (readings hidden)");
            return;
        }
        if ((fc & 0x0040) == 0) return;                     // no object in this one
        int i = 5;
        if ((fc & 0x0010) != 0) i += 6;                     // MAC
        if ((fc & 0x0020) != 0) {                           // capability (+2 when it says I/O follows)
            if (i >= b.length) return;
            int cap = b[i] & 0xFF;
            i += 1 + (((cap >> 3) & 0x03) == 0x03 ? 2 : 0);
        }
        if (i + 3 > b.length) return;
        int id = (b[i] & 0xFF) | ((b[i + 1] & 0xFF) << 8);
        int n = b[i + 2] & 0xFF;
        i += 3;
        if (i + n > b.length) return;
        switch (id) {
            case 0x1004: if (n >= 2) out.put("TEMP", temp((short) u16le(b, i) / 10.0)); break;
            case 0x1006: if (n >= 2) out.put("HUMIDITY", String.format(Locale.US, "%.1f%%", u16le(b, i) / 10.0)); break;
            case 0x100A: if (n >= 1) out.put("BATTERY", (b[i] & 0xFF) + "%"); break;
            case 0x100D:
                if (n >= 4) {
                    out.put("TEMP", temp((short) u16le(b, i) / 10.0));
                    out.put("HUMIDITY", String.format(Locale.US, "%.1f%%", u16le(b, i + 2) / 10.0));
                }
                break;
            case 0x1008: if (n >= 1) out.put("MOISTURE", (b[i] & 0xFF) + "%"); break;
            case 0x1007: if (n >= 3) out.put("LIGHT", (u16le(b, i) | ((b[i + 2] & 0xFF) << 16)) + " lux"); break;
            default: break;
        }
    }

    /** Popular custom thermometer firmware on UUID 0x181A: the ATC (13 bytes) and pvvx (15+) layouts. */
    private static void thermometerFirmware(byte[] b, Map<String, String> out) {
        if (b.length == 13) {
            out.put("TEMP", temp((short) u16be(b, 6) / 10.0));
            out.put("HUMIDITY", (b[8] & 0xFF) + "%");
            out.put("BATTERY", (b[9] & 0xFF) + "% (" + String.format(Locale.US, "%.2f V", u16be(b, 10) / 1000.0) + ")");
        } else if (b.length >= 15) {
            out.put("TEMP", temp((short) u16le(b, 6) / 100.0));
            out.put("HUMIDITY", String.format(Locale.US, "%.1f%%", u16le(b, 8) / 100.0));
            out.put("BATTERY", (b[12] & 0xFF) + "% (" + String.format(Locale.US, "%.2f V", u16le(b, 10) / 1000.0) + ")");
        }
    }

    /** SwitchBot thermometers in service data: type byte, then battery, temperature, humidity. */
    private static void switchbotService(byte[] b, Map<String, String> out) {
        if (b.length < 3) return;
        int type = b[0] & 0x7F;
        out.put("BATTERY", (b[2] & 0x7F) + "%");
        if ((type == 'T' || type == 'i' || type == 'w') && b.length >= 6) switchbotTemp(b, 3, out);
        if (type == 'd' && b.length >= 4) out.put("CONTACT", (b[3] & 0x02) != 0 ? "open" : "closed");
        if (type == 's' && b.length >= 2) out.put("MOTION", (b[1] & 0x40) != 0 ? "detected" : "none");
    }

    /** Newer SwitchBot meters put the reading in manufacturer data after the 6-byte address. */
    private static void switchbotMfr(byte[] b, Map<String, String> out) {
        if (b.length >= 11 && !out.containsKey("TEMP")) switchbotTemp(b, 8, out);
    }

    private static void switchbotTemp(byte[] b, int o, Map<String, String> out) {
        double t = (b[o + 1] & 0x7F) + (b[o] & 0x0F) / 10.0;
        if ((b[o + 1] & 0x80) == 0) t = -t;
        out.put("TEMP", temp(t));
        out.put("HUMIDITY", (b[o + 2] & 0x7F) + "%");
    }

    /** Ruuvi tag data format 5. */
    private static void ruuvi(byte[] b, Map<String, String> out) {
        if (b.length < 15 || b[0] != 5) return;
        int t = (short) u16be(b, 1);
        if (t != -32768) out.put("TEMP", temp(t * 0.005));
        int h = u16be(b, 3);
        if (h != 0xFFFF) out.put("HUMIDITY", String.format(Locale.US, "%.1f%%", h * 0.0025));
        int p = u16be(b, 5);
        if (p != 0xFFFF) out.put("PRESSURE", String.format(Locale.US, "%.1f hPa", (p + 50000) / 100.0));
        int pw = u16be(b, 13);
        int mv = (pw >> 5) + 1600;
        if ((pw >> 5) != 2047) out.put("BATTERY", String.format(Locale.US, "%.2f V", mv / 1000.0));
    }

    /** Govee thermometers (H5075 and kin): a packed temperature/humidity number, then battery. */
    private static void govee(byte[] b, Map<String, String> out) {
        if (b.length < 5 || b.length > 7) return;
        int v = ((b[1] & 0xFF) << 16) | ((b[2] & 0xFF) << 8) | (b[3] & 0xFF);
        boolean neg = (v & 0x800000) != 0;
        v &= 0x7FFFFF;
        double t = (v / 1000) / 10.0;
        out.put("TEMP", temp(neg ? -t : t) + " (best guess)");
        out.put("HUMIDITY", String.format(Locale.US, "%.1f%%", (v % 1000) / 10.0));
        out.put("BATTERY", (b[4] & 0x7F) + "%");
    }

    /**
     * Common aftermarket tire-pressure sensors: wheel byte, EA CA, 3 more address bytes, pressure
     * (Pa) and temperature (0.01 °C) as little-endian 32-bit numbers, battery %, alarm.
     */
    private static void tpms(Device d, byte[] b, Map<String, String> out) {
        if (b.length < 15 || (b[1] & 0xFF) != 0xEA || (b[2] & 0xFF) != 0xCA) return;
        int wheel = (b[0] & 0xFF) - 0x80;
        String[] where = {"front left", "front right", "rear left", "rear right"};
        if (wheel >= 0 && wheel < 4) out.put("WHEEL", where[wheel]);
        long pa = u32le(b, 6);
        double kpa = pa / 1000.0;
        out.put("PRESSURE", String.format(Locale.US, "%.1f psi (%.0f kPa)", kpa * 0.145038, kpa));
        out.put("TEMP", temp((int) u32le(b, 10) / 100.0));
        out.put("BATTERY", (b[14] & 0xFF) + "%");
        if (b.length > 15 && b[15] != 0) out.put("ALARM", "on");
        d.tags.add("tpms");
    }

    // ---------------------------------------------------------------- helpers

    /** °F first (US), °C after. */
    static String temp(double c) {
        return String.format(Locale.US, "%.1f°F (%.1f°C)", c * 9 / 5 + 32, c);
    }

    private static String duration(long s) {
        if (s < 3600) return (s / 60) + " min";
        if (s < 86400 * 2) return (s / 3600) + " h";
        return (s / 86400) + " days";
    }

    private static int u16be(byte[] b, int o) { return ((b[o] & 0xFF) << 8) | (b[o + 1] & 0xFF); }

    private static int u16le(byte[] b, int o) { return (b[o] & 0xFF) | ((b[o + 1] & 0xFF) << 8); }

    private static long u32be(byte[] b, int o) {
        return ((long) (b[o] & 0xFF) << 24) | ((b[o + 1] & 0xFF) << 16) | ((b[o + 2] & 0xFF) << 8) | (b[o + 3] & 0xFF);
    }

    private static long u32le(byte[] b, int o) {
        return (b[o] & 0xFF) | ((b[o + 1] & 0xFF) << 8) | ((b[o + 2] & 0xFF) << 16) | ((long) (b[o + 3] & 0xFF) << 24);
    }
}
