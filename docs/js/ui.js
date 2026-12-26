// Small DOM helpers, icons, toasts, dialogs and a back-button aware screen stack.
export function h(tag, attrs = {}, ...kids) {
  const el = document.createElement(tag);
  for (const k in attrs) {
    const v = attrs[k];
    if (v == null || v === false) continue;
    if (k === 'class') el.className = v;
    else if (k === 'style' && typeof v === 'object') Object.assign(el.style, v);
    else if (k.startsWith('on')) el.addEventListener(k.slice(2).toLowerCase(), v);
    else if (k === 'html') el.innerHTML = v;
    else el.setAttribute(k, v === true ? '' : v);
  }
  for (const c of kids.flat()) if (c != null && c !== false) el.append(c instanceof Node ? c : document.createTextNode(c));
  return el;
}

const P = {
  plus: '<path d="M12 5v14M5 12h14"/>',
  history: '<path d="M3 12a9 9 0 1 0 3-6.7"/><path d="M3 4v4h4"/><path d="M12 7v5l3 2"/>',
  gear: '<circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z"/>',
  sliders: '<path d="M4 21v-7M4 10V3M12 21v-9M12 8V3M20 21v-5M20 12V3M1 14h6M9 8h6M17 16h6"/>',
  back: '<path d="M15 18l-6-6 6-6"/>',
  close: '<path d="M18 6L6 18M6 6l12 12"/>',
  check: '<path d="M20 6L9 17l-5-5"/>',
  redo: '<path d="M3 12a9 9 0 1 0 2.6-6.4L3 8"/><path d="M3 3v5h5"/>',
  flip: '<path d="M20 7h-3l-2-3H9L7 7H4a1 1 0 0 0-1 1v11a1 1 0 0 0 1 1h16a1 1 0 0 0 1-1V8a1 1 0 0 0-1-1z"/><path d="M9 13a3 3 0 0 1 5.2-2M15 13a3 3 0 0 1-5.2 2"/><path d="M14 9.5V11h-1.5M10 16.5V15h1.5"/>',
  timer: '<circle cx="12" cy="13" r="8"/><path d="M12 9v4l2 2M9 2h6"/>',
  ghost: '<path d="M12 3a7 7 0 0 0-7 7v11l2.5-2 2.5 2 2-2 2 2 2.5-2 2.5 2V10a7 7 0 0 0-7-7z"/><circle cx="9.5" cy="10.5" r="1"/><circle cx="14.5" cy="10.5" r="1"/>',
  image: '<rect x="3" y="3" width="18" height="18" rx="3"/><circle cx="8.5" cy="8.5" r="1.5"/><path d="M21 15l-5-5L5 21"/>',
  play: '<path d="M7 4.5v15l12-7.5z" fill="currentColor"/>',
  pause: '<path d="M7 4h3.5v16H7zM13.5 4H17v16h-3.5z" fill="currentColor"/>',
  video: '<rect x="2" y="6" width="14" height="12" rx="2"/><path d="M22 8l-6 4 6 4z"/>',
  trash: '<path d="M3 6h18M8 6V4h8v2M6 6l1 14h10l1-14"/>',
  up: '<path d="M18 15l-6-6-6 6"/>',
  down: '<path d="M6 9l6 6 6-6"/>',
  share: '<path d="M4 12v7a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-7M16 6l-4-4-4 4M12 2v14"/>',
  download: '<path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4M7 10l5 5 5-5M12 15V3"/>',
  split: '<rect x="3" y="4" width="18" height="16" rx="3"/><path d="M12 2v20"/><path d="M8 10l-2 2 2 2M16 10l2 2-2 2"/>',
  lock: '<rect x="4" y="11" width="16" height="10" rx="3"/><path d="M8 11V7a4 4 0 0 1 8 0v4"/>',
  finger: '<path d="M12 11v3a7 7 0 0 1-1.5 4.3"/><path d="M8.5 7.5A5 5 0 0 1 17 11v2a11 11 0 0 1-1 4.5"/><path d="M5.5 9.5A7.5 7.5 0 0 1 12 3.5a7.5 7.5 0 0 1 7.5 7.5v1"/><path d="M7 11a5 5 0 0 0 0 .5v2a10 10 0 0 1-1.2 4.6"/><path d="M14.5 14.5a13 13 0 0 1-1.4 5"/>',
  backspace: '<path d="M21 5H9l-6 7 6 7h12a1 1 0 0 0 1-1V6a1 1 0 0 0-1-1z"/><path d="M17 9l-5 5M12 9l5 5"/>',
  spark: '<path d="M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8z"/>',
};
export function icon(name, size = 24) {
  const s = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
  s.setAttribute('viewBox', '0 0 24 24'); s.setAttribute('width', size); s.setAttribute('height', size);
  s.setAttribute('fill', 'none'); s.setAttribute('stroke', 'currentColor'); s.setAttribute('stroke-width', '2');
  s.setAttribute('stroke-linecap', 'round'); s.setAttribute('stroke-linejoin', 'round');
  s.innerHTML = P[name] || '';
  s.classList.add('ic');
  return s;
}

// Bottom bar with three fixed slots (left / center / right). Empty slots keep their space.
export function bottomBar(left, center, right) {
  return h('div', { class: 'bottom' }, h('div', { class: 'slot l' }, left || ''), h('div', { class: 'slot c' }, center || ''), h('div', { class: 'slot r' }, right || ''));
}
export function sideBtn(ic, label, onclick, extra = {}) {
  return h('button', { class: 'side', onclick, ...extra }, icon(ic, 22), h('span', {}, label));
}
export function bigBtn(ic, onclick, extra = {}) {
  return h('button', { class: 'big', onclick, ...extra }, icon(ic, 30));
}
export function iconBtn(ic, onclick, extra = {}) {
  return h('button', { class: 'ibtn', onclick, ...extra }, icon(ic, 22));
}

// Shrink a one-line label until the whole word fits — never cut it with "…".
export function fitText(el, min = 8) {
  requestAnimationFrame(() => {
    if (!el.isConnected || !el.clientWidth) return;
    el.style.fontSize = '';
    let size = parseFloat(getComputedStyle(el).fontSize);
    while (el.scrollWidth > el.clientWidth + 0.5 && size > min) { size -= 0.5; el.style.fontSize = size + 'px'; }
  });
}

let toastEl = null, toastTimer = 0;
export function toast(msg, ms = 2200) {
  if (!toastEl) { toastEl = h('div', { class: 'toast' }); document.body.append(toastEl); }
  toastEl.textContent = msg;
  toastEl.classList.add('show');
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => toastEl.classList.remove('show'), ms);
}

export function confirmDialog(text, okLabel, cancelLabel, danger = false) {
  return new Promise(resolve => {
    const close = v => { wrap.classList.remove('show'); setTimeout(() => wrap.remove(), 250); resolve(v); };
    const wrap = h('div', { class: 'dlg-wrap', onclick: e => { if (e.target === wrap) close(false); } },
      h('div', { class: 'dlg' },
        h('p', {}, text),
        h('div', { class: 'dlg-btns' },
          h('button', { class: 'btn ghost', onclick: () => close(false) }, cancelLabel),
          h('button', { class: 'btn ' + (danger ? 'danger' : 'primary'), onclick: () => close(true) }, okLabel))));
    document.body.append(wrap);
    requestAnimationFrame(() => wrap.classList.add('show'));
  });
}

// ---- screen stack with Android back button support ----
const stack = [];
let root = null;
let popping = false;
export function initScreens(el) {
  root = el;
  history.replaceState({ depth: 0 }, '');
  window.addEventListener('popstate', e => {
    const depth = (e.state && e.state.depth) || 0;
    popping = true;
    while (stack.length > depth) closeTop();
    popping = false;
  });
}
// screen: {el, onShow?, onHide?, destroy?, blockBack?}
export function pushScreen(scr) {
  const prev = stack[stack.length - 1];
  stack.push(scr);
  scr.el.classList.add('screen-layer');
  root.append(scr.el);
  requestAnimationFrame(() => requestAnimationFrame(() => scr.el.classList.add('in')));
  history.pushState({ depth: stack.length }, '');
  prev && prev.onHide && prev.onHide();
  scr.onShow && scr.onShow();
}
function closeTop() {
  const scr = stack.pop();
  if (!scr) return;
  scr.destroy && scr.destroy();
  scr.el.classList.remove('in');
  scr.el.classList.add('out');
  setTimeout(() => scr.el.remove(), 300);
  const top = stack[stack.length - 1];
  top ? top.onShow && top.onShow() : baseShow && baseShow();
}
let baseShow = null;
export function onBaseShow(fn) { baseShow = fn; }
export function back() { if (stack.length) history.back(); }
// Replace the whole stack (e.g. close capture flow and return home)
export function backTo(depth) {
  const n = stack.length - depth;
  if (n > 0) history.go(-n);
}
export function depth() { return stack.length; }
