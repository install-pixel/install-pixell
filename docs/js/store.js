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
  { id: 'stress', type: 'scale', enabled: false },
  { id: 'steps', type: 'number', unit: '', step: 500, min: 0, max: 100000, def: 8000, enabled: false },
  { id: 'workout', type: 'number', unit: 'u_min', step: 5, min: 0, max: 600, def: 30, enabled: false },
  { id: 'kcal', type: 'number', unit: 'u_kcal', step: 50, min: 0, max: 10000, def: 2000, enabled: false },
  { id: 'fat', type: 'number', unit: '%', step: 0.1, min: 2, max: 70, def: 20, enabled: false },
  { id: 'waist', type: 'number', unit: 'u_cm', step: 1, min: 30, max: 250, def: 80, enabled: false },
  { id: 'chest', type: 'number', unit: 'u_cm', step: 1, min: 40, max: 250, def: 95, enabled: false },
  { id: 'hips', type: 'number', unit: 'u_cm', step: 1, min: 40, max: 250, def: 95, enabled: false },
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
  // builtin metrics always take their definition from this version (only on/off and order are user data)
  out.metrics = out.metrics.filter(m => !m.builtin || BUILTIN.some(b => b.id === m.id))
    .map(m => m.builtin ? { ...BUILTIN.find(b => b.id === m.id), builtin: true, enabled: !!m.enabled } : m);
  for (const b of BUILTIN) if (!out.metrics.find(m => m.id === b.id)) out.metrics.push({ ...b, builtin: true, enabled: false });
  normalizeMetrics(out.metrics);
  return out;
}
// Shown metrics come first, in the order they appear on the photo; max MAX_ON_PHOTO stay on.
function normalizeMetrics(list) {
  let n = 0;
  for (const m of list) if (m.enabled) { if (n >= MAX_ON_PHOTO) m.enabled = false; else n++; }
  const on = list.filter(m => m.enabled), off = list.filter(m => !m.enabled);
  list.splice(0, list.length, ...on, ...off);
}
// Turn a metric on (goes to the last slot on the photo) or off. Returns false if all slots are taken.
export function toggleMetric(id) {
  const list = settings.metrics;
  const i = list.findIndex(m => m.id === id);
  if (i < 0) return false;
  const m = list[i];
  if (!m.enabled && list.filter(x => x.enabled).length >= MAX_ON_PHOTO) return false;
  m.enabled = !m.enabled;
  list.splice(i, 1);
  const lastOn = list.reduce((k, x, j) => x.enabled ? j : k, -1);
  list.splice(m.enabled ? lastOn + 1 : list.length, 0, m);
  normalizeMetrics(list);
  saveSettings();
  return true;
}
export function moveMetric(id, dir) {
  const on = settings.metrics.filter(m => m.enabled);
  const i = on.findIndex(m => m.id === id), j = i + dir;
  if (i < 0 || j < 0 || j >= on.length) return;
  [on[i], on[j]] = [on[j], on[i]];
  const off = settings.metrics.filter(m => !m.enabled);
  settings.metrics.splice(0, settings.metrics.length, ...on, ...off);
  saveSettings();
}
export function addCustomMetric(def) {
  const enabled = settings.metrics.filter(m => m.enabled).length < MAX_ON_PHOTO;
  const m = { id: 'c' + Date.now().toString(36), builtin: false, def: 0, ...def, enabled: false };
  settings.metrics.push(m);
  if (enabled) toggleMetric(m.id); else saveSettings();
  return m;
}
export function removeMetric(id) {
  const i = settings.metrics.findIndex(m => m.id === id && !m.builtin);
  if (i >= 0) { settings.metrics.splice(i, 1); saveSettings(); }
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
