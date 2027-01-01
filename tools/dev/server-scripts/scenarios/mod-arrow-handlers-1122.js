// What a 1.12.2 mod's EntityJoinWorldEvent handler does to an arrow the modern bow shot (#717): run-subtest/mods/1.12.2 needs So Many Enchantments 1.0.10 and
// FermiumBooter 1.7.1. The handler reads EntityArrow.shootingEntity and its bow, then sets damage, critical, fire and knockback.
//   LIBS=lib tools/dev/run-server-script.sh mod-arrow-handlers-1122 200 100 --fresh
// Each line ends in OK or WRONG; the control is a bow without the mod's enchantments.
var out = null;
if (tick == 20) { sp = realPlayer("Tester"); sp.setGameMode(T("net.minecraft.world.level.GameType").SURVIVAL); sp.setPos(2.5, 100, 0.5); sp.setNoGravity(true); out = "player"; }
if (tick == 60) {
  out = "";
  var level = server.overworld(), reg = server.registryAccess().registryOrThrow(T("net.minecraft.core.registries.Registries").ENCHANTMENT);
  function shoot(id, n) {
    var bow = byName("minecraft:bow");
    if (id) bow.enchant(reg.getHolder(T("net.minecraft.resources.ResourceLocation").parse("somanyenchantments:" + id)).orElseThrow(), n);
    sp.setItemInHand(T("net.minecraft.world.InteractionHand").MAIN_HAND, bow);
    var a = new (T("net.minecraft.world.entity.projectile.Arrow"))(level, sp, byName("minecraft:arrow"), bow);
    level.addFreshEntity(a);
    var r = [a.getBaseDamage(), a.isCritArrow() ? 1 : 0, a.getRemainingFireTicks(), a.getPersistentData().getInt("legacyconnector:knockback")];
    a.discard(); return r;
  }
  function line(name, got, want) { return name + " " + got.join(" ") + (got.join(" ") == want ? " OK" : " WRONG, expected " + want) + "\n"; }
  out += P("arrows", function () {
    return line("control", shoot(null, 0).map(function (v, i) { return i == 2 ? Math.max(v, 0) : v; }), "2 0 0 0")
      + line("Advanced Power V", shoot("advancedpower", 5).map(function (v, i) { return i == 2 ? Math.max(v, 0) : v; }), "7 1 0 0")
      + line("Advanced Flame", shoot("advancedflame", 1), "2 0 4000 0")
      + line("Supreme Flame", shoot("supremeflame", 1), "2 0 8000 0")
      + line("Advanced Punch II", shoot("advancedpunch", 2).map(function (v, i) { return i == 2 ? Math.max(v, 0) : v; }), "2 0 0 5");
  });
}
if (tick == 80) out = "END arrows";
out;
