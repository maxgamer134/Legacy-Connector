package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.function.Function;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.Material;
import net.neoforged.neoforge.client.event.ModelEvent;

/**
 * The sprites of the model bake a legacy handler of {@code ModelEvent.ModifyBakingResult} runs in. Forge 36 (1.16) posted its model bake event after
 * the atlases were stitched and installed, so mods wrapping models there looked sprites up with {@code material.sprite()}; since 1.19.3 the event
 * comes before the model manager has its new atlases ("atlas is not initialized"). While such a handler runs, a 1.16 mod's {@code sprite()}
 * ({@code Models1165.sprite}) answers from the bake's own texture getter, the stitched atlases the baked models use.
 */
public final class BakeTextures {
    private static final ThreadLocal<Function<Material, TextureAtlasSprite>> CURRENT = new ThreadLocal<>();

    private static final ThreadLocal<net.minecraft.client.resources.model.ModelBakery> BAKERY = new ThreadLocal<>();

    private BakeTextures() {}

    /** Runs a legacy handler of the bake event (LoadGuard1201 calls this with the event by class name, so common code never loads client classes). */
    public static void during(Object event, Runnable handler) {
        if (event instanceof ModelEvent.BakingCompleted completed) {
            // the atlases are installed by now, only the bakery is missing
            net.minecraft.client.resources.model.ModelBakery outer = BAKERY.get();
            BAKERY.set(completed.getModelBakery());
            try {
                handler.run();
            } finally {
                if (outer == null) BAKERY.remove();
                else BAKERY.set(outer);
            }
            return;
        }
        Function<Material, TextureAtlasSprite> previous = CURRENT.get();
        net.minecraft.client.resources.model.ModelBakery outer = BAKERY.get();
        CURRENT.set(((ModelEvent.ModifyBakingResult) event).getTextureGetter());
        BAKERY.set(((ModelEvent.ModifyBakingResult) event).getModelBakery());
        try {
            handler.run();
        } finally {
            if (previous == null) CURRENT.remove();
            else CURRENT.set(previous);
            if (outer == null) BAKERY.remove();
            else BAKERY.set(outer);
        }
    }

    /** The bakery of the bake whose legacy handler runs on this thread, or null. */
    public static net.minecraft.client.resources.model.ModelBakery bakery() {
        return BAKERY.get();
    }

    /** Runs {@code body} with {@code sprites} as the bake's texture getter ({@link #sprite}). */
    public static <T> T with(Function<Material, TextureAtlasSprite> sprites, java.util.function.Supplier<T> body) {
        Function<Material, TextureAtlasSprite> previous = CURRENT.get();
        CURRENT.set(sprites);
        try {
            return body.get();
        } finally {
            if (previous == null) CURRENT.remove();
            else CURRENT.set(previous);
        }
    }

    /** The sprite of a reload's stitched atlases, the atlas's missing sprite when it has none of that name (1.21.1's own texture getter of the bake). */
    public static TextureAtlasSprite stitched(java.util.Map<net.minecraft.resources.ResourceLocation, net.minecraft.client.resources.model.AtlasSet.StitchResult> atlases,
            Material material) {
        var atlas = atlases.get(material.atlasLocation());
        TextureAtlasSprite sprite = atlas.getSprite(material.texture());
        return sprite != null ? sprite : atlas.missing();
    }

    /** The texture getter of the bake whose legacy handler runs on this thread, or null. */
    public static Function<Material, TextureAtlasSprite> current() {
        return CURRENT.get();
    }

    /** {@code material.sprite()}: the bake's sprite during a bake handler, the installed atlas's otherwise. */
    public static TextureAtlasSprite sprite(Material material) {
        Function<Material, TextureAtlasSprite> getter = CURRENT.get();
        return getter != null ? getter.apply(material) : material.sprite();
    }

    /**
     * {@code atlas.getSprite(name)}: during a bake handler, the bake's sprite of that atlas (IE's wire feedthroughs look their texture up through
     * {@code getModelManager().getAtlas(blocks)} in the bake event, before 1.21.1 installs the atlas); the atlas's own otherwise. A null name is the
     * missing sprite, as 1.16's atlas answered it (a hash map lookup that found nothing; a mod asks for {@code getSprite(null)} to get the missing
     * sprite to compare quads with): 1.21.1's atlas keeps its sprites in an immutable map, which throws on a null key. An atlas that is not stitched yet
     * answers null, as up to 1.20.1 (its sprite map was empty): mods look sprites up in {@code TextureStitchEvent.Pre} (Blood Magic), where 1.21.1
     * throws "Tried to lookup sprite, but atlas is not initialized".
     */
    public static TextureAtlasSprite atlasSprite(net.minecraft.client.renderer.texture.TextureAtlas atlas, net.minecraft.resources.ResourceLocation name) {
        return atlasSprite(atlas.location(), name, atlas::getSprite);
    }

    static TextureAtlasSprite atlasSprite(net.minecraft.resources.ResourceLocation atlas, net.minecraft.resources.ResourceLocation name,
            Function<net.minecraft.resources.ResourceLocation, TextureAtlasSprite> installed) {
        if (name == null) name = net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getLocation();
        Function<Material, TextureAtlasSprite> getter = CURRENT.get();
        if (getter != null) return getter.apply(new Material(atlas, name));
        try {
            return installed.apply(name);
        } catch (IllegalStateException notStitched) {
            return null;
        }
    }

    /** {@code minecraft.getTextureAtlas(atlas)}: during a bake handler, the bake's sprites of that atlas. */
    public static Function<net.minecraft.resources.ResourceLocation, TextureAtlasSprite> textureAtlas(net.minecraft.client.Minecraft minecraft,
            net.minecraft.resources.ResourceLocation atlas) {
        Function<Material, TextureAtlasSprite> getter = CURRENT.get();
        return getter != null ? texture -> getter.apply(new Material(atlas, texture)) : minecraft.getTextureAtlas(atlas);
    }
}
