// #485: does Caveworld's own check accept modern-only (netherite) tools as base tools? CaveUtils.isItemPickaxe(Item) etc. on the legacy view of the modern item.
var __p = String(java.lang.System.getProperty("legacyconnector.serverTickScript")).split("\\").join("/");
load(__p.substring(0, __p.lastIndexOf("/") + 1) + "lib-reika.js");
var IB = Java.type("org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge");
var Items = Java.type("net.minecraft.world.item.Items");
if (tick == 2) {
  var out = [];
  var CU = Java.type("caveworld.util.CaveUtils");
  [["pickaxe", Items.NETHERITE_PICKAXE, "isItemPickaxe"], ["axe", Items.NETHERITE_AXE, "isItemAxe"], ["shovel", Items.NETHERITE_SHOVEL, "isItemShovel"], ["hoe", Items.NETHERITE_HOE, "isItemHoe"], ["iron pickaxe", Items.IRON_PICKAXE, "isItemPickaxe"], ["stone", Items.STONE, "isItemPickaxe"]].forEach(function (t) {
    try {
      var li = IB.legacyItemOf(new IS(t[1]));
      var res = CU[t[2]](li);
      out.push(t[0] + ": legacy class " + li.getClass().getName() + " -> " + t[2] + "=" + res);
    } catch (ex) { out.push(t[0] + " threw " + ex); }
  });
  out.join("\n");
}
