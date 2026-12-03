#!/usr/bin/env python3
"""
Makes the four break-reminder chimes (eyes, water, wrists, neck) as 16-bit mono WAV files.

Calm and short (under 1.2 s), soft bell tones, no harsh attack. Each type has its own shape so you
can tell them apart without looking:
- eyes:   two soft bell notes falling (look up, then far away)
- water:  two quick rising "drops"
- wrists: three light taps
- neck:   a slow rising three-note stretch

Run from the repo root:  python3 docs/sounds/make_nudge_chimes.py
Writes to androidWidgets/src/main/res/raw/ and iosApp/iosApp/Sounds/.
"""
import math
import os
import struct
import wave

RATE = 44_100
PEAK = 0.42  # a reminder, so a little louder than the in-app chimes (0.28), still soft
OUT_DIRS = ["androidWidgets/src/main/res/raw", "iosApp/iosApp/Sounds"]


def bell(t, onset, freq, decay):
    """A soft bell partial: fundamental + quiet octave + quieter fifth above, smooth 10 ms attack."""
    dt = t - onset
    if dt <= 0:
        return 0.0
    env = min(dt / 0.010, 1.0) * math.exp(-dt * decay)
    w = 2 * math.pi * freq * dt
    return (math.sin(w) + 0.22 * math.sin(2 * w) + 0.08 * math.sin(3 * w)) * env


def chirp(t, onset, f0, f1, length):
    """A short pitch-rising drop."""
    dt = t - onset
    if dt <= 0 or dt > length:
        return 0.0
    p = dt / length
    # Phase of a tone whose pitch rises from f0 to f1 along p^2.
    phase = 2 * math.pi * (f0 * dt + (f1 - f0) * dt * p * p / 3)
    env = min(dt / 0.006, 1.0) * math.exp(-dt * 18)
    return math.sin(phase) * env


def render(duration, fn):
    n = int(RATE * duration)
    samples = [fn(i / RATE) for i in range(n)]
    peak = max(abs(s) for s in samples) or 1.0
    fade = int(RATE * 0.06)
    out = []
    for i, s in enumerate(samples):
        g = 1.0 if i < n - fade else (n - i) / fade
        out.append(int(max(-1.0, min(1.0, s / peak * PEAK * g)) * 32767))
    return out


CHIMES = {
    "nudge_eyes": render(1.1, lambda t: bell(t, 0.0, 784.0, 4.5) + bell(t, 0.22, 587.3, 4.0)),
    "nudge_water": render(0.75, lambda t: chirp(t, 0.0, 620, 1240, 0.16) + 0.8 * chirp(t, 0.20, 700, 1400, 0.16)),
    "nudge_wrists": render(0.9, lambda t: sum(bell(t, 0.13 * k, f, 9.0) for k, f in enumerate([659.3, 659.3, 784.0]))),
    "nudge_neck": render(1.2, lambda t: sum(bell(t, 0.20 * k, f, 3.8) for k, f in enumerate([392.0, 523.3, 659.3]))),
}

for d in OUT_DIRS:
    os.makedirs(d, exist_ok=True)
    for name, pcm in CHIMES.items():
        with wave.open(os.path.join(d, name + ".wav"), "wb") as w:
            w.setnchannels(1)
            w.setsampwidth(2)
            w.setframerate(RATE)
            w.writeframes(struct.pack("<%dh" % len(pcm), *pcm))
print("wrote", ", ".join(CHIMES), "to", ", ".join(OUT_DIRS))
