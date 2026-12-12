import numpy as np, wave

S = 48000
mix = np.zeros((20 * S, 2))


def add(at, y, pan=0):
    i = round(at * S)
    part = mix[i : i + len(y)]
    part += y[: len(part), None] * np.sqrt([1 - pan, 1 + pan])


def time(d):
    return np.arange(round(S * d)) / S


def note(at, n, d, v, pan=0, bass=False, pad=False):
    t = time(d)
    p = 2 * np.pi * 440 * 2 ** ((n - 69) / 12) * t
    if pad:
        y = (
            (np.sin(p) + np.sin(p * 1.004) + 0.32 * np.sin(p * 2.001))
            * 0.5
            * np.sin(np.pi * t / d) ** 0.8
        )
    elif bass:
        y = (np.sin(p) + 0.32 * np.sin(2 * p) + 0.13 * np.sin(3 * p)) * np.exp(-2 * t)
    else:
        y = (
            np.sin(p + 1.35 * np.sin(2 * p) * np.exp(-13 * t))
            + 0.24 * np.sin(2.006 * p)
        ) * np.exp(-5 * t)
    y *= v * np.minimum(1, t * 220) * np.minimum(1, (d - t) * 16)
    add(at, y, pan)
    if not (bass or pad):
        for i in range(1, 4):
            add(at + i * 0.375, y * 0.32**i, (-1) ** i * 0.6)


rng = np.random.default_rng(12)


def noise(t):
    x = rng.normal(size=len(t))
    return np.diff(x, prepend=0)


for bar in range(10):
    at = bar * 2
    root, chord = [
        (38, [54, 57, 61, 64]),
        (33, [52, 56, 59, 61]),
        (35, [54, 57, 61, 62]),
        (31, [50, 54, 57, 59]),
    ][bar % 4]
    if bar == 9:
        continue
    for j, n in enumerate(chord):
        note(at, n, 2.55, 0.061, j * 0.43 - 0.65, pad=True)
    for b in [0, 0.75, 1.5] if bar < 8 else [0, 1]:
        note(at + b, root + 12 * (b == 0.75), 0.46 if b else 0.7, 0.31, bass=True)
        t = time(0.4)
        add(
            at + b,
            0.52
            * np.sin(2 * np.pi * (49 * t + 3.3 * (1 - np.exp(-42 * t))))
            * np.exp(-11 * t),
        )
    for j in range(8 if bar < 8 else 4):
        t = time(0.09)
        add(
            at + j * 0.25,
            noise(t) * (0.024 if j % 2 == 0 else 0.053) * np.exp(-58 * t),
            0.33 * (-1) ** j,
        )
        if j in [2, 6] and bar >= 1:
            t = time(0.19)
            add(
                at + j * 0.25,
                (0.115 * rng.normal(size=len(t)) + 0.12 * np.sin(1160 * t))
                * np.exp(-23 * t),
            )
    for j, k in enumerate(
        [[2, 3, 1, 0], [3, 2, 0, 1], [0, 1, 3, 2], [2, 1, 0, 1]][bar % 4]
    ):
        if bar != 8:
            note(at + [0, 0.375, 1, 1.25][j], chord[k] + 12, 1, 0.14, (-1) ** j * 0.29)
for at, n in [(17, 62), (17.25, 69), (17.5, 76), (18, 78)]:
    note(at, n, 1.9, 0.18)
    note(at, n - 12, 1.95, 0.12, pad=True)
for at in [2, 4, 8, 12, 15, 17]:
    t = time(0.64)
    add(
        at - 0.48,
        np.convolve(noise(t), np.hanning(28), "same")
        * 0.045
        * np.exp(-(((t - 0.45) / 0.116) ** 2)),
    )
for at in [6.98, 8.75, 9.5, 10.25, 14.75]:
    t = time(0.13)
    add(at, 0.18 * np.sin(2 * np.pi * (810 * t - 4000 * t * t)) * np.exp(-35 * t))
mix = np.tanh(mix * 1.42)
mix *= np.minimum(1, time(20)[::-1] * 1.45)[:, None]
with wave.open("build/score.wav", "wb") as f:
    f.setparams((2, 2, S, 0, "NONE", ""))
    f.writeframes((mix * 29500).astype("<i2").tobytes())
