#!/usr/bin/env python3
"""Compile every Scala and Java example in the scarlet-docs tree.

Each fenced block in content/, examples/, and README.md is classified:

- text, sql, sh, xml, groovy, bash, shell: documented, not compiled
- a one-line libraryDependencies fence: an sbt snippet, not compiled
- source=examples/File: that file is compiled, and the fence must match it or be empty
- source=examples/File#part: the same, for the lines between // [part] and // [/part]
- scala and java on content/api-*.md: signatures, checked against the Scarlet
  sources passed with --scarlet
- every other scala or java fence: a program or fragment, compiled

An output block still fenced as scala or java is an error. An unrecognized
fence is an error. Nothing executable is skipped.

Fragments are wrapped in an object. Imports from earlier snippets on the same
page are carried forward, and a name used without an import gets one.
"""

from __future__ import annotations

import argparse
import re
import shutil
import subprocess
import sys
import tempfile
from dataclasses import dataclass
from pathlib import Path

from listings import listing

DOCUMENTED = {"text", "sql", "sh", "bash", "shell", "xml", "groovy"}
EXECUTABLE = {"scala", "java"}
FENCE_RE = re.compile(r"^```([^\n]*)\n(.*?)^```[ \t]*$", re.M | re.S)
OUTPUT_RE = re.compile(r"^(?:plan:|rows:|count:|ada:|customer,|Int32\(|\[\d|\d+:)")
SBT_RE = re.compile(
    r'^libraryDependencies\s+\+=\s+"[^"]+"\s+%+\s+"[^"]+"\s+%\s+"[^"]+"\s*$'
)
CODE_MARKER_RE = re.compile(r"\b(?:import |object |def |class |val |public )")
DECL_RE = re.compile(
    r"^(?:extension|enum|sealed\s+trait|abstract\s+class|final\s+case\s+class|"
    r"case\s+class|final\s+class|trait|interface|class|type|def|val|case)\b"
)
LEADING_MOD_RE = re.compile(
    r"^(?:@\w+(?:\([^)]*\))?\s+|(?:override|transparent|inline|final|open|sealed|public|static|"
    r"abstract|protected|implicit|lazy|private\[[^\]]+\])\s+)"
)
HARD_PRIVATE_RE = re.compile(
    r"^(?:@\w+(?:\([^)]*\))?\s+|override\s+|final\s+|protected\s+)*private(?!\[)\b"
)
SETUP = (
    ("Dataset", "import com.ewoodbury.scarlet.api.Dataset"),
    ("Column", "import com.ewoodbury.scarlet.api.Column"),
    ("Sql", "import com.ewoodbury.scarlet.sql.Sql"),
    ("QueryResult", "import com.ewoodbury.scarlet.sql.QueryResult"),
    ("PreparedQuery", "import com.ewoodbury.scarlet.sql.PreparedQuery"),
    ("SqlParam", "import com.ewoodbury.scarlet.sql.SqlParam"),
    ("ColumnField", "import com.ewoodbury.scarlet.core.ColumnField"),
    ("ColumnKind", "import com.ewoodbury.scarlet.core.ColumnKind"),
    ("ParquetReader", "import com.ewoodbury.scarlet.parquet.ParquetReader"),
    ("ParquetWriter", "import com.ewoodbury.scarlet.parquet.ParquetWriter"),
    ("CsvReader", "import com.ewoodbury.scarlet.io.CsvReader"),
    ("CsvWriter", "import com.ewoodbury.scarlet.io.CsvWriter"),
    ("Files", "import java.nio.file.Files"),
    ("Path", "import java.nio.file.Path"),
)
PREFIXES = (
    "com.ewoodbury.scarlet.javaapi.sql.",
    "com.ewoodbury.scarlet.javaapi.parquet.",
    "com.ewoodbury.scarlet.javaapi.io.",
    "com.ewoodbury.scarlet.javaapi.",
    "com.ewoodbury.scarlet.parquet.",
    "com.ewoodbury.scarlet.core.",
    "com.ewoodbury.scarlet.api.",
    "com.ewoodbury.scarlet.sql.",
    "com.ewoodbury.scarlet.io.",
    "com.ewoodbury.scarlet.",
    "scala.collection.immutable.",
    "scala.collection.",
    "java.util.concurrent.",
    "java.util.stream.",
    "java.nio.file.",
    "java.lang.",
    "java.util.",
    "java.time.",
    "java.math.",
    "java.io.",
    "scala.",
)


@dataclass(frozen=True)
class Sig:
    kind: str
    name: str
    params: tuple[str, ...] = ()
    ret: str | None = None

    def show(self) -> str:
        args = ", ".join(self.params)
        ret = "" if self.ret is None else f": {self.ret}"
        return f"{self.kind} {self.name}({args}){ret}"


@dataclass
class Fence:
    path: Path
    line: int
    info: str
    body: str

    @property
    def label(self) -> str:
        rel = self.path.as_posix()
        return f"{rel}:{self.line}"


def strip_line_comment(line: str) -> str:
    in_str = None
    i = 0
    while i < len(line):
        ch = line[i]
        if in_str:
            if ch == "\\":
                i += 2
                continue
            if ch == in_str:
                in_str = None
            i += 1
            continue
        if ch in "'\"":
            in_str = ch
            i += 1
            continue
        if ch == "/" and i + 1 < len(line) and line[i + 1] == "/":
            return line[:i]
        i += 1
    return line


def strip_block_comments(text: str) -> str:
    return re.sub(r"/\*.*?\*/", "", text, flags=re.S)


def depth_delta(text: str) -> int:
    depth = 0
    in_str = None
    i = 0
    while i < len(text):
        ch = text[i]
        if in_str:
            if ch == "\\":
                i += 2
                continue
            if ch == in_str:
                in_str = None
            i += 1
            continue
        if ch in "'\"":
            in_str = ch
        elif ch in "([":
            depth += 1
        elif ch in ")]":
            depth -= 1
        i += 1
    return depth


def split_top(text: str) -> list[str]:
    parts: list[str] = []
    buf: list[str] = []
    paren = bracket = angle = 0
    in_str = None
    i = 0
    while i < len(text):
        ch = text[i]
        if in_str:
            buf.append(ch)
            if ch == "\\":
                if i + 1 < len(text):
                    buf.append(text[i + 1])
                    i += 2
                    continue
            elif ch == in_str:
                in_str = None
            i += 1
            continue
        if ch in "'\"":
            in_str = ch
            buf.append(ch)
            i += 1
            continue
        if ch == "(":
            paren += 1
        elif ch == ")" and paren:
            paren -= 1
        elif ch == "[":
            bracket += 1
        elif ch == "]" and bracket:
            bracket -= 1
        elif ch == "<" and not text.startswith("<:", i) and not text.startswith("<=", i):
            angle += 1
        elif ch == ">" and angle and not text.startswith(">=", i):
            angle -= 1
        if ch == "," and paren == bracket == angle == 0:
            parts.append("".join(buf).strip())
            buf = []
            i += 1
            continue
        buf.append(ch)
        i += 1
    tail = "".join(buf).strip()
    if tail:
        parts.append(tail)
    return parts


def cut_equals(text: str) -> str:
    """Drop a value body. Keep `=>`, `=:=`, and `=` inside brackets or strings."""
    paren = bracket = angle = 0
    in_str = None
    i = 0
    while i < len(text):
        ch = text[i]
        if in_str:
            if ch == "\\":
                i += 2
                continue
            if ch == in_str:
                in_str = None
            i += 1
            continue
        if ch in "'\"":
            in_str = ch
            i += 1
            continue
        if text.startswith("=>", i) or text.startswith("=:=", i):
            i += 2 if text.startswith("=>", i) else 3
            continue
        if ch == "(":
            paren += 1
        elif ch == ")" and paren:
            paren -= 1
        elif ch == "[":
            bracket += 1
        elif ch == "]" and bracket:
            bracket -= 1
        elif ch == "<" and not text.startswith("<:", i):
            angle += 1
        elif ch == ">" and angle:
            angle -= 1
        elif ch == "=" and paren == bracket == angle == 0:
            return text[:i].strip()
        i += 1
    return text.strip()


def take_group(text: str, open_ch: str, close_ch: str) -> tuple[str, str]:
    if not text.startswith(open_ch):
        return "", text
    depth = 0
    in_str = None
    for i, ch in enumerate(text):
        if in_str:
            if ch == "\\":
                continue
            if ch == in_str:
                in_str = None
            continue
        if ch in "'\"":
            in_str = ch
        elif ch == open_ch:
            depth += 1
        elif ch == close_ch:
            depth -= 1
            if depth == 0:
                return text[1:i], text[i + 1 :]
    return text[1:], ""


def canon(type_text: str) -> str:
    text = re.sub(r"\s+", "", type_text)
    text = text.replace("...", "*").replace(";", "").replace("{", "").replace("}", "")
    for prefix in PREFIXES:
        text = text.replace(prefix, "")
    rewritten = []
    i = 0
    while i < len(text):
        if text.startswith("<:", i):
            rewritten.append("<:")
            i += 2
            continue
        ch = text[i]
        if ch == "<":
            rewritten.append("[")
        elif ch == ">":
            rewritten.append("]")
        else:
            rewritten.append(ch)
        i += 1
    text = "".join(rewritten)
    text = re.sub(r"(?<![\w\[])(?:[A-Za-z_][A-Za-z0-9_]*\.)+", "", text)
    while "Array[" in text:
        start = text.rfind("Array[")
        inner, rest = take_group(text[start + len("Array") :], "[", "]")
        text = text[:start] + inner + "[]" + rest
    text = re.sub(r"\bunit\b", "void", text.lower())
    return text


def scala_param_type(param: str) -> str:
    text = param.strip()
    text = re.sub(
        r"^(?:(?:using|val|var|override|final|inline)\s+|private\[[^\]]+\]\s+)+",
        "",
        text,
    )
    text = cut_equals(text)
    paren = bracket = angle = 0
    in_str = None
    i = 0
    while i < len(text):
        ch = text[i]
        if in_str:
            if ch == "\\":
                i += 2
                continue
            if ch == in_str:
                in_str = None
            i += 1
            continue
        if ch in "'\"":
            in_str = ch
        elif ch == "(":
            paren += 1
        elif ch == ")" and paren:
            paren -= 1
        elif ch == "[":
            bracket += 1
        elif ch == "]" and bracket:
            bracket -= 1
        elif ch == "<" and not text.startswith("<:", i):
            angle += 1
        elif ch == ">" and angle:
            angle -= 1
        elif ch == ":" and paren == bracket == angle == 0:
            return text[i + 1 :].strip()
        i += 1
    return text.strip()


def java_param_type(param: str) -> str:
    text = param.strip()
    match = re.match(r"^(.*\S)\s+[A-Za-z_][A-Za-z0-9_]*$", text)
    return match.group(1).strip() if match else text


def param_types(inner: str, java: bool) -> tuple[str, ...]:
    kinds = []
    for param in split_top(inner):
        if param.strip():
            raw = java_param_type(param) if java else scala_param_type(param)
            kinds.append(canon(raw))
    return tuple(kinds)


def strip_leading(text: str) -> str:
    current = text.strip()
    while True:
        updated = LEADING_MOD_RE.sub("", current, count=1)
        if updated == current:
            return current
        current = updated.strip()


def parse_cases(body: str) -> list[Sig]:
    sigs: list[Sig] = []
    for part in split_top(body):
        part = part.strip()
        if not part or "=>" in part:
            continue
        match = re.match(r"([A-Za-z_][A-Za-z0-9_]*)\b(.*)$", part, re.S)
        if not match:
            continue
        rest = re.sub(r"^(?:\s*private\[[^\]]+\]|\s*@\w+)*\s*", "", match.group(2)).strip()
        params: tuple[str, ...] = ()
        if rest.startswith("("):
            inner, _ = take_group(rest, "(", ")")
            params = param_types(inner, java=False)
        sigs.append(Sig("case", match.group(1), params))
    return sigs


def parse_decl(chunk: str, last_class: str | None) -> list[Sig]:
    text = strip_leading(chunk)
    if not text or text in {"{", "}"}:
        return []
    if not text.startswith("type "):
        text = cut_equals(text)
    if text.startswith("extension"):
        inner = text[len("extension") :].strip()
        if inner.startswith("("):
            body, _ = take_group(inner, "(", ")")
            return [Sig("extension", "extension", param_types(body, java=False))]
        return []
    if text.startswith("enum "):
        match = re.match(r"enum\s+([A-Za-z_][A-Za-z0-9_]*)\b(.*)$", text, re.S)
        if not match:
            return []
        sigs = [Sig("type", match.group(1))]
        rest = match.group(2).strip()
        if rest.startswith(":"):
            rest = rest[1:].strip()
        if rest.startswith("{") and "}" in rest:
            inner, _ = take_group(rest, "{", "}")
            sigs.extend(parse_cases(inner))
        return sigs
    if text.startswith("case ") and not text.startswith("case class"):
        return parse_cases(text[len("case") :].strip())
    class_match = re.match(
        r"(?:case\s+class|class|trait|interface)\s+([A-Za-z_][A-Za-z0-9_]*)\b(.*)$",
        text,
        re.S,
    )
    if class_match:
        name = class_match.group(1)
        rest = class_match.group(2).strip()
        if rest.startswith("["):
            _, rest = take_group(rest, "[", "]")
            rest = rest.strip()
        rest = re.sub(r"^(?:private\[[^\]]+\]\s*|private(?!\[)\s+)+", "", rest)
        sigs = [Sig("type", name)]
        if rest.startswith("("):
            inner, _ = take_group(rest, "(", ")")
            sigs.append(Sig("ctor", name, param_types(inner, java=False)))
        return sigs
    if text.startswith("type "):
        match = re.match(r"type\s+([A-Za-z_][A-Za-z0-9_]*)\b[^=]*=\s*(.+)$", text, re.S)
        if not match:
            return []
        return [Sig("alias", match.group(1), (), canon(match.group(2)))]
    if text.startswith("val "):
        match = re.match(r"val\s+([A-Za-z_][A-Za-z0-9_]*)\s*:\s*(.+)$", text, re.S)
        if not match:
            return []
        return [Sig("val", match.group(1), (), canon(match.group(2)))]
    if text.startswith("def "):
        match = re.match(r"def\s+([A-Za-z_][A-Za-z0-9_]*)\b(.*)$", text, re.S)
        if not match:
            return []
        name = match.group(1)
        rest = match.group(2).strip()
        if rest.startswith("["):
            _, rest = take_group(rest, "[", "]")
            rest = rest.strip()
        params: list[str] = []
        while rest.startswith("("):
            inner, rest = take_group(rest, "(", ")")
            rest = rest.strip()
            params.extend(param_types(inner, java=False))
        ret = canon(rest[1:].strip()) if rest.startswith(":") else None
        if name == "this" and last_class:
            return [Sig("ctor", last_class, tuple(params), None)]
        return [Sig("def", name, tuple(params), ret)]
    if "(" in text:
        left, args = text.split("(", 1)
        args = args.rsplit(")", 1)[0]
        left = left.strip()
        if left.startswith("<"):
            _, left = take_group(left, "<", ">")
            left = left.strip()
        if " " not in left and "." in left:
            name = left.rsplit(".", 1)[1]
            ret = None
        else:
            parts = left.split()
            if not parts:
                return []
            name = parts[-1]
            ret_text = left[: left.rfind(name)].strip()
            ret = canon(ret_text) if ret_text else None
        if not re.match(r"[A-Za-z_][A-Za-z0-9_]*$", name):
            return []
        return [Sig("def", name, param_types(args, java=True), ret)]
    return []


def iter_chunks(lines: list[str]) -> list[tuple[int, str]]:
    chunks: list[tuple[int, str]] = []
    i = 0
    while i < len(lines):
        stripped = strip_line_comment(lines[i]).strip()
        if not stripped or stripped in {"{", "}"}:
            i += 1
            continue
        start = i
        parts = [stripped]
        depth = depth_delta(stripped)
        i += 1
        while depth > 0 and i < len(lines):
            nxt = strip_line_comment(lines[i]).strip()
            i += 1
            if not nxt:
                continue
            parts.append(nxt)
            depth += depth_delta(nxt)
        chunks.append((start, " ".join(parts)))
    return chunks


class Index:
    def __init__(self) -> None:
        self.by_name: dict[str, list[Sig]] = {}

    def add(self, sig: Sig) -> None:
        self.by_name.setdefault(sig.name, []).append(sig)

    def matches(self, sig: Sig) -> bool:
        for cand in self.by_name.get(sig.name, []):
            if cand.kind != sig.kind or cand.params != sig.params:
                continue
            if sig.ret is not None and cand.ret != sig.ret:
                continue
            return True
        return False

    def explain(self, sig: Sig) -> str:
        lines = [f"wanted {sig.show()}"]
        found = [cand for cand in self.by_name.get(sig.name, [])][:6]
        if not found:
            lines.append("found nothing with that name")
        for cand in found:
            lines.append(f"found {cand.show()}")
        return "\n".join(lines)


def index_sources(root: Path) -> Index:
    index = Index()
    files = list(root.glob("modules/*/src/main/scala/**/*.scala"))
    files += list(root.glob("modules/*/src/main/java/**/*.java"))
    for path in files:
        text = strip_block_comments(path.read_text(encoding="utf-8", errors="replace"))
        if path.suffix == ".java":
            for match in re.finditer(r"\benum\s+([A-Za-z_][A-Za-z0-9_]*)\s*\{([^}]*)\}", text):
                index.add(Sig("type", match.group(1)))
                index.by_name.setdefault(match.group(1), [])
                for sig in parse_cases(match.group(2)):
                    index.add(sig)
        last_class: str | None = None
        for _, chunk in iter_chunks(text.splitlines()):
            head = strip_leading(chunk)
            if not DECL_RE.match(head):
                continue
            if HARD_PRIVATE_RE.match(chunk):
                continue
            if head.startswith("case ") and not head.startswith("case class") and "=>" in chunk:
                continue
            class_name = re.match(
                r"(?:final\s+|abstract\s+|sealed\s+|open\s+|case\s+)*class\s+([A-Za-z_][A-Za-z0-9_]*)",
                strip_leading(chunk),
            )
            sigs = parse_decl(chunk, last_class)
            if class_name:
                last_class = class_name.group(1)
            for sig in sigs:
                index.add(sig)
    return index


def fences_in(path: Path, root: Path) -> list[Fence]:
    text = path.read_text(encoding="utf-8")
    found: list[Fence] = []
    for match in FENCE_RE.finditer(text):
        line = text.count("\n", 0, match.start()) + 1
        found.append(Fence(path.relative_to(root), line, match.group(1).strip(), match.group(2)))
    return found


def is_output(body: str) -> bool:
    lines = [line.strip() for line in body.splitlines() if line.strip()]
    if not lines or CODE_MARKER_RE.search(body):
        return False
    return bool(OUTPUT_RE.match(lines[0]))


def signature_problems(fence: Fence, index: Index) -> list[str]:
    problems: list[str] = []
    chunks = iter_chunks(fence.body.splitlines())
    sigs: list[Sig] = []
    last_class: str | None = None
    for _, chunk in chunks:
        if re.match(r"case\b", strip_leading(chunk)) and "=>" in chunk:
            problems.append(f"{fence.label}: unclassified signature line: {chunk[:120]}")
            continue
        parsed = parse_decl(chunk, last_class)
        if not parsed:
            problems.append(f"{fence.label}: unclassified signature line: {chunk[:120]}")
            continue
        for sig in parsed:
            if sig.kind == "type":
                last_class = sig.name
            sigs.append(sig)
    if not sigs and not problems:
        problems.append(f"{fence.label}: signature block has no declarations")
    for sig in sigs:
        if not index.matches(sig):
            detail = index.explain(sig).replace("\n", "\n  ")
            problems.append(f"{fence.label}: signature does not match Scarlet\n  {detail}")
    return problems


def split_imports(body: str) -> tuple[list[str], list[str]]:
    imports: list[str] = []
    statements: list[str] = []
    for line in body.splitlines():
        if line.strip().startswith("import "):
            imports.append(line.strip())
        else:
            statements.append(line)
    while statements and not statements[0].strip():
        statements.pop(0)
    while statements and not statements[-1].strip():
        statements.pop()
    return imports, statements


def is_complete_program(body: str) -> bool:
    return bool(re.search(r"^(?:object |class |public\s+(?:final\s+)?class )", body, re.M))


def needed_imports(text: str, have: list[str]) -> list[str]:
    extra: list[str] = []
    for name, line in SETUP:
        if re.search(rf"\b{name}\b", text) and not any(re.search(rf"\b{name}\b", item) for item in have):
            extra.append(line)
    return extra


def import_bindings(line: str) -> list[tuple[str, str]]:
    body = line[len("import ") :].strip()
    group = re.match(r"(.+)\.\{([^}]+)\}$", body)
    if not group:
        name = body.split(".")[-1]
        if "=>" in name:
            name = name.split("=>")[-1].strip()
        return [(name, line.strip())]
    prefix = group.group(1)
    bindings: list[tuple[str, str]] = []
    for part in group.group(2).split(","):
        part = part.strip()
        if not part:
            continue
        simple = part.split("=>")[-1].strip() if "=>" in part else part.split(".")[-1]
        bindings.append((simple, f"import {prefix}.{part.replace(' ', '')}"))
    return bindings


def unique_imports(lines: list[str]) -> list[str]:
    seen: set[str] = set()
    out: list[str] = []
    for line in lines:
        if not line.strip().startswith("import "):
            continue
        for name, single in import_bindings(line):
            if name in seen:
                continue
            seen.add(name)
            out.append(single)
    return out


def render_scala(package: str, imports: list[str], statements: list[str], complete: bool) -> str:
    lines = [f"package {package}", ""]
    lines.extend(imports)
    if imports:
        lines.append("")
    if complete:
        lines.extend(statements)
    else:
        lines.append("object Snippet:")
        lines.append("  def check(): Unit =")
        if not any(line.strip() for line in statements):
            lines.append("    ()")
        for line in statements:
            lines.append(("    " + line) if line.strip() else "")
    return "\n".join(lines) + "\n"


def java_class_name(body: str) -> str:
    match = re.search(r"public\s+(?:final\s+)?class\s+([A-Za-z_][A-Za-z0-9_]*)", body)
    if not match:
        raise ValueError("Java example has no public class")
    return match.group(1)


def add_package(text: str, package: str, java: bool) -> str:
    if java:
        return f"package {package};\n\n{text}"
    return f"package {package}\n\n{text}"


def collect(root: Path, index: Index) -> tuple[list[str], list[tuple[str, str, bool]]]:
    """Return problems and compilable sources as (package, text, java)."""
    problems: list[str] = []
    sources: list[tuple[str, str, bool]] = []
    pages = sorted((root / "content").glob("*.md"))
    readme = root / "README.md"
    if readme.exists():
        pages.append(readme)
    serial = 0

    def fresh_package() -> str:
        nonlocal serial
        package = f"docs.e{serial}"
        serial += 1
        return package

    for page in pages:
        carried_imports: list[str] = []
        carried_statements: list[str] = []
        for fence in fences_in(page, root):
            parts = fence.info.split()
            lang = parts[0] if parts else ""
            source = next((part[7:] for part in parts if part.startswith("source=")), None)
            if lang in DOCUMENTED:
                continue
            if lang not in EXECUTABLE:
                problems.append(f"{fence.label}: unclassified fence {fence.info!r}")
                continue
            if source:
                try:
                    text = listing(root, source)
                except ValueError as exc:
                    problems.append(f"{fence.label}: {exc}")
                    continue
                # An empty fence is filled from the file when the site is built.
                if fence.body.strip() and text.strip() != fence.body.strip():
                    problems.append(f"{fence.label}: fence does not match {source}")
                continue
            if is_output(fence.body):
                problems.append(f"{fence.label}: output is fenced as {lang}; relabel it as text")
                continue
            if lang == "scala" and SBT_RE.match(fence.body.strip()):
                continue
            if fence.path.name.startswith("api-"):
                problems.extend(signature_problems(fence, index))
                continue
            if lang == "java":
                try:
                    name = java_class_name(fence.body)
                except ValueError as exc:
                    problems.append(f"{fence.label}: {exc}")
                    continue
                package = fresh_package()
                sources.append((f"{package}/{name}.java", add_package(fence.body.strip() + "\n", package, True), True))
                continue
            imports, statements = split_imports(fence.body)
            complete = is_complete_program(fence.body)
            use_statements = statements if complete else carried_statements + statements
            base_imports = carried_imports + imports
            use_imports = unique_imports(
                base_imports + needed_imports("\n".join(use_statements), base_imports)
            )
            package = fresh_package()
            text = render_scala(package, use_imports, use_statements, complete)
            sources.append((f"{package}/Snippet.scala", text, False))
            carried_imports = unique_imports(carried_imports + imports)
            if not complete:
                carried_statements = carried_statements + statements

    examples = root / "examples"
    if examples.is_dir():
        for path in sorted(examples.iterdir()):
            if path.suffix not in {".scala", ".java"}:
                problems.append(f"examples/{path.name}: unclassified example file")
                continue
            package = fresh_package()
            body = path.read_text(encoding="utf-8")
            java = path.suffix == ".java"
            if java:
                name = java_class_name(body)
                sources.append((f"{package}/{name}.java", add_package(body, package, True), True))
            else:
                sources.append((f"{package}/Snippet.scala", add_package(body, package, False), False))
    if not sources and not problems:
        problems.append("no Scala or Java examples were found")
    return problems, sources


def setting(text: str, name: str) -> str:
    match = re.search(rf"ThisBuild\s*/\s*{name}\s*:=\s*\"([^\"]+)\"", text)
    if not match:
        raise SystemExit(f"scarlet build.sbt has no ThisBuild / {name}")
    return match.group(1)


def sbt_command() -> list[str]:
    chosen = shutil.which("sbt") or "/opt/homebrew/bin/sbt"
    if not Path(chosen).exists() and not shutil.which(chosen):
        raise SystemExit("sbt is not on PATH")
    return [chosen, "-batch", "-J-Xmx2G"]


def compile_sources(sources: list[tuple[str, str, bool]], scarlet: Path) -> list[str]:
    build = (scarlet / "build.sbt").read_text(encoding="utf-8")
    org = setting(build, "organization")
    version = setting(build, "version")
    scala = setting(build, "scalaVersion")
    with tempfile.TemporaryDirectory(prefix="scarlet-docs-examples-") as tmp:
        root = Path(tmp)
        (root / "project").mkdir()
        (root / "project" / "build.properties").write_text("sbt.version=1.10.11\n", encoding="utf-8")
        deps = ",\n    ".join(
            f'"{org}" %% "{name}" % "{version}"' for name in ("scarlet", "scarlet-io", "scarlet-parquet")
        )
        (root / "build.sbt").write_text(
            "\n".join(
                [
                    f'ThisBuild / scalaVersion := "{scala}"',
                    f'ThisBuild / organization := "docs.examples"',
                    "lazy val root = project.in(file(\".\"))",
                    "  .settings(",
                    '    name := "scarlet-docs-examples",',
                    "    libraryDependencies ++= Seq(",
                    f"      {deps}",
                    "    ),",
                    '    javacOptions ++= Seq("--release", "17")',
                    "  )",
                    "",
                ]
            ),
            encoding="utf-8",
        )
        for rel, text, _java in sources:
            dest = root / "src" / "main" / ("java" if rel.endswith(".java") else "scala") / Path(*rel.split("/"))
            dest.parent.mkdir(parents=True, exist_ok=True)
            dest.write_text(text, encoding="utf-8")
        proc = subprocess.run(
            sbt_command() + ["compile"],
            cwd=root,
            text=True,
            stdout=subprocess.PIPE,
            stderr=subprocess.STDOUT,
        )
        if proc.returncode != 0:
            tail = "\n".join(proc.stdout.splitlines()[-80:])
            return [f"example compile failed\n{tail}"]
    return []


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--scarlet", type=Path, required=True)
    parser.add_argument("--root", type=Path, default=None)
    parser.add_argument("--no-compile", action="store_true")
    args = parser.parse_args()
    root = (args.root or Path(__file__).resolve().parents[1]).resolve()
    scarlet = args.scarlet.resolve()
    if not (scarlet / "build.sbt").is_file():
        print(f"{scarlet} is not a Scarlet checkout", file=sys.stderr)
        return 1
    index = index_sources(scarlet)
    problems, sources = collect(root, index)
    if problems:
        print("\n".join(problems), file=sys.stderr)
        print(f"{len(problems)} example check error(s)", file=sys.stderr)
        return 1
    print(f"classified {len(sources)} Scala/Java compilation units")
    if args.no_compile:
        print("signature and classification checks passed")
        return 0
    problems = compile_sources(sources, scarlet)
    if problems:
        print("\n".join(problems), file=sys.stderr)
        return 1
    print("examples compiled")
    return 0


if __name__ == "__main__":
    sys.exit(main())
