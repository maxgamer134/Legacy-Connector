#!/bin/bash
# job-log.sh <run id> <job name>...: saves the log of each job as <temp>/job-<name>.txt without colours, all at once.
. "$(dirname "$0")/env.sh"; O=${TEMP:-${TMPDIR:-/tmp}}
r=$1; shift
for n in "$@"; do ( id=$(gh run view $r -R $R --json jobs --jq ".jobs[]|select(.name==\"$n\")|.databaseId")
 gh api --allow-escape-sequences repos/$R/actions/jobs/$id/logs | sed -E 's/^[^ ]*Z //; s/\x1b\[[0-9;]*m//g' > "$O/job-$n.txt"; echo "$n $(wc -l < "$O/job-$n.txt") lines" ) & done; wait
