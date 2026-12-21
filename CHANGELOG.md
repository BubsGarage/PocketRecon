# PocketRecon changelog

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
