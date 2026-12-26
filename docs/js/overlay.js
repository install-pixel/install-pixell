// Draws the stats layer on top of the photo. Every value interpolates between two days,
// so numbers roll smoothly and the mood face redraws itself while you scrub or play.
import { fmtDate, fmtNum } from './i18n.js';
import { enabledMetrics, metricName, metricUnit, metricDec } from './store.js';

const FONT = 'Manrope, system-ui, sans-serif';

// a, b: {date, values, index} ; t: 0..1
export function drawOverlay(ctx, W, H, a, b, t, opts = {}) {
  if (!a) return;
  if (!b) { b = a; t = 0; }
  const u = W / 360; // design unit
  ctx.save();
  ctx.textBaseline = 'alphabetic';

  // --- top: date + day number ---
  if (opts.top !== false) {
  const g1 = ctx.createLinearGradient(0, 0, 0, 70 * u);
  g1.addColorStop(0, 'rgba(0,0,0,0.38)'); g1.addColorStop(1, 'rgba(0,0,0,0)');
  ctx.fillStyle = g1; ctx.fillRect(0, 0, W, 70 * u);
  const da = fmtDate(a.date), db = fmtDate(b.date);
  ctx.font = `700 ${15 * u}px ${FONT}`;
  crossText(ctx, da, db, t, 16 * u, 30 * u, 'left');
  ctx.font = `600 ${13 * u}px ${FONT}`;
  ctx.fillStyle = 'rgba(255,255,255,0.75)';
  crossText(ctx, '№ ' + (a.index + 1), '№ ' + (b.index + 1), t, W - 16 * u, 30 * u, 'right', 0.75);
  }

  // --- bottom: stats in fixed slots ---
  const ms = enabledMetrics();
  if (ms.length) {
    const bh = 92 * u;
    const g2 = ctx.createLinearGradient(0, H - bh, 0, H);
    g2.addColorStop(0, 'rgba(0,0,0,0)'); g2.addColorStop(1, 'rgba(0,0,0,0.6)');
    ctx.fillStyle = g2; ctx.fillRect(0, H - bh, W, bh);
    const n = ms.length;
    const slotW = (W - 16 * u) / n;
    ms.forEach((m, i) => {
      const cx = 8 * u + slotW * (i + 0.5);
      const va = a.values[m.id], vb = b.values[m.id];
      ctx.textAlign = 'center';
      // label: shrink to fit the slot instead of cutting the word
      const label = metricName(m).toUpperCase();
      let ls = 9.5;
      ctx.font = `700 ${ls * u}px ${FONT}`;
      const lw = ctx.measureText(label).width, lmax = slotW - 4 * u;
      if (lw > lmax) { ls = Math.max(6, ls * lmax / lw); ctx.font = `700 ${ls * u}px ${FONT}`; }
      ctx.fillStyle = 'rgba(255,255,255,0.7)';
      ctx.fillText(label, cx, H - 58 * u);
      const y = H - 26 * u;
      if (m.type === 'mood') {
        const v = mix(va, vb, t);
        if (v != null) drawMood(ctx, cx, H - 33 * u, 14 * u, v);
        else dash(ctx, cx, y, u);
      } else if (m.type === 'scale') {
        const v = mix(va, vb, t);
        if (v != null) drawScale(ctx, cx, H - 32 * u, u, v, slotW);
        else dash(ctx, cx, y, u);
      } else {
        const v = mix(va, vb, t);
        if (v == null) { dash(ctx, cx, y, u); return; }
        const dec = metricDec(m);
        const unit = metricUnit(m);
        const num = fmtNum(v, dec);
        ctx.font = `800 ${20 * u}px ${FONT}`;
        const nw = ctx.measureText(num).width;
        ctx.font = `600 ${11 * u}px ${FONT}`;
        const uw = unit ? ctx.measureText(unit).width + 3 * u : 0;
        let size = 20;
        const maxW = slotW - 8 * u;
        if (nw + uw > maxW) size = Math.max(12, 20 * maxW / (nw + uw));
        ctx.font = `800 ${size * u}px ${FONT}`;
        const nw2 = ctx.measureText(num).width;
        const x0 = cx - (nw2 + uw) / 2;
        ctx.textAlign = 'left';
        ctx.fillStyle = '#fff';
        ctx.fillText(num, x0, y);
        if (unit) {
          ctx.font = `600 ${11 * u}px ${FONT}`;
          ctx.fillStyle = 'rgba(255,255,255,0.75)';
          ctx.fillText(unit, x0 + nw2 + 3 * u, y);
        }
      }
    });
  }
  ctx.restore();
}

function mix(a, b, t) {
  const na = typeof a === 'number', nb = typeof b === 'number';
  if (na && nb) return a + (b - a) * t;
  if (na) return t < 0.5 ? a : null;
  if (nb) return t >= 0.5 ? b : null;
  return null;
}
function dash(ctx, cx, y, u) {
  ctx.textAlign = 'center'; ctx.font = `700 ${18 * u}px ${FONT}`; ctx.fillStyle = 'rgba(255,255,255,0.5)';
  ctx.fillText('—', cx, y);
}
function crossText(ctx, sa, sb, t, x, y, align, alpha = 1) {
  ctx.textAlign = align;
  if (sa === sb) { ctx.globalAlpha = alpha; ctx.fillStyle = '#fff'; ctx.fillText(sa, x, y); ctx.globalAlpha = 1; return; }
  // never both at once: the old text leaves (0.30–0.50), then the new one arrives (0.50–0.70)
  const out = smooth(clamp((t - 0.3) / 0.2, 0, 1)), inn = smooth(clamp((t - 0.5) / 0.2, 0, 1));
  const fs = parseFloat(ctx.font.match(/(\d+(\.\d+)?)px/)[1]);
  ctx.fillStyle = '#fff';
  if (out < 1) { ctx.globalAlpha = (1 - out) * alpha; ctx.fillText(sa, x, y - out * fs * 0.5); }
  if (inn > 0) { ctx.globalAlpha = inn * alpha; ctx.fillText(sb, x, y + (1 - inn) * fs * 0.5); }
  ctx.globalAlpha = 1;
}
const clamp = (v, a, b) => Math.min(b, Math.max(a, v));
const smooth = x => x * x * (3 - 2 * x);

// 5 dots, the fractional one partly filled
function drawScale(ctx, cx, cy, u, v, slotW) {
  const r = Math.min(4.2 * u, slotW / 16);
  const gap = r * 2.7;
  const x0 = cx - gap * 2;
  for (let i = 0; i < 5; i++) {
    const f = clamp(v - i, 0, 1);
    const x = x0 + gap * i;
    ctx.beginPath(); ctx.arc(x, cy, r, 0, Math.PI * 2);
    ctx.fillStyle = 'rgba(255,255,255,0.22)'; ctx.fill();
    if (f > 0) {
      ctx.beginPath(); ctx.arc(x, cy, r * (0.35 + 0.65 * f), 0, Math.PI * 2);
      ctx.fillStyle = `rgba(255,214,120,${0.4 + 0.6 * f})`; ctx.fill();
    }
  }
}

// Mood face, continuous in v ∈ [1,5]: colour, mouth curve, brows, cheeks all morph.
const MOOD_COLORS = [[124, 140, 255], [150, 170, 240], [255, 214, 110], [255, 196, 70], [255, 170, 40]];
export function moodColor(v) {
  const x = clamp(v, 1, 5) - 1, i = Math.min(3, Math.floor(x)), f = x - i;
  const a = MOOD_COLORS[i], b = MOOD_COLORS[i + 1];
  return a.map((c, k) => Math.round(c + (b[k] - c) * f));
}
export function drawMood(ctx, cx, cy, r, v) {
  const u = (clamp(v, 1, 5) - 1) / 4; // 0 sad … 1 happy
  const [cr, cg, cb] = moodColor(v);
  ctx.save();
  // face
  const grd = ctx.createRadialGradient(cx - r * 0.35, cy - r * 0.4, r * 0.1, cx, cy, r);
  grd.addColorStop(0, `rgb(${Math.min(255, cr + 40)},${Math.min(255, cg + 40)},${Math.min(255, cb + 40)})`);
  grd.addColorStop(1, `rgb(${cr},${cg},${cb})`);
  ctx.beginPath(); ctx.arc(cx, cy, r, 0, Math.PI * 2); ctx.fillStyle = grd; ctx.fill();
  const ink = 'rgba(40,30,30,0.9)';
  // cheeks
  const ch = clamp((u - 0.55) / 0.45, 0, 1);
  if (ch > 0) {
    ctx.fillStyle = `rgba(255,110,110,${0.35 * ch})`;
    ctx.beginPath(); ctx.ellipse(cx - r * 0.55, cy + r * 0.18, r * 0.18, r * 0.11, 0, 0, Math.PI * 2); ctx.fill();
    ctx.beginPath(); ctx.ellipse(cx + r * 0.55, cy + r * 0.18, r * 0.18, r * 0.11, 0, 0, Math.PI * 2); ctx.fill();
  }
  // eyes (squint a bit when very happy)
  ctx.fillStyle = ink;
  const eh = r * (0.16 - 0.06 * clamp((u - 0.75) / 0.25, 0, 1));
  for (const s of [-1, 1]) { ctx.beginPath(); ctx.ellipse(cx + s * r * 0.34, cy - r * 0.18, r * 0.1, eh, 0, 0, Math.PI * 2); ctx.fill(); }
  // brows (sad → slanted, fade out as mood rises)
  const bs = clamp((0.45 - u) / 0.45, 0, 1);
  if (bs > 0) {
    ctx.strokeStyle = `rgba(40,30,30,${0.9 * bs})`; ctx.lineWidth = r * 0.09; ctx.lineCap = 'round';
    for (const s of [-1, 1]) {
      ctx.beginPath();
      ctx.moveTo(cx + s * r * 0.2, cy - r * (0.42 + 0.1 * bs));
      ctx.lineTo(cx + s * r * 0.5, cy - r * (0.42 - 0.02 * bs));
      ctx.stroke();
    }
  }
  // mouth: quadratic curve, curvature from frown (-) to smile (+); opens up when very happy
  const curve = (u - 0.5) * 2; // -1..1
  const mw = r * (0.36 + 0.14 * Math.abs(curve));
  const my = cy + r * 0.38 - curve * r * 0.06;
  const ctrl = my + curve * r * 0.42;
  const open = clamp((u - 0.7) / 0.3, 0, 1);
  ctx.lineWidth = r * 0.1; ctx.lineCap = 'round'; ctx.strokeStyle = ink;
  ctx.beginPath(); ctx.moveTo(cx - mw, my); ctx.quadraticCurveTo(cx, ctrl, cx + mw, my); ctx.stroke();
  if (open > 0) {
    ctx.beginPath(); ctx.moveTo(cx - mw, my);
    ctx.quadraticCurveTo(cx, ctrl, cx + mw, my);
    ctx.quadraticCurveTo(cx, my + (ctrl - my) * 0.25, cx - mw, my);
    ctx.fillStyle = `rgba(120,30,40,${open})`; ctx.fill();
  }
  ctx.restore();
}
