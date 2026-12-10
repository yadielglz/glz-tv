import { test, afterEach } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import ts from 'typescript';

const transpile = (s) => ts.transpileModule(s, {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.ESNext }
}).outputText;
const uri = (s) => 'data:text/javascript;base64,' + Buffer.from(s).toString('base64');
const syncUri = uri(transpile(readFileSync(new URL('../src/subscriber-sync.ts', import.meta.url), 'utf8')));
const guideUri = uri(transpile(readFileSync(new URL('../src/roku-guide.ts', import.meta.url), 'utf8')));
const webTvUri = uri(transpile(readFileSync(new URL('../src/web-tv.ts', import.meta.url), 'utf8')).replace('"./subscriber-sync"', JSON.stringify(syncUri)));
const workerSource = transpile(readFileSync(new URL('../src/index.ts', import.meta.url), 'utf8'))
  .replace('"./roku-guide"', JSON.stringify(guideUri))
  .replace('"./subscriber-sync"', JSON.stringify(syncUri))
  .replace('"./web-tv"', JSON.stringify(webTvUri));
const mod = await import(uri(workerSource));
const worker = mod.default;

const originalFetch = globalThis.fetch;
const env = {
  SUPABASE_URL: 'https://db.example',
  SUPABASE_SECRET_KEY: 'backend-secret',
  SUPABASE_PUBLISHABLE_KEY: 'pub-key'
};

const SOURCE_ID = '11111111-1111-4111-8111-111111111111';
const COPIED_ID = '22222222-2222-4222-8222-222222222222';
const OWNER_ID = 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa';

afterEach(() => {
  globalThis.fetch = originalFetch;
});

function jsonResp(payload, status = 200) {
  return new Response(JSON.stringify(payload), {
    status,
    headers: { 'content-type': 'application/json' }
  });
}

test('POST /api/v1/admin/playlists/:id/duplicate clones playlist metadata and ordered items as assigned-only by default', async () => {
  let createdPlaylistPayload = null;
  let createdItemsPayload = null;

  globalThis.fetch = async (url, init = {}) => {
    const u = String(url);
    const method = (init.method || 'GET').toUpperCase();

    if (u.includes('/auth/v1/user')) {
      return jsonResp({ id: OWNER_ID, email: 'admin@glztech.com' });
    }
    if (u.includes('/rest/v1/playlists') && method === 'GET' && u.includes(SOURCE_ID)) {
      return jsonResp([{
        id: SOURCE_ID,
        owner_id: OWNER_ID,
        title: 'Main Lineup',
        description: 'Primary channels',
        artwork_url: 'https://cdn.example/logo.png',
        epg_url: 'https://play.glztech.com/epg.xml.gz',
        category: 'Live TV',
        target_app: 'tv',
        is_published: true,
        playlist_items: [
          {
            id: 'item-2',
            title: 'ESPN',
            artist: null,
            media_url: 'https://streams.example/espn.m3u8',
            duration_seconds: -1,
            position: 2,
            metadata: { tvg_chno: '206', callsign: 'ESPN', tvg_id: 'espn.us', group: 'Sports' }
          },
          {
            id: 'item-1',
            title: 'CBS 4',
            artist: null,
            media_url: 'https://streams.example/cbs.m3u8',
            duration_seconds: -1,
            position: 1,
            metadata: { tvg_chno: '4', callsign: 'WFOR', tvg_id: 'cbs.us', group: 'Locals' }
          }
        ]
      }]);
    }
    if (u.includes('/rest/v1/playlists') && method === 'POST') {
      createdPlaylistPayload = JSON.parse(init.body);
      return jsonResp([{ id: COPIED_ID, ...createdPlaylistPayload }], 201);
    }
    if (u.includes('/rest/v1/playlist_items') && method === 'POST') {
      createdItemsPayload = JSON.parse(init.body);
      return jsonResp(createdItemsPayload.map((item, i) => ({ id: `copy-item-${i + 1}`, ...item })), 201);
    }
    throw new Error(`Unexpected fetch: ${method} ${u}`);
  };

  const req = new Request(`https://glzhub.glztech.com/api/v1/admin/playlists/${SOURCE_ID}/duplicate`, {
    method: 'POST',
    headers: {
      authorization: 'Bearer admin-jwt',
      'content-type': 'application/json'
    },
    body: JSON.stringify({ title: 'Lobby TVs Lineup' })
  });

  const res = await worker.fetch(req, env, { waitUntil() {} });
  assert.equal(res.status, 201);
  const data = await res.json();

  assert.equal(data.copiedItems, 2);
  assert.equal(data.playlist.id, COPIED_ID);
  assert.equal(createdPlaylistPayload.title, 'Lobby TVs Lineup');
  assert.equal(createdPlaylistPayload.is_published, true);
  assert.equal(createdPlaylistPayload.epg_url, 'https://play.glztech.com/epg.xml.gz');
  assert.equal(createdPlaylistPayload.category, 'Live TV');
  assert.equal(createdItemsPayload.length, 2);
  assert.equal(createdItemsPayload[0].title, 'CBS 4');
  assert.equal(createdItemsPayload[0].position, 1);
  assert.equal(createdItemsPayload[0].playlist_id, COPIED_ID);
  assert.deepEqual(createdItemsPayload[0].metadata, { tvg_chno: '4', callsign: 'WFOR', tvg_id: 'cbs.us', group: 'Locals' });
  assert.equal(createdItemsPayload[1].title, 'ESPN');
  assert.equal(createdItemsPayload[1].position, 2);
});

test('POST /api/v1/admin/playlists/:id/duplicate returns 404 when source playlist is not found', async () => {
  globalThis.fetch = async (url, init = {}) => {
    const u = String(url);
    if (u.includes('/auth/v1/user')) {
      return jsonResp({ id: OWNER_ID, email: 'admin@glztech.com' });
    }
    if (u.includes('/rest/v1/playlists') && (init.method || 'GET').toUpperCase() === 'GET') {
      return jsonResp([]);
    }
    throw new Error(`Unexpected fetch: ${u}`);
  };

  const req = new Request(`https://glzhub.glztech.com/api/v1/admin/playlists/${SOURCE_ID}/duplicate`, {
    method: 'POST',
    headers: { authorization: 'Bearer admin-jwt' }
  });

  const res = await worker.fetch(req, env, { waitUntil() {} });
  assert.equal(res.status, 404);
});
