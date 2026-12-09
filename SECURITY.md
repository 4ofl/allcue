# Security Policy

## Supported versions

Check the [AllCue releases page](https://github.com/4ofl/allcue/releases) for the latest build. Include the version and build number when reporting a problem.

| Version | Supported |
|---|---|
| Latest release | Yes |
| Older releases | No |
| Beta and dev builds | Best effort |

## Reporting a vulnerability

**Please don't open a public issue, discussion or pull request for a security problem.**

Report it privately through GitHub: go to the repository's **Security** tab and click **Report a vulnerability**. If private vulnerability reporting is unavailable, contact [4ofl](https://github.com/4ofl) privately.

Please include:

- what the problem is and what an attacker could do with it
- the affected part (Android app, TV, Wear OS, web app, browser extension or Listen Together server) and version
- steps to reproduce, or a proof of concept
- anything you know about a fix

AllCue is maintained by 4ofl. Please coordinate disclosure with the maintainer and indicate whether you want credit in the release notes.

## Scope

In scope:

- The AllCue apps in this repository: Android (phone, TV, Wear OS), the web app and the browser extension
- The Listen Together server in `backend/`
- How AllCue stores and sends account data: Discord, Google and Drive sign-ins, SMB credentials, backups and party codes
- The build and release pipeline in `.github/workflows`
- Official release artifacts published on this repository's Releases page

Out of scope:

- Vulnerabilities in third-party services AllCue talks to (YouTube, Deezer, Discord, Google and others). Report those to the service.
- Builds from forks, mirrors or app stores this project doesn't publish
- Attacks that need a rooted or jailbroken device, or physical access to an unlocked one
- Self-hosted copies of the Listen Together server that were changed or misconfigured
- Outdated dependencies without a working exploit against AllCue
- Denial of service by flooding a Listen Together server with traffic

## Safe harbor

We won't pursue or support legal action against anyone who researches in good faith under this policy: stay within scope, don't access or change other users' data, don't degrade the Listen Together server, and give us reasonable time to fix the problem before you disclose it.
