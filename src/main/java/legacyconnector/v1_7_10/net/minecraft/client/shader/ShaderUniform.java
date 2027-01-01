package legacyconnector.v1_7_10.net.minecraft.client.shader;

import com.mojang.blaze3d.shaders.AbstractUniform;

/** 1.7.10 shader uniform: sets the matching uniform of the modern shader program (a missing uniform takes the values and ignores them). */
public class ShaderUniform {
    private final String shaderName;
    private final int uniformType;
    private final int uniformCount;
    private final ShaderManager shaderManager;
    private final AbstractUniform mcc$modern;

    public ShaderUniform(String name, int type, int count, ShaderManager manager) {
        this(name, type, count, manager, null);
    }

    ShaderUniform(String name, int type, int count, ShaderManager manager, AbstractUniform modern) {
        this.shaderName = name;
        this.uniformType = type;
        this.uniformCount = count;
        this.shaderManager = manager;
        this.mcc$modern = modern;
    }

    public String getShaderName() {
        return shaderName;
    }

    public void set(float p_148090_1_) {
        if (mcc$modern != null) mcc$modern.set(p_148090_1_);
    }

    public void set(float p_148087_1_, float p_148087_2_) {
        if (mcc$modern != null) mcc$modern.set(p_148087_1_, p_148087_2_);
    }

    public void set(float p_148095_1_, float p_148095_2_, float p_148095_3_) {
        if (mcc$modern != null) mcc$modern.set(p_148095_1_, p_148095_2_, p_148095_3_);
    }

    public void set(float p_148081_1_, float p_148081_2_, float p_148081_3_, float p_148081_4_) {
        if (mcc$modern != null) mcc$modern.set(p_148081_1_, p_148081_2_, p_148081_3_, p_148081_4_);
    }

    public void func_148092_b(float p_148092_1_, float p_148092_2_, float p_148092_3_, float p_148092_4_) {
        if (mcc$modern != null) mcc$modern.setSafe(p_148092_1_, p_148092_2_, p_148092_3_, p_148092_4_);
    }

    /** Takes as many of the four as the uniform has: the old one looked at its type, the modern set writes all four. */
    public void set(int p_148083_1_, int p_148083_2_, int p_148083_3_, int p_148083_4_) {
        if (mcc$modern != null) mcc$modern.setSafe(p_148083_1_, p_148083_2_, p_148083_3_, p_148083_4_);
    }

    public void set(float[] p_148097_1_) {
        if (mcc$modern != null && p_148097_1_ != null) mcc$modern.set(p_148097_1_);
    }

    public void set(float m00, float m01, float m02, float m03, float m10, float m11, float m12, float m13,
            float m20, float m21, float m22, float m23, float m30, float m31, float m32, float m33) {
        if (mcc$modern != null) mcc$modern.setMat4x4(m00, m01, m02, m03, m10, m11, m12, m13, m20, m21, m22, m23, m30, m31, m32, m33);
    }

    /** The matrix row by row, in the order the sixteen numbers go into {@code set}. */
    public void set(javax.vecmath.Matrix4f m) {
        set(m.m00, m.m01, m.m02, m.m03, m.m10, m.m11, m.m12, m.m13, m.m20, m.m21, m.m22, m.m23, m.m30, m.m31, m.m32, m.m33);
    }
}
