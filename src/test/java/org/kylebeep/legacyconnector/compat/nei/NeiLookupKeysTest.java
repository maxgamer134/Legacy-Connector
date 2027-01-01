package org.kylebeep.legacyconnector.compat.nei;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import legacyconnector.v1_7_10.codechicken.nei.PositionedStack;
import legacyconnector.v1_7_10.codechicken.nei.recipe.TemplateRecipeHandler;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.WorldStateReset;

/** A handler answers for the stack NEI hands it, its data included; what it answered is kept only as long as the recipes stand. */
class NeiLookupKeysTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        NeiRecipeIdsTest.bootstrap();
    }

    @BeforeEach
    void forget() {
        NeiBridge.forgetLookups();
        ByData.asked = 0;
    }

    private static ItemStack stick(int recipes) {
        var tag = new CompoundTag();
        tag.putInt("recipes", recipes);
        var stack = new ItemStack(Items.STICK);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return stack;
    }

    @Test
    void stacksThatDifferInTheirDataAreAskedApart() {
        var handler = new ByData();
        for (boolean usage : new boolean[] {false, true}) {
            assertEquals(1, NeiBridge.lookup(handler, stick(1), usage).size());
            assertEquals(3, NeiBridge.lookup(handler, stick(3), usage).size());
            assertEquals(0, NeiBridge.lookup(handler, new ItemStack(Items.STICK), usage).size());
        }
    }

    @Test
    void equalStacksAreAskedOnce() {
        var handler = new ByData();
        var first = NeiBridge.lookup(handler, stick(2), false);
        int asked = ByData.asked;
        assertEquals(first, NeiBridge.lookup(handler, stick(2).copyWithCount(5), false));
        assertEquals(asked, ByData.asked);
    }

    @Test
    void theAnswersAreForgottenWithTheWorld() {
        var handler = new ByData();
        NeiBridge.lookup(handler, stick(1), false);
        int asked = ByData.asked;
        WorldStateReset.clientLoggedOut();
        NeiBridge.lookup(handler, stick(1), false);
        assertEquals(2 * asked, ByData.asked);
    }

    private static NeiBridge.Recipe makes(ItemStack result) {
        var coal = new NeiBridge.Slot(10, 20, List.of(new ItemStack(Items.COAL)));
        return new NeiBridge.Recipe(List.of(coal), List.of(new NeiBridge.Slot(60, 20, List.of(result))), List.of(), null, 0, null);
    }

    /** One stack's recipe is registered, the other's found by asking: the viewer shows the first for its own stack only. */
    @Test
    void aFoundRecipeIsNotTheRegisteredOneOfAStackWithOtherData() {
        var registered = List.of(makes(stick(1)));
        var other = List.of(makes(stick(2)));
        assertEquals(other, NeiBridge.withoutRegistered(other, registered, stick(2), false));
        assertEquals(List.of(), NeiBridge.withoutRegistered(List.of(makes(stick(1))), registered, stick(1), false), "the same page once");
    }

    @Test
    void metadataZeroIsNoData() {
        var zero = new ItemStack(Items.STICK);
        zero.set(org.kylebeep.legacyconnector.core.data.CompatComponents.legacyMeta(), 0);
        assertEquals(NeiBridge.data(new ItemStack(Items.STICK)), NeiBridge.data(zero));
    }

    /** As many recipes as the stack's data says. */
    public static final class ByData extends TemplateRecipeHandler {
        static int asked;

        @Override public String getRecipeName() { return "By data"; }
        @Override public String getGuiTexture() { return null; }
        @Override public String getOverlayIdentifier() { return "bydata"; }

        @Override
        public void loadCraftingRecipes(String outputId, Object... results) {
            if ("item".equals(outputId)) load((legacyconnector.v1_7_10.net.minecraft.item.ItemStack) results[0]);
        }

        @Override
        public void loadUsageRecipes(String inputId, Object... ingredients) {
            if ("item".equals(inputId)) load((legacyconnector.v1_7_10.net.minecraft.item.ItemStack) ingredients[0]);
        }

        private void load(legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
            asked++;
            int n = stack.getTagCompound() == null ? 0 : stack.getTagCompound().getInteger("recipes");
            for (int i = 0; i < n; i++) {
                arecipes.add(new CachedRecipe() {
                    @Override public PositionedStack getIngredient() {
                        return new PositionedStack(new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.coal), 10, 20, false);
                    }
                    @Override public PositionedStack getResult() {
                        return new PositionedStack(new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.diamond), 60, 20, false);
                    }
                });
            }
        }
    }
}
