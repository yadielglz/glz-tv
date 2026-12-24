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
    }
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

test('GET /api/v1/admin/channel-pool/channels parses Big Source M3U, caches in R2, filters by group/search, and paginates', async () => {
  const bucket = makeR2Bucket();
  const env = {
    SUPABASE_URL: 'https://db.example',
    SUPABASE_SECRET_KEY: 'backend-secret',
    SUPABASE_PUBLISHABLE_KEY: 'pub-key',
    EPG_BUCKET: bucket
  };

  let m3uFetches = 0;
  const sampleM3u = [
    '#EXTM3U',
    '#EXTINF:-1 tvg-id="ae.us.eastern.us" group-title="US" tvg-logo="https://media.starlite.best/ae.png",A&E (East) US',
    'https://starlite.best/api/stream/mygbb8/167848/livetv.epg/ae.us.eastern.us.m3u8',
    '#EXTINF:-1 tvg-id="espn.us" group-title="Sports" tvg-logo="https://media.starlite.best/espn.png",ESPN HD',
    'https://starlite.best/api/stream/mygbb8/167848/livetv.epg/espn.us.m3u8',
    '#EXTINF:-1 tvg-id="wapa.pr" group-title="Puerto Rico" tvg-logo="https://media.starlite.best/wapa.png",WAPA TV',
    'https://starlite.best/api/stream/mygbb8/167848/livetv.epg/wapa.pr.m3u8'
  ].join('\n');

  globalThis.fetch = async (url) => {
    const u = String(url);
    if (u.includes('/auth/v1/user')) return jsonResp({ id: OWNER_ID, email: 'admin@glztech.com' });
    if (u.includes('/rest/v1/hub_settings')) return jsonResp([]);
    if (u.startsWith('https://starlite.best/api/list/')) {
      m3uFetches++;
      return new Response(sampleM3u, { status: 200 });
    }
    throw new Error(`Unexpected fetch: ${u}`);
  };

  // First call fetches M3U and populates R2 cache
  const res1 = await worker.fetch(
    new Request('https://glzhub.glztech.com/api/v1/admin/channel-pool/channels?q=espn', {
      headers: { authorization: 'Bearer admin-jwt' }
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(res1.status, 200);
  const d1 = await res1.json();
  assert.equal(m3uFetches, 1);
  assert.equal(d1.total, 3);
  assert.equal(d1.filtered, 1);
  assert.equal(d1.channels[0].title, 'ESPN HD');
  assert.equal(d1.channels[0].tvgId, 'espn.us');
  assert.equal(d1.groups.length, 3);

  // Second call hits R2 cache without re-fetching upstream M3U
  const res2 = await worker.fetch(
    new Request('https://glzhub.glztech.com/api/v1/admin/channel-pool/channels?group=puerto%20rico', {
      headers: { authorization: 'Bearer admin-jwt' }
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(res2.status, 200);
  const d2 = await res2.json();
  assert.equal(m3uFetches, 1);
  assert.equal(d2.filtered, 1);
  assert.equal(d2.channels[0].title, 'WAPA TV');
});

test('POST /api/v1/admin/channel-pool/add-to-playlists skips duplicates and queues auto-EPG rebuild', async () => {
  const bucket = makeR2Bucket();
  const env = {
    SUPABASE_URL: 'https://db.example',
    SUPABASE_SECRET_KEY: 'backend-secret',
    SUPABASE_PUBLISHABLE_KEY: 'pub-key',
    EPG_BUCKET: bucket
  };

  const inserted = [];
  let waitUntilCalls = 0;

  globalThis.fetch = async (url, init = {}) => {
    const u = String(url);
    const method = (init.method || 'GET').toUpperCase();
    if (u.includes('/auth/v1/user')) return jsonResp({ id: OWNER_ID, email: 'admin@glztech.com' });
    if (u.includes('/rest/v1/playlists') && method === 'GET' && u.includes(PLAYLIST_A)) {
      return jsonResp([{
        id: PLAYLIST_A,
        title: 'Main TV',
        playlist_items: [
          { id: 'ex-1', position: 1, title: 'ESPN Custom', media_url: 'https://starlite.best/espn.m3u8', metadata: { tvg_id: 'espn.us', tvg_chno: '206' } }
        ]
      }]);
    }
    if (u.includes('/rest/v1/playlists') && method === 'GET' && u.includes(PLAYLIST_B)) {
      return jsonResp([{ id: PLAYLIST_B, title: 'Lobby TV', playlist_items: [] }]);
    }
    if (u.includes('/rest/v1/playlist_items') && method === 'POST') {
      const rows = JSON.parse(init.body);
      inserted.push(...rows);
      return jsonResp(rows.map((r, i) => ({ id: `new-${i}`, ...r })), 201);
    }
    if (u.includes('/rest/v1/playlists') && method === 'PATCH') {
      return jsonResp([]);
    }
    return jsonResp([]);
  };

  const req = new Request('https://glzhub.glztech.com/api/v1/admin/channel-pool/add-to-playlists', {
    method: 'POST',
    headers: { authorization: 'Bearer admin-jwt', 'content-type': 'application/json' },
    body: JSON.stringify({
      playlistIds: [PLAYLIST_A, PLAYLIST_B],
      autoSyncEpg: true,
      channels: [
        { title: 'ESPN HD', mediaUrl: 'https://starlite.best/espn.m3u8', tvgId: 'espn.us', group: 'Sports' },
        { title: 'WAPA TV', mediaUrl: 'https://starlite.best/wapa.m3u8', tvgId: 'wapa.pr', group: 'Puerto Rico' }
      ]
    })
  });

  const res = await worker.fetch(req, env, {
    waitUntil(p) {
      waitUntilCalls++;
      if (p && typeof p.catch === 'function') p.catch(() => {});
    }
  });
  assert.equal(res.status, 201);
  const data = await res.json();
  assert.equal(data.totalAdded, 3); // 1 new in A (ESPN skipped as duplicate) + 2 new in B
  assert.equal(data.totalSkipped, 1);
  assert.equal(data.epgQueued, true);
  // All affected playlists rebuild sequentially inside a single waitUntil task to avoid Worker OOM
  assert.equal(waitUntilCalls, 1);
  assert.equal(inserted.length, 3);
  assert.equal(inserted.find((r) => r.playlist_id === PLAYLIST_A).title, 'WAPA TV');
  assert.equal(inserted.find((r) => r.playlist_id === PLAYLIST_A).position, 2);
});

test('POST /api/v1/admin/playlists/:id/sync-pool-epg streams gzipped Big EPG, filters to playlist channels only, auto-matches missing tvg_id, and skips dead sources', async () => {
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

  const bigXml1 = `<?xml version="1.0" encoding="UTF-8"?><tv>
    <channel id="espn.us"><display-name>ESPN</display-name></channel>
    <channel id="unused.ch"><display-name>Unused Channel 999</display-name></channel>
    <programme start="${startStr}" stop="${stopStr}" channel="espn.us"><title>SportsCenter Live</title></programme>
    <programme start="${startStr}" stop="${stopStr}" channel="unused.ch"><title>Should Be Filtered Out</title></programme>
  </tv>`;

  const bigXml2 = `<?xml version="1.0" encoding="UTF-8"?><tv>
    <channel id="espn.us"><display-name>ESPN</display-name></channel>
    <channel id="wapa.pr"><display-name>WAPA TV</display-name></channel>
    <programme start="${startStr}" stop="${stopStr}" channel="espn.us"><title>Lower Priority ESPN</title></programme>
    <programme start="${startStr}" stop="${stopStr}" channel="wapa.pr"><title>NotiCentro</title></programme>
  </tv>`;

  const patchedTvgIds = [];
  let savedGuideMeta = null;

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
          { id: 'it-2', title: 'WAPA TV', media_url: 'https://starlite.best/wapa.m3u8', metadata: {} } // Missing tvg_id -> should auto-match!
        ]
      }]);
    }
    if (u.includes('/rest/v1/epg_guides') && method === 'GET') return jsonResp([]);
    if (u.includes('/rest/v1/epg_guides') && method === 'POST') {
      savedGuideMeta = JSON.parse(init.body);
      return jsonResp([{ id: 'guide-1' }]);
    }
    if (u.includes('/rest/v1/playlist_items') && method === 'PATCH') {
      patchedTvgIds.push(JSON.parse(init.body));
      return jsonResp([]);
    }
    if (u.includes('/rest/v1/playlists') && method === 'PATCH') return jsonResp([]);
    if (u === 'https://github.com/yadielglz/glz-tv/releases/download/epg-live/glz-master-epg.xml.gz') {
      return new Response(gzipSync(Buffer.from(bigXml1, 'utf8')), { status: 200 });
    }
    // The user's own source is read after the master feed; what the master already contains is not read again.
    if (u === 'https://guide.example/mine.xml.gz') {
      return new Response(gzipSync(Buffer.from(bigXml2, 'utf8')), { status: 200 });
    }
    if (u === 'https://epgshare01.online/epgshare01/epg_ripper_US2.xml.gz') {
      return new Response(gzipSync(Buffer.from('<?xml version="1.0" encoding="UTF-8"?><tv></tv>', 'utf8')), { status: 200 });
    }
    if (u === 'https://epg.tvnow.best/utc.xml.gz') {
      return new Response('Gateway Timeout', { status: 504 });
    }
    throw new Error(`Unexpected fetch: ${method} ${u}`);
  };

  const res = await worker.fetch(
    new Request(`https://glzhub.glztech.com/api/v1/admin/playlists/${PLAYLIST_A}/sync-pool-epg`, {
      method: 'POST',
      headers: { authorization: 'Bearer admin-jwt', 'content-type': 'application/json' },
      body: JSON.stringify({ epgUrls: ['https://epg.tvnow.best/utc.xml.gz', 'https://guide.example/mine.xml.gz'] })
    }),
    env,
    { waitUntil() {} }
  );

  assert.equal(res.status, 200);
  const data = await res.json();
  assert.equal(data.channelCount, 2);
  assert.equal(data.programmeCount, 2);
  assert.equal(data.autoMatchedTvgIds, 1);
  assert.equal(patchedTvgIds[0].metadata.tvg_id, 'wapa.pr');

  const storedXml = bucket.store.get(`guides/${PLAYLIST_A}.xml`);
  assert.ok(storedXml.includes('SportsCenter Live'));
  assert.ok(storedXml.includes('NotiCentro'));
  assert.ok(!storedXml.includes('Should Be Filtered Out'));
  assert.ok(!storedXml.includes('Lower Priority ESPN')); // Source #1 won for espn.us
  assert.equal(savedGuideMeta.channel_count, 2);
  assert.equal(savedGuideMeta.programme_count, 2);
});

test('GET /api/v1/admin/epg/fetch?playlistId=... matches bidirectional long-ID <-> callsign.us/vcicio IDs, rewrites XMLTV attributes, prefers East over Pacific, and isolates ESPN vs ESPN2 & WRLH vs WRLH2', async () => {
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
  const startStr = fmt(new Date(now.getTime() - 15 * 60_000));
  const stopStr = fmt(new Date(now.getTime() + 45 * 60_000));

  // Source 1 mimics vcicio US-EPG format (CALLSIGN-DT.us_locals1, Channel.HD.us2, Pacific before East, WAPA.America before WAPA-DT)
  const vcicioXml = `<?xml version="1.0" encoding="UTF-8"?><tv>
    <channel id="WTVR-DT.us_locals1"><display-name lang="en">WTVR-DT</display-name></channel>
    <channel id="WRLH-DT.us_locals1"><display-name lang="en">WRLH-DT</display-name></channel>
    <channel id="Animal.Planet.HD.(Pacific).us2"><display-name lang="en">Animal Planet HD (Pacific)</display-name></channel>
    <channel id="Animal.Planet.HD.us2"><display-name lang="en">Animal Planet HD</display-name></channel>
    <channel id="ESPN2.HD.us2"><display-name lang="en">ESPN2 HD</display-name></channel>
    <channel id="WAPA.America.us2"><display-name lang="en">WAPA America</display-name></channel>
    <channel id="WAPA-DT.us_locals1"><display-name lang="en">WAPA-DT</display-name></channel>
    <programme start="${startStr}" stop="${stopStr}" channel="WTVR-DT.us_locals1"><title>CBS 6 News Richmond</title></programme>
    <programme start="${startStr}" stop="${stopStr}" channel="WRLH-DT.us_locals1"><title>FOX 35 Primetime</title></programme>
    <programme start="${startStr}" stop="${stopStr}" channel="Animal.Planet.HD.(Pacific).us2"><title>Pacific Feed Show</title></programme>
    <programme start="${startStr}" stop="${stopStr}" channel="Animal.Planet.HD.us2"><title>East Feed Show</title></programme>
    <programme start="${startStr}" stop="${stopStr}" channel="ESPN2.HD.us2"><title>ESPN2 Show</title></programme>
    <programme start="${startStr}" stop="${stopStr}" channel="WAPA.America.us2"><title>WAPA America Show</title></programme>
    <programme start="${startStr}" stop="${stopStr}" channel="WAPA-DT.us_locals1"><title>NotiCentro Local PR</title></programme>
  </tv>`;

  // Source 2 mimics Starlite/CableRebel long dotted format + epg.best short format + duplicate <channel> tag
  const starliteXml = `<?xml version="1.0" encoding="UTF-8"?><tv>
    <channel id="abc.wric.richmond.va.us"><display-name>ABC (WRIC) Richmond VA</display-name></channel>
    <channel id="abc.wric.richmond.va.us"><display-name>ABC (WRIC) Richmond VA</display-name></channel>
    <channel id="AE.us"><display-name>A&amp;E</display-name></channel>
    <programme start="${startStr}" stop="${stopStr}" channel="abc.wric.richmond.va.us"><title>8News Richmond</title></programme>
    <programme start="${startStr}" stop="${stopStr}" channel="AE.us"><title>The First 48</title></programme>
  </tv>`;

  globalThis.fetch = async (url) => {
    const u = String(url);
    if (u.includes('/auth/v1/user')) return jsonResp({ id: OWNER_ID, email: 'admin@glztech.com' });
    if (u.includes('/rest/v1/playlists')) {
      return jsonResp([{
        id: PLAYLIST_A,
        playlist_items: [
          { id: 'va-cbs', title: 'CH 6 CBS', media_url: 'https://s.test/1.m3u8', metadata: { tvg_id: 'cbs.wtvr.richmond.va.us' } },
          { id: 'va-abc', title: 'CH 8 ABC', media_url: 'https://s.test/2.m3u8', metadata: { tvg_id: 'WRIC.us' } },
          { id: 'va-my', title: 'CH 33 MyNetwork', media_url: 'https://s.test/3.m3u8', metadata: { tvg_id: 'my.wrlh2.richmond.va.us' } },
          { id: 'cab-ap', title: 'Animal Planet', media_url: 'https://s.test/4.m3u8', metadata: { tvg_id: 'animal.planet.us.east.us' } },
          { id: 'cab-ae', title: 'A&E East', media_url: 'https://s.test/5.m3u8', metadata: { tvg_id: 'ae.us.eastern.us' } },
          { id: 'cab-espn', title: 'ESPN HD', media_url: 'https://s.test/6.m3u8', metadata: { tvg_id: 'espn.us' } },
          { id: 'pr-wapa', title: 'WAPA TV', media_url: 'https://s.test/7.m3u8', metadata: { tvg_id: 'wapa.pr' } }
        ]
      }]);
    }
    if (u === 'https://vcicio.github.io/US-EPG/merged_epg.xml.gz') {
      return new Response(gzipSync(Buffer.from(vcicioXml, 'utf8')), { status: 200 });
    }
    if (u === 'https://epg.starlite.best/utc.xml.gz') {
      return new Response(gzipSync(Buffer.from(starliteXml, 'utf8')), { status: 200 });
    }
    if (u === 'https://epg.tvnow.best/utc.xml.gz') {
      return new Response('Timeout', { status: 504 });
    }
    throw new Error(`Unexpected fetch: ${u}`);
  };

  const multiUrls = [
    'https://vcicio.github.io/US-EPG/merged_epg.xml.gz',
    'https://epg.starlite.best/utc.xml.gz',
    'https://epg.tvnow.best/utc.xml.gz'
  ].join('\n');

  const res = await worker.fetch(
    new Request(`https://glzhub.glztech.com/api/v1/admin/epg/fetch?url=${encodeURIComponent(multiUrls)}&playlistId=${PLAYLIST_A}`, {
      headers: { authorization: 'Bearer admin-jwt' }
    }),
    env,
    { waitUntil() {} }
  );

  assert.equal(res.status, 200);
  assert.equal(res.headers.get('x-epg-filtered'), 'true');
  // 5 of 7 matched (va-cbs, va-abc, cab-ap, cab-ae, pr-wapa); va-my (WRLH2) and cab-espn (ESPN != ESPN2) MUST NOT false-match!
  assert.equal(res.headers.get('x-epg-matched-items'), '5');
  assert.equal(res.headers.get('x-epg-total-items'), '7');
  assert.equal(res.headers.get('x-epg-rewritten-count'), '5');
  assert.ok(res.headers.get('x-epg-failed-sources')?.includes('epg.tvnow.best'));

  const xml = await res.text();
  // Long tvg_id rewritten from vcicio WTVR-DT.us_locals1 -> cbs.wtvr.richmond.va.us
  assert.ok(xml.includes('<channel id="cbs.wtvr.richmond.va.us">'));
  assert.ok(xml.includes('channel="cbs.wtvr.richmond.va.us"><title>CBS 6 News Richmond</title>'));

  // Short tvg_id WRIC.us rewritten from Starlite abc.wric.richmond.va.us -> WRIC.us (and deduplicated!)
  assert.equal((xml.match(/<channel id="WRIC\.us">/g) || []).length, 1);
  assert.ok(xml.includes('channel="WRIC.us"><title>8News Richmond</title>'));

  // Animal Planet upgraded from Pacific to East feed and rewritten to animal.planet.us.east.us
  assert.ok(xml.includes('channel="animal.planet.us.east.us"><title>East Feed Show</title>'));
  assert.ok(!xml.includes('Pacific Feed Show'));

  // A&E matched ae.us.eastern.us <-> AE.us and rewritten
  assert.ok(xml.includes('channel="ae.us.eastern.us"><title>The First 48</title>'));

  // WAPA PR matched local WAPA-DT.us_locals1, NOT WAPA.America.us2
  assert.ok(xml.includes('channel="wapa.pr"><title>NotiCentro Local PR</title>'));
  assert.ok(!xml.includes('WAPA America Show'));

  // Strict numeric channel isolation: WRLH2 did NOT steal WRLH; ESPN did NOT steal ESPN2
  assert.ok(!xml.includes('FOX 35 Primetime'));
  assert.ok(!xml.includes('ESPN2 Show'));
});

test('GET /api/v1/admin/epg/proxy streams raw gzipped EPG bytes zero-copy and rejects invalid URLs', async () => {
  const env = {
    SUPABASE_URL: 'https://db.example',
    SUPABASE_SECRET_KEY: 'backend-secret',
    SUPABASE_PUBLISHABLE_KEY: 'pub-key',
    EPG_BUCKET: makeR2Bucket()
  };
  const gzPayload = gzipSync(Buffer.from('<tv><channel id="WTVR.us"/></tv>', 'utf8'));

  globalThis.fetch = async (url) => {
    const u = String(url);
    if (u.includes('/auth/v1/user')) return jsonResp({ id: OWNER_ID, email: 'admin@glztech.com' });
    if (u === 'https://vcicio.github.io/US-EPG/merged_epg.xml.gz') {
      return new Response(gzPayload, { status: 200, headers: { 'content-type': 'application/gzip' } });
    }
    throw new Error(`Unexpected fetch: ${u}`);
  };

  const bad = await worker.fetch(
    new Request('https://glzhub.glztech.com/api/v1/admin/epg/proxy?url=http://127.0.0.1/bad.xml', {
      headers: { authorization: 'Bearer admin-jwt' }
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(bad.status, 400);

  const ok = await worker.fetch(
    new Request('https://glzhub.glztech.com/api/v1/admin/epg/proxy?url=' + encodeURIComponent('https://vcicio.github.io/US-EPG/merged_epg.xml.gz'), {
      headers: { authorization: 'Bearer admin-jwt' }
    }),
    env,
    { waitUntil() {} }
  );
  assert.equal(ok.status, 200);
  assert.equal(ok.headers.get('x-epg-proxied'), 'true');
  const bytes = new Uint8Array(await ok.arrayBuffer());
  assert.equal(bytes[0], 0x1f);
  assert.equal(bytes[1], 0x8b);
  assert.equal(bytes.length, gzPayload.length);
});

test('POST /api/v1/admin/channel-pool/add-to-playlists preserves full channel metadata when batch copying between playlists', async () => {
  const env = {
    SUPABASE_URL: 'https://db.example',
    SUPABASE_SECRET_KEY: 'backend-secret',
    SUPABASE_PUBLISHABLE_KEY: 'pub-key',
    EPG_BUCKET: makeR2Bucket()
  };

  const inserted = [];
  globalThis.fetch = async (url, init = {}) => {
    const u = String(url);
    const method = (init.method || 'GET').toUpperCase();
    if (u.includes('/auth/v1/user')) return jsonResp({ id: OWNER_ID, email: 'admin@glztech.com' });
    if (u.includes('/rest/v1/playlists') && method === 'GET') {
      return jsonResp([{ id: PLAYLIST_B, title: 'VA Lineup', playlist_items: [] }]);
    }
    if (u.includes('/rest/v1/playlist_items') && method === 'POST') {
      const rows = JSON.parse(init.body);
      inserted.push(...rows);
      return jsonResp(rows.map((r, i) => ({ id: `cp-${i}`, ...r })), 201);
    }
    return jsonResp([]);
  };

  const res = await worker.fetch(
    new Request('https://glzhub.glztech.com/api/v1/admin/channel-pool/add-to-playlists', {
      method: 'POST',
      headers: { authorization: 'Bearer admin-jwt', 'content-type': 'application/json' },
      body: JSON.stringify({
        playlistIds: [PLAYLIST_B],
        autoSyncEpg: false,
        skipDuplicates: true,
        channels: [
          {
            title: 'CH 8 ABC',
            mediaUrl: 'https://stream.example/abc.m3u8',
            tvgId: 'abc.wric.richmond.va.us',
            tvgChno: '8',
            group: 'Locals',
            metadata: { callsign: 'WRIC', user_agent: 'CustomUA/1.0', tvg_logo: 'https://logo.example/abc.png' }
          },
          {
            title: 'CH 12 NBC',
            mediaUrl: 'https://stream.example/nbc.m3u8',
            tvgId: 'nbc.wwbt.richmond.va.us',
            tvgChno: '', // explicitly stripped
            group: 'Locals',
            metadata: { callsign: 'WWBT', tvg_chno: '12' }
          }
        ]
      })
    }),
    env,
    { waitUntil() {} }
  );

  assert.equal(res.status, 201);
  const data = await res.json();
  assert.equal(data.totalAdded, 2);
  assert.equal(data.epgQueued, false);
  assert.equal(inserted.length, 2);
  assert.equal(inserted[0].metadata.callsign, 'WRIC');
  assert.equal(inserted[0].metadata.user_agent, 'CustomUA/1.0');
  assert.equal(inserted[0].metadata.tvg_chno, '8');
  assert.equal(inserted[0].metadata.tvg_logo, 'https://logo.example/abc.png');
  assert.equal(inserted[1].metadata.callsign, 'WWBT');
  assert.equal(inserted[1].metadata.tvg_chno, undefined);
});

test('EPG filter blocks foreign-country feeds (.de/.es/lang=de) from hijacking US channels like Disney and picks US feed', async () => {
  const env = {
    SUPABASE_URL: 'https://db.example',
    SUPABASE_SECRET_KEY: 'backend-secret',
    SUPABASE_PUBLISHABLE_KEY: 'pub-key',
    EPG_BUCKET: makeR2Bucket()
  };

  const now = new Date();
  const pad = (n) => String(n).padStart(2, '0');
  const fmt = (d) => `${d.getUTCFullYear()}${pad(d.getUTCMonth() + 1)}${pad(d.getUTCDate())}${pad(d.getUTCHours())}${pad(d.getUTCMinutes())}00 +0000`;
  const startStr = fmt(new Date(now.getTime() - 10 * 60_000));
  const stopStr = fmt(new Date(now.getTime() + 50 * 60_000));

  // German Disney.de & Spanish Disney.es appear BEFORE US Disney.Channel.HD.us2
  const xmlFeed = `<?xml version="1.0" encoding="UTF-8"?><tv>
    <channel id="Disney.de"><display-name lang="de">Disney</display-name></channel>
    <channel id="Disney.es"><display-name lang="es">Disney</display-name></channel>
    <channel id="Disney.Channel.HD.us2"><display-name lang="en">Disney Channel HD</display-name></channel>
    <programme start="${startStr}" stop="${stopStr}" channel="Disney.de"><title>Micky Maus Wunderhaus+</title></programme>
    <programme start="${startStr}" stop="${stopStr}" channel="Disney.es"><title>La Casa de Mickey Mouse</title></programme>
    <programme start="${startStr}" stop="${stopStr}" channel="Disney.Channel.HD.us2"><title>Bluey</title></programme>
  </tv>`;

  globalThis.fetch = async (url) => {
    const u = String(url);
    if (u.includes('/auth/v1/user')) return jsonResp({ id: OWNER_ID, email: 'admin@glztech.com' });
    if (u.includes('/rest/v1/playlists')) {
      return jsonResp([{
        id: PLAYLIST_A,
        playlist_items: [
          { id: 'kids-disney', title: 'Disney', media_url: 'https://s.test/disney.m3u8', metadata: { tvg_chno: '44', group: 'Kids' } }
        ]
      }]);
    }
    if (u === 'https://epg.starlite.best/utc.xml.gz') {
      return new Response(gzipSync(Buffer.from(xmlFeed, 'utf8')), { status: 200 });
    }
    throw new Error(`Unexpected fetch: ${u}`);
  };

  const res = await worker.fetch(
    new Request(`https://glzhub.glztech.com/api/v1/admin/epg/fetch?url=${encodeURIComponent('https://epg.starlite.best/utc.xml.gz')}&playlistId=${PLAYLIST_A}`, {
      headers: { authorization: 'Bearer admin-jwt' }
    }),
    env,
    { waitUntil() {} }
  );

  assert.equal(res.status, 200);
  const xml = await res.text();
  assert.ok(xml.includes('Disney.Channel.HD.us2'));
  assert.ok(xml.includes('<title>Bluey</title>'));
  assert.ok(!xml.includes('Micky Maus Wunderhaus+'));
  assert.ok(!xml.includes('La Casa de Mickey Mouse'));
});




