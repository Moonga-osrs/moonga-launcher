# Public launcher maintenance

This repository is the canonical public Moonga launcher and plugin-feed source. Read README.md, SECURITY.md and docs/PUBLISHING.md before release work.

- A push to `main` automatically publishes reviewed releases and advances the signed feed. Push there only when the user has authorized publication/pushing. Work locally or on a separate branch otherwise. These instructions do not grant publication authority.
- Increment `releaseVersion` for launcher changes. Increment the affected `plugins/<id>/plugin.json` version for plugin changes. Published artifacts are immutable. New plugin descriptors are discovered automatically.
- Use JDK 11 and run `gradlew.bat check assemble --console=plain`. Preserve meaningful updater, lifecycle, privacy and session-handling regression tests.
- Never put account/session files, profiles, recordings, real character lists, personal screenshots, diagnostic logs, private keys or credentials in source, public issues or release artifacts. Use synthetic accounts in tests. Do not print session values.
- The public release key is in config; the private key belongs only in the encrypted Actions secret or an approved private location outside the checkout. Do not rotate or replace it casually.
- Publish through the trusted workflow. Verify its result and the actual signed online feed, not only a local build. Existing installed users must receive updates without replacing immutable plugin JARs.
- Keep default installation one-time and respect user removal/disable choices. New optional plugins should appear in the hub without silent installation.
- Preserve per-user local plugin migration support across launcher updates. The signed public catalog wins matching IDs. Never ship a user's local catalog, cached private JARs or migration backups in releases.
- Preserve users' active game clients and local profiles. Restart a game/client only when authorized. The Jagex importer uses each user's own local session; never distribute a maintainer session to make linking appear to work.
- Moonga Hub and official RuneLite Plugin Hub are separate destinations. This repository is not an official Hub approval.
