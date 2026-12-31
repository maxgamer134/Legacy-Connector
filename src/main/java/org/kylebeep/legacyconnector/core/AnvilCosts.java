package org.kylebeep.legacyconnector.core;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.AnvilUpdateEvent;

/** The cost an anvil starts from: what both stacks owe for earlier repairs. Forge gave it to the handlers up to 1.12.2; NeoForge's event starts at 0. */
public final class AnvilCosts {
    private AnvilCosts() {}

    public static int before(AnvilUpdateEvent e) {
        return (int) Math.min(Integer.MAX_VALUE, e.getCost() != 0 ? e.getCost() : (long) owed(e.getLeft()) + owed(e.getRight()));
    }

    static int owed(ItemStack stack) {
        return stack.getOrDefault(DataComponents.REPAIR_COST, 0);
    }
}
