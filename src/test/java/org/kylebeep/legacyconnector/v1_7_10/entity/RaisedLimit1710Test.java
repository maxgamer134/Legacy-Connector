package org.kylebeep.legacyconnector.v1_7_10.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod that writes a higher maximum into the game's attribute gets mobs with more than the old one. */
class RaisedLimit1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    public static class Plain extends legacyconnector.v1_7_10.net.minecraft.entity.EntityCreature {
        public Plain(legacyconnector.v1_7_10.net.minecraft.world.World world) {
            super(world);
        }
    }

    private static void maximum(double value) throws ReflectiveOperationException {
        var field = SharedMonsterAttributes.followRange.getClass().getDeclaredField("maximumValue");
        field.setAccessible(true);
        field.setDouble(SharedMonsterAttributes.followRange, value);
    }

    private static double most() throws ReflectiveOperationException {
        var attribute = HostedMob1710.in(Plain.class, BlocksLevel.of(Map.of()).withWorldData()).getEntityAttribute(SharedMonsterAttributes.followRange);
        attribute.setBaseValue(1.0E6);
        return attribute.getAttributeValue();
    }

    @Test
    void theMobHasAsMuch() throws ReflectiveOperationException {
        assertEquals(2048.0, most());
        try {
            maximum(4096.0);
            assertEquals(4096.0, most());
        } finally {
            maximum(2048.0);
            most();
            net.neoforged.fml.util.ObfuscationReflectionHelper.setPrivateValue(RangedAttribute.class, (RangedAttribute) Attributes.FOLLOW_RANGE.value(), 2048.0, "maxValue");
        }
        assertEquals(2048.0, most());
    }
}
