// YouTube titles in the Movies library.
//
// YouTube only allows playback through its own player (the embedded IFrame player or the YouTube app),
// so the Hub never extracts video streams. It recognises YouTube links, tells the apps which video or
// playlist to open, and turns playlists into series (one episode per video) so every app groups them
// the same way it groups "Show S01E02" titles.

export type YouTubeKind = "video" | "live" | "playlist";

export interface YouTubeRef {
  kind: YouTubeKind;
  videoId?: string;
  playlistId?: string;
}

export interface YouTubePlaylistVideo {
  videoId: string;
  title: string;
  thumbnail: string;
}

const VIDEO_ID = /^[A-Za-z0-9_-]{11}$/;
const PLAYLIST_ID = /^[A-Za-z0-9_-]{10,64}$/;
const YOUTUBE_HOSTS = new Set([
  "youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com",
  "youtu.be", "www.youtu.be", "youtube-nocookie.com", "www.youtube-nocookie.com"
]);

/** Video, live stream or playlist from any common YouTube link; null for anything else. */
export function parseYouTubeUrl(raw: unknown): YouTubeRef | null {
  let url: URL;
  try { url = new URL(String(raw || "").trim()); } catch { return null; }
  if (!YOUTUBE_HOSTS.has(url.hostname.toLowerCase())) return null;
  const parts = url.pathname.split("/").filter(Boolean);
  const v = url.searchParams.get("v") || "";
  const list = url.searchParams.get("list") || "";
  const video = (id: string, kind: YouTubeKind = "video"): YouTubeRef | null => (VIDEO_ID.test(id) ? { kind, videoId: id } : null);

  if (url.hostname.toLowerCase().endsWith("youtu.be")) return video(parts[0] || "");
  if (parts[0] === "watch" && v) return video(v);
  if (parts[0] === "live" && parts[1]) return video(parts[1], "live");
  if ((parts[0] === "shorts" || parts[0] === "v") && parts[1]) return video(parts[1]);
  if (parts[0] === "embed" && parts[1] && parts[1] !== "videoseries") return video(parts[1]);
  if ((parts[0] === "playlist" || (parts[0] === "embed" && parts[1] === "videoseries")) && PLAYLIST_ID.test(list)) {
    return { kind: "playlist", playlistId: list };
  }
  return null;
}

export function youtubeWatchUrl(videoId: string): string {
  return `https://www.youtube.com/watch?v=${videoId}`;
}

export function youtubeThumbnail(videoId: string, size: "hq" | "maxres" = "hq"): string {
  return `https://i.ytimg.com/vi/${videoId}/${size === "maxres" ? "maxresdefault" : "hqdefault"}.jpg`;
}

function decodeXml(text: string): string {
  return text
    .replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, "$1")
    .replace(/&amp;/g, "&").replace(/&quot;/g, '"').replace(/&#39;/g, "'").replace(/&apos;/g, "'")
    .replace(/&lt;/g, "<").replace(/&gt;/g, ">").trim();
}

/** Videos in a playlist's public feed (YouTube lists the newest 15 there). */
export function parsePlaylistFeed(xml: string): YouTubePlaylistVideo[] {
  const out: YouTubePlaylistVideo[] = [];
  const entryRe = /<entry>([\s\S]*?)<\/entry>/g;
  let m: RegExpExecArray | null;
  while ((m = entryRe.exec(xml)) !== null) {
    const videoId = /<yt:videoId>([^<]+)<\/yt:videoId>/.exec(m[1])?.[1]?.trim() || "";
    if (!VIDEO_ID.test(videoId)) continue;
    const title = decodeXml(/<title>([\s\S]*?)<\/title>/.exec(m[1])?.[1] || "");
    out.push({ videoId, title, thumbnail: youtubeThumbnail(videoId) });
  }
  return out;
}

const HIDDEN_TITLES = new Set(["private video", "deleted video"]);

/** Playlist items from the YouTube Data API (pages of 50, up to `max`). */
async function playlistFromApi(apiKey: string, playlistId: string, max: number): Promise<YouTubePlaylistVideo[]> {
  const out: YouTubePlaylistVideo[] = [];
  let pageToken = "";
  while (out.length < max) {
    const url = `https://www.googleapis.com/youtube/v3/playlistItems?part=snippet&maxResults=50&playlistId=${encodeURIComponent(playlistId)}` +
      `&key=${encodeURIComponent(apiKey)}${pageToken ? `&pageToken=${encodeURIComponent(pageToken)}` : ""}`;
    const res = await fetch(url, { signal: timeoutSignal(6000) }).catch(() => null);
    if (!res || !res.ok) {
      console.error(JSON.stringify({ event: "youtube_playlist_api_failed", playlistId, status: res?.status ?? 0 }));
      break;
    }
    const data = await res.json().catch(() => ({})) as { items?: Array<{ snippet?: Record<string, any> }>; nextPageToken?: string };
    for (const item of data.items || []) {
      const s = item.snippet || {};
      const videoId = String(s.resourceId?.videoId || "");
      const title = String(s.title || "").trim();
      if (!VIDEO_ID.test(videoId) || HIDDEN_TITLES.has(title.toLowerCase())) continue;
      const thumb = s.thumbnails?.high?.url || s.thumbnails?.medium?.url || youtubeThumbnail(videoId);
      out.push({ videoId, title, thumbnail: String(thumb) });
    }
    if (!data.nextPageToken) break;
    pageToken = data.nextPageToken;
  }
  return out.slice(0, max);
}

function timeoutSignal(ms: number): AbortSignal | undefined {
  return typeof AbortSignal !== "undefined" && typeof AbortSignal.timeout === "function" ? AbortSignal.timeout(ms) : undefined;
}

function cacheStore(): Cache | undefined {
  return typeof caches !== "undefined" ? (caches as unknown as { default?: Cache }).default : undefined;
}

/**
 * A playlist's videos, cached an hour. Uses the YouTube Data API when YOUTUBE_API_KEY is set (whole
 * playlist, up to 200), otherwise the playlist's public feed (newest 15).
 */
export async function fetchPlaylistVideos(env: any, playlistId: string, max = 200): Promise<YouTubePlaylistVideo[]> {
  if (!PLAYLIST_ID.test(playlistId)) return [];
  const apiKey = String(env?.YOUTUBE_API_KEY || "").trim();
  const cache = cacheStore();
  const req = new Request(`https://youtube-cache.glz/playlist/${apiKey ? "api" : "feed"}/${playlistId}`);
  const hit = await cache?.match(req).catch(() => undefined);
  if (hit) return await hit.json() as YouTubePlaylistVideo[];

  let videos: YouTubePlaylistVideo[] = [];
  if (apiKey) videos = await playlistFromApi(apiKey, playlistId, max);
  if (!videos.length) {
    const res = await fetch(`https://www.youtube.com/feeds/videos.xml?playlist_id=${encodeURIComponent(playlistId)}`, { signal: timeoutSignal(6000) }).catch(() => null);
    if (res && res.ok) videos = parsePlaylistFeed(await res.text().catch(() => ""));
    else console.error(JSON.stringify({ event: "youtube_playlist_feed_failed", playlistId, status: res?.status ?? 0 }));
  }
  await cache?.put(req, new Response(JSON.stringify(videos), {
    headers: { "content-type": "application/json", "cache-control": `public, max-age=${videos.length ? 3600 : 300}` }
  })).catch(() => undefined);
  return videos;
}

/** Title, channel and thumbnail for a YouTube link (oEmbed, no API key needed). */
export async function youtubeOEmbed(url: string): Promise<{ title: string; author: string; thumbnail: string } | null> {
  const res = await fetch(`https://www.youtube.com/oembed?format=json&url=${encodeURIComponent(url)}`, { signal: timeoutSignal(6000) }).catch(() => null);
  if (!res || !res.ok) return null;
  const data = await res.json().catch(() => ({})) as Record<string, unknown>;
  return { title: String(data.title || ""), author: String(data.author_name || ""), thumbnail: String(data.thumbnail_url || "") };
}

/** A movie row with the fields the apps use to pick a player. */
export type ClientMovieRow = Record<string, unknown> & {
  source: "stream" | "youtube";
  youtube_id?: string | null;
  youtube_playlist_id?: string | null;
  youtube_live?: boolean;
};

const pad2 = (n: number) => String(n).padStart(2, "0");

function isLiveRow(row: Record<string, unknown>, ref: YouTubeRef): boolean {
  if (ref.kind === "live") return true;
  const genres = Array.isArray(row.genres) ? row.genres.map((g) => String(g).toLowerCase()) : [];
  return genres.includes("live") || genres.includes("live stream");
}

/**
 * Movie rows as the apps should see them. Regular streams pass through. YouTube videos and live streams
 * get `source: "youtube"` and their video id (plus a YouTube thumbnail when no poster was set).
 * A playlist becomes one episode per video, titled "Playlist - S01E01 - Video" so it shows as a series.
 * If its videos can't be read, it stays one title that plays the whole playlist in the player.
 */
export async function expandMoviesForClients(env: any, rows: Record<string, unknown>[]): Promise<ClientMovieRow[]> {
  const out = await Promise.all(rows.map(async (row): Promise<ClientMovieRow[]> => {
    const ref = parseYouTubeUrl(row.stream_url);
    if (!ref) return [{ ...row, source: "stream" }];
    if (ref.kind !== "playlist" && ref.videoId) {
      return [{
        ...row,
        source: "youtube",
        youtube_id: ref.videoId,
        youtube_playlist_id: null,
        youtube_live: isLiveRow(row, ref),
        poster_url: row.poster_url || youtubeThumbnail(ref.videoId),
        backdrop_url: row.backdrop_url || youtubeThumbnail(ref.videoId, "maxres")
      }];
    }
    const playlistId = ref.playlistId!;
    const videos = await fetchPlaylistVideos(env, playlistId).catch(() => []);
    if (!videos.length) {
      return [{ ...row, source: "youtube", youtube_id: null, youtube_playlist_id: playlistId, youtube_live: false }];
    }
    const seriesTitle = String(row.title || "Playlist").trim();
    return videos.map((video, i) => ({
      ...row,
      id: `${row.id}-e${i + 1}`,
      title: `${seriesTitle} - S01E${pad2(i + 1)} - ${video.title || `Episode ${i + 1}`}`,
      stream_url: youtubeWatchUrl(video.videoId),
      poster_url: row.poster_url || video.thumbnail,
      backdrop_url: row.backdrop_url || youtubeThumbnail(video.videoId, "maxres"),
      runtime_minutes: null,
      source: "youtube",
      youtube_id: video.videoId,
      youtube_playlist_id: playlistId,
      youtube_live: false
    }));
  }));
  return out.flat();
}
