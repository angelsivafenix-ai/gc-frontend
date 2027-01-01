#!/usr/bin/env python3
"""
"Meia-noite" — 2ª trilha ORIGINAL do GC Frontend.

Vibe noturna: Ré menor (Dm→Bb→F→C), compassos de 6s (loop 24s),
arpejo mais ralo e cauda de reverb mais longa que "Cube Dreams".
Mesma engine de síntese (recorrência de fase, reverb circular).
Domínio público — synthesized by us, 100% original.
"""
import wave
import math
import array
import sys

SR = 44100
CHORD_DUR = 6.0
LOOP = 24.0
N = int(SR * LOOP)

# (root/baixo, [tons do arpejo]) — pads = arp/2 (Dm Bb F C)
CHORDS = [
    (73.42,  [293.66, 349.23, 440.00, 587.33]),   # Dm
    (58.27,  [233.08, 293.66, 349.23, 466.16]),   # Bb
    (43.65,  [174.61, 220.00, 261.63, 349.23]),   # F
    (65.41,  [261.63, 329.63, 392.00, 523.25]),   # C
]

L = [0.0] * N
R = [0.0] * N


def voice(freq, t0, dur, amp, pan, detune_cents=7.0, pluck=False, phase=0.7):
    start = int(t0 * SR)
    n = int(dur * SR)
    w = 2.0 * math.pi * freq / SR
    wd = 2.0 * math.pi * freq * (2.0 ** (detune_cents / 1200.0)) / SR
    cw, sw = math.cos(w), math.sin(w)
    cwd, swd = math.cos(wd), math.sin(wd)
    s1, c1 = math.sin(phase), math.cos(phase)
    s2, c2 = math.sin(phase + 1.1), math.cos(phase + 1.1)
    gl = math.cos((pan + 1.0) * math.pi / 4.0)
    gr = math.sin((pan + 1.0) * math.pi / 4.0)
    att = 0.04 if pluck else 2.0          # pads mais lentos (noturno)
    rel = 1.1 if pluck else 2.4           # decay mais longo
    for i in range(n):
        idx = (start + i) % N
        t = i / SR
        if pluck:
            env = math.exp(-2.2 * t) * min(1.0, t * 300.0)
        else:
            if t < att:
                env = t / att
            elif t > dur - rel:
                e = (dur - t) / rel
                env = e if e > 0.0 else 0.0
            else:
                env = 1.0
            env = env * env * (3.0 - 2.0 * env)
        v = (s1 + 0.7 * s2) * env * amp
        L[idx] += v * gl
        R[idx] += v * gr
        s1n = s1 * cw + c1 * sw
        c1 = c1 * cw - s1 * sw
        s1 = s1n
        s2n = s2 * cwd + c2 * swd
        c2 = c2 * cwd - s2 * swd
        s2 = s2n


def reverb_circular(buf, d1, d2, f1=0.38, f2=0.28):
    """Feedback mais alto que a trilha 1 — cauda longer/noturna."""
    maxd = max(d1, d2) + 2
    y = [0.0] * (N + maxd)
    for n in range(N + maxd):
        x = buf[n % N]
        v = x
        i1 = n - d1
        if i1 >= 0:
            v += f1 * y[i1]
        i2 = n - d2
        if i2 >= 0:
            v += f2 * y[i2]
        y[n] = v
    return y[:N]


def build():
    print("Sintetizando 'Meia-noite'…", flush=True)
    for ci, (root, arp) in enumerate(CHORDS):
        t0 = ci * CHORD_DUR
        pad_notes = [arp[0] / 2, arp[1] / 2, arp[2] / 2]
        for k, f in enumerate(pad_notes):
            voice(f, t0, CHORD_DUR + 2.4, 0.095, pan=(-0.6 + 0.6 * k), detune_cents=8 + 3 * k)
        voice(root / 2.0, t0, CHORD_DUR + 2.2, 0.10, pan=0.0, detune_cents=0.0, phase=0.2)
        # Arpejo ralo: 4 notas por compasso (1.5s), ciclo ascendente
        pattern = [0, 1, 2, 3]
        for step in range(4):
            f = arp[pattern[step]]
            voice(f, t0 + step * 1.5, 2.2, 0.04, pan=(-0.5 if step % 2 == 0 else 0.5),
                  pluck=True, phase=step * 0.41)
        # Brilhos distantes (muito baixinhos)
        voice(arp[3] * 2, t0 + 2.0, 2.5, 0.014, pan=0.35, pluck=True, phase=1.7)
        voice(arp[1] * 2, t0 + 5.0, 2.5, 0.012, pan=-0.3, pluck=True, phase=2.9)

    print("Reverb circular…", flush=True)
    Lr = reverb_circular(L, 9800, 15200)
    Rr = reverb_circular(R, 10700, 16800)

    peak = 0.0
    mixed = []
    for i in range(N):
        l = math.tanh((L[i] * 0.7 + Lr[i] * 0.5) * 1.25)
        r = math.tanh((R[i] * 0.7 + Rr[i] * 0.5) * 1.25)
        mixed.append((l, r))
        peak = max(peak, abs(l), abs(r))
    g = 0.85 / peak if peak > 0 else 1.0
    print(f"Pico={peak:.3f} ganho={g:.3f}", flush=True)

    out = sys.argv[1] if len(sys.argv) > 1 else "menu_theme2.wav"
    print(f"Escrevendo {out}…", flush=True)
    samples = array.array("h")
    for l, r in mixed:
        samples.append(int(max(-1.0, min(1.0, l * g)) * 32767))
        samples.append(int(max(-1.0, min(1.0, r * g)) * 32767))
    with wave.open(out, "wb") as w:
        w.setnchannels(2)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(samples.tobytes())
    print(f"OK: {out} ({LOOP}s estéreo {SR}Hz)")


if __name__ == "__main__":
    build()