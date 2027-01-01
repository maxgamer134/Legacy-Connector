# Handoff to the next lead

For the person, and their AI session, who takes over leading Legacy Connector. Written 2027-01-01. **Start here.** The older `unfinished-*` notes are history.
Rules and commands live in [`CLAUDE.md`](../../CLAUDE.md) and [`AGENTS.md`](../../AGENTS.md); this page says how the work is run day to day, what was decided, and what is open now.

## 1. Before the first day (the owner does this)

- [ ] GitHub: **admin** on `KyleBeep/Legacy-Connector` (settings, secrets) and write on [`Legacy-Connector-Extras`](https://github.com/KyleBeep/Legacy-Connector-Extras). Write access alone is enough to code, merge and start workflows.
- [ ] Modrinth and CurseForge: member of both projects, with the right to upload versions and edit the description.
- [ ] Repository secrets: `MODRINTH_TOKEN`, `CURSEFORGE_TOKEN` (publishing) and `CLAUDE_CODE_OAUTH_TOKEN` (the Claude workflows) belong to the owner's accounts. The new lead puts in their own. Never commit one.
- [ ] Decide who may release. So far only the maintainer orders a stable release.
- [ ] Anything that exists only on the old machine is pushed (section 7).

## 2. Set up a machine (about an hour)

1. JDK 21, Python 3, Git (Bash 4 or newer), `gh auth login`. Export `JAVA_HOME` to the JDK 21.
2. `git clone https://github.com/KyleBeep/Legacy-Connector`, and the Extras repository next to it.
   `git remote add maxfork https://github.com/maxgamer134/Legacy-Connector.git` (the most active contributor's fork).
3. `bash tools/dev/gate.sh`. The last line must be `gate: ok`. This also fills `build/moddev` and Gradle's cache, which the offline compiler needs. Then run `./gradlew runServerSubTest` once: it writes
   `build/moddev/serverSubTestLegacyClasspath.txt`.
4. `bash tools/dev/lead/nightly-cp.sh`: the class path for the workers' offline compiler.
5. Claude Code only: copy `tools/dev/agent-tasks/issue-worker.md` to `.claude/agents/issue-worker.md` without its first note (the file must begin with `---`), then **restart** Claude Code. Agent files load only at start.
6. Claude Code's memory is private to a machine and does not come with the clone. What matters from it is on this page and in `CLAUDE.md`. The dated notes in this folder can be looked up when needed.
7. Test mods are never in the repository. Workers download what an issue needs into `test-mods-issues/<issue>/`.

Machine limits that were learned the hard way: on a 16 GB Windows laptop, several Gradle daemons plus game servers caused blue screens. That is why workers only code, and compiling, servers and clients run on GitHub.
On a laptop start `tools/dev/keep-awake.ps1` for long runs. On Windows use `python`, not `python3`.

## 3. How a working day runs

One lead session and up to about six workers. The lead triages, merges, tests and answers; the workers only write code.

1. **Look.** `bash tools/dev/lead/routine-check.sh` lists new issues, comments, pull requests, runs, the fork and unmerged worker commits. On the first use write a start time into `test-mods-lead/last-issue-check.txt`.
   Repeat it every 15 minutes (in Claude Code: a session cron). When everything shown was handled: `routine-check.sh --done`.
2. **Triage.** Regressions and fresh retests first. Skip what only waits for a reporter, and what maxgamer134 is already fixing (their comments and `git log --remotes=maxfork --grep='#<n>\b' -P`).
3. **Assign.** Two to four related issues per worker (same version or subsystem). In Claude Code: agent type `issue-worker`, `isolation: worktree`, **no model override** (its file says `opusplan`, which the maintainer asked for).
   The prompt names the absolute path of [`tools/dev/lead/worker-rules.md`](../../tools/dev/lead/worker-rules.md), a branch `w<MMDD>-<topic>`, and per issue what is known. Set the issues to In progress: `set-status.sh progress <n>...`.
4. **Collect.** When a worker reports, or has commits worth shipping, merge the branches in a side worktree made from `origin/master`. Read the diff. Push it as a test branch and test it on GitHub:
   - `gh workflow run check.yml --ref <branch>`: the gate, all unit tests, the packaged jar, a server start (about 35 minutes). **Always.**
   - `gh workflow run suites.yml --ref <branch> -f suites="<names>"`: server regression suites of the versions touched.
   - `gh workflow run client-scenario.yml --ref <branch> -f scenarios="<names>"`: a real client with screenshots. Open the pictures; green alone does not prove a visual fix.
   - Wait with `ci-wait.sh <run id>...` in the background. Red: `gate-fail.sh <run id>` names the failed tests, `job-log.sh <run id> "<job>"` saves a log.
5. **Ship.** Push exactly the tested commit to master. Every push builds the nightly that players use. Never force-push. Several workers' branches can share one round of tests.
6. **Answer.** After the push, comment on every issue the commits touch, then `set-status.sh review <n>` and the labels (section 4).
7. **Write down.** Keep section 6 of this page current: what is running, what is merged, what is owed. Usage limits cut sessions off without warning.

**Pull requests:** `merge-pr-when-green.sh <pr> <full head sha>` merges that head once all checks pass. With conflicts: merge the PR's head and master in a side worktree, run the Check on the result, push it to master; GitHub then marks
the PR as merged. Read the diff first: a green check is not a review.

**Gate alone or more?** The Check is enough for ordinary fixes; some breakage in nightlies is accepted. Suites and client scenarios are for regressions, things that broke twice, game-breaking defects, and before a stable release
(`tools/dev/release-preflight.sh`).

## 4. Issues and public texts

- Every comment of a reporter gets an answer in plain words: the cause, what changed, what was tested and how (server, client, or not at all), which build to try. Comments an AI wrote end with `_(Written by Claude Code)_`.
- **Status field** (`tools/dev/lead/set-status.sh`): progress = a worker has it, review = a fix or answer is posted, todo = workable and free, backlog = large or undecided. Set it in the same step as the comment.
- **Labels:** raise `status: ...` when the fix is on master, as far as our own test covers it (crash fixed: at least `loads`). Add `awaiting retest`. The compatibility site reads these labels.
- **Closing:** when the reporter confirms it, or every reported point was seen fixed in a client. After a week without an answer, close with `closed: awaiting retest` only if nothing we could fix is left; a comment of the
  reporter reopens it (`reopen-on-reply.yml`). Never write "fixes #n" in a commit.
- **Hard to reproduce:** fix from the code and the log, say so, and let the reporter retest.
- **README, store pages, release notes** say what works. What was not tested in a client belongs in commits, issue replies and reports. Never claim a test that did not happen.
- Changing `README.md` means changing `.github/description/description.md` too, rendering both store pages (`tools/release/render_description.py`) and pasting `curseforge.md` into CurseForge by hand.
- Something big landed: a bullet in `.github/release-highlights.md`. Empty the list after a stable release.

## 5. Decisions that still hold

| Topic | Decision (maintainer) |
|---|---|
| Fixes | Generic first; code for one mod only under `compat/`, for popular mods, when nothing general works. Every fix is checked against all supported versions |
| Branches | Writing to master directly is allowed; branch protection is off. History is never rewritten |
| Version number | The next PATCH. The middle number goes up only when the maintainer says so (2026-12-25) |
| 1.7.2 | Part of 1.7.10 in README, store pages and site; named only in the wiki |
| World generation of old biomes | `worldgen.oldBiomeGround` = `new`: only worlds created from now on |
| 1.20.1 mods | Those without an official 1.21.1 build come first |
| Mixed versions of a mod family (an old add-on on the native 1.21.1 main mod) | Not supported unless there is a bridge (#898) |
| Fabric mods | Translated, then handed to Sinytra Connector, which the player installs; 1.20.1 first |
| Changes of balance or of other mods' content | In Legacy-Connector-Extras, on the addon API, not in the main mod |
| Optional libraries | TerraBlender stays optional; NEI is never loaded beside JEI |
| Test mods | May be downloaded from any source; never committed or passed on |
| Names | The maintainer is KyleBeep everywhere public |

Roadmap and order of versions: `CLAUDE.md`, "Roadmap and rules". Diagnostics plan: reference dumps from the real Forge, compared with the layer's (`docs/wiki/Diagnostics.md`).

## 6. Where things stand (2027-01-01, evening; update this section)

Stable 0.6.3 (2026-12-25). Master `ac08b41592` holds pull requests #927 and #930; its nightly is built. maxgamer134 works daily through pull requests, mostly with Claude Code too; agree on who takes
what on the issue itself.

**Round 2, on test branch `lead-round2`, not on master yet:** #929 #928 #749 #890 #737 #848 #849 #841 #898 #817 #888 #839 #555. Its first tests found three faults (an add-on's setup beside Tinkers'
Classic, a crash with two PlayerAnimator versions, a forbidden reflection call); all three are repaired and being tested again. When green: push the tested commit to master, then answer the issues.
**Reika's mods:** the reported failure to start was probably a mix of V33 and V34 jars (maintainer, 2027-01-01); the mods themselves refuse that. Release V34a starts on a server and in a client (suites
`reika1710`, `chromaticraft1710` and the client scenarios of the same names with `-start`). No further work planned.

**Rotation:** agents go through all open issues until none is left; their rules are in `.claude/lead-scripts/rotation-0101.md` of the main checkout. The first pass over the queues is done: most issues wait for
their reporters. The open points left need a running game, so the agents now write client scenarios that print numbers, and the lead runs them on GitHub.

| Branch | Work |
|---|---|
| `w0101-120x` | Support for 1.20.2 to 1.20.6 (asked for by the maintainer): measuring, estimate page, then the nearest version first |
| `w0101c-1122a` | #732 shaking projectiles; jars for the scenarios of #470 and #705 |
| `w0101c-1122b` | #138 RedstoneControl, #233 IC2 Classic boats and dynamite, #252 caving rope light |
| `w0101c-1710a` | #542 Invasion Mod, #308 Mystcraft looking down, #787 JointBlock outline, #403 screen effects |
| `w0101c-old` | #103 Legends, #143 Ars Magica 2 |
| `w0101d-playeranim` | PlayerAnimator copies in the 1.18.2 and 1.19.2 lanes, 0.4.0 alone (#659) |

**With maxgamer134 (do not assign):** #132, #151, #311, #397, #666, #790, #838, #847, #889, and RFC 3 about saved data (#744).
**Still unexplained:** #919, GregTech 4 ends at the start without a crash report. Pull request 922 repaired other faults of the mod; the reported crash did not happen in six starts.

**Branches on GitHub** were cleaned up on 2027-01-01 (the maintainer wants the list short): only `master`, `site-data`, `issue-media` (pictures used in issues) and the current test branches stay. Delete a test
branch when its work is on master. Old branches with commits that master lacks are kept out of the list under `refs/archive/<name>`: `git ls-remote origin 'refs/archive/*'` shows them,
`git fetch origin refs/archive/<name>` gets one.

## 7. Work that exists only on the old machine

About 60 local branches are on no remote. Most are snapshots of stopped workers, measuring branches and merged work under other hashes. Checked by name only, not by content. Worth a look before they are dropped:
`vb-316` (texture coordinates, #316), `next-sub-d` and `next-sub-d-fluid` (1.13.2 loot and fluids), `gen-118` (1.18.1 tags), `xf-yttr`, `wip-waila-117-118` (Waila plugins in Jade),
`xclient-alpha-wip`, `wip/fabric19-1225`, `wip/fabric1165-1225`, `wip/ncont3-1225`, `wip/nslow4-1225`, and `api-0.4` in the Extras clone. Older rescued branches: see [the list](archive-branches.md) and `refs/archive/` in section 6.
Compare with master before merging any of them: much of it landed in another form.

## 8. Where to look

| Question | Place |
|---|---|
| Where is X in the code | `tools/dev/agent-tasks/BRIEF.md` |
| How a version, bridge or system works | `docs/wiki/` (start at `Home.md`); status and limits per version in `Legacy-<version>.md` |
| Build, test and release details | `docs/wiki/Development.md` |
| Lead scripts | `tools/dev/lead/` ([README](../../tools/dev/lead/README.md)) |
| Ranked gaps to work on without an issue | `shim-gaps-*.md`, `shim-stubs-reached.md` here; task lists #744 and #751 |
| Why something was done | `git log --grep`, then the issue |
