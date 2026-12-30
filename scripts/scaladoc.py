#!/usr/bin/env python3
"""Generate Scaladoc for the published Scarlet modules into docs/api/.

Standard library only. Takes a checkout of ewoodbury/scarlet, runs its sbt
`Compile / doc` for every published module, copies each module's generated
`target/scala-*/api/` tree to `docs/api/<module>/`, and writes a
`docs/api/index.html` listing the modules and the Scarlet commit used.
Fails if any public-facing module has no generated index.
"""
from __future__ import annotations

import argparse
import html
import os
import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DEFAULT_OUTPUT = ROOT / "docs" / "api"

# Published modules with their own sources: every project in build.sbt except
# scarlet (an aggregate with no sources of its own), scarlet-tests, scarlet-bench,
# scarlet-crossengine and the root aggregator.
MODULES = [
    "scarlet-api",
    "scarlet-core",
    "scarlet-runtime",
    "scarlet-execution",
    "scarlet-columnar",
    "scarlet-sql",
    "scarlet-io",
    "scarlet-parquet",
]


def run(command: list[str], cwd: Path) -> None:
    print("+", " ".join(command), flush=True)
    subprocess.run(command, cwd=cwd, check=True)


def doc_tree(scarlet_dir: Path, module: str) -> Path | None:
    matches = sorted((scarlet_dir / "modules" / module / "target").glob("scala-*/api/index.html"))
    if not matches:
        return None
    return matches[0].parent


def write_index(output: Path, scarlet_dir: Path, modules: list[str]) -> None:
    try:
        commit = subprocess.run(
            ["git", "-C", str(scarlet_dir), "rev-parse", "--short", "HEAD"],
            capture_output=True,
            text=True,
            check=True,
        ).stdout.strip()
    except subprocess.CalledProcessError:
        commit = "unknown"
    rows = "\n".join(
        f'      <li><a href="{module}/index.html">{html.escape(module)}</a></li>'
        for module in modules
    )
    index = f"""<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<title>Scala API &middot; Scarlet</title>
<link rel="stylesheet" href="../../style.css">
</head>
<body>
<main>
<h1>Scala API</h1>
<p>Generated Scaladoc for the published Scarlet modules, built from
<code>{html.escape(commit)}</code> of <a href="https://github.com/ewoodbury/scarlet">ewoodbury/scarlet</a>.</p>
<ul>
{rows}
</ul>
</main>
</body>
</html>
"""
    (output / "index.html").write_text(index, encoding="utf-8")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--scarlet-dir",
        default=None,
        help="checkout of ewoodbury/scarlet (default: $SCARLET_DIR or ../scarlet)",
    )
    parser.add_argument(
        "--output",
        default=None,
        help="directory to receive the generated API docs (default: docs/api)",
    )
    args = parser.parse_args()

    scarlet_dir = Path(
        args.scarlet_dir or os.environ.get("SCARLET_DIR") or ROOT.parent / "scarlet"
    ).resolve()
    if not (scarlet_dir / "build.sbt").is_file():
        raise SystemExit(f"no build.sbt in Scarlet checkout: {scarlet_dir}")
    output = Path(args.output).resolve() if args.output else DEFAULT_OUTPUT

    run(["sbt", "-batch", *[f"{module}/Compile/doc" for module in MODULES]], scarlet_dir)

    # scarlet-runtime, scarlet-execution and scarlet-columnar expose no public API, so
    # their Scaladoc has no index; the public-facing modules must have one.
    present = []
    for module in MODULES:
        tree = doc_tree(scarlet_dir, module)
        if tree is None:
            print(f"no Scaladoc index for {module} (internal-only module)", flush=True)
            continue
        destination = output / module
        if destination.exists():
            shutil.rmtree(destination)
        shutil.copytree(tree, destination)
        print(f"copied {module} Scaladoc to {destination}", flush=True)
        present.append(module)
    if not present:
        raise SystemExit("no Scaladoc index generated for any published module")
    for module in ("scarlet-api", "scarlet-core", "scarlet-sql", "scarlet-io", "scarlet-parquet"):
        if module not in present:
            raise SystemExit(f"no Scaladoc index generated for public module {module}")
    write_index(output, scarlet_dir, present)
    print(f"wrote {output / 'index.html'}", flush=True)
    return 0


if __name__ == "__main__":
    sys.exit(main())
