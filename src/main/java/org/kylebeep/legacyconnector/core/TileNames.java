package org.kylebeep.legacyconnector.core;

import net.minecraft.network.chat.Component;
import net.minecraft.world.Nameable;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;

/** The name an anvil gave one of the game's containers, read and written by the legacy views of its block entity. */
public final class TileNames {
    private static java.lang.reflect.Field name;

    private TileNames() {}

    /** The custom name, or null when the block entity has none (or is none). */
    public static String get(Object modern) {
        Component custom = modern instanceof Nameable n ? n.getCustomName() : null;
        return custom == null ? null : LegacyText.of(custom);
    }

    /** Names the block entity; null or empty takes the name away. A name that reads the same stays as it is (with its style). */
    public static void set(Object modern, String text) {
        if (!(modern instanceof BaseContainerBlockEntity be)) return;
        String wanted = text == null || text.isEmpty() ? null : text;
        if (java.util.Objects.equals(wanted, get(be))) return;
        try {
            if (name == null) {
                var f = BaseContainerBlockEntity.class.getDeclaredField("name");
                f.setAccessible(true);
                name = f;
            }
            name.set(be, wanted == null ? null : Component.literal(wanted));
            NeighbourUpdates.changed(be);
        } catch (ReflectiveOperationException | RuntimeException e) {
            // the block entity keeps the name it has
        }
    }
}
