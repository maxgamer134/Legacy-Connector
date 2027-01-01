package org.kylebeep.legacyconnector.compat.forestry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.original.OriginalIds;
import org.kylebeep.legacyconnector.v1_7_10.bridge.OriginalBlocks1710;

/** A swarm's hive of an original world keeps what moved in; here shroomlight stands for Forestry CE's hive, and items of the game for the bees. */
class OldHivesTest {
    private static final BlockPos POS = new BlockPos(3, 70, -5);
    private static HolderLookup.Provider registries;
    private final OriginalBlocks1710 world = new OriginalBlocks1710();

    @BeforeAll
    static void boot(@TempDir java.nio.file.Path folder) {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var id = ResourceLocation.fromNamespaceAndPath("forestry", "hive");
        if (!BuiltInRegistries.BLOCK_ENTITY_TYPE.containsKey(id)) { // no unit test loads Forestry CE
            ((MappedRegistry<?>) BuiltInRegistries.BLOCK_ENTITY_TYPE).unfreeze();
            Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id, BlockEntityType.Builder.of(BarrelBlockEntity::new, Blocks.SHROOMLIGHT).build(null));
        }
        CompoundTag root = new CompoundTag(), fml = new CompoundTag();
        fml.put("ItemData", new ListTag());
        root.put("Data", new CompoundTag());
        root.put("FML", fml);
        OriginalIds.onLevelRead(root, folder.resolve("level.dat"));
        OriginalBlocks1710.originalTile(OldHives.TILE, new OldHives());
    }

    @AfterAll
    static void noWorld() {
        OriginalIds.forget();
    }

    private static CompoundTag stack(int slot, int id, int count) {
        CompoundTag c = new CompoundTag();
        c.putByte("Slot", (byte) slot);
        c.putShort("id", (short) id);
        c.putByte("Count", (byte) count);
        c.putShort("Damage", (short) 0);
        return c;
    }

    private static CompoundTag hive(CompoundTag... stacks) {
        CompoundTag tile = new CompoundTag();
        tile.putString("id", "forestry.Swarm");
        tile.putInt("x", POS.getX());
        tile.putInt("y", POS.getY());
        tile.putInt("z", POS.getZ());
        ListTag list = new ListTag();
        list.addAll(java.util.List.of(stacks));
        tile.put("Contained", list);
        return tile;
    }

    private CompoundTag hosted(CompoundTag tile) {
        return world.blockEntity(Blocks.SHROOMLIGHT.defaultBlockState(), POS, tile, registries);
    }

    @Test
    void whatMovedInStaysInItsSlots() {
        CompoundTag hosted = hosted(hive(stack(1, 263, 3), stack(0, 264, 1)));
        assertNotNull(hosted);
        assertEquals("forestry:hive", hosted.getString("id"));
        assertEquals(POS, new BlockPos(hosted.getInt("x"), hosted.getInt("y"), hosted.getInt("z")));
        ListTag bees = hosted.getList("Contained", Tag.TAG_COMPOUND);
        assertEquals(2, bees.size());
        String[] expected = {"1 minecraft:diamond", "3 minecraft:coal"};
        for (int i = 0; i < 2; i++) {
            assertEquals(i, bees.getCompound(i).getInt("Slot"));
            // as Forestry CE reads them: without the registries
            assertEquals(expected[i], ItemStack.CODEC.parse(NbtOps.INSTANCE, bees.getCompound(i)).getOrThrow().toString());
        }
        assertFalse(world.untouched(hosted, hive()), "its bees are in it");
    }

    /** A wild hive has the same tile entity: nothing is set aside for it. */
    @Test
    void aWildHiveHoldsNothing() {
        CompoundTag hosted = hosted(hive());
        assertNotNull(hosted);
        assertTrue(hosted.getList("Contained", Tag.TAG_COMPOUND).isEmpty());
        assertTrue(world.untouched(hosted, hive(stack(0, 264, 1))), "what an earlier conversion set aside still comes back");
    }

    /** All or nothing: the world keeps the old data, and no bee is dropped in silence. */
    @Test
    void whatCannotBeTakenOverIsKept() {
        assertNull(hosted(hive(stack(0, 264, 1), stack(1, 4000, 1))), "nobody knows the item");
        assertNull(hosted(hive(stack(2, 264, 1))), "no such slot");
        assertNull(world.blockEntity(Blocks.STONE.defaultBlockState(), POS, hive(stack(0, 264, 1)), registries), "not a hive");
    }
}
