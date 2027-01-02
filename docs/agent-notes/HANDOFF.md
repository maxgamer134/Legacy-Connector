# Handoff to the next lead

For the person, and their AI session, who takes over leading Legacy Connector. Written 2027-01-01. **Start here.** The older `unfinished-*` notes are history.
Rules and commands live in [`CLAUDE.md`](../../CLAUDE.md) and [`AGENTS.md`](../../AGENTS.md); this page says how the work is run day to day, what was decided, and what is open now.

## 1. Before the first day (the owner does this)

- [ ] GitHub: **admin** on `KyleBeep/Legacy-Connector` (settings, secrets) and write on [`Legacy-Connector-Extras`](https://github.com/KyleBeep/Legacy-Connector-Extras). Write access alone is enough to code, merge and start workflows.
- [ ] Modrinth and CurseForge: member of both projects, with the right to upload versions and edit the description.
- [ ] Repository secrets: `MODRINTH_TOKEN`, `CURSEFORGE_TOKEN` (publishing) and `CLAUDE_CODE_OAUTH_TOKEN` (the Claude workflows) belong to the owner's accounts. The new lead puts in their own, see [Store tokens](#store-tokens-so-that-a-release-uploads-itself). Never commit one.
- [ ] Decide who may release. So far only the maintainer orders a stable release.
- [ ] Anything that exists only on the old machine is pushed (section 7).

### Store tokens, so that a release uploads itself

A stable release uploads its jar to CurseForge and Modrinth by itself: `release.yml` starts `publish.yml`, which uses the two secrets below. Nobody uploads files by hand. Nightlies never go to the stores.

**CurseForge**

1. The owner opens the project on [authors.curseforge.com](https://authors.curseforge.com), tab **Members**, **Add Member**, and picks a role that may upload files. The new lead accepts the invitation.
   (CurseForge does not document which role is enough. If uploads are refused, this is the first thing to check.)
2. The new lead signs in with **their own** account and makes a token at [authors.curseforge.com/#/settings/api-tokens](https://authors.curseforge.com/#/settings/api-tokens). Copy it at once into a password manager; whether the page shows it again is not documented.
   Use a token from this page: that is the one the upload service asks for. A key from another CurseForge site is not documented to work.
3. Put it into the repository (needs admin): GitHub, **Settings > Secrets and variables > Actions**, edit `CURSEFORGE_TOKEN`. Or `gh secret set CURSEFORGE_TOKEN -R KyleBeep/Legacy-Connector`, which asks for the value, so that it does not end up in the shell history.
4. Nothing else changes: the project number `1763521` is in `publish.yml`. (A project's number is in the address of its overview page.)
5. Check the token without uploading anything. The answer must be `200`:
   `read -rs T; curl -s -o /dev/null -w '%{http_code}\n' -H "X-Api-Token: $T" https://minecraft.curseforge.com/api/game/versions; unset T`
   This shows that the token is valid, not that the account may upload to this project. Only the next release shows that.

**Modrinth:** the same with `MODRINTH_TOKEN`. Be a member of the project, then make a personal access token in Modrinth's account settings with the rights to create versions and to **write projects** (the description is updated with it too).
Note its end date and renew it before.

**If a store fails during a release:** open the failed "Publish release" run, mend the token, then repeat only that store, or the other one gets the file twice:
`gh workflow run publish.yml -R KyleBeep/Legacy-Connector -f tag=v<version> -f only=curseforge`

**What stays by hand:** the CurseForge **description**. The documented upload service has no call for it. After every change of `description.md`, paste `.github/description/curseforge.md` into the project's description editor (Markdown mode). Modrinth's
description updates itself (`sync-description.yml`). Gallery pictures on both stores are by hand as well.

When the new tokens work, the previous owner deletes theirs on both sites.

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

## 6. Where things stand (2027-01-02, about 14:00 UTC; update this section)

Stable 0.6.5 (2027-01-01), built from master `8ac6d937b6`; 0.6.4 came out a few hours before it and had the fault with worlds of 0.6.3. maxgamer134 works daily through pull requests, mostly with Claude Code too; agree on who takes what on the issue itself.

**After 0.6.4:** reporters are asked to confirm the fixes of that day (#138 #233 #247 #308 #315 #328 #659 #732 #787 #788 #903). The maintainer does not want a client scene run only to confirm a fix: write one where
the cause is unknown without it, and let the reporter confirm the rest.
**Reika's mods:** the reported failure to start was probably a mix of V33 and V34 jars (maintainer, 2027-01-01); the mods themselves refuse that. Release V34a starts on a server and in a client (suites
`reika1710`, `chromaticraft1710` and the client scenarios of the same names with `-start`). No further work planned.
**SwiftBoot:** works beside the layer in three starts; replacing a translated jar that SwiftBoot holds open still needs a try on Windows.

**Rotation:** agents go through all open issues until none is left; their rules are in `.claude/lead-scripts/coding-only-0101.md` of the main checkout. Most issues wait for their reporters.

**0.6.5** holds rounds 8 to 17. **Known fault in 0.6.4 and 0.6.5:** a mod for 1.6.4 or older that reads a decimal number from its settings as a whole number stopped at the start. Repaired on master in round 19.

**On master since 0.6.5** (the next release would be 0.6.6; the maintainer has been asked and has not answered). The list in plain words is `.github/release-highlights.md`; rounds 18 to 106 are in; 107 and later are in test. In short:
- the settings fault above; the maintainer's own FTB Infinity pack (EnderCore's mod list, cursor, tooltips, AE2's meteors, village walls); RedPower floor and Assembler buttons (#312); Mending on Tinkers' tools (#935, closed);
- recipe pages of 1.13.2 to 1.18.2 mods in JEI, recipe results named by tag, The Midnight (#853, waiting for its reporter), render hooks of a mod that failed to set up are left out instead of ending the game;
- 1.20.2 to 1.20.6: data packs, networking; Fabric: all 17 sets pass, Trinkets keeps its items. Create for 1.19.2 is drawn in a client too (scene `fabric1192-armor`).

- rounds 43 to 58: Zenith (Fabric 1.20.1) loads again and no longer crashes when the player moves (nightlies up to 910 did not load it, 911 and 912 crashed); Concerto's options screen; Curios, The One Probe and JEI for
  1.13.2 to 1.16.5; old game rules (merged experience orbs, endless effects, explosions, the off hand, armour of 1.8.9 mods); more members for Forge 1.14.4 to 1.20.6 and Fabric 1.16.5 to 1.20.1; the gameplay gap recorder.
- rounds 59 to 70: owners of pets for 1.13.2 to 1.15.2 mods, fields of 1.0 to 1.3.2 mods that shared a letter with a game field (#937), sneak clicks with an item for 1.2.5 mods, Forge 1.13.2 to 1.16.5 probe failures,
  the scan at start that did not end with Cobblemon 1.19.2 (82 s now), and five Fabric mods the probe rated worse. The loader's unit tests have 1.5 GB since then (they ended in "Java heap space").
- rounds 74 to 84: #178 (one-off moving sounds of old mods were never started far from 0,0,0), #939 (mobs on the old AI walk at 0.1; seen right in a client), #787 (a craft's energy was taken for its name tag; it was
  despawned like an animal), #749 (the mod's button on the create-world screen), the real Forge lists (`real_forge_delta.py`, `tools/dev/real-forge/`), the driver and its client part.
- rounds 85 to 98: #938 (chunks made by a thread of the mod, doors, mobs that stood still because the speed of a path was lost: `PathNavigate.speed`), #941 (Lord of the Rings 1.7.10: the fog asked for the biome colour
  216 times a frame and the chunk's 256 biomes were read anew for each), #937 (numbered sheets `items1.png`), seven of nine points of #940, old item handlers without `getSlotLimit`, the comparison with the real Forge jars
  finished, older interface members for Forge and Fabric, and the driver's finds of all versions.
- rounds 99 to 106: #941 (swinging at the air, spawner items by kind, structures on a superflat world, animated ores), #942 (1.12.2 mixin files are applied only where the mod's own code asks for them; classes no installed
  jar holds are left out), #937 (pictures jar mods drew into empty places of the game's sheets), moving parts of Create for Fabric 1.19.2, 1.20.2 to 1.20.6 (jars without a stated version), calls of the layer that came back
  to themselves, saved data: one file that cannot be read no longer blocks the others, and one failing task no longer ends all saving for the session (`IOUtilitiesGuardMixin`; the gate found it by a race).
- `tools/dev/shim-members.txt.gz`: write it only from an index of Gradle's own build. One written from a hand-made compile failed the gate twice (52 static arrays that build alone had).

**Decision (maintainer, 2027-01-02):** a brewing stand filled by a machine of a mod from before 1.9 brews without blaze powder (`brewing.legacyMachines`); by hand, by vanilla hoppers and by newer mods it keeps the game's rule.

**Finding gaps without testing every function** (maintainer, 2027-01-02). Four tools, each with its own worklist:
- the gameplay gap recorder (`core/degraded/Gaps`, loader `GapHooks1201`, shim lanes `GapMarksShim`): what was done in the game against which methods of a mod ran; `logs/legacyconnector-gameplay.txt`, `/legacyconnector gaps`.
  All versions; a listener the mod never registered is still reported as a suspect (being changed);
- the automatic driver (`core/drive`, `-Dlegacyconnector.drive=true`, 21 suites `drive-*`, scene command `drive <mod> <minutes>`): uses every block, item, entity, menu and command of a mod. `python tools/dev/drive_report.py <artifacts>` sums
  up; workflow "Weekly driver". Its first full run (2027-01-02) found defects in nearly every version, worked on in `w0102s-drivefix-a` (1.13.2, 1.15.2), `-b` (1.7.10 to 1.12.2), `-c` (1.16.5 to 1.20.6), `-f` (Fabric);
- `tools/compat/real_forge_delta.py`: the real Forge jars of 1.7.10 and 1.12.2 against our API, lists in `tools/dev/real-forge/`;
- `docs/wiki/Behaviour-Changes.md` with `tools/dev/agent-tasks/behaviour-changes-open.tsv`: what the game changed from Beta 1.8 to 1.21.1 and what the layer does about it.

**In work** (agents' branches `w0101s-*` and `w0102s-*`, notes in their commit messages):
- #938 Chocolate Quest Repoured (1.12.2): only a generator seen placing ores gets the second pass for the deep layer (`OreWriters`); the dungeons were made twice. Round 109, scene `cqr1122-natural`;
- #941: the reach of weapons stays too long after a pike was held: `w0102s-i941reach`; #378 Animania Cats & Dogs: `w0102s-i378`; #848: maxgamer134 has a branch `fix-shipped-chests`;
- #542: a leaping old mob steps back less, because the client finds out itself whether it stands. Round 109, scene `invasion542-spider-leap`, before telling the reporter;
- #787: energy, vanishing and name tags are confirmed; for the jump every 3 to 4 seconds a box width that was put back twice is repaired. Round 109, scenes `seatpart1710-craft`, `jointblock1710-place`;
- ground searches of old generators that stopped at y 0: `BuildHeightRewriter`, rounds 107 and 110, `w0102s-belowzero2` for 1.16.5 and older;
- the driver in a real client: scene `drive-client-mc1122`, four more planned (`w0102s-driver8`); mods made for 1.20.2 to 1.20.6: `w0102s-120x9`; Fabric: `w0102s-fabric12`; 1.18.2 generators and mixins: `w0102s-bumble`;
- Techguns 1.12.2: the maintainer misses the gore effects; in the scenes `techguns1122-gore*` every kill that should show them does. Nothing to repair without a log of that game;
- large jars (Pixelmon 1.16.5) need more than 2 GB to translate, because all their files are held in memory;
- Fabric: chunk spawn rules for 1.16.5 and 1.18.2, armour textures, probe failures of 1.16.5 and 1.18.2;
- 1.20.2 to 1.20.6: stand-ins that differ in shape or are never fired; Forge 1.13.2 to 1.16.5 probe failures, second part.
- Known and not started: LoTAS 1.7.10 (copies the whole world launch), Replay Mod's image library (needs `lwjgl-tinyexr`, about 625 KB, in our jar), the baseline of the suite `mixed`.

A file that the loader writes into translated jars must be in `IGNORE` of `tools/dev/check_runtime_resources.py`; the gate finds it only at its end.

Before every release run the sets for old versions too (`old147a`, `old147b`, `old152a`, `old164a`, `fam*`): a short release check missed the settings fault twice.

**Website (maintainer, 2027-01-01):** the automated results show Modrinth downloads only: no local pack runs, no libraries with a native 1.21.1 build, no mods whose dependency was missing.
Missing dependencies are noted in `docs/data/probe-wanted.json` (on `site-data`) and pinned in `tools/compat/probe-deps.tsv`; a mod that needs another build of its library is probed again beside it (`probe-builds.tsv`).
The probe runs as three jobs one after the other, because one job does not fit into GitHub's six hours.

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
