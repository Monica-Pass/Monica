#!/usr/bin/env bash
set -euo pipefail

args=(:app:testDebugUnitTest --stacktrace --no-daemon "$@")
./gradlew "${args[@]}" && exit 0

# Robolectric fetches SDK jars outside Gradle. Retry only Maven Central throttling.
python3 - <<'PY'
from pathlib import Path
import xml.etree.ElementTree as ET

reports = Path('app/build/test-results/testDebugUnitTest')
failures = [failure.text or '' for report in reports.glob('TEST-*.xml')
            for failure in ET.parse(report).iterfind('.//failure')]
if not failures or not all('429 for URL: https://repo1.maven.org/maven2/org/robolectric/' in failure
                           for failure in failures):
    raise SystemExit(1)
PY

echo 'Robolectric hit HTTP 429. Retrying once via repo.maven.apache.org.'
export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Drobolectric.dependency.repo.url=https://repo.maven.apache.org/maven2"
./gradlew "${args[@]}"
