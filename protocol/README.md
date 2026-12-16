## Protocol (both sides, verbatim)

```
Service          6E1A0001-7A6B-4C8E-9F3B-57A1B2C3D4E5
  control        6E1A0002-7A6B-4C8E-9F3B-57A1B2C3D4E5   write with response, iPhone → watch
  events         6E1A0003-7A6B-4C8E-9F3B-57A1B2C3D4E5   notify, watch → iPhone
  l2capPsm       6E1A0004-7A6B-4C8E-9F3B-57A1B2C3D4E5   read, uint16 LE PSM

Frame            type u8 | length u32 LE | payload[length]
                 GATT: a frame is split into ≤ (MTU-3)-byte chunks and reassembled by length.
```

| Type | Name | Dir | Payload (JSON unless noted) |
|---|---|---|---|
| 0x01 | HELLO | W→P | `{"v":1,"battery":83}` |
| 0x02 | HEALTH_AVAILABLE | W→P | `{"upTo":1234}` |
| 0x03 | HEALTH_REQUEST | P→W | `{"after":1200,"max":50}` |
| 0x04 | HEALTH_BATCH | W→P | `{"samples":[{"id":1201,"type":"steps","start":1797400000000,"end":1797400060000,"value":42.0}],"last":1250}` |
| 0x05 | HEALTH_ACK | P→W | `{"upTo":1250}` |
| 0x10 | CAMERA_CMD | W→P | `{"cmd":"open"\|"shutter"\|"flip"\|"timer"\|"close"}` |
| 0x11 | CAMERA_STATE | P→W | `{"ready":true,"front":false,"timer":false}` |
| 0x12 | CAMERA_SHOT | P→W | `{"ok":true}` |
| 0x13 | PREVIEW_JPEG | P→W (L2CAP) | raw JPEG bytes |
| 0x20 | FILES_LIST_REQ | P→W | `{"page":0}` |
| 0x21 | FILES_LIST | W→P | `{"items":[{"id":"ms:42","name":"a.jpg","size":12345,"mime":"image/jpeg","date":1797400000000}],"next":1}` (`next` null at end) |
| 0x22 | FILE_GET | P→W | `{"id":"ms:42","offset":0}` |
| 0x23 | FILE_PUT_BEGIN | P→W | `{"name":"b.jpg","size":5000,"mime":"image/jpeg","offset":0}` |
| 0x24 | FILE_DELETE | P→W | `{"id":"ms:42"}` |
| 0x25 | FILE_RESULT | both | `{"id":"ms:42","ok":true,"error":null}` |
| 0x26 | FILE_CHUNK | both (L2CAP) | raw: `offset u64 LE` + data (≤ 16 KiB) |
| 0x27 | FILE_END | both (L2CAP) | `{"id":"ms:42","sha256":"<hex>"}` |
| 0x30 | FIND_PHONE | W→P | `{}` |
| 0x31 | FIND_WATCH | both | `{"on":true}`; the watch sends `{"on":false}` when dismissed |
| 0x32 | PHONE_BATTERY | P→W | `{"level":57,"charging":false}` |

Shared fixtures live in `protocol/fixtures/` as hex text files; both test suites load them.


JSON payloads use compact encoding with sorted keys. Fixtures are space-separated hex of whole frames.

File transfer details:
- FILE_RESULT replying to FILE_PUT_BEGIN has `"id":"put"` and `"received":<bytes>`; the sender resumes from `received` by re-sending FILE_PUT_BEGIN with the same name/size and `offset` > 0.
- FILE_END's `sha256` covers the whole file, also when a download resumed from an offset.
- Delete works for the app's own files and media created by WristBridge; other media returns ok:false with an error.

CAMERA_* and PREVIEW_JPEG (0x10–0x13) are reserved and unused: the camera remote is a Bluetooth HID "Volume Up" shutter for the iPhone Camera app, not part of this protocol.

Settings (0x40–0x42):
| 0x40 | SETTINGS_GET | P→W | `{}` |
| 0x41 | SETTINGS | W→P | `{"vibrate":true,"muted":[...],"apps":{"id":"name"},"healthIntervalMin":15,"accent":"lavender"}` |
| 0x42 | SETTINGS_SET | P→W | subset of `vibrate`, `muted`, `healthIntervalMin` (15/30/60), `accent` (blurple/lavender/peach/mint) |
