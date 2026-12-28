#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
source ci/version.sh
asset="kavshiri-$RELEASE_VERSION.apk"
python3 - "$RELEASE_VERSION" "$RELEASE_TAG" "$PRERELEASE" "$asset" <<'PY'
import json,sys,pathlib,os,hashlib
version,tag,pre,filename=sys.argv[1:]
d=pathlib.Path('dist')
rec=json.loads((d/'kavshiri.json').read_text())
assert rec['app']=='kavshiri' and rec['package']=='ge.usltd.kavshiri'
assert rec['versionName']==version and rec['file']==filename
assert hashlib.sha256((d/filename).read_bytes()).hexdigest()==rec['sha256']
(d/'latest.json').write_text(json.dumps({'version':version,'tag':tag,'prerelease':pre=='true','commit':os.environ['GITHUB_SHA'],'assets':[rec]},indent=2)+'\n')
PY
(cd dist && sha256sum "$asset" latest.json > SHA256SUMS.txt && sha256sum -c SHA256SUMS.txt)
{
  printf '## Kavshiri %s\n\n' "$RELEASE_VERSION"
  printf 'Kavshiri starts with no installed extensions. Open **Extensions → Browse** to install a private Kotlin APK. Enable it, choose a mode if available, then tap **Start**. Search appears inside the picker for seven or more modes.\n\n'
  printf 'Open **Logs → Portal capture** for a local recording. Capture works without an extension.\n\n'
  printf '[Extension source](https://github.com/USLTD/kavshiri-extensions) · [Guide](https://github.com/USLTD/kavshiri-app/blob/main/README.md)\n\n'
  printf '## Changes\n\n'
  previous=$(git describe --tags --match 'v[0-9]*' --abbrev=0 HEAD^ 2>/dev/null || true)
  git log -n 12 --no-merges --format='- %s (%h)' "${previous:+$previous..}$GITHUB_SHA"
} > "$RUNNER_TEMP/release-notes.md"
if gh release view "$RELEASE_TAG" >/dev/null 2>&1; then
  echo "Release $RELEASE_TAG already exists."
  exit 0
fi
args=(--target "$GITHUB_SHA" --title "Kavshiri $RELEASE_TAG" --notes-file "$RUNNER_TEMP/release-notes.md")
if [[ "$PRERELEASE" == true ]]; then args+=(--prerelease --latest=false); else args+=(--verify-tag --latest); fi
gh release create "$RELEASE_TAG" "dist/$asset" dist/latest.json dist/SHA256SUMS.txt "${args[@]}"
