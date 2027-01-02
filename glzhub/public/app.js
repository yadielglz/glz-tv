import { channelsWithListings, epgPublishReport, isStackedSchedule } from "./epg-report.js";
import { groupProblems, hasOldAppId, isBehind, latestRelease, locationGroups, problemsTitle, replaceNeedsOk, replaceableTvs, whyBehind } from "./device-health.js";
import { findTwins, guideReader } from "./guide-twins.js";
import { TV_ACCENTS, TV_THEMES, accentWith, lookChange, lookNote, lookOf } from "./device-look.js";
import { createSession } from "./session.js";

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

/** Search boxes above the plain lists. Each one filters as you type. */
const CATALOG_SEARCH = {
  apps: { input: "appSearchInput", render: renderApps },
  movies: { input: "movieSearchInput", render: renderMovies },
  radio: { input: "radioSearchInput", render: renderRadioStations },
  "web-viewers": { input: "viewerSearchInput", render: renderWebViewers }
};

function matchesCatalog(view, ...fields) {
  const query = document.getElementById(CATALOG_SEARCH[view].input)?.value.trim().toLowerCase();
  return !query || fields.filter(Boolean).join(" ").toLowerCase().includes(query);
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

for (const { input, render } of Object.values(CATALOG_SEARCH)) {
  document.getElementById(input)?.addEventListener("input", render);
}
/** Tab rows inside a page: roles for screen readers, arrow keys to move. */
for (const group of $$("[data-page-tabs]")) {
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
    tab.id ||= `pageTab-${panelId}`;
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

/** Renews itself and is kept until somebody signs out. */
const session = createSession({
  storage: localStorage,
  lock: (run) => (navigator.locks ? navigator.locks.request("glzhub-session", run) : run()),
  post: (path, body) => fetch(`${state.config.supabaseUrl}/auth/v1/${path}`, {
    method: "POST",
    headers: { "content-type": "application/json", apikey: state.config.publishableKey },
    body: JSON.stringify(body)
  })
});
function sessionChanged() {
  if (state.session === session.value) return;
  const was = Boolean(state.session);
  state.session = session.value;
  if (was !== Boolean(state.session)) showApp();
}
window.addEventListener("storage", (event) => {
  if (event.key !== "glzhub_session") return;
  session.reread();
  sessionChanged();
});

/** fetch with the login. One that is refused gets a new login and a second try. */
async function signedFetch(path, options = {}) {
  const send = (token) => fetch(path, { ...options, headers: { ...options.headers, ...(token && { authorization: `Bearer ${token}` }) } });
  try {
    const token = await session.token();
    const response = await send(token);
    if (response.status !== 401 || !token) return response;
    const next = await session.retoken(token);
    return next ? await send(next) : response;
  } finally { sessionChanged(); }
}

async function api(path, options = {}) {
  const response = await signedFetch(path, { ...options, headers: { "content-type": "application/json", ...(options.headers || {}) } });
  const result = await response.json().catch(() => ({}));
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
  state.session = session.save(result);
  navigator.storage?.persist?.().catch(() => {}); // So the browser doesn't clear it to make room.
}

function restoreSession() {
  state.session = session.restore();
}

function showApp() {
  const authed = Boolean(state.session) && !inviteToken;
  if (!authed) { stopStreamPreview(); closePairDialog(); }
  const shell = $(".shell");
  if (shell) shell.classList.toggle("unauthed", !authed);
  $("#inviteView")?.classList.toggle("hidden", !inviteToken);
  $("#authView")?.classList.toggle("hidden", authed || Boolean(inviteToken));
  $("#appView")?.classList.toggle("hidden", !authed);
  $("#mainRail")?.classList.toggle("hidden", !authed);
  const accountEmail = $("#accountEmail");
  if (accountEmail) accountEmail.textContent = state.session?.user?.email || "Not signed in";
  if (authed) showView(currentView);
}

function openPairDialog() {
  const dialog = $("#pairDialog");
  if (!dialog) return;
  $("#pairError").textContent = "";
  renderPairKind();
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

/** Every page: the section it belongs to, the title at the top, and where the back arrow goes. */
const VIEWS = {
  devices: { section: "tvs", title: "TVs", el: "devicesView" },
  groups: { section: "tvs", title: "TVs", el: "groupsView" },
  sites: { section: "tvs", title: "TVs", el: "sitesView" },
  experience: { section: "tvs", title: "Wallpaper and welcome", el: "experienceView", back: "sites" },
  studio: { section: "channels", title: "Channels", el: "studioView", panel: "studioLineupsPanel" },
  epg: { section: "channels", title: "Channels", el: "studioView", panel: "studioEpgPanel" },
  numbers: { section: "channels", title: "Channels", el: "numbersView" },
  events: { section: "channels", title: "Channels", el: "eventsView" },
  pool: { section: "channels", title: "Channels", el: "studioView", panel: "studioBigPoolPanel" },
  movies: { section: "library", title: "Library", el: "moviesView" },
  radio: { section: "library", title: "Library", el: "radioView" },
  apps: { section: "library", title: "Library", el: "appsView" },
  "web-viewers": { section: "viewers", title: "Viewers", el: "webViewersView" },
  settings: { section: "settings", title: "Settings", el: "settingsView" }
};
const SECTION_HOME = { tvs: "devices", channels: "studio", library: "movies", viewers: "web-viewers", settings: "settings" };
let currentView = "devices";

/** Pages with a Save bar. It shows up once something changed; `reset` puts the saved values back. */
const SAVE_BARS = {
  "device-editor": { bar: "#deviceSaveBar", root: "#deviceForm", reset: () => openDevice($("#deviceId").value) },
  "web-viewer": { bar: "#wvSaveBar", root: "#webViewerForm", reset: () => openWebViewerModal(state.webViewers.find((v) => v.id === $("#wvId").value)) },
  experience: { bar: "#experienceSaveBar", root: "#experienceForm", reset: () => renderExperience() },
  numbers: { bar: "#numbersSaveBar", root: "#numbersLineups", reset: () => loadNumbers() },
  settings: { bar: "#settingsSaveBar", root: "#settingsView", reset: () => renderSettings() }
};
// These save themselves or have their own button.
const SAVES_ITSELF = "#hubRefreshInterval, #eventChannelRangesCard *, #deployApp, #importSettingsFileInput";
const unsaved = new Set();

function setUnsaved(view, value) {
  if (value) unsaved.add(view);
  else unsaved.delete(view);
  $(SAVE_BARS[view].bar).classList.toggle("hidden", !value);
}

for (const [view, { bar, root, reset }] of Object.entries(SAVE_BARS)) {
  for (const type of ["input", "change"]) $(root).addEventListener(type, (event) => {
    if (!event.target.matches(SAVES_ITSELF)) setUnsaved(view, true);
  });
  $(`${bar} [data-discard]`).addEventListener("click", () => {
    setUnsaved(view, false);
    reset();
  });
}

/** Asks before unsaved changes on the open page are lost. */
function canLeave(view = currentView) {
  if (!unsaved.has(view)) return true;
  if (!confirm("Leave without saving your changes?")) return false;
  setUnsaved(view, false);
  return true;
}

/** The TV and the viewer open in a panel over the list: at the right on computers, the whole screen on phones. */
const SHEETS = { "device-editor": $("#deviceSheet"), "web-viewer": $("#webViewerModal") };
function openSheet(view) {
  const sheet = SHEETS[view];
  setUnsaved(view, false);
  updateSheetSummaries(sheet);
  if (sheet.open) return;
  sheet.querySelectorAll(".sheet-more").forEach((part) => { part.open = false; });
  sheet.showModal();
  sheet.querySelector(".sheet-body").scrollTop = 0;
  sheet.querySelector("h2").focus(); // Not the first field: that would bring up the keyboard on a phone.
}
/** What a closed part of the panel is set to, next to its title. */
function updateSheetSummaries(sheet) {
  for (const line of sheet.querySelectorAll("[data-summary]")) {
    line.textContent = line.dataset.summary.split(",").map((id) => {
      const field = document.getElementById(id);
      if (id === "visibleApps") return `${field.querySelectorAll("input:checked").length} shown`;
      if (field.type === "checkbox") return field.checked ? field.dataset.on : "";
      return (field.options ? field.selectedOptions[0]?.textContent : field.value) || "";
    }).filter(Boolean).join(", ");
  }
}
for (const [view, sheet] of Object.entries(SHEETS)) {
  const close = () => { if (canLeave(view)) sheet.close(); };
  sheet.querySelector("[data-close-sheet]").addEventListener("click", close);
  // Only a press that starts on the backdrop closes it, not one that began by selecting text in a field.
  sheet.addEventListener("pointerdown", (event) => { if (event.target === sheet) { event.preventDefault(); close(); } });
  // Escape, and the back gesture on Android.
  sheet.addEventListener("cancel", (event) => { if (event.target === sheet && !canLeave(view)) event.preventDefault(); });
  sheet.addEventListener("close", () => setUnsaved(view, false));
  sheet.addEventListener("change", () => updateSheetSummaries(sheet));
  // A field that stops the save may be in a closed part: open it, or Save looks dead.
  sheet.addEventListener("invalid", (event) => { event.target.closest("details")?.setAttribute("open", ""); }, true);
}
window.addEventListener("beforeunload", (event) => { if (unsaved.size) event.preventDefault(); });

function showView(name) {
  if (name === "pair") return openPairDialog();
  if (!VIEWS[name]) name = "devices";
  if (name !== currentView && !canLeave()) return;
  const changed = name !== currentView;
  currentView = name;
  const view = VIEWS[name];
  const shown = new Set([view.el, view.panel]);
  for (const { el, panel } of Object.values(VIEWS)) {
    for (const id of [el, panel]) if (id) document.getElementById(id).classList.toggle("hidden", !shown.has(id));
  }
  if (view.title) $("#pageTitle").textContent = view.title;
  $("#headerBackBtn").classList.toggle("hidden", !view.back);
  $("#mainAppHeader").classList.toggle("has-back", Boolean(view.back));
  $$("[data-actions-for]").forEach((block) => block.classList.toggle("hidden", block.dataset.actionsFor !== name));
  $$("[data-tabs-for]").forEach((row) => row.classList.toggle("hidden", Boolean(view.back) || row.dataset.tabsFor !== view.section));
  $$(".tab").forEach((tab) => {
    const active = tab.dataset.view === name;
    tab.setAttribute("aria-selected", String(active));
    tab.tabIndex = active ? 0 : -1;
  });
  $$(".nav").forEach((button) => {
    if (button.dataset.section === view.section) button.setAttribute("aria-current", "page");
    else button.removeAttribute("aria-current");
  });
  if (changed) window.scrollTo(0, 0);

  if (name === "devices") renderDevices();
  if (name === "groups") loadDevices();
  if (name === "web-viewers") loadWebViewers();
  if (name === "radio") loadRadioStations();
  if (name === "events") loadEventChannels();
  if (name === "movies") loadMovies();
  if (name === "settings") renderSettings();
  if (name === "studio") loadPlaylists();
  if (name === "numbers" && !unsaved.has("numbers")) loadNumbers();
  if (name === "epg") openGuideHome();
  if (name === "pool") {
    renderBigPoolTargetChips();
    if (!bigPoolState.loadedOnce) loadBigPoolChannels({ page: 1 });
  }
}

const closeMenus = () => $$("details.menu[open]").forEach((menu) => menu.removeAttribute("open"));

const listHtml = new WeakMap();
/** Fills a list. Leaves it alone when nothing changed or a menu in it is open, so the timed refresh doesn't get in the way. */
function setHtml(element, html) {
  if (listHtml.get(element) === html || element.querySelector("details.menu[open]")) return false;
  listHtml.set(element, html);
  element.innerHTML = html;
  return true;
}
/** Lists that open and close per location or lineup (codename gavetas). What is open is kept in this browser. */
const openDrawers = new Set((localStorage.getItem("glzhub_drawers") || "").split(" ").filter(Boolean));
function drawer({ key, title, sub, lead = "", open = openDrawers.has(key), body }) {
  return `<details class="drawer" data-drawer="${escapeHtml(key)}"${open ? " open" : ""}><summary>${lead}<span class="row-text"><strong>${escapeHtml(title)}</strong><small>${sub}</small></span></summary><div class="drawer-body">${body}</div></details>`;
}
document.addEventListener("click", (event) => {
  const box = event.target.closest(".drawer > summary")?.parentElement;
  if (!box || box.dataset.found) return;
  if (box.open) openDrawers.delete(box.dataset.drawer); // It closes after this click.
  else openDrawers.add(box.dataset.drawer);
  localStorage.setItem("glzhub_drawers", [...openDrawers].join(" "));
});

/** One line in a list: tap it to open the item. `actions` are extra buttons, `menu` the rarely used ones behind the dots. */
function listRow({ lead = "", title, sub = "", tone = "", cells = "", cls = "", attrs = "", actions = "", menu = "" }) {
  return `<div class="row"><button type="button" class="row-main ${cls}" ${attrs}>${lead}<span class="row-text"><strong>${title}</strong><small${tone ? ` class="tone-${tone}"` : ""}>${sub}</small></span>${cells}</button>${actions}${menu ? moreMenu(menu) : ""}</div>`;
}

function moreMenu(items) {
  return `<details class="menu"><summary class="icon-button" aria-label="More actions" title="More actions"><svg class="icon"><use href="#icon-more"/></svg></summary><div class="menu-list">${items}</div></details>`;
}


function isOnline(device) {
  return device.last_seen_at && Date.now() - new Date(device.last_seen_at).getTime() < 10 * 60_000;
}

const UPDATE_RINGS = { testing: "test releases", beta: "test releases", weekly: "weekly updates", biweekly: "updates every two weeks", monthly: "monthly updates" };
const needsHelp = (device) => Boolean(device.last_error) || device.sync_status === "failed";

/** The phone app calls its version 1.2.3.4-mob. What the Hub says a device is wins over what it runs now. */
const runsPhoneApp = (device) => /-mob/i.test(device.app_version || "");
const isPhone = (device) => device.app_type === "mobile" || (device.app_type !== "tv" && runsPhoneApp(device));

/** What a TV is doing, in one line. `tone` picks the color: bad, wait, off or ok. */
function deviceStatus(device) {
  const waiting = ["queued", "syncing"].includes(device.sync_status);
  if (device.last_error) return { tone: "bad", label: device.last_error };
  if (device.sync_status === "failed") return { tone: "bad", label: device.sync_message || "Couldn’t get its new settings" };
  if (!isOnline(device)) {
    const seen = device.last_seen_at ? `Last seen ${formatRelativeTime(device.last_seen_at)}` : "Not seen yet";
    return { tone: "off", label: waiting ? `${seen}, new settings waiting` : seen };
  }
  if (waiting) {
    const progress = Math.max(0, Math.min(100, Number(device.sync_progress) || 0));
    return { tone: "wait", label: `Getting new settings${progress ? `, ${progress}%` : ""}` };
  }
  const verb = { channel: "Watching", radio: "Listening to", movie: "Watching", app: "Opened" }[device.activity_type];
  return { tone: "ok", label: verb && device.activity_label ? `${verb} ${device.activity_label}` : "Home screen" };
}

function escapeHtml(value = "") {
  const div = document.createElement("div");
  div.textContent = value;
  return div.innerHTML;
}

function formatRelativeTime(isoDate) {
  if (!isoDate) return "never";
  const minutes = Math.floor((Date.now() - new Date(isoDate).getTime()) / 60_000);
  const ago = (n, unit) => `${n} ${unit}${n === 1 ? "" : "s"} ago`;
  if (minutes < 1) return "just now";
  if (minutes < 60) return ago(minutes, "minute");
  if (minutes < 60 * 24) return ago(Math.floor(minutes / 60), "hour");
  if (minutes < 60 * 24 * 7) return ago(Math.floor(minutes / (60 * 24)), "day");
  return `on ${new Date(isoDate).toLocaleDateString([], { month: "short", day: "numeric" })}`;
}

let activeDeviceFilter = "all";
let deviceSearchQuery = "";

function renderDevices() {
  const total = state.devices.length;
  const matches = {
    all: () => true,
    online: isOnline,
    offline: (device) => !isOnline(device),
    attention: needsHelp,
    behind: (device) => isBehind(device, newestApp),
    phones: isPhone
  };
  $$("#deviceFilterPills .filter-pill").forEach((pill) => {
    const { filter } = pill.dataset;
    pill.dataset.label ||= pill.textContent;
    pill.textContent = `${pill.dataset.label} ${state.devices.filter(matches[filter]).length}`;
    pill.classList.toggle("active", filter === activeDeviceFilter);
    pill.setAttribute("aria-pressed", String(filter === activeDeviceFilter));
  });
  $("#devicesView .device-toolbar").classList.toggle("hidden", total === 0);
  $("#emptyState").classList.toggle("hidden", total > 0);

  const siteName = (device) => state.sites.find((site) => site.id === device.site_id)?.name || "No location";
  const query = deviceSearchQuery.trim().toLowerCase();
  const order = { bad: 0, wait: 1, ok: 1, off: 2 };
  const rows = state.devices
    .filter((device) => matches[activeDeviceFilter](device) && (!query ||
      [device.name, device.guest_name, device.room_number, device.model, siteName(device), device.platform]
        .filter(Boolean).join(" ").toLowerCase().includes(query)))
    .map((device) => ({ device, status: deviceStatus(device) }))
    .sort((a, b) => order[a.status.tone] - order[b.status.tone] || String(a.device.name).localeCompare(String(b.device.name), undefined, { numeric: true }));
  const deviceRow = ({ device, status }) => {
    const ring = UPDATE_RINGS[String(device.update_channel || "").toLowerCase()];
    const viewer = /^(viewer|guest)?$/i.test(String(device.guest_name || "").trim()) ? "" : device.guest_name;
    return `<div class="row"><button type="button" class="row-main tv-row device-row" data-device-id="${device.id}">
      <span class="dot dot-${status.tone}"></span>
      <span class="row-text"><strong>${escapeHtml(device.name || "Unnamed TV")}</strong></span>
      <span class="tv-site">${[isPhone(device) && "Phone", viewer && escapeHtml(viewer), isBehind(device, newestApp) && '<span class="tone-wait">Old app</span>'].filter(Boolean).join(", ")}</span>
      <span class="tv-status tone-${status.tone}">${escapeHtml(status.label)}</span>
      <span class="tv-version">${escapeHtml(device.app_version || "")}${ring ? `<small>${ring}</small>` : ""}</span>
    </button></div>`;
  };
  // A search or a filter opens the locations it found something in.
  const looking = Boolean(query) || activeDeviceFilter !== "all";
  const html = locationGroups(rows.map((row) => ({ ...row, on: isOnline(row.device), old: isBehind(row.device, newestApp) })), state.sites).map(({ id, name, rows: here, tone, facts }, _, all) => drawer({
    key: `site:${id}`, title: name, lead: `<span class="dot dot-${tone}"></span>`,
    sub: facts.map((fact) => `<span${fact.tone ? ` class="tone-${fact.tone}"` : ""}>${escapeHtml(fact.text)}</span>`).join(", "),
    open: looking || all.length === 1 || openDrawers.has(`site:${id}`), body: here.map(deviceRow).join("")
  })).join("");
  if (setHtml($("#deviceGrid"), html || (total ? '<p class="list-empty">No TVs match.</p>' : ""))) {
    $$(".device-row").forEach((row) => row.addEventListener("click", () => openDevice(row.dataset.deviceId)));
  }
}

/** The newest release, asked from GitHub once an hour. Without an answer nothing is called old. */
let newestApp = "";
let newestAppAt = 0;
async function loadNewestApp() {
  if (Date.now() - newestAppAt < 60 * 60_000) return;
  newestAppAt = Date.now();
  const response = await fetch("https://api.github.com/repos/yadielglz/glz-tv/releases?per_page=30");
  if (!response.ok) return;
  newestApp = latestRelease(await response.json());
  renderDevices();
}

async function loadProblems() {
  const { problems } = await api("/api/v1/admin/problems");
  const groups = groupProblems(problems, state.devices);
  $("#problems").classList.toggle("hidden", !groups.length);
  $("#problemsTitle").textContent = problemsTitle(groups);
  const html = groups.map((group) => {
    const tvs = [...new Set(group.tvs)];
    const where = tvs.length > 3 ? `${tvs.slice(0, 3).join(", ")} and ${tvs.length - 3} more` : tvs.join(", ");
    const facts = [where, group.times > 1 && `${group.times} times`, formatRelativeTime(group.lastAt), group.kind === "crash" && group.version && `app ${group.version}`].filter(Boolean).join(", ");
    return `<div class="row"><details class="row-main problem"><summary><span class="dot dot-bad"></span><span class="row-text"><strong>${escapeHtml(group.title)}</strong><small>${escapeHtml(facts)}</small></span></summary><pre>${escapeHtml(group.detail)}</pre></details>
      <button type="button" class="icon-button" data-problem-kind="${group.kind}" data-problem-key="${escapeHtml(group.key)}" aria-label="Clear ${escapeHtml(group.title)}" title="Clear"><svg class="icon"><use href="#icon-close"/></svg></button></div>`;
  }).join("");
  setHtml($("#problemList"), html);
}
async function clearProblem(query = "") {
  try {
    await api(`/api/v1/admin/problems${query}`, { method: "DELETE" });
    await loadProblems();
  } catch (error) {
    showToast(error.message, "error");
  }
}
$("#problemList").addEventListener("click", (event) => {
  const button = event.target.closest("[data-problem-key]");
  if (button) clearProblem(`?${new URLSearchParams({ kind: button.dataset.problemKind, key: button.dataset.problemKey })}`);
});
$("#clearProblems").addEventListener("click", () => clearProblem());

let deviceActivityRefresh = false;
async function refreshDeviceActivity() {
  if (!state.session || $("#devicesView")?.classList.contains("hidden") || deviceActivityRefresh) return;
  deviceActivityRefresh = true;
  try {
    const result = await api("/api/v1/admin/devices");
    state.devices = result.devices;
    renderDevices();
    if (SHEETS["device-editor"].open) showDeviceStatus();
    refreshStreamUsage().catch(() => { });
    loadProblems().catch(() => { });
    loadNewestApp().catch(() => { });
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
  if (!usage) return;
  const limit = Number(usage.providerLimit || 5);
  const inUse = Number(usage.inUse || 0);
  const count = $("#streamUsageCount");
  count.textContent = `${inUse} of ${limit} live streams in use, ${Number(usage.webStreams || 0)} on the web`;
  count.className = inUse >= limit ? "tone-bad" : inUse >= Number(usage.safeLimit || limit - 1) ? "tone-wait" : "";
  const line = (name, where, streams, activity, stopping) =>
    `<li><strong>${escapeHtml(name)}</strong> ${where}${streams > 1 ? `, ${streams} streams` : ""}${activity ? `, ${escapeHtml(activity)}` : ""}${stopping ? ", stopping" : ""}</li>`;
  const rows = [
    ...(usage.devices || []).map((d) => line(d.name || "TV", "on TV", Number(d.streams), d.activity)),
    ...(usage.web || []).map((w) => line(w.viewer || "Viewer", "on the web", Number(w.streams), w.activity, w.warnUntil))
  ];
  setHtml($("#streamUsageDetail"), rows.length ? `<ul>${rows.join("")}</ul>` : "<p>Nobody is watching right now.</p>");
  $("#streamUsage").classList.toggle("hidden", !state.devices.length);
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
  loadProblems().catch(() => { });
  loadNewestApp().catch(() => { });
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
}

/** "New" asks for everything; "Replacing one I have" only for which one, and shows what the new app takes over. */
function renderPairKind() {
  const replacing = $('input[name="pairKind"]:checked')?.value === "replace";
  $$("[data-pair-new]").forEach((field) => {
    field.classList.toggle("hidden", replacing);
    field.querySelectorAll("input, select").forEach((el) => { el.disabled = replacing; });
  });
  $("#pairReplace").classList.toggle("hidden", !replacing);
  const select = $("#pairReplaces");
  const chosen = select.value;
  select.disabled = !replacing;
  select.innerHTML = `<option value="">Choose a TV</option>` + replaceableTvs(state.devices).map((device) =>
    `<option value="${escapeHtml(device.id)}">${escapeHtml(device.name || "Unnamed TV")} (${escapeHtml(hasOldAppId(device) ? `${device.app_version}, old app` : device.app_version || "no version")})</option>`
  ).join("");
  select.value = (state.devices || []).some((device) => device.id === chosen) ? chosen : "";
  const device = replacing ? (state.devices || []).find((d) => d.id === select.value) : null;
  const titleIn = (list, id) => (list || []).find((item) => item.id === id);
  const group = device && titleIn(state.groups, device.box_group_id);
  const rows = device ? [
    ["Name and viewer", [device.name, device.guest_name].filter(Boolean).join(", ")],
    ["Location", titleIn(state.sites, device.site_id)?.name || "No location"],
    ["Lineup and group", [titleIn(state.playlists, device.assigned_playlist_id || group?.playlist_id)?.title || "No lineup", group?.name].filter(Boolean).join(", ")],
    ["Everything else set in the Hub", "Apps, look, schedule, updates"]
  ] : [];
  $("#pairKeeps").classList.toggle("hidden", !device);
  $("#pairKeeps").innerHTML = `<strong>The new app takes over</strong>` +
    rows.map(([name, value]) => `<div><span>${name}</span><span>${escapeHtml(value)}</span></div>`).join("");
  $("#pairSubmit").textContent = !replacing ? "Pair this TV" : device ? `Replace ${device.name || "this TV"}` : "Replace";
}

function renderPairPlaylistSelectors() {
  const plSel = $("#pairPlaylist");
  if (plSel) {
    const prev = plSel.value;
    const tvPlaylists = (state.playlists || []).filter((p) => p.target_app !== "radio");
    plSel.innerHTML = `<option value="">Choose a lineup</option>` + tvPlaylists.map((p) => {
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
    grpSel.innerHTML = `<option value="">No group</option>` + (state.groups || []).map((g) => {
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
      </div>`).join("") || `<p class="field-help">Only TVs on your own network show up here. For one that is somewhere else, type its code.</p>`;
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
  $("#pairSite").innerHTML = `<option value="">No location</option>${options}`;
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
    setHtml(container, '<p class="list-empty">No locations match.</p>');
    return;
  }

  if (!setHtml(container, filtered.map((site) => {
    const devices = state.devices.filter((device) => device.site_id === site.id);
    const tvs = devices.length ? `${devices.length} TV${devices.length === 1 ? "" : "s"}, ${devices.filter(isOnline).length} online` : "No TVs";
    const attrs = `data-site-id="${site.id}"`;
    return listRow({
      cls: "edit-site-btn", attrs, title: escapeHtml(site.name), sub: escapeHtml([site.address, tvs].filter(Boolean).join(", ")),
      actions: `<button type="button" class="secondary open-site-experience" ${attrs}>Wallpaper</button>`,
      menu: `<button type="button" class="filter-site-tvs" ${attrs}>Show its TVs</button>`
    });
  }).join(""))) return;

  $$(".open-site-experience").forEach((btn) => btn.addEventListener("click", async (e) => {
    e.stopPropagation();
    await openSiteExperience(btn.dataset.siteId);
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
}

async function openSiteExperience(siteId) {
  state.selectedSiteId = siteId;
  $("#experienceSite").value = siteId;
  await loadExperience();
  renderExperience();
  showView("experience");
}

function updateBrandingPreview() {
  const name = $("#propertyName").value.trim() || "GLZ TV";
  const msg = $("#welcomeMessage").value.trim() || "Live TV, Movies, Sports & Radio.";
  const logo = $("#logoUrl").value.trim();
  const hero = $("#heroImageUrl").value.trim();
  $("#wallpaperRemoveBtn").classList.toggle("hidden", !hero);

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
    container.innerHTML = `<div style="grid-column:1/-1;text-align:center;color:var(--text-muted);padding:24px;border:1px dashed var(--line);border-radius:var(--radius-md);font-size:13px;">No cards yet.</div>`;
    return;
  }
  container.innerHTML = services.map((s, idx) => `
    <div class="service-tile-card" data-index="${idx}">
      <div class="service-tile-header">
        <input class="service-tile-title-input service-input-title" value="${escapeHtml(s.title || "")}" placeholder="Title" maxlength="100">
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
    setUnsaved("experience", true);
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
  const assigned = state.devices.filter((d) => d.site_id === state.selectedSiteId);
  $("#experienceStatus").textContent = `${assigned.length} TV${assigned.length === 1 ? "" : "s"} at this location, ${assigned.filter(isOnline).length} online`;
  if (unsaved.has("experience")) return; // Keep what is being typed when the list refreshes.

  $("#propertyName").value = profile.property_name || (currentSite ? currentSite.name : "GLZ TV");
  $("#welcomeMessage").value = profile.welcome_message || "Live TV, Movies, Sports & Radio.";
  $("#logoUrl").value = profile.logo_url || "";
  $("#heroImageUrl").value = profile.hero_image_url || "";
  $("#wallpaperNote").textContent = "";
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
  const html = apps.map((app) => listRow({
    cls: "edit-app", attrs: `data-app-id="${app.id}"`, title: escapeHtml(app.name),
    sub: escapeHtml(`${app.source_type === "play_store" ? "From Google Play" : "From a link"}${app.version_name ? `, ${app.version_name}` : ""}`)
  })).join("");
  if (!setHtml(container, html || (state.apps.length ? '<p class="list-empty">No apps match.</p>' : ""))) return;
  $$(".edit-app").forEach((button) => button.addEventListener("click", () => openApp(button.dataset.appId)));
}

function openApp(id = "") {
  const app = state.apps.find((item) => item.id === id);
  $("#appForm").reset();
  $("#appId").value = app?.id || "";
  $("#appDialogTitle").textContent = app ? "Edit app" : "Add app";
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

/** The line under the TV's name. Follows the TV while the panel is open. */
function showDeviceStatus() {
  const device = state.devices.find((item) => item.id === $("#deviceId").value);
  if (!device) return;
  const status = deviceStatus(device);
  const facts = [device.model, device.app_health?.android && `Android ${device.app_health.android}`, device.app_version && `app ${device.app_version}`].filter(Boolean).map(escapeHtml).join(", ");
  setHtml($("#editorDeviceStatus"), `<span class="tone-${status.tone}"><span class="dot dot-${status.tone}"></span>${escapeHtml(status.label)}</span>${facts ? `<span>${facts}</span>` : ""}`);
  $("#forceRefreshDevice").disabled = !isOnline(device);
  $("#forceRefreshDevice").title = isOnline(device) ? "" : "This TV is offline";
  const why = whyBehind(device, newestApp);
  $("#deviceUpdateNote").textContent = why;
  $("#deviceUpdateNote").classList.toggle("hidden", !why);
}

/** The channels of the lineup chosen in the panel, saved or not. */
function fillPreviewChannels(selected) {
  const playlistId = $("#deviceAssignedPlaylist").value || state.groups.find((group) => group.id === $("#deviceBoxGroup").value)?.playlist_id;
  const items = state.playlists.find((playlist) => playlist.id === playlistId)?.playlist_items || [];
  $("#homePreviewChannel").innerHTML = `<option value="">No live preview</option>` + items.map((item) => {
    const metadata = item.metadata || {};
    const label = `${metadata.tvg_chno ? `${metadata.tvg_chno} · ` : ""}${item.title}`;
    return `<option value="${escapeHtml(metadata.tvg_id || item.title)}">${escapeHtml(label)}</option>`;
  }).join("");
  $("#homePreviewChannel").value = selected || "";
  if ($("#homePreviewChannel").selectedIndex < 0) $("#homePreviewChannel").value = "";
  $("#editDeviceChannelPolicy").disabled = !playlistId;
}

async function openDevice(id) {
  if (!canLeave("device-editor")) return;
  // Right after pairing the lists may not have loaded yet, and the selectors would be empty.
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

  showDeviceStatus();
  $("#deviceName").value = device.name || "";
  $("#guestName").value = device.guest_name || "";
  $("#deviceSite").innerHTML = `<option value="">No location</option>` + state.sites.map((site) =>
    `<option value="${site.id}">${escapeHtml(site.name)}</option>`
  ).join("");
  $("#deviceSite").value = device.site_id || "";
  $("#deviceAssignedPlaylist").innerHTML = `<option value="">No lineup</option>` + (state.playlists || []).map((pl) =>
    `<option value="${pl.id}">${escapeHtml(pl.title)} (${(pl.playlist_items || []).length} channels)</option>`
  ).join("");
  $("#deviceAssignedPlaylist").value = device.assigned_playlist_id || "";
  $("#deviceBoxGroup").innerHTML = `<option value="">No group</option>` + state.groups.map((group) => `<option value="${group.id}">${escapeHtml(group.name)}</option>`).join("");
  $("#deviceBoxGroup").value = device.box_group_id || "";
  fillPreviewChannels(device.home_preview_channel_id);
  $("#roomNumber").value = device.room_number || "";
  $("#arrivalDate").value = device.arrival_date || "";
  $("#departureDate").value = device.departure_date || "";
  $("#playlistUrl").value = device.playlist_url || "";
  $("#epgUrl").value = device.epg_url || "";
  $("#weatherLocation").value = device.weather_location || "";
  $("#customConnectionLabel").value = device.custom_connection_label || "";
  $("#customIspName").value = device.custom_isp_name || "";
  $("#startDestination").value = device.start_destination === "Live" ? "Live" : "Home";
  $("#osdTimeoutSeconds").value = String(device.osd_timeout_seconds || 8);
  if ($("#appLanguage")) $("#appLanguage").value = device.app_language || "en";
  $("#captionsEnabled").checked = $("#captionsEnabled").defaultChecked = Boolean(device.captions_enabled);
  $("#captionsLanguage").value = device.captions_language || "en";
  $("#autoStart").checked = Boolean(device.auto_start);
  $("#resumeLastChannel").checked = device.resume_last_channel !== false;
  $("#keepAwakeHome").checked = Boolean(device.keep_awake_home);
  $("#sportsBarKioskEnabled").checked = Boolean(device.sports_bar_kiosk_enabled);
  if ($("#updateChannel")) $("#updateChannel").value = device.update_channel || "production";
  $("#appType").value = device.app_type || "auto";
  $("#appTypeField").classList.toggle("hidden", !/android/i.test(device.platform || ""));
  showAppTypeNote(device);
  showDeviceLook(device);
  $("#autoUpdate").checked = device.auto_update !== false;
  $("#wifiOnly").checked = Boolean(device.wifi_only);
  const enabledApps = new Set(
    (device.visible_apps || []).map((app) => typeof app === "string" ? app : app.packageName)
  );
  $$("#visibleApps input").forEach((input) => {
    input.checked = enabledApps.has(input.value);
  });
  $("#deployApp").innerHTML = state.apps.length
    ? state.apps.map((app) => `<option value="${app.id}">${escapeHtml(app.name)}</option>`).join("")
    : `<option value="">Add an app to the library first</option>`;
  $("#deployButton").disabled = !state.apps.length;
  $("#deviceError").textContent = "";

  $("#deviceSheetTitle").textContent = device.name || "Unnamed TV";
  openSheet("device-editor");
}

function showToast(message, type = "info", duration = 3000) {
  const toastEl = $("#toast");
  const msgEl = $("#toastMessage");
  const iconEl = $("#toastIcon");
  if (!toastEl) return;

  if (msgEl) msgEl.textContent = message;
  else toastEl.textContent = message;

  if (iconEl) {
    iconEl.textContent = type === "success" ? "✓" : (type === "error" ? "✕" : (type === "warning" ? "!" : "i"));
  }

  // As a popover it shows over open windows too; reopening it puts it on top of the newest one.
  if (toastEl.showPopover) {
    if (toastEl.matches(":popover-open")) toastEl.hidePopover();
    toastEl.showPopover();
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

/* ----- Design System, Settings & Theme Engine ----- */
const SETTINGS_KEY = "glzhub_settings";
const DEFAULT_SETTINGS = {
  refreshInterval: 5,
  startDestination: "Home",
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
  hubTheme: "dark"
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

/** Looks in the order the shortcut steps through them, with the browser bar color of each. */
const THEMES = { dark: "#0a2c2f", oled: "#000000", light: "#ffffff" };

function applyTheme(theme) {
  const chosen = theme in THEMES ? theme : "dark";
  document.documentElement.setAttribute("data-theme", chosen);
  try { localStorage.setItem("glzhub-theme", chosen); } catch {}
  $("#themeColorMeta")?.setAttribute("content", THEMES[chosen]);
  $$("[data-theme-pick]").forEach((button) => {
    const active = button.dataset.themePick === chosen;
    button.classList.toggle("active", active);
    button.setAttribute("aria-pressed", String(active));
  });
  saveSettings({ hubTheme: chosen });
}

function toggleTheme() {
  const names = Object.keys(THEMES);
  applyTheme(names[(names.indexOf(document.documentElement.getAttribute("data-theme")) + 1) % names.length]);
}


function renderSettings() {
  const s = getSettings();
  if ($("#hubRefreshInterval")) $("#hubRefreshInterval").value = String(s.refreshInterval);

  if ($("#defaultStartDestination")) $("#defaultStartDestination").value = s.startDestination === "Live" ? "Live" : "Home";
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

  setUnsaved("settings", false);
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
    { id: "devices", title: "TVs", sub: "", icon: "screens" },
    { id: "groups", title: "Groups", sub: "TVs that share a lineup", icon: "groups" },
    { id: "sites", title: "Locations", sub: "And their wallpaper", icon: "property" },
    { id: "studio", title: "Lineups", sub: "Channel lists", icon: "studio" },
    { id: "epg", title: "Guide", sub: "Listings and matching", icon: "epg" },
    { id: "events", title: "Events", sub: "Live games and pay-per-view", icon: "events" },
    { id: "pool", title: "Source", sub: "All channels from your provider", icon: "download" },
    { id: "movies", title: "VOD", sub: "", icon: "play" },
    { id: "radio", title: "Radio", sub: "", icon: "radio" },
    { id: "apps", title: "Apps", sub: "Apps you can install on TVs", icon: "apps" },
    { id: "web-viewers", title: "Viewers", sub: "Logins for web TV", icon: "shield" },
    { id: "settings", title: "Settings", sub: "", icon: "settings" },
    { id: "pair", title: "Pair a TV", sub: "", icon: "pair" }
  ].map((view) => ({ ...view, category: "Pages" }));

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
    { title: "Publish all guides", sub: "", icon: "epg", category: "Actions", action: () => { closeCommandPalette(); publishAllPlaylistsEpg(); } },
    { title: "Send settings to all TVs", sub: "", icon: "upload", category: "Actions", action: () => { closeCommandPalette(); syncAllDevices(); } },
    { title: "Refresh", sub: "", icon: "refresh", category: "Actions", action: () => { closeCommandPalette(); loadDevices(); toast("Refreshed"); } },
    { title: "Change theme", sub: "", icon: "sun", category: "Actions", action: () => { toggleTheme(); closeCommandPalette(); } },
    { title: "Download backup", sub: "", icon: "download", category: "Actions", action: () => { closeCommandPalette(); exportHubBackup(); } }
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
        category: "TVs",
        badge: isOnline(d) ? "Online" : "Offline",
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
        category: "Lineups",
        action: () => { closeCommandPalette(); state.selectedStudioPlaylistId = pl.id; showView("studio"); }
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
        category: "Events",
        badge: isEventActive(ev) ? "Live" : "Later",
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
      if (el) el.textContent = `Working, ${dur} ms`;
      showToast(`Connection works`, "success");
    } else {
      if (el) el.textContent = `Error ${res.status}`;
      showToast(`The server answered with error ${res.status}`, "warning");
    }
  } catch (err) {
    if (el) el.textContent = "Offline / Failed";
    showToast(`No connection: ${err.message}`, "error");
  }
}

async function applyDefaultsToFleet() {
  saveSettingsForm(); // What's on the page is what gets applied.
  const s = getSettings();
  const count = state.devices.length;
  if (!count) {
    showToast("There are no TVs yet.", "warning");
    return;
  }
  if (!confirm(`Apply these settings to all ${count} TVs?`)) return;
  showToast(`Applying to ${count} TVs…`, "info");
  let updatedCount = 0;
  for (const device of state.devices) {
    try {
      await api(`/api/v1/admin/devices/${device.id}`, {
        method: "PATCH",
        body: JSON.stringify({
          start_destination: s.startDestination,
          theme_mode: "dark",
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
  showToast(updatedCount === count ? `Applied to ${count} TVs.` : `Applied to ${updatedCount} of ${count} TVs. The rest failed.`, updatedCount === count ? "success" : "warning");
}

async function syncAllDevices() {
  const btn = $("#syncAllScreensButton");
  if (btn) btn.disabled = true;
  try {
    const res = await api("/api/v1/admin/devices/sync-all", { method: "POST" });
    showToast(`Settings sent to ${res.syncedCount ?? res.queued ?? state.devices.length} TVs.`, "success");
    await loadDevices();
  } catch (error) {
    showToast(error.message, "error");
  } finally {
    if (btn) btn.disabled = false;
  }
}

applyTheme(document.documentElement.getAttribute("data-theme"));
$("#deviceSearchInput")?.addEventListener("input", (event) => {
  deviceSearchQuery = event.target.value;
  renderDevices();
});

$$("#deviceFilterPills .filter-pill").forEach((pill) => {
  pill.addEventListener("click", () => {
    activeDeviceFilter = pill.dataset.filter || "all";
    renderDevices();
  });
});

$("#refreshDashboardButton")?.addEventListener("click", async () => {
  try {
    await loadDevices();
    showToast("List refreshed", "info");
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

$$('input[name="pairKind"], #pairReplaces').forEach((el) => el.addEventListener("change", renderPairKind));

$$("[data-close-pair]").forEach((btn) => btn.addEventListener("click", closePairDialog));

$("#pairForm").addEventListener("submit", async (event) => {
  event.preventDefault();
  $("#pairError").textContent = "";
  if ($('input[name="pairKind"]:checked')?.value === "replace") {
    const device = (state.devices || []).find((d) => d.id === $("#pairReplaces").value);
    if (!device) return;
    const sure = replaceNeedsOk(device);
    if (sure && !confirm(`${device.name} is on right now and its app is fine. Replace it anyway? It is signed out at once.`)) return;
    try {
      await api("/api/v1/enrollment/claim", {
        method: "POST",
        body: JSON.stringify({ pairingCode: $("#pairingCode").value, replacesDeviceId: device.id, confirmReplace: sure })
      });
      event.target.reset();
      closePairDialog();
      await loadDevices();
      showView("devices");
      toast(`${device.name} runs on the new app now, with its settings.`);
    } catch (error) {
      $("#pairError").textContent = error.message;
    }
    return;
  }
  const assignedPlaylistId = $("#pairPlaylist")?.value || null;
  const boxGroupId = $("#pairBoxGroup")?.value || null;
  const selectedGroup = (state.groups || []).find((g) => g.id === boxGroupId);
  if (!assignedPlaylistId && !selectedGroup?.playlist_id) {
    $("#pairError").textContent = "Choose a lineup for this TV.";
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
    toast("TV paired. It’s getting its channels now.");
  } catch (error) {
    $("#pairError").textContent = error.message;
  }
});

async function saveDeviceSettings(syncToTv = true) {
  $("#deviceError").textContent = "";
  try {
    const id = $("#deviceId").value;
    const look = lookChange(state.devices.find((item) => item.id === id) || {}, $("#deviceTheme").value, $("#deviceAccent").value);
    await api(`/api/v1/admin/devices/${id}`, {
      method: "PATCH",
      body: JSON.stringify({
        config_version: Number($("#configVersion").value),
        name: $("#deviceName").value,
        guest_name: $("#guestName").value.trim() || "Viewer",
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
        theme_mode: "dark", // The older color themes clash with the current look; `look` is what sets theme and accent.
        osd_timeout_seconds: Number($("#osdTimeoutSeconds").value || 8),
        app_language: $("#appLanguage") ? $("#appLanguage").value : "en",
        // Only when it was changed here: the viewer may have turned them on at the TV while this was open.
        ...($("#captionsEnabled").checked !== $("#captionsEnabled").defaultChecked && { captions_enabled: $("#captionsEnabled").checked }),
        captions_language: $("#captionsLanguage").value || "en",
        auto_start: $("#autoStart").checked,
        resume_last_channel: $("#resumeLastChannel").checked,
        keep_awake_home: $("#keepAwakeHome").checked,
        sports_bar_kiosk_enabled: $("#sportsBarKioskEnabled").checked,
        update_channel: $("#updateChannel") ? $("#updateChannel").value : "production",
        app_type: $("#appType").value,
        ...(look && { look }),
        auto_update: $("#autoUpdate").checked,
        wifi_only: $("#wifiOnly").checked,
        visible_apps: $$("#visibleApps input:checked").map((input) => input.value),
        queue_sync: syncToTv
      })
    });
    showToast(syncToTv ? "Saved. The TV is getting its new settings." : "Saved. The TV gets it the next time settings are sent.", "success");
    SHEETS["device-editor"].close();
    await loadDevices();
  } catch (error) {
    $("#deviceError").textContent = error.message;
    showToast(error.message, "error");
  }
}

/** Theme and accent as the TV has them now. A TV that hasn't said yet shows "Set on TV". */
let shownTheme = "";
function showDeviceLook(device) {
  const look = lookOf(device);
  const options = (list, value) => (value ? "" : `<option value="">Set on TV</option>`) + list.map(({ id, name }) => `<option value="${id}">${escapeHtml(name)}</option>`).join("");
  $("#deviceTheme").innerHTML = options(TV_THEMES, look.theme);
  $("#deviceTheme").value = shownTheme = look.theme;
  $("#deviceAccent").innerHTML = options(TV_ACCENTS, look.accent);
  $("#deviceAccent").value = look.accent;
  $("#deviceWallpaper").classList.toggle("hidden", !device.site_id);
  $("#deviceLookPart").classList.toggle("hidden", !/android/i.test(device.platform || ""));
  $("#deviceThemeField").classList.toggle("hidden", isPhone(device)); // Phones have one layout.
  const note = lookNote(device);
  $("#deviceLookNote").textContent = note;
  $("#deviceLookNote").classList.toggle("hidden", !note);
}
$("#deviceWallpaper").addEventListener("click", async () => {
  const siteId = state.devices.find((item) => item.id === $("#deviceId").value)?.site_id;
  if (!siteId || !canLeave("device-editor")) return;
  $("#deviceSheet").close();
  await openSiteExperience(siteId);
});
$("#deviceTheme").addEventListener("change", () => {
  const theme = $("#deviceTheme").value;
  $("#deviceAccent").value = accentWith(shownTheme, theme, $("#deviceAccent").value);
  shownTheme = theme;
});

function showAppTypeNote(device) {
  const chosen = $("#appType").value;
  const file = runsPhoneApp(device) ? "phone" : "TV";
  // From 1.53.4.25 one app has both layouts; before that the other one came with the next update.
  $("#appTypeNote").textContent = chosen === "auto"
    ? `It has the ${file} file, so it shows the ${file} layout.`
    : `Shows the ${chosen === "mobile" ? "phone" : "TV"} layout. Apps before 1.53.4.25 need an update first.`;
}
$("#appType").addEventListener("change", () => {
  const device = state.devices.find((item) => item.id === $("#deviceId").value);
  if (device) showAppTypeNote(device);
});

$("#deviceForm").addEventListener("submit", (event) => {
  event.preventDefault();
  saveDeviceSettings(true);
});

$("#saveDeviceNoSyncBtn")?.addEventListener("click", (event) => {
  event.preventDefault();
  saveDeviceSettings(false);
});

$("#forceRefreshDevice").addEventListener("click", async () => {
  const id = $("#deviceId").value;
  if (!id) return;
  $("#deviceError").textContent = "";
  try {
    await api(`/api/v1/admin/devices/${id}/force-refresh`, { method: "POST" });
    showToast("The TV is refreshing.", "success");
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
    await api(`/api/v1/admin/devices/${id}/update-now`, { method: "POST", body: JSON.stringify({ latest: newestApp }) });
    const device = state.devices.find((item) => item.id === id);
    showToast(!isOnline(device || {}) ? "The TV gets the update when it’s next on." : device.app_health?.updateState && Number.parseInt(device.app_health.android, 10) >= 12
      ? "The TV is updating. GLZ TV restarts when it’s done." : "The TV is getting the update. It may ask someone to press OK.", "success");
  } catch (error) {
    $("#deviceError").textContent = error.message;
    showToast(error.message, "error");
  }
});

$("#updateAllScreensButton")?.addEventListener("click", async () => {
  const btn = $("#updateAllScreensButton");
  if (!confirm("Install the latest GLZ TV on every Android TV and phone that doesn’t have it? The app restarts on each, including any that are playing. The ones that are off get it when they’re next on.")) return;
  if (btn) btn.disabled = true;
  try {
    const res = await api("/api/v1/admin/devices/update-all", { method: "POST", body: JSON.stringify({ latest: newestApp }) });
    showToast(res.queued || res.later ? `${res.queued || 0} updating now, ${res.later || 0} when they’re next on. Older ones may ask someone to press OK on the TV.` : "They all have the newest app.", "success");
  } catch (error) {
    showToast(error.message, "error");
  } finally {
    if (btn) btn.disabled = false;
  }
});

$("#headerBackBtn").addEventListener("click", () => showView(VIEWS[currentView].back || "devices"));

function openSite(id = "") {
  const site = state.sites.find((item) => item.id === id);
  $("#siteId").value = site?.id || "";
  $("#siteDialogTitle").textContent = site ? site.name : "Add location";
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
          <span><strong>${escapeHtml(device.name || "Untitled")}</strong> <small>${escapeHtml([device.room_number, isDevOnline ? "online" : "offline"].filter(Boolean).join(", "))}</small></span>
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
  if (!id || !confirm("Delete this location? Its TVs stay, without a location.")) return;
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
  current.push({ title: "New card", subtitle: "", actionUrl: "" });
  renderServiceTiles(current);
  setUnsaved("experience", true);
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
    if (state.selectedSiteId === siteId) {
      state.experience = result.profile;
      setUnsaved("experience", false);
    }
    if (syncToTvs) {
      const count = result.pushedDevices || 0;
      showToast(count > 0 ? `Saved. ${count} TV${count === 1 ? " is" : "s are"} getting it now.` : "Saved. No TVs are online at this location.", "success");
    } else {
      showToast("Saved. TVs get it the next time settings are sent.", "success");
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

$("#saveExperienceDraftBtn")?.addEventListener("click", () => saveGuestExperience(false));

$("#experienceSite").addEventListener("change", async (event) => {
  if (!canLeave()) { event.target.value = state.selectedSiteId || ""; return; }
  state.selectedSiteId = event.target.value || null;
  $("#experienceError").textContent = "";
  setUnsaved("experience", false);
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
  if (!device || !confirm(`Remove ${device.name}? It needs a new pairing code to come back.`)) return;
  $("#deviceError").textContent = "";
  try {
    await api(`/api/v1/admin/devices/${id}`, { method: "DELETE" });
    showToast("TV removed", "success");
    SHEETS["device-editor"].close();
    await loadDevices();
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
    await api(`/api/v1/admin/devices/${deviceId}/commands`, {
      method: "POST", body: JSON.stringify({ appId })
    });
    toast("The TV is installing it.");
  } catch (error) { $("#deviceError").textContent = error.message; }
});

$("#signOut").addEventListener("click", () => {
  const token = session.value?.access_token;
  // Without this the login would stay good on the server.
  if (token) fetch(`${state.config.supabaseUrl}/auth/v1/logout?scope=local`, { method: "POST", headers: { apikey: state.config.publishableKey, authorization: `Bearer ${token}` } }).catch(() => {});
  session.save(null);
  sessionChanged();
});
$("#pairButton").addEventListener("click", () => showView("pair"));
$$("[data-open-pair]").forEach((button) => button.addEventListener("click", () => showView("pair")));
$$("[data-trigger-click]").forEach((button) => button.addEventListener("click", () => $(button.dataset.triggerClick)?.click()));
$$(".nav").forEach((button) => button.addEventListener("click", () => showView(SECTION_HOME[button.dataset.section])));
$$(".tabs").forEach((row) => {
  const tabs = [...row.querySelectorAll(".tab")];
  tabs.forEach((tab) => tab.addEventListener("click", () => showView(tab.dataset.view)));
  row.addEventListener("keydown", (event) => {
    const index = tabs.indexOf(event.target);
    const next = { ArrowLeft: index - 1, ArrowRight: index + 1, Home: 0, End: tabs.length - 1 }[event.key];
    if (index < 0 || next === undefined) return;
    event.preventDefault();
    const tab = tabs[(next + tabs.length) % tabs.length];
    showView(tab.dataset.view);
    tab.focus();
  });
});

// Menus close when an item is picked, on a tap anywhere else, and with Escape.
document.addEventListener("click", (event) => {
  const inside = event.target.closest("details.menu");
  $$("details.menu[open]").forEach((menu) => {
    if (menu !== inside || event.target.closest(".menu-list :is(button, a)")) menu.open = false;
  });
});
document.addEventListener("keydown", (event) => {
  const open = event.key === "Escape" && $("details.menu[open]");
  if (!open) return;
  event.preventDefault(); // Only the menu closes, not the window it is in.
  open.open = false;
  open.querySelector("summary").focus();
});

// Command Palette Navigation & Search
$("#globalSearchTriggerBtn")?.addEventListener("click", openCommandPalette);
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

$$("[data-theme-pick]").forEach((button) => button.addEventListener("click", () => applyTheme(button.dataset.themePick)));

$("#hubRefreshInterval")?.addEventListener("change", (e) => {
  const raw = Number(e.target.value);
  const refreshInterval = raw === 0 ? 0 : Math.max(3, Number.isFinite(raw) ? raw : 5);
  saveSettings({ refreshInterval });
  restartPollingIntervals();
});

function saveSettingsForm() {
  const rawRefresh = Number($("#hubRefreshInterval")?.value ?? DEFAULT_SETTINGS.refreshInterval);
  const normalizedRefresh = rawRefresh === 0 ? 0 : Math.max(3, Number.isFinite(rawRefresh) ? rawRefresh : 5);
  const updated = {
    refreshInterval: normalizedRefresh,
    startDestination: $("#defaultStartDestination")?.value || DEFAULT_SETTINGS.startDestination,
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
    streamHealthTimeout: Number($("#streamHealthTimeout")?.value || 6)
  };
  saveSettings(updated);
  restartPollingIntervals();
  setUnsaved("settings", false);
}
$("#saveAllSettingsBtn").addEventListener("click", () => {
  saveSettingsForm();
  showToast("Saved.", "success");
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
  if (confirm("Reset the settings on this page to the standard ones?")) {
    localStorage.removeItem(SETTINGS_KEY);
    localStorage.removeItem("glzhub-theme");
    location.reload();
  }
});

$("#visibleApps").innerHTML = APP_CATALOG.map(([name, packageName]) => `
  <label class="chip"><input type="checkbox" value="${packageName}">${name}</label>
`).join("");

restartPollingIntervals();
await loadPublicConfig();
restoreSession();
showApp();
if (state.session) {
  loadDevices().catch((err) => {
    if (state.session) showToast(err.message, "error"); // A bad connection doesn't sign anyone out.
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
  empty.classList.toggle("hidden", state.stations.length > 0);
  const stations = state.stations.filter((station) => matchesCatalog("radio", station.name, station.station_code, station.genre));
  const html = stations.map((station) => listRow({
    cls: "edit-radio", attrs: `data-id="${station.id}"`,
    lead: station.logo_url ? `<img class="row-logo" src="${escapeHtml(station.logo_url)}" alt="" loading="lazy">` : '<span class="row-logo"><svg class="icon"><use href="#icon-radio"/></svg></span>',
    title: escapeHtml(station.name), sub: escapeHtml([station.genre, station.station_code, station.is_active === false && "hidden"].filter(Boolean).join(", ")),
    actions: `<button type="button" class="secondary preview-radio-stream" data-url="${escapeHtml(station.stream_url)}" data-name="${escapeHtml(station.name)}">Listen</button>`,
    menu: `<button type="button" class="danger delete-radio" data-id="${station.id}">Delete</button>`
  })).join("");
  if (!setHtml(container, html || (state.stations.length ? '<p class="list-empty">No stations match.</p>' : ""))) return;

  $$(".preview-radio-stream").forEach((btn) => btn.addEventListener("click", () => previewStream(btn.dataset.url, btn.dataset.name, true)));
  $$(".edit-radio").forEach((btn) => btn.addEventListener("click", () => openRadioDialog(btn.dataset.id)));
  $$(".delete-radio").forEach((btn) => btn.addEventListener("click", () => deleteRadioStation(btn.dataset.id)));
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
  $("#radioActive").checked = station?.is_active !== false;
  $("#radioDialogTitle").textContent = station ? "Edit station" : "Add station";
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
    is_active: $("#radioActive").checked
  };
  try {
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
  if (!confirm("Delete this station?")) return;
  try {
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
  const html = movies.map((movie) => {
    const kind = { video: "YouTube", live: "YouTube live", playlist: "YouTube playlist" }[youtubeLinkKind(movie.stream_url)];
    const attrs = `data-id="${movie.id}"`;
    return listRow({
      cls: "edit-movie", attrs,
      lead: movie.poster_url ? `<img class="row-poster" src="${escapeHtml(movie.poster_url)}" alt="" loading="lazy">` : '<span class="row-poster"><svg class="icon"><use href="#icon-play"/></svg></span>',
      title: escapeHtml(movie.title),
      sub: escapeHtml([movie.release_year, movie.runtime_minutes && `${movie.runtime_minutes} min`, ...(movie.genres || []).slice(0, 2), kind].filter(Boolean).join(", ")),
      cells: `<span class="tag${movie.is_active && movie.show_on_home ? " tag-on" : ""}">${movie.is_active ? (movie.show_on_home ? "On Home" : "Not on Home") : "Off"}</span>`,
      menu: `<button type="button" class="preview-movie" ${attrs}>Play</button>
        <button type="button" class="toggle-movie-home" ${attrs}>${movie.show_on_home ? "Take off Home" : "Show on Home"}</button>`
    });
  }).join("");
  if (!setHtml(container, html || (state.movies.length ? '<p class="list-empty">No movies match.</p>' : ""))) return;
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
      await api(`/api/v1/admin/movies/${movie.id}`, { method: "PATCH", body: JSON.stringify({ showOnHome: !movie.show_on_home }) });
      await loadMovies();
      showToast(movie.show_on_home ? "Movie removed from TV Home." : "Movie added to TV Home.", "success");
    } catch (error) { showToast(error.message, "error"); }
  }));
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
  $("#movieMetadataStatus").textContent = "From TMDB. You can still change everything.";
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
  $("#movieMetadataStatus").textContent = "Filled in. Check it before saving.";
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
    await api(id ? `/api/v1/admin/movies/${id}` : "/api/v1/admin/movies", { method: id ? "PATCH" : "POST", body: JSON.stringify(payload) });
    $("#movieDialog").close();
    await loadMovies();
    showToast("Movie saved.", "success");
  } catch (error) { $("#movieError").textContent = error.message; }
});

$("#deleteMovieButton")?.addEventListener("click", async () => {
  const id = $("#movieId").value;
  if (!id || !confirm("Delete this movie?")) return;
  try {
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
  if (!silent) toast("Sorted by channel number.");
  return true;
}

function getPlaylistUsageSummary(playlistId) {
  const parts = [];
  const tvCount = (state.devices || []).filter((d) => d.assigned_playlist_id === playlistId).length;
  const groupCount = (state.groups || []).filter((g) => g.playlist_id === playlistId).length;
  const viewerCount = (state.webViewers || []).filter((v) => v.playlist_id === playlistId).length;
  if (tvCount > 0) parts.push(`${tvCount} TV${tvCount === 1 ? "" : "s"}`);
  if (groupCount > 0) parts.push(`${groupCount} group${groupCount === 1 ? "" : "s"}`);
  if (viewerCount > 0) parts.push(`${viewerCount} viewer${viewerCount === 1 ? "" : "s"}`);
  return parts.length ? `on ${parts.join(", ")}` : "";
}

async function syncSinglePlaylistEpg(playlistId, { onStatus = null, reloadTimeline = false } = {}) {
  const playlist = state.playlists.find((p) => p.id === playlistId);
  const items = playlist?.playlist_items || [];
  if (!playlist || !items.length) {
    const msg = "Add channels to this lineup first.";
    showToast(msg, "error");
    if (onStatus) onStatus(msg, true);
    return null;
  }
  showToast(`Updating the guide of ${playlist.title}…`, "info");
  if (onStatus) onStatus(`Updating the guide of ${playlist.title}…`, false);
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
      const summary = `Guide updated: ${filtered.matchedItemCount} of ${filtered.totalItems} channels${normNote}${autoNote}.`;
      showToast(summary, "success");
      await loadPlaylists();
      if (reloadTimeline && epgState.playlistId === playlistId) {
        epgState.sourceUrl = epgUrls.join("\n");
        if ($("#epgFetchUrl")) $("#epgFetchUrl").value = epgState.sourceUrl;
        setEpgDocument(parseXmlTv(filtered.xml), summary);
        loadGuideTwins(playlistId);
      }
      return filtered;
    }

    const res = await api(`/api/v1/admin/playlists/${playlistId}/sync-pool-epg`, { method: "POST", body: JSON.stringify({}) });
    const autoNote = res.autoMatchedTvgIds > 0 ? ` · auto-matched ${res.autoMatchedTvgIds} tvg-id${res.autoMatchedTvgIds === 1 ? "" : "s"}` : "";
    const summary = `Guide updated: ${res.channelCount} channels${autoNote}.`;
    showToast(summary, "success");
    await loadPlaylists();
    if (reloadTimeline && epgState.playlistId === playlistId) await loadManagedEpg(playlistId);
    return res;
  } catch (error) {
    const errMsg = error.message || "Could not update the guide.";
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
  const targets = (state.playlists || []).filter((p) => Array.isArray(p.playlist_items) && p.playlist_items.length > 0);
  if (!targets.length) {
    showToast("No lineup has channels yet.", "error");
    return;
  }
  const btn = $("#studioPublishAllEpgBtn");
  if (btn) btn.disabled = true;
  try {
    showToast(`Publishing ${targets.length} guide${targets.length === 1 ? "" : "s"}…`, "info");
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
        showToast(`Publishing ${i + 1} of ${targets.length}: ${pl.title}…`, "info");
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
      if (epgState.playlistId && currentView === "epg" && !$("#guideDetail").classList.contains("hidden")) {
        await loadManagedEpg(epgState.playlistId);
      }
      epgState.doc = null;
      if (currentView === "epg" && $("#guideDetail").classList.contains("hidden")) openGuideHome();
      await showEpgPublishReport(results);
      return;
    }

    const res = await api("/api/v1/admin/epg/publish-all", { method: "POST", body: JSON.stringify({}) });
    await loadPlaylists();
    await showEpgPublishReport((res.results || []).map((r) => ({
      title: r.title, error: r.ok ? "" : r.error || "Unknown error.", matched: r.matchedItemCount, total: r.totalItems
    })));
  } catch (error) {
    showToast(error.message || "Could not publish the guides.", "error");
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

const phoneWidth = window.matchMedia("(max-width: 768px)");
phoneWidth.addEventListener("change", () => { if (currentView === "studio") renderPlaylists(); });
$("#studioLineupSelect").addEventListener("change", (event) => {
  state.selectedStudioPlaylistId = event.target.value;
  renderPlaylists();
});

function renderPlaylists() {
  const container = $("#playlistList");
  const sidebar = $("#studioSidebar");
  const workspace = $("#studioWorkspace");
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
  $("#studioLineupActions").innerHTML = "";
  empty.classList.toggle("hidden", state.playlists.length > 0);
  if (typeof renderBigPoolTargetChips === "function") renderBigPoolTargetChips();

  $("#studioLineupPicker").classList.toggle("hidden", state.playlists.length < 2);
  if (!state.playlists.length) {
    if (sidebar) sidebar.classList.add("hidden");
    if (workspace) workspace.classList.add("no-sidebar");
    if (selector) selector.innerHTML = "";
    return;
  }

  if (!state.playlists.some((pl) => pl.id === state.selectedStudioPlaylistId)) {
    state.selectedStudioPlaylistId = state.playlists[0].id;
  }

  if (sidebar) sidebar.classList.remove("hidden");
  if (workspace) workspace.classList.remove("no-sidebar");
  selector.innerHTML = state.playlists.map((entry) => `
    <button type="button" class="studio-playlist-tab" data-select-playlist="${escapeHtml(entry.id)}" aria-pressed="${state.selectedStudioPlaylistId === entry.id}">
      <strong>${escapeHtml(entry.title)}</strong>
      <small>${(entry.playlist_items || []).length} channels, ${escapeHtml(getPlaylistUsageSummary(entry.id) || "not in use")}</small>
    </button>`).join("");
  $("#studioLineupSelect").innerHTML = state.playlists.map((entry) => `<option value="${escapeHtml(entry.id)}">${escapeHtml(entry.title)}, ${(entry.playlist_items || []).length} channels</option>`).join("");
  $("#studioLineupSelect").value = state.selectedStudioPlaylistId;
  selector.querySelectorAll("[data-select-playlist]").forEach((btn) => btn.addEventListener("click", () => {
    state.selectedStudioPlaylistId = btn.dataset.selectPlaylist;
    renderPlaylists();
    selector.querySelector("[aria-pressed='true']")?.focus();
  }));

  const pl = state.playlists.find((entry) => entry.id === state.selectedStudioPlaylistId) || state.playlists[0];
  const card = document.createElement("article");
  card.className = "studio-playlist-card";
  card.dataset.playlistId = pl.id;
  const items = sortPlaylistItemsByChannelNumber(pl.playlist_items);
  const usage = getPlaylistUsageSummary(pl.id);
  const epgMappedCount = items.filter((i) => String(i.metadata?.tvg_id || "").trim()).length;
  const groups = [...new Set(items.map((i) => String(i.metadata?.group || "").trim()).filter(Boolean))].sort((a, b) => a.localeCompare(b));

  const missingIds = items.length - epgMappedCount;
  $("#studioLineupActions").innerHTML = `
    <details class="menu"><summary class="primary">Add</summary><div class="menu-list">
      <button type="button" class="add-channel-item" data-id="${pl.id}">A channel</button>
      <button type="button" class="add-from-pool" data-id="${pl.id}">Channels from the source</button>
      <button type="button" class="add-from-playlist" data-id="${pl.id}">Channels from another lineup</button>
      <button type="button" class="import-playlist" data-id="${pl.id}">Channels from an M3U file</button>
      <hr>
      <button type="button" class="new-lineup">A new lineup</button>
    </div></details>
    ${moreMenu(`
      <button type="button" class="push-playlist" data-id="${pl.id}">Send to its TVs</button>
      <button type="button" class="sync-pool-epg" data-id="${pl.id}">Update its guide</button>
      <button type="button" class="edit-guide" data-id="${pl.id}">Open its guide</button>
      <hr>
      <button type="button" class="edit-playlist" data-id="${pl.id}">Lineup settings</button>
      <button type="button" class="bulk-number-playlist" data-id="${pl.id}">Number channels automatically</button>
      <button type="button" class="sort-playlist-chno" data-id="${pl.id}">Sort by number</button>
      <button type="button" class="duplicate-playlist" data-id="${pl.id}">Duplicate</button>
      <hr>
      <button type="button" class="live-export-playlist" data-id="${pl.id}">Link for other apps</button>
      <button type="button" class="export-playlist" data-id="${pl.id}">Download as M3U</button>
      <hr>
      <button type="button" class="danger delete-playlist" data-id="${pl.id}">Delete this lineup</button>`)}`;
  card.innerHTML = `
    <p class="page-status">${escapeHtml([`${items.length} channels`, usage || "not in use", missingIds && `${missingIds} not matched to the guide`].filter(Boolean).join(", "))}</p>
    <div class="studio-toolbar">
      <input class="playlist-filter" type="search" placeholder="Find a channel" aria-label="Find a channel" autocomplete="off">
      <select class="playlist-group-filter" aria-label="Filter by group">
        <option value="">All categories</option>
        ${groups.map((g) => `<option value="${escapeHtml(g.toLowerCase())}">${escapeHtml(g)}</option>`).join("")}
      </select>
      <select class="playlist-vis-filter" aria-label="Filter by visibility">
        <option value="">Shown and hidden</option>
        <option value="visible">Shown</option>
        <option value="hidden">Hidden</option>
      </select>
      <span class="studio-toolbar-count" data-total="${items.length}"></span>
    </div>
    <div>
      ${items.length === 0 ? `
        <div style="padding: 36px 24px; text-align: center; color: var(--text-muted); font-size: 13px;">
          <p style="margin:0 0 14px;">No channels in this lineup yet.</p>
          <div style="display:flex; gap:8px; justify-content:center; flex-wrap:wrap;">
            <button type="button" class="primary add-from-pool" data-id="${pl.id}">Pick from the source</button>
            <button type="button" class="secondary import-playlist" data-id="${pl.id}">Import an M3U file</button>
            <button type="button" class="secondary add-channel-item" data-id="${pl.id}">Add a channel</button>
          </div>
        </div>
      ` : phoneWidth.matches ? `
        <div class="list">${items.map((item) => {
          const meta = item.metadata || {};
          const group = String(meta.group || "").trim();
          const tvgId = String(meta.tvg_id || "").trim();
          const number = String(meta.tvg_chno ?? meta.tvgChno ?? "");
          const search = [item.title, item.media_url, group, tvgId, number, meta.callsign].filter(Boolean).join(" ").toLowerCase();
          return `<div class="row studio-channel-row" data-search="${escapeHtml(search).replace(/"/g, "&quot;")}" data-group="${escapeHtml(group.toLowerCase())}" data-vis="${meta.hidden === true ? "hidden" : "visible"}">
            <button type="button" class="row-main edit-playlist-item" data-item-id="${item.id}" data-playlist-id="${pl.id}">
              <span class="row-number">${escapeHtml(number || "–")}</span>
              <span class="row-text"><strong>${escapeHtml(item.title)}</strong><small${tvgId ? "" : ' class="tone-wait"'}>${escapeHtml([group, !tvgId && "not matched to the guide", meta.hidden && "hidden"].filter(Boolean).join(", ") || "No category")}</small></span>
            </button>
          </div>`;
        }).join("")}</div>
      ` : `
        <div class="studio-table-wrap">
          <table class="studio-table">
            <thead>
              <tr>
                <th>Number</th>
                <th>Channel</th>
                <th class="col-callsign-desktop" style="width:104px;">Call sign</th>
                <th style="width:136px;">Category</th>
                <th style="width:176px;">Guide ID</th>
                <th style="width:88px;">On TVs</th>
                <th style="width:76px;"></th>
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
                  <td class="col-callsign-desktop"><input class="studio-inline-field inline-channel-callsign" data-playlist-id="${pl.id}" data-item-id="${item.id}" value="${escapeHtml(meta.callsign || "")}" aria-label="Call sign" placeholder="Auto" maxlength="32"></td>
                  <td><input class="studio-inline-field inline-channel-group" data-playlist-id="${pl.id}" data-item-id="${item.id}" value="${escapeHtml(groupVal)}" aria-label="Channel group" placeholder="—" maxlength="100"></td>
                  <td><div class="epg-id-cell"><span class="epg-dot ${tvgIdVal ? "epg-dot-ok" : "epg-dot-missing"}" title="${tvgIdVal ? "Matched to the guide" : "Not matched to the guide"}"></span><input class="studio-inline-field inline-channel-epg" data-playlist-id="${pl.id}" data-item-id="${item.id}" value="${escapeHtml(tvgIdVal)}" aria-label="EPG ID" placeholder="—" maxlength="120"></div></td>
                  <td><button type="button" class="status-pill ${meta.hidden ? "offline" : "online"} channel-visibility" data-playlist-id="${pl.id}" data-item-id="${item.id}" data-hidden="${meta.hidden === true}">${meta.hidden ? "Hidden" : "Shown"}</button></td>
                  <td>
                    <div style="display:flex;gap:6px;align-items:center;">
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
    if (counter) counter.textContent = shown === rows.length ? "" : `${shown} of ${rows.length}`;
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

  $$(".preview-channel-stream").forEach((btn) => btn.addEventListener("click", (e) => {
    e.stopPropagation();
    previewStream(btn.dataset.url, btn.dataset.title, false);
  }));
  $$(".bulk-number-playlist").forEach(btn => btn.addEventListener("click", () => { closeMenus(); openBulkNumbering(card.dataset.playlistId); }));
  $$(".edit-playlist").forEach((btn) => btn.addEventListener("click", () => { closeMenus(); openPlaylistDialog(btn.dataset.id); }));
  $$(".duplicate-playlist").forEach((btn) => btn.addEventListener("click", () => { closeMenus(); openCreatePlaylistDialog({ mode: "duplicate", sourceId: btn.dataset.id }); }));
  $$(".add-from-playlist").forEach((btn) => btn.addEventListener("click", () => { closeMenus(); openCopyFromPlaylistDialog(btn.dataset.id); }));
  $$(".add-from-pool").forEach((btn) => btn.addEventListener("click", () => { closeMenus(); openCreatePlaylistDialog({ mode: "pool", targetPlaylistId: btn.dataset.id }); }));
  $$(".sync-pool-epg").forEach((btn) => btn.addEventListener("click", async () => {
    closeMenus();
    await syncSinglePlaylistEpg(btn.dataset.id);
  }));
  $(".new-lineup")?.addEventListener("click", () => openCreatePlaylistDialog());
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
    showView("epg");
    openGuideDetail(btn.dataset.id);
  }));
  $$(".push-playlist").forEach((btn) => btn.addEventListener("click", async () => {
    btn.disabled = true;
    try {
      const result = await api(`/api/v1/admin/playlists/${btn.dataset.id}/push`, { method: "POST" });
      const count = result.totalDevices || result.pushedDevices || 0;
      const onlineCount = result.onlineDevices || 0;
      showToast(count > 0 ? `Lineup sent to ${count} TV${count === 1 ? "" : "s"} (${onlineCount} active now).` : `No TV uses this lineup.`, count > 0 ? "success" : "warning");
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
  scopeSelect.innerHTML = `<option value="">All lineups together</option>` + (state.playlists || []).map((pl) =>
    `<option value="${escapeHtml(pl.id)}">${escapeHtml(pl.title)} (${(pl.playlist_items || []).length} channels${pl.is_published ? "" : " · Draft"})</option>`
  ).join("");
  scopeSelect.value = playlistId || "";
  dialog.showModal();
  await refreshLiveM3uExportUrl();
}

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
    showToast("Guide link copied.", "success");
  } catch {
    $("#liveM3uEpgOutput")?.select();
    document.execCommand("copy");
    showToast("Guide link copied.", "success");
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
  $("#playlistDialogTitle").textContent = pl ? "Lineup settings" : "New lineup";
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
    toast("Lineup saved.");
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
  listEl.innerHTML = `<div style="padding:24px;text-align:center;color:var(--text-muted);font-size:12.5px;">Searching…</div>`;
  try {
    const params = new URLSearchParams({ limit: "120", page: "1" });
    if (query) params.set("q", query);
    if (grp) params.set("group", grp);
    const data = await api(`/api/v1/admin/channel-pool/channels?${params.toString()}`);
    if (reqId !== studioModalPoolReqId) return;

    const groupSel = $("#poolGroupFilter");
    if (groupSel && Array.isArray(data.groups)) {
      const prev = groupSel.value;
      groupSel.innerHTML = `<option value="">All categories (${data.groups.length})</option>` +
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
      : `Showing ${mapped.length} of ${data.total.toLocaleString()} channels`;
    renderPoolModalRows(mapped, shownText);
  } catch (err) {
    if (reqId !== studioModalPoolReqId) return;
    listEl.innerHTML = `<div style="padding:24px;text-align:center;color:var(--danger);font-size:12.5px;">${escapeHtml(err.message || "Could not load the source.")}</div>`;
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
      ? "Add channels"
      : effectiveMode === "duplicate"
        ? "Create lineup"
        : effectiveMode === "pool"
          ? "Create with Selected Channels"
          : "Create lineup";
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
  if (noteEl) noteEl.textContent = `Copies its ${count} channel${count === 1 ? "" : "s"}, with their numbers, logos and guide.`;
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
  select.innerHTML = `<option value="">All categories (${sorted.length})</option>` +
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
      ? "Choose a lineup"
      : `${targetCount} lineup${targetCount === 1 ? "" : "s"} chosen`;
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
    listEl.innerHTML = `<div style="padding:28px 16px;text-align:center;color:var(--text-muted);font-size:13px;">${allCandidates.length ? "No channels match your filter." : "That lineup has no channels."}</div>`;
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
            ${inTarget ? `<span style="font-size:10px;padding:1px 6px;border-radius:999px;background:rgba(245,158,11,0.15);color:#fbbf24;">Already there</span>` : ""}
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
    showToast("There is no other lineup yet.", "info");
    return;
  }

  copyFromPlaylistState.primaryTargetId = targetPlaylistId || playlists[0]?.id || "";
  copyFromPlaylistState.selectedItems.clear();
  copyFromPlaylistState.targetIds = new Set(copyFromPlaylistState.primaryTargetId ? [copyFromPlaylistState.primaryTargetId] : []);

  const targetPl = playlists.find((p) => p.id === copyFromPlaylistState.primaryTargetId);
  const subtitleEl = $("#copyPlSubtitle");
  if (subtitleEl) {
    subtitleEl.textContent = targetPl
      ? `Pick the channels, then the lineups to add them to.`
      : "Pick the channels, then the lineups to add them to.";
  }

  const sourceSelect = $("#copyPlSourceSelect");
  const otherPlaylists = playlists.filter((p) => p.id !== copyFromPlaylistState.primaryTargetId);
  const totalOtherChannels = otherPlaylists.reduce((acc, p) => acc + (Array.isArray(p.playlist_items) ? p.playlist_items.length : 0), 0);
  sourceSelect.innerHTML =
    `<option value="__all_others__">All other lineups (${totalOtherChannels} channels)</option>` +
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
      errorEl.textContent = "Choose a lineup to add to.";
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
    $("#createPlaylistHeading").textContent = `Add to "${targetPl.title}"`;
    $("#createPlaylistSubtitle").textContent = "Pick channels from the source or from another lineup.";
  } else {
    $("#createPlaylistHeading").textContent = "Create lineup";
    $("#createPlaylistSubtitle").textContent = "Copy a lineup, pick channels, or start empty.";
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
      $("#poolGroupFilter").innerHTML = `<option value="">All categories (${poolGroups.length})</option>` +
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

  const prevText = submitBtn?.textContent || "Create lineup";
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
    if (!title) throw new Error("Give the lineup a name.");
    const category = $("#createPlaylistCategory").value.trim() || "Live TV";
    const description = $("#createPlaylistDescription").value.trim() || null;
    const numbering_policy = $("#createPlaylistNumberingPolicy")?.value || "regional";

    if (mode === "duplicate") {
      const sourceId = $("#createPlaylistSourceSelect").value;
      if (!sourceId) throw new Error("Choose a lineup to copy.");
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
      if (!selectedChannels.length) throw new Error("Choose at least one channel.");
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
      if (!newId) throw new Error("Could not create the lineup.");
      const res = await api("/api/v1/admin/channel-pool/add-to-playlists", {
        method: "POST",
        body: JSON.stringify({
          playlistIds: [newId],
          channels: selectedChannels,
          autoSyncEpg
        })
      });
      state.selectedStudioPlaylistId = newId;
      showView("studio");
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
    showView("studio");
    $("#createPlaylistDialog").close();
    showToast(`${title} created.`, "success");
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
    host.innerHTML = `<span style="font-size:12px;color:var(--text-muted);">No lineups yet</span>`;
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
  tbody.innerHTML = `<tr><td colspan="6" style="padding:36px;text-align:center;color:var(--text-muted);">${refresh ? "Refreshing the source…" : "Loading channels…"}</td></tr>`;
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
    if ($("#bigPoolSyncedMeta")) {
      $("#bigPoolSyncedMeta").textContent = data.lastSyncedAt
        ? `Read at ${new Date(data.lastSyncedAt).toLocaleTimeString([], { hour: "numeric", minute: "2-digit" })}`
        : "";
    }

    // Update source dropdown
    const srcSel = $("#bigPoolSourceSelect");
    if (srcSel && Array.isArray(data.sources)) {
      const prev = srcSel.value;
      srcSel.innerHTML = `<option value="">All sources (${data.sources.filter((s) => s.enabled).length})</option>` +
        data.sources.filter((s) => s.enabled).map((s) => `<option value="${escapeHtml(s.id)}">${escapeHtml(s.name)}</option>`).join("");
      srcSel.value = prev;
    }

    // Update group dropdown
    const grpSel = $("#bigPoolGroupSelect");
    if (grpSel && Array.isArray(data.groups)) {
      const prev = grpSel.value;
      grpSel.innerHTML = `<option value="">All categories (${data.groups.length})</option>` +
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
    tbody.innerHTML = `<tr><td colspan="6" style="padding:36px;text-align:center;color:var(--danger);">${escapeHtml(err.message || "Could not load the source.")}</td></tr>`;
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
  if (!targetIds.length) return showToast("Choose a lineup to add to.", "warning");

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
    showToast(`Added ${res.totalAdded} channel${res.totalAdded === 1 ? "" : "s"} to ${targetIds.length} lineup${targetIds.length === 1 ? "" : "s"}${skipNote}${epgNote}.`, "success");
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

// ── Sources Modal ────────────────────────────────────────────────
let poolSourcesDraft = [];

function renderPoolSourcesEditor() {
  const list = $("#poolSourcesEditorList");
  if (!list) return;
  if (!poolSourcesDraft.length) {
    list.innerHTML = `<div style="padding:20px;text-align:center;color:var(--text-muted);font-size:13px;">No sources yet.</div>`;
    return;
  }
  list.innerHTML = poolSourcesDraft.map((src, idx) => `
    <div class="pool-source-card" data-source-idx="${idx}">
      <div style="display:flex;justify-content:space-between;align-items:center;gap:10px;">
        <div style="display:flex;align-items:center;gap:10px;flex:1;">
          <input type="text" class="ps-name" value="${escapeHtml(src.name || "")}" placeholder="Name" required style="flex:1;">
          <label style="display:inline-flex;align-items:center;gap:6px;margin:0;font-size:12px;">
            <input type="checkbox" class="ps-enabled" ${src.enabled !== false ? "checked" : ""}> Enabled
          </label>
        </div>
        <button type="button" class="danger-button small-btn ps-remove" data-idx="${idx}" style="margin:0;">Remove</button>
      </div>
      <label style="margin:0;">Channel link (M3U)
        <input type="url" class="ps-m3u" value="${escapeHtml(src.m3uUrl || "")}" placeholder="https://example.com/list.m3u8" required>
      </label>
      <label style="margin:0;">Guide links, one per line, best first (up to 6)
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
  $("#poolSourcesEditorList").innerHTML = `<div style="padding:20px;text-align:center;color:var(--text-muted);">Loading…</div>`;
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
    showToast("Sources saved.", "success");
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
  $$("details.menu[open]").forEach((menu) => {
    if (!menu.contains(event.target)) menu.removeAttribute("open");
  });
});

async function deletePlaylist(id) {
  if (!confirm("Delete this lineup? TVs that use it are left without channels.")) return;
  try {
    await api(`/api/v1/admin/playlists/${id}`, { method: "DELETE" });
    showToast("Lineup deleted.");
    loadPlaylists();
  } catch (error) {
    showToast(error.message);
  }
}


// ── Numbers: which range each kind of channel gets ─────────────────────────
const NUMBER_TYPES = { sports: "Sports", entertainment: "Entertainment", kids: "Kids", news: "News and weather", premium: "Movies and premium", latino: "Latino", international: "International", music: "Music" };
/**
 * Every lineup has its own entry in `of`, so several can be edited before one Save: `plan` is what's on the page,
 * `saved` the lineup numbered with the saved plan, `preview` with the one on the page. `lineup` is the one being
 * worked on; `plan` and `preview` here are that one's.
 */
const numbers = {
  of: new Map(), lineup: "", shared: null, newShared: null, defaults: null, openId: null,
  get plan() { return this.of.get(this.lineup)?.plan; },
  get preview() { return this.of.get(this.lineup)?.preview; }
};
/** Runs something with a lineup as the one being worked on. */
function inLineup(id, run) {
  const before = numbers.lineup;
  numbers.lineup = id;
  try { return run(); } finally { numbers.lineup = before; }
}
const lineupTitle = (id) => state.playlists.find((pl) => pl.id === id)?.title || "";
function numberPlanChanged() {
  const id = numbers.lineup, entry = numbers.of.get(id);
  entry.dirty = true;
  setUnsaved("numbers", true);
  paintLineup(id);
  clearTimeout(entry.timer);
  entry.timer = setTimeout(() => previewNumbers(id), 350);
}
// Protected lineups (the master) can be organized too; that turns their protection off.
const organizable = (playlist) => resolvePlaylistPolicyClient(playlist) !== "manual";
const isProtected = (playlist) => resolvePlaylistPolicyClient(playlist) === "curated";
const groupKey = (name) => String(name || "").trim().toLowerCase().replace(/\s+/g, " ");
/** "A&E (East) US" and "A&E" are the same channel, as in the Worker's channelNameKey. */
const channelKey = (title) => String(title || "").normalize("NFD").replace(/[\u0300-\u036f]/g, "").toUpperCase().replace(/\([^)]*\)/g, " ").replace(/(?:\s+(?:US|USA|EAST|HD|FHD|UHD|SD|4K))+\s*$/, "").replace(/[^A-Z0-9+]+/g, "");
// Groups that are a city, as in the Worker's localNumberingMarket.
const LOCAL_GROUP = /^locals?\b|\blocals$|^(orlando|puerto rico|tampa bay|south florida)$/;
const VAGUE_GROUPS = ["", "general", "usa", "us", "cable", "national", "tv", "live tv"];
/** The same channel in lineups that have it in another group. Locals are left alone: their group is their city. */
function inOtherGroups(title, group, exceptId) {
  const key = channelKey(title);
  if (!key) return [];
  return state.playlists.flatMap((pl) => (pl.playlist_items || [])
    .filter((item) => item.id !== exceptId && channelKey(item.title) === key && !item.metadata?.radio && !item.metadata?.market_code
      && !LOCAL_GROUP.test(groupKey(item.metadata?.group)) && groupKey(item.metadata?.group) !== groupKey(group))
    .map((item) => ({ id: item.id, title: item.title, lineup: pl.title })));
}
async function putInGroup(group, items) {
  for (let i = 0; i < items.length; i += 40) await api("/api/v1/admin/channel-group", { method: "POST", body: JSON.stringify({ group, itemIds: items.slice(i, i + 40).map((item) => item.id) }) });
}
/** Groups of your own that some lineups don't have yet. */
function groupsToSpread() {
  return ownGroups().filter((name) => !VAGUE_GROUPS.includes(groupKey(name))).map((name) => {
    const titles = new Map(state.playlists.flatMap((pl) => (pl.playlist_items || []).filter((item) => groupKey(item.metadata?.group) === groupKey(name)).map((item) => [channelKey(item.title), item.title])));
    return { name, items: [...titles.values()].flatMap((title) => inOtherGroups(title, name)) };
  }).filter((entry) => entry.items.length);
}
/** The lineups' own groups: not the ones named like a type, and not the locals, which always go first. */
function ownGroups() {
  const names = new Map();
  for (const pl of state.playlists) for (const item of pl.playlist_items || []) {
    const name = String(item.metadata?.group || "").trim();
    if (name && !item.metadata?.radio && !item.metadata?.market_code) names.set(groupKey(name), name);
  }
  for (const key of [...names.keys()]) if (LOCAL_GROUP.test(key) || Object.hasOwn(NUMBER_TYPES, key)) names.delete(key);
  // One that is already in a block stays on the list, even when no channel is in it now.
  for (const block of numbers.plan?.blocks || []) for (const name of block.groups) if (!names.has(groupKey(name))) names.set(groupKey(name), name);
  return [...names.values()].sort((a, b) => a.localeCompare(b));
}
const planParts = () => [{ id: "local", name: "Locals", ...numbers.plan.locals }, ...numbers.plan.blocks];
const plural = (count, word) => `${count} ${word}${count === 1 ? "" : "s"}`;
/** Why a range can't be used, or nothing. The Worker checks the same on saving. */
function rangeProblem({ id, from, to }) {
  if (![from, to].every((n) => Number.isInteger(n) && n >= 1000 && n <= 9999)) return "Use four digits, 1000 to 9999.";
  if (from > to) return "The first number is higher than the last.";
  if (id === "local" && Math.floor(from / 100) !== Math.floor(to / 100)) return "Locals need to stay within one hundred, such as 1101 to 1169.";
  return "";
}

async function loadNumbers() {
  let saved;
  try {
    await loadPlaylists(); // groups may have changed since
    saved = await api("/api/v1/admin/number-plan");
  } catch (error) { showToast(error.message, "error"); return; }
  for (const entry of numbers.of.values()) clearTimeout(entry.timer);
  Object.assign(numbers, { shared: saved.plan, newShared: null, defaults: saved.defaults, of: new Map() });
  for (const pl of state.playlists.filter(organizable)) {
    const plan = structuredClone(saved.own?.[pl.id] || saved.plan);
    plan.blocks.sort((a, b) => a.from - b.from);
    numbers.of.set(pl.id, { plan, saved: null, preview: null, dirty: false, seq: 0, timer: 0 });
  }
  setUnsaved("numbers", false);
  renderNumbers();
  await countNumberMoves();
}
const otherLineups = () => state.playlists.filter((pl) => numbers.of.has(pl.id) && pl.id !== numbers.lineup);

const CITY_NAMES = { PR: "Local PR", MCO: "Local MCO", TPA: "Local TPA", MIA: "Local MIA", ATL: "Local ATL", RIC: "Local VA" };
const numbersRows = () => numbers.preview?.plan || [];
/** Every city that has locals in this lineup, new ones included, with their channels: Map of city → { name, rows }. */
function localCities() {
  const found = new Map();
  for (const row of numbersRows()) {
    if (!row.city) continue;
    if (!found.has(row.city)) found.set(row.city, { rows: [], names: new Map() });
    const city = found.get(row.city);
    city.rows.push(row);
    if (LOCAL_GROUP.test(groupKey(row.group))) city.names.set(row.group, (city.names.get(row.group) || 0) + 1);
  }
  for (const [key, city] of found) {
    const name = [...city.names].sort((a, b) => b[1] - a[1])[0]?.[0] || CITY_NAMES[key] || key;
    city.name = /local/i.test(name) ? name : `Local ${name}`;
  }
  return new Map([...found].sort((a, b) => a[1].name.localeCompare(b[1].name)));
}
/** A plan can hold a block for a city this lineup doesn't have. It is set from a lineup that has it. */
function isElsewhere(block) {
  if (!block.city || numbersRows().some((row) => row.city === block.city)) return false;
  return otherLineups().some((pl) => numbers.of.get(pl.id).saved?.plan?.some((row) => row.city === block.city));
}
const antennaBase = (block) => Math.floor(block.from / 10) * 10;

const numberingApi = (playlistId, data) => api(`/api/v1/admin/playlists/${encodeURIComponent(playlistId)}/bulk-numbering`, { method: "POST", body: JSON.stringify({ planMode: "reorganize", ...data }) });

async function previewNumbers(id) {
  const entry = numbers.of.get(id);
  if (!entry) return;
  const seq = ++entry.seq;
  if (inLineup(id, () => planParts().some((part) => rangeProblem(part) || !part.name.trim()))) return;
  try {
    const preview = await numberingApi(id, { numberPlan: entry.plan, asIfOpen: true });
    if (seq !== entry.seq) return;
    entry.preview = preview;
    paintLineup(id);
    if (numbers.openId && id === numbers.lineup) renderBlockResult();
  } catch (error) { if (seq === entry.seq) showToast(error.message, "error"); }
}

/** How many channels each lineup would move with its saved plan. */
async function countNumberMoves(ids = [...numbers.of.keys()]) {
  await Promise.all(ids.map(async (id) => {
    const entry = numbers.of.get(id);
    if (!entry) return;
    try { entry.saved = await numberingApi(id, { asIfOpen: true }); }
    catch (error) { entry.saved = { error: error.message }; }
    if (!entry.dirty && !entry.saved.error) entry.preview = entry.saved;
    paintLineup(id);
  }));
  for (const id of numbers.of.keys()) paintLineup(id); // Now it is known which cities the other lineups have.
}

/** What a closed lineup says about itself. */
function lineupStatus(id) {
  const { saved, preview, dirty } = numbers.of.get(id);
  if (saved?.error) return { text: saved.error, tone: "bad" };
  const plan = dirty ? preview : saved;
  const moves = plan && [plan.changes ? `${plural(plan.changes, "channel")} would move` : "In order", plan.conflicts && `${plural(plan.conflicts, "conflict")} to solve`, plan.review && `${plan.review} without a place`].filter(Boolean).join(", ");
  const text = [dirty ? "Not saved yet" : "", moves || "Checking…", isProtected(state.playlists.find((pl) => pl.id === id)) ? "Protected until you organize it" : ""].filter(Boolean).join(". ");
  return { text, tone: dirty || plan?.changes ? "wait" : "" };
}
const canOrganize = (entry) => !entry.dirty && entry.saved?.changes > 0;
/** The ones "Organize all" takes. */
const readyLineups = () => state.playlists.filter((pl) => { const entry = numbers.of.get(pl.id); return entry && canOrganize(entry) && !entry.saved.conflicts; });

function renderNumbers() {
  setHtml($("#numbersLineups"), state.playlists.map((pl) => numbers.of.has(pl.id)
    ? drawer({ key: `lineup:${pl.id}`, title: pl.title, sub: "", body: "" })
    : `<div class="row"><div class="row-main"><span class="row-text"><strong>${escapeHtml(pl.title)}</strong><small>Numbered by hand, stays as it is</small></span></div></div>`).join("") || '<p class="list-empty">No lineups yet.</p>');
  for (const id of numbers.of.keys()) { lineupBox(id).querySelector(".drawer-body").dataset.parts = ""; paintLineup(id); }
  renderGroupSpread();
}
const lineupBox = (id) => $(`#numbersLineups [data-drawer="${CSS.escape(`lineup:${id}`)}"]`);

/** What one block shows: who takes it, its numbers as a strip, and how full it is. */
function blockFacts(part, rows, byNumber, cityBlocks) {
  const problem = rangeProblem(part) || (part.name.trim() ? "" : "Needs a name.");
  const own = rows.filter((row) => row.tierId === part.id);
  let cells = "", taken = 0;
  if (!problem) for (let n = part.from; n <= part.to && n < part.from + 200; n++) {
    const row = byNumber.get(n);
    const kind = !row ? "" : row.tierId === part.id ? "own" : row.tierId === "local" || cityBlocks.has(row.tierId) ? "local" : "other";
    if (row && kind !== "own") taken++;
    cells += `<i${kind ? ` class="${kind}" title="${escapeHtml(`${n} ${row.title}`)}"` : ""}></i>`;
  }
  const room = part.to - part.from + 1 - taken;
  const takes = part.id === "local" ? "Antenna number: channel 9 is " + (Math.floor(part.from / 100) * 100 + 9)
    : part.city ? (part.antenna ? `Antenna number: channel 2 is ${antennaBase(part) + 2}` : "One after another")
    : [part.picks.length && plural(part.picks.length, "chosen channel"), ...part.groups, ...part.types.map((type) => NUMBER_TYPES[type])].filter(Boolean).join(", ") || "Nothing yet";
  return {
    problem, cells, takes, full: own.length >= room && part.id !== "local",
    used: !numbers.preview || problem ? "" : part.id === "local" ? plural(own.length, "channel") : `${own.length} of ${room} used`
  };
}

/** Brings a lineup's box up to date. The fields stay the same ones while the blocks do, so typing isn't interrupted. */
function paintLineup(id) {
  const box = lineupBox(id), entry = numbers.of.get(id);
  if (!box || !entry) return;
  const status = lineupStatus(id);
  const line = box.querySelector("summary small");
  line.textContent = status.text;
  line.className = status.tone ? `tone-${status.tone}` : "";
  $("#organizeAllBtn").disabled = !readyLineups().length;
  if (!box.open) return;
  inLineup(id, () => {
    const body = box.querySelector(".drawer-body");
    const parts = planParts().filter((part) => !isElsewhere(part));
    const ids = parts.map((part) => part.id).join(" ");
    if (body.dataset.parts !== ids) {
      body.dataset.parts = ids;
      body.innerHTML = parts.map((part) => `<div class="row number-row" data-block="${escapeHtml(part.id)}">
        <button type="button" class="row-main number-block"><span class="row-text"><strong></strong><small></small><span class="number-cells" aria-hidden="true"></span></span></button>
        <span class="number-range"><span><input type="text" inputmode="numeric" maxlength="4" data-edge="from" aria-label="First number"><i>to</i><input type="text" inputmode="numeric" maxlength="4" data-edge="to" aria-label="Last number"></span><small></small></span></div>${part.id === "local" ? '<div class="city-rows"></div>' : ""}`).join("")
        + `<div class="row"><button type="button" class="row-main" data-act="add"><span class="row-text"><strong>Add a block</strong></span></button></div>
        <div class="numbers-left"></div>
        <div class="button-row drawer-actions"><button type="button" class="primary" data-act="organize"></button>${numbers.of.size > 1 ? '<button type="button" class="secondary" data-act="copy">Copy to every lineup</button>' : ""}<button type="button" class="secondary" data-act="standard">Standard blocks</button></div>`;
    }
    const rows = numbers.preview?.plan || [];
    const byNumber = new Map(rows.filter((row) => row.proposed).map((row) => [Number(row.proposed), row]));
    const cityBlocks = new Set(numbers.plan.blocks.filter((block) => block.city).map((block) => block.id));
    for (const part of parts) {
      const row = body.querySelector(`[data-block="${CSS.escape(part.id)}"]`);
      const facts = blockFacts(part, rows, byNumber, cityBlocks);
      row.querySelector("strong").textContent = part.name || "New block";
      const note = row.querySelector(".row-text small");
      note.textContent = facts.problem || facts.takes;
      note.className = facts.problem ? "tone-bad" : "";
      row.querySelector(".number-cells").innerHTML = facts.cells;
      const used = row.querySelector(".number-range small");
      used.textContent = facts.used;
      used.className = facts.full && facts.used ? "tone-wait" : "";
      for (const input of row.querySelectorAll("input")) {
        if (input !== document.activeElement) input.value = part[input.dataset.edge] || "";
        input.setAttribute("aria-invalid", String(Boolean(rangeProblem(part))));
      }
    }
    body.querySelector(".city-rows").innerHTML = sharedCities(localCities());
    const organizeButton = body.querySelector('[data-act="organize"]');
    organizeButton.disabled = !canOrganize(entry);
    organizeButton.textContent = entry.dirty ? "Save, then organize" : "Organize this lineup";
    if (!body.querySelector(".numbers-left select:focus")) body.querySelector(".numbers-left").innerHTML = leftOver(rows);
  });
}
// Filled once it opens.
$("#numbersLineups").addEventListener("toggle", (event) => {
  const id = event.target.dataset.drawer?.slice("lineup:".length);
  if (event.target.open && numbers.of.has(id)) paintLineup(id);
}, true);

/** Channels and types no block takes. */
function leftOver(rows) {
  const left = rows.filter((row) => row.status === "review" || row.status === "conflict");
  const orphans = Object.keys(NUMBER_TYPES).filter((type) => !numbers.plan.blocks.some((block) => block.types.includes(type)));
  return [
    orphans.length ? `<p class="page-status tone-wait">No block takes ${escapeHtml(orphans.map((type) => NUMBER_TYPES[type]).join(", "))}.</p>` : "",
    left.length ? `<div class="numbers-head"><h3>Without a place</h3></div><p class="page-status">These keep the number they have. Choose a block to give them one.</p><div class="list">${left.map((row) => `<div class="row"><div class="row-main"><span class="row-number">${escapeHtml(row.old || "–")}</span><span class="row-text"><strong>${escapeHtml(row.title)}</strong><small>${escapeHtml(row.reason.replace(/^Invalid [\w ]+: /, "").replace(/^./, (c) => c.toUpperCase()))}</small></span></div>${row.market || row.category === "local" ? "" : `<select class="place-channel" data-title="${escapeHtml(row.title)}" aria-label="Block for ${escapeHtml(row.title)}"><option value="">Choose</option>${numbers.plan.blocks.filter((block) => !block.city).map((block) => `<option value="${escapeHtml(block.id)}">${escapeHtml(block.name)}</option>`).join("")}</select>`}</div>`).join("")}</div>` : ""
  ].join("");
}
function renderGroupSpread() {
  const spread = numbers.of.size ? groupsToSpread() : [];
  $("#groupSpread").classList.toggle("list", spread.length > 0);
  $("#groupSpread").innerHTML = spread.map(({ name, items }) => {
    const titles = [...new Set(items.map((item) => item.title))], lineups = [...new Set(items.map((item) => item.lineup))];
    return `<div class="row group-spread"><div class="row-main"><span class="row-text"><strong>${escapeHtml(name)}</strong><small>${escapeHtml(`${titles.slice(0, 4).join(", ")}${titles.length > 4 ? ` and ${titles.length - 4} more` : ""} ${titles.length === 1 ? "is" : "are"} in another group in ${lineups.join(", ")}.`)}</small></span></div><button type="button" class="secondary" data-group="${escapeHtml(name)}">Use everywhere</button></div>`;
  }).join("");
}

/** Cities that still use the range for all locals. */
function sharedCities(cities) {
  return [...cities].filter(([city]) => !numbers.plan.blocks.some((block) => block.city === city)).map(([city, { name, rows }]) => {
    return `<div class="row city-row"><div class="row-main"><span class="row-text"><strong>${escapeHtml(name)}</strong><small>${escapeHtml(`${plural(rows.length, "channel")}, with the other locals`)}</small></span></div><button type="button" class="secondary" data-city="${escapeHtml(city)}">Own block</button></div>`;
  }).join("");
}
/** A city gets its own block, at first where its channels are now. */
function addCityBlock(city) {
  const { name, rows } = localCities().get(city);
  const now = rows.filter((row) => !row.locked && /^\d{4}$/.test(row.proposed)).map((row) => Number(row.proposed)).sort((a, b) => a - b);
  const from = Math.max(1000, Math.floor((now[0] ?? numbers.plan.locals.from) / 10) * 10);
  const id = `city-${city.toLowerCase().replace(/[^a-z0-9]+/g, "-")}`.slice(0, 40);
  numbers.plan.blocks.push({ id, name: name.slice(0, 40), city, antenna: true, from, to: Math.min(9999, Math.max(from + 24, Math.min(now.at(-1) || 0, from + 99))), types: [], groups: [], picks: [] });
  numberPlanChanged();
  openBlockSheet(id);
}

const openBlock = () => numbers.openId === "local" ? { id: "local", name: "Locals", ...numbers.plan.locals } : numbers.plan.blocks.find((block) => block.id === numbers.openId);

function openBlockSheet(id) {
  numbers.openId = id;
  const block = openBlock();
  const local = id === "local";
  $("#blockName").value = block.name;
  $("#blockFrom").value = block.from || "";
  $("#blockTo").value = block.to || "";
  $("#blockNameField").classList.toggle("hidden", local || Boolean(block.city));
  $("#blockMenu").classList.toggle("hidden", local);
  for (const part of ["#blockTypesField", "#blockGroupsField"]) $(part).classList.toggle("hidden", Boolean(block.city));
  $("#blockAntennaField").classList.toggle("hidden", !block.city);
  $("#blockAntenna").checked = block.antenna === true;
  $("#blockDeleteBtn").textContent = block.city ? "Put it with the other locals" : "Delete this block";
  if (block.city) {
    const titles = new Set(localCities().get(block.city)?.rows.map((row) => row.title));
    $("#blockPickNames").innerHTML = [...titles].map((name) => `<option value="${escapeHtml(name)}"></option>`).join("");
    $("#blockPickInput").value = "";
  } else if (!local) {
    $("#blockTypes").innerHTML = Object.entries(NUMBER_TYPES).map(([type, name]) => `<label class="chip"><input type="checkbox" value="${type}"${block.types.includes(type) ? " checked" : ""}>${escapeHtml(name)}</label>`).join("");
    const groups = ownGroups();
    $("#blockGroupsField").classList.toggle("hidden", !groups.length);
    $("#blockGroups").innerHTML = groups.map((name) => `<label class="chip"><input type="checkbox" value="${escapeHtml(name)}"${block.groups.some((own) => groupKey(own) === groupKey(name)) ? " checked" : ""}>${escapeHtml(name)}</label>`).join("");
    const names = new Map(state.playlists.flatMap((pl) => (pl.playlist_items || []).filter((item) => !item.metadata?.radio).map((item) => [item.title.toLowerCase(), item.title])));
    $("#blockPickNames").innerHTML = [...names.values()].sort((a, b) => a.localeCompare(b)).map((name) => `<option value="${escapeHtml(name)}"></option>`).join("");
    $("#blockPickInput").value = "";
  }
  renderBlockResult();
  $("#blockSheet").showModal();
  $("#blockSheet .sheet-body").scrollTop = 0;
  (local || block.name ? $("#blockSheetTitle") : $("#blockName")).focus();
}

function renderBlockResult() {
  const block = numbers.openId && openBlock();
  if (!block) return;
  $("#blockSheetTitle").textContent = block.name || "New block";
  const problem = rangeProblem(block);
  const shared = problem ? [] : planParts().filter((other) => other.id !== block.id && !isElsewhere(other) && !rangeProblem(other) && other.from <= block.to && other.to >= block.from).map((other) => other.name);
  $("#blockNote").className = `field-help${problem ? " error" : ""}`;
  $("#blockContents").classList.toggle("hidden", block.id === "local" || Boolean(block.city && block.antenna));
  $("#blockAntennaNote").textContent = block.antenna ? `Channel 2 is ${antennaBase(block) + 2}. One that doesn’t fit takes the next free number` : "Off: one after another, in the order you choose";
  $("#blockNote").textContent = problem || (block.id === "local" ? "Each local gets the hundred plus its antenna channel. Puerto Rico locals start at 50. Cities with their own block don’t use these."
    : shared.length ? `Shares numbers with ${shared.join(", ")}. ${shared.includes("Locals") ? "Locals keep theirs; this block uses the free ones." : "Each channel takes a free one, so none is used twice."}` : "");
  if (block.id !== "local") $("#blockPicks").innerHTML = block.picks.map((name, at) => `<button type="button" class="chip" data-pick="${at}" aria-label="Take out ${escapeHtml(name)}">${escapeHtml(name)} <span aria-hidden="true">×</span></button>`).join("");
  const isOwn = (row) => (block.city ? row.city === block.city : row.tierId === block.id);
  const rows = (numbers.preview?.plan || []).filter((row) => /^\d{4}$/.test(row.proposed) && (isOwn(row) || (Number(row.proposed) >= block.from && Number(row.proposed) <= block.to)));
  const lineup = lineupTitle(numbers.lineup);
  $("#blockSheetStatus").textContent = problem ? "" : `${block.from}–${block.to}`;
  $("#blockResultTitle").textContent = lineup ? `In ${lineup}` : "";
  $("#blockResult").innerHTML = rows.map((row) => {
    const own = isOwn(row);
    const note = !own ? (row.tierId === "local" ? "Local" : planParts().find((other) => other.id === row.tierId)?.name || "Keeps this number")
      : row.locked ? "Number set by hand" : row.old && row.old !== row.proposed ? `Now ${row.old}` : "";
    return `<div class="row${own ? "" : " is-dim"}"><div class="row-main"><span class="row-number">${escapeHtml(row.proposed)}</span><span class="row-text"><strong>${escapeHtml(row.title)}</strong><small>${escapeHtml(note)}</small></span></div></div>`;
  }).join("") || (lineup ? `<p class="list-empty">No channels here yet.</p>` : "");
  const fixed = rows.filter((row) => isOwn(row) && row.locked).length;
  $("#blockUnlock").classList.toggle("hidden", !fixed);
  $("#blockUnlock").textContent = `Let ${plural(fixed, "hand-set number")} follow the block`;
}
$("#blockUnlock").addEventListener("click", async (event) => {
  const block = openBlock();
  const ids = numbers.preview.plan.filter((row) => row.locked && (block.city ? row.city === block.city : row.tierId === block.id)).map((row) => row.id);
  event.target.disabled = true;
  try {
    for (let i = 0; i < ids.length; i += 40) await api("/api/v1/admin/channel-group", { method: "POST", body: JSON.stringify({ unlock: true, itemIds: ids.slice(i, i + 40) }) });
    showToast(`${plural(ids.length, "channel")} will move when you organize this lineup.`, "success");
    await Promise.all([previewNumbers(numbers.lineup), countNumberMoves([numbers.lineup])]);
  } catch (error) { showToast(error.message, "error"); }
  finally { event.target.disabled = false; }
});

function addPick(block, title) {
  const name = title.trim();
  if (!name) return;
  const same = (other) => other.toLowerCase() === name.toLowerCase();
  // Two cities can both have an "NBC"; elsewhere a channel is in one block.
  for (const other of block.city ? [block] : numbers.plan.blocks.filter((entry) => !entry.city)) other.picks = other.picks.filter((pick) => !same(pick));
  block.picks.push(name);
  numberPlanChanged();
}

/** The lineup whose box something happened in becomes the one being worked on. */
function workOn(target) {
  const id = target.closest("[data-drawer]")?.dataset.drawer.slice("lineup:".length);
  if (!numbers.of.has(id)) return false;
  numbers.lineup = id;
  return true;
}
$("#numbersLineups").addEventListener("click", (event) => {
  const button = event.target.closest(".drawer-body button");
  if (!button || !workOn(button)) return;
  const id = numbers.lineup;
  if (button.matches(".number-block")) return openBlockSheet(button.closest("[data-block]").dataset.block);
  if (button.dataset.city) return addCityBlock(button.dataset.city);
  if (button.dataset.act === "add") {
    // Starts after the last block, at a round number.
    const last = Math.max(numbers.plan.locals.to, ...numbers.plan.blocks.map((block) => block.to || 0));
    const from = Math.min(9900, Math.ceil((last + 1) / 100) * 100);
    const block = { id: `b${Date.now().toString(36)}`, name: "", from, to: from + 49, types: [], groups: [], picks: [] };
    numbers.plan.blocks.push(block);
    numberPlanChanged();
    return openBlockSheet(block.id);
  }
  if (button.dataset.act === "standard") {
    if (!numbers.defaults || !confirm(`Give ${lineupTitle(id)} the standard blocks? Nothing is saved until you press Save.`)) return;
    numbers.of.get(id).plan = structuredClone(numbers.defaults);
    return numberPlanChanged();
  }
  if (button.dataset.act === "copy") return copyToEveryLineup();
  if (button.dataset.act !== "organize") return;
  const playlist = state.playlists.find((pl) => pl.id === id);
  if (isProtected(playlist)) return organize([playlist]);
  state.selectedStudioPlaylistId = id;
  openBulkNumbering(id);
  document.querySelector("dialog.bulk-numbering-dialog")?.addEventListener("close", () => { if (currentView === "numbers") countNumberMoves([id]); });
});
/** The only way an edit reaches other lineups. A city only they have keeps its block. */
function copyToEveryLineup() {
  const from = numbers.lineup, source = numbers.plan;
  const others = otherLineups();
  if (!confirm(`Copy the blocks of ${lineupTitle(from)} to ${others.map((pl) => pl.title).join(", ")}? Theirs are replaced. Nothing is saved until you press Save.`)) return;
  numbers.newShared = structuredClone(source); // New lineups start with these too.
  for (const pl of others) {
    const entry = numbers.of.get(pl.id);
    const theirs = entry.plan.blocks.filter((block) => block.city && !source.blocks.some((other) => other.city === block.city));
    entry.plan = { ...structuredClone(source), blocks: [...structuredClone(source.blocks), ...theirs].sort((a, b) => a.from - b.from) };
    inLineup(pl.id, numberPlanChanged);
  }
  inLineup(from, numberPlanChanged);
}
$("#numbersLineups").addEventListener("input", (event) => {
  const { edge } = event.target.dataset;
  if (!edge || !workOn(event.target)) return;
  const id = event.target.closest("[data-block]").dataset.block;
  const target = id === "local" ? numbers.plan.locals : numbers.plan.blocks.find((block) => block.id === id);
  target[edge] = Number(event.target.value);
  numberPlanChanged();
});
$("#numbersLineups").addEventListener("change", (event) => {
  if (!event.target.matches(".place-channel") || !workOn(event.target)) return;
  const block = numbers.plan.blocks.find((entry) => entry.id === event.target.value);
  event.target.blur();
  if (block) addPick(block, event.target.dataset.title);
});
$("#blockForm").addEventListener("input", (event) => {
  if (event.target.id === "blockPickInput") return;
  const target = numbers.openId === "local" ? numbers.plan.locals : openBlock();
  target.from = Number($("#blockFrom").value);
  target.to = Number($("#blockTo").value);
  if (target.city) target.antenna = $("#blockAntenna").checked;
  else if (numbers.openId !== "local") {
    target.name = $("#blockName").value;
    target.types = $$("#blockTypes input:checked").map((input) => input.value);
    target.groups = $$("#blockGroups input:checked").map((input) => input.value);
    // A group belongs to one block.
    for (const other of numbers.plan.blocks) if (other !== target) other.groups = other.groups.filter((name) => !target.groups.some((own) => groupKey(own) === groupKey(name)));
  }
  numberPlanChanged();
});
$("#blockPickAdd").addEventListener("click", () => { addPick(openBlock(), $("#blockPickInput").value); $("#blockPickInput").value = ""; $("#blockPickInput").focus(); });
$("#blockPickInput").addEventListener("keydown", (event) => { if (event.key === "Enter") { event.preventDefault(); $("#blockPickAdd").click(); } });
$("#blockPicks").addEventListener("click", (event) => {
  const chip = event.target.closest("[data-pick]");
  if (!chip) return;
  openBlock().picks.splice(Number(chip.dataset.pick), 1);
  numberPlanChanged();
});
$("#blockDeleteBtn").addEventListener("click", () => {
  closeMenus();
  const block = openBlock();
  if (!block.city && !confirm(`Delete ${block.name || "this block"}? Its channels go to other blocks that take their type.`)) return;
  numbers.plan.blocks = numbers.plan.blocks.filter((other) => other !== block);
  $("#blockSheet").close();
  numberPlanChanged();
});
$("#blockSheet").addEventListener("pointerdown", (event) => { if (event.target.id === "blockSheet") { event.preventDefault(); event.target.close(); } });
$("#blockSheet").addEventListener("close", () => { numbers.openId = null; });

$("#saveNumbersBtn").addEventListener("click", async (event) => {
  const changed = [...numbers.of].filter(([, entry]) => entry.dirty);
  for (const [id] of changed) {
    const wrong = inLineup(id, () => planParts().find((part) => rangeProblem(part) || !part.name.trim()));
    if (!wrong) continue;
    showToast(`${lineupTitle(id)}, ${wrong.name || "the new block"}: ${rangeProblem(wrong) || "give it a name."}`, "warning");
    lineupBox(id).open = true;
    return;
  }
  event.target.disabled = true;
  const save = (data) => api("/api/v1/admin/number-plan", { method: "PUT", body: JSON.stringify(data) });
  try {
    if (numbers.newShared) { numbers.shared = (await save({ plan: numbers.newShared })).plan; numbers.newShared = null; }
    for (const [id, entry] of changed) {
      const sent = JSON.stringify(entry.plan);
      const { plan } = await save({ playlistId: id, plan: entry.plan });
      if (JSON.stringify(entry.plan) !== sent) continue; // Edited while it was being saved.
      entry.plan = plan;
      entry.dirty = false;
      paintLineup(id);
    }
    showToast(`Numbers saved for ${changed.length > 3 ? plural(changed.length, "lineup") : changed.map(([id]) => lineupTitle(id)).join(", ")}. Organize to use them.`, "success");
  } catch (error) { showToast(error.message, "error"); }
  event.target.disabled = false;
  setUnsaved("numbers", [...numbers.of.values()].some((entry) => entry.dirty));
  await countNumberMoves(changed.map(([id]) => id));
});
$("#groupSpread").addEventListener("click", async (event) => {
  const button = event.target.closest("[data-group]");
  const entry = button && groupsToSpread().find(({ name }) => name === button.dataset.group);
  if (!entry) return;
  button.disabled = true;
  try {
    await putInGroup(entry.name, entry.items);
    showToast(`${entry.name} is now in every lineup that has those channels.`, "success");
  } catch (error) { showToast(error.message, "error"); }
  await loadPlaylists();
  renderGroupSpread();
  await refreshNumbers();
});
$("#organizeAllBtn").addEventListener("click", () => organize(readyLineups()));
/** After channels changed: every lineup again, also the ones with edits that aren't saved. */
const refreshNumbers = () => Promise.all([countNumberMoves(), ...[...numbers.of].filter(([, entry]) => entry.dirty).map(([id]) => previewNumbers(id))]);

async function organize(ready) {
  const total = ready.reduce((sum, pl) => sum + numbers.of.get(pl.id).saved.changes, 0);
  if (!ready.length || !confirm(`Move ${plural(total, "channel")} in ${ready.map((pl) => pl.title).join(", ")}? Their numbers change on every TV that uses them. This can't be undone with one tap.${ready.some(isProtected) ? ` ${ready.filter(isProtected).map((pl) => pl.title).join(", ")} is no longer protected after this; its locals keep their numbers.` : ""}`)) return;
  $("#organizeAllBtn").disabled = true;
  const failed = [];
  let sentTo = 0;
  for (const pl of ready) {
    const policy = (numbering_policy) => api(`/api/v1/admin/playlists/${pl.id}`, { method: "PATCH", body: JSON.stringify({ numbering_policy }) });
    try {
      if (isProtected(pl)) await policy("regional");
      // Applies exactly what was counted: the Worker refuses if the lineup or the plan changed since.
      try { await numberingApi(pl.id, { token: numbers.of.get(pl.id).saved.token, apply: true, acknowledgeReview: true, asIfOpen: true }); }
      catch (error) { if (isProtected(pl)) await policy("curated"); throw error; }
      sentTo += (await api(`/api/v1/admin/playlists/${pl.id}/push`, { method: "POST" })).totalDevices || 0;
    } catch (error) { failed.push(`${pl.title}: ${error.message}`); }
  }
  await loadPlaylists();
  showToast(failed.length ? failed.join(" ") : `${plural(ready.length, "lineup")} organized and sent to ${plural(sentTo, "TV")}.`, failed.length ? "error" : "success");
  await refreshNumbers();
}

async function openBulkNumbering(playlistId) {
  const playlist = state.playlists.find((p) => p.id === playlistId);
  if (!playlist || playlistId !== state.selectedStudioPlaylistId) {
    showToast("The lineup changed. Try again.");
    return;
  }

  const existing = document.querySelector("dialog.bulk-numbering-dialog");
  if (existing?.open) {
    existing.focus();
    return;
  }
  existing?.remove();

  const initialPolicy = resolvePlaylistPolicyClient(playlist);
  const fillOnly = initialPolicy === "curated";
  const dialog = document.createElement("dialog");
  dialog.className = "bulk-numbering-dialog";
  dialog.setAttribute("aria-labelledby", "bnDialogTitle");
  dialog.innerHTML = `
    <header class="bn-header">
      <div class="bn-header-main">
        <div class="bn-eyebrow-row">
          <span class="bn-eyebrow">Channel numbers</span>
          <span id="bnPolicyBadge" class="playlist-policy-badge ${initialPolicy === "curated" ? "is-curated" : initialPolicy === "regional" ? "is-regional" : ""}">${escapeHtml(playlistPolicyLabel(initialPolicy))}</span>
        </div>
        <div class="bn-title-row">
          <h3 id="bnDialogTitle"></h3>
        </div>
        <p class="bn-subtitle">Check the new numbers before they are saved. Only this playlist is affected; stream URLs &amp; EPG mappings are preserved.</p>
      </div>
      <div class="bn-header-right">
        <div class="bn-mode-switch" role="tablist" aria-label="Numbering scope">
          <button type="button" class="bn-mode-btn${fillOnly ? " is-active" : ""}" data-mode="missing_only" role="tab" aria-selected="${fillOnly}">Only missing numbers</button>
          <button type="button" class="bn-mode-btn${fillOnly ? "" : " is-active"}" data-mode="reorganize" role="tab" aria-selected="${!fillOnly}">Renumber everything</button>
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
        <input data-search type="search" placeholder="Find a channel" aria-label="Search preview">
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

  dialog.querySelector("#bnDialogTitle").textContent = "Number " + playlist.title;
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
  let planMode = fillOnly ? "missing_only" : "reorganize";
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
          // Only locals have a market. Without one a channel is the same everywhere.
          ["", row.market ? "Market…" : "No market (cable or streaming)"],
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
        throw new Error("This preview is for another lineup. Close it and try again.");
      }
      const expectedIds = new Set((playlist.playlist_items || []).map((item) => String(item.id)));
      const returnedIds = new Set(data.plan.map((row) => String(row.id)));
      if (expectedIds.size !== returnedIds.size || returnedIds.size !== data.plan.length || [...returnedIds].some((id) => !expectedIds.has(id))) {
        rowsWrap.replaceChildren();
        throw new Error("The lineup changed. Close this and try again.");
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

  // Only a type someone chose; one the numbering worked out follows the group.
  $("#itemNumberingCategory").value = $("#itemNumberingCategory").dataset.before = metadata.numbering_category_set ? metadata.numbering_category || "" : "";
  $("#itemMarketCode").value = metadata.market_code || "";
  $("#itemOtaMajor").value = metadata.ota_major_channel || "";
  $("#itemNumberingReset").checked = false;
  $("#itemNetworkFamily").value = metadata.network_family || "";
  $("#itemOtaMinor").value = metadata.ota_minor_channel || "";
  syncItemNumberingMode();
  $("#itemGroup").value = metadata.group || "";
  $("#itemGroup").dataset.before = groupKey(metadata.group);
  $("#itemGroupEverywhere").checked = false; // Other lineups change only when it is asked for, each time.
  syncGroupEverywhere();
  $("#itemMediaUrl").value = item?.media_url || "";
  $("#itemBackupUrl").value = $("#itemBackupUrl").dataset.before = metadata.backup_url || "";
  $("#itemBackupEverywhere").checked = true;
  syncBackupEverywhere();
  $("#itemTvgLogo").value = metadata.tvg_logo || "";
  $("#itemHidden").checked = metadata.hidden === true;
  $("#itemPosition").value = String(item?.position || (playlist?.playlist_items?.length || 0) + 1);
  $("#playlistItemDialogTitle").textContent = item ? "Edit channel" : "Add channel";
  $("#deleteCurrentChannel").classList.toggle("hidden", !item);
  $("#itemError").textContent = "";
  $("#playlistItemDialog").showModal();
  scheduleNumberPreview();
}

/** A new group can go to the same channel in the other lineups. */
function syncGroupEverywhere() {
  const group = $("#itemGroup").value.trim();
  const others = group && !LOCAL_GROUP.test(groupKey(group)) && groupKey(group) !== $("#itemGroup").dataset.before ? inOtherGroups($("#itemTitle").value, group, $("#itemId").value) : [];
  $("#itemGroupEverywhereRow").classList.toggle("hidden", !others.length);
  $("#itemGroupEverywhereNote").textContent = [...new Set(others.map((item) => item.lineup))].join(", ");
  return $("#itemGroupEverywhere").checked ? others : [];
}
/** The same channel in the other lineups, when its backup link changed. */
function syncBackupEverywhere() {
  const link = $("#itemBackupUrl").value.trim();
  const key = channelKey($("#itemTitle").value);
  const others = key && link !== $("#itemBackupUrl").dataset.before
    ? state.playlists.flatMap((pl) => (pl.playlist_items || [])
      .filter((item) => item.id !== $("#itemId").value && channelKey(item.title) === key && !item.metadata?.radio && (item.metadata?.backup_url || "") !== link)
      .map((item) => ({ id: item.id, lineup: pl.title })))
    : [];
  $("#itemBackupEverywhereRow").classList.toggle("hidden", !others.length);
  $("#itemBackupEverywhereNote").textContent = [...new Set(others.map((item) => item.lineup))].join(", ");
  return $("#itemBackupEverywhere").checked ? others : [];
}
$("#itemBackupUrl").addEventListener("input", syncBackupEverywhere);
$("#itemTitle").addEventListener("input", syncBackupEverywhere);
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
  const category = $("#itemNumberingCategory");
  return {
    tvg_chno: $("#itemTvgChno").value || null,
    ...(mode !== "preserve" ? { numbering_mode: mode } : {}),
    ...(category.value !== category.dataset.before ? { numbering_category: category.value || null, numbering_category_set: Boolean(category.value) } : {}),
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
for (const id of ["itemTitle", "itemGroup"]) $(`#${id}`).addEventListener("input", syncGroupEverywhere);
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
      backup_url: $("#itemBackupUrl").value.trim() || null,
      hidden: $("#itemHidden").checked
    },
    duration_seconds: -1
  };
  try {
    const path = itemId
      ? `/api/v1/admin/playlists/${playlistId}/items/${itemId}`
      : `/api/v1/admin/playlists/${playlistId}/items`;
    const everywhere = syncGroupEverywhere();
    await api(path, { method: itemId ? "PATCH" : "POST", body: JSON.stringify(payload) });
    if (everywhere.length) await putInGroup(payload.metadata.group.trim(), everywhere);
    const backups = syncBackupEverywhere().map((item) => item.id);
    for (let i = 0; i < backups.length; i += 40) {
      await api("/api/v1/admin/channel-group", { method: "POST", body: JSON.stringify({ backupUrl: payload.metadata.backup_url, itemIds: backups.slice(i, i + 40) }) });
    }
    $("#playlistItemDialog").close();
    await loadPlaylists();
    const reordered = await sortAndPersistPlaylistByChannelNumber(playlistId, { silent: true });
    toast(
      itemId
        ? (reordered ? "Channel updated & sorted by CH #." : "Channel updated.")
        : (reordered ? "Channel added & sorted by CH #." : "Channel added.")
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
    setHtml(container, '<p class="list-empty">No groups match.</p>');
    return;
  }

  if (!setHtml(container, filtered.map((group) => {
    const playlist = state.playlists.find((item) => item.id === group.playlist_id);
    const devices = state.devices.filter((device) => device.box_group_id === group.id);
    const tvs = devices.length ? `${devices.length} TV${devices.length === 1 ? "" : "s"}, ${devices.filter(isOnline).length} online` : "No TVs";
    const attrs = `data-id="${group.id}"`;
    return listRow({
      cls: "edit-box-group", attrs, title: escapeHtml(group.name),
      sub: escapeHtml([playlist?.title || "No lineup", tvs, group.default_channel_policy === "block" && "only allowed channels"].filter(Boolean).join(", ")),
      menu: `<button type="button" class="edit-group-policy" ${attrs}>Allowed channels</button>
        <button type="button" class="push-group-boxes" ${attrs} ${devices.length ? "" : "disabled"}>Send lineup to its TVs</button>`
    });
  }).join(""))) return;

  $$(".edit-box-group").forEach((button) => button.addEventListener("click", () => openBoxGroup(button.dataset.id)));
  $$(".edit-group-policy").forEach((button) => button.addEventListener("click", () => openChannelPolicy("group", button.dataset.id)));
  $$(".push-group-boxes").forEach((btn) => btn.addEventListener("click", async () => {
    btn.disabled = true;
    try {
      const group = state.groups.find((g) => g.id === btn.dataset.id);
      if (!group) return;
      const groupBoxes = state.devices.filter((d) => d.box_group_id === group.id);
      if (!groupBoxes.length) {
        showToast("This group has no TVs.", "warning");
        return;
      }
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
      showToast(`Lineup sent to ${groupBoxes.length} TV${groupBoxes.length === 1 ? "" : "s"} (${onlineBoxes.length} active now).`, "success");
      await loadDevices();
    } catch (err) {
      showToast(err.message, "error");
    } finally {
      btn.disabled = false;
    }
  }));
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
          <span><strong>${escapeHtml(device.name || "Untitled")}</strong> <small>${escapeHtml([device.room_number, isDevOnline ? "online" : "offline"].filter(Boolean).join(", "))}</small></span>
        </label>
      `;
    }).join("");
  }

  $("#boxGroupDialogTitle").textContent = group ? group.name : "Add group";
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
        throw new Error(`Group saved. ${failed} of ${affectedDevices.length} TVs could not be changed. Try again.`);
      }
    }

    $("#boxGroupDialog").close();
    await loadDevices();
    await loadDevices();
    showToast(syncToBoxes ? `Group saved.` : "Group saved. Its TVs get it the next time settings are sent.", "success");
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
  if (!id || !confirm("Delete this group? Its TVs stay, without the group’s lineup.")) return;
  await api(`/api/v1/admin/box-groups/${id}`, { method: "DELETE" });
  $("#boxGroupDialog").close();
  await loadDevices();
  await loadDevices();
  showToast("Group deleted.", "success");
});

let activePolicy = null;
async function openChannelPolicy(targetType, targetId) {
  try {
    if (!state.playlists.length) await loadPlaylists();
    const target = targetType === "group" ? state.groups.find((item) => item.id === targetId) : state.devices.find((item) => item.id === targetId);
    const group = targetType === "device" ? state.groups.find((item) => item.id === target?.box_group_id) : target;
    const playlistId = targetType === "group" ? target?.playlist_id : (target?.assigned_playlist_id || group?.playlist_id);
    const playlist = state.playlists.find((item) => item.id === playlistId);
    if (!target) { showToast("That group is gone. Reload the page.", "warning"); return; }
    if (!playlist) { showToast("Give this group a lineup first.", "warning"); return; }
    const own = await api(`/api/v1/admin/channel-policy/${targetType}/${targetId}`);
    let inherited = { rules: [], defaultPolicy: "allow" };
    if (targetType === "device" && group) inherited = await api(`/api/v1/admin/channel-policy/group/${group.id}`);
    activePolicy = { targetType, targetId, playlist, ownRules: new Map((own.rules || []).filter((rule) => rule.playlist_id === playlist.id).map((rule) => [rule.playlist_item_id, rule.decision])), ownDefault: own.defaultPolicy || (targetType === "group" ? "allow" : "inherit"), groupRules: new Map((inherited.rules || []).filter((rule) => rule.playlist_id === playlist.id).map((rule) => [rule.playlist_item_id, rule.decision])), groupDefault: inherited.defaultPolicy || "allow", groupName: group?.name || "" };
    $("#channelPolicyTargetType").value = targetType; $("#channelPolicyTargetId").value = targetId; $("#channelPolicyPlaylistId").value = playlist.id;
    $("#channelPolicyTitle").textContent = `${target.name}: allowed channels`; $("#channelPolicySubtitle").textContent = `${playlist.title}. What you set on a single TV wins.`;
    $("#channelPolicyDefault").innerHTML = targetType === "group" ? `<option value="allow">Every channel, except the ones you block</option><option value="block">Block all unless allowed</option>` : `<option value="inherit">Same as the group</option><option value="allow">Every channel, except the ones you block</option><option value="block">Only the channels you allow</option>`;
    $("#channelPolicyDefault").value = activePolicy.ownDefault; $("#channelPolicySearch").value = "";
    const groups = [...new Set((playlist.playlist_items || []).map((item) => item.metadata?.group).filter(Boolean))].sort();
    $("#channelPolicyGroupFilter").innerHTML = `<option value="">All categories</option>` + groups.map((name) => `<option>${escapeHtml(name)}</option>`).join("");
    renderChannelPolicy(); $("#channelPolicyError").textContent = "";
    $("#channelPolicyDialog").showModal();
  } catch (error) {
    console.error("openChannelPolicy failed", error);
    showToast(`Could not open the allowed channels: ${error.message}`, "error");
  }
}

function policyEffective(itemId) {
  const own = activePolicy.ownRules.get(itemId); if (own) return { decision: own, reason: activePolicy.targetType === "device" ? "This box" : "This group" };
  if (activePolicy.ownDefault !== "inherit") return { decision: activePolicy.ownDefault, reason: "Not set here" };
  const group = activePolicy.groupRules.get(itemId); if (group) return { decision: group, reason: activePolicy.groupName || "Box group" };
  return { decision: activePolicy.groupDefault || "allow", reason: activePolicy.groupName ? `${activePolicy.groupName} default` : "Lineup" };
}

function renderChannelPolicy() {
  const query = $("#channelPolicySearch").value.trim().toLowerCase(); const groupFilter = $("#channelPolicyGroupFilter").value;
  const items = [...(activePolicy.playlist.playlist_items || [])].sort((a, b) => Number(a.position) - Number(b.position)).filter((item) => { const meta = item.metadata || {}; return (!groupFilter || meta.group === groupFilter) && [item.title, meta.tvg_chno, meta.group, meta.tvg_id].filter(Boolean).join(" ").toLowerCase().includes(query); });
  let allowed = 0; let blocked = 0;
  const headHtml = `<div class="policy-channel-head"><span>CH</span><span>Channel</span><span>Group</span><span>Effective</span><span>Rule</span></div>`;
  $("#channelPolicyList").innerHTML = headHtml + (items.length ? items.map((item) => { const meta = item.metadata || {}; const effective = policyEffective(item.id); effective.decision === "block" ? blocked++ : allowed++; return `<div class="policy-channel-row" data-item-id="${item.id}"><strong>${escapeHtml(meta.tvg_chno || item.position || "—")}</strong><span><strong>${escapeHtml(item.title)}</strong><small>${escapeHtml(meta.tvg_id || "")}</small></span><span>${escapeHtml(meta.group || "Ungrouped")}</span><span class="policy-result ${effective.decision === "block" ? "blocked" : "allowed"}">${effective.decision === "block" ? "Blocked" : "Allowed"}<small>${escapeHtml(effective.reason)}</small></span><select class="policy-rule"><option value="">Not set</option><option value="allow">Allow</option><option value="block">Block</option></select></div>`; }).join("") : `<div class="policy-empty">No channels match this filter.</div>`);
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
    await loadDevices();
    const count = result.pushedDevices || 0;
    if (syncToDevices) {
      showToast(count > 0 ? `Saved and sent to ${count} TV${count === 1 ? "" : "s"}.` : `Saved.`, "success");
    } else {
      showToast("Saved. TVs get it the next time settings are sent.", "success");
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
for (const id of ["#deviceAssignedPlaylist", "#deviceBoxGroup"]) $(id).addEventListener("change", () => fillPreviewChannels($("#homePreviewChannel").value));

/** Listings per lineup, read once per published guide: { updatedAt, total, missing: [item] }. */
const guideCoverage = new Map();
let guideCoverageRun = 0;

async function readGuideCoverage(playlist) {
  const { guide } = await api(`/api/v1/admin/playlists/${playlist.id}/guide`);
  const items = sortPlaylistItemsByChannelNumber(playlist.playlist_items);
  const key = `${guide?.updated_at || ""}|${items.map((item) => `${item.id}:${item.metadata?.tvg_id || ""}`).join()}`;
  if (guideCoverage.get(playlist.id)?.key === key) return;
  let missing = items;
  if (guide) {
    const response = await signedFetch(`/api/v1/admin/playlists/${playlist.id}/guide.xml`);
    if (!response.ok) throw new Error("Could not read this guide.");
    const xml = await response.text();
    const listed = channelsWithListings(xml);
    const channels = parseXmlTv(`<tv>${(xml.match(/<channel\b[\s\S]*?<\/channel>/g) || []).join("")}</tv>`);
    const match = buildEpgChannelMatcher([...channels.querySelectorAll("channel")]);
    missing = items.filter((item) => !listed.has((match(item)?.getAttribute("id") || item.metadata?.tvg_id || "").toLowerCase()));
  }
  guideCoverage.set(playlist.id, { key, updatedAt: guide?.updated_at || "", total: items.length, missing });
}

/** The Guide page: how complete each lineup's guide is, then every channel that has no listings. */
async function openGuideHome() {
  $("#guideDetail").classList.add("hidden");
  $("#guideHome").classList.remove("hidden");
  if (!state.playlists.length) await loadPlaylists();
  renderGuideHome();
  const run = ++guideCoverageRun;
  await Promise.all(state.playlists.map(async (playlist) => {
    try { await readGuideCoverage(playlist); }
    catch (error) { guideCoverage.set(playlist.id, { error: error.message, total: 0, missing: [] }); }
    if (run === guideCoverageRun) renderGuideHome();
  }));
}

function renderGuideHome() {
  const rows = state.playlists.map((playlist) => {
    const info = guideCoverage.get(playlist.id);
    const matched = info ? info.total - info.missing.length : 0;
    const updated = info?.updatedAt ? `, updated ${formatRelativeTime(info.updatedAt)}` : "";
    const sub = !info ? "Checking…" : info.error ? info.error : !info.total ? "No channels"
      : !info.updatedAt ? "Not published yet"
      : `${info.missing.length ? `${matched} of ${info.total} channels have listings` : "Every channel has listings"}${updated}`;
    return listRow({
      cls: "open-guide", attrs: `data-id="${playlist.id}"`, title: escapeHtml(playlist.title), sub: escapeHtml(sub), tone: info?.error ? "bad" : "",
      cells: `<span class="meter" aria-hidden="true"><span style="width:${info?.total ? Math.round(matched / info.total * 100) : 0}%"></span></span>`
    });
  }).join("");
  if (setHtml($("#guideCoverage"), rows || '<p class="list-empty">Add a lineup first.</p>')) {
    $$(".open-guide").forEach((button) => button.addEventListener("click", () => openGuideDetail(button.dataset.id)));
  }
  // A channel that is in several lineups shows once, with the lineups named.
  const gaps = new Map();
  for (const playlist of state.playlists) {
    for (const item of guideCoverage.get(playlist.id)?.missing || []) {
      const key = `${item.metadata?.tvg_chno || ""}|${item.title}`.toLowerCase();
      if (gaps.has(key)) gaps.get(key).lineups.push(playlist.title);
      else gaps.set(key, { item, playlistId: playlist.id, lineups: [playlist.title] });
    }
  }
  $("#guideGapsTitle").classList.toggle("hidden", !gaps.size);
  $("#guideGaps").classList.toggle("hidden", !gaps.size);
  if (setHtml($("#guideGaps"), [...gaps.values()].map(({ item, playlistId, lineups }) => `<div class="row">
      <span class="row-main"><span class="row-number">${escapeHtml(item.metadata?.tvg_chno || "–")}</span>
        <span class="row-text"><strong>${escapeHtml(item.title)}</strong><small>${escapeHtml(lineups.join(", "))}</small></span></span>
      <button type="button" class="secondary match-channel" data-item-id="${item.id}" data-id="${playlistId}">Match</button>
    </div>`).join(""))) {
    $$(".match-channel").forEach((button) => button.addEventListener("click", async () => {
      button.disabled = true;
      try {
        await openGuideDetail(button.dataset.id);
      } finally { button.disabled = false; }
    }));
  }
}

/** One lineup's guide, hour by hour. */
async function openGuideDetail(playlistId) {
  guideCoverageRun++;
  $("#guideHome").classList.add("hidden");
  $("#guideDetail").classList.remove("hidden");
  window.scrollTo(0, 0);
  const select = $("#epgPlaylistSelect");
  select.innerHTML = state.playlists.map((playlist) => `<option value="${playlist.id}">${escapeHtml(playlist.title)}</option>`).join("");
  select.value = playlistId;
  state.selectedStudioPlaylistId = playlistId;
  if (epgState.playlistId !== playlistId || !epgState.doc) await loadManagedEpg(playlistId);
  else loadGuideTwins(playlistId);
}
$("#guideBackBtn").addEventListener("click", () => {
  if (epgState.dirty && !confirm("Leave without publishing your guide changes?")) return;
  if (epgState.dirty) epgState.doc = null;
  epgState.dirty = false;
  openGuideHome();
});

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

function setEpgDocument(doc, message, { published = false } = {}) {
  epgState.doc = doc;
  epgState.dirty = false;
  epgState.isPublishedView = published;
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
}

const GLZ_MASTER_EPG_URL = "https://github.com/yadielglz/glz-tv/releases/download/epg-live/glz-master-epg.xml.gz";
const DEFAULT_SMART_EPG_URLS = [
  GLZ_MASTER_EPG_URL,
  "https://epgshare01.online/epgshare01/epg_ripper_US2.xml.gz",
  "https://storage.cablerebel.com/eee/files/utc.xml.gz"
].join("\n");

let managedEpgRead = 0;

async function loadManagedEpg(playlistId) {
  const read = ++managedEpgRead;
  epgState.playlistId = playlistId;
  epgState.doc = null;
  epgState.publishedGuide = null;
  closeGuideTwins();
  epgState.sourceUrl = "";
  epgState.dirty = false;
  ["#epgPublish", "#epgExportXml", "#epgExportGz", "#epgAutoMatch", "#epgAddChannel", "#epgAddProgramme"].forEach((id) => {
    const control = $(id);
    if (control) control.disabled = true;
  });
  if (!playlistId) {
    $("#epgTimeline").innerHTML = `<div class="epg-empty">Choose a lineup.</div>`;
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
      setEpgDocument(epgState.doc, "No guide yet. Update the listings to make one.");
      return;
    }
    epgState.sourceUrl = meta.guide.source_url || "";
    $("#epgFetchUrl").value = epgState.sourceUrl || DEFAULT_SMART_EPG_URLS;
    const response = await signedFetch(`/api/v1/admin/playlists/${playlistId}/guide.xml`);
    if (!response.ok) throw new Error("Could not load the managed guide.");
    const xml = await response.text();
    if (read === managedEpgRead) setEpgDocument(parseXmlTv(xml), `${meta.guide.channel_count} channels · ${meta.guide.programme_count} programmes · last published ${new Date(meta.guide.updated_at).toLocaleString()}`, { published: true });
    if (read === managedEpgRead) loadGuideTwins(playlistId);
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
    toast("This lineup has no guide yet.");
    return;
  }
  const playlist = state.playlists.find((item) => item.id === epgState.playlistId);
  if (!playlist) { toast("Choose a lineup first."); return; }
  const guideChannels = [...epgState.doc.querySelectorAll("channel")];
  if (!guideChannels.length) { toast("This guide has no channels."); return; }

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
    if (btn) { btn.disabled = false; btn.textContent = "Match automatically"; }
  }
}

/** Channels of the open lineup without a guide, and what they could be (codename gemelo). By id: lineups are read again now and then. */
const twins = { playlistId: "", run: 0, state: "", missing: [], found: new Map(), guide: [], failed: [], everywhere: false };
const TWIN_SOURCE_MS = 15 * 60_000;
const twinSources = new Map();

function closeGuideTwins() {
  Object.assign(twins, { playlistId: "", run: twins.run + 1, state: "", missing: [], found: new Map(), guide: [], failed: [], everywhere: false });
  renderGuideTwins();
}

/** Every channel with listings in one source. Kept a while: the lineups share most sources. */
function readTwinSource(url) {
  const kept = twinSources.get(url);
  if (kept && Date.now() - kept.at < TWIN_SOURCE_MS) return kept.channels;
  const channels = (async () => {
    const stream = await openGuideStream(url);
    const reader = guideReader(clientParseXmltvStampMs);
    for (;;) {
      const { done, value } = await stream.read();
      if (done) return reader.channels(isStackedSchedule);
      reader.push(value);
    }
  })();
  twinSources.set(url, { at: Date.now(), channels });
  channels.catch(() => twinSources.delete(url));
  return channels;
}

const isGuideMissing = (playlist, item) => Boolean(guideCoverage.get(playlist.id)?.missing.some((entry) => entry.id === item.id)) && !item.metadata?.radio;

/** A match made in the last week, by the Hub or by a person. Its listings take a few minutes; without any after an hour it's asked again. */
function recentGuideMatch(item) {
  const match = item.metadata?.guide_match;
  if (!match || match.to !== item.metadata.tvg_id) return null;
  const age = Date.now() - Date.parse(match.at);
  return age < (twins.missing.includes(item.id) ? 3_600_000 : 7 * 86_400_000) ? match : null;
}

const openTwins = (playlist) => sortPlaylistItemsByChannelNumber(playlist?.playlist_items).filter((item) => twins.missing.includes(item.id) && !recentGuideMatch(item));

async function saveGuideMatch(playlist, item, guide) {
  const result = await api(`/api/v1/admin/playlists/${playlist.id}/items/${item.id}`, { method: "PATCH", body: JSON.stringify({ guide }) });
  item.metadata = result.item.metadata;
}

async function loadGuideTwins(playlistId) {
  const playlist = state.playlists.find((entry) => entry.id === playlistId);
  if (!playlist || typeof DecompressionStream === "undefined") return;
  closeGuideTwins();
  const run = twins.run;
  twins.playlistId = playlistId;
  try {
    await readGuideCoverage(playlist);
    if (run !== twins.run) return;
    twins.missing = (playlist.playlist_items || []).filter((item) => isGuideMissing(playlist, item)).map((item) => item.id);
    const open = openTwins(playlist);
    twins.state = open.length ? "looking" : "ready";
    renderGuideTwins();
    if (!open.length) return;

    const urls = [...new Set([GLZ_MASTER_EPG_URL, ...(epgState.sourceUrl || DEFAULT_SMART_EPG_URLS).split(/\s+/)])].filter((url) => /^https:/i.test(url) && !url.includes("/api/v1/guides/"));
    const read = async (url) => {
      try { return await readTwinSource(url); }
      catch { twins.failed.push(new URL(url).hostname); return []; }
    };
    const master = await read(GLZ_MASTER_EPG_URL);
    // The same sources as isInMasterEpg in the Worker: the master guide has all of these already.
    const rest = urls.filter((url) => url !== GLZ_MASTER_EPG_URL && !(master.length && /cablerebel\.com|epg_ripper_(?:us2|us_sports1|us_locals1)\./i.test(url)));
    const lists = await Promise.all(rest.map(read));
    if (run !== twins.run) return;
    twins.guide = [...new Map([...lists.flat(), ...master].map((channel) => [channel.id, channel])).values()];
    const found = findTwins(open, twins.guide);
    twins.found = new Map([...found].map(([item, { options }]) => [item.id, options]));
    for (const [item, { clear }] of found) {
      if (clear) await saveGuideMatch(playlist, item, { tvgId: clear.id, by: "hub" });
      if (run !== twins.run) return;
    }
    twins.state = "ready";
  } catch (error) {
    if (run !== twins.run) return;
    twins.state = "failed";
    console.error("gemelo", error);
  }
  renderGuideTwins();
  renderEpgTimeline();
}

/** The same channel in the lineups where it has no guide either. Only used with the box checked. */
async function guideTwinsElsewhere(playlist, item) {
  const others = state.playlists.filter((entry) => entry.id !== playlist.id);
  await Promise.all(others.map((entry) => readGuideCoverage(entry).catch(() => {})));
  return others.flatMap((entry) => (entry.playlist_items || [])
    .filter((other) => channelKey(other.title) === channelKey(item.title) && !other.metadata?.market_code && isGuideMissing(entry, other))
    .map((other) => ({ playlist: entry, item: other })));
}

/** Saves a choice here and, only with the box checked, where the same channel has no guide in the other lineups. */
async function saveGuideChoice(playlist, item, guideFor) {
  const elsewhere = twins.everywhere && twins.playlistId === playlist.id ? await guideTwinsElsewhere(playlist, item) : [];
  await saveGuideMatch(playlist, item, guideFor(item));
  const failed = [];
  for (const other of elsewhere) {
    try { await saveGuideMatch(other.playlist, other.item, guideFor(other.item)); }
    catch { failed.push(other.playlist.title); }
  }
  renderGuideTwins();
  renderEpgTimeline();
  if (failed.length) throw new Error(`Saved here, but not in ${failed.join(", ")}. Try again there.`);
  return elsewhere.length ? ` Also in ${elsewhere.map((other) => other.playlist.title).join(", ")}.` : "";
}

const declinedWith = (item, ids) => [...(item.metadata?.guide_declined || []), ...ids];

async function pickGuide(playlist, item, tvgId) {
  const also = await saveGuideChoice(playlist, item, () => ({ tvgId, by: "person" }));
  showToast(`${item.title} is matched. Its listings come in a few minutes.${also}`, "success", 5000);
}

function renderGuideTwins() {
  const box = $("#guideTwins");
  const playlist = state.playlists.find((entry) => entry.id === twins.playlistId);
  const done = (playlist?.playlist_items || []).filter((item) => recentGuideMatch(item));
  const open = openTwins(playlist);
  box.classList.toggle("hidden", !playlist || !twins.state || (!done.length && !open.length));
  if (box.classList.contains("hidden")) { box.innerHTML = ""; return; }

  const byId = new Map(twins.guide.map((channel) => [channel.id.toLowerCase(), channel]));
  const onNow = (channel) => channel?.now ? `On now: ${escapeHtml(channel.now)}` : channel ? "Nothing listed right now" : "";
  const row = (item, middle, buttons, note = "") => `<div class="twin-row" data-item-id="${item.id}">
      <div><strong>${escapeHtml(item.title)}</strong>${note ? `<small>${note}</small>` : ""}</div><div class="twin-options">${middle}</div><div class="twin-actions">${buttons}</div></div>`;
  const section = (title, note, rows) => rows.length ? `<div class="twin-box"><div class="twin-head"><strong>${title}</strong><span>${note}</span></div>${rows.join("")}</div>` : "";
  const doneRow = (item) => {
    const channel = byId.get(item.metadata.tvg_id.toLowerCase());
    const waiting = twins.missing.includes(item.id) ? "Its listings come in a few minutes" : "";
    return row(item, `<div><strong>${escapeHtml(channel?.names[0] || item.metadata.tvg_id)}</strong><small>${[onNow(channel), waiting].filter(Boolean).join(". ")}</small></div>`,
      '<button type="button" class="secondary small-btn" data-twin="undo">Undo</button>');
  };
  const optionsOf = (item) => twins.found.get(item.id) || [];
  const ask = open.filter((item) => optionsOf(item).length);
  const none = open.filter((item) => !optionsOf(item).length);
  const count = (n) => n === 1 ? "One is close" : n === 2 ? "Two are close" : "Three are close";

  let html = section("Matched by itself", "Same channel, different ID", done.filter((item) => item.metadata.guide_match.by === "hub").map(doneRow))
    + section("You picked", "", done.filter((item) => item.metadata.guide_match.by !== "hub").map(doneRow));
  if (twins.state === "looking") {
    html += `<p class="twin-note">${open.length === 1 ? "1 channel has" : `${open.length} channels have`} no guide. Looking for a match…</p>`;
  } else if (twins.state === "failed") {
    html += '<p class="twin-note">Couldn’t look for matches. <button type="button" class="secondary small-btn" data-twin="retry">Try again</button></p>';
  } else {
    if (open.length && state.playlists.length > 1) {
      html += `<label class="twin-box twin-everywhere"><input type="checkbox" id="twinEverywhere"${twins.everywhere ? " checked" : ""}><span>Use what I pick in my other lineups too<small>Only where the channel has no guide. Off every time.</small></span></label>`;
    }
    html += section("Which one is it?", "Compare with what’s on the channel now", ask.map((item) => row(item,
      optionsOf(item).map((option) => `<label class="twin-option"><input type="radio" name="twin-${item.id}" value="${escapeHtml(option.id)}"><span><strong>${escapeHtml(option.names[0] || option.id)}</strong><small>${onNow(option)}</small></span></label>`).join(""),
      '<button type="button" class="primary small-btn" data-twin="use" disabled>Use this one</button><button type="button" class="secondary small-btn" data-twin="none">None of these</button>',
      count(optionsOf(item).length))))
      + section("Nothing close", "No similar name in this lineup’s sources", none.map((item) => row(item, "", '<button type="button" class="secondary small-btn" data-twin="search">Search</button>')));
    if (twins.failed.length) html += `<p class="twin-note">Couldn’t read ${escapeHtml([...new Set(twins.failed)].join(", "))}.</p>`;
  }
  box.innerHTML = html;
}

$("#guideTwins").addEventListener("change", (event) => {
  if (event.target.id === "twinEverywhere") twins.everywhere = event.target.checked;
  else if (event.target.type === "radio") event.target.closest(".twin-row").querySelector('[data-twin="use"]').disabled = false;
});
$("#guideTwins").addEventListener("click", async (event) => {
  const button = event.target.closest("[data-twin]");
  if (!button) return;
  const action = button.dataset.twin;
  if (action === "retry") return loadGuideTwins(epgState.playlistId);
  const playlist = state.playlists.find((entry) => entry.id === twins.playlistId);
  const line = button.closest(".twin-row");
  const item = playlist?.playlist_items.find((entry) => entry.id === line.dataset.itemId);
  if (!item) return;
  if (action === "search") return openEpgAssignDialog(item.id);
  button.disabled = true;
  try {
    if (action === "use") {
      await pickGuide(playlist, item, line.querySelector("input:checked").value);
    } else if (action === "none") {
      const ids = twins.found.get(item.id).map((option) => option.id);
      const also = await saveGuideChoice(playlist, item, (target) => ({ declined: declinedWith(target, ids) }));
      twins.found.set(item.id, []);
      renderGuideTwins();
      if (also) showToast(`Saved.${also}`, "success");
    } else if (action === "undo") {
      const { from, to } = item.metadata.guide_match;
      await saveGuideMatch(playlist, item, { tvgId: from, by: null, declined: declinedWith(item, [to]) });
      loadGuideTwins(playlist.id);
      renderEpgTimeline();
    }
  } catch (error) {
    button.disabled = false;
    showToast(error.message, "error");
  }
});

function openEpgAssignDialog(itemId) {
  const playlist = state.playlists.find((p) => p.id === epgState.playlistId);
  const item = playlist?.playlist_items?.find((entry) => entry.id === itemId);
  if (!item || !epgState.doc) return;
  const published = [...epgState.doc.querySelectorAll("channel")].map((node) => ({
    id: node.getAttribute("id") || "",
    names: [...node.querySelectorAll("display-name")].map((d) => (d.textContent || "").trim()).filter(Boolean)
  }));
  // Every channel of the sources, not only the ones this lineup already uses.
  const everyChannel = twins.playlistId === epgState.playlistId ? twins.guide : [];
  const guideChannels = [...new Map([...published, ...everyChannel].map((channel) => [channel.id, channel])).values()].map(({ id, names, now }) => {
    const label = `${names.length ? `${names[0]} (${id})` : id}${now ? `, on now: ${now}` : ""}`;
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
    const list = (needle ? guideChannels.filter((c) => c.search.includes(needle)) : guideChannels).slice(0, 300);
    selectEl.innerHTML = list.length
      ? list.map((c) => `<option value="${escapeHtml(c.id)}">${escapeHtml(c.label)}</option>`).join("")
      : `<option disabled value="">No guide channel with that name</option>`;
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
    const number = item?.metadata?.tvg_chno || (item?.position || "—");
    const icon = item?.metadata?.tvg_logo || channel?.querySelector("icon")?.getAttribute("src");
    const canAssign = Boolean(item && !hasGuide);
    return `<div class="epg-channel-line${hasGuide ? "" : " is-unmatched"}">
      <button class="epg-channel-label" data-channel-id="${escapeHtml(channel && hasGuide ? id : "")}" data-assign-item-id="${escapeHtml(canAssign ? item.id : "")}" ${channel || canAssign ? "" : "disabled"}>${icon ? `<img src="${escapeHtml(icon)}" alt="">` : "<span>▣</span>"}<span><strong>CH ${escapeHtml(number)} · ${escapeHtml(name)}</strong><small>${hasGuide ? escapeHtml(id) : `${id ? `${escapeHtml(id)} · ` : ""}No listings. Match it`}</small></span></button>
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
  $("#epgTimeline").innerHTML = channels.length ? `<div class="epg-grid" style="--epg-day-width:${dayHours * 100}px">${nowLine}<div class="epg-hours"><div class="epg-corner">${playlist ? "Channel" : "CHANNEL"}</div><div class="epg-hour-scale">${hours}</div></div>${rows}</div>` : `<div class="epg-empty">${filterMode === "unmatched" && !query ? "Every channel has listings." : "No channels match this filter."}</div>`;
  $$(".epg-channel-label:not([disabled])").forEach((button) => button.addEventListener("click", () => {
    if (button.dataset.assignItemId) openEpgAssignDialog(button.dataset.assignItemId);
    else if (button.dataset.channelId) openEpgChannelEditor(button.dataset.channelId);
  }));
  $$(".epg-programme").forEach((button) => button.addEventListener("click", () => openEpgProgrammeEditor(Number(button.dataset.programmeIndex))));
}

function markEpgDirty() {
  epgState.dirty = true;
  epgNotice("You have changes that aren’t published yet.");
  renderEpgTimeline();
}

function openEpgChannelEditor(channelId = "") {
  const channel = channelId ? [...epgState.doc.querySelectorAll("channel")].find((node) => node.getAttribute("id") === channelId) : null;
  $("#epgOriginalChannelId").value = channelId;
  $("#epgChannelId").value = channelId;
  $("#epgChannelName").value = channel?.querySelector("display-name")?.textContent || "";
  $("#epgChannelIcon").value = channel?.querySelector("icon")?.getAttribute("src") || "";
  $("#epgChannelDialogTitle").textContent = channel ? "Edit guide channel" : "Add guide channel";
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
  if (!channels.length) { toast("Add a channel first."); return; }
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
  loadManagedEpg(event.target.value);
});
$("#epgScheduleDate")?.addEventListener("change", renderEpgTimeline);
$("#epgChannelFilter")?.addEventListener("input", renderEpgTimeline);
$("#epgOpenButton")?.addEventListener("click", () => {
  $$("#studioEpgPanel details.menu[open]").forEach((m) => m.removeAttribute("open"));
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
    if (!guide.querySelector("programme")) throw new Error("No programmes found in that file. The published guide is unchanged.");
    epgState.sourceUrl = "";
    setEpgDocument(guide, `Loaded ${file.name}. Publish it to use it.`);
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

/** A guide source as text, unzipped while it arrives. */
async function openGuideStream(epgUrl) {
  const response = await signedFetch(`/api/v1/admin/epg/proxy?url=${encodeURIComponent(epgUrl)}`);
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
  return plainBytes.pipeThrough(new TextDecoderStream("utf-8")).getReader();
}

async function clientStreamFilterSingleEpgUrl(epgUrl, index, completedItemIds, nowMs) {
  const textReader = await openGuideStream(epgUrl);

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

  // Per channel: what is on when, by start and title, to drop repeats and spot stacked schedules.
  const spansByEntry = new Map();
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
      let spans = spansByEntry.get(entry);
      if (!spans) { spans = new Map(); spansByEntry.set(entry, spans); }
      if (startMs > 0) {
        const key = `${startMs}|${/<title[^>]*>([^<]*)/.exec(trimmed)?.[1] ?? ""}`;
        if (spans.has(key)) continue;
        spans.set(key, { start: startMs, stop: stopMs });
      }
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
      if (isStackedSchedule([...(spansByEntry.get(cand)?.values() ?? [])])) cand.programmes = [];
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
    if (l.includes("cablerebel.com")) return 6; // Many of its channels are hours off.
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
  if (!urls.length) return epgNotice("Enter at least one guide link.", true);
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
        `Matched ${filtered.matchedItemCount}/${filtered.totalItems} channels${rewriteNote} · ${filtered.programmeCount} programmes from ${hosts}${failedNote} · review and click Publish EPG.`
      );
      return;
    }

    epgNotice(urls.length > 1 ? `Reading ${urls.length} guide sources…` : "Fetching and validating guide…");
    const query = new URLSearchParams({ url: normalizedMulti });
    if (playlistId) query.set("playlistId", playlistId);
    const response = await signedFetch(`/api/v1/admin/epg/fetch?${query.toString()}`);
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
    setEpgDocument(guide, `Merged ${urls.length} sources (${hosts})${failed ? ` · Sources skipped: ${failed}` : ""}. Publish it to use it.`);
  } catch (error) {
    if (guideRead === managedEpgRead) epgNotice(error.message, true);
  } finally {
    if (btn) { btn.disabled = false; btn.textContent = prevLabel; }
  }
});
$("#epgPublish")?.addEventListener("click", async () => {
  if (!epgState.playlistId || !epgState.doc) return epgNotice("Choose a lineup with a guide first.", true);
  const { playlistId, sourceUrl } = epgState;
  const guideRead = managedEpgRead;
  $("#epgPublish").disabled = true;
  try {
    const serialized = serializeEpg();
    if (!serialized.includes("<programme")) {
      throw new Error("This guide has nothing current. Update the listings first.");
    }
    const shouldIncludeXml = !epgState.sourceUrl || epgState.dirty || serialized.length <= 25_000_000;
    const payload = {
      name: `${state.playlists.find((p) => p.id === playlistId)?.title || "GLZ TV"} Guide`,
      sourceUrl: sourceUrl || null,
      ...(shouldIncludeXml ? { xml: serialized } : {})
    };
    const result = await api(`/api/v1/admin/playlists/${playlistId}/guide`, { method: "PUT", body: JSON.stringify(payload) });
    const pushed = await api(`/api/v1/admin/playlists/${playlistId}/push`, { method: "POST" });
    if (guideRead !== managedEpgRead) return;
    epgState.dirty = false;
    if (result.autoMatchedTvgIds > 0 && typeof loadPlaylists === "function") {
      await loadPlaylists().catch(() => {});
      renderEpgTimeline();
    }
    if (guideRead !== managedEpgRead) return;
    epgNotice(`${result.guide.channel_count} channels · ${result.guide.programme_count} programmes published and pushed to ${pushed.pushedDevices} TV${pushed.pushedDevices === 1 ? "" : "s"}.${sourceUrl ? " Automatic 6h source refresh is active." : ""}`);
    toast("Guide published.");
  } catch (error) {
    if (guideRead === managedEpgRead) epgNotice(error.message, true);
    else showToast(error.message, "error");
  } finally {
    if (guideRead === managedEpgRead) $("#epgPublish").disabled = false;
  }
});
const closeEpgMenus = () => $$("#studioEpgPanel details.menu[open]").forEach((m) => m.removeAttribute("open"));
$("#epgSyncMasterBtn")?.addEventListener("click", async () => {
  const playlistId = $("#epgPlaylistSelect")?.value || epgState.playlistId;
  if (!playlistId) return epgNotice("Choose a lineup first.", true);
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
  epgNotice("Standard sources are back. Load them to see the result.");
});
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
    $("#epgAssignError").textContent = "Pick a channel from the guide.";
    return;
  }
  const saveBtn = $("#epgAssignSave");
  if (saveBtn) saveBtn.disabled = true;
  $("#epgAssignError").textContent = "";
  try {
    await pickGuide(playlist, item, tvgId);
    $("#epgAssignDialog").close();
  } catch (error) {
    $("#epgAssignError").textContent = error.message || "Could not save.";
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

  if ($("#eventsEmpty")) $("#eventsEmpty").classList.toggle("hidden", state.events.length > 0);
  if (!filtered.length && state.events.length > 0) {
    const emptyMsg = eventSearchQuery
      ? `No events match.`
      : `No ${escapeHtml(activeSportFilter === "CUSTOM" ? "events of your own" : `${activeSportFilter} events`)} right now.`;
    setHtml(container, `<p class="list-empty">${emptyMsg}</p>`);
    return;
  }

  const html = filtered.map((event) => {
    const start = new Date(event.start_time);
    const end = new Date(event.end_time);
    const over = event.status === "expired" || Date.now() > end.getTime() + event.post_buffer_hours * 3600_000;
    const hasBackup = typeof event.backup_stream_url === "string" && /^https?:\/\//i.test(event.backup_stream_url.trim());
    const down = event.is_online === false || String(event.is_online) === "false";
    const onBackup = down && hasBackup && !String(event.health_status || "").toLowerCase().includes("primary + backup");
    const status = event.status === "disabled" ? ["off", "Off"]
      : over ? ["off", "Over"]
      : onBackup ? ["wait", "On the backup stream"]
      : down ? ["bad", "Stream is down"]
      : isEventActive(event) ? ["ok", "On TVs now"]
      : ["off", "Later"];
    const day = start.toDateString() === new Date().toDateString() ? "Today" : start.toLocaleDateString([], { weekday: "short", month: "short", day: "numeric" });
    const time = (date) => date.toLocaleTimeString([], { hour: "numeric", minute: "2-digit" });
    const attrs = `data-id="${event.id}"`;
    return listRow({
      cls: "edit-event-btn", attrs, lead: `<span class="row-number">${escapeHtml(event.channel_number || "–")}</span>`,
      title: escapeHtml(event.title), sub: escapeHtml([event.sport_league, `${day} ${time(start)} to ${time(end)}`].filter(Boolean).join(", ")),
      cells: `<span class="event-status tone-${status[0]}">${status[1]}</span>`,
      menu: `<button type="button" class="check-event-health-btn" ${attrs}>Check its stream</button>
        <button type="button" class="extend-event-btn" ${attrs}>Keep one hour longer</button>
        <button type="button" class="danger delete-event-btn" ${attrs}>Delete</button>`
    });
  }).join("");
  if (!setHtml(container, html)) return;

  $$(".check-event-health-btn").forEach((btn) => btn.addEventListener("click", () => checkSingleEventHealth(btn.dataset.id, btn)));
  $$(".edit-event-btn").forEach((btn) => btn.addEventListener("click", () => openEventDialog(btn.dataset.id)));
  $$(".delete-event-btn").forEach((btn) => btn.addEventListener("click", () => deleteEventChannel(btn.dataset.id)));
  $$(".extend-event-btn").forEach((btn) => btn.addEventListener("click", () => extendEventWindow(btn.dataset.id)));
}

async function openBrowseProviderDialog() {
  const dialog = $("#browseProviderDialog");
  if (!dialog) return;
  $("#providerStreamsList").innerHTML = `<div style="text-align:center; padding:30px; color:var(--text-muted);">Loading games…</div>`;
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
      ? `<button type="button" class="secondary small-btn" disabled>Added</button>`
      : `<button type="button" class="primary small-btn inject-single-btn" data-idx="${idx}">Add</button>`;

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
        const s = getSettings();
        await api("/api/v1/admin/event-channels/inject-single", {
          method: "POST",
          body: JSON.stringify({
            stream,
            preBufferHours: Number(s.providerPreBuffer ?? DEFAULT_SETTINGS.providerPreBuffer),
            postBufferHours: Number(s.providerPostBuffer ?? DEFAULT_SETTINGS.providerPostBuffer)
          })
        });
        showToast(`Added "${stream.title}" into live channels!`, "success");
        stream.alreadyInjected = true;
        renderProviderStreams();
        await loadEventChannels();
      } catch (err) {
        showToast(`Could not add it: ${err.message}`, "error");
        btn.disabled = false;
        btn.textContent = "Add";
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
    showToast("They are all added already.", "info");
    return;
  }

  try {
  } catch (error) {
    showToast(error.message, "error");
    return;
  }
  const btn = $("#injectAllVisibleBtn");
  if (btn) btn.disabled = true;
  showToast(`Adding ${toInject.length} games…`, "info");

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

  showToast(`Added ${successCount} games.`, "success");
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
  showToast("Getting events…", "info");
  try {
    const res = await api("/api/v1/admin/event-channels/ingest", {
      method: "POST",
      body: JSON.stringify({ url: feedUrl, preBufferHours, postBufferHours })
    });
    showToast(`Successfully ingested ${res.ingestedCount} live event channels from provider!`, "success");
    await loadEventChannels();
  } catch (err) {
    showToast(`Could not get events: ${err.message}`, "error");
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
    const res = await api(`/api/v1/admin/event-channels/check-health?timeoutMs=${timeoutMs}`, {
      method: "POST",
      body: JSON.stringify({ eventId, timeoutMs })
    });
    if (res.failoverCount > 0) {
      showToast("The main stream is down. TVs use the backup.", "warning");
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

  $("#eventDialogTitle").textContent = event ? "Edit event" : "Add event";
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
  if (!confirm("Delete this event?")) return;
  try {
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
  chooseWallpaper(`${window.location.origin}/assets/glztv-ambient-wallpaper.mp4`, "GlzTV video chosen. Save to use it.");
});

const WALLPAPER_MAX_MB = 95;
/** Phone pictures are far larger than a TV shows, and some are in formats a TV can't read: always a JPG of TV size. */
async function wallpaperPicture(file) {
  const picture = await createImageBitmap(file).catch(() => null);
  if (!picture) throw new Error("This picture can’t be read. Try a JPG or PNG.");
  const scale = Math.min(1, 1920 / picture.width);
  const canvas = document.createElement("canvas");
  canvas.width = Math.round(picture.width * scale);
  canvas.height = Math.round(picture.height * scale);
  canvas.getContext("2d").drawImage(picture, 0, 0, canvas.width, canvas.height);
  return new Promise((resolve) => canvas.toBlob(resolve, "image/jpeg", 0.88));
}
/** Not `api`: only this tells how far an upload is. */
async function sendWallpaper(blob, onProgress) {
  const token = await session.token();
  return new Promise((resolve, reject) => {
    const request = new XMLHttpRequest();
    request.open("POST", "/api/v1/admin/wallpaper");
    request.setRequestHeader("content-type", blob.type);
    request.setRequestHeader("authorization", `Bearer ${token}`);
    request.responseType = "json";
    request.upload.onprogress = (event) => { if (event.lengthComputable) onProgress(Math.round((event.loaded / event.total) * 100)); };
    request.onload = () => request.status < 300 && request.response?.url ? resolve(request.response.url)
      : reject(new Error(request.response?.error || `The upload failed (${request.status}).`));
    request.onerror = () => reject(new Error("The upload was interrupted. Try again."));
    request.send(blob);
  });
}
function chooseWallpaper(url, note) {
  $("#heroImageUrl").value = url;
  $("#heroImageUrl").dispatchEvent(new Event("input", { bubbles: true }));
  $("#wallpaperNote").textContent = note;
}
$("#wallpaperUploadBtn").addEventListener("click", () => $("#wallpaperFile").click());
$("#wallpaperRemoveBtn").addEventListener("click", () => chooseWallpaper("", "Removed. Save to go back to the drawn sea."));
// Picking a file is not a change yet: the upload may fail.
for (const type of ["input", "change"]) $("#wallpaperFile").addEventListener(type, (event) => event.stopPropagation());
$("#wallpaperFile").addEventListener("change", async (event) => {
  const file = event.target.files[0];
  event.target.value = "";
  if (!file) return;
  const siteId = state.selectedSiteId;
  const button = $("#wallpaperUploadBtn");
  const note = $("#wallpaperNote");
  button.disabled = true;
  $("#experienceSite").disabled = true; // The link belongs to the location it was picked for.
  try {
    const isVideo = file.type.startsWith("video/");
    if (isVideo && !["video/mp4", "video/webm"].includes(file.type)) throw new Error("TVs play MP4 or WebM videos. Save this one as MP4 first.");
    if (!isVideo && !file.type.startsWith("image/")) throw new Error("Choose a picture or a video.");
    if (isVideo && file.size > WALLPAPER_MAX_MB * 1048576) throw new Error(`This video is ${Math.round(file.size / 1048576)} MB. The most is ${WALLPAPER_MAX_MB} MB: use a shorter one.`);
    note.textContent = "Uploading…";
    const url = await sendWallpaper(isVideo ? file : await wallpaperPicture(file), (percent) => { note.textContent = percent < 100 ? `Uploading… ${percent}%` : "Finishing…"; });
    if (siteId !== state.selectedSiteId) return;
    chooseWallpaper(url, isVideo && file.size > 30 * 1048576 ? "Uploaded. It’s a large video, so older boxes may stutter. Save to use it." : "Uploaded. Save to use it.");
  } catch (error) { note.textContent = ""; showToast(error.message, "error"); }
  finally { button.disabled = false; $("#experienceSite").disabled = false; }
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
  if (!seen) return { key: "never", order: 3 };
  const age = Date.now() - seen;
  if (age < WEB_PRESENCE_ONLINE_MS) return { key: "online", order: 0 };
  if (age < WEB_PRESENCE_IDLE_MS) return { key: "idle", order: 1 };
  return { key: "inactive", order: 2 };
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
  chSel.innerHTML = `<option value="__none__">None, GlzTV video</option><option value="">Last watched</option>` +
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
    siteSel.innerHTML = `<option value="">No location</option>` +
      (state.sites || []).map((s) => `<option value="${escapeHtml(s.id)}">${escapeHtml(s.name || s.guest_name || s.id)}</option>`).join("");
  }
  if (plSel) {
    plSel.innerHTML = `<option value="">No lineup</option>` +
      (state.playlists || []).map((p) => `<option value="${escapeHtml(p.id)}">${escapeHtml(p.title || p.id)}</option>`).join("");
  }
  populateWebViewerPreviewChannels(viewer?.playlist_id || "", viewer?.home_preview_channel_id || "");
}

function openWebViewerModal(viewer = null) {
  populateWebViewerSelects(viewer);
  $("#webViewerModalTitle").textContent = viewer ? viewer.display_name : "Add viewer";
  $("#wvId").value = viewer?.id || "";
  $("#wvDisplayName").value = viewer?.display_name || "";
  $("#wvUsername").value = viewer?.username || "";
  $("#wvPin").value = "";
  $("#wvPin").required = !viewer;
  $("#wvPin").placeholder = viewer ? "Unchanged" : "4 or more";
  $("#wvSiteId").value = viewer?.site_id || "";
  $("#wvPlaylistId").value = viewer?.playlist_id || "";
  populateWebViewerPreviewChannels(viewer?.playlist_id || "", viewer?.home_preview_channel_id || "");
  $("#wvWeatherLocation").value = viewer?.weather_location || "";
  $("#wvLanguage").value = viewer?.app_language || "en";
  $("#wvDefaultTicker").checked = viewer?.default_ticker_enabled !== false;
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
  $("#wvShowSports").checked = vs.showSports !== false;
  $("#wvShowTime").checked = vs.showTime !== false;
  $("#wvShowLocation").checked = vs.showLocation !== false;
  $("#wvShowWeather").checked = vs.showWeather !== false;
  $("#wvShowTraffic").checked = vs.showTraffic !== false;
  $("#wvShowFlights").checked = vs.showFlights !== false;
  $("#wvShowNews").checked = vs.showNews !== false;
  $("#wvFormError").textContent = "";

  const presence = viewer && webViewerPresence(viewer);
  setHtml($("#wvPresence"), viewer ? `<span><span class="dot dot-${PRESENCE_TONES[presence.key] || "off"}"></span>${escapeHtml(viewerActivity(viewer, presence))}</span>` : "Signs in at tv.glztech.com");
  $("#wvMagicLinkBox").classList.toggle("hidden", !viewer?.invite_token);
  $("#wvShareMagicBtn").classList.toggle("hidden", !navigator.share);
  $("#webViewerModal .menu").classList.toggle("hidden", !viewer);
  $("#wvSaveBar span").textContent = viewer ? "Unsaved changes" : "";
  $("#wvSaveBar [data-discard]").classList.toggle("hidden", !viewer);
  $("#wvSaveBar [type=submit]").textContent = viewer ? "Save" : "Add viewer";

  openSheet("web-viewer");
  if (!viewer) $("#wvSaveBar").classList.remove("hidden");
}

const PRESENCE_TONES = { online: "ok", idle: "wait" };
const viewerActivity = (viewer, presence) => presence.key === "online" ? viewer.current_activity || "Browsing"
  : presence.key === "never" ? "Never signed in" : `Last seen ${formatRelativeTime(viewer.last_seen_at)}`;
const signInLink = (viewer) => `https://tv.glztech.com/#login=${encodeURIComponent(viewer?.invite_token || "")}`;
const openViewer = () => state.webViewers.find((viewer) => viewer.id === $("#wvId").value);

async function copySignInLink(viewer) {
  try {
    await navigator.clipboard.writeText(signInLink(viewer));
    showToast("Sign-in link copied.", "success");
  } catch {
    prompt("Copy the sign-in link:", signInLink(viewer));
  }
}
async function signOutViewer(id) {
  try {
    await api(`/api/v1/admin/web-viewers/${id}/revoke`, { method: "POST" });
    showToast("Signed out everywhere.", "info");
  } catch (err) {
    showToast(err.message, "error");
  }
}
async function deleteViewer(id) {
  const viewer = state.webViewers.find((item) => item.id === id);
  if (!viewer || !confirm(`Delete ${viewer.display_name}? They are signed out everywhere.`)) return;
  try {
    await api(`/api/v1/admin/web-viewers/${id}`, { method: "DELETE" });
    SHEETS["web-viewer"].close();
    await loadWebViewers();
    showToast("Viewer deleted.", "info");
  } catch (err) {
    showToast(err.message, "error");
  }
}

function renderWebViewers() {
  const list = $("#webViewersList");
  const empty = $("#webViewersEmpty");
  if (!list || !empty) return;
  if (!state.webViewers.length) {
    setHtml(list, "");
    empty.classList.remove("hidden");
    return;
  }
  empty.classList.add("hidden");
  const siteName = (id) => (state.sites || []).find((s) => s.id === id)?.name || "Default";
  const playlistName = (id) => (state.playlists || []).find((p) => p.id === id)?.title || "No lineup";
  const viewers = state.webViewers.filter((viewer) => matchesCatalog(
    "web-viewers", viewer.display_name, viewer.username, siteName(viewer.site_id), playlistName(viewer.playlist_id), viewer.status
  ));
  if (!viewers.length) {
    setHtml(list, '<p class="list-empty">No viewers match.</p>');
    return;
  }
  const sorted = [...viewers].sort((a, b) => {
    const pa = webViewerPresence(a), pb = webViewerPresence(b);
    if (pa.order !== pb.order) return pa.order - pb.order;
    return new Date(b.last_seen_at || 0).getTime() - new Date(a.last_seen_at || 0).getTime();
  });
  const html = sorted.map((v) => {
    const presence = webViewerPresence(v);
    const doing = viewerActivity(v, presence);
    const blocked = v.status && v.status !== "active";
    const attrs = `data-id="${escapeHtml(v.id)}"`;
    return listRow({
      cls: "wv-edit", attrs, lead: `<span class="dot dot-${PRESENCE_TONES[presence.key] || "off"}"></span>`,
      title: escapeHtml(v.display_name), sub: escapeHtml(blocked ? `${v.status === "paused" ? "Paused" : "Blocked"}. ${doing}` : doing), tone: blocked ? "bad" : "",
      cells: `<span class="viewer-lineup">${escapeHtml([playlistName(v.playlist_id), siteName(v.site_id)].filter(Boolean).join(", "))}</span>`,
      menu: `<button type="button" class="wv-copy-link" ${attrs}>Copy sign-in link</button>
        <button type="button" class="wv-revoke" ${attrs}>Sign out everywhere</button>
        <button type="button" class="danger wv-delete" ${attrs}>Delete</button>`
    });
  }).join("");
  if (!setHtml(list, html)) return;

  const byId = (id) => state.webViewers.find((viewer) => viewer.id === id);
  const onClick = (selector, action) => list.querySelectorAll(selector).forEach((btn) => btn.addEventListener("click", () => action(btn.dataset.id)));
  onClick(".wv-edit", (id) => byId(id) && openWebViewerModal(byId(id)));
  onClick(".wv-copy-link", (id) => copySignInLink(byId(id)));
  onClick(".wv-revoke", signOutViewer);
  onClick(".wv-delete", deleteViewer);
}

$("#addWebViewerButton")?.addEventListener("click", () => openWebViewerModal(null));
$("#wvPlaylistId")?.addEventListener("change", (e) => {
  populateWebViewerPreviewChannels(e.target.value || "", "");
});
$("#wvGenPinBtn")?.addEventListener("click", () => {
  $("#wvPin").value = String(100000 + crypto.getRandomValues(new Uint32Array(1))[0] % 900000);
  setUnsaved("web-viewer", true);
});
$("#wvCopyMagicBtn").addEventListener("click", () => copySignInLink(openViewer()));
$("#wvShareMagicBtn").addEventListener("click", () => navigator.share({ title: "GLZ TV", url: signInLink(openViewer()) }).catch(() => {}));
$("#wvRevokeBtn").addEventListener("click", () => signOutViewer($("#wvId").value));
$("#wvDeleteBtn").addEventListener("click", () => deleteViewer($("#wvId").value));
$("#wvRotateMagicBtn").addEventListener("click", async () => {
  const id = $("#wvId").value;
  if (!id || !confirm("Make a new sign-in link? The old one stops working.")) return;
  try {
    await api(`/api/v1/admin/web-viewers/${id}`, { method: "PATCH", body: JSON.stringify({ rotateInvite: true }) });
    await loadWebViewers();
    showToast("New sign-in link made. Copy or share it.", "success");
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
    defaultTickerEnabled: $("#wvDefaultTicker").checked,
    viewerSettings: {
      forceSettings: $("#wvForceSettings").checked,
      tickerEnabled: $("#wvDefaultTicker").checked,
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
      SHEETS["web-viewer"].close();
      await loadWebViewers();
      showToast("Saved.", "success");
    } else {
      const { viewer } = await api("/api/v1/admin/web-viewers", { method: "POST", body: JSON.stringify(payload) });
      setUnsaved("web-viewer", false);
      await loadWebViewers();
      openWebViewerModal(state.webViewers.find((item) => item.id === viewer.id) || viewer); // Stays open: the link to send is right there.
      showToast("Viewer added. Now copy or share the sign-in link.", "success");
    }
  } catch (err) {
    $("#wvFormError").textContent = err.message || "Failed to save viewer.";
  }
});
