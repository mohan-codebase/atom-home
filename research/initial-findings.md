# Atomberg controller investigation

Target: Atomberg Home 7.7.2, com.atomberg.app, version code 492.
Hardware reported by user: Renesa Elite, Golden Oakwood.

## REA observations

REA successfully inventoried the base APK. Inspection Evidence:
ev_54b1e9f06ff46e7ec9abb0f6217ade36d82b550e92566be34823d0612e33e8b3
Inventory Evidence:
ev_e5ff10ab55de294b519381a51d576e42a70dbd7c2de44ac1105f139118fea339
Archive inventory does not establish runtime behavior or verify APK signatures.

REA Android decompilation unavailable: missing REA_JADX_MCP_JAR (jadx-headless-mcp 0.7.1). Shell java also reports no runtime.

## Separate shell-based static observations

APK contains Flutter assets and pubspec.yaml. Its architecture split contains lib/armeabi-v7a/libapp.so, extracted to extracted/libapp.so.
Declared dependencies include amplify_auth_cognito, amplify_flutter and mqtt_client.
Native library strings include Renesa Elite, updateFanSpeed, FanFunctions.dart, ble_message_helper.dart, ble_device_repository.dart and ble_command_transport.dart.
Candidate string offsets are preserved in extracted/fan-candidates.json.
These are static strings and dependency declarations, not verified call paths or observed fan commands.

## Unknowns and next steps

Recover the fan-specific BLE service and characteristic UUIDs, command encoding and authentication before sending any commands. Determine whether cloud control requires MQTT and Cognito for this specific fan; library presence alone does not prove it.
Flutter AOT logic resides in libapp.so; Java decompilation alone will not recover it. Use an available native analysis provider or a suitable Flutter AOT analysis workflow. Then build a macOS CoreBluetooth discovery and control prototype and validate against the user-owned fan.
No app execution, account login, cloud endpoint requests or fan commands performed.

## Continued investigation: supported LAN protocol

REA Dart AOT inspection succeeded without JADX. Evidence ev_69487bdfe9f5b1949af5e2efb6b0fcc8d6316104dcd355be7557a0a022beec1e identifies libapp.so with hash 4b0f287c0a0053cbba15a4fcbeccea41098a97218b4a0f1171244ffd600f82e1 and snapshot hash ace654289f5abc240509fc941453ebc5. String-pool coverage is partial; this is not a recovered protocol implementation.

Separate shell static strings revealed https://developer.atomberg-iot.com and Developer Options. The official documentation explicitly describes uncredentialed LAN discovery on UDP5625, commands on UDP5600, and state broadcasts on UDP5625. See api-docs.md and README.md for the implemented subset. Full Flutter decompilation is unnecessary for this documented route.

A passive local UDP listener observed beacon a1b2c3d4e5f6_S2 from 192.168.1.50. The built native macOS app independently discovered that fan, verified via its live UI. State remains unknown until a change triggers a fan broadcast. No physical fan command was sent by the agent during initial validation. The app is ready for the user to operate it.

Tests passed for state parsing, malformed input, command bounds, command acknowledgement checks, and actual UDP loopback discovery/send. The user subsequently confirmed: “Fan changed speed and app updated.” This validates real speed command delivery and state reception end-to-end. Other physical control actions remain untested individually.


## Observed on the fan: asking for its state (15 November 2026)

Tested on the Renesa Elite S2 over local UDP, with the owner's permission. The fan was returned to its starting
state (on, speed 1, no timer) and that was confirmed by its own report.

| Message sent | Fan on | Fan off |
| --- | --- | --- |
| `{"timer":0}` | Answers with its state. Cancels a running timer. | Answers with its state. Stays off. |
| `{"speedDelta":0}` | Answers with its state. A running timer is kept. | **Turns the fan on.** |
| `{"brightnessDelta":0}` | No answer (light was off). | Not tested. |
| `{}` | No answer. | Not tested. |
| `{"ping":1}` (unknown key) | Answers `message_id: "error_no_comm"`, `state_string: "No command detected in the message"`. No state. | Not tested. |

Other observations:

- The state report does carry the timer: `{"timer":1}` gave state bits `0x1e411`, so `(bits & 0x0F0000) >> 16` was 1.
- About 1 message in 8 went unanswered, for every kind of message. The apps already send again.
- Conclusion: no message asks for the state without a possible side effect in some situation. `{"timer":0}` is the
  least harmful and stays the apps' state request. `{"speedDelta":0}` must not be used: opening the app would turn
  on a fan that was switched off.
