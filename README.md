# Living Room Launcher

An ad-free home screen for Google TV / Android TV. Instead of rows of ads, you get an animated living room, with your
apps in a row along the bottom.

- **The fireplace TV** shows the app you've selected, or what you last played in it (cover art and title).
- **The window** follows the real time, season and local weather: day and night, sunrise and sunset colors, rain, snow,
  and the tree changing through the year. The view outside is picked from where you live: city, suburbs or farm fields,
  with hills or mountains behind if your area has them.
- **A dog** naps in its bed, on the couch or on the rug, plays ball, and goes out to the yard on nice days.
- **Holidays:** the plant turns into a Christmas tree, jack-o'-lanterns and so on. The window gets Santa, fireworks
  (US, July 4th, and everywhere at midnight on New Year's), a turkey (US and Canadian Thanksgiving) or the Easter bunny.
- **Small:** one web page and two small Java files, with no libraries and no images. The APK is around 50 KB.

> Status: works in a desktop browser preview; not yet tested on many real TVs. Issues and fixes welcome.

## Build

Open the project in Android Studio and build it, or with Gradle installed:

```
gradle assembleRelease
```

The APK lands in `app/build/outputs/apk/release/`. Release builds are signed with your local debug key, which is fine
for installing on your own TV.

## Install on the TV

1. On the TV: **Settings → System → About**, press **Android TV OS build** 7 times to unlock developer options, then
   turn on **USB debugging** (network debugging on newer models) and note the TV's IP address.
2. From your computer:

   ```
   adb connect <TV-IP>:5555
   adb install app-release.apk
   ```

3. Let the fireplace TV show what you last played (optional; without it, it shows app logos):

   ```
   adb shell cmd notification allow_listener com.home.livingroom/com.home.livingroom.MediaListener
   ```

4. Make it the home screen. Google TV doesn't offer a picker, so turn off the stock home screen:

   ```
   adb shell pm disable-user --user 0 com.google.android.apps.tv.launcherx
   adb shell pm disable-user --user 0 com.google.android.tungsten.setupwraith
   ```

   Restart the TV. To undo, run the same commands with `pm enable` instead of `pm disable-user --user 0`.
   The stock launcher's package name can differ on some TVs (Sony, TCL, ...). Check yours with
   `adb shell pm list packages launcher`. A remote-button remapping app is another option.

## Settings

At the top of [`app/src/main/assets/index.html`](app/src/main/assets/index.html):

| Setting | What it does |
|---|---|
| `LAT`, `LON` | Your location. `null` = looked up from your internet connection. Set it if the city shown is wrong. |
| `COUNTRY` | Two-letter country code for holidays and °F/°C. `null` = from the location, or the TV's language. |
| `SCENERY` | The view out the window, e.g. `'suburbs hills'`, `'city mountains'`, `'fields'`. `null` = from the location. |
| `MAX_W` | Drawing resolution. Drop to `1280` if the animation stutters. |

## Preview on a computer

Open `app/src/main/assets/index.html` in a browser. It shows placeholder app tiles. The arrow keys and Enter work like the
remote. To try other times and weather, add overrides to the URL, for example
`index.html#hour=21&month=12&code=73&scene=fields-mountains`:

- `hour`, `month`: the time of day and the month.
- `code`: a WMO weather code. 0 is clear, 61 is rain, 73 is snow.
- `holiday`: `christmas`, `halloween`, `harvest`, `valentines`, `stpatricks`, `easter` or `plant`.
- `event`: `santa`, `fireworks`, `newyear` (the busier midnight show), `turkey` or `bunny`.
- `scene`: the view out the window, like `SCENERY`.
- `speed`: makes the dog, fire and candles move faster. `60` makes a minute pass in a second.

## Privacy

No accounts, keys or tracking. The launcher makes three kinds of requests:
- **Location:** your internet address goes to [ipwho.is](https://ipwho.is), with [ipapi.co](https://ipapi.co) as the backup, once a day.
- **Weather and scenery:** your rough coordinates go to [Open-Meteo](https://open-meteo.com). The weather is checked every 15 minutes. The scenery check (land height and town size) runs once a month.

If you set `LAT`/`LON`, the IP lookup is skipped. The list of apps and what you played stay on the TV.

## License

[MIT](LICENSE)
