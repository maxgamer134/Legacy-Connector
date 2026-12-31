package net.minecraft.launchwrapper;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * Legacy Connector's stand-in for LaunchWrapper's class loader while legacy coremods are asked for their class transformers
 * (before translation). It loads coremod classes from the legacy jars; Minecraft itself is not present.
 */
public class LaunchClassLoader extends URLClassLoader {
    public static final int BUFFER_SIZE = 1 << 12;
    /** Applied to every class this loader defines (renamed ASM 5 API). Set by Legacy Connector. */
    public static UnaryOperator<byte[]> mcc$definer = UnaryOperator.identity();
    /** Applied last to a class of the coremods, as it is defined: it calls {@link #mcc$initialised} once its static fields are set up. Set by Legacy Connector. */
    public static UnaryOperator<byte[]> mcc$marker = UnaryOperator.identity();
    /** Hears of each marked class. Set by Legacy Connector. */
    public static java.util.function.Consumer<Class<?>> mcc$onInitialised = type -> {};

    /** Called by the marked classes at the end of their static initialiser; nothing here may keep such a class from its use. */
    public static void mcc$initialised(Class<?> type) {
        try {
            mcc$onInitialised.accept(type);
        } catch (RuntimeException | LinkageError e) {
            // its notes are not carried into the game then
        }
    }

    private final List<IClassTransformer> transformers = new ArrayList<>();
    private final List<IClassTransformer> mcc$bootstrapTransformers = new ArrayList<>();
    private final ThreadLocal<List<IClassTransformer>> mcc$bootstrapPending = new ThreadLocal<>();
    private final ThreadLocal<java.util.concurrent.atomic.AtomicBoolean> mcc$bootstrapPermit = new ThreadLocal<>();
    private final ThreadLocal<String> mcc$bootstrapTarget = new ThreadLocal<>();
    private final Set<String> mcc$bootstrapFailures = new HashSet<>();
    private final Map<IClassTransformer, Integer> mcc$bootstrapActive = new java.util.IdentityHashMap<>();
    private volatile boolean mcc$bootstrapEnabled = true;
    private final Set<String> classLoaderExceptions = new HashSet<>();
    private final Set<String> transformerExceptions = new HashSet<>();
    private final Map<String, Class<?>> cachedClasses = new HashMap<>();
    /** LaunchWrapper's private caches: coremods reach them by reflection (LogisticsPipes clears {@code invalidClasses}). */
    private final Set<String> invalidClasses = new HashSet<>();
    private final Set<String> negativeResourceCache = new HashSet<>();
    private final Map<String, byte[]> resourceCache = new HashMap<>();
    private java.util.function.Predicate<String> mcc$knownParentClass = name -> false;

    public void mcc$setKnownParentClass(java.util.function.Predicate<String> known) {
        mcc$knownParentClass = java.util.Objects.requireNonNull(known);
    }

    /** For a boolean-only existence probe; does not load or define a parent class. */
    public boolean mcc$knownClass(String name) {
        if (mcc$cache().containsKey(name)) return true;
        boolean isolated = mcc$isolated.stream().anyMatch(name::startsWith);
        if (!isolated && mcc$knownParentClass.test(name)) return true;
        try {
            return findClass(name) != null;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    /** The class cache; FML 1.5.2's RelaunchClassLoader declared its own {@code cachedClasses} (CodeChickenCore reaches it by reflection). */
    protected Map<String, Class<?>> mcc$cache() {
        return cachedClasses;
    }
    private IClassNameTransformer renameTransformer;

    public LaunchClassLoader(URL[] sources) {
        this(sources, LaunchClassLoader.class.getClassLoader());
    }

    public LaunchClassLoader(URL[] sources, ClassLoader parent) {
        super(sources, parent);
        for (String p : new String[] {"java.", "sun.", "org.lwjgl.", "org.apache.logging.", "net.minecraft.launchwrapper."}) addClassLoaderExclusion(p);
        for (String p : new String[] {"javax.", "argo.", "org.objectweb.asm.", "com.google.common.", "org.bouncycastle.",
                "net.minecraft.launchwrapper.injector.", "cpw.mods.fml.repackage.", "cpw.mods.fml.relauncher.",
                "cpw.mods.fml.common.asm.transformers.", "net.minecraftforge.fml.relauncher.", "net.minecraftforge.fml.common.asm.transformers."}) addTransformerExclusion(p);
    }

    private final Set<String> mcc$isolated = new HashSet<>();

    /**
     * Class name prefixes this loader takes only from its own jars, never from the parent: a legacy plugin that bundles a library the running game
     * also has (SpongePowered Mixin) must get its own copy, not drive the game's.
     */
    public void mcc$isolate(String prefix) {
        mcc$isolated.add(prefix);
    }

    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        for (String prefix : mcc$isolated) {
            if (!name.startsWith(prefix)) continue;
            synchronized (getClassLoadingLock(name)) {
                Class<?> c = findLoadedClass(name);
                if (c == null) c = findClass(name);
                if (resolve) resolveClass(c);
                return c;
            }
        }
        return super.loadClass(name, resolve);
    }

    public void registerTransformer(String transformerClassName) {
        try {
            IClassTransformer t = (IClassTransformer) loadClass(transformerClassName).getDeclaredConstructor().newInstance();
            transformers.add(t);
            if (t instanceof IClassNameTransformer n && renameTransformer == null) renameTransformer = n;
        } catch (Exception e) {
            throw new RuntimeException("Could not create class transformer " + transformerClassName, e);
        }
    }

    public List<IClassTransformer> getTransformers() {
        return Collections.unmodifiableList(transformers);
    }

    /** A previously constructed coremod transformer may prepare the next transformer class. */
    public void mcc$addBootstrapTransformer(IClassTransformer transformer) {
        List<IClassTransformer> pending = mcc$bootstrapPending.get();
        if (pending != null) { pending.add(transformer); return; }
        synchronized (mcc$bootstrapTransformers) { mcc$bootstrapTransformers.add(transformer); }
    }

    public void mcc$beginBootstrap(java.util.concurrent.atomic.AtomicBoolean permit) { mcc$bootstrapPending.set(new ArrayList<>()); mcc$bootstrapPermit.set(permit); }
    public void mcc$endBootstrap() { mcc$bootstrapPending.remove(); mcc$bootstrapPermit.remove(); }
    /** A timed-out plugin can continue running. Revoke its permit; if already inside a transformer,
     * stop bootstrap globally so another plugin cannot concurrently invoke that instance. */
    public void mcc$cancelBootstrap(java.util.concurrent.atomic.AtomicBoolean permit) {
        synchronized (mcc$bootstrapActive) {
            permit.set(false);
            if (!mcc$bootstrapActive.isEmpty()) mcc$bootstrapEnabled = false;
        }
    }

    /** Transformers still executing on a timed-out staging thread must not enter the normal pipeline. */
    public Set<IClassTransformer> mcc$busyBootstrapTransformers() {
        synchronized (mcc$bootstrapActive) {
            Set<IClassTransformer> busy = Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            busy.addAll(mcc$bootstrapActive.keySet());
            return busy;
        }
    }

    /** Restrict bootstrap transforms to transformer discovery or a requested transformer. */
    public void mcc$bootstrapTarget(String name) {
        if (name == null) mcc$bootstrapTarget.remove(); else mcc$bootstrapTarget.set(name);
    }

    public void addClassLoaderExclusion(String toExclude) {
        classLoaderExceptions.add(toExclude);
    }

    public void addTransformerExclusion(String toExclude) {
        transformerExceptions.add(toExclude);
    }

    public Set<String> mcc$transformerExclusions() {
        return transformerExceptions;
    }

    public void clearNegativeEntries(Set<String> entriesToClear) {
    }

    @Override
    public void addURL(URL url) {
        super.addURL(url);
    }

    /** The class files of the JDK a transformer has read, by name: they are the same for the whole launch. */
    private final Map<String, byte[]> mcc$jdkClassFiles = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * A transformer that follows the supertypes of every class it is shown ends each time at {@code java/lang/Object}, and one that notes only classes with a
     * superclass reads that file again for each of them: 650,000 times in a set of 190 jars, each time through every loader up to the JDK's.
     */
    @Override
    public InputStream getResourceAsStream(String name) {
        if (!name.endsWith(".class")) return super.getResourceAsStream(name);
        if (!name.startsWith("java/")) return mcc$readClassResource(name);
        byte[] bytes = mcc$jdkClassFiles.get(name);
        if (bytes == null) {
            try (InputStream in = super.getResourceAsStream(name)) {
                if (in == null) return null; // a jar added later may bring it
                mcc$jdkClassFiles.put(name, bytes = in.readAllBytes());
            } catch (IOException e) {
                return super.getResourceAsStream(name);
            }
        }
        return new java.io.ByteArrayInputStream(bytes);
    }

    public List<URL> getSources() {
        return List.of(getURLs());
    }

    /** Raw bytes of a class; null for Minecraft's (not present: legacy production behaviour for "is this vanilla?"). */
    public byte[] getClassBytes(String name) throws IOException {
        // The production check for "obfuscated environment": the deobfuscated World class is absent from the obfuscated game jar. A library that finds it
        // takes the environment for a development one and asks the user for an MCP conf directory in a dialog (CodeChickenLib's ObfMapping), which hangs
        // a plugin thread when AWT cannot start (macOS with the game window on the first thread) and fails on a headless one.
        if (name.equals("net.minecraft.world.World")) return null;
        if (name.startsWith("net.minecraft.") && !name.startsWith("net.minecraft.launchwrapper.")) {
            // the real loader served Minecraft's own bytes: plugins walk a mod class's superclasses through them (OpenComputers asks whether a class
            // is a TileEntity). A declaration-only stand-in with the real superclass and interfaces answers that; findClass never defines it
            return mcc$vanillaStubs.apply(name);
        }
        byte[] own = mcc$ownBytes(name);
        return own == null || mcc$classFiles == null ? own : mcc$classFiles.apply(own);
    }

    private UnaryOperator<byte[]> mcc$classFiles;

    /** Applied to a class file of the jars that a coremod reads (hook libraries read their hook classes so); classes are defined without it. */
    public void mcc$setClassFiles(UnaryOperator<byte[]> shown) {
        mcc$classFiles = java.util.Objects.requireNonNull(shown);
    }

    private InputStream mcc$readClassResource(String name) {
        // The stream lookup is parent-first: a same-named local resource does not make a parent's bytes ours.
        if (mcc$classFiles == null || getParent() != null && getParent().getResource(name) != null) return super.getResourceAsStream(name);
        InputStream in = super.getResourceAsStream(name);
        if (in == null || findResource(name) == null) return in;
        try (in) {
            return new java.io.ByteArrayInputStream(mcc$classFiles.apply(in.readAllBytes()));
        } catch (IOException e) {
            return null;
        }
    }

    private java.util.function.Function<String, byte[]> mcc$vanillaStubs = name -> null;

    /** Supplies declaration-only bytes (name, access, superclass, interfaces) of Minecraft's classes for {@link #getClassBytes}. */
    public void mcc$setVanillaStubs(java.util.function.Function<String, byte[]> stubs) {
        mcc$vanillaStubs = java.util.Objects.requireNonNull(stubs);
    }

    private byte[] mcc$ownBytes(String name) throws IOException {
        if (name.startsWith("net.minecraft.") && !name.startsWith("net.minecraft.launchwrapper.")) return null;
        URL url = findResource(name.replace('.', '/') + ".class");
        if (url == null) return null;
        try (InputStream in = url.openStream()) {
            return in.readAllBytes();
        }
    }

    /**
     * An isolated library no jar of the set brings (SpongePowered Mixin, which Forge 1.12 packs got from MixinBooter): plugins reach its launch classes in
     * injectData without asking whether it is there, and the game does have it. They get the small classes of this name in the coremod API's own jar, read from
     * that jar alone: its class loader asks the running game's library first. Null when the set brings the library or there is no such class.
     */
    private byte[] mcc$standIn(String name) throws ClassNotFoundException {
        try {
            if (mcc$ownBytes("org.spongepowered.asm.launch.MixinBootstrap") != null) return null;
            if (!(LaunchClassLoader.class.getClassLoader() instanceof URLClassLoader)) return null;
            URL url = ((URLClassLoader) LaunchClassLoader.class.getClassLoader()).findResource(name.replace('.', '/') + ".class");
            if (url == null) return null;
            try (InputStream in = url.openStream()) {
                return in.readAllBytes();
            }
        } catch (IOException e) {
            throw new ClassNotFoundException(name, e);
        }
    }

    /**
     * LaunchWrapper's private {@code runTransformers}: coremods look it up by reflection to put class bytes they read through the registered
     * transformers (hook libraries reading the deobfuscated form of a class). The legacy classes here already carry their deobfuscated names.
     */
    private byte[] runTransformers(String name, String transformedName, byte[] basicClass) {
        List<IClassTransformer> current;
        synchronized (transformers) { current = new ArrayList<>(transformers); }
        for (IClassTransformer transformer : current) basicClass = transformer.transform(name, transformedName, basicClass);
        return basicClass;
    }

    @Override
    public Class<?> findClass(String name) throws ClassNotFoundException {
        Class<?> cached = mcc$cache().get(name);
        if (cached != null) return cached;
        byte[] bytes;
        try {
            bytes = mcc$ownBytes(name);
        } catch (IOException e) {
            throw new ClassNotFoundException(name, e);
        }
        if (bytes == null) {
            // LaunchWrapper's findClass did all loading: a plugin asking it for a JDK, Minecraft or Forge class got that class. OpenComputers
            // asks so for every type of its own members and strips those it is told are missing (its enum constructors took a String)
            if (mcc$isolated.stream().noneMatch(name::startsWith)) return getParent().loadClass(name);
            bytes = mcc$standIn(name);
            if (bytes == null) throw new ClassNotFoundException(name);
        }
        bytes = mcc$definer.apply(bytes);
        String target = mcc$bootstrapTarget.get();
        if (mcc$bootstrapEnabled && (name.equals(target) || "*".equals(target) && mcc$isTransformer(bytes, new HashSet<>()))
                && transformerExceptions.stream().noneMatch(name::startsWith)) {
            List<IClassTransformer> preceding;
            synchronized (mcc$bootstrapTransformers) { preceding = new ArrayList<>(mcc$bootstrapTransformers); }
            List<IClassTransformer> pending = mcc$bootstrapPending.get();
            if (pending != null) preceding.addAll(pending);
            // A transformer can load helpers while it executes: never recursively transform those helpers.
            mcc$bootstrapTarget.remove();
            try { for (IClassTransformer transformer : preceding) {
                synchronized (mcc$bootstrapActive) {
                    var permit = mcc$bootstrapPermit.get();
                    if (!mcc$bootstrapEnabled || permit == null || !permit.get()) break;
                    mcc$bootstrapActive.merge(transformer, 1, Integer::sum);
                }
                byte[] candidate = bytes.clone();
                try {
                    byte[] changed = transformer.transform(name, name, candidate);
                    if (changed != null) bytes = changed;
                } catch (Throwable failure) {
                    if (failure instanceof ThreadDeath death) throw death;
                    if (failure instanceof VirtualMachineError fatal) throw fatal;
                    synchronized (mcc$bootstrapFailures) {
                        if (mcc$bootstrapFailures.add(transformer.getClass().getName()))
                            java.util.logging.Logger.getLogger("LegacyConnector/CoremodBootstrap").warning(
                                    "Transformer " + transformer.getClass().getName() + " failed while preparing " + name + ": " + failure);
                    }
                } finally {
                    synchronized (mcc$bootstrapActive) {
                        int count = mcc$bootstrapActive.getOrDefault(transformer, 0);
                        if (count <= 1) mcc$bootstrapActive.remove(transformer);
                        else mcc$bootstrapActive.put(transformer, count - 1);
                    }
                }
            } } finally { mcc$bootstrapTarget.set(target); }
        }
        bytes = mcc$marker.apply(bytes);
        int dot = name.lastIndexOf('.');
        if (dot > 0) {
            String pkg = name.substring(0, dot);
            if (getDefinedPackage(pkg) == null) {
                try {
                    definePackage(pkg, null, null, null, null, null, null, null);
                } catch (IllegalArgumentException ignored) {
                    // defined concurrently
                }
            }
        }
        Class<?> c = defineClass(name, bytes, 0, bytes.length, mcc$source(name, bytes));
        mcc$cache().put(name, c);
        return c;
    }

    /**
     * Where a class came from, as LaunchWrapper told it: the URL of the class file ({@code jar:file:/mods/mod.jar!/pkg/Name.class}), and for a class kept from
     * the transformers, as FML kept every coremod plugin, the jar's own ({@code file:/mods/mod.jar}). Plugins find their jar by it ({@code new File(location
     * .toURI())}, Replay Mod) and failed on a null location. Null for a class no jar of the set has.
     */
    private java.security.CodeSource mcc$source(String name, byte[] bytes) {
        URL url = findResource(name.replace('.', '/') + ".class");
        if (url == null) return null;
        if (transformerExceptions.stream().anyMatch(name::startsWith) || mcc$isPlugin(bytes)) {
            try {
                if (url.openConnection() instanceof java.net.JarURLConnection jar) url = jar.getJarFileURL();
            } catch (IOException e) {
                // the class file's URL then
            }
        }
        return new java.security.CodeSource(url, (java.security.cert.Certificate[]) null);
    }

    private static boolean mcc$isPlugin(byte[] bytes) {
        try {
            for (String i : new org.objectweb.asm.ClassReader(bytes).getInterfaces()) if (i.endsWith("/relauncher/IFMLLoadingPlugin")) return true;
        } catch (RuntimeException e) {
            // defineClass will say what is wrong with it
        }
        return false;
    }

    /** A class literal in getASMTransformerClass is defined before its name is returned. Only
     * prepare types whose raw hierarchy proves they implement LaunchWrapper's transformer API. */
    private boolean mcc$isTransformer(byte[] bytes, Set<String> seen) {
        try {
            org.objectweb.asm.ClassReader reader = new org.objectweb.asm.ClassReader(bytes);
            String name = reader.getClassName();
            if (!seen.add(name)) return false;
            if ("net/minecraft/launchwrapper/IClassTransformer".equals(name)) return true;
            List<String> parents = new ArrayList<>(List.of(reader.getInterfaces()));
            if (reader.getSuperName() != null) parents.add(reader.getSuperName());
            for (String parent : parents) {
                if ("net/minecraft/launchwrapper/IClassTransformer".equals(parent)) return true;
                if (parent.startsWith("java/") || parent.startsWith("javax/")) continue;
                byte[] parentBytes = getClassBytes(parent.replace('/', '.'));
                if (parentBytes != null && mcc$isTransformer(parentBytes, seen)) return true;
            }
        } catch (IOException | RuntimeException ignored) {
            // Ambiguous or unreadable hierarchy: keep the original class unchanged.
        }
        return false;
    }
}
