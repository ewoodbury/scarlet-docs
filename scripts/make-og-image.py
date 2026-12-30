#!/usr/bin/env python3
"""Generate og-image.png (1200x630) matching the site header.

Renders a small HTML card (triangle mark, serif title, tagline,
one-sentence description) with headless Chrome and saves the
screenshot as og-image.png. Run once; the image is a committed asset.
"""
from __future__ import annotations

import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CHROME = Path("/Applications/Google Chrome.app/Contents/MacOS/Google Chrome")

HTML = """<!doctype html>
<html lang="en"><head><meta charset="utf-8"><style>
  * { margin: 0; padding: 0; box-sizing: border-box; }
  body { width: 1200px; height: 630px; background: #fff; font-family: -apple-system, "Helvetica Neue", Arial, sans-serif; }
  .card { display: flex; align-items: flex-start; gap: 44px; padding: 130px 96px; height: 630px; }
  .mark { flex: none; width: 84px; height: 84px; color: #ff2400; }
  h1 { font-family: Georgia, "Times New Roman", serif; font-size: 96px; font-weight: 700;
       letter-spacing: -0.03em; color: #161616; line-height: 1; }
  .tagline { margin-top: 20px; font-size: 34px; color: #55554f; }
  ul.points { list-style: none; margin-top: 24px; }
  ul.points li { font-size: 29px; line-height: 1.5; color: #1c1c1c; }
  ul.points li::before { content: ">"; color: #ff2400; font-weight: 700; margin-right: 14px; }
</style></head><body>
  <div class="card">
    <svg class="mark" viewBox="0 0 32 32" aria-hidden="true"><path d="M10 7l14 9-14 9" fill="none" stroke="currentColor" stroke-width="4.5" stroke-linejoin="miter"/></svg>
    <div>
      <h1>Scarlet</h1>
      <p class="tagline">A single-node, accelerated query engine for the JVM</p>
      <ul class="points">
        <li>100% Scala 3: no native extensions or JNI</li>
        <li>~3&times; faster than local Spark 4.0.0</li>
        <li>SQL</li>
        <li>Type-safe datasets</li>
      </ul>
    </div>
  </div>
</body></html>
"""


def main() -> int:
    if not CHROME.exists():
        print(f"error: Chrome not found at {CHROME}", file=sys.stderr)
        return 1
    with tempfile.TemporaryDirectory() as tmp:
        page = Path(tmp) / "card.html"
        page.write_text(HTML, encoding="utf-8")
        out = Path(tmp) / "og-image.png"
        result = subprocess.run(
            [
                str(CHROME),
                "--headless=new",
                "--disable-gpu",
                "--no-sandbox",
                "--hide-scrollbars",
                "--force-device-scale-factor=1",
                f"--window-size=1200,630",
                f"--screenshot={out}",
                page.as_uri(),
            ],
            capture_output=True,
            text=True,
        )
        if result.returncode or not out.exists():
            print(result.stdout + result.stderr, file=sys.stderr)
            print("error: Chrome screenshot failed", file=sys.stderr)
            return 1
        (ROOT / "og-image.png").write_bytes(out.read_bytes())
    print(f"wrote og-image.png (1200x630, {(ROOT / 'og-image.png').stat().st_size} bytes)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
