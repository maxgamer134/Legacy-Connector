package legacyconnector.v1_7_10.net.minecraft.block;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** #328: a machine that keeps the ore block it mined hands back a deepslate ore, not the stone one. */
class DeepslateOreDrops1710Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @Test
    void aCompletedCaptureBelongsToTheCallerNotTheBlock() {
        var block = legacyconnector.v1_7_10.net.minecraft.init.Blocks.iron_ore;
        block.captureDrops(true);
        var captured = block.capturedDrops.get();
        assertSame(captured, block.captureDrops(false));
        block.captureDrops(true);
        org.junit.jupiter.api.Assertions.assertNotSame(captured, block.captureDrops(false));
    }

    @Test
    void aDeepslateOreIsTheOreLegacyCodeAsksAbout() {
        var iron = legacyconnector.v1_7_10.net.minecraft.init.Blocks.iron_ore;
        assertTrue(iron.mcc$showsAs(Blocks.IRON_ORE.defaultBlockState(), 0));
        assertTrue(iron.mcc$showsAs(Blocks.DEEPSLATE_IRON_ORE.defaultBlockState(), 0));
        assertFalse(iron.mcc$showsAs(Blocks.DEEPSLATE_GOLD_ORE.defaultBlockState(), 0));
        assertFalse(iron.mcc$showsAs(Blocks.AIR.defaultBlockState(), 0));
    }

    /** What a machine keeps of the drop is the deepslate ore, and legacy code reads it as the iron ore it knows. */
    @Test
    void theOreBlockKeepsItsRock() {
        var shown = org.kylebeep.legacyconnector.core.OldOreDrops.asBefore(Blocks.DEEPSLATE_IRON_ORE.defaultBlockState(), new net.minecraft.world.item.ItemStack(Items.RAW_IRON));
        var legacy = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(shown);
        assertSame(legacyconnector.v1_7_10.net.minecraft.item.Item.getItemFromBlock(legacyconnector.v1_7_10.net.minecraft.init.Blocks.iron_ore), legacy.getItem());
        assertSame(Items.DEEPSLATE_IRON_ORE, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern(legacy).getItem());
    }

    /** What StackCopies makes of {@code new ItemStack(from.itemID, 3, from.getItemDamage())} and of a slot that is added to. */
    @Test
    void aStackMovedByHandKeepsItsRockAndDoesNotJoinTheStoneOre() {
        var from = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(Items.DEEPSLATE_IRON_ORE, 5));
        var stone = new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(from.getItem(), 3, from.getItemDamage());
        assertSame(Items.IRON_ORE, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern(stone).getItem());
        assertTrue(stone.isItemEqual(from));
        assertFalse(stone.mcc$mergesWith(from));
        var made = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$sameForm(new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(from.getItem(), 3, from.getItemDamage()), from);
        assertSame(Items.DEEPSLATE_IRON_ORE, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern(made).getItem());
        assertSame(3, made.mcc$count());
        assertTrue(made.mcc$mergesWith(from));
    }
}
