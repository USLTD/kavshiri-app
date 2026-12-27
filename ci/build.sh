#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
source ci/version.sh
app=${1:?App required}
case "$app" in wifi-autoconnector|portal-test|portal-capture) ;; *) exit 2;; esac
: "${ANDROID_KEYSTORE_BASE64:?Missing signing secret}"
: "${ANDROID_KEYSTORE_PASSWORD:?Missing signing secret}"
: "${ANDROID_KEY_ALIAS:?Missing signing secret}"
: "${ANDROID_KEY_PASSWORD:?Missing signing secret}"
if [[ "$app" == wifi-autoconnector ]]; then
  export APP_VERSION_CODE="$VERSION_CODE" APP_VERSION_NAME="$RELEASE_VERSION"
  env -u ANDROID_KEYSTORE_BASE64 -u ANDROID_KEYSTORE_PASSWORD -u ANDROID_KEY_ALIAS -u ANDROID_KEY_PASSWORD \
    java -classpath gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain :app:assembleRelease
fi
umask 077
ANDROID_KEYSTORE=$(mktemp "$RUNNER_TEMP/wifi-signing.XXXXXX")
trap 'rm -f "$ANDROID_KEYSTORE"' EXIT
printf '%s' "$ANDROID_KEYSTORE_BASE64" | base64 --decode > "$ANDROID_KEYSTORE"
unset ANDROID_KEYSTORE_BASE64
export ANDROID_KEYSTORE APP_VERSION_CODE="$VERSION_CODE"
export APP_VERSION_NAME="$RELEASE_VERSION"
if [[ "$app" == wifi-autoconnector ]]; then
  mkdir -p "$app/build"
  apksigner sign --ks "$ANDROID_KEYSTORE" --ks-key-alias "$ANDROID_KEY_ALIAS" \
    --ks-pass env:ANDROID_KEYSTORE_PASSWORD --key-pass env:ANDROID_KEY_PASSWORD \
    --out "$app/build/$app.apk" app/build/outputs/apk/release/app-release-unsigned.apk
else
  bash "$app/build.sh"
fi
mkdir -p dist
asset="$app-$RELEASE_VERSION.apk"
cp "$app/build/$app.apk" "dist/$asset"
apksigner verify --verbose --print-certs "dist/$asset"
aapt2 dump badging "dist/$asset" | sed -n '1p' > "$RUNNER_TEMP/$app.badging"
python3 - "$app" "$asset" "$RUNNER_TEMP/$app.badging" <<'PY'
import sys, pathlib, hashlib, json, re
app, asset, badging = sys.argv[1:]
p=pathlib.Path('dist') / asset
fields=dict(re.findall(r"(\w+)='([^']*)'",pathlib.Path(badging).read_text()))
if app == 'wifi-autoconnector':
    import zipfile
    with zipfile.ZipFile(p) as apk:
        for path in apk.namelist():
            if path.endswith(('.dex', '.json', '.arsc')):
                assert b'Tbilisi Loves You' not in apk.read(path), 'Unexpected bundled network profile'
    assert fields['name'] == 'ge.usltd.autoconnect'
    assert p.stat().st_size <= 32 * 1024 * 1024, 'APK exceeds updater size limit'
record={'app':app,'file':asset,'package':fields['name'],'versionName':fields['versionName'],'versionCode':int(fields['versionCode']),'size':p.stat().st_size,'sha256':hashlib.sha256(p.read_bytes()).hexdigest()}
(pathlib.Path('dist') / (app+'.json')).write_text(json.dumps(record,indent=2)+'\n')
PY
