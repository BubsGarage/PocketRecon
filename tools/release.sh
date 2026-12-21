#!/usr/bin/env bash
# PocketRecon release helper. Run from anywhere inside the project.
#
#   tools/release.sh --make-key     one time: make the signing key + keystore.properties
#   tools/release.sh                build and sign PocketRecon-<version>.apk, and check it
#   tools/release.sh --publish      ...then commit, tag, push and make the GitHub release
#
# The first --publish also creates the public GitHub repo BubsGarage/PocketRecon if it isn't there.
set -euo pipefail
cd "$(dirname "$0")/.."

REPO="BubsGarage/PocketRecon"
KEY="$HOME/keys/pocketrecon-release.jks"
ALIAS="pocketrecon"

say()  { printf '\n\033[1;33m== %s\033[0m\n' "$*"; }
die()  { printf '\n\033[1;31m!! %s\033[0m\n' "$*" >&2; exit 1; }

# ------------------------------------------------------------------ one-time signing key
if [ "${1:-}" = "--make-key" ]; then
    [ -f "$KEY" ] && die "$KEY already exists. Keep using it: updates need the same key forever."
    mkdir -p "$(dirname "$KEY")"
    say "Making the PocketRecon signing key (pick a strong password and write it down)"
    keytool -genkeypair -v -keystore "$KEY" -alias "$ALIAS" -keyalg RSA -keysize 4096 -validity 36500 \
        -dname "CN=PocketRecon, OU=Hamer Radio Labs, O=Bub's Garage, C=US"
    read -r -s -p "Type the same key password again for keystore.properties: " PW; echo
    umask 077
    cat > keystore.properties <<EOF
storeFile=$KEY
storePassword=$PW
keyAlias=$ALIAS
keyPassword=$PW
EOF
    say "Done. BACK UP $KEY (e.g. to Zima). If it's lost, nobody can update PocketRecon without reinstalling."
    exit 0
fi

PUBLISH=0
[ "${1:-}" = "--publish" ] && PUBLISH=1

[ -f keystore.properties ] || die "No keystore.properties. Run: tools/release.sh --make-key"
VER=$(sed -n 's/.*versionName "\(.*\)".*/\1/p' app/build.gradle | head -1)
[ -n "$VER" ] || die "Couldn't read versionName from app/build.gradle"
APK="PocketRecon-$VER.apk"
say "PocketRecon $VER"

# ------------------------------------------------------------------ vendor list inside the APK
OUI=app/src/main/assets/oui.csv
if [ ! -f "$OUI" ] || [ -n "$(find "$OUI" -mtime +30 2>/dev/null)" ]; then
    say "Refreshing the IEEE vendor list"
    tools/update-oui.sh
fi

# ------------------------------------------------------------------ build, sign, check
say "Building the signed release"
unset JAVA_HOME
./gradlew --quiet clean assembleRelease
OUT=app/build/outputs/apk/release/app-release.apk
[ -f "$OUT" ] || die "No signed APK came out. Check keystore.properties."
SIGNER=$(ls -d "$HOME"/Android/Sdk/build-tools/*/ 2>/dev/null | sort -V | tail -1)apksigner
"$SIGNER" verify --print-certs "$OUT" | head -3
cp "$OUT" "$APK"
say "Built $APK ($(du -h "$APK" | cut -f1))"

if [ $PUBLISH -eq 0 ]; then
    echo "Install it:   adb install -r $APK"
    echo "  (a phone with a debug build must uninstall PocketRecon first: different signing key)"
    echo "Publish it:   tools/release.sh --publish"
    exit 0
fi

# ------------------------------------------------------------------ GitHub
command -v gh >/dev/null || die "Install the GitHub CLI first: sudo apt install gh && gh auth login"
[ -d .git ] || { say "Starting the git repo"; git init -q -b main; }
git add -A
git diff --cached --quiet || git commit -q -m "PocketRecon $VER"
if ! gh repo view "$REPO" >/dev/null 2>&1; then
    say "Creating the public repo $REPO"
    gh repo create "$REPO" --public --source . --remote origin \
        --description "See what's broadcasting around you, and know when something is following you. A Hamer Radio Labs app."
fi
git remote get-url origin >/dev/null 2>&1 || git remote add origin "https://github.com/$REPO.git"
git tag -f "v$VER"
git push -q -u origin main
git push -q -f origin "v$VER"

# release notes: this version's section of CHANGELOG.md
NOTES=$(mktemp)
awk -v v="$VER" '$0 ~ "^## " v {on=1; next} /^## /{if(on) exit} on' CHANGELOG.md > "$NOTES"
[ -s "$NOTES" ] || echo "PocketRecon $VER" > "$NOTES"
say "Publishing the GitHub release v$VER"
gh release create "v$VER" "$APK" --repo "$REPO" --title "PocketRecon $VER" --notes-file "$NOTES"
rm -f "$NOTES"
say "Live: https://github.com/$REPO/releases/tag/v$VER"
