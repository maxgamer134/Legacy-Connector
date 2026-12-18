package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import java.util.concurrent.Callable;

/** Forge 36 {@code net.minecraftforge.fml.common.ICrashCallable}: a section mods add to crash reports, its label and, when called, its text. */
public interface ICrashCallable1165 extends Callable<String> {
    String getLabel();
}
