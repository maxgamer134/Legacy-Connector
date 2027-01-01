// The End is unloaded as for a mod that asks for it, and right after the flush a chunk is wanted again whose unload was ordered, while world generation holds it.
// The claim is given back by a task of the level's own queue, which a server stuck in the unload queue never reaches. suite: stale-unload-dimension
if (tick == 0) {
  (function () {
    var end = server.getLevel(Java.type("net.minecraft.world.level.Level").END), Unloads = Java.type("org.kylebeep.legacyconnector.core.LevelUnloads"), made = false;
    function member(type, name) { var f = type.getDeclaredField(name); f.setAccessible(true); return f; }
    end.getChunk(0, 0);
    // posted at the end of ServerLevel.save: the first save of the unload is done, the emptying of the level comes next
    Java.type("net.neoforged.neoforge.common.NeoForge").EVENT_BUS.addListener(Java.type("net.neoforged.neoforge.event.level.LevelEvent$Save").class, function (event) {
      if (made || event.getLevel() != end) return;
      made = true;
      var source = end.getChunkSource(), map = source.chunkMap, L = Java.type("java.lang.Long"), key = L.valueOf(Java.type("net.minecraft.world.level.ChunkPos").asLong(0, 0));
      var MapType = Java.type("net.minecraft.server.level.ChunkMap").class, HolderType = Java.type("net.minecraft.server.level.ChunkHolder").class;
      var find = MapType.getDeclaredMethod("getUpdatingChunkIfPresent", L.TYPE); find.setAccessible(true);
      var holder = find.invoke(map, key);
      var main = member(Java.type("net.minecraft.server.level.ServerChunkCache").class, "mainThreadProcessor").get(source);
      var order = MapType.getDeclaredMethod("scheduleUnload", L.TYPE, HolderType); order.setAccessible(true);
      var pending = member(MapType, "pendingUnloads").get(map);
      pending.put(key, holder);        // as processUnloads orders it
      order.invoke(map, key, holder);
      pending.remove(key);             // as updateChunkScheduling takes it back
      holder.increaseGenerationRefCount();
      main.tell(new (Java.type("java.lang.Runnable"))({ run: function () { holder.decreaseGenerationRefCount(); log.info("STALE DIMENSION claim given back"); } }));
      log.info("STALE DIMENSION order set");
    });
    return "STALE DIMENSION answer " + Unloads.unload(end, true) + ", order made " + made;
  })();
} else "";
