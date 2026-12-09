# Design Tickets — Multiplayer Vertical Gyro Pong

En designticket per kravticket (`PONG-T-01`..`PONG-T-11` i [`openspec/tickets.md`](../openspec/tickets.md) / `KIRO-01`..`KIRO-11` i [`.kiro/specs/multiplayer-gyro-pong/tickets.md`](../.kiro/specs/multiplayer-gyro-pong/tickets.md)). Varje ticket anger vilka moduler som berörs och vilka **enhets-, API- och integrationstester** som krävs enligt testprincipen i [`docs/SAD.md`](./SAD.md).

---

### `DESIGN-01` — Gateway HTTP & WebSocket Routing + CORS
- **Links to:** `PONG-T-01` (`PONG-REQ-011`) · `KIRO-01` (`11.1`, `11.2`) · `PONG-NFR-003`, `PONG-NFR-004`
- **Modules (existing/verify):** `api-gateway/src/main/resources/application.yml`, `ApiGatewayApplication.java`, `k8s/api-gateway-deployment.yaml`
- **Why:** Säkerställer att all extern HTTP- och WebSocket-trafik går via port `8080` med korrekt max frame-storlek (`65536` B) och global CORS.
- **Required tests:**
  - *API test:* Preflight `OPTIONS` + `GET /api/v1/scoreboard/rankings` och `GET /api/v1/matches` mot Gateway verifierar routing och CORS-headers.
  - *Integration test:* WebSocket-handskakning genom `api-gateway` till `game-engine-service` (`/ws/game/{matchId}`).

### `DESIGN-02` — Optional Gateway Shared-Secret Filter
- **Links to:** `PONG-T-02` (`PONG-REQ-012`) · `KIRO-02` (`12.1–12.3`) · `PONG-NFR-007`
- **Modules (existing/verify):** `api-gateway/src/main/java/com/pong/gateway/filter/GatewayAuthFilter.java`
- **Why:** Möjliggör enkel aktivering av åtkomstskydd (`GATEWAY_AUTH_ENABLED=true`) med `Authorization: Bearer <secret>` eller `?token=<secret>`, undantag för `OPTIONS`, `/actuator/**` och `GET /api/v1/scoreboard/**`, blockering (`401`) av `/j/**`, `/play/**`, `/ws/game/**`, `/api/v1/matches/**` och `/api/v1/players/**` samt vidarebefordran av `X-Player-Id`/`?playerId=` som `X-Authenticated-Player-Id`.
- **Required tests:**
  - *Unit test:* `GatewayAuthFilterTest` för `enabled=false` (släpper igenom), `enabled=true` utan giltigt `Bearer`/`?token=` på `/api/v1/matches/**`, `/j/**`, `/ws/game/**` (`401`), `enabled=true` med korrekt `Authorization: Bearer <secret>` eller `?token=<secret>` (`200`) samt att `X-Player-Id`/`?playerId=` vidarebefordras som `X-Authenticated-Player-Id`.
  - *API test:* Kontroll att `OPTIONS`, `/actuator/health` och `GET /api/v1/scoreboard/rankings` förblir nåbara utan hemlighet när auth är aktiverat.

### `DESIGN-03` — Match Creation, Listing & Status API
- **Links to:** `PONG-T-03` (`PONG-REQ-001`, `PONG-REQ-003`) · `KIRO-03` (`1.1–1.3`, `3.1–3.2`) · `PONG-NFR-004`
- **Modules (existing/verify):** `MatchesController.java`, `MatchmakingService.java`, `shared/openapi/game-engine-api.yaml`
- **Why:** Exponerar kontrakt-först-API för att skapa och inspektera matchrum med validerad `winningScore` (`1–21`, default `7`).
- **Required tests:**
  - *Unit test:* `MatchmakingServiceTest` (default `winningScore=7`, unika `matchId`, uppslag av okänt ID).
  - *API test:* `MockMvc` / REST-test mot `POST /api/v1/matches` (`201`), `GET /api/v1/matches` (`200`) och `GET /api/v1/matches/unknown` (`404`) validerat mot `game-engine-api.yaml`.

### `DESIGN-04` — Zero-Login Smart Invite & Mobile Gyro PWA
- **Links to:** `PONG-T-04` (`PONG-REQ-002`) · `KIRO-04` (`2.1–2.3`) · `PONG-NFR-005`
- **Modules (existing/verify):** `InviteController.java`, `game-engine-service/src/main/resources/static/play.html`
- **Why:** Ger 1-klicksstart på mobil via `/j` och `/j/{matchId}` med gäst-ID i `localStorage`, iOS gyro-permission-knapp (`TILT`) och touch-drag-fallback (`SET_X`; `play.html` har inga UI-riktningsknappar).
- **Required tests:**
  - *API test:* `GET /j`, `GET /j/abc123`, `GET /play`, `GET /play/abc123` returnerar HTTP `200` och `play.html`.
  - *Integration / E2E check:* Manuell eller Playwright-verifiering i mobilvy att gäst-ID skapas och att touch-drag (`SET_X`) fungerar utan `DeviceOrientationEvent`.

### `DESIGN-05` — WebSocket Pairing (`BOTTOM`/`TOP`) & Match Start
- **Links to:** `PONG-T-05` (`PONG-REQ-004`) · `KIRO-05` (`4.1–4.4`) · `PONG-NFR-003`
- **Modules (existing/verify):** `PongWebSocketHandler.java`, `WebSocketConfig.java`, `GameRoom.java`
- **Why:** Kopplar spelare 1 till `BOTTOM`, spelare 2 till `TOP`, startar matchen automatiskt och avvisar tredje spelare eller anslutning till `FINISHED`-rum.
- **Required tests:**
  - *Unit test:* `GameRoomTest` verifierar `WAITING` → `ACTIVE`, sidotilldelning och avvisning av tredje spelare / färdig match.
  - *Integration test:* Två WebSocket-klienter ansluter till `/ws/game/{matchId}` och båda mottar `MATCH_START`.

### `DESIGN-06` — Gyro, Touch & Button Input with Mirrored `TOP` View
- **Links to:** `PONG-T-06` (`PONG-REQ-005`) · `KIRO-06` (`5.1–5.5`) · `PONG-NFR-008`
- **Modules (existing/refine):** `PongPhysicsTuning.java` (`// INTERVIEWEE_OWNERSHIP_TODO`), `GameRoom.java` (`handleInput`), `ClientInputMessage.java`
- **Why:** Håller all gyro- och spinnmatematik isolerad i `PongPhysicsTuning` och speglar input för `TOP`-spelaren så vänster/höger stämmer på bådas telefoner.
- **Required tests:**
  - *Unit test:* `PongPhysicsTuningTest` (strikt deadzone `(-0.05, +0.05)` / `Math.abs(tilt) < 0.05`, clamping `[-1, 1]`, symmetri, spinn) + `GameRoomInputTest` (spegling av `TILT`/`SET_X`/`MOVE_LEFT` för `TOP`, clamping inom `[0.12, 0.88]`).

### `DESIGN-07` — 60 Hz Server Physics, Spin, Scoring & `GAME_OVER`
- **Links to:** `PONG-T-07` (`PONG-REQ-006`) · `KIRO-07` (`6.1–6.5`) · `PONG-NFR-002`
- **Modules (existing/verify):** `GameRoom.java` (`tick`, `finishMatch`), `GameStateMessage.java`
- **Why:** Auktoritativ 60 Hz-fysik med väggstuds, 5% fartökning vid paddelträff (max `1.30`), poängräkning och exakt-en-gångs-rapportering vid `GAME_OVER`.
- **Required tests:**
  - *Unit test:* Deterministiska tick-tester för väggstuds, paddelträff + spinn, mål vid `y < 0` / `y > 1`, och `GAME_OVER` vid `winningScore` med verifiering att `onMatchFinished` anropas exakt 1 gång.
  - *Performance check:* Verifiera att ~62.5 `STATE_UPDATE`/s (`periodMs = 16 ms`, ~312 frames på 5 s) sänds under aktiv match med fysiksteg `dt = 1/60`.

### `DESIGN-08` — Keep-Alive `PING`/`PONG` & Disconnect Handling
- **Links to:** `PONG-T-08` (`PONG-REQ-007`) · `KIRO-08` (`7.1–7.3`) · `PONG-NFR-003`
- **Modules (existing/verify):** `GameRoom.java` (`handleInput` PING, `handleDisconnect`), `PongWebSocketHandler.java`
- **Why:** Håller långlivade WebSocket-sessioner friska och förhindrar hängda matcher om en mobil tappar täckning.
- **Required tests:**
  - *Unit test:* `PING` ger `PONG` till avsändaren; disconnect i `ACTIVE` skickar `OPPONENT_DISCONNECTED` + `GAME_OVER` och rapporterar vinst; disconnect i `WAITING` stänger rummet utan resultatrapportering.
  - *Integration test:* Stäng en WebSocket-session mitt i match och verifiera att kvarvarande klient får `GAME_OVER`.

### `DESIGN-09` — Kafka `pong.match-completed`, REST Fallback & Idempotent Persistence
- **Links to:** `PONG-T-09` (`PONG-REQ-008`) · `KIRO-09` (`8.1–8.5`) · `PONG-NFR-001`, `PONG-NFR-006`
- **Modules (existing/verify):** `MatchEventProducer.java`, `ScoreboardClient.java`, `MatchCompletedConsumer.java`, `ScoreboardService.java`
- **Why:** Frikopplar spelmotorn från topplistan via Kafka, behåller hög tillförlitlighet via REST-fallback och skyddar mot dubbelräkning via idempotens på `matchId`.
- **Required tests:**
  - *Unit test:* `ScoreboardServiceTest` (Elo K=32-beräkning, dubblett-`matchId` ändrar inte Elo/vinster, ogiltig `winnerId` kastar `IllegalArgumentException`).
  - *Integration test (gränssnitt mellan tjänster):* 1) Publicera till Kafka → `MatchCompletedConsumer` sparar resultat; 2) Simulera Kafka-fel → `MatchEventProducer` faller tillbaka till `ScoreboardClient` REST.

### `DESIGN-10` — Player Profiles & Automatic Guest Creation
- **Links to:** `PONG-T-10` (`PONG-REQ-009`) · `KIRO-10` (`9.1–9.4`) · `PONG-NFR-004`
- **Modules (existing/verify):** `PlayersResource.java`, `ScoreboardService.java`, `PlayerEntity.java`, `GlobalExceptionMapper.java`
- **Why:** Stödjer både registrerade profiler och automatiskt skapade gästprofiler utan att tvinga användare att logga in.
- **Required tests:**
  - *Unit test:* Upsert av befintlig spelare på `playerId`/`username` samt auto-skapande av gästprofil i `getOrCreatePlayer`.
  - *API test:* `POST /api/v1/players` (`201` och `400` vid ogiltigt `username`) samt `GET /api/v1/players/{id}` (`200` och `404` med `ErrorResponse`).

### `DESIGN-11` — Global Elo Leaderboard & Recent Matches
- **Links to:** `PONG-T-11` (`PONG-REQ-010`) · `KIRO-11` (`10.1`, `10.2`) · `PONG-NFR-004`
- **Modules (existing/verify):** `ScoreboardResource.java`, `ScoreboardService.java`, `PlayerEntity.java`, `MatchResultEntity.java`
- **Why:** Visar rankad topplista med `winRate` (4 decimaler) och `eloRating` samt senaste matcher med säkra gränser (`limit` 1–100).
- **Required tests:**
  - *Unit test:* Sortering efter `eloRating` fallande, beräkning av `winRate` (inkl. 0 matcher = `0.0`), clamping av `limit` (`<1` → `1`, `>100` → `100`).
  - *API test:* `GET /api/v1/scoreboard/rankings?limit=10` och `GET /api/v1/scoreboard/matches?limit=5` validerat mot `shared/openapi/scoreboard-api.yaml`.
