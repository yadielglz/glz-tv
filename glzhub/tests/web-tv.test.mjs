import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import {
  resolveEffectiveLocation,
  filterGuideChannels,
  buildTickerSlides,
  findDirectChannelForGame,
  buildStreamPlaybackUrl,
  projectProgramsToTimeline,
  resolveGuideLayoutMode,
  stepSurferIndex,
  findBestSpatialCandidate,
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

test("buildTickerSlides respects showSports, showWeather, showTraffic, and showLocation toggles", () => {
  const games = [
    { league: "NBA", away: { abbr: "BOS", score: "102" }, home: { abbr: "MIA", score: "98" }, isLive: true, statusText: "Q4 2:10" }
  ];
  const weather = { location: "San Juan", temp: 84, feelsLike: 89, humidity: 70, windMph: 10, code: 1, forecast: [{ day: "THU", code: 1, high: 86, low: 76 }] };
  const trafficIncidents = [{ road: "PR-22", summary: "Heavy congestion (+6 min)", severity: "MAJOR" }];

  const allOn = buildTickerSlides({ games, weather, trafficIncidents, options: { showSports: true, showWeather: true, showTraffic: true, showLocation: true } });
  // brand + NBA intro + NBA game + Weather intro + current + forecast + Traffic intro + traffic = 8
  assert.equal(allOn.length, 8);
  assert.equal(allOn[0].type, "brand");
  assert.equal(allOn[1].type, "category_intro");
  assert.equal(allOn[1].category, "NBA");
  assert.equal(allOn[2].type, "game");
  assert.equal(allOn[3].type, "category_intro");
  assert.equal(allOn[3].category, "WEATHER");
  assert.equal(allOn[6].type, "category_intro");
  assert.equal(allOn[6].category, "TRAFFIC");
  assert.equal(allOn[7].type, "traffic");

  const noSportsOrTraffic = buildTickerSlides({ games, weather, trafficIncidents, options: { showSports: false, showWeather: true, showTraffic: false, showLocation: false } });
  // brand + Weather intro + current + forecast = 4
  assert.equal(noSportsOrTraffic.length, 4);
  assert.equal(noSportsOrTraffic[2].type, "weather_current");
  assert.equal(noSportsOrTraffic[2].showLocation, false);

  const allOff = buildTickerSlides({ games, weather, trafficIncidents, options: { showSports: false, showWeather: false, showTraffic: false } });
  assert.equal(allOff.length, 1);
  assert.equal(allOff[0].type, "brand");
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
  assert.ok(tvHtml.includes("?v=1.51.6.20"), "index.html should bust CSS/JS caches for 1.51.6.20");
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
  assert.ok(hubHtml.includes('id="desktopRailToggleBtn"'), "Header should include desktop sidebar toggle button");
  assert.ok(hubHtml.includes('id="desktopRailCollapseBtn"'), "Rail header should include desktop collapse button");
  assert.ok(!hubHtml.includes('id="guideDialog"'), "Dead guideDialog modal should be removed from GLZ Hub");

  const hubCss = readFileSync(new URL("../public/styles.css", import.meta.url), "utf8");
  assert.ok(hubCss.includes(".col-callsign-desktop"), "Desktop Callsign column should collapse cleanly on smaller screens");
  assert.ok(hubCss.includes(".shell.rail-collapsed"), "Desktop shell should support collapsible left rail");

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
  const gameSlides = first.filter((s) => s.type === "game");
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

test("news: 3 headlines per pass, alternating local and national, rotating through the rest", async () => {
  const { pickTickerHeadlines } = await import("../public/tv/tv.js");
  const local = Array.from({ length: 5 }, (_, i) => ({ title: `Local ${i}`, source: "WESH", scope: "local", lang: "en" }));
  const national = Array.from({ length: 5 }, (_, i) => ({ title: `National ${i}`, source: "AP", scope: "national", lang: "en" }));
  const first = pickTickerHeadlines([...local, ...national], 0);
  assert.deepEqual(first.map((h) => h.title), ["Local 0", "National 0", "Local 1"]);
  const second = pickTickerHeadlines([...local, ...national], 1);
  assert.deepEqual(second.map((h) => h.title), ["National 1", "Local 2", "National 2"]);

  const slides = buildTickerSlides({ headlines: [...local, ...national], options: { showSports: false, showWeather: false, showTraffic: false } });
  assert.deepEqual(slides.map((s) => s.type), ["brand", "category_intro", "news", "news", "news"]);
  assert.equal(slides[1].title, "NEWS");
  const off = buildTickerSlides({ headlines: local, options: { showNews: false } });
  assert.ok(!off.some((s) => s.type === "news"));
  const es = buildTickerSlides({ headlines: [{ title: "Titular de prueba largo", source: "El Nuevo Día", scope: "local", lang: "es" }], options: {} });
  assert.equal(es.find((s) => s.category === "NEWS").title, "NOTICIAS");
});
