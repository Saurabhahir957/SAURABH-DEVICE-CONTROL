import test from 'node:test'; import assert from 'node:assert/strict';
// Load the whole API with placeholder settings to check every route module wires up.
process.env.SUPABASE_URL ||= 'https://example.supabase.co';
process.env.SUPABASE_ANON_KEY ||= 'test-anon'; process.env.SUPABASE_SERVICE_ROLE_KEY ||= 'test-service';
// supabase-js needs a global WebSocket (Node 22+). Skip on older runtimes.
const skip = typeof globalThis.WebSocket === 'undefined' ? 'Node 22+ required for supabase-js' : false;
const { app } = skip ? { app: null } : await import('../src/app.js');
const server = app?.listen(0); const base = server ? `http://127.0.0.1:${server.address().port}` : '';
test.after(() => server?.close());
test('health check responds', { skip }, async () => { const r = await fetch(base + '/health'); assert.equal(r.status, 200); assert.equal((await r.json()).ok, true); });
test('guardian, family and admin routes require sign-in', { skip }, async () => {
  for (const path of ['/guardian/my-policy?device_id=00000000-0000-0000-0000-000000000000', '/family/links', '/admin/stats', '/media', '/sessions', '/sessions/00000000-0000-0000-0000-000000000000/signals']) {
    const r = await fetch(base + path); assert.equal(r.status, 401, path);
  }
});
test('unknown routes return 404', { skip }, async () => { const r = await fetch(base + '/nope'); assert.equal(r.status, 404); });
