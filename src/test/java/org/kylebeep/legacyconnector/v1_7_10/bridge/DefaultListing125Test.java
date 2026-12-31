package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemBlock;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.v1_6_4.bridge.Mc125Host;
import testmod1710.AsksItsItem1710.AndAnother;
import testmod1710.AsksItsItem1710.Asking;
import testmod1710.AsksItsItem1710.OneKind;

/** Minecraft 1.2.5's Forge: an item without a listing of its own lists itself when a mod asks it (Item.java.patch, addCreativeItems). */
class DefaultListing125Test {
    private static Set<Object> hosts;
    private Set<Object> before;

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void boot() throws Exception {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
        var field = Mc125Host.class.getDeclaredField("SINGLE_WORLD");
        field.setAccessible(true);
        hosts = (Set<Object>) field.get(null);
    }

    @BeforeEach
    void noneOfThatVersion() {
        before = Set.copyOf(hosts);
        hosts.clear();
    }

    @AfterEach
    void restore() {
        hosts.clear();
        hosts.addAll(before);
    }

    private static List<Integer> kinds(List<?> listed, Item of) {
        List<Integer> out = new ArrayList<>();
        for (Object o : listed) {
            assertSame(of, ((ItemStack) o).getItem());
            assertEquals(1, ((ItemStack) o).mcc$count());
            out.add(((ItemStack) o).getItemDamage());
        }
        return out;
    }

    private static List<Integer> asked(Item item) {
        Asking block = new Asking();
        block.item = item;
        ArrayList<Object> listed = new ArrayList<>();
        block.addCreativeItems(listed);
        return kinds(listed, item);
    }

    @Test
    void aBlockThatAsksItsItemIsListed() {
        Item item = new ItemBlock(new Asking());
        assertEquals(List.of(), asked(item), "a mod of a later version");
        Mc125Host.registerSingleWorld(Asking.class);
        assertEquals(List.of(0), asked(item));
    }

    @Test
    void anItemThatCallsSuperListsItselfToo() {
        Item item = new AndAnother();
        assertEquals(List.of(2), asked(item));
        Mc125Host.registerSingleWorld(AndAnother.class);
        assertEquals(List.of(0, 2), asked(item));
    }

    @Test
    void potionsAndEggsWereLeftToTheScreen() {
        Mc125Host.registerSingleWorld(Asking.class);
        assertEquals(List.of(), asked(Items.potionitem));
        assertEquals(List.of(), asked(Items.spawn_egg));
        assertEquals(List.of(0), asked(Items.apple));
    }

    /** The screen of 1.2.5 did not ask a block's item, so the block's own list stays as it is. */
    @Test
    void theLayersOwnQuestionAddsNothing() {
        Mc125Host.registerSingleWorld(OneKind.class);
        OneKind block = new OneKind();
        block.item = new ItemBlock(block);
        List<Object> listed = new ArrayList<>();
        block.item.getSubItems(block.item, null, listed);
        assertEquals(List.of(5), kinds(listed, block.item));
    }
}
