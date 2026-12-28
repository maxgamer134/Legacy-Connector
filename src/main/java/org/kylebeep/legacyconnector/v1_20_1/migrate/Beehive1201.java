package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.reflect.Method;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.animal.bee.Bee;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 1.20.1's {@code BeehiveBlockEntity.removeIgnoredBeeTags(CompoundTag)} and {@code setBeeReleaseData(int, Bee)}: 1.21.1 does that work in
 * {@code BeehiveBlockEntity.Occupant} ({@code IGNORED_BEE_TAGS.forEach(tag::remove)} when a bee enters and leaves, {@code Occupant.setBeeReleaseData}). The
 * layer puts the old static methods back on the block entity ({@code E} rows; legacy injections land there) and calls them from the occupant's work points.
 */
public final class Beehive1201 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector");
    private static volatile Method remove;
    private static volatile Method release;
    private static volatile boolean looked;

    private Beehive1201() {}

    private static void look() {
        if (looked) return;
        synchronized (Beehive1201.class) {
            if (looked) return;
            try {
                Method r = BeehiveBlockEntity.class.getDeclaredMethod("removeIgnoredBeeTags", CompoundTag.class);
                r.setAccessible(true);
                remove = r;
                Method s = BeehiveBlockEntity.class.getDeclaredMethod("setBeeReleaseData", int.class, Bee.class);
                s.setAccessible(true);
                release = s;
            } catch (ReflectiveOperationException | RuntimeException e) {
                LOG.debug("beehive work points not put back ({}); the 1.21.1 code runs alone", e.toString());
            }
            looked = true;
        }
    }

    /** The tags a hive drops from a bee's data: through the put-back method (legacy injections run), else as 1.21.1 does. */
    public static void removeIgnoredBeeTags(CompoundTag tag, List<String> ignored) {
        look();
        Method m = remove;
        if (m != null) {
            try {
                m.invoke(null, tag);
                return;
            } catch (ReflectiveOperationException e) {
                LOG.debug("removeIgnoredBeeTags failed: {}", e.toString());
            }
        }
        for (String s : ignored) tag.remove(s);
    }

    /** The old release point of a bee leaving the hive (its age and love time are then adjusted by 1.21.1's own code). */
    public static void setBeeReleaseData(int ticksInHive, Bee bee) {
        look();
        Method m = release;
        if (m == null) return;
        try {
            m.invoke(null, ticksInHive, bee);
        } catch (ReflectiveOperationException e) {
            LOG.debug("setBeeReleaseData failed: {}", e.toString());
        }
    }
}
