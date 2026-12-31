"""Listings that pages take from the programs in examples/.

`source=examples/Guide.java` is the whole file. `source=examples/Guide.java#query` is the part
between the lines `// [query]` and `// [/query]`, moved to the left margin.
"""
from __future__ import annotations

import re
import textwrap
from pathlib import Path

MARKER_RE = re.compile(r"^\s*// \[/?[a-z-]+\]\s*$")


def listing(root: Path, source: str) -> str:
    """The text of `source`. Raises ValueError when the file or the part is missing."""
    name, _, part = source.partition("#")
    path = root / name
    if not name.startswith("examples/") or not path.is_file():
        raise ValueError(f"source file {name} is not under examples/")
    text = path.read_text(encoding="utf-8")
    if not part:
        return text.rstrip("\n")
    lines = text.split("\n")
    marks = [line.strip() for line in lines]
    first, last = f"// [{part}]", f"// [/{part}]"
    if marks.count(first) != 1 or marks.count(last) != 1 or marks.index(first) > marks.index(last):
        raise ValueError(f"{name} has no single part named {part}")
    body = lines[marks.index(first) + 1 : marks.index(last)]
    kept = [line for line in body if not MARKER_RE.match(line)]
    return textwrap.dedent("\n".join(kept)).strip("\n")
