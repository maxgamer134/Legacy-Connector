package org.kylebeep.legacyconnector.core.client;

import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import java.util.function.LongPredicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesRender;

/**
 * Marks the render sections of a block range for a rebuild, for old mods that pass whole view distances. {@link LevelRenderer#setBlocksDirty} is made
 * for a few blocks: it goes through every block of the range (about 100 million at 16 chunks), and the next frame then copies the block data of every
 * marked section in view at once. Both stand on the render thread. 1.7.10 went through the range by section and rebuilt over many frames: what lay
 * within 16.5 blocks and the two nearest others in each (RenderGlobal.markBlocksForUpdate, updateRenderers). So here: the columns around the camera
 * are marked at once, the others wait and a few follow in each frame, the nearest in view first. A column out of view waits until it comes into view,
 * which costs nothing to look at. The rebuilding itself is done by the game's worker threads.
 *
 * <p>A renderer that replaces the game's own (its view area is then empty) spreads the work itself and gets the range as it is.
 */
public final class DirtySections {
    /** Ranges of up to this many blocks go the game's own way. */
    private static final long FEW = 4096;
    /** Columns marked in a frame, and in a frame whose workers still have {@link #BUSY} sections to do. */
    private static final int EACH_FRAME = 6, WHILE_BUSY = 1;
    private static final int BUSY = 64;

    /** Waiting columns ({@link ChunkPos#asLong}) and the lowest and highest section to mark in each ({@link #span}). Render thread only. */
    private static final Long2LongMap WAITING = new Long2LongOpenHashMap();
    private static ViewArea waitingIn;
    private static boolean listening;

    private DirtySections() {}

    /** The corners in either order; from another thread it is done in the render thread's next turn. */
    public static void mark(LevelRenderer renderer, int x1, int y1, int z1, int x2, int y2, int z2) {
        if (!Minecraft.getInstance().isSameThread()) {
            Minecraft.getInstance().execute(() -> mark(renderer, x1, y1, z1, x2, y2, z2));
            return;
        }
        int minX = Math.min(x1, x2), minY = Math.min(y1, y2), minZ = Math.min(z1, z2);
        int maxX = Math.max(x1, x2), maxY = Math.max(y1, y2), maxZ = Math.max(z1, z2);
        ViewArea area = renderer.viewArea;
        var level = Minecraft.getInstance().level;
        if (!wide(minX, minY, minZ, maxX, maxY, maxZ) || area == null || area.getViewDistance() <= 0 || level == null) {
            renderer.setBlocksDirty(minX, minY, minZ, maxX, maxY, maxZ);
            return;
        }
        // setBlocksDirty takes one block more on every side, and a coremod's hook on the marked range is called from there
        minX--; minY--; minZ--; maxX++; maxY++; maxZ++;
        if (CoremodSitesRender.SECTIONS_DIRTY.listed()) CoremodSitesRender.sectionsDirty(minX, minY, minZ, maxX, maxY, maxZ);
        if (area != waitingIn) { // a new world or view distance: everything is built anew
            WAITING.clear();
            waitingIn = area;
        }
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera().blockPosition();
        int camX = camera.getX() >> 4, camZ = camera.getZ() >> 4, reach = area.getViewDistance();
        int low = Math.max(minY >> 4, level.getMinSectionY()), high = Math.min(maxY >> 4, (level.getMaxSectionY() + 1) - 1);
        if (low > high) return;
        add(WAITING, Math.max(minX >> 4, camX - reach), Math.max(minZ >> 4, camZ - reach), Math.min(maxX >> 4, camX + reach),
                Math.min(maxZ >> 4, camZ + reach), low, high);
        for (int x = camX - 1; x <= camX + 1; x++) {
            for (int z = camZ - 1; z <= camZ + 1; z++) markColumn(renderer, ChunkPos.pack(x, z));
        }
        if (!listening) {
            listening = true;
            NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Pre e) -> frame());
        }
    }

    private static void frame() {
        if (WAITING.isEmpty()) return;
        var mc = Minecraft.getInstance();
        LevelRenderer renderer = mc.levelRenderer;
        if (mc.level == null || renderer.viewArea == null || renderer.viewArea != waitingIn) {
            WAITING.clear();
            waitingIn = null;
            return;
        }
        var workers = renderer.getSectionRenderDispatcher();
        int count = workers != null && workers.getToBatchCount() >= BUSY ? WHILE_BUSY : EACH_FRAME;
        var camera = mc.gameRenderer.getMainCamera().blockPosition();
        var frustum = renderer.getFrustum();
        LongPredicate inView = column -> {
            if (frustum == null) return true;
            int x = ChunkPos.getX(column) << 4, z = ChunkPos.getZ(column) << 4;
            long span = WAITING.get(column);
            return frustum.isVisible(new AABB(x, low(span) << 4, z, x + 16, (high(span) + 1) << 4, z + 16));
        };
        long[] next = new long[count];
        int found = nearest(WAITING, camera.getX() >> 4, camera.getZ() >> 4, waitingIn.getViewDistance(), inView, next);
        for (int i = 0; i < found; i++) markColumn(renderer, next[i]);
    }

    private static void markColumn(LevelRenderer renderer, long column) {
        if (!WAITING.containsKey(column)) return;
        long span = WAITING.remove(column);
        for (int y = low(span); y <= high(span); y++) renderer.setSectionDirty(ChunkPos.getX(column), y, ChunkPos.getZ(column));
    }

    public interface Section {
        void at(int x, int y, int z);
    }

    /** The sections a range touches, each once (1.7.10's {@code markBlocksForUpdate} went through these); both ends belong to it, it is not widened. */
    public static void forEach(int x1, int y1, int z1, int x2, int y2, int z2, Section out) {
        for (int x = x1 >> 4; x <= x2 >> 4; x++) {
            for (int y = y1 >> 4; y <= y2 >> 4; y++) {
                for (int z = z1 >> 4; z <= z2 >> 4; z++) out.at(x, y, z);
            }
        }
    }

    /** Whether {@link #mark} spreads the range over frames. */
    public static boolean wide(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        double blocks = ((double) maxX - minX + 1) * ((double) maxY - minY + 1) * ((double) maxZ - minZ + 1);
        return blocks > FEW;
    }

    static long span(int low, int high) {
        return (long) high << 32 | low & 0xFFFFFFFFL;
    }

    static int low(long span) {
        return (int) span;
    }

    static int high(long span) {
        return (int) (span >> 32);
    }

    /** Puts the columns of the range into {@code waiting}; one that waits already gets the sections of both. */
    static void add(Long2LongMap waiting, int minX, int minZ, int maxX, int maxZ, int low, int high) {
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                long column = ChunkPos.pack(x, z);
                if (waiting.containsKey(column)) {
                    long old = waiting.get(column);
                    waiting.put(column, span(Math.min(low, low(old)), Math.max(high, high(old))));
                } else {
                    waiting.put(column, span(low, high));
                }
            }
        }
    }

    /**
     * The nearest waiting columns in view, nearest first, as many as {@code out} holds; returns how many. Columns the player has moved away from
     * ({@code reach}) are dropped: the game builds them anew when they come back.
     */
    static int nearest(Long2LongMap waiting, int camX, int camZ, int reach, LongPredicate inView, long[] out) {
        int found = 0;
        for (LongIterator it = waiting.keySet().iterator(); it.hasNext(); ) {
            long column = it.nextLong();
            if (Math.abs(ChunkPos.getX(column) - camX) > reach || Math.abs(ChunkPos.getZ(column) - camZ) > reach) {
                it.remove();
                continue;
            }
            long distance = distance(column, camX, camZ);
            if (found == out.length && distance >= distance(out[found - 1], camX, camZ) || !inView.test(column)) continue;
            int at = found < out.length ? found++ : found - 1;
            for (; at > 0 && distance(out[at - 1], camX, camZ) > distance; at--) out[at] = out[at - 1];
            out[at] = column;
        }
        return found;
    }

    private static long distance(long column, int camX, int camZ) {
        long x = ChunkPos.getX(column) - camX, z = ChunkPos.getZ(column) - camZ;
        return x * x + z * z;
    }
}
