// A chunk is wanted again after its unload was ordered, world generation still holds it, and the server stops: the state of the endless "Saving world".
// The state is made in ServerStoppingEvent, the last thing before the stop, so no tick of the running game sees it (C2ME lets a tick empty the queue 2^31
// times over). The claim is given back by a task of the level's own queue, which a server stuck in the unload queue never reaches. suite: stale-unload-stop
if (tick == 0) {
  (function () {
    function member(type, name) { var f = type.getDeclaredField(name); f.setAccessible(true); return f; }
    Java.type("net.neoforged.neoforge.common.NeoForge").EVENT_BUS.addListener(Java.type("net.neoforged.neoforge.event.server.ServerStoppingEvent").class, function (event) {
      var level = server.overworld(), source = level.getChunkSource(), map = source.chunkMap, L = Java.type("java.lang.Long"), CP = Java.type("net.minecraft.world.level.ChunkPos");
      var MapType = Java.type("net.minecraft.server.level.ChunkMap").class, HolderType = Java.type("net.minecraft.server.level.ChunkHolder").class;
      var pos = new CP(level.getSharedSpawnPos()), key = L.valueOf(pos.toLong());
      level.getChunk(pos.x, pos.z);
      var find = MapType.getDeclaredMethod("getUpdatingChunkIfPresent", L.TYPE); find.setAccessible(true);
      var holder = find.invoke(map, key);
      var main = member(Java.type("net.minecraft.server.level.ServerChunkCache").class, "mainThreadProcessor").get(source);
      var order = MapType.getDeclaredMethod("scheduleUnload", L.TYPE, HolderType); order.setAccessible(true);
      var pending = member(MapType, "pendingUnloads").get(map);
      pending.put(key, holder);        // as processUnloads orders it
      order.invoke(map, key, holder);
      pending.remove(key);             // as updateChunkScheduling takes it back
      holder.increaseGenerationRefCount();
      main.tell(new (Java.type("java.lang.Runnable"))({ run: function () { holder.decreaseGenerationRefCount(); log.info("STALE UNLOAD claim given back"); } }));
      log.info("STALE UNLOAD order set at " + pos);
    });
  })();
  "STALE UNLOAD waits for the stop";
} else "";
