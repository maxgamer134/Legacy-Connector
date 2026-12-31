package org.kylebeep.legacyconnector.v1_6_4.bridge;

import org.kylebeep.legacyconnector.core.flags.Flags;

/**
 * Whether Minecraft 1.2.5 hosting is on in this session: the loader sets the system property when it accepts a 1.2.5 jar (toggle
 * {@code versions.minecraft125}, see {@code Mc125Jars.enabled()} in the loader, the one place that decides). Run-time code that only
 * 1.2.5 mods need but that sits on a path every version uses asks this, so with the toggle off it stays inert.
 */
public final class Mc125Host {
    /** The property name (tests set it); the switch is {@link Flags#MC125_ACTIVE}. */
    public static final String PROPERTY = Flags.MC125_ACTIVE.property();

    private Mc125Host() {}

    /** Named modules (one per translated jar: all of them share the game's class loader) or, for classes in no named module, class loaders. */
    private static final java.util.Set<Object> SINGLE_WORLD = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** The main class of a 1.2.5 mod: Minecraft 1.2.5 single player had ONE world, so its item/entity logic must run once (on the server side here). */
    public static void registerSingleWorld(Class<?> mainClass) {
        Object key = mainClass == null ? null : key(mainClass);
        if (key != null) SINGLE_WORLD.add(key);
    }

    private static Object key(Class<?> cls) {
        return cls.getModule().isNamed() ? cls.getModule() : cls.getClassLoader();
    }

    private static boolean singleWorldClass(Class<?> cls) {
        Object key = key(cls);
        return key != null && SINGLE_WORLD.contains(key);
    }

    /** Whether a class is from a 1.2.5 or older mod. */
    static boolean singleWorldType(Class<?> cls) {
        return singleWorldClass(cls);
    }

    /** Whether a mod of Minecraft 1.2.5 or older has begun to load. */
    public static boolean hasMods() {
        return !SINGLE_WORLD.isEmpty();
    }

    /** Whether the class is from a jar for Minecraft 1.2.5 or older: a mod's, or a library's beside it, which has no main class of its own. */
    public static boolean isModClass(Class<?> cls) {
        return !isOwn(cls.getName())
                && (singleWorldClass(cls) || org.kylebeep.legacyconnector.core.LegacyMods.isPre13(org.kylebeep.legacyconnector.util.LegacyCallers.writtenFor(cls)));
    }

    /** Whether the mod code that called the layer is a 1.2.5 mod's: the nearest class on the stack that is neither the layer's nor the JDK's. */
    public static boolean singleWorldCaller() {
        if (SINGLE_WORLD.isEmpty() || Flags.MC125_CLIENT_CALLBACKS.on()) return false;
        return StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk(frames -> frames.map(StackWalker.StackFrame::getDeclaringClass)
                .filter(c -> !isOwn(c.getName())).findFirst().map(Mc125Host::singleWorldClass).orElse(false));
    }

    private static boolean isOwn(String name) {
        return name.startsWith("legacyconnector.") || name.startsWith("org.kylebeep.legacyconnector.") || name.startsWith("java.") || name.startsWith("jdk.");
    }

    /** Whether this legacy object's class is from a 1.2.5 mod (its callbacks run only on the logical server, not again on the client world). */
    public static boolean singleWorld(Object legacy) {
        if (Flags.MC125_CLIENT_CALLBACKS.on()) return false; // dev switch for A/B checks (read live, settable from a script)
        return !SINGLE_WORLD.isEmpty() && legacy != null && singleWorldClass(legacy.getClass());
    }

    /**
     * {@code world.isRemote} as a 1.2.5 mod sees it (the loader rewrites the field reads of 1.2.5 jars to this): Minecraft 1.2.5 single player had one
     * world and it was not remote. The single-player client world reads as local while the integrated server's thread runs the mod (item, block and
     * tile entity callbacks that reach the world through {@code Minecraft.theWorld}), and while a GUI of such a mod runs, which holds the server's objects
     * ({@link SingleWorldGuis}): IndustrialCraft 2's machines show their charge and progress only in a world that is not remote.
     */
    public static boolean isRemote(legacyconnector.v1_7_10.net.minecraft.world.World world) {
        if (world == null && onServerThread()) return false; // the server ticks before the client has its world: in 1.2.5 there was the one, local world
        if (!world.isRemote) return false;
        if (!(world instanceof legacyconnector.v1_7_10.net.minecraft.client.multiplayer.WorldClient)) return true;
        return !onServerThread() && !(SingleWorldUse.inGui() && singlePlayer());
    }

    private static boolean singlePlayer() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server != null && !server.isDedicatedServer();
    }

    private static boolean onServerThread() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server != null && !server.isDedicatedServer() && server.isSameThread();
    }

    public static boolean active() {
        return Flags.MC125_ACTIVE.on();
    }
}
