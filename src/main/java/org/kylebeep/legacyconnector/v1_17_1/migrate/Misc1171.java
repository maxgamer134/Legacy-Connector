package org.kylebeep.legacyconnector.v1_17_1.migrate;

import net.minecraft.DefaultUncaughtExceptionHandler;
import org.slf4j.LoggerFactory;

/** Small 1.17.1 -> 1.18.2 call translations of forward stage A2 that belong to no larger group. */
public final class Misc1171 {
    private Misc1171() {}

    /** {@code new DefaultUncaughtExceptionHandler(log4jLogger)}: 1.18 takes an SLF4J logger; the one of the same name. */
    public static DefaultUncaughtExceptionHandler uncaughtHandler(org.apache.logging.log4j.Logger logger) {
        return new DefaultUncaughtExceptionHandler(LoggerFactory.getLogger(logger == null ? "Minecraft" : logger.getName()));
    }

    /**
     * {@code MaterialColor.calculateRGBColor(int)}: the brightness is an enum with the same ids since 1.18. Any other number was drawn at the normal
     * brightness (220), while {@code Brightness.byId} throws for it.
     */
    public static int calculateRgbColor(net.minecraft.world.level.material.MapColor color, int brightness) {
        var b = brightness >= 0 && brightness <= 3 ? net.minecraft.world.level.material.MapColor.Brightness.byId(brightness)
                : net.minecraft.world.level.material.MapColor.Brightness.NORMAL;
        return color.calculateRGBColor(b);
    }

    /** 1.17 {@code chunkMap.noPlayersCloseForSpawning(pos)}: no player is close enough to the chunk for spawning (1.18's anyPlayerCloseEnoughForSpawning, negated). */
    public static boolean noPlayersCloseForSpawning(net.minecraft.server.level.ChunkMap map, net.minecraft.world.level.ChunkPos pos) {
        return !map.anyPlayerCloseEnoughForSpawning(pos);
    }

    /** {@code BeehiveBlock.SPAWN_DIRECTIONS} (1.15 to 1.17.1): the sides of a tree a bee nest may hang on, all but the north. */
    public static net.minecraft.core.Direction[] beehiveDirections() {
        return new net.minecraft.core.Direction[] {net.minecraft.core.Direction.WEST, net.minecraft.core.Direction.EAST, net.minecraft.core.Direction.SOUTH};
    }

    /** {@code biome.toString()} (1.16 and 1.17: the biome's id, and Object's text for one without an id; 1.18 dropped the method). */
    public static String biomeName(net.minecraft.world.level.biome.Biome biome) {
        net.minecraft.resources.ResourceLocation id = org.kylebeep.legacyconnector.v1_18_2.migrate.RegistryNames1182.getRegistryName(biome);
        return id == null ? biome.toString() : id.toString();
    }
}
