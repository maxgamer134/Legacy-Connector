package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.CreativeModeTabs;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** {@code CreativeModeInventoryScreen.getSelectedTab()} of 1.19.2: the id of the legacy tab that the selected 1.21.1 tab is. */
class LegacyCreativeModeTab1192Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void selectedTabAnswersTheLegacyIdOfTheTab() {
        assertEquals(LegacyCreativeModeTab1192.TAB_COMBAT.getId(), LegacyCreativeModeTab1192.idOf(BuiltInRegistries.CREATIVE_MODE_TAB.get(CreativeModeTabs.COMBAT)));
        assertEquals(LegacyCreativeModeTab1192.TAB_FOOD.getId(), LegacyCreativeModeTab1192.idOf(BuiltInRegistries.CREATIVE_MODE_TAB.get(CreativeModeTabs.FOOD_AND_DRINKS)),
                "the first legacy tab of a shared vanilla tab");
        assertEquals(-1, LegacyCreativeModeTab1192.idOf(BuiltInRegistries.CREATIVE_MODE_TAB.get(CreativeModeTabs.SPAWN_EGGS)), "a tab no legacy tab became");
        assertEquals(-1, LegacyCreativeModeTab1192.idOf(null));
    }
}
