package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs;
import legacyconnector.v1_12_2.net.minecraft.item.ItemBlock;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A block item whose kinds are listed only once every mod has loaded: its first kind stays the block's own item. */
class LateBlockKinds1122Test {
    /** Registry, field and value of what {@link #boot} opened. */
    private static final List<Object[]> OPEN = new ArrayList<>();

    private static org.kylebeep.legacyconnector.util.BlockItemCallback callback;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        for (var registry : new Object[] {BuiltInRegistries.BLOCK, BuiltInRegistries.ITEM}) {
            for (String name : new String[] {"frozen", "unregisteredIntrusiveHolders"}) {
                var field = MappedRegistry.class.getDeclaredField(name);
                field.setAccessible(true);
                OPEN.add(new Object[] {registry, field, field.get(registry)});
            }
            ((MappedRegistry<?>) registry).unfreeze();
        }
        callback = org.kylebeep.legacyconnector.util.BlockItemCallback.add();
    }

    @AfterAll
    static void close() throws Exception {
        if (callback != null) callback.remove();
        for (Object[] kept : OPEN) ((java.lang.reflect.Field) kept[1]).set(kept[0], kept[2]);
        OPEN.clear();
    }

    private static final class KindsItem extends ItemBlock {
        final TreeSet<Integer> kinds = new TreeSet<>();

        KindsItem(Block block) {
            super(block);
            setHasSubtypes(true);
        }

        @Override
        public void getSubItems(CreativeTabs tab, NonNullList<ItemStack> list) {
            for (int meta : kinds) list.add(new ItemStack(this, 1, meta));
        }
    }

    @Test
    void theFirstKindStaysTheBlocksOwnItem() {
        Block block = new Block(Material.ROCK);
        block.setRegistryName("latekinds", "machine");
        BlockBridge1122.register(block);
        KindsItem item = new KindsItem(block);
        item.setRegistryName("latekinds", "machine");
        ItemBridge1122.register(item);
        assertEquals(Set.of(0), ItemBridge1122.variants(item).keySet());
        var first = ItemBridge1122.modern(item, 0);
        assertSame(first, net.minecraft.world.item.Item.byBlock(BlockBridge1122.modern(block)));
        item.kinds.addAll(List.of(0, 1, 9));
        ItemBridge1122.completeSubtypes();
        assertEquals(Set.of(0, 1, 9), ItemBridge1122.variants(item).keySet());
        assertSame(first, ItemBridge1122.modern(item, 0));
        assertSame(first, net.minecraft.world.item.Item.byBlock(BlockBridge1122.modern(block)));
    }
}
