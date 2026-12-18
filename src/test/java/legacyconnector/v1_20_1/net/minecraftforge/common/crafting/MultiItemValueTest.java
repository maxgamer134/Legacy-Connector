package legacyconnector.v1_20_1.net.minecraftforge.common.crafting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.Stream;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Forge 1.20.1's {@code MultiItemValue}: an ingredient of several stacks, built the way mods built it ({@code new Ingredient(Stream.of(value))}). */
class MultiItemValueTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void ingredientOfAMultiItemValueMatchesEachStack() {
        MultiItemValue value = new MultiItemValue(List.of(new ItemStack(Items.IRON_PICKAXE), new ItemStack(Items.DIAMOND_PICKAXE)));
        Ingredient ingredient = new Ingredient(Stream.of(value));

        assertTrue(ingredient.test(new ItemStack(Items.IRON_PICKAXE)));
        assertTrue(ingredient.test(new ItemStack(Items.DIAMOND_PICKAXE)));
        assertFalse(ingredient.test(new ItemStack(Items.STONE_PICKAXE)));
        assertEquals(2, ingredient.getItems().length);
        assertEquals(2, value.getItems().size());
    }
}
