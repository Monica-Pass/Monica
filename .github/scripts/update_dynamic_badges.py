#!/usr/bin/env python3
"""Refresh repository-hosted README badges from the GitHub API."""

import json
import os
from pathlib import Path
from urllib.request import Request, urlopen
from xml.sax.saxutils import escape

REPO = os.environ.get("GITHUB_REPOSITORY", "Monica-Pass/Monica")
OUT = Path(__file__).resolve().parents[2] / "image" / "badges"
GITHUB_ICON = 'M12 .297c-6.63 0-12 5.373-12 12 0 5.303 3.438 9.8 8.205 11.385.6.113.82-.258.82-.577 0-.285-.01-1.04-.015-2.04-3.338.724-4.042-1.61-4.042-1.61C4.422 18.07 3.633 17.7 3.633 17.7c-1.087-.744.084-.729.084-.729 1.205.084 1.838 1.236 1.838 1.236 1.07 1.835 2.809 1.305 3.495.998.108-.776.417-1.305.76-1.605-2.665-.3-5.466-1.332-5.466-5.93 0-1.31.465-2.38 1.235-3.22-.135-.303-.54-1.523.105-3.176 0 0 1.005-.322 3.3 1.23.96-.267 1.98-.399 3-.405 1.02.006 2.04.138 3 .405 2.28-1.552 3.285-1.23 3.285-1.23.645 1.653.24 2.873.12 3.176.765.84 1.23 1.91 1.23 3.22 0 4.61-2.805 5.625-5.475 5.92.42.36.81 1.096.81 2.22 0 1.606-.015 2.896-.015 3.286 0 .315.21.69.825.57C20.565 22.092 24 17.592 24 12.297c0-6.627-5.373-12-12-12'
DOWNLOAD_ICON = (
    '<g stroke="currentColor" stroke-width="2.4" stroke-linecap="round" '
    'stroke-linejoin="round" fill="none"><path d="M12 4v11M7 11l5 5 5-5M5 21h14"/></g>'
)

STAR_ICON = '<path d="M9.41638 1.99571e-07C9.59432 -0.000114929 9.76875 0.0495835 9.91991 0.14347C10.0711 0.237357 10.1929 0.371683 10.2717 0.531245L12.6636 5.3798L18.0142 6.15761C18.1901 6.18317 18.3554 6.25744 18.4914 6.37203C18.6274 6.48663 18.7286 6.63697 18.7836 6.80608C18.8386 6.97518 18.8452 7.15629 18.8027 7.32895C18.7601 7.50161 18.6701 7.65893 18.5429 7.78312L14.6716 11.5577L15.5854 16.8854C15.6151 17.0606 15.5952 17.2406 15.5281 17.4051C15.461 17.5696 15.3493 17.7121 15.2056 17.8166C15.0619 17.9211 14.8919 17.9834 14.7147 17.9965C14.5375 18.0096 14.3602 17.973 14.2027 17.8907L9.41638 15.3743L4.63009 17.8907C4.47273 17.9734 4.29541 18.0103 4.11815 17.9975C3.94089 17.9847 3.77074 17.9225 3.62693 17.8181C3.48311 17.7137 3.37136 17.5711 3.30428 17.4066C3.23721 17.242 3.21748 17.0619 3.24733 16.8867L4.16239 11.5565L0.288626 7.78312C0.160983 7.65898 0.0706622 7.50157 0.0278989 7.32872C-0.0148643 7.15588 -0.00836032 6.97451 0.0466739 6.80518C0.101708 6.63584 0.203072 6.48531 0.33928 6.37063C0.475487 6.25595 0.641092 6.18172 0.817329 6.15634L6.1679 5.3798L8.56105 0.531245C8.63982 0.371683 8.76168 0.237357 8.91284 0.14347C9.064 0.0495835 9.23843 -0.000114929 9.41638 1.99571e-07Z" fill="currentColor"/>'
ISSUE_ICON = (
    '<circle cx="9" cy="9" r="8.15625" fill="none" stroke="currentColor" '
    'stroke-width="1.6875"/><circle cx="9" cy="9" r="1.6875" fill="currentColor"/>'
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


def icon_path(path):
    return f'<path d="{path}" fill="currentColor"/>'


def badge(label, background, foreground, icon):
    text = escape(label)
    # Preserve the M3 artwork coordinates, displayed at a compact 24px height.
    width = 50 + 9 * len(label)
    return (
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{width * 0.8:g}" height="24" '
        f'viewBox="0 0 {width} 30" role="img">\n'
        f'  <title>{text}</title>\n'
        f'  <rect width="{width}" height="30" rx="15" fill="{background}"/>\n'
        f'  <g color="{foreground}" transform="translate(10 5) scale(0.833333)">{icon}</g>\n'
        f'  <text x="36" y="21" font-family="Arial, Helvetica, sans-serif" '
        f'font-size="15" font-weight="700" fill="{foreground}">{text}</text>\n'
        '</svg>\n'
    )


def stats_badge(label, count, background, foreground, icon):
    if type(count) is not int or count < 0:
        raise ValueError(f"Invalid {label} count: expected a non-negative integer")
    digits = str(count)
    # Match the original 30px M3 pills, allowing the full count to grow.
    prefix_width = {"Stars": 62, "Issues": 74}[label]
    text_width = prefix_width + 10 * len(digits)
    width = 54 + text_width
    text = f"{label} : {digits}"
    return (
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{width}" height="30" '
        f'viewBox="0 0 {width} 30" role="img">\n'
        f'  <title>{text}</title>\n'
        f'  <rect width="{width}" height="30" rx="15" fill="{background}"/>\n'
        f'  <g color="{foreground}" transform="translate(15 6)">{icon}</g>\n'
        f'  <text x="39" y="21" font-family="Arial, Helvetica, sans-serif" '
        f'font-size="18" font-weight="700" fill="{foreground}">{text}</text>\n'
        '</svg>\n'
    )


def main():
    repository = api("")
    tag = api("/releases/latest")["tag_name"]
    total_downloads = sum(
        asset["download_count"] for release in pages("/releases")
        if not release["draft"]
        for asset in release["assets"]
    )
    # Fetch and render every badge before writing; failed runs publish nothing.
    badges = {
        "stars.svg": stats_badge("Stars", repository["stargazers_count"],
                                 "#FFDAD5", "#410001", STAR_ICON),
        # GitHub's repository count includes open pull requests, as before.
        "issues.svg": stats_badge("Issues", repository["open_issues_count"],
                                  "#FFB4AA", "#690004", ISSUE_ICON),
        "release.svg": badge(f"Release {tag}", "#BEC2FF", "#181F89", icon_path(GITHUB_ICON)),
        "downloads.svg": badge(f"Downloads {downloads_label(total_downloads)}", "#4CDADB",
                               "#003737", DOWNLOAD_ICON),
    }
    for filename, svg in badges.items():
        (OUT / filename).write_text(svg, encoding="utf-8", newline="\n")


if __name__ == "__main__":
    main()
