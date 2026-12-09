# Pong on Kubernetes (k3s over Tailscale): plan

Status: draft, 2026-12-07. Nothing deployed yet.

## Cluster

| Node | OS | Role | Tailscale IP |
|---|---|---|---|
| mbp2013 | Ubuntu 26.04, 16 GB | k3s server (control plane) | 100.95.125.62 |
| hp15ac100 | Ubuntu | worker | (start it, offline now) |
| mbp2017 | Ubuntu (installing) | worker | (later) |
| k53sv | Kali (network broken) | worker, later | 100.70.110.17 |
| ricks-mbp-m4 | macOS | kubectl + image registry `:5000` | 100.64.14.92 |

CNI: Flannel over `tailscale0`. Ingress controller: Traefik (built into k3s).

## Services

Decision 2026-12-07: no queue-based matchmaking. You play with friends you invite, so `matchmaking` becomes `invite`, and a new `friends` service holds the friend list.

```
Player ─HTTP/WebSocket─> [ gateway ]  Spring Cloud Gateway (/Users/raberg/kod/gateway), 2 replicas
                             │
     ┌──────────────┬────────┴───────┬────────────────┐
     ▼              ▼                ▼                ▼
 [ friends ]   [ invite ]     [ game-session ]  [ scoreboard ]
  friend list   match + one-   the game          results
                time link
```

Flow: pick a friend → `invite` creates a match and a one-time link (expires after 30 min) → you share it with the phone's share button (Web Share API, no SMS service) → friend opens it → both connect to `game-session` → result goes to `scoreboard`.

Start simple: `friends` and `invite` can be one `lobby` service first, split later to show scaling by function (Y-axis).

Each service = one Deployment (3 replicas) + one Service (stable name, e.g. `scoreboard:8080`).
Gateway routes: `/friends/**`, `/invite/**`, `/game/**`, `/score/**`.

Reaching it from outside: friends are not on the tailnet. Expose only the gateway with Tailscale Funnel; the rest of the cluster stays private.

## Messaging: Kafka

Decision 2026-12-07: use Kafka instead of RabbitMQ.

- `game-session` publishes a `match-finished` event to the topic `pong.match-finished`; `scoreboard` consumes it. More consumers (statistics, notifications) can be added later without touching game-session.
- Java side: start with **Spring for Apache Kafka** (`spring-kafka`: `KafkaTemplate`, `@KafkaListener`). Add **Spring Integration** later when EIP patterns are needed (router, splitter, aggregator, dead letter channel).
- In the cluster: run Kafka with the **Strimzi** operator (KRaft mode, no ZooKeeper), single broker on mbp2013 (needs ~1–2 GB RAM). Strimzi is the upstream of Red Hat's Streams for Apache Kafka on OpenShift.
- Chaos test idea: kill the scoreboard pod while matches finish; events wait in Kafka and are processed when it comes back.

## Spread replicas over nodes

Add to each Deployment so the 3 replicas land on different nodes:

```yaml
spec:
  template:
    spec:
      topologySpreadConstraints:
        - maxSkew: 1
          topologyKey: kubernetes.io/hostname
          whenUnsatisfiable: ScheduleAnyway
          labelSelector:
            matchLabels:
              app: scoreboard
```

Also add a `readinessProbe` (Spring Boot Actuator `/actuator/health/readiness`) so a Service only sends traffic to pods that are ready.

## Chaos test

Script: `chaos-kill-pods.sh`. It deletes one random pod every N seconds and logs what happens.

What to watch:

- `kubectl get pods -o wide -w`: a new pod starts, maybe on another node.
- Stateless services (friends, invite, scoreboard): no visible errors if replicas ≥ 2.
- **game-session is stateful**: a running match dies with its pod. That is the interesting finding. Fixes: keep match state in Redis, or let clients reconnect and resume.
- Harder test: drain or switch off a whole node (`kubectl drain <node> --ignore-daemonsets`) and see pods move.

## Steps

1. Install k3s server on mbp2013 (command in chat, 2026-12-07).
2. Join hp15ac100 and mbp2017 as agents.
3. kubeconfig on the M4, `kubectl get nodes`.
4. Allow the M4 registry (`/etc/rancher/k3s/registries.yaml` on each node, HTTP mirror).
5. Build images, push to `100.64.14.92:5000`.
6. Apply Deployments, Services, gateway, Ingress.
7. Run the chaos script.
