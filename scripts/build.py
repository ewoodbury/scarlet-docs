#!/usr/bin/env python3
"""Build the scarlet-docs HTML pages from Markdown sources.

Standard library only. Sources live in content/ and the generated pages are
written to docs/*.html and the root index.html. Generated HTML is not
committed; `make build` (or `make check`) regenerates it.
"""
from __future__ import annotations

import html
import json
import re
import sys
from dataclasses import dataclass
from pathlib import Path

from listings import listing

ROOT = Path(__file__).resolve().parent.parent
CONTENT = ROOT / "content"
DOCS = ROOT / "docs"
PAGES_FILE = CONTENT / "pages.txt"

GITHUB_URL = "https://github.com/ewoodbury/scarlet"
SITE_URL = "https://scarletdev.com"
OG_IMAGE = f"{SITE_URL}/og-image.png"
FOOTER = (
    "Version 0.1.0-SNAPSHOT &middot; Scala 3.9 &middot; JDK 17 or newer "
    "&middot; MIT &middot; not on Maven Central yet"
)
# Prompt copied by the "Set up my agent" button on the API start page.
AGENT_PROMPT = (
    "Please help me set up the Scarlet query engine for my project. "
    "Read https://scarletdev.com/docs/llms-full.txt first: it is the whole API "
    "reference in one file. The repo is at "
    "https://github.com/ewoodbury/scarlet. "
    "Scarlet is 0.1.0-SNAPSHOT and not on Maven Central yet, so build from "
    "source with 'sbt publishLocal' and add "
    '"com.ewoodbury" %% "scarlet" % "0.1.0-SNAPSHOT" to my build, '
    'with "scarlet-parquet" and "scarlet-io" if I need files '
    "(JDK 17+, Scala 3.9.0). "
    "Use SQL for work on tables, and check the 'Not supported' list of the SQL "
    "language page before using less common SQL. Verify your code by compiling "
    "and running it."
)
AGENT_COPY_HTML = (
    '<p class="agent-copy-wrap"><button type="button" class="agent-copy" '
    'aria-label="Copy agent setup prompt">Set up my agent</button></p>'
)
AGENT_COPY_SCRIPT = (
    "<script>\n"
    f"const AGENT_PROMPT = {AGENT_PROMPT!r};\n"
    "document.querySelectorAll('.agent-copy').forEach((button) => {\n"
    "  button.addEventListener('click', async () => {\n"
    "    try {\n"
    "      await navigator.clipboard.writeText(AGENT_PROMPT);\n"
    "      button.textContent = 'Copied!';\n"
    "    } catch {\n"
    "      button.textContent = 'Copy failed';\n"
    "    }\n"
    "    setTimeout(() => { button.textContent = 'Set up my agent'; }, 2000);\n"
    "  });\n"
    "});\n"
    "</script>"
)


class BuildError(Exception):
    """A Markdown source or page-list problem."""


@dataclass(frozen=True)
class PageInfo:
    slug: str
    rail: str
    description: str
    section: str = "Documentation"
    depth: int = 0
    external_href: str | None = None


@dataclass
class ParsedPage:
    title_html: str
    title_plain: str
    body: str
    toc: list[tuple[str, str]]
    ids: set[str]


def esc(text: str) -> str:
    return html.escape(text, quote=False)


def attr(text: str) -> str:
    return html.escape(text, quote=True)


def load_manifest() -> list[PageInfo]:
    pages: list[PageInfo] = []
    seen: set[str] = set()
    section = "Documentation"
    for lineno, raw in enumerate(PAGES_FILE.read_text(encoding="utf-8").splitlines(), 1):
        if raw.startswith("## "):
            section = raw[3:].strip()
            if not section:
                raise BuildError(f"{PAGES_FILE.relative_to(ROOT)}:{lineno}: empty section heading")
            continue
        if not raw.strip() or raw.lstrip().startswith("#"):
            continue
        # Two leading spaces make the entry a subpage of the previous page.
        depth = 1 if raw.startswith("  ") else 0
        line = raw.strip()
        if line.startswith("* "):
            parts = [part.strip() for part in line[2:].split("|")]
            if len(parts) != 2 or not all(parts):
                raise BuildError(
                    f"{PAGES_FILE.relative_to(ROOT)}:{lineno}: expected * Label | href"
                )
            pages.append(PageInfo("", parts[0], "", section, depth, external_href=parts[1]))
            continue
        parts = [part.strip() for part in line.split("|")]
        if len(parts) != 3 or not all(parts):
            raise BuildError(
                f"{PAGES_FILE.relative_to(ROOT)}:{lineno}: expected slug | rail label | description"
            )
        slug, rail, description = parts
        if not re.fullmatch(r"[a-z0-9][a-z0-9-]*", slug):
            raise BuildError(f"{PAGES_FILE.relative_to(ROOT)}:{lineno}: invalid slug {slug!r}")
        if slug in seen:
            raise BuildError(f"{PAGES_FILE.relative_to(ROOT)}:{lineno}: duplicate slug {slug!r}")
        if depth and (not pages or pages[-1].depth or pages[-1].external_href):
            raise BuildError(
                f"{PAGES_FILE.relative_to(ROOT)}:{lineno}: subpage has no parent page"
            )
        seen.add(slug)
        pages.append(PageInfo(slug, rail, description, section, depth))
    if not any(page.slug for page in pages):
        raise BuildError(f"{PAGES_FILE.relative_to(ROOT)}: no pages listed")
    return pages


# Inline Markdown ---------------------------------------------------------

ESCAPABLE = set(r"\`*_{}[]()#+-.!|>")


def _find_close(src: str, start: int, open_ch: str, close_ch: str) -> int:
    depth = 1
    i = start
    while i < len(src):
        ch = src[i]
        if ch == "\\":
            i += 2
            continue
        if ch == "`":
            j = i
            while j < len(src) and src[j] == "`":
                j += 1
            ticks = src[i:j]
            end = src.find(ticks, j)
            if end != -1:
                i = end + len(ticks)
                continue
        if ch == open_ch:
            depth += 1
        elif ch == close_ch:
            depth -= 1
            if depth == 0:
                return i
        i += 1
    return -1


def render_inline(src: str) -> tuple[str, str]:
    """Render inline Markdown to HTML and plain text."""
    out: list[str] = []
    plain: list[str] = []
    i = 0
    n = len(src)
    while i < n:
        ch = src[i]
        if ch == "\\" and i + 1 < n and src[i + 1] in ESCAPABLE:
            literal = src[i + 1]
            out.append(esc(literal))
            plain.append(literal)
            i += 2
            continue
        if ch == "`":
            j = i
            while j < n and src[j] == "`":
                j += 1
            ticks = src[i:j]
            end = src.find(ticks, j)
            if end != -1:
                code = src[j:end]
                if len(code) > 1 and code.startswith(" ") and code.endswith(" ") and code.strip():
                    code = code[1:-1]
                out.append(f"<code>{esc(code)}</code>")
                plain.append(code)
                i = end + len(ticks)
                continue
        image = src.startswith("![", i)
        if image or ch == "[":
            label_start = i + (2 if image else 1)
            close = _find_close(src, label_start, "[", "]")
            if close != -1 and close + 1 < n and src[close + 1] == "(":
                end = _find_close(src, close + 2, "(", ")")
                if end != -1:
                    label = src[label_start:close]
                    url = src[close + 2:end].strip()
                    label_html, label_plain = render_inline(label)
                    if image:
                        out.append(f'<img src="{attr(url)}" alt="{attr(label_plain)}">')
                    else:
                        out.append(f'<a href="{attr(url)}">{label_html}</a>')
                    plain.append(label_plain)
                    i = end + 1
                    continue
        if src.startswith("**", i) or src.startswith("__", i):
            marker = src[i:i + 2]
            end = src.find(marker, i + 2)
            if end != -1:
                inner_html, inner_plain = render_inline(src[i + 2:end])
                out.append(f"<strong>{inner_html}</strong>")
                plain.append(inner_plain)
                i = end + 2
                continue
        if ch in "*_":
            if ch == "_" and 0 < i < n - 1 and src[i - 1].isalnum() and src[i + 1].isalnum():
                out.append(ch)
                plain.append(ch)
                i += 1
                continue
            end = src.find(ch, i + 1)
            if end > i + 1:
                inner_html, inner_plain = render_inline(src[i + 1:end])
                out.append(f"<em>{inner_html}</em>")
                plain.append(inner_plain)
                i = end + 1
                continue
        out.append(esc(ch))
        plain.append(ch)
        i += 1
    return "".join(out), "".join(plain)


# Syntax highlighting -----------------------------------------------------

CODE_KEYWORDS = {
    "abstract", "case", "catch", "class", "def", "do", "else", "end", "enum",
    "export", "extends", "extension", "false", "final", "finally", "for",
    "given", "if", "implicit", "import", "instanceof", "lazy", "match", "new",
    "null", "object", "opaque", "open", "override", "package", "private",
    "protected", "public", "return", "sealed", "static", "super", "then",
    "this", "throw", "trait", "true", "try", "type", "using", "val", "var",
    "void", "while", "with", "yield", "int", "long", "double", "float",
    "boolean", "byte", "short", "char",
}

SQL_KEYWORDS = {
    "all", "and", "as", "asc", "between", "by", "case", "cast", "create",
    "cross", "delete", "desc", "distinct", "else", "end", "except", "exists",
    "false", "from", "full", "group", "having", "in", "inner", "insert",
    "intersect", "into", "is", "join", "left", "like", "limit", "not", "null",
    "offset", "on", "or", "order", "outer", "over", "partition", "range",
    "recursive", "right", "rows", "select", "set", "then", "true", "union",
    "update", "using", "values", "when", "where", "with",
}

SHELL_WORDS = {
    "cd", "export", "git", "gradle", "java", "javac", "make", "mvn", "python3",
    "sbt", "scala",
}


def _highlight_c_like(code: str) -> str:
    out: list[str] = []
    i = 0
    n = len(code)
    while i < n:
        ch = code[i]
        if code.startswith("//", i):
            j = code.find("\n", i)
            if j == -1:
                j = n
            out.append(f'<span class="tok-com">{esc(code[i:j])}</span>')
            i = j
            continue
        if code.startswith("/*", i):
            j = code.find("*/", i + 2)
            j = n if j == -1 else j + 2
            out.append(f'<span class="tok-com">{esc(code[i:j])}</span>')
            i = j
            continue
        if code.startswith('"""', i):
            j = code.find('"""', i + 3)
            j = n if j == -1 else j + 3
            out.append(f'<span class="tok-str">{esc(code[i:j])}</span>')
            i = j
            continue
        if ch in "\"'":
            j = i + 1
            while j < n:
                if code[j] == "\\":
                    j += 2
                    continue
                if code[j] == ch:
                    j += 1
                    break
                if code[j] == "\n":
                    break
                j += 1
            out.append(f'<span class="tok-str">{esc(code[i:j])}</span>')
            i = j
            continue
        if ch.isdigit():
            j = i + 1
            while j < n and (code[j].isalnum() or code[j] in "._"):
                j += 1
            out.append(f'<span class="tok-num">{esc(code[i:j])}</span>')
            i = j
            continue
        if ch.isalpha() or ch in "_$":
            j = i + 1
            while j < n and (code[j].isalnum() or code[j] in "_$"):
                j += 1
            word = code[i:j]
            if word in CODE_KEYWORDS:
                out.append(f'<span class="tok-kw">{word}</span>')
            elif word[0].isupper():
                out.append(f'<span class="tok-typ">{word}</span>')
            else:
                out.append(esc(word))
            i = j
            continue
        out.append(esc(ch))
        i += 1
    return "".join(out)


def _highlight_sql(code: str) -> str:
    out: list[str] = []
    i = 0
    n = len(code)
    while i < n:
        ch = code[i]
        if code.startswith("--", i):
            j = code.find("\n", i)
            if j == -1:
                j = n
            out.append(f'<span class="tok-com">{esc(code[i:j])}</span>')
            i = j
            continue
        if ch in "'\"":
            j = i + 1
            while j < n:
                if code[j] == ch:
                    if j + 1 < n and code[j + 1] == ch:
                        j += 2
                        continue
                    j += 1
                    break
                j += 1
            out.append(f'<span class="tok-str">{esc(code[i:j])}</span>')
            i = j
            continue
        if ch.isdigit():
            j = i + 1
            while j < n and (code[j].isdigit() or code[j] == "."):
                j += 1
            out.append(f'<span class="tok-num">{esc(code[i:j])}</span>')
            i = j
            continue
        if ch.isalpha() or ch == "_":
            j = i + 1
            while j < n and (code[j].isalnum() or code[j] == "_"):
                j += 1
            word = code[i:j]
            if word.lower() in SQL_KEYWORDS:
                out.append(f'<span class="tok-kw">{esc(word)}</span>')
            else:
                out.append(esc(word))
            i = j
            continue
        out.append(esc(ch))
        i += 1
    return "".join(out)


def _highlight_shell(code: str) -> str:
    out: list[str] = []
    i = 0
    n = len(code)
    while i < n:
        ch = code[i]
        if ch == "#":
            j = code.find("\n", i)
            if j == -1:
                j = n
            out.append(f'<span class="tok-com">{esc(code[i:j])}</span>')
            i = j
            continue
        if ch in "'\"":
            j = i + 1
            while j < n and code[j] != ch:
                j += 1
            if j < n:
                j += 1
            out.append(f'<span class="tok-str">{esc(code[i:j])}</span>')
            i = j
            continue
        if ch.isalpha() or ch == "_":
            j = i + 1
            while j < n and (code[j].isalnum() or code[j] in "_-./"):
                j += 1
            word = code[i:j]
            if word in SHELL_WORDS:
                out.append(f'<span class="tok-kw">{esc(word)}</span>')
            else:
                out.append(esc(word))
            i = j
            continue
        out.append(esc(ch))
        i += 1
    return "".join(out)


def highlight(code: str, lang: str) -> str:
    lang = lang.lower()
    if lang in {"scala", "java", "groovy", "gradle", "kotlin", "output"}:
        return _highlight_c_like(code)
    if lang == "sql":
        return _highlight_sql(code)
    if lang in {"sh", "bash", "shell", "zsh"}:
        return _highlight_shell(code)
    return esc(code)


# Block Markdown ----------------------------------------------------------

HEADING_RE = re.compile(r"^(#{1,6})\s+(.*?)\s*$")
ID_RE = re.compile(r"^(.*?)\s*\{#([A-Za-z][A-Za-z0-9_-]*)\}\s*$")
LIST_RE = re.compile(r"^( *)([-*+]|\d+\.)\s+(.*)$")
HR_RE = re.compile(r"^\s*(?:-{3,}|\*{3,}|_{3,})\s*$")
TABLE_SEP_RE = re.compile(r"^:?-{3,}:?$")


def slugify(text: str) -> str:
    slug = re.sub(r"[^a-z0-9]+", "-", text.lower()).strip("-")
    return slug or "section"


def split_table_row(line: str) -> list[str]:
    row = line.strip()
    if row.startswith("|"):
        row = row[1:]
    if row.endswith("|"):
        row = row[:-1]
    return [cell.strip() for cell in row.split("|")]


def table_alignments(line: str) -> list[str] | None:
    if "|" not in line:
        return None
    aligns: list[str] = []
    for cell in split_table_row(line):
        compact = cell.replace(" ", "")
        if not TABLE_SEP_RE.match(compact):
            return None
        if compact.startswith(":") and compact.endswith(":"):
            aligns.append("center")
        elif compact.endswith(":"):
            aligns.append("right")
        else:
            aligns.append("left")
    return aligns


def is_table_start(lines: list[str], i: int) -> bool:
    if i + 1 >= len(lines) or "|" not in lines[i]:
        return False
    aligns = table_alignments(lines[i + 1])
    return aligns is not None and len(aligns) == len(split_table_row(lines[i]))


class MarkdownRenderer:
    def __init__(self, path: Path, lines: list[str]) -> None:
        self.path = path
        self.lines = lines
        self.blocks: list[str] = []
        self.ids: set[str] = set()
        self.toc: list[tuple[str, str]] = []
        self.prev_kind = ""

    def error(self, lineno: int, message: str) -> BuildError:
        return BuildError(f"{self.path.relative_to(ROOT)}:{lineno}: {message}")

    def render_body(self, i: int) -> None:
        lines = self.lines
        while i < len(lines):
            line = lines[i]
            if not line.strip():
                i += 1
                continue
            if line.startswith("```"):
                i = self.code_block(i)
                continue
            heading = HEADING_RE.match(line)
            if heading:
                if len(heading.group(1)) == 1:
                    raise self.error(i + 1, "use only one # title at the top")
                self.heading(len(heading.group(1)), heading.group(2), i + 1)
                i += 1
                continue
            if is_table_start(lines, i):
                i = self.table(i)
                continue
            if line.lstrip().startswith(">"):
                i = self.blockquote(i)
                continue
            item = LIST_RE.match(line)
            if item:
                item_html, i = self.list_block(i, len(item.group(1)))
                self.blocks.append(item_html)
                self.prev_kind = "list"
                continue
            if HR_RE.match(line):
                self.blocks.append("<hr>")
                self.prev_kind = "hr"
                i += 1
                continue
            i = self.paragraph(i)

    def heading(self, level: int, content: str, lineno: int) -> None:
        explicit = None
        match = ID_RE.match(content)
        if match:
            content = match.group(1)
            explicit = match.group(2)
        content_html, content_plain = render_inline(content)
        anchor = explicit or slugify(content_plain)
        if anchor in self.ids:
            raise self.error(lineno, f"duplicate heading id {anchor!r}")
        self.ids.add(anchor)
        self.blocks.append(f'<h{level} id="{attr(anchor)}">{content_html}</h{level}>')
        self.prev_kind = "heading"
        if level == 2:
            self.toc.append((anchor, content_plain))

    def code_block(self, i: int) -> int:
        start = i + 1
        info = self.lines[i][3:].strip()
        i += 1
        code_lines: list[str] = []
        while i < len(self.lines) and not self.lines[i].startswith("```"):
            code_lines.append(self.lines[i])
            i += 1
        if i >= len(self.lines):
            raise self.error(start, "unclosed code fence")
        i += 1
        lang = ""
        source = None
        for part in info.split():
            if part.startswith("source="):
                source = part[len("source="):]
            elif not lang:
                lang = part
            else:
                raise self.error(start, f"unexpected code fence option {part!r}")
        code = "\n".join(code_lines)
        if source and not code.strip():
            try:
                code = listing(ROOT, source)
            except ValueError as exc:
                raise self.error(start, str(exc)) from exc
        attrs = ' class="code"'
        if source:
            attrs += f' data-source="{attr(source)}"'
        self.blocks.append(f"<pre{attrs}><code>{highlight(code, lang)}</code></pre>")
        self.prev_kind = "code"
        return i

    def paragraph(self, i: int) -> int:
        lines = self.lines
        parts: list[str] = []
        while i < len(lines) and lines[i].strip():
            if lines[i].startswith("```") or HEADING_RE.match(lines[i]):
                break
            if LIST_RE.match(lines[i]) or lines[i].lstrip().startswith(">"):
                break
            if is_table_start(lines, i) or HR_RE.match(lines[i]):
                break
            parts.append(lines[i].strip())
            i += 1
        text_html, _ = render_inline(" ".join(parts))
        classes: list[str] = []
        if not self.blocks:
            classes.append("doc-intro")
        elif self.prev_kind == "code":
            classes.append("between")
        elif self.prev_kind == "table":
            classes.append("note")
        cls = f' class="{" ".join(classes)}"' if classes else ""
        self.blocks.append(f"<p{cls}>{text_html}</p>")
        self.prev_kind = "paragraph"
        return i

    def list_block(self, i: int, indent: int) -> tuple[str, int]:
        lines = self.lines
        first = LIST_RE.match(lines[i])
        assert first is not None
        ordered = first.group(2).endswith(".")
        items: list[str] = []
        while i < len(lines):
            line = lines[i]
            if not line.strip():
                j = i + 1
                while j < len(lines) and not lines[j].strip():
                    j += 1
                if j >= len(lines):
                    break
                following = lines[j]
                follow_indent = len(following) - len(following.lstrip(" "))
                match = LIST_RE.match(following)
                if follow_indent > indent or (
                    match and len(match.group(1)) == indent and match.group(2).endswith(".") == ordered
                ):
                    i = j
                    continue
                break
            match = LIST_RE.match(line)
            if not match:
                break
            item_indent = len(match.group(1))
            if item_indent != indent or match.group(2).endswith(".") != ordered:
                break
            i += 1
            text_parts = [match.group(3).strip()]
            nested: list[str] = []
            while i < len(lines):
                nxt = lines[i]
                if not nxt.strip():
                    j = i + 1
                    while j < len(lines) and not lines[j].strip():
                        j += 1
                    if j < len(lines):
                        following = lines[j]
                        follow_indent = len(following) - len(following.lstrip(" "))
                        if follow_indent > indent:
                            i = j
                            continue
                    break
                sub = LIST_RE.match(nxt)
                nxt_indent = len(nxt) - len(nxt.lstrip(" "))
                if sub and len(sub.group(1)) == indent:
                    break
                if nxt_indent > indent:
                    if sub:
                        sub_html, i = self.list_block(i, len(sub.group(1)))
                        nested.append(sub_html)
                    else:
                        text_parts.append(nxt.strip())
                        i += 1
                    continue
                if not sub:
                    text_parts.append(nxt.strip())
                    i += 1
                    continue
                break
            text_html, _ = render_inline(" ".join(text_parts))
            item_html = f"<li>{text_html}"
            for block in nested:
                item_html += "\n" + block
            item_html += "</li>"
            items.append(item_html)
        tag = "ol" if ordered else "ul"
        return f'<{tag} class="list">\n' + "\n".join(items) + f"\n</{tag}>", i

    def blockquote(self, i: int) -> int:
        lines = self.lines
        quoted: list[str] = []
        while i < len(lines) and lines[i].lstrip().startswith(">"):
            line = lines[i].lstrip()[1:]
            if line.startswith(" "):
                line = line[1:]
            quoted.append(line)
            i += 1
        paragraphs: list[str] = []
        buf: list[str] = []
        for line in quoted + [""]:
            if line.strip():
                buf.append(line.strip())
            elif buf:
                text_html, _ = render_inline(" ".join(buf))
                paragraphs.append(f"<p>{text_html}</p>")
                buf = []
        self.blocks.append("<blockquote>\n" + "\n".join(paragraphs) + "\n</blockquote>")
        self.prev_kind = "blockquote"
        return i

    def table(self, i: int) -> int:
        lines = self.lines
        header = split_table_row(lines[i])
        aligns = table_alignments(lines[i + 1])
        assert aligns is not None
        i += 2
        rows: list[list[str]] = []
        while i < len(lines) and lines[i].strip() and "|" in lines[i]:
            cells = split_table_row(lines[i])
            if len(cells) != len(header):
                raise self.error(i + 1, f"table row has {len(cells)} cells; expected {len(header)}")
            rows.append(cells)
            i += 1

        def classes(align: str) -> str:
            if align == "right":
                return ' class="num"'
            if align == "center":
                return ' class="center"'
            return ""

        out = ['<div class="table-wrap">', '  <table class="scores">']
        if any("duckdb" in render_inline(cell)[1].lower() for cell in header):
            out.append('    <caption class="visually-hidden">Selected Scarlet and DuckDB 2.0.0 timings</caption>')
        out.extend(["    <thead>", "      <tr>"])
        for cell, align in zip(header, aligns):
            cell_html, _ = render_inline(cell)
            out.append(f'        <th scope="col"{classes(align)}>{cell_html}</th>')
        out.extend(["      </tr>", "    </thead>", "    <tbody>"])
        rows_col = next(
            (idx for idx, cell in enumerate(header) if render_inline(cell)[1].strip().lower() == "rows"),
            None,
        )
        for cells in rows:
            out.append("      <tr>")
            for idx, (cell, align) in enumerate(zip(cells, aligns)):
                cell_html, cell_plain = render_inline(cell)
                plain = cell_plain.strip()
                if plain.endswith(" faster") and "×" in plain:
                    cell_html = f'<span class="good">{cell_html}</span>'
                elif plain.endswith(" slower") and "×" in plain:
                    cell_html = f'<span class="bad">{cell_html}</span>'
                attrs = classes(align)
                if idx == 0 and rows_col is not None:
                    rows_plain = render_inline(cells[rows_col])[1]
                    attrs += f' data-rows="{attr(rows_plain)}"'
                out.append(f"        <td{attrs}>{cell_html}</td>")
            out.append("      </tr>")
        out.extend(["    </tbody>", "  </table>", "</div>"])
        self.blocks.append("\n".join(out))
        self.prev_kind = "table"
        return i


def parse_source(info: PageInfo) -> ParsedPage:
    path = CONTENT / f"{info.slug}.md"
    if not path.exists():
        raise BuildError(f"missing content source: {path.relative_to(ROOT)}")
    lines = path.read_text(encoding="utf-8").replace("\r\n", "\n").replace("\r", "\n").split("\n")
    i = 0
    while i < len(lines) and not lines[i].strip():
        i += 1
    match = re.match(r"^#\s+(.*?)\s*$", lines[i]) if i < len(lines) else None
    if not match:
        raise BuildError(f"{path.relative_to(ROOT)}:{i + 1}: expected a # title as the first block")
    title_html, title_plain = render_inline(match.group(1))
    renderer = MarkdownRenderer(path, lines)
    renderer.render_body(i + 1)
    return ParsedPage(
        title_html=title_html,
        title_plain=title_plain,
        body="\n\n".join(renderer.blocks),
        toc=renderer.toc,
        ids=renderer.ids,
    )


# Page template -----------------------------------------------------------

def page_href(info: PageInfo) -> str:
    return f"{info.slug}.html"


def render_page(
    info: PageInfo,
    parsed: ParsedPage,
    pages: list[PageInfo],
    body: str,
    toc: list[tuple[str, str]],
    home: bool = False,
) -> str:
    if home:
        page_title = "Scarlet — a columnar query engine for the JVM"
        prefix = ""
        docs_href = "docs/index.html"
        title_tag = "h1"
    else:
        page_title = f"{parsed.title_plain} — {'Scarlet' if info.slug == 'index' else 'Scarlet docs'}"
        prefix = "../"
        docs_href = "index.html"
        title_tag = "p"
    lines: list[str] = [
        "<!doctype html>",
        '<html lang="en">',
        "<head>",
        '  <meta charset="utf-8">',
        '  <meta name="viewport" content="width=device-width, initial-scale=1">',
        f"  <title>{esc(page_title)}</title>",
        f'  <meta name="description" content="{attr(info.description)}">',
        f'  <meta property="og:site_name" content="Scarlet">',
        f'  <meta property="og:title" content="{attr(page_title)}">',
        f'  <meta property="og:description" content="{attr(info.description)}">',
        '  <meta property="og:type" content="website">',
        f'  <meta property="og:url" content="{SITE_URL}/{"index.html" if home else f"docs/{info.slug}.html"}">',
        f'  <meta property="og:image" content="{OG_IMAGE}">',
        '  <meta property="og:image:width" content="1200">',
        '  <meta property="og:image:height" content="630">',
        '  <meta property="og:image:alt" content="Scarlet logo">',
        '  <meta name="twitter:card" content="summary_large_image">',
        f'  <meta name="twitter:title" content="{attr(page_title)}">',
        f'  <meta name="twitter:description" content="{attr(info.description)}">',
        f'  <meta name="twitter:image" content="{OG_IMAGE}">',
        '  <meta name="twitter:site" content="@etmwo">',
        '  <meta name="twitter:creator" content="@etmwo">',
        f'  <link rel="icon" href="{prefix}favicon.svg" type="image/svg+xml">',
        f'  <link rel="stylesheet" href="{prefix}style.css">',
        "</head>",
        '<body id="top">',
        '  <a class="skip" href="#main">Skip to content</a>',
        "",
        '  <div class="page">',
        '    <header class="header">',
        f'      <{title_tag} class="title"><a href="{prefix}index.html"><svg class="mark" viewBox="0 0 32 32" aria-hidden="true"><path d="M10 7l14 9-14 9" fill="none" stroke="currentColor" stroke-width="4.5" stroke-linejoin="miter"/></svg>Scarlet</a></{title_tag}>',
        '      <div class="header__right">',
        '        <p class="tagline">A columnar query engine for the JVM</p>',
        '        <nav class="topnav" aria-label="Primary">',
        f'          <a href="{docs_href}">Docs</a>',
        '          <span aria-hidden="true">&middot;</span>',
        f'          <a href="{prefix}docs/search.html">Search</a>',
        '          <span aria-hidden="true">&middot;</span>',
        f'          <a href="{GITHUB_URL}">GitHub</a>',
        "        </nav>",
        "      </div>",
        "    </header>",
        "",
        '    <div class="layout">',
        '      <main id="main">',
    ]
    body = body.replace("<p>AGENT-COPY-BUTTON</p>", AGENT_COPY_HTML)
    if home:
        body = body.replace('<p class="doc-intro">', '<p class="intro">', 1)
    elif info.slug != "index":
        lines.append(
            f'        <p class="breadcrumb"><a href="index.html">Docs</a> / {esc(parsed.title_plain)}</p>'
        )
    if not home:
        lines.append(f'        <h1 class="doc-title">{parsed.title_html}</h1>')
    if body:
        in_pre = False
        for line in body.split("\n"):
            if in_pre:
                lines.append(line)
                if "</pre>" in line:
                    in_pre = False
            elif line.startswith("<pre"):
                in_pre = "</pre>" not in line
                lines.append("        " + line)
            else:
                lines.append("        " + line if line else "")
    if home:
        lines.extend(["      </main>", "", '      <aside class="rail" aria-label="Page and project links">'])
    elif info.slug == "search":
        lines.extend(["      </main>", "", '      <aside class="rail" aria-label="Documentation">'])
    else:
        lines.extend(["", '        <nav class="doc-nav" aria-label="Docs pages">'])

        real_pages = [page for page in pages if page.slug]
        idx = next(i for i, page in enumerate(real_pages) if page.slug == info.slug)
        prev_page = real_pages[idx - 1] if idx > 0 else None
        next_page = real_pages[idx + 1] if idx + 1 < len(real_pages) else (real_pages[0] if len(real_pages) > 1 else None)
        if prev_page is not None:
            lines.append(f'          <span><a href="{page_href(prev_page)}">&larr; {esc(prev_page.rail)}</a></span>')
        else:
            lines.append("          <span></span>")
        if next_page is not None:
            lines.append(f'          <span><a href="{page_href(next_page)}">{esc(next_page.rail)} &rarr;</a></span>')
        else:
            lines.append("          <span></span>")
        lines.extend(["        </nav>", "      </main>", "", '      <aside class="rail" aria-label="Documentation">'])
    groups: list[tuple[str, list[PageInfo]]] = []
    for page in pages:
        if not groups or groups[-1][0] != page.section:
            groups.append((page.section, []))
        groups[-1][1].append(page)
    for group_index, (name, group_pages) in enumerate(groups):
        lines.extend([
            '        <section class="rail__block">',
            f"          <h2>{esc(name)}</h2>",
            "          <ul>",
        ])
        def rail_href(page: PageInfo) -> str:
            if home:
                if page.external_href:
                    if page.external_href == "../index.html":
                        return "index.html"
                    if page.external_href.startswith(("http://", "https://")):
                        return page.external_href
                    return f"docs/{page.external_href}"
                return f"docs/{page_href(page)}"
            return page.external_href or page_href(page)

        i = 0
        while i < len(group_pages):
            page = group_pages[i]
            href = rail_href(page)
            lines.append(f'            <li><a href="{attr(href)}">{esc(page.rail)}</a></li>')
            children = []
            while i + 1 < len(group_pages) and group_pages[i + 1].depth:
                i += 1
                children.append(group_pages[i])
            if children:
                lines[-1] = lines[-1][:-len("</li>")]
                lines.append('              <ul class="rail__sub">')
                for child in children:
                    child_href = rail_href(child)
                    lines.append(f'                <li><a href="{attr(child_href)}">{esc(child.rail)}</a></li>')
                lines.append("              </ul>")
                lines.append("            </li>")
            i += 1
        if group_index == len(groups) - 1:
            lines.append(f'            <li><a href="{GITHUB_URL}">Source on GitHub</a></li>')
        lines.extend(["          </ul>", "        </section>"])
    lines.extend([
        '        <section class="rail__block">',
        "          <h2>On this page</h2>",
        "          <ul>",
    ])
    for anchor, label in toc:
        lines.append(f'            <li><a href="#{attr(anchor)}">{esc(label)}</a></li>')
    lines.extend([
        "          </ul>",
        "        </section>",
        "      </aside>",
        "    </div>",
        "",
        f'    <footer class="footer">{FOOTER}</footer>',
        "  </div>",
    ])
    if AGENT_COPY_HTML in body:
        lines.append(AGENT_COPY_SCRIPT)
    lines.extend(["</body>", "</html>", ""])
    return "\n".join(lines)


def build_all() -> dict[Path, str]:
    pages = load_manifest()
    parsed = {info.slug: parse_source(info) for info in pages if info.slug}
    outputs: dict[Path, str] = {}
    for info in pages:
        if not info.slug:
            continue
        current = parsed[info.slug]
        body = current.body
        toc = list(current.toc)
        ids = set(current.ids)
        if info.slug == "index":
            items: list[str] = []
            current_section = ""
            for other in pages:
                if not other.slug or other.slug == info.slug:
                    continue
                if other.section != current_section:
                    current_section = other.section
                    items.append(f'<li class="doc-index__section"><h2>{esc(current_section)}</h2></li>')
                other_parsed = parsed[other.slug]
                if other.slug in ids:
                    raise BuildError(
                        f"content/{info.slug}.md: heading id {other.slug!r} collides with a docs home entry"
                    )
                ids.add(other.slug)
                toc.append((other.slug, other_parsed.title_plain))
                item_class = ' class="doc-index__sub"' if other.depth else ""
                items.append(
                    f'<li{item_class}>\n<h2 id="{attr(other.slug)}"><a href="{page_href(other)}">{other_parsed.title_html}</a></h2>\n'
                    f"<p>{esc(other.description)}</p>\n</li>"
                )
            index_html = '<ul class="doc-index">\n' + "\n".join(items) + "\n</ul>"
            body = f"{body}\n\n{index_html}" if body else index_html
        outputs[DOCS / f"{info.slug}.html"] = render_page(info, current, pages, body, toc)
    home_path = CONTENT / "home.md"
    home_parsed = None
    if home_path.exists():
        home_info = PageInfo(
            "home", "Home", "Scarlet is a single-node, accelerated, columnar query engine written in Scala 3."
        )
        home_parsed = parse_source(home_info)
        outputs[ROOT / "index.html"] = render_page(
            home_info, home_parsed, pages, home_parsed.body, list(home_parsed.toc), home=True
        )
    # Search: one JSON index over every page (built with the site, searched
    # in the browser by search.js) and a dedicated Search page. The index is
    # plain text with HTML stripped, so it carries no markup.
    entries = []
    for info in pages:
        if not info.slug:
            continue
        entries.append(
            {
                "title": parsed[info.slug].title_plain,
                "url": f"{info.slug}.html",
                "text": plain_text(parsed[info.slug].body),
            }
        )
    if home_parsed is not None:
        entries.insert(
            0,
            {
                "title": "Scarlet",
                "url": "../index.html",
                "text": plain_text(home_parsed.body),
            },
        )
    outputs[DOCS / "llms-full.txt"] = reference_text(pages)
    outputs[DOCS / "search-index.json"] = json.dumps(entries, ensure_ascii=False, indent=1) + "\n"
    search_info = PageInfo("search", "Search", "Search the Scarlet documentation.")
    search_parsed = ParsedPage(
        title_html="Search",
        title_plain="Search",
        body=SEARCH_BODY,
        toc=[],
        ids=set(),
    )
    search_html = render_page(search_info, search_parsed, pages, SEARCH_BODY, [])
    outputs[DOCS / "search.html"] = search_html.replace(
        "</body>", '  <script src="../search.js" defer></script>\n</body>'
    )
    return outputs


def reference_text(pages: list[PageInfo]) -> str:
    """The API Reference section as one Markdown file, with its examples filled in."""
    parts = ["Scarlet API reference. Source: " + SITE_URL + "/docs/api.html\n"]
    for info in pages:
        if not info.slug or info.section != "API Reference":
            continue
        text = (CONTENT / f"{info.slug}.md").read_text(encoding="utf-8")
        text = re.sub(
            r"^```(\w+) source=(\S+)\n```$",
            lambda m: f"```{m[1]}\n{listing(ROOT, m[2]).rstrip()}\n```",
            text,
            flags=re.M,
        )
        text = re.sub(r" \{#[a-z0-9-]+\}$", "", text, flags=re.M)
        text = re.sub(r"\]\(([a-z0-9-]+\.html)", rf"]({SITE_URL}/docs/\1", text)
        parts.append(text.replace("AGENT-COPY-BUTTON\n\n", "").strip() + "\n")
    return "\n---\n\n".join(parts)


def plain_text(body_html: str) -> str:
    """Plain text of a rendered body: tags stripped, whitespace collapsed."""
    text = re.sub(r"<[^>]+>", " ", body_html)
    text = html.unescape(text)
    return re.sub(r"\s+", " ", text).strip()


SEARCH_BODY = """
<p class="doc-intro">Search the Scarlet documentation. Results are ranked by how often the query words occur on each page.</p>

<form class="search-form" role="search" action="search.html" method="get">
  <label for="search-q">Search</label>
  <input id="search-q" name="q" type="search" autocomplete="off" placeholder="Search the docs">
  <button type="submit">Search</button>
</form>

<p id="search-status" class="search-status" aria-live="polite"></p>
<ul id="search-results" class="search-results"></ul>
""".strip()


def main() -> int:
    try:
        outputs = build_all()
    except BuildError as exc:
        print(f"error: {exc}", file=sys.stderr)
        return 1
    for path, content in outputs.items():
        path.parent.mkdir(parents=True, exist_ok=True)
        with path.open("w", encoding="utf-8", newline="\n") as handle:
            handle.write(content)
    print(f"built: {len(outputs)} pages")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
