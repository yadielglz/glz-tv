import test, { afterEach } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import ts from "typescript";

const transpile = (s) => ts.transpileModule(s, { compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.ESNext } }).outputText;
const uri = (s) => "data:text/javascript;base64," + Buffer.from(s).toString("base64");
const syncUri = uri(transpile(readFileSync(new URL("../src/subscriber-sync.ts", import.meta.url), "utf8")));
const webTv = await import(uri(transpile(readFileSync(new URL("../src/web-tv.ts", import.meta.url), "utf8")).replace('"./subscriber-sync"', JSON.stringify(syncUri))));
const { parseTomTomIncidents, parseGoogleNewsRss, isPuertoRicoLocation, fetchTickerTraffic, fetchTickerNews, trafficBoundingBox } = webTv;

const originalFetch = globalThis.fetch;
afterEach(() => { globalThis.fetch = originalFetch; });

const tomtomSample = {
  incidents: [
    { type: "Feature", properties: { iconCategory: 6, magnitudeOfDelay: 1, events: [{ description: "Slow traffic" }], from: "Exit 64", to: "Exit 68", roadNumbers: ["I-4"], delay: 90 } },
    { type: "Feature", properties: { iconCategory: 1, magnitudeOfDelay: 3, events: [{ description: "Accident" }], from: "Osceola Pkwy", to: "US-192", roadNumbers: ["I-4"], delay: 840 } },
    { type: "Feature", properties: { iconCategory: 8, magnitudeOfDelay: 4, events: [{ description: "Closed" }], from: "Main St", to: "Main St", roadNumbers: [] } },
    { type: "Feature", properties: { iconCategory: "jam", magnitudeOfDelay: "moderate", events: [{ description: "Queuing traffic" }], from: "SR-417", roadNumbers: ["SR-417"], delayInSeconds: 300 } }
  ]
};

test("TomTom incidents become ticker items, most serious first", () => {
  const items = parseTomTomIncidents(tomtomSample);
  assert.equal(items[0].severity, "MAJOR");
  assert.equal(items[0].road, "I-4");
  assert.match(items[0].summary, /^Accident · Osceola Pkwy to US-192 \(\+14 min\)$/);
  assert.equal(items[1].severity, "MAJOR", "road closures count as major");
  assert.equal(items[1].road, "MAIN ST");
  assert.equal(items.find((i) => i.road === "SR-417").severity, "MODERATE", "Orbis-style string values work too");
  assert.equal(parseTomTomIncidents({}).length, 0);
});

test("bounding box stays under TomTom's 10,000 km² limit", () => {
  const [minLon, minLat, maxLon, maxLat] = trafficBoundingBox(28.25, -81.6).split(",").map(Number);
  const km2 = (maxLat - minLat) * 111 * (maxLon - minLon) * 111 * Math.cos(28.25 * Math.PI / 180);
  assert.ok(km2 < 10_000, `${km2} km²`);
});

test("traffic: no key means no request and no items; a quiet area shows 'Roads clear'", async () => {
  let calls = 0;
  globalThis.fetch = async () => { calls++; return Response.json({ incidents: [] }); };
  const none = await fetchTickerTraffic({}, 28.25, -81.6, "Champions Gate, FL");
  assert.equal(none.source, "no-key");
  assert.equal(calls, 0);

  let requested = "";
  globalThis.fetch = async (url) => { requested = String(url); return Response.json({ incidents: [] }); };
  const clear = await fetchTickerTraffic({ TOMTOM_API_KEY: "k" }, 28.25, -81.6, "Champions Gate, FL");
  assert.match(requested, /^https:\/\/api\.tomtom\.com\/traffic\/services\/5\/incidentDetails\?key=k&bbox=/);
  assert.equal(clear.source, "tomtom");
  assert.equal(clear.incidents[0].severity, "CLEAR");

  globalThis.fetch = async () => new Response("nope", { status: 403 });
  const failed = await fetchTickerTraffic({ TOMTOM_API_KEY: "k" }, 28.25, -81.6, "Champions Gate, FL");
  assert.equal(failed.incidents.length, 0, "an API error never shows 'Roads clear'");
});

const rss = (items) => `<?xml version="1.0"?><rss><channel>${items.map(([t, s]) => `<item><title>${t} - ${s}</title><source url="https://x">${s}</source></item>`).join("")}</channel></rss>`;

test("Google News RSS parsing strips the source and skips duplicates", () => {
  const parsed = parseGoogleNewsRss(rss([["Orange County approves new &amp; bigger budget", "WESH"], ["Orange County approves new & bigger budget", "WFTV"], ["Short", "X"]]));
  assert.deepEqual(parsed, [{ title: "Orange County approves new & bigger budget", source: "WESH" }]);
});

test("news: local + national (English), Puerto Rico section in Spanish, no duplicates", async () => {
  const urls = [];
  globalThis.fetch = async (url) => {
    const u = String(url);
    urls.push(u);
    if (u.includes(encodeURIComponent('"Puerto Rico"'))) return new Response(rss([["LUMA anuncia mejoras al sistema eléctrico", "El Nuevo Día"], ["National story about the economy today", "AP"]]));
    return new Response(u.includes("search") ? rss([["Local story about the city council", "WESH"]]) : rss([["National story about the economy today", "AP"]]));
  };
  const en = await fetchTickerNews("Orlando, FL", 28.5, -81.4);
  assert.deepEqual(en.map((h) => [h.scope, h.lang]), [["local", "en"], ["national", "en"], ["pr", "es"]]);
  assert.ok(urls.filter((u) => !u.includes(encodeURIComponent('"Puerto Rico"'))).every((u) => u.includes("hl=en-US")));
  assert.ok(urls.filter((u) => u.includes(encodeURIComponent('"Puerto Rico"'))).every((u) => u.includes("hl=es-419")));

  urls.length = 0;
  const es = await fetchTickerNews("San Juan", 18.46, -66.1);
  assert.ok(es.every((h) => h.lang === "es"));
  assert.equal(isPuertoRicoLocation("Bayamón, PR"), true);
  assert.equal(isPuertoRicoLocation("Orlando, FL", 28.5, -81.4), false);
});
