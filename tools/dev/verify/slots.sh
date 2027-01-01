# Server slots shared by all workers on the machine (at most three headless servers at once), sourced by tools/dev/verify.sh. A slot is a folder: whoever
# makes it holds it. Its `owner` file names the holder, so a slot whose run was killed is taken over instead of blocking every later run. A slot without
# an owner file (made by hand), of another tool or of another process table (a container, another Git Bash) is never touched: its owner cannot be checked.
SLOTS="${VERIFY_SLOTS:-/tmp/legacyconnector-server.lock /tmp/legacyconnector-server.lock.2 /tmp/legacyconnector-server.lock.3}"
MYSLOT=""

# the process table a pid of this shell belongs to
slot_table() { { readlink /proc/self/ns/pid 2>/dev/null || uname -n; cygpath -w / 2>/dev/null; } | tr -d '\r' | tr '\n' ' ' | tr -s ' ' '_'; }
SLOT_TABLE="$(slot_table)"

slot_owner_dead() { # slot_owner_dead <slot>: its owner is a verify.sh of this process table that no longer runs
  local tool word pid table rest
  read -r tool word pid table rest 2>/dev/null < "$1/owner" || return 1
  [ "$tool $word" = "verify.sh pid" ] && [ "$table" = "$SLOT_TABLE" ] || return 1
  case "$pid" in ''|*[!0-9]*) return 1;; esac
  ! kill -0 "$pid" 2>/dev/null
}

# renamed first, so of two waiting runs only one takes it away; if another run took the slot over in between, it gets it back
reclaim_slot() {
  local sl="$1" old="$1.dead.${BASHPID:-$$}"
  slot_owner_dead "$sl" && mv "$sl" "$old" 2>/dev/null || return 1
  if ! slot_owner_dead "$old"; then mv "$old" "$sl"; return 1; fi
  echo "server slot $sl taken over, its owner is gone: $(cat "$old/owner")" >&2
  rm -f "$old/owner"; rmdir "$old"
}

take_slot() {
  local sl
  while :; do
    for sl in $SLOTS; do
      [ -d "$sl" ] && reclaim_slot "$sl"
      if mkdir "$sl" 2>/dev/null; then
        MYSLOT="$sl"
        echo "verify.sh pid ${BASHPID:-$$} $SLOT_TABLE in ${ROOT:-$PWD}" > "$sl/owner"
        return
      fi
    done
    sleep 5
  done
}

drop_slot() { [ -n "$MYSLOT" ] && { rm -f "$MYSLOT/owner"; rmdir "$MYSLOT" 2>/dev/null; }; MYSLOT=""; }
