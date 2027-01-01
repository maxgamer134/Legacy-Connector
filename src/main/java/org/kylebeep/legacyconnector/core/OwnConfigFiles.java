package org.kylebeep.legacyconnector.core;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Settings files a legacy mod cannot use. The mods of every Minecraft version share one config folder here, and so do the builds of one mod for two versions:
 * IndustrialCraft 2's for 1.12.2 writes {@code config/IC2.ini} with a block name its build for 1.7.10 does not know, and that one then ends the game.
 *
 * <p>A mod refuses a file when it gives up (an exit, a failed loading step) with a text that quotes a line of a settings file it asked for. The file stays
 * as it is. The mod gets a copy without that line in {@code config/<version>/<mod id>/}, which it reads and writes from the next start on; every other
 * setting in it is kept, and its other files stay the shared ones. {@link #LIST} in that folder names the files it holds; without the folder the mod is back at
 * the shared file. A mod that refuses nothing never has such a folder.</p>
 */
public final class OwnConfigFiles {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Config");
    static final String LIST = ".legacyconnector-own-files";
    /** A line shorter than this (without its blanks) proves nothing when a text holds it. */
    private static final int SHORTEST = 8;
    private static final long LARGEST = 4L << 20;

    /** The running game's; null until the first loading step, since coremods make files long before the mods are known. */
    private static volatile OwnConfigFiles game;

    private final Path config;
    /** Mod ({@code <version>/<id>}) to the files it has of its own, relative to the config folder with {@code /}. */
    private final Map<String, Set<String>> own = new ConcurrentHashMap<>();
    /** Mod to the settings files it asked for while it loaded. */
    private final Map<String, Set<String>> asked = new ConcurrentHashMap<>();
    private volatile boolean loading = true;

    OwnConfigFiles(Path config) {
        this.config = config.toAbsolutePath().normalize();
    }

    /** Before every loading step; the first one reads which mods have files of their own. */
    static void loadingStep() {
        if (game != null) return;
        OwnConfigFiles files = new OwnConfigFiles(net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get());
        for (LegacyModRecord mod : LegacyMods.all()) files.readList(key(mod));
        game = files;
    }

    /** Whether the mods' loading steps have begun: before that no mod can be named. */
    static boolean started() {
        return game != null;
    }

    static void loadingDone() {
        OwnConfigFiles files = game;
        if (files != null) files.loading = false;
    }

    /** Whether the files mods name matter: while they load, and afterwards when one of them has a file of its own. */
    public static boolean watching() {
        OwnConfigFiles files = game;
        return files != null && (files.loading || !files.own.isEmpty());
    }

    /** What a legacy mod gets for a file it names: {@code file}, or its own copy of a settings file it refused. */
    public static File of(File file, Class<?> caller) {
        OwnConfigFiles files = game;
        if (files == null) return file;
        String relative = files.relative(file);
        if (relative == null) return file;
        LegacyModRecord mod = org.kylebeep.legacyconnector.core.degraded.DegradedOwners.recordOf(caller);
        if (mod == null) mod = LegacyLifecycle.running();
        return mod == null ? file : files.answer(key(mod), relative, file);
    }

    /**
     * {@code mod} gave up with {@code text}. When that quotes a line of a settings file the mod asked for, the mod has its own copy from the next start on.
     *
     * @return what the player is told about it, or null when the text names no such file
     */
    static String refused(LegacyModRecord mod, String text) {
        OwnConfigFiles files = game;
        return files == null || mod == null || text == null ? null : files.refuse(key(mod), text);
    }

    private static String key(LegacyModRecord mod) {
        return mod.version + "/" + mod.legacyId.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    void readList(String mod) {
        Path list = config.resolve(mod).resolve(LIST);
        if (!Files.isRegularFile(list)) return;
        try {
            for (String line : Files.readAllLines(list, StandardCharsets.UTF_8)) {
                String relative = line.strip();
                if (relative.isEmpty() || relative.startsWith("#") || !inside(mod, relative)) continue;
                own.computeIfAbsent(mod, k -> ConcurrentHashMap.newKeySet()).add(relative);
            }
        } catch (IOException e) {
            LOG.warn("Cannot read {}, {} uses the shared settings files: {}", list, mod, e.toString());
        }
        if (own.containsKey(mod)) LOG.info("{} uses its own copy of {} in {}, since it refused the shared one", mod, own.get(mod), config.resolve(mod));
    }

    private boolean inside(String mod, String relative) {
        Path folder = config.resolve(mod);
        try {
            return folder.resolve(relative).normalize().startsWith(folder) && !relative.equals(LIST);
        } catch (java.nio.file.InvalidPathException e) {
            return false;
        }
    }

    /** {@code file}'s path in the config folder, or null when it is not in there. */
    String relative(File file) {
        try {
            Path path = file.toPath().toAbsolutePath().normalize();
            return path.startsWith(config) && !path.equals(config) ? config.relativize(path).toString().replace(File.separatorChar, '/') : null;
        } catch (java.nio.file.InvalidPathException e) {
            return null;
        }
    }

    File answer(String mod, String relative, File file) {
        if (loading) asked.computeIfAbsent(mod, k -> ConcurrentHashMap.newKeySet()).add(relative);
        Set<String> mine = own.get(mod);
        return mine != null && mine.contains(relative) ? config.resolve(mod).resolve(relative).toFile() : file;
    }

    synchronized String refuse(String mod, String text) {
        String said = squeeze(text);
        String file = null;
        String quoted = "";
        for (String relative : new TreeSet<>(asked.getOrDefault(mod, Set.of()))) {
            for (String line : lines(current(mod, relative))) {
                String squeezed = squeeze(line);
                if (squeezed.length() > squeeze(quoted).length() && isSetting(line) && squeezed.length() >= SHORTEST && said.contains(squeezed)) {
                    file = relative;
                    quoted = line;
                }
            }
        }
        if (file == null) return null;
        Path from = current(mod, file);
        Path to = config.resolve(mod).resolve(file);
        boolean again = from.equals(to);
        try {
            List<String> kept = new ArrayList<>();
            for (String line : lines(from)) if (!line.equals(quoted)) kept.add(line);
            Files.createDirectories(to.getParent());
            Files.write(to, kept, StandardCharsets.ISO_8859_1);
            Set<String> names = new TreeSet<>(own.getOrDefault(mod, Set.of()));
            names.add(file);
            List<String> list = new ArrayList<>();
            list.add("# settings files this mod refused in the shared config folder: it uses the copies in here. Delete this folder to let it use the shared ones again");
            list.addAll(names);
            Files.write(config.resolve(mod).resolve(LIST), list, StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOG.warn("Cannot give {} its own copy of {}: {}", mod, file, e.toString());
            return null;
        }
        String shared = "config/" + file;
        String mine = "config/" + mod + "/" + file;
        return "It cannot use this line of " + (again ? mine : shared) + ": " + quoted.strip() + " . "
                + (again ? "That line was taken out of the mod's own copy. " : shared + " was left as it is; from the next start on the mod uses its own copy without that line, " + mine + ". ")
                + "Start the game again.";
    }

    private Path current(String mod, String relative) {
        Set<String> mine = own.get(mod);
        return (mine != null && mine.contains(relative) ? config.resolve(mod) : config).resolve(relative);
    }

    /** One byte to one character, so that what is written back is what was read, whatever the file's encoding. */
    private static List<String> lines(Path file) {
        try {
            if (!Files.isRegularFile(file) || Files.size(file) > LARGEST) return List.of();
            return Files.readAllLines(file, StandardCharsets.ISO_8859_1);
        } catch (IOException e) {
            return List.of();
        }
    }

    /** A line that sets one value: a comment, a section's head or the end of a block cannot be taken out on its own. */
    private static boolean isSetting(String line) {
        String s = line.strip();
        if (s.startsWith("#") || s.startsWith(";") || s.startsWith("//") || s.startsWith("[")) return false;
        int at = s.indexOf('=');
        return at > 0 && !s.endsWith("{") && !s.endsWith("<") && !s.endsWith("[") && !s.endsWith("\\") && !s.endsWith(",");
    }

    /** Without blanks: a mod breaks the lines of its message where its window ends. */
    private static String squeeze(String text) {
        return text.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
    }
}
