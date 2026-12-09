#!/usr/bin/env python3
"""Shared Glow-theme TUI, Diesel ASCII banner, volume, and chiptune helpers.

Python 3 stdlib only — works on macOS (Sequoia/Catalina) and Ubuntu Linux.
Can be reused by both mbp2013 and mbp2017 status/menu scripts.
"""

from __future__ import annotations

import os
import platform
import shutil
import signal
import subprocess
import sys
from collections.abc import Callable
from dataclasses import dataclass
from pathlib import Path


def _use_color() -> bool:
    return sys.stdout.isatty() and not os.environ.get("NO_COLOR")


class Theme:
    """Glow 256-color palette matching mbp2013_status.sh / mbp2013_menu.sh."""

    def __init__(self, enabled: bool | None = None) -> None:
        on = _use_color() if enabled is None else enabled
        if on:
            self.bold = "\033[1m"
            self.dim = "\033[2m"
            self.bg_dark = "\033[48;5;234m"
            self.fg_light = "\033[38;5;252m"
            self.cyan = "\033[38;5;51m"
            self.pink = "\033[38;5;213m"
            self.purple = "\033[38;5;141m"
            self.mint = "\033[38;5;84m"
            self.gold = "\033[38;5;227m"
            self.orange = "\033[38;5;208m"
            self.red = "\033[38;5;197m"
            self.fur = "\033[38;5;246m"
            self.peach = "\033[38;5;216m"
            self.badge = "\033[38;5;117m"
            self.clr_eol = "\033[K"
            self.reset = "\033[0m"
        else:
            self.bold = self.dim = self.bg_dark = self.fg_light = ""
            self.cyan = self.pink = self.purple = self.mint = ""
            self.gold = self.orange = self.red = self.fur = ""
            self.peach = self.badge = self.clr_eol = self.reset = ""

    def init_terminal(self) -> None:
        if self.bg_dark:
            sys.stdout.write("\033]11;#11121a\007\033]10;#e4e4e7\007")
            sys.stdout.flush()

    def line(self, text: str = "") -> None:
        sys.stdout.write(
            f"{self.bg_dark}{self.fg_light}{text}{self.clr_eol}{self.reset}\n"
        )

    def ok(self, text: str) -> None:
        self.line(f"  {self.mint}✔{self.fg_light} {text}")

    def warn(self, text: str) -> None:
        self.line(f"  {self.gold}⚠{self.fg_light} {text}")

    def fail(self, text: str) -> None:
        self.line(f"  {self.red}✘{self.fg_light} {text}")

    def step(self, num: str, title: str) -> None:
        self.line("")
        self.line(f"{self.bold}{self.purple}[{num}]{self.fg_light} {self.bold}{title}")

    def what(self, text: str) -> None:
        self.line(f"  {self.dim}{text}")

    def divider(self, width: int = 60) -> None:
        self.line(f"{self.purple}{'─' * width}")


def render_diesel_banner(
    t: Theme,
    machine_label: str,
    os_label: str,
    mode: str,
    host: str,
    os_ver: str,
    uptime_str: str,
) -> None:
    """Render the Diesel ASCII mascot alongside the Glow header card."""
    header_text = f"{machine_label} · {os_label} ({mode})"
    inner_w = max(38, len(header_text) + 4)
    border = "─" * inner_w
    title_line = (
        f"{t.bold}{t.pink}{machine_label} {t.dim}· "
        f"{t.bold}{t.cyan}{os_label}  {t.dim}({mode})"
    )
    pad = " " * max(0, inner_w - len(header_text) - 2)

    t.line("")
    t.line(f"     {t.fur}|\\         /|")
    t.line(
        f"     {t.fur}|{t.peach}▲{t.fur}\\_______/{t.peach}▲{t.fur}|         {t.cyan}╭{border}╮"
    )
    t.line(
        f"     {t.fur}|  \\ {t.purple}v v{t.fur} /  |         {t.cyan}│  {title_line}{pad}{t.cyan}│"
    )
    t.line(
        f"     {t.fur}|  {t.gold}■{t.fur}  {t.peach}ᴥ{t.fur}  {t.gold}■{t.fur}  |   _     {t.cyan}╰{border}╯"
    )
    t.line(
        f"     {t.fur}|   \\___/   |  ( )    {t.dim}Host:   {t.bold}{t.fg_light}{host}"
    )
    t.line(
        f"     {t.fur}|{t.orange}═══════{t.red}■{t.orange}═══{t.fur}|  / /    "
        f"{t.dim}OS:     {t.cyan}{os_ver}   {t.dim}Uptime: {t.fg_light}{uptime_str}"
    )
    t.line(f"     {t.fur}|  {t.badge}[ >_ ]{t.fur}   |_/ /")
    t.line(f"     {t.fur}|___________|__/")
    t.line(f"      {t.peach}▀▀{t.bg_dark}     {t.peach}▀▀")


def get_volume() -> str:
    """Return current system output volume percentage as string, or '?'."""
    system = platform.system()
    if system == "Darwin":
        res = subprocess.run(
            ["osascript", "-e", "output volume of (get volume settings)"],
            capture_output=True,
            text=True,
            check=False,
        )
        return res.stdout.strip() or "?"
    if system == "Linux" and shutil.which("pactl"):
        res = subprocess.run(
            ["pactl", "get-sink-volume", "@DEFAULT_SINK@"],
            capture_output=True,
            text=True,
            check=False,
        )
        for token in res.stdout.split():
            if token.endswith("%"):
                return token.rstrip("%")
    return "?"


def get_muted() -> str:
    """Return 'true' or 'false' for system output mute state."""
    system = platform.system()
    if system == "Darwin":
        res = subprocess.run(
            ["osascript", "-e", "output muted of (get volume settings)"],
            capture_output=True,
            text=True,
            check=False,
        )
        return res.stdout.strip() or "false"
    if system == "Linux" and shutil.which("pactl"):
        res = subprocess.run(
            ["pactl", "get-sink-mute", "@DEFAULT_SINK@"],
            capture_output=True,
            text=True,
            check=False,
        )
        return "true" if "yes" in res.stdout.lower() else "false"
    return "false"


def set_volume_delta(t: Theme, delta: int) -> None:
    """Adjust system output volume by delta (-100..100) and unmute."""
    cur = get_volume()
    if not cur.isdigit():
        t.warn("Kunde inte läsa systemvolymen.")
        return
    nxt = max(0, min(100, int(cur) + delta))
    system = platform.system()
    if system == "Darwin":
        subprocess.run(
            [
                "osascript",
                "-e",
                "set volume output muted false",
                "-e",
                f"set volume output volume {nxt}",
            ],
            capture_output=True,
            check=False,
        )
    elif system == "Linux" and shutil.which("pactl"):
        subprocess.run(["pactl", "set-sink-mute", "@DEFAULT_SINK@", "0"], check=False)
        subprocess.run(
            ["pactl", "set-sink-volume", "@DEFAULT_SINK@", f"{nxt}%"], check=False
        )
    sys.stdout.write(f"  {t.cyan}♪{t.reset} Volym satt till {t.bold}{nxt}%{t.reset}\n")
    sys.stdout.flush()


class ChiptunePlayer:
    """Manages background playback of giana_chip.py and clean shutdown."""

    def __init__(self, script_path: Path | None = None) -> None:
        self.script_path = script_path or (
            Path(__file__).resolve().parent / "giana_chip.py"
        )
        self._proc: subprocess.Popen[bytes] | None = None

    def available(self) -> bool:
        return self.script_path.is_file()

    def start(self) -> bool:
        self.stop()
        if not self.available():
            return False
        self._proc = subprocess.Popen(
            [sys.executable, str(self.script_path)],
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
            start_new_session=True,
        )
        return True

    def stop(self) -> None:
        if self._proc is not None:
            try:
                os.killpg(os.getpgid(self._proc.pid), signal.SIGTERM)
            except OSError:
                try:
                    self._proc.terminate()
                except OSError:
                    pass
            self._proc = None
        subprocess.run(
            ["pkill", "-f", "/tmp/giana.wav"],
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
            check=False,
        )


@dataclass
class MenuItem:
    key: str
    label: str
    color_attr: str
    action: Callable[[], bool]  # Return True to exit menu, False to stay


def _box_row(t: Theme, plain: str, colored: str, box_w: int) -> None:
    """One row inside the box; pads by the visible (uncolored) length."""
    pad = " " * max(0, box_w - len(plain))
    t.line(f"{t.purple}│{colored}{t.fg_light}{pad}{t.purple}│")


def _draw_box(t: Theme, title: str, items: list[MenuItem]) -> None:
    box_w = 58
    border = "─" * box_w
    vol_text = f"(Volym: {get_volume():>3}%, muted: {get_muted():<5})"
    t.line("")
    t.line(f"{t.purple}╭{border}╮")
    if len(f"  {title}   {vol_text}") <= box_w:
        _box_row(
            t,
            f"  {title}   {vol_text}",
            f"  {t.bold}{t.pink}{title}{t.reset}   {t.dim}{vol_text}{t.reset}",
            box_w,
        )
    else:
        _box_row(t, f"  {title}", f"  {t.bold}{t.pink}{title}{t.reset}", box_w)
    for item in items:
        c = getattr(t, item.color_attr, t.fg_light)
        _box_row(
            t,
            f"  [{item.key}] {item.label}",
            f"  {c}[{item.key}]{t.fg_light} {item.label}",
            box_w,
        )
    vol = "Höj / sänk volymen (+15% / -15%)"
    _box_row(t, f"  [+]/[-] {vol}", f"  {t.cyan}[+]/[-]{t.fg_light} {vol}", box_w)
    t.line(f"{t.purple}╰{border}╯")


def _menu_loop(
    t: Theme, title: str, items: list[MenuItem], default: str | None
) -> None:
    """Draw, read keys, run actions, redraw. Returns when an action returns True."""
    by_key = {item.key: item for item in items}
    keys = "/".join(item.key for item in items)
    hint = f" {t.dim}(Enter = {default}){t.reset}" if default else ""
    _draw_box(t, title, items)
    while True:
        sys.stdout.write(f"  {t.bold}{t.pink}Val [{keys}, +/-]{t.reset}{hint}: ")
        sys.stdout.flush()
        try:
            raw = input()
        except EOFError:
            return
        choice = raw.strip() or (default or "")
        if not choice:
            continue
        if choice in ("+", "-"):
            set_volume_delta(t, 15 if choice == "+" else -15)
            continue
        item = by_key.get(choice)
        if item is None:
            sys.stdout.write(
                f"  {t.red}Ogiltigt val:{t.reset} skriv {keys}, + eller -.\n"
            )
            sys.stdout.flush()
            continue
        if item.action():
            return
        _draw_box(t, title, items)  # android-management: redraw after each action


def run_menu(
    t: Theme,
    title: str,
    items: list[MenuItem],
    player: ChiptunePlayer,
    autoplay: bool = True,
    default: str | None = "1",
) -> int:
    """Render Glow-bordered TUI menu, play chiptune, and handle user input."""
    if not (sys.stdin.isatty() and sys.stdout.isatty()):
        return 0
    if autoplay:
        player.start()
    try:
        _menu_loop(t, title, items, default)
    finally:
        player.stop()
    return 0


def run_submenu(t: Theme, title: str, items: list[MenuItem]) -> bool:
    """Nested menu with [0] Tillbaka (also Enter). Always returns False."""
    if not (sys.stdin.isatty() and sys.stdout.isatty()):
        return False
    back = MenuItem("0", "Tillbaka", "red", lambda: True)
    _menu_loop(t, title, [*items, back], "0")
    return False


@dataclass
class Step:
    """One checked step in a process menu. state: ok / warn / fail / todo."""

    key: str
    label: str
    state: str
    detail: str
    action: Callable[[], bool]


STEP_ICONS = {
    "ok": ("✔", "mint"),
    "warn": ("⚠", "gold"),
    "fail": ("✘", "red"),
    "todo": ("·", "dim"),
}


def _first_open(steps: list[Step]) -> str | None:
    for s in steps:
        if s.state in ("fail", "todo"):
            return s.key
    return None


def _draw_process(
    t: Theme, title: str, steps: list[Step], extras: list[MenuItem], nxt: str | None
) -> None:
    box_w = 58
    border = "─" * box_w
    t.line("")
    t.line(f"{t.purple}╭{border}╮")
    done = sum(1 for s in steps if s.state == "ok")
    head = f"  {title}   {done}/{len(steps)} klara"
    _box_row(
        t,
        head,
        f"  {t.bold}{t.pink}{title}{t.reset}   {t.dim}{done}/{len(steps)} klara{t.reset}",
        box_w,
    )
    for s in steps:
        icon, color = STEP_ICONS.get(s.state, ("?", "fg_light"))
        c = getattr(t, color, t.fg_light)
        arrow = "▶" if s.key == nxt else " "
        label = f"{s.label:<20}"[:20]
        detail = s.detail[: box_w - 14 - len(label)]
        _box_row(
            t,
            f" {arrow}[{s.key}] {icon} {label} {detail}",
            f" {t.pink}{arrow}{t.fg_light}[{s.key}] {c}{icon}{t.fg_light} "
            f"{label} {t.dim}{detail}{t.reset}",
            box_w,
        )
    t.line(f"{t.purple}├{border}┤")
    for item in extras:
        c = getattr(t, item.color_attr, t.fg_light)
        _box_row(
            t,
            f"  [{item.key}] {item.label}",
            f"  {c}[{item.key}]{t.fg_light} {item.label}",
            box_w,
        )
    vol = f"Volym {get_volume()}% (+/-)"
    _box_row(t, f"  {vol}", f"  {t.dim}{vol}{t.reset}", box_w)
    t.line(f"{t.purple}╰{border}╯")


def run_process(
    t: Theme,
    title: str,
    build: Callable[[], list[Step]],
    extras: list[MenuItem],
    player: ChiptunePlayer,
    autoplay: bool = True,
) -> int:
    """Process menu: steps with checks (re-run after every action), Enter = next
    open step. `extras` are ordinary menu items (tools, music, quit)."""
    if not (sys.stdin.isatty() and sys.stdout.isatty()):
        return 0
    if autoplay:
        player.start()
    try:
        while True:
            sys.stdout.write(f"  {t.dim}Kontrollerar ...{t.reset}\n")
            sys.stdout.flush()
            steps = build()
            nxt = _first_open(steps)
            _draw_process(t, title, steps, extras, nxt)
            by_key = {s.key: s.action for s in steps}
            by_key.update({i.key: i.action for i in extras})
            keys = "/".join([*(s.key for s in steps), *(i.key for i in extras)])
            hint = f" {t.dim}(Enter = {nxt}, nästa steg){t.reset}" if nxt else ""
            while True:
                sys.stdout.write(f"  {t.bold}{t.pink}Val [{keys}]{t.reset}{hint}: ")
                sys.stdout.flush()
                try:
                    raw = input()
                except EOFError:
                    return 0
                choice = raw.strip() or (nxt or "")
                if choice in ("+", "-"):
                    set_volume_delta(t, 15 if choice == "+" else -15)
                    continue
                action = by_key.get(choice)
                if action is None:
                    if choice:
                        t.warn(f"Ogiltigt val. Skriv {keys}.")
                    continue
                break
            if action():
                return 0
    finally:
        player.stop()
