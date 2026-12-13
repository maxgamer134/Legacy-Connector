package org.kylepitcock.legacyconnector.compat.pehkui;

/**
 * MOD-SPECIFIC (Pehkui speed-up): an entity's copy of its Pehkui interaction box width and height scales. Pehkui reads them for every
 * entity each entity lookup scans; the copy is kept only while Pehkui's own cached scale is valid and is cleared whenever Pehkui clears
 * that cache ({@code PehkuiScaleDataCacheMixin}), so it is never staler than {@code ScaleData.getScale()}. NaN: not cached.
 */
public interface PehkuiBoxScaleCache {
    float legacyconnector$boxScale(boolean height);

    void legacyconnector$setBoxScale(boolean height, float scale);
}
