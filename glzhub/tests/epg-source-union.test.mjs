import { test, afterEach } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { gzipSync } from 'node:zlib';
import ts from 'typescript';

const transpile = (s) => ts.transpileModule(s, {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.ESNext }
}).outputText;
const uri = (s) => 'data:text/javascript;base64,' + Buffer.from(s).toString('base64');
const youtubeUri = uri(transpile(readFileSync(new URL('../src/youtube.ts', import.meta.url), 'utf8')));
const syncUri = uri(transpile(readFileSync(new URL('../src/subscriber-sync.ts', import.meta.url), 'utf8')));
const guideUri = uri(transpile(readFileSync(new URL('../src/roku-guide.ts', import.meta.url), 'utf8')));
const numberingUri = uri(transpile(readFileSync(new URL('../src/channel-numbering.ts', import.meta.url), 'utf8')));
const webTvUri = uri(transpile(readFileSync(new URL('../src/web-tv.ts', import.meta.url), 'utf8')).replace('"./youtube"', JSON.stringify(youtubeUri)).replace('"./subscriber-sync"', JSON.stringify(syncUri)));
const __capacityUri = uri(transpile(readFileSync(new URL('../src/stream-capacity.ts', import.meta.url), 'utf8')));
const __leasesUri = (webTvModuleUri) => uri(transpile(readFileSync(new URL('../src/stream-leases.ts', import.meta.url), 'utf8'))
  .replace('"./web-tv"', JSON.stringify(webTvModuleUri))
  .replace('"./stream-capacity"', JSON.stringify(__capacityUri)));
const workerSource = transpile(readFileSync(new URL('../src/index.ts', import.meta.url), 'utf8')).replace('"./youtube"', JSON.stringify(youtubeUri))
  .replace('"./roku-guide"', JSON.stringify(guideUri))
  .replace('"./channel-numbering"', JSON.stringify(numberingUri))
  .replace('"./subscriber-sync"', JSON.stringify(syncUri))
  .replace('"./web-tv"', JSON.stringify(webTvUri)).replace('"./stream-capacity"', JSON.stringify(__capacityUri)).replace('"./stream-leases"', JSON.stringify(__leasesUri(webTvUri)));
const mod = await import(uri(workerSource));
const worker = mod.default;

const originalFetch = globalThis.fetch;
const OWNER_ID = 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa';
const PLAYLIST_A = '11111111-1111-4111-8111-111111111111';
const PLAYLIST_B = '22222222-2222-4222-8222-222222222222';
const CUSTOM_SOURCE = 'https://custom.example/pr-guide.xml.gz';

function makeR2Bucket() {
  const store = new Map();
  return {
    store,
    async get(key) {
      if (!store.has(key)) return null;
      const val = store.get(key);
      return {
        body: new Blob([val]).stream(),
        async text() { return val; },
        async json() { return JSON.parse(val); }
      };
    },
    async put(key, value) {
      store.set(key, typeof value === 'string' ? value : await new Response(value).text());
    },
    async delete(key) { store.delete(key); }
  };
}

function jsonResp(payload, status = 200) {
  return new Response(JSON.stringify(payload), {
    status,
    headers: { 'content-type': 'application/json' }
  });
}

afterEach(() => {
  globalThis.fetch = originalFetch;
});

test('sync-pool-epg unions EPG sources saved on other playlists into the rebuild', async () => {
  const bucket = makeR2Bucket();
  const env = {
    SUPABASE_URL: 'https://db.example',
    SUPABASE_SECRET_KEY: 'backend-secret',
    SUPABASE_PUBLISHABLE_KEY: 'pub-key',
    EPG_BUCKET: bucket
  };

  const now = new Date();
  const pad = (n) => String(n).padStart(2, '0');
  const fmt = (d) => `${d.getUTCFullYear()}${pad(d.getUTCMonth() + 1)}${pad(d.getUTCDate())}${pad(d.getUTCHours())}${pad(d.getUTCMinutes())}00 +0000`;
  const startStr = fmt(new Date(now.getTime() - 10 * 60_000));
  const stopStr = fmt(new Date(now.getTime() + 50 * 60_000));

  const espnOnlyXml = `<?xml version="1.0" encoding="UTF-8"?><tv>
    <channel id="espn.us"><display-name>ESPN</display-name></channel>
    <programme start="${startStr}" stop="${stopStr}" channel="espn.us"><title>SportsCenter Live</title></programme>
  </tv>`;

  // Only reachable through the custom source saved on playlist B's guide.
  const customXml = `<?xml version="1.0" encoding="UTF-8"?><tv>
    <channel id="wapa.pr"><display-name>WAPA TV</display-name></channel>
    <programme start="${startStr}" stop="${stopStr}" channel="wapa.pr"><title>NotiCentro Custom</title></programme>
  </tv>`;

  let savedGuideMeta = null;
  let customFetches = 0;

  globalThis.fetch = async (url, init = {}) => {
    const u = String(url);
    const method = (init.method || 'GET').toUpperCase();
    if (u.includes('/auth/v1/user')) return jsonResp({ id: OWNER_ID, email: 'admin@glztech.com' });
    if (u.includes('/rest/v1/hub_settings')) return jsonResp([]);
    if (u.includes('/rest/v1/playlists') && method === 'GET') {
      return jsonResp([{
        id: PLAYLIST_A,
        owner_id: OWNER_ID,
        title: 'PR & Sports',
        playlist_items: [
          { id: 'it-1', title: 'ESPN HD', media_url: 'https://starlite.best/espn.m3u8', metadata: { tvg_id: 'espn.us' } },
          { id: 'it-2', title: 'WAPA TV', media_url: 'https://starlite.best/wapa.m3u8', metadata: { tvg_id: 'wapa.pr' } }
        ]
      }]);
    }
    if (u.includes('/rest/v1/epg_guides') && method === 'GET' && u.includes('playlist_id=eq')) {
      // Playlist A's own guide has no saved sources.
      return jsonResp([{ id: 'guide-a', source_url: null, programme_count: 0, updated_at: now.toISOString() }]);
    }
    if (u.includes('/rest/v1/epg_guides') && method === 'GET') {
      // Owner-wide guide list: the custom source lives only on playlist B.
      return jsonResp([
        { playlist_id: PLAYLIST_A, source_url: null },
        { playlist_id: PLAYLIST_B, source_url: CUSTOM_SOURCE }
      ]);
    }
    if (u.includes('/rest/v1/epg_guides') && method === 'POST') {
      savedGuideMeta = JSON.parse(init.body);
      return jsonResp([{ id: 'guide-a' }]);
    }
    if (u.includes('/rest/v1/playlist_items') && method === 'PATCH') return jsonResp([]);
    if (u.includes('/rest/v1/playlists') && method === 'PATCH') return jsonResp([]);
    if (u === 'https://github.com/yadielglz/glz-tv/releases/download/epg-live/glz-master-epg.xml.gz') {
      return new Response(gzipSync(Buffer.from(espnOnlyXml, 'utf8')), { status: 200 });
    }
    if (u === 'https://storage.cablerebel.com/eee/files/utc.xml.gz') {
      return new Response(gzipSync(Buffer.from(espnOnlyXml, 'utf8')), { status: 200 });
    }
    if (u === 'https://epgshare01.online/epgshare01/epg_ripper_US2.xml.gz') {
      return new Response(gzipSync(Buffer.from('<?xml version="1.0" encoding="UTF-8"?><tv></tv>', 'utf8')), { status: 200 });
    }
    if (u === CUSTOM_SOURCE) {
      customFetches++;
      return new Response(gzipSync(Buffer.from(customXml, 'utf8')), { status: 200 });
    }
    throw new Error(`Unexpected fetch: ${method} ${u}`);
  };

  const res = await worker.fetch(
    new Request(`https://glzhub.glztech.com/api/v1/admin/playlists/${PLAYLIST_A}/sync-pool-epg`, {
      method: 'POST',
      headers: { authorization: 'Bearer test-token', 'content-type': 'application/json' },
      body: JSON.stringify({})
    }),
    env,
    { waitUntil() {} }
  );

  assert.equal(res.status, 200);
  const data = await res.json();
  assert.equal(customFetches, 1);
  assert.equal(data.programmeCount, 2);

  const storedXml = bucket.store.get(`guides/${PLAYLIST_A}.xml`);
  assert.ok(storedXml.includes('SportsCenter Live'));
  assert.ok(storedXml.includes('NotiCentro Custom'));
  // The union is persisted back onto playlist A's guide.
  assert.ok(savedGuideMeta.source_url.split('\n').includes(CUSTOM_SOURCE));
});
