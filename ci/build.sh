#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
source ci/version.sh
app=kavshiri
: "${ANDROID_KEYSTORE_BASE64:?Missing signing secret}"
: "${ANDROID_KEYSTORE_PASSWORD:?Missing signing secret}"
: "${ANDROID_KEY_ALIAS:?Missing signing secret}"
: "${ANDROID_KEY_PASSWORD:?Missing signing secret}"
  export APP_VERSION_CODE="$VERSION_CODE" APP_VERSION_NAME="$RELEASE_VERSION"
  env -u ANDROID_KEYSTORE_BASE64 -u ANDROID_KEYSTORE_PASSWORD -u ANDROID_KEY_ALIAS -u ANDROID_KEY_PASSWORD \
    java -classpath gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain :app:assembleRelease
umask 077
ANDROID_KEYSTORE=$(mktemp "$RUNNER_TEMP/wifi-signing.XXXXXX")
trap 'rm -f "$ANDROID_KEYSTORE"' EXIT
printf '%s' "$ANDROID_KEYSTORE_BASE64" | base64 --decode > "$ANDROID_KEYSTORE"
unset ANDROID_KEYSTORE_BASE64
export ANDROID_KEYSTORE APP_VERSION_CODE="$VERSION_CODE"
export APP_VERSION_NAME="$RELEASE_VERSION"
mkdir -p dist
asset="$app-$RELEASE_VERSION.apk"
apksigner sign --ks "$ANDROID_KEYSTORE" --ks-key-alias "$ANDROID_KEY_ALIAS" \
  --ks-pass env:ANDROID_KEYSTORE_PASSWORD --key-pass env:ANDROID_KEY_PASSWORD \
  --v4-signing-enabled false --out "dist/$asset" app/build/outputs/apk/release/app-release-unsigned.apk
apksigner verify --verbose --print-certs "dist/$asset"
aapt2 dump badging "dist/$asset" | sed -n '1p' > "$RUNNER_TEMP/$app.badging"
python3 - "$app" "$asset" "$RUNNER_TEMP/$app.badging" <<'PY'
import sys, pathlib, hashlib, json, re
app, asset, badging = sys.argv[1:]
p=pathlib.Path('dist') / asset
fields=dict(re.findall(r"(\w+)='([^']*)'",pathlib.Path(badging).read_text()))
if app == 'kavshiri':
    import zipfile
    with zipfile.ZipFile(p) as apk:
        for path in apk.namelist():
            if path.endswith(('.dex', '.json', '.arsc')):
                data = apk.read(path)
                assert b'Tbilisi Loves You' not in data and b'delta-comm.connect' not in data, 'Bundled extension'
        dex = b''.join(apk.read(i) for i in apk.namelist() if i.endswith('.dex'))
        for symbol in (b'PortalAdaptor', b'PortalSession', b'LoginMode'):
            assert b'Lge/usltd/kavshiri/adaptor/' + symbol + b';' in dex, 'Missing extension API'
        assert b'Lge/usltd/kavshiri/capture/CaptureActivity;' in dex, 'Capture activity missing'
    assert fields['name'] == 'ge.usltd.kavshiri'
    assert p.stat().st_size <= 32 * 1024 * 1024, 'APK exceeds updater size limit'
record={'app':app,'file':asset,'package':fields['name'],'versionName':fields['versionName'],'versionCode':int(fields['versionCode']),'size':p.stat().st_size,'sha256':hashlib.sha256(p.read_bytes()).hexdigest()}
(pathlib.Path('dist') / (app+'.json')).write_text(json.dumps(record,indent=2)+'\n')
PY
