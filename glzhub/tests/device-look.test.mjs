import { test, afterEach } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { TV_ACCENTS, TV_THEMES, accentWith, lookChange, lookNote, lookOf } from '../public/device-look.js';
import { workerModule } from './worker-fixture.mjs';

test('the Hub offers the themes and accents the app has', () => {
  const kotlin = (file) => readFileSync(new URL(`../../app/src/main/java/com/glztv/app/ui/theme/${file}`, import.meta.url), 'utf8');
  const looks = Object.fromEntries([...kotlin('GlzLook.kt').matchAll(/^    ([A-Z]\w+)\(\s*"([a-z]+)", "/gm)].map((m) => [m[1], m[2]]));
  const themes = [...kotlin('GlzLayout.kt').matchAll(/^    [A-Z]\w+\("([a-z]+)", "[^"]+", GlzLook\.(\w+)\)/gm)].map((m) => ({ id: m[1], accent: looks[m[2]] }));
  assert.equal(themes.length, 7);
  assert.deepEqual(TV_THEMES.map(({ id, accent }) => ({ id, accent })), themes);
  assert.deepEqual(TV_ACCENTS.map((a) => a.id).sort(), Object.values(looks).sort());
});

test('the panel shows what the TV has, and a choice it has not picked up yet', () => {
  const tv = { app_version: '1.53.8.20', app_health: { theme: 'tide', accent: 'deep', lookAt: 'A' }, schedule_rules: { look: { theme: 'coqui', accent: 'aqua', at: 'A' } } };
  assert.deepEqual(lookOf(tv), { theme: 'tide', accent: 'deep', waiting: false }, 'changed at the TV after the Hub’s choice');
  assert.equal(lookChange(tv, 'tide', 'deep'), null, 'saving something else leaves the look alone');
  assert.deepEqual(lookChange(tv, 'tide', 'oled'), { theme: 'tide', accent: 'oled' });
  const waiting = { ...tv, schedule_rules: { look: { theme: 'coqui', accent: 'aqua', at: 'B' } } };
  assert.deepEqual(lookOf(waiting), { theme: 'coqui', accent: 'aqua', waiting: true });
  assert.match(lookNote(waiting), /checks in/);
  assert.match(lookNote({ app_version: '1.53.8.15' }), /older/);
  assert.deepEqual(lookOf({}), { theme: '', accent: '', waiting: false });
  assert.deepEqual(lookChange({}, 'tide', ''), { theme: 'tide' });
});

test('a theme brings its accent unless another one was picked', () => {
  assert.equal(accentWith('caribe', 'flamboyan', 'caribe'), 'coral');
  assert.equal(accentWith('caribe', 'flamboyan', 'oled'), 'oled');
  assert.equal(accentWith('', 'tide', ''), 'deep');
});

const worker = workerModule.default;
const originalFetch = globalThis.fetch;
afterEach(() => { globalThis.fetch = originalFetch; });
const env = { SUPABASE_URL: 'https://db.example', SUPABASE_SECRET_KEY: 's', SUPABASE_PUBLISHABLE_KEY: 'p' };
const call = (path, method, body) => worker.fetch(new Request(`https://glzhub.glztech.com${path}`, {
  method, headers: { authorization: 'Bearer t', 'content-type': 'application/json' }, body: JSON.stringify(body)
}), env, { waitUntil() {}, passThroughOnException() {} });

test('a look is stored beside the other rules, and the heartbeat says what the TV has', async () => {
  const device = { id: 'd1', owner_id: 'o', config_version: 1, schedule_rules: { app_type: 'tv' } };
  const writes = [];
  globalThis.fetch = async (input, init = {}) => {
    const path = decodeURIComponent(new URL(typeof input === 'string' ? input : input.url).pathname);
    if (init.method === 'PATCH') writes.push(JSON.parse(init.body));
    return Response.json(path.startsWith('/auth/') ? { id: 'o' } : path.endsWith('/devices') ? [device] : []);
  };
  assert.equal((await call('/api/v1/admin/devices/d1', 'PATCH', { look: { theme: 'tide', accent: 'deep', junk: 1 } })).status, 200);
  const { at, ...look } = writes[0].schedule_rules.look;
  assert.deepEqual(look, { theme: 'tide', accent: 'deep' });
  assert.ok(Date.parse(at));
  assert.equal(writes[0].schedule_rules.app_type, 'tv');
  writes.length = 0;
  assert.notEqual((await call('/api/v1/admin/devices/d1', 'PATCH', { look: { theme: '<b>' } })).status, 200);
  assert.equal(writes.length, 0);
  await call('/api/v1/devices/heartbeat', 'POST', { appVersion: '1.53.8.20', androidVersion: '14', look: { theme: 'tide', accent: 'deep', at } });
  const { theme, accent, lookAt } = writes.find((w) => w.app_health).app_health;
  assert.deepEqual({ theme, accent, lookAt }, { theme: 'tide', accent: 'deep', lookAt: at });
});

test('captions turned on at the TV are saved, unless the TV still has to get newer settings', async () => {
  const device = { id: 'd1', owner_id: 'o', config_version: 7, captions_enabled: false };
  let writes = [];
  globalThis.fetch = async (input, init = {}) => {
    const url = new URL(typeof input === 'string' ? input : input.url);
    if (init.method === 'PATCH') writes.push({ query: url.search, ...JSON.parse(init.body) });
    return Response.json(url.pathname.endsWith('/devices') ? [device] : []);
  };
  const beat = async (captions) => {
    writes = [];
    const { captionsTaken } = await (await call('/api/v1/devices/heartbeat', 'POST', { appVersion: '2.01.01.06', captions })).json();
    return { taken: Boolean(captionsTaken), saved: writes.find((w) => 'captions_enabled' in w) };
  };
  const now = await beat({ enabled: true, configVersion: '7' });
  assert.equal(now.taken, true);
  assert.equal(now.saved.captions_enabled, true);
  assert.match(now.saved.query, /config_version=eq\.7/);
  assert.deepEqual(await beat({ enabled: true, configVersion: '6' }), { taken: false, saved: undefined });
  assert.deepEqual(await beat(undefined), { taken: false, saved: undefined });
});
