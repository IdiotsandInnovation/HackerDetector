#!/usr/bin/env python3
"""Collects the per-version jars into dist/, merging runs of consecutive Minecraft versions whose
compiled classes are byte-identical into one jar with a version range.

Every version is compiled separately (so every referenced class/method/field is checked against that
exact version); identical output simply means one file can serve all of them.

usage: tools/package.py <platform> <version>...   (versions in ascending order)
"""
import hashlib
import io
import json
import re
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
METADATA = {"fabric.mod.json", "META-INF/mods.toml", "META-INF/neoforge.mods.toml", "META-INF/MANIFEST.MF"}


def find_jar(platform, version):
    libs = ROOT / platform / "build" / version / "libs"
    jars = [j for j in libs.glob("*.jar") if not j.name.endswith("-sources.jar")] if libs.is_dir() else []
    return jars[0] if len(jars) == 1 else None


def signature(jar):
    h = hashlib.sha256()
    with zipfile.ZipFile(jar) as z:
        for name in sorted(z.namelist()):
            if name in METADATA or name.endswith("/"):
                continue
            h.update(name.encode())
            h.update(z.read(name))
    return h.hexdigest()


def rewrite(src, dest, first, last):
    single = first == last
    with zipfile.ZipFile(src) as zin, zipfile.ZipFile(dest, "w", zipfile.ZIP_DEFLATED) as zout:
        for info in zin.infolist():
            data = zin.read(info.filename)
            if info.filename == "fabric.mod.json":
                meta = json.loads(data)
                meta["depends"]["minecraft"] = f"={first}" if single else f">={first} <={last}"
                meta["version"] = re.sub(r"\+.*$", "", meta["version"]) + "+" + label(first, last)
                data = (json.dumps(meta, indent=2) + "\n").encode()
            elif info.filename in ("META-INF/mods.toml", "META-INF/neoforge.mods.toml"):
                text = data.decode()
                text = re.sub(r'versionRange = "\[[^\]]*\]"', f'versionRange = "[{first},{last}]"', text)
                data = text.encode()
            zout.writestr(info, data)


def label(first, last):
    return first if first == last else f"{first}-{last}"


def main():
    platform, versions = sys.argv[1], sys.argv[2:]
    dist = ROOT / "dist"
    dist.mkdir(exist_ok=True)
    groups = []  # [first, last, sig, jar]
    missing = []
    for v in versions:
        jar = find_jar(platform, v)
        if jar is None:
            missing.append(v)
            groups.append(None)  # break the run: never merge across a version that did not build
            continue
        sig = signature(jar)
        if groups and groups[-1] is not None and groups[-1][2] == sig:
            groups[-1][1] = v
        else:
            groups.append([v, v, sig, jar])
    for g in groups:
        if g is None:
            continue
        first, last, _, jar = g
        base = re.sub(r"\+.*$", "", jar.stem)
        out = dist / f"{base}+{label(first, last)}.jar"
        rewrite(jar, out, first, last)
        print(f"{out.name}")
    if missing:
        print(f"WARNING {platform}: no jar for {' '.join(missing)}", file=sys.stderr)
        sys.exit(1)


if __name__ == "__main__":
    main()
