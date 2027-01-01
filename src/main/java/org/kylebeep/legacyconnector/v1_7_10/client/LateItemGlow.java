package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;

/**
 * The additive light of items, mobs and block entities in the world under a shader pack, drawn after the pack's deferred passes. Items are drawn before them, and light writes no
 * depth: where only sky is behind it, those passes take the pixel for sky and paint their own over it (Complementary blends its clouds over the
 * colour, which cut a gap into a held blade's glow, and replaces the whole sky in the Nether and the End). Iris runs them right before the level's
 * translucent terrain, so light in the world's projection is drawn there, under the water it may lie behind; light with a projection of its own (the
 * hand, in front of everything) after the particles. Outside of that span of a level, and for anything else, buffers are the caller's. A level drawn
 * in the middle of another (a second camera, a mirror) draws its own light into its own picture; the outer level's waits for the outer level.
 */
public final class LateItemGlow {
    /** What was collected under one projection and model-view matrix: the hand has its own. */
    private static final class Group {
        final Matrix4f projection, modelView;
        final VertexSorting sorting;
        final Map<RenderType, Part> parts = new LinkedHashMap<>();

        Group(Matrix4f projection, Matrix4f modelView, VertexSorting sorting) {
            this.projection = new Matrix4f(projection);
            this.modelView = new Matrix4f(modelView);
            this.sorting = sorting;
        }
    }

    private record Part(ByteBufferBuilder bytes, BufferBuilder builder) {}

    /** The light of the level being drawn, and of the levels it is drawn in the middle of. */
    private static List<Group> groups = new ArrayList<>();
    private static final ArrayDeque<List<Group>> OUTER = new ArrayDeque<>();
    private static final ArrayDeque<ByteBufferBuilder> FREE = new ArrayDeque<>();
    private static boolean collecting, installed;
    /** The projection the level being drawn has, and those of the levels it is drawn in the middle of. */
    private static Matrix4f level;
    private static final ArrayDeque<Matrix4f> OUTER_LEVELS = new ArrayDeque<>();

    private LateItemGlow() {}

    private static void onStage(RenderLevelStageEvent e) {
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) start(RenderSystem.getProjectionMatrix());
        else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) finish();
    }

    /** A frame begins: what is left of a level that broke off is dropped. */
    static void newFrame() {
        do {
            for (Group g : groups) drop(g);
            groups.clear();
            if (!OUTER.isEmpty()) groups = OUTER.pop();
        } while (!groups.isEmpty() || !OUTER.isEmpty());
        collecting = false;
        level = null;
        OUTER_LEVELS.clear();
    }

    static void start() {
        start(new Matrix4f());
    }

    /** A level is being drawn, in the middle of another when that one still collects. */
    static void start(Matrix4f projection) {
        if (collecting) {
            OUTER.push(groups);
            OUTER_LEVELS.push(level);
            groups = new ArrayList<>();
        }
        collecting = true;
        level = new Matrix4f(projection);
    }

    /** Whether light of the world drawn now is kept until after the deferred passes. Not what has another projection: a mod draws a picture of its own. */
    static boolean waits() {
        install();
        return RenderSystem.isOnRenderThread() && waits(RenderSystem.getProjectionMatrix());
    }

    static boolean waits(Matrix4f projection) {
        return collecting && projection.equals(level);
    }

    private static void install() {
        if (installed || !RenderSystem.isOnRenderThread()) return;
        installed = true; // the first frame goes without
        NeoForge.EVENT_BUS.addListener(LateItemGlow::onStage);
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Pre e) -> newFrame());
    }

    /** The buffer for item light of {@code type}: kept until later, or {@code now}'s where nothing would draw it later. */
    static VertexConsumer buffer(MultiBufferSource now, RenderType type) {
        if (!RenderSystem.isOnRenderThread()) return now.getBuffer(type);
        install();
        if (!collecting) return now.getBuffer(type);
        return collect(RenderSystem.getProjectionMatrix(), RenderSystem.getModelViewMatrix(), RenderSystem.getVertexSorting(), type);
    }

    static VertexConsumer collect(Matrix4f projection, Matrix4f modelView, VertexSorting sorting, RenderType type) {
        Group group = null;
        for (Group g : groups) {
            if (g.projection.equals(projection) && g.modelView.equals(modelView)) {
                group = g;
                break;
            }
        }
        if (group == null) groups.add(group = new Group(projection, modelView, sorting));
        Part part = group.parts.get(type);
        if (part == null) {
            ByteBufferBuilder bytes = FREE.isEmpty() ? new ByteBufferBuilder(1536) : FREE.pop();
            group.parts.put(type, part = new Part(bytes, new BufferBuilder(bytes, type.mode(), type.format())));
        }
        return part.builder;
    }

    /** Before the translucent terrain, after the pack's deferred passes: the light in the world's projection. */
    public static void beforeTranslucentTerrain() {
        if (collecting && !groups.isEmpty()) draw(take(RenderSystem.getProjectionMatrix()));
    }

    /** After the particles: the rest, which is the hand's. What comes later is drawn at once. */
    private static void finish() {
        List<Group> rest = end();
        if (!rest.isEmpty()) draw(rest);
    }

    /** The level's light that is still to draw; the outer level, if there is one, collects on. */
    static List<Group> end() {
        List<Group> rest = take(null);
        collecting = !OUTER.isEmpty();
        if (collecting) {
            groups = OUTER.pop();
            level = OUTER_LEVELS.pop();
        }
        return rest;
    }

    /** Takes out the groups of a projection, all for null. */
    static List<Group> take(Matrix4f projection) {
        List<Group> taken = new ArrayList<>();
        for (Iterator<Group> it = groups.iterator(); it.hasNext();) {
            Group g = it.next();
            if (projection != null && !g.projection.equals(projection)) continue;
            taken.add(g);
            it.remove();
        }
        return taken;
    }

    static int waiting() {
        return groups.size();
    }

    private static void draw(List<Group> groups) {
        for (Group g : groups) {
            RenderSystem.backupProjectionMatrix();
            RenderSystem.setProjectionMatrix(g.projection, g.sorting);
            RenderSystem.getModelViewStack().pushMatrix().set(g.modelView);
            RenderSystem.applyModelViewMatrix();
            try {
                for (Iterator<Map.Entry<RenderType, Part>> it = g.parts.entrySet().iterator(); it.hasNext();) {
                    Map.Entry<RenderType, Part> e = it.next();
                    it.remove();
                    try {
                        MeshData mesh = e.getValue().builder.build();
                        if (mesh != null) e.getKey().draw(mesh);
                    } finally {
                        free(e.getValue());
                    }
                }
            } finally {
                drop(g);
                RenderSystem.getModelViewStack().popMatrix();
                RenderSystem.applyModelViewMatrix();
                RenderSystem.restoreProjectionMatrix();
            }
        }
    }

    private static void drop(Group g) {
        for (Part p : g.parts.values()) free(p);
        g.parts.clear();
    }

    private static void free(Part p) {
        p.bytes.discard();
        FREE.push(p.bytes);
    }
}
