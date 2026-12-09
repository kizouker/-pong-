# Prompt: Kafka in k3s (for Antigravity)

Time box: 1 hour. Stop and report when the hour is up, even if not done.

## Context

Project: Pong microservices on a home k3s cluster over Tailscale. Read `k8s/PLAN.md` first.
- Control plane: `mbp2013` (Ubuntu, 16 GB). kubectl runs from my Mac.
- Decision 2026-12-07: Kafka replaces RabbitMQ. Run it with the **Strimzi** operator,
  **KRaft mode** (no ZooKeeper), **single broker** on mbp2013, about 1–2 GB RAM.
- Later: `game-session` publishes `match-finished` to topic `pong.match-finished`,
  `scoreboard` consumes it with `spring-kafka`.

## Task (today: only the infrastructure)

1. Create namespace `kafka` and install the Strimzi operator (latest stable, via its install YAML or Helm).
2. Create a `Kafka` + `KafkaNodePool` resource: 1 node with roles controller+broker, KRaft,
   ephemeral storage is fine for now, memory requests/limits small enough for mbp2013.
3. Create a `KafkaTopic` `pong.match-finished` (3 partitions, replication 1).
4. Verify: start a console producer and consumer pod in the cluster, send "hello", see it arrive.
5. Put all manifests in `k8s/kafka/` and add a short `k8s/kafka/README.md` with the exact commands
   to apply, verify and delete.

## Rules

- Don't touch other namespaces or existing Deployments.
- No git push. Local commits only on a new branch `claude/kafka-strimzi`.
- Show each kubectl command before running it.
- If something fails twice, stop and explain instead of trying random fixes.
- Code, comments and docs in English.

## Done when

- `kubectl get kafka -n kafka` shows Ready.
- The hello message went from producer to consumer.
- `k8s/kafka/` contains the manifests and README.
