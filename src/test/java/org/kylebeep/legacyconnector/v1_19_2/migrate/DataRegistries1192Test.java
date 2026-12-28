package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.mojang.serialization.Codec;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.neoforged.neoforge.registries.DataPackRegistryEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_20_1.migrate.FullySyncedRegistries1201;

/** {@link DataRegistries1192}: a registry added in a mod's constructor reaches NeoForge's event. */
class DataRegistries1192Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static ResourceKey<Registry<String>> key(String name) {
        return ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath("test", name));
    }

    @Test
    void anAddedRegistryReachesTheEventWithItsNetworkCodec() throws Exception {
        DataRegistries1192.addRegistryCodec(DataRegistries1192.registryData(key("synced"), Codec.STRING, Codec.STRING));
        DataRegistries1192.addRegistryCodec(DataRegistries1192.registryData(key("server"), Codec.STRING));
        var event = new DataPackRegistryEvent.NewRegistry();
        DataRegistries1192.onNewRegistry(event);
        var field = DataPackRegistryEvent.NewRegistry.class.getDeclaredField("registryDataList");
        field.setAccessible(true);
        List<String> seen = new java.util.ArrayList<>();
        for (Object entry : (List<?>) field.get(event)) {
            var data = entry.getClass().getDeclaredMethod("loaderData");
            var network = entry.getClass().getDeclaredMethod("networkCodec");
            data.setAccessible(true);
            network.setAccessible(true);
            seen.add(((net.minecraft.resources.RegistryDataLoader.RegistryData<?>) data.invoke(entry)).key().identifier() + " " + (network.invoke(entry) != null));
        }
        assertEquals(List.of("test:synced true", "test:server false"), seen);
        assertEquals(true, FullySyncedRegistries1201.sendInFull(key("synced")), "the client must not read the pack's files with the wire codec");
        assertEquals(false, FullySyncedRegistries1201.sendInFull(key("server")));
        assertThrows(IllegalStateException.class, () -> DataRegistries1192.addRegistryCodec(DataRegistries1192.registryData(key("late"), Codec.STRING)));
    }

    @Test
    void aStructureSetFieldIsTheHolderOfItsKey() {
        assertEquals("minecraft:pillager_outposts", DataRegistries1192.structureSet("PILLAGER_OUTPOSTS").unwrapKey().orElseThrow().identifier().toString());
    }
}
