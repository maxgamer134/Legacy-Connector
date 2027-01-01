package org.kylebeep.legacyconnector.v1_16_5.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.datafixers.util.Pair;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.entity.TntMinecartRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.common.util.TriState;

/**
 * Block and model rendering with 1.16's arguments (forward stage A1, 1.16.5 -> 1.17.1). Forge 36's {@code ModelBlockRenderer.renderModel(..., modelData)}
 * (and its {@code renderModelSmooth}/{@code renderModelFlat}) is NeoForge's {@code tesselateBlock}/{@code tesselateWithAO}/{@code tesselateWithoutAO} with
 * the model data and a render type: null, which asks the model for the quads of every render type, as Forge 36 drew the block in the layer being built.
 * 1.16's methods answered whether anything was drawn; 1.21.1's answer nothing, so these answer true. The random a 1.16 caller passed is reseeded from the
 * seed by the renderer either way, so a fresh {@code RandomSource} stands in.
 */
public final class BlockRender1165 {
    private BlockRender1165() {}

    // ------------------------------------------------------------------ ModelBlockRenderer

    /** Forge 36 {@code renderModel(level, model, state, pos, pose, consumer, checkSides, random, seed, overlay, modelData)}. */
    public static boolean renderModel(ModelBlockRenderer renderer, BlockAndTintGetter level, BakedModel model, BlockState state, BlockPos pos, PoseStack pose,
            VertexConsumer consumer, boolean checkSides, Random random, long seed, int overlay, ModelData data) {
        renderer.tesselateBlock(level, model, state, pos, pose, consumer, checkSides, RandomSource.create(seed), seed, overlay, data(data), layer());
        return true;
    }

    /** 1.16 {@code tesselateBlock(level, model, state, pos, pose, consumer, checkSides, random, seed, overlay)}. */
    public static boolean tesselateBlock(ModelBlockRenderer renderer, BlockAndTintGetter level, BakedModel model, BlockState state, BlockPos pos, PoseStack pose,
            VertexConsumer consumer, boolean checkSides, Random random, long seed, int overlay) {
        renderer.tesselateBlock(level, model, state, pos, pose, consumer, checkSides, RandomSource.create(seed), seed, overlay, ModelData.EMPTY, layer());
        return true;
    }

    /** Forge 36 {@code renderModelSmooth(..., modelData)}: ambient occlusion. */
    public static boolean renderModelSmooth(ModelBlockRenderer renderer, BlockAndTintGetter level, BakedModel model, BlockState state, BlockPos pos,
            PoseStack pose, VertexConsumer consumer, boolean checkSides, Random random, long seed, int overlay, ModelData data) {
        renderer.tesselateWithAO(level, model, state, pos, pose, consumer, checkSides, RandomSource.create(seed), seed, overlay, data(data), layer());
        return true;
    }

    /** Forge 36 {@code renderModelFlat(..., modelData)}: no ambient occlusion. */
    public static boolean renderModelFlat(ModelBlockRenderer renderer, BlockAndTintGetter level, BakedModel model, BlockState state, BlockPos pos,
            PoseStack pose, VertexConsumer consumer, boolean checkSides, Random random, long seed, int overlay, ModelData data) {
        renderer.tesselateWithoutAO(level, model, state, pos, pose, consumer, checkSides, RandomSource.create(seed), seed, overlay, data(data), layer());
        return true;
    }

    private static ModelData data(ModelData data) {
        return data != null ? data : ModelData.EMPTY;
    }

    /**
     * The layer a 1.16 draw call meant: Forge 36 asked the model for the quads of the chunk layer being meshed ({@code getRenderLayer()}, set by the
     * section compiler, {@link org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165}), all of them outside one (null), as 1.21.1 does for null.
     */
    private static RenderType layer() {
        return org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165.getRenderLayer();
    }

    // ------------------------------------------------------------------ BlockRenderDispatcher

    /** Forge 36 {@code BlockRendererDispatcher.renderModel(state, pos, level, pose, consumer, checkSides, random, modelData)}: the batched block render. */
    public static boolean renderModel(BlockRenderDispatcher dispatcher, BlockState state, BlockPos pos, BlockAndTintGetter level, PoseStack pose,
            VertexConsumer consumer, boolean checkSides, Random random, ModelData data) {
        dispatcher.renderBatched(state, pos, level, pose, consumer, checkSides, RandomSource.create(), data(data), layer());
        return true;
    }

    /** 1.16 {@code renderBatched(state, pos, level, pose, consumer, checkSides, random)}. */
    public static boolean renderBatched(BlockRenderDispatcher dispatcher, BlockState state, BlockPos pos, BlockAndTintGetter level, PoseStack pose,
            VertexConsumer consumer, boolean checkSides, Random random) {
        dispatcher.renderBatched(state, pos, level, pose, consumer, checkSides, RandomSource.create());
        return true;
    }

    /**
     * Forge 36 {@code renderBlockDamage(state, pos, level, pose, consumer, modelData)}: the breaking overlay with model data (NeoForge's
     * {@code renderBreakingTexture} overload).
     */
    public static void renderBlockDamage(BlockRenderDispatcher dispatcher, BlockState state, BlockPos pos, BlockAndTintGetter level, PoseStack pose,
            VertexConsumer consumer, ModelData data) {
        dispatcher.renderBreakingTexture(state, pos, level, pose, consumer, data(data));
    }

    /** 1.16 {@code renderLiquid(pos, level, consumer, fluidState)}: 1.19 added the block state, read from the level here. */
    public static boolean renderLiquid(BlockRenderDispatcher dispatcher, BlockPos pos, BlockAndTintGetter level, VertexConsumer consumer, FluidState fluid) {
        dispatcher.renderLiquid(pos, level, consumer, level.getBlockState(pos), fluid);
        return true;
    }

    /** 1.18.2 {@code renderLiquid(pos, level, consumer, state, fluidState)}: answered a boolean until 1.19. */
    public static boolean renderLiquid(BlockRenderDispatcher dispatcher, BlockPos pos, BlockAndTintGetter level, VertexConsumer consumer, BlockState state,
            FluidState fluid) {
        dispatcher.renderLiquid(pos, level, consumer, state, fluid);
        return true;
    }

    /** 1.16 {@code TntMinecartRenderer.renderWhiteSolidBlock(state, pose, buffers, light, white)}: 1.19.3 added the block renderer. */
    public static void renderWhiteSolidBlock(BlockState state, PoseStack pose, MultiBufferSource buffers, int light, boolean white) {
        TntMinecartRenderer.renderWhiteSolidBlock(Minecraft.getInstance().getBlockRenderer(), state, pose, buffers, light, white);
    }

    /** Forge 36 {@code RenderTypeLookup.setRenderLayer(fluid, predicate)}: the first chunk layer the predicate accepts (NeoForge keeps one per fluid), at any time. */
    public static void setRenderLayer(Fluid fluid, Predicate<RenderType> predicate) {
        for (RenderType type : RenderType.chunkBufferLayers()) {
            if (predicate.test(type)) {
                org.kylebeep.legacyconnector.v1_16_5.migrate.ClientCalls1165.setFluidRenderLayer(fluid, type);
                return;
            }
        }
    }

    // ------------------------------------------------------------------ BakedModel (Forge 36's IForgeBakedModel)

    /**
     * Forge 36 {@code isAmbientOcclusion(state)}: NeoForge's {@code useAmbientOcclusion(state, data, renderType)} answers "default" where Forge 36 fell back
     * to {@code isAmbientOcclusion()}. A model of a mod that still declares the 1.16 method is asked that first.
     */
    public static boolean isAmbientOcclusion(BakedModel model, BlockState state) {
        MethodHandle own = AMBIENT.get(model.getClass());
        if (own != null) return (boolean) invoke(own, model, state);
        TriState answer = model.useAmbientOcclusion(state, ModelData.EMPTY, RenderType.solid());
        return answer.isDefault() ? model.useAmbientOcclusion() : answer.isTrue();
    }

    /** Forge 36 {@code isLayered()}: false (Forge 36's default) unless the model declares it. */
    public static boolean isLayered(BakedModel model) {
        MethodHandle own = LAYERED.get(model.getClass());
        return own != null && (boolean) invoke(own, model);
    }

    /** Forge 36 {@code doesHandlePerspectives()}: false unless the model declares it (NeoForge asks every model's {@code applyTransform}). */
    public static boolean doesHandlePerspectives(BakedModel model) {
        MethodHandle own = PERSPECTIVES.get(model.getClass());
        return own != null && (boolean) invoke(own, model);
    }

    /**
     * Forge 36 {@code getLayerModels(stack, fabulous)}: pairs of a model and the render type to draw it with. NeoForge splits that into the render passes
     * and each pass's render types; a model that declares the 1.16 method is asked that.
     */
    @SuppressWarnings("unchecked")
    public static List<Pair<BakedModel, RenderType>> getLayerModels(BakedModel model, ItemStack stack, boolean fabulous) {
        MethodHandle own = LAYER_MODELS.get(model.getClass());
        if (own != null) return (List<Pair<BakedModel, RenderType>>) invoke(own, model, stack, fabulous);
        List<Pair<BakedModel, RenderType>> out = new ArrayList<>();
        for (BakedModel pass : model.getRenderPasses(stack, fabulous)) {
            for (RenderType type : pass.getRenderTypes(stack, fabulous)) out.add(Pair.of(pass, type));
        }
        return out;
    }

    // super calls of a model that overrides the 1.16 method: Forge 36's default, never the override again

    // (Forge 36's defaults, never the 1.21.1 methods: those are the bridges of forward/1.16.5/mc-bridges.tsv for such a model, which call the override)

    public static boolean baseIsAmbientOcclusion(BakedModel model, BlockState state) {
        return model.useAmbientOcclusion();
    }

    public static boolean baseIsLayered(BakedModel model) {
        return false;
    }

    public static boolean baseDoesHandlePerspectives(BakedModel model) {
        return false;
    }

    public static List<Pair<BakedModel, RenderType>> baseGetLayerModels(BakedModel model, ItemStack stack, boolean fabulous) {
        List<Pair<BakedModel, RenderType>> out = new ArrayList<>();
        for (RenderType type : model.getRenderTypes(stack, fabulous)) out.add(Pair.of(model, type));
        return out;
    }

    // overrides of the 1.16 methods, asked by the game: NeoForge calls the 1.21.1 methods, which the layer gives such a model
    // (forward/1.16.5/mc-bridges.tsv, self: rows; the class is marked with LegacyBakedModel1165)

    /** NeoForge {@code useAmbientOcclusion(state, data, renderType)} of a model that declares Forge 36's {@code isAmbientOcclusion(state)}. */
    public static TriState useAmbientOcclusion(Object model, BlockState state, Object data, RenderType type) {
        MethodHandle own = AMBIENT.get(model.getClass());
        if (own == null) return TriState.DEFAULT;
        return (boolean) invoke(own, model, state) ? TriState.TRUE : TriState.FALSE;
    }

    /**
     * NeoForge {@code getRenderPasses(stack, fabulous)} of a model that declares Forge 36's {@code getLayerModels}: when the model is layered (Forge 36
     * asked {@code getLayerModels} only then), one pass per pair, drawn with the pair's render type; otherwise the model itself (NeoForge's default).
     */
    @SuppressWarnings("unchecked")
    public static List<BakedModel> renderPasses(Object model, ItemStack stack, boolean fabulous) {
        BakedModel self = (BakedModel) model;
        MethodHandle own = LAYER_MODELS.get(model.getClass());
        if (own == null || !isLayered(self)) return List.of(self);
        List<Pair<BakedModel, RenderType>> layers = (List<Pair<BakedModel, RenderType>>) invoke(own, model, stack, fabulous);
        if (layers == null || layers.isEmpty()) return List.of();
        List<BakedModel> passes = new ArrayList<>(layers.size());
        for (Pair<BakedModel, RenderType> layer : layers) passes.add(new LayerPass(layer.getFirst(), layer.getSecond()));
        return passes;
    }

    /**
     * NeoForge {@code getRenderPasses} of a mod's {@code BakedModelWrapper}. NeoForge's answers the wrapped model's passes, so an item was drawn from the
     * wrapped model and never from the quads the wrapper makes. Up to Forge 40 the item renderer drew the wrapper itself: {@code isLayered} was not handed
     * on. A wrapper that leaves the quads alone keeps the wrapped model's passes: the picture is the same, each pass with its own render type.
     */
    public static List<BakedModel> wrapperPasses(Object model, ItemStack stack, boolean fabulous) {
        if (LAYER_MODELS.get(model.getClass()) != null || OWN_QUADS.get(model.getClass())) return renderPasses(model, stack, fabulous);
        return ((org.kylebeep.legacyconnector.mixin.WrappedModelAccessor1182) model).legacyconnector$wrapped().getRenderPasses(stack, fabulous);
    }

    /** Whether a class below NeoForge's wrapper has a {@code getQuads} of its own, in the old or the new form. */
    private static final ClassValue<Boolean> OWN_QUADS = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && c != net.neoforged.neoforge.client.model.BakedModelWrapper.class; c = c.getSuperclass()) {
                for (java.lang.reflect.Method m : c.getDeclaredMethods()) if (m.getName().equals("getQuads")) return true;
            }
            return false;
        }
    };

    /** One pair of Forge 36's {@code getLayerModels}: the model, drawn with the pair's render type. */
    private static final class LayerPass extends net.neoforged.neoforge.client.model.BakedModelWrapper<BakedModel> {
        private final List<RenderType> type;

        LayerPass(BakedModel model, RenderType type) {
            super(model);
            this.type = List.of(type);
        }

        @Override
        public List<RenderType> getRenderTypes(ItemStack stack, boolean fabulous) {
            return type;
        }

        @Override
        public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
            return List.of(this);
        }
    }

    private static final ClassValue<MethodHandle> AMBIENT = declared("isAmbientOcclusion", MethodType.methodType(boolean.class, BlockState.class));
    private static final ClassValue<MethodHandle> LAYERED = declared("isLayered", MethodType.methodType(boolean.class));
    private static final ClassValue<MethodHandle> PERSPECTIVES = declared("doesHandlePerspectives", MethodType.methodType(boolean.class));
    private static final ClassValue<MethodHandle> LAYER_MODELS = declared("getLayerModels", MethodType.methodType(List.class, ItemStack.class, boolean.class));

    /** The 1.16 method a (translated) mod class still declares, found on the class or its supers below Object; null when none does. */
    private static ClassValue<MethodHandle> declared(String name, MethodType type) {
        return new ClassValue<>() {
            @Override
            protected MethodHandle computeValue(Class<?> c) {
                for (Class<?> k = c; k != null && k != Object.class; k = k.getSuperclass()) {
                    try {
                        java.lang.reflect.Method m = k.getDeclaredMethod(name, type.parameterArray());
                        if (m.getReturnType() != type.returnType() || java.lang.reflect.Modifier.isStatic(m.getModifiers())) continue;
                        m.setAccessible(true);
                        return MethodHandles.lookup().unreflect(m);
                    } catch (NoSuchMethodException ignored) {
                        // not on this class
                    } catch (ReflectiveOperationException | RuntimeException e) {
                        return null;
                    }
                }
                return null;
            }
        };
    }

    private static Object invoke(MethodHandle h, Object... args) {
        try {
            return h.invokeWithArguments(args);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new RuntimeException(t);
        }
    }
}
