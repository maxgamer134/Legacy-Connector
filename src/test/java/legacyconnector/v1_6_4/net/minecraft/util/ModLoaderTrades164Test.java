package legacyconnector.v1_6_4.net.minecraft.util;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import legacyconnector.v1_6_4.net.minecraft.src.ModLoader;
import legacyconnector.v1_6_4.net.minecraft.src.TradeEntry;
import legacyconnector.v1_7_10.cpw.mods.fml.common.registry.VillagerRegistry;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityVillager;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.village.MerchantRecipe;
import legacyconnector.v1_7_10.net.minecraft.village.MerchantRecipeList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * {@code ModLoader.addTrade}. What the seeds give was worked out from the draws of the original (chance, then the amount within the item's range, the
 * larger number left out), not from this code. Each test has a profession of its own: nothing takes a trade back.
 */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class ModLoaderTrades164Test {
    private static final IdRegistry.Resolver NO_OBJECTS = new IdRegistry.Resolver() {
        public Object block(String n) { return null; }
        public Object item(String n) { return null; }
        public Object biome(String f) { return null; }
        public Object potion(String f) { return null; }
        public Object enchantment(String f) { return null; }
    };

    private Map<Object, Object> bought, sold;
    private Item[] items;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void open() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        items = new Item[IdRegistry.Kind.ITEM.size];
        items[263] = Items.coal;
        items[264] = Items.diamond;
        items[267] = Items.iron_sword;
        items[280] = Items.stick;
        items[297] = Items.bread;
        items[339] = Items.paper;
        Ids.useForTest(IdRegistry.vanilla(NO_OBJECTS).logTo(s -> {}), new Block[IdRegistry.Kind.BLOCK.size], items);
        bought = new HashMap<>(EntityVillager.villagersSellingList);
        sold = new HashMap<>(EntityVillager.blacksmithSellingList);
    }

    @AfterEach
    @SuppressWarnings("unchecked")
    void close() {
        EntityVillager.villagersSellingList.clear();
        EntityVillager.villagersSellingList.putAll(bought);
        EntityVillager.blacksmithSellingList.clear();
        EntityVillager.blacksmithSellingList.putAll(sold);
        Ids.forgetForTest();
    }

    private static String offers(int profession, Random random) {
        var list = new MerchantRecipeList();
        VillagerRegistry.manageVillagerTrades(list, null, profession, random);
        var out = new StringBuilder();
        for (Object o : list) {
            var r = (MerchantRecipe) o;
            out.append(r.getItemToBuy().mcc$count()).append(' ').append(name(r.getItemToBuy().getItem())).append(" > ")
                    .append(r.getItemToSell().mcc$count()).append(' ').append(name(r.getItemToSell().getItem())).append("; ");
        }
        return out.toString();
    }

    private static String name(Item item) {
        return item == Items.coal ? "coal" : item == Items.diamond ? "diamond" : item == Items.stick ? "stick" : item == Items.bread ? "bread"
                : item == Items.paper ? "paper" : item == Items.iron_sword ? "sword" : item == Items.emerald ? "emerald" : String.valueOf(item);
    }

    @Test
    void villagersOfferWhatModsAdded() {
        ModLoader.addTrade(5, new TradeEntry(263, 0.5F, true)); // the game's 16 to 24
        ModLoader.addTrade(5, new TradeEntry(264, 1.0F, false, 3, 6));
        ModLoader.addTrade(5, new TradeEntry(280, 1.0F, true)); // no range
        ModLoader.addTrade(5, new TradeEntry(297, 1.0F, false)); // the game's -4 to -2: loaves for one emerald
        ModLoader.addTrade(5, new TradeEntry(339, 0.0F, true)); // never
        Object[][] expected = {
            {0L, "4 emerald > 1 diamond; 1 stick > 1 emerald; 1 emerald > 4 bread; ", 0.1170066F},
            {1L, "4 emerald > 1 diamond; 1 stick > 1 emerald; 1 emerald > 4 bread; ", 0.6588672F},
            {42L, "3 emerald > 1 diamond; 1 stick > 1 emerald; 1 emerald > 3 bread; ", 0.70771056F},
            {12345L, "20 coal > 1 emerald; 3 emerald > 1 diamond; 1 stick > 1 emerald; 1 emerald > 4 bread; ", 0.23552376F}};
        for (Object[] row : expected) {
            var random = new Random((Long) row[0]);
            assertEquals(row[1], offers(5, random), "seed " + row[0]);
            assertEquals((Float) row[2], random.nextFloat(), "draws of seed " + row[0]);
        }
    }

    /** Forge up to 1.6.4 looked up the item with the number 250 here, the sword's durability. */
    @Test
    void aToolIsOfferedItself() {
        ModLoader.addTrade(4, new TradeEntry(267, 1.0F, false, 5, 5));
        assertEquals("5 emerald > 1 sword; ", offers(4, new Random(0)));
    }

    /** An item made after the trade was added is offered too; a number nothing has is left out. */
    @Test
    void theItemIsLookedUpWhenAVillagerAsks() {
        ModLoader.addTrade(3, new TradeEntry(5000, 1.0F, true));
        assertEquals("", offers(3, new Random(0)));
        items[5000] = Items.emerald;
        assertEquals("1 emerald > 1 emerald; ", offers(3, new Random(0)));
    }

    @Test
    void thereAreSixProfessions() {
        var entry = new TradeEntry(280, 1.0F, true);
        assertThrows(ArrayIndexOutOfBoundsException.class, () -> ModLoader.addTrade(6, entry));
        assertThrows(ArrayIndexOutOfBoundsException.class, () -> ModLoader.addTrade(-1, entry));
        assertEquals(0, entry.min);
        assertEquals(0, entry.max);
    }
}
