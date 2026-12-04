#!/usr/bin/env bash
# Builds the two lock screen clock font overlays (the way Evolution X's own ClockFont*Overlay are made):
#   overlay/build.sh <out dir> "<label 1>" "<label 2>"
# An overlay only names a system font family (config_clockFontFamily); the fonts themselves go to /product/fonts
# with the Magisk module. Package names and families are the same as in 0.1, so the module updates in place.
# Signed with the Android debug key ($ANDROID_USER_HOME or ~/.android), or a throwaway key if there is none.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
out="$(realpath -m "${1:?out dir}")"; label1="${2:-Moe Counter}"; label2="${3:-Moe Counter Alt}"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
BT="$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)"
JAR="$(ls -d "$SDK"/platforms/android-3[6-9]* | sort -V | head -1)/android.jar"
work="$(mktemp -d)"; trap 'rm -rf "$work"' EXIT
mkdir -p "$out"

key="${ANDROID_USER_HOME:-$HOME/.android}/debug.keystore"
[ -f "$key" ] || key="$HOME/.config/.android/debug.keystore"
if [ ! -f "$key" ]; then
    key="$work/throwaway.keystore"
    keytool -genkeypair -keystore "$key" -storepass android -keypass android -alias androiddebugkey \
        -dname "CN=Android Debug,O=Android,C=US" -keyalg RSA -validity 10000 >/dev/null 2>&1
fi

xml_escape() { sed -e 's/&/\&amp;/g' -e 's/</\&lt;/g' -e "s/'/\\\\'/g" <<<"$1"; }

build() { # $1 apk name, $2 package, $3 font family, $4 label in the picker
    local w="$work/$1"; mkdir -p "$w/res/values"
    cat > "$w/AndroidManifest.xml" <<XML
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="$2">
    <overlay android:targetPackage="android" android:priority="1"
        android:category="android.theme.customization.lockscreen_clock_font" />
    <application android:label="@string/font_label" android:hasCode="false">
        <meta-data android:name="android.theme.customization.REQUIRED_SYSTEM_FONTS" android:value="$3" />
    </application>
</manifest>
XML
    cat > "$w/res/values/strings.xml" <<XML
<resources>
    <string name="config_clockFontFamily" translatable="false">$3</string>
    <string name="font_label">$(xml_escape "$4")</string>
</resources>
XML
    "$BT/aapt2" compile --dir "$w/res" -o "$w/res.zip"
    "$BT/aapt2" link -I "$JAR" --manifest "$w/AndroidManifest.xml" --min-sdk-version 31 --target-sdk-version 36 \
        --version-code 2 --version-name 0.2 -o "$w/unsigned.apk" "$w/res.zip"
    "$BT/zipalign" -f 4 "$w/unsigned.apk" "$w/aligned.apk"
    "$BT/apksigner" sign --ks "$key" --ks-pass pass:android --out "$out/$1.apk" "$w/aligned.apk"
    rm -f "$out/$1.apk.idsig"
}
build ClockFontMoeOverlay com.android.theme.lockscreen_clock_font.moecounter moe-counter "$label1"
build ClockFontMoeLewdOverlay com.android.theme.lockscreen_clock_font.moecounterlewd moe-counter-lewd "$label2"
ls -la "$out"
