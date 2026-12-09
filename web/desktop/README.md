# AllCue for Windows

AllCue Desktop uses Electron to run the shared web player without a browser extension. This local prototype runs without account linking. Google, Spotify and Discord sign-in are disabled in the desktop bridge. On Windows the player supports tray controls, a taskbar transport, and local queue and playback state.

The signed-out Library has **Recents**, **Downloads**, and **Local Files**. Choose **Add files** to play audio from its existing location. **Appearance → Liquid Glass** adds a translucent sidebar and player bar and is off by default.

## Build locally

From the `web` directory, using Node.js 22 or newer:

```powershell
npx --yes pnpm@12.11.2 install --frozen-lockfile
npx --yes pnpm@12.11.2 --filter @bitchord/desktop icon
npx --yes pnpm@12.11.2 --filter @bitchord/desktop dist --win --x64
```

The local Windows installer and unpacked app are created under `desktop/release/`. Open `desktop/release/win-unpacked/AllCue.exe` to test without installing. The prototype has no Windows code-signing certificate.

The desktop build runs without a configured Listen Together server. A Windows user can supply their own server in the app. Add-ons that require upstream verification need separately configured credentials or services. Use [the web guide](../README.md) to run the shared player in a browser.

See [source attribution](PROVENANCE.md), the [GPLv3 license](../../LICENSE), and the [inherited desktop design](https://github.com/kushagrasinghx/BitChord/tree/06b658585891248bb7dafa117000b22540a96673/web/desktop) for upstream context.
