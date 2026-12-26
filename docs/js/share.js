// Result dialog for a generated file (video or image): preview + Share / Download.
import { t } from './i18n.js';
import { h, icon } from './ui.js';

export function shareFileDialog(blob, name, type, title) {
  const url = URL.createObjectURL(blob);
  const file = new File([blob], name, { type });
  const canShare = navigator.canShare && navigator.canShare({ files: [file] });
  const wrap = h('div', { class: 'dlg-wrap' });
  const close = () => { wrap.classList.remove('show'); setTimeout(() => { wrap.remove(); URL.revokeObjectURL(url); }, 260); };
  wrap.addEventListener('click', e => { if (e.target === wrap) close(); });
  const preview = type.startsWith('video')
    ? h('video', { src: url, controls: true, playsinline: true, autoplay: true, muted: true, loop: true })
    : h('img', { src: url, alt: '' });
  wrap.append(h('div', { class: 'dlg video-dlg' },
    h('h3', {}, title),
    preview,
    h('div', { class: 'dlg-btns' },
      h('a', { class: 'btn ghost', href: url, download: name }, icon('download', 18), t('download')),
      canShare ? h('button', { class: 'btn primary', onclick: () => navigator.share({ files: [file] }).catch(() => {}) }, icon('share', 18), t('share')) : '',
      h('button', { class: 'btn ghost', onclick: close }, t('close')))));
  document.body.append(wrap);
  requestAnimationFrame(() => wrap.classList.add('show'));
}
