#!/bin/bash
# gate-fail.sh <id of a Check run>: names the failed unit tests with their messages.
. "$(dirname "$0")/env.sh"; O=${TEMP:-${TMPDIR:-/tmp}}
D="$O/gf-$1"; [ -d "$D" ] || gh run download "$1" -R $R -n gate-reports -D "$D" || { echo "no gate-reports: another job than \"check\" failed, use job-log.sh"; exit 1; }
grep -nE 'tests completed|What went wrong|: error:|check_[a-z_]+.*(fail|new)' "$D/build/devtools/gate.log" | cut -c1-300 | head -12
for I in "$D"/build/reports/tests/test/index.html "$D"/loader/build/reports/tests/test/index.html; do [ -f "$I" ] || continue
  for c in $(sed -n '/<h2>Failed</,/<h2>All/p' "$I" | grep -oE 'href="[^"#]+index.html"' | sed 's/href="//;s/"//' | sort -u); do
    d=$(dirname "$I")/$(dirname "$c"); for f in "$d"/*.html; do m=$(sed 's/<[^>]*>//g' "$f" | grep -E 'Error|Exception|expected' | head -4 | cut -c1-500); case "$f" in */index.html) ;; *) [ -n "$m" ] && echo "== $(basename "$d") $(basename "$f")" && echo "$m";; esac; done; done; done
