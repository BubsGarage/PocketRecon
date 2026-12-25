import json
R=[]
def r(name,cat,radio,*m,fallback=False):
    o={"name":name,"cat":cat,"radio":radio,"match":list(m)}
    if fallback: o["fallback"]=True
    R.append(o)
def words(cat,radio,label_list):
    # one rule per product: (rule name, [conditions])
    for name,conds in label_list: r(name,cat,radio,*conds)

# ---------------- Trackers
# Apple Find My: the scanner decodes what's broadcasting and whether it's away from its owner
r("AirTag away from its owner","Trackers","ble","tag:findmy-airtag-away")
r("AirTag (owner nearby)","Trackers","ble","tag:findmy-airtag-near")
r("Find My tag away from its owner","Trackers","ble","tag:findmy-accessory-away")
r("Find My tag (owner nearby)","Trackers","ble","tag:findmy-accessory-near")
r("Find My device","Trackers","ble","company:004C:12",fallback=True)
r("Samsung SmartTag","Trackers","ble","service:FD5A","word:SmartTag")
r("Tile","Trackers","ble","service:FEED","service:FEEC","name=Tile")
r("Chipolo","Trackers","ble","word:Chipolo")
r("Pebblebee","Trackers","ble","word:Pebblebee")
r("moto tag","Trackers","ble","name*moto tag")
# Google Find Hub tags and the shared Apple/Google tracker format both say whether the owner is near
r("Google Find Hub tag away from its owner","Trackers","ble","tag:findhub-away")
r("Google Find Hub tag (not separated)","Trackers","ble","tag:findhub-near")
r("Tracker away from its owner","Trackers","ble","tag:dult-away")
r("Tracker (owner nearby)","Trackers","ble","tag:dult-near")
r("Tracker beacon (shared standard)","Trackers","ble","service:FCB2",fallback=True)
# ---------------- Retail beacons
r("iBeacon","Beacons","ble","company:004C:02")
r("Eddystone beacon","Beacons","ble","service:FEAA",fallback=True)
for n in ["Estimote","Kontakt","Minew","MiniBeacon","Teltonika EYE","BlueCharm"]:
    r(n+" beacon","Beacons","ble","word:"+n if " " not in n else "name*"+n)
# ---------------- Signage
r("Electronic shelf label","Store tech","any","vendor:Hanshow","vendor:SES-imagotag","vendor:Pricer","name^ESL_")
# ---------------- Wearables
r("Garmin","Wearables","ble","company:0087","word:Forerunner","word:fenix","word:Venu","word:Instinct","word:vivoactive","name^Edge ")
r("Fitbit","Wearables","ble","word:Fitbit")
r("Oura ring","Wearables","ble","word:Oura")
r("Polar","Wearables","ble","company:006B","word:Polar")
r("WHOOP","Wearables","ble","word:WHOOP")
r("Amazfit / Zepp","Wearables","ble","word:Amazfit","word:Zepp")
r("Xiaomi band","Wearables","ble","name*Mi Band","name*Mi Smart Band","name*Xiaomi Smart Band")
r("Galaxy Watch","Wearables","ble","name*Galaxy Watch","name^Gear S")
r("COROS","Wearables","ble","word:COROS")
r("Suunto","Wearables","ble","word:Suunto")
r("Pokemon GO Plus","Wearables","ble","name*Pokemon GO Plus","name*Pokemon GO Plus")
r("Pebble watch","Wearables","ble","name^Pebble ")
# Flock cameras: names their parts broadcast, and maker prefixes seen on Flock gear. The prefixes
# belong to chip makers that sell to many companies, so they're only a weak guess (fallback).
r("Flock camera part (by name)","CCTV & ALPR","any","name*FS Ext Battery","name^Penguin","name*Pigvision","name*flock")
r("Possible Flock part (shared chip maker, weak guess)","CCTV & ALPR","any",
  "addr:58:8E:81","addr:CC:CC:CC","addr:EC:1B:BD","addr:90:35:EA","addr:04:0D:84","addr:F0:82:C0","addr:1C:34:F1",
  "addr:38:5B:44","addr:94:34:69","addr:B4:E3:F9","addr:70:C9:4E","addr:3C:91:80","addr:D8:F3:BC","addr:80:30:49",
  "addr:14:5A:FC","addr:74:4C:A1","addr:08:3A:88","addr:9C:2F:9D","addr:94:08:53","addr:E4:AA:EA",fallback=True)
r("Flock Safety (registered maker)","CCTV & ALPR","any","addr:B4:1E:52")
# Inseego (formerly Novatel) cellular routers, common in fleets
r("Fleet router (Inseego / Novatel)","Fleet","wifi","vendor:Inseego","vendor:Novatel",
  "addr:00:15:FF","addr:18:EE:86","addr:28:80:A2","addr:78:0C:71","addr:E0:86:14")
# ---------------- Surveillance
for n,v in [("Flock Safety","Flock"),("Hikvision","Hikvision"),("Dahua","Dahua"),("Axis","Axis Communications"),
            ("Hanwha / Wisenet","Hanwha"),("Verkada","Verkada"),("Avigilon","Avigilon"),("Uniview","Uniview"),
            ("Genetec","Genetec"),("Rhombus","Rhombus"),("Motorola Solutions video","Motorola Solutions"),("Rekor","Rekor")]:
    if n.startswith("Motorola"): r(n,"CCTV & ALPR","any","vendor:"+v)   # not the word: Motorola makes phones too
    else: r(n,"CCTV & ALPR","any","vendor:"+v,"word:"+v.split()[0])
# ---------------- Drones
r("Drone Remote ID","Drones","any","service:FFFA","tag:remoteid")
r("DJI","Drones","any","name^DJI","vendor:SZ DJI","word:Mavic")
r("Tello","Drones","wifi","name^TELLO-")
r("Skydio","Drones","any","word:Skydio")
r("Autel","Drones","any","word:Autel","vendor:Autel")
r("Parrot","Drones","any","name^ANAFI","vendor:Parrot")
r("HOVERAir","Drones","any","word:HOVERAir")
r("Potensic / Holy Stone / Hubsan","Drones","wifi","word:Potensic","word:HolyStone","name*Holy Stone","word:Hubsan")
# ---------------- Pentest
r("WiFi Pineapple","Hacking tools","wifi","name^Pineapple_","vendor:Hak5","addr:00:13:37")
r("Flipper Zero","Hacking tools","ble","word:Flipper","service:3081","service:3082","service:3083",
  "addr:0C:FA:22","addr:80:E1:26","addr:80:E1:27")
# HC-03/05/06 serial modules: common in hobby projects, and also in gas-pump card skimmers
r("Bluetooth serial module (HC-05 type, skimmers use these)","Hacking tools","ble","name=HC-03","name=HC-05","name=HC-06")
r("Pwnagotchi","Hacking tools","any","word:pwnagotchi")
r("ESP32 Marauder / Deauther","Hacking tools","any","word:Marauder","word:Deauther","name=pwned")
r("GhostESP","Hacking tools","any","word:GhostESP")
r("Bruce firmware","Hacking tools","ble","name=Bruce")
# ---------------- Public safety  (used by many agencies AND companies)
# Emergency vehicles: gear found in police cars, ambulances and fire engines. None of it is
# only used by them (routers ride in buses and work trucks too), so this is a best guess.
r("Axon / TASER (body cam, Taser, Signal)","Emergency vehicles","any","vendor:Axon Enterprise","vendor:Taser","word:Axon","addr:00:25:DF")
r("WatchGuard in-car video","Emergency vehicles","any","vendor:WatchGuard","word:WatchGuard")
r("Getac in-car video","Emergency vehicles","any","vendor:Getac","word:Getac")
r("Motorola body cam / in-car video","Emergency vehicles","any","word:Si500","word:V300","name^MSI-VB","word:VideoManager")
r("Vehicle router (Cradlepoint)","Emergency vehicles","wifi","vendor:Cradlepoint","word:Cradlepoint","addr:00:30:44","addr:00:E0:1C")
r("Cradlepoint S700 vehicle router (likely)","Emergency vehicles","wifi","tag:cp-s700")
r("Vehicle router (Sierra AirLink)","Emergency vehicles","wifi","vendor:Sierra Wireless","word:AirLink")
r("Rugged laptop / tablet","Emergency vehicles","any","word:Toughbook","name*Getac","word:Durabook")
r("Emergency lighting / siren control","Emergency vehicles","ble","word:Whelen","name*Federal Signal","word:SoundOff","word:Code3")
# ---------------- Vehicles
r("GM car hotspot","Vehicles","wifi","name^myChevrolet","name^myGMC","name^myBuick","name^myCadillac")
for n in ["Tesla","Rivian","Ford","Lincoln","Toyota","Lexus","Honda","Acura","Hyundai","Kia","Nissan","Infiniti","Subaru","Mazda",
          "BMW","Audi","Volkswagen","Porsche","Mercedes","Volvo","Jeep","Chrysler","Dodge","Polestar","Lucid","Genesis","Mitsubishi"]:
    r(n,"Vehicles","any","word:"+n)
r("Uconnect (Stellantis)","Vehicles","any","word:Uconnect")
r("Tire pressure sensor","Vehicles","ble","tag:tpms")
r("Mercedes MBUX","Vehicles","any","word:MBUX")
r("Wireless CarPlay / Android Auto","Vehicles","any","word:CarPlay","name*Android Auto")
# ---------------- Fleet
r("Samsara","Fleet","any","word:Samsara","vendor:Samsara")
r("Motive (KeepTruckin)","Fleet","any","word:Motive","word:KeepTruckin")
r("Geotab","Fleet","any","word:Geotab","vendor:Geotab")
r("PeopleNet / Trimble","Fleet","any","word:PeopleNet","vendor:Trimble")
r("Verizon Connect","Fleet","any","name*Verizon Connect","word:Networkfleet")
r("Omnitracs","Fleet","any","word:Omnitracs","vendor:Omnitracs")
r("CalAmp","Fleet","any","word:CalAmp","vendor:CalAmp")
r("Teltonika tracker","Fleet","any","vendor:Teltonika","name^FMB","name^FMC")
r("Fleet dashcam","Fleet","any","word:Lytx","word:DriveCam","word:Netradyne","word:Nauto")
r("Trailer / asset tracker","Fleet","ble","word:SkyBitz","word:ORBCOMM","word:Spireon")
# ---------------- Infrastructure
r("Smart utility meter","Infrastructure","any","vendor:Itron","vendor:Landis","vendor:Sensus","vendor:Aclara","vendor:Silver Spring","word:Itron")
r("EV charger","Infrastructure","any","word:ChargePoint","vendor:ChargePoint","word:Wallbox","word:JuiceBox","name^TeslaWallConnector","word:Electrify","word:EVgo")
r("Solar / battery gateway","Infrastructure","wifi","name^TEG-","word:Enphase","vendor:Enphase","word:SolarEdge","vendor:SolarEdge")
r("Traffic signal equipment","Infrastructure","any","vendor:Econolite","word:Econolite","vendor:Iteris","word:Iteris","vendor:Q-Free")
r("Traffic / travel-time sensor","Infrastructure","any","word:BlueTOAD","word:BlipTrack","word:Acyclica")
r("Industrial cellular gateway","Infrastructure","wifi","vendor:Digi International","vendor:Moxa","word:Moxa","vendor:InHand")
r("Transit / bus Wi-Fi","Infrastructure","wifi","word:BusWiFi","name*Transit WiFi","name^Amtrak")
r("OBD adapter","Vehicles","ble","word:OBDII","word:OBD2","name*Vgate","word:OBDLink","name=V-LINK")
r("TPMS / tire sensor","Vehicles","ble","word:TPMS")
# ---------------- Glasses
r("Ray-Ban | Meta glasses","Smart glasses","ble","name*Ray-Ban","name^RB Meta","service:FD5F")
r("Snap Spectacles","Smart glasses","ble","word:Spectacles")
r("Vuzix","Smart glasses","any","word:Vuzix")
# ---------------- Audio
r("AirPods / Beats","Audio","ble","company:004C:07","word:AirPods","word:Beats","tag:findmy-airpods")
r("Bose","Audio","ble","company:009E","word:Bose")
r("Sony audio","Audio","ble","name^WH-1000","name^WF-1000","name^LE_WH","name^LE_WF","name^WH-CH","name^WF-C")
for n in ["JBL","Sonos","Shokz","Jabra","Soundcore","Skullcandy","Marshall","Bang & Olufsen","Sennheiser","Nothing Ear"]:
    r(n,"Audio","ble","word:"+n if " " not in n and "&" not in n else "name*"+n)
r("Galaxy / Pixel Buds","Audio","ble","name*Galaxy Buds","name*Pixel Buds")
r("Ultimate Ears","Audio","ble","name^UE BOOM","name^UE WONDERBOOM","name^MEGABOOM")
# ---------------- Cameras (consumer)
r("Ring","Cameras","wifi","name^Ring-","name^Ring Setup")
for n in ["Wyze","Arlo","eufy","Blink","Reolink","GoPro","Insta360","Lorex","Swann","Zmodo"]:
    r(n,"Cameras","any","word:"+n,"vendor:"+n)
r("DJI Osmo","Cameras","any","word:Osmo")
r("Tapo camera","Cameras","any","name^Tapo_Cam","name^Tapo_C")
# ---------------- Thermostats
r("ecobee","Thermostats","any","word:ecobee","vendor:ecobee")
r("Nest","Thermostats","any","vendor:Nest Labs","name*Nest Thermostat")
r("Sensi","Thermostats","any","word:Sensi")
r("Honeywell Home","Thermostats","any","name*Honeywell","name^Lyric")
# ---------------- Access control
for n in ["August","Yale","Schlage","Nuki","Lockly","Kwikset","igloohome","Tedee","Ultraloq","SALTO","Level Lock","Kevo"]:
    r(n,"Smart locks","ble","word:"+n if " " not in n else "name*"+n)
r("Master Lock","Smart locks","ble","name*Master Lock","name*MasterLock")
# ---------------- Health
r("Dexcom CGM","Health","ble","word:Dexcom","name^DXCM")
for n in ["Omron","Withings","Phonak","Oticon","Starkey","ReSound","Widex","Signia","Jabra Enhance"]:
    r(n,"Health","ble","word:"+n if " " not in n else "name*"+n)
r("Smart scale","Health","ble","name*Scale","name*eufy T9")
# ---------------- Home IoT
r("Govee","Smart home","ble","word:Govee","name^ihoment_","name^GVH")
for n in ["SwitchBot","Shelly","Roku","Chromecast","Ruuvi","Aranet","Airthings","SensorPush","Inkbird","Hue","LIFX","Wemo","Kasa","myQ","Tuya","Sonoff","Wyze Lock"]:
    r(n,"Smart home","any","word:"+n if " " not in n else "name*"+n)
r("Samsung TV","Smart home","any","name^[TV]")
r("LG webOS TV","Smart home","any","name*webOS","name^[LG]")
r("Fire TV / Echo","Smart home","any","name*Fire TV","word:Echo","vendor:Amazon Technologies")
r("Printer / Wi-Fi Direct","Smart home","wifi","name^DIRECT-","name^HP-Print","word:EPSON","word:Canon","word:Brother")
r("Smart plug / bulb setup","Smart home","wifi","name^SmartLife-","name^ESP_","name^Smart Plug","name^SmartBulb")
r("Matter / HomeKit setup","Smart home","ble","service:FFF6","service:FE8F")
r("BTHome sensor","Smart home","ble","service:FCD2")
r("Xiaomi Mi Home sensor","Smart home","ble","service:FE95")
r("Thermometer (custom firmware)","Smart home","ble","service:181A","name^ATC_","name^LYWSD03")
r("SwitchBot sensor","Smart home","ble","service:FD3D","company:0969")
r("Ruuvi tag","Smart home","ble","company:0499")
r("Govee thermometer","Smart home","ble","company:EC88")
# ---------------- Routers & ISP
for n in ["Ubiquiti","Cisco","Meraki","Aruba","Ruckus","NETGEAR","TP-LINK","ASUSTek","Linksys","Belkin","eero","Huawei","Plume",
          "D-Link","ARRIS","Sagemcom","Technicolor","Vantiva","Zyxel","Routerboard","Peplink","GL Technologies","Fortinet","Juniper",
          "Extreme Networks","EnGenius","Calix","Actiontec","Hitron","Askey","Arcadyan","Sercomm","Tenda","Cudy","Buffalo","Synology",
          "Space Exploration","AVM GmbH","Edgecore","Ruijie","Cambium","Grandstream"]:
    nm = {"Routerboard":"MikroTik","Space Exploration":"Starlink (SpaceX)","ASUSTek":"ASUS","TP-LINK":"TP-Link","AVM GmbH":"FRITZ!Box","GL Technologies":"GL.iNet"}.get(n,n)
    r(nm,"Networks","wifi","vendor:"+n)
r("Starlink","Networks","wifi","word:STARLINK")
r("Xfinity","Networks","wifi","word:xfinitywifi","word:XFINITY")
r("Spectrum","Networks","wifi","word:SpectrumWiFi","name^Spectrum")
r("AT&T","Networks","wifi","name^ATT","word:AT&T")
r("Verizon","Networks","wifi","word:Verizon","name^Fios-")
r("T-Mobile","Networks","wifi","word:TMOBILE","name*T-Mobile")
r("Cox","Networks","wifi","word:CoxWiFi")
r("CenturyLink","Networks","wifi","word:CenturyLink")
r("Router default name","Networks","wifi","name^NETGEAR","name^TP-Link_","name^ASUS","name^Linksys","name^Tenda_","name^MySpectrumWiFi")
# ---------------- Mesh
r("Meshtastic","Mesh & LoRa","ble","service:6ba1b218-15a8-461f-9fa8-5dcae273eafd","name^Meshtastic")
r("MeshCore","Mesh & LoRa","ble","name^MeshCore")
r("goTenna","Mesh & LoRa","ble","word:goTenna")
r("RAK / SenseCAP LoRa","Mesh & LoRa","ble","name^RAK","word:SenseCAP","word:WisGate")
r("Helium","Mesh & LoRa","any","word:Helium")
# ---------------- Two-way radios (exact Bluetooth names)
r("BTECH / Vero radio","Ham & radio gear","ble",
  "name=UV-PRO","name=UV-50PRO","name=GA-5WB","name=VR-N75","name=VR-N76","name=VR-N7500","name=VR-N7600","name=DB50-B")
r("Icom radio","Ham & radio gear","ble","name^ICOM BT")
r("Yaesu wireless mic","Ham & radio gear","ble","name=SSM-BT10","name=SSM-BT20")
r("Kenwood wireless mic","Ham & radio gear","ble","name^KHS-55BT","name^KHS-56BT")
r("VGC wireless mic","Ham & radio gear","ble","name=BHM-88")
r("Bluetooth PTT","Ham & radio gear","ble","name=PTT-Z","name=PTT-AZ","name=PTT-Z01")
r("Mobilinkd TNC","Ham & radio gear","ble","word:Mobilinkd")
r("BLE KISS TNC","Ham & radio gear","ble","service:00000001-ba2a-46c9-ae49-01b0961f68bb","name*KISS TNC","word:TNC")
r("LoRa APRS tracker / iGate","Ham & radio gear","any","name^LoRaTracker","name^LoRa APRS","name^LoRa_APRS","word:CA2RXU","name^iGate")
# ---------------- Military
r("Laser rangefinder","Tactical gear","ble","name^LRF X","name^Steiner LRF","name^LRF1535","name^Steiner LRF1535")
# ---------------- Phones & PCs
r("Phone hotspot","Phones & computers","wifi","word:iPhone","word:Galaxy","word:Pixel","name^AndroidAP","name^AndroidShare","word:moto","word:OnePlus","word:Redmi")
r("Apple device (iPhone, iPad, Mac, Watch)","Phones & computers","ble","company:004C:10","company:004C:0C","company:004C:0F","tag:findmy-apple")
r("AirPlay speaker / Apple TV","Smart home","ble","company:004C:09")
r("Fast Pair device","Phones & computers","ble","service:FE2C")
r("Exposure Notification","Phones & computers","ble","service:FD6F")
r("Windows PC / Microsoft","Phones & computers","ble","company:0006")
r("Apple device","Phones & computers","ble","company:004C",fallback=True)
r("Samsung device","Phones & computers","ble","company:0075",fallback=True)
r("Google device","Phones & computers","ble","company:00E0",fallback=True)
r("Phone / laptop vendor","Phones & computers","wifi","vendor:Apple","vendor:Samsung","vendor:Google","vendor:Motorola Mobility","vendor:Xiaomi","vendor:OnePlus",fallback=True)
# ---------------- Power & solar
r("EcoFlow","Power & solar","any","word:EcoFlow","name^EcoFlow")
r("Jackery","Power & solar","any","word:Jackery")
r("Bluetti","Power & solar","any","word:Bluetti","word:BLUETTI")
r("Anker SOLIX","Power & solar","any","word:SOLIX","name*Anker Power")
r("Victron","Power & solar","any","vendor:Victron","word:Victron","word:SmartSolar","word:SmartShunt","name^BMV-","word:BlueSolar")
r("Renogy","Power & solar","ble","word:Renogy","name^BT-TH-","name^RNGRBP")
r("Goal Zero","Power & solar","any","name*Goal Zero","word:Yeti")
r("Lithium battery BMS","Power & solar","ble","word:LiTime","word:Redodo","name*Battle Born","name*Dakota Lithium","name^JK-","word:xiaoxiang","name^SOK-")
# ---------------- Mobility
r("Segway-Ninebot","Mobility","ble","word:Ninebot","word:Segway","name^NBScooter")
r("Xiaomi scooter","Mobility","ble","name^MIScooter")
r("Lime / Bird rental","Mobility","ble","word:Lime","word:Bird")
r("Specialized Turbo","Mobility","ble","name*Specialized","word:TURBO")
r("E-bike brand","Mobility","ble","word:VanMoof","word:Super73","word:RadPower","name*Rad Power","word:Aventon","word:Trek","word:Cannondale","word:Gazelle")
r("E-bike drive system","Mobility","ble","word:Bosch eBike","name*eBike","word:SHIMANO","word:Di2","word:Bafang")
r("Onewheel / e-board","Mobility","ble","word:Onewheel","word:Boosted","word:Evolve")
r("Scooter brand","Mobility","ble","word:Gotrax","name*Hover-1","word:Unagi","word:Apollo","word:Kaabo")
# ---------------- Pets & kids
r("Pet tracker / collar","Pets & kids","ble","word:Tractive","name*Halo Collar","word:Whistle","word:SpotOn","word:Wagz","word:PetSafe")
r("Pet camera","Pets & kids","any","word:Furbo","word:Petcube")
r("Baby monitor","Pets & kids","any","word:Owlet","word:Nanit","word:Miku","word:Snoo","word:CuboAi","name*Cubo Ai")
r("Kids' watch / tracker","Pets & kids","any","word:Jiobit","word:AngelSense","word:GizmoWatch","word:TickTalk","word:Xplora")
# ---------------- Gaming & VR
r("Xbox controller","Gaming & VR","ble","name*Xbox Wireless Controller","name^Xbox")
r("PlayStation controller","Gaming & VR","ble","word:DualSense","word:DUALSHOCK","name=Wireless Controller")
r("Nintendo controller","Gaming & VR","ble","word:Joy-Con","name=Pro Controller","word:Nintendo")
r("VR headset","Gaming & VR","any","name*Meta Quest","word:Quest","word:Oculus","word:PICO")
r("Game controller","Gaming & VR","ble","word:8BitDo","name*Steam Controller","word:Backbone","word:GameSir")
r("Handheld PC","Gaming & VR","any","name*Steam Deck","name*ROG Ally","name*Legion Go")

# ---------------- Other
r("DIY serial board","Other","ble","service:6e400001-b5a3-f393-e0a9-e50e24dcca9e")
r("ESP32 / ESP8266 board","Other","any","vendor:Espressif",fallback=True)
r("Raspberry Pi","Other","any","vendor:Raspberry Pi")
r("Smart soldering iron","Other","ble","word:Pinecil")

# dedupe exact duplicate conditions inside a rule
for o in R: o["match"]=list(dict.fromkeys(o["match"]))
cats=set(o["cat"] for o in R)
json.dump({"version":1,"note":"PocketRecon built-in rules. Written by Hamer Radio Labs from public identifiers (Bluetooth SIG assigned numbers, IEEE vendor names, product names). Matches are best guesses.","rules":R},
          open(__import__('os').path.join(__import__('os').path.dirname(__file__),'..','app','src','main','assets','signatures.json'),'w'),indent=1,ensure_ascii=False)
print(len(R),"rules,",len(cats),"categories:",sorted(cats))
