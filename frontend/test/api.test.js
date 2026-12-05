import test from 'node:test';
import assert from 'node:assert/strict';
import { request } from '../src/api.js';

test('requests send the CSRF token with JSON mutations and surface server errors', async () => {
  const calls = [];
  const fetcher = async (url, options) => {
    calls.push({ url, options });
    if (url === '/api/csrf') return new Response(JSON.stringify({ token: 'token', headerName: 'X-CSRF-TOKEN' }), { status: 200 });
    return new Response(JSON.stringify({ message: 'Already exists' }), { status: 409 });
  };
  await assert.rejects(request('/api/albums', { method: 'POST', body: { name: 'Travel' }, fetcher }), /Already exists/);
  assert.equal(calls[1].options.headers['X-CSRF-TOKEN'], 'token');
  assert.equal(calls[1].options.body, JSON.stringify({ name: 'Travel' }));
});
