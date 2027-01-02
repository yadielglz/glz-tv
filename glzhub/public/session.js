/**
 * Staying signed in. A login is good for an hour; with its renewal key it can be swapped for a new one at any time.
 * The key works once, so only one renewal runs at a time, also across tabs. No page in here, so it can be tested.
 */
const KEY = "glzhub_session";

export function createSession({ storage, post, now = () => Date.now(), lock = (run) => run() }) {
  let current = null;
  let renewing = null;
  const read = () => {
    try { return JSON.parse(storage.getItem(KEY)) || null; } catch { return null; }
  };
  const isFresh = (session) => Boolean(session?.access_token) && session.expires_at * 1000 - now() > 60_000;
  const save = (session) => {
    current = session;
    if (session) storage.setItem(KEY, JSON.stringify(session));
    else storage.removeItem(KEY);
    return session;
  };

  /** A new login for `used`. Null when the server refuses it: signed out. Throws when it can't be reached: still signed in. */
  async function renew(used) {
    const stored = read();
    // Another tab was first, or signed out.
    if (!stored) return save(null);
    if (stored.access_token !== used && isFresh(stored)) return (current = stored);
    if (!stored.refresh_token) return save(null);
    const response = await post("token?grant_type=refresh_token", { refresh_token: stored.refresh_token });
    if (response.ok) {
      const next = await response.json();
      return save({ ...next, expires_at: next.expires_at || Math.floor(now() / 1000) + Number(next.expires_in || 3600) });
    }
    if ([400, 401, 403].includes(response.status)) return save(null);
    throw new Error("Could not reach the login service. Try again in a moment.");
  }
  const renewOnce = (used) => (renewing ||= Promise.resolve(lock(() => renew(used))).finally(() => { renewing = null; }));

  return {
    restore() {
      const stored = read();
      return (current = stored?.refresh_token || isFresh(stored) ? stored : null);
    },
    /** What the storage says now: another tab may have renewed or signed out. */
    reread: () => (current = read()),
    save,
    /** The login to send, renewed when it is about to run out. Empty when signed out. */
    async token() {
      if (!current) return "";
      if (!isFresh(current)) await renewOnce(current.access_token);
      return current?.access_token || "";
    },
    /** After a refused request: a token worth a second try, or "" when really signed out. */
    async retoken(used) {
      if (!current) return "";
      if (current.access_token === used) await renewOnce(used);
      return current?.access_token || "";
    },
    get value() { return current; }
  };
}
