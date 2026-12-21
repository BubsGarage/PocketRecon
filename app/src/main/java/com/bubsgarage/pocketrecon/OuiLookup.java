package com.bubsgarage.pocketrecon;

import android.content.Context;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

/**
 * Offline MAC vendor lookup from the IEEE public registry (assets/oui.csv).
 * Run tools/update-oui.sh to fetch the file before building. If it is missing,
 * the app still works; it just shows no vendor names for Wi-Fi.
 */
public final class OuiLookup {
    private static volatile HashMap<String, String> table;
    private static volatile boolean started;

    private OuiLookup() {}

    public static synchronized void init(Context c) {
        if (started) return;
        started = true;
        final Context app = c.getApplicationContext();
        new Thread(() -> {
            HashMap<String, String> m = new HashMap<>(50000);
            try (BufferedReader r = new BufferedReader(new InputStreamReader(
                    app.getAssets().open("oui.csv"), StandardCharsets.UTF_8))) {
                // Reads the CSV a record at a time: handles \n, \r\n or bare \r line endings,
                // and quoted fields that span lines.
                ArrayList<String> f;
                while ((f = nextRecord(r)) != null) {
                    if (f.size() < 3) continue;
                    String a = f.get(1).trim().toUpperCase(Locale.US);
                    if (a.length() != 6) continue;        // skips the header row and blanks
                    m.put(a, tidy(f.get(2)));
                }
            } catch (Exception ignored) {
                // no oui.csv bundled
            }
            table = m;
        }, "oui-load").start();
    }

    /** "loading", "N vendors", or "not bundled" */
    public static String state() {
        HashMap<String, String> t = table;
        if (t == null) return "loading";
        if (t.isEmpty()) return "not bundled";
        return t.size() + " vendors";
    }

    public static String lookup(String mac) {
        HashMap<String, String> t = table;
        if (t == null || mac == null) return null;
        String h = mac.replace(":", "").replace("-", "").toUpperCase(Locale.US);
        if (h.length() < 6) return null;
        return t.get(h.substring(0, 6));
    }

    /** True when the "locally administered" bit is set (phones' private Wi-Fi MACs, hotspots, etc.). */
    public static boolean isLocallyAdministered(String mac) {
        try {
            int b = Integer.parseInt(mac.substring(0, 2), 16);
            return (b & 0x02) != 0;
        } catch (Exception e) {
            return false;
        }
    }

    private static String tidy(String s) {
        s = s.trim();
        // Shorten the long legal names a little for the list view
        for (String suffix : new String[]{", Inc.", " Inc.", ", Ltd.", " Ltd.", " Co., Ltd", " Co.,Ltd.", " Corporation", " LLC"}) {
            if (s.endsWith(suffix)) { s = s.substring(0, s.length() - suffix.length()); break; }
        }
        return s;
    }

    /** Next CSV record, or null at end of file. */
    private static ArrayList<String> nextRecord(BufferedReader r) throws java.io.IOException {
        ArrayList<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean q = false, any = false;
        int c;
        while ((c = r.read()) != -1) {
            any = true;
            char ch = (char) c;
            if (q) {
                if (ch == '"') {
                    r.mark(1);
                    int n = r.read();
                    if (n == '"') cur.append('"');
                    else { q = false; if (n != -1) r.reset(); }
                } else cur.append(ch == '\r' || ch == '\n' ? ' ' : ch);
            } else if (ch == '"') {
                q = true;
            } else if (ch == ',') {
                out.add(cur.toString());
                cur.setLength(0);
            } else if (ch == '\n' || ch == '\r') {
                if (out.isEmpty() && cur.length() == 0) continue;   // blank line or \r\n pair
                break;
            } else cur.append(ch);
        }
        if (!any) return null;
        out.add(cur.toString());
        return out;
    }
}
