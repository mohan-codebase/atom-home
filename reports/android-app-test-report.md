# Android app test report — 4 November 2026

Result: the tested Android app paths passed on Pixel_API35 (Android 15 / API 35, arm64). The full app suite completed 479 assertions. The separate original protocol/state regression suite also passed. This does not establish physical-fan compatibility or automatic discovery over household Wi-Fi.

| Area | Result | Evidence / scope |
| --- | --- | --- |
| Build and install | Pass | APK rebuilt, updated in emulator, and launched. APK v2/v3 signatures verify. |
| Initial screen | Pass | Unknown state is explicit; power controls stay disabled before connection. |
| Connect | Pass | Empty and invalid IP show inline errors; Cancel leaves selection unchanged; loopback IP saves and selects without inventing fan state. |
| Settings | Pass | Bottom Settings action opens animation settings; pace slider updates the saved preference. Test preferences restored afterward. |
| Automatic discovery | Pass in fixture | Real UDP discovery packets over emulator loopback merge the manual entry and select the fan. Household LAN broadcasts remain untested. |
| Power | Pass | On and Off buttons send exact UDP payloads; state selection and fan animation change after matching feedback. |
| Speeds | Pass | All six buttons, including Boost, send the correct speed and power-on fields; exclusive selection and animation speed follow feedback. |
| Moonbeam / Sleep | Pass | Both On/Off transitions, reported-state indicators, and light artwork state verified. |
| Timer | Pass for command delivery | All five presets send the expected indices. UI correctly says delivery is not independently confirmed. Actual fan timer duration remains unverified. |
| Brightness | Pass for command delivery | Slider endpoints send 10 and 100. UI does not claim confirmed brightness. Actual fan brightness remains unverified. |
| Replies and timeouts | Pass | Wrong-state reply does not acknowledge a command; missing reply times out after four seconds and restores controls without changing the reported state. |
| Offline and recovery | Pass in fixture | Advancing the fixture's last-seen timestamp marks it offline, labels old state, disables controls, and stops animation; fresh UDP traffic restores availability. |
| Multiple fans | Pass in fixture | Picker appears, switches selected device, and disables controls for an unsupported series. |
| Background / foreground | Pass | Lifecycle callback checks verify discovery socket closure, multicast-lock release, socket restart, and fresh state reception. |
| Protocol | Pass | Command bounds, malformed packets, 256 bitfield combinations, plus original raw/hex state and real UDP regression checks. |
| Layout | Pass in inspected views | Portrait main screen and scrolled bottom Settings inspected; landscape rotation and scrolling render. |
| Crash check | No app crash observed | AndroidRuntime log inspected; no app fatal exception found. |

## Test improvements

- Added `mobile-tests/AppChecks.java` for full control and recovery coverage.
- Fixed the original regression harness to await the expected state instead of waiting for a continuously animated screen to become idle.
- Updated the test script to return a failing exit status when instrumentation reports a failure/crash.
- Application source was unchanged during this testing task.

## Remaining validation

- Install on a physical Android phone sharing the fan's Wi-Fi and verify automatic discovery and each physical control.
- Verify timer durations and brightness against the actual fan; these are intentionally shown as sent rather than independently confirmed.
- Android versions other than API 35, different phones/routers, and long-duration operation were not tested.

All test command traffic was confined to emulator loopback. No physical fan commands were sent. The app was relaunched after fixtures finished, and original IP/animation preferences and rotation settings were restored.

## Reproduce

```sh
./Android/build.sh
./mobile-tests/android-test.sh AppChecks
./mobile-tests/android-test.sh
```

Logs: `android-app-checks.log`, `android-regression-checks.log`, and `android-runtime.log` in this directory. Screenshots are stored alongside this report.
