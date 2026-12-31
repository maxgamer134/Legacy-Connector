package org.kylebeep.legacyconnector.v1_12_2.client;

import java.lang.ref.WeakReference;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderGlobal;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.CompiledChunk;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.chunk.RenderChunk;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import org.kylebeep.legacyconnector.client.SecondWorldView;
import org.kylebeep.legacyconnector.compat.SodiumSecondView;

/**
 * The render chunks of a renderer that keeps no sections of the game (Sodium): one {@link RenderChunk} per section place, the same object for the compile
 * hooks ({@link CoremodSitesR8B1122}) and for a mod that asks the frustum for the chunk at a position, because mods keep their data at that object. The game's
 * own grid is a single column under Sodium and answers every position with it. Any thread: Sodium compiles in its workers and mods mark chunks from theirs.
 */
public final class SectionChunks1122 {
    /** A section place asks its renderer for a new compile. */
    interface Marks {
        void dirty(int sectionX, int sectionY, int sectionZ);
    }

    private static SectionChunks1122 game;

    private final ConcurrentHashMap<Long, Placed> chunks = new ConcurrentHashMap<>();
    private final Marks marks;
    private WeakReference<Object> level = new WeakReference<>(null);

    SectionChunks1122(Marks marks) {
        this.marks = marks;
    }

    /** Whether the game's sections are not what is drawn, so the chunks come from here. */
    public static boolean serves() {
        return SodiumSecondView.renders();
    }

    private static synchronized SectionChunks1122 game() {
        if (game == null) {
            SectionChunks1122 made = new SectionChunks1122(SectionChunks1122::askGame);
            SecondWorldView.addSectionDirtyListener((x, y, z, immediate) -> made.marked(x, y, z, immediate));
            game = made;
        }
        return game;
    }

    /** The renderer's lists of sections belong to the client thread. */
    private static void askGame(int x, int y, int z) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.level != null && mc.levelRenderer != null) mc.levelRenderer.setSectionDirty(x, y, z);
        });
    }

    /** The chunk of the client level at a block position, or null without a level or above and below it. */
    public static RenderChunk at(int blockX, int blockY, int blockZ) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        int y = blockY >> 4;
        if (level == null || y < level.getMinSection() || y >= level.getMaxSection()) return null;
        var legacy = legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft();
        var camera = mc.gameRenderer.getMainCamera().getPosition();
        return game().at(level, legacyconnector.v1_12_2.net.minecraft.client.Minecraft.mcc$get$world(legacy), RenderGlobal.mcc$instance(), blockX >> 4, y, blockZ >> 4,
                SectionPos.blockToSectionCoord(camera.x), SectionPos.blockToSectionCoord(camera.z), mc.options.getEffectiveRenderDistance() + 2, level.getSectionsCount());
    }

    /** The chunks known at present, in no order. */
    public static RenderChunk[] all() {
        return game().chunks.values().toArray(new RenderChunk[0]);
    }

    /**
     * The chunk at a section place. Another level starts anew; once there are more than the view can hold, those out of its reach go, as 1.12's grid moved
     * them to a place on the other side.
     */
    RenderChunk at(Object level, World world, RenderGlobal renderer, int x, int y, int z, int centreX, int centreZ, int reach, int height) {
        if (this.level.get() != level) {
            synchronized (this) {
                if (this.level.get() != level) {
                    chunks.clear();
                    this.level = new WeakReference<>(level);
                }
            }
        }
        long key = SectionPos.asLong(x, y, z);
        Placed known = chunks.get(key);
        if (known != null) return known;
        Placed made = new Placed(world, renderer, marks, x, y, z);
        known = chunks.putIfAbsent(key, made);
        if (known != null) return known;
        long most = (2L * reach + 1) * (2L * reach + 1) * height;
        if (chunks.size() > most) chunks.values().removeIf(c -> c != made && (Math.abs(c.x - centreX) > reach || Math.abs(c.z - centreZ) > reach));
        return made;
    }

    int size() {
        return chunks.size();
    }

    /** The game marked a section dirty: 1.12's flag at the chunk was set from then to its next compile. */
    void marked(int x, int y, int z, boolean immediate) {
        Placed chunk = chunks.get(SectionPos.asLong(x, y, z));
        if (chunk != null) chunk.flag(immediate);
    }

    /** A chunk that stays at its place; what it holds was compiled by the renderer. */
    private static final class Placed extends RenderChunk {
        private final int x, y, z;
        private final Marks marks;
        /** 1.12's position of a chunk is an object of its own; this one never moves. */
        private final BlockPos at;

        Placed(World world, RenderGlobal renderer, Marks marks, int x, int y, int z) {
            super(world, renderer, 0);
            this.x = x;
            this.y = y;
            this.z = z;
            this.marks = marks;
            this.at = new BlockPos(x << 4, y << 4, z << 4);
            super.setPosition(x << 4, y << 4, z << 4);
        }

        void flag(boolean immediate) {
            super.setNeedsUpdate(immediate);
        }

        @Override
        public BlockPos getPosition() {
            return at;
        }

        /** The renderer places its sections. */
        @Override
        public void setPosition(int x, int y, int z) {
        }

        @Override
        public void setNeedsUpdate(boolean immediate) {
            flag(immediate);
            marks.dirty(x, y, z);
        }

        @Override
        public synchronized void mcc$compiled(CompiledChunk compiled) {
            setCompiledChunk(compiled);
        }

        /** The buffers are the renderer's. */
        @Override
        public void deleteGlResources() {
        }

        /** Drawn by the renderer, never as a section of a mod's own. */
        @Override
        public org.kylebeep.legacyconnector.client.DetachedSection mcc$own() {
            return null;
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.VertexBuffer getVertexBufferByLayer(int layer) {
            return null;
        }
    }
}
