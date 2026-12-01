"""Scan only release/source files; never open the maintainer's account folders."""
import argparse
import io
import os
import re
import subprocess
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
PRIVATE = {"credentials.properties", "settings.properties", "profiles.json", "plugins.json", "local-catalog.json", "local-plugins.json", "target.properties", "jagex-bridge.json", "current-version.txt", "updates.cache", "catalog.cache", "defaults-initialized"}

def inspect(name, content):
    pieces = name.replace("\\", "/").lower().split("/")
    if pieces[-1] in PRIVATE or pieces[-1].endswith((".log", ".jsonl", ".private.pem", ".pfx", ".p12")) or any(p in {".runelite", "profile-home", "recordings", "profiles", "logs"} for p in pieces):
        raise ValueError("Private/runtime file in publication: " + name)
    # Check the actual publishing user's path without embedding their identity in source.
    home = os.environ.get("USERPROFILE", "")
    if home:
        for value in {home, home.replace("\\", "/"), home.replace("\\", "\\\\")}:
            if any(value.encode(encoding).lower() in content.lower() for encoding in ("utf-8", "utf-16le")):
                raise ValueError("Publishing user's home path in " + name)
    for pattern, label in [
        (rb"(?m)^-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----\r?\n[A-Za-z0-9+/=]+", "private key"),
        (rb"(?:gh[pousr]_[A-Za-z0-9]{30,}|github_pat_[A-Za-z0-9_]{30,})", "GitHub credential"),
        (rb"(?i)C:[/\\]+Users[/\\]+[A-Za-z0-9 ._-]+[/\\]", "hardcoded Windows home path"),
    ]:
        # Upstream runtime DLLs retain vendor debug-build paths; never patch vendor binaries.
        if label == "hardcoded Windows home path" and "runtime" in pieces: continue
        if re.search(pattern, content): raise ValueError(label + " in " + name)
    if pieces[-1].endswith((".jar", ".zip")):
        with zipfile.ZipFile(io.BytesIO(content)) as archive:
            for member in archive.infolist():
                if not member.is_dir(): inspect(name + "!/" + member.filename, archive.read(member))

def main():
    parser = argparse.ArgumentParser(); parser.add_argument("directory", type=Path); args = parser.parse_args()
    tracked = subprocess.check_output(["git", "ls-files", "-z"], cwd=ROOT).decode().split("\0")
    if not any(tracked): raise ValueError("Stage reviewed source before the publication audit")
    for name in filter(None, tracked): inspect(name, (ROOT / name).read_bytes())
    for path in args.directory.iterdir():
        if path.is_file(): inspect(path.name, path.read_bytes())
    print("Publication privacy audit passed: no maintainer account files, recordings, private keys, tokens or home paths.")

if __name__ == "__main__": main()
