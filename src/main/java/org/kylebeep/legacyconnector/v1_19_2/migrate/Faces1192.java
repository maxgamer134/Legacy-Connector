package org.kylebeep.legacyconnector.v1_19_2.migrate;

import com.mojang.datafixers.util.Pair;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.model.ExtraFaceData;
import net.neoforged.neoforge.client.model.geometry.BlockGeometryBakingContext;
import org.apache.commons.lang3.mutable.MutableObject;

/**
 * Forge 1.19.2's model faces, which carried their own glow ({@code emissivity}) and ambient occlusion, and its model context's texture list. NeoForge
 * keeps the first two in the face's {@code ExtraFaceData} and resolves textures while it bakes.
 */
public final class Faces1192 {
    private Faces1192() {}

    /** {@code new BlockElementFace(cull, tint, texture, uv, emissivity, ambientOcclusion)}; the defaults leave the element's data in charge. */
    public static BlockElementFace create(Direction cull, int tint, String texture, BlockFaceUV uv, int emissivity, boolean ambientOcclusion) {
        if (emissivity == 0 && ambientOcclusion) return new BlockElementFace(cull, tint, texture, uv);
        return new BlockElementFace(cull, tint, texture, uv, new ExtraFaceData(-1, emissivity, emissivity, ambientOcclusion), new MutableObject<>());
    }

    public static int emissivity(BlockElementFace face) {
        return face.faceData().blockLight();
    }

    public static boolean hasAmbientOcclusion(BlockElementFace face) {
        return face.faceData().ambientOcclusion();
    }

    /** {@code BlockGeometryBakingContext.getTextureDependencies(models, missing)}: the textures the model and its parents name. */
    public static Collection<Material> textureDependencies(BlockGeometryBakingContext context, Function<ResourceLocation, UnbakedModel> models,
            Set<Pair<String, String>> missing) {
        Set<Material> materials = new LinkedHashSet<>();
        Set<BlockModel> seen = new HashSet<>();
        for (BlockModel model = context.owner; model != null && seen.add(model); ) {
            for (var texture : model.textureMap.values()) texture.ifLeft(materials::add);
            BlockModel parent = model.parent;
            if (parent == null && model.getParentLocation() != null && models.apply(model.getParentLocation()) instanceof BlockModel found) parent = found;
            model = parent;
        }
        return materials;
    }
}
