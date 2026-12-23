# Cuts the track into a one-time intro and a seamless loop. Needs numpy and ffmpeg. Run from the repo root.
# The track is 120 BPM: the intro is bars 1-8 (0-16 s), the loop is the 64 bars from 16 s to 144 s.
import numpy as np, subprocess
R = 44100
OUT = 'app/src/main/res/raw'
ff = ['ffmpeg', '-v', 'error', '-y']
pcm = subprocess.run(ff + ['-i', 'art/one_more_run.mp3', '-f', 'f32le', '-ac', '2', '-ar', str(R), '-'],
                     capture_output=True, check=True).stdout
song = np.frombuffer(pcm, np.float32).reshape(-1, 2) * 10 ** (-2 / 20)   # -2 dB of headroom

a, b, n = 16 * R, 144 * R, int(.08 * R)
body = song[a:b].copy()
k = np.linspace(0, np.pi / 2, n)[:, None]
# the end of the loop fades into the audio just before its start, so the jump back has no click
body[-n:] = body[-n:] * np.cos(k) + song[a - n:a] * np.sin(k)

for name, s in (('music_intro', song[:a]), ('music_loop', body)):
    subprocess.run(ff + ['-f', 'f32le', '-ac', '2', '-ar', str(R), '-i', '-', '-c:a', 'libvorbis', '-q:a', '7', f'{OUT}/{name}.ogg'],
                   input=np.clip(s, -1, 1).astype(np.float32).tobytes(), check=True)
