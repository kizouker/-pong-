# Cross-Project Sync Contract — `fleetmanager` (k3s) & `java-lab` (Scenarion)

Detta dokument är handoff-kontraktet från `kizouker/-pong-` (branch `microservices-java25`) till syskonprojekten **`fleetmanager`** (k3s-noder & klusterdrift) och **`java-lab`** (test-, kod- och felsökningsscenarion).

**Senast verifierad:** Efter 3 fulla kritiska granskningsrundor (`mvn clean test` grönt i alla 3 tjänster, K8s-manifest k3s-härdade).

---

## 1. Handoff till `fleetmanager` (k3s-driftsättning)

### Container-images & arkitektur (ARM64 vs AMD64)
| Tjänst | Image-tagg (i `docker-compose.yml` & `k8s/`) | Build-context | Port |
| --- | --- | --- | --- |
| `api-gateway` | `pong/api-gateway:1.0.0` | `./api-gateway` | `8080` (`Service :80`) |
| `game-engine-service` | `pong/game-engine-service:1.0.0` | `.` (repo-rot) | `8081` |
| `scoreboard-service` | `pong/scoreboard-service:1.0.0` | `.` (repo-rot) | `8082` |
| `kafka` | `apache/kafka:3.9.0` (multi-arch) | — | `9092` (KRaft) |

- **Viktigt för k3s (`containerd`):** Manifesten använder `imagePullPolicy: IfNotPresent`. Antingen importera lokala images på varje nod:
  ```bash
  docker compose build
  docker save pong/api-gateway:1.0.0 pong/game-engine-service:1.0.0 pong/scoreboard-service:1.0.0 | sudo k3s ctr images import -
  ```
  eller bygg multi-arch / `linux/amd64` (om du bygger på M4 Mac för x86-noder) med `docker buildx build --platform linux/amd64` och pusha till registry (t.ex. `ghcr.io`).
- **`.dockerignore`** finns nu i repo-roten så lokal `target/` aldrig följer med in i Docker-bygget.

### Resursbudget i k3s (`namespace: pong-microservices`)
- **Totala `requests` (4 poddar):** ~`1.2 GiB` RAM / `500m` CPU
- **Totala `limits` (4 poddar):** ~`2.4 GiB` RAM / `2.5` CPU
  - `api-gateway`: `256Mi–512Mi`, `100m–500m` (`readiness` + `liveness` på `/actuator/health`)
  - `game-engine-service`: `256Mi–512Mi`, `100m–500m` (`readiness` + `liveness` på `/actuator/health`, `replicas: 1`)
  - `scoreboard-service`: `192Mi–384Mi`, `100m–500m` (`readiness`: `/q/health/ready`, `liveness`: `/q/health/live`)
  - `kafka`: `512Mi–1Gi`, `200m–1000m` (`readiness` + `liveness`: `tcpSocket :9092`)

### k3s-specifika gotchas (redan åtgärdade i `k8s/`)
1. **Ingen port 80-krock med Traefik:** `Service/api-gateway` är nu `ClusterIP` (inte `LoadBalancer`). `Ingress/pong-gateway-ingress` routar `/` → `api-gateway:80` i både k3s Traefik (inbyggt WebSocket-stöd) och NGINX Ingress.
2. **Tailscale:** `tailscale.com/expose: "true"` på `Service/api-gateway` fungerar direkt med Tailscale K8s Operator (`pong-demo`), alternativt `kubectl port-forward svc/api-gateway 8080:80` + `tailscale funnel 8080`.
3. **Kafka KRaft i 1 pod:** `KAFKA_BOOTSTRAP_SERVERS=kafka:9092` är nu satt i både `game-engine-deployment.yaml` och `scoreboard-deployment.yaml`. Behåll `KAFKA_CONTROLLER_QUORUM_VOTERS="1@localhost:9093"` i `k8s/kafka-deployment.yaml` (port `9093` exponeras avsiktligt inte via `Service/kafka`).
4. **Ephemeral DB:** `scoreboard-service` kör in-memory H2 (`jdbc:h2:mem:pong_scoreboard`) — pod-omstart tömmer topplistan tills PostgreSQL kopplas in i Fas 3.
5. **Chaos-skript & K8s TUI:** Finns redan i `k8s/chaos-kill-pods.sh` och `k8s/k8s_tui.py`.

---

## 2. Handoff till `java-lab` (Scenarion & övningar)

### Verifierade Maven-kommandon (Java 25)
```bash
mvn -f api-gateway/pom.xml test
mvn -f game-engine-service/pom.xml clean test
mvn -f scoreboard-service/pom.xml clean test
```
Samtliga 3 går **BUILD SUCCESS** under Java 25 (OpenAPI 3.0.3-genereringen i både `game-engine-service` och `scoreboard-service` är lagad i PR `#10` och `#11`).

### Färdiga labb- och testscenarion för `java-lab`
1. **Scenario A — Live-coding / TDD på `PongPhysicsTuning`:**
   - Målkod: `game-engine-service/src/main/java/com/pong/engine/game/PongPhysicsTuning.java` (`// INTERVIEWEE_OWNERSHIP_TODO`) + `PongPhysicsTuningTest.java`.
   - Kontrakt: strikt deadzone `Math.abs(tilt) < 0.05`, clamping `[-1.0, +1.0]`, icke-linjär svarskurva och spinnberäkning helt utan Spring/WS-beroenden.
2. **Scenario B — Chaos / Kafka-bortfall → REST-fallback + idempotens:**
   - Stoppa Kafka-podden (`kubectl -n pong-microservices scale deploy/kafka --replicas=0` eller `k8s/chaos-kill-pods.sh`), spela klart en match och verifiera att `MatchEventProducer` faller tillbaka till `ScoreboardClient` (`POST /api/v1/scoreboard/matches`) och att Elo uppdateras exakt en gång vid återleverans (`PONG-NFR-001`, `PONG-NFR-006`).
3. **Scenario C — Kontraktstest & Gateway-routing:**
   - Verifiera `shared/openapi/game-engine-api.yaml` + `shared/openapi/scoreboard-api.yaml` genom `api-gateway:8080` (inkl. `GATEWAY_AUTH_ENABLED=true` med `Authorization: Bearer <secret>` / `?token=<secret>` och undantag för `/actuator/**` & `GET /api/v1/scoreboard/**`).
4. **Scenario D — Java 1.5 → 25 & Concurrency-refaktorering:**
   - Kodläsning i `JavaEvolutionShowcase.java` + `GlobalExceptionMapper.java` (pattern-matching `switch`).
   - Refaktoreringslabb i `GameRoom.java` + `ScoreboardService.java`: bryt ut blockerande `sendMessage()` ur `synchronized tick()`, inför TTL-städning av `MatchmakingService.rooms` och hantera samtidig `UNIQUE(match_id)`-race i `recordMatchResult()`.
