#!/usr/bin/env bash
# Builds the optional Magisk module for the lock screen and AOD clock (Evolution X):
#   tools/build-module.sh [main theme] [alt theme]      # default: original-new booru-lewd
# → dist/moeclock-lockscreen.zip. Needs Python 3, the Android SDK build tools, and internet for the digits.
# The digits are downloaded for this build only: the zip is for your own phone, don't redistribute it.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
main="${1:-original-new}"; alt="${2:-booru-lewd}"
build="$root/build/module"; venv="$root/tools/.venv"
version="$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' "$root/app/build.gradle.kts")"
code="$(sed -n 's/.*versionCode = \([0-9]*\).*/\1/p' "$root/app/build.gradle.kts")"

if [ ! -x "$venv/bin/python" ]; then
    python3 -m venv "$venv"
    "$venv/bin/pip" install -q fonttools pillow
fi

python3 -I "$root/tools/fetch-theme.py" "$main" "$alt"
rm -rf "$build"; mkdir -p "$build"
cp -r "$root/magisk/module/." "$build/"
"$venv/bin/python" -I "$root/tools/make-fonts.py" "$main" "$alt" "$build/system/product/fonts"
"$root/overlay/build.sh" "$build/overlays" "Moe Counter · $main" "Moe Counter · $alt"
mkdir -p "$build/system/product/overlay/ClockFontMoe" "$build/system/product/overlay/ClockFontMoeLewd"
mv "$build/overlays/ClockFontMoeOverlay.apk" "$build/system/product/overlay/ClockFontMoe/"
mv "$build/overlays/ClockFontMoeLewdOverlay.apk" "$build/system/product/overlay/ClockFontMoeLewd/"
rmdir "$build/overlays"
cat > "$build/module.prop" <<PROP
id=moeclock_font
name=Moe Clock: lock screen digits
version=$version
versionCode=$code
author=konzumik
description=Moe-Counter digits ($main / $alt) in the Evolution X lock screen clock font picker: lock screen and AOD.
PROP

mkdir -p "$root/dist"
rm -f "$root/dist/moeclock-lockscreen.zip"
(cd "$build" && zip -qr "$root/dist/moeclock-lockscreen.zip" .)
echo "$root/dist/moeclock-lockscreen.zip"
