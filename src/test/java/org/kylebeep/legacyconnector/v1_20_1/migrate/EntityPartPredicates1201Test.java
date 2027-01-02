package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.gson.JsonParser;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.advancements.critereon.FishingHookPredicate;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class EntityPartPredicates1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void fishingHookAndPlayerPartsAreReadFromJson() {
        assertSame(FishingHookPredicate.ANY, CritCompat.fishingHookFromJson(null));
        assertEquals(Optional.of(true), CritCompat.fishingHookFromJson(JsonParser.parseString("{\"in_open_water\":true}")).inOpenWater());
        assertFalse(CritCompat.playerMatches(CritCompat.playerFromJson(null), null));
    }
}
