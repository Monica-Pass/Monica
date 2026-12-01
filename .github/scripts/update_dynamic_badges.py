#!/usr/bin/env python3
"""Refresh the README's GitHub release, download count and latest commit badges."""

import json
import os
from pathlib import Path
from urllib.request import Request, urlopen
from xml.sax.saxutils import escape

REPO = os.environ.get("GITHUB_REPOSITORY", "Monica-Pass/Monica")
OUT = Path(__file__).resolve().parents[2] / "image" / "badges"
COMMIT_MESSAGE = "docs: refresh README badges"
BOT_EMAIL = "41898282+github-actions[bot]@users.noreply.github.com"
GITHUB_ICON = 'M12 .297c-6.63 0-12 5.373-12 12 0 5.303 3.438 9.8 8.205 11.385.6.113.82-.258.82-.577 0-.285-.01-1.04-.015-2.04-3.338.724-4.042-1.61-4.042-1.61C4.422 18.07 3.633 17.7 3.633 17.7c-1.087-.744.084-.729.084-.729 1.205.084 1.838 1.236 1.838 1.236 1.07 1.835 2.809 1.305 3.495.998.108-.776.417-1.305.76-1.605-2.665-.3-5.466-1.332-5.466-5.93 0-1.31.465-2.38 1.235-3.22-.135-.303-.54-1.523.105-3.176 0 0 1.005-.322 3.3 1.23.96-.267 1.98-.399 3-.405 1.02.006 2.04.138 3 .405 2.28-1.552 3.285-1.23 3.285-1.23.645 1.653.24 2.873.12 3.176.765.84 1.23 1.91 1.23 3.22 0 4.61-2.805 5.625-5.475 5.92.42.36.81 1.096.81 2.22 0 1.606-.015 2.896-.015 3.286 0 .315.21.69.825.57C20.565 22.092 24 17.592 24 12.297c0-6.627-5.373-12-12-12'
GIT_ICON = 'M13.09 23.549a1.54 1.54 0 0 1-2.18 0L.451 13.089a1.54 1.54 0 0 1 0-2.179l7.191-7.19 2.733 2.733a1.85 1.85 0 0 0 .964 2.326v6.66a1.849 1.849 0 1 0 1.54 0V8.957l2.508 2.508a1.85 1.85 0 1 0 1.09-1.09l-2.634-2.634a1.85 1.85 0 0 0-2.378-2.377L8.73 2.63 10.91.451a1.54 1.54 0 0 1 2.179 0l10.459 10.46a1.54 1.54 0 0 1 0 2.179z'
DOWNLOAD_ICON = (
    '<g stroke="currentColor" stroke-width="2.4" stroke-linecap="round" '
    'stroke-linejoin="round" fill="none"><path d="M12 4v11M7 11l5 5 5-5M5 21h14"/></g>'
)


def api(path):
    headers = {"Accept": "application/vnd.github+json"}
    if token := os.environ.get("GH_TOKEN"):
        headers["Authorization"] = f"Bearer {token}"
    request = Request(f"https://api.github.com/repos/{REPO}{path}", headers=headers)
    with urlopen(request, timeout=30) as response:
        return json.load(response)


def pages(path):
    page = 1
    while True:
        items = api(f"{path}?per_page=100&page={page}")
        yield from items
        if len(items) < 100:
            return
        page += 1


def downloads_label(total):
    if total < 1000:
        return str(total)
    if total < 100_000:
        return f"{total / 1000:.1f}".removesuffix(".0") + "k"
    if total < 1_000_000:
        return f"{total / 1000:.0f}k"
    return f"{total / 1_000_000:.1f}".removesuffix(".0") + "m"


def last_commit_date():
    for item in pages("/commits"):
        commit = item["commit"]
        if (commit["author"]["email"] == BOT_EMAIL
                and commit["message"].splitlines()[0] == COMMIT_MESSAGE):
            continue
        return commit["committer"]["date"][:10]
    raise RuntimeError("No repository commit found for the last commit badge")


def icon_path(path):
    return f'<path d="{path}" fill="currentColor"/>'


def badge(label, background, foreground, icon):
    text = escape(label)
    # Keep the 30px pill and icon alignment from the M3 badge artwork.
    width = 50 + 9 * len(label)
    return (
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{width}" height="30" '
        f'viewBox="0 0 {width} 30" role="img">\n'
        f'  <title>{text}</title>\n'
        f'  <rect width="{width}" height="30" rx="15" fill="{background}"/>\n'
        f'  <g color="{foreground}" transform="translate(10 5) scale(0.833333)">{icon}</g>\n'
        f'  <text x="36" y="21" font-family="Arial, Helvetica, sans-serif" '
        f'font-size="15" font-weight="700" fill="{foreground}">{text}</text>\n'
        '</svg>\n'
    )


def main():
    tag = api("/releases/latest")["tag_name"]
    total_downloads = sum(
        asset["download_count"] for release in pages("/releases")
        if not release["draft"]
        for asset in release["assets"]
    )
    commit_date = last_commit_date()
    badges = {
        "release.svg": badge(f"Release {tag}", "#BEC2FF", "#181F89", icon_path(GITHUB_ICON)),
        "downloads.svg": badge(f"Downloads {downloads_label(total_downloads)}", "#4CDADB",
                               "#003737", DOWNLOAD_ICON),
        "last-commit.svg": badge(f"Last commit {commit_date}", "#8DCDFF", "#00344F",
                                 icon_path(GIT_ICON)),
    }
    for filename, svg in badges.items():
        (OUT / filename).write_text(svg, encoding="utf-8", newline="\n")


if __name__ == "__main__":
    main()
