# Protocol v1 (draft)

WebSocket over TLS, one JSON object per text message. `t` is the type.

| Direction | Message | Fields |
|---|---|---|
| phone to PC | `hello` | `v`, `deviceId`, `token` |
| phone to PC | `pair` | `v`, `deviceName`, `code` |
| PC to phone | `welcome` / `paired` / `error` | `v`, `deviceId` + `token`, or `reason` |
| phone to PC | `move` | `dx`, `dy` |
| phone to PC | `button` | `b` (`left`, `right`, `middle`), `down` |
| phone to PC | `scroll` | `dx`, `dy` |
| phone to PC | `text` | `seq`, `s` |
| phone to PC | `key` | `seq`, `k`, `mods` |
| both | `ping` / `pong` | `id` |

Nothing except `hello` and `pair` is accepted before authentication. The receiver limits message size and rate. Text is not replayed after a reconnect. The receiver answers `ping` with `pong`; `ack` is not implemented yet.

`move` and `scroll` deltas are integers from -10000 to 10000. Scroll uses wheel units (120 = one notch); positive `dy` is up, positive `dx` is right. Shared test vectors: `test-vectors.json`.

`text.s` is 1 to 1000 UTF-16 units; the only control characters allowed are tab and line breaks, which are pressed as Tab and Enter. `key.k`: `enter backspace tab escape delete left right up down home end a c v x z`. `key.mods`: `ctrl`, `shift`. Letters require `ctrl`.

Microphone: after authentication the phone may send binary frames of 48 kHz 16-bit mono PCM (20 ms each). `{"t":"mic","on":false}` closes playback.
