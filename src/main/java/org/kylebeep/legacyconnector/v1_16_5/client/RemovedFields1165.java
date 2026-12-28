package org.kylebeep.legacyconnector.v1_16_5.client;

import java.lang.reflect.Field;
import java.util.AbstractList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.rendertype.RenderType;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverrides;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.sprite.SpriteId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client fields of Minecraft 1.16.5 that 1.17 to 1.21.1 removed, which Forge 1.16 mods read directly or through mixin accessors (the A1 rows of
 * {@code mc-fields.tsv} and {@code mc-calls.tsv} give both to these helpers). Each answers with the 1.21.1 counterpart of what the field held.
 */
public final class RemovedFields1165 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector");

    private RemovedFields1165() {}

    // ------------------------------------------------------------------ TheEndPortalRenderer.RENDER_TYPES

    /** 1.16 drew the end portal in 16 passes, one render type per pass; 1.17+ draws all layers in one shader pass of {@code net.minecraft.client.renderer.rendertype.RenderTypes.endPortal()}. */
    private static final int END_PORTAL_PASSES = 16;
    private static List<RenderType> endPortalLayers;

    /**
     * {@code TheEndPortalRenderer.RENDER_TYPES}: 16 entries (mods index them by pass, as the 1.16 renderer did), all the 1.21.1 end portal type, so a
     * renderer that draws pass {@code j} with entry {@code j} draws the modern portal effect; later passes repeat it over the same faces.
     */
    public static List<RenderType> endPortalLayers() {
        List<RenderType> layers = endPortalLayers;
        if (layers == null) endPortalLayers = layers = Collections.nCopies(END_PORTAL_PASSES, net.minecraft.client.renderer.rendertype.RenderTypes.endPortal());
        return layers;
    }

    // ------------------------------------------------------------------ ModelBakery.UNREFERENCED_TEXTURES

    private static final Set<SpriteId> UNREFERENCED_TEXTURES = ConcurrentHashMap.newKeySet();
    /** The atlas definitions of vanilla's atlases ({@code textures/atlas/<name>.png} reads {@code atlases/<name>.json}) a material can name. */
    private static final java.util.List<net.minecraft.resources.Identifier> ATLAS_DEFINITIONS = java.util.stream.Stream.of("blocks",
            "banner_patterns", "beds", "chests", "shield_patterns", "signs", "shulker_boxes", "particles", "paintings", "mob_effects")
            .map(net.minecraft.resources.Identifier::withDefaultNamespace).toList();

    /**
     * {@code ModelBakery.UNREFERENCED_TEXTURES}: the materials no model names that 1.16 stitched anyway. Mods add theirs to it, mostly from
     * {@code ModelRegistryEvent} (through a mixin accessor of the static set), which a resource reload posts after the generated pack was built and
     * before the atlases read their definitions: so the textures join their atlas definition when the atlas loads ({@link #installAtlasSprites}),
     * on the first resource load already.
     */
    public static Set<SpriteId> unreferencedTextures() {
        return UNREFERENCED_TEXTURES;
    }

    /** Called once while the 1.16.5 client layer installs (before the first resource load). */
    public static void installAtlasSprites() {
        org.kylebeep.legacyconnector.core.pack.GeneratedPack.addLateAtlasSprites(ATLAS_DEFINITIONS, definition -> {
            java.util.List<net.minecraft.resources.Identifier> out = new java.util.ArrayList<>();
            for (SpriteId m : UNREFERENCED_TEXTURES) {
                if (definition.equals(atlasDefinition(m.atlasLocation()))) out.add(m.texture());
            }
            return out;
        });
    }

    /** {@code minecraft:textures/atlas/blocks.png} -> {@code minecraft:blocks}; null for a texture that is not an atlas of that form. */
    static net.minecraft.resources.Identifier atlasDefinition(net.minecraft.resources.Identifier atlas) {
        String path = atlas.getPath();
        if (!path.startsWith("textures/atlas/") || !path.endsWith(".png")) return null;
        return net.minecraft.resources.Identifier.fromNamespaceAndPath(atlas.getNamespace(), path.substring("textures/atlas/".length(), path.length() - 4));
    }

    // ------------------------------------------------------------------ SkullTileEntityRenderer.MODEL_BY_TYPE

    private static net.minecraft.client.model.geom.EntityModelSet skullModelSet;
    private static java.util.Map<net.minecraft.world.level.block.SkullBlock.Type, net.minecraft.client.model.object.skull.SkullModelBase> skullModels;

    /**
     * {@code SkullTileEntityRenderer.MODEL_BY_TYPE}: 1.16's one static map of head models; since 1.17 each renderer builds its own from the entity model
     * set ({@code SkullBlockRenderer.createSkullRenderers}, the instance field {@code modelByType} the stage renames it to). The same models, built once
     * per model set: a mod drawing a head with the player head model gets the 1.21.1 one.
     */
    public static synchronized java.util.Map<net.minecraft.world.level.block.SkullBlock.Type, net.minecraft.client.model.object.skull.SkullModelBase> skullModels() {
        // mods fill their own head maps from this during client setup, before the game's model set is loaded: the layer's early set then
        var set = org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165.entityModels();
        if (skullModels == null || set != skullModelSet) {
            skullModels = new java.util.HashMap<>(net.minecraft.client.renderer.blockentity.SkullBlockRenderer.createSkullRenderers(set));
            skullModelSet = set;
        }
        return skullModels;
    }

    // ------------------------------------------------------------------ ItemOverrides.overrides / overrideModels filled by a subclass

    private static final Field PROPERTIES = field(ItemOverrides.class, "properties");
    private static final Map<ItemOverrides, Built> BUILT = Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /**
     * The 1.16 lists of an {@code ItemOverrides} subclass that fills them itself (its constructor calls the empty super constructor, then adds each
     * {@code ItemOverride} to {@code overrides} and its baked model to {@code overrideModels}, which it assigns). 1.21.1 resolves through the arrays
     * {@code overrides} (BakedOverride) and {@code properties}; every change to the lists rebuilds them as 1.21.1's constructor does (same list order:
     * 1.16 and 1.21.1 both kept the overrides reversed from the model file, and resolve the first match).
     */
    private static final class Built {
        final ItemOverrides owner;
        final List<legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverride> overrides = new java.util.ArrayList<>();
        List<BakedModel> models;
        final List<legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverride> liveOverrides;
        final List<BakedModel> liveModels;

        Built(ItemOverrides owner) {
            this.owner = owner;
            this.liveOverrides = live(overrides);
            this.liveModels = new AbstractList<>() {
                @Override public BakedModel get(int i) { return models.get(i); }
                @Override public int size() { return models == null ? 0 : models.size(); }
                @Override public BakedModel set(int i, BakedModel m) { BakedModel old = models.set(i, m); rebuild(); return old; }
                @Override public void add(int i, BakedModel m) { models.add(i, m); rebuild(); }
                @Override public BakedModel remove(int i) { BakedModel old = models.remove(i); rebuild(); return old; }
            };
        }

        private <E> List<E> live(List<E> backing) {
            return new AbstractList<>() {
                @Override public E get(int i) { return backing.get(i); }
                @Override public int size() { return backing.size(); }
                @Override public E set(int i, E e) { E old = backing.set(i, e); rebuild(); return old; }
                @Override public void add(int i, E e) { backing.add(i, e); rebuild(); }
                @Override public E remove(int i) { E old = backing.remove(i); rebuild(); return old; }
            };
        }

        /** Writes the 1.21.1 arrays from the pairs both lists hold (an override without its model yet waits for it). */
        synchronized void rebuild() {
            int n = models == null ? 0 : Math.min(overrides.size(), models.size());
            it.unimi.dsi.fastutil.objects.Object2IntMap<net.minecraft.resources.Identifier> index = new it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenHashMap<>();
            Object baked = java.lang.reflect.Array.newInstance(ItemOverrides.BakedOverride.class, n);
            try {
                for (int i = 0; i < n; i++) {
                    List<legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverride.Predicate> predicates = overrides.get(i).getPredicates().toList();
                    Object matchers = java.lang.reflect.Array.newInstance(MATCHER, predicates.size());
                    for (int j = 0; j < predicates.size(); j++) {
                        var p = predicates.get(j);
                        int k = index.computeIfAbsent(p.getProperty(), x -> index.size());
                        java.lang.reflect.Array.set(matchers, j, MATCHER_NEW.newInstance(k, p.getValue()));
                    }
                    java.lang.reflect.Array.set(baked, i, BAKED_NEW.newInstance(matchers, models.get(i)));
                }
                OVERRIDES.set(owner, baked);
                PROPERTIES.set(owner, index.keySet().toArray(new net.minecraft.resources.Identifier[0]));
            } catch (ReflectiveOperationException | RuntimeException e) {
                LOG.warn("1.16.5 stand-in: item overrides of {} not rebuilt ({})", owner.getClass().getName(), e.toString());
            }
        }
    }

    private static final Class<?> MATCHER;
    private static final java.lang.reflect.Constructor<?> MATCHER_NEW;
    private static final java.lang.reflect.Constructor<?> BAKED_NEW;

    static {
        Class<?> matcher = null;
        java.lang.reflect.Constructor<?> matcherNew = null, bakedNew = null;
        try {
            matcher = Class.forName("net.minecraft.client.renderer.block.model.ItemOverrides$PropertyMatcher", false, ItemOverrides.class.getClassLoader());
            matcherNew = matcher.getDeclaredConstructor(int.class, float.class);
            matcherNew.setAccessible(true);
            bakedNew = ItemOverrides.BakedOverride.class.getDeclaredConstructor(matcher.arrayType(), BakedModel.class);
            bakedNew.setAccessible(true);
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("1.16.5 stand-in: no ItemOverrides.PropertyMatcher ({})", e.toString());
        }
        MATCHER = matcher;
        MATCHER_NEW = matcherNew;
        BAKED_NEW = bakedNew;
    }

    /** The overrides 1.21.1 baked an instance from, in 1.16's order (last of the file first), parallel to its baked array. */
    private static final Map<ItemOverrides, List<legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverride>> BAKED_FROM = Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** Called when 1.21.1 has baked an instance from a model file's overrides ({@code ItemOverridesSourceMixin}): it keeps the baked models only. */
    public static void baked(ItemOverrides overrides, List<legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverride> source) {
        if (source != null && !source.isEmpty()) BAKED_FROM.put(overrides, List.copyOf(source).reversed());
    }

    private static Built built(ItemOverrides overrides) {
        synchronized (BUILT) {
            Built b = BUILT.get(overrides);
            if (b != null) return b;
            b = new Built(overrides);
            List<legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverride> source = BAKED_FROM.get(overrides);
            List<BakedModel> models = source == null ? null : new java.util.ArrayList<>(overrideModels(overrides));
            if (source != null && models.size() == source.size()) {
                b.overrides.addAll(source);
                b.models = models;
            }
            BUILT.put(overrides, b);
            return b;
        }
    }

    /**
     * {@code ItemOverrides.overrides} read: a list whose changes rebuild the 1.21.1 arrays. A subclass that fills it itself starts with an empty one; an
     * instance the game baked from a model file has the file's overrides ({@link #baked}).
     */
    public static List<legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverride> overrides(ItemOverrides overrides) {
        return built(overrides).liveOverrides;
    }

    /** {@code ItemOverrides.overrideModels = list} (a subclass's constructor): kept as the models of the overrides, in the same order. */
    public static void setOverrideModels(ItemOverrides overrides, List<BakedModel> models) {
        Built b = built(overrides);
        b.models = models == null ? new java.util.ArrayList<>() : models;
        b.rebuild();
    }

    // ------------------------------------------------------------------ ItemOverrides.overrideModels

    private static final Field OVERRIDES = field(ItemOverrides.class, "overrides");
    private static final Field OVERRIDE_MODEL = field(ItemOverrides.BakedOverride.class, "model");

    /**
     * {@code ItemOverrides.overrideModels}: 1.16 kept the override models in a list parallel to the overrides; 1.21.1 keeps each in its
     * {@code BakedOverride}. A view of those models: {@code set(i, model)} (a mod wrapping the override models) replaces the model of override {@code i}.
     */
    public static List<BakedModel> overrideModels(ItemOverrides overrides) {
        Built built = BUILT.get(overrides);
        if (built != null && built.models != null) return built.liveModels;
        Object[] baked = read(OVERRIDES, overrides) instanceof Object[] a ? a : new Object[0];
        return new AbstractList<>() {
            @Override
            public BakedModel get(int i) {
                return (BakedModel) read(OVERRIDE_MODEL, baked[i]);
            }

            @Override
            public BakedModel set(int i, BakedModel model) {
                BakedModel old = get(i);
                try {
                    OVERRIDE_MODEL.set(baked[i], model);
                } catch (ReflectiveOperationException | RuntimeException e) {
                    throw new UnsupportedOperationException("override model " + i + " cannot be replaced: " + e);
                }
                return old;
            }

            @Override
            public int size() {
                return baked.length;
            }
        };
    }

    // ------------------------------------------------------------------ ModelBakery.STATIC_DEFINITIONS

    private static volatile Map<net.minecraft.resources.Identifier, net.minecraft.world.level.block.state.StateDefinition<net.minecraft.world.level.block.Block,
            net.minecraft.world.level.block.state.BlockState>> STATIC_DEFINITIONS = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * {@code ModelBakery.STATIC_DEFINITIONS = map}: mods replaced 1.16's immutable map with a mutable copy before adding their own entries; later reads
     * answer the map they put, as in 1.16.
     */
    public static void setStaticDefinitions(Map<net.minecraft.resources.Identifier, net.minecraft.world.level.block.state.StateDefinition<
            net.minecraft.world.level.block.Block, net.minecraft.world.level.block.state.BlockState>> map) {
        STATIC_DEFINITIONS = map;
    }

    /**
     * 1.16's mutable {@code ModelBakery.STATIC_DEFINITIONS} (state definitions of model locations without a block, the item frame's; mods added their
     * own). 1.21.1 keeps an immutable map private in {@code BlockStateModelLoader}: what mods put here is kept here and loaded after the
     * game's own ones ({@link StaticDefinitions1165}).
     */
    public static Map<net.minecraft.resources.Identifier, net.minecraft.world.level.block.state.StateDefinition<net.minecraft.world.level.block.Block,
            net.minecraft.world.level.block.state.BlockState>> staticDefinitions() {
        return STATIC_DEFINITIONS;
    }

    private static Object read(Field f, Object owner) {
        if (f == null || owner == null) return null;
        try {
            return f.get(owner);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static Field field(Class<?> owner, String name) {
        try {
            Field f = owner.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("1.16.5 stand-in: no field {}.{} ({})", owner.getSimpleName(), name, e.toString());
            return null;
        }
    }
}
