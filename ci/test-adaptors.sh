#!/usr/bin/env bash
set -euo pipefail
preview_dashboard() {
  for name in online setup narrow extensions; do
    if [[ -s app/build/reports/$name.png ]]; then
      base64 -w 3000 "app/build/reports/$name.png" | sed "s/^/$name-png /"
    fi
  done
}
trap preview_dashboard EXIT
java -classpath gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain :app:testDebugUnitTest
