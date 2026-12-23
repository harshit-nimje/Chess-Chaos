# Synthesises every game sound into res/raw as name_N.wav (48 kHz stereo).
# 48 kHz matches the native rate of most phones, which avoids resampling latency.
# Pitched sounds use F minor pentatonic, the key of the background track.
# Run from the repo root: python3 art/sfx.py   (needs numpy and scipy)
import numpy as np, wave, os, glob
from scipy.signal import butter, sosfilt, fftconvolve

R = 48000
rng = np.random.default_rng(11)
D = 'app/src/main/res/raw'
os.makedirs(D, exist_ok=True)
for old in glob.glob(f'{D}/*.wav'):
    os.remove(old)

def hz(note):                      # 'F5', 'Ab4' ...
    semis = dict(C=0, Db=1, D=2, Eb=3, E=4, F=5, Gb=6, G=7, Ab=8, A=9, Bb=10, B=11)
    return 440 * 2 ** ((12 * (int(note[-1]) + 1) + semis[note[:-1]] - 69) / 12)

def t(d): return np.arange(int(R * d)) / R
def decay(d, k, attack=.001):
    x = t(d)
    return np.minimum(1, x / attack) * np.exp(-x * k)

def sine(f0, d, f1=None):
    x = t(d)
    f = f0 * ((f1 or f0) / f0) ** (x / d)
    return np.sin(2 * np.pi * np.cumsum(f) / R)

def noise(d): return rng.uniform(-1, 1, len(t(d)))
def band(s, lo=None, hi=None, order=2):
    if lo and hi: sos = butter(order, [lo, hi], 'bandpass', fs=R, output='sos')
    elif lo: sos = butter(order, lo, 'highpass', fs=R, output='sos')
    else: sos = butter(order, hi, 'lowpass', fs=R, output='sos')
    return sosfilt(sos, s)

def modal(d, partials, attack=.0008):
    """partials are (frequency, amplitude, decay)"""
    return sum(a * np.sin(2 * np.pi * f * t(d) + rng.random() * .3) * decay(d, k, attack) for f, a, k in partials)

def wood(f, d=.16, k=45):
    return modal(d, [(f, 1, k), (f * 2.31, .55, k * 1.5), (f * 4.12, .3, k * 2.2), (f * 6.7, .15, k * 3)])

def bell(note, d=.7, k=6):
    f = hz(note)
    return modal(d, [(f, 1, k), (f * 2, .35, k * 1.6), (f * 3.01, .18, k * 2.4), (f * 5.43, .1, k * 4)], .002)

def marimba(note, d=.35, k=14):
    f = hz(note)
    return modal(d, [(f, 1, k), (f * 3.93, .28, k * 3), (f * 9.2, .08, k * 6)])

def brass(note, d, k=3.0, bright=3200):
    f, x = hz(note), t(d)
    saw = lambda g: 2 * ((x * g) % 1) - 1
    s = saw(f * .996) + saw(f * 1.004) + .5 * saw(f / 2)
    env = np.minimum(1, x / .018) * np.exp(-x * k) * np.minimum(1, (d - x) / .05)
    return band(s, hi=bright) * env * .4

def thump(f0, f1, d=.3, k=14): return sine(f0, d, f1) * decay(d, k, .002)
def click(d=.004, lo=2000, hi=9000): return band(noise(d), lo, hi) * np.linspace(1, 0, len(t(d)))

def jingle(n, spread, level=.25):
    """a scatter of small coins"""
    out = []
    for i in range(n):
        f = hz(['F6', 'Ab6', 'Bb6', 'C7', 'Eb7'][rng.integers(5)])
        s = modal(.12, [(f, 1, 40), (f * 1.48, .5, 55), (f * 2.09, .3, 70)])
        out.append((rng.random() * spread, s, level * (.6 + rng.random() * .4), rng.uniform(-.7, .7)))
    return out

def mix(*parts):
    """parts are (start_seconds, samples[, gain[, pan -1..1]])"""
    parts = [(p[0], p[1], p[2] if len(p) > 2 else 1, p[3] if len(p) > 3 else 0) for p in parts]
    out = np.zeros((max(int(a * R) + len(s) for a, s, _, _ in parts), 2))
    for a, s, g, pan in parts:
        i = int(a * R)
        an = (pan + 1) * np.pi / 4
        out[i:i + len(s), 0] += s * g * np.cos(an) * 1.414
        out[i:i + len(s), 1] += s * g * np.sin(an) * 1.414
    return out

def room(s, size, wet):
    n = int(R * size)
    out = np.vstack([s, np.zeros((n, 2))])
    for ch in range(2):
        ir = band(rng.uniform(-1, 1, n) * np.exp(-np.arange(n) / n * 6.9), 250, 6500)
        ir[:int(R * .007)] = 0
        ir /= np.sqrt((ir ** 2).sum())
        tail = fftconvolve(s[:, ch], ir)
        out[:len(tail), ch] += tail * wet
    return out

def save(name, s, peak=.8, drive=1.0, size=.18, wet=.08):
    if s.ndim == 1: s = mix((0, s))
    s = s / np.abs(s).max()
    if drive > 1: s = np.tanh(s * drive) / np.tanh(drive)
    if wet: s = room(s, size, wet)
    s = sosfilt(butter(2, 30, 'highpass', fs=R, output='sos'), s, axis=0)
    loud = np.where(np.abs(s).max(1) > np.abs(s).max() * .002)[0]
    s = s[:loud[-1] + 1]
    f = min(len(s), int(R * .006))
    s[-f:] *= np.linspace(1, 0, f)[:, None]
    s = (s / np.abs(s).max() * peak * 32767).astype('<i2')
    with wave.open(f'{D}/{name}.wav', 'wb') as w:
        w.setparams((2, 2, R, 0, 'NONE', ''))
        w.writeframes(s.tobytes())

# ---- interface ----
for i, n in enumerate(['C6', 'Bb5', 'Eb6']):
    save(f'click_{i}', mix((0, click(), .6), (0, marimba(n, .09, 55)), (0, thump(230, 110, .07, 50), .8)), .5, wet=.04)
for i, (a, b) in enumerate([('F5', 'C6'), ('Ab5', 'Eb6')]):
    save(f'pick_{i}', mix((0, marimba(a, .14, 28)), (.045, marimba(b, .2, 22), .8), (0, click(), .25)), .42)
buzz = lambda n: band(np.sign(sine(hz(n), .09)), hi=900) * np.minimum(1, t(.09) / .004) * np.minimum(1, (.09 - t(.09)) / .02)
save('deny_0', mix((0, buzz('Ab3')), (.1, buzz('F3'))), .42)
# toggle_0 = off (falls), toggle_1 = on (rises)
save('toggle_0', mix((0, marimba('C6', .12, 35)), (.06, marimba('F5', .2, 22))), .45)
save('toggle_1', mix((0, marimba('F5', .12, 35)), (.06, marimba('C6', .2, 22))), .45)
for i in range(2):
    x = t(.22)
    sweep = band(noise(.22), 500, 1400) * (1 - x / .22) + band(noise(.22), 1400, 4200) * (x / .22)
    save(f'swoosh_{i}', mix((0, sweep * np.sin(np.pi * x / .22) ** 2, 1, -.4 + .8 * i), (.1, marimba(['F5', 'Ab5'][i], .2, 18), .3)), .38, size=.3, wet=.18)
save('go_0', mix((0, thump(190, 45, .3, 12), 1.2), (0, click(.012), .7), (.02, brass('F4', .14, 6)), (.12, brass('C5', .45, 5)),
                 (.12, bell('F6', .6, 7), .4)), .9, 1.6, .5, .2)

# ---- board ----
for i in range(3):
    x = t(.13)
    air = band(noise(.13), 700 + 150 * i, 3600) * np.sin(np.pi * x / .13) ** 2
    save(f'lift_{i}', mix((0, wood(520 + 40 * i, .05, 110), .45), (.008, air, .5)), .34)
for i in range(5):
    f = 185 + 14 * i + rng.uniform(-5, 5)
    save(f'place_{i}', mix((0, click(.004), .7), (0, wood(f, .2, 38)), (0, thump(130, 70, .12, 35), .9),
                           (.001, wood(f * 4.1, .05, 110), .18)), .85, 1.5, .22, .12)
for i in range(4):
    crack = band(noise(.09), 1800, 9000) * decay(.09, 45)
    body = band(noise(.35), hi=1100) * decay(.35, 13)
    debris = [(rng.uniform(.04, .28), wood(rng.uniform(380, 1100), .06, 90), rng.uniform(.12, .3), rng.uniform(-.8, .8)) for _ in range(9)]
    save(f'hit_{i}', mix((0, thump(160 + 14 * i, 38, .6, 7), 1.5), (0, body, 1.1), (0, crack, .9), (0, wood(150 + 12 * i, .25, 22), .8), *debris),
         .98, 2.4, .45, .18)
save('check_0', mix((0, brass('C5', .13, 5, 4500)), (0, brass('F5', .13, 5, 4500), .7), (.16, brass('C5', .34, 6, 4500)),
                    (.16, brass('Ab5', .34, 6, 4500), .7), (0, thump(120, 60, .2, 18)), (.16, thump(120, 50, .3, 14))), .75, 1.3, .4, .15)
for i, f in enumerate([1046, 830]):
    save(f'clock_{i}', mix((0, click(.003), .5), (0, wood(f, .09, 60))), .6, size=.2, wet=.1)
save('army_0', mix(*[(k * .022 + rng.random() * .01, wood(rng.uniform(140, 260), .2, 30), .7, rng.uniform(-.8, .8)) for k in range(7)],
                   (0, thump(110, 36, .7, 6), 1.6), (0, band(noise(.4), hi=500) * decay(.4, 11), .8)), .95, 2.0, .6, .22)

# ---- slots ----
for i in range(4):
    save(f'tick_{i}', mix((0, click(.0025, 3000, 10000), .6), (0, wood(1500 + 190 * i, .03, 170))), .36, wet=0)
ratchet = [(k * .028, wood(520 + 70 * k, .04, 120), .35 + k * .08) for k in range(5)]
boing = np.sin(2 * np.pi * np.cumsum(190 + 60 * np.sin(2 * np.pi * 26 * t(.35)) * np.exp(-t(.35) * 7)) / R) * decay(.35, 11)
save('lever_0', mix(*ratchet, (.14, thump(170, 60, .18, 25), 1.2), (.14, click(.01), .6), (.15, boing, .5)), .75, 1.4)
for i, n in enumerate(['F5', 'Ab5', 'C6']):
    save(f'stop_{i}', mix((0, click(.006), .8), (0, wood(150 + 25 * i, .22, 30)), (0, thump(140, 55, .2, 22), 1.2), (.004, bell(n, .5, 9), .5)),
         .88, 1.6, .3, .14)

def riser(d):
    x = t(d); k = x / d
    tone = sum(np.sin(2 * np.pi * np.cumsum(hz(n) * (1 + k ** 2)) / R) for n in ['F3', 'C4', 'F4']) / 3
    air = band(noise(d), 1200, 7000) * k ** 2
    trem = .65 + .35 * np.sin(2 * np.pi * np.cumsum(7 + 24 * k) / R)
    return (tone + air * .8) * (.15 + .85 * k ** 1.5) * trem * np.minimum(1, (d - x) / .03)
# lengths match the animations: reel 3 lands 1.19 s after the riser starts, the chest lid opens after 0.85 s
save('riser_0', riser(1.19), .55, size=.3, wet=.15)
save('charge_0', riser(.85), .65, size=.3, wet=.15)

arp = ['F5', 'Ab5', 'C6', 'F6', 'Ab6', 'C7']
save('jackpot_0', mix((0, thump(150, 36, .8, 5), 1.3), (0, band(noise(.5), 3000) * decay(.5, 9), .35),
                      *[(k * .085, bell(n, .8, 5), .7, (k % 2) * .8 - .4) for k, n in enumerate(arp)],
                      *[(.52, brass(n, .9, 2.2), .55) for n in ['F4', 'Ab4', 'C5', 'F5']],
                      *[(.3 + a, s, g, p) for a, s, g, p in jingle(26, 1.1)]), .95, 1.4, .8, .25)
save('reward_0', mix(*[(k * .075, marimba(n, .4, 10), 1, k * .3 - .3) for k, n in enumerate(['C5', 'F5', 'Ab5'])],
                     (.15, bell('C6', .6, 7), .45)), .6, size=.45, wet=.2)

# ---- results ----
save('victory_0', mix((0, thump(150, 45, .4, 9), 1.2),
                      *[(a, brass(n, d, k), g) for a, n, d, k, g in [
                          (0, 'Ab4', .14, 4, 1), (.14, 'C5', .14, 4, 1), (.28, 'Eb5', .14, 4, 1),
                          (.44, 'Ab5', 1.2, 1.6, 1), (.44, 'Eb5', 1.2, 1.6, .7), (.44, 'C5', 1.2, 1.6, .7), (.44, 'Ab3', 1.2, 1.6, .8)]],
                      (.44, thump(130, 42, .6, 7), 1.3), (.44, bell('Ab6', 1.2, 3), .3), (.44, band(noise(.8), 4000) * decay(.8, 5), .2),
                      *[(.5 + a, s, g, p) for a, s, g, p in jingle(14, .8, .16)]), .92, 1.3, .9, .22)
save('defeat_0', mix((0, brass('C5', .3, 4, 1800)), (.28, brass('Ab4', .3, 4, 1800)), (.56, brass('F4', 1.1, 2.0, 1400)),
                     (.56, brass('F3', 1.1, 2.0, 900)), (.56, thump(90, 34, .9, 4), 1.2)), .8, 1.2, .9, .25)
save('draw_0', mix((0, marimba('Bb4', .5, 7)), (0, marimba('Eb5', .5, 7), .7), (.22, marimba('C5', .7, 5)), (.22, marimba('F5', .7, 5), .7)),
     .65, size=.6, wet=.22)

# ---- chest and coins ----
save('drop_0', mix((0, thump(130, 40, .45, 10), 1.5), (0, wood(120, .3, 18)), (0, band(noise(.2), hi=900) * decay(.2, 22)),
                   *jingle(8, .18, .2)), .95, 1.8, .4, .18)
for i in range(3):
    knocks = [(k * (.05 - .008 * i) + rng.random() * .012, wood(rng.uniform(170, 420), .07, 70), .5 + .15 * i, rng.uniform(-.5, .5)) for k in range(5 + 2 * i)]
    save(f'rattle_{i}', mix(*knocks, *jingle(5 + 5 * i, .25 + .06 * i, .18), (0, thump(120, 60, .15, 25), .6 + .3 * i)), .7 + .1 * i, 1.4, .25, .12)
save('open_0', mix((0, thump(170, 34, .9, 4.5), 1.6), (0, band(noise(.6), 500, 9000) * decay(.6, 7), .7), (0, wood(110, .3, 14)),
                   *[(.03 + k * .05, bell(arp[k % 6], .7, 6), .45, rng.uniform(-.8, .8)) for k in range(12)],
                   *jingle(30, .9, .22)), .97, 1.6, .9, .25)
for i, n in enumerate(['F5', 'Ab5', 'C6']):
    save(f'card_{i}', mix((0, click(.012, 1500, 8000), .9), (0, thump(160, 80, .1, 35), .9), (0, bell(n, .55, 8), .7),
                          (0, band(noise(.08), 2500, 9000) * decay(.08, 40), .35)), .75, size=.35, wet=.16)
# coin_0..7 climb the scale, so the counter rises in pitch without leaving the key
for i, n in enumerate(['F5', 'Ab5', 'Bb5', 'C6', 'Eb6', 'F6', 'Ab6', 'Bb6']):
    f = hz(n)
    ting = lambda g: modal(.22, [(g, 1, 24), (g * 1.5, .6, 30), (g * 2.76, .3, 45), (g * 5.4, .12, 80)])
    save(f'coin_{i}', mix((0, click(.002, 4000, 11000), .35), (0, ting(f), .6), (.038, ting(f * 1.5))), .42, size=.2, wet=.08)

files = glob.glob(f'{D}/*.wav')
print(len(files), 'sounds,', sum(map(os.path.getsize, files)) // 1024, 'KB')
