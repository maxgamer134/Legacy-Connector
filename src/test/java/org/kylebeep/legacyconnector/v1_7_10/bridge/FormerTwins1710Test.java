package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.SwappedNames;
import org.kylebeep.legacyconnector.util.RegistryAsItWas;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;

/** A block that had deepslate forms in an earlier build and has none now: what a world holds of them is the block, of the same subtype and metadata. */
class FormerTwins1710Test {
    static {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    private RegistryAsItWas blocks, items;

    @BeforeEach
    void open() throws Exception {
        blocks = RegistryAsItWas.open(BuiltInRegistries.BLOCK);
        items = RegistryAsItWas.open(BuiltInRegistries.ITEM);
    }

    @AfterEach
    void takeOut() throws Exception {
        items.restore();
        blocks.restore();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("formertwins1710", path);
    }

    private static LegacyBlockAdapter slab(String path) {
        Block block = new Block(Material.rock);
        LegacyBlockAdapter base = LegacyBlockAdapter.create(block);
        block.mcc$modern = base.block();
        Registry.register(BuiltInRegistries.BLOCK, id(path), base.block());
        return base;
    }

    private static Item item(String path) {
        return Registry.register(BuiltInRegistries.ITEM, id(path), new Item(new Item.Properties()));
    }

    private static CompoundTag saved(String path, Integer meta) {
        var tag = new CompoundTag();
        tag.putString("Name", id(path).toString());
        if (meta != null) {
            var properties = new CompoundTag();
            properties.putString("meta", meta.toString());
            tag.put("Properties", properties);
        }
        return tag;
    }

    private static BlockState read(CompoundTag tag) {
        BlockState swapped = SwappedNames.now(tag);
        return swapped != null ? swapped : NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), tag);
    }

    @Test
    void theFormsOfABlockThatHasNoneNowAreTheBlock() {
        LegacyBlockAdapter base = slab("slab");
        LegacyBlockAdapter one = base.createMember(new int[] {1, 9}, 1), two = base.createMember(new int[] {2}, 2);
        Registry.register(BuiltInRegistries.BLOCK, id("slab_1"), one.block());
        Registry.register(BuiltInRegistries.BLOCK, id("slab_2"), two.block());
        LegacyBlockAdapter[] owners = new LegacyBlockAdapter[16];
        owners[1] = owners[9] = one;
        owners[2] = two;
        base.linkMembers(List.of(one, two), owners);
        Item plain = item("slab"), first = item("slab_1"), second = item("slab_2"), third = item("slab_3");

        assertEquals(8, BlockBridge.formerTwins(base, id("slab"), Map.of(0, plain, 1, first, 2, second, 3, third), d -> d));

        assertSame(base.block().defaultBlockState(), read(saved("slab_deepslate", 0)));
        assertSame(base.stateForMeta(8), read(saved("slab_deepslate", 8)), "the same metadata");
        assertSame(one.block().defaultBlockState(), read(saved("slab_deepslate_1", 1)));
        assertSame(base.stateForMeta(9), read(saved("slab_deepslate_1", 9)), "the upper half of the same subtype");
        assertSame(two.block().defaultBlockState(), read(saved("slab_deepslate_2", null)), "one metadata: saved without it");
        // the third subtype has no block of its own any more
        assertSame(base.stateForMeta(3), read(saved("slab_deepslate_3", null)));
        assertSame(base.stateForMeta(11), read(saved("slab_deepslate_3", 11)));
        // in a chest
        assertSame(plain, BuiltInRegistries.ITEM.get(id("slab_deepslate")));
        assertSame(first, BuiltInRegistries.ITEM.get(id("slab_1_deepslate")));
        assertSame(third, BuiltInRegistries.ITEM.get(id("slab_3_deepslate")));
        // no form had this name
        assertFalse(BuiltInRegistries.BLOCK.containsKey(BuiltInRegistries.BLOCK.resolve(id("slab_deepslate_7"))));
    }

    @Test
    void aFormThatIsThereIsItself() {
        LegacyBlockAdapter base = slab("ore");
        Block deep = new Block(Material.rock);
        var form = Registry.register(BuiltInRegistries.BLOCK, id("ore_deepslate"), LegacyBlockAdapter.create(deep).block());
        Item plain = item("ore"), formItem = item("ore_deepslate");

        assertEquals(0, BlockBridge.formerTwins(base, id("ore"), Map.of(0, plain), d -> d));

        assertSame(form, BuiltInRegistries.BLOCK.get(id("ore_deepslate")));
        assertSame(formItem, BuiltInRegistries.ITEM.get(id("ore_deepslate")));
    }
}
