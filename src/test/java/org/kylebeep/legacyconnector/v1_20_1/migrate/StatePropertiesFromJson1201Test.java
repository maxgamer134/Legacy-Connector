package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonNull;
import com.google.gson.JsonParser;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmlandBlock;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 1.16-1.20.1 {@code StatePropertiesPredicate.fromJson(json.get("state"))} with no {@code "state"} key answered {@code ANY}: Ripples of the Past's
 * hamon charge kill trigger reads it that way (issue 659), and every advancement using the trigger without a block state failed to parse.
 */
class StatePropertiesFromJson1201Test {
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
    void anAbsentStateMatchesEveryState() {
        assertTrue(Round4Compat.statePropertiesFromJson(null).matches(Blocks.STONE.defaultBlockState()));
        assertTrue(Round4Compat.statePropertiesFromJson(JsonNull.INSTANCE).matches(Blocks.FARMLAND.defaultBlockState()));
    }

    @Test
    void aGivenStateStillChecks() {
        var p = Round4Compat.statePropertiesFromJson(JsonParser.parseString("{\"moisture\":\"7\"}"));
        assertTrue(p.matches(Blocks.FARMLAND.defaultBlockState().setValue(FarmlandBlock.MOISTURE, 7)));
        assertFalse(p.matches(Blocks.FARMLAND.defaultBlockState()));
    }
}
