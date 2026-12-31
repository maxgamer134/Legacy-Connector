package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * Forge 36's {@code GlobalEntityTypeAttributes.put} in common setup (#908). Both games log "Entity ... has no attributes" before it, when the registries
 * close; from the put on the mob has what the mod gave it.
 */
class PutAttributes1165Test {
    @BeforeAll
    static void boot() {
        GameForTests.living();
    }

    @Test
    @SuppressWarnings("unchecked")
    void aMobHasTheAttributesItsModPut() throws ReflectiveOperationException {
        // stands for a mod's mob: a type the game has no attributes for
        EntityType<? extends LivingEntity> type = (EntityType<? extends LivingEntity>) (EntityType<?>) EntityType.SNOWBALL;
        assertFalse(DefaultAttributes.hasSupplier(type));
        AttributeSupplier mine = Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 73).build();
        try {
            assertNull(Mobs1165.putAttributes(type, mine), "nothing before");
            assertTrue(DefaultAttributes.hasSupplier(type));
            assertSame(mine, DefaultAttributes.getSupplier(type), "what a new mob of that type is made with");
        } finally {
            var given = net.neoforged.neoforge.common.CommonHooks.class.getDeclaredField("FORGE_ATTRIBUTES");
            given.setAccessible(true);
            ((Map<?, ?>) given.get(null)).remove(type);
        }
    }
}
