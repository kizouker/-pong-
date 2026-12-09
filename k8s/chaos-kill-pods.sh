#!/usr/bin/env bash
# Delete one random pong pod every INTERVAL seconds and log it.
# Usage: ./chaos-kill-pods.sh [namespace] [interval_seconds] [rounds]
# Stop with Ctrl+C. Only touches pods labelled part-of=pong.
set -euo pipefail

NS="${1:-pong}"
INTERVAL="${2:-30}"
ROUNDS="${3:-10}"
LOG="chaos-$(date +%Y%m%d-%H%M%S).log"

echo "Chaos in namespace '$NS': $ROUNDS rounds, every ${INTERVAL}s. Log: $LOG"

for ((i = 1; i <= ROUNDS; i++)); do
  # Pick a random running pod that belongs to pong.
  pod=$(kubectl get pods -n "$NS" -l app.kubernetes.io/part-of=pong \
        --field-selector=status.phase=Running -o name | awk 'BEGIN{srand()} {a[NR]=$0} END{if (NR) print a[int(rand()*NR)+1]}')

  if [[ -z "$pod" ]]; then
    echo "$(date +%T) round $i: no running pods found" | tee -a "$LOG"
  else
    node=$(kubectl get -n "$NS" "$pod" -o jsonpath='{.spec.nodeName}')
    echo "$(date +%T) round $i: deleting $pod on $node" | tee -a "$LOG"
    kubectl delete -n "$NS" "$pod" --wait=false >/dev/null
  fi

  sleep "$INTERVAL"
  kubectl get pods -n "$NS" -o wide --no-headers \
    | awk '{print "   ", $1, $3, $7}' | tee -a "$LOG"
done

echo "Done. Read $LOG"
