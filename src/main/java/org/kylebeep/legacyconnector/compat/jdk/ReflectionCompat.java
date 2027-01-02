package org.kylebeep.legacyconnector.compat.jdk;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.HashSet;
import java.util.Set;
import sun.misc.Unsafe;

/**
 * Restores the classic "make a final field writable" reflection hack.
 *
 * <p>Java 8 mods did {@code Field m = Field.class.getDeclaredField("modifiers"); m.setInt(f, f.getModifiers() & ~FINAL);
 * f.set(null, value)}. Since Java 12 {@code modifiers} is hidden, and since Java 18 static finals cannot be
 * written reflectively at all. The transformer redirects those calls here; writes to final fields that the JVM
 * refuses fall back to {@link Unsafe}.</p>
 */
@SuppressWarnings({"deprecation", "removal"})
public final class ReflectionCompat {
    /** Lets a shim keep a reflected legacy field in sync with its native backing object. */
    public interface FieldSync {
        void mcc$beforeFieldRead(Field field);
        void mcc$afterFieldWrite(Field field);
    }

    private static void afterFieldWrite(Field field, Object target) {
        if (target instanceof FieldSync sync) sync.mcc$afterFieldWrite(field);
        // a replaced enum values array: drop the constants Class cached from the old one
        EnumFieldCompat.afterWrite(field);
    }
    private static final Unsafe UNSAFE;
    /** Stand-in returned for {@code Field.class.getDeclaredField("modifiers")}. */
    @SuppressWarnings("unused")
    private static int modifiers;
    private static final Field MODIFIERS_PLACEHOLDER;
    // Field.equals compares the represented member, but the Java 8 modifiers hack modified
    // only the particular Field object. Do not change the view of independently obtained Fields.
    private static final ReferenceQueue<Field> MODIFIER_QUEUE = new ReferenceQueue<>();
    private static final Set<FieldRef> UNFINALIZED = new HashSet<>();
    private static final class FieldRef extends WeakReference<Field> {
        final int hash;
        FieldRef(Field field, ReferenceQueue<Field> queue) { super(field, queue); hash = System.identityHashCode(field); }
        @Override public int hashCode() { return hash; }
        @Override public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof FieldRef ref)) return false;
            Field field = get();
            return field != null && field == ref.get();
        }
    }
    private static void expungeUnfinalized() {
        for (var ref = MODIFIER_QUEUE.poll(); ref != null; ref = MODIFIER_QUEUE.poll()) UNFINALIZED.remove(ref);
    }
    private static synchronized boolean isUnfinalized(Field field) {
        expungeUnfinalized();
        return UNFINALIZED.contains(new FieldRef(field, null));
    }

    static {
        try {
            Field f = Unsafe.class.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            UNSAFE = (Unsafe) f.get(null);
            MODIFIERS_PLACEHOLDER = ReflectionCompat.class.getDeclaredField("modifiers");
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private ReflectionCompat() {}

    private static final java.util.concurrent.atomic.AtomicInteger INVOCATION_FAILURES = new java.util.concurrent.atomic.AtomicInteger();
    private static final java.util.concurrent.atomic.AtomicInteger MODULE_OPENS = new java.util.concurrent.atomic.AtomicInteger();

    /** The method {@link #nothing()} hands out. */
    public static Object doNothing(Object... args) {
        return null;
    }

    private static final java.lang.reflect.Method NOTHING = nothingMethod();

    private static java.lang.reflect.Method nothingMethod() {
        try {
            return ReflectionCompat.class.getMethod("doNothing", Object[].class);
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The stand-in Forge's 1.12.2 helper answers for a method the layer lacks: {@link #invoke} on it does nothing, whatever the mod passes. */
    public static java.lang.reflect.Method nothing() {
        return NOTHING;
    }

    /** Method.invoke that records what an InvocationTargetException wraps (callers often log only the wrapper). */
    public static Object invoke(java.lang.reflect.Method method, Object target, Object... args)
            throws IllegalAccessException, java.lang.reflect.InvocationTargetException {
        // the stand-in for LaunchWrapper's runTransformers handed out by getDeclaredMethod: nothing is left to transform
        if (method.equals(RUN_TRANSFORMERS) && !(method.getDeclaringClass().isInstance(target))) return args[2];
        if (method.equals(NOTHING)) return null;
        if (GameClassPath.added(method, target, args)) return null;
        if (isFacadeInstanceCall(method, args)) {
            Object[] withReceiver = new Object[method.getParameterCount()];
            withReceiver[0] = java.util.Objects.requireNonNull(target, "instance method called without an object");
            if (args != null) System.arraycopy(args, 0, withReceiver, 1, args.length);
            args = withReceiver;
        }
        args = adaptResourceLocationToResourceKey(method, args);
        if (method.getDeclaringClass() == ClassLoader.class && method.getName().equals("defineClass")) {
            args = GeneratedClasses.arguments(args, org.kylebeep.legacyconnector.util.LegacyCallers.callerWrittenFor());
        }
        try {
            try {
                return invokeOpening(method, target, args);
            } catch (java.lang.reflect.InvocationTargetException e) {
                Object[] cleaned = RepeatedMethods.withoutRepeats(method, args, e.getCause());
                if (cleaned == null) throw e;
                return invokeOpening(method, target, cleaned);
            }
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() != null && INVOCATION_FAILURES.incrementAndGet() <= 40) {
                // mods' event dispatchers swallow these: name the root cause and where it happened
                Throwable root = e.getCause();
                while (root.getCause() != null && root.getCause() != root) root = root.getCause();
                StringBuilder at = new StringBuilder();
                int shown = 0;
                for (StackTraceElement f : root.getStackTrace()) {
                    String c = f.getClassName();
                    if (shown > 0 && (c.startsWith("java.") || c.startsWith("jdk.") || c.startsWith("com.google."))) continue;
                    at.append(" at ").append(f.getClassName()).append('.').append(f.getMethodName()).append(':').append(f.getLineNumber());
                    if (++shown == 4) break;
                }
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Reflection").info("{}.{} threw {}{}", method.getDeclaringClass().getName(), method.getName(),
                        e.getCause().toString(), root == e.getCause() ? at.toString() : " (root: " + root + at + ")");
            }
            throw e;
        }
    }

    private static Object invokeOpening(java.lang.reflect.Method method, Object target, Object[] args)
            throws IllegalAccessException, java.lang.reflect.InvocationTargetException {
        try {
            return restoreModuleReaderList(method, target, args, method.invoke(target, args));
        } catch (IllegalAccessException inaccessible) {
            // Java 8 had no module boundary. A legacy Method.invoke call can target a public method on a
            // non-public helper class in a named dependency module (ClassGraph's AntClassLoaderHandler is
            // one example). The original caller lived in that module; this redirect lives in the connector
            // module, so retry after opening only the declaring package to this compatibility helper.
            if (!openDeclaringPackage(method.getDeclaringClass())) throw inaccessible;
            if (!method.trySetAccessible()) throw inaccessible;
            return restoreModuleReaderList(method, target, args, method.invoke(target, args));
        }
    }

    /** A SecureJar module reader's null {@code list()} answered with the jar's entries (see {@link ModuleReaders}). */
    private static Object restoreModuleReaderList(java.lang.reflect.Method method, Object target, Object[] args, Object result)
            throws java.lang.reflect.InvocationTargetException {
        return ModuleReaders.restoreList(method, target, args, result);
    }

    /** A reflected legacy call may still pass an id where the modern method now accepts its registry key. */
    private static Object[] adaptResourceLocationToResourceKey(java.lang.reflect.Method method, Object[] args) {
        if (args == null || args.length == 0) return args;
        Class<?>[] parameters = method.getParameterTypes();
        if (parameters.length != args.length) return args;
        java.lang.reflect.Type[] genericParameters = null;
        Object[] adapted = null;
        for (int i = 0; i < parameters.length; i++) {
            if (parameters[i] != net.minecraft.resources.ResourceKey.class || !(args[i] instanceof net.minecraft.resources.ResourceLocation id)) continue;
            if (genericParameters == null) genericParameters = method.getGenericParameterTypes();
            java.lang.reflect.Type generic = genericParameters[i];
            if (!(generic instanceof java.lang.reflect.ParameterizedType parameterized)
                    || parameterized.getActualTypeArguments().length != 1
                    || !(parameterized.getActualTypeArguments()[0] instanceof Class<?> registryType)) continue;
            net.minecraft.resources.ResourceKey<?> key = registryKey(registryType, id);
            if (key == null) continue;
            if (adapted == null) adapted = args.clone();
            adapted[i] = key;
        }
        return adapted == null ? args : adapted;
    }

    private static net.minecraft.resources.ResourceKey<?> registryKey(Class<?> registryType, net.minecraft.resources.ResourceLocation id) {
        if (registryType == net.minecraft.world.level.storage.loot.LootTable.class)
            return net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, id);
        return null;
    }

    private static boolean openDeclaringPackage(Class<?> owner) {
        Module target = owner.getModule();
        Module recipient = ReflectionCompat.class.getModule();
        String packageName = owner.getPackageName();
        if (!target.isNamed() || target.isOpen(packageName, recipient)) return true;
        try {
            Field lookupField = java.lang.invoke.MethodHandles.Lookup.class.getDeclaredField("IMPL_LOOKUP");
            java.lang.invoke.MethodHandles.Lookup trusted = (java.lang.invoke.MethodHandles.Lookup) UNSAFE.getObject(
                    UNSAFE.staticFieldBase(lookupField), UNSAFE.staticFieldOffset(lookupField));
            java.lang.invoke.MethodHandle addOpens = trusted.findVirtual(Module.class, "implAddOpens",
                    java.lang.invoke.MethodType.methodType(void.class, String.class, Module.class));
            addOpens.invoke(target, packageName, recipient);
            if (MODULE_OPENS.incrementAndGet() <= 16) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Reflection").info(
                        "Opened {} in {} to the legacy reflection bridge", packageName, target.getName());
            }
            return target.isOpen(packageName, recipient);
        } catch (Throwable denied) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Reflection").warn(
                    "Cannot reproduce legacy reflective access to {}.{} in module {}",
                    packageName, owner.getSimpleName(), target.getName(), denied);
            return false;
        }
    }

    private static final java.lang.reflect.Method RUN_TRANSFORMERS = runTransformers();
    private static final java.util.concurrent.atomic.AtomicInteger NULLED_STATICS = new java.util.concurrent.atomic.AtomicInteger();

    private static java.lang.reflect.Method runTransformers() {
        try {
            return legacyconnector.v1_7_10.net.minecraft.launchwrapper.LaunchClassLoader.class.getDeclaredMethod("runTransformers", String.class, String.class, byte[].class);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    /**
     * Legacy mods found LaunchWrapper's class loader under their classes and called its private {@code runTransformers} on
     * class bytes they generated (AE2's multipart layers); the modern loader has no such method, so ours stands in.
     */
    public static java.lang.reflect.Method getDeclaredMethod(Class<?> owner, String name, Class<?>... types) throws NoSuchMethodException {
        if (owner == org.spongepowered.asm.mixin.Mixins.class && name.startsWith("addConfiguration") && legacyApiOf(Reflection.getCallerClass(2)).length > 0) {
            // as for the direct call: the translation registered the config, Mixin would take the untranslated one
            return org.kylebeep.legacyconnector.mixinplugin.LegacyMixinRegistration.class.getMethod(name, types);
        }
        try {
            return owner.getDeclaredMethod(name, types);
        } catch (NoSuchMethodException e) {
            if (RUN_TRANSFORMERS != null && name.equals("runTransformers") && ClassLoader.class.isAssignableFrom(owner)) return RUN_TRANSFORMERS;
            String mcp = SrgNames.method(owner, name);
            if (mcp != null) {
                try {
                    return owner.getDeclaredMethod(mcp, types);
                } catch (NoSuchMethodException ignored) {
                    // report the name the mod asked for
                }
            }
            java.lang.reflect.Method notch = notchMethod(owner, name, true, types);
            if (notch != null) return notch;
            java.lang.reflect.Method forward = forwardMethod(owner, name, true, types);
            if (forward != null) return forward;
            java.lang.reflect.Method facade = facadeMethod(owner, name, true, types);
            if (facade != null) return facade;
            Class<?> lower = lowerHalf(owner);
            if (lower != null) {
                try {
                    return getDeclaredMethod(lower, name, types);
                } catch (NoSuchMethodException neither) {
                    // the search goes on with the class the mod named
                }
            }
            java.lang.reflect.Method beta = betaMethod(owner, name, types);
            if (beta != null) return beta;
            java.lang.reflect.Method near = shimNear(owner, name, true, types);
            if (near != null) return near;
            throw e;
        }
    }

    /**
     * Up to 1.5.2 {@code EntityLiving} was one class; 1.6 took the upper half out as {@code EntityLivingBase}, which is what such a mod's class constant names
     * today. The members that stayed below (the move helper, the tasks, the senses) are in the class returned here. Null for every other class and mod.
     */
    private static Class<?> lowerHalf(Class<?> owner) {
        if (owner != legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase.class) return null;
        org.kylebeep.legacyconnector.core.LegacyModRecord caller = callerRecord();
        return caller != null && lowerHalfFor(caller.version) ? legacyconnector.v1_7_10.net.minecraft.entity.EntityLiving.class : null;
    }

    static boolean lowerHalfFor(String version) {
        return version.equals("1.5.2") || version.equals("1.4.7");
    }

    /**
     * A reflective method lookup on a class of the layer's legacy API (shim or synthesized) that found nothing under the exact signature: a shim
     * method of that name whose parameters take the requested types (the shim declared a wider type than the original) stands in when it is the
     * only one. Whatever still misses is logged once per member, so every FML/Forge internal a mod reaches by reflection shows up in the log
     * and gets added to the shim under its original name and signature.
     */
    private static final java.util.Set<String> REPORTED_GAPS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static java.lang.reflect.Method shimNear(Class<?> owner, String name, boolean declared, Class<?>[] types) {
        if (owner == null || name == null || !owner.getName().startsWith("legacyconnector")) return null;
        Class<?>[] want = types == null ? new Class<?>[0] : types;
        java.lang.reflect.Method found = null;
        int matches = 0;
        for (java.lang.reflect.Method m : declared ? owner.getDeclaredMethods() : owner.getMethods()) {
            if (!m.getName().equals(name) || m.getParameterCount() != want.length || m.isBridge()) continue;
            Class<?>[] have = m.getParameterTypes();
            boolean ok = true;
            for (int i = 0; i < want.length && ok; i++) ok = want[i] == null || boxed(have[i]).isAssignableFrom(boxed(want[i]));
            if (ok) {
                found = m;
                matches++;
            }
        }
        if (matches == 1) return found;
        // getDeclaredMethod on a subclass of a class that declares the method misses on the original game too (a mod probing which classes
        // override it): not a gap of the layer's API
        if (declared && inherited(owner.getSuperclass(), name, want)) return null;
        StringBuilder sig = new StringBuilder(owner.getName()).append('.').append(name).append('(');
        for (int i = 0; i < want.length; i++) sig.append(i == 0 ? "" : ",").append(want[i] == null ? "?" : want[i].getName());
        sig.append(')');
        if (REPORTED_GAPS.add(sig.toString())) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Reflection").warn(
                    "A legacy mod looks up {} by reflection; the layer's legacy API does not have it yet", sig);
        }
        return null;
    }

    private static boolean inherited(Class<?> type, String name, Class<?>[] want) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            for (java.lang.reflect.Method m : c.getDeclaredMethods()) {
                if (!m.getName().equals(name) || m.getParameterCount() != want.length) continue;
                Class<?>[] have = m.getParameterTypes();
                boolean ok = true;
                for (int i = 0; i < want.length && ok; i++) ok = want[i] == null || boxed(have[i]).isAssignableFrom(boxed(want[i]));
                if (ok) return true;
            }
        }
        return false;
    }

    private static Class<?> boxed(Class<?> c) {
        if (!c.isPrimitive()) return c;
        if (c == int.class) return Integer.class;
        if (c == boolean.class) return Boolean.class;
        if (c == long.class) return Long.class;
        if (c == float.class) return Float.class;
        if (c == double.class) return Double.class;
        if (c == byte.class) return Byte.class;
        if (c == short.class) return Short.class;
        if (c == char.class) return Character.class;
        return Void.class;
    }

    private static final String[] LEGACY_ROOTS = {"net.minecraft.", "net.minecraftforge.", "cpw.mods.fml."};
    private static final String[] API_1122 = LegacyPrefixes.API_1122;

    /**
     * {@code Class.forName} of a legacy mod. Class names in string constants were relocated by the loader; a name put together at run time (read from the
     * mod's access transformer file, a config, a network message) still is the legacy one, so when the plain lookup fails a game or loader class is looked up
     * in the API of the caller's Minecraft version. A class that version never had stays absent.
     */
    public static Class<?> forName(String name) throws ClassNotFoundException {
        Class<?> caller = Reflection.getCallerClass(2);
        return forName(name, true, caller == null ? ReflectionCompat.class.getClassLoader() : caller.getClassLoader(), caller);
    }

    public static Class<?> forName(String name, boolean initialize, ClassLoader loader) throws ClassNotFoundException {
        return forName(name, initialize, loader, Reflection.getCallerClass(2));
    }

    private static Class<?> forName(String name, boolean initialize, ClassLoader loader, Class<?> caller) throws ClassNotFoundException {
        if (isNewerThanOldGame(name) && legacyApiOf(caller).length > 0) throw new ClassNotFoundException(name);
        return inGame(name, find(name, initialize, loader, caller));
    }

    /** {@code ClassLoader.loadClass} of a legacy mod, for the same names. */
    public static Class<?> loadClass(ClassLoader loader, String name) throws ClassNotFoundException {
        boolean newer = isNewerThanOldGame(name);
        if (name != null && (newer || isLegacyRoot(name))) {
            String[] api = legacyApiOf(Reflection.getCallerClass(2));
            if (newer && api.length > 0) throw new ClassNotFoundException(name);
            Class<?> game = ofGame(name, false, api);
            if (game != null) return inGame(name, game);
        }
        return loader.loadClass(name);
    }

    /** The class the API under {@code prefixes} has for a name the old game used, or null. */
    private static Class<?> ofGame(String name, boolean initialize, String[] prefixes) {
        for (String prefix : prefixes) {
            try {
                return Class.forName(prefix + name, initialize, ReflectionCompat.class.getClassLoader());
            } catch (ClassNotFoundException | LinkageError ignored) {
                // not under this root
            }
        }
        return null;
    }

    /** The name the layer's class has for a class of the old game, by the API roots of {@link #legacyApiOf}; null when that version had none of that name. */
    static String gameClassName(String name, String[] prefixes) {
        Class<?> found = isLegacyRoot(name) ? ofGame(name, false, prefixes) : null;
        return found == null || found.isAnnotationPresent(org.kylebeep.legacyconnector.core.synth.NeverInGame.class) ? null : found.getName();
    }

    /** For the 1.7.10 API's own lookups ({@code ReflectionHelper.getClass}, the class loaders): null when the name is not one of that game's classes. */
    public static Class<?> gameClass1710(String name) {
        return name != null && isLegacyRoot(name) ? ofGame(name, false, LegacyPrefixes.API_1710) : null;
    }

    /** {@link #gameClass1710} for 1.12.2. */
    public static Class<?> gameClass1122(String name) {
        return name != null && isLegacyRoot(name) ? ofGame(name, false, API_1122) : null;
    }

    /** A class synthesized only so that another loader's or version's code links ({@code NeverInGame}) was not there to be found by name. */
    public static Class<?> inGame(String name, Class<?> found) throws ClassNotFoundException {
        if (found.getName().startsWith("legacyconnector_synth.")
                && found.isAnnotationPresent(org.kylebeep.legacyconnector.core.synth.NeverInGame.class)) throw new ClassNotFoundException(name);
        return found;
    }

    private static Class<?> find(String name, boolean initialize, ClassLoader loader, Class<?> caller) throws ClassNotFoundException {
        // A legacy name built at run time (an access transformer line, a config) means the legacy class: where the host has a class of the same name
        // (net.minecraft.client.Minecraft) the plain lookup would hand out the modern one, which lacks the legacy members.
        if (name != null && isLegacyRoot(name) && !name.startsWith("legacyconnector")) {
            for (String prefix : legacyApiOf(caller)) {
                try {
                    return Class.forName(prefix + name, initialize, ReflectionCompat.class.getClassLoader());
                } catch (ClassNotFoundException | LinkageError ignored) {
                    // not in the shim: the plain lookup below
                }
            }
        }
        try {
            return Class.forName(name, initialize, loader);
        } catch (NoClassDefFoundError e) {
            // A class that is there but whose superclass is not (a shaded Kotlin library whose jar lacks jdk7/JDK7PlatformImplementations, which
            // JDK8PlatformImplementations extends): code that probes optional classes reflectively catches ClassNotFoundException and falls back, and
            // meets this error only where the jar's own platform differs from the layer's. The class is not usable either way, so report it as absent.
            ClassNotFoundException absent = new ClassNotFoundException(name, e);
            if (name != null && caller != null && name.startsWith(caller.getPackageName().split("\\.")[0] + ".")) throw absent;
            throw e;
        } catch (ClassNotFoundException e) {
            Class<?> modLoader = modLoaderClass(name, initialize, caller);
            if (modLoader != null) return modLoader;
            if (name != null && isLegacyRoot(name)) {
                for (String prefix : legacyApiOf(caller)) {
                    try {
                        return Class.forName(prefix + name, initialize, ReflectionCompat.class.getClassLoader());
                    } catch (ClassNotFoundException | LinkageError ignored) {
                        // next root; the mod gets the failure for the name it asked for
                    }
                }
            }
            Class<?> moved = moved(name, initialize, caller);
            if (moved != null) return moved;
            throw e;
        }
    }

    /** Package of the game's or a library's in which a mod jar has classes of its own -> the packages the translation moved those to. */
    private static final class Moved {
        static final java.util.Map<String, java.util.List<String>> PACKAGES = movedPackages(ReflectionCompat.class.getModule().getLayer() == null
                ? java.util.stream.Stream.empty()
                : ReflectionCompat.class.getModule().getLayer().modules().stream().flatMap(m -> m.getPackages().stream()));
    }

    /** From {@code legacyconnector_extra.<mod>.<package in the jar>}; classes that had no package are in {@code root}. */
    static java.util.Map<String, java.util.List<String>> movedPackages(java.util.stream.Stream<String> packages) {
        java.util.Map<String, java.util.List<String>> out = new java.util.HashMap<>();
        String extra = "legacyconnector_extra.";
        packages.filter(p -> p.startsWith(extra)).sorted().forEach(p -> {
            int mod = p.indexOf('.', extra.length());
            if (mod > 0) out.computeIfAbsent(p.substring(mod + 1), k -> new java.util.ArrayList<>()).add(p);
        });
        return out;
    }

    /** A class some mod's jar has in a package of the game or a library, asked for by a name put together at run time: the caller's own jar first. */
    private static Class<?> moved(String name, boolean initialize, Class<?> caller) throws ClassNotFoundException {
        int dot = name == null ? -1 : name.lastIndexOf('.');
        java.util.List<String> in = dot <= 0 ? null : Moved.PACKAGES.get(name.substring(0, dot));
        if (in == null) return null;
        java.util.List<String> order = new java.util.ArrayList<>(in);
        if (caller != null) order.sort(java.util.Comparator.comparing(p -> !caller.getModule().getPackages().contains(p)));
        for (String p : order) {
            try {
                return Class.forName(p + name.substring(dot), initialize, ReflectionCompat.class.getClassLoader());
            } catch (ClassNotFoundException ignored) {
                // another jar's
            }
        }
        return null;
    }

    /** The ModLoader classes Forge up to 1.6.4 brought along. They had no package; a mod asks for one by name to see whether ModLoader is there. */
    private static final java.util.Set<String> MODLOADER = java.util.Set.of("ModLoader", "BaseMod", "MLProp", "EntityRendererProxy", "TradeEntry");
    /** Those that were gone with the texture system of 1.5. */
    private static final java.util.Set<String> MODLOADER_147 = java.util.Set.of("ModTextureAnimation", "ModTextureStatic");

    /** The class of that name for a mod of 1.6.4 or older, else null. */
    private static Class<?> modLoaderClass(String name, boolean initialize, Class<?> caller) {
        if (name == null || caller == null) return null;
        if (MODLOADER_147.contains(name) ? !"1.4.7".equals(legacyconnector.v1_6_4.net.minecraft.util.Ids.versionOf(caller))
                : !MODLOADER.contains(name) || !legacyconnector.v1_6_4.net.minecraft.util.Ids.idEraClass(caller)) return null;
        try {
            return Class.forName("legacyconnector.v1_6_4.net.minecraft.src." + name, initialize, ReflectionCompat.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError e) {
            return null;
        }
    }

    /** NeoForge, and packages and classes Minecraft got after 1.12.2. */
    private static final String[] NEWER_ROOTS = {"net.neoforged.", "net.minecraft.core.", "net.minecraft.resources.", "net.minecraft.world.level.",
            "net.minecraft.world.entity.", "net.minecraft.server.level."};

    /**
     * Whether the name is one no game up to 1.12.2 had: the host's own class of that name is not there for a mod of such a version, as on its Forge. Mods
     * look such classes up to tell which game and loader they run on, and would take the host for the game they were written for.
     */
    static boolean isNewerThanOldGame(String name) {
        if (name == null) return false;
        if (name.equals("net.minecraft.SharedConstants")) return true;
        for (String root : NEWER_ROOTS) if (name.startsWith(root)) return true;
        return false;
    }

    private static boolean isLegacyRoot(String name) {
        for (String root : LEGACY_ROOTS) if (name.startsWith(root)) return true;
        return false;
    }

    /** The package roots of the legacy API the calling mod class was translated against (none for a version that keeps Minecraft's own names). */
    static String[] legacyApiOf(Class<?> caller) {
        // the jar itself says which game it was written for
        String written = org.kylebeep.legacyconnector.util.LegacyCallers.writtenFor(caller);
        if (LegacyClassNames.toldOriginals(written)) return written.startsWith("1.7") ? LegacyPrefixes.API_1710 : API_1122;
        String family = null;
        boolean has1710 = false, has1122 = false;
        java.security.CodeSource source = caller == null ? null : caller.getProtectionDomain().getCodeSource();
        for (org.kylebeep.legacyconnector.core.LegacyModRecord rec : org.kylebeep.legacyconnector.core.LegacyMods.all()) {
            String f = org.kylebeep.legacyconnector.core.LegacyMods.family(rec.version);
            has1710 |= "1.7.10".equals(f);
            has1122 |= "1.12.2".equals(f);
            if (family == null && source != null && rec.mainClass != null
                    && java.util.Objects.equals(source, rec.mainClass.getProtectionDomain().getCodeSource())) family = f;
        }
        if ("1.7.10".equals(family)) return LegacyPrefixes.API_1710;
        if ("1.12.2".equals(family)) return API_1122;
        if (family != null) return new String[0];
        // A library jar without a mod class: the versions of the pack that have such an API.
        if (has1710 && !has1122) return LegacyPrefixes.API_1710;
        if (has1122 && !has1710) return API_1122;
        return new String[0];
    }

    /*
     * Production mods reflect on game classes with SRG names (FMLForgePlugin.RUNTIME_DEOBF is true, as in a real 1.7.10
     * client: DragonAPI's ReikaObfuscationHelper picks "func_..." names by it). Literal SRG ids were renamed by the loader;
     * names built at run time are mapped here when the plain lookup fails, then looked up again the same way.
     */

    /**
     * Libraries of the 1.4.7-1.6.4 coremod era (CodeChickenLib's ObfMapping, which ForgeMultipart reads {@code TileEntity.classToNameMap} with) ask for
     * game members by their notch names, as the obfuscated game they were written for has them. Not a mapping the layer can pretend away: the shim has
     * MCP names, so a failed short name is translated with the loader's notch tables ({@link NotchNames}).
     */
    private static boolean maybeNotch(String name) {
        return name.length() <= 3 && !name.isEmpty();
    }

    /**
     * A b1.7.3 game class (shim or synthesized) by its obfuscated or readable Beta name ({@code Minecraft.class.getDeclaredField("a")} for the
     * instance), through Beta's own field list.
     */
    private static Field betaField(Class<?> owner, String name) {
        if (!isBeta(owner)) return null;
        try {
            return org.kylebeep.legacyconnector.vb1_7_3.ReflectionB173.field(owner, name);
        } catch (NoSuchFieldException e) {
            return null;
        }
    }

    /** Whether the mod that asks was built against Beta's dedicated server, whose classes had other letters than the client's. */
    public static boolean betaServerNames() {
        org.kylebeep.legacyconnector.core.LegacyModRecord caller = callerRecord();
        return caller != null && caller.flag("serverNames");
    }

    private static boolean isBeta(Class<?> owner) {
        String type = owner.getName();
        return type.startsWith("legacyconnector.vb1_7_3.") || type.startsWith("legacyconnector_synth.vb1_7_3.");
    }

    /** The same for a method ({@code GuiContainer.class.getDeclaredMethod("a", int.class, int.class)}, the slot under the mouse). */
    private static java.lang.reflect.Method betaMethod(Class<?> owner, String name, Class<?>[] types) {
        return isBeta(owner) ? org.kylebeep.legacyconnector.vb1_7_3.ReflectionB173.method(owner, name, types) : null;
    }

    /**
     * {@code Field.getName()}: a mod up to 1.4.7 walks the fields of a game class for their obfuscated names (TooManyItems does), those of its own release.
     * A stand-in has the name of the field it stands for.
     */
    public static String getName(Field field) {
        if (isBeta(field.getDeclaringClass())) return org.kylebeep.legacyconnector.vb1_7_3.ReflectionB173.name(field);
        if (!org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.isSlot(field)) return NotchNames.ownName(field.getDeclaringClass(), field.getName());
        String owner = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.ownerOf(field), name = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.nameOf(field);
        if (owner == null) return name;
        Class<?> shim = shimOf(owner);
        return shim == null ? name : NotchNames.ownName(shim, name);
    }

    /** The shim class a stand-in's owner names, also for a static field 1.7 took from its class ({@code facade/net/minecraft/block/Block}); null for none. */
    static Class<?> shimOf(String owner) {
        String name = owner.startsWith("facade/") ? owner.substring("facade/".length()) : owner;
        try {
            return Class.forName(SHIM_1710 + name.replace('/', '.'), false, ReflectionCompat.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError e) {
            return null;
        }
    }

    /** {@code Field.getType()}: the type the field had in the game of the mod that asks (IC2 looks for the one field that is exactly a {@code SoundSystem}). */
    public static Class<?> getType(Field field) {
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.isSlot(field)) {
            return OldFieldTypes.typeAsked(field, org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.typeOf(field));
        }
        return field.getDeclaringClass().getName().startsWith(SHIM_1710) ? OldFieldTypes.typeAsked(field, field.getType()) : field.getType();
    }

    /**
     * The object for an access without one to a field that was static in the game of the mod that asks and is not in the shim ({@code SoundManager.sndSystem} up to
     * 1.5.2): the one there is.
     */
    private static Object orTheOne(Field field, Object target) {
        if (target != null || !field.getDeclaringClass().getName().startsWith(SHIM_1710) || !wasStatic(field)) return target;
        try {
            Field one = field.getDeclaringClass().getDeclaredField("INSTANCE");
            return Modifier.isStatic(one.getModifiers()) && one.getType() == field.getDeclaringClass() ? one.get(null) : null;
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    private static boolean wasStatic(Field field) {
        if (Modifier.isStatic(field.getModifiers())) return false;
        String version = legacyconnector.v1_6_4.net.minecraft.util.Ids.sourceVersionOnStack();
        return version != null && LegacyFieldOrder.wasStatic(field.getDeclaringClass(), field.getName(), version);
    }

    private static Field notchField(Class<?> owner, String name, boolean declared) {
        if (!maybeNotch(name)) return null;
        String mcp = NotchNames.field(owner, name);
        if (mcp == null) return null;
        try {
            if (declared) return owner.getDeclaredField(mcp);
            return owner.getField(mcp);
        } catch (NoSuchFieldException e) {
            return null;
        }
    }

    /** A static field 1.7 took from its class ({@code Block.bedrock}), for a 1.6.4-or-older mod (see {@link #facadeMethod}). */
    private static Field facadeField(Class<?> owner, String name) {
        if (!owner.getName().startsWith(SHIM_1710) || !NotchNames.active()) return null;
        org.kylebeep.legacyconnector.core.LegacyModRecord caller = callerRecord();
        if (caller != null && !(caller.version.equals("1.6.4") || caller.version.equals("1.5.2") || caller.version.equals("1.4.7"))) return null;
        for (String legacy : NotchNames.legacyFieldNames(owner, name)) {
            Field found = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.facade(owner, legacy);
            if (found != null) return found;
        }
        return null;
    }

    /** A field a 1.6.4-or-older mod names by its own version's name on a class or field 1.7.10 renamed (NotchNames.forwardField). */
    private static Field forwardField(Class<?> owner, String name, boolean declared) {
        String now = NotchNames.forwardField(owner, name);
        if (now == null) return null;
        try {
            return declared ? owner.getDeclaredField(now) : owner.getField(now);
        } catch (NoSuchFieldException e) {
            return null;
        }
    }

    /** A method a 1.6.4-or-older mod names by its own version's name on a class or method 1.7.10 renamed (NotchNames.forwardMethods). */
    private static java.lang.reflect.Method forwardMethod(Class<?> owner, String name, boolean declared, Class<?>[] types) {
        for (String now : NotchNames.forwardMethods(owner, name)) {
            try {
                return declared ? owner.getDeclaredMethod(now, types) : owner.getMethod(now, types);
            } catch (NoSuchMethodException next) {
                // another candidate
            }
        }
        return null;
    }

    private static final String SHIM_1710 = "legacyconnector.v1_7_10.";
    private static final String FACADE_164 = "legacyconnector.v1_6_4.facade.";

    /**
     * A method 1.7.10 no longer has, looked up by a 1.6.4-or-older mod: the version's facade class declares it as a static method (the linker sends the
     * mod's direct calls there, see {@code Hierarchy.facadeOf}), an instance method with its receiver first. {@link #invoke} puts the receiver in.
     * Only for mods of those versions: a 1.7.10 mod asking whether the old method exists has to hear that it does not.
     */
    private static java.lang.reflect.Method facadeMethod(Class<?> owner, String name, boolean declared, Class<?>[] types) {
        if (owner == null || name == null || !NotchNames.active()) return null;
        org.kylebeep.legacyconnector.core.LegacyModRecord caller = callerRecord();
        if (caller != null && !(caller.version.equals("1.6.4") || caller.version.equals("1.5.2") || caller.version.equals("1.4.7"))) return null;
        Class<?>[] want = types == null ? new Class<?>[0] : types;
        java.util.List<String> names = NotchNames.legacyMethodNames(owner, name);
        java.util.ArrayDeque<Class<?>> todo = new java.util.ArrayDeque<>(java.util.List.of(owner));
        java.util.Set<Class<?>> seen = new java.util.HashSet<>();
        while (!todo.isEmpty()) {
            Class<?> c = todo.poll();
            if (!seen.add(c)) continue;
            if (c.getName().startsWith(SHIM_1710)) {
                java.lang.reflect.Method found = inFacade(c, names, want);
                if (found != null) return found;
            }
            if (declared) return null;
            if (c.getSuperclass() != null) todo.add(c.getSuperclass());
            todo.addAll(java.util.List.of(c.getInterfaces()));
        }
        return null;
    }

    private static java.lang.reflect.Method inFacade(Class<?> shim, java.util.List<String> names, Class<?>[] types) {
        Class<?> facade;
        try {
            facade = Class.forName(FACADE_164 + shim.getName().substring(SHIM_1710.length()), false, ReflectionCompat.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError e) {
            return null;
        }
        Class<?>[] withReceiver = new Class<?>[types.length + 1];
        withReceiver[0] = shim;
        System.arraycopy(types, 0, withReceiver, 1, types.length);
        for (String name : names) {
            for (Class<?>[] shape : new Class<?>[][] {withReceiver, types}) {
                try {
                    return facade.getMethod(name, shape);
                } catch (NoSuchMethodException next) {
                    // the other shape, another name
                }
            }
        }
        return null;
    }

    /** One of {@link #facadeMethod}'s instance methods, called with the arguments the mod knows: one fewer than the facade's. */
    private static boolean isFacadeInstanceCall(java.lang.reflect.Method method, Object[] args) {
        return method.getParameterCount() == (args == null ? 0 : args.length) + 1 && method.getDeclaringClass().getName().startsWith(FACADE_164);
    }

    private static java.lang.reflect.Method notchMethod(Class<?> owner, String name, boolean declared, Class<?>[] types) {
        if (!maybeNotch(name)) return null;
        for (String mcp : NotchNames.methods(owner, name)) {
            try {
                return declared ? owner.getDeclaredMethod(mcp, types) : owner.getMethod(mcp, types);
            } catch (NoSuchMethodException next) {
                // another overload
            }
        }
        return null;
    }

    public static Field getDeclaredField(Class<?> owner, String name) throws NoSuchFieldException {
        if (owner == Field.class && name.equals("modifiers")) return MODIFIERS_PLACEHOLDER;
        if (owner == Thread.class && name.equals("target")) return THREAD_TARGET;
        try {
            return owner.getDeclaredField(name);
        } catch (NoSuchFieldException e) {
            String mcp = SrgNames.field(owner, name);
            if (mcp != null) {
                try {
                    return owner.getDeclaredField(mcp);
                } catch (NoSuchFieldException ignored) {
                    // report the name the mod asked for
                }
            }
            Field notch = notchField(owner, name, true);
            if (notch != null) return notch;
            Field forward = forwardField(owner, name, true);
            if (forward != null) return forward;
            Field facade = facadeField(owner, name);
            if (facade != null) return facade;
            Field beta = betaField(owner, name);
            if (beta != null) return beta;
            Class<?> lower = lowerHalf(owner);
            if (lower != null) {
                try {
                    return getDeclaredField(lower, name);
                } catch (NoSuchFieldException neither) {
                    // the search goes on with the class the mod named
                }
            }
            // a field a legacy coremod's transformer added to this game class: a stand-in over the per-object coremod state
            Field added = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.reflect(owner, name, true);
            if (added != null) return added;
            Field virtual = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.virtual(owner, mcp != null ? mcp : name);
            if (virtual != null) return virtual;
            Field absent = LegacyFieldOrder.absent(owner, mcp != null ? mcp : name);
            if (absent != null) {
                org.kylebeep.legacyconnector.core.degraded.Ledgers.missReflection("field " + owner.getName() + "." + (mcp != null ? mcp : name));
                return absent;
            }
            throw e;
        }
    }

    public static Field getField(Class<?> owner, String name) throws NoSuchFieldException {
        try {
            return owner.getField(name);
        } catch (NoSuchFieldException e) {
            String mcp = SrgNames.field(owner, name);
            if (mcp != null) {
                try {
                    return owner.getField(mcp);
                } catch (NoSuchFieldException ignored) {
                    // report the name the mod asked for
                }
            }
            Field notch = notchField(owner, name, false);
            if (notch != null) return notch;
            Field forward = forwardField(owner, name, false);
            if (forward != null) return forward;
            for (Class<?> c = owner; c != null; c = c.getSuperclass()) {
                Field facade = facadeField(c, name);
                if (facade != null) return facade;
            }
            Field beta = betaField(owner, name);
            if (beta != null && java.lang.reflect.Modifier.isPublic(beta.getModifiers())) return beta;
            Field added = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.reflect(owner, name, false);
            if (added != null) return added;
            for (Class<?> c = owner; c != null; c = c.getSuperclass()) {
                Field virtual = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.virtual(c, mcp != null ? mcp : name);
                if (virtual != null) return virtual;
            }
            throw e;
        }
    }


    /**
     * {@code Class.getFields()}: the shim's access widener makes the private fields of shim classes public, so a legacy subclass
     * of e.g. {@code AchievementPage} would list their instance fields, which a mod looping over the fields with {@code get(null)}
     * (Lion King's achievement list) trips over. Instance fields declared by shim classes are left out, as they were private.
     */
    public static Field[] getFields(Class<?> owner) {
        Field[] all = withMovedRegistryFields(owner, owner.getFields());
        java.util.ArrayList<Field> kept = new java.util.ArrayList<>(all.length);
        for (Field f : all) {
            String declaring = f.getDeclaringClass().getName();
            if (!java.lang.reflect.Modifier.isStatic(f.getModifiers())
                    && (declaring.startsWith("legacyconnector.") || declaring.startsWith("legacyconnector_synth."))) continue;
            kept.add(f);
        }
        return kept.toArray(new Field[0]);
    }

    /**
     * {@code Class.getDeclaredFields()}, the one route of every legacy pipeline (1.7.10-1.12.2: JavaCompatRedirects; 1.16.5-1.20.1:
     * {@code Early1201.classGetDeclaredFields}):
     * <ul>
     *   <li>a shim class of a game class lists its fields in the order the legacy (Forge-patched) class declared them, so a mod that takes a field by
     *   its position gets the one it got on Forge ({@link LegacyFieldOrder}; any other class keeps the JVM's order);</li>
     *   <li>up to 1.19.2 {@code Registry} declared every registry's key ({@code ENTITY_TYPE_REGISTRY}) and the built-in registries ({@code ENTITY_TYPE});
     *   1.19.3 moved them to {@code Registries} and {@code BuiltInRegistries}. Mods that walk Registry's fields for them (KubeJS builds a
     *   string-to-object converter per registry that way, so a script's {@code "zombie"} becomes an entity type) find them again.</li>
     * </ul>
     */
    public static Field[] getDeclaredFields(Class<?> owner) {
        if (owner.getName().startsWith("legacyconnector.vb1_7_3.")) return org.kylebeep.legacyconnector.vb1_7_3.ReflectionB173.declaredFields(owner);
        return withMovedRegistryFields(owner, LegacyFieldOrder.declaredFields(owner));
    }

    private static volatile Field[] movedRegistryFields;

    public static Field[] withMovedRegistryFields(Class<?> owner, Field[] own) {
        if (!owner.isInterface() || !owner.getName().equals("net.minecraft.core.Registry")) return own;
        Field[] moved = movedRegistryFields;
        if (moved == null) {
            java.util.ArrayList<Field> out = new java.util.ArrayList<>();
            for (String holder : new String[] {"net.minecraft.core.registries.Registries", "net.minecraft.core.registries.BuiltInRegistries"}) {
                try {
                    for (Field f : Class.forName(holder, false, owner.getClassLoader()).getFields())
                        if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) out.add(f);
                } catch (ClassNotFoundException ignored) {
                    // not this host's layout
                }
            }
            movedRegistryFields = moved = out.toArray(new Field[0]);
        }
        Field[] all = java.util.Arrays.copyOf(own, own.length + moved.length);
        System.arraycopy(moved, 0, all, own.length, moved.length);
        return all;
    }

    public static java.lang.reflect.Method getMethod(Class<?> owner, String name, Class<?>... types) throws NoSuchMethodException {
        if (owner == org.spongepowered.asm.mixin.Mixins.class && name.startsWith("addConfiguration") && legacyApiOf(Reflection.getCallerClass(2)).length > 0) {
            // as for the direct call: the translation registered the config, Mixin would take the untranslated one
            return org.kylebeep.legacyconnector.mixinplugin.LegacyMixinRegistration.class.getMethod(name, types);
        }
        try {
            return owner.getMethod(name, types);
        } catch (NoSuchMethodException e) {
            String mcp = SrgNames.method(owner, name);
            if (mcp != null) {
                try {
                    return owner.getMethod(mcp, types);
                } catch (NoSuchMethodException ignored) {
                    // report the name the mod asked for
                }
            }
            java.lang.reflect.Method notch = notchMethod(owner, name, false, types);
            if (notch != null) return notch;
            java.lang.reflect.Method forward = forwardMethod(owner, name, false, types);
            if (forward != null) return forward;
            java.lang.reflect.Method facade = facadeMethod(owner, name, false, types);
            if (facade != null) return facade;
            java.lang.reflect.Method beta = betaMethod(owner, name, types);
            if (beta != null && java.lang.reflect.Modifier.isPublic(beta.getModifiers())) return beta;
            java.lang.reflect.Method near = shimNear(owner, name, false, types);
            if (near != null) return near;
            throw e;
        }
    }

    /** Whether reads of the field are redirected (a virtual field of the shim, or a field a coremod added): a plain handle sees the empty one. */
    private static boolean isRedirected(Field field, boolean write) {
        return org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.isSlot(field) || virtualAccessor(field, write) != null;
    }

    /** The parameters a field's getter handle takes: the object it is read from, none for a static field (a stand-in's own class says nothing about it). */
    private static Class<?>[] holderTypes(Field field) {
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.isSlot(field)) {
            return org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.holderTypes(field);
        }
        return Modifier.isStatic(field.getModifiers()) ? new Class<?>[0] : new Class<?>[] {field.getDeclaringClass()};
    }

    /** The getter handle of a field, through {@link #get} for redirected fields (mods' reflection helpers turn fields into handles). */
    public static java.lang.invoke.MethodHandle unreflectGetter(java.lang.invoke.MethodHandles.Lookup lookup, Field field)
            throws IllegalAccessException {
        java.util.Objects.requireNonNull(lookup);
        java.util.Objects.requireNonNull(field);
        if (!isRedirected(field, false)) return lookup.unreflectGetter(field);
        try {
            var getter = java.lang.invoke.MethodHandles.lookup().findStatic(ReflectionCompat.class, "get",
                    java.lang.invoke.MethodType.methodType(Object.class, Field.class, Object.class));
            getter = java.lang.invoke.MethodHandles.insertArguments(getter, 0, field);
            Class<?>[] holder = holderTypes(field);
            if (holder.length == 0) getter = java.lang.invoke.MethodHandles.insertArguments(getter, 0, new Object[] { null });
            return getter.asType(java.lang.invoke.MethodType.methodType(field.getType(), holder));
        } catch (NoSuchMethodException impossible) {
            throw new AssertionError(impossible);
        }
    }

    /** Recreate setters for the JDK 8 modifiers field and for a Field explicitly made non-final. */
    public static java.lang.invoke.MethodHandle unreflectSetter(java.lang.invoke.MethodHandles.Lookup lookup, Field field)
            throws IllegalAccessException {
        java.util.Objects.requireNonNull(lookup);
        java.util.Objects.requireNonNull(field);
        try {
            if (field.equals(MODIFIERS_PLACEHOLDER)) {
                lookup.unreflectSetter(field); // retain caller access and accessibility checks
                return java.lang.invoke.MethodHandles.lookup().findStatic(ReflectionCompat.class, "setModifierBits",
                        java.lang.invoke.MethodType.methodType(void.class, Field.class, int.class));
            }
            if (isRedirected(field, true)) {
                var setter = java.lang.invoke.MethodHandles.lookup().findStatic(ReflectionCompat.class, "set",
                        java.lang.invoke.MethodType.methodType(void.class, Field.class, Object.class, Object.class));
                setter = java.lang.invoke.MethodHandles.insertArguments(setter, 0, field);
                Class<?>[] holder = holderTypes(field);
                if (holder.length == 0) {
                    setter = java.lang.invoke.MethodHandles.insertArguments(setter, 0, new Object[] { null });
                    return setter.asType(java.lang.invoke.MethodType.methodType(void.class, field.getType()));
                }
                return setter.asType(java.lang.invoke.MethodType.methodType(void.class, holder[0], field.getType()));
            }
            if (!isUnfinalized(field) || !Modifier.isFinal(field.getModifiers())) return lookup.unreflectSetter(field);
            try {
                return lookup.unreflectSetter(field);
            } catch (IllegalAccessException finalDenied) {
                // Reading has the same member visibility requirement as writing a non-final field.
                // If this fails, retain the original setter failure instead of broadening access.
                java.lang.invoke.MethodHandle getter;
                try { getter = lookup.unreflectGetter(field); }
                catch (IllegalAccessException inaccessible) { throw finalDenied; }
                var setter = java.lang.invoke.MethodHandles.lookup().findStatic(ReflectionCompat.class, "set",
                        java.lang.invoke.MethodType.methodType(void.class, Field.class, Object.class, Object.class));
                setter = java.lang.invoke.MethodHandles.insertArguments(setter, 0, field);
                if (Modifier.isStatic(field.getModifiers())) {
                    setter = java.lang.invoke.MethodHandles.insertArguments(setter, 0, new Object[] { null });
                    return setter.asType(java.lang.invoke.MethodType.methodType(void.class, field.getType()));
                }
                return setter.asType(java.lang.invoke.MethodType.methodType(void.class, getter.type().parameterType(0), field.getType()));
            }
        } catch (NoSuchMethodException impossible) {
            throw new AssertionError(impossible);
        }
    }

    public static int getModifiers(Field field) {
        int modifiers = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.isSlot(field)
                ? org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.modifiers(field) : field.getModifiers();
        if (field.getDeclaringClass().getName().startsWith(SHIM_1710) && wasStatic(field)) modifiers |= Modifier.STATIC;
        return isUnfinalized(field) ? modifiers & ~Modifier.FINAL : modifiers;
    }

    private static synchronized void setModifierBits(Field field, int value) {
        java.util.Objects.requireNonNull(field);
        expungeUnfinalized();
        if ((value & Modifier.FINAL) == 0) UNFINALIZED.add(new FieldRef(field, MODIFIER_QUEUE));
        else UNFINALIZED.remove(new FieldRef(field, null));
    }

    public static void setInt(Field field, Object target, int value) throws IllegalAccessException {
        target = orTheOne(field, target);
        Field older = OldFieldTypes.writtenAs(field, value);
        if (older != null) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.reflectSet(older, target, value);
            return;
        }
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.isSlot(field)) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.reflectSet(field, target, OldFieldTypes.standInWritten(field, value));
            return;
        }
        if (field.equals(MODIFIERS_PLACEHOLDER)) {
            if (target instanceof Field f) setModifierBits(f, value);
            return;
        }
        if (EnumFieldCompat.isEnumInternal(field)) {
            // Enum.ordinal: java.lang is closed to legacy mods since Java 16
            EnumFieldCompat.setInt(field, target, value);
            return;
        }
        if (setVirtual(field, target, value)) return;
        try {
            field.setInt(target, value);
        } catch (IllegalAccessException e) {
            if (!unsafePut(field, target, value)) throw e;
        }
        afterFieldWrite(field, target);
    }

    public static void set(Field field, Object target, Object value) throws IllegalAccessException {
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.isSlot(field)) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.reflectSet(field, target, OldFieldTypes.standInWritten(field, value));
            return;
        }
        if (field.equals(MODIFIERS_PLACEHOLDER)) {
            if (target instanceof Field f && value instanceof Integer bits) setModifierBits(f, bits); // set(f, bits) as well as setInt(f, bits)
            return;
        }
        if (value == null && target == null && field.getDeclaringClass().getName().startsWith("legacyconnector.") && NULLED_STATICS.incrementAndGet() <= 5) {
            // a mod clearing a game static (Biomes O' Plenty's vanilla biomes): name who did it
            StackTraceElement[] st = new Throwable().getStackTrace();
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Reflection").info("{}.{} set to null by {}", field.getDeclaringClass().getName(), field.getName(),
                    st.length > 1 ? st[1] : "?");
        }
        target = orTheOne(field, target);
        Field older = OldFieldTypes.writtenAs(field, value);
        if (older != null) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.reflectSet(older, target, value);
            return;
        }
        if (EnumFieldCompat.isEnumInternal(field)) {
            // Enum.ordinal / Enum.name: java.lang is closed to legacy mods since Java 16
            EnumFieldCompat.set(field, target, value);
            return;
        }
        java.lang.reflect.Method setter = virtualAccessor(field, true);
        if (setter != null) {
            invokeVirtual(setter, field, target, value);
            return;
        }
        if (value != null && !field.getType().isPrimitive() && !field.getType().isInstance(value)) {
            // another legacy version's object, or its view, into this version's field (Botania Tweaks writing its replacement blocks, 1.12.2
            // add-on classes extending 1.7.10 Botania's, into 1.7.10 Botania's ModBlocks): the object as this version's
            try {
                value = org.kylebeep.legacyconnector.core.crossversion.CrossVersion.convert(value, field.getType());
            } catch (RuntimeException e) {
                // no conversion: the write fails as it would have
            }
        }
        try {
            field.set(target, value);
        } catch (IllegalAccessException e) {
            if (!unsafePut(field, target, value)) throw e;
        }
        afterFieldWrite(field, target);
    }

    public static void setBoolean(Field field, Object target, boolean value) throws IllegalAccessException {
        target = orTheOne(field, target);
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.isSlot(field)) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.reflectSet(field, target, value);
            return;
        }
        if (setVirtual(field, target, value)) return;
        try {
            field.setBoolean(target, value);
        } catch (IllegalAccessException e) {
            if (!unsafePut(field, target, value)) throw e;
        }
    }

    public static void setLong(Field field, Object target, long value) throws IllegalAccessException {
        target = orTheOne(field, target);
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.isSlot(field)) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.reflectSet(field, target, value);
            return;
        }
        if (setVirtual(field, target, value)) return;
        try {
            field.setLong(target, value);
        } catch (IllegalAccessException e) {
            if (!unsafePut(field, target, value)) throw e;
        }
        afterFieldWrite(field, target);
    }

    public static void setFloat(Field field, Object target, float value) throws IllegalAccessException {
        target = orTheOne(field, target);
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.isSlot(field)) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.reflectSet(field, target, value);
            return;
        }
        if (setVirtual(field, target, value)) return;
        try {
            field.setFloat(target, value);
        } catch (IllegalAccessException e) {
            if (!unsafePut(field, target, value)) throw e;
        }
        afterFieldWrite(field, target);
    }

    public static void setDouble(Field field, Object target, double value) throws IllegalAccessException {
        target = orTheOne(field, target);
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.isSlot(field)) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.reflectSet(field, target, value);
            return;
        }
        if (setVirtual(field, target, value)) return;
        try {
            field.setDouble(target, value);
        } catch (IllegalAccessException e) {
            if (!unsafePut(field, target, value)) throw e;
        }
    }

    /** Writes a final field the JVM refused to write. Only used for fields that are actually final. */
    private static boolean unsafePut(Field field, Object target, Object value) {
        // Reached when the JVM refused the write: a final field, or a private field of a JDK class.
        if (!isStaticOk(field, target)) return false;
        Class<?> t = field.getType();
        // a raw write of a wrong-typed reference would break the heap: leave the refusal to the caller
        if (!t.isPrimitive() && value != null && !t.isInstance(value)) return false;
        boolean isStatic = Modifier.isStatic(field.getModifiers());
        if (isStatic) initialize(field.getDeclaringClass());
        Object base = isStatic ? UNSAFE.staticFieldBase(field) : target;
        long offset = isStatic ? UNSAFE.staticFieldOffset(field) : UNSAFE.objectFieldOffset(field);
        if (t == int.class) UNSAFE.putIntVolatile(base, offset, ((Number) value).intValue());
        else if (t == long.class) UNSAFE.putLongVolatile(base, offset, ((Number) value).longValue());
        else if (t == boolean.class) UNSAFE.putBooleanVolatile(base, offset, (Boolean) value);
        else if (t == float.class) UNSAFE.putFloatVolatile(base, offset, ((Number) value).floatValue());
        else if (t == double.class) UNSAFE.putDoubleVolatile(base, offset, ((Number) value).doubleValue());
        else if (t == short.class) UNSAFE.putShortVolatile(base, offset, ((Number) value).shortValue());
        else if (t == byte.class) UNSAFE.putByteVolatile(base, offset, ((Number) value).byteValue());
        else if (t == char.class) UNSAFE.putCharVolatile(base, offset, (Character) value);
        else UNSAFE.putObjectVolatile(base, offset, value);
        return true;
    }

    /** A static field, or an instance field with a target of its class (Unsafe does not check, a wrong object would be corrupted). */
    private static boolean isStaticOk(Field field, Object target) {
        return Modifier.isStatic(field.getModifiers()) || field.getDeclaringClass().isInstance(target);
    }

    /**
     * {@code setAccessible(true)} that tolerates the module system's refusal (private fields of JDK classes, which
     * legacy mods reflected into freely on Java 8): reads and writes of such fields then go through Unsafe.
     */
    /** Layout twin of AccessibleObject's first field, to find where {@code override} lives (the field itself is hidden). */
    @SuppressWarnings("unused")
    private static final class OverrideProbe {
        boolean override;
    }

    /** Offset of AccessibleObject.override, checked against a real member once; -1 when the probe's layout does not match. */
    private static final long OVERRIDE_OFFSET = overrideOffset();

    private static long overrideOffset() {
        try {
            long offset = UNSAFE.objectFieldOffset(OverrideProbe.class.getDeclaredField("override"));
            Field probe = OverrideProbe.class.getDeclaredField("override");
            probe.setAccessible(true);
            boolean on = UNSAFE.getBoolean(probe, offset);
            probe.setAccessible(false);
            boolean off = UNSAFE.getBoolean(probe, offset);
            return on && !off ? offset : -1L;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return -1L;
        }
    }

    /** Whether the forced override flag is usable on this JVM (tests). */
    static boolean canForceAccess() {
        return OVERRIDE_OFFSET >= 0;
    }

    public static void setAccessible(java.lang.reflect.AccessibleObject object, boolean flag) {
        // a null here is the mod's own bug (a failed lookup); the forced write below would crash the JVM on it
        if (object == null) throw new NullPointerException("Cannot invoke \"java.lang.reflect.AccessibleObject.setAccessible(boolean)\" because the reflected member is null");
        try {
            object.setAccessible(flag);
        } catch (RuntimeException e) {
            // InaccessibleObjectException (a JDK member in a module that is not opened to the mod): the legacy mod ran
            // on a JVM with no such protection, so force the override flag. Fields also have the get/set fallbacks
            // (Enum.ordinal and Enum.name writes go through EnumFieldCompat either way).
            if (flag && OVERRIDE_OFFSET >= 0) {
                try {
                    UNSAFE.putBoolean(object, OVERRIDE_OFFSET, true);
                } catch (RuntimeException ignored) {
                    // stays inaccessible
                }
            }
        }
    }

    public static void setAccessible(java.lang.reflect.Method method, boolean flag) {
        setAccessible((java.lang.reflect.AccessibleObject) method, flag);
    }

    public static void setAccessible(java.lang.reflect.Constructor<?> constructor, boolean flag) {
        setAccessible((java.lang.reflect.AccessibleObject) constructor, flag);
    }

    public static void setAccessible(Field field, boolean flag) {
        setAccessible((java.lang.reflect.AccessibleObject) field, flag);
    }

    /**
     * The shim declares fields legacy code only knows as virtual ones (reads are redirected to {@code mcc$get$<name>}); reflection
     * on such a field must go the same way, or it sees the empty phantom (mods' own reflection helpers for {@code NBTTagList.tagList}).
     */
    private static final java.util.Map<Field, java.lang.reflect.Method[]> VIRTUAL = new java.util.concurrent.ConcurrentHashMap<>();

    private static java.lang.reflect.Method virtualAccessor(Field field, boolean write) {
        if (!field.getDeclaringClass().getName().startsWith("legacyconnector.")) return null;
        java.lang.reflect.Method m = VIRTUAL.computeIfAbsent(field, f -> {
            java.lang.reflect.Method[] found = new java.lang.reflect.Method[2];
            int base = Modifier.isStatic(f.getModifiers()) ? 0 : 1;
            for (java.lang.reflect.Method candidate : f.getDeclaringClass().getDeclaredMethods()) {
                if (!Modifier.isStatic(candidate.getModifiers())) continue;
                if (candidate.getName().equals("mcc$get$" + f.getName()) && candidate.getParameterCount() == base) found[0] = candidate;
                else if (candidate.getName().equals("mcc$set$" + f.getName()) && candidate.getParameterCount() == base + 1) found[1] = candidate;
            }
            return found;
        })[write ? 1 : 0];
        return m;
    }

    /**
     * A primitive write to a field the shim only mimics (a {@code mcc$set$} accessor stands for it, as for {@link #set}): goes to the accessor,
     * so {@code setInt} reaches the modern state the same way {@code set} does. False for a plain field.
     */
    private static boolean setVirtual(Field field, Object target, Object value) {
        java.lang.reflect.Method setter = virtualAccessor(field, true);
        if (setter == null) return false;
        invokeVirtual(setter, field, target, value);
        return true;
    }

    private static Object invokeVirtual(java.lang.reflect.Method accessor, Field field, Object target, Object... value) {
        Object[] args = Modifier.isStatic(field.getModifiers()) ? value
                : value.length == 0 ? new Object[] {target} : new Object[] {target, value[0]};
        try {
            accessor.setAccessible(true);
            return accessor.invoke(null, args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("virtual field accessor " + accessor, e);
        }
    }

    public static Object get(Field field, Object target) throws IllegalAccessException {
        if (target == null && field.getType() == String.class && "MC_VERSION".equals(field.getName()) && isHostVersionConstant(field.getDeclaringClass())) {
            String own = callerSourceVersion();   // javac inlined the mod's own version in its direct reads: a reflective read says the same
            if (own != null) return own;
        }
        if (field != null && field.equals(THREAD_TARGET)) return threadTarget((Thread) target);
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.isSlot(field)) return OldFieldTypes.standInRead(org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.reflectGet(field, target));
        target = orTheOne(field, target);
        Field older = OldFieldTypes.retyped(field);
        if (older != null) {
            org.kylebeep.legacyconnector.core.LegacyModRecord mod = callerRecord();
            if (mod != null && OldFieldTypes.facadeShapes(mod.version)) return OldFieldTypes.standInRead(org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.reflectGet(older, target));
        }
        java.lang.reflect.Method getter = virtualAccessor(field, false);
        if (getter != null) return OldFieldTypes.asRead(field, invokeVirtual(getter, field, target));
        if (target instanceof FieldSync sync) sync.mcc$beforeFieldRead(field);
        try {
            return OldFieldTypes.asRead(field, field.get(target));
        } catch (IllegalAccessException e) {
            if (!isStaticOk(field, target)) throw e;
            return unsafeGet(field, target);
        }
    }

    private static boolean isHostVersionConstant(Class<?> owner) {
        String n = owner.getName();
        return n.equals("legacyconnector.v1_12_2.net.minecraftforge.fml.common.Loader") || n.equals("legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge");
    }

    /** The Minecraft version the translated mod on top of the stack was written for (a source version hosted on 1.12.2), or null. */
    private static String callerSourceVersion() {
        org.kylebeep.legacyconnector.core.LegacyModRecord r = callerRecord();
        return r != null && r.metadata != null && r.metadata.has("sourceVersion") ? r.metadata.get("sourceVersion").getAsString() : null;
    }

    /** The translated mod on top of the stack, or null. */
    static org.kylebeep.legacyconnector.core.LegacyModRecord callerRecord() {
        try {
            return StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk(frames -> frames.map(f -> f.getDeclaringClass().getModule())
                    .filter(m -> m != null && m.isNamed() && "TRANSFORMER".equals(m.getClassLoader() == null ? null : m.getClassLoader().getName()))
                    .map(m -> org.kylebeep.legacyconnector.core.LegacyMods.find(m.getName()))
                    .filter(r -> r != null).findFirst().orElse(null));
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    // A field a coremod or the shim only provides virtually has no value until something writes it; a primitive one reads as its default then.

    public static int getInt(Field field, Object target) throws IllegalAccessException {
        return get(field, target) instanceof Number n ? n.intValue() : 0;
    }

    public static long getLong(Field field, Object target) throws IllegalAccessException {
        return get(field, target) instanceof Number n ? n.longValue() : 0L;
    }

    public static boolean getBoolean(Field field, Object target) throws IllegalAccessException {
        return get(field, target) instanceof Boolean b && b;
    }

    public static float getFloat(Field field, Object target) throws IllegalAccessException {
        return get(field, target) instanceof Number n ? n.floatValue() : 0.0F;
    }

    public static double getDouble(Field field, Object target) throws IllegalAccessException {
        return get(field, target) instanceof Number n ? n.doubleValue() : 0.0D;
    }

    /**
     * Field.get/set initialize the declaring class; Unsafe does not, so a static read through it before anything else touched the class saw the
     * default (Kotlin's objectInstance read a Kotlin object's INSTANCE as null: "null cannot be cast to non-null type T").
     */
    private static void initialize(Class<?> c) {
        try {
            Class.forName(c.getName(), true, c.getClassLoader());
        } catch (ClassNotFoundException | LinkageError ignored) {
            // the reflective access reports the class's own failure
        }
    }

    /** Stands for {@code Thread.target}, which Java 19 moved into {@code Thread.holder.task} (ComputerCraft add-ons tell a Lua thread by it). */
    private Runnable target;
    private static final Field THREAD_TARGET;

    static {
        try {
            THREAD_TARGET = ReflectionCompat.class.getDeclaredField("target");
        } catch (NoSuchFieldException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    /** What the thread runs: null for one that overrides {@code run()} or has ended. */
    private static Runnable threadTarget(Thread thread) {
        java.util.Objects.requireNonNull(thread);
        try {
            Object holder = unsafeGet(Thread.class.getDeclaredField("holder"), thread);
            return holder == null ? null : (Runnable) unsafeGet(holder.getClass().getDeclaredField("task"), holder);
        } catch (NoSuchFieldException e) {
            return null;
        }
    }

    private static Object unsafeGet(Field field, Object target) {
        boolean isStatic = Modifier.isStatic(field.getModifiers());
        if (isStatic) initialize(field.getDeclaringClass());
        Object base = isStatic ? UNSAFE.staticFieldBase(field) : target;
        long offset = isStatic ? UNSAFE.staticFieldOffset(field) : UNSAFE.objectFieldOffset(field);
        Class<?> t = field.getType();
        if (t == int.class) return UNSAFE.getIntVolatile(base, offset);
        if (t == long.class) return UNSAFE.getLongVolatile(base, offset);
        if (t == boolean.class) return UNSAFE.getBooleanVolatile(base, offset);
        if (t == float.class) return UNSAFE.getFloatVolatile(base, offset);
        if (t == double.class) return UNSAFE.getDoubleVolatile(base, offset);
        if (t == short.class) return UNSAFE.getShortVolatile(base, offset);
        if (t == byte.class) return UNSAFE.getByteVolatile(base, offset);
        if (t == char.class) return UNSAFE.getCharVolatile(base, offset);
        return UNSAFE.getObjectVolatile(base, offset);
    }
}
