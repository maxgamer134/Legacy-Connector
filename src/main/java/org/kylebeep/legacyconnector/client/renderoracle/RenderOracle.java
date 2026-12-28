package org.kylebeep.legacyconnector.client.renderoracle;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.fog.FogRenderer;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;
import org.kylebeep.legacyconnector.core.flags.Flags;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;
import org.kylebeep.legacyconnector.v1_7_10.client.TextureLocations;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The rendering oracle: runs legacy rendering scenarios ({@link OracleScenarios}) through the GL emulation into the game's real render
 * targets, records the legacy calls they made ({@link RenderTrace}), plays the same calls into a CPU reference of the OpenGL 1.x
 * fixed-function pipeline ({@link RefGl}, {@link RefDriver}) and compares the two images per pixel. A difference means the emulation
 * draws something the original game would not have drawn. Results: one log line {@code RENDER ORACLE: N scenarios, M passed, K failed},
 * {@code report.txt} and, per failing scenario, reference / emulated / diff PNGs in {@code <game dir>/render-oracle/}.
 *
 * <p>Run it from the screenshot test ({@code SCENARIO=renderoracle tools/dev/quick-shots.sh}, filter with
 * {@code -PrenderOracle=<name fragments>}) or from a live session ({@code tools/dev/js.sh} with
 * {@code Java.type('org.kylebeep.legacyconnector.client.renderoracle.RenderOracle').run('')}). Must run on the render thread with no
 * level frame in progress (the title screen tick is the intended place).</p>
 */
public final class RenderOracle {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/RenderOracle");
    /** Per channel difference (of 255) still counted as equal: covers 8-bit rounding of colours and blend results. */
    static final int TOLERANCE = 6;
    /** Failing pixels allowed (edge rasterization differs between drivers): at least this many, or this share of the image. */
    static final int MIN_BAD_PIXELS = 16;
    static final double BAD_SHARE = 0.002;

    private RenderOracle() {}

    /** One scenario run: a name, the frame it runs in and its result. */
    record Result(String name, String status, String detail, long badMain, long badFbs, List<String> images) {}

    /** Runs every scenario whose name contains one of the comma-separated fragments (all when empty) and returns the summary line. */
    public static String run(String filter) {
        Minecraft mc = Minecraft.getInstance();
        Path out = Path.of(Flags.RENDER_ORACLE_DIR.get(new java.io.File(mc.gameDirectory, "render-oracle").getPath()));
        return run(filter, out);
    }

    static String run(String filter, Path out) {
        RenderSystem.assertOnRenderThread();
        try {
            Files.createDirectories(out);
        } catch (IOException e) {
            LOG.warn("Cannot create {}", out, e);
        }
        RenderTrace.converter = Convert1122::convert;
        OracleScenarios.Textures textures = OracleScenarios.Textures.create();
        List<Result> results = new ArrayList<>();
        String[] frags = filter == null || filter.isBlank() ? new String[0] : filter.split(",");
        for (OracleScenarios.Scenario s : OracleScenarios.all()) {
            for (OracleScenarios.Frame frame : s.frames()) {
                String name = s.name() + (frame == OracleScenarios.Frame.WORLD || frame == OracleScenarios.Frame.MODERN ? "" : "@" + frame.name().toLowerCase(Locale.ROOT));
                if (frags.length > 0 && java.util.Arrays.stream(frags).map(String::trim).noneMatch(name::contains)) continue;
                Result r;
                try {
                    r = frame == OracleScenarios.Frame.MODERN ? runModern(s, name, textures, out) : runOne(s, frame, name, textures, out);
                } catch (Throwable t) {
                    LOG.warn("Render oracle scenario {} broke the harness", name, t);
                    r = new Result(name, "ERROR", "harness: " + t, 0, 0, List.of());
                    RenderTrace.stop();
                }
                results.add(r);
                LOG.info("Render oracle {}: {}{}", name, r.status(), r.detail().isEmpty() ? "" : " (" + r.detail() + ")");
            }
        }
        textures.close();
        long passed = results.stream().filter(r -> r.status().equals("PASS")).count();
        long failed = results.stream().filter(r -> r.status().equals("FAIL") || r.status().equals("ERROR")).count();
        long skipped = results.size() - passed - failed;
        String summary = "RENDER ORACLE: " + results.size() + " scenarios, " + passed + " passed, " + failed + " failed"
                + (skipped > 0 ? ", " + skipped + " skipped" : "");
        writeReport(out, results, summary);
        LOG.info("{} (report: {})", summary, out.resolve("report.txt"));
        return summary;
    }

    // ---------------------------------------------------------------- one scenario

    private static Result runOne(OracleScenarios.Scenario s, OracleScenarios.Frame frame, String name, OracleScenarios.Textures textures, Path out) {
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        int w = main.width, h = main.height;
        OracleScenarios.Ctx ctx = new OracleScenarios.Ctx(w, h, textures);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        buffers.endBatch();
        main.bindWrite(true);
        Matrix4f savedProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting savedSorting = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(new Matrix4f(), VertexSorting.ORTHOGRAPHIC_Z);
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.identity();
        RenderSystem.applyModelViewMatrix();
        FogRenderer.setupNoFog();
        Vector3f up = new Vector3f(0, 1, 0);
        RenderSystem.setShaderLights(up, up);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        modernDefaults();
        long quads0 = RenderContext.quadCount();
        GuiGraphicsExtractor gui = null;
        Throwable error = null;
        List<RenderTrace.Op> ops;
        try {
            if (frame == OracleScenarios.Frame.GUI) {
                gui = new GuiGraphicsExtractor(mc, buffers);
                RenderContext.beginGui(gui);
            } else {
                RenderContext.beginWorld(new PoseStack(), buffers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                        frame == OracleScenarios.Frame.SKY ? RenderContext.KIND_SKY : RenderContext.KIND_WORLD);
            }
            RenderTrace.start();
            try {
                s.body().accept(ctx);
            } catch (Throwable t) {
                error = t;
            }
        } finally {
            ops = RenderTrace.stop();
            RenderContext.end();
            if (gui != null) gui.flush();
            buffers.endBatch();
        }
        long emulatedQuads = RenderContext.quadCount() - quads0;
        // read back what the emulation drew, before anything else touches the targets
        float[] emulatedMain = readTarget(main.frameBufferId, w, h);
        List<Object> fbObjects = new ArrayList<>(ctx.framebuffers);
        List<float[]> emulatedFbs = new ArrayList<>();
        for (Object fb : fbObjects) {
            RenderTarget t = Convert1122.targetOf(fb);
            emulatedFbs.add(t == null ? null : readTarget(t.frameBufferId, t.width, t.height));
        }
        // leave the legacy state as the game expects it, then the modern one
        try {
            if (gui != null) RenderContext.beginGui(gui = new GuiGraphicsExtractor(mc, buffers));
            else RenderContext.beginWorld(new PoseStack(), buffers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    frame == OracleScenarios.Frame.SKY ? RenderContext.KIND_SKY : RenderContext.KIND_WORLD);
            OracleScenarios.epilogue(ctx);
        } catch (Throwable t) {
            LOG.warn("Render oracle epilogue of {} failed", name, t);
        } finally {
            RenderContext.end();
            if (gui != null) gui.flush();
            buffers.endBatch();
        }
        modelView.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(savedProjection, savedSorting);
        modernDefaults();
        main.bindWrite(true);

        // the reference
        RefGl ref = new RefGl(w, h);
        RefDriver driver = new RefDriver(ref, new GameEnv());
        driver.run(ops);
        ctx.dispose();

        List<String> problems = new ArrayList<>();
        if (error != null) {
            LOG.warn("Render oracle scenario {} threw", name, error);
            return new Result(name, "ERROR", "scenario threw " + error, 0, 0, List.of());
        }
        if (!ref.unsupported.isEmpty()) return new Result(name, "SKIP", "reference does not model: " + String.join("; ", ref.unsupported), 0, 0, List.of());
        if (ref.primitives == 0 && emulatedQuads > 0) problems.add("UNTRACED: the emulation drew " + emulatedQuads + " quads the trace did not show");
        List<String> images = new ArrayList<>();
        Path dir = out.resolve(name.replace('@', '_'));
        long badMain = compare(ref.main.c, emulatedMain, w, h, false, dir, "main", images);
        long badFbs = 0;
        for (int k = 0; k < fbObjects.size(); k++) {
            RefDriver.RefFb rf = driver.fbs.get(fbObjects.get(k));
            float[] em = emulatedFbs.get(k);
            if (rf == null || rf.target == null || em == null) continue;
            if (em.length != rf.target.c.length) {
                problems.add("framebuffer " + k + " size differs");
                continue;
            }
            long bad = compare(rf.target.c, em, rf.target.w, rf.target.h, true, dir, "fb" + k, images);
            if (bad > 0) problems.add("framebuffer " + k + ": " + bad + " pixels differ");
            badFbs += bad;
        }
        if (badMain > 0) problems.add(0, "main: " + badMain + " pixels differ");
        String notes = ref.notes.isEmpty() ? "" : " [notes: " + String.join("; ", ref.notes) + "]";
        boolean fail = badMain > 0 || badFbs > 0;
        return new Result(name, fail ? "FAIL" : "PASS", String.join("; ", problems) + notes, badMain, badFbs, images);
    }

    /**
     * A 1.20.1 scenario: its reference (the 1.21.1 API) and its body (the adapters translated 1.20.1 code calls) each draw on a cleared main target
     * with the same projection, and the two read backs are compared. An exception from the body is a failure of the adapters.
     */
    private static Result runModern(OracleScenarios.Scenario s, String name, OracleScenarios.Textures textures, Path out) {
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        int w = main.width, h = main.height;
        OracleScenarios.Ctx ctx = new OracleScenarios.Ctx(w, h, textures);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        buffers.endBatch();
        Matrix4f savedProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting savedSorting = RenderSystem.getVertexSorting();
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        float[][] images = new float[2][];
        Throwable[] errors = new Throwable[2];
        try {
            for (int pass = 0; pass < 2; pass++) {
                main.bindWrite(true);
                RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, w, h, 0, -1000, 1000), VertexSorting.ORTHOGRAPHIC_Z);
                modelView.identity();
                RenderSystem.applyModelViewMatrix();
                FogRenderer.setupNoFog();
                RenderSystem.setShaderColor(1, 1, 1, 1);
                modernDefaults();
                try {
                    (pass == 0 ? s.reference() : s.body()).accept(ctx);
                } catch (Throwable t) {
                    errors[pass] = t;
                    try {
                        // a builder left half built would break the next begin of every 1.20.1 mod (and the game's own tesselator draws)
                        org.kylebeep.legacyconnector.v1_20_1.migrate.CompatBufferBuilder.of(com.mojang.blaze3d.vertex.Tesselator.getInstance()).discard();
                    } catch (Throwable ignored) {
                        // nothing was building
                    }
                }
                buffers.endBatch();
                images[pass] = readTarget(main.frameBufferId, w, h);
            }
        } finally {
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(savedProjection, savedSorting);
            RenderSystem.setShaderColor(1, 1, 1, 1);
            modernDefaults();
            ctx.dispose();
            main.bindWrite(true);
        }
        if (errors[0] != null) {
            LOG.warn("Render oracle reference of {} threw", name, errors[0]);
            return new Result(name, "ERROR", "reference threw " + errors[0], 0, 0, List.of());
        }
        if (errors[1] != null) {
            LOG.warn("Render oracle scenario {} threw", name, errors[1]);
            return new Result(name, "FAIL", "the adapters threw " + errors[1], 0, 0, List.of());
        }
        List<String> images2 = new ArrayList<>();
        long bad = compare(images[0], images[1], w, h, false, out.resolve(name), "main", images2);
        return new Result(name, bad > 0 ? "FAIL" : "PASS", bad > 0 ? "main: " + bad + " pixels differ" : "", bad, 0, images2);
    }

    /** The modern state a scenario may have changed through raw GL calls (scissor, masks, blend equation and colour), back to the game's. */
    private static void modernDefaults() {
        RenderSystem.disableScissor();
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.depthMask(true);
        RenderSystem.blendEquation(0x8006); // GL_FUNC_ADD
        org.lwjgl.opengl.GL14C.glBlendColor(0, 0, 0, 0);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.lineWidth(1);
        RenderSystem.activeTexture(0x84C0); // GL_TEXTURE0
    }

    // ---------------------------------------------------------------- comparison and images

    /**
     * Counts the pixels that differ beyond {@link #TOLERANCE} in a channel and have no equal pixel in the other image's 3x3 neighbourhood
     * (so a polygon edge rasterized one pixel off does not count). Returns 0 when the count stays under the allowance; otherwise writes the
     * three images and returns the count.
     */
    private static long compare(float[] ref, float[] em, int w, int h, boolean alpha, Path dir, String label, List<String> images) {
        int channels = alpha ? 4 : 3;
        boolean[] bad = new boolean[w * h];
        long count = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                if (equal(ref, i, em, i, channels)) continue;
                if (nearMatch(ref, em, x, y, w, h, channels) && nearMatch(em, ref, x, y, w, h, channels)) continue;
                bad[i] = true;
                count++;
            }
        }
        if (count <= Math.max(MIN_BAD_PIXELS, (long) (w * (long) h * BAD_SHARE))) return 0;
        try {
            Files.createDirectories(dir);
            writePng(ref, w, h, alpha, null, dir.resolve(label + "-reference.png"));
            writePng(em, w, h, alpha, null, dir.resolve(label + "-emulated.png"));
            writePng(em, w, h, alpha, bad, dir.resolve(label + "-diff.png"));
            images.add(dir.resolve(label + "-reference.png").toString());
            images.add(dir.resolve(label + "-emulated.png").toString());
            images.add(dir.resolve(label + "-diff.png").toString());
        } catch (IOException e) {
            LOG.warn("Cannot write the render oracle images of {}", dir, e);
        }
        return count;
    }

    private static boolean equal(float[] a, int i, float[] b, int j, int channels) {
        for (int k = 0; k < channels; k++) if (Math.abs(Math.round(a[i * 4 + k] * 255) - Math.round(b[j * 4 + k] * 255)) > TOLERANCE) return false;
        return true;
    }

    /** Whether pixel (x, y) of {@code a} equals some pixel of {@code b} in its 3x3 neighbourhood. */
    private static boolean nearMatch(float[] a, float[] b, int x, int y, int w, int h, int channels) {
        int i = y * w + x;
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                int nx = x + dx, ny = y + dy;
                if (nx < 0 || ny < 0 || nx >= w || ny >= h) continue;
                if (equal(a, i, b, ny * w + nx, channels)) return true;
            }
        }
        return false;
    }

    /** Writes an RGBA image (row 0 at the bottom, as GL) top row first; with {@code mark}, differing pixels magenta over a dimmed image. */
    private static void writePng(float[] c, int w, int h, boolean alpha, boolean[] mark, Path file) throws IOException {
        try (NativeImage img = new NativeImage(NativeImage.Format.RGBA, w, h, false)) {
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int i = y * w + x;
                    int r = Math.round(c[i * 4] * 255), g = Math.round(c[i * 4 + 1] * 255), b = Math.round(c[i * 4 + 2] * 255);
                    int a = alpha ? Math.round(c[i * 4 + 3] * 255) : 255;
                    if (mark != null) {
                        if (mark[i]) {
                            r = 255;
                            g = 0;
                            b = 255;
                        } else {
                            r /= 3;
                            g /= 3;
                            b /= 3;
                        }
                        a = 255;
                    }
                    img.setPixelABGR(x, h - 1 - y, a << 24 | b << 16 | g << 8 | r);
                }
            }
            img.writeToFile(file);
        }
    }

    private static void writeReport(Path out, List<Result> results, String summary) {
        StringBuilder sb = new StringBuilder(summary).append("\n\n");
        for (Result r : results) {
            sb.append(String.format(Locale.ROOT, "%-5s %s%s%n", r.status(), r.name(), r.detail().isEmpty() ? "" : ": " + r.detail()));
            for (String img : r.images()) sb.append("        ").append(img).append('\n');
        }
        try {
            Files.writeString(out.resolve("report.txt"), sb.toString());
        } catch (IOException e) {
            LOG.warn("Cannot write the render oracle report", e);
        }
    }

    // ---------------------------------------------------------------- GL readback

    /** RGBA of a framebuffer object's colour attachment, row 0 at the bottom. */
    static float[] readTarget(int fbo, int w, int h) {
        ByteBuffer buf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder());
        int previous = GL11C.glGetInteger(GL30C.GL_READ_FRAMEBUFFER_BINDING);
        GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, fbo);
        GL11C.glPixelStorei(GL11C.GL_PACK_ALIGNMENT, 4);
        GL11C.glReadPixels(0, 0, w, h, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, buf);
        GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, previous);
        return toFloats(buf, w * h);
    }

    private static float[] toFloats(ByteBuffer buf, int pixels) {
        float[] out = new float[pixels * 4];
        for (int k = 0; k < pixels * 4; k++) out[k] = (buf.get(k) & 255) / 255.0F;
        return out;
    }

    /** Level 0 of a GL texture and its sampling parameters, as the reference samples it. */
    static RefGl.Tex readTexture(int id, String name) {
        if (id <= 0 || !GL11C.glIsTexture(id)) return null;
        int previous = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
        GlStateManager._bindTexture(id);
        try {
            int w = GL11C.glGetTexLevelParameteri(GL11C.GL_TEXTURE_2D, 0, GL11C.GL_TEXTURE_WIDTH);
            int h = GL11C.glGetTexLevelParameteri(GL11C.GL_TEXTURE_2D, 0, GL11C.GL_TEXTURE_HEIGHT);
            if (w <= 0 || h <= 0 || (long) w * h > 4096L * 4096L) return null;
            ByteBuffer buf = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder());
            GL11C.glPixelStorei(GL11C.GL_PACK_ALIGNMENT, 4);
            GL11C.glGetTexImage(GL11C.GL_TEXTURE_2D, 0, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, buf);
            RefGl.Tex t = new RefGl.Tex(name, w, h, toFloats(buf, w * h));
            t.minFilter = GL11C.glGetTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER);
            t.magFilter = GL11C.glGetTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER);
            t.wrapS = GL11C.glGetTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_S);
            t.wrapT = GL11C.glGetTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_T);
            return t;
        } finally {
            GlStateManager._bindTexture(previous);
        }
    }

    // ---------------------------------------------------------------- live traces of real frames

    private static int traceRemaining;
    private static boolean traceListening;
    private static Path tracePath;

    /**
     * Records the legacy GL calls of the next {@code frames} rendered frames (whatever legacy code draws in them) and writes them, each with the
     * bound draw framebuffer, colour mask, viewport and emulated quad count at that moment, plus the emulation's batch flushes and who caused
     * them, to {@code <render-oracle dir>/trace-<time>.txt}. Returns that path. Call on the render thread (tools/dev/js.sh does).
     */
    public static String traceFrames(int frames) {
        RenderSystem.assertOnRenderThread();
        RenderTrace.converter = Convert1122::convert;
        RenderTrace.annotator = RenderOracle::glNote;
        if (!traceListening) {
            traceListening = true;
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Pre e) -> traceFramePre());
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Post e) -> traceFramePost());
        }
        Minecraft mc = Minecraft.getInstance();
        Path dir = Path.of(Flags.RENDER_ORACLE_DIR.get(new java.io.File(mc.gameDirectory, "render-oracle").getPath()));
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            LOG.warn("Cannot create {}", dir, e);
        }
        tracePath = dir.resolve("trace-" + System.currentTimeMillis() + ".txt");
        traceRemaining = Math.max(1, frames);
        return tracePath.toString();
    }

    private static void traceFramePre() {
        if (traceRemaining <= 0 || RenderTrace.on) return;
        RenderTrace.live = true;
        RenderTrace.start();
    }

    private static void traceFramePost() {
        if (!RenderTrace.on || !RenderTrace.live || --traceRemaining > 0) return;
        List<RenderTrace.Op> ops = RenderTrace.stop();
        RenderTrace.live = false;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        StringBuilder sb = new StringBuilder("legacy GL trace: ").append(ops.size()).append(" calls; main target fbo=").append(main.frameBufferId)
                .append(" colour texture=").append(main.getColorTextureId()).append('\n');
        for (int i = 0; i < ops.size(); i++) sb.append(i).append('\t').append(ops.get(i)).append('\n');
        try {
            Files.writeString(tracePath, sb.toString());
            LOG.info("RENDER TRACE: {} legacy calls written to {}", ops.size(), tracePath);
        } catch (IOException e) {
            LOG.warn("Cannot write the render trace {}", tracePath, e);
        }
    }

    /** The GL state a live trace notes at each call. */
    private static String glNote() {
        int fbo = GL11C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING);
        ByteBuffer mask = ByteBuffer.allocateDirect(16).order(ByteOrder.nativeOrder());
        GL11C.glGetBooleanv(GL11C.GL_COLOR_WRITEMASK, mask);
        int[] vp = new int[4];
        GL11C.glGetIntegerv(GL11C.GL_VIEWPORT, vp);
        return "fbo=" + fbo + " mask=" + (mask.get(0) != 0 ? 'R' : '-') + (mask.get(1) != 0 ? 'G' : '-') + (mask.get(2) != 0 ? 'B' : '-')
                + (mask.get(3) != 0 ? 'A' : '-') + " vp=" + vp[0] + "," + vp[1] + "," + vp[2] + "x" + vp[3] + " quads=" + RenderContext.quadCount();
    }

    // ---------------------------------------------------------------- the game side of the reference

    private static final class GameEnv implements RefDriver.Env {
        @Override
        public RefGl.Tex textureById(int id) {
            return readTexture(id, "texture " + id);
        }

        @Override
        public RefGl.Tex textureByLocation(Object legacy) {
            Identifier modern = Convert1122.modernLocation(legacy);
            if (modern == null) return null;
            AbstractTexture t = Minecraft.getInstance().getTextureManager().getTexture(modern, null);
            return t == null ? null : readTexture(t.getId(), modern.toString());
        }

        @Override
        public boolean isMainFramebuffer(Object fb) {
            RenderTarget t = Convert1122.targetOf(fb);
            return t != null && t == Minecraft.getInstance().getMainRenderTarget();
        }

        @Override
        public int fboOf(Object fb) {
            return Convert1122.fboOf(fb);
        }

        @Override
        public int textureOf(Object fb) {
            return Convert1122.textureOf(fb);
        }

        @Override
        public int mainFboId() {
            return Minecraft.getInstance().getMainRenderTarget().frameBufferId;
        }

        @Override
        public int mainTextureId() {
            return Minecraft.getInstance().getMainRenderTarget().getColorTextureId();
        }
    }

    /** A synthetic texture registered for the scenarios. */
    static Identifier register(String name, NativeImage image) {
        Identifier modern = TextureLocations.modern("legacyconnector", "textures/render_oracle/" + name + ".png");
        DynamicTexture tex = new DynamicTexture(image);
        Minecraft.getInstance().getTextureManager().register(modern, tex);
        GlStateManager._bindTexture(tex.getId());
        GlStateManager._texParameter(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST);
        GlStateManager._texParameter(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
        GlStateManager._texParameter(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_S, GL11C.GL_REPEAT);
        GlStateManager._texParameter(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_T, GL11C.GL_REPEAT);
        GlStateManager._bindTexture(0);
        return modern;
    }
}
