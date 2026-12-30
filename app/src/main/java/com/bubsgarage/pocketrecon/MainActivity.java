package com.bubsgarage.pocketrecon;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.NotificationManager;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.location.LocationManager;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputType;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

import static com.bubsgarage.pocketrecon.HrlTheme.ALERT;
import static com.bubsgarage.pocketrecon.HrlTheme.DIM;
import static com.bubsgarage.pocketrecon.HrlTheme.FRAME;
import static com.bubsgarage.pocketrecon.HrlTheme.HOT;
import static com.bubsgarage.pocketrecon.HrlTheme.LOGO0;
import static com.bubsgarage.pocketrecon.HrlTheme.LOGO1;
import static com.bubsgarage.pocketrecon.HrlTheme.LOGO2;
import static com.bubsgarage.pocketrecon.HrlTheme.LOGO3;
import static com.bubsgarage.pocketrecon.HrlTheme.LOGO4;
import static com.bubsgarage.pocketrecon.HrlTheme.SEC0;
import static com.bubsgarage.pocketrecon.HrlTheme.STN;
import static com.bubsgarage.pocketrecon.HrlTheme.STN_OLD;
import static com.bubsgarage.pocketrecon.HrlTheme.SUB;

/**
 * PocketRecon's screens, drawn on the HRL 44-column grid (TermView) in the same
 * style as PocketPacket, PocketHF, APRS2TAK and Go Bag Command.
 */
public class MainActivity extends Activity implements DeviceStore.Listener {

    static final String PREFS = "pocketrecon";
    static final String KEY_THEME = HrlTheme.KEY_THEME;
    static final String KEY_CRT = "crt";
    static final String KEY_SORT = "sort";
    static final String KEY_CATMODE = "catMode";     // 0 show all, 1 show only checked, 2 hide checked
    static final String KEY_CATSEL = "catSel";       // checked categories
    static final String KEY_COLLAPSED = "collapsed"; // list sections folded shut
    static final String KEY_HIDEEMPTY = "hideEmpty"; // categories page: hide categories with 0 devices
    static final String KEY_LISTEMPTY = "listEmpty"; // live list: show headers for empty categories
    static final String KEY_FIND_SOUND = "findSound";
    static final String KEY_NEWONLY = "newOnly";     // lists: only devices no baseline knows
    static final String KEY_SESSION = "session";
    static final String KEY_VIEW = "view";
    static final String KEY_GROUPWIFI = "groupWifi";
    static final String KEY_SAFE = "safeMode";        // hide names and addresses for screenshots  // fold Wi-Fi radios with the same name into one row           // how far back the lists look
    private static final String[] VIEW_NAMES = {"LAST 2 MIN", "LAST 10 MIN", "LAST 30 MIN", "ALL KEPT"};
    private static final long[] VIEW_MS = {2 * 60_000L, 10 * 60_000L, 30 * 60_000L, Long.MAX_VALUE};

    static final String REPO = "BubsGarage/PocketRecon";

    // update check (GitHub releases), same system as PocketPacket and APRS2TAK
    static final String KEY_UPD_AUTO = "updAuto";       // check once a day when the app opens (default on)
    static final String KEY_UPD_LAST = "updLast";       // when we last asked GitHub (ms)
    static final String KEY_UPD_VER = "updVer";         // newest version GitHub has
    static final String KEY_UPD_APK = "updApk";         // its APK download link
    static final String KEY_UPD_PAGE = "updPage";       // its release page
    static final String KEY_UPD_NOTES = "updNotes";     // its release notes
    static final String KEY_UPD_SKIP = "updSkip";       // "Not now" hides the main-screen banner for this version
    private static final long UPD_EVERY = 24L * 3600 * 1000;
    private boolean updChecking = false;
    private static final int DL_IDLE = 0, DL_RUNNING = 1, DL_READY = 2, DL_FAILED = 3;
    private int dlState = DL_IDLE;
    private String dlVer = "";
    private long dlDone = 0, dlTotal = -1, dlLastDraw = 0;
    private String dlError = "";
    private java.io.File dlFile = null;
    private java.util.concurrent.atomic.AtomicBoolean dlCancel = null;
    private boolean installPending = false;     // waiting for "Allow from this source"
    private static final String[] CATMODES = {"SHOW ALL", "ONLY CHECKED", "HIDE CHECKED"};

    private static final String[] SORTS = {"SIGNAL", "RECENT", "NAME"};
    private static final long STALE_MS = 2 * 60_000;
    private static final int LIST_MAX = 250;         // devices drawn on a list page

    private static final int REQ_START = 1, REQ_NOTIF = 2;
    private static final int COLS = TermView.COLS;
    private static final int W = COLS - 4;           // usable width inside a ║ frame ║

    private static final int ST_OK = 0, ST_FAIL = 1, ST_INFO = 2;

    private static boolean booted = false;            // boot splash once per app start

    private final DeviceStore store = DeviceStore.get();
    private SharedPreferences prefs;
    private HrlTheme theme;
    private boolean crt;
    private Typeface regular, bold;
    private TermView body, footer, below;
    private RadarView radar;
    private ScrollView scroll;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ArrayDeque<String> stack = new ArrayDeque<>();
    private String screen = "main";

    private String message = "";
    private int messageTok = HOT;
    private long messageUntil = 0;

    private String find = "";                         // list filter, this session only
    private long seenAlertTime = 0;                   // last alert the user has looked at or dismissed
    private static final String KEY_SEEN_ALERT = "seenAlert";
    /** The home banner goes away on its own after this long; the alert stays under LAST HIT and in the lists. */
    private static final long ALERT_BANNER_MS = 15 * 60_000L;
    private boolean renderQueued = false;

    // boot animation state
    private boolean booting = false;
    private int bootPhase = 0;
    private TermView.Img splashImg;
    private final List<String> biosText = new ArrayList<>();
    private final List<String> biosTag = new ArrayList<>();
    private final List<Integer> biosTagTok = new ArrayList<>();
    private int typed = 0;

    // ================================================================ lifecycle

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        seenAlertTime = prefs.getLong(KEY_SEEN_ALERT, 0);
        String tn;
        try {
            tn = prefs.getString(KEY_THEME, HrlTheme.DEFAULT);
        } catch (ClassCastException e) {               // v0.1 saved the theme as a number
            prefs.edit().remove(KEY_THEME).apply();
            tn = HrlTheme.DEFAULT;
        }
        theme = HrlTheme.byName(tn);
        crt = prefs.getBoolean(KEY_CRT, false);
        try {
            regular = getResources().getFont(R.font.dejavu_sans_mono);
            bold = getResources().getFont(R.font.dejavu_sans_mono_bold);
        } catch (Exception e) {
            regular = Typeface.MONOSPACE;
            bold = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD);
        }
        Logos.load(this);
        OuiLookup.init(this);
        Watchlist.load(this);
        Signatures.load(this);
        MyDevices.load(this);
        Baselines.load(this);
        store.load(this);
        if (store.sessionName.isEmpty()) store.sessionName = prefs.getString(KEY_SESSION, "");
        migrateCategorySets();

        Window win = getWindow();
        win.setBackgroundDrawable(new ColorDrawable(Color.BLACK));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setBackgroundColor(Color.BLACK);
        body = new TermView(this, regular, bold);
        // the radar page is text, the radar, then more text; every other page is just the first
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        page.addView(body, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        radar = new RadarView(this, bold);
        radar.onPick = this::radarPick;
        radar.setVisibility(View.GONE);
        page.addView(radar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        below = new TermView(this, regular, bold);
        below.setVisibility(View.GONE);
        page.addView(below, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        scroll.addView(page, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        footer = new TermView(this, regular, bold);

        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(footer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(root);

        // Draw edge to edge with padding for the status / navigation bars.
        root.setOnApplyWindowInsetsListener((v, in) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets b = in.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout());
                v.setPadding(b.left, b.top, b.right, b.bottom);
                return WindowInsets.CONSUMED;
            }
            v.setPadding(in.getSystemWindowInsetLeft(), in.getSystemWindowInsetTop(),
                    in.getSystemWindowInsetRight(), in.getSystemWindowInsetBottom());
            return in.consumeSystemWindowInsets();
        });

        if (!booted) {
            booted = true;
            startBoot();
        } else {
            render(true);
        }
    }

    @Override
    public void onBackPressed() {
        if (booting) {
            finishBoot();
        } else if (!stack.isEmpty()) {
            screen = stack.pop();
            render(true);
        } else {
            super.onBackPressed();
        }
    }

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!booting) {
                if (!screen.startsWith("help:") && !screen.equals("themes")) render(false);
                renderFooter();
            }
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onResume() {
        super.onResume();
        ScanService.pruneOld(this);
        store.addListener(this);
        if (!booting) render(false);      // also restarts the finder's beeping
        handler.removeCallbacks(tick);
        handler.postDelayed(tick, 1000);
        if (prefs.getBoolean(KEY_UPD_AUTO, true)
                && System.currentTimeMillis() - prefs.getLong(KEY_UPD_LAST, 0) > UPD_EVERY) checkForUpdates(false);
        if (installPending && dlState == DL_READY) {
            if (getPackageManager().canRequestPackageInstalls()) installUpdate();
            else {
                installPending = false;
                showMessage("Installing isn't allowed yet. Tap Install to try again.", ALERT);
            }
        }
        if (dlState == DL_IDLE && updateVersion().isEmpty()) clearUpdateFiles();   // tidy up after updating
    }

    @Override
    protected void onPause() {
        store.save(this, true);
        store.removeListener(this);
        handler.removeCallbacks(tick);
        handler.removeCallbacks(beepLoop);
        if (tone != null) {
            tone.release();
            tone = null;
        }
        super.onPause();
    }

    /** Scanner results arrive many times a second; redraw at most every 0.7 s. */
    @Override
    public void onStoreChanged() {
        if (booting || renderQueued) return;
        if (!(screen.equals("main") || screen.startsWith("list:") || screen.startsWith("dev:") || screen.equals("cats")
                || screen.equals("mine") || screen.startsWith("find:") || screen.equals("follow")
                || screen.startsWith("ssid:") || screen.equals("health") || screen.equals("radar"))) return;
        renderQueued = true;
        handler.postDelayed(() -> {
            renderQueued = false;
            if (!booting) render(false);
        }, screen.startsWith("find:") ? 250 : 700);
    }

    // ================================================================ navigation and drawing

    private void go(String s) {
        stack.push(screen);
        screen = s;
        render(true);
    }

    private void render(boolean toTop) {
        List<TermView.Row> rows = new ArrayList<>();
        List<TermView.Img> imgs = new ArrayList<>();
        if (screen.equals("main")) buildMain(rows, imgs);
        else if (screen.startsWith("list:")) buildList(rows, imgs, screen.substring(5));
        else if (screen.startsWith("dev:")) buildDevice(rows, imgs, screen.substring(4));
        else if (screen.equals("watch")) buildWatchlist(rows, imgs);
        else if (screen.equals("cats")) buildCategories(rows, imgs);
        else if (screen.equals("rules")) buildRules(rows, imgs);
        else if (screen.equals("builtin")) buildBuiltIn(rows, imgs);
        else if (screen.equals("rule")) buildRuleEditor(rows, imgs);
        else if (screen.equals("update")) buildUpdate(rows, imgs);
        else if (screen.equals("mine")) buildMine(rows, imgs);
        else if (screen.equals("atakcats")) buildAtakCats(rows, imgs);
        else if (screen.startsWith("find:")) buildFinder(rows, imgs, screen.substring(5));
        else if (screen.equals("follow")) buildFollowing(rows, imgs);
        else if (screen.startsWith("ssid:")) buildSsid(rows, imgs, screen.substring(5));
        else if (screen.equals("health")) buildHealth(rows, imgs);
        else if (screen.equals("radar")) buildRadar(rows, imgs);
        else if (screen.equals("mutes")) buildMutes(rows, imgs);
        else if (screen.equals("base")) buildBaselines(rows, imgs);
        else if (screen.startsWith("pickcat:")) buildPickCategory(rows, imgs, screen.substring(8));
        else if (screen.equals("themes")) buildThemes(rows, imgs);
        else if (screen.equals("check")) buildCheck(rows, imgs);
        else if (screen.startsWith("help:")) buildHelp(rows, imgs, screen.substring(5));
        else buildMain(rows, imgs);
        body.setTheme(theme, crt);
        body.setMinRows(0);
        body.setContent(rows, imgs);
        boolean onRadar = screen.equals("radar");
        radar.setVisibility(onRadar ? View.VISIBLE : View.GONE);
        below.setVisibility(onRadar ? View.VISIBLE : View.GONE);
        if (onRadar && store.scanning) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            handler.removeCallbacks(beepLoop);
        } else if (screen.startsWith("find:")) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            handler.removeCallbacks(beepLoop);
            handler.post(beepLoop);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            handler.removeCallbacks(beepLoop);
        }
        if (toTop) scroll.scrollTo(0, 0);
        renderFooter();
    }

    private void renderFooter() {
        List<TermView.Row> f = new ArrayList<>();
        if (!message.isEmpty() && System.currentTimeMillis() < messageUntil) {
            for (String line : wrap(message, COLS - 2)) f.add(center(line, messageTok, true));
        } else {
            message = "";
            f.add(new TermView.Row());
        }
        String hint;
        if (booting) hint = "TAP TO SKIP";
        else if (screen.equals("main")) hint = "TAP AN ITEM    BACK = EXIT";
        else hint = "TAP AN ITEM    [ BACK = MENU ]";
        TermView.Row h = center(hint, DIM, true);
        if (!booting && !screen.equals("main")) {
            h.tap = col -> onBackPressed();
            h.pressTok = DIM;
        } else {
            h.noPress();
        }
        f.add(h);
        footer.setTheme(theme, false);
        footer.setContent(f, null);
    }

    private void showMessage(String text, int tok) {
        message = text;
        messageTok = tok;
        messageUntil = System.currentTimeMillis() + 6000;
        renderFooter();
        handler.postDelayed(this::renderFooter, 6100);
    }

    // ================================================================ main menu

    /** 4-wide block letters in the Go Bag Command / APRS2TAK banner style. */
    private static final String[][] BANNER = {
            {"P", "███ ", "█  █", "███ ", "█   ", "█   "},
            {"O", " ██ ", "█  █", "█  █", "█  █", " ██ "},
            {"C", " ███", "█   ", "█   ", "█   ", " ███"},
            {"K", "█  █", "█ █ ", "██  ", "█ █ ", "█  █"},
            {"E", "████", "█   ", "███ ", "█   ", "████"},
            {"T", "████", " ██ ", " ██ ", " ██ ", " ██ "},
            {"R", "███ ", "█  █", "███ ", "█ █ ", "█  █"},
            {"N", "█  █", "██ █", "█ ██", "█  █", "█  █"},
            {"0", " ██ ", "█  █", "█  █", "█  █", " ██ "},
            {"1", " █  ", "██  ", " █  ", " █  ", "███ "},
            {"2", "███ ", "   █", " ██ ", "█   ", "████"},
            {"3", "███ ", "   █", " ██ ", "   █", "███ "},
            {"4", "█  █", "█  █", "████", "   █", "   █"},
            {"5", "████", "█   ", "███ ", "   █", "███ "},
            {"6", " ██ ", "█   ", "███ ", "█  █", " ██ "},
            {"7", "████", "   █", "  █ ", " █  ", " █  "},
            {"8", " ██ ", "█  █", " ██ ", "█  █", " ██ "},
            {"9", " ██ ", "█  █", " ███", "   █", " ██ "},
            {"-", "    ", "    ", "███ ", "    ", "    "},
    };

    private static String glyph(char c, int row) {
        for (String[] g : BANNER) if (g[0].charAt(0) == c) return g[row + 1];
        return "    ";
    }

    private void banner(List<TermView.Row> rows, String word) {
        int[] toks = {LOGO0, LOGO1, LOGO2, LOGO3, LOGO4};
        for (int i = 0; i < 5; i++) {
            StringBuilder sb = new StringBuilder();
            for (int k = 0; k < word.length(); k++) {
                if (k > 0) sb.append(' ');
                sb.append(glyph(word.charAt(k), i));
            }
            String line = sb.toString();
            int pad = Math.max(0, (COLS - line.length()) / 2);
            rows.add(new TermView.Row().add(spaces(pad), SEC0).add(line, toks[i]));
        }
    }

    private void buildMain(List<TermView.Row> rows, List<TermView.Img> imgs) {
        boolean run = store.scanning;
        List<Device> all = store.snapshot();
        long now = System.currentTimeMillis();
        int wifi = 0, ble = 0, wifiNow = 0, bleNow = 0, hits = 0, inWin = 0;
        int emv = 0;
        boolean emvCam = false, emvRouter = false, emvSure = false;
        for (Device d : all) {
            boolean fresh = now - d.lastSeen <= STALE_MS;
            if (inView(d, now)) inWin++;
            if (fresh && d.cats.contains("Emergency vehicles")) {
                emv++;
                for (String sg : d.sigs) {
                    if (sg.startsWith("Vehicle router") || sg.startsWith("Cradlepoint S700")) emvRouter = true;
                    else if (sg.startsWith("Axon") || sg.contains("video") || sg.contains("body cam")) emvCam = true;
                }
                if (d.tags.contains("cp-s700") || d.linkKey != null) emvSure = true;
            }
            if (d.type == Device.WIFI) { wifi++; if (fresh) wifiNow++; }
            else { ble++; if (fresh) bleNow++; }
            if (d.watchMatch != null && !Watchlist.isSilenced(d) && !MyDevices.isMine(d.key)) hits++;
        }

        rows.add(new TermView.Row());
        imgs.add(new TermView.Img(Logos.badge(theme), 1, 1, 12, 6));
        rows.add(indent(14).add(" POCKETRECON ", HOT, true, true));
        rows.add(indent(14).add("Wi-Fi & Bluetooth scanner", SUB));
        rows.add(indent(14).add(utcClock(), HOT));
        rows.add(indent(14).add(localClock(), SUB));
        rows.add(modeLine(indent(14), 30));
        rows.add(new TermView.Row());
        rows.add(new TermView.Row());
        banner(rows, "POCKET");
        rows.add(new TermView.Row());
        banner(rows, "RECON");
        rows.add(center("═══ by Hamer Radio Labs ═══", SUB, true));
        rows.add(new TermView.Row());

        String upd = updateVersion();
        if (!upd.isEmpty() && !upd.equals(prefs.getString(KEY_UPD_SKIP, ""))) {
            TermView.Row ur = center("► UPDATE v" + upd + " READY · TAP ◄", ALERT, true);
            ur.tap = c -> go("update");
            ur.pressTok = SEC0;
            rows.add(ur);
            rows.add(new TermView.Row());
        }

        // latest alert banner: until it's looked at or dismissed, for 15 minutes at most
        if (store.lastAlert != null && store.lastAlertTime > seenAlertTime
                && System.currentTimeMillis() - store.lastAlertTime < ALERT_BANNER_MS) {
            String kind = store.lastAlertKind == null ? "watch" : store.lastAlertKind;
            String head;
            switch (kind) {
                case "follow": head = "FOLLOWING ALERT"; break;
                case "tracker": head = "TRACKER ALERT"; break;
                case "drone": head = "DRONE ALERT"; break;
                case "quiet": head = "GONE QUIET"; break;
                default: head = "WATCH HIT"; break;
            }
            TermView.Row ar = center("► " + head + " · TAP TO VIEW ◄", ALERT, true);
            ar.tap = c -> { markAlertSeen(); openAlert(); };
            ar.pressTok = SEC0;
            rows.add(ar);
            for (String l : wrap(store.lastAlert, COLS - 4)) rows.add(center(l, ALERT, false));
            TermView.Row dr = center("[ DISMISS ]", SUB, true);
            dr.tap = c -> { markAlertSeen(); render(false); };
            dr.pressTok = SEC0;
            rows.add(dr);
            rows.add(new TermView.Row());
        }

        // STATUS panel
        List<TermView.Row> st = new ArrayList<>();
        st.add(label("SCANNER").add(run ? "[RUNNING]" : "[OFF]", run ? HOT : DIM));
        st.add(label("WI-FI").add(wifi + " heard", SEC0, false).add("  ·  " + wifiNow + " now", wifiNow > 0 ? STN : DIM, false));
        if (run && !store.wifiNote.isEmpty()) for (String l : wrap(store.wifiNote, W - 10)) st.add(label("").add(l, ALERT));
        st.add(label("BLUETOOTH").add(ble + " heard", SEC0, false).add("  ·  " + bleNow + " now", bleNow > 0 ? STN : DIM, false));
        if (run && !store.bleNote.isEmpty()) for (String l : wrap(store.bleNote, W - 10)) st.add(label("").add(l, ALERT));
        int entries = Watchlist.entries().size();
        if (entries == 0) st.add(label("WATCH").add("no entries", DIM));
        else st.add(label("WATCH").add(entries + (entries == 1 ? " entry" : " entries"), SEC0, false)
                .add("  ·  " + hits + (hits == 1 ? " hit" : " hits"), hits > 0 ? ALERT : DIM, hits > 0));
        if (store.lastAlert != null) {
            st.add(label("LAST HIT").add(ago(store.lastAlertTime) + " ago", ALERT, false));
        }
        String oui = OuiLookup.state();
        boolean ouiOk = oui.endsWith("vendors");
        st.add(label("VENDORS").add(fit(oui, W - 10), ouiOk ? SEC0 : DIM, false));
        st.add(label("FILTER").add(fit(filterSummary(), W - 10), catMode() == 0 ? DIM : HOT, catMode() != 0));
        long fixAge = System.currentTimeMillis() - store.phoneFixTime;
        String gps = store.hasFix() ? String.format(Locale.US, "fix ±%d m · %s old", Math.round(store.phoneAcc), shortAge(fixAge))
                : !store.gpsNote.isEmpty() ? store.gpsNote
                : !run ? "off"
                : store.phoneFixTime > 0 ? "no fix for " + shortAge(fixAge)
                : "waiting for a fix";
        st.add(label("GPS").add(fit(gps, W - 10), store.hasFix() ? STN : run ? ALERT : DIM, false));
        String at = atakStatus();
        st.add(label("ATAK").add(fit(at, W - 10), at.equals("ATAK connected") ? STN : at.equals("off") ? DIM : at.startsWith("error") ? ALERT : SUB, false));
        String em = emv == 0 ? "none nearby"
                : emvCam && emvRouter ? "body cam + vehicle router: likely"
                : emvSure ? "vehicle router, two signs: likely"
                : emv + (emv == 1 ? " device" : " devices") + " (best guess)";
        boolean emvLikely = (emvCam && emvRouter) || emvSure;
        st.add(label("EMERGENCY").add(fit(em, W - 10), emv == 0 ? DIM : emvLikely ? ALERT : HOT, emv > 0));
        int drones = 0;
        double nearest = Double.MAX_VALUE;
        boolean droneEmerg = false;
        for (Device d : all) {
            if (d.rid == null || now - d.lastSeen > STALE_MS) continue;
            drones++;
            if (d.rid.emergency()) droneEmerg = true;
            if (d.rid.hasPos() && store.hasFix())
                nearest = Math.min(nearest, ScanService.distM(store.phoneLat, store.phoneLon, d.rid.lat, d.rid.lon));
        }
        String dr = drones == 0 ? "none heard"
                : drones + (drones == 1 ? " drone" : " drones") + (droneEmerg ? " · EMERGENCY"
                : nearest < Double.MAX_VALUE ? " · nearest " + RemoteId.dist(nearest) : "");
        double rangeM = ScanService.DRONE_RANGE_M[ScanService.droneRange(prefs)];
        boolean droneClose = droneEmerg || (rangeM > 0 && nearest <= rangeM);
        st.add(label("DRONES").add(fit(dr, W - 10), drones == 0 ? DIM : droneClose ? ALERT : HOT, drones > 0));
        int tails = followingCount();
        st.add(label("FOLLOWING").add(tails == 0 ? "none" : tails + " following you",
                tails > 0 ? ALERT : DIM, tails > 0));
        String bl = Baselines.learning() != null ? "learning " + Baselines.learning()
                : Baselines.anyOn() ? Baselines.onCount() + " on" + (newOnly() ? " · new only" : "") : "off";
        st.add(label("BASELINE").add(fit(bl, W - 10), Baselines.learning() != null ? ALERT : Baselines.anyOn() ? HOT : DIM, false));
        st.add(label("SESSION").add(fit(store.sessionName.isEmpty() ? "unnamed" : store.sessionName, W - 10),
                store.sessionName.isEmpty() ? DIM : SEC0, false));
        panel(rows, "STATUS", SEC0, st);

        int sS = HrlTheme.sec(0), sA = HrlTheme.sec(1), sW = HrlTheme.sec(2), sB = HrlTheme.sec(3), sK = HrlTheme.sec(4),
                sL = HrlTheme.sec(5), sC = HrlTheme.sec(6), sH = HrlTheme.sec(7);

        // [S] SCAN
        List<TermView.Row> sc = new ArrayList<>();
        sc.add(item(sS, 1, "Scanner", SEC0, run ? "[RUNNING]" : "[OFF]", run ? HOT : DIM, c -> toggleScan()));
        sc.add(item(sS, 2, "Live list", SEC0, "[" + inWin + "]", HOT, c -> go("list:all")));
        sc.add(item(sS, 3, "Wi-Fi only", SEC0, "[" + (viewIndex() == 0 ? wifiNow : wifi) + "]", HOT, c -> go("list:wifi")));
        sc.add(item(sS, 4, "Bluetooth only", SEC0, "[" + (viewIndex() == 0 ? bleNow : ble) + "]", HOT, c -> go("list:ble")));
        sc.add(item(sS, 5, "My devices", SEC0, "[" + MyDevices.count() + "]", HOT, c -> go("mine")));
        sc.add(item(sS, 6, "Following", SEC0, "[" + tails + "]", tails > 0 ? ALERT : HOT, c -> go("follow")));
        sc.add(item(sS, 7, "Clear list", SEC0, null, HOT, c -> clearList()));
        String hs = Health.status(ScanService.wifiIntervalNow);
        sc.add(item(sS, 8, "Scan health", SEC0, "[" + hs + "]",
                hs.equals(Health.HEALTHY) ? HOT : hs.equals(Health.STOPPED) ? DIM : ALERT, c -> go("health")));
        sc.add(item(sS, 9, "Radar", SEC0, "[" + (run ? "SWEEPING" : "OFF") + "]", run ? HOT : DIM, c -> {
            picked = new ArrayList<>();
            go("radar");
        }));
        section(rows, sS, 'S', "SCAN", sc);

        // [A] ATAK
        boolean atakOn = prefs.getBoolean(ScanService.KEY_ATAK, false);
        List<TermView.Row> ak = new ArrayList<>();
        ak.add(item(sA, 1, "Send to ATAK", SEC0, atakOn ? "[ON]" : "[OFF]", atakOn ? HOT : DIM, c -> toggleAtak()));
        java.util.Set<String> autoCats = prefs.getStringSet(ScanService.KEY_ATAK_CATS, new java.util.HashSet<>());
        ak.add(item(sA, 2, "Auto-send categories", SEC0, "[" + autoCats.size() + "]", autoCats.isEmpty() ? DIM : HOT,
                c -> go("atakcats")));
        boolean takDrones = prefs.getBoolean(ScanService.KEY_ATAK_DRONES, true);
        ak.add(item(sA, 3, "Drones on the map", SEC0, takDrones ? "[ON]" : "[OFF]", takDrones ? HOT : DIM, c -> {
            prefs.edit().putBoolean(ScanService.KEY_ATAK_DRONES, !prefs.getBoolean(ScanService.KEY_ATAK_DRONES, true)).apply();
            render(false);
        }));
        ak.add(item(sA, 4, "How to connect ATAK", SEC0, null, HOT, c -> go("help:atak")));
        section(rows, sA, 'A', "ATAK", ak);

        // [W] WATCHLIST
        List<TermView.Row> wl = new ArrayList<>();
        wl.add(item(sW, 1, "Watchlist", SEC0, "[" + entries + "]", HOT, c -> go("watch")));
        wl.add(item(sW, 2, "Watch hits", SEC0, "[" + hits + "]", hits > 0 ? ALERT : HOT, c -> {
            markAlertSeen();
            go("list:watch");
        }));
        wl.add(item(sW, 3, "Add entry", SEC0, null, HOT, c -> addWatchEntry()));
        int muted = Watchlist.mutedCount();
        wl.add(item(sW, 4, "Unmute all", SEC0, "[" + muted + "]", muted > 0 ? HOT : DIM, c -> unmuteAll()));
        int mrules = Watchlist.muteRules().size();
        wl.add(item(sW, 5, "Mute rules", SEC0, "[" + mrules + "]", mrules > 0 ? HOT : DIM, c -> go("mutes")));
        section(rows, sW, 'W', "WATCHLIST", wl);

        // [B] BASELINE
        String lrn = Baselines.learning();
        boolean no = prefs.getBoolean(KEY_NEWONLY, false);
        List<TermView.Row> bs = new ArrayList<>();
        bs.add(item(sB, 1, "Baselines", SEC0, "[" + Baselines.onCount() + " ON]", HOT, c -> go("base")));
        bs.add(item(sB, 2, lrn != null ? "Stop learning" : "Learn this place", SEC0, lrn != null ? "[LEARNING]" : null,
                lrn != null ? ALERT : HOT, c -> learnHere()));
        bs.add(item(sB, 3, "Lists show", SEC0, no ? "NEW ONLY" : "EVERYTHING", no ? HOT : DIM, c -> {
            prefs.edit().putBoolean(KEY_NEWONLY, !prefs.getBoolean(KEY_NEWONLY, false)).apply();
            render(false);
        }));
        section(rows, sB, 'B', "BASELINE", bs);

        // [K] CATEGORIES
        List<TermView.Row> ks = new ArrayList<>();
        int mode = catMode();
        ks.add(item(sK, 1, "Category filter", SEC0, CATMODES[mode], mode == 0 ? DIM : HOT, c -> go("cats")));
        int mine = Signatures.custom().size();
        ks.add(item(sK, 2, "My rules", SEC0, "[" + mine + "]", HOT, c -> go("rules")));
        ks.add(item(sK, 3, "New rule", SEC0, null, HOT, c -> newRule(null)));
        ks.add(item(sK, 4, "Built-in rules", SEC0, "[" + Signatures.builtIn().size() + "]", HOT, c -> go("builtin")));
        section(rows, sK, 'K', "CATEGORIES", ks);

        // [L] LOGS
        List<TermView.Row> lg = new ArrayList<>();
        lg.add(item(sL, 1, "Session", SEC0, fit(store.sessionName.isEmpty() ? "unnamed" : store.sessionName, 16),
                store.sessionName.isEmpty() ? DIM : SUB, c -> textDialog("SESSION NAME",
                        "Names the files you export, e.g. \"Drive to work\". Doesn't clear the list.", store.sessionName, false, v -> {
                            store.sessionName = v;
                            prefs.edit().putString(KEY_SESSION, v).apply();
                            render(false);
                            return true;
                        })));
        lg.add(item(sL, 2, "New session", SEC0, null, HOT, c -> newSession()));
        lg.add(item(sL, 3, "Export CSV", SEC0, "[SHEET]", SUB, c -> export("csv")));
        lg.add(item(sL, 4, "Export JSON", SEC0, "[DATA]", SUB, c -> export("json")));
        lg.add(item(sL, 5, "Export KML", SEC0, "[MAP]", SUB, c -> export("kml")));
        lg.add(item(sL, 6, "Export all three", SEC0, null, HOT, c -> export("all")));
        lg.add(item(sL, 7, "Session report", SEC0, "[TEXT]", SUB, c -> sessionReport(false)));
        lg.add(item(sL, 8, "Share for an AI summary", SEC0, null, HOT, c -> sessionReport(true)));
        section(rows, sL, 'L', "LOGS", lg);

        // [C] CONFIG
        boolean batOk = batteryOk();
        boolean notifOk = notificationsOn();
        int sort = sortIndex();
        List<TermView.Row> cf = new ArrayList<>();
        cf.add(item(sC, 1, "Sort lists by", SEC0, SORTS[sort], SUB, c -> cycleSort()));
        cf.add(item(sC, 2, "Color theme", SEC0, theme.name, SUB, c -> go("themes")));
        cf.add(item(sC, 3, "CRT scan lines", SEC0, crt ? "[ON]" : "[OFF]", crt ? HOT : DIM, c -> toggleCrt()));
        cf.add(item(sC, 4, "Battery", SEC0, batOk ? "[OK]" : "[FIX]", batOk ? HOT : ALERT, c -> fixBattery()));
        cf.add(item(sC, 5, "Notifications", SEC0, notifOk ? "[OK]" : "[FIX]", notifOk ? HOT : ALERT, c -> fixNotifications()));
        cf.add(item(sC, 6, "Scan preset", SEC0, ScanService.PRESETS[preset()], SUB, c -> cyclePreset()));
        boolean fa = prefs.getBoolean(ScanService.KEY_FOLLOW_ALERTS, true);
        cf.add(item(sC, 7, "Following alerts", SEC0, fa ? "[ON]" : "[OFF]", fa ? HOT : DIM, c -> {
            prefs.edit().putBoolean(ScanService.KEY_FOLLOW_ALERTS, !prefs.getBoolean(ScanService.KEY_FOLLOW_ALERTS, true)).apply();
            render(false);
        }));
        boolean ta = prefs.getBoolean(ScanService.KEY_TRACKER_ALERTS, true);
        cf.add(item(sC, 8, "Tracker alerts", SEC0, ta ? "[ON]" : "[OFF]", ta ? HOT : ALERT, c -> {
            prefs.edit().putBoolean(ScanService.KEY_TRACKER_ALERTS, !prefs.getBoolean(ScanService.KEY_TRACKER_ALERTS, true)).apply();
            render(false);
        }));
        int fg = prefs.getInt(ScanService.KEY_FORGET, 0);
        if (fg < 0 || fg >= ScanService.FORGET_NAMES.length) fg = 0;
        cf.add(item(sC, 9, "Forget after", SEC0, ScanService.FORGET_NAMES[fg], SUB, c -> {
            int n = (prefs.getInt(ScanService.KEY_FORGET, 0) + 1) % ScanService.FORGET_NAMES.length;
            prefs.edit().putInt(ScanService.KEY_FORGET, n).apply();
            int gone = ScanService.pruneOld(this);
            render(false);
            showMessage(n == 3 ? "Devices stay until you clear the list"
                    : "Devices not heard for " + ScanService.FORGET_NAMES[n].toLowerCase(Locale.US) + " drop off"
                    + (gone > 0 ? " (" + gone + " removed)" : ""), HOT);
        }));
        String uv = updateVersion();
        cf.add(item(sC, 10, "Updates", SEC0, updChecking ? "[CHECKING]" : uv.isEmpty() ? "[CHECK]" : "[v" + uv + " NEW]",
                uv.isEmpty() ? DIM : ALERT, c -> { if (updateVersion().isEmpty()) checkForUpdates(true); else go("update"); }));
        boolean ua = prefs.getBoolean(KEY_UPD_AUTO, true);
        cf.add(item(sC, 11, "Auto update check", SEC0, ua ? "[DAILY]" : "[OFF]", ua ? HOT : DIM, c -> {
            prefs.edit().putBoolean(KEY_UPD_AUTO, !prefs.getBoolean(KEY_UPD_AUTO, true)).apply();
            render(false);
        }));
        int dri = ScanService.droneRange(prefs);
        cf.add(item(sC, 12, "Drone alerts", SEC0, "[" + ScanService.DRONE_RANGE_NAMES[dri] + "]", dri == 0 ? DIM : HOT, c -> {
            int n = (ScanService.droneRange(prefs) + 1) % ScanService.DRONE_RANGE_NAMES.length;
            prefs.edit().putInt(ScanService.KEY_DRONE_RANGE, n).apply();
            render(false);
            showMessage(n == 0 ? "Drone alerts off" : "Alerts for drones within "
                    + ScanService.DRONE_RANGE_NAMES[n].toLowerCase(Locale.US) + ", and any emergency", HOT);
        }));
        boolean sf = safe();
        cf.add(item(sC, 13, "Safe mode (hide names)", SEC0, sf ? "[ON]" : "[OFF]", sf ? ALERT : DIM, c -> {
            prefs.edit().putBoolean(KEY_SAFE, !safe()).apply();
            render(false);
            showMessage(safe() ? "Safe mode on: names and addresses are hidden on screen and in exports"
                    : "Safe mode off", HOT);
        }));
        section(rows, sC, 'C', "CONFIG", cf);

        // [H] HELP
        List<TermView.Row> hl = new ArrayList<>();
        for (int i = 0; i < HelpText.IDS.length; i++) {
            final String id = HelpText.IDS[i];
            hl.add(item(sH, i + 1, HelpText.MENU[i], SEC0, null, HOT,
                    c -> go(id.equals("check") ? "check" : "help:" + id)));
        }
        section(rows, sH, 'H', "HELP", hl);
        rows.add(new TermView.Row());
    }

    // ================================================================ tool pages

    private void pageHeader(List<TermView.Row> rows, List<TermView.Img> imgs, String title, String desc) {
        rows.add(new TermView.Row());
        imgs.add(new TermView.Img(Logos.badge(theme), 1, 1, 8, 4));
        rows.add(indent(10).add(" " + title + " ", HOT, true, true));
        rows.add(indent(10).add(fit(desc, COLS - 10), SUB));
        rows.add(indent(10).add(utcClock(), HOT));
        rows.add(modeLine(indent(10), COLS - 10));
        rows.add(new TermView.Row());
    }

    // ---------------------------------------------------------------- safe mode

    private boolean safe() { return prefs.getBoolean(KEY_SAFE, false); }

    /** A short stable tag for a device, so hidden rows can still be told apart. */
    private static String tag(String key) {
        return String.format(Locale.US, "%04X", key.hashCode() & 0xFFFF);
    }

    /** The name to show: the real one, or a stand-in in Safe mode. */
    private String sName(Device d, String shown) {
        if (!safe()) return shown;
        return (d.type == Device.WIFI ? "Wi-Fi #" : "Bluetooth #") + tag(d.key);
    }

    /** The address to show: in Safe mode only the maker prefix stays. */
    private String sAddr(String a) {
        if (!safe() || a == null || a.length() < 8) return a;
        return a.substring(0, 8) + ":••:••:••";
    }

    /** A Wi-Fi network name to show. */
    private String sSsid(String name) {
        return safe() ? "Network #" + tag(name) : name;
    }

    /** "RX ONLY  ·  [ SCANNING ]  v0.1" — the state always shows, the version only if it fits. */
    private TermView.Row modeLine(TermView.Row r, int width) {
        boolean run = store.scanning;
        String badge = run ? " SCANNING " : " IDLE ";
        String ver = "  v" + versionName();
        String head = safe() ? "SAFE MODE  ·  " : "RX ONLY  ·  ";
        if (head.length() + badge.length() + ver.length() > width) head = safe() ? "SAFE MODE · " : "RX ONLY · ";
        if (head.length() + badge.length() > width) head = "";
        r.add(head, SUB).add(badge, run ? STN : DIM, true, true);
        if (head.length() + badge.length() + ver.length() <= width) r.add(ver, DIM);
        return r;
    }

    private void markAlertSeen() {
        seenAlertTime = store.lastAlertTime;
        prefs.edit().putLong(KEY_SEEN_ALERT, seenAlertTime).apply();
    }

    /** Opens the page that goes with the latest alert. */
    private void openAlert() {
        String kind = store.lastAlertKind == null ? "watch" : store.lastAlertKind;
        String key = store.lastAlertKey;
        boolean have = key != null && findDevice(key) != null;
        switch (kind) {
            case "follow": go("follow"); break;
            case "tracker": go(have ? "dev:" + key : "follow"); break;
            case "drone": go(have ? "dev:" + key : "list:all"); break;
            case "quiet": go("mine"); break;
            default: go("list:watch"); break;
        }
    }

    /** Cuts a row down to n characters, so nothing spills past the frame. */
    private static TermView.Row clip(TermView.Row c, int n) {
        if (c.length() <= n) return c;
        TermView.Row r = new TermView.Row();
        int left = n;
        for (TermView.Span sp : c.spans) {
            if (left <= 0) break;
            String t = sp.text.length() <= left ? sp.text : sp.text.substring(0, Math.max(0, left - 1)) + "…";
            r.spans.add(new TermView.Span(t, sp.tok, sp.bold, sp.inv, sp.rgb));
            left -= t.length();
        }
        r.tap = c.tap;
        r.pressFrom = c.pressFrom;
        r.pressTo = c.pressTo;
        r.pressTok = c.pressTok;
        return r;
    }

    /** Wraps content rows (each at most W wide) in the double-line HRL frame. */
    private void frame(List<TermView.Row> rows, List<TermView.Row> content) {
        rows.add(new TermView.Row().add("╔═╡", FRAME).add(" HRL ", HOT, true, true).add("╞", FRAME)
                .add("▰", LOGO3).add("▰", LOGO2).add("▰", LOGO1).add(rep('═', COLS - 13) + "╗", FRAME));
        for (TermView.Row c0 : content) {
            TermView.Row c = clip(c0, W);
            TermView.Row r = new TermView.Row().add("║ ", FRAME);
            r.spans.addAll(c.spans);
            r.add(spaces(Math.max(0, COLS - 3 - c.length())), FRAME).add("║", FRAME);
            r.tap = c.tap;
            r.pressTok = c.pressTok;
            if (c.pressTo == 0) r.noPress();
            else {
                r.pressFrom = 1;
                r.pressTo = COLS - 1;
            }
            rows.add(r);
        }
        rows.add(new TermView.Row().add("╚" + rep('═', COLS - 2) + "╝", FRAME));
        rows.add(new TermView.Row());
    }

    private TermView.Row button(String label, int tok, Runnable action) {
        TermView.Row r = new TermView.Row().add(" ► ", HOT).add("[ " + fit(label, W - 8) + " ]", tok);
        r.tap = c -> action.run();
        r.pressTok = SEC0;
        return r;
    }

    // ---------------------------------------------------------------- device lists

    private int sortIndex() {
        int s = prefs.getInt(KEY_SORT, 0);
        return s >= 0 && s < SORTS.length ? s : 0;
    }

    private int viewIndex() {
        int v = prefs.getInt(KEY_VIEW, 0);
        return v >= 0 && v < VIEW_MS.length ? v : 0;
    }

    /** Heard within the list's time window (default: the last 2 minutes). */
    private boolean inView(Device d, long now) {
        return now - d.lastSeen <= VIEW_MS[viewIndex()];
    }

    private void cycleView() {
        int v = (viewIndex() + 1) % VIEW_MS.length;
        prefs.edit().putInt(KEY_VIEW, v).apply();
        render(false);
        showMessage("Lists show " + VIEW_NAMES[v].toLowerCase(Locale.US), HOT);
    }

    private List<Device> filtered(String which) {
        long now = System.currentTimeMillis();
        String q = find.toLowerCase(Locale.US);
        String qHex = q.replace(":", "").replace("-", "");
        List<Device> out = new ArrayList<>();
        for (Device d : store.snapshot()) {
            if (which.equals("wifi") && d.type != Device.WIFI) continue;
            if (which.equals("ble") && d.type != Device.BLE) continue;
            if (which.equals("watch") && d.watchMatch == null) continue;
            if (!which.equals("watch") && !inView(d, now)) continue;
            if (!which.equals("watch") && !passesCategoryFilter(d)) continue;
            if (!which.equals("watch") && newOnly() && !Baselines.isNew(d)) continue;
            if (!q.isEmpty()) {
                boolean hit = d.label().toLowerCase(Locale.US).contains(q)
                        || d.vendor.toLowerCase(Locale.US).contains(q)
                        || d.detail.toLowerCase(Locale.US).contains(q)
                        || (!qHex.isEmpty() && d.address.toLowerCase(Locale.US).replace(":", "").contains(qHex));
                if (!hit) continue;
            }
            out.add(d);
        }
        int sort = sortIndex();
        if (sort == 0) {
            Collections.sort(out, (a, b) -> {
                boolean sa = now - a.lastSeen > STALE_MS, sb = now - b.lastSeen > STALE_MS;
                if (sa != sb) return sa ? 1 : -1;               // fresh ones first
                if (!sa) return Integer.compare(b.rssi, a.rssi);  // then strongest
                return Long.compare(b.lastSeen, a.lastSeen);
            });
        } else if (sort == 1) {
            Collections.sort(out, (a, b) -> Long.compare(b.lastSeen, a.lastSeen));
        } else {
            Collections.sort(out, (a, b) -> a.label().compareToIgnoreCase(b.label()));
        }
        return out;
    }

    private void buildList(List<TermView.Row> rows, List<TermView.Img> imgs, String which) {
        String title = which.equals("wifi") ? "WI-FI" : which.equals("ble") ? "BLUETOOTH"
                : which.equals("watch") ? "WATCH HITS" : "LIVE LIST";
        List<Device> shown = filtered(which);
        boolean run = store.scanning;
        pageHeader(rows, imgs, title, shown.size() + " shown  ·  " + (run ? "scanning" : "scanner off")
                + (catMode() != 0 && !which.equals("watch") ? "  ·  filtered" : "")
                + (newOnly() && !which.equals("watch") ? "  ·  new only" : ""));

        List<TermView.Row> c = new ArrayList<>();
        c.add(new TermView.Row().noPress());
        c.add(button(run ? "Stop scanner" : "Start scanner", HOT, this::toggleScan));
        if (!which.equals("watch")) c.add(button("Show: " + VIEW_NAMES[viewIndex()], viewIndex() == 0 ? SEC0 : HOT, this::cycleView));
        c.add(button("Sort: " + SORTS[sortIndex()], SEC0, this::cycleSort));
        c.add(button("Find: " + (find.isEmpty() ? "everything" : find), find.isEmpty() ? SEC0 : HOT, this::editFind));
        if (!which.equals("watch")) {
            c.add(button("Categories: " + fit(filterSummary(), W - 22), catMode() == 0 ? SEC0 : HOT, () -> go("cats")));
        }
        final boolean showEmpty = prefs.getBoolean(KEY_LISTEMPTY, false);
        c.add(button("Empty sections: " + (showEmpty ? "SHOWN" : "HIDDEN"), showEmpty ? HOT : SEC0, () -> {
            prefs.edit().putBoolean(KEY_LISTEMPTY, !showEmpty).apply();
            render(false);
        }));
        final boolean gw = prefs.getBoolean(KEY_GROUPWIFI, true);
        c.add(button("Group Wi-Fi names: " + (gw ? "ON" : "OFF"), gw ? HOT : SEC0, () -> {
            prefs.edit().putBoolean(KEY_GROUPWIFI, !gw).apply();
            render(false);
        }));
        c.add(button("Expand all", SEC0, () -> setAllCollapsed(false)));
        c.add(button("Collapse all", SEC0, () -> setAllCollapsed(true)));
        c.add(new TermView.Row().noPress());

        if (shown.isEmpty()) {
            String why = which.equals("watch") ? "Nothing on the watchlist heard yet."
                    : !find.isEmpty() ? "Nothing matches \"" + find + "\"."
                    : run ? "Listening. Nothing heard yet." : "Nothing heard yet.";
            for (String l : wrap(why, W)) c.add(new TermView.Row().add(l, DIM).noPress());
            if (!run) c.add(new TermView.Row().add("Start the scanner to listen.", DIM).noPress());
        }
        if (!shown.isEmpty() || showEmpty) addGroupedRows(c, shown, showEmpty && !which.equals("watch"));
        c.add(new TermView.Row().noPress());
        frame(rows, c);
    }

    /** Wi-Fi radios in one section sharing a name (a mesh, a big building): name to radios, 2+ only. */
    private static java.util.HashMap<String, List<Device>> wifiFolds(List<Device> devs) {
        java.util.HashMap<String, List<Device>> m = new java.util.HashMap<>();
        for (Device d : devs) {
            if (d.type != Device.WIFI || d.name.isEmpty() || MyDevices.isMine(d.key)) continue;
            m.computeIfAbsent(d.name, k -> new ArrayList<>()).add(d);
        }
        m.values().removeIf(l -> l.size() < 2);
        return m;
    }

    /** One row for several access points with the same name. Tap to see them all. */
    private void addFoldRows(List<TermView.Row> out, String name, List<Device> aps) {
        long now = System.currentTimeMillis();
        Device best = aps.get(0);
        long newest = 0;
        boolean hit = false;
        java.util.HashSet<String> vendors = new java.util.HashSet<>();
        for (Device d : aps) {
            if (d.rssi > best.rssi) best = d;
            newest = Math.max(newest, d.lastSeen);
            if (d.watchMatch != null && !Watchlist.isSilenced(d)) hit = true;
            vendors.add(d.vendor);
        }
        boolean stale = now - newest > STALE_MS;
        TermView.Tap tap = col -> go("ssid:" + name);
        TermView.Row r1 = new TermView.Row()
                .add("W ", SEC0)
                .add(String.format(Locale.US, "%4d ", best.rssi), stale ? DIM : SUB, false)
                .add(meter(best.rssi), stale ? DIM : HOT)
                .add(" " + fit(sSsid(name) + " ×" + aps.size(), W - 13), hit ? ALERT : stale ? STN_OLD : STN, !stale);
        r1.tap = tap;
        r1.pressTok = SEC0;
        out.add(r1);
        String age = shortAge(now - newest);
        String l2 = "  " + aps.size() + " access points · tap to see them";
        TermView.Row r2 = new TermView.Row()
                .add(pad(fit(l2, W - age.length() - 1), W - age.length()), stale ? DIM : SEC0, false)
                .add(age, DIM, false);
        r2.tap = tap;
        r2.pressTok = SEC0;
        out.add(r2);
        String v = vendors.size() == 1 ? best.vendor : "mixed vendors";
        TermView.Row r3 = new TermView.Row().add("  " + fit(v.isEmpty() ? "vendor unknown" : v, W - 2), stale ? DIM : SUB, false);
        r3.tap = tap;
        r3.pressTok = SEC0;
        out.add(r3);
    }

    /** Every access point heard with one Wi-Fi name. */
    private void buildSsid(List<TermView.Row> rows, List<TermView.Img> imgs, String name) {
        long now = System.currentTimeMillis();
        List<Device> aps = new ArrayList<>();
        for (Device d : store.snapshot()) if (d.type == Device.WIFI && d.name.equals(name) && inView(d, now)) aps.add(d);
        Collections.sort(aps, (a, b) -> Integer.compare(b.rssi, a.rssi));
        pageHeader(rows, imgs, "WI-FI NAME", fit(sSsid(name), COLS - 10));
        List<TermView.Row> c = new ArrayList<>();
        c.add(new TermView.Row().noPress());
        c.add(new TermView.Row().add(aps.size() + (aps.size() == 1 ? " access point" : " access points")
                + " heard with this name", SUB, false).noPress());
        c.add(new TermView.Row().noPress());
        c.add(button("Watch this name", HOT, () -> addWatch(name)));
        c.add(new TermView.Row().noPress());
        for (Device d : aps) addDeviceRows(c, d);
        if (aps.isEmpty()) c.add(new TermView.Row().add("None heard in the list's time window.", DIM).noPress());
        c.add(new TermView.Row().noPress());
        frame(rows, c);
    }

    /** Three lines per device: signal + name / MAC address + age / longer name (vendor). */
    private void addDeviceRows(List<TermView.Row> out, Device d) {
        long now = System.currentTimeMillis();
        boolean stale = now - d.lastSeen > STALE_MS;
        boolean muted = Watchlist.isSilenced(d);
        boolean watched = d.watchMatch != null && !muted;
        boolean mine = MyDevices.isMine(d.key);
        if (mine) watched = false;
        int nameTok = watched ? ALERT : muted ? DIM : stale ? STN_OLD : mine ? HOT : STN;
        final String key = d.key;
        String shownName = mine ? "★ " + sName(d, MyDevices.nickname(d.key, d.label())) : sName(d, d.label());
        if ((d.following || d.trackerWithYou) && !mine) {
            shownName = "⚠ " + shownName;
            nameTok = ALERT;
        }

        String head = String.format(Locale.US, "%4d ", d.rssi);
        TermView.Row r1 = new TermView.Row()
                .add(d.type == Device.WIFI ? "W " : "B ", SEC0)
                .add(head, stale ? DIM : SUB, false)
                .add(meter(d.rssi), stale ? DIM : HOT)
                .add(" " + fit(shownName + (muted ? " (muted)" : ""), W - 13), nameTok, !stale);
        r1.tap = col -> go("dev:" + key);
        r1.pressTok = SEC0;
        out.add(r1);

        // line 2: MAC address, with how long ago on the right
        String age = (Baselines.isNew(d) && !mine ? "NEW " : "") + shortAge(now - d.lastSeen);
        String mac = "  " + sAddr(d.address) + (d.randomMac ? " (random)" : "");
        TermView.Row r2 = new TermView.Row()
                .add(pad(fit(mac, W - age.length() - 1), W - age.length()), stale ? DIM : SEC0, false)
                .add(age, DIM, false);
        r2.tap = col -> go("dev:" + key);
        r2.pressTok = SEC0;
        out.add(r2);

        // line 3: the longer name (vendor), or the device details when there's no vendor
        String longName = !d.vendor.isEmpty() ? d.vendor : !d.detail.isEmpty() ? d.detail : "vendor unknown";
        boolean known = !d.vendor.isEmpty() || !d.detail.isEmpty();
        int line3Tok = stale || !known ? DIM : SUB;
        if (d.rid != null) {
            longName = RemoteId.summary(d.rid, store);
            known = true;
            line3Tok = d.rid.emergency() ? ALERT : stale ? DIM : HOT;
        } else if (d.readings != null && !d.readings.isEmpty()) {
            String rd = readingsShort(d);
            if (!rd.isEmpty()) longName = rd + (longName.equals("vendor unknown") ? "" : " · " + longName);
            known = true;
        }
        if (d.trackerWithYou && !mine) {
            longName = "TRACKER WITH YOU · " + ((now - d.trackerSince) / 60_000) + " min";
            known = true;
        } else if (d.following && !mine) {
            longName = "following you · " + d.places.size() + " places · "
                    + String.format(Locale.US, "%.1f km", d.followSpanM / 1000);
            known = true;
        }
        if (!known) line3Tok = DIM;
        TermView.Row r3 = new TermView.Row()
                .add("  " + fit(longName, W - 2), line3Tok, false);
        r3.tap = col -> go("dev:" + key);
        r3.pressTok = SEC0;
        out.add(r3);
    }

    /** "72.5°F · 45% · 98%" style summary of a sensor's readings for the list. */
    private static String readingsShort(Device d) {
        StringBuilder b = new StringBuilder();
        String[] order = {"PRESSURE", "TEMP", "HUMIDITY", "DOOR", "WINDOW", "CONTACT", "MOTION", "WATER", "SMOKE", "CO2", "BATTERY"};
        int n = 0;
        for (String k : order) {
            String v = d.readings.get(k);
            if (v == null) continue;
            int p = v.indexOf(" (");
            if (p > 0 && !k.equals("BATTERY")) v = v.substring(0, p);
            if (k.equals("BATTERY")) v = "batt " + (p > 0 ? v.substring(0, p) : v);
            if (k.equals("PRESSURE") && d.readings.containsKey("WHEEL")) v = d.readings.get("WHEEL") + " " + v;
            if (b.length() > 0) b.append(" · ");
            b.append(v);
            if (++n == 3) break;
        }
        return b.toString();
    }

    private Device findDevice(String key) {
        for (Device d : store.snapshot()) if (d.key.equals(key)) return d;
        return null;
    }

    private void kv(List<TermView.Row> c, String k, String v, int tok) {
        List<String> lines = wrap(v, W - 10);
        for (int i = 0; i < lines.size(); i++) {
            c.add(label(i == 0 ? k : "").add(lines.get(i), tok, false).noPress());
        }
    }

    /** The Remote ID block on a drone's page. */
    private void droneRows(List<TermView.Row> c, RemoteId.Info r) {
        c.add(new TermView.Row().noPress());
        c.add(new TermView.Row().add("── REMOTE ID " + rep('─', W - 13), r.emergency() ? ALERT : SEC0).noPress());
        if (!r.uasId.isEmpty()) kv(c, "DRONE ID", r.uasId + (r.idType > 0 && r.idType < RemoteId.ID_TYPE.length
                ? "  (" + RemoteId.ID_TYPE[r.idType] + ")" : ""), STN);
        if (r.uaType >= 0) kv(c, "TYPE", r.typeText(), SEC0);
        kv(c, "STATUS", r.statusText(), r.emergency() ? ALERT : r.status == 2 ? HOT : SEC0);
        if (r.hasPos()) {
            kv(c, "POSITION", String.format(Locale.US, "%.5f, %.5f", r.lat, r.lon), SEC0);
            if (store.hasFix()) {
                double m = ScanService.distM(store.phoneLat, store.phoneLon, r.lat, r.lon);
                kv(c, "DISTANCE", RemoteId.dist(m) + " from you", HOT);
            }
            kv(c, "LAST FIX", ago(r.locAt) + " ago", SEC0);
        } else {
            kv(c, "POSITION", "not heard yet", DIM);
        }
        if (!Double.isNaN(r.height)) kv(c, "HEIGHT", RemoteId.feet(r.height) + " above takeoff", SEC0);
        if (!Double.isNaN(r.altGeo)) kv(c, "ALTITUDE", RemoteId.feet(r.altGeo) + " (GPS)", SEC0);
        else if (!Double.isNaN(r.altBaro)) kv(c, "ALTITUDE", RemoteId.feet(r.altBaro) + " (pressure)", SEC0);
        if (!Double.isNaN(r.speed)) kv(c, "SPEED", RemoteId.mph(r.speed)
                + (!Double.isNaN(r.dir) ? String.format(Locale.US, " heading %d° %s", Math.round(r.dir), RemoteId.compass(r.dir)) : ""), SEC0);
        if (!Double.isNaN(r.vspeed) && Math.abs(r.vspeed) >= 0.5)
            kv(c, "CLIMB", String.format(Locale.US, "%+.1f m/s", r.vspeed), SEC0);
        if (r.hasPilot()) {
            String kind = r.opLocType >= 0 && r.opLocType < RemoteId.OP_LOC.length ? RemoteId.OP_LOC[r.opLocType] : "pilot";
            String where = String.format(Locale.US, "%.5f, %.5f", r.opLat, r.opLon);
            if (store.hasFix()) where += "  (" + RemoteId.dist(ScanService.distM(store.phoneLat, store.phoneLon, r.opLat, r.opLon)) + " away)";
            kv(c, "PILOT", where + "  " + kind, HOT);
        }
        if (!r.operatorId.isEmpty()) kv(c, "OPERATOR", r.operatorId, SEC0);
        if (!r.selfId.isEmpty()) kv(c, "SAYS", r.selfId, SEC0);
        kv(c, "HEARD ON", r.viaWifi ? "Wi-Fi beacon" : "Bluetooth", DIM);
        c.add(new TermView.Row().noPress());
    }

    private void buildDevice(List<TermView.Row> rows, List<TermView.Img> imgs, String key) {
        final Device d = findDevice(key);
        if (d == null) {
            pageHeader(rows, imgs, "DEVICE", "No longer in the list");
            List<TermView.Row> c = new ArrayList<>();
            c.add(new TermView.Row().noPress());
            c.add(new TermView.Row().add("The list was cleared.", DIM).noPress());
            c.add(new TermView.Row().noPress());
            frame(rows, c);
            return;
        }
        long now = System.currentTimeMillis();
        boolean stale = now - d.lastSeen > STALE_MS;
        boolean muted = Watchlist.isMuted(d.key);
        final boolean mine = MyDevices.isMine(d.key);
        pageHeader(rows, imgs, d.type == Device.WIFI ? "WI-FI DEVICE" : "BLUETOOTH DEVICE",
                mine ? "★ " + sName(d, MyDevices.nickname(d.key, d.label())) : sName(d, d.label()));

        List<TermView.Row> c = new ArrayList<>();
        c.add(new TermView.Row().noPress());
        if (mine) kv(c, "MINE", "★ " + sName(d, MyDevices.nickname(d.key, d.label())) + "  (no alerts)", HOT);
        kv(c, "NAME", sName(d, d.label()), d.name.isEmpty() ? DIM : STN);
        kv(c, "ADDRESS", sAddr(d.address) + (d.randomMac ? "  (random)" : ""), SEC0);
        if (safe()) kv(c, "SAFE MODE", "names and addresses hidden", DIM);
        kv(c, "VENDOR", d.vendor.isEmpty() ? "unknown" : d.vendor, d.vendor.isEmpty() ? DIM : SEC0);
        if (!d.detail.isEmpty()) kv(c, "DETAILS", d.detail, SEC0);
        String fm = null;
        for (String t : d.tags) {
            if (!t.startsWith("findmy-") || t.split("-").length != 3) continue;
            String[] p3 = t.split("-");
            String kind = p3[1].equals("airtag") ? "AirTag" : p3[1].equals("accessory") ? "Find My tag (not Apple)"
                    : p3[1].equals("airpods") ? "AirPods" : "Apple device (phone, Mac, iPad)";
            fm = kind + " · " + (p3[2].equals("away") ? "AWAY from its owner" : "owner nearby");
        }
        if (fm != null) kv(c, "FIND MY", fm, fm.contains("AWAY") ? ALERT : SEC0);
        if (d.tags.contains("findhub-away") || d.tags.contains("findhub-near")) {
            boolean away = d.tags.contains("findhub-away");
            kv(c, "FIND HUB", "Google tag · " + (away ? "AWAY from its owner" : "not separated"), away ? ALERT : SEC0);
        }
        if (d.tags.contains("dult-away") || d.tags.contains("dult-near")) {
            boolean away = d.tags.contains("dult-away");
            String net = Sensors.dultNetwork(d);
            kv(c, "TRACKER", (net.isEmpty() ? "" : net + " · ") + (away ? "AWAY from its owner" : "owner nearby"),
                    away ? ALERT : SEC0);
        }
        final Device linked = d.linkKey == null ? null : findDevice(d.linkKey);
        if (linked != null) {
            kv(c, "SAME BOX", (linked.type == Device.WIFI ? "Wi-Fi " : "Bluetooth ") + sAddr(linked.address)
                    + (linked.cats.isEmpty() ? "" : " · " + linked.cats.get(0)) + "  (best guess: the addresses are in a row)", HOT);
        }
        String muteRule = Watchlist.muteRuleMatch(d);
        if (muteRule != null) kv(c, "MUTED", "by the rule \"" + muteRule + "\": no alerts", DIM);
        if (d.rid != null) droneRows(c, d.rid);
        if (d.readings != null && !d.readings.isEmpty()) {
            c.add(new TermView.Row().noPress());
            c.add(new TermView.Row().add("── WHAT IT SAYS " + rep('─', W - 16), SEC0).noPress());
            for (java.util.Map.Entry<String, String> e : d.readings.entrySet()) kv(c, e.getKey(), e.getValue(), STN);
            kv(c, "AS OF", ago(d.readingsAt) + " ago  (best guess)", DIM);
            c.add(new TermView.Row().noPress());
        }
        kv(c, "CATEGORY", d.cats.isEmpty() ? Signatures.UNMATCHED : String.join(", ", d.cats), d.cats.isEmpty() ? DIM : HOT);
        if (!d.sigs.isEmpty()) kv(c, "MATCHED", String.join(", ", d.sigs) + "  (best guess)", STN);
        c.add(label("SIGNAL").add(String.format(Locale.US, "%4d dBm ", d.rssi), stale ? DIM : HOT, false)
                .add(meter(d.rssi), stale ? DIM : HOT).noPress());
        kv(c, "BEST", d.bestRssi + " dBm", SEC0);
        kv(c, "FIRST", TIME.format(new Date(d.firstSeen)), SEC0);
        kv(c, "LAST", TIME.format(new Date(d.lastSeen)) + "  (" + ago(d.lastSeen) + " ago)", stale ? STN_OLD : STN);
        kv(c, "HEARD", d.seenCount + (d.seenCount == 1 ? " time" : " times"), SEC0);
        if (!d.places.isEmpty()) {
            kv(c, "PLACES", d.places.size() + (d.places.size() == 1 ? " place" : " places")
                    + (d.places.size() > 1 ? String.format(Locale.US, ", %.1f km apart", d.followSpanM / 1000) : ""),
                    d.following ? ALERT : SEC0);
        }
        if (d.following && !mine) kv(c, "FOLLOWING", "following you (best guess)", ALERT);
        if (d.trackerWithYou && !mine) kv(c, "TRACKER", "with you " + ((now - d.trackerSince) / 60_000)
                + " min while you moved. Use Find this device to look for it.", ALERT);
        if (Baselines.isNew(d) && !mine) kv(c, "BASELINE", "NEW: no baseline knows it", HOT);
        if (d.watchMatch != null) kv(c, "WATCH", "matches \"" + d.watchMatch + "\"" + (muted ? " (muted)" : ""), muted ? DIM : ALERT);
        c.add(new TermView.Row().noPress());

        c.add(button("Find this device", HOT, () -> go("find:" + d.key)));
        c.add(button("Send to ATAK", SEC0, () -> {
            if (!prefs.getBoolean(ScanService.KEY_ATAK, false)) showMessage("Turn on ATAK 1 Send to ATAK first", ALERT);
            else if (!LocalTak.listening()) showMessage("Start the scanner: the TAK link runs with it", ALERT);
            else if (ScanService.sendToTak(this, d, "SENT")) showMessage("Marker sent to ATAK", HOT);
            else showMessage("No GPS fix yet for a marker", ALERT);
        }));
        if (mine) {
            c.add(button("Rename my device", HOT, () -> markMine(d)));
            final boolean qa = MyDevices.quietAlert(d.key);
            c.add(button("Alert if it goes quiet: " + (qa ? "ON" : "OFF"), qa ? HOT : SEC0, () -> {
                MyDevices.setQuietAlert(d.key, !qa);
                render(false);
                showMessage(qa ? "Quiet alert off" : "You'll get an alert if it isn't heard for 3 minutes (scanner on)", HOT);
            }));
            c.add(button("Not mine", SEC0, () -> confirm("Take \"" + MyDevices.nickname(d.key, d.label())
                    + "\" off My devices?", () -> {
                MyDevices.remove(d.key);
                render(false);
                showMessage("Removed from My devices", HOT);
            })));
        } else {
            c.add(button("This is mine", HOT, () -> markMine(d)));
        }
        c.add(button("Watch this address", HOT, () -> addWatch(d.address)));
        if (!d.name.isEmpty()) c.add(button("Watch this name", HOT, () -> addWatch(d.name)));
        if (!d.randomMac && d.address.length() >= 8) {
            c.add(button("Watch vendor " + d.address.substring(0, 8), HOT, () -> addWatch(d.address.substring(0, 8))));
        }
        if (linked != null) c.add(button("Open the same-box radio", HOT, () -> go("dev:" + linked.key)));
        c.add(button("Mute everything like this...", SEC0, () -> muteLike(d)));
        c.add(button(muted ? "Unmute this device" : "Mute this device", muted ? HOT : SEC0, () -> {
            Watchlist.setMuted(d.key, !muted);
            render(false);
            showMessage(muted ? "Unmuted" : "Muted: it won't alert", HOT);
        }));
        c.add(button("Make a category rule from this", HOT, () -> newRule(d)));
        c.add(button("Copy address", SEC0, () -> {
            ClipboardManager cm = getSystemService(ClipboardManager.class);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("address", d.address));
            showMessage("Copied " + d.address, HOT);
        }));
        c.add(new TermView.Row().noPress());
        frame(rows, c);
    }


    // ---------------------------------------------------------------- grouped list

    private java.util.Set<String> collapsed() {
        return new java.util.HashSet<>(prefs.getStringSet(KEY_COLLAPSED, new java.util.HashSet<>()));
    }

    private void toggleCollapsed(String cat) {
        java.util.Set<String> s2 = collapsed();
        if (!s2.remove(cat)) s2.add(cat);
        prefs.edit().putStringSet(KEY_COLLAPSED, s2).apply();
        render(false);
    }

    private void setAllCollapsed(boolean shut) {
        java.util.Set<String> s2 = new java.util.HashSet<>();
        if (shut) {
            s2.addAll(java.util.Arrays.asList(Signatures.CATEGORIES));
            s2.add(Signatures.UNMATCHED);
            s2.add(MINE_GROUP);
        }
        prefs.edit().putStringSet(KEY_COLLAPSED, s2).apply();
        render(false);
        showMessage(shut ? "All sections collapsed" : "All sections expanded", HOT);
    }

    /**
     * One header per category, in catalog order with Unmatched last, each followed by its
     * devices (already sorted). A device in two categories shows under both. Tap a header
     * to fold it shut; the folded state is remembered.
     */
    /** "AirTag (owner nearby) ×18 · Find My tag ×4": what's inside a section, most common first. */
    private String groupSummary(String cat, List<Device> devs) {
        if (devs.isEmpty()) return "";
        java.util.HashMap<String, Integer> n = new java.util.HashMap<>();
        for (Device d : devs) {
            if (cat.equals(MINE_GROUP)) continue;
            if (d.sigs.isEmpty()) {
                n.merge(d.randomMac ? "random address" : d.vendor.isEmpty() ? "no vendor" : d.vendor, 1, Integer::sum);
                continue;
            }
            // only the rules that put it in this category
            for (String sg : d.sigs) n.merge(sg, 1, Integer::sum);
        }
        if (n.isEmpty()) return "";
        List<java.util.Map.Entry<String, Integer>> es = new ArrayList<>(n.entrySet());
        Collections.sort(es, (a, b) -> b.getValue() - a.getValue());
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < es.size() && i < 3; i++) {
            if (i > 0) sb.append(" · ");
            sb.append(es.get(i).getKey()).append(" ×").append(es.get(i).getValue());
        }
        if (es.size() > 3) sb.append(" · +").append(es.size() - 3);
        return sb.toString();
    }

    /** Would a category's devices get past the category filter? (for drawing empty headers) */
    private static final String MINE_GROUP = "My devices";

    private boolean categoryAllowed(String cat) {
        int mode = catMode();
        if (mode == 0) return true;
        boolean checked = catSel().contains(cat);
        return mode == 1 ? checked : !checked;
    }

    private void addGroupedRows(List<TermView.Row> c, List<Device> shown, boolean showEmpty) {
        java.util.LinkedHashMap<String, List<Device>> groups = new java.util.LinkedHashMap<>();
        groups.put(MINE_GROUP, new ArrayList<>());
        for (String cat : Signatures.displayOrder()) groups.put(cat, new ArrayList<>());
        groups.put(Signatures.UNMATCHED, new ArrayList<>());
        for (Device d : shown) {
            Signatures.classify(d);
            if (MyDevices.isMine(d.key)) groups.get(MINE_GROUP).add(d);
            else if (d.cats.isEmpty()) groups.get(Signatures.UNMATCHED).add(d);
            else for (String cat : d.cats) {
                List<Device> g = groups.get(cat);
                if (g != null) g.add(d);
            }
        }
        java.util.Set<String> shut = collapsed();
        long now = System.currentTimeMillis();
        int drawn = 0;
        boolean first = true;
        for (java.util.Map.Entry<String, List<Device>> e : groups.entrySet()) {
            final String cat = e.getKey();
            List<Device> devs = e.getValue();
            if (devs.isEmpty() && (!showEmpty || cat.equals(MINE_GROUP) || !categoryAllowed(cat))) continue;
            boolean open = !shut.contains(cat);
            int fresh = 0;
            boolean hit = false;
            for (Device d : devs) {
                if (now - d.lastSeen <= STALE_MS) fresh++;
                if (d.watchMatch != null && !Watchlist.isSilenced(d) && !MyDevices.isMine(d.key)) hit = true;
            }
            if (!first) c.add(new TermView.Row().noPress());
            first = false;

            // ▼ CAM CAMERAS ............ 3/5
            String arrow = open ? "▼ " : "► ";
            String code = " " + (cat.equals(MINE_GROUP) ? "OWN" : Signatures.code(cat)) + " ";
            String title = " " + cat.toUpperCase(Locale.US) + " ";
            String count = viewIndex() == 0 ? " " + devs.size() : " " + fresh + "/" + devs.size();
            int dotsN = Math.max(1, W - arrow.length() - code.length() - title.length() - count.length());
            TermView.Row h = new TermView.Row()
                    .add(arrow, HOT)
                    .add(code, hit ? ALERT : HOT, true, true)
                    .add(title, hit ? ALERT : STN, true)
                    .add(rep('.', dotsN), DIM, false)
                    .add(count, fresh > 0 ? HOT : DIM);
            h.tap = col -> toggleCollapsed(cat);
            h.pressTok = SEC0;
            c.add(h);
            String sub = groupSummary(cat, devs);
            if (!sub.isEmpty()) {
                TermView.Row sr = new TermView.Row().add("  " + fit(sub, W - 2), DIM, false);
                sr.tap = h.tap;
                sr.pressTok = SEC0;
                c.add(sr);
            }
            if (!open) continue;
            if (devs.isEmpty()) {
                c.add(new TermView.Row().add("  nothing heard yet", DIM, false).noPress());
                continue;
            }
            java.util.HashMap<String, List<Device>> folds = prefs.getBoolean(KEY_GROUPWIFI, true) ? wifiFolds(devs) : null;
            java.util.HashSet<String> foldDone = new java.util.HashSet<>();
            for (Device d : devs) {
                if (drawn >= LIST_MAX) break;
                List<Device> fold = folds == null || d.type != Device.WIFI ? null : folds.get(d.name);
                if (fold != null) {
                    if (!foldDone.add(d.name)) continue;      // already drawn as one row
                    addFoldRows(c, d.name, fold);
                } else {
                    addDeviceRows(c, d);
                }
                drawn++;
            }
            if (drawn >= LIST_MAX) {
                c.add(new TermView.Row().add(fit("... list cut at " + LIST_MAX + " devices: collapse "
                        + "sections or use Find", W), DIM, false).noPress());
                break;
            }
        }
        c.add(new TermView.Row().noPress());
        c.add(new TermView.Row().add(fit(viewIndex() == 0 ? "Showing devices heard in the last 2 min"
                : "Counts: heard in the last 2 min / shown", W), DIM, false).noPress());
    }

    // ---------------------------------------------------------------- categories & filter

    private int catMode() {
        int m = prefs.getInt(KEY_CATMODE, 0);
        return m >= 0 && m < CATMODES.length ? m : 0;
    }

    private java.util.Set<String> catSel() {
        return new java.util.HashSet<>(prefs.getStringSet(KEY_CATSEL, new java.util.HashSet<>()));
    }

    private boolean passesCategoryFilter(Device d) {
        int mode = catMode();
        if (mode == 0) return true;
        java.util.Set<String> sel = catSel();
        boolean any = false;
        if (d.cats.isEmpty()) any = sel.contains(Signatures.UNMATCHED);
        else for (String c : d.cats) if (sel.contains(c)) { any = true; break; }
        return mode == 1 ? any : !any;
    }

    private String filterSummary() {
        int mode = catMode();
        java.util.Set<String> sel = catSel();
        if (mode == 0) return "all categories";
        if (sel.isEmpty()) return mode == 1 ? "only: nothing checked" : "all categories";
        String first = null;
        for (String c : Signatures.CATEGORIES) if (sel.contains(c)) { first = c; break; }
        if (first == null) first = Signatures.UNMATCHED;
        String more = sel.size() > 1 ? " +" + (sel.size() - 1) : "";
        return (mode == 1 ? "only " : "hide ") + first + more;
    }

    /** How many heard devices are in each category (a device can count in more than one). */
    private java.util.HashMap<String, Integer> categoryCounts() {
        java.util.HashMap<String, Integer> n = new java.util.HashMap<>();
        for (Device d : store.snapshot()) {
            Signatures.classify(d);
            if (d.cats.isEmpty()) n.merge(Signatures.UNMATCHED, 1, Integer::sum);
            else for (String c : d.cats) n.merge(c, 1, Integer::sum);
        }
        return n;
    }

    private void buildCategories(List<TermView.Row> rows, List<TermView.Img> imgs) {
        int mode = catMode();
        java.util.Set<String> sel = catSel();
        pageHeader(rows, imgs, "CATEGORIES", "Filter the lists by category");
        List<TermView.Row> c = new ArrayList<>();
        c.add(new TermView.Row().noPress());
        c.add(button("Mode: " + CATMODES[mode], mode == 0 ? SEC0 : HOT, () -> {
            prefs.edit().putInt(KEY_CATMODE, (catMode() + 1) % CATMODES.length).apply();
            render(false);
            showMessage("Lists: " + filterSummary(), HOT);
        }));
        final List<String> allCats = new ArrayList<>(Signatures.displayOrder());
        allCats.add(Signatures.UNMATCHED);
        final boolean everyChecked = sel.containsAll(allCats);
        c.add(button(everyChecked ? "Uncheck all" : "Check all", SEC0, () -> {
            java.util.Set<String> s2 = new java.util.HashSet<>();
            if (!everyChecked) s2.addAll(allCats);
            prefs.edit().putStringSet(KEY_CATSEL, s2).apply();
            render(false);
            showMessage(everyChecked ? "All unchecked" : "All checked", HOT);
        }));
        final boolean hideEmpty = prefs.getBoolean(KEY_HIDEEMPTY, false);
        c.add(button("Empty categories: " + (hideEmpty ? "HIDDEN" : "SHOWN"), hideEmpty ? HOT : SEC0, () -> {
            prefs.edit().putBoolean(KEY_HIDEEMPTY, !hideEmpty).apply();
            render(false);
        }));
        c.add(new TermView.Row().noPress());
        String how = mode == 0 ? "Check categories, then pick a mode. Lists show everything right now."
                : mode == 1 ? "Lists show only the checked categories."
                : "Lists hide the checked categories.";
        for (String l : wrap(how, W)) c.add(new TermView.Row().add(l, DIM, false).noPress());
        c.add(new TermView.Row().noPress());

        java.util.HashMap<String, Integer> counts = categoryCounts();
        int hiddenCount = 0;
        for (final String cat : allCats) {
            boolean on = sel.contains(cat);
            int n = counts.getOrDefault(cat, 0);
            if (hideEmpty && n == 0) {
                hiddenCount++;
                continue;
            }
            String num = String.valueOf(n);
            String left = (on ? "[x] " : "[ ] ") + Signatures.code(cat) + " " + cat + " ";
            String fill = dotsTo(left, W - num.length() - 1);
            TermView.Row r = new TermView.Row()
                    .add(on ? "[x] " : "[ ] ", on ? HOT : SEC0)
                    .add(Signatures.code(cat) + " ", n > 0 ? SUB : DIM, false)
                    .add(cat + " ", n > 0 ? STN : DIM, n > 0)
                    .add(fill.substring(left.length()), DIM, false)
                    .add(" " + num, n > 0 ? HOT : DIM);
            r.tap = col -> {
                java.util.Set<String> s2 = catSel();
                if (!s2.remove(cat)) s2.add(cat);
                prefs.edit().putStringSet(KEY_CATSEL, s2).apply();
                render(false);
            };
            r.pressTok = SEC0;
            c.add(r);
        }
        c.add(new TermView.Row().noPress());
        if (hiddenCount > 0) {
            c.add(new TermView.Row().add(fit(hiddenCount + " empty " + (hiddenCount == 1 ? "category" : "categories")
                    + " hidden", W), DIM, false).noPress());
            c.add(new TermView.Row().noPress());
        }
        for (String l : wrap("Counts are devices heard this session. A device can be in more than one category.", W)) {
            c.add(new TermView.Row().add(l, DIM, false).noPress());
        }
        c.add(new TermView.Row().noPress());
        frame(rows, c);
    }

    private static String dotsTo(String left, int width) {
        StringBuilder sb = new StringBuilder(left);
        while (sb.length() < width) sb.append('.');
        return sb.toString();
    }

    /** Pick a category for: "watch" (watchlist entry) or "rule" (rule editor). */
    private void buildPickCategory(List<TermView.Row> rows, List<TermView.Img> imgs, String purpose) {
        boolean watch = purpose.equals("watch");
        pageHeader(rows, imgs, "PICK A CATEGORY", watch ? "Alert when anything in it is heard" : "For this rule");
        List<TermView.Row> c = new ArrayList<>();
        c.add(new TermView.Row().noPress());
        List<String> all = new ArrayList<>(java.util.Arrays.asList(Signatures.CATEGORIES));
        for (final String cat : all) {
            boolean cur = !watch && cat.equals(dCat);
            TermView.Row r = new TermView.Row().add(cur ? "[x] " : " ► ", HOT)
                    .add(Signatures.code(cat) + " ", SUB, false).add(cat, cur ? HOT : STN);
            r.tap = col -> {
                if (watch) {
                    onBackPressed();
                    addWatch("cat:" + cat);
                } else {
                    dCat = cat;
                    onBackPressed();
                }
            };
            r.pressTok = SEC0;
            c.add(r);
        }
        c.add(new TermView.Row().noPress());
        frame(rows, c);
    }

    // ---------------------------------------------------------------- rules

    private void buildRules(List<TermView.Row> rows, List<TermView.Img> imgs) {
        List<Signatures.Rule> mine = Signatures.custom();
        pageHeader(rows, imgs, "MY RULES", mine.size() + (mine.size() == 1 ? " rule" : " rules") + "  ·  checked before built-in");
        List<TermView.Row> c = new ArrayList<>();
        c.add(new TermView.Row().noPress());
        c.add(button("New rule", HOT, () -> newRule(null)));
        c.add(button("Built-in rules", SEC0, () -> go("builtin")));
        c.add(new TermView.Row().noPress());
        if (mine.isEmpty()) {
            for (String l : wrap("No rules of your own yet. Make one here, or open a device in a list and tap "
                    + "\"Make a category rule from this\".", W)) {
                c.add(new TermView.Row().add(l, DIM, false).noPress());
            }
        } else {
            for (String l : wrap("Tap a rule to edit, switch off or delete it.", W)) c.add(new TermView.Row().add(l, DIM, false).noPress());
            c.add(new TermView.Row().noPress());
            for (int i = 0; i < mine.size(); i++) {
                final int idx = i;
                Signatures.Rule r = mine.get(i);
                TermView.Row a = new TermView.Row().add(r.on ? " ► " : " - ", r.on ? HOT : DIM)
                        .add(fit(r.name, W - 3 - 6), r.on ? STN : DIM)
                        .add("  " + Signatures.code(r.cat), r.on ? SUB : DIM, false);
                TermView.Row b = new TermView.Row()
                        .add(fit("   " + Signatures.radioName(r.radio) + "  ·  " + String.join("  ", r.raw), W),
                                r.on ? SEC0 : DIM, false);
                a.tap = col -> ruleMenu(idx);
                b.tap = a.tap;
                a.pressTok = SEC0;
                b.pressTok = SEC0;
                c.add(a);
                c.add(b);
            }
        }
        c.add(new TermView.Row().noPress());
        frame(rows, c);
    }

    private void ruleMenu(int idx) {
        List<Signatures.Rule> mine = Signatures.custom();
        if (idx >= mine.size()) return;
        Signatures.Rule r = mine.get(idx);
        String[] opts = {"Edit", r.on ? "Switch off" : "Switch on", "Delete"};
        new AlertDialog.Builder(this).setTitle(r.name).setItems(opts, (dlg, which) -> {
            if (which == 0) editRule(idx);
            else if (which == 1) {
                Signatures.toggleCustom(idx);
                rematchAll();
                showMessage(r.on ? "Rule switched on" : "Rule switched off", HOT);
            } else {
                confirm("Delete the rule \"" + r.name + "\"?", () -> {
                    Signatures.deleteCustom(idx);
                    rematchAll();
                    showMessage("Rule deleted", HOT);
                });
            }
        }).show();
    }

    private void buildBuiltIn(List<TermView.Row> rows, List<TermView.Img> imgs) {
        List<Signatures.Rule> all = Signatures.builtIn();
        pageHeader(rows, imgs, "BUILT-IN RULES", all.size() + " rules in " + Signatures.CATEGORIES.length + " categories");
        List<TermView.Row> c = new ArrayList<>();
        c.add(new TermView.Row().noPress());
        for (String l : wrap("These ship with the app. To add your own or override one, make a rule: yours are checked first.", W)) {
            c.add(new TermView.Row().add(l, DIM, false).noPress());
        }
        for (String cat : Signatures.CATEGORIES) {
            List<Signatures.Rule> in = new ArrayList<>();
            for (Signatures.Rule r : all) if (r.cat.equals(cat)) in.add(r);
            if (in.isEmpty()) continue;
            c.add(new TermView.Row().noPress());
            String t = " " + Signatures.code(cat) + "  " + cat.toUpperCase(Locale.US) + " ";
            c.add(new TermView.Row().add(t, HOT, true, true).noPress());
            for (Signatures.Rule r : in) {
                for (String l : wrap(r.name + (r.fallback ? " (if nothing else)" : ""), W - 2)) {
                    c.add(new TermView.Row().add("· ", HOT).add(l, STN, false).noPress());
                }
            }
        }
        c.add(new TermView.Row().noPress());
        frame(rows, c);
    }

    // rule editor draft (one at a time)
    private String dName = "", dCat = "Other", dValue = "";
    private int dRadio = Signatures.RADIO_ANY, dKind = Signatures.K_NAME_CONTAINS, dIndex = -1;

    /** Opens the editor for a new rule, filled in from a device when one is given. */
    private void newRule(Device d) {
        dIndex = -1;
        dName = "";
        dCat = "Other";
        dRadio = Signatures.RADIO_ANY;
        dKind = Signatures.K_NAME_CONTAINS;
        dValue = "";
        if (d != null) {
            dName = d.name.isEmpty() ? (d.vendor.isEmpty() ? "My device" : d.vendor) : d.name;
            dRadio = d.type == Device.WIFI ? Signatures.RADIO_WIFI : Signatures.RADIO_BLE;
            if (!d.cats.isEmpty()) dCat = d.cats.get(0);
            if (!d.name.isEmpty()) {
                dKind = Signatures.K_NAME_EXACT;
                dValue = d.name;
            } else if (!d.randomMac) {
                dKind = Signatures.K_ADDR;
                dValue = d.address.substring(0, Math.min(8, d.address.length()));
            } else if (d.companyId >= 0) {
                dKind = Signatures.K_COMPANY;
                dValue = String.format(Locale.US, "%04X", d.companyId)
                        + (d.companyType >= 0 ? String.format(Locale.US, ":%02X", d.companyType) : "");
            } else if (!d.services.isEmpty()) {
                dKind = Signatures.K_SERVICE;
                dValue = d.services.iterator().next();
            }
        }
        go("rule");
    }

    private void editRule(int idx) {
        List<Signatures.Rule> mine = Signatures.custom();
        if (idx >= mine.size()) return;
        Signatures.Rule r = mine.get(idx);
        dIndex = idx;
        dName = r.name;
        dCat = r.cat;
        dRadio = r.radio;
        String raw = r.raw.isEmpty() ? "" : r.raw.get(0);
        dKind = Signatures.kindOf(raw);
        dValue = Signatures.valueOf(raw);
        go("rule");
    }

    private static String kindHint(int kind) {
        switch (kind) {
            case Signatures.K_NAME_EXACT: return "The whole name, e.g. UV-PRO";
            case Signatures.K_NAME_PREFIX: return "The start of the name, e.g. DJI";
            case Signatures.K_NAME_CONTAINS: return "Any part of the name";
            case Signatures.K_NAME_WORD: return "A whole word in the name, e.g. Tesla";
            case Signatures.K_VENDOR: return "Part of the vendor, e.g. Hikvision";
            case Signatures.K_ADDR: return "Hex, e.g. AA:BB:CC (fixed addresses only)";
            case Signatures.K_COMPANY: return "Hex company ID, e.g. 004C or 004C:12";
            default: return "16-bit (FD5A) or a full UUID";
        }
    }

    private void buildRuleEditor(List<TermView.Row> rows, List<TermView.Img> imgs) {
        pageHeader(rows, imgs, dIndex >= 0 ? "EDIT RULE" : "NEW RULE", "Put matching devices in a category");
        int s = HrlTheme.sec(0);
        List<TermView.Row> c = new ArrayList<>();
        c.add(new TermView.Row().noPress());
        c.add(formRow("Rule name", dName.isEmpty() ? "tap to set" : dName, dName.isEmpty() ? DIM : STN, () ->
                textDialog("RULE NAME", "What to call a match, e.g. \"Dad's truck\" or \"Club repeater tag\".", dName, false, v -> {
                    dName = v;
                    render(false);
                    return true;
                })));
        c.add(formRow("Category", dCat, HOT, () -> go("pickcat:rule")));
        c.add(formRow("Radio", Signatures.radioName(dRadio), SUB, () -> {
            dRadio = (dRadio + 1) % 3;
            render(false);
        }));
        c.add(formRow("Match", Signatures.KINDS[dKind][0], SUB, () -> {
            dKind = (dKind + 1) % Signatures.KINDS.length;
            render(false);
        }));
        c.add(formRow("Value", dValue.isEmpty() ? "tap to set" : dValue, dValue.isEmpty() ? DIM : STN, () ->
                textDialog("MATCH VALUE", Signatures.KINDS[dKind][0] + ": " + kindHint(dKind) + ".", dValue, false, v -> {
                    dValue = v;
                    render(false);
                    return true;
                })));
        c.add(new TermView.Row().add("   " + fit(kindHint(dKind), W - 3), DIM, false).noPress());
        c.add(new TermView.Row().noPress());
        c.add(button("Save rule", HOT, this::saveRule));
        c.add(button("Cancel", DIM, this::onBackPressed));
        c.add(new TermView.Row().noPress());
        frame(rows, c);
    }

    /** "Label ....... value" row that runs an action when tapped. */
    private TermView.Row formRow(String label, String value, int tok, Runnable action) {
        String v = fit(value, W - 14);
        TermView.Row r = new TermView.Row().add(" ► ", HOT).add(pad(label, 10), SEC0, false).add(" " + v, tok);
        r.tap = col -> action.run();
        r.pressTok = SEC0;
        return r;
    }

    private void saveRule() {
        if (dName.trim().isEmpty()) {
            showMessage("Give the rule a name", ALERT);
            return;
        }
        Signatures.Rule r = Signatures.make(dName, dCat, dRadio, dKind, dValue);
        if (r == null) {
            showMessage("That value doesn't fit \"" + Signatures.KINDS[dKind][0] + "\"", ALERT);
            return;
        }
        Signatures.saveCustom(dIndex, r);
        rematchAll();
        onBackPressed();
        showMessage("Rule saved: " + r.name, HOT);
    }


    // ---------------------------------------------------------------- updates (GitHub releases)

    /** Newest version on GitHub if it's newer than this one, else "". */
    private String updateVersion() {
        String v = prefs.getString(KEY_UPD_VER, "");
        return !v.isEmpty() && UpdateCheck.isNewer(v, versionName()) ? v : "";
    }

    /** Asks GitHub in the background. Manual checks report every result; daily ones stay quiet unless there's news. */
    private void checkForUpdates(boolean manual) {
        if (updChecking) return;
        updChecking = true;
        if (manual) { showMessage("Checking GitHub for updates…", HOT); render(false); }
        final String ua = "PocketRecon/" + versionName() + " (Android)";
        new Thread(() -> {
            UpdateCheck.Release r = null;
            String err = null;
            try {
                r = UpdateCheck.fetchLatest(REPO, ua);
            } catch (Exception e) {
                err = e.getMessage() == null ? "no internet?" : e.getMessage();
            }
            final UpdateCheck.Release rel = r;
            final String error = err;
            runOnUiThread(() -> {
                updChecking = false;
                if (isFinishing() || isDestroyed()) return;
                if (rel != null) {
                    boolean wasNew = !updateVersion().equals(rel.version) || updateVersion().isEmpty();
                    prefs.edit().putLong(KEY_UPD_LAST, System.currentTimeMillis())
                            .putString(KEY_UPD_VER, rel.version).putString(KEY_UPD_APK, rel.apkUrl)
                            .putString(KEY_UPD_PAGE, rel.page).putString(KEY_UPD_NOTES, rel.notes).apply();
                    if (!updateVersion().isEmpty()) {
                        if (manual || wasNew) showMessage("PocketRecon v" + rel.version + " is out: CONFIG A", ALERT);
                        if (manual && !screen.equals("update")) { go("update"); return; }
                    } else if (manual) {
                        showMessage("You're up to date (v" + versionName() + ")", HOT);
                    }
                } else if (manual) {
                    showMessage("Couldn't check: " + error, ALERT);
                }
                if (!booting) render(false);
            });
        }, "update-check").start();
    }

    /** Download / progress / install rows for the update page. */
    private void addDownloadRows(List<TermView.Row> c, String v, String apk) {
        boolean same = v.equals(dlVer);
        if (dlState == DL_RUNNING && same) {
            int pct = dlTotal > 0 ? (int) Math.min(100, dlDone * 100 / dlTotal) : -1;
            c.add(new TermView.Row().add("Downloading v" + v + "  ", SEC0)
                    .add(pct >= 0 ? pct + "%" : UpdateDownload.size(dlDone), HOT, true).noPress());
            int bw = W - 2, fill = pct >= 0 ? pct * bw / 100 : 0;
            c.add(new TermView.Row().add(rep('█', fill), HOT).add(rep('─', bw - fill), DIM).noPress());
            if (dlTotal > 0) c.add(new TermView.Row()
                    .add(UpdateDownload.size(dlDone) + " of " + UpdateDownload.size(dlTotal), SUB).noPress());
            c.add(new TermView.Row().noPress());
            c.add(button("Cancel download", DIM, () -> {
                if (dlCancel != null) dlCancel.set(true);
            }));
        } else if (dlState == DL_READY && same) {
            c.add(button("Install v" + v, HOT, this::installUpdate));
        } else {
            boolean failed = dlState == DL_FAILED && same;
            if (failed) {
                addWrapped(c, "Download failed: " + dlError, "! ", ALERT, ALERT, true);
                c.add(new TermView.Row().noPress());
            }
            c.add(button((failed ? "Try again: " : "") + "Download & install v" + v, HOT,
                    () -> startUpdateDownload(v, apk)));
            if (failed) c.add(button("Download in the browser instead", SEC0, () -> {
                showMessage("When it's downloaded, open it and tap Update", HOT);
                openUrl(prefs.getString(KEY_UPD_APK, apk));
            }));
        }
    }

    private void clearUpdateFiles() {
        java.io.File[] old = UpdateProvider.dir(this).listFiles();
        if (old != null) for (java.io.File f : old) //noinspection ResultOfMethodCallIgnored
            f.delete();
    }

    /** Downloads the update APK into the app's own storage, then opens Android's installer. */
    private void startUpdateDownload(String ver, String url) {
        if (dlState == DL_RUNNING) return;
        clearUpdateFiles();
        java.io.File dir = UpdateProvider.dir(this);
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        final java.io.File dest = new java.io.File(dir, "PocketRecon-" + ver + ".apk");
        final java.util.concurrent.atomic.AtomicBoolean cancel = new java.util.concurrent.atomic.AtomicBoolean(false);
        dlVer = ver;
        dlDone = 0;
        dlTotal = -1;
        dlError = "";
        dlFile = dest;
        dlCancel = cancel;
        dlState = DL_RUNNING;
        showMessage("Downloading PocketRecon v" + ver + "…", HOT);
        render(false);
        final String ua = "PocketRecon/" + versionName() + " (Android)";
        new Thread(() -> {
            String err = null;
            try {
                // Ask GitHub again first: the saved link goes stale if the release's file is renamed.
                String link = url;
                try {
                    UpdateCheck.Release r = UpdateCheck.fetchLatest(REPO, ua);
                    if (r.version.equals(ver) && !r.apkUrl.isEmpty()) {
                        link = r.apkUrl;
                        final String fresh = link;
                        runOnUiThread(() -> prefs.edit().putString(KEY_UPD_APK, fresh).apply());
                    }
                } catch (java.io.IOException ignored) {
                    // carry on with the saved link
                }
                UpdateDownload.download(link, dest, ua, (done, total) -> runOnUiThread(() -> {
                    if (dlCancel != cancel) return;
                    dlDone = done;
                    dlTotal = total;
                    long now = System.currentTimeMillis();
                    if (screen.equals("update") && now - dlLastDraw > 250) {
                        dlLastDraw = now;
                        render(false);
                    }
                }), cancel);
                err = checkApk(dest);
            } catch (java.io.IOException e) {
                err = e.getMessage() == null ? "no internet?" : e.getMessage();
            }
            final String error = err;
            runOnUiThread(() -> {
                if (dlCancel != cancel) return;
                if (cancel.get()) {
                    dlState = DL_IDLE;
                    //noinspection ResultOfMethodCallIgnored
                    dest.delete();
                    showMessage("Download cancelled", DIM);
                } else if (error != null) {
                    dlState = DL_FAILED;
                    dlError = error;
                    //noinspection ResultOfMethodCallIgnored
                    dest.delete();
                    showMessage("Update download failed", ALERT);
                } else {
                    dlState = DL_READY;
                    installUpdate();
                }
                if (!isFinishing() && !booting) render(false);
            });
        }, "update-download").start();
    }

    /** Makes sure the download really is a newer PocketRecon before offering it. Returns a problem, or null. */
    private String checkApk(java.io.File f) {
        android.content.pm.PackageInfo pi = getPackageManager().getPackageArchiveInfo(f.getPath(), 0);
        if (pi == null) return "the file isn't a working app";
        if (!getPackageName().equals(pi.packageName)) return "the file isn't PocketRecon";
        String v = pi.versionName == null ? "" : pi.versionName;
        if (!UpdateCheck.isNewer(v, versionName())) return "the file (v" + v + ") isn't newer than this one";
        return null;
    }

    /** Hands the downloaded APK to Android's installer, asking for install permission first if needed. */
    private void installUpdate() {
        if (dlFile == null || !dlFile.exists()) {
            dlState = DL_IDLE;
            showMessage("The download is gone. Download it again.", ALERT);
            render(false);
            return;
        }
        if (!getPackageManager().canRequestPackageInstalls()) {
            installPending = true;
            showMessage("Turn on Allow from this source, then come back", ALERT);
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception e) {
                showMessage("Allow PocketRecon to install apps in Android Settings", ALERT);
            }
            return;
        }
        installPending = false;
        try {
            Uri uri = UpdateProvider.uriFor(this, dlFile);
            Intent i = new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, UpdateProvider.MIME)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            showMessage("Tap Update to install v" + dlVer, HOT);
            startActivity(i);
        } catch (Exception e) {
            dlState = DL_FAILED;
            dlError = "couldn't open Android's installer";
            render(false);
        }
    }

    private void buildUpdate(List<TermView.Row> rows, List<TermView.Img> imgs) {
        String v = updateVersion();
        pageHeader(rows, imgs, "UPDATE", v.isEmpty() ? "You have the newest version"
                : "v" + v + " is out · you have v" + versionName());
        List<TermView.Row> c = new ArrayList<>();
        c.add(new TermView.Row().noPress());
        if (v.isEmpty()) {
            c.add(new TermView.Row().add("PocketRecon v" + versionName() + " is the latest release.", SEC0).noPress());
            c.add(new TermView.Row().noPress());
            c.add(button("Check again", HOT, () -> checkForUpdates(true)));
        } else {
            final String apk = prefs.getString(KEY_UPD_APK, ""), page = prefs.getString(KEY_UPD_PAGE, "");
            if (!apk.isEmpty()) addDownloadRows(c, v, apk);
            c.add(button("Release page on GitHub", SEC0, () -> openUrl(page.isEmpty()
                    ? "https://github.com/" + REPO + "/releases/latest" : page)));
            final String ver = v;
            c.add(button("Not now", DIM, () -> {
                prefs.edit().putString(KEY_UPD_SKIP, ver).apply();
                onBackPressed();
            }));
            c.add(new TermView.Row().noPress());
            addWrapped(c, "Your settings, watchlist, rules and my devices stay put: the new version installs over this one.",
                    "· ", HOT, SUB, false);
            addWrapped(c, "The first time, Android asks you to allow PocketRecon to install apps. Turn on "
                    + "Allow from this source, then come back.", "· ", HOT, SUB, false);
            String notes = prefs.getString(KEY_UPD_NOTES, "");
            if (!notes.isEmpty()) {
                c.add(new TermView.Row().noPress());
                c.add(new TermView.Row().add("WHAT'S NEW", HOT, true).noPress());
                for (String l : notes.split("\n")) {
                    l = l.replace("**", "").replace("`", "").trim();
                    if (l.isEmpty()) continue;
                    if (l.startsWith("#")) c.add(new TermView.Row().add(fit(l.replaceAll("^#+\\s*", ""), W), SUB, true).noPress());
                    else if (l.startsWith("- ") || l.startsWith("* ")) addWrapped(c, l.substring(2), "· ", HOT, SEC0, false);
                    else for (String w : wrap(l, W)) c.add(new TermView.Row().add(w, SEC0).noPress());
                }
            }
        }
        c.add(new TermView.Row().noPress());
        for (TermView.Row r : c) if (r.tap == null) r.noPress();
        frame(rows, c);
    }

    private void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            showMessage(url, HOT);
        }
    }

    // ---------------------------------------------------------------- my devices

    private void markMine(Device d) {
        boolean already = MyDevices.isMine(d.key);
        String info = already ? "A new nickname for this device."
                : "Give it a nickname, e.g. \"My truck\" or \"Shack radio\". Your devices get their own section "
                + "at the top of the list and never set off watchlist alerts.";
        if (!already && d.randomMac) {
            info += " Note: this device uses a random address that changes, so it may show up as new later.";
        }
        textDialog(already ? "RENAME MY DEVICE" : "THIS IS MINE", info,
                MyDevices.nickname(d.key, d.name.isEmpty() ? "" : d.name), false, v -> {
                    if (v.isEmpty()) return false;
                    MyDevices.add(d, v);
                    render(false);
                    showMessage((already ? "Renamed: " : "Marked as yours: ") + v, HOT);
                    return true;
                });
    }

    private void buildMine(List<TermView.Row> rows, List<TermView.Img> imgs) {
        List<MyDevices.Mine> all = MyDevices.all();
        long now = System.currentTimeMillis();
        int heard = 0;
        for (MyDevices.Mine m : all) if (findDevice(m.key) != null) heard++;
        pageHeader(rows, imgs, "MY DEVICES", all.size() + " marked  ·  " + heard + " heard this session");
        List<TermView.Row> c = new ArrayList<>();
        c.add(new TermView.Row().noPress());
        if (all.isEmpty()) {
            for (String l : wrap("Nothing marked yet. Open a device from a list and tap \"This is mine\". "
                    + "Your devices get a nickname, their own section at the top of the list, and never set off "
                    + "watchlist alerts.", W)) {
                c.add(new TermView.Row().add(l, DIM, false).noPress());
            }
        } else {
            c.add(new TermView.Row().add("Tap one to open, rename or remove it.", DIM, false).noPress());
            c.add(new TermView.Row().noPress());
            for (final MyDevices.Mine m : all) {
                final Device d = findDevice(m.key);
                boolean fresh = d != null && now - d.lastSeen <= STALE_MS;
                String status = d == null ? "not heard" : shortAge(now - d.lastSeen) + " ago";
                TermView.Row r1 = new TermView.Row()
                        .add(m.type == Device.WIFI ? "W " : "B ", SEC0)
                        .add("★ " + pad(fit(safe() ? "My device #" + tag(m.key) : m.nickname, W - 4 - status.length() - 1), W - 4 - status.length()), fresh ? HOT : STN_OLD)
                        .add(" " + status, fresh ? STN : DIM, false);
                TermView.Row r2 = new TermView.Row().add(fit("  " + sAddr(m.address)
                        + (m.vendor.isEmpty() ? "" : "  " + m.vendor), W), d == null ? DIM : SEC0, false);
                TermView.Tap t = col -> {
                    if (d != null) go("dev:" + m.key);
                    else mineMenu(m);
                };
                r1.tap = t;
                r2.tap = t;
                r1.pressTok = SEC0;
                r2.pressTok = SEC0;
                c.add(r1);
                c.add(r2);
            }
        }
        c.add(new TermView.Row().noPress());
        frame(rows, c);
    }

    /** For a saved device that hasn't been heard this session. */
    private void mineMenu(MyDevices.Mine m) {
        new AlertDialog.Builder(this).setTitle(m.nickname + " (not heard yet)")
                .setItems(new String[]{"Rename", "Remove from My devices"}, (dlg, which) -> {
                    if (which == 0) {
                        textDialog("RENAME MY DEVICE", "A new nickname for " + m.address + ".", m.nickname, false, v -> {
                            if (v.isEmpty()) return false;
                            MyDevices.rename(m.key, v);
                            render(false);
                            return true;
                        });
                    } else {
                        confirm("Remove \"" + m.nickname + "\" from My devices?", () -> {
                            MyDevices.remove(m.key);
                            render(false);
                        });
                    }
                }).show();
    }

    // ---------------------------------------------------------------- radar

    static final String KEY_RADAR_DRONES = "radarDrones";    // the drone radar, with real directions
    private static final int RADAR_MAX = 150;                 // blips drawn, strongest first
    private List<String> picked = new ArrayList<>();          // devices under the last tap, when there were several

    private void radarPick(List<String> keys) {
        if (keys.size() == 1) {
            go("dev:" + keys.get(0));
            return;
        }
        picked = keys;
        render(false);
        if (keys.size() > 1) showMessage(keys.size() + " devices there. Pick one below the radar", HOT);
    }

    private void buildRadar(List<TermView.Row> rows, List<TermView.Img> imgs) {
        boolean run = store.scanning, drones = prefs.getBoolean(KEY_RADAR_DRONES, false);
        List<RadarDraw.Blip> blips = new ArrayList<>();
        List<Device> on = new ArrayList<>();                  // what's drawn, strongest or nearest first
        String[] rings = drones ? droneBlips(blips, on) : signalBlips(blips, on);
        pageHeader(rows, imgs, drones ? "DRONE RADAR" : "RADAR", on.size() + (drones ? on.size() == 1 ? " drone" : " drones" : " in range")
                + "  ·  " + (run ? "scanning" : "scanner off")
                + (!drones && catMode() != 0 ? "  ·  filtered" : "") + (!drones && newOnly() ? "  ·  new only" : ""));
        radar.show(theme, blips, rings, drones, run);
        radar.setContentDescription(on.size() + (drones ? " drones" : " devices") + " on the radar. They're listed below it.");

        List<TermView.Row> c = new ArrayList<>();
        c.add(new TermView.Row().noPress());
        c.add(button(run ? "Stop scanner" : "Start scanner", HOT, this::toggleScan));
        c.add(button("Show: " + (drones ? "DRONES (real directions)" : "EVERYTHING (by signal)"), SEC0, () -> {
            prefs.edit().putBoolean(KEY_RADAR_DRONES, !drones).apply();
            picked = new ArrayList<>();
            render(false);
        }));
        if (!drones) c.add(button("Categories: " + fit(filterSummary(), W - 22), catMode() == 0 ? SEC0 : HOT, () -> go("cats")));
        c.add(new TermView.Row().noPress());

        TermView.Row k = new TermView.Row();
        if (!drones) k.add("■", RADAR_TOK[RadarDraw.WIFI]).add(" Wi-Fi  ", SEC0, false).add("●", RADAR_TOK[RadarDraw.BLE]).add(" BT  ", SEC0, false)
                .add("▲", RADAR_TOK[RadarDraw.TRACKER]).add(" Tracker  ", SEC0, false).add("◆", RADAR_TOK[RadarDraw.DRONE]).add(" Drone", SEC0, false);
        else k.add("◆", RADAR_TOK[RadarDraw.DRONE]).add(" Drone   ", SEC0, false).add("×", RADAR_TOK[RadarDraw.PILOT]).add(" Its pilot", SEC0, false);
        c.add(k.noPress());
        c.add(new TermView.Row().add("Pulsing ring", ALERT).add(drones ? " = declared an emergency" : " = following you", SEC0, false).noPress());
        if (!drones) c.add(new TermView.Row().add("Hollow", HOT).add(" = one of My devices", SEC0, false).noPress());
        c.add(new TermView.Row().noPress());
        for (String l : wrap(drones
                ? "North is up, and these directions are real: drones broadcast their own position."
                + (store.hasFix() ? "" : " Waiting for a GPS fix to know where you are.")
                : "Closer to the center = stronger signal. The spot around the circle is NOT a direction: a phone can't "
                + "tell where a signal comes from. Use Find this device to walk to one.", W)) {
            c.add(new TermView.Row().add(l, drones && !store.hasFix() ? ALERT : DIM, false).noPress());
        }
        c.add(new TermView.Row().noPress());

        List<Device> list = new ArrayList<>();
        for (String key : picked) {
            Device d = findDevice(key);
            if (d != null) list.add(d);
        }
        boolean tapped = !list.isEmpty();
        if (!tapped) list = on.subList(0, Math.min(5, on.size()));
        if (!list.isEmpty()) {
            String t = tapped ? "── WHERE YOU TAPPED " : drones ? "── NEAREST " : "── STRONGEST ";
            c.add(new TermView.Row().add(t + rep('─', W - t.length()), SEC0).noPress());
            for (Device d : list) addDeviceRows(c, d);
            if (tapped) c.add(button("Back to the " + (drones ? "nearest" : "strongest"), DIM, () -> {
                picked = new ArrayList<>();
                render(false);
            }));
        } else {
            c.add(new TermView.Row().add(!run ? "Start the scanner to see something." : drones ? "No drones heard." : "Listening. Nothing heard yet.", DIM).noPress());
        }
        c.add(new TermView.Row().noPress());
        List<TermView.Row> lower = new ArrayList<>();
        lower.add(new TermView.Row());
        frame(lower, c);
        below.setTheme(theme, crt);
        below.setContent(lower, null);
    }

    private static final int[] RADAR_TOK = {HOT, STN, ALERT, SUB, SUB};      // same colours as RadarDraw.color

    private String[] signalBlips(List<RadarDraw.Blip> blips, List<Device> on) {
        long now = System.currentTimeMillis();
        for (Device d : filtered("all")) if (now - d.lastSeen <= STALE_MS) on.add(d);
        Collections.sort(on, (a, b) -> Integer.compare(b.rssi, a.rssi));
        for (int i = 0; i < Math.min(RADAR_MAX, on.size()); i++) {
            Device d = on.get(i);
            RadarDraw.Blip b = new RadarDraw.Blip();
            b.key = b.device = d.key;
            b.kind = kind(d);
            b.deg = RadarMath.spotDegrees(d.key);
            // signal jumps around from one packet to the next: the average of the last few seconds is steadier
            int avg = d.avgSince(now - 8000);
            b.r = b.target = RadarMath.signalRadius(avg == Integer.MIN_VALUE ? d.rssi : avg);
            // Wi-Fi only updates when Android lets a scan through, so it gets longer before it dims
            b.fade = RadarMath.fade(now - d.lastSeen, d.type == Device.WIFI ? 40_000 : 12_000, STALE_MS);
            b.mine = MyDevices.isMine(d.key);
            b.alert = !b.mine && (d.following || d.trackerWithYou) && !Watchlist.isSilenced(d);
            blips.add(b);
        }
        return RadarMath.RINGS;
    }

    static int kind(Device d) {
        return d.rid != null ? RadarDraw.DRONE : d.trackerSince > 0 ? RadarDraw.TRACKER
                : d.type == Device.WIFI ? RadarDraw.WIFI : RadarDraw.BLE;
    }

    /** Drones and pilots by their own broadcast positions, north up. Returns the ring labels. */
    private String[] droneBlips(List<RadarDraw.Blip> blips, List<Device> on) {
        long now = System.currentTimeMillis();
        boolean fix = store.hasFix();
        final double lat = store.phoneLat, lon = store.phoneLon;
        double far = 0;
        for (Device d : store.snapshot()) {
            if (d.rid == null || now - d.lastSeen > STALE_MS) continue;
            on.add(d);
            if (fix && d.rid.hasPos()) far = Math.max(far, ScanService.distM(lat, lon, d.rid.lat, d.rid.lon));
            if (fix && d.rid.hasPilot()) far = Math.max(far, ScanService.distM(lat, lon, d.rid.opLat, d.rid.opLon));
        }
        double range = RadarMath.range(far);
        if (fix) {
            Collections.sort(on, (a, b) -> Double.compare(droneDist(a, lat, lon), droneDist(b, lat, lon)));
            for (Device d : on) {
                if (d.rid.hasPos()) blips.add(real(d, RadarDraw.DRONE, d.rid.lat, d.rid.lon, lat, lon, range, now - d.rid.locAt));
                if (d.rid.hasPilot()) blips.add(real(d, RadarDraw.PILOT, d.rid.opLat, d.rid.opLon, lat, lon, range, now - d.rid.opAt));
            }
        }
        return new String[]{RemoteId.dist(range / 2), RemoteId.dist(range)};
    }

    private static double droneDist(Device d, double lat, double lon) {
        return d.rid.hasPos() ? ScanService.distM(lat, lon, d.rid.lat, d.rid.lon) : Double.MAX_VALUE;
    }

    private static RadarDraw.Blip real(Device d, int kind, double lat, double lon, double myLat, double myLon, double range, long age) {
        RadarDraw.Blip b = new RadarDraw.Blip();
        b.key = d.key + (kind == RadarDraw.PILOT ? "/pilot" : "");
        b.device = d.key;
        b.kind = kind;
        b.deg = RadarMath.bearing(myLat, myLon, lat, lon);
        b.r = b.target = Math.min(1, ScanService.distM(myLat, myLon, lat, lon) / range);
        b.fade = RadarMath.fade(age, 12_000, STALE_MS);
        b.mine = MyDevices.isMine(d.key);
        b.alert = kind == RadarDraw.DRONE && d.rid.emergency();
        return b;
    }

    // ---------------------------------------------------------------- finder

    private android.media.ToneGenerator tone;
    private long nextBeep = 0;

    private static String proximity(int rssi) {
        if (rssi >= -50) return "VERY CLOSE";
        if (rssi >= -65) return "CLOSE";
        if (rssi >= -78) return "NEAR";
        if (rssi >= -88) return "FAR";
        return "VERY FAR";
    }

    /** Beeps faster as the signal gets stronger. Runs only while a finder page is open. */
    private final Runnable beepLoop = new Runnable() {
        @Override
        public void run() {
            if (!screen.startsWith("find:")) return;
            Device d = findDevice(screen.substring(5));
            long now = System.currentTimeMillis();
            boolean sound = prefs.getBoolean(KEY_FIND_SOUND, true);
            if (d != null && sound && now - d.lastSeen < 6000 && now >= nextBeep) {
                try {
                    if (tone == null) tone = new android.media.ToneGenerator(android.media.AudioManager.STREAM_NOTIFICATION, 80);
                    tone.startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 60);
                } catch (Exception ignored) {
                }
                double f = Math.max(0, Math.min(1, (d.rssi + 100) / 70.0));   // -100 dBm -> 0, -30 dBm -> 1
                nextBeep = now + (long) (1600 - f * 1480);                    // 1.6 s down to 0.12 s
            }
            handler.postDelayed(this, 60);
        }
    };

    private void bigNumber(List<TermView.Row> rows, String text, int tok) {
        for (int i = 0; i < 5; i++) {
            StringBuilder sb = new StringBuilder();
            for (int k = 0; k < text.length(); k++) {
                if (k > 0) sb.append(' ');
                sb.append(glyph(text.charAt(k), i));
            }
            String line = sb.toString();
            int pad = Math.max(0, (W - line.length()) / 2);
            rows.add(new TermView.Row().add(spaces(pad), SEC0).add(line, tok).noPress());
        }
    }

    private void buildFinder(List<TermView.Row> rows, List<TermView.Img> imgs, String key) {
        final Device d = findDevice(key);
        if (d == null) {
            pageHeader(rows, imgs, "FINDER", "That device is no longer in the list");
            return;
        }
        String label = MyDevices.isMine(d.key) ? "★ " + sName(d, MyDevices.nickname(d.key, d.label())) : sName(d, d.label());
        pageHeader(rows, imgs, "FINDER", label);
        long now = System.currentTimeMillis();
        long ago = now - d.lastSeen;
        boolean live = ago < 6000;
        List<TermView.Row> c = new ArrayList<>();
        c.add(new TermView.Row().noPress());

        int tok = !live ? DIM : d.rssi >= -65 ? ALERT : d.rssi >= -78 ? HOT : SEC0;
        bigNumber(c, String.valueOf(d.rssi), tok);
        c.add(new TermView.Row().add(pad("", (W - 3) / 2) + "dBm", DIM, false).noPress());
        c.add(new TermView.Row().noPress());

        double f = Math.max(0, Math.min(1, (d.rssi + 100) / 70.0));
        int cells = W - 2;
        int on = live ? (int) Math.round(f * cells) : 0;
        for (int i = 0; i < 3; i++) {
            c.add(new TermView.Row().add(" ", SEC0).add(rep('█', on), tok).add(rep('░', cells - on), DIM).noPress());
        }
        c.add(new TermView.Row().add(" FAR" + spaces(cells - 8) + "NEAR", DIM, false).noPress());
        c.add(new TermView.Row().noPress());

        String prox = live ? proximity(d.rssi) : "NOT HEARD";
        c.add(new TermView.Row().add(spaces(Math.max(0, (W - prox.length() - 2) / 2)), SEC0)
                .add(" " + prox + " ", tok, true, true).noPress());
        int a3 = d.avgSince(now - 3000), a9 = d.avgSince(now - 9000);
        String trend;
        int trendTok;
        if (!live || a3 == Integer.MIN_VALUE || a9 == Integer.MIN_VALUE) { trend = "waiting for signal"; trendTok = DIM; }
        else if (a3 - a9 >= 3) { trend = "▲ GETTING CLOSER"; trendTok = HOT; }
        else if (a3 - a9 <= -3) { trend = "▼ GETTING FARTHER"; trendTok = SUB; }
        else { trend = "■ STEADY"; trendTok = SEC0; }
        c.add(center2(trend, trendTok));
        c.add(new TermView.Row().noPress());
        c.add(label("LAST").add(shortAge(ago) + " ago", live ? STN : DIM, false).noPress());
        c.add(label("BEST").add(d.bestRssi + " dBm", SEC0, false).noPress());
        c.add(label("RADIO").add(d.type == Device.WIFI ? "Wi-Fi (updates slowly)" : "Bluetooth", SEC0, false).noPress());
        c.add(new TermView.Row().noPress());

        boolean sound = prefs.getBoolean(KEY_FIND_SOUND, true);
        c.add(button("Sound: " + (sound ? "ON" : "OFF"), sound ? HOT : SEC0, () -> {
            prefs.edit().putBoolean(KEY_FIND_SOUND, !sound).apply();
            render(false);
        }));
        c.add(button("Device details", SEC0, () -> go("dev:" + d.key)));
        c.add(button("Stop finding", DIM, this::onBackPressed));
        c.add(new TermView.Row().noPress());
        for (String l : wrap("Walk slowly and turn in place: your body blocks the signal, so it's strongest "
                + "facing the device." + (d.type == Device.WIFI ? " Wi-Fi updates every 30 s or so; "
                + "Bluetooth is much faster for finding." : ""), W)) {
            c.add(new TermView.Row().add(l, DIM, false).noPress());
        }
        if (!store.scanning) c.add(new TermView.Row().add("The scanner is off: start it to find.", ALERT, false).noPress());
        c.add(new TermView.Row().noPress());
        frame(rows, c);
    }

    private static TermView.Row center2(String text, int tok) {
        String t = fit(text, W);
        return new TermView.Row().add(spaces(Math.max(0, (W - t.length()) / 2)), tok).add(t, tok, true).noPress();
    }

    // ---------------------------------------------------------------- following

    private List<Device> followCandidates() {
        List<Device> out = new ArrayList<>();
        for (Device d : store.snapshot()) if ((d.places.size() >= 2 || d.trackerWithYou) && !MyDevices.isMine(d.key)) out.add(d);
        Collections.sort(out, (a, b) -> {
            if (a.trackerWithYou != b.trackerWithYou) return a.trackerWithYou ? -1 : 1;
            if (a.following != b.following) return a.following ? -1 : 1;
            if (a.places.size() != b.places.size()) return b.places.size() - a.places.size();
            return Double.compare(b.followSpanM, a.followSpanM);
        });
        return out;
    }

    private int followingCount() {
        int n = 0;
        for (Device d : store.snapshot()) if ((d.following || d.trackerWithYou) && !MyDevices.isMine(d.key)) n++;
        return n;
    }

    private void buildFollowing(List<TermView.Row> rows, List<TermView.Img> imgs) {
        List<Device> list = followCandidates();
        int tails = 0;
        for (Device d : list) if (d.following || d.trackerWithYou) tails++;
        pageHeader(rows, imgs, "FOLLOWING", tails + " following you" + "  ·  "
                + (store.hasFix() ? "GPS fix" : "no GPS fix"));
        List<TermView.Row> c = new ArrayList<>();
        c.add(new TermView.Row().noPress());
        boolean alerts = prefs.getBoolean(ScanService.KEY_FOLLOW_ALERTS, true);
        c.add(button("Alerts: " + (alerts ? "ON" : "OFF"), alerts ? HOT : SEC0, () -> {
            prefs.edit().putBoolean(ScanService.KEY_FOLLOW_ALERTS, !alerts).apply();
            render(false);
        }));
        c.add(new TermView.Row().noPress());
        for (String l : wrap("A device heard at " + ScanService.FOLLOW_PLACES + "+ places at least "
                + (int) ScanService.FOLLOW_SPAN_M + " m apart within an hour is flagged as following you. "
                + "Your own devices are left out. Places need a GPS fix.", W)) {
            c.add(new TermView.Row().add(l, DIM, false).noPress());
        }
        c.add(new TermView.Row().noPress());
        if (list.isEmpty()) {
            for (String l : wrap("Nothing has been heard in more than one place yet.", W))
                c.add(new TermView.Row().add(l, DIM, false).noPress());
        }
        long now = System.currentTimeMillis();
        for (Device d : list) {
            final String key = d.key;
            boolean flag = d.following || d.trackerWithYou;
            int tok = flag ? ALERT : STN;
            String nm = d.trackerWithYou && !d.sigs.isEmpty() ? d.sigs.get(0) : sName(d, d.label());
            TermView.Row r1 = new TermView.Row().add(flag ? "⚠ " : "· ", tok)
                    .add(fit(nm, W - 2), tok, flag);
            String info = d.trackerWithYou
                    ? "tracker with you · " + ((now - d.trackerSince) / 60_000) + " min · last " + shortAge(now - d.lastSeen) + " ago"
                    : d.places.size() + " places · " + String.format(Locale.US, "%.1f km", d.followSpanM / 1000)
                    + " · last " + shortAge(now - d.lastSeen) + " ago";
            TermView.Row r2 = new TermView.Row().add(fit("  " + info, W), SEC0, false);
            TermView.Row r3 = new TermView.Row().add(fit("  " + sAddr(d.address) + (d.vendor.isEmpty() ? "" : "  " + d.vendor), W), DIM, false);
            for (TermView.Row r : new TermView.Row[]{r1, r2, r3}) {
                r.tap = col -> go("dev:" + key);
                r.pressTok = SEC0;
                c.add(r);
            }
        }
        c.add(new TermView.Row().noPress());
        frame(rows, c);
    }

    // ---------------------------------------------------------------- baselines

    private boolean newOnly() {
        return prefs.getBoolean(KEY_NEWONLY, false) && Baselines.anyOn();
    }

    private void learnHere() {
        String cur = Baselines.learning();
        if (cur != null) {
            Baselines.stopLearning();
            render(false);
            showMessage("Stopped learning " + cur, HOT);
            return;
        }
        textDialog("LEARN THIS PLACE", "Name this place, e.g. Home or Work. Everything with a fixed address "
                + "heard while learning becomes normal here. Leave it learning for a while, then stop it.", "", false, v -> {
            if (v.isEmpty()) return false;
            Baselines.startLearning(v, store.snapshot());
            if (!store.scanning) toggleScan();
            render(false);
            showMessage("Learning " + v + "…", HOT);
            return true;
        });
    }

    private void buildBaselines(List<TermView.Row> rows, List<TermView.Img> imgs) {
        List<Baselines.Base> all = Baselines.all();
        String learning = Baselines.learning();
        pageHeader(rows, imgs, "BASELINES", learning != null ? "Learning " + learning + "…"
                : Baselines.onCount() + " on  ·  anything else is NEW");
        List<TermView.Row> c = new ArrayList<>();
        c.add(new TermView.Row().noPress());
        c.add(button(learning != null ? "Stop learning " + learning : "Learn this place", HOT, this::learnHere));
        boolean no = prefs.getBoolean(KEY_NEWONLY, false);
        c.add(button("Lists show: " + (no ? "NEW ONLY" : "EVERYTHING"), no ? HOT : SEC0, () -> {
            prefs.edit().putBoolean(KEY_NEWONLY, !no).apply();
            render(false);
        }));
        c.add(new TermView.Row().noPress());
        for (String l : wrap("A baseline is what's normal at a place. With one on, devices it doesn't know are "
                + "tagged NEW. Random-address devices (most phones) aren't learned: their address keeps changing.", W)) {
            c.add(new TermView.Row().add(l, DIM, false).noPress());
        }
        c.add(new TermView.Row().noPress());
        if (all.isEmpty()) {
            c.add(new TermView.Row().add("No baselines yet.", DIM, false).noPress());
        }
        for (final Baselines.Base b : all) {
            boolean isL = b.name.equals(learning);
            String tag = isL ? "[LEARNING]" : b.on ? "[ON]" : "[OFF]";
            String num = b.keys.size() + " devices";
            TermView.Row r = new TermView.Row().add(" ► ", HOT)
                    .add(pad(fit(b.name, W - 3 - tag.length() - 1), W - 3 - tag.length()), b.on ? STN : DIM)
                    .add(tag, isL ? ALERT : b.on ? HOT : DIM);
            TermView.Row r2 = new TermView.Row().add("   " + num, SEC0, false);
            TermView.Tap t = col -> baselineMenu(b.name);
            r.tap = t;
            r2.tap = t;
            r.pressTok = SEC0;
            r2.pressTok = SEC0;
            c.add(r);
            c.add(r2);
        }
        c.add(new TermView.Row().noPress());
        frame(rows, c);
    }

    private void baselineMenu(String name) {
        Baselines.Base b = null;
        for (Baselines.Base x : Baselines.all()) if (x.name.equals(name)) b = x;
        if (b == null) return;
        final boolean on = b.on;
        String[] opts = {on ? "Switch off" : "Switch on", "Learn more here", "Delete"};
        new AlertDialog.Builder(this).setTitle(name).setItems(opts, (dlg, which) -> {
            if (which == 0) {
                Baselines.toggle(name);
                render(false);
            } else if (which == 1) {
                Baselines.startLearning(name, store.snapshot());
                if (!store.scanning) toggleScan();
                render(false);
                showMessage("Learning " + name + "…", HOT);
            } else {
                confirm("Delete the baseline \"" + name + "\"?", () -> {
                    Baselines.delete(name);
                    render(false);
                });
            }
        }).show();
    }

    // ---------------------------------------------------------------- ATAK

    private void toggleAtak() {
        boolean on = !prefs.getBoolean(ScanService.KEY_ATAK, false);
        prefs.edit().putBoolean(ScanService.KEY_ATAK, on).apply();
        if (on && store.scanning) LocalTak.start();
        if (!on) LocalTak.stop();
        if (on && !isInstalled("com.atakmap.app.civ") && !isInstalled("com.atakmap.app")) {
            showMessage("ATAK not found on this phone. Markers will wait for it.", ALERT);
        } else {
            showMessage(on ? "Send to ATAK on: 127.0.0.1:" + LocalTak.PORT : "Send to ATAK off", HOT);
        }
        render(false);
    }

    private boolean isInstalled(String pkg) {
        try {
            getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private String atakStatus() {
        if (!prefs.getBoolean(ScanService.KEY_ATAK, false)) return "off";
        if (!store.scanning) return "on · starts with the scanner";
        if (LocalTak.error != null && !LocalTak.listening()) return "error: " + LocalTak.error;
        int n = LocalTak.clients();
        return n > 0 ? "ATAK connected" : "waiting for ATAK";
    }

    // ---------------------------------------------------------------- sessions & export

    private void newSession() {
        textDialog("NEW SESSION", "Name this run, e.g. \"Drive to work\". Starting a session clears the list; "
                + "export first if you want to keep what's there.", "", false, v -> {
            store.clear();
            store.sessionName = v;
            prefs.edit().putString(KEY_SESSION, v).apply();
            render(false);
            showMessage(v.isEmpty() ? "New session started" : "Session: " + v, HOT);
            return true;
        });
    }

    private String fileBase() {
        String n = store.sessionName.isEmpty() ? "session" : store.sessionName;
        n = n.replaceAll("[^A-Za-z0-9 _-]", "").trim().replace(' ', '_');
        if (n.isEmpty()) n = "session";
        return "PocketRecon_" + n + "_" + new SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(new Date());
    }

    private static String csv(String s) {
        if (s == null) return "";
        if (s.contains(",") || s.contains("\"") || s.contains("\n")) return "\"" + s.replace("\"", "\"\"") + "\"";
        return s;
    }

    private static String iso(long ms) {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return f.format(new Date(ms));
    }

    private String exportCsv(List<Device> all) {
        StringBuilder b = new StringBuilder("type,address,name,my_nickname,vendor,categories,matched,random_address,"
                + "rssi,best_rssi,first_seen_utc,last_seen_utc,times_heard,watch_match,new,following_you,places,"
                + "span_m,last_lat,last_lon\n");
        for (Device d : all) {
            b.append(d.type == Device.WIFI ? "wifi" : "ble").append(',')
                    .append(sAddr(d.address)).append(',')
                    .append(csv(safe() ? sName(d, "") : d.name)).append(',')
                    .append(csv(MyDevices.isMine(d.key) && !safe() ? MyDevices.nickname(d.key, "") : "")).append(',')
                    .append(csv(d.vendor)).append(',')
                    .append(csv(String.join("; ", d.cats))).append(',')
                    .append(csv(String.join("; ", d.sigs))).append(',')
                    .append(d.randomMac).append(',')
                    .append(d.rssi).append(',').append(d.bestRssi).append(',')
                    .append(iso(d.firstSeen)).append(',').append(iso(d.lastSeen)).append(',')
                    .append(d.seenCount).append(',')
                    .append(csv(d.watchMatch == null ? "" : d.watchMatch)).append(',')
                    .append(Baselines.isNew(d)).append(',')
                    .append(d.following).append(',')
                    .append(d.places.size()).append(',')
                    .append(Math.round(d.followSpanM)).append(',')
                    .append(Double.isNaN(d.lastLat) ? "" : String.format(Locale.US, "%.6f", d.lastLat)).append(',')
                    .append(Double.isNaN(d.lastLon) ? "" : String.format(Locale.US, "%.6f", d.lastLon)).append('\n');
        }
        return b.toString();
    }

    private String exportJson(List<Device> all) throws org.json.JSONException {
        org.json.JSONObject root = new org.json.JSONObject();
        root.put("app", "PocketRecon " + versionName());
        root.put("session", store.sessionName);
        root.put("session_start_utc", iso(store.sessionStart));
        root.put("exported_utc", iso(System.currentTimeMillis()));
        org.json.JSONArray arr = new org.json.JSONArray();
        for (Device d : all) {
            org.json.JSONObject o = new org.json.JSONObject();
            o.put("type", d.type == Device.WIFI ? "wifi" : "ble");
            o.put("address", sAddr(d.address));
            o.put("name", safe() ? sName(d, "") : d.name);
            if (MyDevices.isMine(d.key) && !safe()) o.put("my_nickname", MyDevices.nickname(d.key, ""));
            o.put("vendor", d.vendor);
            o.put("details", d.detail);
            o.put("categories", new org.json.JSONArray(d.cats));
            o.put("matched", new org.json.JSONArray(d.sigs));
            o.put("random_address", d.randomMac);
            if (d.companyId >= 0) o.put("ble_company_id", String.format(Locale.US, "0x%04X", d.companyId));
            if (!d.services.isEmpty()) o.put("ble_services", new org.json.JSONArray(d.services));
            o.put("rssi", d.rssi);
            o.put("best_rssi", d.bestRssi);
            o.put("first_seen_utc", iso(d.firstSeen));
            o.put("last_seen_utc", iso(d.lastSeen));
            o.put("times_heard", d.seenCount);
            if (d.watchMatch != null) o.put("watch_match", d.watchMatch);
            o.put("new", Baselines.isNew(d));
            o.put("following_you", d.following);
            org.json.JSONArray pl = new org.json.JSONArray();
            for (double[] p : d.places) {
                org.json.JSONObject po = new org.json.JSONObject();
                po.put("lat", Math.round(p[0] * 1e6) / 1e6);
                po.put("lon", Math.round(p[1] * 1e6) / 1e6);
                po.put("utc", iso((long) p[2]));
                pl.put(po);
            }
            o.put("places", pl);
            arr.put(o);
        }
        root.put("devices", arr);
        root.put("note", "Places are where this phone heard each device, not where the device was. Categories and matches are best guesses.");
        return root.toString(1);
    }

    private static String kmlEsc(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private String exportKml(List<Device> all) {
        StringBuilder b = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<kml xmlns=\"http://www.opengis.net/kml/2.2\"><Document>\n"
                + "<name>" + kmlEsc(fileBase()) + "</name>\n"
                + "<description>Where this phone heard each device (PocketRecon). Best guesses only.</description>\n"
                + "<Style id=\"tail\"><IconStyle><color>ff2020ff</color></IconStyle><LineStyle><color>ff2020ff</color><width>3</width></LineStyle></Style>\n"
                + "<Style id=\"watch\"><IconStyle><color>ff00a5ff</color></IconStyle></Style>\n"
                + "<Style id=\"dev\"><IconStyle><color>ff00ffff</color></IconStyle></Style>\n");
        int n = 0;
        for (Device d : all) {
            if (Double.isNaN(d.lastLat)) continue;
            n++;
            String style = d.following ? "tail" : d.watchMatch != null ? "watch" : "dev";
            String nm = sName(d, MyDevices.isMine(d.key) ? MyDevices.nickname(d.key, d.label()) : d.label());
            String desc = (d.type == Device.WIFI ? "Wi-Fi " : "BLE ") + sAddr(d.address)
                    + (d.vendor.isEmpty() ? "" : "\nVendor: " + d.vendor)
                    + "\nCategory: " + (d.cats.isEmpty() ? Signatures.UNMATCHED : String.join(", ", d.cats))
                    + "\nBest " + d.bestRssi + " dBm, heard " + d.seenCount + " times"
                    + "\nLast heard " + iso(d.lastSeen)
                    + (d.following ? "\nFOLLOWING YOU: " + d.places.size() + " places" : "");
            b.append("<Placemark><name>").append(kmlEsc(nm)).append("</name><styleUrl>#").append(style)
                    .append("</styleUrl><description>").append(kmlEsc(desc)).append("</description>")
                    .append("<Point><coordinates>").append(String.format(Locale.US, "%.6f,%.6f,0", d.lastLon, d.lastLat))
                    .append("</coordinates></Point></Placemark>\n");
            if (d.places.size() >= 2) {
                b.append("<Placemark><name>").append(kmlEsc(nm)).append(" (places heard)</name><styleUrl>#")
                        .append(d.following ? "tail" : "dev").append("</styleUrl><LineString><coordinates>");
                for (double[] p : d.places) b.append(String.format(Locale.US, "%.6f,%.6f,0 ", p[1], p[0]));
                b.append("</coordinates></LineString></Placemark>\n");
            }
        }
        b.append("</Document></kml>\n");
        if (n == 0) return null;
        return b.toString();
    }

    /** Saves to Downloads/PocketRecon. Returns the content Uri (to share), or null on failure. */
    private Uri saveDownload(String name, String mime, String text) {
        byte[] data = text.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                android.content.ContentValues cv = new android.content.ContentValues();
                cv.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name);
                cv.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime);
                cv.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "Download/PocketRecon");
                Uri u = getContentResolver().insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                if (u == null) return null;
                try (java.io.OutputStream os = getContentResolver().openOutputStream(u)) {
                    if (os == null) return null;
                    os.write(data);
                }
                return u;
            } else {
                java.io.File dir = getExternalFilesDir("exports");
                if (dir == null) return null;
                java.io.File f = new java.io.File(dir, name);
                try (java.io.FileOutputStream os = new java.io.FileOutputStream(f)) {
                    os.write(data);
                }
                return Uri.fromFile(f);
            }
        } catch (Exception e) {
            return null;
        }
    }

    /** which: "csv", "json", "kml" or "all". */
    private void export(String which) {
        List<Device> all = store.snapshot();
        if (all.isEmpty()) {
            showMessage("Nothing to export yet", DIM);
            return;
        }
        for (Device d : all) Signatures.classify(d);
        String base = fileBase();
        ArrayList<Uri> saved = new ArrayList<>();
        List<String> names = new ArrayList<>();
        try {
            if (which.equals("csv") || which.equals("all")) {
                Uri u = saveDownload(base + ".csv", "text/csv", exportCsv(all));
                if (u != null) { saved.add(u); names.add(base + ".csv"); }
            }
            if (which.equals("json") || which.equals("all")) {
                Uri u = saveDownload(base + ".json", "application/json", exportJson(all));
                if (u != null) { saved.add(u); names.add(base + ".json"); }
            }
            if (which.equals("kml") || which.equals("all")) {
                String k = exportKml(all);
                if (k == null) {
                    if (which.equals("kml")) { showMessage("No GPS positions yet, so no map to export", ALERT); return; }
                } else {
                    Uri u = saveDownload(base + ".kml", "application/vnd.google-earth.kml+xml", k);
                    if (u != null) { saved.add(u); names.add(base + ".kml"); }
                }
            }
        } catch (Exception e) {
            showMessage("Export failed: " + e.getMessage(), ALERT);
            return;
        }
        if (saved.isEmpty()) {
            showMessage("Couldn't save the file", ALERT);
            return;
        }
        String where = Build.VERSION.SDK_INT >= 29 ? "Downloads/PocketRecon" : "the app's exports folder";
        new AlertDialog.Builder(this)
                .setTitle("Saved " + saved.size() + (saved.size() == 1 ? " file" : " files"))
                .setMessage("In " + where + ":\n\n" + String.join("\n", names))
                .setPositiveButton("Share", (dlg, w) -> {
                    Intent i;
                    if (saved.size() == 1) {
                        i = new Intent(Intent.ACTION_SEND);
                        i.putExtra(Intent.EXTRA_STREAM, saved.get(0));
                    } else {
                        i = new Intent(Intent.ACTION_SEND_MULTIPLE);
                        i.putParcelableArrayListExtra(Intent.EXTRA_STREAM, saved);
                    }
                    i.setType("*/*");
                    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    try {
                        startActivity(Intent.createChooser(i, "Share PocketRecon export"));
                    } catch (Exception e) {
                        showMessage("No app to share with", ALERT);
                    }
                })
                .setNegativeButton("OK", null)
                .show();
    }

    // ---------------------------------------------------------------- scan health

    private void buildHealth(List<TermView.Row> rows, List<TermView.Img> imgs) {
        long now = System.currentTimeMillis();
        long wi = ScanService.wifiIntervalNow;
        String st = Health.status(wi);
        pageHeader(rows, imgs, "SCAN HEALTH", "Is the scanner hearing things?");
        List<TermView.Row> c = new ArrayList<>();
        c.add(new TermView.Row().noPress());
        int tok = st.equals(Health.HEALTHY) ? STN : st.equals(Health.STOPPED) ? DIM : ALERT;
        c.add(label("STATE").add(" " + st + " ", tok, true, true));
        for (String l : wrap(Health.advice(st), W)) c.add(new TermView.Row().add(l, SUB, false).noPress());
        c.add(new TermView.Row().noPress());

        c.add(new TermView.Row().add("── WI-FI " + rep('─', W - 9), SEC0).noPress());
        kv(c, "EVERY", (wi / 1000) + " s asked (" + ScanService.PRESETS[preset()] + ")", SEC0);
        kv(c, "ASKED", Health.wifiRequests + " scans · " + Health.wifiRejected + " turned down", Health.wifiRejected > 0 ? HOT : SEC0);
        kv(c, "RESULTS", Health.wifiFresh + " fresh · " + Health.wifiCached + " reused", SEC0);
        kv(c, "LAST NEW", Health.lastFresh == 0 ? "none yet" : shortAge(now - Health.lastFresh) + " ago",
                Health.lastFresh == 0 || now - Health.lastFresh > 3 * wi ? ALERT : STN);
        long gap = Health.avgFreshGap();
        if (gap > 0) kv(c, "REALLY", "a fresh scan every " + shortAge(gap) + " on average", SEC0);
        c.add(new TermView.Row().noPress());

        c.add(new TermView.Row().add("── BLUETOOTH " + rep('─', W - 13), SEC0).noPress());
        kv(c, "HEARD", Health.blePerMinute() + " broadcasts in the last minute", STN);
        kv(c, "TOTAL", Health.bleCallbacks + " broadcasts this run", SEC0);
        kv(c, "LAST", Health.lastAdv == 0 ? "none yet" : shortAge(now - Health.lastAdv) + " ago",
                Health.lastAdv == 0 || now - Health.lastAdv > 60_000 ? ALERT : STN);
        kv(c, "STARTS", Health.bleStarts + " (it restarts every 10 min on purpose)", SEC0);
        if (Health.bleFails > 0) kv(c, "FAILED", Health.bleFails + " times, last code " + Health.lastBleError
                + " " + bleErrorText(Health.lastBleError), ALERT);
        c.add(new TermView.Row().noPress());

        c.add(new TermView.Row().add("── SERVICE " + rep('─', W - 11), SEC0).noPress());
        kv(c, "RUNNING", Health.serviceStart == 0 ? "no" : "for " + shortAge(now - Health.serviceStart), Health.serviceStart == 0 ? DIM : STN);
        kv(c, "RUNS", Health.serviceStarts + " since the app opened", SEC0);
        kv(c, "KEPT", store.snapshot().size() + " devices in memory", SEC0);
        kv(c, "BATTERY", batteryOk() ? "not limited" : "Android may pause scans: CONFIG 4", batteryOk() ? SEC0 : ALERT);
        c.add(new TermView.Row().noPress());
        for (String l : wrap("Fresh means Android really scanned. Reused means it handed back the last results, which happens when it throttles Wi-Fi.", W))
            c.add(new TermView.Row().add(l, DIM, false).noPress());
        c.add(new TermView.Row().noPress());
        frame(rows, c);
    }

    private static String bleErrorText(int code) {
        switch (code) {
            case 1: return "(already running)";
            case 2: return "(phone couldn't register the scan)";
            case 3: return "(Bluetooth internal error)";
            case 4: return "(not supported)";
            case 5: return "(out of hardware resources)";
            case 6: return "(started too often; Android paused it)";
            default: return "";
        }
    }

    // ---------------------------------------------------------------- mute rules

    private void buildMutes(List<TermView.Row> rows, List<TermView.Img> imgs) {
        List<String> rules = Watchlist.muteRules();
        pageHeader(rows, imgs, "MUTE RULES", rules.size() + (rules.size() == 1 ? " rule" : " rules"));
        List<TermView.Row> c = new ArrayList<>();
        c.add(new TermView.Row().noPress());
        for (String l : wrap("Anything matching a mute rule never alerts: not a watch hit, tracker, following or drone alert. "
                + "It still shows in the lists and exports. A mute beats a watch entry.", W))
            c.add(new TermView.Row().add(l, DIM, false).noPress());
        c.add(new TermView.Row().noPress());
        for (String l : wrap("Patterns work like the watchlist: AA:BB:CC for a maker prefix, cat:Audio for a category, any other text matches a name or vendor.", W))
            c.add(new TermView.Row().add(l, DIM, false).noPress());
        c.add(new TermView.Row().noPress());
        c.add(button("Add a mute rule", HOT, () -> textDialog("ADD MUTE RULE",
                "A maker prefix (AA:BB:CC), cat:Category, or text in a name or vendor.", "", false, v -> {
                    Watchlist.addMuteRule(v);
                    rematchAll();
                    render(false);
                    return true;
                })));
        c.add(new TermView.Row().noPress());
        if (rules.isEmpty()) for (String l : wrap("No mute rules yet. Open a device and pick Mute everything like this.", W))
            c.add(new TermView.Row().add(l, DIM, false).noPress());
        long now = System.currentTimeMillis();
        for (final String r : rules) {
            int n = 0;
            for (Device d : store.snapshot()) if (inView(d, now) && r.equals(Watchlist.muteRuleMatch(d))) n++;
            TermView.Row row = new TermView.Row().add("× ", ALERT).add(pad(fit(r, W - 12), W - 12), STN, true)
                    .add(String.format(Locale.US, "%8s", n + " now"), DIM, false);
            row.tap = col -> confirm("Remove the mute rule \"" + r + "\"?", () -> {
                Watchlist.removeMuteRule(r);
                render(false);
            });
            row.pressTok = SEC0;
            c.add(row);
        }
        c.add(new TermView.Row().noPress());
        frame(rows, c);
    }

    /** Offers mute rules that would cover this device and others like it. */
    private void muteLike(Device d) {
        List<String> labels = new ArrayList<>(), values = new ArrayList<>();
        if (!d.randomMac && d.address.length() >= 8) {
            labels.add("Maker prefix " + d.address.substring(0, 8) + (d.vendor.isEmpty() ? "" : " (" + d.vendor + ")"));
            values.add(d.address.substring(0, 8));
        }
        if (!d.name.isEmpty()) {
            labels.add("Name containing \"" + (safe() ? "(hidden)" : d.name) + "\"");
            values.add(d.name);
        }
        if (!d.vendor.isEmpty() && !d.randomMac) {
            labels.add("Vendor \"" + d.vendor + "\"");
            values.add(d.vendor);
        }
        for (String cat : d.cats) {
            labels.add("Everything in " + cat);
            values.add("cat:" + cat);
        }
        if (labels.isEmpty()) {
            showMessage("Nothing to build a rule from. Use Mute this device.", DIM);
            return;
        }
        new AlertDialog.Builder(this).setTitle("Mute everything like this")
                .setItems(labels.toArray(new String[0]), (dlg, which) -> {
                    String v = values.get(which);
                    Watchlist.addMuteRule(v);
                    rematchAll();
                    showMessage("Muted: " + labels.get(which), HOT);
                    render(false);
                })
                .setNegativeButton("Cancel", null).show();
    }

    // ---------------------------------------------------------------- session report

    /** A plain-English write-up of what this session heard. ai = add a prompt for an AI to summarize it. */
    private void sessionReport(boolean ai) {
        List<Device> all = store.snapshot();
        if (all.isEmpty()) {
            showMessage("Nothing heard yet", DIM);
            return;
        }
        for (Device d : all) Signatures.classify(d);
        String text = buildReport(all);
        if (ai) {
            text = "Below is a session report from PocketRecon, a receive-only Wi-Fi and Bluetooth scanner for Android. "
                    + "Please summarize it in plain language: what kind of place this looks like, what stands out, anything "
                    + "that kept showing up, and anything worth a second look. Use only the data below. Signal strength is "
                    + "not distance or direction, names and vendors are best guesses, and phones change their addresses, "
                    + "so one gadget can look like several. Don't guess who owns anything or what anyone intends.\n\n" + text;
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("PocketRecon report", text));
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_SUBJECT, "PocketRecon session report");
            i.putExtra(Intent.EXTRA_TEXT, text);
            try {
                startActivity(Intent.createChooser(i, "Send to an AI app"));
                showMessage("Report copied too, ready to paste", HOT);
            } catch (Exception e) {
                showMessage("Copied. Paste it into your AI app.", HOT);
            }
            return;
        }
        String name = fileBase() + "_report.txt";
        Uri u = saveDownload(name, "text/plain", text);
        if (u == null) {
            showMessage("Couldn't save the report", ALERT);
            return;
        }
        final String body = text;
        new AlertDialog.Builder(this)
                .setTitle("Saved the report")
                .setMessage("In " + (Build.VERSION.SDK_INT >= 29 ? "Downloads/PocketRecon" : "the app's exports folder") + ":\n\n" + name)
                .setPositiveButton("Share", (dlg, w) -> {
                    Intent i = new Intent(Intent.ACTION_SEND);
                    i.setType("text/plain");
                    i.putExtra(Intent.EXTRA_TEXT, body);
                    try {
                        startActivity(Intent.createChooser(i, "Share the report"));
                    } catch (Exception e) {
                        showMessage("No app to share with", ALERT);
                    }
                })
                .setNegativeButton("OK", null).show();
    }

    private String buildReport(List<Device> all) {
        long now = System.currentTimeMillis();
        SimpleDateFormat df = new SimpleDateFormat("EEE MMM d yyyy, h:mm a", Locale.US);
        SimpleDateFormat tf = new SimpleDateFormat("h:mm a", Locale.US);
        StringBuilder b = new StringBuilder();
        long first = Long.MAX_VALUE, last = 0;
        int wifi = 0, ble = 0, random = 0, vendors = 0;
        java.util.TreeMap<String, Integer> cats = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Device d : all) {
            if (d.firstSeen > 0) first = Math.min(first, d.firstSeen);
            last = Math.max(last, d.lastSeen);
            if (d.type == Device.WIFI) wifi++; else ble++;
            if (d.randomMac) random++;
            if (!d.vendor.isEmpty() && !d.randomMac) vendors++;
            if (d.cats.isEmpty()) cats.merge("Unknown", 1, Integer::sum);
            for (String c : d.cats) cats.merge(c, 1, Integer::sum);
        }
        b.append("POCKETRECON SESSION REPORT\n");
        b.append("==========================\n");
        b.append("Session:  ").append(store.sessionName.isEmpty() ? "unnamed" : store.sessionName).append('\n');
        b.append("Made:     ").append(df.format(new Date(now))).append('\n');
        if (first < Long.MAX_VALUE) b.append("Covers:   ").append(df.format(new Date(first))).append(" to ").append(tf.format(new Date(last)))
                .append(" (").append(shortAge(last - first)).append(")\n");
        b.append("App:      PocketRecon ").append(versionName()).append(", receive-only").append(safe() ? ", Safe mode (names and addresses hidden)" : "").append("\n\n");

        b.append("TOTALS\n");
        b.append("- ").append(all.size()).append(" devices kept: ").append(wifi).append(" Wi-Fi, ").append(ble).append(" Bluetooth\n");
        b.append("- ").append(random).append(" use random (private) addresses; ").append(vendors).append(" have a known maker\n\n");

        b.append("WORTH A LOOK\n");
        int flagged = 0;
        for (Device d : all) {
            if (MyDevices.isMine(d.key)) continue;
            String why = null;
            if (d.trackerWithYou) why = "tracker stayed with you for " + ((now - d.trackerSince) / 60_000) + " min";
            else if (d.following) why = "heard at " + d.places.size() + " places over " + String.format(Locale.US, "%.1f km", d.followSpanM / 1000);
            else if (d.rid != null) why = "drone (Remote ID)" + (d.rid.hasPos() && store.hasFix()
                    ? ", " + RemoteId.dist(ScanService.distM(store.phoneLat, store.phoneLon, d.rid.lat, d.rid.lon)) + " away" : "")
                    + (d.rid.emergency() ? ", EMERGENCY" : "");
            else if (d.watchMatch != null && !Watchlist.isSilenced(d)) why = "watchlist hit (" + d.watchMatch + ")";
            if (why == null) continue;
            flagged++;
            b.append("- ").append(reportName(d)).append(": ").append(why).append('\n');
        }
        if (flagged == 0) b.append("- Nothing flagged: no trackers with you, nothing following, no drones, no watch hits.\n");
        b.append('\n');

        b.append("SAFETY CATEGORIES\n");
        int safetyAny = 0;
        for (String cat : Signatures.SAFETY_FIRST) {
            List<Device> in = new ArrayList<>();
            for (Device d : all) if (d.cats.contains(cat) && !MyDevices.isMine(d.key)) in.add(d);
            if (in.isEmpty()) continue;
            safetyAny++;
            Collections.sort(in, (x, y) -> Integer.compare(y.bestRssi, x.bestRssi));
            b.append("- ").append(cat).append(": ").append(in.size()).append('\n');
            for (int i = 0; i < Math.min(5, in.size()); i++) {
                Device d = in.get(i);
                b.append("    ").append(reportName(d)).append(" · best ").append(d.bestRssi).append(" dBm · heard ")
                        .append(d.seenCount).append("x").append(d.sigs.isEmpty() ? "" : " · " + d.sigs.get(0)).append('\n');
            }
        }
        if (safetyAny == 0) b.append("- None heard.\n");
        b.append('\n');

        b.append("ALL CATEGORIES\n");
        List<java.util.Map.Entry<String, Integer>> ce = new ArrayList<>(cats.entrySet());
        Collections.sort(ce, (x, y) -> Integer.compare(y.getValue(), x.getValue()));
        for (java.util.Map.Entry<String, Integer> e : ce) b.append("- ").append(e.getKey()).append(": ").append(e.getValue()).append('\n');
        b.append('\n');

        List<Device> strong = new ArrayList<>(all);
        Collections.sort(strong, (x, y) -> Integer.compare(y.bestRssi, x.bestRssi));
        b.append("STRONGEST SIGNALS (closest, roughly)\n");
        for (int i = 0; i < Math.min(10, strong.size()); i++) {
            Device d = strong.get(i);
            b.append("- ").append(d.bestRssi).append(" dBm  ").append(reportName(d))
                    .append(d.cats.isEmpty() ? "" : " · " + d.cats.get(0)).append('\n');
        }
        b.append('\n');

        List<Device> stay = new ArrayList<>();
        for (Device d : all) if (d.firstSeen > 0 && d.lastSeen - d.firstSeen >= 30 * 60_000L && !MyDevices.isMine(d.key)) stay.add(d);
        Collections.sort(stay, (x, y) -> Long.compare(y.lastSeen - y.firstSeen, x.lastSeen - x.firstSeen));
        b.append("KEPT SHOWING UP (heard over 30+ minutes)\n");
        if (stay.isEmpty()) b.append("- None.\n");
        for (int i = 0; i < Math.min(10, stay.size()); i++) {
            Device d = stay.get(i);
            b.append("- ").append(reportName(d)).append(" · ").append(shortAge(d.lastSeen - d.firstSeen))
                    .append(" · heard ").append(d.seenCount).append("x\n");
        }
        b.append('\n');

        if (Baselines.onCount() > 0) {
            int fresh = 0;
            for (Device d : all) if (Baselines.isNew(d)) fresh++;
            b.append("BASELINE\n- ").append(fresh).append(" of ").append(all.size()).append(" aren't in any baseline (NEW)\n\n");
        }

        b.append("SCAN HEALTH\n");
        b.append("- State: ").append(Health.status(ScanService.wifiIntervalNow)).append('\n');
        b.append("- Wi-Fi: ").append(Health.wifiFresh).append(" fresh scans, ").append(Health.wifiCached).append(" reused, ")
                .append(Health.wifiRejected).append(" turned down by Android\n");
        b.append("- Bluetooth: ").append(Health.bleCallbacks).append(" broadcasts heard this run\n\n");

        b.append("KEEP IN MIND\n");
        b.append("- PocketRecon only listens. It never connects to or pairs with anything.\n");
        b.append("- Signal strength hints at distance; it is not a distance or a direction.\n");
        b.append("- Phones and many gadgets change their address, so one gadget can show up as several.\n");
        b.append("- Names, makers and categories are best guesses from what each device broadcasts.\n");
        b.append("- Not hearing something doesn't prove it isn't there. Android limits Wi-Fi scans to about 4 every 2 minutes.\n");
        return b.toString();
    }

    private String reportName(Device d) {
        String n = d.label();
        if (MyDevices.isMine(d.key)) n = MyDevices.nickname(d.key, n);
        return sName(d, n) + " [" + (d.type == Device.WIFI ? "Wi-Fi " : "BT ") + sAddr(d.address) + "]";
    }

    // ---------------------------------------------------------------- scan presets

    private int preset() {
        int p = prefs.getInt(ScanService.KEY_PRESET, 0);
        return p >= 0 && p < ScanService.PRESETS.length ? p : 0;
    }

    private void cyclePreset() {
        int p = (preset() + 1) % ScanService.PRESETS.length;
        prefs.edit().putInt(ScanService.KEY_PRESET, p).apply();
        String what = p == 0 ? "Wi-Fi every 30 s, fast Bluetooth, GPS every 10 s"
                : p == 1 ? "Wi-Fi every 30 s, fast Bluetooth, GPS every 5 s"
                : "Wi-Fi every 2 min, low-power Bluetooth, GPS every minute";
        if (store.scanning) {
            stopService(new Intent(this, ScanService.class));
            handler.postDelayed(this::startScanner, 600);
        }
        showMessage(ScanService.PRESETS[p] + ": " + what, HOT);
        render(false);
    }



    // ---------------------------------------------------------------- ATAK auto-send

    private void buildAtakCats(List<TermView.Row> rows, List<TermView.Img> imgs) {
        java.util.Set<String> sel = new java.util.HashSet<>(prefs.getStringSet(ScanService.KEY_ATAK_CATS, new java.util.HashSet<>()));
        pageHeader(rows, imgs, "AUTO-SEND TO ATAK", sel.isEmpty() ? "Nothing sent automatically" : sel.size() + " categories go to the map");
        List<TermView.Row> c = new ArrayList<>();
        c.add(new TermView.Row().noPress());
        for (String l : wrap("Checked categories are sent to ATAK on their own, as cyan markers, refreshed once a minute "
                + "while they're heard. Your own devices are never sent. Needs ATAK 1 Send to ATAK on and a GPS fix.", W)) {
            c.add(new TermView.Row().add(l, DIM, false).noPress());
        }
        c.add(new TermView.Row().noPress());
        c.add(button("Safety set (trackers, emergency, CCTV...)", HOT, () -> {
            java.util.Set<String> s2 = new java.util.HashSet<>(java.util.Arrays.asList(Signatures.SAFETY_FIRST));
            prefs.edit().putStringSet(ScanService.KEY_ATAK_CATS, s2).apply();
            render(false);
        }));
        c.add(button("Clear all", SEC0, () -> {
            prefs.edit().putStringSet(ScanService.KEY_ATAK_CATS, new java.util.HashSet<>()).apply();
            render(false);
        }));
        c.add(new TermView.Row().noPress());
        for (final String cat : Signatures.displayOrder()) {
            boolean on = sel.contains(cat);
            TermView.Row r = new TermView.Row().add(on ? "[x] " : "[ ] ", on ? HOT : SEC0)
                    .add(Signatures.code(cat) + " ", SUB, false).add(cat, on ? HOT : STN, on);
            r.tap = col -> {
                java.util.Set<String> s2 = new java.util.HashSet<>(prefs.getStringSet(ScanService.KEY_ATAK_CATS, new java.util.HashSet<>()));
                if (!s2.remove(cat)) s2.add(cat);
                prefs.edit().putStringSet(ScanService.KEY_ATAK_CATS, s2).apply();
                render(false);
            };
            r.pressTok = SEC0;
            c.add(r);
        }
        c.add(new TermView.Row().noPress());
        frame(rows, c);
    }

    // ---------------------------------------------------------------- watchlist

    private void buildWatchlist(List<TermView.Row> rows, List<TermView.Img> imgs) {
        List<String> entries = Watchlist.entries();
        pageHeader(rows, imgs, "WATCHLIST", entries.size() + (entries.size() == 1 ? " entry" : " entries")
                + "  ·  alerts when heard");
        List<TermView.Row> c = new ArrayList<>();
        c.add(new TermView.Row().noPress());
        c.add(button("Add entry", HOT, this::addWatchEntry));
        c.add(button("Watch a category", HOT, () -> go("pickcat:watch")));
        c.add(button("Watch hits", SEC0, () -> { markAlertSeen(); go("list:watch"); }));
        int muted = Watchlist.mutedCount();
        if (muted > 0) c.add(button("Unmute all (" + muted + ")", SEC0, this::unmuteAll));
        c.add(new TermView.Row().noPress());
        if (entries.isEmpty()) {
            for (String l : wrap("Nothing on the watchlist yet. Add a full address, a vendor prefix "
                    + "(AA:BB:CC), or a word to match in names and vendors. Or tap a device in a list.", W)) {
                c.add(new TermView.Row().add(l, DIM, false).noPress());
            }
        } else {
            c.add(new TermView.Row().add("Tap an entry to remove it.", DIM, false).noPress());
            c.add(new TermView.Row().noPress());
            for (final String e : entries) {
                TermView.Row r = new TermView.Row().add("· ", HOT).add(fit(e, W - 2), STN);
                r.tap = col -> confirm("Remove \"" + e + "\" from the watchlist?", () -> {
                    Watchlist.remove(e);
                    rematchAll();
                    showMessage("Removed " + e, HOT);
                });
                r.pressTok = SEC0;
                c.add(r);
            }
        }
        c.add(new TermView.Row().noPress());
        frame(rows, c);
    }

    private void addWatch(String entry) {
        Watchlist.add(entry);
        rematchAll();
        showMessage("Watching \"" + entry + "\"", HOT);
    }

    private void addWatchEntry() {
        textDialog("ADD TO WATCHLIST", "A full address (AA:BB:CC:DD:EE:FF), a vendor prefix (AA:BB:CC), "
                + "or a word to match in names and vendors. cat:Drones watches a whole category.", "", false, v -> {
            if (v.isEmpty()) return false;
            addWatch(v);
            return true;
        });
    }

    private void unmuteAll() {
        if (Watchlist.mutedCount() == 0) {
            showMessage("Nothing is muted", DIM);
            return;
        }
        Watchlist.clearMuted();
        render(false);
        showMessage("Everything unmuted", HOT);
    }

    private void rematchAll() {
        for (Device d : store.snapshot()) {
            Signatures.classify(d);
            d.watchMatch = Watchlist.match(d);
        }
        render(false);
    }

    // ---------------------------------------------------------------- dialogs

    interface TextResult {
        /** Return false to keep the dialog open. */
        boolean onSave(String value);
    }

    /** HRL-style text dialog (same look as PocketPacket's). */
    private void textDialog(String title, String info, String initial, boolean multiline, TextResult result) {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(Color.BLACK);
        int p = dp(8);
        box.setPadding(p, p, p, p);

        TermView top = new TermView(this, regular, bold);
        List<TermView.Row> tr = new ArrayList<>();
        tr.add(new TermView.Row().add("╭─ " + title + " " + rep('─', Math.max(0, COLS - title.length() - 5)) + "╮", SEC0));
        for (String w : wrap(info, COLS - 4)) {
            tr.add(new TermView.Row().add("│ ", SEC0).add(pad(w, COLS - 4), SEC0, false).add(" │", SEC0));
        }
        tr.add(new TermView.Row().add("╰" + rep('─', COLS - 2) + "╯", SEC0));
        top.setTheme(theme, false);
        top.setContent(tr, null);
        box.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        final EditText edit = new EditText(this);
        edit.setTypeface(bold);
        edit.setTextSize(TypedValue.COMPLEX_UNIT_SP, multiline ? 15 : 20);
        edit.setTextColor(theme.color(HOT));
        edit.setHintTextColor(theme.color(DIM));
        int type = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD;   // no autocorrect on addresses
        if (multiline) type |= InputType.TYPE_TEXT_FLAG_MULTI_LINE;
        edit.setInputType(type);
        if (multiline) {
            edit.setMinLines(6);
            edit.setMaxLines(12);
            edit.setGravity(android.view.Gravity.TOP);
        } else {
            edit.setSingleLine(true);
        }
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.BLACK);
        bg.setStroke(dp(2), theme.color(SEC0));
        edit.setBackground(bg);
        edit.setPadding(dp(12), dp(10), dp(12), dp(10));
        edit.setText(initial);
        edit.setSelection(edit.getText().length());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(4), dp(10), dp(4), dp(10));
        box.addView(edit, lp);

        TermView buttons = new TermView(this, regular, bold);
        List<TermView.Row> br = new ArrayList<>();
        TermView.Row save = new TermView.Row().add(" ► ", HOT).add("[ SAVE ]", HOT);
        save.tap = c -> {
            String v = edit.getText().toString();
            if (!multiline) v = v.trim();
            if (result.onSave(v)) d.dismiss();
        };
        TermView.Row clear = new TermView.Row().add(" ► ", HOT).add("[ CLEAR ]", SEC0);
        clear.tap = c -> edit.setText("");
        TermView.Row cancel = new TermView.Row().add(" ► ", HOT).add("[ CANCEL ]", DIM);
        cancel.tap = c -> d.dismiss();
        br.add(save);
        br.add(clear);
        br.add(cancel);
        buttons.setTheme(theme, false);
        buttons.setContent(br, null);
        box.addView(buttons, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        d.setContentView(box);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.BLACK));
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        }
        d.show();
        edit.requestFocus();
    }

    private void confirm(String q, Runnable yes) {
        new AlertDialog.Builder(this).setMessage(q)
                .setPositiveButton("Yes", (dlg, w) -> yes.run())
                .setNegativeButton("No", null).show();
    }

    private void editFind() {
        textDialog("FIND", "Show only devices whose name, address or vendor contains this. "
                + "Clear it to show everything.", find, false, v -> {
            find = v;
            render(true);
            return true;
        });
    }

    // ---------------------------------------------------------------- help pages

    private void buildHelp(List<TermView.Row> rows, List<TermView.Img> imgs, String id) {
        pageHeader(rows, imgs, HelpText.title(id), HelpText.desc(id));
        frame(rows, helpRows(HelpText.page(id)));
    }

    private List<TermView.Row> helpRows(String[] lines) {
        List<TermView.Row> out = new ArrayList<>();
        out.add(new TermView.Row());
        for (String l : lines) {
            if (l.isEmpty()) {
                out.add(new TermView.Row());
            } else if (l.startsWith("# ")) {
                String t = " " + l.substring(2) + " ";
                out.add(new TermView.Row().add(spaces(Math.max(0, (W - t.length()) / 2)), SEC0)
                        .add(t, HOT, true, true));
                out.add(new TermView.Row());
            } else if (l.startsWith("@")) {
                int bar = l.indexOf('|');
                final String act = l.substring(1, bar);
                out.add(button(l.substring(bar + 1), HOT, () -> action(act)));
            } else if (l.startsWith("- ")) {
                addWrapped(out, l.substring(2), "· ", HOT, SEC0, false);
            } else if (l.startsWith("> ")) {
                addWrapped(out, l.substring(2), "► ", HOT, HOT, true);
            } else if (l.startsWith("! ")) {
                addWrapped(out, l.substring(2), "! ", ALERT, ALERT, true);
            } else if (l.length() > 2 && Character.isDigit(l.charAt(0)) && l.indexOf(". ") > 0
                    && l.indexOf(". ") <= 2) {
                int dot = l.indexOf(". ");
                addWrapped(out, l.substring(dot + 2), l.substring(0, dot + 1) + " ", HOT, SEC0, false);
            } else {
                for (String w : wrap(l, W)) out.add(new TermView.Row().add(w, SEC0, false));
            }
        }
        out.add(new TermView.Row());
        for (TermView.Row r : out) if (r.tap == null) r.noPress();
        return out;
    }

    private void addWrapped(List<TermView.Row> out, String text, String prefix, int prefixTok, int textTok,
                            boolean bold) {
        List<String> lines = wrap(text, W - prefix.length());
        for (int i = 0; i < lines.size(); i++) {
            TermView.Row r = new TermView.Row();
            if (i == 0) r.add(prefix, prefixTok, true);
            else r.add(spaces(prefix.length()), prefixTok);
            r.add(lines.get(i), textTok, bold);
            out.add(r);
        }
    }

    private void action(String a) {
        switch (a) {
            case "scan": if (!store.scanning) toggleScan(); else showMessage("Already scanning", HOT); break;
            case "check": go("check"); break;
            case "watch": go("watch"); break;
            case "cats": go("cats"); break;
            case "battery": fixBattery(); break;
            case "notif": fixNotifications(); break;
            case "perms": requestScanPermissions(); break;
            case "locon": openSettings(Settings.ACTION_LOCATION_SOURCE_SETTINGS, "Location"); break;
            case "wifi": openSettings(Settings.ACTION_WIFI_SETTINGS, "Wi-Fi"); break;
            case "bton": openSettings(Settings.ACTION_BLUETOOTH_SETTINGS, "Bluetooth"); break;
            default: break;
        }
    }

    private void openSettings(String action, String what) {
        try {
            startActivity(new Intent(action));
        } catch (Exception e) {
            showMessage("Open Android Settings, " + what, ALERT);
        }
    }

    // ---------------------------------------------------------------- system check

    private static final class Check {
        final String label, value, fix;
        final int status;

        Check(String label, String value, int status, String fix) {
            this.label = label;
            this.value = value;
            this.status = status;
            this.fix = fix;
        }
    }

    private boolean granted(String perm) {
        return checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean locationOn() {
        LocationManager lm = getSystemService(LocationManager.class);
        if (lm == null) return true;
        if (Build.VERSION.SDK_INT >= 28) return lm.isLocationEnabled();
        return lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
                || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
    }

    private List<Check> runChecks() {
        List<Check> out = new ArrayList<>();
        WifiManager wm = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
        boolean wOn = wm != null && wm.isWifiEnabled();
        boolean wScan = wm != null && wm.isScanAlwaysAvailable();
        out.add(new Check("Wi-Fi", wOn ? "on" : wScan ? "scan only" : "off",
                wOn || wScan ? ST_OK : ST_FAIL, wOn || wScan ? null : "wifi"));

        BluetoothManager bm = getSystemService(BluetoothManager.class);
        BluetoothAdapter ba = bm == null ? null : bm.getAdapter();
        if (ba == null) out.add(new Check("Bluetooth", "none", ST_INFO, null));
        else out.add(new Check("Bluetooth", ba.isEnabled() ? "on" : "off",
                ba.isEnabled() ? ST_OK : ST_FAIL, ba.isEnabled() ? null : "bton"));

        boolean loc = granted(Manifest.permission.ACCESS_FINE_LOCATION);
        out.add(new Check("Location access", loc ? "allowed" : "not allowed", loc ? ST_OK : ST_FAIL, loc ? null : "perms"));
        boolean locOn = locationOn();
        out.add(new Check("Location", locOn ? "on" : "off", locOn ? ST_OK : ST_FAIL, locOn ? null : "locon"));
        if (Build.VERSION.SDK_INT >= 31) {
            boolean near = granted(Manifest.permission.BLUETOOTH_SCAN);
            out.add(new Check("Nearby devices", near ? "allowed" : "not allowed", near ? ST_OK : ST_FAIL, near ? null : "perms"));
        }
        boolean notif = notificationsOn();
        out.add(new Check("Notifications", notif ? "allowed" : "off", notif ? ST_OK : ST_FAIL, notif ? null : "notif"));
        boolean bat = batteryOk();
        out.add(new Check("Battery", bat ? "unrestricted" : "restricted", bat ? ST_OK : ST_FAIL, bat ? null : "battery"));
        String oui = OuiLookup.state();
        out.add(new Check("Vendor list", oui, oui.endsWith("vendors") ? ST_OK : ST_INFO, null));
        return out;
    }

    private static String tagText(int st) {
        switch (st) {
            case ST_OK: return "[ OK ]";
            case ST_FAIL: return "[FAIL]";
            default: return "[ -- ]";
        }
    }

    private static int tagTok(int st) {
        return st == ST_OK ? HOT : st == ST_FAIL ? ALERT : DIM;
    }

    private static String dots(String label, int width) {
        StringBuilder sb = new StringBuilder(fit(label, width - 1)).append(' ');
        while (sb.length() < width) sb.append('.');
        return sb.toString();
    }

    private void buildCheck(List<TermView.Row> rows, List<TermView.Img> imgs) {
        pageHeader(rows, imgs, "SYSTEM CHECK", "Is everything ready to scan?");
        List<TermView.Row> c = new ArrayList<>();
        c.add(new TermView.Row().noPress());
        List<Check> checks = runChecks();
        for (Check k : checks) {
            c.add(new TermView.Row().add(dots(k.label, 17) + " " + pad(fit(k.value, 15), 15), SEC0, false)
                    .add(" " + tagText(k.status), tagTok(k.status)).noPress());
        }
        c.add(new TermView.Row().noPress());
        boolean permsShown = false;
        for (Check k : checks) {
            if (k.fix == null) continue;
            if (k.fix.equals("perms")) {
                if (permsShown) continue;
                permsShown = true;
            }
            String label = k.fix.equals("wifi") ? "Fix: turn Wi-Fi on"
                    : k.fix.equals("bton") ? "Fix: turn Bluetooth on"
                    : k.fix.equals("perms") ? "Fix: allow location & nearby"
                    : k.fix.equals("locon") ? "Fix: turn Location on"
                    : k.fix.equals("notif") ? "Fix: allow notifications"
                    : "Fix: battery unrestricted";
            final String act = k.fix;
            c.add(button(label, HOT, () -> action(act)));
        }
        c.add(button(store.scanning ? "Stop scanner" : "Start scanner", HOT, this::toggleScan));
        c.add(new TermView.Row().noPress());
        frame(rows, c);
    }

    // ---------------------------------------------------------------- theme picker

    private void buildThemes(List<TermView.Row> rows, List<TermView.Img> imgs) {
        pageHeader(rows, imgs, "COLOR THEME", "Pick a look. Default: " + HrlTheme.DEFAULT);
        List<TermView.Row> c = new ArrayList<>();
        c.add(new TermView.Row());
        for (final HrlTheme t : HrlTheme.ALL) {
            boolean cur = t.name.equals(theme.name);
            TermView.Row r = new TermView.Row().add(cur ? "[x] " : "[ ] ", cur ? HOT : SEC0)
                    .addRgb("█", t.color(LOGO0)).addRgb("█", t.color(LOGO2)).addRgb("█", t.color(LOGO4))
                    .add(" " + t.name.toUpperCase(Locale.US), cur ? HOT : SEC0, cur);
            r.tap = col -> setTheme(t);
            r.pressTok = SEC0;
            c.add(r);
            TermView.Row n = new TermView.Row().add("        " + t.note, SUB, false);
            n.tap = col -> setTheme(t);
            n.pressTok = SEC0;
            c.add(n);
        }
        c.add(new TermView.Row());
        frame(rows, c);
    }

    private void setTheme(HrlTheme t) {
        theme = t;
        prefs.edit().putString(KEY_THEME, t.name).apply();
        render(false);
        showMessage("Theme: " + t.name, HOT);
    }

    // ================================================================ boot: splash + BIOS check

    private void startBoot() {
        booting = true;
        bootPhase = 0;
        List<TermView.Row> rows = new ArrayList<>();
        for (int i = 0; i < 24; i++) rows.add(skipRow());
        List<TermView.Img> imgs = new ArrayList<>();
        splashImg = new TermView.Img(Logos.logo(theme), 1, 5, COLS - 2, 13);
        splashImg.reveal = 0f;
        imgs.add(splashImg);
        body.setTheme(theme, crt);
        body.setContent(rows, imgs);
        renderFooter();

        biosText.clear();
        biosTag.clear();
        biosTagTok.clear();
        addBios("  POCKETRECON  BIOS v" + versionName() + "  (c) Bub's Garage", null, 0);
        addBios("", null, 0);
        for (Check k : runChecks()) {
            addBios("  " + dots(k.label, 17) + " " + pad(fit(k.value, 16), 16), tagText(k.status), tagTok(k.status));
        }
        addBios("", null, 0);
        addBios("  Loading PocketRecon...", null, 0);
        typed = 0;
        handler.postDelayed(bootTick, 70);
    }

    private void addBios(String text, String tag, int tok) {
        biosText.add(text);
        biosTag.add(tag);
        biosTagTok.add(tok);
    }

    private TermView.Row skipRow() {
        TermView.Row r = new TermView.Row();
        r.tap = col -> finishBoot();
        r.noPress();
        return r;
    }

    private final Runnable bootTick = new Runnable() {
        @Override
        public void run() {
            if (!booting) return;
            switch (bootPhase) {
                case 0: // logo wipes in, one row at a time
                    splashImg.reveal = Math.min(1f, splashImg.reveal + 1f / 13f);
                    body.invalidate();
                    if (splashImg.reveal < 1f) {
                        handler.postDelayed(this, 70);
                    } else {
                        bootPhase = 1;
                        handler.postDelayed(this, 1000);
                    }
                    break;
                case 1: // BIOS text types in
                    typed += 8;
                    int total = 0;
                    for (String t : biosText) total += t.length();
                    drawBios();
                    if (typed < total + 8) {
                        handler.postDelayed(this, 25);
                    } else {
                        bootPhase = 2;
                        handler.postDelayed(this, 900);
                    }
                    break;
                default:
                    finishBoot();
                    break;
            }
        }
    };

    private void drawBios() {
        List<TermView.Row> rows = new ArrayList<>();
        rows.add(skipRow());
        int left = typed;
        for (int i = 0; i < biosText.size(); i++) {
            String t = biosText.get(i);
            TermView.Row r = skipRow();
            if (left <= 0) {
                rows.add(r);
                continue;
            }
            int n = Math.min(t.length(), left);
            r.add(t.substring(0, n), SEC0);
            left -= t.length();
            if (left >= 0 && biosTag.get(i) != null) r.add(biosTag.get(i), biosTagTok.get(i));
            rows.add(r);
        }
        while (rows.size() < 24) rows.add(skipRow());
        body.setContent(rows, null);
    }

    private void finishBoot() {
        if (!booting) return;
        booting = false;
        handler.removeCallbacks(bootTick);
        screen = "main";
        stack.clear();
        render(true);
    }

    // ================================================================ actions

    private void toggleScan() {
        if (store.scanning) {
            stopService(new Intent(this, ScanService.class));
            showMessage("Scanner stopped", DIM);
            handler.postDelayed(() -> render(false), 300);
            return;
        }
        if (!missingPermissions().isEmpty()) {
            requestScanPermissions();
            return;
        }
        checkLocationThenStart();
    }

    private List<String> missingPermissions() {
        List<String> want = new ArrayList<>();
        want.add(Manifest.permission.ACCESS_FINE_LOCATION);
        want.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        if (Build.VERSION.SDK_INT >= 31) want.add(Manifest.permission.BLUETOOTH_SCAN);
        if (Build.VERSION.SDK_INT >= 33) {
            want.add(Manifest.permission.NEARBY_WIFI_DEVICES);
            want.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        List<String> missing = new ArrayList<>();
        for (String p : want) if (!granted(p)) missing.add(p);
        return missing;
    }

    private void requestScanPermissions() {
        List<String> missing = missingPermissions();
        if (missing.isEmpty()) {
            showMessage("Location and nearby devices are allowed", HOT);
            return;
        }
        requestPermissions(missing.toArray(new String[0]), REQ_START);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == REQ_START) {
            if (granted(Manifest.permission.ACCESS_FINE_LOCATION)) {
                checkLocationThenStart();
            } else {
                showMessage("Android only gives scan results to apps with precise Location allowed", ALERT);
            }
        }
        render(false);
    }

    private void checkLocationThenStart() {
        if (locationOn()) {
            startScanner();
            return;
        }
        new AlertDialog.Builder(this)
                .setMessage("Location is off. Android won't return Wi-Fi scan results until it's on.")
                .setPositiveButton("Open settings", (d, w) -> openSettings(Settings.ACTION_LOCATION_SOURCE_SETTINGS, "Location"))
                .setNegativeButton("Start anyway", (d, w) -> startScanner())
                .show();
    }

    private void startScanner() {
        try {
            startForegroundService(new Intent(this, ScanService.class));
            showMessage("Scanner started", HOT);
        } catch (Exception e) {
            showMessage("Could not start: " + e.getMessage(), ALERT);
        }
        handler.postDelayed(() -> render(false), 300);
    }

    private void clearList() {
        confirm("Clear the list? Your watchlist and muted devices are kept.", () -> {
            store.clear();
            store.save(this, true);
            render(false);
            showMessage("List cleared", HOT);
        });
    }

    private void cycleSort() {
        int s = (sortIndex() + 1) % SORTS.length;
        prefs.edit().putInt(KEY_SORT, s).apply();
        render(false);
        showMessage("Sorted by " + SORTS[s].toLowerCase(Locale.US), HOT);
    }

    private void toggleCrt() {
        crt = !crt;
        prefs.edit().putBoolean(KEY_CRT, crt).apply();
        render(false);
    }

    private boolean batteryOk() {
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
    }

    private void fixBattery() {
        if (batteryOk()) {
            showMessage("Already unrestricted", HOT);
            return;
        }
        try {
            startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (Exception e2) {
                showMessage("Open Android Settings, Apps, PocketRecon, Battery", ALERT);
            }
        }
    }

    private boolean notificationsOn() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        return nm != null && nm.areNotificationsEnabled();
    }

    private void fixNotifications() {
        if (notificationsOn()) {
            showMessage("Notifications are already allowed", HOT);
            return;
        }
        if (Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS)
                && shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
            return;
        }
        try {
            Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            i.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
            startActivity(i);
        } catch (Exception e) {
            showMessage("Open Android Settings, Apps, PocketRecon, Notifications", ALERT);
        }
    }

    // ================================================================ helpers

    private static final SimpleDateFormat TIME = new SimpleDateFormat("MMM d  HH:mm:ss", Locale.US);

    /** Renames old category names in the saved filter and folded-section settings. */
    private void migrateCategorySets() {
        for (String key : new String[]{KEY_CATSEL, KEY_COLLAPSED}) {
            java.util.Set<String> old = prefs.getStringSet(key, null);
            if (old == null) continue;
            java.util.Set<String> now = new java.util.HashSet<>();
            boolean changed = false;
            for (String c : old) {
                String n = Signatures.migrate(c);
                if (!n.equals(c)) changed = true;
                now.add(n);
            }
            if (changed) prefs.edit().putStringSet(key, now).apply();
        }
    }

    private String versionName() {
        try {
            String v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            return v == null ? "?" : v;
        } catch (PackageManager.NameNotFoundException e) {
            return "?";
        }
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private static String utcClock() {
        SimpleDateFormat f = new SimpleDateFormat("'UTC' HH:mm:ss  EEE MMM dd", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return f.format(new Date()).toUpperCase(Locale.US);
    }

    private static String localClock() {
        return new SimpleDateFormat("h:mm a z", Locale.US).format(new Date());
    }

    /** 5-cell signal meter: █ filled, ░ empty. */
    private static String meter(int rssi) {
        int n = rssi >= -55 ? 5 : rssi >= -65 ? 4 : rssi >= -75 ? 3 : rssi >= -85 ? 2 : rssi >= -95 ? 1 : 0;
        return rep('█', n) + rep('░', 5 - n);
    }

    private static String ago(long t) {
        long s = Math.max(0, (System.currentTimeMillis() - t) / 1000);
        if (s < 60) return s + "s";
        if (s < 3600) return (s / 60) + "m";
        return (s / 3600) + "h";
    }

    private static String shortAge(long ms) {
        long s = Math.max(0, ms / 1000);
        if (s < 60) return s + "s";
        if (s < 3600) return (s / 60) + "m";
        if (s < 86400) return (s / 3600) + "h";
        return (s / 86400) + "d";
    }

    private static String spaces(int n) {
        return rep(' ', n);
    }

    private static String rep(char c, int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append(c);
        return sb.toString();
    }

    private static String fit(String s, int n) {
        if (s == null) return "";
        return s.length() <= n ? s : s.substring(0, Math.max(0, n));
    }

    private static String pad(String s, int n) {
        StringBuilder sb = new StringBuilder(fit(s, n));
        while (sb.length() < n) sb.append(' ');
        return sb.toString();
    }

    private static TermView.Row indent(int n) {
        return new TermView.Row().add(spaces(n), SEC0);
    }

    private static TermView.Row center(String text, int tok, boolean bold) {
        String t = fit(text, COLS);
        return new TermView.Row().add(spaces(Math.max(0, (COLS - t.length()) / 2)), tok).add(t, tok, bold);
    }

    private static TermView.Row label(String name) {
        return new TermView.Row().add(pad(name, 10), SEC0);
    }

    /** Rounded STATUS-style panel without a section letter. */
    private static void panel(List<TermView.Row> rows, String title, int sec, List<TermView.Row> content) {
        rows.add(new TermView.Row().add("╭─ " + title + " " + rep('─', COLS - title.length() - 5) + "╮", sec));
        for (TermView.Row c : content) {
            TermView.Row r = new TermView.Row().add("│ ", sec);
            r.spans.addAll(c.spans);
            r.add(spaces(Math.max(0, COLS - 3 - c.length())), sec).add("│", sec);
            r.noPress();
            rows.add(r);
        }
        rows.add(new TermView.Row().add("╰" + rep('─', COLS - 2) + "╯", sec));
    }

    /** Rounded menu section: ╭─ [S] SCAN ───╮ with item rows. */
    private static void section(List<TermView.Row> rows, int sec, char letter, String title,
                                List<TermView.Row> items) {
        String head = "╭─ [" + letter + "] " + title + " ";
        rows.add(new TermView.Row().add("╭─ [", sec).add(String.valueOf(letter), HOT)
                .add("] " + title + " " + rep('─', COLS - head.length() - 1) + "╮", sec));
        rows.addAll(items);
        rows.add(new TermView.Row().add("╰" + rep('─', COLS - 2) + "╯", sec));
    }

    /** "│   [n] Name ........ TAG │" — tag right-aligned, whole row inverse while pressed. */
    private static TermView.Row item(int sec, int n, String name, int nameTok, String tag, int tagTok,
                                     TermView.Tap tap) {
        int inner = COLS - 2;
        String right = (tag == null || tag.isEmpty()) ? " " : " " + tag + " ";
        String nm = "] " + name;
        int used = 4 + 1 + nm.length() + right.length();
        TermView.Row r = new TermView.Row().add("│", sec)
                .add("   [", nameTok, false)
                .add(n < 10 ? String.valueOf(n) : String.valueOf((char) ('A' + n - 10)), HOT)
                .add(nm + spaces(Math.max(0, inner - used)), nameTok, false)
                .add(right, tagTok)
                .add("│", sec);
        r.tap = tap;
        r.pressFrom = 1;
        r.pressTo = COLS - 1;
        r.pressTok = sec;
        return r;
    }

    static List<String> wrap(String text, int width) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            if (word.isEmpty()) continue;
            while (word.length() > width) {           // hard-break very long words
                if (line.length() > 0) {
                    out.add(line.toString());
                    line.setLength(0);
                }
                out.add(word.substring(0, width));
                word = word.substring(width);
            }
            if (line.length() == 0) line.append(word);
            else if (line.length() + 1 + word.length() <= width) line.append(' ').append(word);
            else {
                out.add(line.toString());
                line.setLength(0);
                line.append(word);
            }
        }
        if (line.length() > 0 || out.isEmpty()) out.add(line.toString());
        return out;
    }
}
