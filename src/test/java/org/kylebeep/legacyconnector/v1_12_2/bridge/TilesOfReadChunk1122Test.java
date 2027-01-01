package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.ReadChunk;
import org.kylebeep.legacyconnector.SavedLand;
import org.kylebeep.legacyconnector.TilesOfReadChunk;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity;

/** A mod puts the real tile entities into the map of a chunk that was read, in place of plain holders of their data. */
class TilesOfReadChunk1122Test {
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

    public static class Holder extends Told {
        int parts;

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            parts = tag.getInteger("parts");
        }
    }

    public static class Made extends Told {
        int parts;
    }

    public static class Other extends Told {}

    public static final class Mod {
        List<Object> seen = new ArrayList<>();
        Made made;

        @legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent
        public void read(legacyconnector.v1_12_2.net.minecraftforge.event.world.ChunkDataEvent.Load e) {
            for (var it = e.getChunk().getTileEntityMap().entrySet().iterator(); it.hasNext(); ) {
                var entry = it.next();
                seen.add(entry.getValue());
                if (!(entry.getValue() instanceof Holder holder)) continue;
                if (holder.parts == 0) {
                    it.remove();
                    continue;
                }
                made = new Made();
                made.parts = holder.parts;
                made.setWorld(e.getChunk().getWorld());
                made.validate();
                entry.setValue(made);
            }
        }
    }

    private static java.lang.reflect.Field type;
    private static Object typeBefore;

    @org.junit.jupiter.api.AfterAll
    static void close() throws Exception {
        type.set(null, typeBefore);
    }

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.entities();
        ((net.minecraft.core.MappedRegistry<?>) net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE).unfreeze();
        type = TileEntityBridge1122.class.getDeclaredField("type");
        type.setAccessible(true);
        typeBefore = type.get(null);
        type.set(null, net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(Legacy1122BlockEntity::new, Blocks.STONE).build(null));
        TileEntityBridge1122.registerClass(Holder.class, "readtiles:holder");
        TileEntityBridge1122.registerClass(Other.class, "readtiles:other");
    }

    private static Legacy1122BlockEntity saved(int at, String id, int parts) {
        var host = new Legacy1122BlockEntity(TilesOfReadChunk.at(at), Blocks.STONE.defaultBlockState());
        var data = new CompoundTag();
        data.putString("id", id);
        data.putInt("parts", parts);
        var tag = new CompoundTag();
        tag.put("legacy", data);
        host.loadWithComponents(tag, RegistryAccess.EMPTY);
        return host;
    }

    @Test
    void whatTheModPutsIntoTheMapIsTheBlocks() throws Exception {
        var level = SavedLand.level();
        ReadChunk.of(level);
        Legacy1122BlockEntity parts = saved(1, "readtiles:holder", 4), empty = saved(2, "readtiles:holder", 0), other = saved(3, "readtiles:other", 0);
        var chunk = TilesOfReadChunk.with(level, parts, empty, other);
        var mod = new Mod();
        MinecraftForge.EVENT_BUS.register(mod);
        try {
            WorldEvents1122.chunkRead(chunk.event());
        } finally {
            MinecraftForge.EVENT_BUS.unregister(mod);
        }
        assertEquals(3, mod.seen.size(), "made before the mods hear of the chunk");
        assertSame(mod.made, parts.legacy());
        assertEquals(4, mod.made.parts);
        assertEquals(List.of("validate"), mod.made.told, "by the mod alone");
        assertEquals(TilesOfReadChunk.X + 1, mod.made.getPos().getX());
        assertNull(chunk.getBlockEntities().get(TilesOfReadChunk.at(2)), "taken out of the map");
        for (Object tile : mod.seen) if (tile instanceof Holder holder) assertEquals(List.of(), holder.told);

        var plain = (Other) mod.seen.stream().filter(t -> t instanceof Other).findFirst().orElseThrow();
        assertEquals(List.of(), plain.told, "not while the chunk is read");
        chunk.runPostLoad();
        assertSame(plain, other.legacy());
        other.legacy();
        assertEquals(List.of("validate"), plain.told, "once, when the chunk is there");
    }
}
