// IndexedDB storage: "days" (one record per date) and "blobs" (photos, thumbnails, outlines).
const DB_NAME = 'kadr';
let dbp = null;

function open() {
  if (dbp) return dbp;
  dbp = new Promise((resolve, reject) => {
    const r = indexedDB.open(DB_NAME, 1);
    r.onupgradeneeded = () => {
      const db = r.result;
      if (!db.objectStoreNames.contains('days')) db.createObjectStore('days', { keyPath: 'date' });
      if (!db.objectStoreNames.contains('blobs')) db.createObjectStore('blobs');
    };
    r.onsuccess = () => {
      const db = r.result;
      db.onversionchange = () => { db.close(); dbp = null; };
      resolve(db);
    };
    r.onerror = () => reject(r.error);
  });
  return dbp;
}

function req(r) {
  return new Promise((resolve, reject) => { r.onsuccess = () => resolve(r.result); r.onerror = () => reject(r.error); });
}
async function tx(stores, mode, fn) {
  const db = await open();
  return new Promise((resolve, reject) => {
    const t = db.transaction(stores, mode);
    let out;
    t.oncomplete = () => resolve(out);
    t.onerror = () => reject(t.error);
    t.onabort = () => reject(t.error || new Error('aborted'));
    Promise.resolve(fn(t)).then(v => { out = v; }, e => { try { t.abort(); } catch {} reject(e); });
  });
}

export async function allDays() {
  return tx(['days'], 'readonly', t => req(t.objectStore('days').getAll()));
}
export async function getDay(date) {
  return tx(['days'], 'readonly', t => req(t.objectStore('days').get(date)));
}
export async function putDay(day) {
  return tx(['days'], 'readwrite', t => req(t.objectStore('days').put(day)));
}
// Atomic read-modify-write of one day. fn receives the day (or undefined) and returns the new day (or null to delete).
export async function updateDay(date, fn) {
  return tx(['days'], 'readwrite', async t => {
    const s = t.objectStore('days');
    const cur = await req(s.get(date));
    const next = fn(cur);
    if (next === null) await req(s.delete(date));
    else if (next) await req(s.put(next));
    return next;
  });
}
export async function deleteDay(date) {
  return tx(['days'], 'readwrite', t => req(t.objectStore('days').delete(date)));
}
export async function putBlob(id, blob) {
  return tx(['blobs'], 'readwrite', t => req(t.objectStore('blobs').put(blob, id)));
}
export async function getBlob(id) {
  if (!id) return null;
  return tx(['blobs'], 'readonly', t => req(t.objectStore('blobs').get(id)));
}
export async function deleteBlobs(ids) {
  const list = ids.filter(Boolean);
  if (!list.length) return;
  return tx(['blobs'], 'readwrite', t => Promise.all(list.map(id => req(t.objectStore('blobs').delete(id)))));
}
export async function wipe() {
  return tx(['days', 'blobs'], 'readwrite', t => Promise.all([req(t.objectStore('days').clear()), req(t.objectStore('blobs').clear())]));
}
