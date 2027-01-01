#!/bin/bash
# Fast graphical smoke test on a desktop (no Docker): superflat world, no terrain tour, short render distance, a few blocks/items per mod.
#   tools/dev/quick-shots.sh [mods-dir]      mods-dir (default run-screenshots/mods) is the mod set; shots land in run-screenshots/shots
# Override with env: WIDTH/HEIGHT (window, default 640x360) BLOCKS (per mod, default 12) ITEMS (default 12) TOUR (default 0) RD (render distance, default 4) WORLD (preset, default minecraft:flat)
cd "$(dirname "$0")/../.." || exit 1
export JAVA_HOME="${JAVA_HOME:-C:/Program Files/Java/jdk-21}"
rm -rf run-screenshots/shots
# The pack's usual performance mods (Sodium, Iris, ImmediatelyFast, FerriteCore, ModernFix, C2ME...) are part of every test: several defects only
# show with them (Sodium's multithreaded meshing, C2ME's off-thread world generation). run-perfmods/ holds their jars (copied from a real pack, never
# committed); NOPERF=1 tests without them.
GAME_DIR="run-screenshots"
for a in ${EXTRA:-}; do case "$a" in -PshotDir=*) GAME_DIR="${a#-PshotDir=}";; esac; done
mkdir -p "$GAME_DIR/mods"
rm -f "$GAME_DIR"/mods/.perf-*.jar
# QUICK_PERF_DONE=1: the caller (tools/dev/verify/client.py) has put the performance mods in the mods folder itself
if [ -z "${QUICK_PERF_DONE:-}" ]; then for j in run-perfmods/*.jar; do rm -f "$GAME_DIR/mods/$(basename "$j")"; done; fi
if [ -z "${QUICK_PERF_DONE:-}" ] && [ -z "$NOPERF" ] && [ -d run-perfmods ]; then
  # jars whose mandatory dependency is absent (Iris Veil Compat without Veil crashes every client) are skipped with a printed line
  while IFS= read -r j; do [ -f "$j" ] && cp -f "$j" "$GAME_DIR/mods/$(basename "$j")"; done < <(python tools/dev/perfmods_filter.py run-perfmods "$GAME_DIR/mods" | tr -d '\r')
fi
# ModernFix's dynamic resources (models loaded when first needed) is on in every test with the perf mods: it cuts the model-loading part of the
# start, the longest part for a large pack. It is set in this test folder's config only; DYNRES=0 leaves the option as it is.
if [ -z "$NOPERF" ] && [ "${DYNRES:-1}" != "0" ] && ls "$GAME_DIR"/mods/modernfix-*.jar >/dev/null 2>&1; then
  mkdir -p "$GAME_DIR/config"
  mf="$GAME_DIR/config/modernfix-mixins.properties"
  if [ -f "$mf" ] && grep -q '^mixin.perf.dynamic_resources=' "$mf"; then
    sed -i 's/^mixin.perf.dynamic_resources=.*/mixin.perf.dynamic_resources=true/' "$mf"
  else
    echo 'mixin.perf.dynamic_resources=true' >> "$mf"
  fi
fi
if [ -n "${LEGACYCONNECTOR_SHARED_CACHE:-}" ]; then echo "shared translation cache: $LEGACYCONNECTOR_SHARED_CACHE"; fi
# LAUNCH_FILE=<java command written by writeScreenshotTestLaunch> (tools/dev/verify/client.py writes it once per run), LAUNCH_ENV=<its environment>:
# java starts directly in the game folder instead of a Gradle run per client (~35 s each). The captured -D properties stay; this run's scenario,
# world and -Pshot*/-PdebugIcons... properties of EXTRA come after them and win. Other -P properties of EXTRA need the Gradle start.
if [ -n "${LAUNCH_FILE:-}" ] && [ -s "$LAUNCH_FILE" ]; then
  case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) winhost=1 ;; *) winhost=0 ;; esac
  props=(-Dlegacyconnector.shotScenario="${SCENARIO:-full}" -Dlegacyconnector.shotWorldType="${WORLD:-minecraft:flat}")
  direct=1
  for a in ${EXTRA:-}; do
    case "$a" in
      -PshotDir=*) ;;
      -P*=*) n="${a#-P}"; n="${n%%=*}"
        case " keepIdPrefixes shotMods shotBlocksPerMod shotItemsPerMod shotTour shotSeed shotLoadWorld shotRenderDistance shotBlocks shotItems shotSkip shotPace shotSound shotEntities shotMetas shotCommands debugIcons debugAssets debugAsm renderOracle renderOracleDir " in
          *" $n "*) props+=("-Dlegacyconnector.$n=${a#*=}") ;;
          *) direct= ;;
        esac ;;
      *) direct= ;;
    esac
  done
  if [ -n "$direct" ]; then
    # the unattended settings runScreenshotTest's doFirst writes: no early window, no first-launch screen, silent, no pause without focus
    mkdir -p "$GAME_DIR/config" "$GAME_DIR/.lc-launch"
    toml="$GAME_DIR/config/fml.toml"; touch "$toml"
    if grep -q '^[[:space:]]*earlyWindowControl' "$toml"; then sed -i 's/^\([[:space:]]*earlyWindowControl[[:space:]]*=[[:space:]]*\).*/\1false/' "$toml"; else echo 'earlyWindowControl = false' >> "$toml"; fi
    opts="$GAME_DIR/options.txt"; touch "$opts"
    for kv in onboardAccessibility:false pauseOnLostFocus:false narrator:0 soundCategory_master:0.0; do
      k="${kv%%:*}"; sed -i "/^$k:/d" "$opts"; echo "$kv" >> "$opts"
    done
    # the program arguments' copy in the game folder: the command line then names the game folder, so kill-client.ps1 / kill_java.py stop this
    # client only, not another one running at the same time (VERIFY_CLIENT_JOBS)
    gd_abs="$(cd "$GAME_DIR" && pwd)"
    [ "$winhost" = 1 ] && gd_abs="$(cygpath -w "$gd_abs")"
    base=()   # no mapfile: macOS ships bash 3.2
    while IFS= read -r a || [ -n "$a" ]; do base+=("$a"); done < <(tr -d '\r' < "$LAUNCH_FILE")
    cmd=()
    for a in "${base[@]}"; do
      case "$a" in
        @*screenshotTestRunProgramArgs.txt)
          src="${a#@}"; [ "$winhost" = 1 ] && src="$(cygpath -u "$src")"
          cp -f "$src" "$GAME_DIR/.lc-launch/screenshotTestRunProgramArgs.txt"
          a="@$gd_abs/.lc-launch/screenshotTestRunProgramArgs.txt"; [ "$winhost" = 1 ] && a="@$gd_abs\.lc-launch\screenshotTestRunProgramArgs.txt" ;;
      esac
      [ "$a" = "-cp" ] && cmd+=("${props[@]}")
      cmd+=("$a")
    done
    [ "$winhost" = 1 ] && cmd[0]="$(cygpath -u "${cmd[0]}")"
    echo "starting java directly in $GAME_DIR (launch $LAUNCH_FILE)"
    cd "$GAME_DIR" || exit 1
    if [ -n "${LAUNCH_ENV:-}" ] && [ -f "$LAUNCH_ENV" ]; then while IFS= read -r kv; do [ -n "$kv" ] && export "$kv"; done < <(tr -d '\r' < "$LAUNCH_ENV"); fi
    export ALSOFT_DRIVERS=null   # no sound device at all, whatever the options say
    if [ -n "${LC_FAKE_DATE:-}" ]; then   # the calendar only: ticks, sleeps and timeouts stay real
      [ "${GITHUB_ACTIONS:-}" = true ] || { echo "LC_FAKE_DATE only on a throwaway runner"; exit 1; }
      off=$(( $(date -u -d "$LC_FAKE_DATE" +%s) - $(date +%s) ))
      # no faked game without the firewall's group (client-scenario.yml): mods ask real servers by themselves
      getent group lcoffline >/dev/null || { echo "no lcoffline group: the game could reach real servers"; exit 1; }
      # sg is setuid and drops LD_PRELOAD, so it is set again behind it
      { printf 'export LC_FAKE_OFFSET=%q LD_PRELOAD=%q\nexec' "$off" "$LC_FAKEDATE_LIB"; printf ' %q' "${cmd[@]}"; echo; } > "$gd_abs/.lc-launch/offline.sh"
      exec sg lcoffline -c "exec bash '$gd_abs/.lc-launch/offline.sh'"
    fi
    MSYS2_ARG_CONV_EXCL='*' exec "${cmd[@]}"
  fi
  echo "EXTRA has Gradle-only properties ($EXTRA): starting through Gradle"
fi  # passed to the game as -Dlegacyconnector.sharedCache by build.gradle
# Fabric mods: Sinytra Connector needs Minecraft without NeoForge's patches, which a development run has to make (build.gradle, vanillaClean)
clean=(); if ls "$GAME_DIR"/mods/fabric-*/*.jar >/dev/null 2>&1; then clean=(-PvanillaClean); fi
./gradlew runScreenshotTest -q "${clean[@]}" -PshotScenario="${SCENARIO:-full}" -PshotWorldType="${WORLD:-minecraft:flat}" -PshotTour="${TOUR:-0}" \
  -PshotRenderDistance="${RD:-4}" -PshotBlocksPerMod="${BLOCKS:-12}" -PshotItemsPerMod="${ITEMS:-12}" ${EXTRA:-} ${COMMANDS:+"-PshotCommands=$COMMANDS"} -PshotWidth="${WIDTH:-640}" -PshotHeight="${HEIGHT:-360}"
gradle_status=$?
echo "shots: $(ls run-screenshots/shots 2>/dev/null | wc -l) in run-screenshots/shots"
exit "$gradle_status"
