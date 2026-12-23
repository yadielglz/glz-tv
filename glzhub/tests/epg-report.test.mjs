import test from "node:test";
import assert from "node:assert/strict";
import { channelsWithListings, epgPublishReport } from "../public/epg-report.js";

test("publish all: a clean run has nothing to list", () => {
  assert.deepEqual(epgPublishReport([{ title: "Bar", matched: 40, total: 40, unmatched: [], failedSources: [] }]), {
    ok: true, summary: "Published 1 of 1 lineup. Every channel has listings.", lines: []
  });
});

test("publish all: names every failed playlist, missing channels and dead sources", () => {
  const names = Array.from({ length: 10 }, (_, i) => `Ch ${i + 1}`);
  const report = epgPublishReport([
    { title: "Lobby", error: "No current listings matched its channels.", failedSources: ["a.com (HTTP 404)"] },
    { title: "Bar", matched: 30, total: 40, unmatched: names, failedSources: ["a.com (HTTP 404)"], unsavedMatches: 2, pushError: "Timed out" },
    { title: "Rooms", matched: 9, total: 10 }
  ]);
  assert.equal(report.ok, false);
  assert.equal(report.summary, "Published 2 of 3 lineups. 11 channels without listings.");
  assert.deepEqual(report.lines, [
    "Lobby: not updated. No current listings matched its channels.",
    "Bar: published, but its TVs weren't told to refresh. Timed out",
    "Bar: published, but 2 channel matches couldn't be saved.",
    "Bar: 10 of 40 channels without listings: Ch 1, Ch 2, Ch 3, Ch 4, Ch 5, Ch 6, Ch 7, Ch 8 and 2 more",
    "Rooms: 1 of 10 channels without listings",
    "Sources that couldn't be read: a.com (HTTP 404)"
  ]);
});

test("publish all: when everything fails the summary doesn't claim listings", () => {
  assert.deepEqual(epgPublishReport([{ title: "Lobby", error: "Offline" }]), {
    ok: false, summary: "Published 0 of 1 lineup.", lines: ["Lobby: not updated. Offline"]
  });
});

test("a channel counts as listed only while something in its guide is still to come", () => {
  const now = Date.UTC(2026, 11, 23, 12);
  const xml = `<tv><programme start="20261223110000 +0000" stop="20261223130000 +0000" channel="ESPN.us"><title>Now</title></programme>
    <programme start="20261222110000 +0000" stop="20261222130000 +0000" channel="CNN.us"><title>Yesterday</title></programme>
    <programme channel="A&amp;E.us" start="20261223200000 +0000" stop="20261223210000 +0000"/></tv>`;
  assert.deepEqual([...channelsWithListings(xml, now)], ["espn.us", "a&e.us"]);
});
