package org.kylebeep.legacyconnector.mixinplugin.late.bigstacks;

/** What a coremod that raises the stack size calls wherever 1.12.2 had the constant 64. */
public final class Hooks {
    private Hooks() {}

    public static int most() {
        return 8192;
    }
}
