"""Verify rendered navigation, static assets, and in-page links under Pages."""
import json
import sys
from html.parser import HTMLParser
from pathlib import Path
from urllib.parse import unquote, urljoin, urlsplit

from mkdocs.config import load_config


class Page(HTMLParser):
    def __init__(self, path):
        super().__init__()
        self.links = []
        self.ids = set()
        self.feed(path.read_text(encoding="utf-8"))

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        if "id" in attrs:
            self.ids.add(attrs["id"])
        for attr in ("href", "src"):
            if attrs.get(attr):
                self.links.append(attrs[attr])


def main():
    site = Path(sys.argv[1]).resolve()
    site_url = load_config(config_file="mkdocs.yml").site_url
    host = urlsplit(site_url).netloc
    prefix = urlsplit(site_url).path
    pages = {path: Page(path) for path in site.rglob("*.html")}
    for path, page in pages.items():
        relative = path.relative_to(site).as_posix().removesuffix("index.html")
        for link in page.links:
            target = urlsplit(urljoin(site_url + relative, link))
            if target.scheme not in {"https", "http"} or target.netloc != host:
                continue
            if not target.path.startswith(prefix):
                if link.startswith("/") and not link.startswith("//"):
                    raise ValueError(f"{path}: root-relative link escapes Pages prefix: {link}")
                continue
            dest = site / unquote(target.path.removeprefix(prefix))
            if dest.is_dir():
                dest /= "index.html"
            if not dest.is_file():
                raise ValueError(f"{path}: missing rendered target: {link}")
            anchor = unquote(target.fragment)
            if anchor and dest in pages and anchor not in pages[dest].ids:
                raise ValueError(f"{path}: missing rendered anchor: {link}")
    index = json.loads((site / "search/search_index.json").read_text(encoding="utf-8"))
    assert any(doc["location"] == "getting-started/" for doc in index["docs"])
    assert (site / "html/index.html").is_file()
    print(f"Verified {len(pages)} HTML pages, local links, and search at {prefix}")


if __name__ == "__main__":
    main()
