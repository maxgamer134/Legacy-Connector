package org.kylebeep.legacyconnector.v1_20_1;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * A registry entry of a translated mod that reaches the registry through someone else's registrar (a native 1.21.1 library the mod registers through, or
 * NeoForge's own): its supplier never passed the layer's deferred register, so a failure in it ended the whole {@code RegisterEvent} of that registrar,
 * every later entry stayed unbound and the game stopped in the first handler that read one. It gets the same plain stand-in as an entry of the mod's own
 * deferred register ({@code ForgeApi1201.standIn}); a failure with no translated mod on its stack is the registrar's, and propagates.
 */
public final class LibraryEntries1201 {
    private LibraryEntries1201() {}

    /**
     * @param contain translated mods are hosted and containment is on
     * @param owner the translated mod on a failure's stack, or null
     * @param standIn the value to register instead; rethrows where the registry has none
     */
    public static Object supply(Supplier<?> supplier, boolean contain, Function<Throwable, String> owner, Function<Throwable, Object> standIn) {
        if (!contain) return supplier.get();
        List<Object> outer = StandInOrphans1201.begin();
        boolean ended = false;
        try {
            return supplier.get();
        } catch (RuntimeException | LinkageError failure) {
            if (owner.apply(failure) == null) throw failure;
            ended = true;
            StandInOrphans1201.end(outer, true);
            return standIn.apply(failure);
        } finally {
            if (!ended) StandInOrphans1201.end(outer, false);
        }
    }
}
