package org.kylebeep.legacyconnector.loader.transform.compat;

import java.util.Map;
import org.kylebeep.legacyconnector.loader.transform.Mc1201Tables;

/**
 * 1.20.1 classes of a library that its 1.21.1 build merged into one: {@code x instanceof GasStack} would be true for every chemical stack after the
 * rename, and a mod that branches on the four kinds took the first branch for all. The test asks the layer what kind it is
 * ({@code compat/mekanism/ChemicalKind}).
 */
public final class MergedTypeTests1201 {
    private MergedTypeTests1201() {}

    /** Holder of the tests, each {@code (Object)Z}. */
    public static final String TESTS = "org/kylebeep/legacyconnector/compat/mekanism/ChemicalKind";

    static final Map<String, String> KINDS = Map.of(
            "mekanism/api/chemical/gas/Gas", "isGas",
            "mekanism/api/chemical/infuse/InfuseType", "isInfusion",
            "mekanism/api/chemical/pigment/Pigment", "isPigment",
            "mekanism/api/chemical/slurry/Slurry", "isSlurry",
            "mekanism/api/chemical/gas/GasStack", "isGasStack",
            "mekanism/api/chemical/infuse/InfusionStack", "isInfusionStack",
            "mekanism/api/chemical/pigment/PigmentStack", "isPigmentStack",
            "mekanism/api/chemical/slurry/SlurryStack", "isSlurryStack");

    /** The test for a class as the jar names it, or null: an ordinary one, or the pack carries the old build of the library with the class itself. */
    public static String test(String type) {
        String test = KINDS.get(type);
        return test == null || Mc1201Tables.ofFallbackLibrary(type) ? null : test;
    }
}
