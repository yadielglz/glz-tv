/** What "Publish All EPGs" tells the operator when it's done: every playlist that failed and why, and channels left without listings. */
const NAMES_SHOWN = 8;
const plural = (n, word) => `${n} ${word}${n === 1 ? "" : "s"}`;

/**
 * @param {{title: string, error?: string, matched?: number, total?: number, unmatched?: string[],
 *   failedSources?: string[], unsavedMatches?: number, pushError?: string}[]} results one per playlist
 */
export function epgPublishReport(results) {
  const failed = results.filter((r) => r.error);
  const published = results.filter((r) => !r.error);
  const sum = (key) => published.reduce((n, r) => n + (r[key] || 0), 0);
  const missing = sum("total") - sum("matched");
  // Guides built on the server come without channel names, and their count includes matches that have no listings.
  const allKnown = published.length > 0 && published.every((r) => r.unmatched);
  const lines = failed.map((r) => `${r.title}: not updated. ${r.error}`);
  for (const r of published) {
    if (r.pushError) lines.push(`${r.title}: published, but its TVs weren't told to refresh. ${r.pushError}`);
    if (r.unsavedMatches) lines.push(`${r.title}: published, but ${r.unsavedMatches} channel ${r.unsavedMatches === 1 ? "match" : "matches"} couldn't be saved.`);
    const gap = (r.total || 0) - (r.matched || 0);
    if (gap > 0) {
      const names = r.unmatched || [];
      const more = gap - Math.min(names.length, NAMES_SHOWN);
      const list = names.slice(0, NAMES_SHOWN).join(", ") + (names.length && more > 0 ? ` and ${more} more` : "");
      lines.push(`${r.title}: ${gap} of ${plural(r.total, "channel")} without listings${list ? `: ${list}` : ""}`);
    }
  }
  const sources = [...new Set(results.flatMap((r) => r.failedSources || []))];
  if (sources.length) lines.push(`Sources that couldn't be read: ${sources.join(", ")}`);
  return {
    ok: published.length > 0 && !failed.length,
    summary: `Published ${published.length} of ${plural(results.length, "lineup")}.` +
      (missing > 0 ? ` ${plural(missing, "channel")} without listings.` : allKnown ? " Every channel has listings." : ""),
    lines
  };
}

/**
 * Ids (lower case) of the channels that still have something to show in an XMLTV text. Read with a pattern,
 * not a parser: a guide holds tens of thousands of programmes and the page reads one per lineup.
 */
export function channelsWithListings(xml, now = Date.now()) {
  const current = new Date(now).toISOString().replace(/\D/g, "").slice(0, 14);
  const ids = new Set();
  for (const [tag] of xml.matchAll(/<programme\b[^>]*>/g)) {
    const id = tag.match(/\bchannel="([^"]*)"/)?.[1];
    const [, stop, zone] = tag.match(/\bstop="(\d{14})\s*([^"]*)"/) || [];
    // Published guides are in UTC. A stop time in another zone counts as current.
    if (id && (!stop || !/^(|Z|\+0000)$/.test(zone) || stop > current)) ids.add(id.replaceAll("&amp;", "&").toLowerCase());
  }
  return ids;
}

/** Several schedules on top of each other on one channel; same rule as in src/roku-guide.ts. */
export function isStackedSchedule(spans) {
  let end = 0;
  let overlaps = 0;
  for (const span of [...spans].sort((a, b) => a.start - b.start)) {
    if (end - span.start > 5 * 60_000) overlaps++;
    end = Math.max(end, span.stop);
  }
  return overlaps > spans.length * 0.1;
}
