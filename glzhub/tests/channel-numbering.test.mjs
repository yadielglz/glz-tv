import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import ts from 'typescript';

// Isolate pure numbering functions without loading the Worker or its dependencies.
const source = readFileSync(new URL('../src/index.ts', import.meta.url), 'utf8');
const start = source.indexOf('export function channelNumberKey(');
const end = source.indexOf('async function addPlaylistItem(', start);
assert.ok(start >= 0 && end > start);
const compiled = ts.transpileModule(source.slice(start, end), {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.ESNext }
}).outputText;
const { assignPlaylistChannelNumber: assign, channelNumberKey: key, validatePlaylistNumberBatch: batch } =
  await import('data:text/javascript;base64,' + Buffer.from(compiled).toString('base64'));
const item = (id, number, extra = {}) => ({ id, metadata: { tvg_chno: number, ...extra } });
test('normalizes numeric and OTA legacy aliases', () => {
  assert.equal(key('001102'), '1102');
  assert.equal(key('02-01'), '2.1');
  assert.equal(key(null), '');
});
test('automatic allocation skips occupied and reserved numbers', () => {
  const occupied = Array.from({length: 15}, (_, i) => item(String(i), String(1120+i)));
  assert.equal(assign({numbering_mode:'auto', group:'Sports'}, occupied).tvg_chno, '1136');
});
test('OTA preserves major, handles market bounds and secondary feeds', () => {
  assert.equal(assign({numbering_mode:'auto', market_code:'MIA', ota_major_channel:10}, []).tvg_chno,'1510');
  assert.throws(() => assign({numbering_mode:'auto', market_code:'PR', ota_major_channel:20}, []), /outside/);
  assert.throws(() => assign({numbering_mode:'auto', market_code:'MIA', ota_major_channel:10, ota_minor_channel:2}, []), /subchannel/);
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
  assert.equal(assign({numbering_mode:'auto',group:'Kids',numbering_reset:true},[current],current).tvg_chno,'1170');
});
test('unknown categories, exhausted ranges and malformed modes fail safely', () => {
  assert.throws(() => assign({numbering_mode:'auto',group:'constructor'},[]), /category/);
  assert.throws(() => assign({numbering_mode:'auto',group:'Kids'},Array.from({length:10},(_,i)=>item(String(i),1170+i))), /full/);
  assert.throws(() => assign({numbering_mode:'bogus'},[]), /mode/);
});
test('batch rejects internal or existing collisions before writes', () => {
  assert.throws(() => batch([item('a','2.1'),item('b','02-01')],[]), /already in use/);
  assert.throws(() => batch([item('a','1102')],[item('b','1102')]), /already in use/);
  assert.doesNotThrow(() => batch([item('a','2.1'),item('b','2.2'),item('c',''),item('d','')],[]));
});

test('family adjacency stays within range without displacing channels', () => {
  const occupied = [item('a','1127',{network_family:'ESPN'}),item('b','1128')];
  assert.equal(assign({numbering_mode:'auto',group:'Sports',network_family:'espn'},occupied).tvg_chno,'1126');
});
test('stale preview rejects a different automatic assignment', () => {
  assert.throws(() => assign({numbering_mode:'auto',group:'Sports',numbering_expected:'1120'},[item('a','1120')]),/availability changed/);
  const result = assign({numbering_mode:'auto',group:'Sports',numbering_expected:'1120'},[]);
  assert.equal(result.tvg_chno,'1120');
  assert.equal(result.numbering_expected,undefined);
});
