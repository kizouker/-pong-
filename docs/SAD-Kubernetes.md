# Software Architecture Document (SAD) — Kubernetes & Multiplayer Gyro Pong

**System:** Multiplayer Vertical Gyro Pong  
**Plattform:** Kubernetes (`pong-microservices`) + Tailscale Funnel  
**Runtime:** Java 25, Spring Cloud Gateway, Spring Boot (WebSockets), Quarkus (Panache + OpenAPI), Apache Kafka 3.9 (KRaft)

---

## 1. Arkitekturell översikt (Kubernetes-topologi)

Alla komponenter körs isolerat i namespace `pong-microservices`. Endast **API Gateway** exponeras utåt via Kubernetes Ingress (kompatibel med både **Traefik** som är standard i k3s och **NGINX Ingress**) eller Tailscale Kubernetes Operator (`tailscale.com/expose: "true"`) samt **Tailscale Funnel** (`https://<nod>.ts.net`), vilket ger automatisk TLS (`https://` och `wss://`) ut till spelarnas mobiler utan publik portöppning i brandväggen.

```mermaid
flowchart TB
    subgraph External["Externa klienter (Mobiler - Portrait Gyro)"]
        P1["Spelare 1 (Mobil / PWA)"]
        P2["Spelare 2 (Inbjudningslänk /j/matchId)"]
    end

    subgraph Edge["Exponering (TLS / WSS)"]
        TS["Tailscale Funnel / Tailscale K8s Operator"]
        ING["Kubernetes Ingress (Traefik / NGINX WebSocket Upgrade)"]
    end

    subgraph K8S["Kubernetes Namespace: pong-microservices"]
        GW["Deployment: api-gateway (Spring Cloud Gateway :8080)"]
        GE["Deployment: game-engine-service (Spring Boot + WS :8081)"]
        SB["Deployment: scoreboard-service (Quarkus + Panache :8082)"]
        KF["Deployment: kafka (Apache Kafka 3.9 KRaft :9092)"]
    end

    P1 -- "HTTPS / WSS" --> TS
    P2 -- "HTTPS / WSS" --> TS
    TS --> ING
    ING -- "Service: api-gateway:80" --> GW

    GW -- "WSS /ws/game/** & HTTP /j/**, /api/v1/matches/**" --> GE
    GW -- "HTTP /api/v1/scoreboard/**, /api/v1/players/**" --> SB

    GE -- "Kafka topic: pong.match-completed" --> KF
    KF -- "SmallRye Kafka Consumer" --> SB
    GE -. "REST Fallback (om Kafka nere)" .-> SB
```

---

## 2. Kubernetes-resurser & Portar

| Resurs | Manifest | Exponerad port | Probes |
| --- | --- | --- | --- |
| `Namespace` | `k8s/namespace.yaml` | — | — |
| `Ingress` (`pong-gateway-ingress`) | `k8s/api-gateway-deployment.yaml` | `HTTP / -> api-gateway:80` (Traefik / NGINX WebSocket upgrade, NGINX timeout `3600s`) | — |
| `api-gateway` | `k8s/api-gateway-deployment.yaml` | `ClusterIP :80 -> :8080` (+ valfri Tailscale-exponering) | `readiness` & `liveness`: `/actuator/health` (`:8080`) |
| `game-engine-service` | `k8s/game-engine-deployment.yaml` | `ClusterIP :8081` | `readiness` & `liveness`: `/actuator/health` (`:8081`) |
| `scoreboard-service` | `k8s/scoreboard-deployment.yaml` | `ClusterIP :8082` | `readiness`: `/q/health/ready`, `liveness`: `/q/health/live` (`:8082`) |
| `kafka` | `k8s/kafka-deployment.yaml` | `ClusterIP :9092` (KRaft, utan Zookeeper) | `readiness` & `liveness`: `tcpSocket :9092` |

---

## 3. Trafik- & Datamönster i Klustret

1. **Zero-Login Inbjudan (`/j/{matchId}`):**  
   Ingress → `api-gateway` → `game-engine-service` returnerar `play.html` (mobil-PWA med `DeviceOrientationEvent` gyro och automatiskt gäst-ID i `localStorage`).
2. **Real-Time Gameplay (`WSS /ws/game/{matchId}`):**  
   Traefik (standard i k3s, stödjer WebSocket-uppgradering direkt) respektive NGINX Ingress (`proxy-read-timeout: 3600`, `proxy-send-timeout: 3600`) håller WebSocket-anslutningen öppen. `api-gateway` uppgraderar HTTP → WebSocket och proxar full-duplex till `game-engine-service:8081`, där `GameRoom` kör sin fysikloop (`periodMs = 16 ms`, ~62.5 Hz väggklocka med fysiksteg `dt = 1/60`) i normaliserade koordinater (`0.0..1.0`).
3. **Event-Driven Resultat (`pong.match-completed`):**  
   När matchen slutar publicerar `MatchEventProducer` ett JSON-event till `kafka:9092` med `matchId` som partition key. `scoreboard-service` (`MatchCompletedConsumer`) konsumerar eventet och uppdaterar vinster/förluster + Elo-rating idempotent.

---

## 4. Skalning & Arkitekturbeslut (Intervjupunkter)

* **Varför `replicas: 1` på `game-engine-service` just nu?**  
  Aktivt matchtillstånd (`GameRoom`) hålls i RAM för minimal latens (60 Hz). För att skala horisontellt till flera poddar krävs **sticky sessions** på `matchId` i Gateway/Ingress eller externaliserat tillstånd i Redis.
* **Varför Hybrid (Spring Cloud Gateway + Spring Boot + Quarkus) i stället för JHipster?**  
  Visar polyglot JVM-kompetens: reaktiv routing i Spring Cloud Gateway, mogen WebSocket-hantering i Spring Boot och snabb uppstart / låg minnesfotavtryck i Quarkus för den stateless Scoreboard-tjänsten.
* **Varför KRaft-läge för Kafka?**  
  Tar bort Zookeeper-beroendet, förenklar K8s-manifestet till en enda pod och snabbar upp lokal demo-start.

---

## 5. Drift & Verifiering i Kubernetes

```bash
# Bygg Docker-images lokalt (taggas som pong/*:1.0.0)
docker compose build

# Importera lokala images till k3s (om du kör k3s)
docker save pong/api-gateway:1.0.0 pong/game-engine-service:1.0.0 pong/scoreboard-service:1.0.0 | sudo k3s ctr images import -

# Eller ladda lokala images till kind (om du kör kind)
kind load docker-image pong/api-gateway:1.0.0 pong/game-engine-service:1.0.0 pong/scoreboard-service:1.0.0

# Driftsätt i Kubernetes
kubectl apply -f k8s/namespace.yaml
kubectl apply -f k8s/

# Kontrollera att alla poddar är Running/Ready
kubectl -n pong-microservices get pods,svc,ingress

# Exponera lokalt + via Tailscale Funnel
kubectl -n pong-microservices port-forward svc/api-gateway 8080:80
tailscale funnel 8080
```
