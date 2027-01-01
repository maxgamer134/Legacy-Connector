package legacyconnector.v1_7_10.net.minecraft.stats;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityList;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityEnderPearl;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.network.NetworkManager;
import legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect;
import net.minecraft.stats.Stats;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The statistics per block and item of Minecraft 1.7.10, and a few single answers of its classes. */
class FiguresPerItem1710Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    /** By name, so that the test also runs where nothing fills them. */
    private static void fill() {
        try {
            StatList.class.getMethod("mcc$fill").invoke(null);
        } catch (NoSuchMethodException e) {
            // nothing does
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static Object modern(StatBase stat) {
        assertNotNull(stat, "no figure");
        try {
            return StatBase.class.getMethod("mcc$modern").invoke(stat);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static StatBase mined(Block block) {
        return StatList.mineBlockStatArray[Block.getIdFromBlock(block)];
    }

    @Test
    void everyBlockAndItemHasItsFigure() {
        fill();
        assertSame(Stats.BLOCK_MINED.get(net.minecraft.world.level.block.Blocks.CHEST), modern(mined(Blocks.chest)));
        assertEquals("stat.mineBlock." + Block.getIdFromBlock(Blocks.chest), mined(Blocks.chest).statId);
        assertSame(Item.getItemFromBlock(Blocks.chest), ((StatCrafting) mined(Blocks.chest)).func_150959_a());
        int stick = Item.getIdFromItem(Items.stick), sword = Item.getIdFromItem(Items.iron_sword);
        assertSame(Stats.ITEM_USED.get(net.minecraft.world.item.Items.STICK), modern(StatList.objectUseStats[stick]));
        assertSame(Stats.ITEM_CRAFTED.get(net.minecraft.world.item.Items.STICK), modern(StatList.objectCraftStats[stick]));
        assertNull(StatList.objectBreakStats[stick], "a stick does not wear out");
        assertSame(Stats.ITEM_BROKEN.get(net.minecraft.world.item.Items.IRON_SWORD), modern(StatList.objectBreakStats[sword]));
        assertTrue(StatList.itemStats.contains(StatList.objectUseStats[stick]));
        assertFalse(StatList.itemStats.contains(StatList.objectUseStats[Item.getIdFromItem(Item.getItemFromBlock(Blocks.chest))]), "blocks are in the other list");
        assertTrue(StatList.objectMineStats.contains(mined(Blocks.chest)));
        assertSame(mined(Blocks.chest), StatList.getOneShotStat(mined(Blocks.chest).statId));
        assertNotNull(mined(Blocks.chest).getStatName());
    }

    @Test
    void twoStatesOfABlockCountAsOne() {
        fill();
        assertNotNull(mined(Blocks.furnace));
        assertSame(mined(Blocks.furnace), mined(Blocks.lit_furnace));
        assertSame(mined(Blocks.dirt), mined(Blocks.grass));
    }

    @Test
    void askedAgainNothingIsThereTwiceAndAModsOwnStays() {
        fill();
        int all = StatList.allStats.size(), items = StatList.itemStats.size(), blocks = StatList.objectMineStats.size();
        StatBase own = new StatBase("stat.answers.own", null);
        StatList.objectUseStats[31999] = own;
        try {
            fill();
            assertSame(own, StatList.objectUseStats[31999]);
            assertEquals(all, StatList.allStats.size());
            assertEquals(items, StatList.itemStats.size());
            assertEquals(blocks, StatList.objectMineStats.size());
        } finally {
            StatList.objectUseStats[31999] = null;
        }
    }

    /** Splash potion of regeneration's three quarters: the times of 1.7.10's own PotionHelper by the damage value. */
    @Test
    void aSplashPotionLastsAsLongAsItsValueSays() {
        for (int value : new int[] {8193, 16385, 8194, 16386, 16388}) {
            var asked = Items.potionitem.getEffects(new ItemStack(Items.potionitem, 1, value));
            var told = Items.potionitem.getEffects(value);
            assertEquals(1, asked.size());
            assertEquals(((PotionEffect) told.get(0)).getDuration(), ((PotionEffect) asked.get(0)).getDuration(), "" + value);
        }
        var luck = ItemStack.mcc$wrap(net.minecraft.world.item.alchemy.PotionContents.createItemStack(net.minecraft.world.item.Items.POTION, net.minecraft.world.item.alchemy.Potions.LUCK));
        assertEquals(1, Items.potionitem.getEffects(luck).size(), "a potion of a newer game");
    }

    @Test
    void aConnectionWithoutAnEndIsNotOpen() {
        assertFalse(new NetworkManager(true).isChannelOpen());
    }

    @Test
    void theEnderPearlHasItsName() {
        assertSame(EntityEnderPearl.class, EntityList.stringToClassMapping.get("ThrownEnderpearl"));
        assertEquals("ThrownEnderpearl", EntityList.classToStringMapping.get(EntityEnderPearl.class));
        assertSame(EntityEnderPearl.class, EntityList.IDtoClassMapping.get(14));
    }

    @Test
    void theKindsOfSandstoneAndQuartzHaveTheirNames() {
        assertArrayEquals(new String[] {"default", "chiseled", "smooth"}, legacyconnector.v1_7_10.net.minecraft.block.BlockSandStone.field_150157_a);
        assertArrayEquals(new String[] {"default", "chiseled", "lines"}, legacyconnector.v1_7_10.net.minecraft.block.BlockQuartz.field_150191_a);
    }
}
