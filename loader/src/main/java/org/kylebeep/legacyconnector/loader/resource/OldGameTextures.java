package org.kylebeep.legacyconnector.loader.resource;

import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import javax.imageio.ImageIO;

/**
 * Up to Minecraft 1.5.2 a mod could replace the game's own textures: the files it put into {@code minecraft.jar} ({@code /mob/pig.png}, a tile of
 * {@code /terrain.png}) were the game's from then on. Such files of a mod jar become textures of the matching modern paths in the translated jar, which sit
 * above the game's own and below the resource packs the player selects. Where the layout changed, the picture is converted (the zombie's 64x32 sheet, the
 * zombie pigman's onto the zombified piglin, the two sprite sheets tile by tile).
 * <p>
 * A file with the pixels of the original game's is no replacement (a jar that carries it along would turn the mob back to its old look). The table
 * {@code old-game-textures.tsv} holds the hashes of the originals of b1.7.3 to 1.5.2 ({@code tools/GenOldGameTextures.java}), none of the textures.
 * Switch: {@code assets.oldTextureReplacements} in {@code config/legacyconnector.properties} (default true).
 */
public final class OldGameTextures {
    public static final String CONFIG_KEY = "assets.oldTextureReplacements";
    private static final String OUT = "assets/minecraft/textures/";
    private static volatile boolean enabled = true;

    private OldGameTextures() {}

    public static void configure(Properties config) {
        enabled = !"false".equalsIgnoreCase(config.getProperty(CONFIG_KEY, "true").trim());
    }

    public static boolean enabled() {
        return enabled;
    }

    /** Textures of 1.7.10 that the modern game has no file for (the fast graphics leaves, the bed and head items). */
    private static final java.util.regex.Pattern GONE = java.util.regex.Pattern.compile("block/leaves_.*_opaque|item/bed|item/skull_.*");

    /** A jar's path -> the modern textures (below textures/, without .png) that are the same picture in the game now. */
    static final Map<String, List<String>> FILES = files();

    private static Map<String, List<String>> files() {
        Map<String, List<String>> m = new HashMap<>();
        for (String[] f : new String[][] {
                {"zombie", "entity/zombie/zombie"}, {"creeper", "entity/creeper/creeper"}, {"skeleton", "entity/skeleton/skeleton"},
                {"skeleton_wither", "entity/skeleton/wither_skeleton"}, {"spider", "entity/spider/spider"}, {"cavespider", "entity/spider/cave_spider"},
                {"spider_eyes", "entity/spider_eyes"}, {"enderman", "entity/enderman/enderman"}, {"enderman_eyes", "entity/enderman/enderman_eyes"},
                {"pig", "entity/pig/pig"}, {"saddle", "entity/pig/pig_saddle"}, {"cow", "entity/cow/cow"}, {"redcow", "entity/cow/red_mooshroom"},
                {"chicken", "entity/chicken"}, {"sheep", "entity/sheep/sheep"}, {"sheep_fur", "entity/sheep/sheep_fur"}, {"ozelot", "entity/cat/ocelot"},
                {"cat_black", "entity/cat/black"}, {"cat_red", "entity/cat/red"}, {"cat_siamese", "entity/cat/siamese"}, {"squid", "entity/squid/squid"},
                {"slime", "entity/slime/slime"}, {"lava", "entity/slime/magmacube"}, {"ghast", "entity/ghast/ghast"}, {"ghast_fire", "entity/ghast/ghast_shooting"},
                {"fire", "entity/blaze"}, {"blaze", "entity/blaze"}, {"silverfish", "entity/silverfish"}, {"snowman", "entity/snow_golem"},
                {"villager_golem", "entity/iron_golem/iron_golem"}, {"villager", "entity/villager/villager"}, {"villager/villager", "entity/villager/villager"},
                {"witch", "entity/witch"}, {"wither", "entity/wither/wither"}, {"enderdragon/dragon", "entity/enderdragon/dragon"},
                {"enderdragon/ender", "entity/enderdragon/dragon_exploding"}, {"enderdragon/ender_eyes", "entity/enderdragon/dragon_eyes"},
                {"enderdragon/crystal", "entity/end_crystal/end_crystal"}, {"enderdragon/beam", "entity/end_crystal/end_crystal_beam"}}) {
            m.put("mob/" + f[0] + ".png", List.of(f[1]));
        }
        // the old game had one wolf; the modern one has a coat per biome
        for (String mood : new String[] {"", "_tame", "_angry"}) {
            List<String> coats = new ArrayList<>();
            for (String coat : new String[] {"wolf", "wolf_ashen", "wolf_black", "wolf_chestnut", "wolf_rusty", "wolf_snowy", "wolf_spotted", "wolf_striped", "wolf_woods"}) {
                coats.add("entity/wolf/" + coat + mood);
            }
            m.put("mob/wolf" + mood + ".png", coats);
        }
        m.put("mob/pigzombie.png", List.of("entity/piglin/zombified_piglin"));
        for (String[] a : new String[][] {{"cloth", "leather"}, {"chain", "chainmail"}, {"iron", "iron"}, {"diamond", "diamond"}, {"gold", "gold"}}) {
            for (int layer = 1; layer <= 2; layer++) {
                m.put("armor/" + a[0] + "_" + layer + ".png", List.of("models/armor/" + a[1] + "_layer_" + layer));
                if (a[0].equals("cloth")) m.put("armor/cloth_" + layer + "_b.png", List.of("models/armor/leather_layer_" + layer + "_overlay"));
            }
        }
        m.put("armor/power.png", List.of("entity/creeper/creeper_armor"));
        m.put("terrain/sun.png", List.of("environment/sun"));
        for (String n : new String[] {"clouds", "rain", "snow"}) m.put("environment/" + n + ".png", List.of("environment/" + n));
        return m;
    }

    /** The generated table. */
    static final class Originals {
        final Map<String, Set<String>> files = new HashMap<>();
        final Map<String, Set<String>> tiles = new HashMap<>(); // sheet + index
        final Map<String, String> tileNames = new HashMap<>(); // sheet + index -> the 1.7.10 path
        final Map<String, String> names15 = new HashMap<>(); // 1.5 path -> 1.7.10 path

        static final Originals INSTANCE = load();

        private static Originals load() {
            Originals o = new Originals();
            try (InputStream in = OldGameTextures.class.getResourceAsStream("/legacyconnector/resource/old-game-textures.tsv");
                    BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                for (String line; (line = r.readLine()) != null; ) {
                    String[] f = line.split("\t");
                    switch (f[0]) {
                        case "F" -> o.files.put(f[1], Set.of(f[2].split(",")));
                        case "T" -> {
                            o.tiles.put(f[1] + " " + f[2], Set.of(f[3].split(",")));
                            if (!f[4].equals("-")) o.tileNames.put(f[1] + " " + f[2], f[4]);
                        }
                        case "N" -> o.names15.put(f[1], f[2]);
                        default -> { }
                    }
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            return o;
        }
    }

    /**
     * The modern textures this jar's files replace (path in the translated jar -> PNG); {@code source} names each file that did, for the report. Never throws
     * for a bad picture.
     */
    public static Map<String, byte[]> replacements(Map<String, byte[]> jar, List<String> source) {
        Map<String, byte[]> out = new java.util.TreeMap<>();
        for (var e : new java.util.TreeMap<>(jar).entrySet()) {
            String path = e.getKey();
            if (!path.endsWith(".png")) continue;
            boolean sheet = path.equals("terrain.png") || path.equals("gui/items.png");
            boolean own15 = path.startsWith("textures/blocks/") || path.startsWith("textures/items/");
            if (!sheet && !own15 && !FILES.containsKey(path)) continue;
            try {
                BufferedImage img = ImageIO.read(new ByteArrayInputStream(e.getValue()));
                if (img == null) continue;
                if (sheet) {
                    int tiles = sheet(path, img, out);
                    if (tiles > 0) source.add(path + " (" + tiles + " tiles)");
                } else if (own15) {
                    String old = Originals.INSTANCE.names15.get(path.substring("textures/".length(), path.length() - 4));
                    if (old == null || isOriginal(path, img)) continue;
                    String to = VanillaTextureRenames.modern(old);
                    if (GONE.matcher(to).matches()) continue;
                    out.put(OUT + to + ".png", e.getValue());
                    source.add(path);
                } else if (!isOriginal(path, img)) {
                    byte[] png = png(convert(path, img));
                    for (String to : FILES.get(path)) out.put(OUT + to + ".png", png);
                    source.add(path);
                }
            } catch (IOException | RuntimeException bad) {
                // not a picture the game could have read either
            }
        }
        return out;
    }

    private static boolean isOriginal(String path, BufferedImage img) {
        Set<String> originals = Originals.INSTANCE.files.get(path);
        return originals != null && originals.contains(hash(img));
    }

    /** {@link #hash} of a fully transparent 16x16 tile. */
    static final String BLANK_TILE = "63ac59ceb6ced804";

    private static int sheet(String path, BufferedImage img, Map<String, byte[]> out) throws IOException {
        int size = img.getWidth() / 16;
        if (size == 0 || img.getHeight() < size * 16) return 0;
        int n = 0;
        for (int i = 0; i < 256; i++) {
            String key = path + " " + i;
            String name = Originals.INSTANCE.tileNames.get(key);
            // water, lava, fire, portals, compass and clock were drawn by code over whatever the sheet held
            if (name != null && name.matches(".*(water|lava|fire|portal|compass|clock).*")) continue;
            BufferedImage tile = img.getSubimage(i % 16 * size, i / 16 * size, size, size);
            Set<String> originals = Originals.INSTANCE.tiles.getOrDefault(key, Set.of());
            if (originals.contains(hash(tile)) || empty(tile)) continue;
            if (name == null || originals.equals(Set.of(BLANK_TILE))) {
                // a place the game had nothing at: where a jar mod drew the pictures of its own items and blocks, which they name by number. It replaces
                // no texture of the game, whatever name the table has for that place
                out.put("assets/legacy147/textures/blocks/" + SheetCutter.slug("/" + path) + "/" + i + ".png", png(tile));
                n++;
                continue;
            }
            String to = VanillaTextureRenames.modern(name);
            if (GONE.matcher(to).matches()) continue;
            out.put(OUT + to + ".png", png(tile));
            n++;
        }
        return n;
    }

    private static boolean empty(BufferedImage img) {
        for (int argb : img.getRGB(0, 0, img.getWidth(), img.getHeight(), null, 0, img.getWidth())) if (argb >>> 24 != 0) return false;
        return true;
    }

    /** The picture in the layout the modern model reads. */
    static BufferedImage convert(String path, BufferedImage img) {
        int w = img.getWidth();
        if (path.equals("mob/zombie.png") && img.getHeight() * 2 == w) {
            BufferedImage tall = new BufferedImage(w, w, BufferedImage.TYPE_INT_ARGB);
            copy(img, tall, 0, 0, 0, 0, 64, 32, w / 64);
            return tall;
        }
        if (path.equals("mob/pigzombie.png") && img.getHeight() * 2 == w) return piglin(img);
        return img;
    }

    /** The zombie pigman's biped sheet as the zombified piglin's: the head is 10 wide there, and the left arm and leg have places of their own. */
    private static BufferedImage piglin(BufferedImage old) {
        int s = old.getWidth() / 64;
        BufferedImage to = new BufferedImage(64 * s, 64 * s, BufferedImage.TYPE_INT_ARGB);
        copy(old, to, 0, 16, 0, 16, 64, 16, s); // body, right arm, right leg
        copy(old, to, 40, 16, 32, 48, 16, 16, s); // left arm
        copy(old, to, 0, 16, 16, 48, 16, 16, s); // left leg
        // head faces: top and bottom (row 0), then right, front, left, back (row 8); the 10 wide ones repeat their outer columns
        wide(old, to, 8, 0, 8, 0, s); // top
        wide(old, to, 16, 0, 18, 0, s); // bottom
        copy(old, to, 0, 8, 0, 8, 8, 8, s); // right
        wide(old, to, 8, 8, 8, 8, s); // front
        copy(old, to, 16, 8, 18, 8, 8, 8, s); // left
        wide(old, to, 24, 8, 26, 8, s); // back
        // the snout (box 4x4x1 at 31,1): its front is the lower middle of the old face, its sides take that colour
        for (int x = 31; x < 41; x += 4) copy(old, to, 10, 12, x, 1, Math.min(4, 41 - x), 5, s);
        copy(old, to, 10, 12, 32, 2, 4, 4, s);
        return to;
    }

    private static void wide(BufferedImage from, BufferedImage to, int fx, int fy, int tx, int ty, int s) {
        copy(from, to, fx, fy, tx, ty, 1, 8, s);
        copy(from, to, fx, fy, tx + 1, ty, 8, 8, s);
        copy(from, to, fx + 7, fy, tx + 9, ty, 1, 8, s);
    }

    /** Copies a rectangle given in 64 wide sheet coordinates; {@code s} is the picture's scale. */
    private static void copy(BufferedImage from, BufferedImage to, int fx, int fy, int tx, int ty, int w, int h, int s) {
        for (int y = 0; y < h * s; y++) {
            for (int x = 0; x < w * s; x++) {
                if (fy * s + y < from.getHeight() && fx * s + x < from.getWidth()) to.setRGB(tx * s + x, ty * s + y, from.getRGB(fx * s + x, fy * s + y));
            }
        }
    }

    private static byte[] png(BufferedImage img) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    /** The size and the pixels, every fully transparent pixel the same; as {@code tools/GenOldGameTextures.java}. */
    static String hash(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight();
        ByteBuffer b = ByteBuffer.allocate(8 + 4 * w * h).putInt(w).putInt(h);
        for (int argb : img.getRGB(0, 0, w, h, null, 0, w)) b.putInt((argb >>> 24) == 0 ? 0 : argb);
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(b.array()), 0, 8);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
