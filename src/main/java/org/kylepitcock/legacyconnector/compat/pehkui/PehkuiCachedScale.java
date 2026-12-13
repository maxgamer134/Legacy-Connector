package org.kylepitcock.legacyconnector.compat.pehkui;

/** MOD-SPECIFIC (Pehkui speed-up): whether a Pehkui {@code ScaleData} answers {@code getScale()} from its cache right now. */
public interface PehkuiCachedScale {
    boolean legacyconnector$hasCachedScale();
}
