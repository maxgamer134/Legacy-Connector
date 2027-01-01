package org.kylebeep.legacyconnector.v1_16_5;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Resources1165;

class PackMap1165Test {
    @Test
    void thePackMapOfBothKindsOfManagerIsRead() {
        try (var multi = new MultiPackResourceManager(PackType.SERVER_DATA, List.of())) {
            assertTrue(Resources1165.namespacedPacks(multi).isEmpty());
        }
        try (var reloadable = new ReloadableResourceManager(PackType.SERVER_DATA)) {
            assertEquals(0, Resources1165.namespacedPacks(reloadable).size());
        }
    }
}
