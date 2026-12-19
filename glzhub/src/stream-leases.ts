import { resolveWebSession, type WebTvDeps } from "./web-tv";
import {
  CAPACITY_MESSAGE,
  DEVICE_FRESH_MS,
  LEASE_RENEW_MS,
  LEASE_TTL_MS,
  PROVIDER_STREAM_LIMIT,
  SAFE_STREAM_LIMIT,
  activeLeases,
  deviceStreamCount,
  planLease,
  selectOverflowLeases,
  totalDeviceStreams,
  webStreamAllowance,
  type DeviceActivity,
  type WebLease
} from "./stream-capacity";

type SupabaseJson = WebTvDeps["supabaseJson"];

const LEASE_SELECT = "id,session_id,viewer_id,stream_count,label,created_at,expires_at,warn_until,web_viewers(display_name,expires_at)";

function toLease(row: Record<string, unknown>): WebLease & { label?: string | null; viewer_name?: string | null } {
  const viewer = (row.web_viewers && typeof row.web_viewers === "object" ? row.web_viewers : {}) as Record<string, unknown>;
  return {
    id: String(row.id || ""),
    session_id: String(row.session_id || ""),
    viewer_id: row.viewer_id ? String(row.viewer_id) : null,
    stream_count: Number(row.stream_count || 0),
    created_at: String(row.created_at || ""),
    expires_at: String(row.expires_at || ""),
    warn_until: typeof row.warn_until === "string" ? row.warn_until : null,
    viewer_expires_at: typeof viewer.expires_at === "string" ? viewer.expires_at : null,
    label: typeof row.label === "string" ? row.label : null,
    viewer_name: typeof viewer.display_name === "string" ? viewer.display_name : null
  };
}

/** Devices that checked in recently. Falls back to the old columns if the migration isn't applied yet. */
export async function loadFreshDevices(supabaseJson: SupabaseJson, env: unknown, ownerId: string, nowMs = Date.now()): Promise<DeviceActivity[]> {
  const since = encodeURIComponent(new Date(nowMs - DEVICE_FRESH_MS).toISOString());
  // An empty ownerId means every owner (event channels are shared and have no owner).
  const ownerFilter = ownerId ? `owner_id=eq.${encodeURIComponent(ownerId)}&` : "";
  const base = `/rest/v1/devices?${ownerFilter}last_seen_at=gt.${since}`;
  try {
    return await supabaseJson(env, `${base}&select=id,name,activity_type,activity_label,active_stream_count,last_seen_at`) as DeviceActivity[];
  } catch {
    return await supabaseJson(env, `${base}&select=id,name,activity_type,activity_label,last_seen_at`) as DeviceActivity[];
  }
}

export async function loadOwnerLeases(supabaseJson: SupabaseJson, env: unknown, ownerId: string, nowMs = Date.now()) {
  const now = encodeURIComponent(new Date(nowMs).toISOString());
  const rows = await supabaseJson(
    env,
    `/rest/v1/stream_leases?${ownerId ? `owner_id=eq.${encodeURIComponent(ownerId)}&` : ""}expires_at=gt.${now}&select=${LEASE_SELECT}`
  ) as Record<string, unknown>[];
  return (rows || []).map(toLease);
}

/** Current live stream usage for an owner. Web usage is 0 if the lease table isn't there yet. */
export async function ownerStreamUsage(supabaseJson: SupabaseJson, env: unknown, ownerId: string, nowMs = Date.now()) {
  const [devices, leases] = await Promise.all([
    loadFreshDevices(supabaseJson, env, ownerId, nowMs).catch(() => [] as DeviceActivity[]),
    loadOwnerLeases(supabaseJson, env, ownerId, nowMs).catch(() => [] as ReturnType<typeof toLease>[])
  ]);
  const live = activeLeases(leases, nowMs);
  return {
    devices,
    leases: live,
    deviceStreams: totalDeviceStreams(devices, nowMs),
    webStreams: live.reduce((s, l) => s + Number(l.stream_count || 0), 0)
  };
}

/**
 * POST /api/v1/web/stream-lease  { streams: number, label?: string }
 * The web player calls this before starting live TV and every LEASE_RENEW_MS while it plays.
 * streams: 0 (or DELETE) releases the lease.
 */
export async function webStreamLease(request: Request, env: any, deps: WebTvDeps): Promise<Response> {
  const { session, viewer } = await resolveWebSession(request, env, deps);
  const input = request.method === "DELETE"
    ? {}
    : (await deps.readBody(request).catch(() => ({}))) as Record<string, unknown>;
  const ownerId = String(viewer.owner_id || "");
  const sessionId = String(session.id || "");
  const requested = request.method === "DELETE" ? 0 : Math.floor(Number(input.streams ?? 1) || 0);
  const label = typeof input.label === "string" ? input.label.trim().slice(0, 120) : null;
  const nowMs = Date.now();
  const base = { renewMs: LEASE_RENEW_MS, serverTime: new Date(nowMs).toISOString() };

  if (requested > 0 && viewer.allow_live_tv === false) {
    return deps.json({ ok: true, status: "denied", streams: 0, message: CAPACITY_MESSAGE, ...base });
  }

  let devices: DeviceActivity[];
  let leases: ReturnType<typeof toLease>[];
  try {
    [devices, leases] = await Promise.all([
      loadFreshDevices(deps.supabaseJson, env, ownerId, nowMs),
      loadOwnerLeases(deps.supabaseJson, env, ownerId, nowMs)
    ]);
  } catch (err) {
    // Lease table not migrated yet (or Supabase hiccup): don't block playback; behave as before.
    console.error(JSON.stringify({ event: "stream_lease_unmanaged", ownerId, error: err instanceof Error ? err.message : String(err) }));
    return deps.json({ ok: true, status: requested > 0 ? "granted" : "released", streams: requested, unmanaged: true, ...base });
  }

  const deviceStreams = totalDeviceStreams(devices, nowMs);
  const plan = planLease({
    deviceStreams,
    leases,
    sessionId,
    requested,
    maxPerViewer: Number(viewer.max_streams || 1),
    nowMs
  });

  const leasePath = (filter: string) => `/rest/v1/stream_leases?${filter}`;
  const writes: Promise<unknown>[] = [];
  for (const id of plan.expiredIds) {
    writes.push(deps.supabaseJson(env, leasePath(`id=eq.${encodeURIComponent(id)}`), { method: "DELETE", headers: { prefer: "return=minimal" } }));
  }
  for (const [id, warnUntil] of plan.warnUpdates) {
    writes.push(deps.supabaseJson(env, leasePath(`id=eq.${encodeURIComponent(id)}`), {
      method: "PATCH",
      headers: { prefer: "return=minimal" },
      body: JSON.stringify({ warn_until: warnUntil })
    }));
  }
  const deleteSelf = () => deps.supabaseJson(env, leasePath(`session_id=eq.${encodeURIComponent(sessionId)}`), {
    method: "DELETE",
    headers: { prefer: "return=minimal" }
  });

  const decision = plan.decision;
  if (decision.kind !== "granted") {
    writes.push(deleteSelf());
    await Promise.allSettled(writes);
    if (decision.kind === "denied" || decision.kind === "ended") {
      console.log(JSON.stringify({ event: `stream_lease_${decision.kind}`, ownerId, sessionId, deviceStreams, webStreams: plan.webStreams, allowance: plan.allowance }));
    }
    return deps.json({
      ok: true,
      status: decision.kind === "release" ? "released" : decision.kind,
      streams: 0,
      message: decision.kind === "release" ? null : decision.message,
      ...base
    });
  }

  const hadLease = leases.some((l) => l.session_id === sessionId && !plan.expiredIds.includes(l.id));
  writes.push(deps.supabaseJson(env, "/rest/v1/stream_leases?on_conflict=session_id", {
    method: "POST",
    headers: { prefer: "resolution=merge-duplicates,return=minimal" },
    body: JSON.stringify({
      owner_id: ownerId,
      viewer_id: String(viewer.id || "") || null,
      session_id: sessionId,
      stream_count: decision.streams,
      label,
      renewed_at: new Date(nowMs).toISOString(),
      expires_at: new Date(nowMs + LEASE_TTL_MS).toISOString(),
      warn_until: decision.warnUntil
    })
  }));
  await Promise.allSettled(writes);

  // Two viewers can ask for the last slot at the same moment. Re-check once; the newest
  // brand-new lease that doesn't fit is turned away instead of being given a warning.
  if (!hadLease) {
    const after = activeLeases(await loadOwnerLeases(deps.supabaseJson, env, ownerId, nowMs).catch(() => leases), nowMs);
    const victims = selectOverflowLeases(after, webStreamAllowance(deviceStreams));
    const mine = after.find((l) => l.session_id === sessionId);
    if (mine && victims.has(mine.id)) {
      await deleteSelf().catch(() => undefined);
      console.log(JSON.stringify({ event: "stream_lease_denied_race", ownerId, sessionId }));
      return deps.json({ ok: true, status: "denied", streams: 0, message: CAPACITY_MESSAGE, ...base });
    }
  }

  return deps.json({
    ok: true,
    status: "granted",
    streams: decision.streams,
    warnUntil: decision.warnUntil,
    message: decision.warnUntil ? CAPACITY_MESSAGE : null,
    ...base
  });
}

/** GET /api/v1/admin/streams — live stream usage for the Hub dashboard. */
export async function streamUsageReport(supabaseJson: SupabaseJson, env: unknown, ownerId: string, nowMs = Date.now()) {
  const usage = await ownerStreamUsage(supabaseJson, env, ownerId, nowMs);
  return {
    providerLimit: PROVIDER_STREAM_LIMIT,
    safeLimit: SAFE_STREAM_LIMIT,
    inUse: usage.deviceStreams + usage.webStreams,
    deviceStreams: usage.deviceStreams,
    webStreams: usage.webStreams,
    webAllowance: webStreamAllowance(usage.deviceStreams),
    devices: usage.devices
      .map((d) => ({ id: d.id, name: d.name ?? "TV", activity: d.activity_label ?? null, streams: deviceStreamCount(d, nowMs) }))
      .filter((d) => d.streams > 0),
    web: (usage.leases as ReturnType<typeof toLease>[]).map((l) => ({
      id: l.id,
      viewer: l.viewer_name ?? "Web viewer",
      activity: l.label ?? null,
      streams: l.stream_count,
      warnUntil: l.warn_until ?? null
    })),
    updatedAt: new Date(nowMs).toISOString()
  };
}
