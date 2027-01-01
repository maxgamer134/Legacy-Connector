#!/bin/bash
# merge-pr-when-green.sh <pr> <full head sha>: waits for the checks and merges exactly that head when every one passed, else says what failed. Run it in the background.
. "$(dirname "$0")/env.sh"
gh pr checks "$1" -R $R --watch --interval 30 >/dev/null 2>&1; rc=$?
gh pr checks "$1" -R $R 2>/dev/null | cut -f1,2
[ $rc = 0 ] || { echo "PR $1 NOT merged: checks ended with $rc"; exit 1; }
gh pr merge "$1" -R $R --merge --match-head-commit "$2" && gh pr view "$1" -R $R --json state,mergeCommit --jq '"\(.state) \(.mergeCommit.oid)"'
