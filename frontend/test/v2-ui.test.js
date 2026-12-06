import test from 'node:test';
import assert from 'node:assert/strict';
import { validateFiles, uploadPending } from '../src/uploadQueue.js';
import { resolveTheme } from '../src/theme.js';

test('file selection enforces batch, type and size limits', () => {
  const files = [new File(['ok'], 'valid.jpg', { type: 'image/jpeg' }),
    new File(['bad'], 'bad.txt', { type: 'text/plain' }),
    new File([new Uint8Array(11)], 'large.png', { type: 'image/png' })];
  const result = validateFiles(files, 2, 10);
  assert.deepEqual(result.accepted.map(file => file.name), ['valid.jpg']);
  assert.equal(result.errors.length, 2);
});

test('retry sends only unsuccessful entries and retains independent results', async () => {
  const entries = [{ id:'a',status:'success' },{id:'b',status:'error'}, {id:'c',status:'pending'}];
  const sent=[]; let inFlight=0; let peak=0;
  const result=await uploadPending(entries, async item => {
    sent.push(item.id); inFlight++; peak=Math.max(peak,inFlight);
    await Promise.resolve(); inFlight--;
    if(item.id==='b') throw new Error('offline');
    return {id:17};
  });
  assert.deepEqual(sent,['b','c']); assert.equal(peak,1);
  assert.equal(result[0].status,'success'); assert.equal(result[1].status,'error');
  assert.equal(result[2].status,'success');
});

test('theme respects valid preference and system fallback', () => {
  assert.equal(resolveTheme('dark',false),'dark');
  assert.equal(resolveTheme('light',true),'light');
  assert.equal(resolveTheme('system',true),'dark');
  assert.equal(resolveTheme(null,false),'light');
});
