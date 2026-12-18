# 2026-12-15: client startup retest and generic ArmPose initialization fix

**Resolved (2026-12-18).** Checked in a hidden client with the 1.20.1 versions of Iron's Spellbooks, Player Animator, GeckoLib, Curios and Caelus
(the ATM9 jars; Iron's staffs build their arm pose in `initializeClient`). The client started and joined a world with no
"Cannot create new ArmPose with null transformer" line. A held staff reports the mod's pose (`IRONS_SPELLBOOKS_STAFF`). Applying it to the
player model ran the mod's own callback (right arm xRot -0.763, not the inert placeholder), and the front view shows the staff held up in that pose.
SecurityCraft also creates an ArmPose but was not part of this check.


- Branch: `fix/1201-registry-dispatch-context`. Existing uncommitted registry-priority fix is retained and included in the next snapshot.
- User tested `0.5.8-snapshot.20261215T151507Z`; startup still failed. Rotated debug log showed `Cannot create new ArmPose with null transformer!` during `ClientExtensionsManager.earlyInit`, reached through a translated item's `initializeClient`, `ClientCompat.createArmPose` and `EnumBind.declared`.
- Cause: `EnumExtensions1201` declared ArmPose extension constructor parameters as `[false, null]`. NeoForge rejects the callback before the original create call can bind it.
- Generic fix: generate NeoForge's method-reference parameters for ArmPose, supplied by client-only `ClientArmPoseParameters1201.parameter(int, Class)`. A non-null inert callback allows enum initialization; the existing binding path replaces it with the original mod callback. No mod-specific production code.
- Tests now initialize the FML-transformed ArmPose enum (rather than only inspecting fields), then replace and execute its callback. Loader JSON regression coverage added.
- JDK 21: targeted tests passed; final full `tools/dev/gate.sh` passed. One earlier full run had bootstrap-order contamination through `ServerLinkage1201Test` / `LegacyArmorMaterials`; unchanged rerun passed. Do not mistake that earlier result for a clean run.
- Named 1.20.1 server regressions were requested, but local fixture jars are absent; report their actual SKIP results. No client has run the new code yet. No push, release or issue comment authorized.
- Next: replace the prior snapshot in the user's instance with the newly built bundle and retest. Confirm registry initialization completes and ArmPose initializes without error; then check custom item poses in game. Build evidence is under `build/devtools/arm-pose-*` (gitignored).