package org.kylebeep.legacyconnector.v1_15_2.migrate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.core.ServerDimensions;
import org.kylebeep.legacyconnector.core.WorldNotes;
import org.kylebeep.legacyconnector.core.WorldStateReset;
import org.kylebeep.legacyconnector.core.flags.Flags;

/**
 * The numbers 1.13 to 1.15 mods know dimensions by ({@code DimensionType.getId()}), which they write into their own data. Forge 25 to 31 kept them with the
 * world ({@code DimensionManager.writeRegistry}: {@code forge.dims} in {@code level.dat}): a name keeps its number, that of a mod which is missing is given
 * to nobody else, and a new name gets the lowest free one. Read from there in a world of the original game ({@link WorldNotes}), and saved with the world
 * since. The client of a server elsewhere is told the server's.
 */
public final class DimensionNumbers1152 implements WorldNotes.Lane {
    /** The first number after the end's. */
    static final int FIRST = 2;

    /** Of the open world, the game's three left out; guarded by this class. */
    private static final Map<String, Integer> NUMBERS = new HashMap<>();
    private static final Map<Integer, String> NAMES = new HashMap<>();
    /** On the client of a server elsewhere: what it sent. */
    private static Set<String> servers = Set.of();
    private static boolean opened;

    /** The running server's dimensions other than the game's three; null without a server (replaced by tests). */
    static volatile Supplier<Set<ResourceLocation>> levels = ServerDimensions::added;

    static {
        WorldStateReset.onServerStopped(DimensionNumbers1152::forget);
        // a player who leaves a world of this game: its server still saves it, with the numbers
        WorldStateReset.onClientLogout(() -> {
            if (levels.get() == null) forget();
        });
    }

    private final Supplier<Boolean> installed;

    public DimensionNumbers1152() {
        this(() -> {
            String sources = Flags.FORGE1201_SOURCES.get("");
            return sources.contains("=1.15.2") || sources.contains("=1.14.4") || sources.contains("=1.13.2");
        });
    }

    DimensionNumbers1152(Supplier<Boolean> installed) {
        this.installed = installed;
    }

    static synchronized void forget() {
        NUMBERS.clear();
        NAMES.clear();
        servers = Set.of();
        opened = false;
    }

    static synchronized int number(ResourceLocation name) {
        String key = name.toString();
        Integer known = NUMBERS.get(key);
        if (known != null) return known;
        int next = FIRST;
        while (NAMES.containsKey(next)) next++;
        put(key, next);
        return next;
    }

    /** The name a number belongs to, also when its mod is missing; null: nobody's. */
    static synchronized ResourceLocation name(int number) {
        String name = NAMES.get(number);
        return name == null ? null : ResourceLocation.tryParse(name);
    }

    static synchronized boolean ofServer(ResourceLocation name) {
        return servers.contains(name.toString());
    }

    private static void put(String name, int number) {
        if (number < FIRST || NUMBERS.containsKey(name) || NAMES.containsKey(number)) return;
        NUMBERS.put(name, number);
        NAMES.put(number, name);
    }

    /** The mods' dimensions in the order they were registered, then the others of the server by name. */
    private static void numberAll(Set<ResourceLocation> there) {
        for (ResourceLocation name : LegacyDimensionType1152.ofMods().keySet()) number(name);
        if (there == null) return;
        List<ResourceLocation> others = new ArrayList<>(there);
        others.sort(null);
        for (ResourceLocation name : others) number(name);
    }

    /** Before mods hear that the server starts: they may ask for a number there. */
    public static void onServerStarting() {
        open(WorldNotes.savedDimensions(WorldNotes.NUMBERED));
    }

    private static void open(Map<String, Integer> saved) {
        Set<ResourceLocation> there = levels.get();
        synchronized (DimensionNumbers1152.class) {
            if (opened) return;
            forget();
            opened = true;
            saved.forEach(DimensionNumbers1152::put);
            numberAll(there);
        }
    }

    @Override
    public boolean installed(String version) {
        return installed.get();
    }

    @Override
    public void modernDimensions(Map<String, Integer> numbers) {
        open(numbers);
    }

    @Override
    public Map<String, Integer> modernDimensions() {
        open(WorldNotes.savedDimensions(WorldNotes.NUMBERED)); // a file written before the start
        Set<ResourceLocation> there = levels.get();
        synchronized (DimensionNumbers1152.class) {
            numberAll(there);
            return new TreeMap<>(NUMBERS);
        }
    }

    @Override
    public Map<String, Integer> sentDimensions() {
        Set<ResourceLocation> there = levels.get();
        if (there == null) return Map.of();
        Map<String, Integer> out = modernDimensions();
        out.keySet().removeIf(name -> !there.contains(ResourceLocation.tryParse(name)));
        return out;
    }

    @Override
    public void serversDimensions(Map<String, Integer> numbers) {
        synchronized (DimensionNumbers1152.class) {
            forget();
            numbers.forEach(DimensionNumbers1152::put);
            servers = Set.copyOf(NUMBERS.keySet());
        }
    }

    /** Also called when another world's file is read; the running world keeps its numbers until its server has stopped. */
    @Override
    public void clear() {
        if (levels.get() == null) forget();
    }
}
