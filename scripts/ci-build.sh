#!/usr/bin/env bash
# SPDX-FileCopyrightText: 2026 The LineageOS Project
# SPDX-License-Identifier: Apache-2.0

set -Eeuo pipefail

readonly APP_NAME="Glimpse"
# Install identities. Must match distributionIds in app/build.gradle.kts (docs/DISTRIBUTION.md).
readonly EXPECTED_APPLICATION_ID="org.lineageos.glimpse"
readonly STANDALONE_APPLICATION_ID="io.github.gxbangsong.gkuiphotos"
readonly SIGNER_FILE="release-signer.sha256"
# app/build.gradle.kts copies every *-release.apk here after assembleRelease.
readonly RELEASE_DIR="build/outputs/apk/release"

fail() {
    printf 'ERROR: %s\n' "$*" >&2
    exit 1
}

require_command() {
    command -v "$1" >/dev/null 2>&1 || fail "Required command not found: $1"
}

normalize_fingerprint() {
    tr -d '[:space:]:' | tr '[:upper:]' '[:lower:]'
}

for variable in KEYSTORE_BASE64 KEYSTORE_PASS KEY_ALIAS KEY_PASS; do
    [[ -n "${!variable:-}" ]] || fail "Required secret is empty: $variable"
done

for command in aapt apksigner base64 find gh git jq sha256sum; do
    require_command "$command"
done

[[ -x ./gradlew ]] || fail "Run this script from the repository root"

repository_slug="${GITHUB_REPOSITORY:-}"
if [[ -z "$repository_slug" ]]; then
    remote_url="$(git config --get remote.origin.url || true)"
    remote_url="${remote_url%.git}"
    repository_slug="$(
        printf '%s' "$remote_url" |
            sed -E 's#^https://github\.com/##; s#^ssh://git@github\.com/##; s#^git@github\.com:##'
    )"
fi
[[ "$repository_slug" =~ ^[^/]+/[^/]+$ ]] ||
    fail "Cannot determine GitHub owner/repository for the source link"

commit_hash="$(git rev-parse HEAD)" || fail "Cannot determine the source commit"
server_url="${GITHUB_SERVER_URL:-https://github.com}"
source_url="${server_url}/${repository_slug}/tree/${commit_hash}"

temporary_dir="$(mktemp -d)"
cleanup() {
    rm -rf "$temporary_dir"
}
trap cleanup EXIT

keystore_path="${temporary_dir}/release.keystore"
if ! printf '%s' "$KEYSTORE_BASE64" | base64 --decode >"$keystore_path"; then
    fail "KEYSTORE_BASE64 is not valid base64"
fi
[[ -s "$keystore_path" ]] || fail "Decoded keystore is empty"
chmod 600 "$keystore_path"
export KEYSTORE_FILE="$keystore_path"
export CI=true

# Both distributions are built and must pass every gate before anything is written to dist/:
# a failure in either one publishes nothing (docs/adr/0001-standalone-distribution.md).
rm -rf "$RELEASE_DIR"
./gradlew --no-daemon assembleRelease
legacy_built="${RELEASE_DIR}/app-release.apk"
[[ -f "$legacy_built" ]] || fail "Legacy release APK missing: $legacy_built"
legacy_apk="${temporary_dir}/legacy-release.apk"
cp "$legacy_built" "$legacy_apk"

./gradlew --no-daemon -Pdistribution=standalone assembleRelease
standalone_built="${RELEASE_DIR}/app-standalone-release.apk"
[[ -f "$standalone_built" ]] || fail "Standalone release APK missing: $standalone_built"
standalone_apk="${temporary_dir}/standalone-release.apk"
cp "$standalone_built" "$standalone_apk"

if [[ ! -f "$SIGNER_FILE" ]]; then
    fail "$SIGNER_FILE is missing; verify the fingerprint, add it, and rerun"
fi
expected_signer="$(
    grep -Ev '^[[:space:]]*(#|$)' "$SIGNER_FILE" |
        head -n 1 |
        normalize_fingerprint || true
)"
[[ "$expected_signer" =~ ^[0-9a-f]{64}$ ]] ||
    fail "$SIGNER_FILE must contain one SHA-256 fingerprint"

# inspect_apk <apk> <expected applicationId> <label>
# Gates one APK and sets inspected_application_id / inspected_version_code /
# inspected_version_name / inspected_signer_sha256.
inspect_apk() {
    local apk="$1" expected_id="$2" label="$3" badging package_line signer_output
    badging="$(aapt dump badging "$apk")" || fail "aapt could not inspect the $label APK"
    package_line="$(printf '%s\n' "$badging" | grep -m1 '^package:')"
    inspected_application_id="$(printf '%s\n' "$package_line" | sed -n "s/^package: name='\([^']*\)'.*/\1/p")"
    inspected_version_code="$(printf '%s\n' "$package_line" | sed -n "s/.* versionCode='\([^']*\)'.*/\1/p")"
    inspected_version_name="$(printf '%s\n' "$package_line" | sed -n "s/.* versionName='\([^']*\)'.*/\1/p")"

    [[ "$inspected_application_id" == "$expected_id" ]] ||
        fail "Unexpected $label applicationId: $inspected_application_id (expected $expected_id)"
    [[ ! "$inspected_application_id" =~ (^|\.)(dev|debug)($|\.) ]] ||
        fail "Development applicationId found in $label release APK: $inspected_application_id"
    if printf '%s\n' "$badging" | grep -q '^application-debuggable'; then
        fail "$label release APK is debuggable"
    fi
    [[ "$inspected_version_code" =~ ^[1-9][0-9]*$ ]] ||
        fail "Invalid versionCode in $label APK: $inspected_version_code"
    [[ -n "$inspected_version_name" ]] || fail "$label APK has no versionName"
    [[ "$inspected_version_name" =~ ^[0-9A-Za-z][0-9A-Za-z._-]*$ ]] ||
        fail "versionName is unsafe for an artifact filename: $inspected_version_name"

    if ! signer_output="$(apksigner verify --verbose --print-certs "$apk" 2>&1)"; then
        printf '%s\n' "$signer_output" >&2
        fail "$label APK signature verification failed"
    fi
    inspected_signer_sha256="$(
        printf '%s\n' "$signer_output" |
            sed -n 's/^Signer #1 certificate SHA-256 digest: //p' |
            head -n 1 |
            normalize_fingerprint
    )"
    [[ "$inspected_signer_sha256" =~ ^[0-9a-f]{64}$ ]] ||
        fail "Could not read the $label signing certificate SHA-256 fingerprint"
    if printf '%s\n' "$signer_output" | grep -q '^Signer #2 '; then
        fail "$label APK has more than one signer"
    fi
    [[ "$inspected_signer_sha256" == "$expected_signer" ]] ||
        fail "$label signing certificate mismatch (actual $inspected_signer_sha256, expected $expected_signer)"
}

inspect_apk "$legacy_apk" "$EXPECTED_APPLICATION_ID" legacy
application_id="$inspected_application_id"
version_code="$inspected_version_code"
version_name="$inspected_version_name"
signer_sha256="$inspected_signer_sha256"

inspect_apk "$standalone_apk" "$STANDALONE_APPLICATION_ID" standalone
standalone_application_id="$inspected_application_id"
[[ "$inspected_version_code" == "$version_code" && "$inspected_version_name" == "$version_name" ]] ||
    fail "Distributions disagree on version: legacy $version_code/$version_name, standalone $inspected_version_code/$inspected_version_name"
[[ "$inspected_signer_sha256" == "$signer_sha256" ]] ||
    fail "Distributions are signed by different certificates"

previous_release_json=""
previous_release_error="${temporary_dir}/previous-release-error.txt"
if ! previous_release_json="$(
    gh release view --repo "$repository_slug" --json tagName,assets 2>"$previous_release_error"
)"; then
    if grep -Eqi 'no releases found|release not found|HTTP 404|Not Found' \
        "$previous_release_error"; then
        printf 'No previous GitHub Release; skipping the versionCode comparison.\n'
    else
        cat "$previous_release_error" >&2
        fail "Could not query the previous GitHub Release"
    fi
fi

if [[ -n "$previous_release_json" ]] &&
    [[ "$(printf '%s' "$previous_release_json" | jq -r \
        '[.assets[].name] | index("build-info.json") != null')" == "true" ]]; then
    previous_tag="$(printf '%s' "$previous_release_json" | jq -r '.tagName')"
    previous_dir="${temporary_dir}/previous"
    mkdir -p "$previous_dir"
    gh release download "$previous_tag" --repo "$repository_slug" \
        --pattern build-info.json --dir "$previous_dir" --clobber
    previous_version_code="$(jq -er '.versionCode | numbers' \
        "${previous_dir}/build-info.json")" ||
        fail "Previous build-info.json has no numeric versionCode"
    [[ "$previous_version_code" =~ ^[0-9]+$ ]] ||
        fail "Previous versionCode is invalid: $previous_version_code"
    (( version_code > previous_version_code )) ||
        fail "versionCode $version_code must exceed previous release $previous_version_code"
elif [[ -n "$previous_release_json" ]]; then
    printf 'Previous release has no build-info.json; skipping first-run version comparison.\n'
fi

rm -rf dist
mkdir -p dist
# Legacy asset names are unchanged: Glimpse-<versionName>.apk and build-info.json.
artifact_name="${APP_NAME}-${version_name}.apk"
artifact_path="dist/${artifact_name}"
cp "$legacy_apk" "$artifact_path"
apk_sha256="$(sha256sum "$artifact_path" | awk '{print $1}')"
printf '%s  %s\n' "$apk_sha256" "$artifact_name" >"${artifact_path}.sha256"

standalone_artifact_name="${APP_NAME}-standalone-${version_name}.apk"
standalone_artifact_path="dist/${standalone_artifact_name}"
cp "$standalone_apk" "$standalone_artifact_path"
standalone_apk_sha256="$(sha256sum "$standalone_artifact_path" | awk '{print $1}')"
printf '%s  %s\n' "$standalone_apk_sha256" "$standalone_artifact_name" >"${standalone_artifact_path}.sha256"

# write_build_info <applicationId> <apk sha256> <output>  (same field names for both)
write_build_info() {
jq -n \
    --arg applicationId "$1" \
    --argjson versionCode "$version_code" \
    --arg versionName "$version_name" \
    --arg signer_sha256 "$signer_sha256" \
    --arg apk_sha256 "$2" \
    --arg commit "$commit_hash" \
    --arg source "$source_url" \
    '{
        applicationId: $applicationId,
        application_id: $applicationId,
        versionCode: $versionCode,
        version_code: $versionCode,
        versionName: $versionName,
        version_name: $versionName,
        signer_sha256: $signer_sha256,
        apk_sha256: $apk_sha256,
        commit: $commit,
        source_url: $source
    }' >"$3"
}
write_build_info "$application_id" "$apk_sha256" dist/build-info.json
write_build_info "$standalone_application_id" "$standalone_apk_sha256" dist/build-info-standalone.json

tag="v${version_name}"
if [[ -n "${GITHUB_OUTPUT:-}" ]]; then
    {
        printf 'tag=%s\n' "$tag"
        printf 'application_id=%s\n' "$application_id"
        printf 'version_code=%s\n' "$version_code"
        printf 'version_name=%s\n' "$version_name"
        printf 'signer_sha256=%s\n' "$signer_sha256"
        printf 'apk_sha256=%s\n' "$apk_sha256"
        printf 'standalone_application_id=%s\n' "$standalone_application_id"
        printf 'standalone_apk_sha256=%s\n' "$standalone_apk_sha256"
        printf 'commit=%s\n' "$commit_hash"
        printf 'source_url=%s\n' "$source_url"
    } >>"$GITHUB_OUTPUT"
fi

printf 'Release artifact: %s\n' "$artifact_path"
printf 'Standalone artifact: %s\n' "$standalone_artifact_path"
printf 'Release tag: %s\n' "$tag"
printf 'Signer SHA-256: %s\n' "$signer_sha256"
