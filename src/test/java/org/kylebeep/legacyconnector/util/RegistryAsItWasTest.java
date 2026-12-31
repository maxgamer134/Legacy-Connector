package org.kylebeep.legacyconnector.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

class RegistryAsItWasTest {
    @Test
    void nothingIsLeftBehind() throws Exception {
        GameForTests.boot();
        var holders = net.minecraft.core.MappedRegistry.class.getDeclaredField("unregisteredIntrusiveHolders");
        holders.setAccessible(true);
        var frozen = net.minecraft.core.MappedRegistry.class.getDeclaredField("frozen");
        frozen.setAccessible(true);
        Object before = holders.get(BuiltInRegistries.BLOCK);
        int waiting = before == null ? 0 : ((java.util.Map<?, ?>) before).size(), size = BuiltInRegistries.BLOCK.size();
        boolean closed = frozen.getBoolean(BuiltInRegistries.BLOCK);
        var id = ResourceLocation.fromNamespaceAndPath("testmod", "as_it_was");
        var open = RegistryAsItWas.open(BuiltInRegistries.BLOCK);
        try {
            new Block(BlockBehaviour.Properties.of());
            Registry.register(BuiltInRegistries.BLOCK, id, new Block(BlockBehaviour.Properties.of()));
            assertTrue(BuiltInRegistries.BLOCK.containsKey(id));
        } finally {
            open.restore();
        }
        assertFalse(BuiltInRegistries.BLOCK.containsKey(id));
        assertEquals(size, BuiltInRegistries.BLOCK.size());
        assertEquals(closed, frozen.getBoolean(BuiltInRegistries.BLOCK));
        Object after = holders.get(BuiltInRegistries.BLOCK);
        assertEquals(waiting, after == null ? 0 : ((java.util.Map<?, ?>) after).size());
    }
}
