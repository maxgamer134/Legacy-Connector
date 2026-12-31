package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyLang;

/** Blocks of 1.8.9 to 1.12.2 whose mod never named them all have the key "tile.null.name": each is read from its own id. */
class UnnamedBlocks1122Test {
    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
        if (BuiltInRegistries.BLOCK instanceof MappedRegistry<?> r) r.unfreeze();
        if (BuiltInRegistries.ITEM instanceof MappedRegistry<?> r) r.unfreeze();
    }

    static class Part extends Block {
        Part() {
            super(Material.ROCK);
        }
    }

    private static String shown(String path) {
        Block block = new Part().setRegistryName(new ResourceLocation("unnamedblocks", path));
        Registries1122.BLOCKS.register(block);
        return LegacyLang.lookup(Language.getInstance(), BlockBridge1122.modern(block).getDescriptionId());
    }

    @Test
    void eachHasItsOwnName() {
        assertEquals("Reactor Core", shown("reactor_core"));
        assertEquals("Reactor Shell", shown("reactor_shell"));
        assertEquals(null, LegacyLang.lookup(Language.getInstance(), "tile.null.name"));
    }
}
