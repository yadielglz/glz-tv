/**
 * Channels without a guide (codename gemelo): which channel of the guide sources is the same one under another ID.
 * Only a name that says exactly the same counts as clear. Everything else is for a person to pick, because a wrong
 * guide is worse than none: nobody notices it.
 */
const NOISE = new Set(["hd", "sd", "fhd", "uhd", "4k", "hevc", "raw", "east", "eastern", "feed", "tv", "channel", "network", "canal", "the"]);
const COUNTRIES = new Set(["us", "usa", "uk", "ca", "pr", "mx", "es", "ec", "sv", "ar", "cl", "co", "pe", "pa", "lat", "latam", "de", "fr", "it", "pt", "br", "au", "nz"]);
/** Every city has its own, so the same name proves nothing. */
const BROADCAST = new Set(["abc", "cbs", "nbc", "fox", "cw", "pbs", "ion", "telemundo", "univision", "unimas", "mynetwork", "my", "local"]);
const MAX_OPTIONS = 3;
const MIN_SCORE = 0.4;

const ID_TAIL = /\.(us|usa|uk|ca|pr|mx|es|ec|sv|ar|cl|co|pe|pa|lat|latam|de|fr|it|pt|br|au|nz)(?:_?[a-z]*\d*)?$/i;
const countryOf = (id) => (ID_TAIL.exec(id)?.[1] || "").toLowerCase().replace("usa", "us").replace(/^lat(am)?$/, "");

function words(value, isId = false) {
  const text = (isId ? String(value || "").replace(ID_TAIL, "") : String(value || ""))
    .normalize("NFD").replace(/[\u0300-\u036f]/g, "")
    .replace(/\+/g, " plus ").replace(/&/g, "")
    .replace(/([a-z])([A-Z])/g, "$1 $2").toLowerCase();
  const all = text.split(/[^a-z0-9]+/).filter(Boolean);
  const kept = all.filter((word) => !NOISE.has(word) && !COUNTRIES.has(word));
  return kept.length ? kept : all;
}

/** "nesn" in "NESN+ New England Sports Network Plus" is only the name's initials. "plus" is there twice, once as "+". */
function withoutInitials(list, raw) {
  const spelled = String(raw || "").normalize("NFD").replace(/[\u0300-\u036f]/g, "").toLowerCase().split(/[^a-z0-9]+/).filter(Boolean);
  const initials = (word) => word.length > 2 && spelled.some((_, i) => spelled.slice(i, i + word.length).map((w) => w[0]).join("") === word && !spelled.slice(i, i + word.length).includes(word));
  return list.filter((word) => !initials(word));
}

const sameWords = (a, b) => {
  const left = new Set(a);
  const right = new Set(b);
  return left.size > 0 && left.size === right.size && [...left].every((word) => right.has(word));
};

/** How much of both names is shared, rare words counting more. "xh.gc" and "XHGC" are the same word. */
function shared(mine, theirs, weight) {
  const left = [...new Set(theirs)];
  const total = (list) => list.reduce((sum, word) => sum + weight(word), 0);
  let common = 0;
  let extra = 0;
  for (let i = 0; i < mine.length;) {
    let step = 0;
    for (let size = Math.min(3, mine.length - i); size > 0 && !step; size--) {
      const at = left.indexOf(mine.slice(i, i + size).join(""));
      if (at < 0) continue;
      common += weight(left[at]);
      left.splice(at, 1);
      step = size;
    }
    if (!step) { extra += weight(mine[i]); step = 1; }
    i += step;
  }
  return common ? common / (common + 0.6 * extra + 0.4 * total(left)) : 0;
}

/**
 * @param {{ title: string, metadata?: object }[]} items channels without listings
 * @param {{ id: string, names: string[], now: string, source: string }[]} guide every channel of the sources that has listings
 * @returns {Map<object, { clear: object | null, options: object[] }>}
 */
export function findTwins(items, guide) {
  const entries = guide.map((channel) => ({ channel, country: countryOf(channel.id), forms: [words(channel.id, true), ...channel.names.map((name) => words(name))] }));
  const seen = new Map();
  for (const { forms } of entries) for (const word of new Set(forms.flat())) seen.set(word, (seen.get(word) || 0) + 1);
  const weight = (word) => Math.log(1 + (entries.length + 1) / ((seen.get(word) || 0) + 1));

  return new Map(items.map((item) => {
    const meta = item.metadata || {};
    const id = String(meta.tvg_id || "");
    const declined = new Set((meta.guide_declined || []).map((value) => String(value).toLowerCase()));
    const title = words(item.title);
    const mine = countryOf(id);
    const forms = [title, words(id, true)].filter((form) => form.length);
    const west = /\b(west|pacific)\b/i.test(`${item.title} ${id}`);
    const local = Boolean(meta.market_code) || /^local\b/i.test(meta.group || "") || BROADCAST.has(title[0]);
    const ranked = [];
    // After "None of these", only something closer than what was turned down is worth asking about.
    let turnedDown = 0;
    for (const { channel, country, forms: theirs } of entries) {
      const abroad = mine && country && country !== mine;
      const score = Math.max(...forms.flatMap((form) => theirs.map((other) => shared(form, other, weight)))) * (abroad ? 0.75 : 1);
      if (score < MIN_SCORE) continue;
      if (declined.has(channel.id.toLowerCase())) { turnedDown = Math.max(turnedDown, score); continue; }
      const clear = !local && (country === mine || (!mine && country === "us")) &&
        west === /\b(west|pacific)\b/i.test(`${channel.id} ${channel.names.join(" ")}`) &&
        channel.names.some((name) => sameWords(title, words(name)) || sameWords(title, withoutInitials(words(name), name)));
      ranked.push({ ...channel, score, clear });
    }
    const open = ranked.filter((option) => option.score > turnedDown);
    open.sort((a, b) => Number(b.clear) - Number(a.clear) || b.score - a.score);
    // The same channel in two sources, or in HD and SD, is one choice.
    const options = [];
    for (const option of open) {
      const key = words(option.names[0] || option.id).join("") + (/\b(west|pacific)\b/i.test(`${option.id} ${option.names[0]}`) ? "west" : "");
      if (options.length < MAX_OPTIONS && !options.some((other) => other.key === key) && option.score >= open[0].score * 0.7) options.push({ ...option, key });
    }
    const clear = options.filter((option) => option.clear);
    return [item, { clear: clear.length === 1 ? clear[0] : null, options }];
  }));
}

const entities = { amp: "&", lt: "<", gt: ">", quot: '"', apos: "'" };
export const plainXml = (text) => String(text || "").replace(/&(?:#(\d+)|#x([0-9a-f]+)|(amp|lt|gt|quot|apos));/gi,
  (_, dec, hex, name) => name ? entities[name.toLowerCase()] : String.fromCodePoint(Math.min(0x10ffff, dec ? Number(dec) : parseInt(hex, 16))));

const attribute = (tag, name) => plainXml(new RegExp(`\\s${name}=(?:"([^"]*)"|'([^']*)')`).exec(tag)?.slice(1).find((v) => v !== undefined));

/** Reads an XMLTV file as it arrives: every channel with its names, what is on now, and when its programmes are. */
export function guideReader(stampMs, now = Date.now()) {
  const channels = new Map();
  let rest = "";
  const read = (block) => {
    const tag = block.slice(0, block.indexOf(">") + 1);
    if (block.startsWith("<channel")) {
      const id = attribute(tag, "id");
      if (!id) return;
      const names = [...block.matchAll(/<display-name\b[^>]*>([^<]*)</g)].map((m) => plainXml(m[1]).trim()).filter(Boolean);
      const known = channels.get(id);
      if (known) known.names.push(...names);
      else channels.set(id, { id, names, now: "", spans: [] });
      return;
    }
    const id = attribute(tag, "channel");
    const start = stampMs(attribute(tag, "start"));
    const stop = stampMs(attribute(tag, "stop"));
    if (!id || !start || stop <= now) return;
    if (!channels.has(id)) channels.set(id, { id, names: [], now: "", spans: [] });
    const channel = channels.get(id);
    channel.spans.push({ start, stop });
    if (start <= now) channel.now = plainXml(/<title\b[^>]*>([^<]*)</.exec(block)?.[1]).trim();
  };
  return {
    push(text) {
      rest += text;
      let done = 0;
      for (const match of rest.matchAll(/<(channel|programme)\b[\s\S]*?<\/\1>/g)) {
        read(match[0]);
        done = match.index + match[0].length;
      }
      rest = rest.slice(done);
    },
    /** Channels that have something to show, without the ones with several schedules on top of each other. */
    channels: (isStacked) => [...channels.values()].filter((c) => c.spans.length && !isStacked(c.spans)).map(({ id, names, now: title }) => ({ id, names, now: title }))
  };
}
