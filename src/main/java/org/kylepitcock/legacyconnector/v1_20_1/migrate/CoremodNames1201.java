package org.kylepitcock.legacyconnector.v1_20_1.migrate;

/**
 * Forge's coremod {@code ASMAPI.mapField/mapMethod(String)} called from a mod's own code at run time (Apotheosis 1.16.5's Gson field naming:
 * {@code field.getName().equals(ASMAPI.mapField("field_76292_a")) ? "weight" : ...}). On Forge they turned an SRG name into the running game's name; the
 * translator already rewrote the SRG literal to the Mojang name the game runs with, so the name is the answer. NeoForge 1.21.1 has no such methods.
 */
public final class CoremodNames1201 {
    private CoremodNames1201() {}

    public static String mapField(String name) {
        return name;
    }

    public static String mapMethod(String name) {
        return name;
    }
}
