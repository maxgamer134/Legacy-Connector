package org.kylepitcock.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.stats.Stats;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 1.20.1's {@code Stats.registerCustom(String, StatFormatter)} parsed its name as a resource location ({@code new ResourceLocation(name)}: a name with a
 * namespace such as {@code botania:corporea_items_requested} kept it); 1.21.1's {@code makeCustomStat} builds {@code minecraft:<name>} and throws on a colon.
 * A mod's mixin invoker onto it (Botania's StatsAccessor) passes such names, so a name with a colon is parsed.
 * <p>
 * Legacy mods also make their stats in common setup, after 1.21.1 froze the stat registry ("Registry is already frozen"; 1.16 and 1.20.1 registered
 * them whenever a mod liked): {@code CustomStats1201} registered the constant ids ahead, and the call finds its entry.
 */
@Mixin(Stats.class)
public abstract class StatsCustomNamespaceMixin {
    @WrapOperation(method = "makeCustomStat", at = @At(value = "INVOKE", target = "Lnet/minecraft/resources/ResourceLocation;withDefaultNamespace(Ljava/lang/String;)Lnet/minecraft/resources/ResourceLocation;"), require = 0)
    private static ResourceLocation legacyconnector$namespacedCustomStat(String name, Operation<ResourceLocation> original) {
        // the object registered ahead (CustomStats1201) when there is one: the stat registry finds its value by identity
        return org.kylepitcock.legacyconnector.v1_20_1.migrate.CustomStats1201.canonical(name.indexOf(':') >= 0 ? ResourceLocation.parse(name) : original.call(name));
    }

    /**
     * The registration takes the plain name ({@code Registry.register(registry, String, value)}, which puts it behind {@code minecraft} again and throws
     * on a colon): the stat is registered under its id, the value, or found when the layer registered it ahead ({@code CustomStats1201}).
     */
    @WrapOperation(method = "makeCustomStat", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/Registry;register(Lnet/minecraft/core/Registry;Ljava/lang/String;Ljava/lang/Object;)Ljava/lang/Object;"), require = 0)
    private static Object legacyconnector$lateCustomStat(Registry<Object> registry, String name, Object value, Operation<Object> original) {
        if (!(value instanceof ResourceLocation id)) return original.call(registry, name, value);
        return org.kylepitcock.legacyconnector.v1_20_1.migrate.CustomStats1201.register(registry, id, value,
                () -> name.indexOf(':') >= 0 ? Registry.register(registry, id, value) : original.call(registry, name, value));
    }
}
