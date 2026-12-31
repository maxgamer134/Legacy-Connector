package legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_12_2.entity.AttributeView1122;

/** {@code getModifiersByOperation} is the stored set: a mod keeps it, and clearing it takes the modifiers out of the value. */
class AttributeOperationSets1122Test {
    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    private static final IAttribute ATTRIBUTE = new RangedAttribute(null, "test.attribute", 1.0D, 0.0D, 1024.0D);

    private static void clearedOutOfTheValue(IAttributeInstance instance) {
        var added = instance.getModifiersByOperation(0);
        var multiplied = instance.getModifiersByOperation(1);
        var modifier = new AttributeModifier(new UUID(1L, 2L), "test", 2.0D, 0);
        double base = instance.getAttributeValue();
        instance.applyModifier(modifier);
        assertEquals(Set.of(modifier), added);
        assertTrue(multiplied.isEmpty());
        assertEquals(base + 2.0D, instance.getAttributeValue());
        added.clear();
        instance.setBaseValue(base + 1.0D);
        assertEquals(base + 1.0D, instance.getAttributeValue());
        assertTrue(instance.getModifiers().isEmpty());
        assertNull(instance.getModifiersByOperation(3));
    }

    @Test
    void ofAModsOwnAttribute() {
        clearedOutOfTheValue(new ModifiableAttributeInstance(new AttributeMap(), ATTRIBUTE));
    }

    @Test
    void ofAGameAttribute() {
        clearedOutOfTheValue(new AttributeView1122(ATTRIBUTE, new net.minecraft.world.entity.ai.attributes.AttributeInstance(
                net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH, changed -> {})));
    }
}
