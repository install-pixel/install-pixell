// History: pick a range among dates that actually have photos, then play a morphing film of it.
import { t, fmtDate } from './i18n.js';
import * as store from './store.js';
import { settings, saveSettings, tracks, trackItems, todayKey } from './store.js';
import { h, icon, bottomBar, sideBtn, bigBtn, iconBtn, pushScreen, back, toast } from './ui.js';
import { Stage } from './stage.js';
import { thumbUrl } from './thumbs.js';
import { ensureAnalyzed } from './photos.js';

export function openHistory(track) {
  let items = [];
  let start = 0, end = 0, picking = 0; // picking: 0 = next tap sets start, 1 = next tap sets end
  if (!tracks().includes(track)) track = tracks()[0];

  const title = h('div', { class: 'cap-title' }, h('b', {}, t('historyTitle')), h('span', { class: 'range-txt' }));
  const trackBtn = h('button', { class: 'chip sm', onclick: () => { track = track === 'face' ? 'body' : 'face'; load(); } });
  const top = h('div', { class: 'top' },
    h('div', { class: 'tl' }, iconBtn('back', () => back(), { 'aria-label': t('back') })),
    h('div', { class: 'tc' }, title),
    h('div', { class: 'tr' }, tracks().length > 1 ? trackBtn : ''));
  const canvas = h('canvas', { class: 'view' });
  const presets = h('div', { class: 'presets' });
  const hint = h('div', { class: 'pick-hint' }, t('pickRange'));
  const frame = h('div', { class: 'frame' }, canvas, h('div', { class: 'frame-top' }, presets, hint));
  const dates = h('div', { class: 'dates' });
  const strip = h('div', { class: 'strip' }, dates);
  const playBtn = bigBtn('play', () => play(), { class: 'big play' });
  const el = h('div', { class: 'screen history' }, top, h('div', { class: 'stage' }, frame), strip, bottomBar('', playBtn, ''));
  const stage = new Stage(canvas);
  stage.overlayTop = false;

  function load() {
    trackBtn.textContent = t(track);
    items = trackItems(track).map((it, i) => ({ ...it, index: i }));
    start = 0; end = Math.max(0, items.length - 1); picking = 0;
    stage.setItems(items, end);
    renderPresets(); renderDates(); update();
    requestAnimationFrame(() => { dates.scrollLeft = dates.scrollWidth; });
  }
  function renderPresets() {
    presets.innerHTML = '';
    const today = todayKey();
    const ago = n => { const d = new Date(); d.setDate(d.getDate() - n); return todayKey(d); };
    for (const [key, from] of [['all', null], ['last7', ago(6)], ['last30', ago(29)], ['last365', ago(364)]]) {
      presets.append(h('button', { class: 'chip glass', onclick: () => {
        if (!items.length) return;
        let s = from ? items.findIndex(it => it.date >= from && it.date <= today) : 0;
        if (s < 0) s = items.length - 1;
        start = s; end = items.length - 1; picking = 0;
        stage.setPos(end); update();
      } }, t(key)));
    }
  }
  function renderDates() {
    dates.innerHTML = '';
    items.forEach((it, i) => {
      const img = h('img', { alt: '', draggable: 'false' });
      thumbUrl(it.photo).then(u => { if (u) img.src = u; });
      dates.append(h('button', { class: 'dt', onclick: () => tap(i) }, h('div', { class: 'dt-img' }, img),
        h('span', {}, fmtDate(it.date, { day: 'numeric', month: 'short' }))));
    });
  }
  function tap(i) {
    if (picking === 0) { start = i; end = i; picking = 1; }
    else { if (i < start) { end = start; start = i; } else end = i; picking = 0; }
    stage.setPos(i);
    update();
  }
  function update() {
    [...dates.children].forEach((n, i) => {
      n.classList.toggle('in', i >= start && i <= end);
      n.classList.toggle('edge', i === start || i === end);
    });
    const n = items.length ? end - start + 1 : 0;
    title.querySelector('.range-txt').textContent = items.length
      ? t('rangeInfo', { from: fmtDate(items[start].date, { day: 'numeric', month: 'short' }), to: fmtDate(items[end].date, { day: 'numeric', month: 'short', year: 'numeric' }), n })
      : '';
    playBtn.classList.toggle('dim', n < 2);
  }
  function play() {
    const sel = items.slice(start, end + 1);
    if (sel.length < 2) { toast(t('needTwo')); return; }
    openPlayer(track, sel.map(it => it.date));
  }

  pushScreen({ el, onShow: () => stage.activate(), destroy: () => stage.destroy() });
  load();
}

// ---------------- Player ----------------
const SPEEDS = [0.5, 1, 2, 4];
export function openPlayer(track, dateList) {
  const set = new Set(dateList);
  let items = [];
  const speedBtn = h('button', { class: 'chip sm', onclick: () => {
    const i = SPEEDS.indexOf(settings.speed); settings.speed = SPEEDS[(i + 1) % SPEEDS.length]; saveSettings(); speedBtn.textContent = settings.speed + '×';
  } }, settings.speed + '×');
  const title = h('div', { class: 'cap-title' }, h('b', {}, t(track)), h('span', {}, fmtDate(dateList[0]) + ' — ' + fmtDate(dateList[dateList.length - 1])));
  const top = h('div', { class: 'top' },
    h('div', { class: 'tl' }, iconBtn('back', () => back(), { 'aria-label': t('back') })),
    h('div', { class: 'tc' }, title),
    h('div', { class: 'tr' }, speedBtn));
  const canvas = h('canvas', { class: 'view' });
  const prep = h('div', { class: 'prep show' }, h('div', { class: 'spinner' }), h('p', {}, t('preparing', { p: 0 })));
  const recBadge = h('div', { class: 'rec-badge' }, h('i'), t('recording'));
  const frame = h('div', { class: 'frame' }, canvas, prep, recBadge);
  const fill = h('div', { class: 'fill' });
  const knob = h('div', { class: 'knob' });
  const bar = h('div', { class: 'pbar' }, h('div', { class: 'track' }, fill, knob));
  const strip = h('div', { class: 'strip' }, bar);
  const playBtn = bigBtn('pause', () => toggle(), { class: 'big play' });
  const videoBtn = sideBtn('video', t('saveVideo'), () => record());
  const el = h('div', { class: 'screen player' }, top, h('div', { class: 'stage' }, frame), strip, bottomBar('', playBtn, videoBtn));
  const stage = new Stage(canvas);

  let D = 1, total = 1, tau = 0, playing = false, last = 0, raf = 0, ready = false, closed = false;
  const HOLD = 0.28, END = 1.1;
  let rec = null;

  const clamp = (v, a, b) => Math.min(b, Math.max(a, v));
  const smooth = x => x * x * (3 - 2 * x);
  function posAt(tt) {
    const n = items.length;
    tt = Math.max(0, tt);
    const k = Math.floor(tt / D);
    if (k >= n - 1) return n - 1;
    const local = (tt - k * D) / D;
    return k + (local < HOLD ? 0 : smooth((local - HOLD) / (1 - HOLD)));
  }
  function setIcon(name) { playBtn.replaceChildren(icon(name, 30)); }
  function toggle() {
    if (!ready || rec) return;
    if (playing) { playing = false; setIcon('play'); return; }
    if (tau >= total) tau = 0;
    start();
  }
  let wake = null;
  function lockScreen() { if (navigator.wakeLock && !wake) navigator.wakeLock.request('screen').then(w => { wake = w; w.addEventListener('release', () => { wake = null; }); }).catch(() => {}); }
  const onVis = () => { if (document.hidden && playing && !rec) { playing = false; setIcon('play'); } };
  document.addEventListener('visibilitychange', onVis);
  function start() {
    lockScreen();
    playing = true; setIcon('pause'); last = performance.now();
    cancelAnimationFrame(raf); raf = requestAnimationFrame(loop);
  }
  function loop(now) {
    if (closed) return;
    const dt = Math.max(0, Math.min(0.1, (now - last) / 1000)) * settings.speed;
    last = now;
    if (playing) {
      const pos = posAt(tau);
      const k = Math.floor(pos);
      const needNext = pos - k > 0 || (tau - k * D) / D > HOLD * 0.5;
      if (stage.ready(k) && (!needNext || stage.ready(k + 1))) tau += dt;
      if (tau >= total) { tau = total; playing = false; setIcon('play'); if (rec) stopRec(); }
    }
    stage.ahead = rec ? 6 : 4;
    stage.pos = posAt(tau);
    stage.draw();
    progress();
    if (playing || rec) raf = requestAnimationFrame(loop);
  }
  function progress() {
    const f = clamp(tau / total, 0, 1);
    fill.style.width = (f * 100) + '%';
    knob.style.left = (f * 100) + '%';
  }
  // scrub on the progress bar
  let scrub = null;
  bar.addEventListener('pointerdown', e => {
    if (!ready || rec) return;
    scrub = { id: e.pointerId, was: playing }; playing = false; setIcon('play');
    bar.setPointerCapture(e.pointerId); seek(e);
  });
  bar.addEventListener('pointermove', e => { if (scrub && e.pointerId === scrub.id) seek(e); });
  const endScrub = e => { if (scrub && e.pointerId === scrub.id) { const w = scrub.was; scrub = null; if (w && tau < total) start(); } };
  bar.addEventListener('pointerup', endScrub); bar.addEventListener('pointercancel', endScrub);
  function seek(e) {
    const r = bar.querySelector('.track').getBoundingClientRect();
    tau = clamp((e.clientX - r.left) / r.width, 0, 1) * total;
    stage.pos = posAt(tau); stage.draw(); progress();
  }

  // ---------- recording ----------
  function pickMime() {
    const list = ['video/mp4;codecs=avc1.42E01E', 'video/mp4', 'video/webm;codecs=vp9', 'video/webm;codecs=vp8', 'video/webm'];
    return list.find(m => window.MediaRecorder && MediaRecorder.isTypeSupported && MediaRecorder.isTypeSupported(m));
  }
  let chunks = [], mime = '';
  function record() {
    if (!ready || rec) return;
    mime = pickMime();
    if (!mime || !canvas.captureStream) { toast(t('videoFail')); return; }
    try {
      const stream = canvas.captureStream(30);
      rec = new MediaRecorder(stream, { mimeType: mime, videoBitsPerSecond: 8_000_000 });
    } catch (e) { rec = null; toast(t('videoFail')); return; }
    chunks = [];
    rec.ondataavailable = e => { if (e.data && e.data.size) chunks.push(e.data); };
    rec.onstop = () => finishRec();
    el.classList.add('recording');
    tau = 0;
    rec.start(250);
    start();
  }
  function stopRec() { setTimeout(() => { try { rec && rec.state !== 'inactive' && rec.stop(); } catch {} }, 400); }
  function finishRec() {
    const type = mime.split(';')[0];
    const blob = new Blob(chunks, { type });
    rec = null; el.classList.remove('recording');
    if (closed) return;
    const ext = type.includes('mp4') ? 'mp4' : 'webm';
    const name = `kadr-${track}-${dateList[0]}_${dateList[dateList.length - 1]}.${ext}`;
    showVideo(blob, name, type);
  }

  pushScreen({ el, onShow: () => stage.activate(), destroy: () => {
    closed = true; cancelAnimationFrame(raf); stage.destroy();
    document.removeEventListener('visibilitychange', onVis);
    wake && wake.release().catch(() => {});
    try { rec && rec.state !== 'inactive' && rec.stop(); } catch {}
  } });

  // ---------- prepare: analyse photos (landmarks), preload first textures ----------
  (async () => {
    const pre = trackItems(track).filter(it => set.has(it.date));
    await ensureAnalyzed(pre, track, p => { prep.querySelector('p').textContent = t('preparing', { p: Math.round(p * 100) }); });
    if (closed) return;
    const all = trackItems(track).map((it, i) => ({ ...it, index: i }));
    items = all.filter(it => set.has(it.date));
    if (items.length < 2) { prep.classList.remove('show'); toast(t('needTwo')); return; }
    D = clamp(24 / (items.length - 1), 0.32, 1.6);
    total = (items.length - 1) * D + END;
    stage.setItems(items, 0);
    stage.activate();
    await Promise.all(items.slice(0, 3).map(it => stage.m.loadTex(it.photo)));
    if (closed) return;
    prep.classList.remove('show');
    ready = true;
    start();
  })();
}

function showVideo(blob, name, type) {
  const url = URL.createObjectURL(blob);
  const file = new File([blob], name, { type });
  const canShare = navigator.canShare && navigator.canShare({ files: [file] });
  const wrap = h('div', { class: 'dlg-wrap' });
  const close = () => { wrap.classList.remove('show'); setTimeout(() => { wrap.remove(); URL.revokeObjectURL(url); }, 260); };
  wrap.addEventListener('click', e => { if (e.target === wrap) close(); });
  const dl = h('a', { class: 'btn ghost', href: url, download: name }, icon('download', 18), t('download'));
  wrap.append(h('div', { class: 'dlg video-dlg' },
    h('h3', {}, t('videoReady')),
    h('video', { src: url, controls: true, playsinline: true, autoplay: true, muted: true, loop: true }),
    h('div', { class: 'dlg-btns' },
      dl,
      canShare ? h('button', { class: 'btn primary', onclick: () => navigator.share({ files: [file] }).catch(() => {}) }, icon('share', 18), t('share')) : '',
      h('button', { class: 'btn ghost', onclick: close }, t('close')))));
  document.body.append(wrap);
  requestAnimationFrame(() => wrap.classList.add('show'));
}
