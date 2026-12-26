// A display canvas that shows a list of track items at a fractional position (scrub/playback),
// composited from the shared WebGL morpher plus the stats overlay. What you see is what gets recorded.
import { Morpher } from './morph.js';
import { drawOverlay } from './overlay.js';

let shared = null;
export function morpher() { return shared || (shared = new Morpher()); }

export class Stage {
  constructor(canvas) {
    this.canvas = canvas;
    this.ctx = canvas.getContext('2d');
    this.items = [];
    this.pos = 0;
    this.overlay = true;
    this.raf = 0;
    this.m = morpher();
    this.ro = new ResizeObserver(() => this.resize());
    this.ro.observe(canvas);
    this.resize();
  }
  activate() { this.m.onTexture = () => this.invalidate(); this.invalidate(); }
  destroy() { this.ro.disconnect(); cancelAnimationFrame(this.raf); if (this.m.onTexture && this.active) this.m.onTexture = null; }

  resize() {
    const r = this.canvas.getBoundingClientRect();
    if (!r.width) return;
    const dpr = Math.min(window.devicePixelRatio || 1, 2.5);
    let w = Math.round(r.width * dpr), h = Math.round(r.height * dpr);
    if (w > 1080) { h = Math.round(h * 1080 / w); w = 1080; }
    if (this.canvas.width !== w || this.canvas.height !== h) { this.canvas.width = w; this.canvas.height = h; this.invalidate(); }
  }
  setItems(items, pos = items.length - 1) {
    this.items = items;
    this.pos = Math.max(0, Math.min(pos, items.length - 1));
    this.invalidate();
  }
  setPos(p) {
    const max = Math.max(0, this.items.length - 1);
    p = Math.max(0, Math.min(max, p));
    if (p !== this.pos) { this.pos = p; this.invalidate(); }
  }
  invalidate() {
    if (this.raf) return;
    this.raf = requestAnimationFrame(() => { this.raf = 0; this.draw(); });
  }
  pair() {
    const n = this.items.length;
    if (!n) return null;
    const i = Math.min(n - 1, Math.floor(this.pos + 1e-6));
    const t = Math.min(1, Math.max(0, this.pos - i));
    return { a: this.items[i], b: this.items[i + 1] || null, t: this.items[i + 1] ? t : 0, i };
  }
  // preload textures around the current position (ahead for playback)
  preload(ahead = 2) {
    const p = this.pair(); if (!p) return;
    const keep = new Set();
    for (let k = p.i - 1; k <= p.i + 1 + ahead; k++) {
      const it = this.items[k];
      if (it) { keep.add(it.photo.id); this.m.loadTex(it.photo); }
    }
    this.m.keepIds = keep;
  }
  ready(k) { const it = this.items[k]; return !it || this.m.hasTex(it.photo); }

  draw() {
    const { ctx, canvas } = this;
    const W = canvas.width, H = canvas.height;
    const p = this.pair();
    if (!p) { ctx.clearRect(0, 0, W, H); return; }
    this.preload(this.ahead || 2);
    this.m.setSize(W, H);
    let ok = this.m.render(p.a.photo, p.b && p.b.photo, p.t);
    if (!ok && p.b && this.m.hasTex(p.b.photo)) ok = this.m.render(p.b.photo, null, 0);
    if (this.m.hasTex(p.a.photo) || ok) ctx.drawImage(this.m.canvas, 0, 0, W, H);
    else if (!this.m.failed) return; // keep the previous frame until the texture arrives
    else { ctx.fillStyle = '#111'; ctx.fillRect(0, 0, W, H); }
    if (this.overlay) drawOverlay(ctx, W, H, p.a, p.b, p.t, { top: this.overlayTop !== false });
    this.onDraw && this.onDraw(p);
  }
}
