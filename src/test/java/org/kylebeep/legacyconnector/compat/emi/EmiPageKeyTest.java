package org.kylebeep.legacyconnector.compat.emi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.compat.nei.NeiBridge;

/** Of the recipes a handler gives for each item asked, EMI adds a page once; two stacks of an item with other data have a page each. */
class EmiPageKeyTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static Object page(String name) {
        var stack = new ItemStack(Items.STICK);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return LegacyConnectorEmiPlugin.key(new NeiBridge.Recipe(List.of(), List.of(new NeiBridge.Slot(60, 20, List.of(stack))), List.of(), null, 0, null));
    }

    @Test
    void theStacksDataIsPartOfThePage() {
        assertEquals(page("a"), page("a"));
        assertNotEquals(page("a"), page("b"));
    }
}
