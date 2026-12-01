/*
 * G.S.O. - personaggi e mezzi (usati da game.js).
 * - Sprite dei personaggi (cartella img/gso, ricavati dai fogli dei personaggi con tools/extract_gso_sprites.py):
 *   Simon (s_*), la poliziotta (w_*), il ladro (t_*).
 * - drawSheriffCar: auto dello sceriffo con lampeggiante e scritta GSO CONCAMARISA.
 * - drawShieldTitle: titolo G.S.O. sullo scudetto della polizia.
 * - drawSpriteSheet: foglio con tutti gli sprite (pagina index.html?sheet=1).
 * Le funzioni comuni (ctx, INK, img, circle, star, roundRect, outlinedText, ...) sono in game.js.
 */
'use strict';

const SPRITE_NAMES = [
  's_portrait', 's_head', 's_walk1', 's_walk2', 's_walk3', 's_walk4', 's_walk5', 's_walk6',
  's_run1', 's_run2', 's_run3', 's_run4', 's_run5', 's_run6', 's_run7', 's_run8', 's_run9',
  's_victory', 's_pickup', 's_shoot', 's_dizzy',
  'w_portrait', 'w_stand1', 'w_stand2', 'w_stand3', 'w_walk1', 'w_walk2', 'w_walk3', 'w_walk4',
  'w_run1', 'w_run2', 'w_run3', 'w_run4', 'w_run5', 'w_run6', 'w_shoot', 'w_victory',
  't_portrait', 't_sneak1', 't_sneak2', 't_sneak3', 't_sneak4', 't_sneak5', 't_run1', 't_run2', 't_surprised'
];
const SIMON_REF = 254;   // altezza in pixel di Simon in piedi nel foglio (tutti gli sprite hanno la stessa scala)

/** Punto di appoggio orizzontale (frazione della larghezza) e bocca della pistola. */
const SPRITE_ANCHOR = { s_shoot: 0.3, w_shoot: 0.3, s_pickup: 0.42, s_dizzy: 0.5 };
const MUZZLE = { s_shoot: [0.947, 0.179], w_shoot: [0.946, 0.244] };

/**
 * Disegna uno sprite con la base in (x, gy). k = scala (pixel dello schermo per pixel del foglio).
 * facing -1 = specchiato. Restituisce il riquadro disegnato.
 */
function drawSprite(name, x, gy, k, facing = 1, alpha = 1, rot = 0) {
  const im = img[name];
  if (!im) return null;
  const w = im.width * k, h = im.height * k;
  const ax = (SPRITE_ANCHOR[name] || 0.5) * w;
  ctx.save();
  ctx.globalAlpha *= alpha;
  ctx.translate(x, gy);
  if (rot) ctx.rotate(rot);
  if (facing < 0) ctx.scale(-1, 1);
  ctx.drawImage(im, -ax, -h, w, h);
  ctx.restore();
  return { x: x - ax, y: gy - h, w, h };
}
/** Bocca della pistola nelle pose di sparo (coordinate dello schermo). */
function muzzleOf(name, x, gy, k) {
  const im = img[name], m = MUZZLE[name];
  const w = im.width * k, h = im.height * k, ax = (SPRITE_ANCHOR[name] || 0.5) * w;
  return [x - ax + m[0] * w, gy - h + m[1] * h];
}

/** Forma a scudo (distintivo) centrata in (x, y), mezza larghezza r. */
function shieldPath(x, y, r) {
  ctx.beginPath();
  ctx.moveTo(x - r, y - r * 0.75);
  ctx.lineTo(x - r * 0.4, y - r * 0.95);
  ctx.lineTo(x, y - r * 1.25);
  ctx.lineTo(x + r * 0.4, y - r * 0.95);
  ctx.lineTo(x + r, y - r * 0.75);
  ctx.lineTo(x + r * 0.95, y + r * 0.2);
  ctx.quadraticCurveTo(x + r * 0.8, y + r * 0.95, x, y + r * 1.35);
  ctx.quadraticCurveTo(x - r * 0.8, y + r * 0.95, x - r * 0.95, y + r * 0.2);
  ctx.closePath();
}

/** Titolo: G.S.O. sullo scudetto della polizia. r = mezza larghezza dello scudo. */
function drawShieldTitle(cx, cy, r, t) {
  const lw = Math.max(2, r * 0.04);
  ctx.save();
  ctx.fillStyle = 'rgba(0,0,0,0.35)';
  shieldPath(cx + r * 0.06, cy + r * 0.08, r); ctx.fill();
  const g = ctx.createLinearGradient(cx - r, cy - r, cx + r, cy + r);
  g.addColorStop(0, 'rgb(255,241,118)'); g.addColorStop(0.5, 'rgb(255,202,40)'); g.addColorStop(1, 'rgb(200,140,20)');
  shieldPath(cx, cy, r); ctx.fillStyle = g; ctx.fill(); ctx.lineWidth = lw * 1.4; ctx.strokeStyle = INK; ctx.stroke();
  shieldPath(cx, cy, r * 0.86); ctx.lineWidth = lw * 0.8; ctx.strokeStyle = 'rgb(200,140,20)'; ctx.stroke();
  star(cx, cy - r * 0.55, r * 0.26, 'rgb(30,136,229)', lw * 0.8);
  // fascia blu con il titolo
  const by = cy + r * 0.12, bh = r * 0.5, bw = r * 2.5;
  ctx.fillStyle = 'rgb(21,101,192)';
  ctx.beginPath();
  ctx.moveTo(cx - bw / 2, by - bh / 2); ctx.lineTo(cx + bw / 2, by - bh / 2); ctx.lineTo(cx + bw / 2 - r * 0.2, by); ctx.lineTo(cx + bw / 2, by + bh / 2);
  ctx.lineTo(cx - bw / 2, by + bh / 2); ctx.lineTo(cx - bw / 2 + r * 0.2, by); ctx.closePath();
  ctx.fill(); ctx.lineWidth = lw; ctx.strokeStyle = INK; ctx.stroke();
  ctx.font = `bold ${r * 0.48}px ${FONT}`;
  ctx.textAlign = 'center'; ctx.lineJoin = 'round';
  const pulse = 1 + 0.02 * Math.sin((t || 0) * 3);
  ctx.save(); ctx.translate(cx, by + r * 0.17); ctx.scale(pulse, pulse); ctx.transform(1, 0, -0.12, 1, 0, 0);
  ctx.lineWidth = r * 0.12; ctx.strokeStyle = INK; ctx.strokeText('G.S.O.', 0, 0);
  ctx.fillStyle = 'white'; ctx.fillText('G.S.O.', 0, 0);
  ctx.restore();
  for (const s of [-1, 0, 1]) star(cx + s * r * 0.32, cy + r * (0.72 - Math.abs(s) * 0.1), r * 0.08, 'rgb(30,136,229)', lw * 0.4);
  ctx.restore();
}

/**
 * Auto dello sceriffo (vista di lato, verso destra).
 * c = { x (centro), gy, L (lunghezza), t, lights, doorFront (0..1), doorRear (0..1), wheelRot, occupants }
 */
function drawSheriffCar(c) {
  const L = c.L, gy = c.gy, x = c.x, lw = Math.max(2, L * 0.008);
  const P = (fx, fy) => [x + fx * L, gy - fy * L];
  ctx.save();
  ctx.lineJoin = 'round'; ctx.lineWidth = lw; ctx.strokeStyle = INK;
  ctx.fillStyle = 'rgba(0,0,0,0.25)'; ctx.beginPath(); ctx.ellipse(x, gy + L * 0.005, L * 0.5, L * 0.03, 0, 0, Math.PI * 2); ctx.fill();
  // abitacolo
  const cab = [[-0.3, 0.24], [-0.2, 0.4], [0.06, 0.4], [0.2, 0.24]];
  ctx.beginPath(); cab.forEach(([a, b], i) => { const [px, py] = P(a, b); if (i) ctx.lineTo(px, py); else ctx.moveTo(px, py); }); ctx.closePath();
  ctx.fillStyle = 'white'; ctx.fill(); ctx.stroke();
  // finestrini, con gli agenti dentro durante l'arrivo
  const win = (pts, who) => {
    ctx.save();
    ctx.beginPath(); pts.forEach(([a, b], i) => { const [px, py] = P(a, b); if (i) ctx.lineTo(px, py); else ctx.moveTo(px, py); }); ctx.closePath();
    ctx.fillStyle = 'rgb(129,212,250)'; ctx.fill();
    if (who && c.occupants) {
      ctx.save(); ctx.clip();
      const [cx, cy] = P((pts[0][0] + pts[2][0]) / 2, 0.255);
      const im = img[who === 'simon' ? 's_head' : 'w_portrait'];
      if (im) {
        if (who === 'simon') { const hh = L * 0.2, ww = hh * im.width / im.height; ctx.drawImage(im, cx - ww / 2, cy - hh * 0.75, ww, hh); }
        else { const sh = im.height * 0.36, hh = L * 0.17, ww = hh * im.width / sh; ctx.drawImage(im, 0, 0, im.width, sh, cx - ww / 2, cy - hh * 0.8, ww, hh); }
      }
      ctx.restore();
    }
    ctx.lineWidth = lw; ctx.strokeStyle = INK; ctx.stroke();
    ctx.restore();
  };
  win([[-0.27, 0.26], [-0.19, 0.375], [-0.06, 0.375], [-0.06, 0.26]], 'woman');
  win([[-0.03, 0.26], [-0.03, 0.375], [0.05, 0.375], [0.17, 0.26]], 'simon');
  // carrozzeria: bianca sopra, nera sotto (stile sceriffo)
  roundRect(...P(-0.5, 0.25), L, L * 0.17, L * 0.04); ctx.fillStyle = 'white'; ctx.fill(); ctx.stroke();
  roundRect(...P(-0.5, 0.155), L, L * 0.075, L * 0.03); ctx.fillStyle = 'rgb(33,33,33)'; ctx.fill(); ctx.stroke();
  roundRect(...P(0.24, 0.25), L * 0.26, L * 0.06, L * 0.02); ctx.fillStyle = 'rgb(33,33,33)'; ctx.fill(); ctx.stroke();
  roundRect(...P(-0.5, 0.25), L * 0.18, L * 0.06, L * 0.02); ctx.fill(); ctx.stroke();
  // fari, luci, paraurti, barra di spinta
  roundRect(...P(0.47, 0.215), L * 0.03, L * 0.035, L * 0.008); ctx.fillStyle = 'rgb(255,241,118)'; ctx.fill(); ctx.stroke();
  roundRect(...P(-0.5, 0.215), L * 0.025, L * 0.035, L * 0.008); ctx.fillStyle = 'rgb(229,57,53)'; ctx.fill(); ctx.stroke();
  ctx.fillStyle = 'rgb(176,190,197)';
  roundRect(...P(0.46, 0.13), L * 0.06, L * 0.04, L * 0.01); ctx.fill(); ctx.stroke();
  roundRect(...P(-0.52, 0.13), L * 0.05, L * 0.04, L * 0.01); ctx.fill(); ctx.stroke();
  ctx.fillStyle = 'rgb(66,66,66)'; roundRect(...P(0.5, 0.2), L * 0.025, L * 0.1, L * 0.008); ctx.fill(); ctx.stroke();
  // portiere: posteriore con la stella, anteriore con la scritta GSO CONCAMARISA
  const door = (fx0, fx1, open, front) => {
    const [ax, ay] = P(fx0, 0.25), [bx] = P(fx1, 0.25), [, by] = P(fx0, 0.09);
    if (open > 0) { ctx.fillStyle = 'rgb(40,40,48)'; ctx.fillRect(ax, ay - L * 0.13, bx - ax, by - ay + L * 0.13); }
    ctx.save();
    const dw = (bx - ax) * (1 - 0.45 * open);
    ctx.translate(ax + open * (bx - ax) * 0.85, 0);
    ctx.lineWidth = lw; ctx.strokeStyle = INK;
    ctx.beginPath(); ctx.rect(0, ay, dw, by - ay); ctx.fillStyle = 'white'; ctx.fill(); ctx.stroke();
    ctx.beginPath(); ctx.rect(0, ay + (by - ay) * 0.58, dw, (by - ay) * 0.42); ctx.fillStyle = 'rgb(33,33,33)'; ctx.fill(); ctx.stroke();
    ctx.scale(dw / (bx - ax), 1);
    const midx = (bx - ax) / 2;
    ctx.textAlign = 'center'; ctx.lineJoin = 'round';
    if (front) {
      ctx.font = `bold ${L * 0.06}px ${FONT}`;
      ctx.lineWidth = L * 0.008; ctx.strokeStyle = INK; ctx.strokeText('GSO', midx, ay + L * 0.068);
      ctx.fillStyle = 'rgb(255,202,40)'; ctx.fillText('GSO', midx, ay + L * 0.068);
      ctx.font = `bold ${L * 0.0215}px ${FONT}`;
      ctx.fillStyle = 'rgb(21,101,192)'; ctx.fillText('CONCAMARISA', midx, ay + L * 0.092);
    } else {
      star(midx, ay + L * 0.045, L * 0.035, 'rgb(255,202,40)', lw * 0.6);
      ctx.font = `bold ${L * 0.018}px ${FONT}`; ctx.fillStyle = 'rgb(33,33,33)';
      ctx.fillText('SHERIFF', midx, ay + L * 0.092);
    }
    ctx.lineWidth = lw * 0.8; ctx.strokeStyle = INK;
    ctx.beginPath(); ctx.moveTo((bx - ax) * 0.75, ay + L * 0.02); ctx.lineTo((bx - ax) * 0.9, ay + L * 0.02); ctx.stroke();
    ctx.restore();
  };
  door(-0.28, -0.06, c.doorRear || 0, false);
  door(-0.04, 0.2, c.doorFront || 0, true);
  // ruote
  for (const fx of [-0.32, 0.32]) {
    const [wx] = P(fx, 0), wy = gy - L * 0.085, r = L * 0.085;
    circle(wx, wy, r, 'rgb(25,25,28)', INK, lw);
    circle(wx, wy, r * 0.55, 'rgb(176,190,197)', INK, lw * 0.7);
    ctx.strokeStyle = 'rgb(96,125,139)'; ctx.lineWidth = lw;
    for (let k = 0; k < 5; k++) {
      const a = (c.wheelRot || 0) + k * Math.PI * 2 / 5;
      ctx.beginPath(); ctx.moveTo(wx, wy); ctx.lineTo(wx + Math.cos(a) * r * 0.5, wy + Math.sin(a) * r * 0.5); ctx.stroke();
    }
    circle(wx, wy, r * 0.12, 'rgb(96,125,139)');
  }
  // lampeggiante sul tetto (rosso e blu alternati)
  const [lx, ly] = P(-0.09, 0.4), lwid = L * 0.2, lh = L * 0.035;
  const on = c.lights ? Math.floor((c.t || 0) * 4) % 2 : -1;
  ctx.lineWidth = lw; ctx.strokeStyle = INK;
  ctx.fillStyle = 'rgb(50,50,55)'; ctx.fillRect(lx - lwid / 2, ly - lh * 0.4, lwid, lh * 0.4);
  roundRect(lx - lwid / 2, ly - lh * 1.3, lwid / 2, lh, lh * 0.3); ctx.fillStyle = on === 0 ? 'rgb(255,82,82)' : 'rgb(140,20,20)'; ctx.fill(); ctx.stroke();
  roundRect(lx, ly - lh * 1.3, lwid / 2, lh, lh * 0.3); ctx.fillStyle = on === 1 ? 'rgb(68,138,255)' : 'rgb(20,40,120)'; ctx.fill(); ctx.stroke();
  if (on >= 0) {
    const gxp = on === 0 ? lx - lwid * 0.25 : lx + lwid * 0.25;
    const gr = ctx.createRadialGradient(gxp, ly - lh * 0.8, 0, gxp, ly - lh * 0.8, L * 0.25);
    gr.addColorStop(0, on === 0 ? 'rgba(255,60,60,0.55)' : 'rgba(60,120,255,0.55)'); gr.addColorStop(1, 'rgba(0,0,0,0)');
    ctx.fillStyle = gr; ctx.beginPath(); ctx.arc(gxp, ly - lh * 0.8, L * 0.25, 0, Math.PI * 2); ctx.fill();
  }
  ctx.strokeStyle = INK; ctx.lineWidth = lw * 0.6;
  const [ax2, ay2] = P(-0.42, 0.25); ctx.beginPath(); ctx.moveTo(ax2, ay2); ctx.lineTo(ax2 - L * 0.04, ay2 - L * 0.16); ctx.stroke();
  ctx.restore();
}

/** Foglio con tutti gli sprite del gioco (index.html?sheet=1). */
function drawSpriteSheet() {
  ctx.fillStyle = 'rgb(236,239,241)'; ctx.fillRect(0, 0, W, H);
  const lab = (s, x, y, size) => outlinedText(s, x, y, size, 'white');
  const rowH = H / 5.2, k = rowH * 0.8 / SIMON_REF, ls = rowH * 0.075;
  outlinedText('SPRITE DI G.S.O.', W * 0.42, rowH * 0.42, rowH * 0.26, 'rgb(30,136,229)');
  drawShieldTitle(W * 0.9, rowH * 0.5, rowH * 0.36, 0);
  const row = (names, gy, labels) => {
    // colonne larghe quanto ogni sprite, distribuite su tutta la pagina
    const ws = names.map(n => img[n].width * k), gap = (W - ws.reduce((a, b) => a + b, 0)) / (names.length + 1);
    let x = gap;
    names.forEach((n, i) => {
      const cx = x + ws[i] * (SPRITE_ANCHOR[n] || 0.5);
      drawSprite(n, cx, gy, k); lab(labels[i] || n, x + ws[i] / 2, gy + rowH * 0.12, ls);
      x += ws[i] + gap;
    });
  };
  row(['s_walk1', 's_walk2', 's_walk3', 's_walk4', 's_walk5', 's_walk6', 's_run1', 's_run3', 's_run5', 's_run7', 's_run9', 's_shoot', 's_pickup', 's_victory'],
    rowH * 1.95, ['Cammina 1', '2', '3', '4', '5', '6', 'Corre 1', '3', '5', '7', '9', 'Spara', 'Raccoglie', 'Esulta']);
  row(['w_stand1', 'w_stand2', 'w_walk1', 'w_walk2', 'w_walk3', 'w_walk4', 'w_run1', 'w_run2', 'w_run3', 'w_run4', 'w_run5', 'w_run6', 'w_shoot', 'w_victory'],
    rowH * 3.05, ['In piedi', '2', 'Cammina 1', '2', '3', '4', 'Corre 1', '2', '3', '4', '5', '6', 'Spara', 'Esulta']);
  const gy = rowH * 4.15, colW = W / 9;
  ['t_sneak1', 't_sneak2', 't_sneak3', 't_sneak4', 't_sneak5'].forEach((n, i) => { drawSprite(n, colW * (i * 0.85 + 0.6), gy, k * 1.1); lab(i ? String(i + 1) : 'Ladro corre 1', colW * (i * 0.85 + 0.6), gy + rowH * 0.12, ls); });
  drawSprite('t_surprised', colW * 4.9, gy, k * 1.1); lab('Ladro K.O.', colW * 4.9, gy + rowH * 0.12, ls);
  drawSack(colW * 5.6, gy - rowH * 0.15, rowH * 0.15, 2, false); drawSack(colW * 6.05, gy - rowH * 0.15, rowH * 0.15, 2, true);
  lab('Sacchi', colW * 5.85, gy + rowH * 0.12, ls);
  drawSheriffCar({ x: colW * 7.75, gy, L: colW * 1.9, t: 0, lights: true, doorFront: 0, doorRear: 0, wheelRot: 0, occupants: true });
  lab('Auto dello sceriffo', colW * 7.75, gy + rowH * 0.12, ls);
}
