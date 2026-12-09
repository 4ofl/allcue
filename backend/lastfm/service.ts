import { createHmac, randomBytes } from "node:crypto";
import { LastFm, LastFmError } from "./lastfm.ts";
import { Store } from "./store.ts";

const ATTEMPT_TTL_MS = 10 * 60 * 1000;
const OPAQUE_ID = /^[A-Za-z0-9_-]{43}$/;
const SESSION_ID = /^alc_[A-Za-z0-9_-]{43}$/;

function answer(data: unknown, status = 200, retryAfter?: string) {
  const headers = new Headers({ "Cache-Control": "no-store" });
  if (retryAfter && /^\d{1,6}$/.test(retryAfter)) headers.set("Retry-After", retryAfter);
  return Response.json(data, { status, headers });
}

class BadInput extends Error {}

async function body(request: Request): Promise<Record<string, unknown>> {
  if (!request.headers.get("content-type")?.startsWith("application/json")) throw new BadInput();
  const value = await request.json().catch(() => null);
  if (!value || typeof value !== "object" || Array.isArray(value)) throw new BadInput();
  return value;
}

function metadata(input: Record<string, unknown>, scrobble: boolean) {
  const data: Record<string, string> = {};
  for (const key of ["artist", "track", "album", "duration", "trackNumber"]) {
    const value = input[key];
    if (value === undefined && !["artist", "track"].includes(key)) continue;
    if (key === "duration" || key === "trackNumber") {
      if (typeof value !== "number" || !Number.isSafeInteger(value) || value <= 0 || value > 86_400) {
        throw new BadInput();
      }
    } else if (typeof value !== "string" || value.trim().length === 0 || value.length > 500) {
      throw new BadInput();
    }
    data[scrobble ? key + "[0]" : key] = String(value).trim();
  }
  if (scrobble) {
    if (typeof input.timestamp !== "number" || !Number.isSafeInteger(input.timestamp) || input.timestamp <= 0 ||
      input.timestamp > Date.now() / 1000 + 60) throw new BadInput();
    data["timestamp[0]"] = String(input.timestamp);
  }
  return data;
}

export function createService(lastfm: LastFm, store: Store, storageKey: Buffer, now = Date.now) {
  const finishing = new Set<string>();

  return async function handle(request: Request): Promise<Response> {
    const { pathname } = new URL(request.url);
    let bearer: string | undefined;
    try {
      if (request.method === "GET" && pathname === "/health") return answer({ ok: true });
      if (request.method === "POST" && pathname === "/v1/connect/start") {
        const { token, authorizationUrl } = await lastfm.start();
        const attempt = randomBytes(32).toString("base64url");
        const expires = now() + ATTEMPT_TTL_MS;
        store.createAttempt(attempt, token, expires, now());
        return answer({ attempt, authorizationUrl, expires }, 201);
      }
      if (request.method === "POST" && pathname === "/v1/connect/finish") {
        const { attempt } = await body(request);
        if (typeof attempt !== "string" || !OPAQUE_ID.test(attempt)) throw new BadInput();
        const flow = store.attempt(attempt, now());
        if (!flow) return answer({ error: "attempt_expired" }, 404);
        // A retried finish returns the same bearer without keeping the bearer in SQLite.
        const session = "alc_" + createHmac("sha256", storageKey).update("lastfm-session:" + attempt).digest("base64url");
        if (flow.session_digest) {
          const connection = store.connection(session);
          return connection
            ? answer({ session, username: connection.username, paused: Boolean(connection.paused) })
            : answer({ error: "attempt_expired" }, 404);
        }
        if (finishing.has(attempt) || !store.reserveCheck(attempt, now())) {
          return answer({ error: "wait_before_retrying" }, 429, "2");
        }
        finishing.add(attempt);
        try {
          const approved = await lastfm.finish(store.decrypt(flow.token));
          store.complete(attempt, session, approved.name, approved.key);
          return answer({ session, username: approved.name, paused: false });
        } catch (error) {
          if (error instanceof LastFmError && error.code === 14) return answer({ pending: true }, 202);
          if (error instanceof LastFmError && [4, 15].includes(error.code)) {
            return answer({ error: "attempt_expired" }, 404);
          }
          throw error;
        } finally {
          finishing.delete(attempt);
        }
      }

      if (!["/v1/session", "/v1/session/pause", "/v1/scrobble", "/v1/now-playing"].includes(pathname)) {
        return answer({ error: "not_found" }, 404);
      }
      const authorization = request.headers.get("authorization");
      bearer = authorization?.startsWith("Bearer ") ? authorization.slice(7) : undefined;
      const connection = bearer && SESSION_ID.test(bearer) ? store.connection(bearer) : undefined;
      if (!connection || !bearer) return answer({ error: "disconnected" }, 401);
      if (request.method === "GET" && pathname === "/v1/session") {
        return answer({ username: connection.username, paused: Boolean(connection.paused) });
      }
      if (request.method === "DELETE" && pathname === "/v1/session") {
        store.disconnect(bearer);
        return answer({ disconnected: true });
      }
      if (request.method === "POST" && pathname === "/v1/session/pause") {
        const { paused } = await body(request);
        if (typeof paused !== "boolean") throw new BadInput();
        store.pause(bearer, paused);
        return answer({ username: connection.username, paused });
      }
      if (request.method === "POST" && (pathname === "/v1/scrobble" || pathname === "/v1/now-playing")) {
        const scrobble = pathname === "/v1/scrobble";
        const fields = metadata(await body(request), scrobble);
        // Re-read after the async body read so a concurrent pause or disconnect wins.
        const current = store.connection(bearer);
        if (!current) return answer({ error: "disconnected" }, 401);
        if (current.paused) return answer({ error: "scrobbling_paused" }, 409);
        const ignored = await lastfm.submit(
          scrobble ? "track.scrobble" : "track.updateNowPlaying",
          store.decrypt(current.lastfm_key),
          fields,
        );
        return answer({ accepted: ignored === 0, ignored });
      }
      return answer({ error: "method_not_allowed" }, 405);
    } catch (error) {
      if (error instanceof BadInput) return answer({ error: "invalid_request" }, 400);
      if (error instanceof LastFmError) {
        if (error.code === 9 && bearer) {
          store.disconnect(bearer);
          return answer({ error: "disconnected" }, 401);
        }
        if (error.code === 29 || error.code === 429) return answer({ error: "rate_limited" }, 429, error.retryAfter ?? "60");
        if ([4, 6, 7].includes(error.code)) return answer({ error: "lastfm_rejected" }, 422);
        return answer({ error: "lastfm_unavailable" }, 503);
      }
      return answer({ error: "backend_error" }, 500);
    }
  };
}
