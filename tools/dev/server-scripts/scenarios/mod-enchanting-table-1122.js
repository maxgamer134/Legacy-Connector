// The game's enchanting table with a 1.12.2 mod's own container (#717): run-subtest/mods/1.12.2 needs So Many Enchantments 1.0.10 and FermiumBooter 1.7.1.
//   LIBS=lib tools/dev/run-server-script.sh mod-enchanting-table-1122 200 100 --fresh
// Opens a placed table as a player, puts a Sharpness II sword and prismarine shards in and presses the first button. Without the mod the table has 38 slots.
var out = null;
if (tick == 1) server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "forceload add 0 0 15 15");
if (tick == 20) {
  var B = T("net.minecraft.world.level.block.Blocks"), level = server.overworld();
  for (var x = 6; x <= 10; x++) for (var z = 6; z <= 10; z++) for (var y = 100; y <= 101; y++) {
    var ring = x == 6 || x == 10 || z == 6 || z == 10;
    level.setBlock(bp(x, y, z), (ring ? B.BOOKSHELF : x == 8 && z == 8 && y == 100 ? B.ENCHANTING_TABLE : B.AIR).defaultBlockState(), 3);
  }
  sp = realPlayer("Tester"); sp.setGameMode(T("net.minecraft.world.level.GameType").SURVIVAL); sp.setPos(8.5, 101, 8.5); sp.setNoGravity(true); sp.giveExperienceLevels(100);
}
if (tick == 30) {
  out = P("table", function () {
    var level = server.overworld(), pos = bp(8, 100, 8), key = T("net.minecraft.world.item.enchantment.Enchantments").SHARPNESS;
    var sharp = server.registryAccess().registryOrThrow(T("net.minecraft.core.registries.Registries").ENCHANTMENT).getHolderOrThrow(key);
    sp.openMenu(level.getBlockState(pos).getMenuProvider(level, pos));
    var menu = sp.containerMenu, s = menu.getClass().getSimpleName() + " slots " + menu.slots.size() + (menu.slots.size() == 41 ? " OK" : " WRONG");
    var sword = byName("minecraft:iron_sword"), shards = byName("minecraft:prismarine_shard"); sword.enchant(sharp, 2); shards.setCount(16);
    s += ", takes shards " + (menu.getSlot(1).mayPlace(shards) ? "OK" : "WRONG");
    menu.getSlot(1).set(shards); menu.getSlot(0).set(sword); menu.broadcastChanges();
    s += ", token shown " + (menu.getSlot(38).getItem().getItem() == shards.getItem() ? "OK" : "WRONG");
    var pressed = menu.clickMenuButton(sp, 0), got = menu.getSlot(0).getItem().getEnchantments().getLevel(sharp);
    s += ", pressed " + pressed + ", Sharpness " + got + (got == 3 ? " OK" : " WRONG") + ", shards left " + menu.getSlot(1).getItem().getCount();
    sp.closeContainer();
    return s + ", sword handed back " + (sp.getInventory().contains(byName("minecraft:iron_sword")) || sp.getInventory().countItem(sword.getItem()) == 1 ? "OK" : "WRONG");
  });
}
if (tick == 50) out = "END table";
out;
