# Releasing PocketRecon

Everything runs from the project folder on CentralControl.

## One time

```bash
sudo apt install gh && gh auth login     # if the GitHub CLI isn't set up yet
tools/release.sh --make-key              # makes ~/keys/pocketrecon-release.jks + keystore.properties
```

**Back up `~/keys/pocketrecon-release.jks`** (to Zima, for example). Android only installs updates signed with the same key, so if it's lost everyone has to uninstall PocketRecon to update.

## Each release

1. Bump `versionCode` (always up by 1) and `versionName` in `app/build.gradle`.
2. Add a `## x.y.z` section to `CHANGELOG.md`. It becomes the GitHub release notes and the app's "What's new".
3. Build and test:
   ```bash
   tools/release.sh
   adb install -r PocketRecon-x.y.z.apk
   ```
4. Publish:
   ```bash
   tools/release.sh --publish
   ```
   The first time, this also creates the public repo `BubsGarage/PocketRecon`.

Phones with a debug build (from `assembleDebug`) have to uninstall PocketRecon once before installing a release build, because the signing keys differ.


## Building on a Mac

Install Android Studio and open it once so it downloads the SDK (into `~/Library/Android/sdk`), then `brew install gh && gh auth login`.
Copy the signing key and `keystore.properties` from your Linux machine: the key goes in `~/keys/pocketrecon-release.jks`, and
`keystore.properties` goes in the project folder. `tools/release.sh` points it at the Mac path by itself, and uses Android Studio's Java.
