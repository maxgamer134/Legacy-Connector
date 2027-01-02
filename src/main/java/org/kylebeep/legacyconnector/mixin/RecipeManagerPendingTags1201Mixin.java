package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.google.gson.JsonElement;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.crafting.RecipeManager;
import org.kylebeep.legacyconnector.v1_20_1.migrate.PendingRecipeTags1201;
import org.spongepowered.asm.mixin.Mixin;

/** Marks the reading of the recipes, so ingredients answer from the tags of this reload ({@link PendingRecipeTags1201}). */
@Mixin(RecipeManager.class)
public abstract class RecipeManagerPendingTags1201Mixin {
    @WrapMethod(method = "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V")
    private void legacyconnector$pendingTags(Map<ResourceLocation, JsonElement> recipes, ResourceManager resources, ProfilerFiller profiler,
            Operation<Void> original) {
        PendingRecipeTags1201.duringRecipeLoad((RecipeManager) (Object) this, () -> original.call(recipes, resources, profiler));
    }
}
