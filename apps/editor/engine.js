// Playback and rendering engine: lays out the timeline, keeps media elements in sync, draws each frame.
const RATIOS = { '9:16': [9, 16], '16:9': [16, 9], '1:1': [1, 1], '4:5': [4, 5], '4:3': [4, 3], '3:4': [3, 4], '21:9': [21, 9] };
const FILTERS = {
  none: ['মূল', ''], vivid: ['উজ্জ্বল', 'saturate(1.4) contrast(1.1)'], warm: ['উষ্ণ', 'sepia(.25) saturate(1.25) hue-rotate(-8deg)'],
  cool: ['শীতল', 'saturate(1.1) hue-rotate(12deg) brightness(1.03)'], bw: ['সাদাকালো', 'grayscale(1) contrast(1.15)'],
  vintage: ['ভিনটেজ', 'sepia(.5) contrast(.9) brightness(1.05)'], cinema: ['সিনেমা', 'contrast(1.25) saturate(.85) brightness(.95)'],
  soft: ['নরম', 'brightness(1.08) contrast(.9) saturate(.9)'], drama: ['নাটকীয়', 'contrast(1.4) saturate(1.2) brightness(.9)'],
  fade: ['ফেড', 'contrast(.8) brightness(1.1) saturate(.7)'], neon: ['নিয়ন', 'saturate(2) hue-rotate(-20deg) contrast(1.2)'],
  sepia: ['সেপিয়া', 'sepia(1)'], gold: ['গোল্ডেন', 'sepia(.35) saturate(1.6) brightness(1.05)'], night: ['রাত', 'brightness(.8) contrast(1.2) hue-rotate(20deg) saturate(.8)'],
  pop: ['পপ', 'saturate(1.8) contrast(1.15)'], mono: ['নীলচে', 'grayscale(1) sepia(1) hue-rotate(180deg) saturate(1.5)']
};
const TRANSITIONS = { none: 'নেই', fade: 'ফেড', black: 'কালো ফেড', white: 'সাদা ফ্ল্যাশ', slideL: 'বামে স্লাইড', slideR: 'ডানে স্লাইড',
  slideU: 'উপরে স্লাইড', zoom: 'জুম', zoomOut: 'জুম আউট', wipe: 'ওয়াইপ', circle: 'বৃত্ত', blur: 'ব্লার', spin: 'ঘুরন্ত' };
const MOTIONS = { none: 'নেই', zin: 'জুম ইন', zout: 'জুম আউট', panL: 'বামে প্যান', panR: 'ডানে প্যান', panU: 'উপরে প্যান', shake: 'কাঁপুনি' };
const ANIMS = { none: 'নেই', fade: 'ফেড', up: 'নিচ থেকে', down: 'উপর থেকে', left: 'ডান থেকে', pop: 'পপ', zoom: 'জুম', type: 'টাইপরাইটার', spin: 'ঘুরে' };
const FONTS = { 'sans-serif': 'সাধারণ', 'serif': 'সেরিফ', 'sans-serif-condensed': 'সরু', 'monospace': 'মনো', 'cursive': 'হাতের লেখা', 'Impact, sans-serif': 'মোটা' };

const Eng = {
  p: null, media: {}, els: new Map(), imgs: {}, t: 0, playing: false, total: 0, lay: [],
  ac: null, master: null, recDest: null, boxes: {}, onTick: null, onEnd: null, need: true,
  clock: { t0: 0, n0: 0 }, tiny: document.createElement('canvas'), keyCv: document.createElement('canvas'),

  clipDur(c) { return c.kind === 'image' ? c.dur : Math.max(0.05, (c.out - c.in) / (c.speed || 1)); },
  layout() {
    let at = 0; const lay = [];
    this.p.clips.forEach((c, i) => {
      const d = this.clipDur(c);
      let td = 0;
      if (i > 0 && c.trans && c.trans.type !== 'none') td = Math.min(c.trans.dur, d / 2, lay[i - 1].dur / 2);
      const start = Math.max(0, at - td);
      lay.push({ c, i, start, dur: d, end: start + d, td });
      at = start + d;
    });
    this.lay = lay;
    let end = at;
    this.p.overlays.forEach(o => end = Math.max(end, o.start + o.dur));
    if (!this.p.clips.length) this.p.audios.forEach(a => end = Math.max(end, a.start + a.dur));
    this.total = end;
    return lay;
  },
  url(id) { const m = this.media[id]; return m && m.url; },

  ensureAC() {
    if (this.ac) { if (this.ac.state === 'suspended') this.ac.resume(); return; }
    try {
      this.ac = new (window.AudioContext || window.webkitAudioContext)();
      this.master = this.ac.createGain(); this.master.connect(this.ac.destination);
      this.els.forEach(e => this.route(e));
    } catch (e) { this.ac = null; }
  },
  route(e) {
    if (!this.ac || e.gain || !e.el.tagName || e.el.tagName === 'IMG') return;
    try { const s = this.ac.createMediaElementSource(e.el); e.gain = this.ac.createGain(); s.connect(e.gain); e.gain.connect(this.master); } catch (x) { }
  },
  el(key, mediaId, tag) {
    let e = this.els.get(key);
    if (e && e.mediaId === mediaId && e.tag === tag) return e.el;
    if (e) this.drop(key);
    const el = document.createElement(tag);
    el.src = this.url(mediaId); el.preload = 'auto'; el.playsInline = true; el.setAttribute('playsinline', '');
    el.addEventListener('seeked', () => this.need = true);
    el.addEventListener('loadeddata', () => this.need = true);
    e = { el, mediaId, tag }; this.els.set(key, e); this.route(e);
    return el;
  },
  drop(key) { const e = this.els.get(key); if (!e) return; e.el.pause(); e.el.removeAttribute('src'); e.el.load(); try { e.gain && e.gain.disconnect(); } catch (x) { } this.els.delete(key); },
  img(mediaId) {
    if (!this.imgs[mediaId]) { const i = new Image(); i.onload = () => this.need = true; i.src = this.url(mediaId); this.imgs[mediaId] = i; }
    return this.imgs[mediaId];
  },
  setVol(key, v) {
    const e = this.els.get(key); if (!e) return;
    if (e.gain) e.gain.gain.value = Math.max(0, v); else e.el.volume = Math.max(0, Math.min(1, v));
  },
  drive(key, el, active, src, rate, vol, soon, soonSrc) {
    if (!active) {
      if (!el.paused) el.pause();
      if (soon && Math.abs(el.currentTime - soonSrc) > 0.1 && !el.seeking) el.currentTime = soonSrc;
      return;
    }
    this.setVol(key, vol);
    if (this.playing) {
      el.playbackRate = rate;
      if (el.paused) { el.currentTime = src; el.play().catch(() => { }); }
      else if (Math.abs(el.currentTime - src) > 0.3 * Math.max(1, rate)) el.currentTime = src;
    } else {
      if (!el.paused) el.pause();
      if (Math.abs(el.currentTime - src) > 0.03 && !el.seeking) el.currentTime = src;
    }
  },
  fadeVol(local, dur, fi, fo) {
    let g = 1;
    if (fi > 0 && local < fi) g *= local / fi;
    if (fo > 0 && local > dur - fo) g *= Math.max(0, (dur - local) / fo);
    return g;
  },
  sync(t) {
    const used = new Set();
    for (const L of this.lay) {
      const c = L.c; if (c.kind !== 'video') continue;
      const key = 'c:' + c.id; used.add(key);
      const el = this.el(key, c.mediaId, 'video');
      const local = Math.min(Math.max(t - L.start, 0), L.dur);
      const active = t >= L.start && t < L.end, soon = t < L.start && t > L.start - 1.2;
      const vol = c.mute ? 0 : (c.vol ?? 1) * this.fadeVol(local, L.dur, c.fadeIn || 0, c.fadeOut || 0);
      this.drive(key, el, active, c.in + local * (c.speed || 1), c.speed || 1, vol, soon, c.in);
    }
    for (const o of this.p.overlays) {
      if (o.type !== 'media' || o.kind !== 'video') continue;
      const key = 'o:' + o.id; used.add(key);
      const el = this.el(key, o.mediaId, 'video');
      const local = Math.min(Math.max(t - o.start, 0), o.dur);
      const active = t >= o.start && t < o.start + o.dur, soon = t < o.start && t > o.start - 1.2;
      const span = Math.max(0.05, o.len || o.dur * (o.speed || 1));
      this.drive(key, el, active, (o.in || 0) + (local * (o.speed || 1)) % span, o.speed || 1, o.mute ? 0 : (o.vol ?? 1), soon, o.in || 0);
    }
    for (const a of this.p.audios) {
      const key = 'a:' + a.id; used.add(key);
      const el = this.el(key, a.mediaId, 'audio');
      const local = Math.min(Math.max(t - a.start, 0), a.dur);
      const active = t >= a.start && t < a.start + a.dur && t < this.total, soon = t < a.start && t > a.start - 1.2;
      const vol = a.mute ? 0 : (a.vol ?? 1) * this.fadeVol(local, a.dur, a.fadeIn || 0, a.fadeOut || 0);
      this.drive(key, el, active, (a.in || 0) + local * (a.speed || 1), a.speed || 1, vol, soon, a.in || 0);
    }
    for (const k of [...this.els.keys()]) if (!used.has(k)) this.drop(k);
  },

  play() {
    if (this.playing) return;
    this.ensureAC();
    if (this.t >= this.total - 0.05) this.t = 0;
    this.playing = true; this.clock = { t0: this.t, n0: performance.now() };
  },
  pause() { this.playing = false; this.els.forEach(e => e.el.pause()); this.need = true; },
  seek(t) { this.t = Math.max(0, Math.min(t, this.total)); if (this.playing) this.clock = { t0: this.t, n0: performance.now() }; this.need = true; },
  loop(cv) {
    const step = now => {
      try { this.tick(cv, now); } catch (e) { console.error(e); }
      requestAnimationFrame(step);
    };
    requestAnimationFrame(step);
  },
  tick(cv, now) {
    if (!this.p) return;
    {
      if (this.playing) {
        this.t = this.clock.t0 + (now - this.clock.n0) / 1000;
        if (this.t >= this.total) { this.t = this.total; this.pause(); this.sync(this.t); this.draw(cv, this.t); this.onEnd && this.onEnd(); this.onTick && this.onTick(this.t); }
        else { this.sync(this.t); this.draw(cv, this.t); this.onTick && this.onTick(this.t); }
      } else if (this.need) { this.need = false; this.sync(this.t); this.draw(cv, this.t); this.onTick && this.onTick(this.t); }
    }
  },

  // ---------- drawing ----------
  filterOf(o, W) {
    const a = o.adj || {};
    let f = (FILTERS[o.filter] || FILTERS.none)[1];
    const k = (o.fstr ?? 100) / 100;
    if (f && k !== 1) f = f.replace(/([a-z-]+)\(([-\d.]+)(deg|px)?\)/g, (m, n, v, u) => {
      v = parseFloat(v); const base = (n === 'hue-rotate' || n === 'sepia' || n === 'grayscale') ? 0 : 1;
      return `${n}(${(base + (v - base) * k).toFixed(3)}${u || ''})`;
    });
    if (a.bri) f += ` brightness(${1 + a.bri / 100})`;
    if (a.con) f += ` contrast(${1 + a.con / 100})`;
    if (a.sat) f += ` saturate(${1 + a.sat / 100})`;
    if (a.hue) f += ` hue-rotate(${a.hue}deg)`;
    if (a.temp > 0) f += ` sepia(${a.temp / 150})`;
    if (a.temp < 0) f += ` hue-rotate(${-a.temp * 0.25}deg) saturate(${1 - a.temp / 300})`;
    if (a.blur) f += ` blur(${a.blur * W / 1080}px)`;
    return f.trim() || 'none';
  },
  srcOf(c) {
    if (c.kind === 'image') { const i = this.img(c.mediaId); return i.complete && i.naturalWidth ? [i, i.naturalWidth, i.naturalHeight] : null; }
    const e = this.els.get((c.type === 'media' ? 'o:' : 'c:') + c.id);
    if (!e || e.el.readyState < 2 || !e.el.videoWidth) return null;
    return [e.el, e.el.videoWidth, e.el.videoHeight];
  },
  motion(c, local, dur) {
    const p = dur > 0 ? Math.min(1, local / dur) : 0, m = { s: 1, x: 0, y: 0 };
    switch (c.motion) {
      case 'zin': m.s = 1 + 0.18 * p; break;
      case 'zout': m.s = 1.18 - 0.18 * p; break;
      case 'panL': m.s = 1.15; m.x = 0.06 - 0.12 * p; break;
      case 'panR': m.s = 1.15; m.x = -0.06 + 0.12 * p; break;
      case 'panU': m.s = 1.15; m.y = 0.06 - 0.12 * p; break;
      case 'shake': m.s = 1.06; m.x = Math.sin(local * 40) * 0.01; m.y = Math.cos(local * 33) * 0.01; break;
    }
    return m;
  },
  drawBg(ctx, W, H, s) {
    const bg = this.p.bg || {};
    ctx.fillStyle = bg.color || '#000'; ctx.fillRect(0, 0, W, H);
    if (bg.type === 'blur' && s) {
      const [src, sw, sh] = s, tc = this.tiny, k = Math.max(W / sw, H / sh);
      tc.width = 48; tc.height = Math.round(48 * H / W);
      const x = tc.getContext('2d'); x.imageSmoothingQuality = 'low';
      x.drawImage(src, (W - sw * k) / 2 * 48 / W, (H - sh * k) / 2 * 48 / W, sw * k * 48 / W, sh * k * 48 / W);
      ctx.save(); ctx.globalAlpha = 0.75; ctx.imageSmoothingEnabled = true; ctx.drawImage(tc, 0, 0, W, H); ctx.restore();
    }
  },
  drawClip(ctx, L, t, W, H, fx) {
    const c = L.c, s = this.srcOf(c); if (!s) return;
    const [src, sw, sh] = s, local = t - L.start;
    ctx.save();
    if (fx.clip) fx.clip(ctx);
    if (!fx.noBg && this.p.bg && this.p.bg.type === 'blur' && c.fit !== 'fill') this.drawBg(ctx, W, H, s);
    const base = c.fit === 'fill' ? Math.max(W / sw, H / sh) : Math.min(W / sw, H / sh);
    const m = this.motion(c, local, L.dur);
    let a = (c.opacity ?? 1) * (fx.alpha ?? 1);
    if (c.fadeIn && local < c.fadeIn) a *= local / c.fadeIn;
    if (c.fadeOut && local > L.dur - c.fadeOut) a *= Math.max(0, (L.dur - local) / c.fadeOut);
    ctx.globalAlpha = a;
    ctx.filter = [this.filterOf(c, W), fx.filter].filter(x => x && x !== 'none').join(' ') || 'none';
    ctx.translate(W / 2 + ((c.x || 0) + m.x) * W + (fx.dx || 0) * W, H / 2 + ((c.y || 0) + m.y) * H + (fx.dy || 0) * H);
    ctx.rotate(((c.rot || 0) + (fx.rot || 0)) * Math.PI / 180);
    ctx.scale((c.flipH ? -1 : 1), (c.flipV ? -1 : 1));
    const k = base * (c.scale || 1) * m.s * (fx.s || 1);
    ctx.drawImage(src, -sw * k / 2, -sh * k / 2, sw * k, sh * k);
    ctx.restore();
    if (c.adj && c.adj.vig) this.vignette(ctx, W, H, c.adj.vig / 100 * a);
  },
  vignette(ctx, W, H, k) {
    const g = ctx.createRadialGradient(W / 2, H / 2, Math.min(W, H) * 0.3, W / 2, H / 2, Math.hypot(W, H) / 2);
    g.addColorStop(0, 'rgba(0,0,0,0)'); g.addColorStop(1, `rgba(0,0,0,${Math.min(1, k)})`);
    ctx.fillStyle = g; ctx.fillRect(0, 0, W, H);
  },
  transFx(type, p, W, H) {
    const e = p * p * (3 - 2 * p);
    switch (type) {
      case 'fade': return { alpha: e };
      case 'slideL': return { dx: 1 - e, noBg: false };
      case 'slideR': return { dx: -(1 - e) };
      case 'slideU': return { dy: 1 - e };
      case 'zoom': return { s: 0.6 + 0.4 * e, alpha: e };
      case 'zoomOut': return { s: 1.5 - 0.5 * e, alpha: e };
      case 'wipe': return { clip: x => { x.beginPath(); x.rect(0, 0, W * e, H); x.clip(); } };
      case 'circle': return { clip: x => { x.beginPath(); x.arc(W / 2, H / 2, Math.hypot(W, H) / 2 * e, 0, 7); x.clip(); } };
      case 'blur': return { alpha: e, filter: `blur(${(1 - e) * 20 * W / 1080}px)` };
      case 'spin': return { alpha: e, rot: (1 - e) * 180, s: 0.5 + 0.5 * e };
      case 'black': case 'white': return { alpha: p < 0.5 ? 0 : (p - 0.5) * 2 };
    }
    return {};
  },
  draw(cv, t) {
    const ctx = cv.getContext('2d'), W = cv.width, H = cv.height;
    ctx.save(); ctx.filter = 'none'; ctx.globalAlpha = 1;
    const act = this.lay.filter(L => t >= L.start && t < L.end);
    const first = act[0];
    this.drawBg(ctx, W, H, null);
    if (first && this.p.bg && this.p.bg.type === 'blur' && first.c.fit !== 'fill') this.drawBg(ctx, W, H, this.srcOf(first.c));
    act.forEach((L, j) => {
      let fx = { noBg: true };
      const p = L.td > 0 ? (t - L.start) / L.td : 1;
      if (j > 0 && p < 1) fx = Object.assign(this.transFx(L.c.trans.type, p, W, H), { noBg: true });
      if (j === 0 && act.length > 1) { const nx = act[1], q = (t - nx.start) / nx.td; if (nx.c.trans.type === 'black' || nx.c.trans.type === 'white') fx.alpha = Math.max(0, 1 - q * 2); }
      this.drawClip(ctx, L, t, W, H, fx);
    });
    if (act.length > 1) {
      const nx = act[1], q = (t - nx.start) / nx.td;
      if (nx.c.trans.type === 'white' && q < 1) { ctx.fillStyle = `rgba(255,255,255,${1 - Math.abs(q - 0.5) * 2})`; ctx.fillRect(0, 0, W, H); }
    }
    this.boxes = {};
    for (const o of this.p.overlays) if (t >= o.start && t < o.start + o.dur) this.drawOverlay(ctx, o, t - o.start, W, H);
    ctx.restore();
  },
  anim(o, local) {
    const r = { a: 1, dx: 0, dy: 0, s: 1, rot: 0, chars: 1 };
    const ind = Math.min(o.animDur || 0.5, o.dur / 2), outd = ind;
    const apply = (kind, q) => {
      const e = Math.max(0, Math.min(1, q)), ee = e * e * (3 - 2 * e);
      switch (kind) {
        case 'fade': r.a *= ee; break;
        case 'up': r.dy += (1 - ee) * 0.12; r.a *= ee; break;
        case 'down': r.dy -= (1 - ee) * 0.12; r.a *= ee; break;
        case 'left': r.dx += (1 - ee) * 0.3; r.a *= ee; break;
        case 'pop': r.s *= e < 1 ? (0.3 + 0.7 * ee + Math.sin(e * Math.PI) * 0.25) : 1; r.a *= Math.min(1, e * 3); break;
        case 'zoom': r.s *= 0.2 + 0.8 * ee; r.a *= ee; break;
        case 'spin': r.rot += (1 - ee) * 360; r.s *= ee; break;
        case 'type': r.chars = e; break;
      }
    };
    if (o.animIn && o.animIn !== 'none') apply(o.animIn, o.animIn === 'type' ? local / Math.max(0.3, Math.min(o.dur * 0.6, (o.text || '').length * 0.06)) : local / ind);
    if (o.animOut && o.animOut !== 'none' && o.animOut !== 'type') apply(o.animOut, (o.dur - local) / outd);
    return r;
  },
  chroma(src, sw, sh, o) {
    const k = Math.min(1, 480 / Math.max(sw, sh)), w = Math.max(1, Math.round(sw * k)), h = Math.max(1, Math.round(sh * k));
    const cv = this.keyCv; cv.width = w; cv.height = h;
    const x = cv.getContext('2d', { willReadFrequently: true }); x.drawImage(src, 0, 0, w, h);
    const d = x.getImageData(0, 0, w, h), px = d.data;
    const hex = o.keyColor || '#00ff00', kr = parseInt(hex.slice(1, 3), 16), kg = parseInt(hex.slice(3, 5), 16), kb = parseInt(hex.slice(5, 7), 16);
    const tol = (o.keyTol ?? 35) * 4.4, soft = tol * 0.35;
    for (let i = 0; i < px.length; i += 4) {
      const dd = Math.sqrt((px[i] - kr) ** 2 + (px[i + 1] - kg) ** 2 + (px[i + 2] - kb) ** 2);
      if (dd < tol) px[i + 3] = 0; else if (dd < tol + soft) px[i + 3] = 255 * (dd - tol) / soft;
    }
    x.putImageData(d, 0, 0);
    return [cv, w, h];
  },
  drawOverlay(ctx, o, local, W, H) {
    const A = this.anim(o, local);
    ctx.save();
    ctx.globalAlpha = (o.opacity ?? 1) * A.a;
    const cx = (o.x + A.dx) * W, cy = (o.y + A.dy) * H;
    ctx.translate(cx, cy); ctx.rotate(((o.rot || 0) + A.rot) * Math.PI / 180);
    const sc = (o.scale || 1) * A.s; ctx.scale(sc, sc);
    let bw = 0, bh = 0;
    if (o.type === 'media') {
      let s = this.srcOf(o);
      if (s) {
        if (o.key) s = this.chroma(s[0], s[1], s[2], o);
        const [src, sw, sh] = s, k = W * 0.5 / sw; bw = sw * k; bh = sh * k;
        ctx.filter = this.filterOf(o, W);
        if (o.round) { ctx.beginPath(); ctx.arc(0, 0, Math.min(bw, bh) / 2, 0, 7); ctx.clip(); }
        if (o.flipH) ctx.scale(-1, 1);
        ctx.drawImage(src, -bw / 2, -bh / 2, bw, bh);
        if (o.border) { ctx.filter = 'none'; ctx.lineWidth = W / 200; ctx.strokeStyle = o.borderColor || '#fff'; if (o.round) { ctx.beginPath(); ctx.arc(0, 0, Math.min(bw, bh) / 2, 0, 7); ctx.stroke(); } else ctx.strokeRect(-bw / 2, -bh / 2, bw, bh); }
      }
    } else {
      const fs = (o.size || 64) * W / 1080;
      ctx.font = `${o.italic ? 'italic ' : ''}${o.bold ? 700 : 400} ${fs}px ${o.font || 'sans-serif'}`;
      ctx.textBaseline = 'middle';
      let text = o.text || '';
      if (A.chars < 1) text = [...text].slice(0, Math.floor([...text].length * A.chars)).join('');
      const lines = text.split('\n'), full = (o.text || '').split('\n');
      const lh = fs * 1.25, widths = full.map(l => ctx.measureText(l).width);
      bw = Math.max(1, ...widths); bh = lh * full.length;
      const pad = fs * 0.35, al = o.align || 'center';
      const lx = al === 'left' ? -bw / 2 : al === 'right' ? bw / 2 : 0;
      ctx.textAlign = al;
      if (o.bgOn) {
        ctx.fillStyle = o.bgColor || '#000'; ctx.globalAlpha *= (o.bgAlpha ?? 0.8);
        const r = fs * 0.25; ctx.beginPath();
        if (ctx.roundRect) ctx.roundRect(-bw / 2 - pad, -bh / 2 - pad * 0.6, bw + pad * 2, bh + pad * 1.2, r); else ctx.rect(-bw / 2 - pad, -bh / 2 - pad * 0.6, bw + pad * 2, bh + pad * 1.2);
        ctx.fill(); ctx.globalAlpha = (o.opacity ?? 1) * A.a;
      }
      lines.forEach((l, i) => {
        const y = -bh / 2 + lh * (i + 0.5);
        if (o.shadow) { ctx.shadowColor = o.shadowColor || 'rgba(0,0,0,.7)'; ctx.shadowBlur = fs * 0.25; ctx.shadowOffsetY = fs * 0.06; }
        if (o.glow) { ctx.shadowColor = o.color || '#fff'; ctx.shadowBlur = fs * 0.6; ctx.shadowOffsetY = 0; }
        if (o.stroke) { ctx.lineJoin = 'round'; ctx.lineWidth = o.stroke * fs / 40; ctx.strokeStyle = o.strokeColor || '#000'; ctx.strokeText(l, lx, y); }
        ctx.fillStyle = o.color || '#fff'; ctx.fillText(l, lx, y);
        ctx.shadowColor = 'transparent';
      });
      bw += pad * 2; bh += pad * 1.2;
    }
    ctx.restore();
    const hw = bw * sc / 2, hh = bh * sc / 2;
    this.boxes[o.id] = [cx - hw, cy - hh, cx + hw, cy + hh];
  }
};
