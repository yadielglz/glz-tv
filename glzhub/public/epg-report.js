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
    summary: `Published ${published.length} of ${plural(results.length, "playlist")}.` +
      (missing > 0 ? ` ${plural(missing, "channel")} without listings.` : allKnown ? " Every channel has listings." : ""),
    lines
  };
}
