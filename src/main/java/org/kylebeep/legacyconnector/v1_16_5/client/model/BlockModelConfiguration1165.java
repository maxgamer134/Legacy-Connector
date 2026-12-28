package org.kylebeep.legacyconnector.v1_16_5.client.model;

import javax.annotation.Nullable;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.neoforged.neoforge.client.model.SimpleModelState;
import net.neoforged.neoforge.client.model.geometry.BlockGeometryBakingContext;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;
import org.kylebeep.legacyconnector.v1_18_2.client.model.Geometry1182;
import org.kylebeep.legacyconnector.v1_18_2.client.model.IModelConfiguration1182;
import org.kylebeep.legacyconnector.v1_18_2.client.model.IModelGeometry1182;
import org.kylebeep.legacyconnector.v1_18_2.client.model.IModelGeometryPart1182;

/**
 * Forge 36's {@code BlockModelConfiguration} (NeoForge: {@link BlockGeometryBakingContext}, a model's {@code customData}): the configuration of a JSON
 * block model, which is also the {@code IModelConfiguration} mods hand to builders and geometries. A view of the model's NeoForge context; reads of
 * {@code BlockModel.customData} give one ({@code forward/1.16.5/mc-calls.tsv}). The custom geometry is the legacy geometry the context wraps
 * ({@link Geometry1182}); a geometry of NeoForge's own loaders has no Forge 36 form (null).
 */
public class BlockModelConfiguration1165 implements IModelConfiguration1182 {
    public final BlockModel owner;
    private final BlockGeometryBakingContext context;

    public BlockModelConfiguration1165(BlockModel owner) {
        this.owner = owner;
        this.context = owner.customData;
    }

    /** {@code BlockModel.customData}. */
    public static BlockModelConfiguration1165 of(BlockModel model) {
        return model == null ? null : new BlockModelConfiguration1165(model);
    }

    public BlockGeometryBakingContext context() {
        return context;
    }

    public boolean hasCustomGeometry() {
        return getCustomGeometry() != null;
    }

    @Nullable
    public IModelGeometry1182<?> getCustomGeometry() {
        IUnbakedGeometry<?> geometry = context.getCustomGeometry();
        return geometry instanceof Geometry1182 legacy ? legacy.legacy() : null;
    }

    public void setCustomGeometry(IModelGeometry1182<?> geometry) {
        context.setCustomGeometry(geometry == null ? null : Geometry1182.of(geometry));
    }

    /** Forge 36's {@code getTextureDependencies}: the textures of the custom geometry (none without one: the model's own elements are vanilla's). */
    public java.util.Collection<SpriteId> getTextureDependencies(java.util.function.Function<net.minecraft.resources.Identifier, UnbakedModel> modelGetter,
            java.util.Set<com.mojang.datafixers.util.Pair<String, String>> missingTextureErrors) {
        IModelGeometry1182<?> geometry = getCustomGeometry();
        return geometry == null ? java.util.Collections.emptySet() : geometry.getTextures(this, modelGetter, missingTextureErrors);
    }

    /** Forge 36's {@code copyFrom}: the other model's custom data (geometry, part visibility, transform, ...). */
    public void copyFrom(BlockModelConfiguration1165 other) {
        if (other != null) context.copyFrom(other.context);
    }

    @Override
    public UnbakedModel getOwnerModel() {
        return owner;
    }

    @Override
    public String getModelName() {
        return context.getModelName();
    }

    @Override
    public boolean isTexturePresent(String name) {
        return context.hasMaterial(name);
    }

    @Override
    public SpriteId resolveTexture(String name) {
        return context.getMaterial(name);
    }

    @Override
    public boolean isShadedInGui() {
        return context.isGui3d();
    }

    @Override
    public boolean isSideLit() {
        return context.useBlockLight();
    }

    @Override
    public boolean useSmoothLighting() {
        return context.useAmbientOcclusion();
    }

    @Override
    public ItemTransforms getCameraTransforms() {
        return context.getTransforms();
    }

    @Override
    public ModelState getCombinedTransform() {
        // with the parts of a Forge 36-40 per display context "transform" (PerspectiveTransforms1165)
        return org.kylebeep.legacyconnector.v1_16_5.client.model.PerspectiveTransforms1165.combined(context);
    }

    @Override
    public boolean getPartVisibility(IModelGeometryPart1182 part, boolean fallback) {
        return context.isComponentVisible(part.name(), fallback);
    }
}
