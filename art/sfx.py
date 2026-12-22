# synthesises every game sound; variants are name_N.wav and the app never repeats one back to back
import numpy as np, wave, os
R=44100; rng=np.random.default_rng(7); D='app/src/main/res/raw'; os.makedirs(D,exist_ok=True)
t=lambda d:np.arange(int(R*d))/R
def tone(f0,d,f1=None,decay=30):
    x=t(d); f=np.linspace(f0,f1 or f0,len(x)); return np.sin(2*np.pi*np.cumsum(f)/R)*np.exp(-x*decay)
def noise(d,decay=200): return rng.uniform(-1,1,len(t(d)))*np.exp(-t(d)*decay)
def mix(*parts):
    """parts are (start_seconds, samples)"""
    out=np.zeros(max(int(a*R)+len(s) for a,s in parts))
    for a,s in parts: out[int(a*R):int(a*R)+len(s)]+=s
    return out
def save(n,s,v=.8):
    s=(s/np.abs(s).max()*v*32767).astype('<i2')
    with wave.open(f'{D}/{n}.wav','wb') as w: w.setparams((1,2,R,0,'NONE','')); w.writeframes(s.tobytes())
for i in range(3):
    save(f'down_{i}',mix((0,noise(.02,400)),(0,tone(190+30*i,.05,90,80))),.7)
    save(f'up_{i}',mix((0,noise(.012,600)*.6),(0,tone(1500+260*i,.03,None,160))),.45)
    save(f'place_{i}',mix((0,noise(.02,300)*.7),(0,tone(260+40*i,.14,150,35)),(0,tone(720+90*i,.05,None,90)*.4)))
    save(f'hit_{i}',mix((0,noise(.3,14)),(0,tone(170+25*i,.4,38,9)*1.5)),.95)
    save(f'stop_{i}',mix((0,noise(.03,180)),(0,tone(130+20*i,.18,60,22)),(.03,noise(.02,300)*.5)))
    save(f'rattle_{i}',mix(*[(k*.035+rng.random()*.015,noise(.03,250)+tone(rng.uniform(300,800),.03,None,100)) for k in range(7)]))
    save(f'card_{i}',mix((0,np.diff(noise(.14,12),prepend=0)*np.linspace(0,1,len(t(.14)))),(.13,noise(.02,300)),(.13,tone(500+120*i,.09,None,45))))
for i in range(4):
    save(f'tick_{i}',mix((0,noise(.006,900)),(0,tone(2100+330*i,.014,None,300))),.4)
    f=[1180,1320,1480,1760][i]; save(f'coin_{i}',mix((0,np.sign(tone(f,.04,None,60))),(.035,np.sign(tone(f*1.5,.07,None,45)))),.3)
x=t(1.5); p=2*np.pi*np.cumsum(120+700*(x/1.5)**2)/R
save('riser_0',(np.sin(p)+np.sin(p*1.51)*.5+noise(1.5,0)*.2*x)*(x/1.5)**1.5*(.6+.4*np.sin(2*np.pi*np.cumsum(6+22*x)/R)),.6)
save('open_0',mix((0,noise(.5,9)),(0,tone(140,.6,35,6)*2),*[(.08+k*.045,tone(rng.choice([1047,1319,1568,2093,2637]),.25,None,14)*.35) for k in range(14)]),.95)
for n,sets in (('win',[[523,659,784,1047],[587,740,880,1175]]),('lose',[[392,330,262],[349,294,233]])):
    for i,s in enumerate(sets): save(f'{n}_{i}',mix(*[(k*.09,np.sign(tone(f,.22,None,12))+noise(.01,400)) for k,f in enumerate(s)]),.45)
