#!/usr/bin/env bash
set -euo pipefail

args=(:app:testDebugUnitTest --stacktrace --no-daemon "$@")
mirror=https://maven-central.storage-download.googleapis.com/maven2
JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Drobolectric.dependency.repo.url=$mirror" \
    ./gradlew "${args[@]}" && exit 0

# Retry only when all failures are SDK download errors from the mirror.
python3 - "$mirror" <<'PY'
from pathlib import Path
import sys
import xml.etree.ElementTree as ET

reports = Path('app/build/test-results/testDebugUnitTest')
sdk_url = sys.argv[1] + '/org/robolectric/android-all-instrumented/'


def download_error(trace):
    return any(
        sdk_url in line and ('java.io.IOException:' in line or 'java.io.FileNotFoundException:' in line)
        for line in trace.splitlines()
    )


failures = [node.text or '' for report in reports.glob('TEST-*.xml')
            for node in ET.parse(report).iter() if node.tag in ('failure', 'error')]
if not failures or not all(map(download_error, failures)):
    raise SystemExit(1)
PY

echo 'Robolectric SDK download failed. Retrying once via repo.maven.apache.org.'
export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Drobolectric.dependency.repo.url=https://repo.maven.apache.org/maven2"
./gradlew "${args[@]}"
