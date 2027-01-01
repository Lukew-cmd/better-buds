# Better Buds

An Android app for Galaxy Buds3 Pro that fixes two things about Samsung's app: the widget says "Disconnected" on one line, and you can always see the last known battery of the left earbud, right earbud and case.

<p>
  <img src="docs/app-disconnected.png" width="230" alt="Disconnected, showing the last known battery levels">
  <img src="docs/app-connected.png" width="230" alt="Connected, showing battery and noise control">
  <img src="docs/app-sound.png" width="230" alt="Equalizer with sound profiles">
</p>

The screenshots use sample battery levels.

## Install

1. On your phone, [download Better Buds 0.1.0](https://github.com/Lukew-cmd/better-buds/raw/main/download/BetterBuds-0.1.0.apk). Sign in to GitHub if the page isn't found, because this repository is private.
2. Open the file and allow the install.
3. Allow **Nearby devices** and **Notifications** when asked.

## Before you start: turn off the Samsung app's permissions

The earbuds may accept only one controlling app at a time. If Samsung's Galaxy Buds app is running, it can take the connection and Better Buds can't reach the earbuds. Turning off its permissions helps stop it from doing that.

1. Open **Settings**, then **Apps**.
2. Open Samsung's earbuds app. Depending on your phone it is called **Galaxy Buds** or **Galaxy Buds3 Pro Manager**.
3. Tap **Permissions**.
4. Open each permission under **Allowed** and choose **Don't allow**. **Nearby devices** is the one that matters most, because it covers Bluetooth.
5. Go back and tap **Force stop**.
6. Open Better Buds and tap **Connect**.

Only do this for Samsung's app. Better Buds itself needs **Nearby devices** to work, and **Notifications** to show battery alerts.

Samsung's app won't work while its permissions are off. Don't uninstall it: Better Buds can't update the earbuds' firmware. To install an update, turn **Nearby devices** back on for Samsung's app, run the update, then turn it off again.

Menu names can differ slightly between One UI versions.

## What it does

- Last known battery for each earbud and the case, with the time it was last seen
- A resizable widget with battery and noise control
- Noise control from the app, widget, notification and Quick Settings
- 9-band equalizer with saved profiles, sent again each time the earbuds connect
- Pinch controls, find my earbuds and an ear tip fit check
- Low battery alerts and an estimate of listening time left

Battery history starts after the first connection. The app has no internet permission, so nothing leaves your phone.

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
