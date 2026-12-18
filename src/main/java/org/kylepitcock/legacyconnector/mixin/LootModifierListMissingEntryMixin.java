package org.kylepitcock.legacyconnector.mixin;

import com.google.gson.JsonElement;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.common.loot.LootModifierManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A global loot modifier list ({@code global_loot_modifiers.json}) may name a modifier that has no file (a legacy mod's typo: the list says
 * {@code tallow_from_sheeps}, the file is {@code tallow_from_sheep}). NeoForge's list reading keeps such a name with a null value, which no modifier
 * can be made of; legacy code hooked into every JSON data loader (a 1.19.2 library re-applying Forge's global conditions) was written for maps without
 * nulls and fails the whole data load on it. The name is left out when the list is read, with a warning naming it.
 */
@Mixin(LootModifierManager.class)
public abstract class LootModifierListMissingEntryMixin {
    private static final Logger LEGACYCONNECTOR$LOG = LoggerFactory.getLogger("LegacyConnector/LootModifiers");

    @Inject(method = "prepare(Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)Ljava/util/Map;",
            at = @At("RETURN"), require = 0)
    private void legacyconnector$dropMissing(ResourceManager manager, ProfilerFiller profiler, CallbackInfoReturnable<Map<ResourceLocation, JsonElement>> cir) {
        Map<ResourceLocation, JsonElement> map = cir.getReturnValue();
        if (map == null) return;
        try {
            map.entrySet().removeIf(e -> {
                if (e.getValue() != null) return false;
                LEGACYCONNECTOR$LOG.warn("The global loot modifier list names {}, which has no file; left out", e.getKey());
                return true;
            });
        } catch (UnsupportedOperationException immutable) {
            // another hook made it immutable: leave it as NeoForge returned it
        }
    }
}
