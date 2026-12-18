package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import com.mojang.blaze3d.platform.GlStateManager;
import java.util.List;
import org.kylepitcock.legacyconnector.core.glsl.LegacyShaderSources;
import org.lwjgl.opengl.ARBFragmentShader;
import org.lwjgl.opengl.ARBShaderObjects;
import org.lwjgl.opengl.ARBVertexShader;
import org.lwjgl.opengl.GL20;

/**
 * Legacy GLSL (1.10 / 1.20 / 1.30 compatibility profile) translation for 1.16.5-1.20.1 mods that compile shaders directly via LWJGL3
 * {@link GL20#glShaderSource}, {@link org.lwjgl.opengl.GL20C#glShaderSource}, {@link ARBShaderObjects#glShaderSourceARB}, or
 * {@link GlStateManager#_glShaderSource}. Modern core-profile shaders ({@code #version 150}+ without legacy built-ins) are passed through
 * unchanged; legacy shaders (such as {@code #version 120} with {@code attribute}/{@code varying}) are translated to GLSL 1.50 via
 * {@link LegacyShaderSources} so OpenGL Core Profile drivers (macOS, etc.) can compile them.
 */
public final class ShaderCompat1201 {
    private ShaderCompat1201() {}

    public static void glShaderSource(int shader, CharSequence string) {
        if (string == null) {
            GL20.glShaderSource(shader, (CharSequence) null);
            return;
        }
        String src = string.toString();
        if (!LegacyShaderSources.isLegacy(src)) {
            GL20.glShaderSource(shader, string);
            return;
        }
        GL20.glShaderSource(shader, translate(shader, src, false));
    }

    public static void glShaderSource(int shader, CharSequence... strings) {
        if (strings == null || strings.length == 0) {
            GL20.glShaderSource(shader, strings);
            return;
        }
        String joined = join(strings);
        if (!LegacyShaderSources.isLegacy(joined)) {
            GL20.glShaderSource(shader, strings);
            return;
        }
        GL20.glShaderSource(shader, translate(shader, joined, false));
    }

    public static void glShaderSourceARB(int shaderObj, CharSequence string) {
        if (string == null) {
            ARBShaderObjects.glShaderSourceARB(shaderObj, (CharSequence) null);
            return;
        }
        String src = string.toString();
        if (!LegacyShaderSources.isLegacy(src)) {
            ARBShaderObjects.glShaderSourceARB(shaderObj, string);
            return;
        }
        ARBShaderObjects.glShaderSourceARB(shaderObj, translate(shaderObj, src, true));
    }

    public static void glShaderSourceARB(int shaderObj, CharSequence... strings) {
        if (strings == null || strings.length == 0) {
            ARBShaderObjects.glShaderSourceARB(shaderObj, strings);
            return;
        }
        String joined = join(strings);
        if (!LegacyShaderSources.isLegacy(joined)) {
            ARBShaderObjects.glShaderSourceARB(shaderObj, strings);
            return;
        }
        ARBShaderObjects.glShaderSourceARB(shaderObj, translate(shaderObj, joined, true));
    }

    public static void glShaderSourceList(int shader, List<String> sources) {
        if (sources == null || sources.isEmpty()) {
            GlStateManager.glShaderSource(shader, sources);
            return;
        }
        String joined = String.join("", sources);
        if (!LegacyShaderSources.isLegacy(joined)) {
            GlStateManager.glShaderSource(shader, sources);
            return;
        }
        GlStateManager.glShaderSource(shader, List.of(translate(shader, joined, false)));
    }

    private static String join(CharSequence[] strings) {
        if (strings.length == 1) return strings[0] == null ? "" : strings[0].toString();
        StringBuilder sb = new StringBuilder();
        for (CharSequence cs : strings) {
            if (cs != null) sb.append(cs);
        }
        return sb.toString();
    }

    private static String translate(int shader, String source, boolean arb) {
        int type;
        try {
            type = arb
                    ? ARBShaderObjects.glGetObjectParameteriARB(shader, ARBShaderObjects.GL_OBJECT_SUBTYPE_ARB)
                    : GL20.glGetShaderi(shader, GL20.GL_SHADER_TYPE);
        } catch (Throwable t) {
            return source;
        }
        if (type != GL20.GL_VERTEX_SHADER && type != GL20.GL_FRAGMENT_SHADER
                && type != ARBVertexShader.GL_VERTEX_SHADER_ARB && type != ARBFragmentShader.GL_FRAGMENT_SHADER_ARB) {
            return source;
        }
        boolean vertex = type == GL20.GL_VERTEX_SHADER || type == ARBVertexShader.GL_VERTEX_SHADER_ARB;
        return LegacyShaderSources.translate(vertex, "glShaderSource#" + shader, source);
    }
}
