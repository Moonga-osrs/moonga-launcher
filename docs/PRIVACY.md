# Privacy

The release is built from an explicit source checkout containing the launcher and declared plugins. Runtime account/profile folders are never copied. Build and release audits inspect source, archives and nested JARs for private files, tokens, keys and hardcoded home paths. Screenshots from a maintainer's game/bank are not included.

The Windows Jagex importer considers only processes whose executable matches the installed Jagex Launcher and whose Windows owner matches the current user. It uses query/read access, extracts only `JX_SESSION_ID` from a bounded environment block and clears temporary buffers. It does not modify or terminate Jagex Launcher. The session is used for Jagex's HTTPS character-list request and passed to the selected client in process memory. It is not sent to GitHub or a Moonga server and is not written by the linking flow to a new session file.

The legacy route can read an already-existing RuneLite credentials file belonging to the current user. Standard login clears inherited Jagex launch variables for that client. Profiles, plugin registrations, verified downloads and ordinary diagnostic logs are stored locally in the user's Moonga/RuneLite directories. The download contains none of the maintainer's local state.

A private installation migration can retain a local-only `local-plugins.json` catalog in that user's Moonga data directory. It references verified, content-addressed plugin cache files. The signed public catalog wins for matching IDs; local plugins are not silently installed or uploaded. This catalog and migration backups are excluded from publication.

GitHub hosts source, releases and the signed update feed. It receives the normal network information associated with HTTPS downloads. RuneLite and Jagex services have their own network behavior and privacy policies. This project adds no analytics or Moonga account service. Do not describe all use as anonymous: logging into Jagex necessarily identifies the user's account to Jagex.
