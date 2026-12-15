import { test } from 'node:test';
import assert from 'node:assert/strict';
import { workerModule } from './worker-fixture.mjs';

const { assignPlaylistChannelNumber: assign, channelNumberKey: key, validatePlaylistNumberBatch: batch, planBulkNumbering: plan, assignNumberForPlaylist: assignForPlaylist, lookupLocalStation: lookup } = workerModule;
const item = (id, number, extra = {}) => ({ id, metadata: { tvg_chno: number, ...extra } });
test('normalizes numeric and OTA legacy aliases', () => {
  assert.equal(key('001102'), '1102');
  assert.equal(key('02-01'), '2.1');
  assert.equal(key(null), '');
});
test('automatic sports allocation skips occupied numbers and excludes local tier', () => {
  const occupied = Array.from({length: 15}, (_, i) => item(String(i), String(1300+i)));
  assert.equal(assign({numbering_mode:'auto', group:'Sports'}, occupied).tvg_chno, '1315');
});
test('local markets use station numbers, PR offset, and no sequential fallback', () => {
  assert.equal(assign({numbering_mode:'auto', market_code:'MIA', ota_major_channel:10}, []).tvg_chno,'1110');
  assert.equal(assign({numbering_mode:'auto', market_code:'PR', ota_major_channel:2}, [item('a','1102')]).tvg_chno,'1152');
  assert.throws(() => assign({numbering_mode:'auto', market_code:'PR', ota_major_channel:20}, []), /outside/);
  assert.throws(() => assign({numbering_mode:'auto', market_code:'MIA', ota_major_channel:10, ota_minor_channel:2}, []), /subchannel/);
  assert.throws(() => assign({numbering_mode:'auto', market_code:'MIA', ota_major_channel:10}, [item('a','1110')]), /already in use/);
  assert.throws(() => assign({numbering_mode:'auto', market_code:'TPA', ota_major_channel:55}, []), /reserved Puerto Rico/);
});
test('manual override outside allocation, collision and invalid number', () => {
  assert.equal(assign({numbering_mode:'manual', tvg_chno:'9999'}, []).number_locked,true);
  assert.throws(() => assign({numbering_mode:'manual', tvg_chno:'1102'}, [item('a','01102')]), /already in use/);
  for (const n of ['999', '10000', '1102.1', '', 'abcd']) assert.throws(() => assign({numbering_mode:'manual',tvg_chno:n}, []), /four-digit/);
});
test('ordinary edit preserves old number and unrelated metadata', () => {
  const current = item('a','1204',{numbering_mode:'manual',number_locked:true,user_agent:'example'});
  const result = assign({group:'Kids',tvg_chno:null}, [current],current);
  assert.equal(result.tvg_chno,'1204');
  assert.equal(result.user_agent,'example');
});
test('explicit auto reset can reallocate, unchanged automatic edits cannot', () => {
  const current = item('a','1204',{numbering_mode:'auto'});
  assert.equal(assign({group:'Kids'},[current],current).tvg_chno,'1204');
  assert.equal(assign({numbering_mode:'auto',group:'Kids',numbering_reset:true},[current],current).tvg_chno,'1350');
});
test('unknown categories, exhausted ranges and malformed modes fail safely', () => {
  assert.throws(() => assign({numbering_mode:'auto',group:'constructor'},[]), /category/);
  assert.throws(() => assign({numbering_mode:'auto',group:'Kids'},Array.from({length:20},(_,i)=>item(String(i),1350+i))), /full/);
  assert.throws(() => assign({numbering_mode:'bogus'},[]), /mode/);
});
test('batch rejects internal or existing collisions before writes', () => {
  assert.throws(() => batch([item('a','2.1'),item('b','02-01')],[]), /already in use/);
  assert.throws(() => batch([item('a','1102')],[item('b','1102')]), /already in use/);
  assert.doesNotThrow(() => batch([item('a','2.1'),item('b','2.2'),item('c',''),item('d','')],[]));
});

test('family adjacency stays within range without displacing channels', () => {
  const occupied = [item('a','1307',{network_family:'ESPN'}),item('b','1308')];
  assert.equal(assign({numbering_mode:'auto',group:'Sports',network_family:'espn'},occupied).tvg_chno,'1306');
});
test('stale preview rejects a different automatic assignment', () => {
  assert.throws(() => assign({numbering_mode:'auto',group:'Sports',numbering_expected:'1300'},[item('a','1300')]),/availability changed/);
  const result = assign({numbering_mode:'auto',group:'Sports',numbering_expected:'1300'},[]);
  assert.equal(result.tvg_chno,'1300');
  assert.equal(result.numbering_expected,undefined);
});

test('bulk migrates identifiable imported locals using station identity, not legacy numbers', () => {
  const items = [
    {...item('orlando','1102',{group:'Local MCO'}),title:'NBC Orlando'},
    {...item('atlanta','135',{group:'Local ATL'}),title:'Telemundo Atlanta'},
    {...item('tampa','108',{group:'Tampa Bay'}),title:'NBC'},
    {...item('miami','1510',{group:'Local MIA',callsign:'WPLG-TV'}),title:'Local 10'},
    {...item('richmond','1712',{group:'Local VA',callsign:'WWBT'}),title:'NBC'},
    {...item('pr','111',{group:'Local PR'}),title:'Telemundo Puerto Rico'},
    item('sports','1121',{group:'Sports'}),
    item('news','1180',{group:'News'})
  ];
  const result = plan(items);
  const expected = {orlando:'1102',atlanta:'1147',tampa:'1108',miami:'1110',richmond:'1112',pr:'1152',sports:'1300',news:'1370'};
  for (const [id,number] of Object.entries(expected)) assert.equal(result.find(x=>x.id===id).proposed,number,id);
  assert.equal(new Set(result.map(x=>x.proposed)).size,result.length);
  assert.equal(result.filter(x=>x.status==='review').length,0);
  const unknown = plan([{...item('unknown','1602',{group:'Local ATL'}),title:'Unknown station'}])[0];
  assert.equal(unknown.proposed,'1602');
  assert.equal(unknown.status,'review');
});
test('Puerto Rico special feeds have distinct reserved numbers', () => {
  const result = plan(['WAPA América','Punto2','Telemundo Puerto Rico (Alt)','Telemundo Puerto Rico'].map((title,i)=>({...item(String(i),String(101+i),{group:'Local PR'}),title})));
  assert.deepEqual(Object.fromEntries(result.map(x=>[x.title,x.proposed])),{'Telemundo Puerto Rico':'1152','WAPA América':'1167','Punto2':'1168','Telemundo Puerto Rico (Alt)':'1169'});
  assert.throws(()=>assign({numbering_mode:'auto',market_code:'PR',ota_major_channel:17},[]),/outside/);
});
test('main playlist preserves curated numbers even during automatic reset', () => {
  const current=item('a','1602',{group:'Local ATL'});
  assert.equal(assignForPlaylist({title:'GLZ Main List'},{numbering_mode:'auto',numbering_reset:true},[current],current).tvg_chno,'1602');
});
test('station lookup accepts actual callsigns and rejects contradictory callsigns', () => {
  assert.equal(lookup({group:'Local ATL'},'Telemundo Atlanta').major,47);
  assert.equal(lookup({group:'Local ATL',callsign:'WFLA'},'Telemundo Atlanta'),null);
});
test('manual overrides remain explicit and locked local exceptions are visible', () => {
  const items=[item('a','1504',{group:'Local MIA',number_locked:true}),item('b','1605',{group:'Local ATL'})];
  assert.equal(plan(items).find(x=>x.id==='a').proposed,'1504');
  assert.match(plan(items).find(x=>x.id==='a').reason,/outside local tier/);
  assert.equal(plan(items,{a:'1104'}).find(x=>x.id==='a').proposed,'1104');
});

test('Studio list, bulk approval and station edits use the full selected lineup', async (t) => {
  const playlistId = '11111111-1111-4111-8111-111111111111';
  const items = [
    { ...item('01', '1300', { group: 'Sports', number_locked: true }), title: 'A', playlist_id: playlistId },
    { ...item('02', '99', { group: 'Local ATL' }), title: 'NBC Atlanta', playlist_id: playlistId }
  ];
  const playlist = { id: playlistId, title: 'Atlanta', playlist_items: items.slice(0, 1), item_count: [{ count: 2 }] };
  const env = { SUPABASE_URL: 'https://db.test', SUPABASE_SECRET_KEY: 'test', SUPABASE_PUBLISHABLE_KEY: 'test' };
  let saved, approved;
  const background = [];
  t.mock.method(globalThis, 'fetch', async (url, init = {}) => {
    const { pathname, searchParams } = new URL(url);
    if (pathname === '/auth/v1/user') return Response.json({ id: 'owner' });
    if (pathname === '/rest/v1/playlists') return Response.json([playlist]);
    if (pathname === '/rest/v1/playlist_items') {
      if (init.method === 'PATCH') {
        saved = JSON.parse(init.body);
        return Response.json([saved]);
      }
      assert.equal(searchParams.get('playlist_id'), 'eq.' + playlistId);
      const cursor = searchParams.get('id')?.slice(3) || '';
      return Response.json(items.filter(row => row.id > cursor).slice(0, 1));
    }
    if (pathname.endsWith('/rpc/apply_playlist_channel_numbers')) {
      approved = JSON.parse(init.body);
      return Response.json(approved.p_updates.length);
    }
    throw new Error('Unexpected fetch ' + pathname);
  });
  async function request(path, payload, method = 'POST') {
    const res = await workerModule.default.fetch(new Request('https://hub.test/api/v1/admin/playlists' + path, {
      method, headers: { authorization: 'Bearer test', 'content-type': 'application/json' }, body: JSON.stringify(payload)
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
  assert.equal(preview.plan.find(row => row.id === '02').proposed, '1111');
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
  playlist.title = 'GLZ-MAIN-LIST';
  items[0].metadata = { group: 'Entertainment', tvg_chno: '1200' };
  items[1].title = 'A&E (East) US';
  items[1].metadata = { group: 'Entertainment' };
  items.push({ ...item('03', '', { group: 'Entertainment' }), title: 'Animal Planet (East) US', playlist_id: playlistId });
  const main = await request(bulk, {});
  assert.equal(main.changes, 2);
  assert.equal(main.plan.find(row => row.id === '01').status, 'protected');
  await request(bulk, { apply: true, token: main.token });
  assert.deepEqual(approved.p_updates, [
    { id: '02', number: '1201', mode: 'auto' },
    { id: '03', number: '1202', mode: 'auto' }
  ]);
  await Promise.all(background);
});
