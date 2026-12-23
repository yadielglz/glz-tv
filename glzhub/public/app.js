import { epgPublishReport } from "./epg-report.js";

const state = {
  config: null, session: null, devices: [], apps: [], sites: [],
  experience: null, selectedSiteId: null, enrollments: [], stations: [], playlists: [], movies: [], movieMetadataResults: [], groups: [], events: []
};
const epgState = { doc: null, playlistId: "", dirty: false, sourceUrl: "", matchFilter: "all" };
const inviteParams = new URLSearchParams(location.hash.replace(/^#/, ""));
const inviteToken = inviteParams.get("type") === "invite" ? inviteParams.get("access_token") : null;
const APP_CATALOG = [
  ["YouTube", "com.google.android.youtube.tv"],
  ["Netflix", "com.netflix.ninja"],
  ["MLB", "com.bamnetworks.mobile.android.gameday.atbat"],
  ["OleadaTV", "com.android.mgsandroid"],
  ["GLZ Radio", "com.glztech.radiostream"],
  ["GeeSports", "com.live.geesports"],
  ["Paramount+", "com.cbs.ott"],
  ["Disney+", "com.disney.disneyplus"],
  ["Peacock", "com.peacocktv.peacockandroid"],
  ["Spectrum TV", "com.TWCableTV"]
];
const $ = (selector) => document.querySelector(selector);
const $$ = (selector) => [...document.querySelectorAll(selector)];

const requestedPilot = new Set(new URLSearchParams(location.search).get("interface")?.split(",") || []);
const pilotViews = {
  devices: "fleet", "device-editor": "fleet", groups: "fleet", sites: "fleet", "web-viewers": "fleet",
  studio: "broadcast", epg: "broadcast", events: "library", radio: "library", movies: "library",
  experience: "administration", apps: "administration", settings: "administration"
};
const pilotViewIds = { "device-editor": "deviceEditor", "web-viewers": "webViewers" };
const catalogSearch = {
  apps: { input: "appSearchInput", render: renderApps },
  movies: { input: "movieSearchInput", render: renderMovies },
  radio: { input: "radioSearchInput", render: renderRadioStations },
  "web-viewers": { input: "viewerSearchInput", render: renderWebViewers }
};
let operatorView = "devices";

function pilot(workflow) {
  return requestedPilot.has("all") || requestedPilot.has(workflow);
}

function guidePilot() {
  return pilot("broadcast") && state.config?.coordinatedGuide === true;
}

function matchesCatalog(view, ...fields) {
  const search = catalogSearch[view];
  const query = pilot(pilotViews[view]) ? document.getElementById(search.input)?.value.trim().toLowerCase() : "";
  return !query || fields.filter(Boolean).join(" ").toLowerCase().includes(query);
}

function renderOperatorScope() {
  const view = operatorView;
  const strip = $("#operatorScope");
  if (!strip) return;
  const enabled = view === "epg" ? guidePilot() : pilot(pilotViews[view]);
  strip.classList.toggle("hidden", !enabled || view === "device-editor");
  const section = document.getElementById(`${pilotViewIds[view] || (view === "epg" ? "studio" : view)}View`);
  section?.classList.toggle("operator-pilot", enabled);
  if (!enabled) return;
  const playlist = state.playlists.find((item) => item.id === state.selectedStudioPlaylistId);
  const locationName = state.sites.find((item) => item.id === state.selectedSiteId)?.name;
  const info = {
    devices: ["Fleet", "Paired devices", `${state.devices.length} devices · ${state.devices.filter(isOnline).length} online`],
    groups: ["Fleet", "Device groups", `${state.groups.length} groups`],
    sites: ["Fleet", "Locations", `${state.sites.length} locations`],
    "web-viewers": ["Fleet", "Web TV and iOS accounts", `${state.webViewers?.length || 0} viewers`],
    studio: ["Playlist", playlist?.title || "Choose a playlist", playlist ? `${playlist.playlist_items?.length || 0} channels` : ""],
    epg: ["Playlist", playlist?.title || "Choose a playlist", playlist ? `${playlist.playlist_items?.length || 0} channels` : ""],
    events: ["Shared broadcast", "Live events", `${state.events.length} events`],
    movies: ["Account catalog", "Movies", `${state.movies.length} titles`],
    radio: ["Account catalog", "Radio", `${state.stations.length} stations · active stations appear in the public catalog`],
    experience: ["Location", locationName || "Choose a location", `${state.devices.filter((device) => device.site_id && device.site_id === state.selectedSiteId && isOnline(device)).length} online devices`],
    apps: ["Account library", "Managed apps", `${state.apps.length} apps · install from the device editor`],
    settings: ["This browser", "Hub preferences", "Fleet templates affect devices when applied"]
  }[view];
  if (info) ["#operatorScopeType", "#operatorScopeName", "#operatorScopeDetail"].forEach((id, index) => { $(id).textContent = info[index]; });
}

function reviewOperatorAction({ title, summary, targets = [], action = "Continue", disabled = false, resultOnly = false }) {
  const dialog = $("#operatorReview");
  if (dialog.open) return Promise.resolve(false);
  $("#operatorReviewTitle").textContent = title;
  $("#operatorReviewSummary").textContent = summary;
  $("#operatorReviewTargets").replaceChildren(...targets.map((label) => {
    const row = document.createElement("li");
    row.textContent = label;
    return row;
  }));
  $("#operatorReviewTargets").classList.toggle("hidden", !targets.length);
  const button = $("#operatorReviewConfirm");
  button.textContent = action;
  button.disabled = disabled;
  dialog.querySelector('[value="cancel"]').classList.toggle("hidden", resultOnly);
  dialog.returnValue = "";
  return new Promise((resolve) => {
    dialog.addEventListener("close", () => resolve(dialog.returnValue === "confirm"), { once: true });
    dialog.showModal();
  });
}

async function reviewScope(workflow, scope, title, action, site = "") {
  if (!pilot(workflow)) return true;
  const query = new URLSearchParams({ scope, ...(site ? { site } : {}) });
  const { count } = await api(`/api/v1/admin/delivery-scope?${query}`);
  const audience = scope === "shared" ? "shared fleet devices" : scope === "location" ? "online devices at this location" : "devices in this account";
  return reviewOperatorAction({ title, summary: `${count} ${audience} may receive a configuration refresh.`, action });
}

for (const [view, search] of Object.entries(catalogSearch)) {
  const input = document.getElementById(search.input);
  input?.closest(".operator-search")?.classList.toggle("hidden", !pilot(pilotViews[view]));
  input?.addEventListener("input", search.render);
}
for (const group of $$("[data-operator-tabs]")) {
  const section = group.closest("section");
  const workflow = section?.id === "deviceEditorView" ? "fleet" : "administration";
  if (!pilot(workflow)) continue;
  group.setAttribute("role", "tablist");
  const tabs = [...group.querySelectorAll("button")];
  const selectTab = (tab) => {
    tabs.forEach((button) => {
      const selected = button === tab;
      button.setAttribute("aria-selected", String(selected));
      button.tabIndex = selected ? 0 : -1;
    });
  };
  tabs.forEach((tab) => {
    const panelId = tab.dataset.tab || tab.dataset.setTab;
    const panel = document.getElementById(panelId);
    tab.id ||= `operatorTab-${panelId}`;
    tab.setAttribute("role", "tab");
    tab.setAttribute("aria-controls", panelId);
    panel?.setAttribute("role", "tabpanel");
    panel?.setAttribute("aria-labelledby", tab.id);
  });
  selectTab(tabs.find((button) => button.classList.contains("active")));
  group.addEventListener("click", (event) => {
    const tab = event.target.closest("button");
    if (tabs.includes(tab)) selectTab(tab);
  });
  group.addEventListener("keydown", (event) => {
    const index = tabs.indexOf(event.target);
    if (index < 0) return;
    const next = { Home: 0, End: tabs.length - 1, ArrowRight: (index + 1) % tabs.length, ArrowLeft: (index + tabs.length - 1) % tabs.length }[event.key];
    if (next === undefined) return;
    event.preventDefault();
    tabs[next].click();
    tabs[next].focus();
  });
}

const interfaceLink = $("#hubInterfaceLink");
if (interfaceLink) {
  const url = new URL(location.href);
  const active = ["fleet", "broadcast", "library", "administration"].some(pilot);
  if (active) url.searchParams.delete("interface");
  else url.searchParams.set("interface", "all");
  interfaceLink.href = url.pathname + url.search + url.hash;
  interfaceLink.textContent = active ? "Use previous interface" : "Try redesigned Hub";
  interfaceLink.classList.remove("hidden");
}

async function api(path, options = {}) {
  const headers = { "content-type": "application/json", ...(options.headers || {}) };
  if (state.session?.access_token) headers.authorization = `Bearer ${state.session.access_token}`;
  const response = await fetch(path, { ...options, headers });
  const result = await response.json().catch(() => ({}));
  if (response.status === 401) {
    localStorage.removeItem("glzhub_session");
    state.session = null;
    showApp();
  }
  if (!response.ok) {
    const err = new Error(result.error || `Request failed (${response.status})`);
    err.status = response.status;
    throw err;
  }
  return result;
}

async function loadPublicConfig() {
  state.config = await api("/api/v1/public-config");
}

async function signIn(email, password) {
  const response = await fetch(`${state.config.supabaseUrl}/auth/v1/token?grant_type=password`, {
    method: "POST",
    headers: { "content-type": "application/json", apikey: state.config.publishableKey },
    body: JSON.stringify({ email, password })
  });
  const result = await response.json();
  if (!response.ok) throw new Error(result.error_description || result.msg || "Sign-in failed.");
  state.session = result;
  localStorage.setItem("glzhub_session", JSON.stringify(result));
}

function restoreSession() {
  try {
    const session = JSON.parse(localStorage.getItem("glzhub_session"));
    if (session?.access_token && session.expires_at * 1000 > Date.now()) state.session = session;
  } catch { }
}

function showApp() {
  const authed = Boolean(state.session) && !inviteToken;
  if (!authed) { stopStreamPreview(); closePairDialog(); }
  toggleMobileNav(false, false);
  const shell = $(".shell");
  if (shell) shell.classList.toggle("unauthed", !authed);
  $("#inviteView")?.classList.toggle("hidden", !inviteToken);
  $("#authView")?.classList.toggle("hidden", authed || Boolean(inviteToken));
  $("#appView")?.classList.toggle("hidden", !authed);
  $("#mainRail")?.classList.toggle("hidden", !authed);
  $(".mobile-top-bar")?.classList.toggle("hidden", !authed);
  $("#signOut")?.classList.toggle("hidden", !authed);
  const accountEmail = $("#accountEmail");
  if (accountEmail) accountEmail.textContent = state.session?.user?.email || "Not signed in";
}

function openPairDialog() {
  const dialog = $("#pairDialog");
  if (!dialog) return;
  $("#pairError").textContent = "";
  if (!dialog.open) dialog.showModal();
  loadPairingRequests();
  if (!state.playlists.length) {
    loadPlaylists().then(() => renderPairPlaylistSelectors()).catch(() => {});
  } else {
    renderPairPlaylistSelectors();
  }
}

function closePairDialog() {
  const dialog = $("#pairDialog");
  if (dialog?.open) dialog.close();
}

$("#inviteForm").addEventListener("submit", async (event) => {
  event.preventDefault();
  $("#inviteError").textContent = "";
  const password = $("#invitePassword").value;
  if (password !== $("#invitePasswordConfirm").value) {
    $("#inviteError").textContent = "Passwords do not match.";
    return;
  }
  try {
    const response = await fetch(`${state.config.supabaseUrl}/auth/v1/user`, {
      method: "PUT",
      headers: {
        "content-type": "application/json",
        apikey: state.config.publishableKey,
        authorization: `Bearer ${inviteToken}`
      },
      body: JSON.stringify({ password })
    });
    const result = await response.json().catch(() => ({}));
    if (!response.ok) throw new Error(result.msg || result.message || "Could not set password.");
    history.replaceState(null, "", location.pathname);
    location.reload();
  } catch (error) {
    $("#inviteError").textContent = error.message;
  }
});

function showView(name) {
  if (name === "pair") {
    openPairDialog();
    return;
  }
  if (name === "live") {
    name = "devices";
  }
  const openEpgTab = name === "epg";
  if (openEpgTab) {
    name = "studio";
  }
  const drawerWasOpen = $("#mainRail").classList.contains("open");
  toggleMobileNav(false, false);
  $("#mainAppHeader").classList.toggle("hidden", name === "device-editor");
  $("#devicesView").classList.toggle("hidden", name !== "devices");
  $("#deviceEditorView").classList.toggle("hidden", name !== "device-editor");
  $("#groupsView").classList.toggle("hidden", name !== "groups");
  $("#sitesView").classList.toggle("hidden", name !== "sites");
  $("#appsView").classList.toggle("hidden", name !== "apps");
  $("#experienceView").classList.toggle("hidden", name !== "experience");
  $("#radioView").classList.toggle("hidden", name !== "radio");
  $("#webViewersView")?.classList.toggle("hidden", name !== "web-viewers");
  $("#eventsView")?.classList.toggle("hidden", name !== "events");
  $("#moviesView")?.classList.toggle("hidden", name !== "movies");
  $("#studioView").classList.toggle("hidden", name !== "studio");
  $("#settingsView")?.classList.toggle("hidden", name !== "settings");
  ["#pairButton", "#refreshDashboardButton", "#syncAllScreensButton"].forEach((id) => {
    $(id)?.classList.toggle("hidden", name !== "devices");
  });

  const pageTitles = {
    "web-viewers": "Web & iOS Viewers",
    apps: "App management",
    groups: "Device Groups",
    sites: "Locations",
    experience: "Home branding",
    radio: "Radio Streams",
    events: "Live Event Channels",
    movies: "Movie Library",
    studio: "Lineups",
    settings: "Hub Settings & Administration",
    devices: "Your TVs"
  };
  $("#pageTitle").textContent = pageTitles[name] || "Your TVs";

  const breadcrumbSections = {
    devices: { section: "Fleet", current: "Devices" },
    groups: { section: "Fleet", current: "Device Groups" },
    sites: { section: "Fleet", current: "Locations" },
    "web-viewers": { section: "Fleet", current: "Web Viewers" },
    studio: { section: "Broadcast", current: "Lineups" },
    events: { section: "Broadcast", current: "Live Events" },
    movies: { section: "Library", current: "Movies" },
    radio: { section: "Library", current: "Radio Streams" },
    experience: { section: "Administration", current: "Home Branding" },
    apps: { section: "Administration", current: "App Library" },
    settings: { section: "Administration", current: "Settings" }
  };
  const bc = breadcrumbSections[name] || { section: "Fleet", current: "Your TVs" };
  const bcSectionEl = $("#bcSection");
  const bcCurrentEl = $("#bcCurrent");
  if (bcSectionEl) bcSectionEl.textContent = bc.section;
  if (bcCurrentEl) bcCurrentEl.textContent = bc.current;

  setActiveRailLink(openEpgTab ? "epg" : name === "device-editor" ? "devices" : name);
  if (name === "web-viewers") loadWebViewers();
  if (name === "radio") loadRadioStations();
  if (name === "events") loadEventChannels();
  if (name === "movies") loadMovies();
  if (name === "studio") {
    if (!openEpgTab || state.playlists.length) loadPlaylists();
    switchStudioTab(openEpgTab ? "epg" : "lineups");
  }
  if (name === "groups") loadDevices();
  if (name === "settings") renderSettings();
  operatorView = openEpgTab ? "epg" : name;
  updateNavBadges();
  if (drawerWasOpen) $("#pageTitle").focus();
}

function setActiveRailLink(view) {
  $$(".nav[data-view]").forEach((button) => {
    const active = button.dataset.view === view;
    button.classList.toggle("active", active);
    if (active) button.setAttribute("aria-current", "page");
    else button.removeAttribute("aria-current");
  });
}

function isOnline(device) {
  return device.last_seen_at && Date.now() - new Date(device.last_seen_at).getTime() < 10 * 60_000;
}

function deviceActivity(device) {
  if (!isOnline(device)) return { label: "Offline", className: "offline" };
  if (["queued", "syncing"].includes(device.sync_status)) {
    return {
      label: device.sync_message || (device.sync_status === "queued" ? "Waiting for TV" : "Syncing"),
      className: "syncing",
      progress: Math.max(0, Math.min(100, Number(device.sync_progress) || 0))
    };
  }
  if (device.sync_status === "failed") {
    return { label: device.sync_message || "Sync failed", className: "sync-failed" };
  }
  if (device.activity_type === "channel" && device.activity_label) {
    return { label: `Watching · ${device.activity_label}`, className: "watching" };
  }
  if (device.activity_type === "radio" && device.activity_label) {
    return { label: `Listening · ${device.activity_label}`, className: "listening" };
  }
  if (device.activity_type === "movie" && device.activity_label) {
    return { label: `Watching movie · ${device.activity_label}`, className: "watching" };
  }
  if (device.activity_type === "app" && device.activity_label) {
    return { label: `App launched · ${device.activity_label}`, className: "app-active" };
  }
  return { label: "Home screen", className: "idle" };
}

function escapeHtml(value = "") {
  const div = document.createElement("div");
  div.textContent = value;
  return div.innerHTML;
}

function formatRelativeTime(isoDate) {
  if (!isoDate) return "Never";
  const diffSec = Math.floor((Date.now() - new Date(isoDate).getTime()) / 1000);
  if (diffSec < 15) return "Just now";
  if (diffSec < 60) return `${diffSec}s ago`;
  const diffMin = Math.floor(diffSec / 60);
  if (diffMin < 60) return `${diffMin}m ago`;
  const diffHours = Math.floor(diffMin / 60);
  if (diffHours < 24) return `${diffHours}h ago`;
  const diffDays = Math.floor(diffHours / 24);
  if (diffDays === 1) return "Yesterday";
  if (diffDays < 7) return `${diffDays}d ago`;
  return new Date(isoDate).toLocaleDateString([], { month: "short", day: "numeric" });
}

let activeDeviceFilter = "all";
let deviceSearchQuery = "";

function renderDevices() {
  const total = state.devices.length;
  const onlineCount = state.devices.filter(isOnline).length;
  const syncingCount = state.devices.filter((d) => ["queued", "syncing"].includes(d.sync_status)).length;
  const attentionCount = state.devices.filter((d) => Boolean(d.last_error)).length;

  const devCountEl = $("#deviceCount");
  if (devCountEl) devCountEl.textContent = total;
  const onlineCountEl = $("#onlineCount");
  if (onlineCountEl) onlineCountEl.textContent = onlineCount;
  const syncingCountEl = $("#syncingCount");
  if (syncingCountEl) syncingCountEl.textContent = syncingCount;
  const attentionCountEl = $("#attentionCount");
  if (attentionCountEl) attentionCountEl.textContent = attentionCount;

  const fleetBadge = $("#fleetScoreBadge");
  if (fleetBadge) {
    fleetBadge.textContent = total > 0 ? `${onlineCount} / ${total} ONLINE` : "NO SCREENS";
    fleetBadge.style.color = onlineCount === total && total > 0 ? "var(--success)" : "var(--text-muted)";
  }

  const syncBadge = $("#syncingBadge");
  if (syncBadge) {
    syncBadge.textContent = syncingCount > 0 ? `${syncingCount} IN PROGRESS` : "IN SYNC";
    syncBadge.style.color = syncingCount > 0 ? "var(--accent)" : "var(--text-muted)";
  }

  const attentionBadge = $("#attentionIndicator");
  if (attentionBadge) {
    attentionBadge.textContent = attentionCount > 0 ? `${attentionCount} ATTENTION` : "ALL CLEAR";
    attentionBadge.style.color = attentionCount > 0 ? "var(--danger)" : "var(--success)";
  }

  const query = deviceSearchQuery.trim().toLowerCase();
  const filtered = state.devices.filter((device) => {
    const isDevOnline = isOnline(device);
    const isDevSyncing = ["queued", "syncing"].includes(device.sync_status);

    if (activeDeviceFilter === "online" && !isDevOnline) return false;
    if (activeDeviceFilter === "syncing" && !isDevSyncing) return false;
    if (activeDeviceFilter === "offline" && isDevOnline) return false;
    if (activeDeviceFilter === "attention" && !device.last_error) return false;

    if (!query) return true;
    const siteName = state.sites.find((s) => s.id === device.site_id)?.name || "";
    const text = [device.name, device.guest_name, device.room_number, device.model, siteName, device.platform].filter(Boolean).join(" ").toLowerCase();
    return text.includes(query);
  });

  $("#emptyState")?.classList.toggle("hidden", total > 0);

  if (total === 0) {
    $("#deviceGrid").innerHTML = "";
    return;
  }

  if (filtered.length === 0) {
    $("#deviceGrid").innerHTML = `<div style="padding:40px;text-align:center;color:var(--text-muted);font-size:13.5px;">No screens match the current filter.</div>`;
    return;
  }

  $("#deviceGrid").innerHTML = `<div class="list-head"><span>Device</span><span>Location</span><span>Status</span><span>Activity</span><span>App</span><span>Last contact</span></div>` +
    filtered.map((device) => {
      const activity = deviceActivity(device);
      const isDevOnline = isOnline(device);
      let statusPillClass = "offline";
      let statusLabel = "OFFLINE";
      if (isDevOnline) {
        if (device.sync_status === "syncing") {
          statusPillClass = "syncing";
          statusLabel = "SYNCING";
        } else if (device.sync_status === "queued") {
          statusPillClass = "queued";
          statusLabel = "QUEUED";
        } else if (device.last_error) {
          statusPillClass = "attention";
          statusLabel = "ALERT";
        } else {
          statusPillClass = "online";
          statusLabel = "ONLINE";
        }
      } else if (device.sync_status === "queued") {
        statusPillClass = "queued";
        statusLabel = "QUEUED";
      }

      const ring = String(device.update_channel || "production").toLowerCase();
      const ringBadge = (ring === "testing" || ring === "beta")
        ? ` <span class="meta-pill" style="font-size:10px;padding:1px 5px;color:#f59e0b;border-color:rgba(245,158,11,0.35);">TESTING</span>`
        : ring === "weekly"
          ? ` <span class="meta-pill" style="font-size:10px;padding:1px 5px;color:#38bdf8;border-color:rgba(56,189,248,0.35);">WEEKLY</span>`
          : ring === "biweekly"
            ? ` <span class="meta-pill" style="font-size:10px;padding:1px 5px;color:#818cf8;border-color:rgba(129,140,248,0.35);">BI-WEEKLY</span>`
            : ring === "monthly"
              ? ` <span class="meta-pill" style="font-size:10px;padding:1px 5px;color:#34d399;border-color:rgba(52,211,153,0.35);">MONTHLY</span>`
              : "";
      return `
    <button class="device-row" data-device-id="${device.id}">
      <span class="device-identity">
        <span class="device-screen-badge ${isDevOnline ? "online" : ""}">
          <svg class="icon"><use href="#icon-screens"/></svg>
        </span>
        <span>
          <strong>${escapeHtml(device.name)}</strong>
          <small>${escapeHtml(device.guest_name || "Viewer")}${device.room_number ? ` · ${escapeHtml(device.room_number)}` : ""}</small>
        </span>
      </span>
      <span data-label="Location">${escapeHtml(state.sites.find((site) => site.id === device.site_id)?.name || "Unassigned")}</span>
      <span><span class="status-pill ${statusPillClass}"><span class="status-dot"></span>${statusLabel}</span></span>
      <span data-label="Activity"><span class="activity ${activity.className}">${escapeHtml(activity.label)}${activity.progress == null ? "" : ` · ${activity.progress}%`}</span>${activity.progress == null ? "" : `<span class="sync-track"><span style="width:${activity.progress}%"></span></span>`}</span>
      <span data-label="App">v${escapeHtml(device.app_version || "1.0")}${ringBadge}</span>
      <span data-label="Last contact" title="${device.last_seen_at ? new Date(device.last_seen_at).toLocaleString() : ''}">${formatRelativeTime(device.last_seen_at)}${device.last_error ? `<small class="attention" style="color:var(--danger);display:block;margin-top:2px;">${escapeHtml(device.last_error)}</small>` : ""}</span>
    </button>`;
    }).join("");

  $$(".device-row").forEach((row) => row.addEventListener("click", () => openDevice(row.dataset.deviceId)));
  updateNavBadges();
}

let deviceActivityRefresh = false;
async function refreshDeviceActivity() {
  if (!state.session || $("#devicesView")?.classList.contains("hidden") || deviceActivityRefresh) return;
  deviceActivityRefresh = true;
  try {
    const result = await api("/api/v1/admin/devices");
    state.devices = result.devices;
    renderDevices();
    refreshStreamUsage().catch(() => { });
  } finally {
    deviceActivityRefresh = false;
  }
}

// Live streams in use on the provider account (TVs + web viewers) vs. the provider limit.
async function refreshStreamUsage() {
  const card = $("#streamUsageCount");
  if (!card || !state.session) return;
  const usage = await api("/api/v1/admin/streams");
  renderStreamUsage(usage);
}

function renderStreamUsage(usage) {
  const count = $("#streamUsageCount");
  const badge = $("#streamUsageBadge");
  const detail = $("#streamUsageDetail");
  if (!count || !usage) return;
  const limit = Number(usage.providerLimit || 5);
  const inUse = Number(usage.inUse || 0);
  count.textContent = `${inUse} / ${limit}`;
  count.style.color = inUse >= limit ? "var(--danger, #ef4444)" : inUse >= Number(usage.safeLimit || limit - 1) ? "var(--amber, #f59e0b)" : "";
  if (badge) badge.textContent = `WEB ${Number(usage.webStreams || 0)} / ${Number(usage.webAllowance || 0)}`;
  if (!detail) return;
  const rows = [
    ...(usage.devices || []).map((d) => `<li><strong>${escapeHtml(d.name || "TV")}</strong> · TV · ${Number(d.streams)} stream${Number(d.streams) === 1 ? "" : "s"}${d.activity ? ` · ${escapeHtml(d.activity)}` : ""}</li>`),
    ...(usage.web || []).map((w) => `<li><strong>${escapeHtml(w.viewer || "Web viewer")}</strong> · Web · ${Number(w.streams)} stream${Number(w.streams) === 1 ? "" : "s"}${w.activity ? ` · ${escapeHtml(w.activity)}` : ""}${w.warnUntil ? " · <span class=\"text-amber\">stopping</span>" : ""}</li>`)
  ];
  detail.innerHTML = rows.length ? `<ul>${rows.join("")}</ul>` : "";
  detail.classList.toggle("hidden", rows.length === 0);
}

let devicePollTimer = null;
let eventsPollTimer = null;

function getEffectiveRefreshIntervalMs() {
  const raw = Number(getSettings().refreshInterval);
  if (raw === 0) return 0;
  const clampedSec = Number.isFinite(raw) && raw > 0 ? Math.max(3, raw) : 5;
  return clampedSec * 1000;
}

function restartPollingIntervals() {
  if (devicePollTimer) {
    clearInterval(devicePollTimer);
    devicePollTimer = null;
  }
  if (eventsPollTimer) {
    clearInterval(eventsPollTimer);
    eventsPollTimer = null;
  }
  const intervalMs = getEffectiveRefreshIntervalMs();
  if (intervalMs <= 0) return;
  devicePollTimer = setInterval(() => refreshDeviceActivity().catch(() => { }), intervalMs);
  eventsPollTimer = setInterval(() => {
    if (state.session && $("#eventsView") && !$("#eventsView").classList.contains("hidden")) {
      loadEventChannels().catch(() => { });
    }
  }, intervalMs);
}

async function loadDevices() {
  const [deviceResult, appResult, siteResult, groupResult] = await Promise.all([
    api("/api/v1/admin/devices"), api("/api/v1/admin/apps"), api("/api/v1/admin/sites"), api("/api/v1/admin/box-groups")
  ]);
  state.devices = deviceResult.devices;
  refreshStreamUsage().catch(() => { });
  state.apps = appResult.apps;
  state.sites = siteResult.sites;
  state.groups = groupResult.groups || [];
  if (!state.sites.some((site) => site.id === state.selectedSiteId)) {
    state.selectedSiteId = state.sites[0]?.id || null;
  }
  await loadExperience();
  renderDevices();
  renderApps();
  renderSites();
  renderSiteSelectors();
  renderPairPlaylistSelectors();
  renderExperience();
  renderBoxGroups();
  updateNavBadges();
}

function renderPairPlaylistSelectors() {
  const plSel = $("#pairPlaylist");
  if (plSel) {
    const prev = plSel.value;
    const tvPlaylists = (state.playlists || []).filter((p) => p.target_app !== "radio");
    plSel.innerHTML = `<option value="">Select a TV playlist…</option>` + tvPlaylists.map((p) => {
      const count = Array.isArray(p.playlist_items) ? p.playlist_items.length : (p.item_count ?? 0);
      return `<option value="${escapeHtml(p.id)}">${escapeHtml(p.title)} (${count} ch)</option>`;
    }).join("");
    if (prev && tvPlaylists.some((p) => p.id === prev)) {
      plSel.value = prev;
    } else if (tvPlaylists.length === 1) {
      plSel.value = tvPlaylists[0].id;
    }
  }
  const grpSel = $("#pairBoxGroup");
  if (grpSel) {
    const prev = grpSel.value;
    grpSel.innerHTML = `<option value="">None (use playlist selected above)</option>` + (state.groups || []).map((g) => {
      const plName = (state.playlists || []).find((p) => p.id === g.playlist_id)?.title;
      return `<option value="${escapeHtml(g.id)}">${escapeHtml(g.name)}${plName ? ` · ${escapeHtml(plName)}` : ""}</option>`;
    }).join("");
    if (prev && (state.groups || []).some((g) => g.id === prev)) grpSel.value = prev;
  }
}

async function loadPairingRequests() {
  if (!state.session || !$("#pairDialog")?.open) return;
  try {
    const result = await api("/api/v1/admin/enrollments");
    state.enrollments = result.enrollments || [];
    $("#pairingScanStatus").textContent = state.enrollments.length
      ? `${state.enrollments.length} waiting`
      : "No requests yet";
    $("#pairingRequestList").innerHTML = state.enrollments.map((enrollment) => `
      <div class="pairing-request">
        <span class="pairing-request-info">
          <strong>${escapeHtml(enrollment.model || "Android TV")}</strong>
          <small>${escapeHtml(enrollment.platform || "Android TV")} · v${escapeHtml(enrollment.app_version || "unknown")} · requested ${new Date(enrollment.created_at).toLocaleTimeString()}</small>
        </span>
        <button type="button" class="primary" data-pairing-code="${escapeHtml(enrollment.pairing_code)}">Pair</button>
      </div>`).join("");
    $$("[data-pairing-code]").forEach((button) => button.addEventListener("click", () => {
      $("#pairingCode").value = button.dataset.pairingCode;
      $("#pairDeviceName").value ||= state.enrollments.find(
        (item) => item.pairing_code === button.dataset.pairingCode
      )?.model || "New TV";
      $("#pairDeviceName").focus();
    }));
  } catch (error) {
    $("#pairingScanStatus").textContent = "Discovery unavailable";
  }
}

setInterval(loadPairingRequests, 3_000);

async function loadExperience() {
  if (!state.selectedSiteId) {
    state.experience = null;
    return;
  }
  const result = await api(`/api/v1/admin/guest-experience?siteId=${encodeURIComponent(state.selectedSiteId)}`);
  state.experience = result.profile;
}

function renderSiteSelectors() {
  const options = state.sites.map((site) =>
    `<option value="${site.id}">${escapeHtml(site.name)}</option>`
  ).join("");
  $("#experienceSite").innerHTML = options;
  $("#experienceSite").value = state.selectedSiteId || "";
  $("#pairSite").innerHTML = `<option value="">Unassigned</option>${options}`;
}

let siteSearchQuery = "";
$("#siteSearchInput")?.addEventListener("input", (e) => {
  siteSearchQuery = e.target.value.trim().toLowerCase();
  renderSites();
});

function renderSites() {
  const container = $("#siteList");
  if (!container) return;
  const filtered = state.sites.filter((site) => {
    if (!siteSearchQuery) return true;
    return [site.name, site.address].filter(Boolean).join(" ").toLowerCase().includes(siteSearchQuery);
  });

  $("#siteEmpty").classList.toggle("hidden", state.sites.length > 0);
  if (!filtered.length && state.sites.length > 0) {
    container.innerHTML = `<div style="text-align:center;color:var(--text-muted);padding:30px;">No locations match "${escapeHtml(siteSearchQuery)}".</div>`;
    return;
  }

  container.innerHTML = filtered.map((site) => {
    const devices = state.devices.filter((device) => device.site_id === site.id);
    const onlineCount = devices.filter(isOnline).length;
    return `
      <article class="site-card" data-site-id="${site.id}">
        <div class="card-main-info">
          <div class="card-glyph-badge">
            <svg class="icon"><use href="#icon-property"/></svg>
          </div>
          <div class="card-details">
            <h4>${escapeHtml(site.name)}</h4>
            <p>${escapeHtml(site.address || "No address entered")}</p>
            <div class="card-meta-pills">
              <span class="meta-pill">${devices.length} Screen${devices.length === 1 ? "" : "s"}</span>
              <span class="status-pill ${onlineCount > 0 ? "online" : "offline"}"><span class="status-dot"></span>${onlineCount} ONLINE</span>
            </div>
          </div>
        </div>
        <div class="card-action-bar">
          <button type="button" class="secondary open-site-experience" data-site-id="${site.id}" title="Open home portal branding">Home Branding</button>
          <button type="button" class="secondary filter-site-tvs" data-site-id="${site.id}" title="View screens for this location">Screens</button>
          <button type="button" class="secondary edit-site-btn" data-site-id="${site.id}">Edit</button>
        </div>
      </article>
    `;
  }).join("");

  $$(".open-site-experience").forEach((btn) => btn.addEventListener("click", async (e) => {
    e.stopPropagation();
    state.selectedSiteId = btn.dataset.siteId;
    $("#experienceSite").value = state.selectedSiteId;
    await loadExperience();
    renderExperience();
    showView("experience");
  }));

  $$(".filter-site-tvs").forEach((btn) => btn.addEventListener("click", (e) => {
    e.stopPropagation();
    const site = state.sites.find((s) => s.id === btn.dataset.siteId);
    if (site) {
      deviceSearchQuery = site.name;
      const devSearchInput = $("#deviceSearchInput");
      if (devSearchInput) devSearchInput.value = site.name;
      renderDevices();
      showView("devices");
    }
  }));

  $$(".edit-site-btn").forEach((btn) => btn.addEventListener("click", (e) => {
    e.stopPropagation();
    openSite(btn.dataset.siteId);
  }));
  updateNavBadges();
}

function updateBrandingPreview() {
  const name = $("#propertyName").value.trim() || "GLZ TV";
  const msg = $("#welcomeMessage").value.trim() || "Live TV, Movies, Sports & Radio.";
  const logo = $("#logoUrl").value.trim();
  const hero = $("#heroImageUrl").value.trim();

  $("#previewPropertyName").textContent = name;
  $("#previewWelcomeMsg").textContent = msg;

  const logoImg = $("#logoPreviewImg");
  if (logoImg) {
    if (logo) {
      logoImg.src = logo;
      logoImg.classList.remove("hidden");
    } else {
      logoImg.classList.add("hidden");
    }
  }

  const heroBackdrop = $("#heroPreviewBackdrop");
  if (heroBackdrop) {
    const existingVid = heroBackdrop.querySelector("video.hero-preview-video");
    const isVideo = /\.(mp4|webm|mov)(\?|$)/i.test(hero);
    if (hero && isVideo) {
      heroBackdrop.style.backgroundImage = "linear-gradient(135deg, rgba(15,32,56,0.6) 0%, rgba(6,12,22,0.9) 100%)";
      let vid = existingVid;
      if (!vid) {
        vid = document.createElement("video");
        vid.className = "hero-preview-video";
        vid.muted = true;
        vid.loop = true;
        vid.autoplay = true;
        vid.playsInline = true;
        vid.style.cssText = "position:absolute;inset:0;width:100%;height:100%;object-fit:cover;opacity:0.55;pointer-events:none;z-index:0;";
        heroBackdrop.style.position = "relative";
        heroBackdrop.insertBefore(vid, heroBackdrop.firstChild);
      }
      if (vid.src !== hero) vid.src = hero;
    } else {
      if (existingVid) existingVid.remove();
      if (hero) {
        heroBackdrop.style.backgroundImage = `linear-gradient(135deg, rgba(15,32,56,0.6) 0%, rgba(6,12,22,0.9) 100%), url('${hero}')`;
      } else {
        heroBackdrop.style.backgroundImage = "";
      }
    }
  }
}

function renderServiceTiles(services = []) {
  const container = $("#serviceTilesList");
  if (!container) return;
  if (!services.length) {
    container.innerHTML = `<div style="grid-column:1/-1;text-align:center;color:var(--text-muted);padding:24px;border:1px dashed var(--line);border-radius:var(--radius-md);font-size:13px;">No quick info cards configured. Click "+ Add Info Card" above to add support or helpful network links.</div>`;
    return;
  }
  container.innerHTML = services.map((s, idx) => `
    <div class="service-tile-card" data-index="${idx}">
      <div class="service-tile-header">
        <input class="service-tile-title-input service-input-title" value="${escapeHtml(s.title || "")}" placeholder="Card Title (e.g. Support Portal)" maxlength="100">
        <button type="button" class="danger-button delete-service-tile small-btn" data-index="${idx}">Delete</button>
      </div>
      <div class="service-tile-field">
        <label>Short Description</label>
        <input class="service-input-subtitle" value="${escapeHtml(s.subtitle || "")}" placeholder="e.g. Channel guide help &amp; contact" maxlength="180">
      </div>
      <div class="service-tile-field">
        <label>Action Link (HTTPS / Internal)</label>
        <div style="display:flex;gap:8px;">
          <input class="service-input-url" value="${escapeHtml(s.actionUrl || "")}" placeholder="https://tv.glztech.com" style="flex:1;">
          ${s.actionUrl ? `<button type="button" class="secondary test-service-url small-btn" data-url="${escapeHtml(s.actionUrl)}">↗ Test</button>` : ""}
        </div>
      </div>
    </div>
  `).join("");

  $$(".delete-service-tile").forEach((btn) => btn.addEventListener("click", () => {
    const current = getServiceTilesFromUI();
    current.splice(Number(btn.dataset.index), 1);
    renderServiceTiles(current);
  }));

  $$(".test-service-url").forEach((btn) => btn.addEventListener("click", () => {
    if (btn.dataset.url) window.open(btn.dataset.url, "_blank", "noopener,noreferrer");
  }));
}

function getServiceTilesFromUI() {
  return $$(".service-tile-card").map((card) => ({
    title: card.querySelector(".service-input-title")?.value.trim() || "Info",
    subtitle: card.querySelector(".service-input-subtitle")?.value.trim() || null,
    actionUrl: card.querySelector(".service-input-url")?.value.trim() || null
  })).filter((s) => s.title);
}

function renderExperience() {
  const profile = state.experience || {};
  const currentSite = state.sites.find((s) => s.id === state.selectedSiteId);
  const assignedDevices = state.devices.filter((d) => d.site_id === state.selectedSiteId);
  const onlineAssigned = assignedDevices.filter(isOnline).length;

  $("#experiencePropertyTitle").textContent = currentSite ? `${currentSite.name} Branding` : "Home Branding";
  const screensCountEl = $("#experienceScreensCount");
  if (screensCountEl) screensCountEl.textContent = `${assignedDevices.length} Screen${assignedDevices.length === 1 ? "" : "s"} Assigned`;
  const onlineCountEl = $("#experienceOnlineCount");
  if (onlineCountEl) {
    onlineCountEl.innerHTML = `<span class="status-dot"></span>${onlineAssigned} ONLINE`;
    onlineCountEl.className = `status-pill ${onlineAssigned > 0 ? "online" : "offline"}`;
  }

  $("#propertyName").value = profile.property_name || (currentSite ? currentSite.name : "GLZ TV");
  $("#welcomeMessage").value = profile.welcome_message || "Live TV, Movies, Sports & Radio.";
  $("#logoUrl").value = profile.logo_url || "";
  $("#heroImageUrl").value = profile.hero_image_url || "";
  $("#wifiName").value = profile.wifi_name || "";
  $("#wifiInstructions").value = profile.wifi_instructions || "";
  $("#checkoutTime").value = profile.checkout_time || "";
  $("#frontDesk").value = profile.front_desk || "";
  $("#noticeTitle").value = profile.notice_title || "";
  $("#noticeBody").value = profile.notice_body || "";
  
  updateBrandingPreview();
  renderServiceTiles(profile.services || []);
}

function renderApps() {
  $("#appEmpty")?.classList.toggle("hidden", state.apps.length > 0);
  const container = $("#appList");
  if (!container) return;
  const apps = state.apps.filter((app) => matchesCatalog("apps", app.name, app.package_name, app.version_name));
  container.innerHTML = apps.map((app) => `
    <article class="group-card" data-app-id="${app.id}">
      <div class="card-main-info">
        <div class="card-glyph-badge">
          <svg class="icon"><use href="#icon-apps"/></svg>
        </div>
        <div class="card-details">
          <h4>${escapeHtml(app.name)}</h4>
          <p style="font-family:var(--font-mono); font-size:11.5px;">${escapeHtml(app.package_name)}</p>
          <div class="card-meta-pills">
            <span class="source-badge meta-pill">${app.source_type === "play_store" ? "GOOGLE PLAY STORE" : "HTTPS REPOSITORY"}</span>
            <span class="meta-pill">v${escapeHtml(app.version_name || "Latest")}</span>
          </div>
        </div>
      </div>
      <div class="card-action-bar">
        <button type="button" class="secondary edit-app" data-app-id="${app.id}">Edit</button>
      </div>
    </article>
  `).join("") || (state.apps.length ? '<p class="operator-empty">No apps match your search.</p>' : "");
  $$(".edit-app").forEach((button) => button.addEventListener("click", () => openApp(button.dataset.appId)));
  updateNavBadges();
}

function openApp(id = "") {
  const app = state.apps.find((item) => item.id === id);
  $("#appForm").reset();
  $("#appId").value = app?.id || "";
  $("#appDialogTitle").textContent = app ? "Edit managed app" : "Add a managed app";
  $("#appName").value = app?.name || "";
  $("#appPackage").value = app?.package_name || "";
  $("#appSource").value = app?.source_type || "play_store";
  $("#appVersion").value = app?.version_name || "";
  $("#appUrl").value = app?.source_url || "";
  $("#appSha").value = app?.sha256 || "";
  $("#deleteApp").classList.toggle("hidden", !app);
  $("#saveApp").textContent = app ? "Save changes" : "Add to library";
  $("#appError").textContent = "";
  $("#appDialog").showModal();
}

async function openDevice(id) {
  // A freshly paired device is usually opened before Playlist Studio (or even
  // the dashboard) has finished loading, so state.playlists / sites / groups can
  // still be empty — which left the "Channel lineup" selector with no options
  // until the operator reloaded the portal. Lazy-load whatever is missing.
  const pending = [];
  if (!state.playlists.length) pending.push(loadPlaylists().catch(() => {}));
  if (!state.sites.length || !state.groups.length || !state.apps.length) {
    pending.push(loadDevices().catch(() => {}));
  }
  if (pending.length) await Promise.all(pending);

  const device = state.devices.find((item) => item.id === id);
  if (!device) return;
  $("#deviceId").value = device.id;
  $("#configVersion").value = device.config_version;

  $("#editorDeviceTitle").textContent = device.name || "Untitled Screen";
  const isDevOnline = isOnline(device);
  const statusEl = $("#editorDeviceStatus");
  if (statusEl) {
    let statusClass = "offline";
    let statusLabel = "OFFLINE";
    if (isDevOnline) {
      if (device.sync_status === "syncing") {
        statusClass = "syncing";
        statusLabel = "SYNCING";
      } else if (device.sync_status === "queued") {
        statusClass = "queued";
        statusLabel = "QUEUED";
      } else if (device.last_error) {
        statusClass = "attention";
        statusLabel = "ALERT";
      } else {
        statusClass = "online";
        statusLabel = "ONLINE";
      }
    } else if (device.sync_status === "queued") {
      statusClass = "queued";
      statusLabel = "QUEUED";
    }
    statusEl.className = `status-pill ${statusClass}`;
    statusEl.innerHTML = `<span class="status-dot"></span>${statusLabel}`;
  }
  const modelEl = $("#editorDeviceModel");
  if (modelEl) modelEl.textContent = device.model || "Android TV";
  const siteEl = $("#editorDeviceSite");
  const siteObj = state.sites.find((s) => s.id === device.site_id);
  if (siteEl) siteEl.textContent = siteObj?.name || "Unassigned Location";
  const versionEl = $("#editorDeviceVersion");
  if (versionEl) versionEl.textContent = `App v${device.app_version || "1.0"}`;
  const ringEl = $("#editorDeviceUpdateRing");
  if (ringEl) {
    const ch = String(device.update_channel || "production").toLowerCase();
    const ringLabels = {
      testing: "Ring: Testing",
      beta: "Ring: Testing",
      weekly: "Ring: Weekly",
      biweekly: "Ring: Bi-Weekly",
      monthly: "Ring: Monthly",
      production: "Ring: Production"
    };
    ringEl.textContent = ringLabels[ch] || "Ring: Production";
  }

  $("#deviceName").value = device.name || "";
  $("#guestName").value = device.guest_name || "";
  $("#deviceSite").innerHTML = `<option value="">Unassigned</option>` + state.sites.map((site) =>
    `<option value="${site.id}">${escapeHtml(site.name)}</option>`
  ).join("");
  $("#deviceSite").value = device.site_id || "";
  $("#deviceAssignedPlaylist").innerHTML = `<option value="">None (No Playlist — Ships Blank)</option>` + (state.playlists || []).map((pl) =>
    `<option value="${pl.id}">${escapeHtml(pl.title)} (${(pl.playlist_items || []).length} channels)</option>`
  ).join("");
  $("#deviceAssignedPlaylist").value = device.assigned_playlist_id || "";
  const assignedPlaylistId = device.assigned_playlist_id || state.groups.find((group) => group.id === device.box_group_id)?.playlist_id;
  const previewPlaylists = assignedPlaylistId
    ? state.playlists.filter((playlist) => playlist.id === assignedPlaylistId)
    : [];
  const previewChannels = previewPlaylists.flatMap((playlist) => (playlist.playlist_items || []).map((item) => {
    const metadata = item.metadata || {};
    const channelId = metadata.tvg_id || item.title;
    const label = `${metadata.tvg_chno ? `${metadata.tvg_chno} · ` : ""}${item.title}`;
    return `<option value="${escapeHtml(channelId)}">${escapeHtml(label)}</option>`;
  }));
  $("#homePreviewChannel").innerHTML = `<option value="">No live preview</option>${previewChannels.join("")}`;
  $("#homePreviewChannel").value = device.home_preview_channel_id || "";
  $("#deviceBoxGroup").innerHTML = `<option value="">No box group</option>` + state.groups.map((group) => `<option value="${group.id}">${escapeHtml(group.name)}</option>`).join("");
  $("#deviceBoxGroup").value = device.box_group_id || "";
  $("#editDeviceChannelPolicy").disabled = !(device.assigned_playlist_id || state.groups.find((group) => group.id === device.box_group_id)?.playlist_id);
  $("#roomNumber").value = device.room_number || "";
  $("#arrivalDate").value = device.arrival_date || "";
  $("#departureDate").value = device.departure_date || "";
  $("#playlistUrl").value = device.playlist_url || "";
  $("#epgUrl").value = device.epg_url || "";
  $("#weatherLocation").value = device.weather_location || "";
  $("#customConnectionLabel").value = device.custom_connection_label || "";
  $("#customIspName").value = device.custom_isp_name || "";
  $("#startDestination").value = device.start_destination || "Home";
  $("#themeMode").value = device.theme_mode || "adaptive";
  $("#osdTimeoutSeconds").value = String(device.osd_timeout_seconds || 8);
  if ($("#appLanguage")) $("#appLanguage").value = device.app_language || "en";
  $("#captionsEnabled").checked = Boolean(device.captions_enabled);
  $("#captionsLanguage").value = device.captions_language || "en";
  $("#autoStart").checked = Boolean(device.auto_start);
  $("#resumeLastChannel").checked = device.resume_last_channel !== false;
  $("#keepAwakeHome").checked = Boolean(device.keep_awake_home);
  $("#sportsBarKioskEnabled").checked = Boolean(device.sports_bar_kiosk_enabled);
  if ($("#updateChannel")) $("#updateChannel").value = device.update_channel || "production";
  $("#autoUpdate").checked = device.auto_update !== false;
  $("#wifiOnly").checked = Boolean(device.wifi_only);
  const enabledApps = new Set(
    (device.visible_apps || []).map((app) => typeof app === "string" ? app : app.packageName)
  );
  $$("#visibleApps input").forEach((input) => {
    input.checked = enabledApps.has(input.value);
  });
  $("#deployApp").innerHTML = state.apps.length
    ? state.apps.map((app) => `<option value="${app.id}">${escapeHtml(app.name)} · ${escapeHtml(app.package_name)}</option>`).join("")
    : `<option value="">Add an app to the library first</option>`;
  $("#deployButton").disabled = !state.apps.length;
  $("#deviceError").textContent = "";

  const refreshBtn = $("#forceRefreshDevice");
  if (refreshBtn) {
    refreshBtn.disabled = !isDevOnline;
    refreshBtn.title = isDevOnline ? "Trigger an instant EPG & M3U reload on the TV" : "Device is offline (Power on TV to sync)";
    refreshBtn.style.opacity = isDevOnline ? "1" : "0.5";
  }

  const updateNowBtn = $("#updateNowDevice");
  if (updateNowBtn) {
    updateNowBtn.disabled = !isDevOnline;
    updateNowBtn.style.opacity = isDevOnline ? "1" : "0.5";
  }

  const checkUpdateBtn = $("#checkUpdateDevice");
  if (checkUpdateBtn) {
    checkUpdateBtn.disabled = !isDevOnline;
    checkUpdateBtn.title = isDevOnline ? "Prompt TV to check for OTA APK updates on its assigned ring" : "Device is offline (Power on TV to check)";
    checkUpdateBtn.style.opacity = isDevOnline ? "1" : "0.5";
  }

  // Reset to first tab
  $$(".editor-tab").forEach((t) => t.classList.remove("active"));
  $$(".tab-pane").forEach((pane) => pane.classList.remove("active"));
  const firstTab = $(".editor-tab[data-tab='tab-general']");
  if (firstTab) firstTab.classList.add("active");
  const firstPane = $("#tab-general");
  if (firstPane) firstPane.classList.add("active");

  showView("device-editor");
  window.scrollTo({ top: 0, behavior: "smooth" });
}

function showToast(message, type = "info", duration = 3000) {
  const toastEl = $("#toast");
  const msgEl = $("#toastMessage");
  const iconEl = $("#toastIcon");
  if (!toastEl) return;

  if (pilot(pilotViews[operatorView])) {
    if (type === "error") message = `Failed · ${message}`;
    if (type === "warning") message = `Warning · ${message}`;
  }
  if (msgEl) msgEl.textContent = message;
  else toastEl.textContent = message;

  if (iconEl) {
    iconEl.textContent = type === "success" ? "✓" : (type === "error" ? "✕" : (type === "warning" ? "!" : "i"));
  }

  toastEl.className = `toast ${type} toast-${type} show`;
  clearTimeout(toastEl._timer);
  toastEl._timer = setTimeout(() => {
    toastEl.classList.remove("show");
  }, duration);
}
const toast = (msg) => showToast(msg, "info");

let currentHls = null;
function stopStreamPreview() {
  const video = $("#previewVideo");
  const audio = $("#previewAudio");
  if (currentHls) {
    currentHls.destroy();
    currentHls = null;
  }
  if (video) {
    video.pause();
    video.removeAttribute("src");
    video.load();
  }
  if (audio) {
    audio.pause();
    audio.removeAttribute("src");
    audio.load();
  }
  const dialog = $("#streamPreviewDialog");
  if (dialog?.open) dialog.close();
}

function previewStream(url, title = "Live Stream Preview", isAudio = false) {
  if (!url) {
    showToast("No stream URL provided.", "error");
    return;
  }
  stopStreamPreview();
  const dialog = $("#streamPreviewDialog");
  if (!dialog) return;

  $("#streamPreviewTitle").textContent = title;
  $("#streamPreviewSubtitle").textContent = isAudio ? "GLZ Audio Stream" : "Live Video Stream";
  $("#streamPreviewUrl").value = url;
  $("#statFormat").textContent = url.includes(".m3u8") ? "HLS (.m3u8)" : (/\.(mp4|m4v|webm)(\?|$)/i.test(url) ? "MP4 Video" : (isAudio ? "Audio Feed" : "Direct Stream"));
  $("#statResolution").textContent = isAudio ? "Audio Only" : "Detecting…";
  $("#statStatus").textContent = "Connecting…";
  $("#statStatus").className = "text-emerald";
  $("#statBuffer").textContent = "0.0s";

  const video = $("#previewVideo");
  const audio = $("#previewAudio");

  video.classList.toggle("hidden", isAudio);
  audio.classList.toggle("hidden", !isAudio);

  const targetMedia = isAudio ? audio : video;

  if (url.includes(".m3u8") && window.Hls && window.Hls.isSupported()) {
    currentHls = new window.Hls({ enableWorker: true, lowLatencyMode: true });
    currentHls.loadSource(url);
    currentHls.attachMedia(targetMedia);
    currentHls.on(window.Hls.Events.MANIFEST_PARSED, (_, data) => {
      $("#statStatus").textContent = "Streaming";
      if (!isAudio && data.levels && data.levels[0]) {
        const level = data.levels[0];
        $("#statResolution").textContent = `${level.width || 1920}×${level.height || 1080}`;
      }
      targetMedia.play().catch(() => {});
    });
    currentHls.on(window.Hls.Events.ERROR, (_, data) => {
      if (data.fatal) {
        $("#statStatus").textContent = "Stream Error";
        $("#statStatus").className = "text-amber";
      }
    });
  } else {
    targetMedia.src = url;
    targetMedia.addEventListener("loadedmetadata", () => {
      $("#statStatus").textContent = "Streaming";
      if (!isAudio && video.videoWidth) {
        $("#statResolution").textContent = `${video.videoWidth}×${video.videoHeight}`;
      }
    }, { once: true });
    targetMedia.play().catch(() => {});
  }

  // Update buffer monitor
  const bufferInterval = setInterval(() => {
    if (!dialog.open) {
      clearInterval(bufferInterval);
      return;
    }
    if (targetMedia.buffered.length > 0) {
      const bufferedEnd = targetMedia.buffered.end(targetMedia.buffered.length - 1);
      const remaining = Math.max(0, bufferedEnd - targetMedia.currentTime);
      $("#statBuffer").textContent = `${remaining.toFixed(1)}s`;
    }
  }, 1000);

  dialog.showModal();
}

$("#copyStreamUrlBtn")?.addEventListener("click", () => {
  const url = $("#streamPreviewUrl").value;
  if (url) {
    navigator.clipboard?.writeText(url).then(() => showToast("Stream URL copied to clipboard", "success"));
  }
});

$("#openExternalStreamBtn")?.addEventListener("click", () => {
  const url = $("#streamPreviewUrl").value;
  if (url) window.open(url, "_blank");
});

$("#closeStreamPreview")?.addEventListener("click", stopStreamPreview);
$("#stopAndCloseStreamBtn")?.addEventListener("click", stopStreamPreview);

const DESKTOP_RAIL_KEY = "glzhub_rail_collapsed";

function setDesktopRailCollapsed(collapsed, persist = true) {
  const shell = $(".shell");
  if (!shell) return;
  const isCollapsed = Boolean(collapsed);
  shell.classList.toggle("rail-collapsed", isCollapsed);
  $$("[data-toggle-desktop-rail]").forEach((toggleBtn) => {
    toggleBtn.setAttribute("aria-expanded", String(!isCollapsed));
    toggleBtn.title = isCollapsed ? "Expand sidebar (Ctrl+B)" : "Collapse sidebar (Ctrl+B)";
    toggleBtn.setAttribute("aria-label", isCollapsed ? "Expand sidebar" : "Collapse sidebar");
  });
  if (isCollapsed && $("#mainRail")?.contains(document.activeElement)) $("#desktopRailToggleBtn")?.focus();
  if (persist) {
    try { localStorage.setItem(DESKTOP_RAIL_KEY, isCollapsed ? "1" : "0"); } catch {}
  }
}

function toggleDesktopRail() {
  const shell = $(".shell");
  if (!shell) return;
  setDesktopRailCollapsed(!shell.classList.contains("rail-collapsed"));
}

try {
  if (localStorage.getItem(DESKTOP_RAIL_KEY) === "1") {
    setDesktopRailCollapsed(true, false);
  }
} catch {}

$$("[data-toggle-desktop-rail]").forEach((btn) =>
  btn.addEventListener("click", () => toggleDesktopRail())
);

document.addEventListener("keydown", (event) => {
  if ((event.metaKey || event.ctrlKey) && !event.shiftKey && !event.altKey && event.key.toLowerCase() === "b") {
    const tag = (event.target?.tagName || "").toLowerCase();
    if (tag === "input" || tag === "textarea" || tag === "select" || event.target?.isContentEditable) return;
    if (window.innerWidth > 768 && state.session) {
      event.preventDefault();
      toggleDesktopRail();
    }
  }
});

const mobileRailMedia = window.matchMedia?.("(max-width: 768px)");

function toggleMobileNav(open, restoreFocus = true) {
  const rail = $("#mainRail");
  const backdrop = $("#railBackdrop");
  if (!rail || !backdrop) return;
  const wasOpen = rail.classList.contains("open");
  const isMobile = mobileRailMedia?.matches ?? window.innerWidth <= 768;
  const shouldOpen = isMobile && open;
  const trigger = $("#mobileNavToggle");
  rail.classList.toggle("open", shouldOpen);
  rail.inert = isMobile && !shouldOpen;
  backdrop.classList.toggle("hidden", !shouldOpen);
  trigger.setAttribute("aria-expanded", String(shouldOpen));
  $("main").inert = shouldOpen;
  if (shouldOpen) {
    rail.setAttribute("role", "dialog");
    rail.setAttribute("aria-modal", "true");
    $("#closeRailButton").focus();
  } else {
    rail.removeAttribute("role");
    rail.removeAttribute("aria-modal");
    if (wasOpen && restoreFocus && isMobile) trigger.focus();
  }
}

mobileRailMedia?.addEventListener("change", () => toggleMobileNav(false));
$("#mainRail")?.addEventListener("keydown", (event) => {
  if (!$("#mainRail").classList.contains("open")) return;
  if (event.key === "Escape") {
    event.preventDefault();
    toggleMobileNav(false);
  }
  if (event.key !== "Tab") return;
  const controls = $$("#mainRail :is(a[href], button, [tabindex='0'])")
    .filter((control) => !control.disabled && control.getClientRects().length);
  const first = controls[0];
  const last = controls.at(-1);
  if (event.shiftKey && document.activeElement === first) {
    event.preventDefault();
    last?.focus();
  } else if (!event.shiftKey && document.activeElement === last) {
    event.preventDefault();
    first?.focus();
  }
});
$("#mobileNavToggle")?.addEventListener("click", () => toggleMobileNav(true));
$("#closeRailButton")?.addEventListener("click", () => toggleMobileNav(false));
$("#railBackdrop")?.addEventListener("click", () => toggleMobileNav(false));
$("#mobileRefreshBtn")?.addEventListener("click", () => {
  refreshDeviceActivity();
  showToast("Refreshing status…", "info");
});

/* ----- Design System, Settings & Theme Engine ----- */
const SETTINGS_KEY = "glzhub_settings";
const DEFAULT_SETTINGS = {
  refreshInterval: 5,
  startDestination: "Home",
  themeMode: "dark",
  osdTimeout: 8,
  captionsLanguage: "en",
  appLanguage: "en",
  updateChannel: "production",
  autoStart: true,
  resumeLastChannel: true,
  keepAwakeHome: false,
  sportsBarKiosk: false,
  autoUpdate: true,
  wifiOnly: false,
  providerFeedUrl: "https://starlite.best/api/list/mygbb8/167848",
  providerPreBuffer: 0.5,
  providerPostBuffer: 0.5,
  streamHealthTimeout: 6,
  hubTheme: "dark",
  hubAccent: "sapphire",
  hubDensity: "comfortable"
};

function getSettings() {
  try {
    const raw = localStorage.getItem(SETTINGS_KEY);
    if (!raw) return { ...DEFAULT_SETTINGS };
    return { ...DEFAULT_SETTINGS, ...JSON.parse(raw) };
  } catch {
    return { ...DEFAULT_SETTINGS };
  }
}

function saveSettings(partial) {
  const current = getSettings();
  const updated = { ...current, ...partial };
  try {
    localStorage.setItem(SETTINGS_KEY, JSON.stringify(updated));
  } catch {}
  return updated;
}

function applyTheme(theme, accent, density) {
  const curSettings = getSettings();
  const chosenTheme = theme || curSettings.hubTheme || "dark";
  const chosenAccent = accent || curSettings.hubAccent || "sapphire";
  const chosenDensity = density || curSettings.hubDensity || "comfortable";

  document.documentElement.setAttribute("data-theme", chosenTheme);
  document.documentElement.setAttribute("data-accent", chosenAccent);
  document.documentElement.setAttribute("data-density", chosenDensity);

  try {
    localStorage.setItem("glzhub-theme", chosenTheme);
    localStorage.setItem("glzhub-accent", chosenAccent);
  } catch {}

  const meta = $("#themeColorMeta");
  if (meta) {
    meta.setAttribute("content", chosenTheme === "light" ? "#f8fafc" : (chosenTheme === "midnight" ? "#000000" : "#080d1a"));
  }

  $$("#themeToggle, #themeToggleMobile").forEach((btn) => {
    btn.innerHTML = chosenTheme === "dark" || chosenTheme === "midnight"
      ? `<svg class="icon"><use href="#icon-sun"/></svg>`
      : `<svg class="icon"><use href="#icon-moon"/></svg>`;
    btn.title = chosenTheme === "dark" || chosenTheme === "midnight"
      ? "Switch to light theme"
      : "Switch to dark theme";
  });

  saveSettings({ hubTheme: chosenTheme, hubAccent: chosenAccent, hubDensity: chosenDensity });

  $$(".theme-choice-card").forEach((c) => {
    c.classList.toggle("active", c.dataset.themePick === chosenTheme);
  });
  $$(".accent-pill-btn").forEach((b) => {
    b.classList.toggle("active", b.dataset.accentPick === chosenAccent);
  });
}

function toggleTheme() {
  const current = document.documentElement.getAttribute("data-theme");
  const next = current === "light" ? "dark" : "light";
  applyTheme(next);
}

function updateNavBadges() {
  renderOperatorScope();
  const onlineCount = state.devices.filter(isOnline).length;
  const total = state.devices.length;
  const devBadge = $("#navCountDevices");
  if (devBadge) devBadge.textContent = total > 0 ? `${onlineCount}/${total}` : "0";

  const groupBadge = $("#navCountGroups");
  if (groupBadge) groupBadge.textContent = String(state.groups.length);

  const siteBadge = $("#navCountSites");
  if (siteBadge) siteBadge.textContent = String(state.sites.length);

  const plBadge = $("#navCountPlaylists");
  if (plBadge) plBadge.textContent = String(state.playlists.length);

  const radioBadge = $("#navCountRadio");
  if (radioBadge) radioBadge.textContent = String(state.stations.length);

  const movieBadge = $("#navCountMovies");
  if (movieBadge) movieBadge.textContent = String(state.movies.length);

  const appBadge = $("#navCountApps");
  if (appBadge) appBadge.textContent = String(state.apps.length);

  const liveBadge = $("#navLiveBadge");
  if (liveBadge) {
    const activeEvents = (state.events || []).filter(isEventActive).length;
    liveBadge.textContent = activeEvents > 0 ? `● ${activeEvents} LIVE` : "● LIVE";
    liveBadge.classList.toggle("hidden", activeEvents === 0);
  }

  const fleetText = $("#fleetHealthText");
  if (fleetText) {
    fleetText.textContent = total > 0
      ? `${onlineCount} of ${total} Online · v1.53.3.55`
      : "Fleet Ready · v1.53.3.55";
  }
}

function renderSettings() {
  const s = getSettings();
  if ($("#hubRefreshInterval")) $("#hubRefreshInterval").value = String(s.refreshInterval);

  if ($("#defaultStartDestination")) $("#defaultStartDestination").value = s.startDestination;
  if ($("#defaultThemeMode")) $("#defaultThemeMode").value = s.themeMode;
  if ($("#defaultOsdTimeout")) $("#defaultOsdTimeout").value = String(s.osdTimeout);
  if ($("#defaultCaptionsLanguage")) $("#defaultCaptionsLanguage").value = s.captionsLanguage;
  if ($("#defaultAppLanguage")) $("#defaultAppLanguage").value = s.appLanguage || "en";
  if ($("#defaultUpdateChannel")) $("#defaultUpdateChannel").value = s.updateChannel || "production";
  if ($("#defaultAutoStart")) $("#defaultAutoStart").checked = Boolean(s.autoStart);
  if ($("#defaultResumeLastChannel")) $("#defaultResumeLastChannel").checked = Boolean(s.resumeLastChannel);
  if ($("#defaultKeepAwakeHome")) $("#defaultKeepAwakeHome").checked = Boolean(s.keepAwakeHome);
  if ($("#defaultSportsBarKiosk")) $("#defaultSportsBarKiosk").checked = Boolean(s.sportsBarKiosk);
  if ($("#defaultAutoUpdate")) $("#defaultAutoUpdate").checked = Boolean(s.autoUpdate);
  if ($("#defaultWifiOnly")) $("#defaultWifiOnly").checked = Boolean(s.wifiOnly);

  if ($("#providerFeedUrl")) $("#providerFeedUrl").value = s.providerFeedUrl;
  if ($("#providerPreBuffer")) $("#providerPreBuffer").value = s.providerPreBuffer;
  if ($("#providerPostBuffer")) $("#providerPostBuffer").value = s.providerPostBuffer;
  if ($("#streamHealthTimeout")) $("#streamHealthTimeout").value = s.streamHealthTimeout;

  if ($("#hubDensityMode")) $("#hubDensityMode").value = s.hubDensity;

  $$(".theme-choice-card").forEach((card) => {
    card.classList.toggle("active", card.dataset.themePick === s.hubTheme);
  });
  $$(".accent-pill-btn").forEach((btn) => {
    btn.classList.toggle("active", btn.dataset.accentPick === s.hubAccent);
  });
}

/* ----- Command Palette System ----- */
let selectedCommandIndex = 0;
let currentCommandItems = [];

function openCommandPalette() {
  const dialog = $("#commandPaletteDialog");
  const input = $("#commandSearchInput");
  if (!dialog) return;
  selectedCommandIndex = 0;
  dialog.showModal();
  if (input) {
    input.value = "";
    input.focus();
  }
  renderCommandResults("");
}

function closeCommandPalette() {
  const dialog = $("#commandPaletteDialog");
  if (dialog?.open) dialog.close();
}

function renderCommandResults(query = "") {
  const container = $("#commandResultsList");
  if (!container) return;
  const q = query.trim().toLowerCase();
  const items = [];

  const navViews = [
    { id: "devices", title: "Devices Fleet", sub: "View and manage all active televisions", icon: "screens", category: "Navigation" },
    { id: "settings", title: "Hub Settings", sub: "Fleet templates, Live Events, appearance, health", icon: "settings", category: "Navigation" },
    { id: "studio", title: "Playlists & EPG Studio", sub: "Lineups, Big Source Channel Pool, and XMLTV guides", icon: "studio", category: "Navigation" },
    { id: "epg", title: "EPG Guide", sub: "Inspect, filter, match, and publish XMLTV schedules", icon: "epg", category: "Navigation" },
    { id: "events", title: "Live Event Channels", sub: "Auto-synced temporary live sports channels", icon: "events", category: "Navigation" },
    { id: "movies", title: "Movies", sub: "Manage on-demand movie library and metadata", icon: "play", category: "Navigation" },
    { id: "experience", title: "Home Branding", sub: "Portal branding, Wi-Fi info, quick info cards", icon: "experience", category: "Navigation" },
    { id: "groups", title: "Device Groups", sub: "Group assignments and channel policies", icon: "groups", category: "Navigation" },
    { id: "sites", title: "Locations", sub: "Households, locations, and shared sync profiles", icon: "property", category: "Navigation" },
    { id: "web-viewers", title: "Web Viewers", sub: "Manage tv.glztech.com subscriber logins", icon: "shield", category: "Navigation" },
    { id: "radio", title: "Radio Streams", sub: "Public radio station catalog", icon: "radio", category: "Navigation" },
    { id: "apps", title: "App Library", sub: "Managed Play Store and APK apps", icon: "apps", category: "Navigation" },
    { id: "pair", title: "Pair a TV", sub: "Enroll a new television and choose its initial playlist", icon: "pair", category: "Navigation" }
  ];

  navViews.forEach((v) => {
    if (!q || v.title.toLowerCase().includes(q) || v.sub.toLowerCase().includes(q)) {
      items.push({
        type: "view",
        title: v.title,
        sub: v.sub,
        icon: v.icon,
        category: v.category,
        action: () => { closeCommandPalette(); showView(v.id); }
      });
    }
  });

  const actions = [
    { title: "Toggle Sidebar", sub: "Collapse or expand the left navigation rail (Ctrl+B)", icon: "sidebar", category: "Actions", action: () => { closeCommandPalette(); toggleDesktopRail(); } },
    { title: "Publish EPG for All Playlists", sub: "Rebuild and push fresh guides from Master EPG", icon: "epg", category: "Actions", action: () => { closeCommandPalette(); publishAllPlaylistsEpg(); } },
    { title: "Sync Entire Fleet", sub: "Push latest configurations to all online TVs", icon: "upload", category: "Actions", action: () => { closeCommandPalette(); syncAllDevices(); } },
    { title: "Refresh Dashboard", sub: "Query latest device telemetry and heartbeats", icon: "refresh", category: "Actions", action: () => { closeCommandPalette(); loadDevices(); toast("Fleet refreshed"); } },
    { title: "Toggle Dark / Light Theme", sub: "Switch color scheme", icon: "sun", category: "Actions", action: () => { toggleTheme(); closeCommandPalette(); } },
    { title: "Export Hub Snapshot", sub: "Download JSON snapshot of Hub preferences & inventory", icon: "download", category: "Actions", action: () => { closeCommandPalette(); exportHubBackup(); } }
  ];

  actions.forEach((a) => {
    if (!q || a.title.toLowerCase().includes(q) || a.sub.toLowerCase().includes(q)) {
      items.push({ ...a, type: "action" });
    }
  });

  (state.devices || []).forEach((d) => {
    const text = `${d.name} ${d.guest_name} ${d.room_number || ""} ${d.model || ""}`.toLowerCase();
    if (q && text.includes(q)) {
      const site = state.sites.find((s) => s.id === d.site_id)?.name || "Unassigned";
      items.push({
        type: "device",
        title: d.name || "Untitled Screen",
        sub: `${d.room_number ? `${d.room_number} · ` : ""}${site} (${isOnline(d) ? "Online" : "Offline"})`,
        icon: "screens",
        category: "Televisions",
        badge: isOnline(d) ? "ONLINE" : "OFFLINE",
        action: () => { closeCommandPalette(); openDevice(d.id); }
      });
    }
  });

  (state.playlists || []).forEach((pl) => {
    const text = `${pl.title} ${pl.category || ""}`.toLowerCase();
    if (q && text.includes(q)) {
      items.push({
        type: "playlist",
        title: pl.title,
        sub: `${(pl.playlist_items || []).length} channels · ${pl.category || "TV"}`,
        icon: "studio",
        category: "Playlists",
        action: () => { closeCommandPalette(); showView("studio"); }
      });
    }
  });

  (state.events || []).forEach((ev) => {
    const text = `${ev.title} ${ev.sport_league || ""}`.toLowerCase();
    if (q && text.includes(q)) {
      items.push({
        type: "event",
        title: ev.title,
        sub: `${ev.sport_league} · CH ${ev.channel_number || "30-01"}`,
        icon: "events",
        category: "Live Events",
        badge: isEventActive(ev) ? "LIVE" : "SCHEDULED",
        action: () => { closeCommandPalette(); showView("events"); }
      });
    }
  });

  currentCommandItems = items;
  if (selectedCommandIndex >= items.length) selectedCommandIndex = 0;

  if (items.length === 0) {
    container.innerHTML = `<div style="padding:32px; text-align:center; color:var(--text-muted); font-size:13px;">No results found for "${escapeHtml(query)}"</div>`;
    return;
  }

  let html = "";
  let lastCat = "";
  items.forEach((item, index) => {
    if (item.category !== lastCat) {
      lastCat = item.category;
      html += `<div class="command-group-heading">${escapeHtml(lastCat)}</div>`;
    }
    const isSelected = index === selectedCommandIndex;
    html += `
      <button type="button" class="command-item ${isSelected ? "selected" : ""}" data-idx="${index}">
        <span class="command-item-main">
          <svg class="icon"><use href="#icon-${item.icon}"/></svg>
          <span class="command-item-title">${escapeHtml(item.title)}</span>
          <span class="command-item-sub">${escapeHtml(item.sub)}</span>
        </span>
        ${item.badge ? `<span class="command-item-badge">${escapeHtml(item.badge)}</span>` : ""}
      </button>
    `;
  });

  container.innerHTML = html;
  $$(".command-item").forEach((btn) => {
    btn.addEventListener("click", () => {
      const idx = Number(btn.dataset.idx);
      if (currentCommandItems[idx]) currentCommandItems[idx].action();
    });
  });
}

function exportHubBackup() {
  const settings = getSettings();
  const backup = {
    version: "3.0.0",
    exported_at: new Date().toISOString(),
    settings,
    sites: state.sites,
    groups: state.groups,
    apps: state.apps,
    playlists: (state.playlists || []).map((pl) => ({
      id: pl.id,
      title: pl.title,
      category: pl.category,
      description: pl.description,
      artwork_url: pl.artwork_url,
      epg_url: pl.epg_url,
      is_published: pl.is_published,
      items: pl.playlist_items || []
    })),
    experience: state.experience
  };
  const jsonStr = JSON.stringify(backup, null, 2);
  const blob = new Blob([jsonStr], { type: "application/json" });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  const dateStr = new Date().toISOString().split("T")[0];
  a.download = `glzhub-backup-${dateStr}.json`;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  URL.revokeObjectURL(url);
  showToast("Hub configuration backup exported", "success");
}

function importHubBackup(file) {
  if (!file) return;
  const reader = new FileReader();
  reader.onload = (e) => {
    try {
      const data = JSON.parse(e.target.result);
      if (!data || typeof data !== "object") throw new Error("Invalid backup format");
      if (data.settings) {
        saveSettings(data.settings);
        renderSettings();
      }
      showToast("Hub configuration restored from backup", "success");
    } catch (err) {
      showToast(`Import failed: ${err.message}`, "error");
    }
  };
  reader.readAsText(file);
}

async function pingGateway() {
  const el = $("#pingHealthResult");
  if (el) el.textContent = "Pinging…";
  const start = performance.now();
  try {
    const res = await fetch("/api/health");
    const dur = Math.round(performance.now() - start);
    const data = await res.json().catch(() => ({}));
    if (res.ok && data.ok) {
      if (el) el.textContent = `${dur}ms · Healthy (${data.service})`;
      showToast(`Gateway ping: ${dur}ms (Healthy)`, "success");
    } else {
      if (el) el.textContent = `Error ${res.status}`;
      showToast(`Gateway returned status ${res.status}`, "warning");
    }
  } catch (err) {
    if (el) el.textContent = "Offline / Failed";
    showToast(`Gateway ping failed: ${err.message}`, "error");
  }
}

async function applyDefaultsToFleet() {
  const s = getSettings();
  const count = state.devices.length;
  if (!count) {
    showToast("No televisions connected to apply baseline to.", "warning");
    return;
  }
  if (pilot("administration")) {
    if (!await reviewOperatorAction({ title: "Apply provisioning baseline", summary: `Save baseline settings and queue sync for ${count} devices in this account.`, action: "Apply baseline" })) return;
  } else if (!confirm(`Apply provisioning baseline across all ${count} connected televisions?`)) return;
  showToast(`Applying baseline to ${count} televisions…`, "info");
  let updatedCount = 0;
  for (const device of state.devices) {
    try {
      await api(`/api/v1/admin/devices/${device.id}`, {
        method: "PATCH",
        body: JSON.stringify({
          start_destination: s.startDestination,
          theme_mode: s.themeMode,
          osd_timeout_seconds: Number(s.osdTimeout),
          captions_language: s.captionsLanguage,
          app_language: s.appLanguage || "en",
          update_channel: s.updateChannel || "production",
          auto_start: s.autoStart,
          resume_last_channel: s.resumeLastChannel,
          keep_awake_home: s.keepAwakeHome,
          sports_bar_kiosk_enabled: s.sportsBarKiosk,
          auto_update: s.autoUpdate,
          wifi_only: s.wifiOnly
        })
      });
      updatedCount++;
    } catch (err) {
      console.error(`Failed to update device ${device.id}:`, err);
    }
  }
  await loadDevices();
  showToast(`Baseline saved for ${updatedCount} of ${count} devices · ${count - updatedCount} failed.`, updatedCount === count ? "success" : "warning");
}

async function syncAllDevices() {
  const btn = $("#syncAllScreensButton");
  if (btn) btn.disabled = true;
  try {
    if (!await reviewScope("fleet", "fleet", "Queue full fleet sync", "Queue fleet sync")) return;
    const res = await api("/api/v1/admin/devices/sync-all", { method: "POST" });
    showToast(`Broadcast sync queued for ${res.syncedCount ?? res.queued ?? state.devices.length} screens`, "success");
    await loadDevices();
  } catch (error) {
    showToast(error.message, "error");
  } finally {
    if (btn) btn.disabled = false;
  }
}

applyTheme(localStorage.getItem("glzhub-theme") || "dark", localStorage.getItem("glzhub-accent") || "sapphire");
$$("#themeToggle, #themeToggleMobile").forEach((btn) => btn.addEventListener("click", (event) => {
  event.stopPropagation();
  toggleTheme();
}));

$("#deviceSearchInput")?.addEventListener("input", (event) => {
  deviceSearchQuery = event.target.value;
  renderDevices();
});

$$("#deviceFilterPills .filter-pill").forEach((pill) => {
  pill.addEventListener("click", () => {
    $$("#deviceFilterPills .filter-pill").forEach((p) => p.classList.remove("active"));
    pill.classList.add("active");
    activeDeviceFilter = pill.dataset.filter || "all";
    renderDevices();
  });
});

$("#refreshDashboardButton")?.addEventListener("click", async () => {
  try {
    await loadDevices();
    showToast("Dashboard refreshed", "info");
  } catch (error) {
    showToast(error.message, "error");
  }
});

$("#syncAllScreensButton")?.addEventListener("click", syncAllDevices);

if ("serviceWorker" in navigator) {
  window.addEventListener("load", () => {
    navigator.serviceWorker.register("/sw.js").catch(() => {});
  });
}

$("#authForm").addEventListener("submit", async (event) => {
  event.preventDefault();
  $("#authError").textContent = "";
  try {
    await signIn($("#email").value, $("#password").value);
    showApp();
    await loadDevices();
    loadPlaylists().catch(() => { });
    loadMovies().catch(() => { });
    loadEventChannels().catch(() => { });
  } catch (error) {
    $("#authError").textContent = error.message;
  }
});

$("#pairBoxGroup")?.addEventListener("change", (e) => {
  const grp = (state.groups || []).find((g) => g.id === e.target.value);
  if (grp?.playlist_id && $("#pairPlaylist")) {
    $("#pairPlaylist").value = grp.playlist_id;
  }
});

$$("[data-close-pair]").forEach((btn) => btn.addEventListener("click", closePairDialog));

$("#pairForm").addEventListener("submit", async (event) => {
  event.preventDefault();
  $("#pairError").textContent = "";
  const assignedPlaylistId = $("#pairPlaylist")?.value || null;
  const boxGroupId = $("#pairBoxGroup")?.value || null;
  const selectedGroup = (state.groups || []).find((g) => g.id === boxGroupId);
  if (!assignedPlaylistId && !selectedGroup?.playlist_id) {
    $("#pairError").textContent = "Please choose a TV playlist to load on initial sync.";
    $("#pairPlaylist")?.focus();
    return;
  }
  try {
    await api("/api/v1/enrollment/claim", {
      method: "POST",
      body: JSON.stringify({
        pairingCode: $("#pairingCode").value,
        name: $("#pairDeviceName").value || "New TV",
        guestName: $("#pairGuestName").value || "Viewer",
        siteId: $("#pairSite").value || null,
        assignedPlaylistId,
        boxGroupId
      })
    });
    event.target.reset();
    renderPairPlaylistSelectors();
    closePairDialog();
    await loadDevices();
    showView("devices");
    toast("Television paired & playlist queued for initial sync");
  } catch (error) {
    $("#pairError").textContent = error.message;
  }
});

async function saveDeviceSettings(syncToTv = true) {
  $("#deviceError").textContent = "";
  try {
    const id = $("#deviceId").value;
    await api(`/api/v1/admin/devices/${id}`, {
      method: "PATCH",
      body: JSON.stringify({
        config_version: Number($("#configVersion").value),
        name: $("#deviceName").value,
        guest_name: $("#guestName").value,
        site_id: $("#deviceSite").value || null,
        assigned_playlist_id: $("#deviceAssignedPlaylist").value || null,
        box_group_id: $("#deviceBoxGroup").value || null,
        room_number: $("#roomNumber").value || null,
        arrival_date: $("#arrivalDate").value || null,
        departure_date: $("#departureDate").value || null,
        playlist_url: $("#playlistUrl").value || null,
        epg_url: $("#epgUrl").value || null,
        home_preview_channel_id: $("#homePreviewChannel").value || null,
        weather_location: $("#weatherLocation").value,
        custom_connection_label: $("#customConnectionLabel").value || null,
        custom_isp_name: $("#customIspName").value || null,
        start_destination: $("#startDestination").value,
        theme_mode: $("#themeMode").value,
        osd_timeout_seconds: Number($("#osdTimeoutSeconds").value || 8),
        app_language: $("#appLanguage") ? $("#appLanguage").value : "en",
        captions_enabled: $("#captionsEnabled").checked,
        captions_language: $("#captionsLanguage").value || "en",
        auto_start: $("#autoStart").checked,
        resume_last_channel: $("#resumeLastChannel").checked,
        keep_awake_home: $("#keepAwakeHome").checked,
        sports_bar_kiosk_enabled: $("#sportsBarKioskEnabled").checked,
        update_channel: $("#updateChannel") ? $("#updateChannel").value : "production",
        auto_update: $("#autoUpdate").checked,
        wifi_only: $("#wifiOnly").checked,
        visible_apps: $$("#visibleApps input:checked").map((input) => input.value),
        queue_sync: syncToTv
      })
    });
    showToast(syncToTv ? "Configuration saved & queued for TV sync" : "Configuration saved (TV sync postponed)", "success");
    await loadDevices();
    showView("devices");
  } catch (error) {
    $("#deviceError").textContent = error.message;
    showToast(error.message, "error");
  }
}

$("#deviceForm").addEventListener("submit", (event) => {
  event.preventDefault();
  saveDeviceSettings(true);
});

$("#saveDeviceNoSyncBtn")?.addEventListener("click", (event) => {
  event.preventDefault();
  saveDeviceSettings(false);
});

$("#saveDeviceNoSyncTopBtn")?.addEventListener("click", (event) => {
  event.preventDefault();
  saveDeviceSettings(false);
});

$("#saveDeviceTopBtn")?.addEventListener("click", () => saveDeviceSettings(true));

$("#forceRefreshDevice").addEventListener("click", async () => {
  const id = $("#deviceId").value;
  if (!id) return;
  $("#deviceError").textContent = "";
  try {
    await api(`/api/v1/admin/devices/${id}/force-refresh`, { method: "POST" });
    showToast("Force refresh signal sent to TV", "success");
  } catch (error) {
    $("#deviceError").textContent = error.message;
    showToast(error.message, "error");
  }
});

$("#checkUpdateDevice")?.addEventListener("click", async () => {
  const id = $("#deviceId").value;
  if (!id) return;
  $("#deviceError").textContent = "";
  try {
    const channel = $("#updateChannel") ? $("#updateChannel").value : "production";
    await api(`/api/v1/admin/devices/${id}/check-update`, {
      method: "POST",
      body: JSON.stringify({ updateChannel: channel })
    });
    showToast(`OTA update check (${channel}) queued for TV`, "success");
  } catch (error) {
    $("#deviceError").textContent = error.message;
    showToast(error.message, "error");
  }
});

$("#updateNowDevice")?.addEventListener("click", async () => {
  const id = $("#deviceId").value;
  if (!id) return;
  $("#deviceError").textContent = "";
  try {
    await api(`/api/v1/admin/devices/${id}/update-now`, { method: "POST", body: JSON.stringify({}) });
    showToast("Update queued · the TV installs it and restarts GLZ TV", "success");
  } catch (error) {
    $("#deviceError").textContent = error.message;
    showToast(error.message, "error");
  }
});

$("#updateAllScreensButton")?.addEventListener("click", async () => {
  const btn = $("#updateAllScreensButton");
  if (!confirm("Install the latest GLZ TV on every online Android TV now? Each TV restarts the app, including any that are playing.")) return;
  if (btn) btn.disabled = true;
  try {
    const res = await api("/api/v1/admin/devices/update-all", { method: "POST", body: JSON.stringify({}) });
    showToast(`Update queued for ${res.queued ?? 0} Android TV${res.queued === 1 ? "" : "s"}`, "success");
  } catch (error) {
    showToast(error.message, "error");
  } finally {
    if (btn) btn.disabled = false;
  }
});

$("#backToDevicesBtn")?.addEventListener("click", () => showView("devices"));
$("#cancelDeviceEditorBtn")?.addEventListener("click", () => showView("devices"));

$$(".editor-tab").forEach((tab) => {
  tab.addEventListener("click", () => {
    $$(".editor-tab").forEach((t) => t.classList.remove("active"));
    $$(".tab-pane").forEach((pane) => pane.classList.remove("active"));
    tab.classList.add("active");
    const target = $(`#${tab.dataset.tab}`);
    if (target) target.classList.add("active");
  });
});

function openSite(id = "") {
  const site = state.sites.find((item) => item.id === id);
  $("#siteId").value = site?.id || "";
  $("#siteDialogTitle").textContent = site ? `Edit Location · ${site.name}` : "Add New Location";
  $("#siteName").value = site?.name || "";
  $("#siteAddress").value = site?.address || "";
  $("#siteFlightsEnabled").value = site?.flights_enabled === false ? "false" : "true";
  $("#siteFlightAirport").value = site?.flight_airport || "";
  $("#siteFlightRadius").value = site?.flight_radius_nm ?? 15;
  $("#siteError").textContent = "";

  const deleteBtn = $("#deleteSiteBtn");
  if (deleteBtn) deleteBtn.classList.toggle("hidden", !site);

  const devicesContainer = $("#siteDevicesList");
  if (devicesContainer) {
    devicesContainer.innerHTML = state.devices.map((device) => {
      const isChecked = device.site_id === id;
      const isDevOnline = isOnline(device);
      return `
        <label class="site-device-option" data-search="${escapeHtml([device.name, device.room_number].filter(Boolean).join(' ').toLowerCase())}">
          <input type="checkbox" value="${device.id}" ${isChecked ? "checked" : ""}>
          <span><strong>${escapeHtml(device.name || "Untitled")}</strong> <small>${escapeHtml(device.room_number || "No label")} · <span style="color:${isDevOnline ? "var(--success)" : "var(--text-muted)"};font-weight:700">${isDevOnline ? "ONLINE" : "OFFLINE"}</span></small></span>
        </label>
      `;
    }).join("");
  }

  $("#siteDialog").showModal();
}

$("#siteDeviceSearch")?.addEventListener("input", (e) => {
  const q = e.target.value.trim().toLowerCase();
  $$("#siteDevicesList .site-device-option").forEach((opt) => {
    opt.classList.toggle("hidden", q && !opt.dataset.search.includes(q));
  });
});

$("#selectAllSiteBoxesBtn")?.addEventListener("click", () => {
  $$("#siteDevicesList input[type='checkbox']").forEach((cb) => {
    if (!cb.closest(".site-device-option")?.classList.contains("hidden")) cb.checked = true;
  });
});

$("#clearAllSiteBoxesBtn")?.addEventListener("click", () => {
  $$("#siteDevicesList input[type='checkbox']").forEach((cb) => {
    if (!cb.closest(".site-device-option")?.classList.contains("hidden")) cb.checked = false;
  });
});

$("#deleteSiteBtn")?.addEventListener("click", async () => {
  const id = $("#siteId").value;
  if (!id || !confirm("Delete this location? Assigned screens will be set to Unassigned.")) return;
  try {
    await api(`/api/v1/admin/sites/${id}`, { method: "DELETE" });
    $("#siteDialog").close();
    await loadDevices();
    showToast("Location deleted.", "success");
  } catch (err) {
    $("#siteError").textContent = err.message;
  }
});

["propertyName", "welcomeMessage", "logoUrl", "heroImageUrl"].forEach((id) => {
  $(`#${id}`)?.addEventListener("input", updateBrandingPreview);
});

$("#addServiceTileBtn")?.addEventListener("click", () => {
  const current = getServiceTilesFromUI();
  current.push({ title: "New Info Card", subtitle: "Details & help", actionUrl: "https://" });
  renderServiceTiles(current);
});

$$(".exp-tab").forEach((tab) => {
  tab.addEventListener("click", () => {
    $$(".exp-tab").forEach((t) => t.classList.remove("active"));
    $$(".exp-pane").forEach((pane) => pane.classList.remove("active"));
    tab.classList.add("active");
    const target = $(`#${tab.dataset.tab}`);
    if (target) target.classList.add("active");
  });
});

function openExperienceSimulator() {
  const propName = $("#propertyName").value || "GLZ TV";
  const welcomeMsg = $("#welcomeMessage").value || "Live TV, Movies, Sports & Radio.";
  const logo = $("#logoUrl").value.trim();
  const hero = $("#heroImageUrl").value.trim();
  const wifi = $("#wifiName").value.trim();
  const wifiInfo = $("#wifiInstructions").value.trim();
  const frontDesk = $("#frontDesk").value.trim();
  const checkout = $("#checkoutTime").value.trim();
  const noticeTitle = $("#noticeTitle").value.trim();
  const noticeBody = $("#noticeBody").value.trim();

  $("#simPropertyName").textContent = propName;
  $("#simWelcomeMsg").textContent = welcomeMsg;
  const simLogo = $("#simLogo");
  if (simLogo) {
    if (logo) {
      simLogo.src = logo;
      simLogo.classList.remove("hidden");
    } else {
      simLogo.classList.add("hidden");
    }
  }

  const heroBg = $("#simHeroBg");
  if (heroBg) {
    if (hero) {
      heroBg.style.backgroundImage = `linear-gradient(180deg, rgba(0,0,0,0.2) 0%, rgba(5,10,18,0.95) 100%), url('${hero}')`;
    } else {
      heroBg.style.backgroundImage = "";
    }
  }

  $("#simWifiName").textContent = wifi || "GLZ-Home-5G";
  $("#simWifiInfo").textContent = wifiInfo || "Connected to local network";
  $("#simFrontDesk").textContent = frontDesk || "support@glztech.com";
  $("#simCheckout").textContent = checkout ? `Hours: ${checkout}` : "Hours: Daily 8 AM – 10 PM";

  const noticeCard = $("#simNoticeCard");
  if (noticeCard) {
    if (noticeTitle || noticeBody) {
      noticeCard.style.display = "flex";
      $("#simNoticeTitle").textContent = noticeTitle || "Network Notice";
      $("#simNoticeBody").textContent = noticeBody || "";
    } else {
      noticeCard.style.display = "none";
    }
  }

  $("#experienceSimulatorDialog").showModal();
}

$("#previewExperienceBtn")?.addEventListener("click", openExperienceSimulator);
$("#closeSimDialogBtn")?.addEventListener("click", () => $("#experienceSimulatorDialog").close());
$("#closeSimDialogBtnBottom")?.addEventListener("click", () => $("#experienceSimulatorDialog").close());

async function saveGuestExperience(syncToTvs = true) {
  $("#experienceError").textContent = "";
  if (!state.selectedSiteId) {
    showToast("Please select a location first.", "warning");
    return;
  }
  const siteId = state.selectedSiteId;
  const siteName = state.sites.find((site) => site.id === siteId)?.name || "Selected location";
  try {
    if (syncToTvs && !await reviewScope("administration", "location", `Publish branding · ${siteName}`, "Publish and queue", siteId)) return;
    if (state.selectedSiteId !== siteId) return;
    const result = await api("/api/v1/admin/guest-experience", {
      method: "PATCH",
      body: JSON.stringify({
        site_id: siteId,
        property_name: $("#propertyName").value,
        welcome_message: $("#welcomeMessage").value,
        logo_url: $("#logoUrl").value || null,
        hero_image_url: $("#heroImageUrl").value || null,
        wifi_name: $("#wifiName").value || null,
        wifi_instructions: $("#wifiInstructions").value || null,
        checkout_time: $("#checkoutTime").value || null,
        front_desk: $("#frontDesk").value || null,
        notice_title: $("#noticeTitle").value || null,
        notice_body: $("#noticeBody").value || null,
        services: getServiceTilesFromUI(),
        queue_sync: syncToTvs
      })
    });
    if (state.selectedSiteId === siteId) state.experience = result.profile;
    if (syncToTvs) {
      const count = result.pushedDevices || 0;
      showToast(count > 0 ? `Home branding published & queued on ${count} online TV${count === 1 ? "" : "s"}.` : `Home branding saved (no online TVs currently assigned to this location).`, "success");
    } else {
      showToast("Home branding saved · immediate TV sync postponed", "success");
    }
  } catch (error) {
    $("#experienceError").textContent = error.message;
    showToast(error.message, "error");
  }
}

$("#experienceForm").addEventListener("submit", (event) => {
  event.preventDefault();
  saveGuestExperience(true);
});

$("#saveExperienceTopBtn")?.addEventListener("click", () => saveGuestExperience(true));
$("#saveExperienceDraftTopBtn")?.addEventListener("click", () => saveGuestExperience(false));
$("#saveExperienceDraftBtn")?.addEventListener("click", () => saveGuestExperience(false));

$("#experienceSite").addEventListener("change", async (event) => {
  state.selectedSiteId = event.target.value || null;
  renderOperatorScope();
  $("#experienceError").textContent = "";
  try {
    await loadExperience();
    renderExperience();
  } catch (error) {
    $("#experienceError").textContent = error.message;
    showToast(error.message, "error");
  }
});

$("#addSiteButton").addEventListener("click", () => openSite());
$$("[data-close-site]").forEach((button) =>
  button.addEventListener("click", () => $("#siteDialog").close())
);
$("#siteForm").addEventListener("submit", async (event) => {
  event.preventDefault();
  $("#siteError").textContent = "";
  const id = $("#siteId").value;
  try {
    const result = await api(id ? `/api/v1/admin/sites/${id}` : "/api/v1/admin/sites", {
      method: id ? "PATCH" : "POST",
      body: JSON.stringify({
        name: $("#siteName").value,
        address: $("#siteAddress").value || null,
        flights_enabled: $("#siteFlightsEnabled").value !== "false",
        flight_airport: $("#siteFlightAirport").value.trim().toUpperCase() || null,
        flight_radius_nm: Number($("#siteFlightRadius").value || 15)
      })
    });
    const targetSiteId = id || result.site?.id;
    if (!id) state.selectedSiteId = targetSiteId;

    // Update screen assignments
    const selectedBoxes = new Set($$("#siteDevicesList input:checked").map((input) => input.value));
    const devicesToUpdate = state.devices.filter((device) => {
      const isSelected = selectedBoxes.has(device.id);
      const isCurrentSite = device.site_id === targetSiteId;
      return (isSelected && !isCurrentSite) || (!isSelected && isCurrentSite && id);
    });

    if (devicesToUpdate.length) {
      await Promise.all(devicesToUpdate.map((device) => api(`/api/v1/admin/devices/${device.id}`, {
        method: "PATCH",
        body: JSON.stringify({
          site_id: selectedBoxes.has(device.id) ? targetSiteId : null,
          queue_sync: false
        })
      })));
    }

    $("#siteDialog").close();
    await loadDevices();
    showView("sites");
    showToast(id ? "Location & screen assignments updated." : "Location created.", "success");
  } catch (error) {
    $("#siteError").textContent = error.message;
  }
});

$("#unpairDevice").addEventListener("click", async () => {
  const id = $("#deviceId").value;
  const device = state.devices.find((item) => item.id === id);
  if (!device || !confirm(`Remove pairing for ${device.name}? The TV will need a new pairing code to reconnect.`)) return;
  $("#deviceError").textContent = "";
  try {
    await api(`/api/v1/admin/devices/${id}`, { method: "DELETE" });
    showToast("Device pairing removed", "success");
    await loadDevices();
    showView("devices");
  } catch (error) {
    $("#deviceError").textContent = error.message;
    showToast(error.message, "error");
  }
});

$("#addAppButton").addEventListener("click", () => openApp());
$$("[data-close-app]").forEach((button) => button.addEventListener("click", () => $("#appDialog").close()));
$("#appForm").addEventListener("submit", async (event) => {
  event.preventDefault();
  $("#appError").textContent = "";
  try {
    const id = $("#appId").value;
    await api(id ? `/api/v1/admin/apps/${id}` : "/api/v1/admin/apps", {
      method: id ? "PATCH" : "POST", body: JSON.stringify({
        name: $("#appName").value, package_name: $("#appPackage").value,
        source_type: $("#appSource").value, source_url: $("#appUrl").value || null,
        version_name: $("#appVersion").value || null, sha256: $("#appSha").value || null
      })
    });
    $("#appDialog").close();
    await loadDevices();
    toast(id ? "App entry updated" : "App added to library");
  } catch (error) { $("#appError").textContent = error.message; }
});
$("#deleteApp").addEventListener("click", async () => {
  const id = $("#appId").value;
  const app = state.apps.find((item) => item.id === id);
  if (!app || !confirm(`Delete ${app.name} from the app library? Existing install requests are not affected.`)) return;
  $("#appError").textContent = "";
  try {
    await api(`/api/v1/admin/apps/${id}`, { method: "DELETE" });
    $("#appDialog").close();
    await loadDevices();
    toast("App removed from library");
  } catch (error) { $("#appError").textContent = error.message; }
});
$("#deployButton").addEventListener("click", async () => {
  const deviceId = $("#deviceId").value;
  const appId = $("#deployApp").value;
  if (!deviceId || !appId) return;
  $("#deviceError").textContent = "";
  try {
    const device = state.devices.find((item) => item.id === deviceId);
    const app = state.apps.find((item) => item.id === appId);
    if ((pilot("fleet") || pilot("administration")) && !await reviewOperatorAction({
      title: `Queue install · ${app?.name || "Managed app"}`, summary: `1 device · ${device?.name || "Selected device"}`, action: "Queue install"
    })) return;
    await api(`/api/v1/admin/devices/${deviceId}/commands`, {
      method: "POST", body: JSON.stringify({ appId })
    });
    toast("Install request queued for the TV");
  } catch (error) { $("#deviceError").textContent = error.message; }
});

$("#signOut").addEventListener("click", () => {
  localStorage.removeItem("glzhub_session");
  state.session = null;
  showApp();
});
$("#pairButton").addEventListener("click", () => showView("pair"));
$$("[data-open-pair]").forEach((button) => button.addEventListener("click", () => showView("pair")));
$$("[data-view-button]").forEach((button) => button.addEventListener("click", () => showView(button.dataset.viewButton)));
$$("[data-view-jump]").forEach((button) => button.addEventListener("click", () => showView(button.dataset.viewJump)));
$$("[data-trigger-click]").forEach((button) => button.addEventListener("click", () => $(button.dataset.triggerClick)?.click()));
$$(".nav[data-view]").forEach((button) => button.addEventListener("click", () => showView(button.dataset.view)));

// User Profile & Settings navigation
$("#userChipBtn")?.addEventListener("click", () => showView("settings"));
$("#userChipBtn")?.addEventListener("keydown", (e) => {
  if (e.key === "Enter" || e.key === " ") {
    e.preventDefault();
    showView("settings");
  }
});

// Command Palette Navigation & Search
$("#globalSearchTriggerBtn")?.addEventListener("click", openCommandPalette);
$("#mobileSearchBtn")?.addEventListener("click", openCommandPalette);
$("#closeCommandPaletteBtn")?.addEventListener("click", closeCommandPalette);
$("#commandSearchInput")?.addEventListener("input", (e) => renderCommandResults(e.target.value));

$("#commandSearchInput")?.addEventListener("keydown", (e) => {
  const items = $$(".command-item");
  if (!items.length) return;
  if (e.key === "ArrowDown") {
    e.preventDefault();
    selectedCommandIndex = (selectedCommandIndex + 1) % items.length;
    items.forEach((item, idx) => item.classList.toggle("selected", idx === selectedCommandIndex));
    items[selectedCommandIndex]?.scrollIntoView({ block: "nearest" });
  } else if (e.key === "ArrowUp") {
    e.preventDefault();
    selectedCommandIndex = (selectedCommandIndex - 1 + items.length) % items.length;
    items.forEach((item, idx) => item.classList.toggle("selected", idx === selectedCommandIndex));
    items[selectedCommandIndex]?.scrollIntoView({ block: "nearest" });
  } else if (e.key === "Enter") {
    e.preventDefault();
    if (currentCommandItems[selectedCommandIndex]) {
      currentCommandItems[selectedCommandIndex].action();
    }
  } else if (e.key === "Escape") {
    closeCommandPalette();
  }
});

document.addEventListener("keydown", (e) => {
  if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "k") {
    e.preventDefault();
    const dialog = $("#commandPaletteDialog");
    if (dialog?.open) {
      closeCommandPalette();
    } else {
      openCommandPalette();
    }
  }
});

// Settings Center Event Listeners
$$(".settings-tab").forEach((tab) => {
  tab.addEventListener("click", () => {
    $$(".settings-tab").forEach((t) => t.classList.remove("active"));
    $$(".settings-pane").forEach((p) => p.classList.add("hidden"));
    tab.classList.add("active");
    const target = $(`#${tab.dataset.setTab}`);
    if (target) target.classList.remove("hidden");
  });
});

$$(".theme-choice-card").forEach((card) => {
  card.addEventListener("click", () => {
    const theme = card.dataset.themePick;
    applyTheme(theme);
    showToast(`Theme switched to ${theme === "dark" ? "Dark Luxury" : (theme === "midnight" ? "Midnight OLED" : "Clean Light")}`, "info");
  });
});

$$(".accent-pill-btn").forEach((btn) => {
  btn.addEventListener("click", () => {
    const accent = btn.dataset.accentPick;
    const curTheme = document.documentElement.getAttribute("data-theme") || "dark";
    applyTheme(curTheme, accent);
    showToast(`Accent palette updated to ${accent}`, "info");
  });
});

$("#hubDensityMode")?.addEventListener("change", (e) => {
  const density = e.target.value || "comfortable";
  applyTheme(undefined, undefined, density);
});

$("#hubRefreshInterval")?.addEventListener("change", (e) => {
  const raw = Number(e.target.value);
  const refreshInterval = raw === 0 ? 0 : Math.max(3, Number.isFinite(raw) ? raw : 5);
  saveSettings({ refreshInterval });
  restartPollingIntervals();
});

$("#saveAllSettingsBtn")?.addEventListener("click", () => {
  const rawRefresh = Number($("#hubRefreshInterval")?.value ?? DEFAULT_SETTINGS.refreshInterval);
  const normalizedRefresh = rawRefresh === 0 ? 0 : Math.max(3, Number.isFinite(rawRefresh) ? rawRefresh : 5);
  const updated = {
    refreshInterval: normalizedRefresh,
    startDestination: $("#defaultStartDestination")?.value || DEFAULT_SETTINGS.startDestination,
    themeMode: $("#defaultThemeMode")?.value || DEFAULT_SETTINGS.themeMode,
    osdTimeout: Number($("#defaultOsdTimeout")?.value || 8),
    captionsLanguage: $("#defaultCaptionsLanguage")?.value || "en",
    appLanguage: $("#defaultAppLanguage")?.value || "en",
    updateChannel: $("#defaultUpdateChannel")?.value || "production",
    autoStart: Boolean($("#defaultAutoStart")?.checked),
    resumeLastChannel: Boolean($("#defaultResumeLastChannel")?.checked),
    keepAwakeHome: Boolean($("#defaultKeepAwakeHome")?.checked),
    sportsBarKiosk: Boolean($("#defaultSportsBarKiosk")?.checked),
    autoUpdate: Boolean($("#defaultAutoUpdate")?.checked),
    wifiOnly: Boolean($("#defaultWifiOnly")?.checked),

    providerFeedUrl: $("#providerFeedUrl")?.value || DEFAULT_SETTINGS.providerFeedUrl,
    providerPreBuffer: Number($("#providerPreBuffer")?.value ?? 0.5),
    providerPostBuffer: Number($("#providerPostBuffer")?.value ?? 0.5),
    streamHealthTimeout: Number($("#streamHealthTimeout")?.value || 6),

    hubDensity: $("#hubDensityMode")?.value || "comfortable"
  };
  saveSettings(updated);
  applyTheme(undefined, undefined, updated.hubDensity);
  restartPollingIntervals();
  showToast("All Hub settings saved successfully!", "success");
});

$("#pingHealthBtn")?.addEventListener("click", pingGateway);
$("#applyDefaultsToFleetBtn")?.addEventListener("click", applyDefaultsToFleet);
$("#exportSettingsBackupBtn")?.addEventListener("click", exportHubBackup);
$("#importSettingsBackupBtn")?.addEventListener("click", () => $("#importSettingsFileInput")?.click());
$("#importSettingsFileInput")?.addEventListener("change", (e) => {
  const file = e.target.files?.[0];
  if (file) importHubBackup(file);
});

$("#clearCacheBtn")?.addEventListener("click", () => {
  if (confirm("Reset local storage and restore default preferences?")) {
    localStorage.removeItem(SETTINGS_KEY);
    localStorage.removeItem("glzhub-theme");
    localStorage.removeItem("glzhub-accent");
    location.reload();
  }
});

$("#visibleApps").innerHTML = APP_CATALOG.map(([name, packageName]) => `
  <label class="app-option">
    <input type="checkbox" value="${packageName}">
    <span><strong>${name}</strong><small>${packageName}</small></span>
  </label>
`).join("");

restartPollingIntervals();
await loadPublicConfig();
restoreSession();
showApp();
renderOperatorScope();
if (state.session) {
  loadDevices().catch((err) => {
    console.warn("Session expired or rejected:", err);
    localStorage.removeItem("glzhub_session");
    state.session = null;
    showApp();
  });
  loadPlaylists().catch(() => { });
  loadMovies().catch(() => { });
  loadEventChannels().catch(() => { });
  if (location.pathname === "/pair") {
    showView("pair");
  }
}

async function loadRadioStations() {
  try {
    const { stations } = await api("/api/v1/admin/radio-stations");
    state.stations = stations || [];
    renderRadioStations();
  } catch (error) {
    showToast(error.message);
  }
}

function renderRadioStations() {
  const container = $("#radioList");
  const empty = $("#radioEmpty");
  container.innerHTML = "";
  empty.classList.toggle("hidden", state.stations.length > 0);

  const stations = state.stations.filter((station) => matchesCatalog("radio", station.name, station.station_code, station.genre));
  if (state.stations.length && !stations.length) container.innerHTML = '<p class="operator-empty">No stations match your search.</p>';
  if (stations.length > 0) {
    const card = document.createElement("article");
    card.className = "editor-card";
    card.style.padding = "0";
    card.style.overflow = "hidden";

    card.innerHTML = `
      <div style="padding: 14px 20px; background: var(--panel-header); border-bottom: 1px solid var(--line); display: flex; justify-content: space-between; align-items: center;">
        <div style="display: flex; align-items: center; gap: 10px;">
          <div class="card-glyph-badge" style="width:34px; height:34px;">
            <svg class="icon"><use href="#icon-radio"/></svg>
          </div>
          <div>
            <h4 style="margin: 0; font-size: 14px;">Radio stations (${stations.length} of ${state.stations.length})</h4>
            <small style="color: var(--text-muted); font-size: 11.5px;">Live audio streams broadcasted to GLZ Radio mobile and web engines</small>
          </div>
        </div>
      </div>
      <div style="max-height: 520px; overflow-y: auto;">
        <table class="studio-table">
          <thead>
            <tr>
              <th>Station Name</th>
              <th style="width: 140px;">Station Code</th>
              <th style="width: 130px;">Genre</th>
              <th>Audio Stream URL</th>
              <th style="width: 150px; text-align: right;">Actions</th>
            </tr>
          </thead>
          <tbody>
            ${stations.map((station) => `
              <tr>
                <td style="font-weight: 600; color: var(--text-main);">
                  <div style="display: flex; align-items: center; gap: 10px;">
                    ${station.logo_url ? `<img src="${escapeHtml(station.logo_url)}" style="width: 24px; height: 24px; object-fit: contain; border-radius: 4px;" onerror="this.style.display='none'">` : ''}
                    <span>${escapeHtml(station.name)}${station.is_active === false ? ' <small class="meta-pill">Inactive</small>' : ""}</span>
                  </div>
                </td>
                <td><code style="color: var(--accent); font-weight: 700;">${escapeHtml(station.station_code)}</code></td>
                <td><span class="meta-pill">${escapeHtml(station.genre)}</span></td>
                <td>
                  <a href="${escapeHtml(station.stream_url)}" target="_blank" style="font-family: var(--font-mono); font-size: 11.5px; max-width: 300px; display: inline-block; overflow: hidden; text-overflow: ellipsis; white-space: nowrap;">${escapeHtml(station.stream_url)}</a>
                </td>
                <td style="text-align: right;">
                  <div style="display: flex; gap: 6px; justify-content: flex-end; align-items: center;">
                    <button type="button" class="secondary small-btn preview-radio-stream" data-url="${escapeHtml(station.stream_url)}" data-name="${escapeHtml(station.name)}">Listen</button>
                    <button type="button" class="secondary small-btn edit-radio" data-id="${station.id}">Edit</button>
                    <button type="button" class="danger-button small-btn delete-radio" data-id="${station.id}">Delete</button>
                  </div>
                </td>
              </tr>
            `).join('')}
          </tbody>
        </table>
      </div>
    `;
    container.appendChild(card);
  }

  $$(".preview-radio-stream").forEach((btn) => btn.addEventListener("click", () => previewStream(btn.dataset.url, btn.dataset.name, true)));
  $$(".edit-radio").forEach((btn) => btn.addEventListener("click", () => openRadioDialog(btn.dataset.id)));
  $$(".delete-radio").forEach((btn) => btn.addEventListener("click", () => deleteRadioStation(btn.dataset.id)));
  updateNavBadges();
}

function openRadioDialog(id = null) {
  const dialog = $("#radioDialog");
  const station = state.stations?.find((s) => s.id === id);
  $("#radioId").value = station ? station.id : "";
  $("#radioName").value = station ? station.name : "";
  $("#radioCode").value = station ? station.station_code : "";
  $("#radioGenre").value = station ? station.genre : "";
  $("#radioBitrate").value = station ? station.bitrate : 128;
  $("#radioStreamUrl").value = station ? station.stream_url : "";
  $("#radioLogoUrl").value = station ? station.logo_url || "" : "";
  $("#radioActiveField").classList.toggle("hidden", !pilot("library"));
  $("#radioActive").checked = station?.is_active !== false;
  $("#radioDialogTitle").textContent = station ? "Edit radio station" : "Add radio station";
  $("#radioError").textContent = "";
  dialog.showModal();
}

$("#addRadioStationButton")?.addEventListener("click", () => openRadioDialog());
$("[data-close-radio]")?.addEventListener("click", () => $("#radioDialog").close());

$("#radioForm")?.addEventListener("submit", async (event) => {
  event.preventDefault();
  $("#radioError").textContent = "";
  const id = $("#radioId").value;
  const payload = {
    name: $("#radioName").value,
    stationCode: $("#radioCode").value,
    genre: $("#radioGenre").value,
    bitrate: Number($("#radioBitrate").value),
    streamUrl: $("#radioStreamUrl").value,
    logoUrl: $("#radioLogoUrl").value || null,
    ...(pilot("library") ? { is_active: $("#radioActive").checked } : {})
  };
  try {
    if (!await reviewScope("library", "shared", "Save radio station", "Save station")) return;
    if (id) {
      await api(`/api/v1/admin/radio-stations/${id}`, { method: "PATCH", body: JSON.stringify(payload) });
    } else {
      await api("/api/v1/admin/radio-stations", { method: "POST", body: JSON.stringify(payload) });
    }
    $("#radioDialog").close();
    toast("Radio station saved.");
    await loadRadioStations();
  } catch (error) {
    $("#radioError").textContent = error.message;
  }
});

async function deleteRadioStation(id) {
  if (!pilot("library") && !confirm("Are you sure you want to delete this radio station?")) return;
  try {
    if (!await reviewScope("library", "shared", "Delete radio station", "Delete station")) return;
    await api(`/api/v1/admin/radio-stations/${id}`, { method: "DELETE" });
    toast("Radio station deleted.");
    await loadRadioStations();
  } catch (error) {
    showToast(error.message);
  }
}

async function loadMovies() {
  try {
    const { movies } = await api("/api/v1/admin/movies");
    state.movies = movies || [];
    renderMovies();
  } catch (error) {
    showToast(error.message, "error");
  }
}

function renderMovies() {
  const container = $("#movieList");
  const empty = $("#movieEmpty");
  if (!container || !empty) return;
  empty.classList.toggle("hidden", state.movies.length > 0);
  const movies = state.movies.filter((movie) => matchesCatalog("movies", movie.title, movie.release_year, ...(movie.genres || [])));
  container.innerHTML = movies.map((movie) => `
    <article class="movie-admin-card ${movie.is_active && movie.show_on_home ? "" : "movie-muted"}">
      <div class="movie-admin-poster">
        ${movie.poster_url ? `<img src="${escapeHtml(movie.poster_url)}" alt="" loading="lazy">` : `<div class="movie-poster-placeholder"><svg class="icon-lg"><use href="#icon-play"/></svg></div>`}
        <span class="movie-visibility-badge">${movie.is_active ? (movie.show_on_home ? "On Home" : "Hidden from Home") : "Inactive"}</span>
      </div>
      <div class="movie-admin-copy">
        <h4>${escapeHtml(movie.title)}${youtubeLinkKind(movie.stream_url) ? ` <span class="movie-source-badge">${{ video: "YouTube", live: "YouTube Live", playlist: "YouTube Playlist" }[youtubeLinkKind(movie.stream_url)]}</span>` : ""}</h4>
        <p>${[movie.release_year, movie.runtime_minutes ? `${movie.runtime_minutes} min` : "", ...(movie.genres || []).slice(0, 2)].filter(Boolean).map((value) => escapeHtml(String(value))).join(" · ") || "Movie stream"}</p>
        <small>${escapeHtml(movie.description || "No description yet.")}</small>
        <div class="movie-admin-actions">
          <button class="secondary small-btn preview-movie" data-id="${movie.id}">Preview</button>
          <button class="secondary small-btn toggle-movie-home" data-id="${movie.id}">${movie.show_on_home ? "Take off Home" : "Show on Home"}</button>
          <button class="primary small-btn edit-movie" data-id="${movie.id}">Edit</button>
        </div>
      </div>
    </article>
  `).join("") || (state.movies.length ? '<p class="operator-empty">No movies match your search.</p>' : "");
  $$(".edit-movie").forEach((button) => button.addEventListener("click", () => openMovieDialog(button.dataset.id)));
  $$(".preview-movie").forEach((button) => button.addEventListener("click", () => {
    const movie = state.movies.find((item) => item.id === button.dataset.id);
    if (!movie) return;
    // YouTube titles open on YouTube; they can't play in the stream preview.
    if (youtubeLinkKind(movie.stream_url)) window.open(movie.stream_url, "_blank", "noopener");
    else previewStream(movie.stream_url, movie.title);
  }));
  $$(".toggle-movie-home").forEach((button) => button.addEventListener("click", async () => {
    const movie = state.movies.find((item) => item.id === button.dataset.id);
    if (!movie) return;
    try {
      if (!await reviewScope("library", "fleet", "Change Home movie visibility", "Save visibility")) return;
      await api(`/api/v1/admin/movies/${movie.id}`, { method: "PATCH", body: JSON.stringify({ showOnHome: !movie.show_on_home }) });
      await loadMovies();
      showToast(movie.show_on_home ? "Movie removed from TV Home." : "Movie added to TV Home.", "success");
    } catch (error) { showToast(error.message, "error"); }
  }));
  updateNavBadges();
}

function openMovieDialog(id = null) {
  const movie = state.movies.find((item) => item.id === id);
  $("#movieId").value = movie?.id || "";
  $("#movieExternalId").value = movie?.external_id || "";
  $("#movieTitle").value = movie?.title || "";
  $("#movieStreamUrl").value = movie?.stream_url || "";
  $("#moviePosterUrl").value = movie?.poster_url || "";
  $("#movieBackdropUrl").value = movie?.backdrop_url || "";
  $("#movieReleaseYear").value = movie?.release_year || "";
  $("#movieRuntime").value = movie?.runtime_minutes || "";
  $("#movieGenres").value = (movie?.genres || []).join(", ");
  $("#movieSortOrder").value = movie?.sort_order ?? 0;
  $("#movieDescription").value = movie?.description || "";
  $("#movieActive").checked = movie?.is_active ?? true;
  $("#movieShowOnHome").checked = movie?.show_on_home ?? true;
  $("#movieYouTubeLive").checked = (movie?.genres || []).some((g) => /^live( stream)?$/i.test(g)) || youtubeLinkKind(movie?.stream_url) === "live";
  syncYouTubeRow();
  $("#movieDialogTitle").textContent = movie ? "Edit movie" : "Add movie";
  $("#movieMetadataStatus").textContent = "Searches TMDB for current movie data; every field remains editable.";
  $("#movieMetadataResults").classList.add("hidden");
  state.movieMetadataResults = [];
  $("#movieError").textContent = "";
  $("#deleteMovieButton").classList.toggle("hidden", !movie);
  $("#movieDialog").showModal();
}

$("#addMovieButton")?.addEventListener("click", () => openMovieDialog());

/** "video", "live", "playlist" for a YouTube link, otherwise "". Mirrors the Hub's parser. */
function youtubeLinkKind(raw) {
  let url;
  try { url = new URL(String(raw || "").trim()); } catch { return ""; }
  const host = url.hostname.toLowerCase().replace(/^(www|m|music)\./, "");
  if (!["youtube.com", "youtu.be", "youtube-nocookie.com"].includes(host)) return "";
  const parts = url.pathname.split("/").filter(Boolean);
  if (host === "youtu.be") return parts[0] ? "video" : "";
  if (parts[0] === "live" && parts[1]) return "live";
  if (parts[0] === "playlist" || (parts[0] === "embed" && parts[1] === "videoseries")) return url.searchParams.get("list") ? "playlist" : "";
  if ((parts[0] === "watch" && url.searchParams.get("v")) || ["shorts", "embed", "v"].includes(parts[0])) return "video";
  return "";
}

function syncYouTubeRow() {
  const kind = youtubeLinkKind($("#movieStreamUrl").value);
  $("#movieYouTubeRow")?.classList.toggle("hidden", !kind);
  $("#movieYouTubeLive").disabled = kind === "playlist" || kind === "live";
  if (kind === "live") $("#movieYouTubeLive").checked = true;
  if (kind === "playlist") $("#movieYouTubeLive").checked = false;
  return kind;
}

$("#movieStreamUrl")?.addEventListener("input", () => {
  const kind = syncYouTubeRow();
  // New YouTube link and nothing typed yet: fill the form straight away.
  if (kind && !$("#movieTitle").value.trim()) $("#lookupYouTubeMovie").click();
});

$("#lookupYouTubeMovie")?.addEventListener("click", async () => {
  const link = $("#movieStreamUrl").value.trim();
  const status = $("#movieYouTubeStatus");
  status.textContent = "Looking up on YouTube…";
  try {
    const info = await api(`/api/v1/admin/movies/youtube-lookup?url=${encodeURIComponent(link)}`);
    if (info.title) $("#movieTitle").value = info.title;
    if (info.posterUrl) $("#moviePosterUrl").value = info.posterUrl;
    if (info.backdropUrl) $("#movieBackdropUrl").value = info.backdropUrl;
    if (info.channel && !$("#movieDescription").value.trim()) $("#movieDescription").value = `From ${info.channel} on YouTube.`;
    status.textContent = info.kind === "playlist"
      ? `Playlist: ${info.episodeCount} episodes${info.fullPlaylist ? "" : " (newest 15 without a YouTube API key)"}. Review before saving.`
      : `Filled from YouTube${info.channel ? ` (${info.channel})` : ""}. Review before saving.`;
  } catch (error) { status.textContent = error.message; }
});
$$('[data-close-movie]').forEach((button) => button.addEventListener("click", () => $("#movieDialog").close()));

$("#lookupMovieMetadata")?.addEventListener("click", async () => {
  const title = $("#movieTitle").value.trim();
  if (!title) { $("#movieError").textContent = "Enter a title before searching."; return; }
  const status = $("#movieMetadataStatus");
  status.textContent = "Searching TMDB…";
  try {
    const { results, provider } = await api(`/api/v1/admin/movies/metadata-search?q=${encodeURIComponent(title)}`);
    state.movieMetadataResults = results || [];
    const chooser = $("#movieMetadataResults");
    chooser.innerHTML = state.movieMetadataResults.map((item, index) => `<option value="${index}">${escapeHtml(item.title)}${item.releaseYear ? ` (${item.releaseYear})` : ""} — ${escapeHtml(item.description || "film")}</option>`).join("");
    chooser.classList.toggle("hidden", !state.movieMetadataResults.length);
    const match = state.movieMetadataResults[0];
    if (!match) { status.textContent = "No film match found. You can enter metadata manually."; return; }
    applyMovieMetadata(match, title);
    status.textContent = `Filled from ${provider}. Review before saving.`;
  } catch (error) { status.textContent = error.message; }
});

$("#movieMetadataResults")?.addEventListener("change", (event) => {
  const match = state.movieMetadataResults[Number(event.target.value)];
  if (!match) return;
  applyMovieMetadata(match);
  $("#movieMetadataStatus").textContent = "Selected TMDB match applied. Review before saving.";
});

function applyMovieMetadata(match, fallbackTitle = "") {
  $("#movieExternalId").value = match.externalId || "";
  $("#movieTitle").value = match.title || fallbackTitle || $("#movieTitle").value;
  $("#movieDescription").value = match.description || $("#movieDescription").value;
  $("#movieReleaseYear").value = match.releaseYear || "";
  $("#movieRuntime").value = match.runtimeMinutes || "";
  $("#moviePosterUrl").value = match.posterUrl || $("#moviePosterUrl").value;
  $("#movieBackdropUrl").value = match.backdropUrl || $("#movieBackdropUrl").value;
  if (match.genres?.length) $("#movieGenres").value = match.genres.join(", ");
}

$("#movieForm")?.addEventListener("submit", async (event) => {
  event.preventDefault();
  const id = $("#movieId").value;
  const numberOrNull = (selector) => $(selector).value ? Number($(selector).value) : null;
  const payload = {
    title: $("#movieTitle").value,
    streamUrl: $("#movieStreamUrl").value,
    posterUrl: $("#moviePosterUrl").value || null,
    backdropUrl: $("#movieBackdropUrl").value || null,
    description: $("#movieDescription").value || null,
    externalId: $("#movieExternalId").value || null,
    releaseYear: numberOrNull("#movieReleaseYear"),
    runtimeMinutes: numberOrNull("#movieRuntime"),
    sortOrder: Number($("#movieSortOrder").value || 0),
    genres: (() => {
      // "Live" genre marks a YouTube live stream (no seeking, LIVE badge in the apps).
      const list = $("#movieGenres").value.split(",").map((value) => value.trim()).filter((g) => g && !/^live( stream)?$/i.test(g));
      if (youtubeLinkKind($("#movieStreamUrl").value) && $("#movieYouTubeLive").checked) list.push("Live");
      return list;
    })(),
    isActive: $("#movieActive").checked,
    showOnHome: $("#movieShowOnHome").checked
  };
  try {
    if (!await reviewScope("library", "fleet", "Save movie", "Save movie")) return;
    await api(id ? `/api/v1/admin/movies/${id}` : "/api/v1/admin/movies", { method: id ? "PATCH" : "POST", body: JSON.stringify(payload) });
    $("#movieDialog").close();
    await loadMovies();
    showToast("Movie saved. Device catalog versions updated.", "success");
  } catch (error) { $("#movieError").textContent = error.message; }
});

$("#deleteMovieButton")?.addEventListener("click", async () => {
  const id = $("#movieId").value;
  if (!id || (!pilot("library") && !confirm("Delete this movie from GLZ Hub?"))) return;
  try {
    if (!await reviewScope("library", "fleet", "Delete movie", "Delete movie")) return;
    await api(`/api/v1/admin/movies/${id}`, { method: "DELETE" });
    $("#movieDialog").close();
    await loadMovies();
    showToast("Movie deleted.", "success");
  } catch (error) { $("#movieError").textContent = error.message; }
});

async function loadPlaylists() {
  try {
    const { playlists } = await api("/api/v1/admin/playlists");
    state.playlists = playlists || [];
    renderPlaylists();
    renderPairPlaylistSelectors();
  } catch (error) {
    showToast(error.message);
  }
}

function parseChannelNumberSortKey(raw) {
  const str = String(raw ?? "").trim();
  if (!str) return null;
  const match = str.match(/^(\d+)(?:\s*[-._:]\s*(\d+))?/);
  if (!match) return null;
  const major = parseInt(match[1], 10);
  const minor = match[2] !== undefined ? parseInt(match[2], 10) : -1;
  return [major, minor];
}

function comparePlaylistItemsByChannelNumber(a, b) {
  const metaA = a?.metadata || {};
  const metaB = b?.metadata || {};
  const keyA = parseChannelNumberSortKey(metaA.tvg_chno ?? metaA.tvgChno);
  const keyB = parseChannelNumberSortKey(metaB.tvg_chno ?? metaB.tvgChno);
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

function sortPlaylistItemsByChannelNumber(items) {
  return [...(items || [])].sort(comparePlaylistItemsByChannelNumber);
}

async function sortAndPersistPlaylistByChannelNumber(playlistId, { silent = false } = {}) {
  const playlist = state.playlists.find((entry) => entry.id === playlistId);
  if (!playlist || !Array.isArray(playlist.playlist_items) || playlist.playlist_items.length <= 1) return false;
  const currentByPos = [...playlist.playlist_items].sort((a, b) => Number(a.position || 0) - Number(b.position || 0));
  const sorted = sortPlaylistItemsByChannelNumber(playlist.playlist_items);
  const orderChanged = sorted.some((item, idx) =>
    currentByPos[idx]?.id !== item.id || Number(item.position || 0) !== idx + 1
  );
  if (!orderChanged) {
    if (!silent) toast("Already sorted by channel number.");
    return false;
  }
  await api(`/api/v1/admin/playlists/${playlist.id}/reorder`, {
    method: "PATCH",
    body: JSON.stringify({ itemIds: sorted.map((item) => item.id) })
  });
  sorted.forEach((item, idx) => { item.position = idx + 1; });
  playlist.playlist_items = sorted;
  renderPlaylists();
  if (!silent) toast("Playlist sorted by channel number.");
  return true;
}

function getPlaylistUsageSummary(playlistId) {
  const parts = [];
  const tvCount = (state.devices || []).filter((d) => d.assigned_playlist_id === playlistId).length;
  const groupCount = (state.boxGroups || []).filter((g) => g.playlist_id === playlistId).length;
  const viewerCount = (state.webViewers || []).filter((v) => v.playlist_id === playlistId).length;
  if (tvCount > 0) parts.push(`${tvCount} TV${tvCount === 1 ? "" : "s"}`);
  if (groupCount > 0) parts.push(`${groupCount} group${groupCount === 1 ? "" : "s"}`);
  if (viewerCount > 0) parts.push(`${viewerCount} web`);
  return parts.join(" • ");
}

async function syncSinglePlaylistEpg(playlistId, { onStatus = null, reloadTimeline = false } = {}) {
  const playlist = state.playlists.find((p) => p.id === playlistId);
  const items = playlist?.playlist_items || [];
  if (!playlist || !items.length) {
    const msg = "Add channels to this playlist first before syncing EPG.";
    showToast(msg, "error");
    if (onStatus) onStatus(msg, true);
    return null;
  }
  showToast(`Syncing EPG for ${playlist.title}…`, "info");
  if (onStatus) onStatus(`Streaming & matching Master + Big EPG sources for ${playlist.title}…`, false);
  try {
    if (typeof DecompressionStream !== "undefined") {
      const [poolRes, guideRes] = await Promise.all([
        api("/api/v1/admin/channel-pool/sources").catch(() => ({ sources: [] })),
        api(`/api/v1/admin/playlists/${playlistId}/guide`).catch(() => ({ guide: null }))
      ]);
      const urlSet = new Set();
      const addUrls = (list) => {
        for (const u of list || []) {
          const t = String(u || "").trim();
          if (/^https:\/\//i.test(t) && !t.includes("/api/v1/guides/")) urlSet.add(t);
        }
      };
      addUrls([GLZ_MASTER_EPG_URL]);
      if (guideRes?.guide?.source_url) addUrls(String(guideRes.guide.source_url).split(/[\r\n]+/));
      for (const src of poolRes?.sources || []) {
        if (src.enabled !== false) addUrls(src.epgUrls);
      }
      addUrls(DEFAULT_SMART_EPG_URLS.split(/[\r\n]+/));
      const epgUrls = [...urlSet].slice(0, 6);

      const filtered = await clientStreamFilterEpgUrls(items, epgUrls, onStatus ? (txt) => onStatus(txt, false) : null);
      if (!filtered.programmeCount) {
        throw new Error(`Matched 0 current programmes (${filtered.failedSources.join("; ") || "check EPG sources"}) — existing guide preserved.`);
      }
      if (filtered.autoMatchedItems.size > 0) {
        const entries = [...filtered.autoMatchedItems.entries()];
        for (let i = 0; i < entries.length; i += 10) {
          await Promise.all(entries.slice(i, i + 10).map(([itemId, matchedId]) => {
            const item = items.find((x) => x.id === itemId);
            if (!item) return Promise.resolve();
            return api(`/api/v1/admin/playlists/${playlistId}/items/${itemId}`, {
              method: "PATCH",
              body: JSON.stringify({ metadata: { ...(item.metadata || {}), tvg_id: matchedId } })
            }).catch(() => {});
          }));
        }
      }
      await api(`/api/v1/admin/playlists/${playlistId}/guide`, {
        method: "PUT",
        body: JSON.stringify({
          name: `${playlist.title || "GLZ TV"} Guide`,
          sourceUrl: epgUrls.join("\n"),
          xml: filtered.xml
        })
      });
      await api(`/api/v1/admin/playlists/${playlistId}/push`, { method: "POST" }).catch(() => {});
      const autoNote = filtered.autoMatchedItems.size > 0 ? ` · auto-matched ${filtered.autoMatchedItems.size} tvg-id${filtered.autoMatchedItems.size === 1 ? "" : "s"}` : "";
      const normNote = filtered.rewrittenCount > 0 ? ` · ${filtered.rewrittenCount} normalized` : "";
      const summary = `EPG synced: ${filtered.matchedItemCount}/${filtered.totalItems} channels · ${filtered.programmeCount} programmes${normNote}${autoNote}.`;
      showToast(summary, "success");
      await loadPlaylists();
      if (reloadTimeline && epgState.playlistId === playlistId) {
        epgState.sourceUrl = epgUrls.join("\n");
        if ($("#epgFetchUrl")) $("#epgFetchUrl").value = epgState.sourceUrl;
        setEpgDocument(parseXmlTv(filtered.xml), summary);
      }
      return filtered;
    }

    const res = await api(`/api/v1/admin/playlists/${playlistId}/sync-pool-epg`, { method: "POST", body: JSON.stringify({}) });
    const autoNote = res.autoMatchedTvgIds > 0 ? ` · auto-matched ${res.autoMatchedTvgIds} tvg-id${res.autoMatchedTvgIds === 1 ? "" : "s"}` : "";
    const summary = `EPG synced: ${res.channelCount} channels · ${res.programmeCount} programmes${autoNote}.`;
    showToast(summary, "success");
    await loadPlaylists();
    if (reloadTimeline && epgState.playlistId === playlistId) await loadManagedEpg(playlistId);
    return res;
  } catch (error) {
    const errMsg = error.message || "Failed to sync EPG from Master/Big Sources.";
    showToast(errMsg, "error");
    if (onStatus) onStatus(errMsg, true);
    return null;
  }
}

async function showEpgPublishReport(results) {
  const report = epgPublishReport(results);
  showToast(report.summary, report.ok ? "success" : "error");
  if (report.lines.length) {
    await reviewOperatorAction({
      title: "Guide publish results", summary: report.summary, targets: report.lines, action: "Done", resultOnly: true
    });
  }
}

async function publishAllPlaylistsEpg() {
  if (!state.playlists.length) await loadPlaylists().catch(() => {});
  const reviewed = guidePilot();
  const targets = (state.playlists || []).filter((p) => (!reviewed || p.target_app !== "radio") &&
    Array.isArray(p.playlist_items) && p.playlist_items.length > 0);
  if (!targets.length) {
    showToast("No playlists with channels found to publish EPG.", "error");
    return;
  }
  const btn = $("#studioPublishAllEpgBtn");
  if (btn) btn.disabled = true;
  try {
    if (reviewed) {
      if (!await reviewOperatorAction({
        title: "Rebuild and publish guides", summary: `${targets.length} playlists · Device pushes are reviewed separately.`,
        targets: targets.map((playlist) => playlist.title), action: "Publish guides"
      })) return;
      const results = [];
      for (const [index, playlist] of targets.entries()) {
        showToast(`Publishing ${index + 1} of ${targets.length} · ${playlist.title}`, "info");
        try {
          const res = await api(`/api/v1/admin/playlists/${playlist.id}/sync-pool-epg`, { method: "POST", body: "{}" });
          results.push({ title: playlist.title, matched: res.matchedItemCount, total: res.totalItems, failedSources: res.failedSources });
        } catch (error) {
          results.push({ title: playlist.title, error: error.message });
        }
      }
      await loadPlaylists();
      await showEpgPublishReport(results);
      return;
    }
    showToast(`Publishing EPG across ${targets.length} playlist${targets.length === 1 ? "" : "s"}…`, "info");
    if (typeof DecompressionStream !== "undefined") {
      const poolRes = await api("/api/v1/admin/channel-pool/sources").catch(() => ({ sources: [] }));
      const baseUrls = [GLZ_MASTER_EPG_URL];
      for (const src of poolRes?.sources || []) {
        if (src.enabled !== false && Array.isArray(src.epgUrls)) {
          for (const u of src.epgUrls) {
            const t = String(u || "").trim();
            if (/^https:\/\//i.test(t) && !t.includes("/api/v1/guides/") && !baseUrls.includes(t)) baseUrls.push(t);
          }
        }
      }
      for (const u of DEFAULT_SMART_EPG_URLS.split(/[\r\n]+/)) {
        const t = u.trim();
        if (/^https:\/\//i.test(t) && !baseUrls.includes(t)) baseUrls.push(t);
      }
      const results = [];
      for (let i = 0; i < targets.length; i++) {
        const pl = targets[i];
        const items = pl.playlist_items || [];
        showToast(`Publishing EPG (${i + 1}/${targets.length}): ${pl.title}…`, "info");
        try {
          const guideRes = await api(`/api/v1/admin/playlists/${pl.id}/guide`).catch(() => ({ guide: null }));
          const urlSet = new Set(baseUrls);
          if (guideRes?.guide?.source_url) {
            for (const u of String(guideRes.guide.source_url).split(/[\r\n]+/)) {
              const t = u.trim();
              if (/^https:\/\//i.test(t) && !t.includes("/api/v1/guides/")) urlSet.add(t);
            }
          }
          const epgUrls = [...urlSet].slice(0, 6);
          const filtered = await clientStreamFilterEpgUrls(items, epgUrls);
          if (!filtered.programmeCount) {
            results.push({ title: pl.title, error: "No current listings matched its channels.", failedSources: filtered.failedSources });
            continue;
          }
          let unsavedMatches = 0;
          if (filtered.autoMatchedItems.size > 0) {
            const entries = [...filtered.autoMatchedItems.entries()];
            for (let j = 0; j < entries.length; j += 10) {
              await Promise.all(entries.slice(j, j + 10).map(([itemId, matchedId]) => {
                const item = items.find((x) => x.id === itemId);
                if (!item) return Promise.resolve();
                return api(`/api/v1/admin/playlists/${pl.id}/items/${itemId}`, {
                  method: "PATCH",
                  body: JSON.stringify({ metadata: { ...(item.metadata || {}), tvg_id: matchedId } })
                }).catch(() => { unsavedMatches++; });
              }));
            }
          }
          await api(`/api/v1/admin/playlists/${pl.id}/guide`, {
            method: "PUT",
            body: JSON.stringify({
              name: `${pl.title || "GLZ TV"} Guide`,
              sourceUrl: epgUrls.join("\n"),
              xml: filtered.xml
            })
          });
          const pushError = await api(`/api/v1/admin/playlists/${pl.id}/push`, { method: "POST" })
            .then(() => "", (err) => err?.message || "The refresh request failed.");
          results.push({
            title: pl.title, total: filtered.totalItems, matched: filtered.totalItems - filtered.unmatchedTitles.length,
            unmatched: filtered.unmatchedTitles, failedSources: filtered.failedSources, unsavedMatches, pushError
          });
        } catch (plErr) {
          console.error("Failed publishing EPG for playlist", pl.title, plErr);
          results.push({ title: pl.title, error: plErr?.message || "Unknown error." });
        }
      }
      await loadPlaylists();
      if (epgState.playlistId && !$("#studioEpgPanel")?.classList.contains("hidden")) {
        await loadManagedEpg(epgState.playlistId);
      }
      await showEpgPublishReport(results);
      return;
    }

    const res = await api("/api/v1/admin/epg/publish-all", { method: "POST", body: JSON.stringify({}) });
    await loadPlaylists();
    await showEpgPublishReport((res.results || []).map((r) => ({
      title: r.title, error: r.ok ? "" : r.error || "Unknown error.", matched: r.matchedItemCount, total: r.totalItems
    })));
  } catch (error) {
    showToast(error.message || "Failed to publish EPG for all playlists.", "error");
  } finally {
    if (btn) btn.disabled = false;
  }
}

$("#studioPublishAllEpgBtn")?.addEventListener("click", () => publishAllPlaylistsEpg());

function resolvePlaylistPolicyClient(pl) {
  const raw = String(pl?.numbering_policy || "").trim().toLowerCase();
  if (raw === "regional" || raw === "curated" || raw === "manual") return raw;
  const name = String(pl?.title || "")
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .trim()
    .toLowerCase()
    .replace(/\.m3u8?$/, "")
    .replace(/[^a-z0-9]+/g, " ")
    .trim();
  if (["main", "main playlist", "main list", "glz main", "glz main list", "glz main playlist", "glz tv main", "glz tv main playlist", "glz tv main list"].includes(name)) {
    return "curated";
  }
  return "regional";
}

function playlistPolicyLabel(policy) {
  if (policy === "curated") return "Curated (Protected)";
  if (policy === "manual") return "Manual Only";
  return "Regional Auto";
}

function renderPlaylists() {
  const container = $("#playlistList");
  const sidebar = $("#studioSidebar");
  const workspace = $("#studioWorkspace");
  const countBadge = $("#studioPlaylistCount");
  const selector = $("#studioPlaylistSelector");
  const empty = $("#studioEmpty");
  const pageScroll = { x: window.scrollX, y: window.scrollY };
  const tableScroll = new Map($$(".studio-playlist-card[data-playlist-id]").map((card) => {
    const wrap = card.querySelector(".studio-table-wrap");
    return [card.dataset.playlistId, { top: wrap?.scrollTop || 0, left: wrap?.scrollLeft || 0 }];
  }));
  const filterValues = new Map($$(".studio-playlist-card[data-playlist-id]").map((card) => [
    card.dataset.playlistId,
    {
      q: card.querySelector(".playlist-filter")?.value || "",
      group: card.querySelector(".playlist-group-filter")?.value || "",
      vis: card.querySelector(".playlist-vis-filter")?.value || ""
    }
  ]));
  container.innerHTML = "";
  empty.classList.toggle("hidden", state.playlists.length > 0);
  if (countBadge) countBadge.textContent = String(state.playlists.length);
  if ($("#studioTabLineupsCount")) $("#studioTabLineupsCount").textContent = String(state.playlists.length);
  if (typeof renderBigPoolTargetChips === "function") renderBigPoolTargetChips();

  if (!state.playlists.length) {
    if (sidebar) sidebar.classList.add("hidden");
    if (workspace) workspace.classList.add("no-sidebar");
    if (selector) selector.innerHTML = "";
    updateNavBadges();
    return;
  }

  if (!state.playlists.some((pl) => pl.id === state.selectedStudioPlaylistId)) {
    state.selectedStudioPlaylistId = state.playlists[0].id;
  }

  if (sidebar) sidebar.classList.remove("hidden");
  if (workspace) workspace.classList.remove("no-sidebar");
  if (selector) {
    selector.innerHTML = state.playlists.map((pl) => {
      const count = Array.isArray(pl.playlist_items) ? pl.playlist_items.length : 0;
      const isActive = state.selectedStudioPlaylistId === pl.id;
      const usage = getPlaylistUsageSummary(pl.id);
      return `
        <button type="button" class="studio-playlist-tab${isActive ? " is-active" : ""}" data-select-playlist="${escapeHtml(pl.id)}" aria-pressed="${isActive}">
          <div class="studio-playlist-tab-top">
            <span class="studio-playlist-tab-title" title="${escapeHtml(pl.title)}">${escapeHtml(pl.title)}</span>
            <span class="studio-badge ${usage ? "published" : ""}">${usage ? "In Use" : "Unassigned"}</span>
          </div>
          <div class="studio-playlist-tab-meta">
            <span><strong>${count}</strong> ch</span>
            ${usage ? `<span>• ${escapeHtml(usage)}</span>` : ""}
          </div>
        </button>
      `;
    }).join("");

    selector.querySelectorAll("[data-select-playlist]").forEach((btn) => {
      btn.addEventListener("click", () => {
        state.selectedStudioPlaylistId = btn.dataset.selectPlaylist;
        const wasFocused = document.activeElement === btn;
        renderPlaylists();
        if (wasFocused) selector.querySelector("[aria-pressed='true']")?.focus();
      });
    });
  }

  const pl = state.playlists.find((entry) => entry.id === state.selectedStudioPlaylistId) || state.playlists[0];
  const card = document.createElement("article");
  card.className = "studio-playlist-card";
  card.dataset.playlistId = pl.id;
  const items = sortPlaylistItemsByChannelNumber(pl.playlist_items);
  const usage = getPlaylistUsageSummary(pl.id);
  const policy = resolvePlaylistPolicyClient(pl);
  const epgMappedCount = items.filter((i) => String(i.metadata?.tvg_id || "").trim()).length;
  const groups = [...new Set(items.map((i) => String(i.metadata?.group || "").trim()).filter(Boolean))].sort((a, b) => a.localeCompare(b));

  card.innerHTML = `
    <div class="studio-card-head">
      <div style="display: flex; align-items: center; gap: 14px; min-width: 0;">
        <div class="card-glyph-badge"><svg class="icon"><use href="#icon-studio"/></svg></div>
        <div style="min-width: 0;">
          <div style="display: flex; align-items: center; gap: 8px; flex-wrap: wrap;">
            <h4 style="margin: 0; font-size: 16px; font-weight: 700; color: var(--text-main);">${escapeHtml(pl.title)}</h4>
            <span class="playlist-policy-badge ${policy === "curated" ? "is-curated" : policy === "regional" ? "is-regional" : ""}">${escapeHtml(playlistPolicyLabel(policy))}</span>
            <span class="status-pill ${usage ? "online" : "offline"}">${usage ? escapeHtml(usage) : "Unassigned"}</span>
          </div>
          <small style="color: var(--text-muted); margin-top: 4px; display: block;">${escapeHtml(pl.description || "No description")} • <strong>${items.length} channels</strong> • ${epgMappedCount}/${items.length} EPG IDs${pl.epg_url ? " • Guide live" : ""}</small>
        </div>
      </div>
      <div class="studio-card-actions">
        <details class="studio-actions-menu studio-menu-primary">
          <summary>+ Add ▾</summary>
          <div class="studio-actions-dropdown">
            <button type="button" class="add-channel-item" data-id="${pl.id}">Add Channel Manually</button>
            <button type="button" class="add-from-playlist" data-id="${pl.id}">Add from Another Playlist…</button>
            <button type="button" class="add-from-pool" data-id="${pl.id}">Add from Channel Pool…</button>
            <div class="studio-menu-divider"></div>
            <button type="button" class="import-playlist" data-id="${pl.id}">Import M3U File…</button>
          </div>
        </details>
        <details class="studio-actions-menu">
          <summary>EPG ▾</summary>
          <div class="studio-actions-dropdown">
            <button type="button" class="sync-pool-epg" data-id="${pl.id}">${guidePilot() ? "Review Master guide preview" : "Sync EPG Now (Master + Pool)"}</button>
            <button type="button" class="edit-guide" data-id="${pl.id}">Open in EPG Guide Tab</button>
            <div class="studio-menu-divider"></div>
            <button type="button" class="publish-all-epg">Publish EPG for All Playlists</button>
          </div>
        </details>
        <button type="button" class="secondary push-playlist" data-id="${pl.id}">${guidePilot() ? "Review device push" : "Push to Fleet"}</button>
        <details class="studio-actions-menu">
          <summary>More ▾</summary>
          <div class="studio-actions-dropdown">
            <button type="button" class="edit-playlist" data-id="${pl.id}">Playlist Settings</button>
            <button type="button" class="bulk-number-playlist" data-id="${pl.id}">Automatic Numbering (Preview)…</button>
            <button type="button" class="sort-playlist-chno" data-id="${pl.id}">Sort Channels by CH #</button>
            <button type="button" class="duplicate-playlist" data-id="${pl.id}">Duplicate Playlist</button>
            <div class="studio-menu-divider"></div>
            <button type="button" class="live-export-playlist" data-id="${pl.id}">Live M3U URL</button>
            <button type="button" class="export-playlist" data-id="${pl.id}">Download M3U</button>
            <div class="studio-menu-divider"></div>
            <button type="button" class="studio-menu-danger delete-playlist" data-id="${pl.id}">Delete Playlist</button>
          </div>
        </details>
      </div>
    </div>
    <div class="studio-toolbar">
      <input class="playlist-filter" type="search" placeholder="Search channels, CH #, callsign, group, EPG ID, or URL…" autocomplete="off">
      <select class="playlist-group-filter" aria-label="Filter by group">
        <option value="">All Groups (${groups.length})</option>
        ${groups.map((g) => `<option value="${escapeHtml(g.toLowerCase())}">${escapeHtml(g)}</option>`).join("")}
      </select>
      <select class="playlist-vis-filter" aria-label="Filter by visibility">
        <option value="">All Status</option>
        <option value="visible">Visible</option>
        <option value="hidden">Hidden</option>
      </select>
      <span class="studio-toolbar-count" data-total="${items.length}">Showing ${items.length} of ${items.length}</span>
    </div>
    <div>
      ${items.length === 0 ? `
        <div style="padding: 36px 24px; text-align: center; color: var(--text-muted); font-size: 13px;">
          <p style="margin:0 0 14px;">No channels in this lineup yet.</p>
          <div style="display:flex; gap:8px; justify-content:center; flex-wrap:wrap;">
            <button type="button" class="primary add-from-pool" data-id="${pl.id}">Pick from Channel Pool</button>
            <button type="button" class="secondary import-playlist" data-id="${pl.id}">Import M3U File</button>
            <button type="button" class="secondary add-channel-item" data-id="${pl.id}">+ Add Channel Manually</button>
          </div>
        </div>
      ` : `
        <div class="studio-table-wrap">
          <table class="studio-table">
            <thead>
              <tr>
                <th>CH #</th>
                <th>Channel</th>
                <th class="col-callsign-desktop" style="width:104px;">Callsign</th>
                <th style="width:136px;">Group</th>
                <th style="width:176px;">EPG ID</th>
                <th style="width:88px;">Status</th>
                <th style="width:112px;">Actions</th>
              </tr>
            </thead>
            <tbody>
              ${items.map((item) => {
                const meta = item.metadata || {};
                const groupVal = String(meta.group || "").trim();
                const tvgIdVal = String(meta.tvg_id || "").trim();
                const channelNumber = String(meta.tvg_chno ?? meta.tvgChno ?? "");
                const searchable = [item.title, item.media_url, groupVal, tvgIdVal, channelNumber, meta.callsign].filter(Boolean).join(" ").toLowerCase();
                return `<tr class="studio-channel-row" draggable="true" data-playlist-id="${pl.id}" data-item-id="${item.id}" data-search="${escapeHtml(searchable).replace(/"/g, "&quot;")}" data-group="${escapeHtml(groupVal.toLowerCase())}" data-vis="${meta.hidden === true ? "hidden" : "visible"}">
                  <td><input class="studio-inline-field inline-channel-number" data-playlist-id="${pl.id}" data-item-id="${item.id}" size="${Math.max(4, channelNumber.length)}" value="${escapeHtml(channelNumber).replace(/"/g, "&quot;")}" aria-label="Channel number" placeholder="—" maxlength="20"></td>
                  <td><div class="studio-channel-title">${meta.tvg_logo ? `<img class="channel-logo-thumb" src="${escapeHtml(meta.tvg_logo)}" alt="">` : `<span class="channel-logo-thumb" style="display:inline-grid;place-items:center;"><svg class="icon" style="width:14px;height:14px;color:var(--text-muted);"><use href="#icon-screens"/></svg></span>`}<input class="studio-inline-field inline-channel-name" data-playlist-id="${pl.id}" data-item-id="${item.id}" value="${escapeHtml(item.title)}" aria-label="Channel name" maxlength="120"></div></td>
                  <td class="col-callsign-desktop"><input class="studio-inline-field inline-channel-callsign" data-playlist-id="${pl.id}" data-item-id="${item.id}" value="${escapeHtml(meta.callsign || "")}" aria-label="EPG Callsign" placeholder="Auto" maxlength="32"></td>
                  <td><input class="studio-inline-field inline-channel-group" data-playlist-id="${pl.id}" data-item-id="${item.id}" value="${escapeHtml(groupVal)}" aria-label="Channel group" placeholder="—" maxlength="100"></td>
                  <td><div class="epg-id-cell"><span class="epg-dot ${tvgIdVal ? "epg-dot-ok" : "epg-dot-missing"}" title="${tvgIdVal ? "EPG ID mapped" : "No EPG ID mapped"}"></span><input class="studio-inline-field inline-channel-epg" data-playlist-id="${pl.id}" data-item-id="${item.id}" value="${escapeHtml(tvgIdVal)}" aria-label="EPG ID" placeholder="—" maxlength="120"></div></td>
                  <td><button type="button" class="status-pill ${meta.hidden ? "offline" : "online"} channel-visibility" data-playlist-id="${pl.id}" data-item-id="${item.id}" data-hidden="${meta.hidden === true}">${meta.hidden ? "Hidden" : "Visible"}</button></td>
                  <td>
                    <div style="display:flex;gap:6px;align-items:center;">
                      <button type="button" class="secondary preview-channel-stream" data-url="${escapeHtml(item.media_url)}" data-title="${escapeHtml(item.title)}" style="padding:4px 8px;" title="Test Stream">Test</button>
                      <button type="button" class="secondary edit-playlist-item" data-item-id="${item.id}" data-playlist-id="${pl.id}" style="padding:4px 8px;">Edit</button>
                    </div>
                  </td>
                </tr>`;
              }).join("")}
            </tbody>
          </table>
        </div>
      `}
    </div>
  `;
  container.appendChild(card);

  const applyCardFilters = (targetCard) => {
    const query = (targetCard.querySelector(".playlist-filter")?.value || "").trim().toLowerCase();
    const grp = targetCard.querySelector(".playlist-group-filter")?.value || "";
    const vis = targetCard.querySelector(".playlist-vis-filter")?.value || "";
    let shown = 0;
    const rows = targetCard.querySelectorAll(".studio-channel-row");
    rows.forEach((row) => {
      const matchQ = !query || (row.dataset.search || "").includes(query);
      const matchG = !grp || row.dataset.group === grp;
      const matchV = !vis || row.dataset.vis === vis;
      const ok = matchQ && matchG && matchV;
      row.classList.toggle("hidden", !ok);
      if (ok) shown++;
    });
    const counter = targetCard.querySelector(".studio-toolbar-count");
    if (counter) counter.textContent = `Showing ${shown} of ${counter.dataset.total || rows.length}`;
  };

  tableScroll.forEach((position, playlistId) => {
    const wrap = container.querySelector(`.studio-playlist-card[data-playlist-id="${playlistId}"] .studio-table-wrap`);
    if (wrap) { wrap.scrollTop = position.top; wrap.scrollLeft = position.left; }
  });
  filterValues.forEach((vals, playlistId) => {
    const targetCard = container.querySelector(`.studio-playlist-card[data-playlist-id="${playlistId}"]`);
    if (!targetCard) return;
    if (vals.q && targetCard.querySelector(".playlist-filter")) targetCard.querySelector(".playlist-filter").value = vals.q;
    if (vals.group && targetCard.querySelector(".playlist-group-filter")) targetCard.querySelector(".playlist-group-filter").value = vals.group;
    if (vals.vis && targetCard.querySelector(".playlist-vis-filter")) targetCard.querySelector(".playlist-vis-filter").value = vals.vis;
    if (vals.q || vals.group || vals.vis) applyCardFilters(targetCard);
  });
  requestAnimationFrame(() => window.scrollTo(pageScroll.x, pageScroll.y));

  // Close Actions menu when clicking any item inside it
  const closeMenus = () => $$(".studio-actions-menu[open]").forEach((m) => m.removeAttribute("open"));

  $$(".preview-channel-stream").forEach((btn) => btn.addEventListener("click", (e) => {
    e.stopPropagation();
    previewStream(btn.dataset.url, btn.dataset.title, false);
  }));
  card.querySelectorAll(".bulk-number-playlist").forEach(btn => btn.addEventListener("click", () => { closeMenus(); openBulkNumbering(card.dataset.playlistId); }));
  $$(".edit-playlist").forEach((btn) => btn.addEventListener("click", () => { closeMenus(); openPlaylistDialog(btn.dataset.id); }));
  $$(".duplicate-playlist").forEach((btn) => btn.addEventListener("click", () => { closeMenus(); openCreatePlaylistDialog({ mode: "duplicate", sourceId: btn.dataset.id }); }));
  $$(".add-from-playlist").forEach((btn) => btn.addEventListener("click", () => { closeMenus(); openCopyFromPlaylistDialog(btn.dataset.id); }));
  $$(".add-from-pool").forEach((btn) => btn.addEventListener("click", () => { closeMenus(); openCreatePlaylistDialog({ mode: "pool", targetPlaylistId: btn.dataset.id }); }));
  $$(".sync-pool-epg").forEach((btn) => btn.addEventListener("click", async () => {
    closeMenus();
    if (guidePilot()) {
      state.selectedStudioPlaylistId = btn.dataset.id;
      switchStudioTab("epg");
      epgNotice("Select Refresh Master preview to review updated listings.");
      return;
    }
    await syncSinglePlaylistEpg(btn.dataset.id);
  }));
  $$(".publish-all-epg").forEach((btn) => btn.addEventListener("click", async () => {
    closeMenus();
    await publishAllPlaylistsEpg();
  }));
  $$(".add-channel-item").forEach((btn) => btn.addEventListener("click", () => {
    closeMenus();
    $("#playlistId").value = btn.dataset.id;
    openPlaylistItemDialog();
  }));
  $$(".edit-playlist-item").forEach((btn) => btn.addEventListener("click", () => openPlaylistItemDialog(btn.dataset.playlistId, btn.dataset.itemId)));
  $$(".studio-inline-field").forEach((input) => {
    input.dataset.original = input.value;
    input.addEventListener("pointerdown", (event) => event.stopPropagation());
    input.addEventListener("keydown", (event) => {
      if (event.key === "Enter") { event.preventDefault(); input.blur(); }
      if (event.key === "Escape") { input.value = input.dataset.original; input.blur(); }
    });
    input.addEventListener("blur", () => saveInlineChannelField(input));
  });
  $$(".channel-visibility").forEach((btn) => btn.addEventListener("click", async () => {
    const playlist = state.playlists.find((entry) => entry.id === btn.dataset.playlistId);
    const item = playlist?.playlist_items?.find((entry) => entry.id === btn.dataset.itemId);
    if (!item) return;
    btn.disabled = true;
    try {
      await api(`/api/v1/admin/playlists/${playlist.id}/items/${item.id}`, {
        method: "PATCH",
        body: JSON.stringify({ metadata: { ...(item.metadata || {}), hidden: btn.dataset.hidden !== "true" } })
      });
      toast(btn.dataset.hidden === "true" ? "Channel is now visible." : "Channel hidden from GLZ TV.");
      await loadPlaylists();
    } catch (error) {
      btn.disabled = false;
      toast(error.message);
    }
  }));
  $$(".sort-playlist-chno").forEach((btn) => btn.addEventListener("click", async () => {
    closeMenus();
    btn.disabled = true;
    try {
      await sortAndPersistPlaylistByChannelNumber(btn.dataset.id, { silent: false });
    } catch (error) {
      toast(error.message);
    } finally {
      btn.disabled = false;
    }
  }));
  $$(".import-playlist").forEach((btn) => btn.addEventListener("click", () => {
    closeMenus();
    state.importPlaylistId = btn.dataset.id;
    $("#m3uFileInput").click();
  }));
  $$(".live-export-playlist").forEach((btn) => btn.addEventListener("click", () => { closeMenus(); openLiveM3uExportDialog(btn.dataset.id); }));
  $$(".export-playlist").forEach((btn) => btn.addEventListener("click", () => { closeMenus(); exportPlaylist(btn.dataset.id); }));
  $$(".edit-guide").forEach((btn) => btn.addEventListener("click", () => {
    closeMenus();
    state.selectedStudioPlaylistId = btn.dataset.id;
    switchStudioTab("epg");
  }));
  $$(".push-playlist").forEach((btn) => btn.addEventListener("click", async () => {
    btn.disabled = true;
    try {
      if (guidePilot()) {
        await guideDeliveryReview(btn.dataset.id, btn);
        return;
      }
      const result = await api(`/api/v1/admin/playlists/${btn.dataset.id}/push`, { method: "POST" });
      const count = result.totalDevices || result.pushedDevices || 0;
      const onlineCount = result.onlineDevices || 0;
      showToast(count > 0 ? `Lineup queued for sync on ${count} TV${count === 1 ? "" : "s"} (${onlineCount} active now).` : `No TVs assigned to this lineup.`, count > 0 ? "success" : "warning");
      await loadDevices();
    } catch (error) { showToast(error.message, "error"); }
    finally { btn.disabled = false; }
  }));
  $$(".toggle-playlist").forEach((btn) => btn.addEventListener("click", async () => {
    closeMenus();
    const playlist = state.playlists.find((item) => item.id === btn.dataset.id);
    if (!playlist) return;
    await api(`/api/v1/admin/playlists/${playlist.id}`, { method: "PATCH", body: JSON.stringify({ is_published: !playlist.is_published }) });
    toast(playlist.is_published ? "Set to Assigned Only (removed from Default Fleet)." : "Published to Default Fleet Lineup.");
    await loadPlaylists();
  }));
  $$(".playlist-filter").forEach((input) => input.addEventListener("input", () => applyCardFilters(input.closest(".studio-playlist-card"))));
  $$(".playlist-group-filter, .playlist-vis-filter").forEach((sel) => sel.addEventListener("change", () => applyCardFilters(sel.closest(".studio-playlist-card"))));
  $$(".delete-playlist").forEach((btn) => btn.addEventListener("click", () => { closeMenus(); deletePlaylist(btn.dataset.id); }));
  wirePlaylistDragging();
  updateNavBadges();
}

async function saveInlineChannelField(input) {
  if (input.value === input.dataset.original) return;
  const playlist = state.playlists.find((entry) => entry.id === input.dataset.playlistId);
  const item = playlist?.playlist_items?.find((entry) => entry.id === input.dataset.itemId);
  if (!item) return;
  const value = input.value.trim();
  if (input.classList.contains("inline-channel-name") && !value) {
    input.value = input.dataset.original;
    toast("Channel name cannot be empty.");
    return;
  }
  const isChannelNumber = input.classList.contains("inline-channel-number");
  input.disabled = true;
  try {
    let payload;
    if (input.classList.contains("inline-channel-name")) payload = { title: value };
    else if (input.classList.contains("inline-channel-url")) payload = { mediaUrl: value };
    else {
      const key = isChannelNumber ? "tvg_chno"
        : input.classList.contains("inline-channel-callsign") ? "callsign"
        : input.classList.contains("inline-channel-epg") ? "tvg_id" : "group";
      payload = {
        metadata: {
          ...(item.metadata || {}),
          [key]: value || null,
          ...(isChannelNumber ? { numbering_mode: "manual" } : {})
        }
      };
    }
    const result = await api(`/api/v1/admin/playlists/${playlist.id}/items/${item.id}`, { method: "PATCH", body: JSON.stringify(payload) });
    if (result.item) Object.assign(item, result.item);
    input.dataset.original = value;
    input.disabled = false;
    const row = input.closest(".studio-channel-row");
    if (row) {
      const meta = item.metadata || {};
      row.dataset.search = [item.title, item.media_url, meta.group, meta.tvg_id, meta.tvg_chno, meta.callsign].filter(Boolean).join(" ").toLowerCase();
    }
    if (isChannelNumber) {
      const reordered = await sortAndPersistPlaylistByChannelNumber(playlist.id, { silent: true });
      toast(reordered ? "Channel number saved & sorted." : "Channel number saved.");
    } else {
      toast("Channel field saved.");
    }
  } catch (error) {
    input.value = input.dataset.original;
    input.disabled = false;
    toast(error.message);
  }
}

async function readGuideFile(file) {
  if (!file) return null;
  if (file.name.toLowerCase().endsWith(".gz")) {
    if (!("DecompressionStream" in window)) throw new Error("This browser cannot open gzip files. Upload XML or use a source URL.");
    return new Response(file.stream().pipeThrough(new DecompressionStream("gzip"))).text();
  }
  return file.text();
}

function findExtInfComma(line) {
  let inSingle = false;
  let inDouble = false;
  for (let i = 0; i < line.length; i++) {
    const ch = line[i];
    if (ch === '"' && !inSingle) inDouble = !inDouble;
    else if (ch === "'" && !inDouble) inSingle = !inSingle;
    else if (ch === "," && !inSingle && !inDouble) return i;
  }
  return -1;
}

function parseM3u(text) {
  const lines = text.replace(/^\uFEFF/, "").split(/\r?\n/);
  const items = [];
  let pending = null;
  for (const rawLine of lines) {
    const line = rawLine.trim();
    if (line.startsWith("#EXTINF:")) {
      const comma = findExtInfComma(line);
      const attributes = comma >= 0 ? line.slice(0, comma) : line;
      const metadata = {};
      for (const match of attributes.matchAll(/([\w-]+)="([^"]*)"/g)) {
        const key = match[1].toLowerCase();
        if (key === "tvg-id") metadata.tvg_id = match[2];
        if (key === "tvg-chno") metadata.tvg_chno = match[2];
        if (key === "x-callsign" || key === "callsign" || key === "tvg-callsign") metadata.callsign = match[2];
        if (key === "tvg-logo") metadata.tvg_logo = match[2];
        if (key === "group-title") metadata.group = match[2];
        if (key === "playlist-studio-hidden") metadata.hidden = match[2] === "true";
      }
      const duration = Number(line.slice(8).split(/[ ,]/, 1)[0]);
      pending = {
        title: (comma >= 0 ? line.slice(comma + 1) : "Untitled channel").trim() || "Untitled channel",
        duration_seconds: Number.isFinite(duration) ? duration : -1,
        metadata
      };
    } else if (pending && line && !line.startsWith("#")) {
      if (/^https?:\/\//i.test(line)) items.push({ ...pending, mediaUrl: line });
      pending = null;
    }
  }
  if (!items.length) throw new Error("This file contains no valid HTTP/HTTPS M3U channels.");
  return items;
}

function playlistM3u(playlist) {
  const epgUrl = playlist.epg_url || "https://play.glztech.com/epg.xml.gz";
  const quote = (value) => String(value || "").replace(/[\r\n]+/g, " ").replace(/"/g, "'");
  const lines = [`#EXTM3U x-tvg-url="${quote(epgUrl)}"`, ""];
  sortPlaylistItemsByChannelNumber(playlist.playlist_items)
    .forEach((item) => {
      const meta = item.metadata || {};
      const attributes = [
        meta.tvg_id && `tvg-id="${quote(meta.tvg_id)}"`,
        meta.tvg_chno && `tvg-chno="${quote(meta.tvg_chno)}"`,
        meta.callsign && `x-callsign="${quote(meta.callsign)}"`,
        meta.tvg_logo && `tvg-logo="${quote(meta.tvg_logo)}"`,
        meta.group && `group-title="${quote(meta.group)}"`,
        meta.hidden && 'playlist-studio-hidden="true"'
      ].filter(Boolean).join(" ");
      lines.push(`#EXTINF:${Number(item.duration_seconds ?? -1)}${attributes ? ` ${attributes}` : ""},${quote(item.title)}`);
      lines.push(item.media_url, "");
    });
  return lines.join("\n");
}

function exportPlaylist(id) {
  const playlist = state.playlists.find((item) => item.id === id);
  if (!playlist) return;
  const blob = new Blob([playlistM3u(playlist)], { type: "audio/x-mpegurl;charset=utf-8" });
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = `${playlist.title.replace(/[^a-z0-9]+/gi, "-").replace(/^-|-$/g, "").toLowerCase() || "playlist"}.m3u`;
  link.click();
  URL.revokeObjectURL(url);
  toast("M3U exported.");
}

async function refreshLiveM3uExportUrl() {
  const scopeSelect = $("#liveM3uScopeSelect");
  const eventsCheck = $("#liveM3uIncludeEvents");
  const urlInput = $("#liveM3uUrlOutput");
  const openLink = $("#openLiveM3uUrlLink");
  const epgInput = $("#liveM3uEpgOutput");
  const statusPill = $("#liveM3uStatusPill");
  const errorEl = $("#liveM3uError");
  if (!urlInput) return;

  const playlistId = scopeSelect?.value || null;
  const includeEvents = eventsCheck ? eventsCheck.checked : true;
  if (errorEl) errorEl.textContent = "";
  if (statusPill) {
    statusPill.className = "status-pill";
    statusPill.textContent = "Generating live URL…";
  }
  urlInput.value = "";
  if (epgInput) epgInput.value = "";

  try {
    const result = await api("/api/v1/admin/export-m3u-url", {
      method: "POST",
      body: JSON.stringify({ playlistId, includeEvents })
    });
    urlInput.value = result.url || "";
    if (openLink) openLink.href = result.url || "#";
    if (epgInput) epgInput.value = result.epgUrl || "";
    if (statusPill) {
      statusPill.className = "status-pill online";
      const ch = Number(result.channelCount || 0);
      const ev = Number(result.activeEventsCount || 0);
      statusPill.textContent = includeEvents
        ? `${ch} channel${ch === 1 ? "" : "s"} · ${ev} live event${ev === 1 ? "" : "s"} active now`
        : `${ch} channel${ch === 1 ? "" : "s"} · Live Events off`;
    }
  } catch (error) {
    if (errorEl) errorEl.textContent = error.message || "Failed to generate live M3U URL.";
    if (statusPill) {
      statusPill.className = "status-pill offline";
      statusPill.textContent = "Unable to generate URL";
    }
  }
}

async function openLiveM3uExportDialog(playlistId = "") {
  const dialog = $("#liveM3uExportDialog");
  const scopeSelect = $("#liveM3uScopeSelect");
  if (!dialog || !scopeSelect) return;
  if (!state.playlists.length) {
    await loadPlaylists().catch(() => {});
  }
  scopeSelect.innerHTML = `<option value="">Current Working Lineup (All Published TV Playlists)</option>` + (state.playlists || []).map((pl) =>
    `<option value="${escapeHtml(pl.id)}">${escapeHtml(pl.title)} (${(pl.playlist_items || []).length} channels${pl.is_published ? "" : " · Draft"})</option>`
  ).join("");
  scopeSelect.value = playlistId || "";
  dialog.showModal();
  await refreshLiveM3uExportUrl();
}

$("#openLiveM3uExportBtn")?.addEventListener("click", () => openLiveM3uExportDialog(""));
$$("[data-close-live-m3u]").forEach((btn) => btn.addEventListener("click", () => $("#liveM3uExportDialog")?.close()));
$("#liveM3uScopeSelect")?.addEventListener("change", () => refreshLiveM3uExportUrl());
$("#liveM3uIncludeEvents")?.addEventListener("change", () => refreshLiveM3uExportUrl());
$("#copyLiveM3uUrlBtn")?.addEventListener("click", async () => {
  const value = $("#liveM3uUrlOutput")?.value?.trim();
  if (!value) return;
  try {
    await navigator.clipboard.writeText(value);
    showToast("Live M3U URL copied to clipboard.", "success");
  } catch {
    $("#liveM3uUrlOutput")?.select();
    document.execCommand("copy");
    showToast("Live M3U URL copied.", "success");
  }
});
$("#copyLiveM3uEpgBtn")?.addEventListener("click", async () => {
  const value = $("#liveM3uEpgOutput")?.value?.trim();
  if (!value) return;
  try {
    await navigator.clipboard.writeText(value);
    showToast("XMLTV EPG URL copied to clipboard.", "success");
  } catch {
    $("#liveM3uEpgOutput")?.select();
    document.execCommand("copy");
    showToast("XMLTV EPG URL copied.", "success");
  }
});

$("#m3uFileInput")?.addEventListener("change", async (event) => {
  const file = event.target.files?.[0];
  const playlistId = state.importPlaylistId;
  event.target.value = "";
  if (!file || !playlistId) return;
  try {
    const items = sortPlaylistItemsByChannelNumber(parseM3u(await file.text()));
    const playlist = state.playlists.find((item) => item.id === playlistId);
    if (!confirm(`Replace the ${playlist?.playlist_items?.length || 0} existing channels in “${playlist?.title || "this playlist"}” with ${items.length} imported channels?`)) return;
    const missing = items.filter(item => !item.metadata?.tvg_chno && !item.metadata?.tvgChno && item.metadata?.radio !== true).length;
    const autoNumberMissing = missing > 0 && confirm(`Automatically assign numbers to ${missing} unnumbered channels? Cancel keeps imported numbers unchanged. Unsupported groups require manual correction.`);
    const result = await api(`/api/v1/admin/playlists/${playlistId}/import`, {
      method: "POST",
      body: JSON.stringify({ items, replace: true, autoNumberMissing })
    });
    const notes = [];
    if (result.autoNumbered) notes.push(`${result.autoNumbered} auto-numbered`);
    if (result.clearedCollisions) notes.push(`${result.clearedCollisions} duplicate${result.clearedCollisions === 1 ? "" : "s"} cleared`);
    if (result.needsReview) notes.push(`${result.needsReview} need review`);
    toast(`${result.imported} channels imported${notes.length ? ` (${notes.join(", ")})` : ""}.`);
    await loadPlaylists();
  } catch (error) {
    toast(error.message);
  }
});

let draggedChannel = null;
function wirePlaylistDragging() {
  $$(".studio-channel-row").forEach((row) => {
    row.addEventListener("dragstart", () => {
      draggedChannel = { playlistId: row.dataset.playlistId, itemId: row.dataset.itemId };
      row.classList.add("dragging");
    });
    row.addEventListener("dragend", () => {
      draggedChannel = null;
      $$(".studio-channel-row").forEach((item) => item.classList.remove("dragging", "drop-target"));
    });
    row.addEventListener("dragover", (event) => {
      if (draggedChannel?.playlistId !== row.dataset.playlistId) return;
      event.preventDefault();
      row.classList.add("drop-target");
    });
    row.addEventListener("dragleave", () => row.classList.remove("drop-target"));
    row.addEventListener("drop", async (event) => {
      event.preventDefault();
      if (!draggedChannel || draggedChannel.playlistId !== row.dataset.playlistId || draggedChannel.itemId === row.dataset.itemId) return;
      const playlist = state.playlists.find((item) => item.id === row.dataset.playlistId);
      const ordered = sortPlaylistItemsByChannelNumber(playlist?.playlist_items);
      const from = ordered.findIndex((item) => item.id === draggedChannel.itemId);
      const to = ordered.findIndex((item) => item.id === row.dataset.itemId);
      const [moved] = ordered.splice(from, 1);
      ordered.splice(to, 0, moved);
      try {
        await api(`/api/v1/admin/playlists/${playlist.id}/reorder`, { method: "PATCH", body: JSON.stringify({ itemIds: ordered.map((item) => item.id) }) });
        toast("Channel order saved.");
        await loadPlaylists();
      } catch (error) {
        toast(error.message);
      }
    });
  });
}

function openPlaylistDialog(id = null) {
  const dialog = $("#playlistDialog");
  const pl = state.playlists?.find((p) => p.id === id);
  $("#playlistId").value = pl ? pl.id : "";
  $("#playlistTitle").value = pl ? pl.title : "";
  $("#playlistCategory").value = pl ? pl.category : "";
  if ($("#playlistNumberingPolicy")) $("#playlistNumberingPolicy").value = pl ? resolvePlaylistPolicyClient(pl) : "regional";
  $("#playlistTargetApp").value = "tv";
  $("#playlistDescription").value = pl ? pl.description || "" : "";
  $("#playlistArtworkUrl").value = pl ? pl.artwork_url || "" : "";
  $("#playlistEpgUrl").value = pl ? pl.epg_url || "" : "";
  $("#playlistPublished").checked = pl ? pl.is_published !== false : true;
  $("#playlistDialogTitle").textContent = pl ? "Playlist settings" : "Add playlist";
  $("#playlistError").textContent = "";
  dialog.showModal();
}

$("#addPlaylistButton")?.addEventListener("click", () => openCreatePlaylistDialog());
$("[data-close-playlist]")?.addEventListener("click", () => $("#playlistDialog").close());

$("#playlistForm")?.addEventListener("submit", async (event) => {
  event.preventDefault();
  $("#playlistError").textContent = "";
  const id = $("#playlistId").value;
  const payload = {
    title: $("#playlistTitle").value,
    category: $("#playlistCategory").value,
    numbering_policy: $("#playlistNumberingPolicy")?.value || "regional",
    targetApp: $("#playlistTargetApp").value,
    description: $("#playlistDescription").value || null,
    artworkUrl: $("#playlistArtworkUrl").value || null,
    epgUrl: $("#playlistEpgUrl").value || null,
    is_published: true
  };
  try {
    if (id) {
      await api(`/api/v1/admin/playlists/${id}`, { method: "PATCH", body: JSON.stringify(payload) });
    } else {
      const created = await api("/api/v1/admin/playlists", { method: "POST", body: JSON.stringify(payload) });
      if (created?.playlist?.id) state.selectedStudioPlaylistId = created.playlist.id;
    }
    $("#playlistDialog").close();
    toast("TV playlist saved.");
    await loadPlaylists();
  } catch (error) {
    $("#playlistError").textContent = error.message;
  }
});

let studioChannelPool = [];
let studioPoolSelectedMap = new Map(); // key -> channel payload object
let studioModalPoolFetchTimer = null;
let studioModalPoolReqId = 0;

function buildStudioLocalChannelPool(excludePlaylistId = null) {
  const existingUrls = new Set();
  if (excludePlaylistId) {
    const targetPl = state.playlists.find((p) => p.id === excludePlaylistId);
    (targetPl?.playlist_items || []).forEach((item) => {
      if (item.media_url) existingUrls.add(String(item.media_url).trim().toLowerCase());
    });
  }
  const seen = new Set();
  const pool = [];
  (state.playlists || []).forEach((pl) => {
    (pl.playlist_items || []).forEach((item) => {
      const url = String(item.media_url || "").trim();
      if (!url) return;
      if (existingUrls.has(url.toLowerCase())) return;
      const key = url.toLowerCase();
      if (seen.has(key)) return;
      seen.add(key);
      const meta = item.metadata && typeof item.metadata === "object" ? { ...item.metadata } : {};
      pool.push({
        key,
        title: item.title || "Untitled Channel",
        mediaUrl: url,
        group: String(meta.group || "").trim(),
        tvgId: String(meta.tvg_id || meta.tvgId || "").trim(),
        tvgLogo: String(meta.tvg_logo || meta.tvgLogo || "").trim(),
        tvgChno: String(meta.tvg_chno || meta.tvgChno || "").trim(),
        sourceName: pl.title || "Playlist",
        metadata: meta
      });
    });
  });
  return pool.sort((a, b) => a.title.localeCompare(b.title));
}

function updatePoolSelectionCount() {
  const el = $("#poolSelectedCount");
  if (el) el.innerHTML = `<strong>${studioPoolSelectedMap.size}</strong> channel${studioPoolSelectedMap.size === 1 ? "" : "s"} selected`;
}

function renderPoolModalRows(items, totalLabel) {
  const listEl = $("#poolChannelList");
  const totalEl = $("#poolTotalCount");
  if (!listEl) return;
  if (totalEl) totalEl.textContent = totalLabel;

  if (!items.length) {
    listEl.innerHTML = `<div style="padding:24px;text-align:center;color:var(--text-muted);font-size:12.5px;">No channels match your filter.</div>`;
    updatePoolSelectionCount();
    return;
  }

  listEl.innerHTML = items.map((ch) => {
    const checked = studioPoolSelectedMap.has(ch.key);
    const chNo = ch.tvgChno ? `<span class="meta-pill font-mono" style="padding:1px 6px;">${escapeHtml(ch.tvgChno)}</span>` : "";
    const grpLabel = ch.group ? escapeHtml(ch.group) : "General";
    const epgTag = ch.tvgId ? `<span style="font-family:var(--font-mono);font-size:10.5px;color:var(--text-muted);">${escapeHtml(ch.tvgId)}</span>` : "";
    return `
      <label class="studio-pool-row" data-pool-key="${escapeHtml(ch.key)}">
        <input type="checkbox" class="studio-pool-cb" data-pool-key="${escapeHtml(ch.key)}" ${checked ? "checked" : ""}>
        <div class="studio-pool-row-info">
          ${ch.tvgLogo ? `<img class="channel-logo-thumb" src="${escapeHtml(ch.tvgLogo)}" alt="" loading="lazy">` : ""}
          ${chNo}
          <span class="studio-pool-row-title">${escapeHtml(ch.title)}</span>
          ${epgTag}
          <span class="studio-pool-row-sub">${grpLabel}</span>
        </div>
      </label>
    `;
  }).join("");

  const byKey = new Map(items.map((c) => [c.key, c]));
  listEl.querySelectorAll(".studio-pool-cb").forEach((cb) => {
    cb.addEventListener("change", () => {
      const key = cb.dataset.poolKey;
      const item = byKey.get(key);
      if (cb.checked && item) studioPoolSelectedMap.set(key, item);
      else studioPoolSelectedMap.delete(key);
      updatePoolSelectionCount();
    });
  });
  updatePoolSelectionCount();
}

async function renderStudioChannelPool() {
  const listEl = $("#poolChannelList");
  if (!listEl) return;
  const origin = $("#poolOriginSelect")?.value || "big";
  const query = ($("#poolSearchInput")?.value || "").trim();
  const grp = $("#poolGroupFilter")?.value || "";

  if (origin === "playlists") {
    const qLower = query.toLowerCase();
    const filtered = studioChannelPool.filter((ch) => {
      if (grp && (ch.group || "").toLowerCase() !== grp) return false;
      if (!qLower) return true;
      const hay = [ch.title, ch.tvgChno, ch.group, ch.tvgId, ch.sourceName].filter(Boolean).join(" ").toLowerCase();
      return hay.includes(qLower);
    });
    renderPoolModalRows(filtered, `Showing ${filtered.length} of ${studioChannelPool.length} channels`);
    return;
  }

  // Server-backed Big Source Pool (fast search & group filter across 6,700+ channels)
  const reqId = ++studioModalPoolReqId;
  listEl.innerHTML = `<div style="padding:24px;text-align:center;color:var(--text-muted);font-size:12.5px;">Searching Big Source channel pool…</div>`;
  try {
    const params = new URLSearchParams({ limit: "120", page: "1" });
    if (query) params.set("q", query);
    if (grp) params.set("group", grp);
    const data = await api(`/api/v1/admin/channel-pool/channels?${params.toString()}`);
    if (reqId !== studioModalPoolReqId) return;

    const groupSel = $("#poolGroupFilter");
    if (groupSel && Array.isArray(data.groups)) {
      const prev = groupSel.value;
      groupSel.innerHTML = `<option value="">All Groups (${data.groups.length})</option>` +
        data.groups.map((g) => `<option value="${escapeHtml(g.name.toLowerCase())}">${escapeHtml(g.name)} (${g.count})</option>`).join("");
      groupSel.value = prev;
    }

    const mapped = (data.channels || []).map((ch) => ({
      key: String(ch.mediaUrl || "").toLowerCase(),
      title: ch.title,
      mediaUrl: ch.mediaUrl,
      group: ch.group || "General",
      tvgId: ch.tvgId || "",
      tvgLogo: ch.tvgLogo || "",
      tvgChno: ch.tvgChno || "",
      sourceId: ch.sourceId || "",
      sourceName: ch.sourceName || "Big Source"
    }));
    const shownText = data.filtered > mapped.length
      ? `Showing top ${mapped.length} of ${data.filtered.toLocaleString()} matches (${data.total.toLocaleString()} total — narrow with search/group)`
      : `Showing ${mapped.length} of ${data.total.toLocaleString()} Big Source channels`;
    renderPoolModalRows(mapped, shownText);
  } catch (err) {
    if (reqId !== studioModalPoolReqId) return;
    listEl.innerHTML = `<div style="padding:24px;text-align:center;color:var(--danger);font-size:12.5px;">${escapeHtml(err.message || "Could not load Big Source pool.")}</div>`;
  }
}

function setCreatePlaylistMode(mode) {
  const hasExisting = (state.playlists || []).length > 0;
  const effectiveMode = (!hasExisting && mode === "duplicate") ? "pool" : mode;
  $("#createPlaylistMode").value = effectiveMode;

  $$("#createPlaylistModeTabs .studio-mode-tab").forEach((btn) => {
    const m = btn.dataset.createMode;
    btn.classList.toggle("is-active", m === effectiveMode);
    if (!hasExisting && m === "duplicate") {
      btn.disabled = true;
      btn.style.opacity = "0.45";
    } else {
      btn.disabled = false;
      btn.style.opacity = "";
    }
  });

  $("#createPlaylistDuplicateSection")?.classList.toggle("hidden", effectiveMode !== "duplicate");
  $("#createPlaylistPoolSection")?.classList.toggle("hidden", effectiveMode !== "pool");

  const isAddingToExisting = Boolean($("#createPlaylistTargetId").value);
  const submitBtn = $("#createPlaylistSubmitBtn");
  if (submitBtn) {
    submitBtn.textContent = isAddingToExisting
      ? "Add Selected Channels"
      : effectiveMode === "duplicate"
        ? "Create Copy"
        : effectiveMode === "pool"
          ? "Create with Selected Channels"
          : "Create Empty Playlist";
  }
  if (effectiveMode === "pool") {
    renderStudioChannelPool();
  }
}

function syncDuplicateSourcePreview() {
  const sourceId = $("#createPlaylistSourceSelect")?.value;
  const source = state.playlists.find((p) => p.id === sourceId);
  const noteEl = $("#createPlaylistDuplicateNote");
  if (!source) {
    if (noteEl) noteEl.textContent = "";
    return;
  }
  const count = Array.isArray(source.playlist_items) ? source.playlist_items.length : 0;
  if (noteEl) noteEl.textContent = `Clones all ${count} channel${count === 1 ? "" : "s"}, EPG URL, channel numbers, callsigns, and logos from "${source.title}".`;
}

const copyFromPlaylistState = {
  primaryTargetId: "",
  selectedItems: new Map(), // key: `${sourcePlaylistId}::${itemId}` -> { sourcePlaylistId, sourcePlaylistTitle, item }
  targetIds: new Set()
};

function getCopyPlaylistCandidates() {
  const sourceVal = $("#copyPlSourceSelect")?.value || "__all_others__";
  const playlists = state.playlists || [];
  const sourcePlaylists = sourceVal === "__all_others__"
    ? playlists.filter((p) => p.id !== copyFromPlaylistState.primaryTargetId)
    : playlists.filter((p) => p.id === sourceVal);

  const list = [];
  for (const pl of sourcePlaylists) {
    const items = sortPlaylistItemsByChannelNumber(pl.playlist_items);
    for (const item of items) {
      list.push({
        key: `${pl.id}::${item.id}`,
        sourcePlaylistId: pl.id,
        sourcePlaylistTitle: pl.title || "Untitled",
        item
      });
    }
  }
  return list;
}

function getVisibleCopyPlaylistCandidates() {
  const query = ($("#copyPlSearchInput")?.value || "").trim().toLowerCase();
  const groupFilter = ($("#copyPlGroupFilter")?.value || "").trim().toLowerCase();
  return getCopyPlaylistCandidates().filter(({ item, sourcePlaylistTitle }) => {
    const meta = item.metadata && typeof item.metadata === "object" ? item.metadata : {};
    const group = String(meta.group || "").trim();
    if (groupFilter && group.toLowerCase() !== groupFilter) return false;
    if (!query) return true;
    const hay = `${item.title || ""} ${meta.tvg_chno || ""} ${meta.callsign || ""} ${group} ${meta.tvg_id || ""} ${item.media_url || ""} ${sourcePlaylistTitle}`.toLowerCase();
    return hay.includes(query);
  });
}

function refreshCopyPlaylistGroupOptions() {
  const select = $("#copyPlGroupFilter");
  if (!select) return;
  const prev = select.value;
  const groups = new Set();
  for (const { item } of getCopyPlaylistCandidates()) {
    const g = String(item.metadata?.group || "").trim();
    if (g) groups.add(g);
  }
  const sorted = [...groups].sort((a, b) => a.localeCompare(b));
  select.innerHTML = `<option value="">All Groups (${sorted.length})</option>` +
    sorted.map((g) => `<option value="${escapeHtml(g.toLowerCase())}">${escapeHtml(g)}</option>`).join("");
  if (prev && sorted.some((g) => g.toLowerCase() === prev)) select.value = prev;
}

function updateCopyPlaylistSummary() {
  const selCount = copyFromPlaylistState.selectedItems.size;
  const targetCount = copyFromPlaylistState.targetIds.size;
  const countEl = $("#copyPlSelectedCount");
  if (countEl) countEl.innerHTML = `<strong>${selCount}</strong> channel${selCount === 1 ? "" : "s"} selected`;
  const targetSummaryEl = $("#copyPlTargetSummary");
  if (targetSummaryEl) {
    targetSummaryEl.textContent = targetCount === 0
      ? "Select at least 1 target playlist"
      : `${targetCount} target playlist${targetCount === 1 ? "" : "s"} selected`;
  }
  const submitBtn = $("#copyPlSubmitBtn");
  if (submitBtn) {
    submitBtn.disabled = selCount === 0 || targetCount === 0;
    submitBtn.textContent = targetCount > 1
      ? `Add ${selCount} Channel${selCount === 1 ? "" : "s"} to ${targetCount} Playlists`
      : `Add ${selCount} Channel${selCount === 1 ? "" : "s"}`;
  }
}

function renderCopyPlaylistChannels() {
  const listEl = $("#copyPlChannelList");
  const visibleCountEl = $("#copyPlVisibleCount");
  if (!listEl) return;

  const sourceVal = $("#copyPlSourceSelect")?.value || "__all_others__";
  const showSourceBadge = sourceVal === "__all_others__";
  const allCandidates = getCopyPlaylistCandidates();
  const visible = getVisibleCopyPlaylistCandidates();

  if (visibleCountEl) {
    visibleCountEl.textContent = allCandidates.length
      ? `Showing ${visible.length} of ${allCandidates.length}`
      : "No channels in source";
  }

  // Build existing stream URL set for the primary target playlist so user can spot duplicates at a glance
  const primaryTarget = (state.playlists || []).find((p) => p.id === copyFromPlaylistState.primaryTargetId);
  const targetUrls = new Set(
    (primaryTarget?.playlist_items || [])
      .map((it) => String(it.media_url || "").trim().toLowerCase())
      .filter(Boolean)
  );

  if (!visible.length) {
    listEl.innerHTML = `<div style="padding:28px 16px;text-align:center;color:var(--text-muted);font-size:13px;">${allCandidates.length ? "No channels match your filter." : "No channels available in the selected source playlist."}</div>`;
    updateCopyPlaylistSummary();
    return;
  }

  listEl.innerHTML = visible.map(({ key, sourcePlaylistTitle, item }) => {
    const meta = item.metadata && typeof item.metadata === "object" ? item.metadata : {};
    const checked = copyFromPlaylistState.selectedItems.has(key);
    const chno = String(meta.tvg_chno || "").trim();
    const tvgId = String(meta.tvg_id || "").trim();
    const callsign = String(meta.callsign || "").trim();
    const group = String(meta.group || "").trim();
    const logo = String(meta.tvg_logo || "").trim();
    const inTarget = targetUrls.has(String(item.media_url || "").trim().toLowerCase());
    const initials = escapeHtml((item.title || "CH").replace(/[^a-z0-9]/gi, "").slice(0, 3).toUpperCase() || "CH");
    return `
      <label class="studio-pool-row ${checked ? "is-selected" : ""}" data-copy-key="${escapeHtml(key)}" style="display:flex;align-items:center;gap:10px;padding:8px 10px;border-bottom:1px solid var(--border);cursor:pointer;margin:0;">
        <input type="checkbox" class="copy-pl-check" data-copy-key="${escapeHtml(key)}" ${checked ? "checked" : ""} style="flex:0 0 auto;margin:0;">
        ${logo
          ? `<img src="${escapeHtml(logo)}" alt="" style="width:28px;height:28px;object-fit:contain;border-radius:6px;background:rgba(255,255,255,0.06);flex:0 0 auto;" onerror="this.style.display='none'">`
          : `<span style="width:28px;height:28px;border-radius:6px;background:rgba(255,255,255,0.08);display:inline-flex;align-items:center;justify-content:center;font-size:10px;font-weight:700;color:var(--text-muted);flex:0 0 auto;">${initials}</span>`}
        <div style="min-width:0;flex:1;">
          <div style="display:flex;align-items:center;gap:6px;flex-wrap:wrap;">
            ${chno ? `<span style="font-size:11px;font-weight:700;padding:1px 6px;border-radius:5px;background:rgba(59,130,246,0.18);color:#93c5fd;">CH ${escapeHtml(chno)}</span>` : ""}
            <strong style="font-size:13px;color:var(--text-main);overflow:hidden;text-overflow:ellipsis;white-space:nowrap;">${escapeHtml(item.title || "Untitled")}</strong>
            ${inTarget ? `<span style="font-size:10px;padding:1px 6px;border-radius:999px;background:rgba(245,158,11,0.15);color:#fbbf24;">Already in target</span>` : ""}
          </div>
          <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap;font-size:11px;color:var(--text-muted);margin-top:2px;">
            ${group ? `<span>${escapeHtml(group)}</span>` : ""}
            ${callsign ? `<span>· ${escapeHtml(callsign)}</span>` : ""}
            ${tvgId ? `<span style="font-family:monospace;">· ${escapeHtml(tvgId)}</span>` : ""}
            ${showSourceBadge ? `<span style="color:#a5b4fc;">· from ${escapeHtml(sourcePlaylistTitle)}</span>` : ""}
          </div>
        </div>
      </label>
    `;
  }).join("");

  const candidateByKey = new Map(visible.map((c) => [c.key, c]));
  listEl.querySelectorAll(".copy-pl-check").forEach((cb) => {
    cb.addEventListener("change", () => {
      const k = cb.dataset.copyKey;
      const entry = candidateByKey.get(k);
      if (!entry) return;
      if (cb.checked) {
        copyFromPlaylistState.selectedItems.set(k, entry);
      } else {
        copyFromPlaylistState.selectedItems.delete(k);
      }
      cb.closest(".studio-pool-row")?.classList.toggle("is-selected", cb.checked);
      updateCopyPlaylistSummary();
    });
  });

  updateCopyPlaylistSummary();
}

function renderCopyPlaylistTargets() {
  const targetListEl = $("#copyPlTargetList");
  if (!targetListEl) return;
  const playlists = state.playlists || [];
  targetListEl.innerHTML = playlists.map((pl) => {
    const checked = copyFromPlaylistState.targetIds.has(pl.id);
    const count = Array.isArray(pl.playlist_items) ? pl.playlist_items.length : 0;
    return `
      <label style="display:inline-flex;align-items:center;gap:6px;padding:5px 10px;border-radius:8px;border:1px solid ${checked ? "var(--accent, #3b82f6)" : "var(--border)"};background:${checked ? "rgba(59,130,246,0.14)" : "rgba(255,255,255,0.03)"};font-size:12px;cursor:pointer;margin:0;">
        <input type="checkbox" class="copy-pl-target-check" value="${escapeHtml(pl.id)}" ${checked ? "checked" : ""} style="margin:0;">
        <span>${escapeHtml(pl.title)}</span>
        <small style="color:var(--text-muted);">(${count})</small>
      </label>
    `;
  }).join("");

  targetListEl.querySelectorAll(".copy-pl-target-check").forEach((cb) => {
    cb.addEventListener("change", () => {
      if (cb.checked) copyFromPlaylistState.targetIds.add(cb.value);
      else copyFromPlaylistState.targetIds.delete(cb.value);
      renderCopyPlaylistTargets();
      updateCopyPlaylistSummary();
    });
  });
}

function openCopyFromPlaylistDialog(targetPlaylistId) {
  const dialog = $("#copyFromPlaylistDialog");
  if (!dialog) return;

  const playlists = state.playlists || [];
  if (playlists.length < 2) {
    showToast("Create at least one other playlist first, or use Channel Pool to add channels.", "info");
    return;
  }

  copyFromPlaylistState.primaryTargetId = targetPlaylistId || playlists[0]?.id || "";
  copyFromPlaylistState.selectedItems.clear();
  copyFromPlaylistState.targetIds = new Set(copyFromPlaylistState.primaryTargetId ? [copyFromPlaylistState.primaryTargetId] : []);

  const targetPl = playlists.find((p) => p.id === copyFromPlaylistState.primaryTargetId);
  const subtitleEl = $("#copyPlSubtitle");
  if (subtitleEl) {
    subtitleEl.textContent = targetPl
      ? `Cherry-pick channels from any playlist (or switch sources to combine multiple) and batch-add into "${targetPl.title}" or multiple playlists at once.`
      : "Select channels from one or more existing playlists and batch-add them into target playlists.";
  }

  const sourceSelect = $("#copyPlSourceSelect");
  const otherPlaylists = playlists.filter((p) => p.id !== copyFromPlaylistState.primaryTargetId);
  const totalOtherChannels = otherPlaylists.reduce((acc, p) => acc + (Array.isArray(p.playlist_items) ? p.playlist_items.length : 0), 0);
  sourceSelect.innerHTML =
    `<option value="__all_others__">All Other Playlists (${totalOtherChannels} channels)</option>` +
    playlists.map((p) => {
      const cnt = Array.isArray(p.playlist_items) ? p.playlist_items.length : 0;
      const suffix = p.id === copyFromPlaylistState.primaryTargetId ? " (current)" : "";
      return `<option value="${escapeHtml(p.id)}">${escapeHtml(p.title)}${suffix} (${cnt})</option>`;
    }).join("");

  // Default to the first other playlist that actually has channels, otherwise "All Other Playlists"
  const firstPopulatedOther = otherPlaylists.find((p) => (p.playlist_items?.length || 0) > 0);
  sourceSelect.value = firstPopulatedOther ? firstPopulatedOther.id : "__all_others__";

  $("#copyPlSearchInput").value = "";
  $("#copyPlError").textContent = "";
  $("#copyPlSkipDuplicates").checked = true;
  $("#copyPlKeepChno").checked = true;

  refreshCopyPlaylistGroupOptions();
  renderCopyPlaylistTargets();
  renderCopyPlaylistChannels();
  dialog.showModal();
}

if ($("#copyFromPlaylistDialog")) {
  $$("[data-close-copy-playlist]").forEach((btn) => btn.addEventListener("click", () => $("#copyFromPlaylistDialog").close()));
  $("#copyPlSourceSelect")?.addEventListener("change", () => {
    refreshCopyPlaylistGroupOptions();
    renderCopyPlaylistChannels();
  });
  $("#copyPlSearchInput")?.addEventListener("input", () => renderCopyPlaylistChannels());
  $("#copyPlGroupFilter")?.addEventListener("change", () => renderCopyPlaylistChannels());
  $("#copyPlSelectVisibleBtn")?.addEventListener("click", () => {
    for (const entry of getVisibleCopyPlaylistCandidates()) {
      copyFromPlaylistState.selectedItems.set(entry.key, entry);
    }
    renderCopyPlaylistChannels();
  });
  $("#copyPlDeselectVisibleBtn")?.addEventListener("click", () => {
    for (const entry of getVisibleCopyPlaylistCandidates()) {
      copyFromPlaylistState.selectedItems.delete(entry.key);
    }
    renderCopyPlaylistChannels();
  });
  $("#copyPlClearBtn")?.addEventListener("click", () => {
    copyFromPlaylistState.selectedItems.clear();
    renderCopyPlaylistChannels();
  });

  $("#copyFromPlaylistForm")?.addEventListener("submit", async (event) => {
    event.preventDefault();
    const errorEl = $("#copyPlError");
    errorEl.textContent = "";
    const selectedEntries = [...copyFromPlaylistState.selectedItems.values()];
    const targetIds = [...copyFromPlaylistState.targetIds];
    if (!selectedEntries.length) {
      errorEl.textContent = "Select at least one channel to add.";
      return;
    }
    if (!targetIds.length) {
      errorEl.textContent = "Select at least one target playlist.";
      return;
    }

    const skipDuplicates = Boolean($("#copyPlSkipDuplicates")?.checked);
    const keepChno = Boolean($("#copyPlKeepChno")?.checked);
    const submitBtn = $("#copyPlSubmitBtn");
    const prevText = submitBtn.textContent;
    submitBtn.disabled = true;
    submitBtn.textContent = "Adding channels…";

    try {
      const channelsPayload = selectedEntries.map(({ item }) => {
        const meta = item.metadata && typeof item.metadata === "object" ? { ...item.metadata } : {};
        if (!keepChno) delete meta.tvg_chno;
        return {
          title: item.title,
          mediaUrl: item.media_url,
          durationSeconds: item.duration_seconds ?? -1,
          group: meta.group || "",
          tvgId: meta.tvg_id || "",
          tvgLogo: meta.tvg_logo || "",
          tvgChno: keepChno ? (meta.tvg_chno || "") : "",
          metadata: meta
        };
      });

      const res = await api("/api/v1/admin/channel-pool/add-to-playlists", {
        method: "POST",
        body: JSON.stringify({
          playlistIds: targetIds,
          channels: channelsPayload,
          skipDuplicates,
          autoSyncEpg: true
        })
      });

      $("#copyFromPlaylistDialog").close();
      const skipNote = res.totalSkipped > 0 ? ` (${res.totalSkipped} duplicate${res.totalSkipped === 1 ? "" : "s"} skipped)` : "";
      showToast(
        `Added ${res.totalAdded} channel${res.totalAdded === 1 ? "" : "s"} to ${targetIds.length} playlist${targetIds.length === 1 ? "" : "s"}${skipNote}.`,
        res.totalAdded > 0 ? "success" : "info"
      );
      await loadPlaylists();
    } catch (error) {
      errorEl.textContent = error.message || "Could not copy channels.";
    } finally {
      submitBtn.disabled = false;
      submitBtn.textContent = prevText;
    }
  });
}

function openCreatePlaylistDialog({ mode = null, sourceId = null, targetPlaylistId = null, preselectedChannels = null } = {}) {
  const dialog = $("#createPlaylistDialog");
  if (!dialog) return;

  const hasExisting = (state.playlists || []).length > 0;
  const isAddingToExisting = Boolean(targetPlaylistId);
  const targetPl = isAddingToExisting ? state.playlists.find((p) => p.id === targetPlaylistId) : null;

  $("#createPlaylistTargetId").value = targetPlaylistId || "";
  $("#createPlaylistError").textContent = "";
  $("#createPlaylistModeTabs")?.classList.toggle("hidden", isAddingToExisting);
  $("#createPlaylistMetaGrid")?.classList.toggle("hidden", isAddingToExisting);
  $("#createPlaylistTitle").required = !isAddingToExisting;
  if ($("#createPlaylistNumberingPolicy")) $("#createPlaylistNumberingPolicy").value = "regional";

  if (isAddingToExisting && targetPl) {
    $("#createPlaylistEyebrow").textContent = "CHANNEL POOL";
    $("#createPlaylistHeading").textContent = `Add Channels to "${targetPl.title}"`;
    $("#createPlaylistSubtitle").textContent = "Search your Big Source M3U or existing playlists and add channels with automatic EPG matching.";
  } else {
    $("#createPlaylistEyebrow").textContent = "NEW TV PLAYLIST";
    $("#createPlaylistHeading").textContent = "Create Playlist";
    $("#createPlaylistSubtitle").textContent = "Duplicate an existing lineup, cherry-pick channels from your Big Source pool, or start blank.";
  }

  const sourceSelect = $("#createPlaylistSourceSelect");
  if (sourceSelect) {
    sourceSelect.innerHTML = (state.playlists || []).map((pl) => {
      const count = Array.isArray(pl.playlist_items) ? pl.playlist_items.length : 0;
      return `<option value="${escapeHtml(pl.id)}">${escapeHtml(pl.title)} (${count} channel${count === 1 ? "" : "s"})</option>`;
    }).join("");
    const preferredSource = sourceId || state.selectedStudioPlaylistId || state.playlists[0]?.id || "";
    if (preferredSource) sourceSelect.value = preferredSource;
    syncDuplicateSourcePreview();
  }

  studioChannelPool = buildStudioLocalChannelPool(targetPlaylistId);
  studioPoolSelectedMap = new Map();
  if (Array.isArray(preselectedChannels)) {
    preselectedChannels.forEach((ch) => {
      const key = String(ch.mediaUrl || ch.media_url || "").toLowerCase();
      if (key) studioPoolSelectedMap.set(key, ch);
    });
  }
  if ($("#poolOriginSelect")) $("#poolOriginSelect").value = "big";
  if ($("#poolGroupFilter")) $("#poolGroupFilter").value = "";
  if ($("#poolSearchInput")) $("#poolSearchInput").value = "";
  if ($("#poolAutoSyncEpg")) $("#poolAutoSyncEpg").checked = true;

  const initialMode = isAddingToExisting
    ? "pool"
    : (mode || (hasExisting ? "duplicate" : "pool"));

  const srcPl = state.playlists.find((p) => p.id === (sourceSelect?.value || sourceId));
  $("#createPlaylistTitle").value = (initialMode === "duplicate" && srcPl) ? `${srcPl.title} (Copy)`.slice(0, 120) : "";
  $("#createPlaylistCategory").value = srcPl?.category || "Live TV";
  $("#createPlaylistDescription").value = (initialMode === "duplicate" && srcPl?.description) ? srcPl.description : "";

  setCreatePlaylistMode(initialMode);
  dialog.showModal();

  if (isAddingToExisting) {
    $("#poolSearchInput")?.focus();
  } else {
    const titleInput = $("#createPlaylistTitle");
    if (titleInput) {
      titleInput.focus();
      if (titleInput.value) titleInput.select();
    }
  }
}

$$("#createPlaylistModeTabs .studio-mode-tab").forEach((btn) => {
  btn.addEventListener("click", () => {
    const nextMode = btn.dataset.createMode;
    setCreatePlaylistMode(nextMode);
    if (nextMode === "duplicate") {
      const srcPl = state.playlists.find((p) => p.id === $("#createPlaylistSourceSelect")?.value);
      if (srcPl && !$("#createPlaylistTitle").value.trim()) {
        $("#createPlaylistTitle").value = `${srcPl.title} (Copy)`.slice(0, 120);
      }
      syncDuplicateSourcePreview();
    }
  });
});

$("#createPlaylistSourceSelect")?.addEventListener("change", syncDuplicateSourcePreview);
$("#poolOriginSelect")?.addEventListener("change", () => {
  const origin = $("#poolOriginSelect").value;
  if ($("#poolGroupFilter")) {
    if (origin === "playlists") {
      const poolGroups = [...new Set(studioChannelPool.map((c) => c.group).filter(Boolean))].sort((a, b) => a.localeCompare(b));
      $("#poolGroupFilter").innerHTML = `<option value="">All Groups (${poolGroups.length})</option>` +
        poolGroups.map((g) => `<option value="${escapeHtml(g.toLowerCase())}">${escapeHtml(g)}</option>`).join("");
    }
    $("#poolGroupFilter").value = "";
  }
  renderStudioChannelPool();
});
$("#poolSearchInput")?.addEventListener("input", () => {
  clearTimeout(studioModalPoolFetchTimer);
  const delay = ($("#poolOriginSelect")?.value || "big") === "big" ? 260 : 0;
  studioModalPoolFetchTimer = setTimeout(() => renderStudioChannelPool(), delay);
});
$("#poolGroupFilter")?.addEventListener("change", () => renderStudioChannelPool());
$("#poolSelectVisibleBtn")?.addEventListener("click", () => {
  $$("#poolChannelList .studio-pool-cb").forEach((cb) => {
    if (!cb.checked) {
      cb.checked = true;
      cb.dispatchEvent(new Event("change"));
    }
  });
});
$("#poolClearBtn")?.addEventListener("click", () => {
  studioPoolSelectedMap.clear();
  $$("#poolChannelList .studio-pool-cb").forEach((cb) => { cb.checked = false; });
  updatePoolSelectionCount();
});
$$("[data-close-create-playlist]").forEach((btn) =>
  btn.addEventListener("click", () => $("#createPlaylistDialog")?.close())
);

$("#createPlaylistForm")?.addEventListener("submit", async (event) => {
  event.preventDefault();
  const mode = $("#createPlaylistMode").value;
  const targetPlaylistId = $("#createPlaylistTargetId").value;
  const submitBtn = $("#createPlaylistSubmitBtn");
  const errorEl = $("#createPlaylistError");
  errorEl.textContent = "";

  const prevText = submitBtn?.textContent || "Create Playlist";
  if (submitBtn) {
    submitBtn.disabled = true;
    submitBtn.textContent = "Working…";
  }

  try {
    const autoSyncEpg = $("#poolAutoSyncEpg")?.checked !== false;
    const selectedChannels = [...studioPoolSelectedMap.values()].map((ch) => ({
      title: ch.title,
      mediaUrl: ch.mediaUrl || ch.media_url,
      group: ch.group || ch.metadata?.group || "",
      tvgId: ch.tvgId || ch.metadata?.tvg_id || "",
      tvgLogo: ch.tvgLogo || ch.metadata?.tvg_logo || "",
      tvgChno: ch.tvgChno || ch.metadata?.tvg_chno || "",
      sourceId: ch.sourceId || ""
    }));

    // Case 1: Adding selected pool channels into an existing playlist
    if (targetPlaylistId) {
      if (!selectedChannels.length) throw new Error("Select at least one channel from the pool.");
      const res = await api("/api/v1/admin/channel-pool/add-to-playlists", {
        method: "POST",
        body: JSON.stringify({
          playlistIds: [targetPlaylistId],
          channels: selectedChannels,
          autoSyncEpg
        })
      });
      $("#createPlaylistDialog").close();
      const skipMsg = res.totalSkipped > 0 ? ` (${res.totalSkipped} duplicate${res.totalSkipped === 1 ? "" : "s"} skipped)` : "";
      const epgMsg = res.epgQueued ? " · EPG matching & rebuild started" : "";
      showToast(`Added ${res.totalAdded} channel${res.totalAdded === 1 ? "" : "s"}${skipMsg}${epgMsg}.`, "success");
      await loadPlaylists();
      return;
    }

    const title = $("#createPlaylistTitle").value.trim();
    if (!title) throw new Error("Please enter a playlist title.");
    const category = $("#createPlaylistCategory").value.trim() || "Live TV";
    const description = $("#createPlaylistDescription").value.trim() || null;
    const numbering_policy = $("#createPlaylistNumberingPolicy")?.value || "regional";

    if (mode === "duplicate") {
      const sourceId = $("#createPlaylistSourceSelect").value;
      if (!sourceId) throw new Error("Select a source playlist to duplicate.");
      const result = await api(`/api/v1/admin/playlists/${sourceId}/duplicate`, {
        method: "POST",
        body: JSON.stringify({ title, category, description, numbering_policy, is_published: true })
      });
      if (result?.playlist?.id) state.selectedStudioPlaylistId = result.playlist.id;
      $("#createPlaylistDialog").close();
      const copiedCount = Number(result?.copiedItems ?? result?.playlist?.playlist_items?.length ?? 0);
      const clearedNote = result?.clearedLegacyDuplicates ? ` (${result.clearedLegacyDuplicates} duplicate number${result.clearedLegacyDuplicates === 1 ? "" : "s"} cleared)` : "";
      showToast(`Created "${result?.playlist?.title || title}" with ${copiedCount} copied channel${copiedCount === 1 ? "" : "s"}${clearedNote}.`, "success");
      await loadPlaylists();
      return;
    }

    if (mode === "pool") {
      if (!selectedChannels.length) throw new Error("Select at least one channel from the channel pool.");
      const created = await api("/api/v1/admin/playlists", {
        method: "POST",
        body: JSON.stringify({
          title,
          category,
          description,
          numbering_policy,
          targetApp: "tv",
          is_published: true
        })
      });
      const newId = created?.playlist?.id;
      if (!newId) throw new Error("Failed to create playlist.");
      const res = await api("/api/v1/admin/channel-pool/add-to-playlists", {
        method: "POST",
        body: JSON.stringify({
          playlistIds: [newId],
          channels: selectedChannels,
          autoSyncEpg
        })
      });
      state.selectedStudioPlaylistId = newId;
      switchStudioTab("lineups");
      $("#createPlaylistDialog").close();
      const epgMsg = res.epgQueued ? " · EPG auto-matching & building in background" : "";
      showToast(`Created "${title}" with ${res.totalAdded} channel${res.totalAdded === 1 ? "" : "s"}${epgMsg}.`, "success");
      await loadPlaylists();
      return;
    }

    // Mode: Start Empty
    const created = await api("/api/v1/admin/playlists", {
      method: "POST",
      body: JSON.stringify({
        title,
        category,
        description,
        numbering_policy,
        targetApp: "tv",
        is_published: true
      })
    });
    if (created?.playlist?.id) state.selectedStudioPlaylistId = created.playlist.id;
    switchStudioTab("lineups");
    $("#createPlaylistDialog").close();
    showToast(`Created empty playlist "${title}".`, "success");
    await loadPlaylists();
  } catch (error) {
    errorEl.textContent = error.message;
  } finally {
    if (submitBtn) {
      submitBtn.disabled = false;
      submitBtn.textContent = prevText;
    }
  }
});

// ── Dedicated Big Source Channel Pool Tab & Manage Sources Modal ─────────────
const bigPoolState = {
  loadedOnce: false,
  page: 1,
  totalPages: 1,
  total: 0,
  filtered: 0,
  channels: [],
  sources: [],
  selectedMap: new Map(), // mediaUrl.toLowerCase() -> channel obj
  searchTimer: null,
  reqId: 0
};

function switchStudioTab(tab) {
  const activeTab = tab === "pool" || tab === "epg" ? tab : "lineups";
  $$("[data-studio-tab]").forEach((button) => {
    const active = button.dataset.studioTab === activeTab;
    button.classList.toggle("is-active", active);
    button.setAttribute("aria-selected", String(active));
    button.tabIndex = active ? 0 : -1;
  });
  if (!$("#studioView").classList.contains("hidden")) {
    const title = { lineups: "Lineups", pool: "Channel Pool", epg: "Guide" }[activeTab];
    $("#pageTitle").textContent = title;
    $("#bcCurrent").textContent = title;
    setActiveRailLink(activeTab === "epg" ? "epg" : "studio");
    operatorView = activeTab === "epg" ? "epg" : "studio";
    renderOperatorScope();
  }
  const revisedGuide = activeTab === "epg" && guidePilot();
  $("#studioView").classList.toggle("guide-pilot", revisedGuide);
  $("#guideDelivery")?.classList.toggle("hidden", !revisedGuide);
  if (activeTab === "epg") {
    $("#epgSyncMasterBtn span").textContent = revisedGuide ? "Refresh Master preview" : "Sync Master EPG";
    $("#epgSyncMasterBtn").title = revisedGuide ? "Review fresh listings from Master EPG" : "Sync this playlist from the Master EPG + configured pool feeds";
  }
  $("#studioLineupsPanel")?.classList.toggle("hidden", activeTab !== "lineups");
  $("#studioLineupActions")?.classList.toggle("hidden", activeTab === "epg");
  $("#studioBigPoolPanel")?.classList.toggle("hidden", activeTab !== "pool");
  $("#studioEpgPanel")?.classList.toggle("hidden", activeTab !== "epg");
  if (activeTab === "pool") {
    renderBigPoolTargetChips();
    if (!bigPoolState.loadedOnce) {
      loadBigPoolChannels({ page: 1 });
    }
  } else if (activeTab === "epg") {
    openEpgStudio();
  } else {
    renderPlaylists();
  }
}

$$("[data-studio-tab]").forEach((btn) =>
  btn.addEventListener("click", () => switchStudioTab(btn.dataset.studioTab))
);
$(".studio-subtabs")?.addEventListener("keydown", (event) => {
  const tabs = $$("[data-studio-tab]");
  const index = tabs.indexOf(event.target);
  if (index < 0) return;
  const target = {
    ArrowLeft: (index + tabs.length - 1) % tabs.length,
    ArrowRight: (index + 1) % tabs.length,
    Home: 0,
    End: tabs.length - 1
  }[event.key];
  if (target === undefined) return;
  event.preventDefault();
  switchStudioTab(tabs[target].dataset.studioTab);
  tabs[target].focus();
});

function getPlaylistMembershipMap() {
  const byUrl = new Map();
  (state.playlists || []).forEach((pl) => {
    (pl.playlist_items || []).forEach((it) => {
      const key = String(it.media_url || "").trim().toLowerCase();
      if (!key) return;
      const list = byUrl.get(key) || [];
      if (!list.includes(pl.title)) list.push(pl.title);
      byUrl.set(key, list);
    });
  });
  return byUrl;
}

function renderBigPoolTargetChips() {
  const host = $("#bigPoolTargetPlaylists");
  if (!host) return;
  const previouslyChecked = new Set($$("#bigPoolTargetPlaylists input:checked").map((el) => el.value));
  const pls = state.playlists || [];
  if (!pls.length) {
    host.innerHTML = `<span style="font-size:12px;color:var(--text-muted);">No playlists yet — use "+ New Playlist from Selection"</span>`;
    return;
  }
  host.innerHTML = pls.map((pl) => {
    const checked = previouslyChecked.size > 0
      ? previouslyChecked.has(pl.id)
      : pl.id === state.selectedStudioPlaylistId;
    return `
      <label class="studio-target-chip">
        <input type="checkbox" value="${escapeHtml(pl.id)}" ${checked ? "checked" : ""}>
        <span>${escapeHtml(pl.title)}</span>
      </label>
    `;
  }).join("");
}

function updateBigPoolBulkBar() {
  const count = bigPoolState.selectedMap.size;
  const bar = $("#bigPoolBulkBar");
  if (bar) bar.classList.toggle("hidden", count === 0);
  if ($("#bigPoolSelectedLabel")) {
    $("#bigPoolSelectedLabel").textContent = `${count} channel${count === 1 ? "" : "s"} selected`;
  }
  const addBtn = $("#bigPoolAddToPlaylistsBtn");
  if (addBtn) addBtn.disabled = count === 0 || (state.playlists || []).length === 0;
}

async function loadBigPoolChannels({ page = 1, refresh = false } = {}) {
  const tbody = $("#bigPoolTableBody");
  if (!tbody) return;
  const reqId = ++bigPoolState.reqId;
  bigPoolState.page = page;
  tbody.innerHTML = `<tr><td colspan="6" style="padding:36px;text-align:center;color:var(--text-muted);">${refresh ? "Refreshing Big Source M3U from upstream…" : "Loading Big Source channels…"}</td></tr>`;
  $("#bigPoolErrors")?.classList.add("hidden");

  try {
    const params = new URLSearchParams({
      page: String(page),
      limit: "100"
    });
    const sourceId = $("#bigPoolSourceSelect")?.value || "";
    const q = ($("#bigPoolSearchInput")?.value || "").trim();
    const group = $("#bigPoolGroupSelect")?.value || "";
    if (sourceId) params.set("sourceId", sourceId);
    if (q) params.set("q", q);
    if (group) params.set("group", group);
    if (refresh) params.set("refresh", "1");

    const data = await api(`/api/v1/admin/channel-pool/channels?${params.toString()}`);
    if (reqId !== bigPoolState.reqId) return;

    bigPoolState.loadedOnce = true;
    bigPoolState.channels = data.channels || [];
    bigPoolState.sources = data.sources || [];
    bigPoolState.total = Number(data.total || 0);
    bigPoolState.filtered = Number(data.filtered || 0);
    bigPoolState.page = Number(data.page || 1);
    bigPoolState.totalPages = Number(data.totalPages || 1);

    if ($("#bigPoolTotalBadge")) $("#bigPoolTotalBadge").textContent = `${bigPoolState.total.toLocaleString()} channels`;
    if ($("#studioTabPoolCount")) $("#studioTabPoolCount").textContent = bigPoolState.total.toLocaleString();
    if ($("#bigPoolSyncedMeta")) {
      $("#bigPoolSyncedMeta").textContent = data.lastSyncedAt
        ? `Cached ${new Date(data.lastSyncedAt).toLocaleTimeString([], { hour: "numeric", minute: "2-digit" })}`
        : "";
    }

    // Update source dropdown
    const srcSel = $("#bigPoolSourceSelect");
    if (srcSel && Array.isArray(data.sources)) {
      const prev = srcSel.value;
      srcSel.innerHTML = `<option value="">All Pool Sources (${data.sources.filter((s) => s.enabled).length})</option>` +
        data.sources.filter((s) => s.enabled).map((s) => `<option value="${escapeHtml(s.id)}">${escapeHtml(s.name)}</option>`).join("");
      srcSel.value = prev;
    }

    // Update group dropdown
    const grpSel = $("#bigPoolGroupSelect");
    if (grpSel && Array.isArray(data.groups)) {
      const prev = grpSel.value;
      grpSel.innerHTML = `<option value="">All Groups (${data.groups.length})</option>` +
        data.groups.map((g) => `<option value="${escapeHtml(g.name.toLowerCase())}">${escapeHtml(g.name)} (${g.count.toLocaleString()})</option>`).join("");
      grpSel.value = prev;
    }

    // Errors banner if any source failed
    const errEl = $("#bigPoolErrors");
    if (errEl && Array.isArray(data.errors) && data.errors.length) {
      errEl.textContent = `Source warning: ${data.errors.join(" · ")}`;
      errEl.classList.remove("hidden");
    }

    renderBigPoolTable();
  } catch (err) {
    if (reqId !== bigPoolState.reqId) return;
    tbody.innerHTML = `<tr><td colspan="6" style="padding:36px;text-align:center;color:var(--danger);">${escapeHtml(err.message || "Failed to load Big Source channel pool.")}</td></tr>`;
  }
}

function renderBigPoolTable() {
  const tbody = $("#bigPoolTableBody");
  if (!tbody) return;
  const items = bigPoolState.channels || [];
  const membership = getPlaylistMembershipMap();

  if (!items.length) {
    tbody.innerHTML = `<tr><td colspan="6" style="padding:36px;text-align:center;color:var(--text-muted);">No channels match your search or group filter.</td></tr>`;
  } else {
    tbody.innerHTML = items.map((ch) => {
      const key = String(ch.mediaUrl || "").toLowerCase();
      const checked = bigPoolState.selectedMap.has(key);
      const inPlaylists = membership.get(key) || [];
      return `
        <tr>
          <td><input type="checkbox" class="big-pool-cb" data-key="${escapeHtml(key)}" ${checked ? "checked" : ""}></td>
          <td>
            <div class="studio-channel-title">
              ${ch.tvgLogo ? `<img class="channel-logo-thumb" src="${escapeHtml(ch.tvgLogo)}" alt="" loading="lazy">` : `<span class="channel-logo-thumb" style="display:inline-grid;place-items:center;"><svg class="icon" style="width:14px;height:14px;color:var(--text-muted);"><use href="#icon-screens"/></svg></span>`}
              <span style="font-weight:600;color:var(--text-main);">${escapeHtml(ch.title)}</span>
            </div>
          </td>
          <td><span class="meta-pill">${escapeHtml(ch.group || "General")}</span></td>
          <td style="font-family:var(--font-mono);font-size:11.5px;color:var(--text-muted);">${escapeHtml(ch.tvgId || "—")}</td>
          <td>${inPlaylists.length ? inPlaylists.map((name) => `<span class="studio-badge published" style="margin-right:4px;">${escapeHtml(name)}</span>`).join("") : `<span style="color:var(--text-dim);font-size:11.5px;">Not added</span>`}</td>
          <td><button type="button" class="secondary small-btn big-pool-test" data-url="${escapeHtml(ch.mediaUrl)}" data-title="${escapeHtml(ch.title)}">Test</button></td>
        </tr>
      `;
    }).join("");

    const byKey = new Map(items.map((c) => [String(c.mediaUrl || "").toLowerCase(), c]));
    tbody.querySelectorAll(".big-pool-cb").forEach((cb) => {
      cb.addEventListener("change", () => {
        const key = cb.dataset.key;
        const ch = byKey.get(key);
        if (cb.checked && ch) bigPoolState.selectedMap.set(key, ch);
        else bigPoolState.selectedMap.delete(key);
        updateBigPoolBulkBar();
      });
    });
    tbody.querySelectorAll(".big-pool-test").forEach((btn) => {
      btn.addEventListener("click", () => previewStream(btn.dataset.url, btn.dataset.title, false));
    });
  }

  const checkAll = $("#bigPoolCheckAllPage");
  if (checkAll) {
    checkAll.checked = items.length > 0 && items.every((c) => bigPoolState.selectedMap.has(String(c.mediaUrl || "").toLowerCase()));
  }

  const startNum = bigPoolState.filtered === 0 ? 0 : ((bigPoolState.page - 1) * 100 + 1);
  const endNum = Math.min(bigPoolState.filtered, bigPoolState.page * 100);
  if ($("#bigPoolPagerInfo")) {
    $("#bigPoolPagerInfo").textContent = `Showing ${startNum.toLocaleString()}–${endNum.toLocaleString()} of ${bigPoolState.filtered.toLocaleString()} matching channels (${bigPoolState.total.toLocaleString()} total)`;
  }
  if ($("#bigPoolPageLabel")) {
    $("#bigPoolPageLabel").textContent = `Page ${bigPoolState.page} of ${bigPoolState.totalPages}`;
  }
  if ($("#bigPoolPrevBtn")) $("#bigPoolPrevBtn").disabled = bigPoolState.page <= 1;
  if ($("#bigPoolNextBtn")) $("#bigPoolNextBtn").disabled = bigPoolState.page >= bigPoolState.totalPages;
  updateBigPoolBulkBar();
}

$("#bigPoolSearchInput")?.addEventListener("input", () => {
  clearTimeout(bigPoolState.searchTimer);
  bigPoolState.searchTimer = setTimeout(() => loadBigPoolChannels({ page: 1 }), 250);
});
$("#bigPoolGroupSelect")?.addEventListener("change", () => loadBigPoolChannels({ page: 1 }));
$("#bigPoolSourceSelect")?.addEventListener("change", () => loadBigPoolChannels({ page: 1 }));
$("#bigPoolRefreshBtn")?.addEventListener("click", () => loadBigPoolChannels({ page: 1, refresh: true }));
$("#bigPoolPrevBtn")?.addEventListener("click", () => loadBigPoolChannels({ page: Math.max(1, bigPoolState.page - 1) }));
$("#bigPoolNextBtn")?.addEventListener("click", () => loadBigPoolChannels({ page: Math.min(bigPoolState.totalPages, bigPoolState.page + 1) }));
$("#bigPoolSelectPageBtn")?.addEventListener("click", () => {
  (bigPoolState.channels || []).forEach((ch) => bigPoolState.selectedMap.set(String(ch.mediaUrl || "").toLowerCase(), ch));
  renderBigPoolTable();
});
$("#bigPoolCheckAllPage")?.addEventListener("change", (e) => {
  const on = e.target.checked;
  (bigPoolState.channels || []).forEach((ch) => {
    const key = String(ch.mediaUrl || "").toLowerCase();
    if (on) bigPoolState.selectedMap.set(key, ch);
    else bigPoolState.selectedMap.delete(key);
  });
  renderBigPoolTable();
});
$("#bigPoolClearSelectionBtn")?.addEventListener("click", () => {
  bigPoolState.selectedMap.clear();
  renderBigPoolTable();
});

$("#bigPoolAddToPlaylistsBtn")?.addEventListener("click", async () => {
  const targetIds = $$("#bigPoolTargetPlaylists input:checked").map((el) => el.value);
  const selected = [...bigPoolState.selectedMap.values()];
  if (!selected.length) return showToast("Select at least one channel first.", "warning");
  if (!targetIds.length) return showToast("Check at least one target playlist.", "warning");

  const btn = $("#bigPoolAddToPlaylistsBtn");
  const prev = btn.textContent;
  btn.disabled = true;
  btn.textContent = "Adding…";
  try {
    const autoSyncEpg = $("#bigPoolAutoSyncEpg")?.checked !== false;
    const res = await api("/api/v1/admin/channel-pool/add-to-playlists", {
      method: "POST",
      body: JSON.stringify({
        playlistIds: targetIds,
        channels: selected,
        autoSyncEpg
      })
    });
    const skipNote = res.totalSkipped > 0 ? ` (${res.totalSkipped} duplicate${res.totalSkipped === 1 ? "" : "s"} skipped)` : "";
    const epgNote = res.epgQueued ? " · Smart EPG matching & rebuild running" : "";
    showToast(`Added ${res.totalAdded} channel${res.totalAdded === 1 ? "" : "s"} across ${targetIds.length} playlist${targetIds.length === 1 ? "" : "s"}${skipNote}${epgNote}.`, "success");
    bigPoolState.selectedMap.clear();
    await loadPlaylists();
    renderBigPoolTable();
  } catch (err) {
    showToast(err.message || "Failed to add channels.", "error");
  } finally {
    btn.disabled = false;
    btn.textContent = prev;
  }
});

$("#bigPoolCreateFromSelBtn")?.addEventListener("click", () => {
  const selected = [...bigPoolState.selectedMap.values()];
  if (!selected.length) return showToast("Select at least one channel first.", "warning");
  openCreatePlaylistDialog({ mode: "pool", preselectedChannels: selected });
});

// ── Manage Pool Sources Modal ────────────────────────────────────────────────
let poolSourcesDraft = [];

function renderPoolSourcesEditor() {
  const list = $("#poolSourcesEditorList");
  if (!list) return;
  if (!poolSourcesDraft.length) {
    list.innerHTML = `<div style="padding:20px;text-align:center;color:var(--text-muted);font-size:13px;">No external pool sources configured. Click "+ Add External Source" below.</div>`;
    return;
  }
  list.innerHTML = poolSourcesDraft.map((src, idx) => `
    <div class="pool-source-card" data-source-idx="${idx}">
      <div style="display:flex;justify-content:space-between;align-items:center;gap:10px;">
        <div style="display:flex;align-items:center;gap:10px;flex:1;">
          <input type="text" class="ps-name" value="${escapeHtml(src.name || "")}" placeholder="Source Name (e.g. Starlite Big Source)" required style="flex:1;">
          <label style="display:inline-flex;align-items:center;gap:6px;margin:0;font-size:12px;">
            <input type="checkbox" class="ps-enabled" ${src.enabled !== false ? "checked" : ""}> Enabled
          </label>
        </div>
        <button type="button" class="danger-button small-btn ps-remove" data-idx="${idx}" style="margin:0;">Remove</button>
      </div>
      <label style="margin:0;">M3U Source URL (HTTPS)
        <input type="url" class="ps-m3u" value="${escapeHtml(src.m3uUrl || "")}" placeholder="https://example.com/list.m3u8" required>
      </label>
      <label style="margin:0;">Big EPG XMLTV URLs (one per line, priority order — up to 6)
        <textarea class="ps-epg" rows="4" placeholder="https://epg.starlite.best/utc.xml.gz&#10;https://storage.cablerebel.com/eee/files/utc.xml.gz&#10;https://vcicio.github.io/US-EPG/merged_epg.xml.gz">${escapeHtml((src.epgUrls || []).join("\n"))}</textarea>
      </label>
      ${src.channelCount != null ? `<small style="color:var(--text-muted);">Cached: ${Number(src.channelCount).toLocaleString()} channels</small>` : ""}
    </div>
  `).join("");

  list.querySelectorAll(".ps-remove").forEach((btn) => {
    btn.addEventListener("click", () => {
      syncDraftFromPoolSourcesDom();
      poolSourcesDraft.splice(Number(btn.dataset.idx), 1);
      renderPoolSourcesEditor();
    });
  });
}

function syncDraftFromPoolSourcesDom() {
  poolSourcesDraft = $$("#poolSourcesEditorList .pool-source-card").map((card, i) => ({
    id: poolSourcesDraft[i]?.id || `source-${i + 1}-${Date.now().toString(36)}`,
    name: card.querySelector(".ps-name")?.value.trim() || "",
    m3uUrl: card.querySelector(".ps-m3u")?.value.trim() || "",
    epgUrls: (card.querySelector(".ps-epg")?.value || "").split(/[\r\n,]+/).map((u) => u.trim()).filter(Boolean),
    enabled: card.querySelector(".ps-enabled")?.checked !== false,
    channelCount: poolSourcesDraft[i]?.channelCount ?? null
  }));
}

async function openPoolSourcesModal() {
  const dialog = $("#poolSourcesDialog");
  if (!dialog) return;
  $("#poolSourcesError").textContent = "";
  $("#poolSourcesEditorList").innerHTML = `<div style="padding:20px;text-align:center;color:var(--text-muted);">Loading pool sources…</div>`;
  dialog.showModal();
  try {
    const data = await api("/api/v1/admin/channel-pool/sources");
    poolSourcesDraft = Array.isArray(data.sources) ? data.sources : [];
    renderPoolSourcesEditor();
  } catch (err) {
    $("#poolSourcesError").textContent = err.message || "Failed to load pool sources.";
  }
}

$("#openPoolSourcesBtn")?.addEventListener("click", openPoolSourcesModal);
$$("[data-close-pool-sources]").forEach((btn) =>
  btn.addEventListener("click", () => $("#poolSourcesDialog")?.close())
);
$("#addPoolSourceRowBtn")?.addEventListener("click", () => {
  syncDraftFromPoolSourcesDom();
  poolSourcesDraft.push({ id: `source-${Date.now().toString(36)}`, name: "", m3uUrl: "", epgUrls: [], enabled: true });
  renderPoolSourcesEditor();
});

$("#poolSourcesForm")?.addEventListener("submit", async (e) => {
  e.preventDefault();
  syncDraftFromPoolSourcesDom();
  const errEl = $("#poolSourcesError");
  const btn = $("#savePoolSourcesBtn");
  errEl.textContent = "";
  btn.disabled = true;
  btn.textContent = "Saving…";
  try {
    await api("/api/v1/admin/channel-pool/sources", {
      method: "PUT",
      body: JSON.stringify({ sources: poolSourcesDraft })
    });
    $("#poolSourcesDialog").close();
    showToast("Channel Pool & Big EPG sources saved.", "success");
    bigPoolState.loadedOnce = false;
    if (!$("#studioBigPoolPanel")?.classList.contains("hidden")) {
      loadBigPoolChannels({ page: 1, refresh: true });
    }
  } catch (err) {
    errEl.textContent = err.message || "Failed to save sources.";
  } finally {
    btn.disabled = false;
    btn.textContent = "Save Sources";
  }
});

document.addEventListener("click", (event) => {
  $$(".studio-actions-menu[open]").forEach((menu) => {
    if (!menu.contains(event.target)) menu.removeAttribute("open");
  });
});

async function deletePlaylist(id) {
  if (!confirm("Are you sure you want to delete this playlist?")) return;
  try {
    await api(`/api/v1/admin/playlists/${id}`, { method: "DELETE" });
    showToast("Playlist deleted.");
    loadPlaylists();
  } catch (error) {
    showToast(error.message);
  }
}


async function openBulkNumbering(playlistId) {
  const playlist = state.playlists.find((p) => p.id === playlistId);
  if (!playlist || playlistId !== state.selectedStudioPlaylistId) {
    showToast("Playlist selection changed. Select the playlist again.");
    return;
  }

  const existing = document.querySelector("dialog.bulk-numbering-dialog");
  if (existing?.open) {
    existing.focus();
    return;
  }
  existing?.remove();

  const initialPolicy = resolvePlaylistPolicyClient(playlist);
  const curatedPilot = pilot("broadcast") && initialPolicy === "curated";
  const dialog = document.createElement("dialog");
  dialog.className = "bulk-numbering-dialog";
  dialog.setAttribute("aria-labelledby", "bnDialogTitle");
  dialog.innerHTML = `
    <header class="bn-header">
      <div class="bn-header-main">
        <div class="bn-eyebrow-row">
          <span class="bn-eyebrow">PLAYLIST STUDIO · CHANNEL NUMBERING</span>
          <span id="bnPolicyBadge" class="playlist-policy-badge ${initialPolicy === "curated" ? "is-curated" : initialPolicy === "regional" ? "is-regional" : ""}">${escapeHtml(playlistPolicyLabel(initialPolicy))}</span>
        </div>
        <div class="bn-title-row">
          <h3 id="bnDialogTitle"></h3>
        </div>
        <p class="bn-subtitle">Review proposed channel numbers before saving. Only this playlist is affected; stream URLs &amp; EPG mappings are preserved.</p>
      </div>
      <div class="bn-header-right">
        <div class="bn-mode-switch" role="tablist" aria-label="Numbering scope">
          <button type="button" class="bn-mode-btn${curatedPilot ? " is-active" : ""}" data-mode="missing_only" role="tab" aria-selected="${curatedPilot}">${curatedPilot ? "Fill eligible blanks" : "Missing / Invalid Only"}</button>
          <button type="button" class="bn-mode-btn${curatedPilot ? "" : " is-active"}" data-mode="reorganize" role="tab" aria-selected="${!curatedPilot}" ${curatedPilot ? "hidden" : ""}>Full Reorganize</button>
        </div>
        <button type="button" data-cancel aria-label="Close preview" class="bn-close">×</button>
      </div>
    </header>
    <div class="bn-summary" data-summary></div>
    <details class="bn-tiers-details" data-tiers-details>
      <summary>
        <span>Tier Utilization &amp; Quick Filter</span>
        <span class="bn-tiers-chevron">▾</span>
      </summary>
      <div class="bn-tiers-grid" data-tiers-grid></div>
    </details>
    <div class="bn-tools">
      <div class="bn-search-wrap">
        <input data-search type="search" placeholder="Search channel, callsign, number, market, or group…" aria-label="Search preview">
      </div>
      <select data-filter aria-label="Filter preview">
        <option value="all">All channels</option>
        <option value="change">Proposed changes</option>
        <option value="review">Needs review</option>
        <option value="conflict">Conflicts</option>
        <option value="manual">Manual / locked</option>
        <option value="unchanged">Unchanged</option>
        <option value="protected">Protected / Radio</option>
      </select>
      <button type="button" data-reset-edits class="bn-tool-btn" disabled>Reset edits</button>
      <button type="button" data-preview class="bn-tool-btn">Refresh preview</button>
    </div>
    <div class="bn-status-bar" data-status-bar role="status" aria-live="polite">
      <span data-status>Calculating proposed channel order…</span>
      <span class="bn-sync-pill" data-sync-pill>Loading…</span>
    </div>
    <div class="bn-scroll" data-rows></div>
    <footer class="bn-footer">
      <div class="bn-footer-left">
        <div class="bn-footer-note" data-footer-note><strong>Preview only</strong> — existing assignments remain unchanged until you click Approve &amp; apply.</div>
        <label class="bn-ack-label hidden" data-ack-wrap>
          <input type="checkbox" id="bnAckReview">
          <span data-ack-text>Keep unresolved review channels unchanged</span>
        </label>
      </div>
      <div class="bn-actions">
        <button type="button" class="secondary" data-cancel>Cancel</button>
        <button type="button" class="primary" data-apply disabled>Approve &amp; apply</button>
      </div>
    </footer>`;

  dialog.querySelector("#bnDialogTitle").textContent = "Auto Number — " + playlist.title;
  document.body.append(dialog);

  const statusBar = dialog.querySelector("[data-status-bar]");
  const statusEl = dialog.querySelector("[data-status]");
  const syncPill = dialog.querySelector("[data-sync-pill]");
  const summaryEl = dialog.querySelector("[data-summary]");
  const tiersGrid = dialog.querySelector("[data-tiers-grid]");
  const rowsWrap = dialog.querySelector("[data-rows]");
  const applyBtn = dialog.querySelector("[data-apply]");
  const previewBtn = dialog.querySelector("[data-preview]");
  const resetEditsBtn = dialog.querySelector("[data-reset-edits]");
  const searchInput = dialog.querySelector("[data-search]");
  const filterSelect = dialog.querySelector("[data-filter]");
  const ackWrap = dialog.querySelector("[data-ack-wrap]");
  const ackCheckbox = dialog.querySelector("#bnAckReview");
  const ackText = dialog.querySelector("[data-ack-text]");
  const footerNote = dialog.querySelector("[data-footer-note]");
  const modeButtons = [...dialog.querySelectorAll(".bn-mode-btn")];

  const overrides = Object.create(null);
  const lockOverrides = Object.create(null);
  const metaOverrides = Object.create(null);
  let planMode = curatedPilot ? "missing_only" : "reorganize";
  let activeTierFilter = "";
  let token = null;
  let busy = false;
  let requestSeq = 0;
  let refreshTimer = null;
  let lastData = null;

  const endpoint = "/api/v1/admin/playlists/" + encodeURIComponent(playlistId) + "/bulk-numbering";

  const hasLocalEdits = () =>
    Object.keys(overrides).length > 0 ||
    Object.keys(lockOverrides).length > 0 ||
    Object.keys(metaOverrides).length > 0;

  const initialsFor = (title) => {
    const words = String(title || "?").trim().split(/\s+/).filter(Boolean);
    if (!words.length) return "?";
    return words.slice(0, 2).map((w) => w[0]?.toUpperCase() || "").join("") || "?";
  };

  function updateApplyState() {
    resetEditsBtn.disabled = busy || !hasLocalEdits();
    if (!lastData || busy || !token || lastData.protected === true) {
      applyBtn.disabled = true;
      return;
    }
    const reviewCount = Number(lastData.review ?? lastData.plan?.filter((r) => r.status === "review").length ?? 0);
    const conflictCount = Number(lastData.conflicts || 0);
    const changeCount = Number(lastData.changes || 0);
    const needsAck = reviewCount > 0 && !ackCheckbox.checked;
    applyBtn.disabled = conflictCount > 0 || changeCount === 0 || needsAck;
  }

  function filterRows() {
    const q = searchInput.value.trim().toLowerCase();
    const statusFilter = filterSelect.value || "all";
    let visible = 0;
    const allRows = rowsWrap.querySelectorAll("tbody tr");
    allRows.forEach((tr) => {
      const statusOk =
        statusFilter === "all" ||
        tr.dataset.status === statusFilter ||
        (statusFilter === "manual" && (tr.dataset.status === "manual" || tr.dataset.locked === "true"));
      const tierOk = !activeTierFilter || tr.dataset.tierId === activeTierFilter;
      const qOk = !q || (tr.dataset.search || "").includes(q);
      const show = statusOk && tierOk && qOk;
      tr.hidden = !show;
      if (show) visible++;
    });
    const emptyEl = rowsWrap.querySelector(".bn-empty");
    if (emptyEl) emptyEl.hidden = visible > 0 || allRows.length === 0;
    summaryEl.querySelectorAll(".bn-stat").forEach((btn) => {
      btn.classList.toggle("is-active", btn.dataset.filterKey === statusFilter);
    });
    tiersGrid.querySelectorAll(".bn-tier-chip").forEach((btn) => {
      btn.classList.toggle("is-active", Boolean(activeTierFilter) && btn.dataset.tierId === activeTierFilter);
    });
  }

  function scheduleRefresh(delayMs = 400) {
    token = null;
    updateApplyState();
    clearTimeout(refreshTimer);
    syncPill.textContent = "Pending recalculate…";
    if (delayMs <= 0) {
      refresh();
    } else {
      refreshTimer = setTimeout(refresh, delayMs);
    }
  }

  function captureFocusState() {
    const active = document.activeElement;
    if (!active || !rowsWrap.contains(active) || !active.dataset?.rowId || !active.dataset?.control) return null;
    return {
      rowId: active.dataset.rowId,
      control: active.dataset.control,
      selStart: typeof active.selectionStart === "number" ? active.selectionStart : null,
      selEnd: typeof active.selectionEnd === "number" ? active.selectionEnd : null
    };
  }

  function restoreFocusState(focusInfo) {
    if (!focusInfo) return;
    const esc = typeof CSS !== "undefined" && typeof CSS.escape === "function"
      ? CSS.escape
      : (v) => String(v).replace(/["\\]/g, "\\$&");
    const target = rowsWrap.querySelector(
      `[data-row-id="${esc(focusInfo.rowId)}"][data-control="${esc(focusInfo.control)}"]`
    );
    if (!target) return;
    target.focus({ preventScroll: true });
    if (focusInfo.selStart !== null && typeof target.setSelectionRange === "function") {
      try {
        target.setSelectionRange(focusInfo.selStart, focusInfo.selEnd ?? focusInfo.selStart);
      } catch {
        // Ignore non-text selection errors (e.g. number input)
      }
    }
  }

  function renderPlan(data) {
    const prevScroll = rowsWrap.scrollTop;
    const focusInfo = captureFocusState();

    const policyBadge = dialog.querySelector("#bnPolicyBadge");
    if (policyBadge && data.numberingPolicy) {
      policyBadge.className = `playlist-policy-badge ${data.numberingPolicy === "curated" ? "is-curated" : data.numberingPolicy === "regional" ? "is-regional" : ""}`;
      policyBadge.textContent = playlistPolicyLabel(data.numberingPolicy);
    }

    const reviewCount = Number(data.review ?? data.plan.filter((r) => r.status === "review").length);
    const manualCount = data.plan.filter((r) => r.status === "manual" || r.locked === true).length;
    const protectedCount = data.plan.filter((r) => r.status === "protected" || r.isRadio === true).length;

    summaryEl.replaceChildren();
    const kpis = [
      ["all", "Total channels", data.channelCount, ""],
      ["change", "Will change", data.changes, "is-change"],
      ["review", "Needs review", reviewCount, "is-review"],
      ["conflict", "Conflicts", data.conflicts, "is-conflict"],
      ["manual", "Manual / locked", manualCount, "is-manual"],
      ["protected", "Protected / Radio", protectedCount, ""]
    ];
    for (const [key, label, value, tone] of kpis) {
      const stat = document.createElement("button");
      stat.type = "button";
      stat.className = `bn-stat ${tone}`.trim();
      stat.dataset.filterKey = key;
      const strong = document.createElement("strong");
      strong.textContent = String(value);
      const small = document.createElement("small");
      small.textContent = label;
      stat.append(strong, small);
      stat.addEventListener("click", () => {
        filterSelect.value = filterSelect.value === key && key !== "all" ? "all" : key;
        filterRows();
      });
      summaryEl.append(stat);
    }

    tiersGrid.replaceChildren();
    if (Array.isArray(data.tiers)) {
      for (const tier of data.tiers) {
        const chip = document.createElement("button");
        chip.type = "button";
        chip.className = "bn-tier-chip";
        chip.dataset.tierId = tier.id;
        chip.title = `${tier.label} (${tier.rangeLabel}) — click to filter`;
        const pct = Math.min(100, Math.max(0, Number(tier.percentage || 0)));
        const barTone = tier.used >= tier.capacity ? "is-full" : pct >= 80 ? "is-high" : "";
        chip.innerHTML = `
          <div class="bn-tier-top">
            <span>${escapeHtml(tier.shortLabel || tier.label)}</span>
            <span class="bn-tier-count">${escapeHtml(tier.rangeLabel)} · ${tier.used}/${tier.capacity}</span>
          </div>
          <div class="bn-tier-bar"><span class="${barTone}" style="width:${pct}%"></span></div>
        `;
        chip.addEventListener("click", () => {
          activeTierFilter = activeTierFilter === tier.id ? "" : tier.id;
          filterRows();
        });
        tiersGrid.append(chip);
      }
    }

    const statusLabels = {
      change: "Will change",
      review: "Needs review",
      protected: "Protected",
      conflict: "Conflict",
      unchanged: "Unchanged",
      manual: "Manual"
    };

    rowsWrap.innerHTML = `
      <table class="bn-table">
        <thead>
          <tr>
            <th class="col-channel">Channel</th>
            <th class="col-diff">Number Diff</th>
            <th class="col-controls">Lock &amp; Override</th>
            <th class="col-status">Status &amp; Reason</th>
          </tr>
        </thead>
        <tbody></tbody>
      </table>
      <div class="bn-empty" hidden>No channels match the current search or filter.</div>
    `;
    const tbody = rowsWrap.querySelector("tbody");

    for (const row of data.plan) {
      const tr = document.createElement("tr");
      tr.dataset.status = row.status;
      tr.dataset.locked = row.locked ? "true" : "false";
      tr.dataset.tierId = row.tierId || "";
      tr.dataset.search = [row.title, row.group, row.callsign, row.market, row.category, row.networkFamily, row.old, row.proposed, row.reason]
        .filter(Boolean)
        .join(" ")
        .toLowerCase();
      if (row.status === "conflict") tr.classList.add("is-row-conflict");
      else if (row.status === "review") tr.classList.add("is-row-review");

      // Col 1: Channel identity
      const chTd = document.createElement("td");
      const wrap = document.createElement("div");
      wrap.className = "bn-ch-wrap";

      const logoBox = document.createElement("div");
      logoBox.className = "bn-ch-logo";
      if (row.logo && /^https?:\/\//i.test(row.logo)) {
        const img = document.createElement("img");
        img.src = row.logo;
        img.alt = "";
        img.width = 28;
        img.height = 28;
        img.loading = "lazy";
        img.style.cssText = "width:100%;height:100%;max-width:32px;max-height:32px;object-fit:contain;display:block;";
        img.addEventListener("error", () => {
          logoBox.replaceChildren();
          logoBox.textContent = initialsFor(row.title);
        });
        logoBox.append(img);
      } else {
        logoBox.textContent = initialsFor(row.title);
      }

      const info = document.createElement("div");
      info.className = "bn-ch-info";
      const nameDiv = document.createElement("div");
      nameDiv.className = "bn-channel";
      nameDiv.textContent = row.title;

      const tags = document.createElement("div");
      tags.className = "bn-meta-tags";
      const addTag = (text, cls = "") => {
        if (!text) return;
        const span = document.createElement("span");
        span.className = `bn-tag ${cls}`.trim();
        span.textContent = text;
        tags.append(span);
      };
      addTag(row.group || "Unclassified");
      if (row.callsign) addTag(row.callsign, "is-callsign");
      if (row.market) addTag(row.market, "is-market");
      if (row.networkFamily) addTag(row.networkFamily);
      else if (row.category) addTag(row.category);

      info.append(nameDiv, tags);
      wrap.append(logoBox, info);
      chTd.append(wrap);
      tr.append(chTd);

      // Col 2: Number diff
      const diffTd = document.createElement("td");
      const diffBox = document.createElement("div");
      diffBox.className = "bn-diff-box";
      const oldSpan = document.createElement("span");
      oldSpan.className = "bn-num-old";
      oldSpan.textContent = row.old || "—";
      const arrow = document.createElement("span");
      arrow.className = "bn-num-arrow";
      arrow.textContent = "→";
      const newSpan = document.createElement("span");
      const newCls = ["bn-num-new"];
      if (row.status === "conflict") newCls.push("is-conflict");
      else if (row.status === "manual") newCls.push("is-manual");
      else if (row.old !== row.proposed) newCls.push("is-changed");
      newSpan.className = newCls.join(" ");
      newSpan.textContent = row.proposed || "—";
      diffBox.append(oldSpan, arrow, newSpan);
      diffTd.append(diffBox);
      tr.append(diffTd);

      // Col 3: Lock, override, quick-classify & suggestion chips
      const ctrlTd = document.createElement("td");
      const stack = document.createElement("div");
      stack.className = "bn-controls-stack";

      const primary = document.createElement("div");
      primary.className = "bn-controls-primary";

      const lockBtn = document.createElement("button");
      lockBtn.type = "button";
      lockBtn.className = `bn-lock-btn${row.locked ? " is-locked" : ""}`;
      lockBtn.dataset.rowId = row.id;
      lockBtn.dataset.control = "lock";
      lockBtn.disabled = data.protected === true || row.isRadio === true || (data.preserveExisting === true && Boolean(row.old));
      lockBtn.title = row.locked ? "Unlock channel for automatic numbering" : "Lock channel number";
      lockBtn.textContent = row.locked ? "🔒 Locked" : "🔓 Auto";
      lockBtn.addEventListener("click", () => {
        lockOverrides[row.id] = !row.locked;
        scheduleRefresh(0);
      });

      const overrideInput = document.createElement("input");
      overrideInput.type = "text";
      overrideInput.inputMode = "numeric";
      overrideInput.maxLength = 4;
      overrideInput.className = `bn-override-input${overrides[row.id] ? " has-value" : ""}`;
      overrideInput.dataset.rowId = row.id;
      overrideInput.dataset.control = "override";
      overrideInput.setAttribute("aria-label", "Override number for " + row.title);
      overrideInput.placeholder = "Auto";
      overrideInput.value = overrides[row.id] || "";
      overrideInput.disabled = data.protected === true || row.isRadio === true || (data.preserveExisting === true && Boolean(row.old));
      overrideInput.addEventListener("input", () => {
        const val = overrideInput.value.trim();
        if (val) overrides[row.id] = val;
        else delete overrides[row.id];
        overrideInput.classList.toggle("has-value", Boolean(val));
        scheduleRefresh(400);
      });

      primary.append(lockBtn, overrideInput);

      if (overrides[row.id]) {
        const clearBtn = document.createElement("button");
        clearBtn.type = "button";
        clearBtn.className = "bn-clear-override";
        clearBtn.title = "Clear manual override";
        clearBtn.textContent = "✕";
        clearBtn.addEventListener("click", () => {
          delete overrides[row.id];
          scheduleRefresh(0);
        });
        primary.append(clearBtn);
      }

      stack.append(primary);

      const currentMetaOv = metaOverrides[row.id];
      if (!data.protected && !row.isRadio && (row.status === "review" || row.status === "conflict" || currentMetaOv)) {
        const quick = document.createElement("div");
        quick.className = "bn-quick-classify";

        const catSel = document.createElement("select");
        catSel.className = "bn-quick-select";
        catSel.dataset.rowId = row.id;
        catSel.dataset.control = "cat";
        catSel.setAttribute("aria-label", "Category override for " + row.title);
        for (const [val, lbl] of [
          ["", "Category…"],
          ["local", "Local"],
          ["entertainment", "Entertainment"],
          ["latino", "Latino"],
          ["international", "International"],
          ["sports", "Sports"],
          ["kids", "Kids"],
          ["news", "News & Weather"],
          ["premium", "Premium"],
          ["music", "Music"]
        ]) {
          const opt = document.createElement("option");
          opt.value = val;
          opt.textContent = lbl;
          catSel.append(opt);
        }
        catSel.value = currentMetaOv?.numbering_category ?? "";

        const mktSel = document.createElement("select");
        mktSel.className = "bn-quick-select";
        mktSel.dataset.rowId = row.id;
        mktSel.dataset.control = "mkt";
        mktSel.setAttribute("aria-label", "Market override for " + row.title);
        for (const [val, lbl] of [
          ["", "Market…"],
          ["MCO", "Orlando (MCO)"],
          ["PR", "Puerto Rico (PR)"],
          ["TPA", "Tampa Bay (TPA)"],
          ["MIA", "Miami (MIA)"],
          ["ATL", "Atlanta (ATL)"],
          ["RIC", "Richmond (RIC)"]
        ]) {
          const opt = document.createElement("option");
          opt.value = val;
          opt.textContent = lbl;
          mktSel.append(opt);
        }
        mktSel.value = currentMetaOv?.market_code ?? "";

        const otaInput = document.createElement("input");
        otaInput.type = "number";
        otaInput.min = "1";
        otaInput.max = "99";
        otaInput.className = "bn-quick-ota";
        otaInput.dataset.rowId = row.id;
        otaInput.dataset.control = "ota";
        otaInput.placeholder = "OTA";
        otaInput.title = "OTA major channel (1–99)";
        otaInput.setAttribute("aria-label", "OTA major channel for " + row.title);
        otaInput.value = currentMetaOv?.ota_major_channel ?? "";

        const updateMetaOverride = (delay) => {
          const nextOv = {};
          if (catSel.value) nextOv.numbering_category = catSel.value;
          if (mktSel.value) nextOv.market_code = mktSel.value;
          if (otaInput.value.trim()) nextOv.ota_major_channel = otaInput.value.trim();
          if (Object.keys(nextOv).length) metaOverrides[row.id] = nextOv;
          else delete metaOverrides[row.id];
          scheduleRefresh(delay);
        };

        catSel.addEventListener("change", () => updateMetaOverride(0));
        mktSel.addEventListener("change", () => updateMetaOverride(0));
        otaInput.addEventListener("input", () => updateMetaOverride(450));

        quick.append(catSel, mktSel, otaInput);
        stack.append(quick);
      }

      if (!data.protected && Array.isArray(row.suggestions) && row.suggestions.length > 0) {
        const sugBox = document.createElement("div");
        sugBox.className = "bn-suggestions";
        const lbl = document.createElement("span");
        lbl.className = "bn-suggest-label";
        lbl.textContent = "Free:";
        sugBox.append(lbl);
        for (const num of row.suggestions) {
          const chip = document.createElement("button");
          chip.type = "button";
          chip.className = "bn-suggest-chip";
          chip.textContent = num;
          chip.title = "Assign " + num;
          chip.addEventListener("click", () => {
            overrides[row.id] = num;
            scheduleRefresh(0);
          });
          sugBox.append(chip);
        }
        stack.append(sugBox);
      }

      ctrlTd.append(stack);
      tr.append(ctrlTd);

      // Col 4: Status pill & explanation
      const infoTd = document.createElement("td");
      const pill = document.createElement("span");
      pill.className = `bn-pill is-${row.status}`;
      pill.textContent = statusLabels[row.status] || row.status;
      infoTd.append(pill);
      if (row.reason) {
        const reason = document.createElement("small");
        reason.className = "bn-reason";
        reason.textContent = row.reason.replace(/^Invalid (?:local|automatic) assignment:\s*/i, "");
        reason.title = row.reason;
        infoTd.append(reason);
      }
      tr.append(infoTd);

      tbody.append(tr);
    }

    rowsWrap.scrollTop = prevScroll;
    restoreFocusState(focusInfo);
    filterRows();
  }

  async function refresh() {
    clearTimeout(refreshTimer);
    const seq = ++requestSeq;
    busy = true;
    token = null;
    statusBar.classList.remove("is-error");
    syncPill.textContent = "Recalculating…";
    statusEl.textContent = "Calculating proposed channel order…";
    updateApplyState();
    modeButtons.forEach((btn) => {
      btn.disabled = true;
    });
    previewBtn.disabled = true;
    try {
      const data = await api(endpoint, {
        method: "POST",
        body: JSON.stringify({ planMode, overrides, lockOverrides, metaOverrides })
      });
      if (seq !== requestSeq || !dialog.open) return;
      if (data.playlistId !== playlistId || state.selectedStudioPlaylistId !== playlistId || !Array.isArray(data.plan) || data.plan.length !== data.channelCount) {
        rowsWrap.replaceChildren();
        throw new Error("Playlist scope mismatch. Close the preview and select the intended playlist again.");
      }
      const expectedIds = new Set((playlist.playlist_items || []).map((item) => String(item.id)));
      const returnedIds = new Set(data.plan.map((row) => String(row.id)));
      if (expectedIds.size !== returnedIds.size || returnedIds.size !== data.plan.length || [...returnedIds].some((id) => !expectedIds.has(id))) {
        rowsWrap.replaceChildren();
        throw new Error("Playlist membership changed or does not match the selected lineup. Close the preview and reload playlists.");
      }
      lastData = data;
      token = data.token;
      renderPlan(data);

      const reviewCount = Number(data.review ?? data.plan.filter((r) => r.status === "review").length);
      if (data.protected === true) {
        statusEl.textContent = `${data.channelCount} channels · ${playlistPolicyLabel(data.numberingPolicy)} policy protects bulk auto-numbering.`;
        syncPill.textContent = "Protected";
        ackWrap.classList.add("hidden");
        ackCheckbox.checked = false;
        footerNote.innerHTML = `<strong>Protected lineup</strong> — switch Numbering Policy in Playlist Settings to enable bulk numbering.`;
      } else {
        statusEl.textContent = `${data.channelCount} channels · ${data.changes} update${data.changes === 1 ? "" : "s"} · ${data.conflicts} conflict${data.conflicts === 1 ? "" : "s"} · ${reviewCount} need review`;
        syncPill.textContent = data.conflicts > 0 ? "Resolve conflicts" : "Preview ready";
        if (reviewCount > 0) {
          ackText.textContent = `Keep ${reviewCount} unresolved review channel${reviewCount === 1 ? "" : "s"} unchanged`;
          ackWrap.classList.remove("hidden");
        } else {
          ackWrap.classList.add("hidden");
          ackCheckbox.checked = false;
        }
        if (data.conflicts > 0) {
          footerNote.innerHTML = `<strong>Resolve ${data.conflicts} conflict${data.conflicts === 1 ? "" : "s"}</strong> using overrides or Free chips before approving.`;
        } else if (data.changes === 0) {
          footerNote.innerHTML = `<strong>No changes pending</strong> — channels match the current numbering rules.`;
        } else {
          footerNote.innerHTML = `Ready to apply <strong>${data.changes} update${data.changes === 1 ? "" : "s"}</strong> to “${escapeHtml(playlist.title)}”.`;
        }
      }
      applyBtn.textContent = data.changes ? `Approve & apply (${data.changes})` : "Approve & apply";
    } catch (err) {
      if (seq !== requestSeq || !dialog.open) return;
      statusBar.classList.add("is-error");
      syncPill.textContent = "Error";
      statusEl.textContent = err.message;
    } finally {
      if (seq === requestSeq) {
        busy = false;
        previewBtn.disabled = false;
        modeButtons.forEach((btn) => {
          btn.disabled = false;
          const active = btn.dataset.mode === planMode;
          btn.classList.toggle("is-active", active);
          btn.setAttribute("aria-selected", active ? "true" : "false");
        });
        updateApplyState();
      }
    }
  }

  dialog.addEventListener("close", () => {
    clearTimeout(refreshTimer);
    dialog.remove();
  }, { once: true });
  dialog.addEventListener("cancel", (event) => {
    if (busy) event.preventDefault();
  });
  dialog.querySelectorAll("[data-cancel]").forEach((btn) => {
    btn.addEventListener("click", () => {
      if (!busy) dialog.close();
    });
  });

  modeButtons.forEach((btn) => {
    btn.addEventListener("click", () => {
      if (busy || btn.dataset.mode === planMode) return;
      planMode = btn.dataset.mode;
      ackCheckbox.checked = false;
      modeButtons.forEach((b) => {
        const active = b === btn;
        b.classList.toggle("is-active", active);
        b.setAttribute("aria-selected", active ? "true" : "false");
      });
      scheduleRefresh(0);
    });
  });

  searchInput.addEventListener("input", filterRows);
  filterSelect.addEventListener("change", filterRows);
  ackCheckbox.addEventListener("change", updateApplyState);
  previewBtn.addEventListener("click", () => scheduleRefresh(0));
  resetEditsBtn.addEventListener("click", () => {
    for (const k of Object.keys(overrides)) delete overrides[k];
    for (const k of Object.keys(lockOverrides)) delete lockOverrides[k];
    for (const k of Object.keys(metaOverrides)) delete metaOverrides[k];
    ackCheckbox.checked = false;
    scheduleRefresh(0);
  });

  applyBtn.addEventListener("click", async () => {
    if (!token || busy || !lastData || state.selectedStudioPlaylistId !== playlistId) return;
    const reviewCount = Number(lastData.review ?? 0);
    if (reviewCount > 0 && !ackCheckbox.checked) {
      showToast("Confirm keeping unresolved review channels unchanged first.", "warning");
      return;
    }
    if (!confirm(`Apply exactly the previewed channel numbers to “${playlist.title}” only?`)) return;

    const expectedSnapshot = new Map(
      lastData.plan
        .filter((r) => /^[1-9]\d{3}$/.test(r.proposed) && r.status !== "protected" && !r.isRadio)
        .map((r) => [String(r.id), String(r.proposed)])
    );

    busy = true;
    updateApplyState();
    previewBtn.disabled = true;
    modeButtons.forEach((b) => { b.disabled = true; });
    statusBar.classList.remove("is-error");
    syncPill.textContent = "Applying…";
    statusEl.textContent = "Applying approved channel numbers atomically…";

    try {
      const result = await api(endpoint, {
        method: "POST",
        body: JSON.stringify({
          planMode,
          overrides,
          lockOverrides,
          metaOverrides,
          token,
          apply: true,
          acknowledgeReview: ackCheckbox.checked
        })
      });
      dialog.close();
      showToast(`${result.updated} channel number${result.updated === 1 ? "" : "s"} updated.`, "success");
      await loadPlaylists();
    } catch (err) {
      if (err.status == null || err.status >= 500) {
        statusEl.textContent = "Verifying whether channel numbers already saved on server…";
        syncPill.textContent = "Verifying…";
        try {
          await loadPlaylists();
          const refreshed = state.playlists.find((p) => p.id === playlistId);
          if (refreshed && expectedSnapshot.size > 0) {
            const byId = new Map((refreshed.playlist_items || []).map((it) => [String(it.id), String(it.metadata?.tvg_chno || it.metadata?.tvgChno || "").trim()]));
            const allMatched = [...expectedSnapshot.entries()].every(([id, expectedNum]) => byId.get(id) === expectedNum);
            if (allMatched) {
              dialog.close();
              showToast("Channel numbers were saved successfully.", "success");
              return;
            }
          }
        } catch {
          // Fall through to showing original error
        }
      }
      token = null;
      statusBar.classList.add("is-error");
      syncPill.textContent = "Failed";
      statusEl.textContent = `${err.message} Refresh preview before retrying.`;
    } finally {
      if (dialog.isConnected) {
        busy = false;
        previewBtn.disabled = false;
        modeButtons.forEach((b) => { b.disabled = false; });
        updateApplyState();
      }
    }
  });

  dialog.showModal();
  await refresh();
}

function openPlaylistItemDialog(playlistId = $("#playlistId").value, itemId = null) {
  if (!playlistId) return;
  const playlist = state.playlists.find((entry) => entry.id === playlistId);
  const item = playlist?.playlist_items?.find((entry) => entry.id === itemId);
  const metadata = item?.metadata || {};
  const policy = resolvePlaylistPolicyClient(playlist);

  $("#itemPlaylistId").value = playlistId;
  $("#itemId").value = item?.id || "";
  $("#itemTitle").value = item?.title || "";
  if ($("#itemCallsign")) $("#itemCallsign").value = metadata.callsign || "";
  $("#itemTvgId").value = metadata.tvg_id || "";
  $("#itemTvgChno").value = metadata.tvg_chno || metadata.tvgChno || "";

  const modeSelect = $("#itemNumberingMode");
  const preserveOpt = modeSelect?.querySelector('option[value="preserve"]');
  if (preserveOpt) preserveOpt.disabled = !item;

  let initialMode = "auto";
  if (item) {
    if (metadata.number_locked === true || metadata.numbering_mode === "manual") initialMode = "manual";
    else if (metadata.numbering_mode === "auto") initialMode = "auto";
    else initialMode = "preserve";
  } else {
    initialMode = policy === "regional" ? "auto" : "manual";
  }
  if (modeSelect) modeSelect.value = initialMode;

  $("#itemNumberingCategory").value = metadata.numbering_category || "";
  $("#itemMarketCode").value = metadata.market_code || "";
  $("#itemOtaMajor").value = metadata.ota_major_channel || "";
  $("#itemNumberingReset").checked = false;
  $("#itemNetworkFamily").value = metadata.network_family || "";
  $("#itemOtaMinor").value = metadata.ota_minor_channel || "";
  syncItemNumberingMode();
  $("#itemGroup").value = metadata.group || "";
  $("#itemMediaUrl").value = item?.media_url || "";
  $("#itemTvgLogo").value = metadata.tvg_logo || "";
  $("#itemHidden").checked = metadata.hidden === true;
  $("#itemPosition").value = String(item?.position || (playlist?.playlist_items?.length || 0) + 1);
  $("#playlistItemDialogTitle").textContent = item ? "Edit channel" : "Add channel to playlist";
  $("#deleteCurrentChannel").classList.toggle("hidden", !item);
  $("#itemError").textContent = "";
  $("#playlistItemDialog").showModal();
  scheduleNumberPreview();
}

function syncItemNumberingMode() {
  const mode = $("#itemNumberingMode").value;
  const manual = mode === "manual";
  $("#itemTvgChno").readOnly = !manual;
  $("#itemNumberingReset").disabled = mode !== "auto";
  if (mode !== "auto") $("#itemNumberingReset").checked = false;
}
let numberPreviewVersion = 0;
let numberPreviewTimer;
let numberPreviewValue = null;
let numberPreviewError = null;
function itemNumberingMetadata() {
  const mode = $("#itemNumberingMode").value;
  return {
    tvg_chno: $("#itemTvgChno").value || null,
    ...(mode !== "preserve" ? { numbering_mode: mode } : {}),
    numbering_category: $("#itemNumberingCategory").value || null,
    market_code: $("#itemMarketCode").value || null,
    ota_major_channel: $("#itemOtaMajor").value || null,
    ota_minor_channel: $("#itemOtaMinor").value || null,
    network_family: $("#itemNetworkFamily").value.trim() || null,
    numbering_reset: $("#itemNumberingReset").checked,
    callsign: $("#itemCallsign")?.value?.trim() || null,
    group: $("#itemGroup").value || null
  };
}
function scheduleNumberPreview() {
  const version = ++numberPreviewVersion;
  clearTimeout(numberPreviewTimer);
  numberPreviewValue = null;
  numberPreviewError = null;
  const status = $("#itemNumberPreview");
  if (!status) return;
  status.classList.remove("is-ok", "is-err");
  status.textContent = "Checking channel number…";
  numberPreviewTimer = setTimeout(async () => {
    try {
      const result = await api(`/api/v1/admin/playlists/${$("#itemPlaylistId").value}/number-preview`, {
        method: "POST",
        body: JSON.stringify({
          itemId: $("#itemId").value || null,
          title: $("#itemTitle").value,
          metadata: itemNumberingMetadata()
        })
      });
      if (version !== numberPreviewVersion || !$("#playlistItemDialog").open) return;
      numberPreviewValue = result.channelNumber;
      numberPreviewError = null;
      status.classList.remove("is-err");
      status.classList.add("is-ok");
      const inf = result.inferred || {};
      const detailParts = [inf.callsign, inf.market_code, inf.network_family, inf.station_source].filter(Boolean);
      const detail = detailParts.length ? ` · ${detailParts.join(" · ")}` : "";
      status.textContent = result.channelNumber
        ? `Assigned / kept: ${result.channelNumber}${detail}`
        : `No channel number assigned yet (unnumbered)`;
    } catch (error) {
      if (version === numberPreviewVersion && $("#playlistItemDialog").open) {
        numberPreviewError = error.message;
        status.classList.remove("is-ok");
        status.classList.add("is-err");
        status.textContent = error.message;
      }
    }
  }, 250);
}
$("#itemNumberingMode")?.addEventListener("change", () => {
  if ($("#itemNumberingMode").value === "manual" && numberPreviewValue) $("#itemTvgChno").value = numberPreviewValue;
  syncItemNumberingMode();
  scheduleNumberPreview();
});
for (const id of ["itemTitle", "itemCallsign", "itemTvgChno", "itemNumberingCategory", "itemMarketCode", "itemOtaMajor", "itemOtaMinor", "itemNetworkFamily", "itemNumberingReset", "itemGroup"]) {
  const el = $(`#${id}`);
  if (!el) continue;
  el.addEventListener("input", scheduleNumberPreview);
  if (el.tagName === "SELECT" || el.type === "checkbox") {
    el.addEventListener("change", scheduleNumberPreview);
  }
}

$("[data-close-playlist-item]")?.addEventListener("click", () => $("#playlistItemDialog").close());
$("#previewCurrentItemBtn")?.addEventListener("click", () => {
  const url = $("#itemMediaUrl").value;
  const title = $("#itemTitle").value || "Channel Preview";
  previewStream(url, title, false);
});

$("#playlistItemForm")?.addEventListener("submit", async (event) => {
  event.preventDefault();
  $("#itemError").textContent = "";
  if ($("#itemNumberingMode").value === "auto" && numberPreviewError) {
    $("#itemError").textContent = numberPreviewError;
    return;
  }
  const playlistId = $("#itemPlaylistId").value;
  const itemId = $("#itemId").value;
  const callsignVal = $("#itemCallsign")?.value?.trim() || null;
  const payload = {
    title: $("#itemTitle").value,
    mediaUrl: $("#itemMediaUrl").value,
    position: Number($("#itemPosition").value || 0),
    metadata: {
      tvg_id: $("#itemTvgId").value || null,
      ...itemNumberingMetadata(),
      ...(numberPreviewValue ? { numbering_expected: numberPreviewValue } : {}),
      callsign: callsignVal,
      tvg_logo: $("#itemTvgLogo").value || null,
      group: $("#itemGroup").value || null,
      hidden: $("#itemHidden").checked
    },
    duration_seconds: -1
  };
  try {
    const path = itemId
      ? `/api/v1/admin/playlists/${playlistId}/items/${itemId}`
      : `/api/v1/admin/playlists/${playlistId}/items`;
    await api(path, { method: itemId ? "PATCH" : "POST", body: JSON.stringify(payload) });
    $("#playlistItemDialog").close();
    await loadPlaylists();
    const reordered = await sortAndPersistPlaylistByChannelNumber(playlistId, { silent: true });
    toast(
      itemId
        ? (reordered ? "Channel updated & sorted by CH #." : "Channel updated.")
        : (reordered ? "Channel added & sorted by CH #." : "Channel added to playlist.")
    );
  } catch (error) {
    $("#itemError").textContent = error.message;
  }
});

$("#deleteCurrentChannel")?.addEventListener("click", async () => {
  const playlistId = $("#itemPlaylistId").value;
  const itemId = $("#itemId").value;
  if (!playlistId || !itemId) return;
  $("#playlistItemDialog").close();
  await deletePlaylistItem(playlistId, itemId);
});

async function deletePlaylistItem(playlistId, itemId) {
  if (!confirm("Remove this channel from the lineup?")) return;
  try {
    await api(`/api/v1/admin/playlists/${playlistId}/items/${itemId}`, { method: "DELETE" });
    showToast("Channel removed from lineup.");
    await loadPlaylists();
  } catch (error) {
    showToast(error.message);
  }
}

let groupSearchQuery = "";
$("#groupSearchInput")?.addEventListener("input", (e) => {
  groupSearchQuery = e.target.value.trim().toLowerCase();
  renderBoxGroups();
});

function renderBoxGroups() {
  const container = $("#boxGroupList");
  if (!container) return;
  const filtered = state.groups.filter((group) => {
    if (!groupSearchQuery) return true;
    const pl = state.playlists.find((item) => item.id === group.playlist_id);
    return [group.name, pl?.title].filter(Boolean).join(" ").toLowerCase().includes(groupSearchQuery);
  });

  $("#boxGroupEmpty").classList.toggle("hidden", state.groups.length > 0);
  if (!filtered.length && state.groups.length > 0) {
    container.innerHTML = `<div style="text-align:center;color:var(--text-muted);padding:30px;">No box groups match "${escapeHtml(groupSearchQuery)}".</div>`;
    return;
  }

  container.innerHTML = filtered.map((group) => {
    const playlist = state.playlists.find((item) => item.id === group.playlist_id);
    const devices = state.devices.filter((device) => device.box_group_id === group.id);
    const onlineCount = devices.filter(isOnline).length;
    const isBlockPolicy = group.default_channel_policy === "block";

    return `
      <article class="group-card" data-id="${group.id}">
        <div class="card-main-info">
          <div class="card-glyph-badge"><svg class="icon"><use href="#icon-groups"/></svg></div>
          <div class="card-details">
            <h4>${escapeHtml(group.name)}</h4>
            <p>${escapeHtml(playlist ? `${playlist.title} (${(playlist.playlist_items || []).length} channels)` : "No master playlist")}</p>
            <div class="card-meta-pills">
              <span class="meta-pill">${devices.length} Box${devices.length === 1 ? "" : "es"}</span>
              <span class="status-pill ${onlineCount > 0 ? "online" : "offline"}">${onlineCount} Online</span>
              <span class="policy-badge ${isBlockPolicy ? "block" : "allow"}">${isBlockPolicy ? "Strict Whitelist" : "Open Lineup"}</span>
            </div>
          </div>
        </div>
        <div class="card-action-bar">
          <button type="button" class="secondary edit-group-policy" data-id="${group.id}">Channel Policy</button>
          <button type="button" class="secondary push-group-boxes" data-id="${group.id}" ${devices.length === 0 ? "disabled title='No boxes assigned'" : ""}>Push to Fleet</button>
          <button type="button" class="secondary edit-box-group" data-id="${group.id}">Edit</button>
        </div>
      </article>
    `;
  }).join("");

  $$(".edit-box-group").forEach((button) => button.addEventListener("click", () => openBoxGroup(button.dataset.id)));
  $$(".edit-group-policy").forEach((button) => button.addEventListener("click", () => openChannelPolicy("group", button.dataset.id)));
  $$(".push-group-boxes").forEach((btn) => btn.addEventListener("click", async () => {
    btn.disabled = true;
    try {
      const group = state.groups.find((g) => g.id === btn.dataset.id);
      if (!group) return;
      const groupBoxes = state.devices.filter((d) => d.box_group_id === group.id);
      if (!groupBoxes.length) {
        showToast("No boxes assigned to this group.", "warning");
        return;
      }
      if (pilot("fleet") && !await reviewOperatorAction({
        title: `Refresh lineup · ${group.name}`, summary: `Queue ${groupBoxes.length} assigned devices.`,
        targets: groupBoxes.map((device) => device.name || "Unnamed device"), action: "Queue refresh"
      })) return;
      const token = new Date().toISOString();
      const onlineBoxes = groupBoxes.filter(isOnline);
      await Promise.all(groupBoxes.map((d) => api(`/api/v1/admin/devices/${d.id}`, {
        method: "PATCH",
        body: JSON.stringify({
          force_refresh_token: token,
          sync_status: "queued",
          sync_message: isOnline(d) ? "Updating lineup" : "Queued (TV offline)",
          queue_sync: true
        })
      })));
      showToast(`Lineup refresh queued for ${groupBoxes.length} TV${groupBoxes.length === 1 ? "" : "s"} (${onlineBoxes.length} active now).`, "success");
      await loadDevices();
    } catch (err) {
      showToast(err.message, "error");
    } finally {
      btn.disabled = false;
    }
  }));
  updateNavBadges();
}

function openBoxGroup(id = "") {
  const group = state.groups.find((item) => item.id === id);
  $("#boxGroupId").value = group?.id || "";
  $("#boxGroupName").value = group?.name || "";
  $("#boxGroupPlaylist").innerHTML = state.playlists.map((playlist) =>
    `<option value="${playlist.id}">${escapeHtml(playlist.title)} · ${(playlist.playlist_items || []).length} channels</option>`
  ).join("");
  $("#boxGroupPlaylist").value = group?.playlist_id || state.playlists[0]?.id || "";
  
  const defPolicySelect = $("#boxGroupDefaultPolicy");
  if (defPolicySelect) defPolicySelect.value = group?.default_channel_policy || "allow";

  const devicesContainer = $("#boxGroupDevices");
  if (devicesContainer) {
    devicesContainer.innerHTML = state.devices.map((device) => {
      const isChecked = device.box_group_id === id;
      const isDevOnline = isOnline(device);
      return `
        <label class="group-device-option" data-search="${escapeHtml([device.name, device.room_number].filter(Boolean).join(' ').toLowerCase())}">
          <input type="checkbox" value="${device.id}" ${isChecked ? "checked" : ""}>
          <span><strong>${escapeHtml(device.name || "Untitled")}</strong> <small>${escapeHtml(device.room_number || "No label")} · <span style="color:${isDevOnline ? "var(--success)" : "var(--text-muted)"};font-weight:700">${isDevOnline ? "ONLINE" : "OFFLINE"}</span></small></span>
        </label>
      `;
    }).join("");
  }

  $("#boxGroupDialogTitle").textContent = group ? `Edit Device Group · ${group.name}` : "Add New Device Group";
  $("#deleteBoxGroup").classList.toggle("hidden", !group);
  $("#boxGroupError").textContent = "";
  $("#boxGroupDialog").showModal();
}

$("#boxGroupDeviceSearch")?.addEventListener("input", (e) => {
  const q = e.target.value.trim().toLowerCase();
  $$("#boxGroupDevices .group-device-option").forEach((opt) => {
    opt.classList.toggle("hidden", q && !opt.dataset.search.includes(q));
  });
});

$("#selectAllBoxesBtn")?.addEventListener("click", () => {
  $$("#boxGroupDevices input[type='checkbox']").forEach((cb) => {
    if (!cb.closest(".group-device-option")?.classList.contains("hidden")) cb.checked = true;
  });
});

$("#clearAllBoxesBtn")?.addEventListener("click", () => {
  $$("#boxGroupDevices input[type='checkbox']").forEach((cb) => {
    if (!cb.closest(".group-device-option")?.classList.contains("hidden")) cb.checked = false;
  });
});

async function saveBoxGroupData(syncToBoxes = true) {
  const oldId = $("#boxGroupId").value;
  $("#boxGroupError").textContent = "";
  const selected = new Set($$("#boxGroupDevices input:checked").map((input) => input.value));
  const affectedDevices = state.devices.filter((device) => selected.has(device.id) || (oldId && device.box_group_id === oldId));
  try {
    if (syncToBoxes && pilot("fleet") && !await reviewOperatorAction({
      title: `Save assignments · ${$("#boxGroupName").value}`, summary: `Save group settings and queue ${affectedDevices.length} devices.`,
      targets: affectedDevices.map((device) => `${device.name || "Unnamed device"} · ${selected.has(device.id) ? "Assign to group" : "Remove membership"}`),
      action: "Save and queue"
    })) return;
    const result = await api(oldId ? `/api/v1/admin/box-groups/${oldId}` : "/api/v1/admin/box-groups", {
      method: oldId ? "PATCH" : "POST",
      body: JSON.stringify({
        name: $("#boxGroupName").value,
        playlistId: $("#boxGroupPlaylist").value,
        defaultPolicy: $("#boxGroupDefaultPolicy")?.value || "allow"
      })
    });
    const groupId = result.group.id;
    
    // Update member box assignments
    if (affectedDevices.length) {
      const results = await Promise.allSettled(affectedDevices.map((device) => api(`/api/v1/admin/devices/${device.id}`, {
        method: "PATCH",
        body: JSON.stringify({
          box_group_id: selected.has(device.id) ? groupId : null,
          queue_sync: syncToBoxes
        })
      })));
      const failed = results.filter((result) => result.status === "rejected").length;
      if (failed) {
        if (!oldId) $("#boxGroupId").value = groupId;
        throw new Error(`Group saved. ${failed} of ${affectedDevices.length} device assignments failed. Review membership and retry.`);
      }
    }

    $("#boxGroupDialog").close();
    await loadDevices();
    await loadBoxGroups();
    showToast(syncToBoxes ? `Group saved. Sync queued for ${affectedDevices.length} devices.` : "Group saved · immediate device sync postponed.", "success");
  } catch (error) {
    $("#boxGroupError").textContent = error.message;
    showToast(error.message, "error");
  }
}

$("#boxGroupForm")?.addEventListener("submit", (event) => {
  event.preventDefault();
  saveBoxGroupData(true);
});

$("#saveBoxGroupSyncBtn")?.addEventListener("click", (e) => {
  e.preventDefault();
  saveBoxGroupData(true);
});

$("#saveBoxGroupNoSyncBtn")?.addEventListener("click", (e) => {
  e.preventDefault();
  saveBoxGroupData(false);
});

$("#addBoxGroup")?.addEventListener("click", () => openBoxGroup());
$$('[data-close-box-group]').forEach((button) => button.addEventListener("click", () => $("#boxGroupDialog").close()));

$("#deleteBoxGroup")?.addEventListener("click", async () => {
  const id = $("#boxGroupId").value;
  if (!id || !confirm("Delete this box group? Devices will keep their individual policy rules.")) return;
  await api(`/api/v1/admin/box-groups/${id}`, { method: "DELETE" });
  $("#boxGroupDialog").close();
  await loadDevices();
  await loadBoxGroups();
  showToast("Box group deleted.", "success");
});

let activePolicy = null;
async function openChannelPolicy(targetType, targetId) {
  try {
    if (!state.playlists.length) await loadPlaylists();
    const target = targetType === "group" ? state.groups.find((item) => item.id === targetId) : state.devices.find((item) => item.id === targetId);
    const group = targetType === "device" ? state.groups.find((item) => item.id === target?.box_group_id) : target;
    const playlistId = targetType === "group" ? target?.playlist_id : (target?.assigned_playlist_id || group?.playlist_id);
    const playlist = state.playlists.find((item) => item.id === playlistId);
    if (!target) { showToast("That box group could not be found — reload and try again.", "warning"); return; }
    if (!playlist) { showToast("Assign a master TV playlist to this group before setting channel policy.", "warning"); return; }
    const own = await api(`/api/v1/admin/channel-policy/${targetType}/${targetId}`);
    let inherited = { rules: [], defaultPolicy: "allow" };
    if (targetType === "device" && group) inherited = await api(`/api/v1/admin/channel-policy/group/${group.id}`);
    activePolicy = { targetType, targetId, playlist, ownRules: new Map((own.rules || []).filter((rule) => rule.playlist_id === playlist.id).map((rule) => [rule.playlist_item_id, rule.decision])), ownDefault: own.defaultPolicy || (targetType === "group" ? "allow" : "inherit"), groupRules: new Map((inherited.rules || []).filter((rule) => rule.playlist_id === playlist.id).map((rule) => [rule.playlist_item_id, rule.decision])), groupDefault: inherited.defaultPolicy || "allow", groupName: group?.name || "" };
    $("#channelPolicyTargetType").value = targetType; $("#channelPolicyTargetId").value = targetId; $("#channelPolicyPlaylistId").value = playlist.id;
    $("#channelPolicyTitle").textContent = `${target.name} Channel Policy`; $("#channelPolicySubtitle").textContent = `${playlist.title} · Individual box decisions always have final precedence.`;
    $("#channelPolicyDefault").innerHTML = targetType === "group" ? `<option value="allow">Allow all unless blocked</option><option value="block">Block all unless allowed</option>` : `<option value="inherit">Inherit group/default</option><option value="allow">Allow all unless this box blocks</option><option value="block">Block all unless this box allows</option>`;
    $("#channelPolicyDefault").value = activePolicy.ownDefault; $("#channelPolicySearch").value = "";
    const groups = [...new Set((playlist.playlist_items || []).map((item) => item.metadata?.group).filter(Boolean))].sort();
    $("#channelPolicyGroupFilter").innerHTML = `<option value="">All channel groups</option>` + groups.map((name) => `<option>${escapeHtml(name)}</option>`).join("");
    renderChannelPolicy(); $("#channelPolicyError").textContent = "";
    $("#channelPolicyDialog").showModal();
  } catch (error) {
    console.error("openChannelPolicy failed", error);
    showToast(`Could not open channel policy: ${error.message}`, "error");
  }
}

function policyEffective(itemId) {
  const own = activePolicy.ownRules.get(itemId); if (own) return { decision: own, reason: activePolicy.targetType === "device" ? "This box" : "This group" };
  if (activePolicy.ownDefault !== "inherit") return { decision: activePolicy.ownDefault, reason: "Default policy" };
  const group = activePolicy.groupRules.get(itemId); if (group) return { decision: group, reason: activePolicy.groupName || "Box group" };
  return { decision: activePolicy.groupDefault || "allow", reason: activePolicy.groupName ? `${activePolicy.groupName} default` : "Playlist default" };
}

function renderChannelPolicy() {
  const query = $("#channelPolicySearch").value.trim().toLowerCase(); const groupFilter = $("#channelPolicyGroupFilter").value;
  const items = [...(activePolicy.playlist.playlist_items || [])].sort((a, b) => Number(a.position) - Number(b.position)).filter((item) => { const meta = item.metadata || {}; return (!groupFilter || meta.group === groupFilter) && [item.title, meta.tvg_chno, meta.group, meta.tvg_id].filter(Boolean).join(" ").toLowerCase().includes(query); });
  let allowed = 0; let blocked = 0;
  const headHtml = `<div class="policy-channel-head"><span>CH</span><span>Channel</span><span>Group</span><span>Effective</span><span>Rule</span></div>`;
  $("#channelPolicyList").innerHTML = headHtml + (items.length ? items.map((item) => { const meta = item.metadata || {}; const effective = policyEffective(item.id); effective.decision === "block" ? blocked++ : allowed++; return `<div class="policy-channel-row" data-item-id="${item.id}"><strong>${escapeHtml(meta.tvg_chno || item.position || "—")}</strong><span><strong>${escapeHtml(item.title)}</strong><small>${escapeHtml(meta.tvg_id || "No EPG ID")}</small></span><span>${escapeHtml(meta.group || "Ungrouped")}</span><span class="policy-result ${effective.decision === "block" ? "blocked" : "allowed"}">${effective.decision.toUpperCase()}<small>${escapeHtml(effective.reason)}</small></span><select class="policy-rule"><option value="">Inherit</option><option value="allow">Allow</option><option value="block">Block</option></select></div>`; }).join("") : `<div class="policy-empty">No channels match this filter.</div>`);
  $$(".policy-channel-row").forEach((row) => { const select = row.querySelector("select"); select.value = activePolicy.ownRules.get(row.dataset.itemId) || ""; select.addEventListener("change", () => { select.value ? activePolicy.ownRules.set(row.dataset.itemId, select.value) : activePolicy.ownRules.delete(row.dataset.itemId); renderChannelPolicy(); }); });
  $("#channelPolicySummary").textContent = `${allowed} allowed · ${blocked} blocked · ${items.length} visible in this filter`;
}

$("#channelPolicySearch")?.addEventListener("input", renderChannelPolicy);
$("#channelPolicyGroupFilter")?.addEventListener("change", renderChannelPolicy);
$("#channelPolicyDefault")?.addEventListener("change", (event) => { activePolicy.ownDefault = event.target.value; renderChannelPolicy(); });
function setVisiblePolicy(decision) { $$(".policy-channel-row").forEach((row) => decision ? activePolicy.ownRules.set(row.dataset.itemId, decision) : activePolicy.ownRules.delete(row.dataset.itemId)); renderChannelPolicy(); }
$("#policyAllowVisible")?.addEventListener("click", () => setVisiblePolicy("allow"));
$("#policyBlockVisible")?.addEventListener("click", () => setVisiblePolicy("block"));
$("#policyInheritVisible")?.addEventListener("click", () => setVisiblePolicy(""));
$$('[data-close-channel-policy]').forEach((button) => button.addEventListener("click", () => $("#channelPolicyDialog").close()));

async function saveChannelPolicyData(syncToDevices = true) {
  $("#channelPolicyError").textContent = "";
  try {
    const targets = activePolicy.targetType === "group" ? state.devices.filter((device) => device.box_group_id === activePolicy.targetId).length : 1;
    if (syncToDevices && pilot("fleet") && !await reviewOperatorAction({
      title: "Save channel policy", summary: `${activePolicy.playlist.title} · Queue ${targets} devices.`, action: "Save and queue"
    })) return;
    const result = await api(`/api/v1/admin/channel-policy/${activePolicy.targetType}/${activePolicy.targetId}`, {
      method: "PUT",
      body: JSON.stringify({
        playlistId: activePolicy.playlist.id,
        defaultPolicy: activePolicy.ownDefault,
        rules: [...activePolicy.ownRules].map(([playlistItemId, decision]) => ({ playlistItemId, decision })),
        queue_sync: syncToDevices
      })
    });
    $("#channelPolicyDialog").close();
    await loadDevices();
    await loadBoxGroups();
    const count = result.pushedDevices || 0;
    if (syncToDevices) {
      showToast(count > 0 ? `Channel policy saved and queued for ${count} device${count === 1 ? "" : "s"}.` : `Channel policy saved.`, "success");
    } else {
      showToast("Channel policy saved as draft (No sync).", "success");
    }
  } catch (error) {
    $("#channelPolicyError").textContent = error.message;
    showToast(error.message, "error");
  }
}

$("#channelPolicyForm")?.addEventListener("submit", (e) => {
  e.preventDefault();
  saveChannelPolicyData(true);
});

$("#savePolicyDraftBtn")?.addEventListener("click", (e) => {
  e.preventDefault();
  saveChannelPolicyData(false);
});
$("#editDeviceChannelPolicy")?.addEventListener("click", () => openChannelPolicy("device", $("#deviceId").value));
$("#deviceAssignedPlaylist")?.addEventListener("change", () => $("#editDeviceChannelPolicy").disabled = !($("#deviceAssignedPlaylist").value || state.groups.find((group) => group.id === $("#deviceBoxGroup").value)?.playlist_id));
$("#deviceBoxGroup")?.addEventListener("change", () => $("#editDeviceChannelPolicy").disabled = !($("#deviceAssignedPlaylist").value || state.groups.find((group) => group.id === $("#deviceBoxGroup").value)?.playlist_id));

async function openEpgStudio() {
  if (!state.playlists.length) await loadPlaylists();
  const select = $("#epgPlaylistSelect");
  if (!select) return;
  const preferred = state.selectedStudioPlaylistId || state.playlists[0]?.id || "";
  select.innerHTML = `<option value="">Select a TV playlist…</option>` + state.playlists.map((playlist) =>
    `<option value="${playlist.id}">${escapeHtml(playlist.title)} · ${(playlist.playlist_items || []).length} channels</option>`
  ).join("");
  if (preferred && state.playlists.some((playlist) => playlist.id === preferred)) select.value = preferred;
  if (epgState.playlistId !== select.value || (!epgState.doc && select.value)) await loadManagedEpg(select.value);
}

function epgNotice(message, error = false) {
  const el = $("#epgNotice");
  if (!el) return;
  el.textContent = message;
  el.classList.toggle("error", error);
}

function repairXmlTvText(raw) {
  return String(raw || "")
    .replace(/^\uFEFF/, "")
    .replace(/[\x00-\x08\x0B\x0C\x0E-\x1F]/g, "")
    .replace(/&(?:[a-zA-Z]{1,6}|#[0-9]{1,7}|#x[0-9a-fA-F]{1,6})?(?=<)/g, "")
    .replace(/&(?!(?:amp|lt|gt|quot|apos|#\d+|#x[0-9a-fA-F]+);)/g, "&amp;");
}

function parseXmlTv(text) {
  let doc = new DOMParser().parseFromString(text, "application/xml");
  if (doc.querySelector("parsererror") || doc.documentElement?.tagName.toLowerCase() !== "tv") {
    const repaired = repairXmlTvText(text);
    doc = new DOMParser().parseFromString(repaired, "application/xml");
  }
  if (doc.querySelector("parsererror") || doc.documentElement?.tagName.toLowerCase() !== "tv") {
    throw new Error("This is not a valid XMLTV guide.");
  }
  return doc;
}

function serializeEpg() {
  if (!epgState.doc) throw new Error("Load an XMLTV guide first.");
  return `<?xml version="1.0" encoding="UTF-8"?>\n${new XMLSerializer().serializeToString(epgState.doc.documentElement)}`;
}

function xmlTvDate(value) {
  const match = String(value || "").match(/^(\d{4})(\d{2})(\d{2})(\d{2})(\d{2})(\d{2})(?:\s*([+-])(\d{2})(\d{2}))?/);
  if (!match) return null;
  let time = Date.UTC(+match[1], +match[2] - 1, +match[3], +match[4], +match[5], +match[6]);
  if (match[7]) time -= (match[7] === "+" ? 1 : -1) * (+match[8] * 60 + +match[9]) * 60_000;
  return new Date(time);
}

function xmlTvStamp(date) {
  const part = (value) => String(value).padStart(2, "0");
  return `${date.getUTCFullYear()}${part(date.getUTCMonth() + 1)}${part(date.getUTCDate())}${part(date.getUTCHours())}${part(date.getUTCMinutes())}${part(date.getUTCSeconds())} +0000`;
}

function localInputValue(date) {
  const local = new Date(date.getTime() - date.getTimezoneOffset() * 60_000);
  return local.toISOString().slice(0, 16);
}

function scrollEpgTimelineToNow(smooth = false) {
  const timeline = $("#epgTimeline");
  if (!timeline) return;
  const nowLine = timeline.querySelector(".epg-now-line");
  if (!nowLine) return;
  const lineLeft = parseFloat(nowLine.style.left || "0");
  const targetLeft = Math.max(0, lineLeft - 320);
  timeline.scrollTo({ left: targetLeft, behavior: smooth ? "smooth" : "auto" });
}

const guideReceipts = new Map();

function guideProgrammeKeys(doc) {
  const serializer = new XMLSerializer();
  return new Set([...doc.querySelectorAll("programme")].map((node) => serializer.serializeToString(node)));
}

function guideChanges(doc) {
  const previous = epgState.publishedProgrammes || new Set();
  const next = guideProgrammeKeys(doc);
  let added = 0;
  let removed = 0;
  for (const key of next) if (!previous.has(key)) added++;
  for (const key of previous) if (!next.has(key)) removed++;
  return `${added} new or changed listings · ${removed} replaced or removed listings`;
}

function renderGuideDeliveryStatus() {
  if (!guidePilot()) return;
  const published = epgState.publishedGuide;
  const receipt = guideReceipts.get(epgState.playlistId);
  const pending = epgState.doc && (!epgState.isPublishedView || epgState.dirty);
  const status = published?.programme_count > 0
    ? `Published ${new Date(published.updated_at).toLocaleString()}` : "Awaiting first publish";
  $("#guideDeliveryStatus").textContent = status +
    (pending ? " · Guide preview ready for review" : "") +
    (receipt ? ` · Last push queued for ${receipt.ids.length} device${receipt.ids.length === 1 ? "" : "s"}` : "") +
    (published?.refresh_error ? ` · Source warning: ${published.refresh_error}` : "");
  $("#guideReviewPush").disabled = !epgState.playlistId;
  $("#epgPublish").disabled = !pending || !epgState.doc?.querySelector("programme");
}

const deliveryLabels = {
  queued: "Queued · awaiting a revision receipt",
  syncing: "Device syncing · awaiting a revision receipt",
  confirmed: "Device acknowledged this refresh",
  unverified_complete: "Device reported a sync · push receipt pending",
  superseded: "A newer refresh was queued",
  reported_failure: "Device reported a sync failure"
};

async function guideDeliveryReview(id, button) {
  if (!id) return;
  button.disabled = true;
  const endpoint = `/api/v1/admin/playlists/${encodeURIComponent(id)}/delivery`;
  try {
    const delivery = await api(endpoint);
    if (button.id === "guideReviewPush" && epgState.playlistId !== id) return;
    const expected = new Set(delivery.lastDelivery?.deviceIds || []);
    if (expected.size) guideReceipts.set(id, { ids: [...expected] });
    const targets = delivery.devices.map((device) => {
      const status = expected.has(device.id) ? deliveryLabels[device.receiptStatus] : "";
      return [device.name, device.platform, device.assignment, status].filter(Boolean).join(" · ");
    });
    const missingReceipts = [...expected].filter((id) => !delivery.devices.some((device) => device.id === id)).length;
    const webCount = delivery.viewers.length;
    const summary = `${delivery.playlist.title} · ${delivery.devices.length} device targets · ${webCount} Web TV accounts read the guide when they open it.` +
      (delivery.guideTime ? ` Published ${new Date(delivery.guideTime).toLocaleString()}.` : " Publish a guide before queueing devices.") +
      (missingReceipts ? ` ${missingReceipts} previously queued devices have since left this assignment.` : "");
    if (!await reviewOperatorAction({
      title: "Review playlist delivery", summary, targets, action: "Queue push",
      disabled: !delivery.guideTime || !delivery.devices.length
    })) return;
    const queued = await api(endpoint, { method: "POST", body: JSON.stringify({
      guideTime: delivery.guideTime, deviceIds: delivery.devices.map((device) => device.id)
    }) });
    guideReceipts.set(id, { ids: queued.devices.map((device) => device.id) });
    showToast(`Push queued for ${queued.devices.length} device${queued.devices.length === 1 ? "" : "s"}. Open delivery to review device reports.`, "success");
  } catch (error) {
    showToast(error.message, "error");
  } finally {
    button.disabled = false;
    renderGuideDeliveryStatus();
  }
}
$("#guideReviewPush")?.addEventListener("click", (event) => guideDeliveryReview(epgState.playlistId, event.currentTarget));

function setEpgDocument(doc, message, { published = false, sourceWarning = "" } = {}) {
  epgState.doc = doc;
  epgState.dirty = false;
  epgState.isPublishedView = published;
  epgState.sourceWarning = sourceWarning;
  if (published && guidePilot()) epgState.publishedProgrammes = guideProgrammeKeys(doc);
  const programmeDates = [...doc.querySelectorAll("programme")].flatMap((node) => [xmlTvDate(node.getAttribute("start")), xmlTvDate(node.getAttribute("stop"))]).filter(Boolean).sort((a, b) => a - b);
  const now = new Date();
  const initialDate = programmeDates.length && (now < programmeDates[0] || now > programmeDates.at(-1)) ? programmeDates[0] : now;
  const localInitialDate = new Date(initialDate.getTime() - initialDate.getTimezoneOffset() * 60_000).toISOString().slice(0, 10);
  $("#epgScheduleDate").value = localInitialDate;
  ["#epgPublish", "#epgExportXml", "#epgExportGz", "#epgAutoMatch", "#epgAddChannel", "#epgAddProgramme"].forEach((id) => { const el = $(id); if (el) el.disabled = false; });
  renderEpgTimeline();
  requestAnimationFrame(() => scrollEpgTimelineToNow(false));
  const dates = [...doc.querySelectorAll("programme")].flatMap((node) => [xmlTvDate(node.getAttribute("start")), xmlTvDate(node.getAttribute("stop"))]).filter(Boolean).sort((a, b) => a - b);
  const coverage = dates.length ? ` Coverage: ${dates[0].toLocaleString()} through ${dates.at(-1).toLocaleString()}.` : " This guide contains no programmes.";
  epgNotice(message + coverage);
  renderGuideDeliveryStatus();
}

const GLZ_MASTER_EPG_URL = "https://github.com/yadielglz/glz-tv/releases/download/epg-live/glz-master-epg.xml.gz";
const DEFAULT_SMART_EPG_URLS = [
  GLZ_MASTER_EPG_URL,
  "https://storage.cablerebel.com/eee/files/utc.xml.gz",
  "https://epgshare01.online/epgshare01/epg_ripper_US2.xml.gz"
].join("\n");

let managedEpgRead = 0;

async function loadManagedEpg(playlistId) {
  const read = ++managedEpgRead;
  epgState.playlistId = playlistId;
  epgState.doc = null;
  epgState.publishedGuide = null;
  epgState.publishedProgrammes = null;
  epgState.sourceUrl = "";
  epgState.dirty = false;
  ["#epgPublish", "#epgExportXml", "#epgExportGz", "#epgAutoMatch", "#epgAddChannel", "#epgAddProgramme"].forEach((id) => {
    const control = $(id);
    if (control) control.disabled = true;
  });
  renderGuideDeliveryStatus();
  if (!playlistId) {
    $("#epgTimeline").innerHTML = `<div class="epg-empty">Select a TV playlist to begin.</div>`;
    return;
  }
  $("#epgTimeline").innerHTML = '<div class="epg-empty">Loading managed guide…</div>';
  epgNotice("Loading managed guide…");
  try {
    const meta = await api(`/api/v1/admin/playlists/${playlistId}/guide`);
    if (read !== managedEpgRead) return;
    epgState.publishedGuide = meta.guide;
    if (!meta.guide) {
      epgState.doc = document.implementation.createDocument(null, "tv");
      epgState.sourceUrl = "";
      if ($("#epgFetchUrl") && !$("#epgFetchUrl").value.trim()) {
        $("#epgFetchUrl").value = DEFAULT_SMART_EPG_URLS;
      }
      epgState.doc.documentElement.setAttribute("generator-info-name", "GLZ Hub EPG Studio");
      setEpgDocument(epgState.doc, "No managed guide yet. Click Fetch & Merge to auto-filter & normalize channels from the US/Big EPG sources.");
      return;
    }
    epgState.sourceUrl = meta.guide.source_url || "";
    $("#epgFetchUrl").value = epgState.sourceUrl || DEFAULT_SMART_EPG_URLS;
    const response = await fetch(`/api/v1/admin/playlists/${playlistId}/guide.xml`, { headers: { authorization: `Bearer ${state.session.access_token}` } });
    if (!response.ok) throw new Error("Could not load the managed guide.");
    const xml = await response.text();
    if (read === managedEpgRead) setEpgDocument(parseXmlTv(xml), `${meta.guide.channel_count} channels · ${meta.guide.programme_count} programmes · last published ${new Date(meta.guide.updated_at).toLocaleString()}`, { published: true });
  } catch (error) {
    if (read !== managedEpgRead) return;
    $("#epgTimeline").innerHTML = '<div class="epg-empty">Managed guide could not be loaded.</div>';
    epgNotice(error.message, true);
  }
}

const CLIENT_NON_CALLSIGN_TOKENS = new Set([
  "was", "way", "web", "wed", "who", "why", "win", "wit", "won", "wow", "wwe", "wcw", "wbo", "wbc", "wta",
  "key", "kid", "kin", "kit", "kfc", "kbc",
  "west", "wide", "wild", "will", "wind", "wine", "wing", "wire", "wise", "wish", "with", "wolf",
  "wood", "word", "work", "worm", "worn", "wrap", "wnba", "walt", "wetv",
  "kids", "keep", "kill", "kind", "king", "kiss", "knew", "knit", "knob", "knot", "know", "kpop", "kodi", "kick", "kite"
]);

const CLIENT_KNOWN_3_CALLSIGNS = new Set([
  "wgn", "wor", "wls", "wbb", "kyw", "kgo", "ksl", "ktt", "kpt", "wtt", "wbt", "wsm", "wjr", "wwj",
  "wjw", "whk", "wgy", "wrc", "wgr", "wmr", "wky", "kfi", "knx", "kfw", "kmo", "krl", "koa", "kom",
  "kpo", "kpx", "kqv", "ksc", "ksd", "kst", "ktb", "ktw", "kvi", "kwk", "kwx", "kxa", "kxl"
]);

const CLIENT_CALLSIGN_SPINOFF_RE = /\b(america|deportes|espanol|español|latino|international|internacional|kids|movies|comedy|drama|plus|extra|classic|signature|zone|hits|family)\b/i;

function extractClientBroadcastCallsigns(raw) {
  const text = String(raw || "").trim();
  if (!text) return [];
  const hasSpinoff = CLIENT_CALLSIGN_SPINOFF_RE.test(text);
  const found = new Set();
  const re = /(?:^|[^a-z0-9])([wk][a-z]{2,3})(?:-(dt|tv|cd|lp|ld|ca|d)(\d)?|\.?(\d))?(?=$|[^a-z0-9])/gi;
  let m;
  while ((m = re.exec(text)) !== null) {
    const base = m[1].toLowerCase();
    const broadcastSuffix = m[2] || "";
    const sub = m[3] || m[4] || "";
    if (CLIENT_NON_CALLSIGN_TOKENS.has(base)) continue;
    if (hasSpinoff && !broadcastSuffix) continue;
    if (base.length === 3 && !broadcastSuffix && !CLIENT_KNOWN_3_CALLSIGNS.has(base)) continue;
    if (sub && sub !== "1") {
      found.add(`${base}${sub}`);
    } else {
      found.add(base);
      if (sub === "1") found.add(`${base}1`);
    }
  }
  return [...found];
}

function normalizeEpgKey(value) {
  return String(value || "").toLowerCase().replace(/[^a-z0-9]/g, "");
}

function stripEpgCountryAndFeed(value) {
  const text = String(value || "")
    .trim()
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .replace(/&amp;/gi, "&")
    .replace(/^(?:ch\.?\s*)?\d+\s*[·.\-:|\s]\s*/i, "")
    .replace(/^(?:us|usa|uk|ca|pr|mx|es|latam)\s*[:|\-]\s*/i, "")
    .replace(/\.(?:us|usa|uk|ca|pr|mx|es|au|nz|de|fr|it|latam)(?:_?[a-z0-9]+)?$/i, "")
    .replace(/\b([a-z])\s*&\s*([a-z])\b/gi, "$1$2")
    .replace(/([a-z])([A-Z])/g, "$1 $2")
    .replace(/([A-Z]+)([A-Z][a-z])/g, "$1 $2");
  const noise = new Set(["east", "eastern", "west", "western", "pacific", "central", "mountain", "atlantic", "hd", "fhd", "uhd", "4k", "sd", "hevc", "h265", "60fps", "raw", "feed", "live", "backup", "alt", "alternate", "primary", "main"]);
  const countries = new Set(["us", "usa", "uk", "ca", "pr", "mx", "es", "au", "nz", "de", "fr", "it", "latam"]);
  const tokens = text.toLowerCase().split(/[^a-z0-9]+/).filter(Boolean);
  if (!tokens.length) return "";
  const kept = [];
  for (let i = 0; i < tokens.length; i++) {
    const tok = tokens[i];
    if (noise.has(tok)) continue;
    if (i > 0 && countries.has(tok)) continue;
    if (i === 0 && countries.has(tok) && tokens.length > 1 && tok !== "usa") continue;
    kept.push(tok);
  }
  return (kept.length ? kept : tokens).join("");
}

function stripEpgRelaxed(value) {
  const strict = stripEpgCountryAndFeed(value);
  return strict.replace(/(?:channel|network|tv)$/, (m) => (strict.length - m.length >= 3 ? "" : m));
}

function buildEpgChannelMatcher(guideChannels) {
  const guideById = new Map();
  const guideByIdLower = new Map();
  const guideByNormName = new Map();
  const guideByStripped = new Map();
  const guideByRelaxed = new Map();
  const guideByCallsign = new Map();

  const scoreFeedPreference = (chId, displayName, langAttr = "") => {
    const combined = `${chId} ${displayName}`.toLowerCase();
    const country = clientExtractEpgCountryCode(chId) || (langAttr && CLIENT_FOREIGN_LANGS.has(langAttr.toLowerCase().slice(0, 2)) ? clientNormalizeCountryCode(langAttr.slice(0, 2)) : "");
    let score = 0;
    if (country === "us" || country === "pr" || /\.(?:us|us2|us_locals\d*|pr)\b/.test(combined) || /\bus\b/.test(combined)) score += 250;
    else if (CLIENT_FOREIGN_COUNTRY_CODES.has(country)) score -= 250;
    else if (CLIENT_AMERICAS_SPANISH_CODES.has(country)) score -= 120;
    if (/\b(east|eastern)\b/.test(combined)) score += 10;
    if (/\b(hd|fhd)\b/.test(combined)) score += 4;
    if (/\b(west|western|pacific)\b/.test(combined)) score -= 16;
    if (/\b(alternate|alt|backup)\b/.test(combined)) score -= 12;
    return score;
  };

  for (const channel of guideChannels) {
    const chId = channel.getAttribute("id") || "";
    if (!chId) continue;
    guideById.set(chId, channel);
    if (!guideByIdLower.has(chId.toLowerCase())) guideByIdLower.set(chId.toLowerCase(), channel);
    const dnNodes = [...channel.querySelectorAll("display-name")];
    const displayNames = dnNodes.map((dn) => dn.textContent || "");
    const firstLang = dnNodes[0]?.getAttribute("lang") || "";
    const pref = scoreFeedPreference(chId, displayNames.join(" "), firstLang);

    const registerNorm = (map, key) => {
      if (!key || key.length < 2) return;
      const existing = map.get(key);
      if (!existing || pref > existing.pref) {
        map.set(key, { channel, pref });
      }
    };

    registerNorm(guideByNormName, normalizeEpgKey(chId));
    registerNorm(guideByStripped, stripEpgCountryAndFeed(chId));
    registerNorm(guideByRelaxed, stripEpgRelaxed(chId));
    for (const cs of extractClientBroadcastCallsigns(chId)) registerNorm(guideByCallsign, cs);
    for (const dn of displayNames) {
      registerNorm(guideByNormName, normalizeEpgKey(dn));
      registerNorm(guideByStripped, stripEpgCountryAndFeed(dn));
      registerNorm(guideByRelaxed, stripEpgRelaxed(dn));
      for (const cs of extractClientBroadcastCallsigns(dn)) registerNorm(guideByCallsign, cs);
    }
  }

  return (item) => {
    const tvgId = String(item.metadata?.tvg_id || "").trim();
    const callsignMeta = String(item.metadata?.callsign || "").trim();
    if (tvgId) {
      const exact = guideById.get(tvgId) || guideByIdLower.get(tvgId.toLowerCase());
      if (exact) return exact;
      const normId = normalizeEpgKey(tvgId);
      if (normId && guideByNormName.has(normId)) return guideByNormName.get(normId).channel;
      const strippedId = stripEpgCountryAndFeed(tvgId);
      if (strippedId && guideByStripped.has(strippedId)) return guideByStripped.get(strippedId).channel;
      for (const cs of extractClientBroadcastCallsigns(tvgId)) {
        if (guideByCallsign.has(cs)) return guideByCallsign.get(cs).channel;
      }
      const relaxedId = stripEpgRelaxed(tvgId);
      if (relaxedId && guideByRelaxed.has(relaxedId)) return guideByRelaxed.get(relaxedId).channel;
    }
    if (callsignMeta) {
      for (const cs of extractClientBroadcastCallsigns(callsignMeta)) {
        if (guideByCallsign.has(cs)) return guideByCallsign.get(cs).channel;
      }
    }
    const title = String(item.title || "").replace(/^(?:ch\.?\s*)?\d+\s*[·.\-:|\s]\s*/i, "").trim();
    for (const cs of extractClientBroadcastCallsigns(title)) {
      if (guideByCallsign.has(cs)) return guideByCallsign.get(cs).channel;
    }
    const normTitle = normalizeEpgKey(title);
    if (normTitle && guideByNormName.has(normTitle)) return guideByNormName.get(normTitle).channel;
    const strippedTitle = stripEpgCountryAndFeed(title);
    if (strippedTitle && guideByStripped.has(strippedTitle)) return guideByStripped.get(strippedTitle).channel;
    const relaxedTitle = stripEpgRelaxed(title);
    if (relaxedTitle && guideByRelaxed.has(relaxedTitle)) return guideByRelaxed.get(relaxedTitle).channel;
    return undefined;
  };
}

async function autoMatchPlaylistEpgIds() {
  if (!epgState.doc || !epgState.playlistId) {
    toast("Load an XMLTV / epg.best guide for a playlist first.");
    return;
  }
  const playlist = state.playlists.find((item) => item.id === epgState.playlistId);
  if (!playlist) { toast("Select a playlist first."); return; }
  const guideChannels = [...epgState.doc.querySelectorAll("channel")];
  if (!guideChannels.length) { toast("No channels in loaded XMLTV guide."); return; }

  const btn = $("#epgAutoMatch");
  if (btn) { btn.disabled = true; btn.textContent = "Matching…"; }
  try {
    const matchGuideChannel = buildEpgChannelMatcher(guideChannels);
    const guideIdSet = new Set(guideChannels.map((c) => (c.getAttribute("id") || "").toLowerCase()).filter(Boolean));
    const items = playlist.playlist_items || [];
    const updates = [];
    let alreadyMatched = 0;
    let unmatched = 0;

    for (const item of items) {
      const currentTvgId = String(item.metadata?.tvg_id || "").trim();
      if (currentTvgId && guideIdSet.has(currentTvgId.toLowerCase())) {
        alreadyMatched++;
        continue;
      }
      const matchedNode = matchGuideChannel(item);
      const matchedId = matchedNode?.getAttribute("id") || "";
      if (matchedId) {
        updates.push({ item, matchedId });
      } else {
        unmatched++;
      }
    }

    let saved = 0;
    for (let i = 0; i < updates.length; i += 10) {
      const batch = updates.slice(i, i + 10);
      await Promise.all(batch.map(async ({ item, matchedId }) => {
        const nextMeta = { ...(item.metadata || {}), tvg_id: matchedId };
        await api(`/api/v1/admin/playlists/${playlist.id}/items/${item.id}`, {
          method: "PATCH",
          body: JSON.stringify({ metadata: nextMeta })
        });
        item.metadata = nextMeta;
        saved++;
      }));
    }

    renderEpgTimeline();
    const msg = saved > 0
      ? `Auto-matched & saved ${saved} channel${saved === 1 ? "" : "s"} (${alreadyMatched} already matched, ${unmatched} not found in this epg.best file).`
      : `0 new matches (${alreadyMatched} already matched, ${unmatched} missing from this epg.best file — click any unmatched channel below to assign its tvg-id manually, or add it in epg.best & re-fetch).`;
    epgNotice(msg);
    toast(saved > 0 ? `Auto-matched ${saved} channels!` : "No new automatic matches found.");
  } catch (error) {
    epgNotice(error.message || "Auto-match failed.", true);
  } finally {
    if (btn) { btn.disabled = false; btn.textContent = "Auto-Match tvg-id"; }
  }
}

function openEpgAssignDialog(itemId) {
  const playlist = state.playlists.find((p) => p.id === epgState.playlistId);
  const item = playlist?.playlist_items?.find((entry) => entry.id === itemId);
  if (!item || !epgState.doc) return;
  const guideChannels = [...epgState.doc.querySelectorAll("channel")].map((node) => {
    const id = node.getAttribute("id") || "";
    const names = [...node.querySelectorAll("display-name")].map((d) => (d.textContent || "").trim()).filter(Boolean);
    const label = names.length ? `${names[0]} (${id})` : id;
    return { id, label, search: `${id} ${names.join(" ")}`.toLowerCase() };
  }).filter((c) => c.id).sort((a, b) => a.label.localeCompare(b.label));

  const chNo = item.metadata?.tvg_chno || item.position || "—";
  $("#epgAssignTitle").textContent = `CH ${chNo} · ${item.title}`;
  $("#epgAssignItemId").value = item.id;
  $("#epgAssignTvgId").value = item.metadata?.tvg_id || "";
  $("#epgAssignError").textContent = "";

  const selectEl = $("#epgAssignSelect");
  const searchEl = $("#epgAssignSearch");
  const renderOptions = (q) => {
    const needle = String(q || "").trim().toLowerCase();
    const list = needle ? guideChannels.filter((c) => c.search.includes(needle)) : guideChannels;
    selectEl.innerHTML = list.length
      ? list.map((c) => `<option value="${escapeHtml(c.id)}">${escapeHtml(c.label)}</option>`).join("")
      : `<option disabled value="">No matching channels in loaded epg.best XMLTV</option>`;
  };
  searchEl.value = item.title.split(/[–\-|(]/)[0].trim();
  renderOptions(searchEl.value);
  searchEl.oninput = () => renderOptions(searchEl.value);
  selectEl.onchange = () => {
    if (selectEl.value) $("#epgAssignTvgId").value = selectEl.value;
  };
  selectEl.ondblclick = () => {
    if (selectEl.value) {
      $("#epgAssignTvgId").value = selectEl.value;
      $("#epgAssignForm").requestSubmit();
    }
  };
  $("#epgAssignDialog").showModal();
}

function renderEpgTimeline() {
  if (!epgState.doc) return;
  const dateText = $("#epgScheduleDate").value || new Date().toISOString().slice(0, 10);
  const dayStart = new Date(`${dateText}T00:00:00`);
  const dayEnd = new Date(dayStart);
  dayEnd.setDate(dayStart.getDate() + 1);
  const query = $("#epgChannelFilter").value.trim().toLowerCase();
  const allProgrammes = [...epgState.doc.querySelectorAll("programme")];
  const guideChannels = [...epgState.doc.querySelectorAll("channel")];
  const matchGuideChannel = buildEpgChannelMatcher(guideChannels);
  const playlist = state.playlists.find((item) => item.id === epgState.playlistId);

  // Pre-index programmes by lowercased channel ID for fast O(1) lookup per row
  const progsByChannel = new Map();
  allProgrammes.forEach((node, index) => {
    const start = xmlTvDate(node.getAttribute("start"));
    const stop = xmlTvDate(node.getAttribute("stop"));
    if (!start || !stop || !(start < dayEnd && stop > dayStart)) return;
    const key = String(node.getAttribute("channel") || "").toLowerCase();
    if (!key) return;
    let bucket = progsByChannel.get(key);
    if (!bucket) { bucket = []; progsByChannel.set(key, bucket); }
    bucket.push({ node, index, start, stop });
  });

  const channelRows = playlist ? sortPlaylistItemsByChannelNumber(playlist.playlist_items)
    .map((item) => {
      const channel = matchGuideChannel(item);
      const matchedId = channel?.getAttribute("id") || item.metadata?.tvg_id || "";
      const programmes = matchedId ? (progsByChannel.get(matchedId.toLowerCase()) || []) : [];
      const hasGuide = Boolean(channel && programmes.length > 0);
      return { channel, item, id: matchedId, programmes, hasGuide };
    })
    : guideChannels.map((channel) => {
      const id = channel.getAttribute("id") || "";
      const programmes = id ? (progsByChannel.get(id.toLowerCase()) || []) : [];
      return { channel, item: null, id, programmes, hasGuide: programmes.length > 0 };
    });

  const matchedTotal = channelRows.filter((r) => r.hasGuide).length;
  const unmatchedTotal = channelRows.length - matchedTotal;
  if ($("#epgCountAll")) $("#epgCountAll").textContent = String(channelRows.length);
  if ($("#epgCountMatched")) $("#epgCountMatched").textContent = String(matchedTotal);
  if ($("#epgCountUnmatched")) $("#epgCountUnmatched").textContent = String(unmatchedTotal);
  if ($("#studioTabEpgBadge") && channelRows.length) {
    $("#studioTabEpgBadge").textContent = `${matchedTotal}/${channelRows.length}`;
  }

  const filterMode = epgState.matchFilter || "all";
  const channels = channelRows.filter(({ channel, item, id, hasGuide }) => {
    if (filterMode === "matched" && !hasGuide) return false;
    if (filterMode === "unmatched" && hasGuide) return false;
    const label = `${id} ${item?.title || channel?.querySelector("display-name")?.textContent || ""} ${item?.metadata?.tvg_chno || ""}`.toLowerCase();
    return label.includes(query);
  });
  const dayHours = Math.round((dayEnd.getTime() - dayStart.getTime()) / 3_600_000);
  const hours = Array.from({ length: dayHours }, (_, hour) => {
    const time = new Date(dayStart.getTime() + hour * 3_600_000);
    return `<span class="epg-hour" style="left:${hour * 100}px">${time.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit", hourCycle: "h23" })}</span>`;
  }).join("");
  const rows = channels.map(({ channel, item, id, programmes, hasGuide }) => {
    const name = item?.title || channel?.querySelector("display-name")?.textContent || id || "Unmapped channel";
    const number = item?.metadata?.tvg_chno || (guidePilot() ? "—" : item?.position || "—");
    const icon = item?.metadata?.tvg_logo || channel?.querySelector("icon")?.getAttribute("src");
    const canAssign = Boolean(item && !hasGuide);
    return `<div class="epg-channel-line${hasGuide ? "" : " is-unmatched"}">
      <button class="epg-channel-label" data-channel-id="${escapeHtml(channel && hasGuide ? id : "")}" data-assign-item-id="${escapeHtml(canAssign ? item.id : "")}" ${channel || canAssign ? "" : "disabled"}>${icon ? `<img src="${escapeHtml(icon)}" alt="">` : "<span>▣</span>"}<span><strong>CH ${escapeHtml(number)} · ${escapeHtml(name)}</strong><small>${hasGuide ? escapeHtml(id) : `${id ? `${escapeHtml(id)} · ` : ""}No schedule · click to assign tvg-id`}</small></span></button>
      <div class="epg-programmes">${programmes.map(({ node, index, start, stop }) => {
        const clippedStart = Math.max(start.getTime(), dayStart.getTime()); const clippedStop = Math.min(stop.getTime(), dayEnd.getTime());
        const left = (clippedStart - dayStart.getTime()) / 36_000; const width = Math.max(28, (clippedStop - clippedStart) / 36_000);
        const title = node.querySelector("title")?.textContent || "Untitled programme";
        return `<button class="epg-programme" data-programme-index="${index}" style="left:${left}px;width:${width}px" title="${escapeHtml(title)}"><strong>${escapeHtml(title)}</strong><small>${start.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" })}–${stop.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" })}</small></button>`;
      }).join("")}</div>
    </div>`;
  }).join("");
  const now = new Date();
  const nowLine = now >= dayStart && now < dayEnd ? `<div class="epg-now-line" style="left:${240 + (now - dayStart) / 36_000}px"></div>` : "";
  $("#epgTimeline").innerHTML = channels.length ? `<div class="epg-grid" style="--epg-day-width:${dayHours * 100}px">${nowLine}<div class="epg-hours"><div class="epg-corner">${playlist ? "ASSIGNED CH" : "CHANNEL"}</div><div class="epg-hour-scale">${hours}</div></div>${rows}</div>` : `<div class="epg-empty">${filterMode === "unmatched" && !query ? "Every channel in this playlist has schedule data!" : "No channels match this filter."}</div>`;
  if (guidePilot() && channels.length) {
    $("#epgTimeline").insertAdjacentHTML("beforeend", `<div class="operator-programmes">${channels.map(({channel, item, id, programmes, hasGuide}) => {
      const title = item?.title || channel?.querySelector("display-name")?.textContent || id;
      const number = item?.metadata?.tvg_chno || "—";
      const entries = [...programmes].sort((a, b) => a.start - b.start).map(({ node, index, start }) =>
        `<li><time datetime="${start.toISOString()}">${start.toLocaleTimeString([], { hour: "numeric", minute: "2-digit" })}</time><button type="button" class="secondary" data-mobile-programme="${index}">${escapeHtml(node.querySelector("title")?.textContent || "Untitled programme")}</button></li>`).join("");
      const mapping = item ? `<button type="button" class="secondary operator-mobile-mapping" data-mobile-mapping="${escapeHtml(item.id)}">EPG mapping</button>` : "";
      return `<details><summary>${escapeHtml(number)} · ${escapeHtml(title)}${hasGuide ? "" : " · Unmatched"}</summary>${entries ? `<ol>${entries}</ol>` : "<p>No guide listings for this date.</p>"}${mapping}</details>`;
    }).join("")}</div>`);
    $$("[data-mobile-programme]").forEach((button) => button.addEventListener("click", () => openEpgProgrammeEditor(Number(button.dataset.mobileProgramme))));
    $$("[data-mobile-mapping]").forEach((button) => button.addEventListener("click", () => openEpgAssignDialog(button.dataset.mobileMapping)));
  }
  $$(".epg-channel-label:not([disabled])").forEach((button) => button.addEventListener("click", () => {
    if (button.dataset.assignItemId) openEpgAssignDialog(button.dataset.assignItemId);
    else if (button.dataset.channelId) openEpgChannelEditor(button.dataset.channelId);
  }));
  $$(".epg-programme").forEach((button) => button.addEventListener("click", () => openEpgProgrammeEditor(Number(button.dataset.programmeIndex))));
}

function markEpgDirty() {
  epgState.dirty = true;
  epgNotice("Unsaved guide changes · Publish EPG when ready.");
  renderEpgTimeline();
  renderGuideDeliveryStatus();
}

function openEpgChannelEditor(channelId = "") {
  const channel = channelId ? [...epgState.doc.querySelectorAll("channel")].find((node) => node.getAttribute("id") === channelId) : null;
  $("#epgOriginalChannelId").value = channelId;
  $("#epgChannelId").value = channelId;
  $("#epgChannelName").value = channel?.querySelector("display-name")?.textContent || "";
  $("#epgChannelIcon").value = channel?.querySelector("icon")?.getAttribute("src") || "";
  $("#epgChannelDialogTitle").textContent = channel ? "Edit EPG channel" : "Add EPG channel";
  $("#epgDeleteChannel").classList.toggle("hidden", !channel);
  $("#epgChannelError").textContent = "";
  $("#epgChannelDialog").showModal();
}

function openEpgProgrammeEditor(index = -1) {
  const programmes = [...epgState.doc.querySelectorAll("programme")];
  const node = index >= 0 ? programmes[index] : null;
  const channels = [...epgState.doc.querySelectorAll("channel")];
  $("#epgProgrammeIndex").value = String(index);
  $("#epgProgrammeChannel").innerHTML = channels.map((channel) => `<option value="${escapeHtml(channel.getAttribute("id"))}">${escapeHtml(channel.querySelector("display-name")?.textContent || channel.getAttribute("id"))}</option>`).join("");
  $("#epgProgrammeChannel").value = node?.getAttribute("channel") || channels[0]?.getAttribute("id") || "";
  $("#epgProgrammeTitle").value = node?.querySelector("title")?.textContent || "";
  const defaultStart = new Date(`${$("#epgScheduleDate").value}T12:00:00`);
  $("#epgProgrammeStart").value = localInputValue(xmlTvDate(node?.getAttribute("start")) || defaultStart);
  $("#epgProgrammeEnd").value = localInputValue(xmlTvDate(node?.getAttribute("stop")) || new Date(defaultStart.getTime() + 3_600_000));
  $("#epgProgrammeCategory").value = node?.querySelector("category")?.textContent || "";
  $("#epgProgrammeSubtitle").value = node?.querySelector("sub-title")?.textContent || "";
  $("#epgProgrammeDescription").value = node?.querySelector("desc")?.textContent || "";
  $("#epgProgrammeDialogTitle").textContent = node ? "Edit programme" : "Add programme";
  $("#epgDeleteProgramme").classList.toggle("hidden", !node);
  $("#epgProgrammeError").textContent = "";
  if (!channels.length) { toast("Add an EPG channel first."); return; }
  $("#epgProgrammeDialog").showModal();
}

function replaceChildText(parent, tag, value) {
  parent.querySelectorAll(`:scope > ${tag}`).forEach((node) => node.remove());
  if (!value) return;
  const node = epgState.doc.createElement(tag); node.setAttribute("lang", "en"); node.textContent = value; parent.appendChild(node);
}

function downloadEpgDocument(gzip) {
  let blob = new Blob([serializeEpg()], { type: "application/xml;charset=utf-8" });
  const finish = (download, suffix) => { const url = URL.createObjectURL(download); const link = document.createElement("a"); link.href = url; link.download = `glz-guide.${suffix}`; link.click(); URL.revokeObjectURL(url); };
  if (!gzip) return finish(blob, "xml");
  if (!("CompressionStream" in window)) return toast("This browser cannot create gzip files.");
  new Response(blob.stream().pipeThrough(new CompressionStream("gzip"))).blob().then((result) => finish(result, "xml.gz"));
}

$("#epgPlaylistSelect")?.addEventListener("change", (event) => {
  state.selectedStudioPlaylistId = event.target.value;
  renderOperatorScope();
  loadManagedEpg(event.target.value);
});
$("#epgScheduleDate")?.addEventListener("change", renderEpgTimeline);
$("#epgChannelFilter")?.addEventListener("input", renderEpgTimeline);
$("#epgOpenButton")?.addEventListener("click", () => {
  $$("#studioEpgPanel .studio-actions-menu[open]").forEach((m) => m.removeAttribute("open"));
  $("#epgOpenInput").click();
});
$("#epgOpenInput")?.addEventListener("change", async (event) => {
  const file = event.target.files?.[0];
  event.target.value = "";
  if (!file) return;
  const read = managedEpgRead;
  try {
    const guide = parseXmlTv(await readGuideFile(file));
    if (read !== managedEpgRead) return;
    if (guidePilot() && !guide.querySelector("programme")) throw new Error("No programmes found. The previous guide remains available.");
    epgState.sourceUrl = "";
    setEpgDocument(guide, `Loaded ${file.name} · review and publish when ready.`);
  } catch (error) {
    if (read === managedEpgRead) epgNotice(error.message, true);
  }
});
function clientEscapeXml(value = "") {
  return String(value ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&apos;");
}

function clientFastExtractAttr(str, from, to, attrName) {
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

function clientFastExtractDisplayNames(block) {
  const out = [];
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

function clientRewriteXmlTagAttr(block, attrName, newValue) {
  const openEnd = block.indexOf(">");
  if (openEnd === -1) return block;
  const openTag = block.slice(0, openEnd + 1);
  const rest = block.slice(openEnd + 1);
  const safeVal = clientEscapeXml(newValue);
  const re = new RegExp(`(\\b${attrName}\\s*=\\s*)(?:"[^"]*"|'[^']*')`, "i");
  const updatedOpen = re.test(openTag)
    ? openTag.replace(re, `$1"${safeVal}"`)
    : openTag.replace(/(\s*\/?>)$/, ` ${attrName}="${safeVal}"$1`);
  return updatedOpen + rest;
}

function clientParseXmltvStampMs(raw) {
  const m = String(raw || "").trim().match(/^(\d{4})(\d{2})(\d{2})(\d{2})(\d{2})(\d{2})(?:\s*([+-])(\d{2})(\d{2}))?/);
  if (!m) return 0;
  const baseUtc = Date.UTC(Number(m[1]), Number(m[2]) - 1, Number(m[3]), Number(m[4]), Number(m[5]), Number(m[6]));
  if (!m[7]) return baseUtc;
  const sign = m[7] === "-" ? -1 : 1;
  return baseUtc - sign * (Number(m[8]) * 60 + Number(m[9])) * 60_000;
}

const CLIENT_FOREIGN_COUNTRY_CODES = new Set([
  "de", "fr", "it", "nl", "pl", "pt", "br", "tr", "ru", "se", "no", "dk", "fi",
  "at", "ch", "be", "gr", "cz", "hu", "ro", "bg", "hr", "rs", "sk", "si", "ua",
  "il", "ae", "sa", "eg", "jp", "kr", "cn", "in", "za", "au", "nz", "uk", "gb", "ie"
]);

const CLIENT_AMERICAS_SPANISH_CODES = new Set([
  "mx", "es", "ar", "cl", "co", "pe", "ve", "do", "gt", "hn", "sv", "ni", "cr", "pa", "ec", "bo", "py", "uy", "latam"
]);

const CLIENT_FOREIGN_LANGS = new Set([
  "de", "fr", "it", "nl", "pl", "pt", "tr", "ru", "sv", "no", "da", "fi",
  "el", "cs", "hu", "ro", "bg", "hr", "sr", "sk", "sl", "uk", "he", "ar", "ja", "ko", "zh"
]);

function clientNormalizeCountryCode(raw) {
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

function clientExtractEpgCountryCode(epgId, block = "") {
  const trimmed = String(epgId || "").trim();
  if (trimmed) {
    const tail = trimmed.match(/\.([a-z]{2}|usa|latam)(?:_?[a-z0-9]+)?$/i);
    if (tail) {
      const code = clientNormalizeCountryCode(tail[1]);
      if (code === "us" || code === "pr" || code === "ca" || CLIENT_FOREIGN_COUNTRY_CODES.has(code) || CLIENT_AMERICAS_SPANISH_CODES.has(code)) {
        return code;
      }
    }
    const lead = trimmed.match(/^([a-z]{2}|usa|latam)\s*[:|\-]/i);
    if (lead) {
      const code = clientNormalizeCountryCode(lead[1]);
      if (code === "us" || code === "pr" || code === "ca" || CLIENT_FOREIGN_COUNTRY_CODES.has(code) || CLIENT_AMERICAS_SPANISH_CODES.has(code)) {
        return code;
      }
    }
  }
  if (block) {
    const dnPos = block.indexOf("<display-name");
    if (dnPos !== -1) {
      const dnEnd = block.indexOf(">", dnPos + 13);
      if (dnEnd !== -1) {
        const lang = clientFastExtractAttr(block, dnPos + 13, dnEnd, "lang").toLowerCase().slice(0, 2);
        if (lang && CLIENT_FOREIGN_LANGS.has(lang)) return clientNormalizeCountryCode(lang);
      }
    }
  }
  return "";
}

function clientIsEpgCountryAllowed(epgCountry, target, tier) {
  if (tier >= 5 || !epgCountry) return true;
  if (target.explicitCountry) {
    if (epgCountry === target.explicitCountry) return true;
    if ((target.explicitCountry === "us" || target.explicitCountry === "pr") && (epgCountry === "us" || epgCountry === "pr")) {
      return true;
    }
    if (CLIENT_FOREIGN_COUNTRY_CODES.has(epgCountry)) return false;
    if (CLIENT_AMERICAS_SPANISH_CODES.has(epgCountry) && !target.allowLatino && !target.allowInternational) return false;
    return true;
  }
  if (CLIENT_FOREIGN_COUNTRY_CODES.has(epgCountry)) return target.allowInternational;
  if (CLIENT_AMERICAS_SPANISH_CODES.has(epgCountry)) return target.allowLatino || target.allowInternational;
  return true;
}

function clientScoreFeedPreference(epgId, displayNames, target, epgCountry) {
  const combined = `${epgId} ${displayNames.join(" ")}`.toLowerCase();
  let score = 0;
  if (target.explicitCountry && epgCountry === target.explicitCountry) {
    score += 300;
  } else if (epgCountry === "us" || epgCountry === "pr") {
    score += 250;
  } else if (CLIENT_FOREIGN_COUNTRY_CODES.has(epgCountry)) {
    score -= 250;
  } else if (CLIENT_AMERICAS_SPANISH_CODES.has(epgCountry) && !target.allowLatino) {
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

function clientExtractStarliteUrlTvgId(mediaUrl) {
  const m = String(mediaUrl || "").match(/\/livetv\.epg\/([^/?#]+?)\.(?:m3u8|ts)(?:[?#]|$)/i);
  return m ? decodeURIComponent(m[1]).trim() : "";
}

function clientBuildPlaylistMatchIndex(items) {
  const targets = [];
  const byExactId = new Map();
  const byStrictId = new Map();
  const byCallsign = new Map();
  const byRelaxedId = new Map();
  const byTitleStrict = new Map();
  const byTitleRelaxed = new Map();

  const add = (map, key, target) => {
    if (!key || key.length < 2) return;
    const list = map.get(key);
    if (!list) map.set(key, [target]);
    else if (!list.includes(target)) list.push(target);
  };

  for (let i = 0; i < items.length; i++) {
    const item = items[i];
    const itemId = String(item.id || `item-${i}`);
    const meta = (item.metadata && typeof item.metadata === "object") ? item.metadata : {};
    const existingTvgId = String(meta.tvg_id || meta.tvgId || "").trim();
    const callsignMeta = String(meta.callsign || "").trim();
    const title = String(item.title || "").trim();
    const group = String(meta.group || "").trim();
    const urlHintId = !existingTvgId ? clientExtractStarliteUrlTvgId(item.media_url) : "";
    const effectiveId = existingTvgId || urlHintId;
    const combinedHint = `${effectiveId} ${title} ${group}`;
    const prefersWest = /\b(west|western|pacific)\b/i.test(`${effectiveId} ${title}`);
    const explicitCountry = clientExtractEpgCountryCode(effectiveId) || clientExtractEpgCountryCode(title);
    const allowLatino = CLIENT_AMERICAS_SPANISH_CODES.has(explicitCountry) ||
      explicitCountry === "pr" ||
      /\b(latino|spanish|espanol|español|mexico|puerto\s*rico|deportes|univision|telemundo|unimas|galavision|caracol|rcn|azteca|televisa|pasiones|estrella|wapa|teleonce)\b/i.test(combinedHint);
    const allowInternational = CLIENT_FOREIGN_COUNTRY_CODES.has(explicitCountry) ||
      /\b(international|internacional|europe|uk|british|bbc|rai|tve|france|germany|deutsch|italia|arabic|asian|india|korea|japan)\b/i.test(combinedHint);
    const target = { itemId, item, existingTvgId, prefersWest, explicitCountry, allowLatino, allowInternational };
    targets.push(target);

    if (effectiveId) {
      add(byExactId, effectiveId.toLowerCase(), target);
      add(byStrictId, stripEpgCountryAndFeed(effectiveId), target);
      add(byRelaxedId, stripEpgRelaxed(effectiveId), target);
      for (const cs of extractClientBroadcastCallsigns(effectiveId)) add(byCallsign, cs, target);
    }
    if (callsignMeta) {
      for (const cs of extractClientBroadcastCallsigns(callsignMeta)) add(byCallsign, cs, target);
    }
    if (title) {
      add(byTitleStrict, stripEpgCountryAndFeed(title), target);
      add(byTitleRelaxed, stripEpgRelaxed(title), target);
      for (const cs of extractClientBroadcastCallsigns(title)) add(byCallsign, cs, target);
    }
  }
  return { targets, byExactId, byStrictId, byCallsign, byRelaxedId, byTitleStrict, byTitleRelaxed };
}

async function clientStreamFilterSingleEpgUrl(epgUrl, index, completedItemIds, nowMs) {
  const response = await fetch(`/api/v1/admin/epg/proxy?url=${encodeURIComponent(epgUrl)}`, {
    headers: { authorization: `Bearer ${state.session.access_token}` }
  });
  if (!response.ok) {
    const errBody = await response.json().catch(() => ({}));
    throw new Error(errBody.error || `HTTP ${response.status}`);
  }
  if (!response.body) throw new Error("Empty response stream");

  const rawReader = response.body.getReader();
  const first = await rawReader.read();
  if (first.done || !first.value) {
    rawReader.releaseLock();
    throw new Error("Empty EPG stream");
  }
  const firstChunk = first.value;
  const isGzipMagic = firstChunk.length >= 2 && firstChunk[0] === 0x1f && firstChunk[1] === 0x8b;

  const byteStream = new ReadableStream({
    start(ctrl) { ctrl.enqueue(firstChunk); },
    async pull(ctrl) {
      const next = await rawReader.read();
      if (next.done) ctrl.close();
      else if (next.value) ctrl.enqueue(next.value);
    },
    cancel(reason) { return rawReader.cancel(reason); }
  });

  const plainBytes = isGzipMagic
    ? byteStream.pipeThrough(new DecompressionStream("gzip"))
    : byteStream;
  const textReader = plainBytes.pipeThrough(new TextDecoderStream("utf-8")).getReader();

  const candidatesByItem = new Map();
  const epgKeyToItems = new Map();
  const hasCallsigns = index.byCallsign.size > 0;
  const windowStart = nowMs - 3 * 3600_000;
  const windowEnd = nowMs + 48 * 3600_000;

  let buffer = "";

  const processChannelBlock = (block) => {
    const openEnd = block.indexOf(">");
    const epgRawId = clientFastExtractAttr(block, 0, openEnd === -1 ? block.length : openEnd, "id");
    const epgKey = epgRawId.toLowerCase();
    if (!epgKey) return;

    const displayNames = clientFastExtractDisplayNames(block);
    const candidates = new Map();
    const offer = (list, tier) => {
      if (!list) return;
      for (const target of list) {
        if (completedItemIds.has(target.itemId)) continue;
        const prev = candidates.get(target) ?? 0;
        if (tier > prev) candidates.set(target, tier);
      }
    };

    offer(index.byExactId.get(epgKey), 5);
    const strictKey = stripEpgCountryAndFeed(epgRawId);
    const relaxedKey = stripEpgRelaxed(epgRawId);
    if (strictKey) {
      offer(index.byStrictId.get(strictKey), 4);
      offer(index.byTitleStrict.get(strictKey), 1);
    }
    if (hasCallsigns) {
      const callsigns = new Set(extractClientBroadcastCallsigns(epgRawId));
      for (const dn of displayNames) {
        for (const cs of extractClientBroadcastCallsigns(dn)) callsigns.add(cs);
      }
      for (const cs of callsigns) offer(index.byCallsign.get(cs), 3);
    }
    if (relaxedKey) {
      offer(index.byRelaxedId.get(relaxedKey), 2);
      offer(index.byTitleRelaxed.get(relaxedKey), 1);
    }
    for (const dn of displayNames) {
      const dnStrict = stripEpgCountryAndFeed(dn);
      const dnRelaxed = stripEpgRelaxed(dn);
      if (dnStrict) {
        offer(index.byStrictId.get(dnStrict), 2);
        offer(index.byTitleStrict.get(dnStrict), 1);
      }
      if (dnRelaxed) {
        offer(index.byRelaxedId.get(dnRelaxed), 1);
        offer(index.byTitleRelaxed.get(dnRelaxed), 1);
      }
    }
    if (!candidates.size) return;

    const epgCountry = clientExtractEpgCountryCode(epgRawId, block);
    const trimmedBlock = block.trim();
    for (const [target, tier] of candidates.entries()) {
      if (!clientIsEpgCountryAllowed(epgCountry, target, tier)) continue;
      const score = tier * 100 + clientScoreFeedPreference(epgRawId, displayNames, target, epgCountry);
      let candMap = candidatesByItem.get(target.itemId);
      if (!candMap) {
        candMap = new Map();
        candidatesByItem.set(target.itemId, candMap);
      }
      const existing = candMap.get(epgKey);
      if (existing && existing.score >= score) continue;
      if (!existing && candMap.size >= 5) {
        let worstKey = "";
        let worstScore = Infinity;
        for (const [k, v] of candMap.entries()) {
          if (v.score < worstScore) { worstScore = v.score; worstKey = k; }
        }
        if (score <= worstScore) continue;
        candMap.delete(worstKey);
        epgKeyToItems.get(worstKey)?.delete(target.itemId);
      }
      const targetCanonicalId = target.existingTvgId || epgRawId;
      const rewritten = epgRawId !== targetCanonicalId;
      const channelBlock = rewritten
        ? clientRewriteXmlTagAttr(trimmedBlock, "id", targetCanonicalId)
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
        set = new Set();
        epgKeyToItems.set(epgKey, set);
      }
      set.add(target.itemId);
    }
  };

  const processProgrammeBlock = (block, epgKey, progRawCh) => {
    const itemIds = epgKeyToItems.get(epgKey);
    if (!itemIds || !itemIds.size) return;
    const openEnd = block.indexOf(">");
    const limit = openEnd === -1 ? block.length : openEnd;
    const startMs = clientParseXmltvStampMs(clientFastExtractAttr(block, 0, limit, "start"));
    const stopMs = clientParseXmltvStampMs(clientFastExtractAttr(block, 0, limit, "stop"));
    if (stopMs > 0 && stopMs < windowStart) return;
    if (startMs > 0 && startMs > windowEnd) return;
    const trimmed = block.trim();
    for (const itemId of itemIds) {
      const entry = candidatesByItem.get(itemId)?.get(epgKey);
      if (!entry) continue;
      const outBlock = progRawCh !== entry.targetCanonicalId
        ? clientRewriteXmlTagAttr(trimmed, "channel", entry.targetCanonicalId)
        : trimmed;
      entry.programmes.push(outBlock);
    }
  };

  const drainBuffer = (isFinal) => {
    let pos = 0;
    const len = buffer.length;
    let nextChIdx = buffer.indexOf("<channel", 0);
    let nextPrIdx = buffer.indexOf("<programme", 0);
    while (pos < len) {
      if (nextChIdx !== -1 && nextChIdx < pos) nextChIdx = buffer.indexOf("<channel", pos);
      if (nextPrIdx !== -1 && nextPrIdx < pos) nextPrIdx = buffer.indexOf("<programme", pos);

      let startIdx = -1;
      let kind = null;
      if (nextChIdx !== -1 && (nextPrIdx === -1 || nextChIdx < nextPrIdx)) {
        startIdx = nextChIdx;
        kind = "channel";
      } else if (nextPrIdx !== -1) {
        startIdx = nextPrIdx;
        kind = "programme";
      }
      if (startIdx === -1) {
        if (!isFinal && len - pos > 32) pos = len - 32;
        else if (isFinal) pos = len;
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
        if (epgKeyToItems.size > 0) {
          const progRawCh = clientFastExtractAttr(buffer, pos + 10, tagEnd, "channel");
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
    if (pos > 0) buffer = pos >= len ? "" : buffer.slice(pos);
  };

  try {
    while (true) {
      const { done, value } = await textReader.read();
      if (done) break;
      if (value) {
        buffer += value;
        drainBuffer(false);
      }
    }
    drainBuffer(true);
  } finally {
    textReader.releaseLock();
  }
  const bestByItem = new Map();
  for (const [itemId, candMap] of candidatesByItem.entries()) {
    let winner = null;
    for (const cand of candMap.values()) {
      if (!winner) { winner = cand; continue; }
      const wHas = winner.programmes.length > 0;
      const cHas = cand.programmes.length > 0;
      if (cHas && !wHas) winner = cand;
      else if (cHas === wHas && cand.score > winner.score) winner = cand;
    }
    if (winner) bestByItem.set(itemId, winner);
  }
  return bestByItem;
}

async function clientStreamFilterEpgUrls(items, urls, onProgress) {
  const index = clientBuildPlaylistMatchIndex(items);
  const finalByItem = new Map();
  const completedItemIds = new Set();
  const sourcesUsed = [];
  const failedSources = [];
  const nowMs = Date.now();

  const rankUrl = (u) => {
    const l = String(u || "").toLowerCase();
    if (l.includes("glz-master-epg.xml")) return 0;
    if (l.includes("cablerebel.com")) return 1;
    if (l.includes("epg_ripper_us2") || l.includes("epg_ripper_us_sports1")) return 2;
    if (l.includes("vcicio.github.io") || l.includes("merged_epg") || l.includes("us_locals1")) return 4;
    if (l.includes("epg.tvnow.best") || l.includes("epg.starlite.best")) return 9;
    return 3;
  };
  const orderedUrls = [...urls].sort((a, b) => rankUrl(a) - rankUrl(b));

  for (let i = 0; i < orderedUrls.length; i++) {
    if (completedItemIds.size >= index.targets.length && index.targets.length > 0) break;
    const url = orderedUrls[i];
    let host = url;
    try { host = new URL(url).hostname; } catch { /* ignore */ }
    onProgress?.(`Streaming ${i + 1}/${orderedUrls.length}: ${host} (${finalByItem.size}/${index.targets.length} matched so far)…`);
    try {
      const sourceMatches = await clientStreamFilterSingleEpgUrl(url, index, completedItemIds, nowMs);
      sourcesUsed.push(host);
      for (const [itemId, entry] of sourceMatches.entries()) {
        const prev = finalByItem.get(itemId);
        const shouldReplace =
          !prev ||
          (prev.programmes.length === 0 && entry.programmes.length > 0) ||
          (entry.programmes.length > 0 && entry.tier > prev.tier);
        if (shouldReplace) finalByItem.set(itemId, entry);
        const active = finalByItem.get(itemId);
        if (active && active.programmes.length > 0 && active.tier >= 3) {
          completedItemIds.add(itemId);
        }
      }
    } catch (err) {
      failedSources.push(`${host} (${err?.message || "unreachable"})`);
    }
  }

  if (!sourcesUsed.length) {
    throw new Error(`Could not fetch any EPG source (${failedSources.join("; ")})`);
  }

  const emittedChannels = new Map();
  const emittedProgrammes = [];
  const autoMatchedItems = new Map();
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
    unmatchedTitles: index.targets.filter((t) => !finalByItem.get(t.itemId)?.programmes.length)
      .map((t) => String(t.item.title || "").trim() || "Untitled channel"),
    rewrittenCount,
    autoMatchedItems,
    sourcesUsed,
    failedSources
  };
}

$("#epgFetchButton")?.addEventListener("click", async () => {
  const playlistId = epgState.playlistId;
  const guideRead = managedEpgRead;
  const raw = $("#epgFetchUrl").value.trim();
  const urls = raw.split(/[\r\n]+/).map((u) => u.trim()).filter(Boolean);
  if (!urls.length) return epgNotice("Enter one or more HTTPS XMLTV URLs (one per line).", true);
  const btn = $("#epgFetchButton");
  const prevLabel = btn?.textContent || "Fetch & Merge";
  if (btn) { btn.disabled = true; btn.textContent = "Filtering…"; }
  const normalizedMulti = urls.join("\n");
  try {
    const playlist = state.playlists.find((p) => p.id === playlistId);
    const items = playlist?.playlist_items || [];
    if (items.length > 0 && typeof DecompressionStream !== "undefined") {
      // Stream raw bytes through zero-CPU Worker proxy and gunzip/filter/rewrite in browser
      const filtered = await clientStreamFilterEpgUrls(items, urls, (statusText) => {
        if (guideRead === managedEpgRead) epgNotice(statusText);
      });
      if (guideRead !== managedEpgRead) return;
      if (!filtered.programmeCount) throw new Error("No matching programmes were found. The published guide remains available.");
      epgState.sourceUrl = normalizedMulti;
      $("#epgFetchUrl").value = normalizedMulti;
      const hosts = filtered.sourcesUsed.join(" + ");
      const failedNote = filtered.failedSources.length ? ` · skipped ${filtered.failedSources.join("; ")}` : "";
      const rewriteNote = filtered.rewrittenCount > 0 ? ` (${filtered.rewrittenCount} ID${filtered.rewrittenCount === 1 ? "" : "s"} normalized)` : "";
      setEpgDocument(
        parseXmlTv(filtered.xml),
        `Matched ${filtered.matchedItemCount}/${filtered.totalItems} channels${rewriteNote} · ${filtered.programmeCount} programmes from ${hosts}${failedNote} · review and click Publish EPG.`,
        { sourceWarning: filtered.failedSources.join("; ") }
      );
      return;
    }

    epgNotice(urls.length > 1 ? `Fetching & merging ${urls.length} EPG sources…` : "Fetching and validating guide…");
    const query = new URLSearchParams({ url: normalizedMulti });
    if (playlistId) query.set("playlistId", playlistId);
    const response = await fetch(`/api/v1/admin/epg/fetch?${query.toString()}`, { headers: { authorization: `Bearer ${state.session.access_token}` } });
    if (!response.ok) {
      const result = await response.json().catch(() => ({}));
      throw new Error(result.error || "Could not fetch guide.");
    }
    const xmlText = await response.text();
    if (guideRead !== managedEpgRead) return;
    epgState.sourceUrl = normalizedMulti;
    $("#epgFetchUrl").value = normalizedMulti;
    const hosts = [...new Set(urls.map((u) => { try { return new URL(u).hostname; } catch { return u; } }))].join(" + ");
    const guide = parseXmlTv(xmlText);
    if (!guide.querySelector("programme")) throw new Error("No matching programmes were found. The published guide remains available.");
    const failed = response.headers.get("x-epg-failed-sources") || "";
    setEpgDocument(guide, `Merged ${urls.length} sources (${hosts})${failed ? ` · Sources skipped: ${failed}` : ""} · review and publish when ready.`, { sourceWarning: failed });
  } catch (error) {
    if (guideRead === managedEpgRead) epgNotice(error.message, true);
  } finally {
    if (btn) { btn.disabled = false; btn.textContent = prevLabel; }
  }
});
$("#epgPublish")?.addEventListener("click", async () => {
  if (!epgState.playlistId || !epgState.doc) return epgNotice("Select a playlist and load a guide first.", true);
  const { playlistId, sourceUrl } = epgState;
  const guideRead = managedEpgRead;
  $("#epgPublish").disabled = true;
  try {
    const serialized = serializeEpg();
    if (!serialized.includes("<programme")) {
      throw new Error("Guide contains 0 current programmes — fetch fresh EPG sources before publishing.");
    }
    const reviewed = guidePilot();
    if (reviewed) {
      const playlist = state.playlists.find((item) => item.id === playlistId);
      if (!await reviewOperatorAction({
        title: "Publish reviewed guide",
        summary: `${playlist?.title || "Selected playlist"} · ${guideChanges(epgState.doc)}.`,
        targets: epgState.sourceWarning ? [`Source warning: ${epgState.sourceWarning}`] : [],
        action: "Publish guide"
      }) || guideRead !== managedEpgRead) return;
    }
    const shouldIncludeXml = reviewed || !epgState.sourceUrl || epgState.dirty || serialized.length <= 25_000_000;
    const payload = {
      name: `${state.playlists.find((p) => p.id === playlistId)?.title || "GLZ TV"} Guide`,
      sourceUrl: sourceUrl || null,
      ...(reviewed && epgState.sourceWarning ? { sourceWarning: epgState.sourceWarning.slice(0, 500) } : {}),
      ...(shouldIncludeXml ? { xml: serialized } : {})
    };
    const result = await api(`/api/v1/admin/playlists/${playlistId}/guide`, { method: "PUT", body: JSON.stringify(payload) });
    if (reviewed) {
      if (guideRead === managedEpgRead) {
        epgState.publishedGuide = result.guide;
        setEpgDocument(epgState.doc, "Guide published. Review device delivery to queue a push.", { published: true });
      }
      showToast("Guide published.", "success");
      return;
    }
    const pushed = await api(`/api/v1/admin/playlists/${playlistId}/push`, { method: "POST" });
    if (guideRead !== managedEpgRead) return;
    epgState.dirty = false;
    if (result.autoMatchedTvgIds > 0 && typeof loadPlaylists === "function") {
      await loadPlaylists().catch(() => {});
      renderEpgTimeline();
    }
    if (guideRead !== managedEpgRead) return;
    epgNotice(`${result.guide.channel_count} channels · ${result.guide.programme_count} programmes published and pushed to ${pushed.pushedDevices} TV${pushed.pushedDevices === 1 ? "" : "s"}.${sourceUrl ? " Automatic 6h source refresh is active." : ""}`);
    toast("EPG published.");
  } catch (error) {
    if (guideRead === managedEpgRead) epgNotice(error.message, true);
    else showToast(error.message, "error");
  } finally {
    if (guideRead === managedEpgRead) {
      if (guidePilot()) renderGuideDeliveryStatus();
      else $("#epgPublish").disabled = false;
    }
  }
});
const closeEpgMenus = () => $$("#studioEpgPanel .studio-actions-menu[open]").forEach((m) => m.removeAttribute("open"));
$("#epgSyncMasterBtn")?.addEventListener("click", async () => {
  const playlistId = $("#epgPlaylistSelect")?.value || epgState.playlistId;
  if (!playlistId) return epgNotice("Select a TV playlist first.", true);
  if (guidePilot()) {
    const current = $("#epgFetchUrl").value;
    $("#epgFetchUrl").value = [...new Set([GLZ_MASTER_EPG_URL, ...current.split(/[\r\n]+/).filter(Boolean)])].join("\n");
    $("#epgFetchButton").click();
    return;
  }
  const btn = $("#epgSyncMasterBtn");
  if (btn) btn.disabled = true;
  try {
    await syncSinglePlaylistEpg(playlistId, {
      onStatus: (msg, isErr) => epgNotice(msg, isErr),
      reloadTimeline: true
    });
  } finally {
    if (btn) btn.disabled = false;
  }
});
$("#epgSourcesToggle")?.addEventListener("click", () => {
  const drawer = $("#epgSourcesDrawer");
  const btn = $("#epgSourcesToggle");
  if (!drawer) return;
  const open = drawer.classList.toggle("hidden") === false;
  if (btn) btn.setAttribute("aria-expanded", String(open));
});
$("#epgResetDefaultSourcesBtn")?.addEventListener("click", () => {
  if ($("#epgFetchUrl")) $("#epgFetchUrl").value = DEFAULT_SMART_EPG_URLS;
  epgNotice("Reset source list to Master EPG + CableRebel + US2 defaults. Click Fetch & Merge URLs to preview.");
});
$("#epgOpenLocalInlineBtn")?.addEventListener("click", () => $("#epgOpenInput")?.click());
$("#epgJumpNowBtn")?.addEventListener("click", () => scrollEpgTimelineToNow(true));
$$("[data-epg-match-filter]").forEach((pill) => {
  pill.addEventListener("click", () => {
    epgState.matchFilter = pill.dataset.epgMatchFilter || "all";
    $$("[data-epg-match-filter]").forEach((p) => p.classList.toggle("is-active", p === pill));
    renderEpgTimeline();
  });
});
$("#epgExportXml")?.addEventListener("click", () => { closeEpgMenus(); downloadEpgDocument(false); });
$("#epgExportGz")?.addEventListener("click", () => { closeEpgMenus(); downloadEpgDocument(true); });
$("#epgAutoMatch")?.addEventListener("click", () => autoMatchPlaylistEpgIds());
$("#epgAddChannel")?.addEventListener("click", () => { closeEpgMenus(); openEpgChannelEditor(); });
$("#epgAddProgramme")?.addEventListener("click", () => { closeEpgMenus(); openEpgProgrammeEditor(); });
$$('[data-close-epg-assign]').forEach((button) => button.addEventListener("click", () => $("#epgAssignDialog").close()));
$("#epgAssignForm")?.addEventListener("submit", async (event) => {
  event.preventDefault();
  const itemId = $("#epgAssignItemId").value;
  const tvgId = $("#epgAssignTvgId").value.trim();
  const playlist = state.playlists.find((p) => p.id === epgState.playlistId);
  const item = playlist?.playlist_items?.find((entry) => entry.id === itemId);
  if (!playlist || !item) return;
  if (!tvgId) {
    $("#epgAssignError").textContent = "Pick a guide channel or enter a tvg-id.";
    return;
  }
  const saveBtn = $("#epgAssignSave");
  if (saveBtn) saveBtn.disabled = true;
  $("#epgAssignError").textContent = "";
  try {
    const nextMeta = { ...(item.metadata || {}), tvg_id: tvgId };
    await api(`/api/v1/admin/playlists/${playlist.id}/items/${item.id}`, {
      method: "PATCH",
      body: JSON.stringify({ metadata: nextMeta })
    });
    item.metadata = nextMeta;
    $("#epgAssignDialog").close();
    renderEpgTimeline();
    toast(`Saved tvg-id "${tvgId}" for ${item.title}.`);
  } catch (error) {
    $("#epgAssignError").textContent = error.message || "Could not save tvg-id.";
  } finally {
    if (saveBtn) saveBtn.disabled = false;
  }
});
$$('[data-close-epg-channel]').forEach((button) => button.addEventListener("click", () => $("#epgChannelDialog").close()));
$$('[data-close-epg-programme]').forEach((button) => button.addEventListener("click", () => $("#epgProgrammeDialog").close()));

$("#epgChannelForm")?.addEventListener("submit", (event) => {
  event.preventDefault(); const oldId = $("#epgOriginalChannelId").value; const newId = $("#epgChannelId").value.trim();
  let channel = oldId ? [...epgState.doc.querySelectorAll("channel")].find((node) => node.getAttribute("id") === oldId) : null;
  if (!channel) { channel = epgState.doc.createElement("channel"); epgState.doc.documentElement.insertBefore(channel, epgState.doc.querySelector("programme")); }
  channel.setAttribute("id", newId); replaceChildText(channel, "display-name", $("#epgChannelName").value.trim()); channel.querySelectorAll(":scope > icon").forEach((node) => node.remove());
  const iconUrl = $("#epgChannelIcon").value.trim(); if (iconUrl) { const icon = epgState.doc.createElement("icon"); icon.setAttribute("src", iconUrl); channel.appendChild(icon); }
  if (oldId && oldId !== newId) [...epgState.doc.querySelectorAll("programme")].filter((node) => node.getAttribute("channel") === oldId).forEach((node) => node.setAttribute("channel", newId));
  $("#epgChannelDialog").close(); markEpgDirty();
});
$("#epgDeleteChannel")?.addEventListener("click", () => { const id = $("#epgOriginalChannelId").value; if (!id || !confirm(`Delete ${id} and all of its programmes?`)) return; [...epgState.doc.querySelectorAll("channel")].find((node) => node.getAttribute("id") === id)?.remove(); [...epgState.doc.querySelectorAll("programme")].filter((node) => node.getAttribute("channel") === id).forEach((node) => node.remove()); $("#epgChannelDialog").close(); markEpgDirty(); });

$("#epgProgrammeForm")?.addEventListener("submit", (event) => {
  event.preventDefault(); const index = Number($("#epgProgrammeIndex").value); let node = [...epgState.doc.querySelectorAll("programme")][index];
  const start = new Date($("#epgProgrammeStart").value); const stop = new Date($("#epgProgrammeEnd").value); if (!(stop > start)) { $("#epgProgrammeError").textContent = "End time must be after start time."; return; }
  if (!node) { node = epgState.doc.createElement("programme"); epgState.doc.documentElement.appendChild(node); }
  node.setAttribute("channel", $("#epgProgrammeChannel").value); node.setAttribute("start", xmlTvStamp(start)); node.setAttribute("stop", xmlTvStamp(stop));
  replaceChildText(node, "title", $("#epgProgrammeTitle").value.trim()); replaceChildText(node, "sub-title", $("#epgProgrammeSubtitle").value.trim()); replaceChildText(node, "category", $("#epgProgrammeCategory").value.trim()); replaceChildText(node, "desc", $("#epgProgrammeDescription").value.trim());
  $("#epgProgrammeDialog").close(); markEpgDirty();
});
$("#epgDeleteProgramme")?.addEventListener("click", () => { const node = [...epgState.doc.querySelectorAll("programme")][Number($("#epgProgrammeIndex").value)]; if (!node || !confirm("Delete this programme?")) return; node.remove(); $("#epgProgrammeDialog").close(); markEpgDirty(); });

// Event Channels UI logic
let eventSearchQuery = "";
let activeSportFilter = "ALL";
let activeProvSport = "ALL";
let providerStreamsData = [];
let providerSearchQuery = "";

$("#eventSearchInput")?.addEventListener("input", (e) => {
  eventSearchQuery = e.target.value.trim().toLowerCase();
  renderEventChannels();
});

$$("[data-sport-filter]").forEach((pill) => {
  pill.addEventListener("click", () => {
    $$("[data-sport-filter]").forEach((p) => p.classList.remove("active"));
    pill.classList.add("active");
    activeSportFilter = pill.dataset.sportFilter;
    renderEventChannels();
  });
});

async function loadEventChannels() {
  try {
    const data = await api("/api/v1/admin/event-channels");
    state.events = data.events || [];
    renderEventChannels();
    updateNavBadges();
  } catch (error) {
    showToast(`Failed to load event channels: ${error.message}`, "error");
  }
}

function isEventActive(event) {
  const primaryOffline = event.is_online === false || String(event.is_online) === "false";
  if (primaryOffline) {
    const hasBackup = typeof event.backup_stream_url === "string" && /^https?:\/\//i.test(event.backup_stream_url.trim());
    const bothOffline = String(event.health_status || "").toLowerCase().includes("primary + backup");
    if (!hasBackup || bothOffline) return false;
  }
  if (event.status === "disabled" || event.status === "expired") return false;
  const start = new Date(event.start_time).getTime();
  const rawEnd = new Date(event.end_time).getTime();
  if (!Number.isFinite(start) || !Number.isFinite(rawEnd)) return true;
  const rawDuration = rawEnd - start;
  const end = (rawDuration > 0 && rawDuration <= 12 * 3600_000) ? rawEnd : start + 3 * 3600_000;
  const preHours = Number.isFinite(Number(event.pre_buffer_hours)) ? Math.min(Math.max(Number(event.pre_buffer_hours), 0), 6) : 0.5;
  const postHours = Number.isFinite(Number(event.post_buffer_hours)) ? Math.min(Math.max(Number(event.post_buffer_hours), 0), 6) : 0.5;
  const now = Date.now();
  return now >= (start - preHours * 3600_000) && now <= (end + postHours * 3600_000);
}

function renderEventChannels() {
  const container = $("#eventsList");
  if (!container) return;

  const query = eventSearchQuery.toLowerCase();
  const filtered = (state.events || []).filter((event) => {
    if (activeSportFilter !== "ALL") {
      const sp = String(event.sport_league || "").toUpperCase();
      const title = String(event.title || "").toUpperCase();
      if (activeSportFilter === "MLB" && !sp.includes("MLB") && !title.includes("MLB")) return false;
      if (activeSportFilter === "NFL" && !sp.includes("NFL") && !title.includes("NFL")) return false;
      if (activeSportFilter === "NBA" && !sp.includes("NBA") && !title.includes("NBA")) return false;
      if (activeSportFilter === "NCAA" && !["NCAA", "NCAAF", "CFB", "COLLEGE FOOTBALL"].some(k => sp.includes(k) || title.includes(k))) return false;
      if (activeSportFilter === "NHL" && !sp.includes("NHL") && !title.includes("NHL")) return false;
      if (activeSportFilter === "UFC" && !["UFC", "MMA", "PFL", "BOXING"].some(k => sp.includes(k) || title.includes(k))) return false;
      if (activeSportFilter === "PPV" && !sp.includes("PPV") && !title.includes("PPV")) return false;
      if (activeSportFilter === "CUSTOM" && event.auto_ingested !== false) return false;
    }
    if (!query) return true;
    const searchStr = `${event.title} ${event.sport_league} ${event.tvg_id} ${event.group_title}`.toLowerCase();
    return searchStr.includes(query);
  });

  const activeCount = (state.events || []).filter(isEventActive).length;
  if ($("#eventCount")) $("#eventCount").textContent = state.events.length;
  if ($("#activeEventCount")) $("#activeEventCount").textContent = activeCount;
  const providerSourceEl = $("#eventsProviderSource");
  if (providerSourceEl) {
    providerSourceEl.textContent = (getSettings().providerFeedUrl || DEFAULT_SETTINGS.providerFeedUrl).replace(/^https?:\/\//i, "");
  }
  updateNavBadges();

  if ($("#eventsEmpty")) $("#eventsEmpty").classList.toggle("hidden", state.events.length > 0);
  if (!filtered.length && state.events.length > 0) {
    const emptyMsg = eventSearchQuery
      ? `No live events match "${escapeHtml(eventSearchQuery)}".`
      : `No live events match the "${escapeHtml(activeSportFilter)}" filter.`;
    container.innerHTML = `<div class="events-filter-empty">${emptyMsg}</div>`;
    return;
  }

  container.innerHTML = filtered.map((event) => {
    const active = isEventActive(event);
    const startDate = new Date(event.start_time);
    const endDate = new Date(event.end_time);

    let statusBadge = `<span class="status-pill online">Active on TVs</span>`;
    if (event.status === "disabled") {
      statusBadge = `<span class="status-pill offline">Disabled</span>`;
    } else if (event.status === "expired" || Date.now() > endDate.getTime() + (event.post_buffer_hours * 3600_000)) {
      statusBadge = `<span class="status-pill offline">Expired</span>`;
    } else if (!active) {
      statusBadge = `<span class="status-pill queued">Scheduled</span>`;
    }

    const hasBackup = typeof event.backup_stream_url === "string" && /^https?:\/\//i.test(event.backup_stream_url.trim());
    const checkedAt = event.last_checked_at ? formatRelativeTime(event.last_checked_at) : "";
    const checkedSuffix = checkedAt && checkedAt !== "Never" ? ` · ${checkedAt}` : "";
    const rawHealth = String(event.health_status || "").trim();
    const isFailoverActive = event.is_online === false && hasBackup && !rawHealth.toLowerCase().includes("primary + backup");

    let healthLabel = "Unchecked";
    let healthClass = "status-pill queued";
    if (!event.last_checked_at && !rawHealth) {
      healthLabel = "Unchecked";
      healthClass = "status-pill queued";
    } else if (isFailoverActive) {
      healthLabel = `Failover Online${checkedSuffix}`;
      healthClass = "status-pill attention";
    } else if (event.is_online === false || String(event.is_online) === "false") {
      healthLabel = `Offline${checkedSuffix}`;
      healthClass = "status-pill offline";
    } else {
      healthLabel = `Online${checkedSuffix}`;
      healthClass = "status-pill online";
    }
    const healthTitle = rawHealth ? ` title="${escapeHtml(rawHealth)}"` : "";
    const healthBadge = `<span class="${healthClass}"${healthTitle}>${escapeHtml(healthLabel)}</span>`;
    const backupBadge = hasBackup
      ? `<span class="meta-pill">${isFailoverActive ? "Failover Active" : "Backup Ready"}</span>`
      : "";

    const leagueBadge = `<span class="meta-pill font-mono">${escapeHtml(event.sport_league || "SPORTS")}</span>`;
    const chnoBadge = `<span class="meta-pill font-mono">CH ${escapeHtml(event.channel_number || "30-01")}</span>`;

    return `
      <article class="group-card" data-id="${event.id}">
        <div class="card-main-info">
          <div class="card-glyph-badge"><svg class="icon"><use href="#icon-events"/></svg></div>
          <div class="card-details">
            <h4>${chnoBadge} ${escapeHtml(event.title)} ${leagueBadge}</h4>
            <p>${escapeHtml(event.group_title || "Major League Sports (Events)")} · tvg-id: <code>${escapeHtml(event.tvg_id)}</code></p>
            <div class="card-meta-pills" style="margin-top:6px;">
              ${statusBadge}
              ${healthBadge}
              ${backupBadge}
              <span class="meta-pill">Game: ${startDate.toLocaleDateString()} ${startDate.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" })} - ${endDate.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" })}</span>
              <span class="meta-pill">Window: -${event.pre_buffer_hours}h / +${event.post_buffer_hours}h</span>
            </div>
          </div>
        </div>
        <div class="card-action-bar">
          <button type="button" class="secondary check-event-health-btn" data-id="${event.id}">Check Health</button>
          <button type="button" class="secondary extend-event-btn" data-id="${event.id}">+1h Window</button>
          <button type="button" class="secondary edit-event-btn" data-id="${event.id}">Edit</button>
          <button type="button" class="danger-button delete-event-btn" data-id="${event.id}">Delete</button>
        </div>
      </article>
    `;
  }).join("");

  $$(".check-event-health-btn").forEach((btn) => btn.addEventListener("click", () => checkSingleEventHealth(btn.dataset.id, btn)));
  $$(".edit-event-btn").forEach((btn) => btn.addEventListener("click", () => openEventDialog(btn.dataset.id)));
  $$(".delete-event-btn").forEach((btn) => btn.addEventListener("click", () => deleteEventChannel(btn.dataset.id)));
  $$(".extend-event-btn").forEach((btn) => btn.addEventListener("click", () => extendEventWindow(btn.dataset.id)));
}

async function openBrowseProviderDialog() {
  const dialog = $("#browseProviderDialog");
  if (!dialog) return;
  $("#providerStreamsList").innerHTML = `<div style="text-align:center; padding:30px; color:var(--text-muted);">Loading provider feed from starlite.best…</div>`;
  dialog.showModal();

  try {
    const res = await api("/api/v1/admin/event-channels/provider-feed");
    providerStreamsData = res.streams || [];
    renderProviderStreams();
  } catch (err) {
    $("#providerStreamsList").innerHTML = `<div style="text-align:center; padding:30px; color:var(--danger,#ef4444);">Failed to load provider feed: ${escapeHtml(err.message)}</div>`;
  }
}

function getVisibleProviderStreams() {
  const query = providerSearchQuery.toLowerCase();
  return providerStreamsData.filter((stream) => {
    if (activeProvSport !== "ALL") {
      const sp = String(stream.sportLeague || "").toUpperCase();
      const title = String(stream.title || "").toUpperCase();
      if (activeProvSport === "MLB" && !sp.includes("MLB") && !title.includes("MLB")) return false;
      if (activeProvSport === "NFL" && !sp.includes("NFL") && !title.includes("NFL")) return false;
      if (activeProvSport === "NBA" && !sp.includes("NBA") && !title.includes("NBA")) return false;
      if (activeProvSport === "NCAA" && !["NCAA", "NCAAF", "CFB", "COLLEGE FOOTBALL"].some(k => sp.includes(k) || title.includes(k))) return false;
      if (activeProvSport === "NHL" && !sp.includes("NHL") && !title.includes("NHL")) return false;
      if (activeProvSport === "UFC" && !["UFC", "MMA", "PFL", "BOXING"].some(k => sp.includes(k) || title.includes(k))) return false;
      if (activeProvSport === "OTHER" && ["MLB", "NFL", "NBA", "NCAA", "NCAAF", "CFB", "COLLEGE FOOTBALL", "NHL", "UFC", "MMA", "PFL", "BOXING"].some(k => sp.includes(k) || title.includes(k))) return false;
    }
    if (!query) return true;
    return `${stream.title} ${stream.sportLeague} ${stream.tvgId} ${stream.groupTitle}`.toLowerCase().includes(query);
  });
}

function renderProviderStreams() {
  const container = $("#providerStreamsList");
  if (!container) return;

  const filtered = getVisibleProviderStreams();
  const existingTvgIds = new Set((state.events || []).map(e => e.tvg_id));

  if (!filtered.length) {
    container.innerHTML = `<div style="text-align:center; padding:30px; color:var(--text-muted);">No provider streams match this filter.</div>`;
    return;
  }

  container.innerHTML = filtered.map((stream, idx) => {
    const alreadyInjected = stream.alreadyInjected || existingTvgIds.has(stream.tvgId);
    const startDate = new Date(stream.startTime);

    const leagueBadge = `<span class="meta-pill font-mono">${escapeHtml(stream.sportLeague || "SPORTS")}</span>`;
    const chnoBadge = `<span class="meta-pill font-mono">CH ${escapeHtml(stream.channelNumber || "30-01")}</span>`;

    const injectBtn = alreadyInjected
      ? `<button type="button" class="secondary small-btn" disabled>Injected</button>`
      : `<button type="button" class="primary small-btn inject-single-btn" data-idx="${idx}">Inject Stream</button>`;

    return `
      <div class="channel-item-row">
        <div class="channel-info-meta">
          <strong>${chnoBadge} ${escapeHtml(stream.title)} ${leagueBadge}</strong>
          <small>
            <span>${escapeHtml(stream.groupTitle)}</span> · 
            <span>tvg-id: <code>${escapeHtml(stream.tvgId)}</code></span> · 
            <span>Game: ${startDate.toLocaleTimeString("en-US", { timeZone: "America/New_York", hour: "2-digit", minute: "2-digit" })} ET</span>
          </small>
        </div>
        <div class="channel-item-actions">
          <button type="button" class="secondary small-btn preview-prov-stream" data-url="${escapeHtml(stream.streamUrl)}" data-title="${escapeHtml(stream.title)}">Test</button>
          ${injectBtn}
        </div>
      </div>
    `;
  }).join("");

  $$(".preview-prov-stream").forEach((btn) => btn.addEventListener("click", () => previewStream(btn.dataset.url, btn.dataset.title, false)));
  $$(".inject-single-btn").forEach((btn) => {
    btn.addEventListener("click", async () => {
      const idx = Number(btn.dataset.idx);
      const stream = filtered[idx];
      if (!stream) return;
      btn.disabled = true;
      btn.textContent = "Injecting…";
      try {
        if (!await reviewScope("library", "shared", "Add provider stream", "Add stream")) { btn.disabled = false; btn.textContent = "Inject Stream"; return; }
        const s = getSettings();
        await api("/api/v1/admin/event-channels/inject-single", {
          method: "POST",
          body: JSON.stringify({
            stream,
            preBufferHours: Number(s.providerPreBuffer ?? DEFAULT_SETTINGS.providerPreBuffer),
            postBufferHours: Number(s.providerPostBuffer ?? DEFAULT_SETTINGS.providerPostBuffer)
          })
        });
        showToast(`Successfully injected "${stream.title}" into live channels!`, "success");
        stream.alreadyInjected = true;
        renderProviderStreams();
        await loadEventChannels();
      } catch (err) {
        showToast(`Injection failed: ${err.message}`, "error");
        btn.disabled = false;
        btn.textContent = "Inject Stream";
      }
    });
  });
}

$("#providerStreamSearch")?.addEventListener("input", (e) => {
  providerSearchQuery = e.target.value.trim().toLowerCase();
  renderProviderStreams();
});

$$("[data-prov-sport]").forEach((pill) => {
  pill.addEventListener("click", () => {
    $$("[data-prov-sport]").forEach((p) => p.classList.remove("active"));
    pill.classList.add("active");
    activeProvSport = pill.dataset.provSport;
    renderProviderStreams();
  });
});

$("#injectAllVisibleBtn")?.addEventListener("click", async () => {
  const visible = getVisibleProviderStreams();
  const existingTvgIds = new Set((state.events || []).map(e => e.tvg_id));
  const toInject = visible.filter(s => !s.alreadyInjected && !existingTvgIds.has(s.tvgId));

  if (!toInject.length) {
    showToast("All visible streams in this filter are already injected!", "info");
    return;
  }

  try {
    if (!await reviewScope("library", "shared", `Add ${toInject.length} provider streams`, "Add streams")) return;
  } catch (error) {
    showToast(error.message, "error");
    return;
  }
  const btn = $("#injectAllVisibleBtn");
  if (btn) btn.disabled = true;
  showToast(`Injecting ${toInject.length} streams...`, "info");

  const s = getSettings();
  const preBufferHours = Number(s.providerPreBuffer ?? DEFAULT_SETTINGS.providerPreBuffer);
  const postBufferHours = Number(s.providerPostBuffer ?? DEFAULT_SETTINGS.providerPostBuffer);
  let successCount = 0;
  for (const stream of toInject) {
    try {
      await api("/api/v1/admin/event-channels/inject-single", {
        method: "POST",
        body: JSON.stringify({ stream, preBufferHours, postBufferHours })
      });
      stream.alreadyInjected = true;
      successCount++;
    } catch (err) {
      console.error("Single stream injection failed:", err);
    }
  }

  showToast(`Successfully injected ${successCount} streams into GLZ TV!`, "success");
  if (btn) btn.disabled = false;
  renderProviderStreams();
  await loadEventChannels();
});

function getConfiguredHealthTimeoutMs() {
  const timeoutSec = Number(getSettings().streamHealthTimeout ?? DEFAULT_SETTINGS.streamHealthTimeout);
  const safeSec = Number.isFinite(timeoutSec) && timeoutSec > 0 ? timeoutSec : DEFAULT_SETTINGS.streamHealthTimeout;
  return Math.min(15_000, Math.max(2_000, Math.round(safeSec * 1000)));
}

async function ingestConMeFeed() {
  const btn = $("#syncConMeFeedBtn");
  if (btn) btn.disabled = true;
  const s = getSettings();
  const feedUrl = s.providerFeedUrl || DEFAULT_SETTINGS.providerFeedUrl;
  const preBufferHours = Number(s.providerPreBuffer ?? DEFAULT_SETTINGS.providerPreBuffer);
  const postBufferHours = Number(s.providerPostBuffer ?? DEFAULT_SETTINGS.providerPostBuffer);
  showToast("Syncing provider feed…", "info");
  try {
    if (!await reviewScope("library", "shared", "Import live feed", "Import feed")) return;
    const res = await api("/api/v1/admin/event-channels/ingest", {
      method: "POST",
      body: JSON.stringify({ url: feedUrl, preBufferHours, postBufferHours })
    });
    showToast(`Successfully ingested ${res.ingestedCount} live event channels from provider!`, "success");
    await loadEventChannels();
  } catch (err) {
    showToast(`Sync failed: ${err.message}`, "error");
  } finally {
    if (btn) btn.disabled = false;
  }
}

async function checkAllStreamHealth() {
  const btn = $("#checkStreamHealthBtn");
  if (btn) btn.disabled = true;
  const timeoutMs = getConfiguredHealthTimeoutMs();
  showToast(`Checking live stream health (${Math.round(timeoutMs / 1000)}s timeout)…`, "info");
  try {
    if (!await reviewScope("library", "shared", "Check live stream health and publish results", "Check streams")) return;
    const res = await api(`/api/v1/admin/event-channels/check-health?timeoutMs=${timeoutMs}`, {
      method: "POST",
      body: JSON.stringify({ timeoutMs })
    });
    const failoverPart = res.failoverCount > 0 ? `, ${res.failoverCount} Failover` : "";
    showToast(`Stream Health Check Complete: ${res.onlineCount} Online${failoverPart}, ${res.offlineCount} Offline`, res.offlineCount > 0 ? "warning" : "success");
    await loadEventChannels();
  } catch (err) {
    showToast(`Health check failed: ${err.message}`, "error");
  } finally {
    if (btn) btn.disabled = false;
  }
}

async function checkSingleEventHealth(eventId, btn = null) {
  if (!eventId) return;
  const originalLabel = btn ? btn.textContent : "";
  if (btn) {
    btn.disabled = true;
    btn.textContent = "Checking…";
  }
  const timeoutMs = getConfiguredHealthTimeoutMs();
  try {
    if (!await reviewScope("library", "shared", "Check event health and publish the result", "Check stream")) return;
    const res = await api(`/api/v1/admin/event-channels/check-health?timeoutMs=${timeoutMs}`, {
      method: "POST",
      body: JSON.stringify({ eventId, timeoutMs })
    });
    if (res.failoverCount > 0) {
      showToast("Primary stream offline — backup failover stream is Online!", "warning");
    } else if (res.onlineCount > 0) {
      showToast("Stream health check passed: Online.", "success");
    } else {
      showToast("Stream health check failed: Offline.", "warning");
    }
    await loadEventChannels();
  } catch (err) {
    showToast(`Health check failed: ${err.message}`, "error");
  } finally {
    if (btn) {
      btn.disabled = false;
      btn.textContent = originalLabel || "Check Health";
    }
  }
}

async function extendEventWindow(eventId) {
  const event = state.events.find((e) => e.id === eventId);
  if (!event) return;
  const currentEnd = new Date(event.end_time);
  const newEnd = new Date(currentEnd.getTime() + 60 * 60_000).toISOString();
  try {
    if (!await reviewScope("library", "shared", "Extend live event", "Extend event")) return;
    await api(`/api/v1/admin/event-channels/${eventId}`, {
      method: "PATCH",
      body: JSON.stringify({ endTime: newEnd, status: "active" })
    });
    showToast("Event window extended by 1 hour.", "success");
    await loadEventChannels();
  } catch (err) {
    showToast(err.message, "error");
  }
}

function openEventDialog(id = "") {
  const event = state.events.find((e) => e.id === id);
  const s = getSettings();
  $("#eventId").value = event?.id || "";
  $("#eventTitle").value = event?.title || "";
  $("#eventSportLeague").value = event?.sport_league || "MLB";
  $("#eventGroupTitle").value = event?.group_title || "Major League Sports (Events)";
  if ($("#eventChannelNumber")) $("#eventChannelNumber").value = event?.channel_number || `30-${String((state.events || []).length + 1).padStart(2, "0")}`;
  $("#eventStreamUrl").value = event?.stream_url || "";
  if ($("#eventBackupStreamUrl")) $("#eventBackupStreamUrl").value = event?.backup_stream_url || "";
  $("#eventLogoUrl").value = event?.logo_url || "";

  const now = new Date();
  const defaultStart = event?.start_time ? new Date(event.start_time) : now;
  const defaultEnd = event?.end_time ? new Date(event.end_time) : new Date(now.getTime() + 3 * 3600_000);

  $("#eventStartTime").value = localInputValue(defaultStart);
  $("#eventEndTime").value = localInputValue(defaultEnd);
  $("#eventPreBuffer").value = event?.pre_buffer_hours ?? (s.providerPreBuffer ?? DEFAULT_SETTINGS.providerPreBuffer);
  $("#eventPostBuffer").value = event?.post_buffer_hours ?? (s.providerPostBuffer ?? DEFAULT_SETTINGS.providerPostBuffer);
  $("#eventStatus").value = event?.status || "active";

  $("#eventDialogTitle").textContent = event ? "Edit Event Channel" : "Add Custom Event Channel";
  $("#deleteEventBtn").classList.toggle("hidden", !event);
  $("#eventError").textContent = "";
  $("#eventDialog").showModal();
}

async function saveEventChannel(e) {
  e.preventDefault();
  const id = $("#eventId").value;
  const payload = {
    title: $("#eventTitle").value.trim(),
    sportLeague: $("#eventSportLeague").value,
    groupTitle: $("#eventGroupTitle").value.trim(),
    channelNumber: $("#eventChannelNumber") ? $("#eventChannelNumber").value.trim() : "30-01",
    streamUrl: $("#eventStreamUrl").value.trim(),
    backupStreamUrl: $("#eventBackupStreamUrl") ? $("#eventBackupStreamUrl").value.trim() : "",
    logoUrl: $("#eventLogoUrl").value.trim(),
    startTime: new Date($("#eventStartTime").value).toISOString(),
    endTime: new Date($("#eventEndTime").value).toISOString(),
    preBufferHours: Number($("#eventPreBuffer").value),
    postBufferHours: Number($("#eventPostBuffer").value),
    status: $("#eventStatus").value
  };

  try {
    if (!await reviewScope("library", "shared", "Save live event", "Save event")) return;
    if (id) {
      await api(`/api/v1/admin/event-channels/${id}`, { method: "PATCH", body: JSON.stringify(payload) });
      showToast("Event channel updated.", "success");
    } else {
      await api("/api/v1/admin/event-channels", { method: "POST", body: JSON.stringify(payload) });
      showToast("Event channel added.", "success");
    }
    $("#eventDialog").close();
    await loadEventChannels();
  } catch (err) {
    $("#eventError").textContent = err.message;
  }
}

async function deleteEventChannel(id) {
  if (!pilot("library") && !confirm("Delete this temporary event channel?")) return;
  try {
    if (!await reviewScope("library", "shared", "Delete live event", "Delete event")) return;
    await api(`/api/v1/admin/event-channels/${id}`, { method: "DELETE" });
    showToast("Event channel deleted.", "success");
    if ($("#eventDialog").open) $("#eventDialog").close();
    await loadEventChannels();
  } catch (err) {
    showToast(err.message, "error");
  }
}

$("#browseProviderStreamsBtn")?.addEventListener("click", openBrowseProviderDialog);
$("#browseEventsEmptyBtn")?.addEventListener("click", openBrowseProviderDialog);
$$("[data-close-browse-provider]").forEach((btn) => btn.addEventListener("click", () => $("#browseProviderDialog").close()));

$("#syncConMeFeedBtn")?.addEventListener("click", ingestConMeFeed);
$("#checkStreamHealthBtn")?.addEventListener("click", checkAllStreamHealth);
$("#syncEventsEmptyBtn")?.addEventListener("click", ingestConMeFeed);
$("#addEventChannelBtn")?.addEventListener("click", () => openEventDialog());
$$("[data-close-event]").forEach((btn) => btn.addEventListener("click", () => $("#eventDialog").close()));
$("#eventForm")?.addEventListener("submit", saveEventChannel);
$("#deleteEventBtn")?.addEventListener("click", () => deleteEventChannel($("#eventId").value));

function formatEventRangeSample(base, mode) {
  const n = Math.max(1, Math.min(9999, Math.round(Number(base) || 1)));
  return mode === "sequential" ? `${n}, ${n + 1}` : `${n}-01, ${n}-02`;
}

function updateEventRangePreview() {
  const el = $("#eventRangePreview");
  if (!el) return;
  const mode = $("#eventRangeMode")?.value === "sequential" ? "sequential" : "dashed";
  const mlb = $("#eventRangeMlb")?.value ?? 31;
  const major = $("#eventRangeMajor")?.value ?? 30;
  const ppv = $("#eventRangePpv")?.value ?? 29;
  el.textContent = `MLB: ${formatEventRangeSample(mlb, mode)} · Major: ${formatEventRangeSample(major, mode)} · PPV: ${formatEventRangeSample(ppv, mode)}`;
}

async function loadEventChannelRanges() {
  try {
    const res = await api("/api/v1/admin/event-channels/ranges");
    const r = res?.ranges;
    if (!r) return;
    if ($("#eventRangeMode")) $("#eventRangeMode").value = r.mode === "sequential" ? "sequential" : "dashed";
    if ($("#eventRangeMlb")) $("#eventRangeMlb").value = r.mlb ?? 31;
    if ($("#eventRangeMajor")) $("#eventRangeMajor").value = r.major ?? 30;
    if ($("#eventRangePpv")) $("#eventRangePpv").value = r.ppv ?? 29;
    updateEventRangePreview();
  } catch {
    updateEventRangePreview();
  }
}

async function saveEventChannelRanges() {
  const btn = $("#saveEventRangesBtn");
  if (btn) btn.disabled = true;
  const payload = {
    mode: $("#eventRangeMode")?.value === "sequential" ? "sequential" : "dashed",
    mlb: Number($("#eventRangeMlb")?.value || 31),
    major: Number($("#eventRangeMajor")?.value || 30),
    ppv: Number($("#eventRangePpv")?.value || 29)
  };
  try {
    const workflow = pilot("administration") ? "administration" : "library";
    if (!await reviewScope(workflow, "shared", "Save ranges and renumber live events", "Save ranges")) return;
    const res = await api("/api/v1/admin/event-channels/ranges", {
      method: "PUT",
      body: JSON.stringify(payload)
    });
    const count = Number(res?.renumberedCount || 0);
    showToast(
      count > 0
        ? `Saved ranges & renumbered ${count} live event channel${count === 1 ? "" : "s"}!`
        : "Saved Live Event channel ranges!",
      "success"
    );
    await loadEventChannels();
  } catch (err) {
    showToast(`Failed to save ranges: ${err.message}`, "error");
  } finally {
    if (btn) btn.disabled = false;
  }
}

["#eventRangeMode", "#eventRangeMlb", "#eventRangeMajor", "#eventRangePpv"].forEach((sel) => {
  $(sel)?.addEventListener("input", updateEventRangePreview);
  $(sel)?.addEventListener("change", updateEventRangePreview);
});
$("#saveEventRangesBtn")?.addEventListener("click", saveEventChannelRanges);
$("#openEventRangesBtn")?.addEventListener("click", () => {
  showView("settings");
  document.querySelector('[data-set-tab="set-pane-streaming"]')?.click();
  loadEventChannelRanges();
  setTimeout(() => $("#eventChannelRangesCard")?.scrollIntoView({ behavior: "smooth", block: "center" }), 60);
});
document.querySelector('[data-set-tab="set-pane-streaming"]')?.addEventListener("click", loadEventChannelRanges);
updateEventRangePreview();

$("#useGlzAmbientVideoBtn")?.addEventListener("click", () => {
  const input = $("#heroImageUrl");
  if (!input) return;
  input.value = `${window.location.origin}/assets/glztv-ambient-wallpaper.mp4`;
  input.dispatchEvent(new Event("input", { bubbles: true }));
  updateBrandingPreview();
  showToast("GlzTV Ambient Wallpaper Video selected — click Save to apply to devices.", "info");
});

// ── Web Viewers (tv.glztech.com managed logins) ──────────────────────────────
state.webViewers = [];

// Web viewer presence, from the web player's heartbeat (every 30s while in use; paused when idle).
const WEB_PRESENCE_ONLINE_MS = 90_000;
const WEB_PRESENCE_IDLE_MS = 30 * 60_000;
const WEB_PRESENCE_POLL_MS = 10_000;
let webViewersPollTimer = null;

function webViewerPresence(viewer) {
  const seen = viewer.last_seen_at ? new Date(viewer.last_seen_at).getTime() : 0;
  if (!seen) return { key: "never", label: "Never signed in", color: "#64748b", order: 3 };
  const age = Date.now() - seen;
  if (age < WEB_PRESENCE_ONLINE_MS) return { key: "online", label: "Online", color: "#22c55e", order: 0 };
  if (age < WEB_PRESENCE_IDLE_MS) return { key: "idle", label: "Idle", color: "#f59e0b", order: 1 };
  return { key: "inactive", label: "Inactive", color: "#64748b", order: 2 };
}

function startWebViewersPolling() {
  if (webViewersPollTimer) return;
  webViewersPollTimer = setInterval(async () => {
    const view = $("#webViewersView");
    if (!state.session || !view || view.classList.contains("hidden")) {
      clearInterval(webViewersPollTimer);
      webViewersPollTimer = null;
      return;
    }
    try {
      const wvRes = await api("/api/v1/admin/web-viewers");
      state.webViewers = wvRes.viewers || [];
      if (!document.querySelector("dialog[open]")) renderWebViewers();
    } catch { /* keep the last list */ }
  }, WEB_PRESENCE_POLL_MS);
}

async function loadWebViewers() {
  startWebViewersPolling();
  try {
    const [wvRes, plRes] = await Promise.all([
      api("/api/v1/admin/web-viewers"),
      api("/api/v1/admin/playlists")
    ]);
    state.webViewers = wvRes.viewers || [];
    if (plRes.playlists) state.playlists = plRes.playlists;
    const badge = $("#navCountWebViewers");
    if (badge) badge.textContent = String(state.webViewers.length);
    renderWebViewers();
  } catch (err) {
    showToast(`Failed to load web viewers: ${err.message}`, "error");
  }
}

function populateWebViewerPreviewChannels(playlistId = "", selectedChannelId = "") {
  const chSel = $("#wvPreviewChannelId");
  if (!chSel) return;
  const sourcePlaylists = playlistId
    ? (state.playlists || []).filter((p) => p.id === playlistId)
    : [];
  const items = sourcePlaylists.flatMap((p) =>
    [...(p.playlist_items || [])]
      .sort((a, b) => Number(a.position || 0) - Number(b.position || 0))
      .filter((it) => it.metadata?.hidden !== true && it.metadata?.hidden !== "true" && it.metadata?.radio !== true && it.metadata?.radio !== "true")
      .map((it) => ({
        key: `${p.id}:${it.id}`,
        id: String(it.id),
        num: it.metadata?.tvg_chno || "",
        title: it.title || "Channel",
        group: it.metadata?.group || p.title || ""
      }))
  );
  chSel.innerHTML = `<option value="__none__">No Preview Channel (GLZ TV Ambient Loop)</option><option value="">Auto (Last Watched / First Channel)</option>` +
    items.map((it) => {
      const label = `${it.num ? `CH ${it.num} · ` : ""}${it.title}${it.group ? ` (${it.group})` : ""}`;
      return `<option value="${escapeHtml(it.key)}">${escapeHtml(label)}</option>`;
    }).join("");
  if (selectedChannelId === "__none__") {
    chSel.value = "__none__";
  } else if (selectedChannelId) {
    const match = items.find((i) => i.key === selectedChannelId || i.id === selectedChannelId);
    chSel.value = match ? match.key : "";
  } else {
    chSel.value = "";
  }
}

function populateWebViewerSelects(viewer = null) {
  const siteSel = $("#wvSiteId");
  const plSel = $("#wvPlaylistId");
  if (siteSel) {
    siteSel.innerHTML = `<option value="">Default Location</option>` +
      (state.sites || []).map((s) => `<option value="${escapeHtml(s.id)}">${escapeHtml(s.name || s.guest_name || s.id)}</option>`).join("");
  }
  if (plSel) {
    plSel.innerHTML = `<option value="">None (No Playlist — Ships Blank)</option>` +
      (state.playlists || []).map((p) => `<option value="${escapeHtml(p.id)}">${escapeHtml(p.title || p.id)}</option>`).join("");
  }
  populateWebViewerPreviewChannels(viewer?.playlist_id || "", viewer?.home_preview_channel_id || "");
}

function openWebViewerModal(viewer = null) {
  populateWebViewerSelects(viewer);
  $("#webViewerModalTitle").textContent = viewer ? `Edit ${viewer.display_name}` : "Add Web Viewer";
  $("#wvId").value = viewer?.id || "";
  $("#wvDisplayName").value = viewer?.display_name || "";
  $("#wvUsername").value = viewer?.username || "";
  $("#wvPin").value = "";
  $("#wvPin").required = !viewer;
  $("#wvPin").placeholder = viewer ? "Leave blank to keep current PIN" : "e.g. 1234";
  $("#wvSiteId").value = viewer?.site_id || "";
  $("#wvPlaylistId").value = viewer?.playlist_id || "";
  populateWebViewerPreviewChannels(viewer?.playlist_id || "", viewer?.home_preview_channel_id || "");
  $("#wvWeatherLocation").value = viewer?.weather_location || "";
  $("#wvLanguage").value = viewer?.app_language || "en";
  $("#wvDefaultTicker").value = viewer && viewer.default_ticker_enabled === false ? "false" : "true";
  $("#wvMaxStreams").value = String(viewer?.max_streams || 1);
  $("#wvStatus").value = viewer?.status || "active";
  $("#wvExpiresAt").value = viewer?.expires_at ? String(viewer.expires_at).slice(0, 10) : "";
  $("#wvNotes").value = viewer?.notes || "";
  $("#wvAllowLive").checked = viewer ? viewer.allow_live_tv !== false : true;
  $("#wvAllowMovies").checked = viewer ? viewer.allow_movies !== false : true;
  $("#wvAllowRadio").checked = viewer ? viewer.allow_radio !== false : true;
  $("#wvAllowMultiView").checked = viewer ? viewer.allow_multiview !== false : true;
  const vs = viewer?.viewer_settings || {};
  $("#wvForceSettings").checked = Boolean(vs.forceSettings);
  $("#wvHolidayTheme").checked = Boolean(vs.holidayTheme);
  $("#wvShowSports").checked = vs.showSports !== false;
  $("#wvShowTime").checked = vs.showTime !== false;
  $("#wvShowLocation").checked = vs.showLocation !== false;
  $("#wvShowWeather").checked = vs.showWeather !== false;
  $("#wvShowTraffic").checked = vs.showTraffic !== false;
  $("#wvShowFlights").checked = vs.showFlights !== false;
  $("#wvShowNews").checked = vs.showNews !== false;
  $("#wvFormError").textContent = "";

  const magicBox = $("#wvMagicLinkBox");
  if (viewer?.invite_token) {
    const url = `https://tv.glztech.com/#login=${encodeURIComponent(viewer.invite_token)}`;
    $("#wvMagicLinkText").textContent = url;
    $("#wvCopyMagicBtn").dataset.url = url;
    $("#wvRotateMagicBtn").dataset.id = viewer.id;
    magicBox?.classList.remove("hidden");
  } else {
    magicBox?.classList.add("hidden");
  }

  $("#webViewerModal")?.showModal();
}

function closeWebViewerModal() {
  $("#webViewerModal")?.close();
}

function renderWebViewers() {
  const list = $("#webViewersList");
  const empty = $("#webViewersEmpty");
  if (!list || !empty) return;
  if (!state.webViewers.length) {
    list.innerHTML = "";
    empty.classList.remove("hidden");
    renderOperatorScope();
    return;
  }
  empty.classList.add("hidden");
  const siteName = (id) => (state.sites || []).find((s) => s.id === id)?.name || "Default";
  const playlistName = (id) => (state.playlists || []).find((p) => p.id === id)?.title || "Unassigned (Blank)";
  const channelLabel = (key) => {
    if (key === "__none__") return "GLZ TV Ambient Loop";
    if (!key) return "Auto Preview";
    for (const p of state.playlists || []) {
      for (const it of p.playlist_items || []) {
        if (`${p.id}:${it.id}` === key || String(it.id) === key) {
          return it.metadata?.tvg_chno ? `CH ${it.metadata.tvg_chno} · ${it.title}` : it.title;
        }
      }
    }
    return "Custom Preview";
  };

  const viewers = state.webViewers.filter((viewer) => matchesCatalog(
    "web-viewers", viewer.display_name, viewer.username, siteName(viewer.site_id), playlistName(viewer.playlist_id), viewer.status
  ));
  renderOperatorScope();
  if (!viewers.length) {
    list.innerHTML = '<p class="operator-empty">No web viewers match your search.</p>';
    return;
  }
  const counts = { online: 0, idle: 0, inactive: 0, never: 0 };
  for (const v of viewers) counts[webViewerPresence(v).key]++;
  const sorted = [...viewers].sort((a, b) => {
    const pa = webViewerPresence(a), pb = webViewerPresence(b);
    if (pa.order !== pb.order) return pa.order - pb.order;
    return new Date(b.last_seen_at || 0).getTime() - new Date(a.last_seen_at || 0).getTime();
  });
  list.innerHTML = `
    <div class="web-presence-summary" style="display:flex;gap:16px;flex-wrap:wrap;align-items:center;font-size:12.5px;margin:0 0 10px 2px;">
      <span><span class="presence-dot online"></span> <strong>${counts.online}</strong> online</span>
      <span><span class="presence-dot idle"></span> <strong>${counts.idle}</strong> idle</span>
      <span><span class="presence-dot inactive"></span> <strong>${counts.inactive + counts.never}</strong> inactive</span>
      <span style="opacity:0.6;">Live · updates every ${WEB_PRESENCE_POLL_MS / 1000}s</span>
    </div>
    <div class="panel" style="overflow-x:auto;">
      <table style="width:100%;border-collapse:collapse;font-size:13px;">
        <thead>
          <tr style="text-align:left;border-bottom:1px solid var(--border);">
            <th style="padding:10px;">Viewer</th>
            <th style="padding:10px;">Username</th>
            <th style="padding:10px;">Location · Playlist · Preview</th>
            <th style="padding:10px;">Streams</th>
            <th style="padding:10px;">Status &amp; Activity</th>
            <th style="padding:10px;text-align:right;">Actions</th>
          </tr>
        </thead>
        <tbody>
          ${sorted.map((v) => {
            const magicUrl = `https://tv.glztech.com/#login=${encodeURIComponent(v.invite_token || "")}`;
            const statusColor = v.status === "paused" ? "#f59e0b" : "#ef4444";
            const presence = webViewerPresence(v);
            const seenExact = v.last_seen_at ? new Date(v.last_seen_at).toLocaleString() : "";
            const activity = v.current_activity || "";
            const activityLine = presence.key === "online"
              ? escapeHtml(activity || "Browsing")
              : presence.key === "never"
                ? "—"
                : `Last seen ${escapeHtml(formatRelativeTime(v.last_seen_at))}${activity ? ` · ${escapeHtml(activity)}` : ""}`;
            return `
              <tr style="border-bottom:1px solid var(--border);">
                <td style="padding:10px;">
                  <div style="font-weight:600;">${escapeHtml(v.display_name)}</div>
                  ${v.notes ? `<small style="opacity:0.65;">${escapeHtml(v.notes)}</small>` : ""}
                </td>
                <td style="padding:10px;font-family:var(--font-mono);">${escapeHtml(v.username)}</td>
                <td style="padding:10px;">
                  <div>${escapeHtml(siteName(v.site_id))} · ${escapeHtml(playlistName(v.playlist_id))}</div>
                  <small style="opacity:0.75;">📍 ${escapeHtml(v.weather_location || "Location Default")} · 📺 ${escapeHtml(channelLabel(v.home_preview_channel_id))}</small>
                </td>
                <td style="padding:10px;">${v.max_streams} max</td>
                <td style="padding:10px;">
                  <span class="presence-pill" style="color:${presence.color};font-weight:700;text-transform:uppercase;font-size:11px;">
                    <span class="presence-dot ${presence.key}"></span> ${presence.label}
                  </span>
                  ${v.status !== "active" ? `<span style="color:${statusColor};font-weight:700;text-transform:uppercase;font-size:10.5px;margin-left:6px;">${escapeHtml(v.status)}</span>` : ""}
                  <div style="font-size:11.5px;opacity:0.8;" title="${escapeHtml(seenExact)}">${activityLine}</div>
                </td>
                <td style="padding:10px;text-align:right;white-space:nowrap;">
                  <button type="button" class="secondary small-btn wv-copy-link" data-url="${escapeHtml(magicUrl)}" title="Copy 1-tap iOS/Web Magic Login Link">Copy Link</button>
                  <button type="button" class="secondary small-btn wv-edit" data-id="${escapeHtml(v.id)}">Edit</button>
                  <button type="button" class="secondary small-btn wv-revoke" data-id="${escapeHtml(v.id)}">Sign Out</button>
                  <button type="button" class="secondary small-btn wv-delete" data-id="${escapeHtml(v.id)}" style="color:#ef4444;">Delete</button>
                </td>
              </tr>
            `;
          }).join("")}
        </tbody>
      </table>
    </div>
  `;

  list.querySelectorAll(".wv-copy-link").forEach((btn) => {
    btn.addEventListener("click", async () => {
      try {
        await navigator.clipboard.writeText(btn.dataset.url);
        showToast("1-tap tv.glztech.com magic login link copied!", "success");
      } catch {
        prompt("Copy magic login link:", btn.dataset.url);
      }
    });
  });
  list.querySelectorAll(".wv-edit").forEach((btn) => {
    btn.addEventListener("click", () => {
      const v = state.webViewers.find((x) => x.id === btn.dataset.id);
      if (v) openWebViewerModal(v);
    });
  });
  list.querySelectorAll(".wv-revoke").forEach((btn) => {
    btn.addEventListener("click", async () => {
      try {
        await api(`/api/v1/admin/web-viewers/${btn.dataset.id}/revoke`, { method: "POST" });
        showToast("All active web sessions signed out.", "info");
      } catch (err) {
        showToast(err.message, "error");
      }
    });
  });
  list.querySelectorAll(".wv-delete").forEach((btn) => {
    btn.addEventListener("click", async () => {
      if (!confirm("Delete this web viewer and revoke all sessions?")) return;
      try {
        await api(`/api/v1/admin/web-viewers/${btn.dataset.id}`, { method: "DELETE" });
        await loadWebViewers();
        showToast("Web viewer deleted.", "info");
      } catch (err) {
        showToast(err.message, "error");
      }
    });
  });
}

$("#addWebViewerButton")?.addEventListener("click", () => openWebViewerModal(null));
$("#closeWebViewerModal")?.addEventListener("click", closeWebViewerModal);
$("#cancelWebViewerModal")?.addEventListener("click", closeWebViewerModal);
$("#webViewerModal")?.addEventListener("click", (e) => {
  if (e.target === $("#webViewerModal")) closeWebViewerModal();
});
$("#wvPlaylistId")?.addEventListener("change", (e) => {
  populateWebViewerPreviewChannels(e.target.value || "", "");
});
$("#wvGenPinBtn")?.addEventListener("click", () => {
  $("#wvPin").value = String(Math.floor(100000 + Math.random() * 900000));
});
$("#wvCopyMagicBtn")?.addEventListener("click", async () => {
  const url = $("#wvCopyMagicBtn").dataset.url;
  if (!url) return;
  try {
    await navigator.clipboard.writeText(url);
    showToast("Magic login link copied!", "success");
  } catch {
    prompt("Copy magic login link:", url);
  }
});
$("#wvRotateMagicBtn")?.addEventListener("click", async () => {
  const id = $("#wvRotateMagicBtn").dataset.id;
  if (!id || !confirm("Generate a new magic link? The old link will stop working.")) return;
  try {
    const res = await api(`/api/v1/admin/web-viewers/${id}`, { method: "PATCH", body: JSON.stringify({ rotateInvite: true }) });
    if (res.viewer?.invite_token) {
      const url = `https://tv.glztech.com/#login=${encodeURIComponent(res.viewer.invite_token)}`;
      $("#wvMagicLinkText").textContent = url;
      $("#wvCopyMagicBtn").dataset.url = url;
      await loadWebViewers();
      showToast("Magic login link rotated.", "success");
    }
  } catch (err) {
    showToast(err.message, "error");
  }
});
$("#webViewerForm")?.addEventListener("submit", async (e) => {
  e.preventDefault();
  $("#wvFormError").textContent = "";
  const id = $("#wvId").value.trim();
  const expiresDate = $("#wvExpiresAt").value.trim();
  const payload = {
    displayName: $("#wvDisplayName").value.trim(),
    username: $("#wvUsername").value.trim(),
    pin: $("#wvPin").value.trim(),
    siteId: $("#wvSiteId").value || null,
    playlistId: $("#wvPlaylistId").value || null,
    homePreviewChannelId: $("#wvPreviewChannelId").value || null,
    weatherLocation: $("#wvWeatherLocation").value.trim() || null,
    appLanguage: $("#wvLanguage").value || "en",
    defaultTickerEnabled: $("#wvDefaultTicker").value !== "false",
    viewerSettings: {
      forceSettings: $("#wvForceSettings").checked,
      holidayTheme: $("#wvHolidayTheme").checked,
      tickerEnabled: $("#wvDefaultTicker").value !== "false",
      showSports: $("#wvShowSports").checked,
      showTime: $("#wvShowTime").checked,
      showLocation: $("#wvShowLocation").checked,
      showWeather: $("#wvShowWeather").checked,
      showTraffic: $("#wvShowTraffic").checked,
      showFlights: $("#wvShowFlights").checked,
      showNews: $("#wvShowNews").checked
    },
    notes: $("#wvNotes").value.trim() || null,
    maxStreams: Number($("#wvMaxStreams").value || 1),
    status: $("#wvStatus").value || "active",
    expiresAt: expiresDate ? `${expiresDate}T23:59:59Z` : null,
    allowLiveTv: $("#wvAllowLive").checked,
    allowMovies: $("#wvAllowMovies").checked,
    allowRadio: $("#wvAllowRadio").checked,
    allowMultiview: $("#wvAllowMultiView").checked
  };
  if (!id && payload.pin.length < 4) {
    $("#wvFormError").textContent = "PIN must be at least 4 characters.";
    return;
  }
  try {
    if (id) {
      if (!payload.pin) delete payload.pin;
      await api(`/api/v1/admin/web-viewers/${id}`, { method: "PATCH", body: JSON.stringify(payload) });
      showToast("Web viewer updated.", "success");
    } else {
      await api("/api/v1/admin/web-viewers", { method: "POST", body: JSON.stringify(payload) });
      showToast("Web viewer created! Share Username + PIN or copy the Magic Link.", "success");
    }
    closeWebViewerModal();
    await loadWebViewers();
  } catch (err) {
    $("#wvFormError").textContent = err.message || "Failed to save viewer.";
  }
});






