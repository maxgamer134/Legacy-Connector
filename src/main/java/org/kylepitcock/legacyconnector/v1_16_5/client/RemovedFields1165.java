package org.kylepitcock.legacyconnector.v1_16_5.client;

import java.lang.reflect.Field;
import java.util.AbstractList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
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

    /** 1.16 drew the end portal in 16 passes, one render type per pass; 1.17+ draws all layers in one shader pass of {@code RenderType.endPortal()}. */
    private static final int END_PORTAL_PASSES = 16;
    private static List<RenderType> endPortalLayers;

    /**
     * {@code TheEndPortalRenderer.RENDER_TYPES}: 16 entries (mods index them by pass, as the 1.16 renderer did), all the 1.21.1 end portal type, so a
     * renderer that draws pass {@code j} with entry {@code j} draws the modern portal effect; later passes repeat it over the same faces.
     */
    public static List<RenderType> endPortalLayers() {
        List<RenderType> layers = endPortalLayers;
        if (layers == null) endPortalLayers = layers = Collections.nCopies(END_PORTAL_PASSES, RenderType.endPortal());
        return layers;
    }

    // ------------------------------------------------------------------ ModelBakery.UNREFERENCED_TEXTURES

    private static final Set<Material> UNREFERENCED_TEXTURES = ConcurrentHashMap.newKeySet();
    /** The atlas definitions of vanilla's atlases ({@code textures/atlas/<name>.png} reads {@code atlases/<name>.json}) a material can name. */
    private static final java.util.List<net.minecraft.resources.ResourceLocation> ATLAS_DEFINITIONS = java.util.stream.Stream.of("blocks",
            "banner_patterns", "beds", "chests", "shield_patterns", "signs", "shulker_boxes", "particles", "paintings", "mob_effects")
            .map(net.minecraft.resources.ResourceLocation::withDefaultNamespace).toList();

    /**
     * {@code ModelBakery.UNREFERENCED_TEXTURES}: the materials no model names that 1.16 stitched anyway. Mods add theirs to it, mostly from
     * {@code ModelRegistryEvent} (through a mixin accessor of the static set), which a resource reload posts after the generated pack was built and
     * before the atlases read their definitions: so the textures join their atlas definition when the atlas loads ({@link #installAtlasSprites}),
     * on the first resource load already.
     */
    public static Set<Material> unreferencedTextures() {
        return UNREFERENCED_TEXTURES;
    }

    /** Called once while the 1.16.5 client layer installs (before the first resource load). */
    public static void installAtlasSprites() {
        org.kylepitcock.legacyconnector.core.pack.GeneratedPack.addLateAtlasSprites(ATLAS_DEFINITIONS, definition -> {
            java.util.List<net.minecraft.resources.ResourceLocation> out = new java.util.ArrayList<>();
            for (Material m : UNREFERENCED_TEXTURES) {
                if (definition.equals(atlasDefinition(m.atlasLocation()))) out.add(m.texture());
            }
            return out;
        });
    }

    /** {@code minecraft:textures/atlas/blocks.png} -> {@code minecraft:blocks}; null for a texture that is not an atlas of that form. */
    static net.minecraft.resources.ResourceLocation atlasDefinition(net.minecraft.resources.ResourceLocation atlas) {
        String path = atlas.getPath();
        if (!path.startsWith("textures/atlas/") || !path.endsWith(".png")) return null;
        return net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(atlas.getNamespace(), path.substring("textures/atlas/".length(), path.length() - 4));
    }

    // ------------------------------------------------------------------ SkullTileEntityRenderer.MODEL_BY_TYPE

    private static net.minecraft.client.model.geom.EntityModelSet skullModelSet;
    private static java.util.Map<net.minecraft.world.level.block.SkullBlock.Type, net.minecraft.client.model.SkullModelBase> skullModels;

    /**
     * {@code SkullTileEntityRenderer.MODEL_BY_TYPE}: 1.16's one static map of head models; since 1.17 each renderer builds its own from the entity model
     * set ({@code SkullBlockRenderer.createSkullRenderers}, the instance field {@code modelByType} the stage renames it to). The same models, built once
     * per model set: a mod drawing a head with the player head model gets the 1.21.1 one.
     */
    public static synchronized java.util.Map<net.minecraft.world.level.block.SkullBlock.Type, net.minecraft.client.model.SkullModelBase> skullModels() {
        var set = net.minecraft.client.Minecraft.getInstance().getEntityModels();
        if (skullModels == null || set != skullModelSet) {
            skullModels = new java.util.HashMap<>(net.minecraft.client.renderer.blockentity.SkullBlockRenderer.createSkullRenderers(set));
            skullModelSet = set;
        }
        return skullModels;
    }

    // ------------------------------------------------------------------ ItemOverrides.overrideModels

    private static final Field OVERRIDES = field(ItemOverrides.class, "overrides");
    private static final Field OVERRIDE_MODEL = field(ItemOverrides.BakedOverride.class, "model");

    /**
     * {@code ItemOverrides.overrideModels}: 1.16 kept the override models in a list parallel to the overrides; 1.21.1 keeps each in its
     * {@code BakedOverride}. A view of those models: {@code set(i, model)} (a mod wrapping the override models) replaces the model of override {@code i}.
     */
    public static List<BakedModel> overrideModels(ItemOverrides overrides) {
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

    private static final Map<net.minecraft.resources.ResourceLocation, net.minecraft.world.level.block.state.StateDefinition<net.minecraft.world.level.block.Block,
            net.minecraft.world.level.block.state.BlockState>> STATIC_DEFINITIONS = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * 1.16's mutable {@code ModelBakery.STATIC_DEFINITIONS} (state definitions of model locations without a block, the item frame's; mods added their
     * own). 1.21.1 keeps an immutable map private in {@code BlockStateModelLoader} and offers no hook: what mods put here is kept and not loaded (the
     * blockstate files of those locations are not read; counted as a loss on the 1.16.5 page).
     */
    public static Map<net.minecraft.resources.ResourceLocation, net.minecraft.world.level.block.state.StateDefinition<net.minecraft.world.level.block.Block,
            net.minecraft.world.level.block.state.BlockState>> staticDefinitions() {
        return STATIC_DEFINITIONS;
    }

    // ------------------------------------------------------------------ ModelRenderer.cubeList

    private static final Field PART_CUBES = field(net.minecraft.client.model.geom.ModelPart.class, "cubes");

    /**
     * {@code ModelPart.cubes}: a mutable {@code ObjectList} in 1.16 (mods emptied the parts of a model they built on, an armor model clearing the
     * humanoid's boxes before adding its own); a {@code List}, immutable when baked from a layer definition, since 1.17. The part's list becomes a mutable
     * fastutil list (once) and is returned live, so changes reach what the part draws.
     */
    public static synchronized it.unimi.dsi.fastutil.objects.ObjectList<net.minecraft.client.model.geom.ModelPart.Cube> partCubes(net.minecraft.client.model.geom.ModelPart part) {
        Object current = read(PART_CUBES, part);
        if (current instanceof it.unimi.dsi.fastutil.objects.ObjectList<?> list) {
            @SuppressWarnings("unchecked")
            var cubes = (it.unimi.dsi.fastutil.objects.ObjectList<net.minecraft.client.model.geom.ModelPart.Cube>) list;
            return cubes;
        }
        @SuppressWarnings("unchecked")
        var cubes = new it.unimi.dsi.fastutil.objects.ObjectArrayList<net.minecraft.client.model.geom.ModelPart.Cube>(
                current instanceof List<?> l ? (List<net.minecraft.client.model.geom.ModelPart.Cube>) l : List.of());
        try {
            if (PART_CUBES != null && part != null) PART_CUBES.set(part, cubes);
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.warn("1.16.5 stand-in: the cubes of a model part cannot be replaced ({}); changes to them are not drawn", e.toString());
        }
        return cubes;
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
