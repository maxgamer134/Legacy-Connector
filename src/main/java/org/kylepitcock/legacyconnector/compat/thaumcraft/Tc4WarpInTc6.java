package org.kylepitcock.legacyconnector.compat.thaumcraft;

import java.lang.reflect.Method;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * MOD-SPECIFIC (Thaumcraft 4 warp as Thaumcraft 6 warp; loader side: {@code transform/compat/WarpPoolMerge}, which makes TC4's
 * {@code PlayerKnowledge} warp methods call these). Warp did not change between the versions, so it is one pool, the newer version's:
 * TC4 permanent warp is TC6 {@code PERMANENT}, sticky is {@code NORMAL}, temporary is {@code TEMPORARY}, and both mods' warp events
 * share TC6's counter (an event of either version uses it up, so the two do not double the rate). A player's TC4 warp saved before is
 * moved into TC6 on first use. Without TC6 (or for a player not on this server, the client's copy) TC4's own maps are used.
 */
public final class Tc4WarpInTc6 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/ThaumcraftWarp");
    private static final String[] PREFIXES = {"", "legacyconnector_relocated.sbs_1_12_2."};
    private static volatile Tc6 tc6;
    private static volatile boolean tc6Missing;

    private Tc4WarpInTc6() {}

    // ------------------------------------------------------------------ TC4's methods

    public static int getWarpPerm(Object k, String name) {
        Object w = warp(k, name);
        return w != null ? get(w, "PERMANENT") : map(k, "warp", name);
    }

    public static int getWarpSticky(Object k, String name) {
        Object w = warp(k, name);
        return w != null ? get(w, "NORMAL") : map(k, "warpSticky", name);
    }

    public static int getWarpTemp(Object k, String name) {
        Object w = warp(k, name);
        return w != null ? get(w, "TEMPORARY") : map(k, "warpTemp", name);
    }

    public static int getWarpTotal(Object k, String name) {
        return getWarpPerm(k, name) + getWarpSticky(k, name) + getWarpTemp(k, name);
    }

    public static int getWarpCounter(Object k, String name) {
        Object w = warp(k, name);
        if (w == null) return map(k, "warpCount", name);
        try {
            return (Integer) tc6.getCounter.invoke(w);
        } catch (ReflectiveOperationException e) {
            return 0;
        }
    }

    public static void setWarpCounter(Object k, String name, int value) {
        Object w = warp(k, name);
        if (w == null) {
            put(k, "warpCount", name, value);
            return;
        }
        try {
            tc6.setCounter.invoke(w, value);
        } catch (ReflectiveOperationException e) {
            // keep TC6's counter
        }
    }

    public static void setWarpPerm(Object k, String name, int v) {
        set(k, name, "warp", "PERMANENT", v);
    }

    public static void setWarpSticky(Object k, String name, int v) {
        set(k, name, "warpSticky", "NORMAL", v);
    }

    public static void setWarpTemp(Object k, String name, int v) {
        set(k, name, "warpTemp", "TEMPORARY", v);
    }

    public static void addWarpPerm(Object k, String name, int v) {
        setWarpPerm(k, name, Math.max(0, getWarpPerm(k, name) + v));
    }

    public static void addWarpSticky(Object k, String name, int v) {
        setWarpSticky(k, name, Math.max(0, getWarpSticky(k, name) + v));
    }

    public static void addWarpTemp(Object k, String name, int v) {
        setWarpTemp(k, name, Math.max(0, getWarpTemp(k, name) + v));
    }

    // ------------------------------------------------------------------ the pool

    private static void set(Object k, String name, String field, String type, int v) {
        Object w = warp(k, name);
        if (w == null) {
            put(k, field, name, v);
            return;
        }
        try {
            tc6.set.invoke(w, tc6.type(type), v);
            sync(w, name);
        } catch (ReflectiveOperationException e) {
            put(k, field, name, v);
        }
    }

    private static int get(Object w, String type) {
        try {
            return (Integer) tc6.get.invoke(w, tc6.type(type));
        } catch (ReflectiveOperationException e) {
            return 0;
        }
    }

    /** TC6's warp of the named player on this server (TC4 warp saved before moved into it), or null. */
    private static Object warp(Object knowledge, String name) {
        if (name == null) return null;
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return null;
        ServerPlayer modern = server.getPlayerList().getPlayerByName(name);
        if (modern == null) return null;
        Tc6 t = tc6(knowledge);
        if (t == null) return null;
        try {
            Object player = org.kylepitcock.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(modern);
            Object w = t.getWarp.invoke(null, player);
            if (w != null) migrate(knowledge, name, w);
            return w;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** TC4 warp the player had before TC6 ran: added to TC6's once, TC4's maps emptied. */
    private static void migrate(Object knowledge, String name, Object w) throws ReflectiveOperationException {
        String[][] kinds = {{"warp", "PERMANENT"}, {"warpSticky", "NORMAL"}, {"warpTemp", "TEMPORARY"}};
        boolean moved = false;
        for (String[] kind : kinds) {
            int old = map(knowledge, kind[0], name);
            if (old == 0) continue;
            tc6.add.invoke(w, tc6.type(kind[1]), old);
            put(knowledge, kind[0], name, 0);
            moved = true;
        }
        if (moved) {
            LOG.info("Moved {}'s Thaumcraft 4 warp into Thaumcraft 6's", name);
            sync(w, name);
        }
    }

    private static void sync(Object w, String name) {
        try {
            var server = ServerLifecycleHooks.getCurrentServer();
            ServerPlayer modern = server == null ? null : server.getPlayerList().getPlayerByName(name);
            if (modern == null) return;
            tc6.sync.invoke(w, org.kylepitcock.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(modern));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            // synced with TC6's next own update
        }
    }

    @SuppressWarnings("unchecked")
    private static int map(Object knowledge, String field, String name) {
        try {
            Map<String, Integer> m = (Map<String, Integer>) knowledge.getClass().getField(field).get(knowledge);
            Integer v = m == null || name == null ? null : m.get(name);
            return v == null ? 0 : v;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return 0;
        }
    }

    @SuppressWarnings("unchecked")
    private static void put(Object knowledge, String field, String name, int value) {
        try {
            Map<String, Integer> m = (Map<String, Integer>) knowledge.getClass().getField(field).get(knowledge);
            if (m != null && name != null) m.put(name, value);
        } catch (ReflectiveOperationException | RuntimeException e) {
            // nothing to write to
        }
    }

    /** TC6's warp capability access. */
    private record Tc6(Method getWarp, Method get, Method set, Method add, Method getCounter, Method setCounter, Method sync, Class<?> types) {
        Object type(String name) {
            for (Object c : types.getEnumConstants()) if (((Enum<?>) c).name().equals(name)) return c;
            throw new IllegalArgumentException(name);
        }
    }

    private static Tc6 tc6(Object knowledge) {
        Tc6 t = tc6;
        if (t != null || tc6Missing) return t;
        synchronized (Tc4WarpInTc6.class) {
            if (tc6 != null || tc6Missing) return tc6;
            ClassLoader loader = knowledge.getClass().getClassLoader();
            for (String prefix : PREFIXES) {
                try {
                    Class<?> caps = Class.forName(prefix + "thaumcraft.api.capabilities.ThaumcraftCapabilities", true, loader);
                    Class<?> warp = Class.forName(prefix + "thaumcraft.api.capabilities.IPlayerWarp", false, loader);
                    Class<?> types = Class.forName(prefix + "thaumcraft.api.capabilities.IPlayerWarp$EnumWarpType", false, loader);
                    Method sync = null;
                    for (Method m : warp.getMethods()) if (m.getName().equals("sync") && m.getParameterCount() == 1) sync = m;
                    tc6 = new Tc6(caps.getMethod("getWarp", legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.class),
                            warp.getMethod("get", types), warp.getMethod("set", types, int.class), warp.getMethod("add", types, int.class),
                            warp.getMethod("getCounter"), warp.getMethod("setCounter", int.class), sync, types);
                    LOG.info("Thaumcraft 4's warp is Thaumcraft 6's warp (one pool)");
                    return tc6;
                } catch (ClassNotFoundException | NoSuchMethodException | LinkageError e) {
                    // not this prefix
                }
            }
            tc6Missing = true;
            return null;
        }
    }
}
