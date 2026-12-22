# scarlet-docs

Static homepage and documentation for Scarlet at [scarletdev.com](https://scarletdev.com).

Hand-written HTML and CSS. No build step, no JavaScript, no external assets.

## Layout

```text
index.html              homepage
style.css               shared stylesheet for the homepage and docs
favicon.svg
docs/
  index.html            docs home
  quickstart.html       build from source, dependency, first Scala and SQL programs
  execution.html        plans, rewriting, columnar path, row fallback, limits
  sql.html              Sql.run, SqlResult, Sql.explain, scope
  java.html             Java 17 setup (Maven, Gradle, sbt) and a complete Java program
  benchmarks.html       pinned cross-engine rows and notes
examples/
  Totals.java           standalone source matching the Java docs listing
scripts/
  check.py              local link, anchor, HTML, and content checks
.github/workflows/
  pages.yml             GitHub Pages deployment
CNAME                   scarletdev.com
```

## Preview locally

```sh
make serve        # python3 -m http.server 8000
```

Open <http://localhost:8000/>. Use a server rather than opening files directly so root-relative browser behavior stays close to production.

## Checks

```sh
make check        # python3 scripts/check.py
```

`scripts/check.py` uses only the Python standard library and verifies:

- internal links and `#anchors` resolve
- local assets exist and images have alt text
- every page has one `h1`, unique IDs, and no script tags
- CSS braces are balanced
- code blocks marked `data-source` match their files — currently the Java listing in `docs/java.html` against `examples/Totals.java`

## Deployment

The repo is laid out for GitHub Pages with `.github/workflows/pages.yml`:

1. Push to `main` (or run the workflow manually).
2. The workflow runs `scripts/check.py`, stages `index.html`, `style.css`, `favicon.svg`, `CNAME`, `.nojekyll`, and `docs/` into `_site/`, uploads the Pages artifact, and deploys.
3. In the GitHub repo settings, set **Pages → Build and deployment → Source** to **GitHub Actions**.
4. In **Settings → Pages → Custom domain**, enter `scarletdev.com` and save. With a custom Actions workflow, GitHub uses this setting and ignores the `CNAME` file (the file is staged for completeness only).
5. Point the domain's DNS at GitHub Pages (see below), then enable **Enforce HTTPS** once the certificate is issued.

### Cloudflare DNS for `scarletdev.com`

All records should start as **DNS only** (grey cloud), not proxied:

| Type | Name | Value |
| --- | --- | --- |
| `A` | `@` | `185.199.108.153`, `185.199.109.153`, `185.199.110.153`, `185.199.111.153` |
| `AAAA` | `@` | `2606:50c0:8000::153`, `2606:50c0:8001::153`, `2606:50c0:8002::153`, `2606:50c0:8003::153` |
| `CNAME` | `www` | `ewoodbury.github.io` |

Remove conflicting default `A`, `AAAA`, or `CNAME` records for `@` and `www` first. Keep the records DNS-only while GitHub issues its certificate; proxying through Cloudflare is optional later and requires SSL/TLS mode **Full (strict)**.

`examples/` and `scripts/` are not part of the deployed site.

## Content notes

- **Design:** the locked-in option B ("Project") — compact sans body, black section headings, blue links, and a plain right-hand rail. On every page the rail starts with **Documentation**; **On this page** stays below it.
- **Version:** `0.1.0-SNAPSHOT`. Nothing is on Maven Central yet; `sbt publishLocal` in the Scarlet checkout publishes the modules to the local Ivy repository.
- **Java:** `examples/Totals.java` was compiled with `javac --release 17` and run against the built Scarlet classes; the output is shown in `docs/java.html`. The Java docs cover the `com.ewoodbury:scarlet_3:0.1.0-SNAPSHOT` coordinates for Maven, Gradle, and sbt, and note that `sbt publishLocal` writes to the local Ivy repository (`~/.ivy2/local`) until a remote release exists.
- **Benchmarks:** recorded 2026-11-17 on `sjc-gpu-01`, commit `22e90dc`, DuckDB 2.0.0, four threads. The table includes losses. Full protocol lives in Scarlet's `docs/CROSS-ENGINE.md`.
- **Adding a docs page:** create `docs/<name>.html` from an existing page, add it to the Documentation rail in `index.html` and every `docs/*.html`, add it to `docs/index.html`, and wire previous/next links on its neighbours. Then run `make check`.
