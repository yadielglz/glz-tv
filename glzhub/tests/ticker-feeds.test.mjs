import test, { afterEach } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import ts from "typescript";

const transpile = (s) => ts.transpileModule(s, { compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.ESNext } }).outputText;
const uri = (s) => "data:text/javascript;base64," + Buffer.from(s).toString("base64");
const youtubeUri = uri(transpile(readFileSync(new URL('../src/youtube.ts', import.meta.url), 'utf8')));
const syncUri = uri(transpile(readFileSync(new URL("../src/subscriber-sync.ts", import.meta.url), "utf8")));
const webTv = await import(uri(transpile(readFileSync(new URL("../src/web-tv.ts", import.meta.url), "utf8")).replace('"./youtube"', JSON.stringify(youtubeUri)).replace('"./subscriber-sync"', JSON.stringify(syncUri))));
const { parseTomTomIncidents, parseGoogleNewsRss, isPuertoRicoLocation, fetchTickerTraffic, fetchTickerNews, trafficBoundingBox, fetchTravelTimes, corridorsNear, parseRouteSummary, withinBudget, parseAdsbAircraft, parseAdsbdbRoute, parseAeroDataBoxBoard, boardTimeLabel, distanceAndBearing, fetchTickerFlights, fetchAirportBoard } = webTv;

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
  assert.equal(items[0].summary, "Crash on I-4 from Osceola Pkwy to US-192 (+14 min)");
  assert.equal(items[1].severity, "MAJOR", "road closures count as major");
  assert.equal(items[1].road, "MAIN ST");
  assert.equal(items.find((i) => i.road === "SR-417").severity, "MODERATE", "Orbis-style string values work too");
  assert.equal(parseTomTomIncidents({}).length, 0);
});

test("traffic details are short and Central Florida routes get local names", () => {
  const sample = { incidents: [
    { properties: { iconCategory: 6, magnitudeOfDelay: 2, events: [{ description: "Stationary traffic" }], from: "Orange Blossom Trail", to: "Sand Lake Road", roadNumbers: ["SR-423"], delay: 420 } },
    { properties: { iconCategory: 6, magnitudeOfDelay: 2, events: [{ description: "Queuing traffic" }], from: "Exit 74", to: "Exit 75", roadNumbers: ["US-441"], delay: 200 } }
  ] };
  const fl = parseTomTomIncidents(sample, 6, true);
  const jyp = fl.find((i) => i.road === "SR-423");
  assert.equal(jyp.roadName, "John Young Pkwy");
  assert.equal(jyp.summary, "Traffic stopped on SR-423 from OBT to Sand Lake Rd (+7 min)");
  assert.equal(fl.find((i) => i.road === "US-441").roadName, "OBT");
  // Outside Florida the same numbers mean other roads, so no names
  assert.equal(parseTomTomIncidents(sample, 6, false)[0].roadName, undefined);
});

test("incident details read like a traffic report: road, direction, where, delay, average speed", () => {
  const items = parseTomTomIncidents({ incidents: [{
    geometry: { type: "LineString", coordinates: [[-81.62, 28.23], [-81.65, 28.229], [-81.70, 28.228]] }, // heading west
    properties: { iconCategory: 6, magnitudeOfDelay: 3, events: [{ description: "Stationary traffic" }], from: "US 27 Exit", to: "US 27 Exit", roadNumbers: ["I-4"], delay: 720, length: 4800 }
  }] }, 6, true);
  assert.equal(items[0].severity, "MAJOR");
  assert.match(items[0].summary, /^Traffic stopped on I-4 W at US-27 exit \(\+12 min\) \(~\d+ mph\)$/);
  const mph = Number(/~(\d+) mph/.exec(items[0].summary)[1]);
  assert.ok(mph > 5 && mph < 20, `about 13 mph through a 3-mile, 12-minute jam (got ${mph})`);
  // Structured fields for "Major Stop: I-4 W @ US 27 | +12 min | 13 MPH"
  assert.equal(items[0].event, "Traffic stopped");
  assert.equal(items[0].direction, "W");
  assert.equal(items[0].route, "I-4");
  assert.equal(items[0].at, "US 27");
  assert.equal(items[0].delayMinutes, 12);
  assert.equal(items[0].mph, mph);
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

test("news: local + national (English) and Puerto Rico (Spanish) come from location feeds, no duplicates", async () => {
  const urls = [];
  globalThis.fetch = async (url) => {
    const u = String(url);
    urls.push(u);
    const many = (prefix, src) => rss(Array.from({ length: 4 }, (_, i) => [`${prefix} headline number ${i}`, src]));
    if (u.includes("/section/geo/Puerto%20Rico")) return new Response(many("Noticia de Puerto Rico", "El Nuevo Día"));
    if (u.includes("/section/geo/")) return new Response(many("Orlando local", "WESH"));
    if (u.includes("/rss?")) return new Response(many("National", "AP"));
    return new Response(rss([]));
  };
  const en = await fetchTickerNews("Orlando, FL", 28.5, -81.4);
  const count = (scope) => en.filter((h) => h.scope === scope).length;
  assert.equal(count("local"), 4);
  assert.equal(count("national"), 4);
  assert.equal(count("pr"), 4);
  assert.ok(en.filter((h) => h.scope === "pr").every((h) => h.lang === "es"));
  assert.ok(!urls.some((u) => u.includes("/rss/search")), "search is only a fallback");
  assert.ok(urls.some((u) => u.includes("/section/geo/Orlando%2C%20FL") && u.includes("hl=en-US")));
  assert.ok(urls.some((u) => u.includes("/section/geo/Puerto%20Rico") && u.includes("hl=es-419")));

  // When the location feed is thin, search fills in.
  urls.length = 0;
  globalThis.fetch = async (url) => {
    const u = String(url);
    urls.push(u);
    if (u.includes("/rss/search")) return new Response(rss([["Local story about the city council", "WESH"], ["Another local story for today", "WFTV"], ["Third local story of the day", "News 6"]]));
    if (u.includes("/rss?")) return new Response(rss([["National story about the economy today", "AP"]]));
    return new Response(rss([]));
  };
  const fallback = await fetchTickerNews("Kissimmee, FL", 28.3, -81.4);
  assert.ok(fallback.some((h) => h.scope === "local"));
  assert.equal(isPuertoRicoLocation("Bayamón, PR"), true);
  assert.equal(isPuertoRicoLocation("Orlando, FL", 28.5, -81.4), false);
});

test("highway travel times: nearby corridors, direction by time of day, delay from free flow", async () => {
  // Haines City sees the Polk / Orlando corridors; far away sees none
  assert.ok(corridorsNear(28.114, -81.624).length >= 3);
  assert.equal(corridorsNear(25.76, -80.19).length, 0, "Miami gets no Central Florida corridors");

  assert.deepEqual(parseRouteSummary({ routes: [{ summary: { travelTimeInSeconds: 2280, noTrafficTravelTimeInSeconds: 1560 } }] }), { minutes: 38, delayMinutes: 12 });
  assert.equal(parseRouteSummary({}), null);

  const urls = [];
  globalThis.fetch = async (url) => { urls.push(String(url)); return Response.json({ routes: [{ summary: { travelTimeInSeconds: 1500, noTrafficTravelTimeInSeconds: 1200 } }] }); };
  const morning = Date.parse("2026-12-18T13:00:00Z"); // 8 AM Eastern
  const items = await fetchTravelTimes({ TOMTOM_API_KEY: "k" }, 28.114, -81.624, morning);
  assert.ok(items.length >= 3);
  assert.ok(urls.every((u) => u.startsWith("https://api.tomtom.com/routing/1/calculateRoute/") && u.includes("computeTravelTimeFor=all")));
  const i4 = items.find((i) => i.route === "US-27 → Disney");
  assert.equal(i4.kind, "travel");
  assert.equal(i4.road, "I-4");
  assert.equal(i4.minutes, 25);
  assert.equal(i4.delayMinutes, 5);
  assert.equal(i4.severity, "MODERATE");
  assert.equal(i4.summary, "US-27 → Disney · 25 min (+5)");

  assert.deepEqual(await fetchTravelTimes({}, 28.114, -81.624), [], "no key, no requests");
});

test("a slow feed only drops its own part of the ticker response", async () => {
  const slow = new Promise((resolve) => setTimeout(() => resolve(["late"]), 500));
  const started = Date.now();
  assert.deepEqual(await withinBudget(slow, 50, [], "news"), []);
  assert.ok(Date.now() - started < 400);
  assert.deepEqual(await withinBudget(Promise.resolve(["ok"]), 50, [], "news"), ["ok"]);
  assert.deepEqual(await withinBudget(Promise.reject(new Error("x")), 50, ["fallback"], "news"), ["fallback"]);
});

test("each incident gets the area it's in from TomTom reverse geocoding", async () => {
  globalThis.fetch = async (url) => {
    const u = String(url);
    if (u.includes("/reverseGeocode/")) return Response.json({ addresses: [{ address: { municipalitySubdivision: "ChampionsGate", municipality: "Davenport" } }] });
    return Response.json({ incidents: [{
      geometry: { type: "LineString", coordinates: [[-81.62, 28.23], [-81.70, 28.228]] },
      properties: { iconCategory: 6, magnitudeOfDelay: 3, events: [{ description: "Stationary traffic" }], from: "US 27 Exit", roadNumbers: ["I-4"], delay: 540, length: 3000 }
    }] });
  };
  const { incidents } = await fetchTickerTraffic({ TOMTOM_API_KEY: "k" }, 28.11, -81.62, "Haines City, FL");
  assert.equal(incidents[0].area, "ChampionsGate");
  assert.equal(incidents[0]._point, undefined, "internal point isn't sent to apps");
});

// ── Flights (bluebird) ───────────────────────────────────────────────────────────────────────────

test("overhead flights: airborne aircraft with callsigns, nearest first, with trend and bearing", () => {
  const home = { lat: 28.114, lon: -81.624 }; // Haines City
  const flights = parseAdsbAircraft({ ac: [
    { flight: "DAL1452 ", t: "A321", alt_baro: 12420, baro_rate: -1408, lat: 28.19, lon: -81.55 },
    { flight: "N123AB", alt_baro: "ground", lat: 28.12, lon: -81.62 },
    { flight: "", alt_baro: 30000, lat: 28.11, lon: -81.62 },
    { flight: "JBU1123", t: "A320", alt_baro: 35000, baro_rate: 0, lat: 28.12, lon: -81.63 },
    { flight: "SWA22", t: "B38M", alt_baro: 4000, baro_rate: 1800, lat: 27.9, lon: -81.9 }
  ] }, home.lat, home.lon);
  assert.deepEqual(flights.map((f) => f.flight), ["JBU1123", "DAL1452", "SWA22"]);
  const dal = flights.find((f) => f.flight === "DAL1452");
  assert.equal(dal.trend, "DESCENDING");
  assert.equal(dal.altitudeFt, 12400);
  assert.equal(dal.bearing, "NE");
  assert.equal(flights.find((f) => f.flight === "SWA22").trend, "CLIMBING");
  assert.equal(parseAdsbAircraft({}, 0, 0).length, 0);
});

test("distance and bearing are in statute miles and 8-point compass", () => {
  const { miles, bearing } = distanceAndBearing(28.0, -81.6, 28.1, -81.6);
  assert.ok(Math.abs(miles - 6.9) < 0.2, `~6.9 mi per 0.1° latitude (got ${miles})`);
  assert.equal(bearing, "N");
});

test("adsbdb routes give airline, IATA codes, logos and cities", () => {
  const route = parseAdsbdbRoute({ response: { flightroute: {
    callsign: "DAL1452", airline: { name: "Delta Air Lines", iata: "DL" },
    origin: { iata_code: "ATL", municipality: "Atlanta" }, destination: { iata_code: "MCO", municipality: "Orlando" }
  } } });
  assert.deepEqual(route, {
    airline: "Delta Air Lines",
    airlineIata: "DL",
    airlineLogo: "https://www.gstatic.com/flights/airline_logos/70px/DL.png",
    origin: "ATL",
    originCity: "Atlanta",
    destination: "MCO",
    destinationCity: "Orlando"
  });
  assert.equal(parseAdsbdbRoute({ response: "unknown callsign" }), null);
});

test("airport board: departures then arrivals, soonest first, with status labels and logos", () => {
  const board = parseAeroDataBoxBoard({
    departures: [
      { number: "B6 1123", status: "Expected", airline: { name: "JetBlue" }, aircraft: { model: "Airbus A320" },
        movement: { airport: { iata: "SJU", municipalityName: "San Juan" }, scheduledTime: { utc: "2026-12-20 20:45Z", local: "2026-12-20 15:45-05:00" }, gate: "34" } },
      { number: "DL 900", status: "Expected", airline: { name: "Delta" },
        movement: { airport: { iata: "ATL" }, scheduledTime: { utc: "2026-12-20 20:00Z", local: "2026-12-20 15:00-05:00" }, revisedTime: { local: "2026-12-20 15:40-05:00" } } },
      { number: "WN 1", status: "Canceled", movement: { airport: { iata: "BWI" }, scheduledTime: { utc: "2026-12-20 21:00Z", local: "2026-12-20 16:00-05:00" } } }
    ],
    arrivals: [
      { number: "AA 55", status: "Arrived", movement: { airport: { iata: "MIA", municipalityName: "Miami" }, scheduledTime: { utc: "2026-12-20 20:10Z", local: "2026-12-20 15:10-05:00" } } }
    ]
  }, "MCO");
  assert.deepEqual(board.map((f) => `${f.kind}:${f.flight}:${f.status}`), [
    "departure:DL 900:DELAYED 40M", "departure:B6 1123:ON TIME", "departure:WN 1:CANCELED", "arrival:AA 55:LANDED"
  ]);
  const jbu = board.find((f) => f.flight === "B6 1123");
  assert.equal(jbu.time, "3:45 PM");
  assert.equal(jbu.destination, "SJU");
  assert.equal(jbu.destinationCity, "San Juan");
  assert.equal(jbu.gate, "34");
  assert.equal(jbu.airlineIata, "B6");
  assert.equal(jbu.airlineLogo, "https://www.gstatic.com/flights/airline_logos/70px/B6.png");
  assert.equal(board.find((f) => f.flight === "AA 55").origin, "MIA");
});

test("board time labels use 12-hour local time", () => {
  assert.equal(boardTimeLabel("2026-12-20 00:05-05:00"), "12:05 AM");
  assert.equal(boardTimeLabel("2026-12-20 12:30-05:00"), "12:30 PM");
  assert.equal(boardTimeLabel(""), "");
});

test("FAA NAS parser extracts ground stops, delays, and closures scoped to location", () => {
  const { parseFaaAirportEvents } = webTv;
  const sample = [
    { airportId: "SEA", airportLongName: "Seattle-Tacoma, WA", groundStop: { impactingCondition: "Snow" } },
    { airportId: "YYC", airportLongName: "Calgary, AB", departureDelay: { reason: "Deicing", averageDelay: 35 } },
    { airportId: "TPA", airportLongName: "Tampa International, FL", groundDelay: { impactingCondition: "Thunderstorms", avgDelay: 42 } },
    { airportId: "EWR", airportLongName: "Newark Liberty, NJ", groundStop: { impactingCondition: "Low Ceilings" } }
  ];
  // 33896 (Central FL: 28.23, -81.64) should only pull nearby TPA, never SEA or YYC
  const flEvents = parseFaaAirportEvents(sample, "", 28.23, -81.64);
  assert.equal(flEvents.length, 1);
  assert.equal(flEvents[0].flight, "TPA");
  assert.equal(flEvents[0].status, "DELAYED 42M");
  // Explicit airport filter
  const ewrEvents = parseFaaAirportEvents(sample, "EWR");
  assert.equal(ewrEvents.length, 1);
  assert.equal(ewrEvents[0].flight, "EWR");
  assert.equal(ewrEvents[0].status, "GROUND STOP");
  // No airport and no coords -> empty (never random distant hubs)
  assert.equal(parseFaaAirportEvents(sample, "", 0, 0).length, 0);
});

test("flights feed: free FAA NAS + adsb.lol airport board without a key, nothing when flights off", async () => {
  const calls = [];
  globalThis.fetch = async (url) => {
    calls.push(String(url));
    if (String(url).includes("nasstatus.faa.gov")) {
      return new Response(JSON.stringify([
        { airportId: "MCO", airportLongName: "Orlando International, FL", departureDelay: { reason: "Volume", averageDelay: 25 } }
      ]));
    }
    if (String(url).includes("adsb.lol")) {
      return new Response(JSON.stringify({ ac: [
        { flight: "AAL9", alt_baro: 9000, baro_rate: 1200, lat: 28.2, lon: -81.6 },
        { flight: "DAL10", alt_baro: 4000, baro_rate: -900, lat: 28.4, lon: -81.3 }
      ] }));
    }
    if (String(url).includes("adsbdb")) return new Response(JSON.stringify({ response: "unknown callsign" }));
    return new Response("{}", { status: 500 });
  };
  assert.deepEqual(await fetchTickerFlights({}, 28.1, -81.6, { enabled: false, airport: "MCO", radiusNm: 15 }), []);
  const flights = await fetchTickerFlights({}, 28.1, -81.6, { enabled: true, airport: "MCO", radiusNm: 15 });
  assert.ok(flights.some((f) => f.kind === "overhead" && f.flight === "AAL9" && f.airlineIata === "AA"));
  assert.ok(flights.some((f) => f.airline === "FAA NAS" && f.flight === "MCO" && f.status === "DELAYED 25M"));
  assert.ok(flights.some((f) => f.kind === "departure" && f.airport === "MCO" && f.status === "DEPARTED"));
  assert.ok(flights.some((f) => f.kind === "arrival" && f.airport === "MCO" && f.status === "APPROACHING"));
  assert.ok(!calls.some((u) => u.includes("aerodatabox")), "no AeroDataBox call without AERODATABOX_API_KEY");
  assert.ok(calls.some((u) => u.includes("/dist/15")), "uses the location's radius");
});

test("when the Hub has no aircraft, the TV is told where to ask and its answer becomes ticker flights", async () => {
  const { overheadFlightsSource, postedOverheadFlights } = webTv;
  const on = { enabled: true, airport: "", radiusNm: 15 };
  const board = { kind: "departure", flight: "MCO" };
  assert.equal(overheadFlightsSource([board], 28.26142, -81.61863, on), "https://api.adsb.lol/v2/lat/28.26/lon/-81.62/dist/15");
  assert.equal(overheadFlightsSource([{ kind: "overhead", flight: "DAL1" }], 28.2, -81.6, on), undefined);
  assert.equal(overheadFlightsSource([], 28.2, -81.6, { ...on, enabled: false }), undefined, "flights are off for this location");
  assert.equal(overheadFlightsSource([], 0, 0, on), undefined);
  globalThis.fetch = async () => new Response(JSON.stringify({ response: "unknown callsign" }));
  const post = (body) => postedOverheadFlights(new Request("https://hub.test/", { method: "POST", body }), 28.1, -81.6, on);
  const flights = await post(JSON.stringify({ ac: [
    { flight: "AAL9 ", alt_baro: 9000, lat: 28.2, lon: -81.6 }, { flight: "<B>X", alt_baro: 9000, lat: 28.2, lon: -81.6 }
  ] }));
  assert.deepEqual(flights.map((f) => `${f.kind}:${f.flight}:${f.airlineIata}`), ["overhead:AAL9:AA"]);
  assert.deepEqual(await postedOverheadFlights(new Request("https://hub.test/", { method: "POST", body: '{"ac":[]}' }), 28.1, -81.6, { ...on, enabled: false }), []);
  assert.deepEqual(await post("not json"), []);
  assert.deepEqual(await post("x".repeat(1_500_001)), []);
});

test("flight settings come from the location; missing rows mean overhead flights within 15 nm", async () => {
  const { flightSettingsForSite } = webTv;
  const deps = (rows) => ({ supabaseJson: async (_env, path) => { assert.match(path, /\/rest\/v1\/sites\?id=eq\.site-1&select=flights_enabled,flight_airport,flight_radius_nm/); return rows; } });
  assert.deepEqual(await flightSettingsForSite({}, deps([{ flights_enabled: true, flight_airport: "mco", flight_radius_nm: 25 }]), "site-1"),
    { enabled: true, airport: "MCO", radiusNm: 25 });
  assert.deepEqual(await flightSettingsForSite({}, deps([{ flights_enabled: false, flight_airport: null, flight_radius_nm: 15 }]), "site-1"),
    { enabled: false, airport: "", radiusNm: 15 });
  assert.deepEqual(await flightSettingsForSite({}, deps([]), "site-1"), { enabled: true, airport: "", radiusNm: 15 });
  assert.deepEqual(await flightSettingsForSite({}, { supabaseJson: async () => { throw new Error("column does not exist"); } }, "site-1"),
    { enabled: true, airport: "", radiusNm: 15 }, "works before the migration is applied");
  assert.deepEqual(await flightSettingsForSite({}, deps([]), ""), { enabled: true, airport: "", radiusNm: 15 });
});
