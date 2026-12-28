package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Which translated mod (a 1.20.1 jar, or an older one hosted through the 1.20.1 pipeline) owns a class or a stack frame. Native NeoForge mods are never
 * an answer: only the mods the loader translated ({@link org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime#modIds}) count. FML gives every mod jar its own module; its name is what a stack frame prints between the
 * class loader and the version ({@code TRANSFORMER/modid@1.0/pkg.Class.method}). The module name is mapped to the FML mod id of the jar when the mod list
 * can say, else the module name itself is the answer.
 */
public final class ModOwners1201 {
    private static final Map<String, String> MODULE_TO_MOD = new ConcurrentHashMap<>();

    private ModOwners1201() {}

    /**
     * Mixin's name for a method it merged into a target class: injector handlers {@code handler$zza000$modid$name} (also {@code redirect$},
     * {@code modify$}, {@code wrapOperation$}, ...) and merged lambdas / unique members {@code md1a2b3c$modid$name}. The middle part is the id of
     * the mod that owns the mixin config.
     */
    private static final java.util.regex.Pattern MIXIN_MERGED = java.util.regex.Pattern.compile("^(?:md[0-9a-f]+|[a-zA-Z]+\\$[a-z]{3}[0-9a-f]{3})\\$([a-z][a-z0-9_]{1,63})\\$.+");

    /**
     * The translated mod whose mixin put {@code method} into a host class (a merged handler or lambda, see {@link #MIXIN_MERGED}), or null. Like
     * every answer here it is a mod the loader translated: a native NeoForge mod's mixin (its handler merged into a vanilla method the failing
     * legacy code ran through) is not the mod at fault, and was reported as a "legacy 1.20.1 mod". An ordinary method whose name happens to look
     * the same answers null too.
     */
    public static String ofMixinMethod(String method) {
        return ofMixinMethod(method, id -> org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.modIds().contains(id));
    }

    public static String ofMixinMethod(String method, java.util.function.Predicate<String> translated) {
        String id = mixinModCandidate(method);
        if (id == null) return null;
        try {
            return translated.test(id) ? id : null;
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** The mod id part of a Mixin-merged method name, unchecked against the mod list, or null when the name is not one. */
    static String mixinModCandidate(String method) {
        if (method == null || method.indexOf('$') < 0) return null;
        var m = MIXIN_MERGED.matcher(method);
        return m.matches() ? m.group(1) : null;
    }

    /** The mod owning a frame of {@code cls} running {@code method}: the mixin's mod for a merged handler in a host class, else {@link #of(Class)}. */
    public static String of(Class<?> cls, String method) {
        String own = of(cls);
        if (own != null) return own;
        return cls == null ? null : ofMixinMethod(method);
    }

    /**
     * {@link #of(Class, String)}, a translated Fabric mod being an answer as well: for naming the mod at fault in a report (what Forge mods are handled
     * differently for keeps asking {@link #of}).
     */
    public static String ofEitherLoader(Class<?> cls, String method) {
        if (cls == null) return null;
        java.util.Set<String> mods = org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.contentModIds();
        Module m = cls.getModule();
        String id = m == null || !m.isNamed() ? null : moduleMod(m.getName());
        return id != null && mods.contains(id) ? id : ofMixinMethod(method, mods::contains);
    }

    /** The mod id owning {@code cls}, or null for the JDK, the game, NeoForge and the layer's own classes. */
    public static String of(Class<?> cls) {
        if (cls == null) return null;
        Module m = cls.getModule();
        if (m == null || !m.isNamed()) return null;
        return ofModule(m.getName(), cls.getName());
    }

    /** The mod id for a frame of a stack trace, or null when the frame is not translated mod code. */
    public static String of(StackTraceElement frame) {
        if (frame == null) return null;
        String module = frame.getModuleName();
        String loader = frame.getClassLoaderName();
        if (module == null || loader == null || !loader.equals("TRANSFORMER")) return null;
        String own = ofModule(module, frame.getClassName());
        return own != null ? own : ofMixinMethod(frame.getMethodName());
    }

    /** The first translated mod found on the stack of {@code t} or of its causes (innermost cause first), or null. */
    public static String of(Throwable t) {
        Throwable c = t;
        String found = null;
        for (int i = 0; c != null && i < 16; i++, c = c.getCause() == c ? null : c.getCause()) {
            for (StackTraceElement f : c.getStackTrace()) {
                String mod = of(f);
                if (mod != null) {
                    found = mod; // the innermost throwable's mod wins (later iterations overwrite)
                    break;
                }
            }
        }
        return found;
    }

    private static String ofModule(String module, String className) {
        String id = moduleMod(module);
        // FML gives native NeoForge mods modules on the same class loader: only a translated mod is an answer
        return id != null && org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.modIds().contains(id) ? id : null;
    }

    private static String moduleMod(String module) {
        if (module == null || isHost(module)) return null;
        String cached = MODULE_TO_MOD.get(module);
        if (cached != null) return cached;
        String id = module;
        try {
            for (String modId : org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.contentModIds()) {
                var container = net.neoforged.fml.ModList.get().getModContainerById(modId);
                if (container.isPresent() && container.get().getModInfo().getOwningFile().getFile().getId().equals(module)) {
                    id = modId;
                    break;
                }
            }
        } catch (RuntimeException | LinkageError ignored) {
            return module; // the mod list is not ready: do not cache
        }
        MODULE_TO_MOD.put(module, id);
        return id;
    }

    /** The translated mod associated with a module name, or null when it is a host/native module. */
    public static String moduleOwner(String module) {
        String id = moduleMod(module);
        return id != null && org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.modIds().contains(id) ? id : null;
    }

    private static boolean isHost(String module) {
        return module.equals("minecraft") || module.equals("neoforge") || module.startsWith("java.") || module.startsWith("jdk.")
                || module.equals("legacyconnector") || module.startsWith("cpw.") || module.startsWith("net.neoforged") || module.startsWith("org.spongepowered")
                // FML's own modules (the loader, the early display) and the bundled MixinExtras: frames there are the host calling a mod
                || module.startsWith("fml_") || module.startsWith("com.llamalad7.mixinextras") || module.equals("mixinextras");
    }
}
