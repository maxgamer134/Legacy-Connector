package org.kylebeep.legacyconnector.v1_16_5.migrate;

import com.mojang.blaze3d.opengl.GlStateManager;

/**
 * 1.16's {@code GlStateManager.FogState}, the fog the fixed-function pipeline drew with: read by mods that draw with their own shaders and match the
 * game's fog. 1.17's fog is the shader fog of {@code RenderSystem}; {@link GlFixed1165#fog()} fills one of these from it whenever the mod reads
 * {@code GlStateManager.FOG}.
 */
public class FogState1165 {
    /** GL_FOG: enabled when the game draws fog (1.17 marks "no fog" with a start beyond every distance). */
    public final GlStateManager.BooleanState enable = new GlStateManager.BooleanState(2912);
    /** GL_LINEAR (1.17's fog is linear). */
    public int mode = 9729;
    public float density = 1.0F;
    public float start;
    public float end = 1.0F;
}
