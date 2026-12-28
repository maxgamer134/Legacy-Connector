package org.kylebeep.legacyconnector.core.worldgen;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * The key of a kept terrain lane answer ({@link TerrainLaneAnswers}): a digest of everything the answer may depend on. Reading fails loudly
 * ({@link IOException}): a key that leaves something out would let an old "yes" through.
 */
public final class TerrainLaneKey {
    /** Above this size a loose file counts by size and time instead of content. */
    private static final long WHOLE = 1 << 20;
    /** More files than this in one folder: no key, the check runs in every session. */
    private static final int MOST_FILES = 50_000;

    private final MessageDigest digest = sha256();

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** One named part; the lengths are part of the digest, so parts cannot run into each other. */
    public TerrainLaneKey add(String name, Object value) {
        for (String s : new String[] {name, String.valueOf(value)}) {
            byte[] b = s.getBytes(StandardCharsets.UTF_8);
            digest.update(ByteBuffer.allocate(4).putInt(b.length).array());
            digest.update(b);
        }
        return this;
    }

    /** The digest; ends this key. */
    public String hex() {
        return HexFormat.of().formatHex(digest.digest());
    }

    /**
     * A jar by its directory (every entry's name, size and checksum, without reading the entries), another file or a jar inside a jar by its
     * content, a folder (a development build) by its files' sizes and times.
     */
    public TerrainLaneKey addCode(String name, Path code) throws IOException {
        if (Files.isDirectory(code)) return add(name, "folder").addFolder(name, code, p -> true, false);
        if (!Files.isRegularFile(code)) throw new IOException("not a file: " + code);
        if (code.getFileSystem() == FileSystems.getDefault()) {
            try (var zip = new java.util.zip.ZipFile(code.toFile())) {
                add(name, "jar");
                for (var entries = zip.entries(); entries.hasMoreElements(); ) {
                    var e = entries.nextElement();
                    add(e.getName(), e.getSize() + " " + e.getCrc());
                }
                return add(name, "end");
            } catch (java.util.zip.ZipException e) {
                // not an archive: its content
            }
        }
        return add(name, content(code, false));
    }

    /** The files of a folder that {@code wanted} accepts (by path relative to it), in order; a missing folder counts as an empty one. */
    public TerrainLaneKey addFolder(String name, Path folder, Predicate<Path> wanted, boolean contents) throws IOException {
        add(name, "files");
        if (Files.isDirectory(folder)) {
            List<Path> files = new ArrayList<>();
            try (Stream<Path> all = Files.walk(folder)) {
                for (var it = all.iterator(); it.hasNext(); ) {
                    Path p = it.next();
                    if (!Files.isRegularFile(p) || !wanted.test(folder.relativize(p))) continue;
                    files.add(p);
                    if (files.size() > MOST_FILES) throw new IOException("too many files in " + folder);
                }
            } catch (java.io.UncheckedIOException e) {
                throw e.getCause();
            }
            files.sort(java.util.Comparator.comparing(p -> folder.relativize(p).toString()));
            for (Path p : files) {
                BasicFileAttributes a = Files.readAttributes(p, BasicFileAttributes.class);
                add(folder.relativize(p).toString(), contents && a.size() <= WHOLE ? content(p, p.toString().toLowerCase(Locale.ROOT).endsWith(".properties"))
                        : a.size() + " " + a.lastModifiedTime().toMillis());
            }
        }
        return add(name, "end");
    }

    /** @param properties leave out comment lines: {@code Properties.store} writes the date into one at every save */
    private static String content(Path file, boolean properties) throws IOException {
        MessageDigest d = sha256();
        if (properties) {
            for (String line : Files.readString(file, StandardCharsets.ISO_8859_1).split("\\R")) {
                if (!line.startsWith("#")) d.update((line + "\n").getBytes(StandardCharsets.ISO_8859_1));
            }
        } else {
            try (InputStream in = Files.newInputStream(file)) {
                byte[] buffer = new byte[1 << 16];
                for (int n; (n = in.read(buffer)) > 0; ) d.update(buffer, 0, n);
            }
        }
        return HexFormat.of().formatHex(d.digest());
    }

    /**
     * Whether a file of the config folder can matter to a legacy mod: all of them, except the ones of a mod made for this game version (a
     * folder {@code <mod id>/}, a file {@code <mod id>.x} or {@code <mod id>-x}). Those hold window sizes, bookmarks and search histories
     * that change in every session.
     */
    public static boolean configCounts(Path relative, Predicate<String> modernMod) {
        String top = relative.getName(0).toString().toLowerCase(Locale.ROOT);
        if (relative.getNameCount() > 1) return !modernMod.test(top);
        for (int i = 0; i < top.length(); i++) {
            char c = top.charAt(i);
            if ((c == '.' || c == '-') && modernMod.test(top.substring(0, i))) return false;
        }
        return true;
    }

    private static String code;

    /** Every mod file of this session as it was loaded (translated legacy jars, the layer itself, modern mods) and every jar in the mods folder. */
    private static synchronized String code() throws IOException {
        if (code != null) return code;
        TerrainLaneKey key = new TerrainLaneKey();
        List<String> files = new ArrayList<>();
        for (var info : net.neoforged.fml.ModList.get().getModFiles()) {
            var file = info.getFile();
            Path path = file.getFilePath();
            // a development build is several folders behind one root
            if (Files.isDirectory(path)) path = org.kylebeep.legacyconnector.core.ModFileRoots.of(file);
            files.add(new TerrainLaneKey().addCode("mod", path).hex());
        }
        java.util.Collections.sort(files); // the order files were found in does not matter
        key.add("loaded", files);
        files.clear();
        Path mods = net.neoforged.fml.loading.FMLPaths.MODSDIR.get();
        if (Files.isDirectory(mods)) {
            List<Path> jars;
            try (Stream<Path> all = Files.walk(mods, 4)) {
                jars = all.filter(p -> p.toString().toLowerCase(Locale.ROOT).matches(".*\\.(jar|zip|litemod)") && Files.isRegularFile(p)).toList();
            } catch (java.io.UncheckedIOException e) {
                throw e.getCause();
            }
            for (Path jar : jars) files.add(new TerrainLaneKey().addCode("jar", jar).hex());
            java.util.Collections.sort(files);
        }
        return code = key.add("mods folder", files).hex();
    }

    /** A key that already holds what every dimension of a world depends on: code, switches, Java, config files, the world and its seed. */
    public static TerrainLaneKey ofWorld(net.minecraft.server.level.ServerLevel level) throws IOException {
        var server = level.getServer();
        java.util.Set<String> modern = new java.util.HashSet<>();
        for (var mod : net.neoforged.fml.ModList.get().getMods()) modern.add(mod.getModId());
        for (var mod : org.kylebeep.legacyconnector.core.LegacyMods.all()) {
            modern.remove(mod.legacyId.toLowerCase(Locale.ROOT));
            modern.remove(mod.container.getModId());
        }
        modern.remove(org.kylebeep.legacyconnector.LegacyConnector.MOD_ID);
        Path world = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toAbsolutePath().normalize();
        var options = server.getWorldData().worldGenOptions();
        TerrainLaneKey key = new TerrainLaneKey().add("check", TerrainLaneCheck.VERSION).add("code", code())
                .add("java", System.getProperty("java.vm.name") + " " + System.getProperty("java.vm.version") + " " + System.getProperty("os.arch"));
        for (var s : org.kylebeep.legacyconnector.core.flags.Flags.all()) {
            if (s.category() != org.kylebeep.legacyconnector.core.flags.Switch.Category.INTERNAL && s.nonDefaultValue() != null) key.add(s.property(), s.nonDefaultValue());
        }
        return key.addFolder("config", net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get(), p -> configCounts(p, modern::contains), true)
                .addFolder("serverconfig", world.resolve("serverconfig"), p -> configCounts(p, modern::contains), true)
                .add("world", world).add("seed", level.getSeed()).add("structures", options.generateStructures()).add("level", level.dimension().identifier());
    }
}
