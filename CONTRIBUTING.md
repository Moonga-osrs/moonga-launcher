# Contributing

Use English product text and documentation. Build with JDK 11: `gradlew.bat check assemble --console=plain`. Add meaningful tests for changes to session handling, plugin updates, transport and lifecycle. Keep account data, signing keys, logs, profiles, recordings and personal paths out of source and issues.

Plugins have independent versions and are discovered through `plugins/<id>/plugin.json`. See [publishing](docs/PUBLISHING.md). A source contribution does not by itself publish executable code: the maintainer reviews it before merging to the trusted release branch. Use the official RuneLite Plugin Hub review process separately if submitting there.
