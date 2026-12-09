#!/usr/bin/env python
# The Great Giana Sisters (C64 SID style) chiptune for local TUI playback.
# Works on both macOS (afplay) and Linux (pw-play / aplay).
import os
import platform
import struct
import subprocess
import wave

SAMPLE_RATE = 22050
BPM = 138.0
STEP = 60.0 / BPM / 4.0  # 16th-note step

NOTES = {
    "R": 0.0,
    "E2": 82.41, "F2": 87.31, "G2": 98.00, "G#2": 103.83, "A2": 110.00, "B2": 123.47,
    "C3": 130.81, "D3": 146.83, "E3": 164.81, "F3": 174.61, "G3": 196.00, "G#3": 207.65, "A3": 220.00, "B3": 246.94,
    "C4": 261.63, "D4": 293.66, "E4": 329.63, "F4": 349.23, "G4": 392.00, "G#4": 415.30, "A4": 440.00, "B4": 493.88,
    "C5": 523.25, "D5": 587.33, "E5": 659.25, "F5": 698.46, "G5": 783.99, "A5": 880.00,
}

# Giana Sisters C64 SID theme (A minor, 8 bars = 128 steps)
LEAD = [
    # Bar 1: Am
    ("A4", 2), ("C5", 2), ("E5", 4), ("A5", 2), ("G5", 2), ("E5", 4),
    # Bar 2: F -> G
    ("F5", 2), ("E5", 2), ("D5", 2), ("C5", 2), ("D5", 4), ("B4", 4),
    # Bar 3: Am
    ("A4", 2), ("C5", 2), ("E5", 4), ("A5", 2), ("G5", 2), ("E5", 4),
    # Bar 4: G -> Am
    ("F5", 2), ("E5", 2), ("D5", 2), ("B4", 2), ("C5", 4), ("A4", 4),
    # Bar 5: B-section (C -> G)
    ("E5", 3), ("E5", 1), ("G5", 2), ("E5", 2), ("D5", 3), ("D5", 1), ("G5", 2), ("D5", 2),
    # Bar 6: Am -> F
    ("C5", 3), ("C5", 1), ("E5", 2), ("C5", 2), ("A4", 2), ("C5", 2), ("F5", 4),
    # Bar 7: Fast SID arpeggios (G -> E7)
    ("G4", 1), ("B4", 1), ("D5", 1), ("G5", 1), ("D5", 1), ("B4", 1), ("G4", 1), ("D5", 1),
    ("E4", 1), ("G#4", 1), ("B4", 1), ("E5", 1), ("B4", 1), ("G#4", 1), ("E4", 1), ("B4", 1),
    # Bar 8: Am cadence
    ("A4", 1), ("C5", 1), ("E5", 1), ("A5", 1), ("E5", 2), ("C5", 2), ("A4", 8),
]

BASS = [
    ("A2", 2), ("A3", 2), ("A2", 2), ("A3", 2), ("A2", 2), ("A3", 2), ("A2", 2), ("A3", 2),
    ("F2", 2), ("F3", 2), ("F2", 2), ("F3", 2), ("G2", 2), ("G3", 2), ("G2", 2), ("G3", 2),
    ("A2", 2), ("A3", 2), ("A2", 2), ("A3", 2), ("A2", 2), ("A3", 2), ("A2", 2), ("A3", 2),
    ("F2", 2), ("F3", 2), ("G2", 2), ("G3", 2), ("A2", 2), ("A3", 2), ("A2", 2), ("A3", 2),
    ("C3", 2), ("C4", 2), ("C3", 2), ("C4", 2), ("G2", 2), ("G3", 2), ("G2", 2), ("G3", 2),
    ("A2", 2), ("A3", 2), ("A2", 2), ("A3", 2), ("F2", 2), ("F3", 2), ("F2", 2), ("F3", 2),
    ("G2", 2), ("G3", 2), ("G2", 2), ("G3", 2), ("E2", 2), ("E3", 2), ("E2", 2), ("E3", 2),
    ("A2", 2), ("A3", 2), ("A2", 2), ("A3", 2), ("A2", 4), ("A3", 4),
]


def expand_track(track):
    out = []
    for name, steps in track:
        freq = NOTES[name]
        n = int(SAMPLE_RATE * STEP * steps)
        out.append((freq, n))
    return out


def main():
    lead_seq = expand_track(LEAD)
    bass_seq = expand_track(BASS)
    total_samples = sum(n for _, n in lead_seq)

    lead_buf = []
    for freq, n in lead_seq:
        for i in range(n):
            if freq == 0.0:
                lead_buf.append(0.0)
            else:
                env = min(1.0, i / 70.0) * max(0.0, 1.0 - (i / float(n)) * 0.45)
                phase = (i * freq / SAMPLE_RATE) % 1.0
                val = 1.0 if phase < 0.22 else -1.0  # C64 SID pulse wave
                lead_buf.append(val * env * 0.13)

    bass_buf = []
    for freq, n in bass_seq:
        for i in range(n):
            if freq == 0.0:
                bass_buf.append(0.0)
            else:
                env = max(0.0, 1.0 - (i / float(n)) * 0.6)
                phase = (i * freq / SAMPLE_RATE) % 1.0
                val = 1.0 if phase < 0.5 else -1.0
                bass_buf.append(val * env * 0.10)

    out_path = "/tmp/giana.wav"
    wf = wave.open(out_path, "wb")
    wf.setnchannels(1)
    wf.setsampwidth(2)
    wf.setframerate(SAMPLE_RATE)
    frames = bytearray()
    for i in range(total_samples):
        s = lead_buf[i] + (bass_buf[i] if i < len(bass_buf) else 0.0)
        s = max(-0.95, min(0.95, s))
        frames.extend(struct.pack("<h", int(s * 32767)))
    wf.writeframes(bytes(frames))
    wf.close()

    os_name = platform.system()
    if os_name == "Darwin":
        subprocess.call(["afplay", "-v", "0.25", out_path])
    elif os_name == "Linux":
        with open(os.devnull, "w") as devnull:
            has_pw = subprocess.call(["which", "pw-play"], stdout=devnull, stderr=devnull) == 0
        if has_pw:
            subprocess.call(["pw-play", "--volume=0.25", out_path])
        else:
            subprocess.call(["aplay", "-q", out_path])
    else:
        print("Unsupported OS for audio playback: " + os_name)
    if os.path.exists(out_path):
        os.remove(out_path)


if __name__ == "__main__":
    main()
