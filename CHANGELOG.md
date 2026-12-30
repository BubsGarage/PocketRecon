# PocketRecon changelog

## 1.4.1

- **Home alert banner fixed:** it no longer stays up for hours. It names the kind of alert (watch hit, following, tracker, drone, gone quiet), opens the right page when tapped, has a Dismiss button, and goes away on its own after 15 minutes. The alert is still under LAST HIT and in the lists.
- **No more text running off the screen:** long lines on the Following, rules and mute rules pages wrap, and every framed page now cuts off anything too wide.
- Builds on macOS as well as Linux: the release script finds Android Studio's Java and the Mac SDK, and fixes a keystore.properties copied from another computer.

## 1.4.0

- **Radar** (SCAN 9): everything around you on a sweeping radar. Closer to the center is a stronger signal, blips light up as the sweep passes and dim as a device goes quiet, and anything following you pulses. Tap a blip to open it. The spot around the circle isn't a direction: a phone can't tell where a signal comes from.
- **Drone radar:** drones broadcast their own position, so this one shows their real direction and distance, and the pilot's.
- PocketCommander shows a small radar in its PocketRecon card.
- The HRL logo's top stripe is the right shade in every theme.

## 1.3.0

- Works with PocketCommander, the HRL widget app: start and stop a scan, change the scan preset, and see the counts, loose trackers, anything following you and the newest alert on the Home Screen.

## 1.2.0

- **Safe mode** (CONFIG D): hides every name and address on screen, in exports and in reports, so screenshots are safe to share. Devices show as Wi-Fi #1A2B or Bluetooth #1A2B, and addresses keep only the maker prefix.
- **Session report** (LOGS 7): a plain-English write-up saved to Downloads/PocketRecon, covering totals, anything worth a look, safety categories, the strongest signals and what kept showing up.
- **Share for an AI summary** (LOGS 8): the same report with a short note for an AI app, copied and ready to share.
- **Scan health** (SCAN 8): fresh versus reused Wi-Fi scans, scans Android turned down, Bluetooth broadcasts per minute, service uptime, with HEALTHY / THROTTLED / STALE and what to do.
- **Mute rules** (WATCHLIST 5): silence everything matching a maker prefix, category or name. A mute beats watch entries and built-in alerts. Open a device and pick Mute everything like this.
- **Same box:** a Wi-Fi radio and a Bluetooth radio with addresses in a row are linked on the device page. Two signs make the emergency vehicle guess say "likely".
- **Cradlepoint S700** vehicle routers are recognized by maker plus network name.
- New and better rules: Flock camera parts, Flipper Zero, HC-05 type serial modules (used in card skimmers), Inseego fleet routers, Ray-Ban Meta, WiFi Pineapple, more Axon and Cradlepoint addresses. 322 rules.

## 1.1.0

- **Drones (Remote ID):** reads the broadcast drones are required to send, over Bluetooth (including long range on newer phones) and Wi-Fi (Android 11+). Shows the drone's ID, type, status, position, height, speed, heading and the pilot's spot. New DRONES line on the home screen and a Drones help page.
- **Drone alerts:** CONFIG C, alert when a drone is within 100 m, 250 m (default), 500 m or 1 km, and on any drone emergency.
- **Drones on ATAK:** the drone goes on the map where it says it is, with heading and speed, plus a second marker for the pilot. ATAK 3 turns it off.
- **Android trackers:** Google Find Hub tags and tags using the shared Apple/Google tracker standard (Pebblebee, Chipolo, moto tag and others) now say whether they're away from their owner, and feed the tracker alert.
- **Alert if it goes quiet:** on any of My devices, get an alert when it hasn't been heard for 3 minutes, like a bag tracker left behind.
- **Group Wi-Fi names:** access points with the same name fold into one row (Home-Mesh ×4). Tap to see each one. On by default, button on the list.
- **Sensor readings:** thermometers and sensors that broadcast readings (BTHome, Xiaomi, ATC/pvvx firmware, SwitchBot, Ruuvi, Govee, Eddystone TLM, battery level, aftermarket tire-pressure sensors) show them on the list and under WHAT IT SAYS on the device page. °F with °C.
- New rules: Find Hub and shared-standard trackers, tire-pressure sensors, SwitchBot, Ruuvi, Govee and Xiaomi sensors. 316 rules.
- ATAK menu: How to connect ATAK moved to ATAK 4.

## 1.0.1

- Red is now the default color theme. If you already picked a theme, it stays; change it any time in CONFIG 2 Color theme.

## 1.0.0

First public release. A Hamer Radio Labs app from Bub's Garage.

- Receive-only Wi-Fi and Bluetooth LE scanner: works offline, nothing leaves the phone
- 28 categories from about 300 built-in rules, with safety categories first: trackers, emergency vehicles, CCTV & ALPR, drones, fleet, hacking tools, tactical gear
- Apple Find My decoded: AirTag, AirPods, Apple device or third-party tag, and whether a tag is away from its owner
- **Tracker alert**: a tracker away from its owner that stays with you for 10+ minutes while you move (on by default)
- **Following check**: anything heard at 3+ places over 1 km within an hour
- Finder mode: walk to a device with a big signal readout and a beep that speeds up
- Watchlist (addresses, vendor prefixes, words, whole categories), My devices, baselines with NEW tags
- ATAK: built-in local TAK server (127.0.0.1:18088), plus auto-send by category
- Lists show the last 2 minutes by default; the list is kept across restarts
- CSV / JSON / KML export, named sessions, scan presets
- 14 HRL themes, in-app updates from GitHub
