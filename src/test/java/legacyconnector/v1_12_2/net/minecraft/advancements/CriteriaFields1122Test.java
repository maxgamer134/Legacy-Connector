package legacyconnector.v1_12_2.net.minecraft.advancements;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Test;

/** 1.12.2's {@code CriteriaTriggers} fields hold the triggers registered under these ids. */
class CriteriaFields1122Test {
    private static void registered(ICriterionTrigger<?> field, String id) {
        assertNotNull(field, id);
        assertEquals(new ResourceLocation(id), field.getId());
        assertSame(field, CriteriaTriggers.get(new ResourceLocation(id)), id);
    }

    @Test
    void theFieldsAreTheRegisteredTriggers() {
        registered(CriteriaTriggers.BRED_ANIMALS, "bred_animals");
        registered(CriteriaTriggers.ENTITY_HURT_PLAYER, "entity_hurt_player");
        registered(CriteriaTriggers.PLAYER_HURT_ENTITY, "player_hurt_entity");
    }
}
