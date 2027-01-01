package org.kylebeep.legacyconnector.mixinplugin.late;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.ReadChunk;
import org.kylebeep.legacyconnector.SavedLand;

/** The game reads a saved chunk while a listener throws, and saves it again; prints what became of the land and of the mod's data. Argument: whose listener it is. */
public final class ChunkReadGuardRun {
    private ChunkReadGuardRun() {}

    public static void main(String[] args) throws Exception {
        GameForTests.entities();
        NeoForge.EVENT_BUS.start();
        var level = SavedLand.level();
        var source = ReadChunk.of(level);
        var land = new LevelChunk(level, new ChunkPos(ReadChunk.X, ReadChunk.Z), UpgradeData.EMPTY, new LevelChunkTicks<>(), new LevelChunkTicks<>(), 0L, null, null, null);
        land.getSection(land.getSectionIndex(30)).setBlockState(3, 14, 5, Blocks.STONE.defaultBlockState(), false);
        CompoundTag saved = ChunkSerializer.write(level, land).copy();
        saved.putInt("pipes", 5);
        NeoForge.EVENT_BUS.addListener(ChunkDataEvent.Load.class, e -> {
            e.getData().getInt("pipes");
            var thrown = new IllegalStateException("cannot read");
            var trace = new java.util.ArrayList<>(java.util.List.of(thrown.getStackTrace()));
            trace.add(0, new StackTraceElement("TRANSFORMER", args[0], "1", "mod.Listener", "onLoad", "Listener.java", 1));
            thrown.setStackTrace(trace.toArray(StackTraceElement[]::new));
            throw thrown;
        });
        int[] next = {0};
        NeoForge.EVENT_BUS.addListener(ChunkDataEvent.Load.class, e -> next[0]++);
        String out;
        try {
            LevelChunk chunk = source.isReadFrom(saved.copy());
            int later = LaterPosts.WAITING.size();
            for (Runnable post; (post = LaterPosts.WAITING.poll()) != null; ) post.run();
            CompoundTag again = ChunkSerializer.write(level, chunk).copy();
            NeoForge.EVENT_BUS.post(new ChunkDataEvent.Save(chunk, level, again));
            out = "later=" + later + " next=" + next[0] + " land=" + again.get("sections").equals(saved.get("sections")) + " pipes=" + again.getInt("pipes");
        } catch (Throwable e) {
            out = e.getClass().getSimpleName() + " " + e.getMessage();
        }
        System.out.println("read " + out);
        System.exit(0);
    }
}
