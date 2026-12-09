# Vision — Multiplayer Vertical Gyro Pong

## 1. Vision line
Två personer på varsin mobil spelar realtids-Pong genom att luta telefonen — utan konto, utan app-installation och via en enda länk som drivs av en produktionslik Java 25-mikrotjänstarkitektur i Kubernetes.

## 2. A good day
Du sitter i en teknisk intervju eller visar projektet för en vän. Du kör ett enda kommando för att starta klustret och öppna Tailscale Funnel, och skickar länken `https://<nod>.ts.net/j` i ett SMS. Inom tio sekunder öppnar mottagaren länken i mobilens webbläsare, trycker på **Play Now (Enable Gyro)** och ser direkt sin paddel längst ned på skärmen. Ni spelar en match till 7 poäng i 60 Hz med mjuk gyrostyrning och spinn på bollen, utan att någon behövt registrera ett konto eller ladda ner en app. När matchen tar slut publiceras resultatet asynkront över Kafka, Elo-ratingen uppdateras i topplistan och du kan visa både loggar, OpenAPI-kontrakt, Kubernetes-poddar och fysikkod live. Skillnaden mot gamla prototyper är att allt hänger ihop från mobilens gyroskop hela vägen ner till händelsedriven arkitektur och Scoreboard-lagring (ephemeral in-memory H2 i demoläge, förberedd för persistent PostgreSQL i Fas 3) — och fungerar i fickan på riktigt.

## 3. Themes
- **Zero-login mobilupplevelse**: Spela direkt via smart inbjudningslänk (`/j/{matchId}` eller `/j`) med gyroskop (`DeviceOrientationEvent` / `TILT`) och touch-drag-fallback (`SET_X`) i `play.html`.
- **Realtidsmotor i 60 Hz**: Auktoritativ serverfysik i normaliserade koordinater (`0.0..1.0`) över full-duplex WebSockets med anpassningsbar gyro- och spinnfysik.
- **Händelsedriven polyglot JVM**: Spring Cloud Gateway, Spring Boot (WebSockets/Kafka) och Quarkus (Panache/OpenAPI/Kafka) som visar modern Java 25 och kontrakt-först-design.
- **Driftbarhet på riktigt**: Docker Compose lokalt, Kubernetes-manifest för klusterdrift och Tailscale Funnel för automatisk HTTPS/WSS utan brandväggsöppningar.

## 4. Roadmap
1. **Fas 1 — Walking Skeleton & Live-demo (nuvarande kärna)**: API Gateway, 1-mot-1 realtidsmatch över WebSocket med gyro-PWA, Kafka-event (`pong.match-completed`) med REST-fallback, samt Quarkus Scoreboard med Elo-rating och topplista.
2. **Fas 2 — Kvalitetssäkring & Fysiktrimning**: Finjustera gyro-kurva och spinn i `PongPhysicsTuning`, lägg till kompletta enhets-, kontrakts- och integrationstester samt automatisk CI-pipeline.
3. **Fas 3 — Produktionshärdning & Skalning**: Sticky sessions på `matchId` eller Redis-backat matchtillstånd för fler än en `game-engine`-pod, persistent databas (PostgreSQL) för Scoreboard, observerbarhet (metrics/tracing) och valfri autentisering i Gateway.
4. **Fas 4 — Utökad spelupplevelse**: Åskådarläge, återanslutning vid tappat mobilnät och turnerings-/väntrumshantering.

## 5. Walking skeleton
- **Vad den gör**: En spelare öppnar `/j`, får en match-URL, skickar den till en andra spelare; båda ansluter via API Gateway över WebSocket, spelar en komplett match i 60 Hz med lutning (`TILT`) eller touch-drag (`SET_X`) i `play.html` (backend-protokollet stödjer även knappstyrning `MOVE_LEFT`/`MOVE_RIGHT`/`STOP`), och vid matchslut sparas resultatet i Scoreboard (in-memory H2 i demoläge, via Kafka eller REST-fallback) så att topplistan uppdateras.
- **Vad den hoppar över**: Inloggning/konton, horisontell skalning av spelrum, återanslutning mitt i match, avancerad statistik och ljud/grafik utöver enkel Canvas-PWA.
- **Vilken fråga den besvarar**: *Går det att spela smidig realtids-Pong mellan två mobiler över Tailscale Funnel → API Gateway → WebSocket → Kafka → Quarkus Scoreboard med under en minuts uppstartstid?*
- **Risk**: iOS Safari kräver explicit användarklick för `DeviceOrientationEvent.requestPermission()` över HTTPS — därför är TLS (via Tailscale Funnel) och touch-drag-fallback (`SET_X` i `play.html`; backend stödjer även `MOVE_LEFT`/`MOVE_RIGHT`/`STOP`) nödvändiga redan från start.

## 6. One-month focus
- **Fokus 1**: Lås krav, icke-funktionella gränsvärden och komplett arkitekturdokumentation (OpenSpec, Kiro, NFR, arc42 SAD).
- **Fokus 2**: Trimma `PongPhysicsTuning` med heltäckande tester och verifiera hela demo-flödet (Docker Compose + Kubernetes + Tailscale Funnel) med två fysiska mobiler.
- **Medvetet undanlagt**: Användarkonton/OAuth2, horisontell skalning av `GameRoom` till Redis och åskådarläge.

## 7. Diagrams

```mermaid
flowchart LR
    P1["Spelare 1 (Mobil PWA)"] -->|"HTTPS / WSS"| GW["API Gateway (:8080)"]
    P2["Spelare 2 (/j/matchId)"] -->|"HTTPS / WSS"| GW
    GW -->|"WSS + HTTP"| GE["Game Engine (:8081)"]
    GW -->|"HTTP REST"| SB["Scoreboard (:8082)"]
    GE -->|"pong.match-completed"| KF["Kafka KRaft (:9092)"]
    KF -->|"Event Consumer"| SB
    GE -.->|"REST fallback"| SB
```

```mermaid
sequenceDiagram
    actor A as Spelare 1
    actor B as Spelare 2
    participant GE as Game Engine
    participant KF as Kafka
    participant SB as Scoreboard

    A->>GE: Öppna /j & anslut WebSocket
    B->>GE: Öppna /j/{matchId} & anslut WebSocket
    loop 60 Hz
        A->>GE: Tilt / Touch input
        B->>GE: Tilt / Touch input
        GE-->>A: GameState (ball, paddles, score)
        GE-->>B: GameState (ball, paddles, score)
    end
    GE->>KF: Publish match-completed (matchId)
    KF->>SB: Consume & uppdatera Elo + topplista
    GE-->>A: GAME_OVER (winner)
    GE-->>B: GAME_OVER (winner)
```
