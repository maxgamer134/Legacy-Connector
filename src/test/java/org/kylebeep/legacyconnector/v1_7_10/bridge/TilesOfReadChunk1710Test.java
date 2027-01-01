package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.ReadChunk;
import org.kylebeep.legacyconnector.SavedLand;
import org.kylebeep.legacyconnector.TilesOfReadChunk;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity;

/** A mod saves every tile entity of its own classes as a plain holder of data, and puts the real one into the chunk's map when the chunk was read. */
class TilesOfReadChunk1710Test {
    private static final String SAVED = "readtiles:saved", OTHER = "readtiles:other";

    public static class Told extends TileEntity {
        final List<String> told = new ArrayList<>();

        @Override
        public void validate() {
            super.validate();
            told.add("validate");
        }

        @Override
        public void invalidate() {
            super.invalidate();
            told.add("invalidate");
        }
    }

    /** What the disk's data become at first. */
    public static class Holder extends Told {
        NBTTagCompound data;

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            data = tag;
        }
    }

    /** A class the mod makes while it runs. */
    public static class Made extends Told {
        int parts;

        @Override
        public void writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            tag.setInteger("parts", parts);
        }
    }

    public static class Other extends Told {}

    /** The mod's handler, as Forge Multipart's. */
    public static final class Mod {
        List<Object> seen = new ArrayList<>();
        Made made;

        @legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent
        public void read(legacyconnector.v1_7_10.net.minecraftforge.event.world.ChunkDataEvent.Load e) {
            var tiles = Chunk.mcc$get$chunkTileEntityMap(e.getChunk());
            for (var it = tiles.entrySet().iterator(); it.hasNext(); ) {
                var entry = it.next();
                seen.add(entry.getValue());
                if (!(entry.getValue() instanceof Holder holder)) continue;
                if (holder.data.getInteger("parts") == 0) {
                    it.remove();
                    continue;
                }
                made = new Made();
                made.parts = holder.data.getInteger("parts");
                made.setWorldObj(e.world);
                made.validate();
                entry.setValue(made);
            }
        }
    }

    private static java.lang.reflect.Field type;
    private static Object typeBefore;

    private static Map<String, Class<?>> names;
    private static Map<Class<?>, String> classes;

    @SuppressWarnings("unchecked")
    @BeforeAll
    static void boot() throws Exception {
        GameForTests.entities();
        ((net.minecraft.core.MappedRegistry<?>) net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE).unfreeze();
        type = TileEntityBridge.class.getDeclaredField("type");
        type.setAccessible(true);
        typeBefore = type.get(null);
        type.set(null, net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(LegacyBlockEntity::new, Blocks.STONE).build(null));
        names = (Map<String, Class<?>>) table("nameToClassMap");
        classes = (Map<Class<?>, String>) table("classToNameMap");
        names.put(SAVED, Holder.class); // as the mod does, by reflection
        classes.put(Made.class, SAVED);
        TileEntity.addMapping(Other.class, OTHER);
    }

    @AfterAll
    static void close() throws Exception {
        type.set(null, typeBefore);
        names.remove(SAVED);
        classes.remove(Made.class);
    }

    private static Object table(String name) throws Exception {
        var field = TileEntity.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(null);
    }

    private BlocksLevel level;

    @BeforeEach
    void world() throws Exception {
        level = SavedLand.level();
        ReadChunk.of(level);
    }

    private static LegacyBlockEntity saved(int at, String id, int parts) {
        var host = new LegacyBlockEntity(TilesOfReadChunk.at(at), Blocks.STONE.defaultBlockState());
        var data = new CompoundTag();
        data.putString("id", id);
        data.putInt("parts", parts);
        var tag = new CompoundTag();
        tag.put("legacy", data);
        host.loadWithComponents(tag, RegistryAccess.EMPTY);
        return host;
    }

    private static Mod read(Runnable reading) {
        var mod = new Mod();
        MinecraftForge.EVENT_BUS.register(mod);
        try {
            reading.run();
        } finally {
            MinecraftForge.EVENT_BUS.unregister(mod);
        }
        return mod;
    }

    @Test
    void theIdIsTheOneTheModWroteIntoTheTable() {
        var made = new Made();
        made.parts = 5;
        var tag = new NBTTagCompound();
        made.writeToNBT(tag);
        assertEquals(SAVED, tag.getString("id"));
        assertEquals(5, assertInstanceOf(Holder.class, TileEntityBridge.createAndLoad(tag)).data.getInteger("parts"));
        assertTrue(TileEntityBridge.knows(SAVED));
        assertEquals("mcc:" + Made.class.getName(), TileEntityBridge.idOrFallback(Made.class), "a client makes the class itself");
    }

    /** An earlier build wrote the name of the class. */
    @Test
    void anEarlierBuildsIdIsUnderstood() {
        TileEntityBridge.savedBefore("mcc:MadeWhileItRan$$", SAVED);
        var tag = new NBTTagCompound();
        tag.setString("id", "mcc:MadeWhileItRan$$12");
        tag.setInteger("parts", 3);
        var holder = assertInstanceOf(Holder.class, TileEntityBridge.createAndLoad(tag));
        assertEquals(SAVED, holder.data.getString("id"));
        assertEquals(3, holder.data.getInteger("parts"));
    }

    @Test
    void whatTheModPutsIntoTheMapIsTheBlocks() {
        LegacyBlockEntity parts = saved(1, SAVED, 4), empty = saved(2, SAVED, 0), other = saved(3, OTHER, 0);
        var chunk = TilesOfReadChunk.with(level, parts, empty, other);
        var mod = read(() -> EventBridge1710.chunkRead(chunk.event()));

        assertEquals(3, mod.seen.size(), "made before the mods hear of the chunk");
        assertSame(mod.made, parts.legacy());
        assertEquals(4, mod.made.parts);
        assertEquals(List.of("validate"), mod.made.told, "by the mod alone");
        assertEquals(TilesOfReadChunk.X + 1, mod.made.xCoord);
        assertNull(chunk.getBlockEntities().get(TilesOfReadChunk.at(2)), "taken out of the map");
        for (Object tile : mod.seen) if (tile instanceof Holder holder) assertEquals(List.of(), holder.told);

        var plain = (Other) mod.seen.stream().filter(t -> t instanceof Other).findFirst().orElseThrow();
        assertEquals(List.of(), plain.told, "not while the chunk is read");
        chunk.runPostLoad();
        assertSame(plain, other.legacy());
        other.legacy();
        assertEquals(List.of("validate"), plain.told, "once, when the chunk is there");
    }

    /** On a thread that is not the server's nothing of a mod runs. */
    @Test
    void readOnAnotherThreadItIsToldLater() throws Exception {
        LegacyBlockEntity parts = saved(1, SAVED, 4);
        var chunk = TilesOfReadChunk.with(level, parts);
        var mod = read(() -> {
            var reader = new Thread(() -> EventBridge1710.chunkRead(chunk.event()));
            reader.start();
            try {
                reader.join();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            assertEquals(1, chunk.later.size());
            org.kylebeep.legacyconnector.core.ChunkBeingRead.during(chunk, chunk.later.get(0));
        });
        assertSame(mod.made, parts.legacy());
    }
}
