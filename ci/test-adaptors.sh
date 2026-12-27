#!/usr/bin/env bash
set -euo pipefail
# Emit only the synthetic test fixture for visual review.
preview_dashboard() {
  if [[ -s app/build/reports/paused.png ]]; then
    base64 -w 3000 app/build/reports/paused.png | sed 's/^/dashboard-png /'
  fi
}
trap preview_dashboard EXIT
java -classpath gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain :app:testDebugUnitTest
