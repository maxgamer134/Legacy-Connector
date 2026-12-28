package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.data.CompatComponents;

/** A Fabric mod makes its trades in the entry point, before the layer's own component type is in the registry. */
class EarlyTradesTest {
    @Test
    void theRuleNeedsNoRegistryEntry() {
        GameBoot.vanilla(); // the game alone: the layer registers nothing
        ItemStack shown = new ItemStack(Items.EMERALD, 3);
        assertSame(shown, OldTradeCosts.shown(shown));
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        var cost = OldTradeCosts.tagHeld(sword);
        assertEquals(2, cost.components().asPatch().getPatch(CompatComponents.TRADE_RULE).orElseThrow());
        assertEquals(true, OldTradeCosts.takes(cost, sword, false));
    }

    private static final class GameBoot {
        static void vanilla() {
            net.minecraft.SharedConstants.tryDetectVersion();
            org.kylebeep.legacyconnector.GameForTests.boot();
        }
    }
}
