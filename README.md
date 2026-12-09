<img src="./assets/pong2025.png" alt="Pong Logo" width="240" />

# Multiplayer Vertical Gyro Pong — Microservices Architecture

A Java 25, contract-first microservices backend for real-time portrait mobile Pong played by tilting your phone (gyroscope) — designed for live interview demos over **Kubernetes + Tailscale Funnel** with a zero-login friend invite link.

## Architecture (Hybrid Polyglot JVM)

| Service | Framework | Port | Responsibility |
| --- | --- | --- | --- |
| `api-gateway` | **Spring Cloud Gateway** | `8080` | Single entry point: HTTP routing, CORS, auth filter (`GatewayAuthFilter`), and full-duplex WebSocket proxy |
| `game-engine-service` | **Spring Boot + WebSockets + Kafka** | `8081` | Matchmaking, 60 Hz normalized (`0..1`) vertical gyro physics, smart invite PWA (`/j/{matchId}`), publishes `pong.match-completed` to Kafka (with REST fallback) |
| `scoreboard-service` | **Quarkus + Panache + Kafka** | `8082` | Contract-first JAX-RS OpenAPI REST, consumes `pong.match-completed` from Kafka, JPA persistence, Elo ratings, and leaderboards |
| `kafka` | **Apache Kafka 3.9 (KRaft)** | `9092` | Event backbone decoupling match completion from leaderboard persistence |

### Why Hybrid (Spring Cloud Gateway + Spring Boot + Quarkus) vs. JHipster?
- **Spring Cloud Gateway** gives reactive Netty routing and native WebSocket upgrade proxying.
- **Spring Boot** powers the stateful WebSocket game loop and `RestClient` integration.
- **Quarkus** showcases fast-boot, low-footprint REST/OpenAPI + Hibernate Panache for the stateless Scoreboard service.
- **JHipster** was evaluated as an alternative: it is ideal for rapid full-stack CRUD scaffolding around Spring Boot + Angular/React, whereas mixing Spring Boot + Quarkus directly demonstrates polyglot JVM architecture without duplicating Spring Boot.

## Java Evolution Showcase (Java 1.5 → 25)
See `game-engine-service/src/main/java/com/pong/engine/showcase/JavaEvolutionShowcase.java` and `GlobalExceptionMapper.java`:
- **Java 1.5 / 5:** Generics, Enums (`ArenaSide`), `Collections`, thread-safe executors
- **Java 8:** Streams, Lambdas, `Optional`, `CompletableFuture`, `java.time`
- **Java 11:** Standard `java.net.http.HttpClient`, `var`, `List.copyOf`
- **Java 17:** `record`s (`ClientInputMessage`, `GameStateMessage`), `sealed` interfaces (`PongEvent`)
- **Java 21 / 25:** Virtual Threads (`Executors.newVirtualThreadPerTaskExecutor()`), `SequencedCollection.getLast()`, pattern-matching `switch`

## Your Interview Ownership Module (20-Minute Task)
Open `game-engine-service/src/main/java/com/pong/engine/game/PongPhysicsTuning.java` (`// INTERVIEWEE_OWNERSHIP_TODO`) and `PongPhysicsTuningTest.java` to customize the gyro tilt response curve and paddle spin math. Working defaults are already active so nothing blocks your Friday demo.

## Live Demo in 60 Seconds (Local / Kubernetes + Tailscale)

### Option 1: Docker Compose
```bash
docker compose up --build
```

### Option 2: Kubernetes (`kind` / `k3s` / `minikube`)
```bash
kubectl apply -f k8s/namespace.yaml
kubectl apply -f k8s/
kubectl -n pong-microservices port-forward svc/api-gateway 8080:80
```

### Expose Live to Your Friend's Phone with Tailscale Funnel
1. **Enable Funnel on your tailnet (one-time):**
   If you see *"Funnel is not enabled on your tailnet"*, open the Tailscale admin URL printed in your terminal (`https://login.tailscale.com/f/funnel?node=...`) and approve Funnel access in your Tailscale ACLs.
2. **Start Funnel on port 8080 (API Gateway):**
   ```bash
   tailscale funnel 8080
   ```
   *(Use `tailscale funnel --bg 8080` to run it in the background, `tailscale funnel status` to inspect, and `tailscale funnel reset` to stop.)*
3. **Share the zero-login link:**
   Text your friend `https://<your-machine>.ts.net/j/<matchId>` (or `https://<your-machine>.ts.net/j` for auto-matchmaking). They tap **Play Now (Enable Gyro)** — zero login required!
