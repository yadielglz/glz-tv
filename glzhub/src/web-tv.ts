import { expandMoviesForClients } from "./youtube";
import {
  emptySyncState,
  readSubscriberSyncState,
  upsertSubscriberSyncState
} from "./subscriber-sync";

export interface WebTvEnv {
  SUPABASE_URL: string;
  SUPABASE_SERVICE_ROLE_KEY?: string;
  SUPABASE_SECRET_KEY?: string;
}

export interface WebTvDeps {
  supabaseJson: (env: any, path: string, init?: RequestInit) => Promise<unknown>;
  sha256: (value: string) => Promise<string>;
  randomText: (length: number, alphabet: string) => string;
  json: (data: unknown, status?: number, extraHeaders?: Record<string, string>) => Response;
  readBody: (request: Request) => Promise<Record<string, unknown>>;
}

const TOKEN_ALPHABET = "abcdefghjkmnpqrstuvwxyz23456789";

export function isTvHostname(hostname: string): boolean {
  const h = hostname.toLowerCase();
  return h === "tv.glztech.com" || h === "tv.localhost";
}

export function rewriteTvAssetUrl(url: URL): URL {
  const next = new URL(url.toString());
  const p = next.pathname;
  if (p === "/" || p === "/index.html") {
    next.pathname = "/tv/index.html";
  } else if (p === "/manifest.json" || p === "/tv.css" || p === "/tv.js") {
    next.pathname = `/tv${p}`;
  } else if (!p.startsWith("/tv/") && !p.startsWith("/assets/") && p !== "/live-tv.js" && !p.includes(".")) {
    // Client-side route fallback on tv.glztech.com
    next.pathname = "/tv/index.html";
  }
  return next;
}

export function isAllowedUpstreamUrl(rawUrl: string): boolean {
  try {
    const u = new URL(rawUrl);
    if (u.protocol !== "http:" && u.protocol !== "https:") return false;
    const host = u.hostname.toLowerCase();
    if (
      host === "localhost" ||
      host === "127.0.0.1" ||
      host === "0.0.0.0" ||
      host === "::1" ||
      host.startsWith("10.") ||
      host.startsWith("192.168.") ||
      host.startsWith("169.254.") ||
      /^172\.(1[6-9]|2\d|3[0-1])\./.test(host) ||
      host.endsWith(".internal") ||
      host.endsWith(".local")
    ) {
      return false;
    }
    return true;
  } catch {
    return false;
  }
}

export function rewriteHlsManifest(
  manifestText: string,
  baseUrl: string,
  proxyPath: string,
  token: string
): string {
  const wrap = (uri: string): string => {
    const trimmed = uri.trim();
    if (!trimmed || trimmed.startsWith("data:")) return trimmed;
    let resolved = trimmed;
    try {
      resolved = new URL(trimmed, baseUrl).toString();
    } catch {
      return trimmed;
    }
    return `${proxyPath}?token=${encodeURIComponent(token)}&u=${encodeURIComponent(resolved)}`;
  };

  return manifestText
    .split(/\r?\n/)
    .map((line) => {
      const trimmed = line.trim();
      if (!trimmed) return line;
      if (trimmed.startsWith("#")) {
        // Rewrite URI="..." inside #EXT-X-KEY, #EXT-X-MAP, #EXT-X-MEDIA, etc.
        return line.replace(/URI="([^"]+)"/gi, (_, uri) => `URI="${wrap(uri)}"`);
      }
      return wrap(trimmed);
    })
    .join("\n");
}

export async function hashViewerPin(
  pin: string,
  salt: string,
  sha256: (value: string) => Promise<string>
): Promise<string> {
  return sha256(`glztv-pin-v1:${salt}:${pin.trim()}`);
}

export function normalizeUsername(raw: unknown): string {
  return String(raw ?? "")
    .trim()
    .toLowerCase()
    .replace(/[^a-z0-9._-]/g, "")
    .slice(0, 40);
}

export function normalizeViewerSettings(
  raw: unknown,
  defaultTickerEnabled = true,
  stampVersion = false
): Record<string, unknown> {
  const s = (raw && typeof raw === "object" && !Array.isArray(raw))
    ? (raw as Record<string, unknown>)
    : {};
  return {
    forceSettings: Boolean(s.forceSettings ?? s.force_settings),
    holidayTheme: Boolean(s.holidayTheme ?? s.holiday_theme),
    tickerEnabled: typeof s.tickerEnabled === "boolean"
      ? s.tickerEnabled
      : (typeof s.ticker_enabled === "boolean" ? s.ticker_enabled : defaultTickerEnabled),
    showSports: s.showSports !== false && s.show_sports !== false,
    showTime: s.showTime !== false && s.show_time !== false,
    showLocation: s.showLocation !== false && s.show_location !== false,
    showWeather: s.showWeather !== false && s.show_weather !== false,
    showTraffic: s.showTraffic !== false && s.show_traffic !== false,
    showFlights: s.showFlights !== false && s.show_flights !== false,
    showNews: s.showNews !== false && s.show_news !== false,
    settingsVersion: stampVersion ? Date.now() : Number(s.settingsVersion ?? s.settings_version ?? 0)
  };
}

function sanitizeViewer(row: Record<string, unknown>): Record<string, unknown> {
  const defaultTicker = row.default_ticker_enabled !== false;
  return {
    id: row.id,
    display_name: row.display_name,
    username: row.username,
    invite_token: row.invite_token,
    site_id: row.site_id ?? null,
    playlist_id: row.playlist_id ?? null,
    box_group_id: row.box_group_id ?? null,
    weather_location: row.weather_location ?? null,
    home_preview_channel_id: row.home_preview_channel_id ?? null,
    default_ticker_enabled: defaultTicker,
    viewer_settings: normalizeViewerSettings(row.viewer_settings, defaultTicker, false),
    app_language: row.app_language || "en",
    notes: row.notes ?? null,
    allow_live_tv: row.allow_live_tv !== false,
    allow_movies: row.allow_movies !== false,
    allow_radio: row.allow_radio !== false,
    allow_multiview: row.allow_multiview !== false,
    max_streams: Number(row.max_streams || 1),
    status: row.status || "active",
    expires_at: row.expires_at ?? null,
    last_seen_at: row.last_seen_at ?? null,
    current_activity: row.current_activity ?? null,
    created_at: row.created_at ?? null
  };
}

// ── Admin CRUD for Web Viewers ───────────────────────────────────────────────
export async function listWebViewers(
  ownerId: string,
  env: any,
  deps: WebTvDeps
): Promise<Response> {
  const rows = (await deps.supabaseJson(
    env,
    `/rest/v1/web_viewers?owner_id=eq.${encodeURIComponent(ownerId)}&order=created_at.desc&select=*`
  )) as Record<string, unknown>[];
  return deps.json({ viewers: (rows || []).map(sanitizeViewer) });
}

export async function createWebViewer(
  ownerId: string,
  request: Request,
  env: any,
  deps: WebTvDeps
): Promise<Response> {
  const input = await deps.readBody(request);
  const displayName = String(input.displayName ?? input.display_name ?? "").trim().slice(0, 80);
  const username = normalizeUsername(input.username);
  const pin = String(input.pin ?? "").trim();

  if (!displayName) return deps.json({ error: "Display name is required." }, 400);
  if (username.length < 2) return deps.json({ error: "Username must be at least 2 characters (letters, numbers, . _ -)." }, 400);
  if (pin.length < 4 || pin.length > 32) return deps.json({ error: "PIN must be 4 to 32 characters." }, 400);

  const pinSalt = deps.randomText(16, TOKEN_ALPHABET);
  const pinHash = await hashViewerPin(pin, pinSalt, deps.sha256);
  const inviteToken = `tv_${deps.randomText(28, TOKEN_ALPHABET)}`;
  const maxStreams = Math.min(4, Math.max(1, Number(input.maxStreams ?? input.max_streams ?? 1) || 1));
  const weatherLoc = String(input.weatherLocation ?? input.weather_location ?? "").trim().slice(0, 100) || null;
  const previewCh = String(input.homePreviewChannelId ?? input.home_preview_channel_id ?? "").trim().slice(0, 120) || null;
  const appLang = String(input.appLanguage ?? input.app_language ?? "en").toLowerCase().startsWith("es") ? "es" : "en";
  const notes = String(input.notes ?? "").trim().slice(0, 240) || null;

  const payload: Record<string, unknown> = {
    owner_id: ownerId,
    display_name: displayName,
    username,
    pin_hash: pinHash,
    pin_salt: pinSalt,
    invite_token: inviteToken,
    site_id: input.siteId || input.site_id || null,
    playlist_id: input.playlistId || input.playlist_id || null,
    box_group_id: input.boxGroupId || input.box_group_id || null,
    weather_location: weatherLoc,
    home_preview_channel_id: previewCh,
    default_ticker_enabled: input.defaultTickerEnabled !== false && input.default_ticker_enabled !== false,
    viewer_settings: normalizeViewerSettings(
      input.viewerSettings ?? input.viewer_settings,
      input.defaultTickerEnabled !== false && input.default_ticker_enabled !== false,
      true
    ),
    app_language: appLang,
    notes,
    allow_live_tv: input.allowLiveTv !== false && input.allow_live_tv !== false,
    allow_movies: input.allowMovies !== false && input.allow_movies !== false,
    allow_radio: input.allowRadio !== false && input.allow_radio !== false,
    allow_multiview: input.allowMultiview !== false && input.allow_multiview !== false,
    max_streams: maxStreams,
    status: ["active", "paused", "revoked"].includes(String(input.status || "active")) ? String(input.status || "active") : "active",
    expires_at: input.expiresAt || input.expires_at || null
  };

  try {
    let created: Record<string, unknown>[];
    try {
      created = (await deps.supabaseJson(env, "/rest/v1/web_viewers", {
        method: "POST",
        headers: { prefer: "return=representation" },
        body: JSON.stringify(payload)
      })) as Record<string, unknown>[];
    } catch (insertErr) {
      const insertMsg = insertErr instanceof Error ? insertErr.message : String(insertErr);
      if (insertMsg.includes("viewer_settings")) {
        const fallbackPayload = { ...payload };
        delete fallbackPayload.viewer_settings;
        created = (await deps.supabaseJson(env, "/rest/v1/web_viewers", {
          method: "POST",
          headers: { prefer: "return=representation" },
          body: JSON.stringify(fallbackPayload)
        })) as Record<string, unknown>[];
      } else {
        throw insertErr;
      }
    }
    return deps.json({ viewer: sanitizeViewer(created[0]) }, 201);
  } catch (err) {
    const msg = err instanceof Error ? err.message : String(err);
    if (msg.includes("23505") || msg.toLowerCase().includes("duplicate")) {
      return deps.json({ error: `Username "${username}" is already taken.` }, 409);
    }
    throw err;
  }
}

export async function updateWebViewer(
  ownerId: string,
  viewerId: string,
  request: Request,
  env: any,
  deps: WebTvDeps
): Promise<Response> {
  const input = await deps.readBody(request);
  const patch: Record<string, unknown> = { updated_at: new Date().toISOString() };

  if (input.displayName !== undefined || input.display_name !== undefined) {
    const name = String(input.displayName ?? input.display_name ?? "").trim().slice(0, 80);
    if (name) patch.display_name = name;
  }
  if (input.username !== undefined) {
    const username = normalizeUsername(input.username);
    if (username.length < 2) return deps.json({ error: "Username must be at least 2 characters." }, 400);
    patch.username = username;
  }
  if (typeof input.pin === "string" && input.pin.trim().length > 0) {
    const pin = input.pin.trim();
    if (pin.length < 4 || pin.length > 32) return deps.json({ error: "PIN must be 4 to 32 characters." }, 400);
    const pinSalt = deps.randomText(16, TOKEN_ALPHABET);
    patch.pin_salt = pinSalt;
    patch.pin_hash = await hashViewerPin(pin, pinSalt, deps.sha256);
  }
  if (input.siteId !== undefined || input.site_id !== undefined) patch.site_id = input.siteId || input.site_id || null;
  if (input.playlistId !== undefined || input.playlist_id !== undefined) patch.playlist_id = input.playlistId || input.playlist_id || null;
  if (input.boxGroupId !== undefined || input.box_group_id !== undefined) patch.box_group_id = input.boxGroupId || input.box_group_id || null;
  if (input.weatherLocation !== undefined || input.weather_location !== undefined) {
    patch.weather_location = String(input.weatherLocation ?? input.weather_location ?? "").trim().slice(0, 100) || null;
  }
  if (input.homePreviewChannelId !== undefined || input.home_preview_channel_id !== undefined) {
    patch.home_preview_channel_id = String(input.homePreviewChannelId ?? input.home_preview_channel_id ?? "").trim().slice(0, 120) || null;
  }
  if (input.defaultTickerEnabled !== undefined || input.default_ticker_enabled !== undefined) {
    patch.default_ticker_enabled = Boolean(input.defaultTickerEnabled ?? input.default_ticker_enabled);
  }
  if (input.viewerSettings !== undefined || input.viewer_settings !== undefined) {
    const fallbackTicker = typeof patch.default_ticker_enabled === "boolean" ? patch.default_ticker_enabled : true;
    patch.viewer_settings = normalizeViewerSettings(
      input.viewerSettings ?? input.viewer_settings,
      fallbackTicker,
      true
    );
  }
  if (input.appLanguage !== undefined || input.app_language !== undefined) {
    patch.app_language = String(input.appLanguage ?? input.app_language ?? "en").toLowerCase().startsWith("es") ? "es" : "en";
  }
  if (input.notes !== undefined) {
    patch.notes = String(input.notes ?? "").trim().slice(0, 240) || null;
  }
  if (input.allowLiveTv !== undefined || input.allow_live_tv !== undefined) patch.allow_live_tv = Boolean(input.allowLiveTv ?? input.allow_live_tv);
  if (input.allowMovies !== undefined || input.allow_movies !== undefined) patch.allow_movies = Boolean(input.allowMovies ?? input.allow_movies);
  if (input.allowRadio !== undefined || input.allow_radio !== undefined) patch.allow_radio = Boolean(input.allowRadio ?? input.allow_radio);
  if (input.allowMultiview !== undefined || input.allow_multiview !== undefined) patch.allow_multiview = Boolean(input.allowMultiview ?? input.allow_multiview);
  if (input.maxStreams !== undefined || input.max_streams !== undefined) {
    patch.max_streams = Math.min(4, Math.max(1, Number(input.maxStreams ?? input.max_streams) || 1));
  }
  if (input.status !== undefined && ["active", "paused", "revoked"].includes(String(input.status))) {
    patch.status = String(input.status);
  }
  if (input.expiresAt !== undefined || input.expires_at !== undefined) {
    patch.expires_at = input.expiresAt || input.expires_at || null;
  }
  if (input.rotateInvite === true) {
    patch.invite_token = `tv_${deps.randomText(28, TOKEN_ALPHABET)}`;
  }

  let updated: Record<string, unknown>[];
  try {
    updated = (await deps.supabaseJson(
      env,
      `/rest/v1/web_viewers?id=eq.${encodeURIComponent(viewerId)}&owner_id=eq.${encodeURIComponent(ownerId)}`,
      {
        method: "PATCH",
        headers: { prefer: "return=representation" },
        body: JSON.stringify(patch)
      }
    )) as Record<string, unknown>[];
  } catch (patchErr) {
    const patchMsg = patchErr instanceof Error ? patchErr.message : String(patchErr);
    if (patchMsg.includes("viewer_settings")) {
      const fallbackPatch = { ...patch };
      delete fallbackPatch.viewer_settings;
      updated = (await deps.supabaseJson(
        env,
        `/rest/v1/web_viewers?id=eq.${encodeURIComponent(viewerId)}&owner_id=eq.${encodeURIComponent(ownerId)}`,
        {
          method: "PATCH",
          headers: { prefer: "return=representation" },
          body: JSON.stringify(fallbackPatch)
        }
      )) as Record<string, unknown>[];
    } else {
      throw patchErr;
    }
  }

  if (!updated[0]) return deps.json({ error: "Web viewer not found." }, 404);
  if (patch.status === "paused" || patch.status === "revoked") {
    await revokeSessionsForViewer(viewerId, env, deps);
  }
  return deps.json({ viewer: sanitizeViewer(updated[0]) });
}

export async function deleteWebViewer(
  ownerId: string,
  viewerId: string,
  env: any,
  deps: WebTvDeps
): Promise<Response> {
  await deps.supabaseJson(
    env,
    `/rest/v1/web_viewers?id=eq.${encodeURIComponent(viewerId)}&owner_id=eq.${encodeURIComponent(ownerId)}`,
    { method: "DELETE" }
  );
  return deps.json({ ok: true });
}

export async function revokeSessionsForViewer(
  viewerId: string,
  env: any,
  deps: WebTvDeps
): Promise<void> {
  await deps.supabaseJson(
    env,
    `/rest/v1/web_sessions?viewer_id=eq.${encodeURIComponent(viewerId)}&revoked_at=is.null`,
    {
      method: "PATCH",
      headers: { prefer: "return=minimal" },
      body: JSON.stringify({ revoked_at: new Date().toISOString() })
    }
  );
}

export async function revokeWebViewerSessions(
  ownerId: string,
  viewerId: string,
  env: any,
  deps: WebTvDeps
): Promise<Response> {
  const rows = (await deps.supabaseJson(
    env,
    `/rest/v1/web_viewers?id=eq.${encodeURIComponent(viewerId)}&owner_id=eq.${encodeURIComponent(ownerId)}&select=id`
  )) as Record<string, unknown>[];
  if (!rows[0]) return deps.json({ error: "Web viewer not found." }, 404);
  await revokeSessionsForViewer(viewerId, env, deps);
  return deps.json({ ok: true });
}

// ── Viewer Authentication & Session Enforcement ──────────────────────────────
export async function resolveWebSession(
  request: Request,
  env: any,
  deps: WebTvDeps,
  allowQueryToken = false
): Promise<{ session: Record<string, unknown>; viewer: Record<string, unknown>; rawToken: string }> {
  let token = request.headers.get("authorization")?.replace(/^Bearer\s+/i, "").trim() || "";
  if (!token && allowQueryToken) {
    token = new URL(request.url).searchParams.get("token")?.trim() || "";
  }
  if (!token) throw deps.json({ error: "Sign in required." }, 401);

  const tokenHash = await deps.sha256(token);
  const sessions = (await deps.supabaseJson(
    env,
    `/rest/v1/web_sessions?token_hash=eq.${tokenHash}&revoked_at=is.null&select=*`
  )) as Record<string, unknown>[];
  const session = sessions[0];
  if (!session) throw deps.json({ error: "Session expired or signed in elsewhere." }, 401);

  const exp = Date.parse(String(session.expires_at || ""));
  if (Number.isFinite(exp) && exp < Date.now()) {
    throw deps.json({ error: "Session expired." }, 401);
  }

  const viewers = (await deps.supabaseJson(
    env,
    `/rest/v1/web_viewers?id=eq.${encodeURIComponent(String(session.viewer_id))}&select=*`
  )) as Record<string, unknown>[];
  const viewer = viewers[0];
  if (!viewer || viewer.status !== "active") {
    throw deps.json({ error: "Access paused or revoked by GLZ Hub." }, 401);
  }
  const viewerExp = viewer.expires_at ? Date.parse(String(viewer.expires_at)) : NaN;
  if (Number.isFinite(viewerExp) && viewerExp < Date.now()) {
    throw deps.json({ error: "Viewer access has expired." }, 401);
  }

  return { session, viewer, rawToken: token };
}

export async function webAuthLogin(
  request: Request,
  env: any,
  deps: WebTvDeps
): Promise<Response> {
  const input = await deps.readBody(request);
  const inviteToken = String(input.inviteToken ?? "").trim();
  const username = normalizeUsername(input.username);
  const pin = String(input.pin ?? "").trim();
  const deviceLabel = String(input.deviceLabel ?? "Web Browser").trim().slice(0, 100);

  let viewer: Record<string, unknown> | undefined;
  if (inviteToken) {
    const rows = (await deps.supabaseJson(
      env,
      `/rest/v1/web_viewers?invite_token=eq.${encodeURIComponent(inviteToken)}&select=*`
    )) as Record<string, unknown>[];
    viewer = rows[0];
  } else {
    if (!username || !pin) {
      return deps.json({ error: "Username and PIN are required." }, 400);
    }
    const rows = (await deps.supabaseJson(
      env,
      `/rest/v1/web_viewers?username=ilike.${encodeURIComponent(username)}&select=*`
    )) as Record<string, unknown>[];
    const candidate = rows.find((r) => String(r.username || "").toLowerCase() === username);
    if (candidate) {
      const expected = await hashViewerPin(pin, String(candidate.pin_salt || ""), deps.sha256);
      if (expected === String(candidate.pin_hash || "")) {
        viewer = candidate;
      }
    }
  }

  if (!viewer) {
    return deps.json({ error: "Invalid username or PIN." }, 401);
  }
  if (viewer.status !== "active") {
    return deps.json({ error: "This viewer account is currently paused or revoked." }, 403);
  }
  const viewerExp = viewer.expires_at ? Date.parse(String(viewer.expires_at)) : NaN;
  if (Number.isFinite(viewerExp) && viewerExp < Date.now()) {
    return deps.json({ error: "This viewer account has expired." }, 403);
  }

  const viewerId = String(viewer.id);
  const maxStreams = Math.min(4, Math.max(1, Number(viewer.max_streams || 1)));

  // Enforce max_streams: automatically kick the oldest active session(s) when limit reached
  const activeSessions = (await deps.supabaseJson(
    env,
    `/rest/v1/web_sessions?viewer_id=eq.${encodeURIComponent(viewerId)}&revoked_at=is.null&order=created_at.asc&select=id`
  )) as Record<string, unknown>[];

  const excess = activeSessions.length - (maxStreams - 1);
  if (excess > 0) {
    const idsToKick = activeSessions.slice(0, excess).map((s) => String(s.id));
    for (const sid of idsToKick) {
      await deps.supabaseJson(env, `/rest/v1/web_sessions?id=eq.${encodeURIComponent(sid)}`, {
        method: "PATCH",
        headers: { prefer: "return=minimal" },
        body: JSON.stringify({ revoked_at: new Date().toISOString() })
      });
    }
  }

  const rawToken = `glzw_${deps.randomText(44, TOKEN_ALPHABET)}`;
  const tokenHash = await deps.sha256(rawToken);
  const nowIso = new Date().toISOString();
  const expiresAt = new Date(Date.now() + 30 * 24 * 3600_000).toISOString();

  await deps.supabaseJson(env, "/rest/v1/web_sessions", {
    method: "POST",
    headers: { prefer: "return=minimal" },
    body: JSON.stringify({
      viewer_id: viewerId,
      token_hash: tokenHash,
      device_label: deviceLabel,
      created_at: nowIso,
      last_seen_at: nowIso,
      expires_at: expiresAt
    })
  });

  await deps.supabaseJson(env, `/rest/v1/web_viewers?id=eq.${encodeURIComponent(viewerId)}`, {
    method: "PATCH",
    headers: { prefer: "return=minimal" },
    body: JSON.stringify({ last_seen_at: nowIso, current_activity: `Signed in (${deviceLabel})` })
  });

  return deps.json({
    sessionToken: rawToken,
    expiresAt,
    viewer: sanitizeViewer(viewer)
  });
}

export async function webAuthLogout(
  request: Request,
  env: any,
  deps: WebTvDeps
): Promise<Response> {
  const token = request.headers.get("authorization")?.replace(/^Bearer\s+/i, "").trim() || "";
  if (token) {
    const tokenHash = await deps.sha256(token);
    await deps.supabaseJson(env, `/rest/v1/web_sessions?token_hash=eq.${tokenHash}`, {
      method: "PATCH",
      headers: { prefer: "return=minimal" },
      body: JSON.stringify({ revoked_at: new Date().toISOString() })
    }).catch(() => {});
  }
  return deps.json({ ok: true });
}

export async function webHeartbeat(
  request: Request,
  env: any,
  deps: WebTvDeps
): Promise<Response> {
  const { session, viewer } = await resolveWebSession(request, env, deps);
  const input = (await deps.readBody(request).catch(() => ({}))) as Record<string, unknown>;
  const activity = typeof input.activity === "string" ? input.activity.trim().slice(0, 120) : "Browsing";
  const nowIso = new Date().toISOString();

  await Promise.allSettled([
    deps.supabaseJson(env, `/rest/v1/web_sessions?id=eq.${encodeURIComponent(String(session.id))}`, {
      method: "PATCH",
      headers: { prefer: "return=minimal" },
      body: JSON.stringify({ last_seen_at: nowIso })
    }),
    deps.supabaseJson(env, `/rest/v1/web_viewers?id=eq.${encodeURIComponent(String(viewer.id))}`, {
      method: "PATCH",
      headers: { prefer: "return=minimal" },
      body: JSON.stringify({ last_seen_at: nowIso, current_activity: activity })
    })
  ]);

  return deps.json({ ok: true, status: viewer.status });
}

// ── Viewer Bootstrap Catalog ─────────────────────────────────────────────────
export async function webBootstrap(
  request: Request,
  env: any,
  deps: WebTvDeps
): Promise<Response> {
  const { viewer } = await resolveWebSession(request, env, deps);
  const ownerId = String(viewer.owner_id);
  const siteId = viewer.site_id ? String(viewer.site_id) : "";
  const playlistId = viewer.playlist_id ? String(viewer.playlist_id) : "";

  const playlistQuery = playlistId
    ? `/rest/v1/playlists?id=eq.${encodeURIComponent(playlistId)}&select=*,playlist_items(*)`
    : null;

  const [playlistsRes, eventsRes, moviesRes, radioRes, sitesRes, syncRes, guestExpRes] = await Promise.allSettled([
    viewer.allow_live_tv !== false && playlistQuery ? deps.supabaseJson(env, playlistQuery) : Promise.resolve([]),
    viewer.allow_live_tv !== false
      ? deps.supabaseJson(env, `/rest/v1/event_channels?owner_id=eq.${encodeURIComponent(ownerId)}&order=start_time.asc&select=*`)
      : Promise.resolve([]),
    viewer.allow_movies !== false
      ? deps.supabaseJson(env, `/rest/v1/movies?owner_id=eq.${encodeURIComponent(ownerId)}&order=created_at.desc&select=*`)
      : Promise.resolve([]),
    viewer.allow_radio !== false
      ? deps.supabaseJson(env, `/rest/v1/radio_stations?owner_id=eq.${encodeURIComponent(ownerId)}&order=created_at.asc&select=*`)
      : Promise.resolve([]),
    siteId
      ? deps.supabaseJson(env, `/rest/v1/sites?id=eq.${encodeURIComponent(siteId)}&select=*`)
      : deps.supabaseJson(env, `/rest/v1/sites?owner_id=eq.${encodeURIComponent(ownerId)}&order=created_at.asc&limit=1&select=*`),
    readSubscriberSyncState(deps.supabaseJson, env, ownerId, siteId || null),
    deps.supabaseJson(env, `/rest/v1/guest_experience_profiles?owner_id=eq.${encodeURIComponent(ownerId)}&limit=1&select=welcome_message`).catch(() => [])
  ]);

  const parseWebChno = (raw: unknown): [number, number] | null => {
    const str = String(raw ?? "").trim();
    if (!str) return null;
    const m = str.match(/^(\d+)(?:\s*[-._:]\s*(\d+))?/);
    return m ? [parseInt(m[1], 10), m[2] !== undefined ? parseInt(m[2], 10) : -1] : null;
  };
  const rawPlaylists = playlistsRes.status === "fulfilled" && Array.isArray(playlistsRes.value) ? playlistsRes.value : [];
  const playlists = rawPlaylists.map((pl: Record<string, unknown>) => {
    if (!Array.isArray(pl.playlist_items)) return pl;
    const sortedItems = [...(pl.playlist_items as Record<string, unknown>[])].sort((a, b) => {
      const mA = a?.metadata && typeof a.metadata === "object" ? (a.metadata as Record<string, unknown>) : {};
      const mB = b?.metadata && typeof b.metadata === "object" ? (b.metadata as Record<string, unknown>) : {};
      const kA = parseWebChno(mA.tvg_chno ?? mA.tvgChno);
      const kB = parseWebChno(mB.tvg_chno ?? mB.tvgChno);
      if (kA && kB) {
        if (kA[0] !== kB[0]) return kA[0] - kB[0];
        if (kA[1] !== kB[1]) return kA[1] - kB[1];
      } else if (kA) return -1;
      else if (kB) return 1;
      const posDiff = Number(a?.position || 0) - Number(b?.position || 0);
      if (posDiff !== 0) return posDiff;
      return String(a?.title || "").localeCompare(String(b?.title || ""), undefined, { numeric: true, sensitivity: "base" });
    });
    return { ...pl, playlist_items: sortedItems };
  });
  const events = eventsRes.status === "fulfilled" && Array.isArray(eventsRes.value) ? eventsRes.value : [];
  const movieRows = moviesRes.status === "fulfilled" && Array.isArray(moviesRes.value) ? moviesRes.value : [];
  // YouTube links get source/youtube_id; playlists become series (one episode per video).
  const movies = await expandMoviesForClients(env, movieRows as Record<string, unknown>[]).catch(() => movieRows);
  const stations = radioRes.status === "fulfilled" && Array.isArray(radioRes.value) ? radioRes.value : [];
  const sites = sitesRes.status === "fulfilled" && Array.isArray(sitesRes.value) ? sitesRes.value : [];
  const site = (sites[0] || null) as Record<string, unknown> | null;
  const syncState = syncRes.status === "fulfilled" ? syncRes.value : emptySyncState(false);

  const primaryPlaylistId = (playlists[0] as Record<string, unknown> | undefined)?.id || null;
  const viewerWeatherLoc = String(viewer.weather_location || "").trim();
  const siteWeatherLoc = String(site?.weather_location || "").trim();
  const effectiveWeatherLocation = viewerWeatherLoc || siteWeatherLoc;

  const guestExpRows = guestExpRes.status === "fulfilled" && Array.isArray(guestExpRes.value) ? guestExpRes.value : [];
  const guestExp = (guestExpRows[0] || null) as Record<string, unknown> | null;
  // The guest Wi-Fi password stays on the TVs at the location; web viewers can be anywhere.
  const welcomeMessage = String(guestExp?.welcome_message || "").trim();

  const sanitized = sanitizeViewer(viewer);
  return deps.json({
    viewer: sanitized,
    homePreviewChannelId: viewer.home_preview_channel_id || null,
    defaultTickerEnabled: viewer.default_ticker_enabled !== false,
    viewerSettings: sanitized.viewer_settings,
    syncState,
    site: site
      ? {
          id: site.id,
          name: site.name || "",
          guestName: site.guest_name || viewer.display_name || "",
          weatherLocation: effectiveWeatherLocation,
          heroImageUrl: site.hero_image_url || "",
          welcomeMessage
        }
      : {
          id: null,
          name: "",
          guestName: viewer.display_name || "",
          weatherLocation: effectiveWeatherLocation,
          heroImageUrl: "",
          welcomeMessage
        },
    primaryPlaylistId,
    playlists,
    events,
    movies,
    stations
  });
}

// ── Cross-Device Cloud Sync (Favorites, Continue Watching, Reminders) ────────
export async function webGetSyncState(
  request: Request,
  env: any,
  deps: WebTvDeps
): Promise<Response> {
  const { viewer } = await resolveWebSession(request, env, deps);
  const state = await readSubscriberSyncState(
    deps.supabaseJson,
    env,
    String(viewer.owner_id),
    viewer.site_id ? String(viewer.site_id) : null
  );
  return deps.json({ syncState: state });
}

export async function webPutSyncState(
  request: Request,
  env: any,
  deps: WebTvDeps
): Promise<Response> {
  const { viewer } = await resolveWebSession(request, env, deps);
  const patch = await deps.readBody(request);
  const state = await upsertSubscriberSyncState(
    deps.supabaseJson,
    env,
    String(viewer.owner_id),
    viewer.site_id ? String(viewer.site_id) : null,
    patch
  );
  return deps.json({ syncState: state });
}

// ── Authenticated HTTPS/CORS HLS Stream Proxy ────────────────────────────────
export async function webStreamProxy(
  request: Request,
  env: any,
  deps: WebTvDeps
): Promise<Response> {
  if (request.method === "OPTIONS") {
    return new Response(null, {
      status: 204,
      headers: {
        "access-control-allow-origin": "*",
        "access-control-allow-methods": "GET, HEAD, OPTIONS",
        "access-control-allow-headers": "authorization, range, content-type"
      }
    });
  }

  const { rawToken } = await resolveWebSession(request, env, deps, true);
  const url = new URL(request.url);
  const target = url.searchParams.get("u")?.trim() || "";
  if (!isAllowedUpstreamUrl(target)) {
    return deps.json({ error: "Invalid stream URL." }, 400);
  }

  const upstreamHeaders = new Headers({
    "user-agent": "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Safari/605.1.15"
  });
  const range = request.headers.get("range");
  if (range) upstreamHeaders.set("range", range);

  const upstream = await fetch(target, {
    method: request.method === "HEAD" ? "HEAD" : "GET",
    headers: upstreamHeaders,
    redirect: "follow"
  });

  const contentType = upstream.headers.get("content-type") || "";
  const finalUrl = upstream.url || target;
  const isManifest =
    /mpegurl|m3u8/i.test(contentType) ||
    /\.m3u8(\?|$)/i.test(finalUrl);

  const outHeaders = new Headers({
    "access-control-allow-origin": "*",
    "access-control-expose-headers": "content-length, content-range, accept-ranges",
    "cache-control": isManifest ? "no-store" : "private, max-age=30"
  });

  if (isManifest && request.method !== "HEAD") {
    const text = await upstream.text();
    const rewritten = rewriteHlsManifest(text, finalUrl, "/api/v1/web/stream", rawToken);
    outHeaders.set("content-type", "application/vnd.apple.mpegurl; charset=utf-8");
    return new Response(rewritten, { status: upstream.status, headers: outHeaders });
  }

  if (contentType) outHeaders.set("content-type", contentType);
  const len = upstream.headers.get("content-length");
  if (len) outHeaders.set("content-length", len);
  const cr = upstream.headers.get("content-range");
  if (cr) outHeaders.set("content-range", cr);
  const ar = upstream.headers.get("accept-ranges");
  if (ar) outHeaders.set("accept-ranges", ar);

  return new Response(upstream.body, { status: upstream.status, headers: outHeaders });
}

// ── Ticker feeds: TomTom traffic + Google News headlines (shared by Web TV and TV apps) ─────────────
export interface TickerTrafficIncident {
  road: string;
  /** Local name for the route, e.g. SR-423 → "John Young Pkwy". Empty when we don't know one. */
  roadName?: string;
  summary: string;
  severity: "MAJOR" | "MODERATE" | "MINOR" | "CLEAR";
  /** "travel" = a highway travel time (route, minutes, delayMinutes); absent = an incident. */
  kind?: "travel";
  /** Incidents: short event ("Stop", "Crash"), direction (N/E/S/W), where ("US 27"), area ("ChampionsGate"), speed. */
  event?: string;
  direction?: string;
  at?: string;
  /** Where the slowdown ends, when it spans two points ("US 27 → Champions Gate Blvd"). */
  toPlace?: string;
  area?: string;
  mph?: number;
  route?: string;
  minutes?: number;
  delayMinutes?: number;
}

export interface TickerHeadline {
  title: string;
  source: string;
  /** "pr" = Puerto Rico headlines (Spanish), shown only to lineups with Puerto Rico channels. */
  scope: "local" | "national" | "pr";
  lang: "en" | "es";
}

const TOMTOM_ICON: Record<string, string> = {
  "0": "unknown", "1": "accident", "2": "fog", "3": "dangerousConditions", "4": "rain", "5": "ice",
  "6": "jam", "7": "laneClosed", "8": "roadClosed", "9": "roadWorks", "10": "wind", "11": "flooding",
  "14": "brokenDownVehicle"
};
const TOMTOM_ICON_LABEL: Record<string, string> = {
  accident: "Crash", fog: "Fog", dangerousConditions: "Hazard", rain: "Rain", ice: "Ice", jam: "Heavy traffic",
  laneClosed: "Lane closed", roadClosed: "Road closed", roadWorks: "Roadwork", wind: "High wind",
  flooding: "Flooding", brokenDownVehicle: "Disabled vehicle", unknown: "Incident"
};
const TOMTOM_MAGNITUDE: Record<string, number> = { "0": 0, unknown: 0, "1": 1, minor: 1, "2": 2, moderate: 2, "3": 3, major: 3, "4": 4, undefined: 4 };

/**
 * Local names for Central Florida routes (Orlando / Kissimmee / Polk), shown next to the shield.
 * Keyed by route number as TomTom gives it, e.g. "SR-423". Short forms where locals use them (OBT).
 */
const FL_ROAD_NAMES: Record<string, string> = {
  "SR-423": "John Young Pkwy",
  "SR-482": "Sand Lake Rd",
  "SR-435": "Kirkman Rd",
  "SR-436": "Semoran Blvd",
  "SR-50": "Colonial Dr",
  "SR-408": "East-West Expy",
  "SR-417": "Central Florida GreeneWay",
  "SR-429": "Western Beltway",
  "SR-528": "Beachline Expy",
  "SR-414": "Maitland Blvd",
  "SR-426": "Aloma Ave",
  "SR-527": "Orange Ave",
  "SR-535": "Vineland Rd",
  "SR-551": "Goldenrod Rd",
  "SR-552": "Curry Ford Rd",
  "SR-570": "Polk Pkwy",
  "SR-540": "Cypress Gardens Blvd",
  "SR-91": "Florida's Turnpike",
  "SR-500": "OBT",
  "US-441": "OBT",
  "US-192": "Irlo Bronson Hwy"
};

/** Rough Florida box: route names above apply only to incidents there. */
export function isFloridaPoint(lat: number, lon: number): boolean {
  return lat >= 24.3 && lat <= 31.1 && lon >= -87.7 && lon <= -79.8;
}

/** "SR 423", "FL-423", "State Road 423" → "SR-423"; "US 441" → "US-441"; "I 4" → "I-4". */
export function normalizeRouteNumber(raw: string): string {
  const t = String(raw || "").toUpperCase().replace(/\s+/g, " ").trim();
  let m = /^(?:SR|FL|STATE ROAD|STATE ROUTE)[-\s]?(\d{1,4})\b/.exec(t);
  if (m) return `SR-${m[1]}`;
  if ((m = /^US[-\s]?(\d{1,3})\b/.exec(t))) return `US-${m[1]}`;
  if ((m = /^I[-\s]?(\d{1,3})\b/.exec(t))) return `I-${m[1]}`;
  if ((m = /^CR[-\s]?(\d{1,4})\b/.exec(t))) return `CR-${m[1]}`;
  return t;
}

/** Shortens street text for the ticker: "Orange Blossom Trail" → "OBT", "Parkway" → "Pkwy", "Interstate 4" → "I-4". */
export function shortenRoadText(text: string): string {
  let t = String(text || "").replace(/\s+/g, " ").trim();
  const swaps: Array<[RegExp, string]> = [
    [/\bOrange Blossom (Trail|Trl)\b/gi, "OBT"],
    [/\bInterstate[-\s]?(\d+)\b/gi, "I-$1"],
    [/\bState (Road|Route)[-\s]?(\d+)\b/gi, "SR-$2"],
    [/\b(US|SR|CR|I)[\s-]?(\d{1,4})\b/g, "$1-$2"],
    [/\bExit\b/g, "exit"],
    [/\bParkway\b/gi, "Pkwy"], [/\bBoulevard\b/gi, "Blvd"], [/\bExpressway\b/gi, "Expy"],
    [/\bHighway\b/gi, "Hwy"], [/\bAvenue\b/gi, "Ave"], [/\bStreet\b/gi, "St"], [/\bRoad\b/gi, "Rd"],
    [/\bDrive\b/gi, "Dr"], [/\bTrail\b/gi, "Trl"], [/\bLane\b/gi, "Ln"], [/\bCourt\b/gi, "Ct"],
    [/\bCircle\b/gi, "Cir"], [/\bNorth\b/g, "N"], [/\bSouth\b/g, "S"], [/\bEast\b(?!-)/g, "E"], [/\bWest\b(?!ern)/g, "W"]
  ];
  for (const [re, to] of swaps) t = t.replace(re, to);
  return t;
}

/** Compass letter (N/E/S/W) for the way traffic moves, from the incident's line geometry. */
export function compassDirection(geometry: unknown): string {
  const coords = (geometry as { coordinates?: unknown })?.coordinates;
  if (!Array.isArray(coords) || coords.length < 2) return "";
  const first = coords[0] as number[];
  const last = coords[coords.length - 1] as number[];
  if (!Array.isArray(first) || !Array.isArray(last)) return "";
  const [lon1, lat1] = first.map(Number);
  const [lon2, lat2] = last.map(Number);
  if (![lon1, lat1, lon2, lat2].every(Number.isFinite) || (lon1 === lon2 && lat1 === lat2)) return "";
  const r = Math.PI / 180;
  const y = Math.sin((lon2 - lon1) * r) * Math.cos(lat2 * r);
  const x = Math.cos(lat1 * r) * Math.sin(lat2 * r) - Math.sin(lat1 * r) * Math.cos(lat2 * r) * Math.cos((lon2 - lon1) * r);
  const bearing = (Math.atan2(y, x) / r + 360) % 360;
  return ["N", "E", "S", "W"][Math.round(bearing / 90) % 4];
}

const FL_TOLL_ROADS = new Set(["SR-417", "SR-429", "SR-408", "SR-528", "SR-570", "SR-91", "SR-414", "SR-451", "SR-453"]);

/**
 * Rough average speed through a jam: its length over (free-flow time + delay). TomTom's incident feed
 * has no live speed, so free flow is assumed by road type (65 mph interstates/tolls, 45 US/SR, 35 other).
 */
export function averageSpeedMph(lengthMeters: number, delaySec: number, route: string): number {
  if (!(lengthMeters >= 300) || !(delaySec >= 60)) return 0;
  const freeMph = /^I-/.test(route) || FL_TOLL_ROADS.has(route) ? 65 : /^(US|SR)-/.test(route) ? 45 : 35;
  const miles = lengthMeters / 1609.34;
  const hours = miles / freeMph + delaySec / 3600;
  return Math.max(1, Math.round(miles / hours));
}

/** TomTom's event wording → short ticker wording. */
const TRAFFIC_EVENT_SHORT: Array<[RegExp, string]> = [
  [/^stationary traffic/i, "Traffic stopped"],
  [/^queuing traffic/i, "Slow traffic"],
  [/^slow traffic/i, "Slow traffic"],
  [/^heavy traffic/i, "Heavy traffic"],
  [/^(accident|crash)/i, "Crash"],
  [/^closed|road closed/i, "Road closed"],
  [/lane closed|lanes? closed|lane restriction/i, "Lane closed"],
  [/road ?works|roadwork|construction|maintenance/i, "Roadwork"],
  [/broken.?down|disabled vehicle/i, "Disabled vehicle"]
];
/** One- or two-word event for the ticker line ("Major Stop: I-4 W @ US 27"). */
const TRAFFIC_EVENT_WORD: Array<[RegExp, string]> = [
  [/^stationary traffic|traffic stopped/i, "Stop"],
  [/^queuing traffic|^slow traffic/i, "Slowdown"],
  [/^heavy traffic/i, "Heavy Traffic"],
  [/^(accident|crash)/i, "Crash"],
  [/^closed|road closed/i, "Closure"],
  [/lane closed|lanes? closed|lane restriction/i, "Lane Closure"],
  [/road ?works|roadwork|construction|maintenance/i, "Roadwork"],
  [/broken.?down|disabled vehicle/i, "Disabled Vehicle"],
  [/flood/i, "Flooding"]
];
export function trafficEventWord(description: string): string {
  for (const [re, to] of TRAFFIC_EVENT_WORD) if (re.test(description)) return to;
  return "Incident";
}

/** "US-27 exit" → "US 27", "Exit 55 (US-27)" → "Exit 55 (US 27)": route numbers as people write them. */
export function tickerPlaceText(text: string): string {
  return String(text || "")
    .replace(/\b(US|SR|CR)-(\d{1,4})\b/g, "$1 $2")
    .replace(/\s+exit$/i, "")
    .trim();
}

function shortTrafficEvent(description: string): string {
  for (const [re, to] of TRAFFIC_EVENT_SHORT) if (re.test(description)) return to;
  return description.split(/[.;]/)[0].trim().slice(0, 40);
}

/** Bounding box ~49 x 49 km around a point (TomTom allows up to 10,000 km²). */
export function trafficBoundingBox(lat: number, lon: number): string {
  return [lon - 0.24, lat - 0.22, lon + 0.24, lat + 0.22].map((n) => n.toFixed(4)).join(",");
}

/** Turns a TomTom Traffic Incidents response (v5 incidentDetails or Orbis v2) into ticker items. */
export function parseTomTomIncidents(payload: unknown, max = 6, florida = false): TickerTrafficIncident[] {
  const list = Array.isArray((payload as { incidents?: unknown })?.incidents) ? (payload as { incidents: unknown[] }).incidents : [];
  const rows = list.map((raw) => {
    const p = ((raw as Record<string, unknown>)?.properties || {}) as Record<string, unknown>;
    const icon = TOMTOM_ICON[String(p.iconCategory)] || String(p.iconCategory || "unknown");
    const magnitude = TOMTOM_MAGNITUDE[String(p.magnitudeOfDelay ?? "0")] ?? 0;
    const delaySec = Number(p.delay ?? p.delayInSeconds ?? 0) || 0;
    const events = Array.isArray(p.events) ? p.events as Record<string, unknown>[] : [];
    const rawDesc = String(events[0]?.description || TOMTOM_ICON_LABEL[icon] || "Incident").trim();
    const description = shortTrafficEvent(rawDesc);
    const roads = Array.isArray(p.roadNumbers) ? (p.roadNumbers as unknown[]).map(String).filter(Boolean) : [];
    const from = typeof p.from === "string" ? shortenRoadText(p.from) : "";
    const to = typeof p.to === "string" ? shortenRoadText(p.to) : "";
    const route = roads[0] ? normalizeRouteNumber(roads[0]) : "";
    // "Traffic stopped on I-4 W at US-27 exit (+12 min) (~18 mph)". Route numbers stay as I-4 / US-27 /
    // SR-482 so the apps can draw them as shields.
    const dir = compassDirection((raw as Record<string, unknown>)?.geometry);
    const onRoad = route ? ` on ${route}${dir ? ` ${dir}` : ""}` : "";
    const stripLeadingRoute = (place: string) => {
      if (!place) return "";
      if (route) {
        const esc = route.replace(/[.*+?^${}()|[\]\\]/g, "\\$&").replace(/-/g, "[ -]?");
        const stripped = place.replace(new RegExp(`^${esc}(?:\\s*[/,-]\\s*|\\s+)?`, "i"), "").trim();
        if (stripped) return stripped;
      }
      return place.toUpperCase() === route ? "" : place;
    };
    const fromText = stripLeadingRoute(from);
    const toText = stripLeadingRoute(to);
    const cleanTo = toText && toText !== fromText ? toText : "";
    const where = fromText && cleanTo ? ` from ${fromText} to ${cleanTo}` : fromText || cleanTo ? ` at ${fromText || cleanTo}` : "";
    const delayText = delaySec >= 60 ? ` (+${Math.round(delaySec / 60)} min)` : "";
    const mph = icon === "roadClosed" ? 0 : averageSpeedMph(Number(p.length) || 0, delaySec, route);
    const speedText = mph > 0 ? ` (~${mph} mph)` : "";
    const summary = `${description}${onRoad}${where}${delayText}${speedText}`.slice(0, 180);
    const roadName = florida && route ? FL_ROAD_NAMES[route] || "" : "";
    const severe = magnitude >= 3 || icon === "accident" || icon === "roadClosed" || icon === "flooding";
    const severity: TickerTrafficIncident["severity"] = severe ? "MAJOR" : magnitude === 2 ? "MODERATE" : "MINOR";
    const coords = ((raw as Record<string, any>)?.geometry?.coordinates || []) as unknown[];
    const first = Array.isArray(coords[0]) ? (coords[0] as number[]) : (coords as number[]);
    const point = Number.isFinite(Number(first?.[1])) && Number.isFinite(Number(first?.[0])) ? { lat: Number(first[1]), lon: Number(first[0]) } : null;
    return {
      road: (roads[0] || from || "LOCAL ROADS").toUpperCase().slice(0, 40), roadName, summary, severity,
      event: description,
      direction: dir, at: tickerPlaceText(fromText || cleanTo), toPlace: fromText && cleanTo ? tickerPlaceText(cleanTo) : "", route,
      delayMinutes: delaySec >= 60 ? Math.round(delaySec / 60) : 0, mph,
      point, rank: (severe ? 10 : magnitude) * 10_000 + delaySec
    };
  });
  // Skip trivial slowdowns; keep the most serious first.
  return rows
    .filter((r) => r.severity !== "MINOR" || rows.length <= max)
    .sort((a, b) => b.rank - a.rank)
    .slice(0, max)
    .map(({ road, roadName, summary, severity, event, direction, at, toPlace, route, delayMinutes, mph, point }) => ({
      road, ...(roadName ? { roadName } : {}), summary, severity, event, direction, at, ...(toPlace ? { toPlace } : {}), route, delayMinutes, mph,
      ...(point ? { _point: point } : {})
    }) as TickerTrafficIncident);
}

/**
 * Neighborhood or town for a spot ("ChampionsGate", "Kissimmee"), from TomTom reverse geocoding.
 * Cached 30 days per ~1 km square, so the same stretch of road is looked up once.
 */
export async function trafficAreaName(env: any, lat: number, lon: number): Promise<string> {
  const key = String(env?.TOMTOM_API_KEY || "").trim();
  if (!key || !Number.isFinite(lat) || !Number.isFinite(lon)) return "";
  return cachedJson(`area:v1:${lat.toFixed(2)},${lon.toFixed(2)}`, 30 * 86400, async () => {
    const url = `https://api.tomtom.com/search/2/reverseGeocode/${lat.toFixed(5)},${lon.toFixed(5)}.json?key=${encodeURIComponent(key)}&radius=2000&language=en-US`;
    const res = await fetch(url, { headers: { accept: "application/json" }, signal: feedTimeout(4000) }).catch(() => null);
    if (!res || !res.ok) return "";
    const data = await res.json().catch(() => ({})) as { addresses?: Array<{ address?: Record<string, string> }> };
    const a = data.addresses?.[0]?.address || {};
    return String(a.municipalitySubdivision || a.municipality || a.countrySecondarySubdivision || "").split(",")[0].trim().slice(0, 32);
  }, (v) => (v ? 30 * 86400 : 600)).catch(() => "");
}

/** Google News RSS -> headlines. Titles come as "Headline - Source"; <source> wins when present. */
export function parseGoogleNewsRss(xml: string, max = 10): { title: string; source: string }[] {
  const decode = (t: string) => t
    .replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, "$1")
    .replace(/&amp;/g, "&").replace(/&quot;/g, '"').replace(/&#39;/g, "'").replace(/&apos;/g, "'")
    .replace(/&lt;/g, "<").replace(/&gt;/g, ">").replace(/\s+/g, " ").trim();
  const out: { title: string; source: string }[] = [];
  const seen = new Set<string>();
  const itemRe = /<item>([\s\S]*?)<\/item>/gi;
  let m: RegExpExecArray | null;
  while ((m = itemRe.exec(xml)) !== null && out.length < max) {
    const rawTitle = decode(/<title>([\s\S]*?)<\/title>/i.exec(m[1])?.[1] || "");
    const tagSource = decode(/<source[^>]*>([\s\S]*?)<\/source>/i.exec(m[1])?.[1] || "");
    const dash = rawTitle.lastIndexOf(" - ");
    const source = tagSource || (dash > 0 ? rawTitle.slice(dash + 3) : "");
    const title = (source && rawTitle.endsWith(` - ${source}`) ? rawTitle.slice(0, -(source.length + 3)) : rawTitle).trim();
    if (title.length < 12) continue;
    const key = title.toLowerCase();
    if (seen.has(key)) continue;
    seen.add(key);
    out.push({ title: title.slice(0, 140), source: source.slice(0, 40) });
  }
  return out;
}

/** Puerto Rico gets Spanish headlines. */
export function isPuertoRicoLocation(loc: string, lat?: number, lon?: number): boolean {
  if (Number.isFinite(lat) && Number.isFinite(lon) && lat! >= 17.8 && lat! <= 18.6 && lon! >= -67.4 && lon! <= -65.2) return true;
  return /(\bPR\b|puerto rico)/i.test(loc);
}

/** Aborts an outbound feed request that hasn't answered in time (Google / TomTom can hang). */
function feedTimeout(ms: number): AbortSignal | undefined {
  return typeof AbortSignal !== "undefined" && typeof AbortSignal.timeout === "function" ? AbortSignal.timeout(ms) : undefined;
}

function tickerCache(): Cache | undefined {
  return typeof caches !== "undefined" ? (caches as unknown as { default?: Cache }).default : undefined;
}

async function peekCachedJson<T>(cacheKey: string): Promise<T | null> {
  const hit = await tickerCache()?.match(new Request(`https://ticker-cache.glz/${encodeURIComponent(cacheKey)}`)).catch(() => undefined);
  return hit ? await hit.json().catch(() => null) as T | null : null;
}

async function cachedJson<T>(
  cacheKey: string,
  ttlSeconds: number,
  produce: () => Promise<T>,
  ttlFor?: (value: T) => number,
  overwrite = false
): Promise<T> {
  const cache = tickerCache();
  const req = new Request(`https://ticker-cache.glz/${encodeURIComponent(cacheKey)}`);
  if (cache && !overwrite) {
    const hit = await cache.match(req).catch(() => undefined);
    if (hit) return await hit.json() as T;
  }
  const value = await produce();
  if (cache) {
    const ttl = ttlFor ? ttlFor(value) : ttlSeconds;
    await cache.put(req, new Response(JSON.stringify(value), {
      headers: { "content-type": "application/json", "cache-control": `public, max-age=${ttl}` }
    })).catch(() => undefined);
  }
  return value;
}

/** Resolves to `fallback` if `work` takes longer than `ms`, so one slow feed never sinks the response. */
export async function withinBudget<T>(work: Promise<T>, ms: number, fallback: T, label: string): Promise<T> {
  let timer: ReturnType<typeof setTimeout> | undefined;
  const timeout = new Promise<T>((resolve) => {
    timer = setTimeout(() => {
      console.error(JSON.stringify({ event: "ticker_feed_slow", feed: label, ms }));
      resolve(fallback);
    }, ms);
  });
  try {
    return await Promise.race([work.catch(() => fallback), timeout]);
  } finally {
    if (timer) clearTimeout(timer);
  }
}

/**
 * Live traffic near a point from the TomTom Traffic Incidents API (free tier: 2,500 requests/day).
 * Cached 5 minutes per ~1 km grid cell, so every TV and web viewer in one place shares one request.
 */
export async function fetchTickerTraffic(env: any, lat: number, lon: number, loc: string): Promise<{ incidents: TickerTrafficIncident[]; source: string }> {
  const key = String(env?.TOMTOM_API_KEY || "").trim();
  if (!key || !Number.isFinite(lat) || !Number.isFinite(lon) || (lat === 0 && lon === 0)) {
    return { incidents: [], source: key ? "no-location" : "no-key" };
  }
  return cachedJson(`traffic:v4:${lat.toFixed(2)},${lon.toFixed(2)}`, 300, async () => {
    const fields = "{incidents{type,geometry{type,coordinates},properties{iconCategory,magnitudeOfDelay,events{description},from,to,roadNumbers,delay,length}}}";
    const url = `https://api.tomtom.com/traffic/services/5/incidentDetails?key=${encodeURIComponent(key)}` +
      `&bbox=${trafficBoundingBox(lat, lon)}&fields=${encodeURIComponent(fields)}&language=en-US&timeValidityFilter=present`;
    const res = await fetch(url, { headers: { accept: "application/json" }, signal: feedTimeout(5000) }).catch(() => null);
    if (!res || !res.ok) {
      console.error(JSON.stringify({ event: "tomtom_traffic_failed", status: res?.status ?? 0 }));
      return { incidents: [], source: "tomtom-error" };
    }
    const incidents = parseTomTomIncidents(await res.json().catch(() => ({})), 6, isFloridaPoint(lat, lon));
    // Where each incident is ("ChampionsGate"), for [TRAFFIC | area | shield] in the ticker.
    await Promise.all(incidents.map(async (inc) => {
      const pt = (inc as any)._point as { lat: number; lon: number } | undefined;
      delete (inc as any)._point;
      const area = pt ? await trafficAreaName(env, pt.lat, pt.lon) : "";
      if (area) inc.area = area;
    }));
    if (!incidents.length) {
      incidents.push({ road: (loc || "LOCAL ROADS").toUpperCase().slice(0, 40), summary: "Roads clear · No active incidents reported", severity: "CLEAR" });
    }
    return { incidents, source: "tomtom" };
  }, (v) => (v.source === "tomtom" ? 300 : 60));
}

// ── Highway travel times (TomTom Routing, live traffic) ─────────────────────────────────────────
interface TravelPoint { name: string; lat: number; lon: number }
export interface TravelCorridor { id: string; road: string; a: TravelPoint; b: TravelPoint }

const P = {
  lakeland: { name: "Lakeland", lat: 28.0752, lon: -81.9510 },        // I-4 at US-98 (exit 32)
  us27: { name: "US-27", lat: 28.2263, lon: -81.6449 },               // I-4 at US-27 (exit 55)
  disney: { name: "Disney", lat: 28.3590, lon: -81.5110 },            // I-4 at SR-536 (exit 67)
  downtown: { name: "Downtown Orlando", lat: 28.5390, lon: -81.3820 }, // I-4 at SR-408 (exit 82)
  hainesCity: { name: "Haines City", lat: 28.1140, lon: -81.6240 },   // US-27 at US-17/92
  celebration: { name: "Celebration", lat: 28.3192, lon: -81.5410 },
  airport: { name: "Orlando Airport", lat: 28.4312, lon: -81.3081 }
};

/**
 * Central Florida highway segments. Each run asks TomTom for the fastest route between the two
 * points with live traffic; the points sit on the highway so that's the road it uses.
 * Toward Orlando before noon, away from it after (b → a).
 */
export const TRAVEL_CORRIDORS: TravelCorridor[] = [
  { id: "i4-lakeland-us27", road: "I-4", a: P.lakeland, b: P.us27 },
  { id: "i4-us27-disney", road: "I-4", a: P.us27, b: P.disney },
  { id: "i4-disney-downtown", road: "I-4", a: P.disney, b: P.downtown },
  { id: "us27-haines-i4", road: "US-27", a: P.hainesCity, b: P.us27 },
  { id: "sr417-celebration-airport", road: "SR-417", a: P.celebration, b: P.airport }
];

function distanceKm(lat1: number, lon1: number, lat2: number, lon2: number): number {
  const r = Math.PI / 180;
  const dLat = (lat2 - lat1) * r;
  const dLon = (lon2 - lon1) * r;
  const h = Math.sin(dLat / 2) ** 2 + Math.cos(lat1 * r) * Math.cos(lat2 * r) * Math.sin(dLon / 2) ** 2;
  return 12742 * Math.asin(Math.sqrt(h));
}

/** Corridors within ~80 km of the viewer, nearest first (at most `max`). */
export function corridorsNear(lat: number, lon: number, max = 4): TravelCorridor[] {
  return TRAVEL_CORRIDORS
    .map((c) => ({ c, d: distanceKm(lat, lon, (c.a.lat + c.b.lat) / 2, (c.a.lon + c.b.lon) / 2) }))
    .filter((x) => x.d <= 80)
    .sort((x, y) => x.d - y.d)
    .slice(0, max)
    .map((x) => x.c);
}

/** Hour of day in Eastern time (the corridors are all in Florida). */
function easternHour(nowMs: number): number {
  return Number(new Intl.DateTimeFormat("en-US", { timeZone: "America/New_York", hour: "numeric", hourCycle: "h23" }).format(new Date(nowMs)));
}

/** TomTom calculateRoute summary → minutes now, free-flow minutes and the delay. */
export function parseRouteSummary(payload: unknown): { minutes: number; delayMinutes: number } | null {
  const summary = (payload as { routes?: Array<{ summary?: Record<string, unknown> }> })?.routes?.[0]?.summary;
  const now = Number(summary?.travelTimeInSeconds);
  if (!summary || !Number.isFinite(now) || now <= 0) return null;
  const free = Number(summary.noTrafficTravelTimeInSeconds);
  const delaySec = Number.isFinite(free) && free > 0 ? Math.max(0, now - free) : Math.max(0, Number(summary.trafficDelayInSeconds) || 0);
  return { minutes: Math.max(1, Math.round(now / 60)), delayMinutes: Math.round(delaySec / 60) };
}

export function travelTimeItem(corridor: TravelCorridor, inbound: boolean, t: { minutes: number; delayMinutes: number }): TickerTrafficIncident {
  const [from, to] = inbound ? [corridor.a, corridor.b] : [corridor.b, corridor.a];
  const route = `${from.name} → ${to.name}`;
  const severity: TickerTrafficIncident["severity"] = t.delayMinutes >= 10 ? "MAJOR" : t.delayMinutes >= 4 ? "MODERATE" : "CLEAR";
  return {
    road: corridor.road, kind: "travel", route, minutes: t.minutes, delayMinutes: t.delayMinutes, severity,
    // Older apps only read `summary`, so it carries the whole line.
    summary: `${route} · ${t.minutes} min${t.delayMinutes > 0 ? ` (+${t.delayMinutes})` : ""}`
  };
}

/**
 * Live travel times on the main highways near the viewer. Each corridor and direction is cached
 * 10 minutes for everyone, so 5 corridors cost ~720 TomTom requests a day at most.
 */
export async function fetchTravelTimes(env: any, lat: number, lon: number, nowMs = Date.now()): Promise<TickerTrafficIncident[]> {
  const key = String(env?.TOMTOM_API_KEY || "").trim();
  if (!key || !Number.isFinite(lat) || !Number.isFinite(lon) || (lat === 0 && lon === 0)) return [];
  const inbound = easternHour(nowMs) < 12;
  const corridors = corridorsNear(lat, lon);
  const results = await Promise.all(corridors.map(async (c) => {
    const [from, to] = inbound ? [c.a, c.b] : [c.b, c.a];
    const t = await cachedJson(`travel:v1:${c.id}:${inbound ? "in" : "out"}`, 600, async () => {
      const url = `https://api.tomtom.com/routing/1/calculateRoute/${from.lat},${from.lon}:${to.lat},${to.lon}/json` +
        `?key=${encodeURIComponent(key)}&traffic=true&computeTravelTimeFor=all&routeRepresentation=summaryOnly&travelMode=car`;
      const res = await fetch(url, { headers: { accept: "application/json" }, signal: feedTimeout(5000) }).catch(() => null);
      if (!res || !res.ok) {
        console.error(JSON.stringify({ event: "tomtom_route_failed", corridor: c.id, status: res?.status ?? 0 }));
        return null;
      }
      return parseRouteSummary(await res.json().catch(() => ({})));
    }, (v) => (v ? 600 : 60)).catch(() => null);
    return t ? travelTimeItem(c, inbound, t) : null;
  }));
  return results.filter((x): x is TickerTrafficIncident => Boolean(x));
}

/**
 * Ticker headlines, cached 15 minutes per place: local (by location; Spanish for Puerto Rico
 * locations), US national, and Puerto Rico (Spanish). The apps show Local 4, National 4 and,
 * when the lineup has Puerto Rico channels, Puerto Rico 3.
 */
export async function fetchTickerNews(loc: string, lat?: number, lon?: number): Promise<TickerHeadline[]> {
  const spanish = isPuertoRicoLocation(loc, lat, lon);
  const lang: TickerHeadline["lang"] = spanish ? "es" : "en";
  const edition = spanish ? "hl=es-419&gl=US&ceid=US:es-419" : "hl=en-US&gl=US&ceid=US:en";
  const spanishEdition = "hl=es-419&gl=US&ceid=US:es-419";
  const city = loc.split(",")[0].trim();
  const get = async (url: string) => {
    const res = await fetch(url, { headers: { "user-agent": "Mozilla/5.0 GLZ-TV/2.0" }, signal: feedTimeout(5000) }).catch(() => null);
    if (!res || !res.ok) {
      console.error(JSON.stringify({ event: "ticker_news_feed_failed", status: res?.status ?? 0, url: url.replace(/\?.*/, "") }));
      return [];
    }
    return parseGoogleNewsRss(await res.text().catch(() => ""), 10);
  };
  // Local and Puerto Rico use Google News' location ("geo") feeds, the same kind of feed as the national
  // one; the search feed often comes back empty for server requests, so it's only a fallback.
  const geo = (place: string, ed: string) => `https://news.google.com/rss/headlines/section/geo/${encodeURIComponent(place)}?${ed}`;
  const search = (q: string, ed: string) => `https://news.google.com/rss/search?q=${encodeURIComponent(q)}&${ed}`;
  // Location feeds all at once (one slow feed doesn't hold up the others); first with 3+ items wins.
  // The search feed (last URL) is asked only when they all come up short.
  const firstWithResults = async (...urls: string[]) => {
    const fallback = urls.length > 1 ? urls[urls.length - 1] : "";
    const primary = fallback ? urls.slice(0, -1) : urls;
    const lists = await Promise.all(primary.map(get));
    const pick = (all: { title: string; source: string }[][]) =>
      all.find((items) => items.length >= 3) || all.reduce((a, b) => (b.length > a.length ? b : a), []);
    const best = pick(lists);
    if (best.length >= 3 || !fallback) return best;
    return pick([best, await get(fallback)]);
  };
  const build = async () => {
    const [local, national, pr] = await Promise.all([
      city
        ? firstWithResults(geo(spanish ? `${city}, Puerto Rico` : loc || city, edition), geo(city, edition), search(spanish ? `"${city}" Puerto Rico when:1d` : `"${city}" when:1d`, edition))
        : Promise.resolve([]),
      get(`https://news.google.com/rss?${edition}`),
      firstWithResults(geo("Puerto Rico", spanishEdition), search('"Puerto Rico" when:1d', spanishEdition))
    ]);
    const seen = new Set<string>();
    const take = (list: { title: string; source: string }[], scope: TickerHeadline["scope"], l: TickerHeadline["lang"]) =>
      list.filter((n) => {
        const key = n.title.toLowerCase();
        if (seen.has(key)) return false;
        seen.add(key);
        return true;
      }).map((n) => ({ ...n, scope, lang: l }));
    // National first so a story on both lists stays national; local and PR get what's left.
    const nationalItems = take(national, "national", lang);
    const items = [...take(local, "local", lang), ...nationalItems, ...take(pr, "pr", "es")];
    console.log(JSON.stringify({
      event: "ticker_news_built", city, local: items.filter((i) => i.scope === "local").length,
      national: nationalItems.length, pr: items.filter((i) => i.scope === "pr").length
    }));
    return items;
  };
  const cacheKey = `news:v4:${lang}:${city.toLowerCase()}`;
  const lastGoodKey = `news:last:${lang}:${city.toLowerCase()}`;
  // Full results are kept 15 minutes; results missing local news only 3, so local gets another try soon
  // without every request refetching every feed.
  const items = await cachedJson(cacheKey, 900, build, (v) => (city && !v.some((h) => h.scope === "local") ? 180 : 900));
  if (items.length) {
    await cachedJson(lastGoodKey, 6 * 3600, async () => items, undefined, true).catch(() => undefined);
    return items;
  }
  // Google didn't answer: keep showing the last headlines we had (up to 6 hours old) instead of none.
  return await peekCachedJson<TickerHeadline[]>(lastGoodKey) || [];
}

function tickerParams(request: Request) {
  const url = new URL(request.url);
  return {
    lat: Number(url.searchParams.get("lat") || 0),
    lon: Number(url.searchParams.get("lon") || 0),
    loc: String(url.searchParams.get("loc") || "").trim().slice(0, 80)
  };
}

export async function webTrafficFeed(request: Request, env: any, deps: WebTvDeps): Promise<Response> {
  await resolveWebSession(request, env, deps, true);
  const { lat, lon, loc } = tickerParams(request);
  const [{ incidents, source }, travel] = await Promise.all([
    withinBudget(fetchTickerTraffic(env, lat, lon, loc), 8000, { incidents: [] as TickerTrafficIncident[], source: "slow" }, "traffic"),
    withinBudget(fetchTravelTimes(env, lat, lon), 8000, [] as TickerTrafficIncident[], "travel")
  ]);
  return deps.json({ incidents: [...travel, ...incidents], source, updatedAtMs: Date.now() }, 200, { "cache-control": "private, max-age=180" });
}

export async function webNewsFeed(request: Request, env: any, deps: WebTvDeps): Promise<Response> {
  await resolveWebSession(request, env, deps, true);
  const { lat, lon, loc } = tickerParams(request);
  const headlines = await withinBudget(fetchTickerNews(loc, lat, lon), 9000, [] as TickerHeadline[], "news");
  return deps.json({ headlines }, 200, { "cache-control": "private, max-age=600" });
}

// ── Flights (bluebird ticker) ───────────────────────────────────────────────────────────────────
// Two kinds of ticker items:
//  • "overhead": the nearest airborne aircraft around the TV's location, from the adsb.lol community
//    ADS-B network (free, no key), with the route looked up from adsbdb.com by callsign.
//  • "departure" / "arrival": notable FAA NAS airport statuses (free, no key) plus live airport
//    departures/arrivals from adsb.lol around the configured airport (or AeroDataBox when keyed).
// Everything is cached at the Hub so every TV at one location shares one upstream request.

export interface TickerFlight {
  kind: "overhead" | "departure" | "arrival";
  /** Callsign ("DAL1452") for overhead, flight number ("B6 1123") or airport code ("TPA") for board/status. */
  flight: string;
  airline?: string;
  airlineIata?: string;
  airlineLogo?: string;
  origin?: string;
  originCity?: string;
  destination?: string;
  destinationCity?: string;
  aircraft?: string;
  altitudeFt?: number;
  trend?: "CLIMBING" | "DESCENDING" | "LEVEL";
  distanceMi?: number;
  bearing?: string;
  /** Board items: local scheduled time "3:45 PM", gate, status label, airport IATA. */
  time?: string;
  gate?: string;
  status?: string;
  airport?: string;
  squawk?: string;
  emergency?: boolean;
  isPrivate?: boolean;
}

const OVERHEAD_LIMIT = 4;
const BOARD_LIMIT = 6;
const COMPASS = ["N", "NE", "E", "SE", "S", "SW", "W", "NW"];

/** Common ICAO 3-letter callsign prefix → 2-letter IATA code for airline logo lookup. */
const ICAO_TO_IATA: Record<string, string> = {
  AAL: "AA", DAL: "DL", UAL: "UA", SWA: "WN", JBU: "B6", NKS: "NK", FFT: "F9",
  ASA: "AS", HAL: "HA", SCX: "SY", AAY: "G4", MXY: "MX", MXP: "MX", SKW: "OO",
  RPA: "YX", ENY: "MQ", EDV: "9E", PDT: "PT", PSA: "OH", ASH: "YV", JIA: "OH",
  QXE: "QX", FDX: "FX", UPS: "5X", ATN: "8C", GTI: "5Y", ACA: "AC", WJA: "WS",
  ROU: "RV", TSC: "TS", FLE: "F8", AMX: "AM", VOI: "Y4", VIV: "VB", AVA: "AV",
  CMP: "CM", LPE: "LP", LAN: "LA", TAM: "JJ", AZU: "AD", GLO: "G3", BAW: "BA",
  VIR: "VS", AFR: "AF", KLM: "KL", DLH: "LH", SWR: "LX", AUA: "OS", IBE: "IB",
  EIN: "EI", SAS: "SK", FIN: "AY", TAP: "TP", ITY: "AZ", LOT: "LO", THY: "TK",
  UAE: "EK", ETD: "EY", QTR: "QR", SVA: "SV", ELY: "LY", ETH: "ET", RAM: "AT",
  ANA: "NH", JAL: "JL", KAL: "KE", AAR: "OZ", CPA: "CX", SIA: "SQ", EVA: "BR",
  CAL: "CI", QFA: "QF", ANZ: "NZ", AIC: "AI", BWA: "BW", CAY: "KX", BAH: "UP"
};

/** Major US, PR & Caribbean airport coordinates for free adsb.lol airport activity when no AeroDataBox key is set. */
const AIRPORT_COORDS: Record<string, [number, number]> = {
  TPA: [27.9755, -82.5332], PIE: [27.9102, -82.6874], SRQ: [27.3954, -82.5544],
  MCO: [28.4312, -81.3081], SFB: [28.7776, -81.2375], DAB: [29.1799, -81.0581],
  MIA: [25.7959, -80.2870], FLL: [26.0726, -80.1527], PBI: [26.6832, -80.0956],
  RSW: [26.5362, -81.7552], JAX: [30.4941, -81.6879], TLH: [30.3965, -84.3503],
  SJU: [18.4394, -66.0018], BQN: [18.4949, -67.1294], PSE: [18.0083, -66.5630],
  ATL: [33.6407, -84.4277], CLT: [35.2140, -80.9431], RDU: [35.8801, -78.7880],
  JFK: [40.6413, -73.7781], LGA: [40.7769, -73.8740], EWR: [40.6895, -74.1745],
  BOS: [42.3656, -71.0096], PHL: [39.8744, -75.2424], DCA: [38.8512, -77.0402],
  IAD: [38.9531, -77.4565], BWI: [39.1774, -76.6684], ORD: [41.9742, -87.9073],
  MDW: [41.7868, -87.7522], DTW: [42.2162, -83.3554], MSP: [44.8848, -93.2223],
  DFW: [32.8998, -97.0403], DAL: [32.8471, -96.8518], IAH: [29.9902, -95.3368],
  HOU: [29.6454, -95.2789], AUS: [30.1975, -97.6664], DEN: [39.8561, -104.6737],
  SLC: [40.7899, -111.9791], PHX: [33.4373, -112.0078], LAS: [36.0840, -115.1537],
  LAX: [33.9416, -118.4085], SFO: [37.6213, -122.3790], SAN: [32.7338, -117.1933],
  SEA: [47.4502, -122.3088], PDX: [45.5898, -122.5951], BNA: [36.1263, -86.6774],
  MSY: [29.9934, -90.2580], STL: [38.7487, -90.3700], MCI: [39.2976, -94.7139],
  HNL: [21.3187, -157.9225]
};

export function airlineLogoUrl(iata?: string): string | undefined {
  const code = String(iata || "").trim().toUpperCase();
  if (!/^[A-Z0-9]{2}$/.test(code)) return undefined;
  return `https://www.gstatic.com/flights/airline_logos/70px/${code}.png`;
}

export function resolveAirlineIata(flightOrIcao?: string, iataHint?: string): string | undefined {
  const hint = String(iataHint || "").trim().toUpperCase();
  if (/^[A-Z0-9]{2}$/.test(hint)) return hint;
  const raw = String(flightOrIcao || "").trim().toUpperCase();
  const spaceIata = /^([A-Z0-9]{2})\s+\d+/.exec(raw);
  if (spaceIata) return spaceIata[1];
  const icaoPrefix = /^([A-Z]{3})\d*/.exec(raw);
  if (icaoPrefix && ICAO_TO_IATA[icaoPrefix[1]]) return ICAO_TO_IATA[icaoPrefix[1]];
  return undefined;
}

/** Distance in statute miles and compass bearing from (lat1, lon1) to (lat2, lon2). */
export function distanceAndBearing(lat1: number, lon1: number, lat2: number, lon2: number): { miles: number; bearing: string } {
  const rad = Math.PI / 180;
  const dLat = (lat2 - lat1) * rad;
  const dLon = (lon2 - lon1) * rad;
  const a = Math.sin(dLat / 2) ** 2 + Math.cos(lat1 * rad) * Math.cos(lat2 * rad) * Math.sin(dLon / 2) ** 2;
  const miles = 3958.8 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
  const y = Math.sin(dLon) * Math.cos(lat2 * rad);
  const x = Math.cos(lat1 * rad) * Math.sin(lat2 * rad) - Math.sin(lat1 * rad) * Math.cos(lat2 * rad) * Math.cos(dLon);
  const deg = (Math.atan2(y, x) / rad + 360) % 360;
  return { miles, bearing: COMPASS[Math.round(deg / 45) % 8] };
}

/**
 * adsb.lol v2 aircraft list → the nearest airborne flights with a callsign, closest first.
 * Ground traffic, gliders/balloons without callsigns and anything under 500 ft are left out.
 */
export function parseAdsbAircraft(payload: any, lat: number, lon: number, limit = OVERHEAD_LIMIT): TickerFlight[] {
  const list: any[] = Array.isArray(payload?.ac) ? payload.ac : Array.isArray(payload?.aircraft) ? payload.aircraft : [];
  const flights: TickerFlight[] = [];
  for (const ac of list) {
    const callsign = String(ac?.flight ?? "").trim().toUpperCase();
    const alt = typeof ac?.alt_baro === "number" ? ac.alt_baro : typeof ac?.alt_geom === "number" ? ac.alt_geom : NaN;
    if (!callsign || !Number.isFinite(alt) || alt < 500) continue;
    if (typeof ac?.lat !== "number" || typeof ac?.lon !== "number") continue;
    const { miles, bearing } = distanceAndBearing(lat, lon, ac.lat, ac.lon);
    const rate = typeof ac?.baro_rate === "number" ? ac.baro_rate : typeof ac?.geom_rate === "number" ? ac.geom_rate : 0;
    const airlineIata = resolveAirlineIata(callsign);
    const airlineLogo = airlineLogoUrl(airlineIata);
    const squawk = String(ac?.squawk ?? "").trim();
    const emergency = squawk === "7700" || squawk === "7600";
    const isPrivate = !airlineIata && /^N\d[A-Z0-9]{1,5}$/.test(callsign);
    flights.push({
      kind: "overhead",
      flight: callsign,
      ...(airlineIata ? { airlineIata } : {}),
      ...(airlineLogo ? { airlineLogo } : {}),
      aircraft: typeof ac?.t === "string" ? ac.t.trim() : undefined,
      altitudeFt: Math.round(alt / 100) * 100,
      trend: rate > 500 ? "CLIMBING" : rate < -500 ? "DESCENDING" : "LEVEL",
      distanceMi: Math.round(miles),
      bearing,
      ...(squawk ? { squawk } : {}),
      ...(emergency ? { emergency } : {}),
      ...(isPrivate ? { isPrivate } : {})
    });
  }
  flights.sort((a, b) => (a.distanceMi ?? 0) - (b.distanceMi ?? 0));
  return flights.slice(0, limit);
}

/** adsbdb /v0/callsign response → airline, IATA code, logo, and route (IATA codes and cities); null when unknown. */
export function parseAdsbdbRoute(payload: any): Pick<TickerFlight, "airline" | "airlineIata" | "airlineLogo" | "origin" | "originCity" | "destination" | "destinationCity"> | null {
  const route = payload?.response?.flightroute;
  if (!route || typeof route !== "object") return null;
  const code = (ap: any) => String(ap?.iata_code || ap?.icao_code || "").trim().toUpperCase() || undefined;
  const city = (ap: any) => String(ap?.municipality || ap?.name || "").trim() || undefined;
  const airlineIata = resolveAirlineIata(route?.callsign, route?.airline?.iata);
  const airlineLogo = airlineLogoUrl(airlineIata);
  return {
    airline: String(route?.airline?.name || "").trim() || undefined,
    ...(airlineIata ? { airlineIata } : {}),
    ...(airlineLogo ? { airlineLogo } : {}),
    origin: code(route.origin),
    originCity: city(route.origin),
    destination: code(route.destination),
    destinationCity: city(route.destination)
  };
}

async function flightRoute(callsign: string): Promise<ReturnType<typeof parseAdsbdbRoute>> {
  // Routes don't change during the day: cache six hours per callsign (misses for an hour).
  return cachedJson(`flight-route:v1:${callsign}`, 6 * 3600, async () => {
    const res = await fetch(`https://api.adsbdb.com/v0/callsign/${encodeURIComponent(callsign)}`, {
      headers: { accept: "application/json" }, signal: feedTimeout(3000)
    }).catch(() => null);
    if (!res || !res.ok) return null;
    return parseAdsbdbRoute(await res.json().catch(() => ({})));
  }, (v) => (v ? 6 * 3600 : 3600));
}

const overheadRadius = (nm: number) => Math.min(Math.max(Math.round(nm), 3), 50);
const overheadCacheKey = (lat: number, lon: number, nm: number) => `flights-overhead:v1:${lat.toFixed(2)},${lon.toFixed(2)}:${nm}`;

/** Nearest aircraft around a point, cached 90 s per ~5 km cell. */
export async function fetchOverheadFlights(lat: number, lon: number, radiusNm = 15): Promise<TickerFlight[]> {
  if (!Number.isFinite(lat) || !Number.isFinite(lon) || (lat === 0 && lon === 0)) return [];
  const nm = overheadRadius(radiusNm);
  return cachedJson(overheadCacheKey(lat, lon, nm), 90, async () => {
    const res = await fetch(`https://api.adsb.lol/v2/lat/${lat.toFixed(4)}/lon/${lon.toFixed(4)}/dist/${nm}`, {
      headers: { accept: "application/json" }, signal: feedTimeout(5000)
    }).catch(() => null);
    if (!res || !res.ok) {
      console.error(JSON.stringify({ event: "adsb_overhead_failed", status: res?.status ?? 0 }));
      return [];
    }
    return withRoutes(parseAdsbAircraft(await res.json().catch(() => ({})), lat, lon));
  }, (v) => (v.length ? 90 : 60));
}

/** Adds airline, logo and route to flights known only by callsign. */
async function withRoutes(flights: TickerFlight[]): Promise<TickerFlight[]> {
  await Promise.all(flights.map(async (f) => {
    const route = await flightRoute(f.flight).catch(() => null);
    if (route) Object.assign(f, Object.fromEntries(Object.entries(route).filter(([, v]) => v !== undefined)));
  }));
  return flights;
}

const ADSB_API = "https://api.adsb.lol/v2";
const MAX_AIRCRAFT_LIST_BYTES = 1_500_000;

/** How long a TV's own answer is shared: TVs refresh every five minutes, so one of them asks for the whole area. */
const POSTED_FLIGHTS_TTL = 300;

/**
 * adsb.lol allows 500 requests a day per IP address, and Workers share theirs with other Cloudflare customers,
 * so the Hub is often refused (429). When it has no aircraft to show, the TV gets this URL to ask from its own
 * connection, and posts the answer back (postedOverheadFlights). Browsers can't: adsb.lol sends no CORS headers.
 */
export function overheadFlightsSource(flights: TickerFlight[], lat: number, lon: number, settings: FlightSettings): string | undefined {
  if (!settings.enabled || flights.some((f) => f.kind === "overhead")) return undefined;
  if (!Number.isFinite(lat) || !Number.isFinite(lon) || (lat === 0 && lon === 0)) return undefined;
  // Two decimals (about a kilometer) are plenty for a 15-mile circle.
  return `${ADSB_API}/lat/${lat.toFixed(2)}/lon/${lon.toFixed(2)}/dist/${overheadRadius(settings.radiusNm)}`;
}

/** The aircraft list a paired TV fetched from overheadFlightsSource → ticker flights, shared with the other TVs and web viewers there. */
export async function postedOverheadFlights(request: Request, lat: number, lon: number, settings: FlightSettings): Promise<TickerFlight[]> {
  if (!settings.enabled || !Number.isFinite(lat) || !Number.isFinite(lon) || (lat === 0 && lon === 0)) return [];
  if (Number(request.headers.get("content-length") || 0) > MAX_AIRCRAFT_LIST_BYTES) return [];
  const text = await request.text();
  if (text.length > MAX_AIRCRAFT_LIST_BYTES) return [];
  let payload: unknown;
  try { payload = JSON.parse(text); } catch { return []; }
  const nm = overheadRadius(settings.radiusNm);
  const flights = parseAdsbAircraft(payload, lat, lon)
    .filter((f) => /^[A-Z0-9]{2,8}$/.test(f.flight) && (f.distanceMi ?? 0) <= nm * 1.2);
  return cachedJson(overheadCacheKey(lat, lon, nm), POSTED_FLIGHTS_TTL, () => withRoutes(flights), undefined, true);
}

/** "2026-12-20 15:45-05:00" → "3:45 PM" (the airport's local time as AeroDataBox gives it). */
export function boardTimeLabel(local: unknown): string {
  const m = /(\d{1,2}):(\d{2})/.exec(String(local ?? "").split(" ")[1] ?? String(local ?? ""));
  if (!m) return "";
  const h = Number(m[1]);
  return `${h % 12 === 0 ? 12 : h % 12}:${m[2]} ${h < 12 ? "AM" : "PM"}`;
}

function boardStatus(raw: unknown, scheduled: unknown, revised: unknown): string {
  const s = String(raw ?? "").toLowerCase();
  if (s.includes("cancel")) return "CANCELED";
  if (s.includes("divert")) return "DIVERTED";
  if (s.includes("boarding")) return "BOARDING";
  if (s.includes("gateclosed") || s.includes("gate closed")) return "GATE CLOSED";
  if (s.includes("departed") || s.includes("enroute") || s.includes("en route")) return "DEPARTED";
  if (s.includes("arrived") || s.includes("landed")) return "LANDED";
  if (s.includes("approach")) return "APPROACHING";
  const a = Date.parse(String(scheduled ?? "").replace(" ", "T"));
  const b = Date.parse(String(revised ?? "").replace(" ", "T"));
  if (Number.isFinite(a) && Number.isFinite(b)) {
    const late = Math.round((b - a) / 60000);
    if (late >= 15) return `DELAYED ${late}M`;
  }
  if (s.includes("delay")) return "DELAYED";
  return "ON TIME";
}

/** AeroDataBox FIDS response → departures then arrivals, soonest first, BOARD_LIMIT of each. */
export function parseAeroDataBoxBoard(payload: any, airport: string, nowMs = Date.now()): TickerFlight[] {
  const out: TickerFlight[] = [];
  for (const [key, kind] of [["departures", "departure"], ["arrivals", "arrival"]] as const) {
    const rows: any[] = Array.isArray(payload?.[key]) ? payload[key] : [];
    const items = rows.map((row) => {
      const mv = row?.movement ?? row?.[kind === "departure" ? "departure" : "arrival"] ?? {};
      const scheduled = mv?.scheduledTime?.local ?? mv?.scheduledTimeLocal;
      const revised = mv?.revisedTime?.local ?? mv?.revisedTimeLocal;
      const when = Date.parse(String(mv?.scheduledTime?.utc ?? "").replace(" ", "T").replace(/Z?$/, "Z"));
      const other = mv?.airport ?? {};
      const flightNum = String(row?.number ?? "").trim();
      const airlineIata = resolveAirlineIata(flightNum, row?.airline?.iata);
      const airlineLogo = airlineLogoUrl(airlineIata);
      const f: TickerFlight = {
        kind,
        flight: flightNum,
        airline: String(row?.airline?.name ?? "").trim() || undefined,
        ...(airlineIata ? { airlineIata } : {}),
        ...(airlineLogo ? { airlineLogo } : {}),
        aircraft: String(row?.aircraft?.model ?? "").trim() || undefined,
        time: boardTimeLabel(revised ?? scheduled),
        gate: String(mv?.gate ?? "").trim() || undefined,
        status: boardStatus(row?.status, scheduled, revised),
        airport,
        ...(kind === "departure"
          ? { destination: String(other?.iata ?? "").trim() || undefined, destinationCity: String(other?.municipalityName ?? other?.name ?? "").trim() || undefined }
          : { origin: String(other?.iata ?? "").trim() || undefined, originCity: String(other?.municipalityName ?? other?.name ?? "").trim() || undefined })
      };
      return { f, when: Number.isFinite(when) ? when : nowMs };
    }).filter(({ f }) => f.flight && f.time);
    items.sort((a, b) => a.when - b.when);
    out.push(...items.slice(0, BOARD_LIMIT).map(({ f }) => f));
  }
  return out;
}

/** Nearest airports in AIRPORT_COORDS within maxMiles of (lat, lon), closest first. */
export function nearestAirports(lat: number, lon: number, maxMiles = 120): string[] {
  if (!Number.isFinite(lat) || !Number.isFinite(lon) || (lat === 0 && lon === 0)) return [];
  const hits: { code: string; miles: number }[] = [];
  for (const [code, [apLat, apLon]] of Object.entries(AIRPORT_COORDS)) {
    const { miles } = distanceAndBearing(lat, lon, apLat, apLon);
    if (miles <= maxMiles) hits.push({ code, miles });
  }
  hits.sort((a, b) => a.miles - b.miles);
  return hits.map((h) => h.code);
}

/**
 * FAA NAS Status (https://nasstatus.faa.gov/api/airport-events) → notable ground stops,
 * ground delay programs, arrival/departure delays, and closures (100% free, no API key).
 * Always scoped to `focusAirport` or airports within 120 mi of `(lat, lon)` so distant hubs
 * like SEA/YYC never leak into unrelated locations (e.g. 33896 in Central Florida).
 */
export function parseFaaAirportEvents(payload: any, focusAirport = "", lat = 0, lon = 0): TickerFlight[] {
  const list: any[] = Array.isArray(payload) ? payload : Array.isArray(payload?.events) ? payload.events : [];
  const focus = String(focusAirport || "").trim().toUpperCase();
  const nearby = !focus ? new Set(nearestAirports(lat, lon, 120)) : null;
  if (!focus && (!nearby || nearby.size === 0)) return [];
  const out: TickerFlight[] = [];
  for (const ev of list) {
    const code = String(ev?.airportId ?? "").trim().toUpperCase();
    if (!/^[A-Z]{3}$/.test(code)) continue;
    if (focus && code !== focus) continue;
    if (nearby && !nearby.has(code)) continue;
    const city = String(ev?.airportLongName ?? "").split(",")[0]?.trim() || code;
    if (ev?.airportClosure) {
      out.push({ kind: "departure", flight: code, airline: "FAA NAS", airport: code, destination: code, destinationCity: city, status: "CLOSED" });
      continue;
    }
    if (ev?.groundStop) {
      const reason = String(ev.groundStop?.impactingCondition ?? "").trim();
      out.push({ kind: "departure", flight: code, airline: "FAA NAS", airport: code, destination: code, destinationCity: reason ? `${city} (${reason})` : city, status: "GROUND STOP" });
    }
    if (ev?.groundDelay) {
      const mins = Math.round(Number(ev.groundDelay?.avgDelay ?? 0));
      const reason = String(ev.groundDelay?.impactingCondition ?? "").trim();
      out.push({ kind: "arrival", flight: code, airline: "FAA NAS", airport: code, origin: code, originCity: reason ? `${city} (${reason})` : city, status: mins > 0 ? `DELAYED ${mins}M` : "DELAYED" });
    }
    if (ev?.departureDelay) {
      const mins = Math.round(Number(ev.departureDelay?.averageDelay ?? 0));
      const reason = String(ev.departureDelay?.reason ?? "").trim();
      out.push({ kind: "departure", flight: code, airline: "FAA NAS", airport: code, destination: code, destinationCity: reason ? `${city} (${reason})` : city, status: mins > 0 ? `DELAYED ${mins}M` : "DELAYED" });
    }
    if (ev?.arrivalDelay) {
      const mins = Math.round(Number(ev.arrivalDelay?.averageDelay ?? 0));
      const reason = String(ev.arrivalDelay?.reason ?? "").trim();
      out.push({ kind: "arrival", flight: code, airline: "FAA NAS", airport: code, origin: code, originCity: reason ? `${city} (${reason})` : city, status: mins > 0 ? `DELAYED ${mins}M` : "DELAYED" });
    }
  }
  return out.slice(0, focus ? 4 : 3);
}

/** Free FAA NAS Status scoped to the configured airport or airports within 120 mi of (lat, lon). */
export async function fetchFaaAirportStatuses(focusAirport = "", lat = 0, lon = 0): Promise<TickerFlight[]> {
  const iata = String(focusAirport || "").trim().toUpperCase();
  const scopeKey = /^[A-Z]{3}$/.test(iata)
    ? iata
    : (Number.isFinite(lat) && Number.isFinite(lon) && (lat !== 0 || lon !== 0) ? `${lat.toFixed(1)},${lon.toFixed(1)}` : "NONE");
  if (scopeKey === "NONE") return [];
  return cachedJson(`flights-faa:v2:${scopeKey}`, 300, async () => {
    const res = await fetch("https://nasstatus.faa.gov/api/airport-events", {
      headers: { accept: "application/json" }, signal: feedTimeout(4000)
    }).catch(() => null);
    if (!res || !res.ok) return [];
    return parseFaaAirportEvents(await res.json().catch(() => ([])), iata, lat, lon);
  }, (v) => (v.length ? 300 : 180));
}

/** Free live airport departures & arrivals via adsb.lol around a known airport when AERODATABOX_API_KEY is unset. */
export async function fetchFreeAirportBoard(airport: string): Promise<TickerFlight[]> {
  const iata = String(airport || "").trim().toUpperCase();
  const coords = AIRPORT_COORDS[iata];
  if (!coords) return [];
  return cachedJson(`flights-free-board:v1:${iata}`, 120, async () => {
    const [lat, lon] = coords;
    const res = await fetch(`https://api.adsb.lol/v2/lat/${lat.toFixed(4)}/lon/${lon.toFixed(4)}/dist/12`, {
      headers: { accept: "application/json" }, signal: feedTimeout(5000)
    }).catch(() => null);
    if (!res || !res.ok) return [];
    const list = parseAdsbAircraft(await res.json().catch(() => ({})), lat, lon, 24)
      .filter((f) => (f.altitudeFt ?? 0) > 0 && (f.altitudeFt ?? 0) <= 10000 && (f.trend === "CLIMBING" || f.trend === "DESCENDING"));
    const deps = list.filter((f) => f.trend === "CLIMBING").slice(0, 3).map((f): TickerFlight => ({ ...f, kind: "departure", airport: iata, status: "DEPARTED" }));
    const arrs = list.filter((f) => f.trend === "DESCENDING").slice(0, 3).map((f): TickerFlight => ({ ...f, kind: "arrival", airport: iata, status: "APPROACHING" }));
    const combined = [...deps, ...arrs];
    await Promise.all(combined.map(async (f) => {
      const route = await flightRoute(f.flight).catch(() => null);
      if (route) Object.assign(f, Object.fromEntries(Object.entries(route).filter(([, v]) => v !== undefined)));
    }));
    return combined;
  }, (v) => (v.length ? 120 : 60));
}

/** Airport board for an IATA code (or nearest local airport within 65 mi): FAA NAS + AeroDataBox or free adsb.lol. */
export async function fetchAirportBoard(env: any, airport: string, lat = 0, lon = 0): Promise<TickerFlight[]> {
  const explicitIata = String(airport || "").trim().toUpperCase();
  const iata = /^[A-Z]{3}$/.test(explicitIata) ? explicitIata : (nearestAirports(lat, lon, 65)[0] || "");
  const key = String(env?.AERODATABOX_API_KEY || "").trim();
  const faaPromise = fetchFaaAirportStatuses(explicitIata, lat, lon).catch(() => [] as TickerFlight[]);
  if (!/^[A-Z]{3}$/.test(iata)) return faaPromise;
  if (!key) {
    const [faa, freeBoard] = await Promise.all([faaPromise, fetchFreeAirportBoard(iata).catch(() => [] as TickerFlight[])]);
    return [...faa, ...freeBoard];
  }
  const host = String(env?.AERODATABOX_HOST || "aerodatabox.p.rapidapi.com").trim();
  const adbPromise = cachedJson(`flights-board:v1:${iata}`, 900, async () => {
    const url = `https://${host}/flights/airports/iata/${iata}?offsetMinutes=-30&durationMinutes=180&withLeg=false` +
      "&direction=Both&withCancelled=true&withCodeshared=false&withCargo=false&withPrivate=false&withLocation=false";
    const res = await fetch(url, {
      headers: { accept: "application/json", "x-rapidapi-key": key, "x-rapidapi-host": host },
      signal: feedTimeout(6000)
    }).catch(() => null);
    if (!res || !res.ok) {
      console.error(JSON.stringify({ event: "aerodatabox_board_failed", airport: iata, status: res?.status ?? 0 }));
      return [];
    }
    return parseAeroDataBoxBoard(await res.json().catch(() => ({})), iata);
  }, (v) => (v.length ? 900 : 300));
  const [faa, adb] = await Promise.all([faaPromise, adbPromise]);
  return [...faa, ...adb];
}

/** Site flight settings → what the ticker shows. Missing settings mean overhead only, 15 nm. */
export interface FlightSettings { enabled: boolean; airport: string; radiusNm: number }

export async function fetchTickerFlights(env: any, lat: number, lon: number, settings: FlightSettings): Promise<TickerFlight[]> {
  if (!settings.enabled) return [];
  const [overhead, board] = await Promise.all([
    fetchOverheadFlights(lat, lon, settings.radiusNm).catch(() => [] as TickerFlight[]),
    fetchAirportBoard(env, settings.airport, lat, lon).catch(() => [] as TickerFlight[])
  ]);
  return [...overhead, ...board];
}

/** Flight settings for a location (sites row); overhead flights within 15 nm when nothing is set. */
export async function flightSettingsForSite(env: any, deps: Pick<WebTvDeps, "supabaseJson">, siteId: string): Promise<FlightSettings> {
  const fallback: FlightSettings = { enabled: true, airport: "", radiusNm: 15 };
  if (!siteId) return fallback;
  const rows = await deps.supabaseJson(
    env,
    `/rest/v1/sites?id=eq.${encodeURIComponent(siteId)}&select=flights_enabled,flight_airport,flight_radius_nm`
  ).catch(() => []) as Record<string, unknown>[];
  const site = Array.isArray(rows) ? rows[0] : undefined;
  if (!site) return fallback;
  return {
    enabled: site.flights_enabled !== false,
    airport: typeof site.flight_airport === "string" ? site.flight_airport.trim().toUpperCase() : "",
    radiusNm: typeof site.flight_radius_nm === "number" ? site.flight_radius_nm : 15
  };
}

/** GET /api/v1/web/flights?lat=&lon= — flight ticker items for a Web TV viewer, using its location's settings. */
export async function webFlightsFeed(request: Request, env: any, deps: WebTvDeps): Promise<Response> {
  const { viewer } = await resolveWebSession(request, env, deps, true);
  const { lat, lon } = tickerParams(request);
  const settings = await flightSettingsForSite(env, deps, viewer.site_id ? String(viewer.site_id) : "");
  const flights = await withinBudget(fetchTickerFlights(env, lat, lon, settings), 8000, [] as TickerFlight[], "flights");
  return deps.json({ flights }, 200, { "cache-control": "private, max-age=90" });
}
