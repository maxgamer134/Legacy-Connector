package org.kylebeep.legacyconnector.v1_18_2.client.model;

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.sprite.SpriteId;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.Identifier;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeGroup;
import net.neoforged.neoforge.client.model.IModelBuilder;
import net.neoforged.neoforge.client.model.SimpleModelState;
import net.neoforged.neoforge.client.model.geometry.BlockGeometryBakingContext;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A Forge 1.18.2 {@link IModelGeometry1182} as a NeoForge {@link IUnbakedGeometry}. It is baked with the bakery its baker belongs to ({@code Bakery1192.bakeryOf}); its bakery
 * calls reach the baker of the bake in progress ({@code v1_19_2.client.model.Bakery1192}, forward stage C rows).
 */
public final class Geometry1182 implements IUnbakedGeometry<Geometry1182> {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.18.2");
    private static final Set<String> LOGGED_FAILURES = ConcurrentHashMap.newKeySet();
    static final Geometry1182 EMPTY = new Geometry1182(null);

    private final IModelGeometry1182<?> legacy;

    Geometry1182(IModelGeometry1182<?> legacy) {
        this.legacy = legacy;
    }

    /** A legacy geometry as NeoForge's (a mod setting a model's custom geometry in code: Forge 36's {@code BlockModelConfiguration.setCustomGeometry}). */
    public static Geometry1182 of(IModelGeometry1182<?> legacy) {
        return legacy != null ? new Geometry1182(legacy) : EMPTY;
    }

    public IModelGeometry1182<?> legacy() {
        return legacy;
    }

    @Override
    public BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<SpriteId, TextureAtlasSprite> spriteGetter, ModelState modelState,
            ItemOverrides overrides) {
        if (legacy == null) return fallbackModel(context, spriteGetter, overrides);
        try {
            BakedModel baked = org.kylebeep.legacyconnector.v1_19_2.client.model.Bakery1192.with(baker,
                    () -> legacy.bake(new Configuration(context), org.kylebeep.legacyconnector.v1_19_2.client.model.Bakery1192.bakeryOf(baker), spriteGetter,
                            modelState, overrides, location(context)));
            return baked != null ? baked : fallbackModel(context, spriteGetter, overrides);
        } catch (Throwable t) {
            if (LOGGED_FAILURES.add(legacy.getClass().getName() + ":bake:" + t.getClass().getName())) {
                LOG.error("Legacy model geometry {} failed while baking {}; using empty fallback so resource reload can finish",
                        legacy.getClass().getName(), context.getModelName(), t);
            }
            return fallbackModel(context, spriteGetter, overrides);
        }
    }

    @Override
    public void resolveParents(Function<Identifier, UnbakedModel> modelGetter, IGeometryBakingContext context) {
        if (legacy == null) return;
        try {
            // Forge 1.18.2 resolved a geometry's parent models while collecting its textures (atlases list their textures themselves since 1.19.3)
            legacy.getTextures(new Configuration(context), modelGetter, new HashSet<>());
        } catch (Throwable t) {
            if (LOGGED_FAILURES.add(legacy.getClass().getName() + ":resolveParents:" + t.getClass().getName())) {
                LOG.error("Legacy model geometry {} failed while resolving parents for {}", legacy.getClass().getName(), context.getModelName(), t);
            }
        }
    }

    @Override
    public Set<String> getConfigurableComponentNames() {
        if (legacy == null) return Collections.emptySet();
        try {
            Set<String> names = new LinkedHashSet<>();
            for (IModelGeometryPart1182 part : legacy.getParts()) names.add(part.name());
            return names;
        } catch (Throwable t) {
            if (LOGGED_FAILURES.add(legacy.getClass().getName() + ":parts:" + t.getClass().getName())) {
                LOG.error("Legacy model geometry {} failed while listing parts", legacy.getClass().getName(), t);
            }
            return Collections.emptySet();
        }
    }

    private static BakedModel fallbackModel(IGeometryBakingContext context, Function<SpriteId, TextureAtlasSprite> spriteGetter,
            ItemOverrides overrides) {
        TextureAtlasSprite particle = spriteGetter.apply(context.getMaterial("particle"));
        return IModelBuilder.of(context.useAmbientOcclusion(), context.useBlockLight(), context.isGui3d(),
                context.getTransforms(), overrides, particle, RenderTypeGroup.EMPTY).build();
    }

    private static Identifier location(IGeometryBakingContext context) {
        Identifier id = Identifier.tryParse(context.getModelName());
        return id != null ? id : Identifier.fromNamespaceAndPath("legacyconnector", "unnamed_model");
    }

    /** Forge 1.18.2's {@code IModelConfiguration} over NeoForge's baking context. */
    static final class Configuration implements IModelConfiguration1182 {
        private final IGeometryBakingContext context;

        Configuration(IGeometryBakingContext context) {
            this.context = context;
        }

        /** The NeoForge baking context this configuration reads (a stand-in of a Forge geometry bakes its modern counterpart with it). */
        IGeometryBakingContext context() {
            return context;
        }

        @Override
        public UnbakedModel getOwnerModel() {
            return context instanceof BlockGeometryBakingContext block ? block.owner : null;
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
            return org.kylebeep.legacyconnector.v1_16_5.client.model.PerspectiveTransforms1165.combined(context); // with a Forge 36-40 per display context "transform"
        }

        @Override
        public boolean getPartVisibility(IModelGeometryPart1182 part, boolean fallback) {
            return context.isComponentVisible(part.name(), fallback);
        }
    }
}
