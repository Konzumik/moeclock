#!/usr/bin/env python3
"""Downloads Moe-Counter digit themes into tools/themes/<theme>/0-9.<gif|png>.

  python3 tools/fetch-theme.py original-new booru-lewd

The pictures belong to their authors (Moe-Counter's MIT license excludes its themes), so they are fetched for your
own build and never committed: tools/themes/ is in .gitignore.
"""
import os
import sys
import urllib.error
import urllib.request

RAW = "https://raw.githubusercontent.com/journey-ad/Moe-Counter/master/assets/theme"
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "themes")


def fetch(theme):
    folder = os.path.join(OUT, theme)
    os.makedirs(folder, exist_ok=True)
    for digit in range(10):
        if any(os.path.exists(os.path.join(folder, f"{digit}.{ext}")) for ext in ("gif", "png")):
            continue
        for ext in ("gif", "png"):
            try:
                with urllib.request.urlopen(f"{RAW}/{theme}/{digit}.{ext}", timeout=20) as r:
                    data = r.read()
            except urllib.error.HTTPError as e:
                if e.code == 404:
                    continue
                raise
            with open(os.path.join(folder, f"{digit}.{ext}"), "wb") as f:
                f.write(data)
            break
        else:
            sys.exit(f"{theme}: no digit {digit} (is the theme name right? see github.com/journey-ad/Moe-Counter)")
    print(f"{theme}: {folder}")


if __name__ == "__main__":
    if len(sys.argv) < 2:
        sys.exit(__doc__)
    for name in sys.argv[1:]:
        fetch(name)
