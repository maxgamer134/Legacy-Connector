package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod that writes a higher maximum into the game's attribute gets mobs with more than the old one. */
class RaisedLimit1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    public static class Plain extends legacyconnector.v1_12_2.net.minecraft.entity.EntityCreature {
        public Plain(legacyconnector.v1_12_2.net.minecraft.world.World world) {
            super(world);
        }
    }

    private static void maximum(double value) throws ReflectiveOperationException {
        var field = SharedMonsterAttributes.ARMOR.getClass().getDeclaredField("maximumValue");
        field.setAccessible(true);
        field.setDouble(SharedMonsterAttributes.ARMOR, value);
    }

    private static double most() throws ReflectiveOperationException {
        var attribute = HostedMob1122.in(Plain.class, BlocksLevel.of(Map.of()).withWorldData()).getEntityAttribute(SharedMonsterAttributes.ARMOR);
        attribute.setBaseValue(1.0E6);
        return attribute.getAttributeValue();
    }

    @Test
    void theMobHasAsMuch() throws ReflectiveOperationException {
        assertEquals(30.0, most());
        try {
            maximum(500.0);
            assertEquals(500.0, most());
        } finally {
            maximum(30.0);
            most();
            net.neoforged.fml.util.ObfuscationReflectionHelper.setPrivateValue(RangedAttribute.class, (RangedAttribute) Attributes.ARMOR.value(), 30.0, "maxValue");
        }
        assertEquals(30.0, most());
    }
}
