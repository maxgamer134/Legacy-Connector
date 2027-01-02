package legacyconnector.v1_12_2.net.minecraft.client.renderer.texture;

import com.google.common.collect.Lists;
import com.google.common.collect.Maps;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import org.kylebeep.legacyconnector.client.OwnSpriteUploads;
import org.kylebeep.legacyconnector.v1_12_2.client.Sprites1122;

/**
 * The 1.12.2 block atlas as legacy code sees it: a registry of sprites by name. The modern block atlas does the stitching
 * (registered sprites become atlas sources, see {@link Sprites1122}); after it is built every sprite held here is synchronized with
 * its modern counterpart. Binding {@link #LOCATION_BLOCKS_TEXTURE} binds the modern block atlas.
 * <p>
 * A map a mod made over a folder of its own ({@code new TextureMap("textures/gates", ...)}) is none of that: its sprite names are
 * files of that folder and it stitches them into a GL texture of its own, as 1.12.2 did ({@link #mcc$own}).
 */
@net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
public class TextureMap extends AbstractTexture implements ITickableTextureObject {
    public static final ResourceLocation LOCATION_MISSING_TEXTURE = new ResourceLocation("missingno");
    public static final ResourceLocation LOCATION_BLOCKS_TEXTURE = new ResourceLocation("textures/atlas/blocks.png");
    private static TextureMap blocks;

    protected final List<TextureAtlasSprite> listAnimatedSprites = Lists.newArrayList();
    protected final Map<String, TextureAtlasSprite> mapRegisteredSprites = Maps.newHashMap();
    /** Sprite objects a later registration under the same name replaced; legacy code may still hold them, so they are placed too. */
    private final java.util.List<TextureAtlasSprite> superseded = new java.util.ArrayList<>();
    private boolean registeringSprites;
    protected final Map<String, TextureAtlasSprite> mapUploadedSprites = Maps.newHashMap();
    protected final String basePath;
    protected final ITextureMapPopulator iTextureMapPopulator;
    protected int mipmapLevels;
    protected final TextureAtlasSprite missingImage = new TextureAtlasSprite("missingno");

    public TextureMap(String basePathIn) {
        this(basePathIn, null);
    }

    public TextureMap(String basePathIn, boolean skipFirst) {
        this(basePathIn, null, skipFirst);
    }

    public TextureMap(String basePathIn, ITextureMapPopulator iconCreatorIn) {
        this(basePathIn, iconCreatorIn, false);
    }

    /** A map over the block atlas, not one a mod stitches itself. Takes any object: the texture manager must verify without this class. */
    public static boolean mcc$isBlocks(Object texture) {
        return texture instanceof TextureMap map && !map.mcc$own();
    }

    public TextureMap(String basePathIn, ITextureMapPopulator iconCreatorIn, boolean skipFirst) {
        basePath = basePathIn;
        iTextureMapPopulator = iconCreatorIn;
        if (mcc$own()) missingImage.mcc$standalone();
    }

    /**
     * Whether this is a mod's own atlas: over another folder than {@code textures/}. Maps over {@code textures/} itself name their
     * sprites as the block atlas does (JEI's icon map), and are the modern block atlas.
     */
    public boolean mcc$own() {
        return basePath != null && !basePath.equals("textures") && !basePath.equals("textures/");
    }

    /** The block atlas (Minecraft.getTextureMapBlocks()). */
    public static synchronized TextureMap mcc$blocks() {
        if (blocks == null) blocks = new TextureMap("textures");
        return blocks;
    }

    protected void initMissingImage() {
        if (!mcc$own()) {
            missingImage.mcc$sync(Sprites1122.sprite("missingno"));
            return;
        }
        int[] pixels = new int[256];
        for (int i = 0; i < 256; i++) pixels[i] = (i % 16 < 8) == (i < 128) ? 0xFFF800F8 : 0xFF000000;
        missingImage.setIconWidth(16);
        missingImage.setIconHeight(16);
        missingImage.clearFramesTextureData();
        missingImage.setFramesTextureData(Lists.newArrayList(new int[][][] {new int[][] {pixels}}));
    }

    /** The block atlas is loaded by the game: for it, legacy code that asks to load the map only gets its populator run. */
    @Override
    public void loadTexture(IResourceManager resourceManager) throws IOException {
        if (iTextureMapPopulator != null) loadSprites(resourceManager, iTextureMapPopulator);
    }

    public void loadSprites(IResourceManager resourceManager, ITextureMapPopulator iconCreatorIn) {
        mapRegisteredSprites.clear();
        superseded.clear();
        iconCreatorIn.registerSprites(this);
        initMissingImage();
        if (mcc$own()) {
            deleteGlTexture();
            loadTextureAtlas(resourceManager);
        }
    }

    public void loadTextureAtlas(IResourceManager resourceManager) {
        if (mcc$own()) {
            mcc$stitchOwn(resourceManager);
        } else {
            mcc$synchronize();
        }
    }

    /** 1.12.2's stitching of the registered sprites into this map's own GL texture. */
    private void mcc$stitchOwn(IResourceManager resourceManager) {
        int max = com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread() ? com.mojang.blaze3d.systems.RenderSystem.maxSupportedTextureSize() : 8192;
        Stitcher stitcher = new Stitcher(max, max, 0, mipmapLevels);
        mapUploadedSprites.clear();
        listAnimatedSprites.clear();
        for (TextureAtlasSprite sprite : mcc$registeredSprites()) {
            ResourceLocation file = getResourceLocation(sprite);
            if (sprite.hasCustomLoader(resourceManager, file)) {
                if (!sprite.load(resourceManager, file, l -> mapRegisteredSprites.get(l.toString()))) stitcher.addSprite(sprite);
            } else if (generateMipmaps(resourceManager, sprite)) {
                stitcher.addSprite(sprite);
            }
        }
        if (missingImage.getIconWidth() == 0) initMissingImage(); // a map a mod stitches without a populator
        missingImage.generateMipmaps(mipmapLevels);
        stitcher.addSprite(missingImage);
        stitcher.doStitch();
        TextureUtil.allocateTextureImpl(getGlTextureId(), mipmapLevels, stitcher.getCurrentWidth(), stitcher.getCurrentHeight());
        Map<String, TextureAtlasSprite> left = Maps.newHashMap(mapRegisteredSprites);
        for (TextureAtlasSprite sprite : stitcher.getStichSlots()) {
            String name = sprite.getIconName();
            left.remove(name);
            mapUploadedSprites.put(name, sprite);
            int[][] first = sprite.getFrameTextureData(0);
            if (first != null) TextureUtil.uploadTextureMipmap(first, sprite.getIconWidth(), sprite.getIconHeight(), sprite.getOriginX(), sprite.getOriginY(), false, false);
            if (sprite != missingImage && sprite.hasAnimationMetadata()) listAnimatedSprites.add(sprite);
        }
        for (TextureAtlasSprite sprite : left.values()) sprite.copyFrom(missingImage); // what could not be read shows the missing picture
    }

    /** Reads a sprite's frames from its file and makes their mipmaps; false when the file cannot be read (the sprite is left out of the atlas). */
    public boolean generateMipmaps(IResourceManager resourceManager, TextureAtlasSprite sprite) {
        ResourceLocation file = getResourceLocation(sprite);
        try (legacyconnector.v1_12_2.net.minecraft.client.resources.IResource resource = resourceManager.getResource(file)) {
            sprite.loadSprite(PngSizeInfo.makeFromResource(resourceManager.getResource(file)), resource.getMetadata("animation") != null);
            sprite.loadSpriteFrames(resource, mipmapLevels + 1);
        } catch (IOException | RuntimeException e) {
            org.apache.logging.log4j.LogManager.getLogger().error("Unable to load sprite {} of the atlas {}: {}", file, basePath, e.toString());
            return false;
        }
        sprite.generateMipmaps(mipmapLevels);
        return true;
    }

    public ResourceLocation getResourceLocation(ResourceLocation location, int level) {
        return level == 0 ? new ResourceLocation(location.getNamespace(), String.format("%s/%s%s", basePath, location.getPath(), ".png"))
                : new ResourceLocation(location.getNamespace(), String.format("%s/mipmaps/%s.%d%s", basePath, location.getPath(), level, ".png"));
    }

    public ResourceLocation getResourceLocation(TextureAtlasSprite sprite) {
        return getResourceLocation(new ResourceLocation(sprite.getIconName()), 0);
    }

    private static boolean mcc$isMissing(net.minecraft.client.renderer.texture.TextureAtlasSprite modern) {
        return modern != null && modern.contents().name().equals(net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getLocation());
    }

    /** The one missing sprite, placed where {@code modern} is: mods compare with {@link #getMissingSprite} by identity. */
    private synchronized TextureAtlasSprite mcc$missing(net.minecraft.client.renderer.texture.TextureAtlasSprite modern) {
        if (missingImage.mcc$modernIfSynced() != modern) missingImage.mcc$sync(modern);
        return missingImage;
    }

    /**
     * The sprite of a name: the registered one, or one made on demand showing the modern sprite of that name. A name the atlas does not have
     * gives the one missing sprite, as in 1.12.2; before there is an atlas nobody can tell, and the sprite finds its place later. A map a mod made
     * for itself has only what was registered in it: the block atlas' sprites are not its own.
     */
    public TextureAtlasSprite getAtlasSprite(String iconName) {
        TextureAtlasSprite sprite;
        if (this != blocks) {
            synchronized (this) {
                sprite = mapUploadedSprites.get(iconName);
                if (sprite == null) sprite = mapRegisteredSprites.get(iconName);
            }
            if (sprite == null) return getMissingSprite();
            sprite.mcc$modern(); // finds its place
            return sprite;
        }
        boolean registered;
        synchronized (this) {
            sprite = mapUploadedSprites.get(iconName);
            if (sprite == null) sprite = mapRegisteredSprites.get(iconName);
            if (sprite == null) {
                if (iconName == null || iconName.equals("missingno")) return missingImage;
                sprite = new TextureAtlasSprite(iconName);
                mapUploadedSprites.put(iconName, sprite);
            }
            registered = mapRegisteredSprites.get(iconName) == sprite;
        }
        var modern = sprite.mcc$modern();
        return !registered && mcc$isMissing(modern) ? mcc$missing(modern) : sprite;
    }

    /** The sprites whose class redraws them; the modern atlas animates all others. */
    public void updateAnimations() {
        if (mcc$own()) {
            TextureUtil.bindTexture(getGlTextureId());
            for (TextureAtlasSprite sprite : new java.util.ArrayList<>(listAnimatedSprites)) sprite.updateAnimation();
            return;
        }
        for (TextureAtlasSprite sprite : new java.util.ArrayList<>(listAnimatedSprites)) {
            var atlas = Sprites1122.blockAtlas();
            if (atlas != null) {
                atlas.bind(); // anew for each: a sprite may have bound something else
                org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.mcc$boundById(atlas.getId()); // for a class that uploads through GL11 itself
            }
            try {
                var sight = OwnSpriteUploads.sight(sprite, atlas, () -> Sprites1122.modernName(sprite.getIconName()));
                OwnSpriteUploads.tick(sprite, sight, sprite.getIconWidth(), sprite.getIconHeight(), sprite.getOriginX(), sprite.getOriginY(), sprite::updateAnimation,
                        p -> TextureUtil.uploadTextureMipmap(p.levels(), p.width(), p.height(), p.x(), p.y(), false, false));
            } catch (RuntimeException | LinkageError e) {
                listAnimatedSprites.remove(sprite);
                org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122.report("a sprite redraws itself", e);
            }
        }
    }

    private boolean mcc$needsMipmaps;

    /** Before the first tick after an atlas build: the smaller pictures of the sprites that redraw themselves, which a stitched sprite is not read back with. */
    public void mcc$ownMipmaps(int level) {
        if (!mcc$needsMipmaps) return;
        mcc$needsMipmaps = false;
        for (TextureAtlasSprite sprite : listAnimatedSprites) {
            try {
                sprite.generateMipmaps(level);
            } catch (RuntimeException | LinkageError e) {
                org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122.report("making the mipmaps of a sprite", e);
            }
        }
    }

    /** Which sprites redraw themselves, asked once the atlas stands as 1.12.2 asked them. */
    public void mcc$listOwnAnimations() {
        listAnimatedSprites.clear();
        OwnSpriteUploads.clear();
        for (TextureAtlasSprite sprite : mcc$registeredSprites()) {
            try {
                if (org.kylebeep.legacyconnector.v1_12_2.client.OwnSpriteTicks1122.own(sprite) && sprite.hasAnimationMetadata()) listAnimatedSprites.add(sprite);
            } catch (RuntimeException | LinkageError e) {
                org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122.report("asking a sprite for its animation", e);
            }
        }
        mcc$needsMipmaps = !listAnimatedSprites.isEmpty();
    }

    public TextureAtlasSprite registerSprite(ResourceLocation location) {
        if (location == null) throw new IllegalArgumentException("Location cannot be null!");
        String name = location.toString();
        TextureAtlasSprite made = null;
        TextureAtlasSprite sprite;
        synchronized (this) {
            sprite = mapRegisteredSprites.get(name);
            if (sprite == null) {
                sprite = mapUploadedSprites.get(name);
                if (sprite == null) sprite = TextureAtlasSprite.makeAtlasSprite(location);
                mapRegisteredSprites.put(name, sprite);
                made = sprite; // newly registered: 1.12 made it here
            }
            if (mcc$own()) sprite.mcc$standalone();
            else Sprites1122.register(name);
        }
        if (made != null && org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122b.SPRITE_REGISTERED.listed()) org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122b.fire(org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122b.SPRITE_REGISTERED, this, made); // coremod hook site (no-op unless listed)
        return sprite;
    }

    @Override
    public void tick() {
    }

    public void setMipmapLevels(int mipmapLevelsIn) {
        mipmapLevels = mipmapLevelsIn;
    }

    public TextureAtlasSprite getMissingSprite() {
        if (missingImage.getMaxU() == 0.0F) initMissingImage();
        return missingImage;
    }

    /** During Pre, Forge exposed only registrations from the current pass, even when an older atlas existed. */
    public void mcc$stitchPre(Runnable post) {
        synchronized (this) {
            for (TextureAtlasSprite sprite : mapRegisteredSprites.values()) if (!superseded.contains(sprite)) superseded.add(sprite);
            mapRegisteredSprites.forEach(mapUploadedSprites::remove); // loadTextureAtlas emptied it: a new registration makes a new sprite
            mapRegisteredSprites.clear();
            org.kylebeep.legacyconnector.v1_12_2.client.OwnSpriteTicks1122.clear();
            registeringSprites = true;
        }
        try {
            post.run();
        } finally {
            synchronized (this) { registeringSprites = false; }
        }
    }

    /**
     * Forge registered the sprites a sprite names in {@link TextureAtlasSprite#getDependencies} while it loaded the atlas, theirs included. Mods find
     * them by name later without having registered them (Construct's Armory tints the plain part texture of a material that has no texture of its own).
     */
    public void mcc$registerDependencies() {
        java.util.ArrayDeque<TextureAtlasSprite> open = new java.util.ArrayDeque<>(mcc$registeredSprites());
        while (!open.isEmpty()) {
            java.util.Collection<ResourceLocation> needed;
            try {
                needed = open.poll().getDependencies();
            } catch (RuntimeException | LinkageError e) {
                continue;
            }
            if (needed == null) continue;
            for (ResourceLocation location : needed) {
                if (location == null) continue;
                synchronized (this) {
                    if (mapRegisteredSprites.containsKey(location.toString())) continue;
                }
                open.add(registerSprite(location));
            }
        }
    }

    public TextureAtlasSprite getTextureExtry(String name) {
        synchronized (this) {
            TextureAtlasSprite sprite = mapRegisteredSprites.get(name);
            if (sprite != null || registeringSprites) return sprite;
            sprite = mapUploadedSprites.get(name);
            if (sprite != null) return sprite;
        }
        // a sprite the atlas has without a mod registering it: 1.12's atlas held the textures of every model and Forge stitched every fluid's
        // still and flowing texture, so mods find them by name (Techguns' tank gauges look up getFluid().getStill(): null, they drew nothing)
        if (name == null || name.isEmpty()) return null;
        var modern = org.kylebeep.legacyconnector.v1_12_2.client.Sprites1122.sprite(name);
        if (modern == null || mcc$isMissing(modern)) return null;
        return getAtlasSprite(name);
    }

    /** Adds a sprite object of the mod's own class (custom loaders): it is synchronized with the modern sprite of its name. */
    public boolean setTextureEntry(TextureAtlasSprite entry) {
        String name = entry.getIconName();
        synchronized (this) {
            TextureAtlasSprite existing = mapRegisteredSprites.get(name);
            if (existing == entry) return false;
            // Legacy models may still hold the first object after a later registration replaces it.
            if (existing != null && !superseded.contains(existing)) superseded.add(existing);
            mapRegisteredSprites.put(name, entry);
        }
        if (mcc$own()) {
            entry.mcc$standalone();
            return true;
        }
        Sprites1122.register(name);
        org.kylebeep.legacyconnector.v1_12_2.client.OwnSpriteTicks1122.registered(entry);
        return true;
    }

    /** The sprites mods registered (registerSprite, setTextureEntry), for generating those that make their own pixels. */
    public synchronized List<TextureAtlasSprite> mcc$registeredSprites() {
        return new java.util.ArrayList<>(mapRegisteredSprites.values());
    }

    public String getBasePath() {
        return basePath;
    }

    public int getMipmapLevels() {
        return mipmapLevels;
    }

    @Override
    public int getGlTextureId() {
        if (mcc$own()) return super.getGlTextureId();
        var atlas = Sprites1122.blockAtlas();
        return atlas == null ? 0 : atlas.getId();
    }

    @Override
    public void deleteGlTexture() {
        if (mcc$own()) super.deleteGlTexture();
    }

    /** Whether the block atlas has the game's own filters: no mod's setBlurMipmap is in effect. */
    private boolean mcc$gameFilters = true;
    private boolean mcc$modSets;

    /** Whether the game draws the block atlas with its smaller pictures (1.12.2: Minecraft.init and the option set it, setBlurMipmapDirect(false, mipmapLevels > 0)). */
    private static boolean mcc$gameMipmaps() {
        var game = net.minecraft.client.Minecraft.getInstance();
        return game == null || game.options == null || game.options.mipmapLevels().get() > 0;
    }

    /**
     * What a mod puts back afterwards is the state remembered here, so for the block atlas it has to be the game's own. It stood at "no smaller pictures":
     * the first mod that set the filter for its own drawing and restored it took them from every block of the world.
     */
    @Override
    public void setBlurMipmap(boolean blurIn, boolean mipmapIn) {
        if (this == blocks && mcc$gameFilters) {
            blur = false;
            mipmap = mcc$gameMipmaps();
        }
        mcc$modSets = true;
        try {
            super.setBlurMipmap(blurIn, mipmapIn);
        } finally {
            mcc$modSets = false;
        }
    }

    @Override
    public void setBlurMipmapDirect(boolean blurIn, boolean mipmapIn) {
        super.setBlurMipmapDirect(blurIn, mipmapIn);
        if (this != blocks) return;
        mcc$gameFilters = !mcc$modSets && !blurIn && mipmapIn == mcc$gameMipmaps();
        // back at the game's own: its render types choose the filter again, layer by layer
        if (mcc$gameFilters) org.kylebeep.legacyconnector.v1_7_10.client.LegacyTextureFilters.forgetBoundAtlas();
    }

    /**
     * The legacy sprite of a modern block-atlas sprite, synchronized with it; the missing one for the game's missing one. The game's own have the
     * name 1.12.2 registered them under ({@code minecraft:blocks/stone}): mods compare it, and find the sprite they registered under that name.
     */
    public TextureAtlasSprite mcc$spriteOf(net.minecraft.client.renderer.texture.TextureAtlasSprite modern) {
        if (mcc$isMissing(modern)) return mcc$missing(modern);
        String name = Sprites1122.legacyName(modern.contents().name());
        TextureAtlasSprite sprite;
        synchronized (this) {
            sprite = mapUploadedSprites.get(name);
            if (sprite == null) sprite = mapRegisteredSprites.get(name);
            if (sprite == null) {
                sprite = new TextureAtlasSprite(name);
                mapUploadedSprites.put(name, sprite);
            }
        }
        if (sprite.mcc$modernIfSynced() != modern) sprite.mcc$sync(modern);
        return sprite;
    }

    /** After a modern atlas build: every sprite legacy code holds takes the position of its modern sprite. */
    public void mcc$synchronize() {
        var atlas = Sprites1122.blockAtlas();
        if (atlas == null) return;
        mcc$place(name -> atlas.getSprite(Sprites1122.modernName(name)));
        mcc$listOwnAnimations();
    }

    /** Every sprite legacy code holds takes the position of the modern sprite {@code modern} gives for its name; one that has it already is left alone. */
    public void mcc$place(java.util.function.Function<String, net.minecraft.client.renderer.texture.TextureAtlasSprite> modern) {
        List<TextureAtlasSprite> sprites;
        synchronized (this) {
            sprites = new java.util.ArrayList<>(mapRegisteredSprites.values());
            sprites.addAll(mapUploadedSprites.values());
            sprites.addAll(superseded);
        }
        for (TextureAtlasSprite sprite : sprites) {
            try {
                var place = modern.apply(sprite.getIconName());
                if (place != null && sprite.mcc$modernIfSynced() != place) sprite.mcc$sync(place);
            } catch (RuntimeException e) {
                org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122.report("placing a legacy sprite", e);
            }
        }
        // finishLoading listed every sprite of the atlas here: CodeChickenLib looks through this map for the sprite at a texture position
        synchronized (this) {
            mapUploadedSprites.putAll(mapRegisteredSprites);
        }
        initMissingImage();
    }

    // ---- gap batch (kept together at the end)

    /** Phantom: the locations of the sprites loaded into the atlas (redirected to {@link #mcc$get$loadedSprites}). */
    @Deprecated
    public java.util.Set<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation> loadedSprites;

    public static java.util.Set<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation> mcc$get$loadedSprites(TextureMap t) {
        java.util.Set<legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation> out = new java.util.LinkedHashSet<>();
        for (String name : t.mapUploadedSprites.keySet()) out.add(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(name));
        for (String name : t.mapRegisteredSprites.keySet()) out.add(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(name));
        return out;
    }
}
