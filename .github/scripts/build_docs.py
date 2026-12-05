"""Stage published guides, then build the strict MkDocs site."""
import os
import re
import shutil
import sys
import tempfile
from pathlib import Path
from urllib.parse import urlsplit

from mkdocs.commands import build
from mkdocs.config import load_config

ROOT = Path(__file__).resolve().parents[2]
DOCS = ROOT / "docs"
CONFIG = ROOT / "mkdocs.yml"
DEFAULT_BRANCH = "main"
PUBLISHED = {
    ROOT / "README.md": Path("getting-started.md"),
    ROOT / "AI/README.md": Path("developer-guide.md"),
}
browser_guide = ROOT / "tests/engine-runtime/README.md"
if browser_guide.is_file():
    PUBLISHED[browser_guide] = Path("browser-acceptance.md")
PUBLISHED.update({source: source.relative_to(DOCS) for source in DOCS.rglob("*.md")})
STATIC = {source: source.relative_to(DOCS) for source in (DOCS / "assets").rglob("*.svg") if source.is_file()}


def render_page(source, destination, repo_url, branch, site_url):
    def rewrite_link(match):
        link = match.group(1)
        parts = urlsplit(link)
        if link == site_url and source == ROOT / "README.md":
            return "](index.md)"
        if parts.scheme or parts.netloc or not parts.path:
            return match.group(0)
        if parts.path.startswith("/"):
            raise ValueError(f"{source.relative_to(ROOT)}: use a project-relative link: {link}")
        target = (source.parent / parts.path).resolve()
        suffix = ("?" + parts.query if parts.query else "") + ("#" + parts.fragment if parts.fragment else "")
        if target in PUBLISHED or target in STATIC:
            url = os.path.relpath((PUBLISHED | STATIC)[target], destination.parent)
        else:
            if not target.is_relative_to(ROOT) or not target.exists():
                raise ValueError(f"{source.relative_to(ROOT)}: missing link target: {link}")
            kind = "tree" if target.is_dir() else "blob"
            url = f"{repo_url}/{kind}/{branch}/{target.relative_to(ROOT).as_posix()}"
        return f"]({url}{suffix})"

    return re.sub(r"\]\(([^ )]+)\)", rewrite_link, source.read_text(encoding="utf-8"))


def main():
    site_dir = Path(sys.argv[1]).resolve()
    with tempfile.TemporaryDirectory(prefix="biome-docs-") as directory:
        staged = Path(directory)
        config = load_config(config_file=str(CONFIG), docs_dir=str(staged), site_dir=str(site_dir), strict=True)
        for source, destination in PUBLISHED.items():
            output = staged / destination
            output.parent.mkdir(parents=True, exist_ok=True)
            output.write_text(
                render_page(source, destination, config.repo_url, DEFAULT_BRANCH, config.site_url),
                encoding="utf-8",
            )
        for source, destination in STATIC.items():
            output = staged / destination
            output.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(source, output)
        build.build(config)


if __name__ == "__main__":
    main()
