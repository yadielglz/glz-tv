import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import {
  resolveEffectiveLocation,
  filterGuideChannels,
  buildTickerSlides,
  isBreakingHeadline,
  tickerItemHead,
  tickerSection,
  tickerSubsection,
  tickerBumperTitle,
  tickerBumperPhase,
  tickerRibbon,
  stepHeld,
  parseRoadShield,
  roadSignFor,
  roadDisplayName,
  locationStateCode,
  lineupHasPuertoRico,
  findDirectChannelForGame,
  buildStreamPlaybackUrl,
  projectProgramsToTimeline,
  resolveGuideLayoutMode,
  stepSurferIndex,
  findBestSpatialCandidate,
  remoteKey,
  canonicalChannelKey,
  formatResumeTime,
  resolveEpgCategoryBucket,
  getEpgBadges,
  parseSeriesMetadata,
  groupMoviesCatalog,
  resolveLivePresentation
} from "../public/tv/tv.js";

test("resolveEffectiveLocation lets GlzHub always override local location", () => {
  assert.equal(resolveEffectiveLocation("San Juan", "Miami"), "San Juan");
  assert.equal(resolveEffectiveLocation("", "Miami"), "Miami");
  assert.equal(resolveEffectiveLocation("   ", "   ", "Orlando"), "Orlando");
});

test("filterGuideChannels filters by category, favorites, and search query", () => {
  const channels = [
    { key: "p1:1", title: "ESPN HD", group: "Sports", metadata: { tvg_chno: "206" }, nowPlaying: { title: "SportsCenter" } },
    { key: "p1:2", title: "CNN", group: "News", metadata: { tvg_chno: "202" }, nowPlaying: { title: "World News" } },
    { key: "p1:3", title: "NFL RedZone", group: "Sports", metadata: { tvg_chno: "211" }, nowPlaying: { title: "Sunday Whiparound" } }
  ];
  const favs = new Set(["p1:1"]);

  assert.equal(filterGuideChannels(channels, { category: "Sports" }).length, 2);
  assert.equal(filterGuideChannels(channels, { category: "FAVORITES", favorites: favs }).length, 1);
  assert.equal(filterGuideChannels(channels, { query: "sportscenter" })[0].key, "p1:1");
  assert.equal(filterGuideChannels(channels, { query: "202" })[0].key, "p1:2");
});

test("findDirectChannelForGame matches Live Event teams first and broadcast network second", () => {
  const channels = [
    { key: "ev:1", title: "NBA: Celtics vs Heat", isLiveEvent: true },
    { key: "p1:2", title: "ESPN HD", isLiveEvent: false }
  ];
  const gameWithEvent = {
    away: { name: "Celtics", abbr: "BOS" },
    home: { name: "Heat", abbr: "MIA" },
    broadcast: "ESPN"
  };
  const gameNetworkOnly = {
    away: { name: "Lakers", abbr: "LAL" },
    home: { name: "Nuggets", abbr: "DEN" },
    broadcast: "ESPN"
  };

  assert.equal(findDirectChannelForGame(gameWithEvent, channels)?.key, "ev:1");
  assert.equal(findDirectChannelForGame(gameNetworkOnly, channels)?.key, "p1:2");
});

test("buildStreamPlaybackUrl auto-proxies http:// streams and preserves direct https:// unless forced", () => {
  const httpProxied = buildStreamPlaybackUrl("http://iptv.example.com/live/123.m3u8", "tok_abc");
  assert.ok(httpProxied.startsWith("/api/v1/web/stream?token=tok_abc&u="));

  const httpsDirect = buildStreamPlaybackUrl("https://cdn.example.com/live/123.m3u8", "tok_abc");
  assert.equal(httpsDirect, "https://cdn.example.com/live/123.m3u8");

  const httpsForced = buildStreamPlaybackUrl("https://cdn.example.com/live/123.m3u8", "tok_abc", true);
  assert.ok(httpsForced.startsWith("/api/v1/web/stream?token=tok_abc&u="));
});

test("ticker order: live games first and between sections, news (local 4, national 4, PR 3), weather, traffic, then the other scores", () => {
  const mk = (scope, n, lang = "en") => Array.from({ length: n }, (_, i) => ({ title: `${scope} story ${i}`, source: "S", scope, lang }));
  const headlines = [...mk("local", 6), ...mk("national", 6), ...mk("pr", 5, "es")];
  const games = [
    { id: "a", league: "NHL", away: { abbr: "NSH", score: "0" }, home: { abbr: "NYR", score: "0" }, isLive: true, statusText: "1st" },
    { id: "b", league: "NBA", away: { abbr: "LAL", score: "" }, home: { abbr: "ORL", score: "" }, statusText: "10:00 PM" },
    { id: "c", league: "NFL", away: { abbr: "DAL", score: "21" }, home: { abbr: "PHI", score: "24" }, isFinal: true, statusText: "Final" }
  ];
  const weather = { location: "Orlando", stateCode: "FL", temp: 63, feelsLike: 61, humidity: 70, windMph: 8, code: 3, forecast: [{ day: "SAT", code: 1, high: 72, low: 56 }] };
  const trafficIncidents = [{ road: "SR-528", summary: "Lane closed", severity: "MODERATE" }];

  const slides = buildTickerSlides({ games, weather, trafficIncidents, headlines, includePuertoRico: true });
  const tags = slides.map((s) => `${s.category}|${s.sub}`);
  assert.equal(tags[0], "SPORTS|NHL", "a live game opens the loop");
  assert.equal(tags.filter((t) => t === "NEWS|LOCAL").length, 4);
  assert.equal(tags.filter((t) => t === "NEWS|NATIONAL").length, 4);
  assert.equal(tags.filter((t) => t === "NEWS|PUERTO RICO").length, 3);
  const firstIdx = (prefix) => tags.findIndex((t) => t.startsWith(prefix));
  assert.ok(firstIdx("NEWS|LOCAL") < firstIdx("NEWS|NATIONAL"));
  assert.ok(firstIdx("NEWS|PUERTO RICO") < firstIdx("WEATHER|NOW"));
  assert.ok(firstIdx("WEATHER|5-DAY") < firstIdx("TRAFFIC|"));
  // The live game comes back between news/weather and weather/traffic; the finished and later games close the loop.
  assert.deepEqual(slides.filter((s) => s.type === "game").map((s) => s.league), ["NHL", "NHL", "NHL", "NFL", "NBA"]);
  assert.deepEqual(slides.filter((s) => s.type === "game").map((s) => Boolean(s.quick)), [false, true, true, false, false]);
  assert.ok(!slides.some((s) => s.type === "brand"), "no logo slide when there is something to show");
  const nhl = slides.find((s) => s.type === "game" && s.league === "NHL");
  assert.deepEqual([nhl.category, nhl.sub, nhl.third.label, nhl.third.live], ["SPORTS", "NHL", "LIVE", true]);
  assert.equal(slides.find((s) => s.type === "news").third, null);
  const breakingNews = buildTickerSlides({
    headlines: [{ title: "BREAKING: Tornado warning in Tampa", source: "WFLA", scope: "local" }],
    weather: { location: "Tampa, FL", temp: 72, code: 95, alerts: ["Tornado Warning"], forecast: [] },
    trafficIncidents: [{ road: "I-4", summary: "Crash on I-4", event: "Crash", severity: "MAJOR" }],
    options: { showSports: false, showFlights: false }
  });
  assert.equal(breakingNews.find((s) => s.type === "news").third.label, "BREAKING");
  assert.equal(breakingNews.find((s) => s.type === "weather_now").fourth.label, "ALERT");
  assert.equal(breakingNews.find((s) => s.type === "traffic").fourth.label, "CRASH");
  assert.deepEqual(breakingNews.slice(0, 2).map((s) => [s.type, s.priority]), [["news", true], ["weather_now", true]], "alerts open the loop");
  assert.equal(breakingNews.filter((s) => s.type === "news").length, 1, "an alert is moved, not repeated");
  const siteSlides = buildTickerSlides({
    headlines,
    siteInfo: { wifiName: "GLZ-Guest", wifiInstructions: "pass123", welcomeMessage: "Pool closes at 9" },
    options: { showSports: false, showWeather: false, showTraffic: false, showFlights: false }
  });
  assert.ok(siteSlides.length > 0 && siteSlides.every((s) => s.category === "NEWS"), "the ticker has no INFO section");
  assert.ok(!/pass123|Pool closes/.test(JSON.stringify(siteSlides)), "no guest Wi-Fi or property message on the ticker");
  assert.ok(slides.filter((s) => s.type !== "brand").every((s) => s.durationMs >= 3500 && s.durationMs <= (s.type === "weather_week" ? 7000 : 5000)), "dynamic slide pacing");
  const week = slides.filter((s) => s.sub === "5-DAY");
  assert.equal(week.length, 1, "the 5-day forecast is one slide");
  assert.equal(week[0].days.length, 1);
  assert.equal(slides.find((s) => s.type === "traffic").third.shield.kind, "fl-toll");

  const noPr = buildTickerSlides({ headlines, includePuertoRico: false, options: { showSports: false, showWeather: false, showTraffic: false } });
  assert.ok(!noPr.some((s) => s.sub === "PUERTO RICO"), "PR news only when the lineup has PR channels");
  const next = buildTickerSlides({ headlines, cycle: 1, options: { showSports: false, showWeather: false, showTraffic: false } });
  assert.notEqual(next.find((s) => s.sub === "LOCAL").headline.title, slides.find((s) => s.sub === "LOCAL").headline.title, "next loop shows the next articles");

  const allOff = buildTickerSlides({ games, weather, trafficIncidents, headlines, options: { showSports: false, showWeather: false, showTraffic: false, showNews: false } });
  assert.deepEqual(allOff.map((s) => s.type), ["brand"]);
});

test("road shields: Interstate, US, Florida (toll), Georgia, Texas/Virginia/Puerto Rico drawn shapes", () => {
  assert.equal(parseRoadShield("I-4").kind, "interstate");
  assert.match(parseRoadShield("I-275").src, /interstate_3/);
  assert.equal(parseRoadShield("US-192").kind, "us");
  assert.equal(parseRoadShield("SR-528", "FL").kind, "fl-toll");
  assert.equal(parseRoadShield("SR-50", "FL").kind, "fl");
  assert.match(parseRoadShield("SR-436", "FL").src, /fl_3/);
  assert.equal(parseRoadShield("GA-400").kind, "ga");
  assert.equal(parseRoadShield("SR-7", "VA").shape, "escutcheon");
  assert.equal(parseRoadShield("PR-22").shape, "rounded");
  assert.equal(parseRoadShield("Main St"), null);
  assert.deepEqual(roadSignFor("CR557", "FL"), { kind: "green", label: "CR 557" });
  assert.deepEqual(roadSignFor("Osceola Pkwy", "FL"), { kind: "green", label: "OSCEOLA PKWY" });
  assert.equal(roadSignFor("I-4", "FL").kind, "interstate");
  assert.equal(roadSignFor("", "FL"), null);
  assert.equal(roadDisplayName("I-4"), "INTERSTATE 4");
  assert.equal(roadDisplayName("US-192"), "US HIGHWAY 192");
  assert.equal(roadDisplayName("SR528"), "STATE ROAD 528");
  assert.equal(roadDisplayName("CR557"), "COUNTY ROAD 557");
  assert.equal(roadDisplayName("Osceola Pkwy"), null);
  // Travel times get their own sub-category, ahead of incidents
  const tt = buildTickerSlides({
    weather: { location: "Haines City, FL", temp: 70, code: 0 },
    trafficIncidents: [
      { road: "I-4", summary: "Crash", severity: "MAJOR", area: "ChampionsGate" },
      { road: "I-4", kind: "travel", route: "US-27 → Disney", minutes: 25, delayMinutes: 5, summary: "US-27 → Disney · 25 min (+5)", severity: "MODERATE" }
    ]
  }).filter((x) => x.category === "TRAFFIC").map((x) => x.sub);
  assert.deepEqual(tt, ["TRAVEL TIMES", "CHAMPIONSGATE"]);
  assert.equal(locationStateCode("Champions Gate, FL"), "FL");
  assert.equal(locationStateCode("San Juan, Puerto Rico"), "PR");
  assert.equal(lineupHasPuertoRico([{ group: "Local PR", title: "WAPA" }]), true);
  assert.equal(lineupHasPuertoRico([{ group: "Local MCO", title: "WESH" }]), false);
});

test("tv.glztech.com domain routing, PWA manifest, migration, and GLZ Hub Web Viewers UI are wired", () => {
  const wrangler = readFileSync(new URL("../wrangler.jsonc", import.meta.url), "utf8");
  assert.ok(wrangler.includes('"tv.glztech.com"'), "wrangler.jsonc should bind tv.glztech.com");
  assert.ok(wrangler.includes('"run_worker_first": true'), "wrangler.jsonc should enable run_worker_first for hostname routing");

  const migration = readFileSync(new URL("../supabase/migrations/033_web_viewers.sql", import.meta.url), "utf8");
  assert.ok(migration.includes("create table if not exists public.web_viewers"));
  assert.ok(migration.includes("create table if not exists public.web_sessions"));

  const hubHtml = readFileSync(new URL("../public/index.html", import.meta.url), "utf8");
  assert.ok(hubHtml.includes('href="https://tv.glztech.com"'), "GLZ Hub sidebar should link to tv.glztech.com");
  assert.ok(hubHtml.includes('id="webViewersView"'), "GLZ Hub should include Web Viewers management section");

  const tvHtml = readFileSync(new URL("../public/tv/index.html", import.meta.url), "utf8");
  assert.ok(tvHtml.includes('id="tvAuthUsername"'), "tv.glztech.com should use Username + PIN login");
  assert.ok(tvHtml.includes('apple-mobile-web-app-capable'), "tv.glztech.com should include iOS PWA meta tags");
  assert.ok(tvHtml.includes('mobile-bottom-nav'), "tv.glztech.com should include portrait iPhone bottom tab bar");

  const manifest = JSON.parse(readFileSync(new URL("../public/tv/manifest.json", import.meta.url), "utf8"));
  assert.equal(manifest.display, "standalone");
});

test("projectProgramsToTimeline clips programmes to the 2.5h DirecTV window with exact percentages", () => {
  const start = 1_700_000_000_000;
  const min = 60_000;
  const end = start + 150 * min; // 2.5 hours
  const progs = [
    { title: "Already Ended", start: start - 60 * min, stop: start },
    { title: "Ongoing Show", start: start - 15 * min, stop: start + 30 * min },
    { title: "Next Show", start: start + 30 * min, stop: start + 90 * min },
    { title: "Late Show", start: start + 90 * min, stop: start + 210 * min }
  ];
  const projected = projectProgramsToTimeline(progs, start, end);
  assert.equal(projected.length, 3);
  assert.equal(projected[0].title, "Ongoing Show");
  assert.equal(projected[0].leftPct, 0);
  assert.equal(projected[0].widthPct, 20); // 30 / 150
  assert.equal(projected[1].leftPct, 20);
  assert.equal(projected[1].widthPct, 40); // 60 / 150
  assert.equal(projected[2].leftPct, 60);
  assert.equal(projected[2].widthPct, 40); // clipped 60 / 150
});

test("stepSurferIndex wraps cleanly in both directions and findBestSpatialCandidate picks aligned D-pad neighbor", () => {
  assert.equal(stepSurferIndex(0, -1, 10), 9);
  assert.equal(stepSurferIndex(9, 1, 10), 0);
  assert.equal(stepSurferIndex(3, 1, 10), 4);

  const origin = { left: 100, top: 100, width: 100, height: 40 };
  const candidates = [
    { id: "right_aligned", rect: { left: 230, top: 100, width: 100, height: 40 } },
    { id: "right_far_below", rect: { left: 220, top: 300, width: 100, height: 40 } },
    { id: "down_aligned", rect: { left: 100, top: 170, width: 100, height: 40 } }
  ];
  assert.equal(findBestSpatialCandidate(origin, candidates, "right")?.id, "right_aligned");
  assert.equal(findBestSpatialCandidate(origin, candidates, "down")?.id, "down_aligned");
  assert.equal(findBestSpatialCandidate(origin, candidates, "left"), null);

  // At the end of a row, right stays put instead of jumping to the top bar.
  const topBar = [{ id: "weather", rect: { left: 500, top: -300, width: 60, height: 30 } }];
  assert.equal(findBestSpatialCandidate(origin, topBar, "right"), null);
  // A wider button right below comes before a narrow one further down.
  const rows = [
    { id: "wide", rect: { left: 20, top: 160, width: 180, height: 40 } },
    { id: "narrow", rect: { left: 100, top: 220, width: 100, height: 40 } }
  ];
  assert.equal(findBestSpatialCandidate(origin, rows, "down")?.id, "wide");
});

test("the Samsung remote's key codes are understood", () => {
  assert.equal(remoteKey({ keyCode: 10009, key: "XF86Back" }), "Escape");
  assert.equal(remoteKey({ keyCode: 427, key: "XF86RaiseChannel" }), "ChannelUp");
  assert.equal(remoteKey({ keyCode: 13, key: "Enter" }), "Enter");
  assert.equal(remoteKey({ keyCode: 38, key: "ArrowUp" }), "ArrowUp");
});

test("tv.css works on Samsung TVs from 2022 (Chrome 85)", () => {
  const css = readFileSync(new URL("../public/tv/tv.css", import.meta.url), "utf8").replace(/\/\*[\s\S]*?\*\//g, "");
  assert.doesNotMatch(css, /:is\(|:where\(|:has\(/, "one unknown selector drops the whole rule");
  assert.doesNotMatch(css, /[;{\s]inset:/, "use top, right, bottom and left");
  for (const [, selector] of css.matchAll(/([^{}]*:focus-visible[^{}]*)\{/g)) {
    assert.doesNotMatch(selector, /\.tv-focused|dpad-mode/, "the remote's focus ring needs a rule without :focus-visible");
  }
  const supports = css.indexOf("@supports (color: color-mix(");
  assert.ok(supports > 0);
  assert.doesNotMatch(css.slice(0, supports), /color-mix\(/, "color-mix() belongs in the @supports block, after a plain color");
  for (const [line] of css.matchAll(/[^\n]*\d+dvh;/g)) {
    const fallbacks = [line.replace("dvh", "vh"), line.replace("dvh", "%")];
    assert.ok(fallbacks.some((fallback) => css.includes(`${fallback}\n${line}`)), `${line.trim()} needs a vh or % line before it`);
  }
});

test("the Samsung app and Web TV use the same address and messages", () => {
  const app = readFileSync(new URL("../../samsung/main.js", import.meta.url), "utf8");
  const web = readFileSync(new URL("../public/tv/tv.js", import.meta.url), "utf8");
  assert.match(app, /SITE \+ "\/\?app=samsung"/);
  assert.match(web, /get\("app"\) === "samsung"/);
  for (const message of ["exit", "playing", "idle"]) {
    assert.ok(app.includes(`event.data.glztv === "${message}"`));
    assert.ok(web.includes(`"${message}"`));
  }
});

test("resolveGuideLayoutMode defaults to cards on mobile portrait and respects explicit user toggles", () => {
  assert.equal(resolveGuideLayoutMode(390, null), "cards");
  assert.equal(resolveGuideLayoutMode(720, null), "cards");
  assert.equal(resolveGuideLayoutMode(721, null), "grid");
  assert.equal(resolveGuideLayoutMode(1024, null), "grid");
  assert.equal(resolveGuideLayoutMode(390, "grid"), "grid");
  assert.equal(resolveGuideLayoutMode(1280, "cards"), "cards");
});

test("projectProgramsToTimeline projects a full 6-hour (12 x 30m) scrollable EPG window accurately", () => {
  const start = 1_700_000_000_000;
  const min = 60_000;
  const end = start + 360 * min; // 6 hours
  const progs = [
    { title: "News at 6", start, stop: start + 90 * min },
    { title: "Prime Movie", start: start + 90 * min, stop: start + 270 * min },
    { title: "Late Night", start: start + 270 * min, stop: start + 420 * min }
  ];
  const projected = projectProgramsToTimeline(progs, start, end);
  assert.equal(projected.length, 3);
  assert.equal(projected[0].leftPct, 0);
  assert.equal(projected[0].widthPct, 25);   // 90 / 360
  assert.equal(projected[1].leftPct, 25);
  assert.equal(projected[1].widthPct, 50);   // 180 / 360
  assert.equal(projected[2].leftPct, 75);
  assert.equal(projected[2].widthPct, 25);   // clipped 90 / 360
});

test("v1.51.2.10 adaptive EPG cards, bottom sheet, SVG mobile nav, cloud sync UI, Hub icon & pairing playlist are wired", () => {
  const tvHtml = readFileSync(new URL("../public/tv/index.html", import.meta.url), "utf8");
  assert.ok(tvHtml.includes('id="epgModeToggle"'), "index.html should include Cards | Grid toggle");
  assert.ok(tvHtml.includes('id="epgDetailSheet"'), "index.html should include EPG detail bottom sheet");
  assert.ok(tvHtml.includes('id="navIndicator"'), "index.html should include animated desktop nav indicator");
  assert.ok(tvHtml.includes("mob-tab-ico"), "index.html should include inline SVG icons in mobile bottom nav");
  assert.ok(tvHtml.includes("?v=1.53.4.25"), "index.html should bust CSS/JS caches for 1.53.4.25");
  assert.ok(tvHtml.includes('id="homeContinueBlock"'), "index.html should include Continue Watching home rail");
  assert.ok(tvHtml.includes('id="reminderBanner"'), "index.html should include live Show Reminder banner");
  assert.ok(tvHtml.includes('id="epgBannerRemindBtn"'), "index.html should include EPG banner Remind Me toggle");
  assert.ok(tvHtml.includes('id="epgSheetRemindBtn"'), "index.html should include EPG bottom sheet Remind Me toggle");
  assert.ok(tvHtml.includes('id="osdRestartBtn"'), "index.html should include VOD Restart from beginning button");

  const tvCss = readFileSync(new URL("../public/tv/tv.css", import.meta.url), "utf8");
  assert.ok(tvCss.includes("100dvh"), "tv.css should use dynamic viewport height for mobile browsers");
  assert.ok(tvCss.includes(".dtv-epg-scroller"), "tv.css should style sticky internal EPG scroll container");
  assert.ok(tvCss.includes(".epg-card"), "tv.css should style mobile On Now + Up Next EPG cards");
  assert.ok(tvCss.includes("prefers-reduced-motion"), "tv.css should respect reduced motion accessibility setting");

  const hubHtml = readFileSync(new URL("../public/index.html", import.meta.url), "utf8");
  assert.ok(hubHtml.includes('glzhub_icon_192.png'), "GLZ Hub should use the new brand icon");
  assert.ok(hubHtml.includes('id="pairDialog"'), "Pair a TV should be a modal dialog triggered from Devices");
  assert.ok(!hubHtml.includes('id="pairView"'), "Legacy standalone pairView page should be removed");
  assert.ok(!hubHtml.includes('id="liveView"'), "Legacy built-in liveView player should be removed");
  assert.ok(!hubHtml.includes('id="epgView"'), "Standalone epgView should be merged into Playlist Studio");
  assert.ok(!hubHtml.includes('id="playlistItemsSection"'), "Duplicate channel list inside playlistDialog should be removed");
  assert.ok(hubHtml.includes('id="studioTabEpg"'), "Playlist Studio should include the merged EPG Guide tab");
  assert.ok(hubHtml.includes('id="studioPublishAllEpgBtn"'), "Publish All EPGs should live in the Studio header");
  assert.ok(hubHtml.includes('id="epgSyncMasterBtn"'), "EPG Guide tab should provide 1-click Sync Master EPG");
  assert.ok(hubHtml.includes('id="epgSourcesDrawer"'), "Custom XMLTV URLs should live inside the collapsible Sources drawer");
  assert.ok(hubHtml.includes('data-epg-match-filter="unmatched"'), "EPG Guide tab should provide an Unmatched-only filter");
  assert.ok(hubHtml.includes('id="pairPlaylist"'), "GLZ Hub pairing form should require selecting a TV playlist");
  assert.ok(hubHtml.includes('id="pairBoxGroup"'), "GLZ Hub pairing form should offer optional box group selection");
  assert.deepEqual([...hubHtml.matchAll(/class="nav" type="button" data-section="(\w+)"/g)].map((match) => match[1]),
    ["tvs", "channels", "library", "viewers", "settings"], "The Hub has five sections");
  assert.ok(!hubHtml.includes('id="guideDialog"'), "Dead guideDialog modal should be removed from GLZ Hub");

  const hubCss = readFileSync(new URL("../public/styles.css", import.meta.url), "utf8");
  assert.ok(hubCss.includes(".col-callsign-desktop"), "Desktop Callsign column should collapse cleanly on smaller screens");
  assert.match(hubCss, /@media \(max-width: 768px\)[\s\S]*\.rail \{\s*position: fixed/, "The sections become a bar at the bottom on phones");

  const syncMigration = readFileSync(new URL("../supabase/migrations/036_subscriber_sync.sql", import.meta.url), "utf8");
  assert.ok(syncMigration.includes("create table if not exists public.subscriber_sync_state"));
});

test("canonicalChannelKey and formatResumeTime normalize cross-platform sync keys and VOD timestamps", () => {
  assert.equal(canonicalChannelKey({ key: "p1:1", title: "ESPN HD", metadata: { tvg_id: "ESPN.us" } }), "espn.us");
  assert.equal(canonicalChannelKey({ key: "p1:2", title: "CNN News" }), "cnn news");
  assert.equal(formatResumeTime(65), "1:05");
  assert.equal(formatResumeTime(3665), "1:01:05");

  const channels = [
    { key: "p1:1", title: "ESPN HD", group: "Sports", metadata: { tvg_id: "ESPN.us", tvg_chno: "206" } },
    { key: "p1:2", title: "CNN", group: "News", metadata: { tvg_chno: "202" } }
  ];
  const cloudFavs = new Set(["espn.us"]);
  const filtered = filterGuideChannels(channels, { category: "FAVORITES", favorites: cloudFavs });
  assert.equal(filtered.length, 1);
  assert.equal(filtered[0].key, "p1:1");
});

test("resolveLivePresentation keeps live stream alive as Guide backdrop or floating PiP across tabs", () => {
  assert.equal(resolveLivePresentation({ playerOpen: true, liveStreamActive: true, activeTab: "guide" }), "fullscreen");
  assert.equal(resolveLivePresentation({ playerOpen: false, liveStreamActive: true, activeTab: "guide" }), "backdrop");
  assert.equal(resolveLivePresentation({ playerOpen: false, liveStreamActive: true, activeTab: "home" }), "pip");
  assert.equal(resolveLivePresentation({ playerOpen: false, liveStreamActive: true, activeTab: "movies" }), "pip");
  assert.equal(resolveLivePresentation({ playerOpen: false, liveStreamActive: true, activeTab: "sports" }), "pip");
  assert.equal(resolveLivePresentation({ playerOpen: false, liveStreamActive: false, activeTab: "guide" }), "hidden");
});

test("resolveEpgCategoryBucket and getEpgBadges classify broadcast categories and LIVE/NEW/HD/4K pills", () => {
  assert.equal(resolveEpgCategoryBucket("NBA Basketball", "Sports"), "sports");
  assert.equal(resolveEpgCategoryBucket("Feature Film", "HBO"), "movies");
  assert.equal(resolveEpgCategoryBucket("Breaking News", "CNN"), "news");
  assert.equal(resolveEpgCategoryBucket("Animated", "Kids"), "kids");
  assert.equal(resolveEpgCategoryBucket("Comedy", "Local"), "entertainment");
  assert.equal(resolveEpgCategoryBucket("", ""), "general");

  const badges = getEpgBadges(
    { title: "NBA Finals 4K", category: "Sports", isNew: true, isLive: true, start: Date.now() - 1000, stop: Date.now() + 60_000 },
    { title: "ESPN HD", group: "Sports" }
  );
  assert.equal(badges.bucket, "sports");
  assert.equal(badges.isLive, true);
  assert.equal(badges.isNew, true);
  assert.equal(badges.quality, "4K");
});

test("parseSeriesMetadata and groupMoviesCatalog organize Hero, Continue Watching, Series seasons/episodes, and Genre rails", () => {
  const sxe = parseSeriesMetadata({ title: "Andor S01E03 - Reckoning" });
  assert.equal(sxe.isEpisode, true);
  assert.equal(sxe.seriesTitle, "Andor");
  assert.equal(sxe.season, 1);
  assert.equal(sxe.episode, 3);
  assert.equal(sxe.episodeTitle, "Reckoning");

  const verbose = parseSeriesMetadata({ title: "The Bear - Season 2 Episode 6 - Fishes" });
  assert.equal(verbose.isEpisode, true);
  assert.equal(verbose.seriesTitle, "The Bear");
  assert.equal(verbose.season, 2);
  assert.equal(verbose.episode, 6);

  const catalog = groupMoviesCatalog([
    { id: "m1", title: "Dune", genres: ["Sci-Fi", "Action"], backdrop_url: "https://img.example/dune.jpg", release_year: 2024 },
    { id: "m2", title: "Heat", genres: ["Action"], release_year: 1995 },
    { id: "e1", title: "Andor S01E01 - Kassa", genres: ["Sci-Fi"] },
    { id: "e2", title: "Andor S01E02 - That Would Be Me", genres: ["Sci-Fi"] },
    { id: "e3", title: "Andor S02E01 - Premiere", genres: ["Sci-Fi"] }
  ], {
    m2: { positionSec: 420, durationSec: 3600, updatedAt: 9000 }
  });

  assert.equal(catalog.featured?.id, "m1");
  assert.equal(catalog.continueWatching.length, 1);
  assert.equal(catalog.continueWatching[0].id, "m2");
  assert.equal(catalog.series.length, 1);
  assert.equal(catalog.series[0].title, "Andor");
  assert.equal(catalog.series[0].seasonCount, 2);
  assert.equal(catalog.series[0].episodeCount, 3);
  assert.ok(catalog.allGenres.includes("SERIES"));
  assert.ok(catalog.genreRails.some((r) => r.genre === "Action" && r.items.length === 2));
});

test("Continuous live playback, Color-Coded EPG, and Movies Hero/Series markup & CSS are wired", () => {
  const tvHtml = readFileSync(new URL("../public/tv/index.html", import.meta.url), "utf8");
  assert.ok(tvHtml.includes('id="miniPipChrome"'));
  assert.ok(tvHtml.includes('id="osdGuideViewBtn"'));
  assert.ok(tvHtml.includes('id="epgReturnLiveBtn"'));
  assert.ok(tvHtml.includes('id="epgBannerArt"'));
  assert.ok(tvHtml.includes('id="epgSheetArt"'));
  assert.ok(tvHtml.includes('id="moviesHero"'));
  assert.ok(tvHtml.includes('id="moviesRails"'));
  assert.ok(tvHtml.includes('id="seriesModal"'));

  const tvCss = readFileSync(new URL("../public/tv/tv.css", import.meta.url), "utf8");
  assert.ok(tvCss.includes(".player-overlay.is-backdrop"));
  assert.ok(tvCss.includes(".player-overlay.is-pip"));
  assert.ok(tvCss.includes('data-epg-cat="sports"'));
  assert.ok(tvCss.includes(".movies-hero"));
  assert.ok(tvCss.includes(".series-modal-card"));
});






test("busy nights: each ticker pass caps games per league so Weather and Traffic still come around", () => {
  const mk = (league, n) => Array.from({ length: n }, (_, i) => ({
    league, away: { abbr: `A${i}`, score: "1" }, home: { abbr: `H${i}`, score: "2" }, isLive: true, statusText: "LIVE", id: `${league}-${i}`
  }));
  const games = [...mk("NCAAF", 20), ...mk("NBA", 12), ...mk("NHL", 9)];
  const weather = { location: "Orlando", temp: 63, code: 3, forecast: [{ day: "SAT", code: 1, high: 70, low: 55 }] };
  const trafficIncidents = [{ road: "I-4", summary: "Crash", severity: "MAJOR" }];
  const pass = (cycle) => buildTickerSlides({ games, weather, trafficIncidents, options: {}, cycle });

  const first = pass(0);
  const gameSlides = first.filter((s) => s.type === "game" && !s.quick); // quick = a live game shown again between sections
  assert.ok(gameSlides.length <= 18, "at most 6 games per league per pass");
  assert.ok(first.some((s) => s.category === "WEATHER"), "weather is in every pass");
  assert.ok(first.some((s) => s.type === "traffic"), "traffic is in every pass");
  const loopMs = first.reduce((sum, s) => sum + s.durationMs, 0);
  assert.ok(loopMs < 120_000, `a full pass stays under 2 minutes (was ${loopMs}ms)`);

  // Later passes continue with the other games, so every game still gets shown.
  const seen = new Set();
  for (let c = 0; c < 4; c++) for (const s of pass(c)) if (s.type === "game") seen.add(s.game.id);
  assert.equal(seen.size, games.length);
});

test("crawl: a chip when the section changes, a label only when the data doesn't already say it", () => {
  const news = (sub, third = null) => ({ type: "news", category: "NEWS", sub, third });
  const game = (sub, live) => ({ type: "game", category: "SPORTS", sub, third: { label: live ? "LIVE" : "FINAL", live } });
  const local = news("LOCAL");
  assert.deepEqual(tickerItemHead(local, null), { chip: "NEWS", label: { label: "LOCAL" } });
  assert.deepEqual(tickerItemHead(local, local), { chip: "", label: null }, "LOCAL is said once per run");
  assert.deepEqual(tickerItemHead(news("NATIONAL"), local), { chip: "", label: { label: "NATIONAL" } });
  assert.deepEqual(tickerItemHead(news("LOCAL", { label: "BREAKING" }), local).label, { label: "BREAKING", tone: "major" });
  assert.deepEqual(tickerItemHead(game("NBA", false), game("NFL", true)), { chip: "NBA", label: null }, "FINAL is shown once, in the score line");
  assert.equal(tickerItemHead(game("NBA", true), game("NBA", true)).label.live, true);
  assert.deepEqual(tickerItemHead({ type: "brand", category: "", sub: "" }), { chip: "", label: null });
});

test("flight slides: one overhead and one airport-board flight per loop, alerts first, after traffic and before the closing scores", () => {
  const flights = [
    { kind: "overhead", flight: "DAL1452", distanceMi: 6, bearing: "NE", origin: "ATL", destination: "MCO", altitudeFt: 12400, trend: "DESCENDING" },
    { kind: "overhead", flight: "JBU9", distanceMi: 2, bearing: "" },
    { kind: "departure", flight: "B6 1123", airport: "MCO", time: "3:45 PM", destination: "SJU", destinationCity: "San Juan", status: "ON TIME" },
    { kind: "arrival", flight: "AA 55", airport: "MCO", time: "3:10 PM", origin: "MIA", status: "LANDED" }
  ];
  const games = [{ id: "a", league: "NFL", away: { abbr: "BUF", score: "24" }, home: { abbr: "MIA", score: "17" }, isLive: true, statusText: "Q3 8:42" }];
  const weather = { location: "Haines City, FL", stateCode: "FL", temp: 78, feelsLike: 81, humidity: 60, windMph: 8, code: 0, forecast: [] };
  const trafficIncidents = [{ road: "I-4", summary: "Crash", severity: "MAJOR" }];
  const slides = buildTickerSlides({ games, weather, trafficIncidents, flights });
  const tags = slides.map((s) => `${s.category}|${s.sub}`);
  const first = (p) => tags.findIndex((t) => t.startsWith(p));
  assert.ok(first("TRAFFIC|") < first("FLIGHTS|"));
  assert.deepEqual(tags.filter((t) => t.startsWith("FLIGHTS|")), ["FLIGHTS|OVERHEAD", "FLIGHTS|MCO DEPARTURES"]);
  const dal = slides.find((s) => s.flight?.flight === "DAL1452");
  assert.equal(dal.third.label, "6 MI NE");
  const second = buildTickerSlides({ games, weather, trafficIncidents, flights, cycle: 1 }).filter((s) => s.type === "flight");
  assert.deepEqual(second.map((s) => s.flight.flight), ["JBU9", "AA 55"], "the next loop shows the next flights");
  assert.equal(second[0].third.label, "2 MI");
  const stop = buildTickerSlides({ games, flights: [...flights, { kind: "departure", flight: "MCO", airport: "MCO", airline: "FAA NAS", status: "GROUND STOP" }] });
  assert.equal(stop[0].flight.status, "GROUND STOP", "a ground stop opens the loop");
  assert.equal(slides.find((s) => s.flight?.flight === "B6 1123").third.label, "3:45 PM");
  const off = buildTickerSlides({ games, weather, trafficIncidents, flights, options: { showFlights: false } });
  assert.equal(off.filter((s) => s.category === "FLIGHTS").length, 0, "Show Flights off hides the section");
});

test("bluebird: Web TV top bar has a LIVE tab (no pill) and a Show Flights ticker setting", () => {
  const tvHtml = readFileSync(new URL("../public/tv/index.html", import.meta.url), "utf8");
  assert.match(tvHtml, /id="navLiveTab"[^>]*class|class="nav-tab nav-live-tab[^"]*" id="navLiveTab"/);
  assert.ok(tvHtml.includes('id="setShowFlightsBtn"'));
  const css = readFileSync(new URL("../public/tv/tv.css", import.meta.url), "utf8");
  for (const sel of [".mini-pip-live", ".btn-live-return", ".movies-meta-pill"]) {
    const block = css.slice(css.indexOf(`${sel} {`), css.indexOf("}", css.indexOf(`${sel} {`)));
    assert.ok(!block.includes("999px"), `${sel} is no longer a pill`);
  }
});

test("bluebird 1.52.1.20: normalizeViewerSettings supports showFlights & showNews, Hub & Web TV OSD/Home parity wired", async () => {
  const ts = (await import("typescript")).default;
  const transpile = (s) => ts.transpileModule(s, { compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.ESNext } }).outputText;
  const uri = (s) => "data:text/javascript;base64," + Buffer.from(s).toString("base64");
  const youtubeUri = uri(transpile(readFileSync(new URL("../src/youtube.ts", import.meta.url), "utf8")));
  const syncUri = uri(transpile(readFileSync(new URL("../src/subscriber-sync.ts", import.meta.url), "utf8")));
  const webTv = await import(uri(transpile(readFileSync(new URL("../src/web-tv.ts", import.meta.url), "utf8")).replace('"./youtube"', JSON.stringify(youtubeUri)).replace('"./subscriber-sync"', JSON.stringify(syncUri))));

  const defaults = webTv.normalizeViewerSettings({}, true, false);
  assert.equal(defaults.showFlights, true);
  assert.equal(defaults.showNews, true);
  const disabled = webTv.normalizeViewerSettings({ showFlights: false, showNews: false }, true, false);
  assert.equal(disabled.showFlights, false);
  assert.equal(disabled.showNews, false);
  const snake = webTv.normalizeViewerSettings({ show_flights: false, show_news: false }, true, false);
  assert.equal(snake.showFlights, false);
  assert.equal(snake.showNews, false);

  const hubHtml = readFileSync(new URL("../public/index.html", import.meta.url), "utf8");
  assert.ok(hubHtml.includes('id="wvShowFlights"'), "Hub Web Viewer form should include Ticker: Flights checkbox");
  assert.ok(hubHtml.includes('id="wvShowNews"'), "Hub Web Viewer form should include Ticker: News checkbox");

  const tvHtml = readFileSync(new URL("../public/tv/index.html", import.meta.url), "utf8");
  for (const marker of ["bb-player-osd", "bb-osd-strip", "homeOnNowEyebrow", "homeHeroTitle", "homeLeagueFilter", "homeNextScoreRow", "osdTimeLeft"]) {
    assert.ok(tvHtml.includes(marker), `Web TV index.html should include ${marker}`);
  }

  const tvCss = readFileSync(new URL("../public/tv/tv.css", import.meta.url), "utf8");
  assert.ok(/\.player-osd\.bb-player-osd \{[^}]*justify-content: flex-end;/.test(tvCss), "Web TV OSD should dock at bottom");
  assert.ok(tvCss.includes(".bb-cell-btn"), "Web TV Home should style squared cell buttons");
  const epgPillStart = tvCss.indexOf(".epg-pill {");
  const epgPillBlock = tvCss.slice(epgPillStart, tvCss.indexOf("}", epgPillStart));
  assert.ok(!epgPillBlock.includes("999px"), ".epg-pill should not use pill radius");
  assert.ok(epgPillBlock.includes("4px"), ".epg-pill should use 4px radius");
});

test("1.53: only real alerts are tagged BREAKING", () => {
  for (const title of ["BREAKING: Tornado warning in Tampa", "Breaking news: bridge closed", "Hurricane warning issued for Miami", "Amber Alert issued in Orange County", "Governor declares state of emergency", "Mandatory evacuations begin in Lee County"]) {
    assert.equal(isBreakingHeadline(title), true, title);
  }
  for (const title of ["New restaurant alert: 5 spots to try", "Warning signs of a slowing economy", "Retired hurricane hunter honored", "Hurricanes beat Panthers 4-2", "Breaking down the Magic's big win", "Emergency room wait times drop", ""]) {
    assert.equal(isBreakingHeadline(title), false, title);
  }
});

test("1.53: one pinned ribbon; items carry their own label on the crawl", () => {
  const slides = buildTickerSlides({
    games: [{ id: "a", league: "NFL", away: { abbr: "BUF", score: "24" }, home: { abbr: "MIA", score: "17" }, isLive: true }],
    weather: { location: "Orlando, FL", temp: 78, code: 1, forecast: [{ date: "2026-12-23", code: 1, high: 80, low: 60 }] },
    trafficIncidents: [
      { road: "SR-408", area: "Orlando", event: "Crash", severity: "MAJOR", summary: "Crash" },
      { road: "I-4", kind: "travel", route: "US-27 → Disney", minutes: 25, delayMinutes: 5 }
    ],
    headlines: [{ scope: "local", title: "City approves plan" }, { scope: "national", title: "BREAKING: Big story" }],
    flights: [{ kind: "overhead", flight: "DL1", distanceMi: 3 }]
  });
  const label = (s) => { const l = tickerItemHead(s).label; return `${tickerSection(s)}|${l?.shield ? l.shield.num : l?.label}`; };
  assert.deepEqual([...new Set(slides.map(label))], [
    "NEWS|BREAKING", "NFL|LIVE", "NEWS|LOCAL", "WEATHER|ORLANDO", "WEATHER|5-DAY", "TRAFFIC|undefined", "FLIGHTS|OVERHEAD"
  ]);
});

test("traffic: the ribbon goes to city and road sign, and each item stands still to be read", () => {
  const shield = { kind: "interstate", num: "4" };
  const traffic = { type: "traffic", category: "TRAFFIC", sub: "FOUR CORNERS", incident: { severity: "MAJOR" }, third: { shield } };
  assert.deepEqual(tickerRibbon(traffic), ["FOUR CORNERS", { shield }]);
  assert.deepEqual(tickerRibbon({ ...traffic, third: null }), ["FOUR CORNERS", null]);
  assert.deepEqual(tickerRibbon({ ...traffic, sub: "ORLANDO", third: null, incident: { severity: "CLEAR" } }), ["TRAFFIC", { label: "ORLANDO" }]);
  assert.deepEqual(tickerRibbon({ type: "news", category: "NEWS", sub: "LOCAL" }), ["NEWS", { label: "LOCAL" }]);
  const read = (opts) => { const held = {}; let ms = 0; while (!held.done && ms < 60_000) { stepHeld(held, { dt: 16, distance: 3, ...opts }); ms += 16; } return { ms, ...held }; };
  const short = read({});
  assert.ok(short.ms > 4800 && short.ms < 5100 && short.crawl === 0 && short.push === 1);
  const long = read({ overflow: 300 });
  assert.equal(long.crawl, 300, "a long one crawls to its end");
  assert.ok(long.ms > 5400 && long.ms < 6000);
  assert.equal(stepHeld({}, { dt: 16, distance: 3, still: true }).push, 1, "reduced motion doesn't slide");
});

test("a bumper announces a new section, and only a new section", () => {
  const traffic = { type: "traffic", category: "TRAFFIC", sub: "ORLANDO" };
  const game = (sub) => ({ type: "game", category: "SPORTS", sub });
  assert.equal(tickerBumperTitle(traffic, game("NCAAF")), "COLLEGE FOOTBALL");
  assert.equal(tickerBumperTitle(game("NFL"), traffic), "TRAFFIC");
  assert.equal(tickerBumperTitle(traffic, { ...traffic, sub: "TRAVEL TIMES" }), null);
  assert.equal(tickerBumperTitle(undefined, traffic), null, "not on the first item");
  assert.deepEqual([0, 200, 700, 1200, 1500].map((ms) => tickerBumperPhase(ms).covered), [false, false, true, false, false]);
  assert.equal(tickerBumperPhase(700).wipe, 1);
  assert.equal(tickerBumperPhase(700).fold, 0);
  assert.ok(tickerBumperPhase(1450).done);
});

test("the pinned ribbon names the section and its sub-section", () => {
  const ribbon = (slide) => { const s = tickerSubsection(slide); return [tickerSection(slide), s?.label, s?.tone].filter(Boolean).join("|"); };
  assert.equal(ribbon({ type: "game", category: "SPORTS", sub: "NBA", third: { label: "FINAL" } }), "NBA|FINAL");
  assert.equal(ribbon({ type: "news", category: "NEWS", sub: "LOCAL", third: null }), "NEWS|LOCAL");
  assert.equal(ribbon({ type: "news", category: "NEWS", sub: "LOCAL", third: { label: "BREAKING" } }), "NEWS|BREAKING|major");
  assert.equal(ribbon({ type: "weather_now", category: "WEATHER", sub: "NOW", third: { label: "ORLANDO" } }), "WEATHER|ORLANDO");
  assert.equal(ribbon({ type: "flight", category: "FLIGHTS", sub: "OVERHEAD", fourth: { label: "ALERT" } }), "FLIGHTS|ALERT|major");
  assert.equal(tickerSubsection({ type: "brand", category: "", sub: "" }), null);
});

test("1.53: slim Web TV top bar and no guest Wi-Fi in the viewer bootstrap", () => {
  const html = readFileSync(new URL("../public/tv/index.html", import.meta.url), "utf8");
  const bar = html.slice(html.indexOf('<header class="topbar">'), html.indexOf("</header>"));
  assert.deepEqual([...bar.matchAll(/data-tab="(\w+)"/g)].map((m) => m[1]), ["home", "guide", "sports", "movies", "radio"]);
  assert.match(bar, /<button id="topWeather"/);
  const worker = readFileSync(new URL("../src/web-tv.ts", import.meta.url), "utf8");
  assert.ok(!/wifi_instructions|wifiInstructions/.test(worker), "the Wi-Fi password is not sent to web viewers");
});

test("the TV and viewer panels hold every field that Save reads", () => {
  const html = readFileSync(new URL("../public/index.html", import.meta.url), "utf8");
  const app = readFileSync(new URL("../public/app.js", import.meta.url), "utf8");
  const between = (text, from, to) => { const start = text.indexOf(from); assert.ok(start >= 0, from); return text.slice(start, text.indexOf(to, start)); };
  for (const [panel, code] of [
    ["deviceSheet", between(app, "async function saveDeviceSettings", "\n}\n")],
    ["webViewerModal", between(app, '$("#webViewerForm")?.addEventListener("submit"', "\n});\n")]
  ]) {
    const markup = between(html, `<dialog id="${panel}"`, "</dialog>");
    const ids = new Set([...code.matchAll(/\$\("#(\w+)"\)/g)].map((match) => match[1]));
    assert.ok(ids.size > 15, panel);
    for (const id of ids) assert.equal(markup.split(`id="${id}"`).length, 2, `${panel} has one #${id}`);
  }
});
