package org.kylebeep.legacyconnector.v1_7_10.client;

import java.io.IOException;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;

/** The screens' sheets the layer ships, for tests outside this package. */
public final class LegacyScreensForTests {
    private LegacyScreensForTests() {}

    public static void shipped(Map<String, Supplier<byte[]>> out, PackResources vanilla) {
        LegacyGuiTextures.containerSheets(out, path -> {
            var in = vanilla.getResource(PackType.CLIENT_RESOURCES, ResourceLocation.withDefaultNamespace(path));
            if (in == null) return null;
            try (var stream = in.get()) {
                return stream.readAllBytes();
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
    }
}
