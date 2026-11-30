/*
 * SIMON LEMON - versione web (iPhone, Android, computer).
 * Stesso gioco dell'app Android: lanciare i limoni nel cesto entro 60 secondi.
 * Il limone che cade fuori lo raccoglie e lo mangia Simon: "Oh oh... scorreggio!", poi il peto.
 * Oltre 3 limoni mangiati Simon esplode.
 * Unita' di gioco: u = 1% dell'altezza dello schermo (gioco in orizzontale).
 */
'use strict';

const BOOK_URL = 'https://amzn.eu/d/0jldOF6u';
const INK = 'rgb(25,20,30)';
const FONT = "'Chalkboard SE','Comic Sans MS','Comic Neue',cursive,sans-serif";

// ======================================================================= salvataggio
const store = {
  get(k, d) { try { const v = localStorage.getItem('sl_' + k); return v === null ? d : JSON.parse(v); } catch (e) { return d; } },
  set(k, v) { try { localStorage.setItem('sl_' + k, JSON.stringify(v)); } catch (e) { /* memoria non disponibile */ } }
};

// ======================================================================= utilita'
const rnd = Math.random;
const clamp = (v, a, b) => Math.max(a, Math.min(b, v));
const rgb = (r, g, b, a) => a === undefined ? `rgb(${r},${g},${b})` : `rgba(${r},${g},${b},${a})`;
const easeOutBack = t => { const c1 = 1.70158, c3 = c1 + 1, x = t - 1; return 1 + c3 * x * x * x + c1 * x * x; };
function seeded(seed) { let s = seed >>> 0; return () => { s = (s * 1664525 + 1013904223) >>> 0; return s / 4294967296; }; }

// ======================================================================= canvas
const cv = document.getElementById('c');
const ctx = cv.getContext('2d');
let W = 0, H = 0, DPR = 1;

// ======================================================================= immagini
const IMG_NAMES = ['simon_front', 'simon_throw', 'simon_pickup', 'simon_run', 'simon_jump', 'simon_side',
  'simon_victory', 'simon_death', 'lemon', 'lemon_half', 'fx_star'];
const img = {};
function loadImages() {
  const list = IMG_NAMES.map(n => [n, `img/${n}.png`]).concat([['splash_art', 'img/splash_art.jpg']]);
  return Promise.all(list.map(([n, src]) => new Promise(res => {
    const i = new Image();
    i.onload = () => { img[n] = i; res(); };
    i.onerror = () => res();
    i.src = src;
  })));
}

/** Versione colorata di uno sprite (verde per l'aspro, rosso prima dell'esplosione). */
const tintCache = {};
function tinted(name, color) {
  const key = name + color;
  if (tintCache[key]) return tintCache[key];
  const src = img[name];
  const c = document.createElement('canvas');
  c.width = src.width; c.height = src.height;
  const g = c.getContext('2d');
  g.drawImage(src, 0, 0);
  g.globalCompositeOperation = 'source-atop';
  g.fillStyle = color;
  g.fillRect(0, 0, c.width, c.height);
  tintCache[key] = c;
  return c;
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
      this.sfxGain = this.ctx.createGain(); this.sfxGain.gain.value = 0.9; this.sfxGain.connect(this.ctx.destination);
      this.musicGain = this.ctx.createGain(); this.musicGain.gain.value = 0.22; this.musicGain.connect(this.ctx.destination);
      for (const [id, data] of Object.entries(synthAll())) this.buf[id] = this.toBuffer(data);
      this.music = this.toBuffer(composeMusic());
    } catch (e) { this.ctx = null; }
  },
  toBuffer(data) {
    const b = this.ctx.createBuffer(1, data.length, SR);
    b.getChannelData(0).set(data);
    return b;
  },
  /** iPhone: l'audio parte solo dopo un tocco. */
  unlock() {
    if (!this.ctx) return;
    if (this.ctx.state !== 'running') this.ctx.resume();
    if (!this.unlocked) {
      this.unlocked = true;
      const s = this.ctx.createBufferSource(); s.buffer = this.ctx.createBuffer(1, 1, SR); s.connect(this.ctx.destination); s.start(0);
    }
  },
  play(id) {
    if (!this.ctx || !this.buf[id]) return;
    const s = this.ctx.createBufferSource();
    s.buffer = this.buf[id];
    s.connect(this.sfxGain);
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
  const n = Math.floor(SR * seconds);
  const out = new Float32Array(n);
  for (let i = 0; i < n; i++) out[i] = clamp(fn(i / SR, i), -1, 1) * 0.92;
  return out;
}
const sq = p => ((p % 1) < 0.5 ? 1 : -1);

/** Effetti sonori sintetizzati (come nell'app Android). */
function synthAll() {
  const S = {};
  let lp = 0;
  S.throw = tone(0.22, t => { const env = Math.sin(Math.PI * t / 0.22); lp += ((rnd() * 2 - 1) - lp) * (0.08 + 0.25 * t / 0.22); return lp * env * 1.4; });
  S.bounce = tone(0.08, t => Math.sin(2 * Math.PI * 520 * t) * Math.exp(-t * 60) * 0.6 + (rnd() * 2 - 1) * Math.exp(-t * 120) * 0.3);
  S.score = tone(0.35, t => { const f = t < 0.12 ? 880 : 1320, l = t < 0.12 ? t : t - 0.12; return Math.sin(2 * Math.PI * f * t) * Math.exp(-l * 9) * 0.45; });
  S.chomp = tone(0.32, t => { const l = t < 0.16 ? t : t - 0.16; return (rnd() * 2 - 1) * Math.exp(-l * 30) * 0.55 + Math.sin(2 * Math.PI * 140 * t) * Math.exp(-l * 25) * 0.3; });
  let ph = 0, fl = 0; lp = 0;
  S.fart = tone(0.9, t => {
    const k = t / 0.9;
    const f = 70 + 60 * Math.sin(Math.PI * k) + 8 * Math.sin(2 * Math.PI * 5 * t);
    ph += f / SR;
    const buzz = (ph % 1) < 0.3 ? 1 : -0.4;
    fl += (28 + 14 * rnd()) / SR;
    const gate = (fl % 1) < 0.65 ? 1 : 0.25;
    lp += ((rnd() * 2 - 1) - lp) * 0.08;
    const env = t < 0.03 ? t / 0.03 : (t > 0.7 ? Math.max(0, (0.9 - t) / 0.2) : 1);
    return (buzz * gate * 0.55 + lp * 0.6) * env * 0.8;
  });
  lp = 0;
  S.step = tone(0.07, t => { lp += ((rnd() * 2 - 1) - lp) * 0.15; return (lp * 0.5 + Math.sin(2 * Math.PI * 110 * t) * 0.4) * Math.exp(-t * 55) * 0.5; });
  S.explode = tone(0.9, t => (rnd() * 2 - 1) * Math.exp(-t * 5) * 0.6 + Math.sin(2 * Math.PI * (55 + 80 * Math.exp(-t * 6)) * t) * Math.exp(-t * 3.5) * 0.5);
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

/** Barcarola rilassante (6/8 lento, do maggiore): la stessa musica dell'app. */
function composeMusic() {
  const melody = [
    [[76, 3], [74, 1], [72, 2]], [[74, 3], [76, 1], [77, 2]], [[76, 3], [72, 3]], [[67, 6]],
    [[69, 3], [71, 1], [72, 2]], [[74, 3], [72, 1], [71, 2]], [[72, 3], [74, 3]], [[76, 6]],
    [[79, 3], [77, 1], [76, 2]], [[77, 3], [76, 1], [74, 2]], [[76, 3], [74, 1], [72, 2]], [[69, 6]],
    [[77, 3], [76, 1], [74, 2]], [[76, 3], [74, 1], [72, 2]], [[74, 3], [71, 3]], [[72, 6]]
  ];
  const chords = [[48, 0], [43, 0], [48, 0], [43, 0], [45, 1], [43, 0], [41, 0], [48, 0],
    [48, 0], [38, 1], [48, 0], [45, 1], [41, 0], [48, 0], [43, 0], [48, 0]];
  const fr = m => 440 * Math.pow(2, (m - 69) / 12);
  const e = Math.floor(0.25 * SR), bar = Math.floor(0.25 * 6 * SR);
  const mix = new Float32Array(bar * melody.length);
  function soft(st, ln, f, vol, att, vib, bright) {
    let phase = 0;
    const a = Math.max(1, Math.floor(att * SR)), rel = Math.min(Math.floor(0.12 * SR), ln >> 1);
    for (let i = 0; i < ln && st + i < mix.length; i++) {
      const t = i / SR;
      const ff = vib && t > 0.25 ? f * (1 + 0.004 * Math.sin(2 * Math.PI * 5 * t)) : f;
      phase += ff / SR;
      const p = phase % 1;
      const w = Math.sin(2 * Math.PI * phase) * (1 - bright) + (4 * Math.abs(p - 0.5) - 1) * bright;
      const env = i < a ? i / a : (i > ln - rel ? (ln - i) / rel : 1 - 0.25 * i / ln);
      mix[st + i] += w * env * vol;
    }
  }
  function pluck(st, ln, f, vol) {
    for (let i = 0; i < ln && st + i < mix.length; i++) {
      const t = i / SR;
      const w = Math.sin(2 * Math.PI * f * t) + 0.3 * Math.sin(2 * Math.PI * f * 2 * t) * Math.exp(-t * 6);
      mix[st + i] += w * Math.min(1, i / (0.004 * SR)) * Math.exp(-t * 3.2) * vol;
    }
  }
  melody.forEach((notes, b) => {
    const bs = b * bar;
    let pos = bs;
    for (const [m, d] of notes) { soft(pos, d * e, fr(m), 0.30, 0.04, true, 0.25); pos += d * e; }
    const [root, minor] = chords[b];
    soft(bs, e * 3, fr(root), 0.30, 0.02, false, 0);
    soft(bs + e * 3, e * 3, fr(root + 7), 0.22, 0.02, false, 0);
    const third = minor ? 3 : 4;
    [7, 12, 12 + third, 12, 7].forEach((iv, k) => pluck(bs + e * (k + 1), Math.floor(e * 2.2), fr(root + 12 + iv), 0.09));
  });
  let peak = 0.001;
  for (const v of mix) peak = Math.max(peak, Math.abs(v));
  for (let i = 0; i < mix.length; i++) mix[i] *= 0.8 / peak;
  return mix;
}

// ======================================================================= voce
const Voice = {
  voice: null,
  init() {
    if (!('speechSynthesis' in window)) return;
    const pick = () => {
      const vs = speechSynthesis.getVoices().filter(v => (v.lang || '').toLowerCase().startsWith('it'));
      this.voice = vs[0] || null;
    };
    pick();
    speechSynthesis.onvoiceschanged = pick;
  },
  /** iPhone: la sintesi vocale va "sbloccata" con un tocco. */
  unlock() {
    if (!('speechSynthesis' in window) || this.unlocked) return;
    this.unlocked = true;
    try { const u = new SpeechSynthesisUtterance(' '); u.volume = 0; speechSynthesis.speak(u); } catch (e) { /* niente voce */ }
  },
  say(text) {
    if (!settings.voice || !('speechSynthesis' in window)) return;
    try {
      speechSynthesis.cancel();
      const u = new SpeechSynthesisUtterance(text);
      u.lang = 'it-IT';
      if (this.voice) u.voice = this.voice;
      u.pitch = 1.35; u.rate = 1.05;
      speechSynthesis.speak(u);
    } catch (e) { /* resta il fumetto */ }
  }
};

const settings = { music: store.get('music', true), voice: store.get('voice', true) };

// ======================================================================= disegno comune
function outlinedText(s, x, y, size, color, alpha = 1, align = 'center') {
  ctx.save();
  ctx.globalAlpha = clamp(alpha, 0, 1);
  ctx.font = `bold ${size}px ${FONT}`;
  ctx.textAlign = align;
  ctx.textBaseline = 'alphabetic';
  ctx.lineJoin = 'round';
  ctx.lineWidth = size * 0.16;
  ctx.strokeStyle = INK;
  ctx.strokeText(s, x, y);
  ctx.fillStyle = color;
  ctx.fillText(s, x, y);
  ctx.restore();
}

function roundRect(x, y, w, h, r) {
  ctx.beginPath();
  ctx.moveTo(x + r, y);
  ctx.arcTo(x + w, y, x + w, y + h, r);
  ctx.arcTo(x + w, y + h, x, y + h, r);
  ctx.arcTo(x, y + h, x, y, r);
  ctx.arcTo(x, y, x + w, y, r);
  ctx.closePath();
}

/** Titolo da fumetto: lettere ad arco, estrusione 3D, contorno nero, bordo e riempimento sfumato. */
const TITLE_LEMON = { top: 'rgb(255,249,196)', mid: 'rgb(255,235,59)', bottom: 'rgb(249,168,37)', border: 'rgb(67,160,71)', extrude: 'rgb(27,94,32)' };
function heroTitle(text, cx, baseY, maxW, st = TITLE_LEMON) {
  ctx.save();
  ctx.font = `bold 100px ${FONT}`;
  const w100 = ctx.measureText(text).width * 1.25;
  const size = Math.min(maxW / w100 * 100, maxW * 0.3);
  ctx.font = `bold ${size}px ${FONT}`;
  ctx.textAlign = 'center';
  ctx.lineJoin = 'round';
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
    ctx.save();
    ctx.translate(pos[i][0] + dx, pos[i][1] + dy);
    ctx.rotate(pos[i][2]);
    ctx.transform(1, 0, -0.18, 1, 0, 0);     // corsivo
    draw(text[i]);
    ctx.restore();
  };
  for (let s = 10; s >= 1; s--) {
    const d = depth * s / 10;
    for (let i = 0; i < text.length; i++) letter(i, d * 0.6, d, ch => {
      ctx.fillStyle = ctx.strokeStyle = s === 10 ? INK : st.extrude;
      ctx.lineWidth = size * 0.16;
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

function drawImageAt(im, x, y, size, rotDeg, alpha = 1) {
  if (!im) return;
  const s = size / Math.max(im.width, im.height);
  ctx.save();
  ctx.globalAlpha *= alpha;
  ctx.translate(x, y);
  ctx.rotate(rotDeg * Math.PI / 180);
  ctx.drawImage(im, -im.width * s / 2, -im.height * s / 2, im.width * s, im.height * s);
  ctx.restore();
}

/** Pulsante cartoon; restituisce il rettangolo per il tocco. */
function cartoonButton(label, cx, cy, w, h, color, pressed, icon) {
  const r = h / 2;
  ctx.save();
  ctx.fillStyle = 'rgba(0,0,0,0.35)';
  roundRect(cx - w / 2, cy - h / 2 + h * 0.1, w, h, r); ctx.fill();
  ctx.fillStyle = color;
  roundRect(cx - w / 2, cy - h / 2 + (pressed ? h * 0.06 : 0), w, h, r); ctx.fill();
  ctx.lineWidth = Math.max(3, h * 0.07); ctx.strokeStyle = INK; ctx.stroke();
  ctx.restore();
  let tx = cx;
  if (icon === 'book') {
    const ix = cx - w / 2 + h * 0.75, iy = cy, s = h * 0.32;
    ctx.save();
    ctx.fillStyle = 'rgb(255,235,59)'; ctx.strokeStyle = INK; ctx.lineWidth = Math.max(2, h * 0.04);
    roundRect(ix - s, iy - s * 0.8, s, s * 1.6, s * 0.15); ctx.fill(); ctx.stroke();
    roundRect(ix, iy - s * 0.8, s, s * 1.6, s * 0.15); ctx.fill(); ctx.stroke();
    ctx.beginPath();
    for (let k = 1; k <= 2; k++) {
      const ly = iy - s * 0.5 + k * s * 0.3;
      ctx.moveTo(ix - s * 0.75, ly); ctx.lineTo(ix - s * 0.25, ly);
      ctx.moveTo(ix + s * 0.25, ly); ctx.lineTo(ix + s * 0.75, ly);
    }
    ctx.stroke();
    ctx.restore();
    tx = (cx - w / 2 + h * 1.2 + cx + w / 2) / 2;
  }
  outlinedText(label, tx, cy + h * 0.15 + (pressed ? h * 0.06 : 0), h * 0.42, 'white');
  return { x: cx - w / 2, y: cy - h / 2, w, h };
}
const hit = (r, x, y) => r && x >= r.x && x <= r.x + r.w && y >= r.y && y <= r.y + r.h;

// ======================================================================= schermate
let screen = 'loading';
let screenT = 0;
let pressedBtn = null;

// ---------------------------------------------------------------- avvio
const splash = {
  drops: Array.from({ length: 14 }, () => [rnd(), rnd(), 0.5 + rnd(), rnd() * 360]),
  buyRect: null, bought: false,
  draw(t) {
    const cx = W / 2;
    const landscape = W > H;
    const big = Math.max(W, H);
    ctx.fillStyle = 'rgb(255,213,79)';
    ctx.fillRect(0, 0, W, H);
    // raggi di sole
    const sx = cx, sy = H * 0.42;
    ctx.fillStyle = 'rgb(255,238,88)';
    for (let i = 0; i < 16; i++) {
      const a0 = t * 0.3 + i * Math.PI * 2 / 16, a1 = a0 + Math.PI / 16;
      ctx.beginPath(); ctx.moveTo(sx, sy);
      ctx.lineTo(sx + Math.cos(a0) * big, sy + Math.sin(a0) * big);
      ctx.lineTo(sx + Math.cos(a1) * big, sy + Math.sin(a1) * big);
      ctx.closePath(); ctx.fill();
    }
    const u = Math.min(W, H) / 100;
    for (const d of this.drops) {
      const y = ((d[1] + t * 0.25 * d[2]) % 1.2) * H - H * 0.1;
      drawImageAt(img.lemon, d[0] * W, y, u * 9 * d[2], d[3] + t * 90 * d[2]);
    }
    // immagine del mockup
    const art = img.splash_art;
    let titleCx = cx, titleW = W * 0.9, artBox;
    if (landscape) {
      const maxW = W * 0.5, maxH = H * 0.8;
      const k = Math.min(maxW / art.width, maxH / art.height) * (1 + 0.015 * Math.sin(t * 3));
      artBox = [W * 0.27 - art.width * k / 2, H / 2 - art.height * k / 2, art.width * k, art.height * k];
      titleCx = W * 0.76; titleW = W * 0.4;
    } else {
      const maxW = W * 0.96, maxH = H * 0.34;
      const k = Math.min(maxW / art.width, maxH / art.height) * (1 + 0.015 * Math.sin(t * 3));
      artBox = [cx - art.width * k / 2, H * 0.36, art.width * k, art.height * k];
    }
    const [ax, ay, aw, ah] = artBox;
    ctx.fillStyle = 'white';
    roundRect(ax - u * 1.5, ay - u * 1.5, aw + u * 3, ah + u * 3, u * 3); ctx.fill();
    ctx.lineWidth = u * 1.2; ctx.strokeStyle = INK; ctx.stroke();
    ctx.drawImage(art, ax, ay, aw, ah);
    // titolo, pulsante, invito
    if (landscape) {
      heroTitle('SIMON', titleCx, H * 0.24, titleW);
      heroTitle('LEMON', titleCx, H * 0.45, titleW);
      const bh = H * 0.15;
      this.buyRect = cartoonButton('Compra il libro', titleCx, H * 0.68, W * 0.38 * (1 + 0.03 * Math.sin(t * 4)), bh, 'rgb(67,160,71)', pressedBtn === 'buy', 'book');
      outlinedText('Tocca per entrare', titleCx, H * 0.9, H * 0.055, 'rgb(255,255,255)');
    } else {
      heroTitle('SIMON', cx, H * 0.14, W * 0.69);
      heroTitle('LEMON', cx, H * 0.26, W * 0.69);
      const bh = W * 0.15;
      this.buyRect = cartoonButton('Compra il libro', cx, H * 0.8, W * 0.78 * (1 + 0.03 * Math.sin(t * 4)), bh, 'rgb(67,160,71)', pressedBtn === 'buy', 'book');
      outlinedText('Tocca per entrare', cx, H * 0.94, W * 0.05, 'rgb(255,255,255)');
    }
  },
  update() { if (!this.bought && screenT > 6) goMenu(); },
  down(x, y) { pressedBtn = hit(this.buyRect, x, y) ? 'buy' : null; },
  up(x, y) {
    if (pressedBtn === 'buy' && hit(this.buyRect, x, y)) {
      this.bought = true;
      window.open(BOOK_URL, '_blank', 'noopener');
    } else if (!pressedBtn) goMenu();
    pressedBtn = null;
  }
};

// ---------------------------------------------------------------- menu
const menu = {
  rects: {},
  draw(t) {
    const g = ctx.createLinearGradient(0, 0, 0, H);
    g.addColorStop(0, 'rgb(79,195,247)'); g.addColorStop(0.4, 'rgb(255,245,157)'); g.addColorStop(0.75, 'rgb(255,235,59)'); g.addColorStop(1, 'rgb(124,179,66)');
    ctx.fillStyle = g; ctx.fillRect(0, 0, W, H);
    const landscape = W > H;
    const u = Math.min(W, H) / 100;
    const colX = landscape ? W * 0.64 : W / 2;
    const bw = landscape ? W * 0.5 : W * 0.84;
    const bh = landscape ? H * 0.12 : Math.min(H * 0.075, W * 0.16);
    if (landscape) {
      heroTitle('SIMON LEMON', W / 2, H * 0.2, W * 0.62);
      const v = img.simon_victory, k = (H * 0.6) / v.height;
      ctx.drawImage(v, W * 0.17 - v.width * k / 2, H * 0.36 + Math.sin(t * 3) * u, v.width * k, v.height * k);
    } else {
      heroTitle('SIMON LEMON', W / 2, H * 0.12, W * 0.94);
      const v = img.simon_victory, k = (H * 0.24) / v.height;
      ctx.drawImage(v, W / 2 - v.width * k / 2, H * 0.17 + Math.sin(t * 3) * u, v.width * k, v.height * k);
    }
    let y = landscape ? H * 0.4 : H * 0.5;
    const gap = landscape ? bh * 1.28 : bh * 1.35;
    this.rects.play = cartoonButton('Gioca!', colX, y, bw, bh * 1.15, 'rgb(255,193,7)', pressedBtn === 'play'); y += gap * 1.1;
    this.rects.music = cartoonButton('Musica: ' + (settings.music ? 'Si' : 'No'), colX, y, bw, bh, 'rgb(139,195,74)', pressedBtn === 'music'); y += gap;
    this.rects.voice = cartoonButton('Voce di Simon: ' + (settings.voice ? 'Si' : 'No'), colX, y, bw, bh, 'rgb(139,195,74)', pressedBtn === 'voice'); y += gap * 0.9;
    outlinedText('Record: ' + store.get('record', 0) + ' limoni', colX, y, bh * 0.4, 'white');
    y += bh * 0.6;
    const lines = landscape ? ['60 secondi. Oltre 3 limoni mangiati, Simon esplode!']
      : ['Trascina all\'indietro come una fionda e rilascia.', '60 secondi. Oltre 3 limoni mangiati, Simon esplode!'];
    lines.forEach((l, i) => outlinedText(l, colX, y + i * bh * 0.38, bh * 0.25, 'white'));
    const standalone = window.navigator.standalone || window.matchMedia('(display-mode: standalone)').matches || window.matchMedia('(display-mode: fullscreen)').matches;
    if (!standalone && /iPhone|iPad|iPod/.test(navigator.userAgent)) {
      outlinedText('Su iPhone: Condividi > "Aggiungi alla schermata Home"', colX, H - bh * 0.4, bh * 0.24, 'rgb(255,255,255)');
    }
  },
  down(x, y) { pressedBtn = Object.keys(this.rects).find(k => hit(this.rects[k], x, y)) || null; },
  up(x, y) {
    const b = pressedBtn;
    pressedBtn = null;
    if (!b || !hit(this.rects[b], x, y)) return;
    if (b === 'play') goGame();
    if (b === 'music') { settings.music = !settings.music; store.set('music', settings.music); }
    if (b === 'voice') { settings.voice = !settings.voice; store.set('voice', settings.voice); if (settings.voice) Voice.say('Ciao!'); }
  }
};

function goMenu() { screen = 'menu'; screenT = 0; Snd.setMusic(false); }
function goGame() { screen = 'game'; screenT = 0; game.toReady(); }

// ======================================================================= gioco
const GAME_TIME = 60, MAX_EATEN = 3, EXPLODE_DELAY = 1.1, POWER = 4.5;
const SLIM = 0.85, EAT_TIME = 2.3, WALK_SPEED = 85, WALK_ACCEL = 260, POSE_FADE = 0.13;
const LINE = 'Oh oh... scorreggio!', LINE_SPOKEN = 'Oh oh! Scorreggio!';

const game = {
  phase: 'READY', phaseT: 0, time: 0, elapsed: 0,
  baskets: 0, eaten: 0, thrown: 0, swishes: 0, exploded: false, newRecord: false, lastTick: -1,
  fat: 0, fatV: 0, chompT: 0, celebrateT: 0, eatPoseT: 0, sayDelay: -1, gasDelay: -1, gasT: 99, armT: 99,
  explodeT: 0, simonGone: false, bubble: null, bubbleT: 0, shake: 0,
  aiming: false, aimX0: 0, aimY0: 0, aimX: 0, aimY: 0,
  bx: 0, by: 0, bxTarget: 0, byTarget: 0, bxBase: 0,
  sx: 0, sState: 'IDLE', sT: 0, facing: 1, targetLemon: null, walkSpeed: 0, curSpeed: 0, stepDist: 0, lastStep: -1, busyMsgT: 0,
  pose: 'FRONT', prevPose: 'FRONT', poseBlend: 1,
  lemons: [], particles: [], pows: [], clouds: [], bg: null,
  u: 10, outline: 4, groundY: 0, menuRect: null,

  // misure
  get lr() { return this.u * 3.4; },
  get bw() { return this.u * 17; },
  get bh() { return this.u * 11; },
  get homeX() { return W * 0.12; },
  get charH() { return this.u * 30; },
  get k() { return this.charH / img.simon_front.height; },
  get fatX() { return SLIM + 0.3 * this.fat; },
  get swell() { return this.phase === 'EXPLODING' ? 1 + Math.min(1, this.explodeT / EXPLODE_DELAY) * 0.9 : 1; },
  get headY() { return this.groundY - this.charH * 0.82; },
  get headR() { return this.charH * 0.1; },
  get strideLen() { return this.charH * 0.34; },
  handPos() { return [this.sx + img.simon_front.width * this.k * 0.55 * this.fatX, this.groundY - this.charH * 0.7]; },
  mouthPos() { return [this.sx, this.groundY - this.charH * 0.74]; },

  onResize() {
    this.u = H / 100;
    this.outline = Math.max(2, this.u * 0.55);
    this.groundY = H * 0.86;
    const r = seeded(5);
    this.clouds = Array.from({ length: 4 }, () => [r() * W, H * (0.05 + r() * 0.13), this.u * (3.5 + r() * 3)]);
    if (this.sState === 'IDLE') this.sx = this.homeX;
    this.placeBasket(true); this.bx = this.bxTarget; this.by = this.byTarget;
    this.bg = null;
  },

  toReady() {
    this.phase = 'READY'; this.phaseT = 0; this.simonGone = false; this.fat = 0; this.eaten = 0;
    this.lemons = []; this.resetSimon(); this.bubble = null;
  },
  startCountdown() {
    Object.assign(this, { phase: 'COUNTDOWN', phaseT: 0, lastTick: -1, baskets: 0, eaten: 0, thrown: 0, swishes: 0,
      exploded: false, newRecord: false, simonGone: false, fat: 0, fatV: 0, chompT: 0, explodeT: 0,
      eatPoseT: 0, sayDelay: -1, gasDelay: -1, gasT: 99, elapsed: 0, lemons: [], pows: [], bubble: null });
    this.resetSimon();
    this.placeBasket(true); this.bx = this.bxTarget; this.by = this.byTarget; this.bxBase = this.bxTarget;
  },
  resetSimon() {
    Object.assign(this, { sx: this.homeX, sState: 'IDLE', sT: 0, facing: 1, targetLemon: null, walkSpeed: 0, curSpeed: 0,
      pose: 'FRONT', prevPose: 'FRONT', poseBlend: 1 });
  },
  startPlaying() {
    this.phase = 'PLAYING'; this.phaseT = 0;
    this.pows.push(this.pow(W / 2, H * 0.4, 'VIA!', 'rgb(255,235,59)', true));
  },
  endGame() {
    this.phase = 'OVER'; this.phaseT = 0; this.aiming = false;
    if (this.baskets > store.get('record', 0)) { store.set('record', this.baskets); this.newRecord = true; Snd.play('record'); }
    else Snd.play('end');
  },
  placeBasket(first) {
    const levels = first ? [0] : [0, 0, this.u * 16, this.u * 30];
    let nx, tries = 0;
    do { nx = W * (0.45 + rnd() * 0.45); tries++; } while (!first && Math.abs(nx - this.bxTarget) < this.u * 15 && tries < 20);
    this.bxTarget = nx; this.bxBase = nx;
    this.byTarget = this.groundY - levels[Math.floor(rnd() * levels.length)];
  },
  pow(x, y, text, color, big) { return { x, y, text, color, big, t: 0 }; },

  // ------------------------------------------------------------ ciclo
  update(dt) {
    const u = this.u;
    this.time += dt; this.phaseT += dt;
    this.shake = Math.max(0, this.shake - dt * 3);
    this.armT += dt;
    if (this.chompT > 0) this.chompT -= dt;
    if (this.celebrateT > 0) this.celebrateT -= dt;
    if (this.eatPoseT > 0) this.eatPoseT -= dt;
    this.gasT += dt;
    if (this.sayDelay > 0) {
      this.sayDelay -= dt;
      if (this.sayDelay <= 0 && !this.simonGone && this.phase !== 'EXPLODING') { this.bubble = LINE; this.bubbleT = 2.4; Voice.say(LINE_SPOKEN); }
    }
    if (this.gasDelay > 0) { this.gasDelay -= dt; if (this.gasDelay <= 0) this.fart(); }
    Snd.setMusic(settings.music && (this.phase === 'READY' || this.phase === 'COUNTDOWN' || this.phase === 'PLAYING'));
    if (this.bubbleT > 0) { this.bubbleT -= dt; if (this.bubbleT <= 0) this.bubble = null; }
    for (const c of this.clouds) { c[0] -= u * 1.5 * dt; if (c[0] < -c[2] * 3) c[0] = W + c[2] * 3; }
    const target = Math.min(this.eaten, MAX_EATEN);
    this.fatV += (target - this.fat) * 60 * dt;
    this.fatV *= Math.max(0, 1 - 8 * dt);
    this.fat += this.fatV * dt;
    this.bxBase += (this.bxTarget - this.bxBase) * Math.min(1, dt * 6);
    const sway = this.phase === 'PLAYING' && this.elapsed > 30 ? Math.sin(this.time * 1.1) * u * 14 : 0;
    this.bx = clamp(this.bxBase + sway, W * 0.4, W - this.bw);
    this.by += (this.byTarget - this.by) * Math.min(1, dt * 6);

    if (this.phase === 'COUNTDOWN') {
      const n = 3 - Math.floor(this.phaseT);
      if (n !== this.lastTick && n > 0) { this.lastTick = n; Snd.play('tick'); }
      if (this.phaseT >= 3) this.startPlaying();
    } else if (this.phase === 'PLAYING') {
      this.elapsed += dt;
      const left = Math.floor(GAME_TIME - this.elapsed);
      if (left >= 0 && left <= 4 && left !== this.lastTick) { this.lastTick = left; Snd.play('tick'); }
      if (this.elapsed >= GAME_TIME) this.endGame();
    } else if (this.phase === 'EXPLODING') {
      this.explodeT += dt;
      if (!this.simonGone && this.explodeT >= EXPLODE_DELAY) this.boom();
      if (this.explodeT >= EXPLODE_DELAY + 1.6) this.endGame();
    }
    for (let i = 0; i < 4; i++) this.stepLemons(dt / 4);
    if (this.busyMsgT > 0) this.busyMsgT -= dt;
    if (this.phase === 'PLAYING') this.updateSimon(dt);
    this.updatePose(dt);
    this.updateEffects(dt);
  },

  // ------------------------------------------------------------ Simon
  nextGroundLemon() {
    let best = null, d = Infinity;
    for (const l of this.lemons) if (l.state === 'GROUND' && Math.abs(l.x - this.sx) < d) { d = Math.abs(l.x - this.sx); best = l; }
    return best;
  },
  goTo(l) { this.targetLemon = l; this.sState = 'WALK'; this.sT = 0; this.aiming = false; },
  moveToward(x, dt) {
    const u = this.u, d = x - this.sx;
    if (Math.abs(d) < u * 0.8) { this.sx = x; this.walkSpeed = 0; this.curSpeed = 0; return true; }
    this.facing = d > 0 ? 1 : -1;
    this.walkSpeed = Math.min(WALK_SPEED * u, this.walkSpeed + WALK_ACCEL * u * dt);
    const v = Math.min(this.walkSpeed, Math.abs(d) * 6);
    this.curSpeed = v;
    this.sx += this.facing * v * dt;
    this.stepDist += v * dt;
    const step = Math.floor(this.stepDist / this.strideLen);
    if (step !== this.lastStep) { this.lastStep = step; if (step % 2 === 0) this.footstep(); }
    return false;
  },
  footstep() {
    Snd.play('step');
    const fx = this.sx - this.facing * img.simon_run.width * this.k * 0.3;
    for (let i = 0; i < 3; i++) this.particles.push({ x: fx, y: this.groundY - this.u * 0.5,
      vx: -this.facing * this.u * (6 + rnd() * 8), vy: -this.u * (3 + rnd() * 5), life: 0.45, max: 0.45,
      size: this.u * (0.9 + rnd() * 0.8), color: [215, 204, 170], kind: 3, rot: 0 });
  },
  updateSimon(dt) {
    const u = this.u;
    this.sT += dt;
    const reach = img.simon_pickup.width * this.k * 0.38 * this.fatX;
    switch (this.sState) {
      case 'IDLE': { const n = this.nextGroundLemon(); if (n) this.goTo(n); break; }
      case 'WALK': {
        const l = this.targetLemon;
        if (!l || !this.lemons.includes(l)) { this.sState = 'HOME'; break; }
        const dir = l.x >= this.sx ? 1 : -1;
        const stand = clamp(l.x - dir * reach, u * 4, W - u * 4);
        if (this.moveToward(stand, dt) && l.state === 'GROUND') { this.facing = dir; this.sState = 'PICK'; this.sT = 0; }
        break;
      }
      case 'PICK':
        if (this.sT >= 0.3 && this.targetLemon) { this.lemons = this.lemons.filter(x => x !== this.targetLemon); this.targetLemon = null; }
        if (this.sT >= 0.5) { this.sState = 'EAT'; this.sT = 0; this.onEat(); }
        break;
      case 'EAT':
        if (this.sT >= EAT_TIME) { const n = this.nextGroundLemon(); if (n) this.goTo(n); else { this.sState = 'HOME'; this.sT = 0; } }
        break;
      case 'HOME': {
        const n = this.nextGroundLemon();
        if (n) { this.goTo(n); break; }
        if (this.moveToward(this.homeX, dt)) { this.sState = 'IDLE'; this.facing = 1; }
        break;
      }
    }
  },
  targetPose() {
    if (this.sState === 'WALK' || (this.sState === 'HOME' && Math.abs(this.sx - this.homeX) > this.u)) return 'RUN';
    if (this.sState === 'PICK') return 'PICKUP';
    if (this.eatPoseT > 0) return 'FRONT';
    if (this.celebrateT > 0 && this.phase === 'PLAYING') return 'VICTORY';
    if (this.armT < 0.35) return 'THROW';
    return 'FRONT';
  },
  updatePose(dt) {
    const tp = this.targetPose();
    if (tp !== this.pose) { this.prevPose = this.pose; this.pose = tp; this.poseBlend = 0; }
    this.poseBlend = Math.min(1, this.poseBlend + dt / POSE_FADE);
  },

  // ------------------------------------------------------------ limoni
  stepLemons(h) {
    const u = this.u, g = u * 180, lr = this.lr, restY = this.groundY - lr * 0.8;
    for (const l of [...this.lemons]) {
      if (l.state === 'GROUND') {
        l.vx *= Math.max(0, 1 - 2.5 * h);
        l.x = clamp(l.x + l.vx * h, lr, W - lr);
        l.y = restY;
        l.rot += l.vx * h * 57.3 / lr;
        continue;
      }
      l.vy += g * h; l.x += l.vx * h; l.y += l.vy * h; l.rot += l.spin * h;
      this.collideBasket(l);
      if (this.insideBasket(l)) { this.lemons = this.lemons.filter(x => x !== l); this.scored(l); continue; }
      if (l.x > W - lr) { l.x = W - lr; l.vx = -Math.abs(l.vx) * 0.3; }
      if (l.x < lr) { l.x = lr; l.vx = Math.abs(l.vx) * 0.3; }
      if (l.y >= restY && l.vy > 0) {
        l.y = restY;
        if (!l.landed) { l.landed = true; this.pows.push(this.pow(l.x, restY - u * 6, 'FUORI!', 'rgb(255,82,82)', false)); }
        if (l.vy > u * 25) { l.vy = -l.vy * 0.35; l.vx *= 0.7; } else { l.vy = 0; l.state = 'GROUND'; }
      }
    }
  },
  basketSegs() {
    const { bx, by, bw, bh } = this, rimY = by - bh;
    return [[bx - bw / 2, rimY, bx - bw * 0.36, by], [bx + bw / 2, rimY, bx + bw * 0.36, by], [bx - bw * 0.36, by, bx + bw * 0.36, by]];
  },
  collideBasket(l) {
    const wallR = this.u * 0.9, minD = this.lr + wallR;
    for (const s of this.basketSegs()) {
      const abx = s[2] - s[0], aby = s[3] - s[1];
      const t = clamp(((l.x - s[0]) * abx + (l.y - s[1]) * aby) / (abx * abx + aby * aby), 0, 1);
      const px = s[0] + abx * t, py = s[1] + aby * t;
      const dx = l.x - px, dy = l.y - py, d2 = dx * dx + dy * dy;
      if (d2 >= minD * minD || d2 < 1e-6) continue;
      const d = Math.sqrt(d2), nx = dx / d, ny = dy / d;
      l.x = px + nx * minD; l.y = py + ny * minD;
      const vn = l.vx * nx + l.vy * ny;
      if (vn < 0) {
        l.vx -= 1.4 * vn * nx; l.vy -= 1.4 * vn * ny; l.vx *= 0.92;
        if (-vn > this.u * 20) Snd.play('bounce');
      }
      l.touchedRim = true;
    }
  },
  insideBasket(l) {
    const { bx, by, bw, bh, lr } = this, rimY = by - bh;
    if (l.y < rimY + lr * 0.6 || l.y > by) return false;
    const k = (l.y - rimY) / bh;
    const left = (bx - bw / 2) + (bw / 2 - bw * 0.36) * k;
    const right = (bx + bw / 2) - (bw / 2 - bw * 0.36) * k;
    return l.x > left + lr * 0.2 && l.x < right - lr * 0.2;
  },
  scored(l) {
    if (this.phase !== 'PLAYING') return;
    const u = this.u, rimY = this.by - this.bh;
    this.baskets++;
    Snd.play('score');
    let word;
    if (!l.touchedRim) { this.swishes++; word = 'PERFETTO!'; } else word = ['CANESTRO!', 'DENTRO!', 'SPLASH!'][Math.floor(rnd() * 3)];
    this.pows.push(this.pow(this.bx, rimY - u * 6, word, 'rgb(255,235,59)', false));
    this.pows.push(this.pow(this.bx + u * 8, rimY - u, '+1', 'rgb(118,255,3)', false));
    this.juice(this.bx, rimY, 10, false);
    this.celebrateT = 0.6;
    this.placeBasket(false);
  },
  onEat() {
    if (this.phase !== 'PLAYING') return;
    this.eaten++;
    this.chompT = 0.7; this.fatV += 6; this.shake = 0.6;
    Snd.play('chomp');
    if (navigator.vibrate) try { navigator.vibrate(30); } catch (e) { /* niente vibrazione */ }
    const [mx, my] = this.mouthPos();
    this.pows.push(this.pow(mx + this.u * 6, my - this.u * 6, 'GNAM!', 'white', false));
    if (this.eaten > MAX_EATEN) {
      this.phase = 'EXPLODING'; this.explodeT = 0; this.aiming = false;
      this.bubble = 'Oh no... sto per...'; this.bubbleT = EXPLODE_DELAY;
    } else {
      this.eatPoseT = EAT_TIME; this.sayDelay = 0.35; this.gasDelay = 1.35;
    }
  },
  fart() {
    if (this.simonGone || this.phase === 'EXPLODING') return;
    const u = this.u;
    this.gasT = 0;
    this.shake = Math.max(this.shake, 0.4);
    Snd.play('fart');
    const fx = this.sx - img.simon_front.width * this.k * this.fatX * 0.18, fy = this.groundY - this.charH * 0.42;
    this.pows.push(this.pow(fx - u * 14, fy - u * 2, 'PRRRT!', 'rgb(174,213,129)', false));
    for (let i = 0; i < 12; i++) {
      const a = Math.PI * (0.85 + rnd() * 0.45), s = u * (8 + rnd() * 16);
      this.particles.push({ x: fx, y: fy, vx: Math.cos(a) * s, vy: Math.sin(a) * s + u * 3, life: 1.5, max: 1.5,
        size: u * (1.8 + rnd() * 2), color: [190, 205, 120], kind: 3, rot: 0 });
    }
  },
  boom() {
    const u = this.u;
    this.simonGone = true; this.exploded = true; this.shake = 2;
    Snd.play('explode');
    if (navigator.vibrate) try { navigator.vibrate([60, 40, 120]); } catch (e) { /* niente vibrazione */ }
    const cy = this.groundY - this.charH * 0.5;
    this.juice(this.sx, cy, 60, true);
    for (let i = 0; i < 6; i++) {
      const a = rnd() * 6.283;
      this.particles.push({ x: this.sx + Math.cos(a) * u * 12, y: cy + Math.sin(a) * u * 12, vx: Math.cos(a) * u * 30, vy: Math.sin(a) * u * 30 - u * 30,
        life: 0.9, max: 0.9, size: u * (6 + rnd() * 6), color: [255, 255, 255], kind: 2, rot: rnd() * 360 });
    }
    this.pows.push(this.pow(this.sx + u * 20, cy - u * 15, 'SPLASH!!!', 'rgb(255,235,59)', true));
    this.bubble = null;
  },
  juice(x, y, n, big) {
    const u = this.u;
    const cols = [[255, 235, 59], [255, 249, 196], [205, 220, 57], [255, 255, 255]];
    for (let i = 0; i < n; i++) {
      const a = rnd() * 6.283, s = (0.3 + rnd()) * u * (big ? 110 : 45);
      this.particles.push({ x, y, vx: Math.cos(a) * s, vy: Math.sin(a) * s - u * 40, life: 1.2, max: 1.2,
        size: u * (0.8 + rnd() * (big ? 2.2 : 1.2)), color: cols[Math.floor(rnd() * 4)], kind: big && rnd() < 0.2 ? 1 : 0, rot: rnd() * 360 });
    }
  },
  updateEffects(dt) {
    const u = this.u;
    this.particles = this.particles.filter(p => {
      p.life -= dt;
      if (p.life <= 0) return false;
      if (p.kind === 3) { p.vx *= 1 - 1.5 * dt; p.vy *= 1 - 1.5 * dt; p.vy -= u * 3 * dt; } else p.vy += u * 160 * dt;
      p.x += p.vx * dt; p.y += p.vy * dt; p.rot += 400 * dt;
      if (p.y > this.groundY) { p.y = this.groundY; p.vy = 0; p.vx *= 0.8; }
      return true;
    });
    for (const p of this.pows) p.t += dt;
    this.pows = this.pows.filter(p => p.t <= (p.big ? 1.4 : 0.9));
  },

  // ------------------------------------------------------------ input
  launchVelocity() {
    let vx = (this.aimX0 - this.aimX) * POWER, vy = (this.aimY0 - this.aimY) * POWER;
    const sp = Math.hypot(vx, vy), max = this.u * 200;
    if (sp > max) { vx *= max / sp; vy *= max / sp; }
    return [vx, vy];
  },
  down(x, y) {
    if (hit(this.menuRect, x, y)) { pressedBtn = 'gmenu'; return; }
    if (this.phase === 'READY') { if (this.phaseT > 0.4) this.startCountdown(); return; }
    if (this.phase === 'OVER') { if (this.phaseT > 1.5) this.toReady(); return; }
    if (this.phase !== 'PLAYING') return;
    if (this.sState === 'IDLE') { this.aiming = true; this.aimX0 = this.aimX = x; this.aimY0 = this.aimY = y; }
    else if (this.busyMsgT <= 0) { this.busyMsgT = 1.2; this.pows.push(this.pow(this.sx, this.groundY - this.charH * 1.1, 'Un attimo!', 'white', false)); }
  },
  move(x, y) { if (this.aiming) { this.aimX = x; this.aimY = y; } },
  up(x, y) {
    if (pressedBtn === 'gmenu') { pressedBtn = null; if (hit(this.menuRect, x, y)) { this.aiming = false; Snd.setMusic(false); goMenu(); } return; }
    if (this.aiming && this.phase === 'PLAYING') this.throwLemon();
    this.aiming = false;
  },
  throwLemon() {
    const [vx, vy] = this.launchVelocity();
    if (Math.hypot(vx, vy) < this.u * 30) return;
    if (this.sState !== 'IDLE') return;
    if (this.lemons.filter(l => l.state === 'FLY').length >= 3) return;
    const [hx, hy] = this.handPos();
    this.lemons.push({ x: hx, y: hy, vx, vy, state: 'FLY', rot: rnd() * 360, spin: (rnd() - 0.5) * 900, touchedRim: false, landed: false });
    this.thrown++;
    this.armT = 0;
    Snd.play('throw');
  },

  // ------------------------------------------------------------ disegno
  draw() {
    const u = this.u;
    ctx.save();
    if (this.shake > 0) ctx.translate((rnd() - 0.5) * this.shake * u * 2, (rnd() - 0.5) * this.shake * u * 2);
    this.drawBackground();
    this.drawBasketBack();
    for (const l of this.lemons) drawImageAt(img.lemon, l.x, l.y, this.lr * 2.4, l.rot);
    this.drawBasketFront();
    this.drawSimon();
    if (this.aiming && this.phase === 'PLAYING') this.drawAim();
    this.drawParticles();
    this.drawPows();
    if (this.bubble && !this.simonGone) this.drawBubble(this.bubble);
    ctx.restore();
    if (this.phase === 'READY') this.drawReady();
    else if (this.phase === 'COUNTDOWN') {
      this.drawHud();
      const n = 3 - Math.floor(this.phaseT);
      outlinedText(n > 0 ? String(n) : 'VIA!', W / 2, H * 0.55, u * (30 - 8 * (this.phaseT % 1)), 'rgb(255,235,59)');
    } else if (this.phase === 'PLAYING' || this.phase === 'EXPLODING') this.drawHud();
    else this.drawOver();
    // pulsante Menu
    this.menuRect = { x: u * 2, y: H - u * 11, w: u * 16, h: u * 8 };
    ctx.save();
    ctx.globalAlpha = 0.85;
    ctx.fillStyle = pressedBtn === 'gmenu' ? 'rgb(85,139,47)' : 'rgb(51,105,30)';
    roundRect(this.menuRect.x, this.menuRect.y, this.menuRect.w, this.menuRect.h, u * 3); ctx.fill();
    ctx.lineWidth = this.outline; ctx.strokeStyle = INK; ctx.stroke();
    ctx.restore();
    outlinedText('Menu', this.menuRect.x + this.menuRect.w / 2, this.menuRect.y + this.menuRect.h * 0.68, u * 4, 'white');
  },

  buildBackground() {
    const c = document.createElement('canvas');
    c.width = Math.ceil(W * DPR); c.height = Math.ceil(H * DPR);
    const g = c.getContext('2d');
    g.scale(DPR, DPR);
    const u = this.u, gy = this.groundY, o = this.outline;
    const sky = g.createLinearGradient(0, 0, 0, gy);
    sky.addColorStop(0, 'rgb(79,195,247)'); sky.addColorStop(0.6, 'rgb(179,229,252)'); sky.addColorStop(1, 'rgb(255,249,196)');
    g.fillStyle = sky; g.fillRect(0, 0, W, gy + u);
    const circle = (x, y, r, col) => { g.beginPath(); g.arc(x, y, r, 0, Math.PI * 2); g.fillStyle = col; g.fill(); };
    circle(W * 0.72, H * 0.27, u * 11, 'rgb(255,241,118)');
    circle(W * 0.72, H * 0.27, u * 8 + o, INK);
    circle(W * 0.72, H * 0.27, u * 8, 'rgb(255,235,59)');
    const r = seeded(21);
    const tree = (x, ground, s, far) => {
      const ol = o * (far ? 0.6 : 1);
      g.beginPath();
      g.moveTo(x - s * 0.06, ground);
      g.bezierCurveTo(x - s * 0.08, ground - s * 0.2, x + s * 0.03, ground - s * 0.32, x - s * 0.015, ground - s * 0.52);
      g.lineTo(x + s * 0.045, ground - s * 0.52);
      g.bezierCurveTo(x + s * 0.08, ground - s * 0.32, x, ground - s * 0.2, x + s * 0.06, ground);
      g.closePath();
      g.fillStyle = far ? 'rgb(161,136,127)' : 'rgb(121,85,72)'; g.fill();
      g.lineWidth = ol; g.strokeStyle = INK; g.stroke();
      const cy = ground - s * 0.68;
      const blobs = [[0, 0, 0.3], [-0.27, 0.06, 0.21], [0.27, 0.05, 0.21], [-0.14, -0.19, 0.2], [0.15, -0.18, 0.2], [0, 0.15, 0.22]];
      for (const b of blobs) circle(x + b[0] * s, cy + b[1] * s, b[2] * s + ol, INK);
      for (const b of blobs) circle(x + b[0] * s, cy + b[1] * s, b[2] * s, far ? 'rgb(102,160,90)' : 'rgb(46,125,50)');
      for (const b of blobs) circle(x + b[0] * s - b[2] * s * 0.2, cy + b[1] * s - b[2] * s * 0.25, b[2] * s * 0.7, far ? 'rgb(130,185,110)' : 'rgb(76,175,80)');
      g.fillStyle = far ? 'rgb(160,205,140)' : 'rgb(129,199,132)';
      for (let i = 0; i < (far ? 6 : 14); i++) {
        const a = r() * 6.283, rr = r() * s * 0.3;
        g.beginPath(); g.ellipse(x + Math.cos(a) * rr, cy + Math.sin(a) * rr * 0.8, s * 0.025, s * 0.012, 0, 0, Math.PI * 2); g.fill();
      }
      for (let i = 0; i < (far ? 5 : 9); i++) {
        const a = r() * 6.283, rr = (0.25 + 0.75 * r()) * s * 0.3, size = s * (far ? 0.075 : 0.085);
        const lim = img.lemon, sc = size / Math.max(lim.width, lim.height);
        g.save();
        g.globalAlpha = far ? 0.82 : 1;
        g.translate(x + Math.cos(a) * rr, cy + s * 0.05 + Math.sin(a) * rr * 0.75);
        g.rotate((r() * 60 - 30) * Math.PI / 180);
        g.drawImage(lim, -lim.width * sc / 2, -lim.height * sc / 2, lim.width * sc, lim.height * sc);
        g.restore();
      }
    };
    let x = -W * 0.03;
    while (x < W * 1.05) { tree(x + r() * u * 4, gy - u * 1.5, H * (0.25 + r() * 0.07), true); x += W * (0.075 + r() * 0.03); }
    g.fillStyle = 'rgba(255,255,235,0.31)'; g.fillRect(0, gy - H * 0.42, W, H * 0.42);
    for (const fx of [-0.02, 0.3, 0.6, 0.97]) tree(W * fx + (r() - 0.5) * u * 6, gy + u * 0.5, H * (0.46 + r() * 0.06), false);
    g.fillStyle = 'rgb(124,179,66)'; g.fillRect(0, gy, W, H - gy);
    g.beginPath(); g.moveTo(0, gy); g.lineTo(W, gy); g.lineWidth = o; g.strokeStyle = INK; g.stroke();
    g.fillStyle = 'rgb(104,159,56)';
    for (let gx = 0; gx < W; gx += u * 9) { g.beginPath(); g.arc(gx, gy + u * 6 + (Math.floor(gx) % 7) * u * 0.6, u * 1.2, 0, Math.PI * 2); g.fill(); }
    g.fillStyle = 'rgb(85,139,47)';
    for (let i = 0; i < 30; i++) {
      const lx = r() * W, ly = gy + u * 2 + r() * (H - gy - u * 3);
      g.beginPath(); g.ellipse(lx, ly, u * 1.2, u * 0.5, 0, 0, Math.PI * 2); g.fill();
    }
    this.bg = c;
  },

  drawBackground() {
    if (!this.bg) this.buildBackground();
    ctx.drawImage(this.bg, 0, 0, W, H);
    ctx.fillStyle = 'white';
    for (const [x, y, r] of this.clouds) {
      ctx.beginPath();
      ctx.arc(x, y, r, 0, Math.PI * 2);
      ctx.arc(x + r * 1.1, y - r * 0.35, r * 1.25, 0, Math.PI * 2);
      ctx.arc(x + r * 2.3, y, r * 0.95, 0, Math.PI * 2);
      ctx.fill();
      ctx.fillRect(x, y, r * 2.3, r * 0.95);
    }
  },

  drawBasketBack() {
    const u = this.u, { bx, by, bw, bh } = this, rimY = by - bh, o = this.outline;
    ctx.lineWidth = o; ctx.strokeStyle = INK;
    if (by < this.groundY - u) {
      ctx.fillStyle = 'rgb(141,110,99)';
      ctx.fillRect(bx - u * 2, by, u * 4, this.groundY - by); ctx.strokeRect(bx - u * 2, by, u * 4, this.groundY - by);
      ctx.fillRect(bx - u * 7, by, u * 14, u * 2); ctx.strokeRect(bx - u * 7, by, u * 14, u * 2);
    }
    ctx.fillStyle = 'rgb(93,64,55)';
    ctx.beginPath(); ctx.ellipse(bx, rimY, bw / 2, u * 2.2, 0, 0, Math.PI * 2); ctx.fill();
    const shown = Math.min(this.baskets, 5);
    for (let i = 0; i < shown; i++) {
      const ox = (i - (shown - 1) / 2) * this.lr * 1.6;
      drawImageAt(img.lemon, bx + ox, rimY + this.lr * 0.3 - (i % 2 === 0 ? 0 : this.lr * 0.5), this.lr * 0.9 * 2.4, i * 37);
    }
  },

  drawBasketFront() {
    const u = this.u, { bx, by, bw, bh } = this, rimY = by - bh, o = this.outline;
    ctx.save();
    ctx.beginPath();
    ctx.moveTo(bx - bw / 2, rimY); ctx.lineTo(bx + bw / 2, rimY); ctx.lineTo(bx + bw * 0.36, by); ctx.lineTo(bx - bw * 0.36, by); ctx.closePath();
    ctx.fillStyle = 'rgb(188,140,80)'; ctx.fill();
    ctx.save();
    ctx.clip();
    ctx.strokeStyle = 'rgb(141,98,47)'; ctx.lineWidth = o * 0.8;
    ctx.beginPath();
    for (let y = rimY + u * 2; y < by; y += u * 2.2) { ctx.moveTo(bx - bw, y); ctx.lineTo(bx + bw, y); }
    for (let x = bx - bw; x < bx + bw; x += u * 3) { ctx.moveTo(x, rimY); ctx.lineTo(x - u * 2, by); }
    ctx.stroke();
    ctx.restore();
    ctx.beginPath();
    ctx.moveTo(bx - bw / 2, rimY); ctx.lineTo(bx + bw / 2, rimY); ctx.lineTo(bx + bw * 0.36, by); ctx.lineTo(bx - bw * 0.36, by); ctx.closePath();
    ctx.lineWidth = o; ctx.strokeStyle = INK; ctx.stroke();
    ctx.fillStyle = 'rgb(161,110,60)';
    roundRect(bx - bw / 2 - u, rimY - u * 1.1, bw + u * 2, u * 2.7, u); ctx.fill(); ctx.stroke();
    ctx.restore();
  },

  /** Sprite con la base centrata in (cx, bottom). */
  sprite(name, cx, bottom, sx, sy, tint) {
    const im = img[name], k = this.k;
    const w = im.width * k * sx, h = im.height * k * sy;
    ctx.drawImage(im, cx - w / 2, bottom - h, w, h);
    if (tint) {
      ctx.save();
      ctx.globalAlpha *= tint[1];
      ctx.drawImage(tinted(name, tint[0]), cx - w / 2, bottom - h, w, h);
      ctx.restore();
    }
  },

  drawSimon() {
    const u = this.u, sx = this.sx, gy = this.groundY;
    if (this.simonGone) {
      this.sprite('simon_death', sx + u * 8, gy + u * 1.5, 1, 1);
      ctx.fillStyle = 'rgba(220,220,220,0.47)';
      ctx.beginPath(); ctx.arc(sx - u * 2, gy - u * 8 - (this.time % 1) * u * 8, u * 3, 0, Math.PI * 2); ctx.fill();
      ctx.beginPath(); ctx.arc(sx + u * 14, gy - u * 10 - ((this.time + 0.5) % 1) * u * 8, u * 3.5, 0, Math.PI * 2); ctx.fill();
      return;
    }
    const sour = clamp(this.chompT / 0.7, 0, 1);
    const exploding = this.phase === 'EXPLODING';
    this.tint = exploding && Math.floor(this.explodeT * 10) % 2 === 0 ? ['rgb(255,60,60)', 0.45]
      : sour > 0 ? ['rgb(120,220,90)', 0.4 * sour] : null;
    ctx.save();
    if (exploding) { const j = this.explodeT / EXPLODE_DELAY * u * 1.5; ctx.translate((rnd() - 0.5) * j, (rnd() - 0.5) * j); }
    else if (sour > 0) ctx.translate(Math.sin(this.time * 60) * u * 0.6 * sour, 0);
    if (exploding) {
      const sw = this.swell, sy = 1 + (sw - 1) * 0.45;
      this.sprite('simon_front', sx, gy, this.fatX * sw, sy, this.tint);
      this.drawBelly(this.fatX * sw, sy, this.fat + (sw - 1) * 3);
    } else if (this.poseBlend < 1) {
      ctx.globalAlpha = 1 - this.poseBlend; this.drawPose(this.prevPose);
      ctx.globalAlpha = this.poseBlend; this.drawPose(this.pose);
      ctx.globalAlpha = 1;
    } else this.drawPose(this.pose);
    ctx.restore();
    if (this.aiming && this.phase === 'PLAYING') { const [hx, hy] = this.handPos(); drawImageAt(img.lemon, hx, hy, this.lr * 2.4, 0); }
    if (sour > 0 || this.eaten >= MAX_EATEN) {
      const dy = (this.time * 2 % 1) * u * 4, x = sx + this.charH * 0.12 * this.fatX;
      ctx.fillStyle = 'rgb(129,212,250)'; ctx.lineWidth = this.outline; ctx.strokeStyle = INK;
      ctx.beginPath(); ctx.arc(x, this.headY - u * 2 + dy, u, 0, Math.PI * 2); ctx.fill(); ctx.stroke();
    }
  },

  drawPose(p) {
    const u = this.u, sx = this.sx, gy = this.groundY, t = this.tint;
    const breathe = 1 + 0.012 * Math.sin(this.time * 2.4);
    if (p === 'FRONT') {
      const bump = this.gasT < 0.5 ? Math.sin(this.gasT * 30) * 0.05 * (1 - this.gasT / 0.5) : 0;
      const sy = breathe * (1 - bump);
      this.sprite('simon_front', sx, gy, this.fatX * (1 + bump), sy, t);
      this.drawBelly(this.fatX * (1 + bump), sy, this.fat);
    } else if (p === 'VICTORY') {
      const k0 = clamp((0.6 - this.celebrateT) / 0.6, 0, 1);
      this.sprite('simon_victory', sx, gy - Math.sin(k0 * Math.PI) * u * 3, this.fatX, 1, t);
    } else if (p === 'THROW') {
      this.sprite('simon_throw', sx + img.simon_throw.width * this.k * 0.18, gy, this.fatX, 1, t);
    } else if (p === 'RUN') {
      this.drawRunCycle();
    } else if (p === 'PICKUP') {
      ctx.save();
      if (this.facing < 0) { ctx.translate(sx, 0); ctx.scale(-1, 1); ctx.translate(-sx, 0); }
      this.sprite('simon_pickup', sx, gy, this.fatX, 1, t);
      ctx.restore();
    }
  },

  /** Ciclo di corsa: piede a terra e passo in volo; di profilo in partenza e frenata. */
  drawRunCycle() {
    const u = this.u, sx = this.sx, gy = this.groundY, t = this.tint;
    const speed = this.curSpeed / (WALK_SPEED * u);
    const phase = (this.stepDist / this.strideLen) % 2, inStep = phase % 1;
    ctx.save();
    ctx.translate(sx, gy); ctx.rotate(this.facing * 5 * speed * Math.PI / 180); ctx.translate(-sx, -gy);
    if (this.facing < 0) { ctx.translate(sx, 0); ctx.scale(-1, 1); ctx.translate(-sx, 0); }
    if (speed < 0.3) {
      this.sprite('simon_side', sx, gy - Math.abs(Math.sin(inStep * Math.PI)) * u * 0.8, this.fatX, 1, t);
    } else if (phase < 1) {
      const sq2 = Math.sin(inStep * Math.PI) * 0.035;
      this.sprite('simon_run', sx, gy, this.fatX * (1 + sq2), 1 - sq2, t);
    } else {
      this.sprite('simon_jump', sx + img.simon_jump.width * this.k * 0.05, gy - Math.sin(inStep * Math.PI) * u * 3, this.fatX, 1, t);
    }
    ctx.restore();
  },

  /** Pancia a righe da marinaio che cresce con i limoni mangiati. */
  drawBelly(scaleX, scaleY, amount) {
    if (amount < 0.15) return;
    const a = Math.min(amount, 5), sx = this.sx;
    const w = img.simon_front.width * this.k * scaleX * (0.3 + 0.12 * a);
    const h = this.charH * scaleY * (0.09 + 0.03 * a);
    const cy = this.groundY - this.charH * scaleY * 0.535;
    ctx.save();
    ctx.beginPath(); ctx.ellipse(sx, cy, w / 2, h / 2, 0, 0, Math.PI * 2);
    ctx.save();
    ctx.clip();
    const stripe = this.charH * 0.026;
    let white = true;
    for (let y = cy - h / 2; y < cy + h / 2; y += stripe) {
      ctx.fillStyle = white ? 'rgb(245,245,250)' : 'rgb(30,50,130)';
      ctx.fillRect(sx - w / 2, y, w, stripe + 0.5);
      white = !white;
    }
    ctx.fillStyle = 'rgba(0,0,40,0.2)';
    ctx.beginPath(); ctx.ellipse(sx, cy + h * 0.4, w / 2, h * 0.4, 0, 0, Math.PI * 2); ctx.fill();
    ctx.restore();
    ctx.lineWidth = this.outline; ctx.strokeStyle = INK; ctx.stroke();
    if (a > 2.5) {
      ctx.beginPath(); ctx.ellipse(sx, cy + h / 2 - h * 0.1, w * 0.12, h * 0.12, 0, 0, Math.PI * 2);
      ctx.fillStyle = 'rgb(255,204,170)'; ctx.fill(); ctx.stroke();
    }
    ctx.restore();
  },

  drawAim() {
    const u = this.u;
    let [vx, vy] = this.launchVelocity();
    if (Math.hypot(vx, vy) < u * 30) return;
    let [x, y] = this.handPos();
    const g = u * 180, dt = 0.06;
    ctx.lineWidth = this.outline; ctx.strokeStyle = INK;
    for (let i = 0; i < 16; i++) {
      vy += g * dt; x += vx * dt; y += vy * dt;
      if (y > this.groundY) break;
      ctx.globalAlpha = (255 - i * 14) / 255;
      ctx.fillStyle = 'white';
      ctx.beginPath(); ctx.arc(x, y, u * (1.1 - i * 0.04), 0, Math.PI * 2); ctx.fill(); ctx.stroke();
    }
    ctx.globalAlpha = 1;
  },

  drawParticles() {
    for (const p of this.particles) {
      const a = clamp(p.life / p.max, 0, 1);
      if (p.kind === 1) drawImageAt(img.lemon_half, p.x, p.y, p.size * 2.6, p.rot, a);
      else if (p.kind === 2) drawImageAt(img.fx_star, p.x, p.y, p.size * 2 * (1.6 - a), p.rot * 0.2, a);
      else if (p.kind === 3) {
        ctx.fillStyle = rgb(p.color[0], p.color[1], p.color[2], a * 0.7);
        ctx.beginPath(); ctx.arc(p.x, p.y, p.size * (1 + (1 - a) * 1.8), 0, Math.PI * 2); ctx.fill();
      } else {
        ctx.fillStyle = rgb(p.color[0], p.color[1], p.color[2], a);
        ctx.beginPath(); ctx.arc(p.x, p.y, p.size, 0, Math.PI * 2); ctx.fill();
      }
    }
  },

  drawPows() {
    const u = this.u;
    for (const p of this.pows) {
      const life = p.big ? 1.4 : 0.9;
      const scale = easeOutBack(Math.min(1, p.t / 0.12));
      const alpha = p.t > life - 0.25 ? clamp((life - p.t) / 0.25, 0, 1) : 1;
      const size = u * (p.big ? 12 : p.text.startsWith('+') ? 4.5 : 6) * scale;
      if (size > 0.5) outlinedText(p.text, p.x, p.y - p.t * u * 6, size, p.color, alpha);
    }
  },

  drawBubble(text) {
    const u = this.u, size = u * 4.2;
    ctx.font = `bold ${size}px ${FONT}`;
    const lw = ctx.measureText(text).width;
    const bw = lw + u * 5, bh = size * 1.2 + u * 3;
    const left = clamp(this.sx + this.headR * 1.2, u, W - bw - u);
    const top = clamp(this.headY - this.headR - bh, u * 14, H - bh - u);
    ctx.save();
    ctx.fillStyle = 'white'; ctx.strokeStyle = INK; ctx.lineWidth = this.outline;
    ctx.beginPath();
    ctx.moveTo(left + u * 2, top + bh - this.outline);
    ctx.lineTo(this.sx + this.headR * 0.7, this.headY - this.headR * 0.5);
    ctx.lineTo(left + u * 6, top + bh - this.outline);
    ctx.closePath(); ctx.fill(); ctx.stroke();
    roundRect(left, top, bw, bh, u * 3); ctx.fill(); ctx.stroke();
    ctx.fillRect(left + u * 2.1, top + bh - this.outline * 2.2, u * 3.8, this.outline * 2);
    ctx.fillStyle = INK; ctx.textAlign = 'center';
    ctx.fillText(text, left + bw / 2, top + u * 1.5 + size * 0.95);
    ctx.restore();
  },

  drawHud() {
    const u = this.u;
    drawImageAt(img.lemon, u * 7, u * 7, u * 3.5 * 2.4, -15);
    outlinedText('x ' + this.baskets, u * 13, u * 10, u * 7, 'rgb(255,235,59)', 1, 'left');
    const left = W / 2 - u * 22, right = W / 2 + u * 22;
    const frac = clamp(1 - this.elapsed / GAME_TIME, 0, 1);
    ctx.save();
    ctx.lineWidth = this.outline; ctx.strokeStyle = INK;
    ctx.fillStyle = 'white'; roundRect(left, u * 3, right - left, u * 4, u * 2); ctx.fill();
    if (frac > 0.02) {
      ctx.fillStyle = frac > 0.5 ? 'rgb(118,255,3)' : frac > 0.2 ? 'rgb(255,214,0)' : 'rgb(255,82,82)';
      roundRect(left, u * 3, (right - left) * frac, u * 4, u * 2); ctx.fill();
    }
    roundRect(left, u * 3, right - left, u * 4, u * 2); ctx.stroke();
    ctx.restore();
    outlinedText(Math.max(0, Math.floor(GAME_TIME - this.elapsed + 0.999)) + ' s', W / 2, u * 13, u * 5, 'white');
    outlinedText('Mangiati', W - u * 3, u * 6, u * 3.6, 'white', 1, 'right');
    for (let i = 0; i < MAX_EATEN; i++) {
      const x = W - u * 6 - (MAX_EATEN - 1 - i) * u * 8, y = u * 12;
      drawImageAt(img.lemon, x, y, u * 2.6 * 2.4, 0, i < this.eaten ? 1 : 0.35);
      if (i < this.eaten) {
        ctx.save(); ctx.strokeStyle = 'rgb(229,57,53)'; ctx.lineWidth = this.outline * 1.5; ctx.lineCap = 'round';
        ctx.beginPath(); ctx.moveTo(x - u * 3, y - u * 3); ctx.lineTo(x + u * 3, y + u * 3); ctx.moveTo(x - u * 3, y + u * 3); ctx.lineTo(x + u * 3, y - u * 3); ctx.stroke();
        ctx.restore();
      }
    }
    if (this.eaten >= MAX_EATEN && this.phase === 'PLAYING' && Math.floor(this.time * 3) % 2 === 0) {
      outlinedText('ATTENTO! Ancora uno e Simon scoppia!', W / 2, u * 21, u * 4.5, 'rgb(255,82,82)');
    }
  },

  panel(x, y, w, h) {
    const u = this.u;
    ctx.save();
    ctx.fillStyle = 'rgba(51,105,30,0.88)';
    roundRect(x, y, w, h, u * 5); ctx.fill();
    ctx.lineWidth = this.outline * 1.5; ctx.strokeStyle = INK; ctx.stroke();
    ctx.restore();
  },

  drawReady() {
    const u = this.u, x = W * 0.3, y = H * 0.06, w = W * 0.67, h = H * 0.88, cx = x + w / 2;
    this.panel(x, y, w, h);
    heroTitle('SIMON LEMON', cx, y + u * 19, w * 0.9);
    ['Lancia i limoni nel cesto: hai 60 secondi!',
      'Trascina il dito all\'indietro come una fionda e rilascia.',
      'Limone fuori? Simon corre a prenderlo e lo mangia!',
      'Simon ingrassa: al quarto limone ESPLODE!'].forEach((l, i) => outlinedText(l, cx, y + u * (34 + i * 7), u * 3.8, 'white'));
    outlinedText('Record: ' + store.get('record', 0) + ' limoni', cx, y + u * 66, u * 4.2, 'rgb(255,235,59)');
    if (this.phaseT > 0.4) outlinedText('Tocca per iniziare', cx, y + h - u * 6, u * 6 * (1 + 0.05 * Math.sin(this.time * 5)), 'white');
  },

  drawOver() {
    const u = this.u, x = W * 0.3, y = H * 0.1, w = W * 0.67, h = H * 0.8, cx = x + w / 2;
    this.panel(x, y, w, h);
    outlinedText(this.exploded ? "SIMON E' ESPLOSO!" : 'TEMPO SCADUTO!', cx, y + u * 14, u * 8.5, this.exploded ? 'rgb(255,82,82)' : 'rgb(255,235,59)');
    drawImageAt(img.lemon, cx - u * 18, y + u * 27, u * 12, -15);
    outlinedText(this.baskets + ' nel cesto', cx - u * 10, y + u * 31, u * 9, 'rgb(255,235,59)', 1, 'left');
    const acc = this.thrown > 0 ? Math.floor(this.baskets * 100 / this.thrown) : 0;
    outlinedText(`Lanci: ${this.thrown}   Precisione: ${acc}%   Perfetti: ${this.swishes}`, cx, y + u * 43, u * 4, 'white');
    outlinedText('Limoni mangiati da Simon: ' + this.eaten, cx, y + u * 50, u * 4, 'white');
    if (this.newRecord) outlinedText('NUOVO RECORD!', cx, y + u * 61, u * 7, 'rgb(118,255,3)');
    else outlinedText('Record: ' + store.get('record', 0), cx, y + u * 61, u * 4.5, 'rgb(118,255,3)');
    if (this.phaseT > 1.5) outlinedText('Tocca per continuare', cx, y + h - u * 5, u * 5.5, 'white');
  }
};

/** In verticale il gioco chiede di ruotare il telefono. */
function drawRotateHint(t) {
  ctx.fillStyle = 'rgb(51,105,30)';
  ctx.fillRect(0, 0, W, H);
  const u = Math.min(W, H) / 100;
  const cx = W / 2, cy = H * 0.42;
  ctx.save();
  ctx.translate(cx, cy);
  ctx.rotate(-Math.PI / 2 * clamp((Math.sin(t * 2) + 1) / 2 * 1.3, 0, 1));
  ctx.fillStyle = 'rgb(255,235,59)'; ctx.strokeStyle = INK; ctx.lineWidth = u * 1.2;
  roundRect(-u * 14, -u * 24, u * 28, u * 48, u * 4); ctx.fill(); ctx.stroke();
  ctx.restore();
  outlinedText('Ruota il telefono', cx, H * 0.72, u * 8, 'white');
  outlinedText('in orizzontale per giocare', cx, H * 0.72 + u * 10, u * 6, 'white');
  game.menuRect = { x: W / 2 - u * 20, y: H * 0.85, w: u * 40, h: u * 12 };
  cartoonButton('Menu', W / 2, H * 0.85 + u * 6, u * 40, u * 12, 'rgb(85,139,47)', pressedBtn === 'gmenu');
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
  if (img.simon_front) game.onResize();
}

// ======================================================================= input
function point(e) { const r = cv.getBoundingClientRect(); return [e.clientX - r.left, e.clientY - r.top]; }
let activePointer = null;
cv.addEventListener('pointerdown', e => {
  e.preventDefault();
  if (activePointer !== null) return;
  activePointer = e.pointerId;
  try { cv.setPointerCapture(e.pointerId); } catch (err) { /* non supportato */ }
  Snd.unlock(); Voice.unlock();
  const [x, y] = point(e);
  if (screen === 'splash') splash.down(x, y);
  else if (screen === 'menu') menu.down(x, y);
  else if (screen === 'game') {
    if (H > W) { pressedBtn = hit(game.menuRect, x, y) ? 'gmenu' : null; }
    else game.down(x, y);
  }
});
cv.addEventListener('pointermove', e => {
  if (e.pointerId !== activePointer) return;
  const [x, y] = point(e);
  if (screen === 'game' && W > H) game.move(x, y);
});
function pointerEnd(e) {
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
cv.addEventListener('pointercancel', e => { if (e.pointerId === activePointer) { activePointer = null; game.aiming = false; pressedBtn = null; } });
window.addEventListener('resize', resize);
window.addEventListener('orientationchange', () => setTimeout(resize, 200));
document.addEventListener('visibilitychange', () => {
  if (document.hidden) Snd.setMusic(false);
  if (document.hidden && Snd.ctx) Snd.ctx.suspend();
  else if (!document.hidden && Snd.ctx && Snd.unlocked) Snd.ctx.resume();
});

// ======================================================================= avvio
(async function start() {
  resize();
  await loadImages();
  Snd.init();
  Voice.init();
  resize();
  document.getElementById('loading').remove();
  screen = 'splash'; screenT = 0;
  requestAnimationFrame(frame);
  if ('serviceWorker' in navigator && location.protocol === 'https:') {
    navigator.serviceWorker.register('sw.js').catch(() => { /* senza offline */ });
  }
})();
