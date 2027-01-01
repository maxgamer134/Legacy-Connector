#!/bin/bash
# Probes one Minecraft version on a CI runner and publishes its results: mods downloaded, translated and link-checked (probe.py), docs/data pushed to the
# branch site-data. Used by .github/workflows/probe.yml for the versions of its second job and for a run of chosen versions (input "versions").
#   probe_ci.sh <version>      "1.12.2", "1.20.1", "1.20.1 Fabric" ...
# Environment: LIMIT (mods of the large corpora, 700), PROBE_VERSION (layer version of the notes), GAP_HEAP.
# A version this checkout does not support, or one without mods, is a warning and no failure. Exit 1: the probe itself failed.
set -u
cd "$(dirname "$0")/../.."
MC="$1"
NAME="${MC// /-}"
JARS="${RUNNER_TEMP:-/tmp}/jars-$NAME"
LIMIT="${LIMIT:-700}"
SOURCE=modrinth
ROUNDS=1

skip() { echo "::warning::$MC skipped: $1"; exit 0; }

case "$MC" in
  *" Fabric")
    python3 -c 'import sys; sys.path.insert(0, "tools/compat"); import fabric_probe; sys.exit(not fabric_probe.lane(sys.argv[1]))' "$MC" \
      || skip "the loader has no lane for its Fabric mods yet" ;;
  *)
    grep -Eq "usage: probe.py .*[ |]${MC//./[.]}[]|]" tools/compat/probe.py || skip "probe.py does not know it" ;;
esac

case "$MC" in
  1.2.5|1.3.2|1.1|1.0)
    SOURCE=mcarchive
    [ "$MC" = "1.2.5" ] && ROUNDS=2
    ./gradlew -q :loader:genMappings125 || skip "the Ornithe mapping download or its SHA-256 check failed"
    python3 tools/compat/fetch_mcarchive_mods.py "$MC" "$JARS" --limit 120 ;;
  *" Fabric")
    python3 tools/compat/fetch_probe_mods.py "$MC" "$JARS" --limit 400 ;;
  1.13.2|1.14.4|1.15.2|1.16.5|1.17.1|1.18.2|1.19.2|1.20.1)
    python3 tools/compat/fetch_probe_mods.py "$MC" "$JARS" --limit 400 --content ;;
  1.20.[2-6])
    python3 tools/compat/fetch_probe_mods.py "$MC" "$JARS" --limit 200 --content --loader both ;;
  *)
    ROUNDS=2
    python3 tools/compat/fetch_probe_mods.py "$MC" "$JARS" --limit "$LIMIT" ;;
esac
[ -n "$(ls "$JARS" 2>/dev/null)" ] || skip "no jars"
if [ "$MC" = "b1.7.3" ] && [ "$(ls "$JARS" | wc -l)" -lt 20 ]; then skip "Modrinth has fewer than 20 jars, no representative sample"; fi

# the versions translated in place are checked against the game's jars, which probe.py looks for before it starts Gradle
./gradlew -q createMinecraftArtifacts compileJava || { echo "::warning::$MC: the build failed"; exit 1; }
python3 tools/compat/probe.py "$JARS" --mc "$MC" --version "${PROBE_VERSION:-}" --source "$SOURCE" --audit-worklist --resolve-deps "$ROUNDS" \
  || { echo "::warning::$MC probe failed"; exit 1; }
bash tools/compat/site_data.sh push "Automated compatibility results: $MC" || echo "::warning::$MC: the results could not be published"
rm -rf "$JARS"
