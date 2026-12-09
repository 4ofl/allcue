# AllCue Last.fm backend

The Android app opens Last.fm's approval page in the browser. On return, **Finish connecting** checks the approval. The backend keeps the shared app secret and the listener's Last.fm session key. Android keeps an opaque session token in its existing encrypted settings. **Pause scrobbling** blocks new submissions while keeping the connection. **Disconnect Last.fm** deletes the backend connection and the local token. A Last.fm revocation is detected on the next rejected submission.

## Local tests

Use Node.js 24 or newer.

```sh
cd backend/lastfm
npm test
npm run demo
```

The tests start loopback HTTP servers. The demo prints the API URL and the mock approval server URL. For a phone on USB, forward **both** printed ports with `adb reverse tcp:<port> tcp:<port>`. Set `LASTFM_BACKEND_URL` to the printed API URL in the repo's Git-ignored `local.properties` and build the Android dev app. Open **Settings â†’ Account & Integrations â†’ Connect Last.fm**. Approve in the mock page, return to AllCue, and tap **Finish connecting**. Try pause, resume, and disconnect. The demo uses fake credentials and never submits real scrobbles.

To run the opt-in browser smoke test, set `LASTFM_TEST_BROWSER` to an Edge or Chromium executable and run `node test/browser-smoke.ts` from this directory. It uses an isolated browser profile and approves the mock page.

## Optional live test

1. Copy `.env.example` to `.env`. Privately fill in your existing Last.fm API key and matching shared secret. Generate the local encryption key using the command in the template.
2. Run `npm run dev`. It binds to `127.0.0.1:8789` by default. On USB, run `adb reverse tcp:8789 tcp:8789` and build the Android dev app with `LASTFM_BACKEND_URL=http://127.0.0.1:8789` in the ignored `local.properties`.
3. Approve the app in Last.fm and tap **Finish connecting**. Play an eligible track and check your Last.fm history. Repeat with scrobbling paused and confirm nothing is sent. To revoke Last.fm's authorization as well as disconnecting AllCue, use [Last.fm application settings](https://www.last.fm/settings/applications).

The local server stores encrypted Last.fm session keys in an ignored SQLite database. Keep the encryption key stable if you want local connections to survive a restart. This local build uses a single server process. Deploying on Vercel later requires replacing local SQLite with durable shared storage, setting the production endpoint and secrets, and putting rate controls in front of the public connection endpoints. Android's new connection flow only needs the server URL. Legacy connections that already have locally stored credentials can still use those saved credentials.
