import test from "node:test";
import assert from "node:assert/strict";
import { workerModule } from "./worker-fixture.mjs";
import { MASTER_EPG_SOURCES } from "../../scripts/build-master-epg.mjs";
import { findTwins, guideReader } from "../public/guide-twins.js";
import { isStackedSchedule } from "../public/epg-report.js";

const channel = (id, name) => ({ id, names: [name], now: "Something" });
// Names as the sources spell them, with others around so that common words weigh little.
const guide = [
  channel("NESN+.New.England.Sports.Network.Plus.us2", "NESN+ New England Sports Network Plus"),
  channel("new.england.sports.network.us", "New England Sports Network US"),
  channel("Ecuavisa.International.us2", "Ecuavisa International"),
  channel("Canal.Ecuavisa.(Ecuador).ec", "Canal Ecuavisa (Ecuador)"),
  channel("ESPN.5.mx", "ESPN 5"), channel("Canal.5.de.México.(XHGC).mx", "Canal 5 de México (XHGC)"),
  channel("Tr3s:.MTV,.Musica.y.Mas.us2", "Tr3s: MTV, Musica y Mas"), channel("Nick.Music.us2", "Nick Music"),
  channel("WABC.us", "ABC"), channel("tnt.west.us", "TNT West"), channel("tnt.east.us", "TNT East"), channel("TNT.HD.us2", "TNT HD"),
  ...Array.from({ length: 60 }, (_, i) => channel(`filler${i}.us`, `Sports Music ${i + 100}`))
];
const item = (title, tvg_id, more = {}) => ({ title, metadata: { tvg_id, ...more } });
const twin = (...args) => { const one = item(...args); return findTwins([one], guide).get(one); };
const ids = (found) => found.options.map((option) => option.id);

test("the same name under another ID is matched by itself", () => {
  assert.equal(twin("New England Sports Network Plus", "new.england.sports.network.plus.us").clear.id, "NESN+.New.England.Sports.Network.Plus.us2");
  assert.equal(twin("New England Sports Network US", "nesn.us").clear.id, "new.england.sports.network.us");
  const tnt = twin("TNT", "turner.us");
  assert.equal(tnt.clear.id === "tnt.east.us" || tnt.clear.id === "TNT.HD.us2", true);
});

test("a name that only looks like it is asked about, never filled in", () => {
  const ecuavisa = twin("Ecuavisa", "ecuavisa.lat");
  assert.equal(ecuavisa.clear, null);
  assert.deepEqual(ids(ecuavisa).sort(), ["Canal.Ecuavisa.(Ecuador).ec", "Ecuavisa.International.us2"]);
  const canal5 = twin("Canal 5 MX", "xh.gc.canal.5.mx");
  assert.equal(canal5.clear, null);
  assert.equal(ids(canal5)[0], "Canal.5.de.México.(XHGC).mx");
  const tr3s = twin("MTV Tr3́s", "tr3s.x2.us");
  assert.equal(tr3s.clear, null);
  assert.equal(ids(tr3s)[0], "Tr3s:.MTV,.Musica.y.Mas.us2");
});

test("a local station is never matched by its network's name", () => {
  assert.equal(twin("ABC", "wxyz.us", { group: "Local TX" }).clear, null);
  assert.equal(twin("ABC", "").clear, null);
});

test("nothing close is said, not guessed", () => {
  assert.deepEqual(twin("MC Tropical", "music.choice.tropical").options, []);
});

test("None of these stays answered, and a lower one isn't offered in its place", () => {
  assert.deepEqual(ids(twin("Ecuavisa", "ecuavisa.lat", { guide_declined: ["ecuavisa.international.us2", "canal.ecuavisa.(ecuador).ec"] })), []);
  const undone = twin("New England Sports Network Plus", "x.us", { guide_declined: ["nesn+.new.england.sports.network.plus.us2"] });
  assert.equal(undone.clear, null);
  assert.deepEqual(undone.options, []);
});

test("the reader knows what's on now, in pieces, and leaves out channels without listings or with stacked ones", () => {
  const now = Date.UTC(2027, 0, 2, 3, 30);
  const stamp = (min) => new Date(now + min * 60_000).toISOString().replace(/\D/g, "").slice(0, 14) + " +0000";
  const show = (id, from, to, title) => `<programme start="${stamp(from)}" stop="${stamp(to)}" channel="${id}"><title lang="es">${title}</title></programme>`;
  const xml = `<tv><channel id="a&amp;e"><display-name>A&amp;E</display-name></channel><channel id="old"><display-name>Old</display-name></channel><channel id="twice"/>
    ${show("a&amp;e", -30, 30, "Tom &amp; Jerry")}${show("a&amp;e", 30, 60, "Later")}${show("old", -60, -30, "Gone")}
    ${[0, 1, 2, 3].map((i) => show("twice", i * 60, i * 60 + 60, "A") + show("twice", i * 60 + 10, i * 60 + 70, "B")).join("")}</tv>`;
  const parse = (raw) => { const m = /^(\d{4})(\d\d)(\d\d)(\d\d)(\d\d)/.exec(raw); return Date.UTC(m[1], m[2] - 1, m[3], m[4], m[5]); };
  const reader = guideReader(parse, now);
  for (let i = 0; i < xml.length; i += 37) reader.push(xml.slice(i, i + 37));
  assert.deepEqual(reader.channels(isStackedSchedule), [{ id: "a&e", names: ["A&E"], now: "Tom & Jerry" }]);
});

test("the master guide takes only Ecuavisa from the Ecuador file", () => {
  const source = MASTER_EPG_SOURCES.find((entry) => entry.id === "ec1");
  assert.equal(source.onlyKept, true);
  assert.equal(MASTER_EPG_SOURCES.at(-1).id, "cablerebel");
});

test("saving a match changes the guide and nothing else, the number included", async () => {
  const playlist = "11111111-1111-4111-8111-111111111111";
  const channelId = "22222222-2222-4222-8222-222222222222";
  const before = { tvg_id: "ecuavisa.lat", tvg_chno: "777", group: "Latino", numbering_mode: "auto" };
  let saved;
  const original = globalThis.fetch;
  globalThis.fetch = async (input, init = {}) => {
    const url = String(input?.url || input);
    const reply = (value) => new Response(JSON.stringify(value), { headers: { "content-type": "application/json" } });
    if (url.includes("/auth/v1/user")) return reply({ id: "owner", email: "o@example.com", app_metadata: { role: "admin" } });
    if (url.includes("/rest/v1/playlist_items") && init.method === "PATCH") { saved = JSON.parse(init.body); return reply([{ id: channelId, ...saved }]); }
    if (url.includes("/rest/v1/playlists")) return reply([{ id: playlist, owner_id: "owner", title: "FL", playlist_items: [{ id: channelId, title: "Ecuavisa", metadata: before }] }]);
    return reply([]);
  };
  try {
    const env = { SUPABASE_URL: "https://db.example.com", SUPABASE_SERVICE_ROLE_KEY: "x", SUPABASE_ANON_KEY: "x", SUPABASE_PUBLISHABLE_KEY: "x", ADMIN_EMAILS: "o@example.com" };
    const send = (guide) => workerModule.default.fetch(new Request(`https://hub.example.com/api/v1/admin/playlists/${playlist}/items/${channelId}`, {
      method: "PATCH", headers: { authorization: "Bearer t", "content-type": "application/json" }, body: JSON.stringify({ guide })
    }), env, { waitUntil() {}, passThroughOnException() {} });
    const response = await send({ tvgId: "Canal.Ecuavisa.(Ecuador).ec", by: "person" });
    assert.equal(response.status, 200, await response.clone().text());
    const { guide_match: match, ...rest } = saved.metadata;
    assert.deepEqual(rest, { ...before, tvg_id: "Canal.Ecuavisa.(Ecuador).ec" });
    assert.deepEqual([match.from, match.to, match.by], ["ecuavisa.lat", "Canal.Ecuavisa.(Ecuador).ec", "person"]);
    await send({ tvgId: "ecuavisa.lat", by: null, declined: ["Canal.Ecuavisa.(Ecuador).ec"] });
    assert.deepEqual(saved.metadata, { ...before, guide_declined: ["canal.ecuavisa.(ecuador).ec"] });
  } finally { globalThis.fetch = original; }
});
