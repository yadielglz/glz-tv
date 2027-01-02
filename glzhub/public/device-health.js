/** Which TVs run an old app and why, and the problems TVs report. No page in here, so it can be tested. */

/** "1.53.4.15-mob" → [1, 53, 4, 15]. The numbering before that (26.825.09) is older than all of it. */
function versionParts(version) {
  const match = /^v?(\d{1,2})\.(\d{1,2})\.(\d{1,2})\.(\d{1,2})(?:-|$)/.exec(String(version || ""));
  return match ? match.slice(1).map(Number) : [0, 0, 0, 0];
}
export function isOlder(version, latest) {
  const a = versionParts(version);
  const b = versionParts(latest);
  const i = a.findIndex((part, at) => part !== b[at]);
  return i >= 0 && a[i] < b[i];
}

/** The newest finished release in GitHub's list: the guide feed and test releases are in there too. */
export function latestRelease(releases) {
  return (releases || [])
    .filter((r) => !r.draft && !r.prerelease && /^v\d{1,2}(\.\d{1,2}){3}$/.test(r.tag_name) && (r.assets || []).some((a) => /\.apk$/i.test(a.name)))
    .map((r) => r.tag_name.slice(1))
    .reduce((best, version) => (!best || isOlder(best, version) ? version : best), "");
}

const runsAndroid = (device) => /android/i.test(device.platform || "");
/** Only finished releases count: a TV on test releases can be ahead or on its own path. */
export function isBehind(device, latest) {
  return Boolean(latest) && runsAndroid(device) && isOlder(device.app_version, latest);
}

/**
 * Until October 2026 versions were dates (26.825.09, 2026.1016.12) and the app had another id, so Android can't update
 * it: the new one goes beside it and pairs again, taking the old one's place. Same rule as in index.ts.
 */
export const hasOldAppId = (device) => runsAndroid(device) && Number.parseInt(device.app_version, 10) > 20;

/** The TVs a new one can take the place of: those that need it first, then by name. */
export function replaceableTvs(devices) {
  return [...(devices || [])].sort((a, b) => Number(hasOldAppId(b)) - Number(hasOldAppId(a)) || String(a.name || "").localeCompare(String(b.name || "")));
}

/** In use on an app that updates by itself: replacing it is probably a slip, so it is asked first. Same rule as the Worker. */
export const replaceNeedsOk = (device, now = Date.now()) =>
  !hasOldAppId(device) && Boolean(device.last_seen_at) && now - new Date(device.last_seen_at).getTime() < 10 * 60_000;

/** Why a TV still runs an old app, in one line. Empty when it's up to date. */
export function whyBehind(device, latest) {
  if (!isBehind(device, latest)) return "";
  const health = device.app_health || {};
  const newest = `${latest} is out.`;
  if (hasOldAppId(device)) return `${newest} This app is too old to update itself. Press “Update the app” while GLZ TV is open on the TV, install it there, then use Pair a TV, “Replacing one I have”.`;
  if (health.updateState === "no_permission") return `${newest} On the TV, allow GLZ TV to install apps: Settings, Apps, Special app access, Install unknown apps.`;
  if (health.updateState === "waiting_ok") return `${newest} The TV shows an Install window and waits for someone to press OK.`;
  if (health.updateState === "failed") return `${newest} The last try failed: ${health.updateMessage || "no reason given"}`;
  if (device.auto_update === false) return `${newest} Automatic updates are off for this TV.`;
  // Apps up to 1.53.7.10 download an update and then wait for the remote.
  if (!health.updateState) return `${newest} This version waits for someone at the TV: press “Update the app”, then OK on the TV.`;
  if (Number.parseInt(health.android, 10) < 12) return `${newest} Android ${health.android} asks on the TV before it installs.`;
  return `${newest} It installs by itself when nobody is watching.`;
}

/** The same problem on several TVs is one line. Dead channels first, then the most recent. */
export function groupProblems(problems, devices) {
  const names = new Map((devices || []).map((device) => [device.id, device.name || "Unnamed TV"]));
  const groups = new Map();
  for (const problem of problems || []) {
    const id = `${problem.kind}:${problem.problem_key}`;
    const group = groups.get(id) || { kind: problem.kind, key: problem.problem_key, title: problem.title, detail: "", version: "", times: 0, lastAt: "", tvs: [] };
    group.times += problem.times || 1;
    group.tvs.push(names.get(problem.device_id) || "A removed TV");
    if (problem.last_at > group.lastAt) Object.assign(group, { lastAt: problem.last_at, detail: problem.detail || "", version: problem.app_version || "", title: problem.title });
    groups.set(id, group);
  }
  return [...groups.values()].sort((a, b) => (a.kind === "channel" ? 0 : 1) - (b.kind === "channel" ? 0 : 1) || String(b.lastAt).localeCompare(String(a.lastAt)));
}

export function problemsTitle(groups) {
  const count = (n, one, many) => (n ? `${n} ${n === 1 ? one : many}` : "");
  return [
    count(groups.filter((g) => g.kind === "channel").length, "channel doesn’t play", "channels don’t play"),
    count(groups.filter((g) => g.kind === "crash").length, "app crash", "kinds of app crash")
  ].filter(Boolean).join(", ");
}

/** The TVs on the page by location, by name, with "No location" last, and what each says while it is closed. */
export function locationGroups(rows, sites) {
  const groups = new Map();
  for (const row of rows) {
    const site = sites.find((one) => one.id === row.device.site_id);
    const id = site?.id || "none";
    if (!groups.has(id)) groups.set(id, { id, name: site?.name || "No location", rows: [] });
    groups.get(id).rows.push(row);
  }
  const named = (group) => (group.id === "none" ? 1 : 0);
  return [...groups.values()]
    .sort((a, b) => named(a) - named(b) || a.name.localeCompare(b.name, undefined, { numeric: true }))
    .map((group) => {
      const count = (tone) => group.rows.filter((row) => row.status.tone === tone).length;
      const [bad, wait, off, all] = [count("bad"), count("wait"), group.rows.filter((row) => !row.on).length, group.rows.length];
      const old = group.rows.filter((row) => row.old).length;
      return {
        ...group,
        tone: bad ? "bad" : wait ? "wait" : off === all ? "off" : "ok",
        facts: [
          { text: `${all} ${all === 1 ? "device" : "devices"}` },
          { text: off === all ? "all off" : off ? `${all - off} on` : "all on" },
          bad && { text: `${bad} ${bad === 1 ? "needs" : "need"} help`, tone: "bad" },
          old && { text: `${old} on an old app`, tone: "wait" }
        ].filter(Boolean)
      };
    });
}
