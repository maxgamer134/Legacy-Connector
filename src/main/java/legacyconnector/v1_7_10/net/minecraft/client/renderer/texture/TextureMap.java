package legacyconnector.v1_7_10.net.minecraft.client.renderer.texture;

import java.util.LinkedHashMap;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import org.kylebeep.legacyconnector.v1_7_10.Assets1710;

/**
 * The icon register mods see while registering block (type 0) and item (type 1) icons. Names become modern sprite ids
 * (see Assets1710.texture); sprites mods create themselves ({@link #setTextureEntry}) are kept for pack generation.
 */
public class TextureMap extends AbstractTexture implements IIconRegister, ITickableTextureObject {
    public static final ResourceLocation locationBlocksTexture = new ResourceLocation("textures/atlas/blocks.png");
    public static final ResourceLocation locationItemsTexture = new ResourceLocation("textures/atlas/items.png");

    /** Mods attach log filters to it (INpureCore silences the stitching messages). */
    public static final org.apache.logging.log4j.Logger logger = org.apache.logging.log4j.LogManager.getLogger("TextureMap");

    protected final int textureType;
    protected final String basePath;
    /** Forge 1.5.2's name of the atlas ("terrain" for blocks, "items" for items): mods compare it in their texture stitch handlers. */
    public final String textureName;
    protected Map mapRegisteredSprites = new LinkedHashMap();
    /** 1.7.10's private map of the sprites stitched into the atlas (mods list the icons by reflection): the registered ones, which are all stitched. */
    private final Map mapUploadedSprites = mapRegisteredSprites;
    /** What every name the atlas does not have gives: mods compare icons with it by identity. */
    private final TextureAtlasSprite missingImage = TextureAtlasSprite.makeAtlasSprite("minecraft:missingno");
    /** Phantom: the registered sprites that have frames (redirected to {@link #mcc$get$listAnimatedSprites}). */
    @Deprecated
    private java.util.List listAnimatedSprites;

    public static java.util.List mcc$get$listAnimatedSprites(TextureMap map) {
        java.util.List<Object> out = new java.util.ArrayList<>();
        synchronized (map) {
            for (Object o : map.mapRegisteredSprites.values()) if (o instanceof TextureAtlasSprite sprite && sprite.hasAnimationMetadata()) out.add(sprite);
        }
        return out;
    }

    public static void mcc$set$listAnimatedSprites(TextureMap map, java.util.List value) {
    }

    /** One tick of every sprite with frames. The game runs its atlas's own frames; a sprite whose class draws its frames itself draws the next one. */
    public void updateAnimations() {
        TextureUtil.bindTexture(getGlTextureId());
        for (Object o : mcc$get$listAnimatedSprites(this)) ((TextureAtlasSprite) o).updateAnimation();
    }

    /** The icons whose class was handed its picture in this stitch, and the files that came out of it ({@code LegacySprites.askOwn}). */
    public final java.util.Set<TextureAtlasSprite> mcc$asked = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    public final Map<String, java.util.function.Supplier<byte[]>> mcc$made = new java.util.HashMap<>();

    protected int mipmapLevels;
    protected int anisotropicFiltering = 1;

    public TextureMap(int textureType, String basePath) {
        this(textureType, basePath, false);
    }

    public TextureMap(int textureType, String basePath, boolean skipFirst) {
        this.textureType = textureType;
        this.basePath = basePath;
        missingImage.mcc$legacyName = "missingno";
        this.textureName = textureType == 0 ? "terrain" : textureType == 1 ? "items" : (basePath == null ? "" : basePath.replaceAll(".*/", ""));
        if (textureType != 0 && textureType != 1) MOD_MAPS.put(textureType, this);
    }

    /**
     * Atlases mods made themselves, by texture type (Fisk's Heroes' suit icons, in textures/items/heroes): the items whose
     * sprite number names one register their icons in it. Their textures are stitched into the modern atlas with the
     * mod's other item and block textures, so only their names differ.
     */
    private static final Map<Integer, TextureMap> MOD_MAPS = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The texture folders (below {@code textures/}, without a trailing slash) of the mods' own atlases that are neither the block nor the item
     * folders: the generated pack adds each to the modern block atlas as a directory source, so the icons a mod registers there later find their sprite.
     */
    public static java.util.Set<String> mcc$extraFolders() {
        java.util.Set<String> out = new java.util.TreeSet<>();
        for (TextureMap map : MOD_MAPS.values()) {
            String base = map.basePath == null ? "" : map.basePath;
            if (base.startsWith("textures/")) base = base.substring("textures/".length());
            while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
            if (base.isEmpty() || base.equals("items") || base.equals("blocks") || base.startsWith("items/") || base.startsWith("blocks/")) continue;
            out.add(base);
        }
        return out;
    }

    /**
     * The sprite ids ("domain:folder/name", the file being {@code textures/folder/name.png}) of every icon registered so far in the block
     * and item atlases and in mods' own atlases: a pack that cannot list its files (a mod's custom pack) lists these, so the modern
     * atlas finds the icons only that pack has.
     */
    public static java.util.Set<String> mcc$spriteIds() {
        java.util.Set<String> out = new java.util.HashSet<>();
        java.util.List<TextureMap> maps = new java.util.ArrayList<>(MOD_MAPS.values());
        try {
            maps.add(org.kylebeep.legacyconnector.v1_7_10.Assets1710.blockAtlas());
            maps.add(org.kylebeep.legacyconnector.v1_7_10.Assets1710.itemAtlas());
        } catch (RuntimeException | LinkageError e) {
            // no atlases yet
        }
        for (TextureMap map : maps) {
            if (map == null) continue;
            Object[] sprites;
            synchronized (map) {
                sprites = map.mapRegisteredSprites.values().toArray();
            }
            for (Object o : sprites) {
                if (o instanceof TextureAtlasSprite sprite && sprite.mcc$modernName() != null && sprite.mcc$modernName().indexOf(':') > 0) out.add(sprite.mcc$modernName());
            }
        }
        return out;
    }

    /** Whether the mod has given this atlas to the texture manager. */
    private volatile boolean mcc$loaded;

    /**
     * 1.7.10 loaded every texture again once all mods had started: an atlas a mod made before it registered its {@code TextureStitchEvent} handler
     * got its icons only then.
     */
    public static void mcc$loadOwnAgain() {
        for (TextureMap map : MOD_MAPS.values()) {
            if (!map.mcc$loaded) continue;
            try {
                map.loadTexture(null);
            } catch (RuntimeException | LinkageError e) {
                logger.warn("Loading atlas {} again failed: {}", map.basePath, e.toString());
            }
        }
    }

    /** The atlas of a sprite number: a mod's own, or the item atlas as 1.7.10 used for any type but blocks. */
    public static TextureMap mcc$forSpriteNumber(int spriteNumber, TextureMap blocks, TextureMap items) {
        if (spriteNumber == 0) return blocks;
        TextureMap own = MOD_MAPS.get(spriteNumber);
        return own != null ? own : items;
    }

    /** The registered sprites by the name they report ({@code getIconName}), which a mod may have chosen apart from the name of the entry. */
    private final Map<String, TextureAtlasSprite> mcc$reported = new java.util.concurrent.ConcurrentHashMap<>();
    /** The ids of names no atlas has registered, see {@link #mcc$spriteId}. */
    private final Map<String, String> mcc$unregistered = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The sprite id behind the name an icon reports: that of the icon registered under it, in the block or item atlas (the one asked for first) or a mod's own.
     * What an icon class adds for a part of its sheet ("chisel:technical/fan|0.0") stays behind the id. A name nobody registered is named as registering it
     * would; one that is a sprite id stays.
     */
    public static String mcc$spriteId(String reported, boolean block) {
        if (reported == null) return null;
        int bar = reported.indexOf('|');
        String name = bar > 0 ? reported.substring(0, bar) : reported;
        if (name.isEmpty() || name.endsWith("missingno")) return reported;
        TextureMap blocks = org.kylebeep.legacyconnector.v1_7_10.Assets1710.blockAtlas(), items = org.kylebeep.legacyconnector.v1_7_10.Assets1710.itemAtlas();
        TextureMap first = block ? blocks : items, second = block ? items : blocks;
        TextureAtlasSprite sprite = first == null ? null : first.mcc$reported.get(name);
        if (sprite == null && second != null) sprite = second.mcc$reported.get(name);
        if (sprite == null) for (TextureMap own : MOD_MAPS.values()) if ((sprite = own.mcc$reported.get(name)) != null) break;
        String id;
        if (sprite != null) {
            id = sprite.mcc$modernName();
        } else {
            String path = name.substring(name.indexOf(':') + 1);
            boolean isId = name.indexOf(':') > 0 && (path.startsWith("blocks/") || path.startsWith("items/") || path.startsWith("block/") || path.startsWith("item/"));
            if (isId || TextureAtlasSprite.mcc$MADE.contains(name)) return reported;
            id = first == null ? Assets1710.texture(name, block) : first.mcc$unregistered.computeIfAbsent(name, first::id);
        }
        return bar > 0 ? id + reported.substring(bar) : id;
    }

    /** {@link #id} of a name being registered, whose file 1.7.10 read under exactly that name ({@code completeResourceLocation}). */
    private String registeredId(String name) {
        String id = id(name);
        int colon = name.indexOf(':'), modern = id == null ? -1 : id.indexOf(':');
        if (modern > 0 && basePath != null) {
            String file = basePath + "/" + name.substring(colon + 1) + ".png", path = "textures/" + id.substring(modern + 1) + ".png";
            // a name that became another file (a renamed one of the game's) is not the same file written differently
            if (org.kylebeep.legacyconnector.core.Ids.normalizePath(file).equals(path)) {
                org.kylebeep.legacyconnector.v1_7_10.PackNames.note(colon < 0 ? "minecraft" : name.substring(0, colon).toLowerCase(java.util.Locale.ROOT), file,
                        id.substring(0, modern), path);
            }
        }
        return id;
    }

    private String id(String name) {
        if ((textureType == 0 || textureType == 1) && name != null) name = mcc$derivedName(name, textureType == 0 ? "blocks/" : "items/");
        String sub = basePath == null ? "" : basePath.startsWith("textures/") ? basePath.substring("textures/".length()) : basePath;
        if (textureType != 0 && textureType != 1 && name != null && !sub.isEmpty() && !(sub.startsWith("items/") || sub.startsWith("blocks/")
                || sub.equals("items") || sub.equals("blocks"))) {
            // a mod's atlas over a folder of its own (Fisk's Heroes' effect icons in textures/icons): the pack's block atlas gets that folder
            // as a source (see mcc$extraFolders), so the sprite is named after it
            int colon = name.indexOf(':');
            String domain = colon < 0 ? "minecraft" : org.kylebeep.legacyconnector.core.Ids.namespace(name.substring(0, colon));
            return domain + ":" + sub + "/" + org.kylebeep.legacyconnector.core.Ids.normalizePath(colon < 0 ? name : name.substring(colon + 1));
        }
        if (textureType == 0 || textureType == 1 || name == null || !(sub.startsWith("items/") || sub.startsWith("blocks/"))) {
            if (textureType == 0 && name != null) {
                // an icon of another version's add-on registered the 1.7.10 parent's way, whose art that add-on names in its own blockstate
                int colon = name.indexOf(':');
                String other = colon <= 0 ? null : org.kylebeep.legacyconnector.v1_7_10.client.LegacySprites.otherVersionSprite(name.substring(0, colon), name.substring(colon + 1));
                if (other != null) return other;
            }
            return Assets1710.texture(name, textureType == 0);
        }
        // a mod's atlas below textures/items or textures/blocks: its sprites are in the modern atlas under that folder
        String folder = sub.substring(sub.indexOf('/') + 1);
        int colon = name.indexOf(':');
        String domain = colon < 0 ? "minecraft" : name.substring(0, colon);
        return Assets1710.texture(domain + ":" + folder + "/" + name.substring(colon + 1), sub.startsWith("blocks/"));
    }

    /**
     * A name built from an icon's modern sprite id ("hbm:blocks/glass"), which carries the atlas folder twice once it becomes a sprite id again.
     * {@code getIconName()} answers the registered name ("hbm:glass") as in 1.7.10, so only code that asks for the sprite id gets here. When the mod has no texture under the
     * doubled folder but has one without it, the folder is dropped.
     */
    private static String mcc$derivedName(String name, String folder) {
        int colon = name.indexOf(':');
        if (colon <= 0) return name;
        String domain = name.substring(0, colon), path = name.substring(colon + 1);
        if (!path.startsWith(folder) || domain.equals("minecraft")) return name;
        try {
            if (org.kylebeep.legacyconnector.v1_7_10.client.LegacySprites.modTextureExists(domain, "textures/" + folder + path + ".png")) return name;
            String bare = path.substring(folder.length());
            return org.kylebeep.legacyconnector.v1_7_10.client.LegacySprites.modTextureExists(domain, "textures/" + folder + bare + ".png")
                    ? domain + ":" + bare : name;
        } catch (RuntimeException | LinkageError e) {
            return name;
        }
    }

    @Override
    public synchronized IIcon registerIcon(String name) {
        if (name == null) throw new IllegalArgumentException("Name cannot be null!");
        TextureAtlasSprite sprite = (TextureAtlasSprite) mapRegisteredSprites.get(name);
        if (sprite == null) {
            sprite = TextureAtlasSprite.makeAtlasSprite(registeredId(name));
            sprite.mcc$legacyName = name;
            mapRegisteredSprites.put(name, sprite);
            mcc$reported.put(name, sprite);
        }
        return sprite;
    }

    /** The icon of a texture of the game under its 1.7.10 name, which is also the name it reports: the game registered its own icons without a domain. */
    public IIcon mcc$vanillaIcon(String name) {
        IIcon icon = registerIcon("minecraft:" + name);
        ((TextureAtlasSprite) icon).mcc$legacyName = name;
        return icon;
    }

    public synchronized boolean setTextureEntry(String name, TextureAtlasSprite sprite) {
        if (mapRegisteredSprites.containsKey(name)) return false;
        if (sprite.mcc$legacyName == null) sprite.mcc$legacyName = sprite.iconName; // 1.7.10 left the name the sprite was made with
        sprite.iconName = registeredId(name);
        mapRegisteredSprites.put(name, sprite);
        String reported = sprite.getIconName();
        if (reported != null) mcc$reported.put(reported, sprite);
        org.kylebeep.legacyconnector.v1_7_10.client.OwnSpriteTicks1710.registered(sprite);
        return true;
    }

    public TextureAtlasSprite getAtlasSprite(String name) {
        TextureAtlasSprite sprite = (TextureAtlasSprite) mapRegisteredSprites.get(name);
        if (sprite != null) return sprite;
        if (name == null || name.equals("missingno")) return missingImage;
        // an icon some other code registered (or a vanilla one): name it the way registerIcon would
        try {
            String id = id(name);
            if (org.kylebeep.legacyconnector.v1_7_10.client.AtlasUV.isMissing(id)) return missingImage;
            sprite = TextureAtlasSprite.makeAtlasSprite(id);
            sprite.mcc$legacyName = name;
            return sprite;
        } catch (RuntimeException e) {
            return missingImage;
        }
    }

    public TextureAtlasSprite getTextureExtry(String name) {
        return (TextureAtlasSprite) mapRegisteredSprites.get(name);
    }

    /**
     * 1.7.10 stitched an atlas here, registering the icons of the items whose sprite number names it first. The block and
     * item atlases are built with the resource pack instead; a mod's own atlas registers its items' icons whenever the mod
     * loads it (Fisk's Heroes does after reading its hero renderers, which name the icons).
     */
    @Override
    public void loadTexture(legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManager manager) {
        if (textureType == 0 || textureType == 1) return;
        mcc$loaded = true;
        var bus = legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
        bus.post(new legacyconnector.v1_7_10.net.minecraftforge.client.event.TextureStitchEvent.Pre(this));
        for (var item : org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.modItems()) {
            try {
                if (item.getSpriteNumber() == textureType) item.registerIcons(this);
            } catch (RuntimeException | LinkageError e) {
                logger.warn("registerIcons failed for {}: {}", item, e.toString());
            }
        }
        bus.post(new legacyconnector.v1_7_10.net.minecraftforge.client.event.TextureStitchEvent.Post(this));
    }

    @Override
    public void tick() {
        // the game ticks its atlas
    }

    /** The id of the game's block atlas, which holds the sprites of every legacy atlas; 0 off the render thread or before the game made it. */
    @Override
    public int getGlTextureId() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc == null || mc.getTextureManager() == null || !com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) return 0;
        var atlas = mc.getTextureManager().getTexture(net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS, null);
        return atlas == null ? 0 : atlas.getId();
    }

    /** The atlas belongs to the game: a mod that throws its own atlas away must not take the blocks' textures with it. */
    @Override
    public void deleteGlTexture() {
    }

    public int getTextureType() {
        return textureType;
    }

    /** The sprites mods registered, by their legacy name. */
    /** The number of icons registered so far. */
    public synchronized int mcc$count() {
        return mapRegisteredSprites.size();
    }

    /** The icons registered after the first {@code mark} ones, in registration order (at most {@code limit}). */
    public synchronized java.util.List<TextureAtlasSprite> mcc$since(int mark, int limit) {
        java.util.List<TextureAtlasSprite> out = new java.util.ArrayList<>();
        int i = 0;
        for (Object o : mapRegisteredSprites.values()) {
            if (i++ < mark) continue;
            if (o instanceof TextureAtlasSprite sprite) out.add(sprite);
            if (out.size() >= limit) break;
        }
        return out;
    }

    public synchronized Map<String, TextureAtlasSprite> mcc$sprites() {
        return new LinkedHashMap<String, TextureAtlasSprite>(mapRegisteredSprites);
    }

    public String mcc$basePath() {
        return basePath;
    }
}
