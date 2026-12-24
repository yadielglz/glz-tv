import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import ts from "typescript";
import { cleanSchedule } from "../../scripts/build-master-epg.mjs";
import { isStackedSchedule as inBrowser } from "../public/epg-report.js";

const js = ts.transpileModule(readFileSync(new URL("../src/roku-guide.ts", import.meta.url), "utf8"), {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.ESNext }
}).outputText;
const { isStackedSchedule: inWorker } = await import("data:text/javascript;base64," + Buffer.from(js).toString("base64"));

const stamp = (min) => new Date(Date.UTC(2026, 11, 24, 0, min)).toISOString().replace(/[-:T]/g, "").slice(0, 14) + " +0000";
const show = (min, title, length = 30) =>
  `<programme start="${stamp(min)}" stop="${stamp(min + length)}" channel="tbs"><title>${title}</title></programme>`;
const evening = (title) => Array.from({ length: 12 }, (_, i) => show(i * 30, `${title} ${i}`));
const spans = (blocks) => blocks.map((b) => {
  const [start, stop] = [...b.matchAll(/\d{14}/g)].map(([s]) =>
    Date.UTC(+s.slice(0, 4), +s.slice(4, 6) - 1, +s.slice(6, 8), +s.slice(8, 10), +s.slice(10, 12)));
  return { start, stop };
});

test("a channel with two schedules on top of each other is not used", () => {
  const stacked = [...evening("Friends"), ...evening("The Big Bang Theory")];
  assert.deepEqual(cleanSchedule(stacked), []);
  assert.equal(inWorker(spans(stacked)), true);
  assert.equal(inBrowser(spans(stacked)), true);
});

test("exact repeats are dropped and a normal schedule stays, put in order", () => {
  const good = evening("Friends");
  assert.deepEqual(cleanSchedule([...good].reverse().concat(good)), good);
  assert.equal(inWorker(spans(good)), false);
  assert.equal(inBrowser(spans(good)), false);
});

test("one programme running a little long is fine", () => {
  const good = evening("Friends");
  good[3] = show(90, "Game", 45);
  assert.equal(cleanSchedule(good).length, 12);
  assert.equal(inWorker(spans(good)), false);
  assert.equal(inWorker([]), false);
});

test("the Worker doesn't read again what the master feed already contains", async () => {
  const { isInMasterEpg } = await import("data:text/javascript;base64," + Buffer.from(js).toString("base64"));
  assert.ok(isInMasterEpg("https://storage.cablerebel.com/eee/files/utc.xml.gz"));
  assert.ok(isInMasterEpg("https://epgshare01.online/epgshare01/epg_ripper_US2.xml.gz"));
  assert.ok(!isInMasterEpg("https://epgshare01.online/epgshare01/epg_ripper_MX1.xml.gz"));
  assert.ok(!isInMasterEpg("https://example.com/my-guide.xml.gz"));
  assert.ok(!isInMasterEpg("https://github.com/yadielglz/glz-tv/releases/download/epg-live/glz-master-epg.xml.gz"));
});
