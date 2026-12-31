package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Item;

/** The advanced tooltip's durability has 1.12.2's numbers, from the first use to the last, whoever knows the maximum. */
class DurabilityLine1122Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        EnchantmentRules1122Test.bootstrap();
    }

    private static final class PerStack extends Item {
        private final int max;

        PerStack(int max) {
            this.max = max;
            setMaxStackSize(1);
        }

        @Override
        public boolean isDamageable() {
            return true;
        }

        @Override
        public int getMaxDamage(ItemStack stack) {
            return max;
        }
    }

    /** "left / maximum" as shown for the damage, null without the line. */
    private static String shown(Item legacy, int damage) throws Exception {
        var registry = org.kylebeep.legacyconnector.util.OpenItemRegistry.open();
        Legacy1122Item modern;
        try {
            modern = new Legacy1122Item(legacy, 0, ItemBridge1122.properties(legacy));
        } finally {
            registry.restore();
        }
        var stack = new net.minecraft.world.item.ItemStack(net.minecraft.core.Holder.direct(modern));
        // the game counts such a stack as damageable by a mixin, which no unit test has: the component does it here
        if (ItemBridge1122.stackDurability(legacy)) stack.set(net.minecraft.core.component.DataComponents.MAX_DAMAGE, 1000);
        if (ItemBridge1122.stackDurability(legacy)) stack.set(net.minecraft.core.component.DataComponents.DAMAGE, 0);
        stack.setDamageValue(damage);
        // the line of ItemStack.getTooltipLines
        List<Component> lines = new ArrayList<>(List.of(Component.literal("name"),
                Component.translatable("item.durability", stack.getMaxDamage() - stack.getDamageValue(), stack.getMaxDamage())));
        var line = EventBridge1122.class.getDeclaredMethod("legacyDurabilityLine", ItemTooltipEvent.class);
        line.setAccessible(true);
        line.invoke(null, new ItemTooltipEvent(stack, null, lines, TooltipFlag.ADVANCED, net.minecraft.world.item.Item.TooltipContext.EMPTY));
        for (Component c : lines) if (c.getContents() instanceof TranslatableContents t && t.getKey().equals("item.durability")) return t.getArgs()[0] + " / " + t.getArgs()[1];
        return null;
    }

    @Test
    void theItemsMaximum() throws Exception {
        Item tool = new Item().setMaxDamage(100);
        assertEquals("99 / 100", shown(tool, 1));
        assertEquals("0 / 100", shown(tool, 100));
    }

    @Test
    void theStacksMaximum() throws Exception {
        assertEquals("99 / 100", shown(new PerStack(100), 1));
        assertEquals("1 / 100", shown(new PerStack(100), 99));
        assertEquals("0 / 100", shown(new PerStack(100), 100));
    }

    /** Both: the item has a maximum and answers another for its stacks. */
    @Test
    void bothMaximums() throws Exception {
        Item tool = new PerStack(100).setMaxDamage(10);
        assertEquals("99 / 100", shown(tool, 1));
        assertEquals("0 / 100", shown(tool, 100));
    }

    @Test
    void noMaximumNoLine() throws Exception {
        assertEquals(null, shown(new PerStack(0).setMaxDamage(10), 1));
    }
}
