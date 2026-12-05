/** Same-origin session requests: fetch a fresh CSRF token before each mutation. */
export async function request(path, { method = 'GET', body, fetcher = fetch } = {}) {
  const headers = {};
  if (!['GET', 'HEAD', 'OPTIONS'].includes(method.toUpperCase())) {
    const csrfResponse = await fetcher('/api/csrf', { credentials: 'same-origin' });
    if (!csrfResponse.ok) throw new Error('Güvenlik anahtarı alınamadı.');
    const csrf = await csrfResponse.json();
    headers[csrf.headerName] = csrf.token;
  }
  if (body !== undefined && !(body instanceof FormData)) {
    headers['Content-Type'] = 'application/json';
    body = JSON.stringify(body);
  }
  const response = await fetcher(path, { method, headers, body, credentials: 'same-origin' });
  if (!response.ok) {
    let error;
    try { error = await response.json(); } catch { /* Server may return an empty error. */ }
    throw new Error(error?.message || error?.error || `İstek başarısız (${response.status}).`);
  }
  if (response.status === 204) return null;
  const type = response.headers.get('content-type') || '';
  return type.includes('json') ? response.json() : null;
}
