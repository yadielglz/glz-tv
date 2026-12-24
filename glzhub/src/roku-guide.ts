/** Small, bounded XMLTV projections for memory-constrained Roku clients. */
export type GuideChannel = { id: string; title: string; eventTitle: string; league: string; start: number; end: number };
export type Programme = {
  title: string;
  description: string;
  start: number;
  end: number;
  category?: string;
  icon?: string;
  isNew?: boolean;
  isLive?: boolean;
  quality?: string;
};
// Match the Android EpgGuide's name cleanup and normalization.
const normalize = (s: string) => s.toLowerCase().replace(/[^a-z0-9]/g, '');
const cleanName = (s: string) => s.replace(/^(?:ch\s*)?\d+\s*[·.\-:|\s]\s*/i, '').trim();
const genericNames = new Set(['sportsppv', 'ppv', 'liveevent', 'liveevents']);
const genericSuffixes = new Set(['hd', 'sd', 'fhd', 'uhd', '4k', 'hevc', 'raw', 'tv', 'channel', 'ch', 'us', 'usa', 'east', 'west', 'network', 'net', 'live']);
const coreName = (s: string) => {
  const tokens = cleanName(s).toLowerCase().replace(/[^a-z0-9]+/g, ' ').trim().split(/\s+/).filter(Boolean);
  const stripped = tokens.filter((t) => !genericSuffixes.has(t));
  return (stripped.length ? stripped : tokens).join('');
};
export function xmlText(s: string): string {
  return s.replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, '$1').replace(/<[^>]+>/g, '')
    .replace(/&#(x[\da-f]+|\d+);/gi, (_m, n: string) => { const c = n[0].toLowerCase() === 'x' ? parseInt(n.slice(1),16) : Number(n); return c > 0 && c <= 0x10ffff ? String.fromCodePoint(c) : ''; })
    .replace(/&(?:amp|lt|gt|quot|apos);/g, v => ({'&amp;':'&','&lt;':'<','&gt;':'>','&quot;':'"','&apos;':"'"}[v] || v));
}
function attr(s: string, key: string): string { return xmlText(new RegExp(`(?:^|\\s)${key}=["']([^"']*)["']`, 'i').exec(s)?.[1] || ''); }
export function lineupChannels(m3u: string): GuideChannel[] {
  const channels: GuideChannel[] = []; let info = '';
  for (const line of m3u.split(/\r?\n/)) {
    if (line.startsWith('#EXTINF:')) info = line;
    else if (/^https?:\/\//i.test(line) && info) {
      const title = /,(?=(?:[^"']|"[^"]*"|'[^']*')*$)(.*)$/.exec(info)?.[1]?.trim() || 'Live channel';
      if (attr(info,'radio').toLowerCase()==='true') { info=''; continue; }
      channels.push({ id: attr(info, 'tvg-id') || title, title, eventTitle: attr(info, 'x-event-title'), league: attr(info, 'x-event-league'), start: Number(attr(info,'x-event-start')) / 1000, end: Number(attr(info,'x-event-end')) / 1000 });
      info = '';
    }
  }
  return channels.slice(0,1500);
}
export function xmltvTime(value: string): number {
  const m = /^(\d{8}(?:\d{2}){0,3})(?:\s*(Z|UTC|GMT|[+-]\d{2}(?::?\d{2})?))?$/i.exec(value.trim());
  if (!m) return 0;
  const digits=m[1].padEnd(14,'0');
  const year=+digits.slice(0,4), month=+digits.slice(4,6), day=+digits.slice(6,8);
  const hour=+digits.slice(8,10), minute=+digits.slice(10,12), second=+digits.slice(12,14);
  if (month<1 || month>12 || day<1 || day>31 || hour>23 || minute>59 || second>59) return 0;
  const utc=Date.UTC(year,month-1,day,hour,minute,second);
  if (new Date(utc).getUTCDate()!==day) return 0;
  const zone=(m[2]||'Z').replace(':','');
  const hours=/^[+-]/.test(zone)?+zone.slice(1,3):0, minutes=zone.length>3?+zone.slice(3,5):0;
  if (hours>23 || minutes>59) return 0;
  const offset=(zone[0]==='-'?-1:1)*(hours*60+minutes)*60;
  return utc/1000-offset;
}
export function projectGuide(xml: string, channels: GuideChannel[], now: number, selected = '') {
  const ids = new Map<string,string[]>();
  const add = (alias: string, id: string) => { if (!alias) return; const values=ids.get(alias)||[]; if (!values.includes(id)) values.push(id); ids.set(alias,values); };
  const guideIds = new Set<string>();
  const guideIdsLower = new Map<string,string>();
  const names = new Map<string,string>();
  const coreNames = new Map<string,string>();
  const addName = (name: string, id: string) => {
    const key=normalize(name);
    if (key && !genericNames.has(key) && !names.has(key)) names.set(key,id);
    const core=coreName(name);
    if (core && core.length>=2 && !genericNames.has(core) && !coreNames.has(core)) coreNames.set(core,id);
  };
  for (const m of xml.matchAll(/<channel\b([^>]*)>([\s\S]*?)<\/channel>/gi)) {
    const id=attr(m[1],'id');
    if (!id) continue;
    guideIds.add(id);
    if (!guideIdsLower.has(id.toLowerCase())) guideIdsLower.set(id.toLowerCase(),id);
    for (const name of m[2].matchAll(/<display-name\b[^>]*>([\s\S]*?)<\/display-name>/gi)) {
      const text=xmlText(name[1]); addName(text,id); addName(cleanName(text),id);
    }
    addName(id,id);
  }
  const programmeChannels = new Set<string>();
  for (const m of xml.matchAll(/<programme\b([^>]*)>/gi)) {
    const ch=attr(m[1],'channel');
    if (ch) {
      programmeChannels.add(ch);
      guideIds.add(ch);
      if (!guideIdsLower.has(ch.toLowerCase())) guideIdsLower.set(ch.toLowerCase(),ch);
    }
  }
  for (const c of channels) {
    // Exact or case-insensitive tvg-id with programmes wins; name fallback follows Android's order.
    if (programmeChannels.has(c.id)) { add(c.id,c.id); continue; }
    const ciId=guideIdsLower.get(c.id.toLowerCase());
    if (ciId && programmeChannels.has(ciId)) { add(ciId,c.id); continue; }
    if (guideIds.has(c.id)) add(c.id,c.id);
    else if (ciId) add(ciId,c.id);
    const clean=normalize(cleanName(c.title)), raw=normalize(c.title);
    if (genericNames.has(clean) || genericNames.has(raw)) continue;
    const idClean=normalize(cleanName(c.id)), idRaw=normalize(c.id);
    let match=names.get(clean)||names.get(raw)||names.get(idClean)||names.get(idRaw);
    if (!match) {
      const titleCore=coreName(c.title), idCore=coreName(c.id);
      match=(titleCore.length>=2 && coreNames.get(titleCore)) || (idCore.length>=2 && coreNames.get(idCore)) || undefined;
    }
    if (match) add(match,c.id);
  }
  const rows = new Map<string,Programme[]>();
  for (const c of channels) rows.set(c.id,[]);
  const insert = (id: string, p: Programme) => {
    if (!p.start || p.end <= now || p.start > now+86400 || p.end <= p.start) return;
    const list=rows.get(id); if (!list) return;
    if (list.some(x=>x.start===p.start && x.end===p.end && x.title===p.title)) return;
    list.push(p); list.sort((a,b)=>a.start-b.start || a.end-b.end);
    // Summary needs current + next; a selected channel gets a browsable day.
    if (selected===id) { if (list.length>96) list.length=96; }
    else { const current=list.filter(p=>p.start<=now && p.end>now).at(-1); const next=list.find(p=>p.start>now); list.splice(0,list.length,...(current?[current]:[]),...(next?[next]:[])); }
  };
  let programmeCount = 0, latestEnd = 0, matchedProgrammes = 0;
  for (const m of xml.matchAll(/<programme\b([^>]*)>([\s\S]*?)<\/programme>/gi)) {
    const start=xmltvTime(attr(m[1],'start')), end=xmltvTime(attr(m[1],'stop'));
    if (!start || end <= start) continue;
    programmeCount++; latestEnd = Math.max(latestEnd,end);
    const keys=ids.get(attr(m[1],'channel')); if (!keys) continue;
    matchedProgrammes++;
    if (end<=now || start>now+86400) continue;
    const body = m[2];
    const title=xmlText(/<title\b[^>]*>([\s\S]*?)<\/title>/i.exec(body)?.[1] || 'Programme').slice(0,200);
    const description=xmlText(/<desc\b[^>]*>([\s\S]*?)<\/desc>/i.exec(body)?.[1] || '').slice(0,selected?1200:200);
    const category=xmlText(/<category\b[^>]*>([\s\S]*?)<\/category>/i.exec(body)?.[1] || '').slice(0,60);
    const iconTag=/<icon\b([^>]*)\/?>/i.exec(body)?.[1] || '';
    const rawIcon=iconTag ? attr(iconTag,'src') : '';
    const icon=/^https?:\/\//i.test(rawIcon) ? rawIcon.slice(0,500) : '';
    const isNew=/<new\b/i.test(body) || /<premiere\b/i.test(body);
    const isLive=/<live\b/i.test(body);
    const rawQuality=xmlText(/<quality\b[^>]*>([\s\S]*?)<\/quality>/i.exec(body)?.[1] || '').trim().toUpperCase().slice(0,12);
    const quality=rawQuality || (/\b(4k|uhd)\b/i.test(title) ? '4K' : '');
    const prog: Programme = { title, description, start, end };
    if (category) prog.category = category;
    if (icon) prog.icon = icon;
    if (isNew) prog.isNew = true;
    if (isLive) prog.isLive = true;
    if (quality) prog.quality = quality;
    for (const key of keys) insert(key, prog);
  }
  for (const c of channels) if (c.eventTitle) insert(c.id,{title:c.eventTitle,description:`${c.league || 'Sports'} live event`,start:c.start,end:c.end,category:'Sports',isLive:true});
  const summaries: Record<string,{now:Programme|null;next:Programme|null}> = Object.create(null);
  for (const [id,list] of rows) summaries[id]={now:list.filter(p=>p.start<=now && p.end>now).at(-1)||null,next:list.find(p=>p.start>now)||null};
  const hasListings = Object.values(summaries).some(s => s.now || s.next);
  let guideError: string | null = null;
  if (channels.length && !programmeCount) guideError = "The EPG feed contains no valid programmes. Update the assigned playlist's XMLTV source in GlzHub.";
  else if (programmeCount && latestEnd <= now) guideError = `The EPG feed has expired (last programme ends ${new Date(latestEnd*1000).toISOString().slice(0,10)} UTC). Refresh or replace the playlist's XMLTV source in GlzHub.`;
  else if (programmeCount && channels.length && !matchedProgrammes) guideError = "EPG channel IDs and names do not match this lineup. Check channel mappings in GlzHub.";
  else if (programmeCount && channels.length && !hasListings) guideError = "The EPG has no listings for this lineup in the next 24 hours. Update its XMLTV source in GlzHub.";
  return { generatedAt:now, summaries, programmes: selected ? rows.get(selected)||[] : [], guideError };
}

export interface AutoEpgPlaylistRecord {
  id: string;
  owner_id: string;
  title?: string | null;
  epg_url?: string | null;
  updated_at?: string | null;
  channelCount: number;
}

export interface AutoEpgGuideRecord {
  id?: string;
  playlist_id: string;
  owner_id?: string | null;
  source_url?: string | null;
  updated_at?: string | null;
  refresh_started_at?: string | null;
  programme_count?: number | null;
  refresh_attempted_at?: string | null;
  refresh_failure_count?: number | null;
}

export type AutoEpgReason = "missing" | "unlinked" | "empty_guide" | "playlist_updated" | "master_updated" | "stale";

export interface AutoEpgCandidate {
  playlist: AutoEpgPlaylistRecord;
  guide: AutoEpgGuideRecord | null;
  priority: 1 | 2 | 3;
  reason: AutoEpgReason;
  sortTimestamp: number;
}

export const EPG_STALE_MS = 6 * 60 * 60_000;
export const EPG_LOCK_MS = 10 * 60_000;
export const EPG_EDIT_COOLDOWN_MS = 2 * 60_000;
export const EPG_RETRY_BASE_MS = 30 * 60_000;
/** A guide is never rebuilt for a newer master EPG more often than this. */
export const EPG_MASTER_MIN_AGE_MS = 30 * 60_000;

/** Wait before retrying a playlist whose rebuild failed `failureCount` times in a row: 30m, 1h, 2h, 4h, then 6h. */
export function epgRetryBackoffMs(failureCount: number): number {
  const n = Math.floor(Number(failureCount) || 0);
  if (n <= 0) return 0;
  return Math.min(EPG_RETRY_BASE_MS * 2 ** Math.min(n - 1, 8), EPG_STALE_MS);
}

function toEpochMs(iso: string | null | undefined): number {
  if (!iso) return 0;
  const ts = Date.parse(String(iso));
  return Number.isFinite(ts) ? ts : 0;
}

export function isOwnManagedGuideUrl(playlistId: string, epgUrl: string | null | undefined): boolean {
  if (!epgUrl) return false;
  const needle = `/api/v1/guides/${playlistId}.xml`;
  return String(epgUrl).toLowerCase().includes(needle.toLowerCase());
}

export function evaluatePlaylistEpgNeed(
  playlist: AutoEpgPlaylistRecord,
  guide: AutoEpgGuideRecord | null,
  nowMs = Date.now(),
  masterGeneratedAtMs = 0
): AutoEpgCandidate | null {
  if (!playlist.id || !playlist.owner_id || playlist.channelCount <= 0) return null;
  if (guide?.refresh_started_at) {
    const lockTs = toEpochMs(guide.refresh_started_at);
    if (lockTs > 0 && nowMs - lockTs < EPG_LOCK_MS) return null;
  }
  if (!guide) {
    return { playlist, guide: null, priority: 1, reason: "missing", sortTimestamp: toEpochMs(playlist.updated_at) };
  }
  const guideUpdatedMs = toEpochMs(guide.updated_at);
  const attemptedMs = toEpochMs(guide.refresh_attempted_at);
  // Back off playlists whose rebuild keeps failing, unless the playlist was edited since the last attempt.
  const backoffMs = epgRetryBackoffMs(Number(guide.refresh_failure_count ?? 0));
  if (backoffMs > 0 && attemptedMs > 0 && nowMs - attemptedMs < backoffMs && !(toEpochMs(playlist.updated_at) > attemptedMs)) {
    return null;
  }
  // Order by the most recent attempt as well as the last success, so a failing playlist goes to the back of the queue.
  const queueTs = Math.max(guideUpdatedMs, attemptedMs);
  const programmeCount = Number(guide.programme_count ?? 0);
  if (!Number.isFinite(programmeCount) || programmeCount <= 0) {
    if (guideUpdatedMs > 0 && nowMs - guideUpdatedMs < 30 * 60_000) return null;
    return { playlist, guide, priority: 1, reason: "empty_guide", sortTimestamp: queueTs };
  }
  if (!isOwnManagedGuideUrl(playlist.id, playlist.epg_url)) {
    return { playlist, guide, priority: 1, reason: "unlinked", sortTimestamp: queueTs };
  }
  const playlistUpdatedMs = toEpochMs(playlist.updated_at);
  if (playlistUpdatedMs > guideUpdatedMs + 5_000 && (guideUpdatedMs === 0 || nowMs - guideUpdatedMs >= EPG_EDIT_COOLDOWN_MS)) {
    return { playlist, guide, priority: 2, reason: "playlist_updated", sortTimestamp: queueTs };
  }
  if (guideUpdatedMs === 0 || nowMs - guideUpdatedMs >= EPG_STALE_MS) {
    return { playlist, guide, priority: 3, reason: "stale", sortTimestamp: queueTs };
  }
  // A newer master EPG was published after this guide was built.
  if (masterGeneratedAtMs > guideUpdatedMs && nowMs - guideUpdatedMs >= EPG_MASTER_MIN_AGE_MS) {
    return { playlist, guide, priority: 3, reason: "master_updated", sortTimestamp: queueTs };
  }
  return null;
}

export function selectPlaylistsNeedingEpgPublish(
  playlists: AutoEpgPlaylistRecord[],
  guides: AutoEpgGuideRecord[],
  nowMs = Date.now(),
  maxPerTick = 1,
  masterGeneratedAtMs = 0
): AutoEpgCandidate[] {
  const guideByPlaylist = new Map<string, AutoEpgGuideRecord>();
  for (const g of guides) {
    if (g?.playlist_id) guideByPlaylist.set(String(g.playlist_id), g);
  }
  const candidates: AutoEpgCandidate[] = [];
  for (const pl of playlists) {
    const need = evaluatePlaylistEpgNeed(pl, guideByPlaylist.get(pl.id) ?? null, nowMs, masterGeneratedAtMs);
    if (need) candidates.push(need);
  }
  candidates.sort((a, b) => (a.priority !== b.priority ? a.priority - b.priority : a.sortTimestamp - b.sortTimestamp));
  return candidates.slice(0, Math.max(0, maxPerTick));
}

export const EPG_SOURCE_MAX_STALE_MS = 7 * 24 * 3600_000;

/**
 * Returns true if an upstream EPG feed's Last-Modified HTTP header indicates the file
 * hasn't been updated in > maxAgeMs (e.g. epg.starlite.best frozen at March 2026).
 */
export function isEpgHeaderStale(
  lastModifiedHeader: string | null | undefined,
  nowMs = Date.now(),
  maxAgeMs = EPG_SOURCE_MAX_STALE_MS
): boolean {
  if (!lastModifiedHeader) return false;
  const ts = Date.parse(String(lastModifiedHeader).trim());
  if (!Number.isFinite(ts) || ts <= 0) return false;
  return nowMs - ts > maxAgeMs;
}

/**
 * Guards R2 + epg_guides against being wiped out or severely degraded by a failed/stale
 * EPG rebuild (e.g. a frozen upstream feed returning 0 current programmes or a massive
 * feed hitting Worker CPU limits mid-stream).
 */
export function shouldPreserveExistingGuide(
  existingProgrammeCount: number,
  nextProgrammeCount: number,
  failedSourceCount: number,
  isBackgroundRebuild: boolean
): boolean {
  const existing = Number.isFinite(existingProgrammeCount) ? existingProgrammeCount : 0;
  const next = Number.isFinite(nextProgrammeCount) ? nextProgrammeCount : 0;
  if (next <= 0) return true;
  if (isBackgroundRebuild && existing >= 20 && failedSourceCount > 0 && next < Math.floor(existing * 0.25)) {
    return true;
  }
  return false;
}

export const GLZ_MASTER_EPG_URL =
  "https://github.com/yadielglz/glz-tv/releases/download/epg-live/glz-master-epg.xml.gz";
export const GLZ_MASTER_EPG_MANIFEST_URL =
  "https://github.com/yadielglz/glz-tv/releases/download/epg-live/epg-manifest.json";

/**
 * Whether the master EPG already carries all of this source. Reading it again takes most of a Worker's CPU time
 * (the background rebuilds were stopped half-way because of it) and finds next to nothing.
 */
export function isInMasterEpg(url: string): boolean {
  return /cablerebel\.com|epg_ripper_(?:us2|us_sports1|us_locals1)\./i.test(url);
}

/** Reads `generatedAt` from the master EPG manifest; returns 0 when missing or invalid. */
export function parseMasterEpgGeneratedAt(manifest: unknown, nowMs = Date.now()): number {
  if (!manifest || typeof manifest !== "object") return 0;
  const ts = Date.parse(String((manifest as Record<string, unknown>).generatedAt ?? ""));
  // Ignore timestamps in the future so a bad manifest cannot force constant rebuilds.
  if (!Number.isFinite(ts) || ts <= 0 || ts > nowMs + 5 * 60_000) return 0;
  return ts;
}

/**
 * Whether a channel's programmes are several schedules on top of each other (some sources do that): more than one
 * in ten starts while an earlier one is still on. Such a channel is better taken from the next source.
 */
export function isStackedSchedule(spans: Array<{ start: number; stop: number }>): boolean {
  let end = 0;
  let overlaps = 0;
  for (const span of [...spans].sort((a, b) => a.start - b.start)) {
    if (end - span.start > 5 * 60_000) overlaps++;
    end = Math.max(end, span.stop);
  }
  return overlaps > spans.length * 0.1;
}

/**
 * Prioritizes the compact pre-compiled GLZ Master EPG (built every 4h on GitHub Actions
 * from epgshare01 US2/US_LOCALS1/US_SPORTS1/MX1/CA2/ES1/UK1, gaps from CableRebel), followed by
 * fast Worker-friendly feeds, ahead of oversized raw feeds and legacy stale hosts. CableRebel comes after the
 * good ones: many of its channels are hours off.
 */
export function orderEpgSourceUrlsForWorker(urls: string[]): string[] {
  const rank = (url: string): number => {
    const lower = String(url || "").toLowerCase();
    if (lower.includes("glz-master-epg.xml")) return 0;
    if (lower.includes("cablerebel.com")) return 6;
    if (lower.includes("epg_ripper_us2") || lower.includes("epg_ripper_us_sports1")) return 2;
    if (lower.includes("epg.tvnow.best") || lower.includes("epg.starlite.best")) return 9;
    if (lower.includes("vcicio.github.io") || lower.includes("merged_epg") || lower.includes("us_locals1")) return 5;
    return 3;
  };
  return [...urls].sort((a, b) => rank(a) - rank(b));
}
