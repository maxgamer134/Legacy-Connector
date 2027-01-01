// Legacy chunk loaders keep a level ticking with no player in it (issue #501). 1.12.2 ForgeChunkManager through the shim, no player.
// Run: ./gradlew runServerSubTest -PsubTestDir=run-subtest -PserverTickScript=<abs path of this file> -PserverTickScriptFrom=1 -PautostopTicks=1500
// (Sync + iChunUtil in run-subtest/mods/1.12.2 for the restart part; run twice, the second run finds run-subtest/chunktest.phase1 and checks the restored ticket).
// The overworld has no player: NeoForge stops ticking a level 300 ticks after its last player left unless it has forced chunks.
var CFM = Java.type('legacyconnector.v1_12_2.net.minecraftforge.common.ForgeChunkManager');
var WB = Java.type('org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122');
var LPos = Java.type('legacyconnector.v1_12_2.net.minecraft.util.math.ChunkPos');
var BlockPos = Java.type('net.minecraft.core.BlockPos');
var Blocks = Java.type('net.minecraft.world.level.block.Blocks');
var TicketType = Java.type('net.minecraft.server.level.TicketType');
var MCChunkPos = Java.type('net.minecraft.world.level.ChunkPos');
var FCM = Java.type('net.neoforged.neoforge.common.world.chunk.ForcedChunkManager');
var Files = Java.type('java.nio.file.Files');
var Paths = Java.type('java.nio.file.Paths');
var PHASE1 = Paths.get('chunktest.phase1');
var T = typeof T === 'undefined' ? {} : T;
function out(s) { log.info('CHUNKTEST ' + s); }
function ow() { return server.overworld(); }
function emptyTime(level) { var f = level.getClass().getDeclaredField('emptyTime'); f.setAccessible(true); return f.get(level); }
function placeFurnace(level, x, y, z) {
    var pos = new BlockPos(x, y, z);
    level.setBlock(pos, Blocks.FURNACE.defaultBlockState(), 3);
    var be = level.getBlockEntity(pos);
    var tag = be.saveWithoutMetadata(level.registryAccess());
    tag.putShort('BurnTime', 3000);
    be.loadWithComponents(tag, level.registryAccess());
    return pos;
}
function lit(level, pos) { var be = level.getBlockEntity(pos); return be == null ? -1 : be.saveWithoutMetadata(level.registryAccess()).getShort('BurnTime'); }
function loaded(level, cx, cz) { return level.getChunkSource().getChunkNow(cx, cz) != null; }
function ticket(mod, type) { return CFM.requestTicket(mod, WB.wrap(ow()), type || CFM.Type.NORMAL); }
function expect(name, cond, detail) { out((cond ? 'PASS ' : 'FAIL ') + name + (detail === undefined ? '' : ' (' + detail + ')')); }
var phase2 = Files.exists(PHASE1);

if (phase2) {
    if (tick == 20) {
        var level = ow();
        var held = CFM.getPersistentChunksFor(WB.wrap(level));
        out('phase 2: persistent chunks ' + held.keySet() + ' hasForcedChunks=' + FCM.hasForcedChunks(level));
    }
    if (tick == 650) server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), 'forceload remove all');
    if (tick == 700) {
        var level = ow();
        var held = CFM.getPersistentChunksFor(WB.wrap(level));
        var has43 = false;
        var it = held.keySet().iterator();
        while (it.hasNext()) { var c = it.next(); if (c.x == 43 && c.z == 43) has43 = true; }
        expect('restored ticket still forces chunk 43,43 after restart', has43 && loaded(level, 43, 43));
        expect('level has forced chunks after restart', FCM.hasForcedChunks(level));
        expect('overworld kept ticking (emptyTime < 300)', emptyTime(level) < 300, emptyTime(level));
        var t2 = held.get(new LPos(43, 43)).iterator();
        if (t2.hasNext()) { var tk = t2.next(); expect('ticket mod data restored', tk.getModData().getInteger('shellY') == 70, tk.getModData().toString()); CFM.releaseTicket(tk); }
    }
    if (tick == 720) {
        var level = ow();
        expect('release clears the native forced chunk', !FCM.hasForcedChunks(level));
        Files.delete(PHASE1);
    }
} else {
    var level = ow();
    if (tick == 5) {
        // the old shim's way: a private region ticket, which the level's "has forced chunks" check does not count
        level.getChunkSource().addRegionTicket(TicketType.FORCED, new MCChunkPos(40, 40), 2, new MCChunkPos(40, 40), true);
    }
    if (tick == 10) { T.fA = placeFurnace(level, 40 * 16 + 8, 70, 40 * 16 + 8); T.litA0 = lit(level, T.fA); }
    if (tick == 420) {
        T.litA1 = lit(level, T.fA);
        out('baseline (private region ticket): emptyTime=' + emptyTime(level) + ' hasForcedChunks=' + FCM.hasForcedChunks(level) + ' furnace burned ' + (T.litA0 - T.litA1) + ' of 410 ticks');
        expect('baseline: level idles with only a private ticket', emptyTime(level) > 300 && (T.litA0 - T.litA1) < 330);
        level.getChunkSource().removeRegionTicket(TicketType.FORCED, new MCChunkPos(40, 40), 2, new MCChunkPos(40, 40), true);
    }
    if (tick == 430) {
        T.t1 = ticket('chunktest');
        CFM.forceChunk(T.t1, new LPos(41, 41));
    }
    if (tick == 450) {
        expect('forced chunk 41,41 loaded', loaded(level, 41, 41));
        expect('level counts as having forced chunks', FCM.hasForcedChunks(level));
        T.fB = placeFurnace(level, 41 * 16 + 8, 70, 41 * 16 + 8); T.litB0 = lit(level, T.fB);
    }
    if (tick == 900) {
        T.litB1 = lit(level, T.fB);
        expect('forced chunk ticks its block entity with no player (idle level kept alive)', T.litB0 - T.litB1 >= 400, 'burned ' + (T.litB0 - T.litB1) + ' of 450 ticks, emptyTime=' + emptyTime(level));
        expect('overworld emptyTime stays low', emptyTime(level) < 300, emptyTime(level));
        T.t2 = ticket('chunktest2');
        CFM.forceChunk(T.t2, new LPos(41, 41));
        CFM.unforceChunk(T.t1, new LPos(41, 41));
    }
    if (tick == 920) {
        expect('chunk held by a second ticket stays forced after the first unforces it', loaded(level, 41, 41) && FCM.hasForcedChunks(level));
        T.litB2 = lit(level, T.fB);
    }
    if (tick == 960) {
        expect('...and keeps ticking', T.litB2 - lit(level, T.fB) >= 35, T.litB2 - lit(level, T.fB));
        CFM.releaseTicket(T.t2);
    }
    if (tick == 970) {
        expect('after the last ticket is released nothing is forced', !FCM.hasForcedChunks(level));
        out('permanent chunks: ' + CFM.getPersistentChunksFor(WB.wrap(level)).size());
    }
    if (tick == 1300) {
        expect('level idles again once no ticket is left', emptyTime(level) > 300, emptyTime(level));
        // a Sync-style ticket that must survive the restart: tile of mod "sync" in chunk 43,43 (the mod's own loading callback keeps it)
        T.cp = new BlockPos(43 * 16 + 8, 70, 43 * 16 + 8);
        level.getChunk(43, 43);
        var blk = Java.type('net.minecraft.core.registries.BuiltInRegistries').BLOCK.get(Java.type('net.minecraft.resources.ResourceLocation').parse('sync:block_multi'));
        out('sync block: ' + blk);
        level.setBlock(T.cp, blk.defaultBlockState(), 3);
        T.t3 = ticket('sync');
        if (T.t3 != null) {
            T.t3.getModData().setInteger('shellX', T.cp.getX());
            T.t3.getModData().setInteger('shellY', T.cp.getY());
            T.t3.getModData().setInteger('shellZ', T.cp.getZ());
            CFM.forceChunk(T.t3, new LPos(43, 43));
        }
        out('ticket for restart: ' + T.t3 + ' tile=' + level.getBlockEntity(T.cp) + ' state=' + level.getBlockState(T.cp));
    }
    // a player's /forceload and legacy tickets do not touch each other
    if (tick == 1310) {
        level.setChunkForced(45, 45, true);
        T.t4 = ticket('chunktest');
        CFM.forceChunk(T.t4, new LPos(45, 45));
        T.t5 = ticket('chunktest');
        CFM.forceChunk(T.t5, new LPos(47, 47));
        level.setChunkForced(47, 47, true);
    }
    if (tick == 1330) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), 'forceload remove all');
    }
    if (tick == 1340) {
        expect('/forceload remove all leaves the legacy tickets forcing 45,45 and 47,47 and 43,43', loaded(level, 45, 45) && loaded(level, 47, 47) && loaded(level, 43, 43) && FCM.hasForcedChunks(level) && level.getForcedChunks().isEmpty());
        level.setChunkForced(45, 45, true);
        level.setChunkForced(47, 47, true);
        CFM.releaseTicket(T.t4);
        CFM.releaseTicket(T.t5);
    }
    if (tick == 1350) {
        expect('releasing legacy tickets leaves the player\'s /forceload chunks', level.getForcedChunks().contains(new MCChunkPos(45, 45).toLong()) && level.getForcedChunks().contains(new MCChunkPos(47, 47).toLong()));
        level.setChunkForced(45, 45, false);
        level.setChunkForced(47, 47, false);
    }
    if (tick == 1400) {
        expect('restart ticket forces chunk 43,43', loaded(level, 43, 43) && FCM.hasForcedChunks(level));
        Files.createFile(PHASE1);
    }
}
