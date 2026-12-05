#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."

usage() {
  cat <<'EOF'
Usage: scripts/release.sh [VERSION | --same] [--dry-run] [--push]

Build a signed Quick Note bundle in releases/quicknote-VERSION-CODE.aab.
With no version argument, increment the patch version and version code.
VERSION sets the version name and increments the code. --same keeps both.
--dry-run prints the version and output path without building.
--push commits the version bump, tags vVERSION-CODE, and pushes the current branch and tag.

Create keystore.properties in the repository root with storeFile, storePassword,
keyAlias, and keyPassword for Quick Note's Play upload key. Relative storeFile
paths are resolved from app/. To rebuild the current release, use --same.
EOF
}

die() { printf 'error: %s\n' "$*" >&2; exit 1; }

gradle_file=app/build.gradle.kts
semver='^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$'
requested_name=
same=false
push=false
dry_run=false
for arg in "$@"; do
  case "$arg" in
    --same) same=true ;;
    --push) push=true ;;
    --dry-run) dry_run=true ;;
    -h|--help) usage; exit 0 ;;
    -*) die "unknown option '$arg' (see --help)" ;;
    *) [[ -z "$requested_name" ]] || die 'pass only one version name'; requested_name=$arg ;;
  esac
done
if $same && [[ -n "$requested_name" ]]; then
  die '--same cannot be combined with a version name'
fi

old_code=$(sed -nE 's/^[[:space:]]*versionCode = ([0-9]+)$/\1/p' "$gradle_file")
old_name=$(sed -nE 's/^[[:space:]]*versionName = "([^"]+)"$/\1/p' "$gradle_file")
[[ "$old_code" =~ ^[1-9][0-9]*$ && -n "$old_name" && "$old_name" != *$'\n'* ]] ||
  die "couldn't read one versionCode and versionName from $gradle_file"

new_code=$old_code
new_name=$old_name
if ! $same; then
  new_code=$((old_code + 1))
  if [[ -n "$requested_name" ]]; then
    new_name=$requested_name
  else
    [[ "$old_name" =~ $semver ]] || die "pass a version name such as 1.2.0"
    new_name="${BASH_REMATCH[1]}.${BASH_REMATCH[2]}.$((BASH_REMATCH[3] + 1))"
  fi
fi
[[ "$new_name" =~ $semver ]] || die "version name must be X.Y.Z (got '$new_name')"
tag="v$new_name-$new_code"
output="releases/quicknote-$new_name-$new_code.aab"
printf 'Quick Note %s (%s) → %s (%s)\nBundle: %s\n' "$old_name" "$old_code" "$new_name" "$new_code" "$output"
if $push; then
  printf 'Git tag: %s\n' "$tag"
fi
if $dry_run; then
  exit 0
fi

[[ -f keystore.properties ]] || die 'keystore.properties is missing (see --help)'
if [[ -z "${JAVA_HOME:-}" && -d '/Applications/Android Studio.app/Contents/jbr/Contents/Home' ]]; then
  export JAVA_HOME='/Applications/Android Studio.app/Contents/jbr/Contents/Home'
fi
if [[ -z "${ANDROID_HOME:-}${ANDROID_SDK_ROOT:-}" && -d "$HOME/Library/Android/sdk" ]]; then
  export ANDROID_HOME="$HOME/Library/Android/sdk"
fi
keytool=${JAVA_HOME:+$JAVA_HOME/bin/}keytool
jarsigner=${JAVA_HOME:+$JAVA_HOME/bin/}jarsigner
command -v "$keytool" >/dev/null && command -v "$jarsigner" >/dev/null || die 'a JDK with keytool and jarsigner is required'

if $push; then
  branch=$(git symbolic-ref --quiet --short HEAD) || die '--push requires a checked-out branch'
  [[ -z "$(git status --porcelain)" ]] || die '--push requires a clean working tree'
  if git show-ref --verify --quiet "refs/tags/$tag"; then
    die "tag $tag already exists locally"
  fi
fi

scratch=$(mktemp -d)
restore_version=false
cleanup() {
  local status=$?
  if $restore_version; then
    cp "$scratch/build.gradle.kts" "$gradle_file"
    printf 'Restored %s (%s) in %s.\n' "$old_name" "$old_code" "$gradle_file" >&2
  fi
  rm -rf "$scratch"
  return "$status"
}
trap cleanup EXIT
if ! $same; then
  cp "$gradle_file" "$scratch/build.gradle.kts"
  restore_version=true
  sed -E "s/^([[:space:]]*)versionCode = [0-9]+$/\1versionCode = $new_code/; s/^([[:space:]]*)versionName = \"[^\"]+\"$/\1versionName = \"$new_name\"/" \
    "$scratch/build.gradle.kts" > "$gradle_file"
fi

./gradlew --console=plain :app:signingReport :app:bundleRelease | tee "$scratch/gradle.log"
bundle=app/build/outputs/bundle/release/app-release.aab
expected=$(awk '/^Variant: / { release = ($2 == "release") } release && /^SHA-256: / { print $2; exit }' "$scratch/gradle.log")
[[ -s "$bundle" && -n "$expected" ]] || die 'Gradle did not produce a bundle and report a release signing certificate'
LC_ALL=C "$jarsigner" -verify "$bundle" > /dev/null
actual=$(LC_ALL=C "$keytool" -J-Duser.language=en -printcert -jarfile "$bundle" |
  awk '/SHA256:/ && !found { print $2; found = 1 }')
[[ "$actual" == "$expected" ]] || die 'bundle certificate does not match the configured release key'
mkdir -p releases
cp "$bundle" "$output"

if $push; then
  if ! $same; then
    git add -- "$gradle_file"
    if ! git commit -m "Release $new_name ($new_code)"; then
      git restore --staged -- "$gradle_file"
      die 'release commit failed'
    fi
  fi
  restore_version=false
  git tag "$tag"
  git push --atomic origin "HEAD:refs/heads/$branch" "refs/tags/$tag"
fi
restore_version=false
printf 'Signed bundle: %s/%s\n' "$PWD" "$output"
