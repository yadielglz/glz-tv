/**
 * Centralized GLZHub Channel Numbering Engine
 *
 * Regional Playlists:
 *   - 1100–1199: Local Broadcast Tier
 *       * Mainland OTA (MCO, TPA, MIA, ATL, RIC): 1100 + virtual major (1101–1149, 1175–1199)
 *       * Puerto Rico Reserved Block: 1150–1174
 *           - 1151–1166: PR OTA virtual majors 1–16 (1150 + major)
 *           - 1167: WAPA América
 *           - 1168: Punto2
 *           - 1169: Telemundo Puerto Rico (Alt)
 *           - 1150, 1170–1174: Spare PR special feeds / subchannels
 *   - 1200–1249: Entertainment & Lifestyle (50)
 *   - 1250–1274: Latino (25)
 *   - 1275–1299: International (25)
 *   - 1300–1349: Sports (50)
 *   - 1350–1369: Kids & Family (20)
 *   - 1370–1399: News & Weather (30)
 *   - 1400–1499: Premium & Movies (100)
 *   - 1800–1899: Music (100)
 *
 * Playlist Policies:
 *   - "regional": Automatic station-aware 11XX local + national cable genre allocation
 *   - "curated":  Protected multi-market lineup (Main Playlist); blocks bulk auto-renumbering
 *   - "manual":   Manual four-digit channel numbers only; no automatic assignments
 */

export type PlaylistNumberingPolicy = "regional" | "curated" | "manual";
export type BulkNumberingPlanMode = "reorganize" | "missing_only";

export interface NumberingTierDefinition {
  id: string;
  label: string;
  shortLabel: string;
  start: number;
  end: number;
}

export const NUMBERING_TIERS: readonly NumberingTierDefinition[] = [
  { id: "local", label: "Locals (Mainland & PR)", shortLabel: "11XX Locals", start: 1100, end: 1199 },
  { id: "entertainment", label: "Entertainment & Lifestyle", shortLabel: "1200 Ent", start: 1200, end: 1249 },
  { id: "latino", label: "Latino", shortLabel: "1250 Latino", start: 1250, end: 1274 },
  { id: "international", label: "International", shortLabel: "1275 Intl", start: 1275, end: 1299 },
  { id: "sports", label: "Sports", shortLabel: "1300 Sports", start: 1300, end: 1349 },
  { id: "kids", label: "Kids", shortLabel: "1350 Kids", start: 1350, end: 1369 },
  { id: "news", label: "News & Weather", shortLabel: "1370 News", start: 1370, end: 1399 },
  { id: "premium", label: "Premium & Movies", shortLabel: "1400 Movies", start: 1400, end: 1499 },
  { id: "music", label: "Music", shortLabel: "1800 Music", start: 1800, end: 1899 }
] as const;

/**
 * The owner's own number plan (Hub → Channels → Numbers). Without one, the tiers above apply.
 * Locals always go first and keep their antenna number; blocks may overlap them and fill what is left.
 * A city can have a block of its own; the ones without share `locals`.
 */
export interface NumberBlock {
  id: string;
  name: string;
  from: number;
  to: number;
  /** Tier ids ("sports", "news"…). When several blocks take a type, the lower numbers fill up first. */
  types: string[];
  /** Groups of the owner's own lineups, by name ("Premium Entertainment"). They come before the types. */
  groups: string[];
  /** Channel names that always go here, in this order, before the types. */
  picks: string[];
  /** The locals of one city, as `localCity` names it ("PR", "BOSTON"). Such a block takes nothing else, only `picks` gives their order. */
  city?: string;
  /** Locals go by antenna number (the block's first number, rounded down to ten, plus the channel). Off: one after another. */
  antenna?: boolean;
}
export interface NumberPlan {
  locals: { from: number; to: number };
  blocks: NumberBlock[];
}

export const NUMBER_PLAN_TYPES: readonly string[] = NUMBERING_TIERS.map((tier) => tier.id).filter((id) => id !== "local");

export function defaultNumberPlan(): NumberPlan {
  const [local, ...rest] = NUMBERING_TIERS;
  return {
    locals: { from: local.start, to: local.end },
    blocks: rest.map((tier) => ({ id: tier.id, name: tier.label, from: tier.start, to: tier.end, types: [tier.id], groups: [], picks: [] }))
  };
}

/** The same channel under slightly different names: "ESPN 2" and "ESPN2", "A&E (East) US" and "A&E". */
export function channelNameKey(value: unknown): string {
  return stripDiacritics(value)
    .toUpperCase()
    .replace(/\([^)]*\)/g, " ")
    .replace(/(?:\s+(?:US|USA|EAST|HD|FHD|UHD|SD|4K))+\s*$/, "")
    .replace(/[^A-Z0-9+]+/g, "");
}

/** "Premium  Entertainment" and "premium entertainment" are one group. */
export function groupNameKey(value: unknown): string {
  return stripDiacritics(value).trim().toLowerCase().replace(/\s+/g, " ");
}

export function normalizeNumberPlan(value: unknown): NumberPlan {
  const input = (value && typeof value === "object" ? value : {}) as Record<string, unknown>;
  const range = (raw: unknown, name: string) => {
    const { from, to } = (raw && typeof raw === "object" ? raw : {}) as { from?: unknown; to?: unknown };
    const [a, b] = [Number(from), Number(to)];
    if (![a, b].every((n) => Number.isInteger(n) && n >= 1000 && n <= 9999)) {
      throw new Error(`Invalid numbers for ${name}: use four digits, 1000 to 9999.`);
    }
    if (a > b) throw new Error(`Invalid numbers for ${name}: the first is higher than the last.`);
    return { from: a, to: b };
  };
  const locals = range(input.locals, "Locals");
  if (Math.floor(locals.from / 100) !== Math.floor(locals.to / 100)) {
    throw new Error("Invalid numbers for Locals: they need to stay within one hundred, such as 1101 to 1169.");
  }
  if (!Array.isArray(input.blocks) || input.blocks.length > 40) throw new Error("Invalid number plan.");
  const ids = new Set<string>(["local"]);
  const cities = new Set<string>();
  const picked = new Set<string>();
  const grouped = new Set<string>();
  const blocks = input.blocks.map((raw, index): NumberBlock => {
    const block = (raw && typeof raw === "object" ? raw : {}) as Record<string, unknown>;
    const name = String(block.name ?? "").trim().slice(0, 40);
    if (!name) throw new Error("Invalid number plan: every block needs a name.");
    let id = String(block.id ?? "").trim().slice(0, 40);
    if (!/^[\w-]+$/.test(id) || ids.has(id)) id = `block-${index + 1}`;
    while (ids.has(id)) id += "x";
    ids.add(id);
    const types = [...new Set((Array.isArray(block.types) ? block.types : []).map(String))].filter((t) => NUMBER_PLAN_TYPES.includes(t));
    const city = cityKey(block.city);
    if (city && cities.has(city)) throw new Error(`Invalid number plan: ${name} has two blocks.`);
    if (city) cities.add(city);
    // "NBC" can be first in two cities; elsewhere a channel has one block.
    const taken = city ? new Set<string>() : picked;
    const picks: string[] = [];
    for (const pick of (Array.isArray(block.picks) ? block.picks : []).slice(0, 200)) {
      const title = String(pick ?? "").trim().slice(0, 120);
      const key = channelNameKey(title);
      if (!key || taken.has(key)) continue;
      taken.add(key);
      picks.push(title);
    }
    if (city) return { id, name, ...range(block, name), types: [], groups: [], picks, city, antenna: block.antenna !== false };
    const groups: string[] = [];
    for (const raw of (Array.isArray(block.groups) ? block.groups : []).slice(0, 100)) {
      const group = String(raw ?? "").trim().slice(0, 100);
      const key = groupNameKey(group);
      if (!key || grouped.has(key)) continue;
      grouped.add(key);
      groups.push(group);
    }
    return { id, name, ...range(block, name), types, groups, picks };
  });
  return { locals, blocks: blocks.sort((a, b) => a.from - b.from) };
}

/** "Local TX", "locals - tx" and "TX" are one city. */
function cityKey(value: unknown): string {
  return groupNameKey(value).replace(/^locals?\b|\blocals?$/g, "").replace(/[^a-z0-9]+/g, " ").trim().toUpperCase().slice(0, 60);
}

/**
 * Whose locals a channel belongs to: a market code ("PR"), or the city in its group's name for one the directory
 * doesn't know ("Local Boston" is "BOSTON"), so a new city needs nothing here. Empty when it isn't a local, or only says "Locals".
 */
export function localCity(meta: Record<string, unknown>, title: unknown = ""): string {
  if (meta.radio === true) return "";
  if (detectSpecialPuertoRicoFeed(meta, title)) return "PR";
  const market = localNumberingMarket(meta);
  if (market !== "LOCAL") return cityKey(market);
  const group = groupNameKey(meta.group);
  return (/^locals?\b|\blocals$/.test(group) && cityKey(group)) || lookupLocalStation(meta, title)?.market || "";
}

function blockForCity(numberPlan: NumberPlan | null | undefined, meta: Record<string, unknown>, title: unknown): NumberBlock | null {
  if (!numberPlan?.blocks.some((block) => block.city)) return null;
  const city = localCity(meta, title);
  return (city && numberPlan.blocks.find((block) => block.city === city)) || null;
}

/** The antenna channel of a local, or 0: from the station directory, what was typed in, or the title ("NBC 5"). */
function antennaChannel(meta: Record<string, unknown>, title: unknown): number {
  const special = detectSpecialPuertoRicoFeed(meta, title);
  if (special) return special.number - PR_RESERVED_START;
  if (detectSubchannelOrAltFeed(meta, title)) return 0;
  return lookupLocalStation(meta, title)?.major ||
    Number(String(meta.ota_major_channel ?? "").trim().match(/^\d{1,2}$/)?.[0] || String(title ?? "").match(/^\D*\b(\d{1,2})\D*$/)?.[1] || 0);
}

/** A free number for a local in its city's own block, or 0 when it is full. */
function numberInCity(block: NumberBlock, meta: Record<string, unknown>, title: unknown, used: Set<string>): number {
  const free = (n: number) => n >= block.from && n <= block.to && !used.has(String(n));
  const known = new Set<number>();
  if (block.antenna) {
    const base = Math.floor(block.from / 10) * 10;
    const channel = antennaChannel(meta, title);
    if (channel && free(base + channel)) return base + channel;
    // One without an antenna number doesn't take that of a station that may come later.
    for (const [major] of Object.values(LOCAL_STATION_DIRECTORY[block.city || ""] || {})) known.add(base + major);
  }
  for (const skip of [known, new Set<number>()]) {
    for (let n = block.from; n <= block.to; n++) if (free(n) && !skip.has(n)) return n;
  }
  return 0;
}

/** The blocks a channel may go to, best first, and its place among the hand-picked ones. */
export function blocksForChannel(
  numberPlan: NumberPlan,
  meta: Record<string, unknown>,
  title: unknown
): { blocks: NumberBlock[]; pick: number; type: string } {
  const type = resolveCategoryAllocation(meta, title)?.tierId || "";
  const key = channelNameKey(title);
  const group = groupNameKey(meta.group);
  // Its own group's block first, then the ones that take its type.
  const own = numberPlan.blocks.filter((block) => group && meta.numbering_category_set !== true && block.groups.some((name) => groupNameKey(name) === group));
  const blocks = [...own, ...numberPlan.blocks.filter((block) => type && block.types.includes(type) && !own.includes(block))];
  if (key) {
    for (const block of numberPlan.blocks) {
      if (block.city) continue;
      const pick = block.picks.findIndex((name) => channelNameKey(name) === key);
      if (pick >= 0) return { blocks: [block, ...blocks.filter((other) => other !== block)], pick, type };
    }
  }
  return { blocks, pick: -1, type };
}

/**
 * A number for each channel when blocks overlap. In their order they take the lowest number of their blocks, but never
 * one that would leave another channel without any: Sports may reach into Kids only as long as Kids still fits.
 * Whoever doesn't fit at all gets the next free number after its block (`spilled`).
 */
export function seatChannels(
  channels: { id: string; blocks: NumberBlock[] }[],
  used: Set<string>
): { seats: Map<string, number>; spilled: Set<string> } {
  const wants = channels.map(({ blocks }) => {
    const numbers = new Set<number>();
    for (const block of blocks) for (let n = block.from; n <= block.to; n++) if (!used.has(String(n))) numbers.add(n);
    return [...numbers];
  });
  const holder = new Map<number, number>();
  const seat: number[] = channels.map(() => 0);
  const settled = new Set<number>();
  // Finds a number for a channel, moving others that aren't settled yet.
  const place = (who: number, tried: Set<number>): boolean => {
    for (const n of wants[who]) {
      if (settled.has(n) || tried.has(n)) continue;
      tried.add(n);
      const other = holder.get(n);
      if (other !== undefined && !place(other, tried)) continue;
      holder.set(n, who);
      seat[who] = n;
      return true;
    }
    return false;
  };
  channels.forEach((_, who) => place(who, new Set()));
  channels.forEach((_, who) => {
    if (!seat[who]) return;
    for (const n of wants[who]) {
      if (settled.has(n)) continue;
      const other = holder.get(n);
      if (other !== undefined && other !== who) {
        const mine = seat[who];
        holder.delete(mine);
        if (!place(other, new Set([n]))) {
          holder.set(mine, who);
          continue;
        }
      } else if (seat[who] !== n) holder.delete(seat[who]);
      holder.set(n, who);
      seat[who] = n;
      settled.add(n);
      return;
    }
  });
  const seats = new Map<string, number>();
  const spilled = new Set<string>();
  channels.forEach(({ id, blocks }, who) => {
    for (let n = blocks[0].to + 1; !seat[who] && n <= 9999; n++) {
      if (used.has(String(n)) || holder.has(n)) continue;
      holder.set(n, who);
      seat[who] = n;
      spilled.add(id);
    }
    if (seat[who]) seats.set(id, seat[who]);
  });
  return { seats, spilled };
}

const localBase = (numberPlan?: NumberPlan | null) => (numberPlan ? Math.floor(numberPlan.locals.from / 100) * 100 : 1100);

export const PR_RESERVED_START = 1150;
export const PR_RESERVED_END = 1174;
export const PR_PRIMARY_OTA_MAX_MAJOR = 16; // 1151–1166

const CATEGORY_RANGES: Record<string, { tierId: string; range: [number, number] }> = {
  entertainment: { tierId: "entertainment", range: [1200, 1249] },
  lifestyle: { tierId: "entertainment", range: [1200, 1249] },
  documentary: { tierId: "entertainment", range: [1200, 1249] },
  documentaries: { tierId: "entertainment", range: [1200, 1249] },
  drama: { tierId: "entertainment", range: [1200, 1249] },
  comedy: { tierId: "entertainment", range: [1200, 1249] },
  variety: { tierId: "entertainment", range: [1200, 1249] },
  reality: { tierId: "entertainment", range: [1200, 1249] },

  latino: { tierId: "latino", range: [1250, 1274] },
  spanish: { tierId: "latino", range: [1250, 1274] },
  espanol: { tierId: "latino", range: [1250, 1274] },
  "español": { tierId: "latino", range: [1250, 1274] },
  "en español": { tierId: "latino", range: [1250, 1274] },
  "en espanol": { tierId: "latino", range: [1250, 1274] },

  international: { tierId: "international", range: [1275, 1299] },
  internacional: { tierId: "international", range: [1275, 1299] },
  world: { tierId: "international", range: [1275, 1299] },

  sports: { tierId: "sports", range: [1300, 1349] },
  sport: { tierId: "sports", range: [1300, 1349] },
  deportes: { tierId: "sports", range: [1300, 1349] },

  kids: { tierId: "kids", range: [1350, 1369] },
  children: { tierId: "kids", range: [1350, 1369] },
  "kids & family": { tierId: "kids", range: [1350, 1369] },
  cartoons: { tierId: "kids", range: [1350, 1369] },

  news: { tierId: "news", range: [1370, 1399] },
  weather: { tierId: "news", range: [1370, 1399] },
  "news & weather": { tierId: "news", range: [1370, 1399] },
  "news and weather": { tierId: "news", range: [1370, 1399] },
  "news/weather": { tierId: "news", range: [1370, 1399] },
  business: { tierId: "news", range: [1370, 1399] },

  premium: { tierId: "premium", range: [1400, 1499] },
  movies: { tierId: "premium", range: [1400, 1499] },
  movie: { tierId: "premium", range: [1400, 1499] },
  cinema: { tierId: "premium", range: [1400, 1499] },
  films: { tierId: "premium", range: [1400, 1499] },

  music: { tierId: "music", range: [1800, 1899] },
  musica: { tierId: "music", range: [1800, 1899] },
  "música": { tierId: "music", range: [1800, 1899] }
};

function stripDiacritics(value: unknown): string {
  return String(value ?? "").normalize("NFD").replace(/[\u0300-\u036f]/g, "");
}

/** Stable canonical key per playlist. Legacy imported numbers and OTA separators normalize consistently with PostgreSQL. */
export function channelNumberKey(value: unknown): string {
  const raw = String(value ?? "").trim();
  if (!raw) return "";
  const m = raw.match(/^(\d+)(?:\s*[-._:]\s*(\d+))?$/);
  if (!m) return raw.toLowerCase();
  const canonical = (n: string) => n.replace(/^0+(?=\d)/, "");
  return canonical(m[1]) + (m[2] === undefined ? "" : "." + canonical(m[2]));
}

export function channelMetadata(item?: Record<string, unknown>): Record<string, unknown> {
  return item?.metadata && typeof item.metadata === "object" && !Array.isArray(item.metadata)
    ? (item.metadata as Record<string, unknown>)
    : {};
}

export function channelNumberOf(meta: Record<string, unknown>): string {
  const primary = String(meta.tvg_chno ?? "").trim();
  if (primary) return primary;
  return String(meta.tvgChno ?? "").trim();
}

export function parseChannelNumberSortTuple(raw: unknown): [number, number] | null {
  const text = String(raw ?? "").trim();
  if (!text) return null;
  const match = text.match(/^(\d+)(?:\s*[-._:]\s*(\d+))?$/);
  if (!match) return null;
  const major = Number(match[1]);
  const minor = match[2] !== undefined ? Number(match[2]) : -1;
  if (!Number.isFinite(major) || !Number.isFinite(minor)) return null;
  return [major, minor];
}

export function comparePlaylistItemsByChannelNumber(
  a: Record<string, unknown>,
  b: Record<string, unknown>
): number {
  const metaA = channelMetadata(a);
  const metaB = channelMetadata(b);
  const keyA = parseChannelNumberSortTuple(metaA.tvg_chno || metaA.tvgChno);
  const keyB = parseChannelNumberSortTuple(metaB.tvg_chno || metaB.tvgChno);
  if (keyA && keyB) {
    if (keyA[0] !== keyB[0]) return keyA[0] - keyB[0];
    if (keyA[1] !== keyB[1]) return keyA[1] - keyB[1];
  } else if (keyA && !keyB) {
    return -1;
  } else if (!keyA && keyB) {
    return 1;
  }
  const posA = typeof a.position === "number" && Number.isFinite(a.position) ? a.position : Number.MAX_SAFE_INTEGER;
  const posB = typeof b.position === "number" && Number.isFinite(b.position) ? b.position : Number.MAX_SAFE_INTEGER;
  if (posA !== posB) return posA - posB;
  return String(a.title || "").localeCompare(String(b.title || ""), undefined, { numeric: true, sensitivity: "base" });
}

export function isMainNumberingPlaylistTitle(title: unknown): boolean {
  const name = stripDiacritics(title)
    .trim()
    .toLowerCase()
    .replace(/\.m3u8?$/, "")
    .replace(/[^a-z0-9]+/g, " ")
    .trim();
  return [
    "main",
    "main playlist",
    "main list",
    "glz main",
    "glz main list",
    "glz main playlist",
    "glz tv main",
    "glz tv main playlist",
    "glz tv main list"
  ].includes(name);
}

export function normalizeNumberingPolicy(value: unknown): PlaylistNumberingPolicy | null {
  const raw = String(value ?? "").trim().toLowerCase();
  if (raw === "regional" || raw === "curated" || raw === "manual") return raw;
  return null;
}

export function resolvePlaylistNumberingPolicy(playlist?: Record<string, unknown> | null): PlaylistNumberingPolicy {
  if (!playlist) return "regional";
  const explicit = normalizeNumberingPolicy(playlist.numbering_policy ?? playlist.numberingPolicy);
  if (explicit) return explicit;
  return isMainNumberingPlaylistTitle(playlist.title) ? "curated" : "regional";
}

export function isMainNumberingPlaylist(playlist: Record<string, unknown>): boolean {
  return resolvePlaylistNumberingPolicy(playlist) === "curated";
}

/** Local classification precedes genre, including imported market labels. */
export function localNumberingMarket(meta: Record<string, unknown>): string {
  const explicit = String(meta.market_code || meta.market || "").trim().toUpperCase();
  if (explicit) return explicit;
  const group = stripDiacritics(meta.group).trim().toLowerCase().replace(/\s+/g, " ");
  const aliases: Record<string, string> = {
    "local mco": "MCO",
    "local orlando": "MCO",
    "orlando": "MCO",
    "orlando locals": "MCO",
    "local pr": "PR",
    "puerto rico": "PR",
    "puerto rico locals": "PR",
    "pr locals": "PR",
    "tampa bay": "TPA",
    "local tampa": "TPA",
    "local tampa bay": "TPA",
    "local tpa": "TPA",
    "tampa locals": "TPA",
    "local mia": "MIA",
    "local miami": "MIA",
    "miami locals": "MIA",
    "south florida": "MIA",
    "local atl": "ATL",
    "local atlanta": "ATL",
    "atlanta locals": "ATL",
    "local va": "RIC",
    "local ric": "RIC",
    "local richmond": "RIC",
    "richmond locals": "RIC"
  };
  if (Object.hasOwn(aliases, group)) return aliases[group];
  const cat = String(meta.numbering_category || "").trim().toLowerCase();
  if (/^local(?:\b|s\b)|\blocals$/.test(group) || ["local", "locals", "broadcast"].includes(cat)) return "LOCAL";
  return "";
}

// Verified virtual channel seed directory (RabbitEars full-power OTA market/network listings).
// Maps market -> canonical callsign -> [virtualMajor, exactOrTokenAliases[]].
const LOCAL_STATION_DIRECTORY: Record<string, Record<string, [number, string[]]>> = {
  MCO: {
    WESH: [2, ["NBC", "WESH 2"]],
    WKMG: [6, ["CBS", "WKMG 6", "NEWS 6"]],
    WFTV: [9, ["ABC", "WFTV 9", "CHANNEL 9"]],
    WKCF: [18, ["CW", "THE CW", "CW18", "CW 18"]],
    WUCF: [24, ["PBS", "WUCF PBS"]],
    WRDQ: [27, ["TV 27", "TV27", "WRDQ 27"]],
    WTMO: [31, ["TELEMUNDO", "TELEMUNDO 31", "TELEMUNDO ORLANDO"]],
    WOFL: [35, ["FOX", "FOX 35"]],
    WVEN: [43, ["UNIVISION", "UNIVISION ORLANDO", "UNIVISION 43"]],
    WHLV: [52, ["TBN"]],
    WOPX: [56, ["ION"]]
  },
  TPA: {
    WEDU: [3, ["PBS", "WEDU PBS"]],
    WFLA: [8, ["NBC", "NEWS CHANNEL 8", "WFLA 8"]],
    WTSP: [10, ["CBS", "10 TAMPA BAY", "WTSP 10"]],
    WTVT: [13, ["FOX", "FOX 13"]],
    WFTS: [28, ["ABC", "ABC ACTION NEWS", "WFTS 28"]],
    WMOR: [32, ["MOR", "MOR TV", "WMOR 32"]],
    WTTA: [38, ["CW", "THE CW", "GREAT 38"]],
    WTOG: [44, ["CW44", "CW 44", "MYTV"]],
    WRMD: [49, ["TELEMUNDO", "TELEMUNDO 49", "TELEMUNDO TAMPA"]],
    WVEA: [50, ["UNIVISION", "UNIVISION TAMPA", "UNIVISION 50"]],
    WXPX: [66, ["ION"]]
  },
  PR: {
    WKAQ: [2, ["TELEMUNDO", "TELEMUNDO PUERTO RICO", "TELEMUNDO PR"]],
    WAPA: [4, ["WAPA", "WAPA TV", "WAPA PUERTO RICO"]],
    WORA: [5, ["ABC PUERTO RICO", "ABC PR", "ABC 5", "TELECINCO"]],
    WIPR: [6, ["PUERTO RICO TV", "PUERTO RICO TV HD", "WIPR TV"]],
    WSTE: [7, ["TELEISLA", "TELEISLA 7"]],
    WSUR: [9, ["WLII SUR"]],
    WLII: [11, ["TELEONCE", "TELEONCE PUERTO RICO", "TELEONCE PR"]],
    WOLE: [12, ["WOLE 12"]],
    WORO: [13, ["TELEORO", "CANAL 13"]],
    WTCV: [18, ["MEGATV", "MEGA TV", "MEGA TV PR"]],
    WJPX: [24, ["AMERICA TEVE", "AMERICA CV"]]
  },
  ATL: {
    WSB: [2, ["ABC", "WSB 2", "CHANNEL 2 ACTION NEWS"]],
    WAGA: [5, ["FOX", "FOX 5"]],
    WGTV: [8, ["PBS", "GPB"]],
    WXIA: [11, ["NBC", "11ALIVE", "11 ALIVE"]],
    WPBA: [30, ["PBS ATLANTA", "WABE TV"]],
    WUVG: [34, ["UNIVISION", "UNIVISION 34", "UNIVISION ATLANTA"]],
    WATL: [36, ["MYTV", "MYATL", "WATL 36"]],
    WANF: [46, ["CBS", "CBS 46", "ATLANTA NEWS FIRST"]],
    WKTB: [47, ["TELEMUNDO", "TELEMUNDO ATLANTA", "TELEMUNDO 47"]],
    WUPA: [69, ["CW", "THE CW", "CW69", "CW 69"]]
  },
  RIC: {
    WTVR: [6, ["CBS", "CBS 6"]],
    WRIC: [8, ["ABC", "ABC 8", "8 NEWS"]],
    WWBT: [12, ["NBC", "NBC 12", "12 ON YOUR SIDE"]],
    WCVE: [23, ["PBS", "VPM"]],
    WRLH: [35, ["FOX", "FOX RICHMOND", "FOX 35"]],
    WUPV: [65, ["CW", "THE CW", "CW RICHMOND"]]
  },
  MIA: {
    WPBT: [2, ["PBS", "SOUTH FLORIDA PBS"]],
    WFOR: [4, ["CBS", "CBS 4", "CBS MIAMI"]],
    WTVJ: [6, ["NBC", "NBC 6", "NBC MIAMI"]],
    WSVN: [7, ["FOX", "7 NEWS", "FOX 7"]],
    WPLG: [10, ["ABC", "LOCAL 10", "ABC 10", "ABC MIAMI"]],
    WLTV: [23, ["UNIVISION", "UNIVISION 23", "UNIVISION MIAMI"]],
    WBFS: [33, ["MYTV", "TV33", "TV 33"]],
    WSFL: [39, ["CW", "THE CW", "CW39", "CW 39"]],
    WSCV: [51, ["TELEMUNDO", "TELEMUNDO 51", "TELEMUNDO MIAMI"]]
  }
};

// Historical FCC callsign renames (e.g. WGCL -> WANF in Atlanta)
const CALLSIGN_RENAMES: Record<string, string> = {
  WGCL: "WANF"
};

/** Detects special service-specific Puerto Rico cable/alternate feeds regardless of whether group is 'Local PR' or generic 'Locals'. */
export function detectSpecialPuertoRicoFeed(meta: Record<string, unknown>, title: unknown = ""): {
  number: number;
  label: string;
  market: "PR";
} | null {
  const market = localNumberingMarket(meta);
  if (market && market !== "PR" && market !== "LOCAL") return null;
  const clean = stripDiacritics(title)
    .toUpperCase()
    .replace(/[^A-Z0-9]+/g, " ")
    .replace(/\b(?:FHD|UHD|HD|SD|LIVE)\b/g, " ")
    .replace(/\s+/g, " ")
    .trim();
  if (!clean) return null;
  if (/^WAPA AMERICA$/.test(clean)) {
    return { number: 1167, label: "WAPA América reserved feed", market: "PR" };
  }
  if (/^(?:TELEMUNDO )?PUNTO\s*2$/.test(clean) || /^WKAQ (?:2|DT2|2 2)$/.test(clean)) {
    if (market === "PR" || /PUNTO\s*2|WKAQ/.test(clean)) {
      return { number: 1168, label: "Punto2 reserved feed", market: "PR" };
    }
  }
  if (/^TELEMUNDO(?: PUERTO RICO| PR)? (?:ALT|ALTERNATE|BACKUP)$/.test(clean)) {
    if (market === "PR" || /PUERTO RICO|\bPR\b/.test(clean)) {
      return { number: 1169, label: "Telemundo PR alternate reserved feed", market: "PR" };
    }
  }
  return null;
}

/** Detects digital subchannels (e.g. 2.2, -DT2, WAPA 2) or alternate feeds so they are never collapsed onto a primary .1 OTA slot. */
export function detectSubchannelOrAltFeed(meta: Record<string, unknown>, title: unknown = ""): string | null {
  const minorRaw = String(meta.ota_minor_channel ?? "").trim();
  if (minorRaw && minorRaw !== "1") {
    return "Invalid local assignment: digital subchannel requires manual override.";
  }
  const rawCall = stripDiacritics(meta.callsign || meta.callSign || meta.x_callsign).toUpperCase().trim();
  if (/^[WK][A-Z]{2,3}(?:-?(?:DT|CD|LD|TV))([2-9])$/.test(rawCall) || /^[WK][A-Z]{2,3}\s+[2-9]$/.test(rawCall)) {
    return "Invalid local assignment: digital subchannel requires manual override.";
  }
  const normTitle = stripDiacritics(title).toUpperCase();
  const otaDotted = normTitle.match(/\b(\d{1,2})\s*[.-]\s*([2-9])\b/);
  if (otaDotted) {
    return "Invalid local assignment: digital subchannel (" + otaDotted[1] + "." + otaDotted[2] + ") requires manual override.";
  }
  const tokens = normTitle.replace(/[^A-Z0-9]+/g, " ").trim();
  if (/^WAPA\s*2(?:\b|$)/.test(tokens) || /\bDEPORTES\b/.test(tokens) && /^WAPA\b/.test(tokens)) {
    return "Invalid local assignment: WAPA 2 subchannel requires manual override (e.g. 1170–1174).";
  }
  if (/\b(?:ALT|ALTERNATE|BACKUP|OVERFLOW)\b/.test(tokens) || /\bWAPA AMERICA\b/.test(tokens)) {
    return "Invalid local assignment: alternate or national cable feed requires explicit assignment.";
  }
  return null;
}

function extractCleanBroadcastCallsign(raw: unknown): { call: string; hadMalformedCall: boolean } {
  const text = stripDiacritics(raw).toUpperCase().trim();
  if (!text) return { call: "", hadMalformedCall: false };
  // Strip XMLTV domain suffixes like WKAQ.us or WESH.us_locals1
  const beforeDot = text.replace(/\.[A-Z0-9_]+$/i, "").trim();
  // Strip standard primary suffixes (-TV, -DT, -DT1, -CD, -LD, HD)
  const cleaned = beforeDot
    .replace(/(?:-TV|-DT1?|-CD1?|-LD1?)(?=$|[^A-Z0-9])/g, "")
    .replace(/\s+\b(?:HD|FHD|SD)\b$/g, "")
    .trim();
  if (/^[WK][A-Z]{2,3}$/.test(cleaned)) {
    return { call: CALLSIGN_RENAMES[cleaned] || cleaned, hadMalformedCall: false };
  }
  return { call: "", hadMalformedCall: true };
}

export function lookupLocalStation(
  meta: Record<string, unknown>,
  title: unknown = ""
): { major: number; callsign: string; market: string } | null {
  if (detectSpecialPuertoRicoFeed(meta, title)) return null;
  if (detectSubchannelOrAltFeed(meta, title)) return null;

  const market = localNumberingMarket(meta);
  const directory = Object.hasOwn(LOCAL_STATION_DIRECTORY, market) ? LOCAL_STATION_DIRECTORY[market] : undefined;
  const { call } = extractCleanBroadcastCallsign(meta.callsign || meta.callSign || meta.x_callsign);
  const cleanTitle = stripDiacritics(title)
    .toUpperCase()
    .replace(/(?:-TV|-DT1?|-CD1?|-LD1?)(?=$|[^A-Z0-9])/g, "")
    .replace(/[^A-Z0-9]+/g, " ")
    .trim();

  if (call) {
    const matches = Object.entries(LOCAL_STATION_DIRECTORY).flatMap(([code, stations]) =>
      Object.entries(stations)
        .filter(([key]) => key === call)
        .map(([callsign, [major]]) => ({ code, callsign, major }))
    );
    const filtered = matches.filter((m) => !market || market === "LOCAL" || m.code === market);
    if (filtered.length === 1) {
      return { major: filtered[0].major, callsign: filtered[0].callsign, market: filtered[0].code };
    }
    return null; // conflicting or unknown explicit broadcast callsign is never guessed by network alias
  }

  // Also check if an unmistakable 4-letter broadcast callsign token appears directly in the title
  const titleWords = cleanTitle.split(" ").filter(Boolean).map((w) => CALLSIGN_RENAMES[w] || w);
  const titleCallMatches = Object.entries(LOCAL_STATION_DIRECTORY).flatMap(([code, stations]) =>
    Object.entries(stations)
      .filter(([key]) => key.length === 4 && titleWords.includes(key))
      .map(([callsign, [major]]) => ({ code, callsign, major }))
  ).filter((m) => !market || market === "LOCAL" || m.code === market);
  if (titleCallMatches.length === 1) {
    return {
      major: titleCallMatches[0].major,
      callsign: titleCallMatches[0].callsign,
      market: titleCallMatches[0].code
    };
  }

  const marketWords: Record<string, RegExp> = {
    MCO: /\b(?:ORLANDO|CENTRAL FLORIDA|MCO)\b/g,
    TPA: /\b(?:TAMPA(?: BAY)?|ST PETE(?:RSBURG)?|TPA)\b/g,
    PR: /\b(?:PUERTO RICO|SAN JUAN|PR)\b/g,
    ATL: /\b(?:ATLANTA|GEORGIA|ATL)\b/g,
    RIC: /\b(?:RICHMOND|VIRGINIA|RIC)\b/g,
    MIA: /\b(?:MIAMI|FT LAUDERDALE|FORT LAUDERDALE|SOUTH FLORIDA|MIA)\b/g
  };
  let effectiveMarket = market;
  let effectiveDirectory = directory;
  if (!effectiveDirectory && (!market || market === "LOCAL")) {
    const matchedMarkets = Object.entries(marketWords)
      .filter(([, rx]) => cleanTitle.search(rx.source) >= 0)
      .map(([code]) => code);
    if (matchedMarkets.length === 1) {
      effectiveMarket = matchedMarkets[0];
      effectiveDirectory = LOCAL_STATION_DIRECTORY[effectiveMarket];
    }
  }
  if (!effectiveDirectory) return null;

  const short = cleanTitle
    .replace(marketWords[effectiveMarket] || /$^/g, " ")
    .replace(/\b(?:FHD|UHD|HD|SD|TV|CH|CHANNEL)\b/g, " ")
    .replace(/\s+/g, " ")
    .trim();

  // Extract any standalone number in `short` (e.g. "NBC 2" -> 2, "CBS 46" -> 46)
  const embeddedNums = [...short.matchAll(/\b(\d{1,2})\b/g)].map((m) => Number(m[1]));
  const shortWithoutNum = short.replace(/\b\d{1,2}\b/g, " ").replace(/\s+/g, " ").trim();

  const matches = Object.entries(effectiveDirectory).filter(([key, [major, aliases]]) => {
    if (titleWords.includes(key)) return true;
    if (aliases.includes(cleanTitle) || aliases.includes(short)) return true;
    if (shortWithoutNum && aliases.includes(shortWithoutNum)) {
      // Only accept stripped-number match (e.g. "NBC 2" -> "NBC") if the number in the title
      // actually matches this station's verified OTA major!
      return embeddedNums.length === 0 || (embeddedNums.length === 1 && embeddedNums[0] === major);
    }
    return false;
  });

  return matches.length === 1
    ? { callsign: matches[0][0], major: matches[0][1][0], market: effectiveMarket }
    : null;
}

/** Auto-detects cable sister-network families from metadata, callsign, or channel title. */
export function inferNetworkFamily(meta: Record<string, unknown>, title: unknown = ""): string {
  const explicit = String(meta.network_family || "").trim().toLowerCase();
  if (explicit) return explicit;
  const combined = stripDiacritics(`${meta.callsign || ""} ${title || ""}`)
    .toUpperCase()
    .replace(/[^A-Z0-9&+]+/g, " ")
    .trim();
  if (!combined) return "";

  const rules: [string, RegExp][] = [
    ["espn", /\b(?:ESPN|ESPN2|ESPNU|ESPNEWS|SEC NETWORK|ACC NETWORK)\b/],
    ["fox-sports", /\b(?:FS1|FS2|FOX SPORTS|FOX DEPORTES|BIG TEN NETWORK|BTN)\b/],
    ["hbo", /\bHBO\b/],
    ["showtime", /\b(?:SHOWTIME|SHOXBET|THE MOVIE CHANNEL|TMC)\b/],
    ["starz", /\b(?:STARZ|STARZ ENCORE|MOVIEPLEX)\b/],
    ["cinemax", /\b(?:CINEMAX|MOREMAX|ACTIONMAX|5STARMAX)\b/],
    ["fx", /\b(?:FX|FXX|FXM)\b/],
    ["discovery", /\b(?:DISCOVERY|TLC|ANIMAL PLANET|INVESTIGATION DISCOVERY|SCIENCE CHANNEL)\b/],
    ["disney", /\b(?:DISNEY|FREEFORM)\b/],
    ["nickelodeon", /\b(?:NICKELODEON|NICK JR|NICKTOONS|TEENNICK|NICKMUSIC)\b/],
    ["cartoon-network", /\b(?:CARTOON NETWORK|BOOMERANG)\b/],
    ["cspan", /\bC\s*SPAN\b/],
    ["cnn", /\b(?:CNN|HLN)\b/],
    ["fox-news", /\b(?:FOX NEWS|FOX BUSINESS|FOX WEATHER)\b/],
    ["nbc-news", /\b(?:MSNBC|CNBC)\b/],
    ["turner", /\b(?:TNT|TBS|TRUTV)\b/],
    ["ae-history", /\b(?:A&E|A E NETWORK|HISTORY|LIFETIME|LMN|VICE TV)\b/],
    ["hgtv-food", /\b(?:HGTV|FOOD NETWORK|MAGNOLIA NETWORK|COOKING CHANNEL|TRAVEL CHANNEL)\b/],
    ["hallmark", /\bHALLMARK\b/],
    ["mtv-viacom", /\b(?:MTV|MTV2|VH1|CMT|BET|COMEDY CENTRAL|PARAMOUNT NETWORK)\b/],
    ["nbc-universal", /\b(?:USA NETWORK|BRAVO|SYFY|E ENTERTAINMENT)\b/],
    ["univision", /\b(?:UNIVISION|UNIMAS|GALAVISION|TUDN)\b/],
    ["telemundo-cable", /\b(?:UNIVERSO|TELEMUNDO INTERNACIONAL)\b/]
  ];
  for (const [family, pattern] of rules) {
    if (pattern.test(combined)) return family;
  }
  return "";
}

export function resolveCategoryAllocation(
  meta: Record<string, unknown>,
  title: unknown = ""
): { tierId: string; range: [number, number] } | null {
  // Numbering saves the type it worked out. Only one that a person chose comes before the group, so moving a channel
  // to another group moves its number too.
  const savedCat = stripDiacritics(meta.numbering_category || "").trim().toLowerCase();
  const saved = Object.hasOwn(CATEGORY_RANGES, savedCat) ? CATEGORY_RANGES[savedCat] : null;
  if (saved && meta.numbering_category_set === true) return saved;
  const groupRaw = stripDiacritics(meta.group || "").trim().toLowerCase().replace(/\s+/g, " ");
  if (groupRaw && Object.hasOwn(CATEGORY_RANGES, groupRaw)) {
    return CATEGORY_RANGES[groupRaw];
  }
  // Substring genre matching for compound M3U groups like "US | Sports", "Cable News", "Kids TV", "VIP Movies"
  if (groupRaw) {
    if (/\b(?:sport|sports|deportes)\b/.test(groupRaw)) return CATEGORY_RANGES.sports;
    if (/\b(?:kid|kids|children|cartoon)\b/.test(groupRaw)) return CATEGORY_RANGES.kids;
    if (/\b(?:news|weather|noticias)\b/.test(groupRaw)) return CATEGORY_RANGES.news;
    if (/\b(?:premium|movie|movies|cinema|film|hbo|showtime|starz)\b/.test(groupRaw)) return CATEGORY_RANGES.premium;
    if (/\b(?:music|musica)\b/.test(groupRaw)) return CATEGORY_RANGES.music;
    if (/\b(?:latino|spanish|espanol)\b/.test(groupRaw)) return CATEGORY_RANGES.latino;
    if (/\b(?:international|internacional)\b/.test(groupRaw)) return CATEGORY_RANGES.international;
    if (/\b(?:entertainment|lifestyle|documentary|documentaries|drama|comedy|variety)\b/.test(groupRaw)) {
      return CATEGORY_RANGES.entertainment;
    }
  }
  if (saved) return saved;
  // If group was generic ("General", "USA", "Cable", or empty) but network family is known, map to its natural tier
  if (!groupRaw || ["general", "usa", "us", "cable", "national", "tv", "live tv"].includes(groupRaw)) {
    const family = inferNetworkFamily(meta, title);
    if (["espn", "fox-sports"].includes(family)) return CATEGORY_RANGES.sports;
    if (["disney", "nickelodeon", "cartoon-network"].includes(family)) return CATEGORY_RANGES.kids;
    if (["cspan", "cnn", "fox-news", "nbc-news"].includes(family)) return CATEGORY_RANGES.news;
    if (["hbo", "showtime", "starz", "cinemax"].includes(family)) return CATEGORY_RANGES.premium;
    if (["univision", "telemundo-cable"].includes(family)) return CATEGORY_RANGES.latino;
    if (family) return CATEGORY_RANGES.entertainment;
  }
  return null;
}

export interface NumberingOccupiedContext {
  usedKeys: Set<string>;
  familyNumbers: Map<string, number[]>;
  numberPlan?: NumberPlan | null;
  /** Renumbering a whole lineup: channels follow each other in order instead of joining their network's others. */
  inOrder?: boolean;
  /** The number `seatChannels` has for each channel, by id. */
  seats?: Map<string, number>;
  /** The lineup has locals of several cities (the master): they can't share the antenna numbers, so each keeps its own. */
  severalCities?: boolean;
}

/**
 * Two cities want the same antenna number (1106 Orlando, 1706 Richmond). Puerto Rico has room beside any city, and a
 * city with its own block isn't in the way of the others.
 */
function hasSeveralCities(items: Record<string, unknown>[], numberPlan?: NumberPlan | null): boolean {
  const cityOf = new Map<string, string>();
  for (const item of items) {
    const meta = channelMetadata(item);
    const city = localNumberingMarket(meta);
    const number = channelNumberOf(meta);
    if (["", "PR", "LOCAL"].includes(city) || blockForCity(numberPlan, meta, item.title) || !/^[1-9]\d{3}$/.test(number)) continue;
    const antenna = number.slice(2);
    if ((cityOf.get(antenna) ?? city) !== city) return true;
    cityOf.set(antenna, city);
  }
  return false;
}

export function buildOccupiedContext(
  items: Record<string, unknown>[],
  excludeId?: unknown,
  numberPlan?: NumberPlan | null
): NumberingOccupiedContext {
  const usedKeys = new Set<string>();
  const familyNumbers = new Map<string, number[]>();
  const skipId = excludeId != null ? String(excludeId) : null;
  for (const it of items) {
    if (skipId !== null && String(it.id) === skipId) continue;
    const meta = channelMetadata(it);
    const numStr = channelNumberOf(meta);
    const key = channelNumberKey(numStr);
    if (key) usedKeys.add(key);
    if (/^[1-9]\d{3}$/.test(numStr)) {
      const fam = inferNetworkFamily(meta, it.title);
      if (fam) {
        const list = familyNumbers.get(fam);
        const num = Number(numStr);
        if (list) list.push(num);
        else familyNumbers.set(fam, [num]);
      }
    }
  }
  return { usedKeys, familyNumbers, numberPlan, severalCities: hasSeveralCities(items, numberPlan) };
}

export function suggestFreeNumbersInRange(
  start: number,
  end: number,
  usedKeys: Set<string>,
  limit = 4,
  skipRange?: [number, number]
): string[] {
  const out: string[] = [];
  for (let n = start; n <= end && out.length < limit; n++) {
    if (skipRange && n >= skipRange[0] && n <= skipRange[1]) continue;
    const s = String(n);
    if (!usedKeys.has(s)) out.push(s);
  }
  return out;
}

function cleanTransientFields(target: Record<string, unknown>): void {
  delete target.tvgChno;
  delete target.numbering_reset;
  delete target.numbering_expected;
  delete target.numbering_title;
}

export function assignPlaylistChannelNumber(
  metadata: Record<string, unknown>,
  items: Record<string, unknown>[],
  current?: Record<string, unknown>,
  precomputedContext?: NumberingOccupiedContext
): Record<string, unknown> {
  const previous = channelMetadata(current);
  const next: Record<string, unknown> = { ...previous, ...metadata };
  const old = channelNumberOf(previous);
  const effectiveTitle = metadata.numbering_title ?? current?.title ?? "";
  const reset = metadata.numbering_reset === true;
  const expected = metadata.numbering_expected;
  cleanTransientFields(next);

  // Radio items do not use four-digit TV channel numbers
  if (next.radio === true) {
    if (!channelNumberOf(next)) delete next.tvg_chno;
    return next;
  }

  let rawMode = metadata.numbering_mode;
  if (rawMode === "preserve") {
    rawMode = undefined;
  }
  const requested = channelNumberOf(next);

  // If caller explicitly changed `tvg_chno` (e.g. inline table edit) without asking for `auto` + `reset`,
  // treat it as an intentional manual override rather than silently reverting to `old`!
  const explicitChnoProvided = Object.hasOwn(metadata, "tvg_chno") || Object.hasOwn(metadata, "tvgChno");
  if (
    explicitChnoProvided &&
    requested &&
    requested !== old &&
    !reset &&
    rawMode !== "manual" &&
    (rawMode == null || (rawMode === "auto" && previous.numbering_mode === "auto" && !Object.hasOwn(metadata, "numbering_reset")))
  ) {
    // Only promote inline edit to manual when numbering_reset wasn't part of a modal form submission
    if (!Object.hasOwn(metadata, "numbering_reset")) {
      rawMode = "manual";
      next.numbering_mode = "manual";
    }
  }

  const mode = rawMode ?? previous.numbering_mode;
  if (mode !== undefined && mode !== null && mode !== "auto" && mode !== "manual") {
    throw new Error("Invalid numbering mode.");
  }
  if (rawMode == null && previous.numbering_mode != null) {
    next.numbering_mode = previous.numbering_mode;
  }

  const ctx = precomputedContext ?? buildOccupiedContext(items, current?.id);
  const used = ctx.usedKeys;

  // Ordinary edit retaining an existing number: preserve number AND do not accidentally lock unlocked channels.
  if (
    old &&
    !reset &&
    (mode === "auto" ||
      (rawMode == null && (previous.number_locked === true || requested === old || !explicitChnoProvided)) ||
      requested === old)
  ) {
    if (expected != null && String(expected) !== old) {
      throw new Error("Invalid channel number: assignment changed since preview. Preview again before saving.");
    }
    next.tvg_chno = old;
    if (rawMode === "auto" || rawMode === "manual") {
      next.numbering_mode = rawMode;
      next.number_locked = rawMode === "manual";
    }
    return next;
  }

  // Ordinary edit on an unnumbered legacy channel where no numbering mode was explicitly requested
  if (!old && !requested && rawMode == null && current) {
    delete next.tvg_chno;
    return next;
  }

  let number = requested;
  if (mode === "auto") {
    const specialPR = detectSpecialPuertoRicoFeed(next, effectiveTitle);
    const market = specialPR ? "PR" : localNumberingMarket(next);
    const base = localBase(ctx.numberPlan);
    const cityBlock = market ? blockForCity(ctx.numberPlan, next, effectiveTitle) : null;
    if (cityBlock) {
      const found = numberInCity(cityBlock, next, effectiveTitle, used);
      if (!found) throw new Error(`Invalid local assignment: ${cityBlock.name} is full.`);
      number = String(found);
      const station = lookupLocalStation(next, effectiveTitle);
      if (specialPR || station) next.market_code ||= specialPR ? "PR" : station?.market;
      if (station) {
        next.ota_major_channel = station.major;
        if (!next.callsign) next.callsign = station.callsign;
      }
    } else if (market) {
      if (ctx.severalCities) {
        throw new Error("Invalid local assignment: this lineup has locals from several cities; type a number for this one.");
      }
      if (specialPR !== null) {
        number = String(specialPR.number - 1100 + base);
        next.market_code = "PR";
        next.numbering_station_source = specialPR.label;
        if (used.has(number)) {
          throw new Error("Invalid local assignment: reserved feed number " + number + " is already in use.");
        }
      } else {
        const subErr = detectSubchannelOrAltFeed(next, effectiveTitle);
        if (subErr) throw new Error(subErr);
        const station = lookupLocalStation(next, effectiveTitle);
        // A market that isn't in the directory: "NBC 5" says which station it is.
        const named = ctx.numberPlan && !station && !Object.hasOwn(LOCAL_STATION_DIRECTORY, market)
          ? String(effectiveTitle).match(/^\D*\b(\d{1,2})\D*$/)?.[1] : "";
        const raw = String(next.ota_major_channel ?? "").trim() || named || "";
        if (raw && (!/^\d{1,2}$/.test(raw) || Number(raw) < 1 || Number(raw) > 99)) {
          throw new Error("Invalid OTA major channel; enter 1–99 or use manual override.");
        }
        if (station && raw && Number(raw) !== station.major) {
          throw new Error(
            "Invalid local assignment: entered OTA channel conflicts with verified " +
              station.callsign +
              " virtual channel " +
              station.major +
              ". Confirm manually."
          );
        }
        if (!station && !raw) {
          throw new Error(
            "Invalid local assignment: station not found in verified directory. Enter confirmed OTA major or use manual override."
          );
        }
        const major = station?.major ?? Number(raw);
        if (market === "PR" || station?.market === "PR") {
          if (major < 1 || major > PR_PRIMARY_OTA_MAX_MAJOR) {
            throw new Error(
              "Invalid local assignment: Puerto Rico virtual channel is outside the primary 1151–1166 block; use manual override (e.g. 1170–1174)."
            );
          }
          number = String(base + 50 + major);
        } else {
          number = String(base + major);
          if (Number(number) >= base + 50 && Number(number) <= base + 74 && !ctx.numberPlan?.blocks.some((block) => block.city === "PR")) {
            throw new Error(
              `Invalid local assignment: station falls in the reserved Puerto Rico block (${base + 50}–${base + 74}); use manual override.`
            );
          }
        }
        if (station) {
          next.ota_major_channel = station.major;
          if (!next.market_code) next.market_code = station.market;
          if (!next.callsign) next.callsign = station.callsign;
          next.numbering_station_source = "RabbitEars verified directory";
        }
        if (used.has(number)) {
          throw new Error(
            "Invalid local assignment: station number " +
              number +
              " is already in use. Resolve the station collision manually."
          );
        }
      }
      const locals = ctx.numberPlan?.locals;
      if (locals && (Number(number) < locals.from || Number(number) > locals.to)) {
        throw new Error(`Invalid local assignment: ${number} is outside your numbers for locals (${locals.from}–${locals.to}).`);
      }
    } else if (ctx.numberPlan) {
      const { blocks, type } = blocksForChannel(ctx.numberPlan, next, effectiveTitle);
      if (!blocks.length) {
        throw new Error(type
          ? `Invalid automatic assignment: no block takes ${type}.`
          : "Invalid numbering category: this channel has no type. Choose one or set its number.");
      }
      const family = inferNetworkFamily(next, effectiveTitle);
      if (family && !next.network_family) next.network_family = family;
      if (type) next.numbering_category = type;
      // "Organize" has worked out a number for everyone at once, so that overlapping blocks don't starve each other.
      number = String(ctx.seats?.get(String(current?.id)) ?? "");
      for (const block of number ? [] : blocks) {
        const free = (n: number) => n >= block.from && n <= block.to && !used.has(String(n));
        const siblings = ctx.inOrder ? [] : (ctx.familyNumbers.get(family) || []).filter((n) => n >= block.from && n <= block.to);
        let found = siblings.sort((a, b) => b - a).map((n) => n + 1).find(free);
        for (let n = block.from; found === undefined && n <= block.to; n++) if (free(n)) found = n;
        if (found !== undefined) {
          number = String(found);
          break;
        }
      }
      if (!number) throw new Error(`Invalid automatic assignment: ${blocks.map((block) => block.name).join(" and ")} ${blocks.length > 1 ? "are" : "is"} full.`);
    } else {
      const allocation = resolveCategoryAllocation(next, effectiveTitle);
      if (!allocation) {
        throw new Error("Invalid numbering category: select a category or use manual override.");
      }
      const { range, tierId } = allocation;
      number = "";
      const family = inferNetworkFamily(next, effectiveTitle);
      if (family && !next.network_family) next.network_family = family;
      next.numbering_category = tierId;

      const famNums = family
        ? (ctx.familyNumbers.get(family) || []).filter((n) => n >= range[0] && n <= range[1]).sort((a, b) => a - b)
        : [];
      if (famNums.length > 0) {
        const adjacent = [...famNums.map((n) => n + 1).reverse(), ...famNums.map((n) => n - 1)];
        const candidate = adjacent.find((n) => n >= range[0] && n <= range[1] && !used.has(String(n)));
        if (candidate !== undefined) number = String(candidate);
      }
      for (let n = range[0]; !number && n <= range[1]; n++) {
        if (used.has(String(n))) continue;
        number = String(n);
        break;
      }
      if (!number) {
        throw new Error("Invalid automatic assignment: allocation is full; use manual override.");
      }
    }
  }

  if (mode === "manual" || mode === "auto") {
    if (!/^[1-9]\d{3}$/.test(number)) {
      throw new Error("Invalid channel number: enter a four-digit integer (1000–9999).");
    }
    next.numbering_mode = mode;
    next.number_locked = mode === "manual";
  }

  if (expected != null && String(expected) !== number) {
    throw new Error("Invalid channel number: availability changed since preview. Preview again before saving.");
  }
  if (number && used.has(channelNumberKey(number))) {
    throw new Error("Invalid channel number: " + number + " is already in use in this lineup.");
  }
  if (number) {
    next.tvg_chno = number;
  } else {
    delete next.tvg_chno;
  }
  return next;
}

export function assignNumberForPlaylist(
  playlist: Record<string, unknown>,
  metadata: Record<string, unknown>,
  items: Record<string, unknown>[],
  current?: Record<string, unknown>
): Record<string, unknown> {
  const policy = resolvePlaylistNumberingPolicy(playlist);
  const ctx = buildOccupiedContext(items, current?.id, playlist.number_plan as NumberPlan | null | undefined);
  if (policy === "regional") {
    return assignPlaylistChannelNumber(metadata, items, current, ctx);
  }
  const previous = channelMetadata(current);
  const nextMeta = { ...previous, ...metadata };
  if (nextMeta.radio === true) {
    cleanTransientFields(nextMeta);
    return nextMeta;
  }
  const old = channelNumberOf(previous);
  const rawMode = metadata.numbering_mode === "preserve" ? undefined : metadata.numbering_mode;
  const requested = channelNumberOf(nextMeta);
  const explicitChnoChanged =
    (Object.hasOwn(metadata, "tvg_chno") || Object.hasOwn(metadata, "tvgChno")) &&
    requested !== "" &&
    requested !== old;

  if (explicitChnoChanged && rawMode !== "auto") {
    return assignPlaylistChannelNumber({ ...metadata, numbering_mode: "manual" }, items, current);
  }

  // Curated / Manual playlists: ordinary edits and automatic resets cannot move existing channels.
  if (rawMode !== "manual" && old) {
    const next: Record<string, unknown> = { ...previous, ...metadata, tvg_chno: old };
    cleanTransientFields(next);
    next.numbering_mode = previous.numbering_mode ?? "manual";
    next.number_locked = previous.number_locked ?? true;
    return next;
  }
  if (!old && !requested && rawMode !== "manual" && rawMode !== "auto" && current) {
    const next: Record<string, unknown> = { ...previous, ...metadata };
    cleanTransientFields(next);
    delete next.tvg_chno;
    return next;
  }
  if (rawMode === "auto") {
    if (policy === "curated" && !old) {
      return assignPlaylistChannelNumber(metadata, items, current, ctx);
    }
    const label = policy === "curated" ? "curated numbering" : "manual numbering policy";
    throw new Error(`Invalid automatic assignment: this playlist uses ${label}. Select manual override.`);
  }
  return assignPlaylistChannelNumber(metadata, items, current);
}

/** Preflight batch before any writes, including duplicates within the batch. */
export function validatePlaylistNumberBatch(
  rows: Record<string, unknown>[],
  existing: Record<string, unknown>[]
): void {
  const occupied = new Set(
    existing.map((it) => channelNumberKey(channelNumberOf(channelMetadata(it)))).filter(Boolean)
  );
  for (const row of rows) {
    const key = channelNumberKey(channelNumberOf(channelMetadata(row)));
    if (!key) continue;
    if (occupied.has(key)) {
      throw new Error(
        "Invalid channel number: " +
          key +
          " is already in use (" +
          String(row.title || "channel") +
          "). Resolve the conflict before importing."
      );
    }
    occupied.add(key);
  }
}

export interface BulkMetaOverride {
  numbering_category?: string | null;
  market_code?: string | null;
  ota_major_channel?: number | string | null;
}

export interface BulkNumberingOptions {
  planMode?: BulkNumberingPlanMode;
  lockOverrides?: Record<string, boolean>;
  metaOverrides?: Record<string, BulkMetaOverride>;
  preserveExisting?: boolean;
  numberPlan?: NumberPlan | null;
}

export interface PlannedChannelNumberRow {
  id: string;
  title: string;
  group: string;
  callsign: string;
  logo: string;
  market: string;
  /** Whose locals it belongs to (`localCity`). */
  city: string;
  category: string;
  networkFamily: string;
  tierId: string;
  old: string;
  proposed: string;
  status: "change" | "unchanged" | "manual" | "protected" | "review" | "conflict";
  reason: string;
  mode: "" | "auto" | "manual";
  locked: boolean;
  isRadio: boolean;
  suggestions: string[];
  inferredMeta: Record<string, unknown>;
}

export interface TierUtilizationSummary {
  id: string;
  label: string;
  shortLabel: string;
  rangeLabel: string;
  start: number;
  end: number;
  capacity: number;
  used: number;
  changes: number;
  percentage: number;
}

function findTierIdForNumber(numStr: string): string {
  if (!/^[1-9]\d{3}$/.test(numStr)) return "";
  const n = Number(numStr);
  for (const tier of NUMBERING_TIERS) {
    if (n >= tier.start && n <= tier.end) return tier.id;
  }
  return "other";
}

type Placement = ReturnType<typeof blocksForChannel> | null;

/** The part of the plan a number counts for. `place` is null for locals. */
function findBlockId(numberPlan: NumberPlan, number: string, place: Placement, cityBlock?: NumberBlock | null): string {
  if (!/^[1-9]\d{3}$/.test(number)) return cityBlock ? cityBlock.id : place ? place.blocks[0]?.id || "" : "local";
  const n = Number(number);
  const holds = (range: { from: number; to: number }) => n >= range.from && n <= range.to;
  if (cityBlock && holds(cityBlock)) return cityBlock.id;
  if (!place) return holds(numberPlan.locals) ? "local" : "other";
  return place.blocks.find(holds)?.id || "other";
}

function suggestFromPlan(numberPlan: NumberPlan, place: Placement, usedKeys: Set<string>, cityBlock?: NumberBlock | null): string[] {
  const ranges = cityBlock ? [cityBlock] : place ? (place.blocks.length ? place.blocks : numberPlan.blocks) : [numberPlan.locals];
  return ranges.flatMap((range) => suggestFreeNumbersInRange(range.from, range.to, usedKeys, 4)).slice(0, 4);
}

function buildSuggestionsForRow(
  meta: Record<string, unknown>,
  title: string,
  usedKeys: Set<string>
): string[] {
  const market = localNumberingMarket(meta);
  if (market === "PR" || detectSpecialPuertoRicoFeed(meta, title)) {
    const prSpare = suggestFreeNumbersInRange(1170, 1174, usedKeys, 4);
    if (prSpare.length < 4 && !usedKeys.has("1150")) prSpare.unshift("1150");
    return prSpare.slice(0, 4);
  }
  if (market) {
    const localOverflow = suggestFreeNumbersInRange(1175, 1199, usedKeys, 4);
    if (localOverflow.length > 0) return localOverflow;
    return suggestFreeNumbersInRange(1101, 1149, usedKeys, 4);
  }
  const alloc = resolveCategoryAllocation(meta, title);
  if (alloc) {
    return suggestFreeNumbersInRange(alloc.range[0], alloc.range[1], usedKeys, 4);
  }
  return suggestFreeNumbersInRange(1200, 1249, usedKeys, 4);
}

export function planBulkNumbering(
  items: Record<string, unknown>[],
  overrides: Record<string, unknown> = {},
  optionsOrPreserve: BulkNumberingOptions | boolean = {}
): PlannedChannelNumberRow[] {
  const options: BulkNumberingOptions =
    typeof optionsOrPreserve === "boolean" ? { preserveExisting: optionsOrPreserve } : optionsOrPreserve;
  const planMode: BulkNumberingPlanMode = options.planMode === "missing_only" ? "missing_only" : "reorganize";
  const preserveExisting = options.preserveExisting === true;
  const lockOverrides = options.lockOverrides ?? {};
  const numberPlan = options.numberPlan ?? null;
  const metaOverrides = options.metaOverrides ?? {};

  const itemIds = new Set(items.map((it) => String(it.id)));
  for (const id of Object.keys(overrides)) {
    if (!itemIds.has(id)) throw new Error("Invalid bulk override: unknown channel.");
  }
  for (const id of Object.keys(lockOverrides)) {
    if (!itemIds.has(id)) throw new Error("Invalid lock override: unknown channel.");
  }
  for (const id of Object.keys(metaOverrides)) {
    if (!itemIds.has(id)) throw new Error("Invalid metadata override: unknown channel.");
  }

  // Classify each item upfront so verified stations always claim their OTA slots BEFORE unknown legacy channels!
  const prepared = items.map((item) => {
    const id = String(item.id);
    const title = String(item.title || "");
    const baseMeta = channelMetadata(item);
    const mOver = Object.hasOwn(metaOverrides, id) ? metaOverrides[id] : null;
    const effectiveMeta: Record<string, unknown> = { ...baseMeta };
    const extraPatch: Record<string, unknown> = {};
    if (mOver && typeof mOver === "object") {
      if (mOver.numbering_category !== undefined) {
        if (mOver.numbering_category) {
          effectiveMeta.numbering_category = mOver.numbering_category;
          extraPatch.numbering_category = mOver.numbering_category;
          effectiveMeta.numbering_category_set = extraPatch.numbering_category_set = true;
        } else {
          delete effectiveMeta.numbering_category;
          delete effectiveMeta.numbering_category_set;
        }
      }
      if (mOver.market_code !== undefined) {
        if (mOver.market_code) {
          effectiveMeta.market_code = mOver.market_code;
          extraPatch.market_code = mOver.market_code;
        } else {
          delete effectiveMeta.market_code;
        }
      }
      if (mOver.ota_major_channel !== undefined) {
        if (mOver.ota_major_channel !== null && String(mOver.ota_major_channel).trim() !== "") {
          effectiveMeta.ota_major_channel = Number(mOver.ota_major_channel);
          extraPatch.ota_major_channel = Number(mOver.ota_major_channel);
        } else {
          delete effectiveMeta.ota_major_channel;
        }
      }
    }

    const old = channelNumberOf(effectiveMeta);
    const isRadio = effectiveMeta.radio === true;
    const defaultLocked = effectiveMeta.number_locked === true || effectiveMeta.numbering_mode === "manual";
    const effectiveLocked = Object.hasOwn(lockOverrides, id) ? Boolean(lockOverrides[id]) : defaultLocked;

    const specialPR = !isRadio ? detectSpecialPuertoRicoFeed(effectiveMeta, title) : null;
    const market = specialPR ? "PR" : localNumberingMarket(effectiveMeta);
    const subErr = !isRadio && market && !specialPR ? detectSubchannelOrAltFeed(effectiveMeta, title) : null;
    const station = !isRadio && market && !specialPR && !subErr ? lookupLocalStation(effectiveMeta, title) : null;
    const hasExplicitOta = !isRadio && market && !subErr && /^\d{1,2}$/.test(String(effectiveMeta.ota_major_channel ?? "").trim());
    const isVerifiedLocal = Boolean(specialPR || station || hasExplicitOta);
    const place = numberPlan && !market ? blocksForChannel(numberPlan, effectiveMeta, title) : null;

    const cityBlock = !isRadio && market ? blockForCity(numberPlan, effectiveMeta, title) : null;
    const key = channelNameKey(title);
    const listed = cityBlock && !cityBlock.antenna ? cityBlock.picks.findIndex((name) => channelNameKey(name) === key) : -1;

    return {
      place,
      cityBlock,
      // Within its city, the ones that were put first come first.
      pick: cityBlock ? (listed < 0 ? Infinity : listed) : place?.pick ?? -1,
      item,
      id,
      title,
      effectiveMeta,
      extraPatch,
      old,
      isRadio,
      defaultLocked,
      effectiveLocked,
      market,
      isVerifiedLocal,
      station
    };
  });

  // Sort: (0) Verified locals already in 11XX, (1) Verified locals migrating into 11XX,
  //       (2) National channels already in 1200-1899, (3) Remaining national channels, (4) Unverified locals
  prepared.sort((a, b) => {
    const rank = (p: typeof prepared[number]) => {
      // A city with its own block: antenna numbers first, then whoever fills the gaps.
      if (p.cityBlock) {
        if (!p.cityBlock.antenna) return 1.5;
        const channel = antennaChannel(p.effectiveMeta, p.title);
        // Of two on the same antenna number, the one that has it keeps it.
        return !channel ? 2.5 : Number(p.old) === Math.floor(p.cityBlock.from / 10) * 10 + channel ? 1.4 : 1.5;
      }
      if (p.isVerifiedLocal) return /^11\d{2}$/.test(p.old) ? 0 : 1;
      // With a plan: locals, then channels it has no place for (they keep their number), hand-picked ones, the rest.
      if (numberPlan) return p.market ? 2 : !p.place?.blocks.length ? 3 : p.place.pick >= 0 ? 4 : 5;
      if (!p.market) return /^[1-9]\d{3}$/.test(p.old) ? 2 : 3;
      return 4;
    };
    return rank(a) - rank(b) || (a.pick === b.pick ? 0 : a.pick - b.pick) || comparePlaylistItemsByChannelNumber(a.item, b.item);
  });

  type WorkingRow = {
    prep: typeof prepared[number];
    id: string;
    title: string;
    old: string;
    proposed: string;
    status: PlannedChannelNumberRow["status"] | "pending";
    reason: string;
    mode: "" | "auto" | "manual";
    locked: boolean;
    inferredMeta: Record<string, unknown>;
  };

  const rows: WorkingRow[] = prepared.map((prep) => ({
    prep,
    id: prep.id,
    title: prep.title,
    old: prep.old,
    proposed: prep.old,
    status: "pending",
    reason: "",
    mode: "",
    locked: prep.effectiveLocked,
    inferredMeta: { ...prep.extraPatch }
  }));

  const ctx: NumberingOccupiedContext = {
    usedKeys: new Set<string>(),
    familyNumbers: new Map<string, number[]>(),
    numberPlan,
    inOrder: planMode === "reorganize",
    severalCities: hasSeveralCities(items, numberPlan)
  };
  const inLocals = (number: string, cityBlock?: NumberBlock | null) => cityBlock
    ? Number(number) >= cityBlock.from && Number(number) <= cityBlock.to
    : numberPlan
    ? /^\d{4}$/.test(number) && Number(number) >= numberPlan.locals.from && Number(number) <= numberPlan.locals.to
    : /^11\d{2}$/.test(number);
  const claim = (row: WorkingRow) => {
    const key = channelNumberKey(row.proposed);
    if (key) ctx.usedKeys.add(key);
    if (/^[1-9]\d{3}$/.test(row.proposed)) {
      const fam = inferNetworkFamily({ ...row.prep.effectiveMeta, ...row.inferredMeta }, row.title);
      if (fam) {
        const list = ctx.familyNumbers.get(fam);
        const num = Number(row.proposed);
        if (list) list.push(num);
        else ctx.familyNumbers.set(fam, [num]);
      }
    }
  };

  // Phase 1: Preserve existing curated numbers (if enabled), manual overrides, Radio, Locked/Protected channels, and existing valid numbers in `missing_only` mode
  for (const row of rows) {
    const { prep } = row;
    if (preserveExisting && row.old) {
      if (Object.hasOwn(overrides, row.id)) {
        throw new Error("Invalid bulk override: edit an existing main playlist number individually.");
      }
      row.status = "protected";
      row.reason = "Existing main playlist number";
      row.locked = true;
      claim(row);
      continue;
    }
    if (Object.hasOwn(overrides, row.id)) {
      const n = String(overrides[row.id] ?? "").trim();
      if (prep.isRadio || !/^[1-9]\d{3}$/.test(n)) {
        throw new Error("Invalid bulk override for " + row.title + ": enter a four-digit number (1000–9999).");
      }
      row.proposed = n;
      row.status = "manual";
      row.mode = "manual";
      row.locked = true;
      claim(row);
    } else if (prep.isRadio) {
      row.status = "protected";
      row.reason = "Radio stream (excluded from TV numbering)";
      row.locked = false;
      claim(row);
    } else if (prep.effectiveLocked) {
      row.status = "protected";
      row.mode = "manual";
      row.locked = true;
      row.reason =
        prep.market && !inLocals(row.old, prep.cityBlock)
          ? `Manual lock outside local tier; unlock or override to move into ${prep.cityBlock ? `${prep.cityBlock.from}–${prep.cityBlock.to}` : numberPlan ? `${numberPlan.locals.from}–${numberPlan.locals.to}` : "1100–1199"}`
          : "Manual lock";
      claim(row);
    } else if (ctx.severalCities && prep.market && !prep.cityBlock && row.old) {
      row.status = "unchanged";
      row.reason = "Local channel, keeps its number";
      claim(row);
    } else if (planMode === "missing_only" && /^[1-9]\d{3}$/.test(row.old) && !ctx.usedKeys.has(channelNumberKey(row.old))) {
      row.proposed = row.old;
      row.status = "unchanged";
      row.mode = (prep.effectiveMeta.numbering_mode === "auto" ? "auto" : "") as "" | "auto";
      row.reason = "Existing 4-digit number preserved (Missing Only mode)";
      claim(row);
    }
  }

  // Phase 2: Deterministic Verified Locals & National Auto-Assignment (O(N log N))
  const reviewQueue: WorkingRow[] = [];
  let spilled = new Set<string>();
  for (const row of rows) {
    if (row.status !== "pending") continue;
    const { prep } = row;
    // Locals and channels that keep their number come first in the order, so by now theirs are taken.
    if (ctx.inOrder && !ctx.seats && prep.place?.blocks.length) {
      const waiting = rows.filter((r) => r.status === "pending" && r.prep.place?.blocks.length);
      const seating = seatChannels(waiting.map((r) => ({ id: r.id, blocks: r.prep.place!.blocks })), ctx.usedKeys);
      ctx.seats = seating.seats;
      spilled = seating.spilled;
    }
    try {
      const assigned = assignPlaylistChannelNumber(
        {
          ...prep.effectiveMeta,
          numbering_mode: "auto",
          numbering_reset: true,
          numbering_expected: null,
          numbering_title: row.title
        },
        [],
        prep.item,
        ctx
      );
      row.proposed = channelNumberOf(assigned);
      row.mode = "auto";
      row.locked = false;
      row.status = row.old === row.proposed ? "unchanged" : "change";
      if (spilled.has(row.id)) row.reason = `${prep.place!.blocks[0].name} is full, so it takes the next free number. Give it more room under Numbers.`;
      if (prep.defaultLocked && !prep.effectiveLocked && row.status === "unchanged") {
        // Explicit unlock persisted even when number stays same
        row.mode = "auto";
      }
      for (const k of ["ota_major_channel", "market_code", "callsign", "numbering_category", "network_family", "numbering_station_source"]) {
        if (assigned[k] !== undefined && assigned[k] !== null && assigned[k] !== "") {
          row.inferredMeta[k] = assigned[k];
        }
      }
      claim(row);
    } catch (error) {
      row.reason = error instanceof Error ? error.message : String(error);
      if (numberPlan && row.old && !ctx.usedKeys.has(channelNumberKey(row.old))) {
        // Nothing may fill this number behind its back. A local that is already among the locals is fine as it is.
        const settled = prep.market && inLocals(row.old, prep.cityBlock);
        row.status = settled ? "unchanged" : "review";
        if (settled) row.reason = "Local channel, keeps its number";
        claim(row);
        continue;
      }
      reviewQueue.push(row);
    }
  }

  // Phase 3: Unresolved review rows — retain old number ONLY if not already claimed by a verified/assigned channel
  for (const row of reviewQueue) {
    const oldKey = channelNumberKey(row.old);
    if (oldKey && ctx.usedKeys.has(oldKey)) {
      row.proposed = row.old;
      row.status = "conflict";
      row.reason = `Current number ${row.old} is claimed by another channel (${row.reason.replace(/^Invalid (?:local|automatic) assignment:\s*/i, "")})`;
    } else {
      row.proposed = row.old;
      row.status = "review";
      if (oldKey) ctx.usedKeys.add(oldKey);
    }
  }

  // Phase 4: Final duplicate sweep across all proposed numbers (catches duplicate manual overrides or locked collisions)
  const seen = new Map<string, WorkingRow[]>();
  for (const row of rows) {
    const key = channelNumberKey(row.proposed);
    if (!key) continue;
    const matches = seen.get(key) || [];
    matches.push(row);
    seen.set(key, matches);
  }
  for (const matches of seen.values()) {
    if (matches.length > 1) {
      // The one without a place has the problem, not the one that got this number by the rules.
      const stuck = matches.filter((row) => row.status === "conflict");
      const fine = matches.filter((row) => row.status !== "conflict");
      for (const row of stuck.length && fine.length === 1 ? stuck : matches) {
        const others = matches.filter((m) => m.id !== row.id).map((m) => m.title).slice(0, 2).join(", ");
        row.status = "conflict";
        if (!row.reason || !row.reason.includes("claimed")) {
          row.reason = `Duplicate proposed number ${row.proposed} (collides with ${others})`;
        }
      }
    }
  }

  return rows
    .map((row): PlannedChannelNumberRow => {
      const meta = { ...row.prep.effectiveMeta, ...row.inferredMeta };
      const callsign = String(meta.callsign || row.prep.station?.callsign || "").trim();
      const market = localNumberingMarket(meta) || String(row.prep.station?.market || "");
      const alloc = !market ? resolveCategoryAllocation(meta, row.title) : null;
      const category = market ? "local" : (alloc?.tierId || String(meta.numbering_category || ""));
      const networkFamily = inferNetworkFamily(meta, row.title);
      const suggestions =
        row.status === "review" || row.status === "conflict"
          ? numberPlan
            ? suggestFromPlan(numberPlan, market ? null : row.prep.place, ctx.usedKeys, row.prep.cityBlock)
            : buildSuggestionsForRow(meta, row.title, ctx.usedKeys)
          : [];
      return {
        id: row.id,
        title: row.title,
        group: String(meta.group || ""),
        callsign,
        logo: String(meta.tvg_logo || ""),
        market: market === "LOCAL" ? "" : market,
        city: market ? localCity(meta, row.title) : "",
        category,
        networkFamily,
        tierId: numberPlan
          ? findBlockId(numberPlan, row.proposed, market ? null : row.prep.place, row.prep.cityBlock)
          : findTierIdForNumber(row.proposed) || category || "",
        old: row.old,
        proposed: row.proposed,
        status: row.status as PlannedChannelNumberRow["status"],
        reason: row.reason,
        mode: row.mode,
        locked: row.locked,
        isRadio: row.prep.isRadio,
        suggestions,
        inferredMeta: row.inferredMeta
      };
    })
    .sort(
      (a, b) =>
        (Number(a.proposed) || Infinity) - (Number(b.proposed) || Infinity) ||
        a.title.localeCompare(b.title)
    );
}

export function summarizeTierUtilization(plan: PlannedChannelNumberRow[], numberPlan?: NumberPlan | null): TierUtilizationSummary[] {
  if (numberPlan) {
    const parts = [{ id: "local", name: "Locals", ...numberPlan.locals }, ...numberPlan.blocks];
    return parts.map(({ id, name, from, to }) => {
      const inside = plan.filter((row) => /^[1-9]\d{3}$/.test(row.proposed) && Number(row.proposed) >= from && Number(row.proposed) <= to);
      const own = inside.filter((row) => row.tierId === id);
      // Numbers other channels hold are not free for a block. Locals come before everyone.
      const capacity = to - from + 1 - (id === "local" ? 0 : inside.length - own.length);
      return {
        id, label: name, shortLabel: name, rangeLabel: `${from}–${to}`, start: from, end: to, capacity,
        used: own.length,
        changes: own.filter((row) => row.old !== row.proposed).length,
        percentage: capacity > 0 ? Math.min(100, Math.round((own.length / capacity) * 100)) : 100
      };
    });
  }
  return NUMBERING_TIERS.map((tier) => {
    let used = 0;
    let changes = 0;
    for (const row of plan) {
      if (!/^[1-9]\d{3}$/.test(row.proposed)) continue;
      const n = Number(row.proposed);
      if (n >= tier.start && n <= tier.end) {
        used++;
        if (row.old !== row.proposed) changes++;
      }
    }
    const capacity = tier.end - tier.start + 1;
    return {
      id: tier.id,
      label: tier.label,
      shortLabel: tier.shortLabel,
      rangeLabel: `${tier.start}–${tier.end}`,
      start: tier.start,
      end: tier.end,
      capacity,
      used,
      changes,
      percentage: Math.min(100, Math.round((used / capacity) * 100))
    };
  });
}

/**
 * Safely prepares imported or Channel Pool items according to target playlist policy:
 * - Never aborts an entire batch due to an unmapped group or colliding provider number.
 * - Optionally clears colliding secondary numbers and auto-assigns missing numbers on regional playlists.
 */
export function prepareBatchChannelNumbers(
  rows: Record<string, unknown>[],
  existing: Record<string, unknown>[],
  options: {
    policy: PlaylistNumberingPolicy;
    autoNumberMissing?: boolean;
    stripProviderCollisions?: boolean;
    isExternalPoolSource?: (row: Record<string, unknown>) => boolean;
    numberPlan?: NumberPlan | null;
  }
): { autoNumbered: number; clearedCollisions: number; needsReview: number } {
  const ctx: NumberingOccupiedContext = buildOccupiedContext(existing, null, options.numberPlan);
  let autoNumbered = 0;
  let clearedCollisions = 0;
  let needsReview = 0;

  // First pass: validate or sanitize existing numbers on incoming rows
  for (const row of rows) {
    const meta = channelMetadata(row);
    if (meta.radio === true) continue;
    const rawNum = channelNumberOf(meta);
    if (!rawNum) continue;

    const isExternal = options.isExternalPoolSource ? options.isExternalPoolSource(row) : false;
    const key = channelNumberKey(rawNum);

    // External Big Source M3U entries frequently carry arbitrary provider numbers (1, 2, 50421);
    // strip non-4-digit external numbers when autoNumberMissing is requested, or strip any collision when stripProviderCollisions is enabled.
    const invalidExternal = isExternal && options.autoNumberMissing && !/^[1-9]\d{3}$/.test(rawNum);
    if (invalidExternal || (options.stripProviderCollisions && key && ctx.usedKeys.has(key))) {
      delete meta.tvg_chno;
      delete meta.tvgChno;
      row.metadata = meta;
      clearedCollisions++;
      continue;
    }

    if (key && !ctx.usedKeys.has(key)) {
      ctx.usedKeys.add(key);
      if (/^[1-9]\d{3}$/.test(rawNum)) {
        const fam = inferNetworkFamily(meta, row.title);
        if (fam) {
          const list = ctx.familyNumbers.get(fam);
          if (list) list.push(Number(rawNum));
          else ctx.familyNumbers.set(fam, [Number(rawNum)]);
        }
      }
    }
  }

  // Second pass: auto-number missing channels when requested on a regional playlist
  if (options.autoNumberMissing && options.policy === "regional") {
    for (const row of rows) {
      const meta = channelMetadata(row);
      if (meta.radio === true || channelNumberOf(meta)) continue;
      try {
        const assigned = assignPlaylistChannelNumber(
          { ...meta, numbering_mode: "auto", numbering_title: row.title },
          [],
          undefined,
          ctx
        );
        row.metadata = assigned;
        const numStr = channelNumberOf(assigned);
        const key = channelNumberKey(numStr);
        if (key) ctx.usedKeys.add(key);
        if (/^[1-9]\d{3}$/.test(numStr)) {
          const fam = inferNetworkFamily(assigned, row.title);
          if (fam) {
            const list = ctx.familyNumbers.get(fam);
            if (list) list.push(Number(numStr));
            else ctx.familyNumbers.set(fam, [Number(numStr)]);
          }
        }
        autoNumbered++;
      } catch {
        // Leave unnumbered for review in the Auto Number modal rather than aborting the whole import!
        needsReview++;
      }
    }
  }

  return { autoNumbered, clearedCollisions, needsReview };
}
