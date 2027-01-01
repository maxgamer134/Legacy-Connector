package org.kylebeep.legacyconnector.core.worldgen;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import org.slf4j.LoggerFactory;

/**
 * The name of a world's type on a client, as the mods of each old version know it. Up to 1.15.2 the packets of joining and of changing the dimension held it, and
 * mods' client code asks for it (a sky of its own, the height of the clouds); today's packets only tell a flat world and a debug world.
 */
public final class ToldWorldType {
    private static final Map<String, Function<MinecraftServer, String>> ASKED = new ConcurrentHashMap<>();
    private static volatile Map<String, String> told = Map.of();
    /** What each level of the client was made with: it keeps that while the player leaves. */
    private static final Map<Level, Map<String, String>> LEVELS = Collections.synchronizedMap(new WeakHashMap<>());

    private ToldWorldType() {}

    /** How a server knows the type's name for the mods of {@code version}. */
    public static void ask(String version, Function<MinecraftServer, String> name) {
        ASKED.put(version, name);
    }

    /** What a joining client is told. */
    public static CompoundTag toSend(MinecraftServer server) {
        CompoundTag out = new CompoundTag();
        if (server == null) return out;
        ASKED.forEach((version, ask) -> {
            try {
                String name = ask.apply(server);
                if (name != null) out.putString(version, name);
            } catch (RuntimeException | LinkageError e) {
                LoggerFactory.getLogger("LegacyConnector/WorldTypes").error("The type of this world for {} mods cannot be told to a joining client", version, e);
            }
        });
        return out;
    }

    /** On the client, before its first level is made. */
    public static void onServers(CompoundTag names) {
        Map<String, String> now = new HashMap<>();
        for (String version : names.getAllKeys()) if (names.contains(version, Tag.TAG_STRING)) now.put(version, names.getString(version));
        told = Map.copyOf(now);
    }

    public static void onLeft() {
        told = Map.of();
    }

    /** The name the client's {@code level} was made with; null when its server did not say. */
    public static String name(String version, Level level) {
        return of(level).get(version);
    }

    /** A mod changes the type its client sees. */
    public static void set(String version, Level level, String name) {
        of(level).put(version, name);
    }

    private static Map<String, String> of(Level level) {
        return LEVELS.computeIfAbsent(level, l -> new ConcurrentHashMap<>(told));
    }

    /** Whether the game's own packet told the client's {@code level} a flat world. */
    public static boolean flat(Level level) {
        return level.isClientSide && ClientOnly.flat(level);
    }

    /** Client classes, loaded on a client only. */
    private static final class ClientOnly {
        static boolean flat(Level level) {
            // 1 in a flat world, 1/32 in any other
            return level instanceof net.minecraft.client.multiplayer.ClientLevel c && c.getLevelData() != null && c.getLevelData().getClearColorScale() == 1.0F;
        }
    }
}
