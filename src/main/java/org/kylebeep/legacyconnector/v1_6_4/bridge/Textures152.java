package org.kylebeep.legacyconnector.v1_6_4.bridge;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;

/**
 * Forge 1.5.2 named textures by string path ({@code RenderEngine.bindTexture("/mods/modid/textures/gui/x.png")}, {@code "/terrain.png"},
 * {@code "/gui/container.png"}, {@code "/mob/zombie.png"}); 1.6 introduced {@link ResourceLocation}. This resolves such a path to the location
 * the rest of the shim understands:
 * <ul>
 * <li>{@code domain:path} is a plain location;</li>
 * <li>{@code /mods/<id>/rest}: the mod's own file, which the loader also ships as {@code assets/<id>/rest} (the same file is reachable as a class path file);</li>
 * <li>the vanilla sheets of 1.5.2 ({@code /terrain.png}, {@code /gui/*.png}, {@code /mob/*.png}, {@code /item/*.png}, {@code /armor/*.png}, ...): the vanilla
 * texture of 1.7.10's layout, which {@code TextureLocations} then maps to 1.21.1's;</li>
 * <li>anything else starting with a slash: a class path file of a mod (the shim's {@code ClasspathTextures});</li>
 * <li>a relative path ({@code textures/blocks/x.png}) is taken as is.</li>
 * </ul>
 */
public final class Textures152 {
    static final Map<String, String> VANILLA = Map.ofEntries(
            Map.entry("terrain.png", "textures/atlas/blocks.png"),
            Map.entry("gui/items.png", "textures/atlas/items.png"),
            Map.entry("gui/gui.png", "textures/gui/widgets.png"),
            Map.entry("gui/icons.png", "textures/gui/icons.png"),
            Map.entry("gui/container.png", "textures/gui/container/generic_54.png"),
            Map.entry("gui/inventory.png", "textures/gui/container/inventory.png"),
            Map.entry("gui/crafting.png", "textures/gui/container/crafting_table.png"),
            Map.entry("gui/furnace.png", "textures/gui/container/furnace.png"),
            Map.entry("gui/trap.png", "textures/gui/container/dispenser.png"),
            Map.entry("gui/allitems.png", "textures/gui/container/creative_inventory/tab_items.png"),
            Map.entry("gui/background.png", "textures/gui/options_background.png"),
            Map.entry("gui/slot.png", "textures/gui/container/inventory.png"),
            Map.entry("font/default.png", "textures/font/ascii.png"),
            Map.entry("particles.png", "textures/particle/particles.png"),
            Map.entry("mob/steve.png", "textures/entity/steve.png"),
            Map.entry("mob/char.png", "textures/entity/steve.png"),
            Map.entry("item/chest.png", "textures/entity/chest/normal.png"),
            Map.entry("item/largechest.png", "textures/entity/chest/normal_double.png"),
            Map.entry("item/enderchest.png", "textures/entity/chest/ender.png"),
            Map.entry("item/arrows.png", "textures/entity/arrow.png"),
            Map.entry("item/sign.png", "textures/entity/sign.png"),
            Map.entry("item/cart.png", "textures/entity/minecart.png"),
            Map.entry("item/book.png", "textures/entity/enchanting_table_book.png"),
            Map.entry("misc/shadow.png", "textures/misc/shadow.png"),
            Map.entry("misc/mapbg.png", "textures/map/map_background.png"),
            Map.entry("art/kz.png", "textures/painting/paintings_kristoffer_zetterstrand.png"),
            Map.entry("mob/zombie.png", "textures/entity/zombie/zombie.png"),
            Map.entry("mob/creeper.png", "textures/entity/creeper/creeper.png"),
            Map.entry("mob/skeleton.png", "textures/entity/skeleton/skeleton.png"),
            Map.entry("mob/spider.png", "textures/entity/spider/spider.png"),
            Map.entry("mob/pig.png", "textures/entity/pig/pig.png"),
            Map.entry("mob/cow.png", "textures/entity/cow/cow.png"),
            Map.entry("mob/chicken.png", "textures/entity/chicken.png"),
            Map.entry("mob/sheep.png", "textures/entity/sheep/sheep.png"),
            Map.entry("mob/enderman.png", "textures/entity/enderman/enderman.png"),
            Map.entry("mob/villager/villager.png", "textures/entity/villager/villager.png"),
            Map.entry("mob/wolf.png", "textures/entity/wolf/wolf.png"),
            Map.entry("mob/slime.png", "textures/entity/slime/slime.png"),
            Map.entry("mob/ghast.png", "textures/entity/ghast/ghast.png"),
            Map.entry("mob/blaze.png", "textures/entity/blaze.png"),
            Map.entry("mob/fire.png", "textures/entity/blaze.png"), // its name up to 1.4.7
            Map.entry("achievement/bg.png", "textures/gui/achievement/achievement_background.png"),
            Map.entry("title/mclogo.png", "textures/gui/title/minecraft.png"),
            Map.entry("gui/alchemy.png", "textures/gui/container/brewing_stand.png"),
            Map.entry("gui/enchant.png", "textures/gui/container/enchanting_table.png"),
            Map.entry("gui/repair.png", "textures/gui/container/anvil.png"),
            Map.entry("gui/hopper.png", "textures/gui/container/hopper.png"),
            Map.entry("gui/beacon.png", "textures/gui/container/beacon.png"),
            Map.entry("item/xporb.png", "textures/entity/experience_orb.png"),
            Map.entry("item/chests/trap_small.png", "textures/entity/chest/trapped.png"),
            Map.entry("mob/pigzombie.png", "textures/entity/zombie_pigman.png"),
            Map.entry("mob/cavespider.png", "textures/entity/spider/cave_spider.png"),
            Map.entry("mob/redcow.png", "textures/entity/cow/red_mooshroom.png"),
            Map.entry("mob/squid.png", "textures/entity/squid/squid.png"),
            Map.entry("mob/lava.png", "textures/entity/slime/magmacube.png"),
            Map.entry("mob/sheep_fur.png", "textures/entity/sheep/sheep_fur.png"),
            Map.entry("mob/wolf_tame.png", "textures/entity/wolf/wolf_tame.png"),
            Map.entry("mob/wolf_angry.png", "textures/entity/wolf/wolf_angry.png"),
            Map.entry("mob/ozelot.png", "textures/entity/cat/ocelot.png"),
            Map.entry("mob/cat_black.png", "textures/entity/cat/black.png"),
            Map.entry("mob/cat_red.png", "textures/entity/cat/red.png"),
            Map.entry("mob/cat_siamese.png", "textures/entity/cat/siamese.png"),
            Map.entry("mob/villager_golem.png", "textures/entity/iron_golem/iron_golem.png"),
            Map.entry("mob/snowman.png", "textures/entity/snow_golem.png"),
            Map.entry("mob/saddle.png", "textures/entity/pig/pig_saddle.png"),
            Map.entry("mob/ghast_fire.png", "textures/entity/ghast/ghast_shooting.png"),
            Map.entry("mob/skeleton_wither.png", "textures/entity/skeleton/wither_skeleton.png"),
            Map.entry("mob/wither.png", "textures/entity/wither/wither.png"),
            Map.entry("mob/wither_invul.png", "textures/entity/wither/wither_invulnerable.png"),
            Map.entry("mob/bat.png", "textures/entity/bat.png"));

    private static final java.util.Map<String, Boolean> MISSING = new java.util.concurrent.ConcurrentHashMap<>();

    private static final java.util.Set<String> ENTITY_SHEETS = VANILLA.entrySet().stream().filter(e -> e.getValue().startsWith("textures/entity/"))
            .map(Map.Entry::getKey).collect(java.util.stream.Collectors.toUnmodifiableSet());

    private Textures152() {}

    /** The old paths of the game's entity skins, without a leading slash. */
    static java.util.Set<String> entitySheets() {
        return ENTITY_SHEETS;
    }

    /** Whether no resource pack has the asset; only a definite answer (the resource manager is up and has the pack) counts. */
    private static boolean assetMissing(ResourceLocation asset) {
        var key = asset.toString();
        Boolean known = MISSING.get(key);
        if (known != null) return known;
        // modern resource names are lower case: such a file cannot be an asset (and asking the pack logs an invalid path)
        if (!asset.getResourcePath().equals(asset.getResourcePath().toLowerCase(java.util.Locale.ROOT))
                || !asset.getResourceDomain().equals(asset.getResourceDomain().toLowerCase(java.util.Locale.ROOT))) {
            MISSING.put(key, true);
            return true;
        }
        try {
            if (org.kylebeep.legacyconnector.core.pack.GeneratedPack.building()) return false;
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc == null || mc.getResourceManager() == null) return false;
            var modern = net.minecraft.resources.Identifier.fromNamespaceAndPath(asset.getResourceDomain(), asset.getResourcePath());
            boolean missing = mc.getResourceManager().getResource(modern).isEmpty();
            MISSING.put(key, missing);
            return missing;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /**
     * After {@code renderer} (an entity or tile entity renderer) bound {@code path}: with a vanilla sheet of 1.4.7 and older bound, its raw tile UVs
     * are positions in that 256x256 image, which the modern atlas is not (RedPower's pointer on a placed timer sampled a missing texture; a
     * thrown item or rocket drawn from {@code /gui/items.png} showed the eight atlas sprites that lie there, #665). With an image of the mod's own
     * bound the faces {@code RenderBlocks} draws by tile index are positions in that image, as they are after {@code RenderEngine.bindTexture(String)}: a
     * cube entity drawn with its mod's sheet got atlas positions instead, which lie on some other, mostly empty spot of the image (#310).
     */
    public static void noteSheet(Object renderer, String path) {
        path = file(path);
        if (path == null || !path.endsWith(".png") || path.indexOf(':') >= 0) return;
        if (drawsSheetTiles(org.kylebeep.legacyconnector.util.LegacyCallers.writtenFor(renderer.getClass()))) {
            org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.setSheet(path);
        }
    }

    /** Whether the path is one of the two sheets 1.5 replaced by stitched atlases of the same path. */
    public static boolean isVanillaSheet(String path) {
        if (path == null || !path.endsWith(".png")) return false;
        String sheet = SpriteSheets147.normalize(path);
        return sheet.equals(SpriteSheets147.TERRAIN) || sheet.equals(SpriteSheets147.ITEMS);
    }

    /**
     * Whether a mod written for this version draws a vanilla sheet by tile position. 1.5 bound its stitched atlases by the same two paths and drew
     * with the UVs of an {@code Icon}, which are atlas positions already; 1.6 no longer binds by path. Empty (no translated jar): as 1.4.7.
     */
    public static boolean drawsSheetTiles(String writtenFor) {
        return writtenFor == null || !(writtenFor.startsWith("1.5") || writtenFor.startsWith("1.6") || writtenFor.startsWith("1.7"));
    }

    private static volatile Boolean mixed;

    /**
     * Whether the vanilla sheet just bound through the engine is a 1.5.2 mod's atlas, in a game that also has 1.4.7 mods (only there are raw UVs
     * read as sheet positions, so only there the caller's version is looked up).
     */
    public static boolean boundAsAtlas(String path) {
        if (!isVanillaSheet(path)) return false;
        Boolean both = mixed;
        if (both == null) {
            var mods = org.kylebeep.legacyconnector.core.LegacyMods.ordered();
            both = mods.stream().anyMatch(m -> "1.4.7".equals(m.version)) && mods.stream().anyMatch(m -> "1.5.2".equals(m.version));
            mixed = both;
        }
        return both && !drawsSheetTiles(org.kylebeep.legacyconnector.util.LegacyCallers.callerWrittenFor());
    }

    /**
     * Whether an entity of this class names its own skin by string path (1.5.2's {@code EntityLiving.texture} / {@code getTexture()}). Only jars
     * written for 1.5.2 or older do: 1.6 removed both, so a {@code String getTexture()} of a 1.6.4 or 1.7.10 entity is the mod's own helper (a mod
     * whose mages return a domain-less path their renderer wraps in a {@code ResourceLocation}), and its renderer's {@code getEntityTexture} rules.
     */
    public static boolean namesOwnSkin(Class<?> entityClass) {
        return OWN_SKIN.get(entityClass);
    }

    private static final ClassValue<Boolean> OWN_SKIN = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return namesOwnSkin(org.kylebeep.legacyconnector.util.LegacyCallers.writtenFor(type));
        }
    };

    /** {@link #namesOwnSkin(Class)} by the version the class's jar was written for ({@code LegacyCallers.writtenFor}; empty: no translated jar). */
    static boolean namesOwnSkin(String writtenFor) {
        return switch (writtenFor == null ? "" : writtenFor) {
            case "1.5.2", "1.4.7", "1.3.2", "1.2.5", "1.1", "1.0" -> true; // the ids the loader writes for them (the last four are hosted as 1.4.7)
            default -> false;
        };
    }

    /**
     * The file a texture path names: up to 1.5.2 a path could start with {@code %blur%} and {@code %clamp%}, which told the render engine how to
     * sample the image and were cut off before it was read.
     */
    public static String file(String path) {
        while (path != null && path.startsWith("%")) {
            if (path.startsWith("%blur%")) path = path.substring("%blur%".length());
            else if (path.startsWith("%clamp%")) path = path.substring("%clamp%".length());
            else break;
        }
        return path;
    }

    public static ResourceLocation location(String path) {
        if (path == null) return null;
        path = file(path);
        int colon = path.indexOf(':');
        if (colon > 0 && path.indexOf('/') != 0) return new ResourceLocation(path.substring(0, colon), path.substring(colon + 1));
        String p = path.replace('\\', '/');
        boolean slash = p.startsWith("/");
        String bare = slash ? p.substring(1) : p;
        if (bare.startsWith("mods/")) {
            int next = bare.indexOf('/', "mods/".length());
            if (next > 0) {
                var asset = new ResourceLocation(bare.substring("mods/".length(), next), bare.substring(next + 1));
                // The first segment is the mod id by convention, but a mod may use its package ("/mods/immibis/chunkloader/..." of a mod
                // whose id is "dimensionalanchors"): no such asset, so it is a class path file like any other path.
                return assetMissing(asset) ? new ResourceLocation("minecraft", "/" + bare) : asset;
            }
        }
        String vanilla = VANILLA.get(bare);
        if (vanilla != null) return new ResourceLocation("minecraft", vanilla);
        if (bare.startsWith("armor/")) {
            var armor = new ResourceLocation("minecraft", "textures/models/armor/" + bare.substring(6).replace("_1.png", "_layer_1.png").replace("_2.png", "_layer_2.png"));
            return assetMissing(armor) ? new ResourceLocation("minecraft", slash ? p : "/" + p) : armor; // a mod's own armor file
        }
        if (bare.startsWith("gui/") || bare.startsWith("misc/") || bare.startsWith("environment/")) return new ResourceLocation("minecraft", "textures/" + bare);
        if (bare.startsWith("mob/") || bare.startsWith("item/")) {
            var entity = new ResourceLocation("minecraft", "textures/entity/" + bare.substring(bare.indexOf('/') + 1));
            // a mod's own mob texture (Elemental Creepers' /mob/icecreeper.png) is no vanilla asset: read it from the mod's class path like any other file
            return assetMissing(entity) ? new ResourceLocation("minecraft", slash ? p : "/" + p) : entity;
        }
        if (bare.startsWith("textures/")) return new ResourceLocation("minecraft", bare);
        // a class path file of a mod (a path with a leading slash is not an asset): the shim reads it from the mods' class path
        return new ResourceLocation("minecraft", slash ? p : "/" + p);
    }
}
