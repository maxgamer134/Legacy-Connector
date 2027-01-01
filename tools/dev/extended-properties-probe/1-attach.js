var o = "";
if (L18) o += P("horse near", function () {
  var h = T("net.minecraft.world.entity.EntityType").HORSE.create(level); h.moveTo(8.5, 100, 8.5, 0, 0); h.setNoGravity(true); h.setNoAi(true); h.setPersistenceRequired(); level.addFreshEntity(h);
  var sp = realPlayer("Shearer"); sp.setPos(8.5, 100, 10.5); sp.setItemInHand(Hand.MAIN_HAND, new IS(MI.SHEARS));
  var s = "before=" + tol(h); var r = sp.interactOn(h, Hand.MAIN_HAND); s += " click=" + r + " after=" + tol(h) + " shearDamage=" + sp.getMainHandItem().getDamageValue() + " mounted=" + sp.isPassenger();
  var r2 = sp.interactOn(h, Hand.OFF_HAND); s += " offhand=" + r2 + " " + tol(h);
  var AABB = T("net.minecraft.world.phys.AABB"); s += " drops=" + level.getEntitiesOfClass(T("net.minecraft.world.entity.item.ItemEntity").class, new AABB(0, 90, 0, 20, 110, 20));
  nearId = h.getUUID(); shearer = sp; return s;
});
if (L18) o += P("horse far", function () {
  level.setChunkForced(200, 200, true); level.getChunk(200, 200);
  var h = T("net.minecraft.world.entity.EntityType").HORSE.create(level); h.moveTo(3208.5, 100, 3208.5, 0, 0); h.setNoGravity(true); h.setNoAi(true); h.setPersistenceRequired(); level.addFreshEntity(h);
  farH = h; farId = h.getUUID(); return "added " + tol(h);
});
o += P("player", function () { sp1 = realPlayer("Ext"); var s = "fresh: " + pstate(sp1); setAll(sp1); return s + "\n   set: " + pstate(sp1); });
o;
