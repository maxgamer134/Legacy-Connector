package org.kylebeep.legacyconnector.loader.transform;

import java.util.Set;
import java.util.regex.Pattern;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Forward stage A1 (1.16.5): the calls that make, fill, copy, read or set up a texture go through {@code OldGlTextures}, which has LWJGL's signatures. 1.16.5 ran on
 * GL 2.1's pipeline: an image could be luminance or alpha alone, {@code GL_GENERATE_MIPMAP} made the smaller ones, {@code GL_CLAMP} was a wrap mode and a depth
 * read (D,D,D,1). The core profile refuses or changes each. Deletions go the same way, as the driver gives a name out again. Hints, the polygon mode and the
 * choice of a buffer go through {@code OldGlState}. A function of GL 1.1 is found in every later class of LWJGL, so the class a mod names says nothing.
 */
final class OldTextures1165Pass {
    static final String HELPER = "org/kylebeep/legacyconnector/core/glsl/OldGlTextures", STATE_HELPER = "org/kylebeep/legacyconnector/core/glsl/OldGlState";
    private static final Set<String> SETTINGS = Set.of("glHint(II)V", "glPolygonMode(II)V", "glReadBuffer(I)V", "glDrawBuffer(I)V");
    private static final Pattern OWNER = Pattern.compile("org/lwjgl/opengl/GL[1-4][0-6]C?");
    private static final Pattern NAME = Pattern.compile("gl((Copy)?Tex(Sub)?Image[123]D|GetTexImage|TexParameter(i|f|iv|fv)|DeleteTextures)|nglDeleteTextures");
    private static final String STATE = "com/mojang/blaze3d/platform/GlStateManager", SYSTEM = "com/mojang/blaze3d/systems/RenderSystem";

    private OldTextures1165Pass() {}

    /** The helper's name for the call, or null for another call. */
    static String helper(MethodInsnNode call) {
        if (call.getOpcode() != Opcodes.INVOKESTATIC) return null;
        if (OWNER.matcher(call.owner).matches()) return NAME.matcher(call.name).matches() ? call.name : null;
        if (!call.owner.equals(STATE) && !call.owner.equals(SYSTEM)) return null;
        return switch (call.name + call.desc) {
            case "_texParameter(III)V", "texParameter(III)V" -> "glTexParameteri";
            case "_texParameter(IIF)V" -> "glTexParameterf";
            case "_texImage2D(IIIIIIIILjava/nio/IntBuffer;)V" -> "glTexImage2D";
            case "_texSubImage2D(IIIIIIIIJ)V" -> "glTexSubImage2D";
            case "_copyTexSubImage2D(IIIIIIII)V" -> "glCopyTexSubImage2D";
            case "_getTexImage(IIIIJ)V" -> "glGetTexImage";
            default -> null;
        };
    }

    static int apply(ClassNode node) {
        int n = 0;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode in : m.instructions) {
                if (!(in instanceof MethodInsnNode call)) continue;
                if (call.getOpcode() == Opcodes.INVOKESTATIC && OWNER.matcher(call.owner).matches() && SETTINGS.contains(call.name + call.desc)) {
                    call.owner = STATE_HELPER;
                    n++;
                    continue;
                }
                String name = helper(call);
                if (name == null) continue;
                call.owner = HELPER;
                call.name = name;
                call.itf = false;
                n++;
            }
        }
        return n;
    }
}
