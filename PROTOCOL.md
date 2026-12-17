# Vyom <-> Vyom+ protocol

All requests carry header `X-Vyom-Key: <token from the QR>`. A missing or old key gets **404** (that is how VYOM
answers, so Vyom+ shows "code rejected" on 404 from `/s`).

## Existing (VYOM as-is)
- `GET /s` -> `{"ok":true,"service":<bool Vyom Input on>,"api":<int>}`
- `POST /e` body `{"t":...}` -> `{"ok":true}` or `{"ok":false,"msg":"..."}`

| t | fields | meaning |
|---|---|---|
| move | dx, dy | move cursor |
| tap / long | - | click / long press at cursor |
| scroll | dy | swipe at cursor |
| dragStart / dragEnd | - | drag from cursor position at start to now |
| text | s | insert into focused field |
| key | k = backspace, enter, up, down, left, right, ok | key |
| global | a = back, home, recents, notifications, power, lock, screenshot | system action |
| combo | c = copy, paste, cut, all | clipboard / select |
| vyom | a = spotlight, terminal | open VYOM feature |
| vol | d = up, down, mute | media volume |

## Added by docs/vyom-events.patch (optional)
`GET /events` -> `text/event-stream`, one `data: <json>` per event, `: ka` keep-alive every 15 s:
- `{"type":"status","service":true|false}`
- `{"type":"activity","text":"Phone: tap"}`
- `{"type":"notify","title":"...","text":"..."}` (becomes a phone notification)

Apply on a VYOM checkout: `git apply docs/vyom-events.patch` (or `patch -p1 < docs/vyom-events.patch`).
