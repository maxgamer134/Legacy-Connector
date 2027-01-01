package org.kylebeep.legacyconnector.mixin;

import com.google.gson.JsonElement;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.ServerAdvancementManager;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.crafting.RecipeManager;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ConditionalChoices1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The branches of Forge's conditional recipes and advancements are one file again ({@link ConditionalChoices1201}), before anything reads the files: early
 * ({@code priority}), as recipe scripting mods take over here. By now the reload's tags are known, which conditions ask for.
 */
@Mixin(value = {RecipeManager.class, ServerAdvancementManager.class}, priority = 100)
public abstract class ConditionalChoices1201Mixin {
    @Inject(method = "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V", at = @At("HEAD"), require = 0)
    private void legacyconnector$chooseBranches(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler, CallbackInfo ci) {
        ConditionalChoices1201.choose(files);
    }
}
