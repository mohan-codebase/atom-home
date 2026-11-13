# Atom Home

A native macOS controller for an Atomberg Renesa Elite fan, using Atomberg’s documented local UDP protocol. Apple Silicon, macOS 13 or later.

## Run

Open `dist/Atom Control.app`. Keep the Mac and fan on the same local Wi-Fi. Discovery is automatic; no account, API key, refresh token, cloud service, or iPhone connection is required. If macOS requests Local Network permission, allow it for fan discovery.

The fan only reports its state when something changes; it has no read-only query. Each app saves the fan's last report (up to a week) and shows it at launch with its age, and Atom Control apps share their newest report with each other over the presence channel, so a fresh install picks up what another device last heard.

Any number of devices can control the fan together. A device that can’t listen on UDP 5625 itself (another app such as Atomberg Home holds the port, or the network blocks broadcasts) connects through any Atom Control device that hears the fan directly: those announce `direct`, `series`, `state` and `stateAt` on UDP 5627. Commands always go straight to the fan on UDP 5600; the relaying device forwards the fan’s reply, so confirmations still come from the fan. Listening retries automatically and takes the port back when it frees up.

Presence safeguards: each launch uses a new random device ID; the device name is shared only while a fan is reachable on the current Wi-Fi and can be turned off in Settings (otherwise only the platform is sent). Reports shared by other devices are labelled “via <device>”, are never saved and never confirm a command — only the fan’s own reply does. A relay can’t change a fan’s address once known, and must match the address this device last heard itself. Peers and relayed fans must use private, link-local or loopback addresses; replies are limited to one per address every 4 seconds and direct updates to 16 devices; device names have control, bidi and zero-width characters removed. The fan’s own local protocol has no authentication, so anyone on the Wi-Fi can still control the fan directly. With no report anywhere yet, use a control here, on the physical remote, or in Atomberg Home to trigger a state broadcast. The app displays reported state rather than predicting success. Power, speed, light and sleep commands that receive no matching reply time out after four seconds. Timer and brightness controls report only that the command was sent: timer broadcast units and S2 brightness feedback need further hardware corroboration. There are no automatic command retries.

Supported Renesa Elite series: S1, S2, S3. Controls: power, speeds 1–6 (6 = Boost), light, sleep mode, preset off timers (off, 1h, 2h, 3h, 6h), and brightness 10–100%. Selecting a speed also turns the fan on. Brightness is a requested value; the S2 local state format does not document brightness feedback, so the app reports it as sent rather than confirmed.

The fan must remain powered at its wall switch. Guest Wi-Fi and router client isolation can block discovery. A cloud fallback is not implemented.

## Build and verify

```sh
./build.sh
./tools/test.sh
```

The build creates and ad-hoc signs `dist/Atom Control.app`. Tests validate decimal state bitfields, packet validation, command bounds, acknowledgement matching, and real UDP loopback receive/send. Tests use a separate discovery port and never command the physical fan.

## Protocol and provenance

- [Official LAN commands](https://developer.atomberg-iot.com/reference/send-command#local-control)
- [Official state broadcasts](https://developer.atomberg-iot.com/reference/get-device-state#udp-read)
- `research/api-docs.md`: inspected API and protocol notes.
- `research/artifacts/provenance.json`: APK download provenance and hashes.

Listen on UDP 5625 for `MAC_series` beacons and state JSON; send command JSON to the discovered fan’s IP on UDP 5600. Discovery only reads local broadcasts. Nothing is sent to the fan until a user operates a control.

### Device presence and status

To show how many devices are using a fan, every Atom Control app (macOS, iOS, Android) broadcasts a small JSON announcement on UDP 5627 every 3 seconds while it is open: `{"app":"atomcontrol","v":1,"id":<random per-install id>,"name":<device name>,"platform":"Mac|iPhone|iPad|Android","fan":<fan id>,"fanIP":<fan IP>}`. Devices also answer each announcement directly (marked `"reply":true`, never answered again), so phones that can't receive broadcasts still learn about the others. Closing or backgrounding an app sends `"bye":true`; otherwise a device drops out after 10 seconds of silence. The fan never sees this traffic. Only Atom Control apps are counted: the fan's local protocol does not reveal the Atomberg Home app or the remote.

Status is strict everywhere: connection (with age when offline), time since the fan's last report, and power, speed, light and sleep exactly as last reported, or "Unknown" until the fan reports. Pending commands show as waiting until the fan confirms or the 4-second timeout expires. Settings › Status (Mac) and Settings › Fan (iOS, Android) list every value and each connected device.

Independent app; not affiliated with Atomberg.

## Hardware validation

The user confirmed that selecting a speed changed the physical Renesa Elite S2 fan and updated the Mac app's reported state. Other commands follow the official protocol but have not each been physically tested.

S2 firmware was observed broadcasting ASCII hex-encoded JSON. The parser accepts both raw JSON and one bounded hex layer. A live speed-3 command was confirmed by the fan, and blade rotation was visually verified across frames.

## Credits

Atom Control 1.0.0 (build 2) for macOS, iOS and Android, designed and developed by Mohanavenkatesh A. Support: mohanavenkatesh.a@icloud.com. © 2026 Mohanavenkatesh A. Every platform has a Settings › About section with these details; on the Mac it is under Atom Control › Settings… (⌘,) and Atom Control › About Atom Control.
