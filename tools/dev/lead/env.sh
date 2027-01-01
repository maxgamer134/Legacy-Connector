# Sourced by the scripts of this folder: paths and the repository, the same on Windows (Git Bash) and macOS.
R=KyleBeep/Legacy-Connector
here() { if command -v cygpath >/dev/null; then cygpath -m "$1"; else echo "$1"; fi; }
W=$(here "$(git rev-parse --show-toplevel)")                                            # this worktree
M=$(here "$(git worktree list --porcelain | sed -n '1s/^worktree //p')")                # the main checkout: test jars, build/moddev, state of the lead
if command -v cygpath >/dev/null; then SEP=';'; else SEP=':'; fi
PY=$(command -v python || command -v python3)
LEAD=$M/test-mods-lead                                                                   # gitignored
