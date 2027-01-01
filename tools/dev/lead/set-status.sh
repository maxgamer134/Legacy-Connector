#!/bin/bash
# The issue's status field: set-status.sh <backlog|todo|progress|review|done|notplanned|duplicate> <issue number>...
# progress = a worker has it, review = a fix or answer is posted and the reporter is asked, todo = workable and free, backlog = large or undecided.
. "$(dirname "$0")/env.sh"
case "$1" in backlog) s=IS_kgAC;; todo) s=IS_kgAD;; progress) s=IS_kgAE;; review) s=IS_kgAI;; done) s=IS_kgAF;; notplanned) s=IS_kgAG;; duplicate) s=IS_kgAH;; *) sed -n 2,3p "$0"; exit 2;; esac; shift
for n in "$@"; do { id=$(gh issue view "$n" -R $R --json id --jq .id)
  gh api graphql -f query='mutation($i:ID!,$s:ID!){setIssueStatus(input:{issueId:$i,statusId:$s}){issue{number status{name}}}}' -f i="$id" -f s="$s" --jq '.data.setIssueStatus.issue | "#\(.number) \(.status.name)"' 2>&1 | cut -c1-160; } & done; wait
