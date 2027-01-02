# Better Buds

An Android app for Galaxy Buds3 Pro that fixes two things about Samsung's app: the widget says "Disconnected" on one line, and you can always see the last known battery of the left earbud, right earbud and case. It can also show where your earbuds were last connected.

<p>
  <img src="docs/app-disconnected.png" width="230" alt="Disconnected, showing the last known battery levels">
  <img src="docs/app-location.png" width="230" alt="Last known location, with the distance and direction from the phone">
  <img src="docs/app-connected.png" width="230" alt="Connected, showing battery and noise control">
  <img src="docs/app-sound.png" width="230" alt="Equalizer with sound profiles">
</p>

The screenshots use sample battery levels and a sample location.

## Install

1. On your phone, [download Better Buds 0.3.0](https://github.com/Lukew-cmd/better-buds/raw/main/download/BetterBuds-0.3.0.apk).
2. Open the file and allow the install.
3. Allow **Nearby devices** and **Notifications** when asked.
4. If you want the last known location, tap **Turn on** under **Last known location** and allow **Location**. Then tap **Change permission** and choose **Allow all the time**, so it also saves while the app is closed.

## Before you start: turn off the Samsung app's permissions

The earbuds may accept only one controlling app at a time. If Samsung's Galaxy Buds app is running, it can take the connection and Better Buds can't reach the earbuds. Turning off its permissions helps stop it from doing that.

1. Open **Settings**, then **Apps**.
2. Open Samsung's earbuds app. Depending on your phone it is called **Galaxy Buds** or **Galaxy Buds3 Pro Manager**.
3. Tap **Permissions**.
4. Open each permission under **Allowed** and choose **Don't allow**. **Nearby devices** is the one that matters most, because it covers Bluetooth.
5. Go back and tap **Force stop**.
6. Open Better Buds and tap **Connect**.

Only do this for Samsung's app. Better Buds itself needs **Nearby devices** to work, and **Notifications** to show battery alerts. **Location** is optional.

Samsung's app won't work while its permissions are off. Don't uninstall it: Better Buds can't update the earbuds' firmware. To install an update, turn **Nearby devices** back on for Samsung's app, run the update, then turn it off again.

Menu names can differ slightly between One UI versions.

## What it does

- Last known battery for each earbud and the case, with the time it was last seen
- Last known location, with the time, distance and direction from where you are now
- A resizable widget with battery and noise control
- Noise control from the app, widget, notification and Quick Settings
- 9-band equalizer with saved profiles, sent again each time the earbuds connect
- Pinch controls, find my earbuds and an ear tip fit check
- Low battery alerts and an estimate of listening time left

Battery history starts after the first connection.

## Your location and privacy

The last known location is off until you turn it on.

- **What it saves:** one place, with its time and accuracy. It is where your phone was while the earbuds were last connected, so it can be off by the distance Bluetooth reaches. Each new place replaces the old one. The earbuds have no GPS, so it can't follow them if someone moves them.
- **When it saves:** when the earbuds connect, about every 5 minutes while they stay connected, and when they disconnect.
- **Where it stays:** in Better Buds' private storage on your phone. The app has no internet permission, so it can't send it anywhere. The place is also left out of Android's cloud backup and of transfers to a new phone.
- **The one exception is yours:** **Open in maps** passes the place to the maps app on your phone, which may go online. Nothing is passed on unless you tap it.
- **Deleting it:** turn off **Save last known location** under **More**.

Android works out the position, using your phone's own location settings. Other settings, such as sound profiles and battery levels, can be included in Android's backup if you have it turned on.

## Requirements

Galaxy Buds3 Pro and Android 12 or newer. Other Galaxy Buds models are not supported.

## Build it

You need JDK 17 or newer, Gradle 8.14 and the Android SDK (platform 36).

```
gradle :app:assembleDebug
gradle :app:testDebugUnitTest
```

The tests also save screenshots to `app/build/shots`.

Release builds are signed with the key described in a `keystore.properties` file, which is not in this repository. An update only installs over a build signed with the same key.

## Credits

The Bluetooth message format was learned from [GalaxyBudsClient](https://github.com/timschneeb/GalaxyBudsClient). Better Buds is not made or endorsed by Samsung.
