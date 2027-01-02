# Afterglow TV

**An ad-free, animated home screen for Google TV and Android TV.**

![Afterglow TV in motion on Christmas night: snow falling outside the window, Santa flying past, the Christmas tree lights twinkling, the Christmas painting over the crackling fire and the dog asleep on the couch](docs/screenshots/afterglow-small.webp)

Afterglow TV replaces the stock Google TV home screen, with its rows of ads and "sponsored" picks, with a cozy living room
at night. A fire crackles, a dog naps by the hearth, and the window shows your real sky: the actual time of day, your local
weather and the season, with a view that matches where you live. Your apps sit in a simple row along the bottom.

No ads, no tracking, no accounts, and no WebView. The whole app is pure Java (~70 KB).

<a href="https://www.buymeacoffee.com/edewitt" target="_blank"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy me a coffee" height="50"></a>

> **Status:** early. Tested on a real TCL Android 14 Google TV, though it hasn't been tested on many TV models yet. Bug
> reports, screenshots from your TV, and fixes are very welcome.

---

## Screenshots

| | |
|---|---|
| ![Summer afternoon: city and mountains out the window, summer painting over the fireplace, the dog napping on the rug](docs/screenshots/summer-day.png) | ![Autumn dusk: farm fields and hills, jack-o'-lanterns, Halloween painting over the fire](docs/screenshots/autumn-dusk.png) |
| **Summer afternoon.** City and mountains out the window, summer painting, and the dog napping by the fire. | **Autumn at dusk.** Farm fields and hills, falling leaves, jack-o'-lanterns, and the Halloween painting. |
| ![New Year's: fireworks over the city at midnight](docs/screenshots/new-years.png) | ![Easter morning: suburbs in spring, spring blossoms, tulips and painted eggs, and the bunny in the yard](docs/screenshots/easter.png) |
| **New Year's at midnight.** Fireworks over the city, and the New Year painting over the fire. | **Easter morning.** Spring blossoms, suburbs, tulips and eggs, Easter painting, and the bunny out in the yard. |

<sub>Captured directly from a real Google TV (TCL Android 14) using the live ADB preview overrides; the town, time, and
weather were set by hand for each shot.</sub>

---

## Contents

- [Screenshots](#screenshots)
- [Features](#features)
  - [Your apps](#your-apps)
  - [The painting over the fireplace](#the-painting-over-the-fireplace)
  - [The window: real time, weather and seasons](#the-window-real-time-weather-and-seasons)
  - [The view outside: picked from where you live](#the-view-outside-picked-from-where-you-live)
  - [The dog](#the-dog)
  - [The fire and candles](#the-fire-and-candles)
  - [Holidays](#holidays)
- [Requirements](#requirements)
- [Build](#build)
- [Install on your TV](#install-on-your-tv)
- [Make it your home screen](#make-it-your-home-screen)
- [Remote buttons & testing on your TV](#remote-buttons--testing-on-your-tv)
- [Settings](#settings)
- [Preview scenes live via ADB](#preview-scenes-live-via-adb)
- [Privacy](#privacy)
- [How it works](#how-it-works)
- [Troubleshooting](#troubleshooting)
- [Uninstall / go back to the stock home screen](#uninstall--go-back-to-the-stock-home-screen)
- [Contributing](#contributing)
- [Support](#support)
- [License](#license)

---

## Features

### Your apps

- Every TV app installed on your TV appears in a row along the bottom, sorted A to Z until you rearrange them. These are
  the same apps as in Google TV's "Your apps" list.
- Each tile uses the app's wide TV banner if it has one, or its icon and name if not.
- Use **left/right** on the remote to move between apps and **OK** to open one. The last tile opens the TV's **Settings**;
  hold **OK** on it instead to open Afterglow's own settings (see [Settings](#settings)).
- **Rearrange your apps:** hold **OK** on an app until it lifts and wiggles. Then press **left/right** to move it, and
  **OK** to drop it there, or **Back** to cancel. The order is saved on the TV. Newly installed apps are added at the end,
  and the Settings tile always stays last.
- Apps you install, update or remove show up the next time you return to the home screen.
- On the home screen, **Back** only cancels moving an app, so you can't back out of the home screen by accident.

### Remote buttons

| Button | On the Afterglow home screen |
|---|---|
| ◀ ▶ | Move between apps (or move an app you've picked up) |
| OK | Open the app. Hold it to pick the app up and move it; hold it on ⚙ for Afterglow's settings |
| Back | Cancel moving an app, or close Afterglow's settings. Otherwise nothing: there's nothing behind the home screen |
| ⚙ Settings | The TV's settings |
| ☰ Menu | Open or close Afterglow's settings |
| Search 🔍 | The TV's search / Assistant |
| Guide, TV, DVR | The live TV app, if your TV has one |
| ⏯ ⏭ ⏮ ⏩ ⏪ ⏹ | Control whatever was last playing, for example music still going behind the home screen |
| Home, Power, Volume, Mute, Input, Assistant, YouTube, Netflix | Handled by the TV itself, as before |

Not every remote has every button. To test a button your remote doesn't have, send it from your computer with ADB, for
example `adb shell input keyevent KEYCODE_SETTINGS`. The names are `KEYCODE_MENU`, `KEYCODE_SEARCH`, `KEYCODE_GUIDE`,
`KEYCODE_TV` and `KEYCODE_MEDIA_PLAY_PAUSE`.

### The painting over the fireplace

- A framed landscape hangs above the mantel and changes with the seasons, like the view out the window: a snowy night with
  pines and a cabin in winter, a tree in leaf with blossoms in spring, golden fields in summer and orange trees in autumn.
- It follows your hemisphere, so it's summer in the painting in January in Australia.
- On a holiday it shows a special painting for that whole day only, then goes back to the season the next day. It uses
  the same country rules as the rest of the holidays:

  | Day | Painting | Where |
  |---|---|---|
  | Jan 1 | Fireworks over a city at night with "Happy New Year" | Everywhere except Iran, Afghanistan and Ethiopia |
  | Feb 14 | Pink sky with floating hearts | Everywhere |
  | Mar 17 | Rainbow over green hills with a pot of gold | Everywhere |
  | Easter Sunday | Spring hills with painted eggs | Everywhere |
  | Jul 4 | A picnic by the lake at sunset, with bunting and a couple of fireworks | US only |
  | Oct 31 | Big moon, bare tree, bats and a jack-o'-lantern | Everywhere |
  | Thanksgiving | Autumn field with corn shocks, pumpkins and geese flying south | US (4th Thursday of Nov), Canada (2nd Monday of Oct) |
  | Dec 25 | A decorated tree with a star and presents in the snow, and a snowman | Everywhere |

### The window: real time, weather and seasons

- **Day and night** follow your **real sunrise and sunset times**. The sky goes from dark blue at night, through sunrise and
  sunset colors, to daylight blue. The sun and moon move across the sky, stars come out after dark, and the lights in the
  houses and buildings switch on and off at night.
- **Near the poles** it follows the midnight sun and polar night: the window stays light all day in midsummer and dark all
  day in midwinter, and the corner shows "☀ Midnight sun" or "☾ Polar night" in place of sunrise and sunset times.
- **Weather** follows your **real local weather**, checked every 15 minutes: clear, clouds, rain, light or heavy snow, and
  snow on the ground. If it's snowing outside, it's snowing in the window.
- **Seasons** change the tree and the ground:
  - spring: light green leaves and pink blossoms;
  - summer: full green leaves;
  - autumn: orange and red leaves, with some falling;
  - winter: bare branches, with snow on them when there's snow on the ground.

  The seasons are flipped for the southern hemisphere.
- **Inside the room**, daylight makes the room brighter and the lamp and fire glow less, and the room gets cozier at
  night.
- A **clock** on the wall shows the real time. The top-right corner shows the time and date, your town, the temperature
  (°F or °C, based on your country), the weather, and today's sunrise and sunset.

### The view outside: picked from where you live

The view out the window isn't always a city. It's worked out from your location:

| What's nearby | What you see |
|---|---|
| A big city (300,000+ people) | City skyline with lit windows |
| A town or suburb (15,000–300,000) | A row of houses with pine trees between them |
| Small town or countryside | Farm fields in rows, a red barn and silo, trees, and hay bales in summer and fall |

Behind that, depending on how much the land rises and falls within about 50 km of you:

| Land | Background |
|---|---|
| Big changes in height (900 m+) | Two mountain ranges with snowy peaks |
| Rolling (250 m+) | Rolling hills |
| Flat | Open sky |

Some examples: Denver gets a city with mountains, Aspen gets fields with mountains, San Francisco gets a city with hills,
and Chicago gets a city on flat land.

A **white picket fence** runs along the back of the yard, and it gets snow on top in winter. If the automatic choice doesn't
match where you live, you can set the view yourself. See [Settings](#settings).

### The dog

A golden dog lives in the room and has a routine:

- **Naps** in its bed by the fire, on the couch, or on the rug, with slow breathing and little floating "z"s. Every 20–40
  minutes it gets up, walks to a new spot, and hops on or off the couch when needed.
- **Plays ball** during the day for a few minutes: it chases a red ball, kicks it, wags its tail, and does the occasional
  play bow.
- **Goes outside** on nice days. It walks out of the room and shows up in the yard through the window, where it plays with
  its ball for a few minutes, then comes back in to nap. It comes back inside early if it starts to rain or gets dark,
  but snow is fine.
- **Never plays at night:** after dark it only moves between sleeping spots.

### The fire and candles

- The fire crackles, with rising sparks and a flickering glow that lights the room. Two candles on the mantel flicker.
- During the day the **fire sometimes burns down and goes out**, leaving glowing embers and a curl of smoke up the
  chimney. **The candles go out** now and then with a wisp of smoke.
- After dark the candles and fire **relight** on their own, one at a time, with a little flare.

### Holidays

**The plant in the corner** changes with the calendar:

| When | Decoration |
|---|---|
| Dec 1 – Jan 1 | Christmas tree with twinkling lights, a glowing star and presents |
| Feb 7 – 14 | Red roses and a bobbing heart balloon |
| Mar 10 – 17 | Shamrock plant and gold coins |
| The week before Easter | Tulips and painted eggs |
| October | Jack-o'-lanterns with flickering candles |
| Nov 1 – Thanksgiving (US) | Fall flowers and small pumpkins |
| Every other day | A green potted plant |

**Scenes in the window:**

| When | What happens | Where |
|---|---|---|
| New Year's, 12:00–12:05 AM | A big fireworks show at local midnight | Everywhere except countries whose new year is on another date (Iran, Afghanistan, Ethiopia) |
| July 4th, after dark | Fireworks | US |
| Christmas Eve evening and Christmas Day | Santa's sleigh and reindeer fly past every few minutes. Santa waves, and the lead reindeer's nose glows at night. | Everywhere |
| Thanksgiving, daytime | A turkey wanders the yard pecking at the ground | US (4th Thursday of Nov), Canada (2nd Monday of Oct) |
| Easter Sunday, daytime | A bunny hops around the yard | Everywhere |

**The chase:** on Easter and Thanksgiving the dog goes out more often. While it's in the yard:
1. It spots the bunny or turkey and gives chase.
2. They race back and forth across the window three times, and the dog never catches it.
3. The bunny or turkey ducks behind the bush at the foot of the tree.
4. The dog stops, looks both ways, gives up and comes back inside.
5. A moment later the animal peeks out, looks around, and wanders off.

Easter and Thanksgiving dates are worked out for every year. Holidays that depend on the country follow the country from
your location. See [Settings](#settings) to set it yourself.

---

## Requirements

- A **Google TV or Android TV** device running **Android 8.0 or newer**. That includes every Google TV, Chromecast with
  Google TV, and Android TV boxes and TVs from Sony, TCL, Hisense, Philips, Nvidia Shield and others.
- A computer with **[ADB](https://developer.android.com/tools/adb)** (Android Platform Tools) to install it.
- To build it yourself: **[Android Studio](https://developer.android.com/studio)**, or the Android SDK and Java 17+.
- **Internet** is optional. Without it, the window shows typical weather for the season and estimates sunrise and sunset.

## Build

**Android Studio:** open the project folder, wait for it to sync, then choose **Build → Build App Bundle(s) / APK(s) →
Build APK(s)**. To get the smaller release build, pick the `release` variant in **Build Variants**.

**Command line**, with the Android SDK installed. The Gradle wrapper downloads the right Gradle version (8.7) for you:

```
./gradlew assembleRelease        # macOS / Linux
.\gradlew.bat assembleRelease    # Windows (PowerShell or Command Prompt)
```

The build needs to know where the Android SDK is. Android Studio sets this up for you. From the command line, set
`ANDROID_HOME` to your SDK folder, or create a `local.properties` file in the project folder containing
`sdk.dir=<path to your SDK>` (on Windows, write the path with forward slashes, e.g. `sdk.dir=C:/Android/Sdk`).

The APK ends up in `app/build/outputs/apk/release/`. Release builds are shrunk with R8 and signed with your local debug key.
That's fine for installing on your own TV, but not for publishing to the Play Store. To run the dependency-free self-test
suite (holidays, solar math, and scenery parsing), run `./gradlew selfTest` (or `.\gradlew.bat selfTest` on Windows).

## Install on your TV

1. **Turn on developer options on the TV:** go to **Settings → System → About** and press **Android TV OS build** 7 times.
2. **Turn on debugging:** go to **Settings → System → Developer options** and turn on **USB debugging**. On newer models
   it's called **Wireless/Network debugging**. Note the TV's IP address, which you'll find in **Settings → Network**.
3. **Connect and install** from your computer:

   ```
   adb connect <TV-IP>:5555
   adb install app-release.apk
   ```

   The TV asks you to allow the connection the first time. Choose **Allow**.

## Make it your home screen

Google TV doesn't let you choose a different home screen, so you have two options.

**Option A: turn off the stock home screen.** This is the most complete option: the Home button and starting the TV both
open Afterglow TV.

```
adb shell pm disable-user --user 0 com.google.android.apps.tv.launcherx
adb shell pm disable-user --user 0 com.google.android.tungsten.setupwraith
```

Then restart the TV.
- The second command matters: without it, some devices (Chromecast especially) start up on a setup screen instead.
- The stock home screen's package name can differ on some TVs, especially Sony, TCL and Philips. Find yours with:

  ```
  adb shell pm list packages launcher
  ```

- Turning off the stock home screen also removes Google's recommendations and some of its shortcuts. Everything else,
  including your apps, the Play Store and Settings, keeps working.

**Option B: remap the Home button.** Use a button-remapping app, such as Button Mapper, to make the Home button open
Afterglow TV. This leaves the stock home screen installed, but the TV may still start up on it.

## Remote buttons & testing on your TV

Remote button mappings vary significantly across TV brands and models (TCL, Sony, Hisense, Chromecast, Nvidia Shield,
etc.). When the stock Google TV home screen (`com.google.android.apps.tv.launcherx`) is disabled, some buttons that it
normally handles—such as the **Settings / Dashboard**, **Guide**, **Info**, or dedicated **Netflix / Prime Video**
shortcut buttons—may stop working until they are mapped for your specific TV.

**You will need to build, install, and test Afterglow TV on your actual TV** to verify that every button on your remote
works the way you want:

1. Connect to your TV with ADB and open Afterglow TV.
2. Press each remote button that isn't working (about a second apart).
3. Inspect the exact keycodes the TV received and delivered to Afterglow TV:

   ```
   adb shell logcat -d | grep -E "handleKeyBeforeQueueing|publishKeyEvent"
   ```

   For example, on TCL Google TVs:
   - The **Settings / Dashboard** button sends `KEYCODE_NOTIFICATION` (`83`) instead of `KEYCODE_SETTINGS` (`176`).
   - Dedicated app shortcut buttons can use vendor-specific keycodes (e.g., `4062` for Netflix and `4099` for Prime Video)
     whose system handlers try to broadcast to the disabled Google launcher.
4. Update `dispatchKeyEvent` in
   [`app/src/main/java/com/home/livingroom/MainActivity.java`](app/src/main/java/com/home/livingroom/MainActivity.java)
   with the keycodes and target apps/intents for your remote, then rebuild and reinstall in-place:

   ```
   adb install -r app/build/outputs/apk/release/app-release.apk
   ```

   *(Keep the same local `debug.keystore` on your build machine so future rebuilds install in-place with `-r` without
   having to uninstall or lose your saved app order and permissions.)*

> See [`docs/REMOTE_KEYCODES.md`](docs/REMOTE_KEYCODES.md) for the TV-by-TV remote keycode reference guide, and the
> [roadmap](ROADMAP.md) for notes on Google TV's right-side quick settings sidebar and global shortcut keys.

## Settings

### On the TV

Hold **OK** on the **Settings** tile (the ⚙ at the end of the row) to open Afterglow's settings. Use **up/down** to pick a
row, **left/right** to change it, **OK** to select and **Back** to close. Changes apply straight away and are saved on the
TV.

| Row | Choices | Notes |
|---|---|---|
| Location | Automatic, or a town you search for | Press **OK**, type a town with the on-screen keyboard and press **OK** again, then pick it from the list. The town is used for the weather, sunrise and sunset, holidays and the view outside. Pick **Automatic** to go back to finding it from your internet connection. |
| View outside | Automatic, City, Suburbs, Fields | |
| In the distance | Automatic, Flat, Hills, Mountains | |
| Temperature | Automatic, °F, °C | Automatic uses °F in the US and °C elsewhere. |

On **Automatic**, each row shows what Afterglow picked, for example "Automatic (Denver)".

### In the code

These are at the top of [`app/src/main/java/com/home/livingroom/Config.java`](app/src/main/java/com/home/livingroom/Config.java). Change them, rebuild and reinstall. `LAT`/`LON` win over the Location picked on the TV.

| Setting | Default | What it does |
|---|---|---|
| `LAT`, `LON` | `null` | Your location, for example `public static final Double LAT = 41.88, LON = -87.63;`. When `null`, it's looked up from your internet connection. Set it if the town shown in the corner is wrong; that also stops the IP lookup. |
| `COUNTRY` | `null` | Two-letter country code (`"US"`, `"CA"`, `"GB"`…). It controls country-specific holidays and °F/°C. When `null`, it comes from your location, or else the TV's language setting. |
| `SCENERY` | `null` | The view out the window: `"city"`, `"suburbs"` or `"fields"`, optionally with `"mountains"` or `"hills"`, for example `"suburbs hills"`. When `null`, it's picked from your location. |
| `MAX_W` | `1280` | Drawing width in pixels. Try `1920` for a sharper picture on a fast TV, or `960` if it still stutters. |

## Preview scenes live via ADB

You can preview any time of day, date, weather, scenery, holiday, or location **live on your TV (or an Android TV emulator)** without rebuilding by sending intent extras over ADB. Each command replaces previous overrides unless `--ez merge true` is included.

```
adb shell am start -n com.home.livingroom/.MainActivity --ef hour 21 --ei month 12 --ei day 25 --ei code 73 --es scene "city-mountains" --es holiday christmas --es event santa --es painting christmas
```

| Extra | Example | What it does |
|---|---|---|
| `hour` | `--ef hour 6.5` | Time of day, in hours (`6.5` = 6:30 AM) |
| `year`, `month`, `day` | `--ei month 10 --ei day 31` | Date override (`month` 1–12; defaults to day 15 if `day` omitted) |
| `code` | `--ei code 73` | Weather, as a [WMO weather code](https://open-meteo.com/en/docs#weather_variable_documentation): `0` clear, `1` mostly clear, `2` partly cloudy, `3` cloudy, `61` rain, `73` snow, `75` heavy snow |
| `temp` | `--ei temp 26` | Temperature displayed in the top-right corner |
| `holiday` | `--es holiday halloween` | Decoration: `christmas`, `halloween`, `harvest`, `valentines`, `stpatricks`, `easter` or `plant` |
| `event` | `--es event santa` | Window scene: `santa`, `fireworks`, `newyear`, `turkey` or `bunny` |
| `scene` | `--es scene "city-mountains"` | The view out the window, like `SCENERY` |
| `painting` | `--es painting halloween` | Painting: `winter`, `spring`, `summer`, `autumn`, or a holiday: `newyear`, `valentines`, `stpatricks`, `easter`, `july4`, `halloween`, `thanksgiving`, `christmas` |
| `fire` | `--es fire out` | `out` puts the fire and candles out immediately; `on` relights them immediately |
| `speed` | `--ef speed 60` | Runs the dog, fire and candle schedule faster (`60` makes a minute pass in a second; rescales live) |
| `city`, `lat`, `lon`, `country` | `--es city Denver --ef lat 39.74 --ef lon -104.99 --es country US` | Location override (fetches real weather and scenery when `lat`/`lon` are set) |
| `merge` | `--ez merge true` | Layer new flags onto existing overrides instead of replacing them |
| `reset` | `--ez reset true` | Clears all overrides and returns to live time, location, and weather |

To capture a PNG screenshot or a looping animated WebP/GIF from your TV:

```
adb shell screencap -p /sdcard/screenshot.png
adb pull /sdcard/screenshot.png .
adb shell rm /sdcard/screenshot.png

adb shell screenrecord --size 1280x720 --bit-rate 4000000 --time-limit 6 /sdcard/afterglow.mp4
adb pull /sdcard/afterglow.mp4 .
adb shell rm /sdcard/afterglow.mp4
ffmpeg -i afterglow.mp4 -vf "fps=15,scale=960:-1:flags=lanczos" -loop 0 -c:v libwebp -quality 75 afterglow.webp
```

## Privacy

Afterglow TV has **no accounts, no API keys, no analytics and no ads**. It only makes these requests, to free public
services:

| What | Sent to | How often |
|---|---|---|
| Your rough location, from your internet address | [ipwho.is](https://ipwho.is), with [ipapi.co](https://ipapi.co) as a backup | Once an hour |
| Weather, temperature, sunrise and sunset, for your rough coordinates | [Open-Meteo](https://open-meteo.com) | Every 15 minutes |
| Land height around you and your town's size, to pick the view | [Open-Meteo](https://open-meteo.com) (elevation and geocoding) | Once a month, or when your location changes |

If you pick a town in the settings, or set `LAT`/`LON`, the IP lookup never happens. Searching for a town sends what you
type to Open-Meteo's geocoding service. Your list of apps, the order you put them in and your settings **stay on
the TV**: they're saved in the app's private storage and never sent anywhere.

## How it works

Afterglow TV is **100% pure Java with zero external libraries and no `WebView`**:

```
app/src/main/
├── AndroidManifest.xml                       home-screen app + permissions
└── java/com/home/livingroom/
    ├── MainActivity.java                     activity, TV remote key routing & ADB preview intents
    ├── Config.java                           virtual canvas constants, overrides, PRNG & color/shader helpers
    ├── PreviewOverrides.java                 live ADB intent override parser
    ├── PrefsStore.java                       SharedPreferences storage (prefs, app order, caches)
    ├── HolidayCalendar.java                  seasons, holidays, holiday paintings & window events
    ├── WeatherService.java                   background IP location & Open-Meteo weather/elevation/geocoding
    ├── RoomView.java                         30 fps hardware-accelerated Canvas view & static room cache
    ├── WindowRenderer.java                   sky, sun/moon, clouds, scenery, fence, tree, weather, Santa, fireworks
    ├── PaintingRenderer.java                 cached seasonal & holiday paintings over the fireplace
    ├── DogController.java                    dog state machine, ball play, Easter bunny & Thanksgiving turkey chase
    ├── DecorRenderer.java                    fireplace flames, candles, holiday decor, clock hands & room lighting
    ├── ClockOverlayView.java                 top-right clock, date, weather & sunrise/sunset HUD
    ├── AppRowView.java                       bottom app row (direct Drawable banners) & long-press reordering
    └── SettingsOverlayView.java              native D-pad Afterglow Settings modal & town search
```

- **Native rendering (`RoomView` + renderers):** Draws everything directly on Android's hardware-accelerated `Canvas` with no image files. The static room and vignette are cached once into offscreen `Bitmap`s, the view outside is redrawn once a second, the painting is redrawn only when the season or holiday changes, steady room glows are pre-rendered, and moving parts animate at a steady 30 fps. When another app takes the screen, `onPause()` stops the loop and recycles the offscreen bitmaps so foreground apps get maximum RAM and GPU headroom.
- **Native UI (`AppRowView`, `ClockOverlayView`, `SettingsOverlayView`):** Queries `CATEGORY_LEANBACK_LAUNCHER` apps on a background thread and renders their `Drawable` banners/icons directly in `ImageView`s (no PNG/Base64 encoding), persists app order and preferences in `SharedPreferences`, and runs on both 32-bit (`armeabi-v7a`) and 64-bit (`arm64-v8a`) TVs.

### Performance & footprint

Measured on a real **TCL Android 14 Google TV** (`TCL-NA-RT2875-P01`, `armeabi-v7a` 32-bit, 4-core CPU, ~1.9 GB RAM) comparing the stock Google TV home screen (`com.google.android.apps.tv.launcherx`) against Afterglow TV (`com.home.livingroom`, pure Java v2.0):

| Metric | Stock Google TV (`launcherx`) | Afterglow TV (`com.home.livingroom`) | Afterglow vs. Stock |
|---|---:|---:|---|
| **APK size** (base + splits) | 25.6 MB (`25,629,743` B) | **~70.5 KB** (`70,544` B) | **~363× smaller** (99.7% smaller) |
| **On-disk footprint** | ~257 MB (`37.5 MB` app + `219.9 MB` data, incl. `161.1 MB` cache) | **~76 KB** | **~3,400× smaller** |
| **Cold start** (`am start -W`) | 2,549 ms | **651 ms** | **~3.9× faster** |
| **Active RAM (total PSS)** | **258.2 MB** (`203.9 MB` + `54.2 MB` `:coreservices`; `396.6 MB` RSS) | **132.9 MB** (single process; `184.6 MB` RSS) | **~49% less RAM** (**~125 MB saved**) |
| **Background RAM (PSS)** *(behind Settings)* | **204.2 MB** (`166.8 MB` + `37.4 MB` `:coreservices`) | **65.7 MB** (`15.6 MB` Graphics) | **~3.1× less background RAM** (**~138 MB saved**) |
| **Graphics / GPU RAM** | **92.3 MB** | **43.9 MB** | **~52% less GPU RAM** |
| **Active CPU** (`top`, 400% max) | ~0% static idle *(spikes while scrolling)* | **38.7%** (`~76%` CPU idle while animating at 30 fps) | Continuous 30 fps animation |
| **Frame time** (50 / 90 / 95 / 99th) | `21 / 27 / 36 / 61 ms` *(scrolling)* | **`18 / 20 / 22 / 25 ms`** | **~2.4× lower** 99th percentile |
| **GPU time** (50 / 90 / 95 / 99th) | `6 / 6 / 7 / 22 ms` | **`9 / 9 / 9 / 9 ms`** | Steady 9 ms (no 22 ms spikes) |
| **Legacy janky frames (>33 ms)** | **74.57%** (`217 / 291` frames; `4.47%` missed deadlines) | **2.37%** (`4 / 169` frames) | **~31× fewer** slow frames |
| **Missed Vsync / Slow UI / High Input Latency** | `0 / 6 / 544` | **`0 / 0 / 4`** | **~136× fewer** input-latency spikes |

Because Afterglow TV uses no `WebView`, runs in a single lightweight process, and pauses/releases offscreen bitmaps in the background, it leaves **~76% of total TV CPU idle** while animating at 30 fps and uses **~3.1× less background RAM** than the stock Google TV home screen behind streaming apps.

## Troubleshooting

**The town in the corner is wrong.**
The location comes from your internet connection, which often points to the nearest big city, or to wherever your VPN is.
Hold **OK** on the Settings tile and search for your town under **Location**.

**The view out the window doesn't look like where I live.**
Small towns near big cities often get the city view, and suburbs often get the nearest city. Hold **OK** on the Settings
tile and change **View outside** and **In the distance**.

**The animation stutters.**
Set `MAX_W` to `960`.

**After turning off the stock home screen, the TV starts on a setup screen.**
Also turn off `com.google.android.tungsten.setupwraith`, as shown in
[Make it your home screen](#make-it-your-home-screen).

**"Unknown package" when turning off the stock home screen.**
Your TV uses a different name for it. Find it with `adb shell pm list packages launcher`.

**Some remote buttons (Settings, Netflix, Prime Video, etc.) don't work.**
TV manufacturers map remote buttons to different keycodes, and some rely on the disabled stock launcher. See
[Remote buttons & testing on your TV](#remote-buttons--testing-on-your-tv) to capture your remote's keycodes via ADB
and map them in `MainActivity.java`.

**An app opens when I meant to move it.**
Hold OK a little longer: a bit over half a second, until the tile lifts and wiggles.

**The weather never shows / the sky shows the wrong time.**
The TV needs internet for real weather and sunrise and sunset times; until then it uses estimates. It tries again every
minute while offline.

## Uninstall / go back to the stock home screen

Turn the stock home screen back on, then remove Afterglow TV:

```
adb shell pm enable com.google.android.apps.tv.launcherx
adb shell pm enable com.google.android.tungsten.setupwraith
adb uninstall com.home.livingroom
```

## Contributing

Issues and pull requests are welcome. The [roadmap](ROADMAP.md) lists what's planned next. Especially welcome:

- **Reports from real TVs:** your model, whether it ran smoothly, and screenshots.
- **The right home screen package names** for other brands.
- **New holidays and scenes**, such as Lunar New Year, Diwali or Hanukkah, plus seasonal touches and more views out the
  window (coast, desert…).

Drawing and scene logic live in modular classes under `app/src/main/java/com/home/livingroom/` (`RoomView`,
`WindowRenderer`, `DecorRenderer`, `PaintingRenderer`, `DogController`, `HolidayCalendar`), and you can test any
time, weather, scenery, or holiday live on your TV with the [ADB preview commands](#preview-scenes-live-via-adb).

## Support

If Afterglow TV made your TV a little cozier, you can buy me a coffee:

<a href="https://www.buymeacoffee.com/edewitt" target="_blank"><img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy me a coffee" height="50"></a>

## License

[MIT](LICENSE). Use it, change it, share it.
