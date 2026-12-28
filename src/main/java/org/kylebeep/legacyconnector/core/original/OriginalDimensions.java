package org.kylebeep.legacyconnector.core.original;

import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.slf4j.LoggerFactory;

/**
 * The mods' dimensions of a world of the original game: their chunks stay where the old game put them ({@code DIM7}), which the hosted dimension
 * reads and writes, and a player who stood there is put back there. Vanilla's three are the game's own business.
 */
public final class OriginalDimensions {
    private static final String MARK = "legacyconnector_dimension";

    private OriginalDimensions() {}

    private static boolean vanilla(ResourceKey<Level> dimension) {
        return dimension == Level.OVERWORLD || dimension == Level.NETHER || dimension == Level.END;
    }

    /**
     * Where a dimension of the open world is stored: the old folder, when the world is an original one, the folder has chunks and the game has none
     * of its own for the dimension; else {@code modern}.
     */
    public static Path folder(ResourceKey<Level> dimension, Path root, Path modern) {
        if (OriginalIds.current() == null || vanilla(dimension) || Files.isDirectory(modern.resolve("region"))) return modern;
        for (OriginalLane lane : OriginalChunks.lanes()) {
            try {
                String name = lane.dimensionFolder(dimension);
                if (name == null) continue;
                Path old = root.resolve(name).normalize();
                if (old.startsWith(root.normalize()) && !old.equals(root.normalize()) && Files.isDirectory(old.resolve("region"))) return old;
            } catch (RuntimeException | LinkageError e) {
                LoggerFactory.getLogger("LegacyConnector/OriginalWorld").error("The old folder of dimension {} cannot be found", dimension.identifier(), e);
            }
        }
        return modern;
    }

    /** Whether an installed mod has the dimension the old game numbered {@code id}, which its folder will then serve. */
    public static boolean installed(int id) {
        return key(id) != null;
    }

    private static String key(int id) {
        for (OriginalLane lane : OriginalChunks.lanes()) {
            try {
                String key = lane.dimensionKey(id);
                if (key != null) return key;
            } catch (RuntimeException | LinkageError e) {
                LoggerFactory.getLogger("LegacyConnector/OriginalWorld").error("The dimension {} of the old world cannot be matched", id, e);
            }
        }
        return null;
    }

    /** A player as the old game saved it, before the game's upgrade, which knows no number but vanilla's and would put it in the overworld. */
    static void mark(CompoundTag player) {
        if (!org.kylebeep.legacyconnector.core.OldNbt.contains(player, "Dimension", Tag.org.kylebeep.legacyconnector.core.OldNbt.ANY_NUMBER)) return;
        int id = player.getIntOr("Dimension", 0);
        String key = id >= -1 && id <= 1 ? null : key(id);
        if (key != null) player.putString(MARK, key);
    }

    /** A player upgraded and about to be placed: back into the mod's dimension. */
    public static CompoundTag apply(CompoundTag player) {
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(player, MARK, Tag.TAG_STRING)) {
            player.putString("Dimension", player.getStringOr(MARK, ""));
            player.remove(MARK);
        }
        return player;
    }
}
