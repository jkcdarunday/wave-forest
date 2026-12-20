# Wave Forest

Explore live radio on a globe. Pan to a city, let the crosshair settle on a station, and press Play. The built-in map and 44,188 station listings work offline. Listening requires a connection.

![Wave Forest with the interactive globe on Android Automotive OS](docs/globe.png)

| Where you open Wave Forest | Controls |
| --- | --- |
| Android phone | Drag or tap the globe, pinch or double-tap to zoom, and use Nearby to choose between stations at the same location. |
| Android Automotive OS, parked | Tilt the knob to move the globe. Release to lock onto the closest station. Turn to zoom and press to play or stop. Back releases knob control. |
| Android Auto projected from a phone | Use the car's media browser. Open Globe to hop north, east, south or west, then select Tune here. Countries, Saved and Recent provide shortcuts. |

One APK includes the phone app, parked Automotive OS activity, Android Auto media browser and [experimental projected globe](#experimental-projected-globe). The host determines which interfaces appear.

## Install and show Wave Forest in Android Auto

Starting with v0.2.1, install **Wave Forest** over the original standard app to keep its favorites and settings. The separate v0.2.0 Globe app uses a different package. Its data does not transfer automatically. Keep it installed until you have saved any favorites you want in Wave Forest.

1. While parked, download the signed APK from [Releases](https://github.com/jkcdarunday/wave-forest/releases/latest) on your **phone**. Install it and open Wave Forest once. If asked, allow installation from the browser or file manager for this install, then turn that permission off again. A previous debug build uses a different signing key. Uninstalling it clears its favorites and settings.
2. Play a station on the phone to check audio. In Android Settings, search for **Android Auto** and open its settings.
3. For a sideloaded build, scroll to **About** and tap **Version** to expand it. Tap **Version and permission info** ten times and accept the developer prompt. From the three-dot menu, open **Developer settings** and enable **Unknown sources**. This Android Auto setting allows other sideloaded media apps too. Only use it with apps you trust.
4. Return to Android Auto settings, open **Customize launcher**, and check **Wave Forest** if listed. Reconnect the phone to your car over USB or wireless Android Auto. Open the car's app launcher and select **Wave Forest**.
5. If missing, check that the phone has not put Wave Forest to sleep, reopen it on the phone and reconnect. See Google's [Android Auto testing guide](https://developer.android.com/training/cars/testing#allow-unknown) and [launcher troubleshooting](https://support.google.com/androidauto/answer/10007685).

The APK supports Android 8.0 and later. Android Auto has separate phone and vehicle compatibility requirements.

### If the interactive globe is missing in your car

The same APK includes both interfaces. Android Auto’s **Unknown sources** setting covers the media browser, but it does not enable Car App Library templates such as the globe. Google lists [Internal App Sharing and internal testing through Play](https://developer.android.com/training/cars/testing#unknown-sources) as supported ways for developers to test in real vehicles.

**Unofficial installation method, unverified for Wave Forest.** [Melisma’s Android Auto guide](https://github.com/MelismaApp/melisma/blob/main/docs/ANDROID-AUTO.md#getting-that-record) describes using KingInstaller to change the installation source Android records. This does not mean Google Play distributed or reviewed the APK. The installer link in that guide returned 404 when checked. Avoid unverified downloads. Skip this method if you cannot verify the installer.

1. While parked, download the signed **Wave-Forest-v…apk** from [Wave Forest releases](https://github.com/jkcdarunday/wave-forest/releases/latest). Use the unified app (`fm.waveforest`), not the old Globe package.
2. If you already have a trusted copy of KingInstaller, select the Wave Forest APK, choose **Google Play** as the source and confirm the update in Android’s installer. If it refuses, stop before uninstalling. Uninstalling erases local favorites and settings.
3. Open Wave Forest on the phone, check **Android Auto → Customize launcher**, then reconnect and open Wave Forest on the car display. Look for the interactive map and zoom buttons. The **Globe** folder in the media browser is a separate list interface.
4. If the globe disappears after an update, check the installation source again. An ordinary APK update can change it. Melisma reports repeating the same installer method for updates.

With USB debugging enabled, you can inspect the recorded installer and initiating package from a computer. These fields alone do not guarantee that the car will display the globe.

```sh
adb shell dumpsys package fm.waveforest | grep -iE 'installer|initiat'
```

See [projected globe requirements and emulator testing](#experimental-projected-globe) for host compatibility and controls.

## Browsing and playback

On the phone, double-tap the globe to zoom in 2×. For one-handed zoom, hold the second tap and slide down to zoom in or up to zoom out. The crosshair stays on the same station.

* **Nearby** lists stations around the crosshair. On the phone, tuning follows the globe once playback is active. In the parked car activity, press to confirm a new selection.
* **More → Landscape controls** follows the driver's seat on supported vehicles. Automatic falls back to the left in cars and the right on phones. Choose Left or Right to override it. Portrait controls stay below the globe.
* **More → Map style** switches between Terrain, offline satellite imagery and online Esri imagery. The map retains its position when switching themes.
* **Now playing** shows the broadcaster’s song title and artist when the stream includes ICY or timed ID3 tags. Stations without track information keep their station details. Wave Forest does not send audio to a music recognition service.
* Background audio uses Android's media controls. Playback retries after connection loss. Stream availability depends on the broadcaster and region.

## Build and release

Use JDK 21, Android SDK platform 36 and Build Tools 36.0.0. Set ANDROID_HOME or set sdk.dir in local.properties. The Gradle wrapper and bundled map and station assets are included.

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

For a running Automotive emulator, use `tools/car-globe.sh SERIAL` with the serial from `adb devices`. The tests cover globe navigation, terrain, tile placement, driver-side layouts, media browsing and station lookup.

[GitHub Actions](.github/workflows/android.yml) tests pushes to main and pull requests and uploads debug and unsigned APKs as short-lived artifacts. For a release, increment versionCode and versionName in app/build.gradle, commit the change and push a matching version tag such as `v0.2.1`. The release job signs the release APK, checks the signing certificate and both Android Auto services, and publishes the APK with a SHA-256 checksum. Only the tag signing step uses the repository secrets ANDROID_KEYSTORE_BASE64 and ANDROID_KEYSTORE_PASSWORD. Keep the original key backed up separately.

## Data, privacy and licensing

Wave Forest's original code is licensed under [Apache 2.0](LICENSE). The following data and services retain their own terms. No broadcast audio is bundled.

* The directory includes [Radio Browser](https://docs.radio-browser.info/) metadata, one [Radio Paradise](https://radioparadise.com/) stream and a filtered [OpenRadio station snapshot](https://github.com/PierrunoYT/openradio.world#refreshing-the-snapshot) with its [MIT notice](app/src/main/assets/garden-LICENSE.txt). Listings can overlap. Refresh with `python3 tools/catalog.py` and `python3 tools/garden_catalog.py`. Optional live [Radio Garden](https://radio.garden/) lookups use unofficial endpoints and cache results locally.
* [Natural Earth](https://www.naturalearthdata.com/) supplies public-domain terrain and boundaries. Rebuild with `python3 tools/land.py` and ImageMagick. Offline imagery comes from [NASA Earth Observatory, Blue Marble, August 2004](https://science.nasa.gov/earth/earth-observatory/blue-marble-next-generation/base-topography-bathymetry/).
* Online World Imagery sends viewed map areas to Esri. Use it only with [applicable Esri rights](https://www.esri.com/content/dam/arcgisonline/docs/tou_summary.pdf). Tiles stay in memory. NASA imagery fills gaps.
* Favorites, recent stations and settings stay on the device. Streaming contacts station providers. Wave Forest does not request GPS. Android Automotive uses the vehicle information permission for driver-seat position.

## Experimental projected globe

Wave Forest uses the [Car App Library map surface](https://developer.android.com/training/cars/apps/library/draw-maps) to display broadcast locations on compatible Android Auto hosts supporting Car API 7 or later.

The phone and projected globe share favorites, listening history and playback in `fm.waveforest`.

* Drag or tap the map on supported touchscreens. The crosshair locks onto a nearby station when movement stops. Use **+** and **−** to zoom. On a rotary display, select the four-arrow button between **−** and **+** to enter **Pan**. Nudge the knob in any of the four directions and let the station lock. On the tested rotary host, **Play** takes the focused position when Pan opens. Press to play or pause. Turn one step left for **−** or right for **+**, then press to zoom. Turn back one step to return to playback controls. Select **Pan** again to return to the station pane. Outside Pan, the bottom four-arrow button opens a second set of direction controls.
* Use **Nearby** to select among co-located stations. Press **Play** to confirm. Audio continues in the background through Android’s media session. The station panel reports buffering and lost connections.
* Use the star to save a station. **Browse** includes saved and recent stations, live directory lookup and a shortcut to open the approximate broadcast area in Maps. Locations can represent entire regions.
* **Browse → Map & display** offers terrain, offline NASA imagery and online satellite imagery. Choose **Fill screen** or **Whole globe** to reset the framing. **Appearance** follows the car by default and also offers light and dark overrides.

Android Auto controls focus and panel placement. On the rotary test host, turning the knob moves focus and pressing it activates the focused action. Select the zoom controls to change scale. Direct turn-to-zoom and press-anywhere playback are available in the parked Automotive OS activity only.

![Wave Forest in Android Auto Pan mode](docs/auto-pan.png)

**Testing while parked**

1. Use a phone with full Android Auto. Install Google's Android Auto Desktop Head Unit from Android Studio's SDK Tools. Enable USB debugging and authorize the workstation.
2. Enable [Android Auto developer mode](https://developer.android.com/training/cars/testing#allow-unknown) and select **Start head unit server** on the phone. Follow [Google's DHU instructions](https://developer.android.com/training/cars/testing/dhu) for first-time pairing.
3. Run `tools/projected-globe.sh SERIAL rotary` using the serial from `adb devices`. Use `touch` for touch input. This installs the debug app and opens the DHU. Choose Wave Forest from its launcher.
4. Check the visible map area, movement, zoom, selection, audio controls and screen reconnection. Stop the head unit server after testing.

Android Auto's Unknown sources exception for media apps does **not** cover Car App Library templates. A sideloaded APK may be absent from the launcher in a real vehicle. This experiment has not been approved for distribution as a point-of-interest app. No navigation or real-vehicle compatibility is claimed.

### Reopen the local projection test

If the WaveForestAuto AVD already has full Android Auto and the Wave Forest APK installed, run `./tools/auto-emulator.sh` in a terminal. It starts or reuses that AVD, waits for the phone's head-unit server, then launches the Desktop Head Unit with touch and rotary input. If prompted, select **⋮ → Start head unit server** in the emulator's Android Auto settings. Choose **Wave Forest** in the projected launcher. Use `1` and `2` for knob rotation, arrows for direction, Enter to press and Backspace to go back. The host determines how these commands affect focus. Type `quit` in the terminal to disconnect.

This helper assumes Google's Android SDK tools, a working Desktop Head Unit runtime, and a previously configured Android 15 Google Play AVD. A stock image may contain only the Android Auto placeholder. The APK and source archive do not include Google's software.

For a background test on Linux with the head unit server already configured, run `WF_HEADLESS=1 ./tools/auto-emulator.sh rotary`. This puts the head unit on a virtual display and starts new phone emulators without a window. It leaves any existing phone window in place. Use console commands such as `dpad right`, `dpad click` and `screenshot /tmp/wave-forest.png` to interact without taking desktop focus.
