# Security

Never post passwords, account/session files, private signing keys or personal logs. Use GitHub private vulnerability reporting where available, or contact the maintainer privately before disclosing an exploitable issue.

Remote plugin code and launcher updates require a feed signed by the compiled-in RSA release key and matching SHA-256 artifact hashes. Java plugins are executable code and are not sandboxed. Review contributions before merging to the publishing branch. New optional plugins appear in the hub but are not silently installed. Included defaults are initialized only once, respecting later removal/disable choices.

The Jagex connection is an independent Windows integration, not a Jagex OAuth client registration or an official Jagex integration API. It requires the user's own active Jagex Launcher session and Windows user. It does not collect passwords. Future changes to Windows/Jagex/client internals can require updates; report compatibility issues without sharing credentials.

Windows Authenticode signing is separate from feed verification. The current Windows executable is not Authenticode signed. Retain the release trust key across updates; rotating it requires a planned trust migration/new installer.
