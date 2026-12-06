<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/hero-dark.png">
    <img src="docs/hero-light.png" alt="Moe Clock — a phone with the clock widget in Moe-Counter digits, and the theme gallery" width="100%">
  </picture>
</p>

**English** · [Русский](README.ru.md)

Built with [Claude Code](https://claude.com/claude-code) — Anthropic's AI coding agent is my pair programmer on this project.

# Moe Clock

A home screen clock widget for Android in [Moe-Counter](https://github.com/journey-ad/Moe-Counter) digits: anime
girls holding up the numbers. Pixel art stays sharp.

## Features

- **28 digit themes** from Moe-Counter in a live gallery, all with anime girls. Animated themes move on the widget
  too.
- **Two themes at once**: a main one and one for a tap. A tap on the widget switches between them, or opens your
  alarms, or does nothing.
- **Material 3 Expressive app** in your wallpaper's colours: a big live preview of the clock, the gallery, the
  widget options.
- **The widget**: the date above the time, over the wallpaper or on a card in the system's dynamic colours, any size
  from 2×1, the phone's 12/24-hour setting. It redraws at the start of every minute without waking the phone.
- **Lock screen and AOD** (optional, Android 12+, needs root): a Magisk module adds the digits to the Evolution X clock font
  picker, and the app switches them in one tap.
- **English and Russian**, following the system language.

## About the digits

Moe-Counter's code is MIT, but its license [excludes the themes](https://github.com/journey-ad/Moe-Counter#license):
the pictures belong to their authors. So none of them ship with the app or live in this repository. The app downloads
a theme from the Moe-Counter repository on GitHub the first time you see it (ten small files, kept afterwards), and
that is the only thing it uses the internet for.

The gallery keeps only the themes with anime girls, 28 of Moe-Counter's 60: no plain numbers, objects, animals or boys.
`gelbooru-h` and `moebooru-h` are left out too. Themes named after adult sites (`booru-lewd`, `rule34`,
`booru-qualityhentais`) carry an **18+** badge.

## Installation

1. Download `MoeClock-<version>.apk` from **[Releases](https://github.com/Konzumik/moeclock/releases/latest)** and
   install it. Android 12 or newer.
   For Android 8–11 there is a widget-only build, `MoeClock-<version>-android8.apk` (see below).
2. Open the app once: it downloads the default digits.
3. Tap **Add to home screen**, or long-press the home screen → *Widgets* → *Moe Clock*.

> [!NOTE]
> Some ROMs (LineageOS and its forks, Evolution X) can deny network access per app. If the digits don't download,
> allow it under *App info → Mobile data & Wi‑Fi → Network access*.

**Android 8–11.** The `-android8` build is the same widget and app without the lock screen part (the Magisk module is
for Evolution X, Android 12+). These versions have no dynamic colours, so the app and the widget card use a fixed
pink scheme, and the widget picker shows the app icon instead of your digits. Not tested on a real Android 8–11 phone
yet.

Or build it yourself (JDK 17+, Android SDK with platform 37.2: Compose 1.13 compiles against it, the app targets 36):

```bash
./gradlew dist
# → dist/MoeClock-<version>.apk (Android 12+) and dist/MoeClock-<version>-android8.apk (Android 8–11)
```

Release signing comes from `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`) or
`SIGNING_*` environment variables; on CI from the repository secrets `SIGNING_KEYSTORE_B64`, `SIGNING_STORE_PASSWORD`,
`SIGNING_KEY_ALIAS` and `SIGNING_KEY_PASSWORD`. Without them the build uses the debug key.

## How the widget works

Launchers ignore app fonts inside widgets, so the time is made of pictures: one `ImageView` per digit, or a
`ViewFlipper` of frames for animated themes, the only animation app widgets allow. GIFs are sampled on a 100 ms grid
(the flipper's step) and identical neighbouring frames are merged. Pixel art is enlarged by a whole factor without
smoothing. Heavy animations are scaled down first, then thinned out, so one update stays under 10 MB of bitmaps.

An exact alarm that doesn't wake the phone redraws the widget at the start of every minute; with the screen off it
waits for the screen to come on. On Android 15+ the widget picker shows your real digits (a generated preview).

## Lock screen and AOD

Evolution X lets you pick the lock screen clock font. Each choice is an overlay of the category
`android.theme.customization.lockscreen_clock_font` that names a system font family. The Magisk module adds two
such families made from Moe-Counter digits (colour fonts with bitmap glyphs, like emoji) and an overlay for each.
The digits can't be redistributed, so you build the module yourself:

```bash
tools/build-module.sh                      # original-new and booru-lewd
tools/build-module.sh nixietube-1 miku     # or any two themes
# → dist/moeclock-lockscreen.zip, for your own phone
```

It needs Python 3 (it makes a venv with fontTools and Pillow in `tools/.venv`), the Android SDK build tools and an
internet connection. Install the zip in Magisk and reboot, then in the app: **Lock screen and AOD** → pick the digits
→ **Apply**. That needs root: the app turns on the overlay, switches to the default clock face (the font only applies
to it) and restarts SystemUI, which reads the clock font when it starts. On the lock screen the digits don't move
(the first frame of a GIF).

Tested on Evolution X 16 (Pixel 6 Pro). On ROMs without this font picker, stock Pixel included, the module does
nothing. To undo it, choose **Off** in the app, remove the module in Magisk and reboot.

## Project layout

- `app/` — the Android app, Kotlin and Jetpack Compose: `Themes.kt` (the theme list and downloads), `Digits.kt`
  (GIF frames), `MoeWidget.kt`, `DownloadJob.kt`, `Lockscreen.kt`, `Home.kt` (the screen).
- `tools/` — `fetch-theme.py`, `make-fonts.py`, `build-module.sh`, `make-icon.py` (the launcher icon is our own pixel
  art), `set-ci-secrets.sh`.
- `overlay/build.sh` and `magisk/module/` — the lock screen overlays and the module skeleton.

## License

[MIT](LICENSE) © 2026 konzumik, for the code in this repository.

The digits are [Moe-Counter](https://github.com/journey-ad/Moe-Counter) themes (by journey-ad and their authors), not
included and not covered by this license. Icons: [Material Symbols](https://fonts.google.com/icons), Apache 2.0.
