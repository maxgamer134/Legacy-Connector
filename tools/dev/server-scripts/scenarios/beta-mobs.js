// Every living kind the Beta 1.7.3 mods register, one of each in a pen of its own (grass, half of it a pool): does it appear, does it live, is it there after a restart.
// First launch: each kind is made the way a spawn egg makes it, watched for 30 seconds, then written to <world>/beta-mobs.txt with its UUID, health and texture and
// the world is saved. Second launch with the same world: the same UUID has to be there as the same original class with the same health, and is watched again.
//   BETA MOB <id> <original class>: ticks n, walked n.n blocks, up n.n, turned yes|no, alive yes|no, reach n.n (how far from its start)
//   BETA MOB BROKEN <id>: ...        it could not be made, does not tick or is gone while watched
//   BETA MOB NOT HOSTED <class>      the mod registers it, the layer has no body for it (its reason is an earlier line of the log)
//   BETA MOB REOPENED <id>: the same | BETA MOB LOST <id>: ...
// A kind that stands still is no fault by itself: some of the originals do. Nothing hunts here: the player who keeps the world awake is in spectator mode.
// The mobs cannot be hurt and are marked persistent. It is night all the time: Mo' Creatures' cave ogre and flame wraith lose health in bright daylight by their own
// tick, and its werewolf changes shape with the day. Only water creatures get a pool: the Aether's swets dissolve in water. Natural spawning is not covered.
// The Aether's swets have a pen far from the others: a swet catches any other mob that touches it, hops three times and dissolves (EntitySwet), and the valkyrie
// teleports 12 to 23 blocks at will, over the walls. A mob that is gone is reported with the last one it carried.
//   BETA MOB SHORT <id>: ...        a kind the mod only makes as a shot or helper with an owner or a target; alone it ends by its own rule (read in the mod's classes)
if (typeof BM === "undefined") {
  var S = "org.kylebeep.legacyconnector.vb1_7_3.", Files = Java.type("java.nio.file.Files"), LR = Java.type("net.minecraft.world.level.storage.LevelResource");
  var BPos = Java.type("net.minecraft.core.BlockPos"), Blk = Java.type("net.minecraft.world.level.block.Blocks"), Living = Java.type("legacyconnector.vb1_7_3.net.minecraft.entity.LivingEntity");
  var Reg = Java.type("net.minecraft.core.registries.BuiltInRegistries").ENTITY_TYPE, UUIDs = Java.type("java.util.UUID"), Water = Java.type("legacyconnector.vb1_7_3.net.minecraft.entity.WaterCreatureEntity");
  BM = { X: 3200, Y: 100, Z: 3200, STEP: 20, ROW: 8, WATCH: 600, START: 200, mobs: [], level: server.overworld(), phase: "wait", since: 0 };
  // the mod's own soil where a kind dies on any other (EntityAechorPlant's tick), as block path
  BM.SOIL = { "b173_aether:aechorplant": /^aether.*:.*grass$|^b173_aether:.*grass$/ };
  BM.SHOTS = { "b173_aether:firo_ball": "a shot, ends after 300 ticks", "b173_aether:homeshot": "a shot, ends without a target", "b173_aether:mini_cloud": "a helper, ends without its owner" };
  BM.APART = { "b173_aether:swets": [-160, 0] }; // offset of the pen from the first one
  BM.file = server.getWorldPath(LR.ROOT).resolve("beta-mobs.txt");
  BM.again = Files.exists(BM.file);
  BM.put = function (x, y, z, block) { BM.level.setBlock(new BPos(x, y, z), block.defaultBlockState(), 2); };
  BM.at = function (i) { var a = BM.APART[BM.list[i].id]; return a ? [BM.X + a[0], BM.Z + a[1]] : [BM.X + (i % BM.ROW) * BM.STEP, BM.Z + Math.floor(i / BM.ROW) * BM.STEP]; };
  BM.kinds = function () {
    var out = [], body = {};
    [Java.type(S + "MobsB173").all(), Java.type(S + "AnimalsB173").all()].forEach(function (all) {
      for (var it = all.iterator(); it.hasNext();) { var i = it.next(), c = i.registration().type(); body[c.getName()] = true; out.push({ id: "" + Reg.getKey(i.type()), type: i.type(), name: "" + c.getSimpleName(), wet: Water.class.isAssignableFrom(c) }); }
    });
    var hosted = out.length, refused = 0;
    for (var it = Java.type(S + "ContentB173").entities().iterator(); it.hasNext();) {
      var c = it.next().type();
      if (Living.class.isAssignableFrom(c) && !body[c.getName()]) { body[c.getName()] = true; refused++; log.warn("BETA MOB NOT HOSTED " + c.getName()); }
    }
    log.info("BETA MOBS: " + hosted + " kinds hosted, " + refused + " registered ones not");
    out.sort(function (a, b) { return a.id < b.id ? -1 : 1; });
    return out;
  };
  BM.load = function (n) {
    var CP = Java.type("net.minecraft.world.level.ChunkPos");
    for (var x = (BM.X >> 4) - 1; x <= (BM.X + BM.ROW * BM.STEP >> 4) + 1; x++) for (var z = (BM.Z >> 4) - 1; z <= (BM.Z + Math.ceil(n / BM.ROW) * BM.STEP >> 4) + 1; z++) BM.level.setChunkForced(x, z, true);
    BM.list.forEach(function (m) {
      var a = BM.APART[m.id];
      if (a) for (var x = (BM.X + a[0] >> 4) - 1; x <= (BM.X + a[0] >> 4) + 1; x++) for (var z = (BM.Z + a[1] >> 4) - 1; z <= (BM.Z + a[1] >> 4) + 1; z++) BM.level.setChunkForced(x, z, true);
    });
  };
  BM.pen = function (i) {
    var p = BM.at(i);
    for (var x = -8; x <= 8; x++) for (var z = -8; z <= 8; z++) for (var y = -3; y <= 9; y++) {
      var edge = Math.abs(x) == 8 || Math.abs(z) == 8;
      BM.put(p[0] + x, BM.Y + y, p[1] + z, edge || y == 9 || y == -3 ? Blk.BARRIER : y >= 0 ? Blk.AIR : z > 0 && BM.list[i].wet ? Blk.WATER : y == -1 ? Blk.GRASS_BLOCK : Blk.DIRT);
    }
    var soil = BM.SOIL[BM.list[i].id], Blocks = Java.type("net.minecraft.core.registries.BuiltInRegistries").BLOCK;
    if (!soil) return;
    var found = Java.from(Blocks.keySet().stream().toList()).filter(function (k) { return soil.test("" + k); });
    log.info("BETA SOIL " + BM.list[i].id + ": " + found);
    if (found.length) for (var x = -7; x <= 7; x++) for (var z = -7; z <= 7; z++) BM.put(p[0] + x, BM.Y - 1, p[1] + z, Blocks.get(found[0]));
  };
  BM.watch = function (m) {
    m.x = m.x0 = m.e.getX(); m.y = m.e.getY(); m.z = m.z0 = m.e.getZ(); m.t0 = m.e.tickCount; m.yaw = m.e.getYRot(); m.walk = m.up = m.reach = 0; m.turned = false; m.gone = null; m.carried = "";
  };
  BM.step = function (m) {
    if (!m.e || m.gone) return;
    if (m.e.isRemoved() || !m.e.isAlive()) { m.gone = "after " + (tick - BM.since) + " ticks, " + m.e.getRemovalReason() + ", health " + m.e.getHealth() + (m.carried || ", carried nobody"); return; }
    var rider = m.e.legacy().passenger;
    if (rider != null) m.carried = ", last carried " + rider.getClass().getSimpleName() + " at tick " + (tick - BM.since);
    var dx = m.e.getX() - m.x, dz = m.e.getZ() - m.z;
    m.walk += Math.sqrt(dx * dx + dz * dz); m.up += Math.abs(m.e.getY() - m.y); m.x += dx; m.z += dz; m.y = m.e.getY();
    m.reach = Math.max(m.reach, Math.sqrt(Math.pow(m.x - m.x0, 2) + Math.pow(m.z - m.z0, 2)));
    if (Math.abs(m.e.getYRot() - m.yaw) > 1) m.turned = true;
  };
  BM.report = function (m) {
    var ticks = m.e ? m.e.tickCount - m.t0 : 0, r = function (v) { return (Math.round(v * 10) / 10).toFixed(1); };
    if (m.gone && BM.SHOTS[m.id]) return log.info("BETA MOB SHORT " + m.id + ": " + BM.SHOTS[m.id] + "; gone " + m.gone);
    if (m.gone || ticks < BM.WATCH / 2) return log.error("BETA MOB BROKEN " + m.id + ": " + (m.gone ? "gone " + m.gone : ticks + " ticks in " + BM.WATCH));
    log.info("BETA MOB " + m.id + " " + m.name + ": ticks " + ticks + ", walked " + r(m.walk) + " blocks, up " + r(m.up) + ", turned " + (m.turned ? "yes" : "no") + ", alive yes, reach " + r(m.reach));
  };
  BM.look = function (e) { return [e.getUUID(), Reg.getKey(e.getType()), e.legacy().getClass().getName(), e.getHealth(), e.texturePath()].join("\t"); };
  BM.end = function () { log.info("BETA MOBS DONE " + (BM.again ? "second launch" : "first launch")); BM.phase = "end"; BM.level.setDayTime(1000); server.halt(false); }; // by day: the layer's own Beta test at the next start asks for a lit spawn place
}
if (BM.phase == "wait" && tick >= BM.START) {
  BM.list = BM.kinds(); BM.load(BM.list.length);
  BM.player = realPlayer("watcher"); BM.player.setGameMode(Java.type("net.minecraft.world.level.GameType").SPECTATOR);
  BM.player.teleportTo(BM.level, BM.X + BM.ROW * BM.STEP / 2, BM.Y + 20, BM.Z + 40, 0, 0); BM.level.getChunkSource().move(BM.player);
  BM.level.setDayTime(18000); BM.level.getGameRules().getRule(Java.type("net.minecraft.world.level.GameRules").RULE_DAYLIGHT).set(false, server);
  if (!BM.again) for (var i = 0; i < BM.list.length; i++) BM.pen(i);
  BM.phase = "settle"; BM.since = tick;
} else if (BM.phase == "settle" && tick >= BM.since + 100) {
  if (!BM.again) BM.list.forEach(function (m, i) {
    BM.mobs.push(m);
    try {
      var p = BM.at(i); m.e = m.type.create(BM.level);
      if (m.e == null) { m.gone = "at once: nothing was made"; return; }
      m.e.moveTo(p[0] + 0.5, m.wet ? BM.Y - 1.5 : BM.Y, p[1] + (m.wet ? 4.5 : -3.5), 0, 0); m.e.setInvulnerable(true); m.e.setPersistenceRequired();
      if (!BM.level.addFreshEntity(m.e)) { m.gone = "at once: the world did not take it"; return; }
      BM.watch(m);
    } catch (x) { m.gone = "at once: " + x; m.e = null; }
  });
  else Java.from(Files.readAllLines(BM.file)).forEach(function (line) {
    var was = line.split("\t"), e = BM.level.getEntity(UUIDs.fromString(was[0])), m = { id: was[1], name: was[2].substring(was[2].lastIndexOf(".") + 1), e: e };
    if (e == null) { log.error("BETA MOB LOST " + was[1] + ": no entity " + was[0]); return; }
    var now = BM.look(e);
    if (now == line) log.info("BETA MOB REOPENED " + was[1] + ": the same"); else log.error("BETA MOB LOST " + was[1] + ": was " + line.replace(/\t/g, " ") + " | now " + now.replace(/\t/g, " "));
    BM.mobs.push(m); BM.watch(m);
  });
  BM.phase = "watch"; BM.since = tick;
} else if (BM.phase == "watch") {
  BM.mobs.forEach(BM.step);
  if (tick >= BM.since + BM.WATCH) {
    BM.mobs.forEach(BM.report);
    if (!BM.again) {
      var there = BM.mobs.filter(function (m) { return m.e && !m.gone; }).map(function (m) { return BM.look(m.e); });
      Files.writeString(BM.file, there.join("\n")); server.saveEverything(false, true, true);
    }
    BM.end();
  }
}
