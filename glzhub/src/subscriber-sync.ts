export interface VodProgressEntry {
  positionSec: number;
  durationSec: number;
  title?: string;
  posterUrl?: string;
  updatedAt: number;
  completed?: boolean;
}

export interface ProgramReminder {
  id: string;
  channelKey: string;
  channelTitle: string;
  channelNum?: string;
  programTitle: string;
  startMs: number;
  stopMs: number;
}

export interface SubscriberSyncState {
  favorites: string[];
  vodProgress: Record<string, VodProgressEntry>;
  reminders: ProgramReminder[];
  updatedAt: string;
  tablePending?: boolean;
}

export function buildSubscriberSyncKey(ownerId: string, siteId?: string | null): string {
  const site = String(siteId || "").trim();
  if (site) return `site:${site}`;
  return `owner:${String(ownerId || "").trim()}`;
}

export function canonicalizeChannelKey(raw: unknown): string {
  return String(raw ?? "").trim().toLowerCase().slice(0, 160);
}

export function sanitizeFavorites(raw: unknown): string[] {
  if (!Array.isArray(raw)) return [];
  const seen = new Set<string>();
  const out: string[] = [];
  for (const item of raw) {
    const key = canonicalizeChannelKey(item);
    if (!key || seen.has(key)) continue;
    seen.add(key);
    out.push(key);
    if (out.length >= 300) break;
  }
  return out;
}

export function sanitizeVodProgress(raw: unknown): Record<string, VodProgressEntry> {
  if (!raw || typeof raw !== "object" || Array.isArray(raw)) return {};
  const entries = Object.entries(raw as Record<string, unknown>);
  const out: Record<string, VodProgressEntry> = {};
  const sortable: [string, VodProgressEntry][] = [];
  for (const [rawKey, val] of entries) {
    const movieId = String(rawKey || "").trim().replace(/^movie:/i, "").slice(0, 80);
    if (!movieId || !val || typeof val !== "object" || Array.isArray(val)) continue;
    const rec = val as Record<string, unknown>;
    const positionSec = Math.max(0, Math.floor(Number(rec.positionSec ?? rec.position_sec ?? 0) || 0));
    const durationSec = Math.max(0, Math.floor(Number(rec.durationSec ?? rec.duration_sec ?? 0) || 0));
    const updatedAt = Math.max(0, Math.floor(Number(rec.updatedAt ?? rec.updated_at ?? Date.now()) || Date.now()));
    const completed = Boolean(rec.completed) || (durationSec >= 60 && positionSec / durationSec >= 0.94);
    const title = String(rec.title || "").trim().slice(0, 140) || undefined;
    const posterUrl = String(rec.posterUrl ?? rec.poster_url ?? "").trim().slice(0, 500) || undefined;
    sortable.push([movieId, { positionSec, durationSec, title, posterUrl, updatedAt, completed }]);
  }
  sortable.sort((a, b) => b[1].updatedAt - a[1].updatedAt);
  for (const [movieId, entry] of sortable.slice(0, 120)) {
    if (entry.completed) {
      out[movieId] = { positionSec: 0, durationSec: entry.durationSec, updatedAt: entry.updatedAt, completed: true };
    } else if (entry.positionSec >= 10) {
      out[movieId] = entry;
    }
  }
  return out;
}

export function sanitizeReminders(raw: unknown, nowMs = Date.now()): ProgramReminder[] {
  if (!Array.isArray(raw)) return [];
  const seen = new Set<string>();
  const out: ProgramReminder[] = [];
  for (const item of raw) {
    if (!item || typeof item !== "object" || Array.isArray(item)) continue;
    const rec = item as Record<string, unknown>;
    const channelKey = canonicalizeChannelKey(rec.channelKey ?? rec.channel_key);
    const programTitle = String(rec.programTitle ?? rec.program_title ?? "").trim().slice(0, 180);
    const startMs = Math.floor(Number(rec.startMs ?? rec.start_ms ?? 0) || 0);
    const stopMs = Math.floor(Number(rec.stopMs ?? rec.stop_ms ?? 0) || 0);
    if (!channelKey || !programTitle || !startMs) continue;
    const expiry = stopMs > startMs ? stopMs : startMs + 30 * 60_000;
    if (expiry < nowMs - 5 * 60_000) continue;
    const id = String(rec.id || `${channelKey}:${startMs}`).trim().slice(0, 200);
    if (seen.has(id)) continue;
    seen.add(id);
    out.push({
      id,
      channelKey,
      channelTitle: String(rec.channelTitle ?? rec.channel_title ?? "").trim().slice(0, 120),
      channelNum: String(rec.channelNum ?? rec.channel_num ?? "").trim().slice(0, 24) || undefined,
      programTitle,
      startMs,
      stopMs: stopMs > startMs ? stopMs : startMs + 30 * 60_000
    });
    if (out.length >= 80) break;
  }
  out.sort((a, b) => a.startMs - b.startMs);
  return out;
}

export function stripCompletedVod(progress: Record<string, VodProgressEntry>): Record<string, VodProgressEntry> {
  const active: Record<string, VodProgressEntry> = {};
  for (const [k, v] of Object.entries(progress)) {
    if (!v.completed && v.positionSec >= 10) {
      active[k] = v;
    }
  }
  return active;
}

export function mergeSyncStates(
  existing: SubscriberSyncState,
  patch: Record<string, unknown>,
  nowMs = Date.now()
): SubscriberSyncState {
  const favoritesMode = String(patch.favoritesMode || "replace").toLowerCase();
  let nextFavs = existing.favorites;
  if ("favorites" in patch) {
    const incomingFavs = sanitizeFavorites(patch.favorites);
    nextFavs = favoritesMode === "merge"
      ? sanitizeFavorites([...existing.favorites, ...incomingFavs])
      : incomingFavs;
  }

  let nextVod = { ...existing.vodProgress };
  if ("vodProgress" in patch || "vod_progress" in patch) {
    const incomingVod = sanitizeVodProgress(patch.vodProgress ?? patch.vod_progress);
    for (const [movieId, entry] of Object.entries(incomingVod)) {
      const prev = nextVod[movieId];
      if (!prev || entry.updatedAt >= prev.updatedAt) {
        if (entry.completed) {
          delete nextVod[movieId];
        } else {
          nextVod[movieId] = entry;
        }
      }
    }
    nextVod = stripCompletedVod(sanitizeVodProgress(nextVod));
  }

  let nextReminders = sanitizeReminders(existing.reminders, nowMs);
  if ("reminders" in patch) {
    const remindersMode = String(patch.remindersMode || "replace").toLowerCase();
    const incomingReminders = sanitizeReminders(patch.reminders, nowMs);
    nextReminders = remindersMode === "merge"
      ? sanitizeReminders([...nextReminders, ...incomingReminders], nowMs)
      : incomingReminders;
  }

  return {
    favorites: nextFavs,
    vodProgress: nextVod,
    reminders: nextReminders,
    updatedAt: new Date(nowMs).toISOString()
  };
}

function isMissingSyncTableError(err: unknown): boolean {
  const msg = String((err as Error)?.message || err || "").toLowerCase();
  return msg.includes("42p01") || msg.includes("pgrst205") || msg.includes("subscriber_sync_state");
}

export function emptySyncState(tablePending = false): SubscriberSyncState {
  return {
    favorites: [],
    vodProgress: {},
    reminders: [],
    updatedAt: new Date().toISOString(),
    ...(tablePending ? { tablePending: true } : {})
  };
}

export type SupabaseJsonFn = (env: any, path: string, init?: RequestInit) => Promise<unknown>;

export async function readSubscriberSyncState(
  supabaseJson: SupabaseJsonFn,
  env: any,
  ownerId: string,
  siteId?: string | null
): Promise<SubscriberSyncState> {
  const syncKey = buildSubscriberSyncKey(ownerId, siteId);
  try {
    const rows = (await supabaseJson(
      env,
      `/rest/v1/subscriber_sync_state?owner_id=eq.${encodeURIComponent(ownerId)}&sync_key=eq.${encodeURIComponent(syncKey)}&select=favorites,vod_progress,reminders,updated_at&limit=1`
    )) as Record<string, unknown>[];
    const row = rows[0];
    if (!row) return emptySyncState(false);
    return {
      favorites: sanitizeFavorites(row.favorites),
      vodProgress: stripCompletedVod(sanitizeVodProgress(row.vod_progress)),
      reminders: sanitizeReminders(row.reminders),
      updatedAt: String(row.updated_at || new Date().toISOString())
    };
  } catch (err) {
    if (isMissingSyncTableError(err)) return emptySyncState(true);
    throw err;
  }
}

export async function upsertSubscriberSyncState(
  supabaseJson: SupabaseJsonFn,
  env: any,
  ownerId: string,
  siteId: string | null | undefined,
  patch: Record<string, unknown>
): Promise<SubscriberSyncState> {
  const syncKey = buildSubscriberSyncKey(ownerId, siteId);
  const existing = await readSubscriberSyncState(supabaseJson, env, ownerId, siteId);
  const merged = mergeSyncStates(existing, patch);
  if (existing.tablePending) {
    return { ...merged, tablePending: true };
  }
  try {
    await supabaseJson(env, "/rest/v1/subscriber_sync_state?on_conflict=owner_id,sync_key", {
      method: "POST",
      headers: { prefer: "resolution=merge-duplicates,return=minimal" },
      body: JSON.stringify({
        owner_id: ownerId,
        sync_key: syncKey,
        favorites: merged.favorites,
        vod_progress: merged.vodProgress,
        reminders: merged.reminders,
        updated_at: merged.updatedAt
      })
    });
    return merged;
  } catch (err) {
    if (isMissingSyncTableError(err)) return { ...merged, tablePending: true };
    throw err;
  }
}
