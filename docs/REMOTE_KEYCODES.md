# TV Remote Keycode Guide

Reference guide of hardware remote button keycodes by TV brand and model for Afterglow TV.

When the stock Google TV home screen (`com.google.android.apps.tv.launcherx`) is disabled, some remote buttons stop
working because vendor shortcut handlers or Android's `GlobalKeyManager` try to route them through the disabled stock
launcher. This guide tracks verified keycodes, how Android delivers them, and which target app or intent each button
should open.

---

## Delivery Paths

| Path | Behavior when `launcherx` is disabled | How Afterglow TV handles it |
|---|---|---|
| **`MainActivity`** | Delivered to `MainActivity.dispatchKeyEvent(KeyEvent)` (`publishKeyEvent` reaches `com.home.livingroom`) | Map directly in [`MainActivity.java`](../app/src/main/java/com/home/livingroom/MainActivity.java) |
| **`GlobalKeyManager`** | Consumed by `PhoneWindowManager` and broadcast only to `launcherx/.remotecontrol.GlobalKeyListener_Receiver`; never reaches `MainActivity` | Requires an opt-in `AccessibilityService` key filter (planned in [`ROADMAP.md`](../ROADMAP.md#global-remote-shortcut-buttons-todo)) |

---

## Standard Android TV / Google TV

| Button | Keycode | Constant | Target in Afterglow TV | Delivery Path |
|---|---:|---|---|---|
| D-pad Left / Right | `21` / `22` | `KEYCODE_DPAD_LEFT` / `KEYCODE_DPAD_RIGHT` | Move between apps (or reorder app) | `MainActivity` |
| OK / Enter | `23` / `66` | `KEYCODE_DPAD_CENTER` / `KEYCODE_ENTER` | Launch app; hold to reorder (or open Afterglow settings on ⚙) | `MainActivity` |
| Back / Escape | `4` / `111` | `KEYCODE_BACK` / `KEYCODE_ESCAPE` | Cancel reorder / close Afterglow settings | `MainActivity` |
| Settings | `176` | `KEYCODE_SETTINGS` | `android.settings.SETTINGS` | `MainActivity` |
| Menu / Info | `82` / `165` | `KEYCODE_MENU` / `KEYCODE_INFO` | Toggle Afterglow settings overlay | `MainActivity` |
| Search | `84` | `KEYCODE_SEARCH` | `android.intent.action.ASSIST` | `MainActivity` |
| Guide / TV / DVR | `172` / `170` / `173` | `KEYCODE_GUIDE` / `KEYCODE_TV` / `KEYCODE_DVR` | Live TV Guide (`com.tcl.waterfall.overseas.action.live` if present, else `com.tcl.tv.plus` or `TvContract.Channels.CONTENT_URI`) | `MainActivity` *(or `GlobalKeyManager` for `KEYCODE_GUIDE` on some TVs)* |
| Media Controls | `85`–`90`, `126`–`127` | `KEYCODE_MEDIA_*` | Dispatched via `AudioManager.dispatchMediaKeyEvent` | `MainActivity` |

---

## TCL Google TV (Android 14)

Verified on:
- **TCL Android 14 Google TV** (`TCL-NA-RT2875-P01`, remote `BT_RC923A_B1`)
- **TCL Smart TV Pro** (`TCL-NA-MT9653-S1` / `G08_4K_US`, Android 14)

| Button | Keycode | Constant / HID Usage | Target App or Intent | Delivery Path | Status / Notes |
|---|---:|---|---|---|---|
| **Settings / Dashboard (⚙)** | `83` | `KEYCODE_NOTIFICATION` | `android.settings.SETTINGS` | `MainActivity` | Mapped; stock Google TV used `TOGGLE_NOTIFICATION_HANDLER_PANEL` |
| **Netflix** | `4062` | Vendor custom key | `com.netflix.ninja` | `MainActivity` | Mapped (falls back to Play Store if not installed) |
| **Prime Video** | `4099` | Vendor custom key | `com.amazon.amazonvideo.livingroom` | `MainActivity` | Mapped (falls back to Play Store if not installed) |
| **Pluto TV** | `4163` | `0x000c0160` | `tv.pluto.android` | `MainActivity` | Mapped (falls back to Play Store if not installed) |
| **Apple TV** | `4160` | `0x000c0086` | `com.apple.atve.androidtv.appletv` | `MainActivity` | Mapped (falls back to Play Store if not installed) |
| **TV icon (Live TV / EPG)** | `4001` | `0x000c005b` | `com.tcl.waterfall.overseas.action.live` (`com.tcl.tv.plus`) | `MainActivity` | Mapped; TCL's `GlobalKeyService` also injects `KEYCODE_GUIDE` (`172`), which `GlobalKeyManager` drops when `launcherx` is disabled. Note: `TvContract.Channels.CONTENT_URI` resolves to `com.tcl.browser` and launching `com.tcl.tv` directly opens the last HDMI input; `com.tcl.waterfall.overseas.action.live` opens TCL TV+ Live Guide. |
| **YouTube** | `190` | `KEYCODE_BUTTON_3` (`0x000c0057`) | `com.google.android.youtube.tv` | **`GlobalKeyManager`** | Bound to `launcherx/.remotecontrol.GlobalKeyListener_Receiver`; mapped in `MainActivity` for TVs that forward it, and planned for the `AccessibilityService` key filter |
| **Person icon (Profiles)** | `288` | `KEYCODE_PROFILE_SWITCH` (`0x000c029a`) | `android.settings.USER_SETTINGS` (`AccountActivity`) | **`GlobalKeyManager`** | Bound to `launcherx/.remotecontrol.GlobalKeyListener_Receiver`; planned for the `AccessibilityService` key filter |
| **Featured App / Macro** | `297` / `313` | `KEYCODE_FEATURED_APP_1` / `KEYCODE_MACRO_1` | User-configurable | **`GlobalKeyManager`** | Seen in `dumpsys window policy` bound to `launcherx` |

---

## Other Brands (Sony, Hisense, Chromecast, Nvidia Shield, Philips, Onn)

No TV-specific overrides recorded yet—pull requests with captured keycodes are very welcome!

---

## How to Capture Keycodes for Your TV

1. Connect to your TV via ADB and open Afterglow TV.
2. Clear `logcat`:
   ```bash
   adb shell logcat -c
   ```
3. Press each non-working button 1–2 seconds apart and note the order you pressed them.
4. Dump the captured key events and global key bindings:
   ```bash
   adb shell "logcat -d | grep -iE 'handleKeyBeforeQueueing|publishKeyEvent|TclShortCutKeyManager'"
   adb shell "dumpsys window policy | grep -iE -A 15 'GlobalKey|mGlobalKeyManager'"
   ```
5. Check whether `publishKeyEvent` reaches `com.home.livingroom/com.home.livingroom.MainActivity`:
   - If **yes**, add the keycode to `dispatchKeyEvent` in `MainActivity.java`.
   - If **no** (intercepted by `GlobalKeyManager`), note it here under the **`GlobalKeyManager`** delivery path.
6. Verify the target app or intent resolves on your TV:
   ```bash
   adb shell pm list packages | grep -i <app-name>
   adb shell cmd package resolve-activity --brief -a <intent-action>
   ```
