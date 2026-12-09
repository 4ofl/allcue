import { createCipheriv, createDecipheriv, createHash, randomBytes } from "node:crypto";
import { DatabaseSync } from "node:sqlite";

type Attempt = { token: string; expires: number; last_check: number; session_digest: string | null };
type Connection = { username: string; lastfm_key: string; paused: number };

export function digest(value: string) {
  return createHash("sha256").update(value).digest("hex");
}

export class Store {
  private db: DatabaseSync;
  private encryptionKey: Buffer;

  constructor(path: string, encryptionKey: Buffer) {
    if (encryptionKey.length !== 32) throw new Error("LASTFM_STORAGE_KEY must decode to 32 bytes");
    this.encryptionKey = encryptionKey;
    this.db = new DatabaseSync(path);
    this.db.exec("PRAGMA busy_timeout = 5000; PRAGMA journal_mode = WAL;");
    this.db.exec(`
      CREATE TABLE IF NOT EXISTS attempts (
        id TEXT PRIMARY KEY, token TEXT NOT NULL, expires INTEGER NOT NULL,
        last_check INTEGER NOT NULL DEFAULT 0, session_digest TEXT
      );
      CREATE TABLE IF NOT EXISTS connections (
        id TEXT PRIMARY KEY, username TEXT NOT NULL, lastfm_key TEXT NOT NULL,
        paused INTEGER NOT NULL DEFAULT 0
      );
    `);
  }

  close() {
    this.db.close();
  }

  createAttempt(id: string, token: string, expires: number, now: number) {
    this.db.prepare("DELETE FROM attempts WHERE expires <= ?").run(now);
    this.db.prepare("INSERT INTO attempts (id, token, expires) VALUES (?, ?, ?)")
      .run(digest(id), this.encrypt(token), expires);
  }

  attempt(id: string, now: number) {
    return this.db.prepare("SELECT * FROM attempts WHERE id = ? AND expires > ?")
      .get(digest(id), now) as Attempt | undefined;
  }

  reserveCheck(id: string, now: number) {
    return this.db.prepare(
      "UPDATE attempts SET last_check = ? WHERE id = ? AND expires > ? AND session_digest IS NULL AND last_check <= ?",
    ).run(now, digest(id), now, now - 2000).changes === 1;
  }

  complete(id: string, bearer: string, username: string, lastfmKey: string) {
    this.db.exec("BEGIN IMMEDIATE");
    try {
      const updated = this.db.prepare(
        "UPDATE attempts SET token = '', session_digest = ? WHERE id = ? AND session_digest IS NULL",
      ).run(digest(bearer), digest(id));
      if (updated.changes === 1) {
        this.db.prepare("INSERT INTO connections (id, username, lastfm_key) VALUES (?, ?, ?)")
          .run(digest(bearer), username, this.encrypt(lastfmKey));
      }
      this.db.exec("COMMIT");
    } catch (error) {
      this.db.exec("ROLLBACK");
      throw error;
    }
  }

  connection(bearer: string) {
    return this.db.prepare("SELECT * FROM connections WHERE id = ?").get(digest(bearer)) as Connection | undefined;
  }

  pause(bearer: string, paused: boolean) {
    this.db.prepare("UPDATE connections SET paused = ? WHERE id = ?").run(Number(paused), digest(bearer));
  }

  disconnect(bearer: string) {
    this.db.prepare("DELETE FROM connections WHERE id = ?").run(digest(bearer));
  }

  decrypt(value: string) {
    const data = Buffer.from(value, "base64url");
    const cipher = createDecipheriv("aes-256-gcm", this.encryptionKey, data.subarray(0, 12));
    cipher.setAuthTag(data.subarray(12, 28));
    return Buffer.concat([cipher.update(data.subarray(28)), cipher.final()]).toString("utf8");
  }

  private encrypt(value: string) {
    const iv = randomBytes(12);
    const cipher = createCipheriv("aes-256-gcm", this.encryptionKey, iv);
    const ciphertext = Buffer.concat([cipher.update(value, "utf8"), cipher.final()]);
    return Buffer.concat([iv, cipher.getAuthTag(), ciphertext]).toString("base64url");
  }
}
