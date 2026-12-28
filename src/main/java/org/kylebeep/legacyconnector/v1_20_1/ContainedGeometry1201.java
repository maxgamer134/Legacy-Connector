package org.kylebeep.legacyconnector.v1_20_1;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import java.util.function.Function;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.sprite.SpriteId;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.Identifier;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;
import org.kylebeep.legacyconnector.core.problems.LegacyProblems;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A translated mod's model loader or custom geometry that throws fails only its own model, never the whole resource reload.
 * <p>
 * Minecraft already skips a model file whose reading throws an exception, and bakes the missing model for a model whose baking throws one. Two kinds of
 * failure escape that and fail the reload (Minecraft then drops the resource packs and reloads, and on the first reload NeoForge runs every mod's setup a
 * second time, where setup that cannot run twice breaks): a JVM linkage error (a 1.20.1 constructor that is private in 1.21.1: {@code IllegalAccessError}),
 * and anything a geometry throws while parent models are resolved ({@code resolveParents} runs for every model at once, outside any per-model guard; a
 * geometry casting a parent model to a class it no longer has: {@code ClassCastException}), and a mod's model code that recurses without end
 * ({@code StackOverflowError}: an error, not an exception, so no handler of Minecraft catches it). Such a failure is recorded as a missing model of the mod and
 * becomes the per-model failure Minecraft already handles: that model is the missing model and the reload completes.
 * <p>
 * The call sites are guarded ({@code GeometryLoaderContainMixin}, {@code GeometryParentsContainMixin}, {@code GeometryBakeContainMixin}), so a mod keeps its
 * own geometry objects. Only loaders and geometries of translated mods are guarded; native mods keep their own behaviour.
 */
public final class ContainedGeometry1201 {
    private ContainedGeometry1201() {}

    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Models");

    /** The translated mod a class belongs to, or null (native code); replaced in tests. */
    static Function<Class<?>, String> owner = org.kylebeep.legacyconnector.v1_20_1.migrate.ModOwners1201::of;

    /** {@code IGeometryLoader.read} in {@code ExtendedBlockModelDeserializer.deserializeGeometry}. */
    public static IUnbakedGeometry<?> read(IGeometryLoader<?> loader, JsonObject json, JsonDeserializationContext context) {
        String mod = ownerOf(loader);
        if (mod == null) return loader.read(json, context);
        DeferredUnbakedModel1201.enter();
        try {
            return loader.read(json, context);
        } catch (JsonParseException e) {
            throw e; // Minecraft's own per-file handling reports and skips it
        } catch (RuntimeException | LinkageError | StackOverflowError e) {
            lost(mod, loader, "reading a model", e);
            throw new JsonParseException("model loader " + loader.getClass().getName() + " of " + mod + " failed: " + e, e);
        } finally {
            DeferredUnbakedModel1201.exit();
        }
    }

    /** {@code IUnbakedGeometry.resolveParents} in {@code BlockModel.resolveParents}. */
    public static void resolveParents(IUnbakedGeometry<?> geometry, Function<Identifier, UnbakedModel> modelGetter, IGeometryBakingContext context) {
        String mod = ownerOf(geometry);
        if (mod == null) {
            geometry.resolveParents(modelGetter, context);
            return;
        }
        try {
            geometry.resolveParents(modelGetter, context);
        } catch (RuntimeException | LinkageError | StackOverflowError e) {
            // its parents stay unresolved; if baking it fails in turn, Minecraft bakes the missing model for it
            lost(mod, geometry, "resolving parent models", e);
        }
    }

    /** {@code IUnbakedGeometry.bake} in {@code BlockGeometryBakingContext.bake}. */
    public static BakedModel bake(IUnbakedGeometry<?> geometry, IGeometryBakingContext context, ModelBaker baker,
            Function<SpriteId, TextureAtlasSprite> spriteGetter, ModelState modelState, ItemOverrides overrides) {
        String mod = ownerOf(geometry);
        if (mod == null) return geometry.bake(context, baker, spriteGetter, modelState, overrides);
        try {
            return geometry.bake(context, baker, spriteGetter, modelState, overrides);
        } catch (RuntimeException e) {
            lost(mod, geometry, "baking", e);
            throw e; // Minecraft bakes the missing model for this one
        } catch (LinkageError | StackOverflowError e) {
            lost(mod, geometry, "baking", e);
            throw new IllegalStateException(geometry.getClass().getName() + " of " + mod + " failed to bake: " + e, e);
        }
    }

    private static String ownerOf(Object o) {
        try {
            return o == null ? null : owner.apply(o.getClass());
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    private static void lost(String mod, Object source, String step, Throwable e) {
        String cls = source.getClass().getName();
        String detail = cls + " threw while " + step + " (" + e + "); that model is the missing model, the reload goes on";
        LegacyProblems.record(LegacyProblems.Kind.MISSING_MODEL, mod, cls + " " + step + " " + e.getClass().getName(), detail);
        // the first failure of each model class and exception carries its stack (the cause is in the mod's code or in what the layer gave it)
        if (STACKS_LOGGED.add(cls + ":" + step + ":" + e.getClass().getName())) LOG.warn("Mod '{}': {}", mod, detail, e);
        else LOG.warn("Mod '{}': {}", mod, detail);
    }

    private static final java.util.Set<String> STACKS_LOGGED = java.util.concurrent.ConcurrentHashMap.newKeySet();
}
