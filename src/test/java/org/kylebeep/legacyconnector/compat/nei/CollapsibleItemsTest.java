package org.kylebeep.legacyconnector.compat.nei;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import legacyconnector.v1_7_10.codechicken.nei.CollapsibleItems;
import legacyconnector.v1_7_10.codechicken.nei.util.ItemStackFilterParser;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import net.neoforged.fml.loading.FMLPaths;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;

/** NEI's file of item groups and the filters it is written in. */
class CollapsibleItemsTest {
    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static boolean in(String filter, ItemStack stack) {
        return ItemStackFilterParser.parse(filter).matches(stack);
    }

    @Test
    void aFilterNamesAPartOfAnItemsNameAndItsDamage() {
        ItemStack orange = new ItemStack(Blocks.wool, 1, 1), white = new ItemStack(Blocks.wool, 1, 0), stone = new ItemStack(Blocks.stone, 1, 0);
        assertTrue(in("minecraft:WOOL", orange));
        assertFalse(in("minecraft:wool", stone));
        assertTrue(in("minecraft:wool 1-15", orange));
        assertFalse(in("minecraft:wool 1-15", white));
        assertFalse(in("minecraft:wool !1", orange));
        assertTrue(in("minecraft:wool 0-15,!1", white));
        assertTrue(in("minecraft:stone | minecraft:wool 1", orange));
        assertTrue(in("minecraft:stone,minecraft:wool 0", stone));
        assertTrue(in("r/^minecraft:wo+l$/", white));
        assertFalse(in("r/^minecraft:(wool|glass)$/", white), "NEI cuts at every bar, in a pattern too");
        assertTrue(in("<minecraft:wool:1>", orange));
        assertFalse(in("<minecraft:wool:1>", white));
        assertNull(ItemStackFilterParser.parse("  "));
    }

    @Test
    void aFilterAsksForSavedData() {
        ItemStack plain = new ItemStack(Items.stick), marked = new ItemStack(Items.stick);
        NBTTagCompound tag = new NBTTagCompound(), inner = new NBTTagCompound();
        inner.setString("kind", "Oak");
        tag.setTag("wood", inner);
        marked.setTagCompound(tag);
        assertTrue(in("tag.wood.kind=oak", marked));
        assertFalse(in("tag.wood.kind=birch", marked));
        assertFalse(in("tag.wood.kind=oak", plain));
        assertTrue(in("tag.wood.kind=", plain));
    }

    /** One line with a place that is not in a list took all groups away: its filter threw in the middle of making them. */
    @Test
    void aPlaceThatIsNotInAListHoldsNothingAndTheOtherGroupsStay(@TempDir Path game) throws Exception {
        ItemStack marked = new ItemStack(Items.stick);
        var list = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList();
        list.appendTag(new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagString("Oak"));
        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag("woods", list);
        marked.setTagCompound(tag);
        assertTrue(in("tag.woods.0=oak", marked));
        for (String place : List.of("1", "-1", "first", "99999999999")) {
            assertFalse(in("tag.woods." + place + "=oak", marked), place);
            assertTrue(in("tag.woods." + place + "=", marked), place);
        }
        FMLPaths.loadAbsolutePaths(game);
        Path file = FMLPaths.CONFIGDIR.get().resolve("NEI/collapsibleitems.cfg");
        Files.createDirectories(file.getParent());
        Files.write(file, List.of("tag.woods.7=oak", "minecraft:stick"));
        CollapsibleItems.load();
        assertEquals(1, CollapsibleItems.getGroupIndex(marked));
    }

    /** A filter of a mod's own that fails. */
    @Test
    void aFilterThatFailsCostsOnlyItsGroup() {
        var bad = new CollapsibleItems.GroupItem() {};
        bad.setFilter(stack -> {
            throw new IllegalStateException("for the test");
        }, "bad");
        assertFalse(bad.matches(new ItemStack(Items.stick)));
    }

    @Test
    void theFilesLinesAreGroupsInTheirOrder(@TempDir Path game) throws Exception {
        FMLPaths.loadAbsolutePaths(game);
        Path file = FMLPaths.CONFIGDIR.get().resolve("NEI/collapsibleitems.cfg");
        Files.createDirectories(file.getParent());
        Files.write(file, List.of("# wool", "minecraft:wool 1-15 # but white", "", "; {\"unlocalizedName\": \"item.stick.name\", \"expanded\": true}", "minecraft:stick",
                "minecraft:wool"));
        CollapsibleItems.load();
        assertTrue(CollapsibleItems.mcc$hasFile());
        assertEquals(3, CollapsibleItems.mcc$groups().size());
        assertEquals(0, CollapsibleItems.getGroupIndex(new ItemStack(Blocks.wool, 1, 4)));
        assertEquals(2, CollapsibleItems.getGroupIndex(new ItemStack(Blocks.wool, 1, 0)));
        assertEquals(1, CollapsibleItems.getGroupIndex(new ItemStack(Items.stick)));
        assertEquals(-1, CollapsibleItems.getGroupIndex(new ItemStack(Blocks.stone)));
        assertTrue(CollapsibleItems.isExpanded(1));
        assertFalse(CollapsibleItems.isExpanded(0));
    }

    @Test
    void aLineWithoutAFilterLeavesTheNameToTheNextGroup(@TempDir Path game) throws Exception {
        FMLPaths.loadAbsolutePaths(game);
        Path file = FMLPaths.CONFIGDIR.get().resolve("NEI/collapsibleitems.cfg");
        Files.createDirectories(file.getParent());
        Files.write(file, List.of("; {\"expanded\": true}", "|", "minecraft:stick", "minecraft:wool"));
        CollapsibleItems.load();
        assertEquals(2, CollapsibleItems.mcc$groups().size());
        assertTrue(CollapsibleItems.isExpanded(0));
        assertFalse(CollapsibleItems.isExpanded(1));
    }
}
