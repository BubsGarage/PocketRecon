package com.bubsgarage.pocketrecon;

/**
 * In-app help pages. Same markup as APRS2TAK and PocketPacket, rendered by MainActivity:
 *   "# TITLE"         section heading
 *   "- text"          bullet
 *   "1. text"         numbered step
 *   "> text"          tip (highlight colour)
 *   "! text"          warning (alert colour)
 *   "@action|Label"   tappable button row (actions handled in MainActivity)
 *   ""                blank line
 *   anything else     paragraph
 */
final class HelpText {

    static final String[] IDS = {"quick", "list", "cats", "watch", "radar", "finder", "follow", "drones", "baseline", "atak", "logs", "limits", "battery", "check", "about"};
    static final String[] MENU = {"Quick start", "Reading the list", "Categories & rules", "Watchlist & alerts", "Radar", "Finder mode",
            "Following check", "Drones (Remote ID)", "Baselines", "ATAK", "Logs & export",
            "What Android allows", "Battery & background", "System check", "About"};

    static String title(String id) {
        switch (id) {
            case "quick": return "QUICK START";
            case "list": return "THE LIST";
            case "cats": return "CATEGORIES";
            case "watch": return "WATCHLIST";
            case "radar": return "RADAR";
            case "finder": return "FINDER";
            case "follow": return "FOLLOWING";
            case "drones": return "DRONES";
            case "baseline": return "BASELINES";
            case "atak": return "ATAK";
            case "logs": return "LOGS & EXPORT";
            case "limits": return "ANDROID LIMITS";
            case "battery": return "BATTERY";
            case "about": return "ABOUT";
            default: return "HELP";
        }
    }

    static String desc(String id) {
        switch (id) {
            case "quick": return "From install to your first scan";
            case "list": return "What each line means";
            case "cats": return "Sort devices into groups, filter, make rules";
            case "watch": return "Get alerted when something shows up";
            case "radar": return "Everything around you on one sweep";
            case "finder": return "Walk to a device: beeps faster when closer";
            case "follow": return "Is something moving with you?";
            case "drones": return "Where a drone and its pilot are";
            case "baseline": return "Learn what's normal, flag what's NEW";
            case "atak": return "Put sightings on your TAK map";
            case "logs": return "Sessions, CSV, JSON and KML files";
            case "limits": return "Why some things look the way they do";
            case "battery": return "Keep scanning with the screen off";
            case "about": return "Hamer Radio Labs";
            default: return "";
        }
    }

    static String[] page(String id) {
        switch (id) {
            case "quick": return QUICK;
            case "list": return LIST;
            case "cats": return CATS;
            case "watch": return WATCH;
            case "radar": return RADAR;
            case "finder": return FINDER;
            case "follow": return FOLLOW;
            case "drones": return DRONES;
            case "baseline": return BASELINE;
            case "atak": return ATAK;
            case "logs": return LOGS;
            case "limits": return LIMITS;
            case "battery": return BATTERY;
            case "about": return ABOUT;
            default: return new String[]{""};
        }
    }

    private static final String[] RADAR = {
            "SCAN 9 Radar puts everything heard in the last 2 minutes on a sweeping radar. Tap a blip to open it.",
            "",
            "# HOW TO READ IT",
            "- Closer to the center = a stronger signal, which usually means closer to you. Walls and a body in the way weaken it.",
            "- Every device keeps its own spot around the circle, so it's easy to follow.",
            "- Blips dim as a device goes quiet, and drop off after 2 minutes.",
            "- Square = Wi-Fi, circle = Bluetooth, triangle = a tracker away from its owner, diamond = drone.",
            "- A pulsing ring = it's following you. Hollow = one of My devices.",
            "! The spot around the circle is NOT a direction. A phone can tell how strong a signal is, but not where it "
                    + "comes from. To walk to a device, open it and use Find this device.",
            "",
            "# DRONES",
            "Tap Show to switch to the drone radar. Drones broadcast their own position, so that one is real: north is "
                    + "up, and the rings are distance from you. An x marks the pilot. It needs a GPS fix.",
            "",
            "> The category filter and NEW ONLY work here too. The screen stays on while the radar sweeps.",
    };

    private static final String[] QUICK = {
            "PocketRecon lists the Wi-Fi access points and Bluetooth LE devices your phone can hear. "
                    + "It only listens: it never connects to anything or sends anything out.",
            "",
            "# FIRST SCAN",
            "1. Turn on Wi-Fi, Bluetooth and Location on the phone.",
            "2. Tap SCAN 1 Scanner. Allow Location and Nearby devices when Android asks.",
            "3. Open SCAN 2 Live list. Devices appear within a few seconds.",
            "4. Tap any device for its details, or to add it to the watchlist.",
            "",
            "> Scanning keeps going with the screen off. Stop it from here or from the notification.",
            "",
            "@scan|Start the scanner",
            "@check|Run the system check",
    };

    private static final String[] LIST = {
            "# EACH DEVICE",
            "W  -67 ███░░ Name",
            "  AA:BB:CC:DD:EE:FF            12s",
            "  Vendor Name",
            "",
            "- W is Wi-Fi, B is Bluetooth LE.",
            "- -67 is the signal in dBm. Closer to 0 is stronger. The bars show the same thing.",
            "- The name is the network name or the Bluetooth name. Many devices don't send one.",
            "- Line 3 is the vendor (maker), looked up on the phone with no internet. With no vendor it shows the device details.",
            "- Sensors that broadcast readings (thermometers, tire pressure and the like) show them on line 3, e.g. 72.5°F · 45%. The device page lists everything under WHAT IT SAYS.",
            "- A drone shows how high and how far away it is on line 3.",
            "- SAME BOX on a device page means a Wi-Fi radio and a Bluetooth radio have addresses in a row, so they're probably one gadget. It's a best guess.",
            "- The time on the right is how long ago it was last heard.",
            "",
            "# COLOURS",
            "- Bright: heard in the last 2 minutes.",
            "- Faded: not heard for 2 minutes or more.",
            "- Alert colour: matches your watchlist.",
            "",
            "# ONLY WHAT'S AROUND NOW",
            "- Lists show devices heard in the last 2 minutes. Show: on a list changes it to 10 min, 30 min, or everything kept.",
            "- Phones, AirTags and AirPods change their address every 15 minutes or so, so one phone can look like several over time. A short window keeps that from piling up.",
            "",
            "# OLD DEVICES DROP OFF",
            "- A device not heard for 10 minutes leaves the list. Change it in CONFIG 9 Forget after: 10 min, 30 min, 1 hour or never.",
            "- Devices heard in more than one place, and watchlist hits, stay for an hour so the following check still works.",
            "- Export first if you want a record of everything heard.",
            "",
            "# SECTIONS",
            "- The list is split into a section per category: My devices first, then the safety categories (trackers, emergency vehicles, CCTV & ALPR, drones, fleet, hacking tools, tactical gear), then the rest A to Z, then Unknown.",
            "- Tap a section header to fold it shut, tap again to open it. Expand all and Collapse all do every section.",
            "- The header count is heard in the last 2 minutes / total. A device that fits two categories shows in both.",
            "- Empty sections: SHOWN lists every category, even ones with nothing heard yet.",
            "- Group Wi-Fi names: ON folds access points with the same name (a mesh system, a big store) into one row, like Home-Mesh ×4. Tap it to see each one.",
            "",
            "# MY DEVICES",
            "- Open one of your own devices and tap This is mine. Give it a nickname.",
            "- Yours show with a ★ in a MY DEVICES section at the top, and never set off watchlist alerts.",
            "- SCAN 5 My devices lists them all, heard this session or not.",
            "- Alert if it goes quiet: on one of yours, you get an alert when it hasn't been heard for 3 minutes, like a bag tracker left behind. It works while the scanner is on, and the device has to be heard for 2 minutes first.",
            "",
            "# SORT AND FIND",
            "- Sort by signal (strongest first), most recent, or name.",
            "- Find narrows the list to a name, address or vendor.",
            "",
            "> \"Random address\" or \"Private/random MAC\" means the device hides its real address. "
                    + "Phones do this, so the same phone can show up as several entries over time.",
    };

    private static final String[] CATS = {
            "PocketRecon sorts what it hears into 28 categories: trackers, cameras, vehicles, fleet, "
                    + "infrastructure, drones, ham & radio gear, networks and more. It uses rules: a name, a vendor, a Bluetooth company "
                    + "or service ID.",
            "",
            "# SEE A DEVICE'S CATEGORY",
            "Tap a device in any list. CATEGORY shows where it landed and MATCHED shows which rule put it there. "
                    + "No rule matched means Unknown.",
            "",
            "# FILTER THE LISTS",
            "1. Open CATEGORIES 1 Category filter.",
            "2. Tap categories to check them.",
            "3. Tap Mode: Show all, Only checked, or Hide checked.",
            "> Hide checked with Networks and Phones & computers ticked cuts most of the everyday noise.",
            "",
            "# YOUR OWN RULES",
            "- Open a device and tap Make a category rule from this. The rule is filled in from that device.",
            "- Or CATEGORIES 3 New rule: a name, a category, Wi-Fi/Bluetooth/both, and what to match.",
            "- Your rules are checked before the built-in ones, and you can switch them off or delete them.",
            "",
            "# TRACKERS: AWAY OR NEARBY",
            "Apple's Find My broadcasts say what's sending (AirTag, AirPods, an iPhone or Mac, or another brand's tag) "
                    + "and whether it's been away from its owner for a while. A tag away from its owner is the one to watch: "
                    + "it may not belong to anyone with you. The device page shows FIND MY: ... AWAY from its owner.",
            "",
            "# EMERGENCY VEHICLES",
            "Police cars, ambulances and fire engines carry gear that broadcasts: body cameras and Tasers (Axon), in-car video, "
                    + "rugged laptops and vehicle routers (Cradlepoint, Sierra AirLink). A body cam plus a vehicle router heard "
                    + "together shows as \"likely\" on the main screen.",
            "! Buses, utility trucks and businesses use the same routers, and gear can be switched off. Treat it as a best guess.",
            "",
            "# ALERT ON A CATEGORY",
            "On the watchlist, Watch a category alerts you when anything in it shows up, e.g. any drone or any tracker.",
            "",
            "! A category is a best guess from what the device broadcasts. Routers, cameras and vehicles can share "
                    + "the same parts, and a name can be changed by anyone.",
            "",
            "@cats|Open the category filter",
    };

    private static final String[] WATCH = {
            "The watchlist alerts you when something on it is heard: a sound, a vibration, a "
                    + "notification, and a banner on the main screen.",
            "",
            "# WHAT TO ADD",
            "- A full address: AA:BB:CC:DD:EE:FF",
            "- A vendor prefix (first 3 pairs): AA:BB:CC. Catches every device from that maker.",
            "- A word: matches inside network names, Bluetooth names and vendor names.",
            "",
            "# FROM THE LIST",
            "Tap a device, then Watch this address, name or vendor.",
            "",
            "# QUIET",
            "- Each device alerts at most once every 10 minutes.",
            "- Mute a device to never alert on it. Unmute them all from the watchlist page.",
            "",
            "# MUTE RULES",
            "- WATCHLIST 5 Mute rules silences everything matching a pattern: a maker prefix, cat:Audio, or text in a name or vendor.",
            "- Open any device and pick Mute everything like this to build one in a tap.",
            "- A muted device never alerts: no watch hit, tracker, following or drone alert. It still shows in lists and exports.",
            "- A mute beats a watch entry, so keep them narrow.",
            "",
            "@watch|Open the watchlist",
    };

    private static final String[] FINDER = {
            "Finder mode helps you physically walk to a device, like a fox hunt for Bluetooth.",
            "",
            "1. Open the device from a list.",
            "2. Tap Find this device.",
            "3. Walk slowly. The big number is the signal in dBm: closer to 0 is closer.",
            "4. The beep speeds up as the signal gets stronger.",
            "",
            "# READING IT",
            "- ▲ GETTING CLOSER and ▼ GETTING FARTHER compare the last few seconds.",
            "- Turn in place: your body blocks the signal, so it peaks when you face the device.",
            "- Walls, cars and metal weaken it, so a weak signal isn't always far away.",
            "",
            "> Bluetooth updates several times a second. Wi-Fi only every 30 seconds or so, so finding a Wi-Fi device is slow.",
            "",
            "The screen stays on while the finder is open.",
    };

    private static final String[] FOLLOW = {
            "The following check looks for a device that keeps turning up wherever you go.",
            "",
            "# HOW IT WORKS",
            "- Each time a device is heard, PocketRecon notes where the phone was (GPS).",
            "- Spots at least 300 m apart count as different places.",
            "- 3 or more places spread over 1 km or more, within an hour, flags it as following you.",
            "- You get an alert, a ⚠ in the lists, and (with ATAK on) a red marker.",
            "",
            "# TRACKER ALERT",
            "- A tracker that's away from its owner and stays with you for 10+ minutes while you move 500 m or more gets an alert right away, sooner than the 3-place check.",
            "- That covers AirTags and other Find My tags, Google Find Hub tags, and tags using the shared Apple/Google tracker standard (Pebblebee, Chipolo, moto tag and more), which all say whether they're away from their owner.",
            "- Tile and SmartTag don't say, so any of those that stays with you counts.",
            "- Use Find this device on its page to look for it. Turn the alert off in CONFIG 8.",
            "",
            "# KEEP IT USEFUL",
            "- Mark your own phone, truck and gear with This is mine. Yours are never flagged.",
            "- A bus, a coworker's car or a friend riding along can all be \"following\" you.",
            "- Phones with random addresses change them every so often, which breaks the trail.",
            "",
            "! Following you is a best guess, not proof. If you feel unsafe, go somewhere public and contact the police.",
            "",
            "@follow|Open the following list",
    };

    private static final String[] DRONES = {
            "Drones over about half a pound have to broadcast Remote ID: who they are, where they are, and where the pilot is. PocketRecon reads it with no internet.",
            "",
            "# WHAT YOU SEE",
            "- Drones show in the Drones section. Line 3 says how high it is, how far away, and how fast.",
            "- The device page has the REMOTE ID block: drone ID, type, status, position, height, speed and heading, and the pilot's spot.",
            "- STATUS on the home screen says how many drones are around and how close the nearest is.",
            "",
            "# ALERTS",
            "- CONFIG C Drone alerts: OFF, 100 m, 250 m (default), 500 m or 1 km. You get an alert when a drone is that close.",
            "- A drone that broadcasts an emergency always alerts, unless drone alerts are OFF.",
            "- Distance needs a GPS fix on your phone.",
            "",
            "# ON THE ATAK MAP",
            "- With ATAK 1 Send to ATAK on, drones go on the map at the spot they broadcast, with heading and speed, updated every 5 seconds.",
            "- The pilot (or takeoff spot) gets a second marker.",
            "- Orange markers, red during an emergency. Turn it off in ATAK 3 Drones on the map.",
            "",
            "# LIMITS",
            "- Bluetooth range is usually a few hundred meters, more with long range Bluetooth on newer phones.",
            "- Wi-Fi Remote ID shows on Android 11 and newer.",
            "- Small toy drones and older drones without a module don't broadcast at all.",
            "- Some drones send the takeoff spot, not the live pilot spot. The device page says which.",
            "",
            "! It's what the drone says about itself. Don't interfere with a drone; report problems to the FAA or local police.",
    };

    private static final String[] BASELINE = {
            "A baseline is what's normal at a place, like Home or Work. With a baseline on, anything it doesn't know is tagged NEW.",
            "",
            "1. Go to the place and start the scanner.",
            "2. BASELINE 2 Learn this place. Give it a name.",
            "3. Leave it learning a while (an hour or more catches most things).",
            "4. Tap Stop learning.",
            "",
            "- NEW shows next to a device's time in the lists.",
            "- BASELINE 3 Lists show: NEW ONLY hides everything the baselines know.",
            "- You can keep several baselines and switch each on or off.",
            "",
            "> Devices with random addresses (most phones) aren't learned and are never NEW: their address keeps changing.",
    };

    private static final String[] ATAK = {
            "PocketRecon can put markers on ATAK's map: watchlist hits, devices following you, and any device you send by hand.",
            "",
            "# TURN IT ON",
            "1. ATAK 1 Send to ATAK: ON.",
            "2. Start the scanner. The link runs with it.",
            "",
            "# CONNECT ATAK (ONCE)",
            "1. In ATAK: Settings, Network preferences, TAK servers, Add.",
            "2. Name: PocketRecon. Address: 127.0.0.1",
            "3. Advanced options: protocol TCP, port 18088.",
            "4. Save. ATAK shows it as connected while the scanner runs.",
            "",
            "> It works with no Wi-Fi or cell signal, all inside the phone. It runs next to APRS2TAK (port 18087) without a clash.",
            "",
            "# AUTO-SEND BY CATEGORY",
            "ATAK 2 Auto-send categories: check categories (or tap Safety set) and everything in them goes to the map on its own, refreshed once a minute while it's heard.",
            "",
            "# THE MARKERS",
            "- Red: a tracker with you, a device following you, or a watchlist hit. Cyan: auto-sent by category. Yellow: sent by hand.",
            "- A marker shows where this phone heard the device, not where the device is.",
            "- Drones are the exception: they go where they say they are, with a second marker for the pilot. See Help, Drones.",
            "- Markers need a GPS fix.",
    };

    private static final String[] LOGS = {
            "# SESSIONS",
            "- LOGS 1 Session names the files you export, e.g. \"Drive to work\".",
            "- LOGS 2 New session clears the list and starts fresh under a new name.",
            "",
            "# EXPORT",
            "- CSV: one row per device, opens in any spreadsheet.",
            "- JSON: everything, including every place each device was heard.",
            "- KML: a map for Google Earth, OsmAnd or ATAK, with a line for devices heard in several places.",
            "",
            "Files are saved to Downloads/PocketRecon, and you can share them right after saving.",
            "",
            "",
            "# SESSION REPORT",
            "- LOGS 7 saves a plain-English report to Downloads/PocketRecon: totals, anything worth a look, safety categories, the strongest signals, and what kept showing up.",
            "- LOGS 8 copies the same report with a short note asking an AI to summarize it, and opens the share menu. Paste it into the AI app you use.",
            "",
            "# SAFE MODE",
            "- CONFIG D Safe mode hides every name and address on screen, in exports and in reports, so you can share a screenshot without showing your neighbors' gear.",
            "- Devices show as Wi-Fi #1A2B or Bluetooth #1A2B instead, and addresses keep only the maker prefix.",
            "- The top of every screen says SAFE MODE while it's on.",
            "",
            "# SCAN HEALTH",
            "- SCAN 8 shows whether scans are coming in: fresh Wi-Fi scans versus reused ones, Bluetooth broadcasts per minute, and how long the service has run.",
            "- HEALTHY: all good. THROTTLED: Android is holding back Wi-Fi scans. STALE: nothing new is coming in.",
            "",
            "> The list is kept when the app or phone restarts. Old devices still drop off by CONFIG 9 Forget after, so export if you want a full record.",
    };

    private static final String[] LIMITS = {
            "# WI-FI IS SLOW",
            "Android lets an app start about 4 Wi-Fi scans every 2 minutes. PocketRecon asks every "
                    + "30 seconds and also picks up scans other apps trigger. Bluetooth has no such limit.",
            "",
            "# LOCATION MUST BE ON",
            "Android only hands Wi-Fi and Bluetooth scan results to apps with Location allowed, "
                    + "and Wi-Fi results only with Location turned on. PocketRecon never sends your location anywhere.",
            "",
            "# RANDOM ADDRESSES",
            "Most phones, watches and earbuds change their address every few minutes. They show up as "
                    + "new entries, with no vendor. Fixed equipment (routers, cameras, cars, trackers) keeps its address.",
            "",
            "# WHAT IT CAN'T SEE",
            "- Devices that are off, asleep or not advertising.",
            "- Classic Bluetooth (older headsets, serial adapters). Only Bluetooth LE.",
            "- Cellular. Phones talking to towers are invisible here.",
            "- Direction. Signal strength only hints at distance.",
            "",
            "! Vendor names and categories are best guesses, not proof of who owns a device or what it's doing.",
    };

    private static final String[] BATTERY = {
            "Scanning runs in the background with a notification showing. Some phones still stop "
                    + "background apps to save battery.",
            "",
            "1. Set PocketRecon's battery use to Unrestricted.",
            "2. Allow notifications, so watchlist alerts can reach you.",
            "",
            "@battery|Fix: battery unrestricted",
            "@notif|Fix: allow notifications",
            "",
            "> Some phones also pause Bluetooth scanning with the screen off. PocketRecon restarts "
                    + "its scan every 10 minutes to help.",
    };

    private static final String[] ABOUT = {
            "PocketRecon is a receive-only Wi-Fi and Bluetooth LE scanner. It lists what your phone "
                    + "can already hear, names vendors from an offline list, and alerts you when "
                    + "something on your watchlist shows up.",
            "",
            "# PRIVACY",
            "- Receive-only: it never connects to or sends anything to the devices it hears.",
            "- Works offline. Your location stays on this phone and is only used to note where devices were heard.",
            "- No accounts, ads, analytics or tracking. The only internet use is the daily update check (CONFIG B), which sends nothing about you.",
            "",
            "# PLEASE USE IT RESPONSIBLY",
            "PocketRecon is for awareness of your own surroundings and your own safety. Don't use it to follow, monitor or harass anyone.",
            "",
            "# HAMER RADIO LABS",
            "A Hamer Radio Labs project, from Bub's Garage.",
            "",
            "# CREDITS",
            "- Vendor names from the IEEE public MAC registry",
            "- DejaVu Sans Mono font (Bitstream Vera license)",
            "",
            "# COPYRIGHT",
            "(c) 2026 Bub's Garage. HRL and Hamer Radio Labs, including the HRL name, logos and badge, "
                    + "are the property of Bub's Garage.",
    };
}
