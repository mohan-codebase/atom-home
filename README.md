<p align="center">
  <img src="docs/media/icon.png" alt="Atom Control app icon" width="96">
</p>

<h1 align="center">Atom Control</h1>

<p align="center">
  Control your Atomberg Renesa Elite fan from your Mac, PC or phone, over your own Wi-Fi.
</p>

<p align="center">
  <a href="#install">Install</a> ·
  <a href="#use-atom-control">Use Atom Control</a> ·
  <a href="#make-it-yours">Make it yours</a> ·
  <a href="#troubleshooting">Troubleshooting</a>
</p>

<p align="center">
  <img src="docs/media/hero.png" alt="Atom Control on Mac and Windows, iPhone and Android, each showing the fan at speed 3 on the speed dial" width="860">
</p>

<p align="center">
  <sub>Development preview with a pretend fan ·
  <a href="docs/media/light.png">Light mode</a> ·
  <a href="docs/media/settings.png">Settings</a> ·
  <a href="docs/media/accents.png">Accent colours</a></sub>
</p>

Atom Control talks to the fan directly on your local network. There's no account, no cloud and no sign-in. Power, speed, Boost, light, brightness, sleep mode and the off timer are all one tap away. Several devices can control the same fan at once, and each shows how many are connected.

## Install

Atom Control builds from source. Clone the repository first:

```sh
git clone https://github.com/mohan-codebase/atom-home.git
cd atom-home
```

Every build lands in `dist/`.

### Mac

Needs **macOS 14 or later** on Apple silicon, and the Xcode Command Line Tools (`xcode-select --install`).

```sh
./build.sh
open "dist/Atom Control.app"
```

To keep it, move `Atom Control.app` to **Applications**. The fan icon appears in the menu bar as well as in the window.

### Windows

Needs **Windows 10 or 11, 64-bit**. The package is built on a Mac or Linux machine with Node.js:

```sh
cd Windows
npm install
./build.sh
```

Copy `dist/Atom-Control-Windows-x64.zip` to the PC, unzip it and open **Atom Control.exe**. Closing the window keeps Atom Control in the system tray, by the clock. Quit it from the tray panel.

### iPhone

Needs **iOS 17 or later** and Xcode.

```sh
./iOS/build.sh simulator   # or: ./iOS/build.sh device
```

You can also open `iOS/AtomControl.xcodeproj` (generate it with `xcodegen generate --spec iOS/project.yml`), choose your own signing team, and run it on your iPhone.

### Android

Needs **Android 8 or later**. The build uses the Android SDK and JDK 17, without Gradle.

```sh
./Android/build.sh
```

Install `dist/Atom-Control-Android.apk` on your phone. It's a development-signed APK, not a Play Store release.

More platform notes are in [MOBILE.md](MOBILE.md).

## Use Atom Control

Turn on the fan at the wall and keep your device on the same Wi-Fi. Atom Control finds the fan by itself and shows **Connected** under the dial.

### Set the speed

1. Drag the knob around the dial, or tap a dot on it. The stops are 1 to 5 and **Boost**.
2. Tap **⌃** under the number for a larger speed slider, then **Done**.
3. Tap the round **Power** button to turn the fan on or off. While the fan runs, the blades on screen turn at the matching pace.

### Light, sleep and the timer

Open **Settings** at the foot of the screen.

- **Light** switches the fan's light. **Brightness** sets how bright it is when on.
- **Sleep mode** switches the fan's own sleep mode.
- **Timer** turns the fan off after 1, 2, 3 or 6 hours.

### From the menu bar or tray

On Mac, click the fan icon in the menu bar. On Windows, click the fan icon by the clock. The small panel has the same dial, a Power button, a light button, and links to **Open**, **Settings** and **Quit**.

### Keyboard (Mac and Windows)

| Key | Action |
| --- | --- |
| **Space** | Power on or off |
| **1** – **6** | Speed 1 to 5, or Boost |
| **↑** / **↓** | Faster or slower |
| **L** | Light |
| **Esc** | Close a card or Settings |

## Make it yours

<p align="center">
  <img src="docs/media/accents.png" alt="The menu-bar panel in the Gold, Rose, Sage, Lavender, Silver and a custom orange accent" width="860">
</p>

In **Settings → Appearance**:

- **Theme** follows the system, or stays Light or Dark.
- **Accent** colours what's on: Gold, Rose, Sage, Lavender or Silver. Tap the rainbow dot (**+**) to pick any colour of your own. Atom Control adjusts it so text stays readable in both themes. Tap the dot again to choose a different colour.
- **Fan animation speed** sets how fast the on-screen blades spin.

## Supported fans

Atomberg **Renesa Elite** S1, S2 and S3, on firmware that answers on the local network. Other Atomberg models show **Not supported** instead of guessing.

Atom Control is an unofficial project, not affiliated with Atomberg.

## Troubleshooting

<details>
<summary>Atom Control keeps saying "Looking for your fan"</summary>

Check that the fan is switched on at the wall and that your device is on the same Wi-Fi network as the fan, not a guest network. On Mac and iPhone, allow **Local Network** access when asked, or turn it on later in **System Settings → Privacy & Security → Local Network** (on iPhone: **Settings → Privacy & Security → Local Network**).

</details>

<details>
<summary>The fan is on the network but never appears</summary>

Some routers block the broadcasts Atom Control listens for. Open your router's device list, find the fan's IP address, and enter it under **Settings → Connect by IP address**, or tap **Enter IP address** on the waiting screen. Atom Control reconnects to that address every time it opens.

</details>

<details>
<summary>It says "Fan offline"</summary>

The fan stopped answering. That usually means it was switched off at the wall, or the router restarted. Tap **Reconnect** once it's back. Until then, the screen shows the last state the fan reported.

</details>

<details>
<summary>Windows warns about an unknown publisher</summary>

The Windows build isn't code-signed. In the SmartScreen prompt, click **More info → Run anyway**, but only for a zip you built yourself from this repository.

</details>

## Tests

```sh
bash tools/test.sh                  # protocol and motion checks (Swift)
(cd Windows && npm test)            # Windows app checks
bash mobile-tests/android-test.sh   # Android checks, on a booted emulator
```

The tests use pretend fans on the loopback address and never send anything to a real fan.

---

<p align="center">Made ❤️ by <a href="https://github.com/mohan-codebase">Mohan</a></p>
