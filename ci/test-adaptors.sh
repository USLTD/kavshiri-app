#!/usr/bin/env bash
set -euo pipefail
# Retry throttled Maven downloads only. Assertion and compilation errors fail immediately.
log=$(mktemp)
trap 'rm -f "$log"' EXIT
for attempt in 1 2 3; do
  if java -classpath gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain :app:testDebugUnitTest 2>&1 | tee "$log"; then
    for name in online narrow searchable single filtered extensions; do
      if [[ -s app/build/reports/$name.png ]]; then
        base64 -w 3000 "app/build/reports/$name.png" | sed "s/^/$name-png /"
      fi
    done
    exit 0
  fi
  if [[ "$attempt" == 3 ]] || ! grep -q 'Received status code 429' "$log"; then
    exit 1
  fi
  echo "Dependency download throttled. Retrying in $((30 * attempt)) seconds."
  sleep "$((30 * attempt))"
done
