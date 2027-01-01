package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

/**
 * Library bridge (lib-classes.tsv): stand-in for Sodium 0.2's (1.16) {@code me.jellysquid.mods.sodium.client.render.SodiumWorldRenderer}, the
 * chunk calls mods that load chunks into the client level themselves make, for the Sodium build that runs here. Sodium 0.2 kept its own list of loaded chunks: {@code SodiumWorldRenderer.getInstance()} (throws
 * when no world renderer exists) and {@code onChunkAdded(x, z)} / {@code onChunkRemoved(x, z)} on it. Sodium 0.5 and later track the
 * client level's chunks in its {@code ChunkTracker} ({@code ChunkTrackerHolder.get(level)}), fed by flags (block data, light data); a
 * chunk 0.2 was told about has both, so it is {@code onChunkStatusAdded(x, z, ChunkStatus.FLAG_ALL)}. The tracker is looked up by name
 * (Sodium is not a build dependency): native Sodium's package first, then Embeddium's; with neither, the calls do nothing.
 */
public final class SodiumWorldRenderer02 {
    private static final String[] PACKAGES = {
        "net.caffeinemc.mods.sodium.client.render.chunk.map.",
        "org.embeddedt.embeddium.impl.render.chunk.map."
    };

    private static volatile boolean resolved;
    private static MethodHandle holderGet;
    private static MethodHandle added;
    private static MethodHandle removed;
    private static int flagAll;

    private final ClientLevel level;

    private SodiumWorldRenderer02(ClientLevel level) {
        this.level = level;
    }

    /** The world renderer of the client level; 0.2 threw when there was none. */
    public static SodiumWorldRenderer02 getInstance() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            throw new IllegalStateException("No renderer attached to active world");
        }
        return new SodiumWorldRenderer02(level);
    }

    public void onChunkAdded(int x, int z) {
        call(x, z, true);
    }

    public void onChunkRemoved(int x, int z) {
        call(x, z, false);
    }

    /**
     * {@code scheduleRebuildForChunk(x, y, z, important)} (Sodium 0.2-0.4): the section is marked dirty on the level renderer, which Sodium hooks to
     * schedule its own rebuild (and vanilla rebuilds without Sodium). {@code important} only asked for an earlier rebuild.
     */
    public void scheduleRebuildForChunk(int x, int y, int z, boolean important) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.levelRenderer != null) mc.levelRenderer.setSectionDirty(x, y, z);
    }

    private void call(int x, int z, boolean add) {
        if (!resolve()) {
            return;
        }
        try {
            Object tracker = holderGet.invoke(level);
            if (tracker != null) {
                (add ? added : removed).invoke(tracker, x, z, flagAll);
            }
        } catch (Throwable t) {
            throw new IllegalStateException("Sodium chunk tracker call failed", t);
        }
    }

    private static boolean resolve() {
        if (resolved) {
            return holderGet != null;
        }
        synchronized (SodiumWorldRenderer02.class) {
            if (!resolved) {
                for (String pkg : PACKAGES) {
                    try {
                        ClassLoader cl = SodiumWorldRenderer02.class.getClassLoader();
                        Class<?> holder = Class.forName(pkg + "ChunkTrackerHolder", false, cl);
                        Class<?> tracker = Class.forName(pkg + "ChunkTracker", false, cl);
                        Class<?> status = Class.forName(pkg + "ChunkStatus", true, cl);
                        MethodHandles.Lookup lookup = MethodHandles.publicLookup();
                        MethodType flags = MethodType.methodType(void.class, int.class, int.class, int.class);
                        holderGet = lookup.findStatic(holder, "get", MethodType.methodType(tracker, ClientLevel.class));
                        added = lookup.findVirtual(tracker, "onChunkStatusAdded", flags);
                        removed = lookup.findVirtual(tracker, "onChunkStatusRemoved", flags);
                        flagAll = status.getField("FLAG_ALL").getInt(null);
                        break;
                    } catch (ReflectiveOperationException | LinkageError e) {
                        holderGet = null;
                    }
                }
                resolved = true;
            }
        }
        return holderGet != null;
    }
}
