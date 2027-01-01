package legacyconnector.v1_12_2.net.minecraftforge.common.brewing;

import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;

/** Vanilla's brewing (potion mixes and container changes): the running game's own brewing table. */
public class VanillaBrewingRecipe implements IBrewingRecipe {
    /** The server's table, on a client that joined one the client's own. */
    private static net.minecraft.world.item.alchemy.PotionBrewing brewing() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) return server.potionBrewing();
        return net.neoforged.fml.loading.FMLEnvironment.dist.isClient() ? OnClient.brewing() : null;
    }

    /** Loaded on a client only. */
    private static final class OnClient {
        static net.minecraft.world.item.alchemy.PotionBrewing brewing() {
            var game = net.minecraft.client.Minecraft.getInstance();
            return game == null || game.level == null ? null : game.level.potionBrewing();
        }
    }

    @Override
    public boolean isInput(ItemStack stack) {
        var b = brewing();
        return b != null && b.isInput(Stacks1122.toModern(stack));
    }

    @Override
    public boolean isIngredient(ItemStack stack) {
        var b = brewing();
        return b != null && b.isIngredient(Stacks1122.toModern(stack));
    }

    @Override
    public ItemStack getOutput(ItemStack input, ItemStack ingredient) {
        var b = brewing();
        if (b == null || input.isEmpty() || ingredient.isEmpty() || !isIngredient(ingredient)) return ItemStack.EMPTY;
        var modernInput = Stacks1122.toModern(input);
        var modernIngredient = Stacks1122.toModern(ingredient);
        if (!b.hasMix(modernInput, modernIngredient)) return ItemStack.EMPTY;
        return Stacks1122.fromModern(b.mix(modernIngredient, modernInput));
    }
}
