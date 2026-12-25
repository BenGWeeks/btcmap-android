# Mobile end-to-end tests

The same six Maestro flows exercise the installed app on Android and iOS.
Use a fresh English emulator or simulator in portrait, signed out and with
default map layers. The tests never sign in, submit data or clear app storage.

## Android

Use Java 17, the Android SDK, an Android 14 (API 34) x86_64 emulator and
[Maestro CLI 2.3.0](https://github.com/mobile-dev-inc/Maestro/releases/tag/cli-2.3.0).
Run `adb devices` and replace the example serial with your test emulator.

From the repository root, build and run the complete CI suite on a disposable
emulator. The script turns on airplane mode, disables Wi-Fi, installs the
debug APK and starts a screen recording. It leaves the emulator offline so
sync cannot change the bundled snapshot.

```sh
./gradlew :app:assembleDebug
bash .maestro/ci.sh emulator-5554
```

CI uses the AOSP image. The Google APIs image also works. Discard the
emulator or restore its previous network settings afterwards.

## iOS

Use an Apple silicon Mac, Xcode with an iOS 26 runtime, Java 17 and
[Maestro CLI 2.6.0](https://github.com/mobile-dev-inc/Maestro/releases/tag/cli-2.6.0).
The [simulator host](../iosApp/README.md) is in this checkout. No device
signing credentials are needed.

```sh
bash .maestro/ci-ios.sh
```

The script creates a temporary iPhone 17 Pro, builds and launches the app,
waits for map markers, runs all six flows and deletes that simulator on exit.
The simulator uses the Mac's network. Search checks the Cambridge listing
and its details, without asserting offline behaviour on iOS.

## Rerun against an installed app

The shared runner accepts a platform and a device ID. Find the simulator
UDID with `xcrun simctl list devices booted`. These commands leave the
device and its network settings in place.

```sh
bash .maestro/run.sh android emulator-5554
bash .maestro/run.sh ios "$UDID"
```

To run one flow or just the smoke group, pass the matching app ID to Maestro.

```sh
maestro --device "$UDID" test -e APP_ID=org.btcmap.simulator .maestro/flows/search.yaml
maestro --device emulator-5554 test -e APP_ID=org.btcmap.debug --include-tags smoke .maestro/flows
```

If a run stops while **Exchanges and ATMs** is on, turn it off in **Filters**
before rerunning.

## Coverage

| Flow | Behaviour checked |
| --- | --- |
| navigation | Switch between Saved, Settings and Map. Check Profile prompts for sign-in. |
| add | Open Add, verify all three options and the fixed navigation controls, then close the sheet. |
| layers | Enable exchanges, reopen Filters, verify the selection and restore the default. |
| search | Search Cambridge, open Taste of Cambridge, verify the place actions menu and return to Map. |
| bookmark | Cancel sign-in, verify the prompt disappears and check the place is still unsaved. |
| contribute | Start Add a place from Saved, cancel sign-in and check the tab is preserved. |

The [workflow](../.github/workflows/maestro.yml) runs all six flows on
relevant pull requests, scheduled runs and manual runs. The iOS job is
skipped on revisions without an executable `iosApp/run-simulator.sh`. JUnit reports and
screenshots go to `build/maestro/android/` or `build/maestro/ios/` and are
retained for seven days as `maestro-android` and `maestro-ios`. Both jobs
attempt a final screenshot on failure. Android also captures up to the
first three minutes of video.

## Maintaining the flows

- Put standalone tests in `flows/` and reusable steps in `shared/`.
- Use the navigation and search IDs for controls with repeated labels. The
  layer popup and place sheet have separate Android accessibility trees.
  Expose test IDs in each and check the layer row for its checked state.
- Android uses Back. iOS uses Close sheet for business details and taps
  the backdrop for the sign-in dialog and layer menu. Recheck those two
  taps if the overlay layouts change.
- If the Cambridge business leaves the bundled database, choose another
  bundled listing and update `shared/open-business.yaml`.
