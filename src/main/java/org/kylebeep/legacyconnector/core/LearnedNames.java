package org.kylebeep.legacyconnector.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The names legacy subtypes were registered under, kept across starts so an id never changes back to a number (or to another name) on a
 * start where the mod cannot name the subtype. Also holds names of subtypes that their mod could only give once it had fully loaded. A subtype is registered while its mod is still loading,
 * and some mods build a subtype's name from state that is filled later (their own item tables, the entity list, a language file their
 * own loader reads): it then has no name yet and is registered as {@code <base>_<number>}. Once every mod has loaded (and again when the
 * game's languages are loaded) the layer asks the numbered subtypes for their names, keeps them in
 * {@code config/legacyconnector/learned-names.txt} and registers each one under its name from the next start on. The numbered id stays an
 * alias, so worlds saved meanwhile keep their items. The file is kept (never rewritten without its entries), since a world saved with a
 * learned name needs it to resolve that name.
 *
 * <p>A name in it belongs to its subtype ({@link #used}): no other subtype takes it, also when that one is registered first this time or its
 * mod gives it the same name. Earlier builds let it, and stacks saved under the name were then the other subtype; files where two subtypes
 * hold one name because of that are settled by the last start's ids ({@link #settle}).
 */
public final class LearnedNames {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Names");
    /** namespace TAB derived numbered path -> learned path. */
    private static Map<String, String> names;
    /** namespace TAB derived numbered path -> the names the subtype had before (an earlier build named it differently). */
    private static final Map<String, java.util.List<String>> FORMERS = new java.util.HashMap<>();
    /** namespace TAB learned path -> how many subtypes hold it (more than one only in files of earlier builds). */
    private static final Map<String, Integer> HELD = new java.util.HashMap<>();
    private static boolean changed;
    /** Unit tests: names set by hand, never written. */
    private static boolean testing;
    /** The file could neither be read nor copied: it stays as it is. */
    private static boolean left;
    /** Unit tests: the file; null for the one of the game. */
    private static Path place;

    private LearnedNames() {
    }

    /** Whether this game folder had the file when the game started. */
    private static boolean found;

    static synchronized boolean found() {
        names();
        return found;
    }

    private static Path file() {
        if (place != null) return place;
        return net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().resolve("legacyconnector").resolve("learned-names.txt");
    }

    /** Off outside a game (unit tests): no config folder, so nothing is kept between calls either. */
    private static boolean off;

    private static synchronized Map<String, String> names() {
        if (names != null) return names;
        names = new TreeMap<>();
        Path f;
        try {
            f = file();
            if (f == null) throw new IllegalStateException("no config folder");
        } catch (RuntimeException | LinkageError e) {
            off = true;
            return names;
        }
        try {
            if (Files.isRegularFile(f)) {
                found = true;
                String text = new String(Files.readAllBytes(f), StandardCharsets.UTF_8); // one bad byte costs its line, not all names
                boolean damaged = !text.isEmpty() && !text.endsWith("\n");
                for (String line : text.lines().toList()) {
                    if (line.isBlank() || line.startsWith("#")) continue;
                    String[] c = line.split("\t");
                    if (c.length < 3 || line.indexOf('\uFFFD') >= 0) {
                        damaged = true;
                        continue;
                    }
                    if (NameMappings.ownPath(c[2]) != null) names.put(c[0] + "\t" + c[1], c[2]);
                    if (c.length >= 4 && !c[3].isBlank()) {
                        for (String former : c[3].split(",")) if (NameMappings.ownPath(former) != null) FORMERS.computeIfAbsent(c[0] + "\t" + c[1], k -> new java.util.ArrayList<>()).add(former);
                    }
                }
                if (damaged) left = !SavedDataFiles.keepCopy(f);
            }
        } catch (IOException | RuntimeException e) {
            LOG.warn("Could not read the learned subtype names", e);
            left = !SavedDataFiles.keepCopy(f);
        }
        count();
        if (HELD.values().stream().anyMatch(n -> n > 1)) {
            java.util.List<String> last = java.util.List.of();
            Path resolved = f.resolveSibling("names.txt");
            try {
                if (Files.isRegularFile(resolved)) last = Files.readAllLines(resolved, StandardCharsets.UTF_8);
            } catch (IOException | RuntimeException e) {
                LOG.warn("Could not read {}", resolved, e);
            }
            int settled = settle(names, last);
            if (settled > 0) {
                changed = true;
                count();
                LOG.info("{} subtype(s) shared a learned name with another one; each keeps the id it had on the last start", settled);
            }
        }
        return names;
    }

    private static void count() {
        HELD.clear();
        names.forEach((k, v) -> HELD.merge(k.substring(0, k.indexOf('\t') + 1) + v, 1, Integer::sum));
    }

    private static void put(String namespace, String derivedPath, String name) {
        String old = names().put(namespace + "\t" + derivedPath, name);
        if (old != null) HELD.computeIfPresent(namespace + "\t" + old, (k, n) -> n > 1 ? n - 1 : null);
        HELD.merge(namespace + "\t" + name, 1, Integer::sum);
    }

    /**
     * Names that several subtypes hold stay with the one that had it on the last start, by the lines of {@code config/legacyconnector/names.txt}
     * ({@link NameMappings#writeResolved}); each other one gets the name it had then, or none when that start did not have it. A name whose
     * holder those lines do not tell is left as it is (the subtype registered first gets it, {@link #settled}). Returns how many were changed.
     */
    static int settle(Map<String, String> learned, java.util.List<String> lastStart) {
        Map<String, java.util.List<String>> holders = new TreeMap<>();
        learned.forEach((k, v) -> holders.computeIfAbsent(k.substring(0, k.indexOf('\t') + 1) + v, n -> new java.util.ArrayList<>()).add(k));
        java.util.Set<String> held = new java.util.HashSet<>(holders.keySet());
        Map<String, String> last = new java.util.HashMap<>();
        boolean items = false;
        for (String line : lastStart) {
            if (line.startsWith("[")) items = line.startsWith("[" + NameMappings.Kind.BLOCK_ITEM.file + "]");
            String[] c = items ? line.strip().split(" {2,}") : new String[0];
            if (c.length == 4 && c[2].startsWith(c[0] + ":")) last.put(c[0] + "\t" + c[1], c[2].substring(c[0].length() + 1));
        }
        int n = 0;
        for (var e : holders.entrySet()) {
            if (e.getValue().size() < 2) continue;
            String namespace = e.getKey().substring(0, e.getKey().indexOf('\t') + 1), name = e.getKey().substring(namespace.length());
            if (e.getValue().stream().filter(k -> name.equals(last.get(k))).count() != 1) continue;
            for (String k : e.getValue()) {
                String then = last.get(k);
                if (name.equals(then)) continue;
                if (then != null && NameMappings.ownPath(then) != null && !then.equals(k.substring(namespace.length())) && held.add(namespace + then)) learned.put(k, then);
                else learned.remove(k);
                n++;
            }
        }
        return n;
    }

    /** The learned name of a numbered subtype (its derived id), or null. */
    public static String get(String namespace, String derivedPath) {
        Map<String, String> n = names();
        return off ? null : n.get(namespace + "\t" + derivedPath);
    }

    /** The numbered path ({@code leaves_5}) a learned or former name of a subtype stands for, or null. */
    public static synchronized String numbered(String namespace, String path) {
        String start = namespace + "\t";
        for (var e : names().entrySet()) if (e.getValue().equals(path) && e.getKey().startsWith(start)) return e.getKey().substring(start.length());
        for (var e : FORMERS.entrySet()) if (e.getValue().contains(path) && e.getKey().startsWith(start)) return e.getKey().substring(start.length());
        return null;
    }

    /** Whether a learned name is in use by any entry (two subtypes never learn the same name). */
    public static synchronized boolean used(String namespace, String path) {
        names();
        return HELD.containsKey(namespace + "\t" + path);
    }

    /** The subtype got this name because another one that holds its learned name too was registered first: it keeps this one from now on. */
    static synchronized void settled(String namespace, String derivedPath, String name) {
        String old = names().get(namespace + "\t" + derivedPath);
        if (off || old == null || old.equals(name) || HELD.getOrDefault(namespace + "\t" + old, 0) < 2) return;
        put(namespace, derivedPath, name);
        changed = true;
    }

    /** Records the name a numbered subtype shows now; true when it is new. */
    public static synchronized boolean learn(String namespace, String derivedPath, String name) {
        String key = namespace + "\t" + derivedPath;
        if (names().containsKey(key) || off) return false;
        put(namespace, derivedPath, name);
        changed = true;
        return true;
    }

    /**
     * The subtype is named differently now (a later build names it from its own key, not a stand-in's): it is registered under the new name,
     * and the one it had stays a former name, so ids saved under it keep resolving (aliased by the caller).
     */
    public static synchronized void rename(String namespace, String derivedPath, String name) {
        if (off) return;
        String key = namespace + "\t" + derivedPath;
        String old = names().get(key);
        put(namespace, derivedPath, name);
        if (old != null && !old.equals(name)) {
            var f = FORMERS.computeIfAbsent(key, k -> new java.util.ArrayList<>());
            if (!f.contains(old)) f.add(old);
        }
        changed = true;
    }

    /** The names a subtype had before it was renamed (oldest first); empty when it never was. */
    public static synchronized java.util.List<String> formers(String namespace, String derivedPath) {
        names();
        return off ? java.util.List.of() : java.util.List.copyOf(FORMERS.getOrDefault(namespace + "\t" + derivedPath, java.util.List.of()));
    }

    /** Unit tests: these names (namespace TAB derived path -> name) and no former ones, nothing read or written. */
    static synchronized void useForTests(Map<String, String> learned) {
        names = new TreeMap<>(learned);
        count();
        FORMERS.clear();
        off = false;
        testing = true;
        changed = false;
    }

    /** Unit tests: back to reading the (absent) config folder, which turns learned names off. */
    static synchronized void resetForTests() {
        names = null;
        HELD.clear();
        FORMERS.clear();
        off = false;
        testing = false;
        changed = false;
        left = false;
        place = null;
    }

    static synchronized void useForTests(Path file) {
        resetForTests();
        place = file;
    }

    /** Writes the file when anything was learned. */
    public static synchronized void save() {
        if (!changed || off || testing || left) return;
        changed = false;
        StringBuilder sb = new StringBuilder();
        sb.append("# Legacy Connector: the names of legacy subtypes, kept so their ids stay the same across starts (docs/wiki/Bridges.md, \"Subtype ids\").\n")
                .append("# namespace<TAB>numbered id<TAB>name. Used from the next start on; the numbered id stays an alias. Keep this file: a world saved\n")
                .append("# with a learned name needs it. Delete a line to give that subtype its number back. A fourth column lists names the subtype\n")
                .append("# had before it was renamed: they stay aliases of its name.\n");
        names().forEach((k, v) -> {
            sb.append(k).append('\t').append(v);
            var f = FORMERS.get(k);
            if (f != null && !f.isEmpty()) sb.append('\t').append(String.join(",", f));
            sb.append('\n');
        });
        try {
            Files.createDirectories(file().getParent());
            Path part = file().resolveSibling(file().getFileName() + ".part"); // a stop while it is written leaves the old file whole
            Files.writeString(part, sb.toString(), StandardCharsets.UTF_8);
            Files.move(part, file(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            LOG.warn("Could not write {}", file(), e);
        }
    }
}
