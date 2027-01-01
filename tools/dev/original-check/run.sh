#!/bin/bash
# Original against ours (docs/wiki/Development.md): fetches the official client jars from Mojang, checks their SHA-1, runs the comparison and
# deletes the jars. Nothing of them is kept, cached, uploaded or printed. usage: tools/dev/original-check/run.sh [version ...]
# Exit code: 0 as the original, 1 differences, 3 NOT RUN (a jar could not be fetched, or the check did not start). Not run is never ok.
cd "$(dirname "$0")/../../.." || exit 3
versions=("$@"); [ ${#versions[@]} -eq 0 ] && versions=(1.12.2 1.7.10 b1.7.3)
dir=$(mktemp -d "${RUNNER_TEMP:-${TMPDIR:-/tmp}}/original.XXXXXX") || exit 3
trap 'rm -rf "$dir"' EXIT
summary() { echo "$1"; [ -z "$GITHUB_STEP_SUMMARY" ] || echo "$1" >> "$GITHUB_STEP_SUMMARY"; }
sha() { if command -v sha1sum > /dev/null; then sha1sum "$1"; else shasum "$1"; fi | cut -d' ' -f1; }
# A short outage must not turn the check red: four tries in all, with a longer pause before each further one.
fetch() {
  local pause
  for pause in ${ORIGINAL_CHECK_PAUSES:-0 20 60 120}; do
    [ "$pause" = 0 ] || { echo "original check: fetching again in $pause s ($why)"; sleep "$pause"; }
    rm -f "$2"
    if ! curl -fsSL --connect-timeout 20 --max-time 120 -o "$2" "${ORIGINAL_CHECK_URL:-https://piston-data.mojang.com/v1/objects}/$1/client.jar"; then why="no answer"; continue; fi
    [ "$(sha "$2")" != "$1" ] || return 0
    why="another SHA-1"
  done
  return 1
}
result=0
for v in "${versions[@]}"; do
  case "$v" in
    1.12.2) want=0f275bc1547d01fa5f56ba34bdc87d981ee12daf;;
    1.7.10) want=e80d9b3bf5085002218d4be59e668bac718abbc6;;
    b1.7.3) want=43db9b498cb67058d2e12d394e6507722e71bb45;;
    *) summary "original check $v: NOT RUN (no such version)"; result=3; continue;;
  esac
  if ! fetch "$want" "$dir/$v.jar"; then summary "original check $v: NOT RUN (the official jar could not be fetched: $why)"; result=3; continue; fi
  jar="$dir/$v.jar"; command -v cygpath > /dev/null && jar=$(cygpath -m "$jar")
  ./gradlew originalCheck -q --no-build-cache -PoriginalVersion="$v" -PoriginalJar="$jar" > "$dir/out.txt" 2> "$dir/err.txt"
  grep -vE "^\[[0-9:]+\] |StatusConsoleListener" "$dir/out.txt" # without what the old classes log
  last=$(grep "^original check $v: " "$dir/out.txt" | tail -2)
  case "$last" in
    *": ok"*) summary "$last";;
    *": FAILED"*) summary "$last"; [ $result -eq 3 ] || result=1;;
    *) head -40 "$dir/err.txt"; summary "original check $v: NOT RUN (it did not come to a result)"; result=3;;
  esac
  rm -f "$dir/$v.jar"
done
[ $result -ne 3 ] || [ -z "$GITHUB_ACTIONS" ] || echo "::error::original check: NOT RUN, nothing was compared for at least one version"
exit $result
