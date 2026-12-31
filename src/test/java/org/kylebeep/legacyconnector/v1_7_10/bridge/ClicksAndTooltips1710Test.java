package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Event.Result;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagString;
import legacyconnector.v1_7_10.net.minecraft.util.StatCollector;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraft.core.component.DataComponents;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.AnvilCosts;
import org.kylebeep.legacyconnector.core.BlockClickOnce;
import org.kylebeep.legacyconnector.core.data.TestComponents;

/** A click, a tooltip and an anvil as 1.7.10 and Forge had them, read from their bytecode. */
class ClicksAndTooltips1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
    }

    @Test
    void aRefusedBlockKeepsTheItemToo() {
        assertTrue(EventBridge1710.itemRefusedToo(Result.DENY, Result.DEFAULT, false));
        assertTrue(EventBridge1710.itemRefusedToo(Result.DENY, Result.DENY, false));
        assertFalse(EventBridge1710.itemRefusedToo(Result.DENY, Result.ALLOW, false), "a handler allowed the item");
        assertFalse(EventBridge1710.itemRefusedToo(Result.DENY, Result.DEFAULT, true), "sneaking, the block was not asked");
        assertFalse(EventBridge1710.itemRefusedToo(Result.DEFAULT, Result.DEFAULT, false));
    }

    @Test
    void theRefusalHoldsForThatBlockUntilTheNextClick() {
        Object player = new Object();
        BlockClickOnce.refuseItem(player, "1,2,3", true);
        assertTrue(BlockClickOnce.itemRefused(player, "1,2,3"));
        assertFalse(BlockClickOnce.itemRefused(player, "1,2,4"));
        assertFalse(BlockClickOnce.itemRefused(new Object(), "1,2,3"));
        BlockClickOnce.refuseItem(player, "1,2,3", false);
        assertFalse(BlockClickOnce.itemRefused(player, "1,2,3"));
    }

    @Test
    void theAnvilStartsFromTheEarlierRepairs() {
        var left = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD);
        var right = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD);
        left.set(DataComponents.REPAIR_COST, 3);
        right.set(DataComponents.REPAIR_COST, 1);
        assertEquals(4, AnvilCosts.before(new AnvilUpdateEvent(left, right, "", 0L, null)));
        assertEquals(7, AnvilCosts.before(new AnvilUpdateEvent(left, right, "", 7L, null)));
    }

    public static final class Lines {
        @SubscribeEvent
        public void tooltip(ItemTooltipEvent e) {
            e.toolTip.add("from a handler");
        }
    }

    @Test
    void aTooltipHasEveryLineOfTheOldGame() {
        var stack = new ItemStack(Items.iron_sword);
        var tag = new NBTTagCompound();
        var display = new NBTTagCompound();
        var lore = new NBTTagList();
        lore.appendTag(new NBTTagString("an old blade"));
        display.setTag("Lore", lore);
        tag.setTag("display", display);
        tag.setBoolean("Unbreakable", true);
        stack.setTagCompound(tag);
        var handler = new Lines();
        MinecraftForge.EVENT_BUS.register(handler);
        try {
            List<String> plain = stack.getTooltip(null, false), advanced = stack.getTooltip(null, true);
            assertTrue(plain.contains("\u00a75\u00a7oan old blade"), plain.toString());
            assertTrue(plain.contains("\u00a79" + StatCollector.translateToLocal("item.unbreakable")), plain.toString());
            assertEquals("from a handler", plain.get(plain.size() - 1));
            assertTrue(advanced.get(0).matches("(?s).* \\(#\\d{4,}\\)"), advanced.get(0));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(handler);
        }
    }
}
