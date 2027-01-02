import { test, afterEach } from 'node:test';
import assert from 'node:assert/strict';
import { groupProblems, hasOldAppId, isBehind, isOlder, latestRelease, locationGroups, problemsTitle, replaceNeedsOk, replaceableTvs, whyBehind } from '../public/device-health.js';
import { workerModule } from './worker-fixture.mjs';

test('versions compare as numbers, and the numbering before 1.x is the oldest', () => {
  assert.ok(isOlder('1.53.9.10', '1.53.10.05'));
  assert.ok(isOlder('1.53.14.10', '2.1.1.1'));
  assert.ok(isOlder('1.42.6.02-weekly', '1.53.7.10'));
  assert.ok(isOlder('26.825.09', '1.53.7.10'));
  assert.ok(!isOlder('1.53.7.10-mob', '1.53.7.10'));
  assert.ok(!isOlder('2.1.1.1', '1.53.14.10'));
});

test('the newest release skips the guide feed, tests and releases without an app', () => {
  const apk = [{ name: 'GLZ-TV-1.apk' }];
  assert.equal(latestRelease([
    { tag_name: 'epg-live', assets: [{ name: 'glz-master-epg.xml.gz' }] },
    { tag_name: 'v1.53.9.10-testing', assets: apk },
    { tag_name: 'v1.53.9.20', assets: [] },
    { tag_name: 'v1.53.8.10', assets: apk },
    { tag_name: 'v1.53.7.10', assets: apk }
  ]), '1.53.8.10');
  assert.equal(latestRelease([]), '');
});

test('an old TV says why, and other systems are never called old', () => {
  const tv = { platform: 'Android TV', app_version: '1.49.1.03', auto_update: true };
  assert.match(whyBehind(tv, '1.53.8.10'), /waits for someone at the TV/);
  const says = (app_health) => whyBehind({ ...tv, app_version: '1.53.8.10', app_health }, '1.53.9.10');
  assert.match(says({ android: '11', updateState: 'waiting_ok' }), /press OK/);
  assert.match(says({ android: '11', updateState: 'ready' }), /Android 11 asks/);
  assert.match(says({ android: '14', updateState: 'ready' }), /by itself/);
  assert.match(says({ android: '14', updateState: 'failed', updateMessage: 'No space' }), /No space/);
  assert.equal(whyBehind({ ...tv, app_version: '1.53.8.10' }, '1.53.8.10'), '');
  assert.ok(!isBehind({ platform: 'Roku TV', app_version: '1.49.5.05' }, '1.53.8.10'));
  assert.ok(!isBehind(tv, ''), 'without an answer from GitHub nothing is old');
});

test('one dead channel on three TVs is one line', () => {
  const dead = (device_id, last_at) => ({ device_id, kind: 'channel', problem_key: 'espn', title: '206 ESPN', detail: 'http 404', times: 2, last_at });
  const groups = groupProblems([
    { device_id: 'a', kind: 'crash', problem_key: 'x', title: 'x', last_at: '2026-12-27T10:00:00Z', times: 1 },
    dead('a', '2026-12-26T10:00:00Z'), dead('b', '2026-12-26T11:00:00Z'), dead('gone', '2026-12-26T09:00:00Z')
  ], [{ id: 'a', name: 'Sala' }, { id: 'b', name: 'Bar' }]);
  assert.equal(groups.length, 2);
  assert.deepEqual(groups[0].tvs, ['Sala', 'Bar', 'A removed TV']);
  assert.equal(groups[0].times, 6);
  assert.equal(groups[0].lastAt, '2026-12-26T11:00:00Z');
  assert.equal(problemsTitle(groups), '1 channel doesn’t play, 1 app crash');
});

// ── The Worker ──────────────────────────────────────────────────────────────
const worker = workerModule.default;
const originalFetch = globalThis.fetch;
afterEach(() => { globalThis.fetch = originalFetch; });
const env = { SUPABASE_URL: 'https://db.example', SUPABASE_SECRET_KEY: 's', SUPABASE_PUBLISHABLE_KEY: 'p' };
const ctx = { waitUntil() {}, passThroughOnException() {} };

/** `answer(path, init)` gives the rows; every write is kept in the returned list. */
function database(answer = () => []) {
  const writes = [];
  globalThis.fetch = async (input, init = {}) => {
    const url = new URL(typeof input === 'string' ? input : input.url);
    const path = decodeURIComponent(url.pathname + url.search);
    const method = init.method || 'GET';
    if (method !== 'GET') writes.push({ method, path, body: init.body ? JSON.parse(init.body) : null });
    if (path.startsWith('/auth/')) return Response.json({ id: 'owner-1' });
    return Response.json(answer(path, method) ?? []);
  };
  return writes;
}
const call = (path, method, body) => worker.fetch(new Request(`https://glzhub.glztech.com${path}`, {
  method, headers: { authorization: 'Bearer t', 'content-type': 'application/json' }, body: body ? JSON.stringify(body) : undefined
}), env, ctx);
const device = { id: 'd1', owner_id: 'owner-1', config_version: 1, app_version: '1.53.8.10' };

test('a problem is stored without links, and the same one again counts up', async () => {
  let known = [];
  const writes = database((path) => path.includes('/devices?token_hash') ? [device] : path.includes('select=id,times') ? known : []);
  const report = { problems: [{ kind: 'channel', key: 'espn', title: '206 ESPN', detail: 'failed https://user:secret@tv.example/live.m3u8' }, { kind: 'other', key: 'x' }] };
  assert.equal((await call('/api/v1/devices/problems', 'POST', report)).status, 200);
  const added = writes.filter((w) => w.method === 'POST');
  assert.equal(added.length, 1);
  assert.equal(added[0].body.detail, 'failed (link)');
  assert.equal(added[0].body.owner_id, 'owner-1');
  known = [{ id: 'p1', times: 4 }];
  writes.length = 0;
  await call('/api/v1/devices/problems', 'POST', report);
  assert.equal(writes[0].method, 'PATCH');
  assert.equal(writes[0].body.times, 5);
  writes.length = 0;
  await call('/api/v1/devices/problems', 'POST', { problems: [{ kind: 'channel', key: 'espn', resolved: true }] });
  assert.deepEqual(writes.map((w) => w.method), ['DELETE']);
  assert.match(writes[0].path, /device_id=eq\.d1&kind=eq\.channel&problem_key=eq\.espn/);
});

test('a heartbeat saves how the update went, only when it changed', async () => {
  let row = device;
  const writes = database((path) => path.includes('/devices?token_hash') ? [row] : []);
  const beat = { appVersion: '1.53.8.10', androidVersion: '11', update: { state: 'waiting_ok', version: '1.53.9.10', message: '' } };
  await call('/api/v1/devices/heartbeat', 'POST', beat);
  const saved = writes.find((w) => w.body?.app_health);
  assert.equal(saved.body.app_health.updateState, 'waiting_ok');
  row = { ...device, app_health: saved.body.app_health };
  writes.length = 0;
  await call('/api/v1/devices/heartbeat', 'POST', beat);
  assert.ok(!writes.some((w) => w.body?.app_health));
});

test('Update all: only the old ones, once, and the oldest apps get a link they understand', async () => {
  const now = new Date().toISOString();
  const writes = database((path) => path.includes('/device_commands') ? [{ device_id: 'waiting', action: 'check_update', payload: { install: true } }]
    : path.includes('/devices?owner_id') ? [
      { id: 'new', platform: 'Android Mobile', app_version: '1.53.8.10-mob', last_seen_at: now },
      { id: 'roku', platform: 'Roku TV', app_version: '1.49.5.05', last_seen_at: now },
      { id: 'waiting', platform: 'Android TV', app_version: '1.49.1.03', last_seen_at: now },
      { id: 'mid', platform: 'Android TV', app_version: '1.48.2.50', last_seen_at: now },
      { id: 'oldest', platform: 'Android TV', app_version: '1.42.6.02-weekly', last_seen_at: '2026-12-01T00:00:00Z' }
    ] : []);
  const answer = await (await call('/api/v1/admin/devices/update-all', 'POST', { latest: '1.53.8.10' })).json();
  assert.deepEqual([answer.queued, answer.later], [2, 1]);
  const rows = writes.find((w) => w.path.includes('/device_commands')).body;
  assert.deepEqual(rows.map((r) => [r.device_id, r.action]), [['mid', 'check_update'], ['oldest', 'install_app']]);
  assert.equal(rows[1].payload.sourceUrl, 'https://github.com/yadielglz/glz-tv/releases/download/v1.53.8.10/GLZ-TV-1.53.8.10.apk');
});

test('a version that is not a version never becomes a download link', async () => {
  const writes = database((path) => path.includes('/devices?id=') ? [{ id: 'd1', app_version: '1.42.6.02' }] : []);
  await call('/api/v1/admin/devices/00000000-0000-0000-0000-000000000001/update-now', 'POST', { latest: '../../evil' });
  assert.equal(writes[0].body[0].action, 'check_update');
});

test('TVs get the backup link of each channel by its number', async () => {
  const lineup = '11111111-1111-1111-1111-111111111111';
  const row = { ...device, assigned_playlist_id: lineup };
  let backups = [];
  database((path) => path.includes('/devices?token_hash') ? [row] : path.includes('backup_url=not.is.null') ? backups : []);
  const config = async () => (await call('/api/v1/devices/config', 'GET')).json();
  const before = await config();
  assert.deepEqual(before.channelFallbacks, {});
  backups = [{ metadata: { tvg_chno: '206', backup_url: 'https://b.example/a,b.m3u8' } }, { metadata: { tvg_chno: '207', backup_url: 'http://plain.example/x' } }];
  const after = await config();
  assert.deepEqual(after.channelFallbacks, { 206: ['https://b.example/a%2Cb.m3u8'] });
  assert.notEqual(after.playlistRevision, before.playlistRevision, 'a new backup has to reach TVs that are already running');
});

test('apps with the old id can only be replaced', () => {
  const tv = (name, app_version, extra = {}) => ({ name, app_version, platform: 'Android TV', last_seen_at: new Date().toISOString(), ...extra });
  const old = tv('Patio', '26.825.09');
  assert.ok(hasOldAppId(old) && hasOldAppId(tv('a', '2026.1016.12')));
  assert.ok(!hasOldAppId(tv('a', '1.42.6.02')) && !hasOldAppId(tv('a', '1.48.100')) && !hasOldAppId(tv('a', '')) && !hasOldAppId(tv('a', '2.01.01.04')));
  assert.ok(!hasOldAppId(tv('Roku', '1.50.1.10', { platform: 'Roku' })));
  assert.deepEqual(replaceableTvs([tv('Cocina', '2.01.01.02'), tv('Bar', '2.01.01.02'), old]).map((d) => d.name), ['Patio', 'Bar', 'Cocina']);
  assert.ok(!replaceNeedsOk(old) && replaceNeedsOk(tv('a', '2.01.01.02')));
  assert.ok(!replaceNeedsOk(tv('a', '2.01.01.02', { last_seen_at: null })));
  assert.match(whyBehind(old, '2.01.01.04'), /Replacing one I have/);
});

test('TVs are listed by location, and a closed one says how it is', () => {
  const row = (site_id, tone, old = false) => ({ device: { site_id }, status: { tone }, on: tone !== 'off', old });
  const sites = [{ id: 's2', name: 'Rivera, Ana' }, { id: 's1', name: 'Gonzalez, Efrain' }, { id: 's3', name: 'Empty' }];
  const groups = locationGroups([row('s2', 'off'), row(null, 'ok'), row('s1', 'bad'), row('s1', 'ok', true), row('s1', 'off'), row('gone', 'off')], sites);
  assert.deepEqual(groups.map((g) => [g.name, g.tone, g.rows.length]), [['Gonzalez, Efrain', 'bad', 3], ['Rivera, Ana', 'off', 1], ['No location', 'ok', 2]]);
  assert.equal(groups[0].facts.map((f) => f.text).join(', '), '3 devices, 2 on, 1 needs help, 1 on an old app');
  assert.equal(groups[1].facts.map((f) => f.text).join(', '), '1 device, all off');
});
