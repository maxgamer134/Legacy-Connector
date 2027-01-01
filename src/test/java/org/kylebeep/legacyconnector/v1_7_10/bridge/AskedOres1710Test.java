package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_7_10.net.minecraft.world.gen.feature.WorldGenMinable;
import legacyconnector.v1_7_10.net.minecraftforge.event.terraingen.OreGenEvent.GenerateMinable.EventType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The generator of the game's ores that OreGenEvent.GenerateMinable names: never null, with the number of blocks the old decorator gave it. */
class AskedOres1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static int blocks(EventType type) throws ReflectiveOperationException {
        for (var field : WorldGenMinable.class.getDeclaredFields()) {
            if (field.getType() != int.class || java.lang.reflect.Modifier.isStatic(field.getModifiers()) || !field.getName().equals("numberOfBlocks")) continue;
            field.setAccessible(true);
            return field.getInt(VanillaOreGate.generator(type));
        }
        throw new NoSuchFieldException("numberOfBlocks");
    }

    @Test
    void everyOreHasItsGenerator() throws ReflectiveOperationException {
        for (var type : EventType.values()) if (type != EventType.CUSTOM) assertNotNull(VanillaOreGate.generator(type), type.name());
        assertNull(VanillaOreGate.generator(EventType.CUSTOM));
        assertSame(VanillaOreGate.generator(EventType.COAL), VanillaOreGate.generator(EventType.COAL));
        assertEquals(16, blocks(EventType.COAL));
        assertEquals(13, blocks(EventType.QUARTZ));
    }
}
