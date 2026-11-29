"""Publish immutable releases, then advance the signed public hub. Trusted main only."""
import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "build/release"
PROPERTIES = dict(line.split("=", 1) for line in (ROOT / "gradle.properties").read_text().splitlines() if "=" in line and not line.startswith("#"))
REPOSITORY = os.environ.get("GITHUB_REPOSITORY", PROPERTIES["releaseRepository"])
VERSION = PROPERTIES["releaseVersion"]
GH = os.environ.get("GH_EXECUTABLE", "gh")

def run(*args, capture=False):
    return subprocess.check_output(args, cwd=ROOT, text=True).strip() if capture else subprocess.check_call(args, cwd=ROOT)

def gh(*args, capture=False): return run(GH, *args, "--repo", REPOSITORY, capture=capture)
def exists(tag): return subprocess.run([GH, "release", "view", tag, "--repo", REPOSITORY], cwd=ROOT, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL).returncode == 0
def sha(path): return hashlib.sha256(path.read_bytes()).hexdigest()
def write(path, value): path.write_text(json.dumps(value, indent=2) + "\n", encoding="utf-8")

def fingerprint():
    names = run("git", "ls-files", capture=True).splitlines()
    relevant = [n for n in names if n.startswith(("launcher/src/", "assets/", "config/", "gradle/", "scripts/install", "scripts/Install", "scripts/package")) or n in {"build.gradle", "settings.gradle", "gradle.properties"}]
    digest = hashlib.sha256()
    for name in sorted(relevant):
        content = subprocess.check_output(["git", "show", "HEAD:" + name], cwd=ROOT)
        digest.update(name.encode() + b"\0" + content)
    return digest.hexdigest()

def main():
    tested_commit = run("git", "rev-parse", "HEAD", capture=True)
    run(sys.executable, str(ROOT / "scripts/audit-release.py"), str(OUT))
    catalog = json.loads((ROOT / "build/hub/catalog.json").read_text(encoding="utf-8-sig"))
    for entry in catalog["plugins"]:
        tag = f"plugin-{entry['id']}-v{entry['version']}"
        jar = ROOT / f"plugins/{entry['id']}/build/libs/{entry['id']}-{entry['version']}.jar"
        if sha(jar) != entry["sha256"]: raise ValueError("Plugin build/catalog mismatch")
        if exists(tag):
            with tempfile.TemporaryDirectory() as directory:
                gh("release", "download", tag, "--pattern", jar.name, "--dir", directory)
                if sha(Path(directory) / jar.name) != entry["sha256"]: raise ValueError(f"Bump {entry['id']}'s version: immutable published JAR changed")
        else:
            notes = OUT / f"{entry['id']}-notes.md"
            notes.write_text(f"{entry['name']} {entry['version']}\n\n{entry['description']}\n\nSHA-256: `{entry['sha256']}`\n\nInstalled copies update automatically when Moonga restarts.\n", encoding="utf-8")
            gh("release", "create", tag, str(jar), "--target", tested_commit, "--title", f"{entry['name']} {entry['version']}", "--notes-file", str(notes), "--latest=false")
    launcher_tag = f"v{VERSION}"
    source_hash = fingerprint()
    if exists(launcher_tag):
        with tempfile.TemporaryDirectory() as directory:
            gh("release", "download", launcher_tag, "--pattern", "release.json", "--dir", directory)
            previous = json.loads((Path(directory) / "release.json").read_text())
            if previous["launcherFingerprint"] != source_hash: raise ValueError("Launcher source changed. Bump releaseVersion before publishing.")
            payload_hash = previous["payloadSha256"]
    else:
        payload = OUT / f"moonga-launcher-{VERSION}.zip"
        setup = OUT / "Moonga-Launcher-Windows-x64.zip"
        if not setup.is_file(): raise ValueError("Build Windows setup first")
        payload_hash = sha(payload)
        write(OUT / "release.json", {"version": VERSION, "commit": run("git", "rev-parse", "HEAD", capture=True), "launcherFingerprint": source_hash, "payloadSha256": payload_hash})
        checksums = OUT / "SHA256SUMS.txt"
        checksums.write_text("".join(f"{sha(p)}  {p.name}\n" for p in (setup, payload, OUT / "release.json")), encoding="ascii")
        notes = OUT / "release-notes.md"
        notes.write_text("## Download\n\nDownload **Moonga-Launcher-Windows-x64.zip**, extract everything, and run **Install.cmd**. Java and Login Character Selector are included.\n\n## Jagex linking\n\nSign in in the official Jagex Launcher, then choose **Link Jagex Launcher** in Moonga. Select your character and press **Play** in Moonga. If no launch session exists yet, start a game once in Jagex Launcher and link again.\n\n## Updates and privacy\n\nInstalled plugins update on restart and before Play; new published plugins appear in the hub. No maintainer account/session/profile/recording data is included. Windows 10/11 Intel/AMD x64. Independent software; not an official Jagex/RuneLite product.\n", encoding="utf-8")
        run(sys.executable, str(ROOT / "scripts/audit-release.py"), str(OUT))
        gh("release", "create", launcher_tag, str(setup), str(payload), str(OUT / "release.json"), str(checksums), "--target", tested_commit, "--title", f"Moonga Launcher {VERSION}", "--notes-file", str(notes), "--latest")
    write(OUT / "catalog.json", catalog)
    write(OUT / "update.json", {"schemaVersion": 1, "version": VERSION, "minBootstrapVersion": "0.3.0", "url": f"https://github.com/{REPOSITORY}/releases/download/{launcher_tag}/moonga-launcher-{VERSION}.zip", "sha256": payload_hash})
    java = str(Path(os.environ["JAVA_HOME"]) / "bin" / ("java.exe" if os.name == "nt" else "java"))
    key = os.environ["MOONGA_PRIVATE_KEY_FILE"]
    cp = str(ROOT / "launcher/build/install/moonga-launcher/lib/*")
    for name in ("catalog.json", "update.json"):
        run(java, "-cp", cp, "tv.moonga.launcher.ReleaseTool", "sign", str(OUT / name), key)
    run(sys.executable, str(ROOT / "scripts/audit-release.py"), str(OUT))
    if not exists("hub"):
        notes = OUT / "hub-notes.md"
        notes.write_text("Signed machine-readable plugin catalog and launcher update feed. Use the main launcher download in Releases. Plugins are executable code; only maintainer-reviewed, signed releases are accepted.\n", encoding="utf-8")
        gh("release", "create", "hub", "--title", "Moonga Plugin Hub feed", "--notes-file", str(notes), "--latest=false")
    gh("release", "upload", "hub", *[str(OUT / name) for name in ("catalog.json", "catalog.json.sig", "update.json", "update.json.sig")], "--clobber")
    print(f"Published signed hub: {len(catalog['plugins'])} plugin(s); launcher {VERSION}")

if __name__ == "__main__": main()
