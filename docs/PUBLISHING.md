# Maintainer publishing

## One-time setup

`config/release-public-key.pem` is the public trust root compiled into the launcher. Its private half must stay outside the repository. The repository Actions secret `MOONGA_RELEASE_SIGNING_KEY` contains the PEM private key and is used only by the trusted publication job. Never add it to source, artifacts or logs. The initial setup is configured by the maintainer; a fork must generate its own key and configure its own repository/feed URLs.

GitHub Actions runs on reviewed `main` pushes and manual dispatches. Pull requests only build/test and run the dependency audit; they do not publish or receive the signing key. Publications run serially. A failed test/audit prevents publication of that build.

## Update a plugin

1. Edit its source in `plugins/<id>/src`.
2. Increment the numeric `version` in its `plugin.json` (for example `0.2.12` to `0.2.13`).
3. Run `gradlew.bat check assemble` and review the change.
4. Commit and push to `main`.

Actions publishes `plugin-<id>-v<version>` with the immutable JAR, then updates the signed `hub` catalog. Users with that plugin installed receive it on their next Moonga restart/check before Play. The publisher refuses to replace different bytes under an already published plugin version.

## Add a plugin

Create `plugins/<id>/plugin.json`, `build.gradle`, and Java source. A descriptor has:

```json
{
  "id": "example-plugin",
  "name": "Example Plugin",
  "description": "A short description of its behavior.",
  "version": "0.1.0",
  "entryClass": "tv.moonga.example.ExamplePlugin",
  "installByDefault": false,
  "defaultEnabled": false
}
```

The directory and ID must match. The Gradle settings discover every descriptor automatically. Dependencies shared with RuneLite should be `compileOnly`; package any additional required runtime dependencies and retain their licenses. Test, review and push. The new plugin appears automatically in users' online hub. Keep new plugins optional unless a release explicitly explains an included default.

## Update the launcher

Increment `releaseVersion` in `gradle.properties`. Update the baseline/runtime manifest where needed. Push the reviewed change. Actions packages the Windows app image with a checksum-verified Temurin runtime, publishes `v<version>` and advances signed `hub/update.json`. The publisher compares a launcher source fingerprint and refuses to hide launcher changes under an old version.

`hub` is a stable feed release, not the user download. Plugin and versioned launcher release assets are immutable; only the four signed feed assets on `hub` are replaced. A feed/signature upload can briefly overlap; clients reject mismatched bytes and retain the last verified cache/bundled catalog.

## Local publication

Build with JDK 11, then run `scripts/package-release.ps1 -JPackageHome <JDK25>` to prepare the Windows download. Stage/commit reviewed files, run `scripts/audit-release.py build/release`, set `JAVA_HOME`, `MOONGA_PRIVATE_KEY_FILE` (a path outside the repository), and optionally `GH_EXECUTABLE`; run `python scripts/publish.py` using an authenticated GitHub CLI. Do not put key contents in a shell argument.

## Acceptance checks

- Start with isolated, empty Moonga data and no copied credential/profile files.
- Verify the signed online catalog, included selector installation and real artifact hash.
- Seed an older installed plugin in isolated data; verify the public feed advances it to the latest release.
- Verify new catalog entries can activate even when absent from the old bundled catalog.
- Verify user disable/removal choices survive startup and that tampered signatures/hashes are rejected.
- On a signed-in Windows machine, reset the character list and link through the live UI. Do not publish the resulting account/session data or screenshots.
