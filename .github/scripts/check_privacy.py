#!/usr/bin/env python3
"""Check the Git index without printing matched values or reading unstaged edits."""

import argparse
import re
import subprocess
import sys
from pathlib import PurePosixPath


DOCS = 'Monica for Android/docs/'
VERIFICATION = DOCS + 'verification/'
PUBLIC_FIXTURES = {
    'autofill-form-corpus-335.csv',
    'bitwarden-capabilities-current-325.csv',
    'browser-notification-fixture.html',
    'dedup-engine-design-325-model.py',
}
RULES = {
    'local user directory': re.compile(
        rb'(?i)(?:[a-z]:[\\/]+users[\\/]+|(?:^|[\s\x60"\x27=])/(?:Users|home)/)[^/\\<>\s]+[\\/]'
    ),
    'private workspace': re.compile(rb'(?i)(?:[a-z]:[\\/]+(?:MonicaEvidence|WechatFile)[\\/]|wxid_[a-z0-9_-]{8,})'),
    'chat reference': re.compile(
        rb'(?i)(?:thread://|codex://threads/)[a-z0-9_-]{8,}|'
        rb'(?:\xe4\xbc\x9a\xe8\xaf\x9d|thread|session|codex)[^\r\n]{0,40}'
        rb'\b[0-9a-f]{8}-[0-9a-f]{4}-7[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}\b'
    ),
    'wireless device ID': re.compile(rb'adb-[a-zA-Z0-9]{6,}-[a-zA-Z0-9]+\._adb-tls-connect'),
    'service credential': re.compile(
        rb'\b(?:gh[pousr]_[\w]{30,}|github_pat_[\w]{40,}|glpat-[\w-]{18,}|'
        rb'AKIA[A-Z0-9]{16}|AIzaSy[\w-]{33}|sk-proj-[\w-]{40,}|[0-9]{8,12}:[\w-]{32,})\b'
    ),
    'private key material': re.compile(rb'-----BEGIN (?:[A-Z0-9 ]+ )?PRIVATE KEY-----\s+[A-Za-z0-9+/]{48,}'),
}


def path_issue(path):
    name = PurePosixPath(path).name.lower()
    if name in {'.env', 'local.properties', 'key.properties', 'id_rsa', 'id_ed25519'} or name.endswith(
        ('.jks', '.keystore', '.p12', '.pfx', '.kdbx', '.key')
    ):
        return 'local configuration, signing key or vault'
    if path.startswith(VERIFICATION):
        relative = path[len(VERIFICATION):]
        if relative not in PUBLIC_FIXTURES and (not name.endswith('.md') or 'handoff' in name):
            return 'raw verification artifact'
    if path.startswith(DOCS) and (
        path[len(DOCS):].split('/')[0].endswith('-device')
        or name == 'window-trace.txt'
        or (name.endswith('-verification.json') and path != DOCS + 'pending-content-315-verification.json')
    ):
        return 'raw device or test output'
    if path in {'staged_status.txt', 'MonicaDocs/docs/public/github-commits.json'} or path.startswith(
        'documentation/website/dist/'
    ):
        return 'generated output'
    return None


def check(path, data):
    issue = path_issue(path)
    if issue:
        yield issue
    # Rust panic locations survive symbol stripping in release libraries.
    if path.endswith('.so') and data.startswith(b'\x7fELF'):
        if RULES['local user directory'].search(data) or RULES['private workspace'].search(data):
            yield 'local build path in native library'
        return
    if data.startswith((b'\xff\xfe', b'\xfe\xff')):
        data = data.decode('utf-16', errors='replace').encode()
    elif b'\0' in data[:8192]:
        return
    for label, pattern in RULES.items():
        if pattern.search(data):
            yield label


def git(*args):
    return subprocess.check_output(['git', *args])


def staged_blobs(scan_all):
    changed = None
    if not scan_all:
        changed = set(git('diff', '--cached', '--no-renames', '--name-only', '--diff-filter=ACMT', '-z').split(b'\0'))
    with subprocess.Popen(['git', 'cat-file', '--batch'], stdin=subprocess.PIPE, stdout=subprocess.PIPE) as reader:
        for entry in git('ls-files', '--stage', '-z').split(b'\0'):
            if not entry:
                continue
            info, path = entry.split(b'\t', 1)
            mode, oid, stage = info.split()
            if mode == b'160000' or (changed is not None and path not in changed):
                continue
            if stage != b'0':
                raise RuntimeError('Resolve index conflicts before checking privacy.')
            reader.stdin.write(oid + b'\n')
            reader.stdin.flush()
            _, kind, size = reader.stdout.readline().split()
            data = reader.stdout.read(int(size))
            if kind != b'blob' or reader.stdout.read(1) != b'\n':
                raise RuntimeError('Could not read staged Git blob.')
            yield path.decode('utf-8', 'replace'), data
        reader.stdin.close()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--all', action='store_true', help='inspect all tracked files in the index')
    args = parser.parse_args()
    issues = 0
    count = 0
    for path, data in staged_blobs(args.all):
        count += 1
        for reason in check(path, data):
            print(f'Privacy check: {path!r}: {reason}', file=sys.stderr)
            issues += 1
    print(f'Privacy check: {count} files, {issues} findings.')
    return int(issues > 0)


if __name__ == '__main__':
    sys.exit(main())
