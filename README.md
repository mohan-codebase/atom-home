<p align="center">
  <img src="docs/media/icon.png" alt="Atom Control app icon" width="96">
</p>

<h1 align="center">Atom Control</h1>

<p align="center">
  Control your Atomberg Renesa Elite fan from your Mac, PC or phone, over your own Wi-Fi.
</p>

<p align="center">
  <a href="#download">Download</a> ·
  <a href="#build-from-source">Build</a> ·
  <a href="#use-atom-control">Use Atom Control</a> ·
  <a href="#make-it-yours">Make it yours</a> ·
  <a href="#troubleshooting">Troubleshooting</a>
</p>

<p align="center">
  <a href="https://github.com/mohan-codebase/atom-home/releases/latest/download/Atom-Control-Mac.zip"><b>Download for Mac</b></a> ·
  <a href="https://github.com/mohan-codebase/atom-home/releases/latest/download/Atom-Control-Windows-x64.zip"><b>Windows</b></a> ·
  <a href="https://github.com/mohan-codebase/atom-home/releases/latest/download/Atom-Control-Android.apk"><b>Android</b></a>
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

## Download

| Platform | Download | Needs |
| --- | --- | --- |
| Mac | [Atom-Control-Mac.zip](https://github.com/mohan-codebase/atom-home/releases/latest/download/Atom-Control-Mac.zip) (2 MB) | macOS 14 or later, Apple silicon |
| Windows | [Atom-Control-Windows-x64.zip](https://github.com/mohan-codebase/atom-home/releases/latest/download/Atom-Control-Windows-x64.zip) (110 MB) | Windows 10 or 11, 64-bit |
| Android | [Atom-Control-Android.apk](https://github.com/mohan-codebase/atom-home/releases/latest/download/Atom-Control-Android.apk) (90 KB) | Android 8 or later |
| iPhone | [Build from source](#iphone) | iOS 17 or later |

All releases are on the [Releases page](https://github.com/mohan-codebase/atom-home/releases). These builds aren't signed by Apple, Microsoft or Google Play, so each system asks once before the first launch.

### Mac

1. Unzip the download and move **Atom Control** to **Applications**.
2. Open it. If macOS says it can't verify the app, open **System Settings → Privacy & Security**, scroll down and click **Open Anyway**.
3. Allow **Local Network** access when asked. The fan icon appears in the menu bar as well as in the window.

### Windows

1. Unzip the download and open **Atom Control.exe** in the `Atom Control-win32-x64` folder.
2. If SmartScreen warns about an unknown publisher, click **More info → Run anyway**.
3. Closing the window keeps Atom Control in the system tray, by the clock. Quit it from the tray panel.

### Android

1. Open the downloaded `.apk` on your phone.
2. If Android asks, allow your browser or Files app to **install unknown apps**, then tap **Install**.

### iPhone

Apple only allows apps from the App Store or TestFlight to be shared, so the iPhone app is built from source with Xcode. See [Build from source](#build-from-source).

## Build from source

Clone the repository first. Every build lands in `dist/`.

```sh
git clone https://github.com/mohan-codebase/atom-home.git
cd atom-home
```

| Platform | Command | Needs |
| --- | --- | --- |
| Mac | `./build.sh` | Xcode Command Line Tools |
| Windows | `cd Windows && npm install && ./build.sh` | Node.js (builds on a Mac or Linux machine) |
| Android | `./Android/build.sh` | Android SDK and JDK 17, no Gradle |
| iPhone | `./iOS/build.sh simulator` or `./iOS/build.sh device` | Xcode |

For iPhone, you can also open `iOS/AtomControl.xcodeproj` (generate it with `xcodegen generate --spec iOS/project.yml`), choose your own signing team, and run it on your phone.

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

The Windows build isn't code-signed. In the SmartScreen prompt, click **More info → Run anyway**. Only do this for a zip from this repository's Releases page or one you built yourself.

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
