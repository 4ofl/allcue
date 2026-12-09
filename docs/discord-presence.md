# Discord Presence on Android

In AllCue, open **Settings → Account & Integrations → Discord** and tap **Link Discord account**. Approve in Discord and return to AllCue. Enable **Show what I am playing** after the account is linked. Ask a friend to check that presence appears, changes on skip, and clears on pause. Presence refreshes during playback. The authenticated SDK can keep the account visible when other Discord clients are closed. Turn off sharing or unlink the account if you want to stop that session.

For the linked mode, enable **Public Client** on AllCue’s OAuth2 page in the Discord Developer Portal and register `discord-1579150081473519730:/authorize/callback` as a redirect. AllCue exchanges the code directly with Discord using PKCE and stores the refresh credential in Android’s encrypted storage. No developer-owned server is needed. **Unlink Discord account** clears the local link and requests revocation from Discord. You can also remove AllCue in Discord’s **Authorized Apps**.

## Local build

Download the native Discord Social SDK 1.11.24259 from the Discord Developer Portal. From the outer ZIP, put the release `discord_partner_sdk.aar` and both SDK headers (`discordpp.h` and `cdiscord.h`) in the repo’s Git-ignored `.gradle/discord-sdk/` folder. Copy the SDK’s `License-Notices.txt` to `.gradle/discord-sdk/notices/Discord-SDK-Notices.txt` for packaging. Open the AAR as a ZIP and copy each `jni/<abi>/libdiscord_partner_sdk.so` into `.gradle/discord-sdk/<abi>/` for `arm64-v8a`, `armeabi-v7a`, and `x86_64`. The AAR supplies the runtime files in the APK. CMake uses the extracted copies for linking.

Build the optimized phone APK with `gradlew.bat :app:assembleDevBenchmark`. A build without the AAR leaves Discord Presence disabled. Keep the SDK archive and extracted binaries out of Git.
