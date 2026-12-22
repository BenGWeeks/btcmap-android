# BTC Map on the iOS Simulator

The SwiftUI host presents the shared Compose `AppRoot` through a Kotlin/Native
framework. It uses the repository's SQLite snapshot and Material Symbols font,
Ktor's Darwin client, MapLibre and the hosted BTC Map styles.

## Run on Apple silicon

Use Xcode with an iOS 18 or newer simulator runtime and a JDK for the Gradle
wrapper. The script detects Homebrew's openjdk@17 if JAVA_HOME is unset.
Gradle downloads the project toolchains and Kotlin/Native dependencies on
the first build.

From the repository root, with one iPhone simulator booted, run

```sh
./iosApp/run-simulator.sh
```

To select a simulator, list devices with `xcrun simctl list devices available`
and pass its UDID as the first argument. The script boots it if necessary.

```sh
SMOKE_TEST=1 ./iosApp/run-simulator.sh "$UDID"
```

The smoke test checks that the process stays alive until the shared map reports
its first non-empty viewport. It times out after 60 seconds. Use a viewport
containing merchants or events. A saved empty viewport can cause a timeout.
Check map tiles visually as the marker callback only measures feature data.
The test writes logs under `iosApp/build/`.

## Check the photo picker

1. Drag a large HEIC photo into the simulator to add it to Photos.
2. Open the photo picker in a place report. Swipe the picker down, reopen it,
   then tap Cancel. Neither dismissal should attach a photo or block another pick.
3. Pick the HEIC photo and check that the preview appears upright. The app
   converts the selection to JPEG and caps the longest side at 2048 pixels.
   Discard the report without submitting it.

## Scope

This produces an ad hoc signed simulator app with the separate bundle ID
`org.btcmap.simulator`. Reinstalling preserves the simulator's app data.
The host currently selects one photo at a time, shares calendar events as
ICS files, and opens sign-in links in the browser. OAuth return links, physical
device signing, distribution and TestFlight are outside this simulator build.
