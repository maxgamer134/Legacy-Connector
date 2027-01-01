# launch-pack.py

Starts a Prism instance's Minecraft client without Prism (offline account, pure Python stdlib), so an unattended run can use a real pack.

- `python tools/dev/launch-pack.py --dry-run` prints the full java command and lists missing classpath jars (exit code 1 if any).
- It reads the instance's `mmc-pack.json`, `instance.cfg` (JavaPath, JvmArgs, MaxMemAlloc) and the Prism `meta/` + `libraries/` + `assets/`
  (default `C:/Users/Kyleb/AppData/Roaming/PrismLauncher`, override with `PRISM_DIR`). The original instance is only read.
- The game runs in `--game-dir` (default `run-atm10`, a copy of the pack's minecraft dir). `--mods-extra <jar>` copies a jar into its `mods/`.
- `--control` starts a test world by itself (also `--world-type`, `--render-distance`) and answers the question about missing mods with yes, without a
  backup. Without it the pack starts normally. What runs in the world is the scenario:
  - `commands` works with every jar. It runs the list, takes the pictures (`shots/` in the game directory) and ends the game:
    `--control --extra-jvm "-Dlegacyconnector.shotScenario=commands '-Dlegacyconnector.shotCommands=time set noon;wait:40;shot:noon'"`.
    Entries are commands, `shot:<name>`, `wait:<ticks>`, `use`, `key:<n>`, `cam:front|back|first`. `-Dlegacyconnector.shotLoadWorld=<name>` keeps the world
    under that name and opens it again in the next start.
  - `control`, the default, waits for `ctl.sh` and `js.sh`. It needs the class `RemoteControl`, which `bundleJar` leaves out of every jar on purpose, so the
    script stops with a message instead of starting a game that never answers. For such a session use `SCENARIO=control tools/dev/quick-shots.sh`.
- Other options: `--width/--height`, `--mem MB`, `--java`, `--username`, `--extra-jvm "-Dfoo=1"`.
- The legacyconnector mod jar must be built first (`./gradlew bundleJar`); remove an older copy from `run-atm10/mods` before copying a new one.
