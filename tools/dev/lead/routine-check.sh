#!/bin/bash
# What changed since the last check (4 s): new issues, comments of others, pull requests, runs, the busiest fork, worker commits not on master.
#   bash tools/dev/lead/routine-check.sh          looks
#   bash tools/dev/lead/routine-check.sh --done   everything shown was handled: the next look starts from there
. "$(dirname "$0")/env.sh"; cd "$M" || exit 1; mkdir -p "$LEAD"; S=$LEAD/last-issue-check.txt
if [ "$1" = --done ]; then mv -f "$S.new" "$S" && echo "next look from $(cat "$S")"; exit; fi
since=$(tr -d '\r\n ' < "$S" 2>/dev/null); [ -n "$since" ] || { echo "first use: write the time to start from, e.g. 2027-01-01T18:00:00Z, into $S"; exit 2; }
now=$(date -u +%Y-%m-%dT%H:%M:%SZ); T=$(mktemp -d); me=$(gh api user --jq .login)
git remote get-url maxfork >/dev/null 2>&1 || git remote add maxfork https://github.com/maxgamer134/Legacy-Connector.git
{ gh api --paginate "repos/$R/issues?state=all&since=$since&per_page=100" --jq '.[] | select(.created_at>="'$since'") | "NEW #\(.number) \(.user.login) \(.title)\n\(.body // "" | .[0:2500])"' > $T/i 2>&1 && echo ok > $T/ok1; } &
{ gh api --paginate "repos/$R/issues/comments?since=$since&per_page=100" --jq '.[] | select(.user.login!="'$me'") | "COMMENT #\(.issue_url|split("/")|last) \(.user.login) \(.created_at): \(.body[0:2500])"' > $T/c 2>&1 && echo ok > $T/ok2; } &
gh pr list -R $R --state open --json number,title,author,updatedAt --jq '.[]|"PR #\(.number) \(.author.login) \(.updatedAt) \(.title)"' > $T/p 2>&1 &
gh run list -R $R --limit 12 --json workflowName,databaseId,status,conclusion,headBranch,headSha --jq '.[]|select(.conclusion!="skipped")|"\(.workflowName) \(.databaseId) \(.headBranch) \(.status) \(.conclusion) \(.headSha[0:9])"' > $T/r 2>&1 &
{ git fetch -q origin 2>$T/fo || echo "ORIGIN FETCH FAILED: $(head -1 $T/fo)" > $T/fe; } &
{ git fetch -q --prune maxfork 2>$T/ff || echo "FORK FETCH FAILED: $(head -1 $T/ff)" > $T/fe2; } &
wait
echo "since $since"; cat $T/fe $T/fe2 2>/dev/null
echo "--- new issues"; cat $T/i; echo "--- comments of others"; cat $T/c; echo "--- pull requests"; cat $T/p; echo "--- runs"; cat $T/r
echo "--- fork: 12 newest branches"; git for-each-ref --sort=-committerdate --count=12 --no-merged origin/master --format='%(committerdate:format:%m-%d %H:%M) %(refname:short) %(subject)' refs/remotes/maxfork | cut -c1-150
echo "--- workers (local branches w<date>-<name>)"
git for-each-ref --no-merged origin/master --sort=-committerdate --count=15 --format='%(refname:short)' 'refs/heads/w[0-9]*-*' | while read -r b; do echo "$b"; git log --no-merges --format='   %h %cd %s' --date=format:'%m-%d %H:%M' origin/master.."$b" | cut -c1-150 | head -12; done
if [ -f $T/ok1 ] && [ -f $T/ok2 ]; then echo $now > "$S.new"; else echo "ISSUE QUERY FAILED: do not use --done"; fi
rm -r "$T"
