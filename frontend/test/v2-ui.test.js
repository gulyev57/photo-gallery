import test from 'node:test';
import assert from 'node:assert/strict';
import { validateFiles, uploadPending } from '../src/uploadQueue.js';
import { resolveTheme } from '../src/theme.js';
import { exifSummaryItems, notificationText, spreadOverlappingMarkers, validateCoords } from '../src/v2Helpers.js';

test('file selection enforces batch, type and size limits', () => {
  const files = [new File(['ok'], 'valid.jpg', { type: 'image/jpeg' }),
    new File(['bad'], 'bad.txt', { type: 'text/plain' }),
    new File([new Uint8Array(11)], 'large.png', { type: 'image/png' })];
  const result = validateFiles(files, 2, 10);
  assert.deepEqual(result.accepted.map(file => file.name), ['valid.jpg']);
  assert.equal(result.errors.length, 2);
});

test('retry sends only unsuccessful entries and retains independent results', async () => {
  const entries = [{ id: 'a', status: 'success' }, { id: 'b', status: 'error' }, { id: 'c', status: 'pending' }];
  const sent = []; let inFlight = 0; let peak = 0;
  const result = await uploadPending(entries, async item => {
    sent.push(item.id); inFlight++; peak = Math.max(peak, inFlight);
    await Promise.resolve(); inFlight--;
    if (item.id === 'b') throw new Error('offline');
    return { id: 17 };
  });
  assert.deepEqual(sent, ['b', 'c']); assert.equal(peak, 1);
  assert.equal(result[0].status, 'success'); assert.equal(result[1].status, 'error');
  assert.equal(result[2].status, 'success');
});

test('theme respects valid preference and system fallback', () => {
  assert.equal(resolveTheme('dark', false), 'dark');
  assert.equal(resolveTheme('light', true), 'light');
  assert.equal(resolveTheme('system', true), 'dark');
  assert.equal(resolveTheme(null, false), 'light');
});

test('coordinate validation enforces bounds and explicit consent', () => {
  assert.equal(validateCoords('', '', false).ok, true);
  assert.equal(validateCoords('', '', true).ok, false);
  assert.equal(validateCoords('95', '28', true).ok, false);
  assert.equal(validateCoords('41.0082', '28.9784', true).ok, true);
  assert.equal(validateCoords('41.0082', '', false).ok, false);
});

test('overlapping map markers are deterministically spread apart', () => {
  const spread = spreadOverlappingMarkers([
    { id: 1, latitude: 41.0082, longitude: 28.9784 },
    { id: 2, latitude: 41.0082, longitude: 28.9784 }
  ]);
  assert.equal(spread.length, 2);
  assert.notEqual(`${spread[0].displayLat},${spread[0].displayLng}`, `${spread[1].displayLat},${spread[1].displayLng}`);
});

test('notification text and EXIF summary format real data safely', () => {
  assert.match(notificationText({ actor: 'alice', eventType: 'FOLLOW' }), /@alice/);
  const rows = exifSummaryItems({ cameraMake: 'Canon', cameraModel: 'R6', iso: 400, imageWidth: 1600, imageHeight: 1200 });
  assert.deepEqual(rows[0], ['Kamera', 'Canon R6']);
  assert.deepEqual(rows[1], ['ISO', '400']);
  assert.deepEqual(rows[2], ['Çözünürlük', '1600 × 1200 px']);
});
