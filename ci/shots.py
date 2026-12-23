# drives the app over adb following ci/steps.txt and saves what it sees into out/
import os, subprocess, time, random
PKG = 'com.pixelchess'
os.makedirs('out', exist_ok=True)
def adb(*a, **k): return subprocess.run(['adb', *a], check=False, **k)
def sh(cmd): return adb('shell', cmd)

adb('install', '-r', 'app/build/outputs/apk/debug/app-debug.apk')
sh('settings put secure immersive_mode_confirmations confirmed')
sh('svc power stayon true')
rec = None
def launch(): sh(f'am start -W -n {PKG}/.MainActivity')
def prefs(wallet):
    xml = f"<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n<string name=\"w\">{wallet}</string>\n</map>\n"
    open('wallet.xml', 'w').write(xml)
    adb('push', 'wallet.xml', '/data/local/tmp/wallet.xml')
    sh(f'am force-stop {PKG}; run-as {PKG} mkdir -p shared_prefs; run-as {PKG} cp /data/local/tmp/wallet.xml shared_prefs/wallet.xml')

for line in open('ci/steps.txt'):
    p = line.split('#')[0].split()
    if not p: continue
    cmd, a = p[0], p[1:]
    print(line.strip(), flush=True)
    if cmd == 'launch': launch()
    elif cmd == 'prefs': prefs(a[0])
    elif cmd == 'sleep': time.sleep(float(a[0]))
    elif cmd == 'tap': sh(f'input tap {a[0]} {a[1]}')
    elif cmd == 'back': sh('input keyevent 4')
    elif cmd == 'shot':
        with open(f'out/{a[0]}.png', 'wb') as f: adb('exec-out', 'screencap', '-p', stdout=f)
    elif cmd == 'record':   # record NAME SECONDS
        rec = (a[0], subprocess.Popen(['adb', 'shell', f'screenrecord --bit-rate 8000000 --time-limit {a[1]} /sdcard/{a[0]}.mp4']))
    elif cmd == 'stop':
        rec[1].wait(); adb('pull', f'/sdcard/{rec[0]}.mp4', f'out/{rec[0]}.mp4')
    elif cmd == 'mash':     # mash X0 Y0 X1 Y1 COLS ROWS SECONDS: random taps on a grid, to play a game
        x0, y0, x1, y1, cols, rows, secs = map(float, a)
        rng, end = random.Random(3), time.time() + secs
        while time.time() < end:
            x = x0 + (rng.randrange(int(cols)) + .5) * (x1 - x0) / cols
            y = y0 + (rng.randrange(int(rows)) + .5) * (y1 - y0) / rows
            sh(f'input tap {int(x)} {int(y)}')
with open('out/logcat.txt', 'w') as f: adb('logcat', '-d', '-v', 'brief', 'AndroidRuntime:E', '*:S', stdout=f)
