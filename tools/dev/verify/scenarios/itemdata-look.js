// Item data written by a legacy mod's own calls (setTagCompound), as a player sees it: steps of itemdata1710-look and itemdata1122-look.
function T(n) { return Java.type(n); }
var DC = T("net.minecraft.core.component.DataComponents"), TP = T("net.minecraft.nbt.TagParser"), RL = T("net.minecraft.resources.ResourceLocation");
var S7 = "legacyconnector.v1_7_10.net.minecraft.", S12 = "legacyconnector.v1_12_2.net.minecraft.", X12 = "org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122";
function modernItem(id) { var i = T("net.minecraft.core.registries.BuiltInRegistries").ITEM.get(RL.parse(id)); if (String(i) == "air") throw "no item " + id; return new (T("net.minecraft.world.item.ItemStack"))(i); }
/** The stack after a mod's code of that version gave it the tag; damage: the old item's, for vanilla items named by their legacy field. */
function written(version, item, damage, snbt) {
  if (version == "1.7.10") {
    var IS = T(S7 + "item.ItemStack"), l = item.indexOf(":") > 0 ? IS.mcc$wrap(modernItem(item)) : new IS(T(S7 + "init.Items")[item], 1, damage);
    l.setTagCompound(new (T(S7 + "nbt.NBTTagCompound"))(TP.parseTag(snbt)));
    return l.mcc$modern().copy();
  }
  var m = item.indexOf(":") > 0 ? modernItem(item) : null, IS = T(S12 + "item.ItemStack"), X = T(X12);
  var l = m != null ? X.view(m) : new IS(/^(CHEST|MOB_SPAWNER)$/.test(item) ? T(S12 + "item.Item").getItemFromBlock(T(S12 + "init.Blocks")[item]) : T(S12 + "init.Items")[item], 1, damage);
  l.setTagCompound(new (T(S12 + "nbt.NBTTagCompound"))(TP.parseTag(snbt)));
  l.mcc$commit();
  return (m != null ? m : X.toModern(l)).copy();
}
function onServer(f) { var out = "not run"; server.executeBlocking(function () { try { out = f(server.getPlayerList().getPlayers().get(0)); } catch (e) { out = "error: " + e; } }); return out; }
function give(version, rows) {
  return onServer(function (sp) {
    sp.getInventory().clearContent();
    rows.forEach(function (r, i) { sp.getInventory().setItem(9 + i, written(version, r[0], r[1], r[2])); });
    sp.inventoryMenu.broadcastChanges();
    return "given " + rows.length;
  });
}
/** The tooltip of an inventory slot as the client builds it, lines joined by " | ", without colour codes. */
function tip(slot) {
  var lines = mc.player.getInventory().getItem(slot).getTooltipLines(T("net.minecraft.world.item.Item$TooltipContext").of(mc.level), mc.player, T("net.minecraft.world.item.TooltipFlag").NORMAL), out = [];
  for (var i = 0; i < lines.size(); i++) out.push(lines.get(i).getString());
  return out.join(" | ").replace(/\u00a7./g, "");
}
/** All of them, for the log: a step that fails then tells what the others would say. */
function tips(first, count) { var out = ""; for (var i = first; i < first + count; i++) out += "\n    " + i + ": " + tip(i); return out; }
/** Puts the mouse on an inventory slot of the open screen. */
function hover(slot) {
  var s = mc.screen, menu = s.getMenu(), out = "no slot";
  for (var i = 0; i < menu.slots.size(); i++) {
    var at = menu.slots.get(i);
    if (at.container != mc.player.getInventory() || at.getContainerSlot() != slot) continue;
    var w = mc.getWindow(), D = T("java.lang.Double"), m = T("net.minecraft.client.MouseHandler").class.getDeclaredMethod("onMove", T("java.lang.Long").TYPE, D.TYPE, D.TYPE);
    m.setAccessible(true);
    m.invoke(mc.mouseHandler, w.getWindow(), D.valueOf((s.getGuiLeft() + at.x + 8) * w.getGuiScale()), D.valueOf((s.getGuiTop() + at.y + 8) * w.getGuiScale()));
    out = "on slot";
  }
  return out;
}
/** Opens an anvil with the slot's item in it. */
function anvil(slot) {
  return onServer(function (sp) {
    var pos = sp.blockPosition().offset(0, 0, 2), level = sp.serverLevel();
    level.setBlockAndUpdate(pos, T("net.minecraft.world.level.block.Blocks").ANVIL.defaultBlockState());
    sp.openMenu(level.getBlockState(pos).getMenuProvider(level, pos));
    sp.containerMenu.getSlot(0).set(sp.getInventory().getItem(slot).copy());
    sp.containerMenu.broadcastChanges();
    return "open";
  });
}
/** Renames in the open anvil and puts the result in the slot. */
function rename(slot, name) {
  return onServer(function (sp) {
    sp.containerMenu.setItemName(name);
    var made = sp.containerMenu.getSlot(2).getItem().copy();
    sp.getInventory().setItem(slot, made);
    sp.containerMenu.broadcastChanges();
    return "made " + made.getHoverName().getString();
  });
}
function hold(slot) { return onServer(function (sp) { sp.getInventory().setItem(0, sp.getInventory().getItem(slot).copy()); sp.inventoryMenu.broadcastChanges(); return "held"; }); }
/** The mod changes the tag of the 1.12.2 stack where it lies in the inventory. */
function change(slot, snbt) {
  return onServer(function (sp) {
    var l = T(X12).view(sp.getInventory().getItem(slot));
    l.setTagCompound(new (T(S12 + "nbt.NBTTagCompound"))(TP.parseTag(snbt)));
    l.mcc$commit();
    sp.inventoryMenu.broadcastChanges();
    return "changed";
  });
}
/** What the client has at the block of itemdata1122-placed's row, and the entity there. */
function blockAt(x) { return mc.level.getBlockEntity(new (T("net.minecraft.core.BlockPos"))(x, 149, 1)); }
function signText(x) { var t = blockAt(x).getFrontText(), out = []; for (var i = 0; i < 4; i++) out.push(t.getMessage(i, false).getString()); return out.join("/"); }
function inCage(x) { var b = blockAt(x), e = b.getSpawner().getOrCreateDisplayEntity(mc.level, b.getBlockPos()); return e == null ? "empty" : String(e.getType()); }
function standing(x) {
  var a = T("net.minecraft.world.phys.AABB"), l = mc.level.getEntities(mc.player, new a(x - 0.5, 148, 0, x + 1.5, 152, 2.5)), S = T("net.minecraft.world.entity.EquipmentSlot"), out = [];
  for (var i = 0; i < l.size(); i++) out.push([l.get(i).getType(), l.get(i).getName().getString(), l.get(i).getItemBySlot(S.MAINHAND), l.get(i).getItemBySlot(S.CHEST), l.get(i).isBaby()].join(" "));
  return out.length + ": " + out.join("; ");
}
var HEAD = '{SkullOwner:{Id:"00000000-0000-0001-0000-000000000002",Name:"Someone"}}';
var BOOK = '{title:"Old Tales",author:"Mod",pages:["First page","Second page"]}', ROCKET = '{Fireworks:{Flight:2b,Explosions:[{Type:1b,Colors:[I;255],Trail:1b}]}}';
