"""Sound-design pass on the game's SFX bank.

1. de-click: hard-cut tails (coin_*, riser_0) get a short cosine fade
2. DC offset removed, short 3 ms fade at the very end of every file
3. loudness: every sample normalised to a per-group RMS target, peak-limited to -1.5 dBFS
4. missing stingers synthesised: win_*, lose_* (never existed, so victory/defeat were silent)
   and check_* (a cue for "CHECK!" instead of a riser played at double speed)
"""
import wave, glob, os
import numpy as np

RAW = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../app/src/main/res/raw")
SR = 44100

# RMS target per bank, dBFS. Frequent UI clicks sit back, impacts come forward.
TARGET = {
    "down": -21, "up": -21, "tick": -19,
    "place": -18.5, "card": -18.5, "stop": -18.5,
    "rattle": -17.5, "coin": -17.5,
    "hit": -15, "open": -15, "riser": -15,
    "win": -15, "lose": -15, "check": -16,
}
# tails that were cut mid-waveform and clicked
FADE = {"coin": 0.012, "riser": 0.060}


def read(path):
    w = wave.open(path)
    assert w.getnchannels() == 1 and w.getsampwidth() == 2, path
    a = np.frombuffer(w.readframes(w.getnframes()), dtype="<i2").astype(np.float64) / 32768
    w.close()
    return a


def write(path, a):
    a = np.clip(a, -1.0, 1.0)
    w = wave.open(path, "wb")
    w.setnchannels(1)
    w.setsampwidth(2)
    w.setframerate(SR)
    w.writeframes((a * 32767).astype("<i2").tobytes())
    w.close()


def db(x):
    return 20 * np.log10(max(1e-9, x))


def fade_tail(a, seconds):
    n = min(len(a), int(SR * seconds))
    if n < 2:
        return a
    a = a.copy()
    a[-n:] *= 0.5 * (1 + np.cos(np.linspace(0, np.pi, n)))
    return a


def normalise(a, target_db):
    rms = np.sqrt((a ** 2).mean())
    gain = 10 ** ((target_db - db(rms)) / 20)
    gain = min(gain, 10 ** (12 / 20))          # never boost more than 12 dB
    a = a * gain
    peak = np.abs(a).max()
    ceiling = 10 ** (-1.5 / 20)
    if peak > ceiling:
        a = a * (ceiling / peak)
    return a


def fix_bank():
    rows = []
    for path in sorted(glob.glob(os.path.join(RAW, "*.wav"))):
        name = os.path.basename(path)[:-4]
        bank = name.rsplit("_", 1)[0]
        a = read(path)
        before = (db(np.sqrt((a ** 2).mean())), db(np.abs(a).max()), a[-1])
        a = a - a.mean()                                    # DC
        a = fade_tail(a, FADE.get(bank, 0.003))
        a = normalise(a, TARGET[bank])
        a = fade_tail(a, 0.002)                             # guarantee a clean end
        write(path, a)
        rows.append((name, before[0], db(np.sqrt((a ** 2).mean())), db(np.abs(a).max()), a[-1]))
    return rows


# ---------------------------------------------------------------- synthesis
def sq(freq, dur, duty=0.5, phase=0.0):
    n = int(SR * dur)
    t = np.arange(n) / SR
    return np.where(((t * freq + phase) % 1.0) < duty, 1.0, -1.0)


def tri(freq, dur, phase=0.0):
    n = int(SR * dur)
    t = np.arange(n) / SR
    p = (t * freq + phase) % 1.0
    return 4 * np.abs(p - 0.5) - 1


def env(n, attack=0.004, decay=6.0, sustain=0.0):
    t = np.linspace(0, 1, n)
    a = np.clip(t / max(1e-6, attack), 0, 1)
    d = np.exp(-decay * t) * (1 - sustain) + sustain
    return a * d


def lowpass(a, cutoff):
    # one-pole, cheap and smooth enough for 8-bit style tones
    alpha = 1 - np.exp(-2 * np.pi * cutoff / SR)
    out = np.empty_like(a)
    y = 0.0
    for i, x in enumerate(a):
        y += alpha * (x - y)
        out[i] = y
    return out


def note(freq, dur, vol=1.0, decay=7.0, duty=0.5, lp=None, vib=0.0):
    n = int(SR * dur)
    if vib > 0:
        t = np.arange(n) / SR
        seg = sq(freq, dur, duty) * 0  # placeholder shape, filled below
        ph = np.cumsum((freq * (1 + vib * np.sin(2 * np.pi * 5.5 * t))) / SR)
        seg = np.where((ph % 1.0) < duty, 1.0, -1.0)
    else:
        seg = sq(freq, dur, duty)
    seg = seg * env(n, decay=decay) * vol
    if lp:
        seg = lowpass(seg, lp)
    return seg


def place(buf, seg, at):
    i = int(SR * at)
    end = min(len(buf), i + len(seg))
    buf[i:end] += seg[: end - i]


def make_win(seed):
    rng = np.random.default_rng(seed)
    total = 1.05
    buf = np.zeros(int(SR * total))
    notes = [523.25, 659.25, 783.99, 1046.50]          # C5 E5 G5 C6
    step = 0.105 + rng.uniform(-0.006, 0.006)
    for i, f in enumerate(notes):
        place(buf, note(f, 0.16, vol=0.85, decay=6.5, duty=0.5), i * step)
        place(buf, note(f * 2, 0.10, vol=0.18, decay=11, duty=0.25), i * step)   # octave shimmer
    at = len(notes) * step
    for f in (1046.50, 1318.51):                       # final C6 + E6 chord, long ring
        place(buf, note(f, 0.55, vol=0.55, decay=3.4, duty=0.5, lp=5200), at)
    place(buf, note(2637.0, 0.22, vol=0.10, decay=9, duty=0.5), at + 0.02)       # sparkle
    buf = buf[: int(SR * (at + 0.55))]
    return buf / np.abs(buf).max()


def make_lose(seed):
    rng = np.random.default_rng(seed)
    buf = np.zeros(int(SR * 1.25))
    notes = [392.00, 311.13, 261.63, 196.00]           # G4 Eb4 C4 G3, minor fall
    step = 0.155 + rng.uniform(-0.008, 0.008)
    for i, f in enumerate(notes):
        vol = 0.55 if i < 3 else 0.7
        place(buf, note(f, 0.20, vol=vol, decay=5.0, duty=0.35, lp=2600, vib=0.004), i * step)
    at = len(notes) * step
    place(buf, note(98.0, 0.55, vol=0.5, decay=3.0, duty=0.5, lp=900), at)       # low G2 settle
    buf = buf[: int(SR * (at + 0.55))]
    return buf / np.abs(buf).max()


def make_check(seed):
    rng = np.random.default_rng(seed)
    buf = np.zeros(int(SR * 0.30))
    a = 1046.5 + rng.uniform(-8, 8)
    b = 1396.9 + rng.uniform(-8, 8)
    place(buf, note(a, 0.085, vol=0.9, decay=8, duty=0.5, lp=6000), 0.0)
    place(buf, note(b, 0.130, vol=0.9, decay=7, duty=0.5, lp=6000), 0.105)
    return buf / np.abs(buf).max()


if __name__ == "__main__":
    rows = fix_bank()
    print(f"{'sample':11s} {'rms before':>10s} {'rms after':>10s} {'peak':>7s} {'end':>7s}")
    for name, rb, ra, pk, end in rows:
        flag = "  <- cut tail fixed" if name.startswith(("coin", "riser")) else ""
        print(f"{name:11s} {rb:10.1f} {ra:10.1f} {pk:7.1f} {end:+7.3f}{flag}")

    for bank, gen, n in (("win", make_win, 3), ("lose", make_lose, 3), ("check", make_check, 2)):
        for i in range(n):
            a = gen(i + 1)
            a = fade_tail(a, 0.02)
            a = normalise(a, TARGET[bank])
            write(os.path.join(RAW, f"{bank}_{i}.wav"), a)
            print(f"{bank}_{i}.wav  {len(a)/SR:.2f}s  rms {db(np.sqrt((a**2).mean())):.1f} dB  peak {db(np.abs(a).max()):.1f} dB")
