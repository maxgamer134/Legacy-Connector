import loottweaker.LootTweaker;

val gifts = LootTweaker.newTable("scripts:gifts");
gifts.addPool("gifts", 5, 5, 0, 0).addItemEntry(<minecraft:stick>, 1, "stick");
LootTweaker.getTable("minecraft:chests/igloo_chest").addPool("ours", 1, 1, 0, 0).addLootTableEntry("scripts:gifts", 1, "gifts");
