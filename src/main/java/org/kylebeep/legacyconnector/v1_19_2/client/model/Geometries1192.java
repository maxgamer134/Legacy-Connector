package org.kylebeep.legacyconnector.v1_19_2.client.model;

import com.mojang.datafixers.util.Pair;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.sprite.SpriteId;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.Identifier;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;
import org.kylebeep.legacyconnector.v1_20_1.migrate.SuperCalls;

/**
 * Forge 41-43's {@code IUnbakedGeometry} on NeoForge 1.21.1: {@code bake(context, ModelBakery, sprites, state, overrides, location)} and
 * {@code getMaterials(context, modelGetter, errors)} became {@code bake(context, ModelBaker, sprites, state, overrides)} and
 * {@code resolveParents(modelGetter, context)} in 1.19.3. A mod's geometry keeps its old methods; forward stage C makes it implement {@link Bake} /
 * {@link Materials} and gives it the new ones, which call these helpers. Calls of the old methods go through {@link #callBake} / {@link #callGetMaterials}.
 */
public final class Geometries1192 {
    private Geometries1192() {}

    /** A mod's geometry with the Forge 43 {@code bake}. */
    public interface Bake {
        BakedModel bake(IGeometryBakingContext context, ModelBakery bakery, Function<SpriteId, TextureAtlasSprite> spriteGetter, ModelState state,
                ItemOverrides overrides, Identifier location);
    }

    /** A mod's geometry with the Forge 43 {@code getMaterials}, which also resolved the parent models. */
    public interface Materials {
        Collection<SpriteId> getMaterials(IGeometryBakingContext context, Function<Identifier, UnbakedModel> modelGetter,
                Set<Pair<String, String>> missingTextureErrors);
    }

    /**
     * The 1.21.1 {@code bake} of a mod's geometry: its own Forge 43 {@code bake}, with this baker as the one its bakery calls reach. The context is
     * typed Object: the generated method passes NeoForge parameter types as Object (Mc1201Migration.viaInterface).
     */
    public static BakedModel bake(Object self, Object context, ModelBaker baker, Function<SpriteId, TextureAtlasSprite> spriteGetter,
            ModelState state, ItemOverrides overrides) {
        IGeometryBakingContext ctx = (IGeometryBakingContext) context;
        return Bakery1192.with(baker, () -> ((Bake) self).bake(ctx, Bakery1192.bakeryOf(baker), spriteGetter, state, overrides, location(ctx)));
    }

    /** The 1.21.1 {@code resolveParents} of a mod's geometry: its own {@code getMaterials}, which asked the getter for the parents (context as Object, see above). */
    public static void resolveParents(Object self, Function<Identifier, UnbakedModel> modelGetter, Object context) {
        ((Materials) self).getMaterials((IGeometryBakingContext) context, modelGetter, new HashSet<>());
    }

    /** {@code geometry.bake(context, bakery, sprites, state, overrides, location)} on any geometry. */
    @SuppressWarnings("rawtypes")
    public static BakedModel callBake(IUnbakedGeometry geometry, IGeometryBakingContext context, ModelBakery bakery,
            Function<SpriteId, TextureAtlasSprite> spriteGetter, ModelState state, ItemOverrides overrides, Identifier location) {
        // a mod geometry's super.bake(...) of the Forge 43 shape, redirected here: the super class's method, never the mod's own again
        String caller = SuperCalls.consume(geometry, BAKE_KEY);
        if (caller != null) return superBake(geometry, caller, context, bakery, spriteGetter, state, overrides, location);
        if (geometry instanceof Bake legacy) return legacy.bake(context, bakery, spriteGetter, state, overrides, location);
        return geometry.bake(context, Bakery1192.baker(bakery), spriteGetter, state, overrides);
    }

    /** {@code geometry.getMaterials(context, modelGetter, errors)} on any geometry: a 1.21.1 geometry resolves its parents and names no textures. */
    @SuppressWarnings("rawtypes")
    public static Collection<SpriteId> callGetMaterials(IUnbakedGeometry geometry, IGeometryBakingContext context,
            Function<Identifier, UnbakedModel> modelGetter, Set<Pair<String, String>> missingTextureErrors) {
        // a mod geometry's super.getMaterials(...), redirected here: the super class's method, never the mod's own again (it would recurse)
        String caller = SuperCalls.consume(geometry, MATERIALS_KEY);
        if (caller != null) return superGetMaterials(geometry, caller, context, modelGetter, missingTextureErrors);
        if (geometry instanceof Materials legacy) return legacy.getMaterials(context, modelGetter, missingTextureErrors);
        geometry.resolveParents(modelGetter, context);
        return List.of();
    }

    // --- ATM8 client gaps
    /** A mod's {@code SimpleUnbakedGeometry} with the Forge 43 {@code addQuads} (a ModelBakery and the model location). */
    public interface AddQuads {
        void addQuads(IGeometryBakingContext context, net.neoforged.neoforge.client.model.IModelBuilder<?> builder, ModelBakery bakery,
                Function<SpriteId, TextureAtlasSprite> spriteGetter, ModelState state, Identifier location);
    }

    /**
     * The 1.21.1 {@code addQuads} of a mod's SimpleUnbakedGeometry: its own Forge 43 {@code addQuads}, with this baker as the one its bakery calls reach.
     * NeoForge's {@code SimpleUnbakedGeometry.bake} calls only the new shape; without the bridge the bake failed with AbstractMethodError. The
     * NeoForge-typed parameters are Object (see {@link #bake}).
     */
    public static void addQuads(Object self, Object context, Object builder, ModelBaker baker, Function<SpriteId, TextureAtlasSprite> spriteGetter,
            ModelState state) {
        IGeometryBakingContext ctx = (IGeometryBakingContext) context;
        Bakery1192.with(baker, () -> {
            ((AddQuads) self).addQuads(ctx, (net.neoforged.neoforge.client.model.IModelBuilder<?>) builder, Bakery1192.bakeryOf(baker), spriteGetter, state, location(ctx));
            return null;
        });
    }

    private static final String MATERIALS_KEY = "getMaterials(Lnet/neoforged/neoforge/client/model/geometry/IGeometryBakingContext;Ljava/util/function/Function;"
            + "Ljava/util/Set;)Ljava/util/Collection;";

    /**
     * {@code super.getMaterials(...)} of the mod class {@code caller}: the super class's own {@code getMaterials} when it has one (a mod or Forge 43 class),
     * else the 1.21.1 behaviour of a native super class (NeoForge's {@code ElementsModel}): its own {@code resolveParents}, no materials (the atlases
     * hold every texture). A mod geometry that extends ElementsModel and add their textures to the super result overflowed the stack.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static Collection<SpriteId> superGetMaterials(IUnbakedGeometry geometry, String caller, IGeometryBakingContext context,
            Function<Identifier, UnbakedModel> modelGetter, Set<Pair<String, String>> missingTextureErrors) {
        try {
            java.lang.invoke.MethodHandle h = SuperCalls.superMethod(geometry, caller, "getMaterials", java.lang.invoke.MethodType.methodType(Collection.class,
                    IGeometryBakingContext.class, Function.class, Set.class));
            if (h != null) return (Collection<SpriteId>) h.invoke(context, modelGetter, missingTextureErrors);
            // a native super class: no getMaterials since 1.20, its own resolveParents
            h = SuperCalls.superMethod(geometry, caller, "resolveParents", java.lang.invoke.MethodType.methodType(void.class, Function.class,
                    IGeometryBakingContext.class));
            if (h != null) h.invoke(modelGetter, context);
            return List.of();
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
    }
    private static final String BAKE_KEY = "bake(Lnet/neoforged/neoforge/client/model/geometry/IGeometryBakingContext;Lnet/minecraft/client/resources/model/ModelBakery;"
            + "Ljava/util/function/Function;Lnet/minecraft/client/resources/model/ModelState;Lnet/minecraft/client/renderer/block/model/ItemOverrides;"
            + "Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/client/resources/model/BakedModel;";

    /**
     * {@code super.bake(context, bakery, sprites, state, overrides, location)} of the mod class {@code caller}: the super class's own Forge 43 {@code bake}
     * when it has one, else the 1.21.1 {@code bake} of a native super class (NeoForge's {@code ElementsModel}) with the baker of the bake in progress.
     */
    @SuppressWarnings("rawtypes")
    private static BakedModel superBake(IUnbakedGeometry geometry, String caller, IGeometryBakingContext context, ModelBakery bakery,
            Function<SpriteId, TextureAtlasSprite> spriteGetter, ModelState state, ItemOverrides overrides, Identifier location) {
        try {
            java.lang.invoke.MethodHandle h = SuperCalls.superMethod(geometry, caller, "bake", java.lang.invoke.MethodType.methodType(BakedModel.class,
                    IGeometryBakingContext.class, ModelBakery.class, Function.class, ModelState.class, ItemOverrides.class, Identifier.class));
            if (h != null) return (BakedModel) h.invoke(context, bakery, spriteGetter, state, overrides, location);
            // a native super class: the 1.21.1 bake
            h = SuperCalls.superMethod(geometry, caller, "bake", java.lang.invoke.MethodType.methodType(BakedModel.class,
                    IGeometryBakingContext.class, ModelBaker.class, Function.class, ModelState.class, ItemOverrides.class));
            if (h == null) throw new AbstractMethodError("super.bake of " + caller + ": the super class has no bake");
            return (BakedModel) h.invoke(context, Bakery1192.baker(bakery), spriteGetter, state, overrides);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
    }
    // --- END ATM8 client gaps

    private static Identifier location(IGeometryBakingContext context) {
        Identifier id = Identifier.tryParse(context.getModelName());
        return id != null ? id : Identifier.fromNamespaceAndPath("legacyconnector", "unnamed_model");
    }
}
