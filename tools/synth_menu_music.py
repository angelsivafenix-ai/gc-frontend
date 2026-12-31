#!/usr/bin/env python3
"""
"Cube Dreams" — trilha ambiente ORIGINAL pros menus do GC Frontend.

Sintetizada 100% proceduralmente (domínio público, zero copyright):
- Progressão Am → F → C → G (8s cada = loop de 32s)
- Pads com 2 senoides levemente desafinadas (efeito chorus)
- Arpejo dedilhado + baixo + reverb circular (cauda casa com o loop!)
- Saída: WAV estéreo 44.1kHz 16-bit (depois converso pra OGG com ffmpeg)

Otimização: recorrência de fase (sen/cosseno incrementais) em vez de
math.sin() por amostra — senão seríamos milhões de chamadas lentas.
"""
import wave
import math
import array
import sys

SR = 44100
CHORD_DUR = 8.0
LOOP = 32.0
N = int(SR * LOOP)

# (baixo/root, [tons do arpejo uma oitava acima])
CHORDS = [
    (110.00, [220.00, 261.63, 329.63, 440.00]),   # Am
    (87.31,  [174.61, 220.00, 261.63, 349.23]),   # F
    (130.81, [261.63, 329.63, 392.00, 523.25]),   # C
    (98.00,  [196.00, 246.94, 293.66, 392.00]),   # G
]

L = [0.0] * N
R = [0.0] * N


def voice(freq, t0, dur, amp, pan, detune_cents=7.0, pluck=False, phase=0.7):
    """Uma voz: 2 senoides (principal + desafinada) com envelope, pan estéreo."""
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
    att = 0.04 if pluck else 1.6
    rel = 0.8 if pluck else 2.2
    for i in range(n):
        idx = (start + i) % N
        t = i / SR
        if pluck:
            env = math.exp(-3.2 * t) * min(1.0, t * 400.0)
        else:
            if t < att:
                env = t / att
            elif t > dur - rel:
                e = (dur - t) / rel
                env = e if e > 0.0 else 0.0
            else:
                env = 1.0
            env = env * env * (3.0 - 2.0 * env)  # smoothstep
        v = (s1 + 0.7 * s2) * env * amp
        L[idx] += v * gl
        R[idx] += v * gr
        # recorrência de fase (rápido: só mult/soma)
        s1n = s1 * cw + c1 * sw
        c1 = c1 * cw - s1 * sw
        s1 = s1n
        s2n = s2 * cwd + c2 * swd
        c2 = c2 * cwd - s2 * swd
        s2 = s2n


def reverb_circular(buf, d1, d2, f1=0.33, f2=0.23):
    """Reverb de feedback com feed circular: a cauda atravessa o ponto de loop
    sem emenda audível (x é periódico, y roda N+maxd amostras extras)."""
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
    print("Sintetizando pads, arpejo e baixo…", flush=True)
    for ci, (root, arp) in enumerate(CHORDS):
        t0 = ci * CHORD_DUR
        # --- Pad: 3 vozes por compasso, pan diferentes ---
        tones = [root * 2, root * 3, root * 4]  # oitavas médias da tríade aprox.
        # usa frequências reais da progressão (ré disposta no CHORDS via arp/2)
        pad_notes = [arp[0] / 2, arp[1] / 2, arp[2] / 2]
        for k, f in enumerate(pad_notes):
            voice(f, t0, CHORD_DUR + 2.2, 0.10, pan=(-0.6 + 0.6 * k), detune_cents=6 + 3 * k)
        # --- Baixo: root uma oitava abaixo, suave, centro ---
        voice(root / 2.0, t0, CHORD_DUR + 2.0, 0.12, pan=0.0, detune_cents=0.0, phase=0.2)
        # --- Arpejo: 8 notas por compasso (1/s), padrão sobe-desce ---
        pattern = [0, 1, 2, 3, 2, 1, 0, 1]
        for step in range(8):
            f = arp[pattern[step]]
            voice(f, t0 + step * 1.0, 1.6, 0.045, pan=(-0.5 if step % 2 == 0 else 0.5),
                  pluck=True, phase=step * 0.31)
        # --- Brilho ocasional (nota 2x mais aguda, bem baixa) ---
        voice(arp[3] * 2, t0 + 2.5, 2.0, 0.018, pan=0.3, pluck=True, phase=1.9)
        voice(arp[2] * 2, t0 + 6.5, 2.0, 0.015, pan=-0.35, pluck=True, phase=2.6)

    print("Aplicando reverb circular estéreo…", flush=True)
    Lr = reverb_circular(L, 8500, 13100)
    Rr = reverb_circular(R, 9300, 14600)

    # Mix dry+wet, soft clip (tanh), normaliza p/ 0.85
    peak = 0.0
    mixed = []
    for i in range(N):
        l = math.tanh((L[i] * 0.7 + Lr[i] * 0.5) * 1.3)
        r = math.tanh((R[i] * 0.7 + Rr[i] * 0.5) * 1.3)
        mixed.append((l, r))
        peak = max(peak, abs(l), abs(r))
    g = 0.85 / peak if peak > 0 else 1.0
    print(f"Pico={peak:.3f} ganho={g:.3f}", flush=True)

    print("Escrevendo WAV…", flush=True)
    samples = array.array("h")
    for l, r in mixed:
        samples.append(int(max(-1.0, min(1.0, l * g)) * 32767))
        samples.append(int(max(-1.0, min(1.0, r * g)) * 32767))
    with wave.open(sys.argv[1] if len(sys.argv) > 1 else "menu_theme.wav", "wb") as w:
        w.setnchannels(2)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(samples.tobytes())
    print(f"OK: {sys.argv[1] if len(sys.argv) > 1 else 'menu_theme.wav'} ({LOOP}s estéreo {SR}Hz)")


if __name__ == "__main__":
    build()