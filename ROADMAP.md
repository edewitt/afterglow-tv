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

1. **From the home screen:** in `MainActivity.dispatchKeyEvent`, send `KEYCODE_NOTIFICATION` and `KEYCODE_SETTINGS` to a
   page callback such as `window.onQuickSettings()` instead of opening full settings. In `index.html`, slide in a
   see-through panel from the right while the room stays visible behind it.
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
   | Afterglow settings | the existing `onMenu()` in `index.html` |

4. **Layout:** the time, date and weather at the top (already worked out in `index.html`), a grid of the tiles above,
   and optionally the current "now playing" with play/pause, since `MediaListener` already sees media sessions.

## Fireplace TV

What's done: artwork, title-only cards when an app shares no artwork, and artwork downloaded when an app only gives a
web link.

Still open:

- **Re-test Disney+, Max and Hulu** on a TV. Before the changes above they showed nothing, even though they report a
  media session while playing.
- **Netflix** shares no title or artwork on purpose, so it will keep showing its logo.
- **Android TV's "watch next" list** (`content://android.media.tv/watch_next_program`) was empty on the TCL TV, so it
  isn't a fallback there.
- If now playing stays unreliable, an alternative is to swap the TV for framed art, a mirror or seasonal decor. That
  would remove the need for notification access.

## Performance

Measured on a TCL Google TV with 1.9 GB of RAM (see the README for the numbers). Done: 30 fps, 1280 px drawing, the
view outside drawn once a second, the fireplace TV drawn only when it changes, smaller app icons, and canvases freed and
the room paused while another app is on screen.

Still open:

- **Fewer gradients per frame:** `fire()`, `candle()`, `light()` and `sky()` create gradients every frame. Pre-drawing
  the steady glows (lamp, fire glow) into small canvases and drawing them with `globalAlpha` would cut garbage
  collection and graphics work.
- **Native drawing:** about 82 MB of the memory on screen is Android's web view. Redrawing the room with Android's own
  `Canvas` would remove it, but lose the single editable `index.html` and the browser preview. Only worth it for TVs with
  1 GB of RAM.
