package org.kylebeep.legacyconnector.core.host;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod that raises the limit of an old attribute raises the one the game clamps with; one it leaves alone changes nothing. */
class AttributeLimitsTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
    }

    private static void write(Object attribute, String field, double value) throws ReflectiveOperationException {
        var f = attribute.getClass().getDeclaredField(field);
        f.setAccessible(true);
        f.setDouble(attribute, value);
    }

    /** The limits as the game has them: nothing the layer does brings them back. */
    private static void restore(RangedAttribute modern, double max) {
        net.neoforged.fml.util.ObfuscationReflectionHelper.setPrivateValue(RangedAttribute.class, modern, max, "maxValue");
    }

    @Test
    void of1122() throws ReflectiveOperationException {
        var old = legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes.ARMOR;
        var modern = (RangedAttribute) Attributes.ARMOR.value();
        double max = modern.getMaxValue();
        try {
            legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes.mcc$carryLimits();
            assertEquals(max, modern.getMaxValue());
            write(old, "maximumValue", 500.0);
            legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes.mcc$carryLimits();
            assertEquals(500.0, modern.getMaxValue());
            assertEquals(400.0, modern.sanitizeValue(400.0));
            assertEquals(0.0, modern.getMinValue());
            restore(modern, 5000.0); // another mod
            write(old, "maximumValue", 1000.0);
            legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes.mcc$carryLimits();
            assertEquals(5000.0, modern.getMaxValue(), "what another mod raised further stays");
        } finally {
            write(old, "maximumValue", max);
            legacyconnector.v1_12_2.net.minecraft.entity.SharedMonsterAttributes.mcc$carryLimits();
            restore(modern, max);
        }
    }

    @Test
    void of1710() throws ReflectiveOperationException {
        var old = legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes.followRange;
        var modern = (RangedAttribute) Attributes.FOLLOW_RANGE.value();
        try {
            write(old, "maximumValue", 4096.0);
            legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes.mcc$carryLimits();
            assertEquals(4096.0, modern.getMaxValue());
            restore(modern, 9000.0); // another mod
            write(old, "maximumValue", 5000.0);
            legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes.mcc$carryLimits();
            assertEquals(9000.0, modern.getMaxValue(), "what another mod raised further stays");
        } finally {
            write(old, "maximumValue", 2048.0);
            legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes.mcc$carryLimits();
            restore(modern, 2048.0);
        }
    }
}
