package org.kylebeep.legacyconnector.client.gl;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import org.kylebeep.legacyconnector.core.degraded.DegradedOwners;

/** Who called OpenGL: the first mod on the stack, and the nearest Java calls without LWJGL's, Java's and the log's own. */
final class GlCaller {
    /** The answer when no mod is on the stack. */
    static final String GAME = "none (the game or Legacy Connector)";
    private static final int FRAMES = 12;
    private static final String[] NO_MOD = {"net.neoforged.", "cpw.mods.", "org.kylebeep.legacyconnector.", "legacyconnector."};

    /** An error found long after its call: the Java calls of now would point at the wrong place. */
    static final GlMessages.Place EARLIER = new GlMessages.Place("not known, an earlier call of the frame (when the driver names errors, the call is in this list too)", List.of());

    private GlCaller() {}

    static GlMessages.Place now() {
        return StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk(s -> {
            List<String> stack = new ArrayList<>();
            String mod = null;
            for (Iterator<StackWalker.StackFrame> it = s.iterator(); it.hasNext() && (mod == null || stack.size() < FRAMES);) {
                StackWalker.StackFrame f = it.next();
                Class<?> c = f.getDeclaringClass();
                if (skipped(c.getName())) continue;
                if (stack.size() < FRAMES) stack.add(c.getName() + "." + f.getMethodName() + (f.getLineNumber() > 0 ? ":" + f.getLineNumber() : ""));
                if (mod == null) mod = mod(c, f.getMethodName());
            }
            return new GlMessages.Place(mod == null ? GAME : mod, List.copyOf(stack));
        });
    }

    static boolean skipped(String cls) {
        return cls.startsWith("org.lwjgl.") || cls.startsWith("java.") || cls.startsWith("jdk.") || cls.startsWith(GlCaller.class.getPackageName() + ".");
    }

    /** The mod a class belongs to, or null for the game, its loader and this layer. A modern mod's jar is a module with the mod's name. */
    private static String mod(Class<?> c, String method) {
        String old = DegradedOwners.ofMod(c);
        if (old != null) return old;
        String name = c.getName();
        if (name.startsWith("net.minecraft.") || name.startsWith("com.mojang.")) return ofMixin(method);
        for (String p : NO_MOD) if (name.startsWith(p)) return null;
        String module = c.getModule().getName();
        net.neoforged.fml.ModList mods = net.neoforged.fml.ModList.get();
        return module == null || mods == null || mods.isLoaded(module) ? module : null; // a library is no mod: the next caller is asked
    }

    /** Mixin names what it puts into a class {@code handler$zab000$modid$name}. */
    static String ofMixin(String method) {
        String[] p = method.split("\\$");
        return p.length >= 4 && p[1].matches("[a-z]{3}\\d{3}") && !p[2].equals("legacyconnector") ? p[2] : null;
    }
}
