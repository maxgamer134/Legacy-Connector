package legacyconnector.v1_12_2.net.minecraft.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.util.SoundCategory;
import legacyconnector.v1_12_2.net.minecraft.util.SoundEvent;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/** The housekeeping methods of 1.12.2's {@code World} that mods call or listen to. */
class WorldUpkeep1122Test {
    @TempDir
    java.nio.file.Path dir;

    /** Reading a file queues a clean-up of the folder too: it fails once the folder is gone, in whichever test waits for the IO worker next. */
    @AfterEach
    void finishFileWork() {
        net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static World loaded() throws Exception {
        return WorldBridge1122.wrap(BlocksLevel.of(Map.of()));
    }

    private static Object field(Object world, String name) throws ReflectiveOperationException {
        var f = World.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(world);
    }

    /** 1.12: the list of tile entities added during a tick, and the flag that says a tick runs; both idle between ticks. */
    @Test
    void theTileEntityTickStateIsIdle() throws Exception {
        var world = loaded();
        var added = (List<?>) field(world, "addedTileEntityList");
        assertNotNull(added);
        assertTrue(added.isEmpty());
        assertEquals(false, field(world, "processingLoadedTiles"));
    }

    /** {@code calculateInitialWeather} is the provider's to answer. */
    @Test
    void theProviderSetsTheFirstWeather() throws Exception {
        var calls = new int[1];
        var world = MapWorld1122.empty();
        World.mcc$set$provider(world, new WorldProviderSurface() {
            @Override
            public void calculateInitialWeather() {
                calls[0]++;
            }
        });
        world.calculateInitialWeather();
        assertEquals(1, calls[0]);
    }

    @Test
    void theSkyDarkeningIsWhatWasSet() throws Exception {
        var world = loaded();
        world.setSkylightSubtracted(7);
        assertEquals(7, world.getSkylightSubtracted());
        world.setSkylightSubtracted(0);
        assertEquals(0, world.getSkylightSubtracted());
    }

    private static final class Heard implements IWorldEventListener {
        final List<String> broadcasts = new ArrayList<>();

        @Override
        public void notifyBlockUpdate(World world, BlockPos pos, IBlockState oldState, IBlockState newState, int flags) {
        }

        @Override
        public void notifyLightSet(BlockPos pos) {
        }

        @Override
        public void markBlockRangeForRenderUpdate(int x1, int y1, int z1, int x2, int y2, int z2) {
        }

        @Override
        public void playSoundToAllNearExcept(EntityPlayer player, SoundEvent sound, SoundCategory category, double x, double y, double z, float volume,
                float pitch) {
        }

        @Override
        public void playRecord(SoundEvent sound, BlockPos pos) {
        }

        @Override
        public void spawnParticle(int particleID, boolean ignoreRange, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed,
                int... parameters) {
        }

        @Override
        public void onEntityAdded(Entity entity) {
        }

        @Override
        public void onEntityRemoved(Entity entity) {
        }

        @Override
        public void broadcastSound(int soundID, BlockPos pos, int data) {
            broadcasts.add(soundID + " " + pos.getX() + "," + pos.getY() + "," + pos.getZ() + " " + data);
        }

        @Override
        public void playEvent(EntityPlayer player, int type, BlockPos pos, int data) {
        }

        @Override
        public void sendBlockBreakProgress(int breakerId, BlockPos pos, int progress) {
        }
    }

    @Test
    void aBroadcastSoundReachesTheListeners() throws Exception {
        var heard = new Heard();
        var world = MapWorld1122.empty();
        Allocated.set(world, World.class, "eventListeners", new ArrayList<Object>(List.of(heard)));
        world.playBroadcastSound(1038, new BlockPos(1, 2, 3), 4);
        assertEquals(List.of("1038 1,2,3 4"), heard.broadcasts);
    }

    /** 1.12 answers false, checking nothing, when the area around the position is not loaded; else it updates the light there. */
    @Test
    void lightIsCheckedWhereTheAreaIsLoaded() {
        var checked = new ArrayList<net.minecraft.core.BlockPos>();
        var engine = new LevelLightEngine(new net.minecraft.world.level.chunk.LightChunkGetter() {
            @Override
            public net.minecraft.world.level.chunk.LightChunk getChunkForLighting(int x, int z) {
                return null;
            }

            @Override
            public net.minecraft.world.level.BlockGetter getLevel() {
                return net.minecraft.world.level.EmptyBlockGetter.INSTANCE;
            }
        }, false, false) {
            @Override
            public void checkBlock(net.minecraft.core.BlockPos pos) {
                checked.add(pos.immutable());
            }
        };
        var access = (LevelAccessor) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {LevelAccessor.class}, (p, m, a) -> {
            if (m.getName().equals("getLightEngine")) return engine;
            if (m.getName().equals("hashCode")) return 1;
            if (m.getName().equals("equals")) return p == a[0];
            var type = m.getReturnType();
            return type == boolean.class ? (Object) false : type == int.class ? (Object) 0 : type == long.class ? (Object) 0L : null;
        });
        var there = new boolean[] {true};
        var world = new World(access) {
            @Override
            public boolean isAreaLoaded(BlockPos center, int radius, boolean allowEmpty) {
                return there[0];
            }
        };
        var at = new BlockPos(3, 70, 4);
        var modern = new net.minecraft.core.BlockPos(3, 70, 4);

        assertTrue(world.checkLightFor(EnumSkyBlock.SKY, at));
        assertEquals(List.of(modern), checked);
        checked.clear();
        assertTrue(world.checkLight(at));
        assertTrue(checked.contains(modern));

        checked.clear();
        there[0] = false;
        assertFalse(world.checkLightFor(EnumSkyBlock.BLOCK, at));
        assertFalse(world.checkLight(at));
        assertTrue(checked.isEmpty());
    }

    private static final class Counted extends net.minecraft.world.entity.Entity {
        int ticks;

        Counted(Level level) {
            super(EntityType.MARKER, level);
        }

        @Override
        public void tick() {
            ticks++;
        }

        @Override
        protected void defineSynchedData(SynchedEntityData.Builder builder) {
        }

        @Override
        protected void readAdditionalSaveData(CompoundTag tag) {
        }

        @Override
        protected void addAdditionalSaveData(CompoundTag tag) {
        }
    }

    /** 1.12 ticks only with force, and an entity with {@code updateBlocked} is not updated. */
    @Test
    void aBlockedEntityIsNotUpdated() throws Exception {
        var level = BlocksLevel.of(Map.of()).withServer();
        Allocated.set(level.getChunkSource(), ServerChunkCache.class, "dataStorage", new DimensionDataStorage(dir.toFile(), null, RegistryAccess.EMPTY));
        var modern = new Counted(level);
        level.entities.add(modern);
        var entity = new Entity(modern) {};
        var world = MapWorld1122.empty();

        world.updateEntityWithOptionalForce(entity, false);
        assertEquals(0, modern.ticks);
        world.updateEntityWithOptionalForce(entity, true);
        assertEquals(1, modern.ticks);
        Entity.mcc$set$updateBlocked(entity, true);
        world.updateEntityWithOptionalForce(entity, true);
        assertEquals(1, modern.ticks);
    }

    private static final class Recording extends WorldServer {
        final List<BlockPos> removed = new ArrayList<>();

        Recording(net.minecraft.server.level.ServerLevel level) {
            super(level);
        }

        @Override
        public void removeTileEntity(BlockPos pos) {
            removed.add(pos);
        }
    }

    private static final class Unloading extends TileEntity {
        int unloads;

        @Override
        public void onChunkUnload() {
            unloads++;
        }
    }

    /** Forge 1.12: the chunk's tile entities are told {@code onChunkUnload} at the next tile entity pass; their blocks and data stay. */
    @Test
    void markedTileEntitiesAreToldNotRemoved() throws Exception {
        var world = new Recording(BlocksLevel.of(Map.of()));
        var tile = new Unloading();
        var at = new BlockPos(2, 64, 2);
        tile.setPos(at);
        var chunk = new Chunk(world, 0, 0) {
            @Override
            public Map<BlockPos, TileEntity> getTileEntityMap() {
                return Map.of(at, tile);
            }
        };

        world.markTileEntitiesInChunkForRemoval(chunk);
        world.updateEntities();

        assertTrue(world.removed.isEmpty(), "the tile entity and its saved data stay in the chunk");
        assertEquals(1, tile.unloads);
    }
}
