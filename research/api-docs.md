# Official Atomberg control API

Fetched 2026-11-03 from https://developer.atomberg-iot.com/ . The live documentation SPA source is saved verbatim in official-docs.js (https://developer.atomberg-iot.com/assets/index-CWCeWXAh.js). These notes describe published documentation, not observed operation on Mohan’s fan.

## Best first implementation: LAN UDP

https://developer.atomberg-iot.com/reference/send-command#local-control
https://developer.atomberg-iot.com/reference/get-device-state#udp-read

Fan must be on same local network. Docs say every device sends a beacon once per second to UDP 5625. Beacon is ASCII `mac_series`: first twelve characters are MAC / device_id, followed by underscore and hardware series. Example length <=15. Record packet sender IP and last-seen time; official Python sample expires entries after 2 seconds (a more tolerant UI may use longer). Bind 0.0.0.0:5625.

Send UTF-8 JSON command object directly to discovered IP UDP 5600. Example `{"led":false}`. There is no device_id wrapper or API credential in the documented UDP example. Cloud quota does not apply.

When a fan acts on a command, it broadcasts a state update to UDP 5625. The docs show packet hex decoded to ASCII JSON:

```json
{"device_id":"a0764e5aee98","message_id":"AcmBijmomfnBJbHcA","state_string":"20,1,B,5,50.00,0,0,R1,2802,1,45142,0,0,0,0,0.00,0.00,0,0,0,END"}
```

Take first comma-separated field of state_string as integer `v`. Decode:

- power: `(v & 0x10) != 0`
- led: `(v & 0x20) != 0`
- sleep: `(v & 0x80) != 0`
- speed: `v & 0x07`
- timer preset/hours field: `(v & 0x0F0000) >> 16`
- elapsed timer minutes: `((v & 0xFF000000) >> 24) * 4`
- brightness (Aris Starlight specifically documented): `(v & 0x7F00) >> 8`
- cool: `(v & 0x08) != 0`, warm: `(v & 0x8000) != 0`; both means daylight.

Do not infer state from command dispatch alone. Official docs say state broadcasts follow actual changes. UDP has no delivery guarantee; do not label socket send as confirmed action.

## Commands for Renesa Elite

Docs map Renesa Elite / Studio Nexus to S1, S2, S3. All accept base and brightness commands. S3 additionally has motion commands in documentation data, though rendered docs currently hide this column. Use only base and brightness until actual series/capabilities known.

| Key | JSON value | Meaning |
| --- | --- | --- |
| power | bool | On/off |
| speed | integer 1..6 | Absolute speed |
| speedDelta | integer -5..-1 or 1..5 | Relative speed |
| sleep | bool | Sleep mode |
| timer | integer 0..4 | 0 off; 1 = 1 hour; 2 = 2 hours; 3 = 3 hours; 4 = 6 hours |
| led | bool | Fan light on/off |
| brightness | integer 10..100 | Light brightness percent |
| brightnessDelta | integer -90..90 | Brightness delta |

Renesa Elite S1/S2/S3 does not list light_mode (colour temperature); do not display it.

## Cloud REST alternative

Base https://api.developer.atomberg-iot.com/v2 . Each call needs `x-api-key: <key>`. Enable Developer Mode in Atomberg Home to generate API key and refresh token. Only Wi-Fi-enabled devices registered to that account are accessible. Default quota 100 calls/day and throttle 5 calls/sec; failed calls also count. Access token valid 24 hours; refresh token described as non-expiring until Developer Mode disabled. Store credentials in macOS Keychain; avoid logs. No account requests made during this research.

### GET /get_access_token
Headers `x-api-key` and `Authorization: Bearer <refresh_token>`. No body/query.
Response `{"status":"Success","message":{"access_token":"<JWT>"}}`.
Reuse token for 24 hours; each refresh consumes quota.

### GET /get_list_of_devices
Headers `x-api-key` and `Authorization: Bearer <access_token>`. No body/query.
Response shape:

```json
{"status":"Success","message":{"devices_list":[{"device_id":"6867258b9d78","name":"Bedroom Fan","series":"I1","model":"Aris Starlight","color":"Sand White","room":"Bedroom","device_type":"fan","metadata":{},"supported_commands":[{"command":"power","accepts":"true or false"},{"command":"speed","accepts":"an integer from 1 to 6"}]}]}}
```

Only device_id and series guaranteed; handle all other fields missing. supported_commands is authoritative capability list and matches validation rules. Each item has command, accepts, optionally requires array and sub_key_of string.

### GET /get_device_state?device_id=<id|all>
Same access headers. `all` costs one request total. Response `{"status":"Success","message":{"device_state":[...]}}`.
Fan entry fields (optional depending firmware): device_id, series, power bool, last_recorded_speed int1..6, sleep_mode bool, led bool, is_online bool, timer_hours int, timer_time_elapsed_mins int, ts_epoch_seconds int, last_recorded_brightness int10..100 on S1/S2/S3 and other light series. Last recorded state can be stale; is_online says cloud connectivity. Do not assume every field exists.

### POST /send_command
Access headers plus Content-Type application/json.
Body `{"device_id":"<id>","command":{"power":true,"speed":4}}`. Multiple keys allowed for fans. All keys validated before any dispatch; unsupported command makes whole request fail. `all` not accepted.
Success `{"status":"Success","message":"Command sent successfully"}`. 200 means dispatched, not applied. Confirm via state after 1–2 seconds or local broadcast. 503 offline; 502 platform delivery failure. Other documented codes:400,401,403,404,429,500,501,504. Error body status Error and message string.

## Caveats

These official REST and UDP docs establish a direct implementation route without decompilation. Live LAN discovery must establish that this specific fan supports the documented protocol. No BLE protocol documentation found in this bounded official-documentation search; Bluetooth implementation remains unknown and unnecessary for initial Wi-Fi controller.
