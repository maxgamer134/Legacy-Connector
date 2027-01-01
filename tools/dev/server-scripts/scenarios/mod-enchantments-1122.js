// Mod enchantments on a 1.12.2 server (#717): run-subtest/mods/1.12.2 needs So Many Enchantments 1.0.10 and FermiumBooter 1.7.1.
//   LIBS=lib tools/dev/run-server-script.sh mod-enchantments-1122 700 100 --fresh
// Prints the order of Mixin's extensions, which of 15 items each enchantment takes against real Forge 1.12.2 (table of issue #717), the damage of
// melee hits, and an arrow shot by a player and by a skeleton (loads the legacy arrow class with the mod's hooks).
var NATIVE = {
  "diamond_sword diamond_axe bow": "adept curseofinaccuracy extinguish",
  "diamond_sword diamond_axe": "advancedbaneofarthropods advancedsharpness advancedsmite bluntness butchering criticalstrike defusingedge inhumane lesserbaneofarthropods lessersharpness lessersmite luckmagnification mortalitas rune_piercingcapabilities spellbreaker subjectbiology subjectchemistry subjectenglish subjectgeography subjecthistory subjectmathematics subjectpe subjectphysics supremebaneofarthropods supremesharpness supremesmite",
  "diamond_helmet diamond_chestplate diamond_leggings diamond_boots": "advancedblastprotection advancedfireprotection advancedprojectileprotection advancedprotection advancedthorns breachedplating burningthorns curseofvulnerability magicprotection physicalprotection supremeprotection",
  "diamond_axe diamond_pickaxe diamond_shovel": "advancedefficiency inefficient reinforcedsharpness smelter",
  "diamond_boots": "advancedfeatherfalling lightweight magmawalker swiftswimming",
  "diamond_sword": "advancedfireaspect advancedknockback advancedlooting ancientsealedcurses ancientswordmastery arcslash ashdestroyer atomicdeconstructor blessededge clearskiesfavor counterattack cryogenic cursededge darkshadows difficultysendowment disorientatingblade envenomed fieryedge flinging horsdecombat lesserfireaspect levitator lifesteal lunasblessing parry purgingblade rainsbestowment reviledblade rune_magicalblessing solsblessing supremefireaspect swifterslashes thunderstormsbestowment truestrike unpredictable unreasonable unsheathing viper wateraspect wintersgrace",
  "bow": "advancedflame advancedpower advancedpunch dragging lesserflame powerless pushing rune_arrowpiercing splitshot strafe supremeflame",
  "fishing_rod": "advancedluckofthesea advancedlure",
  "diamond_sword diamond_axe diamond_pickaxe diamond_shovel diamond_hoe bow fishing_rod shield diamond_helmet diamond_chestplate diamond_leggings diamond_boots elytra shears flint_and_steel": "advancedmending curseofdecay curseofholding curseofpossession pandorascurse rusted",
  "diamond_sword diamond_axe fishing_rod": "ascetic",
  "diamond_axe": "brutality culling desolator disarmament penetratingedge purification",
  "shield": "burningshield empowereddefence naturalblocking rune_resurrection",
  "diamond_helmet": "combatmedic",
  "diamond_leggings": "evasion",
  "diamond_sword diamond_helmet diamond_chestplate diamond_leggings diamond_boots": "heavyweight",
  "diamond_chestplate": "innerberserk meltdown strengthenedvitality",
  "diamond_sword diamond_axe diamond_pickaxe diamond_shovel": "instability",
  "diamond_hoe": "jaggedrake moisturized plowing",
  "diamond_sword diamond_axe diamond_pickaxe diamond_shovel diamond_hoe bow fishing_rod shield elytra shears flint_and_steel": "rune_revival",
  "": "upgradedpotentials"
};
var ITEMS = "diamond_sword diamond_axe diamond_pickaxe diamond_shovel diamond_hoe bow fishing_rod shield diamond_helmet diamond_chestplate diamond_leggings diamond_boots elytra shears flint_and_steel".split(" ");
var SWORDS = [["plain", null, 0], ["sharpness5", "minecraft:sharpness", 5], ["advanced5", "somanyenchantments:advancedsharpness", 5], ["supreme5", "somanyenchantments:supremesharpness", 5], ["advancedsmite5", "somanyenchantments:advancedsmite", 5]];
function ench(id) {
  var reg = server.registryAccess().registryOrThrow(T("net.minecraft.core.registries.Registries").ENCHANTMENT);
  return reg.getHolder(T("net.minecraft.resources.ResourceLocation").parse(id)).orElseThrow();
}
function mob(type, x) {
  var level = server.overworld();
  var m = T("net.minecraft.world.entity.EntityType")[type].create(level);
  m.setNoAi(true); m.setNoGravity(true); m.setPos(x, 100, 0.5);
  var A = T("net.minecraft.world.entity.ai.attributes.Attributes");
  m.getAttribute(A.MAX_HEALTH).setBaseValue(100); m.getAttribute(A.ARMOR).setBaseValue(0); m.setHealth(100);
  level.addFreshEntity(m);
  return m;
}
var out = null;
if (tick == 1) {
  server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "forceload add 0 0 15 15");
  out = P("extension order", function () {
    var ex = T("org.spongepowered.asm.mixin.MixinEnvironment").getCurrentEnvironment().getActiveTransformer().getExtensions();
    var s = ""; for each (var e in ex.getActiveExtensions()) s += "\n   " + e.getClass().getName(); return s;
  });
  var reg = server.registryAccess().registryOrThrow(T("net.minecraft.core.registries.Registries").ENCHANTMENT);
  out += P("rules", function () {
    var s = "", same = 0;
    for each (var h in reg.holders().toList()) {
      var id = h.key().location().toString(); if (id.indexOf("somany") != 0) continue;
      var a = [], t = [];
      for each (var i in ITEMS) { var st = byName("minecraft:" + i); if (st.supportsEnchantment(h)) a.push(i); if (st.isPrimaryItemFor(h)) t.push(i); }
      var want = null, name = id.split(":")[1];
      for (var k in NATIVE) if ((" " + NATIVE[k] + " ").indexOf(" " + name + " ") >= 0) want = k;
      if (want === a.join(" ")) same++; else s += "\nDIFF " + name + " takes [" + a.join(" ") + "] Forge [" + want + "] table [" + t.join(" ") + "]";
    }
    return same + " as on Forge" + s;
  });
}
if (tick == 20) {
  sp = realPlayer("Tester"); sp.setGameMode(T("net.minecraft.world.level.GameType").SURVIVAL); sp.setPos(2.5, 100, 0.5); sp.setNoGravity(true); out = "player";
}
if (tick >= 40 && tick < 40 + 10 * SWORDS.length * 2 && (tick - 40) % 10 == 0) {
  var n = (tick - 40) / 10, sw = SWORDS[n % SWORDS.length], type = n < SWORDS.length ? "IRON_GOLEM" : "ZOMBIE";
  out = P("hit " + sw[0] + " " + type, function () {
    var st = byName("minecraft:diamond_sword"); if (sw[1]) st.enchant(ench(sw[1]), sw[2]);
    sp.setItemInHand(T("net.minecraft.world.InteractionHand").MAIN_HAND, st);
    for (var i = 0; i < 30; i++) sp.doTick();
    sp.setPos(2.5, 100, 0.5); sp.setOnGround(true); sp.fallDistance = 0;
    var m = mob(type, 4.5); sp.attack(m); var d = 100 - m.getHealth(); m.discard(); return "damage " + d.toFixed(2);
  });
}
if (tick == 160) {
  out = P("bow shot", function () {
    target = mob("IRON_GOLEM", 10.5);
    var bow = byName("minecraft:bow"); bow.enchant(ench("somanyenchantments:advancedpower"), 3);
    sp.setItemInHand(T("net.minecraft.world.InteractionHand").MAIN_HAND, bow); sp.getInventory().add(byName("minecraft:arrow", 16));
    sp.setPos(2.5, 100, 0.5); sp.setYRot(-90); sp.setXRot(-3); sp.setYHeadRot(-90);
    bow.releaseUsing(server.overworld(), sp, 72000 - 30);
    var a = server.overworld().getEntities(sp, sp.getBoundingBox().inflate(6), function (e) { return e instanceof T("net.minecraft.world.entity.projectile.AbstractArrow"); });
    if (a.size() == 0) return "NO ARROW";
    var w = T("org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122").wrap(a.get(0));
    var s = "arrow " + a.get(0) + " legacy " + w.getClass().getName();
    var c = w.getClass(); while (c.getSimpleName() != "EntityArrow" && c.getSuperclass() != null) c = c.getSuperclass();
    for each (var m in c.getDeclaredMethods()) if (m.getName().indexOf("soMany") >= 0) s += "\n   " + m;
    return s;
  });
}
if (tick == 200) { out = P("after the shot", function () { return "target lost " + (100 - target.getHealth()).toFixed(2); }); }
if (tick == 210) {
  out = P("mob arrow", function () {
    var sk = T("net.minecraft.world.entity.EntityType").SKELETON.create(server.overworld()); sk.setPos(2.5, 100, 6.5); sk.setNoGravity(true);
    sk.setItemInHand(T("net.minecraft.world.InteractionHand").MAIN_HAND, byName("minecraft:bow")); server.overworld().addFreshEntity(sk);
    t2 = mob("IRON_GOLEM", 8.5); t2.setPos(8.5, 100, 6.5); sk.performRangedAttack(t2, 1.0); return "shot";
  });
}
if (tick == 250) {
  out = P("/enchant levels of Supreme Protection (Forge: only 10, and 1 when no level is typed)", function () {
    var s = "", H = T("net.minecraft.world.InteractionHand").MAIN_HAND, h = ench("somanyenchantments:supremeprotection");
    for each (var l in ["", " 1", " 9", " 10", " 11"]) {
      sp.setItemInHand(H, byName("minecraft:diamond_chestplate"));
      server.getCommands().performPrefixedCommand(sp.createCommandSourceStack().withPermission(4), "enchant @s somanyenchantments:supremeprotection" + l);
      s += " [" + l.trim() + "] -> " + sp.getItemInHand(H).getEnchantmentLevel(h);
    }
    return s + ", lowest level in the registry " + h.value().getMinLevel();
  });
}
if (tick == 260) { out = "END mob arrow target lost " + (100 - t2.getHealth()).toFixed(2); }
out;
