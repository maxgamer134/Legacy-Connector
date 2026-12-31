LootJS.modifiers(function (event) {
  event.addBlockLootModifier('minecraft:sand').removeLoot('minecraft:sand').addLoot(LootEntry.of('minecraft:diamond').applyOreBonus('minecraft:fortune'));
});
