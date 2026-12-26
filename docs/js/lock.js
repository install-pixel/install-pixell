// App lock: 4-digit PIN (stored only as a salted PBKDF2 hash) + optional fingerprint / phone unlock
// through the system's platform authenticator (WebAuthn, user verification required).
// It guards the app UI on this phone; it does not encrypt the photos (see the README/settings hint).
import { t } from './i18n.js';
import { h, icon, confirmDialog, toast } from './ui.js';
import * as store from './store.js';

const KEY = 'kadr.lock.v1';
const LEN = 4;
const RELOCK_MS = 60_000;

function cfg() { try { return JSON.parse(localStorage.getItem(KEY)) || null; } catch { return null; } }
function saveCfg(c) { if (c) localStorage.setItem(KEY, JSON.stringify(c)); else localStorage.removeItem(KEY); }
export function lockEnabled() { const c = cfg(); return !!(c && c.hash); }
export function bioEnabled() { const c = cfg(); return !!(c && c.bio); }

const b64 = buf => btoa(String.fromCharCode(...new Uint8Array(buf)));
const unb64 = s => Uint8Array.from(atob(s), c => c.charCodeAt(0));
async function hashPin(pin, salt, iter = 150000) {
  const key = await crypto.subtle.importKey('raw', new TextEncoder().encode(pin), 'PBKDF2', false, ['deriveBits']);
  const bits = await crypto.subtle.deriveBits({ name: 'PBKDF2', hash: 'SHA-256', salt, iterations: iter }, key, 256);
  return b64(bits);
}
export async function setPin(pin) {
  const salt = crypto.getRandomValues(new Uint8Array(16));
  const c = cfg() || {};
  saveCfg({ ...c, salt: b64(salt), iter: 150000, hash: await hashPin(pin, salt), fails: 0, until: 0 });
}
async function checkPin(pin) {
  const c = cfg();
  if (!c) return true;
  const ok = (await hashPin(pin, unb64(c.salt), c.iter)) === c.hash;
  if (ok) { c.fails = 0; c.until = 0; }
  else { c.fails = (c.fails || 0) + 1; if (c.fails >= 5) c.until = Date.now() + 30_000 * Math.min(8, c.fails - 4); }
  saveCfg(c);
  return ok;
}
export function disableLock() { saveCfg(null); }

// ---------- biometrics / phone screen lock ----------
export async function bioAvailable() {
  try { return !!(window.PublicKeyCredential && await PublicKeyCredential.isUserVerifyingPlatformAuthenticatorAvailable()); }
  catch { return false; }
}
export async function enableBio() {
  const cred = await navigator.credentials.create({ publicKey: {
    challenge: crypto.getRandomValues(new Uint8Array(32)),
    rp: { name: 'Kadr' },
    user: { id: crypto.getRandomValues(new Uint8Array(16)), name: 'Kadr', displayName: 'Kadr' },
    pubKeyCredParams: [{ type: 'public-key', alg: -7 }, { type: 'public-key', alg: -257 }],
    authenticatorSelection: { authenticatorAttachment: 'platform', userVerification: 'required', residentKey: 'discouraged' },
    timeout: 60000,
  } });
  const c = cfg() || {};
  c.bio = b64(cred.rawId);
  saveCfg(c);
}
export function disableBio() { const c = cfg(); if (c) { delete c.bio; saveCfg(c); } }
async function bioUnlock() {
  const c = cfg();
  if (!c || !c.bio) return false;
  try {
    const a = await navigator.credentials.get({ publicKey: {
      challenge: crypto.getRandomValues(new Uint8Array(32)),
      allowCredentials: [{ type: 'public-key', id: unb64(c.bio) }],
      userVerification: 'required', timeout: 60000,
    } });
    const flags = new Uint8Array(a.response.authenticatorData)[32];
    return !!(flags & 0x04); // UV: the user was verified by fingerprint / face / screen lock
  } catch { return false; }
}

// ---------- PIN pad overlay ----------
// mode: 'unlock' | 'set' | 'verify'. Resolves true (done) / false (cancelled).
export function pinPad(mode) {
  return new Promise(resolve => {
    let entry = '', first = null, busy = false;
    const titleEl = h('h2', {});
    const msg = h('p', { class: 'lock-msg' });
    const dots = h('div', { class: 'pin-dots' });
    const pad = h('div', { class: 'pin-pad' });
    const el = h('div', { class: 'lock', role: 'dialog', 'aria-modal': 'true', 'aria-label': 'PIN' },
      h('div', { class: 'logo' }, icon('lock', 30)), titleEl, dots, msg, pad);
    const setTitle = () => { titleEl.textContent = mode === 'set' ? (first ? t('pinRepeat') : t('pinNew')) : t('pinEnter'); };
    const renderDots = () => { dots.replaceChildren(...Array.from({ length: LEN }, (_, i) => h('i', { class: i < entry.length ? 'on' : '' }))); };
    const fail = text => { msg.textContent = text; dots.classList.remove('shake'); void dots.offsetWidth; dots.classList.add('shake'); navigator.vibrate && navigator.vibrate([30, 40, 30]); entry = ''; renderDots(); };
    const done = v => { el.classList.add('out'); setTimeout(() => el.remove(), 260); resolve(v); };
    const key = (label, fn, cls = '') => h('button', { class: 'pin-key ' + cls, onclick: fn, 'aria-label': typeof label === 'string' ? label : '' }, label);
    async function submit() {
      if (mode === 'set') {
        if (!first) { first = entry; entry = ''; msg.textContent = ''; setTitle(); renderDots(); return; }
        if (entry !== first) { first = null; setTitle(); fail(t('pinMismatch')); return; }
        await setPin(entry); done(true); return;
      }
      const c = cfg();
      if (c && c.until > Date.now()) { fail(t('pinWait', { s: Math.ceil((c.until - Date.now()) / 1000) })); return; }
      busy = true;
      const ok = await checkPin(entry);
      busy = false;
      if (ok) done(true);
      else { const c2 = cfg(); fail(c2 && c2.until > Date.now() ? t('pinWait', { s: Math.ceil((c2.until - Date.now()) / 1000) }) : t('pinWrong')); }
    }
    const press = d => { if (busy || entry.length >= LEN) return; entry += d; msg.textContent = ''; renderDots(); if (entry.length === LEN) setTimeout(submit, 120); };
    const keys = ['1', '2', '3', '4', '5', '6', '7', '8', '9'].map(d => key(d, () => press(d)));
    const left = mode === 'unlock' && bioEnabled()
      ? key(icon('finger', 26), async () => { if (await bioUnlock()) done(true); }, 'fn')
      : mode !== 'unlock' ? key(t('cancel'), () => done(false), 'fn txt') : h('span');
    keys.push(left, key('0', () => press('0')), key(icon('backspace', 24), () => { entry = entry.slice(0, -1); renderDots(); }, 'fn'));
    pad.append(...keys);
    if (mode === 'unlock') {
      el.append(h('button', { class: 'lock-forgot', onclick: async () => {
        if (bioEnabled() && await bioUnlock()) { done(true); return; }
        if (await confirmDialog(t('pinForgotQ'), t('wipe'), t('cancel'), true)) {
          await store.wipeAll(); disableLock(); toast(t('done')); done(true);
        }
      } }, t('pinForgot')));
    }
    setTitle(); renderDots();
    document.body.append(el);
    requestAnimationFrame(() => el.classList.add('in'));
    if (mode === 'unlock' && bioEnabled()) setTimeout(async () => { if (el.isConnected && await bioUnlock()) done(true); }, 350);
  });
}

// ---------- wiring: lock on start and after a minute in the background ----------
let locked = false, hiddenAt = 0;
export async function guard() {
  if (!lockEnabled() || locked) return;
  locked = true;
  await pinPad('unlock');
  locked = false;
}
export function initLock() {
  document.addEventListener('visibilitychange', () => {
    if (!lockEnabled()) return;
    if (document.hidden) { hiddenAt = Date.now(); document.body.classList.add('cover'); }
    else {
      document.body.classList.remove('cover');
      if (Date.now() - hiddenAt > RELOCK_MS) guard();
    }
  });
}
