package org.kylebeep.legacyconnector.core.degraded;

import java.lang.invoke.CallSite;
import java.lang.invoke.ConstantCallSite;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.invoke.MutableCallSite;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What the marks the loader puts at the start of a mod's methods call ({@code transform.GapHooks1201}). The first run of a method is noted and the
 * mark then links itself to nothing: no field, no test, nothing allocated afterwards. The one place a translated mod calls, so it never throws.
 */
public final class Reach {
    private static final Set<String> REACHED = ConcurrentHashMap.newKeySet();
    private static final MethodHandle NOTHING = MethodHandles.empty(MethodType.methodType(void.class));
    private static final MethodHandle NOTE;

    static {
        try {
            NOTE = MethodHandles.lookup().findStatic(Reach.class, "note", MethodType.methodType(void.class, MutableCallSite.class, String.class));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private Reach() {}

    /** {@code key}: {@code owner/Class#name(desc)} as in the jar's list of marks. */
    public static CallSite bootstrap(MethodHandles.Lookup caller, String name, MethodType type, String key) {
        boolean on;
        try {
            on = LedgerSwitches.enabled(Degraded.Ledger.GAPS);
        } catch (RuntimeException | LinkageError e) {
            on = false;
        }
        if (!on) return new ConstantCallSite(NOTHING);
        MutableCallSite site = new MutableCallSite(type);
        site.setTarget(MethodHandles.insertArguments(NOTE, 0, site, key));
        return site;
    }

    private static void note(MutableCallSite site, String key) {
        REACHED.add(key);
        site.setTarget(NOTHING); // another thread may run the old target once more: the set takes the key again
    }

    /** One flag per mark of a mod on the shim: its class files are too old for the linked call above, and a flag needs no code in the marked method. */
    private static final boolean[] FLAGS = new boolean[1 << 22];

    /** The flag of a mark; the loader computes the same ({@code transform.GapMarksShim}). Two marks on one flag only hide a gap. */
    static int flag(String key) {
        return key.hashCode() * 0x9E3779B9 >>> 10;
    }

    /** What a mark in a mod on the shim calls, with {@link #flag} of its method. */
    public static void h(int flag) {
        if (!FLAGS[flag]) FLAGS[flag] = true;
    }

    public static boolean reached(String key) {
        return REACHED.contains(key) || FLAGS[flag(key)];
    }

    static void reset() {
        REACHED.clear();
        java.util.Arrays.fill(FLAGS, false);
    }
}
