package org.kylebeep.legacyconnector.core.pack;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import org.kylebeep.legacyconnector.core.LegacyConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client side of {@link TextureModernizer}: the textures of the translated legacy jars that copy old vanilla art are written
 * to the generated pack (which sits above the mods) in their modern form. A late contributor, so the ore textures
 * {@code OreBackgrounds} rewrote, and anything else generated for the same file, win. Which textures of a jar match is
 * remembered in {@code .legacyconnector/texture-cache} (keyed by the jar's textures, the fingerprint
 * table and the matching code), so later starts, also after an update of the layer, only read the matching textures. Disable with {@code modernizeTextures = false}.
 */
public final class ModernizedTextures {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Textures");
    /** Per translated jar: its classification (survives pack reloads). */
    private static final Map<Path, List<TextureModernizer.Hit>> SCANNED = new ConcurrentHashMap<>();
    /** Generated textures by pack path (a reload, F3+T, writes them again without recomputing). */
    private static final Map<String, byte[]> MADE = new ConcurrentHashMap<>();
    private static volatile boolean logged;

    private ModernizedTextures() {}

    public static void register() {
        GeneratedPack.addLateContributor((type, out) -> {
            if (type == PackType.CLIENT_RESOURCES && LegacyConfig.modernizeTexturesEnabled()) contribute(out);
            if (type == PackType.CLIENT_RESOURCES) waterCopies(out);
        });
    }

    /**
     * The vanilla water textures multiplied by the default water colour (0x3F76E4): what legacy models mean by {@code blocks/water_still} (1.13
     * made the textures grey and tints them in code); the loader points untinted references at these copies. Animation data is kept.
     */
    private static void waterCopies(Map<String, Supplier<byte[]>> out) {
        for (String name : new String[] {"water_still", "water_flow", "water_overlay"}) {
            String target = "assets/legacyconnector/textures/block/" + name + "_legacy.png";
            if (out.containsKey(target)) continue;
            byte[] png = vanillaTexture("block/" + name);
            if (png == null) continue;
            try {
                byte[] made = WaterTint.tint(png);
                out.put(target, () -> made);
                byte[] mcmeta = vanillaResource("textures/block/" + name + ".png.mcmeta");
                if (mcmeta != null) out.put(target + ".mcmeta", () -> mcmeta);
            } catch (IOException | RuntimeException e) {
                LOG.debug("Could not tint {}", name, e);
            }
        }
    }

    private static void contribute(Map<String, Supplier<byte[]>> out) {
        TextureModernizer modernizer = TextureModernizer.get();
        // vanilla textures are read by several threads at once (a missing one is simply not stored)
        Map<String, byte[]> vanilla = new ConcurrentHashMap<>();
        java.util.function.Function<String, byte[]> modern = name -> vanilla.computeIfAbsent(name, ModernizedTextures::vanillaTexture);
        List<String> summary = new ArrayList<>();
        int[] all = {0, 0};
        List<net.neoforged.neoforgespi.language.IModFileInfo> files = new ArrayList<>();
        for (var file : ModList.get().getModFiles()) {
            Path jar = file.getFile().getFilePath();
            if (isTranslated(jar) && !modernArt(file)) files.add(file);
        }
        // every jar at once (each one's textures in parallel too), in the texture pool: one jar after the other on the reload thread was
        // the longest single-threaded stretch of a big pack's resource reload
        TextureModernizer.inPool(() -> {
            files.parallelStream().forEach(file -> {
                Path jar = file.getFile().getFilePath();
                boolean oresElsewhere = !modernizesOres(file);
                SCANNED.computeIfAbsent(jar, j -> scan(modernizer, j, oresElsewhere));
            });
            return null;
        });
        for (var file : files) {
            Path jar = file.getFile().getFilePath();
            List<TextureModernizer.Hit> hits = SCANNED.getOrDefault(jar, List.of());
            if (hits.isEmpty()) continue;
            int exact = 0, base = 0;
            try (ZipFile zip = org.kylebeep.legacyconnector.core.TranslatedJars.open(jar)) {
                // the modernised textures of this jar, made in parallel; added to the pack below in the jar's order
                List<TextureModernizer.Hit> wanted = new ArrayList<>();
                for (TextureModernizer.Hit hit : hits) {
                    if (out.containsKey(hit.path())) continue; // generated by someone else (ore backgrounds)
                    if (hit.kind() == TextureModernizer.Kind.BASE && keptLegacy(hit)) continue;
                    wanted.add(hit);
                }
                TextureModernizer.inPool(() -> {
                    wanted.parallelStream().filter(hit -> !MADE.containsKey(hit.path())).forEach(hit -> {
                        ZipEntry entry = zip.getEntry(hit.path());
                        if (entry == null) return;
                        try (InputStream in = zip.getInputStream(entry)) {
                            byte[] made = modernizer.apply(hit, in.readAllBytes(), modern);
                            if (made != null) MADE.put(hit.path(), made);
                        } catch (IOException | RuntimeException e) {
                            // keep the mod's texture
                        }
                    });
                    return null;
                });
                for (TextureModernizer.Hit hit : wanted) {
                    byte[] png = MADE.get(hit.path());
                    if (png == null) continue;
                    byte[] made = png;
                    out.put(hit.path(), () -> made);
                    // the pack that provides a texture also provides its animation data
                    ZipEntry meta = zip.getEntry(hit.path() + ".mcmeta");
                    if (meta != null && !out.containsKey(hit.path() + ".mcmeta")) {
                        try (InputStream in = zip.getInputStream(meta)) {
                            byte[] mcmeta = in.readAllBytes();
                            out.put(hit.path() + ".mcmeta", () -> mcmeta);
                        } catch (IOException | RuntimeException e) {
                            // the animation then plays from the first frame only
                        }
                    }
                    if (hit.kind() == TextureModernizer.Kind.EXACT) exact++;
                    else base++;
                }
            } catch (IOException | RuntimeException e) {
                LOG.debug("Could not read {}", jar, e);
            }
            if (exact + base == 0) continue;
            all[0] += exact;
            all[1] += base;
            String mods = file.getMods().isEmpty() ? jar.getFileName().toString()
                    : String.join(", ", file.getMods().stream().map(m -> m.getModId()).toList());
            summary.add(mods + ": modernized " + (exact + base) + " textures (" + exact + " exact copies, " + base + " backgrounds)");
        }
        List<TextureModernizer.Hit> generated = modernizer.modernizeGenerated(out, modern);
        if (!generated.isEmpty()) {
            int exact = (int) generated.stream().filter(h -> h.kind() == TextureModernizer.Kind.EXACT).count();
            all[0] += exact;
            all[1] += generated.size() - exact;
            summary.add("b1.7.3 sprites: modernized " + generated.size() + " textures (" + exact + " exact copies, " + (generated.size() - exact) + " backgrounds)");
        }
        if (!logged) {
            logged = true;
            for (String line : summary) LOG.info(line);
            LOG.info("Old vanilla art in legacy textures: {} exact copies and {} backgrounds replaced by the modern textures (modernizeTextures = false keeps them)",
                    all[0], all[1]);
        }
    }

    /**
     * Whether every mod of the jar is from Minecraft 1.14 or later. 1.14 replaced all of vanilla's textures, and those are the ones 1.21 still
     * has, so a copy of vanilla art in such a mod already is the modern texture: the scan would change nothing (it decoded every texture of
     * every 1.20.1 jar of a big pack for that).
     */
    static boolean modernArt(net.neoforged.neoforgespi.language.IModFileInfo file) {
        // jars translated in place (1.16.5 to 1.20.1, hosted by the 1.20.1 pipeline) keep their own @Mod and have no LegacyMods record:
        // their manifest names the version they were translated as
        try {
            var manifest = file.getFile().getSecureJar().moduleDataProvider().getManifest();
            String translatedAs = manifest == null ? null : manifest.getMainAttributes().getValue("LegacyConnector-Legacy-Version");
            if (modernArt(translatedAs)) return true;
        } catch (RuntimeException | LinkageError e) {
            // the mods' records below
        }
        if (file.getMods().isEmpty()) return false;
        for (var info : file.getMods()) {
            var record = org.kylebeep.legacyconnector.core.LegacyMods.find(info.getModId());
            if (record == null || !modernArt(record.version)) return false;
        }
        return true;
    }

    /** Whether a Minecraft version ({@code 1.20.1}) is 1.14 or later. */
    static boolean modernArt(String version) {
        if (version == null) return false;
        String[] p = version.split("\\.");
        try {
            return p.length >= 2 && (Integer.parseInt(p[0]) > 1 || Integer.parseInt(p[0]) == 1 && Integer.parseInt(p[1]) >= 14);
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** The translated legacy jars ({@code .legacyconnector/cache/<name>-<hash>.jar}), not the runtime or the synthesized API. */
    public static boolean isTranslated(Path jar) {
        if (jar == null || jar.getParent() == null || jar.getParent().getParent() == null) return false;
        String name = jar.getFileName().toString();
        return jar.getParent().getFileName().toString().equals("cache") && jar.getParent().getParent().getFileName().toString().equals(".legacyconnector")
                && name.endsWith(".jar") && !name.startsWith("legacyconnector-") && Files.isRegularFile(jar);
    }

    /**
     * Whether the ore textures of this jar are matched by the modernizer: those of 1.12.2 mods are (nothing else rewrites their host rock,
     * unless {@code oreBackgrounds.enabled = false} keeps it); the 1.7.10 family's ore textures belong to {@code OreBackgrounds}.
     */
    static boolean modernizesOres(net.neoforged.neoforgespi.language.IModFileInfo file) {
        if (!LegacyConfig.oreBackgroundsEnabled() || org.kylebeep.legacyconnector.core.flags.Flags.KEEP_LEGACY_ORE_BACKGROUNDS.on()) return false;
        if (file.getMods().isEmpty()) return false;
        for (var info : file.getMods()) {
            var record = org.kylebeep.legacyconnector.core.LegacyMods.find(info.getModId());
            if (record == null || !"1.12.2".equals(record.version)) return false;
        }
        return true;
    }

    /** An ore texture on a host rock that {@code oreBackgrounds.<host> = legacy} keeps old (only ores are asked: other textures have no such setting). */
    private static boolean keptLegacy(TextureModernizer.Hit hit) {
        String stem = hit.path().substring(hit.path().lastIndexOf('/') + 1);
        if (!org.kylebeep.legacyconnector.v1_7_10.client.OreBackgrounds.isOreName(stem.substring(0, stem.length() - 4))) return false;
        if (!LegacyConfig.oreBackgroundsEnabled() || org.kylebeep.legacyconnector.core.flags.Flags.KEEP_LEGACY_ORE_BACKGROUNDS.on()) return true;
        String key = switch (hit.modern()) {
            case "block/stone" -> "stone";
            case "block/netherrack" -> "netherrack";
            case "block/end_stone" -> "endStone";
            default -> null;
        };
        return key != null && LegacyConfig.oreBackground(key, key) == null;
    }

    private static List<TextureModernizer.Hit> scan(TextureModernizer modernizer, Path jar, boolean skipOres) {
        try (ZipFile zip = org.kylebeep.legacyconnector.core.TranslatedJars.open(jar)) {
            String key = scanKey(modernizer, zip, skipOres);
            Path cache = null;
            if (key != null) {
                try {
                    cache = FMLPaths.GAMEDIR.get().resolve(".legacyconnector").resolve("texture-cache").resolve(key + ".txt");
                    List<TextureModernizer.Hit> kept = readHits(cache);
                    if (kept != null) return kept;
                } catch (RuntimeException e) {
                    // scan again
                }
            }
            List<TextureModernizer.Hit> hits = modernizer.scan(zip, skipOres);
            if (cache != null) writeHits(cache, hits);
            return hits;
        } catch (IOException | RuntimeException e) {
            return List.of();
        }
    }

    /**
     * What a jar's classification depends on: the textures looked at (name, size and checksum from the archive's directory), the fingerprint
     * table and the code of the matching. Not the jar file itself: a new build of the layer translates every jar again, and the same
     * textures were then decoded again in the first launch after every update. Null when an entry has no checksum or the code cannot be read.
     */
    static String scanKey(TextureModernizer modernizer, ZipFile zip, boolean skipOres) {
        String rules = rules();
        if (rules == null) return null;
        try {
            Map<String, String> textures = new java.util.TreeMap<>();
            for (var e = zip.entries(); e.hasMoreElements(); ) {
                ZipEntry entry = e.nextElement();
                if (!TextureModernizer.candidate(entry.getName(), java.util.Set.of())) continue;
                if (entry.getCrc() < 0 || entry.getSize() < 0) return null;
                textures.put(entry.getName(), entry.getSize() + " " + entry.getCrc());
            }
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update(("3|" + modernizer.key() + "|" + rules + "|" + skipOres + "\n").getBytes(StandardCharsets.UTF_8));
            textures.forEach((name, content) -> md.update((name + "\t" + content + "\n").getBytes(StandardCharsets.UTF_8)));
            return java.util.HexFormat.of().formatHex(md.digest()).substring(0, 32);
        } catch (java.security.NoSuchAlgorithmException e) {
            return null;
        }
    }

    private static volatile String rules;

    /** Digest of the classes that decide what a texture is ({@code TextureModernizer.classify} and the ore names it asks for). */
    private static String rules() {
        String r = rules;
        if (r != null) return r;
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            for (Class<?> c : List.of(TextureModernizer.class, org.kylebeep.legacyconnector.v1_7_10.client.OreBackgrounds.class)) {
                try (InputStream in = c.getResourceAsStream(c.getSimpleName() + ".class")) {
                    if (in == null) return null;
                    md.update(in.readAllBytes());
                }
            }
            return rules = java.util.HexFormat.of().formatHex(md.digest());
        } catch (IOException | java.security.NoSuchAlgorithmException e) {
            return null;
        }
    }

    /** The kept classification, null when there is none or the file is not whole. */
    static List<TextureModernizer.Hit> readHits(Path cache) {
        if (!Files.isRegularFile(cache)) return null;
        try {
            List<String> lines = Files.readAllLines(cache, StandardCharsets.UTF_8);
            if (lines.isEmpty() || !lines.get(0).equals("hits " + (lines.size() - 1))) return null;
            List<TextureModernizer.Hit> hits = new ArrayList<>();
            for (String line : lines.subList(1, lines.size())) {
                String[] p = line.split("\t");
                if (p.length < 3) return null;
                hits.add(new TextureModernizer.Hit(p[1], TextureModernizer.Kind.valueOf(p[0]), p[2], p.length > 3 ? p[3] : null));
            }
            return hits;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    static void writeHits(Path cache, List<TextureModernizer.Hit> hits) {
        StringBuilder text = new StringBuilder("hits " + hits.size() + "\n");
        for (TextureModernizer.Hit h : hits) {
            text.append(h.kind()).append('\t').append(h.path()).append('\t').append(h.modern());
            if (h.base() != null) text.append('\t').append(h.base());
            text.append('\n');
        }
        try {
            Files.createDirectories(cache.getParent());
            Path tmp = Files.createTempFile(cache.getParent(), "scan", ".tmp");
            try {
                Files.writeString(tmp, text);
                Files.move(tmp, cache, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(tmp);
            }
        } catch (IOException e) {
            // classified again next start
        }
    }

    /** A texture of the vanilla pack ({@code block/stone}), not of resource packs: the fingerprints are vanilla's. */
    private static byte[] vanillaTexture(String name) {
        return vanillaResource("textures/" + name + ".png");
    }

    private static byte[] vanillaResource(String path) {
        try {
            var id = Identifier.fromNamespaceAndPath("minecraft", path);
            var resource = net.minecraft.client.Minecraft.getInstance().getVanillaPackResources().getResource(PackType.CLIENT_RESOURCES, id);
            if (resource == null) return null;
            try (InputStream in = resource.get()) {
                return in.readAllBytes();
            }
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }
}
