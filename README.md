# Wave Forest

Explore live radio on a globe. Pan to a city, let the crosshair settle on a station, and press Play. The built-in map and 44,188 station listings work offline. Listening requires a connection.

![Wave Forest with the interactive globe on Android Automotive OS](docs/globe.png)

| Where you open Wave Forest | Controls |
| --- | --- |
| Android phone | Drag or tap the globe, pinch to zoom, and use Nearby to choose between stations at the same location. |
| Android Automotive OS, parked | Tilt the knob to move the globe. Release to lock onto the closest station. Turn to zoom and press to play or stop. Back releases knob control. |
| Android Auto projected from a phone | Use the car's media browser. Open Globe to hop north, east, south or west, then select Tune here. Countries, Saved and Recent provide shortcuts. |

The interactive globe appears on phones and in the parked Automotive OS activity. Projected Android Auto provides its own media interface.

## Install and show Wave Forest in Android Auto

1. While parked, download the signed APK from [Releases](https://github.com/jkcdarunday/wave-forest/releases/latest) on your **phone**. Install it and open Wave Forest once. If asked, allow installation from the browser or file manager for this install, then turn that permission off again. A previous debug build uses a different signing key. Uninstalling it clears its favorites and settings.
2. Play a station on the phone to check audio. In Android Settings, search for **Android Auto** and open its settings.
3. For a sideloaded build, scroll to **About** and tap **Version** to expand it. Tap **Version and permission info** ten times and accept the developer prompt. From the three-dot menu, open **Developer settings** and enable **Unknown sources**. This Android Auto setting allows other sideloaded media apps too. Only use it with apps you trust.
4. Return to Android Auto settings, open **Customize launcher**, and check **Wave Forest** if listed. Reconnect the phone to your car over USB or wireless Android Auto. Open the car's app launcher and select **Wave Forest**.
5. If missing, check that the phone has not put Wave Forest to sleep, reopen it on the phone and reconnect. See Google's [Android Auto testing guide](https://developer.android.com/training/cars/testing#allow-unknown) and [launcher troubleshooting](https://support.google.com/androidauto/answer/10007685).

The APK supports Android 8.0 and later. Android Auto has separate phone and vehicle compatibility requirements.

## Browsing and playback

* **Nearby** lists stations around the crosshair. On the phone, tuning follows the globe once playback is active. In the parked car activity, press to confirm a new selection.
* **More → Landscape controls** follows the driver's seat on supported vehicles. Automatic falls back to the left in cars and the right on phones. Choose Left or Right to override it. Portrait controls stay below the globe.
* **More → Map style** switches between Terrain, offline satellite imagery and online Esri imagery. The map retains its position when switching themes.
* Background audio uses Android's media controls. Playback retries after connection loss. Stream availability depends on the broadcaster and region.

## Build and release

Use JDK 21, Android SDK platform 36 and Build Tools 36.0.0. Set ANDROID_HOME or set sdk.dir in local.properties. The Gradle wrapper and bundled map and station assets are included.

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

For a running Automotive emulator, use `tools/car-globe.sh SERIAL` with the serial from `adb devices`. The tests cover globe navigation, terrain, tile placement, driver-side layouts, media browsing and station lookup.

[GitHub Actions](.github/workflows/android.yml) tests pushes to main and pull requests and uploads debug and unsigned APKs as short-lived artifacts. For a release, increment versionCode and versionName in app/build.gradle, commit the change and push a matching version tag such as `v0.1.1`. The release job signs the APK, verifies the signing certificate and publishes the APK and SHA-256 checksum. Only the tag signing step uses the repository secrets ANDROID_KEYSTORE_BASE64 and ANDROID_KEYSTORE_PASSWORD. Keep the original key backed up separately.

## Data, privacy and licensing

Wave Forest's original code is licensed under [Apache 2.0](LICENSE). The following data and services retain their own terms. No broadcast audio is bundled.

* The directory includes [Radio Browser](https://docs.radio-browser.info/) metadata, one [Radio Paradise](https://radioparadise.com/) stream and a filtered [OpenRadio station snapshot](https://github.com/PierrunoYT/openradio.world#refreshing-the-snapshot) with its [MIT notice](app/src/main/assets/garden-LICENSE.txt). Listings can overlap. Refresh with `python3 tools/catalog.py` and `python3 tools/garden_catalog.py`. Optional live [Radio Garden](https://radio.garden/) lookups use unofficial endpoints and cache results locally.
* [Natural Earth](https://www.naturalearthdata.com/) supplies public-domain terrain and boundaries. Rebuild with `python3 tools/land.py` and ImageMagick. Offline imagery comes from [NASA Earth Observatory, Blue Marble, August 2004](https://science.nasa.gov/earth/earth-observatory/blue-marble-next-generation/base-topography-bathymetry/).
* Online World Imagery sends viewed map areas to Esri. Use it only with [applicable Esri rights](https://www.esri.com/content/dam/arcgisonline/docs/tou_summary.pdf). Tiles stay in memory. NASA imagery fills gaps.
* Favorites, recent stations and settings stay on the device. Streaming contacts station providers. Wave Forest does not request GPS. Android Automotive uses the vehicle information permission for driver-seat position.
