package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.TwinNames;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;

/** A 1.7.10 ore whose id lost its {@code tile.} prefix: worlds of release 0.6.0 hold its deepslate form under the old id. */
class TwinNames1710Test {
    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
        if (BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    @Test
    void theFormOfAnOreIsFoundUnderTheOldId() {
        Block block = new Block(Material.rock) {
            @Override
            public boolean isOpaqueCube() {
                return true;
            }
        };
        block.setHardness(2.0F);
        LegacyBlockAdapter ore = LegacyBlockAdapter.create(block);
        block.mcc$modern = ore.block();
        ResourceLocation id = ResourceLocation.parse("twintest1710:apatite"), old = ResourceLocation.parse("twintest1710:tile.apatite");
        Registry.register(BuiltInRegistries.BLOCK, id, ore.block());
        BlockBridge.aliasRenamed(BuiltInRegistries.BLOCK, old, id);
        BlockBridge.considerHiddenOre(block, "twintest1710");
        TwinNames.aliasFormer();
        assertSame(ore.block(), BuiltInRegistries.BLOCK.get(old));
        assertSame(ore.deepVariant().block(), BuiltInRegistries.BLOCK.get(old.withSuffix("_deepslate")));
    }
}
