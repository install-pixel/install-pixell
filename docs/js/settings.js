import { t, setLang, LANGS } from './i18n.js';
import * as store from './store.js';
import { settings, saveSettings, MAX_ON_PHOTO, metricName, metricUnit } from './store.js';
import { h, icon, iconBtn, pushScreen, back, toast, confirmDialog } from './ui.js';
import { exportBackup, importBackup } from './backup.js';
import { APP_VERSION, canInstall, doInstall, isStandalone } from './env.js';
import { analyzeMissing } from './photos.js';

export function openSettings({ onChanged } = {}) {
  const body = h('div', { class: 'set-body' });
  const titleEl = h('div', { class: 'cap-title' }, h('b', {}, t('settings')));
  const top = h('div', { class: 'top' },
    h('div', { class: 'tl' }, iconBtn('back', () => back(), { 'aria-label': t('back') })),
    h('div', { class: 'tc' }, titleEl),
    h('div', { class: 'tr' }));
  const el = h('div', { class: 'screen settings' }, top, body);
  let changed = false;
  const mark = () => { changed = true; saveSettings(); };

  function render() {
    titleEl.replaceChildren(h('b', {}, t('settings')));
    body.innerHTML = '';
    // language
    body.append(section(t('lang'), h('div', { class: 'chips' }, LANGS.map(l => h('button', {
      class: 'chip' + (settings.lang === l.id ? ' on' : ''),
      onclick: () => { settings.lang = l.id; setLang(l.id); mark(); render(); },
    }, l.name)))));
    // mode
    const modes = [['face', 'modeFace'], ['body', 'modeBody'], ['both', 'modeBoth']];
    body.append(section(t('mode'), h('div', { class: 'list' }, modes.map(([id, k]) => h('button', {
      class: 'row radio-row' + (settings.mode === id ? ' on' : ''),
      onclick: () => { settings.mode = id; if (id !== 'both') settings.track = id; mark(); render(); },
    }, h('span', {}, t(k)), h('i', { class: 'radio' }))))));
    // metrics
    const on = settings.metrics.filter(m => m.enabled).length;
    const list = h('div', { class: 'list' });
    settings.metrics.forEach((m, i) => {
      const sw = h('input', { type: 'checkbox', class: 'switch', checked: m.enabled ? true : null });
      sw.checked = !!m.enabled;
      sw.addEventListener('change', () => {
        if (sw.checked && settings.metrics.filter(x => x.enabled).length >= MAX_ON_PHOTO) {
          sw.checked = false; toast(t('maxMetrics', { n: MAX_ON_PHOTO })); return;
        }
        m.enabled = sw.checked; mark(); render();
      });
      const unit = metricUnit(m);
      list.append(h('div', { class: 'row metric-row' },
        h('div', { class: 'mv' },
          iconBtn('up', () => move(i, -1), { class: 'ibtn xs', disabled: i === 0 ? true : null }),
          iconBtn('down', () => move(i, 1), { class: 'ibtn xs', disabled: i === settings.metrics.length - 1 ? true : null })),
        h('span', { class: 'mname' }, metricName(m), unit ? h('small', {}, ' · ' + unit) : ''),
        !m.builtin ? iconBtn('trash', async () => {
          if (!(await confirmDialog(t('delete') + ' «' + metricName(m) + '»?', t('delete'), t('cancel'), true))) return;
          settings.metrics.splice(i, 1); mark(); render();
        }, { class: 'ibtn xs' }) : '',
        sw));
    });
    body.append(section(t('metricsOnPhoto'), h('p', { class: 'hint' }, t('metricsHint', { n: MAX_ON_PHOTO }) + ` (${on}/${MAX_ON_PHOTO})`), list, addMetricForm()));
    // stencil
    const op = h('input', { type: 'range', min: '0.1', max: '0.8', step: '0.01', value: settings.ghostOpacity, class: 'opacity wide' });
    op.addEventListener('input', () => { settings.ghostOpacity = +op.value; });
    op.addEventListener('change', () => saveSettings());
    body.append(section(t('ghostDefault'), op));
    // install
    if (!isStandalone()) {
      body.append(section(t('install'), canInstall()
        ? h('button', { class: 'btn primary wide', onclick: async () => { await doInstall(); render(); } }, icon('download', 18), t('install'))
        : h('p', { class: 'hint' }, t('installHint'))));
    }
    // backup
    const file = h('input', { type: 'file', accept: '.kadr,application/octet-stream,*/*', style: { display: 'none' } });
    file.addEventListener('change', async () => {
      const f = file.files[0]; file.value = '';
      if (!f) return;
      toast(t('importing'), 60000);
      try { const n = await importBackup(f); toast(t('importDone', { n })); changed = true; analyzeMissing(); }
      catch (e) { console.warn(e); toast(t('importBad')); }
      render();
    });
    body.append(section(t('backup'), h('p', { class: 'hint' }, t('backupHint')), h('div', { class: 'row2' },
      h('button', { class: 'btn ghost', onclick: async () => {
        toast(t('exporting'), 60000);
        try {
          const blob = await exportBackup();
          const a = h('a', { href: URL.createObjectURL(blob), download: `kadr-backup-${store.todayKey()}.kadr` });
          document.body.append(a); a.click(); a.remove();
          setTimeout(() => URL.revokeObjectURL(a.href), 60000);
          toast(t('done'));
        } catch (e) { console.error(e); toast('Error: ' + e.message); }
      } }, icon('download', 18), t('export')),
      h('button', { class: 'btn ghost', onclick: () => file.click() }, icon('share', 18), t('import')), file)));
    // storage
    const st = h('p', { class: 'hint' }, '…');
    body.append(section(t('storage'), st));
    storageInfo(st);
    // danger
    body.append(section(t('dangerZone'), h('button', { class: 'btn ghost danger-t wide', onclick: async () => {
      if (!(await confirmDialog(t('wipeQ'), t('delete'), t('cancel'), true))) return;
      await store.wipeAll(); changed = true; toast(t('done')); render();
    } }, icon('trash', 18), t('wipe'))));
    body.append(h('p', { class: 'ver' }, `Kadr · ${t('version')} ${APP_VERSION}`));
  }

  function move(i, d) {
    const j = i + d;
    if (j < 0 || j >= settings.metrics.length) return;
    const a = settings.metrics;
    [a[i], a[j]] = [a[j], a[i]];
    mark(); render();
  }

  function addMetricForm() {
    const name = h('input', { class: 'tin', placeholder: t('metricName'), maxlength: '18' });
    const unit = h('input', { class: 'tin sm', placeholder: t('metricUnit'), maxlength: '6' });
    let type = 'number';
    const tNum = h('button', { class: 'chip sm on', onclick: () => setType('number') }, t('metricTypeNumber'));
    const tSc = h('button', { class: 'chip sm', onclick: () => setType('scale') }, t('metricTypeScale'));
    const setType = v => { type = v; tNum.classList.toggle('on', v === 'number'); tSc.classList.toggle('on', v === 'scale'); unit.style.display = v === 'number' ? '' : 'none'; };
    const add = h('button', { class: 'btn primary', onclick: () => {
      const n = name.value.trim();
      if (!n) { name.focus(); return; }
      const enabled = settings.metrics.filter(m => m.enabled).length < MAX_ON_PHOTO;
      settings.metrics.push({ id: 'c' + Date.now().toString(36), type, name: n, unit: type === 'number' ? unit.value.trim() : '', step: type === 'number' ? 0.1 : undefined, def: 0, enabled, builtin: false });
      mark(); render();
    } }, icon('plus', 18), t('addMetric'));
    return h('div', { class: 'add-metric' }, h('div', { class: 'row2' }, name, unit), h('div', { class: 'row2' }, tNum, tSc), add);
  }

  async function storageInfo(node) {
    try {
      const e = navigator.storage && navigator.storage.estimate ? await navigator.storage.estimate() : null;
      const p = navigator.storage && navigator.storage.persisted ? await navigator.storage.persisted() : false;
      const mb = v => v > 1e9 ? (v / 1e9).toFixed(1) + ' GB' : Math.round(v / 1e6) + ' MB';
      node.textContent = (e ? t('storageUsed', { used: mb(e.usage || 0), quota: mb(e.quota || 0) }) + ' · ' : '') + (p ? t('persistOn') : t('persistOff'));
    } catch { node.textContent = ''; }
  }

  pushScreen({ el, destroy: () => { if (changed) onChanged && onChanged(); } });
  render();
}

function section(title, ...kids) {
  return h('section', { class: 'sec' }, h('h4', {}, title), ...kids);
}
