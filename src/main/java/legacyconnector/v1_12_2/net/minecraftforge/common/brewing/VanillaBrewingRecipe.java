package legacyconnector.v1_12_2.net.minecraftforge.common.brewing;

import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;

/** Vanilla's brewing (potion mixes and container changes): the running game's own brewing table. */
public class VanillaBrewingRecipe implements IBrewingRecipe {
    /** The server's table, on a client that joined one the client's own; while no world is open the game's own mixes alone ({@link Before}). */
    private static net.minecraft.world.item.alchemy.PotionBrewing brewing() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) return server.potionBrewing();
        var joined = net.neoforged.fml.loading.FMLEnvironment.dist.isClient() ? OnClient.brewing() : null;
        return joined != null ? joined : Before.TABLE;
    }

    /**
     * Until 1.12.2 the game filled its mixes at its start, so a mod that asked while mods load had an answer. 1.21.1 makes the table with each world: this one has
     * the mixes of the game without an experiment switched on. Nobody is asked for recipes here, so those the mods add are still read once, for the world's table.
     */
    private static final class Before {
        static final net.minecraft.world.item.alchemy.PotionBrewing TABLE = table();

        private static net.minecraft.world.item.alchemy.PotionBrewing table() {
            var builder = new net.minecraft.world.item.alchemy.PotionBrewing.Builder(net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS);
            net.minecraft.world.item.alchemy.PotionBrewing.addVanillaMixes(builder);
            return builder.build();
        }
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
        return b.isInput(Stacks1122.toModern(stack));
    }

    @Override
    public boolean isIngredient(ItemStack stack) {
        var b = brewing();
        return b.isIngredient(Stacks1122.toModern(stack));
    }

    @Override
    public ItemStack getOutput(ItemStack input, ItemStack ingredient) {
        var b = brewing();
        if (input.isEmpty() || ingredient.isEmpty() || !isIngredient(ingredient)) return ItemStack.EMPTY;
        var modernInput = Stacks1122.toModern(input);
        var modernIngredient = Stacks1122.toModern(ingredient);
        if (!b.hasMix(modernInput, modernIngredient)) return ItemStack.EMPTY;
        return Stacks1122.fromModern(b.mix(modernIngredient, modernInput));
    }
}
