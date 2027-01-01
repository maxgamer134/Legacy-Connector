package org.kylebeep.legacyconnector.v1_7_10.client;

import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.core.Ids;

/**
 * Vanilla 1.7.10 texture paths that moved. Mod textures keep their (normalized) paths, since the loader ships
 * them under the same names.
 */
public final class TextureLocations {
    private static final Map<String, String> RENAMES = new java.util.HashMap<>(Map.ofEntries(
            Map.entry("textures/atlas/items.png", "textures/atlas/blocks.png"),
            // the dirt tile behind 1.7.10's menus and lists (Gui.optionsBackground) is the dirt block texture
            Map.entry("textures/gui/options_background.png", "textures/block/dirt.png"),
            // the book sheet with its page arrows, rebuilt by LegacyGuiTextures
            Map.entry("textures/gui/book.png", LegacyGuiTextures.BOOK),
            Map.entry("textures/gui/title/minecraft.png", LegacyGuiTextures.TITLE),
            // the 4x4 sheet of map markers (1.20.5 split it into one file each)
            Map.entry("textures/map/map_icons.png", LegacyMapIconSheet.PATH),
            Map.entry("textures/gui/container/furnace.png", LegacyGuiTextures.FURNACE),
            Map.entry("textures/gui/container/brewing_stand.png", LegacyGuiTextures.BREWING),
            Map.entry("textures/gui/container/anvil.png", LegacyGuiTextures.ANVIL),
            Map.entry("textures/gui/container/enchanting_table.png", LegacyGuiTextures.ENCHANTING),
            Map.entry("textures/gui/container/horse.png", LegacyGuiTextures.HORSE),
            Map.entry("textures/gui/container/beacon.png", LegacyGuiTextures.BEACON),
            Map.entry("textures/gui/container/villager.png", LegacyGuiTextures.TRADING),
            Map.entry("textures/gui/container/generic_54.png", "textures/gui/container/generic_54.png"),
            // the chests in the layout of the old chest model (1.15 turned it over), composed by LegacyChestSheets
            Map.entry("textures/entity/chest/normal.png", "textures/entity/legacy_chest/normal.png"),
            Map.entry("textures/entity/chest/trapped.png", "textures/entity/legacy_chest/trapped.png"),
            Map.entry("textures/entity/chest/christmas.png", "textures/entity/legacy_chest/christmas.png"),
            Map.entry("textures/entity/chest/ender.png", "textures/entity/legacy_chest/ender.png"),
            Map.entry("textures/entity/snowman.png", "textures/entity/snow_golem.png"),
            Map.entry("textures/entity/steve.png", "textures/entity/player/wide/steve.png"),
            Map.entry("textures/entity/alex.png", "textures/entity/player/slim/alex.png"),
            Map.entry("textures/entity/arrow.png", "textures/entity/projectiles/arrow.png"),
            // the enchantment glint, grey as it was before 1.15: whoever draws with it brings the colour (item renderers, force fields)
            Map.entry("textures/misc/enchanted_item_glint.png", "textures/" + org.kylebeep.legacyconnector.core.client.LegacyGlintPicture.PATH + ".png"),
            // in the layout of 1.9 to 1.12, whose arms lie elsewhere (LegacySplitSheets)
            Map.entry("textures/entity/zombie_villager/zombie_villager.png", "textures/" + org.kylebeep.legacyconnector.core.client.LegacySplitSheets.ZOMBIE_VILLAGER + ".png"),
            // purple was the shulker nobody had dyed (1.11 to 1.12.2); 1.13 gave that one a picture of its own and dyed the purple one darker
            Map.entry("textures/entity/shulker/shulker_purple.png", "textures/entity/shulker/shulker.png"),
            // with the undersides of the wings
            Map.entry("textures/entity/enderdragon/dragon.png", "textures/" + org.kylebeep.legacyconnector.core.client.LegacySplitSheets.DRAGON + ".png"),
            Map.entry("textures/entity/enderdragon/dragon_exploding.png", "textures/" + org.kylebeep.legacyconnector.core.client.LegacySplitSheets.DRAGON_EXPLODING + ".png"),
            Map.entry("textures/entity/villager/villager.png", "textures/entity/villager/villager.png")));

    static {
        // vanilla textures a 1.12 mod binds by path in code (boats, llamas, shulkers, ...), from legacyconnector/resource/vanilla-texture-paths.tsv:
        // taken from Retromod (MIT, see THIRD_PARTY_NOTICES.md), each row checked against the 1.21.1 client jar; the entries above win
        try (java.io.InputStream in = TextureLocations.class.getResourceAsStream("/legacyconnector/resource/vanilla-texture-paths.tsv")) {
            if (in != null) {
                java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
                for (String line; (line = r.readLine()) != null; ) {
                    if (line.isEmpty() || line.charAt(0) == '#') continue;
                    String[] f = line.split("\t");
                    if (f.length >= 2) RENAMES.putIfAbsent("textures/" + f[0], "textures/" + f[1]);
                }
            }
        } catch (java.io.IOException ignored) {
            // a missing table only leaves the hand-written renames
        }
    }

    private TextureLocations() {}

    /** Today's file of a vanilla texture outside the block and item folders ({@code textures/entity/x.png}) that was renamed or moved, else null. */
    public static String renamed(String path) {
        return RENAMES.get(path);
    }

    /** perf.cacheTextureLocations: a mod texture location keeps the modern location it maps to. */
    private static final boolean CACHE = org.kylebeep.legacyconnector.core.LegacyConfig.perfCacheTextureLocations();

    /**
     * The modern texture of a legacy location. A plain location outside the vanilla namespace always maps to the same modern one (its
     * namespace and path normalized), so it is kept on the location (vanilla paths may name generated sheets that are made on demand; the block atlas is none of them).
     */
    public static ResourceLocation modern(legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation legacy) {
        ResourceLocation cached = legacy.mcc$texture;
        int generation = ClasspathTextures.generation();
        if (cached != null && legacy.mcc$textureGeneration == generation) return cached;
        ResourceLocation modern = modern(legacy.getResourceDomain(), legacy.getResourcePath());
        if (CACHE && legacy.getClass() == legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation.class 
                && (!modern.getNamespace().equals("minecraft") || modern.equals(net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS))) {
            legacy.mcc$textureGeneration = generation;
            legacy.mcc$texture = modern;
        }
        return modern;
    }

    /** The pictures of the game that old mods bring themselves under a name or in a layout of their time, for one state of the packs. */
    private record Brought(int generation, java.util.Set<String> paths) {}

    private static volatile Brought brought;
    private static volatile java.util.Set<String> candidates;

    /**
     * Whether an old mod's jar has this picture of the game at the very path asked for, though today's game has it elsewhere or in another layout. In the old game
     * a mod's file lay over the game's own, so it is the one to bind; the layer's renames and the sheets it puts together stand for the game's own pictures
     * only. A resource pack the player chose lies above the mods, as it did. The sheets of the screens are put together of the mods' pictures as well
     * and need no exception here. The game's blocks and items are drawn from the atlas and not concerned.
     */
    static boolean brought(String path) {
        Brought known = brought;
        int now = ClasspathTextures.generation();
        if (known == null || known.generation() != now) {
            java.util.Set<String> all = candidates;
            if (all == null) {
                if (net.neoforged.fml.ModList.get() == null) return false; // before the mods are known nothing is kept for later
                candidates = all = moved(org.kylebeep.legacyconnector.core.pack.ModAssetIndex.ofOldModsInTheGamesNamespace());
            }
            java.util.Set<String> paths = new java.util.HashSet<>();
            for (String p : all) if (!chosen(p) && !chosen(RENAMES.getOrDefault(p, p))) paths.add(p);
            brought = known = new Brought(now, java.util.Set.copyOf(paths));
        }
        return !known.paths().isEmpty() && known.paths().contains(path);
    }

    private static boolean chosen(String path) {
        return org.kylebeep.legacyconnector.core.pack.ChosenPacks.find(ResourceLocation.tryBuild("minecraft", path)) != null;
    }

    /** Those of the files that are pictures today's game keeps under another name or draws in another layout. */
    static java.util.Set<String> moved(java.util.Set<String> files) {
        java.util.Set<String> out = new java.util.HashSet<>();
        for (String p : files) {
            if (!p.startsWith("textures/") || !p.endsWith(".png")) continue;
            String today = RENAMES.getOrDefault(p, p);
            if (!today.equals(p) || LAID_OUT_ANEW.contains(p) || org.kylebeep.legacyconnector.core.client.LegacyHorseSheets.sheetOf(p) != null) out.add(p);
        }
        return java.util.Set.copyOf(out);
    }

    /** Pictures that kept their name and got another layout; {@link #modern(String, String)} puts the old one together. */
    private static final java.util.Set<String> LAID_OUT_ANEW = java.util.Set.of("textures/entity/zombie_pigman.png", "textures/entity/bat.png",
            "textures/entity/illager/vex.png", "textures/entity/illager/vex_charging.png", "textures/painting/paintings_kristoffer_zetterstrand.png");

    public static ResourceLocation modern(String domain, String path) {
        // a domain a mod serves through its own manager in domainResourceManagers (DragonAPI's custom_path)
        ResourceLocation served = ClasspathTextures.modServed(domain, path);
        if (served != null) return served;
        String ns = Ids.namespace(domain);
        // "/Reika/RotaryCraft/Textures/GUI/x.png" in the default domain: a class path file, not an asset; a mod domain's leading slash
        // is dropped below (the mod's own assets)
        if (ns.equals("minecraft") && ClasspathTextures.isClasspath(path)) return ClasspathTextures.location(path);
        String p = Ids.normalizePath(path);
        org.kylebeep.legacyconnector.v1_7_10.PackNames.note(domain, path, ns, p);
        while (p.startsWith("/")) p = p.substring(1);
        if (p.contains("//")) p = p.replaceAll("/{2,}", "/");
        if (ns.equals("minecraft")) {
            if (brought(p)) return ResourceLocation.withDefaultNamespace(p);
            p = RENAMES.getOrDefault(p, p);
            // 1.7.10 block and item textures under their old names (textures/blocks/planks_oak.png) live under other names now
            boolean block = p.startsWith("textures/blocks/");
            if ((block || p.startsWith("textures/items/")) && p.endsWith(".png")) {
                String name = p.substring(p.indexOf('/', "textures/".length()) + 1, p.length() - 4);
                String modern = org.kylebeep.legacyconnector.v1_7_10.Assets1710.texture((block ? "blocks/" : "items/") + name, block);
                int colon = modern.indexOf(':');
                if (colon > 0) return ResourceLocation.fromNamespaceAndPath(modern.substring(0, colon), "textures/" + modern.substring(colon + 1) + ".png");
            }
        }
        // 1.7.10's default player skins are 64x32; modern 64x64 sheets make ModelBiped V-coordinates sample the torso/overlay
        if (ns.equals("minecraft") && p.equals("textures/entity/player/wide/steve.png")) return LegacyEntityTextures.steve();
        if (ns.equals("minecraft") && p.equals("textures/entity/player/slim/alex.png")) return LegacyEntityTextures.alex();
        // the zombie pigman skin, 64x64 as in every old client, composed from the zombified piglin's
        if (ns.equals("minecraft") && p.equals("textures/entity/zombie_pigman.png")) return LegacyEntityTextures.pigman(64);
        // the bat's 64x64 sheet of 1.7.10 and 1.12 (1.20.5 drew a new, 32x32 bat), composed from the modern one
        if (ns.equals("minecraft") && p.equals("textures/entity/bat.png")) return LegacyEntityTextures.bat();
        // the vex's 64x64 sheets of 1.11 and 1.12 (1.19.3 drew a new, 32x32 vex), composed from the modern ones
        if (ns.equals("minecraft") && p.equals("textures/entity/illager/vex.png")) return LegacyEntityTextures.vex(false);
        if (ns.equals("minecraft") && p.equals("textures/entity/illager/vex_charging.png")) return LegacyEntityTextures.vex(true);
        // the 128x128 horse skins of 1.6 to 1.12 (1.21.1's under the same names are for another model), composed from the modern ones
        String horse = ns.equals("minecraft") ? org.kylebeep.legacyconnector.core.client.LegacyHorseSheets.sheetOf(p) : null;
        if (horse != null) return ResourceLocation.withDefaultNamespace(horse);
        // 1.7.10's single painting sheet (mods' painting item renderers draw from it), composed from the per-painting files
        if (ns.equals("minecraft") && p.equals("textures/painting/paintings_kristoffer_zetterstrand.png")) return LegacyEntityTextures.paintings();
        if (ns.equals("minecraft") && p.equals("textures/gui/icons.png")) LegacyIcons.ensure();
        if (ns.equals("minecraft")) LegacyScreenSheets.ensure(p);
        if (ns.equals("minecraft") && p.equals("textures/gui/widgets.png")) LegacyWidgets.ensure();
        if (ns.equals("minecraft") && p.equals("textures/gui/toasts.png")) LegacyToastSheet.ensure();
        if (ns.equals("minecraft") && p.equals("textures/gui/container/creative_inventory/tabs.png")) LegacyCreativeTabs.ensure();
        if (ns.equals("minecraft") && (p.startsWith("textures/particle/") || p.equals("textures/entity/explosion.png") || p.equals("textures/entity/sweep.png"))) {
            ResourceLocation sheet = LegacyParticleSheets.forPath(p);
            if (sheet != null) return sheet;
        }
        return ResourceLocation.fromNamespaceAndPath(ns, p);
    }
}
