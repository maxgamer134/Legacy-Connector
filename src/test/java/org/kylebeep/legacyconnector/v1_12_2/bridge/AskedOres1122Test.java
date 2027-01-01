package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenMinable;
import legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.OreGenEvent.GenerateMinable.EventType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The generator of the game's ores that OreGenEvent.GenerateMinable names: never null, with the number of blocks the old decorator gave it. */
class AskedOres1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static int blocks(EventType type) throws ReflectiveOperationException {
        for (var field : WorldGenMinable.class.getDeclaredFields()) {
            if (field.getType() != int.class || java.lang.reflect.Modifier.isStatic(field.getModifiers()) || !field.getName().equals("numberOfBlocks")) continue;
            field.setAccessible(true);
            return field.getInt(VanillaOreGate1122.generator(type));
        }
        throw new NoSuchFieldException("numberOfBlocks");
    }

    @Test
    void everyOreHasItsGenerator() throws ReflectiveOperationException {
        for (var type : EventType.values()) if (type != EventType.CUSTOM) assertNotNull(VanillaOreGate1122.generator(type), type.name());
        assertNull(VanillaOreGate1122.generator(EventType.CUSTOM));
        assertSame(VanillaOreGate1122.generator(EventType.COAL), VanillaOreGate1122.generator(EventType.COAL));
        assertEquals(17, blocks(EventType.COAL));
        assertEquals(14, blocks(EventType.QUARTZ));
    }
}
