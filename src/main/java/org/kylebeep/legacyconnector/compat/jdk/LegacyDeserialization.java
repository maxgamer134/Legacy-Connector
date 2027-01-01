package org.kylebeep.legacyconnector.compat.jdk;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.lang.reflect.Proxy;
import java.security.CodeSource;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A deny-by-default deserialization filter for hosted legacy code (the loader's {@code JavaCompatRedirects.guardDeserialization} sends a mod's
 * {@code new ObjectInputStream(in)}, the super call of its own subclass, {@code setObjectInputFilter} and commons-lang's
 * {@code SerializationUtils.deserialize} here). Old mods read Java-serialized data from the network and from files with no filter; a crafted
 * stream naming a "gadget" class of some library on the class path runs code while it is read. The filter allows only:
 * <ul>
 * <li>primitives and arrays of allowed types;</li>
 * <li>the value types of the JDK ({@code java.lang}, {@code java.util}, {@code java.math}, {@code java.time}, {@code java.text},
 * {@code java.io}, {@code java.net.URI}; not reflection, RMI, JMX or {@code sun.*});</li>
 * <li>the collections of the libraries Minecraft ships (Guava, fastutil, Gson's map);</li>
 * <li>exceptions of {@code java.base} and of the game platform (Minecraft, NeoForge, Mojang's and the shipped libraries'), for mods that send
 * an error whole;</li>
 * <li>the calling mod's own classes, its declared dependencies' classes and the layer's (same module, else same code source).</li>
 * </ul>
 * Classes of well-known gadget packages are refused even inside a mod (a mod that shades such a library). A JVM-wide filter
 * ({@code jdk.serialFilter}) and a filter the mod sets itself still apply on top. Everything else is refused with one warning per caller and
 * class that names the setting to turn it off: {@code legacy.deserializationFilter = enforce | log | off} (log: allowed, but reported).
 */
public final class LegacyDeserialization {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Deserialization");
    private static final StackWalker WALKER = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);
    public static final String SETTING = "legacy.deserializationFilter";

    public enum Mode { ENFORCE, LOG, OFF }

    /** Set by tests; null: the system property {@code legacyconnector.deserializationFilter}, else the setting. */
    static volatile Mode forcedMode;
    private static volatile Mode mode;
    /** The code-source keys of a caller's declared dependencies (replaced in tests). */
    static Function<Class<?>, Set<String>> dependencySources = LegacyDeserialization::modDependencies;

    private static final List<String> JDK_PACKAGES = List.of("java.lang", "java.util", "java.util.concurrent", "java.util.concurrent.atomic",
            "java.util.concurrent.locks", "java.util.regex", "java.math", "java.time", "java.time.chrono", "java.time.format", "java.time.temporal",
            "java.time.zone", "java.text", "java.io");
    private static final Set<String> JDK_CLASSES = Set.of("java.net.URI");
    private static final List<String> LIBRARY_PREFIXES = List.of("com.google.common.collect.", "com.google.common.base.",
            "com.google.common.primitives.", "it.unimi.dsi.fastutil.", "com.google.gson.internal.LinkedTreeMap");
    /** Exception packages of the game platform (Minecraft, NeoForge and the libraries they ship) a stream may hold an exception of. */
    private static final List<String> PLATFORM_THROWABLE_PREFIXES = List.of("net.minecraft.", "net.neoforged.", "com.mojang.", "com.google.gson.",
            "com.google.common.", "io.netty.", "org.apache.logging.log4j.");
    /** Packages of known gadget chains, matched also when a mod relocated them ({@code a.b.shadow.org.apache...}). */
    private static final List<String> GADGET_PACKAGES = List.of("org.apache.commons.collections.functors.",
            "org.apache.commons.collections4.functors.", "org.apache.commons.beanutils.", "org.codehaus.groovy.runtime.", "org.apache.xalan.",
            "com.sun.org.apache.xalan.", "org.springframework.", "com.mchange.v2.c3p0.", "com.sun.syndication.feed.impl.", "com.rometools.rome.feed.impl.",
            "org.hibernate.", "org.mozilla.javascript.", "org.python.core.", "clojure.", "bsh.", "com.sun.rowset.", "javax.management.", "java.rmi.",
            "sun.rmi.", "com.sun.jndi.", "org.apache.myfaces.", "org.jboss.interceptor.", "com.alibaba.fastjson.", "net.sf.json.",
            "org.apache.commons.fileupload.", "org.apache.wicket.util.upload.", "com.vaadin.data.util.", "org.apache.click.control.",
            "org.apache.commons.configuration.", "org.apache.commons.configuration2.");

    /** Far more than mods' data has: an array's elements are made before they are read, and nesting is read on the thread's stack. */
    static final long MAX_ARRAY_BYTES = 64L << 20;
    static final long MAX_DEPTH = 500; // nested lists overflow a default stack at about twice that
    static final long MAX_REFERENCES = 10_000_000;
    static final long MAX_STREAM_BYTES = 256L << 20;

    private static final Map<String, Boolean> WARNED = new ConcurrentHashMap<>();
    private static final AtomicInteger WARNINGS = new AtomicInteger();
    private static final int MAX_WARNINGS = 200;
    private static final Map<Module, Set<String>> DEPENDENCIES = new ConcurrentHashMap<>();

    private LegacyDeserialization() {}

    /** {@code new ObjectInputStream(in)} in a hosted mod. */
    public static ObjectInputStream objectInputStream(InputStream in) throws IOException {
        Class<?> caller = WALKER.getCallerClass();
        ObjectInputStream stream = new ObjectInputStream(in);
        install(stream, caller);
        return stream;
    }

    /** After the super call of a hosted mod's own {@code ObjectInputStream} subclass. */
    public static void guard(ObjectInputStream stream) {
        install(stream, WALKER.getCallerClass());
    }

    /**
     * {@code stream.setObjectInputFilter(filter)} in a hosted mod: a stream this class guards keeps its guard and runs the mod's filter too (a
     * second {@code setObjectInputFilter} would throw); any other stream gets the call.
     */
    public static void setObjectInputFilter(ObjectInputStream stream, ObjectInputFilter filter) {
        if (stream.getObjectInputFilter() instanceof Guard guard) {
            Objects.requireNonNull(filter, "filter");
            synchronized (guard) {
                if (guard.modFilter != null) throw new IllegalStateException("filter can not be set more than once");
                guard.modFilter = filter;
            }
            return;
        }
        stream.setObjectInputFilter(filter);
    }

    /** commons-lang3 {@code SerializationUtils.deserialize(InputStream)} in a hosted mod. */
    public static Object deserialize(InputStream in) {
        return deserialize(in, WALKER.getCallerClass());
    }

    /** commons-lang3 {@code SerializationUtils.deserialize(byte[])} in a hosted mod. */
    public static Object deserialize(byte[] data) {
        Objects.requireNonNull(data, "objectData");
        return deserialize(new ByteArrayInputStream(data), WALKER.getCallerClass());
    }

    private static Object deserialize(InputStream in, Class<?> caller) {
        Objects.requireNonNull(in, "inputStream");
        try (ObjectInputStream stream = new ObjectInputStream(in)) {
            install(stream, caller);
            return stream.readObject();
        } catch (ClassNotFoundException | IOException e) {
            throw new org.apache.commons.lang3.SerializationException(e);
        }
    }

    static void install(ObjectInputStream stream, Class<?> caller) {
        Mode m = mode();
        if (m == Mode.OFF) return;
        try {
            stream.setObjectInputFilter(new Guard(caller, stream.getObjectInputFilter(), m == Mode.LOG));
        } catch (RuntimeException e) {
            if (WARNED.putIfAbsent("install", Boolean.TRUE) == null) LOG.warn("Could not filter a legacy mod's deserialization: {}", e.toString());
        }
    }

    static Mode mode() {
        Mode forced = forcedMode;
        if (forced != null) return forced;
        Mode m = mode;
        if (m == null) mode = m = readMode();
        return m;
    }

    private static Mode readMode() {
        String v = org.kylebeep.legacyconnector.compat.CompatFlags.DESERIALIZATION_FILTER.get();
        if (v == null) {
            try {
                v = org.kylebeep.legacyconnector.core.LegacyConfig.currentValue(SETTING, "enforce");
            } catch (RuntimeException | LinkageError e) {
                v = "enforce";
            }
        }
        return switch (v.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "log" -> Mode.LOG;
            case "off", "false" -> Mode.OFF;
            default -> Mode.ENFORCE;
        };
    }

    /** True when a stream read by {@code caller} may hold an instance of {@code type}. */
    static boolean allowed(Class<?> type, Class<?> caller) {
        Class<?> c = type;
        while (c.isArray()) c = c.getComponentType();
        if (c.isPrimitive()) return true;
        String name = c.getName();
        if (gadget(name)) return false;
        if (Proxy.isProxyClass(c)) {
            for (Class<?> i : c.getInterfaces()) if (!allowed(i, caller)) return false;
            return true;
        }
        if (jdkValue(c)) return true;
        // an exception sent whole (a mod that reports a server error to the client): the JDK's and the game platform's exception types too;
        // a JDK module other than java.base stays out (JMX's BadAttributeValueExpException starts several known chains)
        if (Throwable.class.isAssignableFrom(c) && platformThrowable(c)) return true;
        for (String p : LIBRARY_PREFIXES) if (name.startsWith(p)) return true;
        String key = sourceKey(c);
        if (key == null) return false;
        if (key.equals(sourceKey(caller)) || key.equals(sourceKey(LegacyDeserialization.class))) return true;
        Set<String> deps = caller == null ? Set.of() : dependencySources.apply(caller);
        return deps != null && deps.contains(key);
    }

    /** Which size limit a stream is over, or null. */
    static String overLimit(ObjectInputFilter.FilterInfo info) {
        if (info.depth() > MAX_DEPTH) return "objects nested deeper than " + MAX_DEPTH;
        if (info.references() > MAX_REFERENCES) return "more than " + MAX_REFERENCES + " objects";
        if (info.streamBytes() > MAX_STREAM_BYTES) return "more than " + MAX_STREAM_BYTES + " bytes";
        long length = info.arrayLength();
        if (length < 0) return null;
        Class<?> element = info.serialClass() == null ? null : info.serialClass().getComponentType();
        int size = element == long.class || element == double.class ? 8 : element == byte.class || element == boolean.class ? 1
                : element == short.class || element == char.class ? 2 : 4;
        return length > MAX_ARRAY_BYTES / size ? "an array of " + length + " elements" : null;
    }

    private static boolean platformThrowable(Class<?> c) {
        String name = c.getName();
        if (c.getModule() == Object.class.getModule()) return !name.startsWith("sun.") && !name.startsWith("jdk.");
        Module m = c.getModule();
        if (m.isNamed() && (m.getName().equals("minecraft") || m.getName().equals("neoforge"))) return true;
        for (String p : PLATFORM_THROWABLE_PREFIXES) if (name.startsWith(p)) return true;
        return false;
    }

    static boolean gadget(String name) {
        for (String p : GADGET_PACKAGES) {
            if (name.startsWith(p) || name.contains("." + p)) return true;
        }
        return false;
    }

    private static boolean jdkValue(Class<?> c) {
        if (c.getModule() != Object.class.getModule()) return false;
        return JDK_CLASSES.contains(c.getName()) || JDK_PACKAGES.contains(c.getPackageName());
    }

    /** A class's code: its named module, else its code source's location; null when neither is known. */
    static String sourceKey(Class<?> c) {
        if (c == null) return null;
        Module m = c.getModule();
        if (m.isNamed()) return "module:" + m.getName();
        try {
            CodeSource cs = c.getProtectionDomain().getCodeSource();
            return cs == null || cs.getLocation() == null ? null : "url:" + cs.getLocation();
        } catch (SecurityException e) {
            return null;
        }
    }

    /** The modules of the mods the caller's mod file declares as dependencies (NeoForge's mod list). */
    private static Set<String> modDependencies(Class<?> caller) {
        Module module = caller.getModule();
        if (!module.isNamed()) return Set.of();
        return DEPENDENCIES.computeIfAbsent(module, LegacyDeserialization::readDependencies);
    }

    private static Set<String> readDependencies(Module module) {
        Set<String> out = new HashSet<>();
        try {
            net.neoforged.fml.ModList list = net.neoforged.fml.ModList.get();
            if (list == null) return Set.of();
            for (var file : list.getModFiles()) {
                if (!module.getName().equals(file.getFile().getSecureJar().name())) continue;
                for (var mod : file.getMods()) {
                    for (var dep : mod.getDependencies()) {
                        var depFile = list.getModFileById(dep.getModId());
                        if (depFile != null) out.add("module:" + depFile.getFile().getSecureJar().name());
                    }
                }
            }
        } catch (RuntimeException | LinkageError e) {
            return Set.of();
        }
        return Set.copyOf(out);
    }

    private static void reportLimit(String what, Class<?> caller, boolean logOnly) {
        String name = caller == null ? "a legacy mod" : caller.getName();
        if (WARNED.putIfAbsent(name + "|limit", Boolean.TRUE) != null || WARNINGS.incrementAndGet() > MAX_WARNINGS) return;
        LOG.warn("{} serialized data for {}: {}. If this breaks a mod's own data, set {} = log (or off) in config/legacyconnector.properties",
                logOnly ? "[deserialization filter, log only] Oversized" : "Refused oversized", name, what, SETTING);
    }

    private static void report(Class<?> type, Class<?> caller, boolean logOnly) {
        String key = (caller == null ? "?" : caller.getName()) + "|" + type.getName();
        if (WARNED.putIfAbsent(key, Boolean.TRUE) != null || WARNINGS.incrementAndGet() > MAX_WARNINGS) return;
        if (logOnly) {
            LOG.warn("[deserialization filter, log only] {} read serialized data naming {} ({}); enforcing mode would refuse it",
                    caller == null ? "a legacy mod" : caller.getName(), type.getName(), sourceKey(type));
        } else {
            LOG.warn("Refused to deserialize {} for {}: hosted legacy code may only read the JDK's value types, its own classes and its dependencies'"
                            + " (a class from elsewhere can run code while it is read). If this breaks a mod's own data, set {} = log (or off) in"
                            + " config/legacyconnector.properties", type.getName(), caller == null ? "a legacy mod" : caller.getName(), SETTING);
        }
    }

    /** The filter of one stream. */
    static final class Guard implements ObjectInputFilter {
        private final Class<?> caller;
        private final ObjectInputFilter previous;
        private final boolean logOnly;
        volatile ObjectInputFilter modFilter;
        /** Set while the mod's filter runs on this thread: that filter may hold this guard, read from the stream and merged with its own. */
        private final ThreadLocal<Boolean> askingMod = new ThreadLocal<>();

        Guard(Class<?> caller, ObjectInputFilter previous, boolean logOnly) {
            this.caller = caller;
            this.previous = previous;
            this.logOnly = logOnly;
        }

        @Override
        public Status checkInput(FilterInfo info) {
            // Asked again from inside the mod's filter, this is the filter the stream had before the mod's: answer as that one. Without
            // the guard the mod would have read it (or null) from the stream; going through the mod's filter again never ends.
            if (askingMod.get() != null) return previous == null ? Status.UNDECIDED : previous.checkInput(info);
            Status status = Status.UNDECIDED;
            if (previous != null) {
                status = previous.checkInput(info);
                if (status == Status.REJECTED) return status;
            }
            ObjectInputFilter mod = modFilter;
            if (mod != null) {
                Status s;
                askingMod.set(Boolean.TRUE);
                try {
                    s = mod.checkInput(info);
                } finally {
                    askingMod.remove();
                }
                if (s == Status.REJECTED) return s;
                if (s == Status.ALLOWED) status = s;
            }
            String over = overLimit(info);
            if (over != null) {
                reportLimit(over, caller, logOnly);
                if (!logOnly) return Status.REJECTED;
            }
            Class<?> type = info.serialClass();
            if (type == null) return status;
            if (allowed(type, caller)) return Status.ALLOWED;
            report(type, caller, logOnly);
            return logOnly ? Status.ALLOWED : Status.REJECTED;
        }
    }
}
