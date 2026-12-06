const ALLOWED = new Set(['image/jpeg', 'image/png', 'image/webp']);
export function validateFiles(files, available = 20, maxBytes = 10 * 1024 * 1024) {
  const accepted = [], errors = [];
  for (const file of files) {
    if (!ALLOWED.has(file.type)) errors.push(`${file.name}: JPEG, PNG veya WebP seçin.`);
    else if (!file.size || file.size > maxBytes) errors.push(`${file.name}: dosya boyutu 1 bayt–10 MB olmalı.`);
    else if (accepted.length >= available) errors.push(`${file.name}: en fazla 20 dosya seçilebilir.`);
    else accepted.push(file);
  }
  return { accepted, errors };
}

// Sequential requests bound resource use and retain successful entries across retries.
export async function uploadPending(entries, send, onChange = () => {}) {
  const next = entries.map(item => ({...item}));
  for (const item of next) {
    if (item.status === 'success') continue;
    item.status = 'uploading'; item.error = ''; onChange(next.map(value => ({...value})));
    try { item.result = await send(item); item.status = 'success'; }
    catch (error) { item.status = 'error'; item.error = error.message || 'Yükleme başarısız.'; }
    onChange(next.map(value => ({...value})));
  }
  return next;
}
