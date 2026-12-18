package legacyconnector.v1_12_2.net.minecraftforge.client.model;

import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.ModelResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * An item that registers a plain model name and a ModelResourceLocation of the same name must not
 * break the copy of its variants: the 1.12.2 equals is one-sided (a ResourceLocation equals the ModelResourceLocation, not the reverse), and
 * Set.copyOf rejected the pair as a "duplicate element", which failed the whole 1.12.2 asset pack (every 1.12.2 mod lost its item models).
 */
class ItemVariantsCopyTest {
    @Test
    void plainNameAndVariantOfTheSameNameBothSurviveTheCopy() {
        Item item = new Item();
        ResourceLocation plain = new ResourceLocation("testmod", "measuring_cup");
        ModelResourceLocation inventory = new ModelResourceLocation("testmod:measuring_cup", "inventory");
        assertTrue(plain.equals(inventory), "precondition: the one-sided 1.12.2 equals");
        assertFalse(inventory.equals(plain), "precondition: the one-sided 1.12.2 equals");

        // plain name first: Set.copyOf compared plain.equals(variant), which is true, and threw
        Item plainFirst = new Item();
        ModelLoader.registerItemVariants(plainFirst, plain, inventory);
        var variants = assertDoesNotThrow(() -> ModelLoader.mcc$itemVariants(plainFirst));
        assertEquals(List.of(plain, inventory), List.copyOf(variants), "both names, in registration order");
        assertThrows(UnsupportedOperationException.class, () -> variants.add(plain), "the copy stays read-only");

        ModelLoader.registerItemVariants(item, inventory, plain);
        assertEquals(List.of(inventory, plain), List.copyOf(ModelLoader.mcc$itemVariants(item)));
    }
}
