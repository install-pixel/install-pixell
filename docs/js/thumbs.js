import { getBlob } from './db.js';
const urls = new Map();
export async function thumbUrl(photo) {
  if (!photo) return '';
  const id = photo.thumb || photo.id;
  if (urls.has(id)) return urls.get(id);
  const b = await getBlob(id);
  if (!b) return '';
  const u = URL.createObjectURL(b);
  urls.set(id, u);
  return u;
}
export async function blobUrl(id) {
  if (!id) return '';
  if (urls.has(id)) return urls.get(id);
  const b = await getBlob(id);
  if (!b) return '';
  const u = URL.createObjectURL(b);
  urls.set(id, u);
  return u;
}
export function forget(ids) {
  for (const id of ids) if (id && urls.has(id)) { URL.revokeObjectURL(urls.get(id)); urls.delete(id); }
}
