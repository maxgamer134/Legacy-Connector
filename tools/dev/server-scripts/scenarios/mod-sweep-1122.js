// A 1.12.2 weapon mod that does its own sweep: run-subtest/mods/1.12.2 needs Spartan Weaponry 1.6.1 (1.12.2).
//   LIBS=lib tools/dev/run-server-script.sh mod-sweep-1122 400 100 --fresh
// The greatsword's sweep deals all of the hit to the other mobs beside the target; a sprinting hit does not sweep (the control).
function mob(x, z) {
  var level = server.overworld(), m = T("net.minecraft.world.entity.EntityType").ZOMBIE.create(level), A = T("net.minecraft.world.entity.ai.attributes.Attributes");
  m.setNoAi(true); m.setNoGravity(true); m.setPos(x, 100, z);
  m.getAttribute(A.MAX_HEALTH).setBaseValue(100); m.getAttribute(A.ARMOR).setBaseValue(0); m.setHealth(100);
  level.addFreshEntity(m); return m;
}
function hit(name, sprint, enchantment) {
  return P(name, function () {
    var s = byName("spartanweaponry:greatsword_iron"), target = mob(4.0, 0.5), beside = mob(4.0, 1.4);
    if (enchantment) s.enchant(server.registryAccess().registryOrThrow(T("net.minecraft.core.registries.Registries").ENCHANTMENT)
      .getHolder(T("net.minecraft.resources.ResourceLocation").parse(enchantment)).orElseThrow(), 2);
    sp.setItemInHand(T("net.minecraft.world.InteractionHand").MAIN_HAND, s);
    sp.doTick(); sp.setPos(2.5, 100, 0.5); sp.walkDist = sp.walkDistO; sp.fallDistance = 0; sp.setOnGround(true); sp.setSprinting(sprint);
    setStrength(sp); sp.attack(target);
    var a = target.getMaxHealth() - target.getHealth(), b = beside.getMaxHealth() - beside.getHealth(), fire = target.getRemainingFireTicks() > 20;
    target.discard(); beside.discard();
    return "target " + a.toFixed(1) + (a > 5 ? " OK" : " WRONG") + ", beside " + b.toFixed(1) + ((b > 3) == !sprint ? " OK" : " WRONG")
      + (enchantment ? ", burning " + fire + (fire ? " OK" : " WRONG") : "");
  });
}
function setStrength(p) { // a full attack cooldown
  var f = T("net.minecraft.world.entity.LivingEntity").class.getDeclaredField("attackStrengthTicker"); f.setAccessible(true); f.setInt(p, 200);
}
var out = null;
if (tick == 1) server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "forceload add 0 0 31 31");
if (tick == 20) { sp = realPlayer("Tester"); sp.setGameMode(T("net.minecraft.world.level.GameType").SURVIVAL); sp.setPos(2.5, 100, 0.5); sp.setNoGravity(true); out = "player"; }
if (tick >= 20 && tick < 140) { sp.doTick(); sp.setPos(2.5, 100, 0.5); }
if (tick == 140) out = hit("standing", false, null);
if (tick == 150) out = hit("control sprinting", true, null);
if (tick == 160) out = hit("fire aspect", false, "minecraft:fire_aspect");
if (tick == 180) out = "END sweep";
out;
