// Backup: one file = 8-byte magic + 12-digit header length + JSON header + all blobs back to back.
// Built from Blob parts, so even a large library never has to fit in memory as one string.
import * as db from './db.js';
import * as store from './store.js';
import { settings, saveSettings } from './store.js';

const MAGIC = 'KADRBK01';

export async function exportBackup() {
  const days = await db.allDays();
  const parts = [];
  const blobs = [];
  for (const d of days) for (const k in d.photos || {}) {
    for (const id of store.photoBlobIds(d.photos[k])) {
      if (!id) continue;
      const b = await db.getBlob(id);
      if (!b) continue;
      blobs.push({ id, type: b.type, size: b.size });
      parts.push(b);
    }
  }
  const header = JSON.stringify({ app: 'kadr', v: 1, created: new Date().toISOString(), settings: { metrics: settings.metrics, mode: settings.mode }, days, blobs });
  const hb = new TextEncoder().encode(header);
  const lenStr = String(hb.length).padStart(12, '0');
  const file = new Blob([MAGIC, lenStr, hb, ...parts], { type: 'application/octet-stream' });
  return file;
}

export async function importBackup(file) {
  const head = await file.slice(0, 20).text();
  if (!head.startsWith(MAGIC)) throw new Error('bad');
  const len = parseInt(head.slice(8, 20), 10);
  if (!isFinite(len) || len <= 0) throw new Error('bad');
  const header = JSON.parse(new TextDecoder().decode(await file.slice(20, 20 + len).arrayBuffer()));
  if (header.app !== 'kadr') throw new Error('bad');
  let off = 20 + len;
  for (const b of header.blobs) {
    const part = file.slice(off, off + b.size, b.type);
    // copy into memory-backed blob so it survives after the picked file handle is gone
    const copy = new Blob([await part.arrayBuffer()], { type: b.type });
    await db.putBlob(b.id, copy);
    off += b.size;
  }
  for (const d of header.days) await db.putDay(d);
  // merge custom metric definitions
  if (header.settings && Array.isArray(header.settings.metrics)) {
    for (const m of header.settings.metrics) {
      if (!settings.metrics.find(x => x.id === m.id)) settings.metrics.push({ ...m, enabled: false });
    }
    saveSettings();
  }
  await store.loadDays();
  return header.days.length;
}

// Export and hand the file to the browser's downloads; remembers when the last copy was made.
export async function downloadBackup() {
  const blob = await exportBackup();
  const a = document.createElement('a');
  a.href = URL.createObjectURL(blob);
  a.download = `kadr-backup-${store.todayKey()}.kadr`;
  document.body.append(a); a.click(); a.remove();
  setTimeout(() => URL.revokeObjectURL(a.href), 60000);
  settings.lastBackup = Date.now(); saveSettings();
}
