// Stats sheet: prefilled from the previous day, quick steppers, mood faces, 1–5 scales.
import { t, fmtDate, fmtNum } from './i18n.js';
import * as store from './store.js';
import { settings, enabledMetrics, metricName, metricUnit, metricDec } from './store.js';
import { h, icon, pushScreen, back, backTo, confirmDialog, toast } from './ui.js';
import { drawMood } from './overlay.js';
import { forget } from './thumbs.js';
import { openMetricPicker } from './picker.js';

export function openMetrics(date, { closeDepth = null, isNew = false, onSaved } = {}) {
  const day = store.dayOf(date);
  const own = day && day.values && Object.keys(day.values).length;
  const vals = store.prefillValues(date);
  let dirty = false;

  const close = () => { if (closeDepth != null) backTo(closeDepth); else back(); };
  const save = async () => {
    await store.updateDay(date, d => {
      if (!d) return undefined;
      d.values = { ...vals };
      d.updated = Date.now();
      return d;
    });
    toast(t('saved'), 1200);
    close();
    onSaved && onSaved();
  };

  const fieldsEl = h('div', { class: 'fields' });
  const renderFields = () => fieldsEl.replaceChildren(...enabledMetrics().map(m => field(m, vals, () => { dirty = true; })));
  renderFields();
  const changeBtn = h('button', { class: 'chip sm change-m', onclick: () => openMetricPicker({ onClose: () => renderFields() }) }, icon('sliders', 15), t('changeMetrics'));
  const head = h('div', { class: 'sheet-head' },
    h('div', { class: 'sheet-title' }, h('h3', {}, isNew ? t('metricsTitle') : t('metricsEditTitle', { date: fmtDate(date) })), changeBtn),
    (isNew || !own) && Object.keys(vals).length ? h('p', { class: 'hint' }, t('sameAsBefore')) : '');
  const del = !isNew ? h('button', { class: 'btn ghost danger-t wide', onclick: async () => {
    if (!(await confirmDialog(t('deleteDayQ', { date: fmtDate(date) }), t('delete'), t('cancel'), true))) return;
    const d = store.dayOf(date);
    if (d) for (const k in d.photos || {}) forget(store.photoBlobIds(d.photos[k]));
    await store.deleteDay(date);
    close(); onSaved && onSaved();
  } }, icon('trash', 18), t('deleteDay')) : '';
  const sheet = h('div', { class: 'sheet' },
    h('div', { class: 'grab' }),
    head,
    fieldsEl,
    h('div', { class: 'sheet-btns' },
      h('button', { class: 'btn ghost', onclick: () => close() }, isNew ? t('skip') : t('cancel')),
      h('button', { class: 'btn primary', onclick: save }, icon('check', 18), t('save'))),
    del);
  const el = h('div', { class: 'sheet-layer' }, h('div', { class: 'backdrop', onclick: () => close() }), sheet);
  pushScreen({ el });
}

function field(m, vals, onChange) {
  const label = h('div', { class: 'f-label' }, metricName(m));
  if (m.type === 'mood' || m.type === 'scale') {
    const row = h('div', { class: 'f-choices ' + m.type });
    const render = () => {
      row.innerHTML = '';
      for (let v = 1; v <= 5; v++) {
        const on = vals[m.id] === v;
        let face;
        if (m.type === 'mood') {
          face = h('canvas', { width: 88, height: 88 });
          drawMood(face.getContext('2d'), 44, 44, 36, v);
        } else face = h('span', { class: 'num' }, String(v));
        row.append(h('button', { class: 'choice' + (on ? ' on' : ''), onclick: () => { vals[m.id] = v; onChange(); render(); } }, face));
      }
    };
    render();
    return h('div', { class: 'field' }, label, row);
  }
  // number with stepper
  const dec = metricDec(m);
  const step = m.step || 1;
  const input = h('input', { class: 'f-input', type: 'text', inputmode: 'decimal', autocomplete: 'off', placeholder: '—' });
  const fit = () => { input.size = Math.max(2, input.value.length + 1); };
  const show = () => { input.value = typeof vals[m.id] === 'number' ? fmtNum(vals[m.id], dec).replace(/\s/g, '') : ''; fit(); };
  const parse = () => {
    const s = input.value.replace(/\s/g, '').replace(',', '.');
    if (s === '') { delete vals[m.id]; onChange(); return; }
    const v = parseFloat(s);
    if (isFinite(v)) { vals[m.id] = round(v, dec); onChange(); }
  };
  input.addEventListener('input', () => { parse(); fit(); });
  input.addEventListener('blur', () => { parse(); show(); });
  input.addEventListener('focus', () => setTimeout(() => input.select(), 0));
  const bump = dir => {
    const base = typeof vals[m.id] === 'number' ? vals[m.id] : (m.def ?? 0);
    let v = round(base + dir * step, dec);
    if (m.min != null) v = Math.max(m.min, v);
    if (m.max != null) v = Math.min(m.max, v);
    vals[m.id] = v; onChange(); show();
  };
  const hold = (dir) => {
    let tmr = 0, rep = 0;
    const start = e => { e.preventDefault(); bump(dir); tmr = setTimeout(() => { rep = setInterval(() => bump(dir), 70); }, 380); };
    const stop = () => { clearTimeout(tmr); clearInterval(rep); };
    const b = h('button', { class: 'step', 'aria-label': dir > 0 ? '+' : '−' }, dir > 0 ? '+' : '−');
    b.addEventListener('pointerdown', start);
    for (const ev of ['pointerup', 'pointerleave', 'pointercancel']) b.addEventListener(ev, stop);
    return b;
  };
  show();
  const unit = metricUnit(m);
  return h('div', { class: 'field' }, label,
    h('div', { class: 'f-num' }, hold(-1), h('div', { class: 'f-val' }, input, unit ? h('span', { class: 'unit' }, unit) : ''), hold(1)));
}
const round = (v, d) => Math.round(v * 10 ** d) / 10 ** d;
