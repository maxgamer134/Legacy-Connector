package legacyconnector.v1_12_2.mezz.jei.api;

/** JEI 4 (Minecraft 1.12.2) API: helpers. Legacy plugins run on the modern JEI through org.kylebeep.legacyconnector.compat.jei.Jei1122Bridge. */
public interface IJeiHelpers {
    legacyconnector.v1_12_2.mezz.jei.api.IGuiHelper getGuiHelper();
    /** JEI 2 restarted itself here; JEI 4 only wrote this into the log. */
    @Deprecated
    default void reload() {
        legacyconnector.v1_12_2.mezz.jei.util.Log.get().error("A mod tried to reload JEI, this is no longer supported. See the javadocs for more information", new RuntimeException());
    }
    legacyconnector.v1_12_2.mezz.jei.api.recipe.IStackHelper getStackHelper();
    legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredientBlacklist getIngredientBlacklist();
    legacyconnector.v1_12_2.mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper getRecipeTransferHandlerHelper();
    default legacyconnector.v1_12_2.mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper recipeTransferHandlerHelper() {
        return getRecipeTransferHandlerHelper();
    }
    legacyconnector.v1_12_2.mezz.jei.api.recipe.IVanillaRecipeFactory getVanillaRecipeFactory();
    /** JEI 3. */
    legacyconnector.v1_12_2.mezz.jei.api.IItemBlacklist getItemBlacklist();

    /** JEI 2 and 3. */
    default INbtIgnoreList getNbtIgnoreList() {
        return new INbtIgnoreList() {};
    }
    /** JEI 3. */
    ISubtypeRegistry getSubtypeRegistry();
    /** JEI 3. */
    default INbtRegistry getNbtRegistry() {
        ISubtypeRegistry subtypes = getSubtypeRegistry();
        return new INbtRegistry() {
            @Override
            public void useNbtForSubtypes(legacyconnector.v1_12_2.net.minecraft.item.Item... items) {
                subtypes.useNbtForSubtypes(items);
            }

            @Override
            public void registerNbtInterpreter(legacyconnector.v1_12_2.net.minecraft.item.Item item, INbtInterpreter interpreter) {
                subtypes.registerSubtypeInterpreter(item, stack -> {
                    // without the modern parts, which no recipe of the mod was registered with
                    var tag = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.withoutParts(stack.getTagCompound());
                    return tag == null ? null : interpreter.getSubtypeInfoFromNbt(tag);
                });
            }

            @Override
            public String getSubtypeInfoFromNbt(legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) {
                return subtypes.getSubtypeInfo(stack);
            }
        };
    }
}
