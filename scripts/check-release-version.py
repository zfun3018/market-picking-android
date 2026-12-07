"""Stop a mismatched tag from becoming the app's public update version."""
import pathlib
import re
import sys

config = pathlib.Path("android/app/build.gradle").read_text(encoding="utf-8")
version = re.search(r'versionName\s+"([^"]+)"', config).group(1)
tag = sys.argv[1]
if tag != "v" + version or not re.fullmatch(r"v\d{1,6}\.\d{1,6}(?:\.\d{1,6})?", tag):
    raise SystemExit("Release tag must equal v" + version)
print("Release version verified:", tag)
