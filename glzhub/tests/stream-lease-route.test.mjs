import test, { afterEach, beforeEach } from "node:test";
import assert from "node:assert/strict";
import { workerModule } from "./worker-fixture.mjs";

const worker = workerModule.default;
const env = { SUPABASE_URL: "https://db.example", SUPABASE_SECRET_KEY: "backend-secret", SUPABASE_PUBLISHABLE_KEY: "pub-key" };
const originalFetch = globalThis.fetch;
let db;

function sessionFor(token) {
  return db.sessions.find((s) => s.token === token);
}

beforeEach(() => {
  const now = Date.now();
  db = {
    sessions: [
      { id: "sess-a", viewer_id: "viewer-a", token: "tok-a", expires_at: new Date(now + 3_600_000).toISOString() },
      { id: "sess-b", viewer_id: "viewer-b", token: "tok-b", expires_at: new Date(now + 3_600_000).toISOString() }
    ],
    viewers: [
      { id: "viewer-a", owner_id: "owner-1", status: "active", display_name: "Ana", max_streams: 1, expires_at: null },
      { id: "viewer-b", owner_id: "owner-1", status: "active", display_name: "Ben", max_streams: 1, expires_at: null }
    ],
    devices: [],
    leases: [],
    lastToken: null
  };
  globalThis.fetch = async (input, init = {}) => {
    const url = new URL(typeof input === "string" ? input : input.url);
    const method = (init.method || "GET").toUpperCase();
    if (url.hostname !== "db.example") throw new Error(`Unexpected fetch to ${url.href}`);
    const eq = (k) => (url.searchParams.get(k) || "").replace(/^eq\./, "");
    if (url.pathname === "/rest/v1/web_sessions") {
      // The worker hashes the bearer token; the test resolves the session from the last token used.
      const s = sessionFor(db.lastToken);
      return Response.json(s ? [{ ...s, revoked_at: null }] : []);
    }
    if (url.pathname === "/rest/v1/web_viewers") {
      return Response.json(db.viewers.filter((v) => v.id === eq("id")));
    }
    if (url.pathname === "/rest/v1/devices") return Response.json(db.devices);
    if (url.pathname === "/rest/v1/stream_leases") {
      if (method === "GET") {
        return Response.json(db.leases.map((l) => ({ ...l, web_viewers: db.viewers.find((v) => v.id === l.viewer_id) })));
      }
      if (method === "POST") {
        const row = JSON.parse(init.body);
        const existing = db.leases.find((l) => l.session_id === row.session_id);
        if (existing) Object.assign(existing, row);
        else db.leases.push({ id: `lease-${row.session_id}`, created_at: new Date().toISOString(), ...row });
        return new Response(null, { status: 201 });
      }
      if (method === "PATCH") {
        const lease = db.leases.find((l) => l.id === eq("id"));
        if (lease) Object.assign(lease, JSON.parse(init.body));
        return new Response(null, { status: 204 });
      }
      if (method === "DELETE") {
        const id = eq("id");
        const sid = eq("session_id");
        db.leases = db.leases.filter((l) => !(id ? l.id === id : l.session_id === sid));
        return new Response(null, { status: 204 });
      }
    }
    return Response.json([]);
  };
});

afterEach(() => {
  globalThis.fetch = originalFetch;
});

function lease(token, streams, method = "POST") {
  db.lastToken = token;
  return worker.fetch(new Request("https://tv.glztech.com/api/v1/web/stream-lease", {
    method,
    headers: { authorization: `Bearer ${token}`, "content-type": "application/json" },
    body: method === "DELETE" ? undefined : JSON.stringify({ streams, label: "Watching NBC" })
  }), env, { waitUntil() {} }).then((r) => r.json());
}

const playingTv = (n) => Array.from({ length: n }, (_, i) => ({
  id: `tv-${i}`, name: `TV ${i}`, activity_type: "channel", active_stream_count: null, last_seen_at: new Date().toISOString()
}));

test("web gets a lease while there is room, the second viewer is turned away at 3 TV streams", async () => {
  db.devices = playingTv(3);
  const a = await lease("tok-a", 1);
  assert.equal(a.status, "granted");
  assert.equal(db.leases.length, 1);
  const b = await lease("tok-b", 1);
  assert.equal(b.status, "denied");
  assert.match(b.message, /capacity/i);
  assert.equal(db.leases.length, 1);
});

test("a TV starting play warns the web viewer, who is cut off when the warning runs out", async () => {
  db.devices = playingTv(3);
  assert.equal((await lease("tok-a", 1)).status, "granted");
  db.devices = playingTv(4);
  const warned = await lease("tok-a", 1);
  assert.equal(warned.status, "granted");
  assert.ok(warned.warnUntil, "viewer gets a countdown");
  db.leases[0].warn_until = new Date(Date.now() - 1000).toISOString();
  const ended = await lease("tok-a", 1);
  assert.equal(ended.status, "ended");
  assert.equal(db.leases.length, 0);
});

test("stopping playback releases the lease", async () => {
  assert.equal((await lease("tok-a", 1)).status, "granted");
  const released = await lease("tok-a", 0, "DELETE");
  assert.equal(released.status, "released");
  assert.equal(db.leases.length, 0);
});
