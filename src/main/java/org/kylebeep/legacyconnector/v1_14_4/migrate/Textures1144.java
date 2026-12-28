package org.kylebeep.legacyconnector.v1_14_4.migrate;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.datafixers.util.Either;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceMetadata;
import org.kylebeep.legacyconnector.v1_20_1.migrate.BakeTextures;

/** Atlas, sprite and JSON model members of 1.14 (forward/1.14.4/mc-calls.tsv). */
public final class Textures1144 {
    private Textures1144() {}

    /**
     * {@code atlas.getBasePath()}: the folder an atlas took its files from, {@code textures} for the blocks atlas only. Stitch handlers ask it to tell
     * that atlas from the others.
     */
    public static String getBasePath(TextureAtlas atlas) {
        return basePath(atlas.location().getPath());
    }

    static String basePath(String location) {
        String name = location.substring(location.lastIndexOf('/') + 1);
        if (name.endsWith(".png")) name = name.substring(0, name.length() - 4);
        return switch (name) {
            case "blocks" -> "textures";
            case "particles" -> "textures/particle";
            case "paintings" -> "textures/painting";
            case "mob_effects" -> "textures/mob_effect";
            default -> "textures/" + name;
        };
    }

    /** {@code MissingTextureAtlasSprite.newInstance()}: the blocks atlas' missing sprite, one of its own before that atlas is there. */
    public static TextureAtlasSprite missingSprite() {
        TextureAtlas atlas = net.minecraft.client.Minecraft.getInstance().getModelManager() == null ? null
                : net.minecraft.client.Minecraft.getInstance().getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS);
        if (atlas != null) {
            try {
                return BakeTextures.atlasSprite(atlas, MissingTextureAtlasSprite.getLocation());
            } catch (IllegalStateException e) {
                // the atlas is not stitched yet
            }
        }
        return new TextureAtlasSprite(TextureAtlas.LOCATION_BLOCKS, MissingTextureAtlasSprite.create(), 16, 16, 0, 0) {};
    }

    // ------------------------------------------------------------------ new TextureAtlasSprite(name, width, height): a sprite of a mod's own, alone on its sheet

    public static Identifier blocks() {
        return TextureAtlas.LOCATION_BLOCKS;
    }

    public static SpriteContents contents(Identifier name, int width, int height) {
        return new SpriteContents(name, new FrameSize(width, height), new NativeImage(width, height, true), ResourceMetadata.EMPTY);
    }

    public static int zero() {
        return 0;
    }

    // ------------------------------------------------------------------ BlockModel: texture names were strings, the light a flag

    /** The {@code textures} a 1.14 mod gives a {@code BlockModel}, as the materials and references the game keeps. */
    @SuppressWarnings("unchecked")
    public static Map<String, Either<Material, String>> textures(Map<String, ?> names) {
        Map<String, Either<Material, String>> out = new HashMap<>();
        names.forEach((key, name) -> out.put(key, name instanceof String s ? TextureNames1144.value(s) : (Either<Material, String>) name));
        return out;
    }

    public static Map<String, String> textureMap(BlockModel model) {
        return new TextureNames1144(model.textureMap);
    }

    public static BlockModel.GuiLight guiLight(boolean gui3d) {
        return gui3d ? BlockModel.GuiLight.SIDE : BlockModel.GuiLight.FRONT;
    }

    public static boolean isGui3d(BlockModel model) {
        return model.getGuiLight().lightLikeBlock();
    }

    /** {@code sprite.init(atlasWidth, atlasHeight, x, y)}: where on the texture the sprite lies. */
    public static void init(net.minecraft.client.renderer.texture.TextureAtlasSprite sprite, int atlasWidth, int atlasHeight, int x, int y) {
        sprite.u0 = x / (float) atlasWidth;
        sprite.u1 = (x + sprite.contents().width()) / (float) atlasWidth;
        sprite.v0 = y / (float) atlasHeight;
        sprite.v1 = (y + sprite.contents().height()) / (float) atlasHeight;
    }
}
