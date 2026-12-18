# Open: two 1.19.2 mixin drops that can be carried (ATM8 pack lane)

**Status (2026-12-18): open, deferred behind the client scenarios.** Neither is a counted loss: both can be carried into 1.21.1.
Both are low value, so they wait.

## 1. A ModifyVariable on the potion tooltip's attribute list (`PotionUtils.addPotionTooltip`)

Seen with Quark's `PotionUtilsMixin`: `@ModifyVariable(method = "addPotionTooltip", at = @At(value = "INVOKE", target = "List.isEmpty()Z", ordinal = 1), ordinal = 2)`.
Its handler takes `(List<Pair<Attribute, AttributeModifier>>, ItemStack)`. It hands the list to the stack (the mod draws the attributes itself) and returns
an empty list. Today it is dropped: `PotionUtils` is the stand-in `LegacyPotionUtils`, which vanilla never calls.
Effect of the drop: vanilla's text lines show instead of the mod's icons. Nothing breaks.

1.21.1: `PotionContents.addPotionTooltip(Iterable<MobEffectInstance>, Consumer<Component>, float, float)`. It has no `ItemStack`, one `List` local
(`Pair<Holder<Attribute>, AttributeModifier>`) and one `isEmpty` call. The list goes to NeoForge's `AttributeUtil.addPotionTooltip`.

Plan:
- A tooltip-stack context: our mixin on `ItemStack.getTooltipLines` sets a ThreadLocal with the stack whose tooltip is being built
  (a helper the argument maps can name, `helper@N`).
- A put-back: our own work point at the `list.isEmpty()` call in `PotionContents.addPotionTooltip` converts the list to legacy pairs
  (`Holder<Attribute>` to the legacy `Attribute` view) and runs it through a stand-in method shaped like 1.20.1's (`ItemStack`, the list), where
  the mod's ModifyVariable is retargeted (C/S row, ordinals pinned). The result is converted back, and the work point puts it in place of the list.
- Check: Quark's "hide attributes" option on a potion tooltip, with vanilla lines gone and the mod's icons drawn.

## 2. A Redirect of `GameTestRegistry.getTestFunction` in `TestCommand.runTest`

Seen with Create's `TestCommandMixin.getCorrectTestFunction`. The handler takes `(String, ServerLevel, BlockPos, MultipleTestTracker)` and returns
`TestFunction`. It is dropped: `runTest` does not exist in 1.21.1. It only affects the developer `/test` command run from a structure block.

1.21.1: `TestCommand.createGameTestInfo(BlockPos, ServerLevel, RetryOptions)` calls `GameTestRegistry.findTestFunction(String)`, which returns
`Optional<TestFunction>`.

Plan:
- An S row: the Redirect's method moves to `createGameTestInfo`, and its call target moves to `findTestFunction(String)Optional`.
- A W row (CallShape1201): the handler's `TestFunction` result is wrapped with `Optional.ofNullable`.
- Reordered captures: `ServerLevel` and `BlockPos` come from parameters 1 and 0, and the `MultipleTestTracker` capture gets a null tracker (the handler
  does not use it). This needs capture mapping in InjectionRepair for Redirects, which the M rows' argmap already does for injects.
- Check: `/test run` from a structure block with a Create test name.
