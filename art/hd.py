from PIL import Image, ImageDraw, ImageFilter
import random
R='app/src/main/res/drawable-nodpi/'
INK=(35,18,30,255)
def ramp(*h): return [tuple(int(x[i:i+2],16) for i in (0,2,4))+(255,) for x in h]
PAL=[ramp('2c4a7c','4a74ad','76a3d4','aaceee','d6ecff','ffffff'),
     ramp('5e1a2c','90283a','c4434a','e8705f','ffa98a','ffe3cc'),
     ramp('8a4b16','c27a1e','eaa62a','ffcb45','ffe57e','fff8cf')]
base=[(31,7),(33,9),(34,11),(37,11)]
PROF=[[(13,2),(14,4),(16,5),(19,4),(20,3),(21,6),(22,3),(29,5)]+base,None,
 [(4,1),(6,2),(8,1),(9,3),(13,6),(17,5),(19,3),(20,6),(21,3),(29,5)]+base,
 [(10,9),(15,9),(16,6),(28,6),(30,8)]+base,[(9,9),(14,4),(17,3),(18,7),(19,3),(29,6)]+base,
 [(11,8),(16,4),(18,7),(19,4),(29,6)]+base]
def mask(t):
    m=Image.new('L',(64,80));d=ImageDraw.Draw(m);p=PROF[t] or base
    d.polygon([(32-2*w,2*y) for y,w in p]+[(32+2*w,2*y) for y,w in p[::-1]],fill=255)
    if t==1: d.polygon([(x*2,y*2) for x,y in [(10,31),(14,22),(13,19),(7,22),(5,18),(12,11),(15,5),(18,9),(23,12),(25,20),(22,31)]],fill=255)
    if t==3:
        for x in (22,36): d.rectangle((x,20,x+5,25),fill=0)
    if t==4:
        for x in (14,22,32,42,50): d.ellipse((x-3,8,x+3,14),fill=255);d.polygon([(x-3,20),(x,11),(x+3,20)],fill=255)
    if t==5: d.rectangle((29,4,34,23),fill=255);d.rectangle((23,10,40,15),fill=255)
    return m
def piece(t,c):
    m=mask(t);px=m.load();im=Image.new('RGBA',(64,80));o=im.load();r=PAL[c]
    for y in range(80):
        xs=[x for x in range(64) if px[x,y]]
        if not xs: continue
        for x in xs:
            a=x
            while a>0 and px[a-1,y]: a-=1
            b=x
            while b<63 and px[b+1,y]: b+=1
            u=(x-a+.5)/(b-a+1)
            s=2 if u<.1 else 4 if u<.22 else 5 if u<.3 else 4 if u<.45 else 3 if u<.68 else 2 if u<.85 else 1
            if y<78 and not px[x,y+3]: s=max(0,s-2)
            elif y>2 and not px[x,y-2]: s=min(5,s+1)
            o[x,y]=r[s]
    d=ImageDraw.Draw(im)
    if t==1: d.rectangle((26,24,29,27),fill=INK);d.line((36,24,45,42),fill=r[1],width=2)
    if t==2: d.line((36,18,28,30),fill=INK,width=3)
    out=Image.new('RGBA',(64,80));out.paste(INK,mask=m.filter(ImageFilter.MaxFilter(5)));out.alpha_composite(im);return out
sheet=Image.new('RGBA',(64,80*18))
for c in range(3):
    for t in range(6): sheet.paste(piece(t,c),(0,(c*6+t)*80))
sheet.save(R+'pieces.png')

# arena: night sky, castle wall, perspective board, glow
W,H=192,112;a=Image.new('RGBA',(W,H));d=ImageDraw.Draw(a);rnd=random.Random(4)
for y in range(H): d.line((0,y,W,y),fill=(24+y//5,34+y//4,78+y//3,255))
for _ in range(45): d.point((rnd.randrange(W),rnd.randrange(50)),fill=(220,225,255,255))
def brick(x0,y0,x1,y1):
    d.rectangle((x0,y0,x1,y1),fill=(98,94,120),outline=INK)
    for y in range(y0+5,y1,5):
        d.line((x0+1,y,x1-1,y),fill=(66,62,92))
        for x in range(x0+4+(y//5%2)*5,x1,10): d.line((x,y-4,x,y),fill=(66,62,92))
def merlons(x0,x1,y):
    for x in range(x0,x1-5,12): brick(x,y-6,x+6,y)
brick(0,58,W,74);merlons(2,W,58)
for x in (14,152): brick(x,34,x+26,74);merlons(x,x+32,34);d.rectangle((x+11,44,x+15,54),fill=INK)
def at(c,r):
    y=74+(H-74)*(r/4)**1.4; s=1+(y-74)/(H-74)*1.1
    return (W/2+(c-5)*19*s,y)
for r in range(4):
    for c in range(10): d.polygon([at(c,r),at(c+1,r),at(c+1,r+1),at(c,r+1)],fill=(214,208,224) if (r+c)%2 else (92,80,122))
g=Image.new('RGBA',(W,H));ImageDraw.Draw(g).ellipse((58,14,134,104),fill=(255,196,70,110));a.alpha_composite(g.filter(ImageFilter.GaussianBlur(9)))
ImageDraw.Draw(a).ellipse((72,93,120,104),fill=(30,20,40,150))
a.alpha_composite(piece(0,2),(64,22));a.save(R+'arena.png')

def chest():
    c=Image.new('RGBA',(48,40));d=ImageDraw.Draw(c)
    d.rounded_rectangle((2,3,45,37),7,fill=(150,86,40),outline=INK,width=2)
    for y in (10,27,32): d.line((4,y,43,y),fill=(104,54,28),width=1)
    d.rectangle((3,17,44,21),fill=(255,203,69),outline=INK)
    for x in (7,36): d.rectangle((x,4,x+4,36),fill=(234,166,42),outline=INK);d.line((x+1,6,x+1,34),fill=(255,229,126))
    d.rectangle((19,15,28,27),fill=(255,203,69),outline=INK);d.rectangle((23,19,24,23),fill=INK)
    return c
chest().save(R+'chest.png')
prev=Image.new('RGBA',(W*3+30,H*3+260),(58,44,79,255))
prev.alpha_composite(a.resize((W*3,H*3),0),(15,0))
for t in range(6): prev.alpha_composite(piece(t,2).resize((96,120),0),(t*96+10,H*3+5))
prev.alpha_composite(chest().resize((144,120),0),(10,H*3+130));prev.save('/tmp/prev.png')
