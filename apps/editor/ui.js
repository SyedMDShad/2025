// User interface: projects screen, timeline, toolbars, editing panels, import and export.
const $ = s => document.querySelector(s);
const uid = () => Date.now().toString(36) + Math.random().toString(36).slice(2, 7);
const clone = o => JSON.parse(JSON.stringify(o));
const Native = window.Android || null;
const fmt = t => { t = Math.max(0, t || 0); const m = Math.floor(t / 60), s = t - m * 60; return String(m).padStart(2, '0') + ':' + s.toFixed(1).padStart(4, '0'); };
const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
function toast(m, ms = 2600) { const t = $('#toast'); t.textContent = m; t.classList.add('on'); clearTimeout(toast.h); toast.h = setTimeout(() => t.classList.remove('on'), ms); }
function busy(text, frac, cancel, label = 'বাতিল') {
  const b = $('#busy'); if (text === false) { b.hidden = true; return; }
  b.hidden = false; $('#busyTxt').textContent = text; $('#busyBar').style.width = ((frac || 0) * 100) + '%';
  $('#busyCancel').hidden = !cancel; $('#busyCancel').onclick = cancel || null; $('#busyCancel').textContent = label;
}

let P = null, sel = null, pps = 60, hist = [], redoS = [], newRatio = '9:16', saveT = 0;
const cv = $('#cv'), tl = $('#tl'), tlIn = $('#tlIn');

// ================= Home =================
async function renderHome() {
  $('#ratioPick').innerHTML = '<span class="mut small" style="align-self:center">অনুপাত:</span>' + Object.keys(RATIOS).map(r => `<button class="${r === newRatio ? 'on' : ''}" data-r="${r}">${r}</button>`).join('');
  let list = [];
  try { list = (await DB.all('projects')).sort((a, b) => b.updated - a.updated); } catch (e) { toast('স্টোরেজ খোলা যায়নি: ' + e.message); }
  $('#projList').innerHTML = list.length ? list.map(p => `<div class="proj" data-id="${p.id}">
    ${p.thumb ? `<img src="${p.thumb}" data-open="${p.id}">` : `<div class="ph" data-open="${p.id}"></div>`}
    <div class="i" data-open="${p.id}"><b>${esc(p.name)}</b><span class="mut small">${p.ratio} · ${fmt(p.dur || 0)} · ${new Date(p.updated).toLocaleDateString('bn-BD')}</span></div>
    <div class="a"><button data-ren="${p.id}">✎</button><button data-dup="${p.id}">⧉</button><button class="bad" data-del="${p.id}">🗑</button></div></div>`).join('')
    : '<p class="mut">এখনো কোনো প্রজেক্ট নেই। উপরের বোতাম চাপুন।</p>';
}
$('#ratioPick').onclick = e => { const r = e.target.dataset.r; if (r) { newRatio = r; renderHome(); } };
$('#newProj').onclick = async () => {
  const n = (await DB.all('projects').catch(() => [])).length + 1;
  const p = { id: uid(), name: 'প্রজেক্ট ' + n, ratio: newRatio, bg: { type: 'color', color: '#000000' }, clips: [], overlays: [], audios: [], exp: { res: 1080, fps: 30, q: 2 }, created: Date.now(), updated: Date.now() };
  await DB.put('projects', p); openProject(p.id, true);
};
$('#projList').onclick = async e => {
  const d = e.target.dataset;
  if (d.open) openProject(d.open);
  if (d.ren) { const p = await DB.get('projects', d.ren), n = prompt('নতুন নাম', p.name); if (n) { p.name = n; await DB.put('projects', p); renderHome(); } }
  if (d.dup) { const p = await DB.get('projects', d.dup); p.id = uid(); p.name += ' (কপি)'; p.updated = Date.now(); await DB.put('projects', p); renderHome(); }
  if (d.del && confirm('এই প্রজেক্ট মুছে ফেলবেন?')) { await DB.del('projects', d.del); await cleanMedia(); renderHome(); }
};
function mediaIds(p) { return [...p.clips, ...p.overlays, ...p.audios].map(x => x.mediaId).filter(Boolean); }
async function cleanMedia() {
  const used = new Set((await DB.all('projects')).flatMap(mediaIds));
  for (const k of await DB.keys('media')) if (!used.has(k)) await DB.del('media', k);
}

// ================= Open / close =================
async function openProject(id, addNow) {
  busy('প্রজেক্ট খোলা হচ্ছে…');
  try {
    P = await DB.get('projects', id);
    P.bg = P.bg || { type: 'color', color: '#000000' }; P.exp = P.exp || { res: 1080, fps: 30, q: 2 };
    for (const m of Object.values(Eng.media)) URL.revokeObjectURL(m.url);
    Eng.media = {}; Eng.imgs = {}; [...Eng.els.keys()].forEach(k => Eng.drop(k));
    for (const mid of new Set(mediaIds(P))) {
      const m = await DB.get('media', mid);
      if (m) Eng.media[mid] = Object.assign(m, { url: URL.createObjectURL(m.blob) });
    }
    const missing = mediaIds(P).filter(m => !Eng.media[m]);
    if (missing.length) { P.clips = P.clips.filter(c => Eng.media[c.mediaId]); P.overlays = P.overlays.filter(o => !o.mediaId || Eng.media[o.mediaId]); P.audios = P.audios.filter(a => Eng.media[a.mediaId]); toast('কিছু ফাইল পাওয়া যায়নি, সেগুলো বাদ দেওয়া হয়েছে'); }
    Eng.p = P; Eng.t = 0; sel = null; hist = []; redoS = [];
    $('#home').hidden = true; $('#ed').hidden = false; $('#pname').value = P.name;
    history.pushState({ ed: 1 }, '');
    sizeCanvas(); commit(true);
    busy(false);
    if (addNow) addMedia('main');
  } catch (e) { busy(false); toast('খোলা যায়নি: ' + e.message); }
}
async function closeEditor() {
  Eng.pause(); closeSheet(); await saveNow();
  [...Eng.els.keys()].forEach(k => Eng.drop(k));
  $('#ed').hidden = true; $('#home').hidden = false; P = null; renderHome();
}
$('#back').onclick = () => history.back();
addEventListener('popstate', () => {
  if (!P) return;
  if (!$('#sheet').hidden) { closeSheet(); history.pushState({ ed: 1 }, ''); return; }
  closeEditor();
});
$('#pname').onchange = e => { P.name = e.target.value || P.name; commit(); };
document.addEventListener('visibilitychange', () => { if (document.hidden && P && !exporting) { Eng.pause(); saveNow(); } });

function sizeCanvas(res) {
  const [a, b] = RATIOS[P.ratio] || RATIOS['9:16'];
  let W, H;
  if (res) { if (a <= b) { W = res; H = Math.round(res * b / a); } else { H = res; W = Math.round(res * a / b); } }
  else { const L = 854; if (a <= b) { H = L; W = Math.round(L * a / b); } else { W = L; H = Math.round(L * b / a); } }
  cv.width = W - (W % 2); cv.height = H - (H % 2); Eng.need = true;
}

// ================= History & saving =================
const snap = () => JSON.stringify({ name: P.name, ratio: P.ratio, bg: P.bg, clips: P.clips, overlays: P.overlays, audios: P.audios });
function commit(reset) {
  Eng.layout();
  const s = snap();
  if (reset) hist = [s]; else if (hist[hist.length - 1] !== s) { hist.push(s); if (hist.length > 80) hist.shift(); redoS = []; }
  if (sel && !findSel()) sel = null;
  Eng.seek(Eng.t); renderTL(); renderBar(); updEmpty();
  $('#undo').disabled = hist.length < 2; $('#redo').disabled = !redoS.length;
  clearTimeout(saveT); saveT = setTimeout(saveNow, 600);
}
function live() { Eng.layout(); Eng.need = true; renderTL(); }
function restore(s) { Object.assign(P, JSON.parse(s)); $('#pname').value = P.name; sizeCanvas(); Eng.layout(); if (sel && !findSel()) sel = null; Eng.seek(Eng.t); renderTL(); renderBar(); updEmpty(); closeSheet(); clearTimeout(saveT); saveT = setTimeout(saveNow, 600); }
$('#undo').onclick = () => { if (hist.length < 2) return; redoS.push(hist.pop()); restore(hist[hist.length - 1]); $('#undo').disabled = hist.length < 2; $('#redo').disabled = false; };
$('#redo').onclick = () => { if (!redoS.length) return; const s = redoS.pop(); hist.push(s); restore(s); $('#undo').disabled = false; $('#redo').disabled = !redoS.length; };
async function saveNow() {
  if (!P) return; clearTimeout(saveT);
  P.updated = Date.now(); P.dur = Eng.total;
  const f = P.clips[0] || P.overlays.find(o => o.mediaId);
  P.thumb = f && Eng.media[f.mediaId] ? Eng.media[f.mediaId].thumb : '';
  try { await DB.put('projects', clone(P)); } catch (e) { toast('সেভ হয়নি: ' + e.message); }
}
function updEmpty() { $('#empty').hidden = P.clips.length + P.overlays.length > 0; }
$('#empty').onclick = () => addMedia('main');

// ================= Selection helpers =================
function findSel() {
  if (!sel) return null;
  const list = sel.k === 'clip' ? P.clips : sel.k === 'ov' ? P.overlays : P.audios;
  return list.find(x => x.id === sel.id) || null;
}
function select(k, id) { sel = k ? { k, id } : null; closeSheet(); renderTL(); renderBar(); }
const layOf = c => Eng.lay.find(L => L.c === c);

// ================= Timeline =================
function lanes(items) {
  const ends = []; const out = new Map();
  [...items].sort((a, b) => a.start - b.start).forEach(it => {
    let l = ends.findIndex(e => e <= it.start + 0.001); if (l < 0) { l = ends.length; ends.push(0); }
    ends[l] = it.start + it.dur; out.set(it.id, l);
  });
  return [out, ends.length];
}
function renderTL() {
  if (!P) return;
  const pad = tl.clientWidth / 2, W = Eng.total * pps, s = findSel();
  let h = '';
  const step = pps >= 120 ? 1 : pps >= 50 ? 2 : pps >= 25 ? 5 : 10;
  for (let t = 0; t <= Eng.total + step; t += step) h += `<div class="ruler" style="left:${pad + t * pps}px">${fmt(t).slice(0, 5)}</div>`;
  const handles = '<div class="hd l" data-h="l"></div><div class="hd r" data-h="r"></div>';
  Eng.lay.forEach(L => {
    const c = L.c, m = Eng.media[c.mediaId] || {}, on = s === c;
    h += `<div class="it clip ${on ? 'sel' : ''}" data-k="clip" data-id="${c.id}" style="left:${pad + L.start * pps}px;width:${Math.max(4, L.dur * pps)}px;top:22px;background-image:url('${m.thumb || ''}')">${(c.speed || 1) !== 1 ? c.speed + 'x ' : ''}${fmt(L.dur)}${c.mute ? ' 🔇' : ''}${on ? handles : ''}</div>`;
    if (L.i > 0) h += `<button class="tr ${c.trans.type !== 'none' ? 'has' : ''}" data-tr="${c.id}" style="left:${pad + (L.start + L.td / 2) * pps - 11}px;top:36px">${c.trans.type !== 'none' ? '⧓' : '|'}</button>`;
  });
  h += `<button class="addm" data-add="1" style="left:${pad + W + 8}px;top:22px">＋</button>`;
  let y = 80;
  const [ol, on_] = lanes(P.overlays);
  P.overlays.forEach(o => {
    const on = s === o, lbl = o.type === 'media' ? (o.kind === 'video' ? '🎞 ' : '🖼 ') + esc((Eng.media[o.mediaId] || {}).name || '') : esc((o.text || '').split('\n')[0]);
    h += `<div class="it ${o.type} ${on ? 'sel' : ''}" data-k="ov" data-id="${o.id}" style="left:${pad + o.start * pps}px;width:${Math.max(4, o.dur * pps)}px;top:${y + ol.get(o.id) * 38}px">${o.type === 'text' ? 'T ' : ''}${lbl}${on ? handles : ''}</div>`;
  });
  y += on_ * 38 + (on_ ? 4 : 0);
  const [al, an] = lanes(P.audios);
  P.audios.forEach(a => {
    const on = s === a, m = Eng.media[a.mediaId] || {};
    h += `<div class="it ${a.voice ? 'voice' : 'audio'} ${on ? 'sel' : ''}" data-k="aud" data-id="${a.id}" style="left:${pad + a.start * pps}px;width:${Math.max(4, a.dur * pps)}px;top:${y + al.get(a.id) * 38}px">${a.voice ? '🎙 ' : '♪ '}${esc(m.name || '')}${a.mute ? ' 🔇' : ''}${on ? handles : ''}</div>`;
  });
  y += an * 38 + 10;
  tlIn.style.width = (W + pad * 2 + 70) + 'px'; tlIn.style.height = Math.max(y, 120) + 'px';
  tlIn.innerHTML = h;
  syncScroll();
}
function syncScroll() {
  const want = Eng.t * pps;
  if (Math.abs(tl.scrollLeft - want) > 1) tl.scrollLeft = want;
}
tl.addEventListener('scroll', () => {
  const nt = tl.scrollLeft / pps;
  if (Math.abs(nt - Eng.t) * pps > 1.5) { if (Eng.playing) { Eng.pause(); $('#playBtn').textContent = '▶'; } Eng.seek(nt); }
});
function zoom(k) { pps = Math.max(8, Math.min(400, pps * k)); renderTL(); }
$('#zIn').onclick = () => zoom(1.5); $('#zOut').onclick = () => zoom(1 / 1.5);
// pinch to zoom the timeline
(() => { let d0 = 0, p0 = 0; tl.addEventListener('touchstart', e => { if (e.touches.length === 2) { d0 = Math.abs(e.touches[0].clientX - e.touches[1].clientX); p0 = pps; } }, { passive: true });
  tl.addEventListener('touchmove', e => { if (e.touches.length === 2 && d0 > 10) { const d = Math.abs(e.touches[0].clientX - e.touches[1].clientX); const n = Math.max(8, Math.min(400, p0 * d / d0)); if (Math.abs(n - pps) > 2) { pps = n; renderTL(); } } }, { passive: true }); })();

tlIn.addEventListener('click', e => {
  if (tlIn._dragged) { tlIn._dragged = false; return; }
  const t = e.target.closest('[data-tr],[data-add],.it');
  if (!t) { if (sel) select(null); return; }
  if (t.dataset.add) return addMedia('main');
  if (t.dataset.tr) { select('clip', t.dataset.tr); return openPanel('trans'); }
  if (!(sel && sel.id === t.dataset.id)) select(t.dataset.k, t.dataset.id);
});
tlIn.addEventListener('pointerdown', e => {
  const it = e.target.closest('.it.sel'); if (!it) return;
  const h = e.target.dataset.h, o = findSel(); if (!o) return;
  if (!h && sel.k === 'clip') return;
  e.preventDefault();
  const x0 = e.clientX, orig = clone(o), media = Eng.media[o.mediaId] || {};
  let moved = false;
  const mv = ev => {
    const dx = (ev.clientX - x0) / pps; if (Math.abs(ev.clientX - x0) > 3) moved = true; if (!moved) return;
    const sp = o.speed || 1;
    if (sel.k === 'clip') {
      if (o.kind === 'image') { if (h === 'r') o.dur = Math.max(0.2, orig.dur + dx); else o.dur = Math.max(0.2, orig.dur - dx); }
      else if (h === 'l') o.in = Math.min(Math.max(0, orig.in + dx * sp), o.out - 0.1);
      else o.out = Math.max(Math.min(media.dur || orig.out, orig.out + dx * sp), o.in + 0.1);
    } else if (!h) o.start = Math.max(0, orig.start + dx);
    else if (h === 'r') {
      let d = Math.max(0.2, orig.dur + dx);
      if (sel.k === 'aud') d = Math.min(d, ((media.dur || 1e9) - o.in) / sp);
      o.dur = d;
    } else {
      let d = Math.min(dx, orig.dur - 0.2);
      if (sel.k === 'aud' || o.kind === 'video') d = Math.max(d, -orig.in / sp);
      d = Math.max(d, -orig.start);
      o.start = orig.start + d; o.dur = orig.dur - d;
      if (sel.k === 'aud' || o.kind === 'video') o.in = orig.in + d * sp;
    }
    live();
  };
  const up = () => { removeEventListener('pointermove', mv); removeEventListener('pointerup', up); removeEventListener('pointercancel', up); if (moved) { tlIn._dragged = true; setTimeout(() => tlIn._dragged = false, 50); commit(); } };
  addEventListener('pointermove', mv); addEventListener('pointerup', up); addEventListener('pointercancel', up);
});

// ================= Playback =================
$('#playBtn').onclick = () => { if (Eng.playing) Eng.pause(); else Eng.play(); $('#playBtn').textContent = Eng.playing ? '❚❚' : '▶'; };
Eng.onTick = t => { $('#time').textContent = fmt(t) + ' / ' + fmt(Eng.total); if (Eng.playing) syncScroll(); if (exporting) exportTick(t); };
Eng.onEnd = () => { $('#playBtn').textContent = '▶'; if (exporting) finishExport(); };
addEventListener('keydown', e => { if (P && e.code === 'Space' && !/INPUT|TEXTAREA/.test(document.activeElement.tagName)) { e.preventDefault(); $('#playBtn').click(); } });
addEventListener('resize', () => P && renderTL());
Eng.loop(cv);

// ================= Preview gestures (move, pinch, rotate) =================
(() => {
  const pts = new Map(); let g = null;
  const pos = e => { const r = cv.getBoundingClientRect(); return [(e.clientX - r.left) * cv.width / r.width, (e.clientY - r.top) * cv.height / r.height]; };
  cv.addEventListener('pointerdown', e => {
    if (!P) return; cv.setPointerCapture(e.pointerId); pts.set(e.pointerId, pos(e));
    if (pts.size === 1) {
      const [x, y] = pos(e); let hit = null;
      for (let i = P.overlays.length - 1; i >= 0; i--) { const o = P.overlays[i], b = Eng.boxes[o.id]; if (b && Eng.t >= o.start && Eng.t < o.start + o.dur && x >= b[0] && x <= b[2] && y >= b[1] && y <= b[3]) { hit = ['ov', o]; break; } }
      if (!hit) { const L = Eng.lay.filter(L => Eng.t >= L.start && Eng.t < L.end).pop(); if (L) hit = ['clip', L.c]; }
      if (!hit) { g = null; return; }
      if (!sel || sel.id !== hit[1].id) select(hit[0], hit[1].id);
      g = { o: hit[1], k: hit[0], x0: x, y0: y, ox: hit[1].x || 0, oy: hit[1].y || 0, moved: false };
    } else if (g && pts.size === 2) {
      const [a, b] = [...pts.values()];
      Object.assign(g, { d0: Math.hypot(a[0] - b[0], a[1] - b[1]), a0: Math.atan2(b[1] - a[1], b[0] - a[0]), s0: g.o.scale || 1, r0: g.o.rot || 0 });
    }
  });
  cv.addEventListener('pointermove', e => {
    if (!g || !pts.has(e.pointerId)) return; pts.set(e.pointerId, pos(e));
    if (pts.size === 1) {
      const [x, y] = pos(e); if (Math.hypot(x - g.x0, y - g.y0) > 4) g.moved = true; if (!g.moved) return;
      g.o.x = g.ox + (x - g.x0) / cv.width; g.o.y = g.oy + (y - g.y0) / cv.height;
    } else if (pts.size === 2 && g.d0) {
      const [a, b] = [...pts.values()]; g.moved = true;
      g.o.scale = Math.max(0.05, Math.min(10, g.s0 * Math.hypot(a[0] - b[0], a[1] - b[1]) / g.d0));
      let r = g.r0 + (Math.atan2(b[1] - a[1], b[0] - a[0]) - g.a0) * 180 / Math.PI;
      for (const snapA of [-180, -90, 0, 90, 180]) if (Math.abs(r - snapA) < 4) r = snapA;
      g.o.rot = Math.round(r);
    }
    Eng.need = true;
  });
  const end = e => { pts.delete(e.pointerId); if (!pts.size && g) { if (g.moved) commit(); g = null; } };
  cv.addEventListener('pointerup', end); cv.addEventListener('pointercancel', end);
  cv.addEventListener('wheel', e => { const o = findSel(); if (!o || sel.k === 'aud') return; e.preventDefault(); o.scale = Math.max(0.05, (o.scale || 1) * (e.deltaY < 0 ? 1.05 : 0.95)); Eng.need = true; clearTimeout(cv._w); cv._w = setTimeout(commit, 400); }, { passive: false });
})();

// ================= Bottom toolbar =================
const B = (icon, label, fn, cls = '') => `<button data-fn="${fn}" class="${cls}"><i>${icon}</i>${label}</button>`;
function renderBar() {
  const o = findSel(); let h = '';
  if (!o) h = B('🎞', 'মিডিয়া', 'addMain') + B('T', 'টেক্সট', 'addText') + B('😀', 'স্টিকার', 'stickers') + B('♪', 'মিউজিক', 'addAudio') + B('🎙', 'ভয়েস', 'voice') +
    B('🖼', 'ওভারলে', 'addOverlay') + B('✂', 'ভাগ', 'split') + B('📝', 'সাবটাইটেল', 'subs') + '<span class="sep"></span>' + B('▭', 'অনুপাত', 'canvas') + B('🎨', 'ব্যাকগ্রাউন্ড', 'canvas') +
    B('✨', 'সব ফিল্টার', 'filterAll') + B('📷', 'ফ্রেম সেভ', 'frame') + B('ℹ', 'সম্পর্কে', 'about');
  else if (sel.k === 'clip') h = B('✂', 'ভাগ', 'split') + B('⏩', 'গতি', 'speed') + B('🔊', 'ভলিউম', 'volume') + B('✨', 'ফিল্টার', 'filter') + B('☀', 'অ্যাডজাস্ট', 'adjust') +
    B('⤢', 'ট্রান্সফর্ম', 'transform') + B('🎥', 'মোশন', 'motion') + B('⧓', 'ট্রানজিশন', 'trans') + B('◐', 'ফেড', 'fade') +
    (o.kind === 'video' ? B('🎵', 'অডিও আলাদা', 'detach') + B('❄', 'ফ্রিজ', 'freeze') : B('⏱', 'সময়', 'imgDur')) +
    B('⇄', 'বদলান', 'replace') + B('⧉', 'কপি', 'dup') + B('◀', 'বামে', 'left') + B('▶', 'ডানে', 'right') + B('🗑', 'মুছুন', 'del', 'bad');
  else if (sel.k === 'ov' && o.type !== 'media') h = B('✎', 'এডিট', 'text') + B('🎨', 'স্টাইল', 'style') + B('✦', 'অ্যানিমেশন', 'anim') + B('⤢', 'অবস্থান', 'transform') +
    B('⏱', 'সময়', 'timing') + B('✂', 'ভাগ', 'split') + B('⧉', 'কপি', 'dup') + B('⬆', 'সামনে', 'front') + B('🗑', 'মুছুন', 'del', 'bad');
  else if (sel.k === 'ov') h = B('⤢', 'অবস্থান', 'transform') + B('✨', 'ফিল্টার', 'filter') + B('☀', 'অ্যাডজাস্ট', 'adjust') + B('🟩', 'ক্রোমা কী', 'chroma') + B('◯', 'আকৃতি', 'shape') +
    B('✦', 'অ্যানিমেশন', 'anim') + (o.kind === 'video' ? B('🔊', 'ভলিউম', 'volume') + B('⏩', 'গতি', 'speed') : '') + B('⏱', 'সময়', 'timing') + B('✂', 'ভাগ', 'split') + B('⧉', 'কপি', 'dup') + B('⬆', 'সামনে', 'front') + B('🗑', 'মুছুন', 'del', 'bad');
  else h = B('🔊', 'ভলিউম', 'volume') + B('⏩', 'গতি', 'speed') + B('✂', 'ভাগ', 'split') + B('⧉', 'কপি', 'dup') + B('🗑', 'মুছুন', 'del', 'bad');
  if (o) h = B('✕', 'বাতিল', 'desel') + '<span class="sep"></span>' + h;
  $('#bar').innerHTML = h;
}
$('#bar').onclick = e => { const b = e.target.closest('[data-fn]'); if (!b) return; const f = ACT[b.dataset.fn]; if (f) f(); else openPanel(b.dataset.fn); };

const ACT = {
  desel: () => select(null),
  addMain: () => addMedia('main'), addOverlay: () => addMedia('overlay'), addAudio: () => addMedia('audio'),
  addText: () => addText(), voice: () => recordVoice(), frame: () => saveFrame(), filterAll: () => { if (!P.clips.length) return toast('আগে ক্লিপ যোগ করুন'); sel = { k: 'clip', id: P.clips[0].id }; renderTL(); renderBar(); openPanel('filter'); },
  split, dup, del, freeze, detach, replace: () => addMedia('replace'),
  left: () => moveClip(-1), right: () => moveClip(1),
  front: () => { const o = findSel(); P.overlays = P.overlays.filter(x => x !== o).concat(o); commit(); toast('সবার সামনে আনা হয়েছে'); }
};

// ================= Media import =================
function pick(accept, multiple) {
  return new Promise(ok => { const f = $('#filePick'); f.value = ''; f.accept = accept; f.multiple = multiple; f.onchange = () => ok([...f.files]); f.click(); });
}
function kindOf(f) {
  const t = f.type || '', n = (f.name || '').toLowerCase();
  if (t.startsWith('video') || /\.(mp4|mov|webm|mkv|3gp|m4v)$/.test(n)) return 'video';
  if (t.startsWith('image') || /\.(jpe?g|png|gif|webp|bmp)$/.test(n)) return 'image';
  if (t.startsWith('audio') || /\.(mp3|m4a|aac|wav|ogg|opus|flac|amr)$/.test(n)) return 'audio';
  return '';
}
const wait = (el, ev, ms = 8000) => new Promise(ok => { let d = false; const f = () => { if (!d) { d = true; ok(); } }; el.addEventListener(ev, f, { once: true }); el.addEventListener('error', f, { once: true }); setTimeout(f, ms); });
async function probe(blob, kind) {
  const url = URL.createObjectURL(blob), info = { dur: 0, w: 0, h: 0, thumb: '' };
  const th = (src, w, h) => { const k = 160 / Math.max(w, h), c = document.createElement('canvas'); c.width = Math.max(1, w * k); c.height = Math.max(1, h * k); c.getContext('2d').drawImage(src, 0, 0, c.width, c.height); return c.toDataURL('image/jpeg', 0.7); };
  try {
    if (kind === 'image') { const i = new Image(); i.src = url; await wait(i, 'load'); info.w = i.naturalWidth; info.h = i.naturalHeight; if (info.w) info.thumb = th(i, info.w, info.h); }
    else {
      const v = document.createElement(kind === 'video' ? 'video' : 'audio'); v.preload = 'auto'; v.muted = true; v.src = url;
      await wait(v, 'loadedmetadata');
      if (!isFinite(v.duration)) { v.currentTime = 1e7; await wait(v, 'durationchange', 4000); }
      info.dur = isFinite(v.duration) ? v.duration : 0;
      if (kind === 'video') {
        info.w = v.videoWidth; info.h = v.videoHeight;
        v.currentTime = Math.min(1, info.dur / 3); await wait(v, 'seeked', 5000);
        if (v.videoWidth) info.thumb = th(v, v.videoWidth, v.videoHeight);
      }
      v.removeAttribute('src'); v.load();
    }
  } catch (e) { }
  URL.revokeObjectURL(url);
  return info;
}
async function importBlob(blob, name, kind) {
  const info = await probe(blob, kind);
  if (kind !== 'image' && !info.dur) throw new Error(name + ' পড়া যায়নি (ফরম্যাট সাপোর্টেড নয়)');
  if (kind === 'video' && !info.w) kind = 'audio';
  const m = Object.assign({ id: uid(), name, kind, blob, size: blob.size }, info);
  try { await DB.put('media', m); } catch (e) { toast('ফোনের জায়গা কম: ফাইলটি প্রজেক্টে স্থায়ীভাবে রাখা যায়নি'); }
  Eng.media[m.id] = Object.assign(m, { url: URL.createObjectURL(blob) });
  return m;
}
async function addMedia(where) {
  const accept = where === 'audio' ? 'audio/*,video/*' : where === 'main' || where === 'replace' ? 'video/*,image/*' : 'video/*,image/*';
  const files = await pick(accept, where !== 'replace'); if (!files.length) return;
  Eng.pause(); $('#playBtn').textContent = '▶';
  let idx = P.clips.length; const L = Eng.lay.find(L => Eng.t >= L.start && Eng.t < L.end); if (L && where === 'main') idx = L.i + 1;
  for (let i = 0; i < files.length; i++) {
    const f = files[i], kind = kindOf(f);
    busy(`যোগ হচ্ছে ${i + 1}/${files.length}: ${f.name}`, i / files.length);
    if (!kind) { toast(f.name + ': এই ধরনের ফাইল চলে না'); continue; }
    let m; try { m = await importBlob(f, f.name, where === 'audio' ? 'audio' : kind); } catch (e) { toast(e.message); continue; }
    if (where === 'replace') {
      const c = findSel(); if (!c) break;
      c.mediaId = m.id; c.kind = m.kind === 'image' ? 'image' : 'video';
      if (c.kind === 'video') { const len = (c.out - c.in) || m.dur; c.in = 0; c.out = Math.min(m.dur, len); } else c.dur = c.dur || 3;
      if (c.type === 'media') { c.in = 0; c.len = m.dur; }
    } else if (where === 'audio' || m.kind === 'audio') {
      const a = { id: uid(), mediaId: m.id, start: Eng.t, in: 0, dur: m.dur, vol: 1, speed: 1, fadeIn: 0, fadeOut: 0 };
      P.audios.push(a); sel = { k: 'aud', id: a.id };
    } else if (where === 'overlay') {
      const o = { id: uid(), type: 'media', kind: m.kind, mediaId: m.id, start: Eng.t, dur: m.kind === 'video' ? m.dur : 3, in: 0, len: m.dur, speed: 1, vol: 1, x: 0.5, y: 0.5, scale: 0.8, rot: 0, opacity: 1, filter: 'none', fstr: 100, adj: {}, animIn: 'fade', animOut: 'fade', animDur: 0.3 };
      P.overlays.push(o); sel = { k: 'ov', id: o.id };
    } else {
      const c = { id: uid(), mediaId: m.id, kind: m.kind, in: 0, out: m.dur, dur: 3, speed: 1, vol: 1, fit: 'fit', scale: 1, x: 0, y: 0, rot: 0, opacity: 1, filter: 'none', fstr: 100, adj: {}, trans: { type: 'none', dur: 0.5 }, motion: 'none' };
      P.clips.splice(idx++, 0, c);
    }
  }
  busy(false); commit();
}

// ================= Clip / item actions =================
function newText(over) {
  return Object.assign({ id: uid(), type: 'text', text: 'আপনার লেখা', start: Eng.t, dur: 3, x: 0.5, y: 0.5, scale: 1, rot: 0, opacity: 1, size: 72, color: '#ffffff', font: 'sans-serif', bold: true, stroke: 3, strokeColor: '#000000', shadow: true, bgOn: false, bgColor: '#000000', bgAlpha: 0.7, align: 'center', animIn: 'fade', animOut: 'fade', animDur: 0.4 }, over);
}
function addText() { const o = newText(); if (Eng.t >= Eng.total - 0.1 && Eng.total > 3) o.start = Math.max(0, Eng.total - 3); P.overlays.push(o); sel = { k: 'ov', id: o.id }; commit(); openPanel('text'); }
function split() {
  let o = findSel(), t = Eng.t;
  if (!o) { const L = Eng.lay.filter(L => t >= L.start && t < L.end).pop(); if (!L) return toast('প্লেহেড একটি ক্লিপের উপর রাখুন'); o = L.c; sel = { k: 'clip', id: o.id }; }
  if (sel.k === 'clip') {
    const L = layOf(o), loc = t - L.start;
    if (loc < 0.1 || loc > L.dur - 0.1) return toast('প্লেহেড ক্লিপের ভেতরে রাখুন');
    const b = clone(o); b.id = uid(); b.trans = { type: 'none', dur: 0.5 }; o.fadeOut = 0; b.fadeIn = 0;
    if (o.kind === 'image') { b.dur = o.dur - loc; o.dur = loc; } else { const s = o.in + loc * (o.speed || 1); o.out = s; b.in = s; }
    P.clips.splice(P.clips.indexOf(o) + 1, 0, b);
  } else {
    const loc = t - o.start; if (loc < 0.1 || loc > o.dur - 0.1) return toast('প্লেহেড আইটেমের ভেতরে রাখুন');
    const b = clone(o); b.id = uid(); b.start = t; b.dur = o.dur - loc; o.dur = loc;
    if (sel.k === 'aud' || o.kind === 'video') b.in = (o.in || 0) + loc * (o.speed || 1);
    if (sel.k === 'aud') { o.fadeOut = 0; b.fadeIn = 0; }
    (sel.k === 'ov' ? P.overlays : P.audios).push(b);
  }
  commit(); toast('ভাগ করা হয়েছে');
}
function dup() {
  const o = findSel(); if (!o) return; const b = clone(o); b.id = uid();
  if (sel.k === 'clip') P.clips.splice(P.clips.indexOf(o) + 1, 0, b);
  else { b.start = o.start + o.dur; (sel.k === 'ov' ? P.overlays : P.audios).push(b); }
  sel.id = b.id; commit(); toast('কপি হয়েছে');
}
function del() {
  const o = findSel(); if (!o) return;
  if (sel.k === 'clip') P.clips = P.clips.filter(x => x !== o); else if (sel.k === 'ov') P.overlays = P.overlays.filter(x => x !== o); else P.audios = P.audios.filter(x => x !== o);
  sel = null; closeSheet(); commit();
}
function moveClip(d) { const o = findSel(), i = P.clips.indexOf(o), j = i + d; if (j < 0 || j >= P.clips.length) return; P.clips.splice(i, 1); P.clips.splice(j, 0, o); commit(); }
function detach() {
  const c = findSel(), L = layOf(c); if (c.mute) return toast('এই ক্লিপের অডিও আগেই আলাদা/মিউট করা');
  const a = { id: uid(), mediaId: c.mediaId, start: L.start, in: c.in, dur: L.dur, vol: c.vol ?? 1, speed: c.speed || 1, fadeIn: 0, fadeOut: 0 };
  c.mute = true; P.audios.push(a); sel = { k: 'aud', id: a.id }; commit(); toast('অডিও আলাদা ট্র্যাকে নেওয়া হয়েছে');
}
async function freeze() {
  const c = findSel(), L = layOf(c);
  if (Eng.t < L.start || Eng.t >= L.end) return toast('প্লেহেড এই ক্লিপের উপর রাখুন');
  const e = Eng.els.get('c:' + c.id); if (!e || !e.el.videoWidth) return toast('ফ্রেম এখনো লোড হয়নি, একটু পরে চেষ্টা করুন');
  const k = document.createElement('canvas'); k.width = e.el.videoWidth; k.height = e.el.videoHeight; k.getContext('2d').drawImage(e.el, 0, 0);
  const blob = await new Promise(ok => k.toBlob(ok, 'image/jpeg', 0.93));
  const m = await importBlob(blob, 'ফ্রিজ ফ্রেম.jpg', 'image');
  const loc = Eng.t - L.start; let idx = P.clips.indexOf(c) + 1;
  if (loc > 0.1 && loc < L.dur - 0.1) { split(); }
  else if (loc <= 0.1) idx--;
  const f = Object.assign(clone(c), { id: uid(), mediaId: m.id, kind: 'image', dur: 2, trans: { type: 'none', dur: 0.5 }, motion: 'none', fadeIn: 0, fadeOut: 0 });
  P.clips.splice(idx, 0, f); sel = { k: 'clip', id: f.id }; commit(); toast('২ সেকেন্ডের ফ্রিজ ফ্রেম যোগ হয়েছে');
}

// ================= Voice recording =================
async function recordVoice() {
  if (!navigator.mediaDevices || !window.MediaRecorder) return toast('এই ডিভাইসে রেকর্ড সাপোর্ট নেই');
  let st; try { st = await navigator.mediaDevices.getUserMedia({ audio: { echoCancellation: true, noiseSuppression: true } }); } catch (e) { return toast('মাইক্রোফোনের অনুমতি দিন'); }
  const mime = ['audio/webm;codecs=opus', 'audio/mp4', 'audio/webm'].find(m => MediaRecorder.isTypeSupported(m)) || '';
  const rec = new MediaRecorder(st, mime ? { mimeType: mime } : {}), chunks = [], t0 = Eng.t, n0 = performance.now();
  rec.ondataavailable = e => e.data.size && chunks.push(e.data);
  let iv;
  rec.onstop = async () => {
    clearInterval(iv); st.getTracks().forEach(t => t.stop()); Eng.pause(); $('#playBtn').textContent = '▶';
    const secs = (performance.now() - n0) / 1000; busy('সেভ হচ্ছে…');
    const blob = new Blob(chunks, { type: rec.mimeType || 'audio/webm' });
    try {
      const n = P.audios.filter(a => a.voice).length + 1;
      const m = await importBlob(blob, 'ভয়েস ' + n, 'audio');
      const a = { id: uid(), mediaId: m.id, start: t0, in: 0, dur: Math.min(m.dur || secs, secs + 0.5), vol: 1.2, speed: 1, fadeIn: 0, fadeOut: 0, voice: true };
      P.audios.push(a); sel = { k: 'aud', id: a.id }; busy(false); commit();
    } catch (e) { busy(false); toast('রেকর্ড সেভ হয়নি: ' + e.message); }
  };
  rec.start(500);
  if (P.clips.length) { Eng.seek(t0); Eng.play(); $('#playBtn').textContent = '❚❚'; }
  busy('🎙 রেকর্ড হচ্ছে… 0.0s', 0, () => rec.state !== 'inactive' && rec.stop(), '⏹ থামান');
  iv = setInterval(() => { const s = (performance.now() - n0) / 1000; $('#busyTxt').textContent = '🎙 রেকর্ড হচ্ছে… ' + s.toFixed(1) + 's'; }, 200);
}

// ================= Sheet panels =================
function closeSheet() { $('#sheet').hidden = true; $('#tlWrap').style.removeProperty('--tlh'); curPanel = null; }
$('#shClose').onclick = () => closeSheet();
let curPanel = null;
const getP = (o, p) => p.split('.').reduce((a, k) => a == null ? a : a[k], o);
const setP = (o, p, v) => { const ks = p.split('.'), last = ks.pop(); const t = ks.reduce((a, k) => a[k] = a[k] ?? {}, o); t[last] = v; };
const tgt = path => path.startsWith('P.') ? [P, path.slice(2)] : [findSel(), path];
function rng(label, path, min, max, step, f = v => +(+v).toFixed(2)) {
  const [o, p] = tgt(path), v = getP(o, p) ?? (min < 0 ? 0 : min);
  return `<div class="f"><label>${label}<span data-out="${path}">${f(+v)}</span></label><input type="range" min="${min}" max="${max}" step="${step}" value="${v}" data-p="${path}" data-num="1" data-fmt="${encodeURIComponent(f.toString())}"></div>`;
}
const chk = (label, path) => { const [o, p] = tgt(path); return `<label class="row" style="flex:0"><input type="checkbox" data-p="${path}" ${getP(o, p) ? 'checked' : ''}> ${label}</label>`; };
const colr = (label, path, sw = ['#ffffff', '#000000', '#ffe000', '#ef4444', '#22c55e', '#3b82f6', '#a855f7', '#f97316', '#ec4899', '#22d3ee']) => {
  const [o, p] = tgt(path), v = getP(o, p) || '#ffffff';
  return `<div class="f"><label>${label}</label><div class="sw">${sw.map(c => `<button style="background:${c}" data-set="${path}" data-v='"${c}"'></button>`).join('')}<input type="color" value="${v}" data-p="${path}" style="width:46px;flex:none"></div></div>`;
};
const grid = (path, opts) => { const [o, p] = tgt(path), v = getP(o, p); return `<div class="grid">${Object.entries(opts).map(([k, l]) => `<button class="${String(v) === String(k) ? 'on' : ''}" data-set="${path}" data-v='${JSON.stringify(isNaN(k) || k === '' ? k : +k)}'>${l}</button>`).join('')}</div>`; };
const pct = v => Math.round(v * 100) + '%', sec = v => (+v).toFixed(1) + 's', deg = v => v + '°';

const PANELS = {
  canvas: () => ['ক্যানভাস', `<b>অনুপাত</b>${grid('P.ratio', Object.fromEntries(Object.keys(RATIOS).map(r => [r, r])))}
    <p><b>ব্যাকগ্রাউন্ড</b></p>${grid('P.bg.type', { color: 'রঙ', blur: 'ব্লার (ভিডিও থেকে)' })}${colr('রঙ', 'P.bg.color')}`],
  speed: () => ['গতি', `${grid('speed', { 0.25: '0.25x', 0.5: '0.5x', 0.75: '0.75x', 1: '1x', 1.5: '1.5x', 2: '2x', 3: '3x', 4: '4x' })}${rng('নিজের মতো', 'speed', 0.1, 8, 0.05, v => v + 'x')}<p class="mut small">গতি বদলালে ক্লিপের দৈর্ঘ্যও বদলায়। শব্দের পিচ ঠিক থাকে।</p>`],
  volume: () => { const o = findSel(); return ['ভলিউম', `${rng('ভলিউম', 'vol', 0, 3, 0.05, pct)}${chk('মিউট', 'mute')}${sel.k !== 'ov' ? rng('ফেড ইন', 'fadeIn', 0, 5, 0.1, sec) + rng('ফেড আউট', 'fadeOut', 0, 5, 0.1, sec) : ''}${sel.k === 'clip' ? '<p class="mut small">ক্লিপের ফেড ছবি ও শব্দ দুটোতেই কাজ করে।</p>' : ''}<button data-fn2="volAll">সব ক্লিপে এই ভলিউম</button>`]; },
  fade: () => ['ফেড ইন / আউট', rng('শুরুতে ফেড ইন', 'fadeIn', 0, 5, 0.1, sec) + rng('শেষে ফেড আউট', 'fadeOut', 0, 5, 0.1, sec)],
  filter: () => ['ফিল্টার', `<div class="fprev">${Object.entries(FILTERS).map(([k, [l]]) => `<button class="${findSel().filter === k ? 'on' : ''}" data-set="filter" data-v='"${k}"'><canvas data-fp="${k}" width="70" height="70"></canvas>${l}</button>`).join('')}</div>${rng('তীব্রতা', 'fstr', 0, 100, 1, v => v + '%')}<button data-fn2="filterAll">সব ক্লিপে এই ফিল্টার</button>`],
  adjust: () => ['অ্যাডজাস্ট', rng('উজ্জ্বলতা', 'adj.bri', -100, 100, 1) + rng('কনট্রাস্ট', 'adj.con', -100, 100, 1) + rng('স্যাচুরেশন', 'adj.sat', -100, 100, 1) + rng('উষ্ণতা', 'adj.temp', -100, 100, 1) +
    rng('রঙ (হিউ)', 'adj.hue', -180, 180, 1, deg) + rng('ব্লার', 'adj.blur', 0, 30, 0.5) + (sel.k === 'clip' ? rng('ভিনিয়েট', 'adj.vig', 0, 100, 1) : '') + '<div class="row"><button data-fn2="adjReset">রিসেট</button><button data-fn2="adjAll">সব ক্লিপে</button></div>'],
  transform: () => {
    const o = findSel();
    if (sel.k === 'clip') return ['ট্রান্সফর্ম', `${grid('fit', { fit: 'পুরো দেখান (Fit)', fill: 'ভরাট (Fill/Crop)' })}${rng('জুম', 'scale', 0.2, 5, 0.01, pct)}${rng('ডানে-বামে', 'x', -1, 1, 0.01)}${rng('উপরে-নিচে', 'y', -1, 1, 0.01)}${rng('ঘোরানো', 'rot', -180, 180, 1, deg)}${rng('অস্বচ্ছতা', 'opacity', 0, 1, 0.01, pct)}
      <div class="row"><button data-fn2="rot90">↻ ৯০°</button><button data-fn2="flipH">⇋ উল্টান</button><button data-fn2="flipV">⇵ উল্টান</button><button data-fn2="resetT">রিসেট</button></div><p class="mut small">প্রিভিউতে আঙুল দিয়ে টেনে সরান, দুই আঙুলে জুম ও ঘোরান।</p>`];
    return ['অবস্থান', `<div class="grid"><button data-fn2="posTop">উপরে</button><button data-fn2="posMid">মাঝে</button><button data-fn2="posBot">নিচে</button></div>${rng('ডানে-বামে', 'x', -0.2, 1.2, 0.005)}${rng('উপরে-নিচে', 'y', -0.2, 1.2, 0.005)}${rng('সাইজ', 'scale', 0.1, 6, 0.01, pct)}${rng('ঘোরানো', 'rot', -180, 180, 1, deg)}${rng('অস্বচ্ছতা', 'opacity', 0, 1, 0.01, pct)}<p class="mut small">প্রিভিউতে টেনে সরান, দুই আঙুলে সাইজ ও ঘোরানো।</p>`];
  },
  motion: () => ['মোশন (ক্যামেরা নড়াচড়া)', grid('motion', MOTIONS)],
  trans: () => { const o = findSel(), i = P.clips.indexOf(o); if (i < 1) return ['ট্রানজিশন', '<p class="mut">প্রথম ক্লিপের আগে ট্রানজিশন হয় না। দুই ক্লিপের মাঝের | বোতাম চাপুন।</p>'];
    return ['ট্রানজিশন (আগের ক্লিপ থেকে)', `${grid('trans.type', TRANSITIONS)}${rng('সময়', 'trans.dur', 0.1, 2, 0.05, sec)}<button data-fn2="transAll">সব ক্লিপে এই ট্রানজিশন</button>`]; },
  imgDur: () => ['ছবির সময়', rng('কত সেকেন্ড', 'dur', 0.2, 30, 0.1, sec)],
  timing: () => ['সময়', rng('শুরু', 'start', 0, Math.max(1, Eng.total), 0.05, sec) + rng('কতক্ষণ', 'dur', 0.2, Math.max(10, Eng.total), 0.05, sec) + '<button data-fn2="fullLen">পুরো ভিডিও জুড়ে</button>'],
  text: () => ['টেক্সট', `<textarea data-p="text" rows="3">${esc(findSel().text)}</textarea><p class="mut small">একাধিক লাইনের জন্য Enter চাপুন।</p>
    <b>দ্রুত স্টাইল</b><div class="grid">${Object.keys(STYLES).map(k => `<button data-style="${k}">${k}</button>`).join('')}</div>${rng('সাইজ', 'size', 12, 300, 1)}${colr('রঙ', 'color')}`],
  style: () => ['স্টাইল', `<b>ফন্ট</b>${grid('font', FONTS)}<div class="row" style="margin:8px 0">${chk('বোল্ড', 'bold')}${chk('ইটালিক', 'italic')}${chk('শ্যাডো', 'shadow')}${chk('গ্লো', 'glow')}</div>
    ${grid('align', { left: '⟸ বামে', center: 'মাঝে', right: 'ডানে ⟹' })}${rng('আউটলাইন', 'stroke', 0, 12, 0.5)}${colr('আউটলাইনের রঙ', 'strokeColor')}
    <div class="row" style="margin-top:8px">${chk('পেছনে বক্স', 'bgOn')}</div>${colr('বক্সের রঙ', 'bgColor')}${rng('বক্সের অস্বচ্ছতা', 'bgAlpha', 0, 1, 0.01, pct)}${rng('লেখার অস্বচ্ছতা', 'opacity', 0, 1, 0.01, pct)}`],
  anim: () => ['অ্যানিমেশন', `<b>ঢোকার সময়</b>${grid('animIn', ANIMS)}<p><b>বের হওয়ার সময়</b></p>${grid('animOut', Object.fromEntries(Object.entries(ANIMS).filter(([k]) => k !== 'type')))}${rng('অ্যানিমেশনের সময়', 'animDur', 0.1, 2, 0.05, sec)}`],
  chroma: () => ['ক্রোমা কী (গ্রিন স্ক্রিন)', `${chk('ব্যাকগ্রাউন্ড সরান', 'key')}${grid('keyColor', { '#00ff00': 'সবুজ', '#0000ff': 'নীল', '#ffffff': 'সাদা', '#000000': 'কালো' })}${colr('অথবা রঙ বাছুন', 'keyColor', [])}${rng('সহনশীলতা', 'keyTol', 5, 90, 1)}`],
  shape: () => ['আকৃতি', `<div class="row">${chk('গোল (বৃত্ত)', 'round')}${chk('বর্ডার', 'border')}${chk('আয়না', 'flipH')}</div>${colr('বর্ডারের রঙ', 'borderColor')}`],
  stickers: () => ['স্টিকার', `<div class="emo">${EMOJI.map(e => `<button data-emo="${e}">${e}</button>`).join('')}</div>`],
  subs: () => ['সাবটাইটেল', `<p class="mut">SRT ফাইল থেকে সাবটাইটেল বসান, অথবা আপনার টেক্সটগুলো SRT হিসেবে সেভ করুন।</p><div class="row"><button data-fn2="srtIn">SRT ইমপোর্ট</button><button data-fn2="srtOut">SRT এক্সপোর্ট</button></div>
    <p class="mut small">দ্রুত ক্যাপশন: নিচের ঘরে প্রতি লাইনে একটি ক্যাপশন লিখুন। প্লেহেড থেকে প্রতিটি নির্দিষ্ট সময় ধরে বসবে।</p><textarea id="capTxt" rows="4" placeholder="প্রথম লাইন&#10;দ্বিতীয় লাইন"></textarea>${rng('প্রতিটি ক্যাপশন (সেকেন্ড)', 'P.capDur', 0.5, 10, 0.5, sec)}<button class="pri" data-fn2="caps">ক্যাপশন বসান</button>`],
  about: () => ['সম্পর্কে', `<p><b>Syed ভিডিও এডিটর</b> — সম্পূর্ণ ফ্রি, কোনো ওয়াটারমার্ক বা বিজ্ঞাপন নেই, ইন্টারনেট লাগে না।</p>
    <p class="mut small">এক্সপোর্ট রিয়েল-টাইমে হয় (১ মিনিটের ভিডিওতে প্রায় ১ মিনিট)। এক্সপোর্টের সময় স্ক্রিন চালু রাখুন ও অ্যাপ থেকে বের হবেন না। ফরম্যাট: ${recMime().includes('mp4') ? 'MP4' : 'WebM'}</p>
    <p class="mut small">Developed by Syed MD Shad / Shad.Linux@Gmail.Com / +8801756684429</p>`],
  export: () => ['এক্সপোর্ট', `<b>রেজোলিউশন</b>${grid('P.exp.res', { 480: '480p', 720: '720p', 1080: '1080p', 1440: '2K' })}<p><b>ফ্রেম রেট</b></p>${grid('P.exp.fps', { 24: '24', 25: '25', 30: '30', 50: '50', 60: '60' })}
    <p><b>কোয়ালিটি</b></p>${grid('P.exp.q', { 1: 'কম (ছোট ফাইল)', 2: 'ভালো', 3: 'উচ্চ', 4: 'সর্বোচ্চ' })}
    <p class="mut small">দৈর্ঘ্য ${fmt(Eng.total)} · ফরম্যাট ${recMime().includes('mp4') ? 'MP4' : 'WebM'} · আনুমানিক ${(bitrate() * Eng.total / 8 / 1048576 + Eng.total * 0.024).toFixed(1)} MB · সময় লাগবে প্রায় ${fmt(Eng.total)}</p>
    <button class="pri big" data-fn2="doExport">🎬 ভিডিও এক্সপোর্ট</button><div class="row" style="margin-top:8px"><button data-fn2="doAudio">♪ শুধু অডিও</button><button data-fn2="frame">📷 এই ফ্রেম ছবি</button></div>`]
};
const STYLES = {
  'ক্লাসিক': { color: '#ffffff', stroke: 3, strokeColor: '#000000', bgOn: false, shadow: true, glow: false },
  'হলুদ ক্যাপশন': { color: '#ffe000', stroke: 4, strokeColor: '#000000', bgOn: false, bold: true, shadow: true, glow: false },
  'কালো বক্স': { color: '#ffffff', stroke: 0, bgOn: true, bgColor: '#000000', bgAlpha: 0.7, shadow: false, glow: false },
  'সাদা বক্স': { color: '#111111', stroke: 0, bgOn: true, bgColor: '#ffffff', bgAlpha: 0.95, shadow: false, glow: false },
  'লাল ব্যানার': { color: '#ffffff', stroke: 0, bgOn: true, bgColor: '#e11d48', bgAlpha: 1, bold: true, shadow: false, glow: false },
  'নিয়ন': { color: '#22d3ee', stroke: 0, bgOn: false, shadow: false, glow: true },
  'সোনালি': { color: '#fbbf24', stroke: 2, strokeColor: '#7c2d12', bgOn: false, shadow: true, glow: false, bold: true },
  'সবুজ বক্স': { color: '#ffffff', stroke: 0, bgOn: true, bgColor: '#15803d', bgAlpha: 0.9, shadow: false, glow: false }
};
const EMOJI = '😀 😂 🤣 😍 🥰 😎 🤩 😭 😡 😱 🤔 🙏 👍 👏 🙌 💪 👉 👈 👆 👇 ❤️ 💔 🔥 ✨ ⭐ 🌟 💯 ✅ ❌ ⚠️ ❓ ❗ 🎉 🎁 🎂 🏆 🥇 💰 💵 📌 📍 🔔 📢 💡 🕌 🌙 ☪️ 🤲 📿 🕋 🌹 🌸 🌺 🍀 🌈 ☀️ ⚡ 💧 🌊 🚀 ✈️ 🚗 🏠 📱 💻 🎬 🎵 🎶 📷 👀 💬 💭 🗯️ ➡️ ⬅️ ⬆️ ⬇️ 🔴 🟢 🔵 🟡'.split(' ');

function openPanel(name) {
  const f = PANELS[name]; if (!f) return;
  if (name !== 'canvas' && name !== 'stickers' && name !== 'subs' && name !== 'about' && name !== 'export' && !findSel()) return toast('আগে একটি আইটেম বাছুন');
  const [title, body] = f(); curPanel = name;
  $('#shTitle').textContent = title; $('#shBody').innerHTML = body; $('#sheet').hidden = false;
  $('#tlWrap').style.setProperty('--tlh', '120px');
  if (name === 'filter') drawFilterPreviews();
}
const refresh = () => { if (curPanel) { const y = $('#sheet').scrollTop; openPanel(curPanel); $('#sheet').scrollTop = y; } };
function applyVal(path, v) {
  const [o, p] = tgt(path); if (!o) return;
  if (p === 'speed') { const old = o.speed || 1; o.speed = v; if (sel.k === 'aud') o.dur = o.dur * old / v; }
  else setP(o, p, v);
  if (path === 'P.ratio') sizeCanvas();
}
$('#shBody').addEventListener('input', e => {
  const el = e.target, path = el.dataset.p; if (!path) return;
  const v = el.type === 'checkbox' ? el.checked : el.dataset.num ? +el.value : el.value;
  applyVal(path, v);
  const out = $(`[data-out="${CSS.escape(path)}"]`); if (out) { try { out.textContent = eval(decodeURIComponent(el.dataset.fmt))(v); } catch (x) { out.textContent = v; } }
  live();
});
$('#shBody').addEventListener('change', e => { if (e.target.dataset.p) commit(); });
$('#shBody').addEventListener('click', e => {
  const b = e.target.closest('button'); if (!b) return; const d = b.dataset, o = findSel();
  if (d.set) { applyVal(d.set, JSON.parse(d.v)); commit(); refresh(); }
  if (d.style) { Object.assign(o, STYLES[d.style]); commit(); }
  if (d.emo) { const s = newText({ type: 'sticker', text: d.emo, size: 160, stroke: 0, shadow: false, bold: false, animIn: 'pop', animOut: 'fade', animDur: 0.4 }); P.overlays.push(s); sel = { k: 'ov', id: s.id }; commit(); closeSheet(); }
  if (d.fn2 && FN2[d.fn2]) FN2[d.fn2](o);
});
const FN2 = {
  volAll: o => { P.clips.forEach(c => c.vol = o.vol); commit(); toast('সব ক্লিপে প্রয়োগ হয়েছে'); },
  filterAll: o => { P.clips.forEach(c => { c.filter = o.filter; c.fstr = o.fstr; }); commit(); toast('সব ক্লিপে প্রয়োগ হয়েছে'); },
  adjReset: o => { o.adj = {}; commit(); refresh(); },
  adjAll: o => { P.clips.forEach(c => c.adj = clone(o.adj || {})); commit(); toast('সব ক্লিপে প্রয়োগ হয়েছে'); },
  transAll: o => { P.clips.forEach((c, i) => { if (i) c.trans = clone(o.trans); }); commit(); toast('সব ক্লিপে প্রয়োগ হয়েছে'); },
  rot90: o => { o.rot = ((o.rot || 0) + 90 + 180) % 360 - 180; commit(); refresh(); },
  flipH: o => { o.flipH = !o.flipH; commit(); }, flipV: o => { o.flipV = !o.flipV; commit(); },
  resetT: o => { Object.assign(o, { scale: 1, x: 0, y: 0, rot: 0, flipH: false, flipV: false, opacity: 1 }); commit(); refresh(); },
  posTop: o => { o.x = 0.5; o.y = 0.15; commit(); refresh(); }, posMid: o => { o.x = 0.5; o.y = 0.5; commit(); refresh(); }, posBot: o => { o.x = 0.5; o.y = 0.82; commit(); refresh(); },
  fullLen: o => { o.start = 0; o.dur = Math.max(0.2, Eng.lay.length ? Eng.lay[Eng.lay.length - 1].end : Eng.total); commit(); refresh(); },
  srtIn: () => importSrt(), srtOut: () => exportSrt(), caps: () => quickCaps(),
  doExport: () => exportVideo(false), doAudio: () => exportVideo(true), frame: () => saveFrame()
};
function drawFilterPreviews() {
  const o = findSel(), m = Eng.media[o.mediaId]; if (!m || !m.thumb) return;
  const i = new Image(); i.onload = () => document.querySelectorAll('[data-fp]').forEach(c => {
    const x = c.getContext('2d'), k = Math.max(70 / i.width, 70 / i.height);
    x.filter = Eng.filterOf({ filter: c.dataset.fp, fstr: 100 }, 70);
    x.drawImage(i, (70 - i.width * k) / 2, (70 - i.height * k) / 2, i.width * k, i.height * k);
  }); i.src = m.thumb;
}

// ================= Subtitles =================
const srtTime = s => { const m = s.trim().match(/(\d+):(\d+):(\d+)[,.](\d+)/); return m ? +m[1] * 3600 + +m[2] * 60 + +m[3] + +m[4].padEnd(3, '0').slice(0, 3) / 1000 : 0; };
const capStyle = () => ({ y: 0.82, size: 54, color: '#ffffff', stroke: 0, bgOn: true, bgColor: '#000000', bgAlpha: 0.65, shadow: false, animIn: 'none', animOut: 'none' });
async function importSrt() {
  const [f] = await pick('.srt,.vtt,text/*', false); if (!f) return;
  const txt = await f.text(); let n = 0;
  for (const blk of txt.replace(/\r/g, '').split(/\n\n+/)) {
    const lines = blk.split('\n').filter(Boolean), ti = lines.findIndex(l => l.includes('-->')); if (ti < 0) continue;
    const [a, b] = lines[ti].split('-->'), s = srtTime(a), e = srtTime(b), text = lines.slice(ti + 1).join('\n').replace(/<[^>]+>/g, '');
    if (e > s && text) { P.overlays.push(newText(Object.assign(capStyle(), { text, start: s, dur: e - s }))); n++; }
  }
  commit(); closeSheet(); toast(n + 'টি সাবটাইটেল বসানো হয়েছে');
}
function exportSrt() {
  const ts = t => { const ms = Math.round(t * 1000), h = Math.floor(ms / 3600000), m = Math.floor(ms / 60000) % 60, s = Math.floor(ms / 1000) % 60; return `${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')},${String(ms % 1000).padStart(3, '0')}`; };
  const items = P.overlays.filter(o => o.type === 'text').sort((a, b) => a.start - b.start);
  if (!items.length) return toast('কোনো টেক্সট নেই');
  const srt = items.map((o, i) => `${i + 1}\n${ts(o.start)} --> ${ts(o.start + o.dur)}\n${o.text}\n`).join('\n');
  saveBlob(new Blob([srt], { type: 'text/plain' }), P.name + '.srt');
}
function quickCaps() {
  const lines = ($('#capTxt').value || '').split('\n').map(s => s.trim()).filter(Boolean); if (!lines.length) return toast('লেখা দিন');
  const d = P.capDur || 2.5; let t = Eng.t;
  lines.forEach(l => { P.overlays.push(newText(Object.assign(capStyle(), { text: l, start: t, dur: d }))); t += d; });
  commit(); closeSheet(); toast(lines.length + 'টি ক্যাপশন বসানো হয়েছে');
}

// ================= Saving files =================
async function saveBlob(blob, name) {
  if (Native && Native.mediaBegin) {
    if (!Native.mediaBegin(name, blob.type || 'application/octet-stream')) return toast('সেভ শুরু করা যায়নি');
    const CH = 384 * 1024;
    for (let i = 0; i < blob.size; i += CH) {
      const b64 = await new Promise(ok => { const r = new FileReader(); r.onload = () => ok(r.result.slice(r.result.indexOf(',') + 1)); r.readAsDataURL(blob.slice(i, i + CH)); });
      if (!Native.mediaChunk(b64)) return toast('সেভ করতে সমস্যা হয়েছে');
      if (blob.size > CH * 4) busy('গ্যালারিতে সেভ হচ্ছে…', i / blob.size);
    }
    const where = Native.mediaEnd(); busy(false);
    toast(where ? 'সেভ হয়েছে: ' + where : 'সেভ হয়নি', 5000); return;
  }
  const a = document.createElement('a'); a.href = URL.createObjectURL(blob); a.download = name; document.body.appendChild(a); a.click(); a.remove();
  setTimeout(() => URL.revokeObjectURL(a.href), 60000); toast('ডাউনলোড হয়েছে: ' + name);
}
const safeName = s => (s || 'video').replace(/[^\p{L}\p{M}\p{N} ._-]/gu, '').trim() || 'video';
async function saveFrame() {
  if (!Eng.total) return toast('আগে কিছু যোগ করুন');
  Eng.pause(); const keep = [cv.width, cv.height]; sizeCanvas(P.exp.res || 1080); Eng.sync(Eng.t);
  await new Promise(r => setTimeout(r, 400)); Eng.draw(cv, Eng.t);
  const blob = await new Promise(ok => cv.toBlob(ok, 'image/png'));
  cv.width = keep[0]; cv.height = keep[1]; Eng.need = true;
  saveBlob(blob, safeName(P.name) + ' ' + fmt(Eng.t).replace(':', '-') + '.png');
}

// ================= Export =================
let exporting = null;
function recMime(audioOnly) {
  if (!window.MediaRecorder) return '';
  const list = audioOnly ? ['audio/mp4;codecs=mp4a.40.2', 'audio/mp4', 'audio/webm;codecs=opus', 'audio/webm']
    : ['video/mp4;codecs=avc1.640028,mp4a.40.2', 'video/mp4;codecs=avc1.4d002a,mp4a.40.2', 'video/mp4;codecs=avc1,mp4a', 'video/mp4', 'video/webm;codecs=vp9,opus', 'video/webm;codecs=vp8,opus', 'video/webm'];
  return list.find(m => MediaRecorder.isTypeSupported(m)) || '';
}
function bitrate() { const e = P.exp, [a, b] = RATIOS[P.ratio]; const px = e.res * e.res * Math.max(a, b) / Math.min(a, b); return Math.round(px * e.fps * [0, 0.05, 0.09, 0.14, 0.22][e.q || 2]); }
async function exportVideo(audioOnly) {
  if (!Eng.total) return toast('আগে ভিডিও বা ছবি যোগ করুন');
  if (!window.MediaRecorder || !cv.captureStream) return toast('এই ডিভাইসে এক্সপোর্ট সাপোর্ট নেই');
  const mime = recMime(audioOnly); closeSheet(); Eng.pause(); Eng.ensureAC(); await saveNow();
  if (!Eng.ac) return toast('অডিও চালু করা যায়নি');
  Native && Native.keepAwake && Native.keepAwake(true);
  if (!audioOnly) sizeCanvas(P.exp.res);
  Eng.recDest = Eng.ac.createMediaStreamDestination(); Eng.master.connect(Eng.recDest);
  const stream = new MediaStream();
  if (!audioOnly) cv.captureStream(P.exp.fps).getVideoTracks().forEach(t => stream.addTrack(t));
  Eng.recDest.stream.getAudioTracks().forEach(t => stream.addTrack(t));
  const opt = { audioBitsPerSecond: 192000 }; if (mime) opt.mimeType = mime; if (!audioOnly) opt.videoBitsPerSecond = bitrate();
  let rec; try { rec = new MediaRecorder(stream, opt); } catch (e) { cleanupExport(); return toast('এক্সপোর্ট শুরু হয়নি: ' + e.message); }
  const chunks = []; rec.ondataavailable = e => e.data.size && chunks.push(e.data);
  exporting = { rec, chunks, audioOnly, cancelled: false, started: performance.now() };
  busy('প্রস্তুত হচ্ছে…', 0, () => { exporting.cancelled = true; Eng.pause(); finishExport(); });
  Eng.seek(0); Eng.sync(0); await new Promise(r => setTimeout(r, 900));
  if (!exporting || exporting.cancelled) return;
  rec.start(1000); Eng.play();
}
function exportTick(t) {
  const el = (performance.now() - exporting.started) / 1000;
  busy(`${exporting.audioOnly ? 'অডিও' : 'ভিডিও'} তৈরি হচ্ছে… ${Math.round(t / Eng.total * 100)}% (${fmt(t)} / ${fmt(Eng.total)})\nস্ক্রিন চালু রাখুন`, t / Eng.total, $('#busyCancel').onclick);
}
function cleanupExport() {
  try { Eng.master.disconnect(Eng.recDest); } catch (e) { }
  Eng.recDest = null; sizeCanvas(); Native && Native.keepAwake && Native.keepAwake(false);
}
function finishExport() {
  const x = exporting; if (!x) return; exporting = null;
  x.rec.onstop = async () => {
    cleanupExport();
    if (x.cancelled) { busy(false); return toast('এক্সপোর্ট বাতিল হয়েছে'); }
    const type = x.rec.mimeType || (x.audioOnly ? 'audio/webm' : 'video/webm');
    const ext = type.includes('mp4') ? (x.audioOnly ? 'm4a' : 'mp4') : 'webm';
    const blob = new Blob(x.chunks, { type: type.split(';')[0] });
    busy('সেভ হচ্ছে…', 1);
    await saveBlob(blob, safeName(P.name) + ' ' + new Date().toISOString().slice(0, 16).replace(/[T:]/g, '-') + '.' + ext);
    busy(false);
  };
  if (x.rec.state !== 'inactive') setTimeout(() => x.rec.state !== 'inactive' && x.rec.stop(), x.cancelled ? 0 : 250); else x.rec.onstop();
}
$('#exportBtn').onclick = () => openPanel('export');

renderHome();
