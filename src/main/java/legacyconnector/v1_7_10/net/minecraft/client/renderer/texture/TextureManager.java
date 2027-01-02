package legacyconnector.v1_7_10.net.minecraft.client.renderer.texture;

import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import org.kylebeep.legacyconnector.v1_7_10.client.DisplayLists;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;
import org.kylebeep.legacyconnector.v1_7_10.client.TextureLocations;

/** Binding a texture just records it in the render context; modern draw calls name their texture explicitly. */
public class TextureManager implements ITickable, legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManagerReloadListener {
    /** Textures by location (1.7.10's map; mods look it up by reflection to replace or drop a texture). */
    private final java.util.Map mapTextureObjects = new java.util.HashMap();
    public static final TextureManager INSTANCE = new TextureManager();

    public TextureManager() {}

    /** 1.7.10's constructor (a mod's own manager, e.g. one that watches what an item renderer binds). The host loads the textures, so the resources are not read here. */
    public TextureManager(legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManager resources) {}

    public void bindTexture(ResourceLocation location) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("TM.bindTexture", location);
        if (location == null) return; // legacy renderers with an unset texture keep the previous one
        // a texture a mod made earlier on this loader thread is no longer the bound one
        if (org.kylebeep.legacyconnector.v1_7_10.client.PendingTextures.bound() != 0) org.kylebeep.legacyconnector.v1_7_10.client.PendingTextures.noteBind(0);
        mcc$flush();
        var modern = TextureLocations.modern(location);
        // a mod's own atlas: its sprites are in the modern block atlas
        if (mcc$modAtlases.contains(modern)) modern = net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS;
        // 1.7.10 loaded an unknown location into its map here, so getTexture(location) answers after a bind (shader uniforms read its GL id)
        if (!mapTextureObjects.containsKey(location)) mapTextureObjects.put(location, new org.kylebeep.legacyconnector.v1_7_10.client.ModernTextureObject(modern));
        RenderContext.bindTexture(modern);
    }

    /** 1.4.7 and 1.5.2 (RenderEngine.bindTexture(int)): a texture by the OpenGL id {@link #getTexture} returned. */
    public void bindTexture(int glId) {
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("TM.bindTexture", glId);
        glId = mcc$resolve(glId);
        String viaPath = mcc$handlePaths.get(glId);
        if (viaPath != null) mcc$lastPath = viaPath; // a TextureFX binds the id getTexture(path) gave it: Animations147 learns the sheet from the path
        if (org.kylebeep.legacyconnector.core.pack.GeneratedPack.building()) return;
        int id = glId;
        if (DisplayLists.recording() && DisplayLists.recordBind(null, false, () -> bindTexture(id))) return;
        var named = mcc$handles.get(glId);
        if (named != null) {
            // a texture of a mod that the game has not loaded yet: bound by location, which loads it
            bindTexture(named);
            // a 1.4.7 index sheet bound through its id: drawn rectangles are tiles of it, as after bindTexture(String) (the icon of
            // Forestry's hydration ledger, a tile of /gui/items.png, drew a piece of the whole atlas)
            if (viaPath != null && viaPath.indexOf(':') < 0 && viaPath.endsWith(".png")) RenderContext.setSheet(viaPath);
            return;
        }
        com.mojang.blaze3d.systems.RenderSystem.setShaderTexture(0, glId);
    }

    /** Forge 1.5.2 (RenderEngine): textures are string paths, resolved by Textures152. */
    public void bindTexture(String path) {
        path = org.kylebeep.legacyconnector.v1_6_4.bridge.Textures152.file(path);
        if (org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.on) org.kylebeep.legacyconnector.client.renderoracle.RenderTrace.op("TM.bindTexture", path);
        mcc$lastPath = path;
        // Forge 1.4.7 drew the vertices collected so far with the old texture before the new one was bound (a block renderer binds a
        // sheet per part while the chunk's Tessellator is drawing): the captured quads must keep the sheet they were added under
        if (RenderContext.capturing()) {
            var t = legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator.mcc$get$instance();
            t.mcc$flush();
        }
        bindTexture(org.kylebeep.legacyconnector.v1_6_4.bridge.Textures152.location(path));
        // a 1.4.7 index sheet: tessellator UVs are tile positions of this image, not atlas UVs (IsbrhQuads maps them to the cut tiles)
        if (path != null && path.indexOf(':') < 0 && path.endsWith(".png")
                && !org.kylebeep.legacyconnector.v1_6_4.bridge.Textures152.boundAsAtlas(path)) RenderContext.setSheet(path);
    }

    /** The last path given to {@code bindTexture(String)} or {@code getTexture(String)} (Animations147 learns an animated tile's sheet from it). */
    public static volatile String mcc$lastPath;

    /** 1.4.7: the texture pack list (RenderEngine.texturePack). */
    public legacyconnector.v1_6_4.net.minecraft.client.texturepacks.TexturePackList texturePack = new legacyconnector.v1_6_4.net.minecraft.client.texturepacks.TexturePackList();

    /**
     * Phantom field: 1.2.5 and 1.4.7 {@code RenderEngine.textureList}, the animated tiles ({@link #mcc$get$textureList}; mods reach it by field
     * position or name and add their {@code TextureFX} to it).
     */
    @Deprecated
    private java.util.List textureList;

    public static java.util.List mcc$get$textureList(TextureManager engine) {
        return org.kylebeep.legacyconnector.v1_6_4.bridge.Animations147.liveList();
    }

    /** Replacing the list registers the animations it holds (the layer keeps its own list). */
    public static void mcc$set$textureList(TextureManager engine, java.util.List list) {
        if (list != null) for (Object fx : list) org.kylebeep.legacyconnector.v1_6_4.bridge.Animations147.register(fx);
    }

    /** 1.4.7 (RenderEngine.registerTextureFX): an animated tile. */
    public void registerTextureFX(legacyconnector.v1_6_4.net.minecraft.client.renderer.texturefx.TextureFX fx) {
        org.kylebeep.legacyconnector.v1_6_4.bridge.Animations147.register(fx);
    }

    /** 1.5.2's cached binding is not tracked here (every bind goes through the render context). */
    public void resetBoundTexture() {
    }

    /** 1.5.2 RenderEngine.getTexture(path): the OpenGL id of a texture, 0 until it is loaded. */
    public int getTexture(String name) {
        String path = org.kylebeep.legacyconnector.v1_6_4.bridge.Textures152.file(name);
        mcc$lastPath = path;
        org.kylebeep.legacyconnector.v1_6_4.bridge.SheetWrites147.seen(path);
        var modern = TextureLocations.modern(org.kylebeep.legacyconnector.v1_6_4.bridge.Textures152.location(path));
        var mc = net.minecraft.client.Minecraft.getInstance();
        // a mod asking during its own initialization (Railcraft's animated tiles keep the id in their constructor) has no texture manager yet: it gets a handle.
        // So does a block renderer on a chunk-rebuild thread (a 1.4.7 one asks for /terrain.png's id): the texture manager and the GL ids belong to
        // the render thread (asking there threw and the whole block was not drawn); bindTexture(int) maps the handle back to the location.
        var tex = mc == null || mc.getTextureManager() == null || !com.mojang.blaze3d.systems.RenderSystem.isOnRenderThreadOrInit() ? null
                : mc.getTextureManager().getTexture(modern, null);
        if (tex != null) {
            // draws of the legacy GUI code name their texture through the render context, so the id is mapped back to its location when it is bound
            mcc$handles.putIfAbsent(tex.getId(), org.kylebeep.legacyconnector.v1_6_4.bridge.Textures152.location(path));
            if (path != null) mcc$handlePaths.put(tex.getId(), path);
            return tex.getId();
        }
        // not loaded yet (a mod's GUI image is first bound through this id): a handle that bindTexture(int) maps back to the location
        var location = org.kylebeep.legacyconnector.v1_6_4.bridge.Textures152.location(path);
        return mcc$handleIds.computeIfAbsent(location, l -> {
            int id = 0x40000000 + mcc$nextHandle.getAndIncrement(); // several threads may ask at once
            mcc$handles.put(id, l);
            if (path != null) mcc$handlePaths.put(id, path);
            return id;
        });
    }

    /**
     * 1.4.7 and 1.5.2 (RenderEngine.allocateAndSetupTexture): a GL texture made from an image the mod built itself (ComputerCraft's terminal
     * font sheet), nearest filtered and repeating, returned as its OpenGL id; the mod binds it later with {@code glBindTexture} or
     * {@code bindTexture(int)}.
     */
    public int allocateAndSetupTexture(java.awt.image.BufferedImage image) {
        if (image == null) return 0;
        if (!com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) {
            // made while mods load (no GL context): a handle, uploaded when the mod first binds it
            int handle = 0x50000000 + mcc$images.size();
            mcc$images.put(handle, image);
            return handle;
        }
        return mcc$upload(image);
    }

    private final java.util.Map<Integer, java.awt.image.BufferedImage> mcc$images = new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.Map<Integer, Integer> mcc$uploaded = new java.util.concurrent.ConcurrentHashMap<>();

    /** The real GL id for an {@link #allocateAndSetupTexture} handle (the image is uploaded on first use, on the render thread); other ids unchanged. */
    public int mcc$resolve(int id) {
        if (org.kylebeep.legacyconnector.v1_7_10.client.PendingTextures.isPending(id)) return org.kylebeep.legacyconnector.v1_7_10.client.PendingTextures.resolve(id); // made on a loader thread
        if (id < 0x50000000 || id >= 0x60000000) return id;
        Integer real = mcc$uploaded.get(id);
        if (real != null) return real;
        var img = mcc$images.get(id);
        if (img == null || !com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) return 0;
        real = mcc$upload(img);
        mcc$uploaded.put(id, real);
        return real;
    }

    /**
     * 1.2.5 {@code RenderEngine.createTextureFromBytes(pixels, width, height, textureId)} (Twilight Forest's animated tiles): puts ARGB pixels into the texture that
     * {@link #allocateAndSetupTexture} handed out. Without a GL context (mods load) the pixels replace the handle's image, uploaded when the texture is first used.
     */
    public void createTextureFromBytes(int[] pixels, int width, int height, int textureId) {
        if (pixels == null || width <= 0 || height <= 0 || pixels.length < width * height) return;
        java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(width, height, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, width, height, pixels, 0, width);
        if (textureId >= 0x50000000 && textureId < 0x60000000) {
            mcc$images.put(textureId, image);
            Integer real = mcc$uploaded.remove(textureId);
            if (real != null && com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) {
                mcc$uploadInto(real, image);
                mcc$uploaded.put(textureId, real);
            }
        } else if (textureId > 0 && com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) {
            mcc$uploadInto(textureId, image);
        }
    }

    private int mcc$upload(java.awt.image.BufferedImage image) {
        return mcc$uploadInto(org.kylebeep.legacyconnector.v1_7_10.client.TextureNames.next(), image);
    }

    /**
     * 1.4.7 and 1.5.2 ({@code RenderEngine.setupTexture(image, id)}, {@code createTextureFromBytes(pixels, w, h, id)}): the pixels of an image a mod made earlier
     * are replaced. A handle from {@link #allocateAndSetupTexture} is re-pointed to the new image (uploaded on its next bind); a real GL id is filled
     * now when called on the render thread, and left as it is otherwise (no GL context to write into).
     */
    public void mcc$replaceImage(int id, java.awt.image.BufferedImage image) {
        if (image == null || id <= 0) return;
        if (id >= 0x50000000 && id < 0x60000000) {
            mcc$images.put(id, image);
            Integer real = mcc$uploaded.remove(id);
            if (real != null && com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) com.mojang.blaze3d.platform.GlStateManager._deleteTexture(real);
            return;
        }
        if (id < 0x40000000 && com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) mcc$uploadInto(id, image);
    }

    /** The id {@link #bindTexture(int)} resolves to this location (the handle {@link #getTexture(String)} hands out for a texture that is not loaded yet). */
    public int mcc$handleFor(ResourceLocation location) {
        return mcc$handleIds.computeIfAbsent(location, l -> {
            int id = 0x40000000 + mcc$nextHandle.getAndIncrement(); // several threads may ask at once
            mcc$handles.put(id, l);
            return id;
        });
    }

    private int mcc$uploadInto(int id, java.awt.image.BufferedImage image) {
        int w = image.getWidth(), h = image.getHeight();
        int[] argb = image.getRGB(0, 0, w, h, null, 0, w);
        com.mojang.blaze3d.platform.GlStateManager._bindTexture(id);
        RenderContext.mcc$boundById(id);
        com.mojang.blaze3d.platform.TextureUtil.prepareImage(id, 0, w, h);
        try (var nat = new com.mojang.blaze3d.platform.NativeImage(w, h, false)) {
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int c = argb[y * w + x];
                    nat.setPixelRGBA(x, y, (c & 0xFF00FF00) | ((c >> 16) & 0xFF) | ((c & 0xFF) << 16));
                }
            }
            nat.upload(0, 0, 0, false);
        }
        com.mojang.blaze3d.platform.GlStateManager._texParameter(3553, 10241, 9728);
        com.mojang.blaze3d.platform.GlStateManager._texParameter(3553, 10240, 9728);
        com.mojang.blaze3d.platform.GlStateManager._texParameter(3553, 10242, 10497);
        com.mojang.blaze3d.platform.GlStateManager._texParameter(3553, 10243, 10497);
        return id;
    }

    /** The location a {@link #getTexture(String)} handle (an id that is not a GL texture yet) stands for, or null for a real GL id. */
    public ResourceLocation mcc$handleLocation(int glId) {
        return glId >= 0x40000000 ? mcc$handles.get(glId) : null;
    }

    /** A texture was bound by the id {@code getTexture(path)} gave: its path becomes the last one seen (a sheet's animation finds its sheet that way). */
    public void mcc$noteBinding(int glId) {
        String path = mcc$handlePaths.get(glId);
        if (path != null) mcc$lastPath = path;
    }

    /**
     * Raw {@code glBindTexture(GL_TEXTURE_2D, renderEngine.getTexture("/terrain.png"))}, 1.4.7's usual way of binding: one of the two vanilla sheets is the
     * stitched atlas here, drawn from by tile position, as after {@link #bindTexture(int)}. Whether this id was one.
     */
    public boolean mcc$bindSheet(int glId) {
        String path = mcc$handlePaths.get(glId);
        if (path == null || !org.kylebeep.legacyconnector.v1_6_4.bridge.Textures152.isVanillaSheet(path)) return false;
        var location = mcc$handles.get(glId);
        if (location == null) return false;
        bindTexture(location);
        if (!org.kylebeep.legacyconnector.v1_6_4.bridge.Textures152.boundAsAtlas(path)) RenderContext.setSheet(path);
        return true;
    }

    /** Raw GL calls that follow the bind of a handle (a tile written into the sheet, a size query) mean its texture too: bound for real, once it is loaded. */
    public void mcc$bindReal(ResourceLocation location) {
        var manager = net.minecraft.client.Minecraft.getInstance().getTextureManager();
        var texture = manager == null ? null : manager.getTexture(TextureLocations.modern(location), null);
        if (texture != null) com.mojang.blaze3d.platform.GlStateManager._bindTexture(texture.getId());
    }

    /** Binds a handle {@link #getTexture(String)} gave out for a texture the game had not loaded; any other id is left alone. */
    public void mcc$bindHandle(int glId) {
        if (mcc$handles.containsKey(glId)) bindTexture(glId);
    }

    private final java.util.Map<Integer, String> mcc$handlePaths =new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.Map<Integer, ResourceLocation> mcc$handles = new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.Map<ResourceLocation, Integer> mcc$handleIds = new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.concurrent.atomic.AtomicInteger mcc$nextHandle = new java.util.concurrent.atomic.AtomicInteger();

    private final java.util.Set<net.minecraft.resources.ResourceLocation> mcc$modAtlases = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** 1.7.10 loaded the texture right away; a mod's atlas registers its items' icons then (see TextureMap#loadTexture). */
    public boolean loadTickableTexture(ResourceLocation location, ITickableTextureObject texture) {
        if (!loadTexture(location, texture)) return false;
        if (!(texture instanceof TextureMap) && !mcc$tickables.contains(texture)) mcc$tickables.add(texture); // the atlas is the game's and animates itself
        return true;
    }

    /** The block and item atlases (mods look sprites up by name through them); other textures are not tracked. */
    public ITextureObject getTexture(ResourceLocation location) {
        if (location == null) return null;
        String path = location.getResourcePath();
        if (path.equals("textures/atlas/blocks.png")) return org.kylebeep.legacyconnector.v1_7_10.Assets1710.blockAtlas();
        if (path.equals("textures/atlas/items.png")) return org.kylebeep.legacyconnector.v1_7_10.Assets1710.itemAtlas();
        return (ITextureObject) mapTextureObjects.get(location);
    }

    /** Atlases loaded through {@link #loadTextureMap}, by texture type (0 blocks and 1 items always name the vanilla atlases). */
    private final java.util.Map<Integer, ResourceLocation> mapTextureMapTypes = new java.util.HashMap<>();

    public ResourceLocation getResourceLocation(int spriteIndex) {
        if (spriteIndex > 1) {
            ResourceLocation custom = mapTextureMapTypes.get(spriteIndex);
            if (custom != null) return custom;
        }
        return new ResourceLocation(spriteIndex == 0 ? "textures/atlas/blocks.png" : "textures/atlas/items.png");
    }

    /** Loads a mod's own atlas and remembers it as the atlas of its texture type. */
    public boolean loadTextureMap(ResourceLocation location, TextureMap map) {
        if (!loadTickableTexture(location, map)) return false;
        mapTextureMapTypes.put(map.getTextureType(), location);
        return true;
    }

    private int mcc$dynamicCount;

    /**
     * Registers a texture object under a location so legacy code can bind it. Atlases and dynamic textures map to their modern
     * counterparts; any other object (SimpleTexture, a mod's own texture class) loads itself as in 1.7.10 (on the render thread,
     * later if called elsewhere) and is registered as a modern texture showing its GL texture. A load failing with an
     * IOException leaves the missing texture there and answers false, as 1.7.10 did.
     */
    public boolean loadTexture(ResourceLocation location, ITextureObject texture) {
        if (location == null || texture == null) return false;
        if (texture instanceof TextureMap map) {
            mapTextureObjects.put(location, map);
            mcc$modAtlases.add(TextureLocations.modern(location.getResourceDomain(), location.getResourcePath()));
            try {
                map.loadTexture(null);
            } catch (RuntimeException e) {
                TextureMap.logger.warn("Loading atlas {} failed: {}", location, e.toString());
            }
            return true;
        }
        var modern = TextureLocations.modern(location.getResourceDomain(), location.getResourcePath());
        if (texture instanceof DynamicTexture dynamic) {
            mapTextureObjects.put(location, dynamic);
            mcc$pending.put(modern, dynamic);
            mcc$flush();
            return true;
        }
        mapTextureObjects.put(location, texture);
        var manager = net.minecraft.client.Minecraft.getInstance() == null ? null : net.minecraft.client.Minecraft.getInstance().getTextureManager();
        if (manager == null || !com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) {
            synchronized (mcc$pendingObjects) {
                mcc$pendingObjects.put(location, texture);
            }
            com.mojang.blaze3d.systems.RenderSystem.recordRenderCall(this::mcc$flushObjects);
            return true;
        }
        return mcc$register(manager, location, modern, texture);
    }

    /**
     * 1.7.10 loaded every known texture again. The game reloads its own ones itself, so only the texture objects mods registered are loaded here (a
     * mod that calls this wants its own textures again).
     */
    @Override
    public void onResourceManagerReload(legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManager manager) {
        for (Object known : new java.util.ArrayList<Object>(mapTextureObjects.entrySet())) {
            var entry = (java.util.Map.Entry<?, ?>) known;
            if (entry.getValue() instanceof org.kylebeep.legacyconnector.v1_7_10.client.ModernTextureObject) continue;
            loadTexture((ResourceLocation) entry.getKey(), (ITextureObject) entry.getValue());
        }
    }

    /** Texture objects registered off the render thread or before the client's texture manager existed. */
    private final java.util.Map<ResourceLocation, ITextureObject> mcc$pendingObjects = new java.util.LinkedHashMap<>();

    private void mcc$flushObjects() {
        var manager = net.minecraft.client.Minecraft.getInstance().getTextureManager();
        if (manager == null) return;
        java.util.List<java.util.Map.Entry<ResourceLocation, ITextureObject>> entries;
        synchronized (mcc$pendingObjects) {
            entries = new java.util.ArrayList<>(mcc$pendingObjects.entrySet());
            mcc$pendingObjects.clear();
        }
        for (var e : entries) {
            ResourceLocation location = e.getKey();
            if (mapTextureObjects.get(location) != e.getValue()) continue; // replaced or deleted meanwhile
            mcc$register(manager, location, TextureLocations.modern(location.getResourceDomain(), location.getResourcePath()), e.getValue());
        }
    }

    private boolean mcc$register(net.minecraft.client.renderer.texture.TextureManager manager, ResourceLocation location,
            net.minecraft.resources.ResourceLocation modern, ITextureObject texture) {
        var wrapper = org.kylebeep.legacyconnector.v1_7_10.client.LegacyGlTexture.of(texture);
        try {
            manager.register(modern, wrapper);
        } catch (RuntimeException | LinkageError e) {
            TextureMap.logger.warn("Registering texture {} ({}) failed", location, texture.getClass().getName(), e);
            manager.register(modern, net.minecraft.client.renderer.texture.MissingTextureAtlasSprite.getTexture());
        }
        if (manager.getTexture(modern, null) != wrapper) {
            mapTextureObjects.put(location, TextureUtil.missingTexture);
            return false;
        }
        return true;
    }

    /** Forgets a texture and frees its GL texture. */
    public void deleteTexture(ResourceLocation location) {
        if (location == null) return;
        Object old = mapTextureObjects.remove(location);
        var manager = net.minecraft.client.Minecraft.getInstance().getTextureManager();
        if (old != null && manager != null) manager.release(TextureLocations.modern(location.getResourceDomain(), location.getResourcePath()));
    }

    private final java.util.List<ITickable> mcc$tickables = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** As the game each client tick: a mod's animated texture draws its next frame. One that fails is not asked again. */
    @Override
    public void tick() {
        for (ITickable texture : mcc$tickables) {
            try {
                texture.tick();
            } catch (RuntimeException | LinkageError e) {
                mcc$tickables.remove(texture);
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/TextureTick").warn("{} stopped animating", texture.getClass().getName(), e);
            }
        }
    }

    /** Mods create dynamic textures while loading, before the client's texture manager exists: those wait here. */
    private final java.util.Map<net.minecraft.resources.ResourceLocation, DynamicTexture> mcc$pending = new java.util.LinkedHashMap<>();

    private synchronized void mcc$flush() {
        if (mcc$pending.isEmpty()) return;
        if (!com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) {
            // the modern texture manager is render-thread only (its map is not synchronized): register there
            com.mojang.blaze3d.systems.RenderSystem.recordRenderCall(this::mcc$flush);
            return;
        }
        var manager = net.minecraft.client.Minecraft.getInstance().getTextureManager();
        if (manager == null) return;
        mcc$pending.forEach((id, texture) -> manager.register(id, texture.mcc$modern()));
        mcc$pending.clear();
    }

    public ResourceLocation getDynamicTextureLocation(String name, DynamicTexture texture) {
        ResourceLocation location = new ResourceLocation("legacyconnector", "dynamic/" + name.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_") + mcc$dynamicCount++);
        loadTexture(location, texture);
        return location;
    }

    /** 1.5.2's {@code RenderEngine.textureMapBlocks} (a public field there; Forestry's texture manager reads it): the blocks atlas legacy code registers into. */
    public static TextureMap mcc$get$textureMapBlocks(TextureManager manager) {
        return org.kylebeep.legacyconnector.v1_7_10.Assets1710.blockAtlas();
    }

    /** 1.5.2's {@code RenderEngine.textureMapItems}. */
    public static TextureMap mcc$get$textureMapItems(TextureManager manager) {
        return org.kylebeep.legacyconnector.v1_7_10.Assets1710.itemAtlas();
    }
}
