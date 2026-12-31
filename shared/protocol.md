# Protocol v1 (draft)

WebSocket over TLS, one JSON object per text message. `t` is the type.

| Direction | Message | Fields |
|---|---|---|
| phone to PC | `hello` | `v`, `deviceId`, `token` |
| phone to PC | `pair` | `v`, `deviceName`, `code` |
| PC to phone | `welcome` / `paired` / `error` | `v`, `token` or `reason` |
| phone to PC | `move` | `dx`, `dy` |
| phone to PC | `button` | `b` (`left`, `right`, `middle`), `down` |
| phone to PC | `scroll` | `dx`, `dy` |
| phone to PC | `text` | `seq`, `s` |
| phone to PC | `key` | `seq`, `k`, `mods` |
| PC to phone | `ack` | `seq` |
| both | `ping` / `pong` | `id` |

Nothing except `hello` and `pair` is accepted before authentication. The receiver limits message size and rate. Text is not replayed after a reconnect unless it was never sent.

Shared test vectors will be added in Milestone 1.
