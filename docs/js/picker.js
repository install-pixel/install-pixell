// Stats picker: live preview of the stats band exactly as it looks on the photo, 4 fixed slots
// (remove / reorder), and every available stat as a card — one tap adds or removes it.
import { t } from './i18n.js';
import * as store from './store.js';
import { settings, MAX_ON_PHOTO, metricName, metricUnit, toggleMetric, moveMetric, addCustomMetric, removeMetric, enabledMetrics } from './store.js';
import { h, icon, pushScreen, back, toast, confirmDialog, fitText } from './ui.js';
import { drawOverlay } from './overlay.js';
import { thumbUrl } from './thumbs.js';

function sampleValues() {
  const days = store.getDays();
  let last = {};
  for (const d of days) if (d.values && Object.keys(d.values).length) last = d.values;
  const v = { ...last };
  for (const m of settings.metrics) if (v[m.id] == null) v[m.id] = m.type === 'mood' ? 4 : m.type === 'scale' ? 3 : m.def;
  return v;
}
function typeText(m) {
  if (m.type === 'mood') return t('typeMood');
  if (m.type === 'scale') return t('typeScale');
  return metricUnit(m) || t('typeNumber');
}

export function metricPickerView({ onChange } = {}) {
  const el = h('div', { class: 'pk' });
  const preview = h('canvas', { class: 'pk-preview' });
  const slots = h('div', { class: 'pk-slots' });
  const count = h('div', { class: 'pk-count' });
  const grid = h('div', { class: 'pk-grid' });
  const form = customForm(() => { changed(); });
  el.append(h('div', { class: 'pk-prev-wrap' }, preview), slots, count, h('h2', { class: 'pk-h' }, t('pickAll')), grid, form.el);
  let bg = null;
  const items = store.getDays().filter(d => d.photos && Object.keys(d.photos).length);
  const lastPhoto = items.length ? Object.values(items[items.length - 1].photos)[0] : null;
  if (lastPhoto) thumbUrl(lastPhoto).then(u => { if (!u) return; const im = new Image(); im.onload = () => { bg = im; drawPreview(); }; im.src = u; });

  function changed() { render(); onChange && onChange(); }

  function drawPreview() {
    const r = preview.getBoundingClientRect();
    const W = Math.round((r.width || 340) * Math.min(2, devicePixelRatio || 1));
    const H = Math.round(W * 112 / 360);
    preview.width = W; preview.height = H;
    const ctx = preview.getContext('2d');
    ctx.fillStyle = '#2a2633'; ctx.fillRect(0, 0, W, H);
    if (bg) { // bottom part of the latest photo, like on the real frame
      const ph = bg.width * H / W;
      ctx.drawImage(bg, 0, bg.height - ph, bg.width, ph, 0, 0, W, H);
    }
    const vals = sampleValues();
    const it = { date: store.todayKey(), values: vals, index: 0 };
    drawOverlay(ctx, W, H, it, it, 0, { top: false });
  }

  function render() {
    const on = enabledMetrics();
    slots.innerHTML = '';
    for (let i = 0; i < MAX_ON_PHOTO; i++) {
      const m = on[i];
      if (!m) { slots.append(h('div', { class: 'pk-slot empty' }, h('span', {}, '+ ' + t('pickEmpty')))); continue; }
      const nm = h('div', { class: 'pk-slot-n' }, metricName(m));
      fitText(nm, 8);
      slots.append(h('div', { class: 'pk-slot' },
        nm,
        h('div', { class: 'pk-slot-b' },
          h('button', { class: 'pk-mini', 'aria-label': '←', disabled: i === 0 ? true : null, onclick: () => { moveMetric(m.id, -1); changed(); } }, icon('back', 14)),
          h('button', { class: 'pk-mini x', 'aria-label': t('delete'), onclick: () => { toggleMetric(m.id); changed(); } }, icon('close', 14)),
          h('button', { class: 'pk-mini', 'aria-label': '→', style: { transform: 'scaleX(-1)' }, disabled: i === on.length - 1 ? true : null, onclick: () => { moveMetric(m.id, 1); changed(); } }, icon('back', 14)))));
    }
    count.textContent = t('pickChosen', { a: on.length, b: MAX_ON_PHOTO });
    grid.innerHTML = '';
    for (const m of settings.metrics) {
      const pos = on.indexOf(m);
      const card = h('button', { class: 'pk-card' + (pos >= 0 ? ' on' : ''), onclick: () => {
        if (!toggleMetric(m.id)) { toast(t('pickFull', { n: MAX_ON_PHOTO })); card.classList.remove('shake'); void card.offsetWidth; card.classList.add('shake'); return; }
        navigator.vibrate && navigator.vibrate(8);
        changed();
      } },
        h('b', {}, metricName(m)), h('span', {}, typeText(m)),
        pos >= 0 ? h('i', { class: 'pk-badge' }, String(pos + 1)) : h('i', { class: 'pk-plus' }, '+'));
      if (!m.builtin) {
        const del = h('span', { class: 'pk-del', role: 'button', 'aria-label': t('delete') }, icon('trash', 14));
        del.addEventListener('click', async e => {
          e.stopPropagation();
          if (!(await confirmDialog(t('delete') + ' «' + metricName(m) + '»?', t('delete'), t('cancel'), true))) return;
          removeMetric(m.id); changed();
        });
        card.append(del);
      }
      grid.append(card);
    }
    requestAnimationFrame(drawPreview);
  }
  render();
  return { el, render };
}

function customForm(onAdd) {
  const name = h('input', { class: 'tin', placeholder: t('metricName'), maxlength: '16' });
  const unit = h('input', { class: 'tin sm', placeholder: t('metricUnit'), maxlength: '6' });
  let type = 'number';
  const tNum = h('button', { class: 'chip sm on', onclick: () => setType('number') }, t('metricTypeNumber'));
  const tSc = h('button', { class: 'chip sm', onclick: () => setType('scale') }, t('metricTypeScale'));
  const setType = v => { type = v; tNum.classList.toggle('on', v === 'number'); tSc.classList.toggle('on', v === 'scale'); unit.style.display = v === 'number' ? '' : 'none'; };
  const add = h('button', { class: 'btn ghost wide', onclick: () => {
    const n = name.value.trim();
    if (!n) { name.focus(); return; }
    addCustomMetric({ type, name: n, unit: type === 'number' ? unit.value.trim() : '', step: type === 'number' ? 0.1 : undefined });
    name.value = ''; unit.value = '';
    onAdd();
  } }, icon('plus', 18), t('addMetric'));
  const el = h('div', { class: 'add-metric' }, h('h2', { class: 'pk-h' }, t('pickCustom')),
    h('div', { class: 'row2' }, name, unit), h('div', { class: 'row2 chips-row' }, tNum, tSc), add);
  return { el };
}

// As its own sheet (from Settings or from the stats sheet)
export function openMetricPicker({ onClose } = {}) {
  const view = metricPickerView();
  const sheet = h('div', { class: 'sheet tall' },
    h('div', { class: 'grab' }),
    h('div', { class: 'sheet-head' }, h('h3', {}, t('pickTitle')), h('p', { class: 'hint' }, t('pickHint', { n: MAX_ON_PHOTO }))),
    view.el,
    h('div', { class: 'sheet-btns one' }, h('button', { class: 'btn primary', onclick: () => back() }, icon('check', 18), t('done'))));
  const el = h('div', { class: 'sheet-layer' }, h('div', { class: 'backdrop', onclick: () => back() }), sheet);
  pushScreen({ el, destroy: () => onClose && onClose() });
  requestAnimationFrame(() => view.render());
}
