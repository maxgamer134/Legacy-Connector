package org.kylepitcock.legacyconnector.v1_16_5.client;

/**
 * 1.16's {@code GlStateManager.FogMode} (removed in 1.17, when fog became shader state): the GL fog equation a mod picked with
 * {@code RenderSystem.fogMode(mode)}. The loader renames the class to this one; {@link GlState1165#fogMode(FogMode1165)} takes it.
 */
public enum FogMode1165 {
    LINEAR(9729),
    EXP(2048),
    EXP2(2049);

    /** The GL constant ({@code GL_LINEAR}, {@code GL_EXP}, {@code GL_EXP2}), as 1.16's public field. */
    public final int value;

    FogMode1165(int value) {
        this.value = value;
    }
}
