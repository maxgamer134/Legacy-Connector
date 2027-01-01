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

    public TextureMap(String basePathIn, ITextureMapPopulator iconCreatorIn, boolean skipFirst) {
        basePath = basePathIn;
        iTextureMapPopulator = iconCreatorIn;
    }

    /** The block atlas (Minecraft.getTextureMapBlocks()). */
    public static synchronized TextureMap mcc$blocks() {
        if (blocks == null) blocks = new TextureMap("textures");
        return blocks;
    }

    protected void initMissingImage() {
        missingImage.mcc$sync(Sprites1122.sprite("missingno"));
    }

    /** The modern block atlas is loaded by the game; a map of a mod's own is filled by its populator and stitched here, as in 1.12.2. */
    @Override
    public void loadTexture(IResourceManager resourceManager) throws IOException {
        if (iTextureMapPopulator != null) loadSprites(resourceManager, iTextureMapPopulator);
    }

    public void loadSprites(IResourceManager resourceManager, ITextureMapPopulator iconCreatorIn) {
        if (this != blocks) {
            synchronized (this) {
                mapRegisteredSprites.clear();
            }
            legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new legacyconnector.v1_12_2.net.minecraftforge.client.event.TextureStitchEvent.Pre(this));
            iconCreatorIn.registerSprites(this);
            deleteGlTexture();
            loadTextureAtlas(resourceManager);
            return;
        }
        mapRegisteredSprites.clear();
        superseded.clear();
        iconCreatorIn.registerSprites(this);
        initMissingImage();
    }

    /** The names of the sprites loaded into the atlas. */
    public final java.util.Set<ResourceLocation> loadedSprites = new java.util.HashSet<>();

    /** 1.12.2's: every registered sprite is read, placed on one sheet and uploaded. The block atlas is the game's, except on {@link #mcc$trial a trial}. */
    public void loadTextureAtlas(IResourceManager resourceManager) {
        if (this == blocks && !mcc$trial) {
            mcc$synchronize();
            return;
        }
        int max = mcc$trial ? 1 << 15 : mcc$largestSheet();
        Stitcher stitcher = new Stitcher(max, max, 0, mipmapLevels);
        if (!mcc$trial) {
            synchronized (this) {
                mapUploadedSprites.clear();
            }
            listAnimatedSprites.clear();
        }
        var bar = legacyconnector.v1_12_2.net.minecraftforge.fml.common.ProgressManager.push("Texture stitching", mapRegisteredSprites.size());
        loadedSprites.clear();
        java.util.Set<String> done = new java.util.HashSet<>();
        if (!mcc$trial) {
            for (TextureAtlasSprite sprite : mcc$registeredSprites()) {
                bar.step(sprite.getIconName());
                mcc$readOwn(stitcher, resourceManager, sprite, done);
            }
        }
        finishLoading(stitcher, bar, Integer.MAX_VALUE, 1 << mipmapLevels);
    }

    private void finishLoading(Stitcher stitcher, legacyconnector.v1_12_2.net.minecraftforge.fml.common.ProgressManager.ProgressBar bar, int smallest, int smallestPart) {
        legacyconnector.v1_12_2.net.minecraftforge.fml.common.ProgressManager.pop(bar);
        if (!mcc$trial) {
            int[][] missing = new int[mipmapLevels + 1][];
            missing[0] = TextureUtil.MISSING_TEXTURE_DATA;
            missingImage.mcc$ofOwnMap();
            missingImage.setIconWidth(16);
            missingImage.setIconHeight(16);
            missingImage.setFramesTextureData(Lists.newArrayList(new int[][][] {missing}));
            missingImage.generateMipmaps(mipmapLevels);
            stitcher.addSprite(missingImage);
        }
        stitcher.doStitch();
        if (!mcc$trial) mcc$sheet(stitcher.getCurrentWidth(), stitcher.getCurrentHeight());
        Map<String, TextureAtlasSprite> left;
        synchronized (this) {
            left = Maps.newHashMap(mapRegisteredSprites);
        }
        bar = legacyconnector.v1_12_2.net.minecraftforge.fml.common.ProgressManager.push("Texture mipmap and upload", stitcher.getStichSlots().size());
        for (TextureAtlasSprite sprite : stitcher.getStichSlots()) {
            bar.step(sprite.getIconName());
            left.remove(sprite.getIconName());
            if (mcc$trial) continue;
            synchronized (this) {
                mapUploadedSprites.put(sprite.getIconName(), sprite);
            }
            mcc$place(sprite);
            if (sprite.hasAnimationMetadata()) listAnimatedSprites.add(sprite);
        }
        for (TextureAtlasSprite sprite : left.values()) if (!mcc$trial) sprite.copyFrom(missingImage);
        legacyconnector.v1_12_2.net.minecraftforge.fml.common.ProgressManager.pop(bar);
        if (mcc$trial) return;
        mcc$stitched = true;
        legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new legacyconnector.v1_12_2.net.minecraftforge.client.event.TextureStitchEvent.Post(this));
    }

    /** A map of a mod's own has been stitched into a texture of its own. */
    private boolean mcc$stitched;

    /** The block map goes through its loading for the code mods put into it: nothing is read, uploaded or looked up in the game's atlas meanwhile. */
    private static volatile boolean mcc$trial;

    static boolean mcc$trying() {
        return mcc$trial;
    }

    /**
     * Some mods make sprites in the atlas' own loading (a mixin that reads the pictures with settings of the mod's and puts sprites of its own in their place). The
     * game stitches the block atlas, so that loading runs here without a sheet: {@code names} are the pictures a model may ask for, which 1.12.2 had
     * registered by then. Gives the sprites that are new; they are registered from now on, and names nobody changed are forgotten again.
     */
    public List<TextureAtlasSprite> mcc$trial(IResourceManager manager, java.util.Collection<String> names) {
        int levels = getMipmapLevels();
        Map<String, TextureAtlasSprite> before = Maps.newHashMap(mapRegisteredSprites), placed = Maps.newHashMap(mapUploadedSprites);
        List<TextureAtlasSprite> animated = Lists.newArrayList(listAnimatedSprites);
        java.util.Set<ResourceLocation> loaded = new java.util.HashSet<>(loadedSprites);
        Map<String, TextureAtlasSprite> asked = Maps.newHashMap();
        for (String name : names) if (!before.containsKey(name)) asked.put(name, new TextureAtlasSprite(name));
        List<TextureAtlasSprite> made = Lists.newArrayList();
        mipmapLevels = levels;
        mcc$trial = true;
        boolean whole = false;
        try {
            mapRegisteredSprites.putAll(asked);
            loadTextureAtlas(manager);
            whole = true;
        } finally {
            mcc$trial = false;
            Map<String, TextureAtlasSprite> after = Maps.newHashMap(mapRegisteredSprites);
            mapRegisteredSprites.clear();
            mapRegisteredSprites.putAll(before);
            mapUploadedSprites.clear();
            mapUploadedSprites.putAll(placed);
            listAnimatedSprites.clear();
            listAnimatedSprites.addAll(animated);
            loadedSprites.clear();
            loadedSprites.addAll(loaded);
            if (whole) for (var entry : after.entrySet()) {
                TextureAtlasSprite sprite = entry.getValue();
                if (sprite == null || sprite == before.get(entry.getKey()) || sprite == asked.get(entry.getKey())) continue;
                setTextureEntry(sprite);
                made.add(sprite);
            }
        }
        return made;
    }

    // the three steps that need the graphics card

    int mcc$largestSheet() {
        return legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getGLMaximumTextureSize();
    }

    void mcc$sheet(int width, int height) {
        TextureUtil.allocateTextureImpl(getGlTextureId(), mipmapLevels, width, height);
        TextureUtil.bindTexture(getGlTextureId());
    }

    void mcc$place(TextureAtlasSprite sprite) {
        TextureUtil.uploadTextureMipmap(sprite.getFrameTextureData(0), sprite.getIconWidth(), sprite.getIconHeight(), sprite.getOriginX(), sprite.getOriginY(), false, false);
    }

    /** One sprite of a mod's own map, after those it needs: from the class itself when it has a loader, else from its file. One without a file shows the missing picture. */
    private void mcc$readOwn(Stitcher stitcher, IResourceManager manager, TextureAtlasSprite sprite, java.util.Set<String> done) {
        if (!done.add(sprite.getIconName())) return;
        if (!loadedSprites.add(new ResourceLocation(sprite.getIconName()))) return; // the code of a mod read it already
        for (ResourceLocation needed : sprite.getDependencies()) {
            if (!mapRegisteredSprites.containsKey(needed.toString())) registerSprite(needed);
            mcc$readOwn(stitcher, manager, mapRegisteredSprites.get(needed.toString()), done);
        }
        ResourceLocation file = getResourceLocation(sprite);
        sprite.mcc$ofOwnMap();
        try {
            if (sprite.hasCustomLoader(manager, file)) {
                if (sprite.load(manager, file, l -> mapRegisteredSprites.get(l.toString()))) return;
            } else {
                PngSizeInfo size = PngSizeInfo.makeFromResource(manager.getResource(file));
                try (var resource = manager.getResource(file)) {
                    boolean animated = resource.getMetadata("animation") != null;
                    if (!animated && size.pngWidth != size.pngHeight) throw new IOException("broken aspect ratio and not an animation");
                    sprite.loadSprite(size, animated);
                    sprite.loadSpriteFrames(resource, mipmapLevels + 1);
                }
            }
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("The sprite {} of a mod's own texture map has no usable picture: {}", file, e.toString());
            return;
        }
        sprite.generateMipmaps(mipmapLevels);
        stitcher.addSprite(sprite);
    }

    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Textures");

    public ResourceLocation getResourceLocation(ResourceLocation location, int level) {
        return level == 0 ? new ResourceLocation(location.getNamespace(), String.format("%s/%s%s", basePath, location.getPath(), ".png"))
                : new ResourceLocation(location.getNamespace(), String.format("%s/mipmaps/%s.%d%s", basePath, location.getPath(), level, ".png"));
    }

    private ResourceLocation getResourceLocation(TextureAtlasSprite sprite) {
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
                if (sprite == null && !mcc$stitched) sprite = mapRegisteredSprites.get(iconName);
            }
            if (sprite == null) return getMissingSprite();
            if (mcc$stitched) return sprite;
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
        if (this != blocks) {
            if (listAnimatedSprites.isEmpty()) return;
            TextureUtil.bindTexture(getGlTextureId());
            for (TextureAtlasSprite sprite : listAnimatedSprites) sprite.updateAnimation();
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
                if (this == blocks) sprite = mapUploadedSprites.get(name); // a map of a mod's own asks for its sprites anew each time it is loaded
                if (sprite == null) sprite = TextureAtlasSprite.makeAtlasSprite(location);
                mapRegisteredSprites.put(name, sprite);
                made = sprite; // newly registered: 1.12 made it here
            }
            if (this == blocks) Sprites1122.register(name);
        }
        if (made != null && org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122b.SPRITE_REGISTERED.listed()) org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122b.fire(org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122b.SPRITE_REGISTERED, this, made); // coremod hook site (no-op unless listed)
        return sprite;
    }

    /** A mod's own map moves its sprites here; the game's moves with the modern atlas. */
    @Override
    public void tick() {
        if (this != blocks) updateAnimations();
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
        if (this != blocks) return true;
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

    /** The block atlas has as many smaller pictures as the game is set to ({@code Minecraft.init} and the option gave it the number). */
    public int getMipmapLevels() {
        if (this == blocks) {
            var game = net.minecraft.client.Minecraft.getInstance();
            if (game != null && game.options != null) mipmapLevels = game.options.mipmapLevels().get();
        }
        return mipmapLevels;
    }

    @Override
    public int getGlTextureId() {
        if (this != blocks) return super.getGlTextureId();
        var atlas = Sprites1122.blockAtlas();
        return atlas == null ? 0 : atlas.getId();
    }

    @Override
    public void deleteGlTexture() {
        if (this != blocks) super.deleteGlTexture();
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
                loadedSprites.add(new ResourceLocation(name));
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
            loadedSprites.clear();
            for (String name : mapUploadedSprites.keySet()) loadedSprites.add(new ResourceLocation(name));
        }
        initMissingImage();
    }
}
