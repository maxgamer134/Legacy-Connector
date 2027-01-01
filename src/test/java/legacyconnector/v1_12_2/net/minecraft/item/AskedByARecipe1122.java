package legacyconnector.v1_12_2.net.minecraft.item;

/** Recipes as mods have them: here, because the layer's own classes never count as a mod's recipe. */
public final class AskedByARecipe1122 {
    private AskedByARecipe1122() {}

    /** The input of a machine, which knows nothing of lodestones. */
    public record RecipeInput(ItemStack input) {
        public boolean matches(ItemStack stack) {
            return input.isItemEqual(stack) && ItemStack.areItemStackTagsEqual(input, stack);
        }
    }

    public interface Takes {
        boolean goesIn(ItemStack made);
    }

    public static final class MachineRecipe {
        public static boolean fits(Takes output, ItemStack made) {
            return output.goesIn(made);
        }
    }
}
