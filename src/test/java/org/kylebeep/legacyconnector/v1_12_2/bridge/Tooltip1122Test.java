package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagString;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.player.ItemTooltipEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;

/** {@code ItemStack.getTooltip} with the lines 1.12.2 gave, read from its bytecode. */
class Tooltip1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
    }

    public static final class Lines {
        @SubscribeEvent
        public void tooltip(ItemTooltipEvent e) {
            e.getToolTip().add("from a handler");
        }
    }

    private static ItemStack sword(int hidden) {
        var stack = new ItemStack(Items.IRON_SWORD);
        var tag = new NBTTagCompound();
        var display = new NBTTagCompound();
        var lore = new NBTTagList();
        lore.appendTag(new NBTTagString("an old blade"));
        display.setTag("Lore", lore);
        tag.setTag("display", display);
        var blocks = new NBTTagList();
        blocks.appendTag(new NBTTagString("no_such_mod:nothing"));
        tag.setTag("CanDestroy", blocks);
        if (hidden != 0) tag.setInteger("HideFlags", hidden);
        stack.setTagCompound(tag);
        return stack;
    }

    @Test
    void aTooltipHasEveryLineOfTheOldGame() {
        var handler = new Lines();
        MinecraftForge.EVENT_BUS.register(handler);
        try {
            List<String> plain = sword(0).getTooltip(null, () -> false), advanced = sword(0).getTooltip(null, () -> true);
            assertTrue(plain.contains("\u00a75\u00a7oan old blade"), plain.toString());
            assertTrue(plain.contains("\u00a78missingno"), plain.toString());
            assertEquals("from a handler", plain.get(plain.size() - 1));
            assertTrue(advanced.get(0).matches("(?s).*\u00a7r \\(#\\d{4,}\\)"), advanced.get(0));
            assertFalse(sword(8).getTooltip(null, () -> false).contains("\u00a78missingno"), "hidden by the tag");
        } finally {
            MinecraftForge.EVENT_BUS.unregister(handler);
        }
    }
}
