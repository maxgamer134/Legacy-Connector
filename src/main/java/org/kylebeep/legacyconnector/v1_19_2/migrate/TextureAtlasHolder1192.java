package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.renderer.texture.atlas.SpriteResourceLoader;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * {@code TextureAtlasHolder} of Minecraft 1.16 to 1.19.2 (mc-classes.tsv renames it to this class for those jars): a mod's own texture atlas, whose
 * subclass lists the sprites ({@link #getResourcesToLoad}) under a texture folder ({@code prefix}). 1.19.3's holder stitches what an atlas definition
 * file ({@code atlases/*.json}) names and its reload is final, so a 1.19.2 subclass's sprites never reached its atlas. This is the 1.19.2 holder on the
 * 1.21.1 sprite loader: a reload listener that loads {@code textures/<prefix>/<path>.png} of every listed sprite (with the missing sprite), stitches
 * them off the game thread ({@link #prepare}) and uploads the atlas on it ({@link #apply}); a subclass that overrides either keeps doing so.
 */
public abstract class TextureAtlasHolder1192 extends SimplePreparableReloadListener<SpriteLoader.Preparations> implements AutoCloseable {
    protected final TextureAtlas textureAtlas;
    private final String prefix;

    public TextureAtlasHolder1192(TextureManager textureManager, Identifier textureAtlasLocation, String prefix) {
        this.prefix = prefix;
        this.textureAtlas = new TextureAtlas(textureAtlasLocation);
        textureManager.register(this.textureAtlas.location(), this.textureAtlas);
    }

    /** The sprites of the atlas, without the prefix (1.19.2: abstract). */
    protected abstract Stream<Identifier> getResourcesToLoad();

    /** The sprite of a location listed by {@link #getResourcesToLoad} (the missing sprite when it is not on the atlas). */
    protected TextureAtlasSprite getSprite(Identifier location) {
        return this.textureAtlas.getSprite(this.resolveLocation(location));
    }

    private Identifier resolveLocation(Identifier location) {
        return Identifier.fromNamespaceAndPath(location.getNamespace(), this.prefix + "/" + location.getPath());
    }

    @Override
    protected SpriteLoader.Preparations prepare(ResourceManager resourceManager, ProfilerFiller profiler) {
        profiler.startTick();
        profiler.push("stitching");
        Set<Identifier> names = new LinkedHashSet<>();
        this.getResourcesToLoad().map(this::resolveLocation).forEach(names::add);
        SpriteResourceLoader loader = SpriteResourceLoader.create(SpriteLoader.DEFAULT_METADATA_SECTIONS);
        List<SpriteContents> contents = new ArrayList<>(names.size() + 1);
        contents.add(MissingTextureAtlasSprite.create());
        for (Identifier name : names) {
            Optional<Resource> resource = resourceManager.getResource(SpriteSource.TEXTURE_ID_CONVERTER.idToFile(name));
            if (resource.isEmpty()) continue; // 1.19.2 logged the missing file and left the sprite out: it answers the missing sprite
            SpriteContents sprite = loader.loadSprite(name, resource.get());
            if (sprite != null) contents.add(sprite);
        }
        SpriteLoader.Preparations preparations = SpriteLoader.create(this.textureAtlas).stitch(contents, 0, Runnable::run);
        preparations.readyForUpload().join();
        profiler.pop();
        profiler.endTick();
        return preparations;
    }

    @Override
    protected void apply(SpriteLoader.Preparations preparations, ResourceManager resourceManager, ProfilerFiller profiler) {
        profiler.startTick();
        profiler.push("upload");
        this.textureAtlas.upload(preparations);
        profiler.pop();
        profiler.endTick();
    }

    @Override
    public void close() {
        this.textureAtlas.clearTextureData();
    }
}
