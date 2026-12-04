# Atom Control security review

Date: 15 November 2026. Covers the Mac, iPhone, Android and Windows apps as they are in the working folder now
(including changes not yet committed).

## How this was done

- Skill used: `security-audit`. No other security skill is installed.
- One reviewer read the code that handles network packets, saved settings, app permissions, build and signing scripts
  on all four apps. This is not the skill's heavier mode with separate hunting and checking agents.
- Two small offline checks were run on the Windows logic (no network, no fan). Nothing was attacked live.
- Not exercised: the Android crash suspicion (finding 4), and anything on a real Windows PC.

## Verdict

No serious hole. The apps have no internet side at all: no account, no cloud, no analytics, no secrets in the code.
Everything an attacker could do needs them to be on the same Wi-Fi as you, and anyone on your Wi-Fi can already
control the fan directly, because the fan's own local protocol has no password.

Four things are worth fixing. Two of them were made worse by the fast-connect work earlier in this project.

## Status: fixed on 15 November 2026

All four findings are fixed in the Mac, iPhone, Android and Windows apps, and all four apps are rebuilt.

| # | Finding | What changed | How it was checked |
|---|---|---|---|
| 1 | Fan and device name announced on every Wi-Fi | The fan, its address and the device name are announced only after the fan is heard on the current network, and stop 30 seconds after it goes silent | New tests on Android (emulator) and Windows; Mac and iPhone share the same change but have no test for it |
| 2 | False state or fake fan from another device | A report from another device that disagrees with the fan's own is checked with the fan first; a fan still answering can't be moved to another address; silent fans make room in a full list | New tests on Android and Windows; Mac and iPhone as above |
| 3 | Odd address forms accepted as local | Only plain numbers without leading zeros are accepted, on all apps | New tests on Android and Windows |
| 4 | Android crash on a nested packet | Deeply nested packets are refused before parsing | Tested on the emulator (Android API 37). The suspicion was **not real** there: the system refuses such a packet cleanly. The guard stays for older Android versions, which were not tested |

Test results after the fixes: Android 537 checks pass (18 new), Windows 25 pass (5 new), Swift protocol checks pass.
The rebuilt Mac app was opened and still connects to the real fan. No commands were sent to the fan.

**The timer side effect cannot be removed.** It was tested on the real fan on 15 November 2026 (details in
`research/initial-findings.md`). The only other message the fan answers with its state, a zero speed change, keeps a
running timer but turns a switched-off fan on, which is worse. "No timer" never changes power, so it stays. The side
effect is limited to a timer set from the remote or the Atomberg app while no Atom Control app was open; timers set in
Atom Control are known and are not cancelled. The check in finding 2 uses the same "no timer" question, so it is
skipped whenever a timer is known to be running.

## Findings (as found, before the fixes)

### 1. The app tells every Wi-Fi it joins which fan you own, and your device's name — Low, confirmed

On opening, the remembered fan is shown at once, before it has been heard. For the first 8 seconds the app treats
it as reachable, and for as long as the app is open it keeps announcing it. So on any Wi-Fi (a café, an office)
the app broadcasts to everyone on that network:

- the fan's hardware ID and its home address, every 3 seconds;
- the device's name (for example the computer's name) during the first 8 seconds. With a fan added by IP address
  the name is shared all the time. iPhones only give the generic name "iPhone".

This defeats the app's own rule, written in the code: a new random ID each launch "so this device can't be
followed across networks", and "the device name is shared only on the fan's network".

- Where: `src/FanStore.swift:75-81` and `314-325`; `Android/.../MainActivity.java:596` and `651-655`;
  `Windows/core.js:208` and `502`.
- Checked offline on the Windows logic: a freshly opened app with a remembered fan announces the fan ID, the fan
  address and the device name before any fan is heard.
- Fix: announce the fan, its address and the device name only after the fan has actually been heard on the
  current network since the app started listening.

### 2. A device on the same Wi-Fi can make the app show a false state or follow a fake fan — Low, confirmed from the code

Other Atom Control devices and fans are believed without proof.

- A device can send a "newer" fan state. The app shows it as the fan's current state, and Power then sends the
  opposite of the false state (`src/FanStore.swift:355-371`, `MainActivity.java:605`, `Windows/core.js:544`).
- A device can announce itself as your fan from another address. Commands then go to that address, and the
  address is saved for the next launch (`src/FanStore.swift:215-216`, `Windows/core.js:369`).
- 32 pretend fans fill the list, and a real fan not yet in it can't be found until the app restarts.

The same device could simply control the fan itself, so the extra harm is small: confusion, not takeover.

- Fix: when another device's report disagrees with what the fan last said, ask the fan instead of believing the
  device; don't let a known fan's address move while the old address is still answering; drop pretend fans that
  never answer a command.

### 3. Windows accepts odd address forms as "local" — Low, needs a check on Windows

The Windows check for "is this a home-network address" accepts forms such as `010.0.0.1`. The app treats that as
10.0.0.1 (local), but the operating system can read it as 8.0.0.1 (an internet address). A device on the Wi-Fi
could use this to make the Windows app send its small fan commands to an internet address. The commands carry no
personal data.

- Where: `Windows/core.js:140`. Checked offline: the four odd forms tried are all accepted as local.
- Not checked: how Windows itself resolves such an address.
- Fix: accept only plain numbers 0–255 without leading zeros.

### 4. Android may crash on one specially built packet — needs validation

The Android packet reader catches ordinary errors but not a stack overflow. A packet of about 8 KB of deeply
nested JSON could overflow the small reader thread and close the app. Not tested, so this is a suspicion.

- Where: `Android/.../FanProtocol.java:17-39`, reader loop at `MainActivity.java:664`.
- The Swift and Windows readers are not affected: both refuse or survive deep nesting.
- Fix: reject deep nesting, or catch that error too.

## Not security, but found on the way

**Opening the app can cancel a sleep timer set from the remote.** To learn the fan's state quickly, the app sends
"no timer" on opening. It skips this only when it knows a timer is running. A timer set from the remote or the
Atomberg app while Atom Control was closed is not known, so it is cancelled
(`src/FanStore.swift:494-507`, `MainActivity.java:837`, `Windows/core.js:194`).

## Before a public release

These are not holes, but matter if you share the apps widely.

- **Windows:** the bundled Electron (33.2.1) no longer gets security updates. Exposure is small because the app
  only loads its own pages, but update it. The app is also unsigned, so Windows will warn on first run.
- **Android:** the APK is signed with a development key whose password is the well-known default. The key file is
  not in the repository. Make a proper release key and back it up; without it you can't publish updates.
- **Mac:** signed for this Mac only and not notarized, so other Macs will warn on first open.
- **Repository:** your real fan's hardware ID and home address (192.168.1.50) appear in tests, research notes and
  placeholder text. If the GitHub repository is public, replace them with made-up values. No passwords, keys or
  tokens were found.

## What is already done well

- No internet traffic, accounts or analytics on any app.
- Android: backup is off, only the launcher screen is open to other apps, no web view.
- Windows: the screen runs sandboxed with no system access, can't navigate away, loads no outside content, and
  every piece of outside text is escaped before it is shown.
- All readers limit packet size and check IDs; device names have control and direction-changing characters removed.
- Replies to other devices are rate-limited, and the lists of fans and devices are capped.
- A command is only shown as confirmed by the fan's own answer, never by another device.
