package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.kylebeep.legacyconnector.core.degraded.Degraded;
import org.kylebeep.legacyconnector.core.flags.Flags;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Display lists as GPU geometry. A legacy mod compiles a list once and calls it every frame; replaying its recorded draws means
 * writing every vertex into the frame's buffers again, per call (a wireframe of a few hundred thousand lines, a model of hundreds of
 * boxes). The second call of a list in the world instead runs its actions once against a recorder: geometry lands, in the list's own
 * space, in one {@link VertexBuffer} per render type; the call after that sets the caller's matrix and draws the buffers.
 *
 * <p>What a list may do to be baked: draw geometry and change the matrix, colour and state as it likes inside, as long as it leaves
 * the caller's state, matrix and attribute stack as it found them and makes no real GL change (state at its end equals the state at
 * its call: its calls then have no effect beyond their geometry). The geometry depends on the emulated state at the call (texture,
 * blending, colour, light, polygon mode ...: {@link RenderContext.BakeState}); a call under another state bakes again, and a list
 * whose calls rarely agree with a bake goes back to replay for good. Everything else replays as before: calls in screens, captures,
 * the shadow pass, under a legacy projection or a texture matrix that moves ({@link #matrixed}; but for a projective texture, whose projection the draw hands to the program), nested calls, lists with translucent (sorted) render types, and lists
 * over the memory cap.</p>
 *
 * <p>Two things a list may leave changed: the colour and the texture it bound last. The baked list sets them as its replay would.</p>
 *
 * <p>One mesh is enough for most lists. A list called under several states in a frame (a sky dome drawn with one texture after the other) gets a copy
 * per state, like a vertex buffer ({@link KeptDraw}).</p>
 *
 * <p>Lit render types take their normals in the space the caller's pose leaves them (the CPU applied the normal matrix), the shaders'
 * light directions are fixed: the directions are moved into the list's space for the draw, which gives the same lighting.</p>
 */
final class BakedLists {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/DisplayLists");
    /** Bakes of one list before it is given up when its calls keep arriving under another state. */
    private static final int MAX_BAKES = 6;
    private static final int MAX_LISTS = 20000;
    private static final long CAP_BYTES = Math.max(1, Flags.DISPLAY_LIST_BAKE_MB.getInt(256)) * 1024L * 1024L;

    private static final Set<DisplayLists.Entry> LIVE = ConcurrentHashMap.newKeySet();
    private static final AtomicLong BYTES = new AtomicLong();
    private static final AtomicLong BAKED = new AtomicLong(), REFUSED = new AtomicLong(), DRAWS = new AtomicLong();
    private static final Map<String, Integer> REASONS = new ConcurrentHashMap<>();
    private static volatile boolean capNoted;

    private BakedLists() {}

    /** One render type's geometry of a list. */
    private record Seg(RenderType type, VertexBuffer buffer, boolean lit) {}

    /** The baked meshes of a list, valid for the state they were made under. */
    static final class Baked {
        /** The state it was made under, without what the geometry does not depend on. */
        final RenderContext.BakeState key;
        final Seg[] segs;
        final long bytes;
        /** Whether the geometry depends on the colour the list was called with (then it is part of the key). */
        final boolean colorDependent;
        /** Whether it depends on the texture the list was called with: not when the list binds its own before it draws. */
        final boolean textureDependent;
        /** The colour the list leaves current when it sets one itself (a list that colours its own draws), else null. */
        final float[] setsColor;
        /** The texture the list leaves bound when it binds another one than it was called with, else null. */
        final RenderContext.BoundTexture setsTexture;
        /** The box of all vertices in list space (min x, y, z, max x, y, z), null when unknown. */
        final float[] bounds;
        /** The lights, in list space, that its tinted corners were coloured for ({@link LitTint}), null when there are none. */
        final Vector3f[] litFor;

        Baked(RenderContext.BakeState key, Seg[] segs, long bytes, boolean colorDependent, boolean textureDependent, float[] setsColor,
                RenderContext.BoundTexture setsTexture, float[] bounds, Vector3f[] litFor) {
            this.bounds = bounds;
            this.litFor = litFor;
            this.key = RenderContext.without(key, !colorDependent, !textureDependent);
            this.segs = segs;
            this.bytes = bytes;
            this.colorDependent = colorDependent;
            this.textureDependent = textureDependent;
            this.setsColor = setsColor;
            this.setsTexture = setsTexture;
        }

        /** Leaves current what replaying the list would have left. */
        void leave() {
            if (setsColor != null) RenderContext.setColorAfterBake(setsColor);
            if (setsTexture != null) RenderContext.setTextureAfterBake(setsTexture);
        }

        boolean matches(RenderContext.BakeState now) {
            if (key.light() != now.light()) return false; // what differs most often, before all the rest is compared
            if (!key.equals(RenderContext.without(now, !colorDependent, !textureDependent))) return false;
            if (litFor == null) return true;
            Vector3f[] lights = RenderContext.callerLights();
            return lights != null && litFor[0].distanceSquared(lights[0]) < 1.0E-4F && litFor[1].distanceSquared(lights[1]) < 1.0E-4F;
        }
    }

    /** What a recorded render type's buffer is, until it is built. */
    private static final class Part {
        final RenderType type;
        final ByteBufferBuilder bytes;
        final BufferBuilder builder;

        Part(RenderType type) {
            this.type = type;
            this.bytes = new ByteBufferBuilder(Math.max(1536, type.bufferSize()));
            this.builder = new BufferBuilder(bytes, type.mode(), type.format());
        }
    }

    /** Takes the geometry of a list the way a buffer source does, a buffer per render type, and keeps it. */
    private static final class Recorder implements MultiBufferSource {
        final Map<RenderType, Part> parts = new LinkedHashMap<>();
        /** A render type whose draws must be sorted by distance on every upload, which a fixed mesh cannot do. */
        RenderType sorted;
        /**
         * Sorting changes nothing for geometry of one opaque-or-clear texture at full alpha (alpha blending of opaque texels replaces
         * what is behind them, whatever the order; legacy GL did not sort either), so such a list may be baked with a translucent type. Asked for each
         * render type, with the texture bound at its first draw: a list may bind several.
         */
        final java.util.function.Predicate<net.minecraft.resources.ResourceLocation> unsortedOk;

        Recorder(java.util.function.Predicate<net.minecraft.resources.ResourceLocation> unsortedOk) {
            this.unsortedOk = unsortedOk;
        }

        @Override
        public VertexConsumer getBuffer(RenderType type) {
            RenderContext.bakeDraws();
            Part p = parts.get(type);
            if (p == null) {
                if (type.sortOnUpload() && sorted == null && !unsortedOk.test(RenderContext.texture())) sorted = type;
                parts.put(type, p = new Part(type));
            }
            return p.builder;
        }

        void close() {
            for (Part p : parts.values()) p.bytes.close();
            parts.clear();
        }
    }

    /**
     * Draws the list from its baked meshes, baking it first when it has none for the state of this call.
     *
     * @return false when the caller must replay the list's actions (nothing has been drawn then, and the emulated state is as it was)
     */
    static boolean tryCall(DisplayLists.Entry e) {
        RenderContext.BakeState now = RenderContext.bakeState();
        if (now == null) {
            if (RenderContext.depthTestedPass()) {
                if (e.layers == null) e.layers = new KeptDraw.Layers();
                e.layers.pass(KeptDraw.frame(), true, RenderContext.writesDepth(), RenderContext::poseKey);
            }
            if (!SLOT_COPIES) return false;
            KeptDraw.Store<RenderContext.SlotState, DisplayLists.Entry> slots = e.slots;
            if (slots == null) {
                if (RenderContext.slotLight() == null || !RenderSystem.isOnRenderThread()) return false;
                e.slots = slots = new KeptDraw.Store<>(inSlots(e.actions));
            }
            return drawInSlot(slots);
        }
        if (e.layers == null && KeptDraw.Layers.watching(KeptDraw.frame())) e.layers = new KeptDraw.Layers();
        if (e.layers != null && e.layers.wantsBox() && e.baked instanceof Baked known) e.layers.box(known.bounds);
        if (e.layers != null && now.depthTest() && e.layers.pass(KeptDraw.frame(), false, now.depthWrite(), RenderContext::poseKey)) return false;
        if (++e.calls >= KeptDraw.REMEMBERED) { // see there
            e.calls /= 2;
            e.bakes /= 2;
        }
        int calls = e.calls;
        Baked b = (Baked) e.baked;
        if (b == null || !b.matches(now)) {
            if (calls < 2) return false; // a list called once is not worth the second run
            if (e.bakes >= MAX_BAKES && (long) e.bakes * MAX_BAKES > calls) {
                // several states in turn, or one that never settles: the copies tell them apart
                release(e);
                e.off = true;
                e.kept = new KeptDraw.Store<>(keeping(e.actions, false), KeptDraw.MAX_COPIES);
                if (e.layers != null) e.kept.layers = e.layers;
                return false;
            }
            if (LIVE.size() >= MAX_LISTS && b == null) {
                capNote("more than " + MAX_LISTS + " baked lists");
                e.off = true;
                return false;
            }
            e.bakes++;
            b = bake(e, now, false);
            if (b == null) return false;
        }
        if (!draw(b)) return false;
        b.leave();
        return true;
    }

    /** What became of a call under a texture matrix. */
    enum Call {
        /** Drawn from a copy. */
        DRAWN,
        /** There is a copy, but another pass over the same corners is written out, and the two have to agree. */
        WRITE_OUT,
        /** No copy can draw it, or none yet. */
        NO_COPY
    }

    /**
     * A call under a texture matrix that has stayed the same for a while: the copy's corners have gone through it, as those of a replay do. Such copies are
     * kept apart, so that the calls without a matrix never lose theirs to them.
     */
    static Call matrixed(DisplayLists.Entry e, org.joml.Matrix4f matrix) {
        if (org.kylebeep.legacyconnector.compat.IrisState.overridingShaders()) return Call.NO_COPY; // see drawKept
        if (e.matrices == null) e.matrices = new KeptDraw.SteadyMatrices();
        if (!e.matrices.held(matrix, KeptDraw.frame())) return Call.NO_COPY;
        RenderContext.BakeState now = RenderContext.bakeState(true);
        if (now == null) return Call.NO_COPY;
        KeptDraw.Store<RenderContext.BakeState, DisplayLists.Entry> store = e.matrixed;
        if (store == null) {
            e.matrixed = store = new KeptDraw.Store<>(keeping(e.actions, false), KeptDraw.MAX_COPIES);
            if (e.layers == null) e.layers = e.kept != null ? e.kept.layers : store.layers;
        }
        store.layers = e.layers;
        if (now.depthTest() && store.layers.pass(KeptDraw.frame(), false, now.depthWrite(), RenderContext::poseKey)) return Call.WRITE_OUT;
        return drawCopy(store, now) ? Call.DRAWN : Call.NO_COPY;
    }

    /** The copies of a {@link KeptDraw} (a list of its one action) or of a list, per state; {@code unsorted}: see {@link #bake}. */
    static KeptDraw.Copies<RenderContext.BakeState, DisplayLists.Entry> keeping(Runnable[] actions, boolean unsorted) {
        return new KeptDraw.Copies<>() {
            @Override
            public boolean matches(DisplayLists.Entry copy, RenderContext.BakeState state) {
                return copy.baked instanceof Baked b && b.matches(state); // none after a resource reload
            }

            @Override
            public DisplayLists.Entry make(RenderContext.BakeState state) {
                if (LIVE.size() >= MAX_LISTS) return null;
                DisplayLists.Entry e = new DisplayLists.Entry(actions);
                return bake(e, state, unsorted) == null ? null : e;
            }

            @Override
            public void release(DisplayLists.Entry copy) {
                BakedLists.release(copy);
            }
        };
    }

    /**
     * Draws a kept draw from the GPU. Not with a mod's own shader program, a clip plane or a shader pack: a copy's state does not hold the first two, and a
     * pack has its own vertex formats. What was batched before is drawn first, as GL had drawn it by now.
     */
    static boolean drawKept(KeptDraw.Store<RenderContext.BakeState, DisplayLists.Entry> store) {
        if (!DisplayLists.baking() || org.kylebeep.legacyconnector.compat.IrisState.overridingShaders()) return false;
        RenderContext.BakeState now = RenderContext.bakeState();
        if (now == null) {
            if (RenderContext.depthTestedPass()) store.layers.pass(KeptDraw.frame(), true, RenderContext.writesDepth(), RenderContext::poseKey);
            return false;
        }
        if (now.depthTest() && store.layers.pass(KeptDraw.frame(), false, now.depthWrite(), RenderContext::poseKey)) return false;
        return drawCopy(store, now);
    }

    private static boolean drawCopy(KeptDraw.Store<RenderContext.BakeState, DisplayLists.Entry> store, RenderContext.BakeState now) {
        DisplayLists.Entry e = store.get(now);
        if (e == null || !(e.baked instanceof Baked b)) return false;
        if (store.layers.wantsBox()) store.layers.box(b.bounds);
        RenderContext.flushPending();
        if (!draw(b)) return false;
        b.leave();
        return true;
    }

    /**
     * Copies for items in slots (#105) are off, every such item is written out: they were never run in a game. Before this becomes true, a client has to show
     * inventory pictures equal to those without copies, for enchanted, damaged and animated items and after the resources were loaded again.
     */
    private static final boolean SLOT_COPIES = false;

    /** Geometry of a slot item below this many bytes (some 30 quads) is written out: a draw call of its own costs more. */
    private static final int MIN_SLOT_BYTES = 4096;

    /**
     * The copies of a list or kept draw for items in slots. The light of a slot is in the vertices' normals ({@link SlotLight}) and depends on how the item
     * is turned, so a copy holds the geometry turned and sized as in the slot; only its place is left to the draw.
     */
    static KeptDraw.Copies<RenderContext.SlotState, DisplayLists.Entry> inSlots(Runnable[] actions) {
        return new KeptDraw.Copies<>() {
            @Override
            public boolean matches(DisplayLists.Entry copy, RenderContext.SlotState state) {
                return copy.baked instanceof Baked b && copy.slot.sameView(state) && b.matches(state.state());
            }

            @Override
            public DisplayLists.Entry make(RenderContext.SlotState state) {
                if (LIVE.size() >= MAX_LISTS) return null;
                DisplayLists.Entry e = new DisplayLists.Entry(actions);
                e.slot = state;
                Baked b = bake(e, state.state(), false);
                if (b == null) return null;
                if (b.bytes >= MIN_SLOT_BYTES) return e;
                BakedLists.release(e);
                return null;
            }

            @Override
            public void release(DisplayLists.Entry copy) {
                BakedLists.release(copy);
            }
        };
    }

    /**
     * Draws a list or kept draw of an item in a slot from the GPU, after what was batched before it. Only where the game draws items at once: with buffers
     * of another kind (a mod that collects the whole hotbar and draws it later) the item would come before its background.
     */
    static boolean drawInSlot(KeptDraw.Store<RenderContext.SlotState, DisplayLists.Entry> store) {
        if (!SLOT_COPIES || !DisplayLists.baking() || RenderContext.slotLight() == null || RenderContext.unkept()
                || org.kylebeep.legacyconnector.compat.IrisState.overridingShaders()) return false;
        RenderContext.SlotState now = RenderContext.slotState();
        if (now == null) return false;
        DisplayLists.Entry e = store.get(now);
        if (e == null || !(e.baked instanceof Baked b)) return false;
        RenderContext.flushPending();
        if (!draw(b, true)) return false;
        b.leave();
        return true;
    }

    /** {@code unsorted}: blended quads keep the order they were made in, whatever their texture. */
    private static Baked bake(DisplayLists.Entry e, RenderContext.BakeState now, boolean unsorted) {
        // a texture a mod loaded through raw GL (legacyconnector:gl/<id>) cannot be scanned: legacy GL never sorted either, so full alpha is enough
        Recorder rec = new Recorder(texture -> {
            boolean rawGl = texture != null && "legacyconnector".equals(texture.getNamespace()) && texture.getPath().startsWith("gl/");
            return unsorted || now.a() >= 0.999F && (rawGl || TextureAlpha.binary(texture));
        });
        RenderContext.BakeRun run = RenderContext.beginBake(rec, e.slot);
        String why = null;
        long quads0 = RenderContext.quads();
        boolean dep = true;
        float[] sets = null;
        boolean depTexture = true;
        RenderContext.BoundTexture setsTexture = null;
        Vector3f[] litFor = null;
        try {
            DisplayLists.runActions(e);
            dep = RenderContext.bakeColorDependent(run);
            sets = RenderContext.bakeColorSet(run);
            depTexture = RenderContext.bakeTextureDependent(run);
            setsTexture = RenderContext.bakeTextureSet(run, now);
            litFor = RenderContext.bakeLights(run);
            if (rec.sorted != null) why = "translucent render type " + rec.sorted;
            else if (run.ownState()) why = "a clip plane, secondary colour, stipple, fog coordinate or edge flag of its own";
            else if (!run.clean()) why = "changes real GL state or leaves attributes pushed";
            else if (!RenderContext.bakeStateIs(now, !dep, e.slot != null)) why = "leaves the emulated state changed: " + RenderContext.bakeStateDiff(now);
            else if (!run.poseBack()) why = "leaves its matrix changed";
            else if (run.s.bakeFacing) why = "points, which face the camera of each call";
            else if (!run.projectionKept()) why = "texture projection of its own";
        } catch (Throwable t) {
            why = "threw " + t;
        } finally {
            RenderContext.endBake(run, now);
        }
        if (why != null) {
            rec.close();
            e.off = true;
            REFUSED.incrementAndGet();
            REASONS.merge(why.replaceAll("[0-9a-fA-F]{6,}|@\\w+", "#"), 1, Integer::sum);
            if (REFUSED.get() <= 5) LOG.info("display list not baked: {}", why);
            return null;
        }
        List<Seg> segs = new ArrayList<>();
        long bytes = 0;
        float[] bounds = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        try {
            for (Part p : rec.parts.values()) {
                MeshData mesh = p.builder.build();
                if (mesh == null) continue;
                grow(bounds, mesh, p.type);
                long size = (long) mesh.drawState().vertexCount() * p.type.format().getVertexSize();
                VertexBuffer vb = new VertexBuffer(VertexBuffer.Usage.STATIC);
                vb.bind();
                vb.upload(mesh);
                VertexBuffer.unbind();
                boolean lit = p.type.format().contains(VertexFormatElement.NORMAL) && p.type.format().contains(VertexFormatElement.UV2);
                segs.add(new Seg(p.type, vb, lit));
                bytes += size;
            }
        } catch (Throwable t) {
            for (Seg s : segs) s.buffer.close();
            LOG.debug("display list not baked: upload failed", t);
            e.off = true;
            return null;
        } finally {
            rec.close();
        }
        if (BYTES.get() + bytes > CAP_BYTES) {
            for (Seg s : segs) s.buffer.close();
            capNote("more than " + (CAP_BYTES >> 20) + " MB of baked geometry");
            e.off = true;
            return null;
        }
        if (BAKED.get() < 12) {
            StringBuilder sb = new StringBuilder();
            for (Seg s : segs) sb.append(s.type.mode()).append(' ');
            LOG.info("display list baked: {} actions, {} bytes, replay drew {} primitives, segments {}, key polygonMode={} colour={},{},{},{} light={}", e.actions.length,
                    bytes, RenderContext.quads() - quads0, sb, now.polygonFront(), now.r(), now.g(), now.b(), now.a(), now.light());
        }
        Baked nb = new Baked(now, segs.toArray(new Seg[0]), bytes, dep, depTexture, dep ? null : sets, setsTexture, bounds[0] <= bounds[3] ? bounds : null, litFor);
        Baked old = (Baked) e.baked;
        e.baked = nb;
        BYTES.addAndGet(bytes);
        LIVE.add(e);
        BAKED.incrementAndGet();
        if (old != null) free(old);
        return nb;
    }

    /** Widens {@code box} (min x, y, z, max x, y, z) by the positions of a built mesh. */
    private static void grow(float[] box, MeshData mesh, RenderType type) {
        java.nio.ByteBuffer vertices = mesh.vertexBuffer();
        int stride = type.format().getVertexSize();
        int offset = type.format().getOffset(VertexFormatElement.POSITION);
        for (int v = 0, n = mesh.drawState().vertexCount(); v < n; v++) {
            int at = vertices.position() + v * stride + offset;
            for (int axis = 0; axis < 3; axis++) {
                float c = vertices.getFloat(at + axis * 4);
                if (c < box[axis]) box[axis] = c;
                if (c > box[axis + 3]) box[axis + 3] = c;
            }
        }
    }

    /**
     * Whether the box lies wholly beyond one side of the view volume, so that drawing it would put no pixel on screen. The side planes get a margin of a
     * tenth: line shaders widen their geometry on screen.
     */
    private static boolean offScreen(Matrix4f mvp, float[] box) {
        int outside = 0x1F;
        Vector4f corner = new Vector4f();
        for (int i = 0; i < 8 && outside != 0; i++) {
            mvp.transform(corner.set(box[(i & 1) == 0 ? 0 : 3], box[(i & 2) == 0 ? 1 : 4], box[(i & 4) == 0 ? 2 : 5], 1.0F));
            float side = corner.w * 1.1F;
            int mask = 0;
            if (corner.x < -side) mask |= 1;
            if (corner.x > side) mask |= 2;
            if (corner.y < -side) mask |= 4;
            if (corner.y > side) mask |= 8;
            if (corner.z < -corner.w) mask |= 16; // behind the near plane
            outside &= mask;
        }
        return outside != 0;
    }

    private static void capNote(String what) {
        if (capNoted) return;
        capNoted = true;
        Degraded.note(Degraded.Category.OTHER, "display lists", "bake cap", "Baked display lists reached the cap (" + what + "); further lists are replayed every call");
    }

    private static boolean draw(Baked b) {
        return draw(b, false);
    }

    /** {@code inSlot}: the geometry is turned and lit as the caller's pose has it already, only its place is missing. */
    private static boolean draw(Baked b, boolean inSlot) {
        PoseStack.Pose caller = RenderContext.callerPose();
        if (caller == null) return false;
        if (b.segs.length == 0) return true;
        boolean anyLit = false;
        for (Seg s : b.segs) anyLit |= s.lit && !inSlot;
        Vector3f[] lights = null;
        if (anyLit) {
            lights = lights();
            if (lights == null) return false; // the shaders' light directions cannot be read: replay
        }
        Matrix4f modelView = new Matrix4f(RenderSystem.getModelViewMatrix());
        if (inSlot) modelView.translate(caller.pose().m30(), caller.pose().m31(), caller.pose().m32());
        else modelView.mul(caller.pose());
        Matrix4f projection = RenderSystem.getProjectionMatrix();
        // a mod keeping thousands of lists in the world (ore wireframes) pays a draw call for each; the ones out of view are left out
        if (b.bounds != null && offScreen(new Matrix4f(projection).mul(modelView), b.bounds)) return true;
        if (b.key.projected()) LegacyFixedFunction.projection(RenderContext.callerProjection());
        Vector3f[] saved = anyLit ? new Vector3f[] {new Vector3f(lights[0]), new Vector3f(lights[1])} : null;
        try {
            for (Seg s : b.segs) {
                s.type.setupRenderState();
                try {
                    ShaderInstance shader = RenderSystem.getShader();
                    if (shader == null) continue;
                    if (anyLit && s.lit) {
                        // the buffer's normals are in list space; vanilla's are rotated by the pose's normal matrix, against light directions fixed in the world
                        RenderSystem.setShaderLights(caller.normal().transformTranspose(new Vector3f(saved[0])),
                                caller.normal().transformTranspose(new Vector3f(saved[1])));
                    }
                    s.buffer.bind();
                    s.buffer.drawWithShader(modelView, projection, shader);
                    VertexBuffer.unbind();
                } finally {
                    s.type.clearRenderState();
                }
            }
        } finally {
            LegacyFixedFunction.projection(null);
            if (anyLit) RenderSystem.setShaderLights(saved[0], saved[1]);
        }
        DRAWS.incrementAndGet();
        return true;
    }

    /** The light directions the lit shaders use now, or null when they cannot be read. */
    static Vector3f[] lights() {
        Vector3f[] l = RenderSystem.shaderLightDirections; // asked for every vertex of an unlit draw
        return l != null && l.length >= 2 && l[0] != null && l[1] != null ? l : null;
    }

    // ------------------------------------------------------------------ freeing

    static void release(DisplayLists.Entry e) {
        Object old = e.baked;
        e.baked = null;
        LIVE.remove(e);
        if (old instanceof Baked b) free(b);
    }

    /** The list is gone: its copies go with it (they belong to the render thread). */
    static void releaseKept(DisplayLists.Entry e) {
        KeptDraw.Store<RenderContext.BakeState, DisplayLists.Entry> kept = e.kept;
        e.kept = null;
        release(kept);
    }

    static void releaseMatrixed(DisplayLists.Entry e) {
        KeptDraw.Store<RenderContext.BakeState, DisplayLists.Entry> matrixed = e.matrixed;
        e.matrixed = null;
        release(matrixed);
    }

    private static void release(KeptDraw.Store<RenderContext.BakeState, DisplayLists.Entry> kept) {
        if (RenderSystem.isOnRenderThread()) kept.release();
        else RenderSystem.recordRenderCall(kept::release);
    }

    private static void free(Baked b) {
        BYTES.addAndGet(-b.bytes);
        Runnable close = () -> {
            for (Seg s : b.segs) s.buffer.close();
        };
        if (RenderSystem.isOnRenderThread()) close.run();
        else RenderSystem.recordRenderCall(close::run);
    }

    /** Resource reload: the baked texture coordinates are stale. */
    static void clearAll() {
        for (DisplayLists.Entry e : LIVE) {
            release(e);
            e.off = false;
            e.bakes = 0;
        }
    }

    /** For the log: lists baked, bytes held, draws from buffers. */
    static String stats() {
        return LIVE.size() + " lists, " + (BYTES.get() >> 10) + " KB, " + BAKED.get() + " bakes, " + DRAWS.get() + " draws, " + REFUSED.get() + " not bakeable " + REASONS + " ineligible calls " + java.util.Arrays.toString(RenderContext.NOT_ELIGIBLE);
    }
}
