package org.kylebeep.legacyconnector.loader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitOption;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Consumer;

/**
 * Two builds of a mod for different Minecraft versions often name the same settings file. In the old games each had a game folder of its own; here one
 * folder can go from the 1.7.10 build to the 1.12.2 build and back, and some mods then drop the settings they do not know or move the file away. So
 * before a mod runs for the first time after another Minecraft version's build of it, the settings are copied to
 * {@code .legacyconnector/config-before/<version of the earlier build>/}, every file at its place in the game folder. Which file belongs to which mod is
 * not known, so all are copied: the whole config folder whatever wrote it, and the files elsewhere in the game folder that look like settings (mods kept
 * some beside or in the mods folder or in one of their own, and the key settings are in options.txt). A build may have another mod id than the one it
 * replaces, so the same happens when mods of one version leave and unknown ones of another come. Nothing is put back, and as long as every mod stays on
 * its Minecraft version nothing is copied.
 *
 * <p>{@code .legacyconnector/config-users.tsv} holds the record, one line per mod: its id, the Minecraft versions of the builds that ran last, those
 * of the builds that ran before them (empty without a change), and whether it ran in the last start. The run time names them when such a mod fails.
 */
final class ConfigCopies {
    static final String RECORD = "config-users.tsv", COPIES = "config-before";
    /** No settings file is that large; one that is gets named in the log instead of copied. */
    static final long LARGEST = 64L << 20;
    /** Outside the config folder: a file counts as settings by its ending and size. */
    private static final Set<String> ENDINGS = Set.of("cfg", "conf", "config", "ini", "json", "json5", "jsonc", "properties", "snbt", "toml", "txt", "xml", "yaml", "yml");
    private static final long LARGEST_ELSEWHERE = 1L << 20;
    /** Folders of the game and of launchers that hold no mod's settings; worlds are left out by their level.dat, and every folder that begins with a dot. */
    private static final Set<String> NOT_SETTINGS = Set.of("assets", "backups", "crash-reports", "debug", "downloads", "libraries", "logs", "resourcepacks", "runtime", "saves",
            "screenshots", "server-resource-packs", "shaderpacks", "versions", "webcache", "webcache2");
    /** Files right in the game folder that are the game's or the launcher's own: who may play, and the player's login, which has to stay in one place. */
    private static final java.util.regex.Pattern NOT_A_MODS = java.util.regex.Pattern.compile(
            "launcher.*|.*account.*|.*token.*|.*session.*|eula\\.txt|server\\.properties|user(name)?cache\\.json|(ops|whitelist|banned-.*)\\.(json|txt)", java.util.regex.Pattern.CASE_INSENSITIVE);

    private ConfigCopies() {}

    /** The Minecraft versions of a mod's builds that run now or ran last, and those before; whether one ran in the last start. */
    private record Users(Set<String> last, Set<String> before, boolean there) {}

    /** Whether an earlier start wrote a record: without one there is nothing to compare with. */
    static boolean known(Path gameDir) {
        return Files.isRegularFile(gameDir.resolve(".legacyconnector").resolve(RECORD));
    }

    /** One spelling for the ids of a mod's builds: {@code Pipes|Core} and {@code pipescore}. */
    static String key(String id) {
        return id.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    /** The mods of the jars that run in this start, and the native ones, each with the Minecraft version it was written for. */
    static Map<String, Set<String>> running(List<LegacyJar> jars, Set<String> nativeIds, String gameVersion) {
        Map<String, Set<String>> out = new TreeMap<>();
        for (LegacyJar jar : jars) {
            LegacyVersion version = jar.sourceVersion != null ? jar.sourceVersion : jar.version;
            if (version == null) continue;
            for (LegacyModDecl mod : jar.mods) add(out, mod.legacyId, version.id());
            for (String id : jar.containerModIds) add(out, id, version.id());
        }
        // a native mod of an old mod's id is a build of its own, unless the old one is the one that runs
        for (String id : nativeIds) if (!out.containsKey(key(id))) add(out, id, gameVersion);
        return out;
    }

    private static void add(Map<String, Set<String>> to, String id, String version) {
        if (id == null || key(id).isEmpty()) return;
        to.computeIfAbsent(key(id), k -> new TreeSet<>()).add(version);
    }

    /** Called with {@link #running} before any code of a mod runs: copies the settings if the record says that another version's build used them. */
    static void beforeTheMods(Path gameDir, Map<String, Set<String>> running, Consumer<String> log) {
        Path layer = gameDir.resolve(".legacyconnector"), record = layer.resolve(RECORD);
        try {
            Map<String, Users> users = read(record);
            Map<String, Users> now = new TreeMap<>();
            Map<String, Set<String>> changed = new TreeMap<>(); // the earlier version -> the mods that go on with another one
            Set<String> arrived = new TreeSet<>(); // the versions of the mods never seen here
            running.forEach((id, versions) -> {
                Users earlier = users.get(id);
                if (earlier == null) arrived.addAll(versions);
                // versions that all ran last time too have read the files already
                else if (!earlier.last().containsAll(versions)) for (String version : earlier.last()) changed.computeIfAbsent(version, k -> new TreeSet<>()).add(id);
                now.put(id, new Users(versions, earlier == null ? Set.of() : earlier.last().equals(versions) ? earlier.before() : earlier.last(), true));
            });
            users.forEach((id, earlier) -> {
                if (running.containsKey(id)) return;
                now.put(id, new Users(earlier.last(), earlier.before(), false));
                // one of the new mods may be its build for another version, under another id
                if (earlier.there()) for (String version : earlier.last()) {
                    if (!arrived.isEmpty() && !arrived.equals(Set.of(version))) changed.computeIfAbsent(version, k -> new TreeSet<>()).add(id);
                }
            });
            for (var e : changed.entrySet()) {
                Path copy = layer.resolve(COPIES).resolve(e.getKey());
                int files = copy(gameDir, copy, layer.resolve(COPIES).resolve(e.getKey() + "-older"), log);
                log.accept("another Minecraft version's build of " + String.join(", ", e.getValue()) + " may read the settings of the " + e.getKey()
                        + " build from now on. The settings as that build left them are in .legacyconnector/" + COPIES + "/" + e.getKey() + " (" + files
                        + " files new or changed there; copies replaced by them are in " + e.getKey() + "-older). Nothing is put back by itself");
            }
            if (!now.equals(users)) write(record, now);
        } catch (IOException | RuntimeException e) {
            // the record stays as it was, so the next start tries again
            log.accept("could not copy the settings another Minecraft version's build of a mod used: " + e);
        }
    }

    private static Map<String, Users> read(Path record) throws IOException {
        Map<String, Users> out = new TreeMap<>();
        if (!Files.isRegularFile(record)) return out;
        for (String line : Files.readAllLines(record, StandardCharsets.UTF_8)) {
            String[] parts = line.split("\t", -1);
            if (line.startsWith("#") || parts.length != 4) continue;
            out.put(parts[0], new Users(versions(parts[1]), versions(parts[2]), parts[3].equals("here")));
        }
        return out;
    }

    private static Set<String> versions(String text) {
        Set<String> out = new TreeSet<>();
        for (String version : text.split(",")) if (version.matches("[A-Za-z0-9._-]*[A-Za-z0-9_-]")) out.add(version); // they become folder names
        return out;
    }

    private static void write(Path record, Map<String, Users> users) throws IOException {
        StringBuilder text = new StringBuilder("# mod, Minecraft version of the build that ran last, of the build before it, in the last start\n");
        users.forEach((id, u) -> text.append(id).append('\t').append(String.join(",", u.last())).append('\t').append(String.join(",", u.before())).append('\t').append(u.there() ? "here" : "away").append('\n'));
        Files.createDirectories(record.getParent());
        Path fresh = record.resolveSibling(RECORD + ".new");
        Files.writeString(fresh, text, StandardCharsets.UTF_8);
        Files.move(fresh, record, StandardCopyOption.REPLACE_EXISTING);
    }

    /**
     * Brings {@code copy} up to the state of the settings in the game folder and returns how many files were written. A copy that differs is kept under {@code older}, with
     * a number behind its name; a file that is gone from the game folder stays in the copy.
     */
    private static int copy(Path game, Path copy, Path older, Consumer<String> log) throws IOException {
        Path config = game.resolve("config"), own = config.resolve("legacyconnector");
        int[] written = {0};
        IOException[] failed = {null};
        // links are followed: a launcher may share the folder between instances
        Files.walkFileTree(game, EnumSet.of(FileVisitOption.FOLLOW_LINKS), Integer.MAX_VALUE, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attributes) {
                // the layer's own notes (the names it gave items) belong to the worlds, and no mod reads them: an old copy must not come back with the rest
                if (dir.equals(own)) return FileVisitResult.SKIP_SUBTREE;
                if (dir.equals(game) || dir.startsWith(config)) return FileVisitResult.CONTINUE;
                String name = dir.getFileName().toString();
                return name.startsWith(".") || game.equals(dir.getParent()) && NOT_SETTINGS.contains(name.toLowerCase(Locale.ROOT)) || Files.exists(dir.resolve("level.dat"))
                        ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                String name = game.relativize(file).toString().replace('\\', '/');
                if (!attributes.isRegularFile() || name.equals("config/legacyconnector.properties")) return FileVisitResult.CONTINUE;
                if (!file.startsWith(config) && (attributes.size() > LARGEST_ELSEWHERE || !ENDINGS.contains(name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT))
                        || name.indexOf('/') < 0 && NOT_A_MODS.matcher(name).matches())) return FileVisitResult.CONTINUE;
                if (attributes.size() > LARGEST) {
                    log.accept(name + " is too large for a settings file (" + (attributes.size() >> 20) + " MB) and is not copied");
                    return FileVisitResult.CONTINUE;
                }
                try {
                    Path to = copy.resolve(name);
                    if (Files.exists(to, LinkOption.NOFOLLOW_LINKS)) {
                        if (Files.isRegularFile(to) && Files.mismatch(file, to) < 0) return FileVisitResult.CONTINUE;
                        int n = 1;
                        while (Files.exists(older.resolve(name + "." + n), LinkOption.NOFOLLOW_LINKS)) n++;
                        Files.createDirectories(older.resolve(name).getParent());
                        Files.move(to, older.resolve(name + "." + n));
                    }
                    Files.createDirectories(to.getParent());
                    Path fresh = to.resolveSibling(to.getFileName() + ".lcnew");
                    Files.copy(file, fresh, StandardCopyOption.REPLACE_EXISTING);
                    Files.move(fresh, to, StandardCopyOption.REPLACE_EXISTING);
                    written[0]++;
                } catch (IOException e) {
                    log.accept(name + " could not be copied: " + e);
                    if (failed[0] == null) failed[0] = e;
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFileFailed(Path file, IOException e) {
                log.accept(game.relativize(file) + " could not be read: " + e);
                return FileVisitResult.CONTINUE;
            }
        });
        if (failed[0] != null) throw failed[0];
        return written[0];
    }
}
