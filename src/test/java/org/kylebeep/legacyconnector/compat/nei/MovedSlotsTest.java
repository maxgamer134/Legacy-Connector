package org.kylebeep.legacyconnector.compat.nei;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.awt.Point;
import java.util.List;
import legacyconnector.v1_7_10.codechicken.nei.PositionedStack;
import legacyconnector.v1_7_10.codechicken.nei.recipe.TemplateRecipeHandler;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A page whose handler moves its stacks (a list that scrolls): the viewer's slots follow. */
class MovedSlotsTest {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static final class Page extends TemplateRecipeHandler {
        final List<PositionedStack> others = List.of(new PositionedStack(new ItemStack(Items.iron_ingot), 100, 10), new PositionedStack(new ItemStack(Items.gold_ingot), 100, 28));

        @Override
        public String getRecipeName() {
            return "page";
        }

        @Override
        public String getGuiTexture() {
            return "page";
        }

        @Override
        public List<PositionedStack> getIngredientStacks(int recipe) {
            return List.of(new PositionedStack(new ItemStack(Items.coal), 10, 10));
        }

        @Override
        public PositionedStack getResultStack(int recipe) {
            return null;
        }

        @Override
        public List<PositionedStack> getOtherStacks(int recipe) {
            return others;
        }
    }

    @Test
    void slotsFollowTheirStacks() {
        Page page = new Page();
        var input = new NeiBridge.Slot(10, 10, List.of(), List.of(), SlotExtras.from(SlotExtras.INGREDIENT, 0));
        var first = new NeiBridge.Slot(100, 10, List.of(), List.of(), SlotExtras.from(SlotExtras.OTHER, 0));
        var second = new NeiBridge.Slot(100, 28, List.of(), List.of(), SlotExtras.from(SlotExtras.OTHER, 1));
        var own = new NeiBridge.Slot(100, 28, List.of(), List.of(), -1);
        var recipe = new NeiBridge.Recipe(List.of(input), List.of(first, second), List.of(own), page, 0, null);
        List<NeiBridge.Slot> slots = List.of(input, first, second, own);
        assertEquals(List.of(new Point(10, 10), new Point(100, 10), new Point(100, 28), new Point(100, 28)), SlotExtras.places(recipe, slots));
        page.others.get(0).rely = -10000;
        page.others.get(1).rely = 10;
        assertEquals(List.of(new Point(10, 10), new Point(100, -10000), new Point(100, 10), new Point(100, 28)), SlotExtras.places(recipe, slots));
    }
}
