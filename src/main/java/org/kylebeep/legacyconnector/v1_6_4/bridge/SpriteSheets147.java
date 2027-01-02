package org.kylebeep.legacyconnector.v1_6_4.bridge;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import org.kylebeep.legacyconnector.v1_7_10.Assets1710;

/**
 * Minecraft 1.4.7's textures are indices into 16x16 sprite sheets ({@code /terrain.png}, {@code /gui/items.png}, a mod's own sheet named by
 * {@code setTextureFile} / {@code ITextureProvider.getTextureFile()}); the game since 1.5 has icons. This maps (sheet, index) onto the sprite of the
 * generated resource pack:
 * <ul>
 *     <li>the vanilla sheets through the 256-entry tables {@code legacyconnector/v1_6_4/sheet-terrain.tsv} and {@code sheet-items.tsv} (index, tab,
 *     1.7.10 texture name), made from the 1.4.7 sheets by tools/gen_sheets_147.py;</li>
 *     <li>a mod's sheet through the tiles the loader cut from it ({@code assets/legacy147/textures/blocks/<sheet slug>/<index>.png}, see
 *     {@code SheetCutter} in the loader), sprite {@code legacy147:blocks/<slug>/<index>};</li>
 *     <li>ModLoader's {@code addOverride(sheet, file)} / {@code getUniqueSpriteIndex(sheet)}: virtual indices from 256 up, mapped to the single file
 *     the loader copied to {@code legacy147/override/<slug>}.</li>
 * </ul>
 * The whole sheet image stays in the jar for tessellator renderers that bind it themselves.
 */
public final class SpriteSheets147 {
    public static final String TERRAIN = "/terrain.png";
    public static final String ITEMS = "/gui/items.png";

    private static final Map<String, IIcon> ICONS = new ConcurrentHashMap<>();
    /** {@code sheet#index} of a ModLoader override (virtual index) to its sprite id. */
    private static final Map<String, String> OVERRIDES = new ConcurrentHashMap<>();
    private static final Map<String, Integer> NEXT_VIRTUAL = new ConcurrentHashMap<>();
    private static volatile String[] terrain;
    private static volatile String[] items;

    private SpriteSheets147() {}

    /** The sprite of the tile {@code index} of the sheet the block or item names, as the bridge methods and the shim's default {@code getIcon} ask. */
    public static IIcon mcc$icon(Object owner, int index) {
        String sheet;
        boolean block = !(owner instanceof Item);
        // an ItemBlock's getIconFromDamage answers a tile of its BLOCK's sheet (ExtrabiomesXL's MultiItemBlock: block.getBlockTextureFromSideAndMetadata(0, damage)),
        // not of /gui/items.png: saplings and plants drew helmets and ingots in the inventory (#357)
        if (owner instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemBlock ib && ib.mcc$block() != null) {
            return icon(ib.mcc$block().getTextureFile(), index, true);
        }
        if (owner instanceof Block b) sheet = b.getTextureFile();
        else if (owner instanceof Item i) sheet = i.getTextureFile();
        else sheet = TERRAIN;
        return icon(sheet, index, block);
    }

    public static IIcon icon(String sheet, int index, boolean block) {
        String key = normalize(sheet) + "#" + index + (block ? "b" : "i");
        IIcon icon = ICONS.get(key);
        if (icon == null) {
            SheetWrites147.seen(sheet);
            String id = spriteId(sheet, index, block);
            icon = block && index >= 0 && index < 256 && normalize(sheet).equals(TERRAIN) ? new TerrainTile(id, index) : TextureAtlasSprite.makeAtlasSprite(id);
            if (!MODERN_TILES.contains(normalize(sheet) + "#" + index)) REVERSE.putIfAbsent(id, index > 255 ? drawnTile(sheet, index) : index);
            ICONS.put(key, icon);
        }
        return icon;
    }

    /**
     * A tile a block named by its {@code /terrain.png} index. It keeps the index: 1.4.7 sampled it in whatever image was bound when the face was drawn,
     * and the vanilla texture it stands for does not give the index back (several tiles share one texture, unnamed ones share the missing texture).
     */
    public static final class TerrainTile extends TextureAtlasSprite {
        public final int index;

        TerrainTile(String id, int index) {
            super(id);
            this.index = index;
        }
    }

    /**
     * The tile a renderer names by number ({@code renderBlocks.overrideBlockTexture = 35}). 1.4.7 and older only kept the number and sampled it in the image that was
     * bound when a face was drawn, the sheet of the block being drawn, so {@code RenderBlocks} looks the sheet up per face; the vanilla tile is the last resort.
     */
    public static final class OverrideTile extends TextureAtlasSprite {
        public final int index;

        public OverrideTile(int index) {
            super(spriteId(TERRAIN, index, true));
            this.index = index;
        }
    }

    /**
     * The tile that is drawn for an index: 1.4.7 and older took {@code index & 15} and {@code index & 240}, so an index past the sheet starts over at its first tile (a
     * block that counts tiles by metadata does that for values it never uses). The indices ModLoader handed out here lie past 255 and stay (see {@link #uniqueIndex}).
     */
    public static int drawnTile(String sheet, int index) {
        if (index >= 0 && index < 256) return index;
        String norm = normalize(sheet);
        if (index > 255 && (index < NEXT_VIRTUAL.getOrDefault(norm, 256) || OVERRIDES.containsKey(norm + "#" + index))) return index;
        return index & 255;
    }

    /** Sprite id to sheet index of every tile handed out by {@link #icon}: mods that kept 1.4.7's index API ask for the index behind an icon. */
    private static final Map<String, Integer> REVERSE = new ConcurrentHashMap<>();

    /**
     * The sheet index behind an icon (1.4.7 {@code getIconFromDamage}/{@code getBlockTextureFromSide} returned it): the tile a cut-sheet icon came from, the vanilla
     * tile of a vanilla icon, a virtual one for a texture the vanilla sheet never had (see {@link #modernTile}), 0 without an icon.
     */
    public static int indexOf(IIcon icon, boolean block) {
        return indexOf(icon, block ? TERRAIN : ITEMS);
    }

    /** {@link #indexOf(IIcon, boolean)} for a caller that will draw the tile from {@code sheet}, the texture file its block or item names. */
    public static int indexOf(IIcon icon, String sheet) {
        if (icon == null) return 0;
        boolean block = normalize(sheet).equals(TERRAIN);
        String name = icon.getIconName(), sprite = icon.mcc$modernName(block);
        Integer i = sprite == null ? null : REVERSE.get(sprite);
        if (i != null) return i;
        int vanilla = block ? terrainIndexOf(name) : itemsIndexOf(name);
        if (vanilla < 0 && sprite != null) vanilla = modernIndexOf(sprite, block);
        return vanilla >= 0 ? vanilla : modernTile(sheet, sprite);
    }

    /** {@code sheet#index} of the virtual tiles of {@link #modernTile}: a sprite may have one on several sheets, so {@link #REVERSE} does not hold them. */
    private static final java.util.Set<String> MODERN_TILES = ConcurrentHashMap.newKeySet();
    private static final Map<String, Integer> MODERN_TILE_INDEX = new ConcurrentHashMap<>();

    /**
     * A tile of the sheet for a sprite the sheet has none for (a netherite tool, a trident, another version's mod item): a virtual index as ModLoader's
     * {@code addOverride} gives, below the sheet's sixteen rows, so a mod that draws the index as a position in the sheet gets the sprite. It drew tile 0, the
     * leather helmet (#310). 0 for a name that is no sprite.
     */
    private static int modernTile(String sheet, String sprite) {
        if (sprite == null || sprite.indexOf(':') < 0 || sprite.contains("missing") || net.minecraft.resources.ResourceLocation.tryParse(sprite) == null) return 0;
        String norm = normalize(sheet);
        return MODERN_TILE_INDEX.computeIfAbsent(norm + "#" + sprite, k -> {
            int index = uniqueIndex(norm);
            MODERN_TILES.add(norm + "#" + index);
            OVERRIDES.put(norm + "#" + index, sprite);
            return index;
        });
    }

    private static final Map<Boolean, Map<String, Integer>> MODERN_INDEX = new ConcurrentHashMap<>();

    /**
     * The vanilla tile that shows the same modern texture as the icon, -1 for none: a vanilla item's icon is named as 1.21.1 names it
     * ("water_bucket"), the sheet tables as 1.7.10 did ("bucket_water").
     */
    private static int modernIndexOf(String name, boolean block) {
        Map<String, Integer> map = MODERN_INDEX.computeIfAbsent(block, b -> {
            Map<String, Integer> m = new HashMap<>();
            for (int i = 0; i < 256; i++) {
                String n = vanillaName(b, i);
                if (n != null) m.putIfAbsent(Assets1710.texture("minecraft:" + n, b), i);
            }
            return m;
        });
        // an icon of a vanilla item is named by its sprite already ("minecraft:item/water_bucket"): that is the key, not a name to resolve again
        String key = name.startsWith("minecraft:item/") || name.startsWith("minecraft:block/") ? name
                : Assets1710.texture(name.indexOf(':') < 0 ? "minecraft:" + name : name, block);
        Integer i = map.get(key);
        return i == null ? -1 : i;
    }

    private static volatile Map<String, Integer> itemsIndex;

    /** The {@code /gui/items.png} tile of a vanilla item texture by its name ("iron_ingot"), -1 when the sheet has no such tile. */
    public static int itemsIndexOf(String legacyName) {
        if (legacyName == null) return -1;
        Map<String, Integer> map = itemsIndex;
        if (map == null) {
            map = new HashMap<>();
            for (int i = 0; i < 256; i++) {
                String n = vanillaName(false, i);
                if (n != null) map.putIfAbsent(n, i);
            }
            itemsIndex = map;
        }
        String n = legacyName.startsWith("minecraft:") ? legacyName.substring(10) : legacyName;
        if (n.startsWith("items/")) n = n.substring(6);
        Integer i = map.get(n);
        return i == null ? -1 : i;
    }

    /** The modern sprite id of a tile (not registered; the pack generator and the atlas know it from the resource pack). */
    public static String spriteId(String sheet, int index, boolean block) {
        String norm = normalize(sheet);
        if (index > 255) index = drawnTile(norm, index);
        String override = OVERRIDES.get(norm + "#" + index);
        if (override != null) return override;
        if (norm.equals(TERRAIN) || norm.equals(ITEMS)) {
            String name = vanillaName(norm.equals(TERRAIN), index);
            // a tile the game's sheet has no name for is one a jar drew into its copy of the sheet (the loader's OldGameTextures), else there is none
            if (name != null) return Assets1710.texture("minecraft:" + name, norm.equals(TERRAIN));
        }
        return Assets1710.texture("legacy147:" + slug(norm) + "/" + index, true);
    }

    private static final Map<String, Boolean> CUT = new ConcurrentHashMap<>();

    /** Whether the sheet is one the pack has tiles for (a mod's cut sheet, or a vanilla sheet of the tables). */
    public static boolean isCutSheet(String sheet) {
        String norm = normalize(sheet);
        if (norm.equals(TERRAIN) || norm.equals(ITEMS)) return true;
        return CUT.computeIfAbsent(norm, n -> {
            try {
                var rm = net.minecraft.client.Minecraft.getInstance().getResourceManager();
                return !rm.listResources("textures/blocks/" + slug(n), rl -> rl.getNamespace().equals("legacy147")).isEmpty();
            } catch (RuntimeException | LinkageError e) {
                return false;
            }
        });
    }

    // ---- ModLoader

    /** {@code ModLoader.getUniqueSpriteIndex(sheet)}: a free index of the sheet (virtual: above the 256 the file has), which {@code addOverride} then fills. */
    public static synchronized int uniqueIndex(String sheet) {
        String norm = normalize(sheet);
        int next = NEXT_VIRTUAL.getOrDefault(norm, 256);
        NEXT_VIRTUAL.put(norm, next + 1);
        virtualEnd = Math.max(virtualEnd, next + 1);
        return next;
    }

    /** One past the highest virtual index of any sheet. */
    private static volatile int virtualEnd = 256;

    /** {@code index & 240}, the row of a tile in a mod's face renderer (the loader's SheetIndices147): a virtual index keeps the row it has below the sheet. */
    public static int rowBits(int index) {
        return index > 255 && index < virtualEnd ? index & ~15 : index & 240;
    }

    /** The place of a tile in a mod's own array of the sheet's 256 tiles: a virtual index has none and answers the first, as it had for a mod before. */
    public static int arrayIndex(int index) {
        return index > 255 && index < virtualEnd ? 0 : index;
    }

    private static final Map<String, Integer> OVERRIDE_INDEX = new ConcurrentHashMap<>();

    /**
     * {@code ModLoader.addOverride(sheet, file)}: a tile of the sheet, drawn from the (16x16) image {@code file} of the mod. The same file keeps the tile it
     * has: a mod may ask in its block's texture method, for every face that is drawn (ModLoader ran out of tiles then).
     */
    public static int override(String sheet, String file) {
        return OVERRIDE_INDEX.computeIfAbsent(normalize(sheet) + "#" + normalize(file), k -> {
            int index = uniqueIndex(sheet);
            override(sheet, file, index);
            return index;
        });
    }

    public static void override(String sheet, String file, int index) {
        String norm = normalize(sheet);
        OVERRIDES.put(norm + "#" + index, Assets1710.texture("legacy147:override/" + slug(normalize(file)), true));
        ICONS.keySet().removeIf(k -> k.startsWith(norm + "#" + index));
    }

    /**
     * The tile of the sheet at a UV position. Rows below the sixteenth are the virtual tiles of {@code addOverride}: a mod that computes
     * {@code index / 16 * 16 / 256} for the index it was given lands there; any other position outside the image is taken to its edge.
     */
    public static int tileAt(String sheet, double u, double v) {
        int col = Math.min(Math.max((int) Math.floor(u * 16), 0), 15), row = Math.max((int) Math.floor(v * 16), 0);
        if (row > 15 && !OVERRIDES.containsKey(normalize(sheet) + "#" + (row * 16 + col))) row = 15;
        return row * 16 + col;
    }

    // ---- names

    /** A sheet path in one form: leading slash, lower case. */
    public static String normalize(String path) {
        if (path == null) return TERRAIN;
        String p = path.replace('\\', '/').toLowerCase(Locale.ROOT);
        return p.startsWith("/") ? p : "/" + p;
    }

    /** The folder name of a sheet's tiles; the same function as the loader's {@code SheetCutter.slug}. */
    public static String slug(String normalizedPath) {
        String p = normalizedPath.startsWith("/") ? normalizedPath.substring(1) : normalizedPath;
        StringBuilder sb = new StringBuilder(p.length());
        for (char c : p.toCharArray()) sb.append((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') ? c : '_');
        return sb.toString();
    }

    private static String vanillaName(boolean isTerrain, int index) {
        String[] table = isTerrain ? terrain : items;
        if (table == null) {
            table = load(isTerrain ? "sheet-terrain.tsv" : "sheet-items.tsv");
            if (isTerrain) terrain = table;
            else items = table;
        }
        return index >= 0 && index < table.length ? table[index] : null;
    }

    /**
     * {@code /terrain.png} or {@code /gui/items.png} as an image of 16 by 16 tiles, drawn from the game's single textures (1.5 cut the sheets up): for mods
     * that read the sheet from the class path. {@code read} gives a texture by its 1.7.10 place ({@code textures/blocks/dirt.png}) or null; a tile
     * without one stays clear, an animated one shows its first frame. Null when no texture was found.
     */
    public static byte[] vanillaSheet(boolean isTerrain, java.util.function.Function<String, byte[]> read) {
        var sheet = new java.awt.image.BufferedImage(256, 256, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        boolean any = false;
        for (int i = 0; i < 256; i++) {
            String name = vanillaName(isTerrain, i);
            byte[] png = name == null ? null : read.apply("textures/" + (isTerrain ? "blocks/" : "items/") + name + ".png");
            if (png == null) continue;
            try {
                var tile = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(png));
                if (tile == null) continue;
                int size = Math.min(tile.getWidth(), tile.getHeight());
                for (int y = 0; y < 16; y++) {
                    for (int x = 0; x < 16; x++) sheet.setRGB(i % 16 * 16 + x, i / 16 * 16 + y, tile.getRGB(x * size / 16, y * size / 16));
                }
                any = true;
            } catch (IOException | RuntimeException e) {
                // the tile stays clear
            }
        }
        if (!any) return null;
        try {
            var out = new java.io.ByteArrayOutputStream();
            javax.imageio.ImageIO.write(sheet, "png", out);
            return out.toByteArray();
        } catch (IOException e) {
            return null;
        }
    }

    private static volatile Map<String, Integer> terrainIndex;

    /** The {@code /terrain.png} tile of a vanilla block texture by its 1.7.10 name ("cobblestone"), -1 when the sheet has no such tile. */
    public static int terrainIndexOf(String legacyName, String textureName) {
        int index = terrainIndexOf(legacyName);
        // the sheet names tiles as textures were named, which for some blocks is not the block's name (mossy_cobblestone, cobblestone_mossy)
        return index >= 0 ? index : terrainIndexOf(textureName);
    }

    public static int terrainIndexOf(String legacyName) {
        if (legacyName == null) return -1;
        Map<String, Integer> map = terrainIndex;
        if (map == null) {
            map = new HashMap<>();
            for (int i = 0; i < 256; i++) {
                String n = vanillaName(true, i);
                if (n != null) map.putIfAbsent(n, i);
            }
            terrainIndex = map;
        }
        String n = legacyName.startsWith("minecraft:") ? legacyName.substring(10) : legacyName;
        if (n.startsWith("blocks/")) n = n.substring(7);
        Integer i = map.get(n);
        return i == null ? -1 : i;
    }

    private static String[] load(String file) {
        String[] out = new String[256];
        try (InputStream in = SpriteSheets147.class.getClassLoader().getResourceAsStream("legacyconnector/v1_6_4/" + file)) {
            if (in != null) {
                BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                    if (line.isBlank() || line.startsWith("#")) continue;
                    String[] p = line.strip().split("\t");
                    if (p.length >= 2) {
                        int i = Integer.parseInt(p[0]);
                        if (i >= 0 && i < 256) out[i] = p[1];
                    }
                }
            }
        } catch (IOException | NumberFormatException e) {
            throw new IllegalStateException("Corrupt sheet table " + file, e);
        }
        return out;
    }
}
