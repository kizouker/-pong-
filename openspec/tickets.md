# OpenSpec Tickets — Multiplayer Vertical Gyro Pong (`PONG`)

En ticket per krav eller tätt sammanhängande kravpar, dimensionerade för ett arbetspass vardera.

| Ticket | Title | REQ IDs | Priority | Depends on |
| --- | --- | --- | --- | --- |
| `PONG-T-01` | Gateway HTTP & WebSocket routing med CORS | `PONG-REQ-011` | Must | — |
| `PONG-T-02` | Valfri delad-hemlighet-autentisering i Gateway | `PONG-REQ-012` | Should | `PONG-T-01` |
| `PONG-T-03` | Matchskapande, listning och status-API | `PONG-REQ-001`, `PONG-REQ-003` | Must | `PONG-T-01` |
| `PONG-T-04` | Zero-login smart inbjudningslänk & mobil-PWA | `PONG-REQ-002` | Must | `PONG-T-03` |
| `PONG-T-05` | WebSocket-parkoppling (`BOTTOM`/`TOP`) och matchstart | `PONG-REQ-004` | Must | `PONG-T-03` |
| `PONG-T-06` | Gyro-, touch- och knappstyrning med speglad `TOP`-vy | `PONG-REQ-005` | Must | `PONG-T-05` |
| `PONG-T-07` | 60 Hz serverfysik, bollspinn, poäng och `GAME_OVER` | `PONG-REQ-006` | Must | `PONG-T-06` |
| `PONG-T-08` | Keep-alive `PING`/`PONG` och frånkopplingshantering | `PONG-REQ-007` | Must | `PONG-T-05` |
| `PONG-T-09` | Kafka `pong.match-completed` + REST-fallback & idempotent lagring | `PONG-REQ-008` | Must | `PONG-T-07` |
| `PONG-T-10` | Spelarprofiler (`POST /api/v1/players`, `GET /api/v1/players/{id}`) | `PONG-REQ-009` | Should | `PONG-T-01` |
| `PONG-T-11` | Global Elo-topplista och senaste matcher | `PONG-REQ-010` | Must | `PONG-T-09`, `PONG-T-10` |

## Ticket details

### `PONG-T-01` — Gateway HTTP & WebSocket routing med CORS
- **REQ IDs:** `PONG-REQ-011`
- **Description:** Konfigurera API Gateway att routa HTTP-API:er, inbjudningslänkar och full-duplex WebSockets till `game-engine-service` och `scoreboard-service` med global CORS.
- **Acceptance:** Scenarier i `openspec/specs/gateway-and-exposure/spec.md` (`PONG-REQ-011`).

### `PONG-T-02` — Valfri delad-hemlighet-autentisering i Gateway
- **REQ IDs:** `PONG-REQ-012`
- **Description:** Implementera och verifiera `GatewayAuthFilter` (`GATEWAY_AUTH_ENABLED`, default `false`) med `Authorization: Bearer <secret>` / `?token=<secret>`, undantag för `OPTIONS`, `/actuator/**` och `GET /api/v1/scoreboard/**`, blockering (`401`) av `/j/**`, `/play/**`, `/ws/game/**`, `/api/v1/matches/**` och `/api/v1/players/**` samt vidarebefordran av `X-Player-Id`/`?playerId=` som `X-Authenticated-Player-Id`.
- **Acceptance:** Scenarier i `openspec/specs/gateway-and-exposure/spec.md` (`PONG-REQ-012`).

### `PONG-T-03` — Matchskapande, listning och status-API
- **REQ IDs:** `PONG-REQ-001`, `PONG-REQ-003`
- **Description:** Exponera `POST /api/v1/matches` (skapar rum med `player1Id: null` tills WebSocket-anslutning), `GET /api/v1/matches` (returnerar alla rum i minnet inkl. `FINISHED`) och `GET /api/v1/matches/{matchId}` med REST `MatchSummary` (`leftScore`/`rightScore`) enligt `shared/openapi/game-engine-api.yaml`.
- **Acceptance:** Scenarier i `openspec/specs/matchmaking-and-invite/spec.md` (`PONG-REQ-001`, `PONG-REQ-003`).

### `PONG-T-04` — Zero-login smart inbjudningslänk & mobil-PWA
- **REQ IDs:** `PONG-REQ-002`
- **Description:** Servera `play.html` på `/j`, `/j/{matchId}`, `/play` och `/play/{matchId}` med gäst-ID i `localStorage` och gyro-aktivering.
- **Acceptance:** Scenarier i `openspec/specs/matchmaking-and-invite/spec.md` (`PONG-REQ-002`).

### `PONG-T-05` — WebSocket-parkoppling (`BOTTOM`/`TOP`) och matchstart
- **REQ IDs:** `PONG-REQ-004`
- **Description:** Hantera anslutning för spelare 1 (`BOTTOM`), spelare 2 (`TOP`), automatisk matchstart samt avvisning av tredje spelare.
- **Acceptance:** Scenarier i `openspec/specs/realtime-gameplay/spec.md` (`PONG-REQ-004`).

### `PONG-T-06` — Gyro-, touch- och knappstyrning med speglad `TOP`-vy
- **REQ IDs:** `PONG-REQ-005`
- **Description:** Översätt `TILT` och `SET_X` (från `play.html`) samt `MOVE_LEFT`, `MOVE_RIGHT`, `STOP` (backend-stöd i `GameRoom`) till paddelrörelse med strikt deadzone `(-0.05, +0.05)`, icke-linjär kurva (`PongPhysicsTuning`) och spegling för `TOP`.
- **Acceptance:** Scenarier i `openspec/specs/realtime-gameplay/spec.md` (`PONG-REQ-005`).

### `PONG-T-07` — 60 Hz serverfysik, bollspinn, poäng och `GAME_OVER`
- **REQ IDs:** `PONG-REQ-006`
- **Description:** Kör 60 Hz fysikloop med väggstuds, paddelträff + spinn, poängräkning och `GAME_OVER` när `winningScore` nås.
- **Acceptance:** Scenarier i `openspec/specs/realtime-gameplay/spec.md` (`PONG-REQ-006`).

### `PONG-T-08` — Keep-alive `PING`/`PONG` och frånkopplingshantering
- **REQ IDs:** `PONG-REQ-007`
- **Description:** Besvara `PING` med `PONG` och avsluta aktiv match med vinst till kvarvarande spelare om motståndaren tappar anslutningen.
- **Acceptance:** Scenarier i `openspec/specs/realtime-gameplay/spec.md` (`PONG-REQ-007`).

### `PONG-T-09` — Kafka `pong.match-completed` + REST-fallback & idempotent lagring
- **REQ IDs:** `PONG-REQ-008`
- **Description:** Publicera matchresultat till Kafka (key = `matchId`), falla tillbaka på REST (`POST /api/v1/scoreboard/matches`, returnerar HTTP `201` även vid idempotent replay) vid fel och spara resultat + Elo-uppdatering (K=32) idempotent i Scoreboard.
- **Acceptance:** Scenarier i `openspec/specs/scoreboard-and-elo/spec.md` (`PONG-REQ-008`).

### `PONG-T-10` — Spelarprofiler (`POST /api/v1/players`, `GET /api/v1/players/{id}`)
- **REQ IDs:** `PONG-REQ-009`
- **Description:** Implementera registrering/upsert och uppslag av spelarprofiler samt automatisk gästprofil vid matchslut.
- **Acceptance:** Scenarier i `openspec/specs/scoreboard-and-elo/spec.md` (`PONG-REQ-009`).

### `PONG-T-11` — Global Elo-topplista och senaste matcher
- **REQ IDs:** `PONG-REQ-010`
- **Description:** Exponera rankad topplista med `winRate` och `eloRating` samt historik över senast avslutade matcher med `limit` (1–100).
- **Acceptance:** Scenarier i `openspec/specs/scoreboard-and-elo/spec.md` (`PONG-REQ-010`).
