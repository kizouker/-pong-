# Non-Functional Requirements — Multiplayer Vertical Gyro Pong

Detta dokument definierar de icke-funktionella kvalitetskraven och begränsningarna för **Multiplayer Vertical Gyro Pong**, kopplat till funktionsspecifikationen `openspec/specs/README.md` (prefix `PONG`) och `.kiro/specs/multiplayer-gyro-pong/requirements.md`.

**ID-serie:** `PONG-NFR-001` – `PONG-NFR-009`

---

## Coverage Table (ISO/IEC 25010:2023 + Constraints)

| Quality Area / Constraint | Status | Requirements / Reference |
| --- | --- | --- |
| Functional suitability | Covered | `PONG-NFR-001` (idempotent resultatlagring, deterministisk fysik) |
| Performance efficiency | Covered (partial — SLA open) | `PONG-NFR-002` (60 Hz tick), `PONG-NFR-003` (WebSocket frame & timeout) |
| Compatibility | Covered | `PONG-NFR-004` (OpenAPI 3.0.3, CORS, mobil/desktop fallback) |
| Interaction capability (usability) | Covered | `PONG-NFR-005` (zero-login start, gyro + touch fallback) |
| Reliability | Covered (uptime SLA open) | `PONG-NFR-006` (Kafka-bortfall → REST fallback, health probes) |
| Security | Covered (prod policy open) | `PONG-NFR-007` (TLS/WSS via Tailscale Funnel, valfri Gateway auth) |
| Maintainability | Covered | `PONG-NFR-008` (kontrakt-först OpenAPI, isolerad fysikmodul) |
| Flexibility (portability) | Covered | `PONG-NFR-009` (Docker Compose + Kubernetes + 60 s lokal start) |
| Safety | Not relevant | Digitalt sällskapsspel utan fysisk eller personsäkerhetsrisk |
| Cost | Open | Se Open questions (lokal drift kostar 0 kr; molnbudget ej angiven) |
| Law / GDPR | Open | Gäst-ID i `localStorage` utan e-post/personnummer; se Constraints & Open questions |
| Operations (logging, backups, deploy) | Covered (backup open) | Health endpoints (`/actuator/health`, `/q/health/*`), Kubernetes-manifest |

---

## Priorities
Ingen kund- eller PM-rankning har ännu fastställts explicit för topp 3 kvalitetsområden. Se **Open questions** för beslut och **Notes** för rekommenderad prioritering för live-demo respektive produktion.

---

## Quality Requirements

### `PONG-NFR-001` — Idempotent MatchResult recording
- **Quality area:** Functional suitability / Reliability
- **Touches:** `@PONG-REQ-008`
- **Measure (Planguage):**
  - **Scale:** Antal dubbla `MatchResult`-rader eller dubbla Elo-uppdateringar per unikt `matchId`.
  - **Meter:** Integrationstest som levererar samma `matchId` två gånger (via Kafka + `POST /api/v1/scoreboard/matches`) och kontrollerar databas och Elo.
  - **Must:** `0` dubbletter.
  - **Goal:** `0` dubbletter vid alla återleveranser (at-least-once).
  - **Source:** Arkitekturunderlag (`docs/SAD-Kubernetes.md` §3.3, `ScoreboardService.java`).

```gherkin
Feature: Idempotent match result persistence
  Scenario: Duplicate delivery of the same matchId does not double-count Elo
    Given a MatchResult for matchId "m-100" has already been recorded in scoreboard-service
    When the same MatchResult for matchId "m-100" is delivered again via Kafka or REST
    Then scoreboard-service returns the existing MatchResultResponse
    And neither player's wins, losses nor eloRating changes a second time
```

---

### `PONG-NFR-002` — Fixed 60 Hz authoritative game simulation
- **Quality area:** Performance efficiency
- **Touches:** `@PONG-REQ-006`
- **Measure (Planguage):**
  - **Scale:** Simuleringsfrekvens i Hz (ticks per sekund) i aktivt `Match`-rum.
  - **Meter:** Mätning av tidsintervall mellan utskickade `STATE_UPDATE`-meddelanden över WebSocket.
  - **Must:** Konfigurerat mål `60 Hz` (`dt = 1/60` per fysiksteg); nuvarande schemaläggare använder heltalsperiod `periodMs = 16 ms`, vilket ger ~`62.5 Hz` väggklockstakt (~`312` frames på 5 s).
  - **Goal:** Stabil realtidsuppdatering (`60–62.5 Hz`) utan påtagligt ryck vid normal demolast.
  - **Source:** Systemkrav (`README.md`, `docs/SAD-Kubernetes.md` §3.2, `GameRoom.java`).

```gherkin
Feature: 60 Hz real-time simulation
  Scenario: Active match broadcasts state updates at ~62.5 Hz wall-clock (16 ms period, dt = 1/60)
    Given two players are connected to an ACTIVE Match through api-gateway
    When the match runs for 5 seconds under normal local or cluster load
    Then game-engine-service emits approximately 312 STATE_UPDATE frames (~62.5 per second with periodMs = 16 ms and dt = 1/60)
```

---

### `PONG-NFR-003` — WebSocket payload limit and long-lived connection stability
- **Quality area:** Performance efficiency / Reliability
- **Touches:** `@PONG-REQ-004`, `@PONG-REQ-007`, `@PONG-REQ-011`
- **Measure (Planguage):**
  - **Scale:** Max WebSocket frame-storlek i byte och proxy read/send-timeout i sekunder.
  - **Meter:** Konfigurationstest mot `api-gateway` och Ingress-manifest (`k8s/`).
  - **Must:** Max frame payload `65536` bytes; Ingress WebSocket timeout `3600` sekunder.
  - **Goal:** Inga oväntade nedkopplingar under en hel match eller demosession upp till 60 minuter.
  - **Source:** `api-gateway/src/main/resources/application.yml`, `docs/SAD-Kubernetes.md` §3.2.

```gherkin
Feature: Long-lived WebSocket stability
  Scenario: Active WebSocket session survives idle waiting and full match duration
    Given a Player is connected to /ws/game/{matchId} via Ingress and api-gateway
    When the connection stays open for up to 3600 seconds with periodic PING/PONG
    Then the proxy does not terminate the WebSocket connection due to idle timeout
```

---

### `PONG-NFR-004` — Contract-first API compatibility and cross-origin access
- **Quality area:** Compatibility
- **Touches:** `@PONG-REQ-001`, `@PONG-REQ-003`, `@PONG-REQ-009`, `@PONG-REQ-010`, `@PONG-REQ-011`
- **Measure (Planguage):**
  - **Scale:** Andel publika REST-endpoints som validerar mot `shared/openapi/*.yaml` (OpenAPI 3.0.3) samt CORS-stöd.
  - **Meter:** Kontraktstest/OpenAPI-validering och preflight `OPTIONS`-anrop mot `api-gateway`.
  - **Must:** `100%` av REST-endpoints matchar OpenAPI 3.0.3-kontrakten; `OPTIONS` returnerar tillåtna CORS-headers.
  - **Goal:** `100%` automatisk kontraktstäckning i CI.
  - **Source:** `README.md`, `shared/openapi/game-engine-api.yaml`, `shared/openapi/scoreboard-api.yaml`.

```gherkin
Feature: OpenAPI contract and CORS compatibility
  Scenario: Browser client calls scoreboard rankings cross-origin
    Given api-gateway is running with global CORS configuration
    When a browser sends a cross-origin GET /api/v1/scoreboard/rankings request
    Then api-gateway returns HTTP 200 with Access-Control-Allow-Origin headers
    And the JSON body conforms to LeaderboardResponse in scoreboard-api.yaml
```

---

### `PONG-NFR-005` — Zero-login onboarding and input fallback on mobile
- **Quality area:** Interaction capability (usability)
- **Touches:** `@PONG-REQ-002`, `@PONG-REQ-005`
- **Measure (Planguage):**
  - **Scale:** Antal obligatoriska inloggningssteg före spelstart; antal alternativa styrsätt om gyroskop nekas/saknas.
  - **Meter:** Manuell och automatiserad genomgång av `/j/{matchId}` på iOS Safari, Android Chrome och desktop-webbläsare.
  - **Must:** `0` inloggningssteg; `play.html` tillhandahåller touch-drag-fallback (`SET_X`) när gyro inte är tillgängligt (backend-protokollet stödjer även knappkommandon `MOVE_LEFT`/`MOVE_RIGHT`/`STOP`).
  - **Goal:** Spelbar match inom ett tryck (**Play Now**) på mobil och desktop.
  - **Source:** `README.md`, `vision.md`.

```gherkin
Feature: Zero-login mobile play with input fallback
  Scenario: Player without gyroscope support joins via invite link
    Given a Player opens /j/{matchId} on a browser without DeviceOrientationEvent
    When the match becomes ACTIVE and the player drags across the canvas (SET_X)
    Then the player's paddle moves across the arena without any login prompt
```

---

### `PONG-NFR-006` — Resilient match reporting and Kubernetes health probes
- **Quality area:** Reliability
- **Touches:** `@PONG-REQ-008`, `@PONG-REQ-011`
- **Measure (Planguage):**
  - **Scale:** Andel slutförda matcher som når `scoreboard-service` när Kafka är nere; förekomst av liveness/readiness-probes.
  - **Meter:** Felinjektionstest (stoppa Kafka-pod/container under match) + HTTP-kontroll mot `/actuator/health`, `/q/health/ready`, `/q/health/live`.
  - **Must:** `100%` fallback till `POST /api/v1/scoreboard/matches` när Kafka är otillgänglig; alla 3 HTTP-tjänster svarar `200 UP` på sina health-endpoints.
  - **Goal:** Ingen förlorad matchstatistik vid enskilt broker-avbrott.
  - **Source:** `MatchEventProducer.java`, `docs/SAD-Kubernetes.md` §2 & §3.3.

```gherkin
Feature: Event broker resilience
  Scenario: Match result is still persisted when Kafka is unavailable
    Given Kafka is stopped or unreachable while a Match finishes
    When game-engine-service publishes the MatchResult
    Then MatchEventProducer falls back to ScoreboardClient REST POST /api/v1/scoreboard/matches
    And scoreboard-service persists the MatchResult and updates player Elo ratings
```

---

### `PONG-NFR-007` — Transport encryption and optional gateway auth
- **Quality area:** Security
- **Touches:** `@PONG-REQ-002`, `@PONG-REQ-012`
- **Measure (Planguage):**
  - **Scale:** TLS-kryptering för extern trafik (`HTTPS`/`WSS`) samt åtkomstkontroll i `GatewayAuthFilter` när `GATEWAY_AUTH_ENABLED=true`.
  - **Meter:** Kontroll av Tailscale Funnel-slutpunkt (`https://` / `wss://`) samt API-test mot `GatewayAuthFilter`.
  - **Must:** All extern mobiltrafik går över `HTTPS`/`WSS` (krävs även av mobilers gyroskop-API). När `GATEWAY_AUTH_ENABLED=true` accepteras `Authorization: Bearer <secret>` eller `?token=<secret>`, `OPTIONS`, `/actuator/**` och `GET /api/v1/scoreboard/**` släpps igenom, medan `/j/**`, `/play/**`, `/ws/game/**`, `/api/v1/matches/**` och `/api/v1/players/**` utan giltig hemlighet avvisas med `HTTP 401`, och `X-Player-Id`/`?playerId=` vidarebefordras som `X-Authenticated-Player-Id`.
  - **Goal:** Inga interna tjänsteportar (`8081`, `8082`, `9092`) exponeras direkt mot internet.
  - **Source:** `docs/SAD-Kubernetes.md` §1, `GatewayAuthFilter.java`.

```gherkin
Feature: Edge TLS and optional API protection
  Scenario: Unauthorized request is blocked while health and public scoreboard reads remain exempt
    Given api-gateway is started with GATEWAY_AUTH_ENABLED=true
    When a client calls /api/v1/matches or /j/{matchId} without Authorization Bearer or ?token=
    Then api-gateway responds with HTTP 401 Unauthorized
    And GET /api/v1/scoreboard/rankings and /actuator/health still succeed without credentials
```

---

### `PONG-NFR-008` — Isolated physics tuning module and contract-first maintainability
- **Quality area:** Maintainability
- **Touches:** `@PONG-REQ-005`, `@PONG-REQ-006`
- **Measure (Planguage):**
  - **Scale:** Antal klasser som behöver ändras för att justera gyro-kurva eller paddelspinn; enhetstesttäckning för fysikmodulen.
  - **Meter:** Kodgranskning och körning av `PongPhysicsTuningTest`.
  - **Must:** Ändring av gyro-respons eller bollspinn sker isolerat i `PongPhysicsTuning` utan att röra WebSocket- eller nätverkskod.
  - **Goal:** `100%` rad- och grentäckning på `PongPhysicsTuning` via snabba enhetstester.
  - **Source:** `README.md` (Interview Ownership Module), `PongPhysicsTuning.java`.

```gherkin
Feature: Isolated physics tuning
  Scenario: Updating gyro curve does not require networking changes
    Given a developer modifies PongPhysicsTuning.tiltToHorizontalVelocity
    When PongPhysicsTuningTest is executed
    Then the unit tests verify deadzone, clamping and symmetry without starting Spring or Kafka
```

---

### `PONG-NFR-009` — Containerized portability and fast local demo startup
- **Quality area:** Flexibility (portability)
- **Touches:** `@PONG-REQ-011`
- **Measure (Planguage):**
  - **Scale:** Uppstartstid från färdigbyggda images till spelbar demo; antal plattformar som stöds utan kodändring.
  - **Meter:** Tidtagning av `docker compose up` och `kubectl apply -f k8s/` tills alla health probes är `Ready`.
  - **Must:** Körbar i både Docker Compose och Kubernetes (`kind`/`k3s`/`minikube`) utan kodändringar.
  - **Goal:** Live-demo redo inom `60 sekunder` (`README.md`: "Live Demo in 60 Seconds").
  - **Source:** `README.md`, `docker-compose.yml`, `k8s/`.

```gherkin
Feature: Portable fast demo deployment
  Scenario: Stack starts cleanly in Kubernetes namespace pong-microservices
    Given container images are built and kubectl targets a local cluster
    When an operator applies k8s/namespace.yaml and k8s/
    Then api-gateway, game-engine-service, scoreboard-service and kafka reach Running/Ready state
```

---

## Constraints
- **Runtime:** Java 25 på JVM (Spring Cloud Gateway, Spring Boot, Quarkus).
- **Event backbone:** Apache Kafka 3.9 i KRaft-läge (utan Zookeeper) för att hålla klustret enkelt.
- **API-kontrakt:** OpenAPI 3.0.3 i `shared/openapi/`.
- **Webbläsarkrav:** iOS Safari kräver `HTTPS` + explicit användarklick för `DeviceOrientationEvent.requestPermission()`.
- **Nätverksexponering:** Endast `api-gateway` exponeras externt (via Ingress / Tailscale Funnel); övriga tjänster körs som interna `ClusterIP`-tjänster.
- **GDPR / Integritet:** Inga lösenord, e-postadresser eller personnummer lagras i nuläget; endast slumpade gäst-ID eller valfria spelarnamn (`username`/`displayName`).

## Out of Scope
- Multi-region active-active failover och geo-distribuerade spelservrar.
- DDoS-skydd i enterprise-klass och full OAuth2/OIDC-identitetshantering.
- Kryptering av historisk matchdata i vila (disk-level encryption hanteras av värdmiljön).

## Open Questions (Behöver svar från kund / PM)
1. **Max samtidiga matcher & spelare:** Hur många samtidiga `Match`-rum måste `game-engine-service` klara innan horisontell skalning (sticky sessions / Redis) krävs? *(Ansvarig: PM / Rickard)*
2. **Latenskrav (p95):** Vad är högsta acceptabla round-trip-latens (input → `STATE_UPDATE`) över mobilnät/Tailscale Funnel? *(Ansvarig: PM / Rickard)*
3. **Tillgänglighet (SLA) & datalagring:** Ska `scoreboard-service` tåla pod-omstarter i produktion (kräver extern PostgreSQL + backup-policy i stället för in-memory/ephemeral DB)? *(Ansvarig: PM / Rickard)*
4. **Prioriteringsordning (Topp 3):** Vilka 3 kvalitetsområden väger tyngst vid avvägningar (t.ex. "Reliability före Security" under live-demo, eller tvärtom)? *(Ansvarig: PM / Rickard)*
5. **Budget & molndrift:** Finns någon månadsbudget om systemet ska driftsättas publikt i molnet i stället för lokalt + Tailscale Funnel? *(Ansvarig: PM / Rickard)*
6. **Dataretention (GDPR):** Hur länge ska spelarnamn och matchhistorik sparas, och behövs en "radera min profil"-funktion om tjänsten öppnas publikt? *(Ansvarig: PM / Rickard)*

## Notes (Förslag — ej beslutade krav)
- **Förslag på prioritering för intervju/demo:** 1) *Interaction capability (zero-login, funkar direkt på mobil)*, 2) *Reliability (Kafka + REST-fallback så demon aldrig kraschar)*, 3) *Maintainability (tydlig Java 25-kod och OpenAPI-kontrakt)*.
- **Förslag på målvärden (om du vill låsa dem i nästa steg):**
  - Round-trip-latens p95: `Must <= 120 ms`, `Goal <= 50 ms` (mätt med `PING`/`PONG` över WebSocket).
  - Samtidiga matcher per `game-engine`-pod: `Must >= 20`, `Goal >= 100` (en virtuell/daemon-loop per rum).
  - Scoreboard-databas: byt från H2/ephemeral till PostgreSQL med `PersistentVolumeClaim` i Fas 3.
- **Teststrategi:**
  - Enhetstester: `PongPhysicsTuningTest`, `ScoreboardService` (Elo & idempotens).
  - Kontraktstester: OpenAPI-validering mot `game-engine-api.yaml` och `scoreboard-api.yaml`.
  - Integrationstester: Testcontainers (Kafka + Scoreboard) + WebSocket-klienttest genom `api-gateway`.
  - Lasttest: k6 eller Gatling med WebSocket-scenarier för att mäta tick-jitter och `PING`/`PONG`-latens.
