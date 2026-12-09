# Software Architecture Document (SAD) — Multiplayer Vertical Gyro Pong

**Metod:** [arc42](https://arc42.org/overview) · **Diagram:** [C4-modellen](https://c4model.com/) i [Mermaid](https://mermaid.js.org/)  
**Relaterade dokument:** [`vision.md`](../vision.md) · [`openspec/specs/README.md`](../openspec/specs/README.md) · [`.kiro/specs/multiplayer-gyro-pong/requirements.md`](../.kiro/specs/multiplayer-gyro-pong/requirements.md) · [`docs/non-functional-requirements.md`](./non-functional-requirements.md) · [`docs/SAD-Kubernetes.md`](./SAD-Kubernetes.md) · [`Microservices.puml`](../Microservices.puml)

> **Notering om antaganden:** Där kund/PM-siffror ännu är öppna i `docs/non-functional-requirements.md` är arkitekturvalen märkta **`Assumption`** så att de enkelt kan justeras innan produktionsdrift.

---

## 1. Introduction & Goals

**Vad systemet är:** Multiplayer Vertical Gyro Pong är ett realtidsspel för två spelare på mobil (eller webbläsare) där mobil-PWA:n (`play.html`) låter spelarna styra sin paddel med gyroskop (`TILT`) eller touch-drag (`SET_X`) utan inloggning eller app-installation (backend-protokollet stödjer även knappkommandon `MOVE_LEFT`/`MOVE_RIGHT`/`STOP`).  
**Vem som använder det:** Spelare som bjuder in en vän via en länk (`/j/{matchId}` eller `/j`) samt utvecklare/intervjuare som vill se en polyglot Java 25-mikrotjänstarkitektur i praktiken.  
**Varför det finns:** För att förena en omedelbar mobil spelupplevelse med produktionslik arkitektur: en enda ingångspunkt (*API Gateway*), auktoritativ 60 Hz realtidssimulering (*WebSockets*), händelsedriven frikoppling (*Event-Driven Architecture* via Kafka) och kontrakt-först-API:er (*Contract-First OpenAPI*).

### Kvalitetsmål (från NFR & Vision)
1. **Zero-login & direkt spelbarhet (`PONG-NFR-005`):** Ingen inloggning; en tryckning på mobilen med touch-drag-fallback (`SET_X` i `play.html`; backend stödjer även `MOVE_LEFT`/`MOVE_RIGHT`/`STOP`) om gyroskop nekas.
2. **Stabil realtidsfysik (`PONG-NFR-002`, `PONG-NFR-003`):** 60 Hz auktoritativ serverloop, långlivade WebSocket-sessioner (`3600 s` timeout).
3. **Tillförlitlig resultatlagring (`PONG-NFR-001`, `PONG-NFR-006`):** Idempotent hantering per `matchId` och automatisk REST-fallback om Kafka är nere.
4. **Underhållbarhet & portabilitet (`PONG-NFR-004`, `PONG-NFR-008`, `PONG-NFR-009`):** Isolerad fysikmodul (`PongPhysicsTuning`), OpenAPI 3.0.3-kontrakt och körbar både i Docker Compose och Kubernetes.

---

## 2. Architecture Constraints

| Typ | Begränsning | Källa |
| --- | --- | --- |
| Teknisk | **Java 25** på JVM (Spring Cloud Gateway, Spring Boot, Quarkus) | `README.md` |
| Teknisk | **Apache Kafka 3.9 i KRaft-läge** (utan Zookeeper) | `docs/SAD-Kubernetes.md` |
| Teknisk | **Kontrakt-först OpenAPI 3.0.3** (`shared/openapi/*.yaml`) | `README.md` |
| Plattform | **HTTPS / WSS krävs** av iOS Safari för `DeviceOrientationEvent` | `vision.md`, `PONG-NFR-007` |
| Säkerhet | Endast `api-gateway` exponeras externt; interna tjänster använder `ClusterIP` | `docs/SAD-Kubernetes.md` |
| **`Assumption`** | Enstaka nod / `replicas: 1` för `game-engine-service` och Kafka i Fas 1–2 (demo och utveckling) | `docs/SAD-Kubernetes.md` §4 |

---

## 3. System Scope & Context (C4 — Context View)

En enkel översikt över systemets yttergräns (*System Context*): vilka som pratar med systemet och vilka yttre system som omger det.

```mermaid
flowchart LR
    P1["Spelare 1<br/>(Mobil PWA / Webbläsare)"]
    P2["Spelare 2<br/>(Inbjudningslänk /j/matchId)"]
    OP["Operatör / Utvecklare<br/>(kubectl / Docker / Tailscale)"]

    SYS["Multiplayer Vertical Gyro Pong<br/>(Mikrotjänstsystem i Kubernetes)"]
    TS["Tailscale Funnel<br/>(Yttre TLS-terminering & publik .ts.net-URL)"]

    P1 -->|"HTTPS / WSS (Gyro, Touch, REST)"| TS
    P2 -->|"HTTPS / WSS (Gyro, Touch, REST)"| TS
    TS -->|"HTTP / WS till Ingress"| SYS
    OP -->|"Deploy, loggar, health checks"| SYS
```

---

## 4. Solution Strategy

Så här uppfyller designen både funktionskraven (`PONG-REQ-001`..`012`) och kvalitetskraven (`PONG-NFR-001`..`009`):

- **En enda ingångspunkt (*API Gateway pattern*):** `api-gateway` (Spring Cloud Gateway) tar emot all yttre HTTP- och WebSocket-trafik på port `8080`, lägger på global CORS och valfri delad-hemlighet-kontroll (`GatewayAuthFilter`), och döljer interna portar.
- **Auktoritativ serverfysik (*Server-Authoritative Game Loop*):** `game-engine-service` (Spring Boot) äger sanningen för boll, paddlar och poäng i normaliserade koordinater (`0.0..1.0`) i 60 Hz (`GameRoom`), så klienter inte kan fuska och olika skärmstorlekar fungerar identiskt.
- **Händelsedriven frikoppling (*Event-Driven Architecture / Publish-Subscribe*) med säkerhetsnät (*Fallback pattern*):** När en match slutar publicerar `MatchEventProducer` ett JSON-event till Kafka-topic `pong.match-completed` med `matchId` som partitioneringsnyckel. Om Kafka är avstängt eller oåtkomligt faller producenten automatiskt tillbaka på `ScoreboardClient` (HTTP REST `POST /api/v1/scoreboard/matches`).
- **Idempotent konsument (*Idempotent Receiver*):** `ScoreboardService` (Quarkus + Hibernate Panache) kontrollerar alltid `MatchResultEntity.findByMatchId(matchId)` innan vinst/förlust och Elo (K=32) uppdateras — alltså kan samma matchresultat levereras flera gånger utan dubbelräkning.
- **Isolerad fysikmodul (*Separation of Concerns*):** All gyro-kurva och spinnmatematik ligger i `PongPhysicsTuning` utan beroende till WebSockets eller Spring.

---

## 5. Building Block View (C4 — Container & Component View)

### 5.1 Container View (Tjänster & datalager)

```mermaid
flowchart TB
    subgraph Client["Klienter"]
        PWA["play.html<br/>(Mobil PWA: Canvas + Gyro + Touch)"]
    end

    subgraph System["pong-microservices (Kubernetes / Docker Compose)"]
        GW["api-gateway (:8080)<br/>Spring Cloud Gateway (Netty)"]
        GE["game-engine-service (:8081)<br/>Spring Boot + WebSockets + Kafka Producer"]
        SB["scoreboard-service (:8082)<br/>Quarkus + JAX-RS + Panache + Kafka Consumer"]
        KF["kafka (:9092)<br/>Apache Kafka 3.9 (KRaft)"]
        DB[("Scoreboard DB<br/>JPA / Panache<br/>(Assumption: H2 i demo, PostgreSQL i prod)")]
    end

    PWA -->|"HTTPS / WSS"| GW
    GW -->|"HTTP /j/**, /api/v1/matches/**<br/>WSS /ws/game/**"| GE
    GW -->|"HTTP /api/v1/scoreboard/**, /api/v1/players/**"| SB
    GE -->|"Topic: pong.match-completed"| KF
    KF -->|"SmallRye Reactive Messaging"| SB
    GE -.->|"REST Fallback POST /api/v1/scoreboard/matches"| SB
    SB -->|"JDBC / JPA"| DB
```

### 5.2 Building-Blocks Table (Små moduler med låg koppling)

Varje modul har ett tydligt ansvar (*High Cohesion*) och en explicit lista över vad den **inte** känner till (*Low Coupling*):

| Module | One job | Does not know about |
| --- | --- | --- |
| `api-gateway` (`GatewayAuthFilter`, `application.yml`) | Routa HTTP/WSS, applicera global CORS och valfri shared-secret-auth (`PONG-REQ-011`, `012`) | Spelfysik, matchregler, Elo-beräkning, Kafka eller databas |
| `InviteController` + `play.html` | Servera zero-login mobil-PWA på `/j` och `/j/{matchId}`, hantera gäst-ID i `localStorage` och läsa gyro/touch (`PONG-REQ-002`) | Serverns interna trådar, Kafka, JPA-entiteter |
| `MatchesController` + `MatchmakingService` | Skapa, lista, slå upp och para ihop `Match`-rum via REST och snabbspel (`PONG-REQ-001`, `003`) | Bollfysikens formler, WebSocket-serialisering, Elo-rating |
| `PongWebSocketHandler` | Ta emot WebSocket-anslutningar, parsa `ClientInputMessage` och koppla livscykelhändelser till rätt `GameRoom` (`PONG-REQ-004`, `007`) | HTTP-routing, Kafka, databaslagring |
| `GameRoom` | Köra 60 Hz-simuleringsloop, hålla matchtillstånd (`WAITING`/`ACTIVE`/`FINISHED`), poängräkning och broadcasta `GameStateMessage` (`PONG-REQ-004..007`) | Kafka-protokoll, HTTP-klientdetaljer, Scoreboard-databas (anropar endast `Consumer<MatchResultPayload>`) |
| `PongPhysicsTuning` | Ren matematik för gyro-till-hastighet (deadzone + kvadratisk kurva) och paddelspinn (`PONG-REQ-005`, `006`) | Spring, WebSockets, trådar, matchstatus, nätverk |
| `MatchEventProducer` | Publicera `pong.match-completed` till Kafka och falla tillbaka till `ScoreboardClient` vid fel (`PONG-REQ-008`) | Fysikloop, WebSocket-sessioner, Elo-formel |
| `ScoreboardClient` | Skicka `MatchResultPayload` asynkront via HTTP REST till `scoreboard-service` som fallback (`PONG-REQ-008`) | Kafka, spelrum, HTML/PWA |
| `MatchCompletedConsumer` | Konsumera Kafka-meddelanden från `pong.match-completed` och delegera till `ScoreboardService` (`PONG-REQ-008`) | Spelfysik, WebSockets, HTTP-statuskoder |
| `ScoreboardResource` & `PlayersResource` | Exponera OpenAPI-kontraktet för topplista, matchresultat och spelarprofiler (`PONG-REQ-008..010`) | Kafka, `GameRoom`, WebSockets |
| `ScoreboardService` | Transaktionell, idempotent lagring av `MatchResult`, auto-skapande av gästprofiler och Elo-beräkning (K=32) (`PONG-REQ-008..010`) | Kafka-klienter, WebSockets, HTTP-headers |
| `PlayerEntity` & `MatchResultEntity` | Databasmodell (Active Record via Hibernate Panache) för spelare och matchresultat | Fysik, Gateway, Kafka |

---

## 6. Runtime & API View (Process View)

### 6.1 End-to-End Matchflöde (Inbjudan → 60 Hz WebSocket → Kafka → Elo)

```mermaid
sequenceDiagram
    actor P1 as Spelare 1 (Mobil)
    actor P2 as Spelare 2 (Mobil)
    participant GW as api-gateway (:8080)
    participant GE as game-engine-service (:8081)
    participant KF as kafka (:9092)
    participant SB as scoreboard-service (:8082)

    P1->>GW: GET /j (öppna PWA)
    GW->>GE: Forward /j -> play.html
    P1->>GW: WSS /ws/game?playerId=...
    GW->>GE: Upgrade WebSocket -> MatchmakingService.findOrCreateOpenRoom()
    GE-->>P1: WAITING (matchId, side=BOTTOM)

    P2->>GW: GET /j/{matchId} -> play.html
    P2->>GW: WSS /ws/game/{matchId}?playerId=...
    GW->>GE: Upgrade WebSocket (TOP)
    GE-->>P1: MATCH_START (side=BOTTOM)
    GE-->>P2: MATCH_START (side=TOP)

    loop ~62.5 Hz väggklocka (periodMs = 16 ms, dt = 1/60)
        P1->>GE: ClientInputMessage (TILT / SET_X)
        P2->>GE: ClientInputMessage (TILT / SET_X)
        GE-->>P1: GameStateMessage (STATE_UPDATE / GOAL)
        GE-->>P2: GameStateMessage (STATE_UPDATE / GOAL)
    end

    Note over GE: Spelare når winningScore (eller disconnect)
    GE-->>P1: GAME_OVER (winnerId)
    GE-->>P2: GAME_OVER (winnerId)

    alt Kafka tillgänglig (normalflöde)
        GE->>KF: Publish pong.match-completed (key=matchId)
        KF->>SB: Consume MatchResultRequest
    else Kafka nere (fallback)
        GE->>SB: POST /api/v1/scoreboard/matches
    end

    SB->>SB: Idempotenskontroll + Elo (K=32) + Persist
    P1->>GW: GET /api/v1/scoreboard/rankings
    GW->>SB: Hämta topplista
    SB-->>P1: 200 LeaderboardResponse
```

> **Notering om inbjudningsflödet:** `play.html` på `/j` anropar **inte** `POST /api/v1/matches`, utan ansluter direkt via `WSS /ws/game?playerId=...` (där `PongWebSocketHandler` anropar `MatchmakingService.findOrCreateOpenRoom()`). På `/j/{matchId}` ansluter klienten till `WSS /ws/game/{matchId}?playerId=...`. REST-endpointen `POST /api/v1/matches` är en valfri programmatisk API-väg för externa klienter, och delningsknappen (`shareBtn`) i `play.html` kopierar i nuläget `window.location.href`.

---

## 7. Data View

Datamodellen i `scoreboard-service` består av två tabeller (JPA/Panache) med idempotensnyckel på `matchId`:

```mermaid
erDiagram
    PLAYER_ENTITY {
        string playerId PK
        string username UK
        string displayName
        int wins
        int losses
        int eloRating
        timestamp createdAt
    }

    MATCH_RESULT_ENTITY {
        bigint id PK
        string matchId UK
        string player1Id
        string player2Id
        int player1Score
        int player2Score
        string winnerId
        int durationSeconds
        timestamp finishedAt
    }
```

- **Logiska spelarreferenser (inga DB-foreign-keys):** `MATCH_RESULT_ENTITY.player1Id`, `player2Id` och `winnerId` är vanliga `String`-`@Column`-identifierare som logiskt refererar till `PLAYER_ENTITY.playerId` — det finns inga JPA `@ManyToOne`-relationer eller databasnivå-foreign-key-constraints mellan tabellerna.
- **Aktivt spelrumsdata (`GameRoom`)** lagras enbart i arbetsminnet (RAM) i `game-engine-service` under matchens livstid för att undvika nätverks-/disklatens i 60 Hz-loopen.

---

## 8. Deployment View

Detaljerade Kubernetes-manifest och kommandon finns i [`docs/SAD-Kubernetes.md`](./SAD-Kubernetes.md). Nedan sammanfattas driftstopologin:

```mermaid
flowchart TB
    subgraph Internet["Publik åtkomst"]
        Mob["Mobila klienter (HTTPS / WSS)"]
        TSF["Tailscale Funnel (*.ts.net)"]
    end

    subgraph Cluster["Kubernetes Namespace: pong-microservices"]
        ING["Ingress (NGINX, WS timeout 3600s)"]
        SVC_GW["Service: api-gateway :80 -> :8080"]
        POD_GW["Pod: api-gateway (Spring Cloud Gateway)"]
        SVC_GE["ClusterIP: game-engine-service :8081"]
        POD_GE["Pod: game-engine-service (replicas: 1)"]
        SVC_SB["ClusterIP: scoreboard-service :8082"]
        POD_SB["Pod: scoreboard-service (Quarkus)"]
        SVC_KF["ClusterIP: kafka :9092"]
        POD_KF["Pod: kafka (KRaft single-node)"]
    end

    Mob --> TSF --> ING --> SVC_GW --> POD_GW
    POD_GW --> SVC_GE --> POD_GE
    POD_GW --> SVC_SB --> POD_SB
    POD_GE --> SVC_KF --> POD_KF --> POD_SB
```

- **Lokalt alternativ:** `docker compose up --build` startar exakt samma 4 containrar i ett lokalt Docker-nätverk för utveckling och snabbtestning.

---

## 9. Cross-Cutting Concepts

- **Felhantering (*Structured Error Handling*):** I `scoreboard-service` hanterar `GlobalExceptionMapper` `RuntimeException` (`PlayerNotFoundException` → `404`, `IllegalArgumentException` → `400`, övriga → `500`) med enhetlig `ErrorResponse`. Bean Validation-fel (`ConstraintViolationException`) använder Quarkus standardfelformat, och dubblett av `username` vid upsert träffar databasens `UNIQUE`-constraint (→ `500`).
- **Trådmodell (*Concurrency*):** Varje `GameRoom` använder i nuläget en egen plattforms-daemon `ScheduledExecutorService` med synkroniserade tillståndsövergångar (`synchronized` på `joinPlayer`, `handleInput`, `tick`, `handleDisconnect`) och `AtomicBoolean resultReported` för exakt-en-gångs-rapportering. `ScoreboardClient` använder `CompletableFuture.runAsync` (`ForkJoinPool.commonPool()`). Java 21/25 *Virtual Threads* demonstreras separat i `JavaEvolutionShowcase` men används ännu inte i `GameRoom` eller `ScoreboardClient`.
- **Hälsokontroller (*Health Probes*):** Spring Boot Actuator (`/actuator/health`) på Gateway och Game Engine; MicroProfile Health (`/q/health/ready`, `/q/health/live`) på Quarkus Scoreboard.
- **Normaliserat koordinatsystem:** Alla positioner (`0.0..1.0`) är skärmoberoende; klienten (`play.html`) skalar till mobilens Canvas-upplösning och speglar vyn för `TOP`-spelaren.

---

## 10. Architectural Decisions (ADRs)

| ADR | Beslut | Bortvalda alternativ & varför |
| --- | --- | --- |
| **ADR-01** | **Hybrid Polyglot JVM** (Spring Cloud Gateway + Spring Boot + Quarkus) | *Bortvalt:* Ren JHipster eller enbart Spring Boot. *Varför:* Hybridlösningen visar både reaktiv Netty-gateway, mogen WebSocket-hantering och Quarkus snabba uppstart/kontrakt-först-REST utan att duplicera samma ramverk överallt. |
| **ADR-02** | **Apache Kafka 3.9 (KRaft) + REST-fallback** | *Bortvalt:* Enbart RabbitMQ (gamla prototypen) eller enbart synkron REST. *Varför:* Kafka i KRaft-läge ger en enkel 1-pods händelsebuss utan Zookeeper, samtidigt som REST-fallback garanterar att live-demon aldrig tappar matchresultat om brokern är nere. *Känd risk:* Samtidig ankomst via Kafka och REST-fallback kan ge en check-then-insert-race i `ScoreboardService.recordMatchResult` (mitigering i produktion: fånga `ConstraintViolationException` på unik `matchId` eller använd DB `ON CONFLICT DO NOTHING`). |
| **ADR-03** | **Auktoritativ 60 Hz serverfysik i RAM (`replicas: 1`)** | *Bortvalt:* Klientstyrd fysik (P2P/WebRTC) eller Redis-delning från dag 1. *Varför:* Servern eliminerar fusk och skärmskillnader; RAM-tillstånd ger minimal latens i Fas 1–2. Horisontell skalning kräver sticky sessions på `matchId` eller Redis i Fas 3. |
| **ADR-04** | **Zero-login med gäst-ID i `localStorage` + Tailscale Funnel** | *Bortvalt:* OAuth2/Keycloak-inloggning och port-forwarding i router. *Varför:* En intervjudemo eller snabb match med en vän faller om spelaren måste registrera konto; Tailscale Funnel ger automatisk HTTPS/WSS som iOS Safari kräver för gyroskopet. *Känd risk:* När gateway-auth är avstängd kan klienter spoofa godtyckligt `playerId` via `?playerId=` eller `X-Player-Id`; i produktion bör detta mitigeras med server-signerade gästtokens (t.ex. HMAC/JWT). |
| **ADR-05** | **Kontrakt-först OpenAPI 3.0.3 i `shared/openapi/`** | *Bortvalt:* Code-first utan delat schema. *Varför:* Kontraktet blir gemensam sanning för både dokumentation, kodgenerering och API-tester. |

---

## 11. Risks, Technical Debt & Open Questions

| Risk / Teknisk skuld | Konsekvens | Åtgärd / Mitigering |
| --- | --- | --- |
| **In-memory `GameRoom` (`replicas: 1`)** | En pod-omstart avbryter aktiva matcher; kan inte skalas horisontellt utan ändring. | Accepterat i Fas 1–2 (`Assumption`). Inför sticky sessions på `matchId` i Ingress/Gateway eller Redis-tillstånd i Fas 3. |
| **Ephemeral databas i Scoreboard (`Assumption`)** | Topplista och spelarhistorik försvinner vid omstart om in-memory DB används. | Byt till extern PostgreSQL + `PersistentVolumeClaim` i Kubernetes inför produktionsdrift. |
| **Ingen Dead Letter Queue (DLQ) i Kafka-konsumenten** | Ogiltigt JSON-meddelande loggas men sparas inte för omkörning (`MatchCompletedConsumer`). | Lägg till SmallRye Kafka DLQ-strategi (`dead-letter-queue`) i Fas 3. |
| **Obegränsad `MatchmakingService.rooms`-map & trådpoolsläckage** | `rooms` rensas aldrig och rum skapade via `POST /api/v1/matches` utan anslutna spelare behåller sin allokerade `ScheduledExecutorService`. | Inför TTL-eviction av `FINISHED`/oanvända rum och lat uppstart (eller delad scheduler) av `ScheduledExecutorService`. |
| **`synchronized`-lås under blockerande WebSocket `sendMessage` i `GameRoom.tick()`** | En långsam/hängande klient kan blockera rummets monitorlås och frysa fysik och input för motståndaren. | Flytta nätverksskrivning utanför monitorlåset med asynkron sändkö och send-timeout. |
| **Väggklockstakt `periodMs = 16 ms` (~62.5 Hz) vs fysiksteg `dt = 1/60`** | Heltalsperioden `16 ms` ger ~62.5 Hz (~312 frames på 5 s), ~4% snabbare än nominella 60 Hz. | Byt till nanosekundsperiod (`16_666_667 ns`) eller mätt delta-tid (`dt`) per tick. |
| **iOS Safari gyro-behörighet** | Utan HTTPS eller användarklick blockeras `DeviceOrientationEvent`. | Alltid exponera via HTTPS (Tailscale Funnel) och behåll touch-drag-fallback (`SET_X` i `play.html`; backend stödjer även `MOVE_LEFT`/`MOVE_RIGHT`/`STOP`). |
| **Öppna NFR-frågor** | Max samtidiga matcher, p95-latens, SLA, budget och GDPR-retention saknar kundsiffror. | Beslutas av Rickard/PM i [`docs/non-functional-requirements.md`](./non-functional-requirements.md) före produktionssättning. |

---

## 12. Setup, Reuse & Reference Manuals

### Verktyg & miljö som krävs (fråga/verifiera innan antagande i ny miljö)
- **JDK 25** & **Maven 3.9+** (för lokal build/test av de tre tjänsterna)
- **Docker** + **Docker Compose** (för lokal stack och containerbyggen)
- **kubectl** + lokalt Kubernetes-kluster (`kind`, `k3s`, `minikube` eller Docker Desktop K8s)
- **Tailscale CLI** med Funnel aktiverat på tailnet (för publik `https://<nod>.ts.net`)

### Återanvändning & GitHub-mallar (rekommendation före ny kod)
- **OpenAPI Generator** (`openapi-generator-maven-plugin`) används redan för kontrakt-först-kodgenerering i **både** `game-engine-service` (Spring) och `scoreboard-service` (JAX-RS/Quarkus).
- **GitHub Actions CI (rekommenderat nästa steg):** Lägg till `.github/workflows/ci.yml` som kör `mvn test` på `api-gateway`, `game-engine-service` och `scoreboard-service` samt validerar `shared/openapi/*.yaml` (t.ex. med Spectral eller Redocly).
- **Återanvändbara GitHub-mallar:** Lägg vid behov till `.github/ISSUE_TEMPLATE/` (krav- & designtickets) och `.github/PULL_REQUEST_TEMPLATE.md` med checklista mot `openspec/specs/` och `docs/SAD.md`.

### Referensmanualer & källor
- **arc42:** [arc42 Overview](https://arc42.org/overview)
- **C4-modellen:** [The C4 model for visualising software architecture](https://c4model.com/)
- **Spring Cloud Gateway:** [Spring Cloud Gateway Reference](https://docs.spring.io/spring-cloud-gateway/reference/)
- **Spring Boot WebSockets:** [Spring Framework WebSocket Support](https://docs.spring.io/spring-framework/reference/web/websocket.html)
- **Quarkus & Hibernate Panache:** [Quarkus Guides](https://quarkus.io/guides/) · [Hibernate ORM with Panache](https://quarkus.io/guides/hibernate-orm-panache)
- **Apache Kafka KRaft:** [Apache Kafka Documentation — KRaft](https://kafka.apache.org/documentation/#kraft)
- **OpenAPI 3.0.3:** [OpenAPI Specification 3.0.3](https://spec.openapis.org/oas/v3.0.3)
- **Tailscale Funnel:** [Tailscale Funnel Documentation](https://tailscale.com/kb/1223/funnel)
- **iOS DeviceOrientationEvent:** [MDN Web Docs — DeviceOrientationEvent](https://developer.mozilla.org/en-US/docs/Web/API/DeviceOrientationEvent)
