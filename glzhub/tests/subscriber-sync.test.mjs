import { test, afterEach } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { createHash } from 'node:crypto';
import ts from 'typescript';

const transpile = (s) => ts.transpileModule(s, {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.ESNext }
}).outputText;
const uri = (s) => 'data:text/javascript;base64,' + Buffer.from(s).toString('base64');
const youtubeUri = uri(transpile(readFileSync(new URL('../src/youtube.ts', import.meta.url), 'utf8')));

const syncSource = transpile(readFileSync(new URL('../src/subscriber-sync.ts', import.meta.url), 'utf8'));
const syncUri = uri(syncSource);
const syncMod = await import(syncUri);
const {
  buildSubscriberSyncKey,
  canonicalizeChannelKey,
  sanitizeFavorites,
  sanitizeVodProgress,
  sanitizeReminders,
  mergeSyncStates,
  readSubscriberSyncState,
  upsertSubscriberSyncState
} = syncMod;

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
const worker = (await import(uri(workerSource))).default;

const originalFetch = globalThis.fetch;
const env = {
  SUPABASE_URL: 'https://db.example',
  SUPABASE_SECRET_KEY: 'backend-secret',
  SUPABASE_PUBLISHABLE_KEY: 'pub-key'
};

afterEach(() => {
  globalThis.fetch = originalFetch;
});

test('buildSubscriberSyncKey scopes by site when present, otherwise by owner', () => {
  assert.equal(buildSubscriberSyncKey('owner-1', 'site-9'), 'site:site-9');
  assert.equal(buildSubscriberSyncKey('owner-1', '  '), 'owner:owner-1');
  assert.equal(buildSubscriberSyncKey('owner-1', null), 'owner:owner-1');
});

test('sanitizeFavorites normalizes, trims, and deduplicates canonical channel keys', () => {
  assert.equal(canonicalizeChannelKey('  ESPN.us '), 'espn.us');
  assert.deepEqual(
    sanitizeFavorites([' ESPN.us ', 'espn.us', '', 'CNN HD', 'cnn hd']),
    ['espn.us', 'cnn hd']
  );
});

test('sanitizeVodProgress ignores <10s, strips movie: prefix, and marks >=94% completed', () => {
  const out = sanitizeVodProgress({
    'movie:101': { positionSec: 420, durationSec: 3600, title: 'Dune', updatedAt: 2000 },
    '102': { positionSec: 5, durationSec: 3600, title: 'Barely Started', updatedAt: 3000 },
    '103': { positionSec: 3450, durationSec: 3600, title: 'Finished', updatedAt: 4000 }
  });
  assert.equal(out['101']?.positionSec, 420);
  assert.equal(out['101']?.completed, false);
  assert.equal(out['102'], undefined);
  assert.equal(out['103']?.completed, true);
  assert.equal(out['103']?.positionSec, 0);
});

test('sanitizeReminders prunes expired shows, defaults 30m stopMs, and sorts chronologically', () => {
  const now = 1_700_000_000_000;
  const reminders = sanitizeReminders([
    { channelKey: 'ESPN.us', channelTitle: 'ESPN', programTitle: 'Expired', startMs: now - 90 * 60_000, stopMs: now - 30 * 60_000 },
    { channelKey: 'HBO.us', channelTitle: 'HBO', programTitle: 'Later Movie', startMs: now + 60 * 60_000 },
    { channelKey: 'CNN.us', channelTitle: 'CNN', programTitle: 'News Soon', startMs: now + 15 * 60_000, stopMs: now + 45 * 60_000 }
  ], now);
  assert.equal(reminders.length, 2);
  assert.equal(reminders[0].channelKey, 'cnn.us');
  assert.equal(reminders[1].channelKey, 'hbo.us');
  assert.equal(reminders[1].stopMs, now + 90 * 60_000);
});

test('mergeSyncStates supports replace vs merge favorites and last-write-wins VOD resume & completion', () => {
  const now = 1_700_000_000_000;
  const existing = {
    favorites: ['espn.us'],
    vodProgress: {
      'm1': { positionSec: 500, durationSec: 3600, updatedAt: 2000 },
      'm2': { positionSec: 1200, durationSec: 3600, updatedAt: 2000 }
    },
    reminders: [],
    updatedAt: new Date(now - 10_000).toISOString()
  };

  const merged = mergeSyncStates(existing, {
    favoritesMode: 'merge',
    favorites: ['cnn.us'],
    vodProgress: {
      'm1': { positionSec: 100, durationSec: 3600, updatedAt: 1000 }, // stale -> ignored
      'm2': { positionSec: 3500, durationSec: 3600, updatedAt: 3000 }, // >=94% -> completed -> removed
      'm3': { positionSec: 640, durationSec: 4000, title: 'New Movie', updatedAt: 3500 }
    }
  }, now);

  assert.deepEqual(merged.favorites, ['espn.us', 'cnn.us']);
  assert.equal(merged.vodProgress['m1']?.positionSec, 500);
  assert.equal(merged.vodProgress['m2'], undefined);
  assert.equal(merged.vodProgress['m3']?.positionSec, 640);
});

test('readSubscriberSyncState and upsertSubscriberSyncState degrade gracefully if migration 036 is not applied yet', async () => {
  const missingTableSupabase = async () => {
    throw new Error('Supabase 404: PGRST205 Could not find the table public.subscriber_sync_state in the schema cache');
  };
  const read = await readSubscriberSyncState(missingTableSupabase, env, 'owner-1', 'site-1');
  assert.equal(read.tablePending, true);
  assert.deepEqual(read.favorites, []);

  const written = await upsertSubscriberSyncState(missingTableSupabase, env, 'owner-1', 'site-1', {
    favorites: ['espn.us']
  });
  assert.equal(written.tablePending, true);
  assert.deepEqual(written.favorites, ['espn.us']);
});

test('GET and PUT /api/v1/devices/sync-state read and persist subscriber sync state for paired TVs', async () => {
  const token = 'device-sync-token';
  const tokenHash = createHash('sha256').update(token).digest('hex');
  let storedRow = {
    favorites: ['espn.us'],
    vod_progress: { '55': { positionSec: 310, durationSec: 3600, updatedAt: 1000 } },
    reminders: [],
    updated_at: '2026-12-10T00:00:00.000Z'
  };

  globalThis.fetch = async (input, init) => {
    const url = typeof input === 'string' ? input : input.url;
    const method = (init?.method || 'GET').toUpperCase();
    if (url.includes('/rest/v1/devices?')) {
      assert.ok(url.includes(tokenHash));
      return new Response(JSON.stringify([{ id: 'dev-1', owner_id: 'owner-1', site_id: 'site-1' }]), {
        status: 200,
        headers: { 'content-type': 'application/json' }
      });
    }
    if (url.includes('/rest/v1/subscriber_sync_state') && method === 'GET') {
      return new Response(JSON.stringify([storedRow]), {
        status: 200,
        headers: { 'content-type': 'application/json' }
      });
    }
    if (url.includes('/rest/v1/subscriber_sync_state') && method === 'POST') {
      const body = JSON.parse(String(init.body));
      assert.equal(body.owner_id, 'owner-1');
      assert.equal(body.sync_key, 'site:site-1');
      storedRow = {
        favorites: body.favorites,
        vod_progress: body.vod_progress,
        reminders: body.reminders,
        updated_at: body.updated_at
      };
      return new Response('', { status: 201 });
    }
    throw new Error(`Unexpected fetch: ${method} ${url}`);
  };

  const getRes = await worker.fetch(new Request('https://hub.example/api/v1/devices/sync-state', {
    headers: { authorization: `Bearer ${token}` }
  }), env, { waitUntil() {} });
  assert.equal(getRes.status, 200);
  const getBody = await getRes.json();
  assert.deepEqual(getBody.syncState.favorites, ['espn.us']);
  assert.equal(getBody.syncState.vodProgress['55'].positionSec, 310);

  const putRes = await worker.fetch(new Request('https://hub.example/api/v1/devices/sync-state', {
    method: 'PUT',
    headers: { authorization: `Bearer ${token}`, 'content-type': 'application/json' },
    body: JSON.stringify({
      favoritesMode: 'merge',
      favorites: ['hbo.us'],
      vodProgress: { '55': { positionSec: 900, durationSec: 3600, updatedAt: 5000 } }
    })
  }), env, { waitUntil() {} });
  assert.equal(putRes.status, 200);
  const putBody = await putRes.json();
  assert.deepEqual(putBody.syncState.favorites, ['espn.us', 'hbo.us']);
  assert.equal(putBody.syncState.vodProgress['55'].positionSec, 900);
});

test('POST /api/v1/enrollment/claim requires a TV playlist and persists assigned_playlist_id + Viewer default', async () => {
  const OWNER_ID = 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa';
  const PLAYLIST_ID = '11111111-1111-4111-8111-111111111111';
  let insertedDevice = null;
  let enrolled = { platform: 'android-tv', app_version: '1.50.5.11' };

  globalThis.fetch = async (input, init) => {
    const url = typeof input === 'string' ? input : input.url;
    const method = (init?.method || 'GET').toUpperCase();
    if (url.endsWith('/auth/v1/user')) {
      return new Response(JSON.stringify({ id: OWNER_ID, email: 'admin@glztech.com' }), {
        status: 200,
        headers: { 'content-type': 'application/json' }
      });
    }
    if (url.includes('/rest/v1/enrollments?') && method === 'GET') {
      return new Response(JSON.stringify([{
        id: 'enr-1',
        pairing_code: 'ABCD1234',
        installation_id: 'inst-1',
        token_hash: 'hash-1',
        model: 'Chromecast',
        ...enrolled,
        expires_at: new Date(Date.now() + 600_000).toISOString()
      }]), { status: 200, headers: { 'content-type': 'application/json' } });
    }
    if (url.includes('/rest/v1/enrollments?') && method === 'DELETE') {
      return new Response(null, { status: 204 });
    }
    if (url.includes('/rest/v1/playlists?')) {
      return new Response(JSON.stringify([{ id: PLAYLIST_ID, name: 'Main TV Lineup', target_app: 'tv' }]), {
        status: 200,
        headers: { 'content-type': 'application/json' }
      });
    }
    if (url.includes('/rest/v1/devices') && method === 'POST') {
      insertedDevice = JSON.parse(String(init.body));
      return new Response(JSON.stringify([{ id: 'dev-new', ...insertedDevice }]), {
        status: 201,
        headers: { 'content-type': 'application/json' }
      });
    }
    throw new Error(`Unexpected fetch: ${method} ${url}`);
  };

  // Missing playlist -> 400
  const missingRes = await worker.fetch(new Request('https://hub.example/api/v1/enrollment/claim', {
    method: 'POST',
    headers: { authorization: 'Bearer user-jwt', 'content-type': 'application/json' },
    body: JSON.stringify({ pairingCode: 'ABCD1234', name: 'Living Room TV' })
  }), env, { waitUntil() {} });
  assert.equal(missingRes.status, 400);
  const missingBody = await missingRes.json();
  assert.match(missingBody.error, /playlist/i);

  // With valid TV playlist -> 201 and assigned_playlist_id saved
  const okRes = await worker.fetch(new Request('https://hub.example/api/v1/enrollment/claim', {
    method: 'POST',
    headers: { authorization: 'Bearer user-jwt', 'content-type': 'application/json' },
    body: JSON.stringify({ pairingCode: 'ABCD1234', name: 'Living Room TV', assignedPlaylistId: PLAYLIST_ID })
  }), env, { waitUntil() {} });
  assert.equal(okRes.status, 201);
  assert.equal(insertedDevice?.assigned_playlist_id, PLAYLIST_ID);
  assert.equal(insertedDevice?.guest_name, 'Viewer');

  // The type chosen in setup is kept when it differs from the app the device runs
  for (const [platform, app_version, type] of [
    ['Android Mobile', '1.53.4.20', 'mobile'],
    ['Android Mobile', '1.53.4.20-mob', 'auto'],
    ['Android TV', '1.53.4.20-mob', 'tv'],
    ['Android TV', '1.53.4.20', 'auto']
  ]) {
    enrolled = { platform, app_version };
    await worker.fetch(new Request('https://hub.example/api/v1/enrollment/claim', {
      method: 'POST',
      headers: { authorization: 'Bearer user-jwt', 'content-type': 'application/json' },
      body: JSON.stringify({ pairingCode: 'ABCD1234', name: 'Phone', assignedPlaylistId: PLAYLIST_ID })
    }), env, { waitUntil() {} });
    assert.equal(insertedDevice.schedule_rules.app_type, type, `${platform} ${app_version}`);
  }
});
