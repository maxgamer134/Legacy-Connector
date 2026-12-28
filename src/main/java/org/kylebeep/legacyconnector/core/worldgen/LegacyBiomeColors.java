package org.kylebeep.legacyconnector.core.worldgen;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.Biome;
import org.kylebeep.legacyconnector.core.WorldStateReset;

/**
 * The colours mods answer through Forge's {@code BiomeEvent.GetGrassColor}, {@code GetFoliageColor} and {@code GetWaterColor} (1.6.4 to 1.12.2). The
 * event was posted for every colour the client looked up, carried the colour it would use and might be answered differently each time (a mod's
 * season), often by a handler only the client registers. So it is asked where the modern biome gives its colour, never evaluated once into a data
 * pack. A lane is only added when one of its mods listens; without one a colour lookup reads an empty array and changes nothing.
 */
public final class LegacyBiomeColors {
    public enum Kind { GRASS, FOLIAGE, WATER }

    /** What one version's listeners make of a colour. */
    public interface Lane {
        /** The colour of the biome after the listeners, or {@code color} itself when none changes it (or the biome is none of the version's). */
        int apply(Kind kind, Identifier biome, int color);
    }

    /** A value and whether working it out reached the event. */
    public record Probe<T>(T value, boolean posts) {}

    private static final Lane[] NONE = {};
    private static final Lane[][] LANES = {NONE, NONE, NONE};
    private static volatile Lane[][] lanes = LANES.clone();
    private static final ThreadLocal<boolean[]> PROBE = new ThreadLocal<>();
    private static final java.util.concurrent.atomic.AtomicBoolean FAILED = new java.util.concurrent.atomic.AtomicBoolean();

    private LegacyBiomeColors() {}

    /** A mod of the lane listens for the kind of colour. */
    public static synchronized void add(Kind kind, Lane lane) {
        Lane[] old = lanes[kind.ordinal()];
        for (Lane l : old) if (l == lane) return;
        Lane[][] next = lanes.clone();
        next[kind.ordinal()] = java.util.Arrays.copyOf(old, old.length + 1);
        next[kind.ordinal()][old.length] = lane;
        lanes = next;
    }

    public static boolean listened(Kind kind) {
        return lanes[kind.ordinal()].length != 0;
    }

    /** The colour of a modern biome after the legacy listeners; {@code color} unchanged when there are none. */
    public static int color(Kind kind, Biome biome, int color) {
        if (!listened(kind) || !org.kylebeep.legacyconnector.core.LegacyConfig.biomeClimate()) return color;
        Identifier id = Ids.of(biome);
        return id == null ? color : color(kind, id, color);
    }

    static int color(Kind kind, Identifier biome, int color) {
        int out = color;
        for (Lane lane : lanes[kind.ordinal()]) {
            try {
                out = lane.apply(kind, biome, out);
            } catch (RuntimeException | LinkageError e) {
                if (FAILED.compareAndSet(false, true)) {
                    org.slf4j.LoggerFactory.getLogger("LegacyConnector/Biomes").warn("The {} colour of {} could not be asked of the legacy mods (logged once)", kind, biome, e);
                }
            }
        }
        return out;
    }

    /**
     * Works out a colour without posting its event: the shims' event methods ask {@link #probing} and answer the original colour. Tells the biomes
     * whose own colour method never reached the event (a fixed colour) from those it applied to, and keeps a listener's answer of the moment out of
     * the generated biomes.
     */
    public static <T> Probe<T> probe(Supplier<T> colour) {
        boolean[] outer = PROBE.get();
        boolean[] own = {false};
        PROBE.set(own);
        try {
            T value = colour.get();
            return new Probe<>(value, own[0]);
        } finally {
            if (outer == null) PROBE.remove();
            else PROBE.set(outer);
        }
    }

    /** Whether a {@link #probe} runs on this thread; it notes that the event would have been posted. */
    public static boolean probing() {
        boolean[] probe = PROBE.get();
        if (probe == null) return false;
        probe[0] = true;
        return true;
    }

    /** The grass colour of a climate without the game's colour map (a dedicated server loads none): the same blend of the map's three corners. */
    public static int unloadedGrass(double temperature, double humidity) {
        return gradient(temperature, humidity, 0x47CD33, 0xBFB755, 0x80B497);
    }

    /** As {@link #unloadedGrass}, for leaves. */
    public static int unloadedFoliage(double temperature, double humidity) {
        return gradient(temperature, humidity, 0x1ABF00, 0xAEA42A, 0x60A17B);
    }

    private static int gradient(double temperature, double humidity, int hotWet, int hotDry, int cold) {
        double t = Math.max(0.0, Math.min(1.0, temperature)), wet = Math.max(0.0, Math.min(1.0, humidity)) * t, dry = t - wet, chill = 1.0 - t;
        int out = 0;
        for (int shift = 16; shift >= 0; shift -= 8) {
            double c = wet * (hotWet >> shift & 255) + dry * (hotDry >> shift & 255) + chill * (cold >> shift & 255);
            out |= (int) Math.round(c) << shift;
        }
        return out;
    }

    /**
     * Writes a legacy biome's grass and foliage colour into the effects of its modern biome. A colour that is the colour map's own for the climate is
     * left out: the client then reads its map (and a resource pack's), and a dedicated server, which has no map, sends no colour made up without one.
     *
     * @param modifier the game's own modifier that works the grass out per block as the legacy class did ({@code swamp}, {@code dark_forest}), or null
     */
    public static void write(com.google.gson.JsonObject effects, int grass, int mapGrass, int foliage, int mapFoliage, String modifier) {
        effects.remove("grass_color_modifier");
        effects.remove("grass_color");
        effects.remove("foliage_color");
        if (modifier != null) effects.addProperty("grass_color_modifier", modifier);
        else if ((grass & 0xFFFFFF) != (mapGrass & 0xFFFFFF)) effects.addProperty("grass_color", grass & 0xFFFFFF);
        if ((foliage & 0xFFFFFF) != (mapFoliage & 0xFFFFFF)) effects.addProperty("foliage_color", foliage & 0xFFFFFF);
    }

    static synchronized void clear() {
        lanes = LANES.clone();
    }

    /** The registry names of the biome objects of the running server and of the client's world, which are different objects in one game. */
    static final class Ids {
        private record Known(Registry<Biome> server, Registry<Biome> client, Map<Biome, Identifier> ids) {}

        private static volatile Known known = new Known(null, null, Map.of());

        static {
            WorldStateReset.onWorldLeft(Ids::reset);
        }

        private static synchronized void reset() {
            known = new Known(null, null, Map.of());
        }

        static Identifier cached(Biome biome) {
            return known.ids.get(biome);
        }

        static Identifier of(Biome biome) {
            Identifier id = cached(biome);
            return id != null ? id : read(biome);
        }

        private static synchronized Identifier read(Biome biome) {
            var running = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
            Registry<Biome> server = running == null ? null : running.registryAccess().registry(Registries.BIOME).orElse(null);
            Registry<Biome> client = net.neoforged.fml.loading.FMLEnvironment.getDist().isClient() ? ClientSide.biomes() : null;
            return read(biome, server, client);
        }

        static synchronized Identifier read(Biome biome, Registry<Biome> server, Registry<Biome> client) {
            Known now = known;
            if (server != now.server || client != now.client) {
                Map<Biome, Identifier> ids = new IdentityHashMap<>();
                if (server != null) server.entrySet().forEach(e -> ids.put(e.getValue(), e.getKey().location()));
                if (client != null) client.entrySet().forEach(e -> ids.put(e.getValue(), e.getKey().location()));
                known = now = new Known(server, client, ids);
            }
            return now.ids.get(biome);
        }
    }

    private static final class ClientSide {
        static Registry<Biome> biomes() {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            return level == null ? null : level.registryAccess().registry(Registries.BIOME).orElse(null);
        }
    }
}
