/*
 * G.S.O. - personaggi e mezzi (usati da game.js).
 * - Sprite dei personaggi (cartella img/gso, ricavati dai fogli dei personaggi con tools/extract_gso_sprites.py):
 *   Simon (s_*), la poliziotta (w_*), il ladro (t_*).
 * - drawGsoCar: auto G.S.O. (img/gso/car.png) con lampeggiante e scritta CONCAMARISA.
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
  'w_run1', 'w_run2', 'w_run3', 'w_run4', 'w_run5', 'w_run6', 'w_shoot', 'w_victory', 'w_pickup',
  't_portrait', 't_sneak1', 't_sneak2', 't_sneak3', 't_sneak4', 't_sneak5', 't_run1', 't_run2', 't_surprised', 'car'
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
 * Auto G.S.O. (immagine img/gso/car.png, vista di lato verso destra) con lampeggiante sul tetto
 * e scritta CONCAMARISA sotto il tricolore.
 * c = { x (centro), gy (suolo), L (lunghezza), t (tempo), lights }
 */
const CAR_ASPECT = 269 / 900;          // altezza / lunghezza dell'immagine
function drawGsoCar(c) {
  const im = img.car;
  if (!im) return;
  const L = c.L, h = L * CAR_ASPECT, x0 = c.x - L / 2, top = c.gy - h;
  const P = (fx, fy) => [x0 + fx * L, top + fy * h];
  ctx.save();
  // ombra
  ctx.fillStyle = 'rgba(0,0,0,0.25)';
  ctx.beginPath(); ctx.ellipse(c.x, c.gy, L * 0.47, h * 0.05, 0, 0, Math.PI * 2); ctx.fill();
  ctx.drawImage(im, x0, top, L, h);
  // scritta sotto il tricolore della portiera
  const [tx, ty] = P(0.505, 0.795);
  outlinedText('CONCAMARISA', tx, ty, h * 0.075, 'white');
  // lampeggiante rosso e blu sul tetto
  const [bx, by] = P(0.5, 0.06), bw = L * 0.13, bh = h * 0.07, lw = Math.max(1.5, L * 0.005);
  const on = Math.floor(c.t * 4) % 2 === 0;
  ctx.fillStyle = 'rgb(33,33,33)';
  roundRect(bx - bw * 0.42, by - bh * 0.15, bw * 0.84, bh * 0.4, bh * 0.1); ctx.fill();
  for (const [side, col, lit] of [[-1, 'rgb(229,57,53)', on], [1, 'rgb(30,136,229)', !on]]) {
    const lx = bx + side * bw * 0.25;
    ctx.fillStyle = c.lights && lit ? col : side < 0 ? 'rgb(120,40,40)' : 'rgb(30,60,120)';
    roundRect(lx - bw * 0.24, by - bh, bw * 0.48, bh, bh * 0.35); ctx.fill();
    ctx.lineWidth = lw; ctx.strokeStyle = INK; ctx.stroke();
    if (c.lights && lit) {
      const g = ctx.createRadialGradient(lx, by - bh / 2, 0, lx, by - bh / 2, L * 0.16);
      g.addColorStop(0, side < 0 ? 'rgba(255,82,82,0.55)' : 'rgba(68,138,255,0.55)'); g.addColorStop(1, 'rgba(0,0,0,0)');
      ctx.fillStyle = g; ctx.beginPath(); ctx.arc(lx, by - bh / 2, L * 0.16, 0, Math.PI * 2); ctx.fill();
    }
  }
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
  row(['s_walk1', 's_walk2', 's_walk3', 's_walk4', 's_walk5', 's_walk6', 's_run1', 's_run3', 's_run5', 's_run7', 's_run9', 's_shoot', 's_victory'],
    rowH * 1.95, ['Cammina 1', '2', '3', '4', '5', '6', 'Corre 1', '3', '5', '7', '9', 'Spara', 'Esulta']);
  row(['w_stand1', 'w_stand2', 'w_walk1', 'w_walk2', 'w_walk3', 'w_walk4', 'w_run1', 'w_run2', 'w_run3', 'w_run4', 'w_run5', 'w_run6', 'w_pickup', 'w_victory'],
    rowH * 3.05, ['In piedi', '2', 'Cammina 1', '2', '3', '4', 'Corre 1', '2', '3', '4', '5', '6', 'Raccoglie', 'Esulta']);
  const gy = rowH * 4.15, colW = W / 9;
  ['t_sneak1', 't_sneak2', 't_sneak3', 't_sneak4', 't_sneak5'].forEach((n, i) => { drawSprite(n, colW * (i * 0.85 + 0.6), gy, k * 1.1); lab(i ? String(i + 1) : 'Ladro corre 1', colW * (i * 0.85 + 0.6), gy + rowH * 0.12, ls); });
  drawSprite('t_surprised', colW * 4.9, gy, k * 1.1); lab('Ladro K.O.', colW * 4.9, gy + rowH * 0.12, ls);
  drawSack(colW * 5.6, gy - rowH * 0.15, rowH * 0.15, 2, false); drawSack(colW * 6.05, gy - rowH * 0.15, rowH * 0.15, 2, true);
  lab('Sacchi', colW * 5.85, gy + rowH * 0.12, ls);
  drawGsoCar({ x: colW * 7.75, gy, L: colW * 2.1, t: 0, lights: true });
  lab('Auto G.S.O.', colW * 7.75, gy + rowH * 0.12, ls);
}
