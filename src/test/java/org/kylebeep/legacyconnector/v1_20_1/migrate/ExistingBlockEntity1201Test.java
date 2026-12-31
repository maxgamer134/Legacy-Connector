package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;

/** Forge's {@code getExistingBlockEntity}: what the chunk has, on every thread, without making or removing anything. */
class ExistingBlockEntity1201Test {
    private static final BlockPos AT = new BlockPos(3, 4, 5);

    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static LevelChunk chunk(Map<BlockPos, BlockEntity> has) throws ReflectiveOperationException {
        LevelChunk chunk = Allocated.of(LevelChunk.class);
        Allocated.set(chunk, ChunkAccess.class, "blockEntities", has);
        return chunk;
    }

    @Test
    void theChunksOwnMapAnswers() throws Exception {
        BlockEntity barrel = new BarrelBlockEntity(AT, Blocks.BARREL.defaultBlockState());
        LevelChunk chunk = chunk(new HashMap<>(Map.of(AT, barrel)));
        assertSame(barrel, Round4Compat.existingBlockEntity(chunk, AT));
        assertNull(Round4Compat.existingBlockEntity(chunk, AT.above()));
        barrel.setRemoved();
        assertSame(barrel, Round4Compat.existingBlockEntity(chunk, AT), "nothing is taken out of the chunk");
    }

    /** The light engine's thread asks for a block's light: the server's chunk source has no {@code getChunkNow} for it. */
    @Test
    void anotherThreadThanTheServersIsAnsweredToo() throws Exception {
        BlockEntity barrel = new BarrelBlockEntity(AT, Blocks.BARREL.defaultBlockState());
        LevelChunk chunk = chunk(new HashMap<>(Map.of(AT, barrel)));
        ServerChunkCache cache = Allocated.of(LitChunks.class);
        ((LitChunks) cache).chunk = chunk;
        var server = Allocated.of(net.minecraft.server.dedicated.DedicatedServer.class);
        Thread elsewhere = new Thread(() -> {});
        Allocated.set(server, net.minecraft.server.MinecraftServer.class, "serverThread", elsewhere);
        ServerLevel level = Allocated.of(ServerLevel.class);
        Allocated.set(level, ServerLevel.class, "server", server);
        Allocated.set(level, ServerLevel.class, "chunkSource", cache);
        assertSame(barrel, Round4Compat.existingBlockEntity(level, AT));
        ((LitChunks) cache).chunk = null;
        assertNull(Round4Compat.existingBlockEntity(level, AT), "no chunk is loaded for it");
    }

    private static final class LitChunks extends ServerChunkCache {
        LevelChunk chunk;

        private LitChunks() {
            super(null, null, null, null, null, null, 0, 0, false, null, null, null);
        }

        @Override
        public net.minecraft.world.level.chunk.LightChunk getChunkForLighting(int x, int z) {
            return x == 0 && z == 0 ? chunk : null;
        }
    }
}
