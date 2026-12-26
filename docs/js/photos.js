// Saving photos and analysing them in the background (landmarks, silhouette outline, colour stats).
import * as db from './db.js';
import * as store from './store.js';
import { PHOTO_W, PHOTO_H } from './store.js';
import { analyze, warmup, faceContours } from './vision.js';

export function canvasToBlob(c, type = 'image/jpeg', q = 0.9) {
  return new Promise((res, rej) => c.toBlob(b => b ? res(b) : rej(new Error('toBlob failed')), type, q));
}
export function makeCanvas(w, h) {
  const c = document.createElement('canvas'); c.width = w; c.height = h; return c;
}

// Draw a source (video/image/bitmap) into a 3:4 canvas with center crop. mirror for selfie camera.
export function cropTo34(src, sw, sh, mirror = false, w = PHOTO_W, h = PHOTO_H) {
  const c = makeCanvas(w, h);
  const ctx = c.getContext('2d');
  const target = w / h;
  let cw = sw, ch = sw / target;
  if (ch > sh) { ch = sh; cw = sh * target; }
  const cx = (sw - cw) / 2, cy = (sh - ch) / 2;
  if (mirror) { ctx.translate(w, 0); ctx.scale(-1, 1); }
  ctx.drawImage(src, cx, cy, cw, ch, 0, 0, w, h);
  return c;
}

function colorStats(canvas) {
  const s = makeCanvas(48, 64);
  const ctx = s.getContext('2d', { willReadFrequently: true });
  ctx.drawImage(canvas, 0, 0, 48, 64);
  const d = ctx.getImageData(0, 0, 48, 64).data;
  const n = d.length / 4;
  const m = [0, 0, 0], q = [0, 0, 0];
  for (let i = 0; i < d.length; i += 4) for (let k = 0; k < 3; k++) { const v = d[i + k] / 255; m[k] += v; q[k] += v * v; }
  const mean = m.map(v => v / n);
  const std = q.map((v, k) => Math.sqrt(Math.max(1e-4, v / n - mean[k] * mean[k])));
  return { m: mean.map(v => +v.toFixed(4)), s: std.map(v => +v.toFixed(4)) };
}

// Save a captured 1080x1440 canvas as the photo of (date, track). Returns photo meta.
export async function savePhoto(date, track, canvas, extra = {}) {
  const ts = Date.now();
  const id = `p_${date}_${track}_${ts}`;
  const thumbId = id + '_t';
  const blob = await canvasToBlob(canvas, 'image/jpeg', 0.9);
  const th = makeCanvas(150, 200);
  th.getContext('2d').drawImage(canvas, 0, 0, 150, 200);
  const thumb = await canvasToBlob(th, 'image/jpeg', 0.8);
  await db.putBlob(id, blob);
  await db.putBlob(thumbId, thumb);
  const meta = { id, thumb: thumbId, at: ts, stats: colorStats(canvas), an: 0, face: null, pose: null, outline: null, ...extra };
  let old = null;
  await store.updateDay(date, d => {
    d = d || { date, values: {}, photos: {} };
    d.photos = d.photos || {};
    // nothing changed? carry the previous day's values over automatically
    if (!d.values || !Object.keys(d.values).length) d.values = store.prefillValues(date);
    old = d.photos[track] || null;
    d.photos[track] = meta;
    d.updated = ts;
    return d;
  });
  if (old) db.deleteBlobs(store.photoBlobIds(old)).catch(() => {});
  queueAnalysis(date, track);
  return meta;
}

// ---------- background analysis ----------
let chain = Promise.resolve();
const pending = new Map();

export function queueAnalysis(date, track) {
  const key = date + '|' + track;
  if (pending.has(key)) return pending.get(key);
  const p = chain = chain.then(() => analyzeOne(date, track)).catch(e => console.warn('analysis', e));
  pending.set(key, p);
  p.finally(() => pending.delete(key));
  return p;
}

export async function analyzeMissing() {
  for (const d of store.getDays()) for (const tr in (d.photos || {})) if (!d.photos[tr].an) queueAnalysis(d.date, tr);
}

export async function ensureAnalyzed(items, track, onProgress) {
  const todo = items.filter(it => !it.photo.an);
  let done = 0;
  onProgress && onProgress(todo.length ? 0 : 1);
  for (const it of todo) {
    await queueAnalysis(it.date, track);
    done++;
    onProgress && onProgress(done / todo.length);
  }
}

async function analyzeOne(date, track) {
  const day = await db.getDay(date);
  const photo = day && day.photos && day.photos[track];
  if (!photo || photo.an) return;
  try { await warmup(); } catch { return; }
  const blob = await db.getBlob(photo.id);
  if (!blob) return;
  const bmp = await createImageBitmap(blob);
  const w = 540, h = 720;
  const c = makeCanvas(w, h);
  c.getContext('2d').drawImage(bmp, 0, 0, w, h);
  bmp.close && bmp.close();
  const r = await analyze(c, true);
  const outline = drawOutline(r, w, h);
  let outlineId = null;
  if (outline) {
    outlineId = photo.id + '_o';
    await db.putBlob(outlineId, await canvasToBlob(outline, 'image/png'));
  }
  await db.updateDay(date, d => {
    const p = d && d.photos && d.photos[track];
    if (!p || p.id !== photo.id) return undefined; // photo was replaced meanwhile
    p.an = 1; p.face = r.face; p.pose = r.pose; p.outline = outlineId;
    return d;
  });
  await store.refreshDay(date);
}

function drawOutline(r, w, h) {
  if (!r.mask && !r.face) return null;
  const c = makeCanvas(w, h);
  const ctx = c.getContext('2d');
  if (r.mask) {
    const { w: mw, h: mh, data } = r.mask;
    const img = new ImageData(mw, mh);
    const on = i => data[i] > 0.5;
    let count = 0;
    for (let y = 1; y < mh - 1; y++) for (let x = 1; x < mw - 1; x++) {
      const i = y * mw + x;
      if (on(i) && (!on(i - 1) || !on(i + 1) || !on(i - mw) || !on(i + mw))) {
        const o = i * 4; img.data[o] = img.data[o + 1] = img.data[o + 2] = 255; img.data[o + 3] = 255; count++;
      }
    }
    if (count > 50) {
      const mc = makeCanvas(mw, mh);
      mc.getContext('2d').putImageData(img, 0, 0);
      ctx.imageSmoothingEnabled = true;
      for (const [dx, dy] of [[0, 0], [1, 0], [0, 1], [1, 1]]) ctx.drawImage(mc, dx, dy, w, h);
    }
  }
  const fc = faceContours();
  if (r.face && fc) {
    const p = r.face;
    ctx.strokeStyle = 'rgba(255,255,255,0.95)';
    ctx.lineCap = 'round';
    const line = (conns, lw) => {
      ctx.lineWidth = lw; ctx.beginPath();
      for (const cn of conns) { ctx.moveTo(p[2 * cn.start] * w, p[2 * cn.start + 1] * h); ctx.lineTo(p[2 * cn.end] * w, p[2 * cn.end + 1] * h); }
      ctx.stroke();
    };
    line(fc.oval, 2.2);
    for (const part of fc.parts) line(part, 1.6);
  }
  return c;
}
