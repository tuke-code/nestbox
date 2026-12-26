#!/usr/bin/env python3
"""Android 7.1's Music app starts.

Its service opens its preferences for every app to read and write, which
Android 7 refuses with a SecurityException for apps that target it: Music
crashed as soon as it was opened. Nothing else reads them.

Usage: prefs7.py <packages/apps/Music> (a clean checkout of
MediaPlaybackService.java)
"""
import sys
from pathlib import Path

path = Path(sys.argv[1]) / "src/com/android/music/MediaPlaybackService.java"
with open(path, encoding="utf-8", newline="") as f:
    s = f.read()

old = 'getSharedPreferences("Music", MODE_WORLD_READABLE | MODE_WORLD_WRITEABLE)'
if s.count(old) != 1:
    sys.exit(f"prefs7.py: expected one match in {path}")
s = s.replace(old, 'getSharedPreferences("Music", MODE_PRIVATE)')

with open(path, "w", encoding="utf-8", newline="") as f:
    f.write(s)
print(f"prefs7.py: patched {path}")
