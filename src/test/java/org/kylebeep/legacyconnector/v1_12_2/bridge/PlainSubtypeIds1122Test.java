package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Map;
import java.util.TreeMap;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs;
import legacyconnector.v1_12_2.net.minecraft.item.ItemBlock;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.NumberTablesReset;
import org.kylebeep.legacyconnector.core.NameMappings;

/** The ids of a block item's subtypes, through the registration: which one has the plain id, and where the id it had before leads. */
@ExtendWith(NumberTablesReset.class)
class PlainSubtypeIds1122Test {
    private static final String MOD = "plainids";

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        for (var registry : java.util.List.of(BuiltInRegistries.BLOCK, BuiltInRegistries.ITEM)) if (registry instanceof MappedRegistry<?> r) r.unfreeze();
    }

    @BeforeEach
    void fresh() throws Exception {
        learned(Map.of());
    }

    @AfterEach
    void reset() throws Exception {
        call(NameMappings.class, "configureForTest", new Class<?>[] {NameMappings.Kind.class, String.class}, NameMappings.Kind.BLOCK_ITEM, null);
        call(Class.forName("org.kylebeep.legacyconnector.core.LearnedNames"), "resetForTests", new Class<?>[0]);
    }

    private static void call(Class<?> owner, String name, Class<?>[] types, Object... args) throws Exception {
        var m = owner.getDeclaredMethod(name, types);
        m.setAccessible(true);
        m.invoke(null, args);
    }

    /** A new start whose file of learned names holds these (numbered path to name). */
    private static void learned(Map<String, String> names) throws Exception {
        call(NameMappings.class, "configureForTest", new Class<?>[] {NameMappings.Kind.class, String.class}, NameMappings.Kind.BLOCK_ITEM, null);
        Map<String, String> keyed = new TreeMap<>();
        names.forEach((k, v) -> keyed.put(MOD + "\t" + k, v));
        call(Class.forName("org.kylebeep.legacyconnector.core.LearnedNames"), "useForTests", new Class<?>[] {Map.class}, keyed);
    }

    /** Registers a block and its item, which lists these metadata values in this order; every subtype names itself after its value. */
    private static ItemBlock registered(String name, int... order) {
        Block block = new Block(Material.ROCK);
        block.setRegistryName(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(MOD, name));
        BlockBridge1122.register(block);
        ItemBlock item = new ItemBlock(block) {
            @Override public void getSubItems(CreativeTabs tab, NonNullList<ItemStack> items) {
                for (int meta : order) items.add(new ItemStack(this, 1, meta));
            }

            @Override public String getUnlocalizedName(ItemStack stack) { return "tile." + name + "_kind" + (char) ('a' + stack.getMetadata()); }
        };
        item.setHasSubtypes(true);
        item.setRegistryName(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(MOD, name));
        ItemBridge1122.register(item);
        NameMappings.aliasRenamedSubtypes();
        return item;
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD, path);
    }

    private static Item at(String path) {
        return BuiltInRegistries.ITEM.get(id(path));
    }

    /** The id of each subtype, without the block's own name. */
    private static Map<Integer, String> ids(ItemBlock item, String name, int... metas) {
        Map<Integer, String> out = new TreeMap<>();
        for (int meta : metas) out.put(meta, BuiltInRegistries.ITEM.getKey(ItemBridge1122.modern(item, meta)).getPath().replace(name, "*"));
        return out;
    }

    @Test
    void theOrderOfTheListChangesNoId() {
        assertEquals(ids(registered("egg_one", 3, 5), "egg_one", 3, 5), ids(registered("egg_two", 5, 3), "egg_two", 3, 5));
        assertEquals(ids(registered("egg_three", 0, 3), "egg_three", 0, 3), ids(registered("egg_four", 3, 0), "egg_four", 0, 3));
    }

    @Test
    void metadataZeroHasThePlainIdWhereverItIsListed() {
        ItemBlock item = registered("zero_last", 3, 0);
        assertSame(at("zero_last"), ItemBridge1122.modern(item, 0));
        assertNotSame(at("zero_last"), ItemBridge1122.modern(item, 3));
        assertSame(at("zero_last_3"), ItemBridge1122.modern(item, 3));
    }

    /** An earlier build gave 5 the plain id and 3 a name of its own; stacks of both numbers and of the name still load as 3 and 5. */
    @Test
    void theIdsTheLowestSubtypeHadLeadToThePlainOne() throws Exception {
        learned(Map.of("no_zero_3", "third_egg"));
        ItemBlock item = registered("no_zero", 5, 3);
        Item third = ItemBridge1122.modern(item, 3), fifth = ItemBridge1122.modern(item, 5);
        assertSame(at("no_zero"), third);
        assertSame(third, at("third_egg"));
        assertSame(third, at("no_zero_3"));
        assertNotSame(third, fifth);
        assertSame(fifth, at("no_zero_5"));
    }

    @Test
    void anIdOtherContentHasStaysItsOwn() throws Exception {
        Item named = net.minecraft.core.Registry.register(BuiltInRegistries.ITEM, id("shared_name"), new Item(new Item.Properties()));
        Item numbered = net.minecraft.core.Registry.register(BuiltInRegistries.ITEM, id("beside_3"), new Item(new Item.Properties()));
        learned(Map.of("beside_3", "shared_name"));
        ItemBlock item = registered("beside", 5, 3);
        assertSame(at("beside"), ItemBridge1122.modern(item, 3));
        assertSame(named, at("shared_name"));
        assertSame(numbered, at("beside_3"));
    }
}
