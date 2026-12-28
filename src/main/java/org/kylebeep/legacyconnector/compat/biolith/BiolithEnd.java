package org.kylebeep.legacyconnector.compat.biolith;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Biolith (biome placement library) sets up its End biome placement when a level of the vanilla End dimension TYPE starts, but
 * hooks every {@code TheEndBiomeSource}. When a legacy mod took the End over, the {@code minecraft:the_end} level keeps the End
 * biome source but gets a copy of the End's type (so the vanilla dragon fight does not start beside the mod's own boss), and
 * Biolith's End noise stays unset: the first End biome lookup throws. This starts Biolith's End placement for that level the
 * way Biolith does for the vanilla type, before any of its chunks generate. Nothing happens when Biolith already set it up.
 */
public final class BiolithEnd {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Biolith");

    private BiolithEnd() {}

    public static void init() {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, BiolithEnd::onLoad);
    }

    private static void onLoad(LevelEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !level.dimension().equals(Level.END)) return;
        if (level.dimensionTypeRegistration().is(BuiltinDimensionTypes.END)) return; // Biolith's own case
        try {
            ClassLoader loader = BiolithEnd.class.getClassLoader();
            Class<?> coordinator = Class.forName("com.terraformersmc.biolith.impl.biome.BiomeCoordinator", true, loader);
            Field stateField = coordinator.getDeclaredField("END_STATE");
            stateField.setAccessible(true);
            if (stateField.get(null) != null) return;
            Class<?> stateClass = Class.forName("com.terraformersmc.biolith.impl.config.BiolithState", true, loader);
            Object state = stateClass.getConstructor(ServerLevel.class, String.class).newInstance(level, "end");
            stateField.set(null, state);
            Object placement = coordinator.getField("END").get(null);
            Method replaced = Class.forName("com.terraformersmc.biolith.impl.biome.DimensionBiomePlacement", true, loader)
                    .getDeclaredMethod("serverReplaced", stateClass, ServerLevel.class);
            replaced.setAccessible(true);
            replaced.invoke(placement, state, level);
            LOG.info("Started Biolith's End biome placement for {} (its dimension type is {})", level.dimension().identifier(),
                    level.dimensionTypeRegistration().unwrapKey().map(k -> k.identifier().toString()).orElse("inline"));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.warn("Could not start Biolith's End biome placement for a replaced End: {}", e.toString());
        }
    }
}
