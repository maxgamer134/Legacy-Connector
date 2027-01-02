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
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A saved world a mod puts into its dimension's old folder. */
class ShippedSaveTest {
    private static final ResourceKey<Level> DUNGEON = dimension("dungeon"), PLAIN = dimension("plain");
    private static Supplier<List<OriginalLane>> before;

    @TempDir
    Path world;

    private static ResourceKey<Level> dimension(String name) {
        return ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("mod", name));
    }

    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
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
        // something is there, as after it was taken over: left alone
        assertNull(save.instead(pos, Optional.of(saved("minecraft:stone"))));
        assertNull(save.instead(new ChunkPos(-31, 0), Optional.empty()));
    }

    @Test
    void aChunkThatWasTakenOverStaysAsItIsWhenItIsDugOut() throws IOException {
        var save = new ShippedSave(DUNGEON, world);
        ChunkPos pos = new ChunkPos(-32, 0);
        put(oldChunk(true));
        CompoundTag mark = ShippedSave.marked(saved("minecraft:stone")).getCompound("neoforge:attachments");
        CompoundTag dugOut = saved("minecraft:air");
        assertNotNull(save.instead(pos, Optional.of(dugOut)), "without the mark: the dimension made it empty");
        dugOut.put("neoforge:attachments", mark);
        assertNull(save.instead(pos, Optional.of(dugOut)));
    }

    @Test
    void theMarkStandsBesideWhatTheChunkHas() {
        CompoundTag chunk = saved("minecraft:stone"), other = new CompoundTag();
        other.putInt("somemod:level", 3);
        chunk.put("neoforge:attachments", other);
        CompoundTag after = ShippedSave.marked(chunk).getCompound("neoforge:attachments");
        assertEquals(3, after.getInt("somemod:level"));
        assertEquals(2, after.size());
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
}
