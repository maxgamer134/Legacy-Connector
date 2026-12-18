package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Proxy;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.FallbackResourceManager;
import net.minecraft.server.packs.resources.IoSupplier;
import org.junit.jupiter.api.Test;

/** ATM7 run 89: Repurposed Structures' invoker of FallbackResourceManager.getWrappedResource (removed in 1.19.3) opens the pack's resource. */
class FallbackWrappedResource1192Test {
    private static final ResourceLocation FILE = ResourceLocation.fromNamespaceAndPath("lcpacktest", "pools/a.json");

    private static PackResources pack() {
        return (PackResources) Proxy.newProxyInstance(PackResources.class.getClassLoader(), new Class<?>[] {PackResources.class}, (p, m, a) -> switch (m.getName()) {
            case "getResource" -> a[0] == PackType.SERVER_DATA && FILE.equals(a[1]) ? (IoSupplier<java.io.InputStream>) () -> new ByteArrayInputStream(new byte[] {1, 2}) : null;
            case "packId" -> "lcpacktest";
            case "hashCode" -> System.identityHashCode(p);
            case "equals" -> p == a[0];
            case "toString" -> "lcpacktest";
            default -> null;
        });
    }

    @Test
    void theManagersTypeOfTheResourceIsOpenedFromThePack() throws Exception {
        FallbackResourceManager manager = new FallbackResourceManager(PackType.SERVER_DATA, "lcpacktest");
        try (var in = PackResources1192.getWrappedResource(manager, FILE, pack())) {
            assertArrayEquals(new byte[] {1, 2}, in.readAllBytes());
        }
    }

    @Test
    void aResourceThePackLacksIsNotFound() {
        FallbackResourceManager client = new FallbackResourceManager(PackType.CLIENT_RESOURCES, "lcpacktest");
        assertThrows(java.io.FileNotFoundException.class, () -> PackResources1192.getWrappedResource(client, FILE, pack()));
    }
}
