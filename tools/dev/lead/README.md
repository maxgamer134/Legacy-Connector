# Scripts of the lead

How they fit together: [`docs/agent-notes/HANDOFF.md`](../../../docs/agent-notes/HANDOFF.md), section 3. They need Bash 4 or newer, `gh` (logged in), Python 3 and a JDK 21 in `JAVA_HOME`. State and downloads go to the
gitignored `test-mods-lead/` of the main checkout.

| Script | Does |
|---|---|
| `routine-check.sh [--done]` | New issues, comments, pull requests, runs, fork and worker commits since the last look |
| `set-status.sh <state> <issue>...` | Sets the issues' status field |
| `worker-rules.md` | The rules every coding worker gets |
| `nightly-cp.sh` | Downloads the nightly and makes the class path for `jc.sh`; again after big merges |
| `jc.sh` | Offline `javac` and JUnit for workers, without Gradle |
| `one-java.sh` | Lets one small Java process run at a time (used by `jc.sh`) |
| `ci-wait.sh <run>...` | Waits for GitHub runs and prints their jobs |
| `gate-fail.sh <run>` | Names the failed unit tests of a Check |
| `job-log.sh <run> <job>...` | Saves job logs as text |
| `merge-pr-when-green.sh <pr> <sha>` | Merges that head of a pull request once every check passed |

`jc.sh` also needs one earlier Gradle build in the main checkout: `build/moddev/artifacts`, `build/moddev/serverSubTestLegacyClasspath.txt` (written by `./gradlew runServerSubTest`) and Gradle's own cache. For code that
uses the Fabric API put its jars in `test-mods-lead/ffapi/`. The scripts were used on Windows; on macOS they have not been run yet.
