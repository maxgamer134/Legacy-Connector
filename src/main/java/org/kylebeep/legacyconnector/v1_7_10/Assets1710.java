package org.kylebeep.legacyconnector.v1_7_10;

import org.kylebeep.legacyconnector.core.flags.Flags;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemBlock;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import org.kylebeep.legacyconnector.core.Ids;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Turns 1.7.10 icon-based rendering into modern JSON models.
 *
 * <p>1.7.10 blocks described their look in code: {@code registerBlockIcons} registered texture names and
 * {@code getIcon(side, meta)} picked one per face and metadata. This contributor runs exactly that code with a
 * recording icon register and writes one blockstate (16 metadata variants) and one cube/cross model per
 * metadata. Textures stay where the mod shipped them ({@code textures/blocks/}); the loader adds that folder to
 * the block atlas. Custom renderers (ISBRH, render types other than cube/cross) fall back to a cube.</p>
 */
public final class Assets1710 implements GeneratedPack.Contributor {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Models");
    private static final Map<String, String> VANILLA_TEXTURE_RENAMES = Map.ofEntries(
            Map.entry("planks", "oak_planks"), Map.entry("planks_oak", "oak_planks"), Map.entry("planks_spruce", "spruce_planks"), Map.entry("planks_birch", "birch_planks"),
            Map.entry("planks_jungle", "jungle_planks"), Map.entry("log_oak", "oak_log"), Map.entry("log_oak_top", "oak_log_top"),
            Map.entry("stonebrick", "stone_bricks"), Map.entry("brick", "bricks"), Map.entry("wool_colored_white", "white_wool"),
            Map.entry("iron_block", "iron_block"), Map.entry("gold_block", "gold_block"), Map.entry("glass", "glass"),
            Map.entry("furnace_front_off", "furnace_front"), Map.entry("furnace_side", "furnace_side"), Map.entry("furnace_top", "furnace_top"),
            Map.entry("grass_top", "grass_block_top"), Map.entry("grass_side", "grass_block_side"), Map.entry("stone_slab_top", "smooth_stone"),
            Map.entry("quartz_block_side", "quartz_block_side"), Map.entry("red_sand", "red_sand"), Map.entry("hardened_clay", "terracotta"),
            Map.entry("leaves_oak", "oak_leaves"), Map.entry("sapling_oak", "oak_sapling"), Map.entry("snow", "snow"), Map.entry("ice", "ice"));

    private static volatile legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap blockAtlas;
    private static volatile legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap itemAtlas;

    /** The blocks atlas legacy code registers into (what {@code Minecraft.getTextureMapBlocks()} returned); null before the first stitch ({@link #firstStitch}, client). */
    public static legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap blockAtlas() {
        return blockAtlas;
    }

    public static legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap itemAtlas() {
        return itemAtlas;
    }

    @Override
    public void contribute(PackType type, Map<String, Supplier<byte[]>> out) {
        if (type != PackType.CLIENT_RESOURCES) return;
        org.kylebeep.legacyconnector.v1_7_10.entity.LegacySpawnEggs.contributeModels(out);
        org.kylebeep.legacyconnector.v1_7_10.bridge.Paintings1710.assets(out);
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.v1_7_10.client.LegacyFontPages.contribute(out);
        var blocks = new legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap(0, "textures/blocks");
        var items = new legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap(1, "textures/items");
        blockAtlas = blocks;
        itemAtlas = items;
        boolean client = net.neoforged.fml.loading.FMLEnvironment.dist.isClient();
        // as 1.7.10's resource reload: the listeners registered in preInit, the stitch, then the later listeners
        if (client) org.kylebeep.legacyconnector.v1_7_10.client.LegacySprites.ModResources.mcc$reload(true);
        registerAll(blocks, items, client);
        if (client) org.kylebeep.legacyconnector.v1_7_10.client.LegacySprites.ModResources.mcc$reload(false);
        Runnable flagsBack = () -> {};
        if (client) {
            org.kylebeep.legacyconnector.v1_7_10.client.LeafGraphics.tellGameLeaves(true);
            flagsBack = org.kylebeep.legacyconnector.v1_7_10.client.LeafGraphics.asDrawn(BlockBridge.modBlocks());
        }
        for (Block b : BlockBridge.modBlocks()) {
            try {
                blockModels(b, out);
            } catch (RuntimeException | LinkageError e) {
                // One broken legacy block (e.g. from a mod that failed to load) must not cost every other model.
                LOG.warn("Model generation failed for {}: {}", b, e.toString(), e);
            }
        }
        java.util.Set<Item> tabIcons = tabIconsWithoutVariant();
        for (Item i : ItemBridge.modItems()) {
            try {
                itemModels(i, tabIcons.contains(i), out);
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Model generation failed for {}: {}", i, e.toString(), e);
            }
        }
        flagsBack.run(); // the mods' own handlers tell their leaves from here on
        mcc$finish(blocks, items, out);
    }

    /**
     * The first atlas load of 1.7.10's {@code Minecraft.startGame}: the block and item maps were stitched after every mod's preInit
     * and before init ({@code FMLClientHandler.finishMinecraftLoading} then ran init and postInit and reloaded the resources, which
     * stitched them again). Mods rely on what that first stitch set up: Forestry's {@code TextureStitchEvent.Pre} handler loads its
     * {@code TextureManager}, which fills {@code ForestryAPI.textureManager} that Binnie's Extra Trees reads in its init, and
     * {@code Minecraft.getTextureMapBlocks()} is not null during init. Client only (a dedicated server never stitched); the pack
     * build stitches again into new maps, as the resource reload did.
     */
    public static void firstStitch() {
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient() || blockAtlas != null) return;
        org.kylebeep.legacyconnector.v1_7_10.client.LegacySprites.ModResources.mcc$firstStitch();
        var blocks = new legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap(0, "textures/blocks");
        var items = new legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap(1, "textures/items");
        blockAtlas = blocks;
        itemAtlas = items;
        long start = System.nanoTime();
        registerAll(blocks, items, false);
        LOG.debug("First legacy atlas stitch (after preInit) took {} ms", (System.nanoTime() - start) / 1_000_000);
    }

    /**
     * One stitch of 1.7.10's {@code TextureMap.loadTextureAtlas} for the block and item maps: {@code TextureStitchEvent.Pre} per map,
     * every block's and item's icons, then {@code TextureStitchEvent.Post}. {@code noteLeaves}: record the icons of leaf blocks for
     * {@code ModernLeaves} (pack build only).
     */
    private static void registerAll(legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap blocks,
            legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap items, boolean noteLeaves) {
        try (var pass = org.kylebeep.legacyconnector.core.event.ReflectiveEventBus.IconPass.atlas()) {
            registerAll(blocks, items, noteLeaves, pass);
        }
    }

    private static void registerAll(legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap blocks,
            legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap items, boolean noteLeaves,
            org.kylebeep.legacyconnector.core.event.ReflectiveEventBus.IconPass pass) {
        boolean client = noteLeaves;
        // Blocks a mod swapped in for a vanilla one register first, as vanilla's own ids came before every mod's in 1.7.10: other
        // blocks' registerBlockIcons read them (Blocks.stone.getIcon(0, 0).getIconName()) and must not see a null icon.
        // vanilla blocks' blockIcon as their registerBlockIcons left it in 1.7.10 (coremod-added getIcon methods return the field)
        for (Block b : BlockBridge.vanillaWrappers()) {
            try {
                b.mcc$fillVanillaIcon();
            } catch (RuntimeException | LinkageError e) {
                LOG.debug("No vanilla icon for {}", b, e);
            }
        }
        // replacements a mod swapped in by reflection, never registered, still registered their icons in 1.7.10 (LOTR's vanilla
        // leaves: ChromatiCraft and ReactorCraft read Blocks.leaves.getIcon(0, 0) from their own registerBlockIcons)
        java.util.List<Block> ordered = new java.util.ArrayList<>(BlockBridge.unregisteredReplacements());
        ordered.addAll(BlockBridge.modBlocks());
        ordered.sort(java.util.Comparator.comparingInt(b -> b.mcc$vanilla != null ? 0 : 1));
        for (Block b : ordered) {
            // the icons leaf blocks register are candidates for the modern leaf pattern (ModernLeaves)
            boolean leaves = client && org.kylebeep.legacyconnector.v1_7_10.client.ModernLeaves.isLeafBlock(b);
            int mark = leaves ? org.kylebeep.legacyconnector.v1_7_10.client.ModernLeaves.mark(blocks) : 0;
            int registeredBefore = blocks.mcc$count();
            try {
                b.registerBlockIcons(blocks);
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("registerBlockIcons failed for {}", b, e);
            }
            if (blocks.mcc$count() > registeredBefore) b.mcc$registeredIcons = java.util.List.copyOf(blocks.mcc$since(registeredBefore, 6));
            if (leaves) org.kylebeep.legacyconnector.v1_7_10.client.ModernLeaves.noteIcons(blocks, mark);
        }
        // a mod's stand-in in a vanilla slot (Blocks.leaves, Blocks.log...) may keep its icons elsewhere: the vanilla class's icon fields
        // it left empty get vanilla's icons, for the mods reading them from the slot
        for (Block slot : BlockBridge.vanillaSlots()) {
            try {
                slot.mcc$fillMissingVanillaIcons();
            } catch (RuntimeException | LinkageError e) {
                LOG.debug("No vanilla icons for {}", slot, e);
            }
        }
        if (client) legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderManager.instance.updateIcons(blocks);
        // 1.7.10 fired TextureStitchEvent.Pre for a map after that map's registerIcons calls (mods such as BuildCraft register more
        // icons there, Botania's prismarine fills the array its registerBlockIcons made).
        postStitch(new legacyconnector.v1_7_10.net.minecraftforge.client.event.TextureStitchEvent.Pre(blocks));
        for (Item i : ItemBridge.modItems()) {
            try {
                // 1.7.10 registered an item's icons in the atlas its sprite number names: items drawing with block
                // textures (AE2 parts and facades, Gendustry covers) find theirs under textures/blocks.
                i.registerIcons(legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap.mcc$forSpriteNumber(i.getSpriteNumber(), blocks, items));
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("registerIcons failed for {}", i, e);
            }
        }
        postStitch(new legacyconnector.v1_7_10.net.minecraftforge.client.event.TextureStitchEvent.Pre(items));
        if (client) legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap.mcc$loadOwnAgain();
        // this pass's subscribers replace the copies earlier icon passes left (ReflectiveEventBus.IconPass), before Post reaches them
        pass.close();
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            org.kylebeep.legacyconnector.v1_7_10.client.LegacySprites.askOwn(blocks, true);
            org.kylebeep.legacyconnector.v1_7_10.client.LegacySprites.askOwn(items, false);
        }
        // As 1.7.10: every icon is registered, the atlas is stitched, then TextureStitchEvent.Post lets mods set up icons
        // that derive from the stitched ones (Chisel's leaves and connected textures); models read the icons after that.
        // (There is no atlas yet, so UVs are not final; the event fires again once the real atlas exists, see postStitched.)
        postStitch(new legacyconnector.v1_7_10.net.minecraftforge.client.event.TextureStitchEvent.Post(blocks));
        postStitch(new legacyconnector.v1_7_10.net.minecraftforge.client.event.TextureStitchEvent.Post(items));
    }

    /** The rest of the pack build, after the models: sprites mods built themselves and the client's texture rewrites. */
    private static void mcc$finish(legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap blocks,
            legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap items, Map<String, Supplier<byte[]>> out) {
        bakeSprites(blocks, true, out);
        bakeSprites(items, false, out);
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            contributeModAtlasFolders(out);
            try {
                org.kylebeep.legacyconnector.v1_7_10.client.ModernLeaves.contribute(out);
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Modernizing leaf textures failed: {}", e.toString());
            }
            try {
                org.kylebeep.legacyconnector.v1_7_10.client.OreBackgrounds.contribute(blocks, out);
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Replacing ore backgrounds failed: {}", e.toString());
            }
            org.kylebeep.legacyconnector.v1_7_10.client.LegacyWater.contribute(out);
            org.kylebeep.legacyconnector.v1_7_10.client.LegacyMapIcon.contribute(out);
            org.kylebeep.legacyconnector.v1_7_10.client.LegacySkullIcons.contribute(out);
            org.kylebeep.legacyconnector.v1_7_10.client.LegacyMapIconSheet.contribute(out);
            org.kylebeep.legacyconnector.v1_7_10.client.LegacyGuiTextures.contribute(out);
        }
    }

    /**
     * Mods' own atlases over a folder that is neither textures/blocks nor textures/items (Fisk's Heroes' booster icons in textures/icons)
     * name their sprites after the folder ({@code TextureMap.id}); the folder joins the modern block atlas as a directory source. Atlas
     * configurations of all packs are merged, so this adds to the converted jars' own.
     */
    private static void contributeModAtlasFolders(Map<String, Supplier<byte[]>> out) {
        java.util.Set<String> folders = legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap.mcc$extraFolders();
        if (folders.isEmpty()) return;
        com.google.gson.JsonArray sources = new com.google.gson.JsonArray();
        for (String folder : folders) {
            com.google.gson.JsonObject dir = new com.google.gson.JsonObject();
            dir.addProperty("type", "directory");
            dir.addProperty("source", folder);
            dir.addProperty("prefix", folder + "/");
            sources.add(dir);
        }
        com.google.gson.JsonObject atlas = new com.google.gson.JsonObject();
        atlas.add("sources", sources);
        byte[] bytes = atlas.toString().getBytes(StandardCharsets.UTF_8);
        out.putIfAbsent("assets/minecraft/atlases/blocks.json", () -> bytes);
        LOG.info("Mod atlas folders added to the block atlas: {}", folders);
    }

    /**
     * The real TextureStitchEvent.Post, fired when the modern block atlas has been stitched: only now do icons have their
     * atlas UVs, and mods that derive sub-icons from them (Chisel's connected textures) read them in this event. (The
     * Post fired while the pack is generated, above, runs before any atlas exists.)
     */
    public static void postStitched() {
        for (var atlas : new legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap[] {blockAtlas}) {
            if (atlas == null) continue;
            for (var sprite : atlas.mcc$sprites().values()) {
                // sprites of a mod's own class (MalisisIcon) compute their UVs from initSprite, which only the 1.7.10 stitcher called
                if (sprite.getClass() == legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureAtlasSprite.class) continue;
                try {
                    sprite.mcc$initFromAtlas();
                } catch (RuntimeException | LinkageError e) {
                    LOG.debug("initSprite of {} failed: {}", sprite, e.toString());
                }
            }
        }
        org.kylebeep.legacyconnector.v1_7_10.client.OwnSpriteTicks1710.stitched(blockAtlas, itemAtlas);
        if (blockAtlas != null) postStitch(new legacyconnector.v1_7_10.net.minecraftforge.client.event.TextureStitchEvent.Post(blockAtlas));
        if (itemAtlas != null) postStitch(new legacyconnector.v1_7_10.net.minecraftforge.client.event.TextureStitchEvent.Post(itemAtlas));
        org.kylebeep.legacyconnector.v1_6_4.bridge.SheetWrites147.stitched();
    }

    private static void postStitch(legacyconnector.v1_7_10.net.minecraftforge.client.event.TextureStitchEvent event) {
        try {
            legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event);
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("A TextureStitchEvent handler failed: {}", e.toString());
        }
        if (event instanceof legacyconnector.v1_7_10.net.minecraftforge.client.event.TextureStitchEvent.Post) {
            legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidRegistry.mcc$stitched();
        }
    }

    /** (called after all registerIcons) writes the textures of sprites mods built themselves, e.g. unstitched sheets. */
    private static void bakeSprites(legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap map, boolean block,
            Map<String, Supplier<byte[]>> out) {
        org.kylebeep.legacyconnector.v1_7_10.client.LegacySprites.bake(map, block, out);
    }

    /** {@code "modid:name"} -> {@code modid:blocks/name}; bare vanilla names map to the modern vanilla textures. */
    private static final Map<String, String> VANILLA_RENAMES = loadRenames("1.7.10");

    /**
     * 1.5.2's names of vanilla textures that 1.6 renamed, to the 1.7.10 ones ({@code blocks/wood} -> {@code blocks/planks_oak}); none of them is a
     * 1.7.10 name. Found by comparing the images of both games.
     */
    private static final Map<String, String> VANILLA_RENAMES_152 = loadRenames("1.5.2");

    /** 1.7.10 vanilla texture names that 1.13+ renamed ({@code blocks/planks_oak} -> {@code block/oak_planks}). */
    private static Map<String, String> loadRenames(String version) {
        Map<String, String> out = new java.util.HashMap<>();
        try (var in = Assets1710.class.getResourceAsStream("/legacyconnector/legacy/" + version + "/texture-renames.txt")) {
            if (in != null) {
                for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
                    String[] p = line.trim().split(" ");
                    if (p.length == 2) out.put(p[0], p[1]);
                }
            }
        } catch (java.io.IOException e) {
            // no table: legacy names are used as they are
        }
        return out;
    }

    private static volatile Map<String, String> legacyVanillaNames;

    /**
     * The 1.7.10 name of a modern vanilla texture ({@code minecraft:block/oak_sapling} -> {@code sapling_oak}), one that
     * {@link #texture} maps back to it: bare in its own atlas ({@code block}: the blocks one), else with its legacy folder
     * ({@code blocks/sapling_oak} for an item drawn with a block texture); null for other namespaces and folders.
     */
    public static String legacyVanillaTexture(ResourceLocation modern, boolean block) {
        String path = modern.getPath();
        boolean isBlock = path.startsWith("block/");
        if (!modern.getNamespace().equals("minecraft") || !isBlock && !path.startsWith("item/")) return null;
        Map<String, String> names = legacyVanillaNames;
        if (names == null) {
            names = new java.util.HashMap<>();
            for (var e : VANILLA_RENAMES.entrySet()) names.putIfAbsent(e.getValue(), e.getKey());
            legacyVanillaNames = names;
        }
        String folder = isBlock ? "blocks/" : "items/";
        String legacy = names.get(path);
        if (legacy == null || !legacy.startsWith(folder)) legacy = folder + path.substring(path.indexOf('/') + 1);
        return isBlock == block ? legacy.substring(folder.length()) : legacy;
    }

    /** {@code "modid:name"} -> {@code modid:blocks/name}; bare vanilla names map to the modern vanilla textures. */
    public static String texture(String legacy, boolean block) {
        if (legacy == null) return "minecraft:missingno";
        int colon = legacy.indexOf(':');
        String domain = colon < 0 ? "minecraft" : Ids.namespace(legacy.substring(0, colon));
        String name = colon < 0 ? legacy : legacy.substring(colon + 1);
        if (domain.equals("minecraft")) {
            // Vanilla names may carry their folder ("blocks/stone") or not.
            String bare = name.startsWith("blocks/") || name.startsWith("items/") ? name.substring(name.indexOf('/') + 1) : name;
            String folder = name.startsWith("items/") ? "items/" : name.startsWith("blocks/") ? "blocks/" : block ? "blocks/" : "items/";
            if (net.neoforged.fml.loading.FMLEnvironment.dist != null && net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
                String own = folder.equals("blocks/") ? org.kylebeep.legacyconnector.v1_7_10.client.LegacyWater.sprite(bare)
                        : org.kylebeep.legacyconnector.v1_7_10.client.LegacyMapIcon.sprite(bare);
                if (own != null) return own;
            }
            String renamed = VANILLA_RENAMES.get(folder + bare);
            if (renamed == null && !folder.equals(block ? "blocks/" : "items/")) renamed = null;
            if (renamed != null) return "minecraft:" + renamed;
            // ModLoader-era mods (and MCreator's) put their own textures in assets/minecraft/textures/{blocks,items}: no vanilla texture of that name, so the file
            // the mod ships is stitched under its legacy folder
            String shipped = modShippedMinecraftTexture(folder, bare);
            if (shipped != null) return shipped;
            String of152 = VANILLA_RENAMES_152.get(folder + bare);
            if (of152 != null) return texture(of152, block);
            String n = folder.equals("blocks/") ? VANILLA_TEXTURE_RENAMES.getOrDefault(bare, bare) : bare;
            return "minecraft:" + (folder.equals("items/") ? "item/" : "block/") + Ids.normalizePath(n);
        }
        return domain + ":" + (block ? "blocks/" : "items/") + Ids.normalizePath(name);
    }

    private static volatile java.util.Set<String> shippedMinecraftTextures;

    /**
     * Adds the {@code blocks/name} and {@code items/name} textures a mod's archive (or unpacked folder) holds for the {@code minecraft} domain.
     * {@code rootTextures}: a 1.5.2 mod, whose names without a domain were the class path files {@code /textures/blocks/name.png}.
     */
    static void minecraftTextures(java.nio.file.Path source, boolean rootTextures, java.util.Set<String> out) throws java.io.IOException {
        java.util.function.Consumer<String> file = path -> {
            String n = Ids.normalizePath(path);
            if (n.startsWith("assets/minecraft/")) n = n.substring("assets/minecraft/".length());
            else if (!rootTextures) return;
            if (n.endsWith(".png") && (n.startsWith("textures/blocks/") || n.startsWith("textures/items/"))) out.add(n.substring("textures/".length(), n.length() - 4));
        };
        if (java.nio.file.Files.isDirectory(source)) {
            for (String folder : new String[] {"assets/minecraft/textures", "textures"}) {
                java.nio.file.Path dir = source.resolve(folder);
                if (!java.nio.file.Files.isDirectory(dir)) continue;
                try (var walk = java.nio.file.Files.walk(dir)) {
                    walk.filter(java.nio.file.Files::isRegularFile).forEach(f -> file.accept(source.relativize(f).toString().replace('\\', '/')));
                }
            }
            return;
        }
        try (var zip = new java.util.zip.ZipFile(source.toFile())) {
            for (var en = zip.entries(); en.hasMoreElements();) file.accept(en.nextElement().getName());
        }
    }

    /**
     * The icon name of a 1.5.2 mod's block or item that names none: 1.5.2's {@code registerIcons} registered the plain unlocalized name
     * ({@code setUnlocalizedName("ruby")} draws {@code textures/items/ruby.png}); 1.6 introduced {@code setTextureName} and the {@code MISSING_ICON}
     * name. Null when the object is another version's, or no texture of that name exists: then the caller's MISSING_ICON name keeps the
     * fallbacks for content without an icon.
     */
    public static String defaultIcon152(Object owner, String unlocalizedName, boolean block) {
        if (unlocalizedName == null || unlocalizedName.isEmpty() || !made152(owner)) return null;
        return org.kylebeep.legacyconnector.core.pack.ModAssetIndex.exists(assetPath(texture(unlocalizedName, block)), Assets1710.class.getClassLoader()) ? unlocalizedName : null;
    }

    /** Whether a 1.5.2 mod made the block or item. */
    private static boolean made152(Object owner) {
        var mod = org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.implicitOwner(owner);
        return mod != null && mod.minecraftVersion().equals("1.5.2");
    }

    /**
     * An icon name that a vanilla item class builds from its item's own ({@code <name>_pulling_0}). In 1.5.2 these classes named vanilla's file
     * instead, whatever the item was called: {@code vanilla} is that file by its 1.7.10 name.
     */
    public static String partIcon(legacyconnector.v1_7_10.net.minecraft.item.Item item, String iconString, String suffix, String vanilla) {
        return item.mcc$vanilla == null && made152(item) ? vanilla : iconString + suffix;
    }

    /** The 1.7.10 texture name of each vanilla block class whose 1.5.2 {@code registerIcons} named vanilla's files, not the block's. */
    private static final Map<String, String> CLASS_TEXTURES_152 = Map.ofEntries(
            Map.entry("BlockAnvil", "anvil"), Map.entry("BlockBrewingStand", "brewing_stand"), Map.entry("BlockCactus", "cactus"), Map.entry("BlockCarrot", "carrots"),
            Map.entry("BlockCauldron", "cauldron"), Map.entry("BlockCocoa", "cocoa"), Map.entry("BlockCrops", "wheat"), Map.entry("BlockEndPortalFrame", "endframe"),
            Map.entry("BlockFarmland", "farmland"), Map.entry("BlockFire", "fire"), Map.entry("BlockHugeMushroom", "mushroom_block"), Map.entry("BlockMelon", "melon"),
            Map.entry("BlockPotato", "potatoes"), Map.entry("BlockPumpkin", "pumpkin"), Map.entry("BlockQuartz", "quartz_block"), Map.entry("BlockRedstoneWire", "redstone_dust"),
            Map.entry("BlockSandStone", "sandstone"), Map.entry("BlockStem", "melon_stem"), Map.entry("BlockTNT", "tnt"), Map.entry("BlockWood", "planks"),
            Map.entry("BlockWorkbench", "crafting_table"));

    /**
     * What the vanilla block class a 1.5.2 mod's block extends put before {@code _side}, {@code _stage_0}...: its own vanilla name (a mod's crop
     * without {@code registerIcons} looks like wheat). Null for other versions' blocks and for classes that used the block's name.
     */
    public static String classTexture152(Block block) {
        String own = classTexture152(block.getClass());
        if (own == null && !(block instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockDoor) || !made152(block)) return null;
        return own != null ? own : block.getMaterial() == legacyconnector.v1_7_10.net.minecraft.block.material.Material.iron ? "door_iron" : "door_wood";
    }

    static String classTexture152(Class<?> type) {
        for (Class<?> c = type; c != null && c != Block.class; c = c.getSuperclass()) {
            String own = c.getName().startsWith("legacyconnector.") ? CLASS_TEXTURES_152.get(c.getSimpleName()) : null;
            if (own != null) return own;
        }
        return null;
    }

    /** {@code "ns:blocks/name"} to {@code assets/ns/textures/blocks/name.png}. */
    static String assetPath(String sprite) {
        int colon = sprite.indexOf(':');
        return "assets/" + sprite.substring(0, colon) + "/textures/" + sprite.substring(colon + 1) + ".png";
    }

    /** {@code minecraft:blocks/name} when a legacy mod ships assets/minecraft/textures/blocks/name.png and the game has no texture of that name, else null. */
    private static String modShippedMinecraftTexture(String folder, String bare) {
        java.util.Set<String> set = shippedMinecraftTextures;
        if (set == null) {
            set = new java.util.HashSet<>();
            for (org.kylebeep.legacyconnector.core.LegacyModRecord m : org.kylebeep.legacyconnector.core.LegacyMods.ordered()) {
                try {
                    minecraftTextures(m.originalFile(), m.minecraftVersion().equals("1.5.2"), set);
                } catch (java.io.IOException | RuntimeException e) {
                    LOG.debug("The files of {} could not be listed; textures it adds to the minecraft domain are not found", m, e);
                }
            }
            shippedMinecraftTextures = set;
        }
        String name = Ids.normalizePath(bare);
        if (!set.contains(folder + name)) return null;
        // a texture the game has itself wins (mods that ship vanilla-named files are resource packs, not content)
        String modern = (folder.equals("items/") ? "item/" : "block/") + name;
        if (Assets1710.class.getResource("/assets/minecraft/textures/" + modern + ".png") != null) return null;
        return "minecraft:" + folder + name;
    }

    /** perf.shareBlockModels: metadata values with identical models share the first one's file. */
    private static final boolean SHARE_MODELS = org.kylebeep.legacyconnector.core.LegacyConfig.perfShareBlockModels();

    /** A metadata model that was not written ({@code ns:block/x_m3}) -> the identical model written for it ({@code ns:block/x_m0}). */
    private static final Map<String, String> SHARED_MODELS = new java.util.concurrent.ConcurrentHashMap<>();

    /** The generated model file of a block's metadata model ({@code ns:block/x_mN}), which may be an earlier value's identical one. */
    public static String blockModel(String model) {
        return SHARED_MODELS.getOrDefault(model, model);
    }

    private static void blockModels(Block b, Map<String, Supplier<byte[]>> out) {
        if (b.mcc$modern == null) return;
        writeBlockModels(b, BuiltInRegistries.BLOCK.getKey(b.mcc$modern), false, out);
        if (b.mcc$modern instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter a && a.deepVariant() != null) {
            ResourceLocation deep = BuiltInRegistries.BLOCK.getKey(a.deepVariant().block());
            writeBlockModels(b, deep, true, out);
            for (var t : org.kylebeep.legacyconnector.v1_7_10.bridge.TwinOreItems1710.all()) {
                if (!org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter.sameFamily(t.item().getBlock(), a.deepVariant().block())) continue;
                ResourceLocation item = BuiltInRegistries.ITEM.getKey(t.item());
                JsonObject model = new JsonObject();
                if (isbrhIn3d(b)) {
                    // drawn by the ore's own block renderer, like the ore's item, with deepslate icons (DeepSprites)
                    model.addProperty("parent", "minecraft:builtin/entity");
                    model.add("display", BLOCK_DISPLAY.deepCopy());
                    JsonObject tex = new JsonObject();
                    tex.addProperty("particle", org.kylebeep.legacyconnector.v1_7_10.client.OreBackgrounds.deepslateSprite(iconName(b, 1, t.blockMeta())));
                    model.add("textures", tex);
                } else {
                    model.addProperty("parent", blockModel(deep.getNamespace() + ":block/" + deep.getPath() + "_m" + t.blockMeta()));
                    heldBlock(model, b);
                }
                put(out, "assets/" + item.getNamespace() + "/models/item/" + item.getPath() + ".json", model);
            }
        }
    }

    /** The metadata values a block has states for: 0 to 15, and its subtype blocks' higher ones in a pack with raised limits. */
    private static int[] modelMetas(Block b) {
        var low = java.util.stream.IntStream.range(0, 16);
        if (!(b.mcc$modern instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter a)) return low.toArray();
        return java.util.stream.IntStream.concat(low, a.members().stream().flatMapToInt(m -> java.util.Arrays.stream(m.ownMetas())).filter(m -> m > 15)).toArray();
    }

    private static void writeBlockModels(Block b, ResourceLocation id, boolean deepslate, Map<String, Supplier<byte[]>> out) {
        // another version's assets translated this block's own files (a 1.12.2 add-on's block extending a mod's 1.7.10 block)
        if (org.kylebeep.legacyconnector.core.pack.BlockAssetClaims.claimed(id)) return;
        boolean oreBlock = b.mcc$modern instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter a && a.deepVariant() != null;
        JsonObject variants = new JsonObject();
        Map<String, String> written = SHARE_MODELS ? new java.util.HashMap<>() : null;
        for (int meta : modelMetas(b)) {
            String[] faces = new String[6];
            for (int side = 0; side < 6; side++) {
                faces[side] = iconName(b, side, meta);
                if (deepslate) faces[side] = org.kylebeep.legacyconnector.v1_7_10.client.OreBackgrounds.deepslateTexture(faces[side], out);
                else if (oreBlock && net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
                    org.kylebeep.legacyconnector.v1_7_10.client.OreBackgrounds.noteOreSprite(faces[side]);
                }
            }
            boolean stairs = b.getRenderType() == 10;
            boolean torch = b.getRenderType() == 2;
            // a mod slab's box depends on the metadata (upper half: bit 8), which the block's bounds alone do not show
            if (b instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockSlab slab) slab.mcc$modelBounds(meta);
            JsonObject model = stairs ? stairsModel(stairsSides(faces, meta), faces[2]) : torch ? torchModel(faces[0], (meta & 7) >= 1 && (meta & 7) <= 4)
                    : b.getRenderType() == 20 ? vineModel(b, faces[0], meta) : model(b, faces, false, stateBox(b, meta));
            String path = "block/" + id.getPath() + "_m" + meta;
            String same = written == null ? null : written.putIfAbsent(model.toString(), path);
            if (same != null) {
                // the model of an earlier metadata value, unchanged (most blocks draw all 16 values alike; stairs rotate one
                // model in the variant): the variant names that model, which is baked once instead of once per value
                SHARED_MODELS.put(id.getNamespace() + ":" + path, id.getNamespace() + ":" + same);
                path = same;
            } else {
                SHARED_MODELS.remove(id.getNamespace() + ":" + path);
                put(out, "assets/" + id.getNamespace() + "/models/" + path + ".json", model);
            }
            JsonObject v = new JsonObject();
            v.addProperty("model", id.getNamespace() + ":" + path);
            if (stairs) {
                // Legacy facing bits: 0 east, 1 west, 2 south, 3 north; bit 2 upside-down. The model faces east.
                int y = new int[] {0, 180, 90, 270}[meta & 3];
                if (y != 0) v.addProperty("y", y);
                if ((meta & 4) != 0) v.addProperty("x", 180);
                v.addProperty("uvlock", true);
            }
            if (torch && (meta & 7) >= 1 && (meta & 7) <= 4) {
                // the wall torch model faces east; the metadata names the wall (west, east, north, south neighbour)
                int y = new int[] {0, 180, 90, 270}[(meta & 7) - 1];
                if (y != 0) v.addProperty("y", y);
            }
            variants.add("meta=" + meta, v);
        }
        if (b instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockSlab slab) slab.mcc$modelBounds(0);
        JsonObject state = new JsonObject();
        state.add("variants", variants);
        put(out, "assets/" + id.getNamespace() + "/blockstates/" + id.getPath() + ".json", state);
        if (b.mcc$modern instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter base && (!deepslate || base.deepVariant() != null)) {
            // flattened subtype blocks (BlockFlattening1710) show the base block's models of the metadata values they hold
            for (var member : (deepslate ? base.deepVariant() : base).members()) {
                ResourceLocation mid = BuiltInRegistries.BLOCK.getKey(member.block());
                int[] metas = member.ownMetas();
                JsonObject memberVariants = new JsonObject();
                for (int meta : metas) memberVariants.add(metas.length == 1 ? "" : "meta=" + meta, variants.get("meta=" + meta).deepCopy());
                JsonObject memberState = new JsonObject();
                memberState.add("variants", memberVariants);
                put(out, "assets/" + mid.getNamespace() + "/blockstates/" + mid.getPath() + ".json", memberState);
            }
        }
    }

    /**
     * Render type 20, vines (RenderBlocks.renderBlockVine): a plane 0.05 in front of each side the metadata names (1 south, 2 west,
     * 4 north, 8 east), and under the block above for metadata 0; drawn from both sides, tinted like foliage when the block colours
     * itself. Witchery's Spanish moss is one.
     */
    private static JsonObject vineModel(Block b, String texture, int meta) {
        JsonObject model = new JsonObject();
        model.addProperty("parent", "minecraft:block/block");
        model.addProperty("ambientocclusion", false);
        model.addProperty("render_type", "minecraft:cutout");
        JsonObject tex = new JsonObject();
        tex.addProperty("vine", texture);
        tex.addProperty("particle", texture);
        model.add("textures", tex);
        boolean tint = tinted(b);
        JsonArray els = new JsonArray();
        double f = 0.8; // 0.05 of a block, in model units
        if ((meta & 1) != 0) els.add(plane(new double[] {0, 0, 16 - f}, new double[] {16, 16, 16 - f}, "north", "south", tint));
        if ((meta & 2) != 0) els.add(plane(new double[] {f, 0, 0}, new double[] {f, 16, 16}, "west", "east", tint));
        if ((meta & 4) != 0) els.add(plane(new double[] {0, 0, f}, new double[] {16, 16, f}, "north", "south", tint));
        if ((meta & 8) != 0) els.add(plane(new double[] {16 - f, 0, 0}, new double[] {16 - f, 16, 16}, "west", "east", tint));
        if (meta == 0) els.add(plane(new double[] {0, 16 - f, 0}, new double[] {16, 16 - f, 16}, "down", "up", tint));
        model.add("elements", els);
        return model;
    }

    /** A zero-thickness element showing the vine texture on its two opposite faces. */
    private static JsonObject plane(double[] from, double[] to, String face1, String face2, boolean tint) {
        JsonObject el = new JsonObject();
        JsonArray a = new JsonArray();
        for (double d : from) a.add(d);
        JsonArray c = new JsonArray();
        for (double d : to) c.add(d);
        el.add("from", a);
        el.add("to", c);
        el.addProperty("shade", false);
        JsonObject faces = new JsonObject();
        for (String n : new String[] {face1, face2}) {
            JsonObject face = new JsonObject();
            face.addProperty("texture", "#vine");
            JsonArray uv = new JsonArray();
            uv.add(0);
            uv.add(0);
            uv.add(16);
            uv.add(16);
            face.add("uv", uv);
            if (tint) face.addProperty("tintindex", 0);
            faces.add(n, face);
        }
        el.add("faces", faces);
        return el;
    }

    /**
     * Render type 2, torches (RenderBlocks.renderBlockTorch): vanilla's torch or wall torch model with the block's own sprite. A plain
     * box of the torch's bounds drew the torch sprite on every face (several torches inside one block).
     */
    private static JsonObject torchModel(String texture, boolean wall) {
        JsonObject model = new JsonObject();
        model.addProperty("parent", wall ? "minecraft:block/template_torch_wall" : "minecraft:block/template_torch");
        model.addProperty("render_type", "minecraft:cutout");
        JsonObject tex = new JsonObject();
        tex.addProperty("torch", texture);
        tex.addProperty("particle", texture);
        model.add("textures", tex);
        return model;
    }

    private static final String[] SIDES = {"down", "up", "north", "south", "west", "east"};
    /** The side clockwise of each, seen from above. */
    private static final int[] CLOCKWISE = {0, 1, 5, 4, 2, 3};

    /**
     * The pictures of the model of stairs that faces east, each on the face that ends up where 1.7.10 drew it: {@code getIcon(side, meta)} names the
     * sides of the world, whichever way the stairs face, and the variant turns the model (over x, then clockwise).
     */
    static String[] stairsSides(String[] faces, int meta) {
        int quarters = new int[] {0, 2, 1, 3}[meta & 3];
        String[] of = new String[6];
        for (int side = 0; side < 6; side++) {
            int at = (meta & 4) != 0 && side < 4 ? side ^ 1 : side;
            for (int i = 0; i < quarters; i++) at = CLOCKWISE[at];
            of[side] = faces[at];
        }
        return of;
    }

    /** The item's: {@code renderBlockAsItem} had the high half in the north, where the hands and slots turn the model's eastern one. */
    static String[] stairsItemSides(String[] faces) {
        String[] of = faces.clone();
        for (int side = 2; side < 6; side++) of[CLOCKWISE[side]] = faces[side];
        return of;
    }

    private static boolean sameSides(String[] faces) {
        return faces[2].equals(faces[3]) && faces[2].equals(faces[4]) && faces[2].equals(faces[5]);
    }

    /** Stairs that face east, one picture a side; the game's model, which has one for all four, where they are alike. */
    static JsonObject stairsModel(String[] faces, String particle) {
        JsonObject model = new JsonObject();
        model.addProperty("parent", "minecraft:block/stairs");
        JsonObject tex = new JsonObject();
        tex.addProperty("bottom", faces[0]);
        tex.addProperty("top", faces[1]);
        tex.addProperty("side", faces[2]);
        tex.addProperty("particle", particle);
        if (!sameSides(faces)) {
            for (int side = 2; side < 6; side++) tex.addProperty(SIDES[side], faces[side]);
            JsonArray elements = new JsonArray();
            for (int[] b : new int[][] {{0, 0, 0, 16, 8, 16}, {8, 8, 0, 16, 16, 16}}) {
                JsonObject faceOf = new JsonObject();
                for (int side = 0; side < 6; side++) {
                    if (side == 0 && b[1] > 0) continue; // the lower half hides it
                    int[] uv = side < 2 ? new int[] {b[0], b[2], b[3], b[5]}
                            : new int[] {side == 2 ? 16 - b[3] : side == 3 ? b[0] : side == 4 ? b[2] : 16 - b[5], 16 - b[4],
                                    side == 2 ? 16 - b[0] : side == 3 ? b[3] : side == 4 ? b[5] : 16 - b[2], 16 - b[1]};
                    JsonObject face = new JsonObject();
                    JsonArray at = new JsonArray();
                    for (int v : uv) at.add(v);
                    face.add("uv", at);
                    face.addProperty("texture", side == 0 ? "#bottom" : side == 1 ? "#top" : "#" + SIDES[side]);
                    boolean edge = side != 1 && side != 4 || side == 1 && b[4] == 16 || side == 4 && b[0] == 0;
                    if (edge) face.addProperty("cullface", SIDES[side]);
                    faceOf.add(SIDES[side], face);
                }
                JsonObject element = new JsonObject();
                element.add("from", plain(b[0], b[1], b[2]));
                element.add("to", plain(b[3], b[4], b[5]));
                element.add("faces", faceOf);
                elements.add(element);
            }
            model.add("elements", elements);
        }
        model.add("textures", tex);
        return model;
    }

    /** The own model of the item of stairs whose sides are not alike; null when the block's shows the same. */
    private static JsonObject stairsItem(Block b, int meta) {
        if (b.getRenderType() != 10) return null;
        String[] faces = new String[6];
        for (int side = 0; side < 6; side++) faces[side] = iconName(b, side, meta);
        return sameSides(faces) ? null : stairsModel(stairsItemSides(faces), faces[2]);
    }

    private static boolean isbrhIn3d(Block b) {
        try {
            int rt = b.getRenderType();
            var h = legacyconnector.v1_7_10.cpw.mods.fml.client.registry.RenderingRegistry.mcc$blockHandler(rt);
            return h != null && h.shouldRender3DInInventory(rt);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /**
     * The hands' places of a block drawn from its model. {@code renderBlockAsItem} turned only the types it drew as one cube; the stairs, gate and
     * wall models of today stand a quarter turn away from its boxes ({@code ItemBlockShapes}). 1.2.5 turned no block in the hands; on a head it made
     * the whole half turn itself.
     */
    static void heldBlock(JsonObject model, Block b) {
        heldBlock(model, b, legacyconnector.v1_6_4.net.minecraft.util.Ids.madeFor125(b));
    }

    static void heldBlock(JsonObject model, Block b, boolean for125) {
        int type = b.getRenderType();
        if (org.kylebeep.legacyconnector.v1_7_10.client.ItemBlockShapes.cube(type)) {
            HeldDisplay1710.block(display(model), true);
            if (for125) HeldDisplay1710.hands(display(model), false);
        }
        else if (legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks.renderItemIn3d(type)) {
            HeldDisplay1710.block(display(model), HeldDisplay1710.turned(type, for125));
        }
    }

    /** ItemRenderer.renderItem's test for holding one of the game's own block shapes as a block. */
    private static boolean heldIn3d(Item item, Block b) {
        try {
            return item.getSpriteNumber() == 0 && legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks.renderItemIn3d(b.getRenderType());
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** Whether 1.7.10 drew the block's item as a 3D block (RenderItem: RenderBlocks.renderItemIn3d, FML for ISBRH ids). */
    public static boolean inventory3d(Block b) {
        try {
            int rt = b.getRenderType();
            if (legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks.renderItemIn3d(rt)) return true;
            var h = legacyconnector.v1_7_10.cpw.mods.fml.client.registry.RenderingRegistry.mcc$blockHandler(rt);
            return h != null && h.shouldRender3DInInventory(rt);
        } catch (RuntimeException | LinkageError e) {
            return true;
        }
    }

    /** An icon's sprite name; mods' own icon classes can be half-initialised (wrapping a sprite that never registered). */
    private static String nameOf(IIcon icon) {
        return nameOf(icon, true);
    }

    /** {@link #nameOf(IIcon)} of an item's icon, in the atlas the item names. */
    private static String nameOf(IIcon icon, Item item) {
        boolean block = false;
        try {
            block = item.getSpriteNumber() == 0;
        } catch (RuntimeException | LinkageError e) {
            // the item atlas
        }
        return nameOf(icon, block);
    }

    private static String nameOf(IIcon icon, boolean block) {
        try {
            String name = icon == null ? null : icon.mcc$modernName(block);
            // A sub-icon of a texture sheet (connected textures: "chisel:blocks/x-ctmv|0.0") is named after its sheet; the
            // suffix is no valid resource location, so models point at the whole sheet.
            if (name != null && name.indexOf('|') > 0) name = name.substring(0, name.indexOf('|'));
            // A mod's own IIcon wrapping a vanilla one (Twilight Forest's giant blocks) reports the bare 1.7.10 name ("obsidian"),
            // which is no modern sprite id; name folders mark ids the shim already produced.
            if (name != null && name.indexOf('/') < 0 && !name.endsWith("missingno")) name = texture(name, block);
            if (name != null) return name;
        } catch (RuntimeException | LinkageError e) {
            // falls through
        }
        return "minecraft:missingno";
    }

    /**
     * A block with no icon at all that something else draws (a tile entity renderer, a block rendering handler: Witchery's chests, Minechem's
     * storage, EnderIO's walls) shows a plain texture of its material in inventories and as break particles, not the purple-black cube; a block
     * the game draws from icons stays the missing texture, so a real defect is still visible.
     */
    private static String neutralTexture(Block b) {
        try {
            boolean drawnElsewhere = b.getRenderType() != 0 || b.hasTileEntity(0);
            if (!drawnElsewhere) return "minecraft:missingno";
            var m = b.getMaterial();
            if (m == legacyconnector.v1_7_10.net.minecraft.block.material.Material.wood) return "minecraft:block/oak_planks";
            if (m == legacyconnector.v1_7_10.net.minecraft.block.material.Material.iron || m == legacyconnector.v1_7_10.net.minecraft.block.material.Material.anvil) {
                return "minecraft:block/iron_block";
            }
            if (m == legacyconnector.v1_7_10.net.minecraft.block.material.Material.glass) return "minecraft:block/glass";
            if (m == legacyconnector.v1_7_10.net.minecraft.block.material.Material.cloth) return "minecraft:block/white_wool";
            return "minecraft:block/stone";
        } catch (RuntimeException | LinkageError e) {
            return "minecraft:missingno";
        }
    }

    private static final java.util.Set<String> ICON_FAILURES = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * The icon a block that never registered one got from vanilla's default ({@code MISSING_ICON_BLOCK_<id>_<name>}, a sprite no file backs):
     * it counts as no icon, so the other fallbacks (the block's own registrations, a neutral texture) are tried before it is drawn.
     */
    private static boolean placeholder(String modernName) {
        return modernName.equals("minecraft:missingno") || modernName.contains("missing_icon_block_") || modernName.contains("missing_icon_item_");
    }

    private static String iconName(Block b, int side, int meta) {
        try {
            IIcon icon = b.getIcon(side, meta);
            if (Flags.DEBUG_ICONS.get() != null && b.getClass().getName().contains(Flags.DEBUG_ICONS.get()) && meta < 3) {
                LOG.info("icon debug {} side {} meta {} -> {} ({})", b.getClass().getName(), side, meta, icon == null ? null : icon.getIconName(), icon == null ? null : icon.getClass().getName());
            }
            if (icon != null) {
                String name = nameOf(icon);
                if (!name.contains("missing_icon_block_") && !name.contains("missing_icon_item_")) return name;
            }
            // no report yet: the fallbacks below may still find one of its icons (the final choice is reported where it is made)
            if (meta == 0 && ICON_FAILURES.add(b.getClass().getName())) {
                LOG.debug("getIcon({}, 0) of {} returned null; trying its other icons", side, b.getClass().getName());
            }
        } catch (RuntimeException e) {
            // invalid metadata for this block (array index etc.): fall back to metadata 0
            if (meta == 0 && ICON_FAILURES.add(b.getClass().getName())) {
                LOG.warn("getIcon({}, 0) of {} failed; its model uses the missing texture: {}", side, b.getClass().getName(), e.toString());
            }
        }
        if (meta != 0) return iconName(b, side, 0);
        // no icon for metadata 0 (a block that only draws some variants): any other metadata's icon beats the missing-texture cube
        for (int m = 1; m < 16; m++) {
            try {
                IIcon icon = b.getIcon(side, m);
                String name = icon == null ? null : nameOf(icon);
                if (name != null && !placeholder(name)) return name;
            } catch (RuntimeException e) {
                // next metadata
            }
        }
        // getIcon overridden to read a table registerBlockIcons left empty for this block (ChromatiCraft's TESR-drawn machines,
        // BlockModelledChromaTile): the icon it did register in blockIcon (their particle texture) beats the missing texture.
        IIcon own = b.mcc$blockIcon();
        if (own != null && !placeholder(nameOf(own))) return nameOf(own);
        // the icons it registered, wherever it keeps them (Binnie's machines hand theirs to their own tables, drawn by a TESR)
        for (IIcon registered : b.mcc$registeredIcons) {
            String name = nameOf(registered);
            if (!placeholder(name)) return name;
        }
        String neutral = neutralTexture(b);
        if (ICON_FAILURES.add(b.getClass().getName() + "#none")) {
            if (placeholder(neutral)) {
                LOG.warn("{} has no icon for side {} in any metadata and nothing else draws it; its model uses the missing texture", b.getClass().getName(), side);
            } else {
                LOG.info("{} has no icon for side {} in any metadata; its own renderer draws it, and its model (breaking particles) uses {}", b.getClass().getName(), side, neutral);
            }
        }
        return neutral;
    }

    /**
     * Plants drawn by a mod's own block renderer (a custom render id): legacy plants are BlockBush subclasses and
     * their renderers draw crossed planes, which the vanilla cross model reproduces.
     */
    private static boolean plantLike(Block b, int renderType) {
        return renderType > 41 && b instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockBush;
    }

    /** Whether a legacy block colours itself (its model then marks its faces as tinted). */
    public static boolean tinted(Block b) {
        if (b instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockLeaves || b instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockGrass
                || b instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockTallGrass || b instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockVine) {
            return true;
        }
        try {
            return org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter.overrides(b, "colorMultiplier",
                    legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess.class, int.class, int.class, int.class)
                    || org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter.overrides(b, "getRenderColor", int.class)
                    || org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter.overrides(b, "getBlockColor");
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /**
     * Whether a standard block refuses every side even next to air: 1.7.10 then drew nothing for it, while its icon (often the
     * TESR's model texture) as a cube hid the real model.
     */
    private static boolean noSides(Block b) {
        if (b.getRenderType() != 0) return false;
        try {
            var air = org.kylebeep.legacyconnector.v1_7_10.bridge.BlockAccessView.of(net.minecraft.world.level.EmptyBlockGetter.INSTANCE);
            for (int side = 0; side < 6; side++) {
                int x = side == 4 ? -1 : side == 5 ? 1 : 0, y = 64 + (side == 0 ? -1 : side == 1 ? 1 : 0), z = side == 2 ? -1 : side == 3 ? 1 : 0;
                if (b.shouldSideBeRendered(air, x, y, z, side)) return false;
            }
            return true;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** Whether the block says no to both passes a chunk is drawn in: its item is drawn, the block in the world is not. */
    static boolean noPass(Block b) {
        try {
            return !b.canRenderInPass(0) && !b.canRenderInPass(1);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** @param item the model of the block's item, which {@code renderBlockAsItem} drew whole, without asking the block for sides or passes */
    static JsonObject model(Block b, String[] faces, boolean item) {
        return model(b, faces, item, null);
    }

    /**
     * The box of a metadata value where the game's class of the block sets it (an open trapdoor, a pressed button), or null: the block's bounds. A slab's are
     * set around the model instead.
     */
    private static double[] stateBox(Block b, int meta) {
        if (b instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockSlab || b.getRenderType() != 0) return null;
        return org.kylebeep.legacyconnector.v1_7_10.client.StateShapes1710.box(b, meta);
    }

    private static JsonObject model(Block b, String[] faces) {
        return model(b, faces, false, null);
    }

    private static JsonObject model(Block b, String[] faces, boolean item, double[] stateBox) {
        JsonObject model = new JsonObject();
        JsonObject tex = new JsonObject();
        if (b.getRenderType() == 22 || b.getRenderType() == -1 || org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockCore.drawnByNobody(b.getRenderType())
                || !item && (noSides(b) || noPass(b))) {
            // 22: chest; -1: not drawn as a block at all (a TileEntitySpecialRenderer draws it, e.g. BiblioCraft); a standard
            // block that draws none of its sides is the same (Witchery's oven, distillery, candelabra: TESR models).
            // Chest-style: no geometry, the tile entity renderer draws it; keep the particle texture for breaking.
            tex.addProperty("particle", faces[0]);
            model.add("textures", tex);
            return model;
        }
        int rt = b.getRenderType();
        if (rt == 6) {
            // Crops: four planes in a '#'.
            model.addProperty("parent", "minecraft:block/crop");
            tex.addProperty("crop", faces[0]);
            model.addProperty("render_type", "minecraft:cutout");
        } else if (rt == 32) {
            // Wall: the world shape is drawn by VanillaBlockRenderers (it depends on the neighbours); this model is the item's and the particles'
            model.addProperty("parent", "minecraft:block/wall_inventory");
            tex.addProperty("wall", faces[2]);
        } else if (rt == 11) {
            // Fence: the world shape (post and the arms canConnectFenceTo asks for) is drawn by VanillaBlockRenderers; this model is the item's,
            // the two posts and bars RenderBlocks.renderBlockAsItem drew for type 11, and the particles'
            model.addProperty("parent", "minecraft:block/fence_inventory");
            tex.addProperty("texture", faces[2]);
        } else if (rt == 21) {
            // Fence gate: the world shape (open or closed, facing) is drawn by VanillaBlockRenderers; this model is the item's, the closed
            // gate RenderBlocks.renderBlockAsItem drew for type 21 (renderItemIn3d), and the particles'. Was a cube of the planks (#674).
            model.addProperty("parent", "minecraft:block/template_fence_gate");
            tex.addProperty("texture", faces[2]);
        } else if (rt == 27) {
            // Dragon egg shape (RenderBlocks.renderBlockDragonEgg): Witchery's infinity egg is a recoloured one.
            model.addProperty("parent", "minecraft:block/dragon_egg");
            tex.addProperty("all", faces[1]);
        } else if (rt == 1 || rt == 40 || plantLike(b, rt)) {
            model.addProperty("parent", tinted(b) ? "minecraft:block/tinted_cross" : "minecraft:block/cross");
            tex.addProperty("cross", faces[0]);
            model.addProperty("render_type", "minecraft:cutout");
        } else {
            org.kylebeep.legacyconnector.v1_7_10.client.VanillaBlockRenderers.noteIfUnhandled(b, rt,
                    legacyconnector.v1_7_10.cpw.mods.fml.client.registry.RenderingRegistry.mcc$blockHandler(rt) != null);
            String[] names = {"down", "up", "north", "south", "west", "east"};
            for (int i = 0; i < 6; i++) tex.addProperty(names[i], faces[i]);
            double[] box = stateBox != null ? stateBox : bounds(b);
            double x1 = box[0], y1 = box[1], z1 = box[2], x2 = box[3], y2 = box[4], z2 = box[5];
            boolean full = x1 <= 0 && y1 <= 0 && z1 <= 0 && x2 >= 1 && y2 >= 1 && z2 >= 1;
            if (full && !tinted(b)) {
                model.addProperty("parent", "minecraft:block/cube");
            } else {
                model.addProperty("parent", "minecraft:block/block");
                JsonObject el = new JsonObject();
                el.add("from", vec(x1, y1, z1));
                el.add("to", vec(x2, y2, z2));
                JsonObject f = new JsonObject();
                boolean tint = tinted(b);
                for (int side = 0; side < 6; side++) {
                    String n = names[side];
                    JsonObject face = new JsonObject();
                    face.addProperty("texture", "#" + n);
                    if (stateBox != null) face.add("uv", org.kylebeep.legacyconnector.core.pack.OldTexels.uv(side, box));
                    // a face on the block's boundary is hidden by an opaque neighbour, as in 1.7.10
                    String cull = boundary(n, x1, y1, z1, x2, y2, z2);
                    if (cull != null) face.addProperty("cullface", cull);
                    if (tint) face.addProperty("tintindex", 0);
                    f.add(n, face);
                }
                el.add("faces", f);
                JsonArray els = new JsonArray();
                els.add(el);
                model.add("elements", els);
            }
            if (!b.isOpaqueCube()) model.addProperty("render_type", b.getRenderBlockPass() == 1 ? "minecraft:translucent" : "minecraft:cutout");
        }
        // 1.7.10's digging and breaking particles took getIcon(0, meta): the other sides may be other variants (painted cable rows)
        tex.addProperty("particle", faces[0]);
        model.add("textures", tex);
        return model;
    }

    private static String boundary(String face, double x1, double y1, double z1, double x2, double y2, double z2) {
        return switch (face) {
            case "down" -> y1 <= 0 ? face : null;
            case "up" -> y2 >= 1 ? face : null;
            case "north" -> z1 <= 0 ? face : null;
            case "south" -> z2 >= 1 ? face : null;
            case "west" -> x1 <= 0 ? face : null;
            default -> x2 >= 1 ? face : null;
        };
    }

    private static JsonArray plain(double x, double y, double z) {
        JsonArray a = new JsonArray();
        a.add(x);
        a.add(y);
        a.add(z);
        return a;
    }

    /**
     * 1.7.10's slot view of a block RenderBlocks drew itself: its west face on the left, its south face on the right (RenderItem turned it 210 about x,
     * 45 and -90 about y, renderBlockAsItem 90 back). {@code minecraft:block/block} shows the opposite corner, which hid the front of a machine whose
     * icon differs by side (Thermal Expansion's machines showed the plain side in the slot).
     */
    static JsonObject slotDisplay() {
        JsonObject gui = new JsonObject();
        gui.add("rotation", plain(30, 45, 0));
        gui.add("translation", plain(0, 0, 0));
        gui.add("scale", plain(0.625, 0.625, 0.625));
        JsonObject display = new JsonObject();
        display.add("gui", gui);
        return display;
    }

    /**
     * Stairs, walls and fence gates: the slot views of today's own models of them show stairs and walls the other way round than 1.7.10's boxes did, and
     * a gate a quarter larger. A fence's looks as it did.
     */
    static boolean slotTurned(int renderType) {
        return renderType == 10 || renderType == 32 || renderType == 21;
    }

    /**
     * The item's own model where the block's class gives its item a box of its own ({@code setBlockBoundsForItemRender}, which renderBlockAsItem asked
     * for the render types that are one box): a sensor that is a small bar was a full cube in slots and hands. Null: the item shows the block's model.
     */
    static JsonObject itemShape(Block b, int meta) {
        double[] box = itemBox(b, meta);
        double[] was = bounds(b);
        if (box == null) {
            if (b.getRenderType() != 0 || !noSides(b) && !noPass(b)) return null;
            box = was; // the block's own model has no faces, its item has them all
        }
        String[] faces = new String[6];
        for (int side = 0; side < 6; side++) faces[side] = iconName(b, side, meta);
        setBounds(b, box);
        try {
            return model(b, faces, true);
        } finally {
            setBounds(b, was);
        }
    }

    /** The box the block's class sets for its item, or null when it sets none or the one the block's model has. The block keeps its bounds. */
    static double[] itemBox(Block b, int meta) {
        if (!org.kylebeep.legacyconnector.v1_7_10.client.ItemBlockShapes.cube(b.getRenderType()) || !setsItemBounds(b.getClass())) return null;
        double[] was = bounds(b);
        try {
            if (b instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockSlab slab) slab.mcc$modelBounds(meta); // the model's box, see writeBlockModels
            double[] state = stateBox(b, meta), shown = state != null ? state : bounds(b);
            b.setBlockBoundsForItemRender();
            double[] box = bounds(b);
            return java.util.Arrays.equals(shown, box) ? null : box;
        } catch (RuntimeException | LinkageError e) {
            org.kylebeep.legacyconnector.core.degraded.LegacyCall.failed("setBlockBoundsForItemRender", b, e, null);
            return null;
        } finally {
            setBounds(b, was);
        }
    }

    /** Whether a class below {@link Block} gives the block's item bounds of its own (asked for every item drawn). */
    public static boolean setsItemBounds(Class<?> type) {
        return SETS_ITEM_BOUNDS.get(type);
    }

    private static final ClassValue<Boolean> SETS_ITEM_BOUNDS = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && c != Block.class; c = c.getSuperclass()) {
                try {
                    Declared.method(c, "setBlockBoundsForItemRender");
                    return true;
                } catch (NoSuchMethodException ignored) {
                } catch (LinkageError e) {
                    return false;
                }
            }
            return false;
        }
    };

    private static double[] bounds(Block b) {
        return new double[] {b.getBlockBoundsMinX(), b.getBlockBoundsMinY(), b.getBlockBoundsMinZ(), b.getBlockBoundsMaxX(), b.getBlockBoundsMaxY(),
                b.getBlockBoundsMaxZ()};
    }

    private static void setBounds(Block b, double[] box) {
        b.setBlockBounds((float) box[0], (float) box[1], (float) box[2], (float) box[3], (float) box[4], (float) box[5]);
    }

    /** Whether the four side faces of a block do not all show the same icon (a front, or a different back). */
    private static boolean sidesDiffer(Block b, int meta) {
        String north = iconName(b, 2, meta);
        return !north.equals(iconName(b, 3, meta)) || !north.equals(iconName(b, 4, meta)) || !north.equals(iconName(b, 5, meta));
    }

    private static JsonArray vec(double x, double y, double z) {
        JsonArray a = new JsonArray();
        a.add(Math.round(Math.max(0, Math.min(1, x)) * 1600) / 100.0);
        a.add(Math.round(Math.max(0, Math.min(1, y)) * 1600) / 100.0);
        a.add(Math.round(Math.max(0, Math.min(1, z)) * 1600) / 100.0);
        return a;
    }

    /**
     * Whether a mod class overrides {@code getIcon(ItemStack, int)} or {@code getIconIndex(ItemStack)}, which slots and drops asked for an icon of one pass:
     * the icon then depends on the stack, not just its damage.
     */
    static boolean stackIcons(Item item) {
        if (damageIcons(item) || CHANGES_ICON.get(item.getClass())) return true;
        for (Class<?> c = item.getClass(); c != null && c != Item.class; c = c.getSuperclass()) {
            if (c.getName().startsWith("legacyconnector.")) continue; // shim classes forward to the damage-based icons
            try {
                Declared.method(c, "getIcon", legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class, int.class);
                return true;
            } catch (NoSuchMethodException ignored) {
            } catch (LinkageError e) {
                return false;
            }
            try {
                Declared.method(c, "getIconIndex", legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class);
                return true;
            } catch (NoSuchMethodException ignored) {
            } catch (LinkageError e) {
                return false;
            }
            // the holder's icon (a mod bow's pulling icons): drawn per frame with the holder by LegacyItemRenderer
            try {
                Declared.method(c, "getIcon", legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class, int.class,
                        legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class, int.class);
                return true;
            } catch (NoSuchMethodException ignored) {
            } catch (LinkageError e) {
                return false;
            }
        }
        return false;
    }

    /**
     * Whether a mod class gives its item another icon while the game runs (a tool whose mode is its picture sets {@code itemIcon} as it ticks): the old
     * game read the field for every drawing. Setting it where icons are registered, or in the constructor, is the usual single icon.
     */
    private static final ClassValue<Boolean> CHANGES_ICON = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            if (type == null || type == Item.class || type == Object.class || type.getName().startsWith("legacyconnector.")) return false;
            return org.kylebeep.legacyconnector.util.OwnMethods.setsField(type, java.util.Set.of("itemIcon", "iconIndex"), Assets1710::registersNoIcons)
                    || type.getSuperclass() != null && get(type.getSuperclass());
        }
    };

    private static boolean registersNoIcons(org.kylebeep.legacyconnector.util.OwnMethods.Sig method) {
        for (int i = 0; i < method.count(); i++) if (method.takes(i, IIconRegister.class)) return false;
        return true;
    }

    /**
     * A single registered variant whose icon still changes with the damage value (Thaumcraft's research notes turn into a
     * discovery at damage 64): one static model cannot show it.
     */
    private static boolean damageIcons(Item item) {
        if (item.mcc$variants.size() != 1) return false;
        try {
            IIcon base = item.getIconFromDamage(0);
            for (int damage : new int[] {1, 2, 8, 16, 32, 64, 100}) {
                IIcon other = item.getIconFromDamage(damage);
                if (other != null && other != base) return true;
            }
        } catch (RuntimeException | LinkageError ignored) {
        }
        return false;
    }

    /** The vanilla render types RenderBlocks.renderItemIn3d lists (cube, stairs, piston, pillar, quartz...): their item is the block's own static model. */
    static boolean staticBlockShape(int renderType) {
        // the vanilla types only (41 is the last one): a mod's own type is drawn by its rendering handler
        return renderType >= 0 && renderType <= 41 && legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks.renderItemIn3d(renderType);
    }

    /** Whether the item's Forge IItemRenderer draws a 3D block in slots (INVENTORY_BLOCK); false without a renderer. */
    private static boolean inventoryBlockRenderer(Item item, int meta) {
        var renderer = legacyconnector.v1_7_10.net.minecraftforge.client.MinecraftForgeClient.mcc$renderer(item);
        if (renderer == null) return false;
        try {
            var stack = new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(item, 1, meta);
            var inventory = legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.ItemRenderType.INVENTORY;
            // a helper counts only for a type the renderer handles: a block's flat slot icon is lit from the front whatever the helpers
            // say (Advanced Lightsabers' holocrons answer true to every helper but leave the inventory to the icon: they were dim)
            return renderer.handleRenderType(stack, inventory) && renderer.shouldUseRenderHelper(inventory, stack,
                    legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.ItemRendererHelper.INVENTORY_BLOCK);
        } catch (RuntimeException | LinkageError e) {
            return true;
        }
    }

    /**
     * Makes the particle texture of an item that something else draws and that has no icon (a library's sprite sheets): the texture's id,
     * after writing it to {@code out}, or null when the source does not know the item.
     */
    @FunctionalInterface
    public interface ItemParticleSource {
        String particle(Item item, int meta, Map<String, Supplier<byte[]>> out);
    }

    private static final java.util.List<ItemParticleSource> PARTICLE_SOURCES = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** Adds a source of particle textures for items drawn without an icon (see {@link ItemParticleSource}). */
    public static void addItemParticleSource(ItemParticleSource source) {
        if (!PARTICLE_SOURCES.contains(source)) PARTICLE_SOURCES.add(source);
    }

    /**
     * The particle texture (eating, breaking) of an item drawn by an item renderer: its icon, else what a particle source makes of it,
     * else the missing texture.
     */
    private static String particleOf(Item item, int meta, IIcon icon, Map<String, Supplier<byte[]>> out) {
        String name = nameOf(icon, item);
        if (!placeholder(name)) return name;
        for (ItemParticleSource source : PARTICLE_SOURCES) {
            try {
                String made = source.particle(item, meta, out);
                if (made != null) return made;
            } catch (RuntimeException | LinkageError ignored) {
                // the next source
            }
        }
        return name;
    }

    /**
     * Items a creative tab shows as its icon with a damage value that has no variant of its own (TConstruct's part tab: damage 255). Such a stack is
     * the item's first variant carrying the damage, so that variant's static model showed another icon.
     */
    private static java.util.Set<Item> tabIconsWithoutVariant() {
        java.util.Set<Item> found = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (var tab : legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs.creativeTabArray) {
            if (tab == null || tab.mcc$vanillaTab() != null) continue;
            try {
                var stack = tab.getIconItemStack();
                if (stack != null && stack.getItem() != null && stack.getItemDamage() != 32767 && !stack.getItem().mcc$variants.containsKey(stack.getItemDamage())) {
                    found.add(stack.getItem());
                }
            } catch (RuntimeException | LinkageError ignored) {
                // the tab falls back to its first item (CreativeTabBridge.icon)
            }
        }
        return found;
    }

    static void itemModels(Item item, boolean tabIconWithoutVariant, Map<String, Supplier<byte[]>> out) {
        boolean first = true;
        for (var e : item.mcc$variants.entrySet()) {
            int meta = e.getKey();
            boolean live = first && tabIconWithoutVariant;
            first = false;
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(e.getValue());
            org.kylebeep.legacyconnector.v1_7_10.client.LateHeldDisplay.forget(id);
            JsonObject model = new JsonObject();
            IIcon icon = null;
            try {
                icon = item.getIconFromDamage(meta);
            } catch (RuntimeException | LinkageError ignored) {
            }
            // an icon method that reads the client player or world (Shadow World's compass: Minecraft.thePlayer's held item) throws
            // or answers null before any world exists: the icon the item's registerIcons set is the one 1.7.10 drew in slots
            if (icon == null && !(item instanceof ItemBlock)) {
                try {
                    if (!item.requiresMultipleRenderPasses()) icon = item.mcc$registeredItemIcon();
                } catch (RuntimeException | LinkageError ignored) {
                }
            }
            // a block item whose icon is vanilla's MISSING_ICON placeholder has no icon: the block's own fallbacks (iconName) apply
            if (icon != null && item instanceof ItemBlock && placeholder(nameOf(icon, item))) icon = null;
            // (a cube block whose item class overrides getIcon(stack, pass) is still drawn as the block: Thaumcraft's double slabs were
            // flat sprites several times the size of a block in the hand)
            // the same for pillars, quartz and stairs: a mod pillar's side icon changes with the axis bits of the damage, which made its item
            // look like one with damage-dependent icons and drew it flat (Advanced Lightsabers' activated forcestone)
            // and for pistons, whose faces turn with the damage's facing bits (a mod piston's item was one flat side texture, #669): every
            // vanilla type renderItemIn3d lists is drawn as the block
            boolean cubeItem = item instanceof ItemBlock cb && staticBlockShape(cb.mcc$block().getRenderType());
            if (legacyconnector.v1_7_10.net.minecraftforge.client.MinecraftForgeClient.mcc$hasRenderer(item) || ((live || stackIcons(item)) && !cubeItem)) {
                // Forge IItemRenderer, or icons that depend on the stack's NBT (TConstruct tools, Forestry saplings, BuildCraft
                // gates: their damage-based icons are empty): LegacyItemRenderer draws it (item/generated transforms).
                model.addProperty("parent", "minecraft:builtin/entity");
                // a block drawn by its rendering handler is a cube in hands and as a drop (Thaumcraft's double slabs were 3 times too large)
                if (item instanceof ItemBlock ib0 && isbrhIn3d(ib0.mcc$block())) {
                    model.add("display", builtinDisplay(true, false, false, false, false));
                } else {
                    // whether the renderer draws the hands is asked when one is drawn, as in 1.7.10: a mod may load a model for the answer
                    boolean renderer = legacyconnector.v1_7_10.net.minecraftforge.client.MinecraftForgeClient.mcc$hasRenderer(item);
                    var look = new BuiltinLook(item instanceof ItemBlock, item instanceof ItemBlock ib1 && heldIn3d(item, ib1.mcc$block()), full3d(item), turned(item));
                    model.add("display", look.display(renderer, renderer));
                    if (renderer) org.kylebeep.legacyconnector.v1_7_10.client.LateHeldDisplay.note(id, look, person -> draws(item, meta, person));
                }
                // flat sprites are lit from the front in slots, as item/generated is (side lighting left them dim)
                // (an item renderer that draws a 3D block in slots keeps the side lighting; the icon it falls back to is flat)
                if (!inventoryBlockRenderer(item, meta)) model.addProperty("gui_light", "front");
                JsonObject tex = new JsonObject();
                tex.addProperty("particle", particleOf(item, meta, icon, out));
                model.add("textures", tex);
            } else if (item instanceof ItemBlock ib && icon != null && ib.mcc$block().getItemIconName() != null) {
                // 1.7.10's RenderItem drew an ItemBlock in 3D only from the block atlas (getSpriteNumber 0); a block that names an item icon
                // (doors, beds) is that flat icon in slots and hands, whatever its block render type (LOTR's doors have a rendering handler)
                model.addProperty("parent", "minecraft:item/generated");
                HeldDisplay1710.icon(display(model), true, true, full3d(item), turned(item));
                HeldDisplay1710.headIcon(display(model));
                JsonObject tex = new JsonObject();
                tex.addProperty("layer0", nameOf(icon, item));
                passLayers(item, meta, tex);
                model.add("textures", tex);
            } else if (item instanceof ItemBlock ib && isbrhIn3d(ib.mcc$block())) {
                // Drawn by the block's ISimpleBlockRenderingHandler (LegacyItemRenderer): a cube, so in hands and as a drop it is as
                // big as a block, not as a flat sprite (item/generated's scales made it half as large again)
                model.addProperty("parent", "minecraft:builtin/entity");
                model.add("display", BLOCK_DISPLAY.deepCopy());
                JsonObject tex = new JsonObject();
                tex.addProperty("particle", iconName(ib.mcc$block(), 1, item.getMetadata(meta) & 15));
                model.add("textures", tex);
            } else if (item instanceof ItemBlock ib && (ib.mcc$block().getRenderType() == -1
                    || ib.mcc$block().getRenderType() < -1 && org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockCore.drawnByNobody(ib.mcc$block().getRenderType()))) {
                // 1.7.10 drew blocks without a block model as their 2D icon (renderItemIn3d is false for -1 and for any other negative
                // type without a rendering handler).
                model.addProperty("parent", "minecraft:item/generated");
                HeldDisplay1710.icon(display(model), true, true, full3d(item), turned(item));
                HeldDisplay1710.headIcon(display(model));
                JsonObject tex = new JsonObject();
                tex.addProperty("layer0", icon != null ? nameOf(icon, item) : iconName(ib.mcc$block(), 1, item.getMetadata(meta) & 15));
                passLayers(item, meta, tex);
                model.add("textures", tex);
            } else if (item instanceof ItemBlock ib && ib.mcc$block().getRenderType() == 22) {
                // builtin/entity + chest display transforms; the BEWLR registered in Client1710 draws the legacy model.
                model.addProperty("parent", "minecraft:item/chest");
                JsonObject tex = new JsonObject();
                tex.addProperty("particle", iconName(ib.mcc$block(), 1, item.getMetadata(meta) & 15));
                model.add("textures", tex);
            } else if (item instanceof ItemBlock ib && icon != null && ib.mcc$block().getItemIconName() == null && !inventory3d(ib.mcc$block())) {
                // 1.7.10 drew an ItemBlock as a block only for the render types RenderBlocks.renderItemIn3d lists (and block
                // renderers that ask for it); the others (panes, bars, torches, plants, rails) were their flat icon.
                model.addProperty("parent", "minecraft:item/generated");
                HeldDisplay1710.icon(display(model), true, true, full3d(item), turned(item));
                HeldDisplay1710.headIcon(display(model));
                JsonObject tex = new JsonObject();
                tex.addProperty("layer0", nameOf(icon, item));
                passLayers(item, meta, tex);
                model.add("textures", tex);
            } else if (item instanceof ItemBlock ib && (icon == null || ib.mcc$block().getItemIconName() == null)) {
                Block block = ib.mcc$block();
                ResourceLocation bid = BuiltInRegistries.BLOCK.getKey(block.mcc$modern);
                int blockMeta = legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks.mcc$itemMeta(block.getRenderType(), item.getMetadata(meta) & 15);
                JsonObject own = itemShape(block, blockMeta);
                if (own == null) own = stairsItem(block, blockMeta);
                if (own != null) model = own;
                else model.addProperty("parent", blockModel(bid.getNamespace() + ":block/" + bid.getPath() + "_m" + blockMeta));
                if (own != null || slotTurned(block.getRenderType()) || sidesDiffer(block, blockMeta)) model.add("display", slotDisplay());
                heldBlock(model, block);
            } else {
                model.addProperty("parent", item.isFull3D() ? "minecraft:item/handheld" : "minecraft:item/generated");
                HeldDisplay1710.icon(display(model), true, true, full3d(item), turned(item));
                JsonObject tex = new JsonObject();
                tex.addProperty("layer0", nameOf(icon, item));
                passLayers(item, meta, tex);
                model.add("textures", tex);
            }
            put(out, "assets/" + id.getNamespace() + "/models/item/" + id.getPath() + ".json", model);
            if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) org.kylebeep.legacyconnector.v1_7_10.client.SharedItemModels.note(id, model.toString());
        }
    }

    /**
     * One layer per render pass of an item drawn as a flat icon (item/generated tints layer N with tint index N, the legacy pass). A block
     * item without a block shape was drawn this way too (Thaumcraft's mirrors: frame and pane are two passes of the ItemBlock, #144).
     */
    private static void passLayers(Item item, int meta, JsonObject tex) {
        try {
            if (!item.requiresMultipleRenderPasses()) return;
        } catch (RuntimeException | LinkageError e) {
            return;
        }
        int passes = 2;
        try {
            passes = Math.max(1, Math.min(8, item.getRenderPasses(meta)));
        } catch (RuntimeException ignored) {
        }
        for (int pass = 0; pass < passes; pass++) {
            try {
                IIcon layer = item.getIconFromDamageForRenderPass(meta, pass);
                if (sheetCorner(layer)) tex.addProperty("layer" + pass, EMPTY_LAYER);
                else if (layer != null && !placeholder(nameOf(layer, item))) tex.addProperty("layer" + pass, nameOf(layer, item));
            } catch (RuntimeException | LinkageError ignored) {
            }
        }
        dropEmptyLayers(tex, passes);
    }

    /** A texture without a visible pixel, for a pass that draws nothing in front of passes that do. */
    static final String EMPTY_LAYER = "legacyconnector:item/empty";

    /**
     * An icon class of a mod that names no texture but the last pixel of the sheet, which no sprite covers: what mods return for a render pass
     * that shows nothing (GregTech's invisible icon). Its name belongs to no file.
     */
    static boolean sheetCorner(IIcon icon) {
        if (icon == null || icon instanceof legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureAtlasSprite) return false;
        return icon.getIconWidth() <= 1 && icon.getIconHeight() <= 1 && icon.getMinU() >= 0.99F && icon.getMinV() >= 0.99F;
    }

    /** Empty layers after the last visible one are left out; item models read layers until the first missing number, so one between others stays. */
    static void dropEmptyLayers(JsonObject tex, int passes) {
        for (int pass = passes - 1; pass > 0; pass--) {
            String key = "layer" + pass;
            if (!tex.has(key)) continue;
            if (!EMPTY_LAYER.equals(tex.get(key).getAsString())) return;
            tex.remove(key);
        }
    }

    /** minecraft:block/block's display transforms for blocks the legacy renderer draws as 0..1 cubes (the slot is posed by the renderer). */
    private static final JsonObject BLOCK_DISPLAY = com.google.gson.JsonParser.parseString("""
            {"ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.25, 0.25, 0.25]},
             "fixed": {"rotation": [0, 180, 0], "scale": [0.5, 0.5, 0.5]},
             "gui": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]}}
            """).getAsJsonObject();

    static {
        HeldDisplay1710.block(BLOCK_DISPLAY, false); // the block's renderer turns it itself
    }

    /** The model's own display transforms, made when it has none yet; the contexts they leave out are its parent's. */
    private static JsonObject display(JsonObject model) {
        if (!model.has("display")) model.add("display", new JsonObject());
        return model.getAsJsonObject("display");
    }

    /**
     * The display transforms of a builtin/entity item model: a cube for a block drawn by its rendering handler; item/handheld's for a tool
     * (isFull3D) without an item renderer, whose icon LegacyItemRenderer draws as a flat sprite (1.7.10's RenderPlayer held such items like a
     * tool, upright: Redstone Arsenal's flux tools, whose icon follows the stack's charge, were held flat like a stick); item/generated's otherwise.
     * An item renderer poses held items itself (ThirdPersonPose/FirstPersonPose).
     */
    static JsonObject builtinDisplay(boolean isbrhCube, boolean drawsFirst, boolean drawsThird, boolean full3d, boolean turned) {
        if (isbrhCube) return BLOCK_DISPLAY.deepCopy();
        JsonObject display = (full3d && !drawsThird ? HANDHELD_DISPLAY : GENERATED_DISPLAY).deepCopy();
        HeldDisplay1710.icon(display, !drawsFirst, !drawsThird, full3d, turned);
        return display;
    }

    /**
     * The display of a builtin/entity item model that is no cube of a rendering handler. {@code blockItem}: an ItemBlock; {@code heldBlock}: one
     * whose block is held in 3D where the renderer declines the hand (LegacyItemRenderer draws the block itself, turned by renderBlockAsItem).
     */
    record BuiltinLook(boolean blockItem, boolean heldBlock, boolean full3d, boolean turned)
            implements org.kylebeep.legacyconnector.v1_7_10.client.LateHeldDisplay.Look {
        @Override
        public JsonObject display(boolean drawsFirst, boolean drawsThird) {
            JsonObject display = builtinDisplay(false, drawsFirst, drawsThird, full3d, turned);
            if (heldBlock) HeldDisplay1710.block(display, !drawsFirst, !drawsThird, false);
            else if (blockItem) HeldDisplay1710.headIcon(display);
            return display;
        }
    }

    /**
     * Whether the item's IItemRenderer draws the item in the first or the third person. A renderer for the slot only (Caveworld's tools add
     * their base tool and level to the icon) leaves the held item to the plain icon, which 1.7.10 posed like any other: such an item must get
     * the icon's transforms, not the ones an item posing itself starts from.
     */
    private static boolean draws(Item item, int meta, boolean first) {
        if (!legacyconnector.v1_7_10.net.minecraftforge.client.MinecraftForgeClient.mcc$hasRenderer(item)) return false;
        try {
            var stack = new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(item, 1, meta);
            return legacyconnector.v1_7_10.net.minecraftforge.client.MinecraftForgeClient.getItemRenderer(stack, first
                    ? legacyconnector.v1_7_10.net.minecraftforge.client.MinecraftForgeClient.mcc$form(stack,
                            legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.ItemRenderType.EQUIPPED_FIRST_PERSON)
                    : legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.ItemRenderType.EQUIPPED) != null;
        } catch (RuntimeException | LinkageError e) {
            return true;
        }
    }

    private static boolean turned(Item item) {
        try {
            return item.shouldRotateAroundWhenRendering();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    private static boolean full3d(Item item) {
        try {
            return item.isFull3D();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** item/handheld's display transforms over item/generated's. */
    private static final JsonObject HANDHELD_DISPLAY = com.google.gson.JsonParser.parseString("""
            {"ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
             "head": {"rotation": [0, 180, 0], "translation": [0, 13, 7], "scale": [1, 1, 1]},
             "thirdperson_righthand": {"rotation": [0, -90, 55], "translation": [0, 4.0, 0.5], "scale": [0.85, 0.85, 0.85]},
             "thirdperson_lefthand": {"rotation": [0, 90, -55], "translation": [0, 4.0, 0.5], "scale": [0.85, 0.85, 0.85]},
             "firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1.13, 3.2, 1.13], "scale": [0.68, 0.68, 0.68]},
             "firstperson_lefthand": {"rotation": [0, 90, -25], "translation": [1.13, 3.2, 1.13], "scale": [0.68, 0.68, 0.68]},
             "fixed": {"rotation": [0, 180, 0], "scale": [1, 1, 1]},
             "gui": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]}}
            """).getAsJsonObject();

    /** item/generated's display transforms (builtin/entity models have none of their own). */
    private static final JsonObject GENERATED_DISPLAY = com.google.gson.JsonParser.parseString("""
            {"ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
             "head": {"rotation": [0, 180, 0], "translation": [0, 13, 7], "scale": [1, 1, 1]},
             "thirdperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 3, 1], "scale": [0.55, 0.55, 0.55]},
             "firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1.13, 3.2, 1.13], "scale": [0.68, 0.68, 0.68]},
             "fixed": {"rotation": [0, 180, 0], "scale": [1, 1, 1]},
             "gui": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]}}
            """).getAsJsonObject();

    /** Textures referenced by generated models, by the model's namespace (checked by the client self test). */
    public static final Map<String, java.util.Set<String>> TEXTURE_REFS = new java.util.concurrent.ConcurrentHashMap<>();

    private static void put(Map<String, Supplier<byte[]>> out, String path, JsonObject json) {
        if (json.has("textures") && path.startsWith("assets/")) {
            String ns = path.substring("assets/".length(), path.indexOf('/', "assets/".length()));
            for (var t : json.getAsJsonObject("textures").entrySet()) {
                String ref = t.getValue().getAsString();
                if (!ref.startsWith("#")) TEXTURE_REFS.computeIfAbsent(ns, k -> java.util.concurrent.ConcurrentHashMap.newKeySet()).add(ref);
                String empty = org.kylebeep.legacyconnector.core.pack.EmptyTiles.missing(ref, org.kylebeep.legacyconnector.core.pack.ModAssetIndex.paths("legacy147"));
                if (empty != null) out.putIfAbsent(empty, org.kylebeep.legacyconnector.core.pack.EmptyTiles::picture);
            }
        }
        byte[] bytes = json.toString().getBytes(StandardCharsets.UTF_8);
        out.put(path, () -> bytes);
    }

    /**
     * Recorded icon; its "name" is already the modern sprite id. On the client its UVs are the sprite's position in
     * the block atlas (legacy code draws atlas-textured quads with them); elsewhere they cover the whole texture.
     */
    record Icon(String getIconName) implements IIcon {
        private float[] uv() {
            return net.neoforged.fml.loading.FMLEnvironment.dist.isClient() ? org.kylebeep.legacyconnector.v1_7_10.client.AtlasUV.of(getIconName) : null;
        }

        @Override
        public int getIconWidth() {
            float[] uv = uv();
            return uv == null ? 16 : (int) uv[4];
        }

        @Override
        public int getIconHeight() {
            float[] uv = uv();
            return uv == null ? 16 : (int) uv[5];
        }

        @Override
        public float getMinU() {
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
    }

    @Override
    public String toString() {
        return "1.7.10 models";
    }
}
