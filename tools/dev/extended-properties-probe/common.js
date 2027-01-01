// Shared helpers for -PserverScript runs: prepend this file to a script (cat lib.js script.js > run.js).
function T(n) { return Java.type(n); }
function realPlayer(name) {
  var level = server.overworld();
  var GP = T("com.mojang.authlib.GameProfile");
  var UUID = T("java.util.UUID");
  var prof = new GP(UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes()), name);
  var CI = T("net.minecraft.server.level.ClientInformation");
  var SP = T("net.minecraft.server.level.ServerPlayer");
  var sp = new SP(server, level, prof, CI.createDefault());
  var Conn = T("net.minecraft.network.Connection");
  var PF = T("net.minecraft.network.protocol.PacketFlow");
  var conn = new Conn(PF.SERVERBOUND);
  var EC = T("io.netty.channel.embedded.EmbeddedChannel");
  var ch = new EC(conn);
  var CA = T("net.neoforged.neoforge.network.registration.ChannelAttributes");
  var RL = T("net.minecraft.resources.ResourceLocation");
  var ad = CA.getOrCreateAdHocChannels(conn);
  ["legacyconnector:legacy", "legacyconnector:legacy12", "legacyconnector:fml", "neoforge:advanced_open_screen", "neoforge:extended_server_data", "neoforge:advanced_add_entity", "pehkui:scale", "ebwizardry:main_channel"].forEach(function (n) { ad.add(RL.parse(n)); });
  var Cookie = T("net.minecraft.server.network.CommonListenerCookie");
  var cookie = new Cookie(prof, 0, CI.createDefault(), false);
  server.getPlayerList().placeNewPlayer(conn, sp, cookie);
  return sp;
}
function legacy(e) { return T("org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge").wrap(e); }
function lworld(level) { return T("legacyconnector.v1_7_10.net.minecraft.world.World").mcc$wrap(level); }
function P(label, fn) {
  try { var r = fn(); return label + ": " + (r === undefined ? "ok" : r) + "\n"; }
  catch (e) {
    var s = "";
    try { var je = e.getStackTrace ? e : (e.javaException ? e.javaException : null); if (je) { var st = je.getStackTrace(); for (var i = 0; i < st.length && i < 7; i++) s += "\n      at " + st[i]; } } catch (x) {}
    return label + ": EXC " + e + s + "\n";
  }
}
// lane: "18" or "17"
var L18 = LANE == "18";
var BRG = L18 ? T("org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122") : T("org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge");
var CL = T("java.lang.Thread").currentThread().getContextClassLoader(), JC = T("java.lang.Class");
var level = server.overworld(), Hand = T("net.minecraft.world.InteractionHand"), IS = T("net.minecraft.world.item.ItemStack"), MI = T("net.minecraft.world.item.Items");
var RR = T("net.minecraft.world.entity.Entity.RemovalReason"), EID = "paintthis:horse_shearability";
function fld(o, n) { for (var c = o.getClass(); c != null; c = c.getSuperclass()) { try { var f = c.getDeclaredField(n); f.setAccessible(true); return f; } catch (e) {} } throw "no field " + n; }
function gf(o, n) { return fld(o, n).get(o); }
function props(e, id) { return BRG.wrap(e).getExtendedProperties(id); }
function tol(h) { var p = props(h, EID); return p == null ? "NONE" : gf(p, "tolerance") + "@" + gf(p, "lastBotheredTime"); }
function pstate(sp) {
  var v = BRG.wrap(sp), pr = v.getExtendedProperties("McJtyLibPreferencesProperties").getPreferencesProperties();
  var s = "buff=" + pr.getBuffX() + "," + pr.getBuffY() + " initEntityIsView=" + (gf(pr, "entity") === v);
  if (L18) {
    var fav = v.getExtendedProperties("RFToolsPlayerProperties").getFavoriteDestinationsProperties();
    s += " favourites=" + gf(fav, "favoriteDestinations").size();
    var sd = T("lucraft.mods.lucraftcore.entity.SuperpowerPlayerData").get(v), pw = sd == null ? null : sd.getSuperpower();
    s += " power=" + (sd == null ? "NODATA" : pw == null ? "none" : pw.getUnlocalizedName());
  }
  return s;
}
function setAll(sp) {
  var v = BRG.wrap(sp);
  v.getExtendedProperties("McJtyLibPreferencesProperties").getPreferencesProperties().setBuffXY(37, 41);
  if (L18) {
    var GC = T("mcjty.lib.varia.GlobalCoordinate"), BP = T("legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos");
    v.getExtendedProperties("RFToolsPlayerProperties").getFavoriteDestinationsProperties().setDestinationFavorite(new GC(new BP(1, 2, 3), 0), true);
    var list = T("lucraft.mods.lucraftcore.superpower.SuperpowerHandler"), power = gf0(T("lucraft.mods.heroes.speedsterheroes.SpeedsterHeroes"));
    T("lucraft.mods.lucraftcore.entity.SuperpowerPlayerData").get(v).setSuperpower(power);
  }
}
function gf0(type) { var fs = type.class.getDeclaredFields(); for (var i = 0; i < fs.length; i++) if (T("lucraft.mods.lucraftcore.superpower.Superpower").class.isAssignableFrom(fs[i].getType())) { fs[i].setAccessible(true); return fs[i].get(null); } throw "no power field"; }
