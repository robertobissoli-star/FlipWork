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

const BOOK_URL = 'https://amzn.eu/d/0jldOF6u';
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

// ======================================================================= immagini (poliziotto)
const IMG_NAMES = ['cop_front', 'cop_side', 'cop_run', 'cop_jump', 'cop_shoot', 'cop_pickup', 'cop_victory'];
const img = {};
function loadImages() {
  return Promise.all(IMG_NAMES.map(n => new Promise(res => {
    const i = new Image();
    i.onload = () => { img[n] = i; res(); };
    i.onerror = () => res();
    i.src = `img/${n}.png`;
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

// ======================================================================= personaggi disegnati
/** Arto da (x,y) con angolo e lunghezza; stripes = colore delle righe (pigiama). */
function limb(x, y, ang, len, wid, fill, stripes, lw) {
  ctx.save();
  ctx.translate(x, y); ctx.rotate(ang);
  roundRect(-wid / 2, 0, wid, len, wid / 2);
  ctx.fillStyle = fill; ctx.fill();
  if (stripes) {
    ctx.save(); ctx.clip();
    ctx.fillStyle = stripes;
    for (let s = wid * 0.4; s < len; s += wid * 0.8) ctx.fillRect(-wid, s, wid * 2, wid * 0.4);
    ctx.restore();
  }
  ctx.lineWidth = lw; ctx.strokeStyle = INK; ctx.stroke();
  ctx.restore();
}

/**
 * Poliziotta: capelli corti e dritti (caschetto con frangia), berretto, divisa.
 * pose: 'stand' | 'shoot' | 'run'. h: altezza totale. Guarda verso destra.
 */
function drawCopWoman(x, gy, h, pose, phase, lw, flash) {
  const navy = 'rgb(30,45,100)', shirt = 'rgb(120,172,228)', skin = 'rgb(255,204,170)', hair = 'rgb(66,39,24)';
  const hipY = gy - h * 0.47, shY = gy - h * 0.76;
  const bob = pose === 'run' ? Math.abs(Math.sin(phase)) * h * 0.02 : 0;
  ctx.save();
  ctx.translate(0, -bob);
  // gambe e scarpe
  const sw = pose === 'run' ? Math.sin(phase) * 0.55 : 0.08;
  limb(x - h * 0.03, hipY, sw, h * 0.43, h * 0.085, navy, null, lw);
  limb(x + h * 0.03, hipY, -sw, h * 0.43, h * 0.085, navy, null, lw);
  for (const [lx, a] of [[x - h * 0.03, sw], [x + h * 0.03, -sw]]) {
    const fx = lx - Math.sin(a) * h * 0.43, fy = hipY + Math.cos(a) * h * 0.43;
    ctx.beginPath(); ctx.ellipse(fx + h * 0.025, fy + h * 0.01, h * 0.055, h * 0.028, 0, 0, Math.PI * 2);
    ctx.fillStyle = 'rgb(20,20,24)'; ctx.fill(); ctx.lineWidth = lw; ctx.strokeStyle = INK; ctx.stroke();
  }
  // braccio dietro
  if (pose !== 'shoot') limb(x - h * 0.08, shY + h * 0.03, 0.25 + (pose === 'run' ? -Math.sin(phase) * 0.6 : 0), h * 0.28, h * 0.065, shirt, null, lw);
  // busto
  roundRect(x - h * 0.11, shY, h * 0.22, hipY - shY + h * 0.03, h * 0.06);
  ctx.fillStyle = shirt; ctx.fill(); ctx.lineWidth = lw; ctx.strokeStyle = INK; ctx.stroke();
  // cintura, cravatta, distintivo
  ctx.fillStyle = 'rgb(20,20,24)'; ctx.fillRect(x - h * 0.11, hipY - h * 0.025, h * 0.22, h * 0.04);
  ctx.fillStyle = 'rgb(255,202,40)'; ctx.fillRect(x - h * 0.02, hipY - h * 0.022, h * 0.04, h * 0.034);
  ctx.beginPath(); ctx.moveTo(x, shY + h * 0.01); ctx.lineTo(x - h * 0.02, shY + h * 0.04); ctx.lineTo(x, shY + h * 0.16); ctx.lineTo(x + h * 0.02, shY + h * 0.04); ctx.closePath();
  ctx.fillStyle = navy; ctx.fill(); ctx.stroke();
  star(x + h * 0.06, shY + h * 0.07, h * 0.03, 'rgb(255,202,40)', lw * 0.6);
  // braccio davanti: in sparo braccio teso con la pistola
  if (pose === 'shoot') {
    limb(x + h * 0.02, shY + h * 0.04, -Math.PI / 2 + 0.05, h * 0.32, h * 0.065, shirt, null, lw);
    const gx = x + h * 0.34, gyy = shY + h * 0.05;
    circle(gx, gyy, h * 0.035, skin, INK, lw);
    ctx.fillStyle = 'rgb(45,45,52)'; ctx.lineWidth = lw; ctx.strokeStyle = INK;
    roundRect(gx - h * 0.01, gyy - h * 0.045, h * 0.12, h * 0.04, h * 0.01); ctx.fill(); ctx.stroke();
    roundRect(gx - h * 0.005, gyy - h * 0.01, h * 0.035, h * 0.06, h * 0.01); ctx.fill(); ctx.stroke();
    if (flash) star(gx + h * 0.15, gyy - h * 0.025, h * 0.05, 'rgb(255,235,59)', lw * 0.5);
  } else {
    limb(x + h * 0.08, shY + h * 0.03, -0.2 + (pose === 'run' ? Math.sin(phase) * 0.6 : 0), h * 0.28, h * 0.065, shirt, null, lw);
  }
  // collo e testa
  ctx.fillStyle = skin; ctx.fillRect(x - h * 0.025, shY - h * 0.05, h * 0.05, h * 0.06);
  const hy = gy - h * 0.87, hr = h * 0.1;
  // capelli dietro: caschetto dritto fino alla mascella
  ctx.beginPath();
  ctx.moveTo(x - hr * 1.12, hy - hr * 0.2); ctx.lineTo(x - hr * 1.12, hy + hr * 0.75);
  ctx.lineTo(x + hr * 1.12, hy + hr * 0.75); ctx.lineTo(x + hr * 1.12, hy - hr * 0.2);
  ctx.arc(x, hy - hr * 0.2, hr * 1.12, 0, Math.PI, true); ctx.closePath();
  ctx.fillStyle = hair; ctx.fill(); ctx.lineWidth = lw; ctx.strokeStyle = INK; ctx.stroke();
  circle(x, hy, hr, skin, INK, lw);
  // frangia dritta
  ctx.beginPath();
  ctx.moveTo(x - hr * 1.0, hy - hr * 0.25); ctx.lineTo(x + hr * 1.0, hy - hr * 0.25);
  ctx.arc(x, hy - hr * 0.25, hr * 1.0, 0, Math.PI, true); ctx.closePath();
  ctx.fillStyle = hair; ctx.fill(); ctx.stroke();
  // ciocche laterali dritte
  ctx.fillRect(x - hr * 1.1, hy - hr * 0.25, hr * 0.28, hr * 0.95);
  ctx.fillRect(x + hr * 0.82, hy - hr * 0.25, hr * 0.28, hr * 0.95);
  // viso
  for (const s of [-1, 1]) {
    circle(x + s * hr * 0.38, hy + hr * 0.1, hr * 0.12, INK);
    circle(x + s * hr * 0.35, hy + hr * 0.06, hr * 0.04, 'white');
    ctx.beginPath(); ctx.moveTo(x + s * hr * 0.25, hy - hr * 0.08); ctx.lineTo(x + s * hr * 0.55, hy - hr * 0.12);
    ctx.lineWidth = lw * 0.8; ctx.strokeStyle = INK; ctx.stroke();
    circle(x + s * hr * 0.6, hy + hr * 0.38, hr * 0.13, 'rgba(255,128,128,0.45)');
    circle(x + s * hr * 1.0, hy + hr * 0.38, hr * 0.07, 'rgb(255,202,40)', INK, lw * 0.5);
  }
  ctx.beginPath(); ctx.arc(x, hy + hr * 0.38, hr * 0.32, 0.15 * Math.PI, 0.85 * Math.PI); ctx.lineWidth = lw; ctx.strokeStyle = 'rgb(183,28,28)'; ctx.stroke();
  // berretto
  ctx.strokeStyle = INK;
  ctx.beginPath();
  ctx.moveTo(x - hr * 1.05, hy - hr * 0.55); ctx.lineTo(x - hr * 1.25, hy - hr * 1.2);
  ctx.quadraticCurveTo(x, hy - hr * 1.55, x + hr * 1.25, hy - hr * 1.2); ctx.lineTo(x + hr * 1.05, hy - hr * 0.55); ctx.closePath();
  ctx.fillStyle = navy; ctx.fill(); ctx.lineWidth = lw; ctx.stroke();
  ctx.beginPath(); ctx.ellipse(x + hr * 0.15, hy - hr * 0.5, hr * 1.15, hr * 0.22, 0, 0, Math.PI);
  ctx.fillStyle = 'rgb(20,20,26)'; ctx.fill(); ctx.stroke();
  circle(x, hy - hr * 0.95, hr * 0.2, 'rgb(255,202,40)', INK, lw * 0.6);
  ctx.restore();
}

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

/** Ladro in pigiama a righe con mascherina, berretto e sacco di banconote sulle spalle. */
function drawThief(t, lw) {
  const h = t.h, x = t.x, gy = t.y;
  const hipY = gy - h * 0.46, shY = gy - h * 0.74;
  const run = t.state === 'run', ph = t.phase;
  const white = 'rgb(245,245,245)', black = 'rgb(30,30,36)';
  ctx.save();
  if (t.state === 'down') {
    const k = clamp(t.downT / 0.35, 0, 1);              // cade all'indietro
    ctx.translate(x, gy); ctx.rotate(-k * Math.PI / 2 * 0.95); ctx.translate(-x, -gy);
  }
  ctx.translate(0, -(run ? Math.abs(Math.sin(ph)) * h * 0.03 : 0));
  const sw = run ? Math.sin(ph) * 0.7 : 0.1;
  if (t.hasSack) drawSack(x - h * 0.2, shY + h * 0.02, h * 0.2, lw, t.gold);
  // gambe a righe
  limb(x - h * 0.03, hipY, sw, h * 0.42, h * 0.09, white, black, lw);
  limb(x + h * 0.03, hipY, -sw, h * 0.42, h * 0.09, white, black, lw);
  for (const [lx, a] of [[x - h * 0.03, sw], [x + h * 0.03, -sw]]) {
    const fx = lx - Math.sin(a) * h * 0.42, fy = hipY + Math.cos(a) * h * 0.42;
    ctx.beginPath(); ctx.ellipse(fx + h * 0.03, fy + h * 0.01, h * 0.06, h * 0.03, 0, 0, Math.PI * 2);
    ctx.fillStyle = 'rgb(93,64,55)'; ctx.fill(); ctx.lineWidth = lw; ctx.strokeStyle = INK; ctx.stroke();
  }
  // busto a righe
  roundRect(x - h * 0.12, shY, h * 0.24, hipY - shY + h * 0.03, h * 0.07);
  ctx.fillStyle = white; ctx.fill();
  ctx.save(); ctx.clip(); ctx.fillStyle = black;
  for (let y = shY + h * 0.03; y < hipY + h * 0.05; y += h * 0.07) ctx.fillRect(x - h * 0.2, y, h * 0.4, h * 0.035);
  ctx.restore();
  ctx.lineWidth = lw; ctx.strokeStyle = INK; ctx.stroke();
  // braccia: una regge il sacco, l'altra oscilla
  limb(x - h * 0.08, shY + h * 0.03, 2.4, h * 0.22, h * 0.07, white, black, lw);
  limb(x + h * 0.08, shY + h * 0.03, run ? -0.5 + Math.sin(ph) * 0.7 : -0.3, h * 0.26, h * 0.07, white, black, lw);
  // testa
  const hy = gy - h * 0.85, hr = h * 0.1;
  circle(x, hy, hr, 'rgb(255,204,170)', INK, lw);
  ctx.fillStyle = 'rgba(80,60,60,0.5)';                 // barba non fatta
  for (let i = 0; i < 9; i++) ctx.fillRect(x - hr * 0.4 + (i % 3) * hr * 0.35, hy + hr * 0.35 + Math.floor(i / 3) * hr * 0.16, hr * 0.06, hr * 0.06);
  roundRect(x - hr * 1.0, hy - hr * 0.25, hr * 2.0, hr * 0.42, hr * 0.2);   // mascherina
  ctx.fillStyle = 'rgb(20,20,26)'; ctx.fill();
  if (t.state === 'down') {
    ctx.strokeStyle = 'white'; ctx.lineWidth = lw * 0.8;
    for (const s of [-1, 1]) {
      const ex = x + s * hr * 0.45;
      ctx.beginPath(); ctx.moveTo(ex - hr * 0.12, hy - hr * 0.12); ctx.lineTo(ex + hr * 0.12, hy + hr * 0.1);
      ctx.moveTo(ex - hr * 0.12, hy + hr * 0.1); ctx.lineTo(ex + hr * 0.12, hy - hr * 0.12); ctx.stroke();
    }
  } else {
    for (const s of [-1, 1]) { circle(x + s * hr * 0.42, hy - hr * 0.04, hr * 0.16, 'white'); circle(x + s * hr * 0.42 + hr * 0.06, hy - hr * 0.04, hr * 0.07, INK); }
  }
  circle(x + hr * 0.15, hy + hr * 0.3, hr * 0.17, 'rgb(240,170,140)', INK, lw * 0.7);   // naso
  ctx.beginPath();
  if (t.state === 'down') ctx.arc(x + hr * 0.05, hy + hr * 0.75, hr * 0.2, 1.15 * Math.PI, 1.85 * Math.PI);
  else ctx.arc(x + hr * 0.05, hy + hr * 0.45, hr * 0.2, 0.1 * Math.PI, 0.9 * Math.PI);
  ctx.lineWidth = lw * 0.8; ctx.strokeStyle = INK; ctx.stroke();
  // berretto di lana
  ctx.beginPath(); ctx.arc(x, hy - hr * 0.2, hr * 1.02, Math.PI, 0); ctx.closePath();
  ctx.fillStyle = 'rgb(33,33,33)'; ctx.fill(); ctx.lineWidth = lw; ctx.stroke();
  roundRect(x - hr * 1.08, hy - hr * 0.42, hr * 2.16, hr * 0.3, hr * 0.12);
  ctx.fillStyle = 'rgb(66,66,66)'; ctx.fill(); ctx.stroke();
  ctx.restore();
}

// ======================================================================= schermate
let screen = 'loading', screenT = 0, pressedBtn = null;

/** Locandina in stile anni '70: i due agenti in posa d'azione, schiena contro schiena. */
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
  const lw = Math.max(2, h * 0.008), gy = top + h * 0.97, ch = h * 0.78;
  const shoot = img.cop_shoot;
  if (shoot) {
    const k = ch / img.cop_front.height, sw = shoot.width * k, sh = shoot.height * k;
    ctx.drawImage(shoot, cx - sw * 0.24, gy - sh, sw, sh);
  }
  ctx.save(); ctx.translate(cx - w * 0.2, 0); ctx.scale(-1, 1);
  drawCopWoman(0, gy, ch * 0.95, 'shoot', 0, lw, false);
  ctx.restore();
  for (let i = 0; i < 6; i++) star(cx - w / 2 + w * (0.1 + 0.16 * i), top + h * (0.1 + 0.05 * Math.sin(t * 2 + i)), w * 0.018, 'rgba(255,255,255,0.85)');
  ctx.restore();
  ctx.lineWidth = Math.max(3, w * 0.012); ctx.strokeStyle = 'white'; ctx.stroke();
  ctx.lineWidth = Math.max(2, w * 0.005); ctx.strokeStyle = INK; ctx.stroke();
  ctx.restore();
}

const splash = {
  buyRect: null, bought: false,
  draw(t) {
    ctx.fillStyle = 'rgb(26,20,40)'; ctx.fillRect(0, 0, W, H);
    if (W > H) {
      const ph = H * 0.86, pw = Math.min(W * 0.52, ph * 1.25);
      drawPoster(W * 0.29, H * 0.07, pw, ph, t);
      const cx = W * 0.77;
      heroTitle('POLIZIESCO', cx, H * 0.27, W * 0.42);
      heroTitle('G.S.O.', cx, H * 0.5, W * 0.26);
      this.buyRect = cartoonButton('Compra il libro', cx, H * 0.7, W * 0.38 * (1 + 0.03 * Math.sin(t * 4)), H * 0.14, 'rgb(30,136,229)', pressedBtn === 'buy', 'book');
      outlinedText('Tocca per entrare', cx, H * 0.9, H * 0.055, 'white');
    } else {
      const pw = W * 0.92, ph = Math.min(H * 0.48, pw * 1.15);
      drawPoster(W / 2, H * 0.04, pw, ph, t);
      const ty = H * 0.04 + ph;
      heroTitle('POLIZIESCO', W / 2, ty + H * 0.1, W * 0.9);
      heroTitle('G.S.O.', W / 2, ty + H * 0.2, W * 0.5);
      this.buyRect = cartoonButton('Compra il libro', W / 2, H * 0.86, W * 0.78 * (1 + 0.03 * Math.sin(t * 4)), W * 0.15, 'rgb(30,136,229)', pressedBtn === 'buy', 'book');
      outlinedText('Tocca per entrare', W / 2, H * 0.965, W * 0.05, 'white');
    }
  },
  update() { if (!this.bought && screenT > 6) goMenu(); },
  down(x, y) { pressedBtn = hit(this.buyRect, x, y) ? 'buy' : null; },
  up(x, y) {
    if (pressedBtn === 'buy' && hit(this.buyRect, x, y)) { this.bought = true; openLink(BOOK_URL); }
    else if (!pressedBtn) goMenu();
    pressedBtn = null;
  }
};

const menu = {
  rects: {},
  draw(t) {
    const g = ctx.createLinearGradient(0, 0, 0, H);
    g.addColorStop(0, 'rgb(74,20,140)'); g.addColorStop(0.6, 'rgb(216,27,96)'); g.addColorStop(1, 'rgb(255,145,0)');
    ctx.fillStyle = g; ctx.fillRect(0, 0, W, H);
    const landscape = W > H, u = Math.min(W, H) / 100, lw = Math.max(2, u * 0.5);
    const colX = landscape ? W * 0.64 : W / 2;
    const bw = landscape ? W * 0.5 : W * 0.84;
    const bh = landscape ? H * 0.12 : Math.min(H * 0.075, W * 0.16);
    const v = img.cop_victory;
    if (landscape) {
      heroTitle('POLIZIESCO G.S.O.', W / 2, H * 0.19, W * 0.7);
      const ch = H * 0.55, gy = H * 0.97, k = ch / img.cop_front.height;
      drawCopWoman(W * 0.08, gy, ch * 0.95, 'stand', 0, lw, false);
      ctx.drawImage(v, W * 0.22 - v.width * k / 2, gy - v.height * k + Math.sin(t * 3) * u, v.width * k, v.height * k);
    } else {
      heroTitle('POLIZIESCO', W / 2, H * 0.09, W * 0.9);
      heroTitle('G.S.O.', W / 2, H * 0.16, W * 0.45);
      const ch = H * 0.24, gy = H * 0.45, k = ch / img.cop_front.height;
      drawCopWoman(W * 0.3, gy, ch * 0.95, 'stand', 0, lw, false);
      ctx.drawImage(v, W * 0.62 - v.width * k / 2, gy - v.height * k + Math.sin(t * 3) * u, v.width * k, v.height * k);
    }
    let y = landscape ? H * 0.4 : H * 0.53;
    const gap = landscape ? bh * 1.28 : bh * 1.35;
    this.rects.play = cartoonButton('Gioca!', colX, y, bw, bh * 1.15, 'rgb(255,193,7)', pressedBtn === 'play'); y += gap * 1.1;
    this.rects.music = cartoonButton('Musica: ' + (settings.music ? 'Si' : 'No'), colX, y, bw, bh, 'rgb(30,136,229)', pressedBtn === 'music'); y += gap;
    this.rects.voice = cartoonButton('Voce: ' + (settings.voice ? 'Si' : 'No'), colX, y, bw, bh, 'rgb(30,136,229)', pressedBtn === 'voice'); y += gap * 0.9;
    outlinedText('Record: ' + euro(store.get('record', 0)), colX, y, bh * 0.4, 'rgb(255,235,59)');
    if (!landscape) {
      outlinedText('Tocca un punto dello schermo per sparare.', colX, y + bh * 0.55, bh * 0.25, 'white');
      outlinedText('Raccogli i soldi dei ladri K.O.!', colX, y + bh * 0.93, bh * 0.25, 'white');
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
    if (b === 'voice') { settings.voice = !settings.voice; store.set('voice', settings.voice); if (settings.voice) Voice.say('Polizia!'); }
  }
};

function goMenu() { screen = 'menu'; screenT = 0; Snd.setMusic(false); }
function goGame() { screen = 'game'; screenT = 0; game.toReady(); }

// ======================================================================= gioco
const BADGES = 3, WALK_SPEED = 85, WALK_ACCEL = 260, POSE_FADE = 0.12, FIRE_COOLDOWN = 0.28, BULLET_SPEED = 420;

const game = {
  phase: 'READY', phaseT: 0, time: 0, elapsed: 0,
  money: 0, badges: BADGES, caught: 0, escaped: 0, shots: 0, newRecord: false, level: 1,
  spawnT: 1.5, fireT: 0, partnerT: 1.5, partnerFlash: 0, scroll: 0, shake: 0, lastTick: -1,
  sx: 0, sState: 'IDLE', sT: 0, facing: 1, target: null, walkSpeed: 0, curSpeed: 0, stepDist: 0, lastStep: -1,
  pose: 'FRONT', prevPose: 'FRONT', poseBlend: 1, shootT: 99, celebrateT: 0, busyMsgT: 0,
  thieves: [], bullets: [], sacks: [], particles: [], pows: [], notes: [], buildings: [], nextBuildX: 0,
  bubble: null, bubbleT: 0, u: 10, outline: 3, groundY: 0, menuRect: null,

  get charH() { return this.u * 34; },
  get k() { return this.charH / img.cop_front.height; },
  get homeX() { return W * 0.17; },
  get partnerX() { return W * 0.07; },
  get strideLen() { return this.charH * 0.34; },

  onResize() {
    this.u = H / 100;
    this.outline = Math.max(2, this.u * 0.5);
    this.groundY = H * 0.84;
    if (this.sState === 'IDLE') this.sx = this.homeX;
    this.buildings = []; this.nextBuildX = -W * 0.1;
    this.fillBuildings();
  },

  toReady() {
    this.phase = 'READY'; this.phaseT = 0;
    this.thieves = []; this.bullets = []; this.sacks = []; this.pows = []; this.notes = [];
    this.resetCop(); this.bubble = null;
  },
  startCountdown() {
    Object.assign(this, { phase: 'COUNTDOWN', phaseT: 0, lastTick: -1, money: 0, badges: BADGES, caught: 0, escaped: 0, shots: 0,
      newRecord: false, level: 1, elapsed: 0, spawnT: 1.2, partnerT: 2, thieves: [], bullets: [], sacks: [], pows: [], notes: [] });
    this.resetCop();
    Snd.play('siren');
  },
  resetCop() {
    Object.assign(this, { sx: this.homeX, sState: 'IDLE', sT: 0, facing: 1, target: null, walkSpeed: 0, curSpeed: 0,
      pose: 'FRONT', prevPose: 'FRONT', poseBlend: 1, shootT: 99, celebrateT: 0 });
  },
  startPlaying() {
    this.phase = 'PLAYING'; this.phaseT = 0;
    this.pows.push(this.pow(W / 2, H * 0.4, 'VIA!', 'rgb(255,235,59)', true));
    this.say('Fermi tutti! Polizia!', 'Fermi tutti! Polizia!');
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
    if (this.partnerFlash > 0) this.partnerFlash -= dt;
    if (this.busyMsgT > 0) this.busyMsgT -= dt;
    if (this.bubbleT > 0) { this.bubbleT -= dt; if (this.bubbleT <= 0) this.bubble = null; }
    Snd.setMusic(settings.music && (this.phase === 'READY' || this.phase === 'COUNTDOWN' || this.phase === 'PLAYING'));

    // la citta' scorre (pattuglia)
    const scroll = (this.phase === 'PLAYING' ? u * (14 + this.level * 1.5) : u * 6) * dt;
    this.scroll += scroll;
    for (const b of this.buildings) b.x -= scroll;
    this.nextBuildX -= scroll;
    this.buildings = this.buildings.filter(b => b.x + b.w > -W * 0.2);
    this.fillBuildings();
    for (const s of this.sacks) s.x -= scroll;
    for (const t of this.thieves) if (t.state === 'down') t.x -= scroll;

    if (this.phase === 'COUNTDOWN') {
      const n = 3 - Math.floor(this.phaseT);
      if (n !== this.lastTick && n > 0) { this.lastTick = n; Snd.play('tick'); }
      if (this.phaseT >= 3) this.startPlaying();
    } else if (this.phase === 'PLAYING') {
      this.elapsed += dt;
      this.level = 1 + Math.floor(this.elapsed / 25);
      this.spawnT -= dt;
      if (this.spawnT <= 0) { this.spawnThief(); this.spawnT = Math.max(0.85, 2.4 - this.level * 0.22) * (0.7 + rnd() * 0.6); }
      this.updatePartner(dt);
      this.updateCop(dt);
    }
    this.updateThieves(dt);
    this.updateBullets(dt);
    this.updateSacks(dt);
    this.updatePose(dt);
    this.updateEffects(dt);
  },

  spawnThief() {
    const u = this.u;
    // esce da una porta visibile a destra (preferibilmente una banca)
    const doors = this.buildings.filter(b => this.doorX(b) > W * 0.45 && this.doorX(b) < W * 0.9);
    const b = doors.find(d => d.bank) || doors[Math.floor(rnd() * doors.length)];
    const x = b ? this.doorX(b) : W * (0.55 + rnd() * 0.3);
    const gold = rnd() < 0.15;
    this.thieves.push({ x, y: this.groundY, vy: 0, h: this.charH * 0.88, speed: u * (28 + this.level * 5 + rnd() * 14),
      state: 'run', phase: rnd() * 6, downT: 0, hasSack: true, gold, value: gold ? 2500 : 500 + Math.floor(rnd() * 4) * 250,
      jumpT: 0.6 + rnd() * 2, air: false, hp: gold ? 2 : 1 });
    this.pows.push(this.pow(x, this.groundY - this.charH * 1.05, 'LADRO!', 'rgb(255,82,82)', false));
  },

  updateThieves(dt) {
    const u = this.u, g = u * 260;
    for (const t of this.thieves) {
      if (t.state === 'run') {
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
  fire(fromX, fromY, tx, ty, byPartner) {
    let dx = tx - fromX;
    const dy = ty - fromY;
    if (dx < this.u * 5) dx = this.u * 5;
    const d = Math.hypot(dx, dy), sp = this.u * BULLET_SPEED;
    this.bullets.push({ x: fromX, y: fromY, vx: dx / d * sp, vy: dy / d * sp, life: 1.2, partner: byPartner });
    Snd.play('shot', byPartner ? 0.6 : 1);
  },

  /** Bocca della pistola nella posa di sparo. */
  muzzle() {
    const s = img.cop_shoot, k = this.k, cx = this.sx + s.width * k * 0.18;
    return [cx - s.width * k / 2 + s.width * k, this.groundY - s.height * k * (1 - 0.19)];
  },

  updatePartner(dt) {
    // la collega copre Simon: spara al ladro piu' vicino alla fuga
    this.partnerT -= dt;
    if (this.partnerT > 0) return;
    const targets = this.thieves.filter(t => t.state === 'run' && t.x > W * 0.3 && t.x < W * 0.98);
    if (!targets.length) { this.partnerT = 0.4; return; }
    const t = targets.reduce((a, b) => (a.x > b.x ? a : b));
    const h = this.charH * 0.95, gx = this.partnerX + h * 0.48, gy = this.groundY - h * 0.73;
    const lead = (t.x - gx) / (this.u * BULLET_SPEED);
    this.fire(gx, gy, t.x + t.speed * lead + (rnd() - 0.5) * this.u * 10, t.y - t.h * 0.5 + (rnd() - 0.5) * this.u * 12, true);
    this.partnerFlash = 0.15;
    this.partnerT = Math.max(1.2, 2.6 - this.level * 0.12) * (0.8 + rnd() * 0.4);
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
    for (const s of this.sacks) if (s.onGround && s.x > 0 && Math.abs(s.x - this.sx) < d) { d = Math.abs(s.x - this.sx); best = s; }
    return best;
  },
  moveToward(x, dt) {
    const u = this.u, d = x - this.sx;
    if (Math.abs(d) < u * 0.8) { this.sx = x; this.walkSpeed = 0; this.curSpeed = 0; return true; }
    this.facing = d > 0 ? 1 : -1;
    this.walkSpeed = Math.min(WALK_SPEED * u, this.walkSpeed + WALK_ACCEL * u * dt);
    const v = Math.min(this.walkSpeed, Math.abs(d) * 6);
    this.curSpeed = v; this.sx += this.facing * v * dt;
    this.stepDist += v * dt;
    const step = Math.floor(this.stepDist / this.strideLen);
    if (step !== this.lastStep) { this.lastStep = step; if (step % 2 === 0) this.footstep(); }
    return false;
  },
  footstep() {
    Snd.play('step');
    const fx = this.sx - this.facing * img.cop_run.width * this.k * 0.3;
    for (let i = 0; i < 3; i++) this.particles.push({ x: fx, y: this.groundY - this.u * 0.5, vx: -this.facing * this.u * (6 + rnd() * 8),
      vy: -this.u * (3 + rnd() * 5), life: 0.45, max: 0.45, size: this.u * (0.9 + rnd() * 0.8), color: [200, 200, 200], kind: 3 });
  },
  updateCop(dt) {
    const u = this.u;
    this.sT += dt;
    const reach = img.cop_pickup.width * this.k * 0.38;
    switch (this.sState) {
      case 'IDLE': { const s = this.nextSack(); if (s) { this.target = s; this.sState = 'WALK'; this.sT = 0; } break; }
      case 'WALK': {
        const s = this.target;
        if (!s || !this.sacks.includes(s)) { this.sState = 'HOME'; break; }
        const dir = s.x >= this.sx ? 1 : -1;
        if (this.moveToward(clamp(s.x - dir * reach, u * 4, W - u * 4), dt)) { this.facing = dir; this.sState = 'PICK'; this.sT = 0; }
        break;
      }
      case 'PICK':
        if (this.sT >= 0.3 && this.target) { this.collect(this.target); this.target = null; }
        if (this.sT >= 0.55) {
          const n = this.nextSack();
          if (n) { this.target = n; this.sState = 'WALK'; } else { this.sState = 'HOME'; this.celebrateT = 0.6; }
          this.sT = 0;
        }
        break;
      case 'HOME': {
        const n = this.nextSack();
        if (n) { this.target = n; this.sState = 'WALK'; break; }
        if (this.moveToward(this.homeX, dt)) { this.sState = 'IDLE'; this.facing = 1; }
        break;
      }
    }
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
    if (this.sState === 'WALK' || (this.sState === 'HOME' && Math.abs(this.sx - this.homeX) > this.u)) return 'RUN';
    if (this.sState === 'PICK') return 'PICKUP';
    if (this.shootT < 0.3) return 'SHOOT';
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
  down(x, y) {
    if (hit(this.menuRect, x, y)) { pressedBtn = 'gmenu'; return; }
    if (this.phase === 'READY') { if (this.phaseT > 0.4) this.startCountdown(); return; }
    if (this.phase === 'OVER') { if (this.phaseT > 1.5) this.toReady(); return; }
    if (this.phase !== 'PLAYING') return;
    if (this.sState !== 'IDLE') {
      if (this.busyMsgT <= 0) { this.busyMsgT = 1.2; this.pows.push(this.pow(this.sx, this.groundY - this.charH * 1.1, 'Raccolgo i soldi!', 'white', false)); }
      return;
    }
    if (this.fireT > this.time) return;
    this.fireT = this.time + FIRE_COOLDOWN;
    this.shootT = 0;
    this.shots++;
    const [mx, my] = this.muzzle();
    this.fire(mx, my, x, y, false);
    this.particles.push({ x: mx + this.u * 2, y: my, vx: 0, vy: 0, life: 0.12, max: 0.12, size: this.u * 3, color: [255, 235, 59], kind: 2 });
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
    for (const t of this.thieves) {
      drawThief(t, this.outline);
      if (t.state === 'down') {
        for (let i = 0; i < 3; i++) {
          const a = this.time * 6 + i * 2.1;
          star(t.x - t.h * 0.75 + Math.cos(a) * t.h * 0.12, t.y - t.h * 0.2 + Math.sin(a) * t.h * 0.05, u * 1.3, 'rgb(255,235,59)', this.outline * 0.5);
        }
      }
    }
    const partnerPose = this.partnerFlash > 0 || this.phase === 'PLAYING' ? 'shoot' : 'stand';
    drawCopWoman(this.partnerX, this.groundY, this.charH * 0.95, partnerPose, 0, this.outline, this.partnerFlash > 0);
    this.drawCop();
    for (const b of this.bullets) {
      ctx.save(); ctx.translate(b.x, b.y); ctx.rotate(Math.atan2(b.vy, b.vx));
      ctx.fillStyle = b.partner ? 'rgb(255,213,79)' : 'rgb(255,235,59)';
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
    else if (this.phase === 'COUNTDOWN') {
      this.drawHud();
      const n = 3 - Math.floor(this.phaseT);
      outlinedText(n > 0 ? String(n) : 'VIA!', W / 2, H * 0.55, u * (30 - 8 * (this.phaseT % 1)), 'rgb(255,235,59)');
    } else if (this.phase === 'PLAYING') this.drawHud();
    else this.drawOver();
    this.menuRect = { x: u * 2, y: H - u * 11, w: u * 16, h: u * 8 };
    ctx.save(); ctx.globalAlpha = 0.85;
    ctx.fillStyle = pressedBtn === 'gmenu' ? 'rgb(66,66,66)' : 'rgb(33,33,33)';
    roundRect(this.menuRect.x, this.menuRect.y, this.menuRect.w, this.menuRect.h, u * 3); ctx.fill();
    ctx.lineWidth = this.outline; ctx.strokeStyle = INK; ctx.stroke(); ctx.restore();
    outlinedText('Menu', this.menuRect.x + this.menuRect.w / 2, this.menuRect.y + this.menuRect.h * 0.68, u * 4, 'white');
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
      ctx.fillStyle = 'rgb(93,64,55)';
      ctx.fillRect(dx - u * 4, gy - u * 15, u * 8, u * 15); ctx.lineWidth = lw; ctx.strokeRect(dx - u * 4, gy - u * 15, u * 8, u * 15);
      circle(dx + u * 2.5, gy - u * 7, u * 0.6, 'rgb(255,202,40)');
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

  /** Sprite del poliziotto con la base centrata in (cx, bottom). */
  sprite(name, cx, bottom, sx, sy) {
    const im = img[name], k = this.k, w = im.width * k * sx, h = im.height * k * sy;
    ctx.drawImage(im, cx - w / 2, bottom - h, w, h);
  },
  drawCop() {
    if (this.poseBlend < 1) {
      ctx.save(); ctx.globalAlpha = 1 - this.poseBlend; this.drawPose(this.prevPose); ctx.restore();
      ctx.save(); ctx.globalAlpha = this.poseBlend; this.drawPose(this.pose); ctx.restore();
    } else this.drawPose(this.pose);
  },
  drawPose(p) {
    const u = this.u, sx = this.sx, gy = this.groundY;
    if (p === 'FRONT') this.sprite('cop_front', sx, gy, 1, 1 + 0.012 * Math.sin(this.time * 2.4));
    else if (p === 'SHOOT') {
      const recoil = this.shootT < 0.08 ? (1 - this.shootT / 0.08) * u * 1.2 : 0;
      this.sprite('cop_shoot', sx + img.cop_shoot.width * this.k * 0.18 - recoil, gy, 1, 1);
    } else if (p === 'VICTORY') {
      const k0 = clamp((0.6 - this.celebrateT) / 0.6, 0, 1);
      this.sprite('cop_victory', sx, gy - Math.sin(k0 * Math.PI) * u * 3, 1, 1);
    } else if (p === 'PICKUP') {
      ctx.save(); if (this.facing < 0) { ctx.translate(sx, 0); ctx.scale(-1, 1); ctx.translate(-sx, 0); }
      this.sprite('cop_pickup', sx, gy, 1, 1); ctx.restore();
    } else if (p === 'RUN') {
      const speed = this.curSpeed / (WALK_SPEED * u);
      const phase = (this.stepDist / this.strideLen) % 2, inStep = phase % 1;
      ctx.save();
      ctx.translate(sx, gy); ctx.rotate(this.facing * 5 * speed * Math.PI / 180); ctx.translate(-sx, -gy);
      if (this.facing < 0) { ctx.translate(sx, 0); ctx.scale(-1, 1); ctx.translate(-sx, 0); }
      if (speed < 0.3) this.sprite('cop_side', sx, gy - Math.abs(Math.sin(inStep * Math.PI)) * u * 0.8, 1, 1);
      else if (phase < 1) { const q = Math.sin(inStep * Math.PI) * 0.035; this.sprite('cop_run', sx, gy, 1 + q, 1 - q); }
      else this.sprite('cop_jump', sx + img.cop_jump.width * this.k * 0.05, gy - Math.sin(inStep * Math.PI) * u * 3, 1, 1);
      ctx.restore();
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
    const px = this.partnerX, py = this.groundY - this.charH * 1.05;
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
    heroTitle('POLIZIESCO G.S.O.', cx, y + u * 18, w * 0.9);
    ['I ladri in pigiama scappano con i sacchi di soldi!',
      'Tocca un punto dello schermo: Simon spara li\'.',
      'Ladro K.O.? Simon corre a raccogliere i soldi.',
      'La collega ti copre. Ogni ladro che scappa costa un distintivo.'].forEach((l, i) => outlinedText(l, cx, y + u * (33 + i * 7), u * 3.6, 'white'));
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
  if (img.cop_front) game.onResize();
}

// ======================================================================= input
function point(e) { const r = cv.getBoundingClientRect(); return [e.clientX - r.left, e.clientY - r.top]; }
let activePointer = null;
cv.addEventListener('pointerdown', e => {
  e.preventDefault();
  Snd.unlock(); Voice.unlock();
  const [x, y] = point(e);
  // in gioco ogni tocco spara; nelle altre schermate un dito alla volta
  if (screen === 'game' && W > H) { game.down(x, y); if (pressedBtn === 'gmenu') activePointer = e.pointerId; return; }
  if (activePointer !== null) return;
  activePointer = e.pointerId;
  try { cv.setPointerCapture(e.pointerId); } catch (err) { /* non supportato */ }
  if (screen === 'splash') splash.down(x, y);
  else if (screen === 'menu') menu.down(x, y);
  else if (screen === 'game') pressedBtn = hit(game.menuRect, x, y) ? 'gmenu' : null;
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
cv.addEventListener('pointercancel', e => { if (e.pointerId === activePointer) { activePointer = null; pressedBtn = null; } });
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
  screen = 'splash'; screenT = 0;
  requestAnimationFrame(frame);
  if ('serviceWorker' in navigator && location.protocol === 'https:') navigator.serviceWorker.register('sw.js').catch(() => { /* senza offline */ });
})();
