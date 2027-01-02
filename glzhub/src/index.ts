import { expandMoviesForClients, fetchPlaylistVideos, parseYouTubeUrl, youtubeOEmbed, youtubeThumbnail } from "./youtube";
import {
  assignNumberForPlaylist,
  assignPlaylistChannelNumber,
  channelMetadata,
  channelNumberKey,
  channelNumberOf,
  isMainNumberingPlaylist,
  localCity,
  localNumberingMarket,
  lookupLocalStation,
  normalizeNumberingPolicy,
  NUMBERING_TIERS,
  planBulkNumbering,
  prepareBatchChannelNumbers,
  resolvePlaylistNumberingPolicy,
  summarizeTierUtilization,
  validatePlaylistNumberBatch,
  type BulkMetaOverride,
  type BulkNumberingPlanMode,
  defaultNumberPlan,
  normalizeNumberPlan,
  type NumberPlan,
  type PlaylistNumberingPolicy
} from "./channel-numbering";
export {
  assignNumberForPlaylist,
  assignPlaylistChannelNumber,
  channelNumberKey,
  isMainNumberingPlaylist,
  localNumberingMarket,
  lookupLocalStation,
  planBulkNumbering,
  resolvePlaylistNumberingPolicy,
  summarizeTierUtilization,
  validatePlaylistNumberBatch
};
import {
  evaluatePlaylistEpgNeed,
  epgRetryBackoffMs,
  GLZ_MASTER_EPG_MANIFEST_URL,
  GLZ_MASTER_EPG_URL,
  isEpgHeaderStale,
  lineupChannels,
  isInMasterEpg,
  isStackedSchedule,
  orderEpgSourceUrlsForWorker,
  parseMasterEpgGeneratedAt,
  projectGuide,
  selectPlaylistsNeedingEpgPublish,
  shouldPreserveExistingGuide,
  type AutoEpgGuideRecord,
  type AutoEpgPlaylistRecord
} from "./roku-guide";
import { canProbeStream } from "./stream-capacity";
import { ownerStreamUsage, streamUsageReport, webStreamLease } from "./stream-leases";
import {
  readSubscriberSyncState,
  upsertSubscriberSyncState
} from "./subscriber-sync";
import {
  createWebViewer,
  deleteWebViewer,
  isTvHostname,
  listWebViewers,
  resolveWebSession,
  revokeWebViewerSessions,
  rewriteTvAssetUrl,
  updateWebViewer,
  webAuthLogin,
  webAuthLogout,
  webBootstrap,
  webGetSyncState,
  webHeartbeat,
  webPutSyncState,
  webStreamProxy,
  webTrafficFeed,
  webNewsFeed,
  webFlightsFeed,
  flightSettingsForSite,
  fetchTickerTraffic,
  fetchTravelTimes,
  withinBudget,
  fetchTickerNews,
  fetchTickerFlights,
  overheadFlightsSource,
  postedOverheadFlights,
  type TickerFlight,
  type WebTvDeps
} from "./web-tv";

interface Env {
  /** TomTom Traffic API key (wrangler secret put TOMTOM_API_KEY). Without it the ticker shows no traffic. */
  TOMTOM_API_KEY?: string;
  /** Optional AeroDataBox key (wrangler secret put AERODATABOX_API_KEY) for the airport-board flight slides. */
  AERODATABOX_API_KEY?: string;
  /** Optional AeroDataBox host; defaults to the RapidAPI host. */
  AERODATABOX_HOST?: string;
  /** Optional YouTube Data API key (wrangler secret put YOUTUBE_API_KEY): whole playlists instead of the newest 15. */
  YOUTUBE_API_KEY?: string;
  ASSETS: Fetcher;
  EPG_BUCKET: R2Bucket;
  SUPABASE_URL: string;
  SUPABASE_PUBLISHABLE_KEY: string;
  SUPABASE_SECRET_KEY: string;
  TMDB_API_TOKEN: string;
  HUB_COORDINATED_GUIDE?: string;
}

type JsonValue = Record<string, unknown> | unknown[];

const JSON_HEADERS = { "content-type": "application/json; charset=utf-8" };
const CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
const DEFAULT_VISIBLE_APPS = [
  "com.google.android.youtube.tv",
  "com.netflix.ninja",
  "com.bamnetworks.mobile.android.gameday.atbat",
  "com.android.mgsandroid",
  "com.glztech.radiostream",
  "com.live.geesports",
  "com.cbs.ott",
  "com.disney.disneyplus",
  "com.peacocktv.peacockandroid",
  "com.TWCableTV"
];

function json(value: JsonValue, status = 200, extraHeaders: HeadersInit = {}): Response {
  return new Response(JSON.stringify(value), {
    status,
    headers: { ...JSON_HEADERS, "cache-control": "no-store", ...extraHeaders }
  });
}

function randomText(length: number, alphabet: string): string {
  const bytes = crypto.getRandomValues(new Uint8Array(length));
  return Array.from(bytes, (byte) => alphabet[byte % alphabet.length]).join("");
}

async function sha256(value: string): Promise<string> {
  const bytes = new TextEncoder().encode(value);
  const digest = await crypto.subtle.digest("SHA-256", bytes);
  return Array.from(new Uint8Array(digest), (byte) => byte.toString(16).padStart(2, "0")).join("");
}

export interface ExportM3uTokenPayload {
  v: 1;
  ownerId: string;
  playlistId: string | null;
  includeEvents: boolean;
}

function toBase64Url(bytes: Uint8Array): string {
  let binary = "";
  for (let i = 0; i < bytes.length; i++) binary += String.fromCharCode(bytes[i]);
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function fromBase64Url(value: string): Uint8Array | null {
  try {
    const normalized = value.replace(/-/g, "+").replace(/_/g, "/");
    const padded = normalized + "=".repeat((4 - (normalized.length % 4)) % 4);
    const binary = atob(padded);
    const bytes = new Uint8Array(binary.length);
    for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
    return bytes;
  } catch {
    return null;
  }
}

async function importExportSigningKey(env: Env): Promise<CryptoKey> {
  const secret = `glzhub-m3u-export-v1:${env.SUPABASE_SECRET_KEY || ""}`;
  return crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(secret),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign", "verify"]
  );
}

export async function signExportM3uToken(env: Env, payload: ExportM3uTokenPayload): Promise<string> {
  const encodedPayload = toBase64Url(new TextEncoder().encode(JSON.stringify(payload)));
  const key = await importExportSigningKey(env);
  const sig = await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(encodedPayload));
  return `${encodedPayload}.${toBase64Url(new Uint8Array(sig))}`;
}

export async function verifyExportM3uToken(env: Env, token: string): Promise<ExportM3uTokenPayload | null> {
  const dot = token.indexOf(".");
  if (dot <= 0 || dot >= token.length - 1) return null;
  const encodedPayload = token.slice(0, dot);
  const encodedSig = token.slice(dot + 1);
  const sigBytes = fromBase64Url(encodedSig);
  const payloadBytes = fromBase64Url(encodedPayload);
  if (!sigBytes || !payloadBytes) return null;
  const key = await importExportSigningKey(env);
  const valid = await crypto.subtle.verify("HMAC", key, sigBytes, new TextEncoder().encode(encodedPayload));
  if (!valid) return null;
  try {
    const parsed = JSON.parse(new TextDecoder().decode(payloadBytes)) as Record<string, unknown>;
    if (parsed.v !== 1 || typeof parsed.ownerId !== "string" || !parsed.ownerId.trim()) return null;
    const playlistId = typeof parsed.playlistId === "string" && parsed.playlistId.trim()
      ? parsed.playlistId.trim()
      : null;
    return {
      v: 1,
      ownerId: parsed.ownerId.trim(),
      playlistId,
      includeEvents: parsed.includeEvents !== false
    };
  } catch {
    return null;
  }
}

function clientAddress(request: Request): string {
  return request.headers.get("cf-connecting-ip")
    ?? request.headers.get("x-forwarded-for")?.split(",")[0]?.trim()
    ?? "local";
}

async function body(request: Request): Promise<Record<string, unknown>> {
  const contentType = request.headers.get("content-type") ?? "";
  if (!contentType.includes("application/json")) throw new Error("Expected application/json");
  return request.json<Record<string, unknown>>();
}

function requiredString(value: unknown, name: string, max = 2048): string {
  if (typeof value !== "string" || !value.trim() || value.length > max) {
    throw new Error(`Invalid ${name}`);
  }
  return value.trim();
}

function optionalString(value: unknown, name: string, max = 2048): string | null {
  if (value === null || value === undefined || value === "") return null;
  return requiredString(value, name, max);
}

function isHttpsUrl(value: string | null): boolean {
  if (!value) return false;
  try { return new URL(value).protocol === "https:"; } catch { return false; }
}

const MAX_XMLTV_BYTES = 40 * 1024 * 1024;

function managedGuideObjectKey(playlistId: string): string {
  return `guides/${playlistId}.xml`;
}

function sanitizeXmlTvString(raw: string): string {
  return raw
    .replace(/^\uFEFF/, "")
    .replace(/[\x00-\x08\x0B\x0C\x0E-\x1F]/g, "")
    .replace(/&(?:amp|lt|gt|quot|apos|#\d+|#x[0-9a-fA-F]+)?(?=<)/gi, "")
    .replace(/&(?!(?:amp|lt|gt|quot|apos|#\d+|#x[0-9a-fA-F]+);)/g, "&amp;")
    .trim();
}

function validateXmlTv(value: unknown): { xml: string; channelCount: number; programmeCount: number } {
  if (typeof value !== "string" || value.length < 20) throw new Error("Invalid XMLTV guide");
  // Measure UTF-8 bytes without allocating another guide-sized Uint8Array.
  const size = new Blob([value]).size;
  if (size > MAX_XMLTV_BYTES) {
    throw new Error(`XMLTV guide is ${(size / 1024 / 1024).toFixed(1)} MB after decompression; maximum is 40 MB`);
  }
  const xml = sanitizeXmlTvString(value);
  if (!/<tv(?:\s|>)/i.test(xml) || !/<\/tv>/i.test(xml)) throw new Error("Invalid XMLTV guide");
  let channelCount = 0;
  let programmeCount = 0;
  for (const _match of xml.matchAll(/<channel(?:\s|>)/gi)) channelCount++;
  for (const _match of xml.matchAll(/<programme(?:\s|>)/gi)) programmeCount++;
  return { xml, channelCount, programmeCount };
}

async function xmlTextFromResponse(response: Response): Promise<string> {
  const bytes = new Uint8Array(await response.arrayBuffer());
  if (bytes[0] === 0x1f && bytes[1] === 0x8b) {
    const decompressed = new Blob([bytes]).stream().pipeThrough(new DecompressionStream("gzip"));
    return new Response(decompressed).text();
  }
  return new TextDecoder().decode(bytes);
}

function parseEpgSourceUrls(raw: string | null | undefined): string[] {
  if (!raw) return [];
  const seen = new Set<string>();
  const urls: string[] = [];
  for (const part of String(raw).split(/[\r\n]+/)) {
    const trimmed = part.trim();
    if (!trimmed) continue;
    if (!isHttpsUrl(trimmed)) throw new Error(`Invalid EPG source URL: ${trimmed.slice(0, 80)}`);
    if (!seen.has(trimmed)) {
      seen.add(trimmed);
      urls.push(trimmed);
    }
  }
  if (urls.length > 6) throw new Error("Maximum of 6 EPG source URLs per playlist.");
  return urls;
}

function extractXmlAttr(tag: string, attrName: string): string {
  const match = tag.match(new RegExp(`\\b${attrName}\\s*=\\s*(?:"([^"]*)"|'([^']*)')`, "i"));
  return (match?.[1] ?? match?.[2] ?? "").trim();
}

async function fetchAndMergeXmlTvSources(urls: string[]): Promise<{ xml: string; channelCount: number; programmeCount: number; succeeded: number; failed: string[] }> {
  if (!urls.length) throw new Error("At least one HTTPS EPG source URL is required.");
  const fetched: { url: string; xml: string }[] = [];
  const failed: string[] = [];

  for (const url of urls) {
    try {
      const response = await fetch(url, {
        headers: {
          "user-agent": "GLZ-Hub-EPG/1.0",
          accept: "application/xml,text/xml,application/gzip,*/*"
        }
      });
      if (!response.ok) {
        failed.push(`${new URL(url).hostname} (${response.status})`);
        continue;
      }
      const xml = await xmlTextFromResponse(response);
      validateXmlTv(xml);
      fetched.push({ url, xml });
    } catch (err) {
      const msg = err instanceof Error ? err.message : String(err);
      failed.push(`${url.slice(0, 48)}: ${msg}`);
    }
  }

  if (!fetched.length) {
    throw new Error(`Could not fetch any EPG source (${failed.join("; ")})`);
  }

  // Fast path: single source returns directly without re-serialization overhead
  if (fetched.length === 1) {
    const validated = validateXmlTv(fetched[0].xml);
    return { ...validated, succeeded: 1, failed };
  }

  // Priority merge: Source #1 wins for any channel ID already present; later sources fill in missing channels
  const seenChannelIds = new Set<string>();
  const mergedChannels: string[] = [];
  const mergedProgrammes: string[] = [];
  const channelRegex = /<channel\b[^>]*>(?:[\s\S]*?<\/channel>)|\s*<channel\b[^>]*\/>/gi;
  const programmeRegex = /<programme\b[^>]*>[\s\S]*?<\/programme>/gi;

  for (const { xml } of fetched) {
    const acceptedForSource = new Set<string>();
    for (const match of xml.matchAll(channelRegex)) {
      const block = match[0].trim();
      const id = extractXmlAttr(block, "id");
      const key = id.toLowerCase();
      if (!key || seenChannelIds.has(key)) continue;
      seenChannelIds.add(key);
      acceptedForSource.add(key);
      mergedChannels.push(block);
    }
    if (acceptedForSource.size > 0) {
      for (const match of xml.matchAll(programmeRegex)) {
        const block = match[0].trim();
        const chId = extractXmlAttr(block, "channel").toLowerCase();
        if (chId && acceptedForSource.has(chId)) {
          mergedProgrammes.push(block);
        }
      }
    }
  }

  const mergedXml = `<?xml version="1.0" encoding="UTF-8"?>\n<tv generator-info-name="GLZ Hub Master EPG">\n${mergedChannels.join("\n")}\n${mergedProgrammes.join("\n")}\n</tv>\n`;
  const validated = validateXmlTv(mergedXml);
  return { ...validated, succeeded: fetched.length, failed };
}

function guestServices(value: unknown): Record<string, string | null>[] {
  if (!Array.isArray(value) || value.length > 12) throw new Error("Invalid services");
  return value.map((item, index) => {
    if (!item || typeof item !== "object" || Array.isArray(item)) {
      throw new Error(`Invalid service ${index + 1}`);
    }
    const service = item as Record<string, unknown>;
    const actionUrl = optionalString(service.actionUrl, `service ${index + 1} URL`);
    if (actionUrl && !isHttpsUrl(actionUrl)) throw new Error(`Invalid service ${index + 1} URL`);
    return {
      title: requiredString(service.title, `service ${index + 1} title`, 60),
      subtitle: optionalString(service.subtitle, `service ${index + 1} subtitle`, 120),
      actionUrl
    };
  });
}

async function supabase(
  env: Env,
  path: string,
  init: RequestInit = {},
  usePublishableKey = false
): Promise<Response> {
  const key = usePublishableKey ? env.SUPABASE_PUBLISHABLE_KEY : env.SUPABASE_SECRET_KEY;
  const headers = new Headers(init.headers);
  headers.set("apikey", key);
  if (!headers.has("authorization")) headers.set("authorization", `Bearer ${key}`);
  if (init.body && !headers.has("content-type")) headers.set("content-type", "application/json");
  return fetch(`${env.SUPABASE_URL}${path}`, { ...init, headers });
}

async function supabaseJson(
  env: Env,
  path: string,
  init: RequestInit = {}
): Promise<unknown> {
  const response = await supabase(env, path, init);
  if (!response.ok) {
    const detail = await response.text();
    if (response.status === 409 && detail.includes("playlist_channel_number_conflict")) throw new Error("Invalid channel number: already assigned in this lineup. Refresh and try another number.");
    throw new Error(`Database request failed (${response.status}): ${detail.slice(0, 300)}`);
  }
  const text = await response.text();
  return text ? JSON.parse(text) : null;
}

async function adminUser(request: Request, env: Env): Promise<{ id: string; email?: string }> {
  const authorization = request.headers.get("authorization");
  if (!authorization?.startsWith("Bearer ")) throw new Response("Unauthorized", { status: 401 });
  const response = await supabase(
    env,
    "/auth/v1/user",
    { headers: { authorization } },
    true
  );
  if (!response.ok) throw new Response("Unauthorized", { status: 401 });
  return response.json<{ id: string; email?: string }>();
}

async function deviceForToken(request: Request, env: Env): Promise<Record<string, unknown>> {
  const token = request.headers.get("authorization")?.replace(/^Bearer\s+/i, "");
  if (!token) throw new Response("Unauthorized", { status: 401 });
  const tokenHash = await sha256(token);
  const rows = await supabaseJson(
    env,
    `/rest/v1/devices?token_hash=eq.${tokenHash}&select=*`
  ) as Record<string, unknown>[];
  if (!rows[0]) throw new Response("Unauthorized", { status: 401 });
  return rows[0];
}

async function enroll(request: Request, env: Env): Promise<Response> {
  const input = await body(request);
  const installationId = requiredString(input.installationId, "installationId", 128);
  const platform = requiredString(input.platform, "platform", 32);
  const model = typeof input.model === "string" ? input.model.slice(0, 160) : "Unknown TV";
  const appVersion = typeof input.appVersion === "string" ? input.appVersion.slice(0, 40) : "unknown";
  const deviceToken = `glz_${randomText(48, CODE_ALPHABET.toLowerCase())}`;
  const pairingCode = `GLZ-${randomText(6, CODE_ALPHABET)}`;
  const tokenHash = await sha256(deviceToken);

  await supabaseJson(env, "/rest/v1/enrollments", {
    method: "POST",
    headers: { prefer: "resolution=merge-duplicates,return=minimal" },
    body: JSON.stringify({
      installation_id: installationId,
      pairing_code: pairingCode,
      token_hash: tokenHash,
      platform,
      model,
      app_version: appVersion,
      request_network_hash: await sha256(clientAddress(request)),
      expires_at: new Date(Date.now() + 60 * 60_000).toISOString()
    })
  });
  return json({
    pairingCode,
    deviceToken,
    expiresInSeconds: 3600,
    pairUrl: "https://glzhub.glztech.com/pair"
  }, 201);
}

async function listNearbyEnrollments(request: Request, env: Env): Promise<Response> {
  await adminUser(request, env);
  const networkHash = await sha256(clientAddress(request));
  const now = new Date().toISOString();
  const enrollments = await supabaseJson(
    env,
    `/rest/v1/enrollments?request_network_hash=eq.${networkHash}` +
      `&expires_at=gt.${encodeURIComponent(now)}` +
      "&select=pairing_code,platform,model,app_version,created_at,expires_at" +
      "&order=created_at.desc&limit=12"
  ) as Record<string, unknown>[];
  return json({ enrollments });
}

/** The TV that shows this pairing code. Null when the code is wrong or older than an hour. */
async function waitingEnrollment(env: Env, input: Record<string, unknown>): Promise<Record<string, unknown> | null> {
  const pairingCode = requiredString(input.pairingCode, "pairingCode", 16).toUpperCase();
  const rows = await supabaseJson(
    env,
    `/rest/v1/enrollments?pairing_code=eq.${encodeURIComponent(pairingCode)}&select=*`
  ) as Record<string, unknown>[];
  return rows[0] && new Date(String(rows[0].expires_at)).getTime() >= Date.now() ? rows[0] : null;
}
const dropEnrollment = (env: Env, enrollment: Record<string, unknown>) =>
  supabaseJson(env, `/rest/v1/enrollments?pairing_code=eq.${encodeURIComponent(String(enrollment.pairing_code))}`, { method: "DELETE" });

/** Until October 2026 versions were dates (26.825.09) and the app had another id: it can only be replaced. Same as in device-health.js. */
const hasOldAppId = (device: Record<string, unknown>) =>
  /android/i.test(String(device.platform ?? "")) && Number.parseInt(String(device.app_version ?? ""), 10) > 20;

/**
 * A newly installed app takes the place of a TV that is there already: the row stays, with every setting, and only its
 * login and what it says about its app change. The old app is signed out by that.
 */
async function replaceDevice(env: Env, ownerId: string, deviceId: string, input: Record<string, unknown>): Promise<Response> {
  const mine = `/rest/v1/devices?id=eq.${encodeURIComponent(deviceId)}&owner_id=eq.${ownerId}`;
  const [old] = await supabaseJson(env, `${mine}&select=id,name,platform,app_version,last_seen_at,config_version`) as Record<string, unknown>[];
  if (!old) return json({ error: "Device not found." }, 404);
  const enrollment = await waitingEnrollment(env, input);
  if (!enrollment) return json({ error: "Pairing code is invalid or expired." }, 404);
  if (!hasOldAppId(old) && seenLately(old) && input.confirmReplace !== true) {
    return json({ error: `${old.name} is on right now and its app is up to date. Reload the page and try again if you do want to replace it.` }, 409);
  }
  const [paired] = await supabaseJson(
    env, `/rest/v1/devices?installation_id=eq.${encodeURIComponent(String(enrollment.installation_id))}&select=id`
  ) as Record<string, unknown>[];
  if (paired && paired.id !== old.id) return json({ error: "This app is paired as another TV already. Remove that one first, then pair it again." }, 409);

  const [device] = await supabaseJson(env, `${mine}&select=*`, {
    method: "PATCH", headers: { prefer: "return=representation" },
    body: JSON.stringify({
      installation_id: enrollment.installation_id, token_hash: enrollment.token_hash,
      platform: enrollment.platform, model: enrollment.model, app_version: enrollment.app_version,
      app_health: null, last_error: null, last_seen_at: new Date().toISOString(),
      config_version: (Number(old.config_version) || 0) + 1
    })
  }) as Record<string, unknown>[];
  if (!device) return json({ error: "Device not found." }, 404);
  await dropEnrollment(env, enrollment);
  // An install that still waited for the old app would make the new one install itself again.
  await supabaseJson(
    env, `/rest/v1/device_commands?device_id=eq.${encodeURIComponent(deviceId)}&owner_id=eq.${ownerId}&status=eq.pending&payload->>packageName=eq.glz.tv.app`,
    { method: "DELETE" }
  );
  return json({ device: enrichDeviceRecord(device) });
}

async function claimEnrollment(request: Request, env: Env): Promise<Response> {
  const user = await adminUser(request, env);
  const input = await body(request);
  const replaces = optionalString(input.replacesDeviceId, "replacesDeviceId", 64);
  if (replaces) return replaceDevice(env, String(user.id), replaces, input);
  const siteId = optionalString(input.siteId, "siteId", 64);
  if (siteId) {
    const sites = await supabaseJson(
      env,
      `/rest/v1/sites?id=eq.${encodeURIComponent(siteId)}&owner_id=eq.${user.id}&select=id`
    ) as Record<string, unknown>[];
    if (!sites[0]) return json({ error: "Location not found." }, 404);
  }

  const assignedPlaylistId = optionalString(
    input.assignedPlaylistId ?? input.assigned_playlist_id,
    "assignedPlaylistId",
    64
  );
  if (assignedPlaylistId) {
    const playlists = await supabaseJson(
      env,
      `/rest/v1/playlists?id=eq.${encodeURIComponent(assignedPlaylistId)}&owner_id=eq.${user.id}&target_app=in.(tv,both)&select=id`
    ) as Record<string, unknown>[];
    if (!playlists[0]) return json({ error: "TV playlist not found." }, 404);
  }

  const boxGroupId = optionalString(
    input.boxGroupId ?? input.box_group_id,
    "boxGroupId",
    64
  );
  let groupHasPlaylist = false;
  if (boxGroupId) {
    const groups = await supabaseJson(
      env,
      `/rest/v1/box_groups?id=eq.${encodeURIComponent(boxGroupId)}&owner_id=eq.${user.id}&select=id,playlist_id`
    ) as Record<string, unknown>[];
    if (!groups[0]) return json({ error: "Device group not found." }, 404);
    groupHasPlaylist = Boolean(groups[0].playlist_id);
  }

  const allowBlank = input.allowBlankPlaylist === true;
  if (!assignedPlaylistId && !groupHasPlaylist && !allowBlank) {
    return json({ error: "Please choose a TV playlist to load on initial sync." }, 400);
  }

  const enrollment = await waitingEnrollment(env, input);
  if (!enrollment) return json({ error: "Pairing code is invalid or expired." }, 404);

  const created = await supabaseJson(env, "/rest/v1/devices?on_conflict=installation_id&select=*", {
    method: "POST",
    headers: { prefer: "resolution=merge-duplicates,return=representation" },
    body: JSON.stringify({
      owner_id: user.id,
      installation_id: enrollment.installation_id,
      token_hash: enrollment.token_hash,
      platform: enrollment.platform,
      model: enrollment.model,
      app_version: enrollment.app_version,
      schedule_rules: { app_type: enrolledAppType(enrollment.platform, enrollment.app_version) },
      site_id: siteId,
      assigned_playlist_id: assignedPlaylistId,
      box_group_id: boxGroupId,
      name: input.name || "New TV",
      guest_name: input.guestName || input.viewerName || "Viewer",
      visible_apps: DEFAULT_VISIBLE_APPS,
      config_version: 1,
      last_seen_at: new Date().toISOString()
    })
  }) as Record<string, unknown>[];
  await dropEnrollment(env, enrollment);
  return json({ device: created[0] }, 201);
}

const VALID_UPDATE_CHANNELS = new Set(["production", "weekly", "biweekly", "monthly", "testing"]);

function normalizeUpdateChannel(value: unknown): string {
  const raw = String(value ?? "").trim().toLowerCase();
  if (raw === "family") return "weekly";
  if (raw === "rc") return "biweekly";
  if (raw === "beta") return "testing";
  return VALID_UPDATE_CHANNELS.has(raw) ? raw : "production";
}

function normalizeAppLanguage(value: unknown): string {
  const raw = String(value ?? "").trim().toLowerCase();
  return raw.startsWith("es") ? "es" : "en";
}

/** Which app an Android device should run: "auto" keeps whichever one is installed. */
function normalizeAppType(value: unknown): string {
  return value === "tv" || value === "mobile" ? value : "auto";
}

const LOOK_ID = /^[a-z]{1,20}$/;
/** Theme and accent for a TV, as ids the app knows. `at` tells the TV whether it already took this choice. */
function normalizeLook(value: unknown, at: unknown): Record<string, string> | null {
  const v = (value && typeof value === "object" ? value : {}) as Record<string, unknown>;
  const look: Record<string, string> = {};
  for (const key of ["theme", "accent"]) if (typeof v[key] === "string" && LOOK_ID.test(v[key] as string)) look[key] = v[key] as string;
  return Object.keys(look).length && typeof at === "string" ? { ...look, at } : null;
}

/** The type chosen in the app's setup. Only what differs from the app it runs is kept: "auto" follows the app. */
function enrolledAppType(platform: unknown, appVersion: unknown): string {
  const phoneApp = /-mob/i.test(String(appVersion ?? ""));
  if (platform === "Android Mobile") return phoneApp ? "auto" : "mobile";
  return platform === "Android TV" && phoneApp ? "tv" : "auto";
}

function enrichDeviceRecord(d: Record<string, unknown>): Record<string, unknown> {
  const rules = (d.schedule_rules && typeof d.schedule_rules === "object" && !Array.isArray(d.schedule_rules))
    ? d.schedule_rules as Record<string, unknown>
    : {};
  const updateChannel = normalizeUpdateChannel(d.update_channel ?? rules.update_channel ?? "production");
  const appLanguage = normalizeAppLanguage(d.app_language ?? rules.app_language ?? "en");
  return {
    ...d,
    update_channel: updateChannel,
    app_language: appLanguage,
    app_type: normalizeAppType(rules.app_type)
  };
}

function deviceLook(device: Record<string, unknown>): Record<string, string> | null {
  const look = (device.schedule_rules as { look?: { at?: unknown } } | null)?.look;
  return normalizeLook(look, look?.at);
}

async function listDevices(request: Request, env: Env): Promise<Response> {
  const user = await adminUser(request, env);
  const devices = await supabaseJson(
    env,
    `/rest/v1/devices?owner_id=eq.${user.id}&select=*&order=created_at.desc`
  ) as Record<string, unknown>[];
  const tenMinutesAgo = Date.now() - 10 * 60_000;
  const sanitized = devices.map((raw) => {
    const d = enrichDeviceRecord(raw);
    const isOnline = d.last_seen_at && new Date(String(d.last_seen_at)).getTime() > tenMinutesAgo;
    if (!isOnline && d.sync_status === "syncing") {
      return { ...d, sync_status: "queued", sync_message: "Interrupted (will resume on connect)", sync_progress: 0 };
    }
    return d;
  });
  return json({ devices: sanitized });
}

async function pushDevicesForOwner(
  env: Env,
  ownerId: string,
  onlineMessage = "Waiting for TV sync"
): Promise<{ syncedCount: number; onlineCount: number; totalDevices: number }> {
  const devices = await supabaseJson(
    env,
    `/rest/v1/devices?owner_id=eq.${encodeURIComponent(ownerId)}&select=id,config_version,last_seen_at`
  ) as Record<string, unknown>[];
  if (!Array.isArray(devices) || devices.length === 0) {
    return { syncedCount: 0, onlineCount: 0, totalDevices: 0 };
  }
  const token = crypto.randomUUID();
  const pushedAt = new Date().toISOString();
  const tenMinutesAgo = Date.now() - 10 * 60_000;
  let onlineCount = 0;
  await Promise.all(devices.map((device) => {
    const isOnline = device.last_seen_at && new Date(String(device.last_seen_at)).getTime() > tenMinutesAgo;
    if (isOnline) onlineCount++;
    return supabaseJson(env, `/rest/v1/devices?id=eq.${encodeURIComponent(String(device.id))}&owner_id=eq.${encodeURIComponent(ownerId)}`, {
      method: "PATCH",
      body: JSON.stringify({
        config_version: Number(device.config_version || 0) + 1,
        force_refresh_token: token,
        sync_status: "queued",
        sync_progress: 0,
        sync_message: isOnline ? onlineMessage : "Queued (TV offline)",
        sync_updated_at: pushedAt
      })
    });
  }));
  return { syncedCount: devices.length, onlineCount, totalDevices: devices.length };
}

async function syncAllDevices(request: Request, env: Env): Promise<Response> {
  const user = await adminUser(request, env);
  const result = await pushDevicesForOwner(env, user.id);
  return json({ ok: true, ...result });
}

async function updateDevice(request: Request, env: Env, deviceId: string): Promise<Response> {
  const user = await adminUser(request, env);
  const input = await body(request);
  const currentRows = await supabaseJson(
    env,
    `/rest/v1/devices?id=eq.${encodeURIComponent(deviceId)}&owner_id=eq.${user.id}&select=config_version,last_seen_at,sync_status,schedule_rules`
  ) as Record<string, unknown>[];
  if (!currentRows[0]) return json({ error: "Device not found." }, 404);
  const allowed = [
    "name", "guest_name", "playlist_url", "epg_url", "request_headers",
    "visible_apps", "theme_mode", "weather_location", "start_destination",
    "captions_enabled", "captions_language", "auto_start", "resume_last_channel",
    "osd_timeout_seconds", "auto_update", "wifi_only", "keep_awake_home", "home_preview_channel_id",
    "custom_connection_label", "custom_isp_name", "sports_bar_kiosk_enabled",
    "update_channel", "app_language",
    "room_number", "arrival_date", "departure_date", "site_id", "assigned_playlist_id", "box_group_id"
  ];
  const patch = Object.fromEntries(Object.entries(input).filter(([key]) => allowed.includes(key)));
  const existingRules = (currentRows[0].schedule_rules && typeof currentRows[0].schedule_rules === "object" && !Array.isArray(currentRows[0].schedule_rules))
    ? { ...(currentRows[0].schedule_rules as Record<string, unknown>) }
    : {};
  if ("update_channel" in input) {
    const normalizedRing = normalizeUpdateChannel(input.update_channel);
    patch.update_channel = normalizedRing;
    existingRules.update_channel = normalizedRing;
    patch.schedule_rules = existingRules;
  }
  if ("app_language" in input) {
    const normalizedLang = normalizeAppLanguage(input.app_language);
    patch.app_language = normalizedLang;
    existingRules.app_language = normalizedLang;
    patch.schedule_rules = existingRules;
  }
  if ("app_type" in input) {
    existingRules.app_type = normalizeAppType(input.app_type);
    patch.schedule_rules = existingRules;
  }
  if ("look" in input) {
    const look = normalizeLook(input.look, new Date().toISOString());
    if (!look) throw new Error("Invalid look");
    existingRules.look = look;
    patch.schedule_rules = existingRules;
  }
  if ("site_id" in input) {
    const siteId = optionalString(input.site_id, "siteId", 64);
    if (siteId) {
      const sites = await supabaseJson(
        env,
        `/rest/v1/sites?id=eq.${encodeURIComponent(siteId)}&owner_id=eq.${user.id}&select=id`
      ) as Record<string, unknown>[];
      if (!sites[0]) return json({ error: "Location not found." }, 404);
    }
    patch.site_id = siteId;
  }
  if ("assigned_playlist_id" in input) {
    const playlistId = optionalString(input.assigned_playlist_id, "assignedPlaylistId", 64);
    if (playlistId) {
      const playlists = await supabaseJson(
        env,
        `/rest/v1/playlists?id=eq.${encodeURIComponent(playlistId)}&owner_id=eq.${user.id}&target_app=in.(tv,both)&select=id`
      ) as Record<string, unknown>[];
      if (!playlists[0]) return json({ error: "TV playlist not found." }, 404);
    }
    patch.assigned_playlist_id = playlistId;
  }
  if ("box_group_id" in input) {
    const groupId = optionalString(input.box_group_id, "boxGroupId", 64);
    if (groupId) {
      const groups = await supabaseJson(env,
        `/rest/v1/box_groups?id=eq.${encodeURIComponent(groupId)}&owner_id=eq.${user.id}&select=id`
      ) as Record<string, unknown>[];
      if (!groups[0]) return json({ error: "Box group not found." }, 404);
    }
    patch.box_group_id = groupId;
  }

  const tenMinutesAgo = Date.now() - 10 * 60_000;
  const isOnline = currentRows[0].last_seen_at && (new Date(String(currentRows[0].last_seen_at)).getTime() > tenMinutesAgo);
  const shouldSync = input.queue_sync !== false && input.sync !== false;

  if (shouldSync) {
    patch.config_version = Number(currentRows[0].config_version || 0) + 1;
    patch.sync_status = "queued";
    patch.sync_progress = 0;
    patch.sync_message = isOnline ? "Waiting for TV sync" : "Queued (TV offline, will sync on boot)";
  }

  patch.updated_at = new Date().toISOString();
  patch.sync_updated_at = patch.updated_at;
  let devices: Record<string, unknown>[];
  try {
    devices = await supabaseJson(
      env,
      `/rest/v1/devices?id=eq.${encodeURIComponent(deviceId)}&owner_id=eq.${user.id}&select=*`,
      {
        method: "PATCH",
        headers: { prefer: "return=representation" },
        body: JSON.stringify(patch)
      }
    ) as Record<string, unknown>[];
  } catch (err) {
    // Fallback if migration 028 (update_channel / app_language columns) hasn't been applied yet
    const fallbackPatch = { ...patch };
    delete fallbackPatch.update_channel;
    delete fallbackPatch.app_language;
    devices = await supabaseJson(
      env,
      `/rest/v1/devices?id=eq.${encodeURIComponent(deviceId)}&owner_id=eq.${user.id}&select=*`,
      {
        method: "PATCH",
        headers: { prefer: "return=representation" },
        body: JSON.stringify(fallbackPatch)
      }
    ) as Record<string, unknown>[];
  }
  if (!devices[0]) return json({ error: "Device not found." }, 404);
  return json({ device: enrichDeviceRecord(devices[0]), isOnline: Boolean(isOnline) });
}

async function forceRefreshDevice(request: Request, env: Env, deviceId: string): Promise<Response> {
  const user = await adminUser(request, env);
  const currentRows = await supabaseJson(
    env,
    `/rest/v1/devices?id=eq.${encodeURIComponent(deviceId)}&owner_id=eq.${user.id}&select=config_version,last_seen_at`
  ) as Record<string, unknown>[];
  if (!currentRows[0]) return json({ error: "Device not found." }, 404);

  const tenMinutesAgo = Date.now() - 10 * 60_000;
  const isOnline = currentRows[0].last_seen_at && (new Date(String(currentRows[0].last_seen_at)).getTime() > tenMinutesAgo);

  const token = new Date().toISOString();
  const patch = {
    force_refresh_token: token,
    config_version: Number(currentRows[0].config_version || 0) + 1,
    updated_at: token,
    sync_status: "queued",
    sync_progress: 0,
    sync_message: isOnline ? "Waiting for TV" : "Force refresh queued (TV offline)",
    sync_updated_at: token
  };
  const devices = await supabaseJson(
    env,
    `/rest/v1/devices?id=eq.${encodeURIComponent(deviceId)}&owner_id=eq.${user.id}&select=*`,
    {
      method: "PATCH",
      headers: { prefer: "return=representation" },
      body: JSON.stringify(patch)
    }
  ) as Record<string, unknown>[];
  await supabaseJson(env, "/rest/v1/device_commands?select=*", {
    method: "POST", headers: { prefer: "return=representation" },
    body: JSON.stringify({
      owner_id: user.id, device_id: deviceId, action: "force_refresh",
      payload: { timestamp: token }
    })
  });
  return json({ ok: true, device: enrichDeviceRecord(devices[0]), isOnline: Boolean(isOnline) });
}

/** Apps before 1.48 don't know "check_update"; they do know how to install an app from a link. */
function appUpdateCommand(appVersion: unknown, latest: string, install: boolean): { action: string; payload: Record<string, unknown> } {
  const [major, week] = String(appVersion ?? "").split(".").map(Number);
  const old = major > 20 || (major === 1 && week < 48);
  if (install && old && latest) {
    return {
      action: "install_app",
      payload: {
        name: "GLZ TV", packageName: "glz.tv.app", sourceType: "repository", versionName: latest,
        sourceUrl: `https://github.com/yadielglz/glz-tv/releases/download/v${latest}/GLZ-TV-${latest}.apk`
      }
    };
  }
  // install: the TV downloads and installs right away (Android 12+: no prompt, the app restarts).
  return { action: "check_update", payload: { timestamp: new Date().toISOString(), install } };
}
/** The newest release, as the Hub page read it from GitHub (GitHub refuses the Worker's shared address too often). */
const releaseNumber = (value: unknown) => typeof value === "string" && /^\d{1,2}(\.\d{1,2}){3}$/.test(value) ? value : "";

/** A TV that is off gets it when it is next on, once. */
async function queueAppUpdates(env: Env, ownerId: string, devices: Record<string, unknown>[], latest: string, install: boolean): Promise<number> {
  if (!devices.length) return 0;
  const waiting = await supabaseJson(
    env,
    `/rest/v1/device_commands?owner_id=eq.${ownerId}&status=eq.pending&action=in.(check_update,install_app)&select=device_id,action,payload`
  ) as Record<string, unknown>[];
  const has = new Set((waiting || []).filter((row) => {
    const payload = (row.payload || {}) as Record<string, unknown>;
    return row.action === "check_update" ? !install || payload.install === true : payload.packageName === "glz.tv.app";
  }).map((row) => String(row.device_id)));
  const rows = devices.filter((device) => !has.has(String(device.id)))
    .map((device) => ({ owner_id: ownerId, device_id: device.id, ...appUpdateCommand(device.app_version, latest, install) }));
  if (rows.length) await supabaseJson(env, "/rest/v1/device_commands", { method: "POST", headers: { prefer: "return=minimal" }, body: JSON.stringify(rows) });
  return rows.length;
}
const seenLately = (device: Record<string, unknown>) =>
  Boolean(device.last_seen_at) && new Date(String(device.last_seen_at)).getTime() > Date.now() - 10 * 60_000;

async function checkUpdateDevice(request: Request, env: Env, deviceId: string, install = false): Promise<Response> {
  const user = await adminUser(request, env);
  const input = await body(request).catch(() => ({})) as Record<string, unknown>;
  const rows = await supabaseJson(
    env,
    `/rest/v1/devices?id=eq.${encodeURIComponent(deviceId)}&owner_id=eq.${user.id}&select=id,app_version,last_seen_at`
  ) as Record<string, unknown>[];
  if (!rows[0]) return json({ error: "Device not found." }, 404);
  await queueAppUpdates(env, user.id, [rows[0]], releaseNumber(input.latest), install);
  return json({ ok: true, isOnline: seenLately(rows[0]) });
}

async function unpairDevice(request: Request, env: Env, deviceId: string): Promise<Response> {
  const user = await adminUser(request, env);
  const devices = await supabaseJson(
    env,
    `/rest/v1/devices?id=eq.${encodeURIComponent(deviceId)}&owner_id=eq.${user.id}&select=installation_id`
  ) as Record<string, unknown>[];
  if (!devices[0]) return json({ error: "Device not found." }, 404);
  await supabaseJson(
    env,
    `/rest/v1/enrollments?installation_id=eq.${encodeURIComponent(String(devices[0].installation_id))}`,
    { method: "DELETE" }
  );
  await supabaseJson(
    env,
    `/rest/v1/devices?id=eq.${encodeURIComponent(deviceId)}&owner_id=eq.${user.id}`,
    { method: "DELETE" }
  );
  return json({ ok: true });
}

// Shared by Android configuration and Roku guide projection to keep source selection identical.
async function deviceSources(request: Request, env: Env, device: Record<string, unknown>) {
  const origin = new URL(request.url).origin;
  const managedPlaylistUrl = `${origin}/api/v1/devices/playlist.m3u`;
  let managedEpgUrl: unknown = null;
  let groupPlaylistId: unknown = null;
  let playlistUpdatedAt = "";
  if (device.box_group_id) {
    const groups = await supabaseJson(env,
      `/rest/v1/box_groups?id=eq.${encodeURIComponent(String(device.box_group_id))}&owner_id=eq.${device.owner_id}&select=playlist_id`
    ) as Record<string, unknown>[];
    groupPlaylistId = groups[0]?.playlist_id ?? null;
  }
  const effectivePlaylistId = device.assigned_playlist_id || groupPlaylistId || null;
  const hasManagedAssignment = Boolean(effectivePlaylistId);
  const playlistUrl = hasManagedAssignment ? managedPlaylistUrl : (device.playlist_url || managedPlaylistUrl);
  if (hasManagedAssignment) {
    const playlistFilter = `owner_id=eq.${device.owner_id}&id=eq.${encodeURIComponent(String(effectivePlaylistId))}`;
    const assigned = await supabaseJson(env, `/rest/v1/playlists?${playlistFilter}&select=id,epg_url,updated_at`) as Record<string, unknown>[];
    for (const pl of assigned) {
      if (typeof pl.epg_url === "string" && pl.epg_url.trim() && !managedEpgUrl) {
        managedEpgUrl = pl.epg_url.trim();
      }
      if (typeof pl.updated_at === "string" && pl.updated_at > playlistUpdatedAt) {
        playlistUpdatedAt = pl.updated_at;
      }
    }
  }
  return {
    playlistUrl,
    epgUrl: hasManagedAssignment ? (managedEpgUrl || device.epg_url || null) : (device.epg_url || managedEpgUrl || null),
    effectivePlaylistId: effectivePlaylistId ? String(effectivePlaylistId) : null,
    playlistUpdatedAt
  };
}

/** Channel number → backup link, for the channels of a lineup that have one. The Android app has always read this. */
async function backupLinks(env: Env, playlistId: string | null): Promise<Record<string, string[]>> {
  if (!playlistId) return {};
  const rows = await supabaseJson(
    env,
    `/rest/v1/playlist_items?playlist_id=eq.${encodeURIComponent(playlistId)}&metadata->>backup_url=not.is.null&select=metadata&order=position.asc`
  ).catch(() => []) as Record<string, unknown>[];
  const links: Record<string, string[]> = {};
  for (const row of Array.isArray(rows) ? rows : []) {
    const metadata = channelMetadata(row);
    const number = channelNumberOf(metadata);
    const link = typeof metadata.backup_url === "string" ? metadata.backup_url.trim() : "";
    // The app keeps them as "number = link, link", so a comma inside a link has to be escaped.
    if (number && isHttpsUrl(link)) links[number] = [link.replace(/,/g, "%2C")];
  }
  return links;
}

async function deviceConfig(request: Request, env: Env): Promise<Response> {
  const device = await deviceForToken(request, env);
  if (device.sync_status === "queued") {
    supabaseJson(env, `/rest/v1/devices?id=eq.${device.id}`, {
      method: "PATCH",
      headers: { prefer: "return=minimal" },
      body: JSON.stringify({
        sync_status: "syncing",
        sync_progress: 25,
        sync_message: "TV applying configuration",
        sync_updated_at: new Date().toISOString()
      })
    }).catch(() => null);
  }
  const [
    sources,
    siteProfiles,
    fallbackProfiles,
    movies,
    commands,
    radioRows,
    eventRows,
    epgRows
  ] = await Promise.all([
    deviceSources(request, env, device),
    device.site_id
      ? supabaseJson(env,
          `/rest/v1/guest_experience_profiles?site_id=eq.${device.site_id}&owner_id=eq.${device.owner_id}&select=*`
        ) as Promise<Record<string, unknown>[]>
      : Promise.resolve([] as Record<string, unknown>[]),
    // Fallback to the owner's most recently updated guest experience so branding, hero image
    // and welcome copy still reach the screen when the device has no site or site profile.
    supabaseJson(env,
      `/rest/v1/guest_experience_profiles?owner_id=eq.${device.owner_id}&select=*&order=updated_at.desc&limit=1`
    ) as Promise<Record<string, unknown>[]>,
    supabaseJson(env,
      `/rest/v1/movies?owner_id=eq.${device.owner_id}&is_active=eq.true&show_on_home=eq.true&select=id,title,stream_url,poster_url,backdrop_url,description,release_year,runtime_minutes,genres,request_headers&order=sort_order.asc,created_at.desc`
    ) as Promise<Record<string, unknown>[]>,
    supabaseJson(env,
      `/rest/v1/device_commands?device_id=eq.${device.id}&status=eq.pending&select=*&order=created_at.asc&limit=10`
    ).catch(() => []) as Promise<Record<string, unknown>[]>,
    supabaseJson(env,
      `/rest/v1/radio_stations?owner_id=eq.${device.owner_id}&is_active=eq.true&select=id,updated_at&order=id.asc`
    ).catch(() => []) as Promise<Record<string, unknown>[]>,
    supabaseJson(env,
      `/rest/v1/event_channels?status=neq.disabled&select=id,tvg_id,title,stream_url,backup_stream_url,channel_number,start_time,end_time,status,is_online&order=id.asc`
    ).catch(() => []) as Promise<Record<string, unknown>[]>,
    supabaseJson(env,
      `/rest/v1/epg_guides?owner_id=eq.${device.owner_id}&select=playlist_id,updated_at,programme_count`
    ).catch(() => []) as Promise<Record<string, unknown>[]>
  ]);

  const { playlistUrl, epgUrl: rawEpgUrl, effectivePlaylistId, playlistUpdatedAt } = sources;
  const channelFallbacks = await backupLinks(env, effectivePlaylistId);
  const profile = siteProfiles[0] ?? fallbackProfiles[0] ?? {};
  const pendingCommandList = Array.isArray(commands) ? commands : [];
  if (pendingCommandList.length) {
    const ids = pendingCommandList.map((command) => command.id).join(",");
    await supabaseJson(env, `/rest/v1/device_commands?id=in.(${ids})`, {
      method: "PATCH",
      headers: { prefer: "return=minimal" },
      body: JSON.stringify({ status: "delivered", delivered_at: new Date().toISOString() })
    }).catch(() => null);
  }

  const eventSignature = Array.isArray(eventRows)
    ? computeEventChannelsFingerprint(eventRows)
    : "";
  const matchingEpgRows = Array.isArray(epgRows)
    ? (effectivePlaylistId
        ? epgRows.filter((row) => String(row.playlist_id || "") === effectivePlaylistId)
        : epgRows)
    : [];
  let epgGuideUpdatedAt = "";
  let hasPublishedManagedGuide = false;
  for (const row of matchingEpgRows) {
    if (typeof row.updated_at === "string" && row.updated_at > epgGuideUpdatedAt) {
      epgGuideUpdatedAt = row.updated_at;
    }
    if (Number(row.programme_count || 0) > 0) {
      hasPublishedManagedGuide = true;
    }
  }
  const epgUrl = rawEpgUrl || (effectivePlaylistId && hasPublishedManagedGuide
    ? `${new URL(request.url).origin}/api/v1/guides/${effectivePlaylistId}.xml.gz`
    : null);
  const radioList = Array.isArray(radioRows) ? radioRows : [];

  const [playlistRevision, epgRevision, radioVersion] = await Promise.all([
    sha256([
      String(playlistUrl ?? ""),
      playlistUpdatedAt,
      String(device.assigned_playlist_id ?? ""),
      String(device.box_group_id ?? ""),
      String(device.channel_policy_mode ?? ""),
      String(device.force_refresh_token ?? ""),
      eventSignature,
      // Only when there are any, so TVs don't reload their channels just because this exists.
      ...(Object.keys(channelFallbacks).length ? [JSON.stringify(channelFallbacks)] : [])
    ].join("::")),
    sha256([
      String(epgUrl ?? ""),
      epgGuideUpdatedAt,
      String(device.force_refresh_token ?? ""),
      eventSignature
    ].join("::")),
    radioList.length
      ? sha256(radioList.map((row) => `${row.id ?? ""}:${row.updated_at ?? ""}`).join("|"))
      : Promise.resolve("empty")
  ]);

  const enrichedDevice = enrichDeviceRecord(device);
  return json({
    version: device.config_version,
    experienceVersion: profile.updated_at ?? "default",
    playlistRevision,
    epgRevision,
    radioVersion,
    deviceName: device.name,
    guestName: device.guest_name,
    playlistUrl,
    epgUrl,
    requestHeaders: device.request_headers ?? {},
    channelFallbacks,
    visibleApps: device.visible_apps ?? [],
    themeMode: device.theme_mode,
    weatherLocation: device.weather_location,
    customConnectionLabel: device.custom_connection_label ?? null,
    customIspName: device.custom_isp_name ?? null,
    startDestination: device.start_destination,
    captionsEnabled: device.captions_enabled,
    captionsLanguage: device.captions_language,
    appLanguage: enrichedDevice.app_language ?? "en",
    autoStart: device.auto_start,
    resumeLastChannel: device.resume_last_channel,
    keepAwakeHome: device.keep_awake_home ?? false,
    homePreviewChannelId: device.home_preview_channel_id ?? null,
    sportsBarKioskEnabled: device.sports_bar_kiosk_enabled ?? false,
    osdTimeoutSeconds: device.osd_timeout_seconds ?? 8,
    autoUpdate: device.auto_update ?? true,
    wifiOnly: device.wifi_only ?? false,
    updateChannel: enrichedDevice.update_channel ?? "production",
    appType: enrichedDevice.app_type as string,
    look: deviceLook(device),
    forceRefreshToken: device.force_refresh_token ?? null,
    commands: pendingCommandList,
    movies: (await expandMoviesForClients(env, movies)).map((movie) => ({
      id: movie.id,
      title: movie.title,
      streamUrl: movie.stream_url,
      // "youtube": play youtubeId (or youtubePlaylistId) in YouTube's own player / the YouTube app.
      source: movie.source,
      youtubeId: movie.youtube_id ?? null,
      youtubePlaylistId: movie.youtube_playlist_id ?? null,
      youtubeLive: movie.youtube_live ?? false,
      posterUrl: movie.poster_url ?? null,
      backdropUrl: movie.backdrop_url ?? null,
      description: movie.description ?? "",
      releaseYear: movie.release_year ?? null,
      runtimeMinutes: movie.runtime_minutes ?? null,
      genres: movie.genres ?? [],
      requestHeaders: movie.request_headers ?? {}
    })),
    guestExperience: {
      propertyName: profile.property_name ?? "",
      welcomeMessage: profile.welcome_message ?? "",
      logoUrl: profile.logo_url ?? null,
      heroImageUrl: profile.hero_image_url ?? null,
      wifiName: profile.wifi_name ?? null,
      wifiInstructions: profile.wifi_instructions ?? null,
      checkoutTime: profile.checkout_time ?? null,
      frontDesk: profile.front_desk ?? null,
      noticeTitle: profile.notice_title ?? null,
      noticeBody: profile.notice_body ?? null,
      services: profile.services ?? [],
      roomNumber: device.room_number ?? null,
      arrivalDate: device.arrival_date ?? null,
      departureDate: device.departure_date ?? null
    }
  });
}

async function listBoxGroups(request: Request, env: Env): Promise<Response> {
  const user = await adminUser(request, env);
  const groups = await supabaseJson(env,
    `/rest/v1/box_groups?owner_id=eq.${user.id}&select=*,devices(id,name)&order=name.asc`
  ) as Record<string, unknown>[];
  return json({ groups });
}

async function createBoxGroup(request: Request, env: Env): Promise<Response> {
  const user = await adminUser(request, env); const input = await body(request);
  const playlistId = optionalString(input.playlistId || input.playlist_id, "playlistId", 64);
  if (playlistId) {
    const playlists = await supabaseJson(env, `/rest/v1/playlists?id=eq.${encodeURIComponent(playlistId)}&owner_id=eq.${user.id}&select=id`) as Record<string, unknown>[];
    if (!playlists[0]) return json({ error: "Playlist not found." }, 404);
  }
  const defaultPolicy = input.defaultPolicy === 'block' ? 'block' : 'allow';
  const rows = await supabaseJson(env, "/rest/v1/box_groups?select=*", { method: "POST", headers: { prefer: "return=representation" }, body: JSON.stringify({ owner_id: user.id, name: requiredString(input.name, "group name", 100), playlist_id: playlistId, default_channel_policy: defaultPolicy }) }) as Record<string, unknown>[];
  return json({ group: rows[0] }, 201);
}

async function updateBoxGroup(request: Request, env: Env, groupId: string): Promise<Response> {
  const user = await adminUser(request, env); const input = await body(request); const patch: Record<string, unknown> = { updated_at: new Date().toISOString() };
  if (input.name !== undefined) patch.name = requiredString(input.name, "group name", 100);
  if (input.defaultPolicy !== undefined) patch.default_channel_policy = input.defaultPolicy === 'block' ? 'block' : 'allow';
  if (input.playlistId !== undefined || input.playlist_id !== undefined) {
    const playlistId = optionalString(input.playlistId || input.playlist_id, "playlistId", 64);
    if (playlistId) {
      const playlists = await supabaseJson(env, `/rest/v1/playlists?id=eq.${encodeURIComponent(playlistId)}&owner_id=eq.${user.id}&select=id`) as Record<string, unknown>[];
      if (!playlists[0]) return json({ error: "Playlist not found." }, 404);
    }
    patch.playlist_id = playlistId;
  }
  const rows = await supabaseJson(env, `/rest/v1/box_groups?id=eq.${encodeURIComponent(groupId)}&owner_id=eq.${user.id}&select=*`, { method: "PATCH", headers: { prefer: "return=representation" }, body: JSON.stringify(patch) }) as Record<string, unknown>[];
  if (!rows[0]) return json({ error: "Box group not found." }, 404);
  return json({ group: rows[0] });
}

async function deleteBoxGroup(request: Request, env: Env, groupId: string): Promise<Response> {
  const user = await adminUser(request, env);
  await supabaseJson(env, `/rest/v1/box_groups?id=eq.${encodeURIComponent(groupId)}&owner_id=eq.${user.id}`, { method: "DELETE" });
  return json({ ok: true });
}

async function channelPolicy(request: Request, env: Env, targetType: string, targetId: string): Promise<Response> {
  const user = await adminUser(request, env);
  if (!['group', 'device'].includes(targetType)) throw new Error("Invalid policy target");
  const targetTable = targetType === 'group' ? 'box_groups' : 'devices';
  const targets = await supabaseJson(env, `/rest/v1/${targetTable}?id=eq.${encodeURIComponent(targetId)}&owner_id=eq.${user.id}&select=id`) as Record<string, unknown>[];
  if (!targets[0]) return json({ error: "Policy target not found." }, 404);
  if (request.method === "GET") {
    const rules = await supabaseJson(env, `/rest/v1/channel_policy_rules?target_type=eq.${targetType}&target_id=eq.${encodeURIComponent(targetId)}&owner_id=eq.${user.id}&select=playlist_item_id,decision,playlist_id`) as Record<string, unknown>[];
    const settings = await supabaseJson(env, `/rest/v1/${targetTable}?id=eq.${encodeURIComponent(targetId)}&owner_id=eq.${user.id}&select=${targetType === 'group' ? 'default_channel_policy' : 'channel_policy_mode'}`) as Record<string, unknown>[];
    return json({ rules, defaultPolicy: targetType === 'group' ? settings[0]?.default_channel_policy : settings[0]?.channel_policy_mode });
  }
  const input = await body(request); const playlistId = requiredString(input.playlistId || input.playlist_id, "playlistId", 64);
  const playlists = await supabaseJson(env, `/rest/v1/playlists?id=eq.${encodeURIComponent(playlistId)}&owner_id=eq.${user.id}&select=id,playlist_items(id)`) as Record<string, unknown>[];
  if (!playlists[0]) return json({ error: "Playlist not found." }, 404);
  const validIds = new Set(((playlists[0].playlist_items as Record<string, unknown>[]) || []).map((item) => String(item.id)));
  if (!Array.isArray(input.rules) || input.rules.length > 3000) throw new Error("Invalid channel policy");
  const rules = input.rules.map((value, index) => {
    if (!value || typeof value !== 'object' || Array.isArray(value)) throw new Error(`Invalid policy rule ${index + 1}`);
    const rule = value as Record<string, unknown>; const itemId = requiredString(rule.playlistItemId || rule.playlist_item_id, `policy channel ${index + 1}`, 64);
    const decision = requiredString(rule.decision, `policy decision ${index + 1}`, 10);
    if (!validIds.has(itemId) || !['allow', 'block'].includes(decision)) throw new Error(`Invalid policy rule ${index + 1}`);
    return { owner_id: user.id, playlist_id: playlistId, target_type: targetType, target_id: targetId, playlist_item_id: itemId, decision };
  });
  await supabaseJson(env, `/rest/v1/channel_policy_rules?target_type=eq.${targetType}&target_id=eq.${encodeURIComponent(targetId)}`, { method: "DELETE" });
  if (rules.length) await supabaseJson(env, "/rest/v1/channel_policy_rules", { method: "POST", body: JSON.stringify(rules) });
  const defaultPolicy = targetType === 'group'
    ? (input.defaultPolicy === 'block' ? 'block' : 'allow')
    : (['inherit', 'allow', 'block'].includes(String(input.defaultPolicy)) ? String(input.defaultPolicy) : 'inherit');
  await supabaseJson(env, `/rest/v1/${targetTable}?id=eq.${encodeURIComponent(targetId)}&owner_id=eq.${user.id}`, {
    method: 'PATCH', body: JSON.stringify(targetType === 'group' ? { default_channel_policy: defaultPolicy } : { channel_policy_mode: defaultPolicy })
  });
  const shouldSync = input.queue_sync !== false && input.sync !== false;
  let pushedDevicesCount = 0;
  if (shouldSync) {
    const tenMinutesAgo = Date.now() - 10 * 60_000;
    const refreshFilter = targetType === 'device' ? `id=eq.${encodeURIComponent(targetId)}` : `box_group_id=eq.${encodeURIComponent(targetId)}`;
    const affectedDevices = await supabaseJson(env, `/rest/v1/devices?owner_id=eq.${user.id}&${refreshFilter}&select=id,config_version,last_seen_at`) as Record<string, unknown>[];
    pushedDevicesCount = affectedDevices.length;
    const token = crypto.randomUUID();
    const tokenTime = new Date().toISOString();
    await Promise.all(affectedDevices.map((device) => {
      const isOnline = device.last_seen_at && new Date(String(device.last_seen_at)).getTime() > tenMinutesAgo;
      return supabaseJson(env, `/rest/v1/devices?id=eq.${device.id}&owner_id=eq.${user.id}`, {
        method: "PATCH", body: JSON.stringify({
          config_version: Number(device.config_version || 0) + 1,
          force_refresh_token: token,
          sync_status: "queued",
          sync_progress: 0,
          sync_message: isOnline ? "Updating channel policy" : "Queued (TV offline)",
          sync_updated_at: tokenTime
        })
      });
    }));
  }
  return json({ ok: true, rules: rules.length, pushedDevices: pushedDevicesCount });
}

async function getGuestExperience(request: Request, env: Env): Promise<Response> {
  const user = await adminUser(request, env);
  const siteId = optionalString(new URL(request.url).searchParams.get("siteId"), "siteId", 64);
  if (!siteId) return json({ profile: null });
  const profiles = await supabaseJson(env,
    `/rest/v1/guest_experience_profiles?owner_id=eq.${user.id}&site_id=eq.${encodeURIComponent(siteId)}&select=*`
  ) as Record<string, unknown>[];
  return json({ profile: profiles[0] ?? null });
}

// ── Wallpapers: a picture or video loop uploaded for a location ──────────────
const WALLPAPER_TYPES: Record<string, string> = { "video/mp4": "mp4", "video/webm": "webm", "image/jpeg": "jpg", "image/png": "png", "image/webp": "webp" };
const WALLPAPER_MAX = 95 * 1024 * 1024; // Cloudflare refuses bodies over 100 MB before they get here.
const WALLPAPER_PREFIX = "wallpapers/";

/** The file is the body. Answers with the link to put in `hero_image_url`; nothing changes on TVs until that is saved. */
async function uploadWallpaper(request: Request, env: Env, ctx: ExecutionContext): Promise<Response> {
  const user = await adminUser(request, env);
  const type = (request.headers.get("content-type") || "").split(";")[0].trim().toLowerCase();
  const extension = Object.hasOwn(WALLPAPER_TYPES, type) ? WALLPAPER_TYPES[type] : "";
  if (!extension) return json({ error: "Use an MP4 or WebM video, or a JPG, PNG or WebP picture." }, 415);
  const size = Number(request.headers.get("content-length"));
  if (!size || !request.body) throw new Error("Invalid file: it is empty.");
  if (size > WALLPAPER_MAX) return json({ error: "That file is over 95 MB. Use a shorter or smaller one." }, 413);
  const name = `${crypto.randomUUID()}.${extension}`;
  await env.EPG_BUCKET.put(WALLPAPER_PREFIX + name, request.body, { httpMetadata: { contentType: type }, customMetadata: { owner: user.id } });
  ctx.waitUntil(removeUnusedWallpapers(env, user.id).catch((error) => console.error(JSON.stringify({ event: "wallpaper_cleanup_failed", message: String(error) }))));
  return json({ url: `${new URL(request.url).origin}/media/${WALLPAPER_PREFIX}${name}` }, 201);
}

/** Uploads no location uses. A day old, so one that is waiting for Save stays. */
async function removeUnusedWallpapers(env: Env, ownerId: string): Promise<void> {
  const profiles = await supabaseJson(env, `/rest/v1/guest_experience_profiles?owner_id=eq.${encodeURIComponent(ownerId)}&select=hero_image_url`) as { hero_image_url?: string | null }[];
  if (!Array.isArray(profiles)) return;
  const links = profiles.map((profile) => profile.hero_image_url || "");
  const { objects } = await env.EPG_BUCKET.list({ prefix: WALLPAPER_PREFIX, include: ["customMetadata"] });
  const unused = objects.filter((object) => object.customMetadata?.owner === ownerId && Date.now() - object.uploaded.getTime() > 86_400_000
    && !links.some((link) => link.includes(object.key))).map((object) => object.key);
  if (unused.length) await env.EPG_BUCKET.delete(unused);
}

/** Players ask for videos in parts, and some refuse one that can't be. */
async function serveWallpaper(request: Request, env: Env, name: string): Promise<Response> {
  const key = WALLPAPER_PREFIX + name;
  const file = await env.EPG_BUCKET.head(key);
  if (!file) return new Response("Not found", { status: 404 });
  const headers = new Headers({
    "content-type": file.httpMetadata?.contentType || "application/octet-stream", "x-content-type-options": "nosniff", etag: file.httpEtag,
    "accept-ranges": "bytes", "cache-control": "public, max-age=31536000, immutable", "access-control-allow-origin": "*"
  });
  if (request.headers.get("if-none-match") === file.httpEtag) return new Response(null, { status: 304, headers });
  let [offset, length, status] = [0, file.size, 200];
  const asked = request.headers.get("range")?.match(/^bytes=(\d*)-(\d*)$/);
  if (asked && (asked[1] || asked[2])) {
    offset = asked[1] ? Number(asked[1]) : Math.max(0, file.size - Number(asked[2]));
    const last = asked[1] && asked[2] ? Math.min(Number(asked[2]), file.size - 1) : file.size - 1;
    if (offset > last) return new Response(null, { status: 416, headers: { "content-range": `bytes */${file.size}` } });
    [length, status] = [last - offset + 1, 206];
    headers.set("content-range", `bytes ${offset}-${last}/${file.size}`);
  }
  headers.set("content-length", String(length));
  if (request.method === "HEAD") return new Response(null, { status, headers });
  const part = await env.EPG_BUCKET.get(key, status === 206 ? { range: { offset, length } } : undefined);
  return part ? new Response(part.body, { status, headers }) : new Response("Not found", { status: 404 });
}

async function updateGuestExperience(request: Request, env: Env): Promise<Response> {
  const user = await adminUser(request, env);
  const input = await body(request);
  const siteId = requiredString(input.site_id, "siteId", 64);
  const sites = await supabaseJson(
    env,
    `/rest/v1/sites?id=eq.${encodeURIComponent(siteId)}&owner_id=eq.${user.id}&select=id`
  ) as Record<string, unknown>[];
  if (!sites[0]) return json({ error: "Location not found." }, 404);
  const profile = {
    owner_id: user.id,
    site_id: siteId,
    property_name: requiredString(input.property_name, "brand name", 100),
    welcome_message: requiredString(input.welcome_message, "welcome message", 180),
    logo_url: optionalString(input.logo_url, "logo URL"),
    hero_image_url: optionalString(input.hero_image_url, "hero image URL"),
    wifi_name: optionalString(input.wifi_name, "Wi-Fi name", 100),
    wifi_instructions: optionalString(input.wifi_instructions, "Wi-Fi instructions", 300),
    checkout_time: optionalString(input.checkout_time, "support hours", 40),
    front_desk: optionalString(input.front_desk, "support contact", 100),
    notice_title: optionalString(input.notice_title, "notice title", 100),
    notice_body: optionalString(input.notice_body, "notice body", 500),
    services: guestServices(input.services ?? []),
    updated_at: new Date().toISOString()
  };
  for (const key of ["logo_url", "hero_image_url"] as const) {
    if (profile[key] && !isHttpsUrl(profile[key])) throw new Error(`Invalid ${key.replace("_", " ")}`);
  }
  const profiles = await supabaseJson(env,
    "/rest/v1/guest_experience_profiles?on_conflict=site_id&select=*",
    {
      method: "POST",
      headers: { prefer: "resolution=merge-duplicates,return=representation" },
      body: JSON.stringify(profile)
    }
  ) as Record<string, unknown>[];

  const shouldSync = input.queue_sync !== false && input.sync !== false;
  let pushedCount = 0;
  if (shouldSync) {
    const tenMinutesAgo = Date.now() - 10 * 60_000;
    const siteDevices = await supabaseJson(env,
      `/rest/v1/devices?owner_id=eq.${user.id}&site_id=eq.${encodeURIComponent(siteId)}&select=id,config_version,last_seen_at`
    ) as Record<string, unknown>[];
    pushedCount = siteDevices.length;
    const token = new Date().toISOString();
    await Promise.all(siteDevices.map((d) => {
      const isOnline = d.last_seen_at && new Date(String(d.last_seen_at)).getTime() > tenMinutesAgo;
      return supabaseJson(env,
        `/rest/v1/devices?id=eq.${encodeURIComponent(String(d.id))}&owner_id=eq.${user.id}`,
        { method: "PATCH", body: JSON.stringify({
          config_version: Number(d.config_version || 0) + 1,
          force_refresh_token: token,
          sync_status: "queued",
          sync_progress: 0,
          sync_message: isOnline ? "Updating home branding" : "Queued (TV offline)",
          sync_updated_at: token
        }) }
      );
    }));
  }

  return json({ profile: profiles[0], pushedDevices: pushedCount });
}

async function listSites(request: Request, env: Env): Promise<Response> {
  const user = await adminUser(request, env);
  const sites = await supabaseJson(
    env,
    `/rest/v1/sites?owner_id=eq.${user.id}&select=*&order=name.asc`
  ) as Record<string, unknown>[];
  return json({ sites });
}

/** Flight ticker fields a location form may send: flights_enabled, flight_airport (IATA), flight_radius_nm. */
function siteFlightPatch(input: Record<string, unknown>): Record<string, unknown> {
  const patch: Record<string, unknown> = {};
  if ("flights_enabled" in input) patch.flights_enabled = input.flights_enabled !== false;
  if ("flight_airport" in input) {
    const code = String(input.flight_airport ?? "").trim().toUpperCase();
    if (code && !/^[A-Z]{3}$/.test(code)) throw new Error("Airport must be a 3-letter IATA code, like MCO.");
    patch.flight_airport = code || null;
  }
  if ("flight_radius_nm" in input) {
    const nm = Number(input.flight_radius_nm);
    if (!Number.isFinite(nm) || nm < 3 || nm > 50) throw new Error("Flight radius must be between 3 and 50 nautical miles.");
    patch.flight_radius_nm = Math.round(nm);
  }
  return patch;
}

async function createSite(request: Request, env: Env): Promise<Response> {
  const user = await adminUser(request, env);
  const input = await body(request);
  const sites = await supabaseJson(env, "/rest/v1/sites?select=*", {
    method: "POST",
    headers: { prefer: "return=representation" },
    body: JSON.stringify({
      owner_id: user.id,
      name: requiredString(input.name, "location name", 100),
      address: optionalString(input.address, "address", 240),
      ...siteFlightPatch(input)
    })
  }) as Record<string, unknown>[];
  const site = sites[0];
  if (!site) throw new Error("Database did not return the new location.");
  await supabaseJson(env, "/rest/v1/guest_experience_profiles?select=*", {
    method: "POST",
    headers: { prefer: "return=minimal" },
    body: JSON.stringify({
      owner_id: user.id,
      site_id: site.id,
      property_name: site.name,
      welcome_message: "Live TV, Movies, Sports & Radio."
    })
  });
  return json({ site }, 201);
}

async function updateSite(request: Request, env: Env, siteId: string): Promise<Response> {
  const user = await adminUser(request, env);
  const input = await body(request);
  const patch: Record<string, unknown> = { updated_at: new Date().toISOString() };
  if ("name" in input) patch.name = requiredString(input.name, "location name", 100);
  if ("address" in input) patch.address = optionalString(input.address, "address", 240);
  Object.assign(patch, siteFlightPatch(input));
  const sites = await supabaseJson(
    env,
    `/rest/v1/sites?id=eq.${encodeURIComponent(siteId)}&owner_id=eq.${user.id}&select=*`,
    {
      method: "PATCH",
      headers: { prefer: "return=representation" },
      body: JSON.stringify(patch)
    }
  ) as Record<string, unknown>[];
  if (!sites[0]) return json({ error: "Location not found." }, 404);
  return json({ site: sites[0] });
}

async function deleteSite(request: Request, env: Env, siteId: string): Promise<Response> {
  const user = await adminUser(request, env);
  const existing = await supabaseJson(
    env,
    `/rest/v1/sites?id=eq.${encodeURIComponent(siteId)}&owner_id=eq.${user.id}&select=id`
  ) as Record<string, unknown>[];
  if (!existing[0]) return json({ error: "Location not found." }, 404);
  await supabaseJson(
    env,
    `/rest/v1/sites?id=eq.${encodeURIComponent(siteId)}&owner_id=eq.${user.id}`,
    { method: "DELETE" }
  );
  return json({ ok: true });
}

async function listApps(request: Request, env: Env): Promise<Response> {
  const user = await adminUser(request, env);
  const apps = await supabaseJson(env,
    `/rest/v1/app_catalog?owner_id=eq.${user.id}&select=*&order=name.asc`
  ) as Record<string, unknown>[];
  return json({ apps });
}

function appInput(input: Record<string, unknown>): Record<string, unknown> {
  const sourceType = requiredString(input.source_type, "source type", 20);
  if (!["play_store", "repository"].includes(sourceType)) throw new Error("Invalid source type");
  const sourceUrl = optionalString(input.source_url, "source URL");
  if (sourceType === "repository" && !isHttpsUrl(sourceUrl)) {
    throw new Error("Invalid source URL: repository apps require HTTPS");
  }
  const checksum = optionalString(input.sha256, "SHA-256", 64);
  if (checksum && !/^[a-f0-9]{64}$/i.test(checksum)) throw new Error("Invalid SHA-256");
  return {
    name: requiredString(input.name, "name", 100),
    package_name: requiredString(input.package_name, "package name", 180),
    source_type: sourceType,
    source_url: sourceUrl,
    version_name: optionalString(input.version_name, "version", 40),
    sha256: checksum?.toLowerCase() ?? null,
    updated_at: new Date().toISOString()
  };
}

async function createApp(request: Request, env: Env): Promise<Response> {
  const user = await adminUser(request, env);
  const input = await body(request);
  const apps = await supabaseJson(env, "/rest/v1/app_catalog?select=*", {
    method: "POST", headers: { prefer: "return=representation" },
    body: JSON.stringify({
      owner_id: user.id,
      ...appInput(input)
    })
  }) as Record<string, unknown>[];
  return json({ app: apps[0] }, 201);
}

async function updateApp(request: Request, env: Env, appId: string): Promise<Response> {
  const user = await adminUser(request, env);
  const apps = await supabaseJson(
    env,
    `/rest/v1/app_catalog?id=eq.${encodeURIComponent(appId)}&owner_id=eq.${user.id}&select=*`,
    {
      method: "PATCH",
      headers: { prefer: "return=representation" },
      body: JSON.stringify(appInput(await body(request)))
    }
  ) as Record<string, unknown>[];
  if (!apps[0]) return json({ error: "App not found." }, 404);
  return json({ app: apps[0] });
}

async function deleteApp(request: Request, env: Env, appId: string): Promise<Response> {
  const user = await adminUser(request, env);
  const apps = await supabaseJson(
    env,
    `/rest/v1/app_catalog?id=eq.${encodeURIComponent(appId)}&owner_id=eq.${user.id}&select=id`,
    { method: "DELETE", headers: { prefer: "return=representation" } }
  ) as Record<string, unknown>[];
  if (!apps[0]) return json({ error: "App not found." }, 404);
  return json({ ok: true });
}

/** "Update all TVs": an install-now update for every Android device that isn't on the newest release yet. */
async function updateAllDevices(request: Request, env: Env): Promise<Response> {
  const user = await adminUser(request, env);
  const latest = releaseNumber((await body(request).catch(() => ({})) as Record<string, unknown>).latest);
  const devices = await supabaseJson(
    env,
    `/rest/v1/devices?owner_id=eq.${user.id}&select=id,platform,app_version,last_seen_at`
  ) as Record<string, unknown>[];
  const behind = (devices || []).filter((d) => /android/i.test(String(d.platform || "")) &&
    (!latest || String(d.app_version || "").replace(/-mob$/, "") !== latest));
  await queueAppUpdates(env, user.id, behind, latest, true);
  const online = behind.filter(seenLately).length;
  return json({ ok: true, queued: online, later: behind.length - online });
}

async function queueInstall(request: Request, env: Env, deviceId: string): Promise<Response> {
  const user = await adminUser(request, env);
  const input = await body(request);
  const appId = requiredString(input.appId, "appId", 64);
  const [devices, apps] = await Promise.all([
    supabaseJson(env, `/rest/v1/devices?id=eq.${encodeURIComponent(deviceId)}&owner_id=eq.${user.id}&select=id`),
    supabaseJson(env, `/rest/v1/app_catalog?id=eq.${encodeURIComponent(appId)}&owner_id=eq.${user.id}&select=*`)
  ]) as [Record<string, unknown>[], Record<string, unknown>[]];
  if (!devices[0] || !apps[0]) return json({ error: "Device or app not found." }, 404);
  const app = apps[0];
  const commands = await supabaseJson(env, "/rest/v1/device_commands?select=*", {
    method: "POST", headers: { prefer: "return=representation" },
    body: JSON.stringify({
      owner_id: user.id, device_id: deviceId, action: "install_app",
      payload: {
        name: app.name, packageName: app.package_name, sourceType: app.source_type,
        sourceUrl: app.source_url, versionName: app.version_name, sha256: app.sha256
      }
    })
  }) as Record<string, unknown>[];
  return json({ command: commands[0] }, 201);
}

async function pendingCommands(request: Request, env: Env): Promise<Response> {
  const device = await deviceForToken(request, env);
  const commands = await supabaseJson(env,
    `/rest/v1/device_commands?device_id=eq.${device.id}&status=eq.pending&select=*&order=created_at.asc&limit=10`
  ) as Record<string, unknown>[];
  if (commands.length) {
    const ids = commands.map((command) => command.id).join(",");
    await supabaseJson(env, `/rest/v1/device_commands?id=in.(${ids})`, {
      method: "PATCH", headers: { prefer: "return=minimal" },
      body: JSON.stringify({ status: "delivered", delivered_at: new Date().toISOString() })
    });
  }
  return json({ commands });
}

async function commandResult(request: Request, env: Env, commandId: string): Promise<Response> {
  const device = await deviceForToken(request, env);
  const input = await body(request);
  const status = input.status === "completed" ? "completed" : "failed";
  await supabaseJson(env,
    `/rest/v1/device_commands?id=eq.${encodeURIComponent(commandId)}&device_id=eq.${device.id}`,
    { method: "PATCH", headers: { prefer: "return=minimal" }, body: JSON.stringify({
      status, completed_at: new Date().toISOString(),
      result_message: typeof input.message === "string" ? input.message.slice(0, 500) : null
    }) }
  );
  return json({ ok: true });
}

async function heartbeat(request: Request, env: Env): Promise<Response> {
  const device = await deviceForToken(request, env);
  const input = await body(request);
  const activity = input.activity && typeof input.activity === "object" && !Array.isArray(input.activity)
    ? input.activity as Record<string, unknown>
    : null;
  const activityType = activity
    ? requiredString(activity.type, "activity type", 20)
    : null;
  if (activityType && !["idle", "channel", "radio", "sports_bar", "app", "movie"].includes(activityType)) {
    throw new Error("Invalid activity type");
  }
  const patch: Record<string, unknown> = {
    last_seen_at: new Date().toISOString(),
    app_version: typeof input.appVersion === "string" ? input.appVersion.slice(0, 40) : device.app_version,
    last_error: typeof input.lastError === "string" ? input.lastError.slice(0, 500) : null
  };
  const sync = input.sync && typeof input.sync === "object" && !Array.isArray(input.sync)
    ? input.sync as Record<string, unknown>
    : null;
  if (sync) {
    const syncStatus = requiredString(sync.status, "sync status", 20);
    if (!["syncing", "complete", "failed"].includes(syncStatus)) {
      throw new Error("Invalid sync status");
    }
    const syncProgress = Number(sync.progress);
    if (!Number.isInteger(syncProgress) || syncProgress < 0 || syncProgress > 100) {
      throw new Error("Invalid sync progress");
    }
    patch.sync_status = syncStatus;
    patch.sync_progress = syncProgress;
    patch.sync_message = optionalString(sync.message, "sync message", 160);
    patch.sync_updated_at = new Date().toISOString();
    const refreshToken = sync.refreshToken;
    if (guideWriteEnabled(env) && syncStatus === "complete" && typeof refreshToken === "string" &&
      refreshToken && refreshToken === device.force_refresh_token) patch.applied_refresh_token = refreshToken;
  }
  if (activityType) {
    patch.activity_type = activityType;
    patch.activity_label = optionalString(activity?.label, "activity label", 160);
    patch.activity_package = optionalString(activity?.packageName, "activity package", 180);
    patch.activity_updated_at = new Date().toISOString();
    // Multi-view builds report how many live streams are open (0-9); older apps leave it unset.
    if (activity && activity.streams !== undefined && activity.streams !== null) {
      const streams = Number(activity.streams);
      if (!Number.isInteger(streams) || streams < 0 || streams > 9) throw new Error("Invalid activity streams");
      patch.active_stream_count = streams;
    }
  }
  const [, pendingRows] = await Promise.all([
    supabaseJson(env, `/rest/v1/devices?id=eq.${device.id}`, {
      method: "PATCH",
      headers: { prefer: "return=minimal" },
      body: JSON.stringify(patch)
    }),
    supabaseJson(
      env,
      `/rest/v1/device_commands?device_id=eq.${device.id}&status=eq.pending&select=id&limit=10`
    ).catch(() => []) as Promise<Record<string, unknown>[]>
  ]);
  const health = appHealth(input);
  if (health && JSON.stringify(health) !== JSON.stringify(appHealthOf(device.app_health))) {
    // On its own, so a database without the column still records that the TV is there.
    await supabaseJson(env, `/rest/v1/devices?id=eq.${device.id}`, {
      method: "PATCH", headers: { prefer: "return=minimal" }, body: JSON.stringify({ app_health: health })
    }).catch(() => null);
  }
  // Captions turned on or off at the TV. Not from a TV that still has to get a newer choice made here.
  const captions = input.captions && typeof input.captions === "object" ? input.captions as Record<string, unknown> : null;
  let captionsTaken = false;
  if (typeof captions?.enabled === "boolean" && String(captions.configVersion) === String(device.config_version)) {
    captionsTaken = captions.enabled === device.captions_enabled || Boolean((await supabaseJson(env,
      `/rest/v1/devices?id=eq.${device.id}&config_version=eq.${Number(device.config_version)}&select=id`, {
        method: "PATCH", headers: { prefer: "return=representation" }, body: JSON.stringify({ captions_enabled: captions.enabled })
      }) as unknown[] | null)?.length);
  }
  const pendingCommandsCount = Array.isArray(pendingRows) ? pendingRows.length : 0;
  return json({ ok: true, configVersion: device.config_version, pendingCommandsCount, ...(captionsTaken && { captionsTaken }) });
}

const UPDATE_STATES = ["current", "available", "downloading", "ready", "waiting_ok", "no_permission", "failed"];
type AppHealth = { android: string; updateState: string; updateVersion: string; updateMessage: string; theme: string; accent: string; lookAt: string };

/** The Android version, the look and how the last update went, from a heartbeat. Null from apps that don't say. */
function appHealth(input: Record<string, unknown>): AppHealth | null {
  const update = input.update && typeof input.update === "object" && !Array.isArray(input.update) ? input.update as Record<string, unknown> : null;
  if (!update && typeof input.androidVersion !== "string") return null;
  const look = (input.look && typeof input.look === "object" ? input.look : {}) as Record<string, unknown>;
  return appHealthOf({
    android: input.androidVersion, updateState: update?.state, updateVersion: update?.version, updateMessage: update?.message,
    theme: look.theme, accent: look.accent, lookAt: look.at
  });
}
/** Same keys in the same order whatever the database returns, so two can be compared as text. */
function appHealthOf(value: unknown): AppHealth {
  const v = (value && typeof value === "object" ? value : {}) as Record<string, unknown>;
  const text = (raw: unknown, max: number) => typeof raw === "string" ? withoutLinks(raw).slice(0, max) : "";
  const state = text(v.updateState, 20);
  return {
    android: text(v.android, 20),
    updateState: UPDATE_STATES.includes(state) ? state : "",
    updateVersion: text(v.updateVersion, 40),
    updateMessage: text(v.updateMessage, 200),
    theme: LOOK_ID.test(text(v.theme, 20)) ? text(v.theme, 20) : "",
    accent: LOOK_ID.test(text(v.accent, 20)) ? text(v.accent, 20) : "",
    lookAt: text(v.lookAt, 40)
  };
}
/** Stream links can hold the provider's user name and password. */
function withoutLinks(text: string): string {
  return text.replace(/[a-z][a-z0-9+.-]*:\/\/\S+/gi, "(link)");
}

/** POST /api/v1/devices/problems: crashes and channels that don't play. The same one again only counts up. */
async function deviceProblems(request: Request, env: Env): Promise<Response> {
  const device = await deviceForToken(request, env);
  const input = await body(request);
  const list = (Array.isArray(input.problems) ? input.problems : []).slice(0, 10) as Record<string, unknown>[];
  const now = Date.now();
  let isNew = false;
  for (const raw of list) {
    const kind = raw?.kind === "crash" || raw?.kind === "channel" ? raw.kind : null;
    const key = typeof raw?.key === "string" ? withoutLinks(raw.key).trim().slice(0, 160) : "";
    if (!kind || !key) continue;
    const same = `/rest/v1/device_problems?device_id=eq.${device.id}&kind=eq.${kind}&problem_key=eq.${encodeURIComponent(key)}`;
    if (raw.resolved === true) {
      await supabaseJson(env, same, { method: "DELETE" });
      continue;
    }
    const text = (value: unknown, max: number) => typeof value === "string" ? withoutLinks(value).trim().slice(0, max) : "";
    const at = Number(raw.at);
    const lastAt = new Date(Number.isFinite(at) && at > now - 30 * 86_400_000 && at < now ? at : now).toISOString();
    const row = { title: text(raw.title, 160) || key, detail: text(raw.detail, 1200), app_version: text(raw.appVersion, 40) || null, last_at: lastAt };
    const known = await supabaseJson(env, `${same}&select=id,times`) as Record<string, unknown>[];
    if (known[0]) {
      await supabaseJson(env, `/rest/v1/device_problems?id=eq.${known[0].id}`, {
        method: "PATCH", headers: { prefer: "return=minimal" }, body: JSON.stringify({ ...row, times: Number(known[0].times || 1) + 1 })
      });
    } else {
      isNew = true;
      await supabaseJson(env, "/rest/v1/device_problems", {
        method: "POST", headers: { prefer: "return=minimal" },
        body: JSON.stringify({ ...row, owner_id: device.owner_id, device_id: device.id, kind, problem_key: key, first_at: lastAt })
      });
    }
  }
  if (isNew) {
    const old = encodeURIComponent(new Date(now - 30 * 86_400_000).toISOString());
    await supabaseJson(env, `/rest/v1/device_problems?owner_id=eq.${device.owner_id}&last_at=lt.${old}`, { method: "DELETE" }).catch(() => null);
  }
  return json({ ok: true });
}

async function listProblems(request: Request, env: Env): Promise<Response> {
  const user = await adminUser(request, env);
  const since = encodeURIComponent(new Date(Date.now() - 14 * 86_400_000).toISOString());
  const problems = await supabaseJson(
    env,
    `/rest/v1/device_problems?owner_id=eq.${user.id}&last_at=gt.${since}&select=device_id,kind,problem_key,title,detail,app_version,times,first_at,last_at&order=last_at.desc&limit=300`
  );
  return json({ problems } as unknown as JsonValue);
}

/** DELETE /api/v1/admin/problems?kind=&key=: one problem on every TV, or all of them without a key. */
async function clearProblems(request: Request, env: Env): Promise<Response> {
  const user = await adminUser(request, env);
  const url = new URL(request.url);
  const kind = url.searchParams.get("kind");
  const key = url.searchParams.get("key");
  const one = key && (kind === "crash" || kind === "channel") ? `&kind=eq.${kind}&problem_key=eq.${encodeURIComponent(key)}` : "";
  if (key && !one) throw new Error("Invalid problem");
  await supabaseJson(env, `/rest/v1/device_problems?owner_id=eq.${user.id}${one}`, { method: "DELETE" });
  return json({ ok: true });
}

/** GET /api/v1/devices/ticker?lat=&lon=&loc= — traffic (TomTom) and news headlines for the TV ticker. */
async function deviceTickerFeeds(request: Request, env: Env): Promise<Response> {
  const device = await deviceForToken(request, env);
  const url = new URL(request.url);
  const lat = Number(url.searchParams.get("lat") || 0);
  const lon = Number(url.searchParams.get("lon") || 0);
  const loc = String(url.searchParams.get("loc") || "").trim().slice(0, 80);
  // Each feed has its own time budget: a slow Google or TomTom answer drops only that part, never the
  // whole response (the TV gives up after 20 s and would lose news and traffic together).
  const flightSettings = await flightSettingsForSite(env, { supabaseJson: (e, p) => supabaseJson(e as Env, p) }, typeof device.site_id === "string" ? device.site_id : "");
  const [traffic, travel, headlines, flights] = await Promise.all([
    withinBudget(fetchTickerTraffic(env, lat, lon, loc), 8000, { incidents: [], source: "slow" }, "traffic"),
    withinBudget(fetchTravelTimes(env, lat, lon), 8000, [], "travel"),
    withinBudget(fetchTickerNews(loc, lat, lon), 9000, [], "news"),
    withinBudget(fetchTickerFlights(env, lat, lon, flightSettings), 8000, [] as TickerFlight[], "flights")
  ]);
  // Highway travel times first, then incidents
  return json({ incidents: [...travel, ...traffic.incidents], trafficSource: traffic.source, headlines, flights, flightsFrom: overheadFlightsSource(flights, lat, lon, flightSettings) } as unknown as JsonValue, 200, {
    "cache-control": "private, max-age=180"
  });
}

/** POST /api/v1/devices/flights?lat=&lon= — an aircraft list the TV fetched itself (see overheadFlightsSource) → ticker flights. */
async function devicePostedFlights(request: Request, env: Env): Promise<Response> {
  const device = await deviceForToken(request, env);
  const url = new URL(request.url);
  const lat = Number(url.searchParams.get("lat") || 0);
  const lon = Number(url.searchParams.get("lon") || 0);
  const settings = await flightSettingsForSite(env, { supabaseJson: (e, p) => supabaseJson(e as Env, p) }, typeof device.site_id === "string" ? device.site_id : "");
  const flights = await withinBudget(postedOverheadFlights(request, lat, lon, settings), 8000, [] as TickerFlight[], "flights-posted");
  return json({ flights } as unknown as JsonValue);
}

async function listRadioStations(request: Request, env: Env): Promise<Response> {
  const user = await adminUser(request, env);
  const stations = await supabaseJson(
    env,
    `/rest/v1/radio_stations?owner_id=eq.${user.id}&select=*&order=created_at.desc`
  ) as Record<string, unknown>[];
  return json({ stations });
}

async function createRadioStation(request: Request, env: Env): Promise<Response> {
  const user = await adminUser(request, env);
  const input = await body(request);
  const stationCode = requiredString(input.station_code || input.stationCode, "station code", 32).toUpperCase();
  const name = requiredString(input.name, "station name", 100);
  const streamUrl = requiredString(input.stream_url || input.streamUrl, "stream URL", 2048);
  if (!isHttpsUrl(streamUrl)) throw new Error("Invalid stream URL");

  const stations = await supabaseJson(env, "/rest/v1/radio_stations?select=*", {
    method: "POST",
    headers: { prefer: "return=representation" },
    body: JSON.stringify({
      owner_id: user.id,
      station_code: stationCode,
      name,
      genre: optionalString(input.genre, "genre", 50) ?? "Variety",
      stream_url: streamUrl,
      epg_channel_id: optionalString(input.epg_channel_id || input.epgChannelId, "EPG channel ID", 64),
      logo_url: optionalString(input.logo_url || input.logoUrl, "logo URL"),
      bitrate: typeof input.bitrate === "number" ? input.bitrate : 128,
      is_active: input.is_active ?? true
    })
  }) as Record<string, unknown>[];
  await pushConfigUpdateToAllDevices(env, { syncMessage: "Syncing radio catalog", bumpForceRefresh: false });
  return json({ station: stations[0] }, 201);
}

async function updateRadioStation(request: Request, env: Env, stationId: string): Promise<Response> {
  const user = await adminUser(request, env);
  const input = await body(request);
  const patch: Record<string, unknown> = { updated_at: new Date().toISOString() };
  if (input.name) patch.name = requiredString(input.name, "name", 100);
  if (input.station_code || input.stationCode) {
    patch.station_code = requiredString(input.station_code || input.stationCode, "station code", 32).toUpperCase();
  }
  if (input.genre) patch.genre = requiredString(input.genre, "genre", 50);
  if (input.stream_url || input.streamUrl) {
    const streamUrl = requiredString(input.stream_url || input.streamUrl, "stream URL");
    if (!isHttpsUrl(streamUrl)) throw new Error("Invalid stream URL");
    patch.stream_url = streamUrl;
  }
  if (input.logo_url || input.logoUrl !== undefined) patch.logo_url = optionalString(input.logo_url || input.logoUrl, "logo URL");
  if (input.epg_channel_id !== undefined || input.epgChannelId !== undefined) {
    patch.epg_channel_id = optionalString(input.epg_channel_id || input.epgChannelId, "EPG channel ID", 64);
  }
  if (typeof input.bitrate === "number" && input.bitrate >= 32 && input.bitrate <= 320) patch.bitrate = input.bitrate;
  if (typeof input.is_active === "boolean") patch.is_active = input.is_active;

  const stations = await supabaseJson(
    env,
    `/rest/v1/radio_stations?id=eq.${encodeURIComponent(stationId)}&owner_id=eq.${user.id}&select=*`,
    {
      method: "PATCH",
      headers: { prefer: "return=representation" },
      body: JSON.stringify(patch)
    }
  ) as Record<string, unknown>[];
  if (!stations[0]) return json({ error: "Radio station not found." }, 404);
  await pushConfigUpdateToAllDevices(env, { syncMessage: "Syncing radio catalog", bumpForceRefresh: false });
  return json({ station: stations[0] });
}

async function deleteRadioStation(request: Request, env: Env, stationId: string): Promise<Response> {
  const user = await adminUser(request, env);
  await supabaseJson(
    env,
    `/rest/v1/radio_stations?id=eq.${encodeURIComponent(stationId)}&owner_id=eq.${user.id}`,
    { method: "DELETE" }
  );
  await pushConfigUpdateToAllDevices(env, { syncMessage: "Syncing radio catalog", bumpForceRefresh: false });
  return json({ ok: true });
}

type PublicRadioStation = {
  code: string;
  name: string;
  genre: string;
  streamUrl: string;
  logoUrl: string | null;
  epgChannelId: string | null;
  bitrateKbps: number;
  requestHeaders: Record<string, string>;
};

function publicRadioStation(row: Record<string, unknown>): PublicRadioStation {
  const rawHeaders = row.request_headers;
  const requestHeaders = rawHeaders && typeof rawHeaders === "object" && !Array.isArray(rawHeaders)
    ? Object.fromEntries(Object.entries(rawHeaders).filter((entry): entry is [string, string] => typeof entry[1] === "string"))
    : {};
  return {
    code: String(row.station_code || ""),
    name: String(row.name || ""),
    genre: String(row.genre || "Variety"),
    streamUrl: String(row.stream_url || ""),
    logoUrl: typeof row.logo_url === "string" ? row.logo_url : null,
    epgChannelId: typeof row.epg_channel_id === "string" ? row.epg_channel_id : null,
    bitrateKbps: Number(row.bitrate || 128),
    requestHeaders
  };
}

async function radioCatalogResponse(
  request: Request,
  stations: PublicRadioStation[],
  cacheControl = "public, no-cache"
): Promise<Response> {
  const serializedStations = JSON.stringify(stations);
  const version = await sha256(serializedStations);
  const etag = `"${version}"`;
  const headers = {
    "access-control-allow-origin": "*",
    "cache-control": cacheControl,
    etag
  };
  if (request.headers.get("if-none-match") === etag) return new Response(null, { status: 304, headers });
  const payload = JSON.stringify({
    version,
    generatedAt: new Date().toISOString(),
    stations
  });
  return new Response(payload, {
    headers: {
      ...JSON_HEADERS,
      ...headers
    }
  });
}

async function publicRadioCatalog(request: Request, env: Env): Promise<Response> {
  const rows = await supabaseJson(
    env,
    "/rest/v1/radio_stations?is_active=eq.true&select=station_code,name,genre,stream_url,logo_url,epg_channel_id,bitrate,request_headers&order=station_code.asc"
  ) as Record<string, unknown>[];
  return radioCatalogResponse(request, rows.map(publicRadioStation), "public, no-cache");
}

function moviePayload(input: Record<string, unknown>, partial = false): Record<string, unknown> {
  const patch: Record<string, unknown> = {};
  if (!partial || input.title !== undefined) patch.title = requiredString(input.title, "title", 180);
  if (!partial || input.streamUrl !== undefined || input.stream_url !== undefined) {
    const streamUrl = requiredString(input.streamUrl ?? input.stream_url, "stream URL");
    let protocol = "";
    try { protocol = new URL(streamUrl).protocol; } catch { throw new Error("Invalid stream URL"); }
    if (protocol !== "https:" && protocol !== "http:") throw new Error("Invalid stream URL");
    patch.stream_url = streamUrl;
  }
  for (const [camel, snake, max] of [
    ["posterUrl", "poster_url", 2048], ["backdropUrl", "backdrop_url", 2048],
    ["description", "description", 2000], ["externalId", "external_id", 100]
  ] as const) {
    if (!partial || input[camel] !== undefined || input[snake] !== undefined) {
      const value = optionalString(input[camel] ?? input[snake], camel, max);
      if (value && (camel === "posterUrl" || camel === "backdropUrl") && !isHttpsUrl(value)) throw new Error(`Invalid ${camel}`);
      patch[snake] = value;
    }
  }
  const integer = (camel: string, snake: string, min: number, max: number) => {
    if (partial && input[camel] === undefined && input[snake] === undefined) return;
    const raw = input[camel] ?? input[snake];
    if (raw === null || raw === "" || raw === undefined) { patch[snake] = null; return; }
    const value = Number(raw);
    if (!Number.isInteger(value) || value < min || value > max) throw new Error(`Invalid ${camel}`);
    patch[snake] = value;
  };
  integer("releaseYear", "release_year", 1888, 2200);
  integer("runtimeMinutes", "runtime_minutes", 1, 10000);
  if (!partial && input.sortOrder === undefined && input.sort_order === undefined) patch.sort_order = 0;
  else integer("sortOrder", "sort_order", -100000, 100000);
  if (!partial || input.genres !== undefined) {
    const genres = input.genres ?? [];
    if (!Array.isArray(genres)) throw new Error("Invalid genres");
    patch.genres = genres.map((genre) => requiredString(genre, "genre", 60)).slice(0, 20);
  }
  if (!partial || input.requestHeaders !== undefined || input.request_headers !== undefined) {
    const headers = input.requestHeaders ?? input.request_headers ?? {};
    if (!headers || typeof headers !== "object" || Array.isArray(headers)) throw new Error("Invalid request headers");
    patch.request_headers = headers;
  }
  for (const [camel, snake, fallback] of [["isActive", "is_active", true], ["showOnHome", "show_on_home", true]] as const) {
    if (!partial || input[camel] !== undefined || input[snake] !== undefined) {
      const value = input[camel] ?? input[snake] ?? fallback;
      if (typeof value !== "boolean") throw new Error(`Invalid ${camel}`);
      patch[snake] = value;
    }
  }
  return patch;
}

async function bumpMovieConfigVersions(env: Env, ownerId: string): Promise<void> {
  const devices = await supabaseJson(env,
    `/rest/v1/devices?owner_id=eq.${ownerId}&select=id,config_version`
  ) as Record<string, unknown>[];
  await Promise.all(devices.map((device) => supabaseJson(env,
    `/rest/v1/devices?id=eq.${encodeURIComponent(String(device.id))}`,
    { method: "PATCH", body: JSON.stringify({ config_version: Number(device.config_version ?? 0) + 1 }) }
  )));
}

async function listMovies(request: Request, env: Env): Promise<Response> {
  const user = await adminUser(request, env);
  const movies = await supabaseJson(env,
    `/rest/v1/movies?owner_id=eq.${user.id}&select=*&order=sort_order.asc,created_at.desc`
  ) as Record<string, unknown>[];
  return json({ movies });
}

async function createMovie(request: Request, env: Env): Promise<Response> {
  const user = await adminUser(request, env);
  const payload = moviePayload(await body(request));
  const rows = await supabaseJson(env, "/rest/v1/movies?select=*", {
    method: "POST", headers: { prefer: "return=representation" },
    body: JSON.stringify({ owner_id: user.id, ...payload })
  }) as Record<string, unknown>[];
  await bumpMovieConfigVersions(env, user.id);
  return json({ movie: rows[0] }, 201);
}

async function updateMovie(request: Request, env: Env, movieId: string): Promise<Response> {
  const user = await adminUser(request, env);
  const patch = { ...moviePayload(await body(request), true), updated_at: new Date().toISOString() };
  const rows = await supabaseJson(env,
    `/rest/v1/movies?id=eq.${encodeURIComponent(movieId)}&owner_id=eq.${user.id}&select=*`,
    { method: "PATCH", headers: { prefer: "return=representation" }, body: JSON.stringify(patch) }
  ) as Record<string, unknown>[];
  if (!rows[0]) return json({ error: "Movie not found." }, 404);
  await bumpMovieConfigVersions(env, user.id);
  return json({ movie: rows[0] });
}

async function deleteMovie(request: Request, env: Env, movieId: string): Promise<Response> {
  const user = await adminUser(request, env);
  await supabaseJson(env, `/rest/v1/movies?id=eq.${encodeURIComponent(movieId)}&owner_id=eq.${user.id}`, { method: "DELETE" });
  await bumpMovieConfigVersions(env, user.id);
  return json({ ok: true });
}

/** Fills the movie form from a YouTube link: title, channel, thumbnail, and the playlist's video count. */
async function lookupYouTubeMovie(request: Request, env: Env): Promise<Response> {
  await adminUser(request, env);
  const url = requiredString(new URL(request.url).searchParams.get("url"), "YouTube link", 500);
  const ref = parseYouTubeUrl(url);
  if (!ref) return json({ error: "That isn't a YouTube video, live stream or playlist link." }, 400);
  const [meta, videos] = await Promise.all([
    youtubeOEmbed(url),
    ref.kind === "playlist" ? fetchPlaylistVideos(env, ref.playlistId!) : Promise.resolve([])
  ]);
  const thumb = ref.videoId ? youtubeThumbnail(ref.videoId, "maxres") : videos[0]?.thumbnail || meta?.thumbnail || null;
  return json({
    kind: ref.kind,
    videoId: ref.videoId ?? null,
    playlistId: ref.playlistId ?? null,
    title: meta?.title || "",
    channel: meta?.author || "",
    posterUrl: ref.videoId ? youtubeThumbnail(ref.videoId) : videos[0]?.thumbnail || meta?.thumbnail || null,
    backdropUrl: thumb,
    episodeCount: videos.length,
    fullPlaylist: Boolean(String(env.YOUTUBE_API_KEY || "").trim())
  });
}

async function searchMovieMetadata(request: Request, env: Env): Promise<Response> {
  await adminUser(request, env);
  const query = requiredString(new URL(request.url).searchParams.get("q"), "search query", 120);
  if (!env.TMDB_API_TOKEN) return json({ error: "Movie metadata lookup is not configured." }, 503);

  type TmdbMovie = {
    id: number;
    title?: string;
    overview?: string;
    release_date?: string;
    poster_path?: string | null;
    backdrop_path?: string | null;
    runtime?: number | null;
    genres?: Array<{ name?: string }>;
  };

  const headers = {
    accept: "application/json",
    authorization: `Bearer ${env.TMDB_API_TOKEN}`
  };
  const searchUrl = new URL("https://api.themoviedb.org/3/search/movie");
  searchUrl.search = new URLSearchParams({
    query,
    language: "en-US",
    region: "US",
    include_adult: "false",
    page: "1"
  }).toString();
  const searchResponse = await fetch(searchUrl, { headers });
  if (!searchResponse.ok) {
    console.error(JSON.stringify({ message: "TMDB movie search failed", status: searchResponse.status }));
    return json({ error: "Movie metadata provider unavailable." }, 502);
  }
  const searchData = await searchResponse.json<{ results?: TmdbMovie[] }>();
  const candidates = (searchData.results ?? []).slice(0, 8);
  const details = await Promise.all(candidates.map(async (candidate): Promise<TmdbMovie> => {
    const detailUrl = new URL(`https://api.themoviedb.org/3/movie/${candidate.id}`);
    detailUrl.searchParams.set("language", "en-US");
    const response = await fetch(detailUrl, { headers });
    if (!response.ok) {
      console.error(JSON.stringify({ message: "TMDB movie details failed", movieId: candidate.id, status: response.status }));
      return candidate;
    }
    return response.json<TmdbMovie>();
  }));
  const imageUrl = (path: string | null | undefined, size: "w500" | "w1280") =>
    path ? `https://image.tmdb.org/t/p/${size}${path}` : null;
  const results = details.map((movie) => ({
    externalId: `tmdb:${movie.id}`,
    title: movie.title ?? query,
    description: movie.overview ?? "",
    releaseYear: /^\d{4}-/.test(movie.release_date ?? "") ? Number(movie.release_date?.slice(0, 4)) : null,
    runtimeMinutes: Number.isInteger(movie.runtime) && Number(movie.runtime) > 0 ? movie.runtime : null,
    genres: (movie.genres ?? []).map((genre) => genre.name).filter((name): name is string => Boolean(name)),
    posterUrl: imageUrl(movie.poster_path, "w500"),
    backdropUrl: imageUrl(movie.backdrop_path, "w1280")
  }));
  return json({ provider: "TMDB", results });
}

function parsePlaylistChannelNumberKey(raw: unknown): [number, number] | null {
  const str = String(raw ?? "").trim();
  if (!str) return null;
  const match = str.match(/^(\d+)(?:\s*[-._:]\s*(\d+))?/);
  if (!match) return null;
  return [parseInt(match[1], 10), match[2] !== undefined ? parseInt(match[2], 10) : -1];
}

function comparePlaylistItemsByChannelNumberGlobal(a: Record<string, unknown>, b: Record<string, unknown>): number {
  const metaA = (a?.metadata && typeof a.metadata === "object") ? (a.metadata as Record<string, unknown>) : {};
  const metaB = (b?.metadata && typeof b.metadata === "object") ? (b.metadata as Record<string, unknown>) : {};
  const keyA = parsePlaylistChannelNumberKey(metaA.tvg_chno ?? metaA.tvgChno);
  const keyB = parsePlaylistChannelNumberKey(metaB.tvg_chno ?? metaB.tvgChno);
  if (keyA && keyB) {
    if (keyA[0] !== keyB[0]) return keyA[0] - keyB[0];
    if (keyA[1] !== keyB[1]) return keyA[1] - keyB[1];
  } else if (keyA) {
    return -1;
  } else if (keyB) {
    return 1;
  }
  const posDiff = Number(a?.position || 0) - Number(b?.position || 0);
  if (posDiff !== 0) return posDiff;
  return String(a?.title || "").localeCompare(String(b?.title || ""), undefined, { numeric: true, sensitivity: "base" });
}

function sortPlaylistItemsInRecord(pl: Record<string, unknown>): Record<string, unknown> {
  const policy = resolvePlaylistNumberingPolicy(pl);
  if (!Array.isArray(pl.playlist_items)) {
    return { ...pl, numbering_policy: policy };
  }
  return {
    ...pl,
    numbering_policy: policy,
    playlist_items: [...(pl.playlist_items as Record<string, unknown>[])].sort(comparePlaylistItemsByChannelNumberGlobal)
  };
}

// PostgREST can cap both embedded relationships and top-level item queries.
async function readPlaylistItems(env: Env, playlistId: string, maxItems = Infinity): Promise<Record<string, unknown>[]> {
  const items: Record<string, unknown>[] = [];
  const path = "/rest/v1/playlist_items?playlist_id=eq." + encodeURIComponent(playlistId) + "&select=*&order=id.asc";
  let cursor = "";
  while (true) {
    const limit = Math.min(1000, maxItems - items.length + 1);
    const page = await supabaseJson(
      env,
      path + "&limit=" + limit + (cursor ? "&id=gt." + encodeURIComponent(cursor) : "")
    ) as Record<string, unknown>[];
    if (!Array.isArray(page)) throw new Error("Invalid playlist item response.");
    if (!page.length) return items;
    for (const row of page) {
      if (row.playlist_id !== playlistId || typeof row.id !== "string" || row.id <= cursor) {
        throw json({ error: "Playlist membership changed. Reload the playlist." }, 409);
      }
      cursor = row.id;
      items.push(row);
    }
    if (items.length > maxItems) throw new Error("Invalid bulk numbering: maximum " + maxItems + " channels.");
  }
}

async function completeEmbeddedItems(env: Env, playlist: Record<string, unknown>): Promise<void> {
  const count = (playlist.item_count as { count: number }[] | undefined)?.[0]?.count;
  delete playlist.item_count;
  if (count !== undefined && Array.isArray(playlist.playlist_items) && playlist.playlist_items.length < count) {
    playlist.playlist_items = await readPlaylistItems(env, String(playlist.id));
  }
}

/** One plan is shared by the owner's lineups; a lineup can have its own instead. */
const numberPlanKey = (ownerId: string, playlistId = "") => `channel_number_plan:${ownerId}${playlistId ? `:${playlistId}` : ""}`;

/** The plan a lineup is numbered with, or null while the owner uses the standard ranges. */
async function loadNumberPlan(env: Env, ownerId: string, playlistId: string): Promise<NumberPlan | null> {
  const keys = [numberPlanKey(ownerId, playlistId), numberPlanKey(ownerId)];
  const rows = await supabaseJson(
    env,
    `/rest/v1/hub_settings?key=in.${encodeURIComponent(`(${keys.map((key) => `"${key}"`).join(",")})`)}&select=key,value`
  ) as Array<{ key?: string; value?: unknown }>;
  const value = keys.map((key) => rows?.find((row) => row.key === key)?.value).find(Boolean);
  return value ? normalizeNumberPlan(value) : null;
}

async function storeNumberPlan(env: Env, key: string, value: NumberPlan): Promise<void> {
  await supabaseJson(env, "/rest/v1/hub_settings?on_conflict=key&select=key", {
    method: "POST",
    headers: { Prefer: "resolution=merge-duplicates,return=representation" },
    body: JSON.stringify({ key, value, updated_at: new Date().toISOString() })
  });
}

async function getNumberPlanHandler(request: Request, env: Env): Promise<Response> {
  const user = await adminUser(request, env);
  const rows = await supabaseJson(
    env,
    `/rest/v1/hub_settings?key=like.${encodeURIComponent(`${numberPlanKey(user.id)}*`)}&select=key,value`
  ) as Array<{ key: string; value: unknown }>;
  const plans = new Map(rows.map((row) => [row.key.slice(numberPlanKey(user.id).length + 1), normalizeNumberPlan(row.value)]));
  const shared = plans.get("");
  plans.delete("");
  return json({ plan: shared ?? defaultNumberPlan(), standard: !shared, defaults: defaultNumberPlan(), own: Object.fromEntries(plans) });
}

/** Saves one lineup's own plan with `playlistId`, or the shared one without (`plan: null` puts it back on the shared one). Nothing moves until a lineup is organized. */
async function saveNumberPlanHandler(request: Request, env: Env): Promise<Response> {
  const user = await adminUser(request, env);
  const input = await body(request);
  const playlistId = optionalString(input.playlistId, "playlistId", 64) || "";
  if (playlistId) {
    const owned = await supabaseJson(env, `/rest/v1/playlists?id=eq.${encodeURIComponent(playlistId)}&owner_id=eq.${user.id}&select=id`) as unknown[];
    if (!owned[0]) return json({ error: "Playlist not found." }, 404);
  }
  if (playlistId && input.plan === null) {
    await supabaseJson(env, `/rest/v1/hub_settings?key=eq.${encodeURIComponent(numberPlanKey(user.id, playlistId))}`, { method: "DELETE" });
    return json({ ok: true, plan: null });
  }
  const plan = normalizeNumberPlan(input.plan);
  await storeNumberPlan(env, numberPlanKey(user.id, playlistId), plan);
  return json({ ok: true, plan });
}

/** Puts the same channels of several lineups in one group: { group, itemIds }. `unlock` lets hand-set numbers follow the plan. Numbers stay as they are. */
async function setChannelGroupHandler(request: Request, env: Env): Promise<Response> {
  const user = await adminUser(request, env);
  const input = await body(request);
  const change: Record<string, unknown> = {};
  if (input.group !== undefined) change.group = requiredString(input.group, "group", 100);
  if (input.backupUrl !== undefined) {
    change.backup_url = input.backupUrl;
    checkBackupLink(change);
  }
  if (input.unlock === true) Object.assign(change, { number_locked: false, numbering_mode: "auto" });
  if (!Object.keys(change).length) throw new Error("Invalid group");
  const ids = Array.isArray(input.itemIds) ? [...new Set(input.itemIds.map(String))] : [];
  if (!ids.length || ids.length > 40 || !ids.every((id) => /^[0-9a-f-]{1,40}$/i.test(id))) throw new Error("Invalid channel list");
  const rows = await supabaseJson(
    env,
    `/rest/v1/playlist_items?id=in.(${ids.join(",")})&select=id,playlist_id,metadata,playlists!inner(owner_id)&playlists.owner_id=eq.${encodeURIComponent(user.id)}`
  ) as Record<string, unknown>[];
  await Promise.all(rows.map((row) => supabaseJson(env, `/rest/v1/playlist_items?id=eq.${encodeURIComponent(String(row.id))}&playlist_id=eq.${encodeURIComponent(String(row.playlist_id))}`, {
    method: "PATCH",
    body: JSON.stringify({ metadata: { ...channelMetadata(row), ...change } })
  })));
  return json({ ok: true, updated: rows.length });
}

async function numberingPlaylist(env: Env, playlistId: string, ownerId: string): Promise<Record<string, unknown> | undefined> {
  const playlists = await supabaseJson(
    env,
    `/rest/v1/playlists?id=eq.${encodeURIComponent(playlistId)}&owner_id=eq.${encodeURIComponent(ownerId)}&select=*,playlist_items(*),item_count:playlist_items(count)`
  ) as Record<string, unknown>[];
  const playlist = playlists[0];
  if (playlist) {
    await completeEmbeddedItems(env, playlist);
    playlist.number_plan = await loadNumberPlan(env, ownerId, playlistId);
  }
  return playlist;
}

async function listPlaylists(request: Request, env: Env): Promise<Response> {
  const user = await adminUser(request, env);
  const raw = await supabaseJson(
    env,
    `/rest/v1/playlists?owner_id=eq.${user.id}&target_app=in.(tv,both)&select=*,playlist_items(*),item_count:playlist_items(count)&order=created_at.desc`
  ) as Record<string, unknown>[];
  for (const playlist of raw) await completeEmbeddedItems(env, playlist);
  return json({ playlists: raw.map(sortPlaylistItemsInRecord) });
}

async function getPlaylist(request: Request, env: Env, playlistId: string): Promise<Response> {
  const user = await adminUser(request, env);
  const playlists = await supabaseJson(
    env,
    `/rest/v1/playlists?id=eq.${encodeURIComponent(playlistId)}&owner_id=eq.${user.id}&select=*,playlist_items(*)`
  ) as Record<string, unknown>[];
  if (!playlists[0]) return json({ error: "Playlist not found." }, 404);
  return json({ playlist: sortPlaylistItemsInRecord(playlists[0]) });
}

function isMissingNumberingPolicyColumnError(error: unknown): boolean {
  const msg = error instanceof Error ? error.message : String(error);
  return msg.includes("numbering_policy") && (msg.includes("400") || msg.includes("PGRST204") || msg.includes("42703"));
}

async function createPlaylist(request: Request, env: Env): Promise<Response> {
  const user = await adminUser(request, env);
  const input = await body(request);
  const title = requiredString(input.title, "title", 120);
  const epgUrl = optionalString(input.epg_url || input.epgUrl, "EPG URL");
  if (epgUrl && !isHttpsUrl(epgUrl)) throw new Error("Invalid EPG URL");

  const rawPolicy = input.numbering_policy ?? input.numberingPolicy;
  let policy: PlaylistNumberingPolicy | null = null;
  if (rawPolicy !== undefined && rawPolicy !== null && rawPolicy !== "") {
    policy = normalizeNumberingPolicy(rawPolicy);
    if (!policy) throw new Error("Invalid numbering policy.");
  }

  const basePayload: Record<string, unknown> = {
    owner_id: user.id,
    title,
    description: optionalString(input.description, "description", 500),
    artwork_url: optionalString(input.artwork_url || input.artworkUrl, "artwork URL"),
    epg_url: epgUrl,
    category: optionalString(input.category, "category", 50) ?? "general",
    target_app: "tv",
    is_published: input.is_published ?? true
  };

  let playlists: Record<string, unknown>[];
  if (policy) {
    try {
      playlists = await supabaseJson(env, "/rest/v1/playlists?select=*", {
        method: "POST",
        headers: { prefer: "return=representation" },
        body: JSON.stringify({ ...basePayload, numbering_policy: policy })
      }) as Record<string, unknown>[];
    } catch (err) {
      if (!isMissingNumberingPolicyColumnError(err)) throw err;
      playlists = await supabaseJson(env, "/rest/v1/playlists?select=*", {
        method: "POST",
        headers: { prefer: "return=representation" },
        body: JSON.stringify(basePayload)
      }) as Record<string, unknown>[];
    }
  } else {
    playlists = await supabaseJson(env, "/rest/v1/playlists?select=*", {
      method: "POST",
      headers: { prefer: "return=representation" },
      body: JSON.stringify(basePayload)
    }) as Record<string, unknown>[];
  }
  return json({ playlist: playlists[0] ? sortPlaylistItemsInRecord(playlists[0]) : playlists[0] }, 201);
}

async function duplicatePlaylist(request: Request, env: Env, ctx: ExecutionContext, playlistId: string): Promise<Response> {
  const user = await adminUser(request, env);
  const input = await body(request).catch(() => ({} as Record<string, unknown>));
  const origin = new URL(request.url).origin;

  const sources = await supabaseJson(
    env,
    `/rest/v1/playlists?id=eq.${encodeURIComponent(playlistId)}&owner_id=eq.${user.id}&select=*,playlist_items(*)`
  ) as Record<string, unknown>[];
  const source = sources[0];
  if (!source) return json({ error: "Playlist not found." }, 404);

  const sourceTitle = String(source.title || "Playlist").trim() || "Playlist";
  const defaultTitle = `${sourceTitle.slice(0, 113)} (Copy)`;
  const title = optionalString(input.title, "title", 120) ?? defaultTitle;
  const description = input.description !== undefined
    ? optionalString(input.description, "description", 500)
    : (typeof source.description === "string" ? source.description : null);
  const category = input.category !== undefined
    ? (optionalString(input.category, "category", 50) ?? "general")
    : (typeof source.category === "string" && source.category.trim() ? source.category : "general");
  const isPublished = typeof input.is_published === "boolean" ? input.is_published : true;

  // Never point a duplicated playlist at another playlist's managed /api/v1/guides/<oldId> URL
  const rawSourceEpg = typeof source.epg_url === "string" ? source.epg_url.trim() : "";
  const initialEpgUrl = rawSourceEpg && !rawSourceEpg.includes("/api/v1/guides/") ? rawSourceEpg : null;

  const createdList = await supabaseJson(env, "/rest/v1/playlists?select=*", {
    method: "POST",
    headers: { prefer: "return=representation" },
    body: JSON.stringify({
      owner_id: user.id,
      title,
      description,
      artwork_url: typeof source.artwork_url === "string" ? source.artwork_url : null,
      epg_url: initialEpgUrl,
      category,
      target_app: typeof source.target_app === "string" && source.target_app ? source.target_app : "tv",
      is_published: isPublished
    })
  }) as Record<string, unknown>[];
  const created = createdList[0];
  if (!created?.id) return json({ error: "Failed to duplicate playlist." }, 500);

  const sourceItems = Array.isArray(source.playlist_items)
    ? [...(source.playlist_items as Record<string, unknown>[])].sort(comparePlaylistItemsByChannelNumberGlobal)
    : [];

  // Safely clear secondary grandfathered duplicate channel numbers so guard_playlist_channel_number
  // never aborts mid-copy with 23505, while leaving unique channel metadata completely untouched.
  const seenNumberKeys = new Set<string>();
  let clearedLegacyDuplicates = 0;
  const clonedPayload = sourceItems
    .filter((item) => typeof item?.media_url === "string" && item.media_url.trim().length > 0)
    .map((item, idx) => {
      const rawMeta = (item.metadata && typeof item.metadata === "object" && !Array.isArray(item.metadata))
        ? (item.metadata as Record<string, unknown>)
        : {};
      const key = channelNumberKey(channelNumberOf(rawMeta));
      let metadata = rawMeta;
      if (key) {
        if (seenNumberKeys.has(key)) {
          const copyMeta = { ...rawMeta };
          delete copyMeta.tvg_chno;
          delete copyMeta.tvgChno;
          metadata = copyMeta;
          clearedLegacyDuplicates++;
        } else {
          seenNumberKeys.add(key);
        }
      }
      return {
        playlist_id: created.id,
        title: String(item.title || `Channel ${idx + 1}`).slice(0, 120),
        artist: typeof item.artist === "string" ? item.artist : null,
        media_url: String(item.media_url),
        duration_seconds: typeof item.duration_seconds === "number" ? item.duration_seconds : -1,
        position: idx + 1,
        metadata
      };
    });

  const insertedItems: Record<string, unknown>[] = [];
  const CHUNK_SIZE = 200;
  try {
    for (let i = 0; i < clonedPayload.length; i += CHUNK_SIZE) {
      const chunk = clonedPayload.slice(i, i + CHUNK_SIZE);
      const createdChunk = await supabaseJson(env, "/rest/v1/playlist_items?select=*", {
        method: "POST",
        headers: { prefer: "return=representation" },
        body: JSON.stringify(chunk)
      }) as Record<string, unknown>[];
      insertedItems.push(...createdChunk);
    }
  } catch (err) {
    // Clean up newly created playlist shell so failed copies never leave orphaned partial playlists.
    await supabaseJson(
      env,
      `/rest/v1/playlists?id=eq.${encodeURIComponent(String(created.id))}&owner_id=eq.${user.id}`,
      { method: "DELETE" }
    ).catch(() => undefined);
    throw err;
  }

  let epgPublished = false;
  const newPlaylistId = String(created.id);
  // A lineup with its own numbers hands them to its copy.
  const ownPlan = await supabaseJson(env, `/rest/v1/hub_settings?key=eq.${encodeURIComponent(numberPlanKey(user.id, playlistId))}&select=value&limit=1`).catch(() => []) as { value?: unknown }[];
  if (ownPlan?.[0]?.value) await storeNumberPlan(env, numberPlanKey(user.id, newPlaylistId), normalizeNumberPlan(ownPlan[0].value)).catch(() => undefined);
  if (insertedItems.length > 0) {
    // Fast-path: instantly clone source playlist's managed EPG if present in R2/DB
    try {
      const srcGuides = await supabaseJson(
        env,
        `/rest/v1/epg_guides?playlist_id=eq.${encodeURIComponent(playlistId)}&owner_id=eq.${user.id}&select=source_url,object_key,xml_content,channel_count,programme_count`
      ) as Record<string, unknown>[];
      const sg = srcGuides[0];
      if (sg && Number(sg.programme_count || 0) > 0) {
        let xmlPayload = "";
        if (sg.object_key) {
          const obj = await env.EPG_BUCKET.get(String(sg.object_key));
          if (obj) xmlPayload = await new Response(obj.body).text();
        } else if (typeof sg.xml_content === "string") {
          xmlPayload = sg.xml_content;
        }
        if (xmlPayload.includes("<programme")) {
          const newKey = managedGuideObjectKey(newPlaylistId);
          await env.EPG_BUCKET.put(newKey, xmlPayload, {
            httpMetadata: { contentType: "application/xml; charset=utf-8" }
          });
          await supabaseJson(env, "/rest/v1/epg_guides?on_conflict=playlist_id", {
            method: "POST",
            headers: { prefer: "resolution=merge-duplicates,return=minimal" },
            body: JSON.stringify({
              owner_id: user.id,
              playlist_id: newPlaylistId,
              name: `${title} Guide`,
              source_url: sg.source_url ?? null,
              xml_content: null,
              object_key: newKey,
              channel_count: Number(sg.channel_count || 0),
              programme_count: Number(sg.programme_count || 0),
              updated_at: new Date().toISOString(),
              refresh_started_at: null,
              refresh_error: null
            })
          });
          const newGuideUrl = `${origin}/api/v1/guides/${newPlaylistId}.xml.gz`;
          await supabaseJson(env, `/rest/v1/playlists?id=eq.${encodeURIComponent(newPlaylistId)}&owner_id=eq.${user.id}`, {
            method: "PATCH",
            body: JSON.stringify({ epg_url: newGuideUrl, updated_at: new Date().toISOString() })
          });
          created.epg_url = newGuideUrl;
          epgPublished = true;
        }
      }
    } catch { /* fall back to async auto-rebuild below */ }

    if (!epgPublished) {
      queuePlaylistAutoEpgRebuild(env, ctx, user.id, [newPlaylistId], origin);
    }
  }

  return json(
    {
      playlist: { ...created, playlist_items: insertedItems },
      copiedItems: insertedItems.length,
      clearedLegacyDuplicates,
      epgPublished,
      epgQueued: insertedItems.length > 0 && !epgPublished
    },
    201
  );
}

async function updatePlaylist(request: Request, env: Env, playlistId: string): Promise<Response> {
  const user = await adminUser(request, env);
  const input = await body(request);
  const patch: Record<string, unknown> = { updated_at: new Date().toISOString() };
  if (input.title) patch.title = requiredString(input.title, "title", 120);
  if (input.category !== undefined) patch.category = requiredString(input.category, "category", 50);
  if (input.description !== undefined) patch.description = optionalString(input.description, "description", 500);
  if (input.artwork_url !== undefined || input.artworkUrl !== undefined) patch.artwork_url = optionalString(input.artwork_url || input.artworkUrl, "artwork URL");
  if (input.epg_url !== undefined || input.epgUrl !== undefined) {
    const epgUrl = optionalString(input.epg_url || input.epgUrl, "EPG URL");
    if (epgUrl && !isHttpsUrl(epgUrl)) throw new Error("Invalid EPG URL");
    patch.epg_url = epgUrl;
  }
  if (typeof input.is_published === "boolean") patch.is_published = input.is_published;

  const rawPolicy = input.numbering_policy ?? input.numberingPolicy;
  if (rawPolicy !== undefined && rawPolicy !== null && rawPolicy !== "") {
    const policy = normalizeNumberingPolicy(rawPolicy);
    if (!policy) throw new Error("Invalid numbering policy.");
    patch.numbering_policy = policy;
  }

  let playlists: Record<string, unknown>[];
  try {
    playlists = await supabaseJson(
      env,
      `/rest/v1/playlists?id=eq.${encodeURIComponent(playlistId)}&owner_id=eq.${user.id}&select=*`,
      {
        method: "PATCH",
        headers: { prefer: "return=representation" },
        body: JSON.stringify(patch)
      }
    ) as Record<string, unknown>[];
  } catch (err) {
    if (!patch.numbering_policy || !isMissingNumberingPolicyColumnError(err)) throw err;
    const fallbackPatch = { ...patch };
    delete fallbackPatch.numbering_policy;
    playlists = await supabaseJson(
      env,
      `/rest/v1/playlists?id=eq.${encodeURIComponent(playlistId)}&owner_id=eq.${user.id}&select=*`,
      {
        method: "PATCH",
        headers: { prefer: "return=representation" },
        body: JSON.stringify(fallbackPatch)
      }
    ) as Record<string, unknown>[];
  }
  if (!playlists[0]) return json({ error: "Playlist not found." }, 404);
  return json({ playlist: sortPlaylistItemsInRecord(playlists[0]) });
}

async function deletePlaylist(request: Request, env: Env, playlistId: string): Promise<Response> {
  const user = await adminUser(request, env);
  await supabaseJson(
    env,
    `/rest/v1/playlists?id=eq.${encodeURIComponent(playlistId)}&owner_id=eq.${user.id}`,
    { method: "DELETE" }
  );
  await supabaseJson(env, `/rest/v1/hub_settings?key=eq.${encodeURIComponent(numberPlanKey(user.id, playlistId))}`, { method: "DELETE" }).catch(() => undefined);
  return json({ ok: true });
}

async function bulkPlaylistNumbering(request: Request, env: Env, _ctx: ExecutionContext, playlistId: string): Promise<Response> {
  const tStart = Date.now();
  const user = await adminUser(request, env);
  const input = await body(request);
  const playlists = await supabaseJson(
    env,
    `/rest/v1/playlists?id=eq.${encodeURIComponent(playlistId)}&owner_id=eq.${user.id}&select=*`
  ) as Record<string, unknown>[];
  if (playlists.length !== 1 || String(playlists[0].id) !== playlistId) {
    return json({ error: "Playlist not found." }, 404);
  }
  const items = await readPlaylistItems(env, playlistId, 2000);

  const policy = resolvePlaylistNumberingPolicy(playlists[0]);
  const planMode: BulkNumberingPlanMode = input.planMode === "missing_only" ? "missing_only" : "reorganize";
  const overrides = input.overrides ?? {};
  const lockOverrides = input.lockOverrides ?? {};
  const metaOverrides = input.metaOverrides ?? {};
  if (typeof overrides !== "object" || Array.isArray(overrides)) throw new Error("Invalid bulk overrides.");
  if (typeof lockOverrides !== "object" || Array.isArray(lockOverrides)) throw new Error("Invalid lock overrides.");
  if (typeof metaOverrides !== "object" || Array.isArray(metaOverrides)) throw new Error("Invalid metadata overrides.");

  const scope = {
    playlistId,
    playlistTitle: String(playlists[0].title || ""),
    numberingPolicy: policy,
    planMode,
    channelCount: items.length
  };

  if (policy === "manual") {
    const hasEdits =
      Object.keys(overrides as Record<string, unknown>).length > 0 ||
      Object.keys(lockOverrides as Record<string, unknown>).length > 0 ||
      Object.keys(metaOverrides as Record<string, unknown>).length > 0;
    const policyReason =
      "Manual Only playlist policy — switch policy to Regional Automatic in Playlist Settings to bulk-number";
    if (input.apply === true || hasEdits) {
      return json(
        {
          error:
            "This playlist is set to Manual Only. Change Numbering Policy to Regional Automatic in Playlist Settings to run bulk numbering."
        },
        409
      );
    }
    const protectedPlan = [...items].sort(comparePlaylistItemsByChannelNumberGlobal).map((row) => {
      const meta = channelMetadata(row);
      const num = channelNumberOf(meta);
      return {
        id: String(row.id),
        title: String(row.title || ""),
        group: String(meta.group || ""),
        callsign: String(meta.callsign || ""),
        logo: String(meta.tvg_logo || ""),
        market: localNumberingMarket(meta),
        city: localCity(meta, row.title),
        category: String(meta.numbering_category || ""),
        networkFamily: String(meta.network_family || ""),
        tierId: "",
        old: num,
        proposed: num,
        status: "protected" as const,
        reason: policyReason,
        mode: "" as const,
        locked: true,
        isRadio: meta.radio === true,
        suggestions: [] as string[],
        inferredMeta: {}
      };
    });
    return json({
      ...scope,
      protected: true,
      plan: protectedPlan,
      tiers: summarizeTierUtilization(protectedPlan),
      token: null,
      conflicts: 0,
      changes: 0,
      review: 0
    });
  }

  // The Numbers page previews a plan before it is saved; applying always uses the saved one.
  const numberPlan = input.numberPlan && input.apply !== true
    ? normalizeNumberPlan(input.numberPlan)
    : await loadNumberPlan(env, user.id, playlistId);
  // A protected lineup can be counted as if it followed the plan. Applying needs its protection turned off first (the database checks).
  const preserveExisting = policy === "curated" && input.asIfOpen !== true;
  const tPlanStart = Date.now();
  const plan = planBulkNumbering(items, overrides as Record<string, unknown>, {
    planMode,
    lockOverrides: lockOverrides as Record<string, boolean>,
    metaOverrides: metaOverrides as Record<string, BulkMetaOverride>,
    preserveExisting,
    numberPlan
  });
  const planMs = Date.now() - tPlanStart;

  const hasV2Migration = Object.hasOwn(playlists[0], "numbering_policy");
  const tTokenStart = Date.now();
  const snapshot = hasV2Migration
    ? {
        kind: "v2",
        items: items
          .map((row) => {
            const meta = channelMetadata(row);
            return {
              id: String(row.id),
              chno: channelNumberKey(channelNumberOf(meta)),
              locked: meta.number_locked === true,
              title: row.title
            };
          })
          .sort((a, b) => a.id.localeCompare(b.id))
      }
    : items
        .map((row) => ({ id: String(row.id), metadata: row.metadata, title: row.title }))
        .sort((a, b) => a.id.localeCompare(b.id));

  const tokenPayload = plan.map((r) => ({
    id: r.id,
    old: r.old,
    proposed: r.proposed,
    status: r.status,
    mode: r.mode,
    locked: r.locked,
    meta: r.inferredMeta
  }));
  const token = await sha256(JSON.stringify({ playlistId, planMode, snapshot, tokenPayload }));
  const tokenMs = Date.now() - tTokenStart;

  const conflicts = plan.filter((row) => row.status === "conflict").length;
  const review = plan.filter((row) => row.status === "review").length;
  const lockOverrideMap = lockOverrides as Record<string, boolean>;
  const metaOverrideMap = metaOverrides as Record<string, BulkMetaOverride>;

  const updates = plan
    .filter((row) => {
      if (row.isRadio) return false;
      const numberChanged = row.old !== row.proposed;
      const explicitManual = row.status === "manual";
      const explicitLockChanged = Object.hasOwn(lockOverrideMap, row.id);
      const explicitMetaChanged = Object.hasOwn(metaOverrideMap, row.id);
      const hasInferredStation = hasV2Migration && row.mode === "auto" && Object.keys(row.inferredMeta).length > 0;
      if (!numberChanged && !explicitManual && !explicitLockChanged && !explicitMetaChanged && !hasInferredStation) {
        return false;
      }
      // Pre-202612150003 RPC strictly requires a 4-digit number and mode in ('auto', 'manual')
      if (!hasV2Migration) {
        return /^[1-9]\d{3}$/.test(row.proposed) && (row.mode === "auto" || row.mode === "manual");
      }
      return /^[1-9]\d{3}$/.test(row.proposed) || (row.proposed === "" && (explicitLockChanged || explicitMetaChanged));
    })
    .map((row) => {
      const effectiveMode: "auto" | "manual" =
        row.mode === "manual" || row.locked ? "manual" : "auto";
      if (!hasV2Migration) {
        return { id: row.id, number: row.proposed, mode: effectiveMode };
      }
      return {
        id: row.id,
        number: row.proposed,
        mode: effectiveMode,
        locked: row.locked,
        keep_unnumbered: row.proposed === "" ? "true" : "false",
        meta: row.inferredMeta
      };
    });

  const visibleChangeCount = plan.filter(
    (row) =>
      row.old !== row.proposed ||
      row.status === "manual" ||
      Object.hasOwn(lockOverrideMap, row.id) ||
      Object.hasOwn(metaOverrideMap, row.id)
  ).length;

  const tiers = summarizeTierUtilization(plan, numberPlan);

  if (input.apply !== true) {
    return json({
      ...scope,
      preserveExisting,
      plan,
      tiers,
      token,
      conflicts,
      review,
      changes: visibleChangeCount,
      dbUpdates: updates.length
    });
  }

  if (input.token !== token) {
    return json({ error: "Playlist or proposed order changed. Refresh preview before approving." }, 409);
  }
  if (conflicts > 0) {
    throw new Error("Invalid bulk numbering: resolve conflicting channel numbers before approving.");
  }
  if (review > 0 && input.acknowledgeReview !== true) {
    return json(
      {
        error: `Confirm keeping ${review} unresolved review channel${review === 1 ? "" : "s"} unchanged (or assign overrides) before applying.`
      },
      409
    );
  }

  let rpcMs = 0;
  if (updates.length > 0) {
    const tRpcStart = Date.now();
    const response = await supabase(env, "/rest/v1/rpc/apply_playlist_channel_numbers", {
      method: "POST",
      body: JSON.stringify({
        p_owner_id: user.id,
        p_playlist_id: playlistId,
        p_snapshot: snapshot,
        p_updates: updates
      })
    });
    rpcMs = Date.now() - tRpcStart;
    if (!response.ok) {
      const detail = await response
        .json<{ code?: string; message?: string }>()
        .catch(() => ({} as { code?: string; message?: string }));
      console.error(
        JSON.stringify({
          event: "bulk_numbering_apply_failed",
          playlistId,
          status: response.status,
          code: detail.code,
          message: detail.message,
          planMs,
          tokenMs,
          rpcMs
        })
      );
      if (detail.code === "PGRST202" || response.status === 404 || detail.code === "42883") {
        return json(
          {
            error:
              "Bulk numbering database migration is missing or outdated. Apply the channel numbering migrations to the GLZHub Supabase project."
          },
          503
        );
      }
      if (detail.code === "40001" || detail.code === "40P01") {
        return json({ error: "Playlist changed or another write is in progress. Refresh the preview and retry." }, 409);
      }
      if (detail.code === "23505") {
        return json({ error: "Database rejected a duplicate assignment or position. No changes were saved. Refresh the preview." }, 409);
      }
      if (detail.code === "42501") {
        const isProtected = String(detail.message || "").toLowerCase().includes("protected");
        return json(
          {
            error: isProtected
              ? "Curated playlist numbering is protected at the database level."
              : "Bulk numbering database permission is missing. Check the migration service_role grant."
          },
          isProtected ? 409 : 503
        );
      }
      return json(
        {
          error:
            "Database rejected bulk numbering (HTTP " +
            response.status +
            ", " +
            (detail.code || "unknown code") +
            "). No changes were saved. Check Worker logs."
        },
        502
      );
    }
    const count = await response.json().catch(() => null);
    if (count !== updates.length) {
      return json(
        {
          error: "Database returned an unexpected update count. Reload the playlist to verify its state before retrying."
        },
        502
      );
    }
  }

  console.log(
    JSON.stringify({
      event: "bulk_numbering_applied",
      playlistId,
      channels: items.length,
      updated: updates.length,
      visibleChanges: visibleChangeCount,
      planMs,
      tokenMs,
      rpcMs,
      totalMs: Date.now() - tStart
    })
  );

  // Note: XMLTV EPG content does not depend on tvg_chno or position, so no EPG rebuild is triggered here.
  return json({ ...scope, updated: visibleChangeCount, dbUpdated: updates.length });
}

async function previewPlaylistNumber(request: Request, env: Env, playlistId: string): Promise<Response> {
  const user = await adminUser(request, env);
  const input = await body(request);
  const playlist = await numberingPlaylist(env, playlistId, user.id);
  if (!playlist) return json({ error: "Playlist not found." }, 404);
  const items = (playlist.playlist_items || []) as Record<string, unknown>[];
  const current = input.itemId ? items.find((it) => String(it.id) === String(input.itemId)) : undefined;
  if (input.itemId && !current) return json({ error: "Channel not found." }, 404);
  if (!input.metadata || typeof input.metadata !== "object" || Array.isArray(input.metadata)) {
    throw new Error("Invalid numbering metadata.");
  }
  const metadata = assignNumberForPlaylist(
    playlist,
    {
      ...(input.metadata as Record<string, unknown>),
      numbering_title: input.title ?? current?.title
    },
    items,
    current
  );
  return json({
    channelNumber: channelNumberOf(metadata),
    numberingPolicy: resolvePlaylistNumberingPolicy(playlist),
    inferred: {
      callsign: metadata.callsign ?? null,
      market_code: metadata.market_code ?? null,
      ota_major_channel: metadata.ota_major_channel ?? null,
      numbering_category: metadata.numbering_category ?? null,
      network_family: metadata.network_family ?? null,
      station_source: metadata.numbering_station_source ?? null
    },
    advisory: true
  });
}

async function addPlaylistItem(request: Request, env: Env, ctx: ExecutionContext, playlistId: string): Promise<Response> {
  const user = await adminUser(request, env);
  const input = await body(request);
  const playlist = await numberingPlaylist(env, playlistId, user.id);
  if (!playlist) return json({ error: "Playlist not found." }, 404);

  const metadata = (input.metadata && typeof input.metadata === "object") ? input.metadata as Record<string, unknown> : {};
  if (input.tvgId || input.tvg_id) metadata.tvg_id = input.tvgId || input.tvg_id;
  if (input.tvgChno || input.tvg_chno) metadata.tvg_chno = input.tvgChno || input.tvg_chno;
  if (input.tvgLogo || input.tvg_logo) metadata.tvg_logo = input.tvgLogo || input.tvg_logo;
  if (input.callsign || input.x_callsign) metadata.callsign = input.callsign || input.x_callsign;
  if (input.isRadio || input.radio) metadata.radio = true;
  checkBackupLink(metadata);

  const mediaUrl = requiredString(input.media_url || input.mediaUrl, "media URL", 2048);
  if (!isHttpsUrl(mediaUrl)) throw new Error("Invalid media URL");
  const items = await supabaseJson(env, "/rest/v1/playlist_items?select=*", {
    method: "POST",
    headers: { prefer: "return=representation" },
    body: JSON.stringify({
      playlist_id: playlistId,
      title: requiredString(input.title, "item title", 120),
      artist: optionalString(input.artist, "artist", 120),
      media_url: mediaUrl,
      duration_seconds: typeof input.duration_seconds === "number" ? input.duration_seconds : -1,
      position: typeof input.position === "number" ? input.position : 0,
      metadata: assignNumberForPlaylist(
        playlist,
        { ...metadata, numbering_title: input.title },
        (playlist.playlist_items || []) as Record<string, unknown>[]
      )
    })
  }) as Record<string, unknown>[];
  await supabaseJson(env, `/rest/v1/playlists?id=eq.${encodeURIComponent(playlistId)}&owner_id=eq.${user.id}`, {
    method: "PATCH",
    body: JSON.stringify({ updated_at: new Date().toISOString() })
  }).catch(() => undefined);
  queuePlaylistAutoEpgRebuild(env, ctx, user.id, [playlistId], new URL(request.url).origin);
  return json({ item: items[0] }, 201);
}

/** An empty backup link is taken out rather than stored, so "has a backup" is one question to the database. */
function checkBackupLink(metadata: Record<string, unknown>): void {
  if (!Object.hasOwn(metadata, "backup_url")) return;
  const link = typeof metadata.backup_url === "string" ? metadata.backup_url.trim() : "";
  if (link && (!isHttpsUrl(link) || link.length > 2048)) throw new Error("Invalid backup link. It has to start with https://");
  metadata.backup_url = link || null;
}

/** Which guide channel a channel uses. Kept apart from other edits so that a match never moves a channel number. */
function guideMatchMetadata(previous: Record<string, unknown>, guide: Record<string, unknown>): Record<string, unknown> {
  const next = { ...previous };
  if (guide.tvgId !== undefined) next.tvg_id = String(guide.tvgId ?? "").trim().slice(0, 200);
  if (Array.isArray(guide.declined)) {
    next.guide_declined = [...new Set(guide.declined.map((id) => String(id).trim().toLowerCase().slice(0, 200)).filter(Boolean))].slice(-40);
  }
  if (guide.by === "hub" || guide.by === "person") {
    next.guide_match = { from: String(previous.tvg_id || ""), to: next.tvg_id, by: guide.by, at: new Date().toISOString() };
  } else if (guide.by === null) {
    delete next.guide_match;
  }
  return next;
}

async function updatePlaylistItem(
  request: Request,
  env: Env,
  ctx: ExecutionContext,
  playlistId: string,
  itemId: string
): Promise<Response> {
  const user = await adminUser(request, env);
  const input = await body(request);
  const playlist = await numberingPlaylist(env, playlistId, user.id);
  if (!playlist) return json({ error: "Playlist not found." }, 404);

  const existing = (playlist.playlist_items || []) as Record<string, unknown>[];
  const current = existing.find((it) => String(it.id) === itemId);

  const patch: Record<string, unknown> = {};
  if (input.title !== undefined) patch.title = requiredString(input.title, "item title", 120);
  if (input.media_url !== undefined || input.mediaUrl !== undefined) {
    const mediaUrl = requiredString(input.media_url || input.mediaUrl, "media URL", 2048);
    if (!isHttpsUrl(mediaUrl)) throw new Error("Invalid media URL");
    patch.media_url = mediaUrl;
  }
  if (typeof input.position === "number") patch.position = Math.max(0, Math.trunc(input.position));
  if (input.metadata && typeof input.metadata === "object" && !Array.isArray(input.metadata)) {
    if (!current) return json({ error: "Channel not found." }, 404);
    const incoming = input.metadata as Record<string, unknown>;
    checkBackupLink(incoming);
    patch.metadata = assignNumberForPlaylist(
      playlist,
      {
        ...incoming,
        numbering_title: patch.title ?? current.title
      },
      existing,
      current
    );
  }
  if (input.guide && typeof input.guide === "object" && !Array.isArray(input.guide)) {
    if (!current) return json({ error: "Channel not found." }, 404);
    patch.metadata = guideMatchMetadata(channelMetadata(current), input.guide as Record<string, unknown>);
  }
  if (!Object.keys(patch).length) throw new Error("Invalid playlist item update");

  const items = await supabaseJson(
    env,
    `/rest/v1/playlist_items?id=eq.${encodeURIComponent(itemId)}&playlist_id=eq.${encodeURIComponent(playlistId)}&select=*`,
    { method: "PATCH", headers: { prefer: "return=representation" }, body: JSON.stringify(patch) }
  ) as Record<string, unknown>[];
  if (!items[0]) return json({ error: "Channel not found." }, 404);

  if (patch.title !== undefined || patch.media_url !== undefined || patch.metadata !== undefined || patch.position !== undefined) {
    await supabaseJson(env, `/rest/v1/playlists?id=eq.${encodeURIComponent(playlistId)}&owner_id=eq.${user.id}`, {
      method: "PATCH",
      body: JSON.stringify({ updated_at: new Date().toISOString() })
    }).catch(() => undefined);

    const prevMeta = channelMetadata(current);
    const nextMeta = patch.metadata ? (patch.metadata as Record<string, unknown>) : prevMeta;
    const epgRelevantChanged =
      (patch.title !== undefined && patch.title !== current?.title) ||
      (patch.media_url !== undefined && patch.media_url !== current?.media_url) ||
      String(prevMeta.tvg_id || "") !== String(nextMeta.tvg_id || "") ||
      String(prevMeta.callsign || "") !== String(nextMeta.callsign || "") ||
      String(prevMeta.group || "") !== String(nextMeta.group || "");
    if (epgRelevantChanged) {
      queuePlaylistAutoEpgRebuild(env, ctx, user.id, [playlistId], new URL(request.url).origin);
    }
  }
  return json({ item: items[0] });
}

type ImportedPlaylistItem = {
  title: string;
  media_url: string;
  duration_seconds: number;
  position: number;
  metadata: Record<string, unknown>;
};

function importedPlaylistItem(value: unknown, position: number): ImportedPlaylistItem {
  if (!value || typeof value !== "object" || Array.isArray(value)) throw new Error(`Invalid channel ${position}`);
  const item = value as Record<string, unknown>;
  const mediaUrl = requiredString(item.media_url || item.mediaUrl, `channel ${position} URL`, 2048);
  if (!isHttpsUrl(mediaUrl)) throw new Error(`Invalid channel ${position} URL`);
  return {
    title: requiredString(item.title, `channel ${position} title`, 120),
    media_url: mediaUrl,
    duration_seconds: typeof item.duration_seconds === "number" ? Math.trunc(item.duration_seconds) : -1,
    position,
    metadata: item.metadata && typeof item.metadata === "object" && !Array.isArray(item.metadata)
      ? item.metadata as Record<string, unknown>
      : {}
  };
}

async function importPlaylistItems(request: Request, env: Env, ctx: ExecutionContext, playlistId: string): Promise<Response> {
  const user = await adminUser(request, env);
  const input = await body(request);
  if (!Array.isArray(input.items) || input.items.length === 0 || input.items.length > 2000) {
    throw new Error("Invalid M3U channel list");
  }
  const playlist = await numberingPlaylist(env, playlistId, user.id);
  if (!playlist) return json({ error: "Playlist not found." }, 404);
  const imported = input.items.map((item, index) => ({
    playlist_id: playlistId,
    ...importedPlaylistItem(item, index + 1)
  }));

  const policy = resolvePlaylistNumberingPolicy(playlist);
  const existing = input.replace === true ? [] : (playlist.playlist_items || []) as Record<string, unknown>[];
  if (input.autoNumberMissing === true && policy !== "regional") {
    throw new Error(
      policy === "curated"
        ? "Invalid automatic assignment: curated playlist numbering is protected; import explicit channel numbers."
        : "Invalid automatic assignment: playlist policy is Manual Only."
    );
  }

  // Safely strip colliding duplicate provider numbers and optionally auto-number resolvable channels
  // without aborting the entire M3U import when a group or station requires manual review.
  let batchStats = { autoNumbered: 0, clearedCollisions: 0, needsReview: 0 };
  if (input.autoNumberMissing === true || input.stripCollisions !== false) {
    batchStats = prepareBatchChannelNumbers(imported, existing, {
      policy,
      autoNumberMissing: input.autoNumberMissing === true,
      stripProviderCollisions: true,
      numberPlan: playlist.number_plan as NumberPlan | null
    });
  }
  validatePlaylistNumberBatch(imported, existing);

  if (imported.length > 1) {
    imported.sort(comparePlaylistItemsByChannelNumberGlobal);
    imported.forEach((row, idx) => {
      row.position = idx + 1;
    });
  }

  let count = 0;
  if (input.replace === true) {
    count = await supabaseJson(env, "/rest/v1/rpc/replace_playlist_items", {
      method: "POST",
      body: JSON.stringify({ p_owner_id: user.id, p_playlist_id: playlistId, p_items: imported })
    }) as number;
  } else {
    const created = await supabaseJson(env, "/rest/v1/playlist_items?select=*", {
      method: "POST",
      headers: { prefer: "return=representation" },
      body: JSON.stringify(imported)
    }) as Record<string, unknown>[];
    count = created.length;
  }
  await supabaseJson(env, `/rest/v1/playlists?id=eq.${encodeURIComponent(playlistId)}&owner_id=eq.${user.id}`, {
    method: "PATCH",
    body: JSON.stringify({ updated_at: new Date().toISOString() })
  }).catch(() => undefined);
  queuePlaylistAutoEpgRebuild(env, ctx, user.id, [playlistId], new URL(request.url).origin);
  return json(
    {
      imported: count,
      autoNumbered: batchStats.autoNumbered,
      clearedCollisions: batchStats.clearedCollisions,
      needsReview: batchStats.needsReview,
      epgQueued: true
    },
    201
  );
}

async function reorderPlaylistItems(request: Request, env: Env, playlistId: string): Promise<Response> {
  const user = await adminUser(request, env);
  const input = await body(request);
  if (!Array.isArray(input.itemIds) || input.itemIds.length > 2000) throw new Error("Invalid channel order");
  const itemIds = input.itemIds.map((id, index) => requiredString(id, `channel ${index + 1} ID`, 64));
  if (new Set(itemIds).size !== itemIds.length) throw new Error("Invalid channel order");
  const playlists = await supabaseJson(
    env,
    `/rest/v1/playlists?id=eq.${encodeURIComponent(playlistId)}&owner_id=eq.${user.id}&select=id`
  ) as Record<string, unknown>[];
  if (!playlists[0]) return json({ error: "Playlist not found." }, 404);
  const existing = await supabaseJson(
    env,
    `/rest/v1/playlist_items?playlist_id=eq.${encodeURIComponent(playlistId)}&select=id`
  ) as Record<string, unknown>[];
  const existingIds = new Set(existing.map((item) => String(item.id)));
  if (itemIds.length !== existingIds.size || itemIds.some((id) => !existingIds.has(id))) {
    throw new Error("Invalid channel order");
  }
  const updated = await supabaseJson(env, "/rest/v1/rpc/reorder_playlist_items", {
    method: "POST", body: JSON.stringify({ p_owner_id: user.id, p_playlist_id: playlistId, p_item_ids: itemIds })
  }) as number;
  return json({ ok: true, updated });
}

async function deletePlaylistItem(request: Request, env: Env, playlistId: string, itemId: string): Promise<Response> {
  const user = await adminUser(request, env);
  const playlists = await supabaseJson(
    env,
    `/rest/v1/playlists?id=eq.${encodeURIComponent(playlistId)}&owner_id=eq.${user.id}&select=id`
  ) as Record<string, unknown>[];
  if (!playlists[0]) return json({ error: "Playlist not found." }, 404);

  await supabaseJson(
    env,
    `/rest/v1/playlist_items?id=eq.${encodeURIComponent(itemId)}&playlist_id=eq.${encodeURIComponent(playlistId)}`,
    { method: "DELETE" }
  );
  return json({ ok: true });
}

async function ownedPlaylist(request: Request, env: Env, playlistId: string): Promise<{ user: { id: string }; playlist: Record<string, unknown> }> {
  const user = await adminUser(request, env);
  const rows = await supabaseJson(env,
    `/rest/v1/playlists?id=eq.${encodeURIComponent(playlistId)}&owner_id=eq.${user.id}&select=id,title,is_published`
  ) as Record<string, unknown>[];
  if (!rows[0]) throw new Response("Playlist not found", { status: 404 });
  return { user, playlist: rows[0] };
}

function guideWriteEnabled(env: Env): boolean {
  return env.HUB_COORDINATED_GUIDE === "1";
}

class GuideWriteError extends Error {
  constructor(message: string, readonly status: number) { super(message); }
}

async function withGuideWrite<T>(env: Env, ownerId: string, playlistId: string, action: (token?: string) => Promise<T>): Promise<T> {
  if (!guideWriteEnabled(env)) return action();
  const started = Date.now();
  const token = crypto.randomUUID();
  const path = `/rest/v1/playlists?id=eq.${encodeURIComponent(playlistId)}&owner_id=eq.${encodeURIComponent(ownerId)}`;
  const now = new Date(started).toISOString();
  const rows = await supabaseJson(env, `${path}&or=(epg_write_expires_at.is.null,epg_write_expires_at.lt.${encodeURIComponent(now)})&select=id`, {
    method: "PATCH", headers: { prefer: "return=representation" },
    body: JSON.stringify({ epg_write_token: token, epg_write_expires_at: new Date(started + 10 * 60_000).toISOString() })
  }) as Record<string, unknown>[];
  if (!rows[0]) {
    console.log(JSON.stringify({ event: "epg_write_busy", playlistId }));
    throw new GuideWriteError("Another guide refresh is running for this playlist. Try again when it finishes.", 409);
  }
  try {
    return await action(token);
  } catch (error) {
    console.error(JSON.stringify({
      event: "epg_write_failed", playlistId, wallMs: Date.now() - started,
      message: error instanceof Error ? error.message : String(error)
    }));
    throw error;
  } finally {
    await supabaseJson(env, `${path}&epg_write_token=eq.${token}`, {
      method: "PATCH", body: JSON.stringify({ epg_write_token: null, epg_write_expires_at: null })
    }).catch((error) => console.error(JSON.stringify({ event: "epg_lease_release_failed", playlistId, error: String(error) })));
  }
}

async function commitGuideRevision(
  env: Env, ownerId: string, playlistId: string, token: string, publicUrl: string,
  name: string, sourceUrl: string | null, guide: { xml: string; channelCount: number; programmeCount: number },
  warning: string | null
): Promise<Record<string, unknown>> {
  const start = Date.now();
  const key = `guides/${playlistId}/${token}.xml`;
  await env.EPG_BUCKET.put(key, guide.xml, { httpMetadata: { contentType: "application/xml; charset=utf-8" } });
  const dbStart = Date.now();
  // A transport failure can happen after the database commits. Keep the staged object in that case.
  const result = await supabaseJson(env, "/rest/v1/rpc/commit_managed_guide", {
    method: "POST", body: JSON.stringify({
      p_playlist_id: playlistId, p_owner_id: ownerId, p_token: token, p_public_url: publicUrl,
      p_name: name, p_source_url: sourceUrl, p_object_key: key, p_channel_count: guide.channelCount,
      p_programme_count: guide.programmeCount, p_refresh_error: warning
    })
  }) as { guide: Record<string, unknown>; obsolete?: string };
  console.log(JSON.stringify({
    event: "epg_revision_committed", playlistId, programmes: guide.programmeCount,
    r2Ms: dbStart - start, dbMs: Date.now() - dbStart
  }));
  if (result.obsolete?.startsWith(`guides/${playlistId}/`) && result.obsolete !== key) {
    await env.EPG_BUCKET.delete(result.obsolete).catch((error) => console.error(JSON.stringify({
      event: "epg_revision_cleanup_failed", playlistId, error: String(error)
    })));
  }
  return result.guide;
}

async function getManagedGuide(request: Request, env: Env, playlistId: string): Promise<Response> {
  const { user } = await ownedPlaylist(request, env, playlistId);
  const rows = await supabaseJson(env,
    `/rest/v1/epg_guides?playlist_id=eq.${encodeURIComponent(playlistId)}&owner_id=eq.${user.id}&select=id,name,source_url,channel_count,programme_count,updated_at,refresh_error`
  ) as Record<string, unknown>[];
  return json({ guide: rows[0] ?? null });
}

async function saveManagedGuide(request: Request, env: Env, playlistId: string): Promise<Response> {
  const { user, playlist } = await ownedPlaylist(request, env, playlistId);
  const input = await body(request);
  return withGuideWrite(env, user.id, playlistId, (token) =>
    saveManagedGuideInput(env, user.id, playlist, playlistId, new URL(request.url).origin, input, token));
}

async function saveManagedGuideInput(
  env: Env, ownerId: string, playlist: Record<string, unknown>, playlistId: string, origin: string,
  input: Record<string, unknown>, token?: string
): Promise<Response> {
  const rawSourceUrl = optionalString(input.sourceUrl || input.source_url, "EPG source URL", 4096);
  const sourceUrls = parseEpgSourceUrls(rawSourceUrl);
  const sourceUrl = sourceUrls.length ? sourceUrls.join("\n") : null;
  const customName = optionalString(input.name, "guide name", 120);
  let rawXml = input.xml;

  if (sourceUrls.length && typeof rawXml !== "string") {
    try {
      const rebuilt = await rebuildFilteredPlaylistGuide(env, ownerId, playlistId, origin, sourceUrls, {
        useOnlyProvidedUrls: true,
        customName: customName || undefined, token
      });
      return json({
        guide: rebuilt.guide,
        url: rebuilt.url,
        matchedItemCount: rebuilt.matchedItemCount,
        totalItems: rebuilt.totalItems,
        rewrittenCount: rebuilt.rewrittenCount,
        autoMatchedTvgIds: rebuilt.autoMatchedTvgIds,
        sourcesUsed: rebuilt.sourcesUsed,
        failedSources: rebuilt.failedSources
      });
    } catch (err) {
      const msg = err instanceof Error ? err.message : String(err);
      if (!msg.includes("Playlist has no channels")) throw err;
      const merged = await fetchAndMergeXmlTvSources(sourceUrls);
      rawXml = merged.xml;
    }
  }
  const guide = validateXmlTv(rawXml);
  if (guide.programmeCount <= 0) {
    throw new GuideWriteError("No programmes were available. The published guide remains available.", 422);
  }
  const name = customName || `${String(playlist.title)} Guide`;
  const publicUrl = `${origin}/api/v1/guides/${playlistId}.xml.gz`;
  if (token) {
    const warning = optionalString(input.sourceWarning, "source warning", 500);
    const revision = await commitGuideRevision(env, ownerId, playlistId, token, publicUrl, name, sourceUrl, guide, warning);
    await invalidateManagedGuideCache(origin, playlistId);
    return json({ guide: revision, url: publicUrl });
  }
  const objectKey = managedGuideObjectKey(playlistId);
  await env.EPG_BUCKET.put(objectKey, guide.xml, {
    httpMetadata: { contentType: "application/xml; charset=utf-8" }
  });
  const publishedAt = new Date().toISOString();
  let rows: Record<string, unknown>[];
  try {
    rows = await supabaseJson(env, "/rest/v1/epg_guides?on_conflict=playlist_id&select=id,name,source_url,channel_count,programme_count,updated_at", {
      method: "POST",
      headers: { prefer: "resolution=merge-duplicates,return=representation" },
      body: JSON.stringify({
        owner_id: ownerId, playlist_id: playlistId, name, source_url: sourceUrl,
        xml_content: null, object_key: objectKey,
        channel_count: guide.channelCount, programme_count: guide.programmeCount,
        updated_at: publishedAt, refresh_started_at: null, refresh_error: null
      })
    }) as Record<string, unknown>[];
  } catch (error) {
    const detail = error instanceof Error ? error.message : String(error);
    throw new Error(`EPG publish failed: ${detail}`);
  }
  await supabaseJson(env, `/rest/v1/playlists?id=eq.${encodeURIComponent(playlistId)}&owner_id=eq.${ownerId}`, {
    method: "PATCH", body: JSON.stringify({ epg_url: publicUrl, is_published: true, updated_at: publishedAt })
  });
  await invalidateManagedGuideCache(origin, playlistId);
  return json({ guide: rows[0], url: publicUrl });
}

async function fetchGuidePreview(request: Request, env: Env): Promise<Response> {
  const user = await adminUser(request, env);
  const reqUrl = new URL(request.url);
  const rawUrl = reqUrl.searchParams.get("url");
  const urls = parseEpgSourceUrls(rawUrl);
  if (!urls.length) throw new Error("Invalid EPG source URL");

  const playlistId = (reqUrl.searchParams.get("playlistId") || "").trim();
  if (playlistId && /^[0-9a-f-]{36}$/i.test(playlistId)) {
    const playlists = await supabaseJson(
      env,
      `/rest/v1/playlists?id=eq.${encodeURIComponent(playlistId)}&owner_id=eq.${encodeURIComponent(user.id)}&select=id,playlist_items(*)`
    ) as Record<string, unknown>[];
    const items = Array.isArray(playlists[0]?.playlist_items)
      ? (playlists[0].playlist_items as Record<string, unknown>[])
      : [];
    if (items.length > 0) {
      const filtered = await filterXmlTvForPlaylistItems(items, urls, Date.now());
      const sourceHosts = filtered.sourcesUsed.map((u) => {
        try { return new URL(u).hostname; } catch { return u; }
      });
      return new Response(filtered.xml, {
        headers: {
          "content-type": "application/xml; charset=utf-8",
          "cache-control": "no-store",
          "x-epg-filtered": "true",
          "x-epg-matched-items": String(filtered.matchedItemCount),
          "x-epg-total-items": String(filtered.totalItems),
          "x-epg-rewritten-count": String(filtered.rewrittenCount),
          "x-epg-channel-count": String(filtered.channelCount),
          "x-epg-programme-count": String(filtered.programmeCount),
          "x-epg-sources-used": sourceHosts.join(", "),
          "x-epg-failed-sources": filtered.failedSources.join("; ").slice(0, 400),
          "access-control-expose-headers": "X-EPG-Filtered, X-EPG-Matched-Items, X-EPG-Total-Items, X-EPG-Rewritten-Count, X-EPG-Channel-Count, X-EPG-Programme-Count, X-EPG-Sources-Used, X-EPG-Failed-Sources"
        }
      });
    }
  }

  const guide = await fetchAndMergeXmlTvSources(urls);
  return new Response(guide.xml, { headers: { "content-type": "application/xml; charset=utf-8", "cache-control": "no-store" } });
}

async function proxyRawEpgStream(request: Request, env: Env): Promise<Response> {
  await adminUser(request, env);
  const rawUrl = (new URL(request.url).searchParams.get("url") || "").trim();
  if (!isHttpsUrl(rawUrl)) return json({ error: "Invalid HTTPS EPG URL." }, 400);

  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(new Error("Connection timed out")), 10000);
  let upstream: Response;
  try {
    upstream = await fetch(rawUrl, {
      headers: {
        "user-agent": "GLZ-Hub-EPG/1.0",
        accept: "application/xml,text/xml,application/gzip,*/*"
      },
      signal: controller.signal
    });
  } catch (err) {
    clearTimeout(timer);
    const msg = err instanceof Error ? err.message : String(err);
    return json({ error: `Upstream EPG fetch failed: ${msg}` }, 502);
  }
  clearTimeout(timer);

  if (!upstream.ok || !upstream.body) {
    return json({ error: `Upstream EPG returned HTTP ${upstream.status}` }, 502);
  }

  const lastModified = upstream.headers.get("last-modified");
  if (isEpgHeaderStale(lastModified)) {
    try { await upstream.body.cancel(); } catch { /* ignore */ }
    return json({ error: `Upstream EPG source is stale (Last-Modified: ${lastModified})` }, 410);
  }

  const headers: Record<string, string> = {
    "content-type": "application/octet-stream",
    "cache-control": "no-store",
    "x-epg-proxied": "true",
    "access-control-expose-headers": "Last-Modified, Content-Length, X-EPG-Proxied"
  };
  if (lastModified) headers["last-modified"] = lastModified;
  const contentLength = upstream.headers.get("content-length");
  if (contentLength) headers["content-length"] = contentLength;

  // Zero-copy raw byte passthrough (~0.3ms Worker CPU, <1MB RAM even on 40MB+ .xml.gz files)
  return new Response(upstream.body, {
    status: 200,
    headers
  });
}

async function invalidateManagedGuideCache(origin: string, playlistId: string): Promise<void> {
  if (typeof caches === "undefined" || !caches?.default) return;
  await Promise.all([
    caches.default.delete(`${origin}/api/v1/guides/${playlistId}.xml`),
    caches.default.delete(`${origin}/api/v1/guides/${playlistId}.xml.gz`)
  ]);
}

// ── Big Source Channel Pool & Streaming Auto-Filtered EPG Engine ─────────────

interface ChannelPoolSource {
  id: string;
  name: string;
  m3uUrl: string;
  epgUrls: string[];
  enabled: boolean;
}

interface PoolChannelEntry {
  id: string;
  sourceId: string;
  sourceName: string;
  title: string;
  mediaUrl: string;
  group: string;
  tvgId: string;
  tvgLogo: string;
  tvgChno: string;
}

const DEFAULT_CHANNEL_POOL_SOURCES: ChannelPoolSource[] = [
  {
    id: "starlite-big-source",
    name: "Starlite Big Source",
    m3uUrl: "https://starlite.best/api/list/mygbb8/167848/m3u8/livetv",
    epgUrls: [
      GLZ_MASTER_EPG_URL,
      "https://epgshare01.online/epgshare01/epg_ripper_US2.xml.gz",
      "https://storage.cablerebel.com/eee/files/utc.xml.gz"
    ],
    enabled: true
  }
];

function channelPoolSettingsKey(ownerId: string): string {
  return `channel_pool_sources:${ownerId}`;
}

function poolCatalogObjectKey(ownerId: string, sourceId: string): string {
  const safeSource = sourceId.replace(/[^a-z0-9_-]/gi, "_").slice(0, 64) || "source";
  return `pool/${ownerId}/${safeSource}.json`;
}

function normalizePoolSources(raw: unknown): ChannelPoolSource[] {
  if (!Array.isArray(raw)) return DEFAULT_CHANNEL_POOL_SOURCES.map((s) => ({ ...s, epgUrls: [...s.epgUrls] }));
  const seen = new Set<string>();
  const out: ChannelPoolSource[] = [];
  for (let i = 0; i < raw.length && out.length < 12; i++) {
    const entry = raw[i];
    if (!entry || typeof entry !== "object") continue;
    const obj = entry as Record<string, unknown>;
    const name = String(obj.name ?? "").trim().slice(0, 80);
    const m3uUrl = String(obj.m3uUrl ?? obj.m3u_url ?? "").trim().slice(0, 2048);
    if (!name || !isHttpsUrl(m3uUrl)) continue;
    const rawId = String(obj.id ?? "").trim().replace(/[^a-z0-9_-]/gi, "-").toLowerCase().slice(0, 48);
    const id = rawId && !seen.has(rawId) ? rawId : `source-${i + 1}-${Date.now().toString(36)}`;
    seen.add(id);
    const rawEpg = Array.isArray(obj.epgUrls)
      ? obj.epgUrls
      : typeof obj.epgUrls === "string"
        ? obj.epgUrls.split(/[\r\n,]+/)
        : Array.isArray(obj.epg_urls)
          ? obj.epg_urls
          : [];
    const epgUrls = [...new Set(
      rawEpg.map((u) => String(u ?? "").trim()).filter((u) => isHttpsUrl(u))
    )].slice(0, 6);
    out.push({
      id,
      name,
      m3uUrl,
      epgUrls,
      enabled: obj.enabled !== false
    });
  }
  return out;
}

async function getOwnerPoolSources(env: Env, ownerId: string): Promise<ChannelPoolSource[]> {
  try {
    const rows = await supabaseJson(
      env,
      `/rest/v1/hub_settings?key=eq.${encodeURIComponent(channelPoolSettingsKey(ownerId))}&select=value&limit=1`
    ) as Record<string, unknown>[];
    if (rows[0]?.value && typeof rows[0].value === "object") {
      const val = rows[0].value as Record<string, unknown>;
      if (Array.isArray(val.sources)) {
        return normalizePoolSources(val.sources);
      }
    }
  } catch {
    // Fall back to default pre-seeded Big Source
  }
  return DEFAULT_CHANNEL_POOL_SOURCES.map((s) => ({ ...s, epgUrls: [...s.epgUrls] }));
}

async function saveOwnerPoolSources(env: Env, ownerId: string, sources: ChannelPoolSource[]): Promise<ChannelPoolSource[]> {
  const normalized = normalizePoolSources(sources);
  await supabaseJson(env, "/rest/v1/hub_settings?on_conflict=key&select=key,value", {
    method: "POST",
    headers: { prefer: "resolution=merge-duplicates,return=representation" },
    body: JSON.stringify({
      key: channelPoolSettingsKey(ownerId),
      value: { sources: normalized },
      updated_at: new Date().toISOString()
    })
  });
  return normalized;
}

function parseBigSourceM3u(m3uText: string, source: ChannelPoolSource): PoolChannelEntry[] {
  const lines = m3uText.split(/\r?\n/);
  const items: PoolChannelEntry[] = [];
  let pendingInfo: string | null = null;
  const seenUrls = new Set<string>();

  const readAttr = (info: string, name: string): string => {
    const match = info.match(new RegExp(`${name}="([^"]*)"`, "i"));
    return match ? match[1].trim() : "";
  };

  for (let i = 0; i < lines.length; i++) {
    const line = lines[i].trim();
    if (!line) continue;
    if (line.startsWith("#EXTINF:")) {
      pendingInfo = line;
      continue;
    }
    if (line.startsWith("#")) continue;
    if (!pendingInfo) continue;

    if (/^https?:\/\//i.test(line)) {
      const urlKey = line.toLowerCase();
      if (!seenUrls.has(urlKey)) {
        seenUrls.add(urlKey);
        const commaIdx = pendingInfo.lastIndexOf(",");
        const rawTitle = commaIdx >= 0 ? pendingInfo.slice(commaIdx + 1).trim() : "";
        const tvgId = readAttr(pendingInfo, "tvg-id");
        const tvgName = readAttr(pendingInfo, "tvg-name");
        const tvgLogo = readAttr(pendingInfo, "tvg-logo");
        const tvgChno = readAttr(pendingInfo, "tvg-chno");
        const group = readAttr(pendingInfo, "group-title") || "General";
        const title = (rawTitle || tvgName || tvgId || `Channel ${items.length + 1}`).slice(0, 120);
        items.push({
          id: `${source.id}:${items.length + 1}`,
          sourceId: source.id,
          sourceName: source.name,
          title,
          mediaUrl: line,
          group: group.slice(0, 100),
          tvgId: tvgId.slice(0, 120),
          tvgLogo: isHttpsUrl(tvgLogo) ? tvgLogo.slice(0, 1024) : "",
          tvgChno: tvgChno.slice(0, 20)
        });
      }
    }
    pendingInfo = null;
  }
  return items;
}

const POOL_CACHE_TTL_MS = 6 * 60 * 60_000;

async function loadPoolCatalogForSource(
  env: Env,
  ownerId: string,
  source: ChannelPoolSource,
  forceRefresh = false
): Promise<{ channels: PoolChannelEntry[]; fetchedAt: string; fromCache: boolean }> {
  const objectKey = poolCatalogObjectKey(ownerId, source.id);

  if (!forceRefresh && env.EPG_BUCKET) {
    try {
      const cachedObj = await env.EPG_BUCKET.get(objectKey);
      if (cachedObj) {
        const parsed = await cachedObj.json() as { m3uUrl?: string; fetchedAt?: string; channels?: PoolChannelEntry[] };
        const ageMs = parsed?.fetchedAt ? Date.now() - new Date(parsed.fetchedAt).getTime() : Infinity;
        if (parsed?.m3uUrl === source.m3uUrl && Array.isArray(parsed.channels) && ageMs < POOL_CACHE_TTL_MS) {
          return { channels: parsed.channels, fetchedAt: parsed.fetchedAt || new Date().toISOString(), fromCache: true };
        }
      }
    } catch {
      // Cache miss or corrupt cache — fetch fresh
    }
  }

  const response = await fetch(source.m3uUrl, {
    headers: {
      "user-agent": "GLZ-Hub-Pool/1.0",
      accept: "audio/x-mpegurl, application/vnd.apple.mpegurl, text/plain, */*"
    },
    signal: AbortSignal.timeout(20000)
  });
  if (!response.ok) {
    throw new Error(`Pool source "${source.name}" returned HTTP ${response.status}`);
  }
  const m3uText = await response.text();
  const channels = parseBigSourceM3u(m3uText, source);
  const fetchedAt = new Date().toISOString();

  if (env.EPG_BUCKET) {
    await env.EPG_BUCKET.put(
      objectKey,
      JSON.stringify({ m3uUrl: source.m3uUrl, fetchedAt, channels }),
      { httpMetadata: { contentType: "application/json; charset=utf-8" } }
    ).catch(() => undefined);
  }
  return { channels, fetchedAt, fromCache: false };
}

const NON_CALLSIGN_TOKENS = new Set([
  "was", "way", "web", "wed", "who", "why", "win", "wit", "won", "wow", "wwe", "wcw", "wbo", "wbc", "wta",
  "key", "kid", "kin", "kit", "kfc", "kbc",
  "west", "wide", "wild", "will", "wind", "wine", "wing", "wire", "wise", "wish", "with", "wolf",
  "wood", "word", "work", "worm", "worn", "wrap", "wnba", "walt", "wetv",
  "kids", "keep", "kill", "kind", "king", "kiss", "knew", "knit", "knob", "knot", "know", "kpop", "kodi", "kick", "kite"
]);

const KNOWN_3_LETTER_CALLSIGNS = new Set([
  "wgn", "wor", "wls", "wbb", "kyw", "kgo", "ksl", "ktt", "kpt", "wtt", "wbt", "wsm", "wjr", "wwj",
  "wjw", "whk", "wgy", "wrc", "wgr", "wmr", "wky", "kfi", "knx", "kfw", "kmo", "krl", "koa", "kom",
  "kpo", "kpx", "kqv", "ksc", "ksd", "kst", "ktb", "ktw", "kvi", "kwk", "kwx", "kxa", "kxl"
]);

const CALLSIGN_SPINOFF_RE = /\b(america|deportes|espanol|español|latino|international|internacional|kids|movies|comedy|drama|plus|extra|classic|signature|zone|hits|family)\b/i;

const EPG_FEED_NOISE_TOKENS = new Set([
  "east", "eastern", "west", "western", "pacific", "central", "mountain", "atlantic",
  "hd", "fhd", "uhd", "4k", "sd", "hevc", "h265", "h264", "60fps", "50fps", "30fps", "raw", "vip",
  "x2", "x3", "x4", "hd2", "sd2", "fhd2", "1080p", "720p", "480p",
  "feed", "feeds", "satellite", "cable", "television", "broadcasting", "national", "stream",
  "live", "backup", "alt", "alternate", "primary", "main"
]);

const EPG_COUNTRY_TOKENS = new Set([
  "us", "usa", "uk", "ca", "pr", "mx", "es", "au", "nz", "de", "fr", "it", "latam"
]);

const CALLSIGN_RE = /(?:^|[^a-z0-9])([wk][a-z]{2,3})(?:-(dt|tv|cd|lp|ld|ca|d)(\d)?|\.?(\d))?(?=$|[^a-z0-9])/gi;
const NON_ASCII_RE = /[^\x00-\x7f]/;

function fastExtractAttr(str: string, from: number, to: number, attrName: string): string {
  const dq = `${attrName}="`;
  const sq = `${attrName}='`;
  let searchFrom = from;
  while (searchFrom < to) {
    let idx = str.indexOf(dq, searchFrom);
    let quote = '"';
    if (idx === -1 || idx >= to) {
      idx = str.indexOf(sq, searchFrom);
      quote = "'";
    }
    if (idx === -1 || idx >= to) return "";
    // Ensure word boundary before attribute name (whitespace or '<')
    if (idx > from && str.charCodeAt(idx - 1) > 32) {
      searchFrom = idx + attrName.length + 2;
      continue;
    }
    const valStart = idx + attrName.length + 2;
    const valEnd = str.indexOf(quote, valStart);
    if (valEnd === -1 || valEnd > to) return "";
    return str.slice(valStart, valEnd).trim();
  }
  return "";
}

function fastExtractDisplayNames(block: string): string[] {
  const out: string[] = [];
  let pos = 0;
  const len = block.length;
  while (pos < len) {
    const start = block.indexOf("<display-name", pos);
    if (start === -1) break;
    const openEnd = block.indexOf(">", start + 13);
    if (openEnd === -1) break;
    const close = block.indexOf("</display-name>", openEnd + 1);
    if (close === -1) break;
    const txt = block.slice(openEnd + 1, close).trim();
    if (txt) out.push(txt);
    pos = close + 15;
  }
  return out;
}

function extractBroadcastCallsigns(raw: string): string[] {
  const text = String(raw || "").trim();
  if (!text) return [];
  const hasSpinoff = CALLSIGN_SPINOFF_RE.test(text);
  const found = new Set<string>();
  CALLSIGN_RE.lastIndex = 0;
  let m: RegExpExecArray | null;
  while ((m = CALLSIGN_RE.exec(text)) !== null) {
    const base = m[1].toLowerCase();
    const broadcastSuffix = m[2] || "";
    const sub = m[3] || m[4] || "";
    if (NON_CALLSIGN_TOKENS.has(base)) continue;
    if (hasSpinoff && !broadcastSuffix) continue;
    if (base.length === 3 && !broadcastSuffix && !KNOWN_3_LETTER_CALLSIGNS.has(base)) continue;
    if (sub && sub !== "1") {
      found.add(`${base}${sub}`);
    } else {
      found.add(base);
      if (sub === "1") found.add(`${base}1`);
    }
  }
  return [...found];
}

function canonicalShortEpgKeys(raw: string): { strict: string; relaxed: string } {
  let text = String(raw || "").trim();
  if (!text) return { strict: "", relaxed: "" };
  if (NON_ASCII_RE.test(text)) {
    text = text.normalize("NFD").replace(/[\u0300-\u036f]/g, "");
  }
  text = text
    .replace(/&amp;/gi, "&")
    .replace(/^(?:ch\.?\s*)?\d+\s*[·.\-:|\s]\s*/i, "")
    .replace(/^(?:us|usa|uk|ca|pr|mx|es|latam)\s*[:|\-]\s*/i, "")
    .replace(/\.(?:us|usa|uk|ca|pr|mx|es|au|nz|de|fr|it|latam)(?:_?[a-z0-9]+)?$/i, "")
    .replace(/\b([a-z])\s*&\s*([a-z])\b/gi, "$1$2")
    .replace(/([a-z])([A-Z])/g, "$1 $2")
    .replace(/([A-Z]+)([A-Z][a-z])/g, "$1 $2");

  const rawTokens = text
    .toLowerCase()
    .split(/[^a-z0-9]+/)
    .filter(Boolean);
  if (!rawTokens.length) return { strict: "", relaxed: "" };

  const kept: string[] = [];
  for (let i = 0; i < rawTokens.length; i++) {
    const tok = rawTokens[i];
    if (EPG_FEED_NOISE_TOKENS.has(tok)) continue;
    if (i > 0 && EPG_COUNTRY_TOKENS.has(tok)) continue;
    if (i === 0 && EPG_COUNTRY_TOKENS.has(tok) && rawTokens.length > 1 && tok !== "usa") continue;
    kept.push(tok);
  }
  const core = kept.length ? kept : rawTokens;
  const strict = core.join("");

  let relaxedTokens = core;
  if (relaxedTokens.length > 1 && /^(?:channel|network|tv)$/.test(relaxedTokens[relaxedTokens.length - 1])) {
    const candidate = relaxedTokens.slice(0, -1).join("");
    if (candidate.length >= 3) {
      relaxedTokens = relaxedTokens.slice(0, -1);
    }
  }
  const relaxed = relaxedTokens.join("");
  return { strict, relaxed };
}

const EPG_FOREIGN_COUNTRY_CODES = new Set([
  "de", "fr", "it", "nl", "pl", "pt", "br", "tr", "ru", "se", "no", "dk", "fi",
  "at", "ch", "be", "gr", "cz", "hu", "ro", "bg", "hr", "rs", "sk", "si", "ua",
  "il", "ae", "sa", "eg", "jp", "kr", "cn", "in", "za", "au", "nz", "uk", "gb", "ie"
]);

const EPG_AMERICAS_SPANISH_CODES = new Set([
  "mx", "es", "ar", "cl", "co", "pe", "ve", "do", "gt", "hn", "sv", "ni", "cr", "pa", "ec", "bo", "py", "uy", "latam"
]);

const EPG_FOREIGN_LANGS = new Set([
  "de", "fr", "it", "nl", "pl", "pt", "tr", "ru", "sv", "no", "da", "fi",
  "el", "cs", "hu", "ro", "bg", "hr", "sr", "sk", "sl", "uk", "he", "ar", "ja", "ko", "zh"
]);

const EPG_TRAILING_COUNTRY_RE = /\.([a-z]{2}|usa|latam)(?:_?[a-z0-9]+)?$/i;
const EPG_LEADING_COUNTRY_RE = /^([a-z]{2}|usa|latam)\s*[:|\-]/i;

function normalizeCountryCode(raw: string): string {
  const c = String(raw || "").trim().toLowerCase();
  if (c === "usa") return "us";
  if (c === "gb") return "uk";
  if (c === "sv") return "se";
  if (c === "da") return "dk";
  if (c === "el") return "gr";
  if (c === "cs") return "cz";
  if (c === "sr") return "rs";
  if (c === "sl") return "si";
  if (c === "he") return "il";
  if (c === "ja") return "jp";
  if (c === "ko") return "kr";
  if (c === "zh") return "cn";
  return c;
}

function extractEpgCountryCode(epgId: string, block = ""): string {
  const trimmed = String(epgId || "").trim();
  if (trimmed) {
    const tail = trimmed.match(EPG_TRAILING_COUNTRY_RE);
    if (tail) {
      const code = normalizeCountryCode(tail[1]);
      if (code === "us" || code === "pr" || code === "ca" || EPG_FOREIGN_COUNTRY_CODES.has(code) || EPG_AMERICAS_SPANISH_CODES.has(code)) {
        return code;
      }
    }
    const lead = trimmed.match(EPG_LEADING_COUNTRY_RE);
    if (lead) {
      const code = normalizeCountryCode(lead[1]);
      if (code === "us" || code === "pr" || code === "ca" || EPG_FOREIGN_COUNTRY_CODES.has(code) || EPG_AMERICAS_SPANISH_CODES.has(code)) {
        return code;
      }
    }
  }
  if (block) {
    const dnPos = block.indexOf("<display-name");
    if (dnPos !== -1) {
      const dnEnd = block.indexOf(">", dnPos + 13);
      if (dnEnd !== -1) {
        const lang = fastExtractAttr(block, dnPos + 13, dnEnd, "lang").toLowerCase().slice(0, 2);
        if (lang && EPG_FOREIGN_LANGS.has(lang)) {
          return normalizeCountryCode(lang);
        }
      }
    }
  }
  return "";
}

function isEpgCountryAllowedForTarget(
  epgCountry: string,
  target: PlaylistMatchTarget,
  tier: number
): boolean {
  if (tier >= 5 || !epgCountry) return true;
  if (target.explicitCountry) {
    if (epgCountry === target.explicitCountry) return true;
    if ((target.explicitCountry === "us" || target.explicitCountry === "pr") && (epgCountry === "us" || epgCountry === "pr")) {
      return true;
    }
    if (EPG_FOREIGN_COUNTRY_CODES.has(epgCountry)) return false;
    if (EPG_AMERICAS_SPANISH_CODES.has(epgCountry) && !target.allowLatino && !target.allowInternational) return false;
    return true;
  }
  if (EPG_FOREIGN_COUNTRY_CODES.has(epgCountry)) {
    return target.allowInternational;
  }
  if (EPG_AMERICAS_SPANISH_CODES.has(epgCountry)) {
    return target.allowLatino || target.allowInternational;
  }
  return true;
}

function scoreEpgFeedPreference(
  epgId: string,
  displayNames: string[],
  target: PlaylistMatchTarget,
  epgCountry: string
): number {
  const combined = `${epgId} ${displayNames.join(" ")}`.toLowerCase();
  let score = 0;
  if (target.explicitCountry && epgCountry === target.explicitCountry) {
    score += 300;
  } else if (epgCountry === "us" || epgCountry === "pr") {
    score += 250;
  } else if (EPG_FOREIGN_COUNTRY_CODES.has(epgCountry)) {
    score -= 250;
  } else if (EPG_AMERICAS_SPANISH_CODES.has(epgCountry) && !target.allowLatino) {
    score -= 180;
  }
  const isWest = /\b(west|western|pacific)\b/.test(combined);
  const isEast = /\b(east|eastern)\b/.test(combined);
  if (target.prefersWest) {
    if (isWest) score += 16;
    if (isEast) score -= 10;
  } else {
    if (isEast) score += 10;
    if (isWest) score -= 16;
  }
  if (/\b(alternate|alt|backup|overflow)\b/.test(combined)) score -= 12;
  if (/\b(hd|fhd)\b/.test(combined)) score += 4;
  return score;
}

const XML_ATTR_RE_CACHE = new Map<string, RegExp>();

function rewriteXmlTagAttr(block: string, attrName: string, newValue: string): string {
  const openEnd = block.indexOf(">");
  if (openEnd === -1) return block;
  const openTag = block.slice(0, openEnd + 1);
  const rest = block.slice(openEnd + 1);
  const safeVal = escapeXml(newValue);
  let re = XML_ATTR_RE_CACHE.get(attrName);
  if (!re) {
    re = new RegExp(`(\\b${attrName}\\s*=\\s*)(?:"[^"]*"|'[^']*')`, "i");
    XML_ATTR_RE_CACHE.set(attrName, re);
  }
  const updatedOpen = re.test(openTag)
    ? openTag.replace(re, `$1"${safeVal}"`)
    : openTag.replace(/(\s*\/?>)$/, ` ${attrName}="${safeVal}"$1`);
  return updatedOpen + rest;
}

function extractStarliteUrlTvgId(mediaUrl: string): string {
  const m = String(mediaUrl || "").match(/\/livetv\.epg\/([^/?#]+?)\.(?:m3u8|ts)(?:[?#]|$)/i);
  return m ? decodeURIComponent(m[1]).trim() : "";
}

interface PlaylistMatchTarget {
  itemId: string;
  item: Record<string, unknown>;
  existingTvgId: string;
  prefersWest: boolean;
  explicitCountry: string;
  allowLatino: boolean;
  allowInternational: boolean;
}

interface PlaylistMatchIndex {
  targets: PlaylistMatchTarget[];
  targetByItemId: Map<string, PlaylistMatchTarget>;
  byExactId: Map<string, PlaylistMatchTarget[]>;
  byStrictId: Map<string, PlaylistMatchTarget[]>;
  byCallsign: Map<string, PlaylistMatchTarget[]>;
  byRelaxedId: Map<string, PlaylistMatchTarget[]>;
  byTitleStrict: Map<string, PlaylistMatchTarget[]>;
  byTitleRelaxed: Map<string, PlaylistMatchTarget[]>;
}

function buildPlaylistMatchIndex(items: Record<string, unknown>[]): PlaylistMatchIndex {
  const targets: PlaylistMatchTarget[] = [];
  const targetByItemId = new Map<string, PlaylistMatchTarget>();
  const byExactId = new Map<string, PlaylistMatchTarget[]>();
  const byStrictId = new Map<string, PlaylistMatchTarget[]>();
  const byCallsign = new Map<string, PlaylistMatchTarget[]>();
  const byRelaxedId = new Map<string, PlaylistMatchTarget[]>();
  const byTitleStrict = new Map<string, PlaylistMatchTarget[]>();
  const byTitleRelaxed = new Map<string, PlaylistMatchTarget[]>();

  const add = (map: Map<string, PlaylistMatchTarget[]>, key: string, target: PlaylistMatchTarget) => {
    if (!key || key.length < 2) return;
    const list = map.get(key);
    if (!list) {
      map.set(key, [target]);
    } else if (!list.includes(target)) {
      list.push(target);
    }
  };

  for (let i = 0; i < items.length; i++) {
    const item = items[i];
    const itemId = String(item.id || `item-${i}`);
    const meta = (item.metadata && typeof item.metadata === "object") ? (item.metadata as Record<string, unknown>) : {};
    if (meta.radio === true) continue;
    const existingTvgId = String(meta.tvg_id || meta.tvgId || "").trim();
    const callsignMeta = String(meta.callsign || "").trim();
    const title = String(item.title || "").trim();
    const group = String(meta.group || "").trim();
    const urlHintId = !existingTvgId ? extractStarliteUrlTvgId(String(item.media_url || "")) : "";
    const effectiveId = existingTvgId || urlHintId;
    const combinedHint = `${effectiveId} ${title} ${group}`;
    const prefersWest = /\b(west|western|pacific)\b/i.test(`${effectiveId} ${title}`);
    const explicitCountry = extractEpgCountryCode(effectiveId) || extractEpgCountryCode(title);
    const allowLatino = EPG_AMERICAS_SPANISH_CODES.has(explicitCountry) ||
      explicitCountry === "pr" ||
      /\b(latino|spanish|espanol|español|mexico|puerto\s*rico|deportes|univision|telemundo|unimas|galavision|caracol|rcn|azteca|televisa|pasiones|estrella|wapa|teleonce)\b/i.test(combinedHint);
    const allowInternational = EPG_FOREIGN_COUNTRY_CODES.has(explicitCountry) ||
      /\b(international|internacional|europe|uk|british|bbc|rai|tve|france|germany|deutsch|italia|arabic|asian|india|korea|japan)\b/i.test(combinedHint);

    const target: PlaylistMatchTarget = {
      itemId,
      item,
      existingTvgId,
      prefersWest,
      explicitCountry,
      allowLatino,
      allowInternational
    };
    targets.push(target);
    targetByItemId.set(itemId, target);

    if (effectiveId) {
      add(byExactId, effectiveId.toLowerCase(), target);
      const idKeys = canonicalShortEpgKeys(effectiveId);
      add(byStrictId, idKeys.strict, target);
      add(byRelaxedId, idKeys.relaxed, target);
      for (const cs of extractBroadcastCallsigns(effectiveId)) {
        add(byCallsign, cs, target);
      }
    }
    if (callsignMeta) {
      for (const cs of extractBroadcastCallsigns(callsignMeta)) {
        add(byCallsign, cs, target);
      }
    }
    if (title) {
      const titleKeys = canonicalShortEpgKeys(title);
      add(byTitleStrict, titleKeys.strict, target);
      add(byTitleRelaxed, titleKeys.relaxed, target);
      for (const cs of extractBroadcastCallsigns(title)) {
        add(byCallsign, cs, target);
      }
    }
  }

  return { targets, targetByItemId, byExactId, byStrictId, byCallsign, byRelaxedId, byTitleStrict, byTitleRelaxed };
}

function parseXmltvStampMs(raw: string): number {
  const m = String(raw || "").trim().match(/^(\d{4})(\d{2})(\d{2})(\d{2})(\d{2})(\d{2})(?:\s*([+-])(\d{2})(\d{2}))?/);
  if (!m) return 0;
  const baseUtc = Date.UTC(
    Number(m[1]),
    Number(m[2]) - 1,
    Number(m[3]),
    Number(m[4]),
    Number(m[5]),
    Number(m[6])
  );
  if (!m[7]) return baseUtc;
  const sign = m[7] === "-" ? -1 : 1;
  const offsetMs = (Number(m[8]) * 60 + Number(m[9])) * 60_000;
  return baseUtc - sign * offsetMs;
}

const WORKER_MAX_COMPRESSED_EPG_BYTES = 20 * 1024 * 1024;

async function openXmlTvTextStream(
  url: string,
  connectTimeoutMs = 9000,
  readTimeoutMs = 45000,
  maxCompressedBytes = WORKER_MAX_COMPRESSED_EPG_BYTES
): Promise<ReadableStream<string>> {
  const controller = new AbortController();
  const connectTimer = setTimeout(() => controller.abort(new Error("Connection timed out")), connectTimeoutMs);
  let response: Response;
  try {
    response = await fetch(url, {
      headers: {
        "user-agent": "GLZ-Hub-EPG/1.0",
        accept: "application/xml,text/xml,application/gzip,*/*"
      },
      signal: controller.signal
    });
  } finally {
    clearTimeout(connectTimer);
  }
  if (!response.ok) throw new Error(`HTTP ${response.status}`);
  if (!response.body) throw new Error("Empty response body");

  const lastModified = response.headers.get("last-modified");
  if (isEpgHeaderStale(lastModified)) {
    try { await response.body.cancel(); } catch { /* ignore */ }
    throw new Error(`Stale EPG source (Last-Modified: ${lastModified})`);
  }

  const contentLength = Number(response.headers.get("content-length") || 0);
  if (maxCompressedBytes > 0 && Number.isFinite(contentLength) && contentLength > maxCompressedBytes) {
    try { await response.body.cancel(); } catch { /* ignore */ }
    const mb = (contentLength / (1024 * 1024)).toFixed(1);
    throw new Error(`Skipped ${mb} MB feed in Worker background mode (publish in browser to include)`);
  }

  const readTimer = setTimeout(() => controller.abort(new Error("Stream read timed out")), readTimeoutMs);
  const reader = response.body.getReader();
  let first: ReadableStreamReadResult<Uint8Array>;
  try {
    first = await reader.read();
  } catch (err) {
    clearTimeout(readTimer);
    reader.releaseLock();
    throw err;
  }
  if (first.done || !first.value) {
    clearTimeout(readTimer);
    reader.releaseLock();
    throw new Error("Empty EPG stream");
  }
  const firstChunk = first.value;
  const isGzipMagic = firstChunk.length >= 2 && firstChunk[0] === 0x1f && firstChunk[1] === 0x8b;

  const byteStream = new ReadableStream<Uint8Array>({
    start(ctrl) {
      ctrl.enqueue(firstChunk);
    },
    async pull(ctrl) {
      try {
        const next = await reader.read();
        if (next.done) {
          clearTimeout(readTimer);
          ctrl.close();
        } else if (next.value) {
          ctrl.enqueue(next.value);
        }
      } catch (err) {
        clearTimeout(readTimer);
        ctrl.error(err);
      }
    },
    cancel(reason) {
      clearTimeout(readTimer);
      return reader.cancel(reason);
    }
  });

  const plainBytes = isGzipMagic
    ? byteStream.pipeThrough(new DecompressionStream("gzip"))
    : byteStream;
  return plainBytes.pipeThrough(new TextDecoderStream("utf-8"));
}

interface MatchedItemEntry {
  itemId: string;
  tier: number;
  score: number;
  epgKey: string;
  epgRawId: string;
  targetCanonicalId: string;
  rewritten: boolean;
  channelBlock: string;
  programmes: string[];
}

async function streamFilterXmlTvFromUrl(
  url: string,
  index: PlaylistMatchIndex,
  completedItemIds: Set<string>,
  nowMs: number
): Promise<Map<string, MatchedItemEntry>> {
  const textStream = await openXmlTvTextStream(url, 9000, 45000);
  const reader = textStream.getReader();

  const candidatesByItem = new Map<string, Map<string, MatchedItemEntry>>();
  const epgKeyToItems = new Map<string, Set<string>>();
  const hasCallsigns = index.byCallsign.size > 0;

  const windowStart = nowMs - 3 * 3600_000;
  const windowEnd = nowMs + 48 * 3600_000;

  let buffer = "";

  const processChannelBlock = (block: string) => {
    const openEnd = block.indexOf(">");
    const epgRawId = fastExtractAttr(block, 0, openEnd === -1 ? block.length : openEnd, "id");
    const epgKey = epgRawId.toLowerCase();
    if (!epgKey) return;

    const displayNames = fastExtractDisplayNames(block);

    const candidates = new Map<PlaylistMatchTarget, number>();
    const offer = (list: PlaylistMatchTarget[] | undefined, tier: number) => {
      if (!list) return;
      for (const target of list) {
        if (completedItemIds.has(target.itemId)) continue;
        const prev = candidates.get(target) ?? 0;
        if (tier > prev) candidates.set(target, tier);
      }
    };

    // Tier 5: Exact tvg-id match
    offer(index.byExactId.get(epgKey), 5);

    // Tier 4: Canonical short ID match (e.g. ae.us.eastern.us <-> AE.us, Animal.Planet.HD.us2 <-> animal.planet.us.east.us)
    const epgIdKeys = canonicalShortEpgKeys(epgRawId);
    if (epgIdKeys.strict) {
      offer(index.byStrictId.get(epgIdKeys.strict), 4);
      offer(index.byTitleStrict.get(epgIdKeys.strict), 1);
    }

    // Tier 3: FCC Broadcast Callsign match (e.g. cbs.wtvr.richmond.va.us <-> WTVR-DT.us_locals1 <-> WTVR.us)
    if (hasCallsigns) {
      const callsigns = new Set<string>(extractBroadcastCallsigns(epgRawId));
      for (const dn of displayNames) {
        for (const cs of extractBroadcastCallsigns(dn)) callsigns.add(cs);
      }
      for (const cs of callsigns) {
        offer(index.byCallsign.get(cs), 3);
      }
    }

    // Tier 2: Relaxed short ID match (strips trailing channel/network/tv e.g. fox.news.channel.us <-> FoxNews.us)
    if (epgIdKeys.relaxed) {
      offer(index.byRelaxedId.get(epgIdKeys.relaxed), 2);
      offer(index.byTitleRelaxed.get(epgIdKeys.relaxed), 1);
    }

    // Tier 1: Display-name match
    for (const dn of displayNames) {
      const dnKeys = canonicalShortEpgKeys(dn);
      if (dnKeys.strict) {
        offer(index.byStrictId.get(dnKeys.strict), 2);
        offer(index.byTitleStrict.get(dnKeys.strict), 1);
      }
      if (dnKeys.relaxed) {
        offer(index.byRelaxedId.get(dnKeys.relaxed), 1);
        offer(index.byTitleRelaxed.get(dnKeys.relaxed), 1);
      }
    }

    if (!candidates.size) return;

    const epgCountry = extractEpgCountryCode(epgRawId, block);
    const trimmedBlock = block.trim();
    for (const [target, tier] of candidates.entries()) {
      if (!isEpgCountryAllowedForTarget(epgCountry, target, tier)) continue;
      const score = tier * 100 + scoreEpgFeedPreference(epgRawId, displayNames, target, epgCountry);
      let candMap = candidatesByItem.get(target.itemId);
      if (!candMap) {
        candMap = new Map<string, MatchedItemEntry>();
        candidatesByItem.set(target.itemId, candMap);
      }
      const existing = candMap.get(epgKey);
      if (existing && existing.score >= score) continue;
      // Keep top 5 candidates per item so a 0-programme stub channel never drops a live feed
      if (!existing && candMap.size >= 5) {
        let worstKey = "";
        let worstScore = Infinity;
        for (const [k, v] of candMap.entries()) {
          if (v.score < worstScore) {
            worstScore = v.score;
            worstKey = k;
          }
        }
        if (score <= worstScore) continue;
        candMap.delete(worstKey);
        epgKeyToItems.get(worstKey)?.delete(target.itemId);
      }
      const targetCanonicalId = target.existingTvgId || epgRawId;
      const rewritten = epgRawId !== targetCanonicalId;
      const channelBlock = rewritten
        ? rewriteXmlTagAttr(trimmedBlock, "id", targetCanonicalId)
        : trimmedBlock;
      candMap.set(epgKey, {
        itemId: target.itemId,
        tier,
        score,
        epgKey,
        epgRawId,
        targetCanonicalId,
        rewritten,
        channelBlock,
        programmes: existing ? existing.programmes : []
      });
      let set = epgKeyToItems.get(epgKey);
      if (!set) {
        set = new Set<string>();
        epgKeyToItems.set(epgKey, set);
      }
      set.add(target.itemId);
    }
  };

  // Per channel: what is on when, by start and title, to drop repeats and spot stacked schedules.
  const spansByEntry = new WeakMap<MatchedItemEntry, Map<string, { start: number; stop: number }>>();
  const processProgrammeBlock = (block: string, epgKey: string, progRawCh: string) => {
    const itemIds = epgKeyToItems.get(epgKey);
    if (!itemIds || !itemIds.size) return;
    const openEnd = block.indexOf(">");
    const limit = openEnd === -1 ? block.length : openEnd;
    const startMs = parseXmltvStampMs(fastExtractAttr(block, 0, limit, "start"));
    const stopMs = parseXmltvStampMs(fastExtractAttr(block, 0, limit, "stop"));
    if (stopMs > 0 && stopMs < windowStart) return;
    if (startMs > 0 && startMs > windowEnd) return;
    const trimmed = block.trim();
    for (const itemId of itemIds) {
      const entry = candidatesByItem.get(itemId)?.get(epgKey);
      if (!entry) continue;
      let spans = spansByEntry.get(entry);
      if (!spans) { spans = new Map(); spansByEntry.set(entry, spans); }
      if (startMs > 0) {
        const key = `${startMs}|${/<title[^>]*>([^<]*)/.exec(trimmed)?.[1] ?? ""}`;
        if (spans.has(key)) continue;
        spans.set(key, { start: startMs, stop: stopMs });
      }
      const outBlock = progRawCh !== entry.targetCanonicalId
        ? rewriteXmlTagAttr(trimmed, "channel", entry.targetCanonicalId)
        : trimmed;
      entry.programmes.push(outBlock);
    }
  };

  const drainBuffer = (isFinal: boolean) => {
    let pos = 0;
    const len = buffer.length;
    // Cache next tag indices across loop iterations to keep scanning strictly O(N)
    let nextChIdx = buffer.indexOf("<channel", 0);
    let nextPrIdx = buffer.indexOf("<programme", 0);

    while (pos < len) {
      if (nextChIdx !== -1 && nextChIdx < pos) nextChIdx = buffer.indexOf("<channel", pos);
      if (nextPrIdx !== -1 && nextPrIdx < pos) nextPrIdx = buffer.indexOf("<programme", pos);

      let startIdx = -1;
      let kind: "channel" | "programme" | null = null;
      if (nextChIdx !== -1 && (nextPrIdx === -1 || nextChIdx < nextPrIdx)) {
        startIdx = nextChIdx;
        kind = "channel";
      } else if (nextPrIdx !== -1) {
        startIdx = nextPrIdx;
        kind = "programme";
      }

      if (startIdx === -1) {
        if (!isFinal && len - pos > 32) {
          pos = len - 32;
        } else if (isFinal) {
          pos = len;
        }
        break;
      }

      pos = startIdx;

      if (kind === "channel") {
        const tagEnd = buffer.indexOf(">", pos);
        if (tagEnd === -1) break;
        if (buffer[tagEnd - 1] === "/") {
          processChannelBlock(buffer.slice(pos, tagEnd + 1));
          pos = tagEnd + 1;
          continue;
        }
        const closeIdx = buffer.indexOf("</channel>", tagEnd);
        if (closeIdx === -1) break;
        processChannelBlock(buffer.slice(pos, closeIdx + 10));
        pos = closeIdx + 10;
      } else {
        const tagEnd = buffer.indexOf(">", pos);
        if (tagEnd === -1) break;
        const closeIdx = buffer.indexOf("</programme>", tagEnd);
        if (closeIdx === -1) break;
        // Zero-slice, zero-RegExp fast skip for unmatched programmes
        if (epgKeyToItems.size > 0) {
          const progRawCh = fastExtractAttr(buffer, pos + 10, tagEnd, "channel");
          if (progRawCh) {
            const progKey = progRawCh.toLowerCase();
            if (epgKeyToItems.has(progKey)) {
              processProgrammeBlock(buffer.slice(pos, closeIdx + 12), progKey, progRawCh);
            }
          }
        }
        pos = closeIdx + 12;
      }
    }
    if (pos > 0) {
      buffer = pos >= len ? "" : buffer.slice(pos);
    }
  };

  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      if (value) {
        buffer += value;
        drainBuffer(false);
      }
    }
    drainBuffer(true);
  } finally {
    reader.releaseLock();
  }

  // Pick the highest-scoring candidate that ACTUALLY has programmes (never let an empty stub win!)
  const bestByItem = new Map<string, MatchedItemEntry>();
  for (const [itemId, candMap] of candidatesByItem.entries()) {
    let winner: MatchedItemEntry | null = null;
    for (const cand of candMap.values()) {
      if (isStackedSchedule([...(spansByEntry.get(cand)?.values() ?? [])])) cand.programmes = [];
      if (!winner) {
        winner = cand;
        continue;
      }
      const winnerHasProgs = winner.programmes.length > 0;
      const candHasProgs = cand.programmes.length > 0;
      if (candHasProgs && !winnerHasProgs) {
        winner = cand;
      } else if (candHasProgs === winnerHasProgs && cand.score > winner.score) {
        winner = cand;
      }
    }
    if (winner) bestByItem.set(itemId, winner);
  }

  return bestByItem;
}

async function filterXmlTvForPlaylistItems(
  items: Record<string, unknown>[],
  epgUrls: string[],
  nowMs = Date.now()
): Promise<{
  xml: string;
  channelCount: number;
  programmeCount: number;
  matchedItemCount: number;
  totalItems: number;
  rewrittenCount: number;
  autoMatchedItems: Map<string, string>;
  sourcesUsed: string[];
  failedSources: string[];
}> {
  const index = buildPlaylistMatchIndex(items);
  const finalByItem = new Map<string, MatchedItemEntry>();
  const completedItemIds = new Set<string>();
  const sourcesUsed: string[] = [];
  const failedSources: string[] = [];

  const orderedUrls = orderEpgSourceUrlsForWorker(epgUrls);
  let masterRead = false;
  for (const url of orderedUrls) {
    if (masterRead && isInMasterEpg(url)) continue;
    if (completedItemIds.size >= index.targets.length && index.targets.length > 0) {
      break;
    }
    try {
      const sourceMatches = await streamFilterXmlTvFromUrl(url, index, completedItemIds, nowMs);
      sourcesUsed.push(url);
      if (url === GLZ_MASTER_EPG_URL) masterRead = [...sourceMatches.values()].some((entry) => entry.programmes.length > 0);
      for (const [itemId, entry] of sourceMatches.entries()) {
        const prev = finalByItem.get(itemId);
        const shouldReplace =
          !prev ||
          (prev.programmes.length === 0 && entry.programmes.length > 0) ||
          (entry.programmes.length > 0 && entry.tier > prev.tier);
        if (shouldReplace) {
          finalByItem.set(itemId, entry);
        }
        const active = finalByItem.get(itemId);
        if (active && active.programmes.length > 0 && active.tier >= 3) {
          completedItemIds.add(itemId);
        }
      }
    } catch (err) {
      const msg = err instanceof Error ? err.message : String(err);
      let label = url.slice(0, 60);
      try { label = new URL(url).hostname; } catch { /* ignore */ }
      failedSources.push(`${label} (${msg})`);
    }
  }

  if (!sourcesUsed.length) {
    throw new GuideWriteError(`Could not fetch any EPG source (${failedSources.join("; ")}). The published guide was preserved.`, 502);
  }

  // Emit deduplicated canonical <channel> and <programme> blocks keyed by targetCanonicalId
  const emittedChannels = new Map<string, string>();
  const emittedProgrammes: string[] = [];
  const autoMatchedItems = new Map<string, string>();
  let rewrittenCount = 0;

  for (const target of index.targets) {
    const entry = finalByItem.get(target.itemId);
    if (!entry) continue;
    if (entry.rewritten) rewrittenCount++;
    if (!target.existingTvgId && entry.epgRawId) {
      autoMatchedItems.set(target.itemId, entry.epgRawId);
    }
    const canonKey = entry.targetCanonicalId.toLowerCase();
    if (!emittedChannels.has(canonKey)) {
      emittedChannels.set(canonKey, entry.channelBlock);
      for (const prog of entry.programmes) emittedProgrammes.push(prog);
    }
  }

  const allChannelBlocks = [...emittedChannels.values()];
  const xml = `<?xml version="1.0" encoding="UTF-8"?>\n<tv generator-info-name="GLZ Hub Smart Filtered EPG">\n${allChannelBlocks.join("\n")}\n${emittedProgrammes.join("\n")}\n</tv>\n`;

  return {
    xml,
    channelCount: allChannelBlocks.length,
    programmeCount: emittedProgrammes.length,
    matchedItemCount: finalByItem.size,
    totalItems: index.targets.length,
    rewrittenCount,
    autoMatchedItems,
    sourcesUsed,
    failedSources
  };
}

async function rebuildFilteredPlaylistGuide(
  env: Env,
  ownerId: string,
  playlistId: string,
  origin: string,
  extraEpgUrls: string[] = [],
  options: { useOnlyProvidedUrls?: boolean; customName?: string; isBackgroundRebuild?: boolean; token?: string } = {}
): Promise<{
  guide: Record<string, unknown>;
  channelCount: number;
  programmeCount: number;
  matchedItemCount: number;
  totalItems: number;
  autoMatchedTvgIds: number;
  rewrittenCount: number;
  sourcesUsed: string[];
  failedSources: string[];
  url: string;
}> {
  if (guideWriteEnabled(env) && !options.token) {
    return withGuideWrite(env, ownerId, playlistId, (token) =>
      rebuildFilteredPlaylistGuide(env, ownerId, playlistId, origin, extraEpgUrls, { ...options, token }));
  }
  const [playlists, existingGuides, poolSources, ownerGuides] = await Promise.all([
    supabaseJson(
      env,
      `/rest/v1/playlists?id=eq.${encodeURIComponent(playlistId)}&owner_id=eq.${encodeURIComponent(ownerId)}&select=id,title,epg_url,playlist_items(*)`
    ) as Promise<Record<string, unknown>[]>,
    supabaseJson(
      env,
      `/rest/v1/epg_guides?playlist_id=eq.${encodeURIComponent(playlistId)}&owner_id=eq.${encodeURIComponent(ownerId)}&select=id,source_url,programme_count,updated_at`
    ).catch(() => []) as Promise<Record<string, unknown>[]>,
    options.useOnlyProvidedUrls ? Promise.resolve([] as ChannelPoolSource[]) : getOwnerPoolSources(env, ownerId),
    // Every playlist's saved EPG sources are unioned into every rebuild, so a source
    // entered on any one playlist is available to all of the owner's playlists.
    options.useOnlyProvidedUrls
      ? Promise.resolve([] as Record<string, unknown>[])
      : supabaseJson(
          env,
          `/rest/v1/epg_guides?owner_id=eq.${encodeURIComponent(ownerId)}&select=playlist_id,source_url`
        ).catch(() => []) as Promise<Record<string, unknown>[]>
  ]);
  const playlist = playlists[0];
  if (!playlist) throw new Error("Playlist not found.");

  const items = Array.isArray(playlist.playlist_items) ? (playlist.playlist_items as Record<string, unknown>[]) : [];
  if (!items.length) throw new Error("Playlist has no channels to match against EPG sources.");

  const existingGuide = existingGuides[0] ?? null;
  const existingProgrammeCount = Number(existingGuide?.programme_count || 0);

  const epgUrlSet = new Set<string>();
  const addUrls = (list: string[]) => {
    for (const u of list) {
      const trimmed = String(u || "").trim();
      if (isHttpsUrl(trimmed) && !trimmed.includes("/api/v1/guides/")) epgUrlSet.add(trimmed);
    }
  };
  addUrls(extraEpgUrls);

  if (!options.useOnlyProvidedUrls || epgUrlSet.size === 0) {
    // Always include the pre-compiled GLZ Master EPG first so every existing playlist gets full
    // multi-source coverage (US2 + US_LOCALS1 + US_SPORTS1 + CableRebel + PR/Latino) in <200ms CPU
    addUrls([GLZ_MASTER_EPG_URL]);
    if (existingGuide?.source_url) {
      addUrls(String(existingGuide.source_url).split(/[\r\n]+/));
    }
    for (const guide of ownerGuides) {
      if (guide?.source_url) {
        addUrls(String(guide.source_url).split(/[\r\n]+/));
      }
    }
    for (const src of poolSources) {
      if (src.enabled) addUrls(src.epgUrls);
    }
    for (const def of DEFAULT_CHANNEL_POOL_SOURCES) addUrls(def.epgUrls);
  }

  const epgUrls = orderEpgSourceUrlsForWorker([...epgUrlSet]).slice(0, 6);
  if (!epgUrls.length) throw new Error("No Big EPG source URLs configured in Channel Pool.");

  const itemById = new Map<string, Record<string, unknown>>();
  for (const item of items) {
    itemById.set(String(item.id || ""), item);
  }

  const recordRefreshFailure = async (detail: string) => {
    if (!existingGuide?.id) return;
    const publishedFilter = existingGuide.updated_at ? `&updated_at=eq.${encodeURIComponent(String(existingGuide.updated_at))}` : "";
    await supabaseJson(env, `/rest/v1/epg_guides?id=eq.${encodeURIComponent(String(existingGuide.id))}${publishedFilter}`, {
      method: "PATCH",
      body: JSON.stringify({ refresh_started_at: null, refresh_error: detail.slice(0, 500) })
    }).catch(() => undefined);
  };
  const tFilterStart = Date.now();
  const filtered = await filterXmlTvForPlaylistItems(items, epgUrls, tFilterStart).catch(async (error: unknown) => {
    if (error instanceof GuideWriteError) await recordRefreshFailure(error.message);
    throw error;
  });
  const filterMs = Date.now() - tFilterStart;

  if (shouldPreserveExistingGuide(
    existingProgrammeCount,
    filtered.programmeCount,
    filtered.failedSources.length,
    Boolean(options.isBackgroundRebuild)
  )) {
    const detail = filtered.programmeCount <= 0
      ? `EPG rebuild yielded 0 current programmes (${filtered.failedSources.join("; ") || "sources had no current listings"}) — existing guide preserved`
      : `Background EPG rebuild dropped programmes (${existingProgrammeCount} -> ${filtered.programmeCount}) with partial source failures — existing guide preserved`;
    await recordRefreshFailure(detail);
    throw new GuideWriteError(detail, 422);
  }

  // Persist auto-matched tvg_ids back to playlist_items whose tvg_id was missing.
  // In background cron mode, re-read fresh item metadata first so concurrent channel-number edits are never overwritten.
  const persistAutoMatches = async () => {
    if (!filtered.autoMatchedItems.size) return 0;
    const entries = [...filtered.autoMatchedItems.entries()].slice(0, 500);
    if (options.token) {
      const matches = entries.flatMap(([id, tvg_id]) => {
        const item = itemById.get(id);
        return item ? [{ id, previous: item.metadata ?? null, tvg_id }] : [];
      });
      if (!matches.length) return 0;
      try {
        return Number(await supabaseJson(env, "/rest/v1/rpc/apply_guide_mappings", {
          method: "POST",
          body: JSON.stringify({ p_playlist_id: playlistId, p_owner_id: ownerId, p_matches: matches })
        })) || 0;
      } catch (error) {
        console.error(JSON.stringify({ event: "epg_match_batch_failed", playlistId, error: String(error) }));
        return 0;
      }
    }
    if (options.isBackgroundRebuild) {
      const freshPl = await supabaseJson(
        env,
        `/rest/v1/playlists?id=eq.${encodeURIComponent(playlistId)}&owner_id=eq.${encodeURIComponent(ownerId)}&select=id,playlist_items(id,metadata)`
      ).catch(() => []) as Record<string, unknown>[];
      const freshItems = Array.isArray(freshPl[0]?.playlist_items) ? (freshPl[0].playlist_items as Record<string, unknown>[]) : [];
      if (freshItems.length > 0) {
        itemById.clear();
        for (const fi of freshItems) itemById.set(String(fi.id || ""), fi);
      }
    }
    for (let i = 0; i < entries.length; i += 25) {
      await Promise.all(entries.slice(i, i + 25).map(([itemId, matchedTvgId]) => {
        const item = itemById.get(itemId);
        if (!item) return Promise.resolve(undefined);
        const prevMeta = (item.metadata && typeof item.metadata === "object") ? (item.metadata as Record<string, unknown>) : {};
        if (String(prevMeta.tvg_id || "").trim()) return Promise.resolve(undefined);
        return supabaseJson(
          env,
          `/rest/v1/playlist_items?id=eq.${encodeURIComponent(itemId)}&playlist_id=eq.${encodeURIComponent(playlistId)}`,
          {
            method: "PATCH",
            headers: { prefer: "return=minimal" },
            body: JSON.stringify({ metadata: { ...prevMeta, tvg_id: matchedTvgId } })
          }
        ).catch(() => undefined);
      }));
    }
    return filtered.autoMatchedItems.size;
  };

  const tR2Start = Date.now();
  let r2Ms = 0;
  let tDbStart = tR2Start;
  const guideName = options.customName || `${String(playlist.title || "GLZ TV")} Guide`;
  const publicUrl = `${origin}/api/v1/guides/${playlistId}.xml.gz`;
  let rows: Record<string, unknown>[];
  let autoMatchedTvgIds: number;
  if (options.token) {
    rows = [await commitGuideRevision(env, ownerId, playlistId, options.token, publicUrl, guideName, epgUrls.join("\n"), filtered,
      filtered.failedSources.length ? `Skipped unreachable sources: ${filtered.failedSources.join("; ")}`.slice(0, 500) : null)];
    tDbStart = Date.now();
    autoMatchedTvgIds = await persistAutoMatches();
  } else {
    autoMatchedTvgIds = await persistAutoMatches();
    const objectKey = managedGuideObjectKey(playlistId);
    await env.EPG_BUCKET.put(objectKey, filtered.xml, {
      httpMetadata: { contentType: "application/xml; charset=utf-8" }
    });
    r2Ms = Date.now() - tR2Start;

    tDbStart = Date.now();
    const publishedAt = new Date().toISOString();
    rows = await supabaseJson(env, "/rest/v1/epg_guides?on_conflict=playlist_id&select=id,name,source_url,channel_count,programme_count,updated_at", {
      method: "POST",
      headers: { prefer: "resolution=merge-duplicates,return=representation" },
      body: JSON.stringify({
        owner_id: ownerId,
        playlist_id: playlistId,
        name: guideName,
        source_url: epgUrls.join("\n"),
        xml_content: null,
        object_key: objectKey,
        channel_count: filtered.channelCount,
        programme_count: filtered.programmeCount,
        updated_at: publishedAt,
        refresh_started_at: null,
        refresh_error: filtered.failedSources.length ? `Skipped unreachable sources: ${filtered.failedSources.join("; ")}`.slice(0, 500) : null
      })
    }) as Record<string, unknown>[];

    await supabaseJson(env, `/rest/v1/playlists?id=eq.${encodeURIComponent(playlistId)}&owner_id=eq.${encodeURIComponent(ownerId)}`, {
      method: "PATCH",
      body: JSON.stringify({ epg_url: publicUrl, is_published: true, updated_at: publishedAt })
    });
  }
  await invalidateManagedGuideCache(origin, playlistId);
  const dbMs = Date.now() - tDbStart;

  console.log(JSON.stringify({
    event: "epg_rebuild_completed",
    playlistId,
    isBackground: Boolean(options.isBackgroundRebuild),
    channels: filtered.channelCount,
    programmes: filtered.programmeCount,
    sourcesScanned: filtered.sourcesUsed.length,
    failedSources: filtered.failedSources.length,
    filterMs,
    r2Ms,
    dbMs
  }));

  return {
    guide: rows[0] ?? {
      name: guideName,
      source_url: epgUrls.join("\n"),
      channel_count: filtered.channelCount,
      programme_count: filtered.programmeCount,
      updated_at: new Date().toISOString()
    },
    channelCount: filtered.channelCount,
    programmeCount: filtered.programmeCount,
    matchedItemCount: filtered.matchedItemCount,
    totalItems: filtered.totalItems,
    autoMatchedTvgIds,
    rewrittenCount: filtered.rewrittenCount,
    sourcesUsed: filtered.sourcesUsed,
    failedSources: filtered.failedSources,
    url: publicUrl
  };
}

async function listPoolSourcesHandler(request: Request, env: Env): Promise<Response> {
  const user = await adminUser(request, env);
  const sources = await getOwnerPoolSources(env, user.id);
  const enriched = await Promise.all(sources.map(async (src) => {
    let channelCount: number | null = null;
    let lastSyncedAt: string | null = null;
    if (env.EPG_BUCKET) {
      try {
        const obj = await env.EPG_BUCKET.get(poolCatalogObjectKey(user.id, src.id));
        if (obj) {
          const parsed = await obj.json() as { fetchedAt?: string; channels?: unknown[] };
          channelCount = Array.isArray(parsed.channels) ? parsed.channels.length : 0;
          lastSyncedAt = parsed.fetchedAt || null;
        }
      } catch { /* ignore */ }
    }
    return { ...src, channelCount, lastSyncedAt };
  }));
  return json({ sources: enriched });
}

async function savePoolSourcesHandler(request: Request, env: Env): Promise<Response> {
  const user = await adminUser(request, env);
  const input = await body(request);
  if (!Array.isArray(input.sources)) return json({ error: "sources array is required." }, 400);
  const saved = await saveOwnerPoolSources(env, user.id, input.sources as ChannelPoolSource[]);
  return json({ sources: saved });
}

async function listPoolChannelsHandler(request: Request, env: Env): Promise<Response> {
  const user = await adminUser(request, env);
  const url = new URL(request.url);
  const requestedSourceId = (url.searchParams.get("sourceId") || "").trim();
  const query = (url.searchParams.get("q") || "").trim().toLowerCase();
  const groupFilter = (url.searchParams.get("group") || "").trim().toLowerCase();
  const forceRefresh = url.searchParams.get("refresh") === "1";
  const page = Math.max(1, parseInt(url.searchParams.get("page") || "1", 10) || 1);
  const limit = Math.min(200, Math.max(20, parseInt(url.searchParams.get("limit") || "100", 10) || 100));

  const allSources = await getOwnerPoolSources(env, user.id);
  const targetSources = allSources.filter((s) => s.enabled && (!requestedSourceId || s.id === requestedSourceId));

  const combined: PoolChannelEntry[] = [];
  const errors: string[] = [];
  let latestSyncedAt = "";

  const results = await Promise.allSettled(
    targetSources.map((src) => loadPoolCatalogForSource(env, user.id, src, forceRefresh))
  );
  results.forEach((res, idx) => {
    if (res.status === "fulfilled") {
      combined.push(...res.value.channels);
      if (res.value.fetchedAt > latestSyncedAt) latestSyncedAt = res.value.fetchedAt;
    } else {
      const msg = res.reason instanceof Error ? res.reason.message : String(res.reason);
      errors.push(`${targetSources[idx]?.name || "Source"}: ${msg}`);
    }
  });

  // Compute group counts across all channels from the selected source(s)
  const groupCounts = new Map<string, number>();
  for (const ch of combined) {
    const g = ch.group || "General";
    groupCounts.set(g, (groupCounts.get(g) || 0) + 1);
  }
  const groups = [...groupCounts.entries()]
    .map(([name, count]) => ({ name, count }))
    .sort((a, b) => a.name.localeCompare(b.name));

  // Filter by group and search query
  const filtered = combined.filter((ch) => {
    if (groupFilter && (ch.group || "").toLowerCase() !== groupFilter) return false;
    if (!query) return true;
    return (
      ch.title.toLowerCase().includes(query) ||
      ch.tvgId.toLowerCase().includes(query) ||
      ch.group.toLowerCase().includes(query) ||
      ch.tvgChno.toLowerCase().includes(query)
    );
  });

  const totalPages = Math.max(1, Math.ceil(filtered.length / limit));
  const safePage = Math.min(page, totalPages);
  const start = (safePage - 1) * limit;
  const pageItems = filtered.slice(start, start + limit);

  return json({
    channels: pageItems,
    total: combined.length,
    filtered: filtered.length,
    page: safePage,
    limit,
    totalPages,
    groups,
    lastSyncedAt: latestSyncedAt || null,
    sources: allSources,
    errors
  });
}

async function addPoolChannelsToPlaylistsHandler(
  request: Request,
  env: Env,
  ctx: ExecutionContext
): Promise<Response> {
  const user = await adminUser(request, env);
  const input = await body(request);
  const playlistIds = Array.isArray(input.playlistIds)
    ? [...new Set(input.playlistIds.map((id) => String(id || "").trim()).filter(Boolean))]
    : [];
  const channels = Array.isArray(input.channels) ? input.channels : [];
  const autoSyncEpg = input.autoSyncEpg !== false;
  const skipDuplicates = input.skipDuplicates !== false;

  if (!playlistIds.length) return json({ error: "Select at least one target playlist." }, 400);
  if (!channels.length || channels.length > 500) return json({ error: "Select between 1 and 500 channels to add." }, 400);

  const origin = new URL(request.url).origin;
  const autoNumber = input.autoNumber === true;
  const summary: {
    playlistId: string;
    title: string;
    added: number;
    skippedDuplicates: number;
    autoNumbered: number;
    clearedCollisions: number;
    needsReview: number;
  }[] = [];
  const playlistsToRebuild: string[] = [];

  for (const playlistId of playlistIds) {
    const rows = await supabaseJson(
      env,
      `/rest/v1/playlists?id=eq.${encodeURIComponent(playlistId)}&owner_id=eq.${encodeURIComponent(user.id)}&select=*,playlist_items(*)`
    ) as Record<string, unknown>[];
    const pl = rows[0];
    if (!pl) continue;

    const policy = resolvePlaylistNumberingPolicy(pl);
    const numberPlan = await loadNumberPlan(env, user.id, playlistId);
    const existing = Array.isArray(pl.playlist_items) ? (pl.playlist_items as Record<string, unknown>[]) : [];
    const existingUrls = new Set(existing.map((it) => String(it.media_url || "").trim().toLowerCase()).filter(Boolean));
    const existingTvgTitle = new Set(existing.map((it) => {
      const m = (it.metadata && typeof it.metadata === "object") ? (it.metadata as Record<string, unknown>) : {};
      const tid = String(m.tvg_id || "").trim().toLowerCase();
      return tid ? `${tid}|${String(it.title || "").trim().toLowerCase()}` : "";
    }).filter(Boolean));
    let maxPos = existing.reduce((acc, it) => Math.max(acc, Number(it.position || 0)), 0);

    const toInsert: Record<string, unknown>[] = [];
    let skippedDuplicates = 0;
    let hasExternalPoolItems = false;

    for (const raw of channels) {
      if (!raw || typeof raw !== "object") continue;
      const ch = raw as Record<string, unknown>;
      const mediaUrl = String(ch.mediaUrl ?? ch.media_url ?? "").trim();
      const title = String(ch.title ?? "").trim().slice(0, 120);
      if (!title || !/^https?:\/\//i.test(mediaUrl)) continue;

      const rawMeta = (ch.metadata && typeof ch.metadata === "object") ? (ch.metadata as Record<string, unknown>) : {};
      const tvgId = String(ch.tvgId ?? ch.tvg_id ?? rawMeta.tvg_id ?? "").trim().slice(0, 120);
      const urlKey = mediaUrl.toLowerCase();
      const ttKey = tvgId ? `${tvgId.toLowerCase()}|${title.toLowerCase()}` : "";
      if (skipDuplicates && (existingUrls.has(urlKey) || (ttKey && existingTvgTitle.has(ttKey)))) {
        skippedDuplicates++;
        continue;
      }
      existingUrls.add(urlKey);
      if (ttKey) existingTvgTitle.add(ttKey);

      maxPos++;
      const metadata: Record<string, unknown> = {};
      // Preserve safe extra metadata fields when copying channels from another playlist
      for (const [k, v] of Object.entries(rawMeta)) {
        if (v === undefined || v === null || v === "") continue;
        if (["callsign", "group", "tvg_id", "tvg_logo", "tvg_chno", "user_agent", "referer", "origin", "hidden", "proxy", "force_hls", "network", "market", "pool_source_id", "numbering_mode", "numbering_category", "numbering_category_set", "market_code", "ota_major_channel", "ota_minor_channel", "network_family", "number_locked"].includes(k)) {
          metadata[k] = typeof v === "string" ? v.slice(0, 1024) : v;
        }
      }
      if (tvgId) metadata.tvg_id = tvgId;
      const group = String(ch.group ?? metadata.group ?? "").trim().slice(0, 100);
      if (group) metadata.group = group;
      const tvgLogo = String(ch.tvgLogo ?? ch.tvg_logo ?? metadata.tvg_logo ?? "").trim();
      if (/^https?:\/\//i.test(tvgLogo)) metadata.tvg_logo = tvgLogo.slice(0, 1024);
      else delete metadata.tvg_logo;
      const hasExplicitChno = "tvgChno" in ch || "tvg_chno" in ch;
      const tvgChno = String(hasExplicitChno ? (ch.tvgChno ?? ch.tvg_chno ?? "") : (metadata.tvg_chno ?? "")).trim().slice(0, 20);
      if (tvgChno) metadata.tvg_chno = tvgChno;
      else delete metadata.tvg_chno;
      if (ch.sourceId) {
        metadata.pool_source_id = String(ch.sourceId).slice(0, 64);
        hasExternalPoolItems = true;
      }

      const durationSeconds = Number.isFinite(Number(ch.durationSeconds ?? ch.duration_seconds))
        ? Number(ch.durationSeconds ?? ch.duration_seconds)
        : -1;

      toInsert.push({
        playlist_id: playlistId,
        title,
        media_url: mediaUrl,
        duration_seconds: durationSeconds,
        position: maxPos,
        metadata
      });
    }

    const shouldAutoNumberPool =
      policy === "regional" && (autoNumber || (hasExternalPoolItems && input.autoNumber !== false));
    const batchStats = prepareBatchChannelNumbers(toInsert, existing, {
      policy,
      autoNumberMissing: shouldAutoNumberPool,
      stripProviderCollisions: true,
      isExternalPoolSource: (row) => Boolean(channelMetadata(row).pool_source_id),
      numberPlan
    });
    validatePlaylistNumberBatch(toInsert, existing);

    if (toInsert.length > 1) {
      const basePos = existing.reduce((acc, it) => Math.max(acc, Number(it.position || 0)), 0);
      toInsert.sort(comparePlaylistItemsByChannelNumberGlobal);
      toInsert.forEach((row, idx) => { row.position = basePos + idx + 1; });
    }

    const insertedRows: Record<string, unknown>[] = [];
    const CHUNK = Math.max(1, toInsert.length); // one atomic insert per lineup
    for (let i = 0; i < toInsert.length; i += CHUNK) {
      const created = await supabaseJson(env, "/rest/v1/playlist_items?select=id,title,position,metadata", {
        method: "POST",
        headers: { prefer: "return=representation" },
        body: JSON.stringify(toInsert.slice(i, i + CHUNK))
      }) as Record<string, unknown>[];
      if (Array.isArray(created)) insertedRows.push(...created);
    }

    if (toInsert.length > 0) {
      if (existing.length > 0 && insertedRows.length > 0) {
        const combinedSorted = [...existing, ...insertedRows].sort(comparePlaylistItemsByChannelNumberGlobal);
        const orderedIds = combinedSorted.map((it) => String(it.id || "")).filter(Boolean);
        if (orderedIds.length === existing.length + insertedRows.length) {
          await supabaseJson(env, "/rest/v1/rpc/reorder_playlist_items", {
            method: "POST",
            body: JSON.stringify({ p_owner_id: user.id, p_playlist_id: playlistId, p_item_ids: orderedIds })
          }).catch(() => undefined);
        }
      }

      await supabaseJson(env, `/rest/v1/playlists?id=eq.${encodeURIComponent(playlistId)}&owner_id=eq.${encodeURIComponent(user.id)}`, {
        method: "PATCH",
        body: JSON.stringify({ updated_at: new Date().toISOString() })
      }).catch(() => undefined);

      if (autoSyncEpg) {
        playlistsToRebuild.push(playlistId);
      }
    }

    summary.push({
      playlistId,
      title: String(pl.title || "Playlist"),
      added: toInsert.length,
      skippedDuplicates,
      autoNumbered: batchStats.autoNumbered,
      clearedCollisions: batchStats.clearedCollisions,
      needsReview: batchStats.needsReview
    });
  }

  if (playlistsToRebuild.length > 0) {
    queuePlaylistAutoEpgRebuild(env, ctx, user.id, playlistsToRebuild, origin);
  }

  const totalAdded = summary.reduce((s, r) => s + r.added, 0);
  const totalSkipped = summary.reduce((s, r) => s + r.skippedDuplicates, 0);
  return json({
    ok: true,
    totalAdded,
    totalSkipped,
    epgQueued: autoSyncEpg && playlistsToRebuild.length > 0,
    results: summary
  }, 201);
}

/**
 * Defers automatic EPG rebuilding to the scheduled 5-minute `performAutoEpgPublishSweep` cron invocation
 * rather than streaming/gunzipping multi-megabyte XMLTV feeds inside the HTTP request's `ctx.waitUntil()` CPU quota.
 * Because callers already bumped `playlists.updated_at`, `evaluatePlaylistEpgNeed` automatically selects the
 * playlist (`reason: "missing" | "playlist_updated"`) on the next cron sweep.
 */
function queuePlaylistAutoEpgRebuild(
  _env: Env,
  ctx: ExecutionContext,
  ownerId: string,
  playlistIds: string[],
  origin: string
): void {
  const uniqueIds = [...new Set(playlistIds.map((id) => String(id || "").trim()).filter(Boolean))];
  if (!uniqueIds.length) return;
  ctx.waitUntil(
    Promise.resolve().then(() => {
      console.log(
        JSON.stringify({
          event: "playlist_auto_epg_deferred_to_cron",
          ownerId,
          playlistIds: uniqueIds,
          origin
        })
      );
    })
  );
}

/** Max playlists rebuilt per sweep, and the wall-clock point after which no new rebuild starts. */
// One per run: Cloudflare stops a run after about 2 s of CPU, and the TVs are only told at the end of it.
const AUTO_EPG_MAX_PER_SWEEP = 1;
/** Must match the second entry in wrangler.jsonc `triggers.crons`. */
const AUTO_EPG_CRON = "2-59/5 * * * *";
const AUTO_EPG_SWEEP_BUDGET_MS = 40_000;

const AUTO_EPG_GUIDE_SELECT = "id,playlist_id,owner_id,source_url,updated_at,refresh_started_at,programme_count";

/** Build time of the latest master EPG on the `epg-live` release, or 0 if it can't be read. */
async function fetchMasterEpgGeneratedAt(nowMs = Date.now()): Promise<number> {
  try {
    const res = await fetch(GLZ_MASTER_EPG_MANIFEST_URL, {
      signal: AbortSignal.timeout(5_000),
      cf: { cacheTtl: 300, cacheEverything: true }
    } as RequestInit);
    if (!res.ok) return 0;
    return parseMasterEpgGeneratedAt(await res.json(), nowMs);
  } catch (err) {
    console.error(JSON.stringify({ event: "auto_epg_master_manifest_failed", error: err instanceof Error ? err.message : String(err) }));
    return 0;
  }
}

/** Reads guides with the backoff columns, falling back to the old columns if the migration isn't applied yet. */
async function loadAutoEpgGuides(env: Env): Promise<{ rows: Record<string, unknown>[]; backoffColumns: boolean }> {
  try {
    const rows = await supabaseJson(
      env,
      `/rest/v1/epg_guides?select=${AUTO_EPG_GUIDE_SELECT},refresh_attempted_at,refresh_failure_count`
    ) as Record<string, unknown>[];
    return { rows: rows || [], backoffColumns: true };
  } catch (err) {
    console.error(JSON.stringify({
      event: "auto_epg_backoff_columns_unavailable",
      error: err instanceof Error ? err.message : String(err)
    }));
    const rows = await supabaseJson(env, `/rest/v1/epg_guides?select=${AUTO_EPG_GUIDE_SELECT}`) as Record<string, unknown>[];
    return { rows: rows || [], backoffColumns: false };
  }
}

async function patchAutoEpgGuide(env: Env, playlistId: string, patch: Record<string, unknown>): Promise<void> {
  await supabaseJson(env, `/rest/v1/epg_guides?playlist_id=eq.${encodeURIComponent(playlistId)}`, {
    method: "PATCH",
    headers: { prefer: "return=minimal" },
    body: JSON.stringify(patch)
  }).catch((err) => console.error(JSON.stringify({
    event: "auto_epg_guide_patch_failed",
    playlistId,
    error: err instanceof Error ? err.message : String(err)
  })));
}

async function performAutoEpgPublishSweep(env: Env, origin = "https://glzhub.glztech.com"): Promise<void> {
  const sweepStart = Date.now();
  try {
    const [rawPlaylists, guideLoad, masterGeneratedAtMs] = await Promise.all([
      supabaseJson(
        env,
        `/rest/v1/playlists?target_app=in.(tv,both)&select=id,owner_id,title,epg_url,updated_at,playlist_items(id)`
      ) as Promise<Record<string, unknown>[]>,
      loadAutoEpgGuides(env),
      fetchMasterEpgGeneratedAt(sweepStart)
    ]);
    const { rows: rawGuides, backoffColumns } = guideLoad;

    const playlists: AutoEpgPlaylistRecord[] = (rawPlaylists || []).map((p) => ({
      id: String(p.id || ""),
      owner_id: String(p.owner_id || ""),
      title: typeof p.title === "string" ? p.title : null,
      epg_url: typeof p.epg_url === "string" ? p.epg_url : null,
      updated_at: typeof p.updated_at === "string" ? p.updated_at : null,
      channelCount: Array.isArray(p.playlist_items) ? p.playlist_items.length : 0
    }));

    const guides: AutoEpgGuideRecord[] = (rawGuides || []).map((g) => ({
      id: typeof g.id === "string" ? g.id : undefined,
      playlist_id: String(g.playlist_id || ""),
      owner_id: typeof g.owner_id === "string" ? g.owner_id : null,
      source_url: typeof g.source_url === "string" ? g.source_url : null,
      updated_at: typeof g.updated_at === "string" ? g.updated_at : null,
      refresh_started_at: typeof g.refresh_started_at === "string" ? g.refresh_started_at : null,
      programme_count: typeof g.programme_count === "number" ? g.programme_count : Number(g.programme_count || 0),
      refresh_attempted_at: typeof g.refresh_attempted_at === "string" ? g.refresh_attempted_at : null,
      refresh_failure_count: Number(g.refresh_failure_count || 0)
    }));

    const due = selectPlaylistsNeedingEpgPublish(playlists, guides, sweepStart, AUTO_EPG_MAX_PER_SWEEP, masterGeneratedAtMs);
    console.log(JSON.stringify({
      event: "auto_epg_sweep_selected",
      due: due.map((d) => ({ playlistId: d.playlist.id, reason: d.reason })),
      masterGeneratedAt: masterGeneratedAtMs ? new Date(masterGeneratedAtMs).toISOString() : null,
      backoffColumns
    }));
    if (!due.length) return;

    const publishedOwnerIds = new Set<string>();
    for (const candidate of due) {
      if (Date.now() - sweepStart > AUTO_EPG_SWEEP_BUDGET_MS) {
        console.log(JSON.stringify({ event: "auto_epg_sweep_budget_reached", remaining: candidate.playlist.id }));
        break;
      }
      const { playlist, guide, reason } = candidate;
      // Fast-path: if the guide exists with programmes but playlist.epg_url was merely unlinked, link it directly
      if (reason === "unlinked" && guide && Number(guide.programme_count || 0) > 0) {
        const publicUrl = `${origin}/api/v1/guides/${playlist.id}.xml.gz`;
        await supabaseJson(
          env,
          `/rest/v1/playlists?id=eq.${encodeURIComponent(playlist.id)}&owner_id=eq.${encodeURIComponent(playlist.owner_id)}`,
          { method: "PATCH", body: JSON.stringify({ epg_url: publicUrl, is_published: true }) }
        ).catch(() => undefined);
        publishedOwnerIds.add(playlist.owner_id);
        console.log(JSON.stringify({
          event: "auto_epg_sweep_relinked",
          playlistId: playlist.id,
          title: playlist.title
        }));
        continue;
      }

      // Record the attempt before rebuilding, so a run cut off mid-rebuild still counts toward backoff ordering.
      if (guide?.id) {
        const startPatch: Record<string, unknown> = {};
        if (backoffColumns) startPatch.refresh_attempted_at = new Date().toISOString();
        if (!guideWriteEnabled(env)) startPatch.refresh_started_at = new Date().toISOString();
        if (Object.keys(startPatch).length) await patchAutoEpgGuide(env, playlist.id, startPatch);
      }

      const previousFailures = Number(guide?.refresh_failure_count || 0);
      try {
        const result = await rebuildFilteredPlaylistGuide(env, playlist.owner_id, playlist.id, origin, [], {
          isBackgroundRebuild: true
        });
        if (backoffColumns) {
          await patchAutoEpgGuide(env, playlist.id, {
            refresh_failure_count: 0,
            refresh_attempted_at: new Date().toISOString()
          });
        }
        publishedOwnerIds.add(playlist.owner_id);
        console.log(JSON.stringify({
          event: "auto_epg_sweep_published",
          playlistId: playlist.id,
          title: playlist.title,
          reason,
          matchedItems: result.matchedItemCount,
          totalItems: result.totalItems,
          programmes: result.programmeCount
        }));
      } catch (err) {
        const message = err instanceof Error ? err.message : String(err);
        const failurePatch: Record<string, unknown> = { refresh_error: message.slice(0, 500) };
        if (!guideWriteEnabled(env)) failurePatch.refresh_started_at = null;
        if (backoffColumns) {
          failurePatch.refresh_failure_count = previousFailures + 1;
          failurePatch.refresh_attempted_at = new Date().toISOString();
        }
        if (guide?.id) await patchAutoEpgGuide(env, playlist.id, failurePatch);
        console.error(JSON.stringify({
          event: "auto_epg_sweep_failed",
          playlistId: playlist.id,
          reason,
          failureCount: previousFailures + 1,
          nextRetryInMs: epgRetryBackoffMs(previousFailures + 1),
          error: message
        }));
      }
    }

    for (const ownerId of publishedOwnerIds) {
      const pushed = await pushDevicesForOwner(env, ownerId, "Auto EPG sync queued").catch((err) => {
        console.error(JSON.stringify({
          event: "auto_epg_device_push_failed",
          ownerId,
          error: err instanceof Error ? err.message : String(err)
        }));
        return null;
      });
      if (pushed && pushed.syncedCount > 0) {
        console.log(JSON.stringify({
          event: "auto_epg_sweep_devices_pushed",
          ownerId,
          syncedCount: pushed.syncedCount,
          onlineCount: pushed.onlineCount
        }));
      }
    }
  } catch (err) {
    console.error(JSON.stringify({
      event: "auto_epg_sweep_error",
      error: err instanceof Error ? err.message : String(err)
    }));
  }
}

async function publishAllPlaylistsEpgHandler(request: Request, env: Env): Promise<Response> {
  const user = await adminUser(request, env);
  const origin = new URL(request.url).origin;
  const playlists = await supabaseJson(
    env,
    `/rest/v1/playlists?owner_id=eq.${encodeURIComponent(user.id)}&target_app=in.(tv,both)&select=id,title,playlist_items(id)&order=created_at.asc`
  ) as Record<string, unknown>[];

  const results: {
    playlistId: string;
    title: string;
    ok: boolean;
    matchedItemCount?: number;
    totalItems?: number;
    programmeCount?: number;
    error?: string;
  }[] = [];

  for (const pl of playlists || []) {
    const pid = String(pl.id || "");
    const title = String(pl.title || "Playlist");
    const count = Array.isArray(pl.playlist_items) ? pl.playlist_items.length : 0;
    if (!pid || count === 0) continue;
    try {
      const rebuilt = await rebuildFilteredPlaylistGuide(env, user.id, pid, origin);
      results.push({
        playlistId: pid,
        title,
        ok: true,
        matchedItemCount: rebuilt.matchedItemCount,
        totalItems: rebuilt.totalItems,
        programmeCount: rebuilt.programmeCount
      });
    } catch (err) {
      results.push({
        playlistId: pid,
        title,
        ok: false,
        error: err instanceof Error ? err.message : String(err)
      });
    }
  }

  const publishedCount = results.filter((r) => r.ok).length;
  return json({ ok: true, publishedCount, totalPlaylists: results.length, results });
}

async function syncPlaylistPoolEpgHandler(request: Request, env: Env, playlistId: string): Promise<Response> {
  const { user } = await ownedPlaylist(request, env, playlistId);
  const input = await body(request).catch(() => ({} as Record<string, unknown>));
  const extraUrls = Array.isArray(input.epgUrls) ? input.epgUrls.map((u) => String(u || "")) : [];
  const origin = new URL(request.url).origin;
  const result = await rebuildFilteredPlaylistGuide(env, user.id, playlistId, origin, extraUrls);
  return json({ ok: true, ...result });
}

function managedGuideResponse(body: string | ReadableStream, playlistId: string, gzip: boolean, etag?: string): Response {
  const headers = new Headers({
    "content-type": "application/xml; charset=utf-8",
    "cache-control": "public, no-cache",
    "content-disposition": `attachment; filename="guide-${playlistId}.xml${gzip ? ".gz" : ""}"`
  });
  if (etag) {
    headers.set("etag", etag);
  }
  let responseBody: BodyInit = body;
  if (gzip) {
    headers.set("content-encoding", "gzip");
    const stream = body instanceof ReadableStream ? body : new Blob([body]).stream();
    responseBody = stream.pipeThrough(new CompressionStream("gzip"));
  }
  return new Response(responseBody, { headers });
}

function cleanText(value: unknown): string {
  return String(value ?? "").replace(/[\r\n]+/g, " ").trim();
}

function cleanAttribute(value: unknown): string {
  return cleanText(value).replace(/"/g, "'");
}

function formatXmlTvDate(date: Date): string {
  const pad = (n: number) => String(n).padStart(2, "0");
  return `${date.getUTCFullYear()}${pad(date.getUTCMonth() + 1)}${pad(date.getUTCDate())}${pad(date.getUTCHours())}${pad(date.getUTCMinutes())}${pad(date.getUTCSeconds())} +0000`;
}

export function clampHealthTimeoutMs(value: unknown, fallback = 3500): number {
  const parsed = Number(value);
  if (!Number.isFinite(parsed) || parsed <= 0) return fallback;
  return Math.min(15_000, Math.max(2_000, Math.round(parsed)));
}

export function getEventBackupStreamUrl(event: Record<string, unknown>): string {
  const metadata = event.metadata && typeof event.metadata === "object"
    ? event.metadata as Record<string, unknown>
    : null;
  const candidates = [
    event.backup_stream_url,
    event.backupStreamUrl,
    metadata?.backup_stream_url,
    metadata?.backupStreamUrl
  ];
  for (const candidate of candidates) {
    if (typeof candidate !== "string") continue;
    const trimmed = candidate.trim();
    if (/^https?:\/\//i.test(trimmed)) return trimmed;
  }
  return "";
}

export function resolveEventDeliveryStreamUrl(event: Record<string, unknown>): { url: string; usingBackup: boolean } {
  const primary = typeof event.stream_url === "string" ? event.stream_url.trim() : "";
  const backup = getEventBackupStreamUrl(event);
  const primaryOffline = event.is_online === false || String(event.is_online) === "false";
  if (primaryOffline && backup) {
    return { url: backup, usingBackup: true };
  }
  if (!primary && backup) {
    return { url: backup, usingBackup: true };
  }
  return { url: primary, usingBackup: false };
}

async function checkSingleStreamHealth(streamUrl: string, timeoutMs = 3500): Promise<{ ok: boolean; statusText: string }> {
  const effectiveTimeout = clampHealthTimeoutMs(timeoutMs, 3500);
  if (!streamUrl || !/^https?:\/\//i.test(streamUrl.trim())) {
    return { ok: false, statusText: "Offline (Invalid URL)" };
  }
  try {
    const controller = new AbortController();
    const timeout = setTimeout(() => controller.abort(), effectiveTimeout);

    let res = await fetch(streamUrl, {
      method: "HEAD",
      signal: controller.signal,
      headers: {
        "user-agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
      }
    }).catch(() => null);

    if (!res || !res.ok) {
      const controller2 = new AbortController();
      const timeout2 = setTimeout(() => controller2.abort(), effectiveTimeout);
      res = await fetch(streamUrl, {
        method: "GET",
        signal: controller2.signal,
        headers: {
          "user-agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36",
          "range": "bytes=0-512"
        }
      }).catch(() => null);
      clearTimeout(timeout2);
    }
    clearTimeout(timeout);
    // Close the connection right away: a live provider stream keeps sending (and counting) until it is closed.
    await res?.body?.cancel().catch(() => undefined);

    if (!res) return { ok: false, statusText: "Offline (Timeout)" };
    if (res.ok || res.status === 206 || res.status === 302 || res.status === 301) {
      return { ok: true, statusText: `Online (${res.status})` };
    }
    return { ok: false, statusText: `Offline (HTTP ${res.status})` };
  } catch (err) {
    return { ok: false, statusText: `Offline (${(err as Error).message})` };
  }
}

async function checkEventRowHealth(row: Record<string, unknown>, timeoutMs: number): Promise<{
  isOnline: boolean;
  effectiveOnline: boolean;
  usingBackup: boolean;
  statusText: string;
}> {
  const primaryUrl = String(row.stream_url || "").trim();
  const backupUrl = getEventBackupStreamUrl(row);
  const primaryHealth = await checkSingleStreamHealth(primaryUrl, timeoutMs);
  if (primaryHealth.ok) {
    return { isOnline: true, effectiveOnline: true, usingBackup: false, statusText: primaryHealth.statusText };
  }
  if (backupUrl) {
    const backupHealth = await checkSingleStreamHealth(backupUrl, timeoutMs);
    if (backupHealth.ok) {
      return {
        isOnline: false,
        effectiveOnline: true,
        usingBackup: true,
        statusText: `Failover (Backup ${backupHealth.statusText})`
      };
    }
    return {
      isOnline: false,
      effectiveOnline: false,
      usingBackup: false,
      statusText: "Offline (Primary + Backup)"
    };
  }
  return { isOnline: false, effectiveOnline: false, usingBackup: false, statusText: primaryHealth.statusText };
}

async function checkEventChannelsHealth(request: Request, env: Env): Promise<Response> {
  await adminUser(request, env);
  const reqUrl = new URL(request.url);
  const bodyData = await request.json().catch(() => ({})) as Record<string, unknown>;
  const rawTimeout = reqUrl.searchParams.get("timeoutMs") ?? bodyData.timeoutMs;
  const timeoutMs = clampHealthTimeoutMs(rawTimeout, 3500);
  const eventId = typeof bodyData.eventId === "string" && bodyData.eventId.trim()
    ? bodyData.eventId.trim()
    : (reqUrl.searchParams.get("eventId") || "").trim();

  const queryPath = eventId
    ? `/rest/v1/event_channels?id=eq.${encodeURIComponent(eventId)}&select=*`
    : `/rest/v1/event_channels?status=neq.disabled&select=*`;

  const rows = await supabaseJson(env, queryPath).catch(() => null) as Record<string, unknown>[] | null;

  if (!Array.isArray(rows) || rows.length === 0) {
    return json({ ok: true, checkedCount: 0, onlineCount: 0, offlineCount: 0, failoverCount: 0, timeoutMs });
  }

  let onlineCount = 0;
  let offlineCount = 0;
  let failoverCount = 0;
  const nowIso = new Date().toISOString();

  for (let i = 0; i < rows.length; i += 5) {
    const chunk = rows.slice(i, i + 5);
    await Promise.all(chunk.map(async (row) => {
      const id = String(row.id);
      const health = await checkEventRowHealth(row, timeoutMs);
      if (health.usingBackup) failoverCount++;
      if (health.effectiveOnline) onlineCount++; else offlineCount++;

      await supabaseJson(env, `/rest/v1/event_channels?id=eq.${encodeURIComponent(id)}`, {
        method: "PATCH",
        body: JSON.stringify({
          is_online: health.isOnline,
          health_status: health.statusText,
          last_checked_at: nowIso,
          updated_at: nowIso
        })
      }).catch(() => undefined);
    }));
  }

  await pushConfigUpdateToAllDevices(env);
  return json({ ok: true, checkedCount: rows.length, onlineCount, offlineCount, failoverCount, timeoutMs });
}

function escapeXml(value: unknown): string {
  return String(value ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&apos;")
    .replace(/[\r\n]+/g, " ")
    .trim();
}

const DEFAULT_EVENT_DURATION_MS = 3 * 3600_000;
const MAX_EVENT_DURATION_MS = 12 * 3600_000;
const MAX_EVENT_BUFFER_HOURS = 6;

function clampEventBufferHours(value: unknown, fallback = 0.5): number {
  const parsed = Number(value ?? fallback);
  if (!Number.isFinite(parsed) || parsed < 0) return fallback;
  return Math.min(parsed, MAX_EVENT_BUFFER_HOURS);
}

function resolveEventWindow(event: Record<string, unknown>, now = Date.now()): {
  startMs: number;
  endMs: number;
  winStartMs: number;
  winEndMs: number;
  hasValidWindow: boolean;
} {
  const startTime = new Date(String(event.start_time || "")).getTime();
  const rawEndTime = new Date(String(event.end_time || "")).getTime();
  const hasValidWindow = Number.isFinite(startTime) && Number.isFinite(rawEndTime);
  const startMs = Number.isFinite(startTime) ? startTime : now;
  const rawDuration = rawEndTime - startMs;
  const endMs = (Number.isFinite(rawEndTime) && rawDuration > 0 && rawDuration <= MAX_EVENT_DURATION_MS)
    ? rawEndTime
    : startMs + DEFAULT_EVENT_DURATION_MS;
  const preBufferMs = clampEventBufferHours(event.pre_buffer_hours, 0.5) * 3600_000;
  const postBufferMs = clampEventBufferHours(event.post_buffer_hours, 0.5) * 3600_000;
  return {
    startMs,
    endMs,
    winStartMs: startMs - preBufferMs,
    winEndMs: endMs + postBufferMs,
    hasValidWindow
  };
}

export function isEventActiveAndValid(event: Record<string, unknown>, now = Date.now()): boolean {
  const primaryOffline = event.is_online === false || String(event.is_online) === "false";
  if (primaryOffline) {
    const backupUrl = getEventBackupStreamUrl(event);
    const bothOffline = String(event.health_status || "").toLowerCase().includes("primary + backup");
    if (!backupUrl || bothOffline) return false;
  }
  const status = String(event.status || "active");
  if (status === "disabled" || status === "expired") return false;

  const { winStartMs, winEndMs, hasValidWindow } = resolveEventWindow(event, now);
  if (hasValidWindow && (now < winStartMs || now > winEndMs)) {
    return false; // Event has ended or is outside active window
  }

  const title = String(event.title || "");
  const group = String(event.group_title || "");
  const tvgId = String(event.tvg_id || "");
  const tvgName = String(event.tvg_name || "");
  const sportLeague = String(event.sport_league || "");

  // For auto-ingested channels, align with isLiveEventChannel (MLB, NBA, NFL, NHL, NCAA, UFC, Boxing).
  // Manually created channels (auto_ingested === false) bypass league filtering.
  if (event.auto_ingested !== false) {
    if (!isLiveEventChannel(group, title, tvgId, tvgName, sportLeague)) return false;
  } else {
    const fullText = `${sportLeague} ${title} ${group} ${tvgId}`.toUpperCase();
    const isGerman = /\b(DE|DEUTSCHLAND|GERMANY)\b/i.test(group) ||
                     /\b(DE|DEUTSCHLAND|GERMANY)\b/i.test(tvgId) ||
                     /^(DE|GER):/i.test(title) ||
                     /\[DE\]|\(DE\)|\|DE\|/i.test(fullText);
    if (isGerman) return false;

    const isPlaceholder = /\b(WILL START SOON|OFFLINE|OFF-LINE|NO EVENT|STREAM UNAVAILABLE|TEST|EMPTY|FEED OFFLINE|STANDBY|CHANNEL UNAVAILABLE|TEMPORARILY OFFLINE|NOT AVAILABLE|NO BROADCAST|NO SIGNAL|STREAM DOWN|OFF AIR|SIGN OFF|CHANNEL OFFLINE|STREAMING SOON|EVENT ENDED|FEED DOWN|TBD)\b/i.test(fullText);
    if (isPlaceholder) return false;
  }

  return true;
}

async function buildEventChannelsXmlTvFragments(env: Env): Promise<{ channelNodes: string; programmeNodes: string; fingerprint: string }> {
  const eventChannels = await supabaseJson(env,
    `/rest/v1/event_channels?status=neq.disabled&select=*`
  ).catch(() => null) as Record<string, unknown>[] | null;

  if (!Array.isArray(eventChannels) || eventChannels.length === 0) {
    return { channelNodes: "", programmeNodes: "", fingerprint: "none" };
  }
  const sortedEvents = sortEventChannels(eventChannels);

  let channelNodes = "";
  let programmeNodes = "";
  let index = 1;
  const now = Date.now();
  const fpParts: string[] = [];

  for (const event of sortedEvents) {
    if (!isEventActiveAndValid(event, now)) continue;

    const tvgId = escapeXml(String(event.tvg_id || `event.channel.${index}`));
    const channelNumber = escapeXml(String(event.channel_number || `30-${String(index).padStart(2, "0")}`));
    const eventTitle = escapeXml(cleanText(String(event.title || "Live Sports Event")));
    const sportLeague = escapeXml(cleanText(String(event.sport_league || "SPORTS")));
    const logoUrl = event.logo_url ? escapeXml(String(event.logo_url)) : "";

    const { startMs, endMs, winStartMs, winEndMs } = resolveEventWindow(event, now);
    const startTime = new Date(startMs);
    const endTime = new Date(endMs);
    const winStart = new Date(winStartMs);
    const winEnd = new Date(winEndMs);
    fpParts.push(`${tvgId}:${channelNumber}:${startMs}:${endMs}:${eventTitle}`);

    channelNodes += `  <channel id="${tvgId}">\n`;
    channelNodes += `    <display-name>${tvgId}</display-name>\n`;
    channelNodes += `    <display-name>CH ${channelNumber}</display-name>\n`;
    if (logoUrl) {
      channelNodes += `    <icon src="${logoUrl}" />\n`;
    }
    channelNodes += `  </channel>\n`;

    if (winStart.getTime() < startTime.getTime()) {
      programmeNodes += `  <programme start="${formatXmlTvDate(winStart)}" stop="${formatXmlTvDate(startTime)}" channel="${tvgId}">\n`;
      programmeNodes += `    <title lang="en">Pre-Game · ${eventTitle}</title>\n`;
      programmeNodes += `    <desc lang="en">Pre-game coverage for ${sportLeague} - ${eventTitle}</desc>\n`;
      programmeNodes += `    <category lang="en">Sports</category>\n`;
      programmeNodes += `  </programme>\n`;
    }

    programmeNodes += `  <programme start="${formatXmlTvDate(startTime)}" stop="${formatXmlTvDate(endTime)}" channel="${tvgId}">\n`;
    programmeNodes += `    <title lang="en">${eventTitle}</title>\n`;
    programmeNodes += `    <desc lang="en">Live ${sportLeague} Event - ${eventTitle}</desc>\n`;
    programmeNodes += `    <category lang="en">Sports</category>\n`;
    programmeNodes += `    <category lang="en">Pay Per View</category>\n`;
    programmeNodes += `  </programme>\n`;

    if (winEnd.getTime() > endTime.getTime()) {
      programmeNodes += `  <programme start="${formatXmlTvDate(endTime)}" stop="${formatXmlTvDate(winEnd)}" channel="${tvgId}">\n`;
      programmeNodes += `    <title lang="en">Post-Game · ${eventTitle}</title>\n`;
      programmeNodes += `    <desc lang="en">Post-game wrap-up for ${sportLeague} - ${eventTitle}</desc>\n`;
      programmeNodes += `    <category lang="en">Sports</category>\n`;
      programmeNodes += `  </programme>\n`;
    }

    index++;
  }

  return {
    channelNodes,
    programmeNodes,
    fingerprint: fpParts.length ? fpParts.join("|") : "none"
  };
}

function spliceEventFragmentsIntoXmlTv(xmlText: string, channelNodes: string, programmeNodes: string): string {
  if (!xmlText || (!channelNodes && !programmeNodes)) return xmlText;
  const closeIdx = xmlText.lastIndexOf("</tv>");
  if (closeIdx === -1) return xmlText;

  const firstProgIndex = xmlText.indexOf("<programme");
  if (firstProgIndex !== -1 && firstProgIndex < closeIdx) {
    return (
      xmlText.slice(0, firstProgIndex) +
      channelNodes +
      xmlText.slice(firstProgIndex, closeIdx) +
      programmeNodes +
      xmlText.slice(closeIdx)
    );
  }
  return xmlText.slice(0, closeIdx) + channelNodes + programmeNodes + xmlText.slice(closeIdx);
}

async function exportManagedGuide(
  request: Request,
  env: Env,
  ctx: ExecutionContext,
  playlistId: string,
  gzip: boolean,
  requireAdmin = false,
  ownerId = ""
): Promise<Response> {
  let ownerFilter = "";
  if (requireAdmin) {
    const { user } = await ownedPlaylist(request, env, playlistId);
    ownerFilter = `&owner_id=eq.${user.id}`;
  } else if (ownerId) {
    ownerFilter = `&owner_id=eq.${encodeURIComponent(ownerId)}`;
  } else {
    const playlists = await supabaseJson(env,
      `/rest/v1/playlists?id=eq.${encodeURIComponent(playlistId)}&select=id`
    ) as Record<string, unknown>[];
    if (!playlists[0]) return json({ error: "Guide not found." }, 404);
  }
  const [rows, eventFragments] = await Promise.all([
    supabaseJson(env,
      `/rest/v1/epg_guides?playlist_id=eq.${encodeURIComponent(playlistId)}${ownerFilter}&select=id,playlist_id,name,source_url,object_key,xml_content,updated_at,refresh_started_at`
    ) as Promise<Record<string, unknown>[]>,
    buildEventChannelsXmlTvFragments(env)
  ]);
  if (!rows[0]) return json({ error: "Guide not found." }, 404);
  const row = rows[0];
  // Stale managed guides (>= 6h) are refreshed by the dedicated 5-minute `performAutoEpgPublishSweep` cron
  // so device HTTP GET requests never exhaust Worker request CPU quota inside `ctx.waitUntil()`.
  void ctx;

  // Lightweight metadata ETag avoids hashing multi-megabyte XMLTV payloads inside the Worker
  const etagInput = [
    String(row.id ?? playlistId),
    String(row.updated_at ?? ""),
    String(row.object_key ?? ""),
    row.xml_content ? String(row.xml_content).length : 0,
    eventFragments.fingerprint
  ].join("::");
  const etag = `"${await sha256(etagInput)}"`;
  if (request.headers.get("if-none-match") === etag) {
    return new Response(null, {
      status: 304,
      headers: {
        "content-type": "application/xml; charset=utf-8",
        "cache-control": "public, no-cache",
        "etag": etag,
        "x-glzhub-cache": "REVALIDATED"
      }
    });
  }

  const hasEventsToInject = Boolean(eventFragments.channelNodes || eventFragments.programmeNodes);
  let outputBody: string | ReadableStream;
  if (row.object_key) {
    const object = await env.EPG_BUCKET.get(String(row.object_key));
    if (!object) throw new Error("Managed EPG object is missing from storage");
    if (!hasEventsToInject) {
      outputBody = object.body;
    } else {
      const rawXml = await new Response(object.body).text();
      outputBody = spliceEventFragmentsIntoXmlTv(rawXml, eventFragments.channelNodes, eventFragments.programmeNodes);
    }
  } else {
    const rawXml = String(row.xml_content ?? "");
    outputBody = hasEventsToInject
      ? spliceEventFragmentsIntoXmlTv(rawXml, eventFragments.channelNodes, eventFragments.programmeNodes)
      : rawXml;
  }

  const response = managedGuideResponse(outputBody, playlistId, gzip, etag);
  response.headers.set("x-glzhub-cache", "BYPASS");
  return response;
}

async function playlistDelivery(request: Request, env: Env, playlistId: string): Promise<Response> {
  const { user, playlist } = await ownedPlaylist(request, env, playlistId);
  if (!guideWriteEnabled(env)) return json({ error: "Reviewed delivery is unavailable on this environment." }, 404);
  const owner = encodeURIComponent(user.id);
  const id = encodeURIComponent(playlistId);
  if (request.method === "POST") {
    const input = await body(request);
    const guideTime = requiredString(input.guideTime, "guide publish time", 64);
    if (!Number.isFinite(Date.parse(guideTime))) throw new Error("Invalid guide publish time");
    const ids = input.deviceIds;
    if (!Array.isArray(ids) || !ids.length || ids.length > 1000 ||
      ids.some((id) => typeof id !== "string" || !/^[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}$/i.test(id)) ||
      new Set(ids).size !== ids.length) throw new Error("Invalid reviewed devices");
    const token = crypto.randomUUID();
    const response = await supabase(env, "/rest/v1/rpc/queue_playlist_delivery", {
      method: "POST", body: JSON.stringify({
        p_playlist_id: playlistId, p_owner_id: user.id, p_guide_time: guideTime,
        p_device_ids: [...ids].sort(), p_token: token
      })
    });
    if (response.status === 409) return json({ error: "Delivery scope changed. Review the current guide and devices again." }, 409);
    if (!response.ok) throw new Error(`Playlist delivery queue failed (${response.status})`);
    const result = await response.json<{ changed?: boolean; devices?: Record<string, unknown>[] }>();
    if (result.changed) return json({ error: "Delivery scope changed. Review the current guide and devices again." }, 409);
    return json({ devices: result.devices || [], token });
  }

  const [groups, guide, viewers, delivery] = await Promise.all([
    supabaseJson(env, `/rest/v1/box_groups?owner_id=eq.${owner}&playlist_id=eq.${id}&select=id,name`) as Promise<Record<string, unknown>[]>,
    supabaseJson(env, `/rest/v1/epg_guides?owner_id=eq.${owner}&playlist_id=eq.${id}&select=updated_at,programme_count`) as Promise<Record<string, unknown>[]>,
    supabaseJson(env, `/rest/v1/web_viewers?owner_id=eq.${owner}&playlist_id=eq.${id}&allow_live_tv=eq.true&status=eq.active&select=display_name,expires_at`) as Promise<Record<string, unknown>[]>,
    supabaseJson(env, `/rest/v1/playlists?owner_id=eq.${owner}&id=eq.${id}&select=last_guide_delivery`) as Promise<{
      last_guide_delivery?: { token: string; deviceIds: string[]; queuedAt: string; guideTime: string };
    }[]>
  ]);
  const byGroup = new Map(groups.map((group) => [String(group.id), group.name]));
  let filter = `assigned_playlist_id=eq.${id}`;
  if (byGroup.size) {
    filter = `or=(assigned_playlist_id.eq.${id},and(assigned_playlist_id.is.null,box_group_id.in.(${[...byGroup.keys()].map(encodeURIComponent).join(",")})))`;
  }
  const devices = await supabaseJson(env,
    `/rest/v1/devices?owner_id=eq.${owner}&${filter}&select=id,name,platform,assigned_playlist_id,box_group_id,last_seen_at,sync_status,sync_message,force_refresh_token,applied_refresh_token&order=name.asc,id.asc`
  ) as Record<string, unknown>[];
  const lastDelivery = delivery[0]?.last_guide_delivery;
  const interestedToken = lastDelivery?.token;
  const deliveredIds = new Set(lastDelivery?.deviceIds);
  return json({
    playlist: { title: playlist.title },
    guideTime: Number(guide[0]?.programme_count) > 0 ? guide[0].updated_at : null,
    lastDelivery: lastDelivery ? { deviceIds: lastDelivery.deviceIds, queuedAt: lastDelivery.queuedAt, guideTime: lastDelivery.guideTime } : null,
    devices: devices.map((device) => ({
      id: device.id, name: device.name, platform: device.platform, lastSeenAt: device.last_seen_at,
      assignment: device.assigned_playlist_id ? "Direct assignment" : byGroup.get(String(device.box_group_id)),
      receiptStatus: !interestedToken || !deliveredIds.has(String(device.id)) ? null
        : interestedToken !== device.force_refresh_token ? "superseded"
        : interestedToken === device.applied_refresh_token ? "confirmed"
        : device.sync_status === "failed" ? "reported_failure"
        : device.sync_status === "complete" ? "unverified_complete"
        : device.sync_status === "syncing" ? "syncing" : "queued"
    })),
    viewers: viewers.filter((viewer) => !viewer.expires_at || Date.parse(String(viewer.expires_at)) > Date.now()).map((viewer) => viewer.display_name)
  });
}

async function deliveryScope(request: Request, env: Env): Promise<Response> {
  const user = await adminUser(request, env);
  const url = new URL(request.url);
  const scope = url.searchParams.get("scope");
  const owner = encodeURIComponent(user.id);
  let filter;
  if (scope === "shared") filter = "";
  else if (scope === "fleet") filter = `owner_id=eq.${owner}&`;
  else if (scope === "location") {
    const siteId = requiredString(url.searchParams.get("site"), "location", 64);
    const onlineSince = new Date(Date.now() - 10 * 60_000).toISOString();
    filter = `owner_id=eq.${owner}&site_id=eq.${encodeURIComponent(siteId)}&last_seen_at=gt.${encodeURIComponent(onlineSince)}&`;
  } else throw new Error("Invalid delivery scope");
  const response = await supabase(env, `/rest/v1/devices?${filter}select=id&limit=1`, {
    headers: { prefer: "count=exact" }
  });
  const total = response.headers.get("content-range")?.split("/").at(-1);
  if (!response.ok || !total || !/^\d+$/.test(total)) throw new Error("Delivery target count unavailable");
  return json({ count: Number(total) });
}

async function pushPlaylist(request: Request, env: Env, ctx: ExecutionContext, playlistId: string): Promise<Response> {
  const { user } = await ownedPlaylist(request, env, playlistId);
  const origin = new URL(request.url).origin;

  // Ensure this playlist has a published, linked, and fresh managed EPG when pushing to TVs
  let epgQueued = false;
  try {
    const [plRows, guideRows] = await Promise.all([
      supabaseJson(
        env,
        `/rest/v1/playlists?id=eq.${encodeURIComponent(playlistId)}&owner_id=eq.${user.id}&select=id,owner_id,title,epg_url,updated_at,playlist_items(id)`
      ).catch(() => []) as Promise<Record<string, unknown>[]>,
      supabaseJson(
        env,
        `/rest/v1/epg_guides?playlist_id=eq.${encodeURIComponent(playlistId)}&owner_id=eq.${user.id}&select=id,playlist_id,owner_id,source_url,updated_at,refresh_started_at,programme_count`
      ).catch(() => []) as Promise<Record<string, unknown>[]>
    ]);
    const pl = plRows[0];
    if (pl) {
      const record: AutoEpgPlaylistRecord = {
        id: String(pl.id || playlistId),
        owner_id: String(pl.owner_id || user.id),
        title: typeof pl.title === "string" ? pl.title : null,
        epg_url: typeof pl.epg_url === "string" ? pl.epg_url : null,
        updated_at: typeof pl.updated_at === "string" ? pl.updated_at : null,
        channelCount: Array.isArray(pl.playlist_items) ? pl.playlist_items.length : 0
      };
      const guide: AutoEpgGuideRecord | null = guideRows[0]
        ? {
            id: typeof guideRows[0].id === "string" ? guideRows[0].id : undefined,
            playlist_id: String(guideRows[0].playlist_id || playlistId),
            owner_id: typeof guideRows[0].owner_id === "string" ? guideRows[0].owner_id : null,
            source_url: typeof guideRows[0].source_url === "string" ? guideRows[0].source_url : null,
            updated_at: typeof guideRows[0].updated_at === "string" ? guideRows[0].updated_at : null,
            refresh_started_at: typeof guideRows[0].refresh_started_at === "string" ? guideRows[0].refresh_started_at : null,
            programme_count: Number(guideRows[0].programme_count || 0)
          }
        : null;
      const need = evaluatePlaylistEpgNeed(record, guide);
      if (need?.reason === "unlinked" && guide && Number(guide.programme_count || 0) > 0) {
        const publicUrl = `${origin}/api/v1/guides/${playlistId}.xml.gz`;
        await supabaseJson(env, `/rest/v1/playlists?id=eq.${encodeURIComponent(playlistId)}&owner_id=eq.${user.id}`, {
          method: "PATCH",
          body: JSON.stringify({ epg_url: publicUrl, is_published: true })
        }).catch(() => undefined);
      } else if (need) {
        queuePlaylistAutoEpgRebuild(env, ctx, user.id, [playlistId], origin);
        epgQueued = true;
      }
    }
  } catch { /* never block playlist push */ }

  const token = crypto.randomUUID();
  const groups = await supabaseJson(env,
    `/rest/v1/box_groups?owner_id=eq.${user.id}&playlist_id=eq.${encodeURIComponent(playlistId)}&select=id`
  ).catch(() => []) as Record<string, unknown>[];
  const groupIds = (groups || []).map((g) => String(g.id)).filter(Boolean);
  const orFilters = [
    `assigned_playlist_id.eq.${encodeURIComponent(playlistId)}`,
    `assigned_playlist_id.is.null`
  ];
  if (groupIds.length > 0) {
    orFilters.push(`box_group_id.in.(${groupIds.map((id) => encodeURIComponent(id)).join(",")})`);
  }
  const devices = await supabaseJson(env,
    `/rest/v1/devices?owner_id=eq.${user.id}&or=(${orFilters.join(",")})&select=id,config_version,last_seen_at`
  ) as Record<string, unknown>[];
  const pushedAt = new Date().toISOString();
  const tenMinutesAgo = Date.now() - 10 * 60_000;
  let onlineCount = 0;
  await Promise.all(devices.map((device) => {
    const isOnline = device.last_seen_at && new Date(String(device.last_seen_at)).getTime() > tenMinutesAgo;
    if (isOnline) onlineCount++;
    return supabaseJson(env,
      `/rest/v1/devices?id=eq.${encodeURIComponent(String(device.id))}&owner_id=eq.${user.id}`,
      { method: "PATCH", body: JSON.stringify({
        config_version: Number(device.config_version || 0) + 1,
        force_refresh_token: token,
        sync_status: "queued",
        sync_progress: 0,
        sync_message: isOnline ? "Waiting for TV" : "Queued (TV offline)",
        sync_updated_at: pushedAt
      }) }
    );
  }));
  return json({ ok: true, pushedDevices: devices.length, onlineDevices: onlineCount, totalDevices: devices.length, epgQueued });
}

interface ParsedEventChannel {
  tvgId: string;
  tvgName: string;
  title: string;
  sportLeague: string;
  groupTitle: string;
  logoUrl: string;
  streamUrl: string;
  channelNumber: string;
  startTime: string;
  endTime: string;
  hasInlineTime?: boolean;
}

function parseSubChannelNumber(chno: unknown): number {
  const str = String(chno ?? "").trim();
  const match = str.match(/(\d+)\s*[-._:]?\s*(\d+)?/);
  if (!match) return 999999;
  const major = parseInt(match[1], 10) || 0;
  const minor = match[2] ? parseInt(match[2], 10) : 0;
  return major * 100000 + minor;
}

function sortEventChannels<T extends { channel_number?: unknown; channelNumber?: unknown; start_time?: unknown; startTime?: unknown }>(events: T[]): T[] {
  return [...events].sort((a, b) => {
    const numA = parseSubChannelNumber(a.channel_number || a.channelNumber);
    const numB = parseSubChannelNumber(b.channel_number || b.channelNumber);
    if (numA !== numB) return numA - numB;
    const timeA = new Date(String(a.start_time || a.startTime || 0)).getTime();
    const timeB = new Date(String(b.start_time || b.startTime || 0)).getTime();
    return timeA - timeB;
  });
}

function getEasternOffsetHours(date: Date): number {
  try {
    const parts = new Intl.DateTimeFormat('en-US', {
      timeZone: 'America/New_York',
      timeZoneName: 'shortOffset'
    }).formatToParts(date);
    const offsetStr = parts.find(p => p.type === 'timeZoneName')?.value || '-4';
    const match = offsetStr.match(/GMT([+-]\d+)/);
    if (match) return parseInt(match[1], 10);
  } catch {
    const month = date.getUTCMonth();
    return (month >= 2 && month <= 10) ? -4 : -5;
  }
  return -4;
}

function getEasternDateParts(date: Date): { year: number; month: number; day: number; hour: number } {
  const parts = new Intl.DateTimeFormat('en-US', {
    timeZone: 'America/New_York',
    year: 'numeric',
    month: 'numeric',
    day: 'numeric',
    hour: 'numeric',
    hour12: false
  }).formatToParts(date);
  const year = parseInt(parts.find(p => p.type === 'year')?.value || String(date.getUTCFullYear()), 10);
  const month = parseInt(parts.find(p => p.type === 'month')?.value || String(date.getUTCMonth() + 1), 10) - 1;
  const day = parseInt(parts.find(p => p.type === 'day')?.value || String(date.getUTCDate()), 10);
  const rawHour = parseInt(parts.find(p => p.type === 'hour')?.value || String(date.getUTCHours()), 10);
  const hour = rawHour === 24 ? 0 : rawHour;
  return { year, month, day, hour };
}

function easternWallTimeToUtc(year: number, month: number, day: number, hours: number, minutes: number): Date {
  // Estimate UTC using standard EST (-5) then refine with the exact America/New_York offset for that date.
  const approxUtc = new Date(Date.UTC(year, month, day, hours + 5, minutes));
  const targetOffset = getEasternOffsetHours(approxUtc);
  return new Date(Date.UTC(year, month, day, hours - targetOffset, minutes));
}

export function parseInlineEventTime(title: string, now = new Date()): { startTime: Date; endTime: Date; hasInlineTime: boolean } {
  const months: Record<string, number> = {
    jan: 0, feb: 1, mar: 2, apr: 3, may: 4, jun: 5,
    jul: 6, aug: 7, sep: 8, oct: 9, nov: 10, dec: 11
  };
  const etNow = getEasternDateParts(now);

  // 1. Matches `@ Sep 16 7:10 PM`, `Nov 22, 7:10 PM`, `Oct 18 7:10PM`, `10/18, 7:10 PM`
  const matchWithMonth = title.match(/(?:@|\||-|\(|\[|\b)\s*(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec|\d{1,2}[\/-]\d{1,2})\.?(?:\s+(\d{1,2}))?,?\s+(\d{1,2}):(\d{2})\s*(AM|PM)?/i);
  if (matchWithMonth) {
    const monthPart = matchWithMonth[1].toLowerCase();
    const dayPart = matchWithMonth[2];
    let hours = parseInt(matchWithMonth[3], 10);
    const minutes = parseInt(matchWithMonth[4], 10);
    const ampm = matchWithMonth[5]?.toUpperCase();

    if (ampm === "PM" && hours < 12) hours += 12;
    else if (ampm === "AM" && hours === 12) hours = 0;
    else if (!ampm && hours >= 1 && hours <= 11) hours += 12;

    let month = etNow.month;
    let day = etNow.day;

    if (monthPart in months) {
      month = months[monthPart];
      if (dayPart) day = parseInt(dayPart, 10);
    } else if (monthPart.includes("/") || monthPart.includes("-")) {
      const [m, d] = monthPart.split(/[\/-]/).map(n => parseInt(n, 10));
      if (m > 0 && m <= 12) month = m - 1;
      if (d > 0 && d <= 31) day = d;
    }

    let year = etNow.year;
    if (etNow.month === 11 && month === 0) year += 1;
    else if (etNow.month === 0 && month === 11) year -= 1;

    const start = easternWallTimeToUtc(year, month, day, hours, minutes);
    const end = new Date(start.getTime() + DEFAULT_EVENT_DURATION_MS);
    return { startTime: start, endTime: end, hasInlineTime: true };
  }

  // 2. Matches `7:10 PM ET`, `(7:10 PM)`, `@ 7:10 PM`, `7:10PM`
  const matchTimeOnly = title.match(/(?:@|\(|\b)\s*(\d{1,2}):(\d{2})\s*(AM|PM)?\s*(?:ET|EDT|EST)?(?:\)|\b)/i);
  if (matchTimeOnly) {
    let hours = parseInt(matchTimeOnly[1], 10);
    const minutes = parseInt(matchTimeOnly[2], 10);
    const ampm = matchTimeOnly[3]?.toUpperCase();

    if (ampm === "PM" && hours < 12) hours += 12;
    else if (ampm === "AM" && hours === 12) hours = 0;
    else if (!ampm && hours >= 1 && hours <= 11) hours += 12;

    const start = easternWallTimeToUtc(etNow.year, etNow.month, etNow.day, hours, minutes);
    const end = new Date(start.getTime() + DEFAULT_EVENT_DURATION_MS);
    return { startTime: start, endTime: end, hasInlineTime: true };
  }

  // 3. Fallback when title does not state an explicit time: align start to Eastern Time for today
  const start = easternWallTimeToUtc(etNow.year, etNow.month, etNow.day, etNow.hour, 0);
  const end = new Date(start.getTime() + DEFAULT_EVENT_DURATION_MS);
  return { startTime: start, endTime: end, hasInlineTime: false };
}

function detectSportLeague(tvgId: string, groupTitle: string, title: string): string {
  const text = `${tvgId} ${groupTitle} ${title}`.toUpperCase();
  if (text.includes("MLB")) return "MLB";
  if (/\b(NFL|SUNDAY\s+TICKET|RED\s*ZONE|TNF|SNF|MNF|(?:THURSDAY|SUNDAY|MONDAY)\s+NIGHT\s+FOOTBALL)\b/.test(text)) return "NFL";
  if (text.includes("NBA")) return "NBA";
  if (text.includes("NCAA") || text.includes("NCAAF") || text.includes("COLLEGE FOOTBALL") || text.includes("CFB")) return "NCAA";
  if (text.includes("NHL")) return "NHL";
  if (text.includes("BOXING")) return "BOXING";
  if (text.includes("UFC")) return "UFC";
  if (text.includes("MLS")) return "MLS";
  if (text.includes("MMA") || text.includes("PFL")) return "MMA";
  if (text.includes("TENNIS") || text.includes("ATP") || text.includes("WTA") || text.includes("WIMBLEDON")) return "TENNIS";
  return "SPORTS";
}

const DEFAULT_EVENT_LOGOS: Record<string, string> = {
  MLB: "https://i.ibb.co/P0Gr6v6/mlb.png",
  NFL: "https://i.ibb.co/WNJnTdTH/nfl.png",
  UFC: "https://i.ibb.co/zW8RRPKF/specevent.png",
  BOXING: "https://i.ibb.co/zW8RRPKF/specevent.png"
};

// Named channels that keep their own scraped logo instead of the generic MLB default
const MLB_LOGO_EXCLUSIONS = ["MLB NETWORK", "STRIKE ZONE", "STRIKEZONE"];

function resolveEventLogoUrl(sportLeague: string, title: string, tvgName: string): string | null {
  const nameText = `${title} ${tvgName}`.toUpperCase();
  if (sportLeague === "MLB" && MLB_LOGO_EXCLUSIONS.some(exclusion => nameText.includes(exclusion))) {
    return null;
  }
  return DEFAULT_EVENT_LOGOS[sportLeague] ?? null;
}

function isDuplicateMainSportsNetwork(groupTitle: string, title: string, tvgId: string, tvgName = ""): boolean {
  const fullText = `${groupTitle} ${title} ${tvgId} ${tvgName}`.toUpperCase();
  return /\bNBA\s*(?:TV|TELEVISION)\b/.test(fullText) ||
         /\bMLB\s*(?:TV|NETWORK)\b/.test(fullText) ||
         /\bNFL\s*NETWORK\b/.test(fullText);
}

export function isLiveEventChannel(groupTitle: string, title: string, tvgId: string, tvgName = "", sportLeague = ""): boolean {
  const groupUpper = groupTitle.toUpperCase();
  const titleUpper = title.toUpperCase();
  const tvgIdUpper = tvgId.toUpperCase();
  const leagueUpper = sportLeague.toUpperCase();
  const fullText = `${leagueUpper} ${groupUpper} ${titleUpper} ${tvgIdUpper} ${tvgName.toUpperCase()}`;

  // 1. Strictly exclude DE (German) channels & non-US / foreign German feeds
  const isGerman = /\b(DE|DEUTSCHLAND|GERMANY)\b/i.test(groupUpper) ||
                   /\b(DE|DEUTSCHLAND|GERMANY)\b/i.test(tvgIdUpper) ||
                   /^(DE|GER):/i.test(titleUpper) ||
                   /\[DE\]|\(DE\)|\|DE\|/i.test(fullText);
  if (isGerman) return false;

  // 2. Exclude empty or unadvertised placeholder / offline feeds
  const isPlaceholder = /\b(WILL START SOON|OFFLINE|OFF-LINE|NO EVENT|STREAM UNAVAILABLE|TEST|EMPTY|FEED OFFLINE|STANDBY|CHANNEL UNAVAILABLE|TEMPORARILY OFFLINE|NOT AVAILABLE|NO BROADCAST|NO SIGNAL|STREAM DOWN|OFF AIR|SIGN OFF|CHANNEL OFFLINE|STREAMING SOON|EVENT ENDED|FEED DOWN|TBD)\b/i.test(fullText);
  if (isPlaceholder) return false;

  // 3. Linear sports networks already live in the main playlist and must never
  // be duplicated as temporary event channels.
  if (isDuplicateMainSportsNetwork(groupTitle, title, tvgId, tvgName)) return false;

  // 4. Auto-ingest only the approved US leagues and premium combat events.
  // Avoid generic "football" because that also catches unrelated international feeds.
  const isApprovedLeague = /\b(MLB|NBA|NFL|SUNDAY\s+TICKET|RED\s*ZONE|TNF|SNF|MNF|(?:THURSDAY|SUNDAY|MONDAY)\s+NIGHT\s+FOOTBALL|NHL|NCAA|NCAAF|CFB|COLLEGE\s+FOOTBALL|UFC|BOXING)\b/i.test(fullText);
  if (!isApprovedLeague) return false;

  // 5. Require event context rather than treating every league-branded stream
  // as a temporary game. Provider event groups and matchup titles both qualify.
  const isEventGroup = groupUpper.includes("EVENTS") || groupUpper.includes("PPV") || groupUpper.includes("SPORTS");
  const containsMatchup = /\b(vs\.?|@)\b/i.test(titleUpper) || /\b(vs\.?|@)\b/i.test(tvgIdUpper);

  return containsMatchup || isEventGroup;
}

function extractExtInfTitle(extInfLine: string): string {
  let inSingle = false;
  let inDouble = false;
  for (let i = 0; i < extInfLine.length; i++) {
    const ch = extInfLine[i];
    if (ch === '"' && !inSingle) inDouble = !inDouble;
    else if (ch === "'" && !inDouble) inSingle = !inSingle;
    else if (ch === "," && !inSingle && !inDouble) {
      return extInfLine.substring(i + 1).trim() || "Live Event";
    }
  }
  return "Live Event";
}

export function parseConMeM3u(m3uText: string): ParsedEventChannel[] {
  const lines = m3uText.split(/\r?\n/);
  const events: ParsedEventChannel[] = [];
  let pendingExtInf: string | null = null;

  for (const raw of lines) {
    const line = raw.trim();
    if (!line) continue;
    if (line.startsWith("#EXTINF:")) {
      pendingExtInf = line;
      continue;
    }
    if (line.startsWith("#") || !pendingExtInf) continue;

    const streamUrl = line;
    const tvgIdMatch = pendingExtInf.match(/tvg-id="([^"]+)"/i);
    const tvgNameMatch = pendingExtInf.match(/tvg-name="([^"]+)"/i);
    const groupTitleMatch = pendingExtInf.match(/group-title="([^"]+)"/i);
    const tvgLogoMatch = pendingExtInf.match(/tvg-logo="([^"]+)"/i);
    const title = extractExtInfTitle(pendingExtInf);

    const tvgId = tvgIdMatch ? tvgIdMatch[1] : `event.${events.length + 1}`;
    const tvgName = tvgNameMatch ? tvgNameMatch[1] : tvgId;
    const groupTitle = groupTitleMatch ? groupTitleMatch[1] : "Major League Sports (Events)";
    const scrapedLogoUrl = tvgLogoMatch ? tvgLogoMatch[1] : "";

    // Strictly filter: only ingest live event and live sports streams!
    if (!isLiveEventChannel(groupTitle, title, tvgId, tvgName)) {
      pendingExtInf = null;
      continue;
    }

    const parsedTimes = parseInlineEventTime(title);
    const sportLeague = detectSportLeague(tvgId, groupTitle, title);
    const logoUrl = resolveEventLogoUrl(sportLeague, title, tvgName) ?? scrapedLogoUrl;

    events.push({
      tvgId,
      tvgName,
      title,
      sportLeague,
      groupTitle,
      logoUrl,
      streamUrl,
      channelNumber: "",
      startTime: parsedTimes.startTime.toISOString(),
      endTime: parsedTimes.endTime.toISOString(),
      hasInlineTime: parsedTimes.hasInlineTime
    });

    pendingExtInf = null;
  }

  return assignCategoryChannelNumbers(events);
}

export interface EventChannelRanges {
  mode: "dashed" | "sequential";
  mlb: number;
  major: number;
  ppv: number;
}

export const DEFAULT_EVENT_CHANNEL_RANGES: EventChannelRanges = {
  mode: "dashed",
  mlb: 31,
  major: 30,
  ppv: 29
};

export function normalizeEventChannelRanges(raw: unknown): EventChannelRanges {
  const obj = (raw && typeof raw === "object") ? raw as Record<string, unknown> : {};
  const mode = String(obj.mode || "dashed").toLowerCase() === "sequential" ? "sequential" : "dashed";
  const clamp = (val: unknown, fallback: number): number => {
    const n = Number(val);
    if (!Number.isFinite(n)) return fallback;
    return Math.min(9999, Math.max(1, Math.round(n)));
  };
  return {
    mode,
    mlb: clamp(obj.mlb, DEFAULT_EVENT_CHANNEL_RANGES.mlb),
    major: clamp(obj.major, DEFAULT_EVENT_CHANNEL_RANGES.major),
    ppv: clamp(obj.ppv, DEFAULT_EVENT_CHANNEL_RANGES.ppv)
  };
}

export function formatEventChannelNumber(base: number, index: number, mode: "dashed" | "sequential"): string {
  if (mode === "sequential") {
    return String(base + index);
  }
  return `${base}-${String(index + 1).padStart(2, "0")}`;
}

async function loadEventChannelRanges(env: Env): Promise<EventChannelRanges> {
  try {
    const rows = await supabaseJson(
      env,
      "/rest/v1/hub_settings?key=eq.live_event_channel_ranges&select=value&limit=1"
    ) as Array<{ value?: unknown }>;
    if (Array.isArray(rows) && rows.length > 0 && rows[0]?.value) {
      return normalizeEventChannelRanges(rows[0].value);
    }
  } catch {
    // Table may not exist yet before migration 032 is applied; fall back safely to defaults.
  }
  return { ...DEFAULT_EVENT_CHANNEL_RANGES };
}

async function saveEventChannelRanges(env: Env, ranges: EventChannelRanges): Promise<EventChannelRanges> {
  const normalized = normalizeEventChannelRanges(ranges);
  await supabaseJson(env, "/rest/v1/hub_settings?on_conflict=key&select=key,value", {
    method: "POST",
    headers: { Prefer: "resolution=merge-duplicates,return=representation" },
    body: JSON.stringify({
      key: "live_event_channel_ranges",
      value: normalized,
      updated_at: new Date().toISOString()
    })
  });
  return normalized;
}

function getEventChannelTier(sportLeague: string, title: string, groupTitle: string, tvgId: string): "mlb" | "major" | "ppv" {
  const fullText = `${sportLeague} ${title} ${groupTitle} ${tvgId}`.toUpperCase();

  // Tier 1: MLB Events
  if (sportLeague === "MLB" || /\b(MLB|BASEBALL)\b/i.test(fullText)) {
    return "mlb";
  }

  // Tier 2: NBA, NFL, college football, and NHL events
  const isUSMajor = /\b(NBA|NFL|SUNDAY\s+TICKET|RED\s*ZONE|TNF|SNF|MNF|NCAA|NCAAF|CFB|COLLEGE\s*FOOTBALL|NHL)\b/i.test(fullText);
  if (isUSMajor || ["NBA", "NFL", "NCAA", "NHL"].includes(sportLeague)) {
    return "major";
  }

  // Tier 3: UFC, boxing, and manually selected PPV events
  return "ppv";
}

export function assignCategoryChannelNumbers(
  events: ParsedEventChannel[],
  ranges: EventChannelRanges = DEFAULT_EVENT_CHANNEL_RANGES
): ParsedEventChannel[] {
  const mlbEvents: ParsedEventChannel[] = [];
  const usMajorEvents: ParsedEventChannel[] = [];
  const ppvEvents: ParsedEventChannel[] = [];

  for (const item of events) {
    const tier = getEventChannelTier(item.sportLeague, item.title, item.groupTitle, item.tvgId);
    if (tier === "mlb") {
      mlbEvents.push(item);
    } else if (tier === "major") {
      usMajorEvents.push(item);
    } else {
      ppvEvents.push(item);
    }
  }

  const result: ParsedEventChannel[] = [];

  mlbEvents.sort((a, b) => new Date(a.startTime).getTime() - new Date(b.startTime).getTime());
  mlbEvents.forEach((item, idx) => {
    result.push({ ...item, channelNumber: formatEventChannelNumber(ranges.mlb, idx, ranges.mode) });
  });

  usMajorEvents.sort((a, b) => new Date(a.startTime).getTime() - new Date(b.startTime).getTime());
  usMajorEvents.forEach((item, idx) => {
    result.push({ ...item, channelNumber: formatEventChannelNumber(ranges.major, idx, ranges.mode) });
  });

  ppvEvents.sort((a, b) => new Date(a.startTime).getTime() - new Date(b.startTime).getTime());
  ppvEvents.forEach((item, idx) => {
    result.push({ ...item, channelNumber: formatEventChannelNumber(ranges.ppv, idx, ranges.mode) });
  });

  return sortEventChannels(result);
}

async function getEventChannelRangesHandler(request: Request, env: Env): Promise<Response> {
  await adminUser(request, env);
  const ranges = await loadEventChannelRanges(env);
  return json({ ok: true, ranges });
}

async function updateEventChannelRangesHandler(request: Request, env: Env): Promise<Response> {
  await adminUser(request, env);
  try {
    const body = await request.json().catch(() => ({})) as Record<string, unknown>;
    const normalized = normalizeEventChannelRanges(body);
    await saveEventChannelRanges(env, normalized);

    // Immediately renumber all existing auto-ingested live events while preserving manual overrides
    const rows = await supabaseJson(
      env,
      "/rest/v1/event_channels?select=id,tvg_id,title,sport_league,group_title,start_time,auto_ingested,channel_number"
    ) as Array<Record<string, unknown>>;

    const autoRows = (rows || []).filter((r) => r.auto_ingested !== false);
    const mlbRows: Array<Record<string, unknown>> = [];
    const majorRows: Array<Record<string, unknown>> = [];
    const ppvRows: Array<Record<string, unknown>> = [];

    for (const row of autoRows) {
      const tier = getEventChannelTier(
        String(row.sport_league || ""),
        String(row.title || ""),
        String(row.group_title || ""),
        String(row.tvg_id || "")
      );
      if (tier === "mlb") mlbRows.push(row);
      else if (tier === "major") majorRows.push(row);
      else ppvRows.push(row);
    }

    const byStart = (a: Record<string, unknown>, b: Record<string, unknown>) =>
      new Date(String(a.start_time || 0)).getTime() - new Date(String(b.start_time || 0)).getTime();
    mlbRows.sort(byStart);
    majorRows.sort(byStart);
    ppvRows.sort(byStart);

    const updates: Array<{ id: string; channelNumber: string }> = [];
    mlbRows.forEach((row, idx) => {
      const next = formatEventChannelNumber(normalized.mlb, idx, normalized.mode);
      if (String(row.channel_number || "") !== next) updates.push({ id: String(row.id), channelNumber: next });
    });
    majorRows.forEach((row, idx) => {
      const next = formatEventChannelNumber(normalized.major, idx, normalized.mode);
      if (String(row.channel_number || "") !== next) updates.push({ id: String(row.id), channelNumber: next });
    });
    ppvRows.forEach((row, idx) => {
      const next = formatEventChannelNumber(normalized.ppv, idx, normalized.mode);
      if (String(row.channel_number || "") !== next) updates.push({ id: String(row.id), channelNumber: next });
    });

    await Promise.all(updates.map(({ id, channelNumber }) =>
      supabaseJson(env, `/rest/v1/event_channels?id=eq.${encodeURIComponent(id)}`, {
        method: "PATCH",
        body: JSON.stringify({ channel_number: channelNumber, updated_at: new Date().toISOString() })
      })
    ));

    await pushConfigUpdateToAllDevices(env);
    return json({ ok: true, ranges: normalized, renumberedCount: updates.length });
  } catch (err) {
    return json({ ok: false, error: (err as Error).message }, 400);
  }
}

export interface ScheduledSportsGame {
  league: "NFL" | "NBA" | "MLB" | "NHL" | "NCAA";
  gameId: string;
  shortName: string;
  name: string;
  awayTokens: string[];
  homeTokens: string[];
  startTime: string;
  endTime: string;
  state: "in" | "pre" | "post";
  broadcasts: string[];
}

export interface EspnScheduleSnapshot {
  games: ScheduledSportsGame[];
  verifiedLeagues: Set<ScheduledSportsGame["league"]>;
}

const ESPN_SCOREBOARD_FEEDS: Array<{ league: ScheduledSportsGame["league"]; url: string; durationMs: number }> = [
  { league: "NFL", url: "https://site.api.espn.com/apis/site/v2/sports/football/nfl/scoreboard", durationMs: 3.5 * 60 * 60 * 1000 },
  { league: "NBA", url: "https://site.api.espn.com/apis/site/v2/sports/basketball/nba/scoreboard", durationMs: 3 * 60 * 60 * 1000 },
  { league: "MLB", url: "https://site.api.espn.com/apis/site/v2/sports/baseball/mlb/scoreboard", durationMs: 3.5 * 60 * 60 * 1000 },
  { league: "NHL", url: "https://site.api.espn.com/apis/site/v2/sports/hockey/nhl/scoreboard", durationMs: 3 * 60 * 60 * 1000 },
  { league: "NCAA", url: "https://site.api.espn.com/apis/site/v2/sports/football/college-football/scoreboard", durationMs: 3.5 * 60 * 60 * 1000 }
];

function extractTeamTokens(team: Record<string, unknown> | undefined): string[] {
  if (!team) return [];
  const raw = [
    team.displayName,
    team.shortDisplayName,
    team.name,
    team.location,
    team.abbreviation
  ];
  const tokens = new Set<string>();
  for (const val of raw) {
    const cleaned = String(val || "").trim().toUpperCase();
    if (cleaned.length >= 2) tokens.add(cleaned);
  }
  return Array.from(tokens);
}

export async function fetchEspnSportsSchedules(): Promise<EspnScheduleSnapshot> {
  const verifiedLeagues = new Set<ScheduledSportsGame["league"]>();
  const results = await Promise.allSettled(
    ESPN_SCOREBOARD_FEEDS.map(async (feed) => {
      const controller = new AbortController();
      const timer = setTimeout(() => controller.abort(), 4500);
      try {
        const res = await fetch(feed.url, {
          signal: controller.signal,
          headers: { "user-agent": "GlzHub/2.2" }
        });
        if (!res.ok) return { league: feed.league, ok: false, games: [] as ScheduledSportsGame[] };
        const data = await res.json() as { events?: Array<Record<string, unknown>> };
        const games: ScheduledSportsGame[] = [];
        for (const ev of data.events || []) {
          const dateStr = String(ev.date || "").trim();
          const startMs = Date.parse(dateStr);
          if (!Number.isFinite(startMs)) continue;
          const status = ev.status as { type?: { state?: string } } | undefined;
          const rawState = String(status?.type?.state || "pre").toLowerCase();
          const state: "in" | "pre" | "post" = rawState === "in" ? "in" : rawState === "post" ? "post" : "pre";
          const comp = Array.isArray(ev.competitions) ? ev.competitions[0] as Record<string, unknown> : undefined;
          const competitors = Array.isArray(comp?.competitors) ? comp.competitors as Array<Record<string, unknown>> : [];
          const homeComp = competitors.find((c) => c.homeAway === "home") ?? competitors[0];
          const awayComp = competitors.find((c) => c.homeAway === "away") ?? competitors[1];
          const homeTokens = extractTeamTokens(homeComp?.team as Record<string, unknown> | undefined);
          const awayTokens = extractTeamTokens(awayComp?.team as Record<string, unknown> | undefined);
          if (homeTokens.length === 0 || awayTokens.length === 0) continue;
          const broadcasts: string[] = [];
          if (Array.isArray(comp?.broadcasts)) {
            for (const b of comp.broadcasts as Array<{ names?: string[] }>) {
              if (Array.isArray(b.names)) broadcasts.push(...b.names.map(String));
            }
          }
          games.push({
            league: feed.league,
            gameId: `${feed.league}:${String(ev.id || ev.shortName || startMs)}`,
            shortName: String(ev.shortName || ""),
            name: String(ev.name || ev.shortName || ""),
            awayTokens,
            homeTokens,
            startTime: new Date(startMs).toISOString(),
            endTime: new Date(startMs + feed.durationMs).toISOString(),
            state,
            broadcasts
          });
        }
        return { league: feed.league, ok: true, games };
      } catch {
        return { league: feed.league, ok: false, games: [] as ScheduledSportsGame[] };
      } finally {
        clearTimeout(timer);
      }
    })
  );

  const games: ScheduledSportsGame[] = [];
  for (const r of results) {
    if (r.status === "fulfilled" && r.value.ok) {
      verifiedLeagues.add(r.value.league);
      games.push(...r.value.games);
    }
  }
  return { games, verifiedLeagues };
}

export function isGenericNumberedPlaceholder(title: string): boolean {
  const t = title.trim();
  if (/^\(?((?:MLB|NBA|NFL|NHL|MLS|NCAA|NCAAF|ESPN|UFC|PPV)\s*#?\d{1,4})\)?(\s*\|.*)?$/i.test(t) &&
      !/\b(vs\.?|@)\b/i.test(t)) {
    return true;
  }
  // Reject far-future dummy placeholder timestamps (e.g. "(NBA 13) | (2098-12-31 08:00:01)")
  if (/\b209\d-\d{2}-\d{2}\b/.test(t)) return true;
  // Reject 24/7 linear channels and studio/pregame/highlight shows
  if (/\b24\/7\b/i.test(t)) return true;
  if (/\b(COUNTDOWN|SCOREBOARD|GAMEDAY|GAME\s+DAY|BIG\s+NOON\s+KICKOFF|PREGAME|POSTGAME|STUDIO\s+SHOW|REPLAY|ENCORE)\b/i.test(t)) {
    return true;
  }
  return false;
}

function tokenMatchesText(textUpper: string, token: string): boolean {
  if (token.length <= 3) {
    return new RegExp(`\\b${token.replace(/[.*+?^${}()|[\]\\]/g, "\\$&")}\\b`).test(textUpper);
  }
  return textUpper.includes(token);
}

function matchEventToSchedule(event: ParsedEventChannel, schedules: ScheduledSportsGame[]): ScheduledSportsGame | null {
  if (schedules.length === 0) return null;
  // For multi-game bulletin titles like "NHL: PIT vs. DAL • CHI vs. VAN", evaluate the primary matchup only
  const primaryTitle = event.title.split("•")[0].trim();
  const textUpper = `${primaryTitle} ${event.tvgName}`.toUpperCase();
  const league = event.sportLeague.toUpperCase();
  for (const game of schedules) {
    if (league !== "SPORTS" && league !== game.league) continue;
    const awayHit = game.awayTokens.some((tok) => tokenMatchesText(textUpper, tok));
    const homeHit = game.homeTokens.some((tok) => tokenMatchesText(textUpper, tok));
    if (awayHit && homeHit) return game;
  }
  return null;
}

/**
 * Strictly verifies provider live event channels against official ESPN game schedules:
 * - Drops empty numbered/2098 placeholders, 24/7 linear feeds, and studio shows.
 * - For leagues with a live ESPN scoreboard (NFL, NBA, MLB, NHL, NCAA), rejects any
 *   stale or mismatched provider channel that does NOT match an active/upcoming real game.
 * - Drops completed ("post") games and games more than 24h in the future.
 * - Deduplicates alternate arena feeds for the same verified game (keeping one clean entry).
 * - Sorts LIVE NOW ("in") games first, then upcoming ("pre") games chronologically.
 */
export function applyLiveSchedulesToEvents(
  events: ParsedEventChannel[],
  snapshot: EspnScheduleSnapshot | ScheduledSportsGame[],
  nowMs = Date.now()
): ParsedEventChannel[] {
  const schedules = Array.isArray(snapshot) ? snapshot : snapshot.games;
  const verifiedLeagues = Array.isArray(snapshot)
    ? new Set(snapshot.map((g) => g.league))
    : snapshot.verifiedLeagues;

  const enriched: Array<{ item: ParsedEventChannel; priority: number; startMs: number; gameKey: string | null }> = [];
  const staleCutoffMs = nowMs - 6 * 60 * 60 * 1000;
  const futureCutoffMs = nowMs + 24 * 60 * 60 * 1000;

  for (const item of events) {
    if (isGenericNumberedPlaceholder(item.title)) continue;

    const leagueUpper = item.sportLeague.toUpperCase() as ScheduledSportsGame["league"];
    const matched = matchEventToSchedule(item, schedules);

    if (matched) {
      // Drop games ESPN already marked final
      if (matched.state === "post") continue;
      const startMs = Date.parse(matched.startTime);
      // Drop games scheduled more than 24h out so Live Events stays focused on today/tonight
      if (matched.state === "pre" && Number.isFinite(startMs) && startMs > futureCutoffMs) continue;

      enriched.push({
        item: {
          ...item,
          sportLeague: matched.league,
          title: `${matched.league}: ${matched.name}`,
          startTime: matched.startTime,
          endTime: matched.endTime,
          hasInlineTime: true
        },
        priority: matched.state === "in" ? 0 : 1,
        startMs: Number.isFinite(startMs) ? startMs : nowMs,
        gameKey: matched.gameId
      });
    } else {
      // STRICT VERIFICATION: If ESPN gave us a live schedule for this league, reject any
      // unverified/stale provider matchup (e.g. yesterday's game still stuck on nba.011.us)
      if (verifiedLeagues.has(leagueUpper)) continue;

      const startMs = Date.parse(item.startTime);
      // Drop stale dated events from previous days (e.g. Nov 22 leftovers)
      if (item.hasInlineTime && Number.isFinite(startMs) && startMs < staleCutoffMs) continue;
      enriched.push({
        item,
        priority: 2,
        startMs: Number.isFinite(startMs) ? startMs : nowMs,
        gameKey: null
      });
    }
  }

  enriched.sort((a, b) => {
    if (a.priority !== b.priority) return a.priority - b.priority;
    return a.startMs - b.startMs;
  });

  // Deduplicate multiple provider feeds pointing to the exact same verified ESPN game
  const seenGames = new Set<string>();
  const deduped: ParsedEventChannel[] = [];
  for (const entry of enriched) {
    if (entry.gameKey) {
      if (seenGames.has(entry.gameKey)) continue;
      seenGames.add(entry.gameKey);
    }
    deduped.push(entry.item);
  }

  return deduped;
}

async function listEventChannels(request: Request, env: Env): Promise<Response> {
  await adminUser(request, env);
  const rows = await supabaseJson(env,
    "/rest/v1/event_channels?select=*"
  ) as Record<string, unknown>[];
  const visibleRows = (rows || []).filter((event) => event.auto_ingested !== true || isLiveEventChannel(
    String(event.group_title || ""),
    String(event.title || ""),
    String(event.tvg_id || ""),
    String(event.tvg_name || ""),
    String(event.sport_league || "")
  ));
  return json({ events: sortEventChannels(visibleRows) });
}

async function saveIngestedEventChannels(
  env: Env,
  renumbered: ParsedEventChannel[],
  defaultPreBufferHours = 0.5,
  defaultPostBufferHours = 0.5
): Promise<unknown> {
  const safeDefaultPre = clampEventBufferHours(defaultPreBufferHours, 0.5);
  const safeDefaultPost = clampEventBufferHours(defaultPostBufferHours, 0.5);
  const existingRows = await supabaseJson(env,
    "/rest/v1/event_channels?select=id,tvg_id,status,pre_buffer_hours,post_buffer_hours,start_time,end_time,channel_number,auto_ingested"
  ).catch(() => []) as Record<string, unknown>[];

  const existingMap = new Map<string, Record<string, unknown>>();
  if (Array.isArray(existingRows)) {
    for (const row of existingRows) {
      if (row.tvg_id && row.id) existingMap.set(String(row.tvg_id), row);
    }
  }

  const nowIso = new Date().toISOString();
  const toUpdate: { id: string; body: Record<string, unknown> }[] = [];
  const toInsert: Record<string, unknown>[] = [];

  for (const item of renumbered) {
    const existing = existingMap.get(item.tvgId);
    let startTime = item.startTime;
    let endTime = item.endTime;
    let preBufferHours = safeDefaultPre;
    let postBufferHours = safeDefaultPost;
    let status = "active";
    let channelNumber = item.channelNumber;
    let autoIngested = true;

    if (existing) {
      if (typeof existing.status === "string" && existing.status) {
        status = existing.status;
      }
      if (Number.isFinite(Number(existing.pre_buffer_hours))) {
        preBufferHours = Number(existing.pre_buffer_hours);
      }
      if (Number.isFinite(Number(existing.post_buffer_hours))) {
        postBufferHours = Number(existing.post_buffer_hours);
      }
      if (typeof existing.channel_number === "string" && existing.channel_number.trim()) {
        channelNumber = existing.channel_number;
      }
      if (existing.auto_ingested === false) {
        autoIngested = false;
      }

      const existingStartStr = typeof existing.start_time === "string" ? existing.start_time : "";
      const existingEndStr = typeof existing.end_time === "string" ? existing.end_time : "";
      const existingStartMs = existingStartStr ? new Date(existingStartStr).getTime() : NaN;
      const existingEndMs = existingEndStr ? new Date(existingEndStr).getTime() : NaN;
      const parsedEndMs = new Date(item.endTime).getTime();

      if (item.hasInlineTime === false) {
        // Branch 3 (no inline time): preserve existing start/end so cron does not roll window forward indefinitely.
        if (Number.isFinite(existingStartMs)) startTime = existingStartStr;
        if (Number.isFinite(existingEndMs)) endTime = existingEndStr;
      } else if (Number.isFinite(existingEndMs)) {
        const hasCustomDuration = Number.isFinite(existingStartMs) &&
          Math.abs((existingEndMs - existingStartMs) - DEFAULT_EVENT_DURATION_MS) > 60_000;
        if (hasCustomDuration || (Number.isFinite(parsedEndMs) && existingEndMs > parsedEndMs)) {
          endTime = existingEndStr;
        }
      }
    }

    const payload = {
      tvg_id: item.tvgId,
      tvg_name: item.tvgName,
      title: item.title,
      sport_league: item.sportLeague,
      group_title: item.groupTitle,
      logo_url: item.logoUrl,
      stream_url: item.streamUrl,
      channel_number: channelNumber,
      start_time: startTime,
      end_time: endTime,
      pre_buffer_hours: preBufferHours,
      post_buffer_hours: postBufferHours,
      status,
      auto_ingested: autoIngested,
      updated_at: nowIso
    };

    if (existing?.id) {
      toUpdate.push({ id: String(existing.id), body: payload });
    } else {
      toInsert.push(payload);
    }
  }

  // 1. Try fast PostgREST bulk upsert (if unique constraint exists)
  const fullPayload = [...toUpdate.map(u => u.body), ...toInsert];
  try {
    return await supabaseJson(env, "/rest/v1/event_channels?on_conflict=tvg_id&select=*", {
      method: "POST",
      headers: { prefer: "resolution=merge-duplicates,return=representation" },
      body: JSON.stringify(fullPayload)
    });
  } catch (_err) {
    // 2. Fail-safe fallback: perform explicit PATCH for existing rows and POST for new rows
    const results: unknown[] = [];
    if (toUpdate.length > 0) {
      await Promise.all(toUpdate.map(async ({ id, body }) => {
        const res = await supabaseJson(env, `/rest/v1/event_channels?id=eq.${id}&select=*`, {
          method: "PATCH",
          headers: { prefer: "return=representation" },
          body: JSON.stringify(body)
        }).catch(() => null);
        if (res && Array.isArray(res)) results.push(...res);
      }));
    }
    if (toInsert.length > 0) {
      const res = await supabaseJson(env, "/rest/v1/event_channels?select=*", {
        method: "POST",
        headers: { prefer: "return=representation" },
        body: JSON.stringify(toInsert)
      }).catch(() => null);
      if (res && Array.isArray(res)) results.push(...res);
    }
    return results;
  }
}

async function pruneAutoIngestedEventChannels(env: Env, retainedTvgIds: Set<string>): Promise<void> {
  const existingRows = await supabaseJson(env,
    "/rest/v1/event_channels?auto_ingested=eq.true&select=id,tvg_id"
  ).catch(() => []) as Record<string, unknown>[];

  const staleIds = existingRows
    .filter((row) => !retainedTvgIds.has(String(row.tvg_id || "")))
    .map((row) => String(row.id || ""))
    .filter(Boolean);

  await Promise.all(staleIds.map((id) =>
    supabaseJson(env, `/rest/v1/event_channels?id=eq.${encodeURIComponent(id)}`, {
      method: "DELETE"
    }).catch((error) => console.error(`Could not prune stale event channel ${id}:`, error))
  ));
}

async function ingestEventChannels(request: Request, env: Env): Promise<Response> {
  await adminUser(request, env);
  try {
    const bodyData = await request.json().catch(() => ({})) as Record<string, unknown>;
    const providerUrl = typeof bodyData.url === "string" && bodyData.url.startsWith("http")
      ? bodyData.url
      : "https://starlite.best/api/list/mygbb8/167848";
    const defaultPreBufferHours = clampEventBufferHours(bodyData.preBufferHours, 0.5);
    const defaultPostBufferHours = clampEventBufferHours(bodyData.postBufferHours, 0.5);

    const response = await fetch(providerUrl, {
      headers: {
        "user-agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
      }
    });
    if (!response.ok) throw new Error(`Provider feed returned HTTP status ${response.status}`);
    const text = await response.text();
    const parsed = parseConMeM3u(text);
    const scheduleSnapshot = await fetchEspnSportsSchedules().catch(() => ({ games: [], verifiedLeagues: new Set<ScheduledSportsGame["league"]>() }));
    const scheduled = applyLiveSchedulesToEvents(parsed, scheduleSnapshot);

    if (scheduled.length === 0) {
      await pruneAutoIngestedEventChannels(env, new Set());
      await pushConfigUpdateToAllDevices(env);
      return json({ ok: true, ingestedCount: 0, scheduleGamesFound: scheduleSnapshot.games.length, events: [] });
    }

    // Deduplicate by tvgId in memory to prevent Postgres payload conflict errors
    const uniqueMap = new Map<string, typeof scheduled[0]>();
    for (const item of scheduled) {
      if (!uniqueMap.has(item.tvgId)) {
        uniqueMap.set(item.tvgId, item);
      }
    }
    const deduplicated = Array.from(uniqueMap.values());
    const ranges = await loadEventChannelRanges(env);
    const renumbered = assignCategoryChannelNumbers(deduplicated, ranges);

    const result = await saveIngestedEventChannels(env, renumbered, defaultPreBufferHours, defaultPostBufferHours);
    await pruneAutoIngestedEventChannels(env, new Set(renumbered.map((item) => item.tvgId)));
    await pushConfigUpdateToAllDevices(env);
    return json({ ok: true, ingestedCount: deduplicated.length, scheduleGamesFound: scheduleSnapshot.games.length, events: result });
  } catch (err) {
    return json({ ok: false, error: (err as Error).message }, 400);
  }
}

export function parseAllProviderStreams(m3uText: string): ParsedEventChannel[] {
  const lines = m3uText.split(/\r?\n/);
  const events: ParsedEventChannel[] = [];
  let pendingExtInf: string | null = null;

  for (const raw of lines) {
    const line = raw.trim();
    if (!line) continue;
    if (line.startsWith("#EXTINF:")) {
      pendingExtInf = line;
      continue;
    }
    if (line.startsWith("#") || !pendingExtInf) continue;

    const streamUrl = line;
    const tvgIdMatch = pendingExtInf.match(/tvg-id="([^"]+)"/i);
    const tvgNameMatch = pendingExtInf.match(/tvg-name="([^"]+)"/i);
    const groupTitleMatch = pendingExtInf.match(/group-title="([^"]+)"/i);
    const tvgLogoMatch = pendingExtInf.match(/tvg-logo="([^"]+)"/i);
    const title = extractExtInfTitle(pendingExtInf);

    const tvgId = tvgIdMatch ? tvgIdMatch[1] : `event.${events.length + 1}`;
    const tvgName = tvgNameMatch ? tvgNameMatch[1] : tvgId;
    const groupTitle = groupTitleMatch ? groupTitleMatch[1] : "Major League Sports (Events)";
    const scrapedLogoUrl = tvgLogoMatch ? tvgLogoMatch[1] : "";

    const fullText = `${groupTitle} ${title} ${tvgId} ${tvgName}`.toUpperCase();
    const isGerman = /\b(DE|DEUTSCHLAND|GERMANY)\b/i.test(fullText) || /^(DE|GER):/i.test(title);
    if (isGerman || isDuplicateMainSportsNetwork(groupTitle, title, tvgId, tvgName)) {
      pendingExtInf = null;
      continue;
    }

    const parsedTimes = parseInlineEventTime(title);
    const sportLeague = detectSportLeague(tvgId, groupTitle, title);
    const logoUrl = resolveEventLogoUrl(sportLeague, title, tvgName) ?? scrapedLogoUrl;

    events.push({
      tvgId,
      tvgName,
      title,
      sportLeague,
      groupTitle,
      logoUrl,
      streamUrl,
      channelNumber: "",
      startTime: parsedTimes.startTime.toISOString(),
      endTime: parsedTimes.endTime.toISOString(),
      hasInlineTime: parsedTimes.hasInlineTime
    });

    pendingExtInf = null;
  }

  return assignCategoryChannelNumbers(events);
}

async function fetchProviderFeed(request: Request, env: Env): Promise<Response> {
  await adminUser(request, env);
  const response = await fetch("https://starlite.best/api/list/mygbb8/167848", {
    headers: {
      "user-agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    }
  });
  if (!response.ok) throw new Error(`Provider feed returned HTTP status ${response.status}`);
  const text = await response.text();
  const allParsed = parseAllProviderStreams(text);

  const existing = await supabaseJson(env, "/rest/v1/event_channels?select=tvg_id").catch(() => []) as Record<string, unknown>[];
  const existingSet = new Set((existing || []).map(row => String(row.tvg_id)));

  const streams = allParsed.map(item => ({
    ...item,
    alreadyInjected: existingSet.has(item.tvgId)
  }));

  return json({ ok: true, count: streams.length, streams });
}

async function injectSingleStream(request: Request, env: Env): Promise<Response> {
  await adminUser(request, env);
  const input = await body(request);
  const stream = input.stream as ParsedEventChannel;
  if (!stream || !stream.title || !stream.streamUrl) {
    throw new Error("Invalid stream payload");
  }

  if (!stream.channelNumber) {
    const ranges = await loadEventChannelRanges(env);
    const tier = getEventChannelTier(stream.sportLeague || "SPORTS", stream.title, stream.groupTitle || "", stream.tvgId || "");
    const base = tier === "mlb" ? ranges.mlb : tier === "major" ? ranges.major : ranges.ppv;
    stream.channelNumber = formatEventChannelNumber(base, 0, ranges.mode);
  }

  const preBufferHours = clampEventBufferHours(input.preBufferHours, 0.5);
  const postBufferHours = clampEventBufferHours(input.postBufferHours, 0.5);

  const payload = {
    tvg_id: stream.tvgId,
    title: stream.title,
    sport_league: stream.sportLeague || "SPORTS",
    group_title: stream.groupTitle || "Major League Sports (Events)",
    logo_url: stream.logoUrl || null,
    stream_url: stream.streamUrl,
    channel_number: stream.channelNumber,
    start_time: stream.startTime || new Date().toISOString(),
    end_time: stream.endTime || new Date(Date.now() + 3 * 3600_000).toISOString(),
    pre_buffer_hours: preBufferHours,
    post_buffer_hours: postBufferHours,
    status: "active",
    auto_ingested: false,
    is_online: true,
    updated_at: new Date().toISOString()
  };

  const rows = await supabaseJson(env, "/rest/v1/event_channels?on_conflict=tvg_id&select=*", {
    method: "POST",
    headers: { prefer: "resolution=merge-duplicates,return=representation" },
    body: JSON.stringify([payload])
  }).catch(async () => {
    return await supabaseJson(env, "/rest/v1/event_channels?select=*", {
      method: "POST",
      headers: { prefer: "return=representation" },
      body: JSON.stringify([payload])
    });
  }) as Record<string, unknown>[];

  await pushConfigUpdateToAllDevices(env);
  return json({ ok: true, event: rows[0] || payload });
}

async function createEventChannel(request: Request, env: Env): Promise<Response> {
  await adminUser(request, env);
  const input = await body(request);
  const title = requiredString(input.title, "title", 180);
  const streamUrl = requiredString(input.streamUrl, "streamUrl", 2048);
  const backupStreamUrl = optionalString(input.backupStreamUrl, "backupStreamUrl", 2048);
  const tvgId = optionalString(input.tvgId, "tvgId", 120) || `custom.${Date.now()}`;
  const sportLeague = optionalString(input.sportLeague, "sportLeague", 40) || "SPORTS";
  const groupTitle = optionalString(input.groupTitle, "groupTitle", 120) || "Major League Sports (Events)";
  const logoUrl = optionalString(input.logoUrl, "logoUrl", 2048);
  let channelNumber = optionalString(input.channelNumber, "channelNumber", 20);
  if (!channelNumber) {
    const ranges = await loadEventChannelRanges(env);
    const tier = getEventChannelTier(sportLeague, title, groupTitle, tvgId);
    const base = tier === "mlb" ? ranges.mlb : tier === "major" ? ranges.major : ranges.ppv;
    channelNumber = formatEventChannelNumber(base, 0, ranges.mode);
  }
  const startTime = optionalString(input.startTime, "startTime", 60) || new Date().toISOString();
  const endTime = optionalString(input.endTime, "endTime", 60) || new Date(Date.now() + 3 * 3600_000).toISOString();
  const preBufferHours = clampEventBufferHours(input.preBufferHours, 0.5);
  const postBufferHours = clampEventBufferHours(input.postBufferHours, 0.5);

  const insertBody: Record<string, unknown> = {
    tvg_id: tvgId,
    title,
    sport_league: sportLeague,
    group_title: groupTitle,
    logo_url: logoUrl,
    stream_url: streamUrl,
    channel_number: channelNumber,
    start_time: startTime,
    end_time: endTime,
    pre_buffer_hours: preBufferHours,
    post_buffer_hours: postBufferHours,
    status: "active",
    auto_ingested: false,
    updated_at: new Date().toISOString()
  };
  if (backupStreamUrl) insertBody.backup_stream_url = backupStreamUrl;

  const rows = await supabaseJson(env, "/rest/v1/event_channels?select=*", {
    method: "POST",
    headers: { prefer: "return=representation" },
    body: JSON.stringify(insertBody)
  }).catch(async (err) => {
    if (!("backup_stream_url" in insertBody)) throw err;
    const { backup_stream_url: _omitted, ...fallbackBody } = insertBody;
    return await supabaseJson(env, "/rest/v1/event_channels?select=*", {
      method: "POST",
      headers: { prefer: "return=representation" },
      body: JSON.stringify(fallbackBody)
    });
  }) as Record<string, unknown>[];

  await pushConfigUpdateToAllDevices(env);
  return json({ event: rows[0] }, 201);
}

async function updateEventChannel(request: Request, env: Env, eventId: string): Promise<Response> {
  await adminUser(request, env);
  const input = await body(request);
  const updates: Record<string, unknown> = { updated_at: new Date().toISOString() };
  if (typeof input.title === "string") updates.title = input.title.trim();
  if (typeof input.channelNumber === "string") updates.channel_number = input.channelNumber.trim();
  if (typeof input.sportLeague === "string") updates.sport_league = input.sportLeague.trim() || "SPORTS";
  if (typeof input.groupTitle === "string") updates.group_title = input.groupTitle.trim() || "Major League Sports (Events)";
  if (typeof input.streamUrl === "string") updates.stream_url = requiredString(input.streamUrl, "streamUrl", 2048);
  if (input.backupStreamUrl !== undefined) updates.backup_stream_url = optionalString(input.backupStreamUrl, "backupStreamUrl", 2048);
  if (input.logoUrl !== undefined) updates.logo_url = optionalString(input.logoUrl, "logoUrl", 2048);
  if (typeof input.startTime === "string") updates.start_time = input.startTime;
  if (typeof input.endTime === "string") updates.end_time = input.endTime;
  if (typeof input.preBufferHours === "number") updates.pre_buffer_hours = clampEventBufferHours(input.preBufferHours, 0.5);
  if (typeof input.postBufferHours === "number") updates.post_buffer_hours = clampEventBufferHours(input.postBufferHours, 0.5);
  if (typeof input.status === "string" && ["scheduled", "active", "expired", "disabled"].includes(input.status)) {
    updates.status = input.status;
  }

  const rows = await supabaseJson(env,
    `/rest/v1/event_channels?id=eq.${encodeURIComponent(eventId)}&select=*`,
    {
      method: "PATCH",
      headers: { prefer: "return=representation" },
      body: JSON.stringify(updates)
    }
  ).catch(async (err) => {
    if (!("backup_stream_url" in updates)) throw err;
    const { backup_stream_url: _omitted, ...fallbackUpdates } = updates;
    return await supabaseJson(env,
      `/rest/v1/event_channels?id=eq.${encodeURIComponent(eventId)}&select=*`,
      {
        method: "PATCH",
        headers: { prefer: "return=representation" },
        body: JSON.stringify(fallbackUpdates)
      }
    );
  }) as Record<string, unknown>[];

  await pushConfigUpdateToAllDevices(env);
  return json({ event: rows[0] });
}

async function deleteEventChannel(request: Request, env: Env, eventId: string): Promise<Response> {
  await adminUser(request, env);
  await supabaseJson(env, `/rest/v1/event_channels?id=eq.${encodeURIComponent(eventId)}`, {
    method: "DELETE"
  });
  await pushConfigUpdateToAllDevices(env);
  return json({ ok: true });
}

function formatExternalEventTitle(event: Record<string, unknown>): string {
  const rawTitle = String(event.title || "Live Sports Event").replace(/[\r\n]+/g, " ").trim();
  const league = String(event.sport_league || "").replace(/[\r\n]+/g, " ").trim();
  if (!league) return rawTitle;
  const upperTitle = rawTitle.toUpperCase();
  const upperLeague = league.toUpperCase();
  if (upperTitle.startsWith(upperLeague)) return rawTitle;
  return `${league}: ${rawTitle}`;
}

function buildM3uDocument(options: {
  playlists: Record<string, unknown>[];
  eventChannels: Record<string, unknown>[] | null;
  includeEvents?: boolean;
  externalEventTitles?: boolean;
  fallbackEpgUrl?: string;
  shouldIncludeItem?: (item: Record<string, unknown>) => boolean;
}): { m3uContent: string; channelCount: number; activeEventsCount: number; headerEpgUrl: string } {
  const {
    playlists,
    eventChannels,
    includeEvents = true,
    externalEventTitles = false,
    fallbackEpgUrl = "https://play.glztech.com/epg.xml.gz",
    shouldIncludeItem
  } = options;
  const cleanText = (value: unknown): string => String(value ?? "").replace(/[\r\n]+/g, " ").trim();
  const cleanAttribute = (value: unknown): string => cleanText(value).replace(/"/g, "'");

  const firstPlaylistEpg = playlists.find((pl) => typeof pl.epg_url === "string" && pl.epg_url.trim())?.epg_url;
  const headerEpgUrl = typeof firstPlaylistEpg === "string" && firstPlaylistEpg.trim()
    ? cleanAttribute(firstPlaylistEpg)
    : cleanAttribute(fallbackEpgUrl);
  let m3uContent = `#EXTM3U x-tvg-url="${headerEpgUrl}"\n\n`;
  let channelCount = 0;

  const parsePlaylistChannelNumber = (raw: unknown): [number, number] | null => {
    const str = String(raw ?? "").trim();
    if (!str) return null;
    const match = str.match(/^(\d+)(?:\s*[-._:]\s*(\d+))?/);
    if (!match) return null;
    const major = parseInt(match[1], 10);
    const minor = match[2] !== undefined ? parseInt(match[2], 10) : -1;
    return [major, minor];
  };
  const comparePlaylistItemsByChannelNumber = (a: Record<string, unknown>, b: Record<string, unknown>): number => {
    const metaA = (a.metadata && typeof a.metadata === "object") ? a.metadata as Record<string, unknown> : {};
    const metaB = (b.metadata && typeof b.metadata === "object") ? b.metadata as Record<string, unknown> : {};
    const keyA = parsePlaylistChannelNumber(metaA.tvg_chno ?? metaA.tvgChno);
    const keyB = parsePlaylistChannelNumber(metaB.tvg_chno ?? metaB.tvgChno);
    if (keyA && keyB) {
      if (keyA[0] !== keyB[0]) return keyA[0] - keyB[0];
      if (keyA[1] !== keyB[1]) return keyA[1] - keyB[1];
    } else if (keyA) {
      return -1;
    } else if (keyB) {
      return 1;
    }
    const posDiff = Number(a.position || 0) - Number(b.position || 0);
    if (posDiff !== 0) return posDiff;
    return String(a.title || "").localeCompare(String(b.title || ""), undefined, { numeric: true, sensitivity: "base" });
  };

  for (const pl of playlists) {
    const groupTitle = cleanAttribute(pl.title || "TV");
    const items = [...((pl.playlist_items as Record<string, unknown>[]) || [])];
    items.sort(comparePlaylistItemsByChannelNumber);

    for (const item of items) {
      const title = cleanText(item.title || "Untitled Channel");
      const duration = Number(item.duration_seconds || -1);
      const mediaUrl = String(item.media_url || "");
      const metadata = (item.metadata && typeof item.metadata === "object") ? item.metadata as Record<string, unknown> : {};
      if (metadata.hidden === true || metadata.hidden === "true") continue;
      if (shouldIncludeItem && !shouldIncludeItem(item)) continue;

      const tvgId = metadata.tvg_id || metadata.tvgId ? ` tvg-id="${cleanAttribute(metadata.tvg_id || metadata.tvgId)}"` : "";
      const tvgChno = metadata.tvg_chno || metadata.tvgChno ? ` tvg-chno="${cleanAttribute(metadata.tvg_chno || metadata.tvgChno)}"` : "";
      const callsignVal = cleanAttribute(metadata.callsign || metadata.callSign || metadata.x_callsign || "");
      const xCallsign = callsignVal ? ` x-callsign="${callsignVal}"` : "";
      const tvgLogo = metadata.tvg_logo || metadata.tvgLogo || pl.artwork_url ? ` tvg-logo="${cleanAttribute(metadata.tvg_logo || metadata.tvgLogo || pl.artwork_url)}"` : "";
      const isRadio = metadata.radio === true || metadata.radio === "true" ? ' radio="true"' : "";

      const channelGroup = cleanAttribute(metadata.group || groupTitle);
      m3uContent += `#EXTINF:${duration}${tvgId}${tvgChno}${xCallsign}${tvgLogo}${isRadio} group-title="${channelGroup}",${title}\n${mediaUrl}\n\n`;
      channelCount++;
    }
  }

  let activeEventsCount = 0;
  // Inject active temporary event channels (within start - pre_buffer to end + post_buffer)
  if (includeEvents && Array.isArray(eventChannels)) {
    const sortedEvents = sortEventChannels(eventChannels);
    const now = Date.now();
    let activeIndex = 1;
    for (const event of sortedEvents) {
      if (!isEventActiveAndValid(event, now)) continue;
      if (event.auto_ingested === true && !isLiveEventChannel(
        String(event.group_title || ""),
        String(event.title || ""),
        String(event.tvg_id || ""),
        String(event.tvg_name || ""),
        String(event.sport_league || "")
      )) continue;
      const { url: mediaUrl } = resolveEventDeliveryStreamUrl(event);
      if (!mediaUrl) continue;
      const channelDisplayName = externalEventTitles
        ? cleanText(formatExternalEventTitle(event))
        : "SPORTS PPV";
      const tvgIdVal = String(event.tvg_id || `event.channel.${activeIndex}`);
      const tvgId = ` tvg-id="${cleanAttribute(tvgIdVal)}"`;
      const tvgName = ` tvg-name="${cleanAttribute(channelDisplayName)}"`;
      const chnoValue = String(event.channel_number || `30-${String(activeIndex).padStart(2, '0')}`);
      const tvgChno = ` tvg-chno="${cleanAttribute(chnoValue)}"`;
      const tvgLogo = event.logo_url ? ` tvg-logo="${cleanAttribute(event.logo_url)}"` : "";
      const channelGroup = cleanAttribute(event.group_title || "Major League Sports (Events)");
      const eventTitleAttr = ` x-event-title="${cleanAttribute(event.title || "Live Sports Event")}"`;
      const eventLeagueAttr = ` x-event-league="${cleanAttribute(event.sport_league || "SPORTS")}"`;
      const { startMs: gameStartMs, endMs: gameEndMs } = resolveEventWindow(event, now);
      const eventStartAttr = ` x-event-start="${Math.round(gameStartMs)}"`;
      const eventEndAttr = ` x-event-end="${Math.round(gameEndMs)}"`;
      m3uContent += `#EXTINF:-1${tvgId}${tvgName}${tvgChno}${tvgLogo}${eventTitleAttr}${eventLeagueAttr}${eventStartAttr}${eventEndAttr} group-title="${channelGroup}",${channelDisplayName}\n${mediaUrl}\n\n`;
      activeIndex++;
      activeEventsCount++;
    }
  }

  return { m3uContent, channelCount, activeEventsCount, headerEpgUrl };
}

async function getDeviceM3UPlaylist(request: Request, env: Env): Promise<Response> {
  const device = await deviceForToken(request, env);

  let group: Record<string, unknown> | null = null;
  if (device.box_group_id) {
    const groups = await supabaseJson(env, `/rest/v1/box_groups?id=eq.${encodeURIComponent(String(device.box_group_id))}&owner_id=eq.${device.owner_id}&select=id,playlist_id,default_channel_policy`) as Record<string, unknown>[];
    group = groups[0] ?? null;
  }
  const effectivePlaylistId = device.assigned_playlist_id || group?.playlist_id || null;
  const useGroupPolicy = Boolean(group && (!device.assigned_playlist_id || String(device.assigned_playlist_id) === String(group.playlist_id)));
  const playlistQuery = effectivePlaylistId
    ? `/rest/v1/playlists?id=eq.${encodeURIComponent(String(effectivePlaylistId))}&owner_id=eq.${device.owner_id}&select=*,playlist_items(*)`
    : null;

  const targetFilters = [`and(target_type.eq.device,target_id.eq.${device.id})`];
  if (group?.id) targetFilters.push(`and(target_type.eq.group,target_id.eq.${group.id})`);
  const [playlists, rules, eventChannels] = await Promise.all([
    playlistQuery
      ? (supabaseJson(env, playlistQuery) as Promise<Record<string, unknown>[]>)
      : Promise.resolve([] as Record<string, unknown>[]),
    supabaseJson(env,
      `/rest/v1/channel_policy_rules?owner_id=eq.${device.owner_id}&or=(${targetFilters.join(',')})&select=target_type,playlist_item_id,decision`
    ) as Promise<Record<string, unknown>[]>,
    supabaseJson(env,
      `/rest/v1/event_channels?status=neq.disabled&select=*`
    ).catch(() => null) as Promise<Record<string, unknown>[] | null>
  ]);
  const groupRules = new Map(rules.filter((rule) => rule.target_type === 'group').map((rule) => [String(rule.playlist_item_id), String(rule.decision)]));
  const deviceRules = new Map(rules.filter((rule) => rule.target_type === 'device').map((rule) => [String(rule.playlist_item_id), String(rule.decision)]));
  const deviceMode = String(device.channel_policy_mode || 'inherit');

  const { m3uContent } = buildM3uDocument({
    playlists,
    eventChannels,
    includeEvents: true,
    externalEventTitles: false,
    shouldIncludeItem: (item) => {
      const decision = deviceRules.get(String(item.id))
        ?? (deviceMode !== 'inherit' ? deviceMode : undefined)
        ?? (useGroupPolicy ? groupRules.get(String(item.id)) : undefined)
        ?? String(useGroupPolicy ? (group?.default_channel_policy || 'allow') : 'allow');
      return decision !== 'block';
    }
  });

  const etag = `"${await sha256(m3uContent)}"`;
  if (request.headers.get("if-none-match") === etag) {
    return new Response(null, {
      status: 304,
      headers: {
        "content-type": "audio/x-mpegurl; charset=utf-8",
        "etag": etag,
        "cache-control": "private, no-cache"
      }
    });
  }

  return new Response(m3uContent, {
    status: 200,
    headers: {
      "content-type": "audio/x-mpegurl; charset=utf-8",
      "etag": etag,
      "cache-control": "private, no-cache"
    }
  });
}

async function resolveExternalExportData(
  env: Env,
  origin: string,
  ownerId: string,
  playlistId: string | null,
  includeEvents: boolean
) {
  const playlistQuery = playlistId
    ? `/rest/v1/playlists?id=eq.${encodeURIComponent(playlistId)}&owner_id=eq.${encodeURIComponent(ownerId)}&select=*,playlist_items(*)`
    : `/rest/v1/playlists?owner_id=eq.${encodeURIComponent(ownerId)}&target_app=in.(tv,both)&is_published=eq.true&select=*,playlist_items(*)&order=created_at.asc`;

  const [playlists, eventChannels, guides] = await Promise.all([
    supabaseJson(env, playlistQuery) as Promise<Record<string, unknown>[]>,
    includeEvents
      ? (supabaseJson(env, `/rest/v1/event_channels?status=neq.disabled&select=*`).catch(() => null) as Promise<Record<string, unknown>[] | null>)
      : Promise.resolve(null),
    supabaseJson(env, `/rest/v1/epg_guides?owner_id=eq.${encodeURIComponent(ownerId)}&select=playlist_id`).catch(() => []) as Promise<Record<string, unknown>[]>
  ]);

  const managedGuideIds = new Set((guides || []).map((g) => String(g.playlist_id || "")));
  const firstManagedPlaylist = playlists.find((pl) => managedGuideIds.has(String(pl.id || "")));
  const fallbackEpgUrl = firstManagedPlaylist
    ? `${origin}/api/v1/guides/${encodeURIComponent(String(firstManagedPlaylist.id))}.xml.gz`
    : "https://play.glztech.com/epg.xml.gz";

  const built = buildM3uDocument({
    playlists,
    eventChannels,
    includeEvents,
    externalEventTitles: true,
    fallbackEpgUrl
  });

  return { playlists, ...built };
}

async function createExternalM3uUrl(request: Request, env: Env): Promise<Response> {
  const user = await adminUser(request, env);
  const input = await body(request).catch(() => ({} as Record<string, unknown>));
  const playlistId = optionalString(input.playlistId ?? input.playlist_id, "playlistId", 80);
  const includeEvents = input.includeEvents !== false;

  let playlistTitle = "All Published TV Playlists";
  if (playlistId) {
    const owned = await ownedPlaylist(request, env, playlistId);
    playlistTitle = String(owned.playlist.title || "TV Playlist");
  }

  const origin = new URL(request.url).origin;
  const token = await signExportM3uToken(env, {
    v: 1,
    ownerId: user.id,
    playlistId,
    includeEvents
  });
  const data = await resolveExternalExportData(env, origin, user.id, playlistId, includeEvents);

  return json({
    url: `${origin}/api/v1/export/m3u/${token}.m3u`,
    epgUrl: data.headerEpgUrl,
    scope: playlistId ? "playlist" : "working",
    playlistId,
    playlistTitle,
    includeEvents,
    channelCount: data.channelCount,
    activeEventsCount: data.activeEventsCount
  });
}

async function getExternalM3UPlaylist(request: Request, env: Env, token: string): Promise<Response> {
  const payload = await verifyExportM3uToken(env, token);
  if (!payload) return json({ error: "Invalid or expired M3U export URL." }, 404);

  const origin = new URL(request.url).origin;
  const { playlists, m3uContent } = await resolveExternalExportData(
    env,
    origin,
    payload.ownerId,
    payload.playlistId,
    payload.includeEvents
  );
  if (payload.playlistId && playlists.length === 0) {
    return json({ error: "Playlist not found." }, 404);
  }

  const filename = payload.playlistId && playlists[0]?.title
    ? `${String(playlists[0].title).replace(/[^a-z0-9]+/gi, "-").replace(/^-|-$/g, "").toLowerCase() || "glz-tv"}-live.m3u`
    : "glz-tv-live.m3u";
  const etag = `"${await sha256(m3uContent)}"`;
  const headers: Record<string, string> = {
    "content-type": "audio/x-mpegurl; charset=utf-8",
    "content-disposition": `inline; filename="${filename}"`,
    "etag": etag,
    "cache-control": "no-cache",
    "access-control-allow-origin": "*"
  };

  if (request.headers.get("if-none-match") === etag) {
    return new Response(null, { status: 304, headers });
  }
  if (request.method === "HEAD") {
    return new Response(null, { status: 200, headers });
  }
  return new Response(m3uContent, { status: 200, headers });
}

// Return a bounded JSON guide instead of making older Roku TVs inflate XMLTV.
async function getRokuGuide(request: Request, env: Env, ctx: ExecutionContext): Promise<Response> {
  const device = await deviceForToken(request, env);
  // Reuse the exact managed lineup so device/group policies apply to guide access.
  const m3uText = await (await getDeviceM3UPlaylist(request, env)).text();
  const lineup = lineupChannels(m3uText);
  const selected = new URL(request.url).searchParams.get("channel") || "";
  if (selected && !lineup.some(c => c.id === selected || c.id.toLowerCase() === selected.toLowerCase())) {
    return json({ error: "Channel not assigned to this device." }, 404);
  }
  const canonicalSelected = selected
    ? (lineup.find(c => c.id === selected || c.id.toLowerCase() === selected.toLowerCase())?.id || selected)
    : "";
  const { epgUrl, effectivePlaylistId } = await deviceSources(request, env, device);
  const m3uEpgUrl = /#EXTM3U[^\r\n]*?\bx-tvg-url=["']([^"']+)["']/i.exec(m3uText)?.[1]?.trim() || "";
  const origin = new URL(request.url).origin;
  const sourceUrl = typeof epgUrl === "string" && epgUrl.trim()
    ? epgUrl.trim()
    : (m3uEpgUrl || "");
  const urls = parseEpgSourceUrls(sourceUrl).slice(0, 4);
  if (!urls.length && effectivePlaylistId) {
    urls.push(`${origin}/api/v1/guides/${effectivePlaylistId}.xml`);
  }
  if (!urls.length) urls.push("https://play.glztech.com/epg.xml.gz");

  let xml = "", failures = 0;
  // Cache decompressed guides briefly; no device bearer token is sent upstream.
  const sourceHeaders = device.request_headers && typeof device.request_headers === "object" ? device.request_headers as Record<string,string> : {};
  for (const url of urls) {
    const cacheId = await sha256(url + JSON.stringify(sourceHeaders));
    const cacheKey = new Request(`${origin}/__internal/roku-guide/${cacheId}`);
    try {
      const cached = await caches.default.match(cacheKey);
      let part = "";
      if (cached) {
        part = await cached.text();
      } else {
        const local = new URL(url).origin === origin ? new URL(url).pathname.match(/^\/api\/v1\/guides\/([0-9a-f-]+)\.xml(?:\.gz)?$/i) : null;
        const source = local ? await exportManagedGuide(request, env, ctx, local[1], false, false, String(device.owner_id || "")) : await fetch(url, { headers: { ...sourceHeaders, "user-agent":"GlzHub-RokuGuide/1.0", accept:"application/xml,text/xml,application/gzip,*/*" }, signal: AbortSignal.timeout(15000) });
        if (!source.ok) throw new Error("Guide unavailable");
        part = await xmlTextFromResponse(source);
        if (part.length + xml.length > MAX_XMLTV_BYTES || !/<tv(?:\s|>)/i.test(part)) throw new Error("Invalid guide");
        ctx.waitUntil(caches.default.put(cacheKey, new Response(part, {headers:{"content-type":"application/xml", "cache-control":"max-age=120"}})).catch(()=>undefined));
      }
      if (part.length + xml.length > MAX_XMLTV_BYTES) throw new Error("Guide too large");
      xml += part;
    } catch { failures++; }
  }

  const nowSec = Math.floor(Date.now() / 1000);
  let guide = projectGuide(xml, lineup, nowSec, canonicalSelected);
  const hasAnyListings = (g: ReturnType<typeof projectGuide>) =>
    Object.values(g.summaries).some((s) => Boolean(s.now || s.next));

  // Fallback to owner's saved managed epg_guides row if configured URL(s) failed or yielded no active listings
  if (!hasAnyListings(guide) && device.owner_id) {
    try {
      const ownerId = String(device.owner_id);
      const tryIds: string[] = [];
      if (effectivePlaylistId) tryIds.push(effectivePlaylistId);
      const ownerGuides = (await supabaseJson(
        env,
        `/rest/v1/epg_guides?owner_id=eq.${encodeURIComponent(ownerId)}&order=updated_at.desc&limit=1&select=playlist_id`
      ).catch(() => [])) as Record<string, unknown>[];
      if (ownerGuides[0]?.playlist_id) {
        const fid = String(ownerGuides[0].playlist_id);
        if (!tryIds.includes(fid)) tryIds.push(fid);
      }
      for (const pid of tryIds) {
        const fallbackResp = await exportManagedGuide(request, env, ctx, pid, false, false, ownerId);
        if (fallbackResp.ok) {
          const part = await xmlTextFromResponse(fallbackResp);
          if (part.includes("<programme") && part.length <= MAX_XMLTV_BYTES) {
            const candidate = projectGuide(part, lineup, nowSec, canonicalSelected);
            if (hasAnyListings(candidate)) {
              guide = candidate;
              failures = 0;
              break;
            }
          }
        }
      }
    } catch {}
  }

  const guideError = [guide.guideError, failures ? "Some EPG sources could not load. Check the playlist's guide URL and try Refresh." : null].filter(Boolean).join(" ") || null;
  return json({ ...guide, guideError });
}

async function getDeviceRadioStreams(request: Request, env: Env): Promise<Response> {
  const device = await deviceForToken(request, env);
  const rows = await supabaseJson(
    env,
    `/rest/v1/radio_stations?owner_id=eq.${device.owner_id}&is_active=eq.true&select=station_code,name,genre,stream_url,logo_url,epg_channel_id,bitrate,request_headers&order=station_code.asc`
  ) as Record<string, unknown>[];
  return radioCatalogResponse(request, rows.map(publicRadioStation), "private, no-cache");
}

async function route(request: Request, env: Env, ctx: ExecutionContext): Promise<Response> {
  const url = new URL(request.url);
  const path = url.pathname;
  const tvHost = isTvHostname(url.hostname);
  const webTvDeps: WebTvDeps = {
    supabaseJson,
    sha256,
    randomText,
    json: (data, status = 200, extraHeaders = {}) => json(data as JsonValue, status, extraHeaders),
    readBody: body
  };

  // Viewer domain tv.glztech.com can never access GLZ Hub admin endpoints
  if (tvHost && path.startsWith("/api/v1/admin/")) {
    return json({ error: "Admin API is disabled on tv.glztech.com." }, 403);
  }

  if (path === "/api/health") return json({ ok: true, service: "glzhub", host: tvHost ? "tv" : "hub" });

  // Dedicated Viewer API for tv.glztech.com (Username + PIN / Magic Link sessions)
  if (path === "/api/v1/web/auth/login" && request.method === "POST") return webAuthLogin(request, env, webTvDeps);
  if (path === "/api/v1/web/auth/logout" && request.method === "POST") return webAuthLogout(request, env, webTvDeps);
  if (path === "/api/v1/web/bootstrap" && request.method === "GET") return webBootstrap(request, env, webTvDeps);
  if (path === "/api/v1/web/sync-state" && request.method === "GET") return webGetSyncState(request, env, webTvDeps);
  if (path === "/api/v1/web/sync-state" && (request.method === "PUT" || request.method === "PATCH")) return webPutSyncState(request, env, webTvDeps);
  if (path === "/api/v1/web/heartbeat" && request.method === "POST") return webHeartbeat(request, env, webTvDeps);
  if (path === "/api/v1/web/stream-lease" && (request.method === "POST" || request.method === "DELETE")) return webStreamLease(request, env, webTvDeps);
  if (path === "/api/v1/web/traffic" && request.method === "GET") return webTrafficFeed(request, env, webTvDeps);
  if (path === "/api/v1/web/news" && request.method === "GET") return webNewsFeed(request, env, webTvDeps);
  if (path === "/api/v1/web/flights" && request.method === "GET") return webFlightsFeed(request, env, webTvDeps);
  if (path === "/api/v1/web/stream" && (request.method === "GET" || request.method === "HEAD" || request.method === "OPTIONS")) {
    return webStreamProxy(request, env, webTvDeps);
  }
  if (path === "/api/v1/web/guide.xml" && request.method === "GET") {
    const { viewer } = await resolveWebSession(request, env, webTvDeps, true);
    const ownerId = String(viewer.owner_id);
    const playlistId = viewer.playlist_id ? String(viewer.playlist_id) : "";
    if (!playlistId) {
      return new Response("<?xml version=\"1.0\" encoding=\"UTF-8\"?><tv></tv>", { status: 200, headers: { "content-type": "application/xml; charset=utf-8" } });
    }
    const directGuide = await exportManagedGuide(request, env, ctx, playlistId, false, false, ownerId);
    if (directGuide.status !== 404) return directGuide;
    const ownerGuides = (await supabaseJson(
      env,
      `/rest/v1/epg_guides?owner_id=eq.${encodeURIComponent(ownerId)}&order=updated_at.desc&limit=1&select=playlist_id`
    ).catch(() => [])) as Record<string, unknown>[];
    const fallbackPlaylistId = ownerGuides[0]?.playlist_id ? String(ownerGuides[0].playlist_id) : "";
    if (fallbackPlaylistId) {
      return exportManagedGuide(request, env, ctx, fallbackPlaylistId, false, false, ownerId);
    }
    return new Response("<?xml version=\"1.0\" encoding=\"UTF-8\"?><tv></tv>", { status: 200, headers: { "content-type": "application/xml; charset=utf-8" } });
  }
  if (path === "/api/v1/radio/stations" && request.method === "GET") return publicRadioCatalog(request, env);
  const publicGuide = path.match(/^\/api\/v1\/guides\/([0-9a-f-]+)\.xml(\.gz)?$/i);
  if (publicGuide && request.method === "GET") return exportManagedGuide(request, env, ctx, publicGuide[1], Boolean(publicGuide[2]));
  const externalM3u = path.match(/^\/api\/v1\/export\/m3u\/([A-Za-z0-9_-]+\.[A-Za-z0-9_-]+)(?:\.m3u8?)?$/i);
  if (externalM3u && (request.method === "GET" || request.method === "HEAD")) {
    return getExternalM3UPlaylist(request, env, externalM3u[1]);
  }
  if (path === "/api/v1/public-config") {
    return json({ supabaseUrl: env.SUPABASE_URL, publishableKey: env.SUPABASE_PUBLISHABLE_KEY, coordinatedGuide: guideWriteEnabled(env) });
  }
  if (path === "/api/v1/enrollment" && request.method === "POST") return enroll(request, env);
  if (path === "/api/v1/enrollment/claim" && request.method === "POST") return claimEnrollment(request, env);
  if (path === "/api/v1/admin/enrollments" && request.method === "GET") return listNearbyEnrollments(request, env);
  if (path === "/api/v1/admin/devices" && request.method === "GET") return listDevices(request, env);
  if (path === "/api/v1/admin/streams" && request.method === "GET") {
    const user = await adminUser(request, env);
    return json(await streamUsageReport(supabaseJson, env, user.id) as unknown as JsonValue);
  }
  if (path === "/api/v1/admin/devices/sync-all" && request.method === "POST") return syncAllDevices(request, env);
  if (path === "/api/v1/admin/box-groups" && request.method === "GET") return listBoxGroups(request, env);
  if (path === "/api/v1/admin/box-groups" && request.method === "POST") return createBoxGroup(request, env);
  if (path === "/api/v1/admin/sites" && request.method === "GET") return listSites(request, env);
  if (path === "/api/v1/admin/sites" && request.method === "POST") return createSite(request, env);
  if (path === "/api/v1/admin/apps" && request.method === "GET") return listApps(request, env);
  if (path === "/api/v1/admin/apps" && request.method === "POST") return createApp(request, env);
  const adminApp = path.match(/^\/api\/v1\/admin\/apps\/([0-9a-f-]+)$/i);
  if (adminApp && request.method === "PATCH") return updateApp(request, env, adminApp[1]);
  if (adminApp && request.method === "DELETE") return deleteApp(request, env, adminApp[1]);
  if (path === "/api/v1/admin/guest-experience" && request.method === "GET") return getGuestExperience(request, env);
  if (path === "/api/v1/admin/guest-experience" && request.method === "PATCH") return updateGuestExperience(request, env);
  const adminDevice = path.match(/^\/api\/v1\/admin\/devices\/([0-9a-f-]+)$/i);
  if (adminDevice && request.method === "PATCH") return updateDevice(request, env, adminDevice[1]);
  if (adminDevice && request.method === "DELETE") return unpairDevice(request, env, adminDevice[1]);
  const forceRefresh = path.match(/^\/api\/v1\/admin\/devices\/([0-9a-f-]+)\/force-refresh$/i);
  if (forceRefresh && request.method === "POST") return forceRefreshDevice(request, env, forceRefresh[1]);
  const checkUpdate = path.match(/^\/api\/v1\/admin\/devices\/([0-9a-f-]+)\/check-update$/i);
  if (checkUpdate && request.method === "POST") return checkUpdateDevice(request, env, checkUpdate[1]);
  const updateNow = path.match(/^\/api\/v1\/admin\/devices\/([0-9a-f-]+)\/update-now$/i);
  if (updateNow && request.method === "POST") return checkUpdateDevice(request, env, updateNow[1], true);
  if (path === "/api/v1/admin/devices/update-all" && request.method === "POST") return updateAllDevices(request, env);
  const adminGroup = path.match(/^\/api\/v1\/admin\/box-groups\/([0-9a-f-]+)$/i);
  if (adminGroup && request.method === "PATCH") return updateBoxGroup(request, env, adminGroup[1]);
  if (adminGroup && request.method === "DELETE") return deleteBoxGroup(request, env, adminGroup[1]);
  const policy = path.match(/^\/api\/v1\/admin\/channel-policy\/(group|device)\/([0-9a-f-]+)$/i);
  if (policy && (request.method === "GET" || request.method === "PUT")) return channelPolicy(request, env, policy[1].toLowerCase(), policy[2]);
  const adminSite = path.match(/^\/api\/v1\/admin\/sites\/([0-9a-f-]+)$/i);
  if (adminSite && request.method === "PATCH") return updateSite(request, env, adminSite[1]);
  if (adminSite && request.method === "DELETE") return deleteSite(request, env, adminSite[1]);
  const install = path.match(/^\/api\/v1\/admin\/devices\/([0-9a-f-]+)\/commands$/i);
  if (install && request.method === "POST") return queueInstall(request, env, install[1]);
  if (path === "/api/v1/devices/config" && request.method === "GET") return deviceConfig(request, env);
  if (path === "/api/v1/devices/sync-state" && request.method === "GET") {
    const device = await deviceForToken(request, env);
    const syncState = await readSubscriberSyncState(
      supabaseJson,
      env,
      String(device.owner_id),
      device.site_id ? String(device.site_id) : null
    );
    return json({ syncState });
  }
  if (path === "/api/v1/devices/sync-state" && (request.method === "PUT" || request.method === "PATCH")) {
    const device = await deviceForToken(request, env);
    const patch = await body(request);
    const syncState = await upsertSubscriberSyncState(
      supabaseJson,
      env,
      String(device.owner_id),
      device.site_id ? String(device.site_id) : null,
      patch
    );
    return json({ syncState });
  }
  if (path === "/api/v1/devices/playlist.m3u" && request.method === "GET") return getDeviceM3UPlaylist(request, env);
  if (path === "/api/v1/devices/guide" && request.method === "GET") return getRokuGuide(request, env, ctx);
  if (path === "/api/v1/devices/radio-streams" && request.method === "GET") return getDeviceRadioStreams(request, env);
  if (path === "/api/v1/devices/commands" && request.method === "GET") return pendingCommands(request, env);
  const result = path.match(/^\/api\/v1\/devices\/commands\/([0-9a-f-]+)\/result$/i);
  if (result && request.method === "POST") return commandResult(request, env, result[1]);
  if (path === "/api/v1/devices/heartbeat" && request.method === "POST") return heartbeat(request, env);
  if (path === "/api/v1/devices/problems" && request.method === "POST") return deviceProblems(request, env);
  if (path === "/api/v1/admin/problems" && request.method === "GET") return listProblems(request, env);
  if (path === "/api/v1/admin/problems" && request.method === "DELETE") return clearProblems(request, env);
  if (path === "/api/v1/devices/ticker" && request.method === "GET") return deviceTickerFeeds(request, env);
  if (path === "/api/v1/devices/flights" && request.method === "POST") return devicePostedFlights(request, env);
  // Radio Stations & Playlists API endpoints
  if (path === "/api/v1/admin/radio-stations" && request.method === "GET") return listRadioStations(request, env);
  if (path === "/api/v1/admin/radio-stations" && request.method === "POST") return createRadioStation(request, env);
  const adminRadio = path.match(/^\/api\/v1\/admin\/radio-stations\/([0-9a-f-]+)$/i);
  if (adminRadio && request.method === "PATCH") return updateRadioStation(request, env, adminRadio[1]);
  if (adminRadio && request.method === "DELETE") return deleteRadioStation(request, env, adminRadio[1]);

  // Live Event Channels API endpoints
  if (path === "/api/v1/admin/event-channels" && request.method === "GET") return listEventChannels(request, env);
  if (path === "/api/v1/admin/event-channels/provider-feed" && request.method === "GET") return fetchProviderFeed(request, env);
  if (path === "/api/v1/admin/event-channels/inject-single" && request.method === "POST") return injectSingleStream(request, env);
  if (path === "/api/v1/admin/event-channels/ranges" && request.method === "GET") return getEventChannelRangesHandler(request, env);
  if (path === "/api/v1/admin/event-channels/ranges" && request.method === "PUT") return updateEventChannelRangesHandler(request, env);
  if (path === "/api/v1/admin/event-channels/ingest" && request.method === "POST") return ingestEventChannels(request, env);
  if (path === "/api/v1/admin/event-channels/check-health" && request.method === "POST") return checkEventChannelsHealth(request, env);
  if (path === "/api/v1/admin/event-channels" && request.method === "POST") return createEventChannel(request, env);
  const adminEvent = path.match(/^\/api\/v1\/admin\/event-channels\/([0-9a-f-]+)$/i);
  if (adminEvent && request.method === "PATCH") return updateEventChannel(request, env, adminEvent[1]);
  if (adminEvent && request.method === "DELETE") return deleteEventChannel(request, env, adminEvent[1]);

  if (path === "/api/v1/admin/movies/metadata-search" && request.method === "GET") return searchMovieMetadata(request, env);
  if (path === "/api/v1/admin/movies/youtube-lookup" && request.method === "GET") return lookupYouTubeMovie(request, env);
  if (path === "/api/v1/admin/movies" && request.method === "GET") return listMovies(request, env);
  if (path === "/api/v1/admin/movies" && request.method === "POST") return createMovie(request, env);
  const adminMovie = path.match(/^\/api\/v1\/admin\/movies\/([0-9a-f-]+)$/i);
  if (adminMovie && request.method === "PATCH") return updateMovie(request, env, adminMovie[1]);
  if (adminMovie && request.method === "DELETE") return deleteMovie(request, env, adminMovie[1]);

  if (path === "/api/v1/admin/export-m3u-url" && request.method === "POST") return createExternalM3uUrl(request, env);
  if (path === "/api/v1/admin/wallpaper" && request.method === "POST") return uploadWallpaper(request, env, ctx);
  const wallpaper = path.match(/^\/media\/wallpapers\/([0-9a-f-]{36}\.(?:mp4|webm|jpg|png|webp))$/);
  if (wallpaper && (request.method === "GET" || request.method === "HEAD")) return serveWallpaper(request, env, wallpaper[1]);
  if (path === "/api/v1/admin/number-plan" && request.method === "GET") return getNumberPlanHandler(request, env);
  if (path === "/api/v1/admin/number-plan" && request.method === "PUT") return saveNumberPlanHandler(request, env);
  if (path === "/api/v1/admin/channel-group" && request.method === "POST") return setChannelGroupHandler(request, env);
  if (path === "/api/v1/admin/playlists" && request.method === "GET") return listPlaylists(request, env);
  if (path === "/api/v1/admin/epg/fetch" && request.method === "GET") return fetchGuidePreview(request, env);
  if (path === "/api/v1/admin/epg/proxy" && request.method === "GET") return proxyRawEpgStream(request, env);
  if (path === "/api/v1/admin/epg/publish-all" && request.method === "POST") return publishAllPlaylistsEpgHandler(request, env);
  if (path === "/api/v1/admin/playlists" && request.method === "POST") return createPlaylist(request, env);
  const adminPlaylist = path.match(/^\/api\/v1\/admin\/playlists\/([0-9a-f-]+)$/i);
  if (adminPlaylist && request.method === "GET") return getPlaylist(request, env, adminPlaylist[1]);
  if (adminPlaylist && request.method === "PATCH") return updatePlaylist(request, env, adminPlaylist[1]);
  if (adminPlaylist && request.method === "DELETE") return deletePlaylist(request, env, adminPlaylist[1]);
  const playlistDuplicate = path.match(/^\/api\/v1\/admin\/playlists\/([0-9a-f-]+)\/duplicate$/i);
  if (playlistDuplicate && request.method === "POST") return duplicatePlaylist(request, env, ctx, playlistDuplicate[1]);
  const playlistItems = path.match(/^\/api\/v1\/admin\/playlists\/([0-9a-f-]+)\/items$/i);
  if (playlistItems && request.method === "POST") return addPlaylistItem(request, env, ctx, playlistItems[1]);
  const bulkNumbering = path.match(/^\/api\/v1\/admin\/playlists\/([0-9a-f-]+)\/bulk-numbering$/i);
  if (bulkNumbering && request.method === "POST") return bulkPlaylistNumbering(request, env, ctx, bulkNumbering[1]);
  const playlistNumberPreview = path.match(/^\/api\/v1\/admin\/playlists\/([0-9a-f-]+)\/number-preview$/i);
  if (playlistNumberPreview && request.method === "POST") return previewPlaylistNumber(request, env, playlistNumberPreview[1]);
  const playlistImport = path.match(/^\/api\/v1\/admin\/playlists\/([0-9a-f-]+)\/import$/i);
  if (playlistImport && request.method === "POST") return importPlaylistItems(request, env, ctx, playlistImport[1]);
  const playlistReorder = path.match(/^\/api\/v1\/admin\/playlists\/([0-9a-f-]+)\/reorder$/i);
  if (playlistReorder && request.method === "PATCH") return reorderPlaylistItems(request, env, playlistReorder[1]);
  const playlistGuide = path.match(/^\/api\/v1\/admin\/playlists\/([0-9a-f-]+)\/guide$/i);
  if (playlistGuide && request.method === "GET") return getManagedGuide(request, env, playlistGuide[1]);
  if (playlistGuide && request.method === "PUT") return saveManagedGuide(request, env, playlistGuide[1]);
  const playlistGuideExport = path.match(/^\/api\/v1\/admin\/playlists\/([0-9a-f-]+)\/guide\.xml(\.gz)?$/i);
  if (playlistGuideExport && request.method === "GET") return exportManagedGuide(request, env, ctx, playlistGuideExport[1], Boolean(playlistGuideExport[2]), true);
  const reviewedDelivery = path.match(/^\/api\/v1\/admin\/playlists\/([0-9a-f-]+)\/delivery$/i);
  if (reviewedDelivery && (request.method === "GET" || request.method === "POST")) return playlistDelivery(request, env, reviewedDelivery[1]);
  if (path === "/api/v1/admin/delivery-scope" && request.method === "GET") return deliveryScope(request, env);
  const playlistPush = path.match(/^\/api\/v1\/admin\/playlists\/([0-9a-f-]+)\/push$/i);
  if (playlistPush && request.method === "POST") return pushPlaylist(request, env, ctx, playlistPush[1]);
  const playlistSyncPoolEpg = path.match(/^\/api\/v1\/admin\/playlists\/([0-9a-f-]+)\/sync-pool-epg$/i);
  if (playlistSyncPoolEpg && request.method === "POST") return syncPlaylistPoolEpgHandler(request, env, playlistSyncPoolEpg[1]);
  const playlistItemDelete = path.match(/^\/api\/v1\/admin\/playlists\/([0-9a-f-]+)\/items\/([0-9a-f-]+)$/i);
  if (playlistItemDelete && request.method === "PATCH") return updatePlaylistItem(request, env, ctx, playlistItemDelete[1], playlistItemDelete[2]);
  if (playlistItemDelete && request.method === "DELETE") return deletePlaylistItem(request, env, playlistItemDelete[1], playlistItemDelete[2]);

  if (path === "/api/v1/admin/channel-pool/sources" && request.method === "GET") return listPoolSourcesHandler(request, env);
  if (path === "/api/v1/admin/channel-pool/sources" && request.method === "PUT") return savePoolSourcesHandler(request, env);
  if (path === "/api/v1/admin/channel-pool/channels" && request.method === "GET") return listPoolChannelsHandler(request, env);
  if (path === "/api/v1/admin/channel-pool/add-to-playlists" && request.method === "POST") return addPoolChannelsToPlaylistsHandler(request, env, ctx);

  if (path === "/api/v1/admin/web-viewers" && request.method === "GET") {
    const user = await adminUser(request, env);
    return listWebViewers(user.id, env, webTvDeps);
  }
  if (path === "/api/v1/admin/web-viewers" && request.method === "POST") {
    const user = await adminUser(request, env);
    return createWebViewer(user.id, request, env, webTvDeps);
  }
  const adminWebViewer = path.match(/^\/api\/v1\/admin\/web-viewers\/([0-9a-f-]+)$/i);
  if (adminWebViewer && request.method === "PATCH") {
    const user = await adminUser(request, env);
    return updateWebViewer(user.id, adminWebViewer[1], request, env, webTvDeps);
  }
  if (adminWebViewer && request.method === "DELETE") {
    const user = await adminUser(request, env);
    return deleteWebViewer(user.id, adminWebViewer[1], env, webTvDeps);
  }
  const adminWebViewerRevoke = path.match(/^\/api\/v1\/admin\/web-viewers\/([0-9a-f-]+)\/revoke$/i);
  if (adminWebViewerRevoke && request.method === "POST") {
    const user = await adminUser(request, env);
    return revokeWebViewerSessions(user.id, adminWebViewerRevoke[1], env, webTvDeps);
  }

  if (path.startsWith("/api/")) return json({ error: "Not found." }, 404);
  if (tvHost) {
    const rewritten = rewriteTvAssetUrl(url);
    return env.ASSETS.fetch(new Request(rewritten.toString(), request));
  }
  return env.ASSETS.fetch(request);
}

export function computeEventChannelsFingerprint(rows: Record<string, unknown>[]): string {
  const normalized = rows
    .map((row) => ({
      tvg_id: String(row.tvg_id ?? ""),
      tvg_name: String(row.tvg_name ?? ""),
      title: String(row.title ?? ""),
      sport_league: String(row.sport_league ?? ""),
      group_title: String(row.group_title ?? ""),
      logo_url: String(row.logo_url ?? ""),
      stream_url: String(row.stream_url ?? ""),
      backup_stream_url: String(row.backup_stream_url ?? ""),
      channel_number: String(row.channel_number ?? ""),
      start_time: String(row.start_time ?? ""),
      end_time: String(row.end_time ?? ""),
      pre_buffer_hours: row.pre_buffer_hours ?? null,
      post_buffer_hours: row.post_buffer_hours ?? null,
      status: String(row.status ?? ""),
      is_online: row.is_online ?? null,
      auto_ingested: row.auto_ingested ?? null
    }))
    .sort((a, b) =>
      a.tvg_id.localeCompare(b.tvg_id)
      || a.channel_number.localeCompare(b.channel_number)
      || a.title.localeCompare(b.title)
    );
  return JSON.stringify(normalized);
}

async function pushConfigUpdateToAllDevices(
  env: Env,
  options: { syncMessage?: string; bumpForceRefresh?: boolean } = {}
): Promise<number> {
  try {
    const { syncMessage = "Auto-syncing live event guide", bumpForceRefresh = true } = options;
    const devices = await supabaseJson(env,
      "/rest/v1/devices?select=id,owner_id,config_version"
    ).catch(() => null) as Record<string, unknown>[] | null;

    if (!Array.isArray(devices) || devices.length === 0) return 0;

    const token = crypto.randomUUID();
    const pushedAt = new Date().toISOString();

    await Promise.all(devices.map((device) => {
      const patch: Record<string, unknown> = {
        config_version: Number(device.config_version || 0) + 1,
        sync_status: "queued",
        sync_progress: 0,
        sync_message: syncMessage,
        sync_updated_at: pushedAt
      };
      if (bumpForceRefresh) {
        patch.force_refresh_token = token;
      }
      return supabaseJson(env, `/rest/v1/devices?id=eq.${encodeURIComponent(String(device.id))}`, {
        method: "PATCH",
        body: JSON.stringify(patch)
      }).catch(() => undefined);
    }));

    return devices.length;
  } catch (err) {
    console.error("Failed to push config update to devices:", err);
    return 0;
  }
}

export async function performAutoIngestAndHealthCheck(
  env: Env
): Promise<{ ingested: number; online: number; offline: number; pushed: boolean }> {
  const beforeRows = await supabaseJson(env,
    `/rest/v1/event_channels?status=neq.disabled&select=*`
  ).catch(() => null) as Record<string, unknown>[] | null;
  const beforeFingerprint = Array.isArray(beforeRows) ? computeEventChannelsFingerprint(beforeRows) : null;

  let ingested = 0;
  try {
    const providerUrl = "https://starlite.best/api/list/mygbb8/167848";
    const response = await fetch(providerUrl, {
      headers: {
        "user-agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
      }
    });
    if (response.ok) {
      const text = await response.text();
      const parsed = parseConMeM3u(text);
      const scheduleSnapshot = await fetchEspnSportsSchedules().catch(() => ({ games: [], verifiedLeagues: new Set<ScheduledSportsGame["league"]>() }));
      const scheduled = applyLiveSchedulesToEvents(parsed, scheduleSnapshot);
      if (scheduled.length > 0) {
        const uniqueMap = new Map<string, typeof scheduled[0]>();
        for (const item of scheduled) {
          if (!uniqueMap.has(item.tvgId)) uniqueMap.set(item.tvgId, item);
        }
        const deduplicated = Array.from(uniqueMap.values());
        const ranges = await loadEventChannelRanges(env);
        const renumbered = assignCategoryChannelNumbers(deduplicated, ranges);
        await saveIngestedEventChannels(env, renumbered).catch((err) => console.error("Auto-ingest save error:", err));
        await pruneAutoIngestedEventChannels(env, new Set(renumbered.map((item) => item.tvgId)));
        ingested = deduplicated.length;
      } else {
        await pruneAutoIngestedEventChannels(env, new Set());
      }
    }
  } catch (err) {
    console.error("Auto-ingest background error:", err);
  }

  let online = 0;
  let offline = 0;
  let afterRows: Record<string, unknown>[] | null = null;
  try {
    const rows = await supabaseJson(env,
      `/rest/v1/event_channels?status=neq.disabled&select=*`
    ).catch(() => null) as Record<string, unknown>[] | null;
    afterRows = rows;
    if (Array.isArray(rows) && rows.length > 0) {
      const nowIso = new Date().toISOString();
      // Event streams come from the same provider account as live TV, so every probe briefly uses one of
      // its connections. Probe one at a time, and skip probing while live TV is close to the limit.
      const usageByOwner = new Map<string, { deviceStreams: number; webStreams: number; at: number }>();
      let skipped = 0;
      for (const row of rows) {
        // Event channels have no owner column today, so "" means usage across all owners.
        const ownerKey = String(row.owner_id || "");
        const cached = usageByOwner.get(ownerKey);
        if (!cached || Date.now() - cached.at > 30_000) {
          const usage = await ownerStreamUsage(supabaseJson, env, ownerKey).catch(() => null);
          usageByOwner.set(ownerKey, {
            deviceStreams: usage?.deviceStreams ?? 0,
            webStreams: usage?.webStreams ?? 0,
            at: Date.now()
          });
        }
        const usage = usageByOwner.get(ownerKey);
        if (usage && !canProbeStream(usage.deviceStreams, usage.webStreams)) {
          skipped++;
          continue;
        }
        await (async () => {
          const id = String(row.id);
          const previousOnline = row.is_online;
          const health = await checkEventRowHealth(row, 3500);
          if (health.effectiveOnline) online++; else offline++;
          row.is_online = health.isOnline;
          const patch: Record<string, unknown> = {
            is_online: health.isOnline,
            health_status: health.statusText,
            last_checked_at: nowIso
          };
          if (Boolean(previousOnline) !== Boolean(health.isOnline)) {
            patch.updated_at = nowIso;
          }
          await supabaseJson(env, `/rest/v1/event_channels?id=eq.${encodeURIComponent(id)}`, {
            method: "PATCH",
            body: JSON.stringify(patch)
          }).catch(() => undefined);
        })();
      }
      if (skipped) console.log(JSON.stringify({ event: "event_health_probes_skipped_near_stream_limit", skipped }));
    }
  } catch (err) {
    console.error("Auto health check background error:", err);
  }

  const afterFingerprint = Array.isArray(afterRows) ? computeEventChannelsFingerprint(afterRows) : null;
  const changed = beforeFingerprint !== afterFingerprint;

  // Only push fleet-wide config update when active event channels actually changed
  let pushed = false;
  if (changed) {
    await pushConfigUpdateToAllDevices(env);
    pushed = true;
  }

  return { ingested, online, offline, pushed };
}

export default {
  async fetch(request: Request, env: Env, ctx: ExecutionContext): Promise<Response> {
    try {
      return await route(request, env, ctx);
    } catch (error) {
      if (error instanceof Response) return error;
      if (error instanceof GuideWriteError) return json({ error: error.message }, error.status);
      console.error(error);
      const message = error instanceof Error ? error.message : "Unexpected error";
      const isInputError = message.startsWith("Invalid") || message.startsWith("Expected");
      const isPublishError = message.startsWith("EPG publish failed:");
      const status = isInputError ? 400 : isPublishError ? 502 : 500;
      return json({ error: status === 500 ? "Service unavailable." : message }, status);
    }
  },
  async scheduled(controller: ScheduledController, env: Env, ctx: ExecutionContext): Promise<void> {
    ctx.waitUntil((async () => {
      // The EPG sweep has its own cron so it gets a full CPU budget instead of sharing one with event sync.
      if (controller.cron === AUTO_EPG_CRON) {
        console.log("Running scheduled auto EPG publish sweep...");
        await performAutoEpgPublishSweep(env);
        return;
      }
      console.log("Running 15-minute scheduled event sync & stream health check...");
      await performAutoIngestAndHealthCheck(env);
    })());
  }
} satisfies ExportedHandler<Env>;
