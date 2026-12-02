import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { resolveEffectiveLocation, filterGuideChannels, buildTickerSlides } from "../public/tv/tv.js";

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

test("buildTickerSlides respects showSports, showWeather, and showLocation toggles", () => {
  const games = [
    { league: "NBA", away: { abbr: "BOS", score: "102" }, home: { abbr: "MIA", score: "98" }, isLive: true, statusText: "Q4 2:10" }
  ];
  const weather = { location: "San Juan", temp: 84, feelsLike: 89, humidity: 70, windMph: 10, code: 1, forecast: [{ day: "THU", code: 1, high: 86, low: 76 }] };

  const allOn = buildTickerSlides({ games, weather, options: { showSports: true, showWeather: true, showLocation: true } });
  assert.equal(allOn.length, 3);
  assert.equal(allOn[0].type, "game");
  assert.equal(allOn[1].type, "weather_current");
  assert.equal(allOn[1].showLocation, true);

  const noSportsHiddenLoc = buildTickerSlides({ games, weather, options: { showSports: false, showWeather: true, showLocation: false } });
  assert.equal(noSportsHiddenLoc.length, 2);
  assert.equal(noSportsHiddenLoc[0].type, "weather_current");
  assert.equal(noSportsHiddenLoc[0].showLocation, false);

  const allOff = buildTickerSlides({ games, weather, options: { showSports: false, showWeather: false } });
  assert.equal(allOff.length, 1);
  assert.equal(allOff[0].type, "brand");
});

test("GLZ Hub links to /tv/ and web app assets are present", () => {
  const hubHtml = readFileSync(new URL("../public/index.html", import.meta.url), "utf8");
  assert.ok(hubHtml.includes('href="/tv/"'), "GLZ Hub sidebar should link to /tv/");

  const tvHtml = readFileSync(new URL("../public/tv/index.html", import.meta.url), "utf8");
  assert.ok(tvHtml.includes("/tv/tv.css"), "TV shell should load /tv/tv.css");
  assert.ok(tvHtml.includes("/tv/tv.js"), "TV shell should load /tv/tv.js");
  assert.ok(tvHtml.includes("hls.min.js"), "TV shell should include HLS.js");
});
