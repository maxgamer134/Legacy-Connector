package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The advanced tooltip's durability has 1.7.10's numbers: the modern maximum is one higher than the mod's. */
class DurabilityLine1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theModsOwnMaximum() throws Exception {
        var registry = org.kylebeep.legacyconnector.util.OpenItemRegistry.open();
        LegacyItemAdapter host;
        try {
            host = new LegacyItemAdapter(new Item().setMaxDamage(100), 0, new net.minecraft.world.item.Item.Properties().durability(101));
        } finally {
            registry.restore();
        }
        var stack = new net.minecraft.world.item.ItemStack(net.minecraft.core.Holder.direct(host));
        for (int damage : new int[] {1, 100}) {
            stack.setDamageValue(damage);
            List<Component> lines = new ArrayList<>(List.of(Component.translatable("item.durability", stack.getMaxDamage() - stack.getDamageValue(), stack.getMaxDamage())));
            ItemCallbacks.durabilityLine(stack, lines, true);
            var shown = (TranslatableContents) lines.get(0).getContents();
            assertEquals((100 - damage) + " / 100", shown.getArgs()[0] + " / " + shown.getArgs()[1]);
        }
    }
}
