package org.kylebeep.legacyconnector.compat.tinkers;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.Fluid;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidRegistry;

/**
 * The {@code TinkerSmeltery.registerOredictMeltingCasting(fluid, oreSuffix)} calls of 1.12.2 add-ons, kept while a native 1.21.1 Tinkers'
 * Construct replaces the original (the loader's {@code TinkersApiBootstrap1122} turns the method into a call of {@link #record}: its
 * original body needs the smeltery module's cast items, which never exist next to the native mod). {@link FoundryTinkers1122} writes the
 * melting and casting of the ore dictionary shapes (ingot, nugget, block, ore, dust) of each recorded fluid. The method's melting half runs as
 * in the original, so that {@code TinkerRegistry.getMelting} answers; what it adds is marked here and not written a second time.
 */
public final class OredictCasting1122 {
    private static final Map<String, Object> BY_SUFFIX = new LinkedHashMap<>();

    /** Entries of the original's melting table that Tinkers makes, not an add-on: the installed Tinkers has them, or they are written from the recorded calls. */
    private static final Set<Object> OWN = Collections.newSetFromMap(new IdentityHashMap<>());
    /** The original's melting table ({@code TinkerRegistry.meltingRegistry}); null until it was looked for. */
    private static List<?> table;
    private static int from = -1;
    private static int ownDepth;

    private OredictCasting1122() {}

    /** Called first by the rewritten {@code registerOredictMeltingCasting}: whether the original's melting entries can be made for the fluid. If not, the call is recorded only. */
    public static boolean begin(Object fluid, String oreSuffix) {
        from = -1; // left over when the melting half before this one threw
        if (fluid instanceof Fluid f && oreSuffix != null && FluidRegistry.isFluidRegistered(f)) {
            from = table().size();
            return true;
        }
        record(fluid, oreSuffix);
        return false;
    }

    /** Runs code of Tinkers itself: its entries are marked, and its metals are not recorded as an add-on's. */
    static void asOwn(Callable<?> code) throws Exception {
        int before = table().size();
        ownDepth++;
        try {
            code.call();
        } finally {
            ownDepth--;
            mark(before);
        }
    }

    /** Whether an entry of the melting table is Tinkers' own and not to be carried over. */
    static boolean own(Object recipe) {
        return OWN.contains(recipe);
    }

    static void table(List<?> list) {
        table = list;
        OWN.clear();
    }

    private static List<?> table() {
        if (table == null) {
            try {
                var field = Class.forName("legacyconnector_relocated.sbs_1_12_2.slimeknights.tconstruct.library.TinkerRegistry", true,
                        Thread.currentThread().getContextClassLoader()).getDeclaredField("meltingRegistry");
                field.setAccessible(true);
                table = (List<?>) field.get(null);
            } catch (ReflectiveOperationException | LinkageError e) {
                table = List.of();
            }
        }
        return table;
    }

    private static void mark(int start) {
        List<?> list = table();
        for (int i = Math.max(0, start); i < list.size(); i++) OWN.add(list.get(i));
    }

    /** Called by the rewritten {@code registerOredictMeltingCasting}; the fluid is the add-on's 1.12.2 {@code Fluid}. */
    public static void record(Object fluid, String oreSuffix) {
        if (from >= 0) mark(from);
        from = -1;
        if (ownDepth > 0 || fluid == null || oreSuffix == null || oreSuffix.isEmpty()) return;
        synchronized (BY_SUFFIX) {
            BY_SUFFIX.putIfAbsent(oreSuffix, fluid);
        }
    }

    /** Whether the installed Tinkers casts its own tool parts from the material: the original's {@code registerToolpartMeltingCasting} then does nothing. */
    public static boolean ownParts() {
        return Tinkers1122On1710.active() || NativeTinkers.id() != null || NativeTinkers.classic();
    }

    /** The recorded calls: ore suffix to fluid, in call order (the first fluid of a suffix wins, as the first recipe did). */
    static Map<String, Object> recorded() {
        synchronized (BY_SUFFIX) {
            return new LinkedHashMap<>(BY_SUFFIX);
        }
    }
}
