package org.kylebeep.legacyconnector.v1_19_2.client.model;

import com.mojang.datafixers.util.Pair;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodType;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.renderer.block.model.BlockModel;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverride;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.sprite.SpriteId;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_20_1.migrate.SuperCalls;

/**
 * The 1.18.2 / 1.19.2 {@code UnbakedModel} contract on 1.21.1: {@code bake(ModelBakery, Function, ModelState, Identifier)} and
 * {@code getMaterials(Function, Set)} became {@code bake(ModelBaker, Function, ModelState)} and {@code resolveParents(Function)} in 1.19.3. A mod's
 * own model keeps its old methods; forward stage C makes it implement {@link Bake} / {@link Materials} and gives it the new ones, which call these
 * helpers ({@code self:} rows of mc-bridges.tsv). Calls of the old methods on any model go through {@link #callBake} and {@link #callGetMaterials}.
 */
public final class UnbakedModels1192 {
    private UnbakedModels1192() {}

    /** A mod's model with the 1.19.2 {@code bake}. */
    public interface Bake {
        BakedModel bake(ModelBakery bakery, Function<SpriteId, TextureAtlasSprite> spriteGetter, ModelState state, Identifier location);
    }

    /** A mod's model with the 1.19.2 {@code getMaterials}, which also resolved the parent models. */
    public interface Materials {
        Collection<SpriteId> getMaterials(Function<Identifier, UnbakedModel> modelGetter, Set<Pair<String, String>> missingTextureErrors);
    }

    /** The 1.21.1 {@code bake} of a mod's model: its own 1.19.2 {@code bake}, with this baker as the one its bakery calls reach. */
    public static BakedModel bake(Object self, ModelBaker baker, Function<SpriteId, TextureAtlasSprite> spriteGetter, ModelState state) {
        return Bakery1192.with(baker, () -> ((Bake) self).bake(Bakery1192.bakeryOf(baker), spriteGetter, state, null));
    }

    /** The 1.21.1 {@code resolveParents} of a mod's model: its own {@code getMaterials}, which asked the getter for the parents. */
    public static void resolveParents(Object self, Function<Identifier, UnbakedModel> resolver) {
        ((Materials) self).getMaterials(resolver, new HashSet<>());
    }

    /** {@code model.bake(bakery, sprites, state, location)} on any model. */
    public static BakedModel callBake(UnbakedModel model, ModelBakery bakery, Function<SpriteId, TextureAtlasSprite> spriteGetter, ModelState state,
            Identifier location) {
        // a mod model's super.bake(...) of the 1.19.2 shape, redirected here: the super class's method, never the mod's own again (it would recurse)
        String caller = SuperCalls.consume(model, BAKE_KEY);
        if (caller != null) return superBake(model, caller, bakery, spriteGetter, state, location);
        if (model instanceof Bake legacy) return legacy.bake(bakery, spriteGetter, state, location);
        return model.bake(Bakery1192.baker(bakery), spriteGetter, state);
    }

    /** {@code blockModel.bake(bakery, sprites, state, location)} (typed as the call's owner: a client class the verifier need not load twice). */
    public static BakedModel callBake(BlockModel model, ModelBakery bakery, Function<SpriteId, TextureAtlasSprite> spriteGetter, ModelState state,
            Identifier location) {
        return callBake((UnbakedModel) model, bakery, spriteGetter, state, location);
    }

    /**
     * {@code model.getMaterials(getter, errors)} on any model: a 1.21.1 model resolves its parents and names no textures (atlases list theirs since
     * 1.19.3, so the textures a 1.19.2 model collected here no longer decide what is stitched).
     */
    public static Collection<SpriteId> callGetMaterials(UnbakedModel model, Function<Identifier, UnbakedModel> modelGetter,
            Set<Pair<String, String>> missingTextureErrors) {
        String caller = SuperCalls.consume(model, MATERIALS_KEY);
        if (caller != null) return superGetMaterials(model, caller, modelGetter, missingTextureErrors);
        if (model instanceof Materials legacy) return legacy.getMaterials(modelGetter, missingTextureErrors);
        model.resolveParents(modelGetter);
        if (model instanceof BlockModel block) return blockMaterials(block);
        // a block state's variant list or multipart (1.19.2: the union of its models' materials)
        Set<SpriteId> out = new java.util.LinkedHashSet<>();
        for (Identifier dependency : model.getDependencies()) {
            UnbakedModel part = modelGetter.apply(dependency);
            if (part instanceof BlockModel block) out.addAll(blockMaterials(block));
        }
        return out;
    }

    /**
     * The materials a 1.19.2 {@code BlockModel.getMaterials} answered: every texture slot of the model and its parents that resolves to a texture
     * (1.19.3 moved texture collection into the atlases' sources). Mods scan them, e.g. for textures with their own metadata sections.
     */
    static Collection<SpriteId> blockMaterials(BlockModel model) {
        Set<String> slots = new java.util.LinkedHashSet<>();
        for (BlockModel m = model; m != null; m = m.parent) slots.addAll(m.textureMap.keySet());
        Set<SpriteId> out = new java.util.LinkedHashSet<>();
        for (String slot : slots) {
            SpriteId material = model.getMaterial(slot);
            if (!material.texture().equals(net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getLocation())) out.add(material);
        }
        return out;
    }

    // --- ATM8 client gaps
    private static final String BAKE_KEY = "bake(Lnet/minecraft/client/resources/model/ModelBakery;Ljava/util/function/Function;"
            + "Lnet/minecraft/client/resources/model/ModelState;Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/client/resources/model/BakedModel;";
    private static final String MATERIALS_KEY = "getMaterials(Ljava/util/function/Function;Ljava/util/Set;)Ljava/util/Collection;";

    /**
     * {@code super.bake(bakery, sprites, state, location)} of the mod class {@code caller} (a model extending BlockModel or another mod model): the super
     * class's own 1.19.2 {@code bake} when it has one, else its 1.21.1 {@code bake} with the baker of the bake in progress.
     */
    private static BakedModel superBake(UnbakedModel model, String caller, ModelBakery bakery, Function<SpriteId, TextureAtlasSprite> spriteGetter,
            ModelState state, Identifier location) {
        try {
            MethodHandle h = SuperCalls.superMethod(model, caller, "bake", MethodType.methodType(BakedModel.class, ModelBakery.class, Function.class,
                    ModelState.class, Identifier.class));
            if (h != null) return (BakedModel) h.invoke(bakery, spriteGetter, state, location);
            h = SuperCalls.superMethod(model, caller, "bake", MethodType.methodType(BakedModel.class, ModelBaker.class, Function.class, ModelState.class));
            if (h == null) throw new AbstractMethodError("super.bake of " + caller + ": the super class has no bake");
            return (BakedModel) h.invoke(Bakery1192.baker(bakery), spriteGetter, state);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
    }

    /** {@code super.getMaterials(getter, errors)} of the mod class {@code caller}: the super class's own when it has one, else its resolveParents. */
    @SuppressWarnings("unchecked")
    private static Collection<SpriteId> superGetMaterials(UnbakedModel model, String caller, Function<Identifier, UnbakedModel> modelGetter,
            Set<Pair<String, String>> missingTextureErrors) {
        try {
            MethodHandle h = SuperCalls.superMethod(model, caller, "getMaterials", MethodType.methodType(Collection.class, Function.class, Set.class));
            if (h != null) return (Collection<SpriteId>) h.invoke(modelGetter, missingTextureErrors);
            h = SuperCalls.superMethod(model, caller, "resolveParents", MethodType.methodType(void.class, Function.class));
            if (h != null) h.invoke(modelGetter);
            return List.of();
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
    }
    // --- END ATM8 client gaps

    /** {@code blockModel.bake(bakery, owner, sprites, state, location, guiLight3d)}. */
    public static BakedModel bakeBlockModel(BlockModel model, ModelBakery bakery, BlockModel owner, Function<SpriteId, TextureAtlasSprite> spriteGetter,
            ModelState state, Identifier location, boolean guiLight3d) {
        return model.bake(Bakery1192.baker(bakery), owner, spriteGetter, state, guiLight3d);
    }

    /** {@code blockModel.bakeVanilla(bakery, owner, sprites, state, location, guiLight3d)}. */
    public static BakedModel bakeVanilla(BlockModel model, ModelBakery bakery, BlockModel owner, Function<SpriteId, TextureAtlasSprite> spriteGetter,
            ModelState state, Identifier location, boolean guiLight3d) {
        return model.bakeVanilla(Bakery1192.baker(bakery), owner, spriteGetter, state, guiLight3d);
    }

    /**
     * Forge 43's {@code UnbakedGeometryHelper.bakeVanilla(blockModel, bakery, owner, sprites, state, location)}: the model's own elements, baked as
     * vanilla does (gui light as a block), without its custom geometry. Gone in 1.19.3; a mod model that composes element models called it.
     */
    public static BakedModel helperBakeVanilla(BlockModel model, ModelBakery bakery, BlockModel owner, Function<SpriteId, TextureAtlasSprite> spriteGetter,
            ModelState state, Identifier location) {
        return bakeVanilla(model, bakery, owner, spriteGetter, state, location, true);
    }

    /** {@code blockModel.getOverrides(bakery, owner, sprites)}. */
    public static ItemOverrides getOverrides(BlockModel model, ModelBakery bakery, BlockModel owner, Function<SpriteId, TextureAtlasSprite> spriteGetter) {
        return model.getOverrides(Bakery1192.baker(bakery), owner, spriteGetter);
    }

    /** {@code new ItemOverrides(bakery, model, modelGetter, overrides)}: 1.19.3 asks the baker for the override models. */
    public static ItemOverrides itemOverrides(ModelBakery bakery, BlockModel model, Function<Identifier, UnbakedModel> modelGetter,
            List<ItemOverride> overrides) {
        return new ItemOverrides(Bakery1192.baker(bakery), model, overrides);
    }

    /** Forge 40-43's {@code new ItemOverrides(bakery, model, modelGetter, spriteGetter, overrides)}. */
    public static ItemOverrides itemOverrides(ModelBakery bakery, UnbakedModel model, Function<Identifier, UnbakedModel> modelGetter,
            Function<SpriteId, TextureAtlasSprite> spriteGetter, List<ItemOverride> overrides) {
        return new ItemOverrides(Bakery1192.baker(bakery), model, overrides, spriteGetter);
    }
}
