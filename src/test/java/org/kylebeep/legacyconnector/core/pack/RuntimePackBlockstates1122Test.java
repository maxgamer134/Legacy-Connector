package org.kylebeep.legacyconnector.core.pack;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.ByteArrayInputStream;
import java.io.FileNotFoundException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackSource;
import org.junit.jupiter.api.Test;

/** A blockstate a 1.12 mod generates at run time (GregTech's frames and ores) is read once translated, never beside its translation (#342). */
class RuntimePackBlockstates1122Test {
    private static final byte[] FORGE = "{\"forge_marker\":1,\"variants\":{\"normal\":[{}]}}".getBytes(StandardCharsets.UTF_8);

    private static Identifier file(String path) {
        return Identifier.fromNamespaceAndPath("runtimepack1122", path);
    }

    @Test
    void aTranslatedBlockstateIsNotServedAsTheOldFile() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        Object before = dist.get(null);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        try {
            net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
            net.minecraft.SharedConstants.tryDetectVersion();
            net.minecraft.server.Bootstrap.bootStrap();
            GeneratedPack.addContributor((type, files) -> {
                if (type == PackType.CLIENT_RESOURCES) files.put("assets/runtimepack1122/blockstates/frame.json", () -> new byte[0]);
            });
            var constructor = GeneratedPack.class.getDeclaredConstructor(PackLocationInfo.class, PackType.class, boolean.class);
            constructor.setAccessible(true);
            constructor.newInstance(new PackLocationInfo("test", Component.literal("test"), PackSource.BUILT_IN, Optional.empty()),
                    PackType.CLIENT_RESOURCES, false);
        } finally {
            dist.set(null, before);
        }
        assertNull(LegacyRuntimePacks1122.blockstate(file("blockstates/frame.json"), () -> new ByteArrayInputStream(FORGE)));
        var other = LegacyRuntimePacks1122.blockstate(file("blockstates/other.json"), () -> new ByteArrayInputStream(FORGE));
        assertNotNull(other, "a file nothing was made from is still the pack's");
        try (var in = other.get()) {
            assertArrayEquals(FORGE, in.readAllBytes());
        }
    }

    @Test
    void aNameThePackClaimsWithoutAFileIsNoBlockstate() {
        assertNull(LegacyRuntimePacks1122.blockstate(file("blockstates/ore_1.json"), () -> {
            throw new FileNotFoundException("ore_1");
        }));
        assertNull(LegacyRuntimePacks1122.blockstate(file("blockstates/ore_2.json"), () -> {
            throw new IllegalArgumentException("Block not found: ore_2");
        }));
    }
}
