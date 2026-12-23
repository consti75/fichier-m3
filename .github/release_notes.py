#!/usr/bin/env python3
"""Text für einen GitHub-Release: Neuigkeiten aus .github/releases/<version>.md (alle Versionen nach
dem letzten Release bis zur aktuellen, neueste zuerst) in die Vorlage .github/release-notes.md einsetzen.

Aufruf: release_notes.py <version> <letzte veröffentlichte Version>"""
import pathlib
import sys

here = pathlib.Path(__file__).parent


def key(version):
    return tuple(int(p) for p in version.split(".")) + (0,) * (4 - len(version.split(".")))


current, last = sys.argv[1], sys.argv[2]
files = [f for f in (here / "releases").glob("*.md") if key(last) < key(f.stem) <= key(current)]
news = "\n\n".join(
    f"### What's new in {f.stem} / Neu in {f.stem}\n{f.read_text(encoding='utf-8').strip()}"
    for f in sorted(files, key=lambda f: key(f.stem), reverse=True)
)
print((here / "release-notes.md").read_text(encoding="utf-8").replace("<!-- NEWS -->", news).strip())
