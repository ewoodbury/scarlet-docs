#!/usr/bin/env python3
"""Static checks for the scarlet-docs site. Standard library only."""
from __future__ import annotations

import sys
import urllib.parse
from html.parser import HTMLParser
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DOCS = ROOT / "docs"
VOID = {
    "area", "base", "br", "col", "embed", "hr", "img", "input", "link",
    "meta", "param", "source", "track", "wbr",
}


class Page(HTMLParser):
    def __init__(self) -> None:
        super().__init__(convert_charrefs=True)
        self.ids: list[str] = []
        self.links: list[str] = []
        self.assets: list[str] = []
        self.images: list[tuple[str, str]] = []
        self.h1_count = 0
        self.script_count = 0
        self.sources: dict[str, str] = {}
        self._stack: list[str] = []
        self._source_path: str | None = None
        self._source_depth = 0
        self._source_buf: list[str] = []

    def handle_starttag(self, tag: str, attrs: list[tuple[str, str | None]]) -> None:
        a = dict(attrs)
        if "id" in a and a["id"]:
            self.ids.append(a["id"])
        if tag == "a" and a.get("href"):
            self.links.append(a["href"])
        if tag == "link" and a.get("href"):
            self.assets.append(a["href"])
        if tag == "img":
            self.images.append((a.get("src") or "", a.get("alt") or ""))
        if tag == "h1":
            self.h1_count += 1
        if tag == "script":
            self.script_count += 1
        if tag not in VOID:
            self._stack.append(tag)
        if tag == "pre" and a.get("data-source"):
            self._source_path = a["data-source"]
            self._source_depth = len(self._stack)
            self._source_buf = []

    def handle_startendtag(self, tag: str, attrs: list[tuple[str, str | None]]) -> None:
        # All self-closing tags in these pages are decorative SVG elements.
        return

    def handle_endtag(self, tag: str) -> None:
        if (
            tag == "pre"
            and self._source_path is not None
            and len(self._stack) == self._source_depth
        ):
            self.sources[self._source_path] = "".join(self._source_buf)
            self._source_path = None
        for i in range(len(self._stack) - 1, -1, -1):
            if self._stack[i] == tag:
                del self._stack[i:]
                break

    def handle_data(self, data: str) -> None:
        if self._source_path is not None:
            self._source_buf.append(data)


def check() -> list[str]:
    errors: list[str] = []
    pages = [ROOT / "index.html"] + sorted(DOCS.glob("*.html"))

    for page in pages:
        rel = page.relative_to(ROOT)
        parser = Page()
        parser.feed(page.read_text(encoding="utf-8"))
        parser.close()

        if parser.h1_count != 1:
            errors.append(f"{rel}: expected one h1, found {parser.h1_count}")
        # The Quickstart page alone may carry one script: the agent-copy button.
        # The Search page alone may carry one script: ../search.js.
        allowed_scripts = (
            rel.as_posix() == "docs/quickstart.html" or rel.as_posix() == "docs/search.html"
        )
        if parser.script_count and not (allowed_scripts and parser.script_count == 1):
            errors.append(f"{rel}: contains a script tag")
        if len(parser.ids) != len(set(parser.ids)):
            errors.append(f"{rel}: duplicate id attribute")

        for href in parser.links:
            if href.startswith(("http://", "https://", "mailto:")):
                continue
            if href.startswith("#"):
                if len(href) == 1 or href[1:] not in parser.ids:
                    errors.append(f"{rel}: missing anchor {href}")
                continue
            target = (page.parent / urllib.parse.unquote(href.split("#")[0])).resolve()
            if not target.exists():
                # Scaladoc is generated after the lightweight site check in deployment.
                if (
                    target == (DOCS / "api" / "index.html").resolve()
                    and not (DOCS / "api").exists()
                    and "--require-api" not in sys.argv
                ):
                    continue
                errors.append(f"{rel}: missing link target {href}")

        for asset in parser.assets:
            if asset.startswith(("http://", "https://")):
                continue
            if not (page.parent / asset).resolve().exists():
                errors.append(f"{rel}: missing asset {asset}")

        for src, alt in parser.images:
            if not (page.parent / src).resolve().exists():
                errors.append(f"{rel}: missing image {src}")
            if not alt.strip():
                errors.append(f"{rel}: image without alt text {src}")

        for source_path, captured in parser.sources.items():
            source_file = (ROOT / source_path).resolve()
            if not source_file.exists():
                errors.append(f"{rel}: data-source file missing: {source_path}")
                continue
            expected = source_file.read_text(encoding="utf-8").rstrip("\n")
            if captured.rstrip("\n") != expected:
                errors.append(f"{rel}: listing differs from {source_path}")

    for css in ROOT.glob("*.css"):
        text = css.read_text(encoding="utf-8")
        if text.count("{") != text.count("}"):
            errors.append(f"{css.name}: unbalanced braces")

    for top in ("index.html", "style.css", "favicon.svg", "CNAME", ".nojekyll"):
        if not (ROOT / top).exists():
            errors.append(f"missing top-level file: {top}")
    for page in ("index.html", "quickstart.html", "execution.html", "sql.html", "java.html", "benchmarks.html"):
        if not (DOCS / page).exists():
            errors.append(f"missing docs page: docs/{page}")

    return errors


def main() -> int:
    errors = check()
    if errors:
        for error in errors:
            print(f"error: {error}", file=sys.stderr)
        return 1
    pages = 1 + len(list(DOCS.glob("*.html")))
    print(f"ok: {pages} pages checked")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
