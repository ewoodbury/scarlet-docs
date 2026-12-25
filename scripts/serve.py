#!/usr/bin/env python3
"""Serve the site locally, rebuilding when a source file changes.

Standard library only. Polls content/, examples/, style.css, and
scripts/build.py every half second; on a change it runs `make build`
(the equivalent of `python3 scripts/build.py`) and keeps serving.
"""
from __future__ import annotations

import os
import subprocess
import sys
import threading
import time
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
WATCH = [ROOT / "content", ROOT / "examples", ROOT / "style.css", ROOT / "scripts" / "build.py"]


def snapshot() -> dict[Path, float]:
    state: dict[Path, float] = {}
    for path in WATCH:
        if path.is_dir():
            for item in path.rglob("*"):
                if item.is_file():
                    state[item] = item.stat().st_mtime
        elif path.exists():
            state[path] = path.stat().st_mtime
    return state


def build() -> None:
    result = subprocess.run(
        [sys.executable, str(ROOT / "scripts" / "build.py")], cwd=ROOT, capture_output=True, text=True
    )
    if result.returncode:
        print(result.stdout + result.stderr, file=sys.stderr)
        print("build failed; serving last good output", file=sys.stderr)
    else:
        print(result.stdout.strip())


def watch(stop: threading.Event) -> None:
    state = snapshot()
    while not stop.wait(0.5):
        new = snapshot()
        if new != state:
            state = new
            print("change detected, rebuilding...")
            build()


def main() -> int:
    port = int(os.environ.get("PORT", "8000"))
    build()
    stop = threading.Event()
    thread = threading.Thread(target=watch, args=(stop,), daemon=True)
    thread.start()
    handler = partial(SimpleHTTPRequestHandler, directory=str(ROOT))
    print(f"serving http://localhost:{port}/ (rebuilds on change; Ctrl-C to stop)")
    try:
        ThreadingHTTPServer(("127.0.0.1", port), handler).serve_forever()
    except KeyboardInterrupt:
        pass
    stop.set()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
