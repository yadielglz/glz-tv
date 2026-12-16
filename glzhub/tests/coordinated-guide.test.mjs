import test from "node:test";
import assert from "node:assert/strict";
import { workerModule } from "./worker-fixture.mjs";

const ownerId = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa";
const playlistId = "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb";
const deviceId = "cccccccc-cccc-cccc-cccc-cccccccccccc";
const supabaseUrl = "https://db.example";
const hub = "https://hub.example";
const auth = { authorization: "Bearer admin", "content-type": "application/json" };
const playlistItem = { id: "espn", title: "ESPN", metadata: { tvg_id: "espn.us" } };
const requestContext = { waitUntil() {} };

function xml(title) {
  const format = (time) => new Date(time).toISOString().slice(0, 19).replace(/[-T:]/g, "") + " +0000";
  return `<?xml version="1.0"?><tv>
    <channel id="espn.us"><display-name>ESPN</display-name></channel>
    <programme channel="espn.us" start="${format(Date.now() - 1_800_000)}" stop="${format(Date.now() + 1_800_000)}"><title>${title}</title></programme>
  </tv>`;
}

test("coordinated publication serializes writers and keeps last-good guide on empty source or commit failure", async (t) => {
  const originalFetch = globalThis.fetch;
  t.after(() => { globalThis.fetch = originalFetch; });
  const objects = new Map();
  const state = { lease: null, active: null, previous: null, failCommit: false, holdPut: null, warnings: [] };
  const env = {
    SUPABASE_URL: supabaseUrl,
    SUPABASE_PUBLISHABLE_KEY: "publishable",
    SUPABASE_SECRET_KEY: "secret",
    HUB_COORDINATED_GUIDE: "1",
    EPG_BUCKET: {
      async put(key, content) {
        if (state.holdPut) await state.holdPut();
        objects.set(key, content);
      },
      async get(key) { return objects.has(key) ? { body: new Response(objects.get(key)).body } : null; },
      async delete(key) { objects.delete(key); }
    }
  };
  const getGuide = () => workerModule.default.fetch(new Request(`${hub}/api/v1/guides/${playlistId}.xml`), env, requestContext);
  const putGuide = (data) => workerModule.default.fetch(new Request(`${hub}/api/v1/admin/playlists/${playlistId}/guide`, {
    method: "PUT", headers: auth, body: JSON.stringify(data)
  }), env, requestContext);

  globalThis.fetch = async (url, init = {}) => {
    const endpoint = new URL(String(url));
    const method = init.method || "GET";
    if (endpoint.hostname === "primary.example") return new Response(xml("Healthy source"));
    if (endpoint.hostname === "failed.example") return new Response("Unavailable", { status: 503 });
    if (endpoint.hostname === "empty.example") return new Response('<?xml version="1.0"?><tv></tv>');
    if (endpoint.pathname === "/auth/v1/user") return Response.json({ id: ownerId });
    if (endpoint.pathname === "/rest/v1/event_channels") return Response.json([]);
    if (endpoint.pathname === "/rest/v1/playlists") {
      if (method === "GET") return Response.json([{ id: playlistId, title: "Pilot", playlist_items: [playlistItem] }]);
      const patch = JSON.parse(init.body);
      if (patch.epg_write_token) {
        if (state.lease) return Response.json([]);
        state.lease = patch.epg_write_token;
        return Response.json([{ id: playlistId }]);
      }
      if (endpoint.searchParams.get("epg_write_token") === `eq.${state.lease}`) state.lease = null;
      return Response.json([]);
    }
    if (endpoint.pathname === "/rest/v1/epg_guides") {
      if (method === "PATCH") {
        state.warnings.push(JSON.parse(init.body).refresh_error);
        return Response.json([]);
      }
      return Response.json(state.active ? [state.active] : []);
    }
    if (endpoint.pathname === "/rest/v1/rpc/commit_managed_guide") {
      const payload = JSON.parse(init.body);
      assert.equal(payload.p_token, state.lease);
      if (state.failCommit) return Response.json({ message: "Simulated database failure" }, { status: 500 });
      const obsolete = state.previous;
      state.previous = state.active?.object_key;
      state.active = {
        id: "guide", playlist_id: playlistId, object_key: payload.p_object_key,
        programme_count: payload.p_programme_count, updated_at: new Date().toISOString(),
        refresh_error: payload.p_refresh_error
      };
      return Response.json({ guide: state.active, obsolete });
    }
    throw new Error(`Unexpected fetch: ${method} ${endpoint.pathname}`);
  };

  const first = await putGuide({ xml: xml("Previous publish") });
  assert.equal(first.status, 200);
  const before = state.active.object_key;
  assert.match(await (await getGuide()).text(), /Previous publish/);

  let releasePut;
  let reachedPut;
  const putStarted = new Promise((resolve) => { reachedPut = resolve; });
  state.holdPut = () => new Promise((resolve) => { releasePut = resolve; reachedPut(); });
  const firstRefresh = putGuide({ sourceUrl: "https://failed.example/listings.xml\nhttps://primary.example/listings.xml" });
  await putStarted;
  assert.equal((await putGuide({ xml: xml("Overlapping write") })).status, 409);
  assert.equal(state.active.object_key, before);
  state.holdPut = null;
  releasePut();
  assert.equal((await firstRefresh).status, 200);
  assert.match(state.active.refresh_error, /failed\.example/);
  assert.match(await (await getGuide()).text(), /Healthy source/);
  const latest = state.active.object_key;

  assert.equal((await putGuide({ sourceUrl: "https://failed.example/listings.xml" })).status, 502);
  assert.equal((await putGuide({ sourceUrl: "https://empty.example/listings.xml" })).status, 422);
  assert.equal(state.active.object_key, latest);
  assert.equal(state.warnings.length, 2);

  state.failCommit = true;
  assert.equal((await putGuide({ xml: xml("Uncommitted content") })).status, 500);
  assert.equal(state.active.object_key, latest);
  assert.match(await (await getGuide()).text(), /Healthy source/);
  state.failCommit = false;
  assert.equal((await putGuide({ xml: xml("Repeated successful refresh") })).status, 200);
  assert.equal(state.lease, null);
  assert.ok(objects.has(latest));
  assert.ok(!objects.has(before));
});

test("reviewed delivery scopes targets, recognizes an exact heartbeat receipt and rejects stale review", async (t) => {
  const originalFetch = globalThis.fetch;
  t.after(() => { globalThis.fetch = originalFetch; });
  const env = { SUPABASE_URL: supabaseUrl, SUPABASE_PUBLISHABLE_KEY: "publishable", SUPABASE_SECRET_KEY: "secret", HUB_COORDINATED_GUIDE: "1" };
  const url = `${hub}/api/v1/admin/playlists/${playlistId}/delivery`;
  const guideTime = "2026-12-15T12:00:00.123456+00:00";
  const device = { id: deviceId, name: "Lobby Roku", platform: "Roku TV", assigned_playlist_id: playlistId, config_version: 4 };
  let rpc;
  let lastDelivery;
  globalThis.fetch = async (url, init = {}) => {
    const endpoint = new URL(String(url));
    const method = init.method || "GET";
    if (endpoint.pathname === "/auth/v1/user") return Response.json({ id: ownerId });
    if (endpoint.pathname === "/rest/v1/playlists") return Response.json([{ id: playlistId, title: "Main", last_guide_delivery: lastDelivery }]);
    if (endpoint.pathname === "/rest/v1/box_groups") return Response.json([{ id: ownerId, name: "Training" }]);
    if (endpoint.pathname === "/rest/v1/web_viewers") return Response.json([
      { display_name: "Pilot web account", expires_at: null },
      { display_name: "Expired account", expires_at: "2001-01-01" }
    ]);
    if (endpoint.pathname === "/rest/v1/epg_guides") return Response.json([{ programme_count: 10, updated_at: guideTime }]);
    if (endpoint.pathname === "/rest/v1/rpc/queue_playlist_delivery") {
      rpc = JSON.parse(init.body);
      if (rpc.p_guide_time !== guideTime) return Response.json({ changed: true });
      lastDelivery = { token: rpc.p_token, deviceIds: rpc.p_device_ids, guideTime, queuedAt: guideTime };
      device.force_refresh_token = rpc.p_token;
      device.sync_status = "queued";
      return Response.json({ devices: [{ id: deviceId }] });
    }
    if (endpoint.pathname === "/rest/v1/device_commands") return Response.json([]);
    if (endpoint.pathname === "/rest/v1/devices") {
      if (method !== "GET") {
        Object.assign(device, JSON.parse(init.body));
        return Response.json([]);
      }
      if (endpoint.searchParams.has("token_hash")) return Response.json([device]);
      assert.equal(endpoint.searchParams.get("owner_id"), `eq.${ownerId}`);
      assert.equal(endpoint.searchParams.get("or"), `(assigned_playlist_id.eq.${playlistId},and(assigned_playlist_id.is.null,box_group_id.in.(${ownerId})))`);
      return Response.json([device]);
    }
    throw new Error(`Unexpected fetch: ${method} ${endpoint.pathname}`);
  };

  const read = () => workerModule.default.fetch(new Request(url, { headers: auth }), env, requestContext);
  const queue = (time) => workerModule.default.fetch(new Request(url, {
    method: "POST", headers: auth, body: JSON.stringify({ guideTime: time, deviceIds: [deviceId] })
  }), env, requestContext);
  const first = await (await read()).json();
  assert.equal(first.devices[0].assignment, "Direct assignment");
  assert.deepEqual(first.viewers, ["Pilot web account"]);
  assert.equal((await queue("2026-12-14T10:00:00Z")).status, 409);
  const queued = await (await queue(guideTime)).json();
  assert.deepEqual(rpc.p_device_ids, [deviceId]);
  assert.equal((await (await read()).json()).devices[0].receiptStatus, "queued");

  const heartbeat = (token) => workerModule.default.fetch(new Request(`${hub}/api/v1/devices/heartbeat`, {
    method: "POST", headers: { ...auth, authorization: "Bearer device-token" },
    body: JSON.stringify({ sync: { status: "complete", progress: 100, refreshToken: token } })
  }), env, requestContext);
  assert.equal((await heartbeat("stale-token")).status, 200);
  assert.equal((await (await read()).json()).devices[0].receiptStatus, "unverified_complete");
  assert.equal((await heartbeat(queued.token)).status, 200);
  assert.equal((await (await read()).json()).devices[0].receiptStatus, "confirmed");
});
