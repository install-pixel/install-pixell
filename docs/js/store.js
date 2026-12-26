// App state: settings (localStorage) + in-memory cache of days (IndexedDB).
import * as db from './db.js';
import { t } from './i18n.js';

export const MAX_ON_PHOTO = 4;
export const PHOTO_W = 1080, PHOTO_H = 1440; // 3:4 portrait, every photo is stored at this size

const BUILTIN = [
  { id: 'weight', type: 'number', unit: 'u_kg', step: 0.1, min: 20, max: 300, def: 70, enabled: true },
  { id: 'mood', type: 'mood', enabled: true },
  { id: 'sleep', type: 'number', unit: 'u_h', step: 0.5, min: 0, max: 24, def: 8, enabled: true },
  { id: 'water', type: 'number', unit: 'u_l', step: 0.25, min: 0, max: 10, def: 2, enabled: true },
  { id: 'energy', type: 'scale', enabled: false },
  { id: 'waist', type: 'number', unit: 'u_cm', step: 1, min: 30, max: 250, def: 80, enabled: false },
];

const DEFAULTS = {
  lang: 'uk',
  onboarded: false,
  mode: 'face', // face | body | both
  metrics: BUILTIN.map(m => ({ ...m, builtin: true })),
  ghostOpacity: 0.35,
  ghostMode: 'both', // both | photo | outline | off
  cams: { face: 'user', body: 'user' },
  timer: { face: 0, body: 0 },
  speed: 1,
  track: 'face',
};

const KEY = 'kadr.settings.v1';
export const settings = load();

function load() {
  let s = {};
  try { s = JSON.parse(localStorage.getItem(KEY)) || {}; } catch {}
  const out = { ...structuredClone(DEFAULTS), ...s };
  // merge in builtin metrics that might be new in this version
  for (const b of BUILTIN) if (!out.metrics.find(m => m.id === b.id)) out.metrics.push({ ...b, builtin: true, enabled: false });
  return out;
}
export function saveSettings() { localStorage.setItem(KEY, JSON.stringify(settings)); }

export function tracks() { return settings.mode === 'both' ? ['face', 'body'] : [settings.mode]; }
export function enabledMetrics() { return settings.metrics.filter(m => m.enabled).slice(0, MAX_ON_PHOTO); }
export function metricName(m) { return m.builtin ? t('m_' + m.id) : m.name; }
export function metricUnit(m) { return m.builtin ? (m.unit ? t(m.unit) : '') : (m.unit || ''); }
export function metricDec(m) {
  if (m.type !== 'number') return 0;
  const s = String(m.step ?? 1);
  return s.includes('.') ? s.split('.')[1].length : 0;
}

export function todayKey(d = new Date()) {
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

// ---- days cache ----
let days = []; // sorted by date asc
const listeners = new Set();
export function onChange(fn) { listeners.add(fn); return () => listeners.delete(fn); }
function emit() { for (const fn of listeners) fn(); }

export async function loadDays() {
  days = (await db.allDays()).sort((a, b) => a.date.localeCompare(b.date));
  emit();
}
export function getDays() { return days; }
export function dayOf(date) { return days.find(d => d.date === date); }

// Photos of a track, in date order: [{date, photo, values}]
export function trackItems(track) {
  return days.filter(d => d.photos && d.photos[track]).map(d => ({ date: d.date, photo: d.photos[track], values: d.values || {} }));
}

// Values to prefill for a date: the day's own values, or the closest earlier day's values.
export function prefillValues(date) {
  const own = dayOf(date);
  if (own && own.values && Object.keys(own.values).length) return { ...own.values };
  let prev = null;
  for (const d of days) if (d.date < date && d.values && Object.keys(d.values).length) prev = d;
  return prev ? { ...prev.values } : {};
}

export async function updateDay(date, fn) {
  const res = await db.updateDay(date, fn);
  await loadDays();
  return res;
}
export async function refreshDay(date) {
  const d = await db.getDay(date);
  const i = days.findIndex(x => x.date === date);
  if (d) { if (i >= 0) days[i] = d; else { days.push(d); days.sort((a, b) => a.date.localeCompare(b.date)); } }
  else if (i >= 0) days.splice(i, 1);
  emit();
}

export async function deleteDay(date) {
  const d = dayOf(date);
  if (!d) return;
  const ids = [];
  for (const k in (d.photos || {})) ids.push(...photoBlobIds(d.photos[k]));
  await db.deleteDay(date);
  await db.deleteBlobs(ids);
  await loadDays();
}
export function photoBlobIds(p) { return p ? [p.id, p.thumb, p.outline] : []; }

export async function wipeAll() {
  await db.wipe();
  await loadDays();
}
