package org.kylebeep.legacyconnector.loader.resource;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Mechanical, registry-independent asset fixes applied while a legacy jar is rewritten.
 *
 * <p>Anything that needs to know what a block or item <em>is</em> (blockstates for metadata, recipes with
 * damage values, ore dictionary ingredients) is translated later at runtime by the shim's generated
 * resource/data pack. Here we only fix things that would stop resources from loading at all:</p>
 * <ul>
 *     <li>Modern {@code ResourceLocation}s reject upper case and most punctuation, which 1.7.10 allowed in
 *     both namespaces and paths ({@code assets/IC2/textures/blocks/CopperOre.png}).</li>
 *     <li>{@code .lang} files became {@code .json} in 1.13.</li>
 *     <li>The block atlas only stitches {@code textures/block/}; legacy mods use {@code textures/blocks/}.</li>
 *     <li>1.12 JSON recipes moved from {@code assets/} to {@code data/} and changed format; they are staged
 *     under {@code legacyconnector_legacy/} for the runtime translator.</li>
 * </ul>
 */
public final class LegacyResourceConverter {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("Legacy Connector");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();


    private final Map<String, byte[]> output = new LinkedHashMap<>();
    private final Map<String, Map<String, String>> langs = new LinkedHashMap<>();
    private boolean sawTextures;
    private static final java.util.regex.Pattern OLD_SOUND = java.util.regex.Pattern.compile("assets/([^/]+)/sound/(.+)\\.ogg");
    private static final java.util.regex.Pattern MODERN_SOUND = java.util.regex.Pattern.compile("assets/([^/]+)/sounds/(.+)\\.ogg");
    /** namespace -> sound event -> the files (without extension) of 1.4-1.6 sounds, written into a generated sounds.json. */
    private final Map<String, Map<String, java.util.List<String>>> oldSounds = new LinkedHashMap<>();
    /** namespace -> sound event -> the files (without extension) under assets/<ns>/sounds/, used only if no sounds.json was shipped. */
    private final Map<String, Map<String, java.util.List<String>>> fallbackSounds = new LinkedHashMap<>();
    private final CtmBridge ctm = new CtmBridge();
    /** 1.9 and later: a sounds.json entry without a namespace names a vanilla (minecraft:) sound; before, the mod's own domain. */
    private boolean bareSoundsAreVanilla;

    /** Set for jars before 1.13 ({@link #squareFrames}). */
    private boolean squareAnimationFrames;

    /**
     * Jars before 1.13: an animated texture's frames are squares as wide as the image, whatever its .mcmeta says ({@link #squareFrames}).
     */
    public LegacyResourceConverter squareAnimationFrames(boolean square) {
        this.squareAnimationFrames = square;
        return this;
    }

    /** Set for 1.5.2 jars ({@link #animationMeta}). */
    private boolean textAnimations;
    /** Textures (path without extension) to the text of their 1.5.2 animation file. */
    private final Map<String, byte[]> animationTexts = new LinkedHashMap<>();

    /** Jars of 1.5.2: a texture is animated by a {@code .txt} file beside it ({@link #animationMeta}); 1.6 replaced it with the .mcmeta. */
    public LegacyResourceConverter textAnimations(boolean text) {
        this.textAnimations = text;
        return this;
    }

    /** Set for jars before 1.13: whether their game was 1.7.10 or older; null for later ones. */
    private Boolean before18;

    /**
     * A mod that brings blocks of later versions keeps their art in the {@code minecraft} namespace (Gany's Surface: the doors of the other woods,
     * coarse dirt). Its own game had no texture of that name, so the file replaced nothing; today's game has one, for its own block. The file stays under
     * its legacy name, where the mod's blocks find it, and is not copied over the game's. A texture the mod's game did have is replaced as it was there.
     *
     * @param before18 the jar is of 1.7.10 or older; false for one of 1.8 to 1.12.2
     */
    public LegacyResourceConverter keepLaterVanilla(boolean before18) {
        this.before18 = before18;
        return this;
    }

    /** Set for jars written for 1.9 and later ({@link #convertSounds}). */
    public LegacyResourceConverter bareSoundsAreVanilla(boolean vanilla) {
        this.bareSoundsAreVanilla = vanilla;
        return this;
    }

    /**
     * @return true if the entry was consumed (written to the output, possibly renamed, or dropped on purpose).
     */
    public boolean accept(String path, byte[] data) {
        boolean taken = accept(path, data, true);
        String plain = taken ? plainFolder(path) : null;
        if (plain != null) accept(plain, data, true);
        return taken;
    }

    /**
     * {@code assets/some.mod/x} under the folder {@code some_mod}, or null for a folder without a dot. A mod id may hold a dot, NeoForge's may not: the
     * mod's blocks, items and the files its code asks for are looked up under the name with the underscore (the runtime's Ids.namespace), while its own
     * files name each other, and its code may read them, with the dot. So such a folder is served under both names.
     */
    static String plainFolder(String path) {
        if (!path.startsWith("assets/")) return null;
        int end = path.indexOf('/', "assets/".length());
        int dot = path.indexOf('.', "assets/".length());
        if (end < 0 || dot < 0 || dot > end) return null;
        return "assets/" + path.substring("assets/".length(), end).replace('.', '_') + path.substring(end);
    }

    /**
     * A 1.5.2 mod's block or item texture without a resource domain: {@code registerIcon("name")} read the class path file
     * {@code /textures/blocks/name.png} (or {@code items}), which lay at the root of the mod's own archive. It becomes the same file of the
     * {@code minecraft} namespace under its legacy folder only: a copy in {@code block/} or {@code item/} would replace the game's own texture of
     * that name for everybody, while 1.5.2 read vanilla's file first. The caller keeps the original for code that reads it from the class path.
     */
    public void acceptRootTexture(String path, byte[] data) {
        if (!path.startsWith("textures/blocks/") && !path.startsWith("textures/items/")) return;
        String lower = path.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".png") || lower.endsWith(".txt")) accept("assets/minecraft/" + path, data, false);
    }

    private boolean accept(String path, byte[] data, boolean modernCopy) {
        if (path.equals("pack.mcmeta") || path.equals("pack.png")) {
            output.putIfAbsent(RAW_ROOT + path, data); // for the mod's own reads
            return true; // NeoForge synthesizes mod pack metadata; a pack_format 1 file only confuses it.
        }
        if (!path.startsWith("assets/")) return false;
        if (path.endsWith(".class")) {
            // class bytes a mod keeps as data (TFC Florae reads the TFC classes it replaces from assets/): found by their original name
            output.putIfAbsent(path, data);
            return true;
        }

        String modern = normalizePath(path);
        if (modern.contains("/textures/")) sawTextures = true;
        if (textAnimations && modern.endsWith(".txt") && (modern.contains("/textures/blocks/") || modern.contains("/textures/items/"))) {
            animationTexts.putIfAbsent(modern.substring(0, modern.length() - ".txt".length()), data);
        }
        if (isImagePath(modern)) {
            // legacy texture loading went through ImageIO, which reads JPEG, GIF and BMP too (AVP binds models/m577apc/apc02.jpg); the modern
            // NativeImage only reads PNG ("Bad PNG Signature"). Re-encoded as PNG under the same name, so code binding the old path still finds it.
            byte[] png = toPng(data);
            if (png != null) data = png;
            // 1.7.10/1.12.2 drew held items with an alpha test of 0.1 and one strip per pixel along each edge, so a nearly transparent pixel was
            // invisible and the neighbouring colour showed through its strip; the modern item model generator only treats alpha 0 as empty, builds
            // no wall next to a pixel that is merely faint, and the cutout then leaves a hole (Ultimate Sword tip, alpha 8 and 15)
            if (path.contains("/textures/items/") && modern.endsWith(".png")) {
                byte[] cleaned = clearFaintPixels(data);
                if (cleaned != null) data = cleaned;
            }
        }

        if (modern.endsWith(".lang")) {
            // assets/<ns>/lang/en_us.lang -> merged into assets/<ns>/lang/en_us.json
            String jsonPath = modern.substring(0, modern.length() - ".lang".length()) + ".json";
            // FML's LanguageRegistry loaded every .lang file below assets/<ns>/lang/ into the table named by its file name, so a file in a
            // sub folder (Hardcore Ender Expansion: lang/compendium/en_US.lang) joined the same language
            java.util.regex.Matcher nestedLang = NESTED_LANG.matcher(jsonPath);
            if (nestedLang.matches()) jsonPath = nestedLang.group(1) + nestedLang.group(2) + ".json";
            Map<String, String> entries = langs.computeIfAbsent(jsonPath, k -> new LinkedHashMap<>());
            parseLang(new String(data, StandardCharsets.UTF_8), entries);
            // CoFH's mods keep their language files in assets/<ns>/language/ and read them themselves (BaseMod.LangManager through the resource
            // manager): the original stays where the mod looks for it
            if (!modern.contains("/lang/")) output.putIfAbsent(path, data);
            // mods also read their own lang files as class path resources (getResourceAsStream("/assets/<ns>/lang/en_us.lang")) to fill
            // their own tables: a copy stays under the normalized name, which the resource lookups fall back to (the modern game reads .json only)
            else output.putIfAbsent(modern, data);
            return true;
        }
        if (modern.matches("assets/[^/]+/recipes/.+\\.json")) {
            output.putIfAbsent("legacyconnector_legacy/" + modern, data);
            output.putIfAbsent(modern, data); // also where the mod put it: its own code reads it there, and the game reads no recipes from assets/
            return true;
        }
        if (modern.matches("assets/[^/]+/patchouli_books/.+")) {
            // 1.12 Patchouli books live in assets; the modern Patchouli reads data/<ns>/patchouli_books. The runtime converts the staged
            // copy (item and block ids need the registries) when the modern Patchouli is installed; the original stays for a legacy Patchouli.
            output.putIfAbsent("legacyconnector_legacy/" + modern, data);
            // the modern Patchouli finds a mod's books by scanning its jar for data/<mod>/patchouli_books/<book>/book.json
            String bookJson = PatchouliBookJson.dataPath(modern);
            if (bookJson != null) output.putIfAbsent(bookJson, PatchouliBookJson.convert(data));
        }
        java.util.regex.Matcher oldSound = OLD_SOUND.matcher(modern);
        if (oldSound.matches()) {
            // 1.4-1.6 sound files: assets/<ns>/sound/mob/boom1.ogg, played by the event "mob.boom" (there was no sounds.json)
            String ns = oldSound.group(1);
            String rel = oldSound.group(2);
            recordSound(oldSounds, ns, rel);
            output.putIfAbsent("assets/" + ns + "/sounds/" + rel + ".ogg", data);
            output.putIfAbsent(modern, data); // and where the mod put it, for its own code
            return true;
        }
        java.util.regex.Matcher modernSound = MODERN_SOUND.matcher(modern);
        if (modernSound.matches()) {
            // 1.7.10+ mods that ship assets/<ns>/sounds/*.ogg without sounds.json (expecting to generate it at runtime into sourcePath)
            recordSound(fallbackSounds, modernSound.group(1), modernSound.group(2));
        }
        if (modern.matches("assets/[^/]+/sounds\\.json")) {
            data = convertSounds(data, bareSoundsAreVanilla ? "minecraft" : modern.substring("assets/".length(), modern.indexOf('/', "assets/".length())));
        } else if (modern.matches("assets/[^/]+/shaders/program/[^/]+\\.(vsh|fsh)")) {
            // GLSL 1.20 post-processing programs in the subset the core profile accepts become #version 150 (else PostShaders1122 skips their chain)
            data = LegacyShaderConverter.toCoreProfile(modern, data);
        } else if (modern.matches("assets/[^/]+/shaders/(program|post)/[^/]+\\.json")) {
            // legacy ResourceLocations lowercased their paths: "vertex": "bloomVertexBase" named bloomvertexbase.vsh
            data = LegacyShaderConverter.lowercaseShaderRefs(modern, data);
        } else if (modern.endsWith(".mcmeta")) {
            byte[] written = data;
            data = sanitizeMcmeta(data);
            if (squareAnimationFrames && modern.endsWith(".png.mcmeta")) data = squareFrames(data);
            // the mod's own code reads the file as it stands in its archive, like the models below
            if (!java.util.Arrays.equals(written, data)) {
                if (written.length > 0 && written[0] != (byte) 0xEF && strictJson(written) && sameJson(written, data)) data = written;
                else output.putIfAbsent(WRITTEN_ROOT + modern, written);
            }
        } else if (modern.endsWith(".json") && modern.contains("/models/") && !isVanillaShapedModel(data)) {
            // a mod's own data format under models/ (Lycanites Mobs' mob parts: a top-level array): the modern model loader reads every
            // models/**.json as a model and logs an error per file. Staged outside the pack; the legacy resource manager finds it at its original path.
            output.putIfAbsent(RAW_ROOT + modern, data);
            return true;
        } else if (modern.endsWith(".json") && modern.contains("/blockstates/") && new String(data, java.nio.charset.StandardCharsets.UTF_8).isBlank()) {
            // an empty placeholder file (an unused blockstate a mod left empty): the modern model manager logs a JsonNull error per file; the mod's own
            // code still finds it
            output.putIfAbsent(RAW_ROOT + modern, data);
            return true;
        } else if (modern.endsWith(".json") && (modern.contains("/models/") || modern.contains("/blockstates/"))) {
            if (isTemplate(data)) {
                // a text the mod reads itself and fills at run time (GregTech's frames: "side": "$TEXTURE$"): its own reads get it as it was written, for
                // no name is replaced in a text whose names were made valid ids
                output.putIfAbsent(RAW_ROOT + modern, data);
            }
            byte[] written = data;
            if (modern.contains("/blockstates/")) data = keepLoaderNames(data);
            data = lowercaseResourceRefs(data);
            // 1.7.10 and older read no models or block states: a jar that has them brought its own reader (JSON block models drawn by a library mod), which asks the
            // atlas for the names of its game ("minecraft:blocks/cobblestone")
            if (Boolean.TRUE.equals(before18) && !sameJson(written, data)) output.putIfAbsent(RAW_ROOT + modern, written);
            if (modern.contains("/models/")) {
                data = qualifySelfParent(data, modern);
                data = dropForgeModelLoader(data);
                byte[] readable = dropUnreadableOverrides(data, modern);
                if (readable != null) {
                    // the mod's own loader reads the original (legacy resource manager: RAW_ROOT first), the modern model loader the cleaned copy
                    output.putIfAbsent(RAW_ROOT + modern, data);
                    data = readable;
                }
                addVineModels(data);
            }
            // The mod's own code read the file as it stands in its archive, names of its game and layout included. Kept apart from RAW_ROOT: what stands in for
            // the game's own model loader reads those originals too, but needs today's names in every other file.
            if (!java.util.Arrays.equals(written, data)) {
                if (strictJson(written) && sameJson(written, data)) data = written; // only laid out anew: one file serves both
                else if (!output.containsKey(RAW_ROOT + modern)) output.putIfAbsent(WRITTEN_ROOT + modern, written);
            }
            VanillaModelShims.collect(data, modelRefs);
        }
        if (modernCopy && modern.matches("assets/minecraft/textures/(blocks|items)/.+\\.png(\\.mcmeta)?")) {
            // a mod's own texture in the minecraft namespace (ConquestReforged's blocks/rebellion/..., Epic Knights' items/...): models name it by
            // the 1.21 folder and name (block/..., see vanillaTexture), so it is also written there; the original stays for code that binds the old path
            String rest = modern.substring("assets/minecraft/textures/".length());
            String ext = rest.endsWith(".mcmeta") ? ".png.mcmeta" : ".png";
            String moved = VanillaTextureRenames.modern(rest.substring(0, rest.length() - ext.length())) + ext;
            if (!moved.equals(rest) && !(before18 != null && VanillaTextureRenames.addedLater(moved.substring(0, moved.length() - ext.length()), before18))) output.putIfAbsent("assets/minecraft/textures/" + moved, data);
        }
        ctm.offer(modern, data);
        output.putIfAbsent(modern, data);
        return true;
    }

    /**
     * A model whose {@code overrides} are not vanilla item overrides ({@code {"predicate":{...},"model":"ns:x"}}): Tinkers' Construct's {@code .tcon.json} bow
     * and battle sign models carry per-state {@code textures}/{@code display} entries (or an object instead of an array) that only the mod's own loader
     * reads. The modern model loader fails the whole model with "Missing model" (and the item renders as the missing model). Returns the model without
     * those entries (an entry that names a model stays), or null when nothing had to change; the caller keeps the original for the mod's loader.
     */
    static byte[] dropUnreadableOverrides(byte[] data, String assetPath) {
        try {
            if (!(JsonParser.parseString(new String(data, StandardCharsets.UTF_8)) instanceof JsonObject obj) || !obj.has("overrides")) return null;
            JsonElement overrides = obj.get("overrides");
            JsonArray kept = new JsonArray();
            boolean changed = false;
            if (overrides instanceof JsonArray arr) {
                for (JsonElement o : arr) {
                    if (o instanceof JsonObject oo && oo.get("model") instanceof JsonPrimitive mp && mp.isString()) kept.add(o);
                    else changed = true;
                }
            } else {
                changed = true;
            }
            if (!changed) return null;
            LOG.debug("{}: {} item override(s) without a model are for the mod's own model loader; the modern copy of the model drops them", assetPath,
                    overrides instanceof JsonArray a ? a.size() - kept.size() : 1);
            if (kept.isEmpty()) obj.remove("overrides");
            else obj.add("overrides", kept);
            return GSON.toJson(obj).getBytes(StandardCharsets.UTF_8);
        } catch (RuntimeException e) {
            return null; // malformed JSON stays as it is
        }
    }

    private static final java.util.regex.Pattern TEMPLATE_NAME = java.util.regex.Pattern.compile("\\$[A-Za-z0-9_]+\\$");

    /** Whether a model or blockstate file holds names to be filled in ({@code $TEXTURE$}); no texture or model can be called that. */
    static boolean isTemplate(byte[] json) {
        return TEMPLATE_NAME.matcher(new String(json, java.nio.charset.StandardCharsets.UTF_8)).find();
    }

    /** Whether both texts say the same (a converted file is also laid out anew). */
    private static boolean sameJson(byte[] a, byte[] b) {
        if (java.util.Arrays.equals(a, b)) return true;
        try {
            return JsonParser.parseString(new String(a, StandardCharsets.UTF_8)).equals(JsonParser.parseString(new String(b, StandardCharsets.UTF_8)));
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * Folder (in the translated jar) holding the original of JSON files the mod's own code reads in another form than the game: files from
     * {@code models/} that are not models, templates, every model and block state of a 1.7.10 or older jar whose names were changed for the game;
     * the path below it is the original one.
     */
    public static final String RAW_ROOT = "legacyconnector_raw/";

    /** Folder (in the translated jar) holding every other model, block state and .mcmeta file as the mod wrote it, where the game's copy says something else. */
    public static final String WRITTEN_ROOT = "legacyconnector_written/";

    /** Whether the game's readers take the text as it is: no comment, single quote or byte order mark that only a lenient reader passes over. */
    static boolean strictJson(byte[] data) {
        try (var reader = new com.google.gson.stream.JsonReader(new java.io.StringReader(new String(data, StandardCharsets.UTF_8)))) {
            GSON.getAdapter(JsonElement.class).read(reader);
            return reader.peek() == com.google.gson.stream.JsonToken.END_DOCUMENT;
        } catch (java.io.IOException | RuntimeException e) {
            return false;
        }
    }

    /** False for JSON whose top level is not an object: no model loader can read it (a model is always an object). */
    static boolean isVanillaShapedModel(byte[] data) {
        int i = 0;
        if (data.length > 3 && (data[0] & 0xFF) == 0xEF && (data[1] & 0xFF) == 0xBB && (data[2] & 0xFF) == 0xBF) i = 3;
        while (i < data.length && Character.isWhitespace((char) (data[i] & 0xFF))) i++;
        return i >= data.length || data[i] != '[';
    }

    /** The jar adds textures of its own to the atlas (the sprite sheet tiles of {@link SheetCutter}). */
    public void addsTextures() {
        sawTextures = true;
    }

    /** A model that names one of the 1.12 vanilla vine models as parent gets it generated into the minecraft namespace (1.13 has no such file). */
    private void addVineModels(byte[] data) {
        java.util.regex.Matcher m = VINE_MODEL.matcher(new String(data, StandardCharsets.UTF_8));
        while (m.find()) {
            String json = vineModel(m.group(1));
            if (json != null) output.putIfAbsent("assets/minecraft/models/block/" + m.group(1) + ".json", json.getBytes(StandardCharsets.UTF_8));
        }
    }

    /** Names of the models a blockstate variant or a model's parent/override use, for {@link VanillaModelShims}. */
    private final java.util.Set<String> modelRefs = new java.util.HashSet<>();

    /** Writes the vanilla models of old versions this jar names that 1.21.1 no longer has (see {@link VanillaModelShims}). */
    private void addVanillaModelShims() {
        VanillaModelShims.add(modelRefs, false, output);
    }

    /**
     * An animated texture whose strip height is not a multiple of its width: 1.7.10 and 1.12 made {@code height / width} square frames and
     * ignored the rest; 1.21 rejects the sprite ("not multiple of frame size") and the block shows the missing texture (ApocalypseCraft's
     * 28x3648 TV screen, #339). The strip is cut to the whole frames. Only strips with an animation .mcmeta and no explicit frame size.
     */
    static void cropAnimationStrips(Map<String, byte[]> output) {
        for (var e : new java.util.ArrayList<>(output.entrySet())) {
            String meta = e.getKey();
            if (!meta.endsWith(".png.mcmeta") || !meta.contains("/textures/")) continue;
            String png = meta.substring(0, meta.length() - ".mcmeta".length());
            byte[] image = output.get(png);
            if (image == null) continue;
            try {
                if (!(JsonParser.parseString(new String(e.getValue(), StandardCharsets.UTF_8)) instanceof JsonObject obj)
                        || !(obj.get("animation") instanceof JsonObject anim) || anim.has("width") || anim.has("height")) continue;
                byte[] cropped = cropToSquareFrames(image);
                if (cropped != null) {
                    output.put(png, cropped);
                    LOG.debug("{}: animation strip height is not a multiple of its width; cut to whole frames as 1.12 read it", png);
                }
            } catch (RuntimeException ex) {
                // malformed metadata or image: left as it is
            }
        }
    }

    /**
     * 1.5.2's animation file as an .mcmeta: {@code frame*ticks} or {@code frame} (one tick) entries, separated by commas and lines. An empty or
     * unreadable file, and one of 600 entries or more, plays every square frame of the strip for one tick, as {@code TextureStitched} did.
     */
    static byte[] animationMeta(String text) {
        JsonArray frames = new JsonArray();
        try {
            for (String line : text.split("\\R")) {
                if (line.isBlank()) continue;
                for (String entry : line.trim().split(",")) {
                    int star = entry.indexOf('*');
                    int index = Integer.parseInt(star > 0 ? entry.substring(0, star) : entry);
                    if (index < 0) continue; // drew nothing new; the modern reader refuses the whole file
                    JsonObject frame = new JsonObject();
                    frame.addProperty("index", index);
                    // the modern reader refuses a time below one tick
                    frame.addProperty("time", star > 0 ? Math.max(1, Integer.parseInt(entry.substring(star + 1))) : 1);
                    frames.add(frame);
                }
            }
        } catch (NumberFormatException e) {
            // the entries before the unreadable one count
        }
        JsonObject animation = new JsonObject();
        if (!frames.isEmpty() && frames.size() < 600) animation.add("frames", frames);
        JsonObject root = new JsonObject();
        root.add("animation", animation);
        return GSON.toJson(root).getBytes(StandardCharsets.UTF_8);
    }

    static boolean isImagePath(String path) {
        String p = path.toLowerCase(Locale.ROOT);
        return p.endsWith(".png") || p.endsWith(".jpg") || p.endsWith(".jpeg") || p.endsWith(".gif") || p.endsWith(".bmp");
    }

    /** The PNG with every pixel below the legacy alpha test (alpha under 26 of 255, 0.1) made fully transparent, or null when it has none (or is unreadable). */
    static byte[] clearFaintPixels(byte[] png) {
        if (png.length < 24 || (png[0] & 0xFF) != 0x89 || png[1] != 'P' || png[2] != 'N' || png[3] != 'G') return null;
        try {
            java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(png));
            if (img == null || !img.getColorModel().hasAlpha()) return null;
            java.awt.image.BufferedImage argb = null;
            for (int y = 0; y < img.getHeight(); y++) {
                for (int x = 0; x < img.getWidth(); x++) {
                    int rgb = img.getRGB(x, y);
                    int a = rgb >>> 24;
                    if (a == 0 || a >= 26) continue;
                    if (argb == null) {
                        argb = new java.awt.image.BufferedImage(img.getWidth(), img.getHeight(), java.awt.image.BufferedImage.TYPE_INT_ARGB);
                        java.awt.Graphics2D g = argb.createGraphics();
                        g.setComposite(java.awt.AlphaComposite.Src);
                        g.drawImage(img, 0, 0, null);
                        g.dispose();
                    }
                    argb.setRGB(x, y, 0);
                }
            }
            if (argb == null) return null;
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            if (!javax.imageio.ImageIO.write(argb, "png", out)) return null;
            return out.toByteArray();
        } catch (java.io.IOException | RuntimeException ex) {
            return null;
        }
    }

    /** A non-PNG image (JPEG, GIF, BMP: anything ImageIO reads) re-encoded as PNG, or null when it already is a PNG or cannot be read. */
    static byte[] toPng(byte[] data) {
        if (data.length >= 4 && (data[0] & 0xFF) == 0x89 && data[1] == 'P' && data[2] == 'N' && data[3] == 'G') return null;
        try {
            java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(data));
            if (img == null) return null;
            java.awt.image.BufferedImage argb = new java.awt.image.BufferedImage(img.getWidth(), img.getHeight(), java.awt.image.BufferedImage.TYPE_INT_ARGB);
            java.awt.Graphics g = argb.getGraphics();
            g.drawImage(img, 0, 0, null);
            g.dispose();
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            if (!javax.imageio.ImageIO.write(argb, "png", out)) return null;
            return out.toByteArray();
        } catch (java.io.IOException | RuntimeException ex) {
            return null;
        }
    }

    /** The image cut to a multiple of its width in height, or null when it already is one (or is not a readable PNG). */
    static byte[] cropToSquareFrames(byte[] png) {
        // IHDR: width and height at bytes 16..23 of a PNG
        if (png.length < 24 || (png[0] & 0xFF) != 0x89 || png[1] != 'P' || png[2] != 'N' || png[3] != 'G') return null;
        int w = java.nio.ByteBuffer.wrap(png, 16, 4).getInt();
        int h = java.nio.ByteBuffer.wrap(png, 20, 4).getInt();
        if (w <= 0 || h <= w || h % w == 0) return null;
        try {
            java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(png));
            if (img == null) return null;
            java.awt.image.BufferedImage sub = img.getSubimage(0, 0, w, h / w * w);
            java.awt.image.BufferedImage copy = new java.awt.image.BufferedImage(sub.getWidth(), sub.getHeight(), java.awt.image.BufferedImage.TYPE_INT_ARGB);
            copy.getGraphics().drawImage(sub, 0, 0, null);
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            javax.imageio.ImageIO.write(copy, "png", out);
            return out.toByteArray();
        } catch (java.io.IOException | RuntimeException ex) {
            return null;
        }
    }

    /** Called once all entries are seen; returns every resource to write into the transformed jar. */
    public Map<String, byte[]> finish() {
        addVanillaModelShims();
        for (var lang : langs.entrySet()) {
            JsonObject obj = new JsonObject();
            byte[] existing = output.get(lang.getKey());
            if (existing != null) {
                try {
                    // JsonParser.parseString enables lenient parsing internally; supplied language JSON
                    // must be valid UTF-8 and a single strict JSON object before we rewrite it.
                    var decoder = StandardCharsets.UTF_8.newDecoder()
                            .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                            .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT);
                    String json = decoder.decode(java.nio.ByteBuffer.wrap(existing)).toString();
                    // Gson 2.10's non-lenient JsonReader still accepts raw control characters in
                    // strings and case-insensitive literals. Reject those before parsing the tree.
                    if (!hasStrictJsonLexemes(json)) continue;
                    // A JsonObject collapses duplicate names, including inside component objects.
                    // Leave the original bytes intact rather than changing the supplied resource.
                    try (var check = new com.google.gson.stream.JsonReader(new java.io.StringReader(json))) {
                        check.setLenient(false);
                        if (hasDuplicateJsonNames(check, 0)) continue;
                    }
                    try (var reader = new com.google.gson.stream.JsonReader(new java.io.StringReader(json))) {
                        reader.setLenient(false);
                        obj = com.google.gson.internal.Streams.parse(reader).getAsJsonObject();
                        if (reader.peek() != com.google.gson.stream.JsonToken.END_DOCUMENT) continue;
                    }
                } catch (java.io.IOException | RuntimeException e) {
                    // Preserve invalid supplied JSON for the host to report; do not silently replace it.
                    continue;
                }
            }
            for (var entry : lang.getValue().entrySet()) {
                // JSON wins on collision, but old keys unique to .lang remain usable by legacy code.
                if (!obj.has(entry.getKey())) obj.addProperty(entry.getKey(), entry.getValue());
            }
            output.put(lang.getKey(), GSON.toJson(obj).getBytes(StandardCharsets.UTF_8));
        }
        emitSoundsJson(oldSounds, output, true);
        emitSoundsJson(fallbackSounds, output, false);
        breakOverrideCycles(output);
        for (var text : animationTexts.entrySet()) {
            if (output.containsKey(text.getKey() + ".png")) output.putIfAbsent(text.getKey() + ".png.mcmeta", animationMeta(new String(text.getValue(), StandardCharsets.UTF_8)));
        }
        cropAnimationStrips(output);
        ctm.apply(output);
        // the legacy texture folders join the block atlas once, through the runtime's generated pack (GeneratedPack.addLegacyAtlasFolders):
        // an atlas file in every translated jar made the atlas list every pack once per jar
        return output;
    }

    private static void recordSound(Map<String, Map<String, java.util.List<String>>> byNs, String ns, String rel) {
        String event = rel.replaceAll("[0-9]+$", "").replace('/', '.');
        byNs.computeIfAbsent(ns, k -> new java.util.TreeMap<>())
                .computeIfAbsent(event, k -> new java.util.ArrayList<>())
                .add(rel);
    }

    private static void emitSoundsJson(
            Map<String, Map<String, java.util.List<String>>> byNs,
            Map<String, byte[]> output,
            boolean mergeExisting) {
        for (var ns : byNs.entrySet()) {
            String path = "assets/" + ns.getKey() + "/sounds.json";
            byte[] existing = output.get(path);
            if (!mergeExisting && existing != null) continue;
            JsonObject root = new JsonObject();
            if (existing != null) {
                try {
                    root = JsonParser.parseString(new String(existing, StandardCharsets.UTF_8)).getAsJsonObject();
                } catch (RuntimeException e) {
                    root = new JsonObject();
                }
            }
            for (var event : ns.getValue().entrySet()) {
                if (root.has(event.getKey())) continue;
                JsonObject o = new JsonObject();
                JsonArray sounds = new JsonArray();
                for (String file : event.getValue()) sounds.add(ns.getKey() + ":" + file);
                o.add("sounds", sounds);
                root.add(event.getKey(), o);
            }
            output.put(path, GSON.toJson(root).getBytes(StandardCharsets.UTF_8));
        }
    }

    private static boolean hasStrictJsonLexemes(String text) {
        boolean inString = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (!inString) {
                if (c == '"') inString = true;
                else if (c == 't' || c == 'f' || c == 'n' || c == 'T' || c == 'F' || c == 'N') {
                    String literal = c == 't' ? "true" : c == 'f' ? "false" : c == 'n' ? "null" : "";
                    if (literal.isEmpty() || !text.startsWith(literal, i)) return false;
                    i += literal.length() - 1;
                }
                continue;
            }
            if (c == '"') { inString = false; continue; }
            if (c < 0x20) return false;
            if (c != '\\') continue;
            if (++i >= text.length()) return false;
            char escape = text.charAt(i);
            if (escape == 'u') {
                if (i + 4 >= text.length()) return false;
                for (int end = i + 4; i < end;) {
                    char hex = text.charAt(++i);
                    if (!(hex >= '0' && hex <= '9') && !(hex >= 'a' && hex <= 'f')
                            && !(hex >= 'A' && hex <= 'F')) return false;
                }
            } else if ("\"\\/bfnrt".indexOf(escape) < 0) return false;
        }
        return !inString;
    }

    private static boolean hasDuplicateJsonNames(com.google.gson.stream.JsonReader reader, int depth) throws java.io.IOException {
        // Avoid exhausting the loader stack on an unusually deep resource; keep it unchanged.
        if (depth > 128) return true;
        switch (reader.peek()) {
            case BEGIN_OBJECT -> {
                reader.beginObject();
                var names = new java.util.HashSet<String>();
                while (reader.hasNext()) {
                    if (!names.add(reader.nextName()) || hasDuplicateJsonNames(reader, depth + 1)) return true;
                }
                reader.endObject();
            }
            case BEGIN_ARRAY -> {
                reader.beginArray();
                while (reader.hasNext()) if (hasDuplicateJsonNames(reader, depth + 1)) return true;
                reader.endArray();
            }
            default -> reader.skipValue();
        }
        return false;
    }

    private static final java.util.regex.Pattern NESTED_LANG = java.util.regex.Pattern.compile("(assets/[^/]+/lang/)(?:[^/]+/)+([^/]+)\\.json");

    private static final java.util.regex.Pattern MODEL_FILE = java.util.regex.Pattern.compile("assets/([^/]+)/models/(.+)\\.json");

    /**
     * Item overrides that lead back to a model they were reached from (the Dalek Mod's sonic_cane and sonic_cane_open override each other)
     * send vanilla's dependency resolution into a StackOverflowError that drops the resource packs in the middle of loading. The override
     * that closes a cycle is removed: a model keeps the overrides that lead elsewhere (1.12 resolved each override once and stopped).
     */
    static void breakOverrideCycles(Map<String, byte[]> files) {
        Map<String, JsonObject> models = new LinkedHashMap<>();
        Map<String, String> paths = new LinkedHashMap<>();
        for (var e : files.entrySet()) {
            java.util.regex.Matcher m = MODEL_FILE.matcher(e.getKey());
            if (!m.matches()) continue;
            try {
                if (JsonParser.parseString(new String(e.getValue(), StandardCharsets.UTF_8)) instanceof JsonObject o && o.get("overrides") instanceof JsonArray) {
                    String key = m.group(1) + ":" + m.group(2).toLowerCase(java.util.Locale.ROOT);
                    models.put(key, o);
                    paths.put(key, e.getKey());
                }
            } catch (RuntimeException ex) {
                // malformed JSON is left to the loader
            }
        }
        if (models.isEmpty()) return;
        Set<String> changed = new java.util.HashSet<>();
        Set<String> done = new java.util.HashSet<>();
        for (String start : models.keySet()) breakCyclesFrom(start, models, new java.util.HashSet<>(), done, changed);
        for (String key : changed) files.put(paths.get(key), GSON.toJson(models.get(key)).getBytes(StandardCharsets.UTF_8));
    }

    private static void breakCyclesFrom(String key, Map<String, JsonObject> models, Set<String> onPath, Set<String> done, Set<String> changed) {
        if (done.contains(key)) return;
        onPath.add(key);
        JsonObject model = models.get(key);
        JsonArray kept = new JsonArray();
        String ns = key.substring(0, key.indexOf(':'));
        for (JsonElement o : model.getAsJsonArray("overrides")) {
            boolean keep = true;
            if (o instanceof JsonObject oo && oo.get("model") instanceof JsonPrimitive mp && mp.isString()) {
                String ref = mp.getAsString().toLowerCase(java.util.Locale.ROOT);
                String target = ref.indexOf(':') < 0 ? ns + ":" + ref : ref;
                if (onPath.contains(target)) {
                    keep = false;
                    changed.add(key);
                } else if (models.containsKey(target)) {
                    breakCyclesFrom(target, models, onPath, done, changed);
                }
            }
            if (keep) kept.add(o);
        }
        if (changed.contains(key)) model.add("overrides", kept);
        onPath.remove(key);
        done.add(key);
    }

    /**
     * Lower-cases and sanitizes a resource path. Shared convention with the runtime, which applies the same
     * function to every ResourceLocation a legacy mod constructs.
     */
    public static String normalizePath(String path) {
        StringBuilder sb = new StringBuilder(path.length());
        for (char c : path.toLowerCase(Locale.ROOT).toCharArray()) {
            sb.append((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '/' || c == '.' || c == '_' || c == '-' ? c : '_');
        }
        return sb.toString();
    }

    /**
     * 1.7.10 read .mcmeta leniently; mods shipped trailing commas and comments, which the strict 1.21 reader rejects (and
     * then drops the whole sprite). Parse leniently, drop the null an extra comma leaves in an array, write strict JSON. Like 1.7.10/1.12's
     * reader, only the first JSON value counts: text after it (an extra closing brace, a second object) is dropped.
     */
    static byte[] sanitizeMcmeta(byte[] data) {
        try {
            String text = new String(data, StandardCharsets.UTF_8);
            if (text.startsWith("\uFEFF")) text = text.substring(1);
            com.google.gson.stream.JsonReader reader = new com.google.gson.stream.JsonReader(new java.io.StringReader(text));
            reader.setLenient(true);
            JsonElement root = JsonParser.parseReader(reader);
            dropNullElements(root);
            return GSON.toJson(root).getBytes(StandardCharsets.UTF_8);
        } catch (RuntimeException e) {
            return data;
        }
    }

    /**
     * Up to 1.12, an animation's frames were squares as wide as the image: the {@code width} and {@code height} an .mcmeta named were
     * read but never used. Mods wrote them as frame counts ({@code "width":1,"height":5} for a 16x80 strip of five
     * frames); 1.21 reads them as the frame size in pixels and cut those strips into 1x5 pixel frames, so layered item icons lost their
     * animated layers. They are dropped, so 1.21 makes the square frames 1.12 made.
     */
    static byte[] squareFrames(byte[] data) {
        try {
            if (!(JsonParser.parseString(new String(data, StandardCharsets.UTF_8)) instanceof JsonObject root)
                    || !(root.get("animation") instanceof JsonObject anim) || !(anim.has("width") || anim.has("height"))) {
                return data;
            }
            anim.remove("width");
            anim.remove("height");
            return GSON.toJson(root).getBytes(StandardCharsets.UTF_8);
        } catch (RuntimeException e) {
            return data;
        }
    }

    private static void dropNullElements(JsonElement e) {
        if (e.isJsonArray()) {
            JsonArray array = e.getAsJsonArray();
            for (int i = array.size() - 1; i >= 0; i--) {
                if (array.get(i).isJsonNull()) array.remove(i);
                else dropNullElements(array.get(i));
            }
        } else if (e.isJsonObject()) {
            for (var entry : e.getAsJsonObject().entrySet()) dropNullElements(entry.getValue());
        }
    }

    static void parseLang(String text, Map<String, String> out) {
        boolean escapes = false;
        for (String line : text.split("\\r?\\n")) {
            if (line.startsWith("﻿")) line = line.substring(1);
            if (line.replace(" ", "").equals("#PARSE_ESCAPES")) { // "#PARSE_ESCAPES" and "# PARSE_ESCAPES" both occur
                escapes = true;
                continue;
            }
            if (line.isBlank() || line.startsWith("#") || line.startsWith("//")) continue;
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            String value = line.substring(eq + 1);
            String key = line.substring(0, eq);
            if (escapes) {
                // Properties-style escapes; keys carry them too (Electroblob's Wizardry: "tile.ebwizardry\:arcane_workbench.name")
                value = unescapeLang(value);
                key = unescapeLang(key);
            }
            // 1.7.10 used Java format specifiers verbatim (%s, %d); modern Component formatting accepts %s and
            // positional %1$s only. Numeric conversions are rewritten so translations do not render raw.
            value = value.replaceAll("%(\\d+\\$)?[dfx]", "%$1s").replaceAll("%(\\d+\\$)?\\.\\d+f", "%$1s");
            out.put(key, value);
        }
        addEntityTypeKeys(out);
    }

    /**
     * Legacy lang files name an entity "entity.&lt;modid&gt;.&lt;name&gt;.name"; the modern entity type's translation key is
     * "entity.&lt;modid&gt;.&lt;name&gt;" (no suffix), which is what Jade, death messages and every other reader of the type's name
     * ask for (Scape and Run: Parasites' names showed as raw keys there). The suffix-less key is added unless the pack has one.
     */
    static void addEntityTypeKeys(Map<String, String> out) {
        Map<String, String> extra = new java.util.LinkedHashMap<>();
        for (var e : out.entrySet()) {
            String k = e.getKey();
            if (k.length() < 13 || !k.startsWith("entity.") || !k.endsWith(".name")) continue; // "entity.name" itself has no id
            String mid = k.substring(7, k.length() - 5); // <modid>.<name>
            int dot = mid.indexOf('.');
            if (dot <= 0 || dot == mid.length() - 1 || mid.indexOf('.', dot + 1) >= 0) continue;
            String modern = "entity." + mid;
            if (!out.containsKey(modern)) extra.put(modern, e.getValue());
        }
        out.putAll(extra);
    }

    /** java.util.Properties escapes: \n \t \r and unicode escapes, and a backslash before any other character (\: \= \\ ...) stands for that character. */
    static String unescapeLang(String s) {
        if (s.indexOf('\\') < 0) return s;
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '\\' || i + 1 >= s.length()) {
                b.append(c);
                continue;
            }
            char n = s.charAt(++i);
            switch (n) {
                case 'n' -> b.append('\n');
                case 't' -> b.append('\t');
                case 'r' -> b.append('\r');
                case 'u' -> {
                    if (i + 4 < s.length() && s.substring(i + 1, i + 5).matches("[0-9a-fA-F]{4}")) {
                        b.append((char) Integer.parseInt(s.substring(i + 1, i + 5), 16));
                        i += 4;
                    } else {
                        b.append("\\u");
                    }
                }
                default -> b.append(n);
            }
        }
        return b.toString();
    }

    /**
     * 1.7.10 sounds.json: sound paths without a namespace meant the mod's own domain (1.21 assumes minecraft, as 1.9 to 1.12 did: those jars
     * pass "minecraft" here, so Electroblob's Wizardry's "mob/evocation_illager/prepare_summon" stays the evoker's sound), names
     * could contain upper case, and "category" is gone (the volume slider is chosen when a sound is played): it is kept as
     * "legacy_category", which the modern parser ignores and the sound bridge reads to pick the slider. Event keys are
     * sanitized like every other resource path.
     */
    static byte[] convertSounds(byte[] data, String namespace) {
        try {
            JsonObject root = JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject out = new JsonObject();
            for (var e : root.entrySet()) {
                if (!e.getValue().isJsonObject()) continue;
                JsonObject event = e.getValue().getAsJsonObject().deepCopy();
                JsonElement category = event.remove("category");
                if (category != null) event.add("legacy_category", category);
                if (event.has("sounds") && event.get("sounds").isJsonArray()) {
                    JsonArray sounds = new JsonArray();
                    for (JsonElement snd : event.getAsJsonArray("sounds")) {
                        if (snd.isJsonPrimitive()) {
                            sounds.add(soundRef(snd.getAsString(), namespace));
                        } else if (snd.isJsonObject()) {
                            JsonObject o = snd.getAsJsonObject().deepCopy();
                            if (o.has("name")) o.addProperty("name", soundRef(o.get("name").getAsString(), namespace));
                            sounds.add(o);
                        }
                    }
                    event.add("sounds", sounds);
                }
                out.add(normalizePath(e.getKey()), event);
            }
            return GSON.toJson(out).getBytes(StandardCharsets.UTF_8);
        } catch (RuntimeException e) {
            return data;
        }
    }

    private static String soundRef(String ref, String namespace) {
        int colon = ref.indexOf(':');
        return colon < 0 ? namespace + ":" + normalizePath(ref) : normalizeRef(ref);
    }

    /** A model or blockstate file as the old game read it: its first JSON value; what stands after it (a stray letter, a second object) never mattered. */
    private static JsonElement firstValue(String text) {
        return JsonParser.parseReader(new com.google.gson.stream.JsonReader(new java.io.StringReader(text)));
    }

    /** A model of a pack that a mod adds while the game runs, as the models of the mods' files are written for the game (the runtime calls this by its name). */
    public static String addedModel(String json) {
        return new String(dropForgeModelLoader(lowercaseResourceRefs(json.getBytes(StandardCharsets.UTF_8))), StandardCharsets.UTF_8);
    }

    /** Model/blockstate JSON written for 1.7.10-1.12 may reference textures and parents with upper case. */
    static byte[] lowercaseResourceRefs(byte[] data) {
        String text = new String(data, StandardCharsets.UTF_8);
        try {
            JsonElement root = firstValue(text);
            fixRefs(root, null);
            keepTintedWater(root);
            return GSON.toJson(root).getBytes(StandardCharsets.UTF_8);
        } catch (RuntimeException e) {
            // a file cut off before its closing brackets (BiblioCraft's models/item/atlascover.json) is closed here
            String closed = closeTruncated(text);
            if (closed != null) {
                try {
                    JsonElement root = JsonParser.parseString(closed);
                    fixRefs(root, null);
                    keepTintedWater(root);
                    return GSON.toJson(root).getBytes(StandardCharsets.UTF_8);
                } catch (RuntimeException again) {
                    // not just a missing tail
                }
            }
            return data; // keep malformed JSON byte-identical; the vanilla loader will report it
        }
    }

    /**
     * 1.12.2 read a model JSON with vanilla's deserializer, which ignored the {@code "loader"} key later versions gave a meaning: a file with
     * {@code "loader": "forge:obj"} drew nothing there (Scape and Run: Parasites' relay controller, whose tower its tile renderer draws itself). Loading
     * it as {@code neoforge:obj} draws a second, wrongly textured model on top (its texture keys never had to match). The keys are dropped, which leaves the
     * empty model of the old game; the first texture stands in as the particle. A key with another name had no meaning to the old game either: NeoForge
     * would look for a loader of that name and give the whole model up, where the old game read the rest of the file. A mod whose mixin reads the key itself
     * gets the text as it was written. Only NeoForge's own names stay, which a file made for the modern game has.
     */
    static byte[] dropForgeModelLoader(byte[] data) {
        try {
            JsonElement root = JsonParser.parseString(new String(data, StandardCharsets.UTF_8));
            if (root instanceof JsonObject obj && obj.get("loader") instanceof JsonPrimitive p && !p.getAsString().startsWith("neoforge:")
                    && !p.getAsString().equals("forge:obj") && !p.getAsString().equals("forge:bucket")) {
                obj.remove("loader");
                return new com.google.gson.Gson().toJson(obj).getBytes(StandardCharsets.UTF_8);
            }
            if (root instanceof JsonObject obj && obj.get("loader") instanceof JsonPrimitive p && p.isString()
                    && (p.getAsString().equals("forge:obj") || p.getAsString().equals("forge:bucket"))) {
                obj.remove("loader");
                obj.remove("model");
                if (obj.get("textures") instanceof JsonObject textures && !textures.has("particle") && !textures.entrySet().isEmpty()) {
                    textures.add("particle", textures.entrySet().iterator().next().getValue());
                }
                return new com.google.gson.Gson().toJson(obj).getBytes(StandardCharsets.UTF_8);
            }
        } catch (RuntimeException ignored) {
            // not JSON: left as it is
        }
        return data;
    }

    /**
     * A model whose bare {@code parent} names the model's own path ({@code assets/mod/models/item/generated.json} with
     * {@code "parent": "item/generated"}: a mod overriding vanilla's display transforms) means the vanilla model of that path in 1.12. A bare parent
     * is looked up in the model's own namespace first here, so it would be its own parent: a StackOverflowError in vanilla's parent resolution that
     * makes the game drop its resource packs and reload in the middle of loading (The Dalek Mod never reached the main menu).
     */
    static byte[] qualifySelfParent(byte[] data, String assetPath) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("assets/[^/]+/models/(.+)\\.json").matcher(assetPath);
        if (!m.matches()) return data;
        try {
            JsonElement root = JsonParser.parseString(new String(data, StandardCharsets.UTF_8));
            if (root instanceof JsonObject obj) {
                boolean changed = false;
                if (obj.get("parent") instanceof JsonPrimitive p && p.isString()) {
                    String parent = p.getAsString();
                    if (parent.indexOf(':') < 0 && parent.equalsIgnoreCase(m.group(1))) {
                        obj.addProperty("parent", "minecraft:" + parent);
                        changed = true;
                    }
                }
                // an item override whose model is the model itself (predicate ext=1 -> this very model: The Dalek Mod's sonic screwdriver) is the
                // base model: 1.12 resolved it as that, here vanilla's dependency resolution recurses forever (StackOverflowError while loading)
                if (obj.get("overrides") instanceof JsonArray overrides) {
                    String self = assetPath.substring("assets/".length(), assetPath.indexOf('/', "assets/".length())) + ":" + m.group(1);
                    JsonArray kept = new JsonArray();
                    for (JsonElement o : overrides) {
                        if (o instanceof JsonObject oo && oo.get("model") instanceof JsonPrimitive mp && mp.isString()) {
                            String ref = mp.getAsString().toLowerCase(java.util.Locale.ROOT);
                            String qualified = ref.indexOf(':') < 0 ? self.substring(0, self.indexOf(':') + 1) + ref : ref;
                            if (qualified.equalsIgnoreCase(self)) {
                                changed = true;
                                continue;
                            }
                        }
                        kept.add(o);
                    }
                    if (changed) obj.add("overrides", kept);
                }
                if (changed) return GSON.toJson(root).getBytes(StandardCharsets.UTF_8);
            }
        } catch (RuntimeException e) {
            // malformed JSON stays as it is
        }
        return data;
    }

    /** The JSON text with the brackets still open at its end closed, or null when it is not cut off inside brackets. */
    static String closeTruncated(String text) {
        StringBuilder open = new StringBuilder();
        boolean inString = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (inString) {
                if (c == '\\') i++;
                else if (c == '"') inString = false;
            } else if (c == '"') {
                inString = true;
            } else if (c == '{' || c == '[') {
                open.append(c);
            } else if (c == '}' || c == ']') {
                if (open.length() == 0) return null;
                open.setLength(open.length() - 1);
            }
        }
        if (inString || open.length() == 0) return null;
        StringBuilder out = new StringBuilder(text.stripTrailing());
        if (out.length() > 0 && out.charAt(out.length() - 1) == ',') out.setLength(out.length() - 1);
        for (int i = open.length() - 1; i >= 0; i--) out.append(open.charAt(i) == '{' ? '}' : ']');
        return out.toString();
    }

    /** Key of a converted model json that keeps a parent name no valid id can hold (read by the 1.12.2 runtime's custom model loading). */
    public static final String LEGACY_PARENT = "legacyconnector:legacy_parent";

    /** A model that tints a face of the water texture itself (tintindex) keeps the vanilla grey one: the pre-tinted copy would tint twice. */
    private static void keepTintedWater(JsonElement root) {
        if (!(root instanceof JsonObject model) || !(model.get("textures") instanceof JsonObject textures) || !(model.get("elements") instanceof JsonArray elements)) return;
        for (JsonElement e : elements) {
            if (!(e instanceof JsonObject element) || !(element.get("faces") instanceof JsonObject faces)) continue;
            for (var f : faces.entrySet()) {
                if (!(f.getValue() instanceof JsonObject face) || !face.has("tintindex") || !(face.get("texture") instanceof JsonPrimitive tex)) continue;
                String ref = tex.getAsString();
                if (!ref.startsWith("#")) continue;
                if (textures.get(ref.substring(1)) instanceof JsonPrimitive p && p.isString() && p.getAsString().startsWith("legacyconnector:block/water_")
                        && p.getAsString().endsWith("_legacy")) {
                    textures.addProperty(ref.substring(1), "minecraft:" + p.getAsString().substring("legacyconnector:".length(), p.getAsString().length() - "_legacy".length()));
                }
            }
        }
    }

    /** Key of a blockstate variant that keeps a model name no valid id can hold, as the file has it (read by the 1.12.2 runtime for the mods' model loaders). */
    public static final String LEGACY_MODEL = "legacyconnector:legacy_model";

    private static final java.util.regex.Pattern ODD_MODEL_NAME = java.util.regex.Pattern.compile("\"model\"\\s*:\\s*\"[^\"#]*[^\"#A-Za-z0-9/._:-]");

    /**
     * A blockstate file may name a model of the mod's own loader with characters no modern id has ("mod:_pipes.con(3)": a function of a script and its
     * argument). The name is made a valid id like any other, for it may also be a plain file; the original goes beside it, for only the loader can read it.
     */
    static byte[] keepLoaderNames(byte[] data) {
        String text = new String(data, java.nio.charset.StandardCharsets.UTF_8);
        if (!ODD_MODEL_NAME.matcher(text).find()) return data;
        try {
            JsonElement root = firstValue(text);
            keepLoaderNames(root);
            return root.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
        } catch (RuntimeException e) {
            return data; // not readable here: the next step deals with it
        }
    }

    private static void keepLoaderNames(JsonElement element) {
        if (element instanceof JsonArray arr) {
            for (JsonElement e : arr) keepLoaderNames(e);
        } else if (element instanceof JsonObject obj) {
            for (var e : obj.entrySet()) keepLoaderNames(e.getValue());
            if (obj.get("model") instanceof JsonPrimitive p && p.isString()) {
                String raw = p.getAsString();
                int suffix = raw.indexOf('#');
                String name = suffix > 0 ? raw.substring(0, suffix) : raw;
                if (name.indexOf(':') == name.lastIndexOf(':') && !normalizeRef(name).equals(name.toLowerCase(Locale.ROOT))) obj.addProperty(LEGACY_MODEL, raw);
            }
        }
    }

    private static void fixRefs(JsonElement element, String key) {
        if (element instanceof JsonObject obj) {
            // item override predicates name properties ("bodyModel"): modern ids take lower case only (the runtime registers them lower-cased)
            if ("overrides".equals(key) || obj.has("predicate")) {
                var predicate = obj.get("predicate");
                if (predicate instanceof JsonObject p) {
                    JsonObject fixed = new JsonObject();
                    for (var pe : p.entrySet()) fixed.add(normalizeRef(pe.getKey()), pe.getValue());
                    obj.add("predicate", fixed);
                }
            }
            String legacyParent = null;
            for (var e : obj.entrySet()) {
                if (e.getValue() instanceof JsonPrimitive p && p.isString() && isRefKey(e.getKey(), key)) {
                    String fixed = normalizeRef(p.getAsString());
                    // "mod:oakbranch#thick": the part after '#' tells the mod's own model loaders that the model is theirs (they test the end of
                    // the name), so it stays; the runtime takes it off again where no loader claims the model
                    // and so does a name with a second ':' ("loader_domain:kind:othermod:block/x.obj"), which only a loader can read
                    if (e.getKey().equals("model")) {
                        String raw = p.getAsString().toLowerCase(Locale.ROOT);
                        int suffix = raw.indexOf('#');
                        if (raw.indexOf(':') != raw.lastIndexOf(':')) fixed = raw;
                        else if (suffix > 0) fixed = normalizeRef(raw.substring(0, suffix)) + raw.substring(suffix);
                    }
                    // a parent that is no valid id names a model of the mod's own model loader (The Betweenlands'
                    // "item/internal/x$from_item(mod:x)"): the original name is kept for the runtime, which asks the loaders for it
                    if (e.getKey().equals("parent") && !fixed.equals(p.getAsString().toLowerCase(Locale.ROOT))) legacyParent = p.getAsString();
                    if ("textures".equals(key)) fixed = vanillaTexture(fixed);
                    else if (e.getKey().equals("parent")) fixed = vanillaModel(fixed);
                    e.setValue(new JsonPrimitive(fixed));
                } else {
                    fixRefs(e.getValue(), e.getKey());
                }
            }
            if (legacyParent != null) obj.addProperty(LEGACY_PARENT, legacyParent);
        } else if (element instanceof JsonArray arr) {
            for (JsonElement e : arr) fixRefs(e, key);
        }
    }

    private static boolean isRefKey(String key, String parentKey) {
        // a model's "parent" is a top-level key; deeper ones belong to mod formats stored under models/ (Bedrock geometry JSON, HuajiAge's stand
        // models: "parent" names a bone, which must keep its case to match the bone's "name")
        if (key.equals("parent")) return parentKey == null;
        return key.equals("model") || "textures".equals(parentKey);
    }

    /**
     * Vanilla models renamed after 1.12 (parents of mod models). The texture slots of the new models are the ones of the old (wall, texture, pane,
     * edge, top, bottom, torch, cross), so a rename is enough; the vine_* models no longer exist and are generated ({@link #vineModel}).
     */
    private static final Map<String, String> MODEL_RENAMES = Map.ofEntries(
            Map.entry("block/stone_pressure_plate_up", "block/stone_pressure_plate"),
            Map.entry("block/wooden_pressure_plate_up", "block/oak_pressure_plate"),
            Map.entry("block/wooden_pressure_plate_down", "block/oak_pressure_plate_down"),
            Map.entry("block/light_pressure_plate_up", "block/light_weighted_pressure_plate"),
            Map.entry("block/light_pressure_plate_down", "block/light_weighted_pressure_plate_down"),
            Map.entry("block/heavy_pressure_plate_up", "block/heavy_weighted_pressure_plate"),
            Map.entry("block/heavy_pressure_plate_down", "block/heavy_weighted_pressure_plate_down"),
            Map.entry("block/half_slab", "block/slab"),
            Map.entry("block/upper_slab", "block/slab_top"),
            Map.entry("block/grass_path", "block/dirt_path"),
            Map.entry("block/door_bottom", "block/door_bottom_left"),
            Map.entry("block/door_top", "block/door_top_left"),
            Map.entry("block/door_bottom_rh", "block/door_bottom_right"),
            Map.entry("block/door_top_rh", "block/door_top_right"),
            Map.entry("block/slime", "block/slime_block"),
            Map.entry("block/grass", "block/grass_block"),
            // names both versions have for different things
            Map.entry("block/pumpkin", "block/carved_pumpkin"), Map.entry("item/pumpkin", "item/carved_pumpkin"),
            Map.entry("block/stone_stairs", "block/cobblestone_stairs"), Map.entry("item/stone_stairs", "item/cobblestone_stairs"),
            Map.entry("item/stone_slab", "item/smooth_stone_slab"), Map.entry("item/nether_brick", "item/nether_bricks"),
            Map.entry("item/smooth_sandstone", "item/cut_sandstone"), Map.entry("item/smooth_red_sandstone", "item/cut_red_sandstone"),
            Map.entry("item/tall_grass", "item/short_grass"), Map.entry("item/melon", "item/melon_slice"), Map.entry("item/grass", "item/grass_block"),
            Map.entry("block/wall_post", "block/template_wall_post"),
            Map.entry("block/wall_side", "block/template_wall_side"),
            Map.entry("block/fence_gate_closed", "block/template_fence_gate"),
            Map.entry("block/fence_gate_open", "block/template_fence_gate_open"),
            Map.entry("block/wall_gate_closed", "block/template_fence_gate_wall"),
            Map.entry("block/wall_gate_open", "block/template_fence_gate_wall_open"),
            Map.entry("block/pane_post", "block/template_glass_pane_post"),
            Map.entry("block/pane_side", "block/template_glass_pane_side"),
            Map.entry("block/pane_side_alt", "block/template_glass_pane_side_alt"),
            Map.entry("block/pane_noside", "block/template_glass_pane_noside"),
            Map.entry("block/pane_noside_alt", "block/template_glass_pane_noside_alt"),
            Map.entry("block/wooden_trapdoor_top", "block/template_orientable_trapdoor_top"),
            Map.entry("block/wooden_trapdoor_bottom", "block/template_orientable_trapdoor_bottom"),
            Map.entry("block/wooden_trapdoor_open", "block/template_orientable_trapdoor_open"),
            Map.entry("block/trapdoor_top", "block/template_orientable_trapdoor_top"),
            Map.entry("block/trapdoor_bottom", "block/template_orientable_trapdoor_bottom"),
            Map.entry("block/trapdoor_open", "block/template_orientable_trapdoor_open"),
            Map.entry("block/orientable_trapdoor_top", "block/template_orientable_trapdoor_top"),
            Map.entry("block/orientable_trapdoor_bottom", "block/template_orientable_trapdoor_bottom"),
            Map.entry("block/orientable_trapdoor_open", "block/template_orientable_trapdoor_open"),
            Map.entry("block/normal_torch", "block/template_torch"),
            Map.entry("block/normal_torch_wall", "block/template_torch_wall"),
            Map.entry("block/tall_grass", "block/short_grass"),
            // from Retromod's model-parent-renames.tsv (MIT), each target checked against the 1.21.1 client jar
            Map.entry("block/glazed_terracotta", "block/template_glazed_terracotta"),
            Map.entry("block/redstone_side", "block/redstone_dust_side"), Map.entry("block/redstone_side_alt", "block/redstone_dust_side_alt"),
            Map.entry("block/fire_floor", "block/template_fire_floor"), Map.entry("block/fire_side", "block/template_fire_side"),
            Map.entry("block/fire_side_alt", "block/template_fire_side_alt"), Map.entry("block/fire_up", "block/template_fire_up"),
            Map.entry("block/fire_up_alt", "block/template_fire_up_alt"), Map.entry("block/torch_wall", "block/template_torch_wall"),
            // iron doors (EnderIO's dark steel door) and the plain rail (Tinkers' wooden rail); the slots are the same
            Map.entry("block/iron_door_bottom", "block/iron_door_bottom_left"), Map.entry("block/iron_door_top", "block/iron_door_top_left"),
            Map.entry("block/iron_door_bottom_rh", "block/iron_door_bottom_right"), Map.entry("block/iron_door_top_rh", "block/iron_door_top_right"),
            Map.entry("block/normal_rail_flat", "block/rail_flat"), Map.entry("block/normal_rail_curved", "block/rail_curved"),
            Map.entry("block/normal_rail_raised_ne", "block/template_rail_raised_ne"), Map.entry("block/normal_rail_raised_sw", "block/template_rail_raised_sw"),
            // the nether portal's two models (mod portals copy vanilla's blockstate and name them as parents, Cavern)
            Map.entry("block/portal_ns", "block/nether_portal_ns"), Map.entry("block/portal_ew", "block/nether_portal_ew"));

    private static final java.util.regex.Pattern VINE_MODEL = java.util.regex.Pattern.compile("\"minecraft:block/(vine_[a-z0-9_]+)\"");

    /**
     * The 1.12 vine models (a quad of the vine texture 0.8 pixels inside the block per side, plus a ceiling quad for the "u" ones; 1.13 draws the
     * vine from one rotated model instead), as JSON; null for a name that is not one of them. Texture slot "vine".
     */
    static String vineModel(String name) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("vine_([1-4])?(u)?(_opposite)?").matcher(name);
        if (!m.matches() || (m.group(1) == null && m.group(2) == null)) return null;
        int sides = m.group(1) == null ? 0 : Integer.parseInt(m.group(1));
        boolean up = m.group(2) != null;
        // north, east, south, west planes; vine_2_opposite is north and south
        boolean[] on = new boolean[4];
        if (m.group(3) != null) {
            on[0] = on[2] = true;
        } else {
            for (int i = 0; i < sides; i++) on[i] = true;
        }
        String[] planes = {
                "{\"from\":[0,0,0.8],\"to\":[16,16,0.8],\"shade\":false,\"faces\":{\"north\":{\"uv\":[16,0,0,16],\"texture\":\"#vine\",\"tintindex\":0},\"south\":{\"uv\":[0,0,16,16],\"texture\":\"#vine\",\"tintindex\":0}}}",
                "{\"from\":[15.2,0,0],\"to\":[15.2,16,16],\"shade\":false,\"faces\":{\"west\":{\"uv\":[16,0,0,16],\"texture\":\"#vine\",\"tintindex\":0},\"east\":{\"uv\":[0,0,16,16],\"texture\":\"#vine\",\"tintindex\":0}}}",
                "{\"from\":[0,0,15.2],\"to\":[16,16,15.2],\"shade\":false,\"faces\":{\"north\":{\"uv\":[16,0,0,16],\"texture\":\"#vine\",\"tintindex\":0},\"south\":{\"uv\":[0,0,16,16],\"texture\":\"#vine\",\"tintindex\":0}}}",
                "{\"from\":[0.8,0,0],\"to\":[0.8,16,16],\"shade\":false,\"faces\":{\"west\":{\"uv\":[16,0,0,16],\"texture\":\"#vine\",\"tintindex\":0},\"east\":{\"uv\":[0,0,16,16],\"texture\":\"#vine\",\"tintindex\":0}}}"};
        StringBuilder elements = new StringBuilder();
        for (int i = 0; i < 4; i++) {
            if (on[i]) elements.append(elements.length() > 0 ? "," : "").append(planes[i]);
        }
        if (up) {
            elements.append(elements.length() > 0 ? "," : "").append("{\"from\":[0,15.2,0],\"to\":[16,15.2,16],\"shade\":false,\"faces\":{\"up\":{\"uv\":[0,0,16,16],\"texture\":\"#vine\",\"tintindex\":0},\"down\":{\"uv\":[0,0,16,16],\"texture\":\"#vine\",\"tintindex\":0}}}");
        }
        return "{\"ambientocclusion\":false,\"textures\":{\"particle\":\"#vine\",\"vine\":\"minecraft:block/vine\"},\"elements\":[" + elements + "]}";
    }

    private static String vanillaModel(String ref) {
        int colon = ref.indexOf(':');
        String ns = colon < 0 ? "minecraft" : ref.substring(0, colon);
        if (!ns.equals("minecraft")) return ref;
        String path = colon < 0 ? ref : ref.substring(colon + 1);
        String renamed = MODEL_RENAMES.get(path);
        if (renamed == null && path.startsWith("block/") && vineModel(path.substring(6)) != null) renamed = path; // generated by addVineModels
        // always with the namespace: a mod that ships its own block/slab_top.json (SRParasites) must not see the renamed parent as itself
        return renamed == null ? ref : "minecraft:" + renamed;
    }

    private static String vanillaTexture(String ref) {
        if (ref.startsWith("#")) return ref;
        int colon = ref.indexOf(':');
        String ns = colon < 0 ? "minecraft" : ref.substring(0, colon);
        if (!ns.equals("minecraft")) return ref;
        String path = colon < 0 ? ref : ref.substring(colon + 1);
        path = VanillaTextureRenames.modern(path);
        // 1.13 made the water textures grey and tints them in code; a legacy model that names them untinted means the 1.12 blue, which the
        // runtime writes pre-tinted (ModernizedTextures.waterCopies)
        if (path.equals("block/water_still") || path.equals("block/water_flow") || path.equals("block/water_overlay")) return "legacyconnector:" + path + "_legacy";
        return colon < 0 ? path : "minecraft:" + path;
    }

    private static String normalizeRef(String ref) {
        if (ref.startsWith("#")) return ref; // texture variable
        int colon = ref.indexOf(':');
        if (colon < 0) return normalizePath(ref);
        return normalizePath(ref.substring(0, colon)) + ":" + normalizePath(ref.substring(colon + 1));
    }
}
