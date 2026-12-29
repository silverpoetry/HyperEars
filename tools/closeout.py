"""Verify and retire explicitly staged HyperEars work products. Python 3.11+."""

import argparse
import hashlib
import json
import os
from pathlib import Path, PurePosixPath
import re
import shutil
import stat
import subprocess
import tempfile
import zipfile


ROOT = Path(__file__).resolve().parents[1]
PIN = "3ced7c0ee4d30f2b125c06ce51c275b79639b4ab995c4f0fe3b168847c350aad"
MANIFEST = "HyperEars-manifest.json"
PRIVATE = {".git", ".gradle", ".kotlin", ".ssh", "signing.properties", "local.properties",
           "key.properties", "keystore.properties", "id_rsa", "id_ed25519"}


def digest(stream):
    return hashlib.file_digest(stream, "sha256").hexdigest()


def sha(path):
    with path.open("rb") as stream:
        return digest(stream)


def checked(root, relative):
    """Reject alternate streams, traversal, junctions and links, including ancestors."""
    parts = PurePosixPath(relative).parts
    if not parts or parts[0] != ".analysis" or "\\" in relative or ":" in relative:
        raise ValueError(relative)
    path = root
    for name in parts:
        if (name in (".", "..") or name.rstrip(" .") != name or name.lower() in PRIVATE
                or name.lower().startswith(".env")
                or name.lower().endswith((".jks", ".keystore", ".p12", ".pfx", ".pem", ".key"))):
            raise ValueError(relative)
        path /= name
        if not os.path.lexists(path):
            continue
        info = path.lstat()
        if (stat.S_ISLNK(info.st_mode) or getattr(info, "st_file_attributes", 0) & 1024
                or (stat.S_ISREG(info.st_mode) and info.st_nlink != 1)
                or not (stat.S_ISDIR(info.st_mode) or stat.S_ISREG(info.st_mode))):
            raise ValueError(f"Unsafe file: {path}")
    return path


def inventory(root, folder):
    """Read only one designated run directory. Never follow nested trees by reference."""
    pending = [checked(root, folder)]
    files = {}
    if not pending[0].exists():
        return files
    if not pending[0].is_dir():
        raise NotADirectoryError(folder)
    while pending:
        for path in pending.pop().iterdir():
            relative = path.relative_to(root).as_posix()
            checked(root, relative)
            if path.is_dir():
                pending.append(path)
            else:
                files[relative] = {"size": path.stat().st_size, "sha256": sha(path)}
    return files


def verify(archive, restore=None):
    """Inflate every entry, including on an archive read back from another drive."""
    with zipfile.ZipFile(archive) as z:
        manifest = json.loads(z.read(MANIFEST))
        files = manifest["files"]
        if (manifest["format"] != "HyperEars-1" or not files
                or sorted(z.namelist()) != sorted([MANIFEST, *files])):
            raise ValueError("Invalid archive index")
        for name, entry in files.items():
            if z.getinfo(name).file_size != entry["size"]:
                raise ValueError(name)
            with z.open(name) as source:
                if restore is not None:
                    target = checked(restore, name)
                    target.parent.mkdir(parents=True, exist_ok=True)
                    with target.open("xb") as dest:
                        shutil.copyfileobj(source, dest)
                    actual = sha(target)
                else:
                    actual = digest(source)
            if actual != entry["sha256"]:
                raise ValueError(f"Hash mismatch: {name}")
    return manifest


def backup(root, archive, files, source):
    """Preserve existing backups. Allow retries after a partial local cleanup."""
    target = archive.resolve()
    if target.is_relative_to(root) or not files:
        raise ValueError("Use an external backup location and a nonempty selection")
    if archive.is_symlink() or target != archive.absolute():
        raise ValueError("Use the real backup path")
    if not archive.exists():
        archive.parent.mkdir(parents=True, exist_ok=True)
        index = {"format": "HyperEars-1", "source": source, "files": files}
        with tempfile.TemporaryFile(dir=root / ".analysis") as tmp:
            with zipfile.ZipFile(tmp, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=4) as z:
                for name in sorted(files):
                    path = checked(root, name)
                    stored = path.suffix.lower() in (".apk", ".zip", ".jar", ".png", ".mp4", ".webp")
                    z.write(path, name, compress_type=zipfile.ZIP_STORED if stored else None)
                z.writestr(MANIFEST, json.dumps(index, ensure_ascii=False, indent=2))
            tmp.seek(0)
            with archive.open("xb") as out:
                shutil.copyfileobj(tmp, out, length=1024 * 1024)
    record = verify(archive)
    if any(record["files"].get(name) != entry for name, entry in files.items()):
        raise ValueError(f"Backup exists with different content: {archive}")
    return record


def require_ignored(root, folder):
    tracked = subprocess.check_output(["git", "ls-files", "-z", "--", folder], cwd=root)
    if tracked or subprocess.run(["git", "check-ignore", "-q", "--", folder + "/"], cwd=root).returncode:
        raise ValueError(f"Staging area must be ignored and untracked: {folder}")


def finish(root, run, archive_root, apply=False):
    if not re.fullmatch(r"\d{4}-\d{2}-\d{2}-[a-z0-9][a-z0-9_-]*", run):
        raise ValueError("Expected YYYY-MM-DD-purpose")
    folder = f".analysis/runs/{run}"
    require_ignored(root, folder)
    cold = inventory(root, f"{folder}/cold")
    scratch = inventory(root, f"{folder}/scratch")
    files = cold | scratch
    print(f"{run}: cold={len(cold)} scratch={len(scratch)} bytes={sum(x['size'] for x in files.values())}")
    if not apply or not files:
        return
    if cold:
        if not archive_root or not archive_root.is_absolute() or not archive_root.is_dir():
            raise ValueError("Private archive root unavailable")
        archive = archive_root / run[:10] / (run[11:] + ".zip")
        revision = subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=root, text=True).strip()
        backup(root, archive, cold, {"run": run, "head": revision})
        print(f"Verified {archive}")
    for name, entry in files.items():
        path = checked(root, name)
        if sha(path) != entry["sha256"]:
            raise ValueError(f"Changed during closeout: {name}")
        path.unlink()


def check_release(root, version, build_tools):
    if not re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+", version):
        raise ValueError("Expected X.Y.Z")
    folder = f".analysis/release-{version}"
    require_ignored(root, folder)
    apk = checked(root, f"{folder}/github/HyperEars-v{version}.apk")
    checksum = checked(root, f"{folder}/github/{apk.name}.sha256")
    actual = sha(apk)
    if checksum.read_text().split() != [actual, apk.name]:
        raise ValueError("Release checksum or filename mismatch")
    signer = build_tools / ("apksigner.bat" if os.name == "nt" else "apksigner")
    aapt = build_tools / ("aapt2.exe" if os.name == "nt" else "aapt2")
    signature = subprocess.check_output([signer, "verify", "--verbose", "--print-certs", apk], text=True)
    fingerprints = re.findall(
        r"^(?:Signer #[0-9]+|V[0-9.]+ Signer:) certificate SHA-256 digest: (\S+)", signature, re.M
    )
    if "Number of signers: 1" not in signature.splitlines() or set(fingerprints) != {PIN}:
        raise ValueError("Unexpected signer")
    package = subprocess.check_output([aapt, "dump", "badging", apk]).decode("utf-8", "replace")
    match = re.search(r"^package: name='dev\.hyperears' versionCode='(\d+)' versionName='([^']+)'", package)
    if not match or match[2] != version or "application-debuggable" in package:
        raise ValueError("Unexpected package or version")
    commit = subprocess.check_output(["git", "rev-parse", f"refs/tags/v{version}^{{commit}}"], cwd=root).strip()
    with zipfile.ZipFile(apk) as z:
        if commit not in z.read("META-INF/version-control-info.textproto") or z.testzip():
            raise ValueError("Invalid archive or source mismatch")
    print(f"v{version} ({match[1]}) {actual}")
    return apk, actual, int(match[1])


def release(root, version, build_tools, previous, archive_root, apply):
    """Keep the published download. Only matching mirrors and one named predecessor may retire."""
    apk, actual, code = check_release(root, version, build_tools)
    targets = {}
    for channel in ("lsposed", "distribution", "actions"):
        folder = checked(root, f".analysis/release-{version}/{channel}")
        for path in folder.glob(f"HyperEars-v{version}*.apk"):
            checked(root, path.relative_to(root).as_posix())
            if sha(path) == actual:
                targets[path] = actual
                sidecar = checked(root, path.relative_to(root).as_posix() + ".sha256")
                if sidecar.exists() and sidecar.read_text().split() == [actual, path.name]:
                    targets[sidecar] = sha(sidecar)
    if previous and re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+", previous):
        old = checked(root, f".analysis/release-{previous}/github/HyperEars-v{previous}.apk")
        if old.exists():
            _, old_sha, old_code = check_release(root, previous, build_tools)
            if code <= old_code:
                raise ValueError("The replacement must have a higher version code")
            pair = [old, old.with_suffix(".apk.sha256")]
            targets.update({old: old_sha, pair[1]: sha(pair[1])})
            if apply:
                if not archive_root or not archive_root.is_absolute() or not archive_root.is_dir():
                    raise ValueError("Private archive root unavailable")
                entries = {p.relative_to(root).as_posix(): {"size": p.stat().st_size, "sha256": targets[p]}
                           for p in pair}
                archive = archive_root / f"replaced-by-{version}" / f"release-{previous}.zip"
                backup(root, archive, entries, {"replaced_by": version, "version": previous})
                print(f"Verified {archive}")
    elif previous:
        raise ValueError("Expected previous version X.Y.Z")
    for path, expected in targets.items():
        print(path.relative_to(root))
        if apply:
            checked(root, path.relative_to(root).as_posix())
            if sha(apk) != actual or sha(path) != expected:
                raise ValueError("Release files changed during closeout")
            path.unlink()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="action", required=True)
    finish_cmd = commands.add_parser("finish")
    finish_cmd.add_argument("run")
    publish = commands.add_parser("release")
    publish.add_argument("version")
    publish.add_argument("--build-tools", type=Path, required=True)
    publish.add_argument("--previous")
    for cmd in (finish_cmd, publish):
        cmd.add_argument("--archive-root", type=Path, default=os.getenv("HYPEREARS_ARCHIVE_ROOT"))
        cmd.add_argument("--apply", action="store_true")
    commands.add_parser("verify").add_argument("archive", type=Path)
    restore = commands.add_parser("restore")
    restore.add_argument("archive", type=Path)
    restore.add_argument("destination", type=Path)
    args = parser.parse_args()
    if args.action == "finish":
        finish(ROOT, args.run, args.archive_root, args.apply)
    elif args.action == "release":
        release(ROOT, args.version, args.build_tools, args.previous, args.archive_root, args.apply)
    else:
        dest = None
        if args.action == "restore":
            dest = args.destination
            dest.mkdir(exist_ok=False)
        print(f"Verified {len(verify(args.archive, dest)['files'])} files")


if __name__ == "__main__":
    main()
