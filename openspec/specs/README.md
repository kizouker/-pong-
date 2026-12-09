# Pong Microservices — OpenSpec Functional Requirements

**Mode:** Mode B (existing requirements broken down from `README.md`, `Microservices.puml`, `shared/openapi/game-engine-api.yaml`, `shared/openapi/scoreboard-api.yaml`, `docs/SAD-Kubernetes.md` och `vision.md`)  
**Product Prefix:** `PONG`

Multiplayer Vertical Gyro Pong är ett realtidsspel för två spelare på mobil (eller webbläsare) där `play.html` låter spelaren styra sin paddel med gyroskop (`TILT`) eller touch-drag (`SET_X`), medan backend-protokollet i `GameRoom` även stödjer knappstyrning (`MOVE_LEFT`, `MOVE_RIGHT`, `STOP`) och `PING`. Systemet riktar sig till spelare som vill starta en match direkt via en länk utan inloggning, samt till utvecklare/intervjuare som vill inspektera en polyglot Java 25-mikrotjänstarkitektur.

## Core model
- **Player**: En deltagare identifierad av ett `playerId` (automatiskt gäst-ID eller registrerat `username`), med `displayName`, `wins`, `losses` och `eloRating`.
- **Match**: Ett spelrum identifierat av ett unikt `matchId` med status (`WAITING`, `ACTIVE`, `FINISHED`), två spelare (`BOTTOM` och `TOP`), poängställning och målpoäng (`winningScore`, 1–21, standard 7). Observera namngivningen: REST `MatchSummary` använder `leftScore`/`rightScore`, medan WebSocket `GameStateMessage` använder `bottomScore`/`topScore`.
- **GameState**: En ögonblicksbild av pågående match med bollposition/hastighet (`ballX`, `ballY`, `ballVx`, `ballVy`), båda paddlarnas X-positioner, poäng och eventuell vinnare i normaliserade koordinater (`0.0..1.0`).
- **PlayerInput**: En styrkommando-händelse från en spelare (`TILT`, `MOVE_LEFT`, `MOVE_RIGHT`, `STOP`, `SET_X` eller `PING`).
- **MatchResult**: Ett slutfört matchresultat (`matchId`, båda spelarnas ID och poäng, `winnerId`, `durationSeconds`, `finishedAt`) som sparas idempotent och uppdaterar topplistan.
- **Leaderboard**: En rankad lista av spelare sorterad efter Elo-rating med vinstprocent (`winRate`) och genereringstidpunkt.

## Capabilities
1. [Matchmaking & Zero-Login Invite](./matchmaking-and-invite/spec.md) — Skapa matcher, auto-matchmaking, smarta inbjudningslänkar (`/j`, `/j/{matchId}`) och matchstatus-API.
2. [Real-Time Vertical Gyro Gameplay](./realtime-gameplay/spec.md) — Full-duplex WebSocket-spel, 60 Hz normaliserad fysik, gyro/touch-input, mål, vinst och frånkoppling.
3. [Scoreboard, Profiles & Elo](./scoreboard-and-elo/spec.md) — Asynkron och REST-baserad resultatregistrering, idempotens, spelarprofiler, Elo-beräkning och topplista.
4. [Gateway Routing & Exposure](./gateway-and-exposure/spec.md) — En enda ingångspunkt för HTTP/WebSocket, CORS och valfri delad hemlighet för autentisering.

## Walking skeleton slice
Följande krav behövs för den minsta körbara end-to-end-versionen (enligt `vision.md`):
- `PONG-REQ-001`, `PONG-REQ-002`, `PONG-REQ-004`, `PONG-REQ-005`, `PONG-REQ-006`, `PONG-REQ-007`, `PONG-REQ-008`, `PONG-REQ-010`, `PONG-REQ-011`.

## Out of scope
- **Användarkonton / OAuth2 / lösenord**: Medvetet utelämnat för zero-login-upplevelsen (`README.md`, `vision.md`).
- **Åskådarläge (Spectator mode)**: Inte beskrivet i nuvarande API eller `Microservices.puml` (framtida fas i `vision.md`).
- **Återanslutning mitt i match vid tappat nät**: Nuvarande beteende avslutar matchen vid frånkoppling (`GameRoom.handleDisconnect`).
- **Horisontell skalning av aktivt matchtillstånd (Redis)**: Dokumenterat som framtida utbyggnad i `docs/SAD-Kubernetes.md`.

## Open questions
- **Behöver input från kund/PM (icke-funktionella krav)**: Exakta mål för p95-latens, antal samtidiga matcher, tillgänglighet (SLA) och budget saknas i underlaget — hanteras i `docs/non-functional-requirements.md`.
- **Matchmaking-kö vs. direktlänk**: `Microservices.puml` beskriver `joinQueue()` medan `game-engine-api.yaml` exponerar `POST /api/v1/matches` och `InviteController` exponerar `/j` (auto-matchmaking) och `/j/{matchId}`. Behövs ett explicit REST-endpoint för att joina kö, eller räcker `/j` + WebSocket?
- **Autentisering i produktion**: `GatewayAuthFilter` stödjer valfri `GATEWAY_AUTH_ENABLED=true` med delad hemlighet (`Authorization: Bearer <secret>` eller `?token=<secret>`). I nuvarande implementation släpps endast `OPTIONS`, `/actuator/**` och `GET /api/v1/scoreboard/**` förbi, medan `/j/**`, `/play/**`, `/ws/game/**`, `/api/v1/matches/**` och `/api/v1/players/**` blockeras. Ska gästlänkar (`/j/**`) undantas i framtiden om auth slås på?

## Notes
- **Byggordning (förslag)**: 1) Gateway routing (`PONG-REQ-011`) → 2) Matchmaking & Invite (`PONG-REQ-001..003`) → 3) Gameplay (`PONG-REQ-004..007`) → 4) Scoreboard & Elo (`PONG-REQ-008..010`).
- **Risk**: iOS Safari kräver explicit användarklick över HTTPS för `DeviceOrientationEvent.requestPermission()`; touch-drag (`SET_X`) i `play.html` måste alltid fungera som fallback (och backend stödjer även `MOVE_LEFT`/`MOVE_RIGHT`/`STOP`).

## Traceability table

| REQ ID | User Story | Source |
| --- | --- | --- |
| `PONG-REQ-001` | `PONG-US-001` | `shared/openapi/game-engine-api.yaml` (`POST /api/v1/matches`, `GET /api/v1/matches`), `Microservices.puml` |
| `PONG-REQ-002` | `PONG-US-002` | `README.md` (Smart invite `/j/{matchId}`, `/j`), `docs/SAD-Kubernetes.md` §3.1 |
| `PONG-REQ-003` | `PONG-US-001` | `shared/openapi/game-engine-api.yaml` (`GET /api/v1/matches/{matchId}`) |
| `PONG-REQ-004` | `PONG-US-003` | `Microservices.puml` (Starta match), `docs/SAD-Kubernetes.md` §3.2 |
| `PONG-REQ-005` | `PONG-US-003` | `README.md` (Vertical Gyro Pong, `PongPhysicsTuning`), `GameRoom.java` |
| `PONG-REQ-006` | `PONG-US-003` | `Microservices.puml` (Spel pågår, Match slut), `GameRoom.java` |
| `PONG-REQ-007` | `PONG-US-004` | `GameRoom.java` (`handleDisconnect`, `PING`/`PONG`) |
| `PONG-REQ-008` | `PONG-US-005` | `Microservices.puml` (`postResult`), `docs/SAD-Kubernetes.md` §3.3, `scoreboard-api.yaml` (`POST /api/v1/scoreboard/matches`) |
| `PONG-REQ-009` | `PONG-US-006` | `shared/openapi/scoreboard-api.yaml` (`POST /api/v1/players`, `GET /api/v1/players/{playerId}`) |
| `PONG-REQ-010` | `PONG-US-006` | `shared/openapi/scoreboard-api.yaml` (`GET /api/v1/scoreboard/rankings`, `GET /api/v1/scoreboard/matches`) |
| `PONG-REQ-011` | `PONG-US-007` | `README.md` (API Gateway), `api-gateway/src/main/resources/application.yml` |
| `PONG-REQ-012` | `PONG-US-007` | `api-gateway/src/main/java/com/pong/gateway/filter/GatewayAuthFilter.java`, `application.yml` |

## Earlier work
- `Microservices.puml` — Ursprungligt sekvensdiagram (Matchmaking, Game Session, Scoreboard).
- `docs/SAD-Kubernetes.md` — Kubernetes-topologi och trafikmönster från `pong-microservices/main`.
- `vision.md` — Vision, roadmap och walking skeleton.
