package legacyconnector.v1_12_2.net.minecraft.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.advancements.AdvancementManager;
import legacyconnector.v1_12_2.net.minecraft.server.FakeRunningServer1122;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.IProgressUpdate;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTableManager;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_12_2.net.minecraftforge.event.AttachCapabilitiesEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.core.RegistryAccess;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/** Members of 1.12.2's server world that mods read or call. */
class ServerWorldMembers1122Test {
    @TempDir
    Path dir;

    /** Reading a file queues a clean-up of the folder too: it fails once the folder is gone, in whichever test waits for the IO worker next. */
    @AfterEach
    void finishFileWork() {
        net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static WorldServer loaded(ServerLevel level) {
        return (WorldServer) WorldBridge1122.wrap(level);
    }

    @Test
    void theAdvancementManagerIsTheServersOne() throws Exception {
        var world = loaded(BlocksLevel.of(Map.of()));
        assertSame(AdvancementManager.INSTANCE, world.getAdvancementManager());
        var field = World.class.getDeclaredField("advancementManager");
        field.setAccessible(true);
        assertSame(AdvancementManager.INSTANCE, field.get(world));
    }

    @Test
    void theWorldHasTheServersLootTables() throws Exception {
        try (var server = new FakeRunningServer1122()) {
            var world = loaded(BlocksLevel.of(Map.of()));
            assertNotNull(world.lootTable);
            assertSame(LootTableManager.mcc$loading(), world.lootTable);
        }
    }

    @Test
    void thePlayerChunkMapIsOnePerWorld() throws Exception {
        var world = loaded(BlocksLevel.of(Map.of()));
        var map = WorldServer.mcc$get$playerChunkMap(world);
        assertNotNull(map);
        assertSame(map, WorldServer.mcc$get$playerChunkMap(world));
        assertSame(map, world.getPlayerChunkMap());
    }

    /** 1.12 sets the count of ticks without players back to 0. */
    @Test
    void theEmptyWorldCountIsReset() throws Exception {
        var level = BlocksLevel.of(Map.of());
        Allocated.set(level, ServerLevel.class, "emptyTime", 250);
        loaded(level).resetUpdateEntityTick();
        var field = ServerLevel.class.getDeclaredField("emptyTime");
        field.setAccessible(true);
        assertEquals(0, field.getInt(level));
    }

    /** 1.12 reports "Saving level" before the level data and "Saving chunks" before the chunks to the given progress. */
    @Test
    void savingReportsToTheProgress() throws Exception {
        var said = new ArrayList<String>();
        var progress = new IProgressUpdate() {
            @Override
            public void displaySavingString(String message) {
                said.add(message);
            }

            @Override
            public void resetProgressAndMessage(String message) {
            }

            @Override
            public void displayLoadingString(String message) {
                said.add(message);
            }

            @Override
            public void setLoadingProgress(int value) {
            }

            @Override
            public void setDoneWorking() {
            }
        };
        var level = BlocksLevel.of(Map.of());
        var chunks = Allocated.of(ServerChunkCache.class);
        Allocated.set(chunks, ServerChunkCache.class, "dataStorage", new DimensionDataStorage(dir.toFile(), null, RegistryAccess.EMPTY));
        var map = Allocated.of(ChunkMap.class); // a save of everything clears the waiting times of its chunks first
        Allocated.set(map, ChunkMap.class, "chunkSaveCooldowns", new it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap());
        Allocated.set(chunks, ServerChunkCache.class, "chunkMap", map);
        Allocated.set(level, ServerLevel.class, "chunkSource", chunks);
        var world = loaded(level);
        try {
            world.saveAllChunks(true, progress);
        } catch (RuntimeException e) {
            // the test's level has nothing to save into
        }
        assertEquals(List.of("Saving level", "Saving chunks"), said);
    }

    /** 1.12.2 asks {@code ChunkProviderServer.canSave()} first, which is false while saving is switched off: nothing is saved, said or posted. */
    @Test
    void nothingIsSavedWhileSavingIsOff() throws Exception {
        var said = new ArrayList<String>();
        var progress = new IProgressUpdate() {
            @Override
            public void displaySavingString(String message) {
                said.add(message);
            }

            @Override
            public void resetProgressAndMessage(String message) {
            }

            @Override
            public void displayLoadingString(String message) {
                said.add(message);
            }

            @Override
            public void setLoadingProgress(int value) {
            }

            @Override
            public void setDoneWorking() {
            }
        };
        var level = BlocksLevel.of(Map.of());
        level.noSave = true;
        loaded(level).saveAllChunks(true, progress); // would fail in this test's level if it saved
        assertEquals(List.of(), said);
    }

    /** 1.12 keeps one scoreboard per world: the field and the getter are the same object. */
    @Test
    void theWorldScoreboardIsOneObject() throws Exception {
        var level = BlocksLevel.of(Map.of());
        var world = loaded(level);
        var board = World.mcc$get$worldScoreboard(world);
        assertSame(level.getScoreboard(), board.mcc$modern());
        assertSame(board, world.getScoreboard());
    }

    private static final class Held implements ICapabilityProvider {
        private final Capability<?> kind;

        Held(Capability<?> kind) {
            this.kind = kind;
        }

        @Override
        public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
            return capability == kind;
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
            return capability == kind ? (T) this : null;
        }
    }

    public static final class Attacher {
        final Capability<Held> kind = new Capability<>("test_gathered_once", null, () -> null);
        int asked;

        @SubscribeEvent
        public void attach(AttachCapabilitiesEvent<World> event) {
            asked++;
            event.addCapability(new ResourceLocation("legacytest", "gathered"), new Held(kind));
        }
    }

    /** {@code initCapabilities} asks the mods for the world's capabilities, once. */
    @Test
    void theWorldGathersItsCapabilities() throws Exception {
        var level = BlocksLevel.of(Map.of());
        var chunks = Allocated.of(ServerChunkCache.class);
        Allocated.set(chunks, ServerChunkCache.class, "dataStorage", new DimensionDataStorage(dir.toFile(), null, RegistryAccess.EMPTY));
        Allocated.set(level, ServerLevel.class, "chunkSource", chunks);
        var handler = new Attacher();
        MinecraftForge.EVENT_BUS.register(handler);
        try {
            var world = loaded(level);
            World.mcc$set$provider(world, new WorldProviderSurface());
            world.initCapabilities();
            assertEquals(1, handler.asked);
            assertTrue(world.hasCapability(handler.kind, null));
            // the layer's own guard: a question asked before the world was loaded has gathered them already (1.12.2 asked at every call, and called once)
            world.initCapabilities();
            assertEquals(1, handler.asked);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(handler);
            net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
        }
    }
}
