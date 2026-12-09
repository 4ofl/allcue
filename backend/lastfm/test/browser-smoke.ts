import assert from "node:assert/strict";
import { spawn } from "node:child_process";
import { once } from "node:events";
import { mkdtemp, readFile, rm } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { setTimeout as delay } from "node:timers/promises";
import { fixture } from "./fixture.ts";

const executable = process.env.LASTFM_TEST_BROWSER;
if (!executable) throw new Error("Set LASTFM_TEST_BROWSER to Edge or Chromium.");
const mock = await fixture();
const profile = await mkdtemp(join(tmpdir(), "allcue-lastfm-browser-"));
const browser = spawn(executable, [
  "--headless=new", "--no-first-run", "--no-default-browser-check",
  "--remote-debugging-address=127.0.0.1", "--remote-debugging-port=0",
  "--user-data-dir=" + profile, "about:blank",
], { stdio: "ignore", windowsHide: true });
const closed = once(browser, "exit").catch(() => {});

async function until<T>(f: () => Promise<T | undefined>) {
  for (let i = 0; i < 100; i++) {
    const result = await f();
    if (result !== undefined) return result;
    await delay(100);
  }
  throw new Error("Timed out waiting for the browser");
}

let socket: WebSocket | undefined;
try {
  const { attempt, authorizationUrl } = await (await mock.api("/v1/connect/start", "POST")).json();
  const port = await until(async () => {
    const data = await readFile(join(profile, "DevToolsActivePort"), "utf8").catch(() => "");
    return data.split(/\r?\n/)[0] || undefined;
  });
  const targets = await (await fetch("http://127.0.0.1:" + port + "/json/list")).json() as {
    type: string; webSocketDebuggerUrl: string;
  }[];
  const target = targets.find(item => item.type === "page");
  assert.ok(target);
  const ws = socket = new WebSocket(target.webSocketDebuggerUrl);
  await once(ws, "open");
  let id = 0;
  function call<T>(method: string, params: object): Promise<T> {
    const next = ++id;
    return new Promise((resolve, reject) => {
      const timer = setTimeout(() => {
        ws.removeEventListener("message", receive);
        reject(new Error("Browser command timed out"));
      }, 5000);
      function receive(event: MessageEvent) {
        const data = JSON.parse(String(event.data));
        if (data.id !== next) return;
        clearTimeout(timer);
        ws.removeEventListener("message", receive);
        if (data.error) reject(new Error("Browser command failed"));
        else resolve(data.result as T);
      }
      ws.addEventListener("message", receive);
      ws.send(JSON.stringify({ id: next, method, params }));
    });
  }
  async function evaluate(expression: string) {
    const response = await call<{ result: { value?: unknown } }>("Runtime.evaluate", { expression, returnByValue: true });
    return response.result.value;
  }
  await call("Page.navigate", { url: authorizationUrl });
  await until(async () => await evaluate("document.querySelector('button')?.textContent") === "Approve AllCue" ? true : undefined);
  await evaluate("document.querySelector('button').click()");
  await until(async () => String(await evaluate("document.body?.textContent")).includes("Approved.") ? true : undefined);
  const result = await mock.api("/v1/connect/finish", "POST", { attempt });
  assert.equal(result.status, 200);
  const { session } = await result.json();
  assert.equal((await mock.api("/v1/session/pause", "POST", { paused: true }, session)).status, 200);
  const track = { artist: "Test Artist", track: "Test Song", duration: 120, timestamp: Math.floor(Date.now() / 1000) };
  assert.equal((await mock.api("/v1/scrobble", "POST", track, session)).status, 409);
  assert.equal((await mock.api("/v1/session", "DELETE", undefined, session)).status, 200);
  assert.equal((await mock.api("/v1/session", "GET", undefined, session)).status, 401);
  console.log("Browser approval, pause and disconnect passed with mock Last.fm.");
} finally {
  socket?.close();
  if (browser.exitCode === null) browser.kill();
  await Promise.race([closed, delay(2000)]);
  await mock.close();
  await rm(profile, { recursive: true, force: true, maxRetries: 4, retryDelay: 200 }).catch(() => {});
}
