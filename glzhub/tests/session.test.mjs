import { test } from 'node:test';
import assert from 'node:assert/strict';
import { createSession } from '../public/session.js';

const NOW = 1_800_000_000_000;
const login = (n, minutes) => ({ access_token: `a${n}`, refresh_token: `r${n}`, expires_at: NOW / 1000 + minutes * 60, user: { email: 'x' } });
function setup(stored, answer) {
  const data = new Map(stored ? [['glzhub_session', JSON.stringify(stored)]] : []);
  const calls = [];
  const storage = { getItem: (k) => data.get(k) ?? null, setItem: (k, v) => data.set(k, v), removeItem: (k) => data.delete(k) };
  const session = createSession({ storage, now: () => NOW, post: async (path, body) => {
    calls.push(body.refresh_token);
    await new Promise((done) => setTimeout(done, 1));
    if (answer instanceof Error) throw answer;
    return new Response(JSON.stringify(answer.body || {}), { status: answer.status || 200 });
  } });
  return { session, calls, saved: () => JSON.parse(data.get('glzhub_session') || 'null'), storage };
}

test('a login that ran out is renewed once, however many requests wait for it', async () => {
  const { session, calls, saved } = setup(login(1, -600), { body: login(2, 60) });
  assert.ok(session.restore(), 'still signed in after days away');
  assert.deepEqual(await Promise.all([session.token(), session.token(), session.token()]), ['a2', 'a2', 'a2']);
  assert.deepEqual(calls, ['r1']);
  assert.equal(saved().refresh_token, 'r2', 'the next renewal needs the new key');
  assert.equal(await session.token(), 'a2');
  assert.equal(calls.length, 1, 'a good login is left alone');
});

test('only a refused renewal signs out, not a bad connection', async () => {
  for (const answer of [new TypeError('offline'), { status: 503 }, { status: 429 }]) {
    const { session, saved } = setup(login(1, -5), answer);
    session.restore();
    await assert.rejects(session.token());
    assert.equal(saved().refresh_token, 'r1');
    assert.ok(session.value);
  }
  const { session, saved } = setup(login(1, -5), { status: 400 });
  session.restore();
  assert.equal(await session.token(), '');
  assert.equal(saved(), null);
});

test('another tab that renewed first is followed, and a refused request gets one new login', async () => {
  const { session, calls, storage } = setup(login(1, -5), { body: login(3, 60) });
  session.restore();
  storage.setItem('glzhub_session', JSON.stringify(login(2, 60)));
  assert.equal(await session.token(), 'a2');
  assert.deepEqual(calls, [], 'its key is used up, so it is not sent again');
  assert.equal(await session.retoken('a2'), 'a3');
  assert.equal(await session.retoken('a2'), 'a3');
  assert.deepEqual(calls, ['r2']);
});
