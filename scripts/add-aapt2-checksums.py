#!/usr/bin/env python3
"""Gradle records aapt2 for the host OS only. Add the missing Linux or macOS checksum from Google Maven."""
import hashlib
import re
import sys
import urllib.request

BASE = "https://dl.google.com/dl/android/maven2/com/android/tools/build/aapt2"
ENTRY = re.compile(r'( *)<artifact name="aapt2-([0-9][^"]*)-(linux|osx)\.jar">.*?</artifact>\n', re.S)


def fetch(url):
    with urllib.request.urlopen(url, timeout=120) as response:
        return response.read()


def checksum(version, os_name):
    url = f"{BASE}/{version}/aapt2-{version}-{os_name}.jar"
    jar = fetch(url)
    if hashlib.sha1(jar).hexdigest() != fetch(url + ".sha1").decode().strip():
        sys.exit(f"checksum mismatch for {url}")
    return hashlib.sha256(jar).hexdigest()


def main(path):
    with open(path, encoding="utf-8") as f:
        text = f.read()
    present = {(m[2], m[3]) for m in ENTRY.finditer(text)}
    for version, have in sorted(present):
        want = "osx" if have == "linux" else "linux"
        if (version, want) in present:
            continue
        match = next(m for m in ENTRY.finditer(text) if (m[2], m[3]) == (version, have))
        pad = match[1]
        entry = (
            f'{pad}<artifact name="aapt2-{version}-{want}.jar">\n'
            f'{pad}   <sha256 value="{checksum(version, want)}" origin="Google Maven"/>\n'
            f"{pad}</artifact>\n"
        )
        at = match.start() if want == "linux" else match.end()
        text = text[:at] + entry + text[at:]
        print(f"added aapt2 {version} {want}")
    with open(path, "w", encoding="utf-8") as f:
        f.write(text)


if __name__ == "__main__":
    main(sys.argv[1])
