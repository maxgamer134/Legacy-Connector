package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * What 1.12.2 mods keep on the game's own block entities: the data of capabilities attached to a chest through {@code AttachCapabilitiesEvent} and
 * {@code TileEntity.getTileData()}. The legacy view holds it while the chunk is loaded; it is saved in the block entity's persistent data, as for
 * entities ({@code EntityBridge1122.saveCaps}). Without it a mod's settings on a chest were gone after the world was reopened.
 */
public final class TileViewData1122 {
    private static final String KEY = "legacyconnector:tile_1122";
    /** Set once 1.12.2 mods run, so a game without them does nothing here. */
    private static volatile boolean active;
    private static int warnings;
    /** The views that have read what is saved with their block entity, or wrote it: nothing in them means nothing is left. */
    private static final java.util.Set<TileEntity> KNOWN = java.util.Collections.newSetFromMap(new com.google.common.collect.MapMaker().weakKeys().makeMap());

    private TileViewData1122() {}

    public static void install() {
        active = true;
    }

    /** Before a block entity is saved: its view's data goes into the persistent data. */
    public static void save(BlockEntity be) {
        if (!active || be.getLevel() == null || be.getLevel().isClientSide()) return;
        TileEntity view = TileViews1122.existing(be);
        if (view == null) return;
        try {
            NBTTagCompound tag = view.mcc$saveAttached();
            if (!tag.getKeySet().isEmpty()) {
                be.getPersistentData().put(KEY, tag.mcc$modern().copy());
                KNOWN.add(view);
            } else if (KNOWN.contains(view)) {
                be.getPersistentData().remove(KEY); // the mods took out the last of it
            }
        } catch (RuntimeException | LinkageError e) {
            warn("save", be, e);
        }
    }

    /** A view just made gets back what was saved. */
    static void load(TileEntity view, BlockEntity be) {
        if (be.getLevel() == null || be.getLevel().isClientSide() || !be.getPersistentData().contains(KEY, 10)) return;
        try {
            view.mcc$loadAttached(new NBTTagCompound(be.getPersistentData().getCompound(KEY).copy()));
            KNOWN.add(view);
        } catch (RuntimeException | LinkageError e) {
            warn("load", be, e);
        }
    }

    private static void warn(String what, BlockEntity be, Throwable e) {
        if (warnings++ < 10) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/TileEntities").warn("Could not {} what 1.12.2 mods keep on {}: {}", what, be.getClass().getName(), e.toString());
        }
    }
}
