# Afterglow TV roadmap

Ideas for what to build next, with the notes needed to start on them. Nothing here is promised; pull requests welcome.

## Quick settings sidebar

Google TV's stock home screen has a right-side quick settings sidebar (Wi-Fi, picture, sound, profiles and so on). It
stops opening once the stock home screen is turned off. The plan is to rebuild it inside Afterglow.

### Why it stops working

Notes from a TCL Google TV on Android 14 (remote `BT_RC923A_B1`):

1. The remote's **Settings / Dashboard** button arrives as `KEYCODE_NOTIFICATION` (`83`).
2. Android's system UI handles that key by starting the intent `android.app.action.TOGGLE_NOTIFICATION_HANDLER_PANEL`
   (category `DEFAULT`).
3. On stock Google TV that intent opens
   `com.google.android.apps.tv.launcherx/.dashboard.DashboardHandler`, which lives inside the stock home screen.
4. With the stock home screen turned off, nothing answers the intent. The system logs
   `Could not resolve activityInfo for intent android.app.action.TOGGLE_NOTIFICATION_HANDLER_PANEL` and passes the key
   on to the app in front, which is Afterglow. Afterglow currently opens the full TV settings.

Without root, `pm disable-user` can only turn off the whole stock home screen package, not just its home screen part, so
the stock sidebar can't be kept on its own. The alternatives are to leave the stock home screen on and remap the Home
button, or to use TCL's own dashboard (`com.tcl.dashboard/.MainActivity`), which looks different.

### Plan

1. **From the home screen:** in `MainActivity.dispatchKeyEvent`, toggle a native `QuickSettingsOverlayView` on
   `KEYCODE_NOTIFICATION` and `KEYCODE_SETTINGS` instead of opening full settings, sliding a translucent panel in from
   the right while `RoomView` stays visible behind it.
2. **From any app (to try):** register a small transparent activity for the intent above:

   ```xml
   <intent-filter>
       <action android:name="android.app.action.TOGGLE_NOTIFICATION_HANDLER_PANEL" />
       <category android:name="android.intent.category.DEFAULT" />
   </intent-filter>
   ```

   If Android 14 accepts a handler from a normal app, the Settings button would open Afterglow's sidebar over YouTube,
   Netflix and the rest. Not yet tested.
3. **Tiles**, each opened with a settings intent that was confirmed present on the TCL TV:

   | Tile | Intent action or component |
   |---|---|
   | All settings | `android.settings.SETTINGS` |
   | Picture | `android.settings.DISPLAY_SETTINGS` |
   | Sound | `com.android.tv.action.VIEW_SOUND_SETTINGS` |
   | Volume | `android.settings.panel.action.VOLUME` |
   | Wi-Fi / internet | `android.settings.panel.action.WIFI` or `android.settings.panel.action.INTERNET_CONNECTIVITY` |
   | Apps | `android.settings.MANAGE_APPLICATIONS_SETTINGS` |
   | Accounts and profiles | `android.settings.USER_SETTINGS` |
   | Bluetooth and accessories | `com.android.tv.settings/com.tcl.settings.accessories.AccessoriesActivity`, or `android.settings.BLUETOOTH_SETTINGS` on other TVs |
   | Developer options | `android.settings.APPLICATION_DEVELOPMENT_SETTINGS` |
   | Afterglow settings | the existing `SettingsOverlayView` |

4. **Layout:** the time, date and weather at the top (already provided by `WeatherService`), a grid of the tiles above,
   and optionally media controls (play/pause) for whatever is playing.

## Global remote shortcut buttons (TODO)

Some dedicated remote buttons—such as **YouTube** (`KEYCODE_BUTTON_3` / `190`), **Guide** (`KEYCODE_GUIDE`),
**Profile Switch** (`KEYCODE_PROFILE_SWITCH`), and **Featured App / Macro** keys—stop working once the stock Google TV
home screen (`com.google.android.apps.tv.launcherx`) is disabled, even if mapped in `MainActivity.dispatchKeyEvent`.

### Why they stop working

Notes from a TCL Smart TV Pro (`TCL-NA-MT9653-S1` / `G08_4K_US`, Android 14):

1. Android's system `GlobalKeyManager` (`dumpsys window policy`) binds these keys directly to the disabled stock
   launcher's broadcast receiver:
   - `KEYCODE_BUTTON_3` (`190`, YouTube) → `com.google.android.apps.tv.launcherx/.remotecontrol.GlobalKeyListener_Receiver`
   - `KEYCODE_GUIDE`, `KEYCODE_PROFILE_SWITCH`, `KEYCODE_FEATURED_APP_1`, `KEYCODE_MACRO_1` → same receiver
2. Because `PhoneWindowManager` consumes global keys at the OS level before dispatching them to the foreground app,
   those keys never reach `MainActivity.dispatchKeyEvent` (unlike vendor shortcut keys such as `4062` Netflix, `4099`
   Prime Video, `4160` Apple TV, `4163` Pluto TV, and `4001` TV icon, which `InputDispatcher` still delivers to
   `MainActivity`). See [`docs/REMOTE_KEYCODES.md`](docs/REMOTE_KEYCODES.md) for the full TV-by-TV keycode table.

### Plan

1. Add a lightweight `AccessibilityService` with `flagRequestFilterKeyEvents` enabled (similar to Button Mapper) so
   Android passes hardware key events to `onKeyEvent(KeyEvent)` *before* `GlobalKeyManager` swallows them.
2. Intercept `KEYCODE_BUTTON_3` (`190`) to launch YouTube (`com.google.android.youtube.tv`) and
   `KEYCODE_PROFILE_SWITCH` (`288`, Person icon) to open Accounts & Profiles (`android.settings.USER_SETTINGS`)—and
   optionally other intercepted global shortcut keys—both from Afterglow TV and from inside other apps.
3. Document the one-line ADB command to enable the service (`settings put secure enabled_accessibility_services ...`)
   so it stays completely opt-in for users who want those hardware shortcut buttons restored.

## Pets: dog, cat or none

A **Pet** row in Afterglow's settings (hold OK on the ⚙ tile, or press Menu) with three choices: **Dog** (today's
default), **Cat** or **None**. Saved on the TV like the other settings.

### The cat

A cat in place of the dog, with its own routine instead of a reskinned dog:

- **Naps** in cat places: curled on the couch arm, in a sunbeam on the rug (daytime only), in the dog bed (rename it a
  pet bed), or loafed on top of the couch back.
- **The cup of water (the big one):** a small side table by the couch with a glass of water on it.
  1. The cat hops up onto the table and sits next to the glass, tail swishing.
  2. It looks at the glass, looks out at the viewer, then slowly pushes it off the edge with one paw.
  3. The glass tips and falls, water splashes into a puddle on the floor (the glass doesn't break, so no mess to
     explain).
  4. The cat hops down and laps at the puddle, then wanders off to nap.
  5. The puddle shrinks and dries over a few minutes.
- **Getting the glass back on the table** (the open question). Options, best first:
  - **While no one is looking:** reset the glass and dry the floor in `RoomView.onHide()`, while another app is on screen.
    Coming back home, it's quietly back on the table, as if someone tidied up. Costs nothing and never looks odd.
  - **After the cat leaves the room:** reset it only when the cat is out of view, so you never see it reappear.
  - **A hand reaches in** from the edge of the screen and sets a fresh glass down. Fun, but a person in the scene is a
    bigger drawing job.
  - Only do the bit once every few hours, and only while the glass is on the table, so it stays a surprise.
- **Other cat bits:** chases the red dot of a laser pointer across the floor and walls; bats at a dangling ornament on
  the Christmas tree; sits on the window sill with its tail twitching while birds, the bunny or the turkey go by
  outside (cats watch rather than go out and chase). No knocking over candles, which would look like a fire risk.
- **Holidays:** on Easter and Thanksgiving the cat watches the bunny or turkey from the sill instead of the yard chase.

### None

With no pet, the room needs a few small surprises of its own, so it doesn't feel empty. Ideas:

- **A robot vacuum** that leaves its dock now and then, bumps along the floor and the rug, turns at the couch, and goes
  back to charge.
- **A bird feeder** outside the window, with small birds landing, pecking and flying off (more in spring, fewer in
  winter).
- **A goldfish bowl** on the side table, with a fish that swims around and sometimes comes to the glass.
- **A record player** on a shelf that sometimes starts spinning, with little music notes floating up.
- **The clock:** a cuckoo bird that pops out on the hour.
- The bunny and turkey still visit the yard on their holidays, just with no chase.

### Where it touches the code

- `DogController.java` / `RoomView.java`: the dog and yard chase live in `DogController`. A pet setting picks which pet
  controller updates and draws each frame; `None` skips them and the bed.
- `SettingsOverlayView.java` and `PrefsStore.java`: add a **Pet** row (Dog / Cat / None) stored in `SharedPreferences`.
- New drawing: the cat's poses (sit, loaf, walk, hop, lap, paw swipe), the side table, the glass, the water and the
  puddle.
- `README.md`: the dog section becomes a Pets section with all three choices.

## Performance

Measured on a TCL Google TV with 1.9 GB of RAM (see the README for the full table).

Done:
- **Pure-Java native Android `Canvas` rendering (removed `WebView`):** runs in a single lightweight process with no
  Chromium overhead, achieving **651 ms** cold start (~3.9× faster than stock Google TV's 2,549 ms), **132.9 MB** active
  RAM / **65.7 MB** background RAM (~3.1× less background RAM than stock), **~76% CPU idle** while animating at 30 fps,
  and **2.37%** legacy slow frames vs. stock's 74.57%.
- **Pre-rendered steady glows & reusable shaders:** floor lamp, fireplace/hearth, candle, Christmas, Halloween, and
  sun/moon glows are pre-rendered into reusable bitmaps, immutable fire/candle flame shaders are positioned via `Canvas`
  transforms, and `Environment` + sky gradients are cached once per second instead of allocating `Calendar`/shader
  objects every frame.
- **Direct `Drawable` app banners** loaded on a background thread (no PNG/Base64 encoding), 30 fps pacing, 1280 px
  drawing, 1-Hz window scenery cache, seasonal painting cache, and offscreen bitmaps recycled in `onPause()`.
