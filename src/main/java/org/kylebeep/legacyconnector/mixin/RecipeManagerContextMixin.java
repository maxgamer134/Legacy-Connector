package org.kylebeep.legacyconnector.mixin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import java.util.Map;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.crafting.RecipeManager;
import com.google.gson.JsonElement;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Recipes of 1.20.1 mods (custom serializers) read enchantments, potions and other data-driven entries through the Forge registries while the recipe
 * manager parses, before any server exists: the registries of this reload are remembered for them (see {@link MigrateContext}).
 */
@Mixin(RecipeManager.class)
public abstract class RecipeManagerContextMixin {
    @Shadow @Final private HolderLookup.Provider registries;

    @Inject(method = "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V", at = @At("HEAD"), require = 0)
    private void legacyconnector$rememberRegistries(Map<Identifier, JsonElement> object, ResourceManager manager, ProfilerFiller profiler, CallbackInfo ci) {
        MigrateContext.remember(registries);
    }

    /** The recipes of this reload for what reads them later in the same reload ({@link org.kylebeep.legacyconnector.core.ReloadRecipes}). */
    @Inject(method = "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V", at = @At("TAIL"), require = 0)
    private void legacyconnector$rememberRecipes(Map<Identifier, JsonElement> object, ResourceManager manager, ProfilerFiller profiler, CallbackInfo ci) {
        org.kylebeep.legacyconnector.core.ReloadRecipes.applied((RecipeManager) (Object) this, registries);
    }

    /**
     * The recipe file's id while its JSON is parsed: a 1.20.1 serializer's {@code fromJson(id, json)} gets it (the codec has no way to know it), and a recipe that
     * asks for its own id during construction finds it. A legacy serializer that reaches a missing API fails only its recipe, as a
     * malformed one does (the recipe manager logs and skips it), not the whole reload: vanilla would abort the start.
     */
    @WrapOperation(method = "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/serialization/Codec;parse(Lcom/mojang/serialization/DynamicOps;Ljava/lang/Object;)Lcom/mojang/serialization/DataResult;"), require = 0)
    private DataResult<?> legacyconnector$parsingId(Codec<?> codec, DynamicOps<?> ops, Object input, Operation<DataResult<?>> original, @Local Identifier id) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.RecipeCompat.parsingRecipeFile(id, () -> original.call(codec, ops, input));
    }

    /**
     * A 1.20.1 mod that captured the by-name builder of this method (Cucumber's recipe manager event, which injects at {@code ImmutableMap.builder()})
     * puts plain recipes into it: they are wrapped into holders as the map is stored, and also listed by type, so no reader of the manager meets a raw
     * recipe and the added recipes are found by type as well.
     */
    @WrapOperation(method = "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V",
            at = @At(value = "FIELD", target = "Lnet/minecraft/world/item/crafting/RecipeManager;byName:Ljava/util/Map;", opcode = org.objectweb.asm.Opcodes.PUTFIELD), require = 0)
    private void legacyconnector$holdersOnly(RecipeManager manager, Map<?, ?> byName, Operation<Void> original) {
        org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyRecipeMaps.storeByName(manager, byName, map -> original.call(manager, map));
    }
}
