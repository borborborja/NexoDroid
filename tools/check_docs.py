#!/usr/bin/env python3
"""Check local guide links, Markdown section references and image assets offline."""

import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path
from urllib.parse import unquote, urlsplit

ROOT = Path(__file__).resolve().parents[1]
LINK = re.compile(r'\]\(([^ )]+)\)|(?:href|src)="([^"]+)"')
HEADING = re.compile(r"^#{1,6}\s+(.+)$", re.MULTILINE)


def headings(document):
    for text in HEADING.findall(document):
        yield re.sub(r"[^\w -]", "", text.lower()).replace(" ", "-")


def main():
    guides = sorted(ROOT.glob("*.md"))
    for folder in ("docs", ".github"):
        guides.extend(sorted((ROOT / folder).rglob("*.md")))
    images = set()
    errors = []
    count = 0
    for guide in guides:
        source = guide.read_text(encoding="utf-8")
        for match in LINK.finditer(source):
            link = urlsplit(next(v for v in match.groups() if v))
            if link.scheme or link.netloc:
                continue
            count += 1
            path = (guide.parent / unquote(link.path)).resolve() if link.path else guide
            if ROOT not in path.parents or not path.exists():
                errors.append(f"{guide.name} has an invalid local link to {link.path}")
            elif link.fragment and path.suffix == ".md":
                if unquote(link.fragment) not in set(headings(path.read_text(encoding="utf-8"))):
                    errors.append(f"{guide.name} links to a missing heading {link.fragment}")
            if path.suffix in {".png", ".svg", ".jpg", ".webp"}:
                images.add(path)
    for image in sorted((ROOT / "docs/images").iterdir()):
        if image not in images:
            errors.append(f"{image.name} is absent from the guides")
        if image.suffix == ".png" and not image.read_bytes().startswith(b"\x89PNG\r\n\x1a\n"):
            errors.append(f"{image.name} is not a PNG file")
        if image.suffix == ".svg":
            ET.parse(image)
    if errors:
        print("\n".join(errors), file=sys.stderr)
        return 1
    print(f"OK — {len(guides)} documents, {count} local references, {len(images)} images")
    return 0


if __name__ == "__main__":
    sys.exit(main())
