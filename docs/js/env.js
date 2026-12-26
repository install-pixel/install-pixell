export const APP_VERSION = '1.0.0';
let installEvt = null;
window.addEventListener('beforeinstallprompt', e => { e.preventDefault(); installEvt = e; });
export function canInstall() { return !!installEvt; }
export function isStandalone() { return matchMedia('(display-mode: standalone)').matches || navigator.standalone === true; }
export async function doInstall() {
  if (!installEvt) return false;
  installEvt.prompt();
  const r = await installEvt.userChoice;
  installEvt = null;
  return r.outcome === 'accepted';
}
