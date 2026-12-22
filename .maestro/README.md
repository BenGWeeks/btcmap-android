# Android end-to-end tests

These flows drive the installed `org.btcmap.debug` app on a fresh, **English,
signed-out Android emulator**. They exercise the bottom menu and Android Back,
including the transitions between Compose and the map. They don't sign in,
submit data, clear app storage or contact Maestro Cloud.

## Run locally

Use an Android 14 (API 34) x86_64 emulator, the Android SDK,
Java 17 and [Maestro CLI 2.3.0](https://github.com/mobile-dev-inc/Maestro/releases/tag/cli-2.3.0).
Start a dedicated emulator and run `adb devices` to identify its serial.
The commands below put that emulator offline so sync cannot change the
bundled data. Use a fresh debug install with default map layers.

From the repository root, replace `emulator-5554` with that serial.

```sh
export MAESTRO_CLI_NO_ANALYTICS=1
device=emulator-5554
./gradlew :app:assembleDebug
adb -s "$device" shell cmd connectivity airplane-mode enable
adb -s "$device" shell svc wifi disable
adb -s "$device" install -r app/build/outputs/apk/debug/app-x86_64-debug.apk
maestro --device "$device" test --include-tags smoke .maestro/flows
```

CI uses the default AOSP image. The flows also work with the Google APIs image.

Run the full suite or a single flow with the same emulator.

```sh
maestro --device "$device" test .maestro/flows
maestro --device "$device" test .maestro/flows/search.yaml
```

If a run stops while **Exchanges and ATMs** is on, turn it off in **Filters**
before rerunning. When finished, turn off airplane mode and enable Wi-Fi again
or discard the test emulator.

## Coverage

| Flow | Behaviour checked |
| --- | --- |
| navigation | Open Saved, Activity and Settings, check each screen and return to Map. |
| add | Open Add, verify all three options and close the sheet. |
| layers | Enable exchanges, reopen Filters, verify the selection and restore the default. |
| search | Search Cambridge, open Taste of Cambridge, verify Directions and return to Map. |
| bookmark | Cancel the sign-in prompt and check the place is still unsaved. |
| contribute | Start Add a place from Saved, cancel sign-in and check the tab is preserved. |

The [workflow](../.github/workflows/maestro.yml) runs the first four flows
on relevant pull requests. Scheduled and manual runs include the last two.
Download the `maestro-android` artifact for JUnit results and screenshots.
On failure the runner also attempts to save the final screen and up to the
first three minutes of video. Artifacts expire after seven days.

## Maintaining the flows

- Put standalone tests in `flows/` and reusable steps in `shared/`.
- Use the navigation and search IDs for controls with repeated labels. The
  layer popup has its own Android accessibility tree. Check the tagged row
  for its checked state.
- The offline business comes from the bundled SQLite snapshot. If it is
  removed, choose another bundled listing and update `shared/open-business.yaml`.
  Offline tests don't assert live tile imagery, geocoding or server responses.
