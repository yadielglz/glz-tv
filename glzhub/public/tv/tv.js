import { liveChannels } from "../live-tv.js";

const SESSION_KEY = "glztv_viewer_session";
const PREFS_KEY = "glztv_web_prefs";
const FAVS_KEY = "glztv_web_favs";
const RECENTS_KEY = "glztv_web_recents";
const VOD_PROGRESS_KEY = "glztv_web_vod_progress";
const REMINDERS_KEY = "glztv_web_reminders";
const DEFAULT_LOCATION = "San Juan";

const LEAGUE_ENDPOINTS = [
  { key: "NFL", label: "NFL", url: "https://site.api.espn.com/apis/site/v2/sports/football/nfl/scoreboard" },
  { key: "NCAAF", label: "NCAAF", url: "https://site.api.espn.com/apis/site/v2/sports/football/college-football/scoreboard" },
  { key: "NBA", label: "NBA", url: "https://site.api.espn.com/apis/site/v2/sports/basketball/nba/scoreboard" },
  { key: "NCAAB", label: "NCAAB", url: "https://site.api.espn.com/apis/site/v2/sports/basketball/mens-college-basketball/scoreboard" },
  { key: "NHL", label: "NHL", url: "https://site.api.espn.com/apis/site/v2/sports/hockey/nhl/scoreboard" },
  { key: "MLB", label: "MLB", url: "https://site.api.espn.com/apis/site/v2/sports/baseball/mlb/scoreboard" },
  { key: "WNBA", label: "WNBA", url: "https://site.api.espn.com/apis/site/v2/sports/basketball/wnba/scoreboard" },
  { key: "F1", label: "F1", url: "https://site.api.espn.com/apis/site/v2/sports/racing/f1/scoreboard" },
  { key: "MLS", label: "MLS", url: "https://site.api.espn.com/apis/site/v2/sports/soccer/usa.1/scoreboard" },
  { key: "EPL", label: "Premier League", url: "https://site.api.espn.com/apis/site/v2/sports/soccer/eng.1/scoreboard" },
  { key: "UCL", label: "Champions League", url: "https://site.api.espn.com/apis/site/v2/sports/soccer/uefa.champions/scoreboard" },
  { key: "LIGA MX", label: "Liga MX", url: "https://site.api.espn.com/apis/site/v2/sports/soccer/mex.1/scoreboard" }
];

const LEAGUE_ACCENTS = {
  "GLZ TV": "#00a8e8",
  WEATHER: "#38bdf8",
  TRAFFIC: "#f59e0b",
  FLIGHTS: "#14b8a6",
  NEWS: "#e11d48",
  NFL: "#16a34a",
  NCAAF: "#1f7a4c",
  NBA: "#e06d22",
  NCAAB: "#d97706",
  NHL: "#2e86de",
  MLB: "#c82838",
  WNBA: "#f97316",
  F1: "#e10600",
  MLS: "#5b6cff",
  EPL: "#7c3aed",
  UCL: "#1d4ed8",
  "LIGA MX": "#0f9d58"
};

// ── Exported Pure Helpers (tested in glzhub/tests/web-tv.test.mjs) ───────────
export function resolveEffectiveLocation(hubLocation, localLocation, fallback = DEFAULT_LOCATION) {
  const hub = typeof hubLocation === "string" ? hubLocation.trim() : "";
  if (hub) return hub;
  const local = typeof localLocation === "string" ? localLocation.trim() : "";
  return local || fallback;
}

// ── Location lookup (1.52.1.40): ZIP codes + Puerto Rico ────────────────────
// "33844", "Haines City, FL 33844", "00901" (PR), "San Juan, PR", "Ponce, Puerto Rico", "Orlando, FL".
const US_STATES = {
  AL: "Alabama", AK: "Alaska", AZ: "Arizona", AR: "Arkansas", CA: "California", CO: "Colorado", CT: "Connecticut",
  DE: "Delaware", DC: "District of Columbia", FL: "Florida", GA: "Georgia", HI: "Hawaii", ID: "Idaho", IL: "Illinois",
  IN: "Indiana", IA: "Iowa", KS: "Kansas", KY: "Kentucky", LA: "Louisiana", ME: "Maine", MD: "Maryland",
  MA: "Massachusetts", MI: "Michigan", MN: "Minnesota", MS: "Mississippi", MO: "Missouri", MT: "Montana",
  NE: "Nebraska", NV: "Nevada", NH: "New Hampshire", NJ: "New Jersey", NM: "New Mexico", NY: "New York",
  NC: "North Carolina", ND: "North Dakota", OH: "Ohio", OK: "Oklahoma", OR: "Oregon", PA: "Pennsylvania",
  RI: "Rhode Island", SC: "South Carolina", SD: "South Dakota", TN: "Tennessee", TX: "Texas", UT: "Utah",
  VT: "Vermont", VA: "Virginia", WA: "Washington", WV: "West Virginia", WI: "Wisconsin", WY: "Wyoming"
};

/** PR ZIPs are 006xx, 007xx and 009xx (008xx is the USVI). */
export function isPuertoRicoZip(zip) {
  return /^00[679]\d\d$/.test(String(zip || ""));
}

/** Splits a location into { zip, name, country, state } for the geocoders. */
export function parseLocationQuery(raw) {
  const text = String(raw || "").trim();
  const zipMatch = text.match(/(?:^|\D)(\d{5})(?:-\d{4})?\s*$/) || text.match(/^(\d{5})(?:-\d{4})?$/);
  const zip = zipMatch ? zipMatch[1] : "";
  let rest = zip ? text.slice(0, text.lastIndexOf(zip)).replace(/[\s,]+$/, "").trim() : text;
  let country = zip ? (isPuertoRicoZip(zip) ? "PR" : "US") : "";
  let state = "";
  const parts = rest.split(",").map((x) => x.trim()).filter(Boolean);
  if (parts.length > 1) {
    const tail = parts[parts.length - 1];
    const upper = tail.toUpperCase();
    if (upper === "PR" || /^puerto\s*rico$/i.test(tail)) {
      country = "PR";
      parts.pop();
    } else if (US_STATES[upper]) {
      country = country || "US";
      state = US_STATES[upper];
      parts.pop();
    } else if (Object.values(US_STATES).some((n) => n.toLowerCase() === tail.toLowerCase())) {
      country = country || "US";
      state = Object.values(US_STATES).find((n) => n.toLowerCase() === tail.toLowerCase());
      parts.pop();
    } else if (/^(usa?|united states)$/i.test(tail)) {
      country = country || "US";
      parts.pop();
    }
    rest = parts.join(", ");
  } else if (/^puerto\s*rico$/i.test(rest)) {
    country = "PR";
    rest = "San Juan";
  }
  return { zip, name: rest, country, state };
}

/**
 * Resolves a location to { name, latitude, longitude } or null.
 * ZIP → Open-Meteo postal search (PR first for PR ZIPs, then US) → Zippopotam fallback.
 * Name → Open-Meteo search filtered by country/state ("San Juan, PR" never lands in Argentina).
 */
export async function geocodeLocation(raw, fetchFn = fetch) {
  const q = parseLocationQuery(raw);
  const getJson = async (url) => {
    try {
      const res = await fetchFn(url);
      if (!res.ok) return null;
      return await res.json();
    } catch { return null; }
  };
  const meteo = (name, countryCode, count = 10) =>
    getJson(`https://geocoding-api.open-meteo.com/v1/search?name=${encodeURIComponent(name)}&count=${count}&language=en&format=json${countryCode ? `&countryCode=${countryCode}` : ""}`);
  const pick = (results, state) => {
    if (!Array.isArray(results) || !results.length) return null;
    const hit = (state && results.find((r) => String(r.admin1 || "").toLowerCase() === state.toLowerCase())) || results[0];
    return { name: hit.name, latitude: hit.latitude, longitude: hit.longitude, admin1: hit.admin1 || "", country_code: hit.country_code || "" };
  };

  if (q.zip) {
    const countries = isPuertoRicoZip(q.zip) ? ["PR", "US"] : ["US"];
    for (const cc of countries) {
      const geo = await meteo(q.zip, cc, 5);
      const place = pick(geo?.results, q.state);
      if (place) return place;
    }
    for (const cc of countries.map((c) => c.toLowerCase())) {
      const z = await getJson(`https://api.zippopotam.us/${cc}/${q.zip}`);
      const p = z?.places?.[0];
      if (p) {
        const pr = cc === "pr" || p["state abbreviation"] === "PR";
        return {
          name: p["place name"], latitude: Number(p.latitude), longitude: Number(p.longitude),
          admin1: pr ? "Puerto Rico" : (p.state || ""), country_code: pr ? "PR" : "US"
        };
      }
    }
    if (!q.name) return null;
  }

  if (q.name) {
    const geo = await meteo(q.name, q.country);
    const place = pick(geo?.results, q.state);
    if (place) return place;
    if (q.country) return pick((await meteo(q.name, ""))?.results, q.state);
  }
  return null;
}

// ── App font (1.52.1.70): same five choices as Android TV, saved per browser ──────────
// display = condensed family (numbers, cells, labels); sans = body family.
export const APP_FONTS = [
  { id: "barlow", label: "Barlow", display: "Barlow Condensed", sans: "Inter", css: "Barlow+Condensed:wght@600;700;800&family=Inter:wght@400;500;600;700" },
  { id: "archivo", label: "Archivo", display: "Archivo", displayStretch: "75%", sans: "Archivo", css: "Archivo:wdth,wght@75..100,400..800" },
  { id: "saira", label: "Saira", display: "Saira Condensed", sans: "Saira", css: "Saira+Condensed:wght@500;600;700;800&family=Saira:wght@400;500;600;700" },
  { id: "robotoflex", label: "Roboto Flex", display: "Roboto Flex", displayStretch: "75%", sans: "Roboto Flex", css: "Roboto+Flex:opsz,wdth,wght@8..144,75..100,400..800" },
  { id: "redhat", label: "Red Hat Display", display: "Red Hat Display", sans: "Red Hat Display", css: "" } // default, as on Android TV: what index.html already loads
];
const DEFAULT_FONT_ID = "redhat";
const APP_FONT_KEY = "glz_tv_font";

export function appFontById(id) {
  return APP_FONTS.find((f) => f.id === (id || DEFAULT_FONT_ID)) || APP_FONTS.find((f) => f.id === DEFAULT_FONT_ID);
}

export function applyAppFont(id, doc = globalThis.document) {
  const font = appFontById(id);
  if (!doc?.documentElement) return font;
  const root = doc.documentElement.style;
  root.setProperty("--font-display", `"${font.display}", system-ui, -apple-system, sans-serif`);
  root.setProperty("--font-sans", `"${font.sans}", system-ui, -apple-system, sans-serif`);
  root.setProperty("--font-display-stretch", font.displayStretch || "normal");
  if (font.css && !doc.getElementById(`appFont-${font.id}`)) {
    const link = doc.createElement("link");
    link.id = `appFont-${font.id}`;
    link.rel = "stylesheet";
    link.href = `https://fonts.googleapis.com/css2?family=${font.css}&display=swap`;
    doc.head.appendChild(link);
  }
  return font;
}

function loadAppFontId() {
  try { return localStorage.getItem(APP_FONT_KEY) || DEFAULT_FONT_ID; } catch { return DEFAULT_FONT_ID; }
}

function cycleAppFont() {
  const i = APP_FONTS.findIndex((f) => f.id === loadAppFontId());
  const next = APP_FONTS[(i + 1) % APP_FONTS.length];
  try { localStorage.setItem(APP_FONT_KEY, next.id); } catch {}
  applyAppFont(next.id);
  const btn = document.getElementById("setFontBtn");
  if (btn) btn.textContent = next.label;
}

// ── Look: the same two as Android TV (GlzLook.kt), saved per browser ─────────────────
export const APP_LOOKS = [
  { id: "caribe", label: "Caribe", bar: "#0a2c2f" },
  { id: "night", label: "Night", bar: "#17171a" }
];
const APP_LOOK_KEY = "glz_tv_look";

export function applyAppLook(id, doc = globalThis.document) {
  const look = APP_LOOKS.find((l) => l.id === id) || APP_LOOKS[0];
  if (!doc?.documentElement) return look;
  doc.documentElement.setAttribute("data-look", look.id);
  doc.querySelector?.('meta[name="theme-color"]')?.setAttribute("content", look.bar);
  return look;
}

function loadAppLookId() {
  try { return localStorage.getItem(APP_LOOK_KEY) || APP_LOOKS[0].id; } catch { return APP_LOOKS[0].id; }
}

function toggleAppLook() {
  const next = loadAppLookId() === "night" ? "caribe" : "night";
  try { localStorage.setItem(APP_LOOK_KEY, next); } catch {}
  document.getElementById("setLookBtn").textContent = applyAppLook(next).label;
}

export function canonicalChannelKey(ch) {
  if (!ch) return "";
  const raw = ch.tvg_id || ch.metadata?.tvg_id || ch.metadata?.tvgId || ch.title || ch.key || "";
  return String(raw).trim().toLowerCase();
}

export function formatResumeTime(seconds) {
  const total = Math.max(0, Math.floor(Number(seconds) || 0));
  const hrs = Math.floor(total / 3600);
  const mins = Math.floor((total % 3600) / 60);
  const secs = total % 60;
  const pad = (n) => String(n).padStart(2, "0");
  return hrs > 0 ? `${hrs}:${pad(mins)}:${pad(secs)}` : `${mins}:${pad(secs)}`;
}

export function filterGuideChannels(channels = [], { category = "ALL", query = "", favorites = new Set() } = {}) {
  const q = String(query || "").trim().toLowerCase();
  return channels.filter((ch) => {
    if (category === "FAVORITES" && !favorites.has(ch.key) && !favorites.has(canonicalChannelKey(ch))) return false;
    if (category !== "ALL" && category !== "FAVORITES" && (ch.group || "TV") !== category) return false;
    if (!q) return true;
    const hay = `${ch.title || ""} ${ch.group || ""} ${ch.metadata?.tvg_chno || ""} ${ch.nowPlaying?.title || ""}`.toLowerCase();
    return hay.includes(q);
  });
}

export function findDirectChannelForGame(game, channels = []) {
  if (!game || !channels.length) return null;
  const awayName = String(game.away?.name || "").toLowerCase();
  const homeName = String(game.home?.name || "").toLowerCase();
  const awayAbbr = String(game.away?.abbr || "").toLowerCase();
  const homeAbbr = String(game.home?.abbr || "").toLowerCase();
  const broadcast = String(game.broadcast || "").toLowerCase();

  // 1. Match live event channel containing team names
  const eventMatch = channels.find((ch) => {
    if (!ch.isLiveEvent) return false;
    const t = String(ch.title || "").toLowerCase();
    return (awayName && t.includes(awayName)) || (homeName && t.includes(homeName)) ||
      (awayAbbr && homeAbbr && t.includes(awayAbbr) && t.includes(homeAbbr));
  });
  if (eventMatch) return eventMatch;

  // 2. Match broadcast network (ESPN, TNT, FOX, CBS, NBC, FS1, etc.)
  if (broadcast) {
    const netTokens = broadcast.split(/[/,]/).map((s) => s.trim()).filter((s) => s.length >= 2);
    for (const net of netTokens) {
      const ch = channels.find((c) => {
        const title = String(c.title || "").toLowerCase();
        return title === net || title.startsWith(`${net} `) || title.includes(` ${net} `) || title.endsWith(` ${net}`);
      });
      if (ch) return ch;
    }
  }
  return null;
}

export function buildStreamPlaybackUrl(rawUrl, sessionToken, forceProxy = false) {
  const trimmed = String(rawUrl || "").trim();
  if (!trimmed) return "";
  const isHttp = /^http:\/\//i.test(trimmed);
  if ((isHttp || forceProxy) && sessionToken) {
    return `/api/v1/web/stream?token=${encodeURIComponent(sessionToken)}&u=${encodeURIComponent(trimmed)}`;
  }
  return trimmed;
}


/** How long each item holds when the viewer prefers reduced motion (the ticker then steps instead of crawling). */
export const TICKER_SLIDE_MS = 4000;

/** Games per league section (Live / Final / Today / Upcoming) in one pass. */
export const TICKER_GAMES_PER_SECTION = 6;
export const TICKER_GAMES_PER_LEAGUE = TICKER_GAMES_PER_SECTION;
/** Headlines per pass for each news section. */
export const TICKER_NEWS_COUNTS = { local: 4, national: 4, pr: 3 };

function rotatingWindow(list, cycle, max) {
  if (list.length <= max) return list;
  const start = (cycle * max) % list.length;
  return Array.from({ length: max }, (_, i) => list[(start + i) % list.length]);
}

/** True when the lineup has Puerto Rico channels (shows the Puerto Rico news section). */
export function lineupHasPuertoRico(channels = []) {
  return channels.some((ch) => /(\bPR\b|puerto\s*rico)/i.test(`${ch.group || ""} ${ch.title || ""} ${ch.name || ""}`));
}

const US_STATE_CODES = {
  alabama: "AL", alaska: "AK", arizona: "AZ", arkansas: "AR", california: "CA", colorado: "CO", connecticut: "CT",
  delaware: "DE", florida: "FL", georgia: "GA", hawaii: "HI", idaho: "ID", illinois: "IL", indiana: "IN", iowa: "IA",
  kansas: "KS", kentucky: "KY", louisiana: "LA", maine: "ME", maryland: "MD", massachusetts: "MA", michigan: "MI",
  minnesota: "MN", mississippi: "MS", missouri: "MO", montana: "MT", nebraska: "NE", nevada: "NV", "new hampshire": "NH",
  "new jersey": "NJ", "new mexico": "NM", "new york": "NY", "north carolina": "NC", "north dakota": "ND", ohio: "OH",
  oklahoma: "OK", oregon: "OR", pennsylvania: "PA", "rhode island": "RI", "south carolina": "SC", "south dakota": "SD",
  tennessee: "TN", texas: "TX", utah: "UT", vermont: "VT", virginia: "VA", washington: "WA", "west virginia": "WV",
  wisconsin: "WI", wyoming: "WY", "puerto rico": "PR", "district of columbia": "DC"
};

export function stateCodeFromName(name = "") {
  return US_STATE_CODES[String(name || "").trim().toLowerCase()] || "";
}

/** Two-letter state/territory from a location like "Champions Gate, FL" (PR for Puerto Rico). */
export function locationStateCode(location = "") {
  if (/puerto\s*rico/i.test(location)) return "PR";
  const m = /,\s*([A-Z]{2})\b/.exec(String(location).toUpperCase());
  return m ? m[1] : "";
}

// Florida state roads that are signed as toll roads (Florida toll shield).
const FL_TOLL_ROUTES = new Set(["91", "112", "408", "414", "417", "429", "451", "453", "528", "538", "568", "570", "589", "618", "821", "836", "874", "878", "924"]);

/** Green guide sign (white text) for county roads and named roads without a route shield. */
export function greenRoadSign(label = "") {
  return { kind: "green", label: String(label).trim().toUpperCase().slice(0, 22) };
}

/** Spelled-out road name next to its shield: I-4 → INTERSTATE 4, SR-528 → STATE ROAD 528. Null for named roads. */
export function roadDisplayName(road = "") {
  const text = String(road).toUpperCase().replace(/\s+/g, " ").trim();
  let m = /^I[-\s]?(\d{1,3})\b/.exec(text);
  if (m) return `INTERSTATE ${m[1]}`;
  if ((m = /^US[-\s]?(\d{1,3})\b/.exec(text))) return `US HIGHWAY ${m[1]}`;
  if ((m = /^CR[-\s]?(\d{1,4})\b/.exec(text))) return `COUNTY ROAD ${m[1]}`;
  if ((m = /^PR[-\s]?(\d{1,4})\b/.exec(text))) return `CARRETERA ${m[1]}`;
  if ((m = /^(SR|FL|GA|TX|SH|VA|STATE ROAD|STATE ROUTE|HWY)[-\s]?(\d{1,4})\b/.exec(text))) return `STATE ROAD ${m[2]}`;
  return null;
}

/** Shield or green sign for a traffic road label; null only when there's no label. */
export function roadSignFor(road = "", stateCode = "") {
  const clean = String(road || "").trim();
  if (!clean || /^local roads$/i.test(clean)) return null;
  return parseRoadShield(clean, stateCode) || greenRoadSign(clean);
}

/**
 * Road shield for a traffic road label (TomTom roadNumbers, e.g. "I-4", "US-192", "SR-528").
 * Artwork: OpenStreetMap Americana (CC0), see /assets/shields/LICENSE.md. Padding boxes follow
 * Americana's shield definitions so the number sits inside the sign.
 */
export function parseRoadShield(road = "", stateCode = "") {
  const text = String(road).toUpperCase().replace(/\s+/g, " ").trim();
  let m = /^I[-\s]?(\d{1,3})\b/.exec(text);
  if (m) {
    const three = m[1].length >= 3;
    return { kind: "interstate", num: m[1], src: `/assets/shields/shield_us_interstate_${three ? 3 : 2}.svg`, w: three ? 25 : 20, h: 20, pad: [4, 4, 6, 5], color: "#fff" };
  }
  m = /^US[-\s]?(\d{1,3})\b/.exec(text);
  if (m) {
    const three = m[1].length >= 3;
    return { kind: "us", num: m[1], src: `/assets/shields/shield_badge_${three ? 3 : 2}.svg`, w: three ? 25 : 20, h: 20, pad: [3, 3, 4, 5], color: "#000" };
  }
  m = /^(SR|FL|GA|TX|SH|VA|PR|STATE ROAD|STATE ROUTE|HWY|CR)[-\s]?(\d{1,4})\b/.exec(text);
  if (!m) return null;
  const prefix = m[1];
  const num = m[2];
  const state = ["FL", "GA", "TX", "VA", "PR"].includes(prefix) ? prefix : prefix === "SH" ? "TX" : (stateCode || "");
  const three = num.length >= 3;
  if (prefix === "CR") return greenRoadSign(`CR ${num}`);
  if (state === "FL") {
    if (FL_TOLL_ROUTES.has(num)) return { kind: "fl-toll", num, src: "/assets/shields/shield_us_fl_toll.svg", w: 20, h: 22, pad: [2, 5, 7.5, 4.5], color: "#000" };
    return { kind: "fl", num, src: `/assets/shields/shield_us_fl_${three ? 3 : 2}.svg`, w: three ? 25 : 20, h: 20, pad: [2, 4.5, 6, 4], color: "#000" };
  }
  if (state === "GA") return { kind: "ga", num, src: `/assets/shields/shield_us_ga_${three ? 3 : 2}.svg`, w: three ? 26 : 20, h: 20, pad: [3, 4, 5, 4], color: "#000" };
  if (state === "VA") return { kind: "box", num, w: three ? 25 : 20, h: 20, pad: [2, 2, 2, 5], color: "#000", shape: "escutcheon" };
  return { kind: "box", num, w: three ? 25 : 20, h: 20, pad: [2, 2, 2, 2], color: "#000", shape: "rounded" };
}

function gameSection(g, nowMs) {
  if (g.isLive) return "LIVE";
  if (g.isFinal) return "FINAL";
  const start = Number(g.startMs || 0);
  if (!start) return "TODAY";
  const d = new Date(start);
  const n = new Date(nowMs);
  return d.getFullYear() === n.getFullYear() && d.getMonth() === n.getMonth() && d.getDate() === n.getDate() ? "TODAY" : "UPCOMING";
}

/** Only real alerts count as breaking: "BREAKING: …", "Tornado warning", "Amber Alert" — not "New restaurant alert". */
const BREAKING_HEADLINE = new RegExp([
  "^\\W*(?:breaking(?: news)?|urgent|just in|alert)\\s*[:|\\-–—]",
  "\\bbreaking news\\b",
  "\\b(?:amber|silver) alert\\b",
  "\\b(?:tornado|hurricane|tropical storm|flash flood|tsunami|severe thunderstorm|storm surge) (?:warning|emergency)\\b",
  "\\b(?:mandatory evacuations?|evacuation orders?|evacuations? ordered|state of emergency)\\b"
].join("|"), "i");
export function isBreakingHeadline(title) {
  return BREAKING_HEADLINE.test(String(title || ""));
}

/** Live games that open each loop, and how many come back between the other sections. */
const TICKER_LEAD_GAMES = 6;
const TICKER_REPEAT_GAMES = 2;

/**
 * Loop order: urgent items, live games, then each section with a couple of live games in between, then the
 * rest of the scores. [repeat] marks a live game that is shown again (the renderer skips its intro).
 */
export function planTickerOrder({ urgent = [], live = [], sections = [], closing = [], cycle = 0, repeat = (x) => x } = {}) {
  const lead = rotatingWindow(live, cycle, TICKER_LEAD_GAMES);
  const rest = live.filter((x) => !lead.includes(x));
  const pool = [...rest, ...lead];
  const out = [...urgent, ...lead];
  let next = 0;
  const filled = sections.filter((s) => s.length);
  filled.forEach((section, i) => {
    out.push(...section);
    if (i === filled.length - 1) return;
    for (let n = 0; n < Math.min(TICKER_REPEAT_GAMES, pool.length); n++) out.push(repeat(pool[next++ % pool.length]));
  });
  return [...out, ...closing.filter((x) => !lead.includes(x))];
}

/**
 * One loop: urgent alerts → live games → news → weather → traffic → flights (live games return between
 * them) → the remaining scores. Labels on the crawl: see tickerItemHead.
 */
export function buildTickerSlides({ games = [], weather = null, trafficIncidents = [], headlines = [], flights = [], options = {}, cycle = 0, includePuertoRico = false, nowMs = Date.now() } = {}) {
  const opts = {
    showFlights: options.showFlights !== false,
    showSports: options.showSports !== false,
    showWeather: options.showWeather !== false,
    showTraffic: options.showTraffic !== false,
    showNews: options.showNews !== false,
    showLocation: options.showLocation !== false
  };
  const city = opts.showLocation && weather?.location ? weather.location.split(",")[0].trim().toUpperCase() : "";
  const news = [];
  const weatherSlides = [];
  const traffic = [];
  const flightSlides = [];
  const sports = [];

  const trafficFourth = (inc) => {
    if (!inc || inc.severity === "CLEAR") return null;
    if (inc.kind === "travel") {
      const d = Number(inc.delayMinutes || 0);
      if (d >= 10) return { label: "HEAVY", icon: "traffic", tone: "major" };
      if (d >= 4) return { label: "DELAY", icon: "warning", tone: "moderate" };
      return null;
    }
    const hay = `${inc.event || ""} ${inc.summary || ""}`;
    if (/\b(crash|accident|collision|wreck)\b/i.test(hay)) return { label: "CRASH", icon: "crash", tone: "major" };
    if (/\b(closed|closure|roadwork|construction)\b/i.test(hay)) return { label: "CLOSED", icon: "closed", tone: "major" };
    if (inc.severity === "MAJOR") return { label: "MAJOR", icon: "warning", tone: "major" };
    if (inc.severity === "MODERATE") return { label: "HEAVY", icon: "traffic", tone: "moderate" };
    return { label: "MINOR", icon: "warning", tone: "minor" };
  };

  if (opts.showNews && Array.isArray(headlines)) {
    const sections = [
      ["local", "LOCAL"],
      ["national", "NATIONAL"],
      ...(includePuertoRico ? [["pr", "PUERTO RICO"]] : [])
    ];
    for (const [scope, sub] of sections) {
      const items = rotatingWindow(headlines.filter((h) => h.scope === scope), cycle, TICKER_NEWS_COUNTS[scope]);
      items.forEach((headline) => {
        const breaking = isBreakingHeadline(headline.title);
        news.push({
          type: "news", category: "NEWS", sub, durationMs: breaking ? 5000 : TICKER_SLIDE_MS, headline,
          third: breaking ? { label: "BREAKING", live: true } : null,
          fourth: null
        });
      });
    }
  }

  if (opts.showWeather && weather) {
    const hasWxAlert = (Array.isArray(weather.alerts) && weather.alerts.length > 0)
      || [95, 96, 99].includes(Number(weather.code))
      || Number(weather.windMph || 0) >= 35;
    weatherSlides.push({
      type: "weather_now", category: "WEATHER", sub: "NOW", durationMs: hasWxAlert ? 5000 : TICKER_SLIDE_MS, weather,
      third: city ? { label: city } : null,
      fourth: hasWxAlert ? { label: "ALERT", icon: "warning", tone: "major" } : null
    });
    const days = Array.isArray(weather.forecast) ? weather.forecast.slice(0, 5) : [];
    if (days.length) {
      weatherSlides.push({
        type: "weather_week", category: "WEATHER", sub: "5-DAY", durationMs: 7000, days,
        third: null, fourth: null
      });
    }
  }

  if (opts.showTraffic && Array.isArray(trafficIncidents) && trafficIncidents.length) {
    const stateCode = weather?.stateCode || locationStateCode(weather?.location || "");
    const near = city ? `NEAR ${city}` : "LOCAL ROADS";
    const isTravel = (x) => x?.kind === "travel" && Number(x.minutes) > 0;
    const third = (x, subLabel) => {
      const shield = roadSignFor(x.road, stateCode);
      if (shield && shield.kind !== "green") return { shield };
      const lbl = shield?.label || (x.road && x.road !== "LOCAL ROADS" ? x.road : "");
      if (!lbl || lbl.trim().toUpperCase() === String(subLabel || "").trim().toUpperCase()) return null;
      return shield ? { shield } : { label: lbl };
    };
    trafficIncidents.filter(isTravel).forEach((incident) => {
      const f4 = trafficFourth(incident);
      traffic.push({
        type: "traffic", travel: true, category: "TRAFFIC", sub: "TRAVEL TIMES",
        durationMs: f4?.tone === "major" ? 5000 : TICKER_SLIDE_MS, incident, stateCode,
        third: third(incident, "TRAVEL TIMES"), fourth: f4
      });
    });
    trafficIncidents.filter((x) => !isTravel(x)).forEach((incident) => {
      const clear = incident.severity === "CLEAR";
      const subLabel = clear ? (city || "LOCAL ROADS") : (String(incident.area || "").trim().toUpperCase() || city || "LOCAL ROADS");
      const f4 = clear ? null : trafficFourth(incident);
      const dur = clear || incident.severity === "MINOR" ? 3500 : f4?.tone === "major" ? 5000 : TICKER_SLIDE_MS;
      traffic.push({
        type: "traffic", category: "TRAFFIC", sub: subLabel, durationMs: dur, incident, stateCode,
        third: clear ? null : third(incident, subLabel), fourth: f4
      });
    });
  }

  // At most one aircraft overhead and one airport board item per loop; emergencies and ground stops come first.
  if (opts.showFlights && Array.isArray(flights) && flights.length) {
    const near = city ? `NEAR ${city}` : "";
    const isAlert = (f) => Boolean(f.emergency) || f.status === "GROUND STOP" || f.status === "CLOSED";
    const pick = (list) => {
      const alerts = list.filter(isAlert);
      return rotatingWindow(alerts.length ? alerts : list, cycle, 1);
    };
    const add = (flight, sub, detail) => flightSlides.push({
      type: "flight", category: "FLIGHTS", sub, durationMs: isAlert(flight) ? 5000 : TICKER_SLIDE_MS, flight,
      third: detail ? { label: detail } : null,
      fourth: isAlert(flight) ? { label: "ALERT", icon: "warning", tone: "major" } : null
    });
    pick(flights.filter((f) => f.kind === "overhead")).forEach((f) =>
      add(f, "OVERHEAD", [f.distanceMi > 0 ? `${f.distanceMi} MI` : "", f.bearing || ""].filter(Boolean).join(" ")));
    pick(flights.filter((f) => f.kind === "departure" || f.kind === "arrival")).forEach((f) =>
      add(f, `${f.airport || ""} ${f.kind === "departure" ? "DEPARTURES" : "ARRIVALS"}`.trim(), f.time || ""));
  }

  if (opts.showSports) {
    for (const league of LEAGUE_ENDPOINTS) {
      const leagueGames = games.filter((g) => g.league === league.key);
      if (!leagueGames.length) continue;
      for (const section of ["LIVE", "FINAL", "TODAY", "UPCOMING"]) {
        const items = rotatingWindow(leagueGames.filter((g) => gameSection(g, nowMs) === section), cycle, TICKER_GAMES_PER_SECTION);
        items.forEach((game) => sports.push({
          type: "game", category: "SPORTS", sub: league.label.toUpperCase(), league: league.key, section,
          durationMs: section === "LIVE" ? 5000 : TICKER_SLIDE_MS, game, third: { label: section, live: section === "LIVE" }
        }));
      }
    }
  }

  // Active alerts move to the front of the loop (moved, not copied: each shows once per loop).
  const isUrgent = (s) =>
    (s.type === "news" && s.third?.label === "BREAKING") || (s.type === "weather_now" && s.fourth) || (s.type === "flight" && s.fourth);
  const urgent = [...news, ...weatherSlides, ...flightSlides].filter(Boolean).filter(isUrgent).slice(0, 2);
  const others = (list) => list.filter((s) => !urgent.includes(s));
  const live = sports.filter((s) => s.section === "LIVE");
  const slides = planTickerOrder({
    urgent: urgent.map((s) => ({ ...s, priority: true })),
    live,
    sections: [others(news), others(weatherSlides), traffic, others(flightSlides)],
    closing: sports,
    cycle,
    repeat: (s) => ({ ...s, quick: true })
  });
  // Nothing to show (every section off, or no data yet): just the brand.
  if (!slides.length) slides.push({ type: "brand", category: "", sub: "", third: null, fourth: null, durationMs: TICKER_SLIDE_MS });
  return slides;
}

/** Name on the pinned ribbon: the league for games, otherwise the category. */
export function tickerSection(slide) {
  return (slide?.type === "game" ? slide.sub : slide?.category) || "";
}

const BUMPER_IN_MS = 380;
const BUMPER_OUT_AT_MS = 1050;
const BUMPER_TOTAL_MS = 1450;
const BUMPER_TITLES = { NCAAF: "COLLEGE FOOTBALL", NCAAB: "COLLEGE BASKETBALL", EPL: "PREMIER LEAGUE", UCL: "CHAMPIONS LEAGUE", F1: "FORMULA 1" };

/** The full-bar title shown when the crawl moves from one section to another; null when it stays in the same one. */
export function tickerBumperTitle(from, to) {
  const before = from && tickerSection(from);
  const section = tickerSection(to);
  return before && section && before !== section ? BUMPER_TITLES[section] || section : null;
}

/** Where a bumper is after `ms`: `wipe` 0-1 across the bar, `fold` 0-1 back into the ribbon, `covered` when it hides the bar. */
export function tickerBumperPhase(ms) {
  const ease = (from, to) => 1 - (1 - Math.min(1, Math.max(0, (ms - from) / (to - from)))) ** 3;
  return {
    wipe: ease(0, BUMPER_IN_MS), fold: ease(BUMPER_OUT_AT_MS, BUMPER_TOTAL_MS), title: ease(120, 520),
    covered: ms >= BUMPER_IN_MS && ms < BUMPER_OUT_AT_MS, done: ms >= BUMPER_TOTAL_MS
  };
}

/** Traffic is shown one item at a time beside a ribbon with its city and road. */
export function isHeldSlide(slide) {
  return slide?.type === "traffic";
}

const HELD_PUSH_MS = 480;
const HELD_MS = 4500;
const HELD_LEAD_MS = 2000;
const HELD_TAIL_MS = 1500;
const HELD_AT = 0.5;
const MIN_SECTION_MS = 4000;

/**
 * Moves a held item's clock by `dt`: it slides in (`push` 0-1) and stands still; one with `overflow` waits,
 * crawls to its end and waits again. `done` when it has been read. `still` (reduced motion) skips the movement.
 */
export function stepHeld(held, { dt, distance, overflow = 0, still = false }) {
  held.ms = (held.ms || 0) + dt;
  held.crawl ||= 0;
  held.tail ||= 0;
  const readMs = held.ms - (still ? 0 : HELD_PUSH_MS);
  held.push = still ? 1 : 1 - (1 - Math.min(1, held.ms / HELD_PUSH_MS)) ** 3;
  if (overflow <= 0) held.done = readMs >= HELD_MS;
  else {
    if (readMs >= (still ? HELD_MS : HELD_LEAD_MS)) {
      if (held.crawl < overflow) held.crawl = still ? overflow : Math.min(overflow, held.crawl + distance);
      else held.tail += dt;
    }
    held.done = held.tail >= (still ? HELD_MS : HELD_TAIL_MS);
  }
  return held;
}

/** The ribbon's two parts. Traffic was just announced by the bumper, so its ribbon goes straight to [city|road sign]. */
export function tickerRibbon(slide) {
  if (slide?.type === "traffic" && slide.incident?.severity !== "CLEAR" && slide.sub) return [slide.sub, slide.third || null];
  return [tickerSection(slide), tickerSubsection(slide)];
}

/** Second part of the pinned ribbon: [NFL|LIVE], [NEWS|LOCAL], [WEATHER|ORLANDO]. */
export function tickerSubsection(slide) {
  if (!slide?.category) return null;
  if (slide.type === "news" && slide.third) return { label: slide.third.label, tone: "major" };
  if ((slide.type === "weather_now" || slide.type === "flight") && slide.fourth) return { label: "ALERT", tone: "major" };
  if (slide.type === "game" || slide.type === "weather_now") return slide.third || { label: slide.sub };
  return slide.sub ? { label: slide.sub } : null;
}

/**
 * What an item carries on the crawl besides its data: a section chip when the section changes, and a
 * short label (LIVE, BREAKING, a road shield, the city, …) when the data doesn't already say it.
 */
export function tickerItemHead(slide, prev = null) {
  const section = tickerSection(slide);
  const chip = section && section !== tickerSection(prev) ? section : "";
  const alert = { label: "ALERT", tone: "major" };
  let label = slide.sub ? { label: slide.sub } : null;
  switch (slide.type) {
    case "game": label = slide.third?.live ? slide.third : null; break; // FINAL and start times are in the score line
    case "news": label = slide.third ? { label: slide.third.label, tone: "major" } : label; break;
    case "weather_now": label = slide.fourth ? alert : slide.third || null; break;
    case "flight": label = slide.fourth ? alert : label; break;
    case "traffic": return { chip: "", label: null }; // the ribbon has both
  }
  // "LOCAL" is said once per run, not on every item.
  const repeats = !chip && prev?.sub === slide.sub && label?.label === slide.sub && slide.type === "news";
  return { chip, label: repeats ? null : label };
}

const DAY_NAMES = ["SUNDAY", "MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY"];
function fullDayName(day) {
  const d = day?.date ? new Date(`${String(day.date).slice(0, 10)}T12:00:00`) : null;
  if (d && !Number.isNaN(d.getTime())) return DAY_NAMES[d.getDay()];
  const short = String(day?.day || "").toUpperCase();
  return DAY_NAMES.find((n) => n.startsWith(short.slice(0, 3))) || short;
}

export function projectProgramsToTimeline(programs = [], windowStartMs, windowEndMs) {
  const span = Math.max(1, windowEndMs - windowStartMs);
  return programs
    .filter((p) => p.stop > windowStartMs && p.start < windowEndMs)
    .sort((a, b) => a.start - b.start)
    .map((p) => {
      const clampedStart = Math.max(p.start, windowStartMs);
      const clampedStop = Math.min(p.stop, windowEndMs);
      const leftPct = ((clampedStart - windowStartMs) / span) * 100;
      const widthPct = Math.max(2, ((clampedStop - clampedStart) / span) * 100);
      return { ...p, leftPct, widthPct };
    });
}

export function resolveGuideLayoutMode(viewportWidth, userPreference = null) {
  if (userPreference === "cards" || userPreference === "grid") return userPreference;
  return Number(viewportWidth || 0) <= 720 ? "cards" : "grid";
}

export function stepSurferIndex(currentIdx, delta, total) {
  if (!total || total <= 0) return -1;
  const base = currentIdx < 0 ? 0 : currentIdx;
  return (base + delta + total) % total;
}

/** Samsung remotes send key codes of their own, most without a usable `key`. */
const REMOTE_KEYS = {
  10009: "Escape", 427: "ChannelUp", 428: "ChannelDown", 10252: "MediaPlayPause", 415: "MediaPlay", 19: "MediaPause",
  413: "MediaStop", 10073: "ChannelList", 458: "Guide", 457: "Info"
};
export function remoteKey(event) {
  return REMOTE_KEYS[event.keyCode] || event.key || "";
}

export function findBestSpatialCandidate(originRect, candidates, direction) {
  if (!originRect || !Array.isArray(candidates) || !candidates.length) return null;
  const ox = originRect.left + originRect.width / 2;
  const oy = originRect.top + originRect.height / 2;
  let best = null;
  let bestScore = Infinity;

  for (const item of candidates) {
    const r = item.rect;
    const cx = r.left + r.width / 2;
    const cy = r.top + r.height / 2;
    const dx = cx - ox;
    const dy = cy - oy;

    let primary = 0;
    let secondary = 0;
    if (direction === "right") {
      if (dx <= 4) continue;
      primary = dx;
      secondary = Math.abs(dy);
    } else if (direction === "left") {
      if (dx >= -4) continue;
      primary = -dx;
      secondary = Math.abs(dy);
    } else if (direction === "down") {
      if (dy <= 4) continue;
      primary = dy;
      secondary = Math.abs(dx);
    } else if (direction === "up") {
      if (dy >= -4) continue;
      primary = -dy;
      secondary = Math.abs(dx);
    } else {
      continue;
    }

    // Left and right stay in the row: at its end, nothing beats a jump to something far above or below.
    const sideways = direction === "left" || direction === "right";
    if (sideways && secondary > (originRect.height + r.height) / 2 + 60) continue;

    // Straight above or below counts as aligned even when the widths differ, or a wide button gets skipped.
    if (!sideways && r.left < originRect.left + originRect.width && r.left + r.width > originRect.left) secondary /= 4;

    // Strongly favor elements aligned along the movement axis
    const score = primary + secondary * 2.4;
    if (score < bestScore) {
      bestScore = score;
      best = item;
    }
  }
  return best;
}

function escapeHtml(value) {
  return String(value ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

/** bluebird: line-art weather icons for the ticker (emoji draw differently on every TV and browser). */
const WX_SVG = {
  sun: '<circle cx="12" cy="12" r="4"/><path d="M12 2v2M12 20v2M2 12h2M20 12h2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4"/>',
  partly: '<path d="M8 3v1.5M3.5 8H2M4.6 4.6l1 1M12.4 4.6l-1 1"/><path d="M5.5 10.5a3.5 3.5 0 1 1 6.6-1.7"/><path d="M8 20h10a4 4 0 0 0 0-8 6 6 0 0 0-11.3 1.5A3.3 3.3 0 0 0 8 20z"/>',
  cloud: '<path d="M7 19h11a4.5 4.5 0 0 0 .5-9 6.5 6.5 0 0 0-12.4 2A3.5 3.5 0 0 0 7 19z"/>',
  fog: '<path d="M4 9h16M3 13h18M5 17h14"/>',
  rain: '<path d="M7 15h11a4.5 4.5 0 0 0 .5-9 6.5 6.5 0 0 0-12.4 2A3.5 3.5 0 0 0 7 15z"/><path d="M8 18l-1 3M12 18l-1 3M16 18l-1 3"/>',
  snow: '<path d="M12 3v18M4.2 7.5l15.6 9M4.2 16.5l15.6-9"/>',
  storm: '<path d="M7 14h11a4.5 4.5 0 0 0 .5-9 6.5 6.5 0 0 0-12.4 2A3.5 3.5 0 0 0 7 14z"/><path d="M13 14l-3 5h4l-3 4"/>'
};
const WX_COLORS = { sun: "#ffd43b", partly: "#ffd43b", cloud: "#c9d1dc", fog: "#c9d1dc", rain: "#8fd3ff", snow: "#e0f2fe", storm: "#fcd34d" };
function weatherIconKey(code) {
  if (code === 0) return "sun";
  if (code === 1 || code === 2) return "partly";
  if (code === 3) return "cloud";
  if (code === 45 || code === 48) return "fog";
  if ((code >= 51 && code <= 67) || (code >= 80 && code <= 82)) return "rain";
  if ((code >= 71 && code <= 77) || code === 85 || code === 86) return "snow";
  if (code >= 95 && code <= 99) return "storm";
  return "partly";
}
function weatherIconSvg(code, size = 22) {
  const key = weatherIconKey(code);
  return `<svg class="tk-wx-icon" width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" stroke="${WX_COLORS[key]}" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${WX_SVG[key]}</svg>`;
}

/** bluebird: one badge style for the ticker. tone: live | final | clock | net | major | moderate | minor | ok | info | teal | code */
function tkBadge(text, tone) {
  return `<span class="tk-badge tk-badge-${tone}">${tone === "live" ? '<span class="tk-badge-dot"></span>' : ""}${escapeHtml(text)}</span>`;
}

function weatherGlyph(code) {
  if (code === 0) return "☀";
  if (code === 1 || code === 2) return "⛅";
  if (code === 3) return "☁";
  if (code === 45 || code === 48) return "🌫";
  if ((code >= 51 && code <= 67) || (code >= 80 && code <= 82)) return "🌧";
  if ((code >= 71 && code <= 77) || code === 85 || code === 86) return "❄";
  if (code >= 95 && code <= 99) return "⛈";
  return "⛅";
}

function weatherCondition(code) {
  if (code === 0) return "Clear";
  if (code === 1) return "Mostly Clear";
  if (code === 2) return "Partly Cloudy";
  if (code === 3) return "Overcast";
  if (code === 45 || code === 48) return "Fog";
  if (code >= 51 && code <= 57) return "Drizzle";
  if (code >= 61 && code <= 67) return "Rain";
  if (code >= 71 && code <= 77) return "Snow";
  if (code >= 80 && code <= 82) return "Showers";
  if (code >= 95 && code <= 99) return "Thunderstorms";
  return "Fair";
}

function weatherSkyClass(code) {
  if (code >= 95) return "sky-storm";
  if ((code >= 51 && code <= 67) || (code >= 80 && code <= 82)) return "sky-rain";
  return "sky-clear";
}

function shortDay(dateStr) {
  const dt = new Date(`${dateStr}T12:00:00`);
  if (Number.isNaN(dt.getTime())) return String(dateStr || "").slice(0, 3).toUpperCase();
  return dt.toLocaleDateString("en-US", { weekday: "short" }).toUpperCase();
}

function parseXmltvDate(raw) {
  const m = String(raw || "").trim().match(/^(\d{4})(\d{2})(\d{2})(\d{2})(\d{2})(\d{2})?\s*(Z|UTC|GMT|[+-]\d{2}(?::?\d{2})?)?/i);
  if (!m) return 0;
  const sec = m[6] || "00";
  const rawTz = (m[7] || "").trim().toUpperCase();
  let tz = "Z";
  if (rawTz && rawTz !== "Z" && rawTz !== "UTC" && rawTz !== "GMT") {
    const clean = rawTz.replace(":", "");
    tz = clean.length >= 5 ? `${clean.slice(0, 3)}:${clean.slice(3, 5)}` : `${clean.slice(0, 3)}:00`;
  }
  const iso = `${m[1]}-${m[2]}-${m[3]}T${m[4]}:${m[5]}:${sec}${tz}`;
  const t = Date.parse(iso);
  return Number.isFinite(t) ? t : 0;
}

export function resolveEpgCategoryBucket(category = "", channelGroup = "") {
  const hay = `${String(category || "")} ${String(channelGroup || "")}`.toLowerCase();
  if (/\b(sport|sports|nba|nfl|mlb|nhl|ncaa|soccer|football|baseball|basketball|boxing|ufc|mma|golf|tennis|racing|f1|espn|ppv|live event)\b/.test(hay)) return "sports";
  if (/\b(movie|movies|film|cinema|thriller|action|sci-fi|horror|romcom|feature|hbo|showtime|starz|cinemax)\b/.test(hay)) return "movies";
  if (/\b(news|weather|business|politics|headline|cnn|msnbc|fox news|cnbc|bbc|noticias)\b/.test(hay)) return "news";
  if (/\b(kid|kids|children|family|animation|cartoon|disney|nick|pbs kids|juvenil|infantil)\b/.test(hay)) return "kids";
  if (/\b(entertainment|comedy|drama|reality|talk|variety|music|documentary|lifestyle|series|sitcom|local|network)\b/.test(hay)) return "entertainment";
  return "general";
}

export function getEpgBadges(prog = null, ch = null) {
  const now = Date.now();
  const bucket = resolveEpgCategoryBucket(prog?.category, ch?.group);
  const isLive = Boolean(prog?.isLive || ch?.isLiveEvent || (prog && prog.start <= now && prog.stop > now && bucket === "sports"));
  const isNew = Boolean(prog?.isNew);
  const rawQuality = String(prog?.quality || "").trim().toUpperCase();
  const titleHint = `${ch?.title || ""} ${prog?.title || ""}`;
  const quality = rawQuality || (/\b(4k|uhd)\b/i.test(titleHint) ? "4K" : /\b(hd|fhd|1080p|720p)\b/i.test(titleHint) ? "HD" : "");
  const categoryLabel = String(prog?.category || ch?.group || (quality || "TV")).trim();
  return { isLive, isNew, quality, bucket, categoryLabel };
}

export function parseSeriesMetadata(movie = {}) {
  const title = String(movie?.title || "").trim();
  const explicitSeries = String(movie?.series_title || movie?.seriesTitle || "").trim();
  const explicitSeason = Number(movie?.season_number ?? movie?.seasonNumber ?? 0);
  const explicitEpisode = Number(movie?.episode_number ?? movie?.episodeNumber ?? 0);
  if (explicitSeries) {
    return {
      isEpisode: true,
      seriesTitle: explicitSeries,
      season: explicitSeason > 0 ? explicitSeason : 1,
      episode: explicitEpisode > 0 ? explicitEpisode : 1,
      episodeTitle: title
    };
  }
  const sxe = title.match(/^(.+?)\s*[-–:|]?\s*S(\d{1,2})\s*E(\d{1,3})(?:\s*[-–:|]\s*(.*))?$/i);
  if (sxe) {
    return {
      isEpisode: true,
      seriesTitle: sxe[1].trim(),
      season: Math.max(1, Number(sxe[2])),
      episode: Math.max(1, Number(sxe[3])),
      episodeTitle: (sxe[4] || "").trim() || `Episode ${Number(sxe[3])}`
    };
  }
  const verbose = title.match(/^(.+?)\s*[-–:|]?\s*Season\s+(\d{1,2})\s*(?:Episode|Ep\.?)\s+(\d{1,3})(?:\s*[-–:|]\s*(.*))?$/i);
  if (verbose) {
    return {
      isEpisode: true,
      seriesTitle: verbose[1].trim(),
      season: Math.max(1, Number(verbose[2])),
      episode: Math.max(1, Number(verbose[3])),
      episodeTitle: (verbose[4] || "").trim() || `Episode ${Number(verbose[3])}`
    };
  }
  return { isEpisode: false, seriesTitle: "", season: 0, episode: 0, episodeTitle: title };
}

export function groupMoviesCatalog(movies = [], vodProgress = {}) {
  const seriesMap = new Map();
  const standalone = [];

  for (const mv of movies) {
    const parsed = parseSeriesMetadata(mv);
    if (parsed.isEpisode && parsed.seriesTitle) {
      const key = parsed.seriesTitle.toLowerCase();
      if (!seriesMap.has(key)) {
        seriesMap.set(key, {
          id: `series:${key.replace(/[^a-z0-9]+/g, "-")}`,
          title: parsed.seriesTitle,
          poster_url: mv.poster_url || "",
          backdrop_url: mv.backdrop_url || "",
          description: mv.description || "",
          release_year: mv.release_year || null,
          genres: Array.isArray(mv.genres) ? [...mv.genres] : [],
          episodes: []
        });
      }
      const entry = seriesMap.get(key);
      if (!entry.poster_url && mv.poster_url) entry.poster_url = mv.poster_url;
      if (!entry.backdrop_url && mv.backdrop_url) entry.backdrop_url = mv.backdrop_url;
      if (!entry.description && mv.description) entry.description = mv.description;
      entry.episodes.push({ ...mv, _season: parsed.season, _episode: parsed.episode, _episodeTitle: parsed.episodeTitle });
    } else {
      standalone.push(mv);
    }
  }

  const series = [];
  for (const s of seriesMap.values()) {
    s.episodes.sort((a, b) => a._season - b._season || a._episode - b._episode);
    const seasons = new Map();
    for (const ep of s.episodes) {
      if (!seasons.has(ep._season)) seasons.set(ep._season, []);
      seasons.get(ep._season).push(ep);
    }
    s.seasons = seasons;
    s.seasonCount = seasons.size;
    s.episodeCount = s.episodes.length;
    series.push(s);
  }

  const continueWatching = movies
    .map((m) => ({ movie: m, prog: vodProgress?.[String(m.id)] }))
    .filter(({ prog }) => prog && !prog.completed && Number(prog.positionSec || 0) >= 10)
    .sort((a, b) => Number(b.prog.updatedAt || 0) - Number(a.prog.updatedAt || 0))
    .map((x) => x.movie);

  const recentlyAdded = [...standalone].sort((a, b) => {
    const ta = Date.parse(a.created_at || "") || 0;
    const tb = Date.parse(b.created_at || "") || 0;
    if (ta !== tb) return tb - ta;
    return Number(b.release_year || 0) - Number(a.release_year || 0);
  });

  const genreMap = new Map();
  for (const m of standalone) {
    const list = Array.isArray(m.genres) && m.genres.length ? m.genres : [];
    for (const g of list) {
      const clean = String(g || "").trim();
      if (!clean) continue;
      if (!genreMap.has(clean)) genreMap.set(clean, []);
      genreMap.get(clean).push(m);
    }
  }
  const genreRails = [...genreMap.entries()].map(([genre, items]) => ({ genre, items }));
  const allGenres = ["ALL", ...(series.length ? ["SERIES"] : []), ...genreMap.keys()];

  const featured =
    continueWatching.find((m) => m.backdrop_url) ||
    recentlyAdded.find((m) => m.backdrop_url) ||
    continueWatching[0] ||
    recentlyAdded[0] ||
    movies[0] ||
    null;

  return { featured, continueWatching, recentlyAdded, standalone, series, genreRails, allGenres };
}

export function resolveLivePresentation({ playerOpen = false, liveStreamActive = false, activeTab = "home" } = {}) {
  if (playerOpen) return "fullscreen";
  if (!liveStreamActive) return "hidden";
  return activeTab === "guide" ? "backdrop" : "pip";
}

function detectDeviceLabel() {
  const ua = navigator.userAgent || "";
  if (/iPhone/i.test(ua)) return "iPhone · Safari";
  if (/iPad/i.test(ua)) return "iPad · Safari";
  if (/Android/i.test(ua)) return "Android · Web";
  if (/Macintosh/i.test(ua)) return "Mac · Browser";
  if (/Windows/i.test(ua)) return "Windows · Browser";
  return "Web Browser";
}

// ── Browser App Bootstrap ────────────────────────────────────────────────────
if (typeof document !== "undefined") {
  const $ = (id) => document.getElementById(id);

  const state = {
    sessionToken: "",
    viewer: null,
    activeTab: "home",
    playlists: [],
    events: [],
    channels: [],
    movies: [],
    stations: [],
    epgByTvgId: new Map(),
    games: [],
    weather: null,
    trafficIncidents: [],
    flights: [],
    headlines: [],
    hubWeatherLocation: "",
    guestName: "",
    guideCategory: "ALL",
    guideQuery: "",
    sportsLeague: "ALL",
    favorites: new Set(),
    recents: [],
    prefs: {
      holidayTheme: false,
      tickerEnabled: false,
      showSports: true,
      showTime: true,
      showLocation: true,
      showWeather: true,
      showTraffic: true,
      showNews: true,
      showFlights: true,
      localLocation: DEFAULT_LOCATION
    },
    pipChannel: null,
    pipHls: null,
    playerOpen: false,
    liveStreamActive: false,
    multiView: false,
    paneAChannel: null,
    paneBChannel: null,
    focusedPane: "A",
    hlsA: null,
    hlsB: null,
    drawerMode: null,
    osdTimer: null,
    radioStation: null,
    radioPlaying: false,
    tickerFrame: 0,
    snowRaf: null,
    sleepMinutes: 0,
    sleepTimerId: null,
    nyePreview: false,
    heartbeatId: null,
    currentActivity: "Home",
    guideModePref: null,
    activeGuideMode: "grid",
    epgSheetChannelKey: null,
    epgSheetProg: null,
    lastTabIndex: 0,
    guideSearchTimer: null,
    vodProgress: {},
    reminders: [],
    firedReminderIds: new Set(),
    vodSaveTimer: null,
    activeReminderChannelKey: null,
    reminderCheckTimer: null,
    moviesGenre: "ALL",
    moviesHeroId: null,
    activeSeriesId: null,
    activeSeriesSeason: 1
  };

  function isOverlayOpen(el) {
    return Boolean(el && !el.classList.contains("hidden") && !el._closing);
  }

  function openAnimatedOverlay(el) {
    if (!el) return;
    clearTimeout(el._closeTimer);
    el._closing = false;
    el.classList.remove("hidden");
    requestAnimationFrame(() => {
      if (!el._closing) el.classList.add("is-open");
    });
  }

  function closeAnimatedOverlay(el, delayMs = 230) {
    if (!el) return;
    clearTimeout(el._closeTimer);
    el._closing = true;
    el.classList.remove("is-open");
    el._closeTimer = setTimeout(() => {
      if (el._closing) {
        el.classList.add("hidden");
        el._closing = false;
      }
    }, delayMs);
  }

  function forceHideOverlay(el) {
    if (!el) return;
    clearTimeout(el._closeTimer);
    el._closing = false;
    el.classList.remove("is-open");
    el.classList.add("hidden");
  }

  function updateNavIndicator() {
    const nav = document.querySelector(".nav-tabs");
    const indicator = $("navIndicator");
    const activeBtn = nav?.querySelector(".nav-tab.active");
    if (!nav || !indicator || !activeBtn || activeBtn.offsetWidth === 0) {
      nav?.classList.remove("has-indicator");
      return;
    }
    nav.classList.add("has-indicator");
    indicator.style.width = `${activeBtn.offsetWidth}px`;
    indicator.style.transform = `translate3d(${activeBtn.offsetLeft}px, 0, 0)`;
  }

  function loadLocalPrefs() {
    try { state.prefs = { ...state.prefs, ...JSON.parse(localStorage.getItem(PREFS_KEY) || "{}") }; } catch {}
    try {
      const favs = JSON.parse(localStorage.getItem(FAVS_KEY) || "[]");
      if (Array.isArray(favs)) state.favorites = new Set(favs);
    } catch {}
    try {
      const recents = JSON.parse(localStorage.getItem(RECENTS_KEY) || "[]");
      if (Array.isArray(recents)) state.recents = recents;
    } catch {}
    try {
      const vod = JSON.parse(localStorage.getItem(VOD_PROGRESS_KEY) || "{}");
      if (vod && typeof vod === "object" && !Array.isArray(vod)) state.vodProgress = vod;
    } catch {}
    try {
      const rem = JSON.parse(localStorage.getItem(REMINDERS_KEY) || "[]");
      if (Array.isArray(rem)) state.reminders = rem;
    } catch {}
  }

  function saveLocalPrefs() {
    try { localStorage.setItem(PREFS_KEY, JSON.stringify(state.prefs)); } catch {}
  }

  function saveFavorites() {
    try { localStorage.setItem(FAVS_KEY, JSON.stringify([...state.favorites])); } catch {}
  }

  function saveVodProgressLocal() {
    try { localStorage.setItem(VOD_PROGRESS_KEY, JSON.stringify(state.vodProgress)); } catch {}
  }

  function saveRemindersLocal() {
    try { localStorage.setItem(REMINDERS_KEY, JSON.stringify(state.reminders)); } catch {}
  }

  function channelFavKey(chOrKey) {
    if (!chOrKey) return "";
    if (typeof chOrKey === "string") {
      const found = state.channels.find((c) => c.key === chOrKey || canonicalChannelKey(c) === chOrKey.toLowerCase());
      return found ? canonicalChannelKey(found) : chOrKey.trim().toLowerCase();
    }
    return canonicalChannelKey(chOrKey);
  }

  function isChannelFavorite(ch) {
    if (!ch) return false;
    return state.favorites.has(canonicalChannelKey(ch)) || state.favorites.has(ch.key);
  }

  function countLoadedFavorites() {
    return state.channels.filter((ch) => isChannelFavorite(ch)).length;
  }

  function pushCloudSyncState(patch) {
    if (!state.sessionToken) return;
    webApi("/api/v1/web/sync-state", {
      method: "PUT",
      body: JSON.stringify(patch)
    }).catch(() => {});
  }

  function applyCloudSyncState(cloud) {
    // Normalize any legacy local favorites (playlistId:itemId) into canonical keys
    const migratedLocal = new Set();
    let hadLegacyOrLocal = false;
    for (const raw of state.favorites) {
      const found = state.channels.find((c) => c.key === raw || canonicalChannelKey(c) === String(raw).toLowerCase());
      const canon = found ? canonicalChannelKey(found) : String(raw || "").trim().toLowerCase();
      if (canon) {
        migratedLocal.add(canon);
        if (canon !== raw) hadLegacyOrLocal = true;
      }
    }

    const cloudFavs = Array.isArray(cloud?.favorites) ? cloud.favorites.map((k) => String(k).trim().toLowerCase()).filter(Boolean) : [];
    const mergedFavs = new Set([...cloudFavs, ...migratedLocal]);
    const localExtraFavs = [...migratedLocal].some((k) => !cloudFavs.includes(k));
    state.favorites = mergedFavs;
    saveFavorites();

    // Merge VOD resume progress by updatedAt
    const cloudVod = cloud?.vodProgress && typeof cloud.vodProgress === "object" ? cloud.vodProgress : {};
    const mergedVod = { ...cloudVod };
    let localExtraVod = false;
    for (const [movieId, localEntry] of Object.entries(state.vodProgress || {})) {
      const cEntry = mergedVod[movieId];
      if (!cEntry || (Number(localEntry?.updatedAt || 0) > Number(cEntry?.updatedAt || 0))) {
        if (!localEntry?.completed && Number(localEntry?.positionSec || 0) >= 10) {
          mergedVod[movieId] = localEntry;
          localExtraVod = true;
        }
      }
    }
    state.vodProgress = mergedVod;
    saveVodProgressLocal();

    // Merge upcoming reminders (pruning expired)
    const now = Date.now();
    const cloudReminders = Array.isArray(cloud?.reminders) ? cloud.reminders : [];
    const seenRem = new Set();
    const mergedReminders = [...cloudReminders, ...(state.reminders || [])].filter((r) => {
      if (!r || !r.id || !r.startMs) return false;
      const expiry = r.stopMs > r.startMs ? r.stopMs : r.startMs + 30 * 60_000;
      if (expiry < now - 5 * 60_000) return false;
      if (seenRem.has(r.id)) return false;
      seenRem.add(r.id);
      return true;
    }).sort((a, b) => a.startMs - b.startMs);
    const localExtraRem = mergedReminders.length > cloudReminders.length;
    state.reminders = mergedReminders;
    saveRemindersLocal();

    if ((localExtraFavs || hadLegacyOrLocal || localExtraVod || localExtraRem) && !cloud?.tablePending) {
      pushCloudSyncState({
        favorites: [...state.favorites],
        favoritesMode: "merge",
        vodProgress: state.vodProgress,
        reminders: state.reminders,
        remindersMode: "merge"
      });
    }
  }

  function reminderIdFor(ch, prog) {
    if (!ch || !prog?.start) return "";
    return `${canonicalChannelKey(ch)}:${prog.start}`;
  }

  function isProgramReminded(ch, prog) {
    const id = reminderIdFor(ch, prog);
    return Boolean(id && state.reminders.some((r) => r.id === id));
  }

  function toggleProgramReminder(ch, prog) {
    if (!ch || !prog?.start) return false;
    const id = reminderIdFor(ch, prog);
    const exists = state.reminders.some((r) => r.id === id);
    if (exists) {
      state.reminders = state.reminders.filter((r) => r.id !== id);
      showToast(`Reminder removed for ${prog.title}`);
    } else {
      state.reminders = [
        ...state.reminders,
        {
          id,
          channelKey: canonicalChannelKey(ch),
          channelTitle: ch.title,
          channelNum: ch.channelNum || "",
          programTitle: prog.title,
          startMs: prog.start,
          stopMs: prog.stop || prog.start + 30 * 60_000
        }
      ].sort((a, b) => a.startMs - b.startMs).slice(0, 80);
      showToast(`🔔 Reminder set for ${prog.title} (${formatSlotTime(prog.start)})`);
    }
    saveRemindersLocal();
    pushCloudSyncState({ reminders: state.reminders, remindersMode: "replace" });
    return !exists;
  }

  function dismissReminderBanner() {
    $("reminderBanner")?.classList.add("hidden");
    state.activeReminderChannelKey = null;
  }

  function showReminderBanner(rem) {
    const banner = $("reminderBanner");
    if (!banner || !rem) return;
    state.activeReminderChannelKey = rem.channelKey;
    $("reminderBannerTitle").textContent = rem.programTitle;
    $("reminderBannerSub").textContent = `${rem.channelNum ? `CH ${rem.channelNum} · ` : ""}${rem.channelTitle} · ${formatSlotTime(rem.startMs)}`;
    banner.classList.remove("hidden");
  }

  function checkDueReminders() {
    const now = Date.now();
    let pruned = false;
    state.reminders = (state.reminders || []).filter((r) => {
      const expiry = r.stopMs > r.startMs ? r.stopMs : r.startMs + 30 * 60_000;
      const keep = expiry >= now - 5 * 60_000;
      if (!keep) pruned = true;
      return keep;
    });
    if (pruned) saveRemindersLocal();

    for (const rem of state.reminders) {
      if (state.firedReminderIds.has(rem.id)) continue;
      if (now >= rem.startMs - 60_000 && now <= rem.startMs + 120_000) {
        state.firedReminderIds.add(rem.id);
        showReminderBanner(rem);
        break;
      }
    }
  }

  function saveCurrentVodProgress(forcePush = false) {
    const ch = state.paneAChannel;
    if (!state.playerOpen || !ch?.isMovie) return;
    const v = $("playerVideoA");
    if (!v || !Number.isFinite(v.currentTime)) return;
    const movieId = String(ch.movieId || ch.key || "").replace(/^movie:/, "").trim();
    if (!movieId) return;
    recordVodProgress(movieId, v.currentTime, v.duration, ch.title, ch.logo || "", forcePush);
  }

  /** Saves (or clears, near the end) a movie's resume point locally and, with forcePush, to the cloud. */
  function recordVodProgress(movieId, currentTime, duration, title, posterUrl, forcePush = false) {
    const pos = Math.floor(Number(currentTime) || 0);
    const dur = Number.isFinite(duration) && duration > 0 ? Math.floor(duration) : 0;
    const completed = dur >= 60 && pos / dur >= 0.94;
    if (!completed && pos < 10) return;

    const now = Date.now();
    if (completed) {
      delete state.vodProgress[movieId];
    } else {
      state.vodProgress[movieId] = {
        positionSec: pos,
        durationSec: dur,
        title,
        posterUrl,
        updatedAt: now
      };
    }
    saveVodProgressLocal();
    if (forcePush) {
      pushCloudSyncState({
        vodProgress: {
          [movieId]: completed
            ? { positionSec: 0, durationSec: dur, updatedAt: now, completed: true }
            : state.vodProgress[movieId]
        }
      });
    }
  }

  function pushRecent(channelKey) {
    state.recents = [channelKey, ...state.recents.filter((k) => k !== channelKey)].slice(0, 12);
    try { localStorage.setItem(RECENTS_KEY, JSON.stringify(state.recents)); } catch {}
  }

  function showToast(msg) {
    const el = $("tvToast");
    if (!el) return;
    el.textContent = msg;
    el.classList.remove("hidden");
    clearTimeout(showToast._t);
    showToast._t = setTimeout(() => el.classList.add("hidden"), 2600);
  }

  function restoreSession() {
    try {
      const saved = JSON.parse(localStorage.getItem(SESSION_KEY) || "null");
      if (saved?.sessionToken && (!saved.expiresAt || Date.parse(saved.expiresAt) > Date.now())) {
        state.sessionToken = saved.sessionToken;
        state.viewer = saved.viewer || null;
      }
    } catch {}
  }

  function clearSessionAndShowAuth(reason = "") {
    localStorage.removeItem(SESSION_KEY);
    state.sessionToken = "";
    state.viewer = null;
    clearInterval(state.heartbeatId);
    clearInterval(streamLease.timer);
    streamLease.timer = null;
    streamLease.granted = 0;
    stopAllVideo();
    $("tvApp").classList.add("hidden");
    forceHideOverlay($("playerOverlay"));
    forceHideOverlay($("quickDrawer"));
    forceHideOverlay($("settingsModal"));
    forceHideOverlay($("epgDetailSheet"));
    $("tvAuthOverlay").classList.remove("hidden");
    if (reason) $("tvAuthError").textContent = reason;
  }

  async function webApi(path, options = {}) {
    const headers = { "content-type": "application/json", ...(options.headers || {}) };
    if (state.sessionToken) headers.authorization = `Bearer ${state.sessionToken}`;
    const res = await fetch(path, { ...options, headers });
    const data = await res.json().catch(() => ({}));
    if (res.status === 401) {
      clearSessionAndShowAuth(data.error || "Session signed out.");
      throw new Error(data.error || "Unauthorized");
    }
    if (!res.ok) throw new Error(data.error || `HTTP ${res.status}`);
    return data;
  }

  // ── Live Stream Capacity (GLZ Hub stream leases) ───────────────────────────
  // The provider account allows a fixed number of live streams shared with the TVs. Before web plays
  // live TV it asks GLZ Hub for a lease, renews it while playing, and gives it back when it stops.
  // If the Hub can't be reached or doesn't manage leases yet, playback is allowed as before.
  const streamLease = {
    granted: 0,
    timer: null,
    warnUntilMs: 0,
    warnTimer: null,
    serverOffsetMs: 0,
    pending: null
  };

  function liveStreamDemand() {
    let n = 0;
    if (state.liveStreamActive && state.paneAChannel && !state.paneAChannel.isMovie) n += 1;
    if (state.multiView && state.paneBChannel && !state.paneBChannel.isMovie) n += 1;
    const pipLive = Boolean(state.pipChannel && !state.playerOpen && !state.liveStreamActive && (state.pipHls || $("homePipVideo")?.currentSrc?.includes("/api/v1/web/stream") || (state.pipChannel?.media_url && $("homePipVideo")?.currentSrc === state.pipChannel.media_url)));
    if (pipLive) n += 1;
    return n;
  }

  async function requestStreamLease(streams) {
    const label = state.paneAChannel && !state.paneAChannel.isMovie
      ? `Watching ${state.paneAChannel.title}`
      : state.pipChannel ? `Preview ${state.pipChannel.title}` : null;
    const data = await webApi("/api/v1/web/stream-lease", {
      method: "POST",
      body: JSON.stringify({ streams, label })
    });
    if (data.serverTime) streamLease.serverOffsetMs = Date.parse(data.serverTime) - Date.now();
    return data;
  }

  /** Resolves to how many live streams this viewer may play (0 = none). */
  async function ensureLiveSlots(needed) {
    if (needed <= 0) return 0;
    if (streamLease.granted >= needed && !streamLease.warnUntilMs) return needed;
    try {
      const data = await requestStreamLease(needed);
      if (data.unmanaged) return needed;
      if (data.status !== "granted") {
        streamLease.granted = 0;
        showCapacityNotice(data.message);
        return 0;
      }
      streamLease.granted = Number(data.streams || 0);
      handleLeaseWarning(data.warnUntil);
      scheduleLeaseRenewal(data.renewMs);
      return Math.min(needed, streamLease.granted);
    } catch {
      return needed;
    }
  }

  function scheduleLeaseRenewal(renewMs = 10_000) {
    clearInterval(streamLease.timer);
    streamLease.timer = setInterval(renewStreamLease, Math.max(5_000, Number(renewMs) || 10_000));
  }

  async function renewStreamLease() {
    const demand = liveStreamDemand();
    if (demand === 0) {
      releaseStreamLease();
      return;
    }
    try {
      const data = await requestStreamLease(demand);
      if (data.unmanaged) return;
      if (data.status === "granted") {
        streamLease.granted = Number(data.streams || 0);
        handleLeaseWarning(data.warnUntil);
        if (streamLease.granted < liveStreamDemand()) trimLiveStreamsTo(streamLease.granted);
      } else {
        endLiveForCapacity(data.message);
      }
    } catch {}
  }

  function releaseStreamLease({ keepalive = false } = {}) {
    clearInterval(streamLease.timer);
    streamLease.timer = null;
    handleLeaseWarning(null);
    if (!streamLease.granted || !state.sessionToken) { streamLease.granted = 0; return; }
    streamLease.granted = 0;
    fetch("/api/v1/web/stream-lease", {
      method: "DELETE",
      keepalive,
      headers: { authorization: `Bearer ${state.sessionToken}` }
    }).catch(() => {});
  }

  /** Called whenever live playback may have changed; starts or stops lease renewal to match. */
  function syncStreamLease() {
    const demand = liveStreamDemand();
    if (demand === 0) {
      if (streamLease.granted) releaseStreamLease();
      return;
    }
    if (!streamLease.timer) scheduleLeaseRenewal();
    if (demand !== streamLease.granted) renewStreamLease();
  }

  function handleLeaseWarning(warnUntil) {
    clearTimeout(streamLease.warnTimer);
    const banner = $("streamCapacityBanner");
    if (!warnUntil) {
      streamLease.warnUntilMs = 0;
      banner?.classList.add("hidden");
      return;
    }
    streamLease.warnUntilMs = Date.parse(warnUntil) - streamLease.serverOffsetMs;
    const tick = () => {
      const left = Math.max(0, Math.ceil((streamLease.warnUntilMs - Date.now()) / 1000));
      if (banner) {
        $("streamCapacityText").textContent = `Live TV is at capacity right now. Live TV will stop in ${left}s. Radio and Movies are still available.`;
        banner.classList.remove("hidden");
      }
      if (left <= 0) {
        endLiveForCapacity();
        return;
      }
      streamLease.warnTimer = setTimeout(tick, 1000);
    };
    tick();
  }

  function trimLiveStreamsTo(allowed) {
    if (allowed >= 1 && state.multiView) {
      if (state.hlsB) { try { state.hlsB.destroy(); } catch {} state.hlsB = null; }
      const vB = $("playerVideoB");
      if (vB) { vB.pause(); vB.removeAttribute("src"); vB.load(); }
      state.multiView = false;
      state.paneBChannel = null;
      applyMultiViewLayout();
      showToast("Multi-view is unavailable right now.");
      return;
    }
    if (allowed <= 0) endLiveForCapacity();
  }

  function showCapacityNotice(message) {
    const banner = $("streamCapacityBanner");
    if (!banner) { showToast(message || "Live TV is at capacity right now."); return; }
    $("streamCapacityText").textContent = message || "Live TV is at capacity right now. Radio and Movies are still available.";
    banner.classList.remove("hidden");
    clearTimeout(showCapacityNotice._t);
    showCapacityNotice._t = setTimeout(() => { if (!streamLease.warnUntilMs) banner.classList.add("hidden"); }, 8000);
  }

  function endLiveForCapacity(message) {
    clearTimeout(streamLease.warnTimer);
    streamLease.warnUntilMs = 0;
    const hadLive = liveStreamDemand() > 0;
    clearInterval(streamLease.timer);
    streamLease.timer = null;
    streamLease.granted = 0;
    if (!hadLive) { $("streamCapacityBanner")?.classList.add("hidden"); return; }
    stopPipVideo();
    if (state.playerOpen || state.liveStreamActive) {
      stopLiveStream();
    }
    const target = state.viewer?.allow_movies !== false ? "movies" : (state.viewer?.allow_radio !== false ? "radio" : "home");
    if (state.activeTab !== target) switchTab(target);
    showCapacityNotice(message);
  }

  // ── Presence (what GLZ Hub shows on the Web & iOS Viewers page) ─────────────
  // Sends a heartbeat every 30s, and right away when the activity changes. While nothing is playing
  // and the viewer hasn't touched the app for PRESENCE_IDLE_MS, heartbeats pause, so the Hub shows them
  // as idle and then inactive. Any tap, key or scroll resumes them immediately.
  const PRESENCE_CHECK_MS = 5_000;
  const PRESENCE_HEARTBEAT_MS = 30_000;
  const PRESENCE_IDLE_MS = 5 * 60_000;
  const presence = { lastSentAt: 0, lastSentActivity: null, lastInteractionAt: Date.now(), paused: false };

  function isPlayingSomething() {
    const vA = $("playerVideoA");
    return Boolean(
      state.liveStreamActive ||
      state.radioPlaying ||
      (state.playerOpen && vA && !vA.paused) ||
      liveStreamDemand() > 0
    );
  }

  function sendPresenceHeartbeat() {
    if (!state.sessionToken) return;
    presence.lastSentAt = Date.now();
    presence.lastSentActivity = state.currentActivity;
    webApi("/api/v1/web/heartbeat", {
      method: "POST",
      body: JSON.stringify({ activity: state.currentActivity })
    }).catch(() => {});
  }

  function presenceTick() {
    if (!state.sessionToken) return;
    const idle = !isPlayingSomething() && Date.now() - presence.lastInteractionAt > PRESENCE_IDLE_MS;
    presence.paused = idle;
    if (idle) return;
    if (state.currentActivity !== presence.lastSentActivity || Date.now() - presence.lastSentAt >= PRESENCE_HEARTBEAT_MS) {
      sendPresenceHeartbeat();
    }
  }

  function notePresenceInteraction() {
    presence.lastInteractionAt = Date.now();
    if (presence.paused) {
      presence.paused = false;
      sendPresenceHeartbeat();
    }
  }
  for (const evt of ["pointerdown", "keydown", "touchstart", "wheel"]) {
    window.addEventListener(evt, notePresenceInteraction, { passive: true, capture: true });
  }
  document.addEventListener("visibilitychange", () => {
    if (document.visibilityState === "visible") notePresenceInteraction();
  });

  function showApp() {
    $("tvAuthOverlay").classList.add("hidden");
    $("tvApp").classList.remove("hidden");
    const v = state.viewer;
    $("setAccountEmail").textContent = v ? `${v.display_name} (@${v.username})` : "Signed in";
    // Apply viewer permissions
    const allowMovies = v?.allow_movies !== false;
    const allowRadio = v?.allow_radio !== false;
    const allowMv = v?.allow_multiview !== false && Number(v?.max_streams || 1) >= 2;
    $("tabMovies")?.classList.toggle("hidden", !allowMovies);
    $("mobTabMovies")?.classList.toggle("hidden", !allowMovies);
    $("tabRadio")?.classList.toggle("hidden", !allowRadio);
    $("mobTabRadio")?.classList.toggle("hidden", !allowRadio);
    $("homeMultiViewBtn")?.classList.toggle("hidden", !allowMv);
    $("osdMultiViewBtn")?.classList.toggle("hidden", !allowMv);
    requestAnimationFrame(updateNavIndicator);
  }

  // ── Media Playback Helper (Native iOS Safari HLS + Desktop HLS.js + Direct MP4 + Proxy Fallback) ─
  function attachStream(videoEl, rawUrl, existingHls, onTracks, forceProxy = false, forceNative = false) {
    if (existingHls) {
      try { existingHls.destroy(); } catch {}
    }
    videoEl.pause();
    videoEl.removeAttribute("src");
    videoEl.load();
    if (!rawUrl) return null;

    const url = buildStreamPlaybackUrl(rawUrl, state.sessionToken, forceProxy);
    const looksDirectVideo = /\.(mp4|m4v|webm|mov)(\?|$)/i.test(rawUrl) ||
      /[?&]dl=1\b/i.test(rawUrl) ||
      /:\/\/dl\.glztech\.com\//i.test(rawUrl);
    const isHls = !forceNative && !looksDirectVideo && (/\.m3u8(\?|$)/i.test(rawUrl) || !looksDirectVideo);
    const supportsNativeHls = Boolean(videoEl.canPlayType("application/vnd.apple.mpegurl"));
    const isIos = /iPhone|iPad|iPod/i.test(navigator.userAgent || "");

    // Direct MP4/WebM or native Safari HLS
    if (!isHls || isIos || (supportsNativeHls && !window.Hls?.isSupported())) {
      videoEl.src = url;
      videoEl.onerror = () => {
        if (!forceProxy) {
          attachStream(videoEl, rawUrl, null, onTracks, true, forceNative || !isHls);
        }
      };
      videoEl.play().catch(() => {});
      if (onTracks) onTracks(null);
      return null;
    }

    if (isHls && window.Hls && window.Hls.isSupported()) {
      const hls = new window.Hls({ enableWorker: true, lowLatencyMode: true, backBufferLength: 30 });
      hls.loadSource(url);
      hls.attachMedia(videoEl);
      hls.on(window.Hls.Events.MANIFEST_PARSED, () => {
        videoEl.play().catch(() => {});
        if (onTracks) onTracks(hls);
      });
      hls.on(window.Hls.Events.SUBTITLE_TRACKS_UPDATED, () => {
        if (onTracks) onTracks(hls);
      });
      hls.on(window.Hls.Events.ERROR, (_, data) => {
        if (data.fatal) {
          if (
            data.details === window.Hls.ErrorDetails.MANIFEST_PARSING_ERROR ||
            data.details === window.Hls.ErrorDetails.MANIFEST_INCOMPATIBLE_CODECS_ERROR
          ) {
            // Extensionless direct MP4/video URL — fall back to native HTML5 video
            attachStream(videoEl, rawUrl, hls, onTracks, forceProxy, true);
            if (videoEl.id === "playerVideoA") state.hlsA = null;
            else if (videoEl.id === "playerVideoB") state.hlsB = null;
            else if (videoEl.id === "homePipVideo") state.pipHls = null;
          } else if (!forceProxy && data.type === window.Hls.ErrorTypes.NETWORK_ERROR) {
            // Automatic HTTPS/CORS proxy failover when direct stream fails CORS
            const nextHls = attachStream(videoEl, rawUrl, hls, onTracks, true, false);
            if (videoEl.id === "playerVideoA") state.hlsA = nextHls;
            else if (videoEl.id === "playerVideoB") state.hlsB = nextHls;
            else if (videoEl.id === "homePipVideo") state.pipHls = nextHls;
          } else if (data.type === window.Hls.ErrorTypes.MEDIA_ERROR) {
            hls.recoverMediaError();
          }
        }
      });
      return hls;
    }

    videoEl.src = url;
    videoEl.play().catch(() => {});
    if (onTracks) onTracks(null);
    return null;
  }

  function stopPipVideo() {
    if (state.pipHls) { try { state.pipHls.destroy(); } catch {} state.pipHls = null; }
    const v = $("homePipVideo");
    if (v) { v.pause(); v.removeAttribute("src"); v.load(); }
    queueMicrotask(syncStreamLease);
  }

  function stopPlayerVideos() {
    if (state.hlsA) { try { state.hlsA.destroy(); } catch {} state.hlsA = null; }
    if (state.hlsB) { try { state.hlsB.destroy(); } catch {} state.hlsB = null; }
    for (const id of ["playerVideoA", "playerVideoB"]) {
      const v = $(id);
      if (v) { v.pause(); v.removeAttribute("src"); v.load(); }
    }
    queueMicrotask(syncStreamLease);
  }

  function stopAllVideo() {
    stopPipVideo();
    stopPlayerVideos();
    state.playerOpen = false;
    state.liveStreamActive = false;
    if (typeof syncLivePlayerPresentation === "function") syncLivePlayerPresentation();
  }

  // ── EPG Lookup ─────────────────────────────────────────────────────────────
  function normalizeEpgLookupKey(raw) {
    return String(raw || "")
      .toLowerCase()
      .normalize("NFD").replace(/[\u0300-\u036f]/g, "")
      .replace(/&amp;/g, "&")
      .replace(/\b([a-z])\s*&\s*([a-z])\b/g, "$1$2")
      .replace(/\.(?:us|usa|pr|uk|ca|mx|es|latam)(?:_?[a-z0-9]+)?$/g, "")
      .replace(/\b(hd|fhd|uhd|4k|sd|east|eastern|west|western|pacific|us|usa|x2|x3|feed|satellite|cable|television)\b/g, " ")
      .replace(/[^a-z0-9]+/g, "")
      .trim();
  }

  function getChannelPrograms(channel) {
    const tvgId = (channel?.metadata?.tvg_id || channel?.tvg_id || "").trim().toLowerCase();
    if (tvgId) {
      const exact = state.epgByTvgId.get(tvgId);
      if (exact?.length) return exact;
    }
    const normMap = state.epgByNormName;
    if (normMap && normMap.size) {
      if (tvgId) {
        const byNormId = normMap.get(normalizeEpgLookupKey(tvgId));
        if (byNormId?.length) return byNormId;
      }
      const title = (channel?.title || channel?.name || "").trim();
      if (title) {
        const byTitle = normMap.get(normalizeEpgLookupKey(title));
        if (byTitle?.length) return byTitle;
      }
    }
    return [];
  }

  function getCurrentProgram(channel) {
    const list = getChannelPrograms(channel);
    if (!list.length) return null;
    const now = Date.now();
    const prog = list.find((p) => p.start <= now && p.stop > now);
    if (!prog) return null;
    const pct = Math.max(0, Math.min(100, Math.round(((now - prog.start) / Math.max(1, prog.stop - prog.start)) * 100)));
    return { ...prog, pct };
  }

  async function loadEpgGuide(force = false) {
    try {
      const url = force ? `/api/v1/web/guide.xml?t=${Date.now()}` : "/api/v1/web/guide.xml";
      const res = await fetch(url, {
        cache: "no-store",
        headers: { authorization: `Bearer ${state.sessionToken}` }
      });
      if (!res.ok) return;
      const xml = await res.text();
      if (!xml || !xml.includes("<programme")) {
        if (force && (!state.epgByTvgId || state.epgByTvgId.size === 0)) {
          state.epgByTvgId = new Map();
          state.epgByNormName = new Map();
          renderCurrentView();
          updatePipHeader();
        }
        return;
      }
      const doc = new DOMParser().parseFromString(xml, "application/xml");
      const map = new Map();
      const now = Date.now();
      const windowEnd = now + 18 * 3600_000;
      for (const el of doc.querySelectorAll("programme")) {
        const chId = (el.getAttribute("channel") || "").trim().toLowerCase();
        if (!chId) continue;
        const start = parseXmltvDate(el.getAttribute("start"));
        const stop = parseXmltvDate(el.getAttribute("stop"));
        if (!start || !stop || stop < now - 2 * 3600_000 || start > windowEnd) continue;
        const title = el.querySelector("title")?.textContent?.trim() || "";
        if (!title) continue;
        const desc = el.querySelector("desc")?.textContent?.trim() || "";
        const category = el.querySelector("category")?.textContent?.trim() || "";
        const rawIcon = el.querySelector("icon")?.getAttribute("src")?.trim() || "";
        const icon = /^https?:\/\//i.test(rawIcon) ? rawIcon : "";
        const isNew = Boolean(el.querySelector("new") || el.querySelector("premiere"));
        const isLive = Boolean(el.querySelector("live"));
        const quality = (el.querySelector("video > quality")?.textContent || el.querySelector("quality")?.textContent || "").trim().toUpperCase();
        if (!map.has(chId)) map.set(chId, []);
        map.get(chId).push({ title, desc, category, icon, isNew, isLive, quality, start, stop });
      }
      for (const list of map.values()) {
        list.sort((a, b) => a.start - b.start);
      }
      const normMap = new Map();
      const registerNorm = (raw, list) => {
        if (!list?.length) return;
        const k = normalizeEpgLookupKey(raw);
        if (k && k.length >= 2 && !normMap.has(k)) normMap.set(k, list);
      };
      for (const [chId, list] of map.entries()) registerNorm(chId, list);
      for (const chEl of doc.querySelectorAll("channel")) {
        const chId = (chEl.getAttribute("id") || "").trim().toLowerCase();
        const list = map.get(chId);
        if (!list?.length) continue;
        for (const dn of chEl.querySelectorAll("display-name")) {
          registerNorm(dn.textContent, list);
        }
      }
      state.epgByTvgId = map;
      state.epgByNormName = normMap;
      renderCurrentView();
      updatePipHeader();
    } catch {}
  }

  // ── Bootstrap Data Loaders ─────────────────────────────────────────────────
  async function loadViewerBootstrap(force = false) {
    const data = await webApi(force ? `/api/v1/web/bootstrap?t=${Date.now()}` : "/api/v1/web/bootstrap", {
      cache: "no-store"
    });
    state.viewer = data.viewer;
    state.playlists = data.playlists || [];
    state.events = data.events || [];
    state.movies = data.movies || [];
    state.stations = data.stations || [];
    state.hubWeatherLocation = String(data.site?.weatherLocation || "").trim();
    state.guestName = data.site?.guestName || data.viewer?.display_name || "";

    // Apply GLZ Hub viewer settings: always override when forced, or push when Hub settingsVersion advances
    const vs = data.viewerSettings || data.viewer?.viewer_settings || null;
    state.hubSettingsForced = Boolean(vs?.forceSettings);
    try {
      const rawPrefs = JSON.parse(localStorage.getItem(PREFS_KEY) || "{}");
      const hubVersion = Number(vs?.settingsVersion || 0);
      const localHubVersion = Number(rawPrefs._hubSettingsVersion || 0);
      const shouldApplyHub = Boolean(vs) && (
        state.hubSettingsForced ||
        (hubVersion > 0 && hubVersion > localHubVersion) ||
        rawPrefs.tickerEnabled === undefined
      );
      if (shouldApplyHub && vs) {
        state.prefs.holidayTheme = Boolean(vs.holidayTheme);
        state.prefs.tickerEnabled = typeof vs.tickerEnabled === "boolean"
          ? vs.tickerEnabled
          : (typeof data.defaultTickerEnabled === "boolean" ? data.defaultTickerEnabled : state.prefs.tickerEnabled);
        state.prefs.showSports = vs.showSports !== false;
        state.prefs.showTime = vs.showTime !== false;
        state.prefs.showLocation = vs.showLocation !== false;
        state.prefs.showWeather = vs.showWeather !== false;
        state.prefs.showTraffic = vs.showTraffic !== false;
        state.prefs.showFlights = vs.showFlights !== false;
        state.prefs.showNews = vs.showNews !== false;
        if (hubVersion > 0) state.prefs._hubSettingsVersion = hubVersion;
        saveLocalPrefs();
      } else if (rawPrefs.tickerEnabled === undefined && typeof data.defaultTickerEnabled === "boolean") {
        state.prefs.tickerEnabled = data.defaultTickerEnabled;
      }
    } catch {}

    showApp();
    const assignedPlaylistId = state.viewer?.playlist_id || "";
    const baseChannels = assignedPlaylistId
      ? [...liveChannels([], "__live_events__", state.events), ...liveChannels(state.playlists, assignedPlaylistId, [])]
      : liveChannels(state.playlists, "", state.events);
    state.channels = baseChannels.map((ch, idx) => ({
      ...ch,
      channelNum: ch.metadata?.tvg_chno || String(idx + 1)
    }));
    applyCloudSyncState(data.syncState);

    updateGreeting();
    applyHolidayTheme();
    restartTicker();

    const hubPreviewId = String(data.homePreviewChannelId || "").trim();
    state.ambientHeroOnly = hubPreviewId === "__none__";
    if (state.ambientHeroOnly) {
      setAmbientHeroLoop();
    } else if (state.channels.length && (force || !state.pipChannel || !state.channels.some((c) => c.key === state.pipChannel.key))) {
      const hubMatch = hubPreviewId
        ? state.channels.find((c) => c.key === hubPreviewId || String(c.id) === hubPreviewId)
        : null;
      const recentMatch = state.recents.map((k) => state.channels.find((c) => c.key === k)).find(Boolean);
      setPipChannel(hubMatch || recentMatch || state.channels[0], state.activeTab === "home");
    } else if (!state.channels.length) {
      setAmbientHeroLoop();
    }

    renderCurrentView();
    if (!force) loadEpgGuide(false);
  }

  async function loadSports() {
    const results = await Promise.allSettled(
      LEAGUE_ENDPOINTS.map(async (lg) => {
        const res = await fetch(lg.url);
        if (!res.ok) return [];
        const data = await res.json();
        return (data.events || []).map((ev) => {
          const comp = ev.competitions?.[0];
          const competitors = comp?.competitors || [];
          const away = competitors.find((c) => c.homeAway === "away") || competitors[1];
          const home = competitors.find((c) => c.homeAway === "home") || competitors[0];
          const statusType = ev.status?.type || {};
          const stateStr = statusType.state || "pre";
          const broadcast = comp?.broadcasts?.[0]?.names?.[0] || comp?.geoBroadcasts?.[0]?.media?.shortName || "";
          const sit = comp?.situation;
          const sitParts = [];
          if (stateStr === "in" && sit) {
            if (sit.isRedZone) sitParts.push("RED ZONE");
            if (sit.shortDownDistanceText) sitParts.push(String(sit.shortDownDistanceText).trim());
            else if (typeof sit.outs === "number" && sit.outs >= 0) sitParts.push(`${sit.outs} OUT`);
          }
          return {
            id: ev.id,
            league: lg.key,
            name: ev.shortName || ev.name || "",
            broadcast,
            isLive: stateStr === "in",
            isFinal: stateStr === "post",
            startMs: Date.parse(ev.date || comp?.date || "") || 0,
            isRace: lg.key === "F1",
            statusText: statusType.shortDetail || statusType.description || "",
            situationText: sitParts.join(" · "),
            away: {
              abbr: away?.team?.abbreviation || "AWY",
              name: away?.team?.shortDisplayName || away?.team?.displayName || "Away",
              logo: away?.team?.logo || "",
              score: away?.score ?? "",
              record: away?.records?.[0]?.summary || ""
            },
            home: {
              abbr: home?.team?.abbreviation || "HME",
              name: home?.team?.shortDisplayName || home?.team?.displayName || "Home",
              logo: home?.team?.logo || "",
              score: home?.score ?? "",
              record: home?.records?.[0]?.summary || ""
            }
          };
        });
      })
    );
    state.games = results.flatMap((r) => (r.status === "fulfilled" ? r.value : []));
    renderHomeScores();
    if (state.activeTab === "sports") renderSports();
    ensureTickerRunning();
  }

  async function loadWeatherAndTraffic() {
    const loc = resolveEffectiveLocation(state.hubWeatherLocation, state.prefs.localLocation);
    try {
      const place = await geocodeLocation(loc);
      if (!place) return;
      const lat = place.latitude;
      const lon = place.longitude;
      const wRes = await fetch(
        `https://api.open-meteo.com/v1/forecast?latitude=${lat}&longitude=${lon}` +
        `&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m` +
        `&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max&temperature_unit=fahrenheit&wind_speed_unit=mph&timezone=auto&forecast_days=6`
      );
      const w = await wRes.json();
      if (typeof w.timezone === "string" && w.timezone.trim()) {
        state.siteTimeZone = w.timezone.trim();
      }
      const cur = w.current || {};
      const daily = w.daily || {};
      const times = daily.time || [];
      const forecast = times.slice(1, 6).map((t, i) => ({
        date: t,
        day: shortDay(t),
        code: daily.weather_code?.[i + 1] ?? 1,
        high: Math.round(daily.temperature_2m_max?.[i + 1] ?? 0),
        low: Math.round(daily.temperature_2m_min?.[i + 1] ?? 0),
        precip: Math.round(daily.precipitation_probability_max?.[i + 1] ?? 0)
      }));

      const nwsAlertsPromise = fetch(
        `https://api.weather.gov/alerts/active?point=${Number(lat).toFixed(4)},${Number(lon).toFixed(4)}`,
        { headers: { accept: "application/geo+json" } }
      ).then((r) => (r.ok ? r.json() : null)).then((d) => {
        const feats = Array.isArray(d?.features) ? d.features : [];
        return [...new Set(feats.map((f) => String(f?.properties?.event || "").trim()).filter(Boolean))].slice(0, 3);
      }).catch(() => []);

      const alerts = await nwsAlertsPromise;
      state.weather = {
        location: place.name || loc,
        // State/territory for road shields: from the configured location ("Orlando, FL") or the geocoder.
        stateCode: locationStateCode(loc) || stateCodeFromName(place.admin1) || (place.country_code === "PR" ? "PR" : ""),
        lat,
        lon,
        temp: Math.round(cur.temperature_2m ?? 0),
        feelsLike: Math.round(cur.apparent_temperature ?? 0),
        humidity: Math.round(cur.relative_humidity_2m ?? 0),
        windMph: Math.round(cur.wind_speed_10m ?? 0),
        code: cur.weather_code ?? 1,
        forecast,
        alerts
      };

      updateWeatherUI();
      // Load server-side multi-source live traffic (zero browser CORS!)
      const feedQuery = `lat=${lat}&lon=${lon}&loc=${encodeURIComponent(state.weather.location)}`;
      const [tData, nData, fData] = await Promise.all([
        webApi(`/api/v1/web/traffic?${feedQuery}`).catch(() => null),
        webApi(`/api/v1/web/news?${feedQuery}`).catch(() => null),
        webApi(`/api/v1/web/flights?${feedQuery}`).catch(() => null)
      ]);
      // A failed or empty refresh keeps what's already showing.
      if (tData?.incidents?.length) {
        state.trafficIncidents = tData.incidents;
        state.trafficUpdatedAtMs = Number(tData.updatedAtMs || Date.now());
      }
      if (nData?.headlines?.length) state.headlines = nData.headlines;
      // Flights can legitimately be empty (quiet sky, or turned off for this location).
      if (fData && Array.isArray(fData.flights)) state.flights = fData.flights;
      ensureTickerRunning();
    } catch {}
  }

  // ── UI Rendering ───────────────────────────────────────────────────────────
  function updateGreeting() {
    const hr = new Date().getHours();
    const part = hr < 12 ? "Good Morning" : hr < 18 ? "Good Afternoon" : "Good Evening";
    $("homeGreeting").textContent = state.guestName ? `${part}, ${state.guestName}` : `${part} · GLZ TV`;
    $("homeGreetingSub").textContent = `${state.channels.length} Live Channels · ${state.movies.length} Movies · ${state.stations.length} Radio Stations`;
  }

  function updateClockAndNye() {
    const now = new Date();
    const text = now.toLocaleTimeString([], { hour: "numeric", minute: "2-digit" });
    $("topClock").textContent = text;
    $("osdClock").textContent = text;
    $("osdDate").textContent = `${now.toLocaleDateString("en-US", { weekday: "short" })} ${now.getMonth() + 1}/${now.getDate()}`;

    // NYE Countdown Corner Bug (Dec 31 final 15 min OR Preview mode)
    const bug = $("nyeCornerBug");
    const isDec31 = now.getMonth() === 11 && now.getDate() === 31;
    const isJan1Early = now.getMonth() === 0 && now.getDate() === 1 && now.getHours() === 0 && now.getMinutes() < 2;
    const midnight = new Date(now.getFullYear() + 1, 0, 1, 0, 0, 0);
    const secsLeft = Math.max(0, Math.floor((midnight.getTime() - now.getTime()) / 1000));

    if (state.nyePreview) {
      bug.classList.remove("hidden");
      $("nyeBugLabel").textContent = `NEW YEAR ${now.getFullYear() + 1} · PREVIEW`;
      const demoSecs = 14 * 60 + (59 - (now.getSeconds() % 60));
      $("nyeBugTime").textContent = `${String(Math.floor(demoSecs / 60)).padStart(2, "0")}:${String(demoSecs % 60).padStart(2, "0")}`;
    } else if (isDec31 && secsLeft <= 15 * 60) {
      bug.classList.remove("hidden");
      $("nyeBugLabel").textContent = `NEW YEAR ${now.getFullYear() + 1}`;
      $("nyeBugTime").textContent = `${String(Math.floor(secsLeft / 60)).padStart(2, "0")}:${String(secsLeft % 60).padStart(2, "0")}`;
    } else if (isJan1Early) {
      bug.classList.remove("hidden");
      $("nyeBugLabel").textContent = "CELEBRATION";
      $("nyeBugTime").textContent = `HAPPY ${now.getFullYear()}!`;
    } else {
      bug.classList.add("hidden");
    }
  }

  function updateWeatherUI() {
    const w = state.weather;
    if (!w) return;
    const glyph = weatherGlyph(w.code);
    const cond = weatherCondition(w.code);
    $("topWeather").innerHTML = `${weatherIconSvg(w.code, 18)}<span>${escapeHtml(String(w.temp))}°</span>`;
    $("topWeather").setAttribute("aria-label", `Weather: ${w.temp} degrees, ${cond}`);
    $("homeWeatherLoc").textContent = state.prefs.showLocation ? w.location : "Local weather";
    $("homeWeatherCond").textContent = `${glyph} ${cond} · Feels ${w.feelsLike}°`;
    $("homeWeatherTemp").textContent = `${w.temp}°`;

    $("weatherCity").textContent = state.prefs.showLocation ? w.location : "Local weather";
    $("weatherBigTemp").textContent = `${w.temp}°`;
    $("weatherBigCond").textContent = `${glyph} ${cond}`;
    $("weatherFeels").textContent = `${w.feelsLike}°`;
    $("weatherHumidity").textContent = `${w.humidity}%`;
    $("weatherWind").textContent = `${w.windMph} mph`;

    const hero = $("weatherHero");
    hero.classList.remove("sky-clear", "sky-rain", "sky-storm");
    hero.classList.add(weatherSkyClass(w.code));

    $("weatherForecastGrid").innerHTML = w.forecast.map((d) => `
      <div class="forecast-card">
        <div class="forecast-day">${escapeHtml(d.day)}</div>
        <div class="forecast-glyph">${weatherGlyph(d.code)}</div>
        <div class="forecast-temps">${d.high}°<span>${d.low}°</span></div>
        <div class="welcome-sub">${escapeHtml(weatherCondition(d.code))}</div>
      </div>
    `).join("");
  }

  function channelLogoHtml(ch, cls = "channel-tile-logo") {
    if (ch.logo) {
      return `<img src="${escapeHtml(ch.logo)}" class="${cls}" alt="" loading="lazy" onerror="this.style.display='none'">`;
    }
    const initials = (ch.title || "TV").slice(0, 2).toUpperCase();
    return `<div class="${cls} fallback">${escapeHtml(initials)}</div>`;
  }

  function setAmbientHeroLoop() {
    stopPipVideo();
    state.pipChannel = null;
    const v = $("homePipVideo");
    if (v && !state.playerOpen && state.activeTab === "home") {
      v.loop = true;
      v.muted = true;
      v.src = "/assets/glztv-ambient-wallpaper.mp4";
      v.play().catch(() => {});
    }
    $("pipLiveBadge").textContent = "GlzTV";
    $("pipChNum").textContent = "Live TV";
    $("pipChName").textContent = state.guestName ? `Welcome, ${state.guestName}` : "GLZ TV Live";
    $("pipChProg").textContent = `${state.channels.length} HD Channels Ready · Click Watch Live`;
    $("pipChLogo").classList.add("hidden");
    $("pipPrevBtn").classList.add("hidden");
    $("pipNextBtn").classList.add("hidden");
    $("pipMuteBtn").classList.add("hidden");
    $("pipFullBtn").textContent = "Watch live";
    if ($("homeOnNowEyebrow")) $("homeOnNowEyebrow").textContent = "";
    if ($("homeHeroTitle")) $("homeHeroTitle").textContent = state.guestName ? `Welcome, ${state.guestName}` : "Welcome to GLZ TV";
    if ($("homeHeroMeta")) $("homeHeroMeta").textContent = `${state.channels.length} channels ready to watch`;
  }

  function setPipChannel(ch, autoplay = true) {
    state.pipChannel = ch;
    const v = $("homePipVideo");
    if (v) v.loop = false;
    $("pipLiveBadge").textContent = "Live";
    $("pipPrevBtn").classList.remove("hidden");
    $("pipNextBtn").classList.remove("hidden");
    $("pipMuteBtn").classList.remove("hidden");
    $("pipFullBtn").textContent = "Watch live";
    updatePipHeader();
    if (autoplay && !state.playerOpen && state.activeTab === "home" && ch?.media_url) {
      ensureLiveSlots(1).then((allowed) => {
        if (allowed <= 0 || state.playerOpen || state.activeTab !== "home" || state.pipChannel !== ch) return;
        state.pipHls = attachStream(v, ch.media_url, state.pipHls);
        syncStreamLease();
      });
    }
  }

  /** The live channel is a tab on every screen but Home, where the hero already shows it. */
  function syncLiveTab() {
    $("navLiveTab")?.classList.toggle("hidden", state.activeTab === "home" || state.ambientHeroOnly || !state.pipChannel);
  }

  function updatePipHeader() {
    if (state.ambientHeroOnly) return;
    const ch = state.pipChannel;
    if (!ch) return;
    $("navLiveLabel").textContent = `Live ${ch.channelNum || ch.title || ""}`.trim();
    syncLiveTab();
    $("pipChNum").textContent = `CH ${ch.channelNum}`;
    $("pipChName").textContent = ch.title || "Live Channel";
    const prog = getCurrentProgram(ch);
    $("pipChProg").textContent = prog ? prog.title : (ch.group || "Live Broadcast");
    if ($("homeOnNowEyebrow")) $("homeOnNowEyebrow").textContent = [ch.channelNum, ch.title].filter(Boolean).join(" ") || "On now";
    if ($("homeHeroTitle")) $("homeHeroTitle").textContent = prog?.title || ch.title || "GLZ TV Live";
    if ($("homeHeroMeta")) {
      const timeRange = prog ? `${formatSlotTime(prog.start)} – ${formatSlotTime(prog.stop)}` : "Live";
      const match = state.games.find((g) => (g.isLive || g.isFinal) && findDirectChannelForGame(g, [ch]));
      const scorePart = match && match.away?.score !== "" && match.home?.score !== ""
        ? `${match.statusText}, ${match.away.abbr} ${match.away.score}–${match.home.score}`
        : "";
      $("homeHeroMeta").textContent = [timeRange, scorePart].filter(Boolean).join(", ");
    }
    const art = $("homeHeroArt");
    if (art) {
      const src = prog?.icon || prog?.artwork || "";
      if (src && art.getAttribute("src") !== src) art.src = src;
      art.classList.toggle("hidden", !src);
    }
    const logo = $("pipChLogo");
    if (ch.logo) { logo.src = ch.logo; logo.classList.remove("hidden"); }
    else logo.classList.add("hidden");
  }

  function renderHomeScores() {
    renderHomeTiles();
    const list = $("homeScoresList");
    const leagueSel = $("homeLeagueFilter");
    const nextRow = $("homeNextScoreRow");
    const metaBadge = $("homeScoresMeta");

    const leagueOrder = ["NFL", "NCAAF", "NBA", "NCAAB", "NHL", "MLB", "WNBA", "MLS", "EPL", "UCL", "LIGA MX"];
    const present = Array.from(new Set(state.games.map((g) => g.league).filter(Boolean)));
    const orderedLeagues = [...leagueOrder.filter((l) => present.includes(l)), ...present.filter((l) => !leagueOrder.includes(l))];
    const selectedLeague = leagueSel?.value && (leagueSel.value === "ALL" || orderedLeagues.includes(leagueSel.value))
      ? leagueSel.value
      : "ALL";
    if (leagueSel) {
      const opts = ["ALL", ...orderedLeagues];
      const existing = Array.from(leagueSel.options).map((o) => o.value).join(",");
      if (existing !== opts.join(",")) {
        leagueSel.innerHTML = `<option value="ALL">All leagues</option>` +
          orderedLeagues.map((l) => `<option value="${escapeHtml(l)}">${escapeHtml(l)}</option>`).join("");
        leagueSel.value = selectedLeague;
      }
    }

    const scoped = selectedLeague === "ALL" ? state.games : state.games.filter((g) => g.league === selectedLeague);
    const liveGames = scoped.filter((g) => g.isLive);
    const finalGames = scoped.filter((g) => g.isFinal);
    const upcomingGames = scoped.filter((g) => !g.isLive && !g.isFinal);

    if (metaBadge) {
      if (liveGames.length > 0) {
        metaBadge.textContent = `${liveGames.length} live`;
        metaBadge.classList.remove("hidden");
      } else {
        metaBadge.classList.add("hidden");
      }
    }

    const activeOrFinal = [...liveGames, ...finalGames];
    const primary = activeOrFinal.length ? activeOrFinal.slice(0, 5) : upcomingGames.slice(0, 5);
    const nextGame = upcomingGames.find((u) => !primary.some((p) => p.id === u.id)) || null;

    if (!primary.length) {
      list.innerHTML = `<div class="welcome-sub">No active games right now.</div>`;
      if (nextRow) nextRow.classList.add("hidden");
      return;
    }

    list.innerHTML = primary.map((g) => {
      const aNum = Number(g.away.score);
      const hNum = Number(g.home.score);
      const hasScores = g.away.score !== "" && g.home.score !== "" && (g.isLive || g.isFinal);
      const aLead = hasScores && aNum > hNum;
      const hLead = hasScores && hNum > aNum;
      const directCh = findDirectChannelForGame(g, state.channels);
      const rightCh = directCh ? escapeHtml(directCh.channelNum) : escapeHtml(g.broadcast || "");
      return `
        <div class="mini-score-row bb-score-row" data-game-id="${escapeHtml(g.id)}" data-open-sports="${escapeHtml(g.league)}" data-direct-ch="${escapeHtml(directCh?.key || "")}">
          <div class="mini-score-teams bb-score-teams">
            ${g.away.logo ? `<img class="team-logo-22" src="${escapeHtml(g.away.logo)}" alt="">` : ""}
            <span class="team-abbr ${hLead ? "is-muted" : ""}">${escapeHtml(g.away.abbr)}</span>
            ${hasScores ? `<span class="score-val ${aLead ? "leading" : (hLead ? "is-muted" : "")}">${escapeHtml(g.away.score)}</span><span class="ticker-muted">–</span><span class="score-val ${hLead ? "leading" : (aLead ? "is-muted" : "")}">${escapeHtml(g.home.score)}</span>` : `<span class="ticker-muted">at</span>`}
            <span class="team-abbr ${aLead ? "is-muted" : ""}">${escapeHtml(g.home.abbr)}</span>
            ${g.home.logo ? `<img class="team-logo-22" src="${escapeHtml(g.home.logo)}" alt="">` : ""}
          </div>
          <div class="bb-score-right">
            ${g.statusText ? `<span class="${g.isLive ? "is-live" : ""}">${escapeHtml(g.statusText)}</span>` : ""}
            ${rightCh ? `<span class="bb-score-ch">${rightCh}</span>` : ""}
          </div>
        </div>
      `;
    }).join("");

    list.querySelectorAll(".mini-score-row").forEach((row) => {
      row.addEventListener("click", () => {
        const directKey = row.dataset.directCh;
        const ch = directKey ? state.channels.find((c) => c.key === directKey) : null;
        if (ch) openPlayer(ch);
        else { state.sportsLeague = row.dataset.openSports || "ALL"; switchTab("sports"); }
      });
    });

    if (nextRow) {
      if (nextGame) {
        const nextCh = findDirectChannelForGame(nextGame, state.channels);
        const rightMeta = [nextGame.statusText, nextCh ? `CH ${nextCh.channelNum}` : (nextGame.broadcast || "")].filter(Boolean).join(" · ");
        nextRow.classList.remove("hidden");
        nextRow.innerHTML = `<span class="bb-next-label">Next: <strong>${escapeHtml(nextGame.away.abbr)} @ ${escapeHtml(nextGame.home.abbr)}</strong></span><span class="bb-next-meta">${escapeHtml(rightMeta)}</span>`;
        nextRow.onclick = () => {
          if (nextCh) openPlayer(nextCh);
          else { state.sportsLeague = nextGame.league || "ALL"; switchTab("sports"); }
        };
      } else {
        nextRow.classList.add("hidden");
      }
    }
  }

  function renderHomeTiles() {
    const live = state.games.filter((g) => g.isLive).length;
    const count = (n, one) => `${n} ${n === 1 ? one : `${one}s`}`;
    $("tileGuide").textContent = state.channels.length ? count(state.channels.length, "channel") : "Live TV";
    $("tileSports").textContent = live ? `${live} live now` : "Scores and games";
    $("tileMovies").textContent = count(state.movies.length, "title");
    $("tileRadio").textContent = state.radioPlaying && state.radioStation ? state.radioStation.name : count(state.stations.length, "station");
    document.querySelector('.home-tile[data-go="movies"]').classList.toggle("hidden", !state.movies.length);
    document.querySelector('.home-tile[data-go="radio"]').classList.toggle("hidden", !state.stations.length);
  }

  function renderHome() {
    renderHomeScores();
    updatePipHeader();
    const liveEvs = state.channels.filter((c) => c.isLiveEvent);
    $("homeEventsBlock").classList.toggle("hidden", !liveEvs.length);
    if (liveEvs.length) {
      $("homeEventsCount").textContent = `${liveEvs.length} live`;
      $("homeEventsGrid").innerHTML = liveEvs.slice(0, 8).map(renderChannelTile).join("");
    }

    const favChannels = state.channels.filter((c) => isChannelFavorite(c));
    const recentChannels = state.recents.map((k) => state.channels.find((c) => c.key === k)).filter(Boolean);
    const seen = new Set();
    const featuredRadio = state.radioStation || (Array.isArray(state.stations) && state.stations[0]) || null;
    const radioOnAir = Boolean(state.radioStation && state.radioPlaying);
    const tvLimit = featuredRadio ? 5 : 6;
    const quick = [...favChannels, ...recentChannels, ...state.channels].filter((c) => {
      if (seen.has(c.key)) return false;
      seen.add(c.key);
      return true;
    }).slice(0, tvLimit);

    const radioTileHtml = featuredRadio ? `
      <button type="button" class="channel-tile bb-channel-card" data-play-radio-home="1">
        ${featuredRadio.logo_url ? `<img class="channel-logo-img" src="${escapeHtml(featuredRadio.logo_url)}" alt="">` : `<div class="bb-radio-mark">GLZ</div>`}
        <div class="channel-tile-body">
          <div class="channel-tile-name">900 ${escapeHtml(featuredRadio.name || "GLZ Radio")}</div>
          <div class="channel-tile-group ${radioOnAir ? "is-on-air" : ""}">${escapeHtml(featuredRadio.genre || "Live Radio")}${radioOnAir ? ", on air" : ""}</div>
        </div>
      </button>
    ` : "";

    $("homeChannelsMeta").textContent = `All ${state.channels.length} in Guide`;
    $("homeChannelsGrid").innerHTML = quick.map(renderChannelTile).join("") + radioTileHtml;
    bindChannelTileClicks($("view-home"));
    $("homeChannelsGrid").querySelector("[data-play-radio-home]")?.addEventListener("click", () => {
      if (radioOnAir && state.radioStation?.id === featuredRadio?.id) switchTab("radio");
      else if (featuredRadio && typeof playRadio === "function") playRadio(featuredRadio);
      else switchTab("radio");
    });

    const continueMovies = Object.entries(state.vodProgress || {})
      .filter(([, p]) => p && !p.completed && Number(p.positionSec || 0) >= 10)
      .sort((a, b) => Number(b[1].updatedAt || 0) - Number(a[1].updatedAt || 0))
      .map(([movieId, progress]) => ({ movie: state.movies.find((m) => String(m.id) === String(movieId)), progress }))
      .filter((x) => x.movie)
      .slice(0, 3);
    $("homeContinueBlock")?.classList.toggle("hidden", !continueMovies.length);
    if (continueMovies.length && $("homeContinueGrid")) {
      $("homeContinueMeta").textContent = "All movies";
      $("homeContinueGrid").innerHTML = continueMovies.map(({ movie, progress }) => {
        const dur = Number(progress?.durationSec || movie.duration_sec || 0);
        const pos = Number(progress?.positionSec || 0);
        const pct = dur > 0 ? Math.max(5, Math.min(100, Math.round((pos / dur) * 100))) : 25;
        return `
          <button type="button" class="bb-continue-card" data-movie-id="${escapeHtml(movie.id)}">
            <span class="bb-continue-title">${escapeHtml(movie.title || "Untitled")}</span>
            <span class="bb-continue-track"><span class="bb-continue-fill" style="width:${pct}%"></span></span>
          </button>
        `;
      }).join("");
      bindMovieClicks($("homeContinueGrid"));
    }

    const featuredMovies = state.movies.filter((m) => m.show_on_home).length
      ? state.movies.filter((m) => m.show_on_home).slice(0, 6)
      : state.movies.slice(0, 6);
    $("homeMoviesBlock").classList.toggle("hidden", !featuredMovies.length);
    if (featuredMovies.length) {
      $("homeMoviesGrid").innerHTML = featuredMovies.map(renderMovieCard).join("");
      bindMovieClicks($("homeMoviesGrid"));
    }
  }

  function renderChannelTile(ch) {
    const active = state.pipChannel?.key === ch.key ? "active" : "";
    const prog = getCurrentProgram(ch);
    const titleLine = `${ch.channelNum || ""} ${ch.title || ""}`.trim();
    return `
      <button type="button" class="channel-tile bb-channel-card ${active}" data-tune-key="${escapeHtml(ch.key)}">
        ${channelLogoHtml(ch)}
        <div class="channel-tile-body">
          <div class="channel-tile-name">${escapeHtml(titleLine)}${isChannelFavorite(ch) ? " ★" : ""}</div>
          <div class="channel-tile-group">${escapeHtml(prog?.title || ch.group || "Live")}</div>
        </div>
      </button>
    `;
  }

  function bindChannelTileClicks(root) {
    root.querySelectorAll("[data-tune-key]").forEach((btn) => {
      btn.addEventListener("click", () => {
        const ch = state.channels.find((c) => c.key === btn.dataset.tuneKey);
        if (ch) openPlayer(ch);
      });
    });
  }

  function formatSlotTime(ms) {
    const opts = { hour: "numeric", minute: "2-digit" };
    if (state.siteTimeZone) {
      try {
        return new Date(ms).toLocaleTimeString([], { ...opts, timeZone: state.siteTimeZone });
      } catch {}
    }
    return new Date(ms).toLocaleTimeString([], opts);
  }

  function renderEpgBadgesHtml(badges) {
    if (!badges) return "";
    return [
      badges.isLive ? `<span class="epg-pill is-live">Live</span>` : "",
      badges.isNew ? `<span class="epg-pill is-new">New</span>` : "",
      badges.quality ? `<span class="epg-pill is-hd">${escapeHtml(badges.quality)}</span>` : ""
    ].filter(Boolean).join("");
  }

  function updateEpgInfoBanner(ch, prog) {
    if (!ch) return;
    state.selectedGuideChannelKey = ch.key;
    state.selectedGuideProg = prog || null;

    const badges = getEpgBadges(prog, ch);
    const art = $("epgBannerArt");
    const logo = $("epgBannerLogo");
    if (art) {
      if (prog?.icon) {
        art.src = prog.icon;
        art.onerror = () => art.classList.add("hidden");
        art.classList.remove("hidden");
      } else {
        art.classList.add("hidden");
      }
    }
    if (logo) {
      if (ch.logo && !prog?.icon) { logo.src = ch.logo; logo.classList.remove("hidden"); }
      else logo.classList.add("hidden");
    }

    $("epgBannerCh").textContent = `CH ${ch.channelNum} · ${ch.title}`;
    $("epgBannerTime").textContent = prog ? `${formatSlotTime(prog.start)} – ${formatSlotTime(prog.stop)}` : "Live now";
    const catEl = $("epgBannerCat");
    if (catEl) {
      catEl.textContent = badges.categoryLabel;
      catEl.dataset.epgCat = badges.bucket;
    }
    const badgesEl = $("epgBannerBadges");
    if (badgesEl) badgesEl.innerHTML = renderEpgBadgesHtml(badges);
    $("epgBannerTitle").textContent = prog ? prog.title : `${ch.title} — Live Broadcast`;
    $("epgBannerDesc").textContent = prog?.desc || (ch.group ? `${ch.group} live broadcast stream on CH ${ch.channelNum}.` : "Live HD broadcast stream.");

    const retBtn = $("epgReturnLiveBtn");
    if (retBtn) {
      const showReturn = Boolean(state.liveStreamActive && state.paneAChannel && !state.paneAChannel.isMovie);
      retBtn.classList.toggle("hidden", !showReturn);
      if (showReturn) retBtn.textContent = `● Return to ${state.paneAChannel.title}`;
    }

    const isFav = isChannelFavorite(ch);
    $("epgBannerFavBtn").textContent = isFav ? "★ Favorited" : "☆ Favorite";
    const allowMv = state.viewer?.allow_multiview !== false && Number(state.viewer?.max_streams || 1) >= 2;
    $("epgBannerMvBtn").classList.toggle("hidden", !allowMv);

    const remindBtn = $("epgBannerRemindBtn");
    if (remindBtn) {
      const isUpcoming = Boolean(prog && prog.start > Date.now());
      remindBtn.classList.toggle("hidden", !isUpcoming);
      if (isUpcoming) {
        const reminded = isProgramReminded(ch, prog);
        remindBtn.classList.toggle("is-reminded", reminded);
        remindBtn.textContent = reminded ? "🔔 Reminder Set" : "🔔 Remind Me";
      }
    }
  }

  function updateGuideSelectionInPlace(chKey, progCell = null) {
    const root = $("guideList");
    if (!root) return;
    root.querySelectorAll(".dtv-epg-row.selected-ch").forEach((r) => r.classList.remove("selected-ch"));
    root.querySelectorAll(".dtv-epg-prog.is-selected").forEach((p) => p.classList.remove("is-selected"));
    if (progCell) {
      progCell.classList.add("is-selected");
      progCell.closest(".dtv-epg-row")?.classList.add("selected-ch");
    } else if (chKey) {
      const row = root.querySelector(`.dtv-epg-row[data-row-ch="${CSS.escape(chKey)}"]`);
      row?.classList.add("selected-ch");
    }
  }

  function updateGuideFavInPlace(chKey) {
    const ch = state.channels.find((c) => c.key === chKey || canonicalChannelKey(c) === String(chKey).toLowerCase());
    const isFav = ch ? isChannelFavorite(ch) : state.favorites.has(chKey);
    const favPill = $("guideCategories")?.querySelector('[data-cat="FAVORITES"]');
    if (favPill) favPill.textContent = `★ Favorites (${countLoadedFavorites()})`;
    if (state.guideCategory === "FAVORITES") {
      renderGuide();
      return;
    }
    const domKey = ch ? ch.key : chKey;
    $("guideList")?.querySelectorAll(`[data-fav-key="${CSS.escape(domKey)}"]`).forEach((btn) => {
      btn.classList.toggle("is-fav", isFav);
      btn.textContent = isFav ? "★" : "☆";
    });
    if (state.selectedGuideChannelKey === domKey && $("epgBannerFavBtn")) {
      $("epgBannerFavBtn").textContent = isFav ? "★ Favorited" : "☆ Favorite";
    }
    if (state.epgSheetChannelKey === domKey && $("epgSheetFavBtn")) {
      $("epgSheetFavBtn").textContent = isFav ? "★ Favorited" : "☆ Favorite";
    }
  }

  function renderEpgSheetFeatured(ch, prog) {
    state.epgSheetProg = prog || null;
    const now = Date.now();
    const isAiring = Boolean(prog && prog.start <= now && prog.stop > now);
    const metaEl = $("epgSheetProgMeta");
    const titleEl = $("epgSheetProgTitle");
    const descEl = $("epgSheetProgDesc");
    if (!metaEl || !titleEl || !descEl) return;

    const badges = getEpgBadges(prog, ch);
    const sheetArt = $("epgSheetArt");
    if (sheetArt) {
      if (prog?.icon) {
        sheetArt.src = prog.icon;
        sheetArt.onerror = () => sheetArt.classList.add("hidden");
        sheetArt.classList.remove("hidden");
      } else {
        sheetArt.classList.add("hidden");
      }
    }

    const timeText = prog ? `${formatSlotTime(prog.start)} – ${formatSlotTime(prog.stop)}` : "Live now";
    metaEl.innerHTML = `
      ${isAiring || !prog ? '<span class="live-dot"></span><span>ON NOW</span>' : "<span>UPCOMING</span>"}
      <span>·</span>
      <span>${escapeHtml(timeText)}</span>
      <span>·</span>
      <span class="epg-cat-chip" data-epg-cat="${escapeHtml(badges.bucket)}">${escapeHtml(badges.categoryLabel)}</span>
      ${renderEpgBadgesHtml(badges)}
    `;
    titleEl.textContent = prog ? prog.title : `${ch.title} — Live Broadcast`;
    descEl.textContent = prog?.desc || (ch.group
      ? `${ch.group} live HD broadcast on CH ${ch.channelNum}. Tap Watch Live to tune immediately.`
      : "Live HD broadcast stream on GLZ TV.");

    const sheetRemBtn = $("epgSheetRemindBtn");
    if (sheetRemBtn) {
      const isUpcoming = Boolean(prog && prog.start > now);
      sheetRemBtn.classList.toggle("hidden", !isUpcoming);
      if (isUpcoming) {
        const reminded = isProgramReminded(ch, prog);
        sheetRemBtn.classList.toggle("is-reminded", reminded);
        sheetRemBtn.textContent = reminded ? "🔔 Reminder Set" : "🔔 Remind Me";
      }
    }
  }

  function openEpgDetailSheet(ch, focusProg = null) {
    const sheet = $("epgDetailSheet");
    if (!sheet || !ch) return;
    state.epgSheetChannelKey = ch.key;

    const logo = $("epgSheetLogo");
    if (logo) {
      if (ch.logo) { logo.src = ch.logo; logo.classList.remove("hidden"); }
      else logo.classList.add("hidden");
    }
    $("epgSheetChMeta").textContent = `CH ${ch.channelNum}${ch.group ? ` · ${ch.group}` : ""}`;
    $("epgSheetTitle").textContent = ch.title;

    const isFav = isChannelFavorite(ch);
    $("epgSheetFavBtn").textContent = isFav ? "★ Favorited" : "☆ Favorite";
    const allowMv = state.viewer?.allow_multiview !== false && Number(state.viewer?.max_streams || 1) >= 2;
    $("epgSheetMvBtn").classList.toggle("hidden", !allowMv);

    const now = Date.now();
    const allProgs = getChannelPrograms(ch);
    const upcoming = allProgs.filter((p) => p.stop > now - 15 * 60_000).slice(0, 32);
    const activeProg = focusProg || upcoming.find((p) => p.start <= now && p.stop > now) || upcoming[0] || null;
    renderEpgSheetFeatured(ch, activeProg);

    $("epgSheetSchedCount").textContent = upcoming.length
      ? `${upcoming.length} ${upcoming.length === 1 ? "SHOW" : "SHOWS"}`
      : "NO GUIDE DATA";

    const listEl = $("epgSheetSchedule");
    if (!upcoming.length) {
      listEl.innerHTML = `<div class="welcome-sub" style="padding:8px 0;">Full program guide data is not available for this channel right now.</div>`;
    } else {
      listEl.innerHTML = upcoming.map((p, idx) => {
        const isAiring = p.start <= now && p.stop > now;
        const isSel = activeProg && p.start === activeProg.start && p.title === activeProg.title;
        return `
          <button type="button" class="epg-sheet-row ${isAiring ? "is-airing" : ""} ${isSel ? "is-selected" : ""}" data-sheet-idx="${idx}">
            <span class="epg-sheet-row-time">${isAiring ? "NOW" : escapeHtml(formatSlotTime(p.start))}</span>
            <span class="epg-sheet-row-info">
              <div class="epg-sheet-row-title">${escapeHtml(p.title)}</div>
              <div class="epg-sheet-row-cat">${escapeHtml(formatSlotTime(p.start))} – ${escapeHtml(formatSlotTime(p.stop))}${p.category ? ` · ${escapeHtml(p.category)}` : ""}</div>
            </span>
          </button>
        `;
      }).join("");

      listEl.querySelectorAll("[data-sheet-idx]").forEach((rowBtn) => {
        rowBtn.addEventListener("click", () => {
          const idx = Number(rowBtn.dataset.sheetIdx);
          const p = upcoming[idx];
          if (!p) return;
          listEl.querySelectorAll(".epg-sheet-row.is-selected").forEach((n) => n.classList.remove("is-selected"));
          rowBtn.classList.add("is-selected");
          renderEpgSheetFeatured(ch, p);
        });
      });
    }

    openAnimatedOverlay(sheet);
  }

  function closeEpgDetailSheet() {
    closeAnimatedOverlay($("epgDetailSheet"), 250);
  }

  function getEpgSlotWidthPx() {
    const label = $("guideList")?.querySelector(".dtv-epg-slot-label");
    if (label && label.offsetWidth > 0) return label.offsetWidth;
    const raw = getComputedStyle(document.documentElement).getPropertyValue("--epg-slot-w");
    return parseFloat(raw) || 190;
  }

  function shiftGuideTime(deltaMinutes) {
    const scroller = $("guideList")?.querySelector(".dtv-epg-scroller");
    if (state.activeGuideMode === "grid" && scroller) {
      const slotW = getEpgSlotWidthPx();
      const stepPx = slotW * Math.max(1, Math.round(Math.abs(deltaMinutes) / 30));
      if (deltaMinutes > 0) {
        if (scroller.scrollLeft + scroller.clientWidth < scroller.scrollWidth - 24) {
          scroller.scrollBy({ left: stepPx, behavior: "smooth" });
          return;
        }
        state.epgOffsetMinutes = Math.min(720, (state.epgOffsetMinutes || 0) + 120);
        renderGuide({ resetScrollX: true });
        return;
      }
      if (deltaMinutes < 0) {
        if (scroller.scrollLeft > 16) {
          scroller.scrollBy({ left: -stepPx, behavior: "smooth" });
          return;
        }
        state.epgOffsetMinutes = Math.max(-60, (state.epgOffsetMinutes || 0) - 60);
        renderGuide({ resetScrollX: true });
        return;
      }
    }
    state.epgOffsetMinutes = Math.max(-60, Math.min(720, (state.epgOffsetMinutes || 0) + deltaMinutes));
    renderGuide({ resetScrollX: true });
  }

  function jumpGuideToNow() {
    const needRerender = (state.epgOffsetMinutes || 0) !== 0;
    state.epgOffsetMinutes = 0;
    if (needRerender) {
      renderGuide({ resetScrollX: true });
      return;
    }
    const scroller = $("guideList")?.querySelector(".dtv-epg-scroller");
    if (scroller) scroller.scrollTo({ left: 0, behavior: "smooth" });
    else renderGuide();
  }

  function renderGuide(opts = {}) {
    const groups = [...new Set(state.channels.map((c) => c.group || "TV"))];
    const cats = [
      { id: "ALL", label: `All (${state.channels.length})` },
      { id: "FAVORITES", label: `★ Favorites (${countLoadedFavorites()})` },
      ...groups.map((g) => ({ id: g, label: g }))
    ];
    $("guideCategories").innerHTML = cats.map((c) => `
      <button type="button" class="cat-btn ${state.guideCategory === c.id ? "active" : ""}" data-cat="${escapeHtml(c.id)}">
        ${escapeHtml(c.label)}
      </button>
    `).join("");
    $("guideCategories").querySelectorAll("[data-cat]").forEach((b) => {
      b.addEventListener("click", () => { state.guideCategory = b.dataset.cat; renderGuide(); });
    });

    const viewportW = typeof window !== "undefined" ? window.innerWidth : 1280;
    const isMobileViewport = viewportW <= 720;
    const mode = resolveGuideLayoutMode(viewportW, state.guideModePref);
    const modeChanged = state.activeGuideMode !== mode;
    state.activeGuideMode = mode;

    // Sync Cards | Grid toggle pills & mobile timebar visibility
    $("epgModeToggle")?.querySelectorAll("[data-epg-mode]").forEach((btn) => {
      btn.classList.toggle("active", btn.dataset.epgMode === mode);
    });
    $("epgMobileTimeBar")?.classList.toggle("hidden", !(mode === "grid" && isMobileViewport));

    const guideListEl = $("guideList");
    const prevScroller = guideListEl.querySelector(".dtv-epg-scroller");
    const savedScrollLeft = !opts.resetScrollX && !modeChanged && prevScroller ? prevScroller.scrollLeft : 0;
    const savedScrollTop = !modeChanged && prevScroller ? prevScroller.scrollTop : 0;

    guideListEl.classList.toggle("is-cards-mode", mode === "cards");

    const enriched = state.channels.map((ch) => ({ ...ch, nowPlaying: getCurrentProgram(ch) }));
    const filtered = filterGuideChannels(enriched, { category: state.guideCategory, query: state.guideQuery, favorites: state.favorites });

    if (!filtered.length) {
      guideListEl.innerHTML = `<div class="broadcast-panel welcome-sub">No channels match your filter.</div>`;
      return;
    }

    const now = Date.now();

    // Default banner selection to currently playing channel or first filtered channel
    const defaultCh = filtered.find((c) => c.key === state.selectedGuideChannelKey) ||
      filtered.find((c) => c.key === state.paneAChannel?.key) ||
      filtered[0];
    if (defaultCh && (!state.selectedGuideChannelKey || !filtered.some((c) => c.key === state.selectedGuideChannelKey))) {
      updateEpgInfoBanner(defaultCh, defaultCh.nowPlaying);
    }

    // ── MODE A: Adaptive Mobile "On Now + Up Next" Vertical Cards (YouTube TV / Fubo Style) ──
    if (mode === "cards") {
      const nextProgMap = new Map();
      const cardsHtml = filtered.map((ch) => {
        const isFav = isChannelFavorite(ch);
        const isPlaying = state.paneAChannel?.key === ch.key || state.pipChannel?.key === ch.key;
        const allProgs = getChannelPrograms(ch);
        const nowProg = ch.nowPlaying;
        const nextProg = allProgs.find((p) => nowProg ? p.start >= nowProg.stop : p.start > now) || null;
        nextProgMap.set(ch.key, nextProg);

        const pct = nowProg
          ? Math.max(0, Math.min(100, Math.round(((now - nowProg.start) / Math.max(1, nowProg.stop - nowProg.start)) * 100)))
          : 0;
        const timeRange = nowProg
          ? `${formatSlotTime(nowProg.start)} – ${formatSlotTime(nowProg.stop)}`
          : "Live now";
        const badges = getEpgBadges(nowProg, ch);

        return `
          <article class="epg-card ${isPlaying ? "is-playing" : ""}" data-card-ch="${escapeHtml(ch.key)}" data-epg-cat="${escapeHtml(badges.bucket)}">
            <div class="epg-card-head">
              <span class="epg-card-chnum">CH ${escapeHtml(ch.channelNum)}</span>
              ${channelLogoHtml(ch, "epg-card-logo")}
              <span class="epg-card-chname">${escapeHtml(ch.title)}</span>
              <button type="button" class="fav-btn ${isFav ? "is-fav" : ""}" data-fav-key="${escapeHtml(ch.key)}" title="Toggle Favorite">${isFav ? "★" : "☆"}</button>
              <button type="button" class="epg-card-sched-btn" data-sheet-ch="${escapeHtml(ch.key)}" title="Full Schedule">Schedule ›</button>
            </div>
            <div class="epg-card-now" data-tune-ch="${escapeHtml(ch.key)}" role="button" tabindex="0">
              <div class="epg-card-now-info">
                <div class="epg-card-now-meta">
                  <span class="live-dot"></span>
                  <span>${escapeHtml(timeRange)}</span>
                  <span class="epg-card-now-cat epg-cat-chip" data-epg-cat="${escapeHtml(badges.bucket)}">${escapeHtml(badges.categoryLabel)}</span>
                  ${renderEpgBadgesHtml(badges)}
                </div>
                <div class="epg-card-now-title">${escapeHtml(nowProg ? nowProg.title : `${ch.title} — Live Broadcast`)}</div>
              </div>
              <span class="epg-card-watch-cta">${isPlaying ? "● Live" : "▶ Watch"}</span>
            </div>
            ${nowProg ? `<div class="epg-card-progress"><div class="epg-card-progress-fill" style="width:${pct}%"></div></div>` : ""}
            <div class="epg-card-next" data-sheet-next="${escapeHtml(ch.key)}" role="button" tabindex="0">
              <span class="epg-card-next-tag">Next</span>
              ${nextProg
                ? `<span class="epg-card-next-time">${escapeHtml(formatSlotTime(nextProg.start))}</span>
                   <span class="epg-card-next-title">${escapeHtml(nextProg.title)}</span>`
                : `<span class="epg-card-next-title">Tap for full schedule &amp; channel details</span>`
              }
            </div>
          </article>
        `;
      }).join("");

      guideListEl.innerHTML = `<div class="epg-cards-list ${modeChanged || opts.animate ? "epg-mode-animate" : ""}">${cardsHtml}</div>`;

      guideListEl.querySelectorAll("[data-tune-ch]").forEach((el) => {
        el.addEventListener("click", () => {
          const ch = state.channels.find((c) => c.key === el.dataset.tuneCh);
          if (ch) openPlayer(ch);
        });
      });

      guideListEl.querySelectorAll("[data-sheet-ch]").forEach((btn) => {
        btn.addEventListener("click", (e) => {
          e.stopPropagation();
          const ch = filtered.find((c) => c.key === btn.dataset.sheetCh);
          if (ch) openEpgDetailSheet(ch, ch.nowPlaying);
        });
      });

      guideListEl.querySelectorAll("[data-sheet-next]").forEach((row) => {
        row.addEventListener("click", () => {
          const ch = filtered.find((c) => c.key === row.dataset.sheetNext);
          if (ch) openEpgDetailSheet(ch, nextProgMap.get(ch.key) || ch.nowPlaying);
        });
      });

      guideListEl.querySelectorAll("[data-fav-key]").forEach((btn) => {
        btn.addEventListener("click", (e) => {
          e.stopPropagation();
          toggleFavorite(btn.dataset.favKey);
          updateGuideFavInPlace(btn.dataset.favKey);
        });
      });
      return;
    }

    // ── MODE B: 6-Hour Sticky Scrollable Timeline Grid (Desktop, Tablet & Mobile Grid) ──
    const halfHourMs = 30 * 60_000;
    const baseSlot = Math.floor(now / halfHourMs) * halfHourMs;
    const offsetMs = (state.epgOffsetMinutes || 0) * 60_000;
    const windowStart = baseSlot + offsetMs;
    const slotCount = 12; // 6 full hours (12 × 30-minute slots)
    const windowEnd = windowStart + slotCount * halfHourMs;
    const nowPct = ((now - windowStart) / (windowEnd - windowStart)) * 100;
    const showNowLine = nowPct >= 0 && nowPct <= 100;

    const dateLabel = new Date(windowStart).toLocaleDateString([], { weekday: "short", month: "short", day: "numeric" }).toUpperCase();
    const slotHeaders = Array.from({ length: slotCount }, (_, i) => {
      const slotMs = windowStart + i * halfHourMs;
      return `<div class="dtv-epg-slot-label">${escapeHtml(formatSlotTime(slotMs))}</div>`;
    }).join("");

    // Single-pass timeline projection (reused for both HTML render and click handlers)
    const progCache = new Map();
    const rowsHtml = filtered.map((ch) => {
      const isFav = isChannelFavorite(ch);
      const isSelectedCh = state.selectedGuideChannelKey === ch.key;
      const programs = projectProgramsToTimeline(getChannelPrograms(ch), windowStart, windowEnd);
      progCache.set(ch.key, programs);
      const fallbackBucket = resolveEpgCategoryBucket("", ch.group);

      const cellsHtml = programs.length
        ? programs.map((p, idx) => {
            const isAiring = p.start <= now && p.stop > now;
            const pct = isAiring ? Math.max(0, Math.min(100, Math.round(((now - p.start) / Math.max(1, p.stop - p.start)) * 100))) : 0;
            const isSel = isSelectedCh && state.selectedGuideProg?.start === p.start && state.selectedGuideProg?.title === p.title;
            const badges = getEpgBadges(p, ch);
            const inlinePills = [
              badges.isLive ? `<span class="epg-pill is-live">Live</span>` : "",
              badges.isNew ? `<span class="epg-pill is-new">New</span>` : "",
              badges.quality === "4K" ? `<span class="epg-pill is-hd">4K</span>` : ""
            ].filter(Boolean).join("");
            return `
              <div class="dtv-epg-prog ${isAiring ? "is-airing" : ""} ${isSel ? "is-selected" : ""}" tabindex="0"
                   data-epg-cat="${escapeHtml(badges.bucket)}"
                   style="left:${p.leftPct.toFixed(2)}%;width:calc(${p.widthPct.toFixed(2)}% - 2px);"
                   data-epg-ch="${escapeHtml(ch.key)}" data-epg-idx="${idx}" data-epg-airing="${isAiring ? "1" : "0"}">
                <div class="dtv-epg-prog-head">
                  <div class="dtv-epg-prog-title">${escapeHtml(p.title)}</div>
                  ${inlinePills}
                </div>
                <div class="dtv-epg-prog-sub">${escapeHtml(formatSlotTime(p.start))}${p.category ? ` · ${escapeHtml(p.category)}` : ""}</div>
                ${isAiring ? `<div class="dtv-epg-prog-bar"><div class="dtv-epg-prog-bar-fill" style="width:${pct}%"></div></div>` : ""}
              </div>
            `;
          }).join("")
        : `
          <div class="dtv-epg-prog is-airing ${isSelectedCh ? "is-selected" : ""}" tabindex="0"
               data-epg-cat="${escapeHtml(fallbackBucket)}"
               style="left:0;width:calc(100% - 2px);"
               data-epg-ch="${escapeHtml(ch.key)}" data-epg-idx="-1" data-epg-airing="1">
            <div class="dtv-epg-prog-title">${escapeHtml(ch.title)} · Live Broadcast</div>
            <div class="dtv-epg-prog-sub">${escapeHtml(ch.group || "HD Live")}</div>
          </div>
        `;

      return `
        <div class="dtv-epg-row ${isSelectedCh ? "selected-ch" : ""}" data-row-ch="${escapeHtml(ch.key)}">
          <div class="dtv-epg-ch-cell" tabindex="0" data-tune-ch="${escapeHtml(ch.key)}" title="Click to watch CH ${escapeHtml(ch.channelNum)} ${escapeHtml(ch.title)}">
            <span class="dtv-epg-ch-num">${escapeHtml(ch.channelNum)}</span>
            ${channelLogoHtml(ch, "dtv-epg-ch-logo")}
            <span class="dtv-epg-ch-name">${escapeHtml(ch.title)}</span>
            <button type="button" class="fav-btn ${isFav ? "is-fav" : ""}" data-fav-key="${escapeHtml(ch.key)}" title="Toggle Favorite">${isFav ? "★" : "☆"}</button>
          </div>
          <div class="dtv-epg-track">
            ${cellsHtml}
            ${showNowLine ? `<div class="dtv-epg-now-line" style="left:${nowPct.toFixed(2)}%;"></div>` : ""}
          </div>
        </div>
      `;
    }).join("");

    guideListEl.innerHTML = `
      <div class="dtv-epg-scroller ${modeChanged || opts.animate ? "epg-mode-animate" : ""}">
        <div class="dtv-epg-canvas">
          <div class="dtv-epg-header">
            <div class="dtv-epg-date-cell">
              <span>${escapeHtml(dateLabel)}</span>
              <span style="color:var(--text-muted);">${filtered.length} CH</span>
            </div>
            <div class="dtv-epg-slots">
              ${slotHeaders}
              ${showNowLine ? `<div class="dtv-epg-now-line" style="left:${nowPct.toFixed(2)}%;"></div>` : ""}
            </div>
          </div>
          <div class="dtv-epg-body">${rowsHtml}</div>
        </div>
      </div>
    `;

    const newScroller = guideListEl.querySelector(".dtv-epg-scroller");
    if (newScroller && (savedScrollLeft > 0 || savedScrollTop > 0)) {
      newScroller.scrollLeft = savedScrollLeft;
      newScroller.scrollTop = savedScrollTop;
    }

    // Click left channel cell -> watch live immediately
    guideListEl.querySelectorAll("[data-tune-ch]").forEach((cell) => {
      cell.addEventListener("click", (e) => {
        if (e.target.closest("[data-fav-key]")) return;
        const ch = state.channels.find((c) => c.key === cell.dataset.tuneCh);
        if (ch) openPlayer(ch);
      });
    });

    // Hover/click programme cells -> in-place selection update (zero DOM rebuild!)
    guideListEl.querySelectorAll("[data-epg-ch]").forEach((cell) => {
      const ch = state.channels.find((c) => c.key === cell.dataset.epgCh);
      if (!ch) return;
      const idx = Number(cell.dataset.epgIdx);
      const prog = idx >= 0 ? (progCache.get(ch.key) || [])[idx] : null;
      cell.addEventListener("mouseenter", () => updateEpgInfoBanner(ch, prog));
      cell.addEventListener("focus", () => updateEpgInfoBanner(ch, prog));
      cell.addEventListener("click", () => {
        const alreadySelected = state.selectedGuideChannelKey === ch.key &&
          ((!prog && !state.selectedGuideProg) || (prog && state.selectedGuideProg?.start === prog.start));
        updateEpgInfoBanner(ch, prog);
        updateGuideSelectionInPlace(ch.key, cell);
        if (window.innerWidth <= 720) {
          if (cell.dataset.epgAiring === "1") openPlayer(ch);
          else openEpgDetailSheet(ch, prog);
        } else if (cell.dataset.epgAiring === "1" || alreadySelected) {
          openPlayer(ch);
        }
      });
    });

    guideListEl.querySelectorAll("[data-fav-key]").forEach((btn) => {
      btn.addEventListener("click", (e) => {
        e.stopPropagation();
        toggleFavorite(btn.dataset.favKey);
        updateGuideFavInPlace(btn.dataset.favKey);
      });
    });
  }

  function renderSports() {
    const sportsChannels = state.channels.filter((c) =>
      c.isLiveEvent || /sport|espn|fox sports|nfl|nba|mlb|nhl|f1|bein|tudn|golf/i.test(`${c.group} ${c.title}`)
    ).slice(0, 8);
    $("sportsOnNowBlock").classList.toggle("hidden", !sportsChannels.length);
    if (sportsChannels.length) {
      $("sportsOnNowMeta").textContent = `${sportsChannels.length} ${sportsChannels.length === 1 ? "channel" : "channels"}`;
      $("sportsOnNowGrid").innerHTML = sportsChannels.map(renderChannelTile).join("");
      bindChannelTileClicks($("sportsOnNowGrid"));
    }

    const tabs = [{ key: "ALL", label: "All Leagues" }, ...LEAGUE_ENDPOINTS];
    $("sportsLeagueTabs").innerHTML = tabs.map((t) => `
      <button type="button" class="cat-btn ${state.sportsLeague === t.key ? "active" : ""}" data-league="${escapeHtml(t.key)}">
        ${escapeHtml(t.label)}
      </button>
    `).join("");
    $("sportsLeagueTabs").querySelectorAll("[data-league]").forEach((b) => {
      b.addEventListener("click", () => { state.sportsLeague = b.dataset.league; renderSports(); });
    });

    const filtered = state.sportsLeague === "ALL" ? state.games : state.games.filter((g) => g.league === state.sportsLeague);
    if (!filtered.length) {
      $("sportsGrid").innerHTML = `<div class="broadcast-panel welcome-sub">No games scheduled for this league right now.</div>`;
      return;
    }

    $("sportsGrid").innerHTML = filtered.map((g) => {
      const hasScores = g.away.score !== "" && g.home.score !== "" && (g.isLive || g.isFinal);
      const aLead = hasScores && Number(g.away.score) > Number(g.home.score);
      const hLead = hasScores && Number(g.home.score) > Number(g.away.score);
      const accent = LEAGUE_ACCENTS[g.league] || "#00a8e8";
      const directCh = findDirectChannelForGame(g, state.channels);
      return `
        <article class="score-card ${g.isLive ? "is-live" : ""}" style="${g.isLive ? "" : `border-top-color:${accent}`};${directCh ? "cursor:pointer;" : ""}" data-direct-ch="${escapeHtml(directCh?.key || "")}">
          <div class="score-card-head">
            <span>${escapeHtml(g.league)}${directCh ? ` · ▶ CH ${escapeHtml(directCh.channelNum)}` : (g.broadcast ? ` · ${escapeHtml(g.broadcast)}` : "")}</span>
            <span class="${g.isLive ? "score-status live" : ""}">${g.isLive ? "● " : ""}${escapeHtml(g.statusText)}</span>
          </div>
          <div class="score-card-team">
            <div class="score-card-team-left">
              ${g.away.logo ? `<img class="team-logo-30" src="${escapeHtml(g.away.logo)}" alt="">` : ""}
              <span class="score-card-name">${escapeHtml(g.away.name)}</span>
              ${g.away.record ? `<span class="score-card-record">${escapeHtml(g.away.record)}</span>` : ""}
            </div>
            <span class="score-card-num ${aLead ? "leading" : ""}">${hasScores ? escapeHtml(g.away.score) : "—"}</span>
          </div>
          <div class="score-card-team">
            <div class="score-card-team-left">
              ${g.home.logo ? `<img class="team-logo-30" src="${escapeHtml(g.home.logo)}" alt="">` : ""}
              <span class="score-card-name">${escapeHtml(g.home.name)}</span>
              ${g.home.record ? `<span class="score-card-record">${escapeHtml(g.home.record)}</span>` : ""}
            </div>
            <span class="score-card-num ${hLead ? "leading" : ""}">${hasScores ? escapeHtml(g.home.score) : "—"}</span>
          </div>
        </article>
      `;
    }).join("");

    $("sportsGrid").querySelectorAll("[data-direct-ch]").forEach((card) => {
      if (!card.dataset.directCh) return;
      card.addEventListener("click", () => {
        const ch = state.channels.find((c) => c.key === card.dataset.directCh);
        if (ch) openPlayer(ch);
      });
    });
  }

  function renderMovieCard(m) {
    const prog = state.vodProgress?.[String(m.id)];
    const hasResume = Boolean(prog && !prog.completed && Number(prog.positionSec || 0) >= 10);
    const pct = hasResume && prog.durationSec > 0
      ? Math.max(4, Math.min(96, Math.round((prog.positionSec / prog.durationSec) * 100)))
      : (hasResume ? 25 : 0);
    const meta = [m.release_year, m.runtime_minutes ? `${m.runtime_minutes}m` : "", ...(m.genres || []).slice(0, 1)].filter(Boolean).join(" · ") || "On Demand";
    return `
      <button type="button" class="movie-card" data-movie-id="${escapeHtml(m.id)}">
        <div class="movie-poster-wrap">
          ${m.poster_url ? `<img class="movie-poster" src="${escapeHtml(m.poster_url)}" alt="${escapeHtml(m.title)}" loading="lazy">` : `<div class="movie-poster-empty">${escapeHtml(m.title)}</div>`}
          ${hasResume ? `<span class="movie-resume-badge">▶ ${escapeHtml(formatResumeTime(prog.positionSec))}</span><div class="movie-progress-track"><div class="movie-progress-fill" style="width:${pct}%"></div></div>` : ""}
        </div>
        <div class="movie-info">
          <div class="movie-title">${escapeHtml(m.title)}</div>
          <div class="movie-meta">${escapeHtml(meta)}</div>
        </div>
      </button>
    `;
  }

  function playMovieRecord(mv, { restart = false } = {}) {
    if (!mv?.stream_url) return;
    if (mv.source === "youtube") { openYouTubePlayer(mv, { restart }); return; }
    if (restart) {
      const mid = String(mv.id);
      delete state.vodProgress[mid];
      saveVodProgressLocal();
    }
    if (isOverlayOpen($("seriesModal"))) closeSeriesModal();
    openPlayer({
      key: `movie:${mv.id}`,
      movieId: String(mv.id),
      title: mv.title,
      channelNum: "VOD",
      group: (mv.genres || []).join(" · ") || "On Demand",
      media_url: mv.stream_url,
      logo: mv.poster_url || "",
      isMovie: true,
      _restartFromZero: restart
    });
  }

  // ── YouTube titles: YouTube's own embedded player (no stream extraction) ──────
  let youTubeApiPromise = null;
  function loadYouTubeApi() {
    if (window.YT?.Player) return Promise.resolve(window.YT);
    if (!youTubeApiPromise) {
      youTubeApiPromise = new Promise((resolve, reject) => {
        const previous = window.onYouTubeIframeAPIReady;
        window.onYouTubeIframeAPIReady = () => { previous?.(); resolve(window.YT); };
        const script = document.createElement("script");
        script.src = "https://www.youtube.com/iframe_api";
        script.onerror = () => { youTubeApiPromise = null; reject(new Error("YouTube player didn't load")); };
        document.head.appendChild(script);
      });
    }
    return youTubeApiPromise;
  }

  function isYouTubeOpen() {
    return !$("ytOverlay")?.classList.contains("hidden");
  }

  function saveYouTubeProgress(forcePush = false) {
    const mv = state.ytMovie;
    const player = state.ytPlayer;
    if (!mv || mv.youtube_live || !player?.getCurrentTime) return;
    try { recordVodProgress(String(mv.id), player.getCurrentTime(), player.getDuration(), mv.title, mv.poster_url || "", forcePush); } catch {}
  }

  async function openYouTubePlayer(mv, { restart = false } = {}) {
    if (isOverlayOpen($("seriesModal"))) closeSeriesModal();
    if (state.playerOpen) closePlayer({ forceStop: true });
    stopPipVideo();
    if (state.radioPlaying) { $("radioAudio").pause(); state.radioPlaying = false; updateRadioDock(); }
    closeYouTubePlayer({ save: true });

    const id = String(mv.id);
    if (restart) { delete state.vodProgress[id]; saveVodProgressLocal(); }
    const saved = !restart && !mv.youtube_live ? state.vodProgress?.[id] : null;
    const start = saved && !saved.completed && Number(saved.positionSec) >= 10 ? Math.floor(saved.positionSec) : 0;

    state.ytMovie = mv;
    state.currentActivity = `Watching ${mv.title}`;
    $("ytTitle").textContent = mv.youtube_live ? `${mv.title} · LIVE` : mv.title;
    $("ytMessage").classList.add("hidden");
    $("ytPlayerHost").innerHTML = '<div id="ytPlayerFrame"></div>';
    $("ytOverlay").classList.remove("hidden");
    $("ytOverlay").focus();

    try {
      const YT = await loadYouTubeApi();
      if (state.ytMovie !== mv) return;
      const playerVars = { autoplay: 1, playsinline: 1, rel: 0, modestbranding: 1, origin: location.origin, ...(start ? { start } : {}) };
      if (!mv.youtube_id && mv.youtube_playlist_id) Object.assign(playerVars, { listType: "playlist", list: mv.youtube_playlist_id });
      state.ytPlayer = new YT.Player("ytPlayerFrame", {
        width: "100%",
        height: "100%",
        host: "https://www.youtube-nocookie.com",
        ...(mv.youtube_id ? { videoId: mv.youtube_id } : {}),
        playerVars,
        events: {
          onReady: (e) => { e.target.playVideo?.(); $("ytOverlay").focus(); if (start) showToast(`Resuming at ${formatResumeTime(start)}`); },
          onStateChange: (e) => { if (e.data === 0) saveYouTubeProgress(true); },
          onError: (e) => {
            // 101/150: the owner turned off playback on other sites; 100: removed or private.
            const blocked = e.data === 101 || e.data === 150;
            showYouTubeMessage(blocked ? "This video can only be watched on YouTube." : "This video isn't available.", blocked);
          }
        }
      });
      clearInterval(state.ytSaveTimer);
      state.ytSaveTimer = setInterval(() => saveYouTubeProgress(false), 12_000);
    } catch {
      showYouTubeMessage("The YouTube player couldn't load.", true);
    }
  }

  function showYouTubeMessage(text, offerYouTube) {
    const mv = state.ytMovie;
    const link = mv ? (mv.youtube_id ? `https://www.youtube.com/watch?v=${encodeURIComponent(mv.youtube_id)}` : `https://www.youtube.com/playlist?list=${encodeURIComponent(mv.youtube_playlist_id || "")}`) : "";
    $("ytMessage").innerHTML = `<p>${escapeHtml(text)}</p>${offerYouTube && link ? `<a class="yt-open-link" href="${escapeHtml(link)}" target="_blank" rel="noopener">Open on YouTube</a>` : ""}`;
    $("ytMessage").classList.remove("hidden");
  }

  function closeYouTubePlayer({ save = true } = {}) {
    if (save) saveYouTubeProgress(true);
    clearInterval(state.ytSaveTimer);
    state.ytSaveTimer = null;
    try { state.ytPlayer?.destroy?.(); } catch {}
    state.ytPlayer = null;
    state.ytMovie = null;
    const host = $("ytPlayerHost");
    if (host) host.innerHTML = "";
    $("ytOverlay")?.classList.add("hidden");
  }

  /** Remote / keyboard while the YouTube player is up. Returns true when the key was used. */
  function handleYouTubeKey(key) {
    if (!isYouTubeOpen()) return false;
    const player = state.ytPlayer;
    const live = Boolean(state.ytMovie?.youtube_live);
    if (key === "Escape" || key === "Backspace" || key === "GoBack") { closeYouTubePlayer(); return true; }
    if (!player?.getPlayerState) return true;
    if (key === "Enter" || key === " " || key === "MediaPlayPause" || key === "MediaPlay" || key === "MediaPause") {
      if (player.getPlayerState() === 1) player.pauseVideo(); else player.playVideo();
      return true;
    }
    if (!live && (key === "ArrowLeft" || key === "ArrowRight")) {
      player.seekTo(Math.max(0, player.getCurrentTime() + (key === "ArrowRight" ? 10 : -10)), true);
      return true;
    }
    if (key === "MediaTrackNext" && player.nextVideo) { player.nextVideo(); return true; }
    if (key === "MediaTrackPrevious" && player.previousVideo) { player.previousVideo(); return true; }
    return true;
  }

  function bindMovieClicks(root) {
    root.querySelectorAll("[data-movie-id]").forEach((btn) => {
      btn.addEventListener("click", () => {
        const mv = state.movies.find((m) => String(m.id) === String(btn.dataset.movieId));
        if (mv) playMovieRecord(mv);
      });
    });
    root.querySelectorAll("[data-series-id]").forEach((btn) => {
      btn.addEventListener("click", () => openSeriesModal(btn.dataset.seriesId));
    });
  }

  function renderSeriesCard(series) {
    const meta = [
      series.release_year || "",
      `${series.seasonCount} ${series.seasonCount === 1 ? "Season" : "Seasons"}`,
      `${series.episodeCount} ${series.episodeCount === 1 ? "Ep" : "Eps"}`
    ].filter(Boolean).join(" · ");
    return `
      <button type="button" class="movie-card" data-series-id="${escapeHtml(series.id)}">
        <div class="movie-poster-wrap">
          ${series.poster_url ? `<img class="movie-poster" src="${escapeHtml(series.poster_url)}" alt="${escapeHtml(series.title)}" loading="lazy">` : `<div class="movie-poster-empty">${escapeHtml(series.title)}</div>`}
          <span class="series-card-badge">Series · ${series.seasonCount}S</span>
        </div>
        <div class="movie-info">
          <div class="movie-title">${escapeHtml(series.title)}</div>
          <div class="movie-meta">${escapeHtml(meta)}</div>
        </div>
      </button>
    `;
  }

  function closeSeriesModal() {
    state.activeSeriesId = null;
    closeAnimatedOverlay($("seriesModal"), 180);
  }

  function renderSeriesModalSeason(series, seasonNum) {
    const seasonNums = [...series.seasons.keys()].sort((a, b) => a - b);
    const activeSeason = series.seasons.has(seasonNum) ? seasonNum : (seasonNums[0] || 1);
    state.activeSeriesSeason = activeSeason;

    $("seriesSeasonTabs").innerHTML = seasonNums.map((s) => `
      <button type="button" class="cat-btn ${s === activeSeason ? "active" : ""}" data-season-num="${s}">Season ${s}</button>
    `).join("");
    $("seriesSeasonTabs").querySelectorAll("[data-season-num]").forEach((btn) => {
      btn.addEventListener("click", () => renderSeriesModalSeason(series, Number(btn.dataset.seasonNum)));
    });

    const episodes = series.seasons.get(activeSeason) || [];
    $("seriesEpisodeList").innerHTML = episodes.map((ep) => {
      const prog = state.vodProgress?.[String(ep.id)];
      const hasResume = Boolean(prog && !prog.completed && Number(prog.positionSec || 0) >= 10);
      const epMeta = [
        ep.runtime_minutes ? `${ep.runtime_minutes} min` : "",
        hasResume ? `Resume at ${formatResumeTime(prog.positionSec)}` : ""
      ].filter(Boolean).join(" · ") || "Play Episode";
      return `
        <button type="button" class="series-episode-row" data-series-ep="${escapeHtml(ep.id)}">
          <span class="series-ep-num">S${ep._season}E${ep._episode}</span>
          <div class="series-ep-info">
            <div class="series-ep-title">${escapeHtml(ep._episodeTitle || ep.title)}</div>
            <div class="series-ep-meta">${escapeHtml(epMeta)}</div>
          </div>
          <span class="epg-card-watch-cta">${hasResume ? "▶ Resume" : "▶ Play"}</span>
        </button>
      `;
    }).join("");

    $("seriesEpisodeList").querySelectorAll("[data-series-ep]").forEach((btn) => {
      btn.addEventListener("click", () => {
        const ep = state.movies.find((m) => String(m.id) === String(btn.dataset.seriesEp));
        if (ep) playMovieRecord(ep);
      });
    });
  }

  function openSeriesModal(seriesId) {
    const catalog = groupMoviesCatalog(state.movies, state.vodProgress);
    const series = catalog.series.find((s) => s.id === seriesId);
    if (!series) return;
    state.activeSeriesId = series.id;

    const hero = $("seriesModalHero");
    const art = series.backdrop_url || series.poster_url || "";
    if (hero) hero.style.backgroundImage = art ? `url("${art.replace(/"/g, '\\"')}")` : "";
    $("seriesModalMeta").textContent = `TV SERIES · ${series.seasonCount} ${series.seasonCount === 1 ? "SEASON" : "SEASONS"} · ${series.episodeCount} EPISODES`;
    $("seriesModalTitle").textContent = series.title;
    $("seriesModalDesc").textContent = series.description || "Select a season and episode below to start watching.";
    renderSeriesModalSeason(series, 1);
    openAnimatedOverlay($("seriesModal"));
  }

  function renderMovies() {
    const catalog = groupMoviesCatalog(state.movies, state.vodProgress);
    $("moviesCountMeta").textContent = `${state.movies.length} ${state.movies.length === 1 ? "title" : "titles"}`;

    const heroEl = $("moviesHero");
    const railsEl = $("moviesRails");
    const gridEl = $("moviesGrid");
    const stripEl = $("moviesGenreStrip");

    if (!state.movies.length) {
      heroEl?.classList.add("hidden");
      if (stripEl) stripEl.innerHTML = "";
      if (railsEl) railsEl.innerHTML = `<div class="broadcast-panel welcome-sub">No movies published in GLZ Hub yet.</div>`;
      gridEl?.classList.add("hidden");
      return;
    }

    if (!catalog.allGenres.includes(state.moviesGenre)) state.moviesGenre = "ALL";
    if (stripEl) {
      stripEl.innerHTML = catalog.allGenres.map((g) => {
        const label = g === "ALL" ? "All" : (g === "SERIES" ? `TV Series (${catalog.series.length})` : g);
        return `<button type="button" class="cat-btn ${state.moviesGenre === g ? "active" : ""}" data-mgenre="${escapeHtml(g)}">${escapeHtml(label)}</button>`;
      }).join("");
      stripEl.querySelectorAll("[data-mgenre]").forEach((btn) => {
        btn.addEventListener("click", () => {
          state.moviesGenre = btn.dataset.mgenre;
          renderMovies();
        });
      });
    }

    const heroMovie = state.movies.find((m) => String(m.id) === String(state.moviesHeroId)) || catalog.featured;
    if (heroEl && heroMovie) {
      const prog = state.vodProgress?.[String(heroMovie.id)];
      const hasResume = Boolean(prog && !prog.completed && Number(prog.positionSec || 0) >= 10);
      const heroArt = heroMovie.backdrop_url || heroMovie.poster_url || "";
      const pills = [
        heroMovie.release_year ? String(heroMovie.release_year) : "",
        heroMovie.runtime_minutes ? `${heroMovie.runtime_minutes} min` : "",
        ...(heroMovie.genres || []).slice(0, 3)
      ].filter(Boolean);
      heroEl.classList.remove("hidden");
      heroEl.innerHTML = `
        ${heroArt ? `<img class="movies-hero-bg" src="${escapeHtml(heroArt)}" alt="">` : ""}
        <div class="movies-hero-scrim"></div>
        <div class="movies-hero-content">
          <div class="movies-hero-kicker">${hasResume ? "● CONTINUE WATCHING" : "★ FEATURED ON DEMAND"}</div>
          <h2 class="movies-hero-title">${escapeHtml(heroMovie.title)}</h2>
          ${pills.length ? `<div class="movies-hero-pills">${pills.map((p) => `<span class="movies-meta-pill">${escapeHtml(p)}</span>`).join("")}</div>` : ""}
          ${heroMovie.description ? `<p class="movies-hero-desc">${escapeHtml(heroMovie.description)}</p>` : ""}
          <div class="movies-hero-actions">
            <button id="moviesHeroPlayBtn" class="btn-primary" style="width:auto;padding:10px 22px;" type="button">
              ${hasResume ? `▶ Resume (${escapeHtml(formatResumeTime(prog.positionSec))})` : "▶ Play Movie"}
            </button>
            ${hasResume ? `<button id="moviesHeroRestartBtn" class="btn-secondary" type="button">↺ Restart</button>` : ""}
          </div>
        </div>
      `;
      $("moviesHeroPlayBtn")?.addEventListener("click", () => playMovieRecord(heroMovie));
      $("moviesHeroRestartBtn")?.addEventListener("click", () => playMovieRecord(heroMovie, { restart: true }));
    } else {
      heroEl?.classList.add("hidden");
    }

    if (state.moviesGenre === "ALL") {
      gridEl?.classList.add("hidden");
      railsEl?.classList.remove("hidden");
      const rails = [];
      if (catalog.continueWatching.length) {
        rails.push({ title: "Continue Watching", meta: `${catalog.continueWatching.length} In Progress`, html: catalog.continueWatching.map(renderMovieCard).join("") });
      }
      if (catalog.series.length) {
        rails.push({ title: "TV Series", meta: `${catalog.series.length} ${catalog.series.length === 1 ? "Show" : "Shows"}`, html: catalog.series.map(renderSeriesCard).join("") });
      }
      if (catalog.recentlyAdded.length) {
        rails.push({ title: "Recently Added", meta: `${catalog.recentlyAdded.length} Movies`, html: catalog.recentlyAdded.map(renderMovieCard).join("") });
      }
      for (const rail of catalog.genreRails) {
        rails.push({ title: rail.genre, meta: `${rail.items.length} ${rail.items.length === 1 ? "Title" : "Titles"}`, html: rail.items.map(renderMovieCard).join("") });
      }
      if (!rails.length) {
        rails.push({ title: "On Demand Library", meta: `${state.movies.length} Titles`, html: state.movies.map(renderMovieCard).join("") });
      }
      railsEl.innerHTML = rails.map((r) => `
        <div class="movies-rail">
          <div class="section-header">
            <span class="section-title">${escapeHtml(r.title)}</span>
            <span class="section-meta">${escapeHtml(r.meta)}</span>
          </div>
          <div class="movies-rail-row">${r.html}</div>
        </div>
      `).join("");
      bindMovieClicks(railsEl);
    } else if (state.moviesGenre === "SERIES") {
      railsEl?.classList.add("hidden");
      gridEl?.classList.remove("hidden");
      gridEl.innerHTML = catalog.series.map(renderSeriesCard).join("");
      bindMovieClicks(gridEl);
    } else {
      railsEl?.classList.add("hidden");
      gridEl?.classList.remove("hidden");
      const filtered = catalog.standalone.filter((m) => (m.genres || []).some((g) => String(g).toLowerCase() === state.moviesGenre.toLowerCase()));
      gridEl.innerHTML = filtered.length
        ? filtered.map(renderMovieCard).join("")
        : `<div class="broadcast-panel welcome-sub">No titles found in ${escapeHtml(state.moviesGenre)}.</div>`;
      if (filtered.length) bindMovieClicks(gridEl);
    }
  }

  function renderRadio() {
    $("radioCountMeta").textContent = `${state.stations.length} ${state.stations.length === 1 ? "station" : "stations"}`;
    if (!state.stations.length) {
      $("radioGrid").innerHTML = `<div class="broadcast-panel welcome-sub">No radio stations configured in GLZ Hub.</div>`;
      return;
    }
    $("radioGrid").innerHTML = state.stations.map((st) => {
      const active = state.radioStation?.id === st.id && state.radioPlaying;
      return `
        <button type="button" class="radio-card ${active ? "playing" : ""}" data-radio-id="${escapeHtml(st.id)}">
          ${st.logo_url ? `<img class="channel-tile-logo" src="${escapeHtml(st.logo_url)}" alt="" onerror="this.style.display='none'">` : `<div class="channel-tile-logo fallback">FM</div>`}
          <div class="channel-tile-body">
            <div class="channel-tile-name">${escapeHtml(st.name)}</div>
            <div class="channel-tile-group">${escapeHtml(st.genre || "Live Radio")}</div>
          </div>
          ${active ? `<div class="eq-bars"><span></span><span></span><span></span></div>` : ""}
        </button>
      `;
    }).join("");
    $("radioGrid").querySelectorAll("[data-radio-id]").forEach((btn) => {
      btn.addEventListener("click", () => {
        const st = state.stations.find((s) => String(s.id) === String(btn.dataset.radioId));
        if (st) playRadio(st);
      });
    });
  }

  function playRadio(station) {
    const audio = $("radioAudio");
    stopPipVideo();
    if (state.liveStreamActive) stopLiveStream();
    state.radioStation = station;
    state.currentActivity = `Radio: ${station.name}`;
    audio.src = buildStreamPlaybackUrl(station.stream_url, state.sessionToken);
    audio.play().then(() => {
      state.radioPlaying = true;
      updateRadioDock();
      renderRadio();
      // iOS / Browser Lock-Screen Media Session API
      if ("mediaSession" in navigator) {
        navigator.mediaSession.metadata = new MediaMetadata({
          title: station.name,
          artist: station.genre || "GLZ Radio",
          album: "GLZ TV",
          artwork: station.logo_url ? [{ src: station.logo_url, sizes: "512x512", type: "image/png" }] : []
        });
        navigator.mediaSession.setActionHandler("play", () => { audio.play(); state.radioPlaying = true; updateRadioDock(); });
        navigator.mediaSession.setActionHandler("pause", () => { audio.pause(); state.radioPlaying = false; updateRadioDock(); });
      }
    }).catch(() => showToast("Unable to play radio stream"));
  }

  function updateRadioDock() {
    const dock = $("radioDock");
    if (!state.radioStation) { dock.classList.add("hidden"); return; }
    dock.classList.remove("hidden");
    $("radioDockName").textContent = state.radioStation.name;
    $("radioDockGenre").textContent = state.radioPlaying ? (state.radioStation.genre || "Playing Live") : "Paused";
    $("radioDockToggle").textContent = state.radioPlaying ? "Pause" : "Resume";
  }

  function syncLivePlayerPresentation() {
    const overlay = $("playerOverlay");
    if (!overlay) return;
    const mode = resolveLivePresentation({
      playerOpen: state.playerOpen,
      liveStreamActive: state.liveStreamActive,
      activeTab: state.activeTab
    });

    document.body.classList.toggle("live-backdrop-active", mode === "backdrop");
    overlay.classList.toggle("is-backdrop", mode === "backdrop");
    overlay.classList.toggle("is-pip", mode === "pip");

    if (mode === "fullscreen") {
      clearTimeout(overlay._closeTimer);
      overlay._closing = false;
      overlay.classList.remove("hidden");
      overlay.classList.add("is-open");
    } else if (mode === "backdrop" || mode === "pip") {
      clearTimeout(overlay._closeTimer);
      overlay._closing = false;
      overlay.classList.remove("hidden", "is-open");
      const ch = state.paneAChannel;
      if (ch) {
        const prog = getCurrentProgram(ch);
        if ($("miniPipTitle")) $("miniPipTitle").textContent = `CH ${ch.channelNum} · ${ch.title}`;
        if ($("miniPipSub")) $("miniPipSub").textContent = prog ? prog.title : "Tap to return to fullscreen";
        const vA = $("playerVideoA");
        if ($("miniPipMuteBtn") && vA) $("miniPipMuteBtn").textContent = vA.muted ? "🔇" : "🔊";
      }
    } else {
      overlay.classList.remove("is-open", "is-backdrop", "is-pip");
      overlay.classList.add("hidden");
    }

    const retBtn = $("epgReturnLiveBtn");
    if (retBtn) {
      const showReturn = Boolean(state.liveStreamActive && state.paneAChannel && !state.paneAChannel.isMovie && !state.playerOpen);
      retBtn.classList.toggle("hidden", !showReturn);
      if (showReturn) retBtn.textContent = `● Return to ${state.paneAChannel.title}`;
    }
  }

  function stopLiveStream() {
    clearInterval(state.vodSaveTimer);
    state.vodSaveTimer = null;
    stopPlayerVideos();
    state.playerOpen = false;
    state.liveStreamActive = false;
    state.multiView = false;
    state.drawerMode = null;
    forceHideOverlay($("quickDrawer"));
    syncLivePlayerPresentation();
    if (state.activeTab === "home") {
      if (state.ambientHeroOnly) setAmbientHeroLoop();
      else if (state.pipChannel) setPipChannel(state.pipChannel, true);
    }
    renderCurrentView();
  }

  function renderCurrentView() {
    if (state.activeTab === "home") renderHome();
    else if (state.activeTab === "guide") renderGuide();
    else if (state.activeTab === "sports") renderSports();
    else if (state.activeTab === "movies") renderMovies();
    else if (state.activeTab === "radio") renderRadio();
    else if (state.activeTab === "weather") updateWeatherUI();
  }

  const TAB_ORDER = ["home", "guide", "sports", "movies", "radio", "weather"];

  function switchTab(tab) {
    const prevIdx = TAB_ORDER.indexOf(state.activeTab);
    const nextIdx = TAB_ORDER.indexOf(tab);
    const dirClass = nextIdx >= 0 && prevIdx >= 0 && nextIdx !== prevIdx
      ? (nextIdx > prevIdx ? "view-enter-right" : "view-enter-left")
      : "";

    state.activeTab = tab;
    state.lastTabIndex = nextIdx >= 0 ? nextIdx : 0;
    state.currentActivity = state.liveStreamActive && state.paneAChannel
      ? `Watching ${state.paneAChannel.title}`
      : `Browsing ${tab.toUpperCase()}`;
    document.querySelectorAll(".nav-tab, .mobile-tab-btn").forEach((b) => b.classList.toggle("active", b.dataset.tab === tab));
    $("tvStage")?.classList.toggle("guide-active", tab === "guide");
    document.querySelectorAll(".view-section").forEach((s) => {
      const isTarget = s.id === `view-${tab}`;
      s.classList.toggle("hidden", !isTarget);
      s.classList.remove("view-enter-right", "view-enter-left");
      if (isTarget && dirClass) {
        void s.offsetWidth;
        s.classList.add(dirClass);
      }
    });
    $("topWeather").classList.toggle("active", tab === "weather");
    syncLiveTab();
    requestAnimationFrame(updateNavIndicator);
    if (state.liveStreamActive) {
      stopPipVideo();
      syncLivePlayerPresentation();
    } else if (tab === "home" && !state.playerOpen) {
      if (state.ambientHeroOnly) setAmbientHeroLoop();
      else if (state.pipChannel) setPipChannel(state.pipChannel, true);
    } else if (tab !== "home") {
      stopPipVideo();
    }
    renderCurrentView();
  }

  function toggleFavorite(key) {
    const canon = channelFavKey(key);
    const ch = state.channels.find((c) => c.key === key || canonicalChannelKey(c) === canon);
    const already = ch ? isChannelFavorite(ch) : state.favorites.has(canon);
    if (already) {
      state.favorites.delete(canon);
      if (ch) state.favorites.delete(ch.key);
      state.favorites.delete(key);
    } else if (canon) {
      state.favorites.add(canon);
    }
    saveFavorites();
    pushCloudSyncState({ favorites: [...state.favorites], favoritesMode: "replace" });
    updateOsdMeta();
  }

  // ── Fullscreen Player & 2-Screen Multi-View (Continuous Live Playback) ────
  function openPlayer(primary, secondary = null) {
    if (!primary) return;
    if (primary.isMovie) { openPlayerNow(primary, secondary); return; }
    const allowMv = state.viewer?.allow_multiview !== false && Number(state.viewer?.max_streams || 1) >= 2;
    const needed = 1 + (secondary && allowMv ? 1 : 0);
    ensureLiveSlots(needed).then((allowed) => {
      if (allowed <= 0) return;
      openPlayerNow(primary, allowed >= 2 ? secondary : null);
      if (secondary && allowed < 2) showToast("Multi-view is unavailable right now.");
      syncStreamLease();
    });
  }

  function openPlayerNow(primary, secondary = null) {
    if (!primary) return;
    if (state.playerOpen && state.paneAChannel?.isMovie) saveCurrentVodProgress(true);
    clearInterval(state.vodSaveTimer);
    state.vodSaveTimer = null;

    if (isOverlayOpen($("epgDetailSheet"))) closeEpgDetailSheet();
    stopPipVideo();
    if (state.radioPlaying) { $("radioAudio").pause(); state.radioPlaying = false; updateRadioDock(); }

    const allowMv = state.viewer?.allow_multiview !== false && Number(state.viewer?.max_streams || 1) >= 2;
    const useMv = Boolean(secondary) && allowMv;
    const vA = $("playerVideoA");
    const sameLiveStreamAlreadyPlaying = Boolean(
      !primary.isMovie &&
      state.liveStreamActive &&
      state.paneAChannel?.key === primary.key &&
      state.paneAChannel?.media_url === primary.media_url &&
      vA &&
      (state.hlsA || vA.currentSrc) &&
      !vA.ended
    );

    if (primary.isMovie && state.liveStreamActive) {
      stopPlayerVideos();
      state.liveStreamActive = false;
    }

    state.playerOpen = true;
    state.liveStreamActive = !primary.isMovie;
    state.paneAChannel = primary;
    state.multiView = useMv;
    state.paneBChannel = useMv ? secondary : null;
    state.focusedPane = "A";
    state.currentActivity = `Watching ${primary.title}`;
    if (!primary.isMovie) pushRecent(primary.key);

    syncLivePlayerPresentation();
    applyMultiViewLayout();

    vA.muted = false;
    if (!sameLiveStreamAlreadyPlaying) {
      state.hlsA = attachStream(vA, primary.media_url, state.hlsA, syncCaptions);
    } else if (vA.paused) {
      vA.play().catch(() => {});
    }
    // Show AirPlay button on Safari/iOS when supported
    $("osdAirPlayBtn").classList.toggle("hidden", typeof vA.webkitShowPlaybackTargetPicker !== "function");

    // VOD Resume: auto-seek to saved cloud/local position if >= 10s
    if (primary.isMovie) {
      const movieId = String(primary.movieId || primary.key || "").replace(/^movie:/, "").trim();
      const saved = movieId && !primary._restartFromZero ? state.vodProgress?.[movieId] : null;
      const resumeSec = saved && !saved.completed ? Number(saved.positionSec || 0) : 0;
      if (resumeSec >= 10) {
        let seeked = false;
        const doSeek = () => {
          if (seeked || !state.playerOpen || state.paneAChannel?.key !== primary.key) return;
          seeked = true;
          try {
            if (!Number.isFinite(vA.duration) || resumeSec < vA.duration - 15) {
              vA.currentTime = resumeSec;
              showToast(`Resuming at ${formatResumeTime(resumeSec)}`);
            }
          } catch {}
        };
        vA.addEventListener("loadedmetadata", doSeek, { once: true });
        vA.addEventListener("canplay", doSeek, { once: true });
      }
      state.vodSaveTimer = setInterval(() => saveCurrentVodProgress(true), 12_000);
    }

    if (useMv && secondary) {
      const vB = $("playerVideoB");
      vB.muted = true;
      state.hlsB = attachStream(vB, secondary.media_url, state.hlsB);
    } else if (state.hlsB) {
      state.hlsB.destroy();
      state.hlsB = null;
      const vB = $("playerVideoB");
      if (vB) { vB.pause(); vB.removeAttribute("src"); vB.load(); }
    }

    updateOsdMeta();
    showOsd();
    ensureTickerRunning();
  }

  function closePlayer({ targetTab = null, forceStop = false } = {}) {
    const wasMovie = Boolean(state.paneAChannel?.isMovie);
    if (wasMovie) saveCurrentVodProgress(true);
    clearInterval(state.vodSaveTimer);
    state.vodSaveTimer = null;

    state.playerOpen = false;
    state.multiView = false;
    state.drawerMode = null;
    forceHideOverlay($("quickDrawer"));
    dismissSurfer();
    if (document.fullscreenElement) document.exitFullscreen().catch(() => {});

    // Tear down Pane B if multi-view was active
    if (state.hlsB) {
      state.hlsB.destroy();
      state.hlsB = null;
    }
    const vB = $("playerVideoB");
    if (vB) { vB.pause(); vB.removeAttribute("src"); vB.load(); }

    if (wasMovie || forceStop || !state.paneAChannel) {
      stopPlayerVideos();
      state.liveStreamActive = false;
      state.currentActivity = `Browsing ${state.activeTab.toUpperCase()}`;
      syncLivePlayerPresentation();
      if (targetTab) {
        switchTab(targetTab);
        return;
      }
      if (state.activeTab === "home") {
        if (state.ambientHeroOnly) setAmbientHeroLoop();
        else if (state.pipChannel) setPipChannel(state.pipChannel, true);
      }
      renderCurrentView();
      return;
    }

    // Live TV: NEVER kill the stream — dock seamlessly into Guide translucent backdrop or corner PiP!
    state.liveStreamActive = true;
    state.pipChannel = state.paneAChannel;
    if (targetTab && targetTab !== state.activeTab) {
      switchTab(targetTab);
    } else {
      syncLivePlayerPresentation();
      renderCurrentView();
    }
  }

  function applyMultiViewLayout() {
    $("playerStage").classList.toggle("multiview", state.multiView);
    $("paneB").classList.toggle("hidden", !state.multiView);
    $("paneBadgeA").classList.toggle("hidden", !state.multiView);
    $("osdSwapPaneBBtn").classList.toggle("hidden", !state.multiView);
    $("osdMultiViewBtn").textContent = state.multiView ? "Exit Multi-View" : "Multi-View";
    updatePaneFocus();
  }

  function updatePaneFocus() {
    const isA = state.focusedPane === "A";
    $("paneA").classList.toggle("audio-focused", isA);
    $("paneB").classList.toggle("audio-focused", !isA);
    $("paneEqA").classList.toggle("hidden", !isA);
    $("paneEqB").classList.toggle("hidden", isA);
    $("playerVideoA").muted = !isA;
    $("playerVideoB").muted = isA;
    $("paneLabelA").textContent = state.paneAChannel ? `CH ${state.paneAChannel.channelNum} · ${state.paneAChannel.title}` : "Pane A";
    $("paneLabelB").textContent = state.paneBChannel ? `CH ${state.paneBChannel.channelNum} · ${state.paneBChannel.title}` : "Click to Pick Channel";
  }

  function updateOsdMeta() {
    const ch = state.focusedPane === "B" && state.paneBChannel ? state.paneBChannel : state.paneAChannel;
    if (!ch) return;
    $("osdChNum").textContent = ch.isMovie ? "Movie" : String(ch.channelNum || "Live");
    $("osdTitle").textContent = ch.title || "GLZ TV";
    const prog = ch.isMovie ? null : getCurrentProgram(ch);
    $("osdProg").textContent = prog ? prog.title : (ch.isMovie ? "Movie" : "Live now");
    if (prog && prog.start && prog.stop && prog.stop > prog.start) {
      const nowMs = Date.now();
      const pct = Math.max(0, Math.min(100, Math.round(((nowMs - prog.start) / (prog.stop - prog.start)) * 100)));
      const minsLeft = Math.max(0, Math.floor((prog.stop - nowMs) / 60000));
      const leftText = minsLeft >= 60 ? `${Math.floor(minsLeft / 60)}h ${minsLeft % 60}m left` : `${minsLeft}m left`;
      const next = getChannelPrograms(ch).find((p) => p.start >= prog.stop);
      $("osdGroup").innerHTML = `<span>${escapeHtml(`${formatSlotTime(prog.start)} to ${formatSlotTime(prog.stop)}`)}</span>${next ? `<span>Next: ${escapeHtml(next.title)}</span>` : ""}`;
      if ($("osdProgFill")) $("osdProgFill").style.width = `${pct}%`;
      if ($("osdTimeLeft")) $("osdTimeLeft").textContent = leftText;
    } else {
      $("osdGroup").textContent = ch.group || (ch.isMovie ? "On demand" : "Live");
      if ($("osdProgFill")) $("osdProgFill").style.width = "0%";
      if ($("osdTimeLeft")) $("osdTimeLeft").textContent = "";
    }
    const logo = $("osdLogo");
    if (ch.logo) { logo.src = ch.logo; logo.classList.remove("hidden"); }
    else logo.classList.add("hidden");

    const v = state.focusedPane === "B" ? $("playerVideoB") : $("playerVideoA");
    $("osdPlayPauseBtn").textContent = v.paused ? "Play" : "Pause";
    $("osdRestartBtn")?.classList.toggle("hidden", !ch.isMovie);
    $("osdMuteBtn").textContent = v.muted ? "Unmute" : "Mute";
    $("osdFavBtn").textContent = isChannelFavorite(ch) ? "★ Favorited" : "☆ Favorite";
    $("osdFavBtn").classList.toggle("hidden", Boolean(ch.isMovie));
  }

  function syncCaptions(hls) {
    const sel = $("osdCaptionSelect");
    const tracks = [];
    if (hls?.subtitleTracks?.length) {
      hls.subtitleTracks.forEach((t, i) => tracks.push({ val: `hls:${i}`, label: t.name || t.lang || `Track ${i + 1}` }));
    }
    Array.from($("playerVideoA").textTracks || []).forEach((t, i) => {
      if (t.kind === "captions" || t.kind === "subtitles") {
        tracks.push({ val: `native:${i}`, label: t.label || t.language || `CC ${i + 1}` });
      }
    });
    sel.innerHTML = `<option value="off">Off</option>` + tracks.map((t) => `<option value="${escapeHtml(t.val)}">${escapeHtml(t.label)}</option>`).join("");
  }

  // 1.52.1.40: the OSD strip shows 6 primary cells + More; More opens a second row above the banner.
  function setOsdMoreOpen(open) {
    const row = $("osdMoreRow");
    if (!row) return;
    row.classList.toggle("hidden", !open);
    const btn = $("osdMoreBtn");
    if (btn) {
      btn.setAttribute("aria-expanded", open ? "true" : "false");
      btn.textContent = open ? "Close" : "More";
      btn.classList.toggle("active", open);
    }
  }

  function showOsd() {
    $("playerOsd").classList.remove("osd-hidden");
    clearTimeout(state.osdTimer);
    if (!state.drawerMode) {
      state.osdTimer = setTimeout(() => {
        if (state.playerOpen && !state.drawerMode && $("osdMoreRow").classList.contains("hidden")) $("playerOsd").classList.add("osd-hidden");
      }, 6000);
    }
  }

  function surfChannel(delta) {
    if (!state.channels.length) return;
    const current = state.playerOpen ? state.paneAChannel : state.pipChannel;
    const idx = Math.max(0, state.channels.findIndex((c) => c.key === current?.key));
    const next = state.channels[(idx + delta + state.channels.length) % state.channels.length];
    if (state.playerOpen) {
      state.paneAChannel = next;
      state.currentActivity = `Watching ${next.title}`;
      pushRecent(next.key);
      state.hlsA = attachStream($("playerVideoA"), next.media_url, state.hlsA, syncCaptions);
      updateOsdMeta();
      updatePaneFocus();
      showOsd();
    } else {
      setPipChannel(next, true);
    }
  }

  // ── 9-Second Start-on-Current Channel Surfer ───────────────────────────────
  function dismissSurfer() {
    clearTimeout(state.surferTimer);
    state.surferIndex = -1;
    $("channelSurferBanner")?.classList.add("hidden");
  }

  function renderSurferBanner() {
    const total = state.channels.length;
    if (!total || state.surferIndex < 0) return;
    const prevIdx = stepSurferIndex(state.surferIndex, -1, total);
    const nextIdx = stepSurferIndex(state.surferIndex, 1, total);
    const prevCh = state.channels[prevIdx];
    const curCh = state.channels[state.surferIndex];
    const nextCh = state.channels[nextIdx];
    if (!curCh) return;

    $("surferPrevName").textContent = prevCh ? `CH ${prevCh.channelNum} · ${prevCh.title}` : "--";
    $("surferNextName").textContent = nextCh ? `CH ${nextCh.channelNum} · ${nextCh.title}` : "--";
    $("surferNum").textContent = `${curCh.channelNum}  ${curCh.group || "Live"}`;
    $("surferName").textContent = curCh.title;
    const prog = getCurrentProgram(curCh);
    $("surferProg").textContent = prog
      ? `${prog.title} (${formatSlotTime(prog.start)} – ${formatSlotTime(prog.stop)})`
      : "Live HD Broadcast";
    const logo = $("surferLogo");
    if (curCh.logo) { logo.src = curCh.logo; logo.classList.remove("hidden"); }
    else logo.classList.add("hidden");

    const banner = $("channelSurferBanner");
    banner.classList.remove("hidden");

    // Reset 9.0s dwell countdown bar
    const fill = $("surferDwellFill");
    if (fill) {
      fill.style.transition = "none";
      fill.style.transform = "scaleX(1)";
      void fill.offsetWidth;
      fill.style.transition = "transform 9s linear";
      fill.style.transform = "scaleX(0)";
    }
    clearTimeout(state.surferTimer);
    state.surferTimer = setTimeout(dismissSurfer, 9000);
  }

  function openOrStepSurfer(delta = 0) {
    if (!state.playerOpen || !state.channels.length) return;
    if (state.drawerMode) closeQuickDrawer();
    $("playerOsd").classList.add("osd-hidden");
    setOsdMoreOpen(false);
    const isAlreadyOpen = state.surferIndex >= 0 && !$("channelSurferBanner").classList.contains("hidden");
    if (!isAlreadyOpen) {
      // Start-on-current channel (9s dwell parity with Android TV & Roku)
      const curIdx = state.channels.findIndex((c) => c.key === state.paneAChannel?.key);
      state.surferIndex = curIdx >= 0 ? curIdx : 0;
    } else if (delta !== 0) {
      state.surferIndex = stepSurferIndex(state.surferIndex, delta, state.channels.length);
    }
    renderSurferBanner();
  }

  function commitSurfer() {
    if (state.surferIndex < 0) return;
    const ch = state.channels[state.surferIndex];
    dismissSurfer();
    if (!ch) return;
    if (ch.key !== state.paneAChannel?.key) {
      state.paneAChannel = ch;
      state.currentActivity = `Watching ${ch.title}`;
      pushRecent(ch.key);
      state.hlsA = attachStream($("playerVideoA"), ch.media_url, state.hlsA, syncCaptions);
      updateOsdMeta();
      updatePaneFocus();
    }
    showOsd();
  }

  // ── DirecTV HD Slide-Out Channel Panel ─────────────────────────────────────
  function renderDrawerChannels(mode) {
    const groups = [...new Set(state.channels.map((c) => c.group || "TV"))];
    const cats = [
      { id: "ALL", label: `All (${state.channels.length})` },
      { id: "FAVORITES", label: `★ (${state.favorites.size})` },
      ...groups.map((g) => ({ id: g, label: g }))
    ];
    const activeCat = state.drawerCategory || "ALL";
    $("drawerCats").innerHTML = cats.map((c) => `
      <button type="button" class="cat-btn ${activeCat === c.id ? "active" : ""}" data-dcat="${escapeHtml(c.id)}">
        ${escapeHtml(c.label)}
      </button>
    `).join("");
    $("drawerCats").querySelectorAll("[data-dcat]").forEach((b) => {
      b.addEventListener("click", () => {
        state.drawerCategory = b.dataset.dcat;
        renderDrawerChannels(mode);
      });
    });

    const filtered = filterGuideChannels(state.channels, {
      category: activeCat,
      favorites: state.favorites
    });

    $("drawerList").innerHTML = filtered.map((ch) => {
      const prog = getCurrentProgram(ch);
      const isCur = ch.key === state.paneAChannel?.key;
      return `
        <button type="button" class="channel-tile ${isCur ? "active" : ""}" data-drawer-key="${escapeHtml(ch.key)}">
          ${channelLogoHtml(ch)}
          <div class="channel-tile-body">
            <div class="channel-tile-num">CH ${escapeHtml(ch.channelNum)} ${state.favorites.has(ch.key) ? "★" : ""}</div>
            <div class="channel-tile-name">${escapeHtml(ch.title)}</div>
            <div class="drawer-ch-prog">${escapeHtml(prog ? prog.title : (ch.group || "Live HD"))}</div>
            ${prog ? `<div class="prog-hairline"><div class="prog-hairline-fill" style="width:${prog.pct}%"></div></div>` : ""}
          </div>
        </button>
      `;
    }).join("");

    $("drawerList").querySelectorAll("[data-drawer-key]").forEach((btn) => {
      btn.addEventListener("click", () => {
        const ch = state.channels.find((c) => c.key === btn.dataset.drawerKey);
        if (!ch) return;
        if (mode === "paneB") {
          state.multiView = true;
          state.paneBChannel = ch;
          applyMultiViewLayout();
          state.hlsB = attachStream($("playerVideoB"), ch.media_url, state.hlsB);
          updatePaneFocus();
        } else {
          state.paneAChannel = ch;
          state.currentActivity = `Watching ${ch.title}`;
          pushRecent(ch.key);
          state.hlsA = attachStream($("playerVideoA"), ch.media_url, state.hlsA, syncCaptions);
          updateOsdMeta();
          updatePaneFocus();
        }
        closeQuickDrawer();
      });
    });
  }

  function openQuickDrawer(mode) {
    dismissSurfer();
    state.drawerMode = mode;
    state.drawerCategory = state.drawerCategory || "ALL";
    $("drawerTitle").textContent = mode === "paneB" ? "Select 2nd Channel" : "Channels";
    openAnimatedOverlay($("quickDrawer"));
    renderDrawerChannels(mode);
    // Focus active channel for immediate D-pad / Xbox scrolling (without triggering Xbox Edge cursor exit)
    setTimeout(() => {
      const activeBtn = $("drawerList").querySelector(".channel-tile.active") || $("drawerList").querySelector(".channel-tile");
      if (activeBtn) {
        document.querySelectorAll(".tv-focused").forEach((n) => n.classList.remove("tv-focused"));
        activeBtn.classList.add("tv-focused");
        state.tvFocusEl = activeBtn;
        activeBtn.scrollIntoView({ block: "nearest", inline: "nearest" });
        if (!/Xbox/i.test(navigator.userAgent || "")) activeBtn.focus();
      }
    }, 30);
    showOsd();
  }

  function closeQuickDrawer() {
    state.drawerMode = null;
    closeAnimatedOverlay($("quickDrawer"), 240);
    showOsd();
  }

  function cycleSleepTimer() {
    const presets = [0, 15, 30, 60, 90];
    const next = presets[(presets.indexOf(state.sleepMinutes) + 1) % presets.length];
    state.sleepMinutes = next;
    clearTimeout(state.sleepTimerId);
    $("osdSleepBtn").textContent = next ? `Sleep: ${next}m` : "Sleep: Off";
    if (next > 0) {
      showToast(`Sleep timer set for ${next} min`);
      state.sleepTimerId = setTimeout(() => {
        closePlayer();
        showToast("Sleep timer ended playback");
      }, next * 60_000);
    } else {
      showToast("Sleep timer off");
    }
  }

  async function runConnectionSpeedTest() {
    const box = $("speedTestResult");
    box.classList.remove("hidden");
    box.textContent = "Testing connection speed…";
    try {
      const t0 = performance.now();
      const res = await fetch("https://speed.cloudflare.com/__down?bytes=2000000", { cache: "no-store" });
      const buf = await res.arrayBuffer();
      const sec = Math.max(0.05, (performance.now() - t0) / 1000);
      const mbps = ((buf.byteLength * 8) / sec / 1_000_000).toFixed(1);
      const grade = Number(mbps) >= 25 ? "4K / Multi-View Ready" : Number(mbps) >= 10 ? "1080p HD Ready" : "SD Stream Recommended";
      box.textContent = `${mbps} Mbps · ${grade}`;
    } catch {
      box.textContent = "Speed test unavailable on this network.";
    }
  }

  // ── ESPN BottomLine Live Ticker ────────────────────────────────────────────
  function currentTickerSlides(cycle = 0) {
    const trafficFresh = !(state.trafficUpdatedAtMs > 0 && Date.now() - state.trafficUpdatedAtMs > 30 * 60_000);
    return buildTickerSlides({
      games: state.games,
      weather: state.weather,
      trafficIncidents: trafficFresh ? state.trafficIncidents : [],
      headlines: state.headlines,
      flights: state.flights,
      options: state.prefs,
      cycle,
      includePuertoRico: lineupHasPuertoRico(state.channels)
    });
  }

  /** Text with route numbers (I-4, US-27, SR-482, CR-557) drawn as shields in line. */
  function inlineShieldsHtml(text, stateCode = "", scale = 0.9) {
    const re = /\b(?:I-\d{1,3}|(?:US|SR|CR)[ -]\d{1,4})\b/g;
    let out = "";
    let last = 0;
    text = String(text || "");
    for (const m of text.matchAll(re)) {
      out += escapeHtml(text.slice(last, m.index));
      const shield = parseRoadShield(m[0].replace(" ", "-"), stateCode);
      out += shield ? shieldHtml(shield, scale) : escapeHtml(m[0]);
      last = m.index + m[0].length;
    }
    return out + escapeHtml(String(text || "").slice(last));
  }

  function shieldHtml(shield, scale = 1.35) {
    if (!shield) return "";
    if (shield.kind === "green") return `<span class="tk-green-sign">${escapeHtml(shield.label)}</span>`;
    const [l, r, t, b] = shield.pad;
    const box = `left:${(l / shield.w) * 100}%;right:${(r / shield.w) * 100}%;top:${(t / shield.h) * 100}%;bottom:${(b / shield.h) * 100}%;color:${shield.color}`;
    const art = shield.src
      ? `<img src="${shield.src}" alt="" draggable="false">`
      : `<span class="tk-shield-shape ${escapeHtml(shield.shape || "rounded")}"></span>`;
    const digits = String(shield.num).length;
    // Fit the number to the sign's text box (narrow signs with 3+ digits get smaller type).
    const boxW = (shield.w - l - r) * scale;
    const boxH = (shield.h - t - b) * scale;
    const fontPx = Math.min(boxH * 1.05, (boxW / Math.max(1, digits)) * 1.75).toFixed(1);
    return `<span class="tk-shield tk-shield-${escapeHtml(shield.kind)}" style="width:${(shield.w * scale).toFixed(1)}px;height:${(shield.h * scale).toFixed(1)}px" title="${escapeHtml(shield.num)}">${art}<span class="tk-shield-num" style="${box};font-size:${fontPx}px">${escapeHtml(shield.num)}</span></span>`;
  }


  function tickerBodyHtml(slide) {
    const sep = `<span class="tk-sep"></span>`;
    switch (slide.type) {
      case "brand":
        return `<span class="tk-intro"><img src="/assets/glztv_logo_horizontal.png" alt="GLZ TV"><span class="tk-live-text">LIVE</span></span>`;
      case "news":
        return `<span class="tk-text">${escapeHtml(slide.headline.title)}</span>`;
      case "weather_now": {
        const w = slide.weather;
        const parts = [];
        if (Array.isArray(w.alerts) && w.alerts.length) parts.push(tkBadge(w.alerts[0].toUpperCase(), "major"));
        parts.push(`${weatherIconSvg(w.code)}<span class="tk-wx-big">${w.temp}°</span><span class="tk-strong">${escapeHtml(weatherCondition(w.code))}</span>`);
        // Wind only when it matters; the Weather screen has the rest.
        parts.push(Number(w.windMph) >= 20
          ? `<span class="tk-muted">Wind ${Number(w.windMph)} mph</span>`
          : `<span class="tk-muted">Feels ${w.feelsLike}°</span>`);
        return parts.join(sep);
      }
      case "weather_week":
        return slide.days.map((d) =>
          `<span class="tk-day"><span class="tk-day-name">${escapeHtml(fullDayName(d).slice(0, 3))}</span>${weatherIconSvg(d.code)}<span class="tk-strong">${d.high}°</span><span class="tk-muted">${d.low}°</span>` +
          (Number(d.precip) >= 40 ? `<span class="tk-rain">${Number(d.precip)}%</span>` : "") + `</span>`).join("");
      case "traffic": {
        const inc = slide.incident;
        const code = slide.stateCode || "";
        const text = (value) => `<span class="tk-text tk-inline-shields">${inlineShieldsHtml(value, code)}</span>`;
        if (slide.travel) {
          const level = inc.delayMinutes >= 10 ? "major" : inc.delayMinutes >= 4 ? "moderate" : "clear";
          return `${text(inc.route || inc.summary)}${sep}<span class="tk-travel tk-travel-${level}">${Number(inc.minutes)} MIN</span>` +
            (inc.delayMinutes > 0 ? tkBadge(`+${Number(inc.delayMinutes)} MIN`, inc.delayMinutes >= 10 ? "major" : "moderate") : "");
        }
        if (inc.severity === "CLEAR") return `${tkBadge("CLEAR", "okfill")}<span class="tk-muted">No active incidents</span>`;
        // The ribbon already shows the road, so drop a leading severity/road from the summary.
        let summary = String(inc.summary || "").trim().replace(/^(?:Major|Moderate|Minor)\s+/i, "");
        if (inc.road && inc.road !== "LOCAL ROADS") {
          const esc = inc.road.replace(/[.*+?^${}()|[\]\\]/g, "\\$&").replace(/-/g, "[ -]?");
          summary = summary.replace(new RegExp(`^${esc}\\b\\s*`, "i"), "");
        }
        const place = inc.at && inc.toPlace ? `${inc.at} → ${inc.toPlace}` : inc.at ? `at ${inc.at}` : "";
        const event = String(inc.event || "").trim();
        let detail = place ? [inc.direction, place].filter(Boolean).join(" ") : summary.trim() || String(inc.summary || "").trim();
        // What happened is one badge; it isn't repeated in the text.
        const what = event && event.length <= 18 ? event : slide.fourth?.label || "";
        if (event && event !== what) detail = place ? `${event}: ${detail}` : event;
        if (detail.toLowerCase() === what.toLowerCase()) detail = "";
        // Phones have no room for the city on the ribbon.
        const area = slide.third && inc.area && !detail.toLowerCase().includes(String(inc.area).toLowerCase()) ? String(inc.area) : "";
        return [
          what ? tkBadge(what.toUpperCase(), slide.fourth?.tone || "minor") : "",
          detail ? text(detail) : "",
          area ? `<span class="tk-muted tk-phone-only">${escapeHtml(area)}</span>` : "",
          inc.delayMinutes > 0 ? tkBadge(`+${Number(inc.delayMinutes)} MIN`, "moderate") : "",
          inc.mph > 0 ? `<span class="tk-unit">${Number(inc.mph)} MPH</span>` : ""
        ].filter(Boolean).join("");
      }
      case "game": {
        const g = slide.game;
        if (g.isRace) return `<span class="tk-text">${escapeHtml(g.name || "Formula 1")}</span><span class="tk-muted">${escapeHtml(g.statusText)}</span>`;
        const hasScores = g.away.score !== "" && g.home.score !== "" && (g.isLive || g.isFinal);
        const aLead = hasScores && Number(g.away.score) > Number(g.home.score);
        const hLead = hasScores && Number(g.home.score) > Number(g.away.score);
        const key = `${g.league}:${g.id}`;
        const prev = state.tickerScores?.[key];
        const scoreNow = `${g.away.score}-${g.home.score}`;
        const flash = hasScores && prev && prev !== scoreNow;
        state.tickerScores = { ...(state.tickerScores || {}), [key]: scoreNow };
        const directCh = findDirectChannelForGame(g, state.channels);
        const team = (t, lead) => `${t.logo ? `<img class="tk-logo" src="${escapeHtml(t.logo)}" alt="">` : ""}<span class="tk-team${lead ? " lead" : ""}">${escapeHtml(t.abbr || t.name)}</span>`;
        const score = hasScores
          ? `<span class="tk-score${flash ? " tk-flash" : ""}"><span class="${aLead ? "lead" : ""}">${escapeHtml(g.away.score)}</span><span class="tk-muted">–</span><span class="${hLead ? "lead" : ""}">${escapeHtml(g.home.score)}</span></span>`
          : `<span class="tk-muted">@</span>`;
        const where = directCh ? tkBadge(`▶ CH ${directCh.channelNum}`, "clock") : (g.broadcast && !g.isFinal ? tkBadge(g.broadcast, "net") : "");
        const status = g.statusText
          ? (g.isLive ? tkBadge(g.statusText, "clock") : g.isFinal ? tkBadge(g.statusText, "final") : `<span class="tk-status">${escapeHtml(g.statusText)}</span>`)
          : "";
        const sitBadge = g.isLive && g.situationText ? tkBadge(g.situationText, "info") : "";
        return `${team(g.away, aLead)}${score}${team(g.home, hLead)}${status}${sitBadge}${where}`;
      }
      case "flight": {
        const f = slide.flight;
        const plane = f.kind === "departure" ? "↗" : f.kind === "arrival" ? "↘" : "✈";
        const isFaa = f.airline === "FAA NAS";
        const logoHtml = f.airlineLogo
          ? `<img class="tk-logo tk-airline-logo" src="${escapeHtml(f.airlineLogo)}" alt="${escapeHtml(f.airline || f.airlineIata || "")}" loading="lazy" onerror="this.style.display='none'">`
          : "";
        const parts = [`<span class="tk-plane" aria-hidden="true">${plane}</span>${logoHtml}<span class="tk-flight">${escapeHtml(f.flight)}</span>` +
          (f.emergency ? tkBadge(`SQUAWK ${f.squawk || "7700"}`, "major") : "")];
        // The logo names the airline; spell it out only when there isn't one.
        if (f.airline && !f.airlineLogo && !isFaa) parts.push(`<span class="tk-muted">${escapeHtml(f.airline)}</span>`);
        if (f.kind === "overhead") {
          if (f.origin || f.destination) {
            parts.push([f.origin, f.destination].filter(Boolean).map((x) => tkBadge(x, "code")).join('<span class="tk-muted">→</span>') +
              (f.destinationCity ? `<span class="tk-strong">${escapeHtml(f.destinationCity)}</span>` : ""));
          }
          if (f.altitudeFt > 0) parts.push(`<span class="tk-strong">${Number(f.altitudeFt).toLocaleString("en-US")} ft</span>`);
        } else {
          const departure = f.kind === "departure";
          const place = (departure ? f.destinationCity : f.originCity) || (departure ? f.destination : f.origin);
          if (place) parts.push(`${isFaa ? "" : `<span class="tk-muted">${departure ? "to" : "from"}</span>`}<span class="tk-strong">${escapeHtml(place)}</span>`);
          if (f.status) {
            const st = String(f.status);
            const tone = st === "ON TIME" ? "okfill" : st === "BOARDING" ? "board" : (st === "CANCELED" || st === "DIVERTED" || st === "GROUND STOP" || st === "CLOSED") ? "major"
              : st.startsWith("DELAYED") ? "moderate" : (st === "LANDED" || st === "DEPARTED" || st === "APPROACHING") ? "teal" : "final";
            parts.push(tkBadge(st, tone));
          }
        }
        if (slide.third?.label) parts.push(`<span class="tk-muted">${escapeHtml(slide.third.label)}</span>`);
        return parts.join(sep);
      }
      default:
        return "";
    }
  }

  function tickerClickAction(slide) {
    if (slide.type === "game") {
      const g = slide.game;
      const directCh = findDirectChannelForGame(g, state.channels);
      return () => {
        if (directCh) openPlayer(directCh);
        else { state.sportsLeague = g.league; if (state.playerOpen) closePlayer(); switchTab("sports"); }
      };
    }
    if (slide.type === "weather_now" || slide.type === "weather_week") {
      return () => { if (state.playerOpen) closePlayer(); switchTab("weather"); };
    }
    return null;
  }

  function tickerAccent(slide) {
    return slide.league ? (LEAGUE_ACCENTS[slide.league] || "#00a8e8") : (LEAGUE_ACCENTS[slide.category] || "#00a8e8");
  }

  /** Builds the bar once: [logo │ clock · weather] [ribbon] over the crawl. The top bar has the logo and clock, so only the player shows them here. */
  function ensureTickerShell(container) {
    if (!container) return null;
    if (!state.prefs.tickerEnabled) { container.classList.add("hidden"); return null; }
    container.classList.remove("hidden");
    if (!container.querySelector(".tk")) {
      container.innerHTML = `
        <div class="tk">
          <div class="tk-brand"><img class="tk-brand-logo" src="/assets/glztv_logo_horizontal.png" alt="GLZ TV"><span class="tk-brand-sep"></span><span class="tk-brand-info"></span></div>
          <div class="tk-body">
            <div class="tk-tape"></div>
            <div class="tk-ribbon"><div class="tk-tag tk-empty"></div><div class="tk-tag tk-tag-sub tk-empty"></div></div>
            <div class="tk-bumper" hidden><i></i><i></i><i></i><b></b></div>
          </div>
        </div>`;
    }
    const root = container.querySelector(".tk");
    const timeText = state.prefs.showTime !== false ? new Date().toLocaleTimeString([], { hour: "numeric", minute: "2-digit" }) : "";
    const wx = state.prefs.showWeather !== false && state.weather
      ? `<span class="tk-wx">${weatherIconSvg(state.weather.code, 18)}${escapeHtml(String(state.weather.temp))}°</span>` : "";
    root.querySelector(".tk-brand-info").innerHTML =
      [timeText && `<span class="tk-clock">${escapeHtml(timeText)}</span>`, wx].filter(Boolean).join("");
    return root;
  }

  function tickerLabelHtml(label) {
    if (!label) return "";
    if (label.shield) return shieldHtml(label.shield, 1.5);
    if (label.live) return `<span class="tk-label tk-label-live"><span class="tk-third-dot"></span>${escapeHtml(label.label)}</span>`;
    return label.tone === "major" ? tkBadge(label.label, "major") : `<span class="tk-label">${escapeHtml(label.label)}</span>`;
  }

  /** Crawl state per bar: how far the tape has moved, and the items on it (oldest first). */
  const tickerCrawls = new Map();

  function appendTickerItem(crawl) {
    const slides = currentTickerSlides(crawl.cycle);
    if (!slides.length) return false;
    if (crawl.index >= slides.length) { crawl.index = 0; crawl.cycle++; }
    const slide = slides[crawl.index++];
    const { chip, label } = tickerItemHead(slide, crawl.lastSlide);
    crawl.lastSlide = slide;
    const el = document.createElement("div");
    const held = isHeldSlide(slide);
    el.className = `tk-item${slide.type === "brand" ? " tk-item-brand" : ""}${held ? " tk-item-held" : ""}`;
    // Held items have the bar to themselves, and stay hidden until it is their turn.
    if (held) { el.style.minWidth = `${crawl.body.clientWidth}px`; el.style.visibility = "hidden"; }
    el.style.setProperty("--tk-accent", tickerAccent(slide));
    el.innerHTML = `${chip ? `<span class="tk-chip"><span>${escapeHtml(chip)}</span></span>` : slide.category && !held ? '<span class="tk-slash"></span>' : ""}` +
      `<div class="tk-track">${tickerLabelHtml(label)}${tickerBodyHtml(slide)}</div>`;
    const click = tickerClickAction(slide);
    if (click) { el.classList.add("tk-clickable"); el.addEventListener("click", click); }
    crawl.tape.appendChild(el);
    crawl.items.push({ el, slide, held, prev: crawl.prevSlide });
    crawl.prevSlide = slide;
    return true;
  }

  function setRibbonPart(tag, html) {
    if (tag.dataset.value === html) return;
    tag.dataset.value = html;
    tag.innerHTML = html;
    tag.classList.toggle("tk-empty", !html);
  }

  /** The pinned ribbon takes the section, sub-section and color of the item passing under it. */
  function setTickerRibbon(crawl, slide) {
    const [name, second] = tickerRibbon(slide);
    crawl.root.style.setProperty("--tk-accent", tickerAccent(slide));
    const tags = [...crawl.root.querySelectorAll(".tk-tag")];
    const [tag, subTag] = tags;
    const before = tags.map((el) => el.offsetWidth);
    setRibbonPart(tag, name ? `<span class="tk-cat">${escapeHtml(name)}</span>` : "");
    subTag.classList.toggle("tk-tag-major", second?.tone === "major");
    tag.parentElement.classList.toggle("tk-has-road", Boolean(second?.shield));
    setRibbonPart(subTag, second?.shield ? `<span class="tk-cat">${shieldHtml(second.shield, 1.5)}</span>` : second ? `<span class="tk-cat">${second.live ? '<span class="tk-third-dot"></span>' : ""}${escapeHtml(second.label)}</span>` : "");
    crawl.ribbonWidth = tag.parentElement.offsetWidth;
    if (crawl.bumper) return; // covered: nobody sees it change
    tags.forEach((el, i) => {
      const width = el.offsetWidth;
      if (before[i] && width && width !== before[i]) el.animate?.([{ width: `${before[i]}px` }, { width: `${width}px` }], { duration: 420, easing: "cubic-bezier(0.22, 1, 0.36, 1)" });
    });
  }

  /** The bumper: the new section's color wipes across the bar, holds with its name, then folds back into the ribbon. */
  function startBumper(crawl, item, title) {
    const el = crawl.root.querySelector(".tk-bumper");
    el.style.setProperty("--tk-accent", tickerAccent(item.slide));
    el.querySelector("b").textContent = title;
    crawl.bumper = { item, el, ms: 0 };
    drawBumper(crawl, tickerBumperPhase(0));
    el.hidden = false;
  }

  function drawBumper(crawl, phase) {
    const { el, ms } = crawl.bumper;
    const full = crawl.body.clientWidth + 40;
    const edge = full * phase.wipe - (full - crawl.ribbonWidth) * phase.fold;
    const [white, dark, main] = el.querySelectorAll("i");
    const band = 14 * (1 - phase.fold);
    white.style.transform = `translate3d(${edge + band * 3 - full}px, 0, 0)`;
    dark.style.transform = `translate3d(${edge + band * 2 - full}px, 0, 0)`;
    main.style.transform = `translate3d(${edge - full}px, 0, 0)`;
    const title = el.querySelector("b");
    title.style.opacity = String(phase.title * Math.max(0, 1 - phase.fold * 1.6));
    title.style.transform = `translate3d(${(phase.title - 1) * 160 + (ms / 1000) * 14}px, 0, 0)`;
  }

  /** Runs the bumper's clock; true while the whole bar is covered and the tape waits. */
  function stepBumper(crawl, dt) {
    const bumper = crawl.bumper;
    if (!bumper) return false;
    bumper.ms += dt;
    const phase = tickerBumperPhase(bumper.ms);
    if (bumper.ms >= BUMPER_IN_MS && crawl.current !== bumper.item) {
      // Text that hasn't been on screen yet starts further in, so it can be read before it reaches the ribbon.
      const fresh = crawl.current?.held && !bumper.item.held;
      showTickerItem(crawl, bumper.item);
      crawl.sectionMs = 0;
      // Out of sight, line the item up with the end of its new ribbon, so it is read from its start.
      while (crawl.items.length && crawl.items[0] !== bumper.item) crawl.items.shift().el.remove();
      crawl.scroll = -Math.max(crawl.ribbonWidth, fresh ? crawl.body.clientWidth * 0.4 : 0);
    }
    drawBumper(crawl, phase);
    if (phase.done) { bumper.el.hidden = true; crawl.bumper = null; }
    return phase.covered;
  }

  function showTickerItem(crawl, item) {
    if (crawl.current === item) return;
    crawl.current = item;
    if (item.held) item.el.style.visibility = "";
    setTickerRibbon(crawl, item.slide);
  }

  /** On to `item`: through a bumper when its section is new. */
  function moveTickerTo(crawl, item) {
    const title = !crawl.reduced && tickerBumperTitle(crawl.current?.slide, item.slide);
    if (title) startBumper(crawl, item, title);
    else showTickerItem(crawl, item);
  }

  /** Slides the held item up to the ribbon, keeps it there to be read, then calls the next one. */
  function stepHeldItem(crawl, item, dt, width) {
    const x = item.el.offsetLeft;
    item.clock ||= { from: x - crawl.scroll - crawl.ribbonWidth };
    const overflow = item.el.querySelector(".tk-track").offsetWidth - (width - crawl.ribbonWidth);
    const clock = stepHeld(item.clock, { dt, distance: (crawl.speed * dt) / 1000, overflow, still: crawl.reduced });
    crawl.scroll = x - crawl.ribbonWidth - clock.from * (1 - clock.push) + clock.crawl;
    if (!clock.done) return;
    const index = crawl.items.indexOf(item);
    if (!crawl.items[index + 1]) appendTickerItem(crawl);
    const next = crawl.items[index + 1];
    if (!next) return;
    moveTickerTo(crawl, next);
    if (crawl.reduced && !next.held) { crawl.held = 0; crawl.scroll = next.el.offsetLeft - crawl.ribbonWidth - 16; }
  }

  /** The held item to go to now: the last crawling item before it has been read (its end is well into the bar). */
  function heldItemDue(crawl, width) {
    const section = tickerSection(crawl.current?.slide);
    const next = crawl.items.find((item) => item.held);
    if (!next || !crawl.current || tickerSection(next.prev) !== section) return null;
    const x = next.el.offsetLeft - crawl.scroll;
    return !crawl.reduced && crawl.sectionMs >= MIN_SECTION_MS && x < width * HELD_AT ? next : null;
  }

  function stepTicker(crawl, now) {
    const width = crawl.body.clientWidth;
    if (!width) { crawl.last = 0; return; } // the bar isn't on screen
    if (!crawl.started) { crawl.started = true; crawl.scroll = crawl.reduced ? -crawl.ribbonWidth - 16 : -width * 0.4; }
    const dt = crawl.last ? Math.min(100, now - crawl.last) : 0;
    crawl.last = now;
    crawl.sectionMs = (crawl.sectionMs || 0) + dt;
    const covered = stepBumper(crawl, dt);
    const held = crawl.current?.held ? crawl.current : null;
    if (covered) {
      // The tape waits, lined up for the new section.
    } else if (held) {
      if (!crawl.bumper || crawl.bumper.item === held) stepHeldItem(crawl, held, dt, width);
    } else if (crawl.reduced) {
      // Reduced motion: hold, then jump to the next item (or the rest of a long one).
      crawl.held = (crawl.held || 0) + dt;
      if (crawl.held >= TICKER_SLIDE_MS && crawl.items.length > 1) {
        crawl.held = 0;
        const room = width - crawl.ribbonWidth;
        const next = crawl.items.find(({ el }) => el.offsetLeft > crawl.scroll + crawl.ribbonWidth + 17);
        const to = next ? next.el.offsetLeft - crawl.ribbonWidth - 16 : crawl.scroll + room * 0.8;
        crawl.scroll = Math.min(to, crawl.scroll + room * 0.8);
      }
    } else {
      crawl.scroll += (crawl.speed * dt) / 1000;
    }
    while (crawl.items.length > 1) {
      const next = crawl.items[1].el.offsetLeft;
      if (next > crawl.scroll) break;
      crawl.items.shift().el.remove();
      crawl.scroll -= next;
    }
    for (let n = 0; n < 12 && crawl.tape.offsetWidth - crawl.scroll < width + 240; n++) if (!appendTickerItem(crawl)) break;
    crawl.tape.style.transform = `translate3d(${-crawl.scroll}px, 0, 0)`;
    if (!crawl.bumper && !crawl.current?.held) {
      const edge = crawl.scroll + crawl.ribbonWidth;
      const item = heldItemDue(crawl, width) || crawl.items.find(({ el }) => el.offsetLeft + el.offsetWidth > edge) || crawl.items[0];
      if (item && item !== crawl.current && !(crawl.items.indexOf(crawl.current) > crawl.items.indexOf(item))) moveTickerTo(crawl, item);
    }
    // Clock and weather in the brand block.
    if (now - (crawl.brandAt || 0) > 10_000) { crawl.brandAt = now; ensureTickerShell(crawl.container); }
  }

  /** New data (scores, weather, news) doesn't disturb what's on screen; it rides in with the next items. */
  function ensureTickerRunning() {
    if (!state.tickerFrame) restartTicker();
  }

  /** Starts the crawl in both bars from the top: items move right to left under the pinned ribbon. */
  function restartTicker() {
    cancelAnimationFrame(state.tickerFrame);
    state.tickerFrame = 0;
    tickerCrawls.clear();
    for (const id of ["mainTickerBar", "playerTickerBar"]) {
      const container = $(id);
      const root = ensureTickerShell(container);
      if (!root) continue;
      const tape = root.querySelector(".tk-tape");
      tape.innerHTML = "";
      root.querySelector(".tk-bumper").hidden = true;
      tickerCrawls.set(id, {
        container, root, tape, body: root.querySelector(".tk-body"), items: [], index: 0, cycle: 0, scroll: 0, last: 0, ribbonWidth: 0,
        reduced: window.matchMedia?.("(prefers-reduced-motion: reduce)").matches,
        speed: parseFloat(getComputedStyle(root).getPropertyValue("--tk-speed")) || 120
      });
    }
    if (!tickerCrawls.size) return;
    const frame = (now) => {
      state.tickerFrame = requestAnimationFrame(frame);
      tickerCrawls.forEach((crawl) => stepTicker(crawl, now));
    };
    state.tickerFrame = requestAnimationFrame(frame);
  }

  // ── Holiday Theme Snowfall ─────────────────────────────────────────────────
  function applyHolidayTheme() {
    const enabled = Boolean(state.prefs.holidayTheme);
    $("tvApp").classList.toggle("holiday-mode", enabled);
    const canvas = $("snowCanvas");
    canvas.classList.toggle("hidden", !enabled);
    if (state.snowRaf) { cancelAnimationFrame(state.snowRaf); state.snowRaf = null; }
    if (!enabled) return;

    const ctx = canvas.getContext("2d");
    canvas.width = window.innerWidth;
    canvas.height = window.innerHeight;
    const flakes = Array.from({ length: 34 }, () => ({
      x: Math.random() * canvas.width,
      y: Math.random() * canvas.height,
      r: 1.2 + Math.random() * 2.2,
      vy: 0.45 + Math.random() * 0.9,
      vx: -0.25 + Math.random() * 0.5
    }));
    const tick = () => {
      if (!state.prefs.holidayTheme) return;
      ctx.clearRect(0, 0, canvas.width, canvas.height);
      ctx.fillStyle = "rgba(255,255,255,0.45)";
      for (const f of flakes) {
        f.y += f.vy; f.x += f.vx;
        if (f.y > canvas.height) { f.y = -4; f.x = Math.random() * canvas.width; }
        ctx.beginPath(); ctx.arc(f.x, f.y, f.r, 0, Math.PI * 2); ctx.fill();
      }
      state.snowRaf = requestAnimationFrame(tick);
    };
    tick();
  }

  function syncSettingsModal() {
    const locked = Boolean(state.hubSettingsForced);
    const setToggle = (id, on, isLockable = false) => {
      const b = $(id);
      if (!b) return;
      b.textContent = on ? "On" : "Off";
      b.classList.toggle("on", on);
      if (isLockable) {
        b.disabled = locked;
        b.style.opacity = locked ? "0.55" : "";
        b.style.cursor = locked ? "not-allowed" : "";
      }
    };
    $("hubSettingsLockBanner")?.classList.toggle("hidden", !locked);
    if ($("setLookBtn")) $("setLookBtn").textContent = applyAppLook(loadAppLookId()).label;
    const fontBtn = $("setFontBtn");
    if (fontBtn) fontBtn.textContent = appFontById(loadAppFontId()).label;
    setToggle("setHolidayBtn", state.prefs.holidayTheme, true);
    setToggle("setTickerBtn", state.prefs.tickerEnabled, true);
    setToggle("setShowSportsBtn", state.prefs.showSports, true);
    setToggle("setShowTimeBtn", state.prefs.showTime, true);
    setToggle("setShowLocationBtn", state.prefs.showLocation, true);
    setToggle("setShowWeatherBtn", state.prefs.showWeather, true);
    setToggle("setShowTrafficBtn", state.prefs.showTraffic, true);
    setToggle("setShowFlightsBtn", state.prefs.showFlights !== false, true);
    setToggle("setShowNewsBtn", state.prefs.showNews !== false, true);
    setToggle("previewNyeBtn", state.nyePreview, false);
    $("tickerSubSettings").classList.toggle("hidden", !state.prefs.tickerEnabled);

    const hubLocked = Boolean(state.hubWeatherLocation) || locked;
    const locInput = $("setLocationInput");
    locInput.value = resolveEffectiveLocation(state.hubWeatherLocation, state.prefs.localLocation);
    locInput.disabled = hubLocked;
    $("setLocationHelp").textContent = state.hubWeatherLocation
      ? "Managed by GLZ Hub — Hub always overrides local location"
      : locked
        ? "Managed & locked by GLZ Hub"
        : "City or municipality (GLZ Hub always overrides when configured)";
  }

  async function loginWithPayload(payload) {
    const res = await fetch("/api/v1/web/auth/login", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ ...payload, deviceLabel: detectDeviceLabel() })
    });
    const data = await res.json().catch(() => ({}));
    if (!res.ok) throw new Error(data.error || "Sign-in failed.");
    state.sessionToken = data.sessionToken;
    state.viewer = data.viewer;
    localStorage.setItem(SESSION_KEY, JSON.stringify({
      sessionToken: data.sessionToken,
      expiresAt: data.expiresAt,
      viewer: data.viewer
    }));
  }

  function bindEvents() {
    document.querySelectorAll(".nav-tab, .mobile-tab-btn").forEach((b) => {
      if (!b.dataset.tab) return; // the LIVE tab opens the player instead (bound below)
      b.addEventListener("click", () => switchTab(b.dataset.tab));
    });
    $("tvBrandBtn").addEventListener("click", (e) => { e.preventDefault(); switchTab("home"); });
    $("homeWeatherCard").addEventListener("click", () => switchTab("weather"));

    const launchQuickLive = () => {
      const ch = state.pipChannel ||
        state.recents.map((k) => state.channels.find((c) => c.key === k)).find(Boolean) ||
        state.channels[0];
      if (ch) openPlayer(ch);
    };
    $("homePipCard").addEventListener("click", (e) => { if (!e.target.closest(".pip-btn")) launchQuickLive(); });
    $("pipFullBtn").addEventListener("click", launchQuickLive);
    $("topWeather").addEventListener("click", () => switchTab("weather"));
    $("homeAllChannelsLink")?.addEventListener("click", () => switchTab("guide"));
    $("homeMoviesLink")?.addEventListener("click", () => switchTab("movies"));
    $("homeLeagueFilter")?.addEventListener("change", () => renderHomeScores());
    $("navLiveTab")?.addEventListener("click", launchQuickLive);
    $("pipPrevBtn").addEventListener("click", () => surfChannel(-1));
    $("pipNextBtn").addEventListener("click", () => surfChannel(1));
    $("pipMuteBtn").addEventListener("click", () => {
      const v = $("homePipVideo"); v.muted = !v.muted; $("pipMuteBtn").textContent = v.muted ? "Unmute" : "Mute";
    });

    $("guideSearch").addEventListener("input", (e) => {
      state.guideQuery = e.target.value;
      clearTimeout(state.guideSearchTimer);
      state.guideSearchTimer = setTimeout(() => renderGuide(), 120);
    });
    $("epgModeToggle")?.querySelectorAll("[data-epg-mode]").forEach((btn) => {
      btn.addEventListener("click", () => {
        const nextMode = btn.dataset.epgMode;
        if (nextMode !== "cards" && nextMode !== "grid") return;
        state.guideModePref = nextMode;
        renderGuide({ animate: true });
      });
    });
    $("epgWatchBtn")?.addEventListener("click", () => {
      const ch = state.channels.find((c) => c.key === state.selectedGuideChannelKey) || state.channels[0];
      if (ch) openPlayer(ch);
    });
    $("epgBannerRemindBtn")?.addEventListener("click", () => {
      const ch = state.channels.find((c) => c.key === state.selectedGuideChannelKey);
      if (!ch || !state.selectedGuideProg) return;
      toggleProgramReminder(ch, state.selectedGuideProg);
      updateEpgInfoBanner(ch, state.selectedGuideProg);
    });
    $("epgBannerFavBtn")?.addEventListener("click", () => {
      if (!state.selectedGuideChannelKey) return;
      toggleFavorite(state.selectedGuideChannelKey);
      const ch = state.channels.find((c) => c.key === state.selectedGuideChannelKey);
      if (ch) updateEpgInfoBanner(ch, state.selectedGuideProg);
      updateGuideFavInPlace(state.selectedGuideChannelKey);
    });
    $("epgBannerMvBtn")?.addEventListener("click", () => {
      const ch = state.channels.find((c) => c.key === state.selectedGuideChannelKey);
      if (!ch) return;
      openPlayer(state.paneAChannel || state.pipChannel || state.channels[0], ch);
    });
    $("epgPrevSlotBtn")?.addEventListener("click", () => shiftGuideTime(-30));
    $("epgNowSlotBtn")?.addEventListener("click", jumpGuideToNow);
    $("epgNextSlotBtn")?.addEventListener("click", () => shiftGuideTime(30));
    $("epgMobPrevBtn")?.addEventListener("click", () => shiftGuideTime(-30));
    $("epgMobNowBtn")?.addEventListener("click", jumpGuideToNow);
    $("epgMobNextBtn")?.addEventListener("click", () => shiftGuideTime(30));

    // EPG Detail Bottom Sheet
    $("closeEpgSheetBtn")?.addEventListener("click", closeEpgDetailSheet);
    $("epgDetailSheet")?.addEventListener("click", (e) => {
      if (e.target === $("epgDetailSheet")) closeEpgDetailSheet();
    });
    $("epgSheetWatchBtn")?.addEventListener("click", () => {
      const ch = state.channels.find((c) => c.key === state.epgSheetChannelKey);
      if (ch) openPlayer(ch);
    });
    $("epgSheetRemindBtn")?.addEventListener("click", () => {
      const ch = state.channels.find((c) => c.key === state.epgSheetChannelKey);
      if (!ch || !state.epgSheetProg) return;
      toggleProgramReminder(ch, state.epgSheetProg);
      renderEpgSheetFeatured(ch, state.epgSheetProg);
    });
    $("epgSheetFavBtn")?.addEventListener("click", () => {
      if (!state.epgSheetChannelKey) return;
      toggleFavorite(state.epgSheetChannelKey);
      updateGuideFavInPlace(state.epgSheetChannelKey);
    });
    $("epgSheetMvBtn")?.addEventListener("click", () => {
      const ch = state.channels.find((c) => c.key === state.epgSheetChannelKey);
      if (!ch) return;
      openPlayer(state.paneAChannel || state.pipChannel || state.channels[0], ch);
    });

    // Live Reminder Notification Banner
    $("reminderBannerDismissBtn")?.addEventListener("click", dismissReminderBanner);
    $("reminderBannerWatchBtn")?.addEventListener("click", () => {
      const key = state.activeReminderChannelKey;
      dismissReminderBanner();
      if (!key) return;
      const ch = state.channels.find((c) => canonicalChannelKey(c) === key || c.key === key);
      if (ch) openPlayer(ch);
    });

    // Save VOD resume progress on pause, ended, or tab close
    $("playerVideoA")?.addEventListener("pause", () => saveCurrentVodProgress(true));
    $("playerVideoA")?.addEventListener("ended", () => {
      const ch = state.paneAChannel;
      if (ch?.isMovie) {
        const movieId = String(ch.movieId || ch.key || "").replace(/^movie:/, "").trim();
        if (movieId) {
          delete state.vodProgress[movieId];
          saveVodProgressLocal();
          pushCloudSyncState({ vodProgress: { [movieId]: { positionSec: 0, durationSec: 0, updatedAt: Date.now(), completed: true } } });
        }
      }
    });
    $("osdRestartBtn")?.addEventListener("click", () => {
      const v = $("playerVideoA");
      if (v) {
        v.currentTime = 0;
        v.play().catch(() => {});
        showToast("Starting from beginning");
      }
    });
    window.addEventListener("pagehide", () => saveCurrentVodProgress(true));
    window.addEventListener("pagehide", () => releaseStreamLease({ keepalive: true }));

    // The underline follows its tab when the web font loads or a tab changes width.
    if ("ResizeObserver" in window) {
      const tabSizes = new ResizeObserver(() => requestAnimationFrame(updateNavIndicator));
      document.querySelectorAll(".nav-tab").forEach((tab) => tabSizes.observe(tab));
    }

    // Responsive Resize Handler (Nav Underline + Adaptive EPG Cards <-> Grid Auto-Switch)
    let resizeTimer = null;
    window.addEventListener("resize", () => {
      clearTimeout(resizeTimer);
      resizeTimer = setTimeout(() => {
        updateNavIndicator();
        if (state.activeTab === "guide") {
          const nextMode = resolveGuideLayoutMode(window.innerWidth, state.guideModePref);
          const isMob = window.innerWidth <= 720;
          $("epgMobileTimeBar")?.classList.toggle("hidden", !(nextMode === "grid" && isMob));
          if (nextMode !== state.activeGuideMode) {
            renderGuide({ animate: true });
          }
        }
      }, 150);
    });
    $("refreshSportsBtn").addEventListener("click", () => { showToast("Refreshing live scores…"); loadSports(); });
    $("homeMultiViewBtn").addEventListener("click", () => {
      if (state.channels.length < 2) { showToast("Need at least 2 channels for Multi-View"); return; }
      const first = state.pipChannel || state.channels[0];
      const second = state.channels.find((c) => c.key !== first.key) || state.channels[1];
      openPlayer(first, second);
    });

    // Player OSD & iOS AirPlay / PiP
    $("playerStage").addEventListener("mousemove", showOsd);
    $("paneA").addEventListener("click", () => {
      if (!state.playerOpen && state.liveStreamActive && state.paneAChannel) {
        openPlayer(state.paneAChannel);
        return;
      }
      if (state.multiView) { state.focusedPane = "A"; updatePaneFocus(); updateOsdMeta(); showOsd(); }
      else {
        const hidden = $("playerOsd").classList.contains("osd-hidden");
        if (hidden) showOsd(); else { $("playerOsd").classList.add("osd-hidden"); setOsdMoreOpen(false); }
      }
    });
    $("paneB").addEventListener("click", () => {
      if (!state.multiView) return;
      if (!state.paneBChannel) openQuickDrawer("paneB");
      else { state.focusedPane = "B"; updatePaneFocus(); updateOsdMeta(); showOsd(); }
    });
    $("osdBackBtn").addEventListener("click", () => closePlayer());
    $("osdGuideViewBtn")?.addEventListener("click", () => closePlayer({ targetTab: "guide" }));
    $("epgReturnLiveBtn")?.addEventListener("click", () => {
      if (state.liveStreamActive && state.paneAChannel && !state.paneAChannel.isMovie) {
        openPlayer(state.paneAChannel);
      }
    });
    $("miniPipExpandBtn")?.addEventListener("click", (e) => {
      e.stopPropagation();
      if (state.paneAChannel) openPlayer(state.paneAChannel);
    });
    $("miniPipMeta")?.addEventListener("click", (e) => {
      e.stopPropagation();
      if (state.paneAChannel) openPlayer(state.paneAChannel);
    });
    $("miniPipMuteBtn")?.addEventListener("click", (e) => {
      e.stopPropagation();
      const vA = $("playerVideoA");
      if (!vA) return;
      vA.muted = !vA.muted;
      $("miniPipMuteBtn").textContent = vA.muted ? "🔇" : "🔊";
    });
    $("miniPipCloseBtn")?.addEventListener("click", (e) => {
      e.stopPropagation();
      stopLiveStream();
    });
    $("closeSeriesModalBtn")?.addEventListener("click", closeSeriesModal);
    $("seriesModal")?.addEventListener("click", (e) => {
      if (e.target === $("seriesModal")) closeSeriesModal();
    });
    $("osdPrevChBtn").addEventListener("click", () => surfChannel(-1));
    $("osdNextChBtn").addEventListener("click", () => surfChannel(1));
    $("osdSleepBtn").addEventListener("click", cycleSleepTimer);
    $("osdAirPlayBtn").addEventListener("click", () => {
      const v = state.focusedPane === "B" ? $("playerVideoB") : $("playerVideoA");
      v.webkitShowPlaybackTargetPicker?.();
    });
    $("osdPipBtn").addEventListener("click", () => {
      const v = state.focusedPane === "B" ? $("playerVideoB") : $("playerVideoA");
      if (typeof v.webkitSetPresentationMode === "function") {
        v.webkitSetPresentationMode(v.webkitPresentationMode === "picture-in-picture" ? "inline" : "picture-in-picture");
      } else if (document.pictureInPictureElement) {
        document.exitPictureInPicture().catch(() => {});
      } else {
        v.requestPictureInPicture?.().catch(() => showToast("PiP not supported on this browser"));
      }
    });
    $("osdPlayPauseBtn").addEventListener("click", () => {
      const v = state.focusedPane === "B" ? $("playerVideoB") : $("playerVideoA");
      if (v.paused) v.play().catch(() => {}); else v.pause();
      updateOsdMeta();
    });
    $("osdMuteBtn").addEventListener("click", () => {
      const v = state.focusedPane === "B" ? $("playerVideoB") : $("playerVideoA");
      v.muted = !v.muted; updateOsdMeta();
    });
    $("osdMoreBtn").addEventListener("click", () => {
      const open = $("osdMoreRow").classList.contains("hidden");
      setOsdMoreOpen(open);
      showOsd();
      if (open) setTimeout(() => setTvFocus($("osdMoreRow").querySelector("button:not(.hidden)")), 20);
    });
    $("osdFavBtn").addEventListener("click", () => { if (state.paneAChannel && !state.paneAChannel.isMovie) toggleFavorite(state.paneAChannel.key); });
    $("osdSurfBtn")?.addEventListener("click", () => openOrStepSurfer(0));
    $("surferPrev")?.addEventListener("click", () => openOrStepSurfer(-1));
    $("surferNext")?.addEventListener("click", () => openOrStepSurfer(1));
    $("surferActive")?.addEventListener("click", commitSurfer);
    $("osdGuideBtn").addEventListener("click", () => openQuickDrawer("guide"));
    $("osdSwapPaneBBtn").addEventListener("click", () => openQuickDrawer("paneB"));
    $("closeDrawerBtn").addEventListener("click", closeQuickDrawer);
    $("osdMultiViewBtn").addEventListener("click", () => {
      if (state.multiView) {
        if (state.hlsB) { try { state.hlsB.destroy(); } catch {} state.hlsB = null; }
        state.multiView = false; state.paneBChannel = null; state.focusedPane = "A"; applyMultiViewLayout();
      } else openQuickDrawer("paneB");
    });
    $("osdTickerToggleBtn").addEventListener("click", () => {
      state.prefs.tickerEnabled = !state.prefs.tickerEnabled;
      saveLocalPrefs(); restartTicker();
      showToast(state.prefs.tickerEnabled ? "Live Ticker ON" : "Live Ticker OFF");
    });
    $("osdFullscreenBtn").addEventListener("click", () => {
      const v = $("playerVideoA");
      if (document.fullscreenElement) document.exitFullscreen().catch(() => {});
      else if ($("playerOverlay").requestFullscreen) $("playerOverlay").requestFullscreen().catch(() => {});
      else if (typeof v.webkitEnterFullscreen === "function") v.webkitEnterFullscreen();
    });
    $("osdCaptionSelect").addEventListener("change", (e) => {
      const val = e.target.value;
      if (state.hlsA) state.hlsA.subtitleTrack = val.startsWith("hls:") ? Number(val.slice(4)) : -1;
      Array.from($("playerVideoA").textTracks || []).forEach((t, i) => { t.mode = val === `native:${i}` ? "showing" : "disabled"; });
    });

    // Radio Dock
    $("radioDockToggle").addEventListener("click", () => {
      const audio = $("radioAudio");
      if (state.radioPlaying) { audio.pause(); state.radioPlaying = false; }
      else { audio.play().catch(() => {}); state.radioPlaying = true; }
      updateRadioDock(); renderRadio();
    });
    $("radioDockStop").addEventListener("click", () => {
      const audio = $("radioAudio"); audio.pause(); audio.removeAttribute("src");
      state.radioStation = null; state.radioPlaying = false; updateRadioDock(); renderRadio();
    });

    // Settings Modal
    $("openSettingsBtn").addEventListener("click", () => { syncSettingsModal(); openAnimatedOverlay($("settingsModal")); });
    $("closeSettingsBtn").addEventListener("click", () => closeAnimatedOverlay($("settingsModal")));
    $("settingsModal").addEventListener("click", (e) => {
      if (e.target === $("settingsModal")) closeAnimatedOverlay($("settingsModal"));
    });
    $("refreshLineupBtn")?.addEventListener("click", async () => {
      const btn = $("refreshLineupBtn");
      if (!btn || btn.disabled) return;
      btn.disabled = true;
      const prevLabel = btn.textContent;
      btn.textContent = "Refreshing…";
      try {
        await loadViewerBootstrap(true);
        await Promise.allSettled([
          loadEpgGuide(true),
          loadSports(),
          loadWeatherAndTraffic()
        ]);
        syncSettingsModal();
        showToast(`Playlist & EPG refreshed — ${state.channels.length} channel${state.channels.length === 1 ? "" : "s"} loaded.`);
      } catch (err) {
        showToast(err?.message || "Refresh failed — please try again.");
      } finally {
        btn.disabled = false;
        btn.textContent = prevLabel;
      }
    });
    const togglePref = (key) => {
      if (state.hubSettingsForced) { showToast("Managed & locked by GLZ Hub"); return; }
      state.prefs[key] = !state.prefs[key];
      syncSettingsModal();
    };
    document.querySelectorAll(".home-tile").forEach((tile) => tile.addEventListener("click", () => switchTab(tile.dataset.go)));
    $("setHolidayBtn").addEventListener("click", () => togglePref("holidayTheme"));
    $("setTickerBtn").addEventListener("click", () => togglePref("tickerEnabled"));
    $("setShowSportsBtn").addEventListener("click", () => togglePref("showSports"));
    $("setShowTimeBtn").addEventListener("click", () => togglePref("showTime"));
    $("setShowLocationBtn").addEventListener("click", () => togglePref("showLocation"));
    $("setShowWeatherBtn").addEventListener("click", () => togglePref("showWeather"));
    $("setShowTrafficBtn").addEventListener("click", () => togglePref("showTraffic"));
    $("setShowFlightsBtn").addEventListener("click", () => {
      // Saved prefs from before 1.52 have no showFlights (= on), so flip from "not false".
      if (state.hubSettingsForced) { showToast("Managed & locked by GLZ Hub"); return; }
      state.prefs.showFlights = state.prefs.showFlights === false;
      syncSettingsModal();
    });
    $("setShowNewsBtn")?.addEventListener("click", () => togglePref("showNews"));
    $("setFontBtn")?.addEventListener("click", cycleAppFont);
    $("setLookBtn")?.addEventListener("click", toggleAppLook);
    $("previewNyeBtn").addEventListener("click", () => { state.nyePreview = !state.nyePreview; syncSettingsModal(); updateClockAndNye(); });
    $("runSpeedTestBtn").addEventListener("click", runConnectionSpeedTest);
    $("saveSettingsBtn").addEventListener("click", () => {
      if (!state.hubWeatherLocation && !state.hubSettingsForced) {
        const entered = $("setLocationInput").value.trim();
        if (entered) state.prefs.localLocation = entered;
      }
      saveLocalPrefs(); applyHolidayTheme(); restartTicker(); loadWeatherAndTraffic();
      closeAnimatedOverlay($("settingsModal"));
      showToast("Settings saved");
    });
    $("tvSignOutBtn").addEventListener("click", async () => {
      await fetch("/api/v1/web/auth/logout", { method: "POST", headers: { authorization: `Bearer ${state.sessionToken}` } }).catch(() => {});
      forceHideOverlay($("settingsModal"));
      clearSessionAndShowAuth();
    });

    // Username + PIN Login Form
    $("tvAuthForm").addEventListener("submit", async (e) => {
      e.preventDefault();
      $("tvAuthError").textContent = "";
      try {
        await loginWithPayload({
          username: $("tvAuthUsername").value.trim(),
          pin: $("tvAuthPin").value.trim()
        });
        await bootSignedIn();
      } catch (err) {
        $("tvAuthError").textContent = err.message || "Invalid username or PIN.";
      }
    });

    // ── Universal Spatial D-Pad & Xbox Controller Navigation Engine ──────────
    const FOCUS_SELECTOR = "button:not([disabled]), a[href], input:not([disabled]), select:not([disabled]), [tabindex='0']";
    const isXboxBrowser = /Xbox/i.test(navigator.userAgent || "");
    // The Samsung app (samsung/) shows this page in a frame and does what only a local app may: leave, and keep the screen on.
    const samsungApp = new URLSearchParams(location.search).get("app") === "samsung";
    const tellApp = (message) => { if (window.parent !== window) window.parent.postMessage({ glztv: message }, "*"); };
    let lastNavEventAt = 0;
    let lastGamepadSelectAt = 0;
    let lastMousePos = { x: -1, y: -1 };

    function getActiveFocusRoot() {
      if (!$("tvAuthOverlay").classList.contains("hidden")) return $("tvAuthOverlay");
      if (isOverlayOpen($("seriesModal"))) return $("seriesModal");
      if (isOverlayOpen($("epgDetailSheet"))) return $("epgDetailSheet");
      if (isOverlayOpen($("settingsModal"))) return $("settingsModal");
      if (state.playerOpen) {
        if (state.drawerMode) return $("quickDrawer");
        if (!$("channelSurferBanner").classList.contains("hidden")) return $("channelSurferBanner");
        return $("playerOsd");
      }
      return $("tvApp");
    }

    function getFocusableElements(root) {
      if (!root) return [];
      return Array.from(root.querySelectorAll(FOCUS_SELECTOR)).filter((el) => {
        if (el.closest(".hidden")) return false;
        if (samsungApp && el.matches(".dtv-epg-ch-cell .fav-btn")) return false; // In the way of the shows; the banner above has the star.
        const rect = el.getBoundingClientRect();
        return rect.width > 0 && rect.height > 0;
      });
    }

    function setTvFocus(el) {
      if (!el) return;
      document.querySelectorAll(".tv-focused").forEach((n) => n.classList.remove("tv-focused"));
      el.classList.add("tv-focused");
      state.tvFocusEl = el;
      if (el.closest(".topbar")) $("tvStage").scrollTop = 0;
      el.scrollIntoView({ block: "nearest", inline: "nearest" });
      // Update EPG Info Banner when virtual focus lands on an EPG cell
      if (el.dataset?.epgCh) {
        el.dispatchEvent(new Event("mouseenter"));
      }
      // On Xbox Edge, NEVER call native DOM .focus() during navigation — doing so forces Edge out of "Use game controls" back into Cursor Mode!
      if (samsungApp && el.matches("input")) {
        document.activeElement?.blur(); // Focusing it would open the TV's keyboard; OK does that.
      } else if (!isXboxBrowser && typeof el.focus === "function") {
        el.focus();
      }
      const guide = el.closest(".dtv-epg-scroller"); // Its times and channel names stay in place and would cover the show.
      if (guide) {
        const box = el.getBoundingClientRect();
        guide.scrollTop -= Math.max(0, guide.querySelector(".dtv-epg-header").getBoundingClientRect().bottom - box.top);
        if (el.matches(".dtv-epg-prog")) guide.scrollLeft -= Math.max(0, guide.querySelector(".dtv-epg-ch-cell").getBoundingClientRect().right - box.left);
      }
      if (samsungApp) rememberFocus(el);
    }

    // On a TV something is always marked. Lists are redrawn while you look at them and windows open and close,
    // so the mark goes back to what it was on in that place, or to the nearest thing to it.
    const lastFocus = new Map();
    function rememberFocus(el) {
      const { left, top, width, height } = el.getBoundingClientRect();
      lastFocus.set(getActiveFocusRoot(), { el, x: left + width / 2, y: top + height / 2, tab: state.activeTab });
    }
    function keepTvFocus() {
      const root = getActiveFocusRoot();
      if (state.playerOpen && !state.drawerMode && (root !== $("playerOsd") || root.classList.contains("osd-hidden"))) return;
      if (isYouTubeOpen() || document.activeElement?.matches("input")) return;
      const items = getFocusableElements(root);
      if (!items.length || items.includes(state.tvFocusEl)) return;
      const last = lastFocus.get(root);
      if (last && items.includes(last.el)) { setTvFocus(last.el); return; }
      if (last && last.tab === state.activeTab) {
        const distance = (el) => { const b = el.getBoundingClientRect(); return Math.hypot(b.left + b.width / 2 - last.x, b.top + b.height / 2 - last.y); };
        setTvFocus(items.reduce((best, el) => distance(el) < distance(best) ? el : best));
        return;
      }
      setTvFocus((root === $("tvApp") && root.querySelector(".nav-tab.active")) || (root === $("playerOsd") && $("osdPlayPauseBtn")) || items[0]);
    }
    let leaveAskedAt = -Infinity;
    function askToLeave() {
      if (performance.now() - leaveAskedAt < 3000) { tellApp("exit"); return; }
      leaveAskedAt = performance.now();
      showToast("Press Back again to leave GLZ TV");
    }
    let screenKeptOn = false;
    if (samsungApp) {
      document.body.classList.add("dpad-mode", "samsung-app");
      setInterval(() => {
        keepTvFocus();
        const playing = Array.from(document.querySelectorAll("video, audio")).some((media) => !media.paused && media.id !== "homePipVideo");
        if (playing !== screenKeptOn) { screenKeptOn = playing; tellApp(playing ? "playing" : "idle"); }
      }, 300);
    }

    let guideHourX = 0;
    function moveSpatialFocus(direction) {
      document.body.classList.add("dpad-mode");
      const root = getActiveFocusRoot();
      const focusables = getFocusableElements(root);
      if (!focusables.length) return;

      const current = (state.tvFocusEl && root.contains(state.tvFocusEl) && focusables.includes(state.tvFocusEl))
        ? state.tvFocusEl
        : (document.activeElement && root.contains(document.activeElement) && focusables.includes(document.activeElement) ? document.activeElement : null);

      if (!current) {
        if (samsungApp) keepTvFocus(); else setTvFocus(focusables[0]);
        return;
      }

      const vertical = direction === "up" || direction === "down";
      const originRect = current.getBoundingClientRect();
      const row = current.closest(".dtv-epg-row");
      if (row) {
        // The guide goes one channel at a time and stays at the same hour, however long the shows are.
        const from = row.querySelector(".dtv-epg-ch-cell").getBoundingClientRect().right;
        if (!vertical) guideHourX = 0;
        const next = vertical && (direction === "up" ? row.previousElementSibling : row.nextElementSibling);
        if (next) {
          if (current.matches(".dtv-epg-prog")) {
            guideHourX = guideHourX || Math.max(originRect.left, from) + 12;
            const shows = Array.from(next.querySelectorAll(".dtv-epg-prog"));
            const show = shows.find((el) => el.getBoundingClientRect().right > guideHourX) || shows[shows.length - 1];
            if (show) { setTvFocus(show); return; }
          }
          setTvFocus(next.querySelector(".dtv-epg-ch-cell"));
          return;
        }
      } else {
        guideHourX = 0;
      }
      const candidates = focusables
        .filter((el) => el !== current)
        .map((el) => ({ el, rect: el.getBoundingClientRect() }));

      // Up and down finish the list they are in first: what has scrolled out of sight comes before what is above it.
      let list = vertical ? current.parentElement : null;
      while (list && !(list.scrollHeight > list.clientHeight + 4 && /auto|scroll/.test(getComputedStyle(list).overflowY))) list = list.parentElement;
      const best = (list && findBestSpatialCandidate(originRect, candidates.filter(({ el }) => list.contains(el)), direction))
        || findBestSpatialCandidate(originRect, candidates, direction);
      if (best?.el) {
        setTvFocus(best.el);
      }
    }

    function cycleMainTab(delta) {
      const visibleTabs = Array.from(document.querySelectorAll(".nav-tab")).filter((t) => t.dataset.tab && !t.classList.contains("hidden"));
      if (!visibleTabs.length) return;
      const curIdx = visibleTabs.findIndex((t) => t.dataset.tab === state.activeTab);
      const next = visibleTabs[(curIdx + delta + visibleTabs.length) % visibleTabs.length];
      if (next?.dataset.tab) switchTab(next.dataset.tab);
    }

    function handleDirectionalInput(direction, source = "key") {
      // Cross-dedupe Keyboard + Gamepad API (Edge on Xbox emits both for a single D-pad press!)
      const now = performance.now();
      if (now - lastNavEventAt < 170) return;
      lastNavEventAt = now;

      document.body.classList.add("dpad-mode");
      if (state.playerOpen && !state.drawerMode) {
        const surferOpen = !$("channelSurferBanner").classList.contains("hidden");
        const osdHidden = $("playerOsd").classList.contains("osd-hidden");
        if (surferOpen) {
          if (direction === "up" || direction === "right") openOrStepSurfer(1);
          else if (direction === "down" || direction === "left") openOrStepSurfer(-1);
          return;
        }
        if (osdHidden) {
          if (direction === "up") { openOrStepSurfer(1); return; }
          if (direction === "down") { openOrStepSurfer(-1); return; }
          if (direction === "left") { openQuickDrawer("guide"); return; }
          showOsd();
          setTimeout(() => setTvFocus($("osdPlayPauseBtn")), 20);
          return;
        }
        showOsd();
      }
      moveSpatialFocus(direction);
    }

    function handleSelectInput(source = "key") {
      const now = performance.now();
      if (source === "gamepad") {
        lastGamepadSelectAt = now;
      } else if (now - lastGamepadSelectAt < 200) {
        return; // Prevent double-activation from Xbox Edge cursor click + Gamepad A
      }

      document.body.classList.add("dpad-mode");
      if (state.playerOpen && !state.drawerMode) {
        if (!$("channelSurferBanner").classList.contains("hidden")) {
          commitSurfer();
          return;
        }
        if ($("playerOsd").classList.contains("osd-hidden")) {
          showOsd();
          setTimeout(() => setTvFocus($("osdPlayPauseBtn")), 20);
          return;
        }
      }
      const root = getActiveFocusRoot();
      const focusables = getFocusableElements(root);
      let active = (state.tvFocusEl && root.contains(state.tvFocusEl) && focusables.includes(state.tvFocusEl))
        ? state.tvFocusEl
        : (document.activeElement && root.contains(document.activeElement) && focusables.includes(document.activeElement) ? document.activeElement : null);

      if (!active && focusables.length) {
        setTvFocus(focusables[0]);
        active = focusables[0];
      }
      if (active && active !== document.body) {
        if (samsungApp && active.matches("select")) {
          // The TV's own list for a select doesn't open from here, so OK steps through the choices.
          active.selectedIndex = (active.selectedIndex + 1) % active.options.length;
          active.dispatchEvent(new Event("change", { bubbles: true }));
        } else if (active.matches("input, textarea, select")) {
          active.focus();
          if (typeof active.click === "function") active.click();
        } else if (typeof active.click === "function") {
          active.click();
        }
      }
    }

    function handleBackInput() {
      const now = performance.now();
      if (now - lastNavEventAt < 170) return;
      lastNavEventAt = now;

      if (isOverlayOpen($("seriesModal"))) {
        closeSeriesModal();
      } else if (isOverlayOpen($("epgDetailSheet"))) {
        closeEpgDetailSheet();
      } else if (isOverlayOpen($("settingsModal"))) {
        closeAnimatedOverlay($("settingsModal"));
      } else if (state.drawerMode) {
        closeQuickDrawer();
      } else if (state.playerOpen && !$("channelSurferBanner").classList.contains("hidden")) {
        dismissSurfer();
      } else if (state.playerOpen && !$("osdMoreRow").classList.contains("hidden")) {
        setOsdMoreOpen(false);
        showOsd();
        setTimeout(() => setTvFocus($("osdMoreBtn")), 20);
      } else if (state.playerOpen && !$("playerOsd").classList.contains("osd-hidden")) {
        $("playerOsd").classList.add("osd-hidden");
        setOsdMoreOpen(false);
      } else if (state.playerOpen) {
        closePlayer();
      } else if (state.activeTab === "guide" && state.liveStreamActive && state.paneAChannel && !state.paneAChannel.isMovie) {
        openPlayer(state.paneAChannel);
      } else if (state.activeTab !== "home" && $("tvAuthOverlay").classList.contains("hidden")) {
        switchTab("home");
      } else if (samsungApp) {
        askToLeave();
      }
    }
    /** The TV's on-screen keyboard: Done goes on to the next field, Back closes it. */
    function handleTvKeyboard(event, key) {
      const done = event.keyCode === 65376 || (key === "Enter" && event.target.value);
      if (!done && event.keyCode !== 65385 && !["Escape", "ArrowUp", "ArrowDown"].includes(key)) return;
      event.preventDefault();
      event.target.blur();
      if (done && event.target.id === "tvAuthUsername") { setTvFocus($("tvAuthPin")); $("tvAuthPin").focus(); }
      else if (done && event.target.id === "tvAuthPin") { setTvFocus($("tvAuthSubmit")); $("tvAuthSubmit").click(); }
      else if (key === "ArrowUp" || key === "ArrowDown") handleDirectionalInput(key.slice(5).toLowerCase(), "key");
    }

    // Only leave dpad-mode on deliberate mouse movement (prevents Xbox virtual cursor jitter from killing focus)
    document.addEventListener("mousemove", (e) => {
      if (lastMousePos.x >= 0) {
        const dist = Math.hypot(e.clientX - lastMousePos.x, e.clientY - lastMousePos.y);
        if (dist > 24 && !isXboxBrowser) {
          document.body.classList.remove("dpad-mode");
        }
      }
      lastMousePos = { x: e.clientX, y: e.clientY };
    });

    // Block stray Xbox Edge cursor clicks that fire right after Gamepad A activates the focused element
    document.addEventListener("click", (e) => {
      if (e.isTrusted && performance.now() - lastGamepadSelectAt < 220) {
        e.preventDefault();
        e.stopPropagation();
      }
    }, true);

    // Keyboard & Remote D-Pad Shortcuts
    document.addEventListener("click", (e) => { if (e.target.closest?.("#ytCloseBtn")) closeYouTubePlayer(); });
    document.addEventListener("keydown", (e) => {
      const key = remoteKey(e);
      if (handleYouTubeKey(key)) { e.preventDefault(); return; }
      if (samsungApp && e.target.matches("input")) { handleTvKeyboard(e, key); return; }
      if (e.target.matches("input, textarea") || (!samsungApp && e.target.matches("select"))) {
        if (key === "Escape") e.target.blur();
        return;
      }
      if (key === "Escape" || key === "Backspace" || key === "GoBack") {
        e.preventDefault();
        handleBackInput();
      } else if (key === "ArrowUp") {
        e.preventDefault();
        handleDirectionalInput("up", "key");
      } else if (key === "ArrowDown") {
        e.preventDefault();
        handleDirectionalInput("down", "key");
      } else if (key === "ArrowLeft") {
        e.preventDefault();
        handleDirectionalInput("left", "key");
      } else if (key === "ArrowRight") {
        e.preventDefault();
        handleDirectionalInput("right", "key");
      } else if (key === "ChannelUp" || key === "ChannelDown") {
        e.preventDefault();
        if (state.playerOpen && !state.paneAChannel?.isMovie) surfChannel(key === "ChannelUp" ? 1 : -1);
      } else if (key === "MediaPlayPause" || key === "MediaPlay" || key === "MediaPause") {
        const paused = $("playerVideoA").paused;
        if (state.playerOpen && (key === "MediaPlayPause" || paused === (key === "MediaPlay"))) $("osdPlayPauseBtn").click();
      } else if (key === "MediaStop") {
        if (state.playerOpen) closePlayer({ forceStop: true });
      } else if (key === "ChannelList" || key === "Guide") {
        if (state.playerOpen) { state.drawerMode ? closeQuickDrawer() : openQuickDrawer("guide"); }
        else switchTab("guide");
      } else if (key === "Info") {
        if (state.playerOpen) showOsd();
      } else if (key === "Enter" || key === " ") {
        if (samsungApp) {
          e.preventDefault();
          if (!e.repeat) handleSelectInput("key");
        } else if (state.playerOpen && (!$("channelSurferBanner").classList.contains("hidden") || $("playerOsd").classList.contains("osd-hidden"))) {
          e.preventDefault();
          handleSelectInput("key");
        } else if (document.activeElement && document.activeElement.getAttribute("tabindex") === "0") {
          e.preventDefault();
          handleSelectInput("key");
        }
      } else if (state.playerOpen) {
        if (key.toLowerCase() === "g" || key.toLowerCase() === "c") {
          state.drawerMode ? closeQuickDrawer() : openQuickDrawer("guide");
        } else if (key.toLowerCase() === "s") {
          openOrStepSurfer(0);
        } else if (key.toLowerCase() === "m") {
          $("osdMuteBtn").click();
        } else if (key.toLowerCase() === "f") {
          $("osdFullscreenBtn").click();
        } else if (key.toLowerCase() === "t") {
          $("osdTickerToggleBtn").click();
        }
      } else if (key.toLowerCase() === "t") {
        state.prefs.tickerEnabled = !state.prefs.tickerEnabled;
        saveLocalPrefs(); restartTicker();
        showToast(state.prefs.tickerEnabled ? "Live Ticker ON" : "Live Ticker OFF");
      }
    });

    // Xbox / Standard HTML5 Gamepad API Poller (Edge on Xbox, Fire TV, Retroid, PC)
    let prevPadButtons = [];
    let lastDirAt = 0;
    let xboxTipShown = false;
    function pollGamepad() {
      const pads = navigator.getGamepads ? navigator.getGamepads() : [];
      const pad = Array.from(pads || []).find((p) => p && p.connected);
      if (pad) {
        if (isXboxBrowser && !xboxTipShown) {
          xboxTipShown = true;
          document.body.classList.add("dpad-mode");
          showToast("Xbox Tip: Press Menu (☰) → Use game controls to hide Edge cursor");
        }
        const now = performance.now();
        const pressed = (idx) => Boolean(pad.buttons?.[idx]?.pressed);
        const justPressed = (idx) => pressed(idx) && !prevPadButtons[idx];

        // D-pad (12=Up, 13=Down, 14=Left, 15=Right) + Left Stick (deadzone 0.6)
        const axX = pad.axes?.[0] || 0;
        const axY = pad.axes?.[1] || 0;
        let dir = null;
        if (pressed(12) || axY < -0.6) dir = "up";
        else if (pressed(13) || axY > 0.6) dir = "down";
        else if (pressed(14) || axX < -0.6) dir = "left";
        else if (pressed(15) || axX > 0.6) dir = "right";

        if (dir && now - lastDirAt > 240) {
          lastDirAt = now;
          handleDirectionalInput(dir, "gamepad");
        }

        if (justPressed(0)) handleSelectInput("gamepad"); // A
        if (justPressed(1)) handleBackInput();            // B
        if (justPressed(4)) { // LB
          if (state.playerOpen && state.multiView) { state.focusedPane = "A"; updatePaneFocus(); updateOsdMeta(); showOsd(); }
          else if (state.playerOpen) openOrStepSurfer(-1);
          else cycleMainTab(-1);
        }
        if (justPressed(5)) { // RB
          if (state.playerOpen && state.multiView) { state.focusedPane = "B"; updatePaneFocus(); updateOsdMeta(); showOsd(); }
          else if (state.playerOpen) openOrStepSurfer(1);
          else cycleMainTab(1);
        }
        if (justPressed(2)) { // X -> Channels Panel (player) or Favorite
          if (state.playerOpen) { state.drawerMode ? closeQuickDrawer() : openQuickDrawer("guide"); }
          else if (state.activeTab === "guide") $("epgBannerFavBtn")?.click();
        }
        if (justPressed(3)) { // Y -> Toggle Live Ticker
          state.prefs.tickerEnabled = !state.prefs.tickerEnabled;
          saveLocalPrefs(); restartTicker();
          showToast(state.prefs.tickerEnabled ? "Live Ticker ON" : "Live Ticker OFF");
        }
        if (justPressed(9)) { // Menu / Start -> Channels Panel or Settings
          if (state.playerOpen) { state.drawerMode ? closeQuickDrawer() : openQuickDrawer("guide"); }
          else if (isOverlayOpen($("settingsModal"))) { closeAnimatedOverlay($("settingsModal")); }
          else { syncSettingsModal(); openAnimatedOverlay($("settingsModal")); }
        }

        prevPadButtons = pad.buttons.map((b) => Boolean(b?.pressed));
      }
      requestAnimationFrame(pollGamepad);
    }
    if (typeof requestAnimationFrame === "function") {
      requestAnimationFrame(pollGamepad);
    }
  }

  async function bootSignedIn() {
    applyHolidayTheme();
    updateClockAndNye();
    setInterval(updateClockAndNye, 1000);
    await Promise.allSettled([loadViewerBootstrap(), loadSports()]);
    await loadWeatherAndTraffic();
    restartTicker();

    clearInterval(state.heartbeatId);
    state.heartbeatId = setInterval(presenceTick, PRESENCE_CHECK_MS);
    sendPresenceHeartbeat();
    clearInterval(state.reminderCheckTimer);
    checkDueReminders();
    state.reminderCheckTimer = setInterval(checkDueReminders, 15_000);
    setInterval(loadSports, 60_000);
    setInterval(loadWeatherAndTraffic, 15 * 60_000);
  }

  async function init() {
    applyAppLook(loadAppLookId());
    applyAppFont(loadAppFontId());
    loadLocalPrefs();
    bindEvents();

    // Support 1-tap magic login link: https://tv.glztech.com/#login=<invite_token>
    const hashParams = new URLSearchParams(location.hash.replace(/^#/, ""));
    const magicToken = hashParams.get("login");
    if (magicToken) {
      history.replaceState(null, "", location.pathname);
      try {
        await loginWithPayload({ inviteToken: magicToken });
        await bootSignedIn();
        return;
      } catch (err) {
        clearSessionAndShowAuth(err.message || "Magic login link is invalid or expired.");
        return;
      }
    }

    restoreSession();
    if (state.sessionToken) {
      await bootSignedIn();
    } else {
      clearSessionAndShowAuth();
    }
  }

  init();
}
