package org.kylebeep.legacyconnector.core.swap;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.kylebeep.legacyconnector.core.flags.Flags;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The class swaps legacy coremods made ({@code coremod-swaps-<mc>.txt}, written by the loader's {@code CoremodClassSwaps}): Minecraft constructed as a
 * subclass from a mod. The run time gives the legacy view of such a game object that class ({@code PlayerSwaps1122}) and forwards the methods the class
 * overrides ({@link PlayerSwapRuntime}).
 */
public final class ClassSwaps {
    private static final Logger LOG = LoggerFactory.getLogger("Legacy Connector");

    /** One swap of the loader's list. */
    public record Swap(String mc, String kind, String vanilla, String mod, String site, String ctorDesc) {}

    private static final Map<String, Swap> BY_VANILLA = new HashMap<>();
    private static final List<Swap> ALL = new ArrayList<>();
    /** The game's items a coremod had made as a mod's class, by version and registry name ({@code mc|name}). */
    private static final Map<String, Swap> ITEMS = new java.util.concurrent.ConcurrentHashMap<>();
    /** The versions ({@link #host}) with a swap the run time can replay. */
    private static final java.util.Set<String> LISTED = java.util.concurrent.ConcurrentHashMap.newKeySet();
    /**
     * Minecraft classes (SRG) a coremod changed in place, by version ({@code mc|class}), with the methods the swap slots reach on their shim class
     * ({@code name/arity}, shim names; loader {@code CoremodInPlaceSwaps}): the coremod mixin on the shim class runs the transformer's code there.
     */
    private static final Map<String, java.util.Set<String>> IN_PLACE = new HashMap<>();
    /** Minecraft classes, as in {@link #IN_PLACE}, with the methods a coremod only put code into at the start or before the returns: no swap, but another answer. */
    private static final Map<String, java.util.Set<String>> ENDS = new HashMap<>();
    /**
     * Whether any version has a swap the run time can replay (cheap test of the hot mixin handlers). Set while the lists are read, and by {@link #activate} when a
     * mod registers with a player hook API the layer provides itself (mods load before any player exists).
     */
    public static boolean ACTIVE;
    /** Whether a swap names a class other than a player's (the entity handlers then look at every entity, else only at players). */
    public static final boolean NON_PLAYER;

    static {
        load();
        ACTIVE = BY_VANILLA.size() > 0 || !IN_PLACE.isEmpty();
        NON_PLAYER = BY_VANILLA.values().stream().anyMatch(s -> !s.vanilla().contains("Player"));
    }

    private ClassSwaps() {}

    /** Turns the player's swap handlers on for hooks that come from no coremod (the 1.0 to 1.4.7 player hook API, {@code PlayerHooks}). */
    public static void activate() {
        ACTIVE = true;
    }

    private static void load() {
        String files = Flags.COREMOD_HOOKS.get();
        if (files == null || files.equals("unset")) return;
        for (String file : files.split(java.util.regex.Pattern.quote(java.io.File.pathSeparator))) {
            try {
                Path hooks = Path.of(file);
                String name = hooks.getFileName().toString();
                if (!name.startsWith("coremod-hooks-")) continue;
                String mc = name.substring("coremod-hooks-".length(), name.length() - ".txt".length());
                Path swaps = hooks.resolveSibling(name.replace("coremod-hooks-", "coremod-swaps-"));
                if (!Files.isRegularFile(swaps)) continue;
                read(mc, Files.readAllLines(swaps, StandardCharsets.UTF_8));
            } catch (java.io.IOException | RuntimeException e) {
                LOG.warn("The coremod class swap list {} could not be read: {}", file, e.toString());
            }
        }
    }

    /**
     * The lines of one version's swap list. 1.6.4, 1.5.2 and 1.4.7 mods (1.2.5 ones as 1.4.7 mods) run on the 1.7.10 shim, so their coremods' swaps
     * are 1.7.10's: the player classes they change in place are the 1.7.10 shim player classes the 1.7.10 player swaps dispatch to (Player API
     * 1.6.4's in-place swaps were listed under 1.6.4, which no swap runtime asks for, and Smart Moving 14.6's overrides never ran).
     */
    static void read(String mc, List<String> lines) {
        String host = host(mc);
        for (String line : lines) {
            String[] p = line.split("\t", -1);
            if (p.length < 5) continue;
            Swap swap = new Swap(mc, p[0], p[1], p[2], p[3], p[4]);
            ALL.add(swap);
            if (swap.kind().equals("item")) ITEMS.putIfAbsent(host + "|" + swap.site(), swap);
            if (swap.kind().equals("new") && (host.equals("1.7.10") || host.equals("1.12.2"))) {
                BY_VANILLA.putIfAbsent(host + "|" + swap.vanilla(), swap);
                LISTED.add(host);
            }
            if (swap.kind().equals("inplace")) {
                IN_PLACE.computeIfAbsent(host + "|" + swap.vanilla(), k -> new java.util.HashSet<>()).add(swap.site());
                LISTED.add(host);
            }
            if (swap.kind().equals("ends")) ENDS.computeIfAbsent(host + "|" + swap.vanilla(), k -> new java.util.HashSet<>()).add(swap.site());
        }
    }

    /** The methods ({@code name/arity}) of the Minecraft class that a coremod of the version replaced, or put code into at the start or before the returns. */
    public static java.util.Set<String> changed(String mc, String vanilla) {
        java.util.Set<String> out = new java.util.HashSet<>(inPlace(mc, vanilla));
        out.addAll(ENDS.getOrDefault(mc + "|" + vanilla, java.util.Set.of()));
        return out;
    }

    /** The Minecraft classes (internal names, SRG) of the version with such methods. */
    public static List<String> changedClasses(String mc) {
        java.util.Set<String> out = new java.util.TreeSet<>(inPlaceClasses(mc));
        for (String key : ENDS.keySet()) if (key.startsWith(mc + "|")) out.add(key.substring(mc.length() + 1));
        return new ArrayList<>(out);
    }

    /** The version whose shim hosts a version's mods: 1.7.10 for 1.6.4, 1.5.2 and 1.4.7; the version itself otherwise. */
    public static String host(String mc) {
        return switch (mc) {
            case "1.6.4", "1.5.2", "1.4.7" -> "1.7.10";
            default -> mc;
        };
    }

    /** The swap of a Minecraft class (internal name, SRG) in a version's list, or null. */
    public static Swap find(String mc, String vanilla) {
        return BY_VANILLA.get(mc + "|" + vanilla);
    }

    /** The swap of one of the game's items (its registry name without the namespace), or null; its constructor descriptor is followed by the constant arguments. */
    public static Swap item(String mc, String name) {
        return ITEMS.get(mc + "|" + name);
    }

    /** The methods ({@code name/arity}) a coremod of the version changed or added in place on the Minecraft class (internal name, SRG); empty if none. */
    public static java.util.Set<String> inPlace(String mc, String vanilla) {
        return IN_PLACE.getOrDefault(mc + "|" + vanilla, java.util.Set.of());
    }

    /** The Minecraft classes (internal names, SRG) of the version with in-place swaps. */
    public static List<String> inPlaceClasses(String mc) {
        List<String> out = new ArrayList<>();
        for (String key : IN_PLACE.keySet()) if (key.startsWith(mc + "|")) out.add(key.substring(mc.length() + 1));
        java.util.Collections.sort(out);
        return out;
    }

    /** Whether the version has any swap the run time can replay. */
    public static boolean listed(String mc) {
        return LISTED.contains(mc);
    }

    /** Whether any version has an in-place swap. */
    public static boolean anyInPlace() {
        return !IN_PLACE.isEmpty();
    }

    /** Every swap listed, whether or not the run time can replay it. */
    public static List<Swap> all() {
        return ALL;
    }
}
