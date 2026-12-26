// Before / after: two chosen days in the same frame.
// "Line" mode — drag the divider: left of it is BEFORE, right is AFTER (stats too).
// "Smooth" mode — the slider morphs one photo into the other.
import { t, fmtDate, fmtNum } from './i18n.js';
import * as store from './store.js';
import { settings, saveSettings, trackItems, enabledMetrics, metricName, metricUnit, metricDec } from './store.js';
import { h, icon, bottomBar, sideBtn, bigBtn, iconBtn, pushScreen, back, toast } from './ui.js';
import { Stage } from './stage.js';
import { drawOverlay } from './overlay.js';
import { getBlob } from './db.js';
import { ensureAnalyzed, makeCanvas, canvasToBlob } from './photos.js';
import { shareFileDialog } from './share.js';

export function openCompare(track, dateA, dateB) {
  const all = trackItems(track).map((it, i) => ({ ...it, index: i }));
  let A = all.find(x => x.date === dateA), B = all.find(x => x.date === dateB);
  if (!A || !B) return;
  let mode = settings.compareMode === 'smooth' ? 'smooth' : 'line';
  let split = 0.5;
  let imgA = null, imgB = null;

  const title = h('div', { class: 'cap-title' }, h('b', {}, t('compareTitle')), h('span', {}, fmtDate(dateA) + ' → ' + fmtDate(dateB)));
  const top = h('div', { class: 'top' },
    h('div', { class: 'tl' }, iconBtn('back', () => back(), { 'aria-label': t('back') })),
    h('div', { class: 'tc' }, title),
    h('div', { class: 'tr' }));
  const canvas = h('canvas', { class: 'view' });
  const morphCanvas = h('canvas', { class: 'view', style: { display: 'none' } });
  const frame = h('div', { class: 'frame' }, canvas, morphCanvas);
  const diffs = h('div', { class: 'diffs' });
  const slider = h('input', { type: 'range', min: '0', max: '1', step: '0.001', value: '0.5', class: 'opacity cmp-slider', 'aria-label': t('compareTitle') });
  const sliderWrap = h('div', { class: 'cmp-slide' }, h('span', {}, t('before')), slider, h('span', {}, t('after')));
  slider.addEventListener('input', () => { split = +slider.value; stage.setPos(split); });
  const strip = h('div', { class: 'strip' }, diffs, sliderWrap);
  const modeBtn = sideBtn('sliders', '', () => setMode(mode === 'line' ? 'smooth' : 'line'));
  const saveBtn = bigBtn('download', () => saveImage(), { 'aria-label': t('saveImage') });
  const el = h('div', { class: 'screen compare' }, top, h('div', { class: 'stage' }, frame), strip, bottomBar(modeBtn, saveBtn, ''));
  const stage = new Stage(morphCanvas);

  // ---------- line mode drawing ----------
  const ro = new ResizeObserver(() => drawLine());
  ro.observe(canvas);
  function drawLine() {
    if (mode !== 'line') return;
    const r = canvas.getBoundingClientRect();
    if (!r.width) return;
    const dpr = Math.min(devicePixelRatio || 1, 2.5);
    let W = Math.round(r.width * dpr), H = Math.round(r.height * dpr);
    if (W > 1080) { H = Math.round(H * 1080 / W); W = 1080; }
    if (canvas.width !== W || canvas.height !== H) { canvas.width = W; canvas.height = H; }
    const ctx = canvas.getContext('2d');
    ctx.fillStyle = '#15141d'; ctx.fillRect(0, 0, W, H);
    if (!imgA || !imgB) return;
    const x = Math.round(W * split);
    const half = (img, it, x0, x1) => {
      ctx.save(); ctx.beginPath(); ctx.rect(x0, 0, x1 - x0, H); ctx.clip();
      ctx.drawImage(img, 0, 0, W, H);
      drawOverlay(ctx, W, H, it, it, 0, { top: false });
      ctx.restore();
    };
    half(imgA, A, 0, x);
    half(imgB, B, x, W);
    // divider + handle
    const u = W / 360;
    ctx.fillStyle = '#fff';
    ctx.shadowColor = 'rgba(0,0,0,.5)'; ctx.shadowBlur = 8 * u;
    ctx.fillRect(x - 1.5 * u, 0, 3 * u, H);
    ctx.beginPath(); ctx.arc(x, H * 0.5, 17 * u, 0, Math.PI * 2); ctx.fill();
    ctx.shadowBlur = 0;
    ctx.strokeStyle = '#222'; ctx.lineWidth = 2.4 * u; ctx.lineCap = 'round'; ctx.lineJoin = 'round';
    for (const s of [-1, 1]) {
      ctx.beginPath();
      ctx.moveTo(x + s * 4 * u, H * 0.5 - 6 * u); ctx.lineTo(x + s * 10 * u, H * 0.5); ctx.lineTo(x + s * 4 * u, H * 0.5 + 6 * u);
      ctx.stroke();
    }
    pills(ctx, W, u, x);
  }
  function pills(ctx, W, u, x) {
    const pill = (text, sub, px, align, alpha) => {
      ctx.save();
      ctx.globalAlpha = alpha;
      ctx.font = `800 ${11 * u}px Manrope, sans-serif`;
      const w1 = ctx.measureText(text).width;
      ctx.font = `600 ${10 * u}px Manrope, sans-serif`;
      const w2 = ctx.measureText(sub).width;
      const w = Math.max(w1, w2) + 20 * u, hgt = 40 * u, y = 12 * u;
      const left = align === 'left' ? px : px - w;
      ctx.fillStyle = 'rgba(0,0,0,.55)';
      ctx.beginPath(); ctx.roundRect(left, y, w, hgt, 12 * u); ctx.fill();
      ctx.fillStyle = '#fff'; ctx.textAlign = 'left';
      ctx.font = `800 ${11 * u}px Manrope, sans-serif`; ctx.fillText(text, left + 10 * u, y + 17 * u);
      ctx.fillStyle = 'rgba(255,255,255,.75)';
      ctx.font = `600 ${10 * u}px Manrope, sans-serif`; ctx.fillText(sub, left + 10 * u, y + 31 * u);
      ctx.restore();
    };
    const fade = v => Math.max(0, Math.min(1, v));
    pill(t('before').toUpperCase(), fmtDate(A.date), 12 * u, 'left', x == null ? 1 : fade((x - 30 * u) / (60 * u)));
    pill(t('after').toUpperCase(), fmtDate(B.date), W - 12 * u, 'right', x == null ? 1 : fade((W - x - 30 * u) / (60 * u)));
  }

  // drag anywhere on the photo
  let drag = null;
  const target = () => mode === 'line' ? canvas : morphCanvas;
  for (const c of [canvas, morphCanvas]) {
    c.addEventListener('pointerdown', e => { drag = e.pointerId; c.setPointerCapture(e.pointerId); move(e); });
    c.addEventListener('pointermove', e => { if (drag === e.pointerId) move(e); });
    c.addEventListener('pointerup', () => { drag = null; });
    c.addEventListener('pointercancel', () => { drag = null; });
  }
  function move(e) {
    const r = target().getBoundingClientRect();
    split = Math.max(0, Math.min(1, (e.clientX - r.left) / r.width));
    if (mode === 'line') drawLine(); else { stage.setPos(split); slider.value = split; }
  }

  // ---------- smooth mode ----------
  let smoothReady = false;
  async function setMode(m) {
    mode = m; settings.compareMode = m; saveSettings();
    modeBtn.replaceChildren(icon(m === 'line' ? 'split' : 'spark', 22), h('span', {}, m === 'line' ? t('modeLine') : t('modeSmooth')));
    canvas.style.display = m === 'line' ? '' : 'none';
    morphCanvas.style.display = m === 'line' ? 'none' : '';
    diffs.style.display = m === 'line' ? '' : 'none';
    sliderWrap.style.display = m === 'line' ? 'none' : 'flex';
    slider.value = split;
    if (m === 'line') { drawLine(); return; }
    if (!smoothReady) {
      await ensureAnalyzed([A, B], track);
      const fresh = trackItems(track).map((it, i) => ({ ...it, index: i }));
      A = fresh.find(x => x.date === dateA) || A; B = fresh.find(x => x.date === dateB) || B;
      stage.overlayTop = true;
      stage.setItems([A, B], split);
      smoothReady = true;
    }
    stage.activate(); stage.setPos(split); stage.invalidate();
  }

  // ---------- differences row ----------
  function renderDiffs() {
    diffs.innerHTML = '';
    for (const m of enabledMetrics()) {
      const a = A.values[m.id], b = B.values[m.id];
      if (typeof a !== 'number' || typeof b !== 'number') continue;
      let txt;
      if (m.type === 'number') {
        const d = b - a, dec = metricDec(m), unit = metricUnit(m);
        txt = (d > 0 ? '+' : d < 0 ? '−' : '±') + fmtNum(Math.abs(d), dec) + (unit ? ' ' + unit : '');
      } else txt = `${a} → ${b}`;
      diffs.append(h('div', { class: 'diff' }, h('span', {}, metricName(m)), h('b', {}, txt)));
    }
    const days = Math.round((new Date(dateB) - new Date(dateA)) / 86400000);
    diffs.prepend(h('div', { class: 'diff' }, h('span', {}, t('period')), h('b', {}, t('daysN', { n: days }))));
  }

  // ---------- save as one image (before | after) ----------
  async function saveImage() {
    if (!imgA || !imgB) return;
    const W = 1080, H = 1440, gap = 16;
    const c = makeCanvas(W * 2 + gap, H);
    const ctx = c.getContext('2d');
    ctx.fillStyle = '#0c0c12'; ctx.fillRect(0, 0, c.width, H);
    const one = (img, it, x0, label) => {
      const t0 = makeCanvas(W, H), tc = t0.getContext('2d');
      tc.drawImage(img, 0, 0, W, H);
      drawOverlay(tc, W, H, it, it, 0, { top: false });
      const u = W / 360;
      tc.font = `800 ${15 * u}px Manrope, sans-serif`;
      const lw = tc.measureText(label).width;
      tc.font = `600 ${12 * u}px Manrope, sans-serif`;
      const dw = tc.measureText(fmtDate(it.date)).width;
      const w = Math.max(lw, dw) + 24 * u;
      tc.fillStyle = 'rgba(0,0,0,.55)'; tc.beginPath(); tc.roundRect(14 * u, 14 * u, w, 50 * u, 14 * u); tc.fill();
      tc.fillStyle = '#fff'; tc.font = `800 ${15 * u}px Manrope, sans-serif`; tc.fillText(label, 26 * u, 36 * u);
      tc.fillStyle = 'rgba(255,255,255,.8)'; tc.font = `600 ${12 * u}px Manrope, sans-serif`; tc.fillText(fmtDate(it.date), 26 * u, 54 * u);
      ctx.drawImage(t0, x0, 0);
    };
    one(imgA, A, 0, t('before').toUpperCase());
    one(imgB, B, W + gap, t('after').toUpperCase());
    const blob = await canvasToBlob(c, 'image/jpeg', 0.92);
    shareFileDialog(blob, `kadr-${track}-${dateA}_${dateB}.jpg`, 'image/jpeg', t('imageReady'));
  }

  pushScreen({ el, onShow: () => { if (mode === 'smooth') stage.activate(); }, destroy: () => { ro.disconnect(); stage.destroy(); imgA && imgA.close && imgA.close(); imgB && imgB.close && imgB.close(); } });
  renderDiffs();
  (async () => {
    const [ba, bb] = await Promise.all([getBlob(A.photo.id), getBlob(B.photo.id)]);
    if (!ba || !bb) { toast('Error'); return; }
    [imgA, imgB] = await Promise.all([createImageBitmap(ba), createImageBitmap(bb)]);
    setMode(mode);
  })();
}
