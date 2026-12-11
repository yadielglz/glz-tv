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
  evaluatePlaylistEpgNeed,
  isOwnManagedGuideUrl,
  selectPlaylistsNeedingEpgPublish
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
