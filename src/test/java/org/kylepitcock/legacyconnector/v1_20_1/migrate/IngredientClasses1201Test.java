package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.crafting.CompoundIngredient;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;
import net.neoforged.neoforge.common.crafting.DifferenceIngredient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Legacy code told Forge's custom ingredients apart by class: {@code getClass() == Ingredient.class} meant "vanilla". A script mod used it as the default
 * of "can take part in recipe filter matching", and its mixins answered for Forge's own subclasses: NBT ones yes, compound/intersection the AND of their
 * children, difference base AND subtracted. Here that logic runs on top of the layer's helpers the way the translated mod does (the interface default
 * asks the custom part first, which carries the moved mixin method) and gives the 1.19.2 answers.
 */
class IngredientClasses1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** A mod's own custom ingredient (a subclass of the layer's AbstractIngredient, as on Forge). */
    static final class OwnIngredient extends legacyconnector.v1_20_1.net.minecraftforge.common.crafting.AbstractIngredient {
        @Override
        public legacyconnector.v1_20_1.net.minecraftforge.common.crafting.IIngredientSerializer<? extends Ingredient> getSerializer() {
            return null;
        }
    }

    /** The mod's default with the dispatch the loader prepends, and its moved mixin methods (keyed by the carrier's class). */
    static boolean canMatch(Ingredient i) {
        Object part = IngredientClasses1201.customPart(i);
        if (part instanceof DifferenceIngredient d) return canMatch(d.base()) && canMatch(d.subtracted());
        if (part instanceof CompoundIngredient c) return c.children().stream().allMatch(IngredientClasses1201Test::canMatch);
        if (part instanceof DataComponentIngredient) return true;
        return IngredientClasses1201.classOf(i) == Ingredient.class;
    }

    @Test
    void aPlainVanillaIngredientIsVanilla() {
        Ingredient stone = Ingredient.of(Items.STONE);
        assertSame(Ingredient.class, IngredientClasses1201.classOf(stone));
        assertNull(IngredientClasses1201.customPart(stone));
        assertTrue(canMatch(stone));
    }

    @Test
    void aCompoundWithACustomChildCannotMatch() {
        Ingredient own = new OwnIngredient();
        assertEquals(OwnIngredient.class, IngredientClasses1201.classOf(own), "a legacy subclass is its own class");
        assertNull(IngredientClasses1201.customPart(own));
        Ingredient compound = CompoundIngredient.of(Ingredient.of(Items.STONE), own);
        assertEquals(CompoundIngredient.class, IngredientClasses1201.classOf(compound), "the wrapper answers the class of the Forge subclass it was");
        assertFalse(canMatch(compound));
        assertTrue(canMatch(CompoundIngredient.of(Ingredient.of(Items.STONE), Ingredient.of(Items.DIRT))));
        assertFalse(canMatch(DifferenceIngredient.of(Ingredient.of(Items.STONE), own)));
        assertTrue(canMatch(DifferenceIngredient.of(Ingredient.of(Items.STONE), Ingredient.of(Items.DIRT))));
    }

    @Test
    void anNbtIngredientCanMatch() {
        ItemStack named = new ItemStack(Items.DIAMOND);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("x"));
        Ingredient nbt = DataComponentIngredient.of(true, named);
        assertEquals(DataComponentIngredient.class, IngredientClasses1201.classOf(nbt));
        assertTrue(canMatch(nbt));
        assertFalse(DataComponentMap.EMPTY.has(DataComponents.CUSTOM_NAME));
    }

    @Test
    void anyOtherObjectKeepsItsClass() {
        assertSame(String.class, IngredientClasses1201.classOf("x"));
        assertNull(IngredientClasses1201.customPart("x"));
        assertNull(IngredientClasses1201.customPart(null));
    }
}
