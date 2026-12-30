# CTS Tap

**English** | [Русский](./README.md)

Opens **Google Circle to Search** with a short tap on the gesture navigation bar. No root, no internet access, no permissions at all.

**[⬇ Download the latest version](../../releases/latest)**

## What it is for

Pixel phones and Samsung flagships have **Circle to Search**: hold the navigation bar at the bottom of the screen, circle anything with your finger, and Google searches for it. No screenshots, no copying text, no switching apps.

Many other phones can't do this, even though the Google app supports Circle to Search on them. Chinese ROMs are the typical case. On a vivo phone with the Chinese build of OriginOS, for example, holding the bar does nothing or opens the vendor's own search. These ROMs simply don't have the system service that Pixel uses to start Circle to Search.

**CTS Tap brings the gesture back.** Tap the navigation bar briefly (or hold it), and Google's real Circle to Search opens, just as on a Pixel.

### Problems it solves

- **No Circle to Search from the navigation bar**, although the Google app supports it.
- **Other workarounds need a long-press or a swipe from a corner.** Here a tap is enough.
- **Invisible touch zones of other workarounds get in the way of the keyboard** (e.g. in the bottom corners, where the language key is) **and of video player controls.** Here the zone is narrow, centred over the bar, and is removed while the keyboard is open or an app is fullscreen.
- **A permanent "app is displaying over other apps" notification.** There is none: the zone is drawn by an accessibility service, which doesn't need the "display over other apps" permission.

### Tested on

| | |
|---|---|
| Phone | **vivo X300 Ultra** (V2547A) |
| ROM | **OriginOS 6, Chinese (CN) build**, Android 16 |
| Navigation | gestures |
| Google app | set as the default assistant |

Verified:
- a tap and a hold on the bar open the native Circle to Search;
- swiping home, back and to recent apps works as before;
- while the keyboard is open there is no zone, and the bottom keys (including the language switch) work normally;
- in fullscreen (photo viewer) there is no zone, and a tap at the bottom of the screen goes to the app;
- updates install over the previous version and the service stays on.

It should work the same on other phones where Google supports Circle to Search, but this has not been tested. If it works (or doesn't) on another model, please open an [issue](../../issues) with the model and ROM version.

## Installation

1. **If you have another app that starts Circle to Search** (with a gesture from the bar or a corner), it's best to uninstall it: two such apps will get in each other's way.
2. **Download and install** `cts-tap-<version>.apk` from [Releases](../../releases/latest). The phone will ask you to allow installs from that source.
3. **Set Google as the assistant**: Settings → Apps → Default apps → Digital assistant app → Google. The path differs between ROMs; it's easiest to search Settings for "assistant". The CTS Tap app has a button that opens this screen.

   Over adb:
   ```
   adb shell cmd role add-role-holder android.app.role.ASSISTANT com.google.android.googlequicksearchbox 0
   ```
4. **Android 13 and newer, if you installed the APK from a browser or file manager:** the system may refuse to turn the service on ("Restricted setting"). Open Settings → Apps → CTS Tap → ⋮ menu → "Allow restricted settings".
5. **Turn on the service**: open CTS Tap → "Accessibility settings" → under downloaded (installed) services choose **CTS Tap** → turn it on → "Allow". On vivo the "Allow" button becomes active after a 7-second countdown.

   On vivo you can't turn the service on with `adb shell settings put secure enabled_accessibility_services ...`: the ROM resets the value right away. Use the Settings screen.
6. **Done.** Tap the navigation bar at the bottom centre of the screen. To check without the gesture, use "Try it now" in the app.

## Settings

| Setting | What it does |
|---|---|
| Tap the bar | trigger with a short tap (on by default) |
| Hold the bar | trigger with a hold (on by default) |
| Hold time | 300, 500 (default) or 700 ms. On vivo, holding the bar itself inside an app triggers after about 150 ms: past that the ROM takes the touch for itself |
| Tap zone size | small 100×20, medium 140×24 (default), large 200×32 dp |
| Opens | Circle to Search or Google Lens |
| Vibrate on trigger | short haptic feedback; follows the system touch-vibration setting |

## Troubleshooting

- **A tap does nothing.** Check that the service is on: the app says "Service is on". Some ROMs turn accessibility services off when memory is low or after an update; turn it on again.
- **"Could not open Circle to Search" appears.** Google isn't the default assistant (step 3).
- **Google opens, but not Circle to Search.** Google doesn't support Circle to Search on this device, account or region. Choose "Google Lens" in the settings.
- **The service turns itself off.** On vivo, Xiaomi and similar: Settings → Apps → CTS Tap → Battery → allow background activity. Don't clear the app from recents.
- **The zone gets in the way of a button at the bottom of the screen.** Make the zone smaller, or turn off tap and keep only hold.
- **YouTube offers "accessibility player controls".** YouTube offers them to anyone with an accessibility service turned on. You can dismiss it; it doesn't affect CTS Tap.

## Security and privacy

- **No permissions at all**: no internet, no storage, no vibration. The app physically cannot send anything anywhere.
- An accessibility service is a powerful permission. CTS Tap uses it to see the **list of windows** on screen, so it notices the keyboard and fullscreen mode. Android requires the `canRetrieveWindowContent` flag for that, which technically also gives access to window content. The code doesn't read it, and that's easy to check: the whole service is one file, [`TapService.kt`](app/src/main/java/io/github/randvell/ctstap/TapService.kt).
- When Circle to Search opens, Google receives a screenshot of the screen — same as on a Pixel.
- The APK is built in GitHub Actions from this repository and always signed with the same key. Certificate fingerprint (SHA-256):
  ```
  0a:d8:cf:8e:d2:20:8e:d8:d8:39:41:bf:39:c3:20:f4:2e:62:70:3e:15:72:0a:85:7f:52:ec:5a:d6:0d:fa:44
  ```
  To check: `apksigner verify --print-certs cts-tap-<version>.apk`. Each release also lists the SHA-256 of its APK.

## How it works

- An accessibility service keeps an invisible zone over the gesture bar at the bottom centre of the screen. It is a `TYPE_ACCESSIBILITY_OVERLAY` window.
- A short tap where the finger barely moves (up to 14 dp, up to 400 ms), or a hold, invokes the default assistant with the `omni.entry_point` parameter — the way the Pixel launcher does it. If Google supports Circle to Search on the device, that's what opens. The call goes through a hidden system API, so the app uses [HiddenApiBypass](https://github.com/LSPosed/AndroidHiddenApiBypass).
- Swipes from the bar are handled by the system: gesture navigation reads touches before apps do and cancels ours as soon as it recognises a swipe.
- The zone is removed while a keyboard is on screen or while an app has hidden the system bars (fullscreen).

## Uninstalling

Uninstall CTS Tap the usual way (or `adb uninstall io.github.randvell.ctstap`). If you no longer want Google as the assistant, change it in Settings.

## Building

Requires JDK 17 and the Android SDK.

```
./gradlew assembleDebug
```

The APK ends up in `app/build/outputs/apk/debug/`.

In GitHub Actions:
- **Build** — on every push, builds a debug APK (artifact `cts-tap-debug`). The Gradle wrapper is validated.
- **Release** — on a `vX.Y.Z` tag (matching `versionName` in `app/build.gradle.kts`), builds a signed APK, checks the certificate fingerprint and publishes a release. A manual run builds a signed APK as an artifact without publishing.

The signing key lives in repository secrets (`CTS_KEYSTORE_BASE64`, `CTS_KEYSTORE_PASSWORD`) and never enters the repository.

## License

[MIT](./LICENSE).

Invoking Circle to Search via `omni.entry_point` is a technique long known in the community, e.g. from [MiCTS](https://github.com/parallelcc/MiCTS). The CTS Tap code is written from scratch.
