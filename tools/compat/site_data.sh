#!/bin/bash
# Generated site data (docs/data/mods.json, probe.json, probe-wanted.json, reports.json, resources.json; "push" also the audit-worklist-*.tsv the job wrote) for jobs that may
# not push to master.
# master is protected (pull request + review), so scheduled jobs write to the unprotected branch "site-data" instead; the site
# (docs/assets/site.js) reads that branch first and falls back to the copy on master.
#   site_data.sh pull            take a data file from origin/site-data when its last commit there is newer than on HEAD
#   site_data.sh push "<msg>"    commit the working tree's data files to site-data and push (no-op when nothing changed)
#   site_data.sh push-pages "<msg>"   only the rendered store pages (out/*.md): the data files on site-data stay as they are. For jobs
#                                that did not produce data (sync-description): their checkout holds master's copies, which are older than
#                                the bot results on site-data, and "push" would put those old copies back (it did: the probe results of
#                                2026-12-13 and 12-14 were replaced by master's November ones a few hours later)
#   site_data.sh push-newer "<msg>"   like push, but a data file is copied only when its last commit on HEAD is newer than its last commit
#                                on site-data (site-data-sync: a maintainer's newer file wins, an untouched one does not undo bot results)
# Needs full history for "pull" (actions/checkout with fetch-depth: 0).
set -e
cd "$(dirname "$0")/../.."
FILES="mods.json probe.json probe-wanted.json reports.json resources.json"
has_branch() { git ls-remote --exit-code --heads origin site-data >/dev/null 2>&1; }
case "$1" in
  pull)
    has_branch || { echo "site-data: branch does not exist yet"; exit 0; }
    git fetch -q origin site-data
    for f in $FILES; do
      theirs=$(git log -1 --format=%ct FETCH_HEAD -- "docs/data/$f" 2>/dev/null || true)
      ours=$(git log -1 --format=%ct HEAD -- "docs/data/$f" 2>/dev/null || true)
      if [ -n "$theirs" ] && [ "${theirs:-0}" -gt "${ours:-0}" ]; then
        git show "FETCH_HEAD:docs/data/$f" > "docs/data/$f"
        echo "site-data: took docs/data/$f from site-data"
      fi
    done
    ;;
  push|push-pages|push-newer)
    mode="$1"
    msg="${2:-Update site data}"
    d=$(mktemp -d)
    if has_branch; then
      git fetch -q origin site-data
      git worktree add -q -B site-data "$d" FETCH_HEAD
    else
      git worktree add -q --detach "$d"
      git -C "$d" checkout -q --orphan site-data
      git -C "$d" rm -rfq . >/dev/null 2>&1 || true
    fi
    mkdir -p "$d/docs/data"
    for f in $FILES; do
      [ "$mode" = push-pages ] && continue
      [ -f "docs/data/$f" ] || continue
      if [ "$mode" = push-newer ]; then
        theirs=$(git log -1 --format=%ct FETCH_HEAD -- "docs/data/$f" 2>/dev/null || true)
        ours=$(git log -1 --format=%ct HEAD -- "docs/data/$f" 2>/dev/null || true)
        if [ -n "$theirs" ] && [ "${ours:-0}" -le "${theirs:-0}" ]; then echo "site-data: kept the newer docs/data/$f of site-data"; continue; fi
      fi
      cp "docs/data/$f" "$d/docs/data/$f"
    done
    # the audit worklists this checkout's probe runs wrote (changed or new against HEAD); those it did not write stay as they are on site-data
    if [ "$mode" = push ]; then
      { git diff --name-only --diff-filter=d HEAD -- 'docs/data/audit-worklist-*.tsv'; git ls-files --others --exclude-standard -- 'docs/data/audit-worklist-*.tsv'; } |
        while IFS= read -r f; do cp "$f" "$d/$f"; done
    fi
    git -C "$d" add docs/data
    # rendered store pages of a description run (out/*.md): kept on this branch too, so the newest ones have a stable place
    if [ -f out/curseforge.md ] && [ -f out/modrinth.md ]; then
      mkdir -p "$d/description"; cp out/curseforge.md out/modrinth.md "$d/description/"; git -C "$d" add description
    fi
    if git -C "$d" diff --cached --quiet; then
      echo "site-data: no change"
    else
      git -C "$d" -c user.name="github-actions[bot]" -c user.email="41898282+github-actions[bot]@users.noreply.github.com" commit -q -m "$msg"
      git -C "$d" push -q origin site-data
      echo "site-data: pushed"
    fi
    git worktree remove --force "$d"
    ;;
  *) echo "usage: $0 pull | push \"<message>\" | push-pages \"<message>\" | push-newer \"<message>\""; exit 2;;
esac
