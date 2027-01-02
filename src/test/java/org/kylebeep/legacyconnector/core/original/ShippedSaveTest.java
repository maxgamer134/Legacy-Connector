package org.kylebeep.legacyconnector.core.original;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.zip.DeflaterOutputStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A saved world a mod puts into its dimension's old folder. */
class ShippedSaveTest {
    static {
        // before the blocks below are asked for
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    private static final ResourceKey<Level> DUNGEON = dimension("dungeon"), PLAIN = dimension("plain");
    private static Supplier<List<OriginalLane>> before;

    @TempDir
    Path world;

    private static ResourceKey<Level> dimension(String name) {
        return ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("mod", name));
    }

    @BeforeAll
    static void boot() {
        before = OriginalChunks.lanes;
        OriginalChunks.lanes = () -> List.of(new OriginalLane() {
            @Override
            public BlockState block(String name, int meta) {
                return null;
            }

            @Override
            public CompoundTag item(String name, CompoundTag stack, HolderLookup.Provider registries) {
                return null;
            }

            @Override
            public CompoundTag blockEntity(BlockState state, BlockPos pos, CompoundTag tile) {
                return null;
            }

            @Override
            public String dimensionFolder(ResourceKey<Level> dimension) {
                return dimension == DUNGEON ? "DIM42" : dimension == PLAIN ? "DIM43" : null;
            }
        });
    }

    @AfterAll
    static void restore() {
        OriginalChunks.lanes = before;
    }

    private static CompoundTag oldChunk(boolean built) {
        CompoundTag section = new CompoundTag();
        byte[] blocks = new byte[4096];
        if (built) blocks[7] = 1;
        section.putByteArray("Blocks", blocks);
        ListTag sections = new ListTag();
        sections.add(section);
        CompoundTag level = new CompoundTag();
        level.put("Sections", sections);
        CompoundTag chunk = new CompoundTag();
        chunk.put("Level", level);
        return chunk;
    }

    private static CompoundTag saved(String block) {
        CompoundTag state = new CompoundTag();
        state.putString("Name", block);
        ListTag palette = new ListTag();
        palette.add(state);
        CompoundTag states = new CompoundTag();
        states.put("palette", palette);
        CompoundTag section = new CompoundTag();
        section.put("block_states", states);
        ListTag sections = new ListTag();
        sections.add(section);
        CompoundTag chunk = new CompoundTag();
        chunk.put("sections", sections);
        return chunk;
    }

    /** A region file of one chunk, at 0, 0 of region -1, 0. */
    private void put(CompoundTag chunk) throws IOException {
        var packed = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(new DeflaterOutputStream(packed))) {
            NbtIo.write(chunk, out);
        }
        ByteBuffer file = ByteBuffer.allocate(4096 * 4);
        file.putInt(0, 2 << 8 | 2);
        file.position(8192);
        file.putInt(packed.size() + 1).put((byte) 2).put(packed.toByteArray());
        Files.createDirectories(world.resolve("DIM42/region"));
        Files.write(world.resolve("DIM42/region/r.-1.0.mca"), file.array());
    }

    @Test
    void aSaveThatAppearsLaterIsTakenOverOnce() throws IOException {
        var save = new ShippedSave(DUNGEON, world);
        ChunkPos pos = new ChunkPos(-32, 0);
        assertNull(save.instead(pos, Optional.empty())); // the level is there, the mod has not unpacked yet
        put(oldChunk(true));
        assertNotNull(save.instead(pos, Optional.empty()));
        // a world of an older build: the chunk is saved under the dimension's own name, made empty
        assertNotNull(save.instead(pos, Optional.of(saved("minecraft:air"))));
        assertNull(save.instead(new ChunkPos(-31, 0), Optional.empty()));
    }

    @Test
    void aDimensionWithoutOneKeepsWhatItHas() throws IOException {
        put(oldChunk(false));
        assertNull(new ShippedSave(DUNGEON, world).instead(new ChunkPos(-32, 0), Optional.empty()));
        put(oldChunk(true));
        assertNull(new ShippedSave(PLAIN, world).instead(new ChunkPos(-32, 0), Optional.empty()));
        assertNull(new ShippedSave(dimension("none"), world).instead(new ChunkPos(-32, 0), Optional.empty()));
        assertEquals(false, ShippedSave.possible(Level.OVERWORLD));
    }

    /** A chunk of today with these blocks in one section, by their place in it. */
    private static CompoundTag today(java.util.Map<Integer, BlockState> blocks) {
        var states = new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, Blocks.AIR.defaultBlockState(), PalettedContainer.Strategy.SECTION_STATES);
        blocks.forEach((at, state) -> states.getAndSetUnchecked(at & 15, at >> 8, at >> 4 & 15, state));
        CompoundTag section = new CompoundTag();
        section.putByte("Y", (byte) 4);
        section.put("block_states", OriginalChunks.STATES.encodeStart(NbtOps.INSTANCE, states).getOrThrow());
        ListTag sections = new ListTag();
        sections.add(section);
        CompoundTag chunk = new CompoundTag();
        chunk.put("sections", sections);
        return chunk;
    }

    private static CompoundTag chest(String held) {
        CompoundTag chest = new CompoundTag();
        chest.putString("id", "minecraft:chest");
        chest.putInt("x", 5);
        chest.putInt("y", 64);
        chest.putInt("z", 0);
        chest.putString("held", held);
        return chest;
    }

    private static CompoundTag with(CompoundTag chunk, CompoundTag entity) {
        ListTag all = chunk.getList("block_entities", 10);
        all.add(entity);
        chunk.put("block_entities", all);
        return chunk;
    }

    private static final BlockState STONE = Blocks.STONE.defaultBlockState(), CHEST = Blocks.CHEST.defaultBlockState();

    @Test
    void whatTheModPutIntoTheEmptyLandStaysAndTheRestComesFromItsSave() throws IOException {
        var save = new ShippedSave(DUNGEON, world);
        ChunkPos pos = new ChunkPos(-32, 0);
        put(oldChunk(true));
        var turned = CHEST.setValue(net.minecraft.world.level.block.ChestBlock.FACING, net.minecraft.core.Direction.EAST);
        var own = Optional.of(with(today(java.util.Map.of(5, turned)), chest("the player's")));
        assertNotNull(save.instead(pos, own));
        assertNull(ShippedSave.stands(own));
        CompoundTag taken = ShippedSave.taken(own, with(today(java.util.Map.of(5, CHEST, 6, STONE, 4000, STONE)), chest("the save's")));
        assertEquals(turned, OriginalChunks.stateAt(taken, new BlockPos(5, 64, 0)));
        assertEquals(STONE, OriginalChunks.stateAt(taken, new BlockPos(6, 64, 0)));
        assertEquals(STONE, OriginalChunks.stateAt(taken, new BlockPos(0, 79, 10)));
        assertEquals(1, taken.getList("block_entities", 10).size());
        assertEquals("the player's", taken.getList("block_entities", 10).getCompound(0).getString("held"));
    }

    @Test
    void anEmptiedChestStaysEmptyAndOnlyABrokenOneComesBack() {
        CompoundTag ships = with(today(java.util.Map.of(5, CHEST, 6, STONE)), chest("the save's"));
        var emptied = chest("");
        emptied.remove("held");
        var taken = ShippedSave.taken(Optional.of(with(today(java.util.Map.of(5, CHEST)), emptied)), ships.copy());
        assertEquals(List.of(emptied), List.copyOf(taken.getList("block_entities", 10)));
        // a chest that stands there without data of its own is not filled either
        taken = ShippedSave.taken(Optional.of(today(java.util.Map.of(5, CHEST))), ships.copy());
        assertEquals(0, taken.getList("block_entities", 10).size());
        // broken in the empty land: nothing says that there was one
        taken = ShippedSave.taken(Optional.of(today(java.util.Map.of())), ships.copy());
        assertEquals("the save's", taken.getList("block_entities", 10).getCompound(0).getString("held"));
    }

    /** Land taken over by a build that did not mark it, with a tunnel in it: all that is left of it is in the save, and it must not fill up again. */
    @Test
    void landWithATunnelInItStaysAsItIsAndIsNotAskedAgain() throws IOException {
        var save = new ShippedSave(DUNGEON, world);
        ChunkPos pos = new ChunkPos(-32, 0);
        put(oldChunk(true));
        var own = Optional.of(with(today(java.util.Map.of(5, CHEST, 6, STONE)), chest("the player's")));
        assertNotNull(save.instead(pos, own));
        CompoundTag stands = ShippedSave.stands(own), same = stands.copy();
        assertNull(save.instead(pos, Optional.of(stands)));
        same.remove("neoforge:attachments");
        assertEquals(own.get(), same);
        // dug out to the last block later on
        CompoundTag dug = today(java.util.Map.of());
        dug.put("neoforge:attachments", stands.getCompound("neoforge:attachments"));
        assertNull(save.instead(pos, Optional.of(dug)));
    }

    /** Chests and the like a player placed: one that is not in the save at its place is enough, and no land comes back round any of them. */
    @Test
    void landWithAPlayersOwnChestStaysEmpty() throws IOException {
        ChunkPos pos = new ChunkPos(-32, 0);
        put(oldChunk(true));
        BlockState dropper = Blocks.DROPPER.defaultBlockState();
        var alone = with(today(java.util.Map.of(5, CHEST)), chest("the player's"));
        var besideTheMods = with(today(java.util.Map.of(5, CHEST, 9, dropper)), chest("the mod's"));
        for (var own : List.of(alone, besideTheMods)) {
            for (var ships : own == alone ? List.of(java.util.Map.of(5, STONE, 6, STONE), java.util.Map.of(5, dropper, 6, STONE), java.util.Map.of(6, STONE))
                    : List.of(java.util.Map.of(5, CHEST, 6, STONE), java.util.Map.of(5, CHEST, 9, STONE), java.util.Map.of(5, CHEST, 9, CHEST))) {
                assertNull(ShippedSave.stands(Optional.of(own)), "only the save can tell");
                CompoundTag taken = ShippedSave.taken(Optional.of(own), today(ships));
                assertEquals(own.get("sections"), taken.get("sections"));
                assertEquals(own.get("block_entities"), taken.get("block_entities"));
                assertNull(new ShippedSave(DUNGEON, world).instead(pos, Optional.of(taken)));
            }
        }
    }

    /** Without data of their own: built in land that was empty or dug out. */
    @Test
    void whatAPlayerBuiltStays() {
        var own = today(java.util.Map.of(6, STONE));
        assertEquals(own.get("sections"), ShippedSave.stands(Optional.of(own)).get("sections"));
    }

    @Test
    void aChunkIsTakenOverOnceWhateverIsDugAwayInIt() throws IOException {
        var save = new ShippedSave(DUNGEON, world);
        ChunkPos pos = new ChunkPos(-32, 0);
        put(oldChunk(true));
        assertNull(ShippedSave.stands(Optional.empty()));
        CompoundTag mark = ShippedSave.taken(Optional.empty(), today(java.util.Map.of(5, CHEST, 6, STONE))).getCompound("neoforge:attachments");
        for (var left : List.of(java.util.Map.of(5, CHEST), java.util.Map.<Integer, BlockState>of())) {
            CompoundTag own = today(left);
            assertNotNull(save.instead(pos, Optional.of(own)));
            own.put("neoforge:attachments", mark);
            assertNull(save.instead(pos, Optional.of(own)));
        }
    }
}
