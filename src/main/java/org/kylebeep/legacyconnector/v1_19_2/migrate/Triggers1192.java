package org.kylebeep.legacyconnector.v1_19_2.migrate;

import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.advancements.criterion.ContextAwarePredicate;
import net.minecraft.advancements.criterion.PlayerTrigger;
import org.kylebeep.legacyconnector.v1_20_1.migrate.Round16Compat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.Round6Compat;

/** Advancement trigger conditions of 1.18 and 1.19 whose trigger 1.20 folded into another. */
public final class Triggers1192 {
    private Triggers1192() {}

    /**
     * {@code new TickTrigger.TriggerInstance(player)} (1.20 made the tick trigger a {@code PlayerTrigger}): the player condition of {@code minecraft:tick},
     * remembered with that trigger, so {@code Advancement.Builder.addCriterion(name, condition)} builds the tick criterion.
     */
    public static PlayerTrigger.TriggerInstance tick(ContextAwarePredicate player) {
        return (PlayerTrigger.TriggerInstance) Round6Compat.conditionOf(
                CriteriaTriggers.TICK.createCriterion(new PlayerTrigger.TriggerInstance(Round16Compat.optionalPredicate(player))));
    }
}
