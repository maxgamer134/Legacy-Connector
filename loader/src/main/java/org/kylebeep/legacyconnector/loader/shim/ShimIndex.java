package org.kylebeep.legacyconnector.loader.shim;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Index of every class the runtime shim provides (everything under {@code legacyconnector/}) plus the modern
 * classes it extends. Generated at build time by {@link ShimIndexGenerator} and shipped as
 * {@code legacyconnector/shim-index.txt} inside the runtime jar.
 *
 * <p>Text format, one record per line:</p>
 * <pre>
 * C name super iface1,iface2|- access
 * M name desc access
 * F name desc access
 * </pre>
 *
 * <p>The game and library classes above the shim classes follow in the same form with {@code P}, {@code m} and {@code f}. They are no shim classes
 * ({@link #contains} does not know them): the loader cannot see the game's classes while it links, and with a parent it cannot look at, a member the shim
 * class lacks would count as "perhaps the parent's" ({@link #parent}).</p>
 *
 * <p>An {@code H} line is the key of a place of Minecraft 1.7.10's code at which the run time calls a coremod's or a mixin's hook ({@link #places}), a {@code J} line that of a place made for 1.12.2 ({@link #places1122}).</p>
 */
public final class ShimIndex {
    public static final String RESOURCE = "legacyconnector/shim-index.txt";
    /** Static accessor naming convention for "virtual" fields: {@code mcc$get$posX(Entity)D}. */
    public static final String GETTER_PREFIX = "mcc$get$";
    public static final String SETTER_PREFIX = "mcc$set$";

    private final Map<String, ClassInfo> classes;
    private final Map<String, ClassInfo> parents;
    private final java.util.Set<String> places, places1122;

    public ShimIndex(Map<String, ClassInfo> classes) {
        this(classes, Map.of());
    }

    public ShimIndex(Map<String, ClassInfo> classes, Map<String, ClassInfo> parents) {
        this(classes, parents, java.util.Set.of());
    }

    public ShimIndex(Map<String, ClassInfo> classes, Map<String, ClassInfo> parents, java.util.Set<String> places) {
        this(classes, parents, places, java.util.Set.of());
    }

    public ShimIndex(Map<String, ClassInfo> classes, Map<String, ClassInfo> parents, java.util.Set<String> places, java.util.Set<String> places1122) {
        this.classes = classes;
        this.parents = parents;
        this.places = places;
        this.places1122 = places1122;
    }

    /** The keys of the run time's places for 1.7.10 hooks ({@code <class>.<srg method><desc>#<where>}); empty when the index does not know them. */
    public java.util.Set<String> places() {
        return places;
    }

    /** The keys of the places that are made for 1.12.2 hooks. */
    public java.util.Set<String> places1122() {
        return places1122;
    }

    /** Every key a 1.12.2 hook may have: many a place of 1.7.10's takes those of 1.12.2 too, by the same key. */
    public java.util.Set<String> placesFor1122() {
        if (places1122.isEmpty()) return places1122;
        java.util.Set<String> all = new java.util.HashSet<>(places);
        all.addAll(places1122);
        return all;
    }

    /** A game or library class above a shim class, or null. */
    public ClassInfo parent(String internalName) {
        return parents.get(internalName);
    }

    public static ShimIndex empty() {
        return new ShimIndex(new HashMap<>());
    }

    public ClassInfo get(String internalName) {
        return classes.get(internalName);
    }

    public boolean contains(String internalName) {
        return classes.containsKey(internalName);
    }

    public Collection<ClassInfo> all() {
        return classes.values();
    }

    public int size() {
        return classes.size();
    }

    public static ShimIndex read(InputStream in) throws IOException {
        Map<String, ClassInfo> classes = new HashMap<>();
        Map<String, ClassInfo> parents = new HashMap<>();
        java.util.Set<String> places = new java.util.HashSet<>(), places1122 = new java.util.HashSet<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            ClassInfo current = null;
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isEmpty()) continue;
                if (line.startsWith("H ")) { // a key can have spaces
                    places.add(line.substring(2));
                    continue;
                }
                if (line.startsWith("J ")) {
                    places1122.add(line.substring(2));
                    continue;
                }
                String[] p = line.split(" ");
                switch (p[0]) {
                    case "C", "P" -> {
                        List<String> ifaces = p[3].equals("-") ? List.of() : Arrays.asList(p[3].split(","));
                        current = new ClassInfo(p[1], p[2].equals("-") ? null : p[2], ifaces, Integer.parseInt(p[4]));
                        (p[0].equals("C") ? classes : parents).put(current.name, current);
                    }
                    case "M", "m" -> current.methods.put(p[1] + p[2], Integer.parseInt(p[3]));
                    case "F", "f" -> current.fields.put(p[1] + ":" + p[2], Integer.parseInt(p[3]));
                    default -> throw new IOException("Bad shim index line: " + line);
                }
            }
        }
        return new ShimIndex(classes, parents, places, places1122);
    }

    public void write(Writer out) throws IOException {
        BufferedWriter w = new BufferedWriter(out);
        write(w, classes, "C ", "M ", "F ");
        write(w, parents, "P ", "m ", "f ");
        for (String place : new java.util.TreeSet<>(places)) w.write("H " + place + "\n");
        for (String place : new java.util.TreeSet<>(places1122)) w.write("J " + place + "\n");
        w.flush();
    }

    private static void write(BufferedWriter w, Map<String, ClassInfo> classes, String type, String method, String field) throws IOException {
        for (ClassInfo c : new TreeMap<>(classes).values()) {
            w.write(type + c.name + " " + (c.superName == null ? "-" : c.superName) + " "
                    + (c.interfaces.isEmpty() ? "-" : String.join(",", c.interfaces)) + " " + c.access + "\n");
            for (var m : new TreeMap<>(c.methods).entrySet()) {
                int paren = m.getKey().indexOf('(');
                w.write(method + m.getKey().substring(0, paren) + " " + m.getKey().substring(paren) + " " + m.getValue() + "\n");
            }
            for (var f : new TreeMap<>(c.fields).entrySet()) {
                int colon = f.getKey().indexOf(':');
                w.write(field + f.getKey().substring(0, colon) + " " + f.getKey().substring(colon + 1) + " " + f.getValue() + "\n");
            }
        }
    }
}
