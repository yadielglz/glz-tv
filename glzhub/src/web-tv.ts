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

function normalizeViewerSettings(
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

  const [playlistsRes, eventsRes, moviesRes, radioRes, sitesRes, syncRes] = await Promise.allSettled([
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
    readSubscriberSyncState(deps.supabaseJson, env, ownerId, siteId || null)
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
  const movies = moviesRes.status === "fulfilled" && Array.isArray(moviesRes.value) ? moviesRes.value : [];
  const stations = radioRes.status === "fulfilled" && Array.isArray(radioRes.value) ? radioRes.value : [];
  const sites = sitesRes.status === "fulfilled" && Array.isArray(sitesRes.value) ? sitesRes.value : [];
  const site = (sites[0] || null) as Record<string, unknown> | null;
  const syncState = syncRes.status === "fulfilled" ? syncRes.value : emptySyncState(false);

  const primaryPlaylistId = (playlists[0] as Record<string, unknown> | undefined)?.id || null;
  const viewerWeatherLoc = String(viewer.weather_location || "").trim();
  const siteWeatherLoc = String(site?.weather_location || "").trim();
  const effectiveWeatherLocation = viewerWeatherLoc || siteWeatherLoc;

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
          heroImageUrl: site.hero_image_url || ""
        }
      : {
          id: null,
          name: "",
          guestName: viewer.display_name || "",
          weatherLocation: effectiveWeatherLocation,
          heroImageUrl: ""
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

// ── Server-Side Multi-Source Live Traffic (Waze + Google News RSS) ───────────
export async function webTrafficFeed(
  request: Request,
  env: any,
  deps: WebTvDeps
): Promise<Response> {
  await resolveWebSession(request, env, deps, true);
  const url = new URL(request.url);
  const lat = Number(url.searchParams.get("lat") || 0);
  const lon = Number(url.searchParams.get("lon") || 0);
  const loc = String(url.searchParams.get("loc") || "").trim();

  const incidents: { road: string; summary: string; severity: string }[] = [];
  let wazeConfirmedLive = false;

  if (Number.isFinite(lat) && Number.isFinite(lon) && (lat !== 0 || lon !== 0)) {
    const top = lat + 0.22;
    const bottom = lat - 0.22;
    const left = lon - 0.24;
    const right = lon + 0.24;
    const q = `top=${top}&bottom=${bottom}&left=${left}&right=${right}&ma=200&mj=100&mu=20`;
    const urls = lon < -30
      ? [`https://www.waze.com/rtserver/web/TGeoRSS?${q}`, `https://www.waze.com/row-rtserver/web/TGeoRSS?${q}`]
      : [`https://www.waze.com/row-rtserver/web/TGeoRSS?${q}`, `https://www.waze.com/rtserver/web/TGeoRSS?${q}`];

    for (const wUrl of urls) {
      try {
        const res = await fetch(wUrl, {
          headers: {
            "user-agent": "Mozilla/5.0 (Linux; Android 13; TV) AppleWebKit/537.36 Chrome/124.0.0.0 Safari/537.36",
            referer: "https://www.waze.com/live-map/",
            accept: "application/json"
          }
        });
        if (!res.ok) continue;
        const data = (await res.json()) as Record<string, unknown>;
        if (!data || (!Array.isArray(data.alerts) && !Array.isArray(data.jams))) continue;
        wazeConfirmedLive = true;
        const seen = new Set<string>();
        const alerts = (data.alerts as Record<string, unknown>[]) || [];
        for (const a of alerts) {
          const type = String(a.type || "").toUpperCase();
          if (!["ACCIDENT", "ROAD_CLOSED", "HAZARD", "JAM"].includes(type)) continue;
          const street = String(a.street || a.city || "").trim();
          if (!street || seen.has(street.toUpperCase())) continue;
          seen.add(street.toUpperCase());
          const label = type === "ACCIDENT" ? "Accident reported" : type === "ROAD_CLOSED" ? "Road closure" : type === "JAM" ? "Heavy traffic" : "Road hazard";
          incidents.push({ road: street, summary: label, severity: type === "ACCIDENT" || type === "ROAD_CLOSED" ? "MAJOR" : "MODERATE" });
          if (incidents.length >= 3) break;
        }
        if (incidents.length < 3) {
          const jams = ((data.jams as Record<string, unknown>[]) || [])
            .filter((j) => Number(j.delay || 0) >= 60 || Number(j.level || 0) >= 2)
            .sort((a, b) => Number(b.level || 0) - Number(a.level || 0) || Number(b.delay || 0) - Number(a.delay || 0));
          for (const j of jams) {
            const street = String(j.street || j.endNode || "").trim();
            if (!street || seen.has(street.toUpperCase())) continue;
            seen.add(street.toUpperCase());
            const mins = Math.max(1, Math.round(Number(j.delay || 0) / 60));
            const level = Number(j.level || 0);
            incidents.push({
              road: street,
              summary: `${level >= 4 ? "Heavy congestion" : "Slow traffic"} (+${mins} min)`,
              severity: level >= 4 ? "MAJOR" : "MODERATE"
            });
            if (incidents.length >= 3) break;
          }
        }
        break;
      } catch {}
    }
  }

  if (!incidents.length && loc) {
    try {
      const city = loc.split(",")[0].trim();
      const q = `"${city}" (traffic OR accident OR crash OR highway OR "road closed") when:12h`;
      const rssUrl = `https://news.google.com/rss/search?q=${encodeURIComponent(q)}&hl=en-US&gl=US&ceid=US:en`;
      const res = await fetch(rssUrl, { headers: { "user-agent": "Mozilla/5.0 GLZ-TV/2.0" } });
      if (res.ok) {
        const xml = await res.text();
        const itemRe = /<item>([\s\S]*?)<\/item>/gi;
        const titleRe = /<title>(?:<!\[CDATA\[)?([\s\S]*?)(?:\]\]>)?<\/title>/i;
        let m: RegExpExecArray | null;
        while ((m = itemRe.exec(xml)) !== null && incidents.length < 3) {
          const raw = (titleRe.exec(m[1])?.[1] || "").replace(/&amp;/g, "&").replace(/&quot;/g, '"').replace(/&#39;/g, "'");
          const headline = raw.split(" - ").slice(0, -1).join(" - ").trim() || raw.trim();
          const lower = headline.toLowerCase();
          if (headline.length < 12) continue;
          if (!/(traffic|accident|crash|highway|freeway|road closed|delay|congestion|tráfico|accidente|expreso)/.test(lower)) continue;
          incidents.push({
            road: city.toUpperCase(),
            summary: headline.slice(0, 110),
            severity: /(accident|crash|closed|fatal|accidente|choque)/.test(lower) ? "MAJOR" : "MODERATE"
          });
        }
      }
    } catch {}
  }

  if (!incidents.length && wazeConfirmedLive) {
    incidents.push({
      road: (loc || "LOCAL ROADS").toUpperCase(),
      summary: "Roads clear · No active incidents reported",
      severity: "CLEAR"
    });
  }

  return deps.json({ incidents }, 200, { "cache-control": "private, max-age=180" });
}
