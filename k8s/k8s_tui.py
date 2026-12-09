#!/usr/bin/env python3
"""Glow TUI for inspecting and practicing on the local K3s cluster.

Python 3 stdlib only. Uses glow_tui.py and giana_chip.py in the same folder.
"""

from __future__ import annotations

import json
import subprocess
import sys
from typing import Any

from glow_tui import (
    ChiptunePlayer,
    MenuItem,
    Theme,
    render_diesel_banner,
    run_menu,
    run_submenu,
)

MACHINE = "K3s Kluster"
OS_LABEL = "Kubernetes · Tailscale"
HOST = "mbp2013 + hp15"

POD_EXPLANATIONS: list[tuple[str, str]] = [
    ("coredns", "Intern DNS: översätter Service-namn till kluster-IP."),
    ("helm-install-", "Engångsjobb (Job) som installerade K3s-tillägg vid start. Completed = klar!"),
    ("local-path-provisioner", "Skapar lokal disklagring (PersistentVolumes) på noderna."),
    ("metrics-server", "Samlar CPU/RAM-mätvärden för kubectl top och autoskalning."),
    ("svclb-traefik", "K3s inbyggda lastbalanserare (DaemonSet — en pod på varje nod)."),
    ("traefik", "Ingress-controller som tar emot HTTP/HTTPS-trafik utifrån."),
    ("hello-k8s", "Din övnings-Deployment (nginx) fördelad över klustret."),
]


def explain_pod(name: str, phase: str) -> str:
    """Return a short Swedish explanation for a pod name and phase."""
    for prefix, desc in POD_EXPLANATIONS:
        if name.startswith(prefix):
            return desc
    if phase == "Succeeded":
        return "Engångsjobb som har kört klart (Completed)."
    return "Applikationspod som körs i klustret."


def run_kubectl(args: list[str], timeout: int = 8) -> tuple[bool, str, str]:
    """Run kubectl with args and return (ok, stdout, stderr)."""
    try:
        res = subprocess.run(
            ["kubectl", *args],
            capture_output=True,
            text=True,
            timeout=timeout,
            check=False,
        )
        return res.returncode == 0, res.stdout, res.stderr.strip()
    except (OSError, subprocess.TimeoutExpired) as exc:
        return False, "", str(exc)


def fetch_json(args: list[str]) -> dict[str, Any] | None:
    """Run kubectl ... -o json and parse the response."""
    ok, out, _ = run_kubectl([*args, "-o", "json"])
    if not ok or not out:
        return None
    try:
        return json.loads(out)
    except json.JSONDecodeError:
        return None


def parse_nodes(data: dict[str, Any] | None) -> list[dict[str, str]]:
    """Extract concise node info from kubectl get nodes -o json."""
    if not data:
        return []
    nodes: list[dict[str, str]] = []
    for item in data.get("items", []):
        meta = item.get("metadata", {})
        status = item.get("status", {})
        info = status.get("nodeInfo", {})
        labels = meta.get("labels", {})
        role = "control-plane" if "node-role.kubernetes.io/control-plane" in labels else "worker"
        ready = "NotReady"
        for cond in status.get("conditions", []):
            if cond.get("type") == "Ready" and cond.get("status") == "True":
                ready = "Ready"
                break
        ip = "-"
        for addr in status.get("addresses", []):
            if addr.get("type") == "InternalIP":
                ip = addr.get("address", "-")
                break
        nodes.append(
            {
                "name": meta.get("name", "?"),
                "role": role,
                "ready": ready,
                "ip": ip,
                "version": info.get("kubeletVersion", "?"),
                "runtime": info.get("containerRuntimeVersion", "?"),
            }
        )
    return nodes


def parse_pods(data: dict[str, Any] | None) -> list[dict[str, str]]:
    """Extract concise pod info from kubectl get pods -A -o json."""
    if not data:
        return []
    pods: list[dict[str, str]] = []
    for item in data.get("items", []):
        meta = item.get("metadata", {})
        spec = item.get("spec", {})
        status = item.get("status", {})
        phase = status.get("phase", "Unknown")
        statuses = status.get("containerStatuses", [])
        total = len(statuses) or len(spec.get("containers", []))
        ready_count = sum(1 for cs in statuses if cs.get("ready"))
        restarts = sum(int(cs.get("restartCount", 0)) for cs in statuses)
        display_status = "Completed" if phase == "Succeeded" else phase
        pods.append(
            {
                "namespace": meta.get("namespace", "?"),
                "name": meta.get("name", "?"),
                "ready": f"{ready_count}/{total}",
                "status": display_status,
                "phase": phase,
                "restarts": str(restarts),
                "ip": status.get("podIP", "-"),
                "node": spec.get("nodeName", "-"),
            }
        )
    return pods


def probe() -> tuple[bool, str, str, list[dict[str, str]], list[dict[str, str]]]:
    """Probe nodes and pods for the status banner."""
    nodes = parse_nodes(fetch_json(["get", "nodes"]))
    pods = parse_pods(fetch_json(["get", "pods", "-A"]))
    if not nodes:
        return False, "?", "0 noder", [], []
    ver = nodes[0]["version"]
    ready_n = sum(1 for n in nodes if n["ready"] == "Ready")
    return True, ver, f"{ready_n}/{len(nodes)} noder Ready", nodes, pods


def render_status(t: Theme) -> bool:
    """Banner + numbered checks. Return True when cluster is healthy."""
    t.init_terminal()
    ok, k8s_ver, node_summary, nodes, pods = probe()
    render_diesel_banner(t, MACHINE, OS_LABEL, "k8s-lab", HOST, k8s_ver, node_summary)

    t.step("1/2", "Klusternoder")
    t.what("Kontrollerar att control-plane och worker-noder svarar via kubectl.")
    if not ok:
        t.fail("Kunde inte nå klustret med kubectl.")
        return False
    all_ready = True
    for n in nodes:
        msg = f"{n['name']} ({n['role']}, {n['ip']}) — {n['ready']}"
        if n["ready"] == "Ready":
            t.ok(msg)
        else:
            t.fail(msg)
            all_ready = False

    t.step("2/2", "Poddar i klustret")
    t.what("Sammanfattar körande poddar, avslutade jobb och eventuella fel.")
    running = sum(1 for p in pods if p["phase"] == "Running")
    completed = sum(1 for p in pods if p["phase"] == "Succeeded")
    other = [p for p in pods if p["phase"] not in ("Running", "Succeeded")]
    t.ok(f"{running} Running · {completed} Completed (engångsjobb)")
    for p in other:
        t.warn(f"{p['namespace']}/{p['name']} har status {p['status']}")
    t.line("")
    return all_ready and not other


def show_pods_explained(t: Theme) -> bool:
    """Format kubectl get pods -A -o wide with Swedish explanations."""
    t.step("Poddar", "kubectl get pods -A -o wide (formaterad)")
    t.what("Visar varje pod, vilken nod den körs på och vad den gör.")
    pods = parse_pods(fetch_json(["get", "pods", "-A"]))
    if not pods:
        t.fail("Hittade inga poddar (eller fel vid kubectl).")
        return False

    t.line("")
    for p in pods:
        if p["phase"] == "Running":
            badge = f"{t.mint}● Running  {t.fg_light}"
        elif p["phase"] == "Succeeded":
            badge = f"{t.cyan}✔ Completed{t.fg_light}"
        elif p["phase"] == "Pending":
            badge = f"{t.gold}◌ Pending  {t.fg_light}"
        else:
            badge = f"{t.red}✘ {p['status']:<9}{t.fg_light}"

        t.line(
            f"  {badge} {t.bold}{p['name']}{t.reset}{t.bg_dark}{t.fg_light} "
            f"{t.dim}[{p['namespace']} · {p['ready']} · {p['node']} · {p['ip']}]{t.reset}"
        )
        t.line(f"      {t.purple}↳{t.fg_light} {explain_pod(p['name'], p['phase'])}")
    t.divider()
    t.line(f"  {t.gold}Tips:{t.fg_light} '0/1 Completed' på helm-install-* är helt normalt — de installerade")
    t.line("  Traefik/Gateway API vid klusterstart och avslutades sedan.")
    t.line(f"  {t.cyan}svclb-traefik{t.fg_light} har 2/2 på BÅDA noderna eftersom det är ett DaemonSet.")
    t.line("")
    return False


def show_nodes(t: Theme) -> bool:
    """Show cluster nodes with IP and container runtime."""
    t.step("Noder", "kubectl get nodes -o wide")
    nodes = parse_nodes(fetch_json(["get", "nodes"]))
    if not nodes:
        t.fail("Kunde inte läsa noder.")
        return False
    for n in nodes:
        line = f"{n['name']} · {n['role']} · {n['ip']} · {n['runtime']}"
        if n["ready"] == "Ready":
            t.ok(line)
        else:
            t.fail(line)
    t.line("")
    return False


def confirm_yn(t: Theme, prompt: str) -> bool:
    """Ask j/N confirmation, default No."""
    sys.stdout.write(f"  {t.gold}{prompt} [j/N]: {t.reset}")
    sys.stdout.flush()
    try:
        ans = input().strip().lower()
    except EOFError:
        return False
    return ans in ("j", "ja", "y", "yes")


def create_hello_deployment(t: Theme) -> bool:
    ok, out, err = run_kubectl(
        ["create", "deployment", "hello-k8s", "--image=nginx:alpine", "--replicas=4"]
    )
    if ok:
        t.ok(out.strip() or "Skapade deployment hello-k8s (4 repliker).")
    else:
        t.warn(err or "Kunde inte skapa hello-k8s (finns den redan?).")
    return False


def kill_one_hello_pod(t: Theme) -> bool:
    if not confirm_yn(t, "Vill du döda en hello-k8s-pod för att testa self-healing?"):
        t.what("Avbrutet.")
        return False
    pods = [
        p for p in parse_pods(fetch_json(["get", "pods", "-l", "app=hello-k8s"]))
        if p["phase"] == "Running"
    ]
    if not pods:
        t.warn("Ingen körande hello-k8s-pod hittades. Skapa deploymenten först.")
        return False
    target = pods[0]["name"]
    ok, out, err = run_kubectl(["delete", "pod", target])
    if ok:
        t.ok(f"Dödade {target} — Deployment startar nu en ny pod automatiskt!")
    else:
        t.fail(err)
    return False


def expose_hello_service(t: Theme) -> bool:
    ok, out, err = run_kubectl(
        ["expose", "deployment", "hello-k8s", "--port=80", "--type=NodePort"]
    )
    if not ok and "already exists" not in err:
        t.warn(err)
        return False
    svc = fetch_json(["get", "svc", "hello-k8s"])
    if svc:
        ports = svc.get("spec", {}).get("ports", [])
        node_port = ports[0].get("nodePort", "?") if ports else "?"
        t.ok(f"Service hello-k8s exponerad på NodePort {node_port}.")
        t.what(f"Testa i webbläsaren: http://100.95.125.62:{node_port}")
    return False


def cleanup_hello(t: Theme) -> bool:
    if not confirm_yn(t, "Ta bort deployment och service för hello-k8s?"):
        t.what("Avbrutet.")
        return False
    for kind in ("deployment", "svc"):
        ok, out, err = run_kubectl(["delete", kind, "hello-k8s", "--ignore-not-found"])
        if ok:
            t.ok(out.strip() or f"Tog bort {kind}/hello-k8s.")
        else:
            t.warn(err)
    return False


def main() -> int:
    t = Theme()
    player = ChiptunePlayer()

    def status() -> bool:
        if render_status(t):
            player.start()
        return False

    def music() -> bool:
        if not player.start():
            t.warn("Hittar inte giana_chip.py.")
        return False

    def practice_menu() -> bool:
        sub_items = [
            MenuItem("1", "Skapa hello-k8s (4 repliker)", "mint", lambda: create_hello_deployment(t)),
            MenuItem("2", "Döda en pod (testa self-healing)", "gold", lambda: kill_one_hello_pod(t)),
            MenuItem("3", "Exponera hello-k8s med NodePort", "cyan", lambda: expose_hello_service(t)),
            MenuItem("4", "Städa upp hello-k8s", "orange", lambda: cleanup_hello(t)),
        ]
        return run_submenu(t, "Öva: Deployments & Services", sub_items)

    ok = render_status(t)
    items = [
        MenuItem("1", "Visa poddar formaterat + förklaring  [Enter]", "mint", lambda: show_pods_explained(t)),
        MenuItem("2", "Visa noder & IP-adresser", "cyan", lambda: show_nodes(t)),
        MenuItem("3", "Öva: Deployments & Services  ▸", "gold", practice_menu),
        MenuItem("4", "Uppdatera status", "cyan", status),
        MenuItem("8", "Spela musiken igen", "purple", music),
        MenuItem("9", "Avsluta", "red", lambda: True),
    ]
    return run_menu(t, "Vad vill du göra?", items, player, autoplay=ok)


if __name__ == "__main__":
    sys.exit(main())
