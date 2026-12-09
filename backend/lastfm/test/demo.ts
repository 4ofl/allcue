import { fixture } from "./fixture.ts";

const mock = await fixture(true);
console.log("Local API with fake Last.fm: " + mock.base);
console.log("Mock approval page server: " + mock.upstreamUrl);
console.log("Run with LASTFM_BACKEND_URL set to that URL (use adb reverse for an Android phone).");
process.on("SIGINT", () => { void mock.close().then(() => process.exit(0)); });
