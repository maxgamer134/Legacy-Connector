package org.kylebeep.legacyconnector.v1_16_5.migrate;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import org.kylebeep.legacyconnector.util.LegacyCallers;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Entities a 1.13.2 to 1.16.5 mod does not let the game save (their {@code save(tag)} answers false). Up to 1.16.5 an entity lived in its chunk: it slept
 * with it and was there again when a player came back, as long as the chunk stayed in memory. Since 1.17 the entity section manager writes the entities of
 * a chunk out as soon as it is no longer accessible, and drops them; the chunk itself often stays (at the rim of the loaded area, or because the player
 * is back before it was unloaded), so no chunk event tells the mod, and an entity that was not written is gone. Such an entity stays in its section here
 * and leaves when the chunk really does ({@code PersistentEntitySectionManagerUnsavedLegacy1165Mixin}).
 */
public final class UnsavedEntities1165 {
    private UnsavedEntities1165() {}

    /** The entity section manager of a level. */
    public interface Sections {
        /** The chunk is unloaded: the entities {@link #staysWithChunk} kept go with it. */
        void legacyconnector$chunkGone(long chunk);
    }

    private static final Pattern VERSION = Pattern.compile("1\\.(\\d+)(\\..*)?");

    /** Whether entities lived in their chunk in this version of the in-place pipeline (1.13 to 1.16.5). */
    static boolean livedInChunk(String version) {
        Matcher m = VERSION.matcher(version);
        if (!m.matches()) return false;
        int minor = Integer.parseInt(m.group(1));
        return minor >= 13 && minor <= 16;
    }

    /** Whether the class is such a mod's and has a {@code save} of its own. */
    private static final ClassValue<Boolean> OWN_SAVE = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return ownSave(type) && livedInChunk(LegacyCallers.writtenFor(type));
        }
    };

    static boolean ownSave(Class<?> type) {
        return ownSave(type, "save") || ownSave(type, "saveAsPassenger");
    }

    /** Only the one method is looked at: {@code getMethod} would load the types of every method, and a server has no client classes. */
    private static boolean ownSave(Class<?> type, String name) {
        var save = org.kylebeep.legacyconnector.util.OwnMethods.find(type, name, java.lang.invoke.MethodType.methodType(boolean.class, CompoundTag.class));
        return save != null && !save.declaredBy().getName().startsWith("net.minecraft.");
    }

    /**
     * Whether the entity's own {@code save} refuses to write it, so it has to stay in its section while its chunk is in memory. Not asked of a passenger:
     * its vehicle writes it, and {@code save} answers false for that reason alone.
     */
    public static boolean staysWithChunk(Object entity) {
        return entity instanceof Entity e && !e.isPassenger() && OWN_SAVE.get(e.getClass()) && refuses(e);
    }

    static boolean refuses(Entity entity) {
        try {
            return !entity.save(new CompoundTag());
        } catch (RuntimeException | LinkageError failed) {
            return false; // the game reports it when it writes the entity
        }
    }

    /** The entities of a chunk the game writes out (and drops, if the chunk is hidden), without those that stay. */
    public static List<?> written(List<?> entities) {
        List<Object> out = null;
        for (int i = 0; i < entities.size(); i++) {
            Object entity = entities.get(i);
            if (staysWithChunk(entity)) {
                if (out == null) out = new ArrayList<>(entities.subList(0, i));
            } else if (out != null) {
                out.add(entity);
            }
        }
        return out == null ? entities : out;
    }
}
