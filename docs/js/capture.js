// Capture flow: live camera inside the same 3:4 frame, yesterday's photo + silhouette as a stencil,
// a tilt level that matches last time's phone angle, self-timer, retake/keep, then today's stats.
import { t } from './i18n.js';
import * as store from './store.js';
import { settings, saveSettings, tracks, trackItems, todayKey } from './store.js';
import { h, icon, bottomBar, sideBtn, bigBtn, iconBtn, pushScreen, back, backTo, depth, toast } from './ui.js';
import { blobUrl } from './thumbs.js';
import { cropTo34, savePhoto } from './photos.js';
import { openMetrics } from './metrics.js';
import { warmup } from './vision.js';

const GHOST_MODES = ['both', 'photo', 'outline', 'off'];
const GHOST_LABEL = { both: 'ghostBoth', photo: 'ghostPhoto', outline: 'ghostOutline', off: 'ghostOff' };
const TIMERS = [0, 3, 10];

export function openCapture({ onSaved } = {}) {
  const date = todayKey();
  const steps = tracks();
  const baseDepth = depth();
  let si = 0, stream = null, mode = 'live', shot = null, savedAny = false, finished = false, countdown = 0, cdTimer = 0;
  let grav = null, target = null;
  warmup().catch(() => {});

  const title = h('div', { class: 'cap-title' });
  const timerBtn = h('button', { class: 'ibtn timer-btn', 'aria-label': t('timer'), onclick: () => cycleTimer() }, icon('timer', 22), h('span', { class: 'tlabel' }));
  const pick = h('input', { type: 'file', accept: 'image/*', style: { display: 'none' }, onchange: e => fromFile(e.target.files[0]) });
  const top = h('div', { class: 'top' },
    h('div', { class: 'tl' }, iconBtn('close', () => back(), { 'aria-label': t('close') })),
    h('div', { class: 'tc' }, title),
    h('div', { class: 'tr' }, timerBtn));

  const video = h('video', { class: 'cam', playsinline: true, muted: true, autoplay: true });
  video.muted = true;
  const ghostImg = h('img', { class: 'ghost-photo', alt: '' });
  const ghostLine = h('img', { class: 'ghost-line', alt: '' });
  const review = h('canvas', { class: 'review' });
  const msg = h('div', { class: 'cam-msg' });
  const replaceNote = h('div', { class: 'replace-note' }, icon('redo', 14), t('replacesToday'));
  const count = h('div', { class: 'count' });
  const flash = h('div', { class: 'flash' });
  const dot = h('i');
  const level = h('div', { class: 'level' }, h('i', { class: 'ring' }), dot);
  const levelTxt = h('div', { class: 'level-txt' });
  const frame = h('div', { class: 'frame cap' }, video, ghostImg, ghostLine, review, level, levelTxt, replaceNote, count, flash, msg);
  const stageEl = h('div', { class: 'stage' }, frame);

  const slider = h('input', { type: 'range', min: '0.1', max: '0.8', step: '0.01', value: settings.ghostOpacity, class: 'opacity', 'aria-label': t('ghostOpacity'),
    oninput: e => { settings.ghostOpacity = +e.target.value; applyGhost(); }, onchange: () => saveSettings() });
  const skipChip = h('button', { class: 'chip sm', onclick: () => nextStep() }, t('skip'));
  const galleryChip = h('button', { class: 'chip sm', onclick: () => pick.click() }, icon('image', 16), t('pickFile'));
  const stripInner = h('div', { class: 'cap-strip' }, h('div', { class: 'cs-l' }, skipChip), h('div', { class: 'cs-c' }, icon('ghost', 16), slider), h('div', { class: 'cs-r' }, galleryChip));
  const strip = h('div', { class: 'strip' }, stripInner, pick);

  const ghostBtn = sideBtn('ghost', '', () => { const i = GHOST_MODES.indexOf(settings.ghostMode); settings.ghostMode = GHOST_MODES[(i + 1) % GHOST_MODES.length]; saveSettings(); applyGhost(); });
  const shutter = bigBtn('', () => shoot(), { class: 'big shutter', 'aria-label': 'shutter' });
  const flipBtn = sideBtn('flip', '', () => flip(), { 'aria-label': t('flipCam') });
  const retakeBtn = sideBtn('redo', t('retake'), () => toLive());
  const keepBtn = bigBtn('check', () => keep(), { class: 'big keep' });
  const bar = bottomBar();
  const [slotL, slotC, slotR] = bar.children;

  const el = h('div', { class: 'screen capture' }, top, stageEl, strip, bar);

  function cur() { return steps[si]; }
  function setBar() {
    slotL.replaceChildren(mode === 'live' ? ghostBtn : retakeBtn);
    slotC.replaceChildren(mode === 'live' ? shutter : keepBtn);
    slotR.replaceChildren(mode === 'live' ? flipBtn : '');
    stripInner.classList.toggle('hide', mode !== 'live');
    skipChip.style.visibility = steps.length > 1 ? 'visible' : 'hidden';
    ghostBtn.querySelector('span').textContent = t(GHOST_LABEL[settings.ghostMode]);
  }
  function setTitle() {
    title.replaceChildren(h('b', {}, t(cur())), steps.length > 1 ? h('span', {}, t('step', { a: si + 1, b: steps.length })) : '');
    const td = store.dayOf(date);
    replaceNote.classList.toggle('show', !!(td && td.photos && td.photos[cur()]));
    const v = settings.timer[cur()] || 0;
    timerBtn.querySelector('.tlabel').textContent = v ? v + 's' : '';
    timerBtn.classList.toggle('on', !!v);
  }
  function cycleTimer() {
    const v = settings.timer[cur()] || 0;
    settings.timer[cur()] = TIMERS[(TIMERS.indexOf(v) + 1) % TIMERS.length];
    saveSettings(); setTitle();
    toast(settings.timer[cur()] ? t('timer') + ': ' + settings.timer[cur()] + ' s' : t('timerOff'), 1200);
  }

  // ---------- stencil ----------
  async function loadGhost() {
    const items = trackItems(cur());
    const prev = [...items].reverse().find(it => it.date !== date) || items[items.length - 1];
    ghostImg.removeAttribute('src'); ghostLine.removeAttribute('src');
    target = prev && prev.photo.grav ? prev.photo.grav : null;
    if (prev) {
      ghostImg.src = await blobUrl(prev.photo.id);
      if (prev.photo.outline) ghostLine.src = await blobUrl(prev.photo.outline);
    }
    applyGhost();
  }
  function applyGhost() {
    const m = settings.ghostMode;
    ghostImg.style.opacity = (m === 'both' || m === 'photo') && mode === 'live' ? settings.ghostOpacity : 0;
    ghostLine.style.opacity = (m === 'both' || m === 'outline') && mode === 'live' ? 0.9 : 0;
    ghostBtn.querySelector('span').textContent = t(GHOST_LABEL[m]);
    slider.disabled = !(m === 'both' || m === 'photo');
  }

  // ---------- tilt level (gravity vector — stable when the phone is upright) ----------
  const onMotion = e => {
    const a = e.accelerationIncludingGravity;
    if (!a || a.x == null) return;
    const g = [a.x, a.y, a.z];
    grav = grav ? grav.map((v, i) => v * 0.8 + g[i] * 0.2) : g;
    drawLevel();
  };
  function angles(g) {
    const [x, y, z] = g;
    return { roll: Math.atan2(x, y) * 180 / Math.PI, pitch: Math.atan2(z, Math.hypot(x, y)) * 180 / Math.PI };
  }
  function drawLevel() {
    if (!grav || mode !== 'live' || !target) { level.classList.remove('show'); levelTxt.classList.remove('show'); return; }
    const a = angles(grav), b = target;
    const dr = a.roll - b.roll, dp = a.pitch - b.pitch;
    const R = 22;
    const k = 2.2;
    let x = dr * k, y = -dp * k;
    const len = Math.hypot(x, y); if (len > R) { x *= R / len; y *= R / len; }
    dot.style.transform = `translate(${x}px, ${y}px)`;
    const ok = Math.abs(dr) < 2 && Math.abs(dp) < 2.5;
    level.classList.add('show'); level.classList.toggle('ok', ok);
    levelTxt.classList.add('show'); levelTxt.classList.toggle('ok', ok);
    levelTxt.textContent = ok ? t('tiltOk') : t('tiltHint');
  }

  // ---------- camera ----------
  async function startCam() {
    stopCam();
    msg.classList.remove('show');
    const facing = settings.cams[cur()] || 'user';
    video.classList.toggle('mirror', facing === 'user');
    if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) { showMsg(t('camError')); return; }
    try {
      stream = await navigator.mediaDevices.getUserMedia({ audio: false, video: { facingMode: { ideal: facing }, width: { ideal: 1920 }, height: { ideal: 1080 } } });
      if (finished || !el.isConnected) { stopCam(); return; }
      video.srcObject = stream;
      await video.play().catch(() => {});
    } catch (e) {
      showMsg(e && e.name === 'NotAllowedError' ? t('camDenied') : t('camError'));
    }
  }
  function showMsg(text) {
    msg.replaceChildren(h('p', {}, text), h('button', { class: 'chip', onclick: () => pick.click() }, icon('image', 16), t('pickFile')));
    msg.classList.add('show');
  }
  function stopCam() {
    if (stream) { stream.getTracks().forEach(tr => tr.stop()); stream = null; }
    video.srcObject = null;
  }
  function flip() {
    settings.cams[cur()] = settings.cams[cur()] === 'user' ? 'environment' : 'user';
    saveSettings(); startCam();
  }

  // ---------- shooting ----------
  function shoot() {
    if (mode !== 'live' || countdown) return;
    if (!stream || !video.videoWidth) { pick.click(); return; }
    const secs = settings.timer[cur()] || 0;
    if (!secs) return capture();
    countdown = secs;
    count.textContent = countdown; count.classList.add('show');
    cdTimer = setInterval(() => {
      countdown--;
      if (countdown <= 0) { clearInterval(cdTimer); count.classList.remove('show'); countdown = 0; capture(); }
      else { count.textContent = countdown; count.classList.remove('pop'); void count.offsetWidth; count.classList.add('pop'); }
    }, 1000);
  }
  function capture() {
    if (!video.videoWidth) return;
    const mirror = (settings.cams[cur()] || 'user') === 'user';
    shot = { canvas: cropTo34(video, video.videoWidth, video.videoHeight, mirror), grav: grav ? angles(grav) : null, cam: settings.cams[cur()] };
    flash.classList.remove('go'); void flash.offsetWidth; flash.classList.add('go');
    navigator.vibrate && navigator.vibrate(15);
    toReview();
  }
  async function fromFile(file) {
    pick.value = '';
    if (!file) return;
    try {
      const bmp = await createImageBitmap(file, { imageOrientation: 'from-image' });
      shot = { canvas: cropTo34(bmp, bmp.width, bmp.height, false), grav: null, cam: 'file' };
      bmp.close && bmp.close();
      toReview();
    } catch (e) { toast(t('camError')); }
  }
  function toReview() {
    mode = 'review';
    const r = frame.getBoundingClientRect();
    const dpr = Math.min(2, devicePixelRatio || 1);
    review.width = Math.round(r.width * dpr); review.height = Math.round(r.height * dpr);
    review.getContext('2d').drawImage(shot.canvas, 0, 0, review.width, review.height);
    frame.classList.add('reviewing');
    applyGhost(); drawLevel(); setBar();
  }
  function toLive() {
    mode = 'live'; shot = null;
    frame.classList.remove('reviewing');
    applyGhost(); setBar();
    if (!stream) startCam();
  }
  let saving = false;
  async function keep() {
    if (!shot || saving) return;
    saving = true;
    try {
      await savePhoto(date, cur(), shot.canvas, { grav: shot.grav, cam: shot.cam });
      savedAny = true;
      navigator.storage && navigator.storage.persist && navigator.storage.persist().catch(() => {});
    } catch (e) { console.error(e); toast('Error: ' + e.message); saving = false; return; }
    saving = false;
    nextStep();
  }
  function nextStep() {
    if (countdown) { clearInterval(cdTimer); countdown = 0; count.classList.remove('show'); }
    if (si < steps.length - 1) {
      si++; mode = 'live'; shot = null; frame.classList.remove('reviewing');
      setTitle(); setBar(); loadGhost(); startCam();
      return;
    }
    // all steps done → stats sheet (or close if nothing was taken today)
    const today = store.dayOf(date);
    if (!savedAny && !(today && today.photos && Object.keys(today.photos).length)) { back(); return; }
    finished = true;
    stopCam();
    onSaved && onSaved();
    openMetrics(date, { closeDepth: baseDepth, isNew: true, onSaved });
  }

  let wake = null;
  const lockScreen = () => { if (navigator.wakeLock && !wake) navigator.wakeLock.request('screen').then(w => { wake = w; w.addEventListener('release', () => { wake = null; }); }).catch(() => {}); };
  const onVis = () => {
    if (document.hidden) { stopCam(); return; }
    if (!finished && mode === 'live' && el.classList.contains('in') && !el.classList.contains('out')) { startCam(); lockScreen(); }
  };
  document.addEventListener('visibilitychange', onVis);
  lockScreen();
  const scr = {
    el,
    onShow() {
      if (finished) { setTimeout(() => backTo(baseDepth), 0); return; }
      if (mode === 'live') startCam();
    },
    onHide() { stopCam(); },
    destroy() {
      finished = true; stopCam(); clearInterval(cdTimer);
      window.removeEventListener('devicemotion', onMotion);
      document.removeEventListener('visibilitychange', onVis);
      wake && wake.release().catch(() => {});
    },
  };
  window.addEventListener('devicemotion', onMotion);
  setTitle(); setBar(); loadGhost();
  pushScreen(scr);
}
