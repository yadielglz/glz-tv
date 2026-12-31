import { test, afterEach } from 'node:test';
import assert from 'node:assert/strict';
import { workerModule } from './worker-fixture.mjs';

const originalFetch = globalThis.fetch;
afterEach(() => { globalThis.fetch = originalFetch; });

test('a wallpaper is uploaded, played in parts, and removed once no location uses it', async () => {
  const files = new Map();
  const bucket = {
    async put(key, body, meta) { files.set(key, { key, bytes: new Uint8Array(await new Response(body).arrayBuffer()), uploaded: new Date(), ...meta }); },
    async head(key) { const f = files.get(key); return f ? { ...f, size: f.bytes.length, httpEtag: '"e"' } : null; },
    async get(key, options) { const f = files.get(key); const r = options?.range; return f ? { body: r ? f.bytes.slice(r.offset, r.offset + r.length) : f.bytes } : null; },
    async list({ prefix }) { return { objects: [...files.values()].filter((f) => f.key.startsWith(prefix)) }; },
    async delete(keys) { keys.forEach((key) => files.delete(key)); }
  };
  let used = '';
  globalThis.fetch = async (input) => Response.json(String(input).includes('/auth/') ? { id: 'o' } : [{ hero_image_url: used }]);
  const waiting = [];
  const env = { SUPABASE_URL: 'https://db.example', SUPABASE_SECRET_KEY: 's', SUPABASE_PUBLISHABLE_KEY: 'p', EPG_BUCKET: bucket };
  const call = (path, init) => workerModule.default.fetch(new Request(new URL(path, 'https://hub.test'), init), env, { waitUntil: (work) => waiting.push(work) });
  const upload = (type, body, length = body.length) => call('/api/v1/admin/wallpaper', { method: 'POST', headers: { authorization: 'Bearer t', 'content-type': type, 'content-length': String(length) }, body });

  assert.equal((await call('/api/v1/admin/wallpaper', { method: 'POST', headers: { 'content-type': 'video/mp4', 'content-length': '3' }, body: 'abc' })).status, 401);
  assert.equal((await upload('text/html', '<script>')).status, 415);
  assert.equal((await upload('video/mp4', 'x', 200 * 1024 * 1024)).status, 413);
  assert.equal(files.size, 0);

  const first = await upload('video/mp4', '0123456789');
  assert.equal(first.status, 201);
  const { url } = await first.json();
  assert.match(url, /^https:\/\/hub\.test\/media\/wallpapers\/[0-9a-f-]{36}\.mp4$/, 'apps tell a video by its ending');
  const all = await call(url);
  assert.deepEqual([all.status, all.headers.get('content-type'), await all.text()], [200, 'video/mp4', '0123456789']);
  for (const [range, text, says] of [['bytes=0-1', '01', 'bytes 0-1/10'], ['bytes=7-', '789', 'bytes 7-9/10'], ['bytes=-2', '89', 'bytes 8-9/10'], ['bytes=8-99', '89', 'bytes 8-9/10']]) {
    const part = await call(url, { headers: { range } });
    assert.deepEqual([part.status, await part.text(), part.headers.get('content-range')], [206, text, says]);
  }
  assert.equal((await call(url, { headers: { range: 'bytes=10-' } })).status, 416);
  assert.equal((await call('/media/wallpapers/00000000-0000-4000-8000-000000000000.mp4')).status, 404);

  // Two days later: the one in use and someone else's stay.
  const old = [...files.values()][0];
  const age = (f) => { f.uploaded = new Date(Date.now() - 2 * 86_400_000); };
  age(old);
  const spare = { ...old, key: 'wallpapers/spare.mp4' }, foreign = { ...old, key: 'wallpapers/foreign.mp4', customMetadata: { owner: 'x' } };
  files.set(spare.key, spare); files.set(foreign.key, foreign);
  used = url;
  const second = await (await upload('image/jpeg', 'jpg')).json();
  await Promise.all(waiting);
  assert.deepEqual([...files.keys()].sort(), [old.key, foreign.key, second.url.slice(second.url.indexOf('wallpapers/'))].sort());
});
