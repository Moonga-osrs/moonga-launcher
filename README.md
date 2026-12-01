<p align="center"><img src="assets/moonga.png" width="96" alt="Moonga"></p>

# Moonga Launcher

**Your Jagex characters. Your plugin hub. One Windows launcher.**

[![Build and publish](https://github.com/Moonga-osrs/moonga-launcher/actions/workflows/release.yml/badge.svg)](https://github.com/Moonga-osrs/moonga-launcher/actions/workflows/release.yml)
[![Latest release](https://img.shields.io/github/v/release/Moonga-osrs/moonga-launcher)](https://github.com/Moonga-osrs/moonga-launcher/releases/latest)
[![License: BSD-2-Clause](https://img.shields.io/badge/license-BSD--2--Clause-blue)](LICENSE)

## Download

### [Download Moonga for Windows x64](https://github.com/Moonga-osrs/moonga-launcher/releases/latest/download/Moonga-Launcher-Windows-x64.zip)

Windows 10/11 on Intel or AMD, 64-bit. Java and **Login Character Selector** are included. Extract the entire ZIP, open `Moonga-Launcher-Setup`, and double-click **Install.cmd**. Open the new **Moonga Launcher** desktop shortcut.

**Upgrading an older local 0.2.x build?** Install this public version once. Those older builds had no online feed configured. Public 0.3.x installations then receive future launcher and installed-plugin updates automatically. Existing user data is retained.

## Link your Jagex characters

1. Open the official Jagex Launcher and sign in to **your own account**.
2. In Moonga, click **Link Jagex Launcher**. Your characters appear inside Moonga.
3. Select a character and click **Play** in Moonga.

If Jagex has not initialized a launch session yet, start a game once through Jagex Launcher and try linking again. Both programs must run under the same Windows user. Moonga does not provide a separate Jagex password form. An expired session requires linking again.

**Login Character Selector** also adds character tiles to the client login screen. Switching is allowed only on the logged-out Play Now screen. Existing inherited/saved local sessions and **Standard login** remain available where supported.

## Updates that reach users

| Change published by the maintainer | What users receive |
| --- | --- |
| A newer version of an installed plugin | Verified automatic update when Moonga restarts, and a check before Play |
| A newly added plugin | A new entry in the online hub, available after refresh/restart |
| A newer launcher release | A verified launcher update on startup |
| A removed or disabled plugin | That user choice is preserved |

The hub refreshes periodically while open; **Refresh hub** checks immediately. New optional plugins are not silently installed. Login Character Selector is installed by default on the first start and can be removed. Existing game clients keep their loaded code until the user starts a new client.

Existing private plugins can be preserved through a per-user migration catalog. They remain local, separate from the signed public hub; public entries take precedence when a plugin is published online. Local profiles and enabled/disabled choices are retained across launcher updates. No personal plugin catalog is included in public downloads.

Catalogs and update metadata are RSA signed. Plugin downloads are SHA-256 verified. The last verified catalog/version remains available during an outage; a failed required plugin download blocks Play with a retry rather than launching an unverified update.

## Privacy

This repository and its downloads contain **no maintainer accounts, sessions, characters, profiles, settings, logs or recordings**. There is no Moonga account server or Moonga telemetry.

Linking reads the active launch-session value only from the current user's installed Jagex Launcher process and requests its character list from Jagex over HTTPS. The linking flow keeps the session in memory; it does not save a new account/session file. Existing RuneLite credential files are used only by the retained legacy route. GitHub receives ordinary update/download requests, never Jagex credentials. Local profiles and logs stay on the user's PC.

See [privacy details](docs/PRIVACY.md), [installation and linking](docs/INSTALL.txt), and [security](SECURITY.md).

## Develop and publish

Requires JDK 11 for the build:

```powershell
.\gradlew.bat check assemble --console=plain
```

Each `plugins/<id>/plugin.json` declares that plugin's immutable version and entry class. To update a plugin, change its source and increment its version. To add one, add its directory, source, Gradle build and descriptor. Push the reviewed changes to `main`: GitHub Actions tests all modules, audits the artifacts, publishes the plugin, signs the catalog and updates the public hub. Launcher changes also require incrementing `releaseVersion`.

Detailed instructions: [maintainer publishing guide](docs/PUBLISHING.md). Contributions are tested through pull requests; only trusted `main` publication jobs can use the release-signing secret.

## Compatibility and support

Moonga is independently maintained and is **not an official Jagex or RuneLite product**. These plugins are distributed through Moonga's hub, separately from RuneLite's official Plugin Hub. Windows/Jagex session layouts and client APIs can change; compatibility updates may be needed. No software can guarantee compatibility with every future release or every PC.

The Windows executable is not Authenticode signed. Releases include checksums and signed update feeds. macOS, Linux and ARM are not supported by this Windows download.

Report reproducible problems in [Issues](https://github.com/Moonga-osrs/moonga-launcher/issues). Include the Moonga version and steps, **never credentials, session files, personal logs or unredacted account screenshots**.

[BSD-2-Clause license](LICENSE) · [Third-party notices](THIRD_PARTY_NOTICES.md)
