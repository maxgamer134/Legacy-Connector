package legacyconnector.v1_7_10.codechicken.nei.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import legacyconnector.v1_7_10.codechicken.nei.PositionedStack;
import legacyconnector.v1_7_10.codechicken.nei.recipe.DefaultOverlayHandler.DistributedIngred;
import legacyconnector.v1_7_10.codechicken.nei.recipe.DefaultOverlayHandler.IngredientDistribution;
import legacyconnector.v1_7_10.net.minecraft.inventory.Slot;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Which items NEI's transfer takes for a recipe, and how many crafts it moves. */
class DefaultOverlayHandlerTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private final Item oak = Items.coal;
    private final Item birch = Items.clay_ball;
    private final Item stick = Items.stick;
    private final DefaultOverlayHandler handler = new DefaultOverlayHandler();

    private static PositionedStack at(int x, ItemStack... alternatives) {
        return new PositionedStack(alternatives, x, 0, false);
    }

    private static DistributedIngred of(List<DistributedIngred> stacks, Item item) {
        return stacks.stream().filter(d -> d.stack.getItem() == item).findFirst().orElseThrow();
    }

    @Test
    void theAlternativeWithTheMostLeftIsTaken() {
        List<PositionedStack> recipe = List.of(at(0, new ItemStack(oak), new ItemStack(birch)), at(18, new ItemStack(oak), new ItemStack(birch)), at(36, new ItemStack(stick)));
        List<DistributedIngred> stacks = DefaultOverlayHandler.ingredientsIn(recipe);
        assertEquals(3, stacks.size());
        of(stacks, oak).invAmount = 3;
        of(stacks, birch).invAmount = 10;
        of(stacks, stick).invAmount = 7;
        List<IngredientDistribution> chosen = handler.choose(recipe, stacks);
        assertSame(birch, chosen.get(0).permutation.getItem());
        assertSame(birch, chosen.get(1).permutation.getItem());
        assertSame(stick, chosen.get(2).permutation.getItem());
        for (IngredientDistribution c : chosen) c.slots = new Slot[] {new Slot(null, 0, 0, 0) {
            @Override
            public int getSlotStackLimit() {
                return 64;
            }
        }};
        assertEquals(5, DefaultOverlayHandler.crafts(chosen));
        chosen.get(2).slots = new Slot[0];
        assertEquals(0, DefaultOverlayHandler.crafts(chosen), "the GUI has no slot where the recipe draws the ingredient");
    }

    @Test
    void aMissingIngredientMovesNothing() {
        List<PositionedStack> recipe = List.of(at(0, new ItemStack(oak)), at(18, new ItemStack(oak)));
        List<DistributedIngred> stacks = DefaultOverlayHandler.ingredientsIn(recipe);
        of(stacks, oak).invAmount = 1;
        assertNull(handler.choose(recipe, stacks));
    }
}
