import { createHash } from "node:crypto";

export class LastFmError extends Error {
  constructor(readonlyCode: number, retryAfter?: string) {
    super("Last.fm rejected the request");
    this.code = readonlyCode;
    this.retryAfter = retryAfter;
  }
  readonly code: number;
  readonly retryAfter?: string;
}

export interface LastFmOptions {
  apiKey: string;
  apiSecret: string;
  endpoint?: string;
  authorizationEndpoint?: string;
}

export interface LastFmSession {
  name: string;
  key: string;
}

export class LastFm {
  private options: LastFmOptions;

  constructor(options: LastFmOptions) {
    this.options = options;
  }

  async start() {
    const { token } = await this.call<{ token: string }>("auth.getToken");
    if (typeof token !== "string" || !token) throw new LastFmError(502);
    const url = new URL(this.options.authorizationEndpoint ?? "https://www.last.fm/api/auth/");
    url.searchParams.set("api_key", this.options.apiKey);
    url.searchParams.set("token", token);
    return { token, authorizationUrl: url.href };
  }

  async finish(token: string): Promise<LastFmSession> {
    const { session } = await this.call<{ session: LastFmSession }>("auth.getSession", { token });
    if (typeof session?.name !== "string" || !session.name || typeof session.key !== "string" || !session.key) {
      throw new LastFmError(502);
    }
    return session;
  }

  async submit(method: "track.scrobble" | "track.updateNowPlaying", key: string, fields: Record<string, string>) {
    const response = await this.call<{
      scrobbles?: { scrobble?: { ignoredMessage?: { code?: string } } };
      nowplaying?: { ignoredMessage?: { code?: string } };
    }>(method, { ...fields, sk: key });
    const ignored = method === "track.scrobble"
      ? response.scrobbles?.scrobble?.ignoredMessage
      : response.nowplaying?.ignoredMessage;
    if (!ignored || !/^\d+$/.test(String(ignored.code))) throw new LastFmError(502);
    return Number(ignored.code);
  }

  private async call<T>(method: string, fields: Record<string, string> = {}): Promise<T> {
    const params = { ...fields, method, api_key: this.options.apiKey };
    const input = Object.entries(params).sort(([a], [b]) => a < b ? -1 : a > b ? 1 : 0)
      .map(([name, value]) => name + value).join("");
    const api_sig = createHash("md5").update(input + this.options.apiSecret, "utf8").digest("hex");
    try {
      const response = await fetch(this.options.endpoint ?? "https://ws.audioscrobbler.com/2.0/", {
        method: "POST",
        body: new URLSearchParams({ ...params, api_sig, format: "json" }),
        headers: { "User-Agent": "AllCue Last.fm integration" },
        signal: AbortSignal.timeout(8000),
        redirect: "error",
      });
      const retryAfter = response.headers.get("retry-after") ?? undefined;
      if (response.status === 429) throw new LastFmError(429, retryAfter);
      const result = await response.json().catch(() => null);
      if (typeof result?.error === "number") throw new LastFmError(result.error, retryAfter);
      if (!response.ok || !result || typeof result !== "object") {
        throw new LastFmError(response.status >= 500 ? response.status : 502);
      }
      return result as T;
    } catch (error) {
      if (error instanceof LastFmError) throw error;
      throw new LastFmError(503);
    }
  }
}
