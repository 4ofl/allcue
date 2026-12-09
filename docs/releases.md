# AllCue updates and releases

Signed AllCue phone builds check the [public GitHub releases](https://github.com/4ofl/allcue/releases) at launch. In **Settings → About**, tap **Check for updates** to check manually. When an update is available, AllCue selects the APK for your device, verifies the published SHA-256 digest, and opens Android’s installer. If prompted, allow AllCue to install apps and then tap **Install** again.

The update must have the same application ID and signing key as the installed app, with a higher Android version code. Local debug and benchmark builds are installed separately using ADB or the APK installer. TV and Wear OS are outside the phone release feed.

## Release AllCue on GitHub Actions

Use the manual **Release AllCue** workflow on the `main` branch of `4ofl/allcue`. The first signed release is `0.1.0`. After that, choose **patch** or **minor**. The workflow derives the next version from published stable tags, calculates a higher Android build number, and generates notes from commit subjects on main since the previous release. Ordinary pushes do not run this release workflow.

The workflow assigns build code `1102` to `0.1.0`, `1103` to `0.1.1`, and higher codes to later releases. The first public build can update the previous signed builds with codes `1100` and `1101` in place when signed with the same key.

Before running it, create a dedicated AllCue Android signing keystore and keep a backup. In the repository's **Settings → Secrets and variables → Actions**, add these secrets:

- `ALLCUE_KEYSTORE_BASE64` contains the Base64-encoded keystore file.
- `ALLCUE_KEYSTORE_PASSWORD` is the keystore password.
- `ALLCUE_KEY_ALIAS` is the key alias.
- `ALLCUE_KEY_PASSWORD` is the signing key password.

Add a repository **variable** named `ALLCUE_SIGNING_CERT_SHA256` with the certificate SHA-256 fingerprint in hex, with no separators. You can get it with `keytool -list -v -keystore allcue-release.p12` and remove the colons. The workflow checks that certificate, package, and version on each APK before publishing. Keep using the same key for each release.

The release workflow builds the phone package `com.allcue.player`. It installs alongside the benchmark package. The workflow uses a clean checkout. Discord Social SDK features that require the locally installed vendor SDK are unavailable in this build.
