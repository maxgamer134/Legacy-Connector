package org.kylebeep.legacyconnector.mixin;

import java.util.function.Predicate;
import net.minecraft.advancements.criterion.SimpleCriterionTrigger;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Asks a trigger's criteria itself: hosted animals are no {@code Animal}, which the game's own method for bred animals takes (1.12.2 {@code BredAnimalsTrigger}). */
@Mixin(SimpleCriterionTrigger.class)
public interface CriterionTriggerAccess1122 {
    @Invoker("trigger")
    void legacyconnector$trigger(ServerPlayer player, Predicate<?> matches);
}
