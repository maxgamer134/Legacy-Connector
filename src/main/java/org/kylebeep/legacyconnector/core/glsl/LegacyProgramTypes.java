package org.kylebeep.legacyconnector.core.glsl;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.kylebeep.legacyconnector.compat.IrisState;

/**
 * Render types that draw legacy geometry with a mod's shader program: a wrapper around the type the emulation chose that, after the
 * wrapped type set its state up, replaces the shader by the program's real shader for the type's vertex format. Batching, sorting,
 * depth and blend state stay the wrapped type's. When the real shader cannot be made the wrapped type's own shader stays (unshaded).
 */
public final class LegacyProgramTypes {
    private record Key(RenderType base, int program, float alphaRef) {}

    private record FormatKey(RenderType base, int program, com.mojang.blaze3d.vertex.VertexFormat format,
            com.mojang.blaze3d.vertex.VertexFormat.Mode mode) {}

    private static final Map<FormatKey, RenderType> FORMAT_TYPES = new ConcurrentHashMap<>();
    /** Bounded: the base types of a sky with its own fog are made again with every fog colour. A type dropped here is made again with the same state. */
    private static final Map<Key, RenderType> TYPES = java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(java.util.Map.Entry<Key, RenderType> eldest) {
            return size() > 512;
        }
    });

    private LegacyProgramTypes() {}

    /** The type to draw with when a mod program is bound now, else {@code base} itself. {@link #wrap(RenderType, float)} without an alpha test. */
    public static RenderType wrap(RenderType base) {
        return wrap(base, -1.0F);
    }

    /**
     * {@link #wrap(RenderType)} with the legacy alpha test.
     *
     * @param alphaRef the alpha test's reference (GL_GREATER), negative when the test is off
     */
    public static RenderType wrap(RenderType base, float alphaRef) {
        LegacyPrograms.Program p = LegacyPrograms.currentUsable();
        if (p == null) return base;
        // Iris draws entities a second time into its shadow map: a mod's program there only costs time and writes into the wrong target
        if (IrisState.compatShadowPass()) return base;
        LegacyPrograms.geometryWith(p);
        Key key = new Key(base, p.id(), alphaRef);
        RenderType known = TYPES.get(key);
        if (known != null) return known;
        return TYPES.computeIfAbsent(key, k -> {
            RenderType wrapper = new RenderType(base + "/legacy_program_" + k.program(), base.format(), base.mode(), base.bufferSize(),
                    base.affectsCrumbling(), base.sortOnUpload(), () -> {
                        base.setupRenderState();
                        LegacyPrograms.Program prog = LegacyPrograms.program(k.program());
                        if (prog != null && prog.usable()) {
                            applyShader(prog, base.format(), k.alphaRef());
                        }
                    }, base::clearRenderState) {};
            IrisState.copyBatchingClass(base, wrapper);
            return wrapper;
        });
    }

    /**
     * Like {@link #wrap} for geometry of a vertex format of its own (a mesh carrying a program's user attributes): the type's state, with
     * the program's shader for {@code format}, drawn as {@code mode}.
     */
    public static RenderType wrapWithFormat(RenderType base, LegacyPrograms.Program p, com.mojang.blaze3d.vertex.VertexFormat format,
            com.mojang.blaze3d.vertex.VertexFormat.Mode mode) {
        return FORMAT_TYPES.computeIfAbsent(new FormatKey(base, p.id(), format, mode), k -> {
            RenderType wrapper = new RenderType(base + "/legacy_program_" + k.program() + "_attrs", format, mode, 1536, false, false, () -> {
                base.setupRenderState();
                LegacyPrograms.Program prog = LegacyPrograms.program(k.program());
                if (prog != null && prog.usable()) applyShader(prog, format, -1.0F);
            }, base::clearRenderState) {};
            return wrapper;
        });
    }

    /**
     * Replaces the shader the wrapped type set up by the program's. Whatever goes wrong here (a shader pack's pipeline replacing core
     * shaders, a driver refusing the program) leaves the wrapped type's own shader in place: the draw stays unshaded, never throws.
     */
    private static void applyShader(LegacyPrograms.Program prog, com.mojang.blaze3d.vertex.VertexFormat format, float alphaRef) {
        try {
            var shader = LegacyPrograms.shaderFor(prog, format);
            if (shader != null) {
                shader.alphaRef(alphaRef);
                RenderSystem.setShader(() -> shader);
            }
        } catch (RuntimeException | LinkageError e) {
            LegacyPrograms.noteDrawFailure(prog, e);
        }
    }

    /** Forgets the types of a program that was relinked or deleted (its shaders are closed). */
    static void forget(int program) {
        FORMAT_TYPES.keySet().removeIf(k -> k.program() == program);
        synchronized (TYPES) {
            TYPES.keySet().removeIf(k -> k.program() == program);
        }
    }
}
