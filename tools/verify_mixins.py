#!/usr/bin/env python3
"""Checks that every mixin target (class, injected method, accessor field) in a preprocessed build exists
in that exact Minecraft jar. The compiler can't catch this: a missing target only fails when the game loads.

usage: tools/verify_mixins.py <preprocessed java dir> <minecraft jar (Mojang names)>
"""
import re
import subprocess
import sys
from pathlib import Path

JAVAP = next(Path.home().glob(".gradle/jdks/eclipse_adoptium-25*/bin/javap"))


def members(jar, cls, cache={}):
    key = (jar, cls)
    if key not in cache:
        out = subprocess.run([str(JAVAP), "-p", "-cp", jar, cls], capture_output=True, text=True)
        if out.returncode != 0:
            cache[key] = None
        else:
            names = set()
            for line in out.stdout.splitlines():
                m = re.search(r"([\w$]+)\(", line)
                if m:
                    names.add(m.group(1))
                m = re.search(r"\s([\w$]+);$", line)
                if m:
                    names.add(m.group(1))
            cache[key] = names
    return cache[key]


def main():
    src, jar = Path(sys.argv[1]), sys.argv[2]
    problems = []
    for f in src.rglob("mixin/*.java"):
        text = f.read_text()
        m = re.search(r"@Mixin\((\w+)\.class\)", text)
        if not m:
            continue
        simple = m.group(1)
        imp = re.search(r"import ([\w.]+\." + simple + r");", text)
        cls = imp.group(1) if imp else simple
        names = members(jar, cls)
        if names is None:
            problems.append(f"{f.name}: class {cls} not found")
            continue
        for target in re.findall(r'method = "([\w$]+)(?:\([^"]*)?"', text) + re.findall(r'@Accessor\("([\w$]+)"\)', text):
            if target not in names:
                problems.append(f"{f.name}: {cls}.{target} not found")
    for p in problems:
        print("MIXIN TARGET MISSING: " + p)
    sys.exit(1 if problems else 0)


if __name__ == "__main__":
    main()
