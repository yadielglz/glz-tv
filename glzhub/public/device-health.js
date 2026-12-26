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

/** Why a TV still runs an old app, in one line. Empty when it's up to date. */
export function whyBehind(device, latest) {
  if (!isBehind(device, latest)) return "";
  const health = device.app_health || {};
  const newest = `${latest} is out.`;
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
