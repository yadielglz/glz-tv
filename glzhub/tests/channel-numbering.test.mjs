import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import ts from 'typescript';

// Isolate pure numbering functions without loading the Worker or its dependencies.
const source = readFileSync(new URL('../src/index.ts', import.meta.url), 'utf8');
const start = source.indexOf('export function channelNumberKey(');
const end = source.indexOf('async function bulkPlaylistNumbering(', start);
const comparator = source.slice(source.indexOf('function parsePlaylistChannelNumberKey('), source.indexOf('function sortPlaylistItemsInRecord('));
assert.ok(start >= 0 && end > start);
const compiled = ts.transpileModule(comparator + source.slice(start, end), {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.ESNext }
}).outputText;
const { assignPlaylistChannelNumber: assign, channelNumberKey: key, validatePlaylistNumberBatch: batch, planBulkNumbering: plan } =
  await import('data:text/javascript;base64,' + Buffer.from(compiled).toString('base64'));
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
test('all local markets share 11XX and handle collisions', () => {
  assert.equal(assign({numbering_mode:'auto', market_code:'MIA', ota_major_channel:10}, []).tvg_chno,'1110');
  assert.equal(assign({numbering_mode:'auto', market_code:'PR', ota_major_channel:20}, []).tvg_chno,'1120');
  assert.equal(assign({numbering_mode:'auto', market_code:'MIA', ota_major_channel:10, ota_minor_channel:2}, [item('a','1110')]).tvg_chno,'1100');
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

test('bulk migrates imported locals into 11XX without requiring OTA metadata', () => {
  const items = [
    item('orlando','1102',{group:'Local MCO'}),
    item('atlanta','1602',{group:'Local ATL'}),
    item('tampa','1308',{group:'Tampa Bay'}),
    item('miami','1510',{group:'Local MIA'}),
    item('richmond','1712',{group:'Local VA'}),
    item('pr','1152',{group:'Local PR'}),
    item('sports','1121',{group:'Sports'}),
    item('news','1180',{group:'News'})
  ];
  const result = plan(items);
  for (const id of ['orlando','atlanta','tampa','miami','richmond','pr']) assert.match(result.find(x=>x.id===id).proposed,/^11\d{2}$/);
  assert.equal(result.find(x=>x.id==='orlando').proposed,'1102');
  assert.equal(result.find(x=>x.id==='pr').proposed,'1152');
  assert.equal(result.find(x=>x.id==='sports').proposed,'1300');
  assert.equal(result.find(x=>x.id==='news').proposed,'1370');
  assert.equal(new Set(result.map(x=>x.proposed)).size,result.length);
});
test('manual overrides remain explicit and locked local exceptions are visible', () => {
  const items=[item('a','1504',{group:'Local MIA',number_locked:true}),item('b','1605',{group:'Local ATL'})];
  assert.equal(plan(items).find(x=>x.id==='a').proposed,'1504');
  assert.match(plan(items).find(x=>x.id==='a').reason,/outside local tier/);
  assert.equal(plan(items,{a:'1104'}).find(x=>x.id==='a').proposed,'1104');
});
