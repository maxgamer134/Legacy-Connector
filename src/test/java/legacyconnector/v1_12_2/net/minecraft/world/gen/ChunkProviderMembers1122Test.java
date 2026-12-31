package legacyconnector.v1_12_2.net.minecraft.world.gen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.WorldServer;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.IChunkLoader;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** The chunk provider a mod builds for a world of its own, and its loading with a callback. */
class ChunkProviderMembers1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static <T> T unused(Class<T> type) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (p, m, a) -> {
            throw new UnsupportedOperationException(m.getName());
        }));
    }

    @Test
    void theGivenLoaderAndGeneratorAreKept() throws Exception {
        var world = new WorldServer(BlocksLevel.of(Map.of()));
        var loader = unused(IChunkLoader.class);
        var generator = unused(IChunkGenerator.class);
        var provider = new ChunkProviderServer(world, loader, generator);

        assertSame(loader, provider.chunkLoader);
        assertSame(generator, ChunkProviderServer.mcc$get$chunkGenerator(provider));
        assertSame(world, ChunkProviderServer.mcc$get$world(provider));
    }

    private static final class Loading extends ChunkProviderServer {
        List<String> order;
        Chunk chunk;

        private Loading() {
            super((World) null);
        }

        @Override
        public Chunk loadChunk(int x, int z) {
            order.add("load " + x + " " + z);
            return chunk;
        }
    }

    /** The chunk is loaded, then the callback runs, once; the chunk is returned. */
    @Test
    void theCallbackRunsAfterTheLoad() throws Exception {
        var provider = Allocated.of(Loading.class);
        provider.order = new ArrayList<>();
        provider.chunk = Allocated.of(Chunk.class);

        assertSame(provider.chunk, provider.loadChunk(3, -4, () -> provider.order.add("then")));
        assertEquals(List.of("load 3 -4", "then"), provider.order);
    }
}
