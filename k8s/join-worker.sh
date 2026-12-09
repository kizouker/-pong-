#!/usr/bin/env bash
# Join a Linux node to the home k3s cluster as a worker (agent). Run it from the M4.
# Usage: ./join-worker.sh <ssh-host> <tailscale-ip-of-worker>
# Example: ./join-worker.sh hp15-ts 100.117.129.49
# It may ask for the worker's sudo password (ssh -t).
set -euo pipefail

WORKER="${1:?ssh host of the worker, e.g. hp15-ts}"
WORKER_IP="${2:?tailscale IP of the worker}"
SERVER_HOST="mx13-ts"
SERVER_IP="100.95.125.62"

# The join token lives on the server and is only readable with sudo.
TOKEN=$(ssh "$SERVER_HOST" 'sudo cat /var/lib/rancher/k3s/server/node-token')

ssh -t "$WORKER" "curl -sfL https://get.k3s.io | sudo K3S_URL=https://${SERVER_IP}:6443 K3S_TOKEN=${TOKEN} INSTALL_K3S_EXEC='agent --node-ip ${WORKER_IP} --flannel-iface tailscale0' sh -"

echo "Waiting for the node to register..."
sleep 20
kubectl get nodes -o wide
