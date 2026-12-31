package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.Filter;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.filter.AbstractFilter;

/**
 * Ties an error that escapes from translated code (a 1.20.1 jar, or an older one hosted through the 1.20.1 pipeline) to its mod (C10: a server-wide stop that names no mod). A log filter on the root logger sees every
 * ERROR/FATAL event with a throwable (loading failures, "Failed to start the minecraft server", handler exceptions); when the stack or its causes pass through
 * a translated mod's module it logs one line naming the mod, the phase and, for a soft-link or missing-symbol error, the symbol, and (for a FATAL error or one
 * during loading or server start) marks the mod for the next launch's quarantine. It never swallows or alters the event.
 *
 * <p>Exceptions are not all equal. A link failure ({@link #isLinkFailure}: a missing class or member, a soft-link stand-in, another {@code LinkageError})
 * means the mod cannot run as translated here: removing it or installing what it needs helps, and a failed start quarantines it. Any other exception
 * (a {@code NullPointerException}, an {@code IllegalStateException}) is an error thrown in the mod's code that may as well come from another mod or from
 * the layer: it is reported with the frame it came from, and the mod is kept.
 */
public final class FailureAttribution1201 extends AbstractFilter {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Attribution");
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();
    private static volatile String phase = "loading";
    private static volatile boolean installed;

    private FailureAttribution1201() {
        super(Filter.Result.NEUTRAL, Filter.Result.NEUTRAL);
    }

    public static void install(net.neoforged.bus.api.IEventBus modBus) {
        if (installed) return;
        installed = true;
        try {
            if (LogManager.getContext(false) instanceof LoggerContext ctx) {
                ctx.getConfiguration().getRootLogger().addFilter(new FailureAttribution1201());
                ctx.updateLoggers();
            }
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("failure attribution not installed", e);
        }
        modBus.addListener(net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent.class, e -> phase = "server start");
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.server.ServerStartedEvent.class, e -> phase = "running");
    }

    public static String phase() {
        return phase;
    }

    /** Tests and boundary code: the phase name used in messages. */
    public static void setPhase(String p) {
        phase = p;
    }

    @Override
    public Filter.Result filter(LogEvent event) {
        try {
            Throwable t = event.getThrown();
            if (t == null || !event.getLevel().isMoreSpecificThan(Level.ERROR)) return Filter.Result.NEUTRAL;
            if (event.getLoggerName() != null && event.getLoggerName().startsWith("LegacyConnector/Attribution")) return Filter.Result.NEUTRAL;
            attribute(t, event.getLevel().equals(Level.FATAL), String.valueOf(event.getMessage().getFormattedMessage()), event.getLoggerName());
        } catch (RuntimeException | LinkageError ignored) {
            // a logging hook never fails the log call
        }
        return Filter.Result.NEUTRAL;
    }

    /** Names the mod behind {@code t}; returns it (null when no translated mod is on the stack). */
    public static String attribute(Throwable t, boolean fatal, String context) {
        return attribute(t, fatal, context, null);
    }

    /** {@code logger}: the name of the logger that reported {@code t}, null when it did not come from the log. */
    static String attribute(Throwable t, boolean fatal, String context, String logger) {
        String mod = ModOwners1201.of(t);
        if (mod == null) return null;
        // a lookup a native mod made itself (its optional compat looking a member up by name) failed: the legacy mod further down the stack only
        // happened to be running when that code first ran
        if (lookupFailedInNativeMod(t)) return null;
        // a stack marker another mod's code logged (new Exception() to show who called it, as ModernFix's check of a renderer layer added off the render
        // thread does): nothing was thrown, the mod's call went on
        if (isStackMarker(t, mod)) return null;
        String clientOnly = org.kylebeep.legacyconnector.core.Quarantine.clientOnlyReason(t);
        if (clientOnly != null && !phase.equals("running")) {
            boolean whole = stopsTheMod(logger, fatal, context);
            if (REPORTED.add(mod + "|" + whole + "|" + clientOnly)) {
                String version = org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.sourceVersion(mod);
                String why = clientOnly.substring(org.kylebeep.legacyconnector.core.Quarantine.CLIENT_ONLY.length());
                String entry = standInEntry(context);
                if (whole) {
                    LOG.warn(clientClassMessage(version, mod, null, why, org.kylebeep.legacyconnector.core.LegacyConfig.quarantineEnabled()));
                    org.kylebeep.legacyconnector.core.Quarantine.mark(mod, clientOnly);
                } else {
                    // the mod is kept, so the quarantine list has no part in it
                    if (entry != null) LOG.warn(clientClassMessage(version, mod, entry, why, false));
                    else LOG.warn("A part of legacy {} mod '{}' does not load on a dedicated server ({}): {}. The mod is kept without that part; if it worked on "
                            + "a server of {}, report it with latest.log.", version, mod, why, shorten(context), version);
                    org.kylebeep.legacyconnector.core.problems.LegacyProblems.record(org.kylebeep.legacyconnector.core.problems.LegacyProblems.Kind.RUNTIME_ERROR,
                            mod, describe(t), "during " + phase + "; a part of the mod needs a client class on a dedicated server; see latest.log");
                }
            }
            return mod;
        }
        String detail = describe(t);
        String key = mod + "|" + detail;
        if (REPORTED.add(key)) {
            String version = org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.sourceVersion(mod);
            Throwable root = t;
            for (int i = 0; i < 16 && root.getCause() != null && root.getCause() != root; i++) root = root.getCause();
            // a member another installed mod lacks: the two mods' versions do not match; the mod is kept (LoadGuard1201)
            if (isLinkFailure(t) && org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201.otherModsMember(mod, root) == null) {
                LOG.error(cannotRunMessage(version, mod, detail, phase, shorten(context), org.kylebeep.legacyconnector.core.LegacyConfig.quarantineEnabled()));
                org.kylebeep.legacyconnector.core.problems.LegacyProblems.record(org.kylebeep.legacyconnector.core.problems.LegacyProblems.Kind.LOAD_FAILURE,
                        mod, detail, "during " + phase + "; remove this mod, or install the library it needs; see latest.log");
                if (net.neoforged.fml.loading.FMLEnvironment.dist != null && net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) WorldFailureClientScreen1201.show(mod, version, detail);
                boolean marks = fatal || !phase.equals("running") && startFailed(context);
                if (marks) org.kylebeep.legacyconnector.core.Quarantine.mark(mod, detail);
            } else if (isLinkFailure(t) && nativeOwner(mod, root) != null) {
                // a member of a NATIVE 1.21.1 library the mod's 1.20.1 build of that library had: a gap of the layer, the mod is kept (LoadGuard1201)
                String lib = nativeOwner(mod, root);
                String at = frameOf(t, mod);
                LOG.error("Legacy {} mod '{}' uses {} during {}{}, which the installed native 1.21.1 build of {} no longer has: Legacy Connector does not "
                        + "translate that part of the library's {} API for its 1.21.1 build yet (a gap of the layer, not of the mod). The mod is kept; that part of "
                        + "it may be missing ({}).", version, mod, detail, phase, at == null ? "" : " at " + at, lib, version, shorten(context));
                org.kylebeep.legacyconnector.core.problems.LegacyProblems.record(org.kylebeep.legacyconnector.core.problems.LegacyProblems.Kind.RUNTIME_ERROR,
                        mod, detail, "during " + phase + "; an API of " + lib + "'s " + version + " build that its native 1.21.1 build lacks; see latest.log");
            } else {
                String at = frameOf(t, mod);
                LOG.error("An exception was thrown in the code of legacy {} mod '{}' during {}: {}{} ({}). It is not a missing API, so the mod is kept; "
                        + "the cause may also be another mod or Legacy Connector. If it repeats, report it with latest.log.",
                        version, mod, phase, detail, at == null ? "" : " at " + at, shorten(context));
                org.kylebeep.legacyconnector.core.problems.LegacyProblems.record(org.kylebeep.legacyconnector.core.problems.LegacyProblems.Kind.RUNTIME_ERROR,
                        mod, detail, "during " + phase + (at == null ? "" : " at " + at) + "; see latest.log");
            }
        }
        return mod;
    }

    /** What the registry log line says of an entry that became a plain stand-in; {@link #standInEntry} reads the entry back from it. */
    public static final String STAND_IN = "could not be created on 1.21.1, a plain stand-in keeps its id so the rest of the mod loads";
    private static final java.util.regex.Pattern STAND_IN_ENTRY = java.util.regex.Pattern.compile("(\\S+) entry (\\S+) " + java.util.regex.Pattern.quote(STAND_IN));

    /** "item a:b" when {@code context} is the log line of a registry entry that became a stand-in, or null. */
    static String standInEntry(String context) {
        if (context == null) return null;
        java.util.regex.Matcher m = STAND_IN_ENTRY.matcher(context);
        return m.find() ? m.group(1).substring(m.group(1).indexOf(':') + 1) + " " + m.group(2) : null;
    }

    /**
     * The line for a mod that needed a client class while a dedicated server loaded it. One entry that became a stand-in says nothing about the rest of
     * the mod, so the entry is named; the next launch is mentioned only when the quarantine list is on (it is off by default).
     */
    static String clientClassMessage(String version, String mod, String entry, String reason, boolean quarantine) {
        String what = entry == null ? "Legacy " + version + " mod '" + mod + "' needs a client class (" + reason + ")."
                : "Legacy " + version + " mod '" + mod + "': " + entry + " is only a plain stand-in (" + reason + "). Other entries that fail the same way "
                        + "are logged one by one; the rest of the mod is loaded.";
        return quarantine ? what + " quarantine.enabled is on: a dedicated server leaves the whole mod out from the next launch." : what;
    }

    /** The line for a mod that uses something missing here; the next launch is mentioned only when the quarantine list is on. */
    static String cannotRunMessage(String version, String mod, String detail, String phase, String context, boolean quarantine) {
        return "Legacy " + version + " mod '" + mod + "' cannot run here: " + detail + " during " + phase + " (" + context + "). Remove this mod or install "
                + "what it needs" + (quarantine ? "; quarantine.enabled is on: Legacy Connector leaves it out on the next launch when the start fails." : ".");
    }

    /**
     * Whether the report of a failure says that the mod as a whole did not load: a fatal error, the mod loader's own report (the mod's constructor, its
     * subscriber classes, an event handler nobody contained) or the start of the server failing. Any other report comes from code that caught the failure
     * and went on, the layer (one registry entry that got a stand-in, one handler) or the mod itself (its own optional parts): the mod is loaded.
     */
    static boolean stopsTheMod(String logger, boolean fatal, String context) {
        return fatal || logger != null && logger.startsWith("net.neoforged.fml.") || startFailed(context);
    }

    private static boolean startFailed(String context) {
        return context != null && (context.contains("Failed to start") || context.contains("Exception loading"));
    }

    /** The native mod that owns the member a link failure names, or null (see {@code LoadGuard1201.nativeModOf}). */
    private static String nativeOwner(String mod, Throwable root) {
        String owner = org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201.otherModsMember(mod, root);
        return owner == null ? null : org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201.nativeModOf(owner);
    }

    /**
     * True when {@code t} or one of its causes says the mod's code cannot be linked here: a soft-link stand-in was called, a class is missing
     * ({@code ClassNotFoundException}) or any {@code LinkageError} (missing member, verify error, illegal access, incompatible class change).
     */
    public static boolean isLinkFailure(Throwable t) {
        Throwable c = unwrapLoading(t);
        for (int i = 0; c != null && i < 16; i++, c = c.getCause() == c ? null : unwrapLoading(c.getCause())) {
            // a class whose static initializer threw earlier is not missing: the earlier exception is the cause, judged on its own
            // (from the second use on the JVM keeps only its name and message, in the text of the initializer error)
            if (c instanceof ExceptionInInitializerError && c.getCause() == null && recordedLinkFailure(c.getMessage())) return true;
            if (c instanceof ExceptionInInitializerError || c instanceof NoClassDefFoundError && c.getMessage() != null && c.getMessage().startsWith("Could not initialize class")) continue;
            if (c instanceof SoftLinkException || c instanceof LinkageError || c instanceof ClassNotFoundException) return true;
        }
        return false;
    }

    /**
     * What a {@code ModLoadingException} stands for: FML's {@code ModContainer.acceptEvent} wraps whatever a mod's listener threw in one, as the cause of
     * its issue and not of the exception, so a missing API behind it went unseen. Anything else, and an exception without such a cause, is returned as is.
     */
    public static Throwable unwrapLoading(Throwable t) {
        for (int i = 0; i < 4 && t instanceof net.neoforged.fml.ModLoadingException wrapper; i++) {
            Throwable inner = null;
            for (var issue : wrapper.getIssues()) {
                if (issue.cause() != null) {
                    inner = issue.cause();
                    break;
                }
            }
            if (inner == null) break;
            t = inner;
        }
        return t;
    }

    /** The text a class whose initializer failed is refused with later: {@code Exception java.lang.NoClassDefFoundError: a/B [in thread "main"]}. */
    private static final java.util.regex.Pattern RECORDED = java.util.regex.Pattern.compile("Exception ([\\w.$]+): (.*)", java.util.regex.Pattern.DOTALL);

    /** Whether the JVM's record of a failed static initializer names a link failure. */
    private static boolean recordedLinkFailure(String message) {
        java.util.regex.Matcher m = message == null ? null : RECORDED.matcher(message);
        if (m == null || !m.matches() || m.group(2).startsWith("Could not initialize class")) return false;
        String type = m.group(1);
        return type.equals(SoftLinkException.class.getName()) || java.util.Set.of("java.lang.NoClassDefFoundError", "java.lang.ClassNotFoundException",
                "java.lang.NoSuchMethodError", "java.lang.NoSuchFieldError", "java.lang.AbstractMethodError", "java.lang.IncompatibleClassChangeError",
                "java.lang.IllegalAccessError", "java.lang.VerifyError", "java.lang.UnsatisfiedLinkError").contains(type);
    }

    /**
     * True when the innermost error of {@code t} is a failed lookup (a missing class, member or method handle target) raised by the code of a native
     * mod: the frame that raised it, past JDK and layer frames, is in a mod module that is neither translated nor Minecraft or NeoForge. A missing
     * implementation (an abstract method a legacy class lacks) is the receiver's and does not count.
     */
    static boolean lookupFailedInNativeMod(Throwable t) {
        Throwable inner = t;
        for (int i = 0; i < 16 && inner.getCause() != null && inner.getCause() != inner; i++) inner = inner.getCause();
        if (!(inner instanceof NoSuchMethodError || inner instanceof NoSuchFieldError || inner instanceof NoClassDefFoundError
                || inner instanceof ClassNotFoundException || inner instanceof NoSuchMethodException || inner instanceof NoSuchFieldException)) return false;
        // innermost first; an error raised wholly inside the JDK (no frame of its own past it) is judged by the exception around it
        java.util.List<Throwable> chain = new java.util.ArrayList<>();
        for (Throwable c = t; c != null && chain.size() < 16; c = c.getCause() == c ? null : c.getCause()) chain.add(c);
        for (int i = chain.size() - 1; i >= 0; i--) {
            StackTraceElement f = raisingFrame(chain.get(i));
            if (f == null) continue;
            if (ModOwners1201.of(f) != null) return false;
            String module = f.getModuleName();
            return "TRANSFORMER".equals(f.getClassLoaderName()) && module != null && !module.equals("minecraft") && !module.equals("neoforge");
        }
        return false;
    }

    /**
     * A bare {@code Exception}/{@code Throwable} with no message and no cause that was made outside {@code mod}'s own code: a logger's stack marker (the
     * code that logs it builds it only to print where it was called from), not a failure of the mod further down the stack. A bare exception the
     * mod's own code raised still counts.
     */
    static boolean isStackMarker(Throwable t, String mod) {
        return isStackMarker(t, mod, ModOwners1201::of);
    }

    static boolean isStackMarker(Throwable t, String mod, java.util.function.Function<StackTraceElement, String> ownerOf) {
        if (t.getClass() != Exception.class && t.getClass() != Throwable.class) return false;
        if (t.getMessage() != null || t.getCause() != null || t.getSuppressed().length > 0) return false;
        StackTraceElement at = raisingFrame(t);
        return at != null && !mod.equals(ownerOf.apply(at));
    }

    /** The frame that raised {@code t}: its first frame outside the JDK and the layer, or null. */
    static StackTraceElement raisingFrame(Throwable t) {
        for (StackTraceElement f : t.getStackTrace()) {
            String cn = f.getClassName();
            if (cn.startsWith("java.") || cn.startsWith("jdk.") || cn.startsWith("sun.") || cn.startsWith("org.kylebeep.legacyconnector.")
                    || cn.startsWith("legacyconnector.")) continue;
            return f;
        }
        return null;
    }

    /** The first frame of {@code mod}'s code on the innermost stack that has one ("pkg.Class.method:line"), or null. */
    static String frameOf(Throwable t, String mod) {
        String found = null;
        Throwable c = t;
        for (int i = 0; c != null && i < 16; i++, c = c.getCause() == c ? null : c.getCause()) {
            for (StackTraceElement f : c.getStackTrace()) {
                if (mod.equals(ModOwners1201.of(f))) {
                    found = f.getClassName() + "." + f.getMethodName() + (f.getLineNumber() > 0 ? ":" + f.getLineNumber() : "");
                    break;
                }
            }
        }
        return found;
    }

    /** "SoftLinkException: member" / "NoClassDefFoundError: missing class" / the innermost message. */
    static String describe(Throwable t) {
        Throwable c = t;
        Throwable soft = null;
        for (int i = 0; c != null && i < 16; i++, c = c.getCause() == c ? null : c.getCause()) {
            if (c instanceof SoftLinkException) soft = c;
        }
        if (soft instanceof SoftLinkException s) return "uses missing " + s.symbol();
        Throwable root = t;
        while (root.getCause() != null && root.getCause() != root) root = root.getCause();
        String msg = root.getMessage() == null ? "" : root.getMessage().replaceAll("\\s+", " ").trim();
        if (root instanceof NoClassDefFoundError || root instanceof ClassNotFoundException) return "missing class " + msg.replace('/', '.');
        if (root instanceof NoSuchMethodError || root instanceof NoSuchFieldError || root instanceof AbstractMethodError || root instanceof IncompatibleClassChangeError)
            return "missing member " + msg.replace('/', '.');
        return root.getClass().getSimpleName() + (msg.isEmpty() ? "" : ": " + shorten(msg));
    }

    private static String shorten(String s) {
        if (s == null) return "";
        s = s.replaceAll("\\s+", " ").trim();
        return s.length() > 160 ? s.substring(0, 160) + "..." : s;
    }
}
