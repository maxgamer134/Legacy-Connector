package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallTorchBlock;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.flatten.VanillaFlattening;

/** A world of a build that gave a mod's torch a name of its own: its torches stand as they stood. */
class SwappedNamesTest {
    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
    }

    private static CompoundTag saved(String name, String meta) {
        var tag = new CompoundTag();
        tag.putString("Name", name);
        if (meta != null) {
            var properties = new CompoundTag();
            properties.putString("meta", meta);
            tag.put("Properties", properties);
        }
        return tag;
    }

    private static CompoundTag chunk(CompoundTag... palette) {
        var list = new ListTag();
        for (CompoundTag entry : palette) list.add(entry);
        var states = new CompoundTag();
        states.put("palette", list);
        var section = new CompoundTag();
        section.put("block_states", states);
        var sections = new ListTag();
        sections.add(section);
        var chunk = new CompoundTag();
        chunk.put("sections", sections);
        return chunk;
    }

    @Test
    void whatStoodThereStays() {
        var old = ResourceLocation.fromNamespaceAndPath("swappednamestest", "torch");
        int torch = VanillaFlattening.blockId("torch");
        SwappedNames.add(old, meta -> VanillaFlattening.state(torch, meta));
        try {
            assertSame(Blocks.TORCH, BuiltInRegistries.BLOCK.get(old), "the world is not told that it is gone");
            var chunk = chunk(saved("minecraft:stone", null), saved(old.toString(), "1"), saved(old.toString(), "5"), saved("othermod:torch", "2"));
            SwappedNames.chunk(chunk);
            var palette = chunk.getList("sections", 10).getCompound(0).getCompound("block_states").getList("palette", 10);
            assertEquals(4, palette.size());
            assertEquals(saved("minecraft:stone", null), palette.get(0));
            assertEquals(NbtUtils.writeBlockState(Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.EAST)), palette.get(1));
            assertEquals(NbtUtils.writeBlockState(Blocks.TORCH.defaultBlockState()), palette.get(2));
            assertEquals(saved("othermod:torch", "2"), palette.get(3));
            assertTrue(chunk.getBoolean("shouldSave"));
            // a state an entity carries
            assertSame(Blocks.WALL_TORCH, SavedBlockStates.now(Blocks.TORCH.defaultBlockState(), saved(old.toString(), "3")).getBlock());
        } finally {
            SwappedNames.forget(old);
        }
        var other = chunk(saved(old.toString(), "1"));
        SwappedNames.chunk(other);
        assertFalse(other.contains("shouldSave"));
        assertNull(SwappedNames.now(saved(old.toString(), "1")));
    }

    /** The upper half of an old tall plant had metadata 8 whatever it grew on, also across two sections. */
    @Test
    void anUpperHalfIsThatOfThePlantBelow() {
        var old = ResourceLocation.fromNamespaceAndPath("swappednamestest", "double_plant");
        int plant = VanillaFlattening.blockId("double_plant");
        SwappedNames.add(old, meta -> VanillaFlattening.state(plant, meta));
        try {
            var chunk = chunk(saved("minecraft:air", null), saved(old.toString(), "0"), saved(old.toString(), "1"), saved(old.toString(), "8"));
            var lowest = chunk.getList("sections", 10).getCompound(0);
            var over = chunk(saved("minecraft:air", null), saved(old.toString(), "8")).getList("sections", 10).getCompound(0);
            lowest.putByte("Y", (byte) 4);
            over.putByte("Y", (byte) 5);
            chunk.getList("sections", 10).add(over);
            int[] low = new int[4096], high = new int[4096];
            low[5] = 1; // a sunflower at y 0, a lilac beside it
            low[5 + 256] = 3;
            low[6] = 2;
            low[6 + 256] = 3;
            low[7 + 3840] = 2; // a lilac whose upper half is in the next section
            high[7] = 1;
            lowest.getCompound("block_states").putLongArray("data", new net.minecraft.util.SimpleBitStorage(4, 4096, low).getRaw());
            over.getCompound("block_states").putLongArray("data", new net.minecraft.util.SimpleBitStorage(4, 4096, high).getRaw());

            SwappedNames.chunk(chunk);

            assertEquals("sunflower lower", at(lowest, 5));
            assertEquals("sunflower upper", at(lowest, 5 + 256));
            assertEquals("lilac lower", at(lowest, 6));
            assertEquals("lilac upper", at(lowest, 6 + 256));
            assertEquals("lilac lower", at(lowest, 7 + 3840));
            assertEquals("lilac upper", at(over, 7));
            assertEquals("air ", at(over, 8));
        } finally {
            SwappedNames.forget(old);
        }
    }

    private static String at(CompoundTag section, int cell) {
        var states = section.getCompound("block_states");
        var entry = states.getList("palette", 10).getCompound(new net.minecraft.util.SimpleBitStorage(4, 4096, states.getLongArray("data")).get(cell));
        return entry.getString("Name").replace("minecraft:", "") + " " + entry.getCompound("Properties").getString("half");
    }

    @Test
    void aBlockTheModStillHasIsNotTouched() {
        var name = ResourceLocation.withDefaultNamespace("stone");
        SwappedNames.add(name, meta -> Blocks.DIRT.defaultBlockState());
        assertNull(SwappedNames.now(saved("minecraft:stone", "1")));
    }
}
