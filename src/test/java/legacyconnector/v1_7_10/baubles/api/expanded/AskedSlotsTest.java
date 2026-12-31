package legacyconnector.v1_7_10.baubles.api.expanded;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_7_10.baubles.api.BaubleType;
import legacyconnector.v1_7_10.cpw.mods.fml.common.Loader;
import legacyconnector.v1_7_10.cpw.mods.fml.common.LoaderState;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.compat.curios.BaubleSlotLayout;

/** Mods name kinds of bauble slots and ask for slots of them while they pre-initialize; each gets a Curios slot. */
class AskedSlotsTest {
    private LoaderState before;

    @BeforeEach
    void preInitialization() {
        before = Loader.instance().getLoaderState();
        BaubleExpandedSlots.mcc$reset();
        Loader.mcc$setState(LoaderState.PREINITIALIZATION);
    }

    @AfterEach
    void reset() {
        BaubleExpandedSlots.mcc$reset();
        Loader.mcc$setState(before);
    }

    private record Worn(BaubleType kind, String... names) implements IBaubleExpanded {
        @Override public String[] getBaubleTypes(ItemStack stack) { return names; }
        @Override public BaubleType getBaubleType(ItemStack stack) { return kind; }
        @Override public void onWornTick(ItemStack stack, EntityLivingBase player) {}
        @Override public void onEquipped(ItemStack stack, EntityLivingBase player) {}
        @Override public void onUnequipped(ItemStack stack, EntityLivingBase player) {}
        @Override public boolean canEquip(ItemStack stack, EntityLivingBase player) { return true; }
        @Override public boolean canUnequip(ItemStack stack, EntityLivingBase player) { return true; }
    }

    private static Set<String> slotsOf(String... names) {
        return BaubleSlotLayout.now().slotsOf(new Worn(null, names), null);
    }

    @Test
    void aKindOfAModsOwnGetsItsSlots() {
        assertFalse(BaubleExpandedSlots.tryAssignSlotOfType("Test Canister"));
        assertTrue(BaubleExpandedSlots.tryRegisterType("Test Canister"));
        assertEquals(15, BaubleExpandedSlots.getIndexOfTypeInRegisteredTypes("Test Canister"));
        assertTrue(BaubleExpandedSlots.tryAssignSlotsUpToMinimum("Test Canister", 2));
        assertTrue(BaubleExpandedSlots.tryAssignSlotsUpToMinimum("Test Canister", 1));
        assertArrayEquals(new int[] {8, 9}, BaubleExpandedSlots.getIndexesOfAssignedSlotsOfType("Test Canister"));
        assertEquals(10, BaubleExpandedSlots.slotsCurrentlyUsed());
        assertEquals("Test Canister", BaubleExpandedSlots.getCurrentSlotAssignments()[9]);

        BaubleSlotLayout layout = BaubleSlotLayout.now();
        assertEquals(10, layout.size());
        assertEquals("test_canister", layout.id(9));
        assertEquals(1, layout.index(9));
        assertEquals(2, layout.sizes().get("test_canister"));
        assertEquals(Set.of("test_canister"), slotsOf("Test Canister"));
        assertTrue(slotsOf("universal").containsAll(Set.of("ring", "necklace", "test_canister")));
        assertTrue(BaubleType.UNIVERSAL.hasSlot(9));
    }

    @Test
    void anItemWithNamesIsNotAskedForItsOldKind() {
        ItemStack none = null;
        assertEquals(Set.of(), BaubleSlotLayout.now().slotsOf(new Worn(BaubleType.RING, "wings"), none));
        assertEquals(Set.of("ring"), BaubleSlotLayout.now().slotsOf(new Worn(BaubleType.RING, (String[]) null), none));
    }

    @Test
    void standardKindsHaveTheirCuriosSlot() {
        assertEquals(Set.of(), slotsOf("cape", "wings")); // nobody asked for a slot
        for (String kind : List.of("cape", "gauntlet", "wings", "shield", "ring")) assertTrue(BaubleExpandedSlots.tryAssignSlotOfType(kind), kind);
        assertEquals(Set.of("back", "wings"), slotsOf("cape", "wings"));
        assertEquals(Set.of("hands"), slotsOf("gauntlet"));
        assertEquals(3, BaubleSlotLayout.now().sizes().get("ring"));
        assertEquals("ring", BaubleSlotLayout.now().id(12));
        assertEquals(2, BaubleSlotLayout.now().index(12));
        assertArrayEquals(new int[] {1, 2, 12}, BaubleType.RING.getValidSlots());
    }

    /** The layer's views always have a head slot: the first one a mod asks for is that. */
    @Test
    void aFixedPlaceIsTheFirstOneAskedFor() {
        assertEquals(0, BaubleExpandedSlots.totalCurrentlyAssignedSlotsOfType("head"));
        assertTrue(BaubleExpandedSlots.tryAssignSlotOfType("head"));
        assertEquals(8, BaubleExpandedSlots.slotsCurrentlyUsed());
        assertEquals(1, BaubleExpandedSlots.totalCurrentlyAssignedSlotsOfType("head"));
        assertTrue(BaubleExpandedSlots.tryAssignSlotsUpToMinimum("head", 2));
        assertArrayEquals(new int[] {4, 8}, BaubleExpandedSlots.getIndexesOfAssignedSlotsOfType("head"));
        assertTrue(BaubleExpandedSlots.tryUnassignSlotsDownToMaximum("head", 0));
        assertFalse(BaubleExpandedSlots.tryUnassignSlotOfType("head"));
        assertEquals(8, BaubleExpandedSlots.slotsCurrentlyUsed());
        assertFalse(BaubleExpandedSlots.tryUnassignSlotsDownToMaximum("ring", 1), "the first four are in every pack");
        Loader.mcc$setState(LoaderState.AVAILABLE);
        assertEquals(1, BaubleExpandedSlots.totalCurrentlyAssignedSlotsOfType("body"));
    }

    @Test
    void unknownIsNoKindToAskFor() {
        assertFalse(BaubleExpandedSlots.tryRegisterType(""));
        assertFalse(BaubleExpandedSlots.tryRegisterType(null));
        assertFalse(BaubleExpandedSlots.tryAssignSlotOfType("unknown"));
        assertFalse(BaubleExpandedSlots.tryAssignSlotsUpToMinimum("ring", 0));
        assertEquals("", BaubleExpandedSlots.getTypeFromBaubleType(null));
        assertEquals("belt", BaubleExpandedSlots.getTypeFromBaubleType(BaubleType.BELT));
    }

    @Test
    void theTooltipAsksForShiftAndThenListsTheKinds() {
        Map<String, String> texts = Map.of("slot.ring", "Finger");
        List<String> lines = new ArrayList<>();
        BaubleItemHelper.mcc$slotLines(lines, new String[] {"ring", " wings ", null, "", "ring"}, false, k -> texts.getOrDefault(k, k));
        assertEquals(1, lines.size());
        assertTrue(lines.get(0).contains("SHIFT"), lines.toString());
        lines.clear();
        BaubleItemHelper.mcc$slotLines(lines, new String[] {"ring", " wings ", null, "", "ring"}, true, k -> texts.getOrDefault(k, k));
        assertEquals(List.of("Finger,", "\u00a7aWings\u00a77"), lines.subList(1, lines.size()));
    }

    @Test
    void aSlotCuriosDoesNotKnowHasAName() {
        BaubleExpandedSlots.tryAssignSlotOfType("quiver");
        assertEquals("Quiver", BaubleSlotLayout.nameOf("quiver", k -> null));
        assertEquals("Arrows", BaubleSlotLayout.nameOf("quiver", Map.of("slot.quiver", "\u00a7aArrows\u00a77")::get));
        assertNull(BaubleSlotLayout.nameOf("wings", k -> null));
    }
}
