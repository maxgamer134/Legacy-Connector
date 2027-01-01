// The levels a 1.12.2 mod's enchantments add to vanilla ones through hooks on EnchantmentHelper's getters (#717): run-subtest/mods/1.12.2 needs
// So Many Enchantments 1.0.10 and FermiumBooter 1.7.1.   LIBS=lib tools/dev/run-server-script.sh mod-enchantment-levels-1122 200 100 --fresh
// Each value is compared with the same measurement without the mod's enchantment (the control).
var EH = T("net.minecraft.world.item.enchantment.EnchantmentHelper"), SLOT = T("net.minecraft.world.entity.EquipmentSlot"), HAND = T("net.minecraft.world.InteractionHand").MAIN_HAND;
function ench(id) {
  var reg = server.registryAccess().registryOrThrow(T("net.minecraft.core.registries.Registries").ENCHANTMENT);
  return reg.getHolder(T("net.minecraft.resources.ResourceLocation").parse(id)).orElseThrow();
}
function stack(item, id, level) { var s = byName("minecraft:" + item); if (id) s.enchant(ench("somanyenchantments:" + id), level); return s; }
function mob(type, x) {
  var level = server.overworld(), m = T("net.minecraft.world.entity.EntityType")[type].create(level);
  m.setNoAi(true); m.setNoGravity(true); m.setPos(x, 100, 0.5); level.addFreshEntity(m); return m;
}
function more(name, plain, got) { return "control " + plain + ", " + name + " " + got + (got > plain ? "" : " WRONG") + "\n" + (got > plain ? name + " more than control OK" : ""); }
var out = null;
if (tick == 1) server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "forceload add 0 0 31 31");
if (tick == 20) { sp = realPlayer("Tester"); sp.setGameMode(T("net.minecraft.world.level.GameType").SURVIVAL); sp.setPos(2.5, 100, 0.5); sp.setNoGravity(true); out = "player"; }
if (tick >= 20 && tick < 140) { sp.doTick(); sp.setPos(2.5, 100, 0.5); }
if (tick == 140) {
  var level = server.overworld();
  out = P("looting", function () {
    var sword = stack("diamond_sword"); sword.enchant(ench("minecraft:looting"), 3); sp.setItemInHand(HAND, sword);
    var control = EH.getEnchantmentLevel(ench("minecraft:looting"), sp);
    sp.setItemInHand(HAND, stack("diamond_sword"));  var none = EH.getEnchantmentLevel(ench("minecraft:looting"), sp);
    sp.setItemInHand(HAND, stack("diamond_sword", "advancedlooting", 3));
    return "control Looting III " + control + (control == 3 ? " OK" : " WRONG") + "\n" + more("Advanced Looting III", none, EH.getEnchantmentLevel(ench("minecraft:looting"), sp));
  });
  out += P("knockback", function () {
    var push = [];
    for each (var id in [null, "advancedknockback"]) {
      var m = mob("COW", 4.5); m.setHealth(10); sp.setItemInHand(HAND, stack("stick", id, 2)); sp.attack(m); push.push(Math.round(m.getDeltaMovement().horizontalDistance() * 100) / 100); m.discard();
    }
    return more("Advanced Knockback II", push[0], push[1]);
  });
  out += P("efficiency", function () {
    var speed = [], stone = T("net.minecraft.world.level.block.Blocks").STONE.defaultBlockState();
    for each (var id in [null, "advancedefficiency"]) { sp.setItemInHand(HAND, stack("diamond_pickaxe", id, 5)); speed.push(sp.getDigSpeed(stone, bp(2, 99, 0))); }
    return more("Advanced Efficiency V", speed[0], speed[1]);
  });
  out += P("fishing", function () {
    var rod = stack("fishing_rod");
    return more("Advanced Lure III", EH.getFishingTimeReduction(level, rod, sp), EH.getFishingTimeReduction(level, stack("fishing_rod", "advancedlure", 3), sp)) + "\n"
        + more("Advanced Luck of the Sea III", EH.getFishingLuckBonus(level, rod, sp), EH.getFishingLuckBonus(level, stack("fishing_rod", "advancedluckofthesea", 3), sp));
  });
  out += P("burning", function () {
    var ticks = [];
    for each (var id in [null, "advancedfireprotection"]) { var m = mob("ZOMBIE", 6.5); m.setItemSlot(SLOT.CHEST, stack("iron_chestplate", id, 4)); m.igniteForTicks(200); ticks.push(m.getRemainingFireTicks()); m.discard(); }
    return "control " + ticks[0] + ", Advanced Fire Protection IV " + ticks[1] + (ticks[1] < ticks[0] ? "\nAdvanced Fire Protection IV burns shorter OK" : " WRONG");
  });
  out += P("cure", function () {
    var m = mob("ZOMBIE_VILLAGER", 8.5), box = m.getBoundingBox().inflate(0.5), V = T("net.minecraft.world.entity.npc.Villager").class;
    var F = T("legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityZombieVillager").class.getDeclaredMethod("finishConversion"); F.setAccessible(true);
    F.invoke(T("org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122").wrap(m));
    var found = level.getEntitiesOfClass(V, box).size();
    return m.isRemoved() && found == 1 ? "zombie villager cured OK" : "WRONG, removed " + m.isRemoved() + ", villagers " + found;
  });
}
if (tick == 160) out = "END levels";
out;
