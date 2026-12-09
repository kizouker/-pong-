# Intervju-fusklapp — Multiplayer Vertical Gyro Pong (Fredag kl 10:00)

> **Det enda du behöver läsa före intervjun.** Alla specar, OpenAPI-kontrakt, K8s-manifest och all Java 25-kod är verifierade och synkade i 3 granskningsrundor (`mvn clean test` går grönt i alla 3 tjänster).

---

## 1. 60-sekunderspitchen
*"Jag byggde en realtids-Pong för två mobiler utan inloggning — man lutar telefonen (gyroskop) eller drar med fingret via en enda länk. Under huven är det en polyglot Java 25-mikrotjänstarkitektur i Kubernetes: **Spring Cloud Gateway** som enda ingångspunkt för HTTP/WebSocket, **Spring Boot** som auktoritativ 60 Hz-spelmotor, **Apache Kafka 3.9 i KRaft-läge** som händelsebuss, och **Quarkus + Hibernate Panache** som snabb, resurssnål Scoreboard med Elo-rating och kontrakt-först OpenAPI 3.0.3. Allt exponeras över automatisk HTTPS/WSS med **Tailscale Funnel**, eftersom iOS Safari kräver HTTPS för mobilens gyroskop."*

---

## 2. Live-demo (3 kommandon) + Reservplan

### Snabbast lokalt (Docker Compose — 1 minut)
```bash
docker compose up --build
tailscale funnel 8080
```
Skicka `https://<din-nod>.ts.net/j` (auto-matchmaking) eller `https://<din-nod>.ts.net/j/<matchId>` till mobilen → tryck **Play Now (Enable Gyro)**.

### I Kubernetes (`k3s` / `kind`)
```bash
docker compose build
# För k3s (containerd):
docker save pong/api-gateway:1.0.0 pong/game-engine-service:1.0.0 pong/scoreboard-service:1.0.0 | sudo k3s ctr images import -
kubectl apply -f k8s/namespace.yaml && kubectl apply -f k8s/
kubectl -n pong-microservices get pods,svc,ingress
kubectl -n pong-microservices port-forward svc/api-gateway 8080:80
```

### Reservplan om mobilnät/Tailscale krånglar
1. Öppna två webbläsarfönster lokalt på `http://localhost:8080/j` och styr med mus/touch-drag (`SET_X`) — hela WebSocket + Kafka + Elo-flödet fungerar identiskt.
2. Visa `mvn -f game-engine-service/pom.xml test` (`PongPhysicsTuningTest`) och `JavaEvolutionShowcase.java` (Java 1.5 → 25).

---

## 3. Din egen kodmodul (20-minutersuppgiften)
- **Fil:** `game-engine-service/src/main/java/com/pong/engine/game/PongPhysicsTuning.java` (`// INTERVIEWEE_OWNERSHIP_TODO`)
- **Test:** `game-engine-service/src/test/java/com/pong/engine/game/PongPhysicsTuningTest.java`
- **Varför den är bra att visa:** Helt frikopplad från Spring och WebSockets (ren matematik). Strikt deadzone `Math.abs(clamped) < 0.05`, kvadratisk kurva för finprecision nära mitten + snabb räddning i ytterkant, och spinn utifrån träffpunkt på paddeln.

---

## 4. De 6 tuffaste intervjufrågorna (och raka, seniora svar)

1. **Varför Hybrid (Spring Cloud Gateway + Spring Boot + Quarkus) i stället för allt i Spring Boot eller JHipster?**  
   Varje ramverk matchar sin last: Spring Cloud Gateway (Netty) för reaktiv routing/WebSocket-proxying, Spring Boot för stateful WebSocket-spelloop, och Quarkus (Panache/SmallRye) för snabb start (~1–2 s) och lågt RAM (`192Mi–384Mi`) på den stateless Scoreboard-tjänsten. JHipster ger CRUD-scaffolding; hybrid visar medvetet teknikval.

2. **Vad händer om Kafka är nere — och vad händer om BÅDE Kafka och REST-fallback kommer fram samma millisekund?**  
   `MatchEventProducer` publicerar `pong.match-completed` (key = `matchId`) och faller tillbaka på asynkron REST (`ScoreboardClient` → `POST /api/v1/scoreboard/matches`) vid fel. `ScoreboardService.recordMatchResult()` kollar `findByMatchId(matchId)` för idempotens. *I produktion:* vid en millisekunds-race kan båda passera `findByMatchId` och slå i `UNIQUE(match_id)` — där fångar man `ConstraintViolationException` eller kör Postgres `INSERT ... ON CONFLICT DO NOTHING` + SmallRye DLQ.

3. **Varför `replicas: 1` på `game-engine-service`, och vad händer vid 10 000 tomma `POST /api/v1/matches`-anrop?**  
   `GameRoom` håller fysiktillstånd i RAM för minimal latens. Fler än 1 pod kräver **sticky sessions** på `matchId` i Gateway/Ingress eller delat tillstånd i Redis. Idag har `MatchmakingService.rooms` ingen TTL-eviction och varje rum skapar en egen `ScheduledExecutorService` — i produktion byter man till delad schemaläggning / Java 25 Virtual Threads + TTL-städning av `FINISHED`/oanslutna rum.

4. **`GameRoom.tick()` är `synchronized` och anropar blockerande `session.sendMessage()` — vad händer om en spelare har segt 3G?**  
   Att hålla monitorlåset under WebSocket-I/O kan bromsa `tick()` och `handleInput()` för motståndaren om TCP-bufferten fylls. Dessutom körs `periodMs = 1000L / 60 = 16 ms` (~62.5 Hz väggklocka) med `dt = 1/60` (+4.17% fart). *I produktion:* ta en snapshot inne i låset, skicka WebSocket asynkront utanför låset med send-timeout och schemalägg i nanosekunder (`16_666_667 ns`).

5. **Hur funkar säkerhet utan inloggning — kan man inte spoofa `?playerId=` och förstöra någons Elo?**  
   Jo, i demoläge (`GATEWAY_AUTH_ENABLED=false`) lagras ett gäst-ID i `localStorage` utan signering. När auth slås på kollar `GatewayAuthFilter` `Authorization: Bearer <secret>` eller `?token=<secret>` (undantar `OPTIONS`, `/actuator/**`, `GET /api/v1/scoreboard/**`) och skickar vidare `X-Authenticated-Player-Id`. *I produktion:* utfärda server-signerade kortlivade HMAC/JWT-gästtokens så man behåller 1-klicks-UX utan att någon kan spoofa en annan spelares ID.

6. **Varför behövs Tailscale Funnel för iOS Safari?**  
   iOS Safari kräver **HTTPS + ett explicit användarklick** för `DeviceOrientationEvent.requestPermission()`. Tailscale Funnel ger automatisk TLS (`https://` / `wss://` på `*.ts.net`) utan brandväggsöppning; `play.html` begär gyro på **Play Now**, speglar `TOP`-spelarens vy (`1 - x`, `-tilt`) och faller tillbaka på touch-drag (`SET_X`) om gyro saknas.
