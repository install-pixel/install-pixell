// WebGL morph renderer. Two photos are warped along matching landmarks (Delaunay triangle mesh)
// toward an in-between shape and blended, with colour/brightness equalised — the person "transforms"
// instead of one picture fading over another.
import { getBlob } from './db.js';
import { faceOvalIdx, faceFeatureIdx } from './vision.js';

const VS = `
precision highp float;
attribute vec2 aA; attribute vec2 aB;
uniform float uT;
varying vec2 vA; varying vec2 vB;
void main(){
  vec2 p = mix(aA, aB, uT);
  vA = aA; vB = aB;
  gl_Position = vec4(p.x*2.0-1.0, 1.0-p.y*2.0, 0.0, 1.0);
}`;
const FS = `
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D uTA; uniform sampler2D uTB; uniform float uM;
uniform vec3 uGA; uniform vec3 uOA; uniform vec3 uGB; uniform vec3 uOB;
varying vec2 vA; varying vec2 vB;
void main(){
  vec3 a = texture2D(uTA, vA).rgb * uGA + uOA;
  vec3 b = texture2D(uTB, vB).rgb * uGB + uOB;
  gl_FragColor = vec4(clamp(mix(a, b, uM), 0.0, 1.0), 1.0);
}`;

const BORDER = (() => {
  const p = [];
  const n = 4;
  for (let i = 0; i <= n; i++) { const v = i / n; p.push(v, 0, v, 1); }
  for (let i = 1; i < n; i++) { const v = i / n; p.push(0, v, 1, v); }
  return p;
})();

export class Morpher {
  constructor() {
    this.canvas = document.createElement('canvas');
    this.canvas.width = 540; this.canvas.height = 720;
    this.tex = new Map(); // photoId -> {tex, last}
    this.loading = new Map();
    this.pairCache = new Map();
    this.onTexture = null;
    this.init();
    this.canvas.addEventListener('webglcontextlost', e => { e.preventDefault(); this.lost = true; });
    this.canvas.addEventListener('webglcontextrestored', () => { this.lost = false; this.tex.clear(); this.pairCache.clear(); this.init(); this.onTexture && this.onTexture(); });
  }

  init() {
    const gl = this.gl = this.canvas.getContext('webgl', { preserveDrawingBuffer: true, antialias: true, premultipliedAlpha: false });
    if (!gl) { this.failed = true; return; }
    const sh = (type, src) => { const s = gl.createShader(type); gl.shaderSource(s, src); gl.compileShader(s); if (!gl.getShaderParameter(s, gl.COMPILE_STATUS)) throw new Error(gl.getShaderInfoLog(s)); return s; };
    const pr = gl.createProgram();
    gl.attachShader(pr, sh(gl.VERTEX_SHADER, VS)); gl.attachShader(pr, sh(gl.FRAGMENT_SHADER, FS));
    gl.linkProgram(pr);
    if (!gl.getProgramParameter(pr, gl.LINK_STATUS)) { console.error('link', gl.getProgramInfoLog(pr)); this.failed = true; return; }
    gl.useProgram(pr);
    this.pr = pr;
    this.loc = {};
    for (const n of ['uT', 'uM', 'uTA', 'uTB', 'uGA', 'uOA', 'uGB', 'uOB']) this.loc[n] = gl.getUniformLocation(pr, n);
    this.aA = gl.getAttribLocation(pr, 'aA'); this.aB = gl.getAttribLocation(pr, 'aB');
    this.bufA = gl.createBuffer(); this.bufB = gl.createBuffer(); this.bufI = gl.createBuffer();
    gl.uniform1i(this.loc.uTA, 0); gl.uniform1i(this.loc.uTB, 1);
    this.ext32 = gl.getExtension('OES_element_index_uint');
    this.curPair = null;
  }

  setSize(w, h) {
    w = Math.max(30, Math.round(w)); h = Math.max(40, Math.round(h));
    if (this.canvas.width !== w || this.canvas.height !== h) { this.canvas.width = w; this.canvas.height = h; }
  }

  // ---------- textures ----------
  hasTex(photo) { return this.tex.has(photo.id); }
  async loadTex(photo) {
    if (!photo || this.failed) return;
    if (this.tex.has(photo.id)) { this.tex.get(photo.id).last = performance.now(); return; }
    if (this.loading.has(photo.id)) return this.loading.get(photo.id);
    const p = (async () => {
      const blob = await getBlob(photo.id);
      if (!blob) return;
      const bmp = await createImageBitmap(blob);
      const gl = this.gl;
      const tex = gl.createTexture();
      gl.bindTexture(gl.TEXTURE_2D, tex);
      gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL, false);
      gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, bmp);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
      bmp.close && bmp.close();
      this.tex.set(photo.id, { tex, last: performance.now() });
      this.evict();
      this.onTexture && this.onTexture();
    })().catch(e => console.warn('texture', e)).finally(() => this.loading.delete(photo.id));
    this.loading.set(photo.id, p);
    return p;
  }
  evict(keep = 8) {
    if (this.tex.size <= keep) return;
    const arr = [...this.tex.entries()].sort((a, b) => a[1].last - b[1].last);
    while (arr.length > keep) {
      const [id, v] = arr.shift();
      if (this.keepIds && this.keepIds.has(id)) continue;
      this.gl.deleteTexture(v.tex); this.tex.delete(id);
    }
  }

  // ---------- geometry ----------
  pairGeometry(A, B) {
    const key = A.id + '|' + B.id + '|' + (A.an || 0) + (B.an || 0);
    if (this.pairCache.has(key)) return this.pairCache.get(key);
    const pa = [...BORDER], pb = [...BORDER];
    const push = (ax, ay, bx, by) => {
      if (!(ax > 0.003 && ax < 0.997 && ay > 0.003 && ay < 0.997 && bx > 0.003 && bx < 0.997 && by > 0.003 && by < 0.997)) return;
      pa.push(ax, ay); pb.push(bx, by);
    };
    const bothFace = A.face && B.face && A.face.length === B.face.length;
    if (bothFace) {
      // Dense face mesh for face shots; feature subset when the face is part of a body shot.
      const body = A.pose && B.pose && faceSize(A.face) < 0.22;
      const idx = body ? faceFeatureIdx() : null;
      if (idx && idx.length) for (const i of idx) push(A.face[2 * i], A.face[2 * i + 1], B.face[2 * i], B.face[2 * i + 1]);
      else for (let i = 0; i < A.face.length / 2; i++) push(A.face[2 * i], A.face[2 * i + 1], B.face[2 * i], B.face[2 * i + 1]);
      // Rings around the face so hair, ears and neck follow the head smoothly.
      if (!body) {
        const oval = faceOvalIdx();
        const ca = centroid(A.face, oval), cb = centroid(B.face, oval);
        for (const s of [1.35, 1.8, 2.4]) for (let k = 0; k < oval.length; k += 2) {
          const i = oval[k];
          push(ca[0] + (A.face[2 * i] - ca[0]) * s, ca[1] + (A.face[2 * i + 1] - ca[1]) * s,
            cb[0] + (B.face[2 * i] - cb[0]) * s, cb[1] + (B.face[2 * i + 1] - cb[1]) * s);
        }
      }
    }
    if (A.pose && B.pose) {
      const skipFace = bothFace;
      for (let i = 0; i < 33; i++) {
        if (skipFace && i <= 10) continue;
        if (A.pose.vis[i] < 0.6 || B.pose.vis[i] < 0.6) continue;
        push(A.pose.pts[2 * i], A.pose.pts[2 * i + 1], B.pose.pts[2 * i], B.pose.pts[2 * i + 1]);
      }
    }
    // triangulate the average shape
    const n = pa.length / 2;
    const mid = new Float64Array(n * 2);
    for (let i = 0; i < n * 2; i++) mid[i] = (pa[i] + pb[i]) / 2;
    let tri;
    try { tri = new window.Delaunator(mid).triangles; } catch { tri = null; }
    if (!tri || !tri.length) { // fallback: two triangles covering the frame
      pa.length = 0; pb.length = 0; pa.push(0, 0, 1, 0, 0, 1, 1, 1); pb.push(...pa);
      tri = new Uint32Array([0, 1, 2, 1, 3, 2]);
    }
    const g = { a: new Float32Array(pa), b: new Float32Array(pb), idx: n > 65000 && this.ext32 ? new Uint32Array(tri) : new Uint16Array(tri), count: tri.length };
    if (this.pairCache.size > 400) this.pairCache.clear();
    this.pairCache.set(key, g);
    return g;
  }

  // ---------- draw ----------
  // A, B: photo metas; t in [0,1]. Returns true if drawn with both textures.
  render(A, B, t) {
    if (this.failed || this.lost) return false;
    const gl = this.gl;
    if (!B) { B = A; t = 0; }
    const ta = this.tex.get(A.id), tb = this.tex.get(B.id);
    if (!ta) return false;
    if (!tb) { B = A; t = 0; }
    const tbx = this.tex.get(B.id);
    ta.last = tbx.last = performance.now();
    const g = this.pairGeometry(A, B);
    if (this.curPair !== g) {
      gl.bindBuffer(gl.ARRAY_BUFFER, this.bufA); gl.bufferData(gl.ARRAY_BUFFER, g.a, gl.STATIC_DRAW);
      gl.bindBuffer(gl.ARRAY_BUFFER, this.bufB); gl.bufferData(gl.ARRAY_BUFFER, g.b, gl.STATIC_DRAW);
      gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER, this.bufI); gl.bufferData(gl.ELEMENT_ARRAY_BUFFER, g.idx, gl.STATIC_DRAW);
      this.curPair = g;
    }
    gl.viewport(0, 0, this.canvas.width, this.canvas.height);
    gl.clearColor(0, 0, 0, 1); gl.clear(gl.COLOR_BUFFER_BIT);
    gl.useProgram(this.pr);
    gl.bindBuffer(gl.ARRAY_BUFFER, this.bufA); gl.enableVertexAttribArray(this.aA); gl.vertexAttribPointer(this.aA, 2, gl.FLOAT, false, 0, 0);
    gl.bindBuffer(gl.ARRAY_BUFFER, this.bufB); gl.enableVertexAttribArray(this.aB); gl.vertexAttribPointer(this.aB, 2, gl.FLOAT, false, 0, 0);
    gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER, this.bufI);
    gl.activeTexture(gl.TEXTURE0); gl.bindTexture(gl.TEXTURE_2D, ta.tex);
    gl.activeTexture(gl.TEXTURE1); gl.bindTexture(gl.TEXTURE_2D, tbx.tex);
    gl.uniform1f(this.loc.uT, t); gl.uniform1f(this.loc.uM, t);
    const [ga, oa, gb, ob] = colorMatch(A.stats, B.stats, t);
    gl.uniform3fv(this.loc.uGA, ga); gl.uniform3fv(this.loc.uOA, oa);
    gl.uniform3fv(this.loc.uGB, gb); gl.uniform3fv(this.loc.uOB, ob);
    gl.drawElements(gl.TRIANGLES, g.count, g.idx instanceof Uint32Array ? gl.UNSIGNED_INT : gl.UNSIGNED_SHORT, 0);
    return !!tb;
  }
}

function faceSize(f) {
  let x0 = 1, x1 = 0;
  for (let i = 0; i < f.length; i += 2) { if (f[i] < x0) x0 = f[i]; if (f[i] > x1) x1 = f[i]; }
  return x1 - x0;
}
function centroid(p, idx) {
  let x = 0, y = 0;
  for (const i of idx) { x += p[2 * i]; y += p[2 * i + 1]; }
  return [x / idx.length, y / idx.length];
}
// Equalise brightness/colour: both images are mapped toward the interpolated mean/std,
// so a darker or warmer photo does not "flash" during the transition.
const K = 0.85;
const ONE = new Float32Array([1, 1, 1]), ZERO = new Float32Array([0, 0, 0]);
function colorMatch(SA, SB, t) {
  if (!SA || !SB) return [ONE, ZERO, ONE, ZERO];
  const ga = new Float32Array(3), oa = new Float32Array(3), gb = new Float32Array(3), ob = new Float32Array(3);
  for (let k = 0; k < 3; k++) {
    const mt = SA.m[k] + (SB.m[k] - SA.m[k]) * t;
    const st = SA.s[k] + (SB.s[k] - SA.s[k]) * t;
    const fit = (m, s, g, o) => {
      const gain = clamp(1 + (st / s - 1) * K, 0.6, 1.6);
      const mean = m + (mt - m) * K;
      g[k] = gain; o[k] = mean - m * gain;
    };
    fit(SA.m[k], SA.s[k], ga, oa);
    fit(SB.m[k], SB.s[k], gb, ob);
  }
  return [ga, oa, gb, ob];
}
const clamp = (v, a, b) => Math.min(b, Math.max(a, v));
