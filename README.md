<div align="center">

<br/>
<br/>

<img src="Logo.png" alt="AllCue app icon" width="200" />

# AllCue

### Personal Android music player

<br/>

<br/>

[**Download**](#download) · [**Features**](#features) · [**Docs**](ADDITIONAL.md) · [**Credits & License**](#credits--license)

<br/>

</div>

> [!IMPORTANT]
> AllCue is not affiliated with, endorsed by, or connected to YouTube or Google in any way. Use it at your own discretion.

---

<div align="center">

<h1><a id="features"></a>Features</h1>

<table>
  <tr>
    <td width="50%" valign="top">

#### Playback
- **Search, browse and play** anything available on YouTube Music.
- **Hi-Res lossless audio** — FLAC/ALAC from a configured module source, with YouTube Music as fallback.
- **Gapless playback with true crossfade**, adjustable 0–12s.
- **Automix [Beta]** — DJ-style transitions with beat-matching and tempo-stretching.
- **Offline downloads** — save tracks with embedded metadata.
- **Local music library** integration.
- **Background playback** via a proper foreground media session.
- **Apple-like lyrics animation** — credit to [binimum](https://github.com/binimum/am-lyrics).

#### Connectivity & Accounts
- **Connect YouTube** to browse your playlists in Library. Full YouTube Music sign-in is optional.
- **Spotify playlist import** with a review and repair flow for unmatched tracks.
- **Discord Rich Presence** — optional account linking to share the current track and progress.
- **Listen Together** — host or join with a connected YouTube account or a guest nickname.
- **ListenBrainz** scrobbling with a user-supplied token.
- **Pluggable sources** — add, edit, test and health-check module sources.

    </td>
    <td width="50%" valign="top">

#### Experience
- **Animated album canvas** — motion artwork on the now-playing screen.
- **Word-synced lyrics** — word/syllable-level highlighting from multiple sources.
- **Lyrics providers** — credit to [lrc.red](https://lrc.red), [BiniLyrics](https://github.com/binimum), [BetterLyrics](https://github.com/better-lyrics/better-lyrics), [LyricsPlus](https://github.com/ibratabian17/YouLyPlus), [SimpMusic](https://github.com/maxrave-dev/SimpMusic), [Unison](https://unison.boidu.dev), [Megalobiz](https://www.megalobiz.com), [KuGou](https://www.kugou.com), [LRCLIB](https://lrclib.net) and [Genius](https://genius.com).
- **Dynamic, artwork-driven theming** — Material palette extracted from album art.
- **Liquid glass** on navigation, the mini-player and menus.

#### Controls & Tweaks
- **Per-network audio quality** — separate quality ceilings for Wi-Fi and mobile data.
- **Playback speed control** (0.5×–2.0×) and **skip silence**.
- **Sleep timer** — fixed presets or "stop after this track".
- **System equalizer** integration.
- **Bit-perfect USB exclusive output** — sends lossless tracks to a USB DAC unchanged, at each track's own rate and bit depth. Thanks to [Mornye](https://github.com/mornyeapp/Mornye) for the reference.
- **Stats for nerds** — codec, bit depth, sample rate, and more on the now-playing screen.

    </td>
  </tr>
</table>

</div>

---

<div align="center">

<h1><a id="download"></a>Download</h1>

Build the local dev APK with `./gradlew :app:assembleDevDebug` (`.\gradlew.bat :app:assembleDevDebug` on Windows). The universal APK is at `app/build/outputs/apk/dev/debug/app-dev-universal-debug.apk`.

On a Windows setup that identifies the installed platform as `android-37.0`, pass `-I .gradle\allcue-sdk.init.gradle` if the local SDK compatibility script is present. Local builds get their JDK and SDK paths from the shell environment.

Check [AllCue releases](https://github.com/4ofl/allcue/releases) for signed APKs when available. Local optimized test builds use `com.allcue.player.benchmark`.


</div>

---

<div align="center">

<h1><a id="contributing"></a>Contributing</h1>

See the [Contributing Guide](CONTRIBUTING.md) and [Code of Conduct](CODE_OF_CONDUCT.md).

</div>

## Credits & License

AllCue is maintained by [4ofl](https://github.com/4ofl) and is based on [BitChord](https://github.com/kushagrasinghx/BitChord) by Kushagra Singh and its contributors.

AllCue is licensed under the [GNU General Public License v3.0](LICENSE).
