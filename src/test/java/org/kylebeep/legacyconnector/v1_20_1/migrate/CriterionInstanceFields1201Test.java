package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.advancements.critereon.ContextAwarePredicate;
import org.junit.jupiter.api.Test;

/** The stand-in of {@code AbstractCriterionTriggerInstance} has its fields under 1.20.1's names, which accessor mixins and reflection use. */
class CriterionInstanceFields1201Test {
    @Test
    void theFieldsHaveThe1201Names() throws ReflectiveOperationException {
        assertEquals(ContextAwarePredicate.class, LegacyCriterionInstance.class.getDeclaredField("playerPredicate").getType());
        assertEquals(ContextAwarePredicate.class, LegacyCriterionInstance.class.getDeclaredField("player").getType());
        assertEquals("ResourceLocation", LegacyCriterionInstance.class.getDeclaredField("criterion").getType().getSimpleName());
    }
}
