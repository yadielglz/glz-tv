import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import ts from "typescript";

const code = ts.transpileModule(
  readFileSync(new URL("../src/roku-guide.ts", import.meta.url), "utf8"),
  { compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.ESNext } }
).outputText;
const {
  EPG_STALE_MS,
  epgRetryBackoffMs,
  evaluatePlaylistEpgNeed,
  parseMasterEpgGeneratedAt,
  isEpgHeaderStale,
  isOwnManagedGuideUrl,
  orderEpgSourceUrlsForWorker,
  selectPlaylistsNeedingEpgPublish,
  shouldPreserveExistingGuide
} = await import(`data:text/javascript;base64,${Buffer.from(code).toString("base64")}`);

test("isOwnManagedGuideUrl distinguishes own managed guide from another playlist's guide", () => {
  assert.equal(isOwnManagedGuideUrl("pl-1", "https://glzhub.glztech.com/api/v1/guides/pl-1.xml.gz"), true);
  assert.equal(isOwnManagedGuideUrl("pl-1", "https://glzhub.glztech.com/api/v1/guides/pl-2.xml.gz"), false);
  assert.equal(isOwnManagedGuideUrl("pl-1", null), false);
});

test("selectPlaylistsNeedingEpgPublish prioritizes missing/unlinked guides before updated and stale guides", () => {
  const now = Date.parse("2026-12-11T18:00:00Z");
  const playlists = [
    {
      id: "empty-pl",
      owner_id: "u1",
      title: "Empty",
      epg_url: null,
      updated_at: "2026-12-11T17:00:00Z",
      channelCount: 0
    },
    {
      id: "stale-pl",
      owner_id: "u1",
      title: "Stale",
      epg_url: "https://glzhub.glztech.com/api/v1/guides/stale-pl.xml.gz",
      updated_at: "2026-12-11T09:00:00Z",
      channelCount: 25
    },
    {
      id: "updated-pl",
      owner_id: "u1",
      title: "Edited",
      epg_url: "https://glzhub.glztech.com/api/v1/guides/updated-pl.xml.gz",
      updated_at: "2026-12-11T17:50:00Z",
      channelCount: 40
    },
    {
      id: "missing-pl",
      owner_id: "u1",
      title: "Brand New",
      epg_url: null,
      updated_at: "2026-12-11T17:55:00Z",
      channelCount: 30
    },
    {
      id: "unlinked-pl",
      owner_id: "u1",
      title: "Duplicated",
      epg_url: "https://glzhub.glztech.com/api/v1/guides/other-pl.xml.gz",
      updated_at: "2026-12-11T17:40:00Z",
      channelCount: 30
    },
    {
      id: "fresh-pl",
      owner_id: "u1",
      title: "Fresh",
      epg_url: "https://glzhub.glztech.com/api/v1/guides/fresh-pl.xml.gz",
      updated_at: "2026-12-11T16:00:00Z",
      channelCount: 30
    }
  ];

  const guides = [
    {
      id: "g-stale",
      playlist_id: "stale-pl",
      updated_at: new Date(now - EPG_STALE_MS - 60_000).toISOString(),
      programme_count: 100
    },
    {
      id: "g-updated",
      playlist_id: "updated-pl",
      updated_at: "2026-12-11T17:00:00Z",
      programme_count: 120
    },
    {
      id: "g-unlinked",
      playlist_id: "unlinked-pl",
      updated_at: "2026-12-11T17:45:00Z",
      programme_count: 80
    },
    {
      id: "g-fresh",
      playlist_id: "fresh-pl",
      updated_at: "2026-12-11T17:30:00Z",
      programme_count: 90
    }
  ];

  const ranked = selectPlaylistsNeedingEpgPublish(playlists, guides, now, 10);
  assert.deepEqual(
    ranked.map((r) => [r.playlist.id, r.priority, r.reason]),
    [
      ["unlinked-pl", 1, "unlinked"],
      ["missing-pl", 1, "missing"],
      ["updated-pl", 2, "playlist_updated"],
      ["stale-pl", 3, "stale"]
    ]
  );

  // Batch cap respects maxPerTick=1
  const single = selectPlaylistsNeedingEpgPublish(playlists, guides, now, 1);
  assert.equal(single.length, 1);
  assert.equal(single[0].playlist.id, "unlinked-pl");
});

test("evaluatePlaylistEpgNeed skips locked guides and retries empty guides only after cooldown", () => {
  const now = Date.parse("2026-12-11T18:00:00Z");
  const pl = {
    id: "pl-1",
    owner_id: "u1",
    title: "Test",
    epg_url: "https://glzhub.glztech.com/api/v1/guides/pl-1.xml.gz",
    updated_at: "2026-12-11T17:00:00Z",
    channelCount: 10
  };

  // Locked 3 minutes ago -> skip
  const locked = evaluatePlaylistEpgNeed(pl, {
    playlist_id: "pl-1",
    updated_at: "2026-12-10T00:00:00Z",
    refresh_started_at: "2026-12-11T17:57:00Z",
    programme_count: 0
  }, now);
  assert.equal(locked, null);

  // Empty guide updated 5 minutes ago -> cooldown skip
  const recentEmpty = evaluatePlaylistEpgNeed(pl, {
    playlist_id: "pl-1",
    updated_at: "2026-12-11T17:55:00Z",
    programme_count: 0
  }, now);
  assert.equal(recentEmpty, null);

  // Empty guide updated 45 minutes ago -> eligible priority 1
  const oldEmpty = evaluatePlaylistEpgNeed(pl, {
    playlist_id: "pl-1",
    updated_at: "2026-12-11T17:15:00Z",
    programme_count: 0
  }, now);
  assert.equal(oldEmpty?.reason, "empty_guide");
  assert.equal(oldEmpty?.priority, 1);
});

test("isEpgHeaderStale detects frozen upstream feeds like March 2026 starlite while allowing fresh feeds", () => {
  const now = Date.parse("2026-12-13T19:00:00Z");
  assert.equal(isEpgHeaderStale("Mon, 02 Mar 2026 06:41:25 GMT", now), true);
  assert.equal(isEpgHeaderStale("Sun, 13 Dec 2026 15:36:08 GMT", now), false);
  assert.equal(isEpgHeaderStale(null, now), false);
  assert.equal(isEpgHeaderStale("not-a-date", now), false);
});

test("shouldPreserveExistingGuide blocks 0-programme wipeouts and severe partial background downgrades", () => {
  // Never overwrite with 0 programmes
  assert.equal(shouldPreserveExistingGuide(1200, 0, 0, false), true);
  assert.equal(shouldPreserveExistingGuide(0, 0, 0, true), true);
  // Background rebuild that loses >75% of programmes when a source failed/skipped -> preserve
  assert.equal(shouldPreserveExistingGuide(2000, 150, 1, true), true);
  // Full rebuild with healthy count -> allow overwrite
  assert.equal(shouldPreserveExistingGuide(2000, 1800, 1, true), false);
  assert.equal(shouldPreserveExistingGuide(0, 850, 1, true), false);
  // Explicit user rebuild with non-zero programmes -> allow overwrite
  assert.equal(shouldPreserveExistingGuide(2000, 300, 1, false), false);
});

test("orderEpgSourceUrlsForWorker prioritizes GLZ Master EPG first, then fresh Worker-friendly feeds ahead of oversized and dead feeds", () => {
  const ordered = orderEpgSourceUrlsForWorker([
    "https://epg.starlite.best/utc.xml.gz",
    "https://vcicio.github.io/US-EPG/merged_epg.xml.gz",
    "https://epg.tvnow.best/utc.xml.gz",
    "https://storage.cablerebel.com/eee/files/utc.xml.gz",
    "https://github.com/yadielglz/glz-tv/releases/download/epg-live/glz-master-epg.xml.gz",
    "https://epgshare01.online/epgshare01/epg_ripper_US2.xml.gz"
  ]);
  assert.equal(ordered[0], "https://github.com/yadielglz/glz-tv/releases/download/epg-live/glz-master-epg.xml.gz");
  assert.equal(ordered[1], "https://epgshare01.online/epgshare01/epg_ripper_US2.xml.gz");
  assert.equal(ordered[2], "https://vcicio.github.io/US-EPG/merged_epg.xml.gz");
  assert.equal(ordered[3], "https://storage.cablerebel.com/eee/files/utc.xml.gz"); // after the good ones: often hours off
  assert.ok(ordered.slice(4).includes("https://epg.starlite.best/utc.xml.gz"));
  assert.ok(ordered.slice(4).includes("https://epg.tvnow.best/utc.xml.gz"));
});

test("compactProgrammeXml truncates long descriptions without slicing mid-XML-entity or leaving bare ampersands", async () => {
  const { compactProgrammeXml } = await import("../../scripts/build-master-epg.mjs");
  const { JSDOM } = await import("jsdom");
  const prefix = "A".repeat(257);
  const rawBlock = `<programme start="20261215000000 +0000" stop="20261215010000 +0000" channel="Test.us"><title>Joe &amp; Jill&apos;s Show</title><desc>${prefix}Joe&apos;s &quot;Big&quot; &amp; Bold Adventure</desc><category>Series</category></programme>`;
  const out = compactProgrammeXml(rawBlock, "Test.us");
  assert.ok(!/&(?!(?:amp|lt|gt|quot|apos|#\d+|#x[0-9a-fA-F]+);)/.test(out), `Malformed entity in output: ${out}`);
  const dom = new JSDOM("");
  const doc = new dom.window.DOMParser().parseFromString(`<?xml version="1.0" encoding="UTF-8"?><tv>${out}</tv>`, "application/xml");
  assert.equal(doc.querySelector("parsererror"), null, "Compacted XML must parse cleanly with strict DOMParser");
  assert.equal(doc.querySelector("title")?.textContent, "Joe & Jill's Show");
});

const HOUR = 3600_000;
const managedPl = (id, updatedAt) => ({
  id,
  owner_id: "u1",
  title: id,
  epg_url: `https://glzhub.glztech.com/api/v1/guides/${id}.xml.gz`,
  updated_at: updatedAt,
  channelCount: 20
});

test("a playlist whose rebuild always fails no longer starves the other playlists", () => {
  let now = Date.parse("2026-12-18T12:00:00Z");
  const playlists = ["broken", "pl-b", "pl-c"].map((id) => managedPl(id, "2026-12-01T00:00:00Z"));
  // "broken" has the oldest guide, so it sorts first.
  const guides = [
    { id: "g-broken", playlist_id: "broken", updated_at: "2026-12-17T00:00:00Z", programme_count: 50 },
    { id: "g-b", playlist_id: "pl-b", updated_at: "2026-12-17T01:00:00Z", programme_count: 50 },
    { id: "g-c", playlist_id: "pl-c", updated_at: "2026-12-17T02:00:00Z", programme_count: 50 }
  ];
  const refreshed = [];
  for (let tick = 0; tick < 3; tick++) {
    const [pick] = selectPlaylistsNeedingEpgPublish(playlists, guides, now, 1);
    assert.ok(pick, `tick ${tick} should pick a playlist`);
    const guide = guides.find((g) => g.playlist_id === pick.playlist.id);
    guide.refresh_attempted_at = new Date(now).toISOString();
    if (pick.playlist.id === "broken") {
      guide.refresh_failure_count = (guide.refresh_failure_count || 0) + 1;
    } else {
      guide.updated_at = new Date(now).toISOString();
      guide.refresh_failure_count = 0;
    }
    refreshed.push(pick.playlist.id);
    now += 15 * 60_000;
  }
  assert.deepEqual(refreshed, ["broken", "pl-b", "pl-c"]);
});

test("failed playlists back off 30m, 1h, 2h, 4h, capped at 6h", () => {
  assert.equal(epgRetryBackoffMs(0), 0);
  assert.equal(epgRetryBackoffMs(1), 0.5 * HOUR);
  assert.equal(epgRetryBackoffMs(2), 1 * HOUR);
  assert.equal(epgRetryBackoffMs(3), 2 * HOUR);
  assert.equal(epgRetryBackoffMs(4), 4 * HOUR);
  assert.equal(epgRetryBackoffMs(5), EPG_STALE_MS);
  assert.equal(epgRetryBackoffMs(50), EPG_STALE_MS);

  const now = Date.parse("2026-12-18T12:00:00Z");
  const pl = managedPl("pl-1", "2026-12-01T00:00:00Z");
  const guide = (attemptedAgoMs, failures) => ({
    playlist_id: "pl-1",
    updated_at: "2026-12-17T00:00:00Z",
    programme_count: 40,
    refresh_attempted_at: new Date(now - attemptedAgoMs).toISOString(),
    refresh_failure_count: failures
  });
  assert.equal(evaluatePlaylistEpgNeed(pl, guide(20 * 60_000, 1), now), null);
  assert.equal(evaluatePlaylistEpgNeed(pl, guide(31 * 60_000, 1), now)?.reason, "stale");
  assert.equal(evaluatePlaylistEpgNeed(pl, guide(90 * 60_000, 3), now), null);
  assert.equal(evaluatePlaylistEpgNeed(pl, guide(2 * HOUR + 60_000, 3), now)?.reason, "stale");
});

test("editing a playlist skips the retry wait", () => {
  const now = Date.parse("2026-12-18T12:00:00Z");
  const guide = {
    playlist_id: "pl-1",
    updated_at: "2026-12-17T00:00:00Z",
    programme_count: 40,
    refresh_attempted_at: new Date(now - 10 * 60_000).toISOString(),
    refresh_failure_count: 4
  };
  const untouched = managedPl("pl-1", "2026-12-01T00:00:00Z");
  const edited = managedPl("pl-1", new Date(now - 5 * 60_000).toISOString());
  assert.equal(evaluatePlaylistEpgNeed(untouched, guide, now), null);
  assert.equal(evaluatePlaylistEpgNeed(edited, guide, now)?.reason, "playlist_updated");
});

test("guides older than the latest master EPG build are refreshed before the 6h stale point", () => {
  const now = Date.parse("2026-12-18T12:00:00Z");
  const pl = managedPl("pl-1", "2026-12-01T00:00:00Z");
  const guide = { playlist_id: "pl-1", updated_at: new Date(now - 2 * HOUR).toISOString(), programme_count: 40 };
  // No master info -> 2h-old guide is still fresh.
  assert.equal(evaluatePlaylistEpgNeed(pl, guide, now), null);
  // Master built 1h ago, after this guide -> refresh.
  assert.equal(evaluatePlaylistEpgNeed(pl, guide, now, now - HOUR)?.reason, "master_updated");
  // Master older than the guide -> nothing to do.
  assert.equal(evaluatePlaylistEpgNeed(pl, guide, now, now - 3 * HOUR), null);
  // Guide built 10 minutes ago never rebuilds again just for the master.
  const recent = { ...guide, updated_at: new Date(now - 10 * 60_000).toISOString() };
  assert.equal(evaluatePlaylistEpgNeed(pl, recent, now, now - 5 * 60_000), null);
});

test("parseMasterEpgGeneratedAt ignores bad or future timestamps", () => {
  const now = Date.parse("2026-12-18T12:00:00Z");
  assert.equal(parseMasterEpgGeneratedAt({ generatedAt: "2026-12-18T10:00:00Z" }, now), Date.parse("2026-12-18T10:00:00Z"));
  assert.equal(parseMasterEpgGeneratedAt({ generatedAt: "nope" }, now), 0);
  assert.equal(parseMasterEpgGeneratedAt({ generatedAt: "2027-01-01T00:00:00Z" }, now), 0);
  assert.equal(parseMasterEpgGeneratedAt(null, now), 0);
});
