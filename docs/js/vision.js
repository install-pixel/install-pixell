// MediaPipe wrapper: face landmarks (478 pts), pose landmarks (33 pts) + person mask.
// Everything is loaded from this site (works offline once cached).
let ready = null;
let face = null, pose = null, FL = null;

const base = new URL('../', import.meta.url).href;

export function warmup() {
  if (ready) return ready;
  ready = (async () => {
    const mp = await import('../vendor/mediapipe/vision_bundle.mjs');
    FL = mp.FaceLandmarker;
    const fileset = await mp.FilesetResolver.forVisionTasks(base + 'vendor/mediapipe/wasm');
    face = await mp.FaceLandmarker.createFromOptions(fileset, {
      baseOptions: { modelAssetPath: base + 'models/face_landmarker.task', delegate: 'CPU' },
      runningMode: 'IMAGE', numFaces: 1,
    });
    pose = await mp.PoseLandmarker.createFromOptions(fileset, {
      baseOptions: { modelAssetPath: base + 'models/pose_landmarker_lite.task', delegate: 'CPU' },
      runningMode: 'IMAGE', numPoses: 1, outputSegmentationMasks: true,
    });
  })();
  ready.catch(e => { console.warn('vision init failed', e); ready = null; });
  return ready;
}

function uniqIdx(conns) {
  const s = new Set();
  for (const c of conns) { s.add(c.start); s.add(c.end); }
  return [...s];
}
export function faceContours() {
  if (!FL) return null;
  return {
    oval: FL.FACE_LANDMARKS_FACE_OVAL,
    parts: [FL.FACE_LANDMARKS_LEFT_EYE, FL.FACE_LANDMARKS_RIGHT_EYE, FL.FACE_LANDMARKS_LEFT_EYEBROW,
      FL.FACE_LANDMARKS_RIGHT_EYEBROW, FL.FACE_LANDMARKS_LIPS],
  };
}
export function faceOvalIdx() { return FL ? uniqIdx(FL.FACE_LANDMARKS_FACE_OVAL) : []; }
export function faceFeatureIdx() {
  if (!FL) return [];
  return uniqIdx([...FL.FACE_LANDMARKS_FACE_OVAL, ...FL.FACE_LANDMARKS_LEFT_EYE, ...FL.FACE_LANDMARKS_RIGHT_EYE,
    ...FL.FACE_LANDMARKS_LEFT_EYEBROW, ...FL.FACE_LANDMARKS_RIGHT_EYEBROW, ...FL.FACE_LANDMARKS_LIPS]);
}

// canvas: a 3:4 canvas with the photo. Returns {face: [x,y,...]|null, pose: {pts:[x,y,...], vis:[...]}|null, mask:{w,h,data}|null}
export async function analyze(canvas, wantPose) {
  await warmup();
  const out = { face: null, pose: null, mask: null };
  try {
    const r = face.detect(canvas);
    if (r.faceLandmarks && r.faceLandmarks[0]) out.face = flat(r.faceLandmarks[0]);
  } catch (e) { console.warn('face detect', e); }
  if (wantPose) {
    try {
      const r = pose.detect(canvas);
      if (r.landmarks && r.landmarks[0]) {
        const lm = r.landmarks[0];
        out.pose = { pts: flat(lm), vis: lm.map(p => +(p.visibility ?? 1).toFixed(3)) };
      }
      if (r.segmentationMasks && r.segmentationMasks[0]) {
        const m = r.segmentationMasks[0];
        out.mask = { w: m.width, h: m.height, data: m.getAsFloat32Array().slice() };
        m.close && m.close();
      }
    } catch (e) { console.warn('pose detect', e); }
  }
  return out;
}
function flat(lm) {
  const a = new Array(lm.length * 2);
  for (let i = 0; i < lm.length; i++) { a[2 * i] = +lm[i].x.toFixed(5); a[2 * i + 1] = +lm[i].y.toFixed(5); }
  return a;
}
