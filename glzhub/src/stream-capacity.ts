/**
 * Live stream capacity for one owner's provider account.
 *
 * The provider allows PROVIDER_STREAM_LIMIT concurrent live connections. Device apps (Android TV,
 * Apple TV, Roku) connect to the provider directly and only report what they play through their
 * heartbeat, so the Hub can't stop them. It can only gate the web player, which asks for a lease
 * before playing live TV. To make sure the provider never sees more than its limit (and never puts
 * the account on a cooldown), web streams are planned against SAFE_STREAM_LIMIT, one below the
 * provider limit. That spare slot also covers the 30-second warning given to a web viewer who has to stop.
 */

export const PROVIDER_STREAM_LIMIT = 5;
export const SAFE_STREAM_LIMIT = PROVIDER_STREAM_LIMIT - 1;
/** With this many device streams or more, web is limited to WEB_LIMIT_WHEN_BUSY. */
export const DEVICE_BUSY_THRESHOLD = 3;
export const WEB_LIMIT_WHEN_BUSY = 1;

/** A device counts as playing if its heartbeat is newer than this (Android/Apple TV every 25-30s, Roku every 60s). */
export const DEVICE_FRESH_MS = 90_000;
/** Web leases are renewed every 10s; one that isn't renewed for this long is released. */
export const LEASE_TTL_MS = 40_000;
export const LEASE_RENEW_MS = 10_000;
/** How long a web viewer is warned before their live stream is stopped. */
export const WARNING_MS = 30_000;

export const LIVE_ACTIVITY_TYPES = new Set(["channel", "sports_bar"]);

export const CAPACITY_MESSAGE = "Live TV is at capacity right now. Radio and Movies are still available.";

export interface DeviceActivity {
  id?: string;
  name?: string | null;
  activity_type?: string | null;
  activity_label?: string | null;
  active_stream_count?: number | null;
  last_seen_at?: string | null;
}

export interface WebLease {
  id: string;
  session_id: string;
  viewer_id?: string | null;
  stream_count: number;
  created_at: string;
  expires_at: string;
  warn_until?: string | null;
  /** The web viewer account's own expiry, if any. Viewers expiring soonest are asked to stop first. */
  viewer_expires_at?: string | null;
}

function ms(iso: string | null | undefined): number {
  if (!iso) return 0;
  const t = Date.parse(String(iso));
  return Number.isFinite(t) ? t : 0;
}

/** Live streams a single device is playing right now, from its last heartbeat. */
export function deviceStreamCount(device: DeviceActivity, nowMs = Date.now()): number {
  const seen = ms(device.last_seen_at);
  if (!seen || nowMs - seen > DEVICE_FRESH_MS) return 0;
  if (!LIVE_ACTIVITY_TYPES.has(String(device.activity_type || ""))) return 0;
  const reported = Number(device.active_stream_count);
  // Apps that don't report a count yet play one stream; multi-view builds report 2-4.
  if (!Number.isFinite(reported) || device.active_stream_count === null || device.active_stream_count === undefined) return 1;
  return Math.max(0, Math.min(9, Math.floor(reported)));
}

export function totalDeviceStreams(devices: DeviceActivity[], nowMs = Date.now()): number {
  return devices.reduce((sum, d) => sum + deviceStreamCount(d, nowMs), 0);
}

/** How many live streams web viewers may hold together, given what devices are playing. */
export function webStreamAllowance(deviceStreams: number): number {
  const byCap = SAFE_STREAM_LIMIT - Math.max(0, deviceStreams);
  const byRule = deviceStreams >= DEVICE_BUSY_THRESHOLD ? WEB_LIMIT_WHEN_BUSY : Number.POSITIVE_INFINITY;
  return Math.max(0, Math.min(byCap, byRule));
}

export function activeLeases(leases: WebLease[], nowMs = Date.now()): WebLease[] {
  return leases.filter((l) => ms(l.expires_at) > nowMs && Number(l.stream_count) > 0);
}

/**
 * Order in which web leases are asked to stop: the viewer whose access expires soonest first
 * (no expiry = last), then the newest lease.
 */
export function dropOrder(leases: WebLease[]): WebLease[] {
  return [...leases].sort((a, b) => {
    const ea = ms(a.viewer_expires_at) || Number.POSITIVE_INFINITY;
    const eb = ms(b.viewer_expires_at) || Number.POSITIVE_INFINITY;
    if (ea !== eb) return ea - eb;
    return ms(b.created_at) - ms(a.created_at);
  });
}

/** Leases that must stop so web stays within its allowance. */
export function selectOverflowLeases(leases: WebLease[], allowance: number): Set<string> {
  let total = leases.reduce((s, l) => s + Number(l.stream_count || 0), 0);
  const victims = new Set<string>();
  for (const lease of dropOrder(leases)) {
    if (total <= allowance) break;
    victims.add(lease.id);
    total -= Number(lease.stream_count || 0);
  }
  return victims;
}

export type LeaseDecision =
  | { kind: "release" }
  | { kind: "denied"; message: string }
  | { kind: "ended"; message: string }
  | { kind: "granted"; streams: number; warnUntil: string | null };

export interface LeasePlan {
  decision: LeaseDecision;
  /** warn_until to store per other lease id (null clears a warning). Only changed values are listed. */
  warnUpdates: Map<string, string | null>;
  /** Lease ids whose warning has run out and that should be deleted. */
  expiredIds: string[];
  allowance: number;
  deviceStreams: number;
  webStreams: number;
}

/**
 * Decide what one web session gets when it asks for `requested` live streams, and update warnings
 * for every other web lease of the same owner.
 */
export function planLease(input: {
  deviceStreams: number;
  leases: WebLease[];
  sessionId: string;
  requested: number;
  maxPerViewer: number;
  nowMs?: number;
}): LeasePlan {
  const nowMs = input.nowMs ?? Date.now();
  const allowance = webStreamAllowance(input.deviceStreams);
  const warnUpdates = new Map<string, string | null>();
  const expiredIds: string[] = [];

  // Leases whose warning has run out are finished, whoever they belong to.
  const live: WebLease[] = [];
  let selfEnded = false;
  for (const lease of activeLeases(input.leases, nowMs)) {
    const warnEnd = ms(lease.warn_until);
    if (warnEnd && warnEnd <= nowMs) {
      expiredIds.push(lease.id);
      if (lease.session_id === input.sessionId) selfEnded = true;
      continue;
    }
    live.push(lease);
  }

  const self = live.find((l) => l.session_id === input.sessionId) ?? null;
  const others = live.filter((l) => l.session_id !== input.sessionId);
  const otherStreams = others.reduce((s, l) => s + Number(l.stream_count || 0), 0);
  const requested = Math.max(0, Math.min(Math.floor(Number(input.requested) || 0), Math.max(1, input.maxPerViewer)));
  const held = self ? Number(self.stream_count || 0) : 0;

  const finish = (decision: LeaseDecision, leasesAfter: WebLease[]): LeasePlan => {
    const victims = selectOverflowLeases(leasesAfter, allowance);
    for (const lease of leasesAfter) {
      if (lease.session_id === input.sessionId) continue;
      const isVictim = victims.has(lease.id);
      const current = lease.warn_until ?? null;
      if (isVictim && !current) warnUpdates.set(lease.id, new Date(nowMs + WARNING_MS).toISOString());
      if (!isVictim && current) warnUpdates.set(lease.id, null);
    }
    if (decision.kind === "granted") {
      const selfLease = leasesAfter.find((l) => l.session_id === input.sessionId);
      const selfVictim = selfLease ? victims.has(selfLease.id) : false;
      const warnUntil = selfVictim
        ? (self?.warn_until || new Date(nowMs + WARNING_MS).toISOString())
        : null;
      decision = { ...decision, warnUntil };
    }
    const webStreams = leasesAfter.reduce((s, l) => s + Number(l.stream_count || 0), 0);
    return { decision, warnUpdates, expiredIds, allowance, deviceStreams: input.deviceStreams, webStreams };
  };

  if (selfEnded) return finish({ kind: "ended", message: CAPACITY_MESSAGE }, others);
  if (requested === 0) return finish({ kind: "release" }, others);

  // Asking for no more than already held: keep it (it may get a warning if devices took the room).
  if (requested <= held && self) {
    const after = [...others, { ...self, stream_count: requested }];
    return finish({ kind: "granted", streams: requested, warnUntil: null }, after);
  }

  // Asking for more: new streams never push out viewers already watching.
  const room = Math.max(0, allowance - otherStreams);
  const grant = Math.min(requested, Math.max(held, room));
  if (grant <= 0) return finish({ kind: "denied", message: CAPACITY_MESSAGE }, others);
  const selfLease: WebLease = self
    ? { ...self, stream_count: grant }
    : {
        id: `pending:${input.sessionId}`,
        session_id: input.sessionId,
        stream_count: grant,
        created_at: new Date(nowMs).toISOString(),
        expires_at: new Date(nowMs + LEASE_TTL_MS).toISOString(),
        warn_until: null
      };
  return finish({ kind: "granted", streams: grant, warnUntil: null }, [...others, selfLease]);
}

/** Whether a background stream probe (health check) can run without risking the provider limit. */
export function canProbeStream(deviceStreams: number, webStreams: number): boolean {
  return deviceStreams + webStreams + 1 <= SAFE_STREAM_LIMIT;
}
