package org.kylebeep.legacyconnector.mixin;

import com.google.gson.JsonElement;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.crafting.RecipeManager;
import org.kylebeep.legacyconnector.core.emulation.LegacyEmulation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Legacy emulation (noCopper): recipes that make or use the game's copper items are left out of every reload. Recipes legacy pack
 * scripts removed (core/scripts/LegacyScripts) are left out too.
 */
@Mixin(RecipeManager.class)
public abstract class RecipeManagerEmulationMixin {
    @ModifyVariable(method = "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V",
            at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    private Map<Identifier, JsonElement> legacyconnector$filter(Map<Identifier, JsonElement> recipes) {
        Map<Identifier, JsonElement> kept = LegacyEmulation.NO_COPPER ? LegacyEmulation.filterRecipes(recipes) : recipes;
        return org.kylebeep.legacyconnector.core.scripts.LegacyScripts.filterRecipes(kept);
    }
}
