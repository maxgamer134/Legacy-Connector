// A player mounts a mob with a right click, rides it, gets off, hits it and mounts again on a dedicated server, so the mod's tick handlers for a rider run there
// (#724: one asked for the player's keys, which only a client has). MOB is the entity id. One line:
// SERVERSCRIPT: RIDE mounted <by click> of 2, ridden <ticks>, hits <n>, hurt <true|false>, still ticking <true|false>.
var MOB = "sonicraft:wingtail";
if (tick == 0) {
  var level = server.overworld(), at = level.getSharedSpawnPos();
  var type = T("net.minecraft.core.registries.BuiltInRegistries").ENTITY_TYPE.get(T("net.minecraft.resources.ResourceLocation").parse(MOB));
  // the player's connection takes what any installed mod sends
  var table = T("net.neoforged.neoforge.network.registration.NetworkRegistry").class.getDeclaredField("PAYLOAD_REGISTRATIONS");
  table.setAccessible(true);
  EXTRA_CH = [];
  table.get(null).values().forEach(function (phase) { phase.keySet().forEach(function (id) { EXTRA_CH.push(String(id)); }); });
  G = { sp: realPlayer("Rider"), mob: type.create(level), clicks: 0, ridden: 0, hits: 0, hurt: false, last: 0 };
  G.id = String(T("net.minecraft.world.entity.EntityType").getKey(G.mob.getType()));
  G.sp.setInvulnerable(true);
  G.mob.setPersistenceRequired();
  G.mob.setPos(at.getX() + 0.5, at.getY() + 2, at.getZ() + 0.5);
  level.addFreshEntity(G.mob);
}
if (tick == 20 || tick == 200) {
  G.sp.setPos(G.mob.getX() + 1, G.mob.getY(), G.mob.getZ());
  var answer = G.sp.interactOn(G.mob, T("net.minecraft.world.InteractionHand").MAIN_HAND);
  if (G.sp.getVehicle() === G.mob) G.clicks++;
  else log.info("SERVERSCRIPT: the click did not mount (" + answer + "); mounted by the game: " + G.sp.startRiding(G.mob, true));
}
if (tick > 20 && tick < 300 && G.sp.getVehicle() === G.mob) G.ridden++;
if (tick == 120) G.sp.stopRiding();
if (tick >= 130 && tick <= 170 && tick % 20 == 10) {
  var before = G.mob.getHealth();
  G.sp.setPos(G.mob.getX() + 1, G.mob.getY(), G.mob.getZ());
  G.sp.attack(G.mob);
  G.hits++;
  if (G.mob.getHealth() < before) G.hurt = true;
}
if (tick == 300) G.last = G.mob.tickCount;
if (tick == 340) {
  log.info("SERVERSCRIPT: RIDE " + G.id + " mounted " + G.clicks + " of 2, ridden " + G.ridden + ", hits " + G.hits + ", hurt " + G.hurt + ", still ticking "
      + (!G.mob.isRemoved() && G.mob.tickCount > G.last + 20));
}
undefined; // the value of the last line would be logged on every tick
