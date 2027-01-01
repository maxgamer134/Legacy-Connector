package org.kylebeep.legacyconnector.v1_20_1;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeoutException;
import net.neoforged.fml.loading.LoadingModList;
import net.neoforged.neoforgespi.language.IModFileInfo;
import net.neoforged.neoforgespi.language.ModFileScanData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The static initialisers of the main classes of mods for 1.13.2 to 1.16.5 run on the game's main thread, one mod after the other, before the first of these
 * mods is constructed. Forge 25 to 36 did it so: {@code FMLModContainer}'s constructor (made on the main thread while the mod list is built) calls
 * {@code Class.forName(name, true, loader)}, and only {@code constructMod} runs on a loading worker. NeoForge loads the class without initialising it, so
 * the worker did both, and a mod that asks GL something there stopped the game (a proxy field whose constructor reads the largest texture size: "No context
 * is current").
 * <p>
 * The generated entry of each such mod ({@code ModConstructors1201}) waits here before it constructs the mod. The first one asks for the step; the main
 * thread, which waits for the constructors and runs FML's periodic task meanwhile, takes it. So it comes after the layer's own constructor (the entries are
 * ordered behind it), whose services the initialisers may already use.
 */
public final class MainThreadInit1165 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Forge1201");
    private static final String MOD = "net.neoforged.fml.common.Mod";
    private static final String ENTRY = "_LcModEntry";
    private static final Gate GATE = new Gate(MainThreadInit1165::initialiseAll);

    private MainThreadInit1165() {
    }

    private static boolean old(String modId) {
        return Forge1201Runtime.modIds().contains(modId) && Forge1201Runtime.upTo1165(modId);
    }

    /** FML's periodic task of the mod loading, run by the main thread while it waits for the loading workers: the step is taken there. */
    public static Runnable duringLoading(Runnable periodicTask) {
        return GATE.around(periodicTask);
    }

    /** Before the entry of {@code modId} constructs the mod. */
    static void await(String modId) {
        if (old(modId)) GATE.await(modId, ConstructionOrder1201.TIMEOUT_MS);
    }

    /** One step of the main thread that loading workers ask for and wait for. */
    static final class Gate {
        private final Runnable step;
        private final CompletableFuture<Void> done = new CompletableFuture<>();
        private volatile boolean installed;
        private volatile boolean asked;

        Gate(Runnable step) {
            this.step = step;
        }

        Runnable around(Runnable periodicTask) {
            installed = true;
            return () -> {
                periodicTask.run();
                if (!asked || done.isDone()) return;
                try {
                    step.run();
                } finally {
                    done.complete(null);
                }
            };
        }

        void await(String modId, long timeoutMs) {
            if (!installed || done.isDone()) return;
            asked = true;
            try {
                ConstructionOrder1201.join(done, timeoutMs);
            } catch (TimeoutException e) {
                LOG.warn("Mod {} is constructed without waiting for the main thread to initialise the mod classes: not done within {} ms", modId, timeoutMs);
            }
        }
    }

    private static void initialiseAll() {
        List<String> classes = new ArrayList<>();
        for (IModFileInfo file : LoadingModList.get().getModFiles()) {
            for (ModFileScanData.AnnotationData a : file.getFile().getScanResult().getAnnotations()) {
                if (!a.annotationType().getClassName().equals(MOD) || !(a.annotationData().get("value") instanceof String id)) continue;
                if (!old(id)) continue;
                String main = mainClass(a.clazz().getClassName());
                if (main != null) classes.add(main);
            }
        }
        initialise(classes, MainThreadInit1165.class.getClassLoader());
    }

    /**
     * The main class of a generated entry, or null for a class that is none. An entry the loader moved to a package of its own
     * ({@code SplitPackageResolver.relocatedEntry}) no longer has the main class's name: its constructor names it.
     */
    static String mainClass(String entry) {
        if (!entry.endsWith(ENTRY)) return null;
        if (!entry.startsWith("legacyconnector_entry.")) return entry.substring(0, entry.length() - ENTRY.length());
        try (java.io.InputStream in = MainThreadInit1165.class.getClassLoader().getResourceAsStream(entry.replace('.', '/') + ".class")) {
            return in == null ? null : constructed(in.readAllBytes());
        } catch (java.io.IOException e) {
            return null;
        }
    }

    /** The class a generated entry's constructor makes first. */
    static String constructed(byte[] entry) {
        String[] made = new String[1];
        new org.objectweb.asm.ClassReader(entry).accept(new org.objectweb.asm.ClassVisitor(org.objectweb.asm.Opcodes.ASM9) {
            @Override
            public org.objectweb.asm.MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                if (!name.equals("<init>")) return null;
                return new org.objectweb.asm.MethodVisitor(org.objectweb.asm.Opcodes.ASM9) {
                    @Override
                    public void visitTypeInsn(int opcode, String type) {
                        if (opcode == org.objectweb.asm.Opcodes.NEW && made[0] == null) made[0] = type.replace('/', '.');
                    }
                };
            }
        }, org.objectweb.asm.ClassReader.SKIP_DEBUG | org.objectweb.asm.ClassReader.SKIP_FRAMES);
        return made[0];
    }

    /** Initialises the classes in this order; one that fails is logged with its cause, and its mod's constructor fails on it as before. */
    static void initialise(List<String> classes, ClassLoader loader) {
        for (String name : classes) {
            try {
                Class.forName(name, true, loader);
            } catch (ClassNotFoundException | LinkageError | RuntimeException e) {
                LOG.error("The static initialiser of the mod class {} failed", name, e);
            }
        }
    }
}
