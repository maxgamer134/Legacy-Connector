// Helpers of the arcanearchives1122-* scenarios (Arcane Archives 0.2.0.25, 1.12.2). s* run on the server's thread, c* on the client's; an answer is a text.
function T(n) { return Java.type(n); }
var AA = "com.aranaira.arcanearchives.";
var BR = T("net.minecraft.core.registries.BuiltInRegistries"), RL = T("net.minecraft.resources.ResourceLocation"), BP = T("net.minecraft.core.BlockPos"),
    IS = T("net.minecraft.world.item.ItemStack"), CT = T("net.minecraft.world.inventory.ClickType"), CAP = T("net.neoforged.neoforge.capabilities.Capabilities"),
    DIR = T("net.minecraft.core.Direction"), ITEMENT = T("net.minecraft.world.entity.item.ItemEntity").class, AABB = T("net.minecraft.world.phys.AABB"), K = {};
function trace(e) { var s = "", a = e.getStackTrace ? e.getStackTrace() : []; for (var i = 0; i < a.length && i < 14; i++) s += "\n    at " + a[i]; return s; }
function onServer(f) { var o = "not run"; server.executeBlocking(function () { try { o = String(f(server.overworld(), server.getPlayerList().getPlayers().get(0))); } catch (e) { o = "error " + e + trace(e); } }); log.info("ARC S " + o); return o; }
function onClient(f) { var o = "not run"; mc.executeBlocking(function () { try { o = String(f(mc.level, mc.player)); } catch (e) { o = "error " + e + trace(e); } }); log.info("ARC C " + o); return o; }
function full(id) { return id.charAt(0) == ":" ? "arcanearchives" + id : id.indexOf(":") < 0 ? "minecraft:" + id : id; }
function item(id) { var k = RL.parse(full(id)); if (!BR.ITEM.containsKey(k)) throw "no item " + id; return BR.ITEM.get(k); }
function block(id) { var k = RL.parse(full(id)); if (!BR.BLOCK.containsKey(k)) throw "no block " + id; return BR.BLOCK.get(k); }
function brief(k) { return String(k).replace("arcanearchives:", ":").replace("minecraft:", ""); }
function nameOf(s) { return s.isEmpty() ? "-" : brief(BR.ITEM.getKey(s.getItem())); }
function show(s) { return s.isEmpty() ? "-" : nameOf(s) + "*" + s.getCount(); }
/** An old stack as name*count. */
function old(s) { return s.isEmpty() ? "-" : brief(s.getItem().getRegistryName()) + "*" + s.getCount(); }
function at(x, y, z) { return new BP(x, y, z); }
/** The mod's own tile entity at a place, on the calling side. */
function tile(l, x, y, z) { var b = l.getBlockEntity(at(x, y, z)); return b == null ? null : b.legacy(); }
function kind(o) { return o == null ? "none" : String(o.getClass().getName()).replace(/^.*[.]/, ""); }

// ---- what the player has
function sGive(slot, id, n) { return onServer(function (l, p) { p.getInventory().setItem(slot, id == "air" ? IS.EMPTY : new IS(item(id), n || 1)); p.inventoryMenu.broadcastChanges(); return "slot " + slot + " " + show(p.getInventory().getItem(slot)); }); }
function sClear() { return onServer(function (l, p) { p.getInventory().clearContent(); p.inventoryMenu.broadcastChanges(); return "cleared"; }); }
function inv(p) { var o = [], v = p.getInventory(); for (var i = 0; i < v.getContainerSize(); i++) if (!v.getItem(i).isEmpty()) o.push(i + "=" + show(v.getItem(i))); return "has " + (o.join(" ") || "nothing"); }
function sInv() { return onServer(function (l, p) { return inv(p); }); }
function cInv() { return onClient(function (l, p) { return inv(p); }); }
function has(p, id) { var n = 0, v = p.getInventory(), w = item(id); for (var i = 0; i < v.getContainerSize(); i++) if (v.getItem(i).getItem() == w) n += v.getItem(i).getCount(); return n; }
/** The old data of the item in a slot of the player. */
function sData(slot) { return onServer(function (l, p) { var s = p.getInventory().getItem(slot), t = T("org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122").view(s).getTagCompound(); return show(s) + " " + (t == null ? "no data" : String(t).substring(0, 900)); }); }

// ---- items lying around
function lying(l) { var o = [], i = l.getEntitiesOfClass(ITEMENT, new AABB(-60, 100, -60, 60, 200, 60)).iterator(); while (i.hasNext()) o.push(i.next()); return o; }
function sDrops() { return onServer(function (l, p) { var m = {}; lying(l).forEach(function (e) { var k = nameOf(e.getItem()); m[k] = (m[k] || 0) + e.getItem().getCount(); }); return "lying " + (Object.keys(m).sort().map(function (k) { return k + "*" + m[k]; }).join(" ") || "nothing"); }); }
function sSweep() { return onServer(function (l, p) { lying(l).forEach(function (e) { e.discard(); }); return "swept"; }); }
/** Everything of an item the player has and that lies around. */
function sAll(id) { return onServer(function (l, p) { var n = has(p, id), w = item(id); lying(l).forEach(function (e) { if (e.getItem().getItem() == w) n += e.getItem().getCount(); }); return "all " + id + " " + n; }); }

// ---- the client's hands
/** Looks at a point of a block: dx, dy, dz in the block, the middle by default. */
function cLook(x, y, z, dx, dy, dz) {
  return onClient(function (l, p) {
    var e = p.getEyePosition(), a = x + (dx === undefined ? 0.5 : dx) - e.x, b = y + (dy === undefined ? 0.5 : dy) - e.y, c = z + (dz === undefined ? 0.5 : dz) - e.z;
    p.setYRot(Math.atan2(-a, c) * 180 / Math.PI); p.setXRot(-Math.atan2(b, Math.sqrt(a * a + c * c)) * 180 / Math.PI);
    p.yRotO = p.getYRot(); p.xRotO = p.getXRot(); return "looks";
  });
}
function cSees() { return onClient(function (l, p) { var h = p.pick(5, 1, false); return "sees " + (String(h.getType()) == "BLOCK" ? brief(BR.BLOCK.getKey(l.getBlockState(h.getBlockPos()).getBlock())) + " at " + h.getBlockPos().toShortString() + " " + h.getDirection() : h.getType()); }); }

// ---- menus
/** The game's screen with the mod's own one behind it. */
function cScreen() {
  return onClient(function (l, p) {
    var s = mc.screen; if (s == null) return "SCREEN none";
    var o = T("legacyconnector.v1_12_2.net.minecraft.client.Minecraft").mcc$get$currentScreen(T("legacyconnector.v1_12_2.net.minecraft.client.Minecraft").getMinecraft());
    return "SCREEN " + kind(s) + " old " + kind(o) + " slots " + (s.getMenu ? s.getMenu().slots.size() : 0);
  });
}
function menuOf(p) { var m = p.containerMenu, o = []; for (var i = 0; i < m.slots.size(); i++) if (!m.slots.get(i).getItem().isEmpty()) o.push(i + "=" + show(m.slots.get(i).getItem())); return kind(m) + " " + m.slots.size() + ": " + o.join(" ") + " | mouse " + show(m.getCarried()); }
function cMenu() { return onClient(function (l, p) { return menuOf(p); }); }
function sMenu() { return onServer(function (l, p) { return menuOf(p); }); }
/** A click in the open menu, as the screen sends it: type PICKUP, QUICK_MOVE, SWAP, CLONE, THROW, PICKUP_ALL. */
function cClick(slot, button, type) { return onClient(function (l, p) { mc.gameMode.handleInventoryMouseClick(p.containerMenu.containerId, slot, button || 0, CT[type || "PICKUP"], p); return "clicked " + slot + " mouse " + show(p.containerMenu.getCarried()); }); }
/** The first slot of the open menu, from..to, that holds an item. */
function slotWith(p, id, from, to) { var m = p.containerMenu, w = item(id); for (var i = from || 0; i < (to || m.slots.size()); i++) if (m.slots.get(i).getItem().getItem() == w) return i; return -1; }
function cShift(id, from, to) { return onClient(function (l, p) { var i = slotWith(p, id, from, to); if (i < 0) return "no slot with " + id; mc.gameMode.handleInventoryMouseClick(p.containerMenu.containerId, i, 0, CT.QUICK_MOVE, p); return "moved from " + i; }); }

/** A press and release of a mouse button at a place of the open screen, counted from the screen's own corner. */
function cPress(x, y, button) { return onClient(function (l, p) { var s = mc.screen, a = s.getGuiLeft() + x, b = s.getGuiTop() + y; s.mouseMoved(a, b); s.mouseClicked(a, b, button || 0); if (mc.screen == s) s.mouseReleased(a, b, button || 0); return "pressed " + a + " " + b; }); }

// ---- blocks
function sBlock(x, y, z) {
  return onServer(function (l, p) {
    var s = l.getBlockState(at(x, y, z)), t = tile(l, x, y, z), m = String(s).match(/meta=\d+/), n = t != null && t.getNetworkId ? t.getNetworkId() : null;
    return brief(BR.BLOCK.getKey(s.getBlock())) + " " + (m ? m[0] : "-") + " tile " + kind(t) + " net " + (n == null ? "none" : n.equals(p.getUUID()) ? "mine" : "other");
  });
}
/** What a tile's item list holds, asked of the mod itself. */
function holds(l, x, y, z) { var t = tile(l, x, y, z); if (t == null) return "no tile"; var h = t.getInventory(), o = []; for (var i = 0; i < h.getSlots(); i++) if (!h.getStackInSlot(i).isEmpty()) o.push(i + "=" + old(h.getStackInSlot(i))); return "holds " + (o.join(" ") || "nothing"); }
function sHolds(x, y, z) { return onServer(function (l, p) { return holds(l, x, y, z); }); }
function cHolds(x, y, z) { return onClient(function (l, p) { return holds(l, x, y, z); }); }
/** Puts n of an item in from outside, in stacks, through the game's item interface of today; tells how much went in. */
function sPipe(x, y, z, side, id, n) {
  return onServer(function (l, p) {
    var h = l.getCapability(CAP.ItemHandler.BLOCK, at(x, y, z), side == null ? null : DIR[side]); if (h == null) return "no item interface";
    var left = n, max = new IS(item(id)).getMaxStackSize(), calls = 0;
    while (left > 0 && calls++ < 5000) { var k = Math.min(max, left), r = new IS(item(id), k); for (var i = 0; i < h.getSlots() && !r.isEmpty(); i++) r = h.insertItem(i, r, false); left -= k - r.getCount(); if (!r.isEmpty()) break; }
    return "piped " + (n - left) + " of " + n + " slots " + h.getSlots();
  });
}
function sPull(x, y, z, side, id, n) {
  return onServer(function (l, p) {
    var h = l.getCapability(CAP.ItemHandler.BLOCK, at(x, y, z), side == null ? null : DIR[side]); if (h == null) return "no item interface";
    var got = 0, w = item(id); for (var i = 0; i < h.getSlots(); i++) for (var c = 0; c < 2000 && got < n && h.getStackInSlot(i).getItem() == w; c++) { var s = h.extractItem(i, Math.min(64, n - got), false); if (s.isEmpty()) break; got += s.getCount(); }
    return "pulled " + got + " of " + n;
  });
}
function trove(l, x, y, z) { var t = tile(l, x, y, z); if (t == null) return "no tile"; var h = t.getInventory(); return "trove " + (h.getItem().isEmpty() ? "-" : brief(h.getItem().getItem().getRegistryName())) + " " + h.getCount() + " of " + h.getMaxCount() + " upgrades " + h.getUpgrades() + " void " + h.isVoiding() + " lock " + h.isLocked(); }
function sTrove(x, y, z) { return onServer(function (l, p) { return trove(l, x, y, z); }); }
function cTrove(x, y, z) { return onClient(function (l, p) { return trove(l, x, y, z); }); }
function tank(l, x, y, z) { var t = tile(l, x, y, z); if (t == null) return "no tile"; var h = t.getInventory(), f = h.getFluid(); return "tank " + (f == null ? "- 0" : f.getFluid().getName() + " " + f.amount) + " of " + h.getCapacity() + " upgrades " + t.getModifiedCapacity() + " void " + t.getOptionalUpgradesHandler().hasUpgrade(T(AA + "types.enums.UpgradeType").VOID); }
function sTank(x, y, z) { return onServer(function (l, p) { return tank(l, x, y, z); }); }
function cTank(x, y, z) { return onClient(function (l, p) { return tank(l, x, y, z); }); }
/** Fills (n > 0) or drains a tank through the game's fluid interface of today. */
function sFluid(x, y, z, id, n) {
  return onServer(function (l, p) {
    var h = l.getCapability(CAP.FluidHandler.BLOCK, at(x, y, z), null), F = T("net.neoforged.neoforge.fluids.capability.IFluidHandler$FluidAction").EXECUTE; if (h == null) return "no fluid interface";
    return n > 0 ? "filled " + h.fill(new (T("net.neoforged.neoforge.fluids.FluidStack"))(BR.FLUID.get(RL.parse(id)), n), F) : "drained " + h.drain(-n, F).getAmount();
  });
}
/** The signal a comparator reads. */
function sSignal(x, y, z) { return onServer(function (l, p) { return "signal " + l.getBlockState(at(x, y, z)).getAnalogOutputSignal(l, at(x, y, z)); }); }

// ---- the network
/** What the player's manifest lists, as the client was told. */
function listed() { return onClient(function (l, p) { var h = T(AA + "data.DataHelper").getClientNetwork(p.getUUID()).getManifestHandler(), o = []; for (var i = 0; i < h.getSlots(); i++) { var s = h.getStackInSlot(i); if (!s.isEmpty()) o.push(old(s)); } return "manifest " + o.join(" "); }); }
/** Clicks an item in the open manifest. */
function cTrack(id, button) {
  return onClient(function (l, p) {
    var h = T(AA + "data.DataHelper").getClientNetwork(p.getUUID()).getManifestHandler(), s = mc.screen;
    for (var i = 0; i < h.getSlots(); i++) if (old(h.getStackInSlot(i)).indexOf(id + "*") == 0) {
      var a = s.getGuiLeft() + 12 + (i % 9) * 18 + 8, b = s.getGuiTop() + 30 + Math.floor(i / 9) * 18 + 8;
      s.mouseMoved(a, b); s.mouseClicked(a, b, button || 0); if (mc.screen == s) s.mouseReleased(a, b, button || 0); return "pressed " + id + " at " + i;
    }
    return "no " + id;
  });
}
function cTracked() { return onClient(function (l, p) { return "tracked " + T(AA + "util.ManifestTrackingUtils").getPositions(0).size(); }); }
/** The colours on the picture in the upper left corner of the slots that hold an item, where its icon leaves the slot's ground free: "red-green-blue". */
function cCorner(id) {
  return onClient(function (l, p) {
    var s = mc.screen, i = slotWith(p, id), g = mc.getWindow().getGuiScale(); if (i < 0) return "no slot with " + id;
    var t = p.containerMenu.slots.get(i), m = T("net.minecraft.client.Screenshot").takeScreenshot(mc.getMainRenderTarget());
    var c = m.getPixelRGBA(Math.floor((s.getGuiLeft() + t.x) * g + 1), Math.floor((s.getGuiTop() + t.y) * g + 1)); m.close();
    return "corner " + id + " " + (c & 255) + "-" + (c >> 8 & 255) + "-" + (c >> 16 & 255);
  });
}

// ---- a second player, who joins as the game's own tests let one join
function joinFriend() {
  return onServer(function (l, p) {
    var C = T("net.minecraft.network.Connection"), pr = new (T("com.mojang.authlib.GameProfile"))(T("java.util.UUID").fromString("11111111-2222-3333-4444-555555555555"), "Friend");
    var k = T("net.minecraft.server.network.CommonListenerCookie").createInitial(pr, false), f = new (T("net.minecraft.server.level.ServerPlayer"))(server, l, pr, k.clientInformation());
    var c = new C(T("net.minecraft.network.protocol.PacketFlow").SERVERBOUND); new (T("io.netty.channel.embedded.EmbeddedChannel"))(c);
    T("net.neoforged.neoforge.network.registration.NetworkRegistry").configureMockConnection(c);
    server.getPlayerList().placeNewPlayer(c, f, k); f.setGameMode(T("net.minecraft.world.level.GameType").SURVIVAL); return "players " + server.getPlayerList().getPlayers().size();
  });
}
function friend() { var i = server.getPlayerList().getPlayers().iterator(); while (i.hasNext()) { var f = i.next(); if (String(f.getGameProfile().getName()) == "Friend") return f; } throw "no Friend"; }
/** The friend stands at a place and uses an item on the top of a block. */
function fPlace(id, x, y, z) {
  return onServer(function (l, p) {
    var f = friend(), H = T("net.minecraft.world.InteractionHand").MAIN_HAND; f.teleportTo(x + 0.5, y, z + 2.5); f.setItemInHand(H, new IS(item(id)));
    var h = new (T("net.minecraft.world.phys.BlockHitResult"))(new (T("net.minecraft.world.phys.Vec3"))(x + 0.5, y, z + 0.5), DIR.UP, at(x, y - 1, z), false);
    var r = f.gameMode.useItemOn(f, l, f.getMainHandItem(), H, h); var t = tile(l, x, y, z); return "friend " + r + " " + kind(t) + " net " + (t == null ? "none" : t.getNetworkId().equals(f.getUUID()) ? "friend" : "other");
  });
}
/** The friend holds the use button for a stack, for so many ticks. */
function fUse(stack, ticks) {
  var f = friend(), H = T("net.minecraft.world.InteractionHand").MAIN_HAND; f.setItemInHand(H, stack); f.gameMode.useItem(f, f.serverLevel(), f.getMainHandItem(), H);
  for (var i = 0; i < ticks; i++) f.doTick(); return show(f.getMainHandItem());
}
function hive() {
  return onServer(function (l, p) { var d = T(AA + "data.DataHelper").getHiveData(), h = d.getHiveByMember(p.getUUID()); return h == null ? "hive none" : "hive owner " + (h.owner.equals(p.getUUID()) ? "me" : "other") + " members " + h.members.size(); });
}
/** A letter as the gem cutter's table hands it to the player who makes it. */
function letter(p, id) { var S = T("org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122"), L = T(AA + "recipe.gct.GCTRecipeList").instance; return L.getRecipe(new (T("legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation"))("arcanearchives", id)); }

// ---- gems
/** A gem with so much charge left, switched on or off. */
function sGem(slot, id, charge, on) {
  return onServer(function (l, p) {
    var c = new (T("net.minecraft.nbt.CompoundTag"))(); c.putInt("charge", charge); if (on !== undefined) c.putBoolean("toggle", on);
    var s = new IS(item(id)); s.set(T("net.minecraft.core.component.DataComponents").CUSTOM_DATA, T("net.minecraft.world.item.component.CustomData").of(c));
    p.getInventory().setItem(slot, s); p.inventoryMenu.broadcastChanges(); return "gem " + id + " " + charge;
  });
}
function sCharge(slot) { return onServer(function (l, p) { var t = T("org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122").view(p.getInventory().getItem(slot)).getTagCompound(); return "charge " + (t == null || !t.hasKey("charge") ? "none" : t.getInteger("charge")) + (t != null && t.hasKey("toggle") ? t.getBoolean("toggle") ? " on" : " off" : ""); }); }
function sMob(type, x, z, tag) { return onServer(function (l, p) { var e = BR.ENTITY_TYPE.get(RL.parse(type)).create(l); e.moveTo(x, 150, z, 0, 0); if (tag) tag(e); l.addFreshEntity(e); K.mob = e; return "mob " + type; }); }
"loaded";

// the sneak key held or let go, and the screen with or without its lines and bars (every scene lets go and shows them again)
function sShift(held) {
  mc.options.keyShift.setDown(held);
  return "shift " + held;
}

function sBare(bare) {
  mc.options.hideGui = bare;
  return "bare " + bare;
}
/** The open window's own slots: the manifest is a window of the client only, the player's menu stays the inventory. */
function cShown() { return onClient(function (l, p) { return menuOf({containerMenu: mc.screen.getMenu()}); }); }
/** Whether the mod's table wrote its maker onto a stack. */
function made(s) { var t = T("org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122").fromModern(s).getTagCompound(); return t != null && t.hasKey("creator_name"); }
function letters() { return onServer(function (l, p) { var v = p.getInventory(), n = 0, m = 0; for (var i = 0; i < 36; i++) if (nameOf(v.getItem(i)) == ":letter_invitation") { n += v.getItem(i).getCount(); if (made(v.getItem(i))) m += v.getItem(i).getCount(); } return "letters " + n + " made " + m; }); }
function thrown() { return onServer(function (l, p) { var n = 0, m = 0; lying(l).forEach(function (e) { if (nameOf(e.getItem()) == ":letter_invitation") { n++; if (made(e.getItem())) m++; } }); return "thrown " + n + " made " + m; }); }
/** Chapter and page of the open book. */
function bookAt() { return onClient(function (l, p) { var M = T("legacyconnector.v1_12_2.net.minecraft.client.Minecraft"), o = M.mcc$get$currentScreen(M.getMinecraft()); if (o == null) return "no book"; var f = function (x, n) { var c = x.getClass(); while (c != null) { try { var d = c.getDeclaredField(n); d.setAccessible(true); return d.get(x); } catch (e) { c = c.getSuperclass(); } } return null; }; var b = f(o, "book"); return "chapter " + f(b, "currentChapter") + " page " + f(b, "currentPage"); }); }
function metaOf(s) { var i = s.getProperties().iterator(); while (i.hasNext()) { var q = i.next(); if (String(q.getName()) == "meta") return Number(s.getValue(q)); } return -1; }
/** Every part of a model: those without a side and those of each side. */
function partsOf(m, state) { var R = T("net.minecraft.util.RandomSource"), o = [], sides = [null]; DIR.values(); for (var d = 0; d < 6; d++) sides.push(DIR.values()[d]); sides.forEach(function (s) { var q = m.getQuads(state, s, R.create(0)); for (var i = 0; i < q.size(); i++) o.push(q.get(i)); }); return o; }
/** The parts of all block and item models of the mod that are the missing texture, by name; a model that is the missing model counts too. */
function missingParts() { return onClient(function (l, p) { var n = 0, k = 0, bad = {}, none = mc.getModelManager().getMissingModel();
  var look = function (name, m, state) { k++; if (m == none) bad[name] = "no model"; partsOf(m, state).forEach(function (q) { n++; if (String(q.getSprite().contents().name()).indexOf("missingno") >= 0) bad[name] = (bad[name] || 0) + 1; }); };
  var b = BR.BLOCK.entrySet().iterator(); while (b.hasNext()) { var e = b.next(), id = e.getKey().location(); if (String(id.getNamespace()) != "arcanearchives") continue; var s = e.getValue().getStateDefinition().getPossibleStates(); for (var i = 0; i < s.size(); i++) look("block " + id.getPath() + " " + metaOf(s.get(i)), mc.getBlockRenderer().getBlockModel(s.get(i)), s.get(i)); }
  var t = BR.ITEM.entrySet().iterator(); while (t.hasNext()) { var f = t.next(), jd = f.getKey().location(); if (String(jd.getNamespace()) == "arcanearchives") look("item " + jd.getPath(), mc.getItemRenderer().getModel(new IS(f.getValue()), l, p, 0), null); }
  return "parts " + n + " of " + k + " models, missing " + (Object.keys(bad).sort().map(function (x) { return x + "=" + bad[x]; }).join(", ") || "none"); }); }
/** The lowest and highest corner points of a block's model on x, y and z for the data values 0 to 5, in hundredths of a block. */
function corners(id) { return onClient(function (l, p) { var F = T("java.lang.Float"), s = block(id).getStateDefinition().getPossibleStates(), o = []; ["down", "up", "north", "south", "west", "east"].forEach(function (name, meta) { for (var i = 0; i < s.size(); i++) if (metaOf(s.get(i)) == meta) { var a = [9, 9, 9], z = [-9, -9, -9]; partsOf(mc.getBlockRenderer().getBlockModel(s.get(i)), s.get(i)).forEach(function (q) { var v = q.getVertices(); for (var c = 0; c < 4; c++) for (var x = 0; x < 3; x++) { var w = F.intBitsToFloat(v[c * (v.length / 4) + x]); a[x] = Math.min(a[x], w); z[x] = Math.max(z[x], w); } }); o.push(name + " " + [0, 1, 2].map(function (x) { return Math.round(a[x] * 100) + ":" + Math.round(z[x] * 100); }).join(" ")); break; } }); return o.join(" | "); }); }
