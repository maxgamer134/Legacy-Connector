package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityChest;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.world.ChunkDataEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkType;
import net.minecraft.world.ticks.LevelChunkTicks;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.ReadChunk;
import org.kylebeep.legacyconnector.SavedLand;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity;

/**
 * 1.12.2 read the tile entities of a chunk before it posted ChunkDataEvent.Load. A mod that keeps its tiles as data walks the table there and puts the real
 * ones into it; they come into the world with the chunk. Nothing may ask the level for that chunk ({@link ReadChunk} fails the test for it).
 */
class TilesOfAReadChunk1122Test {
    private static final int X = ReadChunk.X * 16, Z = ReadChunk.Z * 16;
    private static final BlockPos KEPT = new BlockPos(X + 1, 41, Z + 2), LOST = new BlockPos(X + 2, 41, Z + 2), MACHINE = new BlockPos(X + 3, 41, Z + 2),
            CHEST = new BlockPos(X + 4, 41, Z + 2);

    public static class Holder extends TileEntity {
        NBTTagCompound data;

        @Override public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            data = tag;
        }
    }

    public static class Real extends TileEntity {
        int stored, validated;

        @Override public void validate() {
            super.validate();
            validated++;
        }

        @Override public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            tag.setInteger("stored", stored);
            return super.writeToNBT(tag);
        }
    }

    public static class Machine extends Real {}

    /** The mod, as ForgeMultipart goes about it. */
    public static final class Mod {
        private final List<String> seen = new ArrayList<>();
        private int validated = -1;

        @SubscribeEvent
        public void load(ChunkDataEvent.Load e) {
            Chunk chunk = e.getChunk();
            for (var it = chunk.getTileEntityMap().entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos, TileEntity> entry = it.next();
                seen.add((entry.getKey().getX() & 15) + " " + entry.getValue().getClass().getSimpleName() + " " + (entry.getValue().getWorld() == e.getWorld()));
                if (entry.getValue() instanceof TileEntityChest chest) seen.add("items " + chest.getStackInSlot(4).getCount());
                if (entry.getValue() instanceof Machine machine) validated = machine.validated;
                if (!(entry.getValue() instanceof Holder holder)) continue;
                if (holder.data.getInteger("stored") == 0) {
                    it.remove();
                    continue;
                }
                Real real = new Real();
                real.stored = holder.data.getInteger("stored");
                real.setWorld(holder.getWorld());
                real.validate();
                entry.setValue(real);
            }
            seen.add("then " + tile(chunk, KEPT).getClass().getSimpleName() + " " + tile(chunk, LOST));
            java.util.Collections.sort(seen);
        }
    }

    private static TileEntity tile(Chunk chunk, BlockPos at) {
        return chunk.getTileEntity(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(at.getX(), at.getY(), at.getZ()), Chunk.EnumCreateEntityType.CHECK);
    }

    private java.lang.reflect.Field type;
    private Object before;
    private BlocksLevel level;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        TileEntity.register("lctest:read_chunk_test_holder", Holder.class);
        TileEntity.register("lctest:read_chunk_test_real", Real.class);
        TileEntity.register("lctest:read_chunk_test_machine", Machine.class);
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    @BeforeEach
    void world() throws Exception {
        type = TileEntityBridge1122.class.getDeclaredField("type");
        type.setAccessible(true);
        before = type.get(null);
        type.set(null, BlockEntityType.Builder.of(Legacy1122BlockEntity::new, Blocks.BELL).build(null));
        level = SavedLand.level();
        ReadChunk.of(level);
    }

    @AfterEach
    void putBack() throws Exception {
        type.set(null, before);
    }

    /** A chunk as the game has it in the event: its block entities are made when it enters the world. */
    private LevelChunk read() {
        var chunk = new LevelChunk(level, new ChunkPos(ReadChunk.X, ReadChunk.Z), UpgradeData.EMPTY, new LevelChunkTicks<>(), new LevelChunkTicks<>(), 0L, null, c -> {
            c.setBlockEntity(hosted(KEPT, "lctest:read_chunk_test_holder", 41));
            c.setBlockEntity(hosted(LOST, "lctest:read_chunk_test_holder", 0));
            c.setBlockEntity(hosted(MACHINE, "lctest:read_chunk_test_machine", 1));
            var chest = new ChestBlockEntity(CHEST, Blocks.CHEST.defaultBlockState());
            chest.setItem(4, new ItemStack(Items.DIAMOND, 3));
            c.setBlockEntity(chest);
        }, null);
        for (BlockPos p : List.of(KEPT, LOST, MACHINE)) chunk.getSection(chunk.getSectionIndex(41)).setBlockState(p.getX() & 15, 41 & 15, p.getZ() & 15, Blocks.BELL.defaultBlockState(), false);
        chunk.getSection(chunk.getSectionIndex(41)).setBlockState(CHEST.getX() & 15, 41 & 15, CHEST.getZ() & 15, Blocks.CHEST.defaultBlockState(), false);
        chunk.setUnsaved(false);
        return chunk;
    }

    private static Legacy1122BlockEntity hosted(BlockPos pos, String id, int stored) {
        var host = new Legacy1122BlockEntity(pos, Blocks.BELL.defaultBlockState());
        var data = new CompoundTag();
        data.putString("id", id);
        data.putInt("stored", stored);
        var tag = new CompoundTag();
        tag.put("legacy", data);
        host.loadWithComponents(tag, RegistryAccess.EMPTY);
        return host;
    }

    private static Mod told(LevelChunk chunk) {
        var mod = new Mod();
        MinecraftForge.EVENT_BUS.register(mod);
        try {
            WorldEvents1122.chunkRead(new net.neoforged.neoforge.event.level.ChunkDataEvent.Load(chunk, new CompoundTag(), ChunkType.LEVELCHUNK));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(mod);
        }
        return mod;
    }

    @Test
    void theModFindsThemAndWhatItPutsThereComesIntoTheWorld() {
        LevelChunk chunk = read();
        Mod mod = told(chunk);
        assertEquals(List.of("1 Holder true", "2 Holder true", "3 Machine true", "4 TileEntityChest true", "items 3", "then Real null"), mod.seen);
        chunk.runPostLoad(); // the game does this when the chunk enters the world
        chunk.loaded = true;
        var host = (Legacy1122BlockEntity) chunk.getBlockEntities().get(KEPT);
        Real real = assertInstanceOf(Real.class, host.legacy());
        assertEquals(41, real.stored);
        assertEquals(1, real.validated, "the mod did that itself");
        assertSame(host, real.mcc$host);
        CompoundTag saved = host.saveWithoutMetadata(RegistryAccess.EMPTY).getCompound("legacy");
        assertEquals("lctest:read_chunk_test_real 41", saved.getString("id") + " " + saved.getInt("stored"));
        assertFalse(chunk.getBlockEntities().containsKey(LOST));
        assertEquals(3, ((ChestBlockEntity) chunk.getBlockEntities().get(CHEST)).getItem(4).getCount());
    }

    /** Many chunks are only read because they border on the land somebody needs. */
    @Test
    void aTileIsToldThatItIsInTheWorldWhenItIs() {
        LevelChunk chunk = read();
        assertEquals(0, told(chunk).validated);
        var host = (Legacy1122BlockEntity) chunk.getBlockEntities().get(MACHINE);
        Machine machine = assertInstanceOf(Machine.class, host.legacy());
        assertEquals(0, machine.validated);
        chunk.runPostLoad();
        chunk.loaded = true;
        assertSame(machine, host.legacy());
        host.legacy();
        assertEquals(1, machine.validated);
    }

    /** Without such a mod the block entities are made when the game makes them. */
    @Test
    void nobodyAsks() {
        LevelChunk chunk = read();
        WorldEvents1122.chunkRead(new net.neoforged.neoforge.event.level.ChunkDataEvent.Load(chunk, new CompoundTag(), ChunkType.LEVELCHUNK));
        assertTrue(chunk.getBlockEntities().isEmpty());
    }
}
