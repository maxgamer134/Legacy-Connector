# PR 643 review follow-up

Branch: `codex/pr643-copilot-fixes`, based on `d6aca8dcdf39e761b99716182e29254c9ea29827`.
PR source: `maxgamer134/Legacy-Connector`, `fix/loading-errors-bundle`.

Addressed the eight Copilot comments: repair logging at legacy handler and native registry callback boundaries regardless of containment; attribute merged mixin frames; contain synchronous assertion/stack overflow failures; await the actual preparation barrier on failure; retain the declared 1.18 minimum release in provenance and compare patch versions; back up pack selections separately instead of automatically enabling potentially broken packs. Backup success is logged only after the file is written.

Focused validation on JDK 21: 47 tests passed across GuardedReloadListenersTest, LegacyCallersTest, LoadGuard1201Test, ModOwners1201Test, ReloadFailure1201Test, Mc1182JarsTest and LegacyJarInspectorForge1201Test. This includes jar inspection through provenance serialization and resource-pack backup contents.

Final `tools/dev/gate.sh`: `gate: ok` (compile 3 s, index 38 s, check 95 s).

`verify.sh smoke-small1710 smoke-small1122 smoke-small1201` reported SKIP for all three because the required mod jars are absent. No translation cache directories existed in this worktree to clear. Real server and client behavior is untested. In particular, verify the registry mixin dispatch and the client reload failure hook in game before claiming a client fix. For the latter, select a malformed resource pack, trigger reload failure, confirm the selection is backed up under `.legacyconnector/resource-packs-before-reload-failure.json` and stays disabled on restart.

Do not merge this PR as part of this task. If source-fork push is denied, retain the local commit and give its SHA to the maintainer.