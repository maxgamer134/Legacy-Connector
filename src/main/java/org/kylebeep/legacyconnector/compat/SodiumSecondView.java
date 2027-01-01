package org.kylebeep.legacyconnector.compat;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.culling.Frustum;

/**
 * PACK COMPAT (Sodium 0.8, checked against 0.8.15; mod id "sodium"; not legacy code): a second world view
 * ({@link org.kylebeep.legacyconnector.client.SecondWorldView#renderWorld}) under Sodium. Sodium draws terrain and block entities from its own
 * render lists ({@code RenderSectionManager.renderLists}), which it builds in {@code LevelRenderer.setupRender}; the second view skips that call
 * so the main view's state stays put, and Sodium would draw the main camera's sections from the second camera. {@link #begin} builds Sodium's
 * lists for the second camera (its own section search over the second view's frustum, {@code update} + {@code finalizeRenderLists}) and submits
 * the rebuilds that view needs ({@code updateChunks}); the returned action marks Sodium's graph dirty, so the next main frame searches again
 * from the main camera and replaces this view's lists (putting the old fields back left the main view blank in a client run with the
 * performance mods). Sodium is reached reflectively (Legacy Connector does not depend on it). Without Sodium, or when its members are not where
 * 0.8 has them, {@link #begin} returns null and nothing changes. Embeddium (mod id "embeddium") draws from lists of the same kind;
 * {@link SectionSearch} knows both, and what is said of Sodium here holds for it.
 */
public final class SodiumSecondView {
    private static volatile boolean resolved;
    /** The search of the installed renderer; null without one, or when its members are elsewhere. */
    private static SectionSearch sections;
    private static Method createViewport;
    private static boolean failureLogged;
    /** Sodium's chunk tracker of a level and its call for a chunk that arrived; {@code HAS_BLOCK_DATA} is its flag for the blocks (2 is the light). */
    private static Method trackerOf, chunkAdded;
    private static boolean trackerResolved;
    private static final int HAS_BLOCK_DATA = 1, HAS_LIGHT_DATA = 2;
    /** The tracker's flags per chunk (private there); null when it keeps them another way. */
    private static Field chunkFlags;

    private SodiumSecondView() {}

    /**
     * Sodium's render lists for {@code camera} seen through {@code frustum}, for the frame drawn next. Returns the action that restores the
     * main view's lists, or null when Sodium is not installed or could not be prepared (then the frame draws Sodium's main lists).
     */
    public static Runnable begin(Camera camera, Frustum frustum) {
        if (!resolved) resolve();
        if (sections == null || camera == null || frustum == null) return null;
        try {
            Object rsm = sections.manager();
            if (rsm == null) return null;
            Object viewport = viewport(frustum), before = sections.view();
            // after the view: the main view's next frame searches the graph again from its own camera (setupTerrain updates while the graph is
            // dirty), so none of this view's lists, collectors or visit stamps outlive it
            Runnable restore = () -> {
                try {
                    sections.view(before);
                    sections.markDirty(rsm);
                } catch (ReflectiveOperationException | RuntimeException e) {
                    logOnce(e);
                }
            };
            try {
                sections.markDirty(rsm);
                sections.search(rsm, camera, viewport, true);
            } catch (ReflectiveOperationException | RuntimeException e) {
                restore.run();
                throw e;
            }
            return restore;
        } catch (ReflectiveOperationException | RuntimeException e) {
            logOnce(e);
            return null;
        }
    }

    /** Sodium's lists were built for a view nested in the frame ({@link #search}); {@link #back} builds the frame's own again. */
    public interface Search {
        /** Searches again for the view the frame goes on with; {@code camera} null: only the next frame searches again. */
        void back(Camera camera, Frustum frustum);
    }

    /**
     * Sodium's render lists for a view drawn in the middle of the frame ({@link org.kylebeep.legacyconnector.client.NestedLevelRender}), whose
     * frame still draws translucent terrain and block entities from its own lists afterwards. The lists live in Sodium's regions, one per region, so
     * the frame's cannot be put aside: {@link Search#back} searches a second time. The search does not cull by occlusion: a portal's camera stands
     * behind the wall the portal is on, often inside rock, where such a search ends at once. Null without Sodium.
     */
    public static Search search(Camera camera, Frustum frustum) {
        if (!renders()) return null;
        var mc = net.minecraft.client.Minecraft.getInstance();
        boolean smartCull = mc.smartCull;
        Object before = view();
        mc.smartCull = false;
        try {
            lists(camera, frustum, true);
        } finally {
            mc.smartCull = smartCull;
        }
        return (backCamera, backFrustum) -> {
            try {
                sections.view(before);
            } catch (ReflectiveOperationException | RuntimeException e) {
                logOnce(e);
            }
            lists(backCamera, backFrustum, false);
        };
    }

    private static Object view() {
        try {
            return sections.view();
        } catch (ReflectiveOperationException | RuntimeException e) {
            logOnce(e);
            return null;
        }
    }

    /** One search and its lists; {@code rebuild}: also submits the rebuilds the view needs. The next frame searches again in any case. */
    private static void lists(Camera camera, Frustum frustum, boolean rebuild) {
        try {
            Object rsm = sections.manager();
            if (rsm == null) return;
            try {
                if (camera == null || frustum == null) return;
                sections.search(rsm, camera, viewport(frustum), rebuild);
            } finally {
                sections.markDirty(rsm);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            logOnce(e);
        }
    }

    /**
     * The shadow pass of a shader pack inside a second view: Iris sets the level renderer up again with the shadow map's own frustum, and keeps a
     * second set of Sodium's lists for it that only that setup fills. The view skips the setup, so its shadow map would be drawn from the sections
     * the main view's shadow pass had chosen. Builds the lists for this pass; nothing outside a shadow pass.
     */
    public static void shadowPass(Camera camera, Frustum frustum) {
        if (sections == null || camera == null || frustum == null || sections.needsUpdate == null || !IrisState.shadowPass()) return;
        try {
            Object rsm = sections.manager();
            if (rsm == null) return;
            sections.markDirty(rsm);
            sections.needsUpdate.invoke(rsm); // Iris hears here that its shadow lists are out of date
            sections.search(rsm, camera, viewport(frustum), false);
        } catch (ReflectiveOperationException | RuntimeException e) {
            logOnce(e);
        }
    }

    /**
     * Sodium has the section with the block origin {@code (x, y, z)}, so it draws it in a second view too. The game's own section grid does not
     * answer that under Sodium: Sodium replaces the setup that moves the grid along with the player.
     */
    public static boolean holds(int x, int y, int z) {
        if (!renders() || sections.sectionAt == null) return false;
        try {
            Object rsm = sections.manager();
            return rsm != null && sections.sectionAt.invoke(rsm, x >> 4, y >> 4, z >> 4) != null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            logOnce(e);
            return false;
        }
    }

    /** How many sections Sodium's lists hold now; -1 when it does not say. */
    public static int visibleSections() {
        try {
            Object renderer = renders() ? sections.renderer() : null;
            return renderer == null ? -1 : (Integer) renderer.getClass().getMethod("getVisibleChunkCount").invoke(renderer);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return -1;
        }
    }

    /** Sodium draws the terrain, from section lists of its own. */
    public static boolean renders() {
        if (!resolved) resolve();
        return sections != null;
    }

    private static Object viewport(Frustum frustum) throws ReflectiveOperationException {
        return (createViewport != null ? createViewport : frustum.getClass().getMethod("sodium$createViewport")).invoke(frustum);
    }

    private static synchronized void resolve() {
        if (resolved) return;
        try {
            SectionSearch found = SectionSearch.installed();
            if (found == null) return;
            try {
                createViewport = Frustum.class.getMethod("sodium$createViewport");
            } catch (NoSuchMethodException e) {
                createViewport = null; // looked up on the frustum's class at the call
            }
            sections = found;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            sections = null;
            logOnce(e);
        } finally {
            resolved = true;
        }
    }

    /**
     * A chunk the client took in outside its own range, or through a mod's own chunk cache: Sodium hears of a chunk inside the game's packet method, which does not run for it, and
     * builds sections only for chunks it heard of. It learns of the chunk's light and its unload where it always does.
     */
    public static void chunkTaken(net.minecraft.client.multiplayer.ClientLevel level, int x, int z) {
        chunkTaken(level, x, z, false);
    }

    /** {@link #chunkTaken(net.minecraft.client.multiplayer.ClientLevel, int, int)}; {@code lit}: the chunk's light, forgotten in between, is still there ({@link #hasLight}). */
    public static void chunkTaken(net.minecraft.client.multiplayer.ClientLevel level, int x, int z, boolean lit) {
        if (!trackerResolved) resolveTracker();
        if (trackerOf == null) return;
        try {
            chunkAdded.invoke(trackerOf.invoke(null, level), x, z, lit ? HAS_BLOCK_DATA | HAS_LIGHT_DATA : HAS_BLOCK_DATA);
        } catch (ReflectiveOperationException | RuntimeException e) {
            logOnce(e);
        }
    }

    /** Sodium knows the light of the chunk. */
    public static boolean hasLight(net.minecraft.client.multiplayer.ClientLevel level, int x, int z) {
        if (!trackerResolved) resolveTracker();
        if (trackerOf == null || chunkFlags == null) return false;
        try {
            Object flags = chunkFlags.get(trackerOf.invoke(null, level));
            return flags instanceof it.unimi.dsi.fastutil.longs.Long2IntMap map && (map.get(net.minecraft.world.level.ChunkPos.asLong(x, z)) & HAS_LIGHT_DATA) != 0;
        } catch (ReflectiveOperationException | RuntimeException e) {
            logOnce(e);
            return false;
        }
    }

    private static void resolveTracker() {
        trackerResolved = true;
        try {
            Class<?> holder;
            try {
                holder = Class.forName(SectionSearch.SODIUM + "render.chunk.map.ChunkTrackerHolder");
            } catch (ClassNotFoundException e) {
                holder = Class.forName(SectionSearch.EMBEDDIUM + "render.chunk.map.ChunkTrackerHolder");
            }
            Method get = holder.getMethod("get", net.minecraft.client.multiplayer.ClientLevel.class);
            chunkAdded = get.getReturnType().getMethod("onChunkStatusAdded", int.class, int.class, int.class);
            trackerOf = get;
            try {
                chunkFlags = get.getReturnType().getDeclaredField("chunkStatus");
                chunkFlags.setAccessible(true);
            } catch (ReflectiveOperationException | RuntimeException e) {
                chunkFlags = null; // a chunk read again is then drawn from its next light packet on
            }
        } catch (ReflectiveOperationException | LinkageError e) {
            trackerOf = null; // no Sodium, or one that keeps its chunks another way: the far view draws them itself
        }
    }

    private static void logOnce(Throwable e) {
        if (failureLogged) return;
        failureLogged = true;
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/SecondView").warn(
                "Sodium's render lists could not be built for a legacy second world view; it draws the main view's sections", SectionSearch.cause(e));
    }
}
