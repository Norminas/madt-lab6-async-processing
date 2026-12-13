# Weather map for Lithuania

Search by town or municipality, or tap the map to see a Meteo.lt forecast. This Android app supports English and Lithuanian and was built for MADT Lab 6 (Async Processing, Viber route).

<p align="center">
  <img src="docs/images/lithuania.png" width="230" alt="Map of Lithuania with numbered groups of forecast locations">
  <img src="docs/images/kaunas.png" width="230" alt="Kaunas selected in orange with a snow forecast and upcoming temperatures">
</p>

## Try it

1. Tap **Create account** (*Sukurti paskyrą*), enter an email and a password of at least six characters, then tap **Create account** again to sign in automatically. Returning users can tap **Sign in** (*Prisijungti*).
2. Tap a numbered circle to zoom into a group of places. Tap a green dot to open its forecast. The selected dot turns orange.
3. Type `Kaunas` in **Town or municipality** and choose the city. The map filters as you type, even without accents. Try `siauliai` to find **Šiauliai**.
4. The next forecast shows temperature and conditions. When available, it also shows the feels-like temperature, wind speed and precipitation. Swipe the cards sideways to see up to 12 forecast times in Lithuanian local time.
5. Tap **×** to close the forecast, then **Show Lithuania** (*Visa Lietuva*) to reset the map and filter. **Sign out** (*Atsijungti*) returns you to the login screen.

If the map, places or forecast fail to load, check your connection and tap **Retry**.

## Build and run

- Use a phone or emulator with internet access and **Android 7.0 (API 24)** or newer.
- Install Android SDK Platform **37** in Android Studio's SDK Manager. Both the compile and target SDK are 37.
- The project uses Android Gradle Plugin **9.5.3** and the included Gradle **9.6.0** wrapper. The Gradle daemon uses **JDK 25**. The app targets Java 11 compatibility.

### Set up Firebase once

1. Create a project on the free **Spark** plan in the [Firebase console](https://console.firebase.google.com/).
2. Choose **Add app → Android** and register the exact package name `com.example.asyncprocessing`.
3. Download [your Android configuration](https://firebase.google.com/docs/android/setup) to `app/google-services.json`, beside [app/build.gradle.kts](app/build.gradle.kts). Keep it local. The repository already ignores it.
4. In **Authentication → Sign-in method**, enable [Email/Password](https://firebase.google.com/docs/auth/android/password-auth) and save.

**Without this file**, builds and local tests still work. The app shows a setup message, disables sign-in and keeps the map locked. Add the file, sync Gradle and rebuild to enable sign-in.

The app checks the Firebase session before loading places or forecasts in the background. The Meteo.lt API itself is public. No Google Maps billing, GPS, custom backend or extra keys are required.

### Android Studio

Open the folder containing [settings.gradle.kts](settings.gradle.kts), let Gradle sync, select **app** and your device, then click **Run**.

### Windows PowerShell

From the project root, use JDK 25 via `JAVA_HOME` or `PATH`. If you skipped Android Studio setup, set `ANDROID_HOME` to your Android SDK folder.

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:installDebug
```

The first command builds `app/build/outputs/apk/debug/app-debug.apk`. The second installs it on a running emulator or a connected phone with USB debugging enabled. Open **Weather map** (*Orų žemėlapis*) from the app drawer.

### Local tests and Android Lint

```powershell
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:lintDebug
```

The [unit tests](app/src/test/java/com/example/asyncprocessing) cover search, response parsing, forecast timing and sign-in checks. Neither command needs a device.

## Data and map credits

- **Places and forecasts** come from the Lithuanian Hydrometeorological Service (*Lietuvos hidrometeorologijos tarnyba*) via the [Meteo.lt API](https://api.meteo.lt/) under [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/). The app filters places to Lithuania and converts UTC to Vilnius time. Credit the service when reusing data. It limits requests to 180 per minute per IP and asks users to stay within 20,000 per day per IP.
- **Map** rendered by [MapLibre Native for Android](https://maplibre.org/maplibre-native/android/api/) using the [OpenFreeMap Liberty style and tiles](https://openfreemap.org/quick_start/). © [OpenMapTiles](https://openmaptiles.org/). Map data © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright).
