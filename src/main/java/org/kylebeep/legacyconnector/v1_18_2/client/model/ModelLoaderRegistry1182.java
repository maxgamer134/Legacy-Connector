package org.kylebeep.legacyconnector.v1_18_2.client.model;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.mojang.datafixers.util.Pair;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockModel;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import net.minecraft.util.GsonHelper;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeGroup;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.model.IModelBuilder;
import net.neoforged.neoforge.client.model.geometry.GeometryLoaderManager;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Forge 1.18.2's {@code ModelLoaderRegistry} (Forge 41: {@code ModelEvent.RegisterGeometryLoaders}). NeoForge builds its table of geometry loaders at
 * the start of every model reload; mods of Forge 1.18.2 register theirs whenever they like (constructor, client setup, {@code ModelRegistryEvent}).
 * The layer keeps every loader and registers it at each reload ({@link #register}); one registered after a table was built is added to that table too,
 * so the reload in progress sees it. Like Forge 1.18.2, a loader is also a resource reload listener.
 */
public final class ModelLoaderRegistry1182 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.18.2");
    private static final Map<Identifier, IModelLoader1182<?>> LOADERS = new LinkedHashMap<>();
    private static final List<IModelLoader1182<?>> LISTENERS_PENDING = new ArrayList<>();
    private static final Set<String> LOGGED_FAILURES = ConcurrentHashMap.newKeySet();
    private static boolean listenersOpen = true;
    private static boolean frozen;

    private ModelLoaderRegistry1182() {}

    public static synchronized void registerLoader(Identifier id, IModelLoader1182<?> loader) {
        // after the first ModelRegistryEvent Forge refused every loader; the layer still takes new ones, but none in the place of one in use
        if (frozen && LOADERS.containsKey(id)) return;
        // Forge kept them in a map: a second one under the same id took the first one's place
        IModelLoader1182<?> replaced = LOADERS.put(id, loader);
        if (replaced == loader) return;
        if (replaced != null) LISTENERS_PENDING.remove(replaced);
        addToBuiltTable(id, loader, replaced != null);
        if (listenersOpen) {
            LISTENERS_PENDING.add(loader);
        } else if (Minecraft.getInstance() != null && Minecraft.getInstance().getResourceManager() instanceof ReloadableResourceManager manager) {
            manager.registerReloadListener(loader);
        }
    }

    /** {@code ModelLoaderRegistry.blockMaterial(String)}. */
    public static SpriteId blockMaterial(String location) {
        return new SpriteId(TextureAtlas.LOCATION_BLOCKS, Identifier.parse(location));
    }

    /** {@code ModelLoaderRegistry.blockMaterial(Identifier)}. */
    public static SpriteId blockMaterial(Identifier location) {
        return new SpriteId(TextureAtlas.LOCATION_BLOCKS, location);
    }

    /** {@code ModelLoaderRegistry.resolveTexture(String, IModelConfiguration)}: a {@code #name} is the model's texture, anything else a block texture. */
    public static SpriteId resolveTexture(String texture, IModelConfiguration1182 owner) {
        if (texture == null) return blockMaterial("minecraft:missingno");
        if (texture.startsWith("#")) return owner.resolveTexture(texture.substring(1));
        return blockMaterial(texture);
    }

    /** {@code IModelBuilder.of(IModelConfiguration, ItemOverrides, TextureAtlasSprite)} (Forge 1.16.5 / 1.18.2). */
    public static IModelBuilder<?> modelBuilderOf(IModelConfiguration1182 owner, ItemOverrides overrides, TextureAtlasSprite particle) {
        return IModelBuilder.of(
                owner.useSmoothLighting(),
                owner.isSideLit(),
                owner.isShadedInGui(),
                owner.getCameraTransforms(),
                overrides,
                particle,
                RenderTypeGroup.EMPTY);
    }

    /** {@code ModelLoaderRegistry.getModel(Identifier, JsonDeserializationContext, JsonObject)}. */
    public static synchronized IModelGeometry1182<?> getModel(Identifier loaderId, JsonDeserializationContext deserializationContext,
            JsonObject data) {
        IModelLoader1182<?> loader = LOADERS.get(loaderId);
        if (loader == null) {
            throw new LoaderException("Unknown model loader: " + loaderId);
        }
        return loader.read(deserializationContext, data);
    }

    /** NeoForge's {@code RegisterGeometryLoaders} (once per model reload): every Forge 1.18.2 loader known so far. */
    public static synchronized void register(ModelEvent.RegisterGeometryLoaders event) {
        for (var entry : LOADERS.entrySet()) {
            try {
                event.register(entry.getKey(), wrap(entry.getKey(), entry.getValue()));
            } catch (IllegalArgumentException e) {
                LOG.warn("Model loader {} is registered by a native mod too; the native one stays", entry.getKey());
            }
        }
    }

    /** After the first {@code ModelRegistryEvent}. */
    public static synchronized void freeze() {
        frozen = true;
    }

    /** {@code RegisterClientReloadListenersEvent}: the loaders registered before it are reload listeners from the first reload on. */
    public static synchronized void registerListeners(RegisterClientReloadListenersEvent event) {
        for (IModelLoader1182<?> loader : LISTENERS_PENDING) event.registerReloadListener(loader);
        LISTENERS_PENDING.clear();
        listenersOpen = false;
    }

    private static IGeometryLoader<Geometry1182> wrap(Identifier id, IModelLoader1182<?> loader) {
        return (json, context) -> {
            // a model the loader names while it reads (ModelLoader.defaultModelGetter()) is resolved by this load's bakery later
            org.kylebeep.legacyconnector.v1_20_1.DeferredUnbakedModel1201.enter();
            try {
                IModelGeometry1182<?> geometry = loader.read(context, json);
                return geometry != null ? new Geometry1182(geometry) : Geometry1182.EMPTY;
            } catch (Throwable t) {
                if (LOGGED_FAILURES.add(id + ":read:" + t.getClass().getName())) {
                    LOG.error("Legacy model loader {} failed while reading geometry; using empty fallback so resource reload can finish", id, t);
                }
                return Geometry1182.EMPTY;
            } finally {
                org.kylebeep.legacyconnector.v1_20_1.DeferredUnbakedModel1201.exit();
            }
        };
    }

    /** A loader registered after NeoForge built its table (a mod registering in {@code ModelRegistryEvent}): added to the table of this reload. */
    private static void addToBuiltTable(Identifier id, IModelLoader1182<?> loader, boolean replace) {
        try {
            Field field = GeometryLoaderManager.class.getDeclaredField("LOADERS");
            field.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<Identifier, IGeometryLoader<?>> built = (Map<Identifier, IGeometryLoader<?>>) field.get(null);
            if (built == null || built.containsKey(id) && !replace) return;
            Map<Identifier, IGeometryLoader<?>> copy = new LinkedHashMap<>(built);
            copy.put(id, wrap(id, loader));
            field.set(null, com.google.common.collect.ImmutableMap.copyOf(copy));
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.debug("Could not add model loader {} to the table of this reload ({}); it is registered from the next reload on", id, e.toString());
        }
    }

    /** Forge 1.16.5 / 1.18.2's {@code ModelLoaderRegistry.LoaderException}. */
    public static class LoaderException extends JsonParseException {
        public LoaderException(String message) {
            super(message);
        }

        public LoaderException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /**
     * Forge 1.16.5 / 1.18.2's {@code ModelLoaderRegistry.VanillaProxy} (Forge 41+: {@code ElementsModel}):
     * wraps vanilla JSON {@link BlockElement}s as an {@link ISimpleModelGeometry1182}.
     */
    public static class VanillaProxy implements ISimpleModelGeometry1182<VanillaProxy> {
        private final List<BlockElement> elements;

        public VanillaProxy(List<BlockElement> list) {
            this.elements = list;
        }

        @Override
        public void addQuads(IModelConfiguration1182 owner, IModelBuilder<?> modelBuilder, ModelBakery bakery,
                Function<SpriteId, TextureAtlasSprite> spriteGetter, ModelState modelTransform, Identifier modelLocation) {
            for (BlockElement blockPart : elements) {
                for (Map.Entry<Direction, BlockElementFace> entry : blockPart.faces.entrySet()) {
                    Direction direction = entry.getKey();
                    BlockElementFace blockPartFace = entry.getValue();
                    TextureAtlasSprite sprite = spriteGetter.apply(owner.resolveTexture(blockPartFace.texture()));
                    BakedQuad quad = BlockModel.bakeFace(blockPart, blockPartFace, sprite, direction, modelTransform);
                    if (blockPartFace.cullForDirection() == null) {
                        modelBuilder.addUnculledFace(quad);
                    } else {
                        modelBuilder.addCulledFace(modelTransform.getRotation().rotateTransform(blockPartFace.cullForDirection()), quad);
                    }
                }
            }
        }

        @Override
        public Collection<SpriteId> getTextures(IModelConfiguration1182 owner, Function<Identifier, UnbakedModel> modelGetter,
                Set<Pair<String, String>> missingTextureErrors) {
            Set<SpriteId> textures = new HashSet<>();
            for (BlockElement part : elements) {
                for (BlockElementFace face : part.faces.values()) {
                    SpriteId texture = owner.resolveTexture(face.texture());
                    if (Objects.equals(texture.texture(), MissingTextureAtlasSprite.getLocation())) {
                        missingTextureErrors.add(Pair.of(face.texture(), owner.getModelName()));
                    }
                    textures.add(texture);
                }
            }
            return textures;
        }

        public static class Loader implements IModelLoader1182<VanillaProxy> {
            public static final Loader INSTANCE = new Loader();

            private Loader() {}

            @Override
            public VanillaProxy read(JsonDeserializationContext deserializationContext, JsonObject modelContents) {
                List<BlockElement> list = getModelElements(deserializationContext, modelContents);
                return new VanillaProxy(list);
            }

            private List<BlockElement> getModelElements(JsonDeserializationContext deserializationContext, JsonObject object) {
                List<BlockElement> list = new ArrayList<>();
                if (object.has("elements")) {
                    for (JsonElement element : GsonHelper.getAsJsonArray(object, "elements")) {
                        list.add(deserializationContext.deserialize(element, BlockElement.class));
                    }
                }
                return list;
            }
        }
    }
}
