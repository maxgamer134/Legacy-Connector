package org.kylebeep.legacyconnector.v1_18_2.client.model;

import com.mojang.datafixers.util.Pair;
import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.model.data.ModelData;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import org.kylebeep.legacyconnector.v1_19_2.client.model.Bakery1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.ClientMisc1192;

/**
 * Forge 36-40's {@code DynamicBucketModel} (Forge 41: {@code DynamicFluidContainerModel}, without the {@code tint} flag), a geometry mods build
 * themselves and bake inside their own model (a bucket model with an override of its own). It bakes NeoForge's {@code DynamicFluidContainerModel}
 * with the same flags and textures. Forge 40 baked the fluid's colour into the fluid layer's vertices when {@code tint} was set; NeoForge leaves that
 * layer on tint index 1 for an item colour handler the mod never registered, so with {@code tint} the colour is baked in here the same way.
 */
public final class DynamicBucketModel1182 implements IModelGeometry1182<DynamicBucketModel1182> {
    /** NeoForge's tint index of the fluid layer of a {@code DynamicFluidContainerModel}. */
    private static final int FLUID_TINT_INDEX = 1;

    private final Fluid fluid;
    private final boolean flipGas;
    private final boolean tint;
    private final boolean coverIsMask;
    private final boolean applyFluidLuminosity;

    public DynamicBucketModel1182(Fluid fluid, boolean flipGas, boolean tint, boolean coverIsMask) {
        this(fluid, flipGas, tint, coverIsMask, true);
    }

    public DynamicBucketModel1182(Fluid fluid, boolean flipGas, boolean tint, boolean coverIsMask, boolean applyFluidLuminosity) {
        this.fluid = fluid;
        this.flipGas = flipGas;
        this.tint = tint;
        this.coverIsMask = coverIsMask;
        this.applyFluidLuminosity = applyFluidLuminosity;
    }

    public DynamicBucketModel1182 withFluid(Fluid newFluid) {
        return new DynamicBucketModel1182(newFluid, flipGas, tint, coverIsMask, applyFluidLuminosity);
    }

    @Override
    public BakedModel bake(IModelConfiguration1182 owner, ModelBakery bakery, Function<SpriteId, TextureAtlasSprite> spriteGetter, ModelState modelTransform,
            ItemOverrides overrides, Identifier modelLocation) {
        IGeometryBakingContext context = owner instanceof Geometry1182.Configuration c ? c.context() : new Context(owner);
        BakedModel baked = ClientMisc1192.newDynamicFluidContainerModel(fluid, flipGas, coverIsMask, applyFluidLuminosity)
                .bake(context, baker(bakery), spriteGetter, modelTransform, overrides);
        return tint ? new Tinted(baked, fluid) : baked;
    }

    /**
     * The baker of the bake in progress, else one over the game's model bakery: a mod's bucket model bakes this geometry again for each fluid it shows,
     * while an item is drawn (Forge 36-40 let a geometry bake at any time), and the atlases are stitched by then.
     */
    private static legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelBaker baker(ModelBakery bakery) {
        legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelBaker current = Bakery1192.current();
        if (current != null) return current;
        if (bakery == null) {
            var mc = net.minecraft.client.Minecraft.getInstance();
            bakery = mc == null || mc.getModelManager() == null ? null : mc.getModelManager().getModelBakery();
        }
        return Bakery1192.baker(bakery);
    }

    @Override
    public Collection<SpriteId> getTextures(IModelConfiguration1182 owner, Function<Identifier, UnbakedModel> modelGetter,
            Set<Pair<String, String>> missingTextureErrors) {
        Set<SpriteId> textures = new HashSet<>();
        for (String name : new String[] {"particle", "base", "fluid", "cover"}) {
            if (owner.isTexturePresent(name)) textures.add(owner.resolveTexture(name));
        }
        return textures;
    }

    /** NeoForge's baking context over a mod's own Forge 1.18.2 model configuration. */
    private record Context(IModelConfiguration1182 owner) implements IGeometryBakingContext {
        @Override
        public String getModelName() {
            return owner.getModelName();
        }

        @Override
        public boolean hasMaterial(String name) {
            return owner.isTexturePresent(name);
        }

        @Override
        public SpriteId getMaterial(String name) {
            return owner.resolveTexture(name);
        }

        @Override
        public boolean isGui3d() {
            return owner.isShadedInGui();
        }

        @Override
        public boolean useBlockLight() {
            return owner.isSideLit();
        }

        @Override
        public boolean useAmbientOcclusion() {
            return owner.useSmoothLighting();
        }

        @Override
        public ItemTransforms getTransforms() {
            return owner.getCameraTransforms();
        }

        @Override
        public Transformation getRootTransform() {
            ModelState state = owner.getCombinedTransform();
            return state == null ? Transformation.identity() : state.getRotation();
        }

        @Override
        public Identifier getRenderTypeHint() {
            return null;
        }

        @Override
        public boolean isComponentVisible(String component, boolean fallback) {
            return fallback;
        }
    }

    /** The baked bucket with the fluid's colour in the fluid layer's vertices (Forge 40's {@code tint}). */
    static final class Tinted extends BakedModelWrapper<BakedModel> {
        private final Fluid fluid;
        @SuppressWarnings("unchecked")
        private final List<BakedQuad>[] cache = new List[Direction.values().length + 1];
        private final List<BakedQuad>[] cacheSource = cache.clone();

        Tinted(BakedModel original, Fluid fluid) {
            super(original);
            this.fluid = fluid;
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource rand) {
            return tinted(side, super.getQuads(state, side, rand));
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource rand, ModelData data, RenderType renderType) {
            return tinted(side, super.getQuads(state, side, rand, data, renderType));
        }

        @Override
        public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
            return List.of(this);
        }

        @Override
        public ItemOverrides getOverrides() {
            ItemOverrides base = super.getOverrides();
            if (base == null || base == ItemOverrides.EMPTY) return base;
            return new ItemOverrides() {
                @Override
                public BakedModel resolve(BakedModel model, ItemStack stack, ClientLevel level, LivingEntity entity, int seed) {
                    BakedModel resolved = base.resolve(originalModel, stack, level, entity, seed);
                    if (resolved == null || resolved == originalModel) return Tinted.this;
                    Fluid contained = FluidUtil.getFluidContained(stack).map(FluidStack::getFluid).orElse(fluid);
                    return new Tinted(resolved, contained);
                }
            };
        }

        private List<BakedQuad> tinted(Direction side, List<BakedQuad> quads) {
            if (quads.isEmpty() || fluid == null || fluid == Fluids.EMPTY) return quads;
            int slot = side == null ? cache.length - 1 : side.ordinal();
            synchronized (cache) {
                if (cacheSource[slot] == quads) return cache[slot];
            }
            int abgr = abgr(IClientFluidTypeExtensions.of(fluid).getTintColor());
            List<BakedQuad> out = new ArrayList<>(quads.size());
            for (BakedQuad quad : quads) out.add(quad.materialInfo().tintIndex() == FLUID_TINT_INDEX ? recolour(quad, abgr) : quad);
            List<BakedQuad> result = List.copyOf(out);
            synchronized (cache) {
                cacheSource[slot] = quads;
                cache[slot] = result;
            }
            return result;
        }

        /** The quad with every vertex colour set (BLOCK format: 8 ints per vertex, the colour at 3, bytes R G B A) and no tint index. */
        private static BakedQuad recolour(BakedQuad quad, int abgr) {
            int[] vertices = quad.getVertices().clone();
            int stride = vertices.length / 4;
            for (int v = 0; v < 4; v++) vertices[v * stride + 3] = abgr;
            return new BakedQuad(vertices, -1, quad.direction(), quad.materialInfo().sprite(), quad.materialInfo().shade(), quad.materialInfo().ambientOcclusion());
        }

        private static int abgr(int argb) {
            return (argb & 0xFF00FF00) | ((argb >> 16) & 0xFF) | ((argb & 0xFF) << 16);
        }
    }
}
