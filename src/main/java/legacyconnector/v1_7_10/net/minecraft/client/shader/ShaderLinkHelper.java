package legacyconnector.v1_7_10.net.minecraft.client.shader;

import legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper;
import legacyconnector.v1_7_10.net.minecraft.client.util.JsonException;

/**
 * Makes, links and deletes shader programs. There is none until something asks for one: the old renderer and mods that load a {@link ShaderGroup} look
 * whether it is there and make it first. A {@link ShaderManager} links its program when it is made, so {@link #linkProgram} has nothing left to do.
 */
public class ShaderLinkHelper {
    private static ShaderLinkHelper staticShaderLinkHelper;

    private ShaderLinkHelper() {
    }

    public static void setNewStaticShaderLinkHelper() {
        staticShaderLinkHelper = new ShaderLinkHelper();
    }

    public static ShaderLinkHelper getStaticShaderLinkHelper() {
        return staticShaderLinkHelper;
    }

    public void deleteShader(ShaderManager manager) {
        manager.deleteShader();
    }

    public int createProgram() throws JsonException {
        int program = OpenGlHelper.glCreateProgram();
        if (program <= 0) throw new JsonException("Could not create shader program (returned program ID " + program + ")");
        return program;
    }

    public void linkProgram(ShaderManager manager) {
    }
}
