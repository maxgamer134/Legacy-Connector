package org.kylebeep.legacyconnector.loader.mapping;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Which classes of an older game declared a method that had an SRG id, by descriptor. {@link SrgMojangTable} only says what an id is called; to tell a mod's
 * own method from an override of the game's, the owner and the descriptor count too.
 *
 * <p>Built at build time from MCPConfig's {@code config/joined.tsrg} of each version ({@code legacyconnector/mappings/<version>/srg-methods.tsv}, never
 * committed), in the class names that version's jars use: MCP's up to 1.16.5, Mojang's from 1.17 on (MCPConfig has only numbers there,
 * {@code net/minecraft/src/C_3464_}; Mojang's {@code client.txt} names the same obfuscated classes). The file lists the classes, an empty line, then
 * {@code id TAB descriptor TAB owners}, with classes written as their line numbers.</p>
 */
public final class SrgMethodOwners {
    private static final Pattern ID = Pattern.compile("m_\\d+_|func_\\d+_\\w+");
    private static final Pattern CLASS_IN_DESC = Pattern.compile("L([^;]+);");
    private static final Pattern MOJANG_CLASS = Pattern.compile("(\\S+) -> (\\S+):");
    private static final Map<String, SrgMethodOwners> BY_VERSION = new HashMap<>();

    /** The class names of the file (as the jars say them) to their line numbers. */
    private final Map<String, Integer> classes = new HashMap<>();
    /** {@code name + descriptor} (classes as numbers) to the names of the classes that declared it, as {@code ownerName} gave them. */
    private final Map<String, Set<String>> owners = new HashMap<>();
    private Set<String> names;

    /**
     * @param lines     the file
     * @param nameOf    the readable name of an id ({@code id@owner} is asked first: MCPConfig 1.14.4 and 1.15.2 share some ids between methods), or null
     * @param ownerName how the owners are to be named ({@link #declares})
     */
    SrgMethodOwners(Collection<String> lines, Function<String, String> nameOf, UnaryOperator<String> ownerName) {
        List<String> names = new ArrayList<>();
        boolean rows = false;
        for (String l : lines) {
            if (l.isEmpty()) {
                rows = true;
            } else if (!rows) {
                classes.put(l, names.size());
                names.add(l);
            } else {
                String[] f = l.split("\t");
                String plain = nameOf.apply(f[0]);
                for (String o : f[2].split(",")) {
                    String owner = names.get(Integer.parseInt(o));
                    String own = nameOf.apply(f[0] + SrgMojangTable.OWNER_KEY + owner);
                    String name = own != null ? own : plain;
                    if (name != null) owners.computeIfAbsent(name + f[1], k -> new HashSet<>(2)).add(ownerName.apply(owner));
                }
            }
        }
    }

    /** The table of {@code version}, kept (for one naming per version) until {@link #releaseCaches}; null when the build has none. */
    public static synchronized SrgMethodOwners get(String version, Function<String, String> nameOf, UnaryOperator<String> ownerName) {
        SrgMethodOwners known = BY_VERSION.get(version);
        if (known != null) return known;
        String resource = "legacyconnector/mappings/" + version + "/srg-methods.tsv";
        try (InputStream in = SrgMethodOwners.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) return null;
            List<String> lines = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)).lines().toList();
            known = new SrgMethodOwners(lines, nameOf, ownerName);
        } catch (IOException e) {
            throw new IllegalStateException("cannot read " + resource, e);
        }
        BY_VERSION.put(version, known);
        return known;
    }

    public static synchronized void releaseCaches() {
        BY_VERSION.clear();
    }

    /** The classes that declared a method with an SRG id of this readable name and descriptor (class names as the jar says them); empty for none. */
    public Set<String> declaring(String name, String desc) {
        String numbered = numbered(desc, classes);
        return numbered == null ? Set.of() : owners.getOrDefault(name + numbered, Set.of());
    }

    /** True when some class declared a method with an SRG id of this readable name. */
    public synchronized boolean named(String name) {
        if (names == null) {
            names = new HashSet<>();
            for (String k : owners.keySet()) names.add(k.substring(0, k.indexOf('(')));
        }
        return names.contains(name);
    }

    /** The descriptor with the listed classes as numbers; classes that are not listed (the JDK's, libraries') stay. */
    private static String numbered(String desc, Map<String, Integer> classes) {
        return CLASS_IN_DESC.matcher(desc).replaceAll(m -> {
            Integer at = classes.get(m.group(1));
            return Matcher.quoteReplacement(at == null ? m.group() : "L" + at + ";");
        });
    }

    /**
     * The file for a {@code joined.tsrg} (tsrg 1 or 2).
     *
     * @param mojang the lines of Mojang's {@code client.txt}, whose class names are used instead of the tsrg's; empty for the tsrg's
     */
    static List<String> table(List<String> tsrg, List<String> mojang) {
        Map<String, String> names = new HashMap<>();
        for (String l : tsrg) {
            if (l.isBlank() || l.charAt(0) == '\t' || l.startsWith("tsrg2")) continue;
            String[] p = l.split(" ");
            names.put(p[0], p[1].strip());
        }
        for (String l : mojang) {
            Matcher m = MOJANG_CLASS.matcher(l);
            if (m.matches()) names.put(m.group(2).replace('.', '/'), m.group(1).replace('.', '/'));
        }
        // id and descriptor to the classes that declare it
        Map<String, Set<String>> rows = new TreeMap<>();
        Set<String> used = new TreeSet<>();
        String current = null;
        for (String l : tsrg) {
            if (l.isBlank() || l.startsWith("tsrg2") || l.startsWith("\t\t")) continue;
            if (l.charAt(0) != '\t') {
                current = names.get(l.split(" ")[0]);
                continue;
            }
            String[] p = l.strip().split(" ");
            if (p.length < 3 || p[1].charAt(0) != '(' || !ID.matcher(p[2]).matches()) continue;
            String desc = CLASS_IN_DESC.matcher(p[1]).replaceAll(m -> {
                String to = names.get(m.group(1));
                if (to != null) used.add(to);
                return Matcher.quoteReplacement("L" + (to == null ? m.group(1) : to) + ";");
            });
            used.add(current);
            rows.computeIfAbsent(p[2] + "\t" + desc, k -> new TreeSet<>()).add(current);
        }
        List<String> out = new ArrayList<>(used);
        Map<String, Integer> at = new HashMap<>();
        for (String c : out) at.put(c, at.size());
        out.add("");
        rows.forEach((row, owners) -> {
            int tab = row.indexOf('\t');
            out.add(row.substring(0, tab + 1) + numbered(row.substring(tab + 1), at) + "\t" + String.join(",", owners.stream().map(o -> at.get(o).toString()).toList()));
        });
        return out;
    }

    /** {@code <out folder> <version>=<joined.tsrg>[=<client.txt>] ...}. */
    public static void main(String[] args) throws IOException {
        if (args.length < 2) throw new IllegalArgumentException("Usage: SrgMethodOwners <out folder> <version>=<joined.tsrg>[=<client.txt>] ...");
        for (int i = 1; i < args.length; i++) {
            String[] in = args[i].split("=");
            List<String> out = table(Files.readAllLines(Path.of(in[1]), StandardCharsets.UTF_8),
                    in.length < 3 ? List.of() : Files.readAllLines(Path.of(in[2]), StandardCharsets.UTF_8));
            // a class still under MCPConfig's number is one no jar can name: the wrong inputs were joined
            if (out.stream().anyMatch(l -> l.startsWith("net/minecraft/src/C_"))) throw new IOException("Classes without a name in " + args[i]);
            // a changed input that lists next to nothing must fail the build, not ship a table that answers no
            if (out.size() < 15_000) throw new IOException("Too few methods with an SRG id in " + args[i] + ": " + out.size() + " lines");
            Path file = Path.of(args[0], "legacyconnector", "mappings", in[0], "srg-methods.tsv");
            Files.createDirectories(file.getParent());
            Files.writeString(file, String.join("\n", out) + "\n", StandardCharsets.UTF_8);
        }
    }
}
