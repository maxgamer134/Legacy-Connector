# Agent notes

Working notes kept by the AI agent across sessions; refreshed on 2026-12-12 for a handoff to another computer. They are snapshots and may be out of date; `CLAUDE.md` and the code win. "User" means the maintainer.

**Start with [HANDOFF.md](HANDOFF.md).** Everything below is older background.

To give a new Claude Code session this memory: copy every file here except `README.md` and `worker-*.md` into the project's memory directory (`~/.claude/projects/<project path with dashes>/memory/`; `MEMORY.md` is its index).

## Memory files

- [Per-mod code policy](no-per-mod-code.md) — generic fixes first; mod-specific allowed (minimal, popular mods only) when no umbrella fix works
- [Project roadmap](project-roadmap.md) — order is in CLAUDE.md; Baubles→Curios style bridges; keep README/.gitignore updated
- [Dev testing](dev-testing.md) — testing traps CLAUDE.md does not cover
- [Release process](release-process.md) — nightly and stable channels, versioning
- [Shim completeness goal](shim-completeness-goal.md) — make as many legacy shims fully work as possible (no missing classes, no empty stubs); the probe measures it
- [Shim gaps from the probe](shim-gaps-from-probe.md) — ranked missing/stubbed shim classes for 1.7.10 and 1.12.2 (2026-11-03 snapshot) = the worklist
- [1.12.2 side-stripping gap](1122-side-stripping-gap.md) — solved: SideOnlyStripper handles the 1.12.2 annotation (kept for its history)
- [Unfinished 2026-12-13](unfinished-2026-12-13.md) — older: handoff to a new computer, merge state, each worker's stop point, Extras, what a fresh clone lacks
- [Unfinished 2026-12-18: 1.16.5](unfinished-2026-12-18-mc1165.md) — what is left of 1.16.5 hosting after three fix rounds: client, mixins, Forge client API, members, world generation, tooling
- [Unfinished 2026-12-12](unfinished-2026-12-12.md) — superseded by 2026-12-13 (night pause state)
- [Unfinished 2026-12-10](unfinished-2026-12-10.md) — older leftovers
- [Unfinished 2026-12-08](unfinished-2026-12-08.md) — older leftovers
- [Unfinished 2026-12-07](unfinished-2026-12-07.md) — older leftovers, Mac testing traps
- [Unfinished 2026-12-03](unfinished-2026-12-03.md) — older: issues the stopped workers did not finish, WIP commits, owed verification
- [Open work backlog](open-work-backlog.md) — older background backlog after 0.3.18 (shim worklists, resource gaps, process notes); read the 2026-12-03 leftovers first
- [1.7.10 missing shims](shim-gaps-1710-missing.md) — member-level worklist: legacy classes/members mods need that the shim lacks (ranked by mods)
- [1.7.10 stubbed shims](shim-gaps-1710-stubs.md) — members that are only empty stubs, to implement for real
- [1.12.2 missing shims](shim-gaps-1122-missing.md) — same, 1.12.2
- [1.12.2 stubbed shims](shim-gaps-1122-stubs.md) — same, 1.12.2
- [Stubs that really run](shim-stubs-reached.md) — the short list to work from: stubs mods called in kept test logs (2026-12-25), and how to rank new logs
- [Vanilla resource gaps](resource-gaps-vanilla.md) — vanilla textures/models 1.12/1.7 mods name that 1.21.1 lacks (rename tables / template models to add)
- [1.20.1 support plan](1201-support-plan.md) — in-place remap lane (not shim), PortKit/RetroMod data imported, next steps
- [Issue-worker agents](issue-worker-agents.md) — parallelize issues with the issue-worker subagent (opusplan), not general-purpose/opus/sonnet; needs session restart if missing
- [Merge before usage runs out](merge-before-usage-runs-out.md) — gate+merge worker commits continuously with tools/dev/merge-workers.sh; workers commit per fix
- [Continue-working routine](continue-working-routine.md) — "continue working" = check all new issues/comments first; downloading test mods from any site is pre-approved
- [Batch worker verification](batch-worker-verification.md) — agents gate/test once per ~10 fixes (2026-12-04); lead merges several batches per gate (repeated 2026-12-03)
- [Archive branches](archive-branches.md) — unmerged work saved to origin under archive/ (2026-12-08)
- [Public identity](public-identity.md) — go by KyleBeep everywhere public; Java packages stay
- [Write to master](write-to-master.md) — commit and push to master directly, no branches needed
- [Concurrent test servers](concurrent-test-servers.md) — up to three headless servers at once (three lock slots), client still one worker
- [Hand back hard-to-reproduce issues](hand-back-hard-to-reproduce.md) — skip costly reproduction: fix from code/log, comment, let the reporter retest
- [Worker run setup](worker-run-setup.md) — triage first, jar library, short queues, ~6 workers, two clients (2026-12-11)
- [Issue status field](issue-status-field.md) — keep Backlog/Todo/In progress/In review set on every issue; GraphQL setIssueStatus
- [Issue status labels](issue-status-labels.md) — raise the status: label when a fix lands (crash/fail/partial -> better), no reporter confirmation needed
- [Close stale retest issues](close-stale-retest-issues.md) — waiting >1 week on reporter: label, close, reopen-on-reply workflow
- [Unassigned open points 2026-12-11](unassigned-open-points-2026-12-11.md) — superseded by tools/dev/agent-tasks/issue-queue-2026-12-12.md (all open defects, queues A-L)
- [Extras repo](extras-repo.md) — KyleBeep/Legacy-Connector-Extras, optional addon for things too invasive for core; cloned next to the main checkout
- [1.20.1 scope: unported mods](1201-scope-unported.md) — 1.20.1 lane targets only mods without an official 1.21.1 build, ranked by popularity; library policy (side by side for code-only, Create/FD deferred)
- [Automated probe data](automated-probe-data.md) — how to export and contribute local corpus probe JSON for 1.11.2 and 1.16.5–1.20.1 (never commit `docs/data/probe.json` to `master`; import into `site-data` with `--source corpus`)

## Worker notes

One file per worker of a parallel run: what it did, what it verified, where it stopped.

- [worker-143-am2-enderboots](worker-143-am2-enderboots.md)
- [worker-a-2026-12-12](worker-a-2026-12-12.md)
- [worker-a1a-2026-12-12](worker-a1a-2026-12-12.md)
- [worker-a615-2026-12-12](worker-a615-2026-12-12.md)
- [worker-a74-2026-12-11](worker-a74-2026-12-11.md)
- [worker-a8b9-2026-12-12](worker-a8b9-2026-12-12.md)
- [worker-a902-2026-12-12](worker-a902-2026-12-12.md)
- [worker-ab8-2026-12-12](worker-ab8-2026-12-12.md)
- [worker-ac71-2026-12-12](worker-ac71-2026-12-12.md)
- [worker-ac9-2026-12-12](worker-ac9-2026-12-12.md)
- [worker-ae8-2026-12-11](worker-ae8-2026-12-11.md)
- [worker-af9-2026-12-11](worker-af9-2026-12-11.md)
- [worker-c-2026-12-12](worker-c-2026-12-12.md)
- [worker-coremod-gaps-2026-12-12](worker-coremod-gaps-2026-12-12.md)
- [worker-f2-2026-12-12](worker-f2-2026-12-12.md)
- [worker-g1-1201-2026-12-12](worker-g1-1201-2026-12-12.md)
- [worker-g10-1201-2026-12-12](worker-g10-1201-2026-12-12.md)
- [worker-g11-1201-2026-12-12](worker-g11-1201-2026-12-12.md)
- [worker-g12-1201-2026-12-12](worker-g12-1201-2026-12-12.md)
- [worker-g13-1201-2026-12-12](worker-g13-1201-2026-12-12.md)
- [worker-g2-1201-2026-12-12](worker-g2-1201-2026-12-12.md)
- [worker-g2-2026-12-12](worker-g2-2026-12-12.md)
- [worker-g3-1201-2026-12-12](worker-g3-1201-2026-12-12.md)
- [worker-g4-1201-2026-12-12](worker-g4-1201-2026-12-12.md)
- [worker-g5-1201-2026-12-12](worker-g5-1201-2026-12-12.md)
- [worker-g7-1201-2026-12-12](worker-g7-1201-2026-12-12.md)
- [worker-g8-1201-2026-12-12](worker-g8-1201-2026-12-12.md)
- [worker-g9-1201-2026-12-12](worker-g9-1201-2026-12-12.md)
- [worker-j-2026-12-12](worker-j-2026-12-12.md)
- [worker-k-2026-12-12](worker-k-2026-12-12.md)
- [worker-l-2026-12-12](worker-l-2026-12-12.md)
- [worker-l2-2026-12-12](worker-l2-2026-12-12.md)
- [worker-m-2026-12-12](worker-m-2026-12-12.md)
- [worker-n1-2026-12-12](worker-n1-2026-12-12.md)
- [worker-n2-2026-12-12](worker-n2-2026-12-12.md)
- [worker-n3-2026-12-12](worker-n3-2026-12-12.md)
- [worker-p1-portfix-generic-2026-12-12](worker-p1-portfix-generic-2026-12-12.md)
- [worker-playerswap-2026-12-12](worker-playerswap-2026-12-12.md)
- [worker-run-setup](worker-run-setup.md)
- [worker-shaders-2026-12-12](worker-shaders-2026-12-12.md)
- [worker-tc-pf-ac-2026-12-12](worker-tc-pf-ac-2026-12-12.md)
- [worker-nfails-2026-12-21n](worker-nfails-2026-12-21n.md)
- [worker-n1144b-2026-12-21n](worker-n1144b-2026-12-21n.md)
- [worker-nench-ghsuites-2026-12-23](worker-nench-ghsuites-2026-12-23.md)
- [worker-nench-ghsuites2-2026-12-23](worker-nench-ghsuites2-2026-12-23.md)
- [worker-nench-ghclient-2026-12-23](worker-nench-ghclient-2026-12-23.md)
- [worker-nench-newsc-2026-12-23](worker-nench-newsc-2026-12-23.md)
- [worker-vb-engine-2026-12-26](worker-vb-engine-2026-12-26.md)
