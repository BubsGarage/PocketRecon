package com.bubsgarage.pocketrecon;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

/**
 * Sorts heard devices into categories using rules.
 *
 * Built-in rules live in assets/signatures.json; your own rules are kept in settings.
 * Both use the same format:
 *   {"name": "AirTag away from its owner", "cat": "Trackers", "radio": "ble", "match": ["tag:findmy-airtag-away"]}
 *
 * A rule matches when ANY of its "match" conditions match:
 *   name=TEXT      name is exactly TEXT (ignoring case)
 *   name^TEXT      name starts with TEXT
 *   name*TEXT      name contains TEXT
 *   word:TEXT      name contains TEXT as a whole word
 *   vendor:TEXT    vendor name contains TEXT
 *   addr:AABBCC    address starts with these hex digits
 *   company:004C   BLE manufacturer (company) ID, hex
 *   company:004C:12  ...and the first byte of its data (e.g. Apple's message type)
 *   service:FD5A   BLE service UUID (16-bit hex, or the full UUID)
 *   tag:TEXT       a decoded hint, e.g. tag:findmy-airtag-away (Apple Find My type and away/near)
 *
 * "radio" is "wifi", "ble" or "any". A rule with "fallback": true only applies when
 * no other rule matched (e.g. "Apple device" after the specific Apple rules).
 */
final class Signatures {

    static final String[] CATEGORIES = {
            "Trackers", "Beacons", "Store tech", "Wearables", "CCTV & ALPR", "Drones",
            "Hacking tools", "Emergency vehicles", "Vehicles", "Fleet", "Infrastructure", "Smart glasses", "Audio",
            "Cameras", "Thermostats", "Smart locks", "Health", "Smart home", "Power & solar", "Mobility",
            "Pets & kids", "Gaming & VR", "Networks", "Mesh & LoRa", "Ham & radio gear",
            "Tactical gear", "Phones & computers", "Other",
    };
    static final String UNMATCHED = "Unknown";

    /** Shown first, in this order: the categories most worth a look for personal safety. */
    static final String[] SAFETY_FIRST = {
            "Trackers", "Emergency vehicles", "CCTV & ALPR", "Drones", "Fleet", "Hacking tools", "Tactical gear",
    };

    /** Display order: the safety categories first, then everything else A to Z. */
    static List<String> displayOrder() {
        List<String> out = new ArrayList<>(java.util.Arrays.asList(SAFETY_FIRST));
        List<String> rest = new ArrayList<>();
        for (String c : CATEGORIES) if (!out.contains(c)) rest.add(c);
        java.util.Collections.sort(rest, String.CASE_INSENSITIVE_ORDER);
        out.addAll(rest);
        return out;
    }

    /** Short codes, used where a category has to fit in a few columns. */
    static String code(String cat) {
        switch (cat) {
            case "Trackers": return "TRK";
            case "Beacons": return "BCN";
            case "Store tech": return "STR";
            case "Wearables": return "WBL";
            case "CCTV & ALPR": return "CTV";
            case "Drones": return "UAS";
            case "Hacking tools": return "HAK";
            case "Emergency vehicles": return "EMV";
            case "Vehicles": return "VEH";
            case "Fleet": return "FLT";
            case "Infrastructure": return "INF";
            case "Smart glasses": return "GLS";
            case "Audio": return "AUD";
            case "Cameras": return "CAM";
            case "Thermostats": return "THR";
            case "Smart locks": return "LCK";
            case "Health": return "HLT";
            case "Smart home": return "HOM";
            case "Power & solar": return "PWR";
            case "Mobility": return "MOB";
            case "Pets & kids": return "PET";
            case "Gaming & VR": return "GAM";
            case "Networks": return "NET";
            case "Mesh & LoRa": return "MSH";
            case "Ham & radio gear": return "HAM";
            case "Tactical gear": return "TAC";
            case "Phones & computers": return "PHN";
            case "Other": return "OTH";
            default: return "???";
        }
    }

    /** Category names from before v0.9, mapped to today's, so saved settings carry over. */
    static String migrate(String cat) {
        if (cat == null) return null;
        switch (cat) {
            case "Finder tags": return "Trackers";
            case "Retail beacons": return "Beacons";
            case "Signage": return "Store tech";
            case "Surveillance": return "CCTV & ALPR";
            case "Pentest": return "Hacking tools";
            case "Public safety": return "Emergency vehicles";
            case "Responder gear": return "Emergency vehicles";
            case "Glasses": return "Smart glasses";
            case "Military": return "Tactical gear";
            case "Access control": return "Smart locks";
            case "Home IoT": return "Smart home";
            case "Routers & ISP": return "Networks";
            case "Phones & PCs": return "Phones & computers";
            case "Two-way radios": return "Ham & radio gear";
            case "Mesh": return "Mesh & LoRa";
            case "Unmatched": return "Unknown";
            default: return cat;
        }
    }

    static final int RADIO_ANY = 0, RADIO_WIFI = 1, RADIO_BLE = 2;

    static final int K_NAME_EXACT = 0, K_NAME_PREFIX = 1, K_NAME_CONTAINS = 2, K_NAME_WORD = 3,
            K_VENDOR = 4, K_ADDR = 5, K_COMPANY = 6, K_SERVICE = 7, K_TAG = 8;

    /** For the rule editor: label and the prefix written to the rule. */
    static final String[][] KINDS = {
            {"Name is exactly", "name="},
            {"Name starts with", "name^"},
            {"Name contains", "name*"},
            {"Name has the word", "word:"},
            {"Vendor contains", "vendor:"},
            {"Address starts with", "addr:"},
            {"BLE company ID", "company:"},
            {"BLE service UUID", "service:"},
    };

    static final class Cond {
        final int kind;
        final String text;       // lower-case text, hex for addr, full uuid for service
        final int company;       // for K_COMPANY
        final int firstByte;     // for K_COMPANY with a data type, else -1
        final String raw;

        Cond(int kind, String text, int company, int firstByte, String raw) {
            this.kind = kind;
            this.text = text;
            this.company = company;
            this.firstByte = firstByte;
            this.raw = raw;
        }
    }

    static final class Rule {
        String name, cat;
        int radio;
        boolean fallback, custom, on = true;
        final List<Cond> conds = new ArrayList<>();
        final List<String> raw = new ArrayList<>();
    }

    private static final List<Rule> builtIn = new ArrayList<>();
    private static final List<Rule> custom = new ArrayList<>();
    private static SharedPreferences prefs;
    private static volatile int version = 1;

    private static final String KEY_RULES = "myRules";

    private Signatures() {}

    static synchronized void load(Context c) {
        if (prefs != null) return;
        prefs = c.getApplicationContext().getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE);
        try (InputStream in = c.getAssets().open("signatures.json")) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            JSONArray arr = new JSONObject(new String(bo.toByteArray(), StandardCharsets.UTF_8)).getJSONArray("rules");
            for (int i = 0; i < arr.length(); i++) {
                Rule r = parse(arr.getJSONObject(i));
                if (r != null) builtIn.add(r);
            }
        } catch (Exception ignored) {
            // no catalog bundled: everything is Unmatched until rules are added
        }
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_RULES, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                Rule r = parse(arr.getJSONObject(i));
                if (r != null) {
                    r.custom = true;
                    r.cat = migrate(r.cat);
                    custom.add(r);
                }
            }
        } catch (Exception ignored) {
        }
        version++;
    }

    static int version() { return version; }

    static synchronized List<Rule> builtIn() { return new ArrayList<>(builtIn); }

    static synchronized List<Rule> custom() { return new ArrayList<>(custom); }

    // ---------------------------------------------------------------- parsing

    private static Rule parse(JSONObject o) {
        try {
            Rule r = new Rule();
            r.name = o.getString("name");
            r.cat = o.optString("cat", "Other");
            String radio = o.optString("radio", "any");
            r.radio = radio.equals("wifi") ? RADIO_WIFI : radio.equals("ble") ? RADIO_BLE : RADIO_ANY;
            r.fallback = o.optBoolean("fallback", false);
            r.on = o.optBoolean("on", true);
            JSONArray m = o.getJSONArray("match");
            for (int i = 0; i < m.length(); i++) {
                String s = m.getString(i);
                Cond cd = parseCond(s);
                if (cd != null) {
                    r.conds.add(cd);
                    r.raw.add(s);
                }
            }
            return r.conds.isEmpty() ? null : r;
        } catch (Exception e) {
            return null;
        }
    }

    /** Returns null when the condition can't be understood. */
    static Cond parseCond(String s) {
        if (s == null) return null;
        String low = s.toLowerCase(Locale.US);
        try {
            if (low.startsWith("name=")) return text(K_NAME_EXACT, s.substring(5), s);
            if (low.startsWith("name^")) return text(K_NAME_PREFIX, s.substring(5), s);
            if (low.startsWith("name*")) return text(K_NAME_CONTAINS, s.substring(5), s);
            if (low.startsWith("word:")) return text(K_NAME_WORD, s.substring(5), s);
            if (low.startsWith("vendor:")) return text(K_VENDOR, s.substring(7), s);
            if (low.startsWith("addr:")) {
                String h = hex(s.substring(5));
                return h.length() >= 2 && h.matches("[0-9a-f]+") ? new Cond(K_ADDR, h, 0, -1, s) : null;
            }
            if (low.startsWith("company:")) {
                String[] p = s.substring(8).trim().split(":");
                int id = Integer.parseInt(p[0].trim().replace("0x", "").replace("0X", ""), 16);
                int fb = p.length > 1 ? Integer.parseInt(p[1].trim(), 16) : -1;
                return new Cond(K_COMPANY, "", id, fb, s);
            }
            if (low.startsWith("tag:")) return text(K_TAG, s.substring(4), s);
            if (low.startsWith("service:")) {
                String u = uuid(s.substring(8));
                return u == null ? null : new Cond(K_SERVICE, u, 0, -1, s);
            }
        } catch (Exception e) {
            return null;
        }
        return null;
    }

    private static Cond text(int kind, String t, String raw) {
        t = t.trim().toLowerCase(Locale.US);
        return t.isEmpty() ? null : new Cond(kind, t, 0, -1, raw);
    }

    private static String hex(String s) {
        return s.trim().toLowerCase(Locale.US).replace(":", "").replace("-", "").replace(" ", "");
    }

    /** "FD5A" -> "0000fd5a-0000-1000-8000-00805f9b34fb"; full UUIDs are lower-cased. */
    static String uuid(String s) {
        String t = s.trim().toLowerCase(Locale.US).replace("0x", "");
        if (t.matches("[0-9a-f]{4}")) return "0000" + t + "-0000-1000-8000-00805f9b34fb";
        if (t.matches("[0-9a-f]{8}")) return t + "-0000-1000-8000-00805f9b34fb";
        if (t.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")) return t;
        return null;
    }

    // ---------------------------------------------------------------- matching

    private static boolean word(String hay, String w) {
        int from = 0;
        while (true) {
            int i = hay.indexOf(w, from);
            if (i < 0) return false;
            int end = i + w.length();
            boolean startOk = i == 0 || !Character.isLetterOrDigit(hay.charAt(i - 1));
            boolean endOk = end >= hay.length() || !Character.isLetterOrDigit(hay.charAt(end));
            if (startOk && endOk) return true;
            from = i + 1;
        }
    }

    private static boolean matches(Rule r, Device d, String name, String vendor, String addr) {
        if (!r.on) return false;
        if (r.radio == RADIO_WIFI && d.type != Device.WIFI) return false;
        if (r.radio == RADIO_BLE && d.type != Device.BLE) return false;
        for (Cond c : r.conds) {
            switch (c.kind) {
                case K_NAME_EXACT: if (name.equals(c.text)) return true; break;
                case K_NAME_PREFIX: if (name.startsWith(c.text)) return true; break;
                case K_NAME_CONTAINS: if (name.contains(c.text)) return true; break;
                case K_NAME_WORD: if (!name.isEmpty() && word(name, c.text)) return true; break;
                case K_VENDOR: if (vendor.contains(c.text)) return true; break;
                case K_ADDR: if (!d.randomMac && addr.startsWith(c.text)) return true; break;
                case K_COMPANY:
                    if (d.companyId == c.company && (c.firstByte < 0 || d.companyType == c.firstByte)) return true;
                    break;
                case K_SERVICE: if (d.services.contains(c.text)) return true; break;
                case K_TAG: if (d.tags.contains(c.text)) return true; break;
                default: break;
            }
        }
        return false;
    }

    /** Fills d.sigs and d.cats. Cheap to call often: skips work when nothing relevant changed. */
    static synchronized void classify(Device d) {
        String key = version + "|" + d.name + "|" + d.vendor + "|" + d.companyId + "|" + d.companyType
                + "|" + d.services.size() + "|" + d.randomMac + "|" + d.tags;
        if (key.equals(d.classKey)) return;
        d.classKey = key;

        String name = d.name == null ? "" : d.name.toLowerCase(Locale.US);
        String vendor = d.vendor == null ? "" : d.vendor.toLowerCase(Locale.US);
        String addr = d.address.toLowerCase(Locale.US).replace(":", "");

        List<String> sigs = new ArrayList<>();
        TreeSet<String> cats = new TreeSet<>();
        // custom rules first, so your own names show before the built-in ones
        for (Rule r : custom) if (!r.fallback && matches(r, d, name, vendor, addr)) { sigs.add(r.name); cats.add(r.cat); }
        for (Rule r : builtIn) if (!r.fallback && matches(r, d, name, vendor, addr)) { sigs.add(r.name); cats.add(r.cat); }
        if (sigs.isEmpty()) {
            for (Rule r : custom) if (r.fallback && matches(r, d, name, vendor, addr)) { sigs.add(r.name); cats.add(r.cat); }
            for (Rule r : builtIn) if (r.fallback && matches(r, d, name, vendor, addr)) { sigs.add(r.name); cats.add(r.cat); }
        }
        d.sigs = sigs;
        d.cats = new ArrayList<>(cats);
    }

    // ---------------------------------------------------------------- your own rules

    static synchronized void saveCustom(int index, Rule r) {
        r.custom = true;
        if (index >= 0 && index < custom.size()) custom.set(index, r);
        else custom.add(r);
        store();
    }

    static synchronized void deleteCustom(int index) {
        if (index >= 0 && index < custom.size()) custom.remove(index);
        store();
    }

    static synchronized void toggleCustom(int index) {
        if (index >= 0 && index < custom.size()) custom.get(index).on = !custom.get(index).on;
        store();
    }

    /** Builds a rule from editor fields; null if the match value doesn't make sense. */
    static Rule make(String name, String cat, int radio, int kind, String value) {
        String raw = KINDS[kind][1] + value.trim();
        Cond c = parseCond(raw);
        if (c == null || name.trim().isEmpty()) return null;
        Rule r = new Rule();
        r.name = name.trim();
        r.cat = cat;
        r.radio = radio;
        r.conds.add(c);
        r.raw.add(raw);
        return r;
    }

    /** Which editor kind a stored condition uses, and its value text. */
    static int kindOf(String raw) {
        String low = raw.toLowerCase(Locale.US);
        for (int i = 0; i < KINDS.length; i++) if (low.startsWith(KINDS[i][1])) return i;
        return K_NAME_CONTAINS;
    }

    static String valueOf(String raw) {
        int k = kindOf(raw);
        return raw.substring(Math.min(raw.length(), KINDS[k][1].length()));
    }

    private static void store() {
        version++;
        if (prefs == null) return;
        try {
            JSONArray arr = new JSONArray();
            for (Rule r : custom) {
                JSONObject o = new JSONObject();
                o.put("name", r.name);
                o.put("cat", r.cat);
                o.put("radio", r.radio == RADIO_WIFI ? "wifi" : r.radio == RADIO_BLE ? "ble" : "any");
                o.put("on", r.on);
                JSONArray m = new JSONArray();
                for (String s : r.raw) m.put(s);
                o.put("match", m);
                arr.put(o);
            }
            prefs.edit().putString(KEY_RULES, arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    static String radioName(int radio) {
        return radio == RADIO_WIFI ? "Wi-Fi" : radio == RADIO_BLE ? "Bluetooth" : "Both";
    }
}
