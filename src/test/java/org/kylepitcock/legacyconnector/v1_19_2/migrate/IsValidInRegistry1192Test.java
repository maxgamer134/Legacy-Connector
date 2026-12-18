package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 1.19.2 calls of {@code isValidInRegistry(Registry)} answer through 1.19.3's {@code canSerializeIn(registry.holderOwner())} (pack client run 34). */
class IsValidInRegistry1192Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void answersAs1193sCanSerializeIn() {
        var holder = Items.STONE.builtInRegistryHolder();
        HolderSet<net.minecraft.world.item.Item> set = HolderSet.direct(holder);
        assertTrue(HolderSets1192.isValidInRegistry(set, BuiltInRegistries.ITEM));
        // a direct set answers true for any registry, as 1.19.2's ListBacked.isValidInRegistry did
        assertTrue(HolderSets1192.isValidInRegistry((HolderSet) set, (net.minecraft.core.Registry) BuiltInRegistries.BLOCK));
        assertFalse(HolderSets1192.isValidInRegistry(set, null));
        assertTrue(HolderSets1192.isValidInRegistry(holder, BuiltInRegistries.ITEM));
        assertFalse(HolderSets1192.isValidInRegistry((net.minecraft.core.Holder) holder, (net.minecraft.core.Registry) BuiltInRegistries.BLOCK));
    }
}
