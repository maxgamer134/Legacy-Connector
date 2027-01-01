package legacyconnector.v1_7_10.baubles.common;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import legacyconnector.v1_7_10.baubles.api.BaubleType;
import legacyconnector.v1_7_10.baubles.api.expanded.BaubleExpandedSlots;
import legacyconnector.v1_7_10.baubles.api.expanded.IBaubleExpanded;
import legacyconnector.v1_7_10.baubles.common.container.InventoryBaubles;
import legacyconnector.v1_7_10.baubles.common.container.SlotBauble;
import legacyconnector.v1_7_10.baubles.common.lib.ItemStackHelper;
import legacyconnector.v1_7_10.cpw.mods.fml.common.Loader;
import legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.compat.curios.BaubleSlotLayout;
import org.kylebeep.legacyconnector.v1_7_10.bridge.PlainBaubles;

/** A pack that lists its bauble slots in {@code Baubles.cfg}: exactly these, in this order, with its stack limits and its rule for the universal slot. */
class BaublesConfigTest {
    private static final String FILE = """
            general {
                I:soulBoundEnchantments <
                    8
                    82
                 >
            }

            menu {
                B:manualSlotSelection=%s
            }

            override {
                S:slotStackLimitOverrides <
                    test_heart=10
                    ring=many
                    nobodys=4
                    belt
                 >
                S:slotTypeOverrides <
                    amulet
                    ring
                    nobodys
                    Test Terminal
                    test_heart
                    universal
                 >
                S:slotUniversalOverrides <
                    ring
                    nobodys
                 >
            }
            """;
    @TempDir Path folder;
    private LoaderState before;

    @BeforeEach
    void start() throws ReflectiveOperationException {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        before = Loader.instance().getLoaderState();
        back();
        Loader.mcc$setState(LoaderState.PREINITIALIZATION);
        assertTrue(BaubleExpandedSlots.tryRegisterType("Test Terminal"));
        assertTrue(BaubleExpandedSlots.tryRegisterType("test_heart"));
        assertTrue(BaubleExpandedSlots.tryAssignSlotOfType("test_heart"));
    }

    @AfterEach
    void end() throws ReflectiveOperationException {
        back();
        Loader.mcc$setState(before);
    }

    private static void back() throws ReflectiveOperationException {
        BaublesConfig.mcc$reset();
        var reset = BaubleExpandedSlots.class.getDeclaredMethod("mcc$reset");
        reset.setAccessible(true);
        reset.invoke(null);
    }

    private void read(boolean manual) throws java.io.IOException {
        Path file = Files.writeString(folder.resolve("Baubles.cfg"), FILE.formatted(manual));
        String written = Files.readString(file);
        Loader.mcc$setState(LoaderState.INITIALIZATION);
        BaublesConfig.mcc$read(file.toFile());
        assertEquals(written, Files.readString(file), "the pack's file stays as it is");
    }

    private static final class Bauble extends BaubleItemBase {
        private final String[] kinds;

        Bauble(String... kinds) { this.kinds = kinds; }

        @Override public String[] getBaubleTypes(ItemStack stack) { return kinds; }
        @Override public BaubleType getBaubleType(ItemStack stack) { return null; }
    }

    @Test
    void theListReplacesWhatTheModsAskedFor() throws java.io.IOException {
        read(true);
        assertArrayEquals(new String[] {"amulet", "ring", "unknown", "Test Terminal", "test_heart", "universal"}, BaubleExpandedSlots.getCurrentSlotAssignments());
        BaubleSlotLayout layout = BaubleSlotLayout.now();
        assertEquals(6, layout.size());
        assertEquals("", layout.id(2));
        assertEquals("test_terminal", layout.id(3));
        assertEquals(Set.of("necklace", "ring", "test_terminal", "test_heart", "universal"), layout.sizes().keySet());
    }

    @Test
    void whatGoesWhere() throws java.io.IOException {
        read(true);
        BaubleSlotLayout layout = BaubleSlotLayout.now();
        assertEquals(Set.of("ring", "universal"), layout.slotsOf(new Bauble("ring"), null));
        assertEquals(Set.of("necklace"), layout.slotsOf(new Bauble("amulet"), null));
        assertEquals(Set.of(), layout.slotsOf(new Bauble("belt"), null), "the pack has taken that slot away");
        assertEquals(layout.sizes().keySet(), layout.slotsOf(new Bauble("universal"), null));
        assertTrue(BaublesConfig.canTypeFitSlot("ring", "universal"));
        assertFalse(BaublesConfig.canTypeFitSlot("amulet", "universal"));
        assertFalse(BaublesConfig.canTypeFitSlot(null, "universal"));
        assertArrayEquals(new String[] {"ring", "universal", "belt"}, BaublesConfig.getDisplayTypesWithUniversalOverrides(new String[] {" ring", null, "belt"}));
        ItemStack ring = new ItemStack(new Bauble("ring"));
        assertTrue(PlainBaubles.takes(5, ring));
        assertFalse(PlainBaubles.takes(0, ring));
    }

    @Test
    void theLimitsOfTheSlots() throws java.io.IOException {
        read(true);
        assertEquals(10, BaublesConfig.getStackLimitForSlotType("test_heart"));
        assertEquals(1, BaublesConfig.getStackLimitForSlotType("ring"));
        assertEquals(1, BaublesConfig.getStackLimitForSlotType("nobodys"));
        var inventory = new InventoryBaubles(null);
        assertEquals(10, new SlotBauble(inventory, "test_heart", 4, 0, 0).getSlotStackLimit());
        assertEquals(1, new SlotBauble(inventory, BaubleType.RING, 1, 0, 0).getSlotStackLimit());
        assertTrue(new SlotBauble(inventory, "universal", 5, 0, 0).isItemValid(new ItemStack(new Bauble("ring"))));
        assertFalse(new SlotBauble(inventory, "universal", 5, 0, 0).isItemValid(new ItemStack(new Bauble("amulet"))));
    }

    @Test
    void theBaublesThatStayOnADeadPlayer() throws java.io.IOException {
        ItemStack ring = new ItemStack(new Bauble("ring"));
        ItemStack bound = new ItemStack(new Bauble("ring"));
        ItemStack other = new ItemStack(new Bauble("ring"));
        bound.setTagCompound(enchanted(82));
        other.setTagCompound(enchanted(83));
        assertFalse(ItemStackHelper.isSoulBound(bound), "no enchantment is listed");
        read(false);
        assertTrue(ItemStackHelper.isSoulBound(bound));
        assertFalse(ItemStackHelper.isSoulBound(other));
        assertFalse(ItemStackHelper.isSoulBound(ring));
    }

    private static NBTTagCompound enchanted(int id) {
        var entry = new NBTTagCompound();
        entry.setShort("id", (short) id);
        entry.setShort("lvl", (short) 1);
        var list = new NBTTagList();
        list.appendTag(entry);
        var tag = new NBTTagCompound();
        tag.setTag("ench", list);
        return tag;
    }

    @Test
    void aSlotNamesItsKind() {
        var inventory = new InventoryBaubles(null);
        assertEquals("test_heart", new SlotBauble(inventory, "test_heart", 4, 0, 0).getSlotType());
        assertEquals("ring", new SlotBauble(inventory, BaubleType.RING, 1, 0, 0).getSlotType());
    }

    @Test
    void aListThatIsNotSwitchedOnOrNoFileChangesNoSlot() throws java.io.IOException {
        String[] asked = BaubleExpandedSlots.getCurrentSlotAssignments();
        read(false);
        assertArrayEquals(asked, BaubleExpandedSlots.getCurrentSlotAssignments());
        assertEquals(10, BaublesConfig.getStackLimitForSlotType("test_heart"));
        BaublesConfig.mcc$read(folder.resolve("none.cfg").toFile());
        assertArrayEquals(asked, BaubleExpandedSlots.getCurrentSlotAssignments());
        assertFalse(Files.exists(folder.resolve("none.cfg")));
    }

    @Test
    void theBaseClassOfItems() {
        var item = new Bauble("ring");
        assertTrue(item instanceof IBaubleExpanded);
        assertEquals(1, item.getItemStackLimit());
        assertTrue(item.hasEffect(null, 0));
        assertTrue(item.canEquip(null, null) && item.canUnequip(null, null));
    }
}
