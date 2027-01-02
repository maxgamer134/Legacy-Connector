package org.kylebeep.legacyconnector.fabric.v1_16_5;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import org.junit.jupiter.api.Test;

/** The types that stand in for Fabric API types that are gone: every rename has a class to go to, with the methods mods call. */
class FabricApiStandInsTest {
    @Test
    void everyStandInOfTheLayerExists() throws Exception {
        List<String> missing = new ArrayList<>();
        int checked = 0;
        for (String line : Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/fabric/api-classes.tsv"))) {
            String[] f = line.split("\t");
            if (line.startsWith("#") || f.length < 2 || !f[1].startsWith("org/kylebeep/")) continue;
            checked++;
            try {
                Class.forName(f[1].replace('/', '.'), false, getClass().getClassLoader());
            } catch (ClassNotFoundException e) {
                missing.add(f[1]);
            }
        }
        assertEquals(List.of(), missing);
        assertEquals(true, checked > 10);
    }

    @Test
    void containerRegistryHasTheMethodsOfItsTime() throws Exception {
        assertNotNull(LegacyContainerProviderRegistry.class.getField("INSTANCE"));
        assertNotNull(LegacyScreenProviderRegistry.class.getDeclaredField("INSTANCE"));
        assertDoesNotThrow(() -> LegacyContainerProviderRegistry.class.getMethod("registerFactory", ResourceLocation.class, LegacyContainerFactory.class));
        assertDoesNotThrow(() -> LegacyContainerProviderRegistry.class.getMethod("openContainer", ResourceLocation.class, ServerPlayer.class, Consumer.class));
        assertDoesNotThrow(() -> LegacyScreenProviderRegistry.class.getMethod("registerFactory", ResourceLocation.class, LegacyContainerScreenFactory.class));
        // the field a menu without a type gets it through
        assertEquals(MenuType.class, AbstractContainerMenu.class.getDeclaredField("menuType").getType());
    }
}
