package legacyconnector.v1_7_10.net.minecraft.client.renderer.texture;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.resources.IResource;
import legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManager;
import legacyconnector.v1_7_10.net.minecraft.client.resources.data.AnimationMetadataSection;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import org.kylebeep.legacyconnector.v1_7_10.client.AtlasUV;

/**
 * An icon in the block/item atlas. Registered sprites name a texture the pack provides; sprites with a custom
 * loader ({@link #hasCustomLoader}, e.g. Railcraft's unstitched sprite sheets) have their pixels produced by the mod's
 * {@link #load} when the resource pack is generated, and are written as ordinary textures (see LegacySprites).
 */
public class TextureAtlasSprite implements IIcon {
    /** The modern sprite id once registered with a {@link TextureMap}. */
    protected String iconName;
    protected List framesTextureData = new ArrayList();
    protected AnimationMetadataSection animationMetadata;
    protected boolean rotated;
    protected int originX;
    protected int originY;
    protected int width;
    protected int height;
    protected float minU;
    protected float maxU;
    protected float minV;
    protected float maxV;
    protected int frameCounter;
    protected int tickCounter;
    protected boolean useAnisotropicFiltering;
    /** The sprite was told its place ({@link #initSprite}), itself or the one it is a copy of. */
    private boolean mcc$placed;

    protected TextureAtlasSprite(String name) {
        this.iconName = name;
    }

    /** The names sprites were made with here, which are sprite ids: {@link TextureMap#mcc$spriteId} leaves them as they are. */
    static final java.util.Set<String> mcc$MADE = java.util.concurrent.ConcurrentHashMap.newKeySet();

    public static TextureAtlasSprite makeAtlasSprite(String name) {
        if (name != null) mcc$MADE.add(name);
        return new TextureAtlasSprite(name);
    }

    public void initSprite(int sheetWidth, int sheetHeight, int originX, int originY, boolean rotated) {
        this.originX = originX;
        this.originY = originY;
        this.mcc$placed = true;
        this.rotated = rotated;
        if (sheetWidth > 0 && sheetHeight > 0 && width > 0 && height > 0) {
            // as vanilla: the icon's own UV fields (subclasses such as MalisisIcon return and derive from them)
            this.minU = (float) originX / sheetWidth;
            this.maxU = (float) (originX + width) / sheetWidth;
            this.minV = (float) originY / sheetHeight;
            this.maxV = (float) (originY + height) / sheetHeight;
        }
    }

    /**
     * After the modern atlas was stitched: tells a sprite class a mod made itself (it overrides the UV getters and reads the fields
     * {@link #initSprite} fills, as MalisisCore's MalisisIcon) where it lies on the atlas, as 1.7.10's stitcher did.
     */
    public void mcc$initFromAtlas() {
        float[] uv = uv();
        if (uv == null || uv[4] <= 0 || uv[5] <= 0 || uv[1] <= uv[0] || uv[3] <= uv[2]) return;
        int w = (int) uv[4], h = (int) uv[5];
        int sheetW = Math.round(w / (uv[1] - uv[0])), sheetH = Math.round(h / (uv[3] - uv[2]));
        this.width = w;
        this.height = h;
        initSprite(sheetW, sheetH, Math.round(uv[0] * sheetW), Math.round(uv[2] * sheetH), false);
    }

    /** The sprite this one was copied from (a custom loader that finds a texture already loaded aliases it instead of loading it again). */
    public TextureAtlasSprite mcc$copySource;

    public void copyFrom(TextureAtlasSprite other) {
        this.mcc$copySource = other;
        this.originX = other.originX;
        this.originY = other.originY;
        this.mcc$placed = other.mcc$placed;
        this.width = other.width;
        this.height = other.height;
        this.rotated = other.rotated;
    }

    /**
     * Where the sprite lies on its atlas, in pixels. 1.7.10's stitcher told every sprite (initSprite); an icon registered here is placed by the
     * modern atlas, so its place comes from there, as {@link #getMinU} does (a map mod reads each block's pixels from the atlas picture). One that was told
     * its place answers that: a mod cuts its own icons out of a stitched one (MalisisCore's ClippedIcon, the edges of its doors), and the atlas knows no such name.
     */
    public int getOriginX() {
        float[] uv = mcc$ownAtlas || mcc$placed ? null : uv();
        return uv == null ? originX : mcc$origin(uv[0], uv[1], uv[4], originX);
    }

    public int getOriginY() {
        float[] uv = mcc$ownAtlas || mcc$placed ? null : uv();
        return uv == null ? originY : mcc$origin(uv[2], uv[3], uv[5], originY);
    }

    /** The first pixel of a span of {@code size} pixels that covers {@code from} to {@code to} of its sheet; {@code own} when the span is empty. */
    static int mcc$origin(float from, float to, float size, int own) {
        if (size <= 0 || to <= from) return own;
        return Math.round(from * Math.round(size / (to - from)));
    }

    /** Forge: a sprite that loads its own pixels (return true) instead of reading {@code location}. */
    public boolean hasCustomLoader(IResourceManager manager, ResourceLocation location) {
        // 1.6.4's Forge called load() of any sprite that overrides it (hasCustomLoader came with 1.7): IC2's BlockTextureStitched has no
        // hasCustomLoader, so none of its machine and generator faces were built.
        return OVERRIDES_LOAD.get(getClass());
    }

    private static final ClassValue<Boolean> OVERRIDES_LOAD = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> k = type; k != null && k != TextureAtlasSprite.class; k = k.getSuperclass()) {
                if (k.getName().startsWith("legacyconnector.")) return false;
                if (org.kylebeep.legacyconnector.util.OwnMethods.declares(k, "load", IResourceManager.class, ResourceLocation.class)) return true;
                // 1.6.4's load() read the file through this one, which a sprite could replace alone
                if (mcc$loadsFile(k) && org.kylebeep.legacyconnector.util.OwnMethods.declares(k, "loadSprite", IResource.class)) return true;
            }
            return false;
        }
    };

    /**
     * Forge: produces {@link #framesTextureData}; returns false when it loaded the sprite (true: skip it). Forge for 1.6.4 had the opposite answer and a
     * body: it read the file, answered true, and a missing file was the {@link java.io.FileNotFoundException} a sprite of its own caught to make its
     * pixels from something else (a part of a sheet). With the later body such a sprite stayed empty: {@code super.load} always seemed to have worked.
     */
    public boolean load(IResourceManager manager, ResourceLocation location) throws java.io.IOException {
        if (mcc$loadsFile(getClass())) loadSprite(manager.getResource(location));
        return true;
    }

    /** Whether the class is a 1.6.4 mod's, where {@link #load} reads the file. */
    private static boolean mcc$loadsFile(Class<?> type) {
        return "1.6.4".equals(legacyconnector.v1_6_4.net.minecraft.util.Ids.versionOf(type));
    }

    /** 1.6.4's loading of a sprite from its file ({@code func_130100_a}); 1.7.10 handed the pictures to {@link #loadSprite(BufferedImage[], AnimationMetadataSection, boolean)}. */
    public void loadSprite(IResource resource) throws java.io.IOException {
        resetSprite();
        AnimationMetadataSection animation = (AnimationMetadataSection) resource.getMetadata("animation");
        BufferedImage image;
        try (java.io.InputStream in = resource.getInputStream()) {
            image = javax.imageio.ImageIO.read(in);
        }
        if (animation == null && image.getHeight() != image.getWidth()) throw new RuntimeException("broken aspect ratio and not an animation");
        mcc$loadSprite(new BufferedImage[] {image}, animation);
    }

    /** Takes the frames of an already read texture (vanilla's loader hands every frame/mipmap image here). */
    /** Gives fully transparent pixels the average colour of the opaque ones, so filtering does not bleed black into edges. */
    private void fixTransparentPixels(int[][] data) {
        int[] pixels = data[0];
        float r = 0, g = 0, b = 0;
        int count = 0;
        for (int px : pixels) {
            int alpha = px >> 24 & 255;
            if (alpha > 0) {
                r += (px >> 16 & 255) * (float) alpha;
                g += (px >> 8 & 255) * (float) alpha;
                b += (px & 255) * (float) alpha;
                count += alpha;
            }
        }
        if (count == 0) return;
        int avg = (int) (r / count) << 16 | (int) (g / count) << 8 | (int) (b / count);
        for (int i = 0; i < pixels.length; i++) {
            if ((pixels[i] >> 24 & 255) == 0) pixels[i] = avg;
        }
    }

    /** Vanilla pads each frame for anisotropic filtering; the modern atlas does its own, so the data is returned as it is. */
    private int[][] prepareAnisotropicFiltering(int[][] data) {
        return data;
    }

    /**
     * 1.7.10's real signature (frame data, width, height), which IndustrialCraft 2's BlockTextureStitched looks up by reflection
     * (func_147960_a) before it loads any sprite: without it the constructor threw "Can't find prepareAnisotropicFiltering method", every
     * IC2 block icon (ores, cables, machines) came out null and the blocks drew with the missing texture.
     */
    private int[][] prepareAnisotropicFiltering(int[][] data, int width, int height) {
        return data;
    }

    public void loadSprite(BufferedImage[] images, AnimationMetadataSection animation, boolean anisotropic) {
        mcc$loadFired = false;
        if (!mcc$loadSprite(images, animation)) return;
        // 1.7.10 coremods hook the end of this method (CoremodSitesSprite.SPRITE_LOADED): the animation as loaded is kept, so the modern atlas can tell
        // whether a hook replaced it
        AnimationMetadataSection loaded = animationMetadata;
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesSprite.spriteLoaded(this)) {
            mcc$loadedAnimation = loaded;
            mcc$loadFired = true;
        }
    }

    /** The animation {@link #loadSprite} left before the sprite-load coremod place ran; {@link #mcc$loadFired}: that place ran for this sprite. */
    public AnimationMetadataSection mcc$loadedAnimation;
    public boolean mcc$loadFired;

    /** The sprite's animation (read and set by the sprite-load coremod place, {@code CoremodSitesSprite}). */
    public AnimationMetadataSection mcc$animation() {
        return animationMetadata;
    }

    public void mcc$setAnimation(AnimationMetadataSection animation) {
        this.animationMetadata = animation;
    }

    /** The body of {@link #loadSprite}: false when there was no image to load. */
    private boolean mcc$loadSprite(BufferedImage[] images, AnimationMetadataSection animation) {
        resetSprite();
        if (images == null || images.length == 0 || images[0] == null) return false;
        this.animationMetadata = animation;
        this.width = images[0].getWidth();
        this.height = images[0].getHeight();
        int levels = Math.max(1, images.length);
        int[][] frame = new int[levels][];
        for (int i = 0; i < levels; i++) {
            BufferedImage img = images[i];
            if (img == null) break;
            int[] pixels = new int[img.getWidth() * img.getHeight()];
            img.getRGB(0, 0, img.getWidth(), img.getHeight(), pixels, 0, img.getWidth());
            frame[i] = pixels;
        }
        if (animation == null || height <= width || height % width != 0) {
            framesTextureData.add(frame);
            return true;
        }
        // 1.7.10: an animation strip is split into square frames (each mip level too), and a strip without a frame list plays in order
        int frameCount = height / width;
        for (int f = 0; f < frameCount; f++) {
            int[][] data = new int[levels][];
            for (int i = 0; i < levels; i++) {
                if (frame[i] == null) break;
                int side = Math.max(1, width >> i);
                data[i] = new int[side * side];
                if ((f + 1) * data[i].length <= frame[i].length) System.arraycopy(frame[i], f * data[i].length, data[i], 0, data[i].length);
            }
            framesTextureData.add(data);
        }
        if (animation.getFrameCount() <= 0) {
            List<legacyconnector.v1_7_10.net.minecraft.client.resources.data.AnimationFrame> order = new ArrayList<>();
            for (int f = 0; f < frameCount; f++) order.add(new legacyconnector.v1_7_10.net.minecraft.client.resources.data.AnimationFrame(f));
            this.animationMetadata = new AnimationMetadataSection(order, width, width, animation.getFrameTime());
        }
        this.height = width;
        return true;
    }

    /** The size a {@link Stitcher} places: the loaded pixels (a mod's own atlas), else the icon size. */
    int mcc$stitchWidth() {
        return width > 0 ? width : getIconWidth();
    }

    int mcc$stitchHeight() {
        return height > 0 ? height : getIconHeight();
    }

    /** Placed by a legacy {@link Stitcher} into a mod's own atlas texture: only then does {@link #updateAnimation} upload frames. */
    public boolean mcc$ownAtlas;
    /** The sprite's class redraws it in the game's atlas ({@code OwnSpriteTicks1710}), which leaves it alone: {@link #updateAnimation} uploads there too. */
    public boolean mcc$ownTicks;

    public void loadSprite(BufferedImage[] images, AnimationMetadataSection animation) {
        loadSprite(images, animation, false);
    }

    /** The smaller pictures of every frame, for a sprite whose class uploads its frames itself. */
    public void generateMipmaps(int levels) {
        List<int[][]> out = new ArrayList<>();
        for (int i = 0; i < framesTextureData.size(); i++) {
            if (framesTextureData.get(i) != null) out.add(TextureUtil.generateMipmapData(levels, width, getFrameTextureData(i)));
        }
        setFramesTextureData(out);
    }

    public void resetSprite() {
        animationMetadata = null;
        framesTextureData.clear();
        frameCounter = 0;
        tickCounter = 0;
    }

    public void clearFramesTextureData() {
        framesTextureData.clear();
    }

    public void setFramesTextureData(List frames) {
        this.framesTextureData = frames;
    }

    public int[][] getFrameTextureData(int frame) {
        Object data = framesTextureData.get(frame);
        // 1.6.4 kept one int[] per frame (no mipmap levels): IC2's sprites fill the list that way
        return data instanceof int[] flat ? new int[][] {flat} : (int[][]) data;
    }

    public int getFrameCount() {
        return framesTextureData.size();
    }

    public boolean hasAnimationMetadata() {
        return animationMetadata != null;
    }

    /**
     * 1.7.10: advances the animation and uploads the new frame into the bound texture at this sprite's place. Only for sprites of a mod's own
     * atlas (its texture object binds itself, then ticks its sprites) and for a class that redraws its sprite itself; the modern atlases animate all others.
     */
    public void updateAnimation() {
        if (!mcc$ownAtlas && !mcc$ownTicks || animationMetadata == null || animationMetadata.getFrameCount() <= 0 || framesTextureData.size() < 2) return;
        if (++tickCounter < animationMetadata.getFrameTimeSingle(frameCounter)) return;
        int previous = animationMetadata.getFrameIndex(frameCounter);
        frameCounter = (frameCounter + 1) % animationMetadata.getFrameCount();
        tickCounter = 0;
        int current = animationMetadata.getFrameIndex(frameCounter);
        if (previous != current && current >= 0 && current < framesTextureData.size()) {
            mcc$upload(getFrameTextureData(current));
        }
    }

    /** Draws a frame at the sprite's place in the bound atlas. */
    protected void mcc$upload(int[][] levels) {
        TextureUtil.uploadTextureMipmap(levels, width, height, originX, originY, false, false);
    }

    /** The loaded pixel size (the icon size reports the atlas size once on the client). */
    public int getIconWidth0() {
        return width;
    }

    public int getIconHeight0() {
        return height;
    }

    public void setIconWidth(int width) {
        this.width = width;
    }

    public void setIconHeight(int height) {
        this.height = height;
    }

    // ------------------------------------------------------------------ IIcon

    /** The UVs of this icon with the atlas generation they belong to (one object: meshing threads read it too). */
    private volatile AtlasUV.Slot mcc$uvSlot;

    private float[] uv() {
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return null;
        AtlasUV.Slot slot = AtlasUV.of(org.kylebeep.legacyconnector.v1_7_10.client.DeepSprites.sprite(iconName), mcc$uvSlot);
        if (slot == null) return null;
        mcc$uvSlot = slot;
        return slot.uv();
    }

    @Override
    public int getIconWidth() {
        float[] uv = uv();
        return uv != null ? (int) uv[4] : width > 0 ? width : 16;
    }

    @Override
    public int getIconHeight() {
        float[] uv = uv();
        return uv != null ? (int) uv[5] : height > 0 ? height : 16;
    }

    @Override
    public float getMinU() {
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.noteAtlasUv();
        org.kylebeep.legacyconnector.v1_7_10.client.AtlasUV.markActive(org.kylebeep.legacyconnector.v1_7_10.client.DeepSprites.sprite(iconName));
        float[] uv = uv();
        return uv == null ? 0 : uv[0];
    }

    @Override
    public float getMaxU() {
        float[] uv = uv();
        return uv == null ? 1 : uv[1];
    }

    @Override
    public float getInterpolatedU(double u) {
        return getMinU() + (getMaxU() - getMinU()) * (float) u / 16.0F;
    }

    @Override
    public float getMinV() {
        org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.noteAtlasUv();
        org.kylebeep.legacyconnector.v1_7_10.client.AtlasUV.markActive(org.kylebeep.legacyconnector.v1_7_10.client.DeepSprites.sprite(iconName));
        float[] uv = uv();
        return uv == null ? 0 : uv[2];
    }

    @Override
    public float getMaxV() {
        float[] uv = uv();
        return uv == null ? 1 : uv[3];
    }

    @Override
    public float getInterpolatedV(double v) {
        return getMinV() + (getMaxV() - getMinV()) * (float) v / 16.0F;
    }

    /**
     * The name 1.7.10 reported for the icon, which is the one it was registered with ("mod:spark", where the modern sprite id is "mod:blocks/spark");
     * vanilla icons are named bare ("cobblestone", not "minecraft:block/cobblestone"). Null: the sprite was never registered, its own name counts. Mods build file names and further icon names from it (Extra
     * Utilities' compressed blocks read "textures/blocks/" + name + ".png" and register name + "_compressed_1").
     */
    public String mcc$legacyName;

    @Override
    public String getIconName() {
        return mcc$legacyName != null ? mcc$legacyName : iconName;
    }

    @Override
    public String mcc$modernName() {
        return iconName;
    }

    @Override
    public String mcc$modernName(boolean block) {
        return iconName;
    }

    @Override
    public String toString() {
        return "TextureAtlasSprite{name='" + iconName + "'}";
    }
}
