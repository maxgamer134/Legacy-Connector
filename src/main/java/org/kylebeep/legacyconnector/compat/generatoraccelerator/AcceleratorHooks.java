package org.kylebeep.legacyconnector.compat.generatoraccelerator;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * What the layer tells Generator Accelerator 2, which runs the steps of chunk generation on several threads. All of it through that mod's own entry points,
 * by reflection: a version without them generates as it does with a mod it does not know, which is slower and still right.
 * No Minecraft class may be named here outside {@link #start}: {@link #knownMixins} runs while mixins are being prepared.
 */
public final class AcceleratorHooks {
    public static final String MOD_ID = "generatoraccelerator2";
    private static final String PACKAGE = "dev.denismasterherobrine.generatoraccelerator2.";
    private static final String TASKS = "org.kylebeep.legacyconnector.mixin.ChunkStatusTasksLegacy1201Mixin";
    private static final String GUARD = "org.kylebeep.legacyconnector.mixin.ChunkStatusTasksLegacyGuardMixin";

    private AcceleratorHooks() {}

    /** A handler of ours in a place that mod checks before it hands the place to another thread: its name for the place, the mixin, the handler. */
    record Known(String hook, String mixin, String handler, String what) {}

    /**
     * It gives only the generator's call of surface and carvers to another thread, with every wrapper around that call. Ours guard the call and run old
     * mods' hooks right around it, so they do on that thread what they did on the first. The one at the head stays where it was.
     */
    static final List<Known> KNOWN = List.of(
            new Known("scheduling.surfaceStep", GUARD, "legacyconnector$surface", "Old mods' surfaces are guarded on the thread that builds them."),
            new Known("scheduling.surfaceStep", TASKS, "legacyconnector$enterStage", "Old mods are asked before the surface step, as without it."),
            new Known("scheduling.carverStep", GUARD, "legacyconnector$carvers", "Old mods' carvers are guarded on the thread that runs them."),
            new Known("scheduling.carverStep", TASKS, "legacyconnector$enterStage", "Old mods are asked before the carver step, as without it."));

    /** From a mixin plugin's {@code onLoad}, before the classes concerned are loaded: {@link #KNOWN}. Without it surface and carvers stay on one thread. */
    public static void knownMixins() {
        try {
            ClassLoader loader = AcceleratorHooks.class.getClassLoader();
            Class<?> entry = Class.forName(PACKAGE + "compat.KnownMixins$Entry", true, loader);
            Method register = Class.forName(PACKAGE + "compat.KnownMixins", true, loader).getMethod("register", entry, BooleanSupplier.class);
            var make = entry.getConstructor(String.class, String.class, String.class, Set.class, String.class);
            for (Known k : KNOWN) {
                register.invoke(null, make.newInstance("legacyconnector", k.hook(), k.mixin(), Set.of(k.handler()), k.what()), (BooleanSupplier) () -> true);
            }
        } catch (ClassNotFoundException e) {
            // not installed
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            System.err.println("[LegacyConnector] Generator Accelerator does not take what the layer says of its mixins (" + e
                    + "): surface and carvers stay on one thread");
        }
    }

    /** At mod construction, with the mod installed: its decorations do not wait for each other while they hold an old mod's turn. */
    public static void start() {
        try {
            MethodHandle held = MethodHandles.publicLookup().findStatic(Class.forName(PACKAGE + "scheduling.FarReads"), "lockHeld",
                    MethodType.methodType(void.class, int.class));
            org.kylebeep.legacyconnector.core.worldgen.GenerationHolds.listen(change -> {
                try {
                    held.invokeExact(change);
                } catch (RuntimeException | Error e) {
                    throw e;
                } catch (Throwable t) {
                    throw new IllegalStateException(t);
                }
            });
        } catch (ReflectiveOperationException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/WorldGen").warn("Generator Accelerator has no lockHeld any more ({}): its decorations may wait"
                    + " a moment for each other while they hold an old mod's turn", e.toString());
        }
    }

    /** Whether its parallel steps are there. */
    public static boolean installed() {
        var list = net.neoforged.fml.ModList.get();
        return list != null && list.isLoaded(MOD_ID);
    }
}
