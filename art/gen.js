const P = require('./pixel.js'), out = __dirname + '/../app/src/main/res/drawable-nodpi/';
const W = 32, H = 40;
const X = s => [1,3,5].map(i => parseInt(s.slice(i, i+2), 16));
// lathe profiles: [y, halfWidth] points, mirrored into a solid turned piece
const base = [[31,7],[33,9],[34,11],[37,11]];
const prof = [
 [[13,2],[14,4],[16,5],[19,4],[20,3],[21,6],[22,3],[29,5],...base],
 null,
 [[4,1],[6,2],[8,1],[9,3],[13,6],[17,5],[19,3],[20,6],[21,3],[29,5],...base],
 [[10,9],[15,9],[16,6],[28,6],[30,8],...base],
 [[9,9],[14,4],[17,3],[18,7],[19,3],[29,6],...base],
 [[11,8],[16,4],[18,7],[19,4],[29,6],...base]];
function mask(t, lift) {
  const b = new P.Buf(W, H), c = [255,255,255];
  const row = (y, h) => b.rect(16 - h, y, 16 + h, y + 1, c);
  const p = prof[t] || base;
  for (let i = 0; i < p.length - 1; i++) for (let y = p[i][0]; y <= p[i+1][0]; y++) {
    const k = (y - p[i][0]) / Math.max(1, p[i+1][0] - p[i][0]);
    row(y - (y < 31 ? lift : 0), Math.round(p[i][1] + (p[i+1][1] - p[i][1]) * k));
  }
  if (t === 1) b.poly([[10,31],[14,22],[13,19],[7,22],[5,18],[12,11],[15,5],[18,9],[23,12],[25,20],[22,31]].map(([x,y])=>[x,y-lift]), c);
  if (t === 3) for (const x of [11,18]) for (let y=10;y<13;y++) for(let i=0;i<3;i++) b.pset(x+i, y-lift, 0);
  if (t === 4) for (const x of [7,11,16,21,25]) { b.rect(x-1, 6-lift, x+1, 11-lift, c); b.rect(x-2, 5-lift, x+1, 7-lift, c); }
  if (t === 5) { b.rect(15, 2-lift, 18, 12-lift, c); b.rect(12, 5-lift, 21, 8-lift, c); }
  return b;
}
const ramps = [P.hueRamp(6,{hue:208,light:[0.2,0.9]}), P.hueRamp(6,{hue:352,light:[0.17,0.82]}), P.hueRamp(6,{hue:42,light:[0.22,0.9]})];
function piece(t, side, f) {
  const lift = [0,0,1,1][f], m = mask(t, lift), b = new P.Buf(W, H), r = ramps[side];
  for (let y = 0; y < H; y++) {
    let x = 0;
    while (x < W) {
      if (!m.get(x, y)) { x++; continue; }
      let e = x; while (e < W && m.get(e, y)) e++;
      for (let i = x; i < e; i++) {
        const u = (i - x + .5) / (e - x); // cylinder light from the left
        let s = u < .12 ? 3 : u < .38 ? 4 : u < .62 ? 3 : u < .82 ? 2 : 1;
        if (!m.get(i, y + 1)) s = 1; else if (!m.get(i, y - 1)) s = Math.min(5, s + 1);
        if (Math.abs(i + y - (14 + f * 10)) < 1 && u < .5) s = 5; // travelling glint
        b.pset(i, y, r[s]);
      }
      x = e;
    }
  }
  if (t === 1) { b.rect(13, 12-lift, 15, 14-lift, r[0]); b.line(18, 12-lift, 22, 20-lift, r[1]); }
  if (t === 2) b.line(18, 9-lift, 14, 15-lift, r[0]);
  const o = P.outline(b, X('#171025')), c = new P.Buf(W, H);
  for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) { const v = o.get(x + 1, y + 1); if (v) c.pset(x, y, v); }
  return c;
}
const all = [];
for (let s = 0; s < 3; s++) for (let t = 0; t < 6; t++) for (let f = 0; f < 4; f++) all.push(piece(t, s, f));
P.save(P.pack(all, { cols: 4, pad: 0 }), out + 'pieces.png');
P.save(P.sheet(all.filter((_, i) => i % 4 === 0), { cols: 6, scale: 5 }), __dirname + '/preview.png');

// backdrop: dusk sky, moon, castle, checker floor
const bg = new P.Buf(90, 180), sky = ['#140f2e','#201747','#33205f','#532d75','#86407c','#c25e74'].map(X);
for (let y = 0; y < 180; y++) for (let x = 0; x < 90; x++) bg.pset(x, y, sky[P.band(Math.min(.99, y / 120), 6, x, y, .35)]);
const rnd = P.rng(7);
for (let i = 0; i < 45; i++) bg.pset(rnd() * 90 | 0, rnd() * 60 | 0, X('#cfc6ff'));
for (let y = -9; y <= 9; y++) for (let x = -9; x <= 9; x++) if (x*x + y*y < 81) bg.pset(68+x, 24+y, (x-3)**2 + (y+2)**2 < 40 ? '#f4d9a8' : X('#fff1cf'));
for (const [x, w, top] of [[0,12,92],[10,8,104],[18,10,84],[62,10,86],[72,8,102],[78,12,90],[28,34,112]]) {
  bg.rect(x, top, x + w, 130, X('#1b1238'));
  for (let i = x; i < x + w; i += 4) bg.rect(i, top - 3, i + 2, top, X('#1b1238'));
  if (w < 20) bg.rect(x + w/2 - 1, top + 6, x + w/2 + 1, top + 9, X('#ffc93c'));
}
for (let y = 130; y < 180; y++) for (let x = 0; x < 90; x++) {
  const d = (y - 122) / 8, cx = Math.floor((x - 45) / d / 1.6), cy = Math.floor(60 / (y - 122));
  bg.pset(x, y, (cx + cy) & 1 ? '#2a1d4f' : X('#3b2a68'));
}
P.save(bg, out + 'backdrop.png');
