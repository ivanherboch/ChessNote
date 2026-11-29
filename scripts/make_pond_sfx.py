#!/usr/bin/env python3
"""Synthétise les petits bruitages de la mare (res/raw/*.wav), de façon déterministe et sans dépendance.

PCM 16 bits mono à 22 050 Hz (largement suffisant pour ces sons courts : le total reste sous 100 Ko). Chaque son a une
attaque et une fin en fondu (aucun clic) et est normalisé sous 0 dBFS (aucune saturation).
À lancer depuis la racine du dépôt : python3 scripts/make_pond_sfx.py
"""
import math
import random
import struct
import wave

RATE = 22050
OUT = 'app/src/main/res/raw/'
TAU = 2 * math.pi


class Biquad:
    """Filtre passe-bande (RBJ, gain de crête constant) dont la fréquence peut changer en cours de route."""

    def __init__(self, f, q):
        self.x1 = self.x2 = self.y1 = self.y2 = 0.0
        self.q = q
        self.set(f)

    def set(self, f):
        w = TAU * f / RATE
        alpha = math.sin(w) / (2 * self.q)
        a0 = 1 + alpha
        self.b0, self.b1, self.b2 = alpha / a0, 0.0, -alpha / a0
        self.a1, self.a2 = -2 * math.cos(w) / a0, (1 - alpha) / a0

    def __call__(self, x):
        y = self.b0 * x + self.b1 * self.x1 + self.b2 * self.x2 - self.a1 * self.y1 - self.a2 * self.y2
        self.x2, self.x1, self.y2, self.y1 = self.x1, x, self.y1, y
        return y


def fades(s, ms_in=4, ms_out=12):
    n_in, n_out = int(RATE * ms_in / 1000), int(RATE * ms_out / 1000)
    for i in range(min(n_in, len(s))):
        s[i] *= 0.5 - 0.5 * math.cos(math.pi * i / n_in)
    for i in range(min(n_out, len(s))):
        s[-1 - i] *= 0.5 - 0.5 * math.cos(math.pi * i / n_out)
    return s


def write(name, s, peak=0.82):
    m = max(abs(v) for v in s) or 1.0
    with wave.open(OUT + name, 'wb') as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(b''.join(struct.pack('<h', int(round(v / m * peak * 32767))) for v in s))


def quack():
    """« Coin ! » : source riche (dents de scie à bande limitée) passée dans trois formants nasaux, glissando expressif."""
    rnd = random.Random(7)
    n = int(RATE * 0.17)
    f1, f2, f3 = Biquad(850, 5), Biquad(1500, 7), Biquad(2700, 9)
    out, ph = [], 0.0
    for i in range(n):
        t = i / n
        # Hauteur : petite montée puis chute (« coIN » → « couac »), avec un léger tremblé naturel.
        f0 = 470 + 120 * math.sin(math.pi * min(t / 0.35, 1.0)) - 150 * max(0.0, t - 0.35) + 6 * math.sin(TAU * 31 * i / RATE)
        ph += TAU * f0 / RATE
        src = sum(math.sin(k * ph) / k for k in range(1, int(RATE / 2 / f0)))
        src += 0.08 * (rnd.random() * 2 - 1)
        if i % 32 == 0:
            # « w » → « a » : le deuxième formant s'ouvre au début, comme un bec qui s'écarte.
            f2.set(1050 + 650 * min(t / 0.25, 1.0))
        v = 1.0 * f1(src) + 0.9 * f2(src) + 0.35 * f3(src)
        env = min(1.0, t / 0.05) * (1.0 - max(0.0, (t - 0.55) / 0.45)) ** 1.6
        out.append(v * env)
    write('duck_quack.wav', fades(out, 3, 18))


def hop():
    """Petit rebond souple : « bwip » qui monte, harmonique douce, décroissance rapide."""
    n = int(RATE * 0.12)
    out, ph = [], 0.0
    for i in range(n):
        t = i / n
        f = 260 + 520 * t ** 0.7
        ph += TAU * f / RATE
        env = min(1.0, t / 0.06) * math.exp(-4.0 * t)
        out.append(env * (math.sin(ph) + 0.25 * math.sin(2 * ph)))
    write('lily_hop.wav', fades(out, 3, 15), peak=0.7)


def bubble(out, start, f0, dur, amp):
    """Bulle : sinusoïde dont la hauteur monte vite en remontant à la surface, amortie."""
    n = int(RATE * dur)
    ph = 0.0
    for i in range(n):
        t = i / RATE
        f = f0 * (1 + 2.2 * t / dur)
        ph += TAU * f / RATE
        j = start + i
        if j < len(out):
            out[j] += amp * math.sin(ph) * math.exp(-t / (dur * 0.35)) * min(1.0, i / 40)


def sink():
    """« Bloup-bloup ! » : deux bulles rondes qui remontent pendant que la feuille s'enfonce."""
    out = [0.0] * int(RATE * 0.22)
    bubble(out, 0, 330, 0.09, 1.0)
    bubble(out, int(RATE * 0.095), 470, 0.10, 0.85)
    bubble(out, int(RATE * 0.16), 680, 0.05, 0.3)
    write('lily_sink.wav', fades(out, 2, 20), peak=0.72)


def splash():
    """« Plouf ! » : coup sourd qui plonge, gerbe d'eau (bruit filtré) puis quelques bulles."""
    rnd = random.Random(42)
    n = int(RATE * 0.38)
    out = [0.0] * n
    ph = 0.0
    bp, bp2 = Biquad(1400, 0.9), Biquad(3200, 1.2)
    for i in range(n):
        t = i / RATE
        f = 150 * math.exp(-t * 7) + 55
        ph += TAU * f / RATE
        thump = math.sin(ph) * math.exp(-t * 11) * min(1.0, i / 60)
        noise = rnd.random() * 2 - 1
        spray = (bp(noise) * 0.9 + bp2(noise) * 0.5) * math.exp(-t * 9) * min(1.0, i / 120)
        out[i] = 1.1 * thump + 1.4 * spray
    for k in range(5):
        bubble(out, int(RATE * (0.14 + 0.04 * k + rnd.random() * 0.02)), 380 + 160 * rnd.random(), 0.05, 0.35)
    write('pond_splash.wav', fades(out, 2, 40), peak=0.85)


def win():
    """Petit arpège joyeux (do-mi-sol-do) en timbre de clochette, et une étincelle finale."""
    notes = [523.25, 659.25, 783.99, 1046.5]
    n = int(RATE * 0.45)
    out = [0.0] * n
    for k, f in enumerate(notes):
        start = int(RATE * 0.085 * k)
        for i in range(n - start):
            t = i / RATE
            env = math.exp(-t * (6 if k < 3 else 4)) * min(1.0, i / 50)
            out[start + i] += env * (math.sin(TAU * f * t) + 0.3 * math.sin(TAU * 2 * f * t) + 0.12 * math.sin(TAU * 3.01 * f * t))
    write('pond_win.wav', fades(out, 2, 30), peak=0.78)


def flower():
    """Fleur cueillie : « pop » rond (la tige qui cède), puis deux notes de clochette quand elle se pose sur le chapeau."""
    n = int(RATE * 0.5)
    out = [0.0] * n
    ph = 0.0
    for i in range(int(RATE * 0.06)):
        t = i / RATE
        f = 1100 * math.exp(-t * 40) + 260
        ph += TAU * f / RATE
        out[i] += math.sin(ph) * math.exp(-t * 55) * min(1.0, i / 25)
    for k, (f, at) in enumerate([(1318.5, 0.3), (1975.5, 0.37)]):
        start = int(RATE * at)
        for i in range(n - start):
            t = i / RATE
            env = math.exp(-t * 14) * min(1.0, i / 40) * (0.55 if k == 0 else 0.45)
            out[start + i] += env * (math.sin(TAU * f * t) + 0.25 * math.sin(TAU * 2.01 * f * t))
    write('pond_flower.wav', fades(out, 2, 30), peak=0.75)


def croak():
    """« Croâ-croââ ! » : deux coassements rauques (train d'impulsions grave, roulement rapide, deux résonances), le
    second plus long et un peu plus grave."""
    rnd = random.Random(5)
    out = [0.0] * int(RATE * 0.45)
    for start, dur, f0 in [(0.0, 0.11, 230), (0.15, 0.26, 200)]:
        n0, n = int(RATE * start), int(RATE * dur)
        bp1, bp2 = Biquad(650, 3), Biquad(1250, 4)
        ph = 0.0
        for i in range(n):
            t = i / n
            ph += f0 * (1 + 0.12 * math.sin(math.pi * t)) / RATE
            pulse = (1.0 if (ph % 1.0) < 0.14 else 0.0) - 0.14
            rattle = 0.55 + 0.45 * math.sin(TAU * 34 * i / RATE)
            src = pulse * rattle + 0.04 * (rnd.random() * 2 - 1)
            env = min(1.0, t / 0.08) * (1 - max(0.0, (t - 0.6) / 0.4)) ** 1.5
            out[n0 + i] += env * (bp1(src) + 0.7 * bp2(src))
    write('frog_croak.wav', fades(out, 3, 25), peak=0.8)


SOUNDS = ['duck_quack.wav', 'lily_hop.wav', 'lily_sink.wav', 'pond_splash.wav', 'pond_win.wav', 'pond_flower.wav', 'frog_croak.wav']

if __name__ == '__main__':
    quack(); hop(); sink(); splash(); win(); flower(); croak()
    import os
    total = sum(os.path.getsize(OUT + f) for f in SOUNDS)
    print(f'{len(SOUNDS)} bruitages écrits dans {OUT} : {total / 1024:.1f} Ko au total')
