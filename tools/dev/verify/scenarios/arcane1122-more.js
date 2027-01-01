// More helpers of the arcanearchives1122-* scenarios; loaded after arcane1122.js. s* run on the server's thread, c* on the client's; an answer is a text.
var FILES = T("java.nio.file.Files"), STACKS = "org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122";

// ---- is the mod there
/** "loaded a=true b=false": what the legacy Loader says, which is what the mod itself asks. */
function loaded(ids) {
  var L = T("legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader"), o = [];
  ids.split(" ").forEach(function (i) { o.push(i + "=" + L.isModLoaded(i)); });
  return "loaded " + o.join(" ") + " chest=" + BR.BLOCK.containsKey(RL.parse("arcanearchives:radiant_chest"));
}
/** "day runs true": the world's day time moved since K.day was taken. */
function dayRuns() { return "day runs " + (server.overworld().getDayTime() > K.day) + " (" + K.day + " -> " + server.overworld().getDayTime() + ")"; }

// ---- chat, read from the game's log ("[CHAT] ..." lines)
function chatLines() {
  var t = String(FILES.readString(mc.gameDirectory.toPath().resolve("logs/latest.log"))).split("\n"), o = [];
  for (var i = 0; i < t.length; i++) { var k = t[i].indexOf("[CHAT] "); if (k >= 0) o.push(t[i].substring(k + 7).replace(/\r$/, "")); }
  return o;
}
function mark() { K.chat = chatLines().length; return "marked " + K.chat; }
/** Everything said since mark(). */
function said() { var s = "said " + chatLines().slice(K.chat).join(" / "); log.info("ARC " + s); return s; }

// ---- screens
/** The mod's own screen behind the game's one. */
function cOldScreen() { var M = T("legacyconnector.v1_12_2.net.minecraft.client.Minecraft"); return M.mcc$get$currentScreen(M.getMinecraft()); }
/** The buttons of the open legacy screen. */
function cButtons() {
  return onClient(function (l, p) {
    var o = cOldScreen(); if (o == null) return "buttons: no legacy screen";
    var b = o.mcc$buttons(), r = [];
    for (var i = 0; i < b.size(); i++) { var x = b.get(i); r.push(i + ":" + kind(x) + " id" + x.id + " at " + x.x + "," + x.y + " " + x.width + "x" + x.height + (x.visible === false ? " hidden" : "")); }
    return "buttons " + b.size() + ": " + r.join("; ");
  });
}
/** A left press in the middle of the i-th button of the open legacy screen. */
function cButton(i) {
  return onClient(function (l, p) {
    var o = cOldScreen(), b = o.mcc$buttons(); if (i >= b.size()) return "no button " + i;
    var x = b.get(i), s = mc.screen, own = kind(x) == "GuiTweakButton", a = x.x + x.width / 2 + (own ? s.getGuiLeft() : 0), c = x.y + x.height / 2 + (own ? s.getGuiTop() : 0); // these count from the window's corner
    s.mouseMoved(a, c); s.mouseClicked(a, c, 0); if (mc.screen == s) s.mouseReleased(a, c, 0);
    return "pressed button " + i;
  });
}
/** A drag with the mouse button held: places are [x, y] counted from the screen's corner; the first is pressed, the last released. */
function cDrag(places, button) {
  return onClient(function (l, p) {
    var s = mc.screen, L = s.getGuiLeft(), T0 = s.getGuiTop(), x = L + places[0][0], y = T0 + places[0][1];
    s.mouseMoved(x, y); s.mouseClicked(x, y, button);
    for (var i = 1; i < places.length; i++) { var a = L + places[i][0], b = T0 + places[i][1]; s.mouseMoved(a, b); s.mouseDragged(a, b, button, a - x, b - y); x = a; y = b; }
    s.mouseReleased(x, y, button); return "dragged over " + places.length;
  });
}
/** Two presses at one place with no time between them. */
function cDouble(x, y) {
  return onClient(function (l, p) {
    var s = mc.screen, a = s.getGuiLeft() + x, b = s.getGuiTop() + y; s.mouseMoved(a, b);
    for (var i = 0; i < 2; i++) { s.mouseClicked(a, b, 0); s.mouseReleased(a, b, 0); }
    return "double pressed " + a + " " + b;
  });
}
function cMove(x, y) { return onClient(function (l, p) { mc.screen.mouseMoved(mc.screen.getGuiLeft() + x, mc.screen.getGuiTop() + y); return "moved"; }); }

// ---- the old tag of a stack, as the mod reads it
function tagOf(s) { var t = T(STACKS).view(s).getTagCompound(); return t == null ? "no tag" : String(t); }
function sTag(slot) { return onServer(function (l, p) { var s = p.getInventory().getItem(slot); return show(s) + " " + tagOf(s); }); }
/** The stacks of a game container block (dispenser), with the amphora's mode (0 drain, 1 fill) and whether it is linked. */
function sBox(x, y, z) {
  return onServer(function (l, p) {
    var be = l.getBlockEntity(at(x, y, z)), o = []; if (be == null) return "box none";
    for (var i = 0; i < be.getContainerSize(); i++) {
      var s = be.getItem(i); if (s.isEmpty()) continue;
      var t = T(STACKS).view(s).getTagCompound();
      o.push(show(s) + (t == null ? "" : " mode " + (t.hasKey("mode") ? t.getInteger("mode") : "-") + " linked " + t.hasKey("homeTank")));
    }
    return "box " + (o.join(" ") || "empty");
  });
}
/** The block at a place, by its name only. */
function sName(x, y, z) { return onServer(function (l, p) { return brief(BR.BLOCK.getKey(l.getBlockState(at(x, y, z)).getBlock())); }); }
/** The first item of a mod whose path holds the words; for ids this file does not know. */
function idWith(ns, part) {
  var i = BR.ITEM.keySet().iterator();
  while (i.hasNext()) { var k = String(i.next()); if (k.indexOf(ns + ":") == 0 && k.indexOf(part) >= 0) return k; }
  return "none";
}
/** A key binding (found by part of its name) gets a keyboard key, as in the controls screen. */
function bindKey(part, key) {
  var k = mc.options.keyMappings;
  for (var i = 0; i < k.length; i++) if (String(k[i].getName()).indexOf(part) >= 0) {
    k[i].setKey(T("com.mojang.blaze3d.platform.InputConstants").getKey("key.keyboard." + key));
    T("net.minecraft.client.KeyMapping").resetMapping(); return "bound " + k[i].getName() + " to " + key;
  }
  return "no binding " + part;
}
"more loaded";
