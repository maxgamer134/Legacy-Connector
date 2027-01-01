package org.kylebeep.legacyconnector.loader.transform;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import org.kylebeep.legacyconnector.loader.mapping.SrgMethodOwners;

/**
 * What {@link SelfCallCollisions} asks about the game a Forge jar was built for: whether a game class had a method under an SRG id (a mod's method that has
 * its readable name was a method of the mod's own, since an override carries the id), and whether Forge itself declares one under its readable name (Forge's
 * additions have no id: a mod overrides them by name on purpose). It also knows which of 1.21.1's methods neither the old game nor Forge had
 * ({@link #isNew}): a mod's method of that name was its own too. Types are asked for as the jar names them.
 */
final class OldGameMethods {
    /** {@code tools/dev/gen_forge_own_names.py}: a Forge type, then {@code name+descriptor} it declares or {@code ^} and the game types it extends. */
    static final String FORGE = "legacyconnector/forward/forge-own-names.tsv";

    /**
     * {@code tools/dev/gen_new_game_methods.py}: a game class, the versions, the methods 1.21.1's class has that theirs did not; {@code -} takes back what a
     * superclass's row says.
     */
    static final String NEW = "legacyconnector/forward/new-game-methods.tsv.gz";
    /** The versions {@link #NEW} compares, oldest first; one between two of them takes the later one's rows, which leave out whatever came in between. */
    private static final List<String> COMPARED = List.of("1.13.2", "1.14.4", "1.15.2", "1.16.5", "1.17.1", "1.18.2", "1.19.2", "1.20.1");
    private static final Map<String, Map<String, Set<String>>> NEW_IN = new HashMap<>();

    private static volatile Map<String, Set<String>> forgeNames;
    private static volatile Map<String, List<String>> forgeSupers;

    private final SrgMethodOwners owners;
    private final UnaryOperator<String> mojang;
    private final Map<String, Set<String>> lineage = new HashMap<>();
    private final Map<String, Set<String>> added;
    private final Set<String> addedNames = new HashSet<>();
    private final Set<String> addedPlain = new HashSet<>();
    /** The jar's version, or empty in a table made by hand. */
    private String version = "";

    /** @param mojang the Mojang name of a class the jar names (the identity from 1.17 on), as {@code owners} names its owners */
    OldGameMethods(SrgMethodOwners owners, UnaryOperator<String> mojang) {
        this(owners, mojang, Map.of());
    }

    /** @param added the rows of {@link #NEW} for the jar's version */
    OldGameMethods(SrgMethodOwners owners, UnaryOperator<String> mojang, Map<String, Set<String>> added) {
        this.owners = owners;
        this.mojang = mojang;
        this.added = added;
        added.values().forEach(addedNames::addAll);
        for (String k : addedNames) addedPlain.add(k.substring(k.startsWith("-") ? 1 : 0, k.indexOf('(')));
    }

    /** For jars of {@code version}; null when the build has no table for it. */
    static OldGameMethods of(String version, Function<String, String> srgName, UnaryOperator<String> mojang) {
        SrgMethodOwners owners = SrgMethodOwners.get(version, srgName, mojang);
        if (owners == null) return null;
        OldGameMethods out = new OldGameMethods(owners, mojang, newSince(version));
        out.version = version;
        return out;
    }

    String version() {
        return version;
    }

    /** True when some game class had or got a method of this name: the names {@link #hadId} and {@link #isNew} can say yes to. */
    boolean knows(String name) {
        return addedPlain.contains(name) || owners.named(name);
    }

    /** True when some game class had or got this method. */
    boolean knows(String name, String desc) {
        return !owners.declaring(name, desc).isEmpty() || addedNames.contains(name + mojang(desc));
    }

    /** What 1.21.1 has that {@code version} (1.x or 1.x.y) had not, by class. */
    static synchronized Map<String, Set<String>> newSince(String version) {
        String row = null;
        for (String v : COMPARED) if (row == null && order(v) >= order(version)) row = v;
        if (row == null) return Map.of();
        String asked = row;
        return NEW_IN.computeIfAbsent(asked, v -> {
            Map<String, Set<String>> out = new HashMap<>();
            try (InputStream in = OldGameMethods.class.getClassLoader().getResourceAsStream(NEW)) {
                if (in == null) throw new IllegalStateException("missing " + NEW);
                BufferedReader r = new BufferedReader(new InputStreamReader(new java.util.zip.GZIPInputStream(in), StandardCharsets.UTF_8));
                for (String l; (l = r.readLine()) != null; ) {
                    String[] f = l.split("\t");
                    if (List.of(f[1].split(",")).contains(v)) out.computeIfAbsent(f[0], k -> new HashSet<>()).addAll(List.of(f[2].split(" ")));
                }
            } catch (IOException e) {
                throw new IllegalStateException("cannot read " + NEW, e);
            }
            return out;
        });
    }

    private static int order(String version) {
        String[] f = version.split("\\.");
        return Integer.parseInt(f[1]) * 100 + (f.length > 2 ? Integer.parseInt(f[2]) : 0);
    }

    /** Once every jar is translated. */
    static synchronized void releaseCaches() {
        NEW_IN.clear();
    }

    /** True when the game class {@code type}, or a game class above it, had a method with an SRG id whose readable name and descriptor these are. */
    boolean hadId(String type, String name, String desc) {
        Set<String> declaring = owners.declaring(name, desc);
        if (declaring.isEmpty()) return false;
        for (String t : lineage.computeIfAbsent(type, this::lineageOf)) if (declaring.contains(t)) return true;
        return false;
    }

    /**
     * True when 1.21.1 gives a class below the game classes {@code types} this method and none of them had it in the jar's version, neither from the game nor
     * from Forge: the mod's method of that name overrode nothing.
     */
    boolean isNew(java.util.Collection<String> types, String name, String desc) {
        String key = name + mojang(desc);
        if (!addedNames.contains(key)) return false;
        boolean out = false;
        for (String type : types) {
            for (String t : roots(type)) {
                if (added(t, key)) out = true;
                // the method is there today, but not as a new one
                else if (inherits(t, key)) return false;
            }
        }
        return out;
    }

    private boolean added(String type, String key) {
        Set<String> row = added.getOrDefault(type, Set.of());
        if (row.contains(key)) return true;
        if (row.contains("-" + key)) return false;
        for (String s : Mc1201Hierarchy.gameSupers(type)) if (added(s, key)) return true;
        return false;
    }

    private static boolean inherits(String type, String key) {
        var members = McMembers1201.get(type);
        if (members != null && members.methods().contains(key)) return true;
        for (String s : Mc1201Hierarchy.gameSupers(type)) if (inherits(s, key)) return true;
        return false;
    }

    private String mojang(String desc) {
        if (desc.indexOf('L') < 0) return desc;
        return new org.objectweb.asm.commons.Remapper() {
            @Override
            public String map(String internalName) {
                return mojang.apply(internalName);
            }
        }.mapMethodDesc(desc);
    }

    /** True when the Forge type {@code type} declares (or inherits from another Forge type) a method of its own with this name and descriptor. */
    static boolean forgeDeclares(String type, String name, String desc) {
        if (!type.startsWith("net/minecraftforge/") && !type.startsWith("cpw/mods/")) return false;
        if (forgeNames == null) readForge();
        return forgeNames.getOrDefault(type, Set.of()).contains(name + desc);
    }

    /** The class and all above it, by Mojang's names; above a class the game no longer has nothing is known. */
    private Set<String> lineageOf(String type) {
        Set<String> out = new HashSet<>();
        Deque<String> todo = new ArrayDeque<>(roots(type));
        while (!todo.isEmpty()) {
            String t = todo.pop();
            if (out.add(t)) todo.addAll(Mc1201Hierarchy.gameSupers(t));
        }
        return out;
    }

    /** The type by Mojang's name, and the game classes a Forge type extends. */
    private List<String> roots(String type) {
        if (forgeSupers == null) readForge();
        List<String> out = new java.util.ArrayList<>(List.of(mojang.apply(type)));
        for (String s : forgeSupers.getOrDefault(type, List.of())) out.add(mojang.apply(s));
        return out;
    }

    private static synchronized void readForge() {
        if (forgeNames != null) return;
        Map<String, Set<String>> names = new HashMap<>();
        Map<String, List<String>> supers = new HashMap<>();
        try (InputStream in = OldGameMethods.class.getClassLoader().getResourceAsStream(FORGE)) {
            if (in == null) throw new IllegalStateException("missing " + FORGE);
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String l; (l = r.readLine()) != null; ) {
                if (l.isBlank() || l.startsWith("#")) continue;
                String[] f = l.split("\t");
                if (f[1].equals("^")) supers.put(f[0], List.of(f[2].split(",")));
                else names.computeIfAbsent(f[0], k -> new HashSet<>()).add(f[1]);
            }
        } catch (IOException e) {
            throw new IllegalStateException("cannot read " + FORGE, e);
        }
        forgeSupers = supers;
        forgeNames = names;
    }
}
