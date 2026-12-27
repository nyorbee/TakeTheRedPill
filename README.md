# TakeTheRedPill

A **Dynamic Island for Android with a clean, modern look**. When something is playing (a podcast, music, an audiobook), a thin progress ring appears around the front camera, with the cover art and a small equalizer on one side and the time left on the other. Tap it to expand: cover art, title, a progress bar and big keys for previous / rewind / play / forward / next. When nothing is playing, the island disappears.

TakeTheRedPill is the modern sister of [TakeTheBluePill](https://github.com/nyorbee/TakeTheBluePill), which does the same in the style of DOS. Both apps share the same code and features; only the look is different.

<p align="center">
  <img src="screenshots/icon.png" width="140" alt="TakeTheRedPill icon">
</p>

<p align="center">
  <img src="screenshots/collapsed.png" width="600" alt="Collapsed island: dark, light and cover colours"><br>
  <img src="screenshots/expanded-compact.png" width="600" alt="Expanded island, compact: dark and cover colours"><br>
  <img src="screenshots/expanded-large.png" width="600" alt="Expanded island, large, light">
</p>

<p align="center">
  <img src="screenshots/settings-en.png" width="720" alt="Setup and settings, light and dark">
</p>

## Features

- **Collapsed island**: one smooth pill around the camera (or separate pills, if you prefer) with a progress ring that fills as the track plays, plus the cover art and equalizer (9 styles: bars, wave, dots, mirror, lines, peaks, pulse, steps, oscilloscope) in one pill and a bold remaining-time pill of the same width on the other side. With the time turned off, the cover sits on one side and the equalizer on the other. On phones without a camera cut-out, the cover sits inside the ring.
- **Expanded island**, two sizes:
  - **Compact** (default): a big cover with a soft shadow (a light glow on dark backgrounds), the title, artist and progress bar next to it, keys below.
  - **Large**: big cover in the corner with the title and artist next to it, a big time left, a thick progress bar and keys.
  - Both can show the blurred cover in the background (can be turned off).
- **Keys**: all five (previous, −10, play / pause, +30, next), only seeking, or only previous / next. Seek steps are adjustable.
- **Colours**: automatic (follows the phone's light / dark mode), light, dark, or **from the cover art** – background, keys, progress bar and ring take different colours from the cover, and text always stays readable.
- **Remaining time respects playback speed**, with a speed badge.
- **Configurable gestures** on the collapsed and the expanded island: tap, double tap, hold, swipe left, swipe right.
- **Hiding rules**, **size and position** sliders with a "Fit to camera" button, and a **preview** that shows the real island while you change settings.
- **Per-app filter and per-app profiles**: the island shows only the players you pick, and any player can have its own colours, keys and gestures.
- **Settings backup** to a JSON file.
- **First run setup** that walks you through every permission, with steps for each phone brand.
- **Polish and English**.
- **No internet permission**. Nothing ever leaves the phone.

## Permissions

| Permission | Why |
|---|---|
| Notification access | The only way for an app to see what's playing (title, cover, position) and to control the player. Notification content is not read. |
| Accessibility (optional, recommended) | Lets the island sit at the very top of the screen, around the camera. Without it, the island sits just below the status bar. The service does not read the screen and you're asked for consent first. |
| Display over other apps | Needed if accessibility is off. Also lets the island open the player. |
| Unrestricted battery | So Android doesn't kill the app in the background. |

On Android 13 and newer, apps installed outside the Play Store can't get notification access or accessibility until you allow it: open **App info** and find **Allow restricted settings** (in the ⋮ menu or at the bottom of the page). The setup screen tells you when.

## Download

Get the latest `.apk` from [Releases](../../releases).

## Requirements

- Android 10 or newer
- A player that shows a media notification with controls (AntennaPod, Spotify, YouTube Music, Pocket Casts, most others)

## Building from source

Plain Java, no external libraries. The island is drawn on a `Canvas`, and the settings are a WebView page (`app/src/main/assets/index.html`).

1. Open the folder in **Android Studio** and wait for the Gradle sync.
2. **Build → Generate Signed App Bundle or APK → APK**, create a keystore (keep it outside the repo), choose `release`.

## Credits

Font: **Onest** by The Onest Project Authors, licensed under the [SIL Open Font License 1.1](https://openfontlicense.org) (`app/src/main/assets/onest-LICENSE.txt`).

## Privacy

No data is collected or shared, and the app has no internet permission. See [PRIVACY.md](PRIVACY.md).

## License

MIT (the font keeps its own SIL Open Font License)

## Author

Made by [IT Guy](https://itguy.com.pl)
