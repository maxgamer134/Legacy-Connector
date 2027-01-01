package org.kylebeep.legacyconnector.compat.jdk;

import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.CodeSource;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.jar.JarFile;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.kylebeep.legacyconnector.v1_12_2.UnitIds1122;

/**
 * Resource URLs as legacy mods expect them. Mod jars are served through NeoForge's union file system
 * ({@code union:/path/mod.jar%23123!/assets/x}); 1.7.10 mods check for the {@code jar:}/{@code file:} protocols to list
 * their own files or find their jar, and give up on anything else. Union URLs become the equivalent
 * {@code jar:file:} URL; both read the same bytes. A class's code source location is the {@code jar:file:...!/} URL FML's
 * class loaders gave (see {@link #getLocation}); the layer's own code reads the jar file through {@link #fileLocation}.
 */
public final class ResourceCompat {
    private static final Pattern UNION = Pattern.compile("^union:(.*?)(?:%23\\d+)?!(/.*)?$");

    private static final StackWalker CALLER = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);

    private ResourceCompat() {}

    /**
     * Whether a class is of a 1.12.2 mod or library. Asked only for a file named after a 1.12.2 mod that runs next to its newer copy: the file of that name
     * is the newer copy's, the 1.12.2 one is under the unit id ({@link UnitIds1122}).
     */
    private static boolean of1122(Class<?> cls) {
        CodeSource source = cls.getProtectionDomain().getCodeSource();
        var mod = source == null || source.getLocation() == null ? null : recordOf(fileLocation(source));
        return mod != null && "1.12.2".equals(mod.version);
    }

    public static URL getResource(Class<?> cls, String name) {
        if (unnamable(name)) return null;
        String unit = UnitIds1122.ownPath(name);
        if (unit != name && of1122(cls)) {
            URL own = getResource(cls, unit);
            if (own != null) return own;
        }
        URL url = cls.getClassLoader() == null ? null : original(cls.getClassLoader(), loaderPath(cls, name));
        if (url == null) url = cls.getResource(name);
        if (url == null) {
            String lower = lowerAssets(name);
            if (lower != null) url = cls.getResource(lower);
        }
        // Legacy mods shared one class loader: a library class could read a resource of any other mod's jar.
        if (url == null && cls.getClassLoader() != null) url = fromLoader(cls, name, false);
        return url == null ? gameUrl(loaderPath(cls, name)) : oldFont(loaderPath(cls, name), legacy(url));
    }

    public static URL getResource(ClassLoader loader, String name) {
        if (unnamable(name)) return null;
        String unit = UnitIds1122.ownPath(name);
        if (unit != name && of1122(CALLER.getCallerClass())) {
            URL own = getResource(loader, unit);
            if (own != null) return own;
        }
        URL url = original(loader, name);
        if (url == null) url = loader.getResource(name);
        if (url == null) {
            String lower = lowerAssets(name);
            if (lower != null) url = loader.getResource(lower);
        }
        return url == null ? gameUrl(name) : oldFont(name, legacy(url));
    }

    public static java.io.InputStream getResourceAsStream(Class<?> cls, String name) {
        if (unnamable(name)) return null;
        String unit = UnitIds1122.ownPath(name);
        if (unit != name && of1122(cls)) {
            java.io.InputStream own = getResourceAsStream(cls, unit);
            if (own != null) return own;
        }
        java.io.InputStream in = cls.getClassLoader() == null ? null : originalStream(cls.getClassLoader(), loaderPath(cls, name));
        if (in == null) in = cls.getResourceAsStream(name);
        if (in == null) {
            String lower = lowerAssets(name);
            if (lower != null) in = cls.getResourceAsStream(lower);
        }
        if (in == null && cls.getClassLoader() != null) in = fromLoader(cls, name);
        if (in != null) return oldFont(loaderPath(cls, name), in);
        in = gameFile(loaderPath(cls, name));
        if (in == null) in = betaVanilla(cls, name);
        if (in == null && name.startsWith("/") && cls.getClassLoader() != null) in = vanillaFile(cls.getClassLoader(), name);
        return in;
    }

    private static final String GAME_ASSETS = "assets/minecraft/";
    /** Root files of minecraft.jar up to 1.5.2 with another place now, or (same name) made by {@link ClientFiles#read}. */
    private static final java.util.Map<String, String> OLD_ROOT_FILES = java.util.Map.of(
            "title/splashes.txt", "texts/splashes.txt",
            "title/win.txt", "texts/end.txt",
            "gui/unknown_pack.png", "textures/misc/unknown_pack.png",
            "terrain.png", "terrain.png",
            "gui/items.png", "gui/items.png",
            "font.txt", "font.txt",
            "pack.png", "pack.png",
            "lang/en_US.lang", "lang/en_US.lang");

    /**
     * {@code /font.txt} (up to 1.5.2): the characters chat and signs allowed, sixteen to a line in the order of the tiles of {@code /font/default.png}
     * from the third row on; readers skip lines that start with {@code #}.
     */
    static final String FONT_TXT = String.join("\n",
            " !\"#$%&'()*+,-./", "0123456789:;<=>?", "@ABCDEFGHIJKLMNO", "PQRSTUVWXYZ[\\]^_", "'abcdefghijklmno", "pqrstuvwxyz{|}~\u2302",
            "\u00c7\u00fc\u00e9\u00e2\u00e4\u00e0\u00e5\u00e7\u00ea\u00eb\u00e8\u00ef\u00ee\u00ec\u00c4\u00c5",
            "\u00c9\u00e6\u00c6\u00f4\u00f6\u00f2\u00fb\u00f9\u00ff\u00d6\u00dc\u00f8\u00a3\u00d8\u00d7\u0192",
            "\u00e1\u00ed\u00f3\u00fa\u00f1\u00d1\u00aa\u00ba\u00bf\u00ae\u00ac\u00bd\u00bc\u00a1\u00ab\u00bb", "");

    private static final Pattern OLD_GLYPH_PAGE = Pattern.compile("font/glyph_([0-9A-Fa-f]{2})\\.png");

    /**
     * The place below {@code assets/minecraft/} (1.7.10's layout) of a file of the game that a mod names by its class path, or null when the name is
     * none of the game's. Up to 1.5.2 the files lay at the root of minecraft.jar ({@code font/default.png}, {@code font/glyph_sizes.bin},
     * {@code font/glyph_1F.png}, {@code gui/items.png}), from 1.6 on under {@code assets/minecraft/}.
     */
    static String gamePath(String path) {
        if (path == null) return null;
        String bare = path.startsWith("/") ? path.substring(1) : path;
        if (bare.startsWith(GAME_ASSETS)) return bare.length() == GAME_ASSETS.length() || bare.endsWith("/") ? null : bare.substring(GAME_ASSETS.length());
        if (bare.equals("font/glyph_sizes.bin")) return bare;
        String moved = OLD_ROOT_FILES.get(bare);
        if (moved != null) return moved;
        Matcher page = OLD_GLYPH_PAGE.matcher(bare);
        if (page.matches()) return "textures/font/unicode_page_" + page.group(1).toLowerCase(java.util.Locale.ROOT) + ".png";
        if (!bare.endsWith(".png")) return null;
        try {
            var loc = org.kylebeep.legacyconnector.v1_6_4.bridge.Textures152.location("/" + bare);
            return loc == null || !loc.getResourceDomain().equals("minecraft") || loc.getResourcePath().startsWith("/") ? null : loc.getResourcePath();
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /**
     * A file of the old game that is not on the class path under the name asked for: the layer has it at its modern place, or rebuilds it (the unicode
     * glyph sizes and pages, which 1.21 no longer ships). A mod's copy of the 1.4.7 font renderer read {@code /font/glyph_sizes.bin} and got null (#721).
     * Client only, as the files were.
     */
    private static byte[] gameBytes(String path) {
        String game = gamePath(path);
        if (game == null || net.neoforged.fml.loading.FMLEnvironment.dist != net.neoforged.api.distmarker.Dist.CLIENT) return null;
        try {
            return ClientFiles.read(game);
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** Apart, so that a server never links the client class. */
    private static final class ClientFiles {
        static byte[] read(String game) {
            return switch (game) {
                case "font.txt" -> FONT_TXT.getBytes(java.nio.charset.StandardCharsets.UTF_8);
                case "terrain.png", "gui/items.png" -> SHEETS.computeIfAbsent(game, g -> java.util.Optional.ofNullable(
                        org.kylebeep.legacyconnector.v1_6_4.bridge.SpriteSheets147.vanillaSheet(g.equals("terrain.png"), ClientFiles::vanilla))).orElse(null);
                case "pack.png" -> packIcon();
                // the sheets 1.20.2 cut into sprites: mods read them as files too (a check box drawn from its own copy of widgets.png)
                case "textures/gui/widgets.png" -> guiSheet(true);
                case "textures/gui/icons.png" -> guiSheet(false);
                case "lang/en_US.lang" -> {
                    var lang = net.minecraft.locale.Language.getInstance();
                    yield org.kylebeep.legacyconnector.core.VanillaLangKeys.file(lang::has, k -> lang.getOrDefault(k, k))
                            .getBytes(java.nio.charset.StandardCharsets.UTF_8);
                }
                default -> vanilla(game);
            };
        }

        private static final java.util.Map<String, java.util.Optional<byte[]>> SHEETS = new java.util.concurrent.ConcurrentHashMap<>();

        private static byte[] guiSheet(boolean widgets) {
            com.mojang.blaze3d.platform.NativeImage sheet;
            if (widgets) {
                sheet = org.kylebeep.legacyconnector.v1_7_10.client.LegacyWidgets.compose();
            } else {
                sheet = org.kylebeep.legacyconnector.v1_7_10.client.LegacyIcons.compose();
                if (sheet == null) return null;
            }
            try (sheet) {
                return sheet.asByteArray();
            } catch (IOException e) {
                return null;
            }
        }

        private static byte[] vanilla(String game) {
            return org.kylebeep.legacyconnector.v1_7_10.client.LegacySprites.ModResources.vanilla(game);
        }

        /** The icon of the game's own resource pack, at the root of the client jar in every version. */
        private static byte[] packIcon() {
            var icon = net.minecraft.client.Minecraft.getInstance().getVanillaPackResources().getRootResource("pack.png");
            if (icon == null) return null;
            try (java.io.InputStream in = icon.get()) {
                return in.readAllBytes();
            } catch (IOException e) {
                return null;
            }
        }

        static byte[] fontPixels(String game, byte[] png) {
            return org.kylebeep.legacyconnector.v1_7_10.client.LegacySprites.ModResources.legacyFontPixels("minecraft", game, png);
        }
    }

    /** Whether the path is a font image of the game, which lies on the class path under its 1.6 to 1.12 name but has other clear pixels now. */
    static boolean isGameFont(String path) {
        if (path == null) return false;
        String bare = path.startsWith("/") ? path.substring(1) : path;
        return bare.startsWith(GAME_ASSETS + "textures/font/") && bare.endsWith(".png");
    }

    /**
     * A font image found on the class path, with the clear pixels it had: they were black, today's are clear white, and a copy of the old font renderer that
     * measures glyphs by colour finds every one full width. {@link #gameBytes} does the same for the files the class path lacks.
     */
    private static java.io.InputStream oldFont(String path, java.io.InputStream found) {
        if (!isGameFont(path) || net.neoforged.fml.loading.FMLEnvironment.dist != net.neoforged.api.distmarker.Dist.CLIENT) return found;
        byte[] png;
        try (found) {
            png = found.readAllBytes();
        } catch (IOException e) {
            return null;
        }
        try {
            png = ClientFiles.fontPixels(gamePath(path), png);
        } catch (RuntimeException | LinkageError e) {
            // as the file is
        }
        return new java.io.ByteArrayInputStream(png);
    }

    private static URL oldFont(String path, URL found) {
        if (!isGameFont(path) || net.neoforged.fml.loading.FMLEnvironment.dist != net.neoforged.api.distmarker.Dist.CLIENT) return found;
        try (java.io.InputStream in = found.openStream()) {
            byte[] png = in.readAllBytes(), old = ClientFiles.fontPixels(gamePath(path), png);
            return java.util.Arrays.equals(png, old) ? found : bytesUrl(path, old);
        } catch (IOException | RuntimeException | LinkageError e) {
            return found;
        }
    }

    private static java.io.InputStream gameFile(String path) {
        byte[] bytes = gameBytes(path);
        return bytes == null ? null : new java.io.ByteArrayInputStream(bytes);
    }

    private static URL gameUrl(String path) {
        byte[] bytes = gameBytes(path);
        return bytes == null ? null : bytesUrl(path, bytes);
    }

    /** A URL that opens as these bytes ({@code ImageIO.read(X.class.getResource("/font/default.png"))}). */
    static URL bytesUrl(String path, byte[] bytes) {
        try {
            return new URL(null, "legacyconnector:/" + (path.startsWith("/") ? path.substring(1) : path), new java.net.URLStreamHandler() {
                @Override
                protected java.net.URLConnection openConnection(URL url) {
                    return new java.net.URLConnection(url) {
                        @Override
                        public void connect() {}

                        @Override
                        public int getContentLength() {
                            return bytes.length;
                        }

                        @Override
                        public java.io.InputStream getInputStream() {
                            return new java.io.ByteArrayInputStream(bytes);
                        }
                    };
                }
            });
        } catch (MalformedURLException e) {
            return null;
        }
    }

    /**
     * b1.7.3 mods read the game's own images from minecraft.jar ({@code /font/default.png}, which ComputerCraft's terminal renders with).
     * Those that kept their layout come from the modern game's assets instead (the ASCII font sheet is still a 16x16 glyph grid).
     */
    private static java.io.InputStream betaVanilla(Class<?> cls, String name) {
        String n = cls.getName();
        if (!n.startsWith("legacyconnector.vb1_7_3.") && !n.startsWith("legacyconnector_synth.vb1_7_3.") && !n.startsWith("legacyconnector_b173.")) {
            return null;
        }
        String modern = switch (name.startsWith("/") ? name : "/" + name) {
            case "/font/default.png" -> "assets/minecraft/textures/font/ascii.png";
            default -> null;
        };
        if (modern == null) return null;
        java.io.InputStream in = ResourceCompat.class.getClassLoader().getResourceAsStream(modern);
        if (in == null) in = ClassLoader.getSystemResourceAsStream(modern);
        return in;
    }

    /**
     * Forge 1.5.2 mods read vanilla's own files from the class path ({@code /font/default.png}, {@code /terrain.png}: ComputerCraft's
     * terminal font); they are the game's textures at their modern places.
     */
    private static java.io.InputStream vanillaFile(ClassLoader loader, String name) {
        try {
            if (name.equals("/title/splashes.txt")) return loader.getResourceAsStream("assets/minecraft/texts/splashes.txt");
            var loc = org.kylebeep.legacyconnector.v1_6_4.bridge.Textures152.location(name);
            if (loc == null || !loc.getResourceDomain().equals("minecraft") || loc.getResourcePath().startsWith("/")) return null;
            return loader.getResourceAsStream("assets/minecraft/" + loc.getResourcePath());
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /**
     * Whether the name holds a character no file name may hold ({@code <>"|?*}, control characters). LaunchWrapper's class loader looked
     * such names up in jar URLs and found nothing; the module class loader turns them into paths and throws InvalidPathException on
     * Windows, so they count as absent here (a mod probing for optional scripts by generated names).
     */
    static boolean unnamable(String name) {
        if (name == null) return false;
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c < 32 || c == '<' || c == '>' || c == '"' || c == '|' || c == '?' || c == '*') return true;
        }
        return false;
    }

    /** Class-relative names resolve against the package, absolute ones against the root, then through the whole loader. */
    private static String loaderPath(Class<?> cls, String name) {
        if (name.startsWith("/")) return name.substring(1);
        String pkg = cls.getPackageName();
        return pkg.isEmpty() ? name : pkg.replace('.', '/') + "/" + name;
    }

    private static java.io.InputStream fromLoader(Class<?> cls, String name) {
        String path = loaderPath(cls, name);
        java.io.InputStream in = cls.getClassLoader().getResourceAsStream(path);
        if (in == null) {
            String lower = lowerAssets(path);
            if (lower != null) in = cls.getClassLoader().getResourceAsStream(lower);
        }
        return in;
    }

    private static URL fromLoader(Class<?> cls, String name, boolean unused) {
        String path = loaderPath(cls, name);
        URL url = cls.getClassLoader().getResource(path);
        if (url == null) {
            String lower = lowerAssets(path);
            if (lower != null) url = cls.getClassLoader().getResource(lower);
        }
        return url;
    }

    public static java.io.InputStream getResourceAsStream(ClassLoader loader, String name) {
        if (unnamable(name)) return null;
        String unit = UnitIds1122.ownPath(name);
        if (unit != name && of1122(CALLER.getCallerClass())) {
            java.io.InputStream own = getResourceAsStream(loader, unit);
            if (own != null) return own;
        }
        java.io.InputStream in = originalStream(loader, name);
        if (in == null) in = loader.getResourceAsStream(name);
        if (in == null) {
            String lower = lowerAssets(name);
            if (lower != null) in = loader.getResourceAsStream(lower);
        }
        return in != null ? oldFont(name, in) : gameFile(name);
    }

    /**
     * Where the translated jar keeps the original of a JSON file below {@code models/}, {@code blockstates/} or {@code lang/} that the game cannot read as it is, or
     * null for any other name (the loader's {@code LegacyResourceConverter.RAW_ROOT}): a mod's own data, templates. A mod that reads its files from the
     * class path gets that original first, as through the 1.12.2 resource manager. The jar's own pack.mcmeta and pack.png are kept there too.
     */
    public static String original(String name) {
        String path = name.startsWith("/") ? name.substring(1) : name;
        if (path.equals("pack.mcmeta") || path.equals("pack.png")) return "legacyconnector_raw/" + path;
        if (!name.endsWith(".json")) return null;
        if (!path.startsWith("assets/") || !path.contains("/models/") && !path.contains("/blockstates/") && !path.contains("/lang/")) return null;
        return "legacyconnector_raw/" + org.kylebeep.legacyconnector.core.Ids.normalizePath(path);
    }

    /** Whether the name is that of a picture the loader made a PNG of for the game ({@code LegacyResourceConverter.toPng}). */
    public static boolean otherPicture(String name) {
        int dot = name.lastIndexOf('.');
        return dot >= 0 && switch (name.substring(dot + 1).toLowerCase(java.util.Locale.ROOT)) {
            case "jpg", "jpeg", "gif", "bmp" -> true;
            default -> false;
        };
    }

    /**
     * Where the translated jar keeps a model, block state, .mcmeta file or picture that is no PNG as the mod wrote it when the game's copy says something else (the loader's
     * {@code LegacyResourceConverter.WRITTEN_ROOT}), or null for any other name. Asked after {@link #original(String)}, which a file is never kept beside.
     */
    public static String written(String name) {
        if (name.endsWith(".mcmeta") || otherPicture(name)) {
            String path = name.startsWith("/") ? name.substring(1) : name;
            return path.startsWith("assets/") ? "legacyconnector_written/" + org.kylebeep.legacyconnector.core.Ids.normalizePath(path) : null;
        }
        String kept = name.endsWith(".json") ? original(name) : null;
        return kept == null ? null : "legacyconnector_written/" + kept.substring("legacyconnector_raw/".length());
    }

    /** {@link #original(String)} for a read by class path: the client's own jar held a pack.png and came before the mods', the server's held none. */
    static String originalOnClassPath(String name, boolean server) {
        return !server && (name.equals("pack.png") || name.equals("/pack.png")) ? null : original(name);
    }

    private static String originalOnClassPath(String name) {
        return originalOnClassPath(name, net.neoforged.fml.loading.FMLEnvironment.dist == net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
    }

    private static URL original(ClassLoader loader, String name) {
        String kept = originalOnClassPath(name);
        URL found = kept == null ? null : loader.getResource(kept);
        String written = found == null ? written(name) : null;
        return written == null ? found : loader.getResource(written);
    }

    private static java.io.InputStream originalStream(ClassLoader loader, String name) {
        String kept = originalOnClassPath(name);
        java.io.InputStream found = kept == null ? null : loader.getResourceAsStream(kept);
        String written = found == null ? written(name) : null;
        return written == null ? found : loader.getResourceAsStream(written);
    }

    /**
     * The asset path as the translated jar names it, or null when that is the name asked for: legacy resource names are free
     * (case, spaces), but the translated jars follow the modern resource pack rules, lower case with {@code _} for every other
     * character (IC2 Classic reads {@code assets/ic2/sounds/Machines/Electro Furnace/ElectroFurnaceLoop.ogg}).
     */
    static String lowerAssets(String name) {
        int at = name.indexOf("assets/");
        if (at < 0) return null;
        String lower = name.substring(0, at) + org.kylebeep.legacyconnector.core.Ids.normalizePath(name.substring(at));
        return lower.equals(name) ? null : lower;
    }

    public static Enumeration<URL> getResources(ClassLoader loader, String name) throws IOException {
        List<URL> out = new ArrayList<>();
        if (unnamable(name)) return Collections.enumeration(out);
        String unit = UnitIds1122.ownPath(name);
        if (unit != name && of1122(CALLER.getCallerClass())) name = unit;
        for (Enumeration<URL> e = loader.getResources(name); e.hasMoreElements(); ) {
            URL original = e.nextElement();
            URL converted = legacy(original);
            // the jar: form may name an entry the translated jar does not have (a manifest it dropped); a caller that reads every
            // META-INF/MANIFEST.MF (Logistics Pipes) treats the IOException as fatal, so such a URL stays in its readable union form
            if (converted != original && !isFolder(converted) && !readable(converted)) converted = original;
            out.add(converted);
        }
        return Collections.enumeration(out);
    }

    private static boolean readable(URL url) {
        try (java.io.InputStream in = url.openStream()) {
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /**
     * {@code CodeSource.getLocation()} as legacy mods saw it. From 1.3 on, FML's class loaders (RelaunchClassLoader, then LaunchWrapper's
     * LaunchClassLoader) built a class's code source from the URL of its class file, {@code jar:file:/path/mod.jar!/pkg/Name.class}; mods
     * cut that at the {@code !} to find their jar (OpenComputers and Computronics mount their Lua files this way and found none with a
     * plain {@code file:} URL). A jar answers {@code jar:file:/path/mod.jar!/}, which reads the same way. ModLoader-era mods (Beta 1.7.3,
     * 1.2.5) were loaded by a plain URL class loader whose code source was the jar's {@code file:} URL, and folders stay {@code file:}.
     *
     * <p>A legacy mod's location is the jar the user installed, not the translated copy in the cache: a mod that reads its own jar
     * expects the files it shipped (OpenOS's {@code lib/tools/programLocations.lua} is lower-cased in the translated jar, and the
     * Lua {@code require} of the original name failed).</p>
     *
     * <p>A class LaunchWrapper loaded without its transformers came from the plain URL class loader, whose code source is the jar's {@code file:} URL: every
     * coremod's plugin class (FML excluded it by name) and what coremods exclude themselves. OpenSecurity's plugin unpacks its alarm sounds from there.</p>
     */
    public static URL getLocation(CodeSource source) {
        URL file = fileLocation(source);
        if (file == null || !"file".equals(file.getProtocol())) return file;
        var mod = recordOf(file);
        if (mod != null) {
            try {
                file = mod.originalFile().toUri().toURL();
            } catch (MalformedURLException | RuntimeException e) {
                // keep the translated jar
            }
        }
        if (!isArchive(file.getPath()) || !UNTRANSFORMED.isEmpty() && untransformed(CALLER.getCallerClass().getName()) || mod != null && ("b1.7.3".equals(mod.version) || org.kylebeep.legacyconnector.core.LegacyMods.isPre13(mod))) return file;
        try {
            return new URL("jar:" + file.toExternalForm() + "!/");
        } catch (MalformedURLException e) {
            return file;
        }
    }

    /** What LaunchWrapper's transformer exclusions start with ({@code LaunchClassLoader.addTransformerExclusion}). */
    private static final java.util.Set<String> UNTRANSFORMED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** A mod or FML excluded the classes whose names start with {@code prefix} from the transformers. */
    public static void excludeFromTransformers(String prefix) {
        if (prefix != null && !prefix.isEmpty()) UNTRANSFORMED.add(prefix);
    }

    static boolean untransformed(String className) {
        for (String prefix : UNTRANSFORMED) if (className.startsWith(prefix)) return true;
        return false;
    }

    private static boolean isArchive(String path) {
        String lower = path == null ? "" : path.toLowerCase(java.util.Locale.ROOT);
        return lower.endsWith(".jar") || lower.endsWith(".zip");
    }

    /** The legacy mod loaded from this (translated) jar, or null for a library or a modern jar. */
    static org.kylebeep.legacyconnector.core.LegacyModRecord recordOf(URL file) {
        Path path;
        try {
            path = Path.of(file.toURI()).normalize();
        } catch (URISyntaxException | IllegalArgumentException e) {
            return null;
        }
        for (var mod : org.kylebeep.legacyconnector.core.LegacyMods.all()) {
            try {
                Path source = mod.sourceFile();
                if (source != null && source.normalize().equals(path)) return mod;
            } catch (RuntimeException ignored) {
                // a record without a container
            }
        }
        return null;
    }

    /** The jar or folder a class was loaded from as a {@code file:} URL (union URLs resolved), for code that needs the file itself. */
    public static URL fileLocation(CodeSource source) {
        URL url = source.getLocation();
        if (url == null || !"union".equals(url.getProtocol())) return url;
        Matcher m = UNION.matcher(url.toString());
        if (!m.matches()) return url;
        try {
            return URI.create("file:" + m.group(1)).toURL();
        } catch (MalformedURLException | IllegalArgumentException e) {
            return url;
        }
    }

    /** Spell icon indices are saved in AM2's items, so keep its case-insensitive filename order. */
    public static List<String> listAm2SpellIcons(Class<?> anchor) throws IOException, URISyntaxException {
        String directory = "assets/arsmagica2/textures/items/spells/icons/";
        List<String> icons = new ArrayList<>();
        CodeSource source = anchor.getProtectionDomain().getCodeSource();
        URL location = source == null ? null : fileLocation(source);
        if (location == null || !location.getProtocol().equals("file")) return icons;

        Path path = Path.of(location.toURI());
        if (Files.isDirectory(path)) {
            Path iconDirectory = path.resolve(directory);
            if (!Files.isDirectory(iconDirectory)) return icons;
            try (var files = Files.list(iconDirectory)) {
                files.filter(Files::isRegularFile)
                        .map(file -> file.getFileName().toString())
                        .filter(name -> name.endsWith(".png"))
                        .forEach(name -> icons.add("spells/icons/" + name.substring(0, name.length() - 4)));
            }
        } else {
            try (JarFile jar = org.kylebeep.legacyconnector.core.TranslatedJars.openJar(path, false)) { // the pictures may be in the user's jar only
                jar.stream().map(java.util.zip.ZipEntry::getName)
                        .filter(name -> name.startsWith(directory) && name.endsWith(".png"))
                        .forEach(name -> icons.add("spells/icons/" + name.substring(directory.length(), name.length() - 4)));
            }
        }
        icons.sort(String.CASE_INSENSITIVE_ORDER);
        return icons;
    }

    /**
     * A {@code union:} resource URL as the {@code jar:file:} URL a legacy mod opens, lists and branches on. The file it names is the one that
     * holds the entry: the translated jar, or with the class-only cache the user's jar for the files the translation took over unchanged
     * (under their names there). A resource neither holds (served from yet another layer) keeps its union URL, the only one that opens.
     */
    static URL legacy(URL url) {
        if (url == null || !"union".equals(url.getProtocol())) return url;
        Matcher m = UNION.matcher(url.toString());
        if (!m.matches() || m.group(1).isEmpty()) return url;
        String entry = m.group(2) == null ? "/" : m.group(2);
        try {
            URL inJar = new URL("jar:file:" + m.group(1) + "!" + entry);
            if (entry.length() == 1) return inJar;
            String name = URI.create("file:" + entry).getPath().substring(1); // entry names are not percent-encoded
            if (name.endsWith("/")) name = name.substring(0, name.length() - 1);
            JarNames names = jarNames(m.group(1));
            if (names == null || names.files.contains(name) || names.filled.contains(name)) return inJar;
            Path jar = Path.of(URI.create("file:" + m.group(1)));
            var original = org.kylebeep.legacyconnector.core.TranslatedJars.originalEntry(jar, name);
            if (original != null) {
                String path = new URI(null, null, "/" + original.name() + (entry.endsWith("/") ? "/" : ""), null).getRawPath();
                return new URL("jar:" + original.jar().toUri().toURL() + "!" + path);
            }
            return names.empty.contains(name) ? inJar : url;
        } catch (IOException | URISyntaxException | RuntimeException e) {
            return url;
        }
    }

    /** The names a jar holds: its files, the folders with a file somewhere below them, and folder entries with none. */
    private record JarNames(java.util.Set<String> files, java.util.Set<String> filled, java.util.Set<String> empty) {}

    /** Read once per jar; empty when it cannot be read as a zip. */
    private static final java.util.Map<String, java.util.Optional<JarNames>> JAR_ENTRIES = new java.util.concurrent.ConcurrentHashMap<>();

    /** The names of a jar, or null when it cannot be read (then every entry is assumed to be there). */
    private static JarNames jarNames(String encodedPath) {
        return JAR_ENTRIES.computeIfAbsent(encodedPath, path -> {
            try (var zip = new java.util.zip.ZipFile(new java.io.File(URI.create("file:" + path)))) {
                java.util.Set<String> files = new java.util.HashSet<>();
                java.util.Set<String> filled = new java.util.HashSet<>();
                java.util.Set<String> empty = new java.util.HashSet<>();
                zip.stream().map(java.util.zip.ZipEntry::getName).forEach(name -> {
                    if (name.endsWith("/")) {
                        empty.add(name.substring(0, name.length() - 1));
                        return;
                    }
                    files.add(name);
                    for (int at = name.lastIndexOf('/'); at > 0 && filled.add(name.substring(0, at)); ) at = name.lastIndexOf('/', at - 1);
                });
                empty.removeAll(filled);
                return java.util.Optional.of(new JarNames(files, filled, empty));
            } catch (IOException | RuntimeException e) {
                return java.util.Optional.empty();
            }
        }).orElse(null);
    }

    /** Whether a converted URL names a folder: it can be listed through its jar, but only a folder with an entry of its own opens as a stream. */
    private static boolean isFolder(URL converted) {
        String spec = converted.toString();
        int bang = spec.indexOf("!/");
        if (!spec.startsWith("jar:file:") || bang < 0) return false;
        try {
            String name = URI.create("file:" + spec.substring(bang + 1)).getPath().substring(1);
            JarNames names = jarNames(spec.substring("jar:file:".length(), bang));
            return names != null && names.filled.contains(name.endsWith("/") ? name.substring(0, name.length() - 1) : name);
        } catch (RuntimeException e) {
            return false;
        }
    }
}
