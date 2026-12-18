package legacyconnector.v1_6_4.net.minecraft.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemBlock;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylepitcock.legacyconnector.v1_6_4.bridge.ItemSwaps164;
import org.kylepitcock.legacyconnector.v1_7_10.adapter.LegacyItemAdapter;
import org.kylepitcock.legacyconnector.v1_7_10.bridge.ItemBridge;

/**
 * Item replacements of the numeric-id versions (1.2.5 to 1.6.4) between mods' items reach the item swap: an item constructed on an id its mod cleared
 * ({@code itemsList[id] = null}, then {@code new MyItem(id)}), an ItemBlock put in place of the one a block got (BuildCraft 1.4.7's
 * {@code CoreProxy.registerBlock}), and an item object stored into {@code itemsList} directly. An item constructed on a taken id is no replacement. Once
 * registered, the replacement runs in the replaced item's modern items.
 */
class NumericIdItemSwapTest {
    private static final IdRegistry.Resolver NO_OBJECTS = new IdRegistry.Resolver() {
        public Object block(String n) { return null; }
        public Object item(String n) { return null; }
        public Object biome(String f) { return null; }
        public Object potion(String f) { return null; }
        public Object enchantment(String f) { return null; }
    };

    static class Gem extends Item {}

    static class BetterGem extends Gem {}

    static class Slab extends Block {
        Slab() {
            super(Material.rock);
        }
    }

    static class OwnSlabItem extends ItemBlock {
        OwnSlabItem(Block block) {
            super(block);
        }
    }

    private static org.kylepitcock.legacyconnector.util.OpenItemRegistry items;

    @org.junit.jupiter.api.AfterAll
    static void closeItems() throws Exception {
        if (items != null) items.restore();
    }

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        items = org.kylepitcock.legacyconnector.util.OpenItemRegistry.open();
    }

    @BeforeEach
    void freshTables() {
        Ids.useForTest(IdRegistry.vanilla(NO_OBJECTS).logTo(s -> {}), new Block[IdRegistry.Kind.BLOCK.size], new Item[IdRegistry.Kind.ITEM.size]);
    }

    @Test
    void anItemConstructedOnAClearedIdReplacesTheItemThatHeldIt() {
        Gem original = new Gem();
        Ids.claimItem(original, 5000 - 256); // new Gem(4744): itemsList[5000]
        Ids.itemsList()[5000] = null;
        BetterGem replacement = new BetterGem();
        Ids.claimItem(replacement, 5000 - 256);
        assertEquals(5000, Ids.claimedItemId(replacement));
        assertSame(original, ItemSwaps164.pendingOriginal(replacement));
    }

    @Test
    void anItemBlockPutInPlaceOfABlocksItemKeepsTheBlocksIdAndReplacesIt() {
        Slab slab = new Slab();
        Ids.claimBlock(slab, 904);
        ItemBlock first = new ItemBlock(slab);
        Ids.claimItem(first, 904 - 256);
        assertEquals(904, Ids.claimedItemId(first));
        Ids.itemsList()[904] = null; // BuildCraft 1.4.7: clear, then construct its own ItemBlock on the block's id
        OwnSlabItem own = new OwnSlabItem(slab);
        Ids.claimItem(own, 904 - 256);
        assertEquals(904, Ids.claimedItemId(own), "the block's id, not a free item id");
        assertSame(own, Ids.itemsList()[904]);
        assertSame(first, ItemSwaps164.pendingOriginal(own));
    }

    @Test
    void anItemStoredIntoTheMirrorReplacesTheItemThatHeldIt() {
        Gem original = new Gem();
        Ids.claimItem(original, 5001 - 256);
        BetterGem replacement = new BetterGem();
        Ids.itemsList()[5001] = replacement; // an array store the table never sees
        assertEquals(1, Ids.reconcileItems());
        assertEquals(5001, Ids.claimedItemId(replacement));
        assertEquals(-1, Ids.claimedItemId(original));
        assertSame(original, ItemSwaps164.pendingOriginal(replacement));
        assertEquals(0, Ids.reconcileItems());
    }

    @Test
    void anItemConstructedOnATakenIdIsNoReplacement() {
        Gem first = new Gem();
        Ids.claimItem(first, 5002 - 256);
        BetterGem second = new BetterGem();
        Ids.claimItem(second, 5002 - 256);
        assertFalse(Ids.claimedItemId(second) == 5002);
        assertNull(ItemSwaps164.pendingOriginal(second));
        assertSame(first, Ids.item(5002));
    }

    @Test
    void theRegisteredReplacementRunsInTheReplacedItemsModernItems() {
        Gem original = new Gem();
        var modern = new LegacyItemAdapter(original, 0, new net.minecraft.world.item.Item.Properties());
        original.mcc$variants.put(0, modern);
        Ids.claimItem(original, 5003 - 256);
        Ids.itemsList()[5003] = null;
        BetterGem replacement = new BetterGem();
        Ids.claimItem(replacement, 5003 - 256);

        assertTrue(ItemSwaps164.adoptOnRegister(replacement)); // what the item bridge asks before registering
        assertSame(replacement, modern.legacyItem());
        assertSame(modern, replacement.mcc$variants.get(0));
        assertSame(replacement, ItemBridge.legacyItemOf(new net.minecraft.world.item.ItemStack(modern)));
        assertNull(ItemSwaps164.pendingOriginal(replacement));
        assertTrue(ItemSwaps164.adoptOnRegister(replacement)); // a second registration registers nothing either
    }

    @Test
    void aReplacedItemWithoutAModernItemLeavesTheReplacementToRegisterItself() {
        Gem original = new Gem(); // cleared before its mod registered it
        Ids.claimItem(original, 5004 - 256);
        Ids.itemsList()[5004] = null;
        BetterGem replacement = new BetterGem();
        Ids.claimItem(replacement, 5004 - 256);
        assertFalse(ItemSwaps164.adoptOnRegister(replacement));
        assertNull(ItemSwaps164.pendingOriginal(replacement));
    }
}
