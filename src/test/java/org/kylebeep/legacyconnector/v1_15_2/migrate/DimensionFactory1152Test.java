package org.kylebeep.legacyconnector.v1_15_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Modifier;
import java.util.function.BiFunction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_15_2.world.LegacyModDimension1152;

/** {@code DimensionType.factory}, which 1.14 and 1.15 mods write through an access transformer ({@code DimensionType.THE_END.factory = MyEnd::new}). */
class DimensionFactory1152Test {
    @Test
    void theFieldHasTheShapeAModWrites() throws Exception {
        var field = LegacyDimensionType1152.class.getField("factory");
        assertEquals(BiFunction.class, field.getType());
        assertFalse(Modifier.isFinal(field.getModifiers()) || Modifier.isStatic(field.getModifiers()));
    }

    @Test
    void aModDimensionIsMadeByItsFactoryUntilAModReplacesIt() {
        var type = LegacyDimensionType1152.of(ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath("lctest", "factory")));
        assertNull(type.make(null), "no level and no mod dimension: nothing to make");
        LegacyDimension1152[] made = new LegacyDimension1152[1];
        int[] asked = new int[2];
        LegacyDimensionType1152.registerMod(type.getRegistryName(), new LegacyModDimension1152() {
            @Override
            public BiFunction<Level, LegacyDimensionType1152, ? extends LegacyDimension1152> getFactory() {
                return (level, t) -> {
                    assertSame(type, t);
                    asked[0]++;
                    return made[0];
                };
            }
        }, null, true);
        assertFalse(type.factoryReplaced());
        type.make(null);
        assertEquals(1, asked[0]);
        BiFunction<?, ?, ?> before = type.factory;
        type.factory = (level, t) -> {
            asked[1]++;
            return null;
        };
        assertTrue(type.factoryReplaced());
        type.make(null);
        assertEquals(1, asked[0]);
        assertEquals(1, asked[1]);
        type.factory = before;
        assertFalse(type.factoryReplaced());
    }
}
