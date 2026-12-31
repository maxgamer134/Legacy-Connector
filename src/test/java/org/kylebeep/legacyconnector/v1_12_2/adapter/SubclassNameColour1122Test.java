package org.kylebeep.legacyconnector.v1_12_2.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.TextColor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.VanillaSubclasses1122;

/** A mod's golden apple keeps ItemAppleGold's name colour. */
class SubclassNameColour1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theNameHasTheRarityColourOfTheClassItExtends() {
        var name = ItemNames1122.name(new VanillaSubclasses1122.Apple(), net.minecraft.world.item.ItemStack.EMPTY, 0);
        assertEquals(TextColor.fromLegacyFormat(ChatFormatting.AQUA), name.getStyle().getColor());
    }
}
