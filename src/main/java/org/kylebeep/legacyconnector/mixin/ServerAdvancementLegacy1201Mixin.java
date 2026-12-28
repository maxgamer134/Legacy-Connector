package org.kylebeep.legacyconnector.mixin;

import com.google.gson.JsonElement;
import java.util.Map;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.ServerAdvancementManager;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import org.kylebeep.legacyconnector.v1_20_1.migrate.Advancements1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Puts back the 1.20.1 work point of {@code apply} where the parsed builders went into a new {@code AdvancementList} (mixin-targets.tsv S row): legacy
 * injections there run in {@code lc$legacyApply}, which has the builders map as its local, and the advancements they leave are the ones loaded.
 */
@Mixin(value = ServerAdvancementManager.class, priority = 100)
public abstract class ServerAdvancementLegacy1201Mixin {
    @Shadow
    private Map<Identifier, AdvancementHolder> advancements;

    @Inject(method = "apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V",
            at = @At(value = "FIELD", target = "Lnet/minecraft/server/ServerAdvancementManager;advancements:Ljava/util/Map;", opcode = org.objectweb.asm.Opcodes.PUTFIELD,
                    shift = At.Shift.AFTER))
    private void lc$legacyPoint(Map<Identifier, JsonElement> object, ResourceManager resourceManager, ProfilerFiller profiler, CallbackInfo ci) {
        this.advancements = org.kylebeep.legacyconnector.v1_20_1.migrate.AdvancementJson1201.built(this.advancements, object);
        lc$legacyApply(object, resourceManager, profiler);
    }

    /** The old method's state at the list: the parameters, then the builders map (local 4). */
    private void lc$legacyApply(Map<Identifier, JsonElement> object, ResourceManager resourceManager, ProfilerFiller profiler) {
        Map<Identifier, Advancement.Builder> builders = Advancements1201.builders(this.advancements);
        Advancements1201.legacyListPoint();
        this.advancements = Advancements1201.kept(this.advancements, builders);
    }
}
