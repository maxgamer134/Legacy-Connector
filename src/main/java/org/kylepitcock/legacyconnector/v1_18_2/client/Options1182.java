package org.kylepitcock.legacyconnector.v1_18_2.client;

import net.minecraft.client.Options;
import net.minecraft.sounds.SoundSource;

/**
 * Forward stage B, the {@code Options} fields 1.17 and 1.18 added to the ones 1.16 had (those go through
 * {@link org.kylepitcock.legacyconnector.v1_16_5.client.Options1165}, whose field types 1.18 kept): 1.19 turned them into
 * {@link net.minecraft.client.OptionInstance}s behind getters of the same name; the {@code $get$}/{@code $set$} rows of
 * {@code forward/1.18.2/mc-calls.tsv} send each field access here. A written value outside the option's range is refused by the option.
 */
public final class Options1182 {
    private Options1182() {
    }

    public static int simulationDistance(Options o) {
        return o.simulationDistance().get();
    }

    public static void setSimulationDistance(Options o, int v) {
        o.simulationDistance().set(v);
    }

    /** 1.18's {@code setSoundCategoryVolume(SoundSource, float)}: 1.19 keeps the volume as a double option per source. */
    public static void setSoundCategoryVolume(Options o, SoundSource source, float volume) {
        o.getSoundSourceOptionInstance(source).set((double) volume);
    }
}
