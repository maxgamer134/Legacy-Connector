// #708 durability bars. Jars: Mantle + TConstruct + Random Things in run-subtest/mods/1.12.2; CoFHCore + Thermal Foundation + Thermal Expansion in
// run-subtest/mods/1.7.10. A Tinkers' iron pickaxe is built through the mod's own API and damaged; what the mod says (showDurabilityBar,
// getDurabilityForDisplay) is compared with the modern stack (isBarVisible, getBarWidth, getBarColor). Controls: a legacy tool without bar code of
// its own must answer as the vanilla rule does, damaged and undamaged. 1.7.10: a capacitor whose charge is in its tag. Lines TCDUR708. Prepend lib.js.
if (typeof G === "undefined") G = { done: false };
function td(s) { log.info("TCDUR708 " + s); }
function bar(m) { return "bar=" + m.isBarVisible() + " width=" + m.getBarWidth() + " color=" + Java.type("java.lang.Integer").toHexString(m.getBarColor()) + " damage=" + m.getDamageValue() + "/" + m.getMaxDamage(); }
if (tick == 5 && !G.done) {
  G.done = true;
  var MStack = T("net.minecraft.world.item.ItemStack"), Reg = T("net.minecraft.core.registries.BuiltInRegistries").ITEM, RLd = T("net.minecraft.resources.ResourceLocation");
  td(P("tinkers", function () {
    var TR = T("slimeknights.tconstruct.library.TinkerRegistry"), mats = new (T("java.util.ArrayList"))();
    ["wood", "iron", "iron"].forEach(function (n) { mats.add(TR.getMaterial(n)); });
    var Stacks = T("org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122");
    var tool = Stacks.fromModern(new MStack(Reg.get(RLd.parse("tconstruct:pickaxe")), 1)).getItem();
    var ls = tool.buildItem(mats), res = "";
    [0, 50, 100000].forEach(function (d) {
      if (d > 0) tool.setDamage(ls, Math.min(d, tool.getMaxDamage(ls) - 1));
      res += "\n  TCDUR708 pickaxe damage " + tool.getDamage(ls) + " of " + tool.getMaxDamage(ls) + ": mod show=" + tool.showDurabilityBar(ls) + " share="
        + tool.getDurabilityForDisplay(ls) + " | " + bar(Stacks.toModern(ls));
    });
    return res;
  }));
  td(P("controls 1.12.2", function () {
    var res = "";
    ["minecraft:iron_pickaxe", "randomthings:spectrepickaxe", "randomthings:spectresword"].forEach(function (id) {
      var item = Reg.get(RLd.parse(id)), m = new MStack(item, 1), max = m.getMaxDamage();
      res += "\n  TCDUR708 " + item + " new " + bar(m);
      m.setDamageValue(Math.floor(max / 2));
      res += " | half " + bar(m) + " expected width " + Math.round(13 - m.getDamageValue() * 13 / max);
    });
    return res;
  }));
  td(P("1.7.10", function () {
    var res = "";
    Reg.keySet().forEach(function (k) {
      var s = "" + k;
      if (!/^thermalexpansion:(capacitor|igniter|chiller|miner)/i.test(s)) return;
      var m = new MStack(Reg.get(k), 1);
      var l = T("legacyconnector.v1_7_10.net.minecraft.item.ItemStack").mcc$wrap(m), li = l.getItem();
      res += "\n  TCDUR708 " + s + " maxDamage(stack)=" + li.getMaxDamage(l) + " isDamaged=" + li.isDamaged(l) + " display=" + li.getDisplayDamage(l) + " " + bar(m);
    });
    return res || "no item found";
  }));
}
