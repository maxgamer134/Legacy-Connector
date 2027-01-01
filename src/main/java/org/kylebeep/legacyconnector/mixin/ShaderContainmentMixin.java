package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.preprocessor.GlslPreprocessor;
import com.mojang.blaze3d.shaders.Program;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.kylebeep.legacyconnector.core.problems.LegacyProblems;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A core shader of a translated 1.20.1 mod whose program cannot be loaded (a stage file missing, GLSL the 1.21.1 core profile rejects) throws out of
 * {@code new ShaderInstance} inside the mod's RegisterShadersEvent handler, which fails the whole shader reload and with it the resource reload (the
 * loading screen never completes). For such shaders the failing stage is replaced by a no-op program (vertex: position only; fragment: discard) so
 * the reload completes and only that effect is missing. A failed vertex stage also replaces the fragment stage (its inputs would not link).
 * Shaders of native mods keep the vanilla behaviour; one of the game's that does not compile with a mod's changes is compiled without them.
 *
 * <p>A mod that caches linked programs calls the wrapped operation later, at the link step. So the wrapper reads the shader's name from the shader itself (a
 * {@code @Local} has ended by then) and remembers there too how the vertex stage went.
 */
@Mixin(ShaderInstance.class)
public abstract class ShaderContainmentMixin {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/ShaderContainment");
    private static final String FALLBACK = "legacyconnector:no_op";
    private static volatile Set<String> legacyNamespaces;

    /** The path alone for the namespace {@code minecraft}; set before the stages are loaded. */
    @Shadow @Final private String name;
    @Unique private boolean legacyconnector$vertexFailed;
    /** The vertex stage is the game's own, without what a mod writes into it. */
    @Unique private boolean legacyconnector$ownVertex;

    @WrapOperation(method = "<init>(Lnet/minecraft/server/packs/resources/ResourceProvider;Lnet/minecraft/resources/ResourceLocation;Lcom/mojang/blaze3d/vertex/VertexFormat;)V", require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ShaderInstance;getOrCreate(Lnet/minecraft/server/packs/resources/ResourceProvider;Lcom/mojang/blaze3d/shaders/Program$Type;Ljava/lang/String;)Lcom/mojang/blaze3d/shaders/Program;"))
    private Program legacyconnector$containProgram(ResourceProvider provider, Program.Type type, String stage, Operation<Program> original) throws java.io.IOException {
        ResourceLocation shader = ResourceLocation.tryParse(name);
        if (shader != null && shader.getNamespace().equals("minecraft") && legacyPresent()) return legacyconnector$gamesOwn(provider, type, stage, original);
        if (shader == null || !legacy(shader.getNamespace())) return original.call(provider, type, stage);
        boolean fragment = type == Program.Type.FRAGMENT;
        boolean forced = fragment && legacyconnector$vertexFailed;
        if (!forced) {
            try {
                return original.call(provider, type, stage);
            } catch (Exception e) {
                if (!fragment) legacyconnector$vertexFailed = true;
                String why = String.valueOf(e.getMessage()).replaceAll("\\s+", " ");
                LOG.warn("Legacy Connector: core shader {} of a translated 1.20.1 mod cannot be loaded ({} stage {}: {}); replaced by a no-op so the resource reload completes",
                        shader, type.getName(), stage, why.length() > 200 ? why.substring(0, 200) : why);
                LegacyProblems.record(LegacyProblems.Kind.SHADER_FALLBACK, shader.getNamespace(), shader + " (" + type.getName() + " " + stage + ")", why);
            }
        }
        try {
            Program existing = type.getPrograms().get(FALLBACK);
            if (existing != null) return existing;
            String src = fragment ? "#version 150\nout vec4 fragColor;\nvoid main() {\n    discard;\n}\n"
                    : "#version 150\nin vec3 Position;\nuniform mat4 ModelViewMat;\nuniform mat4 ProjMat;\nvoid main() {\n    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);\n}\n";
            return Program.compileShader(type, FALLBACK, new ByteArrayInputStream(src.getBytes(StandardCharsets.UTF_8)), "legacyconnector", new GlslPreprocessor() {
                @Override
                public String applyImport(boolean relative, String path) {
                    return null;
                }
            });
        } catch (java.io.IOException io) {
            throw new IllegalStateException(io);
        }
    }

    /**
     * One of the game's shaders. A translated mod may put its own lines into the source on the way to the driver, written for 1.20.1's text of the file;
     * when the result does not compile, the shader is compiled from its file as it is: the mod's effect on it is missing, and the game goes on.
     */
    private Program legacyconnector$gamesOwn(ResourceProvider provider, Program.Type type, String name, Operation<Program> original)
            throws java.io.IOException {
        boolean fragment = type == Program.Type.FRAGMENT;
        boolean forced = fragment && legacyconnector$ownVertex;
        Exception failure = null;
        // (a fragment stage with the mod's lines reads what the mod's lines in the vertex stage wrote)
        if (!forced || type.getPrograms().get(name) != null) {
            try {
                Program made = original.call(provider, type, name);
                // (kept from another shader of the same file, it may be the game's own already)
                if (!fragment) legacyconnector$ownVertex = made instanceof org.kylebeep.legacyconnector.client.GameShaderSource.Own;
                return made;
            } catch (Exception e) {
                failure = e;
            }
        }
        try {
            Program own = org.kylebeep.legacyconnector.client.GameShaderSource.compile(provider, type, name);
            if (!fragment) legacyconnector$ownVertex = true;
            if (failure != null) LOG.warn("Legacy Connector: the {} stage of the game's shader {} does not compile with what a mod changed in it ({}); the game's own is used, "
                    + "without the mod's effect", type.getName(), name, String.valueOf(failure.getMessage()).replaceAll("\\s+", " "));
            return own;
        } catch (java.io.IOException io) {
            // the file itself does not compile (a resource pack's): the game says so, as without us
            if (failure instanceof RuntimeException r) throw r;
            throw failure instanceof java.io.IOException f ? f : io;
        }
    }

    private static boolean legacyPresent() {
        legacy("");
        return !legacyNamespaces.isEmpty();
    }

    private static boolean legacy(String namespace) {
        Set<String> ids = legacyNamespaces;
        if (ids == null) {
            ids = org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.contentModIds().stream().map(s -> s.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
            legacyNamespaces = ids;
        }
        return !namespace.equals("minecraft") && ids.contains(namespace.toLowerCase(Locale.ROOT));
    }
}
