import { createHash, randomBytes } from "node:crypto";
import { once } from "node:events";
import { LastFm } from "../lastfm.ts";
import { createLocalServer } from "../server.ts";
import { createService } from "../service.ts";
import { Store } from "../store.ts";

export async function fixture(realTime = false) {
  const requests: Record<string, string>[] = [];
  const approved = new Set<string>();
  let nextError = 0;
  let nextIgnored = 0;
  const key = "mock-api-key";
  const secret = "mock-shared-secret";

  const upstream = createLocalServer(async (request) => {
    const url = new URL(request.url);
    if (url.pathname === "/authorize") {
      const token = url.searchParams.get("token") ?? "";
      if (request.method === "POST") {
        approved.add(token);
        return new Response("Approved. Return to AllCue.");
      }
      return new Response(
        '<!DOCTYPE html><title>Mock Last.fm</title><h1>Mock Last.fm authorization</h1><form method="post"><button>Approve AllCue</button></form>',
        { headers: { "Content-Type": "text/html; charset=utf-8" } },
      );
    }
    const fields = Object.fromEntries(new URLSearchParams(await request.text()));
    const { format, api_sig, ...signed } = fields;
    const signature = createHash("md5").update(Object.keys(signed).sort().map(k => k + signed[k]).join("") + secret).digest("hex");
    if (api_sig !== signature || signed.api_key !== key || format !== "json") {
      return Response.json({ error: 13 });
    }
    requests.push(fields);
    if (fields.method === "auth.getToken") return Response.json({ token: randomBytes(16).toString("hex") });
    if (fields.method === "auth.getSession") {
      return approved.delete(fields.token)
        ? Response.json({ session: { name: "allcue-test", key: "lastfm-token-only-on-backend" } })
        : Response.json({ error: 14 });
    }
    if (fields.sk !== "lastfm-token-only-on-backend") return Response.json({ error: 9 });
    if (nextError) {
      const error = nextError;
      nextError = 0;
      return Response.json({ error });
    }
    const ignoredMessage = { code: String(nextIgnored) };
    nextIgnored = 0;
    return fields.method === "track.scrobble"
      ? Response.json({ scrobbles: { scrobble: { ignoredMessage } } })
      : Response.json({ nowplaying: { ignoredMessage } });
  });
  upstream.listen(0, "127.0.0.1");
  await once(upstream, "listening");
  const upstreamAddress = upstream.address();
  if (!upstreamAddress || typeof upstreamAddress === "string") throw new Error("Missing mock port");
  const upstreamUrl = "http://127.0.0.1:" + upstreamAddress.port;

  let clock = Date.now();
  const storageKey = randomBytes(32);
  const store = new Store(":memory:", storageKey);
  const lastfm = new LastFm({ apiKey: key, apiSecret: secret, endpoint: upstreamUrl, authorizationEndpoint: upstreamUrl + "/authorize" });
  const server = createLocalServer(createService(lastfm, store, storageKey, () => realTime ? Date.now() : clock));
  server.listen(0, "127.0.0.1");
  await once(server, "listening");
  const address = server.address();
  if (!address || typeof address === "string") throw new Error("Missing API port");
  const base = "http://127.0.0.1:" + address.port;
  const api = (path: string, method = "GET", data?: unknown, session?: string) => fetch(base + path, {
    method,
    body: data === undefined ? undefined : JSON.stringify(data),
    headers: {
      ...(data === undefined ? {} : { "Content-Type": "application/json" }),
      ...(session ? { Authorization: "Bearer " + session } : {}),
    },
  });
  return {
    base, upstreamUrl, api, requests,
    advance: (ms: number) => { clock += ms; },
    failNext: (code: number) => { nextError = code; },
    ignoreNext: (code: number) => { nextIgnored = code; },
    close: async () => {
      await Promise.all([server, upstream].map(s => new Promise<void>((resolve, reject) => {
        s.close(error => error ? reject(error) : resolve());
        s.closeAllConnections();
      })));
      store.close();
    },
  };
}
