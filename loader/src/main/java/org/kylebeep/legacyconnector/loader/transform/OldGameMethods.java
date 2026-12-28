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
 * additions have no id: a mod overrides them by name on purpose). Types are asked for as the jar names them.
 */
final class OldGameMethods {
    /** {@code tools/dev/gen_forge_own_names.py}: a Forge type, then {@code name+descriptor} it declares or {@code ^} and the game types it extends. */
    static final String FORGE = "legacyconnector/forward/forge-own-names.tsv";

    private static volatile Map<String, Set<String>> forgeNames;
    private static volatile Map<String, List<String>> forgeSupers;

    private final SrgMethodOwners owners;
    private final UnaryOperator<String> mojang;
    private final Map<String, Set<String>> lineage = new HashMap<>();

    /** @param mojang the Mojang name of a class the jar names (the identity from 1.17 on), as {@code owners} names its owners */
    OldGameMethods(SrgMethodOwners owners, UnaryOperator<String> mojang) {
        this.owners = owners;
        this.mojang = mojang;
    }

    /** For jars of {@code version}; null when the build has no table for it. */
    static OldGameMethods of(String version, Function<String, String> srgName, UnaryOperator<String> mojang) {
        SrgMethodOwners owners = SrgMethodOwners.get(version, srgName, mojang);
        return owners == null ? null : new OldGameMethods(owners, mojang);
    }

    /** True when the game class {@code type}, or a game class above it, had a method with an SRG id whose readable name and descriptor these are. */
    boolean hadId(String type, String name, String desc) {
        Set<String> declaring = owners.declaring(name, desc);
        if (declaring.isEmpty()) return false;
        for (String t : lineage.computeIfAbsent(type, this::lineageOf)) if (declaring.contains(t)) return true;
        return false;
    }

    /** True when the Forge type {@code type} declares (or inherits from another Forge type) a method of its own with this name and descriptor. */
    static boolean forgeDeclares(String type, String name, String desc) {
        if (!type.startsWith("net/minecraftforge/") && !type.startsWith("cpw/mods/")) return false;
        if (forgeNames == null) readForge();
        return forgeNames.getOrDefault(type, Set.of()).contains(name + desc);
    }

    /** The class and all above it, by Mojang's names; above a class the game no longer has nothing is known. */
    private Set<String> lineageOf(String type) {
        if (forgeSupers == null) readForge();
        Set<String> out = new HashSet<>();
        Deque<String> todo = new ArrayDeque<>();
        todo.add(mojang.apply(type));
        for (String s : forgeSupers.getOrDefault(type, List.of())) todo.add(mojang.apply(s));
        while (!todo.isEmpty()) {
            String t = todo.pop();
            if (out.add(t)) todo.addAll(Mc1201Hierarchy.gameSupers(t));
        }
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
