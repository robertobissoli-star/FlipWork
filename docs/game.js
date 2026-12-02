/*
 * POLIZIESCO G.S.O. - gioco a sviluppo orizzontale (web e app Android).
 * Due agenti (Simon e la sua collega) pattugliano la citta'. I ladri in pigiama a righe
 * escono dalle porte con un sacco di banconote e scappano verso destra.
 * Tocca lo schermo: Simon spara in quella direzione. Il ladro colpito finisce K.O. e
 * lascia il sacco: Simon corre a raccogliere i soldi e guadagna punti.
 * Ogni ladro che scappa costa un distintivo: senza distintivi la partita finisce.
 * Unita' di gioco: u = 1% dell'altezza dello schermo.
 */
'use strict';

const INK = 'rgb(25,20,30)';
const FONT = "'Chalkboard SE','Comic Sans MS','Comic Neue',cursive,sans-serif";

// ======================================================================= ponte con l'app Android
const Native = window.AndroidBridge || null;          // presente solo dentro l'app Android
function openLink(url) {
  if (Native && Native.openUrl) Native.openUrl(url);
  else window.open(url, '_blank', 'noopener');
}
function vibrate(ms) {
  try {
    if (Native && Native.vibrate) Native.vibrate(ms);
    else if (navigator.vibrate) navigator.vibrate(ms);
  } catch (e) { /* niente vibrazione */ }
}

// ======================================================================= salvataggio
const store = {
  get(k, d) { try { const v = localStorage.getItem('gso_' + k); return v === null ? d : JSON.parse(v); } catch (e) { return d; } },
  set(k, v) { try { localStorage.setItem('gso_' + k, JSON.stringify(v)); } catch (e) { /* memoria non disponibile */ } }
};
const settings = { music: store.get('music', true), voice: store.get('voice', true) };

// ======================================================================= utilita'
const rnd = Math.random;
const clamp = (v, a, b) => Math.max(a, Math.min(b, v));
const rgb = (r, g, b, a) => a === undefined ? `rgb(${r},${g},${b})` : `rgba(${r},${g},${b},${a})`;
const easeOutBack = t => { const c1 = 1.70158, c3 = c1 + 1, x = t - 1; return 1 + c3 * x * x * x + c1 * x * x; };
const euro = n => '€ ' + Math.round(n).toLocaleString('it-IT');
function seeded(seed) { let s = seed >>> 0; return () => { s = (s * 1664525 + 1013904223) >>> 0; return s / 4294967296; }; }

// ======================================================================= canvas
const cv = document.getElementById('c');
const ctx = cv.getContext('2d');
let W = 0, H = 0, DPR = 1;

// ======================================================================= immagini (personaggi)
const img = {};
function loadImages() {
  return Promise.all(SPRITE_NAMES.map(n => new Promise(res => {
    const i = new Image();
    i.onload = () => { img[n] = i; res(); };
    i.onerror = () => res();
    i.src = `img/gso/${n}.png`;
  })));
}

// ======================================================================= audio
const SR = 22050;
const Snd = {
  ctx: null, buf: {}, music: null, musicSrc: null, musicGain: null, sfxGain: null, unlocked: false,
  init() {
    const AC = window.AudioContext || window.webkitAudioContext;
    if (!AC) return;
    try {
      this.ctx = new AC();
      this.sfxGain = this.ctx.createGain(); this.sfxGain.gain.value = 0.85; this.sfxGain.connect(this.ctx.destination);
      this.musicGain = this.ctx.createGain(); this.musicGain.gain.value = 0.2; this.musicGain.connect(this.ctx.destination);
      for (const [id, data] of Object.entries(synthAll())) this.buf[id] = this.toBuffer(data);
      this.music = this.toBuffer(composeMusic());
    } catch (e) { this.ctx = null; }
  },
  toBuffer(data) { const b = this.ctx.createBuffer(1, data.length, SR); b.getChannelData(0).set(data); return b; },
  unlock() {
    if (!this.ctx) return;
    if (this.ctx.state !== 'running') this.ctx.resume();
    if (!this.unlocked) {
      this.unlocked = true;
      const s = this.ctx.createBufferSource(); s.buffer = this.ctx.createBuffer(1, 1, SR); s.connect(this.ctx.destination); s.start(0);
    }
  },
  play(id, vol = 1) {
    if (!this.ctx || !this.buf[id]) return;
    const s = this.ctx.createBufferSource();
    s.buffer = this.buf[id];
    if (vol !== 1) { const g = this.ctx.createGain(); g.gain.value = vol; s.connect(g); g.connect(this.sfxGain); }
    else s.connect(this.sfxGain);
    s.start(0);
  },
  setMusic(on) {
    if (!this.ctx || !this.music) return;
    if (on && !this.musicSrc && this.unlocked) {
      const s = this.ctx.createBufferSource();
      s.buffer = this.music; s.loop = true; s.connect(this.musicGain); s.start(0);
      this.musicSrc = s;
    } else if (!on && this.musicSrc) {
      try { this.musicSrc.stop(); } catch (e) { /* gia' fermo */ }
      this.musicSrc = null;
    }
  }
};

function tone(seconds, fn) {
  const n = Math.floor(SR * seconds), out = new Float32Array(n);
  for (let i = 0; i < n; i++) out[i] = clamp(fn(i / SR, i), -1, 1) * 0.92;
  return out;
}
const sq = p => ((p % 1) < 0.5 ? 1 : -1);

/** Effetti sonori sintetizzati. */
function synthAll() {
  const S = {};
  // sparo: schiocco di rumore + colpo basso
  S.shot = tone(0.2, t => (rnd() * 2 - 1) * Math.exp(-t * 45) * 0.8 + Math.sin(2 * Math.PI * (160 - 300 * t) * t) * Math.exp(-t * 30) * 0.5);
  // ladro colpito: "bonk" e lamento
  let ph = 0;
  S.hit = tone(0.45, t => {
    ph += (190 - 110 * t / 0.45) / SR;
    const ugh = t > 0.08 ? (2 * (ph % 1) - 1) * Math.exp(-(t - 0.08) * 6) * 0.35 : 0;
    return Math.sin(2 * Math.PI * 600 * t) * Math.exp(-t * 40) * 0.5 + ugh;
  });
  // soldi raccolti: "cha-ching"
  S.cash = tone(0.7, t => {
    const a = t < 0.09 ? (rnd() * 2 - 1) * Math.exp(-t * 50) * 0.4 : 0;
    const b1 = t > 0.08 ? Math.sin(2 * Math.PI * 1568 * t) * Math.exp(-(t - 0.08) * 7) * 0.35 : 0;
    const b2 = t > 0.18 ? Math.sin(2 * Math.PI * 2093 * t) * Math.exp(-(t - 0.18) * 6) * 0.35 : 0;
    return a + b1 + b2;
  });
  // ladro scappato
  S.escape = tone(0.6, t => sq((520 - 380 * t / 0.6) * t) * 0.25 * Math.exp(-t * 2.5));
  // sirena (inizio partita)
  S.siren = tone(1.4, t => {
    const f = Math.floor(t / 0.35) % 2 === 0 ? 960 : 770;
    const env = t < 0.05 ? t / 0.05 : t > 1.25 ? (1.4 - t) / 0.15 : 1;
    return (Math.sin(2 * Math.PI * f * t) * 0.35 + sq(f * t) * 0.08) * env;
  });
  let lp = 0;
  S.step = tone(0.07, t => { lp += ((rnd() * 2 - 1) - lp) * 0.15; return (lp * 0.5 + Math.sin(2 * Math.PI * 110 * t) * 0.4) * Math.exp(-t * 55) * 0.5; });
  S.tick = tone(0.06, t => Math.sin(2 * Math.PI * 1200 * t) * Math.exp(-t * 70) * 0.4);
  S.end = tone(0.75, t => { const f = t < 0.2 ? 660 : t < 0.4 ? 520 : 392, l = t < 0.2 ? t : t < 0.4 ? t - 0.2 : t - 0.4; return sq(f * t) * 0.3 * Math.exp(-l * 6); });
  const notes = [523, 523, 523, 659, 784, 659, 784, 1047], dur = [0.12, 0.12, 0.12, 0.3, 0.2, 0.12, 0.2, 0.6];
  S.record = tone(1.6, t => {
    let st = 0, f = 0, l = 0;
    for (let i = 0; i < notes.length; i++) { if (t >= st && t < st + dur[i]) { f = notes[i]; l = t - st; } st += dur[i]; }
    return f === 0 ? 0 : (sq(f * t) * 0.18 + Math.sin(2 * Math.PI * f * t) * 0.25) * Math.exp(-l * 3);
  });
  return S;
}

/** Musica "da poliziesco" rilassata: basso che cammina, accordi morbidi, vibrafono. 8 battute in loop. */
function composeMusic() {
  const eighth = 0.3125, e = Math.floor(eighth * SR), bar = e * 8, bars = 8;
  const mix = new Float32Array(bar * bars);
  const fr = m => 440 * Math.pow(2, (m - 69) / 12);
  const chords = [[38, [0, 3, 7, 10]], [43, [0, 4, 7, 10]], [38, [0, 3, 7, 10]], [43, [0, 4, 7, 10]],
    [46, [0, 4, 7, 11]], [45, [0, 4, 7, 10]], [38, [0, 3, 7, 10]], [45, [0, 4, 7, 10]]];
  const vibes = [[[0, 69, 2], [3, 72, 1], [4, 74, 3]], [[0, 71, 2], [2, 74, 2], [4, 77, 4]], [[0, 74, 2], [2, 72, 2], [4, 69, 4]],
    [[2, 71, 2], [4, 67, 4]], [[0, 70, 2], [2, 74, 2], [4, 77, 2], [6, 76, 2]], [[0, 73, 3], [4, 76, 4]],
    [[0, 77, 2], [2, 76, 2], [4, 74, 4]], [[0, 73, 2], [2, 69, 2], [4, 64, 4]]];
  function add(st, ln, gen) { for (let i = 0; i < ln && st + i < mix.length; i++) mix[st + i] += gen(i / SR, i, ln); }
  for (let b = 0; b < bars; b++) {
    const bs = b * bar, [root, iv] = chords[b];
    // basso che cammina (semiminime)
    const walk = [root, root + iv[1], root + iv[2], root + (b % 2 ? 11 : 10)];
    walk.forEach((m, q) => add(bs + q * e * 2, e * 2, (t, i, ln) => {
      const f = fr(m), env = Math.min(1, i / (0.01 * SR)) * Math.exp(-t * 3) * (i > ln - 400 ? (ln - i) / 400 : 1);
      return (Math.sin(2 * Math.PI * f * t) + 0.25 * Math.sin(4 * Math.PI * f * t)) * env * 0.32;
    }));
    // accordi in levare
    for (const pos of [3, 7]) for (const x of iv) add(bs + pos * e, Math.floor(e * 1.4), t =>
      Math.sin(2 * Math.PI * fr(root + 24 + x) * t) * Math.exp(-t * 7) * 0.06);
    // vibrafono
    for (const [pos, m, d] of vibes[b]) add(bs + pos * e, d * e, t =>
      Math.sin(2 * Math.PI * fr(m) * t) * Math.exp(-t * 2.2) * (0.75 + 0.25 * Math.sin(2 * Math.PI * 5.5 * t)) * 0.2);
    // spazzola leggera sugli ottavi
    for (let k = 0; k < 8; k++) {
      let prev = 0;
      add(bs + k * e, Math.floor(0.05 * SR), t => { const n = rnd() * 2 - 1, hp = n - prev; prev = n; return hp * Math.exp(-t * 70) * (k % 2 ? 0.035 : 0.05); });
    }
  }
  let peak = 0.001;
  for (const v of mix) peak = Math.max(peak, Math.abs(v));
  for (let i = 0; i < mix.length; i++) mix[i] *= 0.8 / peak;
  return mix;
}

// ======================================================================= voce (solo browser)
const Voice = {
  voice: null, unlocked: false,
  init() {
    if (!('speechSynthesis' in window)) return;
    const pick = () => { this.voice = speechSynthesis.getVoices().find(v => (v.lang || '').toLowerCase().startsWith('it')) || null; };
    pick(); speechSynthesis.onvoiceschanged = pick;
  },
  unlock() {
    if (!('speechSynthesis' in window) || this.unlocked) return;
    this.unlocked = true;
    try { const u = new SpeechSynthesisUtterance(' '); u.volume = 0; speechSynthesis.speak(u); } catch (e) { /* niente voce */ }
  },
  say(text, pitch = 1.1) {
    if (!settings.voice || !('speechSynthesis' in window)) return;
    try {
      speechSynthesis.cancel();
      const u = new SpeechSynthesisUtterance(text);
      u.lang = 'it-IT'; if (this.voice) u.voice = this.voice; u.pitch = pitch; u.rate = 1.05;
      speechSynthesis.speak(u);
    } catch (e) { /* resta il fumetto */ }
  }
};

// ======================================================================= disegno comune
function outlinedText(s, x, y, size, color, alpha = 1, align = 'center') {
  if (size < 1) return;
  ctx.save();
  ctx.globalAlpha *= clamp(alpha, 0, 1);
  ctx.font = `bold ${size}px ${FONT}`;
  ctx.textAlign = align; ctx.textBaseline = 'alphabetic'; ctx.lineJoin = 'round';
  ctx.lineWidth = size * 0.16; ctx.strokeStyle = INK; ctx.strokeText(s, x, y);
  ctx.fillStyle = color; ctx.fillText(s, x, y);
  ctx.restore();
}
function roundRect(x, y, w, h, r) {
  r = Math.max(0, Math.min(r, w / 2, h / 2));
  ctx.beginPath();
  ctx.moveTo(x + r, y);
  ctx.arcTo(x + w, y, x + w, y + h, r); ctx.arcTo(x + w, y + h, x, y + h, r);
  ctx.arcTo(x, y + h, x, y, r); ctx.arcTo(x, y, x + w, y, r);
  ctx.closePath();
}
function circle(x, y, r, fill, stroke, lw) {
  ctx.beginPath(); ctx.arc(x, y, Math.max(0.1, r), 0, Math.PI * 2);
  if (fill) { ctx.fillStyle = fill; ctx.fill(); }
  if (stroke) { ctx.lineWidth = lw; ctx.strokeStyle = stroke; ctx.stroke(); }
}
function star(x, y, r, fill, lw) {
  ctx.beginPath();
  for (let i = 0; i < 10; i++) {
    const a = -Math.PI / 2 + i * Math.PI / 5, rr = i % 2 === 0 ? r : r * 0.45;
    if (i === 0) ctx.moveTo(x + Math.cos(a) * rr, y + Math.sin(a) * rr); else ctx.lineTo(x + Math.cos(a) * rr, y + Math.sin(a) * rr);
  }
  ctx.closePath(); ctx.fillStyle = fill; ctx.fill();
  if (lw) { ctx.lineWidth = lw; ctx.strokeStyle = INK; ctx.stroke(); }
}

/** Titolo da fumetto (stile anni '70, colori polizia). */
const TITLE_POLICE = { top: 'rgb(255,255,255)', mid: 'rgb(144,202,249)', bottom: 'rgb(30,136,229)', border: 'rgb(255,214,0)', extrude: 'rgb(183,28,28)' };
function heroTitle(text, cx, baseY, maxW, st = TITLE_POLICE) {
  ctx.save();
  ctx.font = `bold 100px ${FONT}`;
  const w100 = ctx.measureText(text).width * 1.25;
  const size = Math.min(maxW / w100 * 100, maxW * 0.3);
  ctx.font = `bold ${size}px ${FONT}`;
  ctx.textAlign = 'center'; ctx.lineJoin = 'round';
  const widths = [...text].map(ch => ctx.measureText(ch).width);
  const spacing = size * 0.02;
  const total = widths.reduce((a, b) => a + b, 0) + spacing * (text.length - 1);
  const radius = total * 1.5, depth = size * 0.15;
  const pos = [];
  let acc = -total / 2;
  for (let i = 0; i < text.length; i++) {
    const a = (acc + widths[i] / 2) / radius;
    pos.push([cx + radius * Math.sin(a), baseY + radius * (1 - Math.cos(a)), a]);
    acc += widths[i] + spacing;
  }
  const letter = (i, dx, dy, draw) => {
    ctx.save(); ctx.translate(pos[i][0] + dx, pos[i][1] + dy); ctx.rotate(pos[i][2]); ctx.transform(1, 0, -0.18, 1, 0, 0);
    draw(text[i]); ctx.restore();
  };
  for (let s = 10; s >= 1; s--) {
    const d = depth * s / 10;
    for (let i = 0; i < text.length; i++) letter(i, d * 0.6, d, ch => {
      ctx.fillStyle = ctx.strokeStyle = s === 10 ? INK : st.extrude; ctx.lineWidth = size * 0.16;
      ctx.fillText(ch, 0, 0); ctx.strokeText(ch, 0, 0);
    });
  }
  for (let i = 0; i < text.length; i++) letter(i, 0, 0, ch => { ctx.strokeStyle = INK; ctx.lineWidth = size * 0.2; ctx.strokeText(ch, 0, 0); });
  for (let i = 0; i < text.length; i++) letter(i, 0, 0, ch => { ctx.strokeStyle = st.border; ctx.lineWidth = size * 0.11; ctx.strokeText(ch, 0, 0); });
  for (let i = 0; i < text.length; i++) letter(i, 0, 0, ch => {
    const g = ctx.createLinearGradient(0, -size * 0.75, 0, 0);
    g.addColorStop(0, st.top); g.addColorStop(0.5, st.mid); g.addColorStop(1, st.bottom);
    ctx.fillStyle = g; ctx.fillText(ch, 0, 0);
  });
  ctx.restore();
}

function cartoonButton(label, cx, cy, w, h, color, pressed, icon) {
  const r = h / 2;
  ctx.save();
  ctx.fillStyle = 'rgba(0,0,0,0.35)'; roundRect(cx - w / 2, cy - h / 2 + h * 0.1, w, h, r); ctx.fill();
  ctx.fillStyle = color; roundRect(cx - w / 2, cy - h / 2 + (pressed ? h * 0.06 : 0), w, h, r); ctx.fill();
  ctx.lineWidth = Math.max(3, h * 0.07); ctx.strokeStyle = INK; ctx.stroke();
  ctx.restore();
  let tx = cx;
  if (icon === 'book') {
    const ix = cx - w / 2 + h * 0.75, iy = cy, s = h * 0.32;
    ctx.save();
    ctx.fillStyle = 'rgb(255,235,59)'; ctx.strokeStyle = INK; ctx.lineWidth = Math.max(2, h * 0.04);
    roundRect(ix - s, iy - s * 0.8, s, s * 1.6, s * 0.15); ctx.fill(); ctx.stroke();
    roundRect(ix, iy - s * 0.8, s, s * 1.6, s * 0.15); ctx.fill(); ctx.stroke();
    ctx.restore();
    tx = (cx - w / 2 + h * 1.2 + cx + w / 2) / 2;
  }
  outlinedText(label, tx, cy + h * 0.15 + (pressed ? h * 0.06 : 0), h * 0.42, 'white');
  return { x: cx - w / 2, y: cy - h / 2, w, h };
}
const hit = (r, x, y) => r && x >= r.x && x <= r.x + r.w && y >= r.y && y <= r.y + r.h;

// ======================================================================= oggetti disegnati
/** Sacco di banconote (sulle spalle del ladro o a terra dopo il K.O.). */
function drawSack(x, y, r, lw, gold) {
  ctx.save();
  for (let i = -1; i <= 1; i++) {
    ctx.save(); ctx.translate(x + i * r * 0.35, y - r * 0.95); ctx.rotate(i * 0.35);
    ctx.fillStyle = 'rgb(129,199,132)'; ctx.fillRect(-r * 0.22, -r * 0.45, r * 0.44, r * 0.6);
    ctx.lineWidth = lw * 0.7; ctx.strokeStyle = INK; ctx.strokeRect(-r * 0.22, -r * 0.45, r * 0.44, r * 0.6);
    circle(0, -r * 0.15, r * 0.1, 'rgb(56,142,60)');
    ctx.restore();
  }
  ctx.beginPath();
  ctx.moveTo(x - r * 0.35, y - r * 0.75);
  ctx.bezierCurveTo(x - r * 1.2, y - r * 0.4, x - r * 1.1, y + r * 0.9, x, y + r * 0.9);
  ctx.bezierCurveTo(x + r * 1.1, y + r * 0.9, x + r * 1.2, y - r * 0.4, x + r * 0.35, y - r * 0.75);
  ctx.closePath();
  ctx.fillStyle = gold ? 'rgb(255,213,79)' : 'rgb(215,180,130)'; ctx.fill();
  ctx.lineWidth = lw; ctx.strokeStyle = INK; ctx.stroke();
  ctx.fillStyle = 'rgb(121,85,72)'; ctx.fillRect(x - r * 0.4, y - r * 0.82, r * 0.8, r * 0.16);
  ctx.strokeRect(x - r * 0.4, y - r * 0.82, r * 0.8, r * 0.16);
  outlinedText('€', x, y + r * 0.45, r * 0.9, gold ? 'rgb(255,111,0)' : 'rgb(56,142,60)');
  ctx.restore();
}

// ======================================================================= schermate
let screen = 'loading', screenT = 0, pressedBtn = null;

/** Locandina in stile anni '70: i due agenti schiena contro schiena (ritratti dei fogli personaggi). */
function drawPoster(cx, top, w, h, t) {
  ctx.save();
  roundRect(cx - w / 2, top, w, h, w * 0.03);
  ctx.save(); ctx.clip();
  const g = ctx.createLinearGradient(0, top, 0, top + h);
  g.addColorStop(0, 'rgb(74,20,140)'); g.addColorStop(0.55, 'rgb(216,27,96)'); g.addColorStop(1, 'rgb(255,145,0)');
  ctx.fillStyle = g; ctx.fillRect(cx - w / 2, top, w, h);
  ctx.fillStyle = 'rgba(255,255,255,0.10)';
  const big = Math.max(w, h), oy = top + h * 0.55;
  for (let i = 0; i < 12; i++) {
    const a0 = t * 0.2 + i * Math.PI / 6, a1 = a0 + Math.PI / 14;
    ctx.beginPath(); ctx.moveTo(cx, oy);
    ctx.lineTo(cx + Math.cos(a0) * big, oy + Math.sin(a0) * big); ctx.lineTo(cx + Math.cos(a1) * big, oy + Math.sin(a1) * big);
    ctx.closePath(); ctx.fill();
  }
  ctx.fillStyle = 'rgba(40,10,60,0.55)';
  const r = seeded(9);
  for (let bx = cx - w / 2; bx < cx + w / 2;) { const bw = w * (0.06 + r() * 0.08), bh = h * (0.15 + r() * 0.3); ctx.fillRect(bx, top + h - bh, bw, bh); bx += bw + w * 0.01; }
  const gy = top + h * 1.0, ph = h * 0.95;
  const wp = img.w_portrait, sp = img.s_portrait;
  if (wp && sp) {
    const kw = ph * 0.92 / wp.height, ks = ph / sp.height;
    ctx.save(); ctx.translate(cx - w * 0.2, 0); ctx.scale(-1, 1);       // lei guarda a sinistra
    ctx.drawImage(wp, -wp.width * kw / 2, gy - wp.height * kw, wp.width * kw, wp.height * kw);
    ctx.restore();
    ctx.drawImage(sp, cx + w * 0.18 - sp.width * ks / 2, gy - sp.height * ks, sp.width * ks, sp.height * ks);
  }
  for (let i = 0; i < 6; i++) star(cx - w / 2 + w * (0.1 + 0.16 * i), top + h * (0.08 + 0.04 * Math.sin(t * 2 + i)), w * 0.018, 'rgba(255,255,255,0.85)');
  ctx.restore();
  ctx.lineWidth = Math.max(3, w * 0.012); ctx.strokeStyle = 'white'; ctx.stroke();
  ctx.lineWidth = Math.max(2, w * 0.005); ctx.strokeStyle = INK; ctx.stroke();
  ctx.restore();
}

const splash = {
  draw(t) {
    ctx.fillStyle = 'rgb(26,20,40)'; ctx.fillRect(0, 0, W, H);
    if (W > H) {
      const ph = H * 0.86, pw = Math.min(W * 0.52, ph * 1.25);
      drawPoster(W * 0.29, H * 0.07, pw, ph, t);
      const cx = W * 0.77;
      drawShieldTitle(cx, H * 0.36, H * 0.22, t);
      outlinedText('CONCAMARISA', cx, H * 0.74, Math.min(H * 0.1, W * 0.045), 'rgb(255,213,79)');
      outlinedText('Tocca per entrare', cx, H * 0.9, H * 0.055, 'white');
    } else {
      const pw = W * 0.92, ph = Math.min(H * 0.48, pw * 1.15);
      drawPoster(W / 2, H * 0.04, pw, ph, t);
      const ty = H * 0.04 + ph;
      drawShieldTitle(W / 2, ty + H * 0.14, W * 0.22, t);
      outlinedText('CONCAMARISA', W / 2, H * 0.87, W * 0.1, 'rgb(255,213,79)');
      outlinedText('Tocca per entrare', W / 2, H * 0.965, W * 0.05, 'white');
    }
  },
  update() { if (screenT > 6) goMenu(); },
  down() { pressedBtn = null; },
  up() { goMenu(); }
};

const menu = {
  rects: {},
  draw(t) {
    const g = ctx.createLinearGradient(0, 0, 0, H);
    g.addColorStop(0, 'rgb(74,20,140)'); g.addColorStop(0.6, 'rgb(216,27,96)'); g.addColorStop(1, 'rgb(255,145,0)');
    ctx.fillStyle = g; ctx.fillRect(0, 0, W, H);
    const landscape = W > H, u = Math.min(W, H) / 100;
    const colX = landscape ? W * 0.67 : W / 2;
    const bw = landscape ? W * 0.52 : W * 0.84;
    const bh = landscape ? H * 0.12 : Math.min(H * 0.075, W * 0.16);
    if (landscape) {
      drawShieldTitle(W * 0.18, H * 0.27, H * 0.17, t);
      const k = (H * 0.5) / SIMON_REF, gy = H * 0.97;
      drawSprite('w_stand1', W * 0.1, gy, k);
      drawSprite('s_walk1', W * 0.25, gy + Math.sin(t * 3) * u * 0.5, k);
    } else {
      drawShieldTitle(W / 2, H * 0.13, W * 0.2, t);
      const k = (H * 0.22) / SIMON_REF, gy = H * 0.47;
      drawSprite('w_stand1', W * 0.36, gy, k);
      drawSprite('s_walk1', W * 0.62, gy + Math.sin(t * 3) * u * 0.5, k);
    }
    let y = landscape ? H * 0.18 : H * 0.55;
    const gap = landscape ? bh * 1.28 : bh * 1.35;
    this.rects.play = cartoonButton('Gioca!', colX, y, bw, bh * 1.15, 'rgb(255,193,7)', pressedBtn === 'play'); y += gap * 1.1;
    this.rects.music = cartoonButton('Musica: ' + (settings.music ? 'Si' : 'No'), colX, y, bw, bh, 'rgb(30,136,229)', pressedBtn === 'music'); y += gap;
    this.rects.voice = cartoonButton('Voce: ' + (settings.voice ? 'Si' : 'No'), colX, y, bw, bh, 'rgb(30,136,229)', pressedBtn === 'voice'); y += gap * 0.9;
    outlinedText('Record: ' + euro(store.get('record', 0)), colX, y, bh * 0.4, 'rgb(255,235,59)');
    if (!landscape) {
      outlinedText('Tocca lo schermo: Simon spara.', colX, y + bh * 0.55, bh * 0.25, 'white');
      outlinedText('Frecce: Simon va avanti e indietro.', colX, y + bh * 0.93, bh * 0.25, 'white');
    }
    const standalone = window.navigator.standalone || window.matchMedia('(display-mode: standalone)').matches || window.matchMedia('(display-mode: fullscreen)').matches;
    if (!Native && !standalone && /iPhone|iPad|iPod/.test(navigator.userAgent)) {
      outlinedText('Su iPhone: Condividi > "Aggiungi alla schermata Home"', colX, H - bh * 0.3, bh * 0.24, 'white');
    }
  },
  down(x, y) { pressedBtn = Object.keys(this.rects).find(k => hit(this.rects[k], x, y)) || null; },
  up(x, y) {
    const b = pressedBtn; pressedBtn = null;
    if (!b || !hit(this.rects[b], x, y)) return;
    if (b === 'play') goGame();
    if (b === 'music') { settings.music = !settings.music; store.set('music', settings.music); }
    if (b === 'voice') { settings.voice = !settings.voice; store.set('voice', settings.voice); if (settings.voice) Voice.say(ALT_SPOKEN); }
  }
};

function goMenu() { screen = 'menu'; screenT = 0; Snd.setMusic(false); }
function goGame() { screen = 'game'; screenT = 0; game.toReady(); }

// ======================================================================= gioco
const ALT_TEXT = 'Alt! G.S.O.! Fermi o sparo!', ALT_SPOKEN = 'Alt! G S O! Fermi o sparo!';
const EXIT_TIME = 0.45;
const BADGES = 3, WALK_SPEED = 85, WALK_ACCEL = 260, POSE_FADE = 0.12, FIRE_COOLDOWN = 0.28, BULLET_SPEED = 420;

const game = {
  phase: 'READY', phaseT: 0, time: 0, elapsed: 0,
  money: 0, badges: BADGES, caught: 0, escaped: 0, shots: 0, newRecord: false, level: 1,
  spawnT: 1.5, fireT: 0, scroll: 0, shake: 0, lastTick: -1,
  sx: 0, facing: 1, walkSpeed: 0, curSpeed: 0, stepDist: 0, lastStep: -1,
  pose: 'FRONT', prevPose: 'FRONT', poseBlend: 1, shootT: 99, celebrateT: 0,
  thieves: [], bullets: [], sacks: [], particles: [], pows: [], notes: [], buildings: [], nextBuildX: 0,
  bubble: null, bubbleT: 0, u: 10, outline: 3, groundY: 0, menuRect: null,

  car: null, introT: 0, introSx: 0, introWx: 0, siren2: false,
  // poliziotta: raccoglie i sacchi
  wx: 0, wState: 'IDLE', wT: 0, wFacing: 1, wTarget: null, wWalk: 0, wSpeed: 0, wStep: 0, wLastStep: -1, wCelebrate: 0,
  // comandi di Simon: tasti freccia e pulsanti sullo schermo
  keys: { L: false, R: false }, holds: {}, arrowL: null, arrowR: null, touchUi: false,
  get charH() { return this.u * 34; },
  get k() { return this.charH / SIMON_REF; },
  get homeX() { return W * 0.23; },
  get partnerX() { return W * 0.11; },
  get carL() { return this.charH * 2.4; },
  get minX() { return W * 0.05; },
  get maxX() { return W * 0.7; },
  get strideLen() { return this.charH * 0.34; },

  onResize() {
    this.u = H / 100;
    this.outline = Math.max(2, this.u * 0.5);
    this.groundY = H * 0.84;
    this.sx = clamp(this.sx || this.homeX, this.minX, this.maxX);
    if (this.wState === 'IDLE') this.wx = this.partnerX;
    this.buildings = []; this.nextBuildX = -W * 0.1;
    this.fillBuildings();
  },

  toReady() {
    this.phase = 'READY'; this.phaseT = 0;
    this.thieves = []; this.bullets = []; this.sacks = []; this.pows = []; this.notes = [];
    this.resetCop(); this.bubble = null;
    this.car = { x: this.parkX };
  },
  get parkX() { return W * 0.2; },
  /** Arrivo dell'auto G.S.O.: frena con la sirena, i due agenti scendono e vanno al loro posto. */
  startCountdown() {
    Object.assign(this, { phase: 'INTRO', phaseT: 0, lastTick: -1, money: 0, badges: BADGES, caught: 0, escaped: 0, shots: 0,
      newRecord: false, level: 1, elapsed: 0, spawnT: 1.2, thieves: [], bullets: [], sacks: [], pows: [], notes: [], bubble: null });
    this.resetCop();
    this.introSx = 0; this.introWx = 0; this.siren2 = false;
    this.car = { x: -this.carL * 0.6 };
    Snd.play('siren');
  },
  updateIntro() {
    const T = this.phaseT, c = this.car, L = this.carL, park = this.parkX;
    const ease = q => 1 - Math.pow(1 - clamp(q, 0, 1), 3);
    c.x = -L * 0.6 + (park + L * 0.6) * ease(T / 2.2);
    if (T > 1.4 && !this.siren2) { this.siren2 = true; Snd.play('siren', 0.6); }
    if (T >= 2.4) {
      const q = clamp((T - 2.4) / 1.2, 0, 1);
      const sx0 = c.x + L * 0.08, wx0 = c.x - L * 0.05;
      const nsx = sx0 + (this.homeX - sx0) * q;
      this.stepDist += Math.abs(nsx - (this.introSx || sx0));
      this.introSx = nsx;
      this.introWx = wx0 + (this.partnerX - wx0) * q;
    }
    if (T >= 3.8) { this.siren2 = false; this.introSx = 0; this.startPlaying(); }
  },
  resetCop() {
    Object.assign(this, { sx: this.homeX, facing: 1, walkSpeed: 0, curSpeed: 0,
      pose: 'FRONT', prevPose: 'FRONT', poseBlend: 1, shootT: 99, celebrateT: 0,
      wx: this.partnerX, wState: 'IDLE', wT: 0, wFacing: 1, wTarget: null, wWalk: 0, wSpeed: 0, wCelebrate: 0 });
  },
  startPlaying() {
    this.phase = 'PLAYING'; this.phaseT = 0;
    this.pows.push(this.pow(W / 2, H * 0.4, 'VIA!', 'rgb(255,235,59)', true));
    this.say(ALT_TEXT, ALT_SPOKEN);
  },
  endGame() {
    this.phase = 'OVER'; this.phaseT = 0;
    if (this.money > store.get('record', 0)) { store.set('record', this.money); this.newRecord = true; Snd.play('record'); }
    else Snd.play('end');
  },
  say(text, spoken) { this.bubble = text; this.bubbleT = 2.2; if (spoken) Voice.say(spoken, 1.25); },
  pow(x, y, text, color, big) { return { x, y, text, color, big, t: 0 }; },

  // ------------------------------------------------------------ citta' che scorre
  fillBuildings() {
    const u = this.u;
    while (this.nextBuildX < W * 1.6) {
      const bw = u * (28 + rnd() * 24);
      this.buildings.push({ x: this.nextBuildX, w: bw, h: H * (0.38 + rnd() * 0.32),
        color: ['rgb(239,154,154)', 'rgb(255,204,128)', 'rgb(206,147,216)', 'rgb(144,202,249)', 'rgb(165,214,167)', 'rgb(255,224,130)'][Math.floor(rnd() * 6)],
        bank: rnd() < 0.22, door: 0.25 + rnd() * 0.5, sign: ['BAR', 'PANE', 'GELATI', 'FIORI', 'PIZZA', 'GIOIELLI'][Math.floor(rnd() * 6)], lamp: rnd() < 0.6 });
      this.nextBuildX += bw + u * (2 + rnd() * 6);
    }
  },
  doorX(b) { return b.x + b.w * b.door; },

  // ------------------------------------------------------------ ciclo
  update(dt) {
    const u = this.u;
    this.time += dt; this.phaseT += dt;
    this.shake = Math.max(0, this.shake - dt * 3);
    this.shootT += dt;
    if (this.celebrateT > 0) this.celebrateT -= dt;
    if (this.bubbleT > 0) { this.bubbleT -= dt; if (this.bubbleT <= 0) this.bubble = null; }
    Snd.setMusic(settings.music && (this.phase === 'READY' || this.phase === 'INTRO' || this.phase === 'PLAYING'));

    // la citta' scorre (pattuglia)
    const scroll = (this.phase === 'PLAYING' ? u * (14 + this.level * 1.5) : u * 6) * dt;
    this.scroll += scroll;
    for (const b of this.buildings) b.x -= scroll;
    this.nextBuildX -= scroll;
    this.buildings = this.buildings.filter(b => b.x + b.w > -W * 0.2);
    this.fillBuildings();
    for (const s of this.sacks) s.x -= scroll;
    if (this.car && this.phase === 'PLAYING') { this.car.x -= scroll; if (this.car.x < -this.carL) this.car = null; }
    if (this.wCelebrate > 0) this.wCelebrate -= dt;
    for (const b of this.buildings) if (b.openT > 0) b.openT -= dt;
    for (const t of this.thieves) if (t.state === 'down') t.x -= scroll; else if (t.state === 'exit') t.x = this.doorX(t.b);

    if (this.phase === 'INTRO') this.updateIntro();
    else if (this.phase === 'PLAYING') {
      this.elapsed += dt;
      this.level = 1 + Math.floor(this.elapsed / 25);
      this.spawnT -= dt;
      if (this.spawnT <= 0) this.spawnT = this.spawnThief() ? Math.max(0.85, 2.4 - this.level * 0.22) * (0.7 + rnd() * 0.6) : 0.25;
      this.updatePartner(dt);
      this.updateCop(dt);
    }
    this.updateThieves(dt);
    this.updateBullets(dt);
    this.updateSacks(dt);
    this.updatePose(dt);
    this.updateEffects(dt);
  },

  /** Il ladro esce dalla porta di un palazzo visibile (preferibilmente una banca). Restituisce false se non c'e' una porta libera. */
  spawnThief() {
    const u = this.u;
    const doors = this.buildings.filter(b => this.doorX(b) > W * 0.42 && this.doorX(b) < W * 0.92 && !(b.openT > 0));
    if (!doors.length) return false;
    const b = doors.find(d => d.bank && rnd() < 0.6) || doors[Math.floor(rnd() * doors.length)];
    const x = this.doorX(b), gold = rnd() < 0.15;
    b.openT = 1.1;                                                     // la porta si apre
    this.thieves.push({ x, y: this.groundY, vy: 0, h: this.charH * 0.78, speed: u * (28 + this.level * 5 + rnd() * 14),
      state: 'exit', exitT: 0, b, phase: rnd() * 6, downT: 0, hasSack: true, gold, value: gold ? 2500 : 500 + Math.floor(rnd() * 4) * 250,
      jumpT: 0.6 + rnd() * 2, air: false, hp: gold ? 2 : 1 });
    this.pows.push(this.pow(x, this.groundY - this.charH * 1.05, 'LADRO!', 'rgb(255,82,82)', false));
    return true;
  },

  updateThieves(dt) {
    const u = this.u, g = u * 260;
    for (const t of this.thieves) {
      if (t.state === 'exit') {
        t.exitT += dt;
        if (t.exitT >= EXIT_TIME) { t.state = 'run'; t.b = null; }
      } else if (t.state === 'run') {
        t.x += t.speed * dt;
        t.phase += dt * t.speed / (u * 3.2);
        // salti per schivare (dal livello 2)
        t.jumpT -= dt;
        if (t.jumpT <= 0) {
          if (!t.air && this.level >= 2 && rnd() < 0.5) { t.vy = -u * (75 + rnd() * 25); t.air = true; }
          t.jumpT = 1.2 + rnd() * 2.2;
        }
        if (t.air) { t.vy += g * dt; t.y += t.vy * dt; if (t.y >= this.groundY) { t.y = this.groundY; t.vy = 0; t.air = false; } }
        if (t.x > W + t.h * 0.5) {
          t.state = 'gone';
          if (this.phase === 'PLAYING') {
            this.badges--; this.escaped++;
            Snd.play('escape'); this.shake = 0.5;
            this.pows.push(this.pow(W - u * 18, this.groundY - this.charH * 0.9, 'SCAPPATO!', 'rgb(255,82,82)', false));
            if (this.badges <= 0) this.endGame();
          }
        }
      } else if (t.state === 'down') {
        t.downT += dt;
        if (t.y < this.groundY) { t.vy += g * dt; t.y = Math.min(this.groundY, t.y + t.vy * dt); }
        if (t.downT > 1.5) {
          t.state = 'gone';
          for (let i = 0; i < 8; i++) {
            const a = rnd() * 6.283;
            this.particles.push({ x: t.x, y: this.groundY - t.h * 0.2, vx: Math.cos(a) * u * 14, vy: Math.sin(a) * u * 8 - u * 6,
              life: 0.6, max: 0.6, size: u * (2 + rnd() * 2), color: [235, 235, 235], kind: 3 });
          }
        }
      }
    }
    this.thieves = this.thieves.filter(t => t.state !== 'gone');
  },

  /** Colpo dalla pistola verso il punto (tx, ty); si spara solo in avanti. */
  fire(fromX, fromY, tx, ty) {
    let dx = tx - fromX;
    const dy = ty - fromY;
    if (dx < this.u * 5) dx = this.u * 5;
    const d = Math.hypot(dx, dy), sp = this.u * BULLET_SPEED;
    this.bullets.push({ x: fromX, y: fromY, vx: dx / d * sp, vy: dy / d * sp, life: 1.2 });
    Snd.play('shot');
  },

  /** Bocca della pistola nella posa di sparo. */
  muzzle() { return muzzleOf('s_shoot', this.sx, this.groundY, this.k); },

  /** La poliziotta non spara: corre a raccogliere i sacchi dei ladri K.O. e torna al suo posto. */
  updatePartner(dt) {
    const u = this.u;
    this.wT += dt;
    const reach = this.charH * 0.14;
    switch (this.wState) {
      case 'IDLE': { const s = this.nextSack(); if (s) { this.wTarget = s; this.wState = 'WALK'; this.wT = 0; } break; }
      case 'WALK': {
        const s = this.wTarget;
        if (!s || !this.sacks.includes(s)) { this.wState = 'HOME'; break; }
        const dir = s.x >= this.wx ? 1 : -1;
        if (this.partnerMove(clamp(s.x - dir * reach, u * 4, W - u * 4), dt)) { this.wFacing = dir; this.wState = 'PICK'; this.wT = 0; }
        break;
      }
      case 'PICK':
        if (this.wT >= 0.2 && this.wTarget) { this.collect(this.wTarget); this.wTarget = null; }
        if (this.wT >= 0.6) {
          const n = this.nextSack();
          if (n) { this.wTarget = n; this.wState = 'WALK'; } else this.wState = 'HOME';
          this.wT = 0;
        }
        break;
      case 'HOME': {
        const n = this.nextSack();
        if (n) { this.wTarget = n; this.wState = 'WALK'; break; }
        if (this.partnerMove(this.partnerX, dt)) { this.wState = 'IDLE'; this.wFacing = 1; this.wCelebrate = 0.6; }
        break;
      }
    }
  },
  partnerMove(x, dt) {
    const u = this.u, d = x - this.wx;
    if (Math.abs(d) < u * 0.8) { this.wx = x; this.wWalk = 0; this.wSpeed = 0; return true; }
    this.wFacing = d > 0 ? 1 : -1;
    this.wWalk = Math.min(WALK_SPEED * u, this.wWalk + WALK_ACCEL * u * dt);
    const v = Math.min(this.wWalk, Math.abs(d) * 6);
    this.wSpeed = v; this.wx += this.wFacing * v * dt;
    this.wStep += v * dt;
    const step = Math.floor(this.wStep / this.strideLen);
    if (step !== this.wLastStep) { this.wLastStep = step; if (step % 2 === 0) this.footstep(this.wx, this.wFacing, 0.5); }
    return false;
  },

  updateBullets(dt) {
    for (const b of this.bullets) {
      b.life -= dt; b.x += b.vx * dt; b.y += b.vy * dt;
      for (const t of this.thieves) {
        if (t.state !== 'run') continue;
        const bodyY = t.y - t.h * 0.5, headY = t.y - t.h * 0.85;
        if (Math.hypot(b.x - t.x, b.y - bodyY) < t.h * 0.28 || Math.hypot(b.x - t.x, b.y - headY) < t.h * 0.14) {
          b.life = 0;
          t.hp--;
          if (t.hp > 0) { this.pows.push(this.pow(t.x, t.y - t.h * 1.1, 'OUCH!', 'white', false)); Snd.play('hit', 0.6); }
          else this.knockOut(t);
          break;
        }
      }
    }
    this.bullets = this.bullets.filter(b => b.life > 0 && b.x < W + 50 && b.y > -50 && b.y < H + 50);
  },

  knockOut(t) {
    const u = this.u;
    t.state = 'down'; t.downT = 0; t.vy = 0;
    this.celebrateT = 0.6;
    this.caught++;
    Snd.play('hit'); vibrate(30);
    this.pows.push(this.pow(t.x, t.y - t.h * 1.05, ['PRESO!', 'K.O.!', 'ARRESTATO!'][Math.floor(rnd() * 3)], 'rgb(255,235,59)', false));
    for (let i = 0; i < 6; i++) {
      const a = rnd() * 6.283;
      this.particles.push({ x: t.x, y: t.y - t.h * 0.6, vx: Math.cos(a) * u * 40, vy: Math.sin(a) * u * 40 - u * 30, life: 0.7, max: 0.7, size: u * 1.6, color: [255, 235, 59], kind: 2 });
    }
    // il sacco cade a terra
    t.hasSack = false;
    this.sacks.push({ x: t.x - t.h * 0.2, y: t.y - t.h * 0.7, vy: -u * 30, vx: -u * 10, value: t.value, gold: t.gold, onGround: false, r: t.h * 0.2 });
  },

  updateSacks(dt) {
    const g = this.u * 260;
    for (const s of this.sacks) {
      if (!s.onGround) {
        s.vy += g * dt; s.y += s.vy * dt; s.x += s.vx * dt;
        if (s.y >= this.groundY - s.r * 0.9) { s.y = this.groundY - s.r * 0.9; s.onGround = true; }
      }
    }
    this.sacks = this.sacks.filter(s => s.x > -s.r * 3);          // sacchi persi a sinistra
  },

  // ------------------------------------------------------------ Simon
  nextSack() {
    let best = null, d = Infinity;
    for (const s of this.sacks) if (s.onGround && s.x > 0 && Math.abs(s.x - this.wx) < d) { d = Math.abs(s.x - this.wx); best = s; }
    return best;
  },
  footstep(x, facing, vol = 1) {
    Snd.play('step', vol);
    const fx = x - facing * this.charH * 0.2;
    for (let i = 0; i < 3; i++) this.particles.push({ x: fx, y: this.groundY - this.u * 0.5, vx: -facing * this.u * (6 + rnd() * 8),
      vy: -this.u * (3 + rnd() * 5), life: 0.45, max: 0.45, size: this.u * (0.9 + rnd() * 0.8), color: [200, 200, 200], kind: 3 });
  },
  /** Direzione scelta dal giocatore: -1 indietro, 0 fermo, 1 avanti. */
  moveDir() {
    let l = this.keys.L, r = this.keys.R;
    for (const id in this.holds) { if (this.holds[id] === 'L') l = true; else r = true; }
    return (r ? 1 : 0) - (l ? 1 : 0);
  },
  /** Simon va avanti e indietro con i tasti freccia (o i pulsanti sullo schermo). */
  updateCop(dt) {
    const u = this.u, dir = this.moveDir();
    if (dir) {
      this.facing = dir;
      this.walkSpeed = Math.min(WALK_SPEED * u, this.walkSpeed + WALK_ACCEL * u * dt);
      const nx = clamp(this.sx + dir * this.walkSpeed * dt, this.minX, this.maxX);
      const v = Math.abs(nx - this.sx) / dt;
      this.sx = nx; this.curSpeed = v;
      this.stepDist += v * dt;
      const step = Math.floor(this.stepDist / this.strideLen);
      if (v > 0 && step !== this.lastStep) { this.lastStep = step; if (step % 2 === 0) this.footstep(this.sx, dir); }
    } else { this.walkSpeed = 0; this.curSpeed = 0; this.facing = 1; }
  },
  collect(s) {
    const u = this.u;
    this.sacks = this.sacks.filter(x => x !== s);
    this.money += s.value;
    Snd.play('cash'); vibrate(20);
    this.pows.push(this.pow(s.x, s.y - u * 10, '+' + euro(s.value), 'rgb(118,255,3)', false));
    for (let i = 0; i < 6; i++) this.notes.push({ x0: s.x + (rnd() - 0.5) * u * 6, y0: s.y - u * 4, t: -i * 0.06, rot: rnd() * 360 });
  },
  targetPose() {
    if (this.shootT < 0.3) return 'SHOOT';
    if (this.curSpeed > 1) return 'RUN';
    if (this.celebrateT > 0) return 'VICTORY';
    return 'FRONT';
  },
  updatePose(dt) {
    const tp = this.targetPose();
    if (tp !== this.pose) { this.prevPose = this.pose; this.pose = tp; this.poseBlend = 0; }
    this.poseBlend = Math.min(1, this.poseBlend + dt / POSE_FADE);
  },

  updateEffects(dt) {
    const u = this.u;
    this.particles = this.particles.filter(p => {
      p.life -= dt;
      if (p.life <= 0) return false;
      if (p.kind === 3) { p.vx *= 1 - 1.5 * dt; p.vy *= 1 - 1.5 * dt; p.vy -= u * 3 * dt; } else p.vy += u * 160 * dt;
      p.x += p.vx * dt; p.y += p.vy * dt;
      return true;
    });
    for (const p of this.pows) p.t += dt;
    this.pows = this.pows.filter(p => p.t <= (p.big ? 1.4 : 0.9));
    for (const n of this.notes) n.t += dt;
    this.notes = this.notes.filter(n => n.t < 0.7);
  },

  // ------------------------------------------------------------ input
  arrowAt(x, y) {
    if (!this.touchUi || this.phase !== 'PLAYING') return null;
    for (const [k, r] of [['L', this.arrowL], ['R', this.arrowR]]) if (r && Math.hypot(x - r.x, y - r.y) < r.r * 1.25) return k;
    return null;
  },
  down(x, y, id = 0) {
    if (hit(this.menuRect, x, y)) { pressedBtn = 'gmenu'; return; }
    if (this.phase === 'READY') { if (this.phaseT > 0.4) this.startCountdown(); return; }
    if (this.phase === 'OVER') { if (this.phaseT > 1.5) this.toReady(); return; }
    if (this.phase !== 'PLAYING') return;
    const a = this.arrowAt(x, y);
    if (a) { this.holds[id] = a; return; }
    this.shoot(x, y);
  },
  /** Solo Simon spara (sempre in avanti, con una breve pausa tra due colpi). */
  shoot(x, y) {
    if (this.fireT > this.time) return;
    this.fireT = this.time + FIRE_COOLDOWN;
    this.shootT = 0;
    this.shots++;
    const [mx, my] = this.muzzle();
    this.fire(mx, my, x, y);
    this.particles.push({ x: mx + this.u * 2, y: my, vx: 0, vy: 0, life: 0.12, max: 0.12, size: this.u * 3, color: [255, 235, 59], kind: 2 });
  },
  release(id) { delete this.holds[id]; },
  key(code, isDown) {
    if (code === 'ArrowLeft' || code === 'KeyA') this.keys.L = isDown;
    else if (code === 'ArrowRight' || code === 'KeyD') this.keys.R = isDown;
    else if (isDown && (code === 'Space' || code === 'ArrowUp' || code === 'KeyW' || code === 'Enter')) {
      if (this.phase === 'PLAYING') { const [mx, my] = this.muzzle(); this.shoot(W, my); }
      else this.down(-1, -1);
    } else return false;
    return true;
  },
  up(x, y) {
    if (pressedBtn === 'gmenu') { pressedBtn = null; if (hit(this.menuRect, x, y)) { Snd.setMusic(false); goMenu(); } }
  },

  // ------------------------------------------------------------ disegno
  draw() {
    const u = this.u;
    ctx.save();
    if (this.shake > 0) ctx.translate((rnd() - 0.5) * this.shake * u * 2, (rnd() - 0.5) * this.shake * u * 2);
    this.drawCity();
    for (const s of this.sacks) drawSack(s.x, s.y, s.r, this.outline, s.gold);
    const behind = this.phase === 'INTRO' && this.phaseT < 3.0;      // gli agenti scendono da dietro l'auto
    if (behind) { this.drawPartner(); this.drawCop(); }
    if (this.car) drawGsoCar({ x: this.car.x, gy: this.groundY, L: this.carL, t: this.time, lights: true });
    for (const t of this.thieves) this.drawThief(t);
    if (!behind) { this.drawPartner(); this.drawCop(); }
    for (const b of this.bullets) {
      ctx.save(); ctx.translate(b.x, b.y); ctx.rotate(Math.atan2(b.vy, b.vx));
      ctx.fillStyle = 'rgb(255,235,59)';
      roundRect(-u * 2.2, -u * 0.5, u * 2.8, u * 1, u * 0.5); ctx.fill();
      ctx.lineWidth = this.outline * 0.6; ctx.strokeStyle = INK; ctx.stroke();
      ctx.restore();
    }
    this.drawParticles();
    this.drawPows();
    for (const n of this.notes) {
      if (n.t < 0) continue;
      const k = clamp(n.t / 0.7, 0, 1), e = k * k;
      const x = n.x0 + (u * 14 - n.x0) * e, y = n.y0 + (u * 7 - n.y0) * e - Math.sin(k * Math.PI) * u * 15;
      ctx.save(); ctx.translate(x, y); ctx.rotate((n.rot + k * 360) * Math.PI / 180);
      ctx.fillStyle = 'rgb(129,199,132)'; ctx.fillRect(-u * 2, -u * 1.1, u * 4, u * 2.2);
      ctx.lineWidth = this.outline * 0.5; ctx.strokeStyle = INK; ctx.strokeRect(-u * 2, -u * 1.1, u * 4, u * 2.2);
      ctx.restore();
    }
    if (this.bubble) this.drawBubble(this.bubble);
    ctx.restore();
    if (this.phase === 'READY') this.drawReady();
    else if (this.phase === 'INTRO') this.drawHud();
    else if (this.phase === 'PLAYING') this.drawHud();
    else this.drawOver();
    this.menuRect = { x: u * 2, y: H - u * 11, w: u * 16, h: u * 8 };
    ctx.save(); ctx.globalAlpha = 0.85;
    ctx.fillStyle = pressedBtn === 'gmenu' ? 'rgb(66,66,66)' : 'rgb(33,33,33)';
    roundRect(this.menuRect.x, this.menuRect.y, this.menuRect.w, this.menuRect.h, u * 3); ctx.fill();
    ctx.lineWidth = this.outline; ctx.strokeStyle = INK; ctx.stroke(); ctx.restore();
    outlinedText('Menu', this.menuRect.x + this.menuRect.w / 2, this.menuRect.y + this.menuRect.h * 0.68, u * 4, 'white');
    this.drawArrows();
  },
  /** Pulsanti freccia sullo schermo (solo con lo schermo touch). */
  drawArrows() {
    const u = this.u;
    this.arrowL = { x: u * 30, y: H - u * 8.5, r: u * 6.5 };
    this.arrowR = { x: u * 46, y: H - u * 8.5, r: u * 6.5 };
    if (!this.touchUi || this.phase !== 'PLAYING') return;
    for (const [k, r] of [['L', this.arrowL], ['R', this.arrowR]]) {
      const held = Object.values(this.holds).includes(k);
      ctx.save(); ctx.globalAlpha = held ? 0.95 : 0.7;
      circle(r.x, r.y, r.r, held ? 'rgb(255,193,7)' : 'rgb(30,136,229)', INK, this.outline);
      const s = k === 'L' ? -1 : 1;
      ctx.beginPath(); ctx.moveTo(r.x + s * r.r * 0.5, r.y); ctx.lineTo(r.x - s * r.r * 0.3, r.y - r.r * 0.45); ctx.lineTo(r.x - s * r.r * 0.3, r.y + r.r * 0.45); ctx.closePath();
      ctx.fillStyle = 'white'; ctx.fill(); ctx.lineWidth = this.outline * 0.7; ctx.strokeStyle = INK; ctx.stroke();
      ctx.restore();
    }
  },

  drawCity() {
    const u = this.u, gy = this.groundY, lw = this.outline;
    const sky = ctx.createLinearGradient(0, 0, 0, gy);                  // tramonto
    sky.addColorStop(0, 'rgb(92,107,192)'); sky.addColorStop(0.6, 'rgb(240,98,146)'); sky.addColorStop(1, 'rgb(255,183,77)');
    ctx.fillStyle = sky; ctx.fillRect(0, 0, W, gy);
    circle(W * 0.75, H * 0.3, u * 10, 'rgb(255,236,179)');
    // skyline lontano (parallasse)
    ctx.fillStyle = 'rgba(74,20,140,0.45)';
    const seg = u * 20, far = this.scroll * 0.3, first = Math.floor(far / seg);
    for (let i = first - 1; i < first + W / seg + 2; i++) {
      const bx = i * seg - far, bh = H * (0.28 + 0.12 * Math.abs(Math.sin(i * 1.7)));
      ctx.fillRect(bx, gy - bh, u * 17, bh);
    }
    // edifici in primo piano
    for (const b of this.buildings) {
      if (b.x > W || b.x + b.w < 0) continue;
      const top = gy - b.h;
      ctx.fillStyle = b.bank ? 'rgb(236,239,241)' : b.color;
      ctx.fillRect(b.x, top, b.w, b.h);
      ctx.lineWidth = lw; ctx.strokeStyle = INK; ctx.strokeRect(b.x, top, b.w, b.h);
      ctx.fillStyle = 'rgb(255,241,118)';
      for (let wy = top + u * 4; wy < gy - u * 22; wy += u * 9) {
        for (let wx = b.x + u * 3; wx < b.x + b.w - u * 6; wx += u * 8) {
          ctx.fillRect(wx, wy, u * 4, u * 5); ctx.lineWidth = lw * 0.6; ctx.strokeRect(wx, wy, u * 4, u * 5);
        }
      }
      const dx = this.doorX(b);
      const open = b.openT > 0 ? Math.min(1, Math.min(1.1 - b.openT, b.openT) / 0.15) : 0;   // la porta si apre e si richiude
      ctx.fillStyle = 'rgb(30,20,20)';
      ctx.fillRect(dx - u * 4, gy - u * 15, u * 8, u * 15);
      ctx.fillStyle = 'rgb(93,64,55)';
      const dw = u * 8 * (1 - open * 0.8);                              // anta vista di scorcio
      ctx.fillRect(dx - u * 4, gy - u * 15, dw, u * 15);
      ctx.lineWidth = lw; ctx.strokeRect(dx - u * 4, gy - u * 15, dw, u * 15); ctx.strokeRect(dx - u * 4, gy - u * 15, u * 8, u * 15);
      if (open < 0.5) circle(dx - u * 4 + dw * 0.8, gy - u * 7, u * 0.6, 'rgb(255,202,40)');
      if (b.bank) {
        ctx.fillStyle = 'rgb(207,216,220)';
        for (const cx of [b.x + u * 2, b.x + b.w - u * 5]) { ctx.fillRect(cx, top + u * 6, u * 3, b.h - u * 6); ctx.strokeRect(cx, top + u * 6, u * 3, b.h - u * 6); }
        ctx.beginPath(); ctx.moveTo(b.x - u, top + u * 6); ctx.lineTo(b.x + b.w / 2, top - u * 3); ctx.lineTo(b.x + b.w + u, top + u * 6); ctx.closePath();
        ctx.fillStyle = 'rgb(236,239,241)'; ctx.fill(); ctx.stroke();
        outlinedText('BANCA', b.x + b.w / 2, top + u * 4.5, u * 4.2, 'rgb(255,202,40)');
      } else {
        roundRect(dx - u * 9, gy - u * 22, u * 18, u * 5, u);
        ctx.fillStyle = 'rgb(33,33,33)'; ctx.fill(); ctx.stroke();
        outlinedText(b.sign, dx, gy - u * 18.3, u * 3.2, 'rgb(255,235,59)');
      }
      if (b.lamp) {
        const lx = b.x + b.w + u * 1.5;
        ctx.fillStyle = 'rgb(55,71,79)'; ctx.fillRect(lx - u * 0.6, gy - u * 30, u * 1.2, u * 30);
        circle(lx, gy - u * 31, u * 2.2, 'rgb(255,241,118)', INK, lw * 0.7);
      }
    }
    // marciapiede e strada
    ctx.fillStyle = 'rgb(176,190,197)'; ctx.fillRect(0, gy, W, u * 5);
    ctx.fillStyle = 'rgb(84,110,122)'; ctx.fillRect(0, gy + u * 5, W, H - gy - u * 5);
    ctx.beginPath(); ctx.moveTo(0, gy); ctx.lineTo(W, gy); ctx.moveTo(0, gy + u * 5); ctx.lineTo(W, gy + u * 5);
    ctx.lineWidth = lw; ctx.strokeStyle = INK; ctx.stroke();
    ctx.fillStyle = 'white';
    const off = this.scroll % (u * 20);
    for (let x = -off; x < W; x += u * 20) ctx.fillRect(x, gy + u * 10, u * 10, u * 1.4);
  },

  /** Ladro: corsa a fotogrammi con il sacco; K.O. con la posa "sorpreso" che cade all'indietro. */
  drawThief(t) {
    const k = this.k * 1.1, u = this.u;
    if (t.state === 'down') {
      const q = clamp(t.downT / 0.35, 0, 1);
      drawSprite('t_surprised', t.x, t.y, k, 1, t.downT > 1.2 ? Math.max(0, 1 - (t.downT - 1.2) / 0.3) : 1, -q * Math.PI / 2 * 0.9);
      for (let i = 0; i < 3; i++) {
        const a = this.time * 6 + i * 2.1;
        star(t.x - t.h * 0.75 + Math.cos(a) * t.h * 0.12, t.y - t.h * 0.2 + Math.sin(a) * t.h * 0.05, u * 1.3, 'rgb(255,235,59)', this.outline * 0.5);
      }
      return;
    }
    if (t.state === 'exit') {                                         // esce dalla porta: compare dal buio e si ingrandisce
      const q = clamp(t.exitT / EXIT_TIME, 0, 1);
      drawSprite('t_sneak1', t.x, t.y, k * (0.8 + 0.2 * q), 1, 0.25 + 0.75 * q);
      return;
    }
    const name = t.air ? 't_run1' : 't_sneak' + (1 + Math.floor(t.phase / 1.25) % 5);
    drawSprite(name, t.x, t.y, k);
    if (t.gold) star(t.x - t.h * 0.3, t.y - t.h * 0.95 + Math.sin(this.time * 8) * u, u * 1.8, 'rgb(255,213,79)', this.outline * 0.5);
  },
  /** Poliziotta: scende dall'auto, poi corre a raccogliere i sacchi (cammina, corre, raccoglie, esulta). */
  drawPartner() {
    const k = this.k, u = this.u, gy = this.groundY;
    if (this.phase === 'INTRO') {
      if (this.phaseT < 2.4) return;                                 // e' ancora in auto
      const walking = this.phaseT < 3.6;
      drawSprite(walking ? 'w_walk' + (1 + Math.floor(this.phaseT * 8) % 4) : 'w_stand1', this.introWx, gy, k, 1, clamp((this.phaseT - 2.4) / 0.3, 0, 1));
      return;
    }
    if (this.wState === 'PICK') { drawSprite('w_pickup', this.wx, gy, k, this.wFacing); return; }
    if (this.wSpeed > 1) {
      const fast = this.wSpeed / (WALK_SPEED * u) > 0.35, step = Math.floor(this.wStep / (this.strideLen * 0.5));
      drawSprite(fast ? 'w_run' + (1 + step % 6) : 'w_walk' + (1 + step % 4), this.wx, gy, k, this.wFacing);
      return;
    }
    if (this.wCelebrate > 0) {
      const q = clamp((0.6 - this.wCelebrate) / 0.6, 0, 1);
      drawSprite('w_victory', this.wx, gy - Math.sin(q * Math.PI) * u * 3, k);
      return;
    }
    drawSprite('w_stand1', this.wx, gy, k);
  },
  drawCop() {
    if (this.phase === 'INTRO') {
      if (this.phaseT < 2.4) return;
      const walking = this.phaseT < 3.6;
      drawSprite(walking ? 's_walk' + (1 + Math.floor(this.stepDist / (this.strideLen * 0.5)) % 6) : 's_walk1', this.introSx, this.groundY, this.k, 1, clamp((this.phaseT - 2.4) / 0.3, 0, 1));
      return;
    }
    if (this.poseBlend < 1) {
      ctx.save(); ctx.globalAlpha = 1 - this.poseBlend; this.drawPose(this.prevPose); ctx.restore();
      ctx.save(); ctx.globalAlpha = this.poseBlend; this.drawPose(this.pose); ctx.restore();
    } else this.drawPose(this.pose);
  },
  drawPose(p) {
    const u = this.u, sx = this.sx, gy = this.groundY, k = this.k;
    if (p === 'FRONT') drawSprite('s_walk1', sx, gy, k);
    else if (p === 'SHOOT') drawSprite('s_shoot', sx - (this.shootT < 0.08 ? (1 - this.shootT / 0.08) * u * 1.2 : 0), gy, k);
    else if (p === 'VICTORY') {
      const k0 = clamp((0.6 - this.celebrateT) / 0.6, 0, 1);
      drawSprite('s_victory', sx, gy - Math.sin(k0 * Math.PI) * u * 3, k);
    } else if (p === 'RUN') {
      const speed = this.curSpeed / (WALK_SPEED * u);
      const step = Math.floor(this.stepDist / (this.strideLen * 0.5));
      drawSprite(speed < 0.35 ? 's_walk' + (1 + step % 6) : 's_run' + (1 + step % 9), sx, gy, k, this.facing);
    }
  },

  drawParticles() {
    for (const p of this.particles) {
      const a = clamp(p.life / p.max, 0, 1);
      if (p.kind === 2) { ctx.save(); ctx.globalAlpha = a; star(p.x, p.y, p.size * (1.6 - a) * 1.5, rgb(p.color[0], p.color[1], p.color[2]), this.outline * 0.5); ctx.restore(); }
      else { ctx.fillStyle = rgb(p.color[0], p.color[1], p.color[2], a * 0.7); ctx.beginPath(); ctx.arc(p.x, p.y, p.size * (1 + (1 - a) * 1.8), 0, Math.PI * 2); ctx.fill(); }
    }
  },
  drawPows() {
    const u = this.u;
    for (const p of this.pows) {
      const life = p.big ? 1.4 : 0.9, scale = easeOutBack(Math.min(1, p.t / 0.12));
      const alpha = p.t > life - 0.25 ? clamp((life - p.t) / 0.25, 0, 1) : 1;
      outlinedText(p.text, p.x, p.y - p.t * u * 6, u * (p.big ? 12 : p.text.startsWith('+') ? 4.5 : 5.5) * scale, p.color, alpha);
    }
  },
  drawBubble(text) {
    const u = this.u, size = u * 4;
    ctx.save();
    ctx.font = `bold ${size}px ${FONT}`;
    const bw = ctx.measureText(text).width + u * 5, bh = size * 1.2 + u * 3;
    const px = this.sx, py = this.groundY - this.charH * 1.05;
    const left = clamp(px - u * 2, u, W - bw - u), top = clamp(py - bh - u * 2, u * 14, H - bh - u);
    ctx.fillStyle = 'white'; ctx.strokeStyle = INK; ctx.lineWidth = this.outline;
    ctx.beginPath(); ctx.moveTo(left + u * 3, top + bh - this.outline); ctx.lineTo(px + u, py); ctx.lineTo(left + u * 8, top + bh - this.outline); ctx.closePath(); ctx.fill(); ctx.stroke();
    roundRect(left, top, bw, bh, u * 3); ctx.fill(); ctx.stroke();
    ctx.fillRect(left + u * 3.1, top + bh - this.outline * 2.2, u * 4.8, this.outline * 2);
    ctx.fillStyle = INK; ctx.textAlign = 'center'; ctx.fillText(text, left + bw / 2, top + u * 1.5 + size * 0.95);
    ctx.restore();
  },
  drawHud() {
    const u = this.u;
    drawSack(u * 6, u * 8, u * 3.6, this.outline * 0.8, false);
    outlinedText(euro(this.money), u * 12, u * 10.5, u * 6.5, 'rgb(118,255,3)', 1, 'left');
    outlinedText('Livello ' + this.level, W / 2, u * 8, u * 4.5, 'white');
    outlinedText('Distintivi', W - u * 3, u * 5.5, u * 3.4, 'white', 1, 'right');
    for (let i = 0; i < BADGES; i++) {
      ctx.save(); ctx.globalAlpha = i < this.badges ? 1 : 0.25;
      star(W - u * 6 - (BADGES - 1 - i) * u * 8, u * 11, u * 3.2, 'rgb(255,202,40)', this.outline * 0.8);
      ctx.restore();
    }
  },
  panel(x, y, w, h) {
    ctx.save(); ctx.fillStyle = 'rgba(26,35,126,0.9)'; roundRect(x, y, w, h, this.u * 5); ctx.fill();
    ctx.lineWidth = this.outline * 1.5; ctx.strokeStyle = INK; ctx.stroke(); ctx.restore();
  },
  drawReady() {
    const u = this.u, x = W * 0.3, y = H * 0.06, w = W * 0.67, h = H * 0.88, cx = x + w / 2;
    this.panel(x, y, w, h);
    drawShieldTitle(cx, y + u * 15, u * 11, this.time);
    ['I ladri in pigiama escono dai palazzi con i soldi.',
      'Tocca un punto dello schermo (o Spazio): Simon spara.',
      'Frecce sinistra e destra: Simon va indietro e avanti.',
      'Ladro K.O.? La collega raccoglie i soldi. Chi scappa costa un distintivo.'].forEach((l, i) => outlinedText(l, cx, y + u * (33 + i * 7), u * 3.6, 'white'));
    outlinedText('Record: ' + euro(store.get('record', 0)), cx, y + u * 65, u * 4.2, 'rgb(255,235,59)');
    if (this.phaseT > 0.4) outlinedText('Tocca per iniziare', cx, y + h - u * 6, u * 6 * (1 + 0.05 * Math.sin(this.time * 5)), 'white');
  },
  drawOver() {
    const u = this.u, x = W * 0.3, y = H * 0.1, w = W * 0.67, h = H * 0.8, cx = x + w / 2;
    this.panel(x, y, w, h);
    outlinedText('FINE DEL TURNO!', cx, y + u * 14, u * 8.5, 'rgb(255,82,82)');
    outlinedText(euro(this.money) + ' recuperati', cx, y + u * 30, u * 8, 'rgb(118,255,3)');
    const acc = this.shots > 0 ? Math.min(100, Math.floor(this.caught * 100 / this.shots)) : 0;
    outlinedText(`Ladri presi: ${this.caught}   Scappati: ${this.escaped}   Precisione: ${acc}%`, cx, y + u * 42, u * 4, 'white');
    outlinedText('Livello raggiunto: ' + this.level, cx, y + u * 49, u * 4, 'white');
    if (this.newRecord) outlinedText('NUOVO RECORD!', cx, y + u * 61, u * 7, 'rgb(255,235,59)');
    else outlinedText('Record: ' + euro(store.get('record', 0)), cx, y + u * 61, u * 4.5, 'rgb(255,235,59)');
    if (this.phaseT > 1.5) outlinedText('Tocca per continuare', cx, y + h - u * 5, u * 5.5, 'white');
  }
};

/** In verticale il gioco chiede di ruotare il telefono. */
function drawRotateHint(t) {
  ctx.fillStyle = 'rgb(26,35,126)'; ctx.fillRect(0, 0, W, H);
  const u = Math.min(W, H) / 100, cx = W / 2, cy = H * 0.42;
  ctx.save(); ctx.translate(cx, cy); ctx.rotate(-Math.PI / 2 * clamp((Math.sin(t * 2) + 1) / 2 * 1.3, 0, 1));
  ctx.fillStyle = 'rgb(144,202,249)'; ctx.strokeStyle = INK; ctx.lineWidth = u * 1.2;
  roundRect(-u * 14, -u * 24, u * 28, u * 48, u * 4); ctx.fill(); ctx.stroke(); ctx.restore();
  outlinedText('Ruota il telefono', cx, H * 0.72, u * 8, 'white');
  outlinedText('in orizzontale per giocare', cx, H * 0.72 + u * 10, u * 6, 'white');
  game.menuRect = { x: W / 2 - u * 20, y: H * 0.85, w: u * 40, h: u * 12 };
  cartoonButton('Menu', W / 2, H * 0.85 + u * 6, u * 40, u * 12, 'rgb(66,66,66)', pressedBtn === 'gmenu');
}

// ======================================================================= ciclo principale
let lastT = 0;
function frame(now) {
  const dt = lastT ? clamp((now - lastT) / 1000, 0, 1 / 20) : 1 / 60;
  lastT = now;
  screenT += dt;
  ctx.setTransform(DPR, 0, 0, DPR, 0, 0);
  if (screen === 'splash') { splash.update(); splash.draw(screenT); }
  else if (screen === 'menu') menu.draw(screenT);
  else if (screen === 'game') {
    if (H > W) { drawRotateHint(screenT); Snd.setMusic(false); }
    else { game.update(dt); game.draw(); }
  }
  requestAnimationFrame(frame);
}

function resize() {
  DPR = Math.min(2, window.devicePixelRatio || 1);
  W = window.innerWidth; H = window.innerHeight;
  cv.width = Math.round(W * DPR); cv.height = Math.round(H * DPR);
  cv.style.width = W + 'px'; cv.style.height = H + 'px';
  if (img.s_walk1) game.onResize();
}

// ======================================================================= input
function point(e) { const r = cv.getBoundingClientRect(); return [e.clientX - r.left, e.clientY - r.top]; }
let activePointer = null;
cv.addEventListener('pointerdown', e => {
  e.preventDefault();
  Snd.unlock(); Voice.unlock();
  const [x, y] = point(e);
  // in gioco ogni tocco spara; nelle altre schermate un dito alla volta
  if (e.pointerType === 'touch') game.touchUi = true;
  if (screen === 'game' && W > H) { game.down(x, y, e.pointerId); if (pressedBtn === 'gmenu') activePointer = e.pointerId; return; }
  if (activePointer !== null) return;
  activePointer = e.pointerId;
  try { cv.setPointerCapture(e.pointerId); } catch (err) { /* non supportato */ }
  if (screen === 'splash') splash.down(x, y);
  else if (screen === 'menu') menu.down(x, y);
  else if (screen === 'game') pressedBtn = hit(game.menuRect, x, y) ? 'gmenu' : null;
});
function pointerEnd(e) {
  game.release(e.pointerId);
  if (e.pointerId !== activePointer) return;
  activePointer = null;
  const [x, y] = point(e);
  if (screen === 'splash') splash.up(x, y);
  else if (screen === 'menu') menu.up(x, y);
  else if (screen === 'game') {
    if (H > W) { if (pressedBtn === 'gmenu' && hit(game.menuRect, x, y)) goMenu(); pressedBtn = null; }
    else game.up(x, y);
  }
}
cv.addEventListener('pointerup', pointerEnd);
cv.addEventListener('pointercancel', e => { game.release(e.pointerId); if (e.pointerId === activePointer) { activePointer = null; pressedBtn = null; } });
// tastiera: frecce sinistra/destra per muovere Simon, Spazio per sparare
window.addEventListener('keydown', e => {
  Snd.unlock(); Voice.unlock();
  if (screen === 'game' && W > H) { if (game.key(e.code, true)) e.preventDefault(); }
  else if (screen === 'splash' && !e.repeat) goMenu();
  else if (screen === 'menu' && (e.code === 'Enter' || e.code === 'Space')) { e.preventDefault(); goGame(); }
});
window.addEventListener('keyup', e => { if (screen === 'game') game.key(e.code, false); });
window.addEventListener('blur', () => { game.keys.L = game.keys.R = false; game.holds = {}; });
window.addEventListener('resize', resize);
window.addEventListener('orientationchange', () => setTimeout(resize, 200));
document.addEventListener('visibilitychange', () => {
  if (document.hidden) { Snd.setMusic(false); if (Snd.ctx) Snd.ctx.suspend(); }
  else if (Snd.ctx && Snd.unlocked) Snd.ctx.resume();
});

// ======================================================================= avvio
(async function start() {
  resize();
  await loadImages();
  Snd.init();
  Voice.init();
  resize();
  const l = document.getElementById('loading'); if (l) l.remove();
  if (/[?&]sheet=1/.test(location.search)) { screen = 'sheet'; ctx.setTransform(DPR, 0, 0, DPR, 0, 0); drawSpriteSheet(); return; }
  screen = 'splash'; screenT = 0;
  requestAnimationFrame(frame);
  if ('serviceWorker' in navigator && location.protocol === 'https:') navigator.serviceWorker.register('sw.js').catch(() => { /* senza offline */ });
})();
