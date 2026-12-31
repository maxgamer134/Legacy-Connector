package legacyconnector.v1_7_10.net.minecraft.entity.ai.attributes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** {@code getModifiersByOperation} is the stored set: a mod keeps it, and clearing it takes the modifiers out of the value. */
class AttributeOperationSets1710Test {
    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    private static final IAttribute ATTRIBUTE = new RangedAttribute("test.attribute", 1.0D, 0.0D, 1024.0D);

    private static void clearedOutOfTheValue(IAttributeInstance instance) {
        var added = instance.getModifiersByOperation(0);
        var multiplied = instance.func_111130_a(1);
        var modifier = new AttributeModifier(new UUID(1L, 2L), "test", 2.0D, 0);
        double base = instance.getAttributeValue();
        instance.applyModifier(modifier);
        assertEquals(1, added.size());
        assertEquals(Set.of(modifier), added);
        assertTrue(multiplied.isEmpty());
        assertEquals(base + 2.0D, instance.getAttributeValue());
        added.clear();
        instance.setBaseValue(base + 1.0D);
        assertEquals(base + 1.0D, instance.getAttributeValue());
        assertTrue(instance.func_111122_c().isEmpty());
        assertNull(instance.getModifiersByOperation(3));
    }

    @Test
    void ofAModsOwnAttribute() {
        clearedOutOfTheValue(new ModifiableAttributeInstance(new ServersideAttributeMap(), ATTRIBUTE));
    }

    @Test
    void ofAGameAttribute() throws ReflectiveOperationException {
        var view = Class.forName("legacyconnector.v1_7_10.net.minecraft.entity.SharedMonsterAttributes$ModernInstance")
                .getDeclaredConstructor(IAttribute.class, net.minecraft.world.entity.ai.attributes.AttributeInstance.class);
        view.setAccessible(true);
        clearedOutOfTheValue((IAttributeInstance) view.newInstance(ATTRIBUTE, new net.minecraft.world.entity.ai.attributes.AttributeInstance(
                net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH, changed -> {})));
    }
}
