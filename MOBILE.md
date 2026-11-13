# Atom Control mobile

Native Android and iOS apps for the same Renesa Elite S1–S3 local protocol used by the Mac app. No passwords or cloud credentials are required. The wall switch must stay on, and the phone must share the fan’s local network. Controls and discovery run while the app is in the foreground.

## Android

Install `dist/Atom-Control-Android.apk` on an Android 8+ phone. This is a development-signed APK, not a Play Store release. No Android phone was attached during development; physical fan control from Android still needs testing. Its emulator does not receive the household Wi-Fi broadcasts automatically, so protocol integration tests use loopback fixtures instead.

The main screen is deliberately minimal: a connection status line, the animated fan, the current state (Off / Speed n / Boost), one speed row (1–5, B = Boost), and Light / Power / Sleep toggles. Active controls are filled gold. Brightness, off-timer presets, animation pace and Connect by IP live in Settings (top-right icon); a Connect shortcut also appears while no fan is found. Offline readings are announced as last reported. The app uses a Wi-Fi multicast lock to receive local discovery traffic and releases it in the background. It targets Android API 35; a future target-37 release must request Android’s local-network runtime permission before using sockets.

Build using the installed Android SDK and JDK 17:

```sh
./Android/build.sh
```

No Gradle or third-party UI dependency is needed. The build uses aapt2, javac, D8, zipalign and apksigner. The generated development keystore stays in `Android/.signing/`, which is ignored by version control. Keep it to preserve update compatibility.

## iPhone / iPad

Open `iOS/AtomControl.xcodeproj` or generate it with `xcodegen generate --spec iOS/project.yml`. The app shares its Swift protocol, transport, state store, fan artwork and motion model with macOS. Requires iOS 17+.

```sh
./iOS/build.sh simulator
./iOS/build.sh device
```

The device build is signed for the configured development team. `dist/Atom-Control-iOS.ipa` is a development package for provisioned devices, not an App Store/TestFlight release. A different developer must choose their own signing team.

The initial install on the paired iPhone 13 was rejected by iOS because its free provisioning profile already has three installed apps: Sense, Isaiora, and Reclaim. None were removed. Free a slot only after backing up any app data you need, then install the built app through Xcode or `xcrun devicectl device install app`.

Allow Local Network access when prompted. The app reconnects to the last manually entered fan IP on launch. Device counting uses the UDP 5627 presence broadcast. iOS may block sending and receiving broadcasts for builds without Apple’s multicast entitlement; the app then says so under Settings › Connected devices instead of showing a wrong count. Android and macOS have no such restriction. iOS imposes additional restrictions on multicast/broadcast discovery; production distribution may require Apple’s restricted multicast entitlement. This build does not claim that entitlement. If discovery is unavailable, open Settings and enter the fan’s IP from the router or Mac controller. Commands then use direct unicast. State feedback still depends on the phone receiving the fan’s broadcasts, and cannot be promised until tested on the actual iPhone.

Official guidance: https://developer.apple.com/news/?id=0oi77447 and https://developer.android.com/privacy-and-security/local-network-permission

## Validation

- Swift protocol and motion tests passed, including hex-encoded firmware replies and real loopback UDP receive/send.
- macOS rebuilt successfully after extracting the shared artwork and adding manual-IP support.
- iOS simulator and signed physical-device builds succeeded. Simulator launch and portrait layout were inspected. Physical installation remains blocked by Apple’s free-profile app limit.
- Android APK signature verification and emulator launch passed.
- Android instrumentation passed: plain/hex state parsing, malformed-input rejection, command limits, actual loopback discovery, state driving animation, and actual outgoing command JSON. Fixtures never sent commands to the household fan.

Run Android checks with a booted `emulator-5554`:

```sh
./mobile-tests/android-test.sh
./mobile-tests/android-test.sh AppChecks
```

`AppChecks` exercises every control with loopback fan fixtures, Connect/Settings dialogs, missing acknowledgements, offline recovery, multiple fans, and foreground/background socket cleanup. It restores saved IP/animation preferences after the run. The runner exits unsuccessfully if instrumentation fails.

Timer and brightness show delivery as sent, not independently confirmed. Rotation is a level-based visual estimate with adjustable pace, not measured motor RPM.
