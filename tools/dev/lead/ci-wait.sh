#!/bin/bash
# ci-wait.sh <run id>...: waits until each GitHub run has ended and prints its jobs. Run it in the background.
. "$(dirname "$0")/env.sh"
for r in "$@"; do { until [ "$(gh run view "$r" -R $R --json status --jq .status 2>/dev/null)" = completed ]; do sleep 45; done
  gh run view "$r" -R $R --json name,conclusion,jobs --jq '"== \(.name): \(.conclusion)", (.jobs[]|"   \(.conclusion) \(.name)")'; } & done; wait
