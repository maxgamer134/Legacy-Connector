// What a 1.12.2 mod's enchantments do in a fight, beyond extra damage (#717): run-subtest/mods/1.12.2 needs So Many Enchantments 1.0.10 and FermiumBooter 1.7.1.
//   LIBS=lib tools/dev/run-server-script.sh mod-enchantment-callbacks-1122 500 100 --fresh
// Each line ends in OK or WRONG; the controls (no mod enchantment) have the values the game gives without the layer's calls.
function ench(id) {
  var reg = server.registryAccess().registryOrThrow(T("net.minecraft.core.registries.Registries").ENCHANTMENT);
  return reg.getHolder(T("net.minecraft.resources.ResourceLocation").parse(id)).orElseThrow();
}
function stack(item, id, level) { var s = byName("minecraft:" + item); if (id) s.enchant(ench("somanyenchantments:" + id), level); return s; }
var SLOT = T("net.minecraft.world.entity.EquipmentSlot"), ATTR = T("net.minecraft.world.entity.ai.attributes.Attributes");
function mob(type, x, z, armour) {
  var level = server.overworld(), m = T("net.minecraft.world.entity.EntityType")[type].create(level);
  m.setNoAi(true); m.setNoGravity(true); m.setPos(x, 100, z);
  m.getAttribute(ATTR.MAX_HEALTH).setBaseValue(100); m.getAttribute(ATTR.ARMOR).setBaseValue(armour); m.setHealth(100);
  level.addFreshEntity(m); return m;
}
function check(got, want) { return got + (Math.abs(got - want) < 0.05 ? " OK" : " WRONG, expected " + want); }
function lost(victim, attacker, amount) {
  victim.invulnerableTime = 0; victim.setHealth(victim.getMaxHealth()); victim.hurt(server.overworld().damageSources().mobAttack(attacker), amount);
  return Math.round((victim.getMaxHealth() - victim.getHealth()) * 100) / 100;
}
var out = null;
if (tick == 1) server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "forceload add 0 0 31 31");
if (tick == 20) { sp = realPlayer("Tester"); sp.setGameMode(T("net.minecraft.world.level.GameType").SURVIVAL); sp.setPos(2.5, 100, 0.5); sp.setNoGravity(true); out = "player"; }
if (tick >= 20 && tick < 140) { for (var i = 0; i < 1; i++) sp.doTick(); sp.setPos(2.5, 100, 0.5); }
if (tick == 140) {
  hitter = mob("ZOMBIE", 6.5, 0.5, 0);
  out = P("protection", function () {
    var m = mob("ZOMBIE", 8.5, 0.5, 0), plain, warded;
    m.setItemSlot(SLOT.CHEST, stack("leather_chestplate")); plain = lost(m, hitter, 10);
    m.setItemSlot(SLOT.CHEST, stack("leather_chestplate", "advancedprotection", 4)); warded = lost(m, hitter, 10); m.discard();
    return "control " + check(plain, 10) + ", Advanced Protection IV " + check(warded, 6.8);
  });
  out += P("after a hit", function () {
    var m = mob("SPIDER", 4.5, 0.5, 0), s = "", E = T("net.minecraft.world.effect.MobEffects").MOVEMENT_SLOWDOWN;
    for each (var id in [null, "supremebaneofarthropods"]) {
      sp.setItemInHand(T("net.minecraft.world.InteractionHand").MAIN_HAND, stack("diamond_sword", id, 5)); m.invulnerableTime = 0; sp.attack(m);
      s += (id == null ? "control slowed " : ", Supreme Bane of Arthropods slowed ") + m.hasEffect(E) + (m.hasEffect(E) == (id != null) ? " OK" : " WRONG");
    }
    m.discard(); return s;
  });
  out += P("piercing", function () {
    var m = mob("ZOMBIE", 8.5, 0.5, 20), s = ""; sp.getAttribute(ATTR.ARMOR).setBaseValue(20); sp.invulnerableTime = 0;
    for each (var level in [0, 4]) {
      hitter.setItemSlot(SLOT.MAINHAND, stack("stick", level ? "rune_piercingcapabilities" : null, level));
      s += (level ? ", Piercing Capabilities IV" : "control") + " mob " + check(lost(m, hitter, 10), level ? 10 : 4) + ", player " + check(lost(sp, hitter, 10), level ? 10 : 4);
    }
    m.discard(); hitter.setItemSlot(SLOT.MAINHAND, stack("stick")); return s;
  });
}
if (tick == 160) {
  out = P("resurrection", function () {
    var s = "", generic = server.overworld().damageSources().generic();
    for each (var id in [null, "rune_resurrection"]) {
      var m = mob("ZOMBIE", 8.5, 0.5, 0); m.setItemSlot(SLOT.OFFHAND, stack("shield", id, 1)); m.hurt(generic, 1000);
      s += (id == null ? "control mob alive " : ", Rune mob alive ") + m.isAlive() + (m.isAlive() == (id != null) ? " OK" : " WRONG"); m.discard();
    }
    sp.setHealth(20); sp.invulnerableTime = 0; sp.setItemInHand(T("net.minecraft.world.InteractionHand").OFF_HAND, stack("shield", "rune_resurrection", 1)); sp.hurt(generic, 1000);
    return s + ", player alive " + sp.isAlive() + " health " + check(sp.getHealth(), 10) + ", rune used up " + (sp.getOffhandItem().isEnchanted() ? "WRONG" : "OK");
  });
}
if (tick == 180) {
  out = P("magma walker", function () {
    var level = server.overworld(), B = T("net.minecraft.world.level.block.Blocks"), s = "";
    for each (var id in [null, "magmawalker"]) {
      for (var x = 10; x <= 18; x++) for (var z = 10; z <= 18; z++) level.setBlock(bp(x, 99, z), x == 14 && z == 14 ? B.STONE.defaultBlockState() : B.LAVA.defaultBlockState(), 18);
      sp.setItemSlot(SLOT.FEET, stack("diamond_boots", id, 2)); sp.setPos(2.5, 100, 0.5); sp.doTick(); sp.setPos(14.5, 100, 14.5); sp.setOnGround(true); sp.doTick();
      var changed = 0; for (var x = 10; x <= 18; x++) for (var z = 10; z <= 18; z++) if (!level.getBlockState(bp(x, 99, z)).is(B.LAVA)) changed++;
      s += (id == null ? "control " : ", Magma Walker II ") + (changed - 1) + " lava blocks covered " + ((changed > 1) == (id != null) ? "OK" : "WRONG");
    }
    return s;
  });
}
if (tick == 200) out = "END callbacks";
out;
