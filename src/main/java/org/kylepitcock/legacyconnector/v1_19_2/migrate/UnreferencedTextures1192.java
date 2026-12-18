package org.kylepitcock.legacyconnector.v1_19_2.migrate;

import java.util.Set;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;

/**
 * {@code ModelBakery.UNREFERENCED_TEXTURES} of 1.19.2: textures no model names (chest and sign renderers' materials) that mods added so they would be
 * stitched into their atlas. 1.19.3 replaced it with atlas definitions; the materials collected here are added to the matching atlas the way the layer
 * stitches the 1.18.2/1.19.2 stitch-event sprites ({@code Client1182.stitchPre}, as {@code single} sources of the generated pack).
 */
public final class UnreferencedTextures1192 {
    private UnreferencedTextures1192() {}

    private static final Set<Material> MATERIALS = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static volatile boolean hooked;

    /** The set mods add to (read of {@code ModelBakery.UNREFERENCED_TEXTURES}). */
    public static Set<Material> unreferencedTextures() {
        if (!hooked) {
            synchronized (UnreferencedTextures1192.class) {
                if (!hooked) {
                    org.kylepitcock.legacyconnector.v1_18_2.client.Client1182.registerPreStitch(UnreferencedTextures1192::stitch);
                    hooked = true;
                }
            }
        }
        return MATERIALS;
    }

    static void stitch(TextureAtlas atlas, java.util.function.Consumer<ResourceLocation> add) {
        ResourceLocation location = atlas.location();
        for (Material m : MATERIALS) if (location.equals(m.atlasLocation())) add.accept(m.texture());
    }

    /** Tests: the set without the stitch hook (which loads the client bootstrap). */
    static Set<Material> materials() {
        return MATERIALS;
    }

    /** Tests: the materials recorded for {@code atlas}. */
    static java.util.List<ResourceLocation> texturesFor(ResourceLocation atlas) {
        java.util.List<ResourceLocation> out = new java.util.ArrayList<>();
        for (Material m : MATERIALS) if (atlas.equals(m.atlasLocation())) out.add(m.texture());
        return out;
    }
}
