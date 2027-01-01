// /save-all flush while the unload order of a chunk that is wanted again is still queued and world generation holds that chunk (see stale-unload-stop.js).
// The chunk is one at the edge of the loaded area: the flush waits for chunks a player could reach before it comes to the queue. suite: stale-unload-flush
if (tick == 0) {
  (function () {
    var level = server.overworld(), source = level.getChunkSource(), map = source.chunkMap, L = Java.type("java.lang.Long"), CP = Java.type("net.minecraft.world.level.ChunkPos");
    function member(type, name) { var f = type.getDeclaredField(name); f.setAccessible(true); return f; }
    var MapType = Java.type("net.minecraft.server.level.ChunkMap").class, HolderType = Java.type("net.minecraft.server.level.ChunkHolder").class;
    var find = MapType.getDeclaredMethod("getUpdatingChunkIfPresent", L.TYPE); find.setAccessible(true);
    var c = new CP(level.getSharedSpawnPos()), holder = null, key = null;
    level.getChunk(c.x, c.z);
    for (var d = 1; d < 40 && holder == null; d++) {
      var k = L.valueOf(CP.asLong(c.x + d, c.z)), h = find.invoke(map, k);
      if (h != null && !h.wasAccessibleSinceLastSave()) { holder = h; key = k; }
    }
    if (holder == null) return "STALE FLUSH no chunk at the edge";
    var main = member(Java.type("net.minecraft.server.level.ServerChunkCache").class, "mainThreadProcessor").get(source);
    var order = MapType.getDeclaredMethod("scheduleUnload", L.TYPE, HolderType); order.setAccessible(true);
    var pending = member(MapType, "pendingUnloads").get(map);
    pending.put(key, holder);
    order.invoke(map, key, holder);
    pending.remove(key);
    holder.increaseGenerationRefCount();
    main.tell(new (Java.type("java.lang.Runnable"))({ run: function () { holder.decreaseGenerationRefCount(); log.info("STALE FLUSH claim given back"); } }));
    log.info("STALE FLUSH order set at " + holder.getPos());
    server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "save-all flush");
    return "STALE FLUSH command came back, claims " + holder.getGenerationRefCount();
  })();
} else "";
