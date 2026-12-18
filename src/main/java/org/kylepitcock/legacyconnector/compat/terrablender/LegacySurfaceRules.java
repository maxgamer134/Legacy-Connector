package org.kylepitcock.legacyconnector.compat.terrablender;

import java.util.Optional;
import net.minecraft.world.level.block.Blocks;
import org.kylepitcock.legacyconnector.v1_16_5.world.BiomeTerrain1165;
import org.kylepitcock.legacyconnector.v1_16_5.world.LegacySurfaceRule1165;
import terrablender.api.SurfaceRuleManager;

/**
 * 1.16 biomes in the overworld lay their own surface, as in 1.16: the layer's rule {@code legacyconnector:surface_builder_1165} (the biome's own
 * 1.16 surface builder) joins the overworld's surface rules through TerraBlender's surface rule API, after bedrock. It answers only in a column of a
 * 1.16 biome that brought a builder, and passes everywhere else, so vanilla's rules and other mods' rules decide every other column.
 */
public final class LegacySurfaceRules {
    private static boolean registered;

    private LegacySurfaceRules() {
    }

    /** From common setup (TerraBlender's API may not be touched earlier). */
    public static synchronized void register() {
        if (registered || !BiomeTerrain1165.hasSurfaces()) return;
        registered = true;
        SurfaceRuleManager.addToDefaultSurfaceRulesAtStage(SurfaceRuleManager.RuleCategory.OVERWORLD, SurfaceRuleManager.RuleStage.AFTER_BEDROCK, 0,
                new LegacySurfaceRule1165(Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Blocks.STONE.defaultBlockState(),
                        Blocks.WATER.defaultBlockState(), 63));
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.16.5").info("1.16 biomes' own surface builders join the overworld's surface rules");
    }
}
