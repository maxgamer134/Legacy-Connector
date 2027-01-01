package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest;
import legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.world.ChunkDataEvent;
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
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity;

/**
 * 1.7.10 read the tile entities of a chunk before it posted ChunkDataEvent.Load. A mod that keeps its tiles as data walks the table there and puts the real
 * ones into it; they come into the world with the chunk. Nothing may ask the level for that chunk ({@link ReadChunk} fails the test for it).
 */
class TilesOfAReadChunk1710Test {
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

        @Override public void writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            tag.setInteger("stored", stored);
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
            for (var it = Chunk.mcc$get$chunkTileEntityMap(chunk).entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<Object, TileEntity> entry = it.next();
                var at = (ChunkPosition) entry.getKey();
                seen.add(at.chunkPosX + " " + entry.getValue().getClass().getSimpleName() + " " + (entry.getValue().getWorldObj() == e.world));
                if (entry.getValue() instanceof TileEntityChest chest) seen.add("items " + legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$get$stackSize(chest.getStackInSlot(4)));
                if (entry.getValue() instanceof Machine machine) {
                    validated = machine.validated;
                    entry.setValue(machine); // the same again: nothing changes
                }
                if (!(entry.getValue() instanceof Holder holder)) continue;
                if (holder.data.getInteger("stored") == 0) {
                    it.remove();
                    continue;
                }
                Real real = new Real();
                real.stored = holder.data.getInteger("stored");
                real.setWorldObj(holder.getWorldObj());
                real.validate();
                entry.setValue(real);
            }
            seen.add("then " + chunk.getTileEntityUnsafe(1, 41, 2).getClass().getSimpleName() + " " + chunk.getTileEntityUnsafe(2, 41, 2));
            java.util.Collections.sort(seen);
        }
    }

    private java.lang.reflect.Field type;
    private Object before;
    private BlocksLevel level;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        TileEntity.addMapping(Holder.class, "read_chunk_test_holder");
        TileEntity.addMapping(Real.class, "read_chunk_test_real");
        TileEntity.addMapping(Machine.class, "read_chunk_test_machine");
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    @BeforeEach
    void world() throws Exception {
        type = TileEntityBridge.class.getDeclaredField("type");
        type.setAccessible(true);
        before = type.get(null);
        type.set(null, BlockEntityType.Builder.of(LegacyBlockEntity::new, Blocks.DROPPER).build(null));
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
            c.setBlockEntity(hosted(KEPT, "read_chunk_test_holder", 41));
            c.setBlockEntity(hosted(LOST, "read_chunk_test_holder", 0));
            c.setBlockEntity(hosted(MACHINE, "read_chunk_test_machine", 1));
            var chest = new ChestBlockEntity(CHEST, Blocks.CHEST.defaultBlockState());
            chest.setItem(4, new ItemStack(Items.DIAMOND, 3));
            c.setBlockEntity(chest);
        }, null);
        for (BlockPos p : List.of(KEPT, LOST, MACHINE)) chunk.getSection(chunk.getSectionIndex(41)).setBlockState(p.getX() & 15, 41 & 15, p.getZ() & 15, Blocks.DROPPER.defaultBlockState(), false);
        chunk.getSection(chunk.getSectionIndex(41)).setBlockState(CHEST.getX() & 15, 41 & 15, CHEST.getZ() & 15, Blocks.CHEST.defaultBlockState(), false);
        chunk.setUnsaved(false);
        return chunk;
    }

    private static LegacyBlockEntity hosted(BlockPos pos, String id, int stored) {
        var host = new LegacyBlockEntity(pos, Blocks.DROPPER.defaultBlockState());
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
            EventBridge1710.chunkRead(new net.neoforged.neoforge.event.level.ChunkDataEvent.Load(chunk, new CompoundTag(), ChunkType.LEVELCHUNK));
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
        var host = (LegacyBlockEntity) chunk.getBlockEntities().get(KEPT);
        Real real = assertInstanceOf(Real.class, host.legacy());
        assertEquals(41, real.stored);
        assertEquals(1, real.validated, "the mod did that itself");
        assertSame(host, real.mcc$host);
        CompoundTag saved = host.saveWithoutMetadata(RegistryAccess.EMPTY).getCompound("legacy");
        assertEquals("read_chunk_test_real 41", saved.getString("id") + " " + saved.getInt("stored"));
        assertFalse(chunk.getBlockEntities().containsKey(LOST));
        assertEquals(3, ((ChestBlockEntity) chunk.getBlockEntities().get(CHEST)).getItem(4).getCount());
    }

    /** Many chunks are only read because they border on the land somebody needs. */
    @Test
    void aTileIsToldThatItIsInTheWorldWhenItIs() {
        LevelChunk chunk = read();
        assertEquals(0, told(chunk).validated);
        var host = (LegacyBlockEntity) chunk.getBlockEntities().get(MACHINE);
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
        EventBridge1710.chunkRead(new net.neoforged.neoforge.event.level.ChunkDataEvent.Load(chunk, new CompoundTag(), ChunkType.LEVELCHUNK));
        assertTrue(chunk.getBlockEntities().isEmpty());
    }
}
