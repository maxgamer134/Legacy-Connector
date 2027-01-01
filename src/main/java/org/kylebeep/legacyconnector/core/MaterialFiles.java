package org.kylebeep.legacyconnector.core;

/** The texture file a material's texture id stands for, for a material whose atlas does not exist ({@code MaterialUnknownAtlasMixin}). */
public final class MaterialFiles {
    private MaterialFiles() {}

    /** {@code models/windmill/wood_rotor} is the file {@code textures/models/windmill/wood_rotor.png}; a path naming a file already stays. */
    public static String file(String path) {
        if (path.startsWith("textures/") && path.endsWith(".png")) return path;
        return "textures/" + path + ".png";
    }
}
