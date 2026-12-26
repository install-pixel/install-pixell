import { t, setLang, LANGS } from './i18n.js';
import * as store from './store.js';
import { settings, saveSettings, tracks, trackItems, todayKey, MAX_ON_PHOTO } from './store.js';
import { h, icon, bottomBar, sideBtn, bigBtn, iconBtn, initScreens, pushScreen, onBaseShow, toast } from './ui.js';
import { Stage } from './stage.js';
import { thumbUrl } from './thumbs.js';
import { analyzeMissing } from './photos.js';
import { openCapture } from './capture.js';
import { openMetrics } from './metrics.js';
import { openHistory } from './history.js';
import { openSettings } from './settings.js';
import { metricPickerView } from './picker.js';
import { warmup } from './vision.js';
import { initLock, guard } from './lock.js';
import { downloadBackup } from './backup.js';
import { confirmDialog } from './ui.js';


// ---------------- Home ----------------
let home = null;

function buildHome() {
  const el = h('div', { class: 'screen home' });
  const seg = h('div', { class: 'seg' });
  const top = h('div', { class: 'top' },
    h('div', { class: 'tl' }, h('div', { class: 'brand' }, h('b', {}, 'Kadr'), h('span', {}, t('appTagline')))),
    h('div', { class: 'tc' }, seg),
    h('div', { class: 'tr' }, iconBtn('gear', () => openSettings({ onChanged: rebuildHome }), { 'aria-label': t('settings') })));
  const canvas = h('canvas', { class: 'view' });
  const empty = h('div', { class: 'empty' });
  const frame = h('div', { class: 'frame' }, canvas, empty);
  const stageEl = h('div', { class: 'stage' }, frame);
  const film = h('div', { class: 'film' });
  const strip = h('div', { class: 'strip' }, h('div', { class: 'filmwrap' }, film, h('div', { class: 'film-cursor' })));
  const badge = h('i', { class: 'badge' });
  const plus = bigBtn('plus', () => openCapture({ onSaved: () => refreshHome(true) }), { 'aria-label': t('add') });
  plus.append(badge);
  const histBtn = sideBtn('history', t('history'), () => openHistory(state.track));
  const dataBtn = sideBtn('sliders', t('data'), () => {
    const it = currentItem(); if (it) openMetrics(it.date, { onSaved: () => refreshHome() });
  });
  el.append(top, stageEl, strip, bottomBar(histBtn, plus, dataBtn));
  document.getElementById('app').append(el);

  const stage = new Stage(canvas);
  const state = { track: tracks().includes(settings.track) ? settings.track : tracks()[0], items: [], anim: 0 };
  home = { el, seg, stage, state, film, empty, frame, badge, dataBtn, histBtn };

  // --- scrubbing on the photo and on the film strip ---
  const STEP = 58; // film thumb step in px
  let drag = null;
  const onDown = (e, kind) => {
    if (!state.items.length) return;
    cancelAnimationFrame(state.anim);
    drag = { kind, x: e.clientX, pos: stage.pos, lastX: e.clientX, lastT: performance.now(), v: 0, moved: false, id: e.pointerId };
    e.currentTarget.setPointerCapture(e.pointerId);
  };
  const onMove = e => {
    if (!drag || e.pointerId !== drag.id) return;
    const dx = e.clientX - drag.x;
    if (Math.abs(dx) > 4) drag.moved = true;
    const per = drag.kind === 'film' ? STEP : frame.clientWidth * 0.6;
    const now = performance.now();
    const dt = Math.max(1, now - drag.lastT);
    drag.v = 0.8 * drag.v + 0.2 * (-(e.clientX - drag.lastX) / per) / dt * 1000; // positions per second
    drag.lastX = e.clientX; drag.lastT = now;
    stage.setPos(drag.pos - dx / per);
    syncFilm();
  };
  const onUp = e => {
    if (!drag || e.pointerId !== drag.id) return;
    const d = drag; drag = null;
    if (!d.moved && d.kind === 'film') {
      const r = film.parentElement.getBoundingClientRect();
      const idx = Math.round(stage.pos + (e.clientX - (r.left + r.width / 2)) / STEP);
      animateTo(idx); return;
    }
    if (!d.moved && d.kind === 'photo') {
      // tap on the stats band → edit that day's stats
      const r = canvas.getBoundingClientRect();
      if (e.clientY > r.bottom - r.height * 0.24) {
        const it = state.items[Math.round(stage.pos)];
        if (it) openMetrics(it.date, { onSaved: () => refreshHome() });
      }
      animateTo(Math.round(stage.pos)); return;
    }
    const target = Math.round(stage.pos + Math.max(-3, Math.min(3, d.v * 0.18)));
    animateTo(target);
  };
  for (const [node, kind] of [[canvas, 'photo'], [strip, 'film']]) {
    node.addEventListener('pointerdown', e => onDown(e, kind));
    node.addEventListener('pointermove', onMove);
    node.addEventListener('pointerup', onUp);
    node.addEventListener('pointercancel', onUp);
  }
  function animateTo(target) {
    target = Math.max(0, Math.min(state.items.length - 1, target));
    const from = stage.pos, t0 = performance.now();
    const dur = Math.min(520, 220 + Math.abs(target - from) * 90);
    cancelAnimationFrame(state.anim);
    const step = now => {
      const k = Math.min(1, (now - t0) / dur);
      const e = 1 - Math.pow(1 - k, 3);
      stage.setPos(from + (target - from) * e);
      syncFilm();
      if (k < 1) state.anim = requestAnimationFrame(step);
    };
    state.anim = requestAnimationFrame(step);
  }
  home.animateTo = animateTo;
  function syncFilm() {
    film.style.transform = `translateX(${-stage.pos * STEP}px)`;
    const i = Math.round(stage.pos);
    if (home.curIdx !== i) {
      home.curIdx = i;
      film.querySelectorAll('.th.on').forEach(n => n.classList.remove('on'));
      const n = film.children[i]; n && n.classList.add('on');
    }
  }
  home.syncFilm = syncFilm;
  window.addEventListener('resize', () => syncFilm());
}

function currentItem() {
  const { stage, state } = home;
  if (!state.items.length) return null;
  return state.items[Math.round(stage.pos)];
}

function renderSeg() {
  const { seg, state } = home;
  seg.innerHTML = '';
  const tr = tracks();
  for (const k of tr) {
    seg.append(h('button', {
      class: 'seg-b' + (k === state.track ? ' on' : '') + (tr.length === 1 ? ' solo' : ''),
      onclick: () => { if (k !== state.track) { state.track = k; settings.track = k; saveSettings(); refreshHome(true); } },
    }, t(k)));
  }
}

export async function refreshHome(toEnd = false) {
  if (!home) return;
  const { stage, state, film, empty } = home;
  if (!tracks().includes(state.track)) state.track = tracks()[0];
  renderSeg();
  const prevDate = !toEnd && state.items.length ? state.items[Math.round(stage.pos)]?.date : null;
  state.items = trackItems(state.track).map((it, i) => ({ ...it, index: i }));
  let pos = state.items.length - 1;
  if (prevDate) { const j = state.items.findIndex(x => x.date === prevDate); if (j >= 0) pos = j; }
  stage.setItems(state.items, pos);
  stage.activate();
  // empty state
  const has = state.items.length > 0;
  empty.classList.toggle('show', !has);
  empty.innerHTML = '';
  if (!has) {
    const anyPhotos = store.getDays().length > 0;
    empty.append(h('div', { class: 'empty-ic' }, icon('spark', 34)),
      h('h3', {}, anyPhotos ? t('emptyTrack', { track: t(state.track) }) : t('emptyTitle')),
      h('p', {}, t('emptyText')));
  }
  home.dataBtn.classList.toggle('dim', !has);
  home.histBtn.classList.toggle('dim', !has);
  // today badge: pulse when today's photos are missing
  const today = store.dayOf(todayKey());
  const missing = tracks().some(tr => !(today && today.photos && today.photos[tr]));
  home.badge.classList.toggle('show', missing);
  // film strip
  film.innerHTML = '';
  home.curIdx = -1;
  for (const it of state.items) {
    const img = h('img', { alt: '', draggable: 'false' });
    const th = h('div', { class: 'th' }, img);
    film.append(th);
    thumbUrl(it.photo).then(u => { if (u) img.src = u; });
  }
  home.syncFilm();
}

// ---------------- Onboarding ----------------
function onboarding() {
  return new Promise(resolve => {
    let mode = settings.mode, step = 0;
    const el = h('div', { class: 'onb', role: 'dialog', 'aria-modal': 'true', 'aria-label': 'Kadr' });
    const dots = () => h('div', { class: 'onb-dots' }, [0, 1].map(i => h('i', { class: i === step ? 'on' : '' })));
    const render = () => {
      el.innerHTML = '';
      const langs = h('div', { class: 'langs' }, LANGS.map(l => h('button', {
        class: 'chip' + (l.id === settings.lang ? ' on' : ''),
        onclick: () => { settings.lang = l.id; setLang(l.id); saveSettings(); render(); },
      }, l.name)));
      if (step === 0) {
        const card = (id, title, sub, ic) => h('button', { class: 'mode' + (mode === id ? ' on' : ''), onclick: () => { mode = id; render(); } },
          h('div', { class: 'mode-ic', html: ic }), h('div', {}, h('b', {}, title), h('span', {}, sub)), h('i', { class: 'radio' }));
        el.append(langs,
          h('div', { class: 'onb-hero' }, h('div', { class: 'logo' }, 'K'), h('h1', {}, t('onbTitle')), h('p', {}, t('onbText'))),
          h('h2', { class: 'onb-h' }, t('onbMode')),
          h('div', { class: 'modes' },
            card('face', t('modeFace'), t('modeFaceSub'), SVG_FACE),
            card('body', t('modeBody'), t('modeBodySub'), SVG_BODY),
            card('both', t('modeBoth'), t('modeBothSub'), SVG_FACE + SVG_BODY)),
          h('div', { class: 'onb-foot' }, dots(),
            h('button', { class: 'btn primary wide', onclick: () => { step = 1; render(); el.scrollTop = 0; } }, t('next'))));
      } else {
        const view = metricPickerView();
        el.append(langs,
          h('div', { class: 'onb-step' }, h('h1', {}, t('onbMetrics')), h('p', {}, t('pickHint', { n: MAX_ON_PHOTO }))),
          view.el,
          h('div', { class: 'onb-foot' }, dots(),
            h('div', { class: 'row2' },
              h('button', { class: 'btn ghost', onclick: () => { step = 0; render(); } }, t('back')),
              h('button', { class: 'btn primary', onclick: () => {
                settings.mode = mode; settings.track = mode === 'body' ? 'body' : 'face'; settings.onboarded = true; saveSettings();
                el.classList.add('out'); setTimeout(() => el.remove(), 350); resolve();
              } }, t('start')))));
        requestAnimationFrame(() => view.render());
      }
    };
    render();
    document.body.append(el);
  });
}
const SVG_FACE = '<svg viewBox="0 0 24 24" width="26" height="26" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"><circle cx="12" cy="12" r="9"/><circle cx="9" cy="10" r=".6" fill="currentColor"/><circle cx="15" cy="10" r=".6" fill="currentColor"/><path d="M8.5 14.5c1.8 1.8 5.2 1.8 7 0"/></svg>';
const SVG_BODY = '<svg viewBox="0 0 24 24" width="26" height="26" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"><circle cx="12" cy="4.5" r="2.5"/><path d="M12 8v7M7 10.5l5-1.5 5 1.5M9 22l3-7 3 7"/></svg>';

// ---------------- Boot ----------------
async function boot() {
  setLang(settings.lang);
  document.title = 'Kadr';
  initScreens(document.getElementById('app'));
  onBaseShow(() => { refreshHome(); });
  initLock();
  await guard();
  try { await store.loadDays(); } catch (e) { console.error(e); toast('IndexedDB error'); }
  buildHome();
  await refreshHome(true);
  if (!settings.onboarded) await onboarding();
  refreshHome(true);
  store.onChange(() => { /* home refreshes when it becomes visible */ });
  // warm the vision models in the background, then catch up on any unanalysed photos
  setTimeout(() => { warmup().then(analyzeMissing).catch(() => {}); }, 1500);
  if ('serviceWorker' in navigator && location.protocol !== 'file:') {
    navigator.serviceWorker.register('sw.js').catch(e => console.warn('sw', e));
  }
  if (navigator.storage && navigator.storage.persist && store.getDays().length) navigator.storage.persist().catch(() => {});
  setTimeout(backupReminder, 2500);
}

// Gentle reminder: photos live only on this phone, so ask for a backup about once a month.
async function backupReminder() {
  const n = store.getDays().length;
  const last = settings.lastBackup || settings.firstUse || 0;
  if (!settings.firstUse) { settings.firstUse = Date.now(); saveSettings(); return; }
  const DAY = 86400000;
  if (n < 5 || Date.now() - last < 30 * DAY || Date.now() - (settings.backupAsked || 0) < 7 * DAY) return;
  settings.backupAsked = Date.now(); saveSettings();
  if (await confirmDialog(t('backupRemind', { n }), t('export'), t('later'))) {
    toast(t('exporting'), 60000);
    try { await downloadBackup(); toast(t('done')); } catch (e) { toast('Error: ' + e.message); }
  }
}

export function rebuildHome() {
  if (home) { home.stage.destroy(); home.el.remove(); home = null; }
  buildHome();
  refreshHome(true);
}

boot();
