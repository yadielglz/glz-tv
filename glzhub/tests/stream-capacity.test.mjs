import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import ts from "typescript";

const code = ts.transpileModule(
  readFileSync(new URL("../src/stream-capacity.ts", import.meta.url), "utf8"),
  { compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.ESNext } }
).outputText;
const {
  SAFE_STREAM_LIMIT,
  WARNING_MS,
  canProbeStream,
  deviceStreamCount,
  planLease,
  selectOverflowLeases,
  totalDeviceStreams,
  webStreamAllowance
} = await import(`data:text/javascript;base64,${Buffer.from(code).toString("base64")}`);

const NOW = Date.parse("2026-12-18T20:00:00Z");
const iso = (offsetMs) => new Date(NOW + offsetMs).toISOString();
const tv = (type, streams, seenAgoMs = 10_000) => ({ activity_type: type, active_stream_count: streams, last_seen_at: iso(-seenAgoMs) });
const lease = (id, streams, { createdAgo = 60_000, viewerExpires = null, warnUntil = null } = {}) => ({
  id,
  session_id: `s-${id}`,
  stream_count: streams,
  created_at: iso(-createdAgo),
  expires_at: iso(30_000),
  warn_until: warnUntil,
  viewer_expires_at: viewerExpires
});

test("device streams: only fresh live activity counts, multi-view counts its streams", () => {
  assert.equal(deviceStreamCount(tv("channel", null), NOW), 1);
  assert.equal(deviceStreamCount(tv("channel", 4), NOW), 4);
  assert.equal(deviceStreamCount(tv("sports_bar", 2), NOW), 2);
  assert.equal(deviceStreamCount(tv("movie", null), NOW), 0);
  assert.equal(deviceStreamCount(tv("radio", null), NOW), 0);
  assert.equal(deviceStreamCount(tv("idle", null), NOW), 0);
  assert.equal(deviceStreamCount(tv("channel", 1, 120_000), NOW), 0, "stale heartbeat");
  assert.equal(totalDeviceStreams([tv("channel", null), tv("channel", 2), tv("movie", null)], NOW), 3);
});

test("web allowance: what's left under the safe cap, 1 once 3+ TV streams, 0 at 4+", () => {
  assert.equal(SAFE_STREAM_LIMIT, 4);
  assert.equal(webStreamAllowance(0), 4);
  assert.equal(webStreamAllowance(1), 3);
  assert.equal(webStreamAllowance(2), 2);
  assert.equal(webStreamAllowance(3), 1);
  assert.equal(webStreamAllowance(4), 0);
  assert.equal(webStreamAllowance(6), 0);
});

test("a new web stream is granted when there is room and denied when there isn't", () => {
  const ok = planLease({ deviceStreams: 2, leases: [lease("a", 1)], sessionId: "s-new", requested: 1, maxPerViewer: 1, nowMs: NOW });
  assert.equal(ok.decision.kind, "granted");
  assert.equal(ok.decision.streams, 1);

  const full = planLease({ deviceStreams: 3, leases: [lease("a", 1)], sessionId: "s-new", requested: 1, maxPerViewer: 1, nowMs: NOW });
  assert.equal(full.decision.kind, "denied");
  assert.match(full.decision.message, /capacity/);
  assert.doesNotMatch(full.decision.message, /\bTV needs\b/i);
  assert.equal(full.warnUpdates.size, 0, "a new request never pushes out someone already watching");
});

test("multi-view on web is cut down to what fits", () => {
  const plan = planLease({ deviceStreams: 2, leases: [lease("a", 1)], sessionId: "s-new", requested: 2, maxPerViewer: 2, nowMs: NOW });
  assert.equal(plan.decision.kind, "granted");
  assert.equal(plan.decision.streams, 1);
});

test("when TVs take the room, the viewer expiring soonest (then newest) gets a 30s warning", () => {
  const leases = [
    lease("never-expires", 1, { createdAgo: 10_000 }),
    lease("expires-soon", 1, { createdAgo: 600_000, viewerExpires: iso(3_600_000) })
  ];
  // 3 TV streams -> web allowed 1, two web streams playing.
  const plan = planLease({ deviceStreams: 3, leases, sessionId: "s-never-expires", requested: 1, maxPerViewer: 1, nowMs: NOW });
  assert.equal(plan.decision.kind, "granted");
  assert.equal(plan.decision.warnUntil, null, "the caller is not the one asked to stop");
  assert.deepEqual([...plan.warnUpdates], [["expires-soon", iso(WARNING_MS)]]);

  const victimView = planLease({ deviceStreams: 3, leases, sessionId: "s-expires-soon", requested: 1, maxPerViewer: 1, nowMs: NOW });
  assert.equal(victimView.decision.kind, "granted");
  assert.equal(victimView.decision.warnUntil, iso(WARNING_MS));
});

test("with no account expiry, the newest web stream is asked to stop first", () => {
  const victims = selectOverflowLeases([lease("old", 1, { createdAgo: 600_000 }), lease("new", 1, { createdAgo: 5_000 })], 1);
  assert.deepEqual([...victims], ["new"]);
});

test("a warning is cancelled when room opens up, and enforced when it runs out", () => {
  const warned = lease("w", 1, { warnUntil: iso(15_000) });
  const recovered = planLease({ deviceStreams: 1, leases: [warned, lease("x", 1)], sessionId: "s-x", requested: 1, maxPerViewer: 1, nowMs: NOW });
  assert.deepEqual([...recovered.warnUpdates], [["w", null]]);

  const expired = lease("w", 1, { warnUntil: iso(-1_000) });
  const ended = planLease({ deviceStreams: 3, leases: [expired], sessionId: "s-w", requested: 1, maxPerViewer: 1, nowMs: NOW });
  assert.equal(ended.decision.kind, "ended");
  assert.deepEqual(ended.expiredIds, ["w"]);
});

test("total streams never pass the provider limit even while a web viewer is being warned", () => {
  // 3 TVs + 1 web = 4 (safe cap). A 4th TV starts: web allowance drops to 0 and the viewer is warned.
  // During the 30s warning the total is 5 — the provider limit, never above it.
  const plan = planLease({ deviceStreams: 4, leases: [lease("a", 1)], sessionId: "s-a", requested: 1, maxPerViewer: 1, nowMs: NOW });
  assert.equal(plan.decision.kind, "granted");
  assert.ok(plan.decision.warnUntil);
  assert.ok(plan.deviceStreams + plan.webStreams <= 5);
});

test("releasing a lease and health-check probes", () => {
  const release = planLease({ deviceStreams: 0, leases: [lease("a", 1)], sessionId: "s-a", requested: 0, maxPerViewer: 1, nowMs: NOW });
  assert.equal(release.decision.kind, "release");
  assert.equal(canProbeStream(2, 1), true);
  assert.equal(canProbeStream(3, 1), false);
});
