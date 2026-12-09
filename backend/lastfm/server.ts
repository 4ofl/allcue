import { createServer } from "node:http";
import { mkdirSync } from "node:fs";
import { join } from "node:path";
import { fileURLToPath } from "node:url";
import { LastFm } from "./lastfm.ts";
import { Store } from "./store.ts";
import { createService } from "./service.ts";

const BODY_LIMIT = 8192;

export function createLocalServer(handle: (request: Request) => Promise<Response>) {
  return createServer(async (incoming, outgoing) => {
    try {
      const chunks: Buffer[] = [];
      let length = 0;
      for await (const chunk of incoming) {
        length += chunk.length;
        if (length > BODY_LIMIT) {
          outgoing.writeHead(413);
          outgoing.end();
          return;
        }
        chunks.push(chunk);
      }
      const request = new Request("http://localhost" + (incoming.url ?? "/"), {
        method: incoming.method ?? "GET",
        headers: incoming.headers as Record<string, string>,
        body: length ? Buffer.concat(chunks) : undefined,
      });
      const response = await handle(request);
      outgoing.writeHead(response.status, Object.fromEntries(response.headers));
      outgoing.end(Buffer.from(await response.arrayBuffer()));
    } catch {
      outgoing.writeHead(400);
      outgoing.end();
    }
  });
}

if (process.argv[1] && fileURLToPath(import.meta.url) === process.argv[1]) {
  const { LASTFM_API_KEY, LASTFM_API_SECRET, LASTFM_STORAGE_KEY, LASTFM_HOST, LASTFM_PORT } = process.env;
  if (!LASTFM_API_KEY || !LASTFM_API_SECRET || !LASTFM_STORAGE_KEY) {
    throw new Error("Set LASTFM_API_KEY, LASTFM_API_SECRET and LASTFM_STORAGE_KEY in backend/lastfm/.env");
  }
  const storageKey = Buffer.from(LASTFM_STORAGE_KEY, "base64url");
  const dir = fileURLToPath(new URL("./data/", import.meta.url));
  mkdirSync(dir, { recursive: true, mode: 0o700 });
  const store = new Store(join(dir, "lastfm.sqlite"), storageKey);
  const service = createService(new LastFm({ apiKey: LASTFM_API_KEY, apiSecret: LASTFM_API_SECRET }), store, storageKey);
  const host = LASTFM_HOST ?? "127.0.0.1";
  const port = Number(LASTFM_PORT ?? 8789);
  createLocalServer(service).listen(port, host, () => process.stdout.write("Last.fm backend listening on " + host + ":" + port + "\n"));
}
