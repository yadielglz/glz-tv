import test, { afterEach } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import ts from "typescript";

const transpile = (s) => ts.transpileModule(s, { compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.ESNext } }).outputText;
const uri = (s) => "data:text/javascript;base64," + Buffer.from(s).toString("base64");
const { parseYouTubeUrl, parsePlaylistFeed, expandMoviesForClients, fetchPlaylistVideos } =
  await import(uri(transpile(readFileSync(new URL("../src/youtube.ts", import.meta.url), "utf8"))));

const originalFetch = globalThis.fetch;
afterEach(() => { globalThis.fetch = originalFetch; });

const feed = (ids) => `<?xml version="1.0"?><feed>${ids.map((id, i) => `<entry><yt:videoId>${id}</yt:videoId><title>Episode &amp; part ${i + 1}</title></entry>`).join("")}</feed>`;

test("recognises YouTube videos, live streams, shorts and playlists", () => {
  assert.deepEqual(parseYouTubeUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ"), { kind: "video", videoId: "dQw4w9WgXcQ" });
  assert.deepEqual(parseYouTubeUrl("https://youtu.be/dQw4w9WgXcQ?t=42"), { kind: "video", videoId: "dQw4w9WgXcQ" });
  assert.deepEqual(parseYouTubeUrl("https://m.youtube.com/watch?v=dQw4w9WgXcQ&list=PLabcdefghij"), { kind: "video", videoId: "dQw4w9WgXcQ" });
  assert.deepEqual(parseYouTubeUrl("https://www.youtube.com/live/jfKfPfyJRdk?si=x"), { kind: "live", videoId: "jfKfPfyJRdk" });
  assert.deepEqual(parseYouTubeUrl("https://youtube.com/shorts/dQw4w9WgXcQ"), { kind: "video", videoId: "dQw4w9WgXcQ" });
  assert.deepEqual(parseYouTubeUrl("https://www.youtube.com/playlist?list=PLx0sYbCqOb8TBPRdmBHs5Iftvv9TPboYG"), { kind: "playlist", playlistId: "PLx0sYbCqOb8TBPRdmBHs5Iftvv9TPboYG" });
  assert.equal(parseYouTubeUrl("https://dl.glztech.com/movie.mp4"), null);
  assert.equal(parseYouTubeUrl("https://www.youtube.com/watch?v=short"), null);
  assert.equal(parseYouTubeUrl("https://notyoutube.com/watch?v=dQw4w9WgXcQ"), null);
});

test("playlist feed parsing", () => {
  const videos = parsePlaylistFeed(feed(["aaaaaaaaaaa", "bad", "bbbbbbbbbbb"]));
  assert.deepEqual(videos.map((v) => v.videoId), ["aaaaaaaaaaa", "bbbbbbbbbbb"]);
  assert.equal(videos[0].title, "Episode & part 1");
});

test("movie rows for apps: streams pass through, videos get ids and thumbnails, playlists become series", async () => {
  globalThis.fetch = async (url) => {
    assert.match(String(url), /feeds\/videos\.xml\?playlist_id=PLtestplaylist1/);
    return new Response(feed(["aaaaaaaaaaa", "bbbbbbbbbbb"]));
  };
  const rows = await expandMoviesForClients({}, [
    { id: "m1", title: "Regular", stream_url: "https://dl.glztech.com/a.m3u8", genres: [] },
    { id: "m2", title: "Concert", stream_url: "https://www.youtube.com/watch?v=dQw4w9WgXcQ", genres: [] },
    { id: "m3", title: "News 24/7", stream_url: "https://www.youtube.com/watch?v=jfKfPfyJRdk", genres: ["Live"] },
    { id: "m4", title: "My Show", stream_url: "https://www.youtube.com/playlist?list=PLtestplaylist1", genres: ["Comedy"], poster_url: null }
  ]);
  assert.equal(rows[0].source, "stream");
  assert.equal(rows[1].source, "youtube");
  assert.equal(rows[1].youtube_id, "dQw4w9WgXcQ");
  assert.equal(rows[1].youtube_live, false);
  assert.equal(rows[1].poster_url, "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg");
  assert.equal(rows[2].youtube_live, true, "a Live genre marks a live stream");
  const episodes = rows.filter((r) => r.youtube_playlist_id === "PLtestplaylist1");
  assert.deepEqual(episodes.map((e) => e.title), ["My Show - S01E01 - Episode & part 1", "My Show - S01E02 - Episode & part 2"]);
  assert.deepEqual(episodes.map((e) => e.id), ["m4-e1", "m4-e2"]);
  assert.equal(episodes[1].stream_url, "https://www.youtube.com/watch?v=bbbbbbbbbbb");
  assert.equal(episodes[1].youtube_id, "bbbbbbbbbbb");
});

test("a playlist that can't be read stays one title that plays the whole playlist", async () => {
  globalThis.fetch = async () => new Response("nope", { status: 500 });
  const [row] = await expandMoviesForClients({}, [{ id: "m5", title: "Mix", stream_url: "https://www.youtube.com/playlist?list=PLbrokenlist99" }]);
  assert.equal(row.source, "youtube");
  assert.equal(row.youtube_id, null);
  assert.equal(row.youtube_playlist_id, "PLbrokenlist99");
});

test("with a YouTube API key the whole playlist is read from the Data API", async () => {
  const calls = [];
  globalThis.fetch = async (url) => {
    calls.push(String(url));
    const page2 = String(url).includes("pageToken=next");
    return Response.json({
      items: [
        { snippet: { title: page2 ? "Three" : "One", resourceId: { videoId: page2 ? "ccccccccccc" : "aaaaaaaaaaa" } } },
        ...(page2 ? [] : [{ snippet: { title: "Private video", resourceId: { videoId: "bbbbbbbbbbb" } } }])
      ],
      ...(page2 ? {} : { nextPageToken: "next" })
    });
  };
  const videos = await fetchPlaylistVideos({ YOUTUBE_API_KEY: "key" }, "PLapiplaylist1");
  assert.deepEqual(videos.map((v) => v.title), ["One", "Three"]);
  assert.ok(calls.every((u) => u.startsWith("https://www.googleapis.com/youtube/v3/playlistItems")));
});
