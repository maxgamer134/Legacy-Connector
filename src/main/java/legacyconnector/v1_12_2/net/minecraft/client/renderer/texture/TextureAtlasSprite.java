package legacyconnector.v1_12_2.net.minecraft.client.renderer.texture;

import com.google.common.collect.Lists;
import java.awt.image.BufferedImage;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;
import legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager;
import legacyconnector.v1_12_2.net.minecraft.client.resources.data.AnimationFrame;
import legacyconnector.v1_12_2.net.minecraft.client.resources.data.AnimationMetadataSection;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import org.kylebeep.legacyconnector.v1_12_2.client.Sprites1122;

/**
 * A 1.12.2 atlas sprite. The modern block atlas does the stitching: once it is built, every legacy sprite takes its position, size and
 * uv range from the modern sprite of the same name ({@link #mcc$sync}), and its first frame's pixels for code that reads them.
 */
public class TextureAtlasSprite {
    private ResourceLocation[] dependencies = new ResourceLocation[0];
    protected final String iconName;
    protected List<int[][]> framesTextureData = Lists.newArrayList();
    protected int[][] interpolatedFrameData;
    protected boolean rotated;
    protected int originX;
    protected int originY;
    protected int width;
    protected int height;
    private float minU;
    private float maxU;
    private float minV;
    private float maxV;
    protected int frameCounter;
    protected int tickCounter;
    /** The sprite's .mcmeta animation, for sprites that load or animate their frames themselves (the modern atlas animates file sprites). */
    protected legacyconnector.v1_12_2.net.minecraft.client.resources.data.AnimationMetadataSection animationMetadata;
    /** The modern sprite this one was last synchronized with (null: not stitched yet). */
    private net.minecraft.client.renderer.texture.TextureAtlasSprite mcc$modern;
    /** The name of the modern sprite when that one is animated, else null. */
    private String mcc$animated;
    /** A sprite of a mod's own atlas ({@link TextureMap#mcc$own}): the block atlas has nothing to say about it. */
    private boolean mcc$standalone;

    public void mcc$standalone() {
        mcc$standalone = true;
    }

    public TextureAtlasSprite(String spriteName) {
        iconName = spriteName;
    }

    protected static TextureAtlasSprite makeAtlasSprite(ResourceLocation spriteResourceLocation) {
        return new TextureAtlasSprite(spriteResourceLocation.toString());
    }

    public void initSprite(int inX, int inY, int originInX, int originInY, boolean rotatedIn) {
        originX = originInX;
        originY = originInY;
        rotated = rotatedIn;
        float f = (float) (0.009999999776482582D / inX);
        float f1 = (float) (0.009999999776482582D / inY);
        minU = (float) originInX / (float) inX + f;
        maxU = (float) (originInX + width) / (float) inX - f;
        minV = (float) originInY / (float) inY + f1;
        maxV = (float) (originInY + height) / (float) inY - f1;
        // a sprite placed alone at the origin of a sheet its own size: a mod's private sprite for a texture it binds itself (Techguns bakes
        // its OBJ guns with one per gun texture), not a tile of the block atlas
        mcc$ownSheet = mcc$modern == null && originInX == 0 && originInY == 0 && width > 0 && height > 0 && inX == width && inY == height;
    }

    /** Whether this sprite spans a whole texture of its own (see {@link #initSprite}): quads with it draw with the bound texture, uvs as baked. */
    private boolean mcc$ownSheet;

    public boolean mcc$ownSheet() {
        return mcc$ownSheet;
    }

    public void copyFrom(TextureAtlasSprite atlasSpirit) {
        originX = atlasSpirit.originX;
        originY = atlasSpirit.originY;
        width = atlasSpirit.width;
        height = atlasSpirit.height;
        rotated = atlasSpirit.rotated;
        minU = atlasSpirit.minU;
        maxU = atlasSpirit.maxU;
        minV = atlasSpirit.minV;
        maxV = atlasSpirit.maxV;
    }

    /**
     * Takes position, size, uvs and pixels from the modern sprite of this name in the block atlas (missing sprite: the missing
     * texture's). Called after each atlas build for the sprites legacy code holds.
     */
    public void mcc$sync(net.minecraft.client.renderer.texture.TextureAtlasSprite modern) {
        Client.sync(this, modern);
    }

    /** The modern sprite this one shows (stitched lazily if legacy code asks before the atlas reload told it). */
    public net.minecraft.client.renderer.texture.TextureAtlasSprite mcc$modern() {
        return Client.modern(this);
    }

    /** The modern sprite last synchronized with, without looking one up. */
    public net.minecraft.client.renderer.texture.TextureAtlasSprite mcc$modernIfSynced() {
        return mcc$modern;
    }

    /** Whether a mod gave this sprite its uvs ({@link #initSprite}) and no atlas sprite has replaced them. */
    public boolean mcc$placedByMod() {
        return mcc$modern == null && maxU > 0.0F && maxV > 0.0F;
    }

    /** Pixels being generated while the resources are built: the atlas of an earlier build must not overwrite them. */
    private boolean mcc$pinned;

    public void mcc$pin(boolean pinned) {
        mcc$pinned = pinned;
    }

    private void ensure() {
        // a dedicated server has no atlas: the sprite keeps whatever the mod set on it
        if (!mcc$standalone && !mcc$pinned && mcc$modern == null && maxU == 0.0F && maxV == 0.0F && net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            Client.lookUp(this);
        }
    }

    public int getOriginX() {
        return originX;
    }

    public int getOriginY() {
        return originY;
    }

    public int getIconWidth() {
        ensure();
        return width;
    }

    public int getIconHeight() {
        ensure();
        return height;
    }

    public float getMinU() {
        ensure();
        mcc$drawn();
        return minU;
    }

    public float getMaxU() {
        ensure();
        mcc$drawn();
        return maxU;
    }

    /** Whoever asks for the place in the atlas draws the sprite: Sodium leaves out the animation of one nobody draws (as for 1.7.10's icons). */
    public void mcc$drawn() {
        if (mcc$animated != null) org.kylebeep.legacyconnector.v1_7_10.client.AtlasUV.markActive(mcc$animated);
    }

    public float getInterpolatedU(double u) {
        float f = getMaxU() - minU;
        return minU + f * (float) u / 16.0F;
    }

    public float getUnInterpolatedU(float u) {
        float f = getMaxU() - minU;
        return (u - minU) / f * 16.0F;
    }

    public float getMinV() {
        ensure();
        return minV;
    }

    public float getMaxV() {
        ensure();
        return maxV;
    }

    public float getInterpolatedV(double v) {
        float f = getMaxV() - minV;
        return minV + f * (float) v / 16.0F;
    }

    public float getUnInterpolatedV(float p_188536_1_) {
        float f = getMaxV() - minV;
        return (p_188536_1_ - minV) / f * 16.0F;
    }

    public String getIconName() {
        return iconName;
    }

    /**
     * Shows the next frame when its time has come (or a blend on the way to it) at the sprite's place in the bound atlas. The modern atlas animates its
     * sprites itself: this runs for a sprite a mod drives, from its own sprite class (OwnSpriteTicks1122).
     */
    public void updateAnimation() {
        AnimationMetadataSection animation = animationMetadata;
        if (animation == null || framesTextureData.isEmpty()) return;
        ++tickCounter;
        int count = animation.getFrameCount() == 0 ? framesTextureData.size() : animation.getFrameCount();
        if (tickCounter >= animation.getFrameTimeSingle(frameCounter)) {
            int before = animation.getFrameIndex(frameCounter);
            frameCounter = (frameCounter + 1) % count;
            tickCounter = 0;
            int now = animation.getFrameIndex(frameCounter);
            if (before != now && now >= 0 && now < framesTextureData.size()) mcc$upload(framesTextureData.get(now));
        } else if (animation.isInterpolate()) {
            int now = animation.getFrameIndex(frameCounter), next = animation.getFrameIndex((frameCounter + 1) % count);
            if (now != next && next >= 0 && next < framesTextureData.size()) {
                double left = 1.0D - (double) tickCounter / (double) animation.getFrameTimeSingle(frameCounter);
                mcc$upload(mcc$blend(framesTextureData.get(now), framesTextureData.get(next), left));
            }
        }
    }

    protected void mcc$upload(int[][] levels) {
        TextureUtil.uploadTextureMipmap(levels, width, height, originX, originY, false, false);
    }

    private int[][] mcc$blend(int[][] now, int[][] next, double left) {
        if (interpolatedFrameData == null || interpolatedFrameData.length != now.length) interpolatedFrameData = new int[now.length][];
        for (int level = 0; level < now.length; level++) {
            if (interpolatedFrameData[level] == null) interpolatedFrameData[level] = new int[now[level].length];
            if (level >= next.length || next[level].length != now[level].length) continue;
            for (int i = 0; i < now[level].length; i++) {
                int a = now[level][i], b = next[level][i];
                interpolatedFrameData[level][i] = a & 0xFF000000 | interpolateColor(left, a >> 16 & 255, b >> 16 & 255) << 16
                        | interpolateColor(left, a >> 8 & 255, b >> 8 & 255) << 8 | interpolateColor(left, a & 255, b & 255);
            }
        }
        return interpolatedFrameData;
    }

    public void setIconWidth(int newWidth) {
        width = newWidth;
    }

    public void setIconHeight(int newHeight) {
        height = newHeight;
    }

    /**
     * Legacy sprite loading from a PNG: the modern atlas loads the texture file of this sprite's name itself, so only the size is kept.
     */
    public void loadSprite(PngSizeInfo sizeInfo, boolean animated) {
        resetSprite();
        width = sizeInfo.pngWidth;
        height = animated ? width : sizeInfo.pngHeight;
    }

    /**
     * 1.8: the sprite from images already read, one per mipmap level (levels may be missing), a strip of square frames when there is an animation.
     */
    public void loadSprite(BufferedImage[] images, AnimationMetadataSection meta) throws java.io.IOException {
        resetSprite();
        int w = images[0].getWidth(), h = images[0].getHeight();
        width = w;
        height = h;
        int[][] pixels = new int[images.length][];
        for (int i = 0; i < images.length; i++) {
            BufferedImage image = images[i];
            if (image == null) continue;
            if (i > 0 && (image.getWidth() != w >> i || image.getHeight() != h >> i)) {
                throw new RuntimeException(String.format("Unable to load miplevel: %d, image is size: %dx%d, expected %dx%d", i, image.getWidth(),
                        image.getHeight(), w >> i, h >> i));
            }
            pixels[i] = new int[image.getWidth() * image.getHeight()];
            image.getRGB(0, 0, image.getWidth(), image.getHeight(), pixels[i], 0, image.getWidth());
        }
        if (meta == null) {
            if (h != w) throw new RuntimeException("broken aspect ratio and not an animation");
            framesTextureData.add(pixels);
            return;
        }
        int frames = h / w;
        height = width;
        if (meta.getFrameCount() > 0) {
            for (int frame : meta.getFrameIndexSet()) {
                if (frame >= frames) throw new RuntimeException("invalid frameindex " + frame);
                allocateFrameTextureData(frame);
                framesTextureData.set(frame, getFrameTextureData(pixels, w, w, frame));
            }
            animationMetadata = meta;
            return;
        }
        List<AnimationFrame> all = Lists.newArrayList();
        for (int frame = 0; frame < frames; frame++) {
            framesTextureData.add(getFrameTextureData(pixels, w, w, frame));
            all.add(new AnimationFrame(frame, -1));
        }
        animationMetadata = new AnimationMetadataSection(all, width, height, meta.getFrameTime(), meta.isInterpolate());
    }

    public void generateMipmaps(int level) {
        if (org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122b.SPRITE_MIPMAPS.listed()) org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122b.fire(org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122b.SPRITE_MIPMAPS, this); // coremod hook site (no-op unless listed)
        List<int[][]> list = Lists.newArrayList();
        for (int i = 0; i < framesTextureData.size(); ++i) {
            int[][] frame = framesTextureData.get(i);
            if (frame != null) {
                try {
                    list.add(TextureUtil.generateMipmapData(level, width, frame));
                } catch (Throwable t) {
                    list.add(frame);
                }
            }
        }
        setFramesTextureData(list);
    }

    protected void allocateFrameTextureData(int index) {
        if (framesTextureData.size() <= index) {
            for (int i = framesTextureData.size(); i <= index; ++i) framesTextureData.add(null);
        }
    }

    protected static int[][] getFrameTextureData(int[][] data, int rows, int columns, int p_147962_3_) {
        int[][] out = new int[data.length][];
        for (int i = 0; i < data.length; ++i) {
            int[] level = data[i];
            if (level != null) {
                out[i] = new int[(rows >> i) * (columns >> i)];
                System.arraycopy(level, p_147962_3_ * out[i].length, out[i], 0, out[i].length);
            }
        }
        return out;
    }

    /**
     * Reads a sprite's frames from its PNG (a vertical strip of square frames is split into its frames), level 0 only: the mipmap levels
     * are filled by {@link #generateMipmaps}.
     */
    public void loadSpriteFrames(legacyconnector.v1_12_2.net.minecraft.client.resources.IResource resource, int mipmaplevels) throws java.io.IOException {
        java.awt.image.BufferedImage image;
        try (java.io.InputStream in = resource.getInputStream()) {
            image = TextureUtil.readBufferedImage(in);
        }
        if (image == null) throw new java.io.IOException("Couldn't read sprite " + iconName);
        int w = image.getWidth(), h = image.getHeight();
        int[] pixels = new int[w * h];
        image.getRGB(0, 0, w, h, pixels, 0, w);
        int levels = Math.max(1, mipmaplevels);
        if (width == 0 || height == 0) {
            width = w;
            height = h > w && h % w == 0 ? w : h;
        }
        // in a mod's own atlas a tall picture without an animation file is one tall sprite, as 1.12.2 read it
        if (h > w && h % w == 0 && (!mcc$standalone || resource.getMetadata("animation") != null)) {
            int frame = w * w;
            for (int i = 0; i < h / w; i++) {
                int[][] data = new int[levels][];
                data[0] = new int[frame];
                System.arraycopy(pixels, i * frame, data[0], 0, frame);
                framesTextureData.add(data);
            }
            AnimationMetadataSection meta = resource.getMetadata("animation");
            if (meta != null && meta.getFrameCount() == 0) {
                List<AnimationFrame> all = Lists.newArrayList();
                for (int i = 0; i < h / w; i++) all.add(new AnimationFrame(i, -1));
                meta = new AnimationMetadataSection(all, w, w, meta.getFrameTime(), meta.isInterpolate());
            }
            animationMetadata = meta;
        } else {
            int[][] data = new int[levels][];
            data[0] = pixels;
            framesTextureData.add(data);
        }
    }

    /**
     * Loads this sprite's frames and size from the texture file of its name, with no atlas around (sprites that generate their pixels from other
     * sprites read their sources this way while the resources are built). False when the file is missing.
     */
    public boolean mcc$loadFromFile(IResourceManager manager) {
        ResourceLocation id = new ResourceLocation(iconName);
        ResourceLocation file = new ResourceLocation(id.getNamespace(), "textures/" + id.getPath() + ".png");
        mcc$pinned = true;
        try (legacyconnector.v1_12_2.net.minecraft.client.resources.IResource resource = manager.getResource(file)) {
            resetSprite();
            width = 0;
            height = 0;
            loadSpriteFrames(resource, 1);
            return !framesTextureData.isEmpty();
        } catch (java.io.IOException | RuntimeException e) {
            return false;
        }
    }

    /** One channel blended between two values (animation interpolation). */
    protected int interpolateColor(double factor, int to, int from) {
        return (int) (factor * (double) to + (1.0D - factor) * (double) from);
    }

    public void clearFramesTextureData() {
        framesTextureData.clear();
    }

    public boolean hasAnimationMetadata() {
        return animationMetadata != null || Client.animated(this);
    }

    public void setFramesTextureData(List<int[][]> newFramesTextureData) {
        framesTextureData = newFramesTextureData;
    }

    protected void resetSprite() {
        framesTextureData = Lists.newArrayList();
        frameCounter = 0;
        tickCounter = 0;
    }

    public String toString() {
        return "TextureAtlasSprite{name='" + iconName + "', frameCount=" + framesTextureData.size() + ", rotated=" + rotated + ", x=" + originX + ", y="
                + originY + ", height=" + height + ", width=" + width + ", u0=" + minU + ", u1=" + maxU + ", v0=" + minV + ", v1=" + maxV + '}';
    }

    public int[][] getFrameTextureData(int index) {
        ensure();
        return index >= 0 && index < framesTextureData.size() ? framesTextureData.get(index) : null;
    }

    public int getFrameCount() {
        ensure();
        return framesTextureData.size();
    }

    // ------------------------------------------------------------------ Forge

    /** Custom sprite loaders cannot feed the modern atlas: such sprites show the texture file of their name. */
    public boolean hasCustomLoader(IResourceManager manager, ResourceLocation location) {
        return false;
    }

    public boolean load(IResourceManager manager, ResourceLocation location, Function<ResourceLocation, TextureAtlasSprite> textureGetter) {
        return true;
    }

    public Collection<ResourceLocation> getDependencies() {
        return Collections.unmodifiableList(java.util.Arrays.asList(dependencies));
    }

    public int getPixelRGBA(int frameIndex, int x, int y) {
        return Client.pixel(this, frameIndex, x, y);
    }

    /** Everything that touches the modern atlas: in a class of its own, so the sprite verifies and loads on a dedicated server. */
    @net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
    private static final class Client {
        static void sync(TextureAtlasSprite self, net.minecraft.client.renderer.texture.TextureAtlasSprite modern) {
            if (modern == null) return;
            self.mcc$pinned = false;
            self.mcc$modern = modern;
            var contents = modern.contents();
            self.mcc$animated = contents.getUniqueFrames().count() > 1 ? contents.name().toString() : null;
            int width = contents.width();
            int height = contents.height();
            self.width = width;
            self.height = height;
            self.originX = modern.getX();
            self.originY = modern.getY();
            self.rotated = false;
            self.minU = modern.getU0();
            self.maxU = modern.getU1();
            self.minV = modern.getV0();
            self.maxV = modern.getV1();
            self.framesTextureData = Lists.newArrayList();
            try {
                var image = contents.getOriginalImage();
                if (image != null) {
                    int frames = Math.max(1, image.getHeight() / Math.max(1, height));
                    int w = Math.min(width, image.getWidth());
                    for (int frame = 0; frame < frames; frame++) {
                        int[] pixels = new int[width * height];
                        for (int y = 0; y < height && frame * height + y < image.getHeight(); y++) {
                            for (int x = 0; x < w; x++) {
                                int abgr = image.getPixelRGBA(x, frame * height + y);
                                pixels[y * width + x] = abgr & 0xFF00FF00 | (abgr >> 16 & 255) | (abgr & 255) << 16;
                            }
                        }
                        self.framesTextureData.add(new int[][] {pixels});
                    }
                }
            } catch (RuntimeException e) {
                // pixels not available (the image was released); the sprite still has its position
            }
        }

        static void lookUp(TextureAtlasSprite self) {
            sync(self, Sprites1122.sprite(self.getIconName()));
        }

        static net.minecraft.client.renderer.texture.TextureAtlasSprite modern(TextureAtlasSprite self) {
            // a private sprite keeps its own uv range (the atlas has no sprite of its name: syncing gave it the missing sprite's)
            if (self.mcc$modern == null && !self.mcc$ownSheet && !self.mcc$standalone) {
                // Model texture getters can return a private sprite already placed within a stitched sheet.
                // Let its own UV and pixel callbacks describe that region before resolving a texture by name.
                if (!self.mcc$pinned && self.width > 0 && self.height > 0) {
                    self.mcc$pinned = true;
                    try {
                        self.mcc$modern = org.kylebeep.legacyconnector.v1_12_2.client.SpriteRegion1122.of(self);
                    } finally {
                        self.mcc$pinned = false;
                    }
                }
                if (self.mcc$modern == null) lookUp(self);
            }
            return self.mcc$modern;
        }

        static boolean animated(TextureAtlasSprite self) {
            var m = modern(self);
            return m != null && m.contents().getUniqueFrames().count() > 1;
        }

        static int pixel(TextureAtlasSprite self, int frameIndex, int x, int y) {
            var m = modern(self);
            return m == null ? 0 : m.getPixelRGBA(frameIndex, x, y);
        }
    }
}
