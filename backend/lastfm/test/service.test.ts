import assert from "node:assert/strict";
import { test } from "node:test";
import { fixture } from "./fixture.ts";

async function begin(api: Awaited<ReturnType<typeof fixture>>["api"]) {
  const response = await api("/v1/connect/start", "POST");
  assert.equal(response.status, 201);
  return await response.json() as { attempt: string; authorizationUrl: string };
}

async function connect(test: Awaited<ReturnType<typeof fixture>>) {
  const { attempt, authorizationUrl } = await begin(test.api);
  const page = await fetch(authorizationUrl);
  assert.match(await page.text(), /Approve AllCue/);
  assert.equal((await test.api("/v1/connect/finish", "POST", { attempt })).status, 202);
  await fetch(authorizationUrl, { method: "POST" });
  test.advance(2001);
  const result = await test.api("/v1/connect/finish", "POST", { attempt });
  assert.equal(result.status, 200);
  const connected = await result.json() as { session: string; username: string; paused: boolean };
  assert.equal(connected.username, "allcue-test");
  assert.match(connected.session, /^alc_/);
  assert.equal(connected.paused, false);
  assert.doesNotMatch(JSON.stringify(connected), /lastfm-token-only-on-backend|mock-shared-secret/);
  const retry = await test.api("/v1/connect/finish", "POST", { attempt });
  assert.deepEqual(await retry.json(), connected);
  return { ...connected, attempt };
}

const track = { artist: "Test Artist", track: "Test Song", duration: 120, timestamp: Math.floor(Date.now() / 1000) };

test("browser approval, pause, resume and disconnect never expose the Last.fm session key", async t => {
  const mock = await fixture();
  t.after(mock.close);
  const { session, attempt } = await connect(mock);
  const sent = mock.requests.length;
  assert.equal((await mock.api("/v1/session/pause", "POST", { paused: true }, session)).status, 200);
  for (const path of ["/v1/scrobble", "/v1/now-playing"]) {
    assert.equal((await mock.api(path, "POST", track, session)).status, 409);
  }
  assert.equal(mock.requests.length, sent);
  assert.equal((await mock.api("/v1/session/pause", "POST", { paused: false }, session)).status, 200);
  assert.deepEqual(await (await mock.api("/v1/scrobble", "POST", track, session)).json(), { accepted: true, ignored: 0 });
  assert.equal(mock.requests.at(-1)?.["track[0]"], track.track);
  assert.equal((await mock.api("/v1/session", "DELETE", undefined, session)).status, 200);
  assert.equal((await mock.api("/v1/scrobble", "POST", track, session)).status, 401);
  assert.equal((await mock.api("/v1/connect/finish", "POST", { attempt })).status, 404);
  assert.equal(mock.requests.length, sent + 1);
});

test("expired attempts, invalid inputs, upstream limits and session revocation are distinct", async t => {
  const mock = await fixture();
  t.after(mock.close);
  const old = await begin(mock.api);
  mock.advance(10 * 60 * 1000 + 1);
  assert.equal((await mock.api("/v1/connect/finish", "POST", { attempt: old.attempt })).status, 404);
  const { session } = await connect(mock);
  assert.equal((await mock.api("/v1/session/pause", "POST", { paused: "yes" }, session)).status, 400);
  assert.equal((await mock.api("/v1/scrobble", "POST", { ...track, duration: -1 }, session)).status, 400);
  mock.failNext(29);
  const limited = await mock.api("/v1/scrobble", "POST", track, session);
  assert.equal(limited.status, 429);
  assert.equal(limited.headers.get("retry-after"), "60");
  mock.ignoreNext(5);
  assert.deepEqual(await (await mock.api("/v1/scrobble", "POST", track, session)).json(), { accepted: false, ignored: 5 });
  mock.failNext(9);
  assert.equal((await mock.api("/v1/now-playing", "POST", track, session)).status, 401);
  assert.equal((await mock.api("/v1/session", "GET", undefined, session)).status, 401);
});

test("rapid Finish clicks are throttled during an unfinished connection", async t => {
  const mock = await fixture();
  t.after(mock.close);
  const { attempt } = await begin(mock.api);
  assert.equal((await mock.api("/v1/connect/finish", "POST", { attempt })).status, 202);
  assert.equal((await mock.api("/v1/connect/finish", "POST", { attempt })).status, 429);
  assert.equal(mock.requests.filter(call => call.method === "auth.getSession").length, 1);
});
