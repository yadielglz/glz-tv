import { channelNumberKey, channelNumberOf, comparePlaylistItemsByChannelNumber, planBulkNumbering } from "/channel-numbering.js";

const $ = (id) => document.getElementById(id);
const on = (id, event, callback) => $(id).addEventListener(event, callback);
const escape = (value) => String(value ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]);
const groupOf = (item) => item.metadata.group || "Ungrouped";
const numberOf = (item) => channelNumberOf(item.metadata);
const storageKey = "glz-lineup-sandbox-v1";
const hour = 3_600_000;
const devices = [
  { id: "lobby", name: "Lobby Display", platform: "Android TV", assignment: "Direct assignment", reports: true },
  { id: "studio", name: "Studio Roku", platform: "Roku", assignment: "Pilot Screens group", reports: false }
];
const groups = [
  ["Entertainment", 1200, ["Avenue", "Studio One", "Encore", "Spotlight", "Culture", "Mosaic", "Central", "Metro", "Story", "Daylight", "Signature", "Stage", "Focus", "Vista", "Variety"]],
  ["Latino", 1250, ["Sol", "Horizonte", "Viva", "Ciudad", "Canal Uno", "Estrella", "Plaza", "Aurora", "Ritmo", "Mar", "Destino", "Escena", "Prisma", "Brisa", "Mundo"]],
  ["Sports", 1300, ["Arena", "Courtside", "Stadium", "Playbook", "Trackside", "Overtime", "Touchline", "Baseline", "Clubhouse", "Grandstand", "Scoreboard", "Paddock", "Matchday", "Fieldhouse", "Kickoff"]],
  ["Kids", 1350, ["Treehouse", "Discovery Lab", "Storybook", "Playtime", "Adventure Club", "Brightside", "Sketchpad", "Wonder", "Sandbox", "Little Planet", "Cloud Nine", "Campfire", "After School", "Daydream", "Trail Mix"]],
  ["News & Weather", 1370, ["City Desk", "World Desk", "Weather Center", "The Brief", "Front Page", "Market Watch", "The Forecast", "Local Report", "Capitol Desk", "Morning News", "Evening News", "Business Today", "The Wire", "Dispatch", "Headlines"]],
  ["Movies", 1400, ["Silver Screen", "Matinee", "Cinema House", "Reel Classics", "Thriller", "Action", "Indie Film", "Double Feature", "Premiere", "Festival", "Movie Night", "Short Cuts", "Art House", "Screen Two", "Family Film"]]
];

function sampleItems() {
  return groups.flatMap(([group, base, names], groupIndex) => names.map((title, index) => {
    const position = groupIndex * names.length + index + 1;
    return {
      id: String(position), title, position, media_url: "/sample.mp4",
      metadata: { group, tvg_chno: index < 13 ? String(base + index) : "", tvg_id: index === 14 ? "" : `sample-${position}` }
    };
  }));
}

function readSession() {
  try {
    const stored = JSON.parse(sessionStorage.getItem(storageKey));
    if (stored?.items?.length === 90) return stored;
  } catch { /* The sample remains available if storage is disabled. */ }
  return { dataset: "Sample copy", items: sampleItems(), revision: 0, numberingChanges: 0, published: null, push: null };
}

let state = readSession();
let draft = null;
let refreshing = false;
let sourceErrors = [];
let sourceMessage = "Refresh sample sources or open an XMLTV file to review a guide.";
let view;
let proposal;
let editingId;
const displayTime = (time) => new Date(time).toLocaleString([], { dateStyle: "medium", timeStyle: "short" });
const shortTime = (time) => new Date(time).toLocaleTimeString([], { hour: "numeric", minute: "2-digit" });

function save(next) {
  try {
    sessionStorage.setItem(storageKey, JSON.stringify(next));
    state = next;
    return true;
  } catch {
    notice("Browser storage is unavailable or full. The change was not saved.", true);
    return false;
  }
}

function notice(message = "", warning = false) {
  const node = $("notice");
  node.hidden = !message;
  node.textContent = message;
  node.classList.toggle("warning", warning);
}

function setView(moveFocus = false) {
  const next = location.hash === "#guide" ? "guide" : "lineup";
  if (view && next !== view) notice();
  view = next;
  $("lineupView").hidden = view !== "lineup";
  $("guideView").hidden = view !== "guide";
  const title = view === "guide" ? "Guide" : "Lineups";
  document.title = `${title} · GLZ Hub`;
  $("breadcrumb").textContent = title;
  $("pageTitle").textContent = title;
  $("pageDescription").textContent = view === "guide"
    ? "Review listings, publish the guide, and track device delivery."
    : "Edit channels and review numbering for the selected playlist.";
  $("primaryAction").innerHTML = view === "guide" ? "Publish guide <span aria-hidden='true'>→</span>" : "Preview numbering <span aria-hidden='true'>→</span>";
  document.querySelectorAll("[data-view]").forEach((link) => {
    if (link.dataset.view === view) link.setAttribute("aria-current", "page");
    else link.removeAttribute("aria-current");
  });
  render();
  if (moveFocus) $("pageTitle").focus();
}

function metric(label, value, detail) {
  return `<div class="metric"><span class="label">${escape(label)}</span><strong>${escape(value)}</strong><p>${escape(detail)}</p></div>`;
}

function render() {
  $("dataMode").textContent = state.dataset;
  $("scopeCount").textContent = `${state.items.length} channels`;
  $("primaryAction").disabled = view === "guide" && (!draft || refreshing);
  if (view === "guide") {
    renderGuide();
    renderDelivery();
  } else {
    const numbered = state.items.filter(numberOf).length;
    const mapped = state.items.filter((item) => item.metadata.tvg_id).length;
    $("lineupMetrics").innerHTML = metric("Channels", state.items.length, `${new Set(state.items.map(groupOf)).size} groups`)
      + metric("Numbered", numbered, `${state.items.length - numbered} without a number`)
      + metric("EPG IDs", mapped, `${state.items.length - mapped} without a mapping`);
    const selectedGroup = $("channelGroup").value;
    $("channelGroup").innerHTML = '<option value="">All groups</option>' + [...new Set(state.items.map(groupOf))].sort().map((group) => `<option>${escape(group)}</option>`).join("");
    if ([...$("channelGroup").options].some((option) => option.value === selectedGroup)) $("channelGroup").value = selectedGroup;
    renderChannels();
  }
}

function renderChannels() {
  const query = $("channelSearch").value.trim().toLowerCase();
  const group = $("channelGroup").value;
  const rows = state.items.filter((item) => (!group || group === groupOf(item)) &&
    [item.title, numberOf(item), groupOf(item), item.metadata.tvg_id].some((value) => String(value || "").toLowerCase().includes(query)))
    .sort(comparePlaylistItemsByChannelNumber);
  $("channelCount").textContent = `${rows.length} of ${state.items.length} channels`;
  $("channelRows").innerHTML = rows.map((item) =>
    `<tr><td class="number">${escape(numberOf(item) || "—")}</td>
      <th scope="row"><span class="channel-name">${escape(item.title)}</span><small class="mobile-group">${escape(groupOf(item))}</small></th>
      <td class="group-cell">${escape(groupOf(item))}</td>
      <td class="epg-cell">${escape(item.metadata.tvg_id || "Unmapped")}</td>
      <td><div class="row-actions"><button class="secondary small" data-test="${item.id}" aria-label="Test stream for ${escape(item.title)}">Test</button><button class="secondary small" data-edit="${item.id}" aria-label="Edit details and EPG mapping for ${escape(item.title)}">Details</button></div></td></tr>`).join("")
    || '<tr><td colspan="5" class="empty">No channels match your filters.</td></tr>';
}

function readM3u(text) {
  const items = [];
  let pending;
  const attributes = { "tvg-chno": "tvg_chno", "tvg-id": "tvg_id", "group-title": "group", "x-callsign": "callsign", callsign: "callsign", "tvg-callsign": "callsign", "tvg-logo": "tvg_logo", "number-locked": "number_locked" };
  for (const raw of text.split(/\r?\n/)) {
    const line = raw.trim();
    if (line.startsWith("#EXTINF:")) {
      const info = line.match(/^#EXTINF:((?:[^",]|"[^"]*")*),(.*)$/);
      if (!info) { pending = null; continue; }
      const metadata = {};
      for (const [, key, value] of info[1].matchAll(/([\w-]+)="([^"]*)"/g)) {
        const field = attributes[key.toLowerCase()];
        if (Object.hasOwn(attributes, key.toLowerCase())) metadata[field] = field === "number_locked" ? value === "true" : value;
      }
      pending = { title: info[2].trim() || "Untitled channel", metadata };
    } else if (pending && line && !line.startsWith("#")) {
      if (/^https?:\/\//i.test(line)) {
        const position = items.length + 1;
        items.push({ ...pending, id: String(position), position, media_url: line });
      }
      pending = null;
    }
  }
  if (items.length !== 90) throw new Error(`Import requires the 90-channel main lineup. This file contains ${items.length} valid channels.`);
  return items;
}

function openNumbering() {
  const rows = planBulkNumbering(state.items, {}, { planMode: "missing_only", preserveExisting: true });
  const changes = rows.filter((row) => row.status === "change" && !row.old && row.proposed);
  const review = rows.filter((row) => row.status === "review").length;
  const conflicts = rows.filter((row) => row.status === "conflict").length;
  proposal = { revision: state.revision, rows, changes, review, conflicts };
  $("planSummary").textContent = `${changes.length} proposed · ${review} need review · ${conflicts} conflicts`;
  $("planFilter").value = "all";
  $("ackReview").checked = false;
  $("reviewLabel").hidden = !review;
  renderPlan();
  $("preview").showModal();
}

function renderPlan() {
  const filter = $("planFilter").value;
  const rows = proposal.rows.filter((row) => filter === "all" || row.status === filter);
  const labels = { change: "Proposed", conflict: "Conflict", review: "Needs review", unchanged: "Unchanged", protected: "Reserved", manual: "Manual" };
  $("planRows").innerHTML = rows.map((row) => `<tr><th scope="row">${escape(row.title)}</th>
    <td class="number">${escape(row.old || "—")}</td><td class="number ${row.status === "change" ? "changed" : ""}">${escape(row.proposed || "—")}</td>
    <td><strong>${labels[row.status]}</strong><small>${escape(row.reason)}</small></td></tr>`).join("")
    || '<tr><td colspan="4" class="empty">No channels in this view.</td></tr>';
  $("applyPlan").disabled = !proposal.changes.length || Boolean(proposal.conflicts) || Boolean(proposal.review && !$("ackReview").checked);
}

function updateLineup(items, changes, message) {
  if (!save({ ...state, items, revision: state.revision + 1, numberingChanges: state.numberingChanges + changes })) return false;
  draft = null;
  sourceErrors = [];
  sourceMessage = "Lineup updated. Refresh the guide preview for this revision.";
  render();
  notice(message);
  return true;
}

on("applyPlan", "click", () => {
  if (proposal.revision !== state.revision) {
    $("preview").close();
    notice("The lineup changed. Open a new numbering preview before approving.", true);
    return;
  }
  const changes = new Map(proposal.changes.map((row) => [row.id, row.proposed]));
  const items = state.items.map((item) => changes.has(item.id)
    ? { ...item, metadata: { ...item.metadata, tvg_chno: changes.get(item.id) } } : item);
  if (updateLineup(items, changes.size, `${changes.size} channel numbers saved to GLZ-MAIN-LIST.`)) {
    $("preview").close();
    $("primaryAction").focus();
  } else {
    $("planSummary").textContent = "Browser storage is unavailable or full. The proposal was not applied.";
  }
});

function openDetails(item) {
  editingId = item.id;
  $("detailsTitle").textContent = `Channel details · ${item.title}`;
  $("editTitle").value = item.title;
  $("editNumber").value = numberOf(item);
  $("editMapping").value = item.metadata.tvg_id || "";
  $("editError").hidden = true;
  $("details").showModal();
}

on("channelForm", "submit", (event) => {
  event.preventDefault();
  const item = state.items.find(({ id }) => id === editingId);
  const title = $("editTitle").value.trim();
  const number = $("editNumber").value.trim();
  const key = channelNumberKey(number);
  const changed = number !== numberOf(item);
  let error = "";
  if (!title) error = "Enter a channel name.";
  else if (changed && number && !/^[1-9]\d{3}$/.test(number)) error = "Enter a four-digit channel number from 1000 to 9999.";
  else if (changed && key && state.items.some((other) => other.id !== editingId && channelNumberKey(numberOf(other)) === key)) error = "This channel number is already assigned.";
  if (!error) {
    const items = state.items.map((row) => row.id === editingId
      ? { ...row, title, metadata: { ...row.metadata, tvg_chno: number, tvg_id: $("editMapping").value.trim() } } : row);
    if (updateLineup(items, Number(changed), `${title} saved to GLZ-MAIN-LIST.`)) {
      $("details").close();
      document.querySelector(`[data-edit="${editingId}"]`)?.focus();
      return;
    }
    error = "Browser storage is unavailable or full. The channel was not saved.";
  }
  $("editError").textContent = error;
  $("editError").hidden = false;
});

function dayKey(time) {
  const date = new Date(time);
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, "0")}-${String(date.getDate()).padStart(2, "0")}`;
}

function readXmltv(raw) {
  const xml = new DOMParser().parseFromString(raw, "application/xml");
  if (xml.documentElement.localName !== "tv" || xml.querySelector("parsererror")) throw new Error("The file must contain valid XMLTV.");
  function dateOf(value) {
    const parts = (value || "").match(/^(\d{4})(\d{2})(\d{2})(\d{2})(\d{2})(\d{2})?\s*(Z|[+-]\d{2}:?\d{2})?$/);
    if (!parts) return NaN;
    const [, year, month, day, hours, minutes, seconds, zone = "Z"] = parts;
    return Date.parse(`${year}-${month}-${day}T${hours}:${minutes}:${seconds || "00"}${zone}`);
  }
  return [...xml.querySelectorAll("tv > programme")].map((entry) => ({
    id: entry.getAttribute("channel"), start: dateOf(entry.getAttribute("start")), stop: dateOf(entry.getAttribute("stop")),
    title: entry.querySelector("title")?.textContent.trim() || "Untitled programme"
  })).filter((programme) => programme.id && programme.stop > programme.start);
}

async function sampleSource(items, index, mode, start) {
  await new Promise((resolve) => setTimeout(resolve, index ? 500 : 280));
  if (mode === "failed" || (mode === "partial" && index === 1)) throw new Error("Source unavailable (sample HTTP 503).");
  if (mode === "empty") return [];
  const shows = ["Morning Edition", "In Focus", "Highlights", "On Air", "Special Report", "Evening Spotlight", "Night Edition", "Encore"];
  return items.flatMap((item, position) => {
    const id = item.metadata.tvg_id;
    if (!id || position % 2 !== index) return [];
    return Array.from({ length: 12 }, (_, i) => ({
      id, start: start + 2 * i * hour, stop: start + 2 * (i + 1) * hour,
      title: `${item.title} · ${shows[(i + position) % shows.length]}`
    }));
  });
}

async function refreshGuide(file = null) {
  if (refreshing) return;
  refreshing = true;
  const { items, revision } = state;
  sourceErrors = [];
  sourceMessage = file ? "Reading XMLTV file…" : "Refreshing the guide preview…";
  render();
  try {
    const mode = $("sourceMode").value;
    const start = new Date(`${dayKey(Date.now())}T00:00:00`).getTime();
    const names = file ? [file.name] : ["Sample primary", "Sample secondary"];
    const jobs = file ? [file.text().then(readXmltv)] : names.map((_, index) => sampleSource(items, index, mode, start));
    const results = await Promise.allSettled(jobs);
    if (items !== state.items || revision !== state.revision) return;
    const ids = new Set(items.map((item) => item.metadata.tvg_id).filter(Boolean));
    const merged = new Map();
    results.forEach((result, i) => {
      if (result.status === "rejected") {
        sourceErrors.push(`${names[i]}: ${result.reason.message}`);
        return;
      }
      for (const programme of result.value) {
        if (!ids.has(programme.id)) continue;
        const key = JSON.stringify([programme.id, programme.start]);
        if (!merged.has(key)) merged.set(key, programme);
      }
    });
    if (!merged.size) {
      if (state.published) {
        draft = null;
        const nextProgramme = state.published.programmes.find((programme) => programme.stop > Date.now());
        const start = nextProgramme ? Math.max(nextProgramme.start, Date.now()) : state.published.programmes[0].start;
        $("guideDay").value = dayKey(start);
      }
      sourceMessage = "Refresh failed. No matching programmes were found." +
        (state.published ? " The published guide is still available." : "");
      return;
    }
    draft = {
      revision, programmes: [...merged.values()].sort((a, b) => a.start - b.start),
      sourceWarnings: [...sourceErrors], sourceLabel: file ? file.name : "Sample schedule"
    };
    const now = Date.now();
    const current = draft.programmes.find((programme) => programme.stop > now);
    $("guideDay").value = dayKey(current ? Math.max(now, current.start) : draft.programmes[0].start);
    sourceMessage = `Preview ready · ${draft.programmes.length} programmes`;
  } catch (error) {
    if (state.published) draft = null;
    sourceMessage = `Refresh failed. ${error.message}`;
  } finally {
    refreshing = false;
    render();
  }
}

function renderGuide() {
  const data = draft || state.published;
  const byId = new Map();
  for (const programme of data?.programmes || []) {
    if (!byId.has(programme.id)) byId.set(programme.id, []);
    byId.get(programme.id).push(programme);
  }
  const items = [...state.items].sort(comparePlaylistItemsByChannelNumber);
  const covered = items.filter((item) => byId.has(item.metadata.tvg_id)).length;
  $("guideMetrics").innerHTML = metric("Guide coverage", `${covered} / ${items.length}`, `${items.length - covered} unmatched channels`)
    + metric("Programmes", data?.programmes.length || 0, draft ? "In review" : state.published ? "Published guide" : "Awaiting source data")
    + metric("Last successful publish", state.published ? displayTime(state.published.at) : "—", state.published ? "Local sandbox" : "No guide published");
  $("sourceStatus").textContent = sourceMessage;
  const warnings = sourceErrors.length ? sourceErrors : data?.sourceWarnings || [];
  $("sourceErrors").hidden = !warnings.length;
  $("sourceErrors").innerHTML = warnings.map((warning) => `<li>${escape(warning)}</li>`).join("");
  $("refreshGuide").disabled = refreshing;
  $("importGuide").disabled = refreshing;
  if (!$("guideDay").value) {
    $("guideDay").value = dayKey(data?.programmes[0]?.start ?? Date.now());
  }
  const date = $("guideDay").value;
  const start = new Date(`${date}T00:00:00`).getTime();
  const tomorrow = new Date(start);
  tomorrow.setDate(tomorrow.getDate() + 1);
  const end = tomorrow.getTime();
  const hours = Math.round((end - start) / hour);
  const unmatchedOnly = $("guideFilter").value === "unmatched";
  const visible = unmatchedOnly ? items.filter((item) => !byId.has(item.metadata.tvg_id)) : items;
  $("guideScope").textContent = data ? `${draft ? "Preview" : "Published"} · ${data.sourceLabel} · Local time` : "Open a source to see programme listings.";
  const rows = visible.map((item) => {
    const dayProgrammes = (byId.get(item.metadata.tvg_id) || []).filter((programme) => programme.start < end && programme.stop > start);
    const channel = `<span class="number">${escape(numberOf(item) || "—")}</span><strong>${escape(item.title)}</strong>`;
    const emptyMessage = byId.has(item.metadata.tvg_id) ? "No listings for this date" : "Unmatched";
    return { channel, dayProgrammes, emptyMessage };
  });
  const timelineRows = rows.map(({ channel, dayProgrammes, emptyMessage }) => {
    let previousEnd = start;
    const entries = dayProgrammes.map((programme) => {
      const from = Math.max(programme.start, previousEnd, start);
      const to = Math.min(programme.stop, end);
      if (to <= from) return "";
      previousEnd = to;
      const left = (from - start) / (end - start) * 100;
      const width = (to - from) / (end - start) * 100;
      const title = escape(`${shortTime(programme.start)} · ${programme.title}`);
      return `<div class="programme" style="left:${left}%;width:${width}%" title="${title}">${title}</div>`;
    }).join("");
    return `<div class="timeline-row"><div class="timeline-channel">${channel}</div><div class="track">${entries || `<span class="no-listings">${emptyMessage}</span>`}</div></div>`;
  }).join("");
  const mobileRows = rows.map(({ channel, dayProgrammes, emptyMessage }) =>
    `<details><summary>${channel}</summary>${dayProgrammes.length ? `<ul>${dayProgrammes.map((programme) =>
      `<li><time datetime="${new Date(programme.start).toISOString()}">${escape(shortTime(programme.start))}</time><span>${escape(programme.title)}</span></li>`).join("")}</ul>`
      : `<p>${emptyMessage}</p>`}</details>`).join("");
  const hourCells = Array.from({ length: hours }, (_, i) => `<div>${escape(shortTime(start + i * hour))}</div>`).join("");
  const scrollLeft = $("timeline")?.scrollLeft ?? (date === dayKey(Date.now()) ? Math.max(0, (Date.now() - start) / hour * 144 - 144) : 0);
  const scrollTop = $("timeline")?.scrollTop || 0;
  const expanded = new Set([...document.querySelectorAll(".mobile-schedule details[open]")].map((row) => row.querySelector("summary").textContent));
  $("schedule").innerHTML = rows.length
    ? `<div id="timeline" class="timeline" style="--hours:${hours}" tabindex="0" role="region" aria-label="Scrollable programme timeline">
      <div class="timeline-row timeline-head"><div class="timeline-channel">Channel</div><div class="time-head">${hourCells}</div></div>${timelineRows}</div><div class="mobile-schedule">${mobileRows}</div>`
    : '<p class="empty">No channels match this filter.</p>';
  if ($("timeline")) {
    $("timeline").scrollLeft = scrollLeft;
    $("timeline").scrollTop = scrollTop;
  }
  document.querySelectorAll(".mobile-schedule details").forEach((row) => { row.open = expanded.has(row.querySelector("summary").textContent); });
}

function changeSummary(next, previous) {
  const key = ({ id, start, stop, title }) => JSON.stringify([id, start, stop, title]);
  const before = new Set((previous?.programmes || []).map(key));
  const after = new Set(next.programmes.map(key));
  const added = [...after].filter((item) => !before.has(item)).length;
  const removed = [...before].filter((item) => !after.has(item)).length;
  return `${added} listings added · ${removed} removed · ${state.numberingChanges} number edits since last publish`;
}

function openPublish() {
  if (!draft || refreshing) return;
  $("publishSummary").textContent = `GLZ-MAIN-LIST · ${changeSummary(draft, state.published)}.`;
  $("publishTargets").textContent = `${devices.length} demo devices use this lineup. Queue delivery after publishing.`;
  $("publish").showModal();
}

function renderDelivery() {
  const published = state.published;
  $("deliverySummary").textContent = published
    ? `GLZ-MAIN-LIST · Published ${displayTime(published.at)} · ${published.summary}`
    : "Publish a guide to review delivery to the demo devices.";
  const current = published && published.revision === state.revision;
  const queued = state.push?.publishedAt === published?.at && Boolean(state.push);
  $("openPush").disabled = !current || queued;
  $("deviceRows").innerHTML = devices.map((device) => {
    let status = "Ready after publish";
    if (current) status = "Ready to queue";
    if (!current && published) status = "New lineup revision needs a publish";
    if (queued) status = device.reports && state.push.confirmedAt
      ? `Demo device confirmed · ${shortTime(state.push.confirmedAt)}` : "Queued · awaiting device confirmation";
    return `<li><div><strong>${device.name}</strong><small>${device.platform} · ${device.assignment}</small></div><span class="badge">${status}</span></li>`;
  }).join("");
}

let confirmationTimer;
function scheduleConfirmation() {
  if (!state.push || state.push.confirmedAt) return;
  const push = state.push;
  clearTimeout(confirmationTimer);
  confirmationTimer = setTimeout(() => {
    if (state.push !== push) return;
    if (save({ ...state, push: { ...push, confirmedAt: Date.now() } })) {
      renderDelivery();
      if (view === "guide") notice("Lobby Display reported success in the demo. Studio Roku is still awaiting confirmation.");
    }
  }, Math.max(0, push.queuedAt + 2200 - Date.now()));
}

on("commitPublish", "click", () => {
  if (!draft || draft.revision !== state.revision || refreshing) return;
  const published = { ...draft, at: Date.now(), summary: changeSummary(draft, state.published) };
  if (!save({ ...state, published, push: null, numberingChanges: 0 })) {
    $("publishTargets").textContent = "Browser storage is unavailable or full. The previous guide is still published.";
    return;
  }
  draft = null;
  sourceMessage = "Guide published in the local sandbox.";
  $("publish").close();
  render();
  notice("Guide published for GLZ-MAIN-LIST.");
  $("openPush").focus();
});

on("openPush", "click", () => {
  $("pushSummary").textContent = `Queue GLZ-MAIN-LIST for ${devices.length} demo devices. ${state.published.summary}.`;
  $("pushTargets").innerHTML = devices.map((device) => `<li>${device.name} · ${device.assignment}</li>`).join("");
  $("push").showModal();
});
on("commitPush", "click", () => {
  if (state.published?.revision !== state.revision) return;
  if (!save({ ...state, push: { publishedAt: state.published.at, queuedAt: Date.now() } })) {
    $("pushSummary").textContent = "Browser storage is unavailable or full. The push was not queued.";
    return;
  }
  $("push").close();
  renderDelivery();
  notice(`Push queued for ${devices.length} demo devices.`);
  $("notice").tabIndex = -1;
  $("notice").focus();
  scheduleConfirmation();
});

let streamEngine;
async function testStream(item) {
  const player = $("player");
  $("streamTitle").textContent = `Stream test · ${item.title}`;
  $("streamStatus").textContent = "Loading stream…";
  $("stream").showModal();
  const url = item.media_url;
  if (/\.m3u8(?:[?#]|$)/i.test(url) && !player.canPlayType("application/vnd.apple.mpegurl")) {
    try {
      const script = await import("https://cdn.jsdelivr.net/npm/hls.js@1.5.8/+esm");
      if (!$("stream").open || $("streamTitle").textContent !== `Stream test · ${item.title}`) return;
      if (!script.default.isSupported()) throw new Error("HLS playback is unavailable in this browser.");
      streamEngine = new script.default();
      streamEngine.on(script.default.Events.ERROR, (_, result) => {
        if (result.fatal) $("streamStatus").textContent = "Stream failed to load. Check the stream URL and cross-origin access.";
      });
      streamEngine.loadSource(url);
      streamEngine.attachMedia(player);
      return;
    } catch (error) {
      if ($("stream").open) $("streamStatus").textContent = error.message || "Could not load the HLS player.";
      return;
    }
  }
  player.src = url;
}
on("player", "canplay", () => { $("streamStatus").textContent = "Stream ready. Press Play to check the picture and sound."; });
on("player", "playing", () => { $("streamStatus").textContent = "Stream playing."; });
on("player", "error", () => {
  if ($("stream").open) $("streamStatus").textContent = "Stream failed to load. Check the stream URL and browser format support.";
});
on("stream", "close", () => {
  streamEngine?.destroy();
  streamEngine = null;
  $("player").removeAttribute("src");
  $("player").load();
});

document.querySelectorAll("[data-close]").forEach((button) => button.addEventListener("click", () => button.closest("dialog").close()));
on("openDrawer", "click", () => {
  $("openDrawer").focus();
  $("drawer").showModal();
});
$("drawer").querySelectorAll("a").forEach((link) => link.addEventListener("click", () => {
  $("drawer").close();
  if (link.dataset.view === view) $("pageTitle").focus();
}));
on("collapse", "click", () => {
  const collapsed = document.body.classList.toggle("rail-collapsed");
  $("collapse").setAttribute("aria-expanded", String(!collapsed));
  $("collapse").setAttribute("aria-label", collapsed ? "Expand sidebar" : "Collapse sidebar");
  $("collapse").title = collapsed ? "Expand sidebar" : "Collapse sidebar";
  $("collapse").textContent = collapsed ? "⇥" : "⇤";
});
on("primaryAction", "click", () => view === "guide" ? openPublish() : openNumbering());
on("channelSearch", "input", renderChannels);
on("channelGroup", "change", renderChannels);
on("planFilter", "change", renderPlan);
on("ackReview", "change", renderPlan);
on("channelRows", "click", (event) => {
  const button = event.target.closest("button");
  if (!button) return;
  const item = state.items.find(({ id }) => id === (button.dataset.edit || button.dataset.test));
  if (button.dataset.edit) openDetails(item);
  else testStream(item);
});
on("import", "click", () => $("m3uFile").click());
on("m3uFile", "change", async () => {
  const [file] = $("m3uFile").files;
  $("m3uFile").value = "";
  if (!file) return;
  try {
    const items = readM3u(await file.text());
    if (!save({ dataset: "Imported copy", items, revision: state.revision + 1, numberingChanges: 0, published: null, push: null })) return;
    draft = null;
    sourceErrors = [];
    sourceMessage = "Open XMLTV for the imported lineup or refresh sample sources.";
    $("guideDay").value = "";
    $("channelSearch").value = "";
    $("channelGroup").value = "";
    $("guideFilter").value = "all";
    render();
    notice("Imported a local 90-channel copy of GLZ-MAIN-LIST.");
  } catch (error) { notice(error.message, true); }
});
on("refreshGuide", "click", () => refreshGuide());
on("importGuide", "click", () => $("xmlFile").click());
on("xmlFile", "change", () => {
  const [file] = $("xmlFile").files;
  $("xmlFile").value = "";
  if (file) refreshGuide(file);
});
on("guideFilter", "change", renderGuide);
on("guideDay", "change", () => {
  if ($("timeline")) $("timeline").scrollLeft = 0;
  renderGuide();
});
window.addEventListener("hashchange", () => setView(true));
setView();
scheduleConfirmation();
