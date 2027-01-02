import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import ts from 'typescript';
import { workerModule } from './worker-fixture.mjs';

// Load the centralized Channel Numbering Engine directly without booting the Worker runtime.
const source = readFileSync(new URL('../src/channel-numbering.ts', import.meta.url), 'utf8');
const compiled = ts.transpileModule(source, {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.ESNext }
}).outputText;

const {
  assignPlaylistChannelNumber: assign,
  channelNumberKey: key,
  validatePlaylistNumberBatch: batch,
  planBulkNumbering: plan,
  assignNumberForPlaylist: assignForPlaylist,
  lookupLocalStation: lookup,
  resolvePlaylistNumberingPolicy: resolvePolicy,
  prepareBatchChannelNumbers: prepareBatch,
  summarizeTierUtilization: summarizeTiers,
  defaultNumberPlan,
  localCity,
  normalizeNumberPlan
} = await import('data:text/javascript;base64,' + Buffer.from(compiled).toString('base64'));

const item = (id, number, extra = {}) => ({ id, metadata: { tvg_chno: number, ...extra } });

test('normalizes numeric and OTA legacy aliases', () => {
  assert.equal(key('001102'), '1102');
  assert.equal(key('02-01'), '2.1');
  assert.equal(key(null), '');
});

test('approved national tier ranges assign without overlapping local tier', () => {
  const occupiedSports = Array.from({ length: 15 }, (_, i) => item(String(i), String(1300 + i)));
  assert.equal(assign({ numbering_mode: 'auto', group: 'Sports' }, occupiedSports).tvg_chno, '1315');
  assert.equal(assign({ numbering_mode: 'auto', group: 'Entertainment' }, []).tvg_chno, '1200');
  assert.equal(assign({ numbering_mode: 'auto', group: 'Latino' }, []).tvg_chno, '1250');
  assert.equal(assign({ numbering_mode: 'auto', group: 'International' }, []).tvg_chno, '1275');
  assert.equal(assign({ numbering_mode: 'auto', group: 'Kids' }, []).tvg_chno, '1350');
  assert.equal(assign({ numbering_mode: 'auto', group: 'News' }, []).tvg_chno, '1370');
  assert.equal(assign({ numbering_mode: 'auto', group: 'Premium' }, []).tvg_chno, '1400');
  assert.equal(assign({ numbering_mode: 'auto', group: 'Music' }, []).tvg_chno, '1800');
});

test('local markets use station numbers, PR offset 1150–1174, and no sequential fallback', () => {
  assert.equal(assign({ numbering_mode: 'auto', market_code: 'MIA', ota_major_channel: 10 }, []).tvg_chno, '1110');
  assert.equal(assign({ numbering_mode: 'auto', market_code: 'PR', ota_major_channel: 2 }, [item('a', '1102')]).tvg_chno, '1152');
  assert.equal(assign({ numbering_mode: 'auto', market_code: 'PR', ota_major_channel: 16 }, []).tvg_chno, '1166');
  assert.throws(() => assign({ numbering_mode: 'auto', market_code: 'PR', ota_major_channel: 17 }, []), /outside/);
  assert.throws(() => assign({ numbering_mode: 'auto', market_code: 'PR', ota_major_channel: 20 }, []), /outside/);
  assert.throws(() => assign({ numbering_mode: 'auto', market_code: 'MIA', ota_major_channel: 10, ota_minor_channel: 2 }, []), /subchannel/);
  assert.throws(() => assign({ numbering_mode: 'auto', market_code: 'MIA', ota_major_channel: 10 }, [item('a', '1110')]), /already in use/);
  assert.throws(() => assign({ numbering_mode: 'auto', market_code: 'TPA', ota_major_channel: 55 }, []), /reserved Puerto Rico/);
  assert.throws(() => assign({ numbering_mode: 'auto', market_code: 'TPA', ota_major_channel: 74 }, []), /reserved Puerto Rico/);
  assert.equal(assign({ numbering_mode: 'auto', market_code: 'TPA', ota_major_channel: 75 }, []).tvg_chno, '1175');
});

test('manual override outside allocation, collision and invalid number', () => {
  assert.equal(assign({ numbering_mode: 'manual', tvg_chno: '9999' }, []).number_locked, true);
  assert.throws(() => assign({ numbering_mode: 'manual', tvg_chno: '1102' }, [item('a', '01102')]), /already in use/);
  for (const n of ['999', '10000', '1102.1', '', 'abcd']) {
    assert.throws(() => assign({ numbering_mode: 'manual', tvg_chno: n }, []), /four-digit/);
  }
});

test('ordinary edit preserves old number, avoids locking, and keeps unrelated metadata', () => {
  const current = item('a', '1204', { numbering_mode: 'manual', number_locked: true, user_agent: 'example' });
  const result = assign({ group: 'Kids', tvg_chno: null }, [current], current);
  assert.equal(result.tvg_chno, '1204');
  assert.equal(result.user_agent, 'example');

  const unlocked = item('u', '1205', { numbering_mode: 'auto', number_locked: false });
  const edited = assign({ group: 'Kids', callsign: 'TOON' }, [unlocked], unlocked);
  assert.equal(edited.tvg_chno, '1205');
  assert.equal(edited.number_locked, false);
});

test('explicit auto reset can reallocate, unchanged automatic edits cannot', () => {
  const current = item('a', '1204', { numbering_mode: 'auto' });
  assert.equal(assign({ group: 'Kids' }, [current], current).tvg_chno, '1204');
  assert.equal(assign({ numbering_mode: 'auto', group: 'Kids', numbering_reset: true }, [current], current).tvg_chno, '1350');
});

test('unknown categories, exhausted ranges and malformed modes fail safely', () => {
  assert.throws(() => assign({ numbering_mode: 'auto', group: 'constructor' }, []), /category/);
  assert.throws(
    () => assign({ numbering_mode: 'auto', group: 'Kids' }, Array.from({ length: 20 }, (_, i) => item(String(i), 1350 + i))),
    /full/
  );
  assert.throws(() => assign({ numbering_mode: 'bogus' }, []), /mode/);
});

test('batch rejects internal or existing collisions before writes', () => {
  assert.throws(() => batch([item('a', '2.1'), item('b', '02-01')], []), /already in use/);
  assert.throws(() => batch([item('a', '1102')], [item('b', '1102')]), /already in use/);
  assert.doesNotThrow(() => batch([item('a', '2.1'), item('b', '2.2'), item('c', ''), item('d', '')], []));
});

test('family adjacency stays within range without displacing channels', () => {
  const occupied = [item('a', '1307', { network_family: 'ESPN' }), item('b', '1308')];
  assert.equal(assign({ numbering_mode: 'auto', group: 'Sports', network_family: 'espn' }, occupied).tvg_chno, '1306');
});

test('stale preview rejects a different automatic assignment', () => {
  assert.throws(() => assign({ numbering_mode: 'auto', group: 'Sports', numbering_expected: '1300' }, [item('a', '1300')]), /availability changed/);
  const result = assign({ numbering_mode: 'auto', group: 'Sports', numbering_expected: '1300' }, []);
  assert.equal(result.tvg_chno, '1300');
  assert.equal(result.numbering_expected, undefined);
});

test('bulk migrates identifiable imported locals using station identity, not legacy numbers', () => {
  const items = [
    { ...item('orlando', '1102', { group: 'Local MCO' }), title: 'NBC Orlando' },
    { ...item('atlanta', '135', { group: 'Local ATL' }), title: 'Telemundo Atlanta' },
    { ...item('tampa', '108', { group: 'Tampa Bay' }), title: 'NBC' },
    { ...item('miami', '1510', { group: 'Local MIA', callsign: 'WPLG-TV' }), title: 'Local 10' },
    { ...item('richmond', '1712', { group: 'Local VA', callsign: 'WWBT' }), title: 'NBC' },
    { ...item('pr', '111', { group: 'Local PR' }), title: 'Telemundo Puerto Rico' },
    item('sports', '1121', { group: 'Sports' }),
    item('news', '1180', { group: 'News' })
  ];
  const result = plan(items);
  const expected = { orlando: '1102', atlanta: '1147', tampa: '1108', miami: '1110', richmond: '1112', pr: '1152', sports: '1300', news: '1370' };
  for (const [id, number] of Object.entries(expected)) assert.equal(result.find((x) => x.id === id).proposed, number, id);
  assert.equal(new Set(result.map((x) => x.proposed)).size, result.length);
  assert.equal(result.filter((x) => x.status === 'review').length, 0);
  const unknown = plan([{ ...item('unknown', '1602', { group: 'Local ATL' }), title: 'Unknown station' }])[0];
  assert.equal(unknown.proposed, '1602');
  assert.equal(unknown.status, 'review');
});

test('Puerto Rico special feeds work under generic Locals group and preserve 1150–1174 block', () => {
  const prItems = ['WAPA América', 'Punto2', 'Telemundo Puerto Rico (Alt)', 'Telemundo Puerto Rico'].map((title, i) => ({
    ...item(String(i), String(101 + i), { group: 'Local PR' }),
    title
  }));
  const result = plan(prItems);
  assert.deepEqual(Object.fromEntries(result.map((x) => [x.title, x.proposed])), {
    'Telemundo Puerto Rico': '1152',
    'WAPA América': '1167',
    'Punto2': '1168',
    'Telemundo Puerto Rico (Alt)': '1169'
  });

  const genericGroupPr = assign({ numbering_mode: 'auto', group: 'Locals', numbering_title: 'WAPA América' }, []);
  assert.equal(genericGroupPr.tvg_chno, '1167');
  assert.equal(genericGroupPr.market_code, 'PR');
});

test('subchannels route to review in bulk plan and station title aliases resolve accurately', () => {
  const aliasOnly = plan([{ ...item('alias', '999', { group: 'Locals' }), title: 'NBC 2 Orlando' }])[0];
  assert.equal(aliasOnly.proposed, '1102');
  assert.equal(aliasOnly.status, 'change');

  const standaloneSub = plan([{ ...item('subonly', '104', { group: 'Local MCO' }), title: 'WESH 2.2' }])[0];
  assert.equal(standaloneSub.status, 'review');
  assert.match(standaloneSub.reason, /subchannel/i);

  const colliding = plan([
    { ...item('sub', '1102', { group: 'Local MCO' }), title: 'WESH 2.2 MeTV' },
    { ...item('alias', '999', { group: 'Locals' }), title: 'NBC 2 Orlando' }
  ]);
  assert.equal(colliding.find((r) => r.id === 'alias').proposed, '1102');
  assert.equal(colliding.find((r) => r.id === 'sub').status, 'conflict');
  assert.match(colliding.find((r) => r.id === 'sub').reason, /1102|subchannel/);
});

test('verified station priority claims slot over unverified squatter without losing OTA number', () => {
  const rows = plan([
    { ...item('squatter', '1102', { group: 'Sports' }), title: 'Regional Sports Feed' },
    { ...item('wesh', '1200', { group: 'Local MCO' }), title: 'NBC Orlando' }
  ]);
  assert.equal(rows.find((r) => r.id === 'wesh').proposed, '1102');
  assert.equal(rows.find((r) => r.id === 'squatter').proposed, '1300');
  assert.equal(rows.filter((r) => r.status === 'conflict').length, 0);
});

test('missing_only plan mode preserves valid existing 4-digit numbers and only assigns missing/invalid ones', () => {
  const rows = plan(
    [
      { ...item('keep', '1888', { group: 'Sports' }), title: 'ESPN' },
      { ...item('miss', '', { group: 'Kids' }), title: 'Disney' },
      { ...item('legacy', '42', { group: 'Local MCO' }), title: 'WFTV ABC' }
    ],
    {},
    { planMode: 'missing_only' }
  );
  assert.equal(rows.find((r) => r.id === 'keep').proposed, '1888');
  assert.equal(rows.find((r) => r.id === 'keep').status, 'unchanged');
  assert.equal(rows.find((r) => r.id === 'miss').proposed, '1350');
  assert.equal(rows.find((r) => r.id === 'miss').status, 'change');
  assert.equal(rows.find((r) => r.id === 'legacy').proposed, '1109');
  assert.equal(rows.find((r) => r.id === 'legacy').status, 'change');

  const tiers = summarizeTiers(rows);
  assert.ok(Array.isArray(tiers) && tiers.some((t) => t.id === 'local' && t.used === 1));
});

test('playlist numbering_policy protects curated playlists and allows explicit override of title fallback', () => {
  assert.equal(resolvePolicy({ title: 'GLZ Main List' }), 'curated');
  assert.equal(resolvePolicy({ title: 'Orlando Guests' }), 'regional');
  assert.equal(resolvePolicy({ title: 'GLZ Main List', numbering_policy: 'regional' }), 'regional');
  assert.equal(resolvePolicy({ title: 'Custom List', numbering_policy: 'manual' }), 'manual');

  const current = item('a', '1602', { group: 'Local ATL' });
  assert.equal(assignForPlaylist({ title: 'GLZ Main List' }, { numbering_mode: 'auto', numbering_reset: true }, [current], current).tvg_chno, '1602');
  assert.equal(
    assignForPlaylist({ title: 'Renamed Main', numbering_policy: 'curated' }, { numbering_mode: 'auto', numbering_reset: true }, [current], current).tvg_chno,
    '1602'
  );
});

test('station lookup accepts actual callsigns and rejects contradictory callsigns', () => {
  assert.equal(lookup({ group: 'Local ATL' }, 'Telemundo Atlanta').major, 47);
  assert.equal(lookup({ group: 'Local ATL', callsign: 'WFLA' }, 'Telemundo Atlanta'), null);
});

test('manual overrides remain explicit and locked local exceptions are visible', () => {
  const items = [item('a', '1504', { group: 'Local MIA', number_locked: true }), item('b', '1605', { group: 'Local ATL' })];
  assert.equal(plan(items).find((x) => x.id === 'a').proposed, '1504');
  assert.match(plan(items).find((x) => x.id === 'a').reason, /outside local tier/);
  assert.equal(plan(items, { a: '1104' }).find((x) => x.id === 'a').proposed, '1104');
});

test('prepareBatchChannelNumbers handles collisions and unmapped groups without aborting batch', () => {
  const existing = [item('e1', '1102', { group: 'Local MCO' })];
  const incoming = [
    { id: 'n1', title: 'Duplicate Number Channel', metadata: { tvg_chno: '1102', group: 'Sports' } },
    { id: 'n2', title: 'Unknown Group Channel', metadata: { group: 'Mystery Folder' } },
    { id: 'n3', title: 'Nickelodeon', metadata: { group: 'Kids' } }
  ];
  const stats = prepareBatch(incoming, existing, {
    policy: 'regional',
    autoNumberMissing: true,
    stripProviderCollisions: true
  });
  assert.equal(stats.clearedCollisions, 1);
  assert.equal(stats.autoNumbered, 2);
  assert.equal(stats.needsReview, 1);
  assert.equal(incoming[0].metadata.tvg_chno, '1300');
  assert.equal(incoming[1].metadata.tvg_chno, undefined);
  assert.equal(incoming[2].metadata.tvg_chno, '1350');
});

test('Studio list, bulk approval and station edits use the full selected lineup', async (t) => {
  const playlistId = '11111111-1111-4111-8111-111111111111';
  const items = [
    { ...item('01', '1300', { group: 'Sports', number_locked: true }), title: 'A', playlist_id: playlistId },
    { ...item('02', '99', { group: 'Local ATL' }), title: 'NBC Atlanta', playlist_id: playlistId }
  ];
  const playlist = { id: playlistId, title: 'Atlanta', playlist_items: items.slice(0, 1), item_count: [{ count: 2 }] };
  const env = { SUPABASE_URL: 'https://db.test', SUPABASE_SECRET_KEY: 'test', SUPABASE_PUBLISHABLE_KEY: 'test' };
  let saved, approved, numberPlan;
  const background = [];
  t.mock.method(globalThis, 'fetch', async (url, init = {}) => {
    const { pathname, searchParams } = new URL(url);
    if (pathname === '/auth/v1/user') return Response.json({ id: 'owner' });
    if (pathname === '/rest/v1/playlists') return Response.json([playlist]);
    if (pathname === '/rest/v1/hub_settings') {
      if (init.method !== 'POST' && searchParams.get('key').startsWith('like.')) return Response.json(numberPlan ? [numberPlan] : []);
      if (init.method === 'POST') numberPlan = JSON.parse(init.body);
      else assert.equal(searchParams.get('key'), `in.("channel_number_plan:owner:${playlistId}","channel_number_plan:owner")`);
      return Response.json(numberPlan ? [numberPlan] : []);
    }
    if (pathname === '/rest/v1/playlist_items') {
      if (init.method === 'PATCH') {
        saved = JSON.parse(init.body);
        return Response.json([saved]);
      }
      assert.equal(searchParams.get('playlist_id'), 'eq.' + playlistId);
      const cursor = searchParams.get('id')?.slice(3) || '';
      return Response.json(items.filter((row) => row.id > cursor).slice(0, 1));
    }
    if (pathname.endsWith('/rpc/apply_playlist_channel_numbers')) {
      approved = JSON.parse(init.body);
      return Response.json(approved.p_updates.length);
    }
    throw new Error('Unexpected fetch ' + pathname);
  });
  async function request(path, payload, method = 'POST') {
    const res = await workerModule.default.fetch(new Request('https://hub.test/api/v1/admin/playlists' + path, {
      method,
      headers: { authorization: 'Bearer test', 'content-type': 'application/json' },
      body: payload === undefined ? undefined : JSON.stringify(payload)
    }), env, { waitUntil(task) { background.push(task); } });
    const data = await res.json();
    assert.equal(res.status, 200, JSON.stringify(data));
    return data;
  }
  const listing = await request('', undefined, 'GET');
  assert.equal(listing.playlists[0].playlist_items.length, 2);
  const bulk = '/' + playlistId + '/bulk-numbering';
  const preview = await request(bulk, {});
  assert.equal(preview.channelCount, 2);
  assert.equal(preview.plan.find((row) => row.id === '02').proposed, '1111');
  await request(bulk, { apply: true, token: preview.token });
  assert.equal(approved.p_snapshot.length, 2);
  assert.deepEqual(approved.p_updates, [{ id: '02', number: '1111', mode: 'auto' }]);
  const edit = { title: 'Telemundo Atlanta', metadata: { numbering_mode: 'auto', numbering_reset: true } };
  const suggestion = await request('/' + playlistId + '/number-preview', { itemId: '02', ...edit });
  assert.equal(suggestion.channelNumber, '1147');
  edit.metadata.numbering_expected = suggestion.channelNumber;
  await request('/' + playlistId + '/items/02', edit, 'PATCH');
  assert.equal(saved.metadata.tvg_chno, '1147');
  assert.equal(saved.metadata.numbering_title, undefined);
  // The owner's number plan: a draft only previews, a saved one is what gets applied and what single channels follow.
  const planUrl = '/../number-plan';
  assert.equal((await request(planUrl, undefined, 'GET')).standard, true);
  const draft = { locals: { from: 1201, to: 1269 }, blocks: [] };
  assert.equal((await request(bulk, { numberPlan: draft })).plan.find((row) => row.id === '02').proposed, '1211');
  assert.equal((await request(bulk, { numberPlan: draft, apply: true, token: preview.token })).updated, 1);
  assert.equal(approved.p_updates[0].number, '1111');
  await request(planUrl, { plan: draft }, 'PUT');
  assert.equal(numberPlan.key, 'channel_number_plan:owner');
  assert.equal((await request(bulk, {})).plan.find((row) => row.id === '02').proposed, '1211');
  assert.equal((await request('/' + playlistId + '/number-preview', { itemId: '02', title: edit.title, metadata: { numbering_mode: 'auto', numbering_reset: true } })).channelNumber, '1247');
  numberPlan = null;
  playlist.title = 'GLZ-MAIN-LIST';
  items[0].metadata = { group: 'Entertainment', tvg_chno: '1200' };
  items[1].title = 'A&E (East) US';
  items[1].metadata = { group: 'Entertainment' };
  items.push({ ...item('03', '', { group: 'Entertainment' }), title: 'Animal Planet (East) US', playlist_id: playlistId });
  const main = await request(bulk, {});
  assert.equal(main.changes, 2);
  assert.equal(main.plan.find((row) => row.id === '01').status, 'protected');
  await request(bulk, { apply: true, token: main.token });
  assert.deepEqual(approved.p_updates, [
    { id: '02', number: '1201', mode: 'auto' },
    { id: '03', number: '1202', mode: 'auto' }
  ]);
  await Promise.all(background);
});

// ── The owner's number plan (Hub → Channels → Numbers) ──
const block = (id, from, to, types, picks = []) => ({ id: id.toLowerCase().replaceAll(' ', '-'), name: id, from, to, types, picks });
const named = (title, group, extra = {}) => ({ id: title, title, position: 0, metadata: { group, ...extra } });
const numbersOf = (rows) => Object.fromEntries(rows.map((row) => [row.id, row.proposed]));

test('number plan: locals go first and overlapping blocks fill the numbers around them', () => {
  const numberPlan = normalizeNumberPlan({
    locals: { from: 1101, to: 1169 },
    blocks: [block('Sports Main', 1121, 1134, ['sports'], ['ESPN', 'ESPN 2']), block('Basic', 1134, 1137, ['entertainment']), block('More', 1200, 1249, ['entertainment'])]
  });
  const items = [
    named('FS1', 'Sports'), named('ESPN2 (East) US', 'Sports'), named('ESPN', 'Sports'),
    named('TNT', 'Entertainment'), named('AMC', 'Entertainment'), named('TBS', 'Entertainment'), named('FX', 'Entertainment'),
    named('Telemundo 22', 'Local TPA', { ota_major_channel: 22 }), named('FOX 35', 'Local MCO'), named('ABC 9', 'Local MCO'),
    named('Nick', 'Kids', { tvg_chno: '1123' })
  ];
  const rows = plan(items, {}, { numberPlan });
  const got = numbersOf(rows);
  assert.deepEqual([got['ABC 9'], got['Telemundo 22'], got['FOX 35']], ['1109', '1122', '1135']);
  // 1122 is a local's and 1123 belongs to a channel no block takes, so ESPN 2 goes on to 1124.
  assert.deepEqual([got.ESPN, got['ESPN2 (East) US'], got.FS1], ['1121', '1124', '1125']);
  assert.equal(got.Nick, '1123');
  assert.equal(rows.find((row) => row.id === 'Nick').status, 'review');
  // Basic has 1134, 1136 and 1137 around FOX 35; the fourth channel goes to the next block of its type.
  assert.deepEqual([got.TNT, got.AMC, got.TBS, got.FX].sort(), ['1134', '1136', '1137', '1200']);
  assert.equal(new Set(Object.values(got)).size, items.length);

  const use = Object.fromEntries(summarizeTiers(rows, numberPlan).map((part) => [part.id, [part.used, part.capacity]]));
  // Sports Main has 14 numbers, less the local's 1122, Nick's 1123 and the 1134 that Basic uses.
  assert.deepEqual(use, { local: [3, 69], 'sports-main': [3, 11], basic: [3, 3], more: [1, 50] });

  const moved = items.map((entry) => ({ ...entry, metadata: { ...entry.metadata, tvg_chno: got[entry.id] } }));
  assert.ok(plan(moved, {}, { numberPlan }).every((row) => row.old === row.proposed));
});

test('number plan: hand-set numbers stay, a full block passes on the next free number and says so, and new channels follow the plan', () => {
  const numberPlan = normalizeNumberPlan({ locals: { from: 1101, to: 1169 }, blocks: [block('Tiny', 1500, 1501, ['sports'])] });
  const locked = { ...named('YES', 'Sports'), metadata: { group: 'Sports', tvg_chno: '1500', number_locked: true } };
  const rows = plan([locked, named('ESPN', 'Sports'), named('FS1', 'Sports')], {}, { numberPlan });
  assert.equal(numbersOf(rows).YES, '1500');
  assert.equal(rows.filter((row) => row.proposed === '1501').length, 1);
  const over = rows.find((row) => /Tiny is full/.test(row.reason));
  assert.equal(over.proposed, '1502');
  assert.ok(rows.every((row) => !['review', 'conflict'].includes(row.status)));

  const playlist = { title: 'Lobby', numbering_policy: 'regional', number_plan: numberPlan };
  assert.equal(assignForPlaylist(playlist, { numbering_mode: 'auto', group: 'Sports', numbering_title: 'ESPN' }, [locked]).tvg_chno, '1501');
  assert.throws(() => assignForPlaylist(playlist, { numbering_mode: 'auto', group: 'Kids', numbering_title: 'Nick' }, []), /no block takes kids/);
  const incoming = [named('ESPN', 'Sports')];
  prepareBatch(incoming, [locked], { policy: 'regional', autoNumberMissing: true, stripProviderCollisions: true, numberPlan });
  assert.equal(incoming[0].metadata.tvg_chno, '1501');
});

test('number plan: blocks on top of each other leave nobody without a number', () => {
  // Sports may use 1500 to 1509 and comes first; Kids only has 1500 to 1502.
  const numberPlan = normalizeNumberPlan({ locals: { from: 1101, to: 1169 }, blocks: [
    { ...block('Sports', 1500, 1509, ['sports']), picks: ['ESPN', 'FS1', 'YES', 'SNY'] }, block('Kids', 1500, 1502, ['kids'])
  ] });
  const at = (title, group, number) => ({ ...named(title, group), metadata: { group, tvg_chno: number, numbering_mode: 'auto' } });
  const items = [at('ESPN', 'Sports', '1600'), at('FS1', 'Sports', '1601'), at('YES', 'Sports', '1602'), at('SNY', 'Sports', '1603'), at('Nick', 'Kids', '1501'), at('Boomerang', 'Kids', '1502')];
  const rows = plan(items, {}, { numberPlan });
  const got = numbersOf(rows);
  assert.deepEqual(got, { ESPN: '1500', FS1: '1503', YES: '1504', SNY: '1505', Nick: '1501', Boomerang: '1502' });
  assert.ok(rows.every((row) => row.status === 'change' || row.status === 'unchanged'));
});

test('number plan: the standard blocks give what the fixed ranges gave, and a bad plan is refused', () => {
  const items = [named('ESPN', 'Sports'), named('TNT', 'Entertainment'), named('CNN', 'News'), named('FOX 35', 'Local MCO'), named('HBO', 'Premium'), named('Nick', 'Kids')];
  assert.deepEqual(numbersOf(plan(items, {}, { numberPlan: defaultNumberPlan() })), numbersOf(plan(items)));
  const locals = { from: 1101, to: 1169 };
  assert.throws(() => normalizeNumberPlan({ locals: { from: 1101, to: 1269 }, blocks: [] }), /within one hundred/);
  assert.throws(() => normalizeNumberPlan({ locals, blocks: [block('A', 1300, 1200, [])] }), /higher than the last/);
  assert.throws(() => normalizeNumberPlan({ locals, blocks: [block('A', 99, 1200, [])] }), /four digits/);
  assert.throws(() => normalizeNumberPlan({ locals, blocks: [block('', 1200, 1210, [])] }), /name/);
  const clean = normalizeNumberPlan({ locals, blocks: [block('A', 1200, 1210, ['sports', 'local', 'x'], ['ESPN', 'espn'], 1), { ...block('A', 1300, 1310, []), picks: ['ESPN'] }] });
  assert.deepEqual(clean.blocks[0].types, ['sports']);
  assert.deepEqual(clean.blocks.map((entry) => entry.picks), [['ESPN'], []]);
  assert.notEqual(clean.blocks[0].id, clean.blocks[1].id);
});

test('number plan: a group of your own gets a block, and moving a channel to another group moves its number', () => {
  const numberPlan = normalizeNumberPlan({ locals: { from: 1101, to: 1169 }, blocks: [
    block('Basic', 1200, 1249, ['entertainment']),
    { ...block('Premium Ent', 1300, 1309, []), groups: ['Premium Entertainment'] },
    block('Movies', 1400, 1449, ['premium'])
  ] });
  // Numbered before as entertainment, then put in the new group.
  const hbo = named('HBO', 'premium  entertainment', { tvg_chno: '1201', numbering_mode: 'auto', numbering_category: 'entertainment' });
  const tnt = named('TNT', 'Entertainment', { tvg_chno: '1200', numbering_mode: 'auto', numbering_category: 'entertainment' });
  assert.deepEqual(numbersOf(plan([hbo, tnt], {}, { numberPlan })), { HBO: '1300', TNT: '1200' });

  // Without a block for the group, its name still says more than the type saved before.
  const noGroup = normalizeNumberPlan({ ...numberPlan, blocks: numberPlan.blocks.map((entry) => ({ ...entry, groups: [] })) });
  const moved = plan([hbo], {}, { numberPlan: noGroup })[0];
  assert.deepEqual([moved.proposed, moved.inferredMeta.numbering_category], ['1400', 'premium']);

  // A type somebody chose comes first, and one saved earlier still helps where the group says nothing.
  const chosen = { ...hbo, metadata: { ...hbo.metadata, numbering_category_set: true } };
  assert.equal(numbersOf(plan([chosen], {}, { numberPlan })).HBO, '1200');
  assert.equal(numbersOf(plan([named('ION', 'US', { numbering_category: 'entertainment' })], {}, { numberPlan })).ION, '1200');
  const picked = plan([hbo], {}, { numberPlan, metaOverrides: { [hbo.id]: { numbering_category: 'entertainment' } } })[0];
  assert.deepEqual([picked.proposed, picked.inferredMeta.numbering_category_set], ['1200', true]);
});

test('number plan: the master, with locals of several cities, follows the plan and its locals keep their numbers', () => {
  const numberPlan = normalizeNumberPlan({ locals: { from: 1100, to: 1199 }, blocks: [block('Kids', 1110, 1119, ['kids']), block('Movies', 1200, 1249, ['premium'])] });
  const items = [
    named('NBC Orlando', 'Local MCO', { callsign: 'WESH-DT', tvg_chno: '1102' }),
    named('CBS Orlando', 'Local MCO', { callsign: 'WKMG-DT', tvg_chno: '1106' }),
    named('FOX Tampa Bay', 'Tampa Bay', { callsign: 'WTVT-DT', tvg_chno: '1313' }),
    named('CBS', 'Local VA', { callsign: 'WTVR-DT', tvg_chno: '1706' }),
    named('WAPA América', 'Local PR', { callsign: 'WAPAA', tvg_chno: '1110' }),
    named('Boomerang', 'Kids', { tvg_chno: '1172' }),
    named('HBO', 'Premium', { tvg_chno: '1402' })
  ];
  assert.deepEqual(numbersOf(plan(items, {}, { numberPlan })), {
    'NBC Orlando': '1102', 'CBS Orlando': '1106', 'FOX Tampa Bay': '1313', CBS: '1706', 'WAPA América': '1110', Boomerang: '1111', HBO: '1200'
  });
  const added = plan([...items, named('FOX Miami', 'Local MIA', { callsign: 'WSVN-DT' })], {}, { numberPlan }).find((row) => row.title === 'FOX Miami');
  assert.equal(added.status, 'review');
  assert.match(added.reason, /several cities/);
});

const city = (name, key, from, to, extra = {}) => ({ id: key.toLowerCase(), name, city: key, from, to, ...extra });

test('number plan: a city gets its own block, and the cities without one stay together', () => {
  const numberPlan = normalizeNumberPlan({ locals: { from: 1002, to: 1080 }, blocks: [city('Local PR', 'PR', 1500, 1524), block('Sports', 1050, 1060, ['sports'])] });
  const items = [
    named('Telemundo PR', 'Local PR', { market_code: 'PR', tvg_chno: '1052' }), named('Telemundo PR', 'Local PR', { tvg_chno: '1062' }),
    named('TeleOnce Puerto Rico', 'Local PR'), named('Punto2', 'Local PR'), named('WAPA 2 Deportes', 'Local PR'),
    named('NBC', 'Local MCO', { callsign: 'WESH-DT' }), named('ION', 'Local MCO', { callsign: 'WOPX-DT' }), named('ESPN', 'Sports')
  ].map((entry, at) => ({ ...entry, id: String(at) }));
  const rows = plan(items, {}, { numberPlan });
  const got = numbersOf(rows);
  // By antenna; the second Telemundo and the subchannel take free numbers that no station needs.
  assert.deepEqual([got[0], got[2], got[3]], ['1502', '1511', '1518']);
  assert.deepEqual([got[1], got[4]].sort(), ['1500', '1501']);
  // Orlando may use 1056 now that Puerto Rico isn't there.
  assert.deepEqual([got[5], got[6], got[7]], ['1002', '1056', '1050']);
  assert.deepEqual([...new Set(rows.filter((row) => row.city === 'PR').map((row) => row.tierId))], ['pr']);
  assert.ok(rows.every((row) => row.status === 'change' || row.status === 'unchanged'));
  const settled = items.map((entry) => ({ ...entry, metadata: { ...entry.metadata, ...rows.find((row) => row.id === entry.id).inferredMeta, tvg_chno: got[entry.id] } }));
  assert.ok(plan(settled, {}, { numberPlan }).every((row) => row.old === row.proposed), 'a second time moves nothing');
});

test('number plan: a city nobody listed is found by its group, and can go one after another', () => {
  assert.deepEqual(['Local TX', 'locals - tx', 'TX Locals', 'Locals', 'Tampa Bay', 'Sports'].map((group) => localCity({ group })), ['TX', 'TX', 'TX', '', 'TPA', '']);
  const items = [named('FOX 4', 'Local TX'), named('NBC 5', 'Local TX'), named('WFAA ABC 8', 'Local TX'), named('CBS 11', 'Local TX')];
  const antenna = normalizeNumberPlan({ locals: { from: 1101, to: 1199 }, blocks: [city('Local TX', 'local tx', 1800, 1830)] });
  assert.equal(antenna.blocks[0].city, 'TX');
  assert.deepEqual(numbersOf(plan(items, {}, { numberPlan: antenna })), { 'FOX 4': '1804', 'NBC 5': '1805', 'WFAA ABC 8': '1808', 'CBS 11': '1811' });
  const inOrder = normalizeNumberPlan({ locals: { from: 1101, to: 1199 }, blocks: [city('Local TX', 'TX', 1101, 1110, { antenna: false, picks: ['CBS 11', 'NBC 5'] })] });
  const got = numbersOf(plan(items, {}, { numberPlan: inOrder }));
  assert.deepEqual([got['CBS 11'], got['NBC 5'], got['FOX 4'], got['WFAA ABC 8']], ['1101', '1102', '1103', '1104']);
  assert.throws(() => normalizeNumberPlan({ locals: { from: 1101, to: 1199 }, blocks: [city('A', 'TX', 1200, 1210), city('B', 'Local TX', 1300, 1310)] }), /two blocks/);
  const tiny = normalizeNumberPlan({ locals: { from: 1101, to: 1199 }, blocks: [city('Local TX', 'TX', 1101, 1102)] });
  assert.match(plan(items, {}, { numberPlan: tiny }).find((row) => row.status === 'review').reason, /Local TX is full/);
});

test('number plan: with a block for each city the master gets organized too, and hand-set numbers stay', () => {
  const numberPlan = normalizeNumberPlan({ locals: { from: 1100, to: 1199 }, blocks: [city('Local ATL', 'ATL', 1600, 1699), city('Local VA', 'RIC', 1700, 1799)] });
  const items = [
    named('CBS Orlando', 'Local MCO', { callsign: 'WKMG-DT', tvg_chno: '1106' }), named('CBS Richmond', 'Local VA', { callsign: 'WTVR-DT', tvg_chno: '1906' }),
    named('FOX Atlanta', 'Local ATL', { callsign: 'WAGA-DT' }), named('ABC Atlanta', 'Local ATL', { callsign: 'WSB-DT', tvg_chno: '1147', number_locked: true })
  ];
  assert.deepEqual(numbersOf(plan(items, {}, { numberPlan })), { 'CBS Orlando': '1106', 'CBS Richmond': '1706', 'FOX Atlanta': '1605', 'ABC Atlanta': '1147' });
  const playlist = { title: 'M', numbering_policy: 'regional', number_plan: numberPlan };
  assert.equal(assignForPlaylist(playlist, { numbering_mode: 'auto', group: 'Local VA', callsign: 'WWBT-DT', numbering_title: 'NBC' }, items).tvg_chno, '1712');
});

test('a lineup can have its own numbers, and goes back to the shared ones', async (t) => {
  const store = new Map();
  const lineup = 'aaaaaaaa-0000-4000-8000-000000000001';
  t.mock.method(globalThis, 'fetch', async (url, init = {}) => {
    const { pathname, searchParams } = new URL(url);
    if (pathname === '/auth/v1/user') return Response.json({ id: 'owner' });
    if (pathname === '/rest/v1/playlists') return Response.json(searchParams.get('id') === `eq.${lineup}` ? [{ id: lineup }] : []);
    const key = searchParams.get('key');
    if (init.method === 'POST') { const row = JSON.parse(init.body); store.set(row.key, row); return Response.json([row]); }
    if (init.method === 'DELETE') { store.delete(key.slice(3)); return Response.json([]); }
    assert.equal(key, 'like.channel_number_plan:owner*');
    return Response.json([...store.values()]);
  });
  const call = async (method, data) => {
    const response = await workerModule.default.fetch(new Request('https://hub.test/api/v1/admin/number-plan', { method, headers: { authorization: 'Bearer x', 'content-type': 'application/json' }, body: data && JSON.stringify(data) }),
      { SUPABASE_URL: 'https://db.test', SUPABASE_SECRET_KEY: 's', SUPABASE_PUBLISHABLE_KEY: 'p' }, { waitUntil() {} });
    return { status: response.status, ...(await response.json()) };
  };
  const shared = { locals: { from: 1101, to: 1169 }, blocks: [] };
  const own = { locals: { from: 1201, to: 1269 }, blocks: [] };
  await call('PUT', { plan: shared });
  assert.equal((await call('PUT', { plan: own, playlistId: lineup })).status, 200);
  assert.equal((await call('PUT', { plan: own, playlistId: 'someone-elses' })).status, 404);
  const both = await call('GET');
  assert.deepEqual([both.plan.locals.from, both.own[lineup].locals.from, Object.keys(both.own).length], [1101, 1201, 1]);
  await call('PUT', { plan: null, playlistId: lineup });
  assert.deepEqual((await call('GET')).own, {});
  assert.equal((await call('PUT', { plan: null })).status, 400, 'the shared plan is never emptied');
});
