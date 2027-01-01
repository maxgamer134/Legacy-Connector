package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.WorldProviderSurface;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_12_2.net.minecraftforge.common.util.INBTSerializable;
import legacyconnector.v1_12_2.net.minecraftforge.event.AttachCapabilitiesEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.ForgeEventFactory;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;

/** What mods attach to a world comes back when the world is opened again (Forge 1.10 to 1.12.2: data/capabilities.dat of each dimension). */
class WorldCapabilities1122Test {
    private static final Capability<Counter> COUNTER = new Capability<>("test_world_counter", null, () -> null);
    private static final Capability<Counter> OWN = new Capability<>("test_world_own", null, () -> null);

    @TempDir
    Path dir;
    private final java.util.ArrayList<Object> handlers = new java.util.ArrayList<>();

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @AfterEach
    void finish() {
        handlers.forEach(MinecraftForge.EVENT_BUS::unregister);
        net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
    }

    private static class Counter implements ICapabilityProvider {
        private final Capability<?> kind;
        int value;

        Counter(Capability<?> kind) {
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

    private static class Saved extends Counter implements INBTSerializable<NBTTagCompound> {
        boolean brokenRead;
        boolean brokenWrite;

        Saved(Capability<?> kind) {
            super(kind);
        }

        @Override
        public NBTTagCompound serializeNBT() {
            if (brokenWrite) throw new IllegalStateException("cannot write");
            var tag = new NBTTagCompound();
            tag.setInteger("value", value);
            return tag;
        }

        @Override
        public void deserializeNBT(NBTTagCompound tag) {
            if (brokenRead) throw new IllegalStateException("cannot read");
            value = tag.getInteger("value");
        }
    }

    public static final class Attacher {
        private final java.util.function.Supplier<Counter> maker;
        private final String name;
        int asked;
        Object askedItself = this;

        Attacher(String name, java.util.function.Supplier<Counter> maker) {
            this.name = name;
            this.maker = maker;
        }

        @SubscribeEvent
        public void attach(AttachCapabilitiesEvent<World> event) {
            asked++;
            askedItself = event.getObject().getCapability(COUNTER, null);
            event.addCapability(new ResourceLocation("legacytest", name), maker.get());
        }
    }

    private Attacher attach(String name, java.util.function.Supplier<Counter> maker) {
        var handler = new Attacher(name, maker);
        MinecraftForge.EVENT_BUS.register(handler);
        handlers.add(handler);
        return handler;
    }

    private void nobodyAttaches() {
        handlers.forEach(MinecraftForge.EVENT_BUS::unregister);
        handlers.clear();
    }

    private Path folder(String dimension) throws Exception {
        return Files.createDirectories(dir.resolve(dimension));
    }

    /** A server level whose saved data is in {@code dimension}'s folder. */
    private ServerLevel level(String dimension) throws Exception {
        var level = BlocksLevel.of(Map.of());
        var chunks = Allocated.of(ServerChunkCache.class);
        Allocated.set(chunks, ServerChunkCache.class, "dataStorage", new DimensionDataStorage(folder(dimension).toFile(), null, RegistryAccess.EMPTY));
        Allocated.set(level, ServerLevel.class, "chunkSource", chunks);
        return level;
    }

    /** The legacy world of a level, as it is when the level has loaded. */
    private static World load(ServerLevel level) {
        var world = WorldBridge1122.wrap(level);
        World.mcc$set$provider(world, new WorldProviderSurface());
        world.mcc$initCapabilities();
        return world;
    }

    private static void save(ServerLevel level) {
        level.getDataStorage().save();
        net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
    }

    private Path file(String dimension) throws Exception {
        return folder(dimension).resolve(WorldCapabilities1122.FILE + ".dat");
    }

    private CompoundTag written(String dimension) throws Exception {
        return NbtIo.readCompressed(file(dimension), NbtAccounter.unlimitedHeap()).getCompound("data");
    }

    @Test
    void whatAWorldHoldsComesBackInItsOwnDimension() throws Exception {
        var handler = attach("counter", () -> new Saved(COUNTER));
        var first = level("a");
        var second = level("b");
        var world = load(first);
        assertEquals(1, handler.asked, "asked when the world loads, not at the first question");
        assertNull(handler.askedItself, "a handler that asks its own world finds nothing yet");
        assertTrue(world.hasCapability(COUNTER, null));
        world.getCapability(COUNTER, null).value = 7;
        load(second).getCapability(COUNTER, null).value = 9;
        save(first);
        save(second);
        world.getCapability(COUNTER, null).value = 8; // nothing says that it changed
        save(first);
        assertEquals(2, handler.asked);

        assertEquals(8, load(level("a")).getCapability(COUNTER, null).value);
        assertEquals(9, load(level("b")).getCapability(COUNTER, null).value);
    }

    /** Forge kept them as the saved data "capabilities" in the world's own storage, where mods look for them. */
    @Test
    void theWorldsStorageShowsThemAndDoesNotSaveThem() throws Exception {
        attach("counter", () -> new Saved(COUNTER));
        var level = level("a");
        var world = load(level);
        world.getCapability(COUNTER, null).value = 7;
        var shown = world.getPerWorldStorage().getOrLoadData(legacyconnector.v1_12_2.net.minecraftforge.common.util.WorldCapabilityData.class, "capabilities");
        var data = assertInstanceOf(legacyconnector.v1_12_2.net.minecraftforge.common.util.WorldCapabilityData.class, shown);
        assertEquals(7, data.writeToNBT(new NBTTagCompound()).getCompoundTag("legacytest:counter").getInteger("value"));
        save(level);
        world.getPerWorldStorage().saveAllData();
        net.neoforged.neoforge.common.IOUtilities.waitUntilIOWorkerComplete();
        try (var files = Files.list(folder("a"))) {
            assertEquals(List.of(WorldCapabilities1122.FILE + ".dat"), files.map(f -> f.getFileName().toString()).toList());
        }
    }

    /** The client works out the sky's darkness in the constructor of its world, where Forge had gathered nothing yet. */
    @Test
    void whatIsAskedWhileTheWorldIsMadeFindsNoData() throws Exception {
        var handler = attach("counter", () -> new Saved(COUNTER));
        var world = WorldBridge1122.wrap(level("a"));
        World.mcc$set$provider(world, new WorldProviderSurface());
        assertNull(world.mcc$beforeCapabilities(() -> world.getCapability(COUNTER, null)));
        assertThrows(IllegalStateException.class, () -> world.mcc$beforeCapabilities(() -> {
            throw new IllegalStateException("a provider that fails");
        }));
        assertEquals(0, handler.asked, "nothing is gathered for it");
        world.mcc$initCapabilities();
        assertEquals(1, handler.asked);
        assertNotNull(world.getCapability(COUNTER, null));
        assertNotNull(world.mcc$beforeCapabilities(() -> world.getCapability(COUNTER, null)), "a world that has loaded keeps its data");
    }

    @Test
    void theConstructorScopeDoesNotBlockAnotherThreadsCapabilityLookup() throws Exception {
        var handler = attach("counter", () -> new Saved(COUNTER));
        var world = WorldBridge1122.wrap(level("a"));
        World.mcc$set$provider(world, new WorldProviderSurface());
        try (var worker = java.util.concurrent.Executors.newSingleThreadExecutor()) {
            var gathered = world.mcc$beforeCapabilities(() -> {
                var lookup = worker.submit(() -> world.getCapability(COUNTER, null));
                try {
                    var result = lookup.get(5, java.util.concurrent.TimeUnit.SECONDS);
                    assertNull(world.mcc$beforeCapabilities(() -> world.getCapability(COUNTER, null)), "the constructor still sees no data");
                    return result;
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError(e);
                } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException e) {
                    throw new AssertionError("a provider must not hold up a worker's world capability lookup", e);
                }
            });
            assertNotNull(gathered);
            assertSame(gathered, world.getCapability(COUNTER, null));
            assertEquals(1, handler.asked);
        }
    }

    @Test
    void aWorldWithoutAFileStartsClean() throws Exception {
        assertFalse(load(level("empty")).hasCapability(COUNTER, null));
        attach("counter", () -> new Saved(COUNTER));
        assertEquals(0, load(level("a")).getCapability(COUNTER, null).value);
        assertEquals(0, Files.list(folder("a")).count());
    }

    @Test
    void aCapabilityThatDoesNotSaveItselfIsNew() throws Exception {
        attach("plain", () -> new Counter(COUNTER));
        var level = level("a");
        load(level).getCapability(COUNTER, null).value = 7;
        save(level);
        assertTrue(written("a").isEmpty());
        assertEquals(0, load(level("a")).getCapability(COUNTER, null).value);
    }

    @Test
    void theProvidersOwnComeFirstAndAreSavedAsParent() throws Exception {
        final class Provider extends WorldProviderSurface {
            final Saved own = new Saved(OWN);

            @Override
            public ICapabilityProvider initCapabilities() {
                return own;
            }
        }
        var level = level("a");
        var world = WorldBridge1122.wrap(level);
        World.mcc$set$provider(world, new Provider());
        world.getCapability(OWN, null).value = 5; // no mod listens: the provider alone is enough, also for a question before the load
        save(level);
        assertEquals(5, written("a").getCompound("Parent").getInt("value"));
        assertNotNull(ForgeEventFactory.gatherCapabilities(world, new Saved(OWN)));
        assertNull(ForgeEventFactory.gatherCapabilities(world, null));
    }

    /** The mod is taken out for a while: Forge dropped its data at the next save. */
    @Test
    void theDataOfAMissingModStays() throws Exception {
        attach("counter", () -> new Saved(COUNTER));
        var level = level("a");
        load(level).getCapability(COUNTER, null).value = 7;
        save(level);
        nobodyAttaches();
        level = level("a");
        load(level);
        save(level);
        attach("other", () -> new Saved(OWN));
        level = level("a");
        load(level).getCapability(OWN, null).value = 3;
        save(level);
        attach("counter", () -> new Saved(COUNTER));
        var world = load(level("a"));
        assertEquals(7, world.getCapability(COUNTER, null).value);
        assertEquals(3, world.getCapability(OWN, null).value);
    }

    @Test
    void aFileNobodyCanReadIsKeptAndTheWorldLoads() throws Exception {
        var garbage = new byte[] {31, -117, 8, 1, 2, 3, 4};
        Files.write(file("a"), garbage);
        load(level("a")); // no mod: left alone
        assertArrayEquals(garbage, Files.readAllBytes(file("a")));
        assertEquals(1, Files.list(folder("a")).count());

        attach("counter", () -> new Saved(COUNTER));
        var level = level("a");
        load(level).getCapability(COUNTER, null).value = 7;
        save(level);
        assertArrayEquals(garbage, Files.readAllBytes(folder("a").resolve(WorldCapabilities1122.FILE + ".dat.damaged-1")));
        assertEquals(7, load(level("a")).getCapability(COUNTER, null).value);
    }

    @Test
    void oneBrokenCapabilityHarmsNoOther() throws Exception {
        var broken = new boolean[2];
        attach("counter", () -> {
            var made = new Saved(COUNTER);
            made.brokenRead = broken[0];
            made.brokenWrite = broken[1];
            return made;
        });
        attach("other", () -> new Saved(OWN));
        var level = level("a");
        var world = load(level);
        world.getCapability(COUNTER, null).value = 7;
        world.getCapability(OWN, null).value = 1;
        save(level);

        broken[1] = true; // cannot write: the last data stays
        level = level("a");
        world = load(level);
        world.getCapability(OWN, null).value = 2;
        save(level);
        assertEquals(7, written("a").getCompound("legacytest:counter").getInt("value"));
        assertEquals(2, written("a").getCompound("legacytest:other").getInt("value"));

        broken[0] = true; // cannot read: what the file holds is saved again, however often
        broken[1] = false;
        for (int start = 0; start < 3; start++) {
            level = level("a");
            world = load(level);
            assertEquals(0, world.getCapability(COUNTER, null).value);
            assertEquals(2, world.getCapability(OWN, null).value);
            save(level);
            assertEquals(7, written("a").getCompound("legacytest:counter").getInt("value"));
        }
        assertEquals(1, Files.list(folder("a")).count(), "no copy at every start");
        broken[0] = false;
        assertEquals(7, load(level("a")).getCapability(COUNTER, null).value);
    }

    /** The file as Forge 1.12.2 wrote it: compressed, the data under "data", no DataVersion. */
    private Path forgeFile(String dimension, int value, boolean versioned) throws Exception {
        var counter = new CompoundTag();
        counter.putInt("value", value);
        var data = new CompoundTag();
        data.put("legacytest:counter", counter);
        var root = new CompoundTag();
        root.put("data", data);
        if (versioned) root.putInt("DataVersion", 3465);
        var file = folder(dimension).resolve("capabilities.dat");
        NbtIo.writeCompressed(root, file);
        return file;
    }

    @Test
    void aWorldOfForgeItselfBringsItsCapabilities() throws Exception {
        var file = forgeFile("a", 6, false);
        var before = Files.readAllBytes(file);
        attach("counter", () -> new Saved(COUNTER));
        var level = level("a");
        var world = load(level);
        assertEquals(6, world.getCapability(COUNTER, null).value);
        world.getCapability(COUNTER, null).value = 8;
        save(level);
        assertArrayEquals(before, Files.readAllBytes(file), "Forge's file is left alone");
        assertEquals(8, load(level("a")).getCapability(COUNTER, null).value, "and read once only");
    }

    /** The same name with the game's DataVersion belongs to 1.20.1's mods. */
    @Test
    void theFileOfNewerModsIsNotTaken() throws Exception {
        forgeFile("a", 6, true);
        attach("counter", () -> new Saved(COUNTER));
        assertEquals(0, load(level("a")).getCapability(COUNTER, null).value);
    }

    /** A handler that throws does not stop the world from loading, and does not cost the saved data. */
    @Test
    void aHandlerThatThrowsLeavesTheFile() throws Exception {
        attach("counter", () -> new Saved(COUNTER));
        var level = level("a");
        load(level).getCapability(COUNTER, null).value = 7;
        save(level);
        nobodyAttaches();
        attach("counter", () -> {
            throw new IllegalStateException("cannot attach");
        });
        level = level("a");
        assertFalse(load(level).hasCapability(COUNTER, null));
        save(level);
        nobodyAttaches();
        attach("counter", () -> new Saved(COUNTER));
        assertEquals(7, load(level("a")).getCapability(COUNTER, null).value);
    }

    /** The layer drops a level's view when the level unloads; one made after that must not start from the file again. */
    @Test
    void aSecondViewOfALevelHasTheSameCapabilities() throws Exception {
        attach("counter", () -> new Saved(COUNTER));
        var level = level("a");
        load(level).getCapability(COUNTER, null).value = 7;
        assertEquals(7, WorldCapabilities1122.live(level.getDataStorage()).getCapability(COUNTER, null).value);
    }
}
